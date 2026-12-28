<p align="right"><a href="README.md">English</a> · <b>Italiano</b></p>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/readme/banner-dark.svg">
  <img src="docs/readme/banner-light.svg" width="100%" alt="Una casa su una riva e, oltre un ponte, lo schermo di un’auto e un telefono sull’altra. Delle luci vanno dalla casa agli schermi, e una torna indietro">
</picture>

<h1 align="center"><img src="docs/readme/icon.svg" alt="" width="44" height="44" align="top"> Plancia</h1>

<p align="center">
  <b>Il ponte tra il tuo Home Assistant e i tuoi schermi.</b><br>
  Le tue plance in auto con myCar, la tua casa nella ricerca di myGlass sul telefono.
</p>

<p align="center">Software libero (AGPL-3.0)&nbsp;· niente pubblicità, niente tracciamento&nbsp;· niente Google Play Services&nbsp;· impostazioni in nove lingue&nbsp;· Android&nbsp;8&nbsp;o&nbsp;successivo</p>

<p align="center">
  <a href="#installazione"><b>Installazione</b></a>&nbsp;&nbsp;·&nbsp;
  <a href="https://github.com/SirioNero/Plancia/releases/latest"><b>Scarica&nbsp;l’APK</b></a>&nbsp;&nbsp;·&nbsp;
  <a href="#cosa-passa-e-cosa-no">Cosa&nbsp;passa&nbsp;e&nbsp;cosa&nbsp;no</a>&nbsp;&nbsp;·&nbsp;
  <a href="#offri-un-liquore-a-binks">Offri&nbsp;un&nbsp;liquore&nbsp;a&nbsp;Binks</a>
</p>

## Il ponte

Da una parte c’è il tuo Home Assistant, dall’altra lo schermo dell’auto e il telefono. Plancia sta sul telefono con l’indirizzo e il token, e apre la strada:

- **in auto, con [myCar](https://github.com/SirioNero/MyCar)**: le tue plance vere, come le disegna Home Assistant;
- **sul telefono, con [myGlass](https://github.com/SirioNero/myGlass)**: la ricerca trova le stanze, le cose e chi è in casa.

myCar può prendere da Plancia il tuo account; a myGlass va solo quello che accendi tu, e mai il token: [cosa passa e cosa no](#cosa-passa-e-cosa-no).

myCar vuole Android 12 o successivo, myGlass&nbsp;Android&nbsp;13.

## In auto, con myCar

<p align="center"><img src="docs/screenshots/car-it.webp" width="100%" alt="Lo schermo di un’auto con myCar: il suo dock a sinistra, e una plancia di Home Assistant con soggiorno, cucina e camera, due luci accese"></p>

<p align="center"><i>myCar sullo schermo di un’auto, con Plancia a tutto schermo. La casa è inventata.</i></p>

[myCar](https://github.com/SirioNero/MyCar) è un’alternativa ad Android Auto per il telefono, con Plancia dentro di sé. Le tue plance si aprono a tutto schermo dalla griglia delle app, in una pagina accanto a quella della mappa o di fianco alla mappa stessa, collegate dall’inizio del viaggio e tenute caricate. Le disegna Home Assistant stesso: stesse schede, stesse viste, stesso tema del browser.

- **Niente da riscrivere.** Con Plancia impostata sul telefono, myCar prende il suo account: gli indirizzi, il token, la plancia che si apre per prima e la dimensione. Plancia lo dà solo a myCar, e ogni volta ne controlla la firma.
- **Anche con Tailscale.** Per collegarsi all’auto senza fili myCar resta fuori dalla VPN; Plancia, che ci sta dentro, apre per myCar le connessioni verso Home Assistant, e solo verso gli indirizzi scritti in Plancia.
- **Se myCar da sola non arriva a Home Assistant**, al suo posto in auto c’è l’app Plancia, per il resto del viaggio.

**Con [Gearslip](https://github.com/twinksoftware/Gearslip)** è l’app Plancia a mostrare le tue plance sullo schermo dell’auto: in auto apri Gearslip, e Plancia è tra le app.

<details>
<summary><b>L’app Plancia in auto: la plancia e il suo menu</b></summary>

Plancia mostra le tue plance di Home Assistant vere, a tutto schermo, esattamente come le vedi nel browser o nell’app ufficiale: stesse schede, stesse viste, stesso tema. Le disegna Home Assistant stesso: Plancia ne apre il frontend sulla superficie che myCar o Gearslip presta alle app con mappa e lo autentica con il tuo token, così non chiede mai il login.

- **La plancia** occupa tutto lo schermo. Si toccano le schede come sul telefono e si scorre col dito.
- **Il menu** compare da sinistra: si apre con il pulsante ☰ di Home Assistant, in alto a sinistra, oppure con il ☰ di Plancia in alto a destra (Gearslip lo sbiadisce quando non si tocca lo schermo). Elenca le plance nello stesso ordine della barra laterale di Home Assistant, comprese Energia, Mappa, Attività e Cronologia. Se ne sceglie una e il menu si chiude mostrandola. Anche un tocco sulla plancia accanto al menu lo chiude.
- **Plancia predefinita** (nel menu) è la plancia che si apre salendo in auto. Finché non la scegli è quella che Home Assistant apre da solo.
- **Dimensione** (nel menu) ingrandisce o rimpicciolisce la plancia, dal 60% al 150%: più grande si legge meglio alla guida, più piccola ci stanno più schede in una volta.
- **Ricarica la plancia** ricarica la pagina da capo.
- **Indietro** chiude un dialogo o esce da una sottovista.

</details>

## Sul telefono, con myGlass

<p align="center"><img src="docs/screenshots/myglass-it.webp" width="400" alt="La parola cucina porta la stanza: una barra per le luci, una per la musica che suona, una tessera per ogni cosa, e la lampada dell’isola, tenuta premuta, con una barra sua al 20%"></p>

<p align="center"><i>myGlass: scrivi cucina, e arriva la cucina; tieni premuta una lampada, e ha una barra sua.</i></p>

[myGlass](https://github.com/SirioNero/myGlass) è una Home per Android, e attraverso Plancia la sua ricerca conosce la tua casa. Scrivi una stanza, e arrivano le luci, la musica e tutto quello che c’è; scrivi un nome e, se lo permetti, vedi chi è in casa.

- **Un tocco** per luci, ventilatori, tapparelle, lettori e aspirapolvere.
- **Un secondo tocco**, e un interruttore loro in Plancia, per prese, clima, scene, script e pulsanti.
- **Mai un tasto** per porte, cancelli, garage, serrature e allarmi.
- **Quello che scrivi, nei tuoi elenchi**: le parole della ricerca possono diventare una voce della lista della spesa, o di un altro elenco del tuo Home Assistant, con un tocco sulla riga che ne dice il nome.

È spento finché non lo accendi nelle impostazioni di Plancia, dove, se myGlass è sul telefono, ci sono fino a cinque interruttori. Da myGlass 0.6 la ricerca trova le cose di casa; stanze e persone vogliono myGlass 0.7, gli elenchi myGlass 0.9. myGlass non arriva a casa dalla rete e non vede mai i tuoi indirizzi né il tuo token, e quello che scrivi nella sua ricerca arriva a Plancia solo quando tocchi la riga di un elenco.

## Cosa passa e cosa no

**Il token** resta nelle preferenze private di Plancia sul telefono e, con gli indirizzi, va nel backup di Android e nel passaggio a un telefono nuovo, se li usi. Da Plancia va al tuo Home Assistant e a nessun altro sito: per provare la connessione, per le pagine in auto e quando myGlass chiede qualcosa. Va a myCar, col resto dell’account, quando myCar lo chiede. Non va mai a myGlass, a Gearslip o a un’altra app.

**Chi può chiedere**: myGlass, per l’elenco della casa, i comandi e quello che scrivi nei tuoi elenchi; myCar, per l’account e per le sue connessioni verso Home Assistant quando resta fuori da Tailscale. Nessun altro: Plancia controlla ogni volta il nome del pacchetto e la firma dell’app che chiede, e su Android 8 non risponde a nessuno. Un’eccezione, solo in `Plancia-debug.apk`, per le prove: quelle connessioni le apre anche per la build di prova di myCar, `io.github.sirionero.mycar.dev`, dal solo nome, anche su Android 8. Vanno comunque solo verso gli indirizzi del tuo Home Assistant, e Plancia non ci mette il token. `Plancia-debug.apk` è anche una build di debug: un computer a cui hai permesso il debug USB ne legge i dati, token compreso.

**Lo schermo dell’auto**: `Plancia-debug.apk` disegna le tue plance, con l’accesso già fatto, per qualunque app faccia da schermo di un’auto, e ne prende i tocchi; `Plancia-release.apk` solo per myCar e per Gearslip ufficiale.

**Con myGlass** passa solo quello che permettono i cinque interruttori:

- **myGlass può trovare le cose di casa e comandare luci, ventilatori, tapparelle, lettori e aspirapolvere.** Plancia dà a myGlass un elenco con nomi, stanze e stati. Resta sul telefono, e Plancia cancella la sua copia quando spegni l’interruttore o salvi di nuovo le impostazioni. Una luce che si abbassa ha una barra, e così il volume di un lettore; le luci di una stanza si accendono, si spengono o si regolano insieme, con un comando solo.
- **Anche prese, clima, scene, script e pulsanti.** Possono fare qualsiasi cosa tu abbia programmato in Home Assistant, anche aprire un cancello o togliere l’allarme: per questo hanno un interruttore loro, e in myGlass chiedono un secondo tocco.
- **Anche con l’indirizzo http://**, che c’è solo se nessuno degli indirizzi salvati comincia con `https://`. Con `http://` il token viaggia in chiaro, e su un’altra rete a quell’indirizzo può rispondere qualcun altro: accendilo solo se quell’indirizzo si raggiunge soltanto da casa tua o dalla tua VPN. Anche acceso, Plancia non lo usa mai per myGlass sulla sola rete mobile. Se c’è un indirizzo `https://`, quello che chiede myGlass passa solo da lì.
- **Anche dove sono le persone di casa.** Acceso, myGlass riceve di ogni persona di Home Assistant se è a casa o fuori, in che zona e da quando, e la posizione se Home Assistant ce l’ha, per dirti dov’è e darti la strada con l’app delle mappe. Spento, myGlass riceve solo i nomi. Nella sua copia Plancia tiene solo se è a casa o fuori: zona, da quando e posizione restano in memoria, e la posizione si dimentica quando spegni l’interruttore. myGlass dimentica tutto dieci minuti dopo la tua ultima ricerca. Una persona non si comanda mai.
- **myGlass può scrivere nei tuoi elenchi.** Acceso, quello che scrivi nella ricerca di myGlass può diventare una voce di uno degli elenchi di Home Assistant, come quello della spesa o uno che si sincronizza con gli altri tuoi dispositivi, ma solo quando tocchi la riga che dice in quale elenco va: quel testo, una volta, in quell’elenco, e nient’altro. Mentre scrivi non parte niente. Si propongono solo gli elenchi che prendono una voce nuova; Plancia li legge da Home Assistant quando myGlass li chiede, e non ne tiene una copia. Dice che la voce è scritta solo quando la vede nell’elenco; se non la vede in tempo lo dice, e per un minuto non manda di nuovo la stessa voce allo stesso elenco, così un secondo tocco non la scrive mai due volte. Subito dopo “Annulla” in myGlass può toglierla dall’elenco, quella voce e nessun’altra, se è ancora com’era: per questo Plancia tiene in memoria per un minuto quale voce era, mai il testo. Plancia non mette mai il testo in un log, in un file o nel messaggio di un errore; Home Assistant, come per ogni azione, lo segna anche nella sua cronologia per i giorni che la tiene (di solito 10): “Annulla” toglie la voce dall’elenco, non da lì. Un’automazione che parte quando si aggiunge una voce parte anche così.

Quello che Plancia riconosce come un modo di entrare in casa è nell’elenco, ma da lì non si comanda, comunque siano gli interruttori:

- quello che per Home Assistant è una porta, un cancello, un garage, una serratura o un allarme, e tutto quello che fa parte dello stesso dispositivo, anche una luce;
- tapparelle, prese, scene e il resto, se il nome, il dispositivo, la stanza o l’id ha una parola come “cancello”, “garage”, “porta”, “serratura” o “allarme”, in una qualsiasi delle nove lingue. Per luci, ventilatori, lettori e aspirapolvere conta solo se il nome dice che aprono qualcosa o che ne sono il relè, come “Apricancello” o “Relè cancello”;
- le saracinesche di un negozio;
- gruppi e scene, se Home Assistant dice che dentro c’è una di queste cose.

Cosa fa uno script o un pulsante con un nome qualunque, però, non lo può sapere nessuno: se apre il cancello, col secondo interruttore acceso lo apre anche da myGlass.

Se in Home Assistant sposti una cosa in un’altra stanza, o la nascondi, l’elenco lo sa entro un’ora, o appena salvi di nuovo le impostazioni. Prima di comandare una tapparella, una presa o una scena, però, Plancia ricontrolla dove sta e di cosa fa parte, e prima delle luci di una stanza quali ci sono, a meno che non l’abbia fatto da meno di un minuto.

Sotto gli interruttori c’è com’è andata l’ultima lettura e l’ultimo comando, e l’ultima voce se ne hai scritta una. Quello che scrivi nella ricerca arriva a Plancia solo col quinto interruttore acceso, e solo quando tocchi la riga di un elenco: allora va, come l’hai scritto, in quell’elenco. Plancia non ne tiene una copia; la cronologia di Home Assistant sì, come per ogni azione.

## Installazione

1. Dalla pagina [Releases](../../releases) scarica `Plancia-release.apk` sul telefono e installalo. Android chiede di consentire l’installazione di app sconosciute; Play Protect può avvisare che l’app non è nota.
2. Apri Plancia sul telefono, scegli la lingua in alto (inglese, italiano, spagnolo, tedesco, francese, portoghese, greco, russo o cinese; finché non scegli è in inglese) e inserisci:
   - l’indirizzo di casa di Home Assistant, per esempio `http://homeassistant.local:8123`;
   - l’indirizzo da fuori casa (vedi sotto);
   - un token di accesso a lungo termine (profilo utente in Home Assistant, scheda Sicurezza).

   Premi “Salva e prova la connessione”.
3. Con myCar non c’è altro da fare: se myCar non ha ancora un Home Assistant suo, prende da sola l’account di Plancia. Con Gearslip, aprilo in auto: Plancia è tra le app.

Per ricevere gli aggiornamenti in automatico, aggiungi `https://github.com/SirioNero/Plancia` a [Obtainium](https://github.com/ImranR98/Obtainium) e come filtro degli APK metti `Plancia-release`. Ogni release ha il nome della versione dell’app (`v0.1.N`), così Obtainium capisce quando c’è un aggiornamento.

`Plancia-release.apk` è quello da usare tutti i giorni, con myCar, con myGlass e con Gearslip ufficiale. `Plancia-debug.apk` serve per le prove: accetta come schermo dell’auto qualunque app, anche un Gearslip compilato da te, apre le connessioni anche per la build di prova di myCar, e un computer a cui hai permesso il debug USB ne legge i dati, token compreso.

**Se hai `Plancia-debug.apk`**, installaci sopra `Plancia-release.apk`, senza disinstallare: la firma è la stessa e le impostazioni restano. In Obtainium cambia il filtro degli APK da `debug` a `Plancia-release`.

## Fuori casa

In auto il telefono usa la rete mobile, quindi l’indirizzo di casa non risponde. Plancia prova prima quello di casa e poi quello remoto. Serve uno di questi:

- Home Assistant Cloud (Nabu Casa): `https://<id>.ui.nabu.casa`;
- una VPN sul telefono (WireGuard, Tailscale) e l’indirizzo di Home Assistant raggiungibile attraverso di essa.

Evita un indirizzo remoto in `http://` senza VPN: il token viaggerebbe in chiaro.

Con myCar, che ha Plancia dentro di sé: per collegarsi all’auto senza fili myCar va lasciata fuori da Tailscale (dentro una VPN Android non le dà il Wi-Fi dell’auto), e allora da sola non raggiunge un Home Assistant sulla tua tailnet. Plancia, dentro Tailscale, apre quelle connessioni per myCar, e solo verso l’Home Assistant configurato qui: a chi risponde è in [Cosa passa e cosa no](#cosa-passa-e-cosa-no). Usa lo stesso indirizzo in tutte e due.

## Se qualcosa non va

- **Lo schermo resta scuro o la pagina non si carica.** La plancia gira in Android System WebView: aggiornala dal Play Store (o dallo store del tuo telefono). Se Home Assistant risponde con un errore, il messaggio compare sullo schermo dell’auto; toccalo per riprovare.
- **Gearslip dice “host not accepted”.** `Plancia-release.apk` accetta solo myCar o Gearslip ufficiale. Con un Gearslip compilato da te, metti il suo digest in `res/values/arrays.xml` e compila Plancia, oppure usa `Plancia-debug.apk`, che accetta qualsiasi host.
- **Log utili**: `adb logcat -s Plancia CarApp.Val`.

## Limiti

- Funziona in myCar e in Gearslip. Android Auto ufficiale non permette a un’app domotica di disegnare la propria vista: lì i template con superficie sono riservati alle app di navigazione.
- Gearslip passa tocchi, scorrimenti e lanci, non i tocchi grezzi: la pressione prolungata e lo zoom con due dita non arrivano alla plancia. Per la dimensione c’è **Dimensione**.
- In auto non c’è una tastiera per la pagina, quindi nei campi di testo (ricerca, Assist) non si può scrivere.
- In myGlass una cosa ha un tasto alla volta. Una tapparella ferma a metà per Home Assistant è aperta, quindi da lì si può solo chiudere; se Home Assistant non ne conosce la posizione, il tasto non c’è.
- Il menu dell’app Plancia in auto per ora è in italiano; le impostazioni sul telefono sono in nove lingue.

## Compilare

Ogni push compila l’app su GitHub Actions. Sul ramo `main`, se è configurato il secret `PLANCIA_KEYSTORE` (la chiave di firma in base64), pubblica anche una release con i due APK, dopo averne controllato il certificato; gli altri rami e le pull request vengono compilati solo per controllo, senza quella chiave.

In locale: apri la cartella in Android Studio e premi Run. Senza `app/plancia.keystore` l’app viene firmata con la chiave di debug del proprio computer. I test del pacchetto `door` (`app/src/test`) hanno bisogno di JUnit 4, che non è ancora tra le dipendenze del progetto: il workflow non li fa girare.

## Contribuire

Segnalazioni e pull request sono benvenute, soprattutto da chi prova Plancia in auto con impianti Home Assistant diversi. Quando segnali un problema indica il modello di auto o di autoradio, la versione di myCar o di Gearslip e quella di Home Assistant, e cosa vedi sullo schermo.

- `data/HaClient.kt`: Connessione WebSocket a Home Assistant
- `data/HaRepository.kt`: Quale indirizzo risponde (casa o remoto), plance, riconnessione
- `data/Panels.kt`: Le plance nell’ordine della barra laterale di Home Assistant
- `data/AccountProvider.kt`: L’account per myCar: indirizzi, token, plancia e dimensione, solo a myCar, dalla firma
- `data/MyCarBridge.kt`: Le connessioni verso Home Assistant per myCar quando resta fuori da Tailscale
- `car/web/DashboardDisplay.kt`: Il frontend di Home Assistant sulla superficie dell’auto: display virtuale, WebView, accesso, tocchi e scorrimento
- `car/web/PageScripts.kt`: Il JavaScript aggiunto alla pagina: barra laterale nascosta, pulsante ☰, scorrimento
- `car/screens/`: Le schermate in auto: plancia a tutto schermo, menu, plancia predefinita, dimensione
- `door/`: Quello che può chiedere myGlass: chi è (`Door.kt`), cosa si comanda (`Table.kt`, `Listing.kt`), le parole che tolgono il tasto (`Words.kt`), il dialogo con Home Assistant (`House.kt`, `Talk.kt`), gli elenchi e le loro voci (`Lists.kt`)
- `phone/SettingsActivity.kt`: La schermata di configurazione sul telefono
- `phone/BinksCard.kt`: Un liquore per Binks: Bitcoin e Lightning, in fondo alle impostazioni

## Offri un liquore a Binks

<p align="center">
  <img src="docs/pour-binks-a-sake.svg" alt="Offri un liquore a Binks: un codice QR per Bitcoin e uno per Lightning" width="820">
</p>

Plancia è un’app gratuita, senza pubblicità e senza tracciamento. Offri un liquore a Binks per sostenere il progetto.

**Bitcoin**: manda quanto vuoi a questo indirizzo dal tuo portafoglio Bitcoin.

```
bc1qu8q2sc5kuccjj3zpzzfpj85xn7szp73nae9xlx
```

**Lightning**: manda quanto vuoi a questa offerta da un portafoglio Lightning che legge le offerte BOLT12. La stessa offerta vale ogni volta.

```
lno1pgqppmsrse80qf0aara4slvcjxrvu6j2rp5ftmjy4yntlsmsutpkvkt6878s8qcdajhkvvql4u7uzy3kprze6scetxlelt6zsez7cvr9gu8r5hv8qgp5lxfp2qmwy5p2373s6v2uk3qhf37j7jswy4attxwv4guvjpwwlygqx0zjdyg56psvp2dp85030cva49xwpu2kzy42jv4qemts386yhdfe8673xfvhmv20c9pqq96lxfjht0gmjwrsx6lesqazfguy0w8d4py64upykyrhc9tp950tqlhmvej3xqcnet5pqqedmqpphys3at8e8tsj4sm6p0ejgm0q6h3sn8ha7gl6vqhxcp6e2n2ehz3qq2afrj9kmuych7gdjwkr4uvq
```

Nell’app è in fondo alle impostazioni: Bitcoin e Lightning, ognuno coi tasti per aprire il tuo portafoglio o copiarlo.

## Licenza

Copyright (C) 2026 SirioNero. Plancia è software libero con licenza [AGPL-3.0](LICENSE).
