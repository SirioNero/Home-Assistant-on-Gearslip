package it.plancia.ha.door

/*
 * Quello che esce dalla porta, coi nomi del patto con myGlass (docs/SOURCES.md, nel suo repository). Sono tipi di Kotlin:
 * a farne un cursore e un Bundle ci pensa Door.
 */

/** La versione del patto. */
const val VERSION = 1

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
 * La sua riga. Plancia non ha una pagina per una cosa sola, né per una stanza: "opens" e "room_opens" sono sempre 0. Dov'è
 * una persona, [where], c'è solo se l'interruttore apposta è acceso.
 */
fun Thing.row(more: Boolean, notFromHere: String, where: Position? = null): Map<String, Any?> {
    val inRoom = room != null && place != null
    val spot = where?.takeIf { kind == Kind.PERSON }
    return mapOf(
        "id" to id, "title" to title, "place" to place, "words" to words, "kind" to kind.code, "opens" to 0,
        "room" to place.takeIf { inRoom }, "room_id" to room.takeIf { inRoom }, "room_opens" to 0.takeIf { inRoom },
        "since" to since, "lat" to spot?.lat, "lon" to spot?.lon, "updated" to spot?.updated,
    ) + now(more, notFromHere)
}
