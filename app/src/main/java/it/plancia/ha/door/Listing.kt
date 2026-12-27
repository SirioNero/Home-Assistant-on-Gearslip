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
    /** Hanno meno di [age], e sanno di tutte queste cose. */
    fun cover(ids: Collection<String>, now: Long, age: Long = HOUR): Boolean =
        now - at in 0 until age && ids.all { it in entries || it in loose }

    /** Il dispositivo di una cosa e quelli di cui fa parte, dal più vicino. */
    fun line(id: String): List<Device> = chain(entries[id]?.device).mapNotNull(devices::get)

    /** Il dispositivo intero, con tutte le sue parti: null per una cosa che non ne ha. */
    fun whole(id: String): String? = chain(entries[id]?.device).lastOrNull()

    private fun chain(device: String?): List<String> = generateSequence(device) { devices[it]?.parent }.take(DEEP).toList()

    /** La stanza della cosa, o quella del suo dispositivo. */
    fun room(id: String): String? = rooms(id).firstOrNull()

    /** L'area di Home Assistant di quella stanza: il suo nome lo dà [room]. */
    fun area(id: String): String? = areasOf(id).firstOrNull()

    fun rooms(id: String): List<String> = areasOf(id).mapNotNull(areas::get).distinct()

    private fun areasOf(id: String): List<String> =
        (listOf(entries[id]?.area) + line(id).map { it.area }).filterNotNull().filter(areas::containsKey)

    /**
     * I dispositivi che aprono: hanno una serratura, un allarme o una cover che non è una tenda o una tapparella. Lì non
     * si comanda niente, nemmeno la luce. [classOf] dice la classe di una cover, null se non si sa.
     */
    fun openers(classOf: (String) -> String?): Set<String> =
        entries.keys.filter { opener(it, classOf(it)) }.mapNotNullTo(HashSet(), ::whole)

    /** Le cover dello stesso dispositivo di una cosa: per sapere se apre bisogna leggerne la classe. */
    fun coversBeside(id: String): List<String> {
        val whole = whole(id) ?: return emptyList()
        return entries.keys.filter { it != id && it.startsWith("cover.") && whole(it) == whole }
    }

    companion object {
        const val MINUTE = 60 * 1000L
        const val HOUR = 60 * MINUTE
        private const val DEEP = 5
    }
}

/** Una serratura, un allarme, una cover che non è una tenda o una tapparella, anche solo perché non dice cos'è. */
private fun opener(id: String, deviceClass: String?): Boolean = when (val domain = id.substringBefore('.')) {
    "lock", "alarm_control_panel" -> true
    "cover" -> kindOf(domain, deviceClass) != Kind.BLIND
    else -> false
}

/** La cosa [id] e tutto quello di cui è fatta, anche un gruppo dentro un altro. [parts] dice le parti di una. */
fun everyPart(id: String, parts: (String) -> List<String>): Set<String> {
    val all = linkedSetOf(id)
    val next = ArrayDeque(all)
    while (next.isNotEmpty()) next += parts(next.removeFirst()).filter(all::add)
    return all
}

/**
 * Una cosa dell'elenco. [offer] è il verbo che avrebbe adesso, prima di guardare gli interruttori e [guarded]: ha una
 * parola pericolosa, è di un dispositivo che apre, o è un gruppo che ha dentro una cosa così. [room] è l'area di Home
 * Assistant dove sta, il cui nome è [place]; [level], quanto è su una luce o un lettore che hanno una barra; [detail], cosa
 * suona un lettore; [since], da quando una persona è dov'è.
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
    val room: String? = null,
    val level: Int? = null,
    val detail: String? = null,
    val since: Long? = null,
) {
    /** myGlass può comandarla, con questi interruttori. */
    fun allowed(more: Boolean): Boolean = kind.verbs.isNotEmpty() && !guarded && (more || !kind.more)

    fun verb(more: Boolean): Verb? = offer?.takeIf { allowed(more) }

    /** La sua barra, con questi interruttori: null se non ne ha una. */
    fun level(more: Boolean): Int? = level?.takeIf { allowed(more) }

    /** Una cosa che si comanderebbe, e da myGlass no, lo dice al posto delle parole di Home Assistant. */
    fun value(notFromHere: String): String? = if (guarded && kind.verbs.isNotEmpty()) notFromHere else now.value
}

/** La riga di una cosa appena letta; null se non va nell'elenco. [around]: quello che si è letto insieme a lei. */
fun thingOf(raw: Raw, facts: Facts, around: Around, at: Long): Thing? {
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
        guarded = around.beside(raw.id) || kind.verbs.isNotEmpty() && around.opens(raw.id),
        at = at,
        // Una persona non è in una stanza come una lampada: dov'è lo dice il suo stato.
        room = facts.area(raw.id)?.takeIf { place != null && it.length <= ID && kind != Kind.PERSON },
        level = levelOf(kind, raw),
        detail = detailOf(kind, raw),
        since = raw.changed?.takeIf { kind == Kind.PERSON && it > 0 },
    )
}

/** Le cose lette insieme: [raw] le dà per id. Una può aprire anche per quello che ha accanto, o di cui è fatta. */
class Around(private val facts: Facts, private val raw: (String) -> Raw?) {
    private val openers = facts.openers { raw(it)?.deviceClass }
    private val judged = HashMap<String, Boolean>()

    /** È di un dispositivo che apre. */
    fun beside(id: String): Boolean = facts.whole(id)?.let(openers::contains) == true

    /** Chi comanda un gruppo, o una scena, comanda tutto quello che ha dentro: basta che ne apra una. */
    fun opens(id: String): Boolean = everyPart(id) { raw(it)?.parts.orEmpty() }.any { judged.getOrPut(it) { alone(it) } }

    private fun alone(id: String): Boolean {
        val it = raw(id) ?: Raw(id, "unknown")
        // Un "group" di quelli vecchi può avere dentro di tutto, e da qui non si vede.
        return it.domain == "group" || opener(id, it.deviceClass) || beside(id) || dangerous(it, facts)
    }
}

private fun dangerous(raw: Raw, facts: Facts): Boolean {
    val kind = kindOf(raw.domain, raw.deviceClass)
    val id = raw.id.substringAfter('.').replace('_', ' ')
    val names = listOf(raw.name) + facts.line(raw.id).flatMap { it.names }
    // La luce del garage è una luce. Una che dice di aprirlo, o di essere il suo relè, è un relè mostrato come una luce.
    if (kind?.anyName == true) return (names + id).any(Words::opens) || Words.moves(raw.name ?: id, names + id)
    val all = names + facts.rooms(raw.id)
    // La tapparella di un negozio è da dove si entra, anche se a muoverla è un relè o una scena.
    val shutter = kind == Kind.BLIND || (names + id).any(Words::blind)
    return Words.dangerousId(raw.id) || all.any(Words::dangerous) || shutter && (all + id).any(Words::shop)
}

/**
 * Le cose da dare a myGlass: prima quelle che si comandano, poi quelle che vogliono il secondo interruttore, poi il resto,
 * per nome. La copia ne tiene [ROWS]; quante sono in tutto lo dice la misura della lista.
 */
fun listing(states: Collection<Raw>, facts: Facts, at: Long): List<Thing> {
    val around = Around(facts, states.associateBy { it.id }::get)
    return states.mapNotNull { thingOf(it, facts, around, at) }
        .sortedWith(compareBy({ rank(it) }, { it.title.lowercase() }, { it.id }))
}

private fun rank(thing: Thing): Int = when {
    thing.allowed(more = false) -> 0
    thing.allowed(more = true) -> 1
    else -> 2
}
