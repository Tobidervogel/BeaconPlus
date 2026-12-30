package de.tobi.beaconplus;

import de.tobi.beaconplus.BeaconPlus.Effect;
import de.tobi.beaconplus.Specials.Special;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

/** Einstellungsmenü für Operatoren: Server-Einstellungen, Effektliste, einzelner Effekt, neuer Effekt. */
final class SettingsMenu {

    /** Wohin ein geänderter Wert gespeichert wird: config.yml oder effects.yml. */
    private interface Save {
        void save(Object value) throws IOException, InvalidConfigurationException;
    }

    /** Beschriftung der Reihen, gleiche Reihenfolge wie in Setting.SERVER. */
    private static final String[] GROUPS = {"&bSpieler", "&bBezahlung", "&bReichweite", "&bWirkung", "&bSonstiges"};

    /** Die offiziellen deutschen Namen aus den Spieldateien, dahinter eine kurze Wirkung und das Item als Symbol, falls die Bilder fehlen. */
    private static final Map<String, String> GERMAN = Map.ofEntries(
            Map.entry("absorption", "Absorption|zusätzliche Herzen|GOLDEN_APPLE"),
            Map.entry("bad_omen", "Drohendes Unheil|lockt Plünderer an|OMINOUS_BOTTLE"),
            Map.entry("blindness", "Blindheit|kaum Sicht|INK_SAC"),
            Map.entry("breath_of_the_nautilus", "Atem des Nautilus|Atem bleibt stehen|NAUTILUS_SHELL"),
            Map.entry("conduit_power", "Meereskraft|stark unter Wasser|CONDUIT"),
            Map.entry("darkness", "Dunkelheit|es wird dunkel|ECHO_SHARD"),
            Map.entry("dolphins_grace", "Gunst des Delfins|schwimmt schneller|HEART_OF_THE_SEA"),
            Map.entry("fire_resistance", "Feuerresistenz|Feuer tut nicht weh|MAGMA_CREAM"),
            Map.entry("freezing", "Frost|friert ein|ICE"),
            Map.entry("glowing", "Leuchten|weithin sichtbar|SPECTRAL_ARROW"),
            Map.entry("haste", "Eile|baut schneller ab|GOLDEN_PICKAXE"),
            Map.entry("health_boost", "Extraenergie|mehr Herzen|GLISTERING_MELON_SLICE"),
            Map.entry("hero_of_the_village", "Held des Dorfes|billiger handeln|EMERALD"),
            Map.entry("hunger", "Hunger|macht hungrig|ROTTEN_FLESH"),
            Map.entry("infested", "Befallen|lockt Silberfische|SILVERFISH_SPAWN_EGG"),
            Map.entry("invisibility", "Unsichtbarkeit|macht unsichtbar|GLASS"),
            Map.entry("jump_boost", "Sprungkraft|springt höher|RABBIT_FOOT"),
            Map.entry("levitation", "Schwebekraft|schwebt nach oben|SHULKER_SHELL"),
            Map.entry("luck", "Glück|bessere Beute|CHEST"),
            Map.entry("mining_fatigue", "Abbaulähmung|baut langsamer ab|WOODEN_PICKAXE"),
            Map.entry("nausea", "Übelkeit|Bild schwankt|PUFFERFISH"),
            Map.entry("night_vision", "Nachtsicht|sieht im Dunkeln|GOLDEN_CARROT"),
            Map.entry("oozing", "Schleimen|lässt Schleime da|SLIME_BALL"),
            Map.entry("poison", "Vergiftung|nimmt Leben|SPIDER_EYE"),
            Map.entry("raid_omen", "Drohender Überfall|Überfall kommt|CROSSBOW"),
            Map.entry("regeneration", "Regeneration|heilt schneller|GHAST_TEAR"),
            Map.entry("resistance", "Resistenz|weniger Schaden|IRON_CHESTPLATE"),
            Map.entry("slow_falling", "Sanfter Fall|fällt langsam|PHANTOM_MEMBRANE"),
            Map.entry("slowness", "Langsamkeit|läuft langsamer|SOUL_SAND"),
            Map.entry("speed", "Schnelligkeit|läuft schneller|SUGAR"),
            Map.entry("strength", "Stärke|schlägt härter zu|IRON_SWORD"),
            Map.entry("trial_omen", "Drohende Prüfung|schwerere Prüfung|TRIAL_KEY"),
            Map.entry("unluck", "Pech|schlechtere Beute|DEAD_BUSH"),
            Map.entry("water_breathing", "Unterwasseratmung|atmet unter Wasser|TURTLE_HELMET"),
            Map.entry("weakness", "Schwäche|schlägt schwächer|WOODEN_SWORD"),
            Map.entry("weaving", "Weben|lässt Netze da|COBWEB"),
            Map.entry("wind_charged", "Windgeladen|Windstoß am Ende|BREEZE_ROD"),
            Map.entry("wither", "Verdorrung|nimmt Leben|WITHER_ROSE"));

    private final BeaconPlus plugin;

    SettingsMenu(BeaconPlus plugin) {
        this.plugin = plugin;
    }

    /** Eine einfache Liste ohne Beacon-Hintergrund. */
    private void open(Player p, String title, Consumer<Page> draw) {
        Page.open(plugin, p, false, title, SettingsMenu::isAdmin, draw);
    }

    /** Wird bei jedem Klick geprüft, falls jemand das Recht verliert, während das Menü offen ist. */
    private static boolean isAdmin(Player p) {
        return p.hasPermission("beaconplus.admin");
    }

    /** Startseite: je Gruppe eine Reihe, vorne ein Schild mit dem Namen. */
    void openServer(Player p) {
        open(p, "BeaconPlus: Einstellungen", page -> {
            for (int row = 0; row < Setting.SERVER.size(); row++) {
                page.put(row * 9, Page.icon(Material.OAK_SIGN, GROUPS[row], List.of()), null);
                List<Setting> group = Setting.SERVER.get(row);
                for (int i = 0; i < group.size(); i++) {
                    Setting s = group.get(i);
                    setting(page, row * 9 + 1 + i, s, plugin.value(s.path()), v -> plugin.setServer(s, v));
                }
            }
            page.put(14, Page.icon(Material.GOLD_NUGGET, "&ePreise der Effekte", List.of("&7Für jede Stufe einzeln einstellbar")), c -> openEffects(p, true));
            page.put(44, Page.icon(Material.WRITABLE_BOOK, "&eJetzt nach Updates suchen", List.of("&7Das Ergebnis steht im Chat")),
                    c -> plugin.checkForUpdate(p));
            page.put(45, Page.icon(Material.BEACON, "&aEffekte", List.of("&7Effekte hinzufügen, ändern, entfernen")), c -> openEffects(p, false));
            page.put(53, Page.icon(Material.BARRIER, "&cSchließen", List.of()), c -> Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory()));
        });
    }

    /** Liste aller Effekte aus effects.yml, 45 je Seite. Ein Klick führt zum Effekt oder gleich zu seinen Preisen. */
    private void openEffects(Player p, boolean prices) {
        int[] page = {0};
        open(p, prices ? "BeaconPlus: Preise" : "BeaconPlus: Effekte", list -> {
            List<Effect> all = List.copyOf(plugin.effects.values());
            page[0] = Math.clamp(page[0], 0, Math.max(0, (all.size() - 1) / 45));
            for (int i = 0; i < 45 && page[0] * 45 + i < all.size(); i++) {
                Effect e = all.get(page[0] * 45 + i);
                list.put(i, Page.label(list.symbol(e, false), e.name(), List.of("&7" + e.typeName(), "&7Ab Pyramide: &f" + e.minTier(), "&7Höchste Stufe: &f" + e.maxLevel(),
                        "&7Preis: &f" + priceList(e), e.enabled() ? "&aEingeschaltet" : "&cAusgeschaltet",
                        "&eKlicken zum Bearbeiten")), c -> {
                    if (prices) openPrices(p, e.id(), () -> openEffects(p, true));
                    else openEffect(p, e.id());
                });
            }
            list.put(45, Page.icon(Material.ARROW, "&7Zurück", List.of()), c -> openServer(p));
            if (page[0] > 0) list.put(48, Page.icon(Material.ARROW, "&eVorherige Seite", List.of()), c -> page[0]--);
            list.put(49, Page.icon(Material.LIME_DYE, "&aEffekt hinzufügen", List.of("&7Alle Effekte des Spiels zur Auswahl")), c -> openAdd(p));
            if ((page[0] + 1) * 45 < all.size()) list.put(50, Page.icon(Material.ARROW, "&eNächste Seite", List.of()), c -> page[0]++);
        });
    }

    /** Einstellungen eines einzelnen Effekts, im selben Stil wie das Menü am Beacon. */
    private void openEffect(Player p, String id) {
        Page.open(plugin, p, true, "BeaconPlus: " + id, SettingsMenu::isAdmin, page -> {
            Effect e = plugin.effects.get(id);
            page.button(53, Page.Look.NORMAL, page.pack ? null : new ItemStack(Material.LIME_DYE), "&aFertig", List.of("&7Alles ist schon gespeichert"), c -> openEffects(p, false));
            page.glyph(Page.check(5), Page.x(8) + 2);
            if (e == null) return; // inzwischen gelöscht

            page.centered(8, 62, 100, ChatColor.WHITE, "Verfügbar ab");
            for (int row = 0; row < 4; row++) {
                int tier = row + 1;
                boolean chosen = e.minTier() == tier;
                page.glyph(Page.pyramid(tier, true), 12);
                page.button(row * 9, chosen ? Page.Look.SELECTED : Page.Look.NORMAL, null, "&eAb Pyramide " + tier,
                        List.of(chosen ? "&aSo ist es eingestellt" : "&7Klicken zum Einstellen", "&7Darunter wirkt der Effekt nicht"), c -> plugin.setEffect(id, "min-tier", tier));
                if (chosen) page.glyph(Page.check(row), Page.x(0) + 2);
                page.text(Page.textLine(row), 58, chosen ? ChatColor.WHITE : ChatColor.GRAY, "Pyramide " + tier);
            }

            page.centered(90, 62, 100, ChatColor.YELLOW, e.name());

            // Rechts: beim Fliegen die Höhe der letzten drei Stufen und darunter ihre Anzahl, sonst nur die höchste Stufe.
            boolean flying = e.special() == Special.FLY;
            page.centered(8, 169, 100, ChatColor.WHITE, flying ? "Höhe je Stufe" : "Höchste Stufe");
            int first = Math.max(1, e.maxLevel() - 2);
            for (int level = first; flying && level <= e.maxLevel(); level++) {
                int at = level;
                page.centered(Page.textLine(level - first), Page.x(5) + 9, 18, ChatColor.GRAY, BeaconMenu.roman(level));
                stepper(page, level - first, 7, "Flughöhe auf Stufe " + BeaconMenu.roman(level), "Blöcke über dem Beacon", e.height(level), Setting.find(Setting.EFFECT, "heights"), v -> {
                    List<Integer> heights = new ArrayList<>();
                    for (int n = 1; n <= e.maxLevel(); n++) heights.add(n == at ? (Integer) v : e.height(n));
                    plugin.setEffect(id, "heights", heights);
                });
            }
            Setting max = Setting.find(Setting.EFFECT, "max-level");
            stepper(page, flying ? 3 : 1, 7, max.label(), max.hint(), e.maxLevel(), max, v -> plugin.setEffect(id, "max-level", v));
            if (flying) page.centered(90, 169, 100, ChatColor.GRAY, "Zahl der Stufen");

            // Unterste Reihe: die übrigen Einstellungen, in der Mitte das Löschen.
            setting(page, 45, Setting.find(Setting.EFFECT, "enabled"), e.enabled(), v -> plugin.setEffect(id, "enabled", v));
            setting(page, 46, Setting.find(Setting.EFFECT, "players"), e.players(), v -> plugin.setEffect(id, "players", v));
            setting(page, 47, Setting.find(Setting.EFFECT, "icon"), e, v -> plugin.setEffect(id, "icon", v));
            setting(page, 48, Setting.find(Setting.EFFECT, "item"), e.item(), v -> plugin.setEffect(id, "item", v));
            page.button(49, Page.Look.NORMAL, new ItemStack(Material.GOLD_NUGGET), "&ePreise", List.of("&7Aktuell: &f" + priceList(e), "&eKlicken zum Einstellen"),
                    c -> openPrices(p, id, () -> openEffect(p, id)));
            // Löschen braucht zwei Klicks.
            page.button(51, page.confirmDelete ? Page.Look.SELECTED : Page.Look.NORMAL, new ItemStack(Material.TNT), page.confirmDelete ? "&4Wirklich löschen?" : "&cEffekt löschen",
                    List.of(page.confirmDelete ? "&cNoch einmal klicken" : "&7Verschwindet an allen Beacons"), c -> {
                if (!page.confirmDelete) {
                    page.confirmDelete = true;
                    return;
                }
                plugin.removeEffect(id);
                openEffects(p, false);
            });
        });
    }

    /** Preise der ersten Stufen in einer Zeile, zum Beispiel "8, 16, 24, 32 Diamond". */
    private String priceList(Effect e) {
        StringBuilder out = new StringBuilder();
        for (int level = 1; level <= Math.min(e.maxLevel(), 5); level++) out.append(level > 1 ? ", " : "").append(e.cost(level, plugin.growth()));
        return out + (e.maxLevel() > 5 ? " ..." : "") + " " + Setting.itemName(e.item());
    }

    /** Preise eines Effekts: links Grundpreis und Item, rechts jede Stufe einzeln, vier je Seite. */
    private void openPrices(Player p, String id, Runnable back) {
        int[] part = {0};
        Page.open(plugin, p, true, "BeaconPlus: Preise", SettingsMenu::isAdmin, page -> {
            Effect e = plugin.effects.get(id);
            page.button(53, Page.Look.NORMAL, page.pack ? null : new ItemStack(Material.LIME_DYE), "&aFertig", List.of("&7Alles ist schon gespeichert"), c -> back.run());
            page.glyph(Page.check(5), Page.x(8) + 2);
            if (e == null) return; // inzwischen gelöscht

            page.centered(8, 62, 100, ChatColor.WHITE, "Grundpreis");
            Setting base = Setting.find(Setting.EFFECT, "base-cost");
            stepper(page, 0, 1, "Grundpreis", "Daraus wachsen alle Stufen ohne eigenen Preis", e.baseCost(), base, v -> plugin.setEffect(id, "base-cost", v));
            page.centered(40, 62, 100, ChatColor.GRAY, "Bezahlt wird mit");
            setting(page, 19, Setting.find(Setting.EFFECT, "item"), e.item(), v -> plugin.setEffect(id, "item", v));
            boolean own = !e.prices().isEmpty();
            page.button(28, Page.Look.of(!own, false), new ItemStack(Material.COMPARATOR), "&eAlle Stufen automatisch", List.of(own ? "&7Klicken löscht die eigenen Preise" : "&aSo ist es eingestellt",
                    "&7Automatisch: " + Setting.find(Setting.SERVER.get(1), "payment.growth").show(plugin.growth())), c -> plugin.setEffect(id, "prices", null));
            page.centered(90, 62, 100, ChatColor.YELLOW, e.name());

            page.centered(8, 169, 100, ChatColor.WHITE, "Preis je Stufe");
            int pages = (e.maxLevel() + 3) / 4;
            part[0] = Math.clamp(part[0], 0, pages - 1);
            Setting prices = Setting.find(Setting.EFFECT, "prices");
            for (int row = 0; row < 4 && part[0] * 4 + row < e.maxLevel(); row++) {
                int at = part[0] * 4 + row + 1;
                page.centered(Page.textLine(row), Page.x(5) + 9, 18, ChatColor.GRAY, BeaconMenu.roman(at));
                stepper(page, row, 7, "Preis für Stufe " + BeaconMenu.roman(at), "Nur für diese Stufe, die Stufen davor kosten extra", e.cost(at, plugin.growth()), prices, v -> {
                    // Alle Stufen bis zur geänderten festschreiben, die danach bleiben automatisch.
                    List<Integer> list = new ArrayList<>(e.prices());
                    for (int n = list.size() + 1; n <= at; n++) list.add(e.cost(n, plugin.growth()));
                    list.set(at - 1, (Integer) v);
                    plugin.setEffect(id, "prices", list);
                });
            }
            if (pages == 1) return;
            String position = (part[0] + 1) + "/" + pages;
            page.centered(90, 169, 60, ChatColor.GRAY, position);
            if (part[0] > 0) page.arrow(42, Page.PREVIOUS, "&eVorherige Stufen", position, c -> part[0]--);
            if (part[0] < pages - 1) page.arrow(44, Page.NEXT, "&eNächste Stufen", position, c -> part[0]++);
        });
    }

    /** Minus, Wert, Plus nebeneinander, der Wert steht in der Spalte column. */
    private void stepper(Page page, int row, int column, String name, String hint, int value, Setting limits, Save save) {
        List<String> lore = List.of("&7" + hint, "&7Aktuell: &f" + value, "&eMit Umschalttaste 10er-Schritte");
        for (int sign = -1; sign <= 1; sign += 2) {
            int slot = row * 9 + column + sign;
            int step = sign;
            page.button(slot, Page.Look.NORMAL, page.pack ? null : new ItemStack(sign < 0 ? Material.RED_DYE : Material.GREEN_DYE), "&e" + name + (sign < 0 ? " senken" : " erhöhen"), lore,
                    c -> save.save(Math.clamp(value + step * (c.isShiftClick() ? 10 : 1), limits.min(), limits.max())));
            page.centered(Page.textLine(row), Page.x(slot % 9) + 9, 18, ChatColor.WHITE, sign < 0 ? "-" : "+");
        }
        // Zwischen die Knöpfe passen drei Ziffern, aus 1536 wird deshalb 1,5k. Der Hinweis zeigt die genaue Zahl.
        String shown = value < 1000 ? String.valueOf(value) : value / 1000 + "," + value % 1000 / 100 + "k";
        page.centered(Page.textLine(row), Page.x(column) + 9, 18, ChatColor.GREEN, shown);
        if (!page.pack) page.put(row * 9 + column, Page.icon(Material.PAPER, "&f" + name + ": " + value, List.of()), null);
    }

    /** Auswahl für einen neuen Effekt: zuerst die Spezialeffekte, dann alle aus Minecraft nach Alphabet. */
    // ponytail: eine Seite reicht für alle Effekte von 26.3, weitere gehen über /beaconplus effect add
    private void openAdd(Player p) {
        open(p, "BeaconPlus: Neuer Effekt", page -> {
            int slot = 0;
            for (Special s : Special.values()) {
                String key = s.name().toLowerCase(Locale.ROOT);
                page.put(slot++, Page.label(page.pack ? Page.model(key) : new ItemStack(s.icon), "&d" + s.label,
                        List.of("&7" + s.hint, "&dSpezialeffekt von BeaconPlus", "&aKlicken zum Hinzufügen")), c -> add(p, key, "&d" + s.label, s.key()));
            }
            List<PotionEffectType> types = new ArrayList<>();
            for (PotionEffectType t : Registry.EFFECT) if (!t.isInstant()) types.add(t);
            types.sort(Comparator.comparing(SettingsMenu::germanName));
            for (PotionEffectType t : types) {
                if (slot >= 45) break;
                String key = t.getKey().getKey();
                page.put(slot++, Page.label(page.pack ? Page.model(key) : Page.plainSymbol(t), "&f" + germanName(t), List.of("&7" + key, "&aKlicken zum Hinzufügen")),
                        c -> add(p, key, germanName(t), t.getKey().toString()));
            }
            page.put(45, Page.icon(Material.ARROW, "&7Zurück", List.of()), c -> openEffects(p, false));
        });
    }

    /** Derselbe Effekt darf mehrfach vorkommen, zum Beispiel einmal billig und einmal stark. */
    private void add(Player p, String key, String name, String type) throws IOException, InvalidConfigurationException {
        String id = key;
        for (int n = 2; plugin.effects.containsKey(id); n++) id = key + "_" + n;
        plugin.addEffect(id, name, type, 1);
        openEffect(p, id);
    }

    private static String germanName(PotionEffectType t) {
        String key = t.getKey().getKey();
        return GERMAN.getOrDefault(key, Setting.pretty(key)).split("\\|")[0];
    }

    /** Kurze Wirkung eines Effekts. Leer bei Effekten, die erst nach dieser Version dazukamen. */
    static String brief(Effect e, int level) {
        if (e.special() == Special.MORE_XP) return (level + 1) + "x Erfahrung";
        if (e.special() != null) return e.special().brief;
        String[] parts = GERMAN.getOrDefault(e.typeName(), "").split("\\|");
        return parts.length > 1 ? parts[1] : "";
    }

    /** Alle kurzen Wirkungen, für den Selbsttest beim Bauen. */
    static List<String> briefs() {
        List<String> all = new ArrayList<>(List.of("bis 999 Blöcke hoch", "10x Erfahrung"));
        GERMAN.values().forEach(v -> all.add(v.split("\\|")[1]));
        for (Special special : Special.values()) all.add(special.brief);
        return all;
    }

    /** Das Item, das für einen Effekt steht, oder null bei Effekten, die erst nach dieser Version dazukamen. */
    static Material icon(String effect) {
        String entry = GERMAN.get(effect);
        return entry == null ? null : Material.valueOf(entry.split("\\|")[2]);
    }

    /** Alle Effekte mit eigenem Symbol, für den Selbsttest beim Bauen. */
    static Iterable<String> known() {
        return GERMAN.keySet();
    }

    /** Ein Feld für eine Einstellung. Schalter und Zahlen ändern sich direkt, Items wählt man aus dem eigenen Inventar. */
    private void setting(Page page, int slot, Setting s, Object value, Save save) {
        boolean picking = s.path().equals(page.pickingPath);
        boolean isIcon = value instanceof Effect;
        String shown = !(value instanceof Effect e) ? s.show(value) : e.icon() == null ? "automatisch" : s.show(e.icon());
        List<String> lore = new ArrayList<>(List.of("&7" + s.hint(), "&7Aktuell: &f" + shown));
        switch (s.kind()) {
            case BOOL, GROWTH -> lore.add("&eKlicken zum Umschalten");
            case INT -> {
                lore.add("&eLinksklick +1, Rechtsklick -1");
                lore.add("&eMit Umschalttaste 10er-Schritte");
            }
            default -> lore.add(picking ? "&aKlicke jetzt unten in deinem Inventar auf das Item" : "&eKlicken, dann Item im Inventar wählen");
        }
        ItemStack stack = value instanceof Effect e ? page.symbol(e, false) : new ItemStack(s.kind() == Setting.Kind.ITEM ? (Material) value : s.icon());
        String tone = s.kind() == Setting.Kind.BOOL ? (Boolean) value ? "&a" : "&c" : "&e";
        page.button(slot, Page.Look.of(Boolean.TRUE.equals(value), picking), stack, tone + s.label(), lore, click -> {
            if (s.kind() != Setting.Kind.ITEM) {
                save.save(s.next(value, click));
                return;
            }
            if (isIcon && click.isRightClick()) {
                save.save(null);
                return;
            }
            page.pickingPath = s.path();
            page.picker = m -> {
                try {
                    save.save(m);
                } catch (IOException | InvalidConfigurationException ex) {
                    throw new IllegalArgumentException(ex.getMessage(), ex);
                }
            };
        });
    }
}
