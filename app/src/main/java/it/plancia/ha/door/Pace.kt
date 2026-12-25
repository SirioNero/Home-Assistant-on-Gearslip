package it.plancia.ha.door

/**
 * Quanti comandi, e quanto vicini: la stessa cosa non due volte in un secondo, e in tutto non più di venti al minuto. Le
 * ore sono di un orologio che va solo avanti.
 */
class Pace {
    private class Start(val id: String, val at: Long)

    private val starts = ArrayDeque<Start>()

    /** Il comando può partire adesso; se sì, conta. */
    @Synchronized
    fun take(id: String, now: Long): Boolean {
        while (starts.isNotEmpty() && now - starts.first().at >= MINUTE) starts.removeFirst()
        if (starts.size >= MOST || starts.any { it.id == id && now - it.at < SECOND }) return false
        starts.addLast(Start(id, now))
        return true
    }

    private companion object {
        const val SECOND = 1_000L
        const val MINUTE = 60_000L
        const val MOST = 20
    }
}
