package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quali cose vanno nell'elenco, con che nome, in che ordine, e quali non si comandano. */
class ListingTest {

    private val at = 1_700_000_000_000

    private fun raw(id: String, name: String?, state: String = "off", deviceClass: String? = null) =
        Raw(id, state, mapOf("friendly_name" to name, "device_class" to deviceClass, "supported_features" to Int.MAX_VALUE))

    private fun facts(
        entries: Map<String, Entry> = emptyMap(),
        devices: Map<String, Device> = emptyMap(),
        areas: Map<String, String> = emptyMap(),
    ) = Facts(entries, devices, areas, emptySet(), at)

    private fun one(raw: Raw, facts: Facts = facts()): Thing = listing(listOf(raw), facts, at).single()

    /** Una cosa con questo nome, di questo dispositivo e in questa stanza: si comanda? */
    private fun allowed(id: String, name: String, device: String? = null, room: String? = null, deviceClass: String? = null): Boolean {
        val facts = facts(
            entries = mapOf(id to Entry(area = null, device = "d", aside = false)),
            devices = mapOf("d" to Device(listOfNotNull(device), "a", null)),
            areas = if (room == null) emptyMap() else mapOf("a" to room),
        )
        return one(raw(id, name, deviceClass = deviceClass), facts).allowed(more = true)
    }

    @Test
    fun `una parola pericolosa toglie il verbo, dovunque sia`() {
        for (name in listOf("Apricancello", "Cancelletto", "Apriporta", "Elettroserratura", "Portoncino", "Basculante", "Antifurto", "Garagentor")) {
            for (id in listOf("switch.x", "input_boolean.x", "button.x", "input_button.x", "script.x", "scene.x", "climate.x")) {
                assertFalse("$id $name", allowed(id, name))
            }
            assertFalse(name, allowed("cover.x", name, deviceClass = "shutter"))
        }
        assertTrue(allowed("switch.rele_2", "Relè 2"))
        assertFalse(allowed("switch.rele_2", "Relè 2", room = "Cancello"))
        assertFalse(allowed("switch.rele_2", "Relè 2", device = "Centralina cancello"))
        assertFalse(allowed("switch.rele_cancello", "Relè 2"))
        assertFalse(allowed("switch.vorota", "Relè 2"))
        // Il russo e il greco in lettere latine valgono dovunque, non solo nell'id: basta il primo interruttore per una cover.
        for (name in listOf("Vorota", "Kalitka", "Ohrana", "Klidaria", "Sinagermos", "Pyli")) {
            assertFalse(name, allowed("cover.shelly_3", name, deviceClass = "shutter"))
            assertFalse(name, allowed("cover.shelly_3", "Uscita 3", device = name, deviceClass = "shutter"))
            assertFalse(name, allowed("cover.shelly_3", "Uscita 3", room = name, deviceClass = "shutter"))
        }
        assertTrue(allowed("cover.shelly_3", "Uscita 3", device = "Shelly", room = "Spalnya", deviceClass = "shutter"))
    }

    @Test
    fun `la tapparella di un negozio è una saracinesca`() {
        fun blind(name: String, room: String? = null, device: String? = null, id: String = "cover.shelly_3") =
            allowed(id, name, device = device, room = room, deviceClass = "shutter")
        val shops = listOf(
            "Avvolgibile negozio", "Tapparella negozio", "Tapparella magazzino", "Volet boutique", "Volet magasin", "Cierre tienda",
            "Persiana local", "Shop shutter", "Shutter shopfront", "Rollladen Laden", "Laden Rollladen", "Rollo Geschäft",
            "Persiana loja", "Estores da loja", "Ρολό καταστήματος", "Жалюзи магазин", "Zhalyuzi magazin", "店铺卷帘",
        )
        assertEquals(emptyList<String>(), shops.filter { blind(it) })
        for (room in listOf("Negozio", "Shop", "Laden", "Tienda", "Magasin", "Loja", "Κατάστημα", "Магазин", "商店")) {
            assertFalse(room, blind("Uscita 3", room = room))
            assertFalse(room, blind("Uscita 3", device = room))
        }
        assertFalse(blind("Uscita 3", id = "cover.tapparella_negozio"))
        assertFalse(blind("Uscita 3", id = "cover.rollladen_laden"))
        // "Laden" è anche l'anta di una finestra, e un'officina di casa non è un negozio.
        for (name in listOf("Laden links", "Fensterladen", "Workshop blind", "Tapparella studio", "Rollladen Büro")) assertTrue(name, blind(name))
        // Le altre cose di un negozio restano quello che sono.
        for (id in listOf("switch.x", "climate.x", "scene.x")) {
            assertTrue(id, allowed(id, "Insegna negozio", room = "Negozio"))
            // Tranne se muovono quella tapparella.
            assertFalse(id, allowed(id, "Tapparella negozio"))
            assertFalse(id, allowed(id, "Rollo", room = "Laden"))
            assertTrue(id, allowed(id, "Tapparella", room = "Studio"))
        }
    }

    @Test
    fun `una luce, un ventilatore, un lettore e un aspirapolvere lo tengono`() {
        for (id in listOf("light.x", "fan.x", "media_player.x", "vacuum.x")) {
            assertTrue(id, allowed(id, "Luce garage"))
            assertTrue(id, allowed(id, "Cancello", device = "Porta", room = "Garage"))
        }
        assertTrue(allowed("cover.x", "Tapparella portafinestra", deviceClass = "shutter"))
        assertTrue(allowed("cover.tapparella_porta_finestra", "Tapparella porta finestra", room = "Cucina", deviceClass = "shutter"))
    }

    @Test
    fun `una luce che dice di aprire è un relè, e non si comanda`() {
        val openers = listOf(
            "Apricancello", "Apriporta", "Apri garage", "Sblocca portone", "Apertura cancello", "Unlock door", "Garage opener",
            "Open gate", "GateOpen", "Door release", "Buzz in", "Türöffner", "Tor öffnen", "Tor auf", "Entriegeln", "Ouvre-porte",
            "Ouverture portail", "Déverrouiller", "Abrepuertas", "Abrir garaje", "Abrir portão", "Destravar", "Ξεκλείδωμα",
            "Άνοιγμα πόρτας", "Открыть ворота", "Otkryt vorota", "Разблокировать", "开门", "打开车库",
        )
        val lamps = listOf(
            "Luce garage", "Luce cancello", "Cancello", "Faretto portone", "Luce serratura", "Luce open space", "Luci aprile",
            "Garage door light", "Gate", "Torlicht", "Türlicht", "Licht Garage", "Lumière portail", "Luz portón", "Luz garagem",
            "Φως γκαράζ", "Свет в гараже", "门灯", "车库灯", "Openhab", "Lampada apertura",
        )
        for (id in listOf("light.shelly_1", "fan.shelly_1", "media_player.shelly_1", "vacuum.shelly_1")) {
            assertEquals(emptyList<String>(), openers.filter { allowed(id, it) })
            assertEquals(emptyList<String>(), openers.filter { allowed(id, "Uscita 1", device = it) })
            assertEquals(emptyList<String>(), lamps.filterNot { allowed(id, it, device = it, room = "Cancello") })
        }
        assertFalse(allowed("light.apricancello", "Uscita 1"))
        assertFalse(allowed("light.open_gate", "Uscita 1"))
        assertTrue(allowed("light.luce_garage", "Uscita 1"))
    }

    @Test
    fun `una luce che si chiama come il relè di un cancello è quel relè, se non dice di essere una luce`() {
        val relays = listOf(
            "Relè cancello", "Impulso cancello", "Comando garage", "Motore basculante", "Telecomando box", "Pulsante portone",
            "Automazione cancello", "Gate relay", "Garage door relay", "Gate pulse", "Garage trigger", "Gate motor", "Gate button",
            "GarageRemote", "Gate controller", "Relais Tor", "Torrelais", "Torantrieb", "Garagentormotor", "Türtaster", "Relais portail",
            "Moteur portail", "Impulsion garage", "Télécommande portail", "Bouton porte", "Relé puerta", "Mando garaje", "Motor portón",
            "Relé portão", "Botoeira portão", "Acionador garagem", "Ρελέ γκαράζ", "Μοτέρ γκαραζόπορτας", "Μπουτόν πόρτας", "Rele gkaraz",
            "Реле ворот", "Привод ворот", "Кнопка двери", "Rele vorota", "大门继电器", "车库门电机", "车库遥控",
        )
        val lamps = listOf(
            "Relè luce garage", "Pulsante luce cancello", "Garage light relay", "Gate LED controller", "Relais Torlicht",
            "Licht Garage Taster", "Relais lumière portail", "Relé luz garaje", "Ρελέ φως γκαράζ", "Реле свет гараж", "车库灯继电器",
            "Relè cucina", "Motore", "Button 1", "Interruttore garage",
        )
        assertEquals(emptyList<String>(), relays.filter { allowed("light.shelly_1", it) })
        assertEquals(emptyList<String>(), lamps.filterNot { allowed("light.shelly_1", it) })
        for (fan in listOf("Motore ventola garage", "Garage fan relay", "Relais Lüfter Garage")) assertTrue(fan, allowed("fan.shelly_1", fan))
        assertFalse("il nome non dice niente, l'id sì", allowed("light.rele_cancello", "Uscita 1"))
        assertFalse("è il primo relè del cancello", allowed("light.shelly_1", "Relè 1", device = "Cancello"))
        assertFalse(allowed("light.shelly_1", "Uscita 1", device = "Relè cancello"))
        assertTrue("ma una luce lo dice lei", allowed("light.shelly_1", "Luce cortile", device = "Relè cancello"))
        assertFalse(allowed("light.shelly_1", "Relè 2", device = "Luci e cancello"))
    }

    @Test
    fun `chi non si comanda lo dice al posto delle parole di Home Assistant`() {
        val gate = one(raw("switch.x", "Cancello"))
        assertNull(gate.verb(more = true))
        assertEquals("non si comanda da qui", gate.value("non si comanda da qui"))
        assertEquals("off", gate.now.state)
        assertNull(one(raw("switch.x", "Presa")).value("non si comanda da qui"))
        // Una serratura e un sensore non hanno mai un tasto: non c'è niente da spiegare.
        assertNull(one(raw("lock.x", "Porta", "jammed")).value("non si comanda da qui"))
        assertEquals("boh", one(raw("lock.x", "Porta", "boh")).value("non si comanda da qui"))
        assertNull(one(raw("binary_sensor.x", "Porta", "on", "door")).value("non si comanda da qui"))
    }

    @Test
    fun `sul dispositivo che apre non si comanda niente, nemmeno la luce`() {
        fun light(other: Raw, entry: Entry = Entry(null, "d", false), parent: String? = null): Thing {
            val facts = facts(
                entries = mapOf("light.x" to Entry(null, "d", false), other.id to entry),
                devices = mapOf("d" to Device(listOf("Shelly"), null, parent), "e" to Device(listOf("Shelly"), null, parent), "p" to Device(listOf("Shelly"), null, null)),
            )
            return listing(listOf(raw("light.x", "Luce"), other), facts, at).first { it.id == "light.x" }
        }
        assertFalse(light(raw("lock.x", "L")).allowed(true))
        assertFalse(light(raw("alarm_control_panel.x", "L")).allowed(true))
        for (it in listOf("garage", "gate", "door", "window", null)) assertFalse(it, light(raw("cover.x", "L", "open", it)).allowed(true))
        for (it in listOf("shutter", "curtain")) assertTrue(it, light(raw("cover.x", "L", "open", it)).allowed(true))
        assertTrue(light(raw("switch.x", "L")).allowed(true))
        // Anche se la serratura è nascosta, o è un'impostazione: apre lo stesso.
        assertFalse(light(raw("lock.x", "L"), Entry(null, "d", aside = true)).allowed(true))
        // Un altro dispositivo non c'entra, a meno che siano parti dello stesso.
        assertTrue(light(raw("lock.x", "L"), Entry(null, "e", false)).allowed(true))
        assertFalse(light(raw("lock.x", "L"), Entry(null, "e", false), parent = "p").allowed(true))
        assertFalse(light(raw("lock.x", "L"), Entry(null, "p", false), parent = "p").allowed(true))
        assertTrue(light(raw("lock.x", "L"), Entry(null, null, false)).allowed(true))
    }

    @Test
    fun `una cover del dispositivo senza stato potrebbe essere un cancello`() {
        val facts = facts(
            entries = mapOf("switch.x" to Entry(null, "d", false), "cover.y" to Entry(null, "d", false)),
            devices = mapOf("d" to Device(listOf("Shelly"), null, null)),
        )
        assertEquals(listOf("cover.y"), facts.coversBeside("switch.x"))
        assertFalse(one(raw("switch.x", "Presa"), facts).allowed(true))
    }

    /** Un gruppo di nome innocuo con dentro [parts]: si può comandare? */
    private fun group(id: String, vararg parts: Raw, facts: Facts = facts(), deviceClass: String? = null, key: String = "entity_id"): Boolean {
        val group = raw(id, "Tutte", deviceClass = deviceClass).let { it.copy(attributes = it.attributes + (key to parts.map(Raw::id))) }
        return listing(listOf(group) + parts, facts, at).first { it.id == id }.allowed(more = true)
    }

    @Test
    fun `un gruppo apre quello che ha dentro`() {
        val blind = raw("cover.sala", "Tapparella sala", "closed", "shutter")
        for (key in listOf("entity_id", "group_entities")) {
            fun shutters(vararg parts: Raw) = group("cover.tutte", *parts, deviceClass = "shutter", key = key)
            assertTrue(key, shutters(blind, raw("cover.studio", "Tenda studio", "closed", "curtain")))
            for (it in listOf("garage", "gate", "door", "window", null)) assertFalse("$key $it", shutters(blind, raw("cover.b", "B", "closed", it)))
            assertFalse(key, shutters(blind, raw("cover.b", "Tapparella box", "closed", "shutter")))
            assertFalse(key, shutters(blind, raw("cover.b", "Tapparella negozio", "closed", "shutter")))
            assertTrue(key, group("switch.tutte", raw("switch.a", "Presa"), raw("switch.b", "Stampante"), key = key))
            assertFalse(key, group("switch.tutte", raw("switch.a", "Presa"), raw("switch.cancello", "Relè 2"), key = key))
            assertFalse(key, group("switch.tutte", raw("switch.a", "Presa"), raw("switch.b", "Vorota"), key = key))
        }
        // La luce del garage è una luce anche in un gruppo. Una che dice di aprirlo no.
        assertTrue(group("light.tutte", raw("light.a", "Luce garage"), raw("light.b", "Luce cancello")))
        assertFalse(group("light.tutte", raw("light.a", "Luce garage"), raw("light.b", "Apricancello")))
    }

    @Test
    fun `di un gruppo conta anche dove sta quello che ha dentro`() {
        val relay = raw("switch.b", "Relè 2")
        fun placed(room: String, vararg beside: Pair<String, Entry>) = facts(
            entries = mapOf("switch.b" to Entry(null, "d", false), *beside),
            devices = mapOf("d" to Device(listOf("Shelly"), "a", null)),
            areas = mapOf("a" to room),
        )
        assertTrue(group("switch.tutte", relay, facts = placed("Cucina")))
        assertFalse(group("switch.tutte", relay, facts = placed("Cancello")))
        assertFalse("ha accanto una serratura", group("switch.tutte", relay, facts = placed("Cucina", "lock.x" to Entry(null, "d", false))))
        // Di solito chi sta in un gruppo è nascosto: apre lo stesso.
        val hidden = facts(entries = mapOf("cover.b" to Entry(null, null, aside = true)))
        assertFalse(group("cover.tutte", raw("cover.b", "B", "closed", "garage"), facts = hidden, deviceClass = "shutter"))
    }

    @Test
    fun `un gruppo dentro un altro, uno che non si vede dentro, e una scena`() {
        fun raw(id: String, vararg parts: String, deviceClass: String? = null) =
            Raw(id, "off", mapOf("friendly_name" to "Cosa", "device_class" to deviceClass, "entity_id" to parts.toList()))
        fun allowed(vararg states: Raw) = listing(states.toList(), facts(), at).first { it.id == states.first().id }.allowed(more = true)
        val relay = raw("switch.vorota")
        assertFalse(allowed(raw("switch.a", "switch.b"), raw("switch.b", "switch.c"), raw("switch.c", "switch.vorota"), relay))
        assertTrue(allowed(raw("switch.a", "switch.b"), raw("switch.b", "switch.c"), raw("switch.c", "switch.d"), raw("switch.d")))
        // Due che dicono di stare uno dentro l'altro.
        assertTrue(allowed(raw("switch.a", "switch.b"), raw("switch.b", "switch.a")))
        assertFalse(allowed(raw("switch.a", "switch.b"), raw("switch.b", "switch.a", "switch.vorota"), relay))
        // Di una cover che non c'è non si sa cos'è, e un "group" ha dentro di tutto.
        assertFalse(allowed(raw("cover.a", "cover.mai_vista", deviceClass = "shutter")))
        assertFalse(allowed(raw("switch.a", "group.tutto")))
        assertTrue(allowed(raw("switch.a", "switch.mai_vista")))
        // Una scena dice cosa cambia: se sblocca la porta di casa non è solo una scena.
        assertTrue(allowed(raw("scene.sera", "light.garage", "cover.sala"), raw("cover.sala", deviceClass = "shutter")))
        for (it in listOf("lock.ingresso", "alarm_control_panel.casa", "siren.casa", "cover.garage", "switch.cancello")) {
            assertFalse(it, allowed(raw("scene.sera", "light.sala", it)))
        }
        // Chi ne ha una sola la scrive senza lista.
        assertFalse(allowed(Raw("switch.a", "off", mapOf("entity_id" to "lock.x"))))
    }

    @Test
    fun `quello che contiene la cosa conta anche col suo nome di prima`() {
        val facts = facts(
            entries = mapOf("switch.x" to Entry("stanza", "parte", false)),
            devices = mapOf("parte" to Device(listOf("Uscita 1"), null, "tutto"), "tutto" to Device(listOf("Centralina", "Garage opener"), "fuori", null)),
            areas = mapOf("stanza" to "Studio", "fuori" to "Giardino"),
        )
        assertFalse(one(raw("switch.x", "Relè"), facts).allowed(true))
        assertEquals("Studio", one(raw("switch.x", "Relè"), facts).place)
        val gate = facts(facts.entries, mapOf("parte" to Device(listOf("Uscita 1"), null, "tutto"), "tutto" to Device(listOf("Centralina"), "fuori", null)), mapOf("stanza" to "Studio", "fuori" to "Cancello"))
        assertFalse(one(raw("switch.x", "Relè"), gate).allowed(true))
    }

    @Test
    fun `un dispositivo che dice di stare dentro se stesso non blocca niente`() {
        val facts = facts(mapOf("light.x" to Entry(null, "d", false)), mapOf("d" to Device(listOf("Luce"), null, "e"), "e" to Device(listOf("Luce"), null, "d")))
        assertTrue(one(raw("light.x", "Luce"), facts).allowed(true))
    }

    @Test
    fun `resta fuori quello che è nascosto, le impostazioni e quello che non è nella tabella`() {
        val facts = facts(mapOf("switch.nascosta" to Entry(null, null, aside = true), "switch.x" to Entry(null, null, false)))
        val states = listOf(raw("switch.nascosta", "A"), raw("switch.x", "B"), raw("switch.fuori_registro", "C"), raw("automation.x", "D"), raw("siren.x", "E"))
        assertEquals(listOf("switch.x", "switch.fuori_registro"), listing(states, facts, at).map { it.id })
    }

    @Test
    fun `la stanza ha anche il suo numero, e una persona non ne ha`() {
        val long = "x".repeat(ID + 1)
        val facts = facts(
            entries = mapOf(
                "light.a" to Entry("cucina", "d", false), "light.b" to Entry(null, "d", false), "light.c" to Entry(null, null, false),
                "person.x" to Entry("cucina", null, false), "light.d" to Entry(long, null, false), "light.e" to Entry("vuota", null, false),
                "light.f" to Entry("sparita", "d", false),
            ),
            devices = mapOf("d" to Device(listOf("Lampada"), "sala", null)),
            areas = mapOf("cucina" to "Cucina", "sala" to "Sala", long to "Lunga", "vuota" to " "),
        )
        fun thing(id: String) = one(raw(id, "Cosa"), facts)
        assertEquals(listOf("Cucina", "cucina"), thing("light.a").run { listOf(place, room) })
        assertEquals("quella del dispositivo", listOf("Sala", "sala"), thing("light.b").run { listOf(place, room) })
        assertEquals("una stanza che non c'è più non conta", listOf("Sala", "sala"), thing("light.f").run { listOf(place, room) })
        assertEquals(listOf(null, null), thing("light.c").run { listOf(place, room) })
        assertNull(thing("person.x").room)
        assertNull("un numero troppo lungo per il patto", thing("light.d").room)
        assertEquals("Lunga", thing("light.d").place)
        assertEquals("una stanza senza nome non è una stanza", listOf(null, null), thing("light.e").run { listOf(place, room) })
    }

    @Test
    fun `nome, stanza e parole in più`() {
        val facts = facts(
            entries = mapOf("light.a" to Entry("cucina", "d", false), "light.b" to Entry(null, "d", false), "light.c" to Entry(null, null, false)),
            devices = mapOf("d" to Device(listOf("Lampada Hue", "LCT007"), "sala", null)),
            areas = mapOf("cucina" to "Cucina", "sala" to "Sala"),
        )
        fun thing(id: String, name: String?) = one(raw(id, name), facts)
        assertEquals(listOf("Luce", "Cucina", "Lampada Hue"), thing("light.a", " Luce ").run { listOf(title, place, words) })
        assertEquals("Sala", thing("light.b", "Luce").place)
        assertNull(thing("light.c", "Luce").place)
        assertNull(thing("light.c", "Luce").words)
        assertNull("è già nel nome", thing("light.a", "La lampada hue piccola").words)
        assertEquals("luce del bagno", thing("light.luce_del_bagno", null).title)
        assertEquals("luce del bagno", thing("light.luce_del_bagno", "  ").title)
        assertEquals(TITLE, thing("light.x", "x".repeat(300)).title.length)
    }

    @Test
    fun `una parola pericolosa conta anche dove il nome si taglia`() {
        val long = one(raw("switch.x", "Presa ".repeat(40) + "cancello"))
        assertFalse(long.title.contains("cancello"))
        assertFalse(long.allowed(true))
    }

    @Test
    fun `un id troppo lungo resta fuori, non si taglia`() {
        assertEquals(1, listing(listOf(raw("light." + "x".repeat(ID - 6), "A")), facts(), at).size)
        assertEquals(0, listing(listOf(raw("light." + "x".repeat(ID - 5), "A")), facts(), at).size)
    }

    @Test
    fun `tremila cose, prima quelle che si comandano`() {
        val states = (1..1000).flatMap {
            listOf(raw("sensor.s$it", "A sensore $it", "21.5"), raw("switch.p$it", "B presa $it"), raw("light.l$it", "C luce $it"))
        } + raw("switch.cancello", "A cancello") + raw("lock.x", "A porta")
        val list = listing(states.shuffled(java.util.Random(1)), facts(), at)
        assertEquals(3002, list.size)
        assertTrue(list.take(1000).all { it.kind == Kind.LIGHT })
        assertTrue(list.drop(1000).take(1000).all { it.kind == Kind.SWITCH })
        assertEquals("A cancello", list[2000].title)
        assertEquals(listOf("C luce 1", "C luce 10", "C luce 100"), list.take(3).map { it.title })
        assertEquals("lo stesso ordine a ogni lettura", list, listing(states.shuffled(java.util.Random(2)), facts(), at))
    }

    @Test
    fun `i registri valgono un'ora, e finché non arriva una cosa nuova`() {
        val facts = Facts(mapOf("light.a" to Entry(null, null, false)), emptyMap(), emptyMap(), setOf("light.b"), at)
        assertTrue(facts.cover(listOf("light.a", "light.b"), at))
        assertFalse(facts.cover(listOf("light.a", "light.c"), at))
        assertTrue(facts.cover(listOf("light.a"), at + 59 * 60_000))
        assertFalse(facts.cover(listOf("light.a"), at + 60 * 60_000))
        assertFalse("l'orologio è tornato indietro", facts.cover(listOf("light.a"), at - 1))
    }
}
