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
    private val part = Regex("""\(([^)]*)\)(\??)|(.)(\??)""")

    /** Tutti i modi di scrivere "gara(zh|j)a?": tra parentesi quelli di una lettera, "?" vuol dire anche senza. */
    private fun ways(text: String): List<String> = part.findAll(text).fold(listOf("")) { done, it ->
        val (group, _, letter) = it.destructured
        val ways = if (letter.isEmpty()) group.split('|') else listOf(letter)
        done.flatMap { start -> (if (it.value.endsWith('?')) ways + "" else ways).map { start + it } }
    }

    /**
     * Pezzi di parola che contano dentro una parola, al suo inizio, alla sua fine, o da soli. In [phrases] più parole
     * di seguito, separate da una virgola. Si scrivono come dice [ways].
     *
     * [except]: le parole che hanno uno di quei pezzi e sono un'altra cosa, **intere e scritte una per una**. Mai per
     * lettere ("quello che finisce per -otor è un motore"): "Elektrotor" finisce come "Rotor", "Clublock" come "Block", e
     * aprono. [tails]: parole lunghe con cui il tedesco ne chiude altre ("Badventilator"); qui va solo una parola con cui
     * non può finire il nome di un cancello, perché quello che resta togliendo "tor" o "tur" non è la fine di niente.
     */
    private class Roots(
        inside: String = "",
        start: String = "",
        end: String = "",
        whole: String = "",
        phrases: String = "",
        except: String = "",
        tails: String = "",
    ) {
        // Si cercano in una riga " parola parola ": lo spazio dice dove una parola comincia e dove finisce.
        val pieces = list(inside) + list(start).map { " $it" } + list(end).map { "$it " } +
            list(whole).map { " $it " } + list(phrases, ',').map { " $it " }
        private val except = list(except).toSet()
        private val tails = list(tails)

        /** Quelli che valgono ovunque e sempre. */
        val anywhere = if (this.except.isEmpty()) list(inside) else emptyList()

        private fun list(text: String, vararg by: Char = charArrayOf(' ', '\n')) =
            text.split(*by).map { plain(it).trim() }.filter { it.isNotEmpty() }.flatMap(::ways)

        /** Il pezzo trovato in [at] conta: la parola in cui sta non è tra quelle che sono un'altra cosa. */
        fun counts(line: String, at: Int): Boolean {
            if (except.isEmpty()) return true
            val inside = if (line[at] == ' ') at + 1 else at
            val word = line.substring(line.lastIndexOf(' ', inside) + 1, line.indexOf(' ', inside))
            return word !in except && tails.none(word::endsWith)
        }
    }

    /**
     * Cerca tutti i pezzi insieme: sono migliaia, e una casa ha migliaia di nomi. Una riga si legge una volta sola, e in
     * ogni punto si guardano solo i pezzi che cominciano con quelle due lettere.
     */
    private class Search(roots: List<Roots>) {
        private val byHead = roots.flatMap { root -> root.pieces.map { it to root } }.groupBy { (piece) -> piece.take(2) }

        fun hit(line: String): Boolean = line.indices.any { at ->
            starts(line, at, at + 1) || at + 2 <= line.length && starts(line, at, at + 2)
        }

        private fun starts(line: String, at: Int, end: Int): Boolean = byHead[line.substring(at, end)].orEmpty()
            .any { (piece, root) -> line.startsWith(piece, at) && root.counts(line, at) }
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
                elektromagnet cochere biometr autoprotec sprang""",
            whole = """acces access accesso accessi acceso accesos acesso acessos armar armado armados arme sas eclusa
                ecluse eclusas partizion(e|i) partitions? particion(es)? partic(ao|oes) emz bmz bma""",
        ),
        // Un ascensore e un montacarichi portano dentro, e muovono qualcosa di pesante.
        Roots(
            inside = """montacaric montacarg ascensor ascenseur aufzug fahrstuhl ασανσερ ανελκυστηρ лифт 电梯 電梯 货梯
                貨梯
                montascal montavettur hebebuhn hebebuehn doppelparker duplexparker treppenlift autolift parklift
                personenlift lastenlift hublift stairlift salvaescaler αναβατορι подъемник 升降平台 升降平臺
                sollevator sollevaperson servoscal montavivand montacoche dumbwaiter hoist bodentrepp 升降梯""",
            start = "elevador elevator elevatric",
            whole = "lifts?",
            phrases = """monte charges?, monta cargas, monte (voiture|voitures|escalier|escaliers),
                monte plats?, (loft|attic) ladder, echelle (du )?grenier, чердачная лестница""",
        ),
        // Italiano. "Serranda" è anche una tapparella, ma più spesso è quella di un garage o di un negozio.
        Roots(
            inside = """porta sportell blocc chiav lucchett catenacc elettropiston sbarr serrand serrat serrament
                elettroserr saracinesc sezional scorrevol rimess carrai carrabil pedonal botol gattaiol manigli scrocc
                apert furto furti intrus inseriment disinser disarm esclus esclud inibi manomiss sicurezz sorvegli
                volumetric nebbiogen antincend rapin scasso effraz soccors panic interfon dissuasor parchegg postegg
                recint recinzion cassafort casseforti inserisc combinator tacitazion inferriat nottolin boxaut boxmot
                boxgar serracinesc sganci aggression cicalin ronzator fucil
                tastierin taccheggi guardiol""",
            start = "riapr",
            whole = """apre apro uscio tiro ladro ladri canc gar serr arma armato armata armati armate varco varchi
                anta ante battente battenti cler bandone bandoni elettromagnete elettromagneti inserire inserit(o|a|i|e)
                palett(o|i) guarita garitta vado autobox motobox minibox carbox grat(a|e) cilindr(o|i) armi
                impront(a|e) custode armeria bussola""",
            phrases = """incontro elettrico, post(o|i) auto, post(o|i) macchin(a|e), posto moto, uscita auto,
                posto esterno, passo passo, chiusura centralizzata,
                passaggio auto, posto interno, video ingresso, pulsantiera (esterna|ingresso), uscita (di )?emergenza,
                codice (ingresso|accesso), tettoia auto, protezione (casa|totale|parziale), pulsante (di )?emergenza,
                (colonnina|colonnine|palo|pali) (a )?scomparsa, scala retrattile""",
        ),
        // Inglese.
        Roots(
            inside = """latch barrier bollard turnstil buzzer burglar intrud securit keyless keypad keybox keyfob
                entryphone carport carpark driveway fence robber trespass holdup thumbturn mantrap callbox unsecur weapon
                fingerprint passcode strongroom bollard energi(s|z)er garadget panelift""",
            start = "open hatch",
            whole = """bolt unbolt strike vault safe secure arm armed arming unarm sos key keys fob handle mortice
                mortise wicket release buzz guard sounder horn klaxon duress sentry sliding sectional rollup egress
                diall?er secured admit sliders? bifold guns? armou?ry
                exit unset""",
            phrases = """card reader, entry system, entry phone, video entry, exit button, to exit, let in, let me in,
                hold up, break in, car park, cat flap, dog flap, pet flap, roll up, up (and |n )?over, break glass,
                loading bay, let (him|her|them|us|guest|guests) in, bi fold, (fire|emergency|free|request) exit,
                fire panel, (shunt|isolate|omit) zone,
                way (in|out), (left|right) leaf, pin (pad|code), (entry|guest|visitor) code, (rfid|nfc|tag) reader,
                face (id|recognition), visitor mode, let visitors in, loading dock, emergency button,
                (house|home|total|full) protection, fire (shutter|shutters|curtain)""",
        ),
        Roots(
            inside = "gate",
            except = """navigate aggregate delegate investigate mitigate negate propagate collegate scollegate ricollegate
                allegate legate slegate piegate ripiegate spiegate pagate irrigate erogate asciugate allungate prolungate
                navigateur navigateurs""",
        ),
        Roots(
            inside = "lock",
            except = """block blocks blockhaus steckdosenblock schalterblock adblock adblocker clock clocks flock flocke
                flocken schneeflocke schneeflocken glocke glocken glockenspiel weihnachtsglocke weihnachtsglocken""",
        ),
        Roots(inside = "door"),
        // Tedesco. "Summer" è il cicalino che apre il portone; l'estate degli inglesi ha quasi sempre un'altra parola
        // accanto, e sta in harmless.
        Roots(
            inside = """offn oeffn aufmach riegel sperr aufschliess abschliess zuschliess verschliess schliessanl
                schliesssyst schliesszyl zylinder schlussel schluessel schnapper entsicher freigab scharf einbruch
                einbrech diebstahl wachmann uberfall ueberfall meldeanlag wachter waechter uberwach ueberwach notruf
                sprechanlag sprechstell sprechstation gegensprech pfort gatter rollgitter schlagbaum einfahrt zufahrt
                ausfahrt zutritt zugang einlass eingangskontroll notausgang fluchtweg drehkreuz sicherheit panik tresor
                parkplatz parkhaus parkdeck stellplatz zaun schliessbl dachluk bodenluk kellerluk katzenklapp hundeklapp
                druecker torantrieb torsteuer tormotor torschalt torrelais torimpuls tortast torkontakt torfunk turantrieb
                tursteuer turmotor turschalt turrelais turkontakt tursumm turtast turdruck turklink turklingel auffahrt
                scherengitter flugelantrieb fluegelantrieb meldezentral wahlgerat wahlgeraet schleuse fallgitter
                parkbugel parkbuegel stallklapp huhnerklapp huehnerklapp hebeschieb schiebeelement schiebeanlag aufdrueck
                feststell waffen panzerschrank geldschrank meldergrupp meldelin wachschutz objektschutz
                fingerabdruck gesichtserkenn hausschutz vollschutz aussenhaut hullschutz huellschutz parksystem
                paketbox paketkasten paketfach""",
            start = "schranke",
            end = "schranke poller pollern",
            whole = "tore toren turen offen summer hupe gitter bolzen klinken?",
            phrases = "lass mich rein, lass (sie|ihn) rein, komm rein, (linker|rechter) (flugel|fluegel)",
        ),
        // "Tür", che plain() scrive "tuer", è una porta in ogni parola: "Kellertür", "Türsummer".
        Roots(
            inside = "tuer",
            except = """tuerkis tuerkise tuerkises tuerkisfarben tuerkisblau tuerkisgrun tuerkisch tuerkische tuerkischer
                tuerkisches tuerkei tuerkiye tuerme natuerlich natuerliche natuerliches lektuere ouvertuere""",
        ),
        // I cancelli e le porte che si trovano anche in mezzo a una parola, o al plurale: "Schiebetorkamera", "Drehtore".
        Roots(
            inside = """schiebetor sektionaltor flugeltor fluegeltor haupttor nebentor seitentor vordertor hintertor
                drehtor kipptor schwingtor falttor deckentor doppeltor teleskoptor gehtor einfahrtstor eingangstor
                hallentor werkstor industrietor schnelllauftor schnellauftor lamellentor gittertor holztor metalltor
                stahltor eisentor alutor elektrotor automatiktor brandschutztor weidetor stalltor scheunentor schuppentor
                lagertor kellertor parktor zauntor strassentor autotor nordtor sudtor suedtor osttor westtor kellertur
                terrassentur balkontur wohnungstur eingangstur nebentur seitentur vordertur hintertur gartentur hoftur
                schiebetur drehtur falltur glastur gittertur holztur metalltur stahltur brandschutztur fluchttur stalltur
                scheunentur schuppentur verandatur loggiatur saunatur zimmertur schranktur""",
        ),
        // Tutto quello che comincia o finisce per "tor" e "tur" è di una porta, tranne le parole che nelle nove lingue sono
        // altro: torre, torretta, torta, torcia, tornare, toro, tormenta; turbo, turno, "turn", "Turm"; motore, ventilatore.
        Roots(
            start = "tor",
            except = """torre torri torres torreta torretas torretta torrette torrino torrini torrione torreon torta torte
                torten torti tortiera tortiere tortina tortine tortino tortellini tortilla tortillas tortoise tortoises
                tortora tortore tortola tortolas tortue tortues tortuga tortugas torcia torce torch torches torche
                torchere torcheres torchiere torchieres torchlight torna tornade tornado torni torniamo tornare tornato
                tornata tornati torno tornio torneo tornei torneio torneira torneiras toro toros tori torrone torrente
                torrenti torrent torrents torrada torradas torradeira torradeiras torrador tormenta tormentas torpedo
                torque torsher torshera torshery torso torx torus torino toronto torf torsten torben""",
        ),
        Roots(
            start = "tur",
            except = """turbo turbos turbina turbinas turbine turbines turbinen turbolufter turboluefter turbolader
                turbomodus turbomode turca turchese turchesi turchia turchina turchino turco turf turin turismo turista
                turisti turistica turkey turkeys turkis turkise turkisch turkische turkiye turkei turkish turm turme
                turmes turmuhr turmzimmer turmlampe turmlicht turmventilator turn turns turned turning turnon turnoff
                turntable turntables turnen turner turnhalle turnraum turnsaal turnzimmer turngerat turngeraet turnschuhe
                turnstunde turnus turnier turno turni turnos turquesa turquoise turquie turret turrets turtle turtles
                turron turma turmas""",
        ),
        Roots(
            end = "tor",
            except = """motor rotor stator servomotor elektromotor electromotor schrittmotor getriebemotor stellmotor
                gurtmotor pumpenmotor luftermotor lueftermotor rollladenmotor rolladenmotor rollomotor jalousiemotor
                jalousienmotor markisenmotor vorhangmotor gardinenmotor raffstoremotor plisseemotor leinwandmotor
                lamellenmotor screenmotor dieselmotor benzinmotor aktor schaltaktor rollladenaktor rolladenaktor
                jalousieaktor markisenaktor dimmaktor dimmeraktor heizungsaktor heizaktor steckdosenaktor unterputzaktor
                funkaktor lichtaktor multiaktor aktuator actuator reaktor reactor reator tractor trator projetor
                retroprojetor proyector proektor prozhektor detetor sector setor reflector refletor extractor extraktor
                extrator collector colector coletor connector konnektor conector contactor kontaktor contator interruptor
                interrutor disyuntor disjuntor transistor thermistor thyristor varistor resistor capacitor inductor
                induktor convector konvektor elevator escalator receptor rezeptor incubator inkubator refrigerator aerator
                alternator accumulator akkumulator calculator kalkulator indicator indikator simulator emulator operator
                administrator coordinator koordinator navigator decorator dekorator aggregator evaporator separator
                injector injektor ejector ejektor deflector deflektor selector selektor protector protektor illuminator
                oscillator oszillator dehydrator percolator activator irrigator propagator cultivator germinator
                respirator inhalator aspirator circulator chlorinator compactor laminator rotator ignitor inyector gestor
                defibrillator distributor vibrator isolator insulator conductor calefactor extintor exaustor exhaustor
                cobertor transformator stabilisator stabilizator katalysator ionizator ventiliator ventilyator ventiljator
                reguliator regulyator registrator vector vektor factor faktor director direktor inspector inspektor editor
                doctor doktor visitor tutor lektor lector leitor viktor victor hector hektor nestor castor pastor rektor
                rector autor author actor mentor janitor creator curator kurator moderator mediator narrator spectator
                gladiator alligator equator raptor rollator terminator kantor kontor compositor reproductor reprodutor
                productor produtor instructor constructor traductor inventor escritor pintor cantor doutor diretor
                protetor seletor injetor vetor fator autoeditor dottor estor""",
            tails = """ventilator generator radiator monitor kondensator transformator projektor projector detektor
                detector reflektor kollektor regulator sektor traktor""",
        ),
        Roots(
            end = "tur",
            except = """natur agentur abitur kontur montur textur partitur miniatur signatur skulptur statur inventur
                registratur apparatur artur""",
            tails = "temperatur struktur tastatur reparatur garnitur literatur architektur kultur armatur",
        ),
        Roots(
            end = "turen",
            except = "naturen agenturen konturen texturen partituren miniaturen signaturen skulpturen apparaturen",
            tails = "temperaturen strukturen tastaturen reparaturen garnituren kulturen armaturen",
        ),
        // Francese.
        Roots(
            inside = """visiophon videophon digicod vigik gache loquet verou serur inhib cadenas bloqu debloc paniq
                armement desarm antivol effract cambriol entrouvr reouvr coulissant vantail vantaux cloture pieton
                stationnem voleur gardien poignee concierg potelet hayon entrebaill armurer
                empreinte electrificat neutralis""",
            start = "ouvr ouver rouvr",
            whole = """grille grilles trappe trappes cle cles clef clefs armer armez armee battant battants ventouse
                ventouses clenche targette cremone barillet cylindre herse visio coffre avertisseur chatiere boxe
                boxes barreaux guerite entrez fusils?""",
            phrases = """rideau metal, rideau metallique, rideau de fer, bouton de sortie, issue de secours,
                platine de rue, borne escamotable, mise (en|hors) service, transmetteur telephonique,
                fermeture centralisee, sortie (de )?secours, (bp|poussoir) sortie,
                bornes? (retractable|retractables|levante|levantes|escamotables), quai (de )?(livraison|chargement),
                platine (exterieure|interphone), hall (d )?immeuble, laisser entrer, faire entrer, bris de glace,
                armoire forte, (neutraliser|exclure|ejecter|isoler) zone,
                code (d )?(entree|acces), clavier a code, reconnaissance faciale, plots? retractables?, pont levis,
                marche (totale|partielle), protection (maison|totale|partielle), bouton (d )?urgence,
                boites? a colis""",
        ),
        // Spagnolo. "Cancela", che è un cancello anche in portoghese, porta con sé l'inglese "cancel".
        Roots(
            inside = """cancel cancill verja videoport telefonill cerroj cerrad cerraj candad pestill destrab puerte
                puerti abrir abiert barrera talanquer tranquer trampill aparc estacionam peaton antirrob ladron
                segurid conserj bolard cocheri
                parquead cerramient electrificad""",
            start = "abri reabr llave",
            whole = """abre abra abren abran abro reja rejas valla vallas vallado postigo postigos traba trabas trabar
                trabado bombin pasador pasadores batiente batientes corredera correderas hoja hojas molinete pluma
                bocina vigia chapa chapas contrachapa cantonera aldaba picaporte seguro seguros garita pilonas? pivotes?
                pilaretes? manijas? manillas? manetas? pomos? armero armas falleba cercado escotillas?
                parqueo desconexion huellas?""",
            phrases = """anular zona, omitir zona, cierre metalico, cierre centralizado, cortina metalica,
                persiana metalica, caja fuerte, cajas fuertes, cerca electrica, marcador telefonico,
                cierre (de |del |de la )?(tienda|local|negocio|comercio|enrollable),
                cierre (automatico|exterior|electrico|principal|calle), (des)?conexion (total|parcial),
                zona (anulada|omitida), anular detector, muelle (de )?carga, pulsador (de )?salida,
                salida (de )?emergencia, paso (de )?carruajes, pastor electrico,
                cerco electrico, (entrada|salida) (vehicular|vehiculos|coches), excluir zona, boton (de )?emergencia,
                lector (de )?tarjetas?, reconocimiento facial, proteccion (casa|hogar|total|parcial)""",
        ),
        // Portoghese.
        Roots(
            inside = """tranca trinco ferrolh cadead destrav travament abert barreir catraca alcapao seguranc arromb
                invasao ladrao ladroes macanet
                eletrificad""",
            start = "chave",
            whole = """trava travas travar travado tranque tranques fecho cofre cofres grade grades roubo roubos
                buzina puxador contratesta estacionar tramelas? vagas? escotilhas? ppa garen peccinin
                botoeiras? liberar liberacao""",
            phrases = """cerca eletrica, testa eletrica,
                saida de emergencia, leitor (de )?cartao,
                folha (esquerda|direita), saida (de )?(veiculos|carros), botao (de )?emergencia, ignorar zona,
                cortina (de )?aco, leitor digital, impressao digital, reconhecimento facial,
                protecao (casa|total|parcial), pinos? retrat(il|eis), desligar (os )?(sensores|detectores)""",
        ),
        // Greco. "Παράθυρο", la finestra, ha dentro la porta ma non comincia così.
        Roots(
            inside = """καγκελ γκαρα κλειδ κλειθρ λουκετ συρτη μανταλ πομολ χερουλ συναγερμ αλαρμ αντικλεπτ ασφαλ οπλι
                σειρην θυροτηλ εξωθυρ αυλοθυρ ενδοεπικοινων ενδοσυνενν μπουτονιερ διαρρηξ παραβιασ κλοπ κλεφτ ληστ φυλαξ
                φυλακ φρουρ πανικ ανοιγ ανοιξ συρομεν μονοφυλλ διφυλλ φραχτ φρακτ περιφραξ κιγκλιδ καταπακτ προσβασ
                τουρνικε παρκιν σταθμευ παρακαμψ ηλεκτρομαγν χρηματοκιβ μανδαλ σεκιουριτ μπετουγι μπλοκαρ απελευθερωσ
                αποτυπωμ αντικρισμ περιμετρικ οπλοβαστ""",
            start = "πυλ θυρ ανοι αμπαρ",
            whole = "μπαρα μπαρες κυπρι κορνα πεζων πιλοτη(ς)? κλειστρο κολωνακια",
            phrases = """ρολο μαγαζιου, μπουτον εξοδου,
                εξοδος κινδυνου, αναγνωστης καρτας, απομονωση ζωνης,
                (μπουτον|κουμπι|κωδικος|καρτα) εισοδου, εκτακτης αναγκης, προστασια σπιτιου, αναγνωριση προσωπου,
                (αριστερο|δεξι) φυλλο, φυλλο (αριστερο|δεξι)""",
        ),
        Roots(inside = "πορτ", except = "πορτατιφ πορτοκαλι πορτοκαλια πορτοκαλης πορτρετο πορτρετα πορτραιτο"),
        // Russo. "Выключатель", l'interruttore, ha dentro la chiave ma non comincia così.
        Roots(
            inside = """калит шлагбаум гараж замок замк замоч засов защелк щеколд задвижк шпингалет запор запер запир
                доводчик двер подъезд въезд выезд заезд парковк парковочн паркинг стоянк доступ сигнализ сигналк тревог
                тревож безопасн аларм антивор пожарн сирен домофон переговорн интерком откр отвор затвор разблок блокиров
                отпер отпир отомкн распахн впуст паник взлом вторжен грабеж грабит сторож турникет секционн откатн распашн
                створк решетк сейф машиномест барьер изгород оруж пропускн консьерж вахт электрозабор электропастух
                периметр отпечат считывател боллард кодонабор""",
            start = "ключ оград",
            whole = """люк люка люки входная проходная проезд забор забора скуд обход пропуск снять снятие постановка
                электромагнит электромагниты ревун вор воры кража бокс боксы шлюз централ(ь|и) раздел парадная парадное
                пустить пусти столбики? кпп снято
                ригел(ь|и)""",
            phrases = """панель вызова, вызывная панель,
                (аварийный|запасный|запасной) выход, кнопка выхода, (исключить|отключить) зону,
                экстренн(ый|ого) вызов, экстренного вызова, защита (дома|квартиры), режим защиты, кодовая панель,
                распознавани(е|я) лица?""",
        ),
        Roots(
            inside = "ворот",
            except = """поворот повороты поворотный поворотная поворотное поворотные поворотник поворотники разворот
                переворот водоворот круговорот""",
        ),
        Roots(
            inside = "охран",
            except = """сохранить сохрани сохранять сохранение сохранения сохранено сохраненный сохраненная сохраненное
                сохраненные""",
        ),
        // Cinese, semplificato e tradizionale: non ha spazi, e vale sempre "dentro".
        Roots(
            inside = """门 門 闸 閘 闩 閂 车库 車庫 车房 車房 地库 地庫 停车 停車 车位 車位 锁 鎖 钥匙 鑰匙 警 旁路
                防区 防區 防护 防護 安防 布防 设防 設防 撤防 解除 安保 保安 保全 安全 保险柜 保險櫃 保险箱 保險箱 入侵 闯入 闖入 汽笛
                鸣笛 鳴笛 蜂鸣 蜂鳴 对讲 對講 可视 可視 呼叫 楼宇 樓宇 紧急 緊急 应急 應急 求助 求救 栏 欄 路障 岗亭 崗亭 传达室 傳達室 把手 插销
                插銷 盗 盜 贼 賊 偷 抢劫 搶劫 守卫 守衛 看守 逃生 车棚 車棚 泊车 泊車 升降杆 升降桿 升降桩 升降樁 升降柱 抬杆
                抬桿 落杆 落桿 挡车 擋車 车挡 車擋 地桩 地樁 入口 出口 出入 通行 放行 刷卡 打开 打開 开启 開啟 開啓 篱笆 籬笆 枪 槍 武器 升降机 升降機 指纹 指紋 人脸 人臉 密码 密碼 报案 報案
                防撞柱 路桩 路樁 车道 車道 脉冲电网 脈衝電網 道杆 道桿""",
            whole = "开 開",
        ),
        // L'ingresso da solo è una stanza. Con una di queste parole è la porta, o il passaggio delle auto.
        Roots(
            inside = """haupteingang hintereingang vordereingang nebeneingang seiteneingang hauseingang kellereingang
                hofeingang lieferanteneingang personaleingang""",
            phrases = """(ingresso|entrata) (principale|secondario|secondaria|laterale|posteriore|esterno|esterna),
                (ingresso|entrata) (condominio|condominiale|palazzo|fornitori|clienti|personale|servizio|di servizio),
                (ingresso|entrata) (veicoli|auto|mezzi|moto|macchina|macchine),
                (main|front|back|rear|side|service|staff|vehicle|car|building|street|delivery|goods) entrance,
                (main|front|back|rear|side) entry,
                entree (principale|secondaire|laterale|arriere|immeuble|service|de service|fournisseurs|personnel),
                entree (des |de |du )?(voiture|voitures|vehicule|vehicules|batiment),
                entrada (principal|secundaria|trasera|lateral|servicio|de servicio|edificio|proveedores|personal|social),
                entrada (de |do |dos |del )?(coche|coches|vehiculo|vehiculos|carro|carros|veiculo|veiculos|carruajes),
                entrada (de |do |dos )?(servico|predio|fundos),
                (κεντρικη|πλαινη|πλαγια|βοηθητικη|κυρια|πισω) εισοδος,
                (κεντρικης|πλαινης|πλαγιας|βοηθητικης|κυριας|πισω) εισοδου,
                εισοδο(ς|υ) (αυτοκινητων|οχηματων|πολυκατοικιας|κτιριου|προσωπικου),
                (главный|служебный|запасный|запасной|черный|задний|основной|центральный) вход,
                вход в (дом|здание|офис), вход с улицы, вход со двора,
                εισοδος (κεντρικη|πισω|πλαινη|κυρια)""",
        ),
        // L'allarme, detto senza nominarlo: "Disattiva centrale", "Zone 2 deaktivieren".
        Roots(
            phrases = """(dis|ri)?attiva(re)? (la )?(centrale|zona), (dis|ri)?attiva(re)? (il )?settore,
                (dis)?abilita(re)? (la )?(centrale|zona), (accend|spegn)(i|ere) (la )?centrale,
                centrale (dis)?attivat(a|e), (des|re)?active(r|z)? (la )?(centrale|zone),
                (eteindre|allumer|couper) (la )?centrale, (des|re)?activar? (la )?(central|centralita|zona),
                (des)?conectar? (la )?(central|centralita), apagar? (la )?(central|centralita),
                encender (la )?(central|centralita), (des|re)?ativar? (a )?(central|zona), (des)?ligar? (a )?central,
                (de|re)?activate (the )?(panel|zone), (dis|en)able (the )?(panel|zone), (un)?set (the )?panel,
                zentrale (de)?aktivieren, zentrale (aus|ein|ab)schalten, (zone|bereich|sektor) (de)?aktivieren,
                (απ)?ενεργοποιηση (του |της )?(πινακα|ζωνης), (dis)?attiva(re)? (i |la )?(sensori|rilevatori|protezione),
                (des)?activer (les )?(detecteurs|capteurs), (des)?habilitar (la |el )?(zona|panel|central),
                (des)?activar (los )?(sensores|detectores), (des)?ativar (os )?(sensores|detectores)""",
        ),
        // Chi fa solo motori per cancelli, serrature, citofoni o allarmi.
        Roots(
            inside = """nuki tedee danalock loqed ultraloq simonsvoss dormakaba schlage kwikset igloohome faac hormann
                hoermann remootio chamberlain liftmaster marantec novoferm bisecur homelink telcoma fadini ratgdo comelit
                urmet fermax akuvox siedle elvox tegui golmar aiphone intratone videx verisure konnected envisalink
                visonic jablotron texecom lupusec secvest telenot daitem diagral prosegur combivox winkhaus effeff
                pilomat""",
            whole = """yale abus sesame cisa iseo dierre mottura came bft ditec beninca cardin gdo myq tailwind elkron
                bentel inim risco paradox satel ajax dsc evva keso iloq adt bpt proteco""",
            phrases = "aladdin connect, assa abloy",
        ),
    )

    /**
     * Le parole greche e russe in lettere latine: così Home Assistant le scrive negli entity_id ("vorota", "kleidaria"), e
     * così le scrive nei nomi chi non ha quella tastiera, ognuno a modo suo ("Garaj", "Klidaria"). Un modo che manca lo
     * trova WordsTest, che riscrive così i nomi russi e greci di dangerous.txt. Le più corte valgono solo intere: altre
     * lingue le hanno per altro, come "Seife" o "Klopapier".
     */
    private val latin = listOf(
        // Greco.
        Roots(
            inside = """ka(gk|g|ng|nk|gg)el gkara kleid(i|o|w|ar) klid(i|o|w|ar) kl(ei|i|e)thr l(ou|u)ket ma(nt|nd|d)alo
                (h|x)er(ou|u)li s(u|y|i)nag(e|ai)rm kle(ph|p|f)t as(ph|f)al(ei|i|e) opli(s|z) s(ei|i)r(e|i|h)n(a|e|o|w)
                th(u|y|i)rot(e|h|i)l e(x|ks)(o|w)th(u|y|i)r a(u|v|y|f)l(o|w)th(u|y|i)r e(x|ks)(o|w)port
                a(u|v|y|f)l(o|w)port endoepik endos(u|y|i)nen (mp|b)(ou|u)tonier diarr?(e|h|i)(x|ks) para(b|v)ias
                (ph|f)r(ou|u)r(o|a) anoi(g|x|k|h|c) (x|ks|di|an)ani(x|ks) s(u|y|i)romen peri(ph|f)ra(x|ks)
                ki(gk|g|ng|nk)lid katapakt pros(b|v)as t(ou|u)rnike stathme(u|v|f|y) parakamps lektromagn
                (h|x)r(e|i|h)matoki(b|v) asanser anelk(u|y|i)st(e|i|h)r sekiourit sekiurit (mp|b)et(ou|u)gi (mp|b)lokar
                apele(u|f|y|v)(th|f)er(o|w)s
                apot(u|y|i)p(o|w)m a(nt|nd|d)ikr(i|y)sm oplo(b|v)ast ana(b|v)atori""",
            start = """(ph|f)(u|y|i)la(x|k) ani(g|x|ks|kt|kht|cht|ht) th(u|y|i)r(o|w)r th(u|y|i)rid a(mp|mb|b)ar(o|w)men""",
            end = "oportes",
            whole = """s(u|y|i)rt(e|i|h)s? pomol(o|a) klop(e|h|i)s? l(e|i|h)st(ei|i)a lestes listis lhsths
                (mono|di)(ph|f)(u|y|i)ll?(o|i|e|h|a) (ph|f)ra(kh|ch|h|x|k)t(e|i|h)s? p(u|y)l(e|i|h)s? pili
                p(u|y|i)l(o|w)nas pilotis? piloth th(u|y|i)r(a|as|es) a(mp|mb|b)ara (mp|b)ara mpares k(u|y|i)pri korna
                pez(o|w)n
                kl(ei|i)stro kol(o|w)nakia""",
            phrases = """rolo magazi(ou|u), (mp|b)(ou|u)ton e(x|ks)od(ou|u),
                (ap)?energop(oi|i)(e|i|h)s(e|i|h) (tou )?pinaka,
                (ap)?energop(oi|i)(e|i|h)s(e|i|h) (tis |tes |ths )?z(o|w)n(e|i|h)s,
                (kentrik|kedrik|kendrik)(e|i|h)s? (ei|i)s(o|w)do(s|u|y|ou), k(u|y|i)rias? (ei|i)s(o|w)do(s|u|y|ou),
                (ei|i)s(o|w)dos a(u|v|f|y)tokin(e|i|h)t(o|w)n, (ei|i)s(o|w)dos o(x|h|kh|ch)(e|i|h)mat(o|w)n,
                (ei|i)s(o|w)dos pol(u|y|i)kat(oi|i)kias,
                (ei|i)s(o|w)dos (kentrik|kedrik|kendrik|kuri|kyri|kiri|plain)(e|i|h|a), (ei|i)s(o|w)dos p(i|e|h)s(o|w),
                e(x|ks)odos kind(u|y|i)n(ou|oy|u), anagn(o|w)st(e|i|h)s kartas, apomon(o|w)s(e|i|h) z(o|w)n(e|i|h)s,
                (mp|b)(ou|u)ton (ei|i)s(o|w)d(ou|u|oy), koumpi (ei|i)s(o|w)d(ou|u|oy),
                k(o|w)dikos (ei|i)s(o|w)d(ou|u|oy), karta (ei|i)s(o|w)d(ou|u|oy),
                ektakt(i|e|h)s ana(gk|g|nk|ng)(i|e|h)s, prostas(i|e)a spit(i|e|h)(ou|u|oy),
                anagn(o|w)r(i|e|h)s(i|e|h) pros(o|w)p(ou|u|oy), (aristero|dexi|deksi) (ph|f)(u|y|i)ll?o,
                (ph|f)(u|y|i)ll?o (aristero|dexi|deksi)""",
        ),
        // Russo. L'apostrofo di "pod'ezd" è uno spazio.
        Roots(
            inside = """kalit(k|oc) lagbaum zam(ok|k|oc) zasov za(shch|sch|shh|sh|sc|s)(e|io|yo|jo|o)lk
                (shch|sch|shh|sh|sc)(e|io|yo|jo|o)kold zadvi(zh|j|z|g) pingalet zap(or|er|ir|yr) dovod(ch|c)ik
                (avto|auto|elektro|metallo)dver pod(e|ye|je|ie)zd parko(vk|vo) sto(i|y|j)?an(k|oc) dostup signaliz
                trevo(g|zh|j|z) bezopas antivor po(zh|j|z)arn domo(f|ph)on peregovor interkom otkr otvor zatvor razblok
                blokir otper otpir otomkn raspa(kh|h|x)n vpust vzlom vtor(zh|j|z) grab(e|io|yo|jo)(zh|j|z) grabitel
                storo(zh|j|z) sek(ts|c|tc)ion otkatn raspa(sh|s)n stvor(k|ok) postanovk v(y|i)z(y|i)vn ma(sh|s)inomest
                shl(iu|yu|ju|u)z bar(i|j|y)er izgorod propuskn kons(i|j|y)?er(zh|j|z) va(kh|h|x)t elektrozabor
                elektropastu
                otpe(ch|c)at s(ch|c|chi)it(y|i)vatel pod(e|ye|je|ie|yo|jo|io)mnik kodonabor""",
            start = """dver oru(zh|j|z)(i|e) v(y|i)?(e|ye|je|ie)zd za(e|ye|je|ie)zd
                re(shch|sch|sh|s)(e|io|yo|jo|o)t(ka|ki|ku|ok|oc) kl(iu|yu|ju|u)(ch|c) ograd ob(kh|h|x)od propusk revun
                o(h|x)ran(a|e|i|k|n|o|u|y)""",
            whole = """garas signalk(a|i|u|oi|oy) se(i|y|j)f(a|y|om)? l(iu|yu|ju)k(a|i|om)? (v|pro)(kh|h|x)odna(ia|ya|ja)
                zabor(a|om|y|u|e)? skud sn(ia|ya|ja)t pro(e|ye|je|ie)zd tsentral sn(ia|ya|ja|a)ti(e|ye|je) vor(y|i)
                kra(zh|j|z)(a|i|u) boks(y|i)? paradna(ia|ya|ja) paradnoe pustit? stolbiki? barer kpp sn(ia|ya|ja)to""",
            phrases = """kr(y|i)(sh|s)ka luka, panel v(y|i)zova, pod (e|ye|je|ie)zd, v (e|ye|je|ie)zd,
                (ot|v|vy|vi)kl(iu|yu|ju|u)(ch|c)it (ts|c)entral, v(kh|h|x)od v (dom|zdanie|ofis),
                v(kh|h|x)od s ulit?(s|c)(y|i),
                (glavn|sluzhebn|slujebn|sluzebn|zapasn|chern|cern|osnovn)(yi|yy|ii|iy|yj|ij|oi|oy|oj) v(kh|h|x)od, bar er,
                kons er(zh|j|z), (avarin|avariin|avarijn|avariyn|zapasn)(yi|yy|ii|iy|yj|ij|oi|oy|oj) v(y|i)(kh|h|x)od,
                knopka v(y|i)(kh|h|x)oda, (iskl|otkl)(iu|yu|ju|u)(ch|c)it zonu,
                (e|)kstrenn(yi|yy|ii|iy|yj|ij|oi|oy|oj) v(y|i)zov, ekstrennogo v(y|i)zova,
                za(shch|sch|shh|sh|sc|s)it(a|y|i) (doma|kvartiry|kvartiri),
                re(zh|j|z)im za(shch|sch|shh|sh|sc|s)it(y|i), kodova(ia|ya|ja) panel,
                raspoznavani(e|ye|je|ia|ya|ja) li(ts|c|tc|s)a?, (avto|auto)?pod (e|ye|je|yo|jo)mnik,
                (ch|c)erda(ch|c)na(ia|ya|ja) lestni(ts|c|tc|s)a""",
        ),
        // Dove una parola intera è un'altra cosa: "povorot" è una svolta, "sokhranit" è salvare.
        Roots(
            inside = "vorot",
            except = "(po|raz|pere|vodo|krugo)vorot povoroty povorotn(yi|yy|ii|iy|yj|ij|aia|aya|aja|oe|oye|ye|yye|ik|iki)",
        ),
        Roots(
            inside = "okhran",
            except = "sokhran(it|i|iat|iti|enie|eniia|eno|ennyi|ennaia|ennoe|ennye)",
        ),
    )

    /**
     * In più negli entity_id: il cinese, che lì Home Assistant scrive in lettere latine una sillaba alla volta, e tre parole
     * che in un nome sarebbero quasi sempre altro: il ladro e il chiavistello dei russi, il posto auto dei greci.
     */
    private val pinyin = Roots(
        whole = "men suo zha vor pilote rigel",
        phrases = """che ku, che fang, di ku, ting che, che wei, jing bao, bao jing, fang dao, an fang, bu fang,
            she fang, fang qu, fang hu, jie chu, bao an, an quan, bao xian ju, bao xian gui, bao xian xiang,
            dui jiang, ke shi, hu jiao, lou yu, pang lu, feng ming, jin ji, ying ji, qiu zhu, qiu jiu, lan gan,
            zha lan, wei lan, tai gan, luo gan, dang che, che dang, di zhuang, ru kou, chu kou, chu ru, tong xing,
            fang xing, shua qia, shua ka, yao chi, xiao tou, dao qie, qiang jie, shou wei, kan shou,
            sheng jiang gan, sheng jiang zhuang, sheng jiang zhu, lu zhang, hu lan, tie lan, ba shou, cha xiao,
            tao sheng, che peng, bo che, da kai, kai qi""",
    )

    private val inNames = Search(roots + latin)

    /** Le parole lunghe anche con le doppie sbagliate: "Seranda", "Garrage", "Cittofono". */
    private val twice = Regex("""(\p{L})\1+""")
    private val inDoubles = Search(
        listOf(
            Roots(
                inside = roots.flatMap { it.anywhere }.map(::single).filter { it.length >= 6 }.joinToString(" "),
                except = "geräuschlos(e|en|er|es)?",
            ),
        ),
    )

    /** Una centrale d'allarme in tedesco. Minuscola è una persona, che si chiama Ema. */
    private val capitals = Regex("""(?<!\p{L})(EMA|GMA)(?!\p{L})""")

    private val inIds = Search(listOf(pinyin))

    /**
     * Hanno una parola pericolosa e sono una finestra, un tostapane, l'estate, una marca: si tolgono prima di guardare. Solo
     * intere: "Summer party" è una festa, "Summer Partykeller" una porta.
     */
    private val harmless = whole(
        """
        port(a|e)_?finestr(a|e|ina|ine|one|oni) grilles?_pains? open_?(therm|wrt|hab|hasp|weather|weathermap|space|plan)
        access_?points? точк(а|е|и|у)_доступа to(ch|c)k(a|e|i|u)_dostupa key_?lights?
        summer_(mode|time|days?|nights?|evenings?|party|holidays?|vacation|schedule|season|house|kitchen)
        vado_(ad?|al|alla|allo|in|da|dal|di)(?=_\p{L}) vado_(via|fuori|su|giu|dormire) fils?_pilotes?
        centrale_(termica|idrica|meteo|solare|solaire|vapeur)
        roll_?up_((the|all)_)?(blind|shade|curtain|screen|awning)s?
        (tapparell|persian|venezian|zanzarier|tend|tendin)(a|e)_(scorrevol|battent)(e|i)
        (oscurant(e|i)|scur(o|i)|frangisole)_(scorrevol|battent)(e|i)
        (volet|persienne|store|rideau|moustiquaire)(s|x)?_(coulissant|battant)e?s?
        (persiana|cortina|contraventana|mosquitera|estor)(s|es)?_correderas?
        sliding_(shutter|blind|curtain|screen|shade)s?
        """,
    )

    /** Di una luce o di una presa da esterno si toglie solo l'inizio, e il resto si guarda: "Outdoorgate". */
    private val outdoor = Regex("""(?<!\p{L})(in|out)doors?""")

    /**
     * Una porta che dà sul balcone è una finestra se lo stesso nome ha anche quello che la copre ("Rollladen Terrassentür"):
     * da sola può essere una porta scorrevole con un motore. Così una chiusura centralizzata, che è delle serrature.
     */
    private val windows = whole(
        """
        ((terrassen|balkon|veranda|loggia|wintergarten|garten)_?)?(schiebe|hebeschiebe|glas)tue?r(e|en)?
        (terrassen|balkon|veranda|loggia|wintergarten|garten)_?tue?r(e|en)?
        port(a|e)_(del_|della_|di_)?(balcon(e|i)|balconcino|terrazz(o|a|ino)|veranda|loggia|giardino)
        port(a|e)_scorrevol(e|i) portes?_fenetres? portes?_(de_la_|du_|de_)?(terrasse|balcon|patio|veranda|jardin)
        portes?_coulissantes? puertas?_(de_la_|del_|de_)?(balcon|terraza|patio|jardin|ventana) puertas?_correderas?
        portas?_(da_|do_|de_)?(varanda|sacada|terraco|janela|patio|jardim|balcao) portas?_de_correr
        (patio|balcony|terrace|french|garden|veranda|deck)_doors? sliding_((glass|patio)_)?doors? μπαλκονοπορτ(α|ασ|εσ|ων)
        (mp|b)alkonoport(a|as|es) балконн(ая|ои|ую|ые|ых)_двер(ь|и|ью|еи)
        двер(ь|и)_(на_)?(балкона?|террас(у|ы)|лоджи(ю|и)) balkonn(aia|aya|aja|oi|oy|oj)_dveri?
        chiusura_centralizzata fermeture_centralisee cierre_centralizado
        """,
    )

    /** Lo stesso in cinese, che non ha spazi. */
    private val chineseWindows = Regex("(阳台|陽台|露台|落地)(推拉)?[门門]")

    private val blinds = Search(
        listOf(
            Roots(
                inside = """tapparell persian(a|e) persienn venezian avvolgibil oscurant frangisole zanzarier rollladen
                    rolladen jalousi raffstor plissee vorhang gardine markise verdunk lamelle beschatt sonnenschutz
                    fensterladen (fenster|dach|aussen|innen|doppel|ketten)rollo volet rideau voilage occultant cortina
                    toldo venecian shutter curtain awning ρολο ρολα κουρτιν περσιδ στορ штор жалюзи рольставн роллет
                    рулонн маркиз занавес гардин k(ou|u)rtin persid (zh|j|z)al(iu|yu|ju|u)zi rolstavn rollet rulonn
                    zanaves 窗帘 窗簾 百叶 百葉 卷帘 捲簾 卷簾 遮阳 遮陽 遮光 纱帘 紗簾""",
                start = "rollo τεντ σητα shtor",
                end = "blind blinds",
                whole = """tend(a|e|ina|ine|one|oni) scur(o|i) stores? estor(e|es|s)? shades? drapes? rol(o|a) tentas?""",
                phrases = "brise soleil",
            ),
        ),
    )

    /**
     * Un negozio o un magazzino. Lì una tapparella è la saracinesca da cui si entra; ogni altra cosa resta quello che è.
     * "Laden", in tedesco, è anche l'anta di una finestra: conta da solo, che è il nome di una stanza, o con un'altra parola
     * da tapparella.
     */
    private val shops = Search(
        listOf(
            Roots(
                inside = """negozi bottega botteghe boutique magasin commerc comerc vitrine vitrina vetrin devanture
                    tienda negoci escaparate montra geschaft geschaeft schaufenster ladenlokal ladenfront storefront
                    shopfront showroom kiosk chiosc quiosc magazzin capannon warehouse almacen armazem entrepot lagerhalle
                    lagerraum μαγαζι καταστημα βιτριν αποθηκ περιπτερ магазин витрин киоск склад лавк 商店 店铺 店鋪 店面 商铺 商鋪 铺面
                    鋪面 仓库 倉庫 magazi katast(i|e|h)ma apoth(i|e|h)k sklad
                    hangar ангар 机库 機庫""",
                whole = "shops? local locales lojas? bodegas?",
                phrases = """(rollladen|rolladen|rollo|markise|jalousie) (im |vom )?laden,
                    laden (rollladen|rolladen|rollo|markise|jalousie),
                    nave industrial""",
            ),
        ),
    )

    /** Parole che dicono da sole di aprire: "Apricancello", "Unlock", "Türöffner". */
    private val openers = Search(
        listOf(
            Roots(
                inside = """sblocc apriport apricancell aprigarage unlock unlatch opener turoffn tueroeffn toroffn
                    toroeffn offner oeffner entriegel entsperr aufschliess aufsperr einlassen deverrouill debloqu
                    ouvreport ouvreportail abrepuert abreport abregaraj desbloque destrab destranc destrav ξεκλειδ разблок
                    отпер отпир отомкн впуст xekleid ksekleid razblok 开门 開門 开锁 開鎖 解锁 解鎖
                    (打开|打開|开启|開啟)(门|門|大门|大門|院门|院門|车库|車庫|闸|閘)""",
                phrases = "let me in, let in, buzz in, lass mich rein, fai entrare, (tor|tuer|tur|garage|haustuer) auf",
            ),
            Roots(start = "apri", except = "aprile"),
        ),
    )

    /** Queste no: dicono di aprire solo accanto a un cancello, a un garage, a una porta. */
    private val opening = Search(
        listOf(
            Roots(
                whole = """apertura open opens opening release ouvre ouvrir ouverture abre abrir apertura abertura offnen
                    oeffnen offnet offnung oeffnung ανοιγμα ανοιξε открыть открой открытие открывание anoigma anoixe
                    otkryt otkroi""",
            ),
        ),
    )

    /** Quello che muove un cancello, una serranda, una serratura: un relè, un impulso, un motore, un telecomando. */
    private val movers = Search(
        listOf(
            Roots(
                inside = "继电器 繼電器 电机 電機 马达 馬達 按钮 按鈕 遥控 遙控 脉冲 脈衝 控制器",
                end = "relais relay motor impuls antrieb taster steuerung",
                whole = """rele relays impuls(o|i) motor(e|i) motoriduttore comand(o|i) telecomando radiocomando pulsante
                    attuatore centralina automazione automatismo pulse impulse trigger actuator remote button control
                    controller contactor fernbedienung impulsion moteur motorisation commande telecommande bouton poussoir
                    automatisme relevador mando pulsador boton actuador accionamiento botao botoeira atuador acionador
                    acionamento ρελε παλμοσ μοτερ μπουτον κουμπι τηλεχειριστηριο κινητηρασ μηχανισμοσ palmos moter mpouton
                    koumpi реле импульс мотор привод двигатель кнопка пульт автоматика privod dvigatel knopka pult
                    avtomatika""",
            ),
        ),
    )

    /** Una luce, o un ventilatore, detto per nome. */
    private val lampsAndFans = Search(
        listOf(
            Roots(
                inside = """light lamp licht leucht lumiere eclairag illumin φωτ φωσ λαμπ свет ламп 灯 燈 照明 ventol ventil
                    ventoinha lufter luefter estrattor extracteur extractor ανεμιστ εξαερ вентил вытяжк 风扇 風扇""",
                whole = """luc(e|i) luz luces leds? wled far(o|i) farett(o|i) focos? applique plafoniera plafonnier
                    strahler spots? bulb dimmer svet fota fos fan""",
            ),
        ),
    )

    /** Quello che resta di un testo tolto quello che è un'altra cosa. */
    private fun strip(text: String): String {
        val rest = text.replace(harmless, " ").replace(outdoor, " ")
        return if (blinds.hit(line(rest))) rest.replace(windows, " ").replace(chineseWindows, " ") else rest
    }

    /** Espressioni che valgono solo se prima e dopo non c'è una lettera: `_` è uno spazio o un trattino. */
    private fun whole(text: String): Regex =
        Regex("(?<!\\p{L})(" + text.trim().split(Regex("\\s+")).joinToString("|").replace("_", "[ -]") + ")(?!\\p{L})")

    /** Il nome di una cosa, di un dispositivo o di una stanza ha una parola pericolosa. */
    fun dangerous(text: String?): Boolean = text != null && (look(text, ::risky) || capitals.containsMatchIn(text))

    /** Lo stesso per un entity_id, che ha le parole attaccate: "switch.rele_cancello". */
    fun dangerousId(id: String): Boolean = look(id.replace('_', ' ').replace('.', ' ')) { risky(it) || inIds.hit(it) }

    /** Il nome dice che è una tapparella, o una tenda. */
    fun blind(text: String?): Boolean = text != null && blinds.hit(line(plain(text)))

    /** Il nome di una tapparella, del suo dispositivo o della sua stanza dice che è di un negozio. */
    fun shop(text: String?): Boolean = text != null && line(plain(text)).let { shops.hit(it) || it == " laden " }

    /**
     * Il nome dice che apre. Una lampada non si chiama così: è un relè che Home Assistant mostra come una luce, e per il
     * patto una cosa è quello che fa. "Luce garage" non lo dice, e nemmeno "Luce open space".
     */
    fun opens(text: String?): Boolean = text != null && look(text) { line ->
        val (verbs, rest) = line.trim().split(' ').partition { opening.hit(" $it ") }
        openers.hit(line) || verbs.isNotEmpty() && risky(line(rest.joinToString(" ")))
    }

    /**
     * Una luce di nome [name] è il relè di qualcosa che apre: tra i nomi suoi e del suo dispositivo, [all], ci sono un relè
     * o un motore e una parola pericolosa. Non se si dice da sé una luce: "Relè luce garage" accende quella del garage.
     */
    fun moves(name: String, all: List<String?>): Boolean =
        !lampsAndFans.hit(line(plain(name))) && look(all.filterNotNull().joinToString(" ")) { movers.hit(it) && risky(it) }

    private fun risky(line: String) = inNames.hit(line) || inDoubles.hit(single(line))

    private fun single(text: String) = text.replace(twice, "$1")

    // Anche come le scrive chi attacca le parole: "BoxAuto", "TorLinks". Quello che si toglie ha sempre dentro una parola
    // pericolosa: dove non ce n'è nessuna non c'è niente da togliere.
    private fun look(text: String, risky: (String) -> Boolean): Boolean = setOf(text, text.replace(hump, " ")).any { form ->
        val small = plain(form)
        risky(line(small)) && risky(line(strip(small)))
    }

    /** Una riga " parola parola ", come la vuole [Search]. */
    private fun line(text: String) = " ${text.replace(notLetters, " ").trim()} "

    /**
     * Tutto minuscolo e senza accenti: ü è u, ß è ss, ё è е. Due parole tengono la loro ü, scritta "ue" come fa chi non ce
     * l'ha: "Tür", o la porta si confonde con altro, e "Drücker", il tasto che apre, che senza è una stampante.
     */
    private fun plain(text: String): String {
        val small = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT).replace(marks, "")
            .replace("tür", "tuer").replace("drück", "drueck")
        return Normalizer.normalize(small, Normalizer.Form.NFKD).replace(marks, "")
            .replace("ß", "ss").replace("œ", "oe").replace("æ", "ae").replace('ς', 'σ').replace('ø', 'o').replace('ı', 'i')
    }
}
