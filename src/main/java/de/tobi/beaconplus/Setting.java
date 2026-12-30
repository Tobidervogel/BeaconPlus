package de.tobi.beaconplus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;

/** Eine Einstellung. Config, Menü und Befehl benutzen dieselbe Liste und damit dieselben Grenzen. */
record Setting(String path, Kind kind, int min, int max, Material icon, String label, String hint) {

    /** Art des Werts: Schalter, Zahl, Item, Preisverlauf oder eine Zahl je Stufe. Davon hängt ab, was ein Klick im Menü macht. */
    enum Kind { BOOL, INT, ITEM, GROWTH, LIST }

    /** Preis je Stufe: immer gleich, gleichmäßig steigend oder jedes Mal doppelt. */
    static final List<String> GROWTH = List.of("fixed", "linear", "double");
    /** Mehr passt nicht in ein Inventar: 36 Felder mit je 64 Stück. */
    static final int MAX_COST = 36 * 64;

    /** Einstellungen aus config.yml. Jede innere Liste ist eine Reihe im Menü. Eine neue Zeile hier reicht für Menü und Befehl. */
    static final List<List<Setting>> SERVER = List.of(
            List.of(bool("players.enabled", Material.PLAYER_HEAD, "Alle Spieler dürfen Effekte aktivieren", "Aus: nur Operatoren und Recht beaconplus.use"),
                    bool("players.only-own-beacon", Material.OAK_DOOR, "Nur am eigenen Beacon", "Der Besitzer kann andere freigeben. Aus: alle dürfen überall"),
                    num("players.min-tier", 0, 4, Material.IRON_BLOCK, "Mindeststufe der Pyramide", "Gilt für Spieler, nicht für Operatoren"),
                    num("players.min-xp-level", 0, 1000, Material.EXPERIENCE_BOTTLE, "Nötiges Erfahrungslevel", "Wird nicht verbraucht, 0 heißt egal"),
                    num("players.max-effects-per-beacon", 0, 45, Material.BREWING_STAND, "Effekte pro Beacon", "Höchstzahl für Spieler")),
            List.of(bool("payment.enabled", Material.EMERALD, "Bezahlung", "Aus: alles ist kostenlos"),
                    new Setting("payment.growth", Kind.GROWTH, 0, 0, Material.GOLD_INGOT, "Preis je Stufe", "Wie der Preis mit der Stufe steigt"),
                    bool("payment.operators-free", Material.COMMAND_BLOCK, "Operatoren zahlen nichts", "Aus: auch Operatoren bezahlen"),
                    num("payment.refund-percent", 0, 100, Material.HOPPER, "Erstattung in Prozent", "Beim Entfernen, Abbauen oder Explodieren")),
            List.of(num("range.base", 0, 200, Material.COMPASS, "Grundreichweite", "In Blöcken, normal sind 10"),
                    num("range.per-tier", 0, 100, Material.IRON_INGOT, "Reichweite je Pyramidenstufe", "In Blöcken, normal sind 10"),
                    num("range.max-level", 0, 50, Material.SPYGLASS, "Aufwertungen der Reichweite", "0 schaltet die Aufwertung ab"),
                    num("range.blocks-per-level", 0, 200, Material.RAIL, "Blöcke je Aufwertung", "So viel bringt eine Stufe"),
                    item("range.item", "Bezahlt wird mit", "Item für die Reichweite"),
                    num("range.base-cost", 0, MAX_COST, Material.GOLD_NUGGET, "Preis der Reichweite", "Grundpreis für Stufe 1")),
            List.of(num("effect.duration-seconds", 10, 300, Material.CLOCK, "Wirkdauer in Sekunden", "So lange wirkt es nach Verlassen. Unter 15 flackert Nachtsicht"),
                    bool("effect.particles", Material.BLAZE_POWDER, "Partikel sichtbar", "Die kleinen Blasen um den Spieler"),
                    bool("effect.need-free-sky", Material.GLASS, "Freier Himmel nötig", "Aus: wirkt auch mit Blöcken über dem Beacon"),
                    bool("effect.glide-rockets", Material.FIREWORK_ROCKET, "Raketen beim Gleiten", "Aus: beim Gleiten ohne Elytra kommt man nicht höher")),
            List.of(bool("update.auto", Material.REPEATER, "Beim Start nach Updates suchen", "Aktiv werden sie beim nächsten Neustart"),
                    bool("notify.confirmations", Material.BELL, "Bestätigungen im Chat", "Sieht immer nur der Spieler selbst, nie der ganze Server"),
                    bool("menu.pack", Material.PAINTING, "Menü im Original-Stil", "Aus: alle sehen das einfache Kistenmenü"),
                    bool("menu.pack-required", Material.IRON_DOOR, "Menübilder sind Pflicht", "An: wer sie ablehnt, kommt nicht auf den Server"),
                    bool("menu.keep-vanilla", Material.BEACON, "Normales Beacon-Menü behalten", "An: Schleichen mit leerer Hand öffnet es")));

    /** Einstellungen, die jeder Effekt in effects.yml für sich hat. */
    static final List<Setting> EFFECT = List.of(
            bool("enabled", Material.LEVER, "Eingeschaltet", "Aus: wirkt nicht und fehlt im Menü"),
            bool("players", Material.PLAYER_HEAD, "Auch für Spieler", "Aus: nur Operatoren können ihn aktivieren"),
            num("max-level", 1, 255, Material.NETHER_STAR, "Höchste Stufe", "Stufe 2 entspricht zum Beispiel Eile II"),
            num("min-tier", 1, 4, Material.IRON_BLOCK, "Nötige Pyramidenstufe", "Darunter wirkt der Effekt nicht"),
            item("item", "Bezahlt wird mit", "Zählt nur, wenn die Bezahlung an ist"),
            num("base-cost", 0, MAX_COST, Material.GOLD_NUGGET, "Preis", "Grundpreis für Stufe 1, 0 heißt kostenlos"),
            new Setting("prices", Kind.LIST, 0, MAX_COST, Material.GOLD_NUGGET, "Preis je Stufe", "Ohne Angabe gilt der Grundpreis"),
            item("icon", "Symbol im Menü", "Rechtsklick: wieder automatisch"),
            new Setting("heights", Kind.LIST, 1, 999, Material.FEATHER, "Flughöhe je Stufe", "Blöcke über dem Beacon, nur bei Fliegen"));

    // Kurzschreibweisen, damit die Listen oben lesbar bleiben.
    private static Setting bool(String path, Material icon, String label, String hint) {
        return new Setting(path, Kind.BOOL, 0, 1, icon, label, hint);
    }

    private static Setting num(String path, int min, int max, Material icon, String label, String hint) {
        return new Setting(path, Kind.INT, min, max, icon, label, hint);
    }

    private static Setting item(String path, String label, String hint) {
        return new Setting(path, Kind.ITEM, 0, 0, Material.CHEST, label, hint);
    }

    /** Sucht eine Einstellung nach ihrem Pfad, zum Beispiel range.base. */
    static Setting find(List<Setting> list, String path) {
        return list.stream().filter(s -> s.path.equalsIgnoreCase(path)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unbekannte Einstellung \"" + path + "\""));
    }

    /** Liest einen Wert aus Config oder Befehl. Wirft mit verständlichem Grund, wenn er nicht passt. */
    Object parse(String raw) {
        if (raw == null) throw new IllegalArgumentException(path + " fehlt");
        String v = raw.trim().toLowerCase(Locale.ROOT);
        switch (kind) {
            case BOOL -> {
                if (List.of("true", "on", "an", "ja").contains(v)) return true;
                if (List.of("false", "off", "aus", "nein").contains(v)) return false;
                throw new IllegalArgumentException(path + " muss true oder false sein");
            }
            case INT -> {
                if (v.matches("-?\\d{1,9}")) {
                    int n = Integer.parseInt(v);
                    if (n >= min && n <= max) return n;
                }
                throw new IllegalArgumentException(path + " muss zwischen " + min + " und " + max + " liegen");
            }
            case GROWTH -> {
                if (GROWTH.contains(v)) return v;
                throw new IllegalArgumentException(path + " muss eins davon sein: " + String.join(", ", GROWTH));
            }
            case LIST -> {
                // Steht als [10, 20] in der Datei, im Befehl reicht 10,20. auto löscht die eigenen Werte.
                List<Integer> list = new ArrayList<>();
                if (v.equals("auto")) return list;
                for (String part : v.replaceAll("[\\[\\]\\s]", "").split(",")) {
                    if (part.isEmpty()) continue;
                    if (!part.matches("\\d{1,4}") || Integer.parseInt(part) < min || Integer.parseInt(part) > max) {
                        throw new IllegalArgumentException(path + " braucht Zahlen von " + min + " bis " + max + ", zum Beispiel 10,20");
                    }
                    list.add(Integer.parseInt(part));
                }
                return List.copyOf(list);
            }
            default -> {
                Material m = Material.matchMaterial(v);
                if (m == null || !m.isItem() || m.isAir()) throw new IllegalArgumentException(path + ": unbekanntes Item \"" + raw + "\"");
                return m;
            }
        }
    }

    /** Wert nach einem Klick im Menü. Items laufen nicht hierüber, die werden aus dem Inventar gewählt. */
    Object next(Object current, ClickType click) {
        return switch (kind) {
            case BOOL -> !(Boolean) current;
            case GROWTH -> GROWTH.get((GROWTH.indexOf(current) + 1) % GROWTH.size());
            case INT -> Math.clamp((Integer) current + (click.isRightClick() ? -1 : 1) * (click.isShiftClick() ? 10 : 1), min, max);
            case ITEM, LIST -> current;
        };
    }

    /** So steht der Wert im Menü. */
    String show(Object value) {
        return switch (kind) {
            case BOOL -> (Boolean) value ? "An" : "Aus";
            case GROWTH -> switch ((String) value) {
                case "fixed" -> "Immer gleich";
                case "double" -> "Verdoppelt sich";
                default -> "Steigt gleichmäßig";
            };
            case ITEM -> itemName((Material) value);
            case LIST -> ((List<?>) value).isEmpty() ? "automatisch" : value.toString();
            case INT -> value.toString();
        };
    }

    /** So steht der Wert in der Datei. */
    static Object toConfig(Object value) {
        return value instanceof Material m ? m.name() : value;
    }

    static String itemName(Material m) {
        return pretty(m.name());
    }

    /** Macht aus GOLDEN_CARROT ein lesbares "Golden carrot". */
    static String pretty(String key) {
        String s = key.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Preis für den Schritt auf diese Stufe. level 1 ist der erste Kauf. */
    static int costFor(int baseCost, int level, String growth) {
        long cost = switch (growth) {
            case "fixed" -> baseCost;
            case "double" -> (long) baseCost << Math.min(level - 1, 20);
            default -> (long) baseCost * level;
        };
        return (int) Math.min(cost, MAX_COST);
    }
}
