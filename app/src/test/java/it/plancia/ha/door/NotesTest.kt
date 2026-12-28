package it.plancia.ha.door

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

/** Le voci che myGlass scrive negli elenchi di casa, e toglie: con un telefono e una casa finti, come in HouseTest. */
class NotesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val slow = Times(read = 8_000, act = 8_000, address = 4_000, short = 4_000, quick = 4_000, again = 10, watch = 4_000, watchBlind = 4_000)
    private val quick = Times(read = 150, act = 150, address = 60, short = 40, quick = 4_000, again = 10, watch = 60, watchBlind = 60)

    private val phone = FakePhone()
    private val home = FakeHome()
    private lateinit var house: House

    private val cache get() = File(folder.root, "cache")
    private val keep get() = File(folder.root, "keep")

    private fun open(times: Times = slow) = House(phone, Shelf(cache, keep), times)

    @Before
    fun start() {
        phone.homes[FakePhone.HOME] = home
        house = open()
        home.list("todo.spesa", "Spesa", "pane")
    }

    /** La porta aperta, con l'interruttore degli elenchi. */
    private fun ready() {
        house.setOn(true)
        house.setWrites(true)
    }

    private fun note(text: Any?, list: String? = "todo.spesa", title: Any? = "Spesa", description: Any? = null, day: Any? = null, due: Any? = null) =
        house.note(list, title, text, description, day, due)

    private fun result(answer: Map<String, Any?>) = answer["result"] as String
    private fun summaries(list: String = "todo.spesa") = home.items.getValue(list).map { it.summary }

    // Gli interruttori.

    @Test
    fun `finché non lo si accende myGlass non scrive niente, e non ci si collega`() {
        assertEquals("off", house.hello()["notes"])
        assertEquals(mapOf("result" to "off"), house.lists())
        assertEquals(mapOf("result" to "off"), note("latte"))
        assertEquals(mapOf("result" to "off"), house.unnote("x"))
        house.setOn(true)
        assertEquals("off", house.hello()["notes"])
        assertEquals(mapOf("result" to "not_allowed"), house.lists())
        assertEquals(mapOf("result" to "not_allowed"), note("latte"))
        assertEquals(mapOf("result" to "not_allowed"), house.unnote("x"))
        assertTrue(phone.dialed.isEmpty())
        assertNull("con l'interruttore spento non è andata in nessun modo", house.report().note)
        assertTrue(phone.log.isEmpty())
        house.setWrites(true)
        assertEquals("on", house.hello()["notes"])
        assertTrue(house.report().writes)
        house.setOn(false)
        assertEquals("la porta chiusa chiude anche questo", mapOf("result" to "off"), note("latte"))
        assertTrue(phone.dialed.isEmpty())
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `l'interruttore resta, anche dopo che Plancia è stata chiusa`() {
        ready()
        house = open()
        assertEquals("on", house.hello()["notes"])
        house.setWrites(false)
        house = open()
        assertEquals("off", house.hello()["notes"])
    }

    // Gli elenchi.

    @Test
    fun `gli elenchi, per nome, solo quelli che prendono una voce`() {
        home.list("todo.casa", "Casa", features = 1 + 64 + 16)
        home.list("todo.feste", "Feste", "albero", features = 2 + 4)
        home.list("todo.rotto", "Rotto", state = "unavailable")
        home.add("light.cucina", "Luce cucina")
        ready()
        val answer = house.lists()
        assertEquals("ok", answer["result"])
        assertArrayEquals(arrayOf("todo.casa", "todo.rotto", "todo.spesa"), answer["ids"] as Array<*>)
        assertArrayEquals(arrayOf("Casa", "Rotto", "Spesa"), answer["titles"] as Array<*>)
        assertArrayEquals(intArrayOf(Keeps.DESCRIPTION + Keeps.DAY, 0, 0), answer["keeps"] as IntArray)
        assertEquals(LINE, answer["longest"])
        assertEquals(setOf("result", "ids", "titles", "keeps", "longest"), answer.keys)
        // Si guardano solo gli elenchi, e delle voci niente.
        val asked = home.heard("subscribe_entities").single()
        assertEquals(mapOf("domains" to listOf("todo")), asked["include"])
        assertTrue(home.heard("todo/item/subscribe").isEmpty())
        assertTrue(home.heard("call_service").isEmpty())
        assertEquals("non se ne tiene una copia", emptyList<String>(), cache.list().orEmpty().toList())
    }

    @Test
    fun `una lettura alla volta, e non troppe`() {
        ready()
        home.deaf += "subscribe_entities"
        var first = emptyMap<String, Any?>()
        val reading = thread { first = house.lists() }
        waitFor { home.heard("subscribe_entities").isNotEmpty() }
        assertEquals(mapOf("result" to "busy"), house.lists())
        home.deaf.clear()
        phone.lines.last().push(home.answer(home.heard("subscribe_entities").first()))
        reading.join()
        assertEquals("ok", first["result"])
        repeat(9) {
            phone.ahead += 1_100
            assertEquals("$it", "ok", result(house.lists()))
        }
        phone.ahead += 1_100
        assertEquals("l'undicesima in un minuto", "busy", result(house.lists()))
        phone.ahead += 60_000
        assertEquals("ok", result(house.lists()))
    }

    @Test
    fun `spento mentre si leggono, gli elenchi non escono`() {
        ready()
        val changes = listOf<Pair<String, () -> Unit>>(
            "not_allowed" to { house.setWrites(false) },
            "off" to { house.setOn(false) },
            // Un Salva: quello che si è letto era di un altro indirizzo, o di un altro token.
            "no_answer" to { house.forget() },
        )
        for ((expected, change) in changes) {
            house.setOn(true)
            house.setWrites(true)
            phone.ahead += 2_000
            home.deaf += "subscribe_entities"
            home.heard.clear()
            var answer = emptyMap<String, Any?>()
            val reading = thread { answer = house.lists() }
            waitFor { home.heard("subscribe_entities").isNotEmpty() }
            change()
            home.deaf.clear()
            phone.lines.last().push(home.answer(home.heard("subscribe_entities").first()))
            reading.join()
            assertEquals(mapOf("result" to expected), answer)
        }
    }

    // Una voce.

    @Test
    fun `una voce scritta, vista nell'elenco, e tolta`() {
        ready()
        val written = note("  latte ")
        assertEquals("done", written["result"])
        val undo = written["undo"] as String
        assertTrue(Regex("[0-9a-f]{32}").matches(undo))
        assertEquals(listOf("todo.add_item todo.spesa item=latte"), home.services)
        assertEquals(listOf("pane", "latte"), summaries())
        assertEquals(Outcome.DONE, house.report().note!!.outcome)
        assertEquals(0, house.report().note!!.count)
        // Prima di mandarla si sa cosa c'era.
        assertEquals(1, home.heard("todo/item/subscribe").size)

        assertEquals(mapOf("result" to "done"), house.unnote(undo))
        assertEquals("todo.remove_item todo.spesa item=uid-2", home.services.last())
        assertEquals(listOf("pane"), summaries())
        assertEquals(TAKEN_BACK, house.report().note!!.count)
        assertEquals("una volta sola", mapOf("result" to "late"), house.unnote(undo))
        assertEquals(2, home.services.size)
        phone.ahead += 1_100
        assertEquals("tolta, la stessa si può riscrivere", "done", result(note("latte")))
    }

    @Test
    fun `la voce arriva dopo la risposta, come con CalDAV`() {
        home.tells = FakeHome.Tells.AFTER
        ready()
        val written = note("latte")
        assertEquals("done", written["result"])
        assertNotNull(written["undo"])
        home.tells = FakeHome.Tells.NEVER
        phone.ahead += 1_100
        thread {
            waitFor { home.heard("call_service").size == 2 }
            Thread.sleep(50)
            phone.lines.last().push(home.tell("todo.spesa"))
        }
        assertEquals("anche un po' dopo", "done", result(note("pane fresco")))
    }

    @Test
    fun `con un server CalDAV lento la voce arriva tardi, e la si aspetta per tutto il tempo del comando`() {
        // Home Assistant risponde appena il server ha scritto la voce, e la ridice quando ha riletto l'elenco: con un server
        // lento ben dopo il tempo in cui si guarda una luce (qui 200 ms), ma prima della fine del comando (2 s).
        house = open(Times(read = 2_000, act = 2_000, address = 1_000, short = 1_000, quick = 4_000, again = 10, watch = 200, watchBlind = 200))
        home.tells = FakeHome.Tells.NEVER
        ready()
        thread {
            waitFor { home.heard("call_service").size == 1 }
            Thread.sleep(600)
            phone.lines.last().push(home.tell("todo.spesa"))
        }
        val written = note("latte")
        assertEquals("done", written["result"])
        assertEquals(listOf("pane", "latte"), summaries())
        thread {
            waitFor { home.heard("call_service").size == 2 }
            Thread.sleep(600)
            phone.lines.last().push(home.tell("todo.spesa"))
        }
        assertEquals("anche per toglierla", mapOf("result" to "done"), house.unnote(written["undo"] as String))
        assertEquals(listOf("pane"), summaries())
    }

    @Test
    fun `mai vista, forse è scritta, e non riparte da sola`() {
        home.tells = FakeHome.Tells.NEVER
        house = open(quick)
        ready()
        val start = phone.uptime()
        assertEquals(mapOf("result" to "sent"), note("latte"))
        assertTrue(phone.uptime() - start >= 60)
        assertEquals(1, home.services.size)
        assertEquals(Outcome.SENT, house.report().note!!.outcome)
        phone.ahead += 1_100
        assertEquals("un secondo tocco non la scrive due volte", mapOf("result" to "busy"), note(" latte"))
        assertEquals(1, home.services.size)
        assertEquals("un'altra sì", "sent", result(note("pane")))
        phone.ahead += 61_000
        assertEquals("dopo un minuto è un'altra volta", "sent", result(note("latte")))
        assertEquals(3, home.services.size)
        assertEquals("nessuno ha riprovato", 3, phone.dialed.size)
    }

    @Test
    fun `scritta, non riparte per un minuto`() {
        home.list("todo.casa", "Casa")
        ready()
        assertEquals("done", result(note("latte")))
        phone.ahead += 1_100
        assertEquals("busy", result(note("latte ")))
        assertEquals("in un altro elenco sì", "done", result(note("latte", "todo.casa", "Casa")))
        assertEquals(2, home.services.size)
        phone.ahead += 60_000
        assertEquals("done", result(note("latte")))
    }

    @Test
    fun `un elenco cambiato o sparito non riceve niente`() {
        ready()
        assertEquals(mapOf("result" to "changed"), note("latte", title = "Spesa di prima"))
        assertEquals(mapOf("result" to "changed"), note("latte", "todo.sparito", "Sparito"))
        assertEquals(2, phone.dialed.size)
        assertTrue(home.heard("todo/item/subscribe").isEmpty())
        // Quello che non può essere un elenco, o una riga senza nome: non ci si collega nemmeno.
        for ((list, title) in listOf("todo.Spesa" to "Spesa", "light.cucina" to "Spesa", null to "Spesa", "todo.spesa" to null, "todo.spesa" to 5)) {
            assertEquals("$list $title", mapOf("result" to "changed"), note("latte", list, title))
        }
        assertEquals(2, phone.dialed.size)
        assertTrue(home.services.isEmpty())
        home.gone("todo.spesa")
        phone.ahead += 1_100
        assertEquals(mapOf("result" to "changed"), note("latte"))
        assertTrue(home.services.isEmpty())
    }

    @Test
    fun `solo un testo per bene, e quello che l'elenco sa tenere`() {
        ready()
        for (text in listOf("", "   ", "\n", "x".repeat(LINE + 1), null, 5)) {
            assertEquals("$text", mapOf("result" to "not_allowed"), note(text))
        }
        assertEquals(mapOf("result" to "not_allowed"), note("latte", description = 5))
        assertEquals(mapOf("result" to "not_allowed"), note("latte", day = "domani"))
        assertEquals(mapOf("result" to "not_allowed"), note("latte", due = "1798450200000"))
        assertEquals(mapOf("result" to "not_allowed"), note("latte", day = "2026-12-28", due = 1_798_450_200_000L))
        assertTrue("non ci si collega nemmeno", phone.dialed.isEmpty())
        // Una descrizione, un giorno, un'ora: solo dove l'elenco li tiene.
        assertEquals(mapOf("result" to "not_allowed"), note("latte", description = "intero"))
        phone.ahead += 1_100
        assertEquals(mapOf("result" to "not_allowed"), note("latte", day = "2026-12-28"))
        assertTrue(home.services.isEmpty())
        home.list("todo.casa", "Casa", features = 1 + 2 + 64 + 16 + 32)
        assertEquals("done", result(note("latte", "todo.casa", "Casa", description = " intero ", day = "2026-12-28")))
        assertEquals("todo.add_item todo.casa item=latte description=intero due_date=2026-12-28", home.services.last())
        assertEquals("done", result(note("pane", "todo.casa", "Casa", due = 1_798_450_200_000L)))
        assertEquals("todo.add_item todo.casa item=pane due_datetime=2026-12-28T09:30:00+00:00", home.services.last())
        assertEquals(FakeHome.ListItem("uid-3", "pane", due = "2026-12-28T09:30:00+00:00"), home.items.getValue("todo.casa").last())
    }

    @Test
    fun `un elenco che non prende più voci, o non risponde`() {
        ready()
        home.list("todo.spesa", "Spesa", "pane", features = 2 + 4)
        assertEquals(mapOf("result" to "not_allowed"), note("latte"))
        home.list("todo.spesa", "Spesa", "pane", state = "unavailable")
        phone.ahead += 1_100
        assertEquals(mapOf("result" to "unavailable"), note("latte"))
        home.list("todo.spesa", "Spesa", "pane", state = "unknown")
        phone.ahead += 1_100
        assertEquals("non si sa cosa c'è", mapOf("result" to "unavailable"), note("latte"))
        assertTrue(home.services.isEmpty())
        assertTrue(home.heard("todo/item/subscribe").isEmpty())
    }

    @Test
    fun `un no di Home Assistant`() {
        ready()
        home.refuses["call_service"] = "service_validation_error"
        assertEquals("not_allowed", result(note("latte")))
        home.refuses["call_service"] = "not_found"
        assertEquals("unavailable", result(note("pane")))
        phone.ahead += 1_100
        home.refuses["call_service"] = "home_assistant_error"
        assertEquals("un errore dell'elenco: forse l'ha scritta", "sent", result(note("uova")))
        phone.ahead += 1_100
        home.refuses.clear()
        assertEquals("busy", result(note("uova")))
        assertEquals("quelle a cui ha detto di no ripartono", "done", result(note("latte")))
    }

    @Test
    fun `se la linea cade`() {
        ready()
        // Dopo averla mandata: non si sa.
        home.onTodo = { phone.lines.last().drop() }
        assertEquals(mapOf("result" to "sent"), note("latte"))
        home.onTodo = null
        // Prima di mandarla: non è partito niente, e si può riprovare.
        phone.ahead += 1_100
        home.deaf += "todo/item/subscribe"
        thread {
            waitFor { home.heard("todo/item/subscribe").isNotEmpty() }
            phone.lines.last().drop()
        }
        assertEquals(mapOf("result" to "no_answer"), note("pane"))
        assertEquals(1, home.services.size)
        home.deaf.clear()
        phone.ahead += 1_100
        assertEquals("done", result(note("pane")))
    }

    @Test
    fun `se la linea non prende la voce, non è partito niente`() {
        ready()
        home.deaf += "todo/item/subscribe"
        thread {
            waitFor { home.heard("todo/item/subscribe").isNotEmpty() }
            // Le voci di prima arrivano quando la linea non prende più niente: add_item non parte.
            val line = phone.lines.last()
            line.cut = true
            home.deaf.clear()
            line.push(home.answer(home.heard("todo/item/subscribe").first()))
        }
        assertEquals(mapOf("result" to "no_answer"), note("latte"))
        assertTrue(home.services.isEmpty())
        assertEquals(listOf("pane"), summaries())
        phone.ahead += 1_100
        assertEquals("si può riprovare", "done", result(note("latte")))
        assertEquals(listOf("pane", "latte"), summaries())
    }

    @Test
    fun `gli interruttori si guardano quando si decide`() {
        ready()
        fun whileConnecting(change: () -> Unit): Map<String, Any?> {
            home.deaf += "todo/item/subscribe"
            home.heard.clear()
            var answer = emptyMap<String, Any?>()
            val writing = thread { answer = note("latte") }
            waitFor { home.heard("todo/item/subscribe").isNotEmpty() }
            change()
            home.deaf.clear()
            phone.lines.last().push(home.answer(home.heard("todo/item/subscribe").first()))
            writing.join()
            phone.ahead += 1_100
            return answer
        }
        assertEquals(mapOf("result" to "not_allowed"), whileConnecting { house.setWrites(false) })
        house.setWrites(true)
        assertEquals(mapOf("result" to "off"), whileConnecting { house.setOn(false) })
        assertTrue(home.services.isEmpty())
        house.setOn(true)
        assertEquals("done", result(note("latte")))
    }

    @Test
    fun `una voce alla volta, insieme ai comandi, e non troppe`() {
        home.add("light.cucina", "Luce cucina")
        house.setMore(true)
        ready()
        house.refresh()
        val holding = CountDownLatch(1)
        val free = CountDownLatch(1)
        home.service = { raw, _, _ ->
            holding.countDown()
            free.await(10, TimeUnit.SECONDS)
            listOf(raw.copy(state = "on"))
        }
        var acted = ""
        val acting = thread { acted = house.act("light.cucina", "on")["result"] as String }
        assertTrue(holding.await(10, TimeUnit.SECONDS))
        assertEquals("busy", result(note("latte")))
        assertEquals("gli elenchi si leggono lo stesso", "ok", result(house.lists()))
        free.countDown()
        acting.join()
        assertEquals("done", acted)
        assertTrue(home.heard("call_service").none { it["domain"] == "todo" })

        repeat(10) {
            phone.ahead += 1_100
            assertEquals("$it", "done", result(note("voce $it")))
        }
        phone.ahead += 1_100
        assertEquals("l'undicesima in un minuto", "busy", result(note("voce 10")))
        phone.ahead += 60_000
        assertEquals("done", result(note("voce 10")))
    }

    // Annulla.

    @Test
    fun `si toglie quella voce e nessun'altra`() {
        home.list("todo.spesa", "Spesa", "latte", "pane")
        ready()
        val undo = note("latte")["undo"] as String
        assertEquals(listOf("latte", "pane", "latte"), summaries())
        assertEquals("done", result(house.unnote(undo)))
        assertEquals("todo.remove_item todo.spesa item=uid-4", home.services.last())
        assertEquals("quella di prima resta", listOf("uid-2", "uid-3"), home.items.getValue("todo.spesa").map { it.uid })
    }

    @Test
    fun `se nell'elenco non è più com'era, resta`() {
        ready()
        val cases = listOf<Pair<String, (MutableList<FakeHome.ListItem>) -> Unit>>(
            "fatta" to { it[it.lastIndex] = it.last().copy(status = "completed") },
            "cambiata" to { it[it.lastIndex] = it.last().copy(summary = "latte di soia") },
            "già tolta" to { it.removeAt(it.lastIndex) },
            // Home Assistant toglierebbe la prima che ha quell'uid o quel testo: questa.
            "un'altra col suo uid per testo" to { it.add(0, FakeHome.ListItem("uid-x", home.items.getValue("todo.spesa").last().uid)) },
        )
        for ((case, change) in cases) {
            phone.ahead += 61_000
            val undo = note("latte")["undo"] as String
            val before = home.items.getValue("todo.spesa").also(change).toList()
            assertEquals(case, mapOf("result" to "changed"), house.unnote(undo))
            assertEquals(case, before, home.items.getValue("todo.spesa"))
            assertEquals(case, mapOf("result" to "late"), house.unnote(undo))
            assertTrue(case, home.services.none { it.startsWith("todo.remove_item") })
        }
    }

    @Test
    fun `annulla solo dove si può, e per un minuto`() {
        home.list("todo.casa", "Casa", features = 1)
        ready()
        val written = note("latte", "todo.casa", "Casa")
        assertEquals("un elenco che non toglie voci", mapOf("result" to "done"), written)
        val undo = note("pane")["undo"] as String
        phone.ahead += 60_000
        assertEquals(mapOf("result" to "late"), house.unnote(undo))
        assertEquals(mapOf("result" to "late"), house.unnote("0".repeat(32)))
        assertEquals(mapOf("result" to "not_allowed"), house.unnote(null))
        val dialed = phone.dialed.size
        phone.ahead += 1_100
        val again = note("uova")["undo"] as String
        house.setWrites(false)
        house.setWrites(true)
        assertEquals("spento e acceso", mapOf("result" to "late"), house.unnote(again))
        phone.ahead += 1_100
        val closed = note("burro")["undo"] as String
        house = open()
        assertEquals("Plancia chiusa", mapOf("result" to "late"), house.unnote(closed))
        assertEquals("a chiedere late non ci si collega", dialed + 2, phone.dialed.size)
        assertEquals(listOf("pane", "uova", "burro"), summaries().drop(1))
    }

    @Test
    fun `due voci uguali arrivate insieme, scritta ma non si sa quale togliere`() {
        ready()
        home.onTodo = { list -> home.items.getValue(list) += FakeHome.ListItem("uid-x", "latte") }
        assertEquals(mapOf("result" to "done"), note("latte"))
    }

    @Test
    fun `annullare, e intanto la linea cade`() {
        ready()
        val undo = note("latte")["undo"] as String
        home.onTodo = { phone.lines.last().drop() }
        assertEquals(mapOf("result" to "sent"), house.unnote(undo))
        assertEquals("non la si toglie una seconda volta", mapOf("result" to "late"), house.unnote(undo))
        home.onTodo = null
        phone.ahead += 1_100
        assertEquals("e non la si riscrive", "busy", result(note("latte")))
    }

    @Test
    fun `Home Assistant di novembre 2023, il primo con gli elenchi, le voci le dà se gliele si chiede`() {
        home.oldTodo = true
        ready()
        val written = note("latte")
        assertEquals("done", written["result"])
        assertEquals(2, home.heard("todo/item/list").size)
        assertEquals("done", result(house.unnote(written["undo"] as String)))
        assertEquals(listOf("pane"), summaries())
        home.tells = FakeHome.Tells.NEVER
        phone.ahead += 1_100
        home.onTodo = { list -> home.items.getValue(list).removeAt(home.items.getValue(list).lastIndex) }
        assertEquals("non c'è dopo: non si sa", mapOf("result" to "sent"), note("uova"))
    }

    @Test
    fun `Home Assistant di novembre 2023, se dopo il sì la linea non prende più niente, forse è scritta`() {
        home.oldTodo = true
        ready()
        // Home Assistant dice sì ad add_item, e la domanda delle voci di dopo non parte.
        home.onTodo = { phone.lines.last().cut = true }
        assertEquals(mapOf("result" to "sent"), note("latte"))
        home.onTodo = null
        assertEquals(listOf("pane", "latte"), summaries())
        phone.ahead += 1_100
        assertEquals("un secondo tocco non la scrive due volte", mapOf("result" to "busy"), note("latte"))
        assertEquals(listOf("pane", "latte"), summaries())
    }

    @Test
    fun `Home Assistant di novembre 2023, se dopo il sì a toglierla la linea non prende più niente, non la si toglie due volte`() {
        home.oldTodo = true
        ready()
        val undo = note("latte")["undo"] as String
        home.onTodo = { phone.lines.last().cut = true }
        assertEquals(mapOf("result" to "sent"), house.unnote(undo))
        home.onTodo = null
        assertEquals(listOf("pane"), summaries())
        assertEquals(mapOf("result" to "late"), house.unnote(undo))
    }

    // Il log, e i file.

    @Test
    fun `del testo niente nel log, nei file o negli esiti`() {
        val secrets = listOf("Quokka", "Ornitorinco", "Zanzibar", "wombat", FakeHome.TOKEN, "casa.example")
        home.list("todo.wombat", "Zanzibar", features = 127)
        ready()
        assertEquals("ok", result(house.lists()))
        val answers = ArrayList<Map<String, Any?>>()
        answers += note("Quokka sul balcone", "todo.wombat", "Zanzibar", description = "Ornitorinco", day = "2026-12-28")
        answers += house.unnote(answers.last()["undo"] as String)
        home.refuses["call_service"] = "home_assistant_error"
        phone.ahead += 1_100
        answers += note("Quokka in cantina", "todo.wombat", "Zanzibar")
        phone.ahead += 1_100
        answers += note("Quokka in cantina", "todo.wombat", "Zanzibar")
        home.refuses.clear()
        phone.lost += FakePhone.HOME
        phone.ahead += 1_100
        answers += note("Quokka in soffitta", "todo.wombat", "Zanzibar")
        phone.lost.clear()
        phone.broken = "Quokka in todo.wombat"
        phone.ahead += 1_100
        answers += note("Quokka in giardino", "todo.wombat", "Zanzibar")
        phone.broken = null
        answers += note("Quokka", "todo.wombat", "Zanzibar di prima")
        house.report()
        assertEquals(listOf("done", "done", "sent", "busy", "no_network", "no_answer", "changed"), answers.map { it["result"] })
        assertTrue("${phone.log}", phone.log.size >= 6)
        val written = phone.log + keep.listFiles()!!.map { it.readText() } + cache.listFiles().orEmpty().map { it.readText() } +
            answers.map { it.toString() }
        for (secret in secrets) for (text in written) {
            assertFalse("$secret in $text", text.contains(secret, ignoreCase = true))
        }
    }

    private fun waitFor(done: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!done()) {
            check(System.nanoTime() < end) { "non è successo" }
            Thread.sleep(2)
        }
    }
}
