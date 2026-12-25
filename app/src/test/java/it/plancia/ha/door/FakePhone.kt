package it.plancia.ha.door

import kotlinx.coroutines.channels.Channel
import java.util.Collections

/** Il telefono finto: le reti, gli indirizzi a cui risponde qualcuno, e il log. */
class FakePhone(var addresses: List<String> = listOf(HOME), var token: String = FakeHome.TOKEN) : Phone {
    val homes = HashMap<String, FakeHome>()

    /** Indirizzi che non si trovano: finiscono subito. */
    val lost = HashSet<String>()
    var net: Net? = Net(1, near = true)
    val dialed: MutableList<String> = Collections.synchronizedList(ArrayList())
    val lines: MutableList<FakeLine> = Collections.synchronizedList(ArrayList())
    val log: MutableList<String> = Collections.synchronizedList(ArrayList())

    /** Ogni connessione fa cadere chi la usa, con questo messaggio. */
    var broken: String? = null

    /** Succede una volta sola, appena la porta guarda l'ora, o ha letto gli indirizzi: per infilarsi tra due sue righe. */
    @Volatile
    var onTime: (() -> Unit)? = null

    @Volatile
    var onAccount: (() -> Unit)? = null

    /** Quanto è avanti l'orologio, in millisecondi. */
    @Volatile
    var ahead = 0L

    override fun account() = Account(addresses, token).also { onAccount?.also { onAccount = null }?.invoke() }
    override fun net(): Net? = net
    override fun time(): Long {
        onTime?.also { onTime = null }?.invoke()
        return START + uptime()
    }
    override fun uptime(): Long = System.nanoTime() / 1_000_000 + ahead
    override fun notFromHere() = "non si comanda da qui"
    override fun log(line: String) {
        log += line
    }

    override fun dial(address: String, net: Net?): Line {
        dialed += address + if (net == null) "" else " solo ${net.id}"
        return FakeLine(homes[address].takeUnless { address in lost }, address in lost, broken).also { lines += it }
    }

    companion object {
        const val HOME = "https://casa.example"
        private const val START = 1_766_000_000_000
    }
}

/** Una connessione finta; senza [home] non risponde nessuno, e se è [lost] finisce subito. */
class FakeLine(private val home: FakeHome?, override val lost: Boolean, private val broken: String? = null) : Line {
    private val messages = Channel<Message>(Channel.UNLIMITED)
    override val error = if (lost) "UnknownHostException" else null
    var closed = false
        private set

    /** Quello che le si dice non parte più. */
    @Volatile
    var cut = false

    init {
        home?.greet()?.forEach { messages.trySend(it) }
        if (lost) messages.close()
    }

    override suspend fun next(): Message? {
        if (broken != null) throw IllegalStateException(broken)
        return messages.receiveCatching().getOrNull()
    }

    override fun say(message: Message): Boolean {
        if (closed || lost || cut) return false
        home?.answer(message)?.forEach { messages.trySend(it) }
        return true
    }

    /** Home Assistant manda qualcosa da sé. */
    fun push(sent: List<Message>) = sent.forEach { messages.trySend(it) }

    /** La connessione cade. */
    fun drop() {
        messages.close()
    }

    override suspend fun hangUp() {
        closed = true
        messages.close()
    }
}
