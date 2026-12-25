package it.plancia.ha.door

/** Quante righe può avere l'elenco. */
const val ROWS = 2000

/** Quello che i registri di Home Assistant dicono di una cosa. [aside]: è nascosta, o è una sua impostazione. */
data class Entry(val area: String?, val device: String?, val aside: Boolean)

/**
 * Un dispositivo. [names]: quello che gli ha dato chi lo usa, poi quello con cui è nato. [parent]: è una parte di un
 * altro, come una presa di una ciabatta.
 */
data class Device(val names: List<String>, val area: String?, val parent: String?)

/**
 * I registri: cambiano di rado, e si tengono con la copia dell'elenco. [loose] sono le cose che hanno uno stato ma non
 * sono nel registro; [at] è quando sono stati letti.
 */
class Facts(
    val entries: Map<String, Entry>,
    val devices: Map<String, Device>,
    val areas: Map<String, String>,
    val loose: Set<String>,
    val at: Long,
) {
    /** Sono di adesso, e sanno di tutte queste cose. */
    fun cover(ids: Collection<String>, now: Long): Boolean =
        now - at in 0 until STALE && ids.all { it in entries || it in loose }

    /** Il dispositivo di una cosa e quelli di cui fa parte, dal più vicino. */
    fun line(id: String): List<Device> = chain(entries[id]?.device).mapNotNull(devices::get)

    /** Il dispositivo intero, con tutte le sue parti: null per una cosa che non ne ha. */
    fun whole(id: String): String? = chain(entries[id]?.device).lastOrNull()

    private fun chain(device: String?): List<String> = generateSequence(device) { devices[it]?.parent }.take(DEEP).toList()

    /** La stanza della cosa, o quella del suo dispositivo. */
    fun room(id: String): String? = rooms(id).firstOrNull()

    fun rooms(id: String): List<String> =
        (listOf(entries[id]?.area) + line(id).map { it.area }).mapNotNull { area -> area?.let(areas::get) }.distinct()

    /**
     * I dispositivi che aprono: hanno una serratura, un allarme o una cover che non è una tenda o una tapparella. Lì non
     * si comanda niente, nemmeno la luce. [classOf] dice la classe di una cover, null se non si sa.
     */
    fun openers(classOf: (String) -> String?): Set<String> =
        entries.keys.filter { id ->
            when (val domain = id.substringBefore('.')) {
                "lock", "alarm_control_panel" -> true
                "cover" -> kindOf(domain, classOf(id)) != Kind.BLIND
                else -> false
            }
        }.mapNotNullTo(HashSet(), ::whole)

    /** Le cover dello stesso dispositivo di una cosa: per sapere se apre bisogna leggerne la classe. */
    fun coversBeside(id: String): List<String> {
        val whole = whole(id) ?: return emptyList()
        return entries.keys.filter { it != id && it.startsWith("cover.") && whole(it) == whole }
    }

    private companion object {
        const val STALE = 60 * 60 * 1000L
        const val DEEP = 5
    }
}

/**
 * Una cosa dell'elenco. [offer] è il verbo che avrebbe adesso, prima di guardare gli interruttori e [guarded]: ha una
 * parola pericolosa, o è di un dispositivo che apre.
 */
data class Thing(
    val id: String,
    val title: String,
    val place: String?,
    val words: String?,
    val kind: Kind,
    val now: Now,
    val offer: Verb?,
    val guarded: Boolean,
    val at: Long,
) {
    /** myGlass può comandarla, con questi interruttori. */
    fun allowed(more: Boolean): Boolean = kind.verbs.isNotEmpty() && !guarded && (more || !kind.more)

    fun verb(more: Boolean): Verb? = offer?.takeIf { allowed(more) }

    /** Una cosa che si comanderebbe, e da myGlass no, lo dice al posto delle parole di Home Assistant. */
    fun value(notFromHere: String): String? = if (guarded && kind.verbs.isNotEmpty()) notFromHere else now.value
}

/** La riga di una cosa appena letta; null se non va nell'elenco. [openers]: vedi [Facts.openers]. */
fun thingOf(raw: Raw, facts: Facts, openers: Set<String>, at: Long): Thing? {
    val kind = kindOf(raw.domain, raw.deviceClass) ?: return null
    if (raw.id.length > ID || facts.entries[raw.id]?.aside == true) return null
    val title = tidy(raw.name, TITLE) ?: tidy(raw.id.substringAfter('.').replace('_', ' '), TITLE) ?: return null
    val place = tidy(facts.room(raw.id), PLACE)
    val device = tidy(facts.line(raw.id).firstOrNull()?.names?.firstOrNull(), WORDS)
    return Thing(
        id = raw.id,
        title = title,
        place = place,
        words = device?.takeUnless { title.contains(it, ignoreCase = true) || place.equals(it, ignoreCase = true) },
        kind = kind,
        now = nowOf(kind, raw),
        offer = offered(kind, raw),
        guarded = facts.whole(raw.id)?.let(openers::contains) == true ||
            kind.verbs.isNotEmpty() && dangerous(kind, raw, facts),
        at = at,
    )
}

private fun dangerous(kind: Kind, raw: Raw, facts: Facts): Boolean {
    val id = raw.id.substringAfter('.').replace('_', ' ')
    val names = listOf(raw.name) + facts.line(raw.id).flatMap { it.names }
    // La luce del garage è una luce. Una che dice di aprirlo è un relè che Home Assistant mostra come una luce.
    if (kind.anyName) return (names + id).any(Words::opens)
    val all = names + facts.rooms(raw.id)
    return Words.dangerousId(raw.id) || all.any(Words::dangerous) || kind == Kind.BLIND && (all + id).any(Words::shop)
}

/**
 * Le cose da dare a myGlass: prima quelle che si comandano, poi quelle che vogliono il secondo interruttore, poi il resto,
 * per nome. La copia ne tiene [ROWS]; quante sono in tutto lo dice la misura della lista.
 */
fun listing(states: Collection<Raw>, facts: Facts, at: Long): List<Thing> {
    val classes = states.associate { it.id to it.deviceClass }
    val openers = facts.openers(classes::get)
    return states.mapNotNull { thingOf(it, facts, openers, at) }
        .sortedWith(compareBy({ rank(it) }, { it.title.lowercase() }, { it.id }))
}

private fun rank(thing: Thing): Int = when {
    thing.allowed(more = false) -> 0
    thing.allowed(more = true) -> 1
    else -> 2
}
