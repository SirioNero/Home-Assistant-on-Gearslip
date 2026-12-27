package it.plancia.ha.door

import java.security.SecureRandom
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/*
 * Gli elenchi di Home Assistant (le entità "todo") in cui myGlass può scrivere una voce, col tocco di chi la usa, e quello
 * che serve per farlo come dice il patto (docs/SOURCES.md, nel repository di myGlass). Il testo di una voce passa di qui
 * solo per andare all'elenco: mai nel log, su disco o nel messaggio di un errore.
 */

/** Quanto può essere lunga una voce, e quello che la accompagna; quanti elenchi si danno. */
const val LINE = 200
const val DESCRIPTION = 1000
const val LISTS = 100

/** Le capacità di un elenco, come le dichiara Home Assistant in supported_features (TodoListEntityFeature). */
private object Todo {
    const val CREATE = 1
    const val DELETE = 2
    const val DUE_DATE = 16
    const val DUE_DATETIME = 32
    const val DESCRIPTION = 64
}

/** Quello che un elenco tiene di una voce, oltre al testo, coi numeri del patto: si sommano. */
object Keeps {
    const val DESCRIPTION = 1
    const val DAY = 2
    const val TIME = 4
}

/**
 * Un elenco in cui si può scrivere una voce. [keeps]: quello che ne tiene oltre al testo ([Keeps]); [removable]: una voce
 * si può anche togliere.
 */
data class TodoList(val id: String, val title: String, val keeps: Int, val removable: Boolean)

/** Un id che può essere di un elenco: per uno scritto male Home Assistant rifiuterebbe tutta la domanda. */
fun isListId(id: String?): Boolean = id != null && id.length <= ID && id.startsWith("todo.") && LIST_ID.matches(id)

private val LIST_ID = Regex("""todo\.[\da-z]+(_[\da-z]+)*""")

/** L'elenco di [raw]; null se non è un elenco, o se non sa prendere una voce nuova. Uno che non risponde c'è lo stesso. */
fun todoListOf(raw: Raw): TodoList? {
    if (!isListId(raw.id)) return null
    val features = (raw.attributes["supported_features"] as? Number)?.toInt() ?: 0
    if (features and Todo.CREATE == 0) return null
    val title = tidy(raw.name, TITLE) ?: tidy(raw.id.substringAfter('.').replace('_', ' '), TITLE) ?: return null
    val keeps = listOf(Todo.DESCRIPTION to Keeps.DESCRIPTION, Todo.DUE_DATE to Keeps.DAY, Todo.DUE_DATETIME to Keeps.TIME)
        .filter { (can, _) -> features and can != 0 }.sumOf { (_, keeps) -> keeps }
    return TodoList(raw.id, title, keeps, removable = features and Todo.DELETE != 0)
}

/** Gli elenchi da dare a myGlass, per nome; non più di [LISTS]. */
fun todoLists(states: Collection<Raw>): List<TodoList> =
    states.mapNotNull(::todoListOf).sortedWith(compareBy({ it.title.lowercase() }, { it.id })).take(LISTS)

/**
 * Una voce, com'è arrivata da myGlass e messa in ordine: il testo su una riga, e quello che può accompagnarlo. [due] è
 * giorno e ora come li vuole Home Assistant.
 */
class Note(val text: String, val description: String?, val day: String?, val due: String?) {
    /** Quello che l'elenco deve saper tenere, oltre al testo ([Keeps]). */
    val needs: Int
        get() = (if (description != null) Keeps.DESCRIPTION else 0) + (if (day != null) Keeps.DAY else 0) + (if (due != null) Keeps.TIME else 0)

    /** I dati del servizio todo.add_item. */
    fun data(): Map<String, Any> = buildMap {
        put("item", text)
        description?.let { put("description", it) }
        day?.let { put("due_date", it) }
        due?.let { put("due_datetime", it) }
    }
}

/**
 * La voce che myGlass ha mandato, se è come vuole il patto: un testo da 1 a [LINE] caratteri, una descrizione fino a
 * [DESCRIPTION], un giorno ("2026-12-28") o un'ora in millisecondi dal 1970, non tutti e due. Null se no: niente parte.
 * Le lunghezze si contano su quello che è arrivato, senza gli spazi intorno, come le conta myGlass prima di mandarlo.
 */
fun noteOf(text: String?, description: String?, day: String?, due: Any?): Note? {
    if (text == null || text.trim().length !in 1..LINE || description != null && description.trim().length > DESCRIPTION) return null
    val line = line(text).ifEmpty { return null }
    val more = description?.let { Normalizer.normalize(it, Normalizer.Form.NFC).replace(CONTROLS, "").trim() }?.ifEmpty { null }
    val date = day?.let { dayOf(it) ?: return null }
    val time = due?.let { timeOf(it) ?: return null }
    if (date != null && time != null) return null
    return Note(line, more, date, time)
}

/** Il testo di una voce come lo si manda e lo si confronta: su una riga, senza spazi intorno, con gli accenti in una forma sola. */
fun line(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC).replace(SPACES, " ").trim()

private fun dayOf(text: String): String? = try {
    LocalDate.parse(text).toString().takeIf { it == text }
} catch (e: DateTimeParseException) {
    null
}

/** Un'ora: un numero intero di millisecondi, come lo mette myGlass, dopo il 1970. */
private fun timeOf(millis: Any): String? {
    val at = when (millis) {
        is Long -> millis
        is Int -> millis.toLong()
        else -> return null
    }
    if (at <= 0 || at > LATEST) return null
    return Instant.ofEpochMilli(at).atOffset(ZoneOffset.UTC).format(ISO)
}

/** Il 31 dicembre 9999: oltre, l'anno non si scrive più con quattro cifre. */
private const val LATEST = 253_402_300_799_000L
private val ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")
private val SPACES = Regex("""[\s\p{Cc}\p{Z}]+""")

/** Quello che in una descrizione non si vede: tutti i segni di controllo, tranne l'a capo e la tabulazione. */
private val CONTROLS = Regex("""[\p{Cc}&&[^\n\t]]""")

/**
 * Le voci scritte nell'ultimo minuto: per toglierne una, quella e nessun'altra, e per non scriverne una due volte. Solo in
 * memoria, e del testo solo un'impronta ([same], di elenco e testo insieme). Le ore sono di un orologio che va solo avanti.
 */
class Recent {
    /** [uid] e [undo] ci sono solo se la voce si può togliere: si è vista arrivare una volta sola, e l'elenco lo sa fare. */
    class Written(val owner: String, val list: String, val same: String, val uid: String?, val undo: String?, val at: Long)

    private val all = ArrayList<Written>()
    private val random = SecureRandom()

    /** Cresce a ogni [clear]: una voce partita prima e arrivata dopo non si tiene. */
    @Volatile
    var turn = 0
        private set

    /** La stessa voce, per lo stesso elenco, è già partita meno di un minuto fa. */
    @Synchronized
    fun twice(owner: String, same: String, now: Long): Boolean = fresh(now).any { it.owner == owner && it.same == same }

    /**
     * Si tiene la voce partita quando si era al [turn] di adesso, e se si può togliere la chiave per farlo, nuova: un numero
     * a caso, che non dice niente.
     */
    @Synchronized
    fun keep(owner: String, list: String, same: String, uid: String?, now: Long, turn: Int): String? {
        if (turn != this.turn) return null
        val undo = uid?.let { ByteArray(16).also(random::nextBytes).joinToString("") { byte -> "%02x".format(byte) } }
        fresh(now)
        all += Written(owner, list, same, uid, undo, now)
        return undo
    }

    /** La voce di [undo], se è di [owner] e di meno di un minuto fa. */
    @Synchronized
    fun find(undo: String, owner: String, now: Long): Written? = fresh(now).find { it.undo == undo && it.owner == owner }

    /** Tolta: la stessa voce si può scrivere di nuovo. */
    @Synchronized
    fun forget(written: Written) {
        all.remove(written)
    }

    /** Non la si toglie più: resta solo per non scriverla due volte. */
    @Synchronized
    fun spend(written: Written) {
        val at = all.indexOf(written)
        if (at >= 0) all[at] = Written(written.owner, written.list, written.same, null, null, written.at)
    }

    @Synchronized
    fun clear() {
        all.clear()
        turn++
    }

    private fun fresh(now: Long): List<Written> {
        all.removeAll { now - it.at !in 0 until MINUTE }
        return all
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}

/** L'impronta della voce [note] per l'elenco [list]: per riconoscerla senza tenerne il testo. */
fun same(list: String, note: String): String = mark(list, line(note))
