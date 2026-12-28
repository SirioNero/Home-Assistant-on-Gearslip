package it.plancia.ha.door

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Chi può chiamare, dove può andare il token, quanti comandi. */
class RulesTest {

    // Chi può chiamare.

    private val digest = "e477a4794b984927360e9ae4a31e87cb08a26c54e0e27e4334116d1c7cdccc31"
    private val myGlass = "io.github.sirionero.myglass"

    @Test
    fun `passa solo il pacchetto della riga, con la sua impronta`() {
        val rows = listOf("$digest,$myGlass")
        val found = Callers.digests(rows, myGlass).single()
        assertEquals(32, found.size)
        assertEquals(digest, found.joinToString("") { "%02x".format(it) })
        for (other in listOf("$myGlass.dev", "io.github.sirionero.mycar", "io.github.sirionero", "$myGlass ", myGlass.uppercase(), "", null)) {
            assertTrue("$other", Callers.digests(rows, other).isEmpty())
        }
    }

    @Test
    fun `una riga rovinata non fa passare nessuno, e non ferma le altre`() {
        val broken = listOf("", ",", myGlass, ",$myGlass", "$digest,", digest, "${digest.drop(2)},$myGlass", "${digest}00,$myGlass",
            "zz${digest.drop(2)},$myGlass", "$digest,$myGlass,altro", "$digest;$myGlass", "*,$myGlass", "$digest,*")
        for (row in broken) assertTrue(row, Callers.digests(listOf(row), myGlass).isEmpty())
        assertTrue(Callers.digests(listOf("$digest,"), "").isEmpty())
        assertTrue(Callers.digests(emptyList(), myGlass).isEmpty())
        val good = "ab".repeat(32)
        assertArrayEquals(ByteArray(32) { 0xAB.toByte() }, Callers.digests(broken + " $good , $myGlass ", myGlass).single())
        assertEquals(2, Callers.digests(listOf("$digest,$myGlass", "$good,$myGlass"), myGlass).size)
        assertEquals(listOf(myGlass), Callers.packages(broken + "$digest,$myGlass" + "$good,$myGlass"))
    }

    /** Il file vero: una riga sola nella lista della porta, e myGlass non tra gli schermi d'auto. */
    @Test
    fun `la lista della porta ha solo myGlass, e quella dell'auto no`() {
        val arrays = File("src/main/res/values/arrays.xml").readText()
        fun rows(name: String) = arrays.substringAfter("<string-array name=\"$name\">").substringBefore("</string-array>")
            .let { Regex("<item>(.*?)</item>").findAll(it).map { row -> row.groupValues[1] }.toList() }
        assertEquals(listOf("$digest,$myGlass"), rows("myglass_allowlist"))
        assertTrue(rows("hosts_allowlist").isNotEmpty())
        assertTrue(rows("hosts_allowlist").none { it.contains("myglass", ignoreCase = true) })
        assertFalse(arrays.contains("$myGlass.dev"))
    }

    // Dove può andare il token.

    private val home = "http://casa.example:8123"
    private val away = "https://fuori.example"
    private val also = "https://altro.example"
    private val wifi = Net(1, near = true)
    private val mobile = Net(2, near = false)
    private val now = 1_700_000_000_000

    private fun roads(addresses: List<String>, plain: Boolean = false, net: Net? = wifi, refusals: List<Refusal> = emptyList(), good: String? = null, at: Long = now) =
        roads(Account(addresses, "token"), plain, net, refusals, good, at).let { it.no?.code ?: it.addresses.joinToString(" ") }

    @Test
    fun `con un https si prova solo quello, su ogni rete`() {
        for (net in listOf(wifi, mobile)) for (plain in listOf(true, false)) {
            assertEquals(away, roads(listOf(home, away), plain, net))
            assertEquals(away, roads(listOf(away, home), plain, net))
        }
        assertEquals("$away $also", roads(listOf(away, also)))
        assertEquals("prima quello che ha risposto", "$also $away", roads(listOf(away, also), good = mark(also)))
        assertEquals(away, roads(listOf(home, away), good = mark(home)))
        assertEquals("HTTPS://x", roads(listOf("HTTPS://x", home)))
    }

    @Test
    fun `con soli http serve il sì, e mai dalla sola rete cellulare`() {
        assertEquals("not_set_up", roads(listOf(home)))
        assertEquals("not_set_up", roads(listOf(home), net = null))
        assertEquals(home, roads(listOf(home), plain = true))
        assertEquals("no_network", roads(listOf(home), plain = true, net = mobile))
        assertEquals("no_network", roads(listOf(home), plain = true, net = null))
        assertEquals("http://b $home", roads(listOf(home, "http://b"), plain = true, good = mark("http://b")))
    }

    @Test
    fun `senza indirizzo o senza token non si comincia`() {
        assertEquals("not_set_up", roads(emptyList(), plain = true))
        assertEquals("not_set_up", roads(listOf(""), plain = true))
        assertTrue(missing(Account(listOf(away), " "), plain = true))
        assertFalse(missing(Account(listOf(away), "t"), plain = false))
        assertTrue(missing(Account(listOf(home), "t"), plain = false))
        assertFalse(missing(Account(listOf(home), "t"), plain = true))
        assertEquals("no_network", roads(listOf(away), net = null))
    }

    @Test
    fun `un rifiuto si ricorda per quell'indirizzo, quella rete e un'ora`() {
        val no = listOf(Refusal(mark(away, "token"), wifi.id, now))
        assertEquals("refused", roads(listOf(away), refusals = no))
        assertEquals("refused", roads(listOf(home, away), plain = true, refusals = no))
        assertEquals("un altro indirizzo si prova", also, roads(listOf(away, also), refusals = no))
        assertEquals("un'altra rete", away, roads(listOf(away), net = mobile, refusals = no))
        assertEquals("refused", roads(listOf(away), refusals = no, at = now + 59 * 60_000))
        assertEquals("un'ora dopo", away, roads(listOf(away), refusals = no, at = now + 60 * 60_000))
        assertEquals("l'orologio è tornato indietro", away, roads(listOf(away), refusals = no, at = now - 1))
        assertEquals("refused", roads(listOf(away, also), refusals = no + Refusal(mark(also, "token"), wifi.id, now)))
        assertEquals("un altro token si prova", away, roads(listOf(away), refusals = listOf(Refusal(mark(away, "quello di prima"), wifi.id, now))))
    }

    // Quanti comandi.

    @Test
    fun `la stessa cosa non due volte in un secondo, e venti al minuto`() {
        val pace = Pace()
        assertTrue(pace.take("a", 0))
        assertFalse(pace.take("a", 999))
        assertTrue(pace.take("b", 999))
        assertTrue(pace.take("a", 1_000))
        for (i in 4..20) assertTrue("$i", pace.take("x$i", 2_000))
        assertFalse("il ventunesimo", pace.take("y", 2_001))
        assertFalse(pace.take("y", 59_999))
        assertTrue("il primo ha un minuto", pace.take("y", 60_000))
        assertFalse(pace.take("z", 60_001))
        assertTrue(pace.take("z", 200_000))
    }

    @Test
    fun `un passo più corto, per le voci degli elenchi`() {
        val pace = Pace(most = 10)
        for (i in 1..10) assertTrue("$i", pace.take("x$i", i.toLong()))
        assertFalse("l'undicesimo", pace.take("y", 11))
        assertFalse("anche con la stessa cosa", pace.take("x1", 2_000))
        assertTrue("il primo ha un minuto", pace.take("y", 60_001))
    }

    @Test
    fun `un'impronta non dice cosa c'era`() {
        assertEquals(64, mark(home).length)
        assertFalse(mark(home) == mark(away))
        assertFalse(mark("a", "bc") == mark("ab", "c"))
        assertNull(Regex("casa|example").find(mark(home)))
    }
}
