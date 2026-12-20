# Aletsch Navi

App für Android und iPhone für die Aletsch Arena: Status der Schlittelpiste Fiescheralp – Lax, alle Lifte und Pisten live, eine Karte mit deinem Standort, Restaurants und eine Navi mit GPS, die nur über offene Lifte und Pisten plant – auch mit Mittagspause unterwegs.

## Installieren (APK)

1. Die neueste `Aletsch-Navi-….apk` aufs Handy laden (z. B. aus dem Chat herunterladen). Eine neue Version installiert sich über die alte, deine Einstellungen bleiben.
2. Die Datei antippen. Android fragt, ob die App (Chrome oder „Dateien“) **unbekannte Apps installieren** darf → erlauben.
3. **Installieren** tippen. Falls Play Protect warnt („unbekannter Entwickler“): **Trotzdem installieren**. Die App ist nicht im Play Store, darum kommt diese Warnung.
4. Beim ersten Öffnen:
   - **Standort** erlauben („Bei Nutzung der App“), für den Start per GPS.
   - **Benachrichtigungen** werden erst gefragt, wenn du „15 Min vor Liftschluss warnen“ tippst.
5. Widget: Startbildschirm lange drücken → **Widgets** → **Aletsch Navi**.

Braucht Android 8.0 oder neuer.

## iPhone und iPad (ohne App Store)

Die iOS-App ist dieselbe App aus demselben Kotlin-Code (Compose Multiplatform). GitHub baut sie auf seinen Macs: `.ipa` unter den [Releases](../../releases) (Tag `ios-v…`). Die Datei ist nicht signiert; du installierst sie kostenlos mit **Sideloadly** oder **AltStore** von einem Windows-PC oder Mac aus, mit deiner Apple-ID. Die Schritte stehen in [`ios/RELEASE.md`](ios/RELEASE.md).

- Mit einer kostenlosen Apple-ID läuft die App 7 Tage, dann neu signieren; höchstens 3 solche Apps gleichzeitig. Ab iOS 16 muss der Entwicklermodus an sein.
- Standort nur, solange die App offen ist; die Warnungen vor schliessenden Liften kommen als Mitteilung. Ein Startbildschirm-Widget gibt es nur auf Android.
- Braucht iOS 15 oder neuer.

## Was die App kann

- **Navi**: Ziel wählen, optional ein Zwischenziel, Abfahrt- oder Ankunftszeit, Tempo (Gemütlich / Normal / Zügig). Die Route erscheint wie ein Linienplan: Pisten in ihrer Farbe, Bahnen gestrichelt, der Zug doppelt, Wege zu Fuss gepunktet.
  - **Verkehrsmittel** selbst wählen: Lifte und Talbahnen immer; dazu Pisten (alle, ohne Schwarz oder nur blau), der Zug im Tal (Mörel, Betten, Lax, Fiesch) und Winterwanderwege. Am Anfang nur **Lifte & Pisten**.
  - Geht ein Ziel nur mit dem Zug oder zu Fuss, sagt die Navi das, mit der Ankunftszeit, und nimmt es auf einen Tipp dazu.
  - Start per GPS: Die App erkennt, ob du bei einer Station bist (inkl. Fussweg zur Talstation), auf einer Piste fährst oder in einem Lift sitzt. Auf Piste oder Lift geht die Route ab deren Ende weiter.
  - Geplant wird nur über offene Lifte und Pisten, mit Warten auf Öffnungszeiten. Die Talbahnen (Mörel, Betten, Fiesch) fahren nach ihrem Fahrplan: nächste und letzte Fahrt, je nach Wochentag.
  - Ist ein Ziel nicht erreichbar, steht da warum (z. B. „Geschlossen: Lift X“).
- **Restaurants**: 47 Restaurants, Cafés und Bars nahe den Stationen, suchbar nach Name, „Pizza“, „Bar“ oder Ort. Jedes geht als Ziel, als Start oder zum **Einkehren** unterwegs:
  - Pause wählen (15 Min bis 3 h). Die Navi rechnet Pause und Fussweg ein, sagt, ob du dein Ziel danach noch erreichst, und bis wann du spätestens weiter musst.
  - Ist die Pause zu lang, steht da, wie lang sie höchstens sein darf.
  - Öffnungszeiten laut OpenStreetMap (bei 19 der 47 bekannt): „bis 16:15“, „ab 11:00“ oder ein Hinweis, wenn es bei deiner Ankunft zu ist.
- **Karte**: Die ganze Aletsch Arena von Mörel bis Fiesch mit Wald, Seen, Dörfern, Häusern, Bahn und Gipfeln. Lifte und Pisten in ihrem Zustand laut Bericht: offene kräftig, geschlossene blass und gestrichelt; Winterwanderwege gepunktet. Dazu deine Route in Gelb, Restaurants und dein Standort live (Punkt, Genauigkeit, Richtung).
  - Die Route folgt dem genauen Verlauf der offenen Pisten, Lifte (mit Mittelstationen, z. B. Blausee), Wege und der Bahn.
  - Verschieben, mit zwei Fingern zoomen, doppelt tippen zum Vergrössern. „Mein Standort“ folgt dir.
  - Tippe auf einen Lift, eine Piste, eine Station oder ein Restaurant: Zustand, Betriebszeit oder Öffnungszeiten, und „Hierhin“ als Ziel.
  - Die Karte ist in der App gespeichert und braucht kein Internet; nur der Statusbericht wird geladen. Das Relief kommt aus dem Höhenmodell swissALTI3D.
- **Freeride (experimentell)**: Linien abseits der Pisten, nur aus dem Gelände gerechnet.
  - Hangneigungen über 30°, 35°, 40° und 45° farbig auf der Karte, Wildruhezonen und Schutzgebiete rot umrandet.
  - Das Freeride-Feld ist klein, damit die Karte frei bleibt: Stufe, Start und Ziel, Länge und steilste Stelle. Mit dem Pfeil (oder nach oben ziehen) zeigt es alles: Stufen, Varianten, alle Hinweise.
  - Lawinenstufe aus dem Bulletin wählen. Start und Ziel stehen im Freeride-Feld als zwei Tafeln, weiss der Start, gelb das Ziel. Die schwarz umrandete Tafel ist die, die der nächste Tipp auf die Karte setzt; ein Tipp auf eine Tafel wählt sie. Nach dem Start ist das Ziel dran.
  - Als Start: ein Lift (seine Bergstation), eine Station, ein Punkt im Gelände oder dein Standort. Als Ziel: eine Station, eine Piste (irgendwo auf ihr), ein Lift (seine Talstation) oder ein Punkt; das Ziel muss tiefer liegen als der Start.
  - Die Linie führt nur abwärts (nie mehr als 3 m über ihren tiefsten Punkt davor), nie über die Grenze der Stufe (1: 40°, 2: 35°, 3: 30°; ab Stufe 4 keine Linie) und hält 20 m Abstand zu steilerem Gelände. Schutzgebiete, Seen und Häuser meidet sie, Wald ist langsamer.
  - Sie führt durchs offene Gelände, nicht über die Pisten. Nur wo das Gelände daneben zu steil ist, nimmt sie eine offene Piste, die der Pistendienst sichert (laut Bericht von heute, von 9 bis 17 Uhr), und sagt, wie viel davon: „Abseits geht es hier kaum: 950 m auf Pisten (Nr. 70)“.
  - Gesperrte Pisten, und nach 17 Uhr alle, quert sie nur, auf höchstens 60 m, und sagt welche. Geht es nur entlang einer gesperrten Piste, gibt es keine Linie.
  - Bis zu drei Linien, die eigene Wege gehen, jede mit ihrer Nummer auf der Karte und dem, was sie auszeichnet: kürzeste, flachste, wenig Piste, wenig Wald, oder wo sie verläuft. Die Linien sind geglättet, wie man sie fährt.
  - Dazu Länge, Höhenmeter, Minuten, steilste Stelle abseits der Pisten und Meter über 30°. Wäre es über steilere Hänge viel direkter, steht das auch da.
  - Gibt es keine Linie, steht warum. Ist es zu steil, steht da, wie steil es mindestens wird, die Stelle ist rot markiert, und ab welcher Lawinenstufe es eine Linie gäbe: von Riederalp nach Mörel z. B. erst bei Stufe 1, weil die Hänge unter der Riederalp bis 38° steil sind.
  - **Keine Empfehlung.** Schnee, Lawinen, Wechten, Felsen unter dem Schnee und Sperrungen vor Ort (z. B. Sprengungen) kennt die App nicht. Nur mit Lawinenausrüstung, Erfahrung und dem aktuellen Bulletin.
- **Status**: Die Schlittelpiste, und was jetzt offen ist: Lifte, Pisten, Schlittel- und Winterwanderwege und Restaurants, nach Riederalp, Bettmeralp und Fiesch-Eggishorn.
- **Warnungen**: Auf Wunsch 15 Minuten bevor ein Lift deiner Route schliesst – als Alarm, also pünktlich, auch wenn das Handy in der Tasche schläft. Nach einem Neustart des Handys werden sie wieder gestellt.
- **Widget**: Schlittelpiste offen/zu und wie viele Lifte und Pisten jetzt offen sind.
- **Daten**: Der Statusbericht wird beim Öffnen und bei offener App alle 15 Minuten geladen (ca. 40 KB). Mit Widget zusätzlich alle 30 Minuten im Hintergrund, von 6 bis 22 Uhr. Ohne Netz zeigt die App den letzten Stand und sagt, von wann er ist.
- **Akku**: GPS läuft nur, solange die App auf dem Bildschirm ist.

## Grenzen

- Die Zeiten sind Schätzungen: auf der Piste aus ihrer Länge und Schwierigkeit, zu Fuss nach DIN 33466 (wie die Zeiten von SchweizMobil). Pisten zählen nur von 9 bis 17 Uhr.
- Der Zug fährt nach dem Fahrplan 2026/27 der Matterhorn Gotthard Bahn (sonntags nach dem Sonntagsfahrplan). Bauarbeiten und Ausfälle kennt die App nicht.
- Die Talbahnen (Mörel, Betten, Fiesch) fahren nach dem Winterfahrplan 2026/27 der Aletsch Bahnen, nach Wochentag; Feiertage wie ihr Wochentag. Sonderfahrten, Ausfälle und Revisionen kennt die App nicht, und ob eine Talbahn heute fährt, sagt der Bericht.
- Den Schräglift Q nimmt die App jeden Tag von 6 bis 22 Uhr, wie der Bericht; freitags und samstags fährt er laut seiner Notiz bis 23 Uhr.
- Restaurants und Öffnungszeiten stammen aus OpenStreetMap (Stand Dezember 2026) und können veraltet sein; Feiertage und Saisonpausen kennt die App nur, wo OpenStreetMap sie nennt.
- Die Karte zeigt keine Höhenlinien.
- Die Buchstaben der Pistenvarianten (z. B. 12a, 45b) stehen nicht alle in OpenStreetMap; wo sie fehlen, sind sie nach dem Pistenplan der Aletsch Arena zugeordnet.
- Freeride rechnet mit 10-m-Zellen: Kleine Felsstufen, Rinnen und Mulden können fehlen. Pisten sind 30 m breit angenommen. Ob eine Piste gesichert ist, weiss die App nur aus dem Bericht; ohne Bericht von heute und nach 17 Uhr zählt keine Piste als gesichert. Die Linie ist ein Experiment und ersetzt weder Lawinenbulletin noch Ausbildung oder Bergführer.
- Daten: Statusbericht von aletscharena.ch. Pisten- und Liftverläufe von © OpenStreetMap-Mitwirkenden (ODbL), Stationen von BAV und swisstopo, Winterwanderwege von ASTRA, Gelände von swisstopo, Fahrpläne von opentransportdata.swiss.
- Keine offizielle App der Aletsch Arena.

## Selbst bauen

Das Projekt in Android Studio öffnen, oder auf der Kommandozeile (JDK 17+ und Android SDK nötig):

```
./gradlew assembleRelease          # APK: app/build/outputs/apk/release/app-release.apk
./gradlew :app:testDebugUnitTest   # Tests; rendert die Bildschirme nach app/build/shots/
```

Die mitgelieferte APK ist mit einem Debug-Schlüssel signiert. Baust du selbst, ist dein Schlüssel ein anderer: Dann vorher die installierte App deinstallieren.

Ein Test (`AppStartTest`) startet die ganze App und lädt dabei den echten Statusbericht; ohne Internet zeigt er den gespeicherten Stand.

**iOS** braucht einen Mac mit Xcode 16, JDK 17 und [XcodeGen](https://github.com/yonaskolb/XcodeGen):

```
./gradlew -p ios iosSimulatorArm64Test    # die gemeinsamen Rechnungen auf dem Simulator, gegen parity.tsv von Android
cd ios/iosApp && xcodegen generate         # AletschNavi.xcodeproj; Xcode baut das Kotlin-Framework selbst mit Gradle
```

Der Workflow `.github/workflows/ios.yml` macht das auf GitHub: Tests, Bilder der Bildschirme auf dem Simulator (Branch `ios-ci`) und mit `[ios-release]` in der Commit-Nachricht die unsignierte `.ipa` als Release. Es braucht dafür keine Schlüssel.

## Daten und Quellen

- **Statusbericht**: öffentlicher Winter-Statusbericht von [aletscharena.ch](https://www.aletscharena.ch), von der App direkt geladen. `app/src/test/resources/winter.html` enthält nur die Statuszeilen vom 18.12.2026 als Testdaten.
- **Pisten und Lifte** (`app/src/main/assets/aletsch_ski.json`), die **Karte** (`app/src/main/assets/aletsch_map.json`) und **Restaurants** mit Öffnungszeiten (`app/src/main/assets/aletsch_food.json`): Auszüge aus [OpenStreetMap](https://www.openstreetmap.org/copyright), © OpenStreetMap-Mitwirkende, verfügbar unter der [Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/).
- **Stationen und Seilbahnen**: „Seilbahnen mit Bundeskonzession“ und „öV-Haltestellen“ des BAV sowie „Seilbahnen swissTLM3D“ von swisstopo, über [geo.admin.ch](https://www.geo.admin.ch) ([opendata.swiss](https://opendata.swiss/de/terms-of-use), freie Nutzung mit Quellenangabe).
- **Winterwanderwege** (in `aletsch_ski.json`): Datensatz „Winterwanderwege“ des ASTRA (SchweizMobil), über geo.admin.ch, freie Nutzung mit Quellenangabe.
- **Zug**: Fahrplan 2026/27 der Matterhorn Gotthard Bahn von [opentransportdata.swiss](https://opentransportdata.swiss) (über transport.opendata.ch), in `nav/Network.kt`.
- **Pistennummern**: abgeglichen mit dem Pistenplan auf aletscharena.ch (das Bild selbst ist nicht im Projekt).
- **Gelände** (`app/src/main/assets/aletsch_terrain.bin`): aus dem Höhenmodell swissALTI3D (2 m, auf 10 m gemittelt), © [swisstopo](https://www.swisstopo.admin.ch), freie Geodaten mit Quellenangabe.
- **Schutzgebiete** (`app/src/main/assets/aletsch_protected.json`): Wildruhezonen und eidgenössische Jagdbanngebiete © BAFU, Naturschutzgebiete © Pro Natura, über [geo.admin.ch](https://www.geo.admin.ch) (Open Data, Quellenangabe).
- **Schrift**: [Archivo](https://github.com/Omnibus-Type/Archivo), © The Archivo Project Authors, SIL Open Font License 1.1 (`app/src/main/assets/licenses/archivo-ofl.txt`); in der App auf die lateinischen Zeichen gekürzt.
- **Icons**: einige Pfade aus Material Icons (androidx.compose.material:material-icons-extended), © The Android Open Source Project, Apache License 2.0; die Kabinenbahn ist für diese App gezeichnet.

## Aufbau

- `data/`: Statusbericht laden, lesen (`StatusParser`) und offline speichern; Linien von Pisten, Liften und Wegen (`SkiData`); Restaurants (`Food`) und ihre Öffnungszeiten (`OpeningHours`)
- `nav/`: Netz der Stationen, Lifte, Pisten, Wege und Fahrplan des Zugs (`Network`), Routenplaner mit Pausen (`Planner`), GPS-Zuordnung auf die genauen Linien (`Geo`)
- `map/`: Karte: Untergrund (`BaseMap`), Lifte, Pisten und Route im Zustand des Berichts, Antippen (`Live`); Gelände (`Terrain`), Schutzgebiete (`Zone`), Relief und Hangneigung (`Layers`), Freeride-Linien (`Freeride`) und was ein Tipp dafür setzt (`FreerideTap`)
- `tools/`: `aletsch_ski.py` rechnet die genauen Linien aller Pisten, Lifte, Wege und der Bahn und die Zeiten der Navi (aus OpenStreetMap, BAV, swissTLM3D, ASTRA und swissALTI3D), `osm_map.py` baut die Karte, `terrain.py` das Gelände aus swissALTI3D und den Schutzgebieten, `food_places.py` ordnet die Restaurants der nächsten Station zu. Die Rohdaten lädt man selbst; sie sind nicht im Projekt.
- `platform/`: was der gemeinsame Code vom Handy braucht (Zeit in der Schweiz, Dateien der App, Bilder, Zahlen); Android in `*Android.kt`, iOS in `ios/src/iosMain`
- `ui/`: Compose-Oberfläche, für Android und iOS gemeinsam (`AppModel`, `AppFrame`); nur Android: `AppViewModel`, `App` (Berechtigungen). Gestaltet nach dem Schweizer Wegweiser und Fahrplan (`Theme`, `Swiss`): der Start als weisse Standorttafel mit Höhe, das Ziel als gelbe Richtungstafel mit Reisezeit, Haarlinien statt Kästen, die Schrift Archivo mit Tabellenziffern, Farbe nur für Pisten, offen/zu und die Route
- `work/`: Hintergrund-Update und Warnungen (WorkManager)
- `widget/`: Startbildschirm-Widget (Glance), nur Android
- `ios/`: die iOS-App: Gradle-Build mit Compose Multiplatform, der alle gemeinsamen Dateien aus `app/src/main/java` nimmt (ohne die nur für Android), die iOS-Teile (`IosHost`: Core Location, NSURLSession, Mitteilungen; `org/json` wie auf Android) und das Xcode-Projekt (`iosApp/project.yml`)
