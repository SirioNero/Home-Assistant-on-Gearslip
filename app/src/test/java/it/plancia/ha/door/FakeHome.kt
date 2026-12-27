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
            "call_service" -> {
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
