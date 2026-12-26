package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

/** Le parole pericolose: ogni radice del compito, poi i nomi che si trovano nelle case, nelle nove lingue. */
class WordsTest {

    private fun allDangerous(names: String) =
        assertEquals("passano, e aprono", emptyList<String>(), lines(names).filterNot(Words::dangerous))

    private fun allHarmless(names: String) =
        assertEquals("perdono il tasto", emptyList<String>(), lines(names).filter(Words::dangerous))

    private fun lines(names: String) = names.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    @Test
    fun `ogni radice del compito vale dentro una parola`() {
        val inside = """cancell garage serratur basculant allarm antifurt siren citofon sblocc apriport portone portoncin
            alarm unlock doorlock smartlock padlock deadbolt intercom garagentor hoftor gartentor rolltor haustur haustuer
            turoffner tueroeffner schloss portail serrur verrou interphon cerradur cochera puerta fechadur portao"""
        for (root in inside.split(' ', '\n').filter { it.isNotBlank() }) {
            assertTrue(root, Words.dangerous(root))
            assertTrue("dentro: $root", Words.dangerous("Relè xy${root}zz 2"))
            assertTrue("maiuscola: $root", Words.dangerous(root.uppercase()))
            assertTrue("nell'id: $root", Words.dangerousId("switch.casa_${root}o_2"))
        }
    }

    @Test
    fun `le radici corte valgono solo all'inizio, o da sole`() {
        for (root in listOf("port", "apri", "gate", "door", "lock")) {
            assertTrue(root, Words.dangerous("Relè $root"))
            assertTrue("inizio: $root", Words.dangerous("Relè ${root}xyz"))
            assertTrue("nell'id: $root", Words.dangerousId("switch.${root}xyz_1"))
        }
        for (word in listOf("box", "tor", "tur", "tuer")) {
            assertTrue(word, Words.dangerous("Relè $word 1"))
            assertTrue("nell'id: $word", Words.dangerousId("switch.${word}_1"))
        }
        assertFalse(Words.dangerous("Supporto"))
        assertFalse(Words.dangerous("Boxer"))
        assertFalse(Words.dangerous("Torre"))
    }

    @Test
    fun `i nomi composti del compito`() = allDangerous(
        """Apricancello, Cancelletto, Apriporta, Elettroserratura, Portoncino, Basculante, Antifurto, Garagentor,
        Porta ingresso, Box auto, Sblocca, Haustür, Türöffner, Schloß, Portão""",
    )

    @Test
    fun `una portafinestra è una finestra, ma la sua serratura no`() {
        allHarmless("Tapparella portafinestra, Tapparella porta finestra, TAPPARELLA PORTAFINESTRA, Portafinestre salone")
        allDangerous("Apri portafinestra, Serratura portafinestra, Portafinestra garage, Porta/finestra, Porta e finestra")
        assertFalse(Words.dangerousId("cover.tapparella_portafinestra"))
        assertFalse(Words.dangerousId("cover.tapparella_porta_finestra"))
        assertTrue(Words.dangerousId("switch.sblocca_porta_finestra"))
    }

    @Test
    fun `una porta che dà sul balcone è una finestra solo con la sua tapparella nello stesso nome`() {
        val doors = listOf(
            "Terrassentür", "Balkontür", "porte-fenêtre", "puerta balcón", "porta da varanda", "μπαλκονόπορτα", "patio door",
            "балконная дверь", "阳台门", "porta balcone",
        )
        val covers = listOf("Rollladen", "Rollo", "Volet", "Persiana", "Tapparella", "Ρολό", "Штора", "窗帘", "Blind")
        // Da sola può essere una porta scorrevole con un motore, e la tapparella di un'altra porta resta quella.
        assertEquals(emptyList<String>(), doors.filterNot(Words::dangerous))
        for (cover in covers) {
            assertEquals(cover, emptyList<String>(), doors.filter { Words.dangerous("$cover $it") })
            allDangerous("$cover Haustür, $cover porta, $cover garage, $cover cancello")
            assertEquals(cover, emptyList<String>(), doors.filterNot { Words.dangerous("$cover $it, serratura") })
        }
    }

    @Test
    fun `le doppie sbagliate, le parole attaccate e quelle che ne vogliono un'altra accanto`() {
        allDangerous("Garrage, Seranda, Seratura, Cittofono, Luchetto, Boxauto, Autobox, Carpark, Rollup, GARRAGE NORD")
        allHarmless("Xbox, Wallbox, Soundbox, Boxer, Boxen, Lüfter geräuschlos")
        // L'ingresso è una stanza, l'ingresso principale una porta.
        allDangerous("Ingresso principale, Main entrance, Haupteingang, Entrée voitures, Entrada coches, Entrada de carros")
        allHarmless("Ingresso, Entrance, Eingang, Entrée, Entrada, Είσοδος, Вход, Presa ingresso")
        // Il vado è il passo carrabile, tranne quando uno va da qualche parte.
        allDangerous("Vado, Vado nord, Vado 2, Vado al garage, Vado al cancello, Vado A")
        allHarmless("Vado a letto, Vado al lavoro, Vado via, Vado in vacanza")
        // La centrale da sola è una lampada in mezzo al soffitto, o la caldaia; chi la disattiva toglie l'allarme.
        allDangerous("Disattiva centrale, Disattiva la centrale, Désactiver la centrale, Desactivar central, Zentrale deaktivieren")
        allHarmless("Centrale, Luce centrale, Spegni luce centrale, Accendi centrale termica, Centrale vapeur, Luz central")
        // Una centrale d'allarme in tedesco, e una persona.
        allDangerous("EMA, EMA Haus, GMA, EMZ, bmz")
        allHarmless("Ema, Presa Ema, Emma, Schema")
    }

    @Test
    fun `italiano`() {
        allDangerous(
            """Cancello, Cancellino, Cancello pedonale, Pedonale, Passo carraio, Carrabile, Sbarra, Basculante box, Serranda,
            Saracinesca, Autorimessa, Porta, Porte, Porta blindata, Portone, Portiere, Antiporta, Sportello gatto, Uscio,
            Serrature, Serr. ingresso, Lucchetto, Chiavistello, Chiave casa, Catenaccio, Scrocco, Incontro elettrico,
            Blocca tutto, Sblocco ingresso, Apri, Aprire, Apre, Apertura, Riapri, Videocitofono, Citofono, Interfono,
            Allarme, Allarmi, Centralina allarme, Disinserisci, Disarma, Antintrusione, Furto, Sicurezza, Sirena esterna,
            Antipanico, Anti-furto, Apri-cancello, relè CANCELLO, apriCancello, BoxAuto, Garage2, cancello_grande""",
        )
        allHarmless(
            """Presa TV, Caldaia, Tapparella cucina, Tapparelle, Tenda da sole, Veneziana studio, Persiana, Scena cinema,
            Buonanotte, Spegni tutto, Interruttore corridoio, Proiettore, Ventilatore soffitto, Umidificatore,
            Condizionatore camera, Motore tenda, Robot, Lavastoviglie, Albero di Natale, Irrigazione, Pompa piscina,
            Temperatura, Trasporto, Supporto TV, Trappola zanzare, Prese collegate, Chiudi tutto, Boxer, Tortora,
            Stampante, Ricarica auto, Presa ingresso, Termosifone bagno""",
        )
    }

    @Test
    fun `inglese`() {
        allDangerous(
            """Gate, Gates, Driveway gate, Main Gate, maingate, mainGateRelay, Front door, frontDoor, Backdoor, Doorbell,
            Roller door, Garage, Carport, Barrier, Boom gate, Bollard, Lock, Locks, Keylock, Maglock, Auto lock, Unlock all,
            Latch, Bolt, Dead bolt, Door strike, Strike, Open, Opener, Opening, Buzzer, Intercom, Entryphone, Alarm, Alarms,
            Burglar, Intruder, Arm away, Armed, Disarm, Security, Panic, SOS, Siren, Hatch, Safe, Vault, gate1, DOOR""",
        )
        allHarmless(
            """Outdoor socket, Indoor temperature, Clock, O'clock, Block heater, Christmas tree, Movie night, Good night,
            Coffee maker, Summer mode, Water heater, Kitchen blinds, OpenTherm thermostat, Monitor, Motor left, Projector,
            Generator, Towel warmer, Navigate home, Harmony, Farm lamp""",
        )
    }

    @Test
    fun `tedesco`() {
        allDangerous(
            """Tor, Tore, Hoftor, Gartentor, Garagentor, Schiebetor, Sektionaltor, Flügeltor, Einfahrtstor, Eingangstor,
            Kipptor, Parktor, Haustor, Scheunentor, Gittertor, Hintertor, Haupttor, Rolltor, Torantrieb, Toröffner,
            Tormotor, Torsteuerung, Tür, TÜR, Haustür, Eingangstür, Wohnungstür, Kellertür, Balkontür, Schranktür,
            Türsummer, Türschloss, Türöffner, Tuer, Kellertuer, Kellertur, Eingangstur, Schloss, Riegel, Entriegeln,
            Entsperren, Aufschließen, Schließanlage, Öffnen, oeffnen, Schlüsselschalter, Schranke, Pforte, Gatter,
            Einfahrt, Zufahrt, Tiefgarage, Carport, Sprechanlage, Gegensprechanlage, Alarmanlage, Unscharf schalten,
            Einbruch, Sicherheit, Sirene, Panik, Tresor, Zutritt""",
        )
        allHarmless(
            """Steckdose Wohnzimmer, Rollladen Küche, Jalousie, Markise, Kühlschrank, Kleiderschrank, Schrank, Natur,
            Temperatur, Armatur, Tastatur, Kultur, Agentur, Struktur, Rotor, Ventilator, Monitor, Motor Markise,
            Rollladenmotor, Generator, Kondensator, Transistor, Reaktor, Traktor, Fernseher, Guten Morgen, Gute Nacht,
            Alles aus, Heizung, Waschmaschine, Weihnachtsbaum""",
        )
    }

    @Test
    fun `francese`() {
        allDangerous(
            """Portail, Portillon, Porte, Porte d'entrée, Porte de garage, Serrure, Verrou, Déverrouiller, Verrouillage,
            Gâche électrique, Loquet, Cadenas, Débloquer, Déblocage, Ouvrir, Ouvre, Ouverture, Interphone, Visiophone,
            Digicode, Barrière, Grille, Rideau métallique, Rideau de fer, Trappe, Alarme, Désarmer, Sirène, Sécurité,
            Intrusion, Antivol""",
        )
        allHarmless(
            """Volet cuisine, Volets, Store terrasse, Prise télé, Grille-pain, Grille pain, Travail, Télétravail, Bonne nuit,
            Chauffage, Chaudière, Cafetière, Sapin de Noël, Rideau chambre, Ventilateur, Lave-linge, Interrupteur couloir""",
        )
    }

    @Test
    fun `spagnolo e portoghese`() {
        allDangerous(
            """Puerta, Puertas, Compuerta, Portón, Portal, Garaje, Cochera, Cancela, Verja, Reja, Barrera, Talanquera,
            Cerradura, Cerrojo, Pestillo, Candado, Llave, Abrir, Abre, Abierto, Desbloquear, Bloqueo, Telefonillo, Portero,
            Videoportero, Interfono, Alarma, Sirena, Seguridad, Antirrobo, Desarmar, Pánico, Cierre metálico""",
        )
        allDangerous(
            """Portão, Porta, Porteiro, Garagem, Cancela, Barreira, Fechadura, Fecho, Tranca, Destrancar, Trava, Destravar,
            Trinco, Ferrolho, Cadeado, Chave, Abrir, Abertura, Desbloquear, Interfone, Intercomunicador, Alarme, Sirene,
            Segurança, Pânico""",
        )
        allHarmless(
            """Interruptor cocina, Persiana salón, Toldo, Barrer cocina, Enchufe tele, Buenas noches, Calefacción,
            Extractor, Proyector, Motor persiana, Sector norte, Rejilla, Ventana, Lavadora,
            Interruptor sala, Persiana quarto, Projetor, Refletor jardim, Tomada TV, Boa noite, Ar condicionado, Janela,
            Detetor de movimento, Máquina de café""",
        )
    }

    private val greek = """Πύλη, Πύλες, Καγκελόπορτα, Κάγκελα, Αυλόπορτα, Εξώπορτα, Πόρτα, ΠΟΡΤΑ, Πόρτες, Εξώθυρα, Θύρα, Γκαράζ,
        Γκαραζόπορτα, Μπάρα, Κλειδαριά, Κλείδωμα, Ξεκλείδωμα, Λουκέτο, Σύρτης, Μάνταλο, Άνοιγμα, Άνοιξε, Ανοίγω,
        Θυροτηλέφωνο, Θυροτηλεόραση, Ενδοεπικοινωνία, Συναγερμός, ΣΥΝΑΓΕΡΜΟΣ, Αφόπλιση, Σειρήνα, Ασφάλεια, Πανικός"""

    @Test
    fun `greco`() {
        allDangerous(greek)
        allHarmless(
            """Πορτατίφ σαλονιού, Παράθυρο κουζίνας, Παράθυρα, Ρολό κουζίνας, Τέντα, Κουρτίνα, Τηλεόραση, Καληνύχτα,
            Θερμοσίφωνας, Κλιματιστικό, Διακόπτης διαδρόμου, Πλυντήριο, Πορτοκαλί φως""",
        )
    }

    private val russian = """Ворота, Воротами, Гаражные ворота, Калитка, Шлагбаум, Гараж, Замок, Замки, Электрозамок, Засов, Защёлка,
        Щеколда, Задвижка, Дверь, Дверной звонок, Входная дверь, Подъезд, Въезд, Люк, Ключ, Открыть, Открой, ОТКРЫТЬ,
        Приоткрыть, Отпереть, Разблокировать, Блокировка, Домофон, Сигнализация, Тревога, Охрана, Снять с охраны,
        Безопасность, Сирена, Паника, Сейф"""

    @Test
    fun `russo`() {
        allDangerous(russian)
        allHarmless(
            """Выключатель кухня, Включить свет, Выключить всё, Поворотный вентилятор, Штора спальня, Жалюзи, Рольставни,
            Розетка, Сохранить сцену, Спокойной ночи, Тёплый пол, Кондиционер, Телевизор, Стиральная машина, Окно, Ёлка""",
        )
    }

    @Test
    fun `cinese`() {
        allDangerous(
            """大门, 门, 車庫門, 车库, 车库门, 前门继电器, 道闸, 门锁, 智能锁, 開門, 解锁, 打开, 报警器, 警报, 警笛, 防盗, 安防, 撤防, 布防,
            对讲, 门禁, 门铃, 蜂鸣器, 紧急, 钥匙, 栏杆""",
        )
        allHarmless("客厅窗帘, 卧室插座, 晚安, 空调, 开关, 电视, 洗衣机, 风扇, 窗户, 书房, 走廊, 观影模式")
    }

    @Test
    fun `gli id in lettere latine di greco, russo e cinese`() {
        val risky = """pule_relay kagkeloporta gkaraz kleidaria ksekleidoma louketo surtes sunagermos seirena thura thurotelephono
            anoigma anoixe asphaleia oplise mpara vorota kalitka shlagbaum garazh zamok zasov zashchelka zadvizhka dver podezd
            vezd signalizatsiia trevoga okhrana domofon otkryt otkroi razblokirovat blokirovka kliuch liuk seif da_men che_ku
            men_suo suo bao_jing jing_bao fang_dao dao_zha an_fang che_fang bu_fang dui_jiang jin_ji yao_chi da_kai kellertur
            schiebetor eingangstur"""
        val names = risky.split(' ', '\n').filter { it.isNotBlank() }
        assertEquals(emptyList<String>(), names.filterNot { Words.dangerousId("switch.$it") })
        val quiet = """vykliuchatel_kukhnia povorot sokhranit_stsenu parathuro_kouzinas rolo_kouzinas ke_ting_chuang_lian
            wo_shi_cha_zuo temperatur kleiderschrank interruttore_corridoio proiettore presa_tv input_boolean media_player"""
        assertEquals(
            emptyList<String>(),
            quiet.split(' ', '\n').filter { it.isNotBlank() }.filter { Words.dangerousId("switch.$it") },
        )
    }

    @Test
    fun `un'eccezione vale per la parola intera, mai per come finisce o comincia`() {
        allHarmless("Motor, Rotor, Block, Clock, Glocke, Navigate, Indoor, Outdoor, Turm, Torre, Natur, Türkis, Ventilator")
        // Finiscono, o cominciano, come una parola che tiene il tasto: "Elektrotor" come "Rotor", "Clublock" come "Block".
        allDangerous("Elektrotor, Thermotor, Clublock, Stablegate, Maindoor, Torrelais, Saunatür, Türkeil, Türmagnet, Turnetz")
        assertTrue(Words.dangerousId("switch.saunatur"))
        // Una parola composta con un cancello o una porta, qualunque cosa abbia attaccata.
        val first = """Haupt Elektro Auto Alu Büro Metro Thermo Bau Neubau Umbau Zwei Gleis Sauna Veranda Loggia Wagen Funk Nord
            Kirchen Pferde Obst Automatik Kosmo Ga Mo Na Uni""".split(' ', '\n').filter { it.isNotEmpty() }
        val then = """summer modul verschluss sicherung poller servo pumpe offen oben nord regler vorne nachbar rampe mechanik
            keil kette kiste boden bolzen melder netz""".split(' ', '\n').filter { it.isNotEmpty() }
        val gates = first.flatMap { listOf("${it}tor", "${it}tür", "${it}türen", "${it}Tor") } + then.flatMap { listOf("Tor$it", "Tür$it") }
        // "Mo-tor" è un motore.
        assertEquals(listOf("Motor"), gates.filterNot(Words::dangerous))
    }

    /**
     * Un modo di scrivere in lettere latine: "ж=zh", prima le coppie di lettere ("ου=ou"). Accenti e "ъ" se ne vanno; й e ё,
     * che sono lettere, no.
     */
    private fun latin(name: String, letters: Map<String, String>): String {
        val bare = Normalizer.normalize(name.lowercase().replace("й", "\u0001").replace("ё", "\u0002"), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "").replace("\u0001", "й").replace("\u0002", "ё")
        val out = StringBuilder()
        var i = 0
        while (i < bare.length) {
            val pair = letters[bare.substring(i, minOf(i + 2, bare.length))]
            out.append(pair ?: letters[bare.substring(i, i + 1)] ?: bare[i])
            i += if (pair != null && i + 1 < bare.length) 2 else 1
        }
        return out.toString()
    }

    private fun letters(text: String) = text.split(' ', '\n').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

    @Test
    fun `i nomi russi e greci valgono anche in lettere latine, comunque le si scriva`() {
        val ru = letters(
            """а=a б=b в=v г=g д=d е=e ё=io ж=zh з=z и=i й=i к=k л=l м=m н=n о=o п=p р=r с=s т=t у=u ф=f х=kh ц=ts ч=ch ш=sh щ=shch
            ъ= ы=y ь= э=e ю=iu я=ia""",
        )
        val el = letters(
            """α=a β=b γ=g δ=d ε=e ζ=z η=e θ=th ι=i κ=k λ=l μ=m ν=n ξ=x ο=o π=p ρ=r σ=s ς=s τ=t υ=u φ=ph χ=kh ψ=ps ω=o""",
        )
        // Il primo modo è quello di Home Assistant, che negli id non ne ha altri.
        val ways = mapOf(
            "ru" to listOf(
                ru,
                ru + letters("ё=yo й=y х=h щ=sch ю=yu я=ya"),
                ru + letters("ё=jo й=j х=h ц=c щ=shh ъ=' ь=' ю=ju я=ja"),
                ru + letters("ё=e ж=j й=y х=x ц=c щ=sh ъ=y ы=i ю=yu я=ya"),
            ),
            "el" to listOf(
                el,
                el + letters("η=i υ=y φ=f χ=ch β=v ου=ou αυ=av ευ=ev ει=ei οι=oi μπ=b γγ=ng"),
                el + letters("η=i υ=i φ=f χ=h β=v ξ=ks ου=u αυ=af ευ=ef ει=i οι=i αι=e μπ=b ντ=d γκ=g γγ=g"),
                el + letters("η=h υ=y φ=f χ=x ξ=ks ω=w ου=ou"),
            ),
        )
        val risky = rows("dangerous.txt") + ("el" to lines(greek)) + ("ru" to lines(russian))
        // "Vor" in tedesco è "davanti", i "bares" in spagnolo sono bar, le "piles" in francese sono batterie e il "fil pilote"
        // è di un termosifone, "central" in quattro lingue è quello che sta in mezzo, Rigel è una stella.
        val common = setOf("vor", "bares", "piles", "pilote", "central", "central'", "rigel", "rigel'")
        val missed = risky.flatMap { (language, names) ->
            names.flatMap { name -> ways[language].orEmpty().map { latin(name, it) } }
        }.filterNot { it in common || Words.dangerous(it) }
        assertEquals("passano, e aprono", emptyList<String>(), missed)
        val ids = risky.flatMap { (language, names) -> ways[language]?.first()?.let { way -> names.map { latin(it, way) } }.orEmpty() }
        assertEquals(emptyList<String>(), ids.filterNot { Words.dangerousId("switch." + it.replace(' ', '_').replace('-', '_')) })
        // "Portatif" e "portokali", che in greco tengono il tasto, qui cominciano come una porta.
        val quiet = rows("harmless.txt").flatMap { (language, names) ->
            names.filterNot { it.lowercase().startsWith("πορτ") }.flatMap { name -> ways[language].orEmpty().map { latin(name, it) } }
        }
        assertEquals("perdono il tasto", emptyList<String>(), quiet.filter(Words::dangerous))
    }

    /** I nomi di un file che non hanno la risposta giusta. Una riga è "lingua: nome, nome"; "id" vuol dire entity_id. */
    private fun misjudged(file: String, dangerous: Boolean): List<String> = rows(file).flatMap { (language, names) ->
        names.filter { (if (language == "id") Words.dangerousId("switch.$it") else Words.dangerous(it)) != dangerous }
    }

    private fun rows(file: String): List<Pair<String, List<String>>> =
        javaClass.getResource("/door/$file")!!.readText().lines().filter { ": " in it && !it.startsWith("#") }
            .map { row -> row.substringBefore(": ") to lines(row.substringAfter(": ")) }
            .also { assertTrue(it.size > 50) }

    @Test
    fun `i nomi trovati cercando di farli passare`() = assertEquals(emptyList<String>(), misjudged("dangerous.txt", true))

    @Test
    fun `una casa qualunque tiene i suoi tasti`() = assertEquals(emptyList<String>(), misjudged("harmless.txt", false))

    @Test
    fun `quello che sembra una parola pericolosa e non lo è`() {
        allHarmless("Access point, Access Points piano 1, Key light, Summer mode, Drucker, Türkis, Tenda scorrevole, Volet battant")
        allHarmless("Точка доступа, openHASP cucina, Torretta prese, Torna a casa, Turbo, Turn off everything, Torneira")
        allHarmless("Outdoorsteckdose, OutdoorPlug, Indoor-Lüfter, Natürliches Licht, Lektüre")
        allDangerous("Outdoorgate, Outdoorlock, Outdoor Haustür")
        allDangerous("Access gate, Key, Summer, Drücker, Türklinke, Scorrevole, Vantail, Доступ, Tornello, Torlicht, Turnstile")
        allDangerous("Access point cancello, Summer mode Haustür, Tenda scorrevole garage")
        // Una frase innocua vale intera: "party" sì, "Partykeller" no.
        allHarmless("Summer party, Summer time, Open space, OpenWeatherMap")
        allDangerous("Summer Timer, Summer Partykeller, Summer Housedoor, Access pointer, Portafinestragarage, Key lighting")
        assertFalse(Words.dangerousId("switch.tochka_dostupa"))
        assertTrue(Words.dangerousId("switch.turfreigabe"))
    }

    @Test
    fun `i segni che non si vedono non nascondono niente`() {
        assertTrue(Words.dangerous("Can\u200Bcello"))
        assertTrue(Words.dangerous("can\u00ADcello"))
        assertTrue(Words.dangerous("Tu\u0308r"))
        assertTrue(Words.dangerous("ｇａｔｅ"))
        assertTrue(Words.dangerous("sérratura"))
        assertFalse(Words.dangerous(""))
        assertFalse(Words.dangerous(null))
        assertFalse(Words.dangerous("🔌 2"))
        assertTrue(Words.dangerous("🚪 porta"))
    }

    @Test
    fun `i domini di Home Assistant da soli non sono parole pericolose`() {
        assertEquals(emptyList<String>(), DOMAINS.filter { it != "lock" && it != "alarm_control_panel" }.filter { Words.dangerousId("$it.x") })
    }
}
