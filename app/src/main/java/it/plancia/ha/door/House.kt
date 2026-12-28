package it.plancia.ha.door

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/** Quello che alla porta serve dal telefono: il resto è Kotlin puro, e si prova sul computer. */
interface Phone {
    fun account(): Account

    /** La rete che il telefono sta usando; null se non c'è, o se in questo momento Android non la dà a Plancia. */
    fun net(): Net?

    /** L'ora, in millisecondi dal 1970. */
    fun time(): Long

    /** Un orologio che va solo avanti, per contare quanto passa. */
    fun uptime(): Long

    /** Comincia a collegarsi. Con [net] passa solo da quella rete; senza, da dove dice Android. */
    fun dial(address: String, net: Net?): Line

    /** "Non si comanda da qui", nella lingua scelta in Plancia. */
    fun notFromHere(): String

    fun log(line: String)
}

/** Una connessione a Home Assistant, coi messaggi già in tipi di Kotlin. */
interface Line {
    /** Il prossimo messaggio, aspettandolo; null se la connessione è finita. */
    suspend fun next(): Message?

    /** Falso se il messaggio di certo non è partito. */
    fun say(message: Message): Boolean

    /** È finita prima di cominciare: indirizzo non trovato, rete assente o negata. */
    val lost: Boolean

    /** La classe dell'errore che l'ha chiusa, per il log: mai il suo messaggio, che ha dentro l'indirizzo. */
    val error: String?

    suspend fun hangUp()
}

/** Quanto può durare ogni cosa, in millisecondi. I test ne hanno di più corti. */
class Times(
    /** Una lettura: il patto le dà 6 secondi, e quello che si è letto va ancora messo in fila. */
    val read: Long = 5_200,
    /** Un comando: il patto gli dà 10 secondi. */
    val act: Long = 9_500,
    /** Un indirizzo, se ce n'è un altro da provare. */
    val address: Long = 3_000,
    /** Tutto il tentativo, se casa non rispondeva già meno di [silence] fa. */
    val short: Long = 3_000,
    val silence: Long = 2 * 60_000,
    /** Un tentativo fallito in meno di così può essere la rete appena sveglia: si riprova una volta, dopo [again]. */
    val quick: Long = 500,
    val again: Long = 400,
    /** Quanto si guarda una cosa dopo un comando; una tapparella ci mette di più. */
    val watch: Long = 5_000,
    val watchBlind: Long = 10_000,
    /** Tra una lettura e la prossima. */
    val apart: Long = 20_000,
)

/** Come sta la porta, per la schermata. */
class Report(
    /** Gli interruttori: il primo apre la porta, gli altri danno di più. */
    val on: Boolean,
    val more: Boolean,
    val plain: Boolean,
    val where: Boolean,
    /** Il quinto: myGlass può scrivere negli elenchi. */
    val writes: Boolean,
    /** Manca un indirizzo, o il token. */
    val incomplete: Boolean,
    /** Tra gli indirizzi non ce n'è uno https. */
    val onlyHttp: Boolean,
    /** Non c'è una copia dell'elenco. */
    val empty: Boolean,
    /** Una lettura è in corso. */
    val reading: Boolean,
    /** L'ultima lettura, l'ultimo comando e l'ultima voce scritta, o tolta. */
    val read: Mark?,
    val act: Mark?,
    val note: Mark?,
)

/**
 * La porta per myGlass, senza Android: dà l'elenco delle cose di casa dalla copia, la aggiorna, fa un comando, scrive una
 * voce in un elenco e la toglie. Ogni lavoro finisce dentro la chiamata che lo chiede: appena risponde, Android può fermare
 * Plancia, e di una voce non si sa più niente.
 */
class House(private val phone: Phone, private val shelf: Shelf, private val times: Times = Times()) {

    private val pace = Pace()
    private val acting = AtomicBoolean(false)
    private val oneReading = Any()

    /** Quello che myGlass chiede degli elenchi: una lettura alla volta, e poche voci al minuto. */
    private val gathering = AtomicBoolean(false)
    private val gatherings = Pace(most = NOTES)
    private val writing = Pace(most = NOTES)
    private val recent = Recent()

    @Volatile
    private var reading = false

    /**
     * Dov'è chi vive in casa, come l'ha detto l'ultima lettura, per [owner] e fino a quando la copia non si butta ([turn]).
     * Sta solo qui, in memoria: nella copia sul disco non c'è mai.
     */
    private class Spots(val owner: String, val turn: Int, val at: Map<String, Position>)

    @Volatile
    private var spots: Spots? = null

    // Gli interruttori. Il terzo vale per gli indirizzi per cui è stato acceso: con altri è spento.

    private val on: Boolean get() = shelf.switch(ON) != null
    private val more: Boolean get() = shelf.switch(MORE) != null
    private fun plain(account: Account): Boolean = shelf.switch(PLAIN) == mark(*account.addresses.toTypedArray())

    /** Il quarto: myGlass sa anche dove sono le persone di casa. È spento finché non lo si accende. */
    private val where: Boolean get() = shelf.switch(WHERE) != null

    /** Il quinto: myGlass può scrivere una voce negli elenchi, col tocco di chi la usa. È spento finché non lo si accende. */
    private val writes: Boolean get() = shelf.switch(LISTS) != null

    fun setOn(on: Boolean) {
        shelf.switch(ON, if (on) "" else null)
        if (!on) {
            shelf.drop()
            spots = null
            recent.clear()
        }
    }

    fun setMore(on: Boolean) = shelf.switch(MORE, if (on) "" else null)

    /** Spento, quello che si sapeva di dove sono non c'è più nemmeno in memoria; acceso, lo dirà la prossima lettura. */
    fun setWhere(on: Boolean) {
        shelf.switch(WHERE, if (on) "" else null)
        spots = null
    }

    fun setPlain(on: Boolean) = shelf.switch(PLAIN, if (on) mark(*phone.account().addresses.toTypedArray()) else null)

    /** Spento, delle voci scritte non si sa più niente: non si tolgono, e la stessa può ripartire. */
    fun setWrites(on: Boolean) {
        shelf.switch(LISTS, if (on) "" else null)
        if (!on) recent.clear()
    }

    /** Indirizzi o token sono stati salvati: quello che si sapeva di prima non vale più. */
    fun forget() {
        shelf.drop()
        spots = null
        recent.clear()
        shelf.note { Notes() }
    }

    fun report(): Report {
        val account = phone.account()
        val notes = shelf.notes
        return Report(
            on = on,
            more = more,
            plain = plain(account),
            where = where,
            writes = writes,
            incomplete = missing(account, plain = true),
            onlyHttp = account.addresses.isNotEmpty() && account.addresses.none(::secure),
            empty = !shelf.has(owner(account)),
            reading = reading,
            read = notes.read,
            act = notes.act,
            note = notes.note,
        )
    }

    /** Perché la porta non ha niente da dare; null se è pronta. */
    private fun shut(account: Account): Outcome? = when {
        !on -> Outcome.OFF
        missing(account, plain(account)) -> Outcome.NOT_SET_UP
        else -> null
    }

    private fun owner(account: Account): String = mark(*account.addresses.toTypedArray(), account.token)

    // Quello che si sa senza rete.

    /** [people]: chi chiede sa cos'è una persona (vedi [knowsPeople]); se no chi vive in casa non è nel conto. */
    fun hello(people: Boolean = true): Map<String, Any?> {
        val account = phone.account()
        val shut = shut(account)
        val copy = if (shut == null) shelf.copy(owner(account)) else null
        // Dov'è chi vive in casa si dice con l'interruttore acceso: le righe dicono allora se è a casa o fuori, e dopo una
        // lettura anche dove si trova.
        val told = copy != null && where
        return mapOf(
            "version" to VERSION,
            "what" to "home",
            "state" to (shut?.code ?: "ready"),
            "count" to (copy?.let { it.count - if (people) 0 else it.things.count { thing -> thing.kind == Kind.PERSON } } ?: 0),
            // Cambia anche col secondo interruttore, che dà o toglie il tasto a molte righe, e col quarto.
            "stamp" to if (copy == null) 0L else (copy.stamp * 2 + if (more) 1 else 0) * 2 + if (told) 1 else 0,
            "where" to if (told) 1 else 0,
            // Se myGlass può scrivere negli elenchi: una Plancia che non lo sa fare non lo dice.
            "notes" to if (writes) "on" else "off",
        )
    }

    /** Dov'è chi vive in casa, se lo si sa per [owner] e per questa copia: null se no. */
    private fun spots(owner: String): Map<String, Position>? = spots?.takeIf { where && it.owner == owner && it.turn == shelf.turn }?.at

    /** Le righe dell'elenco, dalla copia: nessuna se la porta non è pronta. [people]: anche quelle di chi vive in casa. */
    fun rows(people: Boolean = true): List<Map<String, Any?>> {
        val account = phone.account()
        if (shut(account) != null) return emptyList()
        val more = more
        val notFromHere = phone.notFromHere()
        val owner = owner(account)
        val told = where
        val spots = spots(owner).orEmpty()
        val things = shelf.copy(owner)?.things.orEmpty().filter { people || it.kind != Kind.PERSON }
        return things.map { it.row(more, notFromHere, told, spots[it.id]) }
    }

    // La lettura.

    /**
     * Legge le cose di casa e rifà la copia. Chi chiede mentre un'altra lettura è in corso la aspetta e ha lo stesso
     * esito, e così chi chiede troppo presto; [now]: subito lo stesso, perché l'ha chiesto una mano sulla schermata.
     */
    fun refresh(now: Boolean = false): Outcome = synchronized(oneReading) {
        // Si guarda per primo: se da qui in poi la porta si spegne, o si preme Salva, quello che si legge non vale più.
        val turn = shelf.turn
        val account = phone.account()
        shut(account)?.let { return it }
        val last = shelf.notes.read
        if (!now && last != null && phone.time() - last.at in 0 until times.apart) return last.outcome
        reading = true
        try {
            runBlocking { read(account, turn) }
        } finally {
            reading = false
        }
    }

    private suspend fun read(account: Account, turn: Int): Outcome {
        val owner = owner(account)
        val until = phone.uptime() + if (silent()) times.short else times.read
        val known = shelf.copy(owner)?.facts
        var count = 0
        val outcome = through(account, until, { Reading(account.token, known) }) { talk, line ->
            withTimeoutOrNull(until - phone.uptime()) { listen(talk, line) { talk.over } }
            val states = talk.states
            val facts = talk.facts
            if (states == null || facts == null) return@through Outcome.NO_ANSWER
            val things = listing(states, facts, talk.at)
            count = things.size
            // Dov'è chi vive in casa, solo per le persone che vanno nell'elenco, e solo in memoria.
            if (where) {
                val people = things.filter { it.kind == Kind.PERSON }.map { it.id }.toSet()
                val at = states.filter { it.id in people }.mapNotNull { raw -> positionOf(Kind.PERSON, raw)?.let { raw.id to it } }
                spots = Spots(owner, turn, at.toMap())
            }
            shelf.change(owner, turn) { old ->
                // Quello che un comando ha visto nel frattempo è più nuovo di quello che si è letto. Una riga più nuova di
                // adesso no: è di quando l'orologio del telefono era avanti.
                val newer = old?.things.orEmpty().filter { it.at > talk.at && it.at <= phone.time() }.associateBy { it.id }
                Copy(owner, stamp(old), things.size, things.take(ROWS).map { newer[it.id] ?: it }, facts)
            }
            Outcome.OK
        }
        // Nel frattempo l'interruttore è stato spento, o indirizzi e token sono altri: quello che si è letto non vale più.
        if (turn != shelf.turn) return shut(phone.account()) ?: Outcome.NO_ANSWER
        shelf.note { it.copy(read = Mark(phone.time(), outcome, count)) }
        phone.log("myGlass, lettura: ${outcome.code}, $count cose")
        return outcome
    }

    private fun stamp(old: Copy?): Long = maxOf(phone.time(), (old?.stamp ?: 0) + 1)

    // Il comando.

    /** Un esito, e com'è la cosa adesso, se si sa. */
    private class Reply(val outcome: Outcome, thing: Thing? = null) {
        // Spenta la porta, da qui non esce più niente.
        val thing = thing.takeUnless { outcome == Outcome.OFF }
    }

    /**
     * Fa il comando [code] sulla cosa [id]: l'esito, e com'è la cosa dopo. [level] è quello che myGlass ha messo con la
     * chiave "level", di qualsiasi tipo: va solo con una barra, ed è un numero intero da 0 a 100.
     */
    fun act(id: String?, code: String?, level: Any? = null): Map<String, Any?> {
        val turn = shelf.turn
        val account = phone.account()
        val shut = shut(account)
        val reply = if (shut != null) Reply(shut) else act(account, turn, id, Verb.of(code), level)
        // Chi trova occupato non copre l'esito di chi sta lavorando, e dopo un Salva quello di prima non dice più niente.
        if (shut == null && reply.outcome != Outcome.BUSY && turn == shelf.turn) {
            shelf.note { it.copy(act = Mark(phone.time(), reply.outcome)) }
            phone.log("myGlass, comando: ${reply.outcome.code}")
        }
        // Di una persona, che non si comanda, la risposta non dice com'è: lo dicono le righe, e solo con l'interruttore apposta.
        return mapOf("result" to reply.outcome.code) + reply.thing?.takeUnless { it.kind == Kind.PERSON }?.now(more, phone.notFromHere()).orEmpty()
    }

    private fun act(account: Account, turn: Int, id: String?, verb: Verb?, level: Any?): Reply {
        val copy = shelf.copy(owner(account))
        val thing = copy?.things?.find { it.id == id }
        if (thing == null || verb == null || !fits(verb, level)) return Reply(Outcome.NOT_ALLOWED, thing)
        if (!acting.compareAndSet(false, true)) return Reply(Outcome.BUSY, thing)
        return try {
            if (pace.take(thing.id, phone.uptime())) runBlocking { command(account, turn, copy.facts, thing, verb, level as Int?) }
            else Reply(Outcome.BUSY, thing)
        } finally {
            acting.set(false)
        }
    }

    /** Un numero solo con una barra, e solo intero da 0 a 100: da una myGlass più vecchia non arriva mai. */
    private fun fits(verb: Verb, level: Any?): Boolean = if (verb == Verb.LEVEL) level is Int && level in 0..100 else level == null

    /** Gli interruttori si guardano quando si decide: possono essere cambiati mentre ci si collegava. */
    private val may = { seen: Thing ->
        when {
            !on -> Outcome.OFF
            !seen.allowed(more) -> Outcome.NOT_ALLOWED
            else -> null
        }
    }

    private suspend fun command(account: Account, turn: Int, facts: Facts, thing: Thing, verb: Verb, level: Int?): Reply {
        val until = phone.uptime() + times.act
        val reach = if (silent()) phone.uptime() + times.short else until
        var fresh: Thing? = thing
        val outcome = through(account, reach, { Acting(account.token, thing, verb, facts, level, may) }) { talk, line ->
            watch(talk, line, until, if (thing.kind == Kind.BLIND) times.watchBlind else times.watch).also {
                fresh = talk.fresh
                keep(owner(account), turn, mapOf(thing.id to talk.fresh), talk.facts)
            }
        }
        return Reply(outcome, fresh)
    }

    /**
     * Fa il comando [code] su tutte le luci della stanza [room], quelle che myGlass può comandare una per una: un comando solo,
     * che occupa la porta come gli altri. L'esito, e l'ora.
     */
    fun lights(room: String?, code: String?, level: Any? = null): Map<String, Any?> {
        val turn = shelf.turn
        val account = phone.account()
        val shut = shut(account)
        val outcome = shut ?: lights(account, turn, room, Verb.of(code), level)
        if (shut == null && outcome != Outcome.BUSY && turn == shelf.turn) {
            shelf.note { it.copy(act = Mark(phone.time(), outcome)) }
            phone.log("myGlass, luci di una stanza: ${outcome.code}")
        }
        return mapOf("result" to outcome.code, "at" to phone.time())
    }

    private fun lights(account: Account, turn: Int, room: String?, verb: Verb?, level: Any?): Outcome {
        if (verb !in setOf(Verb.ON, Verb.OFF, Verb.LEVEL) || !fits(verb!!, level)) return Outcome.NOT_ALLOWED
        val copy = shelf.copy(owner(account))
        val lights = copy?.things.orEmpty().filter { it.kind == Kind.LIGHT && it.room == room && room != null }
        if (copy == null || lights.isEmpty()) return Outcome.CHANGED
        if (!acting.compareAndSet(false, true)) return Outcome.BUSY
        return try {
            if (!pace.take("stanza $room", phone.uptime())) Outcome.BUSY
            else runBlocking { lighting(account, turn, copy.facts, room!!, lights, verb, level as Int?) }
        } finally {
            acting.set(false)
        }
    }

    private suspend fun lighting(
        account: Account, turn: Int, facts: Facts, room: String, lights: List<Thing>, verb: Verb, level: Int?,
    ): Outcome {
        val until = phone.uptime() + times.act
        val reach = if (silent()) phone.uptime() + times.short else until
        return through(account, reach, { Lighting(account.token, room, lights, verb, level, facts, may) }) { talk, line ->
            watch(talk, line, until, times.watch).also { keep(owner(account), turn, talk.fresh, talk.facts) }
        }
    }

    /** Lascia parlare fino a un esito; dal momento in cui il comando è partito aspetta al più [patience]. */
    private suspend fun watch(talk: Command, line: Line, until: Long, patience: Long): Outcome {
        var end = until
        var sent = false
        while (!talk.over) {
            val message = withTimeoutOrNull(end - phone.uptime()) { line.next() } ?: break
            // Se il comando non è partito la connessione era già chiusa: casa non risponde, e niente è successo. Se è partito in
            // un giro di prima, si è chiusa dopo: si sa quello che si è visto fin lì, e se no forse è arrivato.
            if (!talk.hear(message, phone.time()).all(line::say)) {
                return if (sent) talk.outcome ?: talk.lastly() ?: Outcome.SENT else Outcome.NO_ANSWER
            }
            if (talk.sent && !sent) {
                sent = true
                end = minOf(until, phone.uptime() + patience)
            }
        }
        return talk.outcome ?: talk.lastly() ?: if (talk.sent) Outcome.SENT else Outcome.NO_ANSWER
    }

    /** La copia sa quello che il comando ha visto: com'è ogni cosa di [fresh], o che non va più nell'elenco (null). */
    private fun keep(owner: String, turn: Int, fresh: Map<String, Thing?>, facts: Facts) {
        if (fresh.isEmpty()) return
        shelf.change(owner, turn) { old ->
            if (old == null) return@change null
            val things = old.things.mapNotNull { if (it.id in fresh) fresh[it.id] else it }
            Copy(owner, stamp(old), old.count - (old.things.size - things.size), things, facts)
        }
    }

    // Gli elenchi. Del testo di una voce qui non resta niente: passa solo per andare all'elenco, e nel log c'è solo l'esito.

    /** Gli interruttori si guardano anche qui quando si decide: la porta, e quello degli elenchi. */
    private val mayWrite = {
        when {
            !on -> Outcome.OFF
            !writes -> Outcome.NOT_ALLOWED
            else -> null
        }
    }

    /** Perché myGlass non può scrivere negli elenchi; null se può. */
    private fun unwritable(account: Account): Outcome? = shut(account) ?: if (writes) null else Outcome.NOT_ALLOWED

    /**
     * Gli elenchi in cui myGlass può scrivere, letti adesso da Home Assistant: non se ne tiene una copia. Una lettura alla
     * volta, e non più di [NOTES] al minuto.
     */
    fun lists(): Map<String, Any?> {
        val turn = shelf.turn
        val account = phone.account()
        val blocked = unwritable(account)
        var found: List<TodoList> = emptyList()
        val read = blocked ?: when {
            !gathering.compareAndSet(false, true) -> Outcome.BUSY
            else -> try {
                if (!gatherings.take(LISTED, phone.uptime())) Outcome.BUSY
                else runBlocking { gather(account) { found = it } }
            } finally {
                gathering.set(false)
            }
        }
        // Spenti nel frattempo, o salvati altri indirizzi o un altro token: gli elenchi letti non escono.
        val outcome = when {
            read != Outcome.OK -> read
            turn != shelf.turn -> shut(phone.account()) ?: Outcome.NO_ANSWER
            else -> unwritable(phone.account()) ?: Outcome.OK
        }
        val lists = found.takeIf { outcome == Outcome.OK }.orEmpty()
        if (blocked == null && read != Outcome.BUSY) phone.log("myGlass, elenchi: ${outcome.code}, ${lists.size}")
        if (outcome != Outcome.OK) return mapOf("result" to outcome.code)
        return mapOf(
            "result" to outcome.code,
            "ids" to lists.map { it.id }.toTypedArray(),
            "titles" to lists.map { it.title }.toTypedArray(),
            "keeps" to lists.map { it.keeps }.toIntArray(),
            // Quanto può essere lunga una voce: myGlass lo dice prima di mandarla.
            "longest" to LINE,
        )
    }

    private suspend fun gather(account: Account, found: (List<TodoList>) -> Unit): Outcome {
        val until = phone.uptime() + if (silent()) times.short else times.read
        return through(account, until, { Gathering(account.token) }) { talk, line ->
            withTimeoutOrNull(until - phone.uptime()) { listen(talk, line) { talk.over } }
            found(talk.lists ?: return@through Outcome.NO_ANSWER)
            Outcome.OK
        }
    }

    /** Un esito, e la chiave per togliere la voce, se si può. */
    private class Written(val outcome: Outcome, val undo: String? = null)

    /**
     * Scrive nell'elenco [list], che myGlass chiama [title], la voce [text], con [description], [day] e [due] se ci sono:
     * sono quello che myGlass ha messo con quelle chiavi, di qualsiasi tipo. Una volta sola, e mai di nuovo da sé. L'esito,
     * e la chiave per toglierla, se si può.
     */
    fun note(list: String?, title: Any?, text: Any?, description: Any?, day: Any?, due: Any?): Map<String, Any?> {
        val turn = shelf.turn
        val account = phone.account()
        val blocked = unwritable(account)
        val written = if (blocked != null) Written(blocked) else note(account, list, title, text, description, day, due)
        // Il testo e l'elenco nel log non vanno: solo com'è andata. Con un interruttore spento non è andata in nessun modo.
        if (blocked == null && written.outcome != Outcome.BUSY && turn == shelf.turn) {
            shelf.note { it.copy(note = Mark(phone.time(), written.outcome)) }
            phone.log("myGlass, voce: ${written.outcome.code}")
        }
        return mapOf("result" to written.outcome.code) + written.undo?.let { mapOf("undo" to it) }.orEmpty()
    }

    private fun note(account: Account, list: String?, title: Any?, text: Any?, description: Any?, day: Any?, due: Any?): Written {
        val note = if (text is String && description is String? && day is String?) noteOf(text, description, day, due) else null
        if (note == null) return Written(Outcome.NOT_ALLOWED)
        // Un elenco che non può esserci, o una riga senza il suo nome: è cambiato qualcosa, e non ci si collega nemmeno.
        if (!isListId(list) || title !is String) return Written(Outcome.CHANGED)
        val owner = owner(account)
        val same = same(list!!, note.text)
        if (!acting.compareAndSet(false, true)) return Written(Outcome.BUSY)
        return try {
            when {
                // Due tocchi, o un tocco dopo una risposta arrivata tardi: la stessa voce non va due volte.
                recent.twice(owner, same, phone.uptime()) -> Written(Outcome.BUSY)
                !writing.take(same, phone.uptime()) -> Written(Outcome.BUSY)
                else -> runBlocking { writing(account, owner, list, title, note, same) }
            }
        } finally {
            acting.set(false)
        }
    }

    private suspend fun writing(account: Account, owner: String, list: String, title: String, note: Note, same: String): Written {
        val turn = recent.turn
        val until = phone.uptime() + times.act
        val reach = if (silent()) phone.uptime() + times.short else until
        var uid: String? = null
        // La voce la si aspetta per tutto il tempo del comando, non quanto una luce: con CalDAV Home Assistant risponde appena
        // il server l'ha scritta, e la ridice solo dopo aver riletto l'elenco, altre due domande al server.
        val outcome = through(account, reach, { Writing(account.token, list, title, note, mayWrite) }) { talk, line ->
            watch(talk, line, until, times.act).also { uid = talk.uid }
        }
        // Partita, anche se non si sa se è arrivata: per un minuto la stessa non riparte.
        if (outcome != Outcome.DONE && outcome != Outcome.SENT) return Written(outcome)
        return Written(outcome, recent.keep(owner, list, same, uid.takeIf { outcome == Outcome.DONE }, phone.uptime(), turn))
    }

    /** Toglie la voce di [undo], quella e nessun'altra, se è di meno di un minuto fa e nell'elenco è ancora com'era. */
    fun unnote(undo: String?): Map<String, Any?> {
        val turn = shelf.turn
        val account = phone.account()
        val blocked = unwritable(account)
        val outcome = blocked ?: unnote(account, undo)
        if (blocked == null && outcome != Outcome.BUSY && turn == shelf.turn) {
            shelf.note { it.copy(note = Mark(phone.time(), outcome, TAKEN_BACK)) }
            phone.log("myGlass, voce tolta: ${outcome.code}")
        }
        return mapOf("result" to outcome.code)
    }

    private fun unnote(account: Account, undo: String?): Outcome {
        if (undo == null) return Outcome.NOT_ALLOWED
        val written = recent.find(undo, owner(account), phone.uptime()) ?: return Outcome.LATE
        if (!acting.compareAndSet(false, true)) return Outcome.BUSY
        return try {
            if (!writing.take(undo, phone.uptime())) Outcome.BUSY else runBlocking { erasing(account, written) }
        } finally {
            acting.set(false)
        }
    }

    private suspend fun erasing(account: Account, written: Recent.Written): Outcome {
        val until = phone.uptime() + times.act
        val reach = if (silent()) phone.uptime() + times.short else until
        val make = { Erasing(account.token, written.list, written.uid!!, written.same, mayWrite) }
        // Come quando la si scrive: per tutto il tempo del comando.
        val outcome = through(account, reach, make) { talk, line -> watch(talk, line, until, times.act) }
        when (outcome) {
            // Tolta: la stessa voce si può scrivere di nuovo.
            Outcome.DONE -> recent.forget(written)
            // Non si sa se è andata, o la voce non è più quella: non la si toglie una seconda volta.
            Outcome.SENT, Outcome.CHANGED -> recent.spend(written)
            else -> Unit
        }
        return outcome
    }

    // La strada fino a Home Assistant.

    /**
     * L'ultima volta, poco fa, casa non ha risposto: non la si aspetta tanto un'altra volta. Un "non si comanda" non conta:
     * di solito si dice senza collegarsi.
     */
    private fun silent(): Boolean {
        val notes = shelf.notes
        val last = listOfNotNull(notes.read, notes.act, notes.note).filter { it.outcome != Outcome.NOT_ALLOWED }.maxByOrNull { it.at }
        return last?.outcome == Outcome.NO_ANSWER && phone.time() - last.at in 0 until times.silence
    }

    /**
     * Prova gli indirizzi, uno alla volta e non oltre [until], finché uno accetta il token; poi [use] parla. Se nessuno ha
     * nemmeno trovato la strada, e subito, può essere che Android stia ancora dando la rete a Plancia: riprova una volta.
     */
    private suspend fun <T : Talk> through(account: Account, until: Long, make: () -> T, use: suspend (T, Line) -> Outcome): Outcome {
        var again = false
        while (true) {
            val net = phone.net()
            val notes = shelf.notes
            val roads = roads(account, plain(account), net, notes.refusals, notes.good, phone.time())
            // Senza rete si riprova; sulla sola rete cellulare con un indirizzo http no.
            if (roads.no != null && (net != null || again)) return roads.no
            var reachable = false
            roads.addresses.forEachIndexed { index, address ->
                val start = phone.uptime()
                val others = roads.addresses.size - index - 1
                val left = until - start
                val share = if (others == 0) left else minOf(times.address, left / (others + 1))
                val talk = make()
                val line = phone.dial(address, net.takeUnless { secure(address) })
                try {
                    withTimeoutOrNull(share) { listen(talk, line) { talk.open || talk.over } }
                    when {
                        talk.open -> {
                            shelf.note { it.copy(good = mark(address)) }
                            return use(talk, line)
                        }
                        // Un rifiuto si crede solo a un https: a un indirizzo http, su un'altra rete, può rispondere un altro.
                        talk.refused && secure(address) && net != null -> {
                            val refusal = Refusal(mark(address, account.token), net.id, phone.time())
                            shelf.note { it.copy(refusals = it.refusals.filter { old -> old.fresh(refusal.at) } + refusal) }
                            return Outcome.REFUSED
                        }
                        !line.lost || phone.uptime() - start >= times.quick -> reachable = true
                    }
                    phone.log("myGlass, un indirizzo non va: " + (line.error ?: if (talk.refused) "token rifiutato" else "tempo scaduto"))
                } catch (e: RuntimeException) {
                    // Uno sbaglio che non si è previsto: del messaggio non ci si fida, può avere dentro un nome.
                    phone.log("myGlass, errore: ${e.javaClass.simpleName}")
                    return Outcome.NO_ANSWER
                } finally {
                    line.hangUp()
                }
            }
            if (reachable) return Outcome.NO_ANSWER
            if (again) return Outcome.NO_NETWORK
            again = true
            delay(times.again)
        }
    }

    private suspend fun listen(talk: Talk, line: Line, enough: () -> Boolean) {
        while (!enough()) {
            val message = line.next() ?: return
            if (!talk.hear(message, phone.time()).all(line::say)) return
        }
    }

    private companion object {
        const val ON = "on"
        const val MORE = "more"
        const val PLAIN = "plain"
        const val WHERE = "where"
        const val LISTS = "lists"
        const val LISTED = "elenchi"

        /** Quante voci al minuto, scritte o tolte, e letture degli elenchi. */
        const val NOTES = 10
    }
}
