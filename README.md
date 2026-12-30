<p align="center">
  <img src="docs/titel.png" alt="BeaconPlus: ein Beacon auf einer Eisenpyramide leuchtet in den Nachthimmel" width="100%">
</p>

<p align="center">
  <b>Dein Beacon kann mehr als Eile und Sprungkraft.</b><br>
  Nachtsicht, Unterwasseratmung, Fliegen oder Gleiten ohne Elytra: Du entscheidest, was im Bereich passiert.
</p>

<p align="center">
  <a href="https://github.com/Tobidervogel/BeaconPlus/releases"><b>Herunterladen</b></a>,
  <a href="#installation">Installation</a>,
  <a href="#spezialeffekte">Spezialeffekte</a>,
  <a href="#für-operatoren">Für Operatoren</a>,
  <a href="#den-quellcode-lesen">Quellcode</a>
</p>

BeaconPlus ist ein Plugin für Minecraft-Server der Version **26.3**. Sein Menü im Stil des Originals ersetzt das normale Beacon-Menü. Darin schaltest du weitere Effekte ein, erhöhst ihre Stufe und vergrößerst die Reichweite. Spieler müssen nichts installieren: Die Bilder für das Menü schickt das Plugin selbst mit. Beim ersten Beitreten fragt das Spiel danach, ein Klick auf Fortfahren genügt. Wer ablehnt, kommt nicht auf den Server. Das kannst du im Einstellungsmenü mit "Menübilder sind Pflicht" ausschalten.

<p align="center">
  <img src="docs/menue.png" alt="Das Menü von BeaconPlus: links die Effekte nach Pyramidenstufe, rechts Fliegen mit den Stufen I und II" width="690">
</p>

## So funktioniert es

1. Baue einen Beacon auf eine Pyramide. Der Himmel darüber muss frei sein, Glas stört nicht.
2. **Mach einen Rechtsklick** auf den Beacon.
3. Wähle links einen Effekt und rechts die Stufe. Der **grüne Haken** bestätigt, das rote Kreuz schließt das Menü.
4. Ein **Rechtsklick** auf einen Effekt entfernt ihn wieder. Bezahltes bekommst du zurück.

Ab Werk darf jeder Spieler mitmachen und bezahlt mit Diamanten. Wie beim normalen Beacon sind höchstens zwei Effekte gleichzeitig möglich. Du kannst direkt eine höhere Stufe wählen, bezahlst dann aber die Stufen davor mit.

Jede Reihe gehört zu einer Pyramidenstufe: Oben steht, was schon mit einer Ebene geht, unten, was alle vier braucht. Graue Effekte sind noch gesperrt. Passt nicht alles auf eine Seite, blätterst du mit den Pfeilen.

Das normale Beacon-Menü öffnet sich nur noch bei Spielern, die BeaconPlus nicht benutzen dürfen. Möchtest du es zusätzlich behalten, schalte im Einstellungsmenü "Normales Beacon-Menü behalten" ein. Dann öffnet es sich beim Schleichen mit leerer Hand.

Alle vier Sekunden schaut das Plugin nach, wer im Bereich ist, und gibt allen dort den Effekt. Wer den Bereich verlässt, behält ihn noch bis zu 15 Sekunden. Nur Fliegen endet sofort am Rand.

### Wem gehört der Beacon?

Er gehört dem, der dort zuerst etwas aktiviert. Andere Spieler können das Menü ansehen, aber nichts ändern. Als Besitzer siehst du unten im Menü eine **Tür**: Ein Klick gibt den Beacon für alle frei, ein zweiter sperrt ihn wieder. Bei einem freigegebenen Beacon können andere auch Effekte entfernen und bekommen dann die Items.

Operatoren können die Tür an jedem Beacon benutzen. Mit der Einstellung "Nur am eigenen Beacon" schalten sie die Regel ganz ab, dann darf jeder an jeden Beacon.

### Wie weit reicht der Beacon?

Je höher die Pyramide, desto größer der Bereich, in alle vier Richtungen gemessen:

| <img src="docs/stufe1.png" alt="Pyramide mit einer Ebene" width="114"> | <img src="docs/stufe2.png" alt="Pyramide mit zwei Ebenen" width="114"> | <img src="docs/stufe3.png" alt="Pyramide mit drei Ebenen" width="114"> | <img src="docs/stufe4.png" alt="Pyramide mit vier Ebenen" width="114"> |
|:---:|:---:|:---:|:---:|
| Stufe 1 | Stufe 2 | Stufe 3 | Stufe 4 |
| **20 Blöcke** | **30 Blöcke** | **40 Blöcke** | **50 Blöcke** |

Mit dem Fernrohr im Menü wertest du die Reichweite dreimal um je 10 Blöcke auf. Operatoren können den Bereich eines Beacons auch direkt festlegen, von 1 bis 500 Blöcken.

## Spezialeffekte

Zur Auswahl stehen alle dauerhaften Effekte aus Minecraft, dazu sechs, die es dort nicht gibt:

| Effekt | Was er macht |
|---|---|
| **Gleiten** | In der Luft Springen drücken, und du gleitest ohne Elytra, auch mit Raketen. Ab Werk ausgeschaltet, weil es sehr stark ist. |
| **Abheben** | Schleichen und Springen schleudert dich hoch, auf Stufe 2 etwa 17 Blöcke. |
| **Fliegen** | Fliegen wie im Kreativmodus, aber nur im Bereich des Beacons. Am Rand sinkst du langsam zu Boden. Auf Stufe 1 bis 10 Blöcke über dem Beacon, auf Stufe 2 bis 20. Beides lässt sich ändern. |
| **Kein Fallschaden** | Stürze tun nicht weh. |
| **Kein Hunger** | Die Hungerleiste sinkt nicht. |
| **Mehr Erfahrung** | Stufe 1 gibt doppelte Erfahrung, Stufe 2 dreifache. |

Läuft Gleiten, Fliegen oder Abheben mitten in der Luft aus, kommst du trotzdem ohne Schaden unten an.

> [!TIP]
> Abheben und Gleiten passen gut zusammen: hochschleudern, Springen drücken, losgleiten.

## Installation

Du brauchst einen Server mit **Paper oder Spigot 26.3** und **Java 25**.

1. Lade `BeaconPlus-1.1.0.jar` von der [Release-Seite](https://github.com/Tobidervogel/BeaconPlus/releases) herunter.
2. Lege die Datei in den Ordner `plugins` deines Servers.
3. Starte den Server neu.

16 Effekte sind schon eingerichtet, vier für jede Pyramidenstufe. Bis auf Gleiten sind alle eingeschaltet, und alle Spieler können sofort loslegen.

> [!NOTE]
> Getestet ist das Plugin auf Paper 26.3. Für Spigot ist es gebaut, dort aber noch nicht ausprobiert.

## Für Operatoren

`/beaconplus` oder kurz `/bp` öffnet das Einstellungsmenü. Fahre mit der Maus über ein Feld, dann steht dort, was es macht. Änderungen gelten sofort.

<p align="center">
  <img src="docs/einstellungen.png" alt="Das Einstellungsmenü mit dem Hinweis zur Einstellung Normales Beacon-Menü behalten" width="660">
</p>

| Reihe | Was du dort einstellst |
|---|---|
| Spieler | Wer das Menü benutzen darf und unter welchen Bedingungen |
| Bezahlung | Ob Effekte etwas kosten, wie der Preis steigt und wie viel es zurückgibt |
| Reichweite | Grundreichweite, Blöcke je Pyramidenstufe und Aufwertungen |
| Wirkung | Wirkdauer, Partikel, freier Himmel, Raketen beim Gleiten |
| Sonstiges | Updates, Bestätigungen im Chat, Aussehen des Menüs und ob das normale Beacon-Menü bleibt |

### Neue Effekte hinzufügen

Im Einstellungsmenü auf den Beacon unten links klicken, dann auf "Effekt hinzufügen". Danach legst du fest, ab welcher Pyramide es ihn gibt, wie viele Stufen er hat und was er kostet. Beim Fliegen kommt die Höhe je Stufe dazu. Eine Obergrenze für die Zahl der Effekte gibt es nicht.

<p align="center">
  <img src="docs/effekt.png" alt="Die Einstellungen für Fliegen: ab Pyramide 2, drei Stufen mit 10, 30 und 40 Blöcken Höhe" width="690">
</p>

<p align="center">
  <img src="docs/auswahl.png" alt="Die Auswahl aller Effekte mit dem Hinweis zum Spezialeffekt Gleiten" width="684">
</p>

<details>
<summary><b>Lieber in der Datei? So sieht ein Effekt in effects.yml aus</b></summary>

```yaml
schnell:                     # Kennung: Kleinbuchstaben, Ziffern, _ und -
  type: speed                # Effektname wie bei /effect give
  name: "&bSchnelligkeit"    # Farben mit &
  icon: SUGAR                # eigenes Symbol, ohne diese Zeile das Symbol des Effekts
  max-level: 2               # höchste Stufe
  min-tier: 1                # nötige Pyramidenstufe, bestimmt auch die Reihe im Menü
  item: EMERALD              # womit bezahlt wird, falls Bezahlung an ist
  base-cost: 8               # Preis für Stufe 1, 0 heißt kostenlos
  prices: [8, 30]            # eigener Preis je Stufe, ohne diese Zeile steigt er von selbst
```

Danach `/beaconplus reload` eingeben. Die Datei liegt in `plugins/BeaconPlus`, genau wie `config.yml` mit allen Einstellungen und Texten.
</details>

### Bedingungen für Spieler

Alles davon stellst du im Menü ein. So ist es ab Werk:

- Alle Spieler dürfen Effekte aktivieren. Schaltest du das aus, sehen sie wieder das normale Beacon-Menü.
- höchstens 2 Effekte pro Beacon
- nur am eigenen Beacon, solange der Besitzer andere nicht freigibt
- kein Erfahrungslevel nötig

Für Operatoren gelten diese Bedingungen nicht, bezahlen müssen sie aber auch.

### Bezahlung

Bezahlt wird mit Diamanten, und starke Effekte kosten mehr. Jede Stufe ist teurer als die davor:

| Pyramide | Effekt und Preis für Stufe 1 |
|:---:|---|
| 1 | Nachtsicht 4, Unterwasseratmung 4, Schnelligkeit 8, Eile 8 |
| 2 | Sprungkraft 8, Kein Fallschaden 16, Feuerresistenz 16, Resistenz 16 |
| 3 | Kein Hunger 24, Absorption 24, Stärke 24, Mehr Erfahrung 32 |
| 4 | Abheben 12, Regeneration 32, Fliegen 64, Gleiten 64 |

Stufe 2 kostet das Doppelte davon, Stufe 3 das Dreifache. Eile auf Stufe 3 kostet also zusammen 8 + 16 + 24 = 48 Diamanten.

Ändern kannst du das im Einstellungsmenü mit dem Goldklumpen "Preise der Effekte". Dort hat jeder Effekt einen Grundpreis und ein Item, und jede Stufe kann einen eigenen Preis bekommen. Mit Befehl geht es auch: `/beaconplus effect set eile prices 8,20,50,100`, zurück mit `prices auto`.

<p align="center">
  <img src="docs/preise.png" alt="Die Preise für Eile: links Grundpreis und Item, rechts der Preis für jede Stufe" width="690">
</p>

Bezahltes kommt beim Entfernen oder Abbauen ganz zurück. Wie viel Prozent es sind, lässt sich einstellen.

<details>
<summary><b>Alle Befehle und Rechte</b></summary>

| Befehl | Wirkung |
|---|---|
| `/beaconplus` | Öffnet das Einstellungsmenü |
| `/beaconplus set <einstellung> <wert>` | Ändert eine Einstellung |
| `/beaconplus effect add <kennung> <typ> <höchste Stufe>` | Fügt einen Effekt hinzu |
| `/beaconplus effect remove <kennung>` | Entfernt einen Effekt |
| `/beaconplus effect name <kennung> <Anzeigename>` | Benennt einen Effekt um |
| `/beaconplus effect set <kennung> <einstellung> <wert>` | Ändert einen Effekt |
| `/beaconplus reload` | Liest die Dateien neu |
| `/beaconplus update` | Sucht nach einer neuen Version |

| Recht | Wer es hat | Bedeutung |
|---|---|---|
| `beaconplus.admin` | Operatoren | Darf alles, auch an fremden Beacons |
| `beaconplus.use` | Operatoren | Darf Effekte aktivieren, auch wenn es nicht für alle Spieler erlaubt ist |

Mit einem Rechte-Plugin wie LuckPerms kannst du `beaconplus.use` auch einzelnen Spielern geben.
</details>

## Den Quellcode lesen

Der Code ist auf Deutsch kommentiert. Fang am besten mit `BeaconPlus.java` an, erst `onEnable()`, dann `applyEffects()`. Alle Dateien liegen in [`src/main/java/de/tobi/beaconplus`](src/main/java/de/tobi/beaconplus).

| Datei | Aufgabe |
|---|---|
| [`BeaconPlus.java`](src/main/java/de/tobi/beaconplus/BeaconPlus.java) | Start, Befehle und der Takt, der die Effekte verteilt |
| [`BeaconMenu.java`](src/main/java/de/tobi/beaconplus/BeaconMenu.java) | Das Menü am Beacon: auswählen, bezahlen, erstatten |
| [`Page.java`](src/main/java/de/tobi/beaconplus/Page.java) | Zeichnet die Menüs und nimmt die Klicks an |
| [`Pack.java`](src/main/java/de/tobi/beaconplus/Pack.java) | Schickt den Spielern die Bilder für das Menü |
| [`oberflaeche.py`](tools/oberflaeche.py) | Erzeugt diese Bilder, nur nötig, wenn sich das Aussehen ändern soll |
| [`Specials.java`](src/main/java/de/tobi/beaconplus/Specials.java) | Die Spezialeffekte, zum Beispiel Gleiten ohne Elytra |
| [`SettingsMenu.java`](src/main/java/de/tobi/beaconplus/SettingsMenu.java) | Das Einstellungsmenü für Operatoren |
| [`Setting.java`](src/main/java/de/tobi/beaconplus/Setting.java) | Liste aller Einstellungen mit erlaubten Werten |
| [`BeaconStore.java`](src/main/java/de/tobi/beaconplus/BeaconStore.java) | Merkt sich, was an welchem Beacon aktiv ist |
| [`Signature.java`](src/main/java/de/tobi/beaconplus/Signature.java) | Prüft die Unterschrift der Jar |
| [`Updater.java`](src/main/java/de/tobi/beaconplus/Updater.java) | Holt neue Versionen |

## Nutzung

Du darfst den Code lesen und daraus lernen und die offizielle Jar auf deinem Server benutzen. Selbst gebaute oder veränderte Fassungen zu benutzen oder weiterzugeben ist nicht erlaubt. Ohne die Unterschrift starten sie auch nicht. Alle Rechte liegen bei Tobidervogel.

BeaconPlus gehört nicht zu Mojang oder Microsoft.
