package it.plancia.ha.door

import java.text.Normalizer
import java.util.Locale

/**
 * Le parole pericolose: un cancello, un garage, una serratura, una porta, un allarme, una sirena, un citofono, qualcosa
 * che si sblocca o si apre. Una presa, un pulsante o una tapparella che ne ha una nel nome, nel dispositivo, nella
 * stanza o nell'id non si comanda da myGlass: un relè che si chiama "Cancello" apre il cancello, qualunque cosa ne dica
 * Home Assistant.
 *
 * **Nel dubbio una parola è pericolosa**: un falso allarme costa un tasto in meno, un buco costa un cancello aperto.
 * Una parola nuova si scrive qui sotto com'è: accenti e maiuscole li toglie [plain], a lei e ai nomi.
 */
object Words {

    // Gli accenti, che la normalizzazione stacca dalle lettere, e i segni che non si vedono.
    private val marks = Regex("""[\p{M}\p{Cf}]""")
    private val notLetters = Regex("""[^\p{L}]+""")
    private val hump = Regex("""(?<=\p{Ll})(?=\p{Lu})""")

    /**
     * Pezzi di parola che contano dentro una parola, al suo inizio, alla sua fine, o da soli. In [phrases] più parole
     * di seguito, separate da una virgola. [unless]: la parola ha uno di quei pezzi, ma è un'altra cosa.
     */
    private class Roots(
        inside: String = "",
        start: String = "",
        end: String = "",
        whole: String = "",
        phrases: String = "",
        unless: String? = null,
    ) {
        private val inside = list(inside)
        private val start = list(start)
        private val end = list(end)
        private val whole = list(whole).toSet()
        private val phrases = phrases.split(',').filter { it.isNotBlank() }.map { " ${plain(it).trim()} " }
        private val unless = unless?.let(::Regex)

        private fun list(text: String) = text.split(' ', '\n').filter { it.isNotBlank() }.map(::plain)

        fun hit(words: List<String>): Boolean = words.any(::hit) || phrases.isNotEmpty() && hitPhrase(words)

        private fun hit(word: String): Boolean =
            (word in whole || inside.any(word::contains) || start.any(word::startsWith) || end.any(word::endsWith)) &&
                unless?.containsMatchIn(word) != true

        private fun hitPhrase(words: List<String>): Boolean {
            val line = words.joinToString(" ", " ", " ")
            return phrases.any(line::contains)
        }
    }

    /** Il minimo, scritto nel compito: da qui non si toglie niente, e non ci sono eccezioni. */
    private val least = Roots(
        inside = """cancell garage serratur basculant allarm antifurt siren citofon sblocc apriport portone portoncin
            alarm unlock doorlock smartlock padlock deadbolt intercom garagentor hoftor gartentor rolltor haustur haustuer
            turoffner tueroeffner schloss portail serrur verrou interphon cerradur cochera puerta fechadur portao""",
        start = "port apri gate door lock",
        whole = "box tor tur tuer",
    )

    private val roots = listOf(
        least,
        // Italiano. "Serranda" è anche una tapparella, ma più spesso è quella di un garage o di un negozio.
        Roots(
            inside = """porta sportell blocc chiav lucchett catenacc elettropiston sbarr serrand saracinesc sezional rimess
                carrai carrabil pedonal botol apert furto furti intrus disinser disarm sicurezz panic interfon""",
            start = "riapr",
            whole = "apre uscio scrocco canc serr arma armato armata armati armate",
            phrases = "incontro elettrico",
        ),
        // Inglese.
        Roots(
            inside = """latch barrier bollard turnstil buzzer burglar intrud securit keyless keypad entryphone carport
                driveway""",
            start = "open hatch",
            whole = "bolt unbolt strike vault safe secure arm armed arming unarm sos",
        ),
        Roots(inside = "gate", unless = "(le|ne|pie|pa|vi|ti|gre)gate"),
        Roots(inside = "lock", unless = "[bcf]lock|^glock"),
        Roots(inside = "door", unless = "(in|out)door"),
        // Tedesco. Le porte si riconoscono anche dalla ü, che plain() toglie: vedi umlaut().
        Roots(
            inside = """offn oeffn riegel sperr aufschliess abschliess schliessanl schliesszyl schlussel schluessel scharf
                einbruch sprechanlag sprechstell sprechstation pfort gatter rollgitter einfahrt zufahrt zutritt sicherheit
                panik tresor torantrieb torsteuer tormotor torschalt torrelais torimpuls tortast torkontakt torfunk
                turantrieb tursteuer turmotor turschalt turrelais turkontakt tursumm turtast turdruck turklink turklingel
                tuer""",
            start = "schranke",
            whole = "tore toren",
        ),
        Roots(
            end = "tor",
            unless = "([aiou]|[aeiou][ckp]|[aeio]s|^men|ven|^kon|^[ck]an|consul|nver|proprie" +
                "|proje|dete|dire|cole|refle|corre|prote|cone|inje|sele|^se)tor$",
        ),
        Roots(end = "tur", unless = "(a|[aeiou]k|[iu]nk|ul|x|fu|(?<![rt])agen|ven|abi|arti|^kon)tur$"),
        // Francese.
        Roots(
            inside = """visiophon videophon digicod gache loquet cadenas bloqu debloc tourniquet paniq desarm antivol
                effract cambriol""",
            start = "ouvr ouver",
            whole = "grille grilles trappe trappes",
            phrases = "rideau metallique, rideau de fer",
        ),
        // Spagnolo. "Cancela", che è un cancello anche in portoghese, porta con sé l'inglese "cancel".
        Roots(
            inside = """cancel garaj verja videoport telefonill cerroj candad pestill abiert barrera talanquer tranquer
                antirrob segurid""",
            start = "abri llave",
            whole = "abre abra abren abran abro reja rejas",
            phrases = "cierre metalico, cierre centralizado",
        ),
        // Portoghese.
        Roots(
            inside = "tranca trinco ferrolh cadead destrav abert barreir seguranc arromb",
            start = "chave",
            whole = "trava travas travar travado fecho",
        ),
        // Greco. "Παράθυρο", la finestra, ha dentro la porta ma non comincia così.
        Roots(
            inside = """καγκελ γκαραζ κλειδ λουκετ συρτη μανταλ συναγερμ αλαρμ αντικλεπτ ασφαλ οπλι σειρην θυροτηλ εξωθυρ
                αυλοθυρ ενδοεπικοινων ενδοσυνενν διαρρηξ παραβιασ πανικ""",
            start = "πυλ θυρ ανοι αμπαρ",
            whole = "μπαρα μπαρες",
        ),
        Roots(inside = "πορτ", unless = "πορτ(ατιφ|οκαλ|ρετ)"),
        // Russo. "Выключатель", l'interruttore, ha dentro la chiave ma non comincia così.
        Roots(
            inside = """калит шлагбаум гараж замок замк засов защелк щеколд задвижк запор запер двер подъезд въезд сигнализ
                тревог безопасн аларм антивор сирен домофон переговорн интерком откр разблок блокиров отпер отпир впуст
                паник взлом вторжен турникет секционн сейф""",
            start = "ключ",
            whole = "люк люка люки",
        ),
        Roots(inside = "ворот", unless = "(по|раз|за|пере|вы|круго)ворот"),
        Roots(inside = "охран", unless = "сохран"),
        // Cinese, semplificato e tradizionale: non ha spazi, e vale sempre "dentro".
        Roots(
            inside = """门 門 闸 閘 闩 閂 车库 車庫 车房 車房 锁 鎖 钥匙 鑰匙 警 防盗 防盜 安防 布防 撤防 安保 保安 保全 安全
                入侵 闯入 闖入 汽笛 鸣笛 鳴笛 蜂鸣 蜂鳴 对讲 對講 紧急 緊急 栏杆 欄杆 栅栏 柵欄 打开 打開""",
        ),
        // Chi fa solo motori per cancelli, serrature, citofoni o allarmi.
        Roots(
            inside = """nuki tedee danalock loqed faac hormann hoermann remootio chamberlain liftmaster marantec comelit urmet
                fermax akuvox siedle elvox tegui golmar aiphone verisure""",
        ),
    )

    /** Come Home Assistant scrive in un entity_id le parole greche, russe e cinesi, che lì sono in lettere latine. */
    private val inIds = listOf(
        Roots(
            inside = """gkaraz kleida kleido louket sunagerm synagerm asphal asfal oplis seiren seirin thurotel thyrotel kagkel
                endoepik""",
            start = "pule pyli thura thyra anoig anoix surte",
            whole = "mpara",
        ),
        Roots(
            inside = """kalitk shlagbaum garazh zamok zamk zasov zashchel shchekold zadvizh zapor zaper dver podezd signaliz
                trevog bezopasn antivor domofon peregovorn otkry otkro razblok blokirov otper seif""",
            start = "kliuch vezd",
            whole = "liuk",
        ),
        Roots(inside = "vorot", unless = "(po|raz|za|pere|vy|krugo)vorot"),
        Roots(inside = "okhran", unless = "sokhran"),
        Roots(
            whole = "men suo zha",
            phrases = """che ku, che fang, jing bao, bao jing, fang dao, an fang, bu fang, bao an, an quan, dui jiang,
                feng ming, jin ji, lan gan, yao chi, da kai""",
        ),
    )

    /** Hanno una parola pericolosa e sono una finestra, un tostapane o una marca: si tolgono prima di guardare. */
    private val harmless = Regex("portafinestr|porta finestr|grille[ -]pain|open ?(therm|wrt|hab|weather)")

    /** Il nome di una cosa, di un dispositivo o di una stanza ha una parola pericolosa. */
    fun dangerous(text: String?): Boolean = text != null && look(text, roots)

    /** Lo stesso per un entity_id, che ha le parole attaccate: "switch.rele_cancello". */
    fun dangerousId(id: String): Boolean = look(id.replace('_', ' ').replace('.', ' '), roots + inIds)

    private fun look(text: String, roots: List<Roots>): Boolean {
        if (umlaut(text)) return true
        // Anche come le scrive chi attacca le parole: "BoxAuto", "TorLinks".
        return setOf(text, text.replace(hump, " ")).any { form ->
            val words = plain(form).replace(harmless, " ").split(notLetters).filter { it.isNotEmpty() }
            roots.any { it.hit(words) }
        }
    }

    /** "Tür" con la sua ü è una porta in ogni parola: "Kellertür", "Türsummer". */
    private fun umlaut(text: String): Boolean =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT).contains("tür")

    /** Tutto minuscolo e senza accenti: ü è u, ß è ss, ё è е. */
    private fun plain(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKD).lowercase(Locale.ROOT).replace(marks, "")
            .replace("ß", "ss").replace("œ", "oe").replace("æ", "ae").replace('ς', 'σ').replace('ø', 'o').replace('ı', 'i')
}
