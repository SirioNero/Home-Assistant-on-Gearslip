package it.plancia.ha.phone

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import it.plancia.ha.R

/**
 * In fondo alle impostazioni: un liquore per Binks, in Bitcoin o con Lightning. Le stesse parole, lo stesso indirizzo e la
 * stessa offerta di myCar, Xonos, myGlass e del README; l'offerta è stata presa da un file, mai scritta a mano.
 * Ogni riga apre la sua finestra: la stringa intera e selezionabile, «Apri nel portafoglio», «Copia» e «Chiudi».
 */
class BinksCard(private val activity: Activity) {

    /** I due modi: lo schema che il portafoglio apre, e i testi e l'icona della finestra. */
    private enum class Way(val value: String, val scheme: String, val icon: Int, val title: Int, val text: Int, val noWallet: Int) {
        BITCOIN(BinksCard.ADDRESS, "bitcoin", R.drawable.ic_binks_bottle, R.string.binks_bitcoin_title, R.string.binks_bitcoin_text, R.string.binks_no_wallet_bitcoin),
        LIGHTNING(BinksCard.OFFER, "lightning", R.drawable.ic_binks_bolt, R.string.binks_lightning_title, R.string.binks_lightning_text, R.string.binks_no_wallet_lightning),
    }

    private var open: AlertDialog? = null

    init {
        activity.findViewById<View>(R.id.binks_bitcoin).setOnClickListener { show(Way.BITCOIN) }
        activity.findViewById<View>(R.id.binks_lightning).setOnClickListener { show(Way.LIGHTNING) }
    }

    /** La schermata se ne va (anche per un cambio di lingua): la finestra con lei. */
    fun close() {
        open?.dismiss()
        open = null
    }

    private fun show(way: Way) {
        close()
        val side = dp(24)
        val words = TextView(activity).apply {
            setText(way.text)
            setTextColor(activity.getColor(R.color.muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        // L'offerta è lunga quasi quattrocento lettere, e contano tutte: si va a capo dove capita, e la finestra scorre.
        val value = TextView(activity).apply {
            text = way.value
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setTextColor(activity.getColor(R.color.text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(12), 0, 0)
        }
        val note = TextView(activity).apply {
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setTextColor(activity.getColor(R.color.warm))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(12), 0, 0)
        }
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(side, dp(8), side, 0)
            addView(words)
            addView(value)
            addView(note)
        }
        // I tasti con null: quelli per aprire e copiare li ricollega onShow, perché non chiudano la finestra.
        val dialog = AlertDialog.Builder(activity)
            .setIcon(way.icon)
            .setTitle(way.title)
            .setView(ScrollView(activity).apply { addView(body) })
            .setPositiveButton(R.string.binks_open, null)
            .setNeutralButton(R.string.binks_copy, null)
            .setNegativeButton(R.string.binks_close, null)
            .create()
        val handler = Handler(Looper.getMainLooper())
        dialog.setOnShowListener {
            val copyButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            val back = Runnable { copyButton.setText(R.string.binks_copy) }
            fun copy() {
                activity.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(way.scheme, way.value))
                copyButton.setText(R.string.binks_copied)
                handler.removeCallbacks(back)
                handler.postDelayed(back, 2_000)
            }
            copyButton.setOnClickListener { copy() }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                // Senza un'app che apra bitcoin: o lightning: la stringa si copia, e la finestra lo dice.
                val opened = runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("${way.scheme}:${way.value}"))) }.isSuccess
                if (!opened) {
                    copy()
                    note.setText(way.noWallet)
                    note.visibility = View.VISIBLE
                }
            }
        }
        dialog.setOnDismissListener {
            handler.removeCallbacksAndMessages(null)
            if (open === dialog) open = null
        }
        open = dialog
        dialog.show()
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    companion object {
        /** L'indirizzo Bitcoin (SegWit nativo). */
        const val ADDRESS = "bc1qu8q2sc5kuccjj3zpzzfpj85xn7szp73nae9xlx"

        /** L'offerta Lightning (BOLT12): riutilizzabile, per qualsiasi importo. */
        const val OFFER = "lno1pgqppmsrse80qf0aara4slvcjxrvu6j2rp5ftmjy4yntlsmsutpkvkt6878s8qcdajhkvvql4u7uzy3kprze6scetxlelt6zsez7cvr9gu8r5hv8qgp5lxfp2qmwy5p2373s6v2uk3qhf37j7jswy4attxwv4guvjpwwlygqx0zjdyg56psvp2dp85030cva49xwpu2kzy42jv4qemts386yhdfe8673xfvhmv20c9pqq96lxfjht0gmjwrsx6lesqazfguy0w8d4py64upykyrhc9tp950tqlhmvej3xqcnet5pqqedmqpphys3at8e8tsj4sm6p0ejgm0q6h3sn8ha7gl6vqhxcp6e2n2ehz3qq2afrj9kmuych7gdjwkr4uvq"
    }
}
