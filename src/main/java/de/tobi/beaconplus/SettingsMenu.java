package de.tobi.beaconplus;

import de.tobi.beaconplus.BeaconPlus.Effect;
import de.tobi.beaconplus.Specials.Special;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffectType;

/** Einstellungsmenü für Operatoren: Server-Einstellungen, Effektliste, einzelner Effekt, neuer Effekt. */
final class SettingsMenu implements Listener {

    /** Was ein Klick auf ein Feld auslöst. */
    private interface Action {
        void run(ClickType click) throws IOException, InvalidConfigurationException;
    }

    /** Eine offene Seite. draw füllt sie nach jedem Klick neu. */
    private static final class Page implements InventoryHolder {
        final Map<Integer, Action> actions = new HashMap<>();
        Inventory inventory;
        Consumer<Page> draw;
        /** Gesetzt, während ein Item aus dem eigenen Inventar gewählt wird. */
        String pickingPath;
        Consumer<Material> picker;
        boolean confirmDelete;

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        void put(int slot, ItemStack icon, Action action) {
            inventory.setItem(slot, icon);
            actions.put(slot, action);
        }

        void redraw() {
            inventory.clear();
            actions.clear();
            draw.accept(this);
        }
    }

    /** Wohin ein geänderter Wert gespeichert wird: config.yml oder effects.yml. */
    private interface Save {
        void save(Object value) throws IOException, InvalidConfigurationException;
    }

    /** Beschriftung der Reihen, gleiche Reihenfolge wie in Setting.SERVER. */
    private static final String[] GROUPS = {"&bSpieler", "&bBezahlung", "&bReichweite", "&bWirkung", "&bSonstiges"};

    /** Die offiziellen deutschen Namen aus den Spieldateien. */
    private static final Map<String, String> GERMAN = Map.ofEntries(
            Map.entry("absorption", "Absorption"),
            Map.entry("bad_omen", "Drohendes Unheil"),
            Map.entry("blindness", "Blindheit"),
            Map.entry("breath_of_the_nautilus", "Atem des Nautilus"),
            Map.entry("conduit_power", "Meereskraft"),
            Map.entry("darkness", "Dunkelheit"),
            Map.entry("dolphins_grace", "Gunst des Delfins"),
            Map.entry("fire_resistance", "Feuerresistenz"),
            Map.entry("freezing", "Frost"),
            Map.entry("glowing", "Leuchten"),
            Map.entry("haste", "Eile"),
            Map.entry("health_boost", "Extraenergie"),
            Map.entry("hero_of_the_village", "Held des Dorfes"),
            Map.entry("hunger", "Hunger"),
            Map.entry("infested", "Befallen"),
            Map.entry("invisibility", "Unsichtbarkeit"),
            Map.entry("jump_boost", "Sprungkraft"),
            Map.entry("levitation", "Schwebekraft"),
            Map.entry("luck", "Glück"),
            Map.entry("mining_fatigue", "Abbaulähmung"),
            Map.entry("nausea", "Übelkeit"),
            Map.entry("night_vision", "Nachtsicht"),
            Map.entry("oozing", "Schleimen"),
            Map.entry("poison", "Vergiftung"),
            Map.entry("raid_omen", "Drohender Überfall"),
            Map.entry("regeneration", "Regeneration"),
            Map.entry("resistance", "Resistenz"),
            Map.entry("slow_falling", "Sanfter Fall"),
            Map.entry("slowness", "Langsamkeit"),
            Map.entry("speed", "Schnelligkeit"),
            Map.entry("strength", "Stärke"),
            Map.entry("trial_omen", "Drohende Prüfung"),
            Map.entry("unluck", "Pech"),
            Map.entry("water_breathing", "Unterwasseratmung"),
            Map.entry("weakness", "Schwäche"),
            Map.entry("weaving", "Weben"),
            Map.entry("wind_charged", "Windgeladen"),
            Map.entry("wither", "Verdorrung"));

    private final BeaconPlus plugin;

    SettingsMenu(BeaconPlus plugin) {
        this.plugin = plugin;
    }

    /** Baut ein Item als Knopf: Symbol, Name und Beschreibung. */
    static ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(color(name));
        meta.setLore(lore.stream().map(SettingsMenu::color).toList());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        stack.setItemMeta(meta);
        return stack;
    }

    private static String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    /** Öffnet eine Seite. draw beschreibt, was darauf liegt, und wird bei jeder Änderung neu aufgerufen. */
    private void open(Player p, String title, Consumer<Page> draw) {
        Page page = new Page();
        page.inventory = Bukkit.createInventory(page, 54, color(title));
        page.draw = draw;
        page.redraw();
        // Erst im nächsten Tick: aus einem Klick heraus darf man kein Inventar öffnen.
        Bukkit.getScheduler().runTask(plugin, () -> p.openInventory(page.inventory));
    }

    /** Startseite: je Gruppe eine Reihe, vorne ein Schild mit dem Namen. */
    void openServer(Player p) {
        open(p, "BeaconPlus: Einstellungen", page -> {
            for (int row = 0; row < Setting.SERVER.size(); row++) {
                page.put(row * 9, icon(Material.OAK_SIGN, GROUPS[row], List.of()), null);
                List<Setting> group = Setting.SERVER.get(row);
                for (int i = 0; i < group.size(); i++) {
                    Setting s = group.get(i);
                    setting(page, row * 9 + 1 + i, s, plugin.value(s.path()), v -> plugin.setServer(s, v));
                }
            }
            page.put(44, icon(Material.WRITABLE_BOOK, "&eJetzt nach Updates suchen", List.of("&7Das Ergebnis steht im Chat")),
                    c -> plugin.checkForUpdate(p));
            page.put(45, icon(Material.BEACON, "&aEffekte", List.of("&7Effekte hinzufügen, ändern, entfernen")), c -> openEffects(p));
            page.put(53, icon(Material.BARRIER, "&cSchließen", List.of()), c -> Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory()));
        });
    }

    /** Liste aller Effekte aus effects.yml. */
    private void openEffects(Player p) {
        open(p, "BeaconPlus: Effekte", page -> {
            int slot = 0;
            for (Effect e : plugin.effects.values()) {
                if (slot >= BeaconMenu.MAX_EFFECTS) break;
                page.put(slot++, icon(e.icon(), e.name(), List.of("&7" + e.typeName(), "&7Höchste Stufe: &f" + e.maxLevel(),
                        "&7Preis: &f" + e.baseCost() + "x " + Setting.itemName(e.item()), e.enabled() ? "&aEingeschaltet" : "&cAusgeschaltet",
                        "&eKlicken zum Bearbeiten")), c -> openEffect(p, e.id()));
            }
            page.put(45, icon(Material.ARROW, "&7Zurück", List.of()), c -> openServer(p));
            page.put(49, icon(Material.LIME_DYE, "&aEffekt hinzufügen", List.of("&7Alle Effekte des Spiels zur Auswahl")), c -> openAdd(p));
        });
    }

    /** Einstellungen eines einzelnen Effekts. Löschen braucht zwei Klicks. */
    private void openEffect(Player p, String id) {
        open(p, "BeaconPlus: " + id, page -> {
            Effect e = plugin.effects.get(id);
            page.put(45, icon(Material.ARROW, "&7Zurück", List.of()), c -> openEffects(p));
            if (e == null) return; // inzwischen gelöscht
            page.put(4, icon(e.icon(), e.name(), List.of("&7" + e.typeName(), "&7Umbenennen im Chat:", "&f/beaconplus effect name " + id)), null);
            Map<String, Object> now = Map.of("enabled", e.enabled(), "players", e.players(), "max-level", e.maxLevel(), "min-tier", e.minTier(),
                    "item", e.item(), "base-cost", e.baseCost(), "icon", e.icon());
            int slot = 19;
            for (Setting s : Setting.EFFECT) setting(page, slot++, s, now.get(s.path()), v -> plugin.setEffect(id, s.path(), v));
            page.put(53, icon(Material.TNT, page.confirmDelete ? "&4Wirklich löschen?" : "&cEffekt löschen",
                    List.of(page.confirmDelete ? "&cNoch einmal klicken" : "&7Verschwindet an allen Beacons")), c -> {
                if (!page.confirmDelete) {
                    page.confirmDelete = true;
                    return;
                }
                plugin.removeEffect(id);
                openEffects(p);
            });
        });
    }

    /** Auswahl für einen neuen Effekt: zuerst die Spezialeffekte, dann alle aus Minecraft nach Alphabet. */
    // ponytail: eine Seite reicht für alle Effekte von 26.3, weitere gehen über /beaconplus effect add
    private void openAdd(Player p) {
        open(p, "BeaconPlus: Neuer Effekt", page -> {
            int slot = 0;
            for (Special s : Special.values()) {
                page.put(slot++, icon(s.icon, "&d" + s.label, List.of("&7" + s.hint, "&dSpezialeffekt von BeaconPlus", "&aKlicken zum Hinzufügen")),
                        c -> add(p, s.name().toLowerCase(Locale.ROOT), "&d" + s.label, s.key(), s.icon));
            }
            List<PotionEffectType> types = new ArrayList<>();
            for (PotionEffectType t : Registry.EFFECT) if (!t.isInstant()) types.add(t);
            types.sort(Comparator.comparing(SettingsMenu::germanName));
            for (PotionEffectType t : types) {
                if (slot >= 45) break;
                ItemStack stack = icon(Material.POTION, "&f" + germanName(t), List.of("&7" + t.getKey().getKey(), "&aKlicken zum Hinzufügen"));
                PotionMeta meta = (PotionMeta) stack.getItemMeta();
                meta.setColor(t.getColor());
                stack.setItemMeta(meta);
                page.put(slot++, stack, c -> add(p, t.getKey().getKey(), germanName(t), t.getKey().toString(), Material.POTION));
            }
            page.put(45, icon(Material.ARROW, "&7Zurück", List.of()), c -> openEffects(p));
        });
    }

    /** Derselbe Effekt darf mehrfach vorkommen, zum Beispiel einmal billig und einmal stark. */
    private void add(Player p, String key, String name, String type, Material icon) throws IOException, InvalidConfigurationException {
        String id = key;
        for (int n = 2; plugin.effects.containsKey(id); n++) id = key + "_" + n;
        plugin.addEffect(id, name, type, 1);
        plugin.setEffect(id, "icon", icon);
        openEffect(p, id);
    }

    private static String germanName(PotionEffectType t) {
        String key = t.getKey().getKey();
        return GERMAN.getOrDefault(key, Setting.pretty(key));
    }

    /** Ein Feld für eine Einstellung. Schalter und Zahlen ändern sich direkt, Items wählt man aus dem eigenen Inventar. */
    private void setting(Page page, int slot, Setting s, Object value, Save save) {
        boolean picking = s.path().equals(page.pickingPath);
        List<String> lore = new ArrayList<>(List.of("&7" + s.hint(), "&7Aktuell: &f" + s.show(value)));
        switch (s.kind()) {
            case BOOL, GROWTH -> lore.add("&eKlicken zum Umschalten");
            case INT -> {
                lore.add("&eLinksklick +1, Rechtsklick -1");
                lore.add("&eMit Umschalttaste 10er-Schritte");
            }
            case ITEM -> lore.add(picking ? "&aKlicke jetzt unten in deinem Inventar auf das Item" : "&eKlicken, dann Item im Inventar wählen");
        }
        Material material = s.kind() == Setting.Kind.ITEM ? (Material) value : s.icon();
        String tone = s.kind() == Setting.Kind.BOOL ? (Boolean) value ? "&a" : "&c" : "&e";
        page.put(slot, icon(material, tone + s.label(), lore), click -> {
            if (s.kind() != Setting.Kind.ITEM) {
                save.save(s.next(value, click));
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

    /** Wie im Beacon-Menü: nichts hineinziehen, nichts herausnehmen. */
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Page) event.setCancelled(true);
    }

    /** Prüft das Recht bei jedem Klick neu, falls es jemand verliert, während das Menü offen ist. */
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Page page)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p) || !event.isLeftClick() && !event.isRightClick()) return;
        if (!p.hasPermission("beaconplus.admin")) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            return;
        }
        try {
            if (event.getClickedInventory() == page.inventory) {
                Action action = page.actions.get(event.getSlot());
                if (action == null) return;
                boolean wasConfirming = page.confirmDelete;
                page.pickingPath = null;
                page.picker = null;
                action.run(event.getClick());
                if (wasConfirming) page.confirmDelete = false;
            } else if (page.picker != null && event.getCurrentItem() != null && !event.getCurrentItem().getType().isAir()) {
                page.picker.accept(event.getCurrentItem().getType());
                page.pickingPath = null;
                page.picker = null;
            } else {
                return;
            }
        } catch (IllegalArgumentException | IOException | InvalidConfigurationException ex) {
            p.sendMessage(plugin.msg("prefix") + ChatColor.RED + "Nicht geändert: " + ex.getMessage());
        }
        page.redraw();
    }
}
