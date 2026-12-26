package it.plancia.ha.door

import java.security.MessageDigest

/*
 * Dove può andare la chiave di casa, il token: la porta si apre più spesso dell'auto, e su qualunque Wi-Fi. Vale solo per
 * lei: l'auto prova gli indirizzi come ha sempre fatto.
 */

/** Indirizzi e token salvati nelle impostazioni. */
class Account(val addresses: List<String>, val token: String)

/** Una rete del telefono. [id] cambia quando cambia la rete; [near]: è Wi-Fi, cavo o VPN, non la rete cellulare. */
open class Net(val id: Long, val near: Boolean)

/** Un token è stato rifiutato a un indirizzo (l'impronta di tutti e due), da questa rete, a quest'ora. */
data class Refusal(val address: String, val net: Long, val at: Long)

/** Dove provare, in ordine, o perché non si prova. */
class Roads(val addresses: List<String>, val no: Outcome? = null)

fun secure(address: String): Boolean = address.startsWith("https://", ignoreCase = true)

/** Manca qualcosa per cominciare: un indirizzo, il token, o il sì a mandarlo senza protezione. */
fun missing(account: Account, plain: Boolean): Boolean =
    account.token.isBlank() || account.addresses.none { it.isNotBlank() } || account.addresses.none(::secure) && !plain

/**
 * Se c'è un indirizzo https si provano solo quelli, prima quello che ha risposto l'ultima volta: mai un http al posto di
 * un https che non va. Con soli http serve il sì dell'utente, e una rete che non sia la sola cellulare. Dove il token è
 * stato rifiutato non si torna finché la rete è la stessa, per un'ora: Home Assistant conta i tentativi sbagliati.
 */
fun roads(account: Account, plain: Boolean, net: Net?, refusals: List<Refusal>, good: String?, now: Long): Roads {
    if (missing(account, plain)) return Roads(emptyList(), Outcome.NOT_SET_UP)
    if (net == null) return Roads(emptyList(), Outcome.NO_NETWORK)
    val https = account.addresses.filter(::secure)
    if (https.isEmpty() && !net.near) return Roads(emptyList(), Outcome.NO_NETWORK)
    val open = https.ifEmpty { account.addresses }
        .filterNot { address -> refusals.any { it.address == mark(address, account.token) && it.net == net.id && it.fresh(now) } }
    if (open.isEmpty()) return Roads(emptyList(), Outcome.REFUSED)
    return Roads(open.sortedByDescending { mark(it) == good })
}

/** Vale per un'ora; anche se intanto l'orologio del telefono è tornato indietro, non per sempre. */
fun Refusal.fresh(now: Long): Boolean = now - at in 0 until 60 * 60 * 1000L

/** L'impronta di un indirizzo, o di indirizzi e token insieme: per riconoscerli senza scriverli in un altro file. */
fun mark(vararg texts: String): String =
    MessageDigest.getInstance("SHA-256").digest(texts.joinToString("\n").toByteArray())
        .joinToString("") { "%02x".format(it) }
