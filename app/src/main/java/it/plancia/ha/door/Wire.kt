package it.plancia.ha.door

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/**
 * Le connessioni della porta, che durano una domanda. Non sono quelle dell'auto ([it.plancia.ha.data.HaClient]): si
 * arrendono prima, non seguono chi le rimanda altrove, possono passare da una rete sola, e di un errore tengono la
 * classe e non il messaggio, che ha dentro l'indirizzo.
 */
class Wire {

    private val http = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    /** [sockets] e [dns] legano la connessione a una rete; senza, passa da dove dice Android. */
    fun open(address: String, sockets: SocketFactory? = null, dns: Dns? = null): Line {
        val client = if (sockets == null && dns == null) http else http.newBuilder()
            .apply { sockets?.let(::socketFactory) }
            .apply { dns?.let(::dns) }
            .build()
        return SocketLine(client, address)
    }
}

private class SocketLine(client: OkHttpClient, address: String) : WebSocketListener(), Line {

    private val messages = Channel<Message>(Channel.UNLIMITED)
    private val closed = CompletableDeferred<Unit>()
    private var socket: WebSocket? = null

    @Volatile
    private var open = false

    @Volatile
    override var lost = false
        private set

    @Volatile
    override var error: String? = null
        private set

    init {
        try {
            socket = client.newWebSocket(Request.Builder().url("${address.trimEnd('/')}/api/websocket").build(), this)
        } catch (e: IllegalArgumentException) {
            end(e)
        }
    }

    override suspend fun next(): Message? = messages.receiveCatching().getOrNull()

    override fun say(message: Message): Boolean = socket?.send(JSONObject(message).toString()) == true

    /** Saluta e chiude: chi non risponde al saluto si lascia lì. */
    override suspend fun hangUp() {
        if (open && socket?.close(1000, null) == true) withTimeoutOrNull(BYE) { closed.await() }
        socket?.cancel()
        messages.close()
    }

    override fun onOpen(webSocket: WebSocket, response: Response) {
        open = true
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        try {
            when (val it = JSONTokener(text).nextValue()) {
                is JSONObject -> messages.trySend(it.toMessage())
                is JSONArray -> for (i in 0 until it.length()) (it.opt(i) as? JSONObject)?.let { messages.trySend(it.toMessage()) }
            }
        } catch (e: JSONException) {
            end(e)
            webSocket.cancel()
        }
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        webSocket.close(1000, null)
        end(null)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = end(null)

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = end(t)

    private fun end(cause: Throwable?) {
        if (cause != null && error == null) {
            error = cause.javaClass.simpleName
            lost = noWay(cause)
        }
        messages.close()
        closed.complete(Unit)
    }

    /** Il telefono non ha trovato la strada: un nome che non si trova, una rete che non c'è o che Android nega. */
    private fun noWay(cause: Throwable): Boolean = generateSequence(cause) { it.cause }.take(5).any { e ->
        e is UnknownHostException || e is SecurityException || NO_WAY.any(e.message.orEmpty()::contains)
    }

    private companion object {
        const val BYE = 250L
        val NO_WAY = listOf("ENETUNREACH", "Network is unreachable", "ENONET", "EPERM", "EACCES")
    }
}

private fun JSONObject.toMessage(): Message {
    val map = LinkedHashMap<String, Any?>(length())
    for (key in keys()) map[key] = plain(opt(key))
    return map
}

private fun plain(value: Any?): Any? = when (value) {
    is JSONObject -> value.toMessage()
    is JSONArray -> List(value.length()) { plain(value.opt(it)) }
    JSONObject.NULL -> null
    else -> value
}
