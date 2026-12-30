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

BeaconPlus ist ein Plugin für Minecraft-Server der Version **26.3**. Das normale Beacon-Menü bleibt, wie es ist. Dazu kommt ein zweites, in dem du weitere Effekte einschaltest, ihre Stufe erhöhst und die Reichweite vergrößerst. Spieler müssen nichts installieren.

<p align="center">
  <img src="docs/menue.png" alt="Das Beacon-Menü mit dem Hinweis: Eile, Stufe 0 von 4, Linksklick zum Aktivieren" width="522">
</p>

## So funktioniert es

```mermaid
flowchart LR
    A["Beacon auf<br>Pyramide"] --> B["Schleichen und<br>Rechtsklick"]
    B --> C["Effekt im Menü<br>anklicken"]
    C --> D["Alle 4 Sekunden:<br>Wer ist im Bereich?"]
    D --> E["Diese Spieler<br>bekommen den Effekt"]
    E --> D
```

1. Baue einen Beacon auf eine Pyramide. Der Himmel darüber muss frei sein, Glas stört nicht.
2. **Schleiche und mach einen Rechtsklick** auf den Beacon. Ohne Schleichen öffnet sich das normale Menü.
3. **Linksklick** auf einen Effekt schaltet ihn ein, jeder weitere erhöht die Stufe. **Rechtsklick** entfernt ihn wieder.

Der Effekt wirkt auf alle Spieler im Bereich. Wer den Bereich verlässt, behält ihn noch bis zu 15 Sekunden.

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
| **Gleiten** | In der Luft Springen drücken, und du gleitest ohne Elytra. Raketen sind dabei gesperrt, das lässt sich umstellen. |
| **Abheben** | Schleichen und Springen schleudert dich hoch, auf Stufe 2 etwa 17 Blöcke. |
| **Fliegen** | Fliegen wie im Kreativmodus, solange du im Bereich bist. |
| **Kein Fallschaden** | Stürze tun nicht weh. |
| **Kein Hunger** | Die Hungerleiste sinkt nicht. |
| **Mehr Erfahrung** | Stufe 1 gibt doppelte Erfahrung, Stufe 2 dreifache. |

Läuft Gleiten, Fliegen oder Abheben mitten in der Luft aus, kommst du trotzdem ohne Schaden unten an.

> [!TIP]
> Abheben und Gleiten passen gut zusammen: hochschleudern, Springen drücken, losgleiten.

## Installation

Du brauchst einen Server mit **Paper oder Spigot 26.3** und **Java 25**.

1. Lade `BeaconPlus-1.0.0.jar` von der [Release-Seite](https://github.com/Tobidervogel/BeaconPlus/releases) herunter.
2. Lege die Datei in den Ordner `plugins` deines Servers.
3. Starte den Server neu.

Am Anfang dürfen nur Operatoren das Menü benutzen, und alles ist kostenlos. Vier Effekte aus Minecraft sowie Gleiten und Abheben sind schon eingerichtet.

> [!NOTE]
> Getestet ist das Plugin auf Paper 26.3. Für Spigot ist es gebaut, dort aber noch nicht ausprobiert.

## Für Operatoren

`/beaconplus` oder kurz `/bp` öffnet das Einstellungsmenü. Fahre mit der Maus über ein Feld, dann steht dort, was es macht. Änderungen gelten sofort.

<p align="center">
  <img src="docs/einstellungen.png" alt="Das Einstellungsmenü mit dem Hinweis zur Mindeststufe der Pyramide" width="660">
</p>

| Reihe | Was du dort einstellst |
|---|---|
| Spieler | Wer das Menü benutzen darf und unter welchen Bedingungen |
| Bezahlung | Ob Effekte etwas kosten, wie der Preis steigt und wie viel es zurückgibt |
| Reichweite | Grundreichweite, Blöcke je Pyramidenstufe und Aufwertungen |
| Wirkung | Wirkdauer, Partikel, freier Himmel, Raketen beim Gleiten |
| Sonstiges | Updates und Bestätigungen im Chat |

### Neue Effekte hinzufügen

Im Einstellungsmenü auf den Beacon unten links klicken, dann auf "Effekt hinzufügen". Danach legst du Stufe, Preis und Symbol fest.

<p align="center">
  <img src="docs/auswahl.png" alt="Die Auswahl aller Effekte mit dem Hinweis zum Spezialeffekt Gleiten" width="684">
</p>

<details>
<summary><b>Lieber in der Datei? So sieht ein Effekt in effects.yml aus</b></summary>

```yaml
schnell:                     # Kennung: Kleinbuchstaben, Ziffern, _ und -
  type: speed                # Effektname wie bei /effect give
  name: "&bSchnelligkeit"    # Farben mit &
  icon: SUGAR                # Symbol im Menü
  max-level: 2               # höchste Stufe
  min-tier: 1                # nötige Pyramidenstufe
  item: EMERALD              # womit bezahlt wird, falls Bezahlung an ist
  base-cost: 8               # Preis für Stufe 1, 0 heißt kostenlos
```

Danach `/beaconplus reload` eingeben. Die Datei liegt in `plugins/BeaconPlus`, genau wie `config.yml` mit allen Einstellungen und Texten.
</details>

### Spieler mitmachen lassen

Schalte im Menü "Alle Spieler dürfen Effekte aktivieren" ein. Dann gelten zuerst diese Bedingungen, alle sind änderbar:

- Pyramide der Stufe 4
- Erfahrungslevel 30, es wird nicht verbraucht
- höchstens 2 Effekte pro Beacon
- nur am eigenen Beacon, er gehört dem, der dort zuerst etwas aktiviert

### Bezahlung

Sie ist ausgeschaltet. Wenn du sie einschaltest, hat jeder Effekt sein eigenes Item und seinen eigenen Preis. Bezahltes kommt beim Entfernen oder Abbauen zurück, auf Wunsch auch nur ein Teil davon.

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
| `beaconplus.admin` | Operatoren | Darf alles, ohne Bedingungen |
| `beaconplus.use` | Operatoren | Darf Effekte aktivieren, die Bedingungen gelten |

Mit einem Rechte-Plugin wie LuckPerms kannst du `beaconplus.use` auch einzelnen Spielern geben.
</details>

## Wenn etwas nicht klappt

| Problem | Lösung |
|---|---|
| Der Effekt wirkt nicht | Prüfe die Pyramide und ob ein undurchsichtiger Block über dem Beacon liegt. |
| Beim Schleichen passiert nichts | Dir fehlt das Recht. Ein Operator kann das Menü im Einstellungsmenü für alle freigeben. |
| Der Bereich endet früher als eingestellt | Der Beacon wirkt nur, solange sein Chunk geladen ist. |
| Ein Effekt fehlt im Menü | Schau ins Server-Log. Fehler in `effects.yml` stehen dort mit Grund. |
| "Diese Jar ist nicht original" | Lade die Jar neu von der Release-Seite. Sie wurde verändert oder selbst gebaut. |

## Updates und Echtheit

Beim Start sucht das Plugin nach einer neuen Version und legt sie bereit. Aktiv wird sie beim nächsten Neustart. Wer das nicht möchte, schaltet es im Einstellungsmenü ab.

Jede offizielle Jar trägt eine digitale Unterschrift. BeaconPlus prüft sie bei jedem Start und bei jedem Update:

```mermaid
flowchart LR
    J["Jar-Datei"] --> P{"Unterschrift<br>echt?"}
    P -- ja --> S["Plugin startet"]
    P -- nein --> X["Plugin schaltet sich ab,<br>Grund steht im Log"]
```

## Den Quellcode lesen

Der Code ist auf Deutsch kommentiert. Fang am besten mit `BeaconPlus.java` an, erst `onEnable()`, dann `applyEffects()`. Alle Dateien liegen in [`src/main/java/de/tobi/beaconplus`](src/main/java/de/tobi/beaconplus).

| Datei | Aufgabe |
|---|---|
| [`BeaconPlus.java`](src/main/java/de/tobi/beaconplus/BeaconPlus.java) | Start, Befehle und der Takt, der die Effekte verteilt |
| [`BeaconMenu.java`](src/main/java/de/tobi/beaconplus/BeaconMenu.java) | Das Menü am Beacon: aktivieren, bezahlen, erstatten |
| [`Specials.java`](src/main/java/de/tobi/beaconplus/Specials.java) | Die Spezialeffekte, zum Beispiel Gleiten ohne Elytra |
| [`SettingsMenu.java`](src/main/java/de/tobi/beaconplus/SettingsMenu.java) | Das Einstellungsmenü für Operatoren |
| [`Setting.java`](src/main/java/de/tobi/beaconplus/Setting.java) | Liste aller Einstellungen mit erlaubten Werten |
| [`BeaconStore.java`](src/main/java/de/tobi/beaconplus/BeaconStore.java) | Merkt sich, was an welchem Beacon aktiv ist |
| [`Signature.java`](src/main/java/de/tobi/beaconplus/Signature.java) | Prüft die Unterschrift der Jar |
| [`Updater.java`](src/main/java/de/tobi/beaconplus/Updater.java) | Holt neue Versionen |

## Nutzung

Du darfst den Code lesen und daraus lernen und die offizielle Jar auf deinem Server benutzen. Selbst gebaute oder veränderte Fassungen zu benutzen oder weiterzugeben ist nicht erlaubt. Ohne die Unterschrift starten sie auch nicht. Alle Rechte liegen bei Tobidervogel.

BeaconPlus gehört nicht zu Mojang oder Microsoft.
