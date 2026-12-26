package it.plancia.ha.door

/** Un messaggio di Home Assistant in tipi di Kotlin: mappe, liste, testi, numeri, vero e falso. */
typealias Message = Map<String, Any?>

/**
 * Il dialogo con Home Assistant su una connessione, senza la connessione: gli si danno i messaggi uno a uno, e dice quali
 * mandare. Non sa niente di rete e di tempi, così si prova con un copione.
 */
abstract class Talk(private val token: String) {

    /** Home Assistant ha accettato il token. */
    var open = false
        private set

    /** Ha rifiutato il token. */
    var refused = false
        private set

    /** Non ha saputo rispondere a qualcosa di necessario. */
    var broken = false
        protected set

    /** Non c'è altro da ascoltare. */
    val over: Boolean get() = refused || broken || finished

    protected abstract val finished: Boolean

    private var shown = false
    private var last = 0

    /** [now] è l'ora in cui il messaggio è arrivato. */
    fun hear(message: Message, now: Long): List<Message> {
        if (over) return emptyList()
        return when (message["type"]) {
            // Il token si manda una volta sola, anche a chi lo richiede.
            "auth_required" -> if (shown) emptyList() else listOf(mapOf("type" to "auth", "access_token" to token)).also { shown = true }
            "auth_ok" -> if (open || !shown) emptyList() else start(now).also { open = true }
            "auth_invalid" -> emptyList<Message>().also { refused = true }
            "event" -> if (open) event(message.id, message["event"].asMessage(), now) else emptyList()
            "result" -> when {
                !open -> emptyList()
                message["success"] == true -> answer(message.id, message["result"], now)
                else -> refusal(message.id, message["error"].asMessage()["code"] as? String, now)
            }
            else -> emptyList()
        }
    }

    /** Le prime domande, appena il token è accettato. */
    protected abstract fun start(now: Long): List<Message>
    protected abstract fun event(id: Int, event: Message, now: Long): List<Message>
    protected abstract fun answer(id: Int, result: Any?, now: Long): List<Message>
    protected abstract fun refusal(id: Int, code: String?, now: Long): List<Message>

    /** Una domanda: ognuna ha un numero suo, e la risposta porta lo stesso. */
    protected fun ask(type: String, vararg fields: Pair<String, Any?>): Message =
        mapOf("id" to ++last, "type" to type, *fields)

    protected val Message.id: Int get() = (this["id"] as? Number)?.toInt() ?: 0
}

private fun Any?.asMessage(): Message {
    val map = this as? Map<*, *> ?: return emptyMap()
    @Suppress("UNCHECKED_CAST") // Le chiavi di un oggetto JSON sono testi.
    return map as Message
}

/** Un'ora in secondi, come la scrive Home Assistant, in millisecondi. */
private fun Any?.millis(): Long? = (this as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0 }?.let { (it * 1000).toLong() }

/** Le cose come sono e come cambiano, da subscribe_entities. */
private class Live {
    private val things = LinkedHashMap<String, Raw>()

    /** Lo stato di tutte è arrivato. */
    var ready = false
        private set

    val all: Collection<Raw> get() = things.values
    operator fun get(id: String): Raw? = things[id]

    /**
     * a: com'è una cosa; c: cosa è cambiato, con quello che si aggiunge (+) e si toglie (-); r: non c'è più. lc è quando è
     * cambiato lo stato, lu quando Home Assistant l'ha sentita, se è un'altra ora: in secondi.
     */
    fun hear(event: Message) {
        for ((id, value) in event["a"].asMessage()) {
            val it = value.asMessage()
            val changed = it["lc"].millis()
            val attributes = it["a"].asMessage().filterKeys(ATTRIBUTES::contains)
            things[id] = Raw(id, it["s"] as? String ?: "unknown", attributes, changed, it["lu"].millis() ?: changed)
        }
        for ((id, value) in event["c"].asMessage()) {
            val old = things[id] ?: continue
            val more = value.asMessage()["+"].asMessage()
            val less = (value.asMessage()["-"].asMessage()["a"] as? List<*>).orEmpty().toSet()
            val changed = more["lc"].millis()
            things[id] = Raw(
                id = id,
                state = more["s"] as? String ?: old.state,
                attributes = old.attributes.filterKeys { it !in less } + more["a"].asMessage().filterKeys(ATTRIBUTES::contains),
                changed = changed ?: old.changed,
                updated = more["lu"].millis() ?: changed ?: old.updated,
            )
        }
        (event["r"] as? List<*>)?.forEach(things::remove)
        if ("a" in event) ready = true
    }
}

/** I tre registri, chiesti insieme: quali cose, in quale stanza, di quale dispositivo. */
private class Registries(private val ask: (String) -> Message) {
    private val waiting = HashMap<Int, String>()
    private val entries = HashMap<String, Entry>()
    private val devices = HashMap<String, Device>()
    private val areas = HashMap<String, String>()
    private var asked = false

    val complete: Boolean get() = asked && waiting.isEmpty()
    val idle: Boolean get() = !asked

    fun questions(): List<Message> {
        asked = true
        return listOf(ENTITIES, DEVICES, AREAS).map { type -> ask(type).also { waiting[it["id"] as Int] = type } }
    }

    fun owns(id: Int): Boolean = id in waiting

    fun hear(id: Int, result: Any?) {
        when (waiting.remove(id)) {
            ENTITIES -> rows(result.asMessage()["entities"]) { row ->
                val entity = row["ei"] as? String ?: return@rows
                // "ec" è il numero della categoria, e può essere 0: conta che ci sia.
                entries[entity] = Entry(row["ai"] as? String, row["di"] as? String, row["hb"] == true || row["ec"] != null)
            }
            DEVICES -> rows(result) { row ->
                val id = row["id"] as? String ?: return@rows
                val names = listOf(row["name_by_user"], row["name"]).filterIsInstance<String>().filter { it.isNotBlank() }
                devices[id] = Device(names.distinct(), row["area_id"] as? String, row["parent_device_id"] as? String)
            }
            AREAS -> rows(result) { row ->
                areas[row["area_id"] as? String ?: return@rows] = row["name"] as? String ?: return@rows
            }
        }
    }

    private fun rows(result: Any?, each: (Message) -> Unit) = (result as? List<*>)?.forEach { each(it.asMessage()) } ?: Unit

    /** [seen]: le cose che uno stato ce l'hanno di certo. */
    fun facts(seen: Collection<String>, now: Long) = Facts(entries, devices, areas, seen.filterNotTo(HashSet(), entries::containsKey), now)

    private companion object {
        const val ENTITIES = "config/entity_registry/list_for_display"
        const val DEVICES = "config/device_registry/list"
        const val AREAS = "config/area_registry/list"
    }
}

/** Legge tutto: gli stati, e i registri se quelli che si conoscono sono vecchi o non sanno di qualche cosa nuova. */
class Reading(token: String, private val known: Facts?) : Talk(token) {
    private val live = Live()
    private val registries = Registries { ask(it) }
    private var subscription = 0

    /** Quello che c'è, quando è finita. */
    var states: Collection<Raw>? = null
        private set
    var facts: Facts? = null
        private set
    var at = 0L
        private set

    override val finished: Boolean get() = facts != null

    override fun start(now: Long): List<Message> {
        val stale = known == null || !known.cover(emptyList(), now)
        return listOf(subscribe("include" to mapOf("domains" to DOMAINS))) + if (stale) registries.questions() else emptyList()
    }

    private fun subscribe(vararg filter: Pair<String, Any?>): Message =
        ask("subscribe_entities", *filter).also { subscription = it["id"] as Int }

    override fun event(id: Int, event: Message, now: Long): List<Message> {
        if (id != subscription) return emptyList()
        live.hear(event)
        at = now
        return settle(now)
    }

    override fun answer(id: Int, result: Any?, now: Long): List<Message> {
        if (!registries.owns(id)) return emptyList()
        registries.hear(id, result)
        return settle(now)
    }

    private fun settle(now: Long): List<Message> {
        if (!live.ready) return emptyList()
        val ids = live.all.map { it.id }
        when {
            registries.complete -> facts = registries.facts(ids, now)
            !registries.idle -> return emptyList()
            known!!.cover(ids, now) -> facts = known
            else -> return registries.questions()
        }
        states = live.all.toList()
        return emptyList()
    }

    override fun refusal(id: Int, code: String?, now: Long): List<Message> {
        // Un Home Assistant più vecchio non sa scegliere i domini: allora dà tutto, e quello che non serve si lascia.
        if (id == subscription && !live.ready && !everything) {
            everything = true
            return listOf(subscribe())
        }
        // Senza i registri non si saprebbe cosa apre un cancello: niente elenco.
        if (id == subscription || registries.owns(id)) broken = true
        return emptyList()
    }

    private var everything = false
}

/** Il servizio che porta una cosa di [kind] dove dice [verb], con [level] per una barra, e i suoi dati. */
private fun serviceOf(kind: Kind, verb: Verb, level: Int?): Pair<String, Map<String, Any>> = when {
    verb != Verb.LEVEL || level == null -> verb.service to emptyMap()
    kind == Kind.MEDIA -> "volume_set" to mapOf("volume_level" to level / 100.0)
    level == 0 -> Verb.OFF.service to emptyMap()
    else -> Verb.ON.service to mapOf("brightness_pct" to level)
}

/**
 * Un comando a una cosa. Prima la rilegge, con quello che ha accanto e, se è un gruppo, con quello che ha dentro; decide su
 * quello che ha appena letto, e poi la guarda cambiare. [may] dice, su quello, se gli interruttori lo permettono adesso:
 * null se sì. [level] va solo con una barra, da 0 a 100.
 */
class Acting(
    token: String,
    private val thing: Thing,
    private val verb: Verb,
    private val known: Facts,
    private val level: Int? = null,
    private val may: (Thing) -> Outcome?,
) : Talk(token) {
    private var live = Live()
    private val registries = Registries { ask(it) }
    private var subscription = 0
    private var asked = emptySet<String>()
    private var command = 0
    private var before: Raw? = null

    /** Com'è andata; null finché non si sa. */
    var outcome: Outcome? = null
        private set

    /** La riga della cosa com'è adesso; null se non va più nell'elenco. */
    var fresh: Thing? = thing
        private set

    /** I registri su cui si è deciso. */
    var facts: Facts = known
        private set

    /** Il comando è partito. */
    val sent: Boolean get() = command != 0

    override val finished: Boolean get() = outcome != null

    /**
     * Quanto possono avere i registri. Chi in Home Assistant sposta un relè nella stanza "Cancello" lo fa perché da qui non si
     * comandi più: vale subito, non dopo un'ora. Un minuto è per non rileggerli tra un "apri" e un "ferma".
     */
    private val age = if (thing.kind.anyName) Facts.HOUR else Facts.MINUTE

    override fun start(now: Long): List<Message> =
        if (known.cover(listOf(thing.id), now, age)) listOf(subscribe()) else registries.questions()

    /**
     * Quello che bisogna aver letto per decidere: la cosa, tutto quello di cui è fatta, e le cover degli stessi dispositivi,
     * che possono essere un cancello. Di cosa è fatta lo dice lei: prima di averla letta non si sa.
     */
    private fun needed(): Set<String> =
        everyPart(thing.id) { live[it]?.parts.orEmpty() }.flatMapTo(LinkedHashSet()) { listOf(it) + facts.coversBeside(it) }

    private fun subscribe(): Message {
        asked = asked + needed()
        live = Live()
        return ask("subscribe_entities", "entity_ids" to asked.toList()).also { subscription = it["id"] as Int }
    }

    override fun answer(id: Int, result: Any?, now: Long): List<Message> {
        if (!registries.owns(id)) return emptyList()
        registries.hear(id, result)
        if (!registries.complete) return emptyList()
        facts = registries.facts(known.loose + needed(), now)
        return listOf(subscribe())
    }

    override fun event(id: Int, event: Message, now: Long): List<Message> {
        if (id != subscription) return emptyList()
        live.hear(event)
        if (!live.ready) return emptyList()
        if (!sent) return settle(now)
        val raw = live[thing.id] ?: return emptyList()
        fresh = row(raw, now)
        val ran = (verb == Verb.RUN || verb == Verb.PRESS) && ranSince(before!!, raw)
        if (arrived(thing.kind, verb, raw, level) || ran) outcome = Outcome.DONE
        return emptyList()
    }

    /** Un gruppo si decide solo quando si è letto anche quello che ha dentro, e dove sta. */
    private fun settle(now: Long): List<Message> {
        val needed = needed()
        return when {
            asked.containsAll(needed) -> decide(now)
            registries.idle && !facts.cover(needed, now, age) -> registries.questions()
            registries.idle || registries.complete -> listOf(subscribe())
            else -> emptyList()
        }
    }

    private fun row(raw: Raw, now: Long): Thing? = thingOf(raw, facts, Around(facts, live::get), now)

    private fun decide(now: Long): List<Message> {
        val raw = live[thing.id]
        if (raw == null) {
            fresh = thing.copy(now = Now(state = "unavailable"), offer = null, at = now)
            outcome = Outcome.UNAVAILABLE
            return emptyList()
        }
        val seen = row(raw, now)
        fresh = seen
        outcome = when {
            seen == null || seen.title != thing.title || seen.kind != thing.kind -> Outcome.CHANGED
            verb !in seen.kind.verbs -> Outcome.NOT_ALLOWED
            (verb == Verb.LEVEL) != (level != null) || level != null && level !in 0..100 -> Outcome.NOT_ALLOWED
            else -> may(seen) ?: when {
                raw.lost -> Outcome.UNAVAILABLE
                // Una barra solo per quello che adesso si può mettere a un punto: una luce che si abbassa, un volume.
                verb == Verb.LEVEL && seen.level == null -> Outcome.NOT_ALLOWED
                arrived(seen.kind, verb, raw, level) -> Outcome.DONE
                else -> null
            }
        }
        if (outcome != null) return emptyList()
        before = raw
        val (service, data) = serviceOf(seen!!.kind, verb, level)
        val target = "target" to mapOf("entity_id" to raw.id)
        val call = if (data.isEmpty()) ask("call_service", "domain" to raw.domain, "service" to service, target)
        else ask("call_service", "domain" to raw.domain, "service" to service, "service_data" to data, target)
        command = call["id"] as Int
        return listOf(call)
    }

    // Un sì al comando non basta: Home Assistant lo dice anche per una cosa che non c'è. Conta lo stato che si vede.
    override fun refusal(id: Int, code: String?, now: Long): List<Message> {
        when {
            id == command && sent -> outcome = when (code) {
                "unauthorized", "service_validation_error", "invalid_format" -> Outcome.NOT_ALLOWED
                else -> Outcome.UNAVAILABLE
            }
            id == subscription || registries.owns(id) -> broken = true
        }
        return emptyList()
    }
}

