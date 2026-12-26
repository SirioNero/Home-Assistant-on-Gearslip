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

    /** La riga che va a myGlass, col secondo interruttore acceso, e il quarto se [told]. */
    private fun row(raw: Raw, told: Boolean = false): Map<String, Any?> =
        listing(listOf(raw), Facts(emptyMap(), emptyMap(), emptyMap(), emptySet(), 0), 0).single().row(more = true, "non si comanda da qui", told)

    @Test
    fun `ogni dominio ha il suo tipo, e quello che non è nella tabella non va nell'elenco`() {
        val kinds = mapOf(
            "light" to Kind.LIGHT, "fan" to Kind.FAN, "media_player" to Kind.MEDIA, "vacuum" to Kind.VACUUM,
            "switch" to Kind.SWITCH, "input_boolean" to Kind.SWITCH, "climate" to Kind.CLIMATE, "scene" to Kind.SCENE,
            "script" to Kind.SCRIPT, "button" to Kind.BUTTON, "input_button" to Kind.BUTTON, "lock" to Kind.LOCK,
            "alarm_control_panel" to Kind.ALARM, "sensor" to Kind.SENSOR, "binary_sensor" to Kind.SENSOR, "person" to Kind.PERSON,
        )
        for ((domain, kind) in kinds) assertEquals(domain, kind, kindOf(domain, null))
        assertEquals(kinds.keys + "cover", DOMAINS.toSet())
        // device_tracker no: le persone dicono già dove sono, e un telefono da solo non è chi vive in casa.
        for (domain in listOf("automation", "device_tracker", "zone", "siren", "valve", "camera", "lawn_mower", "remote", "select", "number", "update", "")) {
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
            Kind.LIGHT to "on off level", Kind.FAN to "on off", Kind.BLIND to "open close stop", Kind.MEDIA to "play pause level",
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
        assertEquals(setOf(Kind.GARAGE, Kind.GATE, Kind.DOOR, Kind.LOCK, Kind.ALARM, Kind.SENSOR, Kind.PERSON), Kind.entries.filter { it.verbs.isEmpty() }.toSet())
    }

    @Test
    fun `il servizio è quello del verbo, e nessuno è toggle`() {
        val services = mapOf(
            "on" to "turn_on", "off" to "turn_off", "open" to "open_cover", "close" to "close_cover", "stop" to "stop_cover",
            "play" to "media_play", "pause" to "media_pause", "start" to "start", "dock" to "return_to_base", "run" to "turn_on",
            // Per una barra il servizio lo sceglie il comando: turn_on o turn_off per una luce, volume_set per un lettore.
            "press" to "press", "level" to "turn_on",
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

    // Le barre, cosa suona e le persone.

    @Test
    fun `una luce che si abbassa ha la sua barra, da 0 a 100`() {
        fun light(state: String, vararg more: Pair<String, Any?>) = raw("light.x", state, null, all, *more)
        val dims = "supported_color_modes" to listOf("brightness")
        assertEquals(0, levelOf(Kind.LIGHT, light("off", dims)))
        assertEquals(40, levelOf(Kind.LIGHT, light("on", dims, "brightness" to 102)))
        assertEquals(100, levelOf(Kind.LIGHT, light("on", dims, "brightness" to 255)))
        assertEquals("accesa al minimo non è spenta", 1, levelOf(Kind.LIGHT, light("on", dims, "brightness" to 1)))
        assertEquals(41, levelOf(Kind.LIGHT, light("on", dims, "brightness" to 104.6)))
        assertNull("accesa, ma senza dire ancora quanto", levelOf(Kind.LIGHT, light("on", dims)))
        for (mode in listOf("color_temp", "hs", "xy", "rgb", "rgbw", "rgbww", "white")) {
            assertEquals(mode, 0, levelOf(Kind.LIGHT, light("off", "supported_color_modes" to listOf("onoff", mode))))
        }
        // Solo accesa e spenta, o senza dire niente: niente barra, resta il tasto.
        assertNull(levelOf(Kind.LIGHT, light("on", "supported_color_modes" to listOf("onoff"), "brightness" to 255)))
        assertNull(levelOf(Kind.LIGHT, light("on", "brightness" to 255)))
        assertNull(levelOf(Kind.LIGHT, light("on", "supported_color_modes" to "brightness", "brightness" to 255)))
        assertNull(levelOf(Kind.LIGHT, light("unavailable", dims, "brightness" to 255)))
        assertNull(levelOf(Kind.LIGHT, light("boh", dims)))
        assertNull(levelOf(Kind.LIGHT, light("on", dims, "brightness" to Double.NaN)))
        assertNull(levelOf(Kind.LIGHT, light("on", dims, "brightness" to "alta")))
        assertNull(levelOf(Kind.FAN, raw("fan.x", "on", null, all, dims, "brightness" to 255)))
        assertEquals("nella riga", 40, row(light("on", dims, "brightness" to 102))["level"])
        assertNull(row(light("on", "brightness" to 102))["level"])
    }

    @Test
    fun `un lettore ha la barra del volume, se glielo si può cambiare`() {
        fun player(features: Int, volume: Any?, state: String = "playing") = raw("media_player.x", state, null, features, "volume_level" to volume)
        assertEquals(30, levelOf(Kind.MEDIA, player(4, 0.3)))
        assertEquals(0, levelOf(Kind.MEDIA, player(4, 0)))
        assertEquals(100, levelOf(Kind.MEDIA, player(4, 1.0)))
        assertEquals("anche fermo", 30, levelOf(Kind.MEDIA, player(4, 0.3, "paused")))
        assertEquals("un volume strano resta nella barra", 100, levelOf(Kind.MEDIA, player(4, 1.7)))
        assertNull("senza volume_set", levelOf(Kind.MEDIA, player(1 + 16384, 0.3)))
        assertNull("senza dire il volume", levelOf(Kind.MEDIA, player(4, null)))
        assertNull(levelOf(Kind.MEDIA, player(4, 0.3, "unavailable")))
        assertEquals("nella riga", 30, row(player(4, 0.3))["level"])
    }

    @Test
    fun `cosa suona un lettore, in una riga sola`() {
        fun player(vararg more: Pair<String, Any?>) = detailOf(Kind.MEDIA, raw("media_player.x", "playing", null, all, *more))
        assertEquals("Maree di vetro · Banda Nebbiolina", player("media_title" to "Maree di vetro", "media_artist" to "Banda Nebbiolina"))
        assertEquals("Maree di vetro", player("media_title" to " Maree\ndi vetro "))
        assertEquals("Banda Nebbiolina", player("media_artist" to "Banda Nebbiolina"))
        assertNull(player())
        assertNull(player("media_title" to " ", "media_artist" to 7))
        assertEquals(100, player("media_title" to "x".repeat(150), "media_artist" to "y")!!.length)
        assertNull(detailOf(Kind.LIGHT, raw("light.x", "on", null, all, "media_title" to "x")))
        assertNull(detailOf(Kind.MEDIA, raw("media_player.x", "unavailable", null, all, "media_title" to "x")))
        assertEquals("nella riga", "Maree di vetro", row(raw("media_player.x", "playing", null, all, "media_title" to "Maree di vetro"))["detail"])
    }

    @Test
    fun `una persona è a casa, fuori, o in un posto che Home Assistant conosce, e non si comanda`() {
        assertEquals(Now(state = "home"), now(raw("person.x", "home")))
        assertEquals(Now(state = "away"), now(raw("person.x", "not_home")))
        assertEquals(Now(state = "away", value = "Palestra"), now(raw("person.x", "Palestra")))
        assertEquals(Now(state = "unavailable"), now(raw("person.x", "unknown")))
        assertNull(offer(raw("person.x", "home")))
        for (verb in Verb.entries) assertFalse(verb.code, arrived(Kind.PERSON, verb, raw("person.x", "home"), 50))
        val row = row(raw("person.x", "Palestra"), told = true)
        assertEquals(listOf("person", "away", "Palestra", null, null), listOf(row["kind"], row["state"], row["value"], row["verb"], row["level"]))
        // Con l'interruttore apposta spento, di una persona va solo il nome.
        val named = row(raw("person.x", "Palestra").copy(changed = 1_000, attributes = mapOf("friendly_name" to "Ginevra")))
        assertEquals(listOf("person.x", "Ginevra", "person"), listOf(named["id"], named["title"], named["kind"]))
        for (key in listOf("place", "words", "state", "number", "unit", "value", "verb", "level", "detail", "since", "lat", "lon", "updated")) {
            assertNull(key, named[key])
        }
        assertEquals(1_000L, row(raw("person.x", "Palestra").copy(changed = 1_000), told = true)["since"])
        assertEquals("una cosa che non è una persona è com'era", "on", row(raw("light.x", "on"))["state"])
    }

    @Test
    fun `dov'è una persona, solo se Home Assistant lo sa`() {
        val seen = Raw("person.x", "not_home", mapOf("latitude" to 45.07, "longitude" to 7.69), changed = 1_000, updated = 5_000)
        assertEquals(Position(45.07, 7.69, 5_000), positionOf(Kind.PERSON, seen))
        assertEquals("sentita l'ultima volta quando è cambiata", Position(45.07, 7.69, 1_000), positionOf(Kind.PERSON, seen.copy(updated = null)))
        assertEquals(Position(45.0, 7.0, 5_000), positionOf(Kind.PERSON, seen.copy(attributes = mapOf("latitude" to 45, "longitude" to 7))))
        assertNull(positionOf(Kind.PERSON, seen.copy(attributes = mapOf("latitude" to 45.07))))
        assertNull(positionOf(Kind.PERSON, seen.copy(attributes = mapOf("latitude" to 91, "longitude" to 7.69))))
        assertNull(positionOf(Kind.PERSON, seen.copy(attributes = mapOf("latitude" to 45.0, "longitude" to -181))))
        assertNull(positionOf(Kind.PERSON, seen.copy(attributes = mapOf("latitude" to "45", "longitude" to "7"))))
        assertNull(positionOf(Kind.PERSON, seen.copy(attributes = mapOf("latitude" to Double.NaN, "longitude" to 7.69))))
        assertNull(positionOf(Kind.PERSON, seen.copy(state = "unavailable")))
        assertNull("una cosa che non è una persona non ha un posto", positionOf(Kind.SENSOR, seen.copy(id = "sensor.x")))
        // Nella riga c'è solo se House glielo dà, e solo per una persona.
        val person = listing(listOf(seen), Facts(emptyMap(), emptyMap(), emptyMap(), emptySet(), 0), 0).single()
        assertEquals(listOf(null, null, null), person.row(true, "", told = true).let { listOf(it["lat"], it["lon"], it["updated"]) })
        assertEquals(listOf(45.07, 7.69, 5_000L), person.row(true, "", told = true, where = Position(45.07, 7.69, 5_000)).let { listOf(it["lat"], it["lon"], it["updated"]) })
        assertNull("con l'interruttore spento no", person.row(true, "", told = false, where = Position(45.07, 7.69, 5_000))["lat"])
        val light = listing(listOf(Raw("light.x", "on")), Facts(emptyMap(), emptyMap(), emptyMap(), emptySet(), 0), 0).single()
        assertNull(light.row(true, "", told = true, where = Position(45.07, 7.69, 5_000))["lat"])
    }

    @Test
    fun `una barra è arrivata quando la cosa è a quel punto`() {
        fun light(state: String, bright: Int? = null, modes: List<String> = listOf("brightness")) =
            Raw("light.x", state, mapOf("supported_color_modes" to modes, "brightness" to bright))
        assertTrue(arrived(Kind.LIGHT, Verb.LEVEL, light("on", 102), 40))
        assertTrue("uno più uno meno", arrived(Kind.LIGHT, Verb.LEVEL, light("on", 104), 40))
        assertFalse(arrived(Kind.LIGHT, Verb.LEVEL, light("on", 110), 40))
        assertFalse(arrived(Kind.LIGHT, Verb.LEVEL, light("off"), 40))
        assertTrue("a 0 è spenta", arrived(Kind.LIGHT, Verb.LEVEL, light("off"), 0))
        assertFalse(arrived(Kind.LIGHT, Verb.LEVEL, light("on", 1), 0))
        assertTrue("una che non si abbassa è arrivata se è accesa", arrived(Kind.LIGHT, Verb.LEVEL, light("on", modes = listOf("onoff")), 40))
        assertFalse(arrived(Kind.LIGHT, Verb.LEVEL, light("off", modes = listOf("onoff")), 40))
        assertFalse("senza il numero non si sa", arrived(Kind.LIGHT, Verb.LEVEL, light("on", 102), null))
        val player = Raw("media_player.x", "paused", mapOf("supported_features" to 4, "volume_level" to 0.3))
        assertTrue(arrived(Kind.MEDIA, Verb.LEVEL, player, 30))
        assertFalse(arrived(Kind.MEDIA, Verb.LEVEL, player, 50))
        assertFalse(arrived(Kind.MEDIA, Verb.LEVEL, player.copy(state = "unavailable"), 30))
    }
}
