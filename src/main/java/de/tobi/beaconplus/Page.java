package de.tobi.beaconplus;

import de.tobi.beaconplus.BeaconPlus.Effect;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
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

/**
 * Eine offene Menüseite. Für den Server ist jede Seite eine Kiste mit 54 Feldern.
 *
 * <p>Wie daraus die Oberfläche im Stil des Original-Beacons wird: Der Titel einer Kiste ist Text, und das Resourcepack bringt
 * neue Schriftzeichen mit. Eins davon ist der ganze Hintergrund, andere sind Knöpfe und Pyramiden. Abstände mit negativer
 * Breite schieben jedes Zeichen an seinen Platz. In den Feldern liegen nur noch die Symbole und unsichtbare Items für die Hinweise.
 *
 * <p>Wer das Pack nicht hat, bekommt dieselbe Aufteilung mit normalen Items.
 */
final class Page implements InventoryHolder {

    /** Was ein Klick auf ein Feld auslöst. */
    interface Action {
        void run(ClickType click) throws IOException, InvalidConfigurationException;
    }

    /** Aussehen eines Knopfs, mit dem Ersatz für Spieler ohne Pack. Gleiche Reihenfolge wie in tools/oberflaeche.py. */
    enum Look {
        NORMAL(Material.WHITE_STAINED_GLASS_PANE), LOCKED(Material.GRAY_STAINED_GLASS_PANE), SELECTED(Material.LIGHT_BLUE_STAINED_GLASS_PANE),
        ACTIVE(Material.LIME_STAINED_GLASS_PANE), ACTIVE_SELECTED(Material.LIME_STAINED_GLASS_PANE);

        final Material plain;

        Look(Material plain) {
            this.plain = plain;
        }

        static Look of(boolean active, boolean selected) {
            return active ? selected ? ACTIVE_SELECTED : ACTIVE : selected ? SELECTED : NORMAL;
        }
    }

    /** Ein Bild aus dem Pack: Nummer des Zeichens und Breite in Pixeln. */
    record Glyph(int code, int width) {}

    // Nummern aus tools/oberflaeche.py, gezählt ab FIRST.
    private static final int FIRST = 0xF200;
    private static final int BUTTONS = 0x30;
    private static final int TEXT = 0x80;
    private static final int[] LINES = {8, 22, 40, 50, 58, 76, 90, 112};
    private static final Glyph BACKGROUND = new Glyph(0x20, 230);
    static final Glyph CHECK_LOCKED = new Glyph(0x6E, 14);
    static final Glyph CROSS = new Glyph(0x6F, 13);
    static final Glyph PREVIOUS = new Glyph(0x70, 7);
    static final Glyph NEXT = new Glyph(0x71, 6);

    /** Die Buchstaben, die das Pack auf jeder Höhe kennt, und ihre Breiten. */
    private static final String LETTERS;
    private static final String WIDTHS;

    static {
        try (InputStream in = Page.class.getResourceAsStream("/font.txt")) {
            String[] lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n");
            LETTERS = lines[0];
            WIDTHS = lines[1];
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static Glyph check(int row) {
        return new Glyph(0x68 + row, 14);
    }

    static Glyph pyramid(int tier, boolean lit) {
        return new Glyph(0x60 + 2 * (tier - 1) + (lit ? 1 : 0), 20);
    }

    /** Linke Kante einer Spalte, gemessen vom linken Rand der Oberfläche. */
    static int x(int column) {
        return 34 + 18 * column;
    }

    /** Texthöhe mittig in einer Reihe. */
    static int textLine(int row) {
        return 22 + 18 * row;
    }

    /** Hat der Spieler das Pack? Dann zeigen Symbole die Bilder daraus. */
    final boolean pack;
    /** Wahr bei den Seiten im Beacon-Stil, falsch bei den einfachen Listen für Operatoren. */
    private final boolean styled;
    private final String plainTitle;
    private final Consumer<Page> draw;
    /** Wird vor jedem Klick geprüft. Falsch schließt die Seite. */
    private final Predicate<Player> allowed;
    private final Map<Integer, Action> actions = new HashMap<>();
    private final ItemStack[] items = new ItemStack[54];
    private final StringBuilder title = new StringBuilder();
    private String shownTitle;
    private int cursor;
    private Inventory inventory;
    /** Feld, auf dem auch die Wegwerfen-Taste (Q) etwas auslöst. */
    int dropSlot = -1;
    /** Gesetzt, während ein Item aus dem eigenen Inventar gewählt wird. */
    String pickingPath;
    Consumer<Material> picker;
    boolean confirmDelete;

    private Page(boolean pack, boolean styled, String plainTitle, Predicate<Player> allowed, Consumer<Page> draw) {
        this.pack = pack;
        this.styled = styled;
        this.plainTitle = plainTitle;
        this.allowed = allowed;
        this.draw = draw;
    }

    /** Öffnet eine Seite. draw beschreibt, was darauf liegt, und läuft nach jedem Klick noch einmal. */
    static void open(BeaconPlus plugin, Player p, boolean styled, String plainTitle, Predicate<Player> allowed, Consumer<Page> draw) {
        Page page = new Page(plugin.pack.loadedBy(p), styled, plainTitle, allowed, draw);
        page.redraw(p);
        // Erst im nächsten Tick: aus einem Klick heraus darf man kein Inventar öffnen.
        Bukkit.getScheduler().runTask(plugin, () -> p.openInventory(page.inventory));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    private void redraw(Player p) {
        Arrays.fill(items, null);
        actions.clear();
        title.setLength(0);
        title.append(ChatColor.WHITE);
        cursor = 35; // Der Titel beginnt 8 Pixel in der Kiste, und unsere Oberfläche ragt links 27 darüber hinaus.
        if (styled) glyph(BACKGROUND, 0);
        draw.accept(this);

        if (styled && !pack) {
            ItemStack filler = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
            ItemMeta meta = filler.getItemMeta();
            meta.setHideTooltip(true);
            filler.setItemMeta(meta);
            for (int i = 0; i < items.length; i++) if (items[i] == null) items[i] = filler;
        }
        String now = styled && pack ? title.toString() : plainTitle;
        if (inventory == null) inventory = Bukkit.createInventory(this, items.length, now);
        inventory.setContents(items);
        if (shownTitle != null && !shownTitle.equals(now) && p.getOpenInventory().getTopInventory().getHolder() == this) {
            p.getOpenInventory().setTitle(now);
        }
        shownTitle = now;
    }

    /** Ein Feld mit fertigem Item. */
    void put(int slot, ItemStack icon, Action action) {
        items[slot] = icon;
        if (action != null) actions.put(slot, action);
    }

    /** Ein Knopf. Ohne Symbol liegt mit Pack ein unsichtbares Item darin, ohne Pack eine Glasscheibe in der passenden Farbe. */
    void button(int slot, Look look, ItemStack symbol, String name, List<String> lore, Action action) {
        glyph(new Glyph(BUTTONS + 8 * (slot / 9) + look.ordinal(), 18), x(slot % 9));
        ItemStack stack = symbol != null ? symbol : pack ? model("empty") : new ItemStack(look.plain);
        if (!pack && (look == Look.ACTIVE || look == Look.ACTIVE_SELECTED)) {
            ItemMeta meta = stack.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            stack.setItemMeta(meta);
        }
        put(slot, label(stack, name, lore), action);
    }

    /** Ein Pfeil zum Blättern. */
    void arrow(int slot, Glyph arrow, String name, String position, Action action) {
        glyph(arrow, x(slot % 9) + 6);
        put(slot, label(pack ? model("empty") : new ItemStack(Material.ARROW), name, List.of("&7" + position)), action);
    }

    /** Das Symbol eines Effekts. Null heißt: gesperrt und ohne Pack, dann reicht die graue Scheibe. */
    ItemStack symbol(Effect e, boolean locked) {
        if (locked && !pack) return null;
        if (e.icon() != null) return new ItemStack(e.icon());
        String key = e.special() != null ? e.special().name().toLowerCase(Locale.ROOT) : e.type().getKey().getKey();
        if (pack) return model(locked ? key + "_dark" : key);
        return e.special() != null ? new ItemStack(e.special().icon) : plainSymbol(e.type());
    }

    /** Symbol ohne Bilder: ein Item, das zum Effekt passt. */
    static ItemStack plainSymbol(PotionEffectType type) {
        Material known = SettingsMenu.icon(type.getKey().getKey());
        if (known != null) return new ItemStack(known);
        // Effekte, die erst nach dieser Version dazukamen: ein Trank in ihrer Farbe.
        ItemStack stack = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) stack.getItemMeta();
        meta.setColor(type.getColor());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Ein Item, das nur ein Bild aus dem Pack zeigt. */
    static ItemStack model(String name) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(new NamespacedKey("beaconplus", name));
        stack.setItemMeta(meta);
        return stack;
    }

    /** Name und Beschreibung für ein Item. */
    static ItemStack label(ItemStack stack, String name, List<String> lore) {
        ItemMeta meta = stack.getItemMeta();
        // Ohne eigene Farbe schreibt das Spiel Namen und Beschreibungen schräg, deshalb steht immer eine davor.
        meta.setDisplayName(color("&f" + name));
        meta.setLore(lore.stream().map(line -> color("&7" + line)).toList());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        stack.setItemMeta(meta);
        return stack;
    }

    static ItemStack icon(Material material, String name, List<String> lore) {
        return label(new ItemStack(material), name, lore);
    }

    private static String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    /** Zeichnet ein Bild an die Stelle x. Die Höhe steckt schon im Zeichen. */
    void glyph(Glyph g, int x) {
        moveTo(x);
        title.append((char) (FIRST + g.code));
        cursor += g.width + 1; // nach jedem Zeichen lässt das Spiel einen Pixel Platz
    }

    /** Schiebt den Schreibpunkt. Aus Zweierpotenzen lässt sich jede Strecke zusammensetzen. */
    private void moveTo(int x) {
        int distance = Math.abs(x - cursor);
        for (int bit = 0; distance >> bit != 0; bit++) {
            if ((distance >> bit & 1) == 1) title.append((char) (FIRST + (x < cursor ? 16 : 0) + bit));
        }
        cursor = x;
    }

    /** Schreibt Text auf eine der Höhen aus LINES. */
    void text(int y, int x, ChatColor tone, String s) {
        int line = Arrays.binarySearch(LINES, y);
        if (line < 0) throw new IllegalArgumentException("Auf Höhe " + y + " gibt es keine Schrift");
        moveTo(x);
        title.append(tone);
        for (char c : s.toCharArray()) {
            if (c == ' ') {
                moveTo(cursor + 4);
            } else {
                int i = letter(c);
                title.append((char) (FIRST + TEXT + line * LETTERS.length() + i));
                cursor += WIDTHS.charAt(i) - '0';
            }
        }
        title.append(ChatColor.WHITE); // Bilder brauchen Weiß, sonst färbt das Spiel sie ein
    }

    /** Text mittig um x, gekürzt auf die angegebene Breite. */
    void centered(int y, int x, int maxWidth, ChatColor tone, String s) {
        String plain = ChatColor.stripColor(color(s));
        if (width(plain) > maxWidth) {
            while (!plain.isEmpty() && width(plain + "...") > maxWidth) plain = plain.substring(0, plain.length() - 1);
            plain += "...";
        }
        text(y, x - width(plain) / 2, tone, plain);
    }

    /** Buchstaben, die das Pack nicht kennt, werden zum Fragezeichen. */
    private static int letter(char c) {
        int i = LETTERS.indexOf(c);
        return i >= 0 ? i : LETTERS.indexOf('?');
    }

    /** Breite eines Textes in Pixeln. */
    static int width(String s) {
        int sum = -1;
        for (char c : s.toCharArray()) sum += c == ' ' ? 4 : WIDTHS.charAt(letter(c)) - '0';
        return sum;
    }

    /** Nimmt die Klicks für alle Seiten an. Nichts lässt sich hineinlegen oder herausnehmen. */
    record Clicks(BeaconPlus plugin) implements Listener {

        @EventHandler
        public void onDrag(InventoryDragEvent event) {
            if (event.getInventory().getHolder() instanceof Page) event.setCancelled(true);
        }

        @EventHandler
        public void onClick(InventoryClickEvent event) {
            if (!(event.getInventory().getHolder() instanceof Page page)) return;
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player p)) return;
            ClickType click = event.getClick();
            boolean drop = click == ClickType.DROP && event.getClickedInventory() == page.inventory && event.getSlot() == page.dropSlot;
            // Den Doppelklick schickt das Spiel zusätzlich zu den beiden einzelnen Klicks, er würde sonst dreimal zählen.
            if (!drop && (click == ClickType.DOUBLE_CLICK || !click.isLeftClick() && !click.isRightClick())) return;
            if (!page.allowed.test(p)) {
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
                    action.run(click);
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
            page.redraw(p);
        }
    }
}
