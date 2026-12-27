package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** La porta intera, con un telefono e una casa finti: dai messaggi di myGlass a quelli per Home Assistant, e ritorno. */
class HouseTest {
    @get:Rule
    val folder = TemporaryFolder()

    // Dove qualcosa deve arrivare i tempi sono larghi, dove non deve arrivare niente sono brevi: vedi quick().
    private val slow = Times(read = 8_000, act = 8_000, address = 4_000, short = 4_000, quick = 4_000, again = 10, watch = 4_000, watchBlind = 4_000)
    private val quick = Times(read = 150, act = 150, address = 60, short = 40, quick = 4_000, again = 10, watch = 60, watchBlind = 60)

    private val phone = FakePhone()
    private val home = FakeHome()
    private lateinit var house: House

    private val cache get() = File(folder.root, "cache")
    private val keep get() = File(folder.root, "keep")
    private val copyFile get() = File(cache, "myglass-things")

    /** La porta com'è dopo che Android ha chiuso Plancia: si sa solo quello che c'è nei file. */
    private fun open(times: Times = slow) = House(phone, Shelf(cache, keep), times)

    @Before
    fun start() {
        phone.homes[FakePhone.HOME] = home
        house = open()
    }

    private fun light(state: String = "off", name: String = "Luce cucina") {
        home.area("a", "Cucina")
        home.device("d", "Lampada", area = "a")
        home.add("light.cucina", name, state, device = "d")
    }

    private fun act(id: String, verb: String?): String = house.act(id, verb)["result"] as String
    private fun hello(key: String): Any? = house.hello()[key]
    private fun row(id: String): Map<String, Any?> = house.rows().single { it["id"] == id }

    // Gli interruttori.

    @Test
    fun `finché non la si accende la porta non dà niente e non si collega`() {
        light()
        assertEquals(
            mapOf("version" to 1, "what" to "home", "state" to "off", "count" to 0, "stamp" to 0L, "where" to 0, "notes" to "off"),
            house.hello(),
        )
        assertEquals(Outcome.OFF, house.refresh())
        assertEquals(mapOf("result" to "off"), house.act("light.cucina", "on"))
        assertEquals("off", house.lights("a", "on")["result"])
        assertTrue(house.rows().isEmpty())
        house.setMore(true)
        house.setPlain(true)
        house.setWhere(true)
        assertEquals("gli altri da soli non aprono niente", "off", hello("state"))
        assertEquals(0, hello("where"))
        assertEquals(Outcome.OFF, house.refresh(now = true))
        assertTrue(phone.dialed.isEmpty())
    }

    @Test
    fun `spenta di nuovo, la copia non c'è più`() {
        light()
        house.setOn(true)
        assertEquals(Outcome.OK, house.refresh())
        assertTrue(copyFile.exists())
        assertEquals(1, house.rows().size)
        house.setOn(false)
        assertFalse(copyFile.exists())
        assertEquals("off", hello("state"))
        assertTrue(house.rows().isEmpty())
        assertEquals(mapOf("result" to "off"), house.act("light.cucina", "on"))
        house.setOn(true)
        assertEquals("ready", hello("state"))
        assertEquals("quello di prima non torna", 0, hello("count"))
        assertEquals("not_allowed", act("light.cucina", "on"))
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `senza indirizzo, senza token, o con soli http, non è pronta`() {
        house.setOn(true)
        phone.addresses = emptyList()
        assertEquals("not_set_up", hello("state"))
        phone.addresses = listOf(FakePhone.HOME)
        phone.token = ""
        assertEquals("not_set_up", hello("state"))
        assertEquals(Outcome.NOT_SET_UP, house.refresh())
        phone.token = FakeHome.TOKEN
        assertEquals("ready", hello("state"))
        phone.addresses = listOf("http://casa.example:8123")
        assertEquals("not_set_up", hello("state"))
        assertEquals(mapOf("result" to "not_set_up"), house.act("light.cucina", "on"))
        assertTrue(phone.dialed.isEmpty())
        house.setPlain(true)
        assertEquals("ready", hello("state"))
        // Il sì vale per quell'indirizzo: per un altro va detto di nuovo.
        phone.addresses = listOf("http://altro.example:8123")
        assertEquals("not_set_up", hello("state"))
        assertFalse(house.report().plain)
        phone.addresses = listOf("http://casa.example:8123")
        assertEquals("ready", hello("state"))
        house.setPlain(false)
        assertEquals("not_set_up", hello("state"))
    }

    @Test
    fun `quello che si è scelto resta, anche dopo che Plancia è stata chiusa`() {
        light()
        house.setOn(true)
        house.setMore(true)
        house.refresh()
        val hello = house.hello()
        val rows = house.rows()
        house = open()
        assertEquals(hello, house.hello())
        assertEquals(rows, house.rows())
        assertEquals("ready", hello["state"])
        assertEquals(1, hello["count"])
        assertTrue(house.report().run { on && more && !plain && !empty })
        assertEquals("un'altra lettura, troppo presto, non va in rete", Outcome.OK, house.refresh())
        assertEquals(1, phone.dialed.size)
    }

    @Test
    fun `la schermata sa cosa manca`() {
        light()
        house.setOn(true)
        assertTrue(house.report().run { empty && !incomplete && !onlyHttp && !reading })
        phone.addresses = emptyList()
        assertTrue(house.report().run { incomplete && !onlyHttp })
        phone.addresses = listOf("http://casa.example:8123")
        assertTrue("con un indirizzo http non manca niente: c'è un interruttore", house.report().run { !incomplete && onlyHttp })
        phone.token = " "
        assertTrue(house.report().incomplete)
        phone.token = FakeHome.TOKEN
        phone.addresses = listOf("http://casa.example:8123", FakePhone.HOME)
        assertTrue(house.report().run { !incomplete && !onlyHttp })
        house.refresh()
        assertFalse(house.report().empty)
        phone.token = "un altro"
        assertTrue("la copia è di un altro token", house.report().empty)
    }

    // L'elenco.

    @Test
    fun `le righe hanno le colonne del patto`() {
        light()
        home.add("sensor.t", "Temperatura", "21.5", attributes = mapOf("unit_of_measurement" to "°C"))
        home.add("switch.cancello", "Cancello", "on")
        home.add("lock.x", "Porta", "jammed")
        house.setOn(true)
        house.setMore(true)
        val before = phone.time()
        house.refresh()
        val rows = house.rows()
        for (row in rows) {
            assertEquals(COLUMNS.toSet(), row.keys)
            assertEquals(0, row["opens"])
            assertTrue(row["at"] as Long in before..phone.time())
        }
        fun cells(id: String) = row(id).run { COLUMNS.take(10).map(::get) }
        assertEquals(listOf("light.cucina", "Luce cucina", "Cucina", "Lampada", "light", "off", null, null, null, "on"), cells("light.cucina"))
        // La stanza è quella del dispositivo, col suo numero di Home Assistant; Plancia non ha una pagina per lei.
        assertEquals(listOf("Cucina", "a", 0, null, null), row("light.cucina").run { listOf(get("room"), get("room_id"), get("room_opens"), get("level"), get("detail")) })
        assertEquals(listOf(null, null, null), row("sensor.t").run { listOf(get("room"), get("room_id"), get("room_opens")) })
        assertEquals(listOf("sensor.t", "Temperatura", null, null, "sensor", null, 21.5, "°C", null, null), cells("sensor.t"))
        assertEquals(listOf("switch.cancello", "Cancello", null, null, "switch", "on", null, null, "non si comanda da qui", null), cells("switch.cancello"))
        assertEquals(listOf("lock.x", "Porta", null, null, "lock", "jammed", null, null, null, null), cells("lock.x"))
        assertEquals(4, hello("count"))
    }

    @Test
    fun `il numero della copia cambia quando cambia l'elenco`() {
        light()
        house.setOn(true)
        val stamps = ArrayList<Any?>()
        stamps += hello("stamp")
        house.refresh()
        stamps += hello("stamp")
        assertEquals("e se no resta quello", stamps.last(), hello("stamp"))
        house.refresh(now = true)
        stamps += hello("stamp")
        house.setMore(true)
        stamps += hello("stamp")
        house.act("light.cucina", "on")
        stamps += hello("stamp")
        house.setMore(false)
        stamps += hello("stamp")
        assertEquals("$stamps", stamps.size, stamps.toSet().size)
    }

    @Test
    fun `tremila cose, duemila righe`() {
        repeat(1500) { home.add("sensor.s$it", "A $it", "$it") }
        repeat(1500) { home.add("light.l$it", "Z $it") }
        house.setOn(true)
        assertEquals(Outcome.OK, house.refresh())
        assertEquals(3000, hello("count"))
        assertEquals(2000, house.rows().size)
        assertTrue("prima quelle che si comandano", house.rows().take(1500).all { it["kind"] == "light" })
        assertEquals(3000, house.report().read!!.count)
        // Un comando non cambia quante sono.
        assertEquals("done", act("light.l1", "on"))
        assertEquals(3000, hello("count"))
    }

    // Le letture.

    @Test
    fun `tra due letture passano venti secondi`() {
        light()
        house.setOn(true)
        assertEquals(Outcome.OK, house.refresh())
        phone.homes.clear()
        phone.lost += FakePhone.HOME
        phone.ahead += 19_000
        assertEquals("l'esito di prima, senza andare in rete", Outcome.OK, house.refresh())
        assertEquals(1, phone.dialed.size)
        phone.ahead += 2_000
        assertEquals(Outcome.NO_NETWORK, house.refresh())
        assertEquals(3, phone.dialed.size)
        assertEquals("anche se è andata male", Outcome.NO_NETWORK, house.refresh())
        assertEquals(3, phone.dialed.size)
        assertEquals("quello che si sapeva resta", 1, house.rows().size)
        phone.homes[FakePhone.HOME] = home
        phone.lost.clear()
        assertEquals("una mano sulla schermata non aspetta", Outcome.OK, house.refresh(now = true))
        assertEquals(4, phone.dialed.size)
    }

    @Test
    fun `due letture insieme sono una`() {
        light()
        home.deaf += "config/area_registry/list"
        house = open(Times(read = 400, short = 400))
        house.setOn(true)
        val outcomes = java.util.Collections.synchronizedList(ArrayList<Outcome>())
        List(3) { thread { outcomes += house.refresh() } }.forEach { it.join() }
        assertEquals(listOf(Outcome.NO_ANSWER, Outcome.NO_ANSWER, Outcome.NO_ANSWER), outcomes.toList())
        assertEquals(1, phone.dialed.size)
    }

    @Test
    fun `i registri non si rileggono ogni volta`() {
        light()
        house.setOn(true)
        house.refresh()
        assertEquals(1, home.heard("config/entity_registry/list_for_display").size)
        house = open()
        house.refresh(now = true)
        assertEquals("stanno nella copia", 1, home.heard("config/entity_registry/list_for_display").size)
        assertEquals("Cucina", row("light.cucina")["place"])
        phone.ahead += 60 * 60_000
        house.refresh()
        assertEquals(2, home.heard("config/entity_registry/list_for_display").size)
    }

    @Test
    fun `spenta mentre si legge, l'elenco non torna`() {
        light()
        home.deaf += "config/area_registry/list"
        house.setOn(true)
        var outcome: Outcome? = null
        val reading = thread { outcome = house.refresh() }
        waitFor { home.heard("config/area_registry/list").isNotEmpty() }
        assertTrue(house.report().reading)
        house.setOn(false)
        home.deaf.clear()
        phone.lines.last().push(home.answer(home.heard("config/area_registry/list").first()))
        reading.join()
        assertEquals(Outcome.OFF, outcome)
        assertFalse(house.report().reading)
        assertFalse(copyFile.exists())
        house.setOn(true)
        assertTrue(house.rows().isEmpty())
        assertNull("e non è una lettura andata bene", house.report().read)
    }

    @Test
    fun `spenta un istante prima di leggere, la copia non resta`() {
        light()
        house.setOn(true)
        house.refresh()
        phone.ahead += 21_000
        // Gli interruttori sono già stati guardati, la connessione non c'è ancora.
        phone.onTime = { house.setOn(false) }
        assertEquals(Outcome.OFF, house.refresh())
        assertFalse(copyFile.exists())
        house.setOn(true)
        assertTrue(house.rows().isEmpty())
    }

    @Test
    fun `di un comando cominciato prima di un Salva non si dice niente dopo`() {
        light()
        house.setOn(true)
        house.refresh()
        phone.onAccount = { house.forget() }
        assertEquals("la copia non c'è più", "not_allowed", act("light.cucina", "on"))
        assertNull(house.report().act)
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `quello che un comando ha visto mentre si leggeva vale di più`() {
        light()
        house.setOn(true)
        house.refresh()
        home.add("light.nuova", "Nuova")
        home.deaf += "config/area_registry/list"
        val reading = thread { house.refresh(now = true) }
        waitFor { home.heard("config/area_registry/list").size == 2 }
        val line = phone.lines.last()
        phone.ahead += 5
        assertEquals("done", act("light.cucina", "on"))
        home.deaf.clear()
        line.push(home.answer(home.heard("config/area_registry/list").last()))
        reading.join()
        assertEquals("la lettura è finita dopo, ma aveva letto prima", 2, house.rows().size)
        assertEquals("on", row("light.cucina")["state"])
    }

    @Test
    fun `se l'orologio torna indietro, le righe di prima non restano`() {
        light("off")
        phone.ahead += 6 * 60 * 60_000
        house.setOn(true)
        house.refresh()
        // Qualcuno rimette l'ora giusta, e intanto la luce si accende.
        phone.ahead -= 6 * 60 * 60_000
        home.states["light.cucina"] = home.states["light.cucina"]!!.copy(state = "on")
        assertEquals(Outcome.OK, house.refresh())
        assertEquals("on", row("light.cucina")["state"])
        assertTrue(row("light.cucina")["at"] as Long <= phone.time())
    }

    @Test
    fun `dopo un Salva si ricomincia da capo`() {
        light()
        house.setOn(true)
        house.refresh()
        house.act("light.cucina", "on")
        assertTrue(house.report().run { read != null && act != null })
        house.forget()
        assertFalse(copyFile.exists())
        assertTrue(house.report().run { on && empty && read == null && act == null })
        assertEquals(0, hello("count"))
        assertEquals("not_allowed", act("light.cucina", "off"))
        assertEquals("non si aspettano venti secondi", Outcome.OK, house.refresh())
        assertEquals(1, house.rows().size)
    }

    @Test
    fun `la copia è di quegli indirizzi e di quel token`() {
        light()
        house.setOn(true)
        house.refresh()
        phone.token = "un altro"
        assertEquals(0, hello("count"))
        assertTrue(house.rows().isEmpty())
        phone.token = FakeHome.TOKEN
        assertEquals(1, hello("count"))
        phone.addresses = listOf("https://altrove.example")
        assertTrue(house.rows().isEmpty())
        assertEquals("not_allowed", act("light.cucina", "on"))
    }

    // I comandi: ogni riga della tabella.

    private class Case(val id: String, val deviceClass: String?, val state: String, val verb: String, val service: String, val more: Boolean)

    private val table = listOf(
        Case("light.x", null, "off", "on", "light.turn_on", false),
        Case("light.x", null, "on", "off", "light.turn_off", false),
        Case("fan.x", null, "off", "on", "fan.turn_on", false),
        Case("fan.x", null, "on", "off", "fan.turn_off", false),
        Case("cover.x", "awning", "closed", "open", "cover.open_cover", false),
        Case("cover.x", "blind", "open", "close", "cover.close_cover", false),
        Case("cover.x", "curtain", "closed", "open", "cover.open_cover", false),
        Case("cover.x", "shade", "open", "close", "cover.close_cover", false),
        Case("cover.x", "shutter", "opening", "stop", "cover.stop_cover", false),
        Case("media_player.x", null, "playing", "pause", "media_player.media_pause", false),
        Case("media_player.x", null, "paused", "play", "media_player.media_play", false),
        Case("vacuum.x", null, "docked", "start", "vacuum.start", false),
        Case("vacuum.x", null, "cleaning", "dock", "vacuum.return_to_base", false),
        Case("switch.x", null, "off", "on", "switch.turn_on", true),
        Case("switch.x", null, "on", "off", "switch.turn_off", true),
        Case("input_boolean.x", null, "off", "on", "input_boolean.turn_on", true),
        Case("input_boolean.x", null, "on", "off", "input_boolean.turn_off", true),
        Case("climate.x", null, "off", "on", "climate.turn_on", true),
        Case("climate.x", null, "heat", "off", "climate.turn_off", true),
        Case("scene.x", null, FakeHome.EARLIER, "run", "scene.turn_on", true),
        Case("script.x", null, "off", "run", "script.turn_on", true),
        Case("button.x", null, FakeHome.EARLIER, "press", "button.press", true),
        Case("input_button.x", null, FakeHome.EARLIER, "press", "input_button.press", true),
    )

    @Test
    fun `ogni riga della tabella, con e senza il secondo interruttore`() {
        house.setOn(true)
        for (case in table) {
            home.states.clear()
            home.entities.clear()
            home.add(case.id, "Cosa", case.state, case.deviceClass)
            for (more in listOf(false, true)) {
                house.setMore(more)
                house.refresh(now = true)
                home.heard.clear()
                phone.ahead += 61_000
                val name = "${case.id} ${case.verb} ${if (more) "col secondo" else "senza"}"
                val goes = more || !case.more
                assertEquals(name, if (goes) case.verb else null, row(case.id)["verb"])
                assertEquals(name, if (goes) "done" else "not_allowed", act(case.id, case.verb))
                assertEquals(name, if (goes) listOf("${case.service} ${case.id}") else emptyList<String>(), home.services)
                home.states[case.id] = home.states[case.id]!!.copy(state = case.state)
            }
        }
        assertEquals("ci sono tutti i verbi dei tasti: la barra ha le sue prove, sotto", Verb.entries.map { it.code }.toSet() - "level", table.map { it.verb }.toSet())
    }

    @Test
    fun `quello che non si comanda non riceve mai niente`() {
        house.setOn(true)
        house.setMore(true)
        val never = listOf("cover" to "garage", "cover" to "gate", "cover" to "door", "cover" to "window", "cover" to null, "lock" to null,
            "alarm_control_panel" to null, "sensor" to null, "binary_sensor" to null, "binary_sensor" to "door")
        for ((domain, deviceClass) in never) {
            home.states.clear()
            home.entities.clear()
            home.add("$domain.x", "Cosa", "closed", deviceClass)
            // E niente nemmeno sullo stesso dispositivo, se apre.
            home.device("d", "Scatola")
            home.add("$domain.y", "Cosa", "closed", deviceClass, device = "d")
            home.add("light.y", "Luce", device = "d")
            house.refresh(now = true)
            home.heard.clear()
            assertNull(row("$domain.x")["verb"])
            for (verb in Verb.entries) {
                phone.ahead += 61_000
                assertEquals("$domain $deviceClass ${verb.code}", "not_allowed", act("$domain.x", verb.code))
            }
            val opens = !domain.endsWith("sensor")
            assertEquals("$domain $deviceClass", if (opens) "not_allowed" else "done", act("light.y", "on"))
            assertEquals(if (opens) 0 else 1, home.services.size)
        }
    }

    @Test
    fun `una parola pericolosa non si comanda nemmeno col secondo interruttore`() {
        house.setOn(true)
        house.setMore(true)
        home.area("a", "Cancello")
        home.add("switch.rele_2", "Relè 2", area = "a")
        home.add("switch.rele_3", "Relè 3")
        home.add("light.garage", "Luce garage")
        home.add("cover.tapparella", "Tapparella portafinestra", "closed", "shutter")
        house.refresh()
        assertEquals("non si comanda da qui", row("switch.rele_2")["value"])
        assertEquals("not_allowed", act("switch.rele_2", "on"))
        assertEquals("done", act("switch.rele_3", "on"))
        assertEquals("done", act("light.garage", "on"))
        assertEquals("done", act("cover.tapparella", "open"))
        assertEquals(listOf("switch.turn_on switch.rele_3", "light.turn_on light.garage", "cover.open_cover cover.tapparella"), home.services)
    }

    @Test
    fun `spostata nella stanza del cancello non si comanda più, subito`() {
        home.area("a", "Cortile")
        home.device("d", "Shelly", area = "a")
        home.add("switch.rele_2", "Relè 2", device = "d")
        home.add("cover.sala", "Tapparella sala", "closed", "shutter")
        house.setOn(true)
        house.setMore(true)
        house.refresh()
        home.areas.clear()
        home.area("a", "Cancello")
        phone.ahead += 40 * 60_000
        assertEquals(Outcome.OK, house.refresh())
        assertEquals("i registri dell'elenco hanno ancora meno di un'ora", "on", row("switch.rele_2")["verb"])
        assertEquals("not_allowed", act("switch.rele_2", "on"))
        assertNull(row("switch.rele_2")["verb"])
        assertEquals("Cancello", row("switch.rele_2")["place"])
        // Un comando dopo l'altro non li rilegge ogni volta.
        assertEquals("done", act("cover.sala", "open"))
        phone.ahead += 1_000
        assertEquals("done", act("cover.sala", "close"))
        assertEquals(2, home.heard("config/area_registry/list").size)
        assertEquals(listOf("cover.open_cover cover.sala", "cover.close_cover cover.sala"), home.services)
    }

    @Test
    fun `un gruppo di tapparelle col garage dentro non è una tapparella`() {
        fun group(vararg parts: String) = mapOf("entity_id" to parts.toList())
        home.add("cover.sala", "Tapparella sala", "closed", "shutter")
        home.add("cover.garage", "Basculante", "closed", "garage")
        home.add("cover.tutte", "Tutte", "closed", "shutter", attributes = group("cover.sala", "cover.garage"))
        home.add("cover.giorno", "Zona giorno", "closed", "shutter", attributes = group("cover.sala"))
        house.setOn(true)
        house.refresh()
        assertNull(row("cover.tutte")["verb"])
        assertEquals("non si comanda da qui", row("cover.tutte")["value"])
        assertEquals("not_allowed", act("cover.tutte", "open"))
        assertEquals("done", act("cover.giorno", "open"))
        // Il garage entra in un gruppo che nella copia ha ancora il tasto.
        val before = home.states["cover.giorno"]!!
        home.states["cover.giorno"] = before.copy(state = "closed", attributes = before.attributes + group("cover.sala", "cover.garage"))
        assertEquals("stop", row("cover.giorno")["verb"])
        phone.ahead += 1_000
        assertEquals("not_allowed", act("cover.giorno", "open"))
        assertNull("e adesso lo sa anche lei", row("cover.giorno")["verb"])
        assertEquals(listOf("cover.open_cover cover.giorno"), home.services)
    }

    @Test
    fun `una cosa che non è nell'elenco, e un verbo che non esiste`() {
        light()
        house.setOn(true)
        house.refresh()
        home.add("light.nuova", "Mai letta")
        val dialed = phone.dialed.size
        assertEquals(mapOf("result" to "not_allowed"), house.act("light.nuova", "on"))
        assertEquals("not_allowed", act("", "on"))
        assertEquals("not_allowed", house.act(null, null)["result"])
        for (verb in listOf("toggle", "ON", "turn_on", "", null)) assertEquals("$verb", "not_allowed", act("light.cucina", verb))
        assertEquals("senza andare in rete", dialed, phone.dialed.size)
        assertEquals("un verbo di un'altra riga", "not_allowed", act("light.cucina", "open"))
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `un verbo della tabella vale anche se non è quello offerto adesso`() {
        home.add("cover.x", "Tapparella", "closed", "shutter")
        house.setOn(true)
        house.refresh()
        assertEquals("open", row("cover.x")["verb"])
        // Intanto qualcuno la sta aprendo: "ferma" è quello che c'era scritto sul tasto di un altro momento.
        home.states["cover.x"] = home.states["cover.x"]!!.copy(state = "opening")
        assertEquals("done", act("cover.x", "stop"))
        assertEquals(listOf("cover.stop_cover cover.x"), home.services)
    }

    @Test
    fun `già così, e com'è adesso`() {
        light("off")
        house.setOn(true)
        house.refresh()
        home.states["light.cucina"] = home.states["light.cucina"]!!.copy(state = "on")
        val reply = house.act("light.cucina", "on")
        assertEquals("done", reply["result"])
        assertEquals("on", reply["state"])
        assertEquals("off", reply["verb"])
        assertEquals(setOf("result", "state", "number", "unit", "value", "verb", "level", "detail", "at"), reply.keys)
        assertTrue(home.services.isEmpty())
        assertEquals("la copia lo sa", "on", row("light.cucina")["state"])
        house = open()
        assertEquals("anche dopo", "on", row("light.cucina")["state"])
    }

    @Test
    fun `un nome cambiato non si comanda, e la copia si aggiorna`() {
        light()
        house.setOn(true)
        house.refresh()
        home.states["light.cucina"] = home.states["light.cucina"]!!.let { it.copy(attributes = it.attributes + ("friendly_name" to "Luce sala")) }
        assertEquals("changed", act("light.cucina", "on"))
        assertEquals("Luce sala", row("light.cucina")["title"])
        assertTrue(home.services.isEmpty())
        phone.ahead += 1_000
        assertEquals("la volta dopo va", "done", act("light.cucina", "on"))
        assertEquals(1, home.services.size)
    }

    @Test
    fun `non disponibile, e presa ma non vista cambiare`() {
        light()
        home.add("light.rotta", "Rotta", "unavailable")
        house.setOn(true)
        house.refresh()
        assertNull(row("light.rotta")["verb"])
        assertEquals("unavailable", act("light.rotta", "on"))
        assertTrue(home.services.isEmpty())
        home.service = { _, _, _ -> emptyList() }
        house = open(Times(watch = 80))
        val start = phone.uptime()
        val reply = house.act("light.cucina", "on")
        assertEquals("sent", reply["result"])
        assertEquals("off", reply["state"])
        assertTrue(phone.uptime() - start >= 80)
        assertEquals(Outcome.SENT, house.report().act!!.outcome)
    }

    @Test
    fun `una scena e un pulsante mai usati hanno il loro tasto, e sono partiti quando compare l'ora`() {
        home.add("scene.sera", "Sera", "unknown")
        home.add("input_button.buonanotte", "Buonanotte", "unknown")
        house.setOn(true)
        house.setMore(true)
        house.refresh()
        fun cells(id: String) = row(id).run { COLUMNS.take(10).map(::get) }
        assertEquals(listOf("scene.sera", "Sera", null, null, "scene", null, null, null, null, "run"), cells("scene.sera"))
        assertEquals(listOf("input_button.buonanotte", "Buonanotte", null, null, "button", null, null, null, null, "press"), cells("input_button.buonanotte"))
        assertEquals("done", act("scene.sera", "run"))
        phone.ahead += 61_000
        assertEquals("done", act("input_button.buonanotte", "press"))
        assertEquals(listOf("scene.turn_on scene.sera", "input_button.press input_button.buonanotte"), home.services)
    }

    @Test
    fun `se la linea cade`() {
        light()
        house.setOn(true)
        house.refresh()
        // Dopo il comando: è partito, e non si sa.
        home.service = { _, _, _ -> phone.lines.last().drop(); emptyList() }
        assertEquals("sent", act("light.cucina", "on"))
        // Prima di sapere com'è, o proprio mentre lo si manda: non è partito niente.
        home.service = { _, _, _ -> error("non deve arrivare") }
        home.deaf += "subscribe_entities"
        for ((asked, end) in listOf<Pair<Int, (FakeLine) -> Unit>>(
            3 to { it.drop() },
            4 to { it.cut = true; it.push(home.answer(home.heard("subscribe_entities").last())) },
        )) {
            phone.ahead += 1_000
            home.deaf += "subscribe_entities"
            thread {
                waitFor { home.heard("subscribe_entities").size == asked }
                home.deaf.clear()
                end(phone.lines.last())
            }
            assertEquals("no_answer", act("light.cucina", "on"))
        }
    }

    @Test
    fun `un comando alla volta, e non troppi`() {
        light()
        home.add("light.altra", "Altra")
        house.setOn(true)
        house.refresh()
        val holding = CountDownLatch(1)
        val free = CountDownLatch(1)
        home.service = { raw, _, _ ->
            holding.countDown()
            free.await(10, TimeUnit.SECONDS)
            listOf(raw.copy(state = "on"))
        }
        var first = ""
        val acting = thread { first = act("light.cucina", "on") }
        assertTrue(holding.await(10, TimeUnit.SECONDS))
        assertEquals("busy", act("light.altra", "on"))
        assertEquals("ma una lettura può correre insieme", Outcome.OK, house.refresh(now = true))
        free.countDown()
        acting.join()
        assertEquals("done", first)
        assertEquals("la lettura non ha coperto quello che il comando ha visto", "on", row("light.cucina")["state"])

        phone.ahead += 61_000
        assertEquals("done", act("light.cucina", "on"))
        assertEquals("la stessa cosa, troppo presto", "busy", act("light.cucina", "off"))
        assertEquals("non è quello che è successo", Outcome.DONE, house.report().act!!.outcome)
        repeat(19) {
            phone.ahead += 1_100
            assertEquals("$it", "done", act("light.altra", "on"))
        }
        phone.ahead += 1_100
        assertEquals("il ventunesimo in un minuto", "busy", act("light.altra", "on"))
        phone.ahead += 40_000
        assertEquals("done", act("light.altra", "on"))
    }

    @Test
    fun `gli interruttori si guardano quando si decide`() {
        light()
        home.add("switch.x", "Presa")
        house.setOn(true)
        house.setMore(true)
        house.refresh()
        fun whileConnecting(id: String, change: () -> Unit): Map<String, Any?> {
            home.deaf += "subscribe_entities"
            home.heard.clear()
            var result = emptyMap<String, Any?>()
            val acting = thread { result = house.act(id, "on") }
            waitFor { home.heard("subscribe_entities").isNotEmpty() }
            change()
            home.deaf.clear()
            phone.lines.last().push(home.answer(home.heard("subscribe_entities").first()))
            acting.join()
            return result
        }
        val plug = whileConnecting("switch.x") { house.setMore(false) }
        assertEquals("not_allowed", plug["result"])
        assertNull(plug["verb"])
        assertEquals("nemmeno com'è", mapOf("result" to "off"), whileConnecting("light.cucina") { house.setOn(false) })
        assertTrue(home.services.isEmpty())
        assertFalse("e la copia non torna", copyFile.exists())
    }

    // La strada, e la chiave di casa.

    private val http = "http://casa.example:8123"
    private val also = "https://altro.example"

    @Test
    fun `con un https la chiave non va mai in chiaro`() {
        light()
        phone.addresses = listOf(http, FakePhone.HOME)
        phone.homes[http] = home
        phone.homes.remove(FakePhone.HOME)
        house = open(quick)
        house.setOn(true)
        house.setPlain(true)
        assertEquals(Outcome.NO_ANSWER, house.refresh())
        assertEquals(listOf(FakePhone.HOME), phone.dialed.toList())
        phone.lost += FakePhone.HOME
        assertEquals(Outcome.NO_NETWORK, house.refresh(now = true))
        assertTrue(phone.dialed.all { it == FakePhone.HOME })
        assertTrue("all'http non è arrivato niente", home.heard.isEmpty())
    }

    @Test
    fun `con soli http si va solo dalla rete che si è guardata, mai da quella cellulare`() {
        light()
        phone.addresses = listOf(http)
        phone.homes[http] = home
        house.setOn(true)
        house.setPlain(true)
        phone.net = Net(5, near = false)
        assertEquals(Outcome.NO_NETWORK, house.refresh())
        assertTrue(phone.dialed.isEmpty())
        phone.net = Net(6, near = true)
        assertEquals(Outcome.OK, house.refresh(now = true))
        assertEquals("la connessione è legata a quella rete", listOf("$http solo 6"), phone.dialed.toList())
        assertEquals("done", act("light.cucina", "on"))
        phone.net = Net(5, near = false)
        phone.ahead += 1_000
        assertEquals("no_network", act("light.cucina", "off"))
        assertEquals(2, phone.dialed.size)
    }

    @Test
    fun `un token rifiutato non si riprova lì per un'ora`() {
        light()
        phone.token = "sbagliato"
        house.setOn(true)
        assertEquals(Outcome.REFUSED, house.refresh())
        phone.ahead += 30_000
        assertEquals(Outcome.REFUSED, house.refresh())
        house = open()
        assertEquals("anche se Plancia è stata chiusa", Outcome.REFUSED, house.refresh(now = true))
        assertEquals(1, home.heard("auth").size)
        phone.net = Net(2, near = false)
        house.refresh(now = true)
        assertEquals("un'altra rete", 2, home.heard("auth").size)
        house.refresh(now = true)
        assertEquals(2, home.heard("auth").size)
        phone.ahead += 60 * 60_000
        house.refresh()
        assertEquals("un'ora dopo", 3, home.heard("auth").size)
        house.forget()
        house.refresh()
        assertEquals("dopo un Salva", 4, home.heard("auth").size)
        phone.token = FakeHome.TOKEN
        house.forget()
        assertEquals(Outcome.OK, house.refresh())
    }

    @Test
    fun `un rifiuto che arriva dopo un Salva non è del token nuovo`() {
        light()
        house.setOn(true)
        house.refresh()
        // In Home Assistant il token è stato tolto, e ce n'è uno nuovo.
        val after = FakeHome("chiave-nuova").apply { add("light.cucina", "Luce cucina") }
        phone.homes[FakePhone.HOME] = after
        for (late in listOf({ house.refresh(now = true) }, { house.act("light.cucina", "on") })) {
            phone.token = FakeHome.TOKEN
            house.forget()
            phone.homes[FakePhone.HOME] = home
            house.refresh(now = true)
            phone.homes[FakePhone.HOME] = after
            after.heard.clear()
            after.deaf += "auth"
            val old = thread { late() }
            waitFor { after.heard("auth").isNotEmpty() }
            // Una mano incolla quello nuovo e preme Salva, e solo adesso arriva il no a quello di prima.
            phone.token = "chiave-nuova"
            house.forget()
            after.deaf.clear()
            phone.lines.last().push(after.answer(after.heard("auth").first()))
            old.join()
            assertTrue("non se ne parla nemmeno sulla schermata", house.report().run { read == null && act == null })
            assertEquals(Outcome.OK, house.refresh(now = true))
            assertEquals(1, house.rows().size)
        }
    }

    @Test
    fun `a un rifiuto da http non si crede`() {
        phone.addresses = listOf(http)
        phone.homes[http] = home
        phone.token = "sbagliato"
        house.setOn(true)
        house.setPlain(true)
        assertEquals("può essere la casa di un altro", Outcome.NO_ANSWER, house.refresh())
        assertEquals(Outcome.NO_ANSWER, house.refresh(now = true))
        assertEquals("e non si ricorda", 2, home.heard("auth").size)
    }

    @Test
    fun `due indirizzi https, prima quello che ha risposto`() {
        light()
        phone.addresses = listOf(FakePhone.HOME, also)
        phone.homes.clear()
        phone.homes[also] = home
        house = open(Times(read = 4_000, address = 60, short = 4_000))
        house.setOn(true)
        assertEquals(Outcome.OK, house.refresh())
        assertEquals(listOf(FakePhone.HOME, also), phone.dialed.toList())
        assertEquals(Outcome.OK, house.refresh(now = true))
        assertEquals(listOf(FakePhone.HOME, also, also), phone.dialed.toList())
        assertTrue("ogni connessione è stata chiusa", phone.lines.all { it.closed })
    }

    @Test
    fun `la rete appena sveglia si riprova una volta`() {
        light()
        house.setOn(true)
        phone.net = null
        assertEquals(Outcome.NO_NETWORK, house.refresh())
        assertTrue(phone.dialed.isEmpty())
        phone.net = Net(1, true)
        phone.lost += FakePhone.HOME
        assertEquals(Outcome.NO_NETWORK, house.refresh(now = true))
        assertEquals("due tentativi", 2, phone.dialed.size)
        // La rete arriva tra il primo e il secondo.
        house = open(Times(again = 300))
        thread {
            waitFor { phone.dialed.size == 3 }
            phone.lost.clear()
        }
        assertEquals(Outcome.OK, house.refresh(now = true))
        assertEquals(4, phone.dialed.size)
    }

    @Test
    fun `se casa non risponde non si riprova, e la volta dopo si aspetta meno`() {
        light()
        house.setOn(true)
        house.refresh()
        phone.homes.clear()
        house = open(Times(read = 300, act = 300, short = 100, quick = 0))
        fun took(block: () -> Unit): Long {
            val start = phone.uptime()
            block()
            return phone.uptime() - start
        }
        assertTrue(took { assertEquals(Outcome.NO_ANSWER, house.refresh(now = true)) } in 290..2_000)
        assertEquals(2, phone.dialed.size)
        for (again in listOf({ assertEquals(Outcome.NO_ANSWER, house.refresh(now = true)) }, { assertEquals("no_answer", act("light.cucina", "on")) })) {
            val short = took(again)
            assertTrue("$short", short in 90..280)
        }
        phone.ahead += 2 * 60_000
        assertTrue(took { assertEquals("no_answer", act("light.cucina", "off")) } in 290..2_000)
    }

    @Test
    fun `se dopo casa ha risposto, si aspetta di nuovo quanto serve`() {
        light()
        house.setOn(true)
        house.refresh()
        val none = HashMap<String, FakeHome>()
        val here = HashMap(phone.homes)
        house = open(Times(read = 500, act = 500, short = 100, quick = 0, again = 10))
        fun at(homes: Map<String, FakeHome>, block: () -> Unit): Long {
            phone.homes.clear()
            phone.homes.putAll(homes)
            phone.ahead += 1_000
            val start = phone.uptime()
            block()
            return phone.uptime() - start
        }
        fun act() = assertEquals("no_answer", act("light.cucina", "on"))
        fun read(outcome: Outcome) = assertEquals(outcome, house.refresh(now = true))
        at(none, ::act)
        assertTrue("subito dopo si aspetta poco", at(none, ::act) in 90..450)
        at(here) { read(Outcome.OK) }
        assertTrue("ma non se intanto una lettura è riuscita", at(none, ::act) in 490..4_000)
        // Lo stesso al contrario: una lettura a vuoto, poi un comando riuscito.
        at(none) { read(Outcome.NO_ANSWER) }
        at(here) { assertEquals("done", act("light.cucina", "on")) }
        assertTrue(at(none) { read(Outcome.NO_ANSWER) } in 490..4_000)
        // Un no detto senza collegarsi non dice che casa risponde.
        at(here) { assertEquals("not_allowed", act("light.mai_vista", "on")) }
        assertTrue(at(none) { read(Outcome.NO_ANSWER) } in 90..450)
    }

    // Le barre, le stanze e le persone.

    private fun bytesOf(value: Double): List<Byte> = java.nio.ByteBuffer.allocate(8).putDouble(value).array().toList()

    @Test
    fun `una barra si regola col numero, e solo dove la cosa lo sa fare`() {
        home.area("a", "Cucina")
        home.add("light.isola", "Isola", "off", area = "a", attributes = mapOf("supported_color_modes" to listOf("brightness")))
        home.add("light.pensile", "Pensile", "off", area = "a", attributes = mapOf("supported_color_modes" to listOf("onoff")))
        home.add("media_player.radio", "Radio", "playing", features = 1 or 4 or 16384, area = "a",
            attributes = mapOf("volume_level" to 0.3, "media_title" to "Maree di vetro", "media_artist" to "Banda Nebbiolina"))
        house.setOn(true)
        house.refresh()
        assertEquals(0, row("light.isola")["level"])
        assertNull("una luce che non si abbassa ha solo il tasto", row("light.pensile")["level"])
        assertEquals("on", row("light.pensile")["verb"])
        assertEquals(30, row("media_player.radio")["level"])
        assertEquals("Maree di vetro · Banda Nebbiolina", row("media_player.radio")["detail"])
        val reply = house.act("light.isola", "level", 40)
        assertEquals(listOf("done", "on", 40, "off"), listOf(reply["result"], reply["state"], reply["level"], reply["verb"]))
        assertEquals("media_player.volume_set media_player.radio volume_level=0.55", house.act("media_player.radio", "level", 55).let { home.services.last() })
        phone.ahead += 1_000
        assertEquals("a 0 si spegne", "done", house.act("light.isola", "level", 0)["result"])
        assertEquals(
            listOf("light.turn_on light.isola brightness_pct=40", "media_player.volume_set media_player.radio volume_level=0.55", "light.turn_off light.isola"),
            home.services,
        )
        assertEquals("la copia lo sa", 0, row("light.isola")["level"])
        assertEquals(55, row("media_player.radio")["level"])
        phone.ahead += 1_000
        assertEquals("già lì: non si manda niente", "done", house.act("media_player.radio", "level", 55)["result"])
        // Senza barra, col numero sbagliato o di un altro tipo, o un numero con un tasto: niente.
        val wrong = listOf("light.pensile" to 40, "light.isola" to 101, "light.isola" to -1, "light.isola" to null, "light.isola" to "40",
            "light.isola" to 40L, "light.isola" to 40.0)
        for ((id, level) in wrong) {
            phone.ahead += 1_000
            assertEquals("$id $level", "not_allowed", house.act(id, "level", level)["result"])
        }
        assertEquals("not_allowed", house.act("light.isola", "on", 40)["result"])
        assertEquals(3, home.services.size)
    }

    @Test
    fun `le luci di una stanza, con un comando solo`() {
        home.area("a", "Cucina")
        home.area("b", "Sala")
        home.add("light.isola", "Isola", "off", area = "a", attributes = mapOf("supported_color_modes" to listOf("brightness")))
        home.add("light.pensile", "Pensile", "on", area = "a", attributes = mapOf("supported_color_modes" to listOf("onoff")))
        home.add("light.rotta", "Rotta", "unavailable", area = "a")
        home.add("light.sala", "Sala", "off", area = "b")
        home.add("switch.cucina", "Presa cucina", "off", area = "a")
        // Sul dispositivo che apre il garage, anche se è nella stessa stanza: mai.
        home.device("g", "Apriporta", area = "a")
        home.add("cover.garage", "Garage", "closed", "garage", device = "g")
        home.add("light.apriporta", "Luce apriporta", "off", device = "g")
        house.setOn(true)
        house.setMore(true)
        house.refresh()
        assertEquals(listOf("Cucina", "a"), row("light.isola").run { listOf(get("room"), get("room_id")) })
        fun targets() = home.heard("call_service").last().let { call -> ((call["target"] as Map<*, *>)["entity_id"] as List<*>).toSet() }
        val on = house.lights("a", "on")
        assertEquals("done", on["result"])
        assertTrue(on["at"] as Long in phone.time() - 1_000..phone.time())
        assertEquals("una chiamata sola, per quella che non era già accesa", listOf("light.turn_on light.isola"), home.services)
        phone.ahead += 1_000
        assertEquals("done", house.lights("a", "level", 30)["result"])
        assertEquals("quella che si abbassa va a quel punto, quella che non si abbassa è già accesa", "light.turn_on light.isola brightness_pct=30", home.services.last())
        phone.ahead += 1_000
        assertEquals("done", house.lights("a", "off")["result"])
        assertEquals(setOf("light.isola", "light.pensile"), targets())
        assertEquals(3, home.services.size)
        assertEquals("la copia lo sa", listOf("off", "off", 0), listOf(row("light.isola")["state"], row("light.pensile")["state"], row("light.isola")["level"]))
        assertEquals(listOf("off", "off", "off"), listOf(row("light.sala")["state"], row("switch.cucina")["state"], row("light.apriporta")["state"]))
        phone.ahead += 1_000
        assertEquals("già spente: niente da mandare", "done", house.lights("a", "off")["result"])
        phone.ahead += 1_000
        assertEquals("done", house.lights("a", "level", 0)["result"])
        assertEquals(3, home.services.size)
        // Una stanza senza luci, una le cui luci non si comandano, verbi e numeri che non vanno.
        home.area("c", "Cantina")
        home.add("light.cantina", "Cantina", "unavailable", area = "c")
        house.refresh(now = true)
        phone.ahead += 1_000
        assertEquals("changed", house.lights("z", "on")["result"])
        assertEquals("not_allowed", house.lights("c", "on")["result"])
        for ((verb, level) in listOf("play" to null, "level" to null, "level" to 101, "on" to 30, "toggle" to null, null to null)) {
            phone.ahead += 1_000
            assertEquals("$verb $level", "not_allowed", house.lights("a", verb, level)["result"])
        }
        assertEquals(3, home.services.size)
        house.setOn(false)
        assertEquals("off", house.lights("a", "on")["result"])
    }

    @Test
    fun `una luce spostata in un'altra stanza non si accende con quella di prima`() {
        home.area("a", "Cucina")
        home.area("b", "Sala")
        home.add("light.isola", "Isola", "off", area = "a")
        home.add("light.pensile", "Pensile", "off", area = "a")
        house.setOn(true)
        house.refresh()
        home.entities.replaceAll { if (it["ei"] == "light.pensile") it + ("ai" to "b") else it }
        // Dopo un minuto i registri si rileggono: la luce è già nell'altra stanza.
        phone.ahead += 61_000
        assertEquals("done", house.lights("a", "on")["result"])
        assertEquals(listOf("light.turn_on light.isola"), home.services)
        assertEquals("b", row("light.pensile")["room_id"])
        assertEquals("la copia lo sa", "Sala", row("light.pensile")["room"])
        // Un comando dopo l'altro non li rilegge ogni volta.
        phone.ahead += 1_000
        house.lights("a", "off")
        assertEquals(2, home.heard("config/area_registry/list").size)
    }

    @Test
    fun `chi vive in casa si vede, e non si comanda`() {
        home.area("a", "Cucina")
        home.add("person.ginevra", "Ginevra", "Palestra", area = "a")
        home.add("person.ottavio", "Ottavio", "home")
        house.setOn(true)
        house.setMore(true)
        house.refresh()
        // Con l'interruttore apposta spento, di una persona va solo il nome.
        assertEquals(0, hello("where"))
        assertEquals(listOf("Ginevra", "person", null, null, null, null), row("person.ginevra").run { listOf(get("title"), get("kind"), get("place"), get("state"), get("value"), get("since")) })
        assertNull(row("person.ottavio")["state"])
        val stamp = hello("stamp")
        house.setWhere(true)
        assertEquals(1, hello("where"))
        assertNotEquals("myGlass sa che deve rileggere", stamp, hello("stamp"))
        val ginevra = row("person.ginevra")
        assertEquals(listOf("person", "away", "Palestra", null, null, null), ginevra.run { listOf(get("kind"), get("state"), get("value"), get("verb"), get("level"), get("room")) })
        assertEquals("da quando è lì", 1_500L, ginevra["since"])
        assertEquals("home", row("person.ottavio")["state"])
        assertEquals("not_allowed", act("person.ginevra", "on"))
        phone.ahead += 1_000
        assertEquals("e la risposta non dice com'è", mapOf("result" to "not_allowed"), house.act("person.ginevra", "level", 10))
        assertTrue(home.services.isEmpty())
        // Sul disco solo se è a casa o fuori: una Plancia riaperta non sa la zona né da quando, finché non rilegge.
        assertFalse(String(copyFile.readBytes()).contains("Palestra"))
        house = open()
        assertEquals(listOf("away", null, null), row("person.ginevra").run { listOf(get("state"), get("value"), get("since")) })
        house.refresh(now = true)
        assertEquals(listOf("away", "Palestra", 1_500L), row("person.ginevra").run { listOf(get("state"), get("value"), get("since")) })
    }

    @Test
    fun `a una myGlass che non sa cos'è una persona chi vive in casa non va, nemmeno nel conto`() {
        light()
        home.add("person.ginevra", "Ginevra", "Palestra")
        house.setOn(true)
        house.setWhere(true)
        house.refresh()
        assertEquals(setOf("light.cucina", "person.ginevra"), house.rows().map { it["id"] }.toSet())
        assertEquals(2, hello("count"))
        // Una myGlass di prima della 0.7.0 ne farebbe una cosa qualsiasi, col nome e sotto «In casa».
        assertEquals(listOf("light.cucina"), house.rows(people = false).map { it["id"] })
        assertEquals(1, house.hello(people = false)["count"])
        assertEquals("il resto è lo stesso", house.hello() - "count", house.hello(people = false) - "count")
    }

    @Test
    fun `dov'è chi vive in casa, solo con l'interruttore apposta e mai sul disco`() {
        home.add("person.ginevra", "Ginevra", "Palestra", attributes = mapOf("latitude" to 45.070312, "longitude" to 7.686856))
        home.add("person.ottavio", "Ottavio", "home")
        house.setOn(true)
        house.refresh()
        // Spento, dov'è non c'è.
        assertEquals(0, hello("where"))
        assertFalse(house.report().where)
        assertEquals(listOf(null, null, null), row("person.ginevra").run { listOf(get("lat"), get("lon"), get("updated")) })
        val stamp = hello("stamp")
        house.setWhere(true)
        assertTrue(house.report().where)
        assertEquals("le righe dicono subito se è a casa o fuori, e dove si trova dopo una lettura", 1, hello("where"))
        assertEquals("away", row("person.ginevra")["state"])
        assertNull(row("person.ginevra")["lat"])
        house.refresh(now = true)
        assertEquals(1, hello("where"))
        assertNotEquals("myGlass sa che deve rileggere", stamp, hello("stamp"))
        assertEquals(listOf(45.070312, 7.686856, 1_500L), row("person.ginevra").run { listOf(get("lat"), get("lon"), get("updated")) })
        assertNull("a casa, ma Home Assistant non dice dove", row("person.ottavio")["lat"])
        // Sul disco mai: né nella copia né altrove, e una Plancia riaperta non lo sa finché non rilegge.
        val files = (cache.walk() + keep.walk()).filter { it.isFile }.map { it.readBytes().toList() }.toList()
        for (value in listOf(45.070312, 7.686856)) for (file in files) assertFalse(file.windowed(8).any { it == bytesOf(value) })
        for (file in files) assertFalse(String(file.toByteArray()).contains("45.07"))
        house = open()
        assertEquals(1, hello("where"))
        assertNull(row("person.ginevra")["lat"])
        house.refresh(now = true)
        assertEquals(1, hello("where"))
        assertEquals(45.070312, row("person.ginevra")["lat"])
        // Spento, va via anche dalla memoria, e della persona va solo il nome; riacceso, torna con la lettura dopo.
        val before = hello("stamp")
        house.setWhere(false)
        assertEquals(0, hello("where"))
        assertNotEquals(before, hello("stamp"))
        assertEquals(listOf("Ginevra", null, null, null), row("person.ginevra").run { listOf(get("title"), get("state"), get("value"), get("lat")) })
        house.setWhere(true)
        assertNull(row("person.ginevra")["lat"])
        house.refresh(now = true)
        assertEquals(45.070312, row("person.ginevra")["lat"])
        // Con la porta spenta e riaccesa, o dopo un Salva, nemmeno.
        house.setOn(false)
        house.setOn(true)
        assertEquals(0, hello("count"))
        house.refresh(now = true)
        assertEquals(45.070312, row("person.ginevra")["lat"])
        house.forget()
        house.refresh(now = true)
        assertEquals(45.070312, row("person.ginevra")["lat"])
        phone.token = "un altro"
        assertTrue(house.rows().isEmpty())
    }

    // Il log, e i file.

    @Test
    fun `nel log e nelle note non c'è nessun nome`() {
        val secrets = listOf("Zanzibar", "Quokka", "Xilofono", "Wombat", "ornitorinco", FakeHome.TOKEN, "chiave-sbagliata", "casa.example",
            "altro.example", "8123", "Gazzella", "Pozzanghera", "45.12", "7.65")
        home.area("a", "Zanzibar")
        home.device("d", "Quokka", area = "a")
        home.add("light.ornitorinco", "Xilofono", device = "d")
        home.add("switch.ornitorinco_cancello", "Wombat")
        home.add("person.ornitorinco", "Gazzella", "Pozzanghera", attributes = mapOf("latitude" to 45.123456, "longitude" to 7.654321))
        house.setOn(true)
        house.setMore(true)
        house.setWhere(true)
        house.refresh()
        assertEquals(45.123456, row("person.ornitorinco")["lat"])
        assertEquals("done", house.lights("a", "level", 30)["result"])
        phone.ahead += 1_000
        assertEquals("done", act("light.ornitorinco", "on"))
        house.act("switch.ornitorinco_cancello", "on")
        house.act("light.mai_vista_ornitorinco", "on")
        home.refuses["call_service"] = "home_assistant_error"
        phone.ahead += 1_000
        house.act("light.ornitorinco", "off")
        phone.lost += FakePhone.HOME
        house.refresh(now = true)
        phone.lost.clear()
        phone.token = "chiave-sbagliata"
        house.refresh(now = true)
        phone.addresses = listOf(http, also)
        house.refresh(now = true)
        phone.broken = "Wombat a casa.example"
        assertEquals("uno sbaglio nostro non fa cadere Plancia", Outcome.NO_ANSWER, house.refresh(now = true))
        house.report()
        assertTrue("${phone.log}", phone.log.size >= 7)
        val written = phone.log + keep.listFiles()!!.map { it.readText() }
        for (secret in secrets) for (text in written) {
            assertFalse("$secret in $text", text.contains(secret, ignoreCase = true))
        }
        // Nella copia i nomi ci devono stare, gli indirizzi e la chiave no.
        val copy = String(copyFile.readBytes())
        assertTrue(copy.contains("Xilofono"))
        for (secret in secrets.drop(5).take(5)) assertFalse(secret, copy.contains(secret))
        assertNotEquals(0, written.size)
    }

    private fun waitFor(done: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!done()) {
            check(System.nanoTime() < end) { "non è successo" }
            Thread.sleep(2)
        }
    }
}
