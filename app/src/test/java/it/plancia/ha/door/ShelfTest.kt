package it.plancia.ha.door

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

/** I file della porta: la copia dell'elenco, gli interruttori, le note. */
class ShelfTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var cache: File
    private lateinit var keep: File

    @Before
    fun folders() {
        cache = File(folder.root, "cache")
        keep = File(folder.root, "no_backup/myglass")
    }

    private fun shelf() = Shelf(cache, keep)
    private val file get() = File(cache, "myglass-things")

    private val things = Kind.entries.mapIndexed { i, kind ->
        Thing(
            id = "x.$i", title = "Cosà $i 灯", place = "Cucina".takeIf { i % 2 == 0 }, words = "Shelly".takeIf { i % 3 == 0 }, kind = kind,
            now = if (i % 2 == 0) Now(state = "on") else Now(number = i / 3.0, unit = "°C", value = "v$i"),
            offer = kind.verbs.firstOrNull(), guarded = i % 2 == 1, at = 1_766_000_000_000 + i,
            room = "a".takeIf { i % 2 == 0 }, level = (i * 7).takeIf { i % 3 != 2 }, detail = "Maree · Banda 灯".takeIf { i % 4 == 1 },
            since = (1_765_000_000_000 + i).takeIf { kind == Kind.PERSON },
        )
    }
    private val facts = Facts(
        entries = mapOf("x.1" to Entry("a", "d", true), "x.2" to Entry(null, null, false)),
        devices = mapOf("d" to Device(listOf("Uno", "Due"), "a", "e"), "e" to Device(emptyList(), null, null)),
        areas = mapOf("a" to "Cucina"),
        loose = setOf("x.3"),
        at = 1_766_000_000_000,
    )

    /** Le cose come tornano dal disco: di una persona solo se è a casa o fuori. */
    private val kept = things.map { if (it.kind == Kind.PERSON) it.copy(now = it.now.copy(value = null), since = null) else it }

    private fun copy(owner: String = "io", stamp: Long = 7) = Copy(owner, stamp, 3000, things, facts)

    /** [expected]: le cose come sono sul disco, o [things] per la copia che Plancia ha ancora in memoria. */
    private fun same(copy: Copy?, expected: List<Thing> = kept) {
        assertNotNull(copy)
        assertEquals(7L, copy!!.stamp)
        assertEquals(3000, copy.count)
        assertEquals(expected, copy.things)
        assertEquals(facts.entries, copy.facts.entries)
        assertEquals(facts.devices, copy.facts.devices)
        assertEquals(facts.areas, copy.facts.areas)
        assertEquals(facts.loose, copy.facts.loose)
        assertEquals(facts.at, copy.facts.at)
    }

    @Test
    fun `la copia torna com'era, anche dopo che Plancia è stata chiusa`() {
        val shelf = shelf()
        assertNull(shelf.copy("io"))
        shelf.change("io", shelf.turn) { old -> copy().also { assertNull(old) } }
        same(shelf.copy("io"), things)
        same(shelf().copy("io"))
        assertEquals(listOf(file.name), cache.list()!!.toList())
        // Lasciarla com'è non la tocca.
        shelf.change("io", shelf.turn) { null }
        same(shelf.copy("io"), things)
    }

    @Test
    fun `di una persona sul disco c'è solo se è a casa o fuori`() {
        val ginevra = Thing(
            id = "person.ginevra", title = "Ginevra", place = null, words = null, kind = Kind.PERSON, now = Now(state = "away", value = "Palestra"),
            offer = null, guarded = false, at = 1_766_000_000_000, since = 1_765_000_000_000,
        )
        val sensor = Thing(
            id = "sensor.mare", title = "Mare", place = null, words = null, kind = Kind.SENSOR, now = Now(value = "Mosso"),
            offer = null, guarded = false, at = 1_766_000_000_000,
        )
        val shelf = shelf()
        shelf.change("io", shelf.turn) { Copy("io", 7, 2, listOf(ginevra, sensor), facts) }
        assertEquals("Plancia accesa la sa ancora", listOf(ginevra, sensor), shelf.copy("io")!!.things)
        assertFalse(String(file.readBytes()).contains("Palestra"))
        assertEquals(listOf(ginevra.copy(now = Now(state = "away"), since = null), sensor), shelf().copy("io")!!.things)
    }

    @Test
    fun `la copia di un altro indirizzo non vale`() {
        val shelf = shelf()
        shelf.change("io", shelf.turn) { copy() }
        assertNull(shelf.copy("un altro"))
        assertNull(shelf().copy("un altro"))
        shelf.change("un altro", shelf.turn) { old -> copy("un altro").also { assertNull(old) } }
        assertNull(shelf.copy("io"))
        same(shelf().copy("un altro"))
    }

    @Test
    fun `per sapere se la copia c'è non la si legge tutta`() {
        assertFalse(shelf().has("io"))
        val shelf = shelf()
        shelf.change("io", shelf.turn) { copy() }
        assertTrue(shelf.has("io"))
        assertFalse(shelf.has("un altro"))
        assertTrue(shelf().has("io"))
        assertFalse(shelf().has("un altro"))
        val again = shelf()
        assertTrue(again.has("io"))
        same(again.copy("io"))
        file.writeBytes(byteArrayOf(1, 2))
        assertFalse(shelf().has("io"))
        shelf.drop()
        assertFalse(shelf.has("io"))
    }

    @Test
    fun `buttata la copia non c'è più, e chi leggeva da prima non la rimette`() {
        val shelf = shelf()
        shelf.change("io", shelf.turn) { copy() }
        val turn = shelf.turn
        File(cache, "myglass-things.new").writeText("rimasto a metà")
        shelf.drop()
        assertNull(shelf.copy("io"))
        assertEquals(emptyList<String>(), cache.list()!!.toList())
        shelf.change("io", turn) { throw AssertionError("non va nemmeno preparata") }
        assertNull(shelf.copy("io"))
        shelf.change("io", shelf.turn) { copy() }
        same(shelf.copy("io"), things)
    }

    @Test
    fun `una copia rovinata è come se non ci fosse`() {
        shelf().let { shelf -> shelf.change("io", shelf.turn) { copy() } }
        val good = file.readBytes()
        val broken = (0 until good.size step 13).map { good.copyOf(it) } +
            listOf(ByteArray(0), "testo".toByteArray(), ByteArray(4000) { -1 }, ByteArray(4000), good.copyOf().also { it[3] = 9 }, good.copyOf().also { it[good.size - 1] = 0 })
        for (bytes in broken) {
            file.writeBytes(bytes)
            assertNull("${bytes.size}", shelf().copy("io"))
        }
        // Un byte qualsiasi cambiato: la copia può essere diversa o mancare, mai far cadere Plancia.
        for (i in good.indices step 7) {
            file.writeBytes(good.copyOf().also { it[i] = (it[i] + 101).toByte() })
            shelf().copy("io")
        }
        file.writeBytes(good)
        same(shelf().copy("io"))
        // Una copia di una versione di prima non sa delle stanze, o sa troppo delle persone: si rilegge da capo.
        for (old in 1..2) {
            file.writeBytes(good.copyOf().also { it[3] = old.toByte() })
            assertNull(shelf().copy("io"))
            assertFalse(shelf().has("io"))
        }
    }

    @Test
    fun `gli interruttori sono file, e ricordano per cosa sono stati accesi`() {
        val shelf = shelf()
        assertNull(shelf.switch("on"))
        shelf.switch("on", "")
        shelf.switch("plain", "impronta")
        assertEquals("", shelf().switch("on"))
        assertEquals("impronta", shelf().switch("plain"))
        shelf.switch("on", null)
        assertNull(shelf().switch("on"))
        assertEquals(listOf("plain"), keep.list()!!.toList())
        assertFalse("la cartella dei backup non c'entra", File(cache, "plain").exists())
    }

    @Test
    fun `le note tornano com'erano`() {
        val shelf = shelf()
        assertEquals(Notes(), shelf.notes)
        val notes = Notes(
            read = Mark(1_766_000_000_000, Outcome.OK, 312),
            act = Mark(1_766_000_000_500, Outcome.NO_ANSWER),
            note = Mark(1_766_000_000_700, Outcome.DONE, TAKEN_BACK),
            good = mark("https://casa.example"),
            refusals = listOf(Refusal(mark("a"), -7, 1), Refusal(mark("b"), 432902426637, 1_766_000_000_000)),
        )
        shelf.note { notes }
        assertEquals(notes, shelf.notes)
        assertEquals(notes, shelf().notes)
        shelf.note { it.copy(good = null) }
        assertEquals(notes.copy(good = null), shelf().notes)
        shelf.note { Notes() }
        assertEquals(Notes(), shelf().notes)
    }

    @Test
    fun `delle note rovinate si tiene quello che si legge`() {
        val text = "read=boh ok 3\nact=5 done 0\n\ngood=abc\nrefused=a 1\nrefused=a uno 2\nrefused=b 3 4\nread=\n=\nnuova=cosa di dopo\nread=9 boh 1"
        assertEquals(Notes(act = Mark(5, Outcome.DONE), good = "abc", refusals = listOf(Refusal("b", 3, 4))), notesOf(text))
        assertEquals(Notes(), notesOf(""))
        assertTrue(textOf(Notes()).isEmpty())
    }
}
