package it.plancia.ha.door

import android.app.Activity
import android.text.format.DateFormat
import android.view.View
import android.widget.Switch
import android.widget.TextView
import it.plancia.ha.PlanciaApp
import it.plancia.ha.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

/**
 * La parte della schermata che apre la porta a myGlass: cinque interruttori, e com'è andata l'ultima volta. Si vede solo se
 * su questo telefono c'è myGlass con la sua firma. Legge le cose di casa quando si accende un interruttore che serve per
 * leggerle, e dopo un Salva: mai solo perché la schermata si apre.
 */
class DoorCard(private val activity: Activity, private val scope: CoroutineScope) {

    private val house = (activity.application as PlanciaApp).house
    private val card = activity.findViewById<View>(R.id.door)
    private val find = activity.findViewById<Switch>(R.id.door_find)
    private val more = activity.findViewById<Switch>(R.id.door_more)
    private val moreHelp = activity.findViewById<View>(R.id.door_more_help)
    private val plain = activity.findViewById<Switch>(R.id.door_plain)
    private val plainHelp = activity.findViewById<View>(R.id.door_plain_help)
    private val where = activity.findViewById<Switch>(R.id.door_where)
    private val whereHelp = activity.findViewById<View>(R.id.door_where_help)
    private val lists = activity.findViewById<Switch>(R.id.door_lists)
    private val listsHelp = activity.findViewById<View>(R.id.door_lists_help)
    private val status = activity.findViewById<TextView>(R.id.door_status)

    /** Le letture di cui si aspetta l'esito. */
    private var waiting = 0

    init {
        find.onMoved({ it.on }) { on ->
            house.setOn(on)
            if (on) read() else show()
        }
        more.onMoved({ it.more }) { on ->
            house.setMore(on)
            show()
        }
        plain.onMoved({ it.plain }) { on ->
            house.setPlain(on)
            if (on) read() else show()
        }
        // Dov'è chi vive in casa arriva con una lettura.
        where.onMoved({ it.where }) { on ->
            house.setWhere(on)
            if (on) read() else show()
        }
        // Gli elenchi myGlass li chiede quando servono: non c'è niente da leggere.
        lists.onMoved({ it.writes }) { on ->
            house.setWrites(on)
            show()
        }
    }

    /** La schermata è davanti: myGlass può essere arrivata intanto, e una lettura può essere in corso. */
    fun resume() {
        if (waiting == 0 && house.report().reading) read(now = false) else show()
    }

    /**
     * Indirizzi e token sono stati salvati: la copia di prima si butta, e se la porta è aperta se ne fa una nuova. Se
     * myGlass è stata tolta con la porta aperta no: non la leggerebbe nessuno.
     */
    fun saved() {
        house.forget()
        if (house.report().on && activity.hasMyGlass) read() else show()
    }

    /** Legge le cose di casa e dice com'è andata; senza [now] aspetta la lettura in corso. */
    private fun read(now: Boolean = true) {
        waiting++
        show()
        scope.launch {
            withContext(Dispatchers.IO) { house.refresh(now) }
            waiting--
            show()
        }
    }

    private fun show() {
        val report = house.report()
        card.visible = activity.hasMyGlass
        find.isChecked = report.on
        more.isChecked = report.more
        plain.isChecked = report.plain
        where.isChecked = report.where
        lists.isChecked = report.writes
        plain.visible = report.onlyHttp
        plainHelp.visible = report.onlyHttp
        // Da soli gli altri non aprono niente.
        for (view in listOf(more, moreHelp, plain, plainHelp, where, whereHelp, lists, listsHelp)) {
            view.isEnabled = report.on
            view.alpha = if (report.on) 1f else 0.5f
        }
        val lines = listOfNotNull(
            advice(report),
            report.read?.let { text(R.string.door_last_read, time(it.at), result(it)) } ?: text(R.string.door_never_read),
            report.act?.let { text(R.string.door_last_act, time(it.at), result(it)) } ?: text(R.string.door_never_act),
            // Chi non scrive negli elenchi non ha una riga in più.
            report.note?.let { text(R.string.door_last_note, time(it.at), noted(it)) },
        ).joinToString("\n")
        // Riscritto uguale, TalkBack lo rileggerebbe.
        if (status.text.toString() != lines) status.text = lines
    }

    /** Cosa succede adesso, o cosa manca. */
    private fun advice(report: Report): String? = when {
        waiting > 0 -> text(R.string.door_reading)
        !report.on -> null
        report.incomplete -> text(R.string.status_incomplete)
        report.onlyHttp && !report.plain -> text(R.string.door_only_http)
        // Dopo un rifiuto non serve rileggere: serve un token nuovo, e lo dice già l'ultima lettura.
        report.empty && report.read?.outcome != Outcome.REFUSED -> text(R.string.door_empty)
        else -> null
    }

    private fun result(mark: Mark): String = when (mark.outcome) {
        Outcome.OK -> activity.resources.getQuantityString(R.plurals.door_found, mark.count, mark.count)
        Outcome.DONE -> text(R.string.door_done)
        Outcome.SENT -> text(R.string.door_sent)
        Outcome.UNAVAILABLE -> text(R.string.door_unavailable)
        Outcome.CHANGED -> text(R.string.door_changed)
        Outcome.NO_NETWORK -> text(R.string.door_no_network)
        Outcome.NO_ANSWER -> text(R.string.door_no_answer)
        Outcome.REFUSED -> text(R.string.door_refused)
        Outcome.NOT_ALLOWED, Outcome.BUSY, Outcome.NOT_SET_UP, Outcome.OFF, Outcome.LATE -> text(R.string.door_not_allowed)
    }

    /** Com'è andata l'ultima voce, scritta o da togliere ([TAKEN_BACK]): quello che non è dell'elenco, come per un comando. */
    private fun noted(mark: Mark): String {
        val back = mark.count == TAKEN_BACK
        return when (mark.outcome) {
            Outcome.DONE -> text(if (back) R.string.door_taken_back else R.string.door_written)
            Outcome.SENT -> text(if (back) R.string.door_undo_sent else R.string.door_note_sent)
            Outcome.CHANGED -> text(if (back) R.string.door_note_changed else R.string.door_list_changed)
            Outcome.UNAVAILABLE -> text(R.string.door_list_unavailable)
            Outcome.NOT_ALLOWED -> text(if (back) R.string.door_not_allowed else R.string.door_note_refused)
            Outcome.LATE -> text(R.string.door_late)
            else -> result(mark)
        }
    }

    private fun text(id: Int, vararg values: Any): String = activity.getString(id, *values)

    /** Giorno e ora, nella lingua della schermata e con le ore come le vuole il telefono. */
    private fun time(at: Long): String {
        val locale = activity.resources.configuration.locales[0]
        val shape = if (DateFormat.is24HourFormat(activity)) "dMMMHmm" else "dMMMhmma"
        return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, shape), locale).format(Date(at))
    }

    private var View.visible: Boolean
        get() = visibility == View.VISIBLE
        set(value) {
            visibility = if (value) View.VISIBLE else View.GONE
        }

    /** Solo se l'ha mosso una mano: quando è [show] a metterlo com'è, non c'è niente da cambiare. */
    private fun Switch.onMoved(now: (Report) -> Boolean, change: (Boolean) -> Unit) =
        setOnCheckedChangeListener { _, checked -> if (checked != now(house.report())) change(checked) }
}
