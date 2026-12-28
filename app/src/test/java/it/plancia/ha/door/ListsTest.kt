package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gli elenchi, la voce com'è arrivata da myGlass, e quelle scritte nell'ultimo minuto: senza Home Assistant. */
class ListsTest {

    private fun list(id: String, name: String? = "Spesa", features: Int? = 1 + 2, state: String = "0") =
        Raw(id, state, buildMap {
            name?.let { put("friendly_name", it) }
            features?.let { put("supported_features", it) }
        })

    // Gli elenchi.

    @Test
    fun `un elenco è un todo che sa prendere una voce nuova`() {
        assertEquals(TodoList("todo.spesa", "Spesa", 0, removable = true), todoListOf(list("todo.spesa")))
        assertEquals(TodoList("todo.spesa", "Spesa", 0, removable = false), todoListOf(list("todo.spesa", features = 1)))
        assertNull("non prende voci nuove", todoListOf(list("todo.spesa", features = 2 + 4 + 8)))
        assertNull(todoListOf(list("todo.spesa", features = null)))
        assertNull("non è un elenco", todoListOf(list("calendar.spesa")))
        assertNull(todoListOf(list("light.spesa")))
    }

    @Test
    fun `un elenco che non risponde c'è lo stesso`() {
        assertNotNull(todoListOf(list("todo.spesa", state = "unavailable")))
        assertNotNull(todoListOf(list("todo.spesa", state = "unknown")))
    }

    @Test
    fun `quello che tiene oltre al testo, coi numeri del patto`() {
        assertEquals(Keeps.DESCRIPTION, todoListOf(list("todo.a", features = 1 + 64))!!.keeps)
        assertEquals(Keeps.DAY, todoListOf(list("todo.a", features = 1 + 16))!!.keeps)
        assertEquals(Keeps.TIME, todoListOf(list("todo.a", features = 1 + 32))!!.keeps)
        assertEquals(7, todoListOf(list("todo.a", features = 127))!!.keeps)
        assertEquals("spostare e cambiare non contano", 0, todoListOf(list("todo.a", features = 1 + 4 + 8))!!.keeps)
    }

    @Test
    fun `il nome come lo vede chi lo usa, se no dall'id`() {
        assertEquals("Spesa di casa", todoListOf(list("todo.a", "  Spesa\u00a0 di\ncasa "))!!.title)
        assertEquals("lista della spesa", todoListOf(list("todo.lista_della_spesa", name = null))!!.title)
        assertEquals("lista della spesa", todoListOf(list("todo.lista_della_spesa", name = " \n"))!!.title)
        assertEquals(TITLE, todoListOf(list("todo.a", "x".repeat(300)))!!.title.length)
    }

    @Test
    fun `un id che Home Assistant non accetterebbe non è un elenco`() {
        assertTrue(isListId("todo.spesa_2"))
        for (id in listOf("todo.", "todo._a", "todo.a_", "todo.a__b", "todo.A", "todo.a b", "todo.à", "todo.a.b", "todos.a", null)) {
            assertFalse("$id", isListId(id))
        }
        assertFalse("troppo lungo", isListId("todo." + "a".repeat(ID)))
        assertNull(todoListOf(list("todo." + "a".repeat(ID))))
    }

    @Test
    fun `per nome, poi per id, e non più di cento`() {
        val states = listOf(list("todo.b", "spesa"), list("todo.c", "Casa"), list("todo.a", "Spesa"), list("light.a", "A"))
        assertEquals(listOf("todo.c", "todo.a", "todo.b"), todoLists(states).map { it.id })
        val many = (1..150).map { list("todo.l$it", "Elenco %03d".format(it)) }
        assertEquals(LISTS, todoLists(many).size)
        assertEquals("Elenco 100", todoLists(many).last().title)
    }

    // La voce.

    @Test
    fun `una riga sola, senza spazi intorno, gli accenti in una forma`() {
        assertEquals("comprare il latte", noteOf("  comprare\til\n\nlatte\u00a0\u0007 ", null, null, null)!!.text)
        assertEquals("caff\u00e8", noteOf("caffe\u0300", null, null, null)!!.text)
        assertEquals(line("caffe\u0300"), line("caff\u00e8"))
    }

    @Test
    fun `da uno a duecento caratteri`() {
        assertNull(noteOf("", null, null, null))
        assertNull(noteOf(" \n\t ", null, null, null))
        assertNull(noteOf(null, null, null, null))
        assertNotNull(noteOf("x", null, null, null))
        assertNotNull(noteOf("  " + "x".repeat(LINE) + "  ", null, null, null))
        assertNull(noteOf("x".repeat(LINE + 1), null, null, null))
        assertNull("solo quello che non si vede", noteOf("\u0007\u0000", null, null, null))
    }

    @Test
    fun `le lunghezze si contano su quello che è arrivato, come le conta myGlass`() {
        // In NFC questa lettera diventa due: la voce si allunga, ma myGlass l'aveva contata giusta.
        val grows = noteOf("\u0958".repeat(LINE), null, null, null)!!
        assertEquals(2 * LINE, grows.text.length)
        assertNotNull("gli spazi in mezzo si stringono dopo", noteOf("a" + " ".repeat(LINE - 2) + "b", null, null, null))
        assertNull(noteOf("a" + " ".repeat(LINE - 1) + "b", null, null, null))
        assertNotNull(noteOf("latte", "\u0958".repeat(DESCRIPTION), null, null))
    }

    @Test
    fun `la descrizione tiene le righe e perde quello che non si vede`() {
        val note = noteOf("latte", "  intero\n\tfresco\u0007 ", null, null)!!
        assertEquals("intero\n\tfresco", note.description)
        assertNull("vuota è come se non ci fosse", noteOf("latte", " \n ", null, null)!!.description)
        assertNotNull(noteOf("latte", "x".repeat(DESCRIPTION), null, null))
        assertNull(noteOf("latte", "x".repeat(DESCRIPTION + 1), null, null))
    }

    @Test
    fun `un giorno scritto per bene, o un'ora, non tutti e due`() {
        assertEquals("2026-12-28", noteOf("latte", null, "2026-12-28", null)!!.day)
        for (day in listOf("2026-2-28", "2026-02-30", "28/12/2026", "2026-12-28T10:00", "", "domani")) {
            assertNull(day, noteOf("latte", null, day, null))
        }
        assertEquals("2026-12-28T09:30:00+00:00", noteOf("latte", null, null, 1_798_450_200_000L)!!.due)
        assertEquals("1970-01-01T00:00:01+00:00", noteOf("latte", null, null, 1_000)!!.due)
        for (due in listOf<Any>(0L, -1L, 253_402_300_800_000L, "1798450200000", 1.5, 1_798_450_200_000.0)) {
            assertNull("$due", noteOf("latte", null, null, due))
        }
        assertNull(noteOf("latte", null, "2026-12-28", 1_798_450_200_000L))
    }

    @Test
    fun `i dati del servizio, e quello che l'elenco deve saper tenere`() {
        val plain = noteOf("latte", null, null, null)!!
        assertEquals(mapOf("item" to "latte"), plain.data())
        assertEquals(0, plain.needs)
        val full = noteOf("latte", "intero", "2026-12-28", null)!!
        assertEquals(mapOf("item" to "latte", "description" to "intero", "due_date" to "2026-12-28"), full.data())
        assertEquals(Keeps.DESCRIPTION + Keeps.DAY, full.needs)
        val timed = noteOf("latte", null, null, 1_798_450_200_000L)!!
        assertEquals(mapOf("item" to "latte", "due_datetime" to "2026-12-28T09:30:00+00:00"), timed.data())
        assertEquals(Keeps.TIME, timed.needs)
    }

    // Quelle dell'ultimo minuto.

    @Test
    fun `la stessa voce si riconosce senza tenerne il testo`() {
        assertEquals(same("todo.spesa", "latte"), same("todo.spesa", "  latte\n"))
        assertNotEquals(same("todo.spesa", "latte"), same("todo.casa", "latte"))
        assertNotEquals(same("todo.spesa", "latte"), same("todo.spesa", "pane"))
        assertEquals(64, same("todo.spesa", "latte").length)
        assertFalse(same("todo.spesa", "latte").contains("latte"))
    }

    @Test
    fun `per un minuto la stessa voce non riparte`() {
        val recent = Recent()
        val same = same("todo.spesa", "latte")
        assertFalse(recent.twice("io", same, 1_000))
        assertNull("senza uid non si toglie", recent.keep("io", "todo.spesa", same, null, 1_000, recent.turn))
        assertTrue(recent.twice("io", same, 1_000))
        assertTrue(recent.twice("io", same, 60_999))
        assertFalse("un altro token, un'altra casa", recent.twice("altri", same, 2_000))
        assertFalse(recent.twice("io", same("todo.spesa", "pane"), 2_000))
        assertFalse("un minuto dopo", recent.twice("io", same, 61_000))
    }

    @Test
    fun `la chiave per togliere una voce dice solo quale`() {
        val recent = Recent()
        val same = same("todo.spesa", "latte")
        val undo = recent.keep("io", "todo.spesa", same, "uid-1", 1_000, recent.turn)!!
        assertTrue(Regex("[0-9a-f]{32}").matches(undo))
        assertNotEquals(undo, recent.keep("io", "todo.spesa", same("todo.spesa", "pane"), "uid-2", 1_000, recent.turn))
        val written = recent.find(undo, "io", 30_000)!!
        assertEquals("uid-1", written.uid)
        assertEquals("todo.spesa", written.list)
        assertEquals(same, written.same)
        assertNull("di un'altra casa", recent.find(undo, "altri", 30_000))
        assertNull(recent.find("0".repeat(32), "io", 30_000))
        assertNull("un minuto dopo", recent.find(undo, "io", 61_000))
    }

    @Test
    fun `tolta si può riscrivere, non saputa resta e non si toglie più`() {
        val recent = Recent()
        val same = same("todo.spesa", "latte")
        val undo = recent.keep("io", "todo.spesa", same, "uid-1", 1_000, recent.turn)!!
        recent.spend(recent.find(undo, "io", 2_000)!!)
        assertNull(recent.find(undo, "io", 2_000))
        assertTrue(recent.twice("io", same, 2_000))
        val again = recent.keep("io", "todo.spesa", same("todo.spesa", "pane"), "uid-2", 3_000, recent.turn)!!
        recent.forget(recent.find(again, "io", 3_000)!!)
        assertFalse(recent.twice("io", same("todo.spesa", "pane"), 3_000))
        assertNull(recent.find(again, "io", 3_000))
    }

    @Test
    fun `spento qualcosa, non si sa più niente, nemmeno di quello che arriva dopo`() {
        val recent = Recent()
        val same = same("todo.spesa", "latte")
        val turn = recent.turn
        val undo = recent.keep("io", "todo.spesa", same, "uid-1", 1_000, turn)!!
        recent.clear()
        assertNull(recent.find(undo, "io", 1_000))
        assertFalse(recent.twice("io", same, 1_000))
        assertNull("partita prima, arrivata dopo", recent.keep("io", "todo.spesa", same, "uid-2", 1_000, turn))
        assertFalse(recent.twice("io", same, 1_000))
        assertNotNull(recent.keep("io", "todo.spesa", same, "uid-2", 1_000, recent.turn))
    }
}
