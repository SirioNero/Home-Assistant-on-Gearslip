package it.plancia.ha.door

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test
    fun `greco`() {
        allDangerous(
            """Πύλη, Πύλες, Καγκελόπορτα, Κάγκελα, Αυλόπορτα, Εξώπορτα, Πόρτα, ΠΟΡΤΑ, Πόρτες, Εξώθυρα, Θύρα, Γκαράζ,
            Γκαραζόπορτα, Μπάρα, Κλειδαριά, Κλείδωμα, Ξεκλείδωμα, Λουκέτο, Σύρτης, Μάνταλο, Άνοιγμα, Άνοιξε, Ανοίγω,
            Θυροτηλέφωνο, Θυροτηλεόραση, Ενδοεπικοινωνία, Συναγερμός, ΣΥΝΑΓΕΡΜΟΣ, Αφόπλιση, Σειρήνα, Ασφάλεια, Πανικός""",
        )
        allHarmless(
            """Πορτατίφ σαλονιού, Παράθυρο κουζίνας, Παράθυρα, Ρολό κουζίνας, Τέντα, Κουρτίνα, Τηλεόραση, Καληνύχτα,
            Θερμοσίφωνας, Κλιματιστικό, Διακόπτης διαδρόμου, Πλυντήριο, Πορτοκαλί φως""",
        )
    }

    @Test
    fun `russo`() {
        allDangerous(
            """Ворота, Воротами, Гаражные ворота, Калитка, Шлагбаум, Гараж, Замок, Замки, Электрозамок, Засов, Защёлка,
            Щеколда, Задвижка, Дверь, Дверной звонок, Входная дверь, Подъезд, Въезд, Люк, Ключ, Открыть, Открой, ОТКРЫТЬ,
            Приоткрыть, Отпереть, Разблокировать, Блокировка, Домофон, Сигнализация, Тревога, Охрана, Снять с охраны,
            Безопасность, Сирена, Паника, Сейф""",
        )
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

    /** I nomi di un file che non hanno la risposta giusta. Una riga è "lingua: nome, nome"; "id" vuol dire entity_id. */
    private fun misjudged(file: String, dangerous: Boolean): List<String> {
        val rows = javaClass.getResource("/door/$file")!!.readText().lines().filter { ": " in it && !it.startsWith("#") }
        assertTrue(rows.size > 50)
        return rows.flatMap { row ->
            val (language, names) = row.split(": ", limit = 2)
            lines(names).filter { (if (language == "id") Words.dangerousId("switch.$it") else Words.dangerous(it)) != dangerous }
        }
    }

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
