package de.tobi.beaconplus;

import de.tobi.beaconplus.Specials.Special;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Startpunkt des Plugins. Der Server ruft {@link #onEnable()} beim Start und {@link #onDisable()} beim Beenden auf.
 *
 * <p>So hängen die Klassen zusammen:
 * <ul>
 *   <li>{@code BeaconPlus}: Start, Config, Befehle und der Takt, der die Effekte verteilt</li>
 *   <li>{@link BeaconMenu}: das Menü am Beacon</li>
 *   <li>{@link SettingsMenu}: das Einstellungsmenü für Operatoren</li>
 *   <li>{@link Page}: zeichnet beide Menüs, {@link Pack}: schickt den Spielern die Bilder dafür</li>
 *   <li>{@link Setting}: Liste aller Einstellungen mit ihren erlaubten Werten</li>
 *   <li>{@link Specials}: Effekte, die es in Minecraft nicht gibt, zum Beispiel Gleiten</li>
 *   <li>{@link BeaconStore}: speichert in beacons.yml, was an welchem Beacon aktiv ist</li>
 *   <li>{@link Signature} und {@link Updater}: Prüfung der Jar und automatische Updates</li>
 * </ul>
 *
 * <p>Guter Einstieg zum Lesen: erst {@link #onEnable()}, dann {@link #applyEffects()}.
 */
public final class BeaconPlus extends JavaPlugin {

    /**
     * Ein Eintrag aus effects.yml, fertig geprüft. Genau eins von type und special ist gesetzt:
     * type bei Effekten aus Minecraft, special bei denen von BeaconPlus. icon ist null, solange der Operator keins gewählt hat.
     */
    record Effect(String id, String name, PotionEffectType type, Special special, Material icon, int maxLevel, Material item, int baseCost,
            boolean enabled, boolean players, int minTier, List<Integer> heights, List<Integer> prices) {

        String typeName() {
            return special != null ? special.key() : type.getKey().getKey();
        }

        /** Flughöhe in Blöcken über dem Beacon. Fehlt eine Angabe, kommen je Stufe 10 dazu. */
        int height(int level) {
            if (level <= heights.size()) return heights.get(level - 1);
            return (heights.isEmpty() ? 0 : heights.getLast()) + 10 * (level - heights.size());
        }

        /** Preis nur für diese Stufe. Hat der Operator keinen eigenen festgelegt, wächst er aus dem Grundpreis. */
        int cost(int level, String growth) {
            return level <= prices.size() ? prices.get(level - 1) : Setting.costFor(baseCost, level, growth);
        }
    }

    /** So oft verteilt das Plugin die Effekte. 20 Ticks sind eine Sekunde, 80 also vier, genau wie beim normalen Beacon. */
    private static final int TICK_INTERVAL = 80;

    /** Alle Effekte aus effects.yml. LinkedHashMap behält die Reihenfolge der Datei, so stehen sie auch im Menü. */
    final Map<String, Effect> effects = new LinkedHashMap<>();
    BeaconStore store;
    /** Geprüfte Werte aus config.yml, Schlüssel ist der Pfad. */
    private final Map<String, Object> values = new HashMap<>();
    SettingsMenu settingsMenu;
    Pack pack;
    private Specials specials;
    private File effectsFile;
    private boolean configBroken;

    @Override
    public void onEnable() {
        // Zuerst die eigene Jar prüfen. Nur das unveränderte Original startet.
        try {
            Signature.verify(getFile());
        } catch (IOException ex) {
            getLogger().severe("Diese Jar ist nicht original, BeaconPlus startet nicht: " + ex.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        // Die Vorlagen aus der Jar in den Plugin-Ordner legen, aber nur, wenn dort noch nichts liegt.
        effectsFile = new File(getDataFolder(), "effects.yml");
        saveDefaultConfig();
        if (!effectsFile.exists()) saveResource("effects.yml", false);
        store = new BeaconStore(new File(getDataFolder(), "beacons.yml"), getLogger());
        try {
            store.load();
        } catch (IOException | InvalidConfigurationException ex) {
            getLogger().log(Level.SEVERE, "beacons.yml ist nicht lesbar. BeaconPlus bleibt aus, damit keine Daten verloren gehen.", ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        // Config lesen, dann Ereignisse anmelden: ab da meldet der Server Klicks, Stürze und so weiter.
        reload();
        getLogger().info(effects.size() + " Effekte geladen, " + store.beacons.size() + " Beacons gespeichert.");
        settingsMenu = new SettingsMenu(this);
        specials = new Specials(this);
        pack = new Pack(this);
        pack.refresh();
        getServer().getPluginManager().registerEvents(specials, this);
        getServer().getPluginManager().registerEvents(pack, this);
        getServer().getPluginManager().registerEvents(new Page.Clicks(this), this);
        getServer().getPluginManager().registerEvents(new BeaconMenu(this), this);
        // Der Herzschlag des Plugins.
        getServer().getScheduler().runTaskTimer(this, this::applyEffects, TICK_INTERVAL, TICK_INTERVAL);
        if (flag("update.auto")) checkForUpdate(getServer().getConsoleSender());
    }

    @Override
    public void onDisable() {
        if (specials != null) getServer().getOnlinePlayers().forEach(specials::stop);
    }

    /** Liest beide Dateien neu. Liefert die gefundenen Probleme, leer heißt alles gut. */
    List<String> reload() {
        List<String> problems = new ArrayList<>();
        File configFile = new File(getDataFolder(), "config.yml");
        try {
            new YamlConfiguration().load(configFile);
            configBroken = false;
            reloadConfig();
            // Neue Schlüssel nach einem Plugin-Update ergänzen, eigene Werte bleiben.
            boolean missing = getConfig().getDefaults().getKeys(true).stream().anyMatch(k -> !getConfig().contains(k, true));
            if (missing) {
                getConfig().options().copyDefaults(true);
                saveConfig();
            }
        } catch (IOException | InvalidConfigurationException ex) {
            configBroken = true;
            problems.add("config.yml ist fehlerhaft, die bisherigen Werte gelten weiter: " + ex.getMessage());
        }
        // Bei kaputter Datei liefert getConfig() beim ersten Start die Standardwerte aus der Jar.
        Setting.SERVER.stream().flatMap(List::stream).forEach(s -> {
            try {
                values.put(s.path(), s.parse(getConfig().getString(s.path())));
            } catch (IllegalArgumentException ex) {
                Object standard = s.parse(getConfig().getDefaults().getString(s.path()));
                values.put(s.path(), standard);
                problems.add("config.yml: " + ex.getMessage() + ". Es gilt " + Setting.toConfig(standard) + ".");
            }
        });
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(effectsFile);
            effects.clear();
            for (String id : yaml.getKeys(false)) {
                try {
                    effects.put(id, readEffect(id, yaml.getConfigurationSection(id)));
                } catch (IllegalArgumentException ex) {
                    problems.add("Effekt \"" + id + "\" übersprungen: " + ex.getMessage());
                }
            }
        } catch (IOException | InvalidConfigurationException ex) {
            problems.add("effects.yml ist fehlerhaft, die bisherigen Effekte gelten weiter: " + ex.getMessage());
        }
        problems.forEach(getLogger()::warning);
        return problems;
    }

    /** Macht aus einem Abschnitt in effects.yml einen Effekt. Wirft mit verständlichem Grund, wenn etwas nicht stimmt. */
    private static Effect readEffect(String id, ConfigurationSection s) {
        if (!id.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Kennung nur aus a-z, 0-9, _ und -");
        if (s == null) throw new IllegalArgumentException("Angaben fehlen");
        String type = s.getString("type", "").toLowerCase(Locale.ROOT);
        Special special = Special.byKey(type);
        return new Effect(id, s.getString("name", id), special != null ? null : effectType(type), special,
                s.contains("icon") ? (Material) effectValue(s, "icon") : null, (Integer) effectValue(s, "max-level"), (Material) effectValue(s, "item"),
                (Integer) effectValue(s, "base-cost"), (Boolean) effectValue(s, "enabled"), (Boolean) effectValue(s, "players"),
                (Integer) effectValue(s, "min-tier"), list(s, "heights"), list(s, "prices"));
    }

    @SuppressWarnings("unchecked") // Kind.LIST liefert immer eine Liste von Zahlen
    private static List<Integer> list(ConfigurationSection s, String key) {
        return (List<Integer>) effectValue(s, key);
    }

    /** Gilt für alles, was bei einem Effekt in der Datei fehlt. */
    private static final Map<String, String> EFFECT_DEFAULTS = Map.of("max-level", "1", "item", "DIAMOND",
            "base-cost", "16", "enabled", "true", "players", "true", "min-tier", "1", "heights", "", "prices", "");

    private static Object effectValue(ConfigurationSection s, String key) {
        return Setting.find(Setting.EFFECT, key).parse(s.getString(key, EFFECT_DEFAULTS.get(key)));
    }

    /** Sucht den Effekt in der Liste des Servers. So gehen auch Effekte, die Minecraft später dazubekommt. */
    private static PotionEffectType effectType(String name) {
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
        PotionEffectType type = key == null || name.isEmpty() ? null : Registry.EFFECT.get(key);
        if (type == null) throw new IllegalArgumentException("unbekannter Effekt \"" + name + "\"");
        if (type.isInstant()) throw new IllegalArgumentException("Sofort-Effekt \"" + name + "\" geht am Beacon nicht");
        return type;
    }

    // Kurzformen für die Einstellungen aus config.yml: Schalter, Zahl, alles andere.
    boolean flag(String path) {
        return (Boolean) values.get(path);
    }

    int num(String path) {
        return (Integer) values.get(path);
    }

    /** Wie Preise ohne eigene Angabe mit der Stufe steigen. */
    String growth() {
        return (String) values.get("payment.growth");
    }

    Object value(String path) {
        return values.get(path);
    }

    /** Ändert eine Server-Einstellung. Liest die Datei vorher neu, damit Änderungen per FTP nicht verloren gehen. */
    void setServer(Setting s, Object value) {
        reload();
        if (configBroken) throw new IllegalArgumentException("config.yml ist fehlerhaft, bitte erst reparieren");
        getConfig().set(s.path(), Setting.toConfig(value));
        saveConfig();
        values.put(s.path(), value);
        if (s.path().equals("menu.pack")) pack.refresh();
    }

    // Die drei Änderungen an effects.yml: Datei laden, ändern, prüfen und erst dann speichern.
    // Schlägt readEffect fehl, bleibt die Datei, wie sie war.
    void setEffect(String id, String key, Object value) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = loadEffects(id, true);
        ConfigurationSection s = yaml.getConfigurationSection(id);
        s.set(key, Setting.toConfig(value));
        readEffect(id, s);
        yaml.save(effectsFile);
        reload();
    }

    void addEffect(String id, String name, String type, int maxLevel) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = loadEffects(id, false);
        ConfigurationSection s = yaml.createSection(id);
        s.set("name", name);
        s.set("type", type.toLowerCase(Locale.ROOT));
        s.set("max-level", maxLevel);
        EFFECT_DEFAULTS.forEach((k, v) -> {
            if (!s.contains(k) && !v.isEmpty()) s.set(k, Setting.toConfig(Setting.find(Setting.EFFECT, k).parse(v)));
        });
        readEffect(id, s);
        yaml.save(effectsFile);
        reload();
    }

    void removeEffect(String id) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = loadEffects(id, true);
        yaml.set(id, null);
        yaml.save(effectsFile);
        reload();
    }

    /** Lädt effects.yml frisch von der Platte und prüft, ob es die Kennung schon gibt oder noch nicht. */
    private YamlConfiguration loadEffects(String id, boolean mustExist) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(effectsFile);
        if (yaml.getKeys(false).contains(id) != mustExist) {
            throw new IllegalArgumentException("\"" + id + "\" gibt es " + (mustExist ? "nicht" : "schon"));
        }
        return yaml;
    }

    /**
     * Läuft alle vier Sekunden: geht jeden gespeicherten Beacon durch und gibt allen Spielern im Bereich die Effekte.
     * Die Wirkdauer ist länger als der Abstand, deshalb reißt ein Effekt nicht ab, solange man im Bereich bleibt.
     */
    private void applyEffects() {
        boolean changed = false;
        for (Iterator<Map.Entry<BeaconStore.Pos, BeaconStore.Entry>> it = store.beacons.entrySet().iterator(); it.hasNext();) {
            var next = it.next();
            BeaconStore.Pos pos = next.getKey();
            BeaconStore.Entry entry = next.getValue();
            // Nicht geladene Chunks überspringen. Sie nur dafür zu laden, würde den Server bremsen.
            // >> 4 teilt durch 16 und macht aus der Blockposition die Nummer des Chunks.
            World world = Bukkit.getWorld(pos.world());
            if (world == null || !world.isChunkLoaded(pos.x() >> 4, pos.z() >> 4)) continue;
            Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
            if (block.getType() != Material.BEACON) {
                getLogger().warning("Beacon verschwunden (zum Beispiel durch WorldEdit), Eintrag entfernt: " + pos
                        + ", bezahlt waren " + entry.paid);
                it.remove();
                changed = true;
                continue;
            }
            if (entry.effects.isEmpty()) continue;
            int tier = activeTier(block);
            if (tier == 0) continue;
            int ticks = num("effect.duration-seconds") * 20;
            boolean particles = flag("effect.particles");
            double range = range(tier, entry.range, entry);
            for (Player p : world.getPlayers()) {
                if (!inRange(p.getLocation(), pos, range)) continue;
                entry.effects.forEach((id, level) -> {
                    Effect e = effects.get(id);
                    if (e != null && e.enabled() && tier >= e.minTier()) {
                        // Senkt der Operator später die höchste Stufe, gilt die neue Grenze auch für alte Käufe.
                        int strength = Math.min(level, e.maxLevel());
                        if (e.special() == Special.FLY) specials.allowFlight(p, pos, range, pos.y() + 1 + e.height(strength), ticks);
                        else if (e.special() != null) specials.give(p, e.special(), strength, ticks);
                        else p.addPotionEffect(new PotionEffect(e.type(), ticks, strength - 1, true, particles, true));
                    }
                });
            }
        }
        if (changed) store.save();
    }

    /** Pyramidenstufe, oder 0 wenn der Strahl verdeckt ist. getTier() allein kann dann noch den alten Wert liefern. */
    int activeTier(Block block) {
        if (!(block.getState() instanceof Beacon beacon) || beacon.getTier() == 0) return 0;
        if (!flag("effect.need-free-sky")) return beacon.getTier();
        World w = block.getWorld();
        // Jeden Block über dem Beacon ansehen. Durchsichtiges lässt den Strahl durch, wie im Original.
        int top = w.getHighestBlockYAt(block.getX(), block.getZ(), HeightMap.WORLD_SURFACE);
        for (int y = block.getY() + 1; y <= top; y++) {
            Material m = w.getBlockAt(block.getX(), y, block.getZ()).getType();
            if (m == Material.TINTED_GLASS || m.isOccluding() && m != Material.BEDROCK) return 0;
        }
        return beacon.getTier();
    }

    /** Vom Operator fest eingestellter Bereich, sonst aus Pyramide und Aufwertung berechnet. */
    double range(int tier, int rangeLevel, BeaconStore.Entry entry) {
        if (entry != null && entry.radius > 0) return entry.radius;
        return num("range.base") + num("range.per-tier") * tier + (double) rangeLevel * num("range.blocks-per-level");
    }

    static boolean inRange(Location l, BeaconStore.Pos pos, double range) {
        // + 0,5, weil die Mitte des Blocks zählt und nicht seine Ecke.
        return inRange(l.getX() - pos.x() - 0.5, l.getY() - pos.y(), l.getZ() - pos.z() - 0.5, range);
    }

    /** Wie im Original: Quadrat um den Beacon, nach unten begrenzt, nach oben offen. */
    static boolean inRange(double dx, double dy, double dz, double range) {
        return Math.abs(dx) <= range + 0.5 && Math.abs(dz) <= range + 0.5 && dy >= -range;
    }

    /** Text aus der Config, Platzhalter paarweise: msg("level", "level", 2, "max", 4). */
    String msg(String key, Object... vars) {
        String s = getConfig().getString("messages." + key, key);
        for (int i = 0; i < vars.length; i += 2) s = s.replace("%" + vars[i] + "%", vars[i + 1].toString());
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    /** Sucht im Hintergrund nach einer neuen Version. Im Haupttakt würde der Server so lange stehen bleiben. */
    void checkForUpdate(CommandSender to) {
        String repo = getConfig().getString("update.repo", "");
        String current = getDescription().getVersion();
        File target = new File(getServer().getUpdateFolderFile(), getFile().getName());
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            String result;
            try {
                String version = Updater.fetch("https://api.github.com", "https://github.com/", repo, current, target.toPath());
                result = version == null ? "BeaconPlus " + current + " ist aktuell."
                        : "BeaconPlus " + version + " geladen. Aktiv nach dem nächsten Neustart.";
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                result = "Update nicht möglich, die bisherige Version bleibt: " + ex.getMessage();
            }
            // Zurück in den Haupttakt: Nachrichten und Spieler darf man nur dort anfassen.
            String text = result;
            if (isEnabled()) getServer().getScheduler().runTask(this, () -> to.sendMessage(msg("prefix") + text));
        });
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String answer;
        try {
            answer = run(sender, args);
        } catch (IllegalArgumentException | IOException | InvalidConfigurationException ex) {
            answer = ChatColor.RED + "Nicht geändert: " + ex.getMessage();
        }
        if (answer == null) return true;
        for (String line : answer.split("\n")) sender.sendMessage(msg("prefix") + line);
        return true;
    }

    /** Führt den Befehl aus und liefert die Antwort. Das Recht beaconplus.admin prüft der Server vorher über plugin.yml. */
    private String run(CommandSender sender, String[] a) throws IOException, InvalidConfigurationException {
        String sub = a.length == 0 ? "settings" : a[0].toLowerCase(Locale.ROOT);
        String second = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
        if (sub.equals("settings") && sender instanceof Player p) {
            settingsMenu.openServer(p);
            return null;
        }
        if (sub.equals("reload")) return reloadAnswer("Neu geladen.");
        if (sub.equals("update")) {
            checkForUpdate(sender);
            return "Suche nach einer neuen Version.";
        }
        if (sub.equals("set") && a.length == 3) {
            Setting s = Setting.find(Setting.SERVER.stream().flatMap(List::stream).toList(), second);
            Object value = s.parse(a[2]);
            setServer(s, value);
            return s.label() + ": " + s.show(value);
        }
        if (sub.equals("effect") && a.length >= 3) {
            String id = a[2].toLowerCase(Locale.ROOT);
            if (second.equals("add") && a.length == 5) {
                addEffect(id, a[2], a[3], (Integer) Setting.find(Setting.EFFECT, "max-level").parse(a[4]));
                return "Effekt \"" + id + "\" hinzugefügt. Den Rest stellst du mit /beaconplus im Menü ein.";
            }
            if (second.equals("remove") && a.length == 3) {
                removeEffect(id);
                return "Effekt \"" + id + "\" entfernt.";
            }
            if (second.equals("name") && a.length >= 4) {
                setEffect(id, "name", String.join(" ", Arrays.copyOfRange(a, 3, a.length)));
                return "Effekt \"" + id + "\" umbenannt.";
            }
            if (second.equals("set") && a.length == 5) {
                Setting s = Setting.find(Setting.EFFECT, a[3]);
                Object value = s.parse(a[4]);
                setEffect(id, s.path(), value);
                return id + ", " + s.label() + ": " + s.show(value);
            }
        }
        return """
                /beaconplus: Einstellungsmenü (nur im Spiel)
                /beaconplus set <einstellung> <wert>
                /beaconplus effect add <kennung> <typ> <höchste Stufe>
                /beaconplus effect remove <kennung>
                /beaconplus effect name <kennung> <Anzeigename>
                /beaconplus effect set <kennung> <einstellung> <wert>
                /beaconplus reload
                /beaconplus update""";
    }

    /** Hängt gefundene Fehler rot an die Antwort an. */
    private String reloadAnswer(String ok) {
        List<String> problems = reload();
        return problems.isEmpty() ? ok : ok + "\n" + ChatColor.RED + String.join("\n" + ChatColor.RED, problems);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] a) {
        List<String> options = new ArrayList<>();
        boolean effect = a[0].equalsIgnoreCase("effect");
        if (a.length == 1) options.addAll(List.of("settings", "set", "effect", "reload", "update"));
        else if (a[0].equalsIgnoreCase("set") && a.length == 2) Setting.SERVER.forEach(g -> g.forEach(s -> options.add(s.path())));
        else if (effect && a.length == 2) options.addAll(List.of("add", "remove", "name", "set"));
        else if (effect && a.length == 3 && !a[1].equalsIgnoreCase("add")) options.addAll(effects.keySet());
        else if (effect && a.length == 4 && a[1].equalsIgnoreCase("set")) Setting.EFFECT.forEach(s -> options.add(s.path()));
        else if (effect && a.length == 4 && a[1].equalsIgnoreCase("add")) {
            for (PotionEffectType t : Registry.EFFECT) if (!t.isInstant()) options.add(t.getKey().getKey());
            for (Special s : Special.values()) options.add(s.key());
        }
        String typed = a[a.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(o -> !o.startsWith(typed));
        return options;
    }
}
