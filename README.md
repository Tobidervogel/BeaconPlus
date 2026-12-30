# BeaconPlus

Minecraft-Plugin (Spigot und Paper 26.3): eigene Beacon-Effekte per Config, im Spiel einstellbar und aufwertbar.

- Schleichen und Rechtsklick auf einen Beacon öffnet das Effekt-Menü. Das normale Beacon-Menü bleibt.
- `/beaconplus` öffnet das Einstellungsmenü (nur Operatoren, Recht `beaconplus.admin`).
- Spieler brauchen das Recht `beaconplus.use` oder die Einstellung `players.enabled`.
- Spezialeffekte: Gleiten ohne Elytra, Abheben, Fliegen, kein Fallschaden, kein Hunger, mehr Erfahrung.

Das Plugin startet nur aus einer signierten Jar. Selbst gebaute Jars ohne den passenden Schlüssel verweigern den Start.

## Neue Version

1. Version in `build.gradle.kts` erhöhen, committen, Tag `v<Version>` pushen.
2. GitHub baut, signiert und legt eine Vorabversion an. Die lädt kein Server automatisch.
3. Freigeben: Release bearbeiten, Haken "Set as a pre-release" entfernen, "Set as the latest release" setzen.

Nötig ist die Umgebung `release` mit den Secrets `BEACONPLUS_KEYSTORE` (Schlüsseldatei als Base64) und `BEACONPLUS_PASSWORD`.
