package it.plancia.ha.door

/*
 * Quello che esce dalla porta, coi nomi del patto con myGlass (docs/SOURCES.md, nel suo repository). Sono tipi di Kotlin:
 * a farne un cursore e un Bundle ci pensa Door.
 */

/** La versione del patto. */
const val VERSION = 1

/** Le colonne dell'elenco. */
val COLUMNS = listOf("id", "title", "place", "words", "kind", "state", "number", "unit", "value", "verb", "opens", "at")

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
    "at" to at,
)

/** La sua riga. Plancia non ha una pagina per una cosa sola: "opens" è sempre 0. */
fun Thing.row(more: Boolean, notFromHere: String): Map<String, Any?> =
    mapOf("id" to id, "title" to title, "place" to place, "words" to words, "kind" to kind.code, "opens" to 0) +
        now(more, notFromHere)
