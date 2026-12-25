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
 * Una parola nuova si scrive qui sotto com'è (accenti e maiuscole li toglie [plain], a lei e ai nomi), e un nome che ce
 * l'ha in `src/test/resources/door/dangerous.txt`.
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
        // Si cercano in una riga " parola parola ": lo spazio dice dove una parola comincia e dove finisce.
        private val pieces = list(inside) + list(start).map { " $it" } + list(end).map { "$it " } +
            list(whole).map { " $it " } + list(phrases, ',').map { " $it " }
        private val unless = unless?.let(::Regex)

        private fun list(text: String, vararg by: Char = charArrayOf(' ', '\n')) =
            text.split(*by).map { plain(it).trim() }.filter { it.isNotEmpty() }

        fun hit(line: String): Boolean = pieces.any(line::contains) &&
            (unless == null || line.split(' ').any { word -> pieces.any(" $word "::contains) && !unless.containsMatchIn(word) })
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
        // Parole che più lingue hanno uguali, o quasi. "Bypass" ed esclusione tolgono una zona all'allarme.
        Roots(
            inside = """bascul citof garag garaz garaj parkin badge perimet pedestr vigilan surveil blindat blindad
                bypass exclus tamper guardia tornell torniquet tourniquet electroiman electroaimant eletroima
                elektromagnet cochere""",
            whole = "acces access accesso accessi acceso accesos acesso acessos armar armado armados arme",
        ),
        // Italiano. "Serranda" è anche una tapparella, ma più spesso è quella di un garage o di un negozio.
        Roots(
            inside = """porta sportell blocc chiav lucchett catenacc elettropiston sbarr serrand serrat serrament
                elettroserr saracinesc sezional scorrevol rimess carrai carrabil pedonal botol gattaiol manigli scrocc
                apert furto furti intrus inseriment disinser disarm esclus esclud inibi manomiss sicurezz sorvegli
                volumetric nebbiogen antincend rapin scasso effraz soccors panic interfon dissuasor parchegg postegg
                recint recinzion cassafort casseforti""",
            start = "riapr",
            whole = """apre apro uscio tiro ladro ladri canc gar serr arma armato armata armati armate varco varchi
                anta ante battente battenti cler bandone bandoni elettromagnete elettromagneti""",
            phrases = """incontro elettrico, posto auto, posti auto, ingresso auto, entrata auto, uscita auto,
                posto esterno, passo passo""",
        ),
        // Inglese.
        Roots(
            inside = """latch barrier bollard turnstil buzzer burglar intrud securit keyless keypad keybox keyfob
                entryphone carport driveway fence robber trespass""",
            start = "open hatch",
            whole = """bolt unbolt strike vault safe secure arm armed arming unarm sos key keys fob handle mortice
                mortise wicket release buzz guard sounder horn klaxon duress sentry sliding sectional""",
            phrases = """card reader, entry system, entry phone, video entry, exit button, to exit, let in, let me in,
                hold up, break in, car park, cat flap, dog flap, pet flap""",
        ),
        Roots(inside = "gate", unless = "(le|ne|pie|pa|vi|ti|gre)gate"),
        Roots(inside = "lock", unless = "[bcf]lock|^glock"),
        Roots(inside = "door", unless = "(in|out)door"),
        // Tedesco. Le porte si riconoscono anche dalla ü, che plain() toglie: vedi umlaut. "Summer" è il cicalino che
        // apre il portone; l'estate degli inglesi ha quasi sempre un'altra parola accanto, e sta in harmless.
        Roots(
            inside = """offn oeffn aufmach riegel sperr aufschliess abschliess zuschliess verschliess schliessanl
                schliesssyst schliesszyl zylinder schlussel schluessel schnapper entsicher freigab scharf einbruch
                einbrech diebstahl wachmann uberfall ueberfall meldeanlag wachter waechter uberwach ueberwach notruf
                sprechanlag sprechstell sprechstation gegensprech pfort gatter rollgitter schlagbaum einfahrt zufahrt
                ausfahrt zutritt zugang einlass eingangskontroll notausgang fluchtweg drehkreuz sicherheit panik
                tresor parkplatz parkhaus parkdeck stellplatz zaun schliessbl dachluk bodenluk kellerluk katzenklapp
                hundeklapp druecker tuer torantrieb torsteuer tormotor torschalt torrelais torimpuls tortast
                torkontakt torfunk turantrieb tursteuer turmotor turschalt turrelais turkontakt tursumm turtast
                turdruck turklink turklingel""",
            start = "schranke",
            end = "schranke",
            whole = "tore toren offen summer hupe poller gitter bolzen schleuse",
        ),
        // Tutto quello che comincia per "tor" o "tur" è di una porta, tranne quello che nelle nove lingue è altro: torre,
        // torretta, torta, torcia, tornare, toro, tormenta; turbo, turno, "turn", "Turm".
        Roots(
            start = "tor",
            unless = "^tor(r(?!el|ech)|t(?!ast|aut|ur|oe?f)|c(?!ode|ont)|n(?!el|iq)|o|i(?!mp)|s(?!pr|t|e[ni]|ch)" +
                "|p(?!f|or)|m(?!ot|it|el|ag)|f$|fm|b[aio]|a(c|h?$)|e(ro|$)|q|u(?!b)|v|x|y|$)",
        ),
        Roots(
            start = "tur",
            unless = "^tur(b(?!e[lr])|m(?!ot|ag|el)|n(?!iq|st)|k(?!ont|lin|am)|c(?!ode)|f$|g(?!r|on|lo)|a$|e|i|o(?!f)" +
                "|q|t(?!a)|v[ao]|$)",
        ),
        Roots(
            end = "tor",
            unless = "([aiou]|[aeiou][ckp]|[aeio]s|^men|ven|^kon|^[ck]an|consul|nver|proprie" +
                "|proje|dete|dire|cole|refle|corre|prote|cone|inje|sele|exaus|^se)tor$",
        ),
        Roots(end = "tur", unless = "(a|[aeiou]k|[iu]nk|ul|x|fu|(?<![rt])agen|ven|abi|arti|^kon)tur$"),
        // Francese.
        Roots(
            inside = """visiophon videophon digicod vigik gache loquet verou serur inhib cadenas bloqu debloc paniq
                armement desarm antivol effract cambriol entrouvr reouvr coulissant vantail vantaux cloture pieton
                stationnem voleur gardien""",
            start = "ouvr ouver rouvr",
            whole = """grille grilles trappe trappes cle cles clef clefs armer armez armee battant battants ventouse
                ventouses clenche targette cremone barillet cylindre herse visio coffre avertisseur chatiere boxe
                boxes barreaux""",
            phrases = """rideau metal, rideau metallique, rideau de fer, bouton de sortie, issue de secours,
                platine de rue, borne escamotable""",
        ),
        // Spagnolo. "Cancela", che è un cancello anche in portoghese, porta con sé l'inglese "cancel".
        Roots(
            inside = """cancel cancill verja videoport telefonill cerroj cerrad cerraj candad pestill destrab puerte
                puerti abrir abiert barrera talanquer tranquer trampill aparc estacionam peaton antirrob ladron
                segurid""",
            start = "abri reabr llave",
            whole = """abre abra abren abran abro reja rejas valla vallas vallado postigo postigos traba trabas trabar
                trabado bombin pasador pasadores batiente batientes corredera correderas hoja hojas molinete pluma
                bocina vigia chapa chapas contrachapa cantonera aldaba picaporte seguro seguros""",
            phrases = """anular zona, omitir zona, cierre metalico, cierre centralizado, cortina metalica,
                persiana metalica, caja fuerte, cajas fuertes, vado permanente, cerca electrica""",
        ),
        // Portoghese.
        Roots(
            inside = """tranca trinco ferrolh cadead destrav travament abert barreir catraca alcapao seguranc arromb
                invasao ladrao ladroes macanet""",
            start = "chave",
            whole = """trava travas travar travado tranque tranques fecho cofre cofres grade grades roubo roubos
                buzina puxador contratesta estacionar""",
            phrases = "cerca eletrica, testa eletrica",
        ),
        // Greco. "Παράθυρο", la finestra, ha dentro la porta ma non comincia così.
        Roots(
            inside = """καγκελ γκαρα κλειδ κλειθρ λουκετ συρτη μανταλ πομολ χερουλ συναγερμ αλαρμ αντικλεπτ ασφαλ οπλι
                σειρην θυροτηλ εξωθυρ αυλοθυρ ενδοεπικοινων ενδοσυνενν μπουτονιερ διαρρηξ παραβιασ κλοπ κλεφτ ληστ
                φυλαξ φυλακ φρουρ πανικ ανοιγ ανοιξ συρομεν μονοφυλλ διφυλλ φραχτ φρακτ περιφραξ κιγκλιδ καταπακτ
                προσβασ τουρνικε παρκιν σταθμευ παρακαμψ ηλεκτρομαγν χρηματοκιβ""",
            start = "πυλ θυρ ανοι αμπαρ",
            whole = "μπαρα μπαρες κυπρι κορνα πεζων",
            phrases = "ρολο μαγαζιου, μπουτον εξοδου",
        ),
        Roots(inside = "πορτ", unless = "πορτ(ατιφ|οκαλ|ρετ)"),
        // Russo. "Выключатель", l'interruttore, ha dentro la chiave ma non comincia così.
        Roots(
            inside = """калит шлагбаум гараж замок замк замоч засов защелк щеколд задвижк шпингалет запор запер запир
                доводчик двер подъезд въезд выезд заезд парковк парковочн паркинг стоянк доступ сигнализ сигналк
                тревог тревож безопасн аларм антивор пожарн сирен домофон переговорн интерком откр отвор затвор
                разблок блокиров отпер отпир отомкн распахн впуст паник взлом вторжен грабеж грабит сторож турникет
                секционн откатн распашн створк решетк сейф""",
            start = "ключ оград",
            whole = """люк люка люки входная проходная забор забора скуд обход пропуск снятие постановка электромагнит
                электромагниты ревун вор воры кража бокс боксы""",
            phrases = "панель вызова, вызывная панель",
        ),
        Roots(inside = "ворот", unless = "(по|раз|за|пере|вы|круго)ворот"),
        Roots(inside = "охран", unless = "сохран"),
        // Cinese, semplificato e tradizionale: non ha spazi, e vale sempre "dentro".
        Roots(
            inside = """门 門 闸 閘 闩 閂 车库 車庫 车房 車房 地库 地庫 停车 停車 车位 車位 锁 鎖 钥匙 鑰匙 警 旁路
                防区 防區 防护 防護 安防 布防 设防 設防 撤防 解除 安保 保安 保全 安全 保险柜 保險櫃 保险箱 保險箱 入侵 闯入 闖入 汽笛
                鸣笛 鳴笛 蜂鸣 蜂鳴 对讲 對講 可视 可視 呼叫 楼宇 樓宇 紧急 緊急 应急 應急 求助 求救 栏 欄 路障 把手 插销
                插銷 盗 盜 贼 賊 偷 抢劫 搶劫 守卫 守衛 看守 逃生 车棚 車棚 泊车 泊車 升降杆 升降桿 升降桩 升降樁 升降柱 抬杆
                抬桿 落杆 落桿 挡车 擋車 车挡 車擋 地桩 地樁 入口 出口 出入 通行 放行 刷卡 打开 打開 开启 開啟 開啓""",
            whole = "开 開",
        ),
        // Chi fa solo motori per cancelli, serrature, citofoni o allarmi.
        Roots(
            inside = """nuki tedee danalock loqed ultraloq simonsvoss dormakaba schlage kwikset igloohome faac hormann
                hoermann remootio chamberlain liftmaster marantec novoferm bisecur homelink telcoma fadini ratgdo
                comelit urmet fermax akuvox siedle elvox tegui golmar aiphone intratone videx verisure konnected
                envisalink visonic jablotron texecom lupusec secvest telenot daitem diagral prosegur combivox""",
            whole = """yale abus sesame cisa iseo dierre mottura came bft ditec beninca cardin gdo myq tailwind elkron
                bentel inim risco paradox satel ajax dsc""",
            phrases = "aladdin connect",
        ),
    )

    /** Come Home Assistant scrive in un entity_id le parole greche, russe e cinesi, che lì sono in lettere latine. */
    private val inIds = listOf(
        Roots(
            inside = """gkara kleida kleido kleithr louket sunagerm synagerm asphal asfal oplis seiren seirin exothur
                exothyr aulothur avlothyr kagkel endoepik mpoutonier anoig anoix suromen monophull diphull phrakht
                phrakt periphrax kigklid katapakt prosbas tournike stathmeu parakamps klepht phulax phulak phrour
                kheroul khrematokib""",
            start = "pule pyli thura thyra thuro thyro surte klop",
            whole = "mpara kupri korna pezon pomolo",
            phrases = "rolo magaziou, mpouton exodou",
        ),
        Roots(
            inside = """kalitk shlagbaum garazh zamok zamk zamoch zasov zashchel shchekold zadvizh shpingalet zapor
                zaper dver podezd vyezd zaezd parkovk stoiank dostup signaliz signalk trevog trevozh bezopasn antivor
                pozharn domofon peregovorn interkom grabezh storozh zapir dovodchik parkovochn otkry otkro otvor
                zatvor razblok blokirov otper otomkn raspakhn vpust vzlom vtorzh turniket sektsion otkatn raspashn
                stvork reshetk seif""",
            start = "kliuch vezd ograd",
            whole = """liuk vkhodnaia prokhodnaia zabor skud obkhod propusk sniatie postanovka elektromagnit revun vor
                krazha boks""",
            phrases = "panel vyzova, vyzyvnaia panel",
        ),
        Roots(inside = "vorot", unless = "(po|raz|za|pere|vy|krugo)vorot"),
        Roots(inside = "okhran", unless = "sokhran"),
        Roots(
            whole = "men suo zha",
            phrases = """che ku, che fang, di ku, ting che, che wei, jing bao, bao jing, fang dao, an fang, bu fang,
                she fang, fang qu, fang hu, jie chu, bao an, an quan, bao xian ju, bao xian gui, bao xian xiang,
                dui jiang, ke shi, hu jiao, lou yu, pang lu, feng ming, jin ji, ying ji, qiu zhu, qiu jiu, lan gan,
                zha lan, wei lan, tai gan, luo gan, dang che, che dang, di zhuang, ru kou, chu kou, chu ru, tong xing,
                fang xing, shua qia, shua ka, yao chi, xiao tou, dao qie, qiang jie, shou wei, kan shou,
                sheng jiang gan, sheng jiang zhuang, sheng jiang zhu, lu zhang, hu lan, tie lan, ba shou, cha xiao,
                tao sheng, che peng, bo che, da kai, kai qi""",
        ),
    )

    /** Hanno una parola pericolosa e sono una finestra, un tostapane, l'estate, una marca: si tolgono prima di guardare. */
    private val harmless = Regex(
        "portafinestr|porta finestr|grille[ -]pain|open ?(therm|wrt|hab|hasp|weather)|access[ -]?points?" +
            "|точк[аеиу] доступа|tochka dostupa|key ?lights?" +
            "|summer (mode|time|day|night|evening|party|holidays?|vacation|schedule|season|house|kitchen)" +
            "|(tend[ae]|persian[ae]|volets?) (scorrevol[ei]|battent[ei]|battants?|coulissants?|correderas?)",
    )

    /** Il nome di una cosa, di un dispositivo o di una stanza ha una parola pericolosa. */
    fun dangerous(text: String?): Boolean = text != null && look(text, roots)

    /** Lo stesso per un entity_id, che ha le parole attaccate: "switch.rele_cancello". */
    fun dangerousId(id: String): Boolean = look(id.replace('_', ' ').replace('.', ' '), roots + inIds)

    private fun look(text: String, roots: List<Roots>): Boolean {
        if (umlaut.containsMatchIn(Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT))) return true
        // Anche come le scrive chi attacca le parole: "BoxAuto", "TorLinks".
        return setOf(text, text.replace(hump, " ")).any { form ->
            val line = " ${plain(form).replace(harmless, " ").replace(notLetters, " ").trim()} "
            roots.any { it.hit(line) }
        }
    }

    /**
     * Con la sua ü "Tür" è una porta in ogni parola ("Kellertür", "Türsummer"), ma il turchese no; "Drücker" è il tasto
     * che apre, e senza è una stampante.
     */
    private val umlaut = Regex("tür(?!k(is|ei|isch))|drücker")

    /** Tutto minuscolo e senza accenti: ü è u, ß è ss, ё è е. */
    private fun plain(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKD).lowercase(Locale.ROOT).replace(marks, "")
            .replace("ß", "ss").replace("œ", "oe").replace("æ", "ae").replace('ς', 'σ').replace('ø', 'o').replace('ı', 'i')
}
