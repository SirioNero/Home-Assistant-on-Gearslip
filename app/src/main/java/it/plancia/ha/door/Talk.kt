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

/** Un comando: com'è andato, e se è partito. */
abstract class Command(token: String) : Talk(token) {
    /** Com'è andata; null finché non si sa. */
    var outcome: Outcome? = null
        protected set

    /** Il comando è partito. */
    abstract val sent: Boolean

    override val finished: Boolean get() = outcome != null

    /** Com'è andata, se si è smesso di ascoltare prima di saperlo: null se non lo si sa. */
    open fun lastly(): Outcome? = null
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
) : Command(token) {
    private var live = Live()
    private val registries = Registries { ask(it) }
    private var subscription = 0
    private var asked = emptySet<String>()
    private var command = 0
    private var before: Raw? = null

    /** La riga della cosa com'è adesso; null se non va più nell'elenco. */
    var fresh: Thing? = thing
        private set

    /** I registri su cui si è deciso. */
    var facts: Facts = known
        private set

    override val sent: Boolean get() = command != 0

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

/**
 * Le luci della stanza [room], con un comando solo. [lights] sono quelle che la copia ha in quella stanza: prima si
 * rileggono, con quello che hanno accanto e dentro, e restano quelle che sono ancora luci di quella stanza e che myGlass
 * potrebbe comandare una per una ([may] dice null, e hanno un tasto o una barra). Poi a quelle che non sono già dove il
 * verbo le porta va un servizio per ogni cosa da fare, con tutte insieme, e si guardano arrivare. Per una barra una luce
 * che si abbassa va a quel punto, una che non si abbassa si accende; a 0 si spengono.
 */
class Lighting(
    token: String,
    private val room: String,
    private val lights: List<Thing>,
    private val verb: Verb,
    private val level: Int?,
    private val known: Facts,
    private val may: (Thing) -> Outcome?,
) : Command(token) {
    private var live = Live()
    private val registries = Registries { ask(it) }
    private var subscription = 0
    private var asked = emptySet<String>()
    private val commands = HashSet<Int>()

    /** Dove deve arrivare ognuna di quelle a cui si è mandato qualcosa. */
    private var going = emptyMap<String, Verb>()

    /** Le righe delle luci com'erano nella copia e come sono adesso; null per una che non va più nell'elenco. */
    var fresh: Map<String, Thing?> = emptyMap()
        private set

    var facts: Facts = known
        private set

    override val sent: Boolean get() = commands.isNotEmpty()

    private val ids = lights.map { it.id }

    /**
     * Quali luci sono nella stanza lo dicono i registri: chi in Home Assistant ne sposta una in un'altra stanza vuole che
     * valga subito. Come per le cose che non sono luci, si rileggono se hanno più di un minuto.
     */
    override fun start(now: Long): List<Message> =
        if (known.cover(ids, now, Facts.MINUTE)) listOf(subscribe()) else registries.questions()

    private fun needed(): Set<String> = ids.flatMapTo(LinkedHashSet()) { id ->
        everyPart(id) { live[it]?.parts.orEmpty() }.flatMap { listOf(it) + facts.coversBeside(it) }
    }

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
        fresh = rows(now)
        if (going.all { (id, verb) -> live[id]?.let { arrived(Kind.LIGHT, verb, it, level) } == true }) outcome = Outcome.DONE
        return emptyList()
    }

    private fun settle(now: Long): List<Message> {
        val needed = needed()
        return when {
            asked.containsAll(needed) -> decide(now)
            registries.idle && !facts.cover(needed, now, Facts.MINUTE) -> registries.questions()
            registries.idle || registries.complete -> listOf(subscribe())
            else -> emptyList()
        }
    }

    private fun rows(now: Long): Map<String, Thing?> {
        val around = Around(facts, live::get)
        return ids.associateWith { id -> live[id]?.let { thingOf(it, facts, around, now) } }
    }

    /** Dove deve andare questa luce, per quello che ha chiesto chi tocca. */
    private fun goal(raw: Raw): Verb = when {
        verb != Verb.LEVEL -> verb
        level == 0 -> Verb.OFF
        dims(raw) -> Verb.LEVEL
        else -> Verb.ON
    }

    private fun decide(now: Long): List<Message> {
        fresh = rows(now)
        val here = fresh.values.filterNotNull().filter { it.kind == Kind.LIGHT && it.room == room }
        val refusals = here.map(may)
        val mine = here.filterIndexed { i, light -> refusals[i] == null && (light.offer != null || light.level != null) }
        val away = mine.mapNotNull { light -> live[light.id]?.takeUnless { arrived(Kind.LIGHT, goal(it), it, level) } }
        outcome = when {
            Outcome.OFF in refusals -> Outcome.OFF
            here.isEmpty() -> Outcome.CHANGED
            mine.isEmpty() -> Outcome.NOT_ALLOWED
            away.isEmpty() -> Outcome.DONE
            else -> null
        }
        if (outcome != null) return emptyList()
        going = away.associate { it.id to goal(it) }
        return away.groupBy { goal(it) }.map { (goal, raws) ->
            val (service, data) = serviceOf(Kind.LIGHT, goal, level.takeIf { goal == Verb.LEVEL })
            val target = "target" to mapOf("entity_id" to raws.map { it.id })
            val call = if (data.isEmpty()) ask("call_service", "domain" to "light", "service" to service, target)
            else ask("call_service", "domain" to "light", "service" to service, "service_data" to data, target)
            call.also { commands += it["id"] as Int }
        }
    }

    override fun refusal(id: Int, code: String?, now: Long): List<Message> {
        when {
            id in commands -> outcome = when (code) {
                "unauthorized", "service_validation_error", "invalid_format" -> Outcome.NOT_ALLOWED
                else -> Outcome.UNAVAILABLE
            }
            id == subscription || registries.owns(id) -> broken = true
        }
        return emptyList()
    }
}

/** Una voce di un elenco, come la dice Home Assistant: quello che serve per riconoscerla. */
internal class Item(val uid: String?, val summary: String?, val status: String?)

/** L'elenco non risponde, o Home Assistant non sa ancora cosa c'è dentro: non si sa cosa c'era prima. */
private val Raw.out: Boolean get() = state == "unavailable" || state == "unknown"

/** Le voci di un elenco, da un evento di todo/item/subscribe o dalla risposta di todo/item/list. */
private fun itemsOf(value: Any?): List<Item>? = (value as? List<*>)?.map { item ->
    item.asMessage().let { Item(it["uid"] as? String, it["summary"] as? String, it["status"] as? String) }
}

/** Gli elenchi in cui si può scrivere: gli stati delle sole entità "todo", e basta il primo evento. */
class Gathering(token: String) : Talk(token) {
    private var subscription = 0
    private var everything = false

    /** Gli elenchi, quando sono arrivati. */
    var lists: List<TodoList>? = null
        private set

    override val finished: Boolean get() = lists != null

    override fun start(now: Long): List<Message> = listOf(subscribe("include" to mapOf("domains" to listOf("todo"))))

    private fun subscribe(vararg filter: Pair<String, Any?>): Message =
        ask("subscribe_entities", *filter).also { subscription = it.id }

    override fun event(id: Int, event: Message, now: Long): List<Message> {
        if (id != subscription || "a" !in event) return emptyList()
        lists = todoLists(Live().apply { hear(event) }.all)
        return emptyList()
    }

    override fun answer(id: Int, result: Any?, now: Long): List<Message> = emptyList()

    override fun refusal(id: Int, code: String?, now: Long): List<Message> {
        if (id != subscription) return emptyList()
        // Un Home Assistant più vecchio non sa scegliere i domini: allora dà tutto, e si tengono gli elenchi.
        if (!everything) {
            everything = true
            return listOf(subscribe())
        }
        broken = true
        return emptyList()
    }
}

/**
 * Le voci di un elenco, prima e dopo il comando: da todo/item/subscribe, che le ridice ogni volta che l'elenco cambia, o, con
 * un Home Assistant che non lo sa fare, da todo/item/list, una volta prima e una dopo.
 */
internal abstract class Listed(token: String, protected val list: String, private val may: () -> Outcome?) : Command(token) {
    private var subscription = 0
    private var items = 0
    private var listed = false
    private var command = 0
    private var again = 0

    /** Home Assistant ha detto sì al comando. */
    protected var answered = false
        private set

    /** Le voci com'erano l'ultima volta che le si è sentite, dopo il comando. */
    protected var latest: List<Item>? = null
        private set

    override val sent: Boolean get() = command != 0

    override fun start(now: Long): List<Message> =
        listOf(ask("subscribe_entities", "entity_ids" to listOf(list)).also { subscription = it.id })

    /** Com'è l'elenco adesso, se ci si può lavorare: se no l'esito, e non si manda niente. Gli interruttori si guardano prima. */
    protected abstract fun judge(raw: Raw?): Outcome?

    /** Le voci di prima: se si può, il comando da mandare; se no null, e [outcome] dice perché. */
    protected abstract fun before(items: List<Item>): Message?

    /** Le voci di dopo il sì: se si vede com'è andata, [outcome]. */
    protected abstract fun settle(items: List<Item>)

    /** Home Assistant ha detto no al comando, con questo codice. */
    protected abstract fun refused(code: String?): Outcome

    protected fun service(service: String, data: Map<String, Any>): Message =
        ask("call_service", "domain" to "todo", "service" to service, "service_data" to data, "target" to mapOf("entity_id" to list))
            .also { command = it.id }

    override fun event(id: Int, event: Message, now: Long): List<Message> = when {
        id == subscription && items == 0 && outcome == null && "a" in event -> look(Live().apply { hear(event) }[list])
        id == items && !listed -> heard(itemsOf(event["items"]))
        else -> emptyList()
    }

    private fun look(raw: Raw?): List<Message> {
        outcome = may() ?: judge(raw)
        if (outcome != null) return emptyList()
        return listOf(ask("todo/item/subscribe", "entity_id" to list).also { items = it.id })
    }

    override fun answer(id: Int, result: Any?, now: Long): List<Message> = when (id) {
        items -> if (listed) heard(itemsOf(result.asMessage()["items"])) else emptyList()
        command -> {
            answered = true
            when {
                outcome != null -> emptyList()
                listed -> listOf(ask("todo/item/list", "entity_id" to list).also { again = it.id })
                else -> emptyList<Message>().also { latest?.let(::settle) }
            }
        }
        // Senza chi le ridice, quello che non si vede adesso non lo si vedrà: si sa solo che è partito.
        again -> emptyList<Message>().also {
            itemsOf(result.asMessage()["items"])?.let { items -> latest = items; settle(items) }
            if (outcome == null) outcome = Outcome.SENT
        }
        else -> emptyList()
    }

    private fun heard(items: List<Item>?): List<Message> {
        if (items == null || outcome != null) return emptyList()
        if (!sent) {
            // Un attimo prima di mandarlo, gli interruttori si guardano di nuovo.
            outcome = may()
            return if (outcome == null) listOfNotNull(before(items)) else emptyList()
        }
        latest = items
        if (answered) settle(items)
        return emptyList()
    }

    override fun refusal(id: Int, code: String?, now: Long): List<Message> {
        when {
            id == command && sent -> outcome = latest?.let { lastly() } ?: refused(code)
            // Home Assistant 2023.11, il primo con gli elenchi, non sa ancora ridire le voci: le si chiede, prima e dopo.
            id == items && !listed && code == "unknown_command" ->
                return listOf(ask("todo/item/list", "entity_id" to list).also { items = it.id; listed = true })
            // L'elenco non c'è più.
            id == items && code in setOf("invalid_entity_id", "not_found") -> outcome = Outcome.CHANGED
            id == subscription || id == items || id == again -> broken = true
        }
        return emptyList()
    }
}

/**
 * La voce [note] nell'elenco [list], che myGlass chiama [title]. Prima rilegge l'elenco: se non c'è più, o si chiama in un
 * altro modo, o non sa tenere quello che arriva, o non risponde, non parte niente. Poi si fa dire le voci che ha, manda la
 * nuova, una volta sola, e la guarda arrivare: è scritta solo quando la si vede. [may] dice se gli interruttori lo
 * permettono adesso: null se sì.
 */
internal class Writing(token: String, list: String, private val title: String, private val note: Note, may: () -> Outcome?) :
    Listed(token, list, may) {
    private var known = emptySet<String>()
    private var removable = false

    /** La voce scritta, se la si può togliere: l'elenco lo sa fare, e dopo il sì se n'è vista una sola nuova con quel testo. */
    var uid: String? = null
        private set

    override fun judge(raw: Raw?): Outcome? {
        val seen = raw?.let(::todoListOf)
        return when {
            raw == null -> Outcome.CHANGED
            // Non prende più voci nuove.
            seen == null -> Outcome.NOT_ALLOWED
            seen.title != title -> Outcome.CHANGED
            note.needs and seen.keeps != note.needs -> Outcome.NOT_ALLOWED
            raw.out -> Outcome.UNAVAILABLE
            else -> {
                removable = seen.removable
                null
            }
        }
    }

    override fun before(items: List<Item>): Message {
        known = items.mapNotNullTo(HashSet()) { it.uid }
        return service("add_item", note.data())
    }

    /** Le voci che non c'erano, col testo di questa: di solito una, la sua. */
    private fun arrived(items: List<Item>) =
        items.filter { it.uid != null && it.uid !in known && it.summary?.let(::line) == note.text }

    override fun settle(items: List<Item>) {
        val arrived = arrived(items)
        if (arrived.isEmpty()) return
        outcome = Outcome.DONE
        uid = arrived.singleOrNull()?.uid?.takeIf { removable }
    }

    // È stata vista, anche se la risposta non è arrivata, o era un no: è scritta, ma non si sa quale sia.
    override fun lastly(): Outcome? = Outcome.DONE.takeIf { latest?.let(::arrived)?.isNotEmpty() == true }

    override fun refused(code: String?): Outcome = when (code) {
        // Home Assistant ha guardato la domanda prima di darla all'elenco.
        "unauthorized", "service_validation_error", "invalid_format" -> Outcome.NOT_ALLOWED
        // Il servizio non c'è: gli elenchi non sono pronti.
        "not_found" -> Outcome.UNAVAILABLE
        // Un errore dell'elenco, o uno che non si aspettava: può averla scritta lo stesso, prima di sbagliare.
        else -> Outcome.SENT
    }
}

/**
 * Toglie dall'elenco [list] la voce [uid], quella che si è scritta: prima rilegge le voci, e se non è lì com'era, col testo
 * di impronta [same] e ancora da fare, o se cercandola Home Assistant ne troverebbe un'altra, non si toglie niente.
 */
internal class Erasing(token: String, list: String, private val uid: String, private val same: String, may: () -> Outcome?) :
    Listed(token, list, may) {

    override fun judge(raw: Raw?): Outcome? = when {
        raw == null -> Outcome.CHANGED
        todoListOf(raw)?.removable != true -> Outcome.NOT_ALLOWED
        raw.out -> Outcome.UNAVAILABLE
        else -> null
    }

    override fun before(items: List<Item>): Message? {
        // todo.remove_item toglie la prima voce che ha quell'uid o quel testo: dev'essere lei.
        val found = items.firstOrNull { it.uid == uid || it.summary == uid }
        val intact = found != null && found.uid == uid && items.count { it.uid == uid } == 1 &&
            found.status == "needs_action" && found.summary?.let { same(list, it) } == same
        if (!intact) {
            outcome = Outcome.CHANGED
            return null
        }
        return service("remove_item", mapOf("item" to uid))
    }

    override fun settle(items: List<Item>) {
        if (items.none { it.uid == uid }) outcome = Outcome.DONE
    }

    override fun lastly(): Outcome? = Outcome.DONE.takeIf { latest?.none { it.uid == uid } == true }

    override fun refused(code: String?): Outcome = when (code) {
        // Non l'ha trovata: qualcuno l'ha già tolta o cambiata.
        "service_validation_error" -> Outcome.CHANGED
        "unauthorized", "invalid_format" -> Outcome.NOT_ALLOWED
        "not_found" -> Outcome.UNAVAILABLE
        else -> Outcome.SENT
    }
}
