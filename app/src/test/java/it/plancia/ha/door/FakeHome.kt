package it.plancia.ha.door

import java.util.Collections

/**
 * Un Home Assistant finto: ai messaggi della porta risponde come quello vero, e si può farlo sbagliare. Le cose, le
 * stanze e gli indirizzi sono inventati.
 */
class FakeHome(private val token: String = TOKEN) {
    val states = LinkedHashMap<String, Raw>()

    // Le righe dei tre registri, come le dà lui.
    val entities = ArrayList<Message>()
    val devices = ArrayList<Message>()
    val areas = ArrayList<Message>()

    /** Tutto quello che la porta gli ha mandato. */
    val heard: MutableList<Message> = Collections.synchronizedList(ArrayList())
    fun heard(type: String): List<Message> = synchronized(heard) { heard.filter { it["type"] == type } }

    /**
     * I servizi chiesti, come "light.turn_on light.cucina", con le cose in fila se sono più d'una ("light.turn_off
     * light.a,light.b") e i dati dopo ("light.turn_on light.a brightness_pct=40").
     */
    val services: List<String>
        get() = heard("call_service").map { call ->
            val target = (call["target"] as Map<*, *>)["entity_id"].let { if (it is List<*>) it.joinToString(",") else it }
            val data = (call["service_data"] as Map<*, *>?).orEmpty().entries.joinToString("") { " ${it.key}=${it.value}" }
            "${call["domain"]}.${call["service"]} $target$data"
        }

    /** Non risponde a questi messaggi. */
    val deaf = HashSet<String>()

    /** Rifiuta questi messaggi, con questo codice. */
    val refuses = HashMap<String, String>()

    /** Cosa fa un servizio, coi suoi dati: gli stati nuovi. Di serie, quelli che darebbe la cosa vera. */
    var service: (Raw, String, Map<*, *>) -> List<Raw> = ::obey

    private val watched = HashMap<Any?, Set<String>?>()

    /** Una voce di un elenco, come la tiene Home Assistant. */
    data class ListItem(
        val uid: String, val summary: String, val status: String = "needs_action", val description: String? = null, val due: String? = null,
    )

    /** Le voci di ogni elenco, in ordine, come le sa Home Assistant. */
    val items = LinkedHashMap<String, MutableList<ListItem>>()

    /** Quando un elenco ridice le sue voci, dopo un servizio. */
    enum class Tells {
        /** Prima di rispondere, come Elenco locale. */
        BEFORE,

        /** Subito dopo, come CalDAV, che rilegge le voci per conto suo. */
        AFTER,

        /** Per ora no: lo si fa dire con [tell]. */
        NEVER,
    }

    var tells = Tells.BEFORE

    /** Succede appena un servizio ha cambiato un elenco, prima che lo ridica: per infilarsi lì. */
    var onTodo: ((String) -> Unit)? = null

    /** Home Assistant 2023.11, il primo con gli elenchi, che le voci di un elenco le dà solo se gliele si chiede. */
    var oldTodo = false

    private val itemWatchers = HashMap<Any?, String>()
    private var uids = 0

    /** Un elenco con queste voci, ancora da fare. 1: prende voci nuove; 2: le toglie; 4: le cambia. */
    fun list(id: String, name: String, vararg summaries: String, features: Int = 1 + 2 + 4, state: String? = null) {
        items[id] = summaries.map { ListItem(uid(), it) }.toMutableList()
        add(id, name, state ?: todoCount(id), features = features)
    }

    /** Il prossimo uid che darà a una voce. */
    fun nextUid(): String = "uid-${uids + 1}"

    private fun uid() = "uid-${++uids}"
    private fun todoCount(list: String) = items[list].orEmpty().count { it.status == "needs_action" }.toString()

    /** L'elenco ridice le sue voci a chi le guarda, e il suo stato è il numero di quelle da fare. */
    fun tell(list: String): List<Message> {
        val told = itemWatchers.filterValues { it == list }.keys.map { event(it, mapOf("items" to items[list].orEmpty().map(::asDict))) }
        val raw = states[list] ?: return told
        return told + if (raw.state == "unavailable") emptyList() else become(raw.copy(state = todoCount(list)))
    }

    /** Come dataclasses.asdict: anche quello che non c'è, a null. */
    private fun asDict(item: ListItem): Message = mapOf(
        "summary" to item.summary, "uid" to item.uid, "status" to item.status, "due" to item.due, "description" to item.description, "completed" to null,
    )

    fun add(
        id: String, name: String, state: String = "off", deviceClass: String? = null, features: Int = Int.MAX_VALUE,
        area: String? = null, device: String? = null, hidden: Boolean = false, category: Int? = null, listed: Boolean = true,
        attributes: Map<String, Any?> = emptyMap(),
    ) {
        states[id] = Raw(id, state, mapOf("friendly_name" to name, "device_class" to deviceClass, "supported_features" to features) + attributes)
        if (listed) {
            entities += buildMap {
                put("ei", id)
                area?.let { put("ai", it) }
                device?.let { put("di", it) }
                if (hidden) put("hb", true)
                category?.let { put("ec", it) }
            }
        }
    }

    fun area(id: String, name: String) {
        areas += mapOf("area_id" to id, "name" to name)
    }

    fun device(id: String, name: String?, area: String? = null, parent: String? = null, byUser: String? = null) {
        devices += mapOf("id" to id, "name" to name, "name_by_user" to byUser, "area_id" to area, "parent_device_id" to parent)
    }

    /** Appena ci si collega. */
    fun greet(): List<Message> = if ("auth_required" in deaf) emptyList() else listOf(mapOf("type" to "auth_required", "ha_version" to "2026.12.0"))

    /** Quello che risponde, in ordine. */
    fun answer(message: Message): List<Message> {
        heard += message
        val type = message["type"] as String
        val id = message["id"]
        if (type in deaf) return emptyList()
        refuses[type]?.let { return listOf(mapOf("id" to id, "type" to "result", "success" to false, "error" to mapOf("code" to it, "message" to "no"))) }
        return when (type) {
            "auth" -> listOf(mapOf("type" to if (message["access_token"] == token) "auth_ok" else "auth_invalid"))
            "subscribe_entities" -> {
                @Suppress("UNCHECKED_CAST")
                val ids = message["entity_ids"] as List<String>?
                // Uno solo scritto male, e quello vero rifiuta tutta la domanda.
                if (ids.orEmpty().any { !Regex("""[\da-z]+(_[\da-z]+)*\.[\da-z]+(_[\da-z]+)*""").matches(it) }) {
                    return listOf(mapOf("id" to id, "type" to "result", "success" to false, "error" to mapOf("code" to "invalid_format")))
                }
                val domains = (message["include"] as Map<*, *>?)?.get("domains") as List<*>?
                watched[id] = ids?.toSet()
                val seen = states.values.filter { (ids == null || it.id in ids) && (domains == null || it.domain in domains) }
                listOf(result(id, null), event(id, mapOf("a" to seen.associate { it.id to mapOf("s" to it.state, "a" to it.attributes, "c" to "x", "lc" to 1.5) })))
            }
            "config/entity_registry/list_for_display" -> listOf(result(id, mapOf("entity_categories" to mapOf("0" to "config"), "entities" to entities.toList())))
            "config/device_registry/list" -> listOf(result(id, devices.toList()))
            "config/area_registry/list" -> listOf(result(id, areas.toList()))
            "todo/item/subscribe" -> when {
                oldTodo -> listOf(refusal(id, "unknown_command"))
                message["entity_id"] !in items -> listOf(refusal(id, "invalid_entity_id"))
                else -> {
                    val list = message["entity_id"] as String
                    itemWatchers[id] = list
                    listOf(result(id, null), event(id, mapOf("items" to items.getValue(list).map(::asDict))))
                }
            }
            // Qui quello che manca non si scrive.
            "todo/item/list" -> if (message["entity_id"] !in items) listOf(refusal(id, "not_found")) else {
                val list = items.getValue(message["entity_id"] as String)
                listOf(result(id, mapOf("items" to list.map { asDict(it).filterValues { value -> value != null } })))
            }
            "call_service" -> if (message["domain"] == "todo") todo(message) else {
                val targets = (message["target"] as Map<*, *>)["entity_id"].let { if (it is List<*>) it.map { one -> one as String } else listOf(it as String) }
                val data = (message["service_data"] as Map<*, *>?).orEmpty()
                // Anche per una cosa che non c'è dice di sì.
                val next = targets.flatMap { target -> states[target]?.let { service(it, message["service"] as String, data) }.orEmpty() }
                next.flatMap(::become) + result(id, mapOf("context" to mapOf("id" to "x")))
            }
            else -> listOf(mapOf("id" to id, "type" to "result", "success" to false, "error" to mapOf("code" to "unknown_command")))
        }
    }

    /** Una cosa cambia: chi la guarda riceve quello che è cambiato. */
    fun become(raw: Raw): List<Message> {
        val old = states[raw.id]
        states[raw.id] = raw
        val more = raw.attributes.filter { (key, value) -> old?.attributes?.get(key) != value }
        val change = mapOf("+" to mapOf("s" to raw.state, "a" to more, "lc" to 2.5))
        return watched.filterValues { it == null || raw.id in it }.keys.map { event(it, mapOf("c" to mapOf(raw.id to change))) }
    }

    fun gone(id: String): List<Message> {
        states.remove(id)
        return watched.filterValues { it == null || id in it }.keys.map { event(it, mapOf("r" to listOf(id))) }
    }

    /**
     * Un servizio di un elenco, come lo fa Home Assistant: prima lo schema, poi le cose. Quella che non c'è o non risponde
     * la salta, e dice di sì lo stesso; a una che non sa farlo dice di no.
     */
    private fun todo(message: Message): List<Message> {
        val id = message["id"]
        val service = message["service"] as String
        val data = (message["service_data"] as Map<*, *>?).orEmpty()
        val targets = (message["target"] as Map<*, *>)["entity_id"].let { if (it is List<*>) it.map { one -> one as String } else listOf(it as String) }
        val needs = when (service) {
            "add_item" -> 1
            "remove_item" -> 2
            else -> error("un servizio che la porta non deve chiedere: todo.$service")
        }
        // Lo schema: un testo, che Home Assistant pulisce degli spazi intorno; un giorno o un'ora, non tutti e due.
        val summary = (data["item"] as? String)?.trim()
        if (service == "add_item" && (summary.isNullOrEmpty() || "due_date" in data && "due_datetime" in data)) return listOf(refusal(id, "invalid_format"))
        if (service == "remove_item" && data["item"] == null) return listOf(refusal(id, "invalid_format"))
        val changed = ArrayList<String>()
        for (target in targets) {
            val raw = states[target] ?: continue
            if (raw.state == "unavailable") continue
            val features = (raw.attributes["supported_features"] as Number).toInt()
            if (features and needs == 0) return listOf(refusal(id, "service_validation_error"))
            val list = items.getOrPut(target) { ArrayList() }
            if (service == "add_item") {
                val fields = mapOf("description" to 64, "due_date" to 16, "due_datetime" to 32)
                if (fields.any { (field, feature) -> field in data && features and feature == 0 }) return listOf(refusal(id, "service_validation_error"))
                list += ListItem(uid(), summary!!, description = data["description"] as String?, due = (data["due_date"] ?: data["due_datetime"]) as String?)
            } else {
                // La prima voce che ha quell'uid, o quel testo.
                val wanted = (data["item"] as? List<*> ?: listOf(data["item"])).map { it as String }
                val found = wanted.map { value -> list.firstOrNull { value == it.uid || value == it.summary } ?: return listOf(refusal(id, "service_validation_error")) }
                list.removeAll(found.toSet())
            }
            changed += target
            onTodo?.invoke(target)
        }
        val answer = result(id, mapOf("context" to mapOf("id" to "x")))
        val told = changed.flatMap(::tell)
        return when (tells) {
            Tells.BEFORE -> told + answer
            Tells.AFTER -> listOf(answer) + told
            Tells.NEVER -> listOf(answer)
        }
    }

    private fun refusal(id: Any?, code: String): Message =
        mapOf("id" to id, "type" to "result", "success" to false, "error" to mapOf("code" to code, "message" to "no"))

    private fun result(id: Any?, result: Any?): Message = mapOf("id" to id, "type" to "result", "success" to true, "result" to result)
    private fun event(id: Any?, event: Message): Message = mapOf("id" to id, "type" to "event", "event" to event)

    private fun obey(raw: Raw, service: String, data: Map<*, *>): List<Raw> = when (service) {
        "turn_on" -> when (raw.domain) {
            "scene" -> listOf(raw.copy(state = LATER))
            "script" -> listOf(raw.copy(state = "on", attributes = raw.attributes + ("last_triggered" to LATER)))
            "climate" -> listOf(raw.copy(state = "heat"))
            // Una luce che si abbassa va a quel punto, o dov'era; per Home Assistant la luce è da 0 a 255.
            "light" -> {
                val percent = (data["brightness_pct"] as Number?)?.toDouble()
                val bright = percent?.let { Math.round(it * 255 / 100).toInt() } ?: raw.attributes["brightness"] ?: 255
                listOf(raw.copy(state = "on", attributes = raw.attributes + ("brightness" to bright)))
            }
            else -> listOf(raw.copy(state = "on"))
        }
        "turn_off" -> listOf(raw.copy(state = "off", attributes = if (raw.domain == "light") raw.attributes + ("brightness" to null) else raw.attributes))
        "volume_set" -> listOf(raw.copy(attributes = raw.attributes + ("volume_level" to data["volume_level"])))
        "open_cover" -> listOf(raw.copy(state = "opening"), raw.copy(state = "open"))
        "close_cover" -> listOf(raw.copy(state = "closing"), raw.copy(state = "closed"))
        "stop_cover" -> listOf(raw.copy(state = "open"))
        "media_play" -> listOf(raw.copy(state = "playing"))
        "media_pause" -> listOf(raw.copy(state = "paused"))
        "start" -> listOf(raw.copy(state = "cleaning"))
        "return_to_base" -> listOf(raw.copy(state = "returning"))
        "press" -> listOf(raw.copy(state = LATER))
        else -> error("un servizio che la porta non deve chiedere: $service")
    }

    companion object {
        const val TOKEN = "chiave-inventata"
        const val EARLIER = "2026-12-24T20:00:00+00:00"
        const val LATER = "2026-12-25T09:30:00+00:00"
    }
}
