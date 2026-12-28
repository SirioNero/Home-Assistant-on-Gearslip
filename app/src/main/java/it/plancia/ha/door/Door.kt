package it.plancia.ha.door

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import it.plancia.ha.PlanciaApp
import it.plancia.ha.R

/**
 * La porta per la ricerca di myGlass, la schermata Home dello stesso autore, che non arriva a casa dalla rete: le dà
 * l'elenco delle cose di casa e fa per lei un comando alla volta; se lo si permette, scrive per lei una voce in un elenco
 * di Home Assistant, e la toglie. Il patto tra le due app è docs/SOURCES.md, nel repository di myGlass; cosa si può
 * comandare è in Table.kt, cosa succede in House.kt, gli elenchi in Lists.kt.
 *
 * È esportata e senza un permesso nel manifest, perché le due app hanno firme diverse: chi può chiamare lo dice
 * myglass_allowlist, e si guarda qui, a ogni chiamata. Chiunque altro riceve una SecurityException e niente altro. Vale
 * anche nella build debug, che finisce sui telefoni: qui non ci sono scorciatoie.
 */
class Door : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val caller = onlyMyGlass()
        val cursor = MatrixCursor(COLUMNS.toTypedArray())
        if (uri.path == "/things") house.rows(context!!.peopleFor(caller)).forEach { row -> cursor.addRow(COLUMNS.map(row::get)) }
        return cursor
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val caller = onlyMyGlass()
        return when (method) {
            "hello" -> bundle(house.hello(context!!.peopleFor(caller)))
            "refresh" -> bundle(mapOf("result" to house.refresh().code))
            "act" -> bundle(house.act(arg, extras?.getString("verb"), extras?.level))
            "lights" -> bundle(house.lights(arg, extras?.getString("verb"), extras?.level))
            "lists" -> bundle(house.lists())
            "note" -> bundle(
                with(extras ?: Bundle()) { house.note(arg, any("title"), any("text"), any("description"), any("day"), any("due")) },
            )
            "unnote" -> bundle(house.unnote(arg))
            else -> Bundle()
        }
    }

    /** Il numero di una barra, com'è arrivato: di che tipo sia lo guarda House. */
    @Suppress("DEPRECATION")
    private val Bundle.level: Any? get() = if (containsKey("level")) get("level") else null

    /** Quello che myGlass ha messo con la chiave [key], com'è arrivato: lo guarda House. */
    @Suppress("DEPRECATION")
    private fun Bundle.any(key: String): Any? = if (containsKey(key)) get(key) else null

    private val house: House get() = (context!!.applicationContext as PlanciaApp).house

    /** Chi chiama, se è myGlass: se no una SecurityException. */
    private fun onlyMyGlass(): String {
        val caller = try {
            callingPackage
        } catch (e: SecurityException) {
            null
        }
        if (caller == null || !context!!.isMyGlass(caller)) {
            Log.w("Plancia", "Porta chiusa a $caller")
            throw SecurityException()
        }
        return caller
    }

    private fun bundle(answer: Map<String, Any?>) = Bundle().apply {
        for ((key, value) in answer) when (value) {
            is String -> putString(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Double -> putDouble(key, value)
            is Array<*> -> putStringArray(key, value.filterIsInstance<String>().toTypedArray())
            is IntArray -> putIntArray(key, value)
        }
    }

    // Nient'altro: si legge l'elenco e si chiama.

    override fun getType(uri: Uri): String? {
        onlyMyGlass()
        return null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        onlyMyGlass()
        return null
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        onlyMyGlass()
        return 0
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        onlyMyGlass()
        return 0
    }
}

/**
 * Il pacchetto è quello di myGlass ed è firmato con la sua chiave. Prima di Android 9 non si può chiedere: lì la porta non
 * risponde a nessuno.
 */
private fun Context.isMyGlass(name: String?): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && name != null &&
        Callers.digests(visitors, name).any { packageManager.hasSigningCertificate(name, it, PackageManager.CERT_INPUT_SHA256) }

/**
 * Le righe di chi vive in casa vanno alla myGlass [name]: la sua versione, come la dice Android, sa cos'è una persona
 * ([knowsPeople]). Se Android non la dice, no. Si chiede solo dopo [isMyGlass], che prima di Android 9 non lascia passare
 * nessuno; getPackageInfo con le opzioni come oggetto c'è solo da Android 13.
 */
@Suppress("DEPRECATION")
private fun Context.peopleFor(name: String): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
    try {
        knowsPeople(packageManager.getPackageInfo(name, 0).longVersionCode)
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

/** Su questo telefono c'è myGlass, con la sua firma. */
val Context.hasMyGlass: Boolean get() = Callers.packages(visitors).any(::isMyGlass)

private val Context.visitors: List<String> get() = resources.getStringArray(R.array.myglass_allowlist).toList()
