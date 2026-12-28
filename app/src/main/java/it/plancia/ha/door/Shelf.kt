package it.plancia.ha.door

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** La copia dell'elenco com'era all'ultima lettura. [owner] è l'impronta di indirizzi e token a cui appartiene. */
class Copy(val owner: String, val stamp: Long, val count: Int, val things: List<Thing>, val facts: Facts)

/** Quando, e com'è andata. [count]: quante cose ha trovato una lettura; per una voce, [TAKEN_BACK] se la si toglieva. */
data class Mark(val at: Long, val outcome: Outcome, val count: Int = 0)

/** Il [Mark.count] di una voce che si toglieva, con «Annulla». */
const val TAKEN_BACK = 1

/** Quello che la porta ricorda da una volta all'altra, oltre alla copia: né nomi né indirizzi. */
data class Notes(
    val read: Mark? = null,
    val act: Mark? = null,
    /** L'ultima voce scritta in un elenco, o tolta: del testo niente. */
    val note: Mark? = null,
    /** L'impronta dell'ultimo indirizzo che ha risposto. */
    val good: String? = null,
    val refusals: List<Refusal> = emptyList(),
)

/**
 * I file della porta. La copia sta in [cache], che un backup non prende. Gli interruttori e le note in [keep], che non
 * prende nemmeno lui: su un altro telefono la porta nasce spenta.
 */
class Shelf(cache: File, private val keep: File) {

    private val copyFile = File(cache, "myglass-things")

    /** Cambia ogni volta che la copia si butta: chi stava leggendo da prima non la rimette. */
    @Volatile
    var turn = 0
        private set

    private var held: Copy? = null
    private var looked = false
    private var remembered: Notes? = null

    /** La copia, se è di [owner]. */
    @Synchronized
    fun copy(owner: String): Copy? {
        if (!looked) {
            looked = true
            held = attempt { DataInputStream(copyFile.inputStream().buffered()).use(::readCopy) }
        }
        return held?.takeIf { it.owner == owner }
    }

    /** C'è una copia di [owner]: per saperlo non la si legge tutta. */
    @Synchronized
    fun has(owner: String): Boolean =
        owner == if (looked) held?.owner else attempt { DataInputStream(copyFile.inputStream()).use(::readOwner) }

    /**
     * Cambia la copia di [owner], se da [turn] nessuno l'ha buttata: [make] riceve quella che c'è e dà la nuova, o null
     * per lasciarla com'è.
     */
    @Synchronized
    fun change(owner: String, turn: Int, make: (Copy?) -> Copy?) {
        if (turn != this.turn) return
        val copy = make(copy(owner)) ?: return
        held = copy
        // Se non si riesce a scriverla vale finché Plancia è viva.
        attempt { replace(copyFile) { file -> DataOutputStream(file.outputStream().buffered()).use { writeCopy(it, copy) } } }
            ?: copyFile.delete()
    }

    @Synchronized
    fun drop() {
        turn++
        held = null
        looked = true
        copyFile.delete()
        beside(copyFile).delete()
    }

    /** Un interruttore: è acceso se il suo file c'è, e dentro ha quello per cui è stato acceso. */
    fun switch(name: String): String? = attempt { File(keep, name).takeIf { it.isFile }?.readText() }

    fun switch(name: String, content: String?) {
        if (content == null) File(keep, name).delete() else attempt { replace(File(keep, name)) { it.writeText(content) } }
    }

    val notes: Notes
        @Synchronized get() = remembered ?: notesOf(attempt { File(keep, NOTES).readText() }.orEmpty()).also { remembered = it }

    @Synchronized
    fun note(change: (Notes) -> Notes) {
        val next = change(notes)
        if (next == notes) return
        remembered = next
        attempt { replace(File(keep, NOTES)) { it.writeText(textOf(next)) } }
    }

    /** Scrive accanto e poi scambia: un file a metà non prende mai il posto di quello buono. */
    private fun replace(file: File, write: (File) -> Unit) {
        file.parentFile?.mkdirs()
        val next = beside(file)
        try {
            write(next)
            if (!next.renameTo(file)) throw IOException("rename")
        } finally {
            next.delete()
        }
    }

    private fun beside(file: File) = File(file.path + ".new")

    /** Un file che manca, rovinato o di un'altra versione è come se non ci fosse. */
    private fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private companion object {
        const val NOTES = "notes"
    }
}

/**
 * La 3 sa delle stanze, delle barre e delle persone. Di una persona c'è solo se è a casa o fuori: dove si trova, in che zona
 * e da quando stanno solo in memoria.
 */
private const val FORMAT = 3
private const val END = 0x504C414E

fun writeCopy(out: DataOutputStream, copy: Copy) = with(out) {
    writeInt(FORMAT)
    text(copy.owner)
    writeLong(copy.stamp)
    writeInt(copy.count)
    list(copy.things) { thing ->
        text(thing.id)
        text(thing.title)
        text(thing.place)
        text(thing.words)
        text(thing.kind.code)
        text(thing.now.state)
        writeBoolean(thing.now.number != null)
        thing.now.number?.let(::writeDouble)
        text(thing.now.unit)
        // Di una persona il valore è la zona in cui si trova.
        text(thing.now.value.takeUnless { thing.kind == Kind.PERSON })
        text(thing.offer?.code)
        writeBoolean(thing.guarded)
        writeLong(thing.at)
        text(thing.room)
        writeBoolean(thing.level != null)
        thing.level?.let(::writeInt)
        text(thing.detail)
    }
    list(copy.facts.entries.entries) { (id, entry) ->
        text(id)
        text(entry.area)
        text(entry.device)
        writeBoolean(entry.aside)
    }
    list(copy.facts.devices.entries) { (id, device) ->
        text(id)
        list(device.names) { text(it) }
        text(device.area)
        text(device.parent)
    }
    list(copy.facts.areas.entries) { (id, name) ->
        text(id)
        text(name)
    }
    list(copy.facts.loose) { text(it) }
    writeLong(copy.facts.at)
    writeInt(END)
}

/** Di chi è una copia: è la prima cosa che c'è scritta. */
private fun readOwner(input: DataInputStream): String = with(input) {
    if (readInt() != FORMAT) throw IOException("format")
    need()
}

/** Il contrario di [writeCopy]; un'eccezione se non è una copia intera di questa versione. */
fun readCopy(input: DataInputStream): Copy = with(input) {
    val owner = readOwner(this)
    val stamp = readLong()
    val count = readInt()
    val things = list {
        Thing(
            id = need(),
            title = need(),
            place = text(),
            words = text(),
            kind = need().let { code -> Kind.entries.find { it.code == code } } ?: throw IOException("kind"),
            now = Now(state = text(), number = if (readBoolean()) readDouble() else null, unit = text(), value = text()),
            offer = text()?.let { Verb.of(it) ?: throw IOException("verb") },
            guarded = readBoolean(),
            at = readLong(),
            room = text(),
            level = if (readBoolean()) readInt() else null,
            detail = text(),
        )
    }
    val entries = list { need() to Entry(area = text(), device = text(), aside = readBoolean()) }
    val devices = list { need() to Device(names = list { need() }, area = text(), parent = text()) }
    val areas = list { need() to need() }
    val loose = list { need() }
    val facts = Facts(entries.toMap(), devices.toMap(), areas.toMap(), loose.toSet(), readLong())
    if (readInt() != END) throw IOException("end")
    Copy(owner, stamp, count, things, facts)
}

private fun DataOutputStream.text(text: String?) {
    val bytes = text?.toByteArray()
    writeInt(bytes?.size ?: -1)
    if (bytes != null) write(bytes)
}

private fun <T> DataOutputStream.list(items: Collection<T>, each: (T) -> Unit) {
    writeInt(items.size)
    items.forEach(each)
}

private fun DataInputStream.text(): String? {
    val size = readInt()
    if (size == -1) return null
    if (size !in 0..MAX) throw IOException("text")
    return String(ByteArray(size).also(::readFully))
}

private fun DataInputStream.need(): String = text() ?: throw IOException("text")

private fun <T> DataInputStream.list(each: () -> T): List<T> {
    val size = readInt()
    if (size !in 0..MAX) throw IOException("list")
    return List(size) { each() }
}

private const val MAX = 1_000_000

/** Le note come si scrivono: una per riga, "cosa=dati". */
fun textOf(notes: Notes): String = buildString {
    notes.read?.let { appendLine("read=${it.at} ${it.outcome.code} ${it.count}") }
    notes.act?.let { appendLine("act=${it.at} ${it.outcome.code} ${it.count}") }
    notes.note?.let { appendLine("note=${it.at} ${it.outcome.code} ${it.count}") }
    notes.good?.let { appendLine("good=$it") }
    notes.refusals.forEach { appendLine("refused=${it.address} ${it.net} ${it.at}") }
}

fun notesOf(text: String): Notes {
    var notes = Notes()
    for (line in text.lines()) {
        val data = line.substringAfter('=').split(' ')
        when (line.substringBefore('=')) {
            "read" -> notes = notes.copy(read = markOf(data))
            "act" -> notes = notes.copy(act = markOf(data))
            "note" -> notes = notes.copy(note = markOf(data))
            "good" -> notes = notes.copy(good = data[0])
            "refused" -> if (data.size == 3) {
                val refusal = Refusal(data[0], data[1].toLongOrNull() ?: continue, data[2].toLongOrNull() ?: continue)
                notes = notes.copy(refusals = notes.refusals + refusal)
            }
        }
    }
    return notes
}

private fun markOf(data: List<String>): Mark? {
    val at = data[0].toLongOrNull() ?: return null
    val outcome = Outcome.of(data.getOrNull(1)) ?: return null
    return Mark(at, outcome, data.getOrNull(2)?.toIntOrNull() ?: 0)
}
