package it.plancia.ha.door

/*
 * Quello che esce dalla porta, coi nomi del patto con myGlass (docs/SOURCES.md, nel suo repository). Sono tipi di Kotlin:
 * a farne un cursore e un Bundle ci pensa Door.
 */

/** La versione del patto. */
const val VERSION = 1

/**
 * La prima myGlass che sa cos'è una persona, come versionCode: la 0.7.0. Una più vecchia ne farebbe una cosa qualsiasi, col
 * nome e sotto «In casa» anche quando nessuno sa dov'è.
 */
const val PEOPLE_FROM = 700L

/** Una myGlass con questo [versionCode] riceve le righe di chi vive in casa. */
fun knowsPeople(versionCode: Long): Boolean = versionCode >= PEOPLE_FROM

/** Le colonne dell'elenco. Quelle dopo "at" le legge solo una myGlass che sa delle stanze, delle barre e delle persone. */
val COLUMNS = listOf(
    "id", "title", "place", "words", "kind", "state", "number", "unit", "value", "verb", "opens", "at",
    "room", "room_id", "room_opens", "level", "detail", "since", "lat", "lon", "updated",
)

/**
 * Com'è una cosa. [more]: il secondo interruttore è acceso. [notFromHere]: quello che dice una cosa che si comanderebbe,
 * e da myGlass no.
 */
fun Thing.now(more: Boolean, notFromHere: String): Map<String, Any?> = mapOf(
    "state" to now.state,
    "number" to now.number,
    "unit" to now.unit,
    "value" to value(notFromHere),
    "verb" to verb(more)?.code,
    "level" to level(more),
    "detail" to detail,
    "at" to at,
)

/**
 * La sua riga. Plancia non ha una pagina per una cosa sola, né per una stanza: "opens" e "room_opens" sono sempre 0. Di una
 * persona va solo il nome, se l'interruttore apposta è spento ([told] falso); acceso, vanno anche se è a casa o fuori, la
 * zona e da quando, e dove si trova, [where], quando una lettura l'ha detto.
 */
fun Thing.row(more: Boolean, notFromHere: String, told: Boolean = false, where: Position? = null): Map<String, Any?> {
    val inRoom = room != null && place != null
    val person = kind == Kind.PERSON
    val spot = where?.takeIf { person && told }
    val row = mapOf(
        "id" to id, "title" to title, "place" to place, "words" to words, "kind" to kind.code, "opens" to 0,
        "room" to place.takeIf { inRoom }, "room_id" to room.takeIf { inRoom }, "room_opens" to 0.takeIf { inRoom },
        "since" to since, "lat" to spot?.lat, "lon" to spot?.lon, "updated" to spot?.updated,
    ) + now(more, notFromHere)
    return if (person && !told) row + UNTOLD else row
}

/** Quello che di una persona non va a myGlass con l'interruttore spento: tutto, tranne il nome. */
private val UNTOLD: Map<String, Any?> =
    listOf("place", "words", "state", "number", "unit", "value", "detail", "since").associateWith { null }
