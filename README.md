<p align="right"><b>English</b> · <a href="README.it.md">Italiano</a></p>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/readme/banner-dark.svg">
  <img src="docs/readme/banner-light.svg" width="100%" alt="A house on one bank and, across a bridge, the screen of a car and a phone on the other. Lights go from the house to the screens, and one comes back">
</picture>

<h1 align="center"><img src="docs/readme/icon.svg" alt="" width="44" height="44" align="top"> Plancia</h1>

<p align="center">
  <b>The bridge between your Home Assistant and your screens.</b><br>
  Your dashboards in the car with myCar, your house in myGlass’s search on the phone.
</p>

<p align="center">Free software (AGPL-3.0)&nbsp;· no ads, no tracking&nbsp;· no Google Play Services&nbsp;· settings in nine languages&nbsp;· Android&nbsp;8&nbsp;or&nbsp;newer</p>

<p align="center">
  <a href="#install"><b>Install</b></a>&nbsp;&nbsp;·&nbsp;
  <a href="https://github.com/SirioNero/Plancia/releases/latest"><b>Download&nbsp;the&nbsp;APK</b></a>&nbsp;&nbsp;·&nbsp;
  <a href="#what-passes-and-what-doesnt">What&nbsp;passes&nbsp;and&nbsp;what&nbsp;doesn’t</a>&nbsp;&nbsp;·&nbsp;
  <a href="#pour-binks-a-sake">Pour&nbsp;Binks&nbsp;a&nbsp;sake</a>
</p>

## The bridge

On one side, your Home Assistant. On the other, the screen of your car and your phone. Plancia stays on the phone with your address and your token, and opens the way:

- **in the car, with [myCar](https://github.com/SirioNero/MyCar)**: your real dashboards, as Home Assistant draws them;
- **on the phone, with [myGlass](https://github.com/SirioNero/myGlass)**: the search finds your rooms, your things and who is at home.

myCar can take your account from Plancia; myGlass gets only what you turn on, and never the token: [what passes and what doesn’t](#what-passes-and-what-doesnt).

myCar needs Android 12 or newer, myGlass&nbsp;Android&nbsp;13.

## In the car, with myCar

<p align="center"><img src="docs/screenshots/car-en.webp" width="100%" alt="A car’s screen with myCar: its dock on the left, and a Home Assistant dashboard with the living room, the kitchen and the bedroom, two lights on"></p>

<p align="center"><i>myCar on the screen of a car, with Plancia full screen. The house is invented.</i></p>

[myCar](https://github.com/SirioNero/MyCar) is an Android Auto alternative for your phone, with Plancia built in. Your dashboards open full screen from the app grid, on a page beside the map, or beside the map itself, connected from the start of the drive and kept loaded. Home Assistant draws them itself: same cards, same views, same theme as in the browser.

- **Nothing to type twice.** With Plancia set up on the phone, myCar takes its account: the addresses, the token, the dashboard that opens first and the size. Plancia gives it to myCar alone, and checks its signature every time.
- **With Tailscale too.** To reach the car over Wi-Fi, myCar stays out of the VPN; Plancia, inside it, opens the connections to Home Assistant for myCar, and only to the addresses set in Plancia.
- **If myCar can’t reach Home Assistant by itself**, the Plancia app takes its place in the car for the rest of the drive.

**With [Gearslip](https://github.com/twinksoftware/Gearslip)**, the Plancia app shows your dashboards on the car’s screen: in the car, open Gearslip, and Plancia is among the apps.

<details>
<summary><b>The Plancia app in the car: the dashboard and its menu</b></summary>

Plancia shows your real Home Assistant dashboards, full screen, exactly as they look in the browser or in the official app: same cards, same views, same theme. Home Assistant draws them itself; Plancia puts its frontend on the surface myCar or Gearslip lends to map apps and signs it in with your token, so it never asks you to log in.

- **The dashboard** fills the screen. Tap the cards as you would on the phone, and swipe to scroll.
- **The menu** slides in from the left: open it with Home Assistant’s own ☰ button at the top left, or with Plancia’s ☰ at the top right (Gearslip fades it out when you don’t touch the screen). It lists your dashboards in the same order as Home Assistant’s sidebar, including Energy, Map, Activity and History. Pick one and the menu closes on it. Tapping the dashboard beside the menu closes it too.
- **Plancia predefinita** (Default dashboard, in the menu) is the dashboard that opens when you get in the car. Until you pick one, it’s the one Home Assistant opens on its own.
- **Dimensione** (Size, in the menu) makes the dashboard bigger or smaller, from 60% to 150%: bigger reads better while driving, smaller fits more cards.
- **Ricarica la plancia** (Reload) reloads the page from scratch.
- **Back** closes a dialog or leaves a subview.

</details>

## On the phone, with myGlass

<p align="center"><img src="docs/screenshots/myglass-en.webp" width="400" alt="The word kitchen brings the room: a bar for its lights, one for its music playing, a tile for each thing, and the island lamp, held, with its own bar at 20%"></p>

<p align="center"><i>myGlass: type kitchen, and the kitchen comes; hold a lamp, and it gets a bar of its own.</i></p>

[myGlass](https://github.com/SirioNero/myGlass) is a Home screen for Android, and through Plancia its search knows your house. Type a room, and its lights, its music and everything in it come; type a name and, if you allow it, you see who is at home.

- **One tap** for lights, fans, blinds, media players and vacuums.
- **A second tap**, and a switch of their own in Plancia, for plugs, climate, scenes, scripts and buttons.
- **Never a button** for doors, gates, garages, locks and alarms.
- **What you type, in your lists**: the words in the search can become an item in the shopping list, or in any list of your Home Assistant, with a touch on the line that names it.

It’s off until you turn it on in Plancia’s settings, where up to five switches appear if myGlass is on the phone. From myGlass 0.6 the search finds your things; rooms and people need myGlass 0.7, and the lists myGlass 0.9. myGlass never reaches your house over the network and never sees your addresses or your token, and what you type in its search reaches Plancia only when you touch the line of a list.

## What passes and what doesn’t

**The token** stays in Plancia’s private preferences on the phone and, with the addresses, goes into Android’s backup and into a move to a new phone, if you use them. From Plancia it goes to your Home Assistant and to no other site: to test the connection, for the pages in the car, and when myGlass asks for something. It goes to myCar, with the rest of the account, when myCar asks for it. It never goes to myGlass, to Gearslip or to any other app.

**Who can ask**: myGlass, for the list of your house, the commands and what you write in your lists; myCar, for the account and for its connections to Home Assistant when it stays out of Tailscale. Nobody else: Plancia checks the package name and the signature of the app that asks, every time, and on Android 8 it answers no one. One exception, only in `Plancia-debug.apk`, for the tests: those connections are also opened for myCar’s test build, `io.github.sirionero.mycar.dev`, by its name alone, on Android 8 too. They still go only to your Home Assistant addresses, and Plancia puts no token in them. `Plancia-debug.apk` is also a debug build: a computer you have allowed for USB debugging can read its data, token included.

**The car’s screen**: `Plancia-debug.apk` draws your dashboards, signed in, for any app that acts as the screen of a car, and takes its taps; `Plancia-release.apk` only for myCar and the official Gearslip.

**With myGlass** only what the five switches allow passes:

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

Below the switches you can see how the last reading and the last command went, and the last item if you have written one. What you type in the search reaches Plancia only with the fifth switch on, and only when you touch the line of a list: then it goes, as you typed it, to that list. Plancia keeps no copy of it; Home Assistant’s history does, as for every action.

## Install

1. From the [Releases](../../releases) page, download `Plancia-release.apk` to your phone and install it. Android asks you to allow installing unknown apps; Play Protect may warn that the app is unknown.
2. Open Plancia on your phone, pick your language at the top (English, Italian, Spanish, German, French, Portuguese, Greek, Russian or Chinese; English until you choose) and enter:
   - your Home Assistant address at home, for example `http://homeassistant.local:8123`;
   - the address to use away from home (see below);
   - a long-lived access token (your Home Assistant user profile, Security tab).

   Tap “Save and test the connection”.
3. With myCar there is nothing else to do: if myCar has no Home Assistant of its own yet, it takes Plancia’s account by itself. With Gearslip, open it in the car: Plancia is among the apps.

To get updates automatically, add `https://github.com/SirioNero/Plancia` to [Obtainium](https://github.com/ImranR98/Obtainium) and set the APK filter to `Plancia-release`. Each release is named after the app version (`v0.1.N`), so Obtainium can tell when an update is out.

`Plancia-release.apk` is the one for everyday use, with myCar, myGlass and the official Gearslip. `Plancia-debug.apk` is for tests: it accepts any app as the car screen, a Gearslip you built yourself included, it also opens connections for myCar’s test build, and a computer you have allowed for USB debugging can read its data, token included.

**If you have `Plancia-debug.apk`**, install `Plancia-release.apk` over it, without uninstalling: both have the same signature, and your settings stay. In Obtainium, change the APK filter from `debug` to `Plancia-release`.

## Away from home

In the car your phone is on mobile data, so the home address doesn’t respond. Plancia tries the home address first, then the remote one. You need one of these:

- Home Assistant Cloud (Nabu Casa): `https://<id>.ui.nabu.casa`;
- a VPN on the phone (WireGuard, Tailscale) and a Home Assistant address reachable through it.

Avoid a plain `http://` remote address without a VPN: your token would travel unencrypted.

With myCar, which has Plancia built in: to connect to the car wirelessly, myCar has to be left out of Tailscale (inside a VPN, Android keeps it off the car’s Wi-Fi), and then it can’t reach a Home Assistant on your tailnet by itself. Plancia, inside Tailscale, opens those connections for myCar, and only to the Home Assistant set up here: who it answers is in [What passes and what doesn’t](#what-passes-and-what-doesnt). Use the same address in both.

## Troubleshooting

- **The screen stays dark or the page doesn’t load.** The dashboard runs in Android System WebView: update it from the Play Store (or your phone’s app store). If Home Assistant answers with an error, the message shows on the car screen; tap it to try again.
- **Gearslip says “host not accepted”.** `Plancia-release.apk` accepts only myCar or the official Gearslip. If you built Gearslip yourself, put its digest in `res/values/arrays.xml` and build Plancia, or use `Plancia-debug.apk`, which accepts any host.
- **Useful logs**: `adb logcat -s Plancia CarApp.Val`.

## Limitations

- It works in myCar and in Gearslip. Official Android Auto doesn’t let a smart home app draw its own view: there, templates with a surface are reserved for navigation apps.
- Gearslip passes taps, swipes and flings, not raw touches: long presses and pinch zoom don’t reach the dashboard. Use **Dimensione** for the size.
- The car has no keyboard for the page, so text fields (search, Assist) can’t be typed into.
- In myGlass a thing has one button at a time. A blind that stopped halfway is open for Home Assistant, so from there you can only close it; if Home Assistant doesn’t know its position, there’s no button.
- The menu of the Plancia app in the car is in Italian for now; the settings on the phone are in nine languages.

## Building

Every push builds the app on GitHub Actions. On the `main` branch, if the `PLANCIA_KEYSTORE` secret (the signing key, base64-encoded) is set, it also publishes a release with both APKs, after checking their certificate; other branches and pull requests are built only as a check, without that key.

Locally: open the folder in Android Studio and press Run. Without `app/plancia.keystore`, the app is signed with your computer’s debug key. The tests of the `door` package (`app/src/test`) need JUnit 4, which is not among the project’s dependencies yet: the workflow doesn’t run them.

## Contributing

Bug reports and pull requests are welcome, especially from people trying Plancia in their car with different Home Assistant setups. When you report a problem, include your car or head unit model, your myCar or Gearslip version and your Home Assistant version, and what you see on the screen.

- `data/HaClient.kt`: WebSocket connection to Home Assistant
- `data/HaRepository.kt`: Which address answers (home or remote), dashboards, reconnection
- `data/Panels.kt`: The dashboards in the order of Home Assistant’s sidebar
- `data/AccountProvider.kt`: The account for myCar: addresses, token, dashboard and size, only to myCar, by its signature
- `data/MyCarBridge.kt`: The connections to Home Assistant for myCar when it stays out of Tailscale
- `car/web/DashboardDisplay.kt`: The Home Assistant frontend on the car surface: virtual display, WebView, sign-in, taps and scrolling
- `car/web/PageScripts.kt`: The JavaScript added to the page: hidden sidebar, ☰ button, scrolling
- `car/screens/`: The in-car screens: full-screen dashboard, menu, default dashboard, size
- `door/`: What myGlass can ask: who it is (`Door.kt`), what can be controlled (`Table.kt`, `Listing.kt`), the words that take a button away (`Words.kt`), the conversation with Home Assistant (`House.kt`, `Talk.kt`), the lists and their items (`Lists.kt`)
- `phone/SettingsActivity.kt`: The settings screen on the phone
- `phone/BinksCard.kt`: A sake for Binks: Bitcoin and Lightning, at the bottom of the settings

## Pour Binks a sake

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

## License

Copyright (C) 2026 SirioNero. Plancia is free software under the [AGPL-3.0](LICENSE).
