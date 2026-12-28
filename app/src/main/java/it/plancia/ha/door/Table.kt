package it.plancia.ha.door

import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * La tabella chiusa del patto con myGlass (docs/SOURCES.md, nel suo repository): che cos'è una cosa di Home Assistant,
 * cosa se ne può fare da lì e con quale servizio. Quello che qui non è scritto non va nell'elenco, o non si comanda.
 */

/**
 * Quello che un tocco in myGlass può chiedere. Dice dove va la cosa, mai "il contrario di com'è": per questo non c'è
 * "toggle". [service] è il servizio di Home Assistant, nel dominio della cosa.
 */
enum class Verb(val code: String, val service: String) {
    ON("on", "turn_on"),
    OFF("off", "turn_off"),
    OPEN("open", "open_cover"),
    CLOSE("close", "close_cover"),
    STOP("stop", "stop_cover"),
    PLAY("play", "media_play"),
    PAUSE("pause", "media_pause"),
    START("start", "start"),
    DOCK("dock", "return_to_base"),
    RUN("run", "turn_on"),
    PRESS("press", "press"),

    /** Una barra: va con un numero da 0 a 100. Per una luce è quanto è accesa, e 0 è spenta; per un lettore il volume. */
    LEVEL("level", "turn_on");

    companion object {
        fun of(code: String?): Verb? = entries.find { it.code == code }
    }
}

/**
 * Che cos'è una cosa. Senza [verbs] si vede e basta.
 *
 * [more]: può fare qualsiasi cosa sia programmata in Home Assistant, e si comanda solo col secondo interruttore.
 * [anyName]: si comanda anche con una parola pericolosa nel nome ("Luce garage" è una luce), se non dice che apre.
 */
enum class Kind(
    val code: String,
    val verbs: Set<Verb> = emptySet(),
    val more: Boolean = false,
    val anyName: Boolean = false,
) {
    LIGHT("light", setOf(Verb.ON, Verb.OFF, Verb.LEVEL), anyName = true),
    FAN("fan", setOf(Verb.ON, Verb.OFF), anyName = true),
    BLIND("blind", setOf(Verb.OPEN, Verb.CLOSE, Verb.STOP)),
    MEDIA("media", setOf(Verb.PLAY, Verb.PAUSE, Verb.LEVEL), anyName = true),
    VACUUM("vacuum", setOf(Verb.START, Verb.DOCK), anyName = true),
    SWITCH("switch", setOf(Verb.ON, Verb.OFF), more = true),
    CLIMATE("climate", setOf(Verb.ON, Verb.OFF), more = true),
    SCENE("scene", setOf(Verb.RUN), more = true),
    SCRIPT("script", setOf(Verb.RUN), more = true),
    BUTTON("button", setOf(Verb.PRESS), more = true),
    GARAGE("garage"),
    GATE("gate"),
    DOOR("door"),
    LOCK("lock"),
    ALARM("alarm"),
    SENSOR("sensor"),

    /** Chi vive in casa: si vede dov'è, mai un comando. */
    PERSON("person"),
}

/** Com'è andata una lettura o un comando, con le parole del patto. */
enum class Outcome(val code: String) {
    OK("ok"),
    DONE("done"),
    SENT("sent"),
    UNAVAILABLE("unavailable"),
    NOT_ALLOWED("not_allowed"),
    CHANGED("changed"),
    BUSY("busy"),
    NO_NETWORK("no_network"),
    NO_ANSWER("no_answer"),
    REFUSED("refused"),
    NOT_SET_UP("not_set_up"),
    OFF("off"),

    /** Una voce che non si sa più togliere: è passato un minuto, o Plancia è stata chiusa. */
    LATE("late");

    companion object {
        fun of(code: String?): Outcome? = entries.find { it.code == code }
    }
}

/** I domini di Home Assistant che myGlass può trovare. */
val DOMAINS = listOf(
    "light", "fan", "cover", "media_player", "vacuum", "switch", "input_boolean", "climate", "scene", "script", "button",
    "input_button", "lock", "alarm_control_panel", "sensor", "binary_sensor", "person",
)

/** Il tipo di una cosa, dal dominio e dalla classe; null per quello che non va nell'elenco. */
fun kindOf(domain: String, deviceClass: String?): Kind? = when (domain) {
    "light" -> Kind.LIGHT
    "fan" -> Kind.FAN
    "cover" -> when (deviceClass) {
        "awning", "blind", "curtain", "shade", "shutter" -> Kind.BLIND
        "garage" -> Kind.GARAGE
        "gate" -> Kind.GATE
        // Anche senza classe: di una cosa che si apre e non dice cos'è si pensa il peggio.
        else -> Kind.DOOR
    }
    "media_player" -> Kind.MEDIA
    "vacuum" -> Kind.VACUUM
    "switch", "input_boolean" -> Kind.SWITCH
    "climate" -> Kind.CLIMATE
    "scene" -> Kind.SCENE
    "script" -> Kind.SCRIPT
    "button", "input_button" -> Kind.BUTTON
    "lock" -> Kind.LOCK
    "alarm_control_panel" -> Kind.ALARM
    "sensor", "binary_sensor" -> Kind.SENSOR
    "person" -> Kind.PERSON
    else -> null
}

/**
 * Una cosa com'è in Home Assistant, appena letta. [changed] è quando lo stato è cambiato l'ultima volta, [updated] quando
 * Home Assistant l'ha sentita l'ultima volta, anche uguale: in millisecondi dal 1970, se si sanno.
 */
data class Raw(
    val id: String,
    val state: String,
    val attributes: Map<String, Any?> = emptyMap(),
    val changed: Long? = null,
    val updated: Long? = null,
) {
    val domain: String get() = id.substringBefore('.')
    val name: String? get() = attributes["friendly_name"] as? String
    val deviceClass: String? get() = attributes["device_class"] as? String

    /**
     * Non risponde, o Home Assistant non sa com'è: non si comanda. Una scena o un pulsante mai usati sono unknown perché
     * non hanno ancora un'ora dell'ultima volta: per loro non vuol dire niente, si comandano.
     */
    val lost: Boolean get() = state == "unavailable" || state == "unknown" && !timed

    /** Lo stato è l'ora dell'ultima volta, non com'è la cosa. */
    private val timed: Boolean get() = domain == "scene" || domain == "button" || domain == "input_button"

    fun can(feature: Int): Boolean = ((attributes["supported_features"] as? Number)?.toInt() ?: 0) and feature != 0

    /**
     * L'ultima volta di uno script, che la dice a parte, o di una scena e di un pulsante, che l'hanno come stato: null se
     * non sono mai partiti.
     */
    val lastTime: String? get() = if (domain == "script") attributes["last_triggered"] as? String else state.takeIf { it != "unknown" }

    /** Le cose di cui è fatta, se è un gruppo, o quelle che cambia, se è una scena. Uno script non lo dice. */
    val parts: List<String>
        get() = listOf(attributes["entity_id"], attributes["group_entities"]).flatMap { it as? List<*> ?: listOf(it) }
            .filterIsInstance<String>().flatMap { text -> PART.findAll(text.lowercase()).map { it.value } }.distinct() - id
}

/** Un entity_id come lo vuole Home Assistant: per uno scritto in un altro modo rifiuta tutta la domanda. */
private val PART = Regex("""[\da-z]+(_[\da-z]+)*\.[\da-z]+(_[\da-z]+)*""")

/**
 * Quello che serve sapere di una cosa: il resto degli attributi, che può essere lungo, non si tiene. Dov'è una persona si
 * legge, ma non va mai nella copia sul disco (vedi House).
 */
val ATTRIBUTES = setOf(
    "friendly_name", "device_class", "supported_features", "unit_of_measurement", "last_triggered", "entity_id", "group_entities",
    "supported_color_modes", "brightness", "volume_level", "media_title", "media_artist", "latitude", "longitude",
)

/** Le capacità che Home Assistant dichiara in supported_features. */
private object Can {
    const val COVER_OPEN = 1
    const val COVER_CLOSE = 2
    const val COVER_STOP = 8
    const val MEDIA_PAUSE = 1
    const val MEDIA_PLAY = 16384
    const val VACUUM_DOCK = 16
    const val VACUUM_START = 8192
    const val CLIMATE_OFF = 128
    const val CLIMATE_ON = 256
    const val MEDIA_VOLUME = 4
}

/** I modi di colore di una luce che si può abbassare: tutti tranne solo accesa e spenta. */
private val DIMS = setOf("brightness", "color_temp", "hs", "xy", "rgb", "rgbw", "rgbww", "white")

/** Una luce che si può abbassare: lo dicono i suoi modi di colore. */
fun dims(raw: Raw): Boolean = (raw.attributes["supported_color_modes"] as? List<*>).orEmpty().any { it in DIMS }

/**
 * Quanto è su una luce o un lettore, da 0 a 100; null per quello che non ha una barra adesso. Una luce che si abbassa è 0
 * quando è spenta, e almeno 1 quando è accesa; un lettore ha il suo volume, se gli si può cambiare.
 */
fun levelOf(kind: Kind, raw: Raw): Int? {
    if (raw.lost) return null
    return when (kind) {
        Kind.LIGHT -> when {
            !dims(raw) -> null
            raw.state == "off" -> 0
            raw.state != "on" -> null
            else -> (raw.attributes["brightness"] as? Number)?.toDouble()?.takeIf { it.isFinite() }
                ?.let { (it * 100 / 255).roundToInt().coerceIn(1, 100) }
        }
        Kind.MEDIA -> if (!raw.can(Can.MEDIA_VOLUME)) null else (raw.attributes["volume_level"] as? Number)?.toDouble()
            ?.takeIf { it.isFinite() }?.let { (it * 100).roundToInt().coerceIn(0, 100) }
        else -> null
    }
}

/** Cosa suona un lettore: titolo e artista, quelli che ci sono. */
fun detailOf(kind: Kind, raw: Raw): String? {
    if (kind != Kind.MEDIA || raw.lost) return null
    val parts = listOf("media_title", "media_artist").mapNotNull { tidy(raw.attributes[it] as? String, DETAIL) }
    return tidy(parts.joinToString(" · "), DETAIL)
}

/** Dov'è una persona, se Home Assistant lo sa: due numeri da gradi, e quando l'ha sentito. */
data class Position(val lat: Double, val lon: Double, val updated: Long?)

fun positionOf(kind: Kind, raw: Raw): Position? {
    if (kind != Kind.PERSON || raw.lost) return null
    val lat = (raw.attributes["latitude"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: return null
    val lon = (raw.attributes["longitude"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: return null
    return Position(lat, lon, raw.updated ?: raw.changed)
}

/** Il verbo da scrivere sul tasto adesso. Gli interruttori e le parole pericolose si guardano dopo, vedi [Thing]. */
fun offered(kind: Kind, raw: Raw): Verb? {
    if (raw.lost) return null
    return when (kind) {
        Kind.LIGHT, Kind.FAN, Kind.SWITCH -> when (raw.state) {
            "off" -> Verb.ON
            "on" -> Verb.OFF
            else -> null
        }
        Kind.BLIND -> when (raw.state) {
            "closed" -> Verb.OPEN.takeIf { raw.can(Can.COVER_OPEN) }
            "open" -> Verb.CLOSE.takeIf { raw.can(Can.COVER_CLOSE) }
            "opening", "closing" -> Verb.STOP.takeIf { raw.can(Can.COVER_STOP) }
            else -> null
        }
        Kind.MEDIA -> when (raw.state) {
            "playing", "buffering" -> Verb.PAUSE.takeIf { raw.can(Can.MEDIA_PAUSE) }
            "paused", "idle" -> Verb.PLAY.takeIf { raw.can(Can.MEDIA_PLAY) }
            else -> null
        }
        Kind.VACUUM -> when (raw.state) {
            "cleaning" -> Verb.DOCK.takeIf { raw.can(Can.VACUUM_DOCK) }
            else -> Verb.START.takeIf { raw.can(Can.VACUUM_START) }
        }
        Kind.CLIMATE -> when (raw.state) {
            "off" -> Verb.ON.takeIf { raw.can(Can.CLIMATE_ON) }
            else -> Verb.OFF.takeIf { raw.can(Can.CLIMATE_OFF) }
        }
        Kind.SCENE -> Verb.RUN
        Kind.SCRIPT -> Verb.RUN.takeIf { raw.state == "off" }
        Kind.BUTTON -> Verb.PRESS
        Kind.GARAGE, Kind.GATE, Kind.DOOR, Kind.LOCK, Kind.ALARM, Kind.SENSOR, Kind.PERSON -> null
    }
}

/**
 * La cosa è dove il verbo la porta, o ci sta andando: prima di un comando vuol dire che non c'è niente da mandare, dopo
 * che è riuscito. Una scena, uno script e un pulsante non "sono" da nessuna parte: per loro vedi [ranSince].
 */
fun arrived(kind: Kind, verb: Verb, raw: Raw, level: Int? = null): Boolean {
    if (raw.lost) return false
    return when (verb) {
        // Una luce che non si abbassa è arrivata se è accesa; una che si abbassa, se è a quel punto, uno più uno meno.
        Verb.LEVEL -> when {
            level == null -> false
            kind == Kind.LIGHT && level == 0 -> raw.state == "off"
            kind == Kind.LIGHT && !dims(raw) -> raw.state == "on"
            else -> levelOf(kind, raw)?.let { abs(it - level) <= 1 } == true && (kind != Kind.LIGHT || raw.state == "on")
        }
        Verb.ON -> if (kind == Kind.CLIMATE) raw.state != "off" else raw.state == "on"
        Verb.OFF -> raw.state == "off"
        Verb.OPEN -> raw.state == "open" || raw.state == "opening"
        Verb.CLOSE -> raw.state == "closed" || raw.state == "closing"
        Verb.STOP -> raw.state == "open" || raw.state == "closed"
        Verb.PLAY -> raw.state == "playing" || raw.state == "buffering"
        Verb.PAUSE -> raw.state == "paused" || raw.state == "idle" || raw.state == "off" || raw.state == "standby"
        Verb.START -> raw.state == "cleaning"
        Verb.DOCK -> raw.state == "returning" || raw.state == "docked"
        Verb.RUN, Verb.PRESS -> false
    }
}

/** Una scena, uno script o un pulsante è partito dopo [before]: è cambiata l'ora dell'ultima volta. */
fun ranSince(before: Raw, raw: Raw): Boolean = !raw.lost && raw.lastTime != null && raw.lastTime != before.lastTime

/** Com'è una cosa, nelle colonne del patto: un codice, un numero con la sua unità, o le parole di Home Assistant. */
data class Now(
    val state: String? = null,
    val number: Double? = null,
    val unit: String? = null,
    val value: String? = null,
)

fun nowOf(kind: Kind, raw: Raw): Now {
    if (raw.lost) return Now(state = "unavailable")
    val code = when (kind) {
        Kind.LIGHT, Kind.FAN, Kind.SWITCH, Kind.SCRIPT -> raw.state.takeIf { it == "on" || it == "off" }
        Kind.CLIMATE -> if (raw.state == "off") "off" else "on"
        Kind.BLIND, Kind.GARAGE, Kind.GATE, Kind.DOOR -> raw.state.takeIf { it in setOf("open", "closed", "opening", "closing") }
        // Tutti gli stati di una serratura in Home Assistant: aperta e in apertura solo per quelle che aprono anche la porta.
        Kind.LOCK -> raw.state.takeIf { it in setOf("locked", "unlocked", "locking", "unlocking", "jammed", "open", "opening") }
        // Per chi guarda, un lettore che si carica suona già, e uno in standby è spento.
        Kind.MEDIA -> when (raw.state) {
            "buffering" -> "playing"
            "standby" -> "off"
            else -> raw.state.takeIf { it in setOf("playing", "paused", "idle", "on", "off") }
        }
        // Tutti gli stati di un aspirapolvere in Home Assistant: error è fermo, e aspetta qualcuno.
        Kind.VACUUM -> raw.state.takeIf { it in setOf("cleaning", "docked", "returning", "idle", "paused", "error") }
        Kind.SENSOR -> sensorCode(raw)
        Kind.ALARM -> alarmCode(raw.state)
        // Lo stato è l'ora dell'ultima volta: non dice com'è la cosa.
        Kind.SCENE, Kind.BUTTON -> return Now()
        // Fuori casa in un posto che Home Assistant conosce, il suo nome.
        Kind.PERSON -> return when (raw.state) {
            "home" -> Now(state = "home")
            "not_home" -> Now(state = "away")
            else -> Now(state = "away", value = tidy(raw.state, VALUE))
        }
    }
    if (code != null) return Now(state = code)
    val number = if (raw.domain == "sensor") numberOf(raw.state) else null
    if (number != null) return Now(number = number, unit = tidy(raw.attributes["unit_of_measurement"] as? String, UNIT))
    return Now(value = tidy(raw.state, VALUE))
}

/**
 * Gli stati di un allarme in Home Assistant hanno tutti un codice del patto: un modo che il patto non ha (in vacanza,
 * personalizzato) è solo inserito.
 */
private fun alarmCode(state: String): String? = when {
    state in ALARM -> state
    state.startsWith("armed_") -> "armed"
    else -> null
}

private val ALARM = setOf("disarmed", "arming", "armed_home", "armed_away", "armed_night", "pending", "disarming", "triggered")

/** Per un sensore acceso vuol dire una cosa diversa per ogni classe: per una serratura, che non è chiusa. */
private fun sensorCode(raw: Raw): String? {
    if (raw.domain != "binary_sensor") return null
    val on = when (raw.state) {
        "on" -> true
        "off" -> false
        else -> return null
    }
    return when (raw.deviceClass) {
        "door", "window", "opening", "garage_door" -> if (on) "open" else "closed"
        "lock" -> if (on) "unlocked" else "locked"
        else -> raw.state
    }
}

/** Un numero, solo se è scritto come tale: "007" e un codice di venti cifre restano parole. */
fun numberOf(text: String): Double? = if (NUMBER.matches(text)) text.toDoubleOrNull() else null

private val NUMBER = Regex("""-?(0|[1-9]\d{0,14})(\.\d+)?([eE][+-]?\d{1,2})?""")

/** Quanto può essere lungo un testo del patto: oltre si taglia. Un id più lungo non si taglia: la cosa resta fuori. */
const val ID = 200
const val TITLE = 100
const val PLACE = 60
const val WORDS = 200
const val UNIT = 12
const val VALUE = 24
const val DETAIL = 100

/** Un testo su una riga sola, senza spazi intorno e non più lungo di [max]; null se non resta niente. */
fun tidy(text: String?, max: Int): String? {
    val line = text.orEmpty().replace(BLANK, " ").trim()
    val short = if (line.length <= max) line else line.take(if (line[max - 1].isHighSurrogate()) max - 1 else max).trim()
    return short.ifEmpty { null }
}

private val BLANK = Regex("""[\s\p{Cc}\p{Z}]+""")
