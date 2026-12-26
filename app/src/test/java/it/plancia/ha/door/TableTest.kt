package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La tabella chiusa: ogni riga del compito, i verbi offerti, i servizi, gli stati. */
class TableTest {

    private val all = Int.MAX_VALUE

    private fun raw(id: String, state: String, deviceClass: String? = null, features: Int = all, vararg more: Pair<String, Any?>) =
        Raw(id, state, mapOf("device_class" to deviceClass, "supported_features" to features, *more))

    private fun offer(raw: Raw): Verb? = offered(kindOf(raw.domain, raw.deviceClass)!!, raw)
    private fun now(raw: Raw): Now = nowOf(kindOf(raw.domain, raw.deviceClass)!!, raw)

    /** La riga che va a myGlass, col secondo interruttore acceso. */
    private fun row(raw: Raw): Map<String, Any?> =
        listing(listOf(raw), Facts(emptyMap(), emptyMap(), emptyMap(), emptySet(), 0), 0).single().row(more = true, "non si comanda da qui")

    @Test
    fun `ogni dominio ha il suo tipo, e quello che non è nella tabella non va nell'elenco`() {
        val kinds = mapOf(
            "light" to Kind.LIGHT, "fan" to Kind.FAN, "media_player" to Kind.MEDIA, "vacuum" to Kind.VACUUM,
            "switch" to Kind.SWITCH, "input_boolean" to Kind.SWITCH, "climate" to Kind.CLIMATE, "scene" to Kind.SCENE,
            "script" to Kind.SCRIPT, "button" to Kind.BUTTON, "input_button" to Kind.BUTTON, "lock" to Kind.LOCK,
            "alarm_control_panel" to Kind.ALARM, "sensor" to Kind.SENSOR, "binary_sensor" to Kind.SENSOR,
        )
        for ((domain, kind) in kinds) assertEquals(domain, kind, kindOf(domain, null))
        assertEquals(kinds.keys + "cover", DOMAINS.toSet())
        for (domain in listOf("automation", "person", "siren", "valve", "camera", "lawn_mower", "remote", "select", "number", "update", "")) {
            assertNull(domain, kindOf(domain, null))
        }
    }

    @Test
    fun `una cover è una tapparella solo se lo dice la sua classe`() {
        for (it in listOf("awning", "blind", "curtain", "shade", "shutter")) assertEquals(it, Kind.BLIND, kindOf("cover", it))
        assertEquals(Kind.GARAGE, kindOf("cover", "garage"))
        assertEquals(Kind.GATE, kindOf("cover", "gate"))
        for (it in listOf("door", "window", "damper", "una nuova", "Shutter", "", null)) assertEquals(it, Kind.DOOR, kindOf("cover", it))
    }

    @Test
    fun `cosa si comanda, e cosa solo col secondo interruttore`() {
        val first = mapOf(
            Kind.LIGHT to "on off", Kind.FAN to "on off", Kind.BLIND to "open close stop", Kind.MEDIA to "play pause",
            Kind.VACUUM to "start dock",
        )
        val second = mapOf(
            Kind.SWITCH to "on off", Kind.CLIMATE to "on off", Kind.SCENE to "run", Kind.SCRIPT to "run", Kind.BUTTON to "press",
        )
        for (kind in Kind.entries) {
            val verbs = kind.verbs.joinToString(" ") { it.code }
            val thing = Thing("x.y", "Y", null, null, kind, Now(), kind.verbs.firstOrNull(), false, 0)
            assertEquals(kind.code, first[kind] ?: second[kind] ?: "", verbs)
            assertEquals(kind.code, kind in first, thing.allowed(more = false))
            assertEquals(kind.code, kind in first || kind in second, thing.allowed(more = true))
            assertEquals(kind.code, thing.offer?.takeIf { kind in first }, thing.verb(more = false))
            assertFalse(kind.code, thing.copy(guarded = true).allowed(more = true))
            assertNull(kind.code, thing.copy(guarded = true).verb(more = true))
        }
        assertEquals(setOf(Kind.GARAGE, Kind.GATE, Kind.DOOR, Kind.LOCK, Kind.ALARM, Kind.SENSOR), Kind.entries.filter { it.verbs.isEmpty() }.toSet())
    }

    @Test
    fun `il servizio è quello del verbo, e nessuno è toggle`() {
        val services = mapOf(
            "on" to "turn_on", "off" to "turn_off", "open" to "open_cover", "close" to "close_cover", "stop" to "stop_cover",
            "play" to "media_play", "pause" to "media_pause", "start" to "start", "dock" to "return_to_base", "run" to "turn_on",
            "press" to "press",
        )
        assertEquals(services, Verb.entries.associate { it.code to it.service })
        assertEquals(Verb.DOCK, Verb.of("dock"))
        for (it in listOf("toggle", "ON", "", null, "unlock", "turn_on")) assertNull(it, Verb.of(it))
    }

    @Test
    fun `il verbo offerto dipende dallo stato`() {
        for (domain in listOf("light", "fan", "switch", "input_boolean")) {
            assertEquals(domain, Verb.ON, offer(raw("$domain.x", "off")))
            assertEquals(domain, Verb.OFF, offer(raw("$domain.x", "on")))
            assertNull(domain, offer(raw("$domain.x", "boh")))
        }
        assertEquals(Verb.OPEN, offer(raw("cover.x", "closed", "shutter")))
        assertEquals(Verb.CLOSE, offer(raw("cover.x", "open", "shutter")))
        assertEquals(Verb.STOP, offer(raw("cover.x", "opening", "shutter")))
        assertEquals(Verb.STOP, offer(raw("cover.x", "closing", "shutter")))
        assertEquals(Verb.PAUSE, offer(raw("media_player.x", "playing")))
        assertEquals(Verb.PAUSE, offer(raw("media_player.x", "buffering")))
        assertEquals(Verb.PLAY, offer(raw("media_player.x", "paused")))
        assertEquals(Verb.PLAY, offer(raw("media_player.x", "idle")))
        assertNull(offer(raw("media_player.x", "off")))
        assertEquals(Verb.DOCK, offer(raw("vacuum.x", "cleaning")))
        for (state in listOf("docked", "idle", "paused", "returning", "error")) assertEquals(state, Verb.START, offer(raw("vacuum.x", state)))
        assertEquals(Verb.ON, offer(raw("climate.x", "off")))
        for (state in listOf("heat", "cool", "auto", "heat_cool", "dry", "fan_only")) assertEquals(state, Verb.OFF, offer(raw("climate.x", state)))
        assertEquals(Verb.RUN, offer(raw("scene.x", "2026-12-24T20:00:00+00:00")))
        assertEquals(Verb.RUN, offer(raw("script.x", "off")))
        assertNull(offer(raw("script.x", "on")))
        assertEquals(Verb.PRESS, offer(raw("button.x", "2026-12-24T20:00:00+00:00")))
        assertEquals(Verb.PRESS, offer(raw("input_button.x", "2026-12-24T20:00:00+00:00")))
        for (state in listOf("open", "closed", "opening")) {
            assertNull(offer(raw("cover.x", state, "garage")))
            assertNull(offer(raw("cover.x", state, "gate")))
            assertNull(offer(raw("cover.x", state, "door")))
            assertNull(offer(raw("cover.x", state)))
        }
        for (id in listOf("lock.x", "alarm_control_panel.x", "sensor.x", "binary_sensor.x")) assertNull(id, offer(raw(id, "on")))
    }

    @Test
    fun `quello che la cosa non sa fare non è offerto`() {
        assertNull(offer(raw("cover.x", "closed", "shutter", 0)))
        assertEquals(Verb.OPEN, offer(raw("cover.x", "closed", "shutter", 1)))
        assertNull(offer(raw("cover.x", "open", "shutter", 1)))
        assertEquals(Verb.CLOSE, offer(raw("cover.x", "open", "shutter", 2)))
        assertNull(offer(raw("cover.x", "opening", "shutter", 1 + 2)))
        assertEquals(Verb.STOP, offer(raw("cover.x", "opening", "shutter", 1 + 2 + 8)))
        assertNull(offer(raw("media_player.x", "playing", null, 16384)))
        assertEquals(Verb.PAUSE, offer(raw("media_player.x", "playing", null, 1)))
        assertNull(offer(raw("media_player.x", "paused", null, 1)))
        assertEquals(Verb.PLAY, offer(raw("media_player.x", "paused", null, 16384)))
        assertEquals(Verb.DOCK, offer(raw("vacuum.x", "cleaning", null, 16)))
        assertNull(offer(raw("vacuum.x", "cleaning", null, 8192)))
        assertEquals(Verb.START, offer(raw("vacuum.x", "docked", null, 8192)))
        assertNull(offer(raw("climate.x", "off", null, 128)))
        assertEquals(Verb.ON, offer(raw("climate.x", "off", null, 256)))
        assertNull(offer(raw("climate.x", "heat", null, 256)))
        assertEquals(Verb.OFF, offer(raw("climate.x", "heat", null, 128)))
        // Luci e ventilatori si accendono e si spengono sempre.
        assertEquals(Verb.ON, offer(raw("light.x", "off", null, 0)))
        assertEquals(Verb.OFF, offer(raw("fan.x", "on", null, 0)))
        assertEquals(Verb.ON, offer(Raw("light.x", "off")))
    }

    @Test
    fun `quello che non risponde non si comanda`() {
        for (domain in DOMAINS) for (state in listOf("unavailable", "unknown")) {
            // Una scena o un pulsante mai usati non hanno ancora un'ora, e restano da comandare: vedi sotto.
            if (state == "unknown" && domain in listOf("scene", "button", "input_button")) continue
            val raw = raw("$domain.x", state, "shutter")
            assertNull(domain, offer(raw))
            assertEquals(domain, Now(state = "unavailable"), now(raw))
            for (verb in Verb.entries) assertFalse(arrived(kindOf(domain, "shutter")!!, verb, raw))
        }
    }

    @Test
    fun `dove un verbo porta la cosa`() {
        fun arrived(id: String, state: String, verb: Verb): Boolean = raw(id, state, "shutter").let { arrived(kindOf(it.domain, it.deviceClass)!!, verb, it) }
        fun check(id: String, verb: Verb, yes: String, no: String) {
            for (state in yes.split(' ')) assertTrue("$id ${verb.code} $state", arrived(id, state, verb))
            for (state in no.split(' ')) assertFalse("$id ${verb.code} $state", arrived(id, state, verb))
        }
        for (id in listOf("light.x", "fan.x", "switch.x", "input_boolean.x")) {
            check(id, Verb.ON, "on", "off boh")
            check(id, Verb.OFF, "off", "on boh")
        }
        check("cover.x", Verb.OPEN, "open opening", "closed closing")
        check("cover.x", Verb.CLOSE, "closed closing", "open opening")
        check("cover.x", Verb.STOP, "open closed", "opening closing")
        check("media_player.x", Verb.PLAY, "playing buffering", "paused idle off on standby")
        check("media_player.x", Verb.PAUSE, "paused idle off standby", "playing buffering on")
        check("vacuum.x", Verb.START, "cleaning", "docked idle paused returning error")
        check("vacuum.x", Verb.DOCK, "docked returning", "cleaning idle paused error")
        check("climate.x", Verb.ON, "heat cool auto", "off")
        check("climate.x", Verb.OFF, "off", "heat cool auto")
    }

    @Test
    fun `una scena, uno script e un pulsante sono partiti se è cambiata l'ora dell'ultima volta`() {
        val before = "2026-12-24T20:00:00+00:00"
        val after = "2026-12-24T20:00:05+00:00"
        for (id in listOf("scene.x", "button.x", "input_button.x")) {
            assertFalse(id, arrived(kindOf(id.substringBefore('.'), null)!!, Verb.RUN, raw(id, before)))
            assertFalse(id, arrived(kindOf(id.substringBefore('.'), null)!!, Verb.PRESS, raw(id, before)))
            assertFalse(id, ranSince(raw(id, before), raw(id, before)))
            assertTrue(id, ranSince(raw(id, before), raw(id, after)))
            assertFalse(id, ranSince(raw(id, before), raw(id, "unavailable")))
            assertFalse(id, ranSince(raw(id, before), raw(id, "unknown")))
        }
        // Uno script dice l'ora a parte: lo stato è se sta girando.
        val script = raw("script.x", "off", more = arrayOf("last_triggered" to before))
        assertFalse(ranSince(script, script.copy(state = "on")))
        assertTrue(ranSince(script, raw("script.x", "off", more = arrayOf("last_triggered" to after))))
        assertTrue(ranSince(raw("script.x", "off"), script))
    }

    @Test
    fun `lo stato è un codice del patto, o le parole di Home Assistant`() {
        val codes = setOf("on", "off", "open", "closed", "opening", "closing", "locked", "unlocked", "locking", "unlocking", "jammed",
            "playing", "paused", "idle", "home", "away", "cleaning", "docked", "returning", "disarmed", "arming", "armed", "armed_home",
            "armed_away", "armed_night", "pending", "disarming", "triggered", "error", "unavailable")
        fun check(id: String, deviceClass: String?, vararg states: Pair<String, String?>) {
            for ((state, code) in states) {
                val now = now(raw(id, state, deviceClass))
                assertEquals("$id $state", code, now.state)
                assertTrue(code == null || code in codes)
                assertEquals("$id $state", if (code == null) state else null, now.value)
                assertNull(now.number)
            }
        }
        for (id in listOf("light.x", "fan.x", "switch.x", "input_boolean.x", "script.x")) check(id, null, "on" to "on", "off" to "off", "boh" to null)
        for (it in listOf("shutter", "garage", "gate", "door", null)) {
            check("cover.x", it, "open" to "open", "closed" to "closed", "opening" to "opening", "closing" to "closing", "boh" to null)
        }
        check("lock.x", null, "locked" to "locked", "unlocked" to "unlocked", "locking" to "locking", "unlocking" to "unlocking",
            "jammed" to "jammed", "open" to "open", "opening" to "opening", "boh" to null)
        check("media_player.x", null, "playing" to "playing", "buffering" to "playing", "paused" to "paused", "idle" to "idle",
            "off" to "off", "on" to "on", "standby" to "off", "boh" to null)
        check("vacuum.x", null, "cleaning" to "cleaning", "docked" to "docked", "returning" to "returning", "idle" to "idle",
            "paused" to "paused", "error" to "error", "boh" to null)
        check("climate.x", null, "off" to "off", "heat" to "on", "cool" to "on", "auto" to "on")
        check("alarm_control_panel.x", null, "disarmed" to "disarmed", "armed_away" to "armed_away", "armed_vacation" to "armed",
            "triggered" to "triggered", "boh" to null)
        for (it in listOf("door", "window", "opening", "garage_door")) check("binary_sensor.x", it, "on" to "open", "off" to "closed")
        // Una serratura aperta per il suo sensore è "on": detto così sembrerebbe chiusa.
        check("binary_sensor.x", "lock", "on" to "unlocked", "off" to "locked")
        check("binary_sensor.x", "motion", "on" to "on", "off" to "off")
        check("sensor.x", null, "sunny" to null, "on" to null, "007" to null)
        // Per una scena e un pulsante lo stato è un'ora: non dice niente a chi guarda.
        for (id in listOf("scene.x", "button.x", "input_button.x")) assertEquals(Now(), now(raw(id, "2026-12-24T20:00:00+00:00")))
    }

    @Test
    fun `una scena o un pulsante mai usati si comandano, e sono partiti quando compare l'ora`() {
        // Per Home Assistant lo stato di una scena e di un pulsante è None, cioè unknown, finché non sono mai partiti.
        for ((id, verb) in listOf("scene.x" to Verb.RUN, "button.x" to Verb.PRESS, "input_button.x" to Verb.PRESS)) {
            val never = raw(id, "unknown")
            assertFalse(id, never.lost)
            assertEquals(id, verb, offer(never))
            assertEquals(id, Now(), now(never))
            assertFalse(id, arrived(kindOf(never.domain, null)!!, verb, never))
            assertTrue(id, ranSince(never, raw(id, "2026-12-24T20:00:00+00:00")))
            assertFalse(id, ranSince(never, never))
            assertFalse(id, ranSince(never, raw(id, "unavailable")))
            // Una che non risponde resta non disponibile.
            assertNull(id, offer(raw(id, "unavailable")))
            assertEquals(id, Now(state = "unavailable"), now(raw(id, "unavailable")))
        }
        // Per uno script unknown vuol dire che non si sa se sta girando: non si comanda.
        assertNull(offer(raw("script.x", "unknown")))
        assertEquals(Now(state = "unavailable"), now(raw("script.x", "unknown")))
    }

    @Test
    fun `una serratura dice anche se si sta chiudendo o aprendo, se è inceppata e se è aperta`() {
        // Tutti gli stati di una serratura in Home Assistant (LockState). myGlass li scrive con parole sue: mai in value.
        for (state in listOf("locked", "unlocked", "locking", "unlocking", "jammed", "open", "opening")) {
            val row = row(raw("lock.x", state))
            assertEquals(state, state, row["state"])
            assertNull(state, row["value"])
            assertNull(state, row["verb"])
        }
    }

    @Test
    fun `un allarme dice com'è coi codici del patto, mai con le parole di Home Assistant`() {
        // Tutti gli stati di un allarme in Home Assistant (AlarmControlPanelState): un modo che il patto non ha è solo inserito.
        val states = mapOf(
            "disarmed" to "disarmed", "arming" to "arming", "armed_home" to "armed_home", "armed_away" to "armed_away",
            "armed_night" to "armed_night", "armed_vacation" to "armed", "armed_custom_bypass" to "armed", "pending" to "pending",
            "disarming" to "disarming", "triggered" to "triggered",
        )
        for ((state, code) in states) {
            val row = row(raw("alarm_control_panel.x", state))
            assertEquals(state, code, row["state"])
            assertNull(state, row["value"])
            assertNull(state, row["verb"])
        }
    }

    @Test
    fun `un aspirapolvere bloccato dice error, non le parole di Home Assistant`() {
        // Tutti gli stati di un aspirapolvere in Home Assistant (VacuumActivity).
        for (state in listOf("cleaning", "docked", "idle", "paused", "returning", "error")) {
            val row = row(raw("vacuum.x", state))
            assertEquals(state, state, row["state"])
            assertNull(state, row["value"])
        }
    }

    @Test
    fun `un lettore in standby per chi guarda è spento`() {
        val standby = raw("media_player.x", "standby")
        assertEquals(Now(state = "off"), now(standby))
        assertNull(offer(standby))
        // Come uno spento, è già dove lo porterebbe una pausa: non si manda niente.
        assertTrue(arrived(Kind.MEDIA, Verb.PAUSE, standby))
        assertFalse(arrived(Kind.MEDIA, Verb.PLAY, standby))
    }

    @Test
    fun `un sensore con un numero lo dà con la sua unità`() {
        fun sensor(state: String, unit: String? = "°C") = now(raw("sensor.x", state, more = arrayOf("unit_of_measurement" to unit)))
        assertEquals(Now(number = 21.5, unit = "°C"), sensor("21.5"))
        assertEquals(Now(number = -3.0, unit = "°C"), sensor("-3"))
        assertEquals(Now(number = 0.30000000000000004, unit = "°C"), sensor("0.30000000000000004"))
        assertEquals(Now(number = 1e-5, unit = null), sensor("1e-05", null))
        assertEquals(Now(number = 5.0, unit = "un'unità lun"), sensor("5", "un'unità lunghissima"))
        for (text in listOf("NaN", "Infinity", "5d", "0x1p3", "007", "1.2.3", "89014103211118510720", "+5", " 5", "", "1,5")) {
            assertNull(text, numberOf(text))
        }
        assertEquals("89014103211118510720", sensor("89014103211118510720").value)
    }

    @Test
    fun `un testo sta su una riga e nel suo limite`() {
        assertEquals("Luce cucina", tidy("  Luce\n\t cucina\u0000 ", TITLE))
        assertNull(tidy(" \n ", TITLE))
        assertNull(tidy(null, TITLE))
        assertEquals("armed_custom_bypass", tidy("armed_custom_bypass", VALUE))
        assertEquals(24, tidy("x".repeat(99), VALUE)!!.length)
        // Un'emoji a cavallo del limite va via intera.
        assertEquals("x".repeat(23), tidy("x".repeat(23) + "🔌🔌", VALUE))
        assertEquals("x".repeat(22) + "🔌", tidy("x".repeat(22) + "🔌🔌", VALUE))
    }
}
