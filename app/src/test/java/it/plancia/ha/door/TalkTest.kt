package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Il dialogo con Home Assistant, con un copione: cosa si manda, in che ordine, e cosa si capisce da quello che arriva. */
class TalkTest {

    private val now = 1_766_000_000_000
    private val required = mapOf("type" to "auth_required")
    private val ok = mapOf("type" to "auth_ok")

    /** Fa parlare la porta con la casa finta finché nessuno ha più niente da dire. */
    private fun play(talk: Talk, home: FakeHome, at: Long = now) {
        val queue = ArrayDeque(home.greet())
        while (queue.isNotEmpty()) talk.hear(queue.removeFirst(), at).forEach { queue += home.answer(it) }
    }

    private fun Talk.hearAll(messages: List<Message>, at: Long = now): List<Message> = messages.flatMap { hear(it, at) }

    // Il token.

    @Test
    fun `il token si manda solo a chi lo chiede, e una volta sola`() {
        val talk = Reading("segreto", null)
        assertTrue(talk.hear(ok, now).isEmpty())
        assertFalse("un sì che nessuno ha chiesto non vale", talk.open)
        assertTrue(talk.hear(mapOf("type" to "event", "id" to 1, "event" to mapOf("a" to emptyMap<String, Any?>())), now).isEmpty())
        assertEquals(listOf(mapOf("type" to "auth", "access_token" to "segreto")), talk.hear(required, now))
        assertTrue(talk.hear(required, now).isEmpty())
        assertFalse(talk.open)
        assertTrue(talk.hear(ok, now).isNotEmpty())
        assertTrue(talk.open)
        assertTrue("e dopo il sì non si ricomincia", talk.hear(ok, now).isEmpty())
        assertTrue(talk.hear(required, now).isEmpty())
    }

    @Test
    fun `un token rifiutato chiude il discorso`() {
        val talk = Reading("sbagliato", null)
        talk.hear(required, now)
        assertTrue(talk.hear(mapOf("type" to "auth_invalid", "message" to "Invalid access token or password"), now).isEmpty())
        assertTrue(talk.refused && talk.over && !talk.open)
        assertTrue(talk.hear(ok, now).isEmpty())
        assertFalse(talk.open)
    }

    @Test
    fun `quello che non si capisce si lascia passare`() {
        val talk = Reading("t", null)
        for (it in listOf(emptyMap(), mapOf("type" to 3), mapOf("type" to "pong", "id" to 1), mapOf("id" to 1), mapOf("type" to null))) {
            assertTrue(talk.hear(it, now).isEmpty())
        }
        talk.hearAll(listOf(required, ok))
        val odd = listOf(
            mapOf("type" to "event", "id" to 1),
            mapOf("type" to "event", "id" to 1, "event" to "testo"),
            mapOf("type" to "event", "id" to 1, "event" to mapOf("c" to mapOf("light.mai_vista" to mapOf("+" to mapOf("s" to "on"))))),
            mapOf("type" to "event", "id" to 99, "event" to mapOf("a" to mapOf("light.x" to mapOf("s" to "on")))),
            mapOf("type" to "result", "id" to 99, "success" to true, "result" to listOf(1, "due", null)),
            mapOf("type" to "result", "id" to 1, "success" to true),
        )
        assertTrue(talk.hearAll(odd).isEmpty())
        assertFalse(talk.over)
    }

    // La lettura.

    private fun house() = FakeHome().apply {
        area("cucina", "Cucina")
        device("d1", "Lampada", area = "cucina")
        add("light.cucina", "Luce cucina", "on", device = "d1")
        add("switch.nascosta", "Nascosta", hidden = true)
        add("switch.impostazione", "Impostazione", category = 0)
        add("sensor.fuori_registro", "Temperatura", "21.5", listed = false)
        add("automation.uno", "Un'automazione", "on")
    }

    @Test
    fun `la prima volta si leggono gli stati e i tre registri`() {
        val home = house()
        val talk = Reading(FakeHome.TOKEN, null)
        play(talk, home)
        assertTrue(talk.over && !talk.broken && !talk.refused)
        assertEquals(
            listOf("auth", "subscribe_entities", "config/entity_registry/list_for_display", "config/device_registry/list", "config/area_registry/list"),
            home.heard.map { it["type"] },
        )
        assertEquals("ogni domanda ha un numero suo, che cresce", listOf(null, 1, 2, 3, 4), home.heard.map { it["id"] })
        assertEquals(mapOf("domains" to DOMAINS), home.heard[1]["include"])
        assertEquals(listOf("light.cucina", "switch.nascosta", "switch.impostazione", "sensor.fuori_registro"), talk.states!!.map { it.id })
        val list = listing(talk.states!!, talk.facts!!, talk.at)
        assertEquals(listOf("Luce cucina|Cucina|on", "Temperatura|null|null"), list.map { "${it.title}|${it.place}|${it.now.state}" })
        assertEquals(now, talk.at)
        assertEquals(setOf("sensor.fuori_registro"), talk.facts!!.loose)
    }

    @Test
    fun `i registri si rileggono dopo un'ora, o per una cosa nuova`() {
        val home = house()
        val first = Reading(FakeHome.TOKEN, null).also { play(it, home) }
        fun again(at: Long): Pair<Reading, List<Any?>> {
            home.heard.clear()
            val talk = Reading(FakeHome.TOKEN, first.facts).also { play(it, home, at) }
            assertTrue(talk.over && !talk.broken)
            return talk to home.heard.map { it["type"] }.filter { "registry" in "$it" }
        }
        assertEquals(emptyList<Any?>(), again(now + 60_000).second)
        assertEquals(first.facts, again(now + 60_000).first.facts)
        assertEquals(3, again(now + 60 * 60_000).second.size)
        home.add("light.nuova", "Luce nuova", listed = false)
        val (talk, asked) = again(now + 60_000)
        assertEquals("una volta sola, anche se la cosa non è nemmeno lì", 3, asked.size)
        assertEquals(setOf("sensor.fuori_registro", "light.nuova"), talk.facts!!.loose)
    }

    @Test
    fun `quello che cambia mentre si legge conta`() {
        val home = house()
        home.deaf += "config/area_registry/list"
        val talk = Reading(FakeHome.TOKEN, null)
        play(talk, home)
        assertFalse(talk.over)
        talk.hearAll(home.become(home.states["light.cucina"]!!.copy(state = "off")), now + 5)
        talk.hearAll(home.gone("sensor.fuori_registro"), now + 6)
        // Un attributo tolto non resta quello di prima.
        talk.hear(mapOf("type" to "event", "id" to 1, "event" to mapOf("c" to mapOf("light.cucina" to mapOf("-" to mapOf("a" to listOf("friendly_name")))))), now + 7)
        home.deaf.clear()
        talk.hearAll(home.answer(mapOf("type" to "config/area_registry/list", "id" to 4)), now + 8)
        assertTrue(talk.over)
        assertEquals(listOf("light.cucina", "switch.nascosta", "switch.impostazione"), talk.states!!.map { it.id })
        val light = talk.states!!.first()
        assertEquals("off", light.state)
        assertNull(light.name)
        assertEquals(now + 7, talk.at)
    }

    @Test
    fun `quando una cosa è cambiata, e quando Home Assistant l'ha sentita l'ultima volta`() {
        val home = house()
        home.deaf += "config/area_registry/list"
        val talk = Reading(FakeHome.TOKEN, null)
        play(talk, home)
        fun event(event: Message) = mapOf("type" to "event", "id" to 1, "event" to event)
        // Solo l'ora in cui l'ha sentita: lo stato è quello di prima.
        talk.hear(event(mapOf("c" to mapOf("light.cucina" to mapOf("+" to mapOf("lu" to 7.25))))), now + 1)
        talk.hear(event(mapOf("a" to mapOf("person.uno" to mapOf("s" to "home", "a" to emptyMap<String, Any?>(), "lc" to 3, "lu" to 4.5)))), now + 2)
        talk.hear(event(mapOf("a" to mapOf("person.due" to mapOf("s" to "home", "lc" to 3.0)))), now + 3)
        talk.hear(event(mapOf("a" to mapOf("person.tre" to mapOf("s" to "home", "lc" to "ieri", "lu" to -5)))), now + 4)
        // Cambiato lo stato: tutte e due.
        talk.hear(event(mapOf("c" to mapOf("person.due" to mapOf("+" to mapOf("s" to "not_home", "lc" to 9.5))))), now + 5)
        home.deaf.clear()
        talk.hearAll(home.answer(mapOf("type" to "config/area_registry/list", "id" to 4)), now + 8)
        assertTrue(talk.over)
        val seen = talk.states!!.associate { it.id to listOf(it.changed, it.updated) }
        assertEquals(listOf(1_500L, 7_250L), seen["light.cucina"])
        assertEquals(listOf(3_000L, 4_500L), seen["person.uno"])
        assertEquals(listOf(9_500L, 9_500L), seen["person.due"])
        assertEquals(listOf(null, null), seen["person.tre"])
    }

    @Test
    fun `un Home Assistant che non sa scegliere i domini dà tutto`() {
        val home = house()
        val talk = Reading(FakeHome.TOKEN, null)
        talk.hear(required, now)
        val asked = talk.hear(ok, now)
        val no = mapOf("type" to "result", "id" to asked[0]["id"], "success" to false, "error" to mapOf("code" to "invalid_format"))
        val second = talk.hear(no, now).single()
        assertEquals("subscribe_entities", second["type"])
        assertFalse("include" in second)
        talk.hearAll(home.answer(second))
        asked.drop(1).forEach { talk.hearAll(home.answer(it)) }
        assertTrue(talk.over && !talk.broken)
        assertEquals("quello che non è nella tabella resta fuori lo stesso", 2, listing(talk.states!!, talk.facts!!, now).size)
        // Se dice di no anche a tutto, non c'è altro da provare.
        val stubborn = Reading(FakeHome.TOKEN, null).also { play(it, house().apply { refuses["subscribe_entities"] = "unknown_command" }) }
        assertTrue(stubborn.broken && stubborn.over)
        assertNull(stubborn.states)
    }

    @Test
    fun `gli elenchi anche da un Home Assistant che non sa scegliere i domini`() {
        val home = FakeHome().apply {
            list("todo.spesa", "Spesa", "pane")
            add("light.cucina", "Luce cucina")
        }
        val talk = Gathering(FakeHome.TOKEN)
        talk.hear(required, now)
        val asked = talk.hear(ok, now).single()
        assertEquals(mapOf("domains" to listOf("todo")), asked["include"])
        val no = mapOf("type" to "result", "id" to asked["id"], "success" to false, "error" to mapOf("code" to "invalid_format"))
        val second = talk.hear(no, now).single()
        assertEquals("subscribe_entities", second["type"])
        assertFalse("include" in second)
        talk.hearAll(home.answer(second))
        assertTrue(talk.over && !talk.broken)
        assertEquals(listOf("todo.spesa"), talk.lists!!.map { it.id })
        val stubborn = Gathering(FakeHome.TOKEN).also { play(it, FakeHome().apply { refuses["subscribe_entities"] = "unknown_command" }) }
        assertTrue(stubborn.broken && stubborn.over)
        assertNull(stubborn.lists)
    }

    @Test
    fun `senza un registro non c'è elenco`() {
        for (type in listOf("config/entity_registry/list_for_display", "config/device_registry/list", "config/area_registry/list")) {
            val talk = Reading(FakeHome.TOKEN, null).also { play(it, house().apply { refuses[type] = "unauthorized" }) }
            assertTrue(type, talk.broken)
            assertNull(type, talk.states)
        }
    }

    // Il comando.

    private val light = Raw("light.cucina", "off", mapOf("friendly_name" to "Luce cucina"))

    private fun facts(vararg entries: Pair<String, Entry>, devices: Map<String, Device> = emptyMap(), at: Long = now) =
        Facts(mapOf(*entries), devices, emptyMap(), emptySet(), at)

    private val lightFacts = facts("light.cucina" to Entry(null, null, false))

    private fun thing(raw: Raw, facts: Facts): Thing = listing(listOf(raw), facts, now).single()

    private fun acting(raw: Raw = light, verb: Verb = Verb.ON, facts: Facts = lightFacts, more: Boolean = false) =
        Acting(FakeHome.TOKEN, thing(raw, facts), verb, facts) { if (it.allowed(more)) null else Outcome.NOT_ALLOWED }

    private fun home(vararg raw: Raw) = FakeHome().apply { raw.forEach { states[it.id] = it } }

    @Test
    fun `prima si legge la cosa, poi si manda il servizio, poi la si vede cambiare`() {
        val home = home(light)
        val talk = acting()
        play(talk, home)
        assertEquals(Outcome.DONE, talk.outcome)
        assertEquals("on", talk.fresh!!.now.state)
        assertEquals(Verb.OFF, talk.fresh!!.offer)
        assertEquals(
            listOf(
                mapOf("type" to "auth", "access_token" to FakeHome.TOKEN),
                mapOf("id" to 1, "type" to "subscribe_entities", "entity_ids" to listOf("light.cucina")),
                mapOf("id" to 2, "type" to "call_service", "domain" to "light", "service" to "turn_on", "target" to mapOf("entity_id" to "light.cucina")),
            ),
            home.heard.toList(),
        )
    }

    @Test
    fun `finché non si è letto com'è non parte niente`() {
        val home = home(light).apply { deaf += "subscribe_entities" }
        val talk = acting()
        play(talk, home)
        assertNull(talk.outcome)
        assertFalse(talk.sent)
        // Nemmeno se arriva un cambio senza lo stato di partenza.
        talk.hear(mapOf("type" to "event", "id" to 1, "event" to mapOf("c" to mapOf(light.id to mapOf("+" to mapOf("s" to "off"))))), now)
        assertFalse(talk.sent)
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `un sì di Home Assistant non basta, conta lo stato che si vede`() {
        val talk = acting()
        play(talk, home(light).apply { service = { _, _, _ -> emptyList() } })
        assertTrue(talk.sent)
        assertNull(talk.outcome)
        assertEquals("off", talk.fresh!!.now.state)
        talk.hear(mapOf("type" to "event", "id" to 1, "event" to mapOf("c" to mapOf(light.id to mapOf("+" to mapOf("s" to "unavailable"))))), now + 1)
        assertNull("sparita dopo il comando", talk.outcome)
        assertEquals("unavailable", talk.fresh!!.now.state)
        talk.hear(mapOf("type" to "event", "id" to 1, "event" to mapOf("c" to mapOf(light.id to mapOf("+" to mapOf("s" to "on"))))), now + 2)
        assertEquals(Outcome.DONE, talk.outcome)
        assertEquals(now + 2, talk.fresh!!.at)
    }

    @Test
    fun `se è già così non si manda niente`() {
        val home = home(light.copy(state = "on"))
        val talk = acting()
        play(talk, home)
        assertEquals(Outcome.DONE, talk.outcome)
        assertEquals("on", talk.fresh!!.now.state)
        assertFalse(talk.sent)
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `una cosa che non è più quella non si comanda`() {
        fun check(now: Raw, then: Raw, verb: Verb, title: String, kind: Kind, facts: Facts = facts(then.id to Entry(null, null, false))) {
            val home = home(now)
            val talk = acting(then, verb, facts, more = true)
            play(talk, home)
            assertEquals(title, Outcome.CHANGED, talk.outcome)
            assertEquals(title, talk.fresh!!.title)
            assertEquals(kind, talk.fresh!!.kind)
            assertTrue(home.services.isEmpty())
        }
        val blind = Raw("cover.x", "closed", mapOf("friendly_name" to "Tapparella", "device_class" to "shutter", "supported_features" to 11))
        check(light.copy(attributes = mapOf("friendly_name" to "Altra luce")), light, Verb.ON, "Altra luce", Kind.LIGHT)
        check(blind.copy(attributes = blind.attributes + ("device_class" to "garage")), blind, Verb.OPEN, "Tapparella", Kind.GARAGE)
        check(blind.copy(attributes = blind.attributes - "device_class"), blind, Verb.OPEN, "Tapparella", Kind.DOOR)
        // Anche se il verbo non sarebbe della tabella per quello che è adesso.
        check(blind, blind.copy(attributes = blind.attributes + ("device_class" to "gate")), Verb.OPEN, "Tapparella", Kind.BLIND)
    }

    @Test
    fun `una parola pericolosa nata dopo toglie il tasto`() {
        val plug = Raw("switch.rele", "off", mapOf("friendly_name" to "Relè"))
        val old = facts("switch.rele" to Entry(null, "d", false), devices = mapOf("d" to Device(listOf("Shelly"), null, null)), at = now - 60 * 60_000)
        val home = home(plug).apply {
            entities += mapOf("ei" to "switch.rele", "di" to "d")
            device("d", "Shelly", byUser = "Apricancello")
        }
        val talk = acting(plug, Verb.ON, old, more = true)
        assertTrue(thing(plug, old).allowed(true))
        play(talk, home)
        assertEquals(Outcome.NOT_ALLOWED, talk.outcome)
        assertTrue(talk.fresh!!.guarded)
        assertEquals("i registri di un'ora fa si rileggono prima", "config/entity_registry/list_for_display", home.heard[1]["type"])
        assertTrue(home.services.isEmpty())
        assertEquals(listOf("Apricancello", "Shelly"), talk.facts.devices["d"]!!.names)
    }

    @Test
    fun `prima di un comando che può aprire si rileggono stanze e dispositivi`() {
        val plug = Raw("switch.rele", "off", mapOf("friendly_name" to "Relè"))
        fun old(id: String, minutes: Int) = facts(
            id to Entry("r", "d", false), devices = mapOf("d" to Device(listOf("Shelly"), null, null)), at = now - minutes * 60_000L,
        )
        fun act(raw: Raw, minutes: Int, change: FakeHome.() -> Unit): Pair<Acting, FakeHome> {
            val home = home(raw).apply(change)
            val talk = acting(raw, Verb.ON, old(raw.id, minutes), more = true).also { play(it, home) }
            return talk to home
        }
        val moved: FakeHome.() -> Unit = {
            entities += mapOf("ei" to "switch.rele", "di" to "d", "ai" to "r")
            device("d", "Shelly")
            area("r", "Cancello")
        }
        val renamed: FakeHome.() -> Unit = {
            entities += mapOf("ei" to "switch.rele", "di" to "d")
            device("d", "Shelly", byUser = "Cancello grande")
        }
        val hidden: FakeHome.() -> Unit = { entities += mapOf("ei" to "switch.rele", "hb" to true) }
        for ((change, outcome) in listOf(moved to Outcome.NOT_ALLOWED, renamed to Outcome.NOT_ALLOWED, hidden to Outcome.CHANGED)) {
            for (minutes in listOf(1, 40)) {
                val (talk, home) = act(plug, minutes, change)
                assertEquals(outcome, talk.outcome)
                assertTrue(home.services.isEmpty())
            }
        }
        // Letti meno di un minuto fa vanno bene, o "ferma" dopo "apri" arriverebbe tardi.
        val (soon, quick) = act(plug, 0, moved)
        assertEquals(Outcome.DONE, soon.outcome)
        assertTrue(quick.heard("config/area_registry/list").isEmpty())
        // Per una luce, che la stanza non ferma, valgono un'ora.
        val (lamp, calm) = act(light, 40) {}
        assertEquals(Outcome.DONE, lamp.outcome)
        assertTrue(calm.heard("config/area_registry/list").isEmpty())
    }

    @Test
    fun `una cosa nascosta dopo lascia l'elenco`() {
        val home = home(light).apply { entities += mapOf("ei" to light.id, "hb" to true) }
        val talk = acting(facts = facts(light.id to Entry(null, null, false), at = now - 60 * 60_000))
        play(talk, home)
        assertEquals(Outcome.CHANGED, talk.outcome)
        assertNull(talk.fresh)
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `la cover accanto si legge, e se è un cancello non si comanda niente`() {
        val facts = facts(
            light.id to Entry(null, "d", false), "cover.x" to Entry(null, "d", false), "cover.altrove" to Entry(null, "e", false),
            devices = mapOf("d" to Device(listOf("Shelly"), null, null), "e" to Device(listOf("Altro"), null, null)),
        )
        // Quando si è fatto l'elenco era una tenda.
        val before = listing(listOf(light, Raw("cover.x", "open", mapOf("device_class" to "curtain"))), facts, now).first { it.id == light.id }
        assertTrue(before.allowed(false))
        for ((cover, outcome) in listOf("curtain" to Outcome.DONE, "gate" to Outcome.NOT_ALLOWED, null to Outcome.NOT_ALLOWED)) {
            val home = home(light, Raw("cover.x", "open", mapOf("device_class" to cover)))
            val talk = Acting(FakeHome.TOKEN, before, Verb.ON, facts) { if (it.allowed(false)) null else Outcome.NOT_ALLOWED }
            play(talk, home)
            assertEquals("$cover", outcome, talk.outcome)
            assertEquals(listOf(light.id, "cover.x"), home.heard[1]["entity_ids"])
            assertEquals("$cover", if (outcome == Outcome.DONE) 1 else 0, home.services.size)
        }
        // Se la cover non dice com'è, può essere un cancello.
        val home = home(light)
        val talk = Acting(FakeHome.TOKEN, before, Verb.ON, facts) { if (it.allowed(false)) null else Outcome.NOT_ALLOWED }
        play(talk, home)
        assertEquals(Outcome.NOT_ALLOWED, talk.outcome)
        assertTrue(home.services.isEmpty())
    }

    private fun blind(id: String, vararg parts: String, deviceClass: String? = "shutter") = Raw(
        id, "closed",
        mapOf("friendly_name" to id, "device_class" to deviceClass, "supported_features" to 11, "entity_id" to parts.toList()),
    )

    /** Quello che si è chiesto di guardare, una domanda dopo l'altra. */
    private val FakeHome.watched get() = heard("subscribe_entities").map { it["entity_ids"] }

    private fun known(vararg ids: String) = facts(*ids.map { it to Entry(null, null, false) }.toTypedArray())

    @Test
    fun `di un gruppo si legge anche quello che ha dentro, prima di decidere`() {
        val group = blind("cover.a", "cover.b", "cover.c")
        val inner = blind("cover.c", "cover.d")
        val facts = known("cover.a", "cover.b", "cover.c", "cover.d")
        val home = home(group, blind("cover.b"), inner, blind("cover.d"))
        val before = listing(home.states.values, facts, now).first { it.id == "cover.a" }
        assertTrue(before.allowed(false))
        fun act(home: FakeHome) = Acting(FakeHome.TOKEN, before, Verb.OPEN, facts) { if (it.allowed(false)) null else Outcome.NOT_ALLOWED }
            .also { play(it, home) }
        assertEquals(Outcome.DONE, act(home).outcome)
        assertEquals(listOf("cover.open_cover cover.a"), home.services)
        assertEquals(
            listOf(listOf("cover.a"), listOf("cover.a", "cover.b", "cover.c"), listOf("cover.a", "cover.b", "cover.c", "cover.d")),
            home.watched,
        )
        // Da quando si è fatto l'elenco nel gruppo è entrato il garage, o quello che c'era lo è diventato.
        for (other in listOf(
            home(blind("cover.a", "cover.b", "cover.garage"), blind("cover.b")),
            home(group, blind("cover.b"), blind("cover.c", deviceClass = "garage")),
            home(group, blind("cover.b"), inner, blind("cover.d", deviceClass = null)),
            home(group, blind("cover.b"), inner),
        )) {
            val talk = act(other)
            assertEquals(Outcome.NOT_ALLOWED, talk.outcome)
            assertTrue(talk.fresh!!.guarded)
            assertTrue(other.services.isEmpty())
        }
    }

    @Test
    fun `quello che ha dentro può essere scritto in un altro modo`() {
        val facts = known("switch.a", "switch.b")
        fun act(parts: Any?, vararg others: Raw, key: String = "entity_id"): Acting {
            val group = Raw("switch.a", "off", mapOf("friendly_name" to "Tutte", key to parts))
            return Acting(FakeHome.TOKEN, thing(group.copy(attributes = group.attributes - key), facts), Verb.ON, facts) {
                if (it.allowed(true)) null else Outcome.NOT_ALLOWED
            }.also { play(it, home(group, *others)) }
        }
        val plug = Raw("switch.b", "off")
        for (parts in listOf("switch.b", "switch.b, switch.c", listOf("switch.b"), "all", "", null, 5, listOf(null, "B 2", "Switch.B"), mapOf("a" to 1))) {
            assertEquals("$parts", Outcome.DONE, act(parts, plug).outcome)
        }
        for (parts in listOf("lock.x", "switch.b, lock.x", "switch.b,switch.cancello", listOf("switch.b lock.x"), "Switch.Cancello")) {
            assertEquals("$parts", Outcome.NOT_ALLOWED, act(parts, plug).outcome)
        }
        // I gruppi delle altre integrazioni.
        assertEquals(Outcome.DONE, act(listOf("switch.b"), plug, key = "group_entities").outcome)
        assertEquals(Outcome.NOT_ALLOWED, act(listOf("switch.b", "lock.x"), plug, key = "group_entities").outcome)
    }

    @Test
    fun `di una cosa entrata in un gruppo dopo si chiede dove sta`() {
        val group = Raw("switch.a", "off", mapOf("friendly_name" to "Tutte", "entity_id" to listOf("switch.b")))
        val facts = known("switch.a")
        val before = thing(group.copy(attributes = group.attributes - "entity_id"), facts)
        fun act(home: FakeHome) = Acting(FakeHome.TOKEN, before, Verb.ON, facts) { if (it.allowed(true)) null else Outcome.NOT_ALLOWED }
            .also { play(it, home) }
        fun home(room: String) = home(group, Raw("switch.b", "off", mapOf("friendly_name" to "Relè"))).apply {
            entities += mapOf("ei" to "switch.a")
            entities += mapOf("ei" to "switch.b", "ai" to "r")
            area("r", room)
        }
        val yard = home("Cortile")
        assertEquals(Outcome.DONE, act(yard).outcome)
        assertEquals(1, yard.heard("config/area_registry/list").size)
        assertEquals(listOf(listOf("switch.a"), listOf("switch.a", "switch.b")), yard.watched)
        val gate = home("Cancello")
        assertEquals(Outcome.NOT_ALLOWED, act(gate).outcome)
        assertTrue(gate.services.isEmpty())
        // Mentre si aspettano i registri la cosa può cambiare: non si decide prima, e non si chiede due volte.
        val slow = home("Cortile").apply { deaf += "config/area_registry/list" }
        val talk = act(slow)
        assertTrue(talk.hearAll(slow.become(group.copy(state = "unavailable")) + slow.become(group)).isEmpty())
        assertNull(talk.outcome)
        slow.deaf.clear()
        val queue = ArrayDeque(slow.answer(slow.heard("config/area_registry/list").single()))
        while (queue.isNotEmpty()) talk.hear(queue.removeFirst(), now).forEach { queue += slow.answer(it) }
        assertEquals(Outcome.DONE, talk.outcome)
        assertEquals(1, slow.services.size)
    }

    @Test
    fun `un gruppo dentro l'altro coi registri vecchi, e una cosa che sparisce o cambia mentre si legge`() {
        fun group(id: String, vararg parts: String) = Raw(id, "off", mapOf("friendly_name" to id, "entity_id" to parts.toList()))
        val old = facts(
            *listOf("switch.a", "switch.b", "switch.c").map { it to Entry(null, null, false) }.toTypedArray(), at = now - 120_000,
        )
        fun talk(facts: Facts = old) = Acting(FakeHome.TOKEN, thing(group("switch.a"), facts), Verb.ON, facts) {
            if (it.allowed(true)) null else Outcome.NOT_ALLOWED
        }
        val nested = home(group("switch.a", "switch.b"), group("switch.b", "switch.c"), Raw("switch.c", "off"))
        assertEquals(Outcome.DONE, talk().also { play(it, nested) }.outcome)
        assertEquals(listOf(listOf("switch.a"), listOf("switch.a", "switch.b"), listOf("switch.a", "switch.b", "switch.c")), nested.watched)
        assertEquals(1, nested.heard("config/area_registry/list").size)
        // Di una cosa entrata nel gruppo dopo si sa anche che nel registro non c'è: al prossimo comando non si richiede.
        val joined = home(group("switch.a", "switch.b"), Raw("switch.b", "off"))
        val first = talk(known("switch.a")).also { play(it, joined) }
        assertEquals(Outcome.DONE, first.outcome)
        assertEquals(1, joined.heard("config/area_registry/list").size)
        assertTrue(first.facts.cover(listOf("switch.a", "switch.b"), now))
        // Prima della seconda lettura la cosa se n'è andata: quello che si era visto non vale più.
        val vanishing = home(group("switch.a", "switch.b"), Raw("switch.b", "off"))
        val second = talk(known("switch.a", "switch.b"))
        val asked = second.hearAll(vanishing.greet()).flatMap(vanishing::answer).let { second.hearAll(it) }
        val again = second.hearAll(asked.flatMap(vanishing::answer))
        vanishing.states -= "switch.a"
        assertTrue(second.hearAll(again.flatMap(vanishing::answer)).isEmpty())
        assertEquals(Outcome.UNAVAILABLE, second.outcome)
        // Uno che a ogni lettura ha dentro un'altra cosa non fa leggere per sempre.
        val restless = home(group("switch.a", "switch.b"), Raw("switch.b", "off"), Raw("switch.c", "off"))
        val third = talk(known("switch.a", "switch.b", "switch.c"))
        val queue = ArrayDeque(restless.greet())
        while (queue.isNotEmpty() && restless.watched.size < 9) {
            for (it in third.hear(queue.removeFirst(), now)) {
                if (it["type"] == "subscribe_entities") {
                    restless.states["switch.a"] = group("switch.a", if (restless.watched.size % 2 == 0) "switch.b" else "switch.c")
                }
                queue += restless.answer(it)
            }
        }
        assertEquals(Outcome.DONE, third.outcome)
        assertEquals(3, restless.watched.size)
    }

    @Test
    fun `accanto a quello che ha dentro ci può essere una tapparella, o un cancello`() {
        val group = Raw("switch.a", "off", mapOf("friendly_name" to "Tutte", "entity_id" to listOf("switch.b")))
        val facts = facts(
            "switch.a" to Entry(null, null, false), "switch.b" to Entry(null, "d", false), "cover.c" to Entry(null, "d", false),
            devices = mapOf("d" to Device(listOf("Shelly"), null, null)),
        )
        fun outcome(deviceClass: String): Outcome? {
            val before = thing(group.copy(attributes = group.attributes - "entity_id"), facts)
            val home = home(group, Raw("switch.b", "off"), Raw("cover.c", "closed", mapOf("device_class" to deviceClass)))
            return Acting(FakeHome.TOKEN, before, Verb.ON, facts) { if (it.allowed(true)) null else Outcome.NOT_ALLOWED }
                .also { play(it, home) }.outcome
        }
        assertEquals(Outcome.DONE, outcome("shutter"))
        assertEquals(Outcome.NOT_ALLOWED, outcome("gate"))
    }

    @Test
    fun `una cosa che manca o non risponde`() {
        for (home in listOf(home(), home(light.copy(state = "unavailable")), home(light.copy(state = "unknown")))) {
            val talk = acting()
            play(talk, home)
            assertEquals(Outcome.UNAVAILABLE, talk.outcome)
            assertEquals("unavailable", talk.fresh!!.now.state)
            assertEquals("Luce cucina", talk.fresh!!.title)
            assertNull(talk.fresh!!.offer)
            assertTrue(home.services.isEmpty())
        }
    }

    @Test
    fun `un errore del servizio`() {
        for ((code, outcome) in listOf(
            "home_assistant_error" to Outcome.UNAVAILABLE, "not_found" to Outcome.UNAVAILABLE, "unknown_error" to Outcome.UNAVAILABLE,
            "service_validation_error" to Outcome.NOT_ALLOWED, "unauthorized" to Outcome.NOT_ALLOWED,
        )) {
            val talk = acting()
            play(talk, home(light).apply { refuses["call_service"] = code })
            assertEquals(code, outcome, talk.outcome)
        }
        val talk = acting().also { play(it, home(light).apply { refuses["subscribe_entities"] = "unknown_command" }) }
        assertTrue(talk.broken && !talk.sent)
        assertNull(talk.outcome)
    }

    @Test
    fun `una scena è partita se è cambiata la sua ora`() {
        val scene = Raw("scene.sera", FakeHome.EARLIER, mapOf("friendly_name" to "Sera"))
        val facts = facts(scene.id to Entry(null, null, false))
        val home = home(scene)
        val talk = acting(scene, Verb.RUN, facts, more = true).also { play(it, home) }
        assertEquals(Outcome.DONE, talk.outcome)
        assertEquals(listOf("scene.turn_on scene.sera"), home.services)
        val still = acting(scene, Verb.RUN, facts, more = true).also { play(it, home(scene).apply { service = { raw, _, _ -> listOf(raw) } }) }
        assertTrue(still.sent)
        assertNull("lo stesso stato di prima non dice niente", still.outcome)
    }

    @Test
    fun `una scena o un pulsante mai usati partono, e sono partiti quando compare l'ora`() {
        for ((id, verb) in listOf("scene.sera" to Verb.RUN, "button.riavvia" to Verb.PRESS, "input_button.campanello" to Verb.PRESS)) {
            val never = Raw(id, "unknown", mapOf("friendly_name" to "Cosa"))
            val facts = facts(id to Entry(null, null, false))
            assertEquals(id, verb, thing(never, facts).offer)
            val home = home(never)
            val talk = acting(never, verb, facts, more = true).also { play(it, home) }
            assertEquals(id, Outcome.DONE, talk.outcome)
            assertEquals(id, listOf("${id.substringBefore('.')}.${verb.service} $id"), home.services)
            assertEquals(id, Now(), talk.fresh!!.now)
            val still = acting(never, verb, facts, more = true).also { play(it, home(never).apply { service = { raw, _, _ -> listOf(raw) } }) }
            assertTrue(id, still.sent)
            assertNull("ancora senza ora non dice niente", still.outcome)
        }
    }
}
