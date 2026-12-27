# Plancia

[English](#english) | [Italiano](#italiano)

## English

Home Assistant on your car screen, through [Gearslip](https://github.com/twinksoftware/Gearslip).

Plancia shows your real Home Assistant dashboards, full screen, exactly as they look in the browser or in the official app: same cards, same views, same theme. Home Assistant draws them itself; Plancia puts its frontend on the surface Gearslip lends to map apps and signs it in with your token, so it never asks you to log in.

The phone settings screen is available in nine languages; the in-car menu is in Italian for now.

### Getting around

- **The dashboard** fills the screen. Tap the cards as you would on the phone, and swipe to scroll.
- **The menu** slides in from the left: open it with Home Assistant’s own ☰ button at the top left, or with Plancia’s ☰ at the top right (Gearslip fades it out when you don’t touch the screen). It lists your dashboards in the same order as Home Assistant’s sidebar, including Energy, Map, Activity and History. Pick one and the menu closes on it. Tapping the dashboard beside the menu closes it too.
- **Plancia predefinita** (Default dashboard, in the menu) is the dashboard that opens when you get in the car. Until you pick one, it’s the one Home Assistant opens on its own.
- **Dimensione** (Size, in the menu) makes the dashboard bigger or smaller, from 60% to 150%: bigger reads better while driving, smaller fits more cards.
- **Ricarica la plancia** (Reload) reloads the page from scratch.
- **Back** closes a dialog or leaves a subview.

### Installation

1. From the [Releases](../../releases) page, download `Plancia-debug.apk` to your phone and install it. Android asks you to allow installing unknown apps; Play Protect may warn that the app is unknown.
2. Open Plancia on your phone, pick your language at the top (English, Italian, Spanish, German, French, Portuguese, Greek, Russian or Chinese; English until you choose) and enter:
   - your Home Assistant address at home, for example `http://homeassistant.local:8123`;
   - the address to use away from home (see below);
   - a long-lived access token (your Home Assistant user profile, Security tab).
   Tap “Salva e prova la connessione” (Save and test connection).
3. In the car, open Gearslip: Plancia appears among the apps.

To get updates automatically, add `https://github.com/SirioNero/Home-Assistant-on-Gearslip` to [Obtainium](https://github.com/ImranR98/Obtainium) and set the APK filter to `debug`. Each release is named after the app version (`v0.1.N`), so Obtainium can tell when an update is out.

`Plancia-release.apk` is identical, but only accepts the official Gearslip or myCar as the car screen: it’s the safer choice once you’ve checked that everything works. Both versions share the same signature, so you can switch between them without uninstalling.

### Away from home

In the car your phone is on mobile data, so the home address doesn’t respond. Plancia tries the home address first, then the remote one. You need one of these:

- Home Assistant Cloud (Nabu Casa): `https://<id>.ui.nabu.casa`;
- a VPN on the phone (WireGuard, Tailscale) and a Home Assistant address reachable through it.

Avoid a plain `http://` remote address without a VPN: your token would travel unencrypted.

With myCar, which has Plancia built in: to connect to the car wirelessly, myCar has to be left out of Tailscale (inside a VPN, Android keeps it off the car’s Wi-Fi), and then it can’t reach a Home Assistant on your tailnet by itself. Plancia, inside Tailscale, opens those connections for myCar: only for myCar, checked by its signature, and only to the Home Assistant set up here. Use the same address in both.

### Searching from myGlass

[myGlass](https://github.com/SirioNero/myGlass) is a Home screen by the same author, and it never reaches your home over the network. From myGlass 0.6, its search can find the things in your home and control some of them; rooms, with their lights and music, and the people in your home come with myGlass 0.7, and with myGlass 0.9 what you type can become an item in one of your lists. Plancia is the one that talks to Home Assistant: myGlass never sees your addresses or your token.

It’s off until you turn it on in Plancia’s settings, where five switches appear if myGlass is on the phone:

- **myGlass can find the things in your home and control lights, fans, blinds, media players and vacuums.** Plancia gives myGlass a list with names, rooms and states. It stays on the phone, and Plancia deletes its copy when you turn the switch off or save the settings again. A light that dims has a bar, and so does the volume of a media player; the lights of a room go on, off or to a level together, with one command.
- **Also plugs, climate, scenes, scripts and buttons.** They can do anything you have set up in Home Assistant, even open a gate or turn off the alarm: that’s why they have a switch of their own, and in myGlass they ask for a second touch.
- **Also with the http:// address**, which is there only if none of the saved addresses starts with `https://`. With `http://` the token travels unencrypted, and on another network someone else may answer at that address: turn it on only if the address can be reached only from your home or through your VPN. Even then, Plancia never uses it for myGlass on mobile data alone. If there is an `https://` address, what myGlass asks for goes only there.
- **Also where the people in your home are.** With it on, for each person in Home Assistant myGlass gets whether they are at home or away, the zone they are in and since when, and their position if Home Assistant has one, to show where they are and give you the way there with your maps app. With it off, myGlass gets only their names. In its copy Plancia keeps only whether they are at home or away: the zone, since when and the position stay in memory, and the position is forgotten when you turn the switch off. myGlass forgets all of it ten minutes after your last search. A person is never controlled.
- **myGlass can write in your lists.** With it on, what you type in myGlass’s search can become an item in one of your Home Assistant to-do lists, like the shopping list or one that syncs with your other devices, but only when you touch the line that names that list: that text, once, to that list, and nothing else. Nothing goes while you type. Only the lists that can take a new item are offered; Plancia reads them from Home Assistant when myGlass asks, and keeps no copy. It says the item is written only when it sees it in the list; if it doesn’t see it in time it says so, and for a minute it doesn’t send the same item to the same list again, so that a second touch never writes it twice. Right after, “Undo” in myGlass can take it out of the list, that item and no other, if it is still as it was written: for that Plancia keeps in memory, for a minute, which item it was, never the text. Plancia never puts the text into a log, a file or an error message; Home Assistant, as with every action, also notes it in its history, which it usually keeps for 10 days: “Undo” takes it out of the list, not out of the history. An automation that starts when an item is added starts this way too.

What Plancia recognizes as a way into your home is in the list, but can’t be controlled from there, whatever the switches say:

- what Home Assistant knows as a door, a gate, a garage, a lock or an alarm, and everything that belongs to the same device, even a light;
- blinds, plugs, scenes and the rest, if the name, the device, the room or the id has a word like “gate”, “garage”, “door”, “lock” or “alarm”, in any of the nine languages. For lights, fans, media players and vacuums it only counts if the name says they open something or are its relay, like “Gate opener” or “Gate relay”;
- the shutters of a shop;
- groups and scenes, if Home Assistant says that one of these things is inside.

Nobody can tell what a script or a button with an ordinary name does, though: if it opens the gate, with the second switch on it opens it from myGlass too.

If you move something to another room in Home Assistant, or hide it, the list shows it within an hour, or as soon as you save the settings again. Before controlling a blind, a plug or a scene, though, Plancia checks again where it is and what it belongs to, and before the lights of a room, which lights are in it, unless it did so less than a minute ago.

Below the switches you can see how the last reading and the last command went, and the last item if you have written one. Only myGlass gets an answer: Plancia checks its package name and its signature every time, and on Android 8 it answers no one. What you type in the search reaches Plancia only with the fifth switch on, and only when you touch the line of a list: then it goes, as you typed it, to that list. Plancia keeps no copy of it; Home Assistant’s history does, as for every action.

### Troubleshooting

- **The screen stays dark or the page doesn’t load.** The dashboard runs in Android System WebView: update it from the Play Store (or your phone’s app store). If Home Assistant answers with an error, the message shows on the car screen; tap it to try again.
- **Gearslip says “host not accepted”.** The debug build accepts any host; the release build accepts only the official Gearslip or myCar. If you built Gearslip yourself, put its digest in `res/values/arrays.xml`.
- **Useful logs**: `adb logcat -s Plancia CarApp.Val`.

### Limitations

- It works on Gearslip. Official Android Auto doesn’t let a smart home app draw its own view: there, templates with a surface are reserved for navigation apps.
- Gearslip passes taps, swipes and flings, not raw touches: long presses and pinch zoom don’t reach the dashboard. Use **Dimensione** for the size.
- The car has no keyboard for the page, so text fields (search, Assist) can’t be typed into.
- The token stays in the app’s private preferences on the phone, and only goes to your Home Assistant pages: Plancia opens no other site. It’s the same when myGlass asks for something: the token goes to your Home Assistant, never to myGlass.
- In myGlass a thing has one button at a time. A blind that stopped halfway is open for Home Assistant, so from there you can only close it; if Home Assistant doesn’t know its position, there’s no button.

### Building

Every push builds the app on GitHub Actions. On the `main` branch, if the `PLANCIA_KEYSTORE` secret (the signing key, base64-encoded) is set, it also publishes a release with both APKs, after checking their certificate; other branches and pull requests are built only as a check, without that key.

Locally: open the folder in Android Studio and press Run. Without `app/plancia.keystore`, the app is signed with your computer’s debug key. The tests of the `door` package (`app/src/test`) need JUnit 4, which is not among the project’s dependencies yet: the workflow doesn’t run them.

### Contributing

Bug reports and pull requests are welcome, especially from people trying Plancia in their car with different Home Assistant setups. When you report a problem, include your car or head unit model, your Gearslip and Home Assistant versions, and what you see on the screen.

| File | What it contains |
|---|---|
| `data/HaClient.kt` | WebSocket connection to Home Assistant |
| `data/HaRepository.kt` | Which address answers (home or remote), dashboards, reconnection |
| `data/Panels.kt` | The dashboards in the order of Home Assistant’s sidebar |
| `car/web/DashboardDisplay.kt` | The Home Assistant frontend on the car surface: virtual display, WebView, sign-in, taps and scrolling |
| `car/web/PageScripts.kt` | The JavaScript added to the page: hidden sidebar, ☰ button, scrolling |
| `car/screens/` | The in-car screens: full-screen dashboard, menu, default dashboard, size |
| `door/` | What myGlass can ask: who it is (`Door.kt`), what can be controlled (`Table.kt`, `Listing.kt`), the words that take a button away (`Words.kt`), the conversation with Home Assistant (`House.kt`, `Talk.kt`), the lists and their items (`Lists.kt`) |
| `phone/SettingsActivity.kt` | The settings screen on the phone |
| `phone/BinksCard.kt` | A sake for Binks: Bitcoin and Lightning, at the bottom of the settings |

### Pour Binks a sake

<p align="center">
  <img src="docs/pour-binks-a-sake.svg" alt="Pour Binks a sake: a QR code for Bitcoin and one for Lightning" width="820">
</p>

Plancia is a free app, with no ads and no tracking. Pour Binks a sake to support the project.

**Bitcoin**: send any amount to this address from your Bitcoin wallet.

```
bc1qu8q2sc5kuccjj3zpzzfpj85xn7szp73nae9xlx
```

**Lightning**: send any amount to this offer from a Lightning wallet that reads BOLT12 offers. The same offer works every time.

```
lno1pgqppmsrse80qf0aara4slvcjxrvu6j2rp5ftmjy4yntlsmsutpkvkt6878s8qcdajhkvvql4u7uzy3kprze6scetxlelt6zsez7cvr9gu8r5hv8qgp5lxfp2qmwy5p2373s6v2uk3qhf37j7jswy4attxwv4guvjpwwlygqx0zjdyg56psvp2dp85030cva49xwpu2kzy42jv4qemts386yhdfe8673xfvhmv20c9pqq96lxfjht0gmjwrsx6lesqazfguy0w8d4py64upykyrhc9tp950tqlhmvej3xqcnet5pqqedmqpphys3at8e8tsj4sm6p0ejgm0q6h3sn8ha7gl6vqhxcp6e2n2ehz3qq2afrj9kmuych7gdjwkr4uvq
```

In the app it is at the bottom of the settings: Bitcoin and Lightning, each with buttons to open your wallet or copy it.

## Italiano

Home Assistant sullo schermo dell’auto, tramite [Gearslip](https://github.com/twinksoftware/Gearslip).

Plancia mostra le tue plance di Home Assistant vere, a tutto schermo, esattamente come le vedi nel browser o nell’app ufficiale: stesse schede, stesse viste, stesso tema. Le disegna Home Assistant stesso: Plancia ne apre il frontend sulla superficie che Gearslip presta alle app con mappa e lo autentica con il tuo token, così non chiede mai il login.

### Come si naviga

- **La plancia** occupa tutto lo schermo. Si toccano le schede come sul telefono e si scorre col dito.
- **Il menu** compare da sinistra: si apre con il pulsante ☰ di Home Assistant, in alto a sinistra, oppure con il ☰ di Plancia in alto a destra (Gearslip lo sbiadisce quando non si tocca lo schermo). Elenca le plance nello stesso ordine della barra laterale di Home Assistant, comprese Energia, Mappa, Attività e Cronologia. Se ne sceglie una e il menu si chiude mostrandola. Anche un tocco sulla plancia accanto al menu lo chiude.
- **Plancia predefinita** (nel menu) è la plancia che si apre salendo in auto. Finché non la scegli è quella che Home Assistant apre da solo.
- **Dimensione** (nel menu) ingrandisce o rimpicciolisce la plancia, dal 60% al 150%: più grande si legge meglio alla guida, più piccola ci stanno più schede in una volta.
- **Ricarica la plancia** ricarica la pagina da capo.
- **Indietro** chiude un dialogo o esce da una sottovista.

### Installazione

1. Dalla pagina [Releases](../../releases) scarica `Plancia-debug.apk` sul telefono e installalo. Android chiede di consentire l’installazione di app sconosciute; Play Protect può avvisare che l’app non è nota.
2. Apri Plancia sul telefono, scegli la lingua in alto (inglese, italiano, spagnolo, tedesco, francese, portoghese, greco, russo o cinese; finché non scegli è in inglese) e inserisci:
   - l’indirizzo di casa di Home Assistant, per esempio `http://homeassistant.local:8123`;
   - l’indirizzo da fuori casa (vedi sotto);
   - un token di accesso a lungo termine (profilo utente in Home Assistant, scheda Sicurezza).
   Premi “Salva e prova la connessione”.
3. In auto apri Gearslip: Plancia compare tra le app.

Per ricevere gli aggiornamenti in automatico, aggiungi `https://github.com/SirioNero/Home-Assistant-on-Gearslip` a [Obtainium](https://github.com/ImranR98/Obtainium) e come filtro degli APK metti `debug`. Ogni release ha il nome della versione dell’app (`v0.1.N`), così Obtainium capisce quando c’è un aggiornamento.

`Plancia-release.apk` è identica ma accetta come schermo dell’auto solo Gearslip ufficiale o myCar: è la scelta più prudente una volta verificato che tutto funziona. Le due versioni hanno la stessa firma, quindi si può passare dall’una all’altra senza disinstallare.

### Fuori casa

In auto il telefono usa la rete mobile, quindi l’indirizzo di casa non risponde. Plancia prova prima quello di casa e poi quello remoto. Serve uno di questi:

- Home Assistant Cloud (Nabu Casa): `https://<id>.ui.nabu.casa`;
- una VPN sul telefono (WireGuard, Tailscale) e l’indirizzo di Home Assistant raggiungibile attraverso di essa.

Evita un indirizzo remoto in `http://` senza VPN: il token viaggerebbe in chiaro.

Con myCar, che ha Plancia dentro di sé: per collegarsi all’auto senza fili myCar va lasciata fuori da Tailscale (dentro una VPN Android non le dà il Wi-Fi dell’auto), e allora da sola non raggiunge un Home Assistant sulla tua tailnet. Plancia, dentro Tailscale, apre quelle connessioni per myCar: solo per myCar, controllandone la firma, e solo verso l’Home Assistant configurato qui. Usa lo stesso indirizzo in tutte e due.

### Cercare da myGlass

[myGlass](https://github.com/SirioNero/myGlass) è una schermata Home dello stesso autore, e non arriva a casa dalla rete. Da myGlass 0.6 la sua ricerca può trovare le cose di casa e comandarne alcune; le stanze, con le loro luci e la musica, e le persone di casa arrivano con myGlass 0.7, e con myGlass 0.9 quello che scrivi può diventare una voce di uno dei tuoi elenchi. A parlare con Home Assistant è Plancia: myGlass non vede né gli indirizzi né il token.

È spento finché non lo accendi nelle impostazioni di Plancia, dove, se myGlass è sul telefono, ci sono cinque interruttori:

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

Sotto gli interruttori c’è com’è andata l’ultima lettura e l’ultimo comando, e l’ultima voce se ne hai scritta una. Plancia risponde solo a myGlass, controllandone ogni volta il nome del pacchetto e la firma, e su Android 8 non risponde a nessuno. Quello che scrivi nella ricerca arriva a Plancia solo col quinto interruttore acceso, e solo quando tocchi la riga di un elenco: allora va, come l’hai scritto, in quell’elenco. Plancia non ne tiene una copia; la cronologia di Home Assistant sì, come per ogni azione.

### Se qualcosa non va

- **Lo schermo resta scuro o la pagina non si carica.** La plancia gira in Android System WebView: aggiornala dal Play Store (o dallo store del tuo telefono). Se Home Assistant risponde con un errore, il messaggio compare sullo schermo dell’auto; toccalo per riprovare.
- **Gearslip dice “host not accepted”.** La build debug accetta qualsiasi host; la release solo Gearslip ufficiale o myCar. Con un Gearslip compilato da sé, il suo digest va in `res/values/arrays.xml`.
- **Log utili**: `adb logcat -s Plancia CarApp.Val`.

### Limiti

- Funziona su Gearslip. Android Auto ufficiale non permette a un’app domotica di disegnare la propria vista: lì i template con superficie sono riservati alle app di navigazione.
- Gearslip passa tocchi, scorrimenti e lanci, non i tocchi grezzi: la pressione prolungata e lo zoom con due dita non arrivano alla plancia. Per la dimensione c’è **Dimensione**.
- In auto non c’è una tastiera per la pagina, quindi nei campi di testo (ricerca, Assist) non si può scrivere.
- Il token resta nelle preferenze private dell’app sul telefono e va solo alle pagine del tuo Home Assistant: Plancia non apre altri siti. È così anche quando chiede qualcosa myGlass: il token va al tuo Home Assistant, mai a myGlass.
- In myGlass una cosa ha un tasto alla volta. Una tapparella ferma a metà per Home Assistant è aperta, quindi da lì si può solo chiudere; se Home Assistant non ne conosce la posizione, il tasto non c’è.

### Compilare

Ogni push compila l’app su GitHub Actions. Sul ramo `main`, se è configurato il secret `PLANCIA_KEYSTORE` (la chiave di firma in base64), pubblica anche una release con i due APK, dopo averne controllato il certificato; gli altri rami e le pull request vengono compilati solo per controllo, senza quella chiave.

In locale: apri la cartella in Android Studio e premi Run. Senza `app/plancia.keystore` l’app viene firmata con la chiave di debug del proprio computer. I test del pacchetto `door` (`app/src/test`) hanno bisogno di JUnit 4, che non è ancora tra le dipendenze del progetto: il workflow non li fa girare.

### Contribuire

Segnalazioni e pull request sono benvenute, soprattutto da chi prova Plancia in auto con impianti Home Assistant diversi. Quando segnali un problema indica il modello di auto o di autoradio, la versione di Gearslip e di Home Assistant, e cosa vedi sullo schermo.

| File | Cosa contiene |
|---|---|
| `data/HaClient.kt` | Connessione WebSocket a Home Assistant |
| `data/HaRepository.kt` | Quale indirizzo risponde (casa o remoto), plance, riconnessione |
| `data/Panels.kt` | Le plance nell’ordine della barra laterale di Home Assistant |
| `car/web/DashboardDisplay.kt` | Il frontend di Home Assistant sulla superficie dell’auto: display virtuale, WebView, accesso, tocchi e scorrimento |
| `car/web/PageScripts.kt` | Il JavaScript aggiunto alla pagina: barra laterale nascosta, pulsante ☰, scorrimento |
| `car/screens/` | Le schermate in auto: plancia a tutto schermo, menu, plancia predefinita, dimensione |
| `door/` | Quello che può chiedere myGlass: chi è (`Door.kt`), cosa si comanda (`Table.kt`, `Listing.kt`), le parole che tolgono il tasto (`Words.kt`), il dialogo con Home Assistant (`House.kt`, `Talk.kt`), gli elenchi e le loro voci (`Lists.kt`) |
| `phone/SettingsActivity.kt` | La schermata di configurazione sul telefono |
| `phone/BinksCard.kt` | Un liquore per Binks: Bitcoin e Lightning, in fondo alle impostazioni |

### Offri un liquore a Binks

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
