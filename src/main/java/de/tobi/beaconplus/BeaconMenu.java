package de.tobi.beaconplus;

import de.tobi.beaconplus.BeaconPlus.Effect;
import de.tobi.beaconplus.BeaconStore.Entry;
import de.tobi.beaconplus.BeaconStore.Pos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Das Menü am Beacon: öffnen, kaufen, aufwerten. Dazu die Erstattung beim Abbau. */
final class BeaconMenu implements Listener {

    /** Effekte je Reihe. Mehr passen auf weitere Seiten, eine Grenze gibt es nicht. */
    private static final int PER_ROW = 4;
    /** Knöpfe für Stufen auf der rechten Seite. */
    private static final int LEVEL_BUTTONS = 6;
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    // Die unterste Reihe von links nach rechts.
    private static final int RANGE_SLOT = 45;
    private static final int SHARE_SLOT = 48;
    private static final int RADIUS_SLOT = 49;
    private static final int PRICE_SLOT = 50;
    private static final int SETTINGS_SLOT = 51;
    private static final int CONFIRM_SLOT = 52;
    private static final int CLOSE_SLOT = 53;

    /** Was in einem offenen Menü gerade ausgewählt ist. */
    private static final class View {
        final Block block;
        int page;
        /** Kennung eines Effekts, BeaconStore.RANGE oder null. */
        String selected;
        int level;

        View(Block block) {
            this.block = block;
        }
    }

    /** Alles, was man kaufen kann: ein Effekt oder die Reichweite. So gibt es Kaufen, Preis und Anzeige nur einmal. */
    private record Offer(String id, String name, int level, int max, int minTier, Material item, IntUnaryOperator cost, IntFunction<String> result) {}

    private final BeaconPlus plugin;

    BeaconMenu(BeaconPlus plugin) {
        this.plugin = plugin;
    }

    static String roman(int level) {
        return level <= ROMAN.length ? ROMAN[level - 1] : String.valueOf(level);
    }

    /** Preis für alle Stufen nach from bis einschließlich to. 0 heißt kostenlos. */
    private int price(Player p, Offer o, int from, int to) {
        if (!plugin.flag("payment.enabled") || isAdmin(p) && plugin.flag("payment.operators-free")) return 0;
        long sum = 0;
        for (int level = from + 1; level <= to; level++) {
            // Je Stufe nie mehr verlangen, als in ein Inventar passt, sonst wäre sie unbezahlbar.
            sum += Math.min(o.cost.applyAsInt(level), 36 * o.item.getMaxStackSize());
        }
        return (int) sum;
    }

    /** Öffnet das Menü anstelle des normalen. Wer BeaconPlus nicht benutzen darf, behält das normale. */
    // HIGHEST: WorldGuard und Co. haben dann schon entschieden.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player p = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block.getType() != Material.BEACON) return;
        if (event.useInteractedBlock() == Event.Result.DENY || !mayUse(p)) return;
        if (p.isSneaking()) {
            // Mit Item in der Hand öffnet Schleichen nie ein Menü, so baut man Blöcke an den Beacon.
            boolean emptyHands = p.getInventory().getItemInMainHand().getType().isAir() && p.getInventory().getItemInOffHand().getType().isAir();
            if (!emptyHands || plugin.flag("menu.keep-vanilla")) return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        // Ansehen geht immer. Kaufen und Entfernen prüfen die Bedingungen selbst noch einmal.
        String reason = denied(p, block);
        if (reason != null) p.sendMessage(plugin.msg("prefix") + reason);
        open(p, block);
    }

    /** Operatoren haben dieses Recht von Haus aus. */
    private static boolean isAdmin(Player p) {
        return p.hasPermission("beaconplus.admin");
    }

    /** Darf dieser Spieler das Menü überhaupt öffnen? Die übrigen Bedingungen prüft denied. */
    private boolean mayUse(Player p) {
        return isAdmin(p) || p.hasPermission("beaconplus.use") || plugin.flag("players.enabled");
    }

    /** Grund, warum dieser Spieler hier nichts kaufen darf, oder null. */
    private String denied(Player p, Block block) {
        if (isAdmin(p)) return null;
        if (!mayUse(p)) return plugin.msg("no-permission");
        List<String> worlds = plugin.getConfig().getStringList("players.worlds");
        if (!worlds.isEmpty() && !worlds.contains(block.getWorld().getName())) return plugin.msg("wrong-world");
        Entry entry = plugin.store.beacons.get(Pos.of(block));
        if (plugin.flag("players.only-own-beacon") && entry != null && entry.owner != null && !entry.shared && !entry.owner.equals(p.getUniqueId())) {
            return plugin.msg("not-owner");
        }
        int minTier = plugin.num("players.min-tier");
        if (plugin.activeTier(block) < minTier) return plugin.msg("tier-too-low", "tier", minTier);
        int minXp = plugin.num("players.min-xp-level");
        if (p.getLevel() < minXp) return plugin.msg("xp-too-low", "level", minXp);
        return null;
    }

    /** Darf dieser Spieler den Effekt sehen und kaufen? */
    private static boolean available(Player p, Effect e) {
        return e != null && e.enabled() && (e.players() || isAdmin(p));
    }

    private void open(Player p, Block block) {
        View view = new View(block);
        // Der Beacon kann inzwischen weg sein oder der Spieler woanders, deshalb vor jedem Klick prüfen.
        Location at = block.getLocation();
        Page.open(plugin, p, true, plugin.msg("menu-title"), who -> who.getWorld() == at.getWorld() && who.getLocation().distanceSquared(at) <= 100
                && block.getType() == Material.BEACON, page -> draw(page, view, p));
    }

    /** Was sich hinter einer Kennung verbirgt, mit dem aktuellen Stand dieses Beacons. Null, wenn es das nicht mehr gibt. */
    private Offer offer(Player p, Block block, String id) {
        Entry entry = plugin.store.beacons.get(Pos.of(block));
        if (BeaconStore.RANGE.equals(id)) {
            int max = plugin.num("range.max-level");
            return max == 0 ? null : new Offer(id, plugin.msg("range-name"), entry == null ? 0 : entry.range, max, 0, (Material) plugin.value("range.item"),
                    level -> Setting.costFor(plugin.num("range.base-cost"), level, plugin.growth()), level -> plugin.msg("blocks", "blocks", (int) plugin.range(plugin.activeTier(block), level, entry)));
        }
        Effect e = id == null ? null : plugin.effects.get(id);
        if (!available(p, e)) return null;
        int level = entry == null ? 0 : entry.effects.getOrDefault(id, 0);
        return new Offer(id, e.name(), level, e.maxLevel(), e.minTier(), e.item(), n -> e.cost(n, plugin.growth()), n -> e.special() == Specials.Special.FLY
                ? plugin.msg("fly-height", "blocks", e.height(n)) : SettingsMenu.brief(e, n));
    }

    /** Zeichnet das ganze Menü, beim Öffnen und nach jedem Klick. */
    private void draw(Page page, View view, Player p) {
        Entry entry = plugin.store.beacons.get(Pos.of(view.block));
        int tier = plugin.activeTier(view.block);
        Offer chosen = offer(p, view.block, view.selected);
        if (chosen == null) view.selected = null;

        drawEffects(page, view, p, tier);
        page.centered(8, 169, 100, ChatColor.WHITE, plugin.msg("title-level"));
        if (chosen == null) {
            String[] lines = plugin.msg("choose").split("\\|", 2);
            for (int i = 0; i < lines.length; i++) page.centered(40 + 10 * i, 169, 100, ChatColor.GRAY, lines[i]);
        } else {
            drawLevels(page, view, p, chosen);
        }

        // Unterste Reihe: Reichweite, für Operatoren Bereich und Einstellungen, dann Preis, Haken und Kreuz.
        int radius = (int) plugin.range(tier, entry == null ? 0 : entry.range, entry);
        String blocks = ChatColor.stripColor(plugin.msg("blocks", "blocks", radius));
        boolean mayShare = mayShare(p, entry);
        // Neben dem Fernrohr sind 48 Pixel frei, mit dem Knopf für andere Spieler nur 30. Reicht das nicht, steht nur die Zahl da.
        page.text(112, 57, ChatColor.DARK_GRAY, Page.width(blocks) <= (mayShare ? 30 : 48) ? blocks : String.valueOf(radius));
        Offer range = offer(p, view.block, BeaconStore.RANGE);
        List<String> rangeInfo = new ArrayList<>(List.of(plugin.msg("range-info", "blocks", radius)));
        if (range != null) rangeInfo.addAll(lore(range, false));
        page.button(RANGE_SLOT, Page.Look.of(false, BeaconStore.RANGE.equals(view.selected)), new ItemStack(Material.SPYGLASS),
                plugin.msg("range-name"), rangeInfo, range == null ? null : click -> select(p, view, BeaconStore.RANGE, click));
        if (mayShare) {
            String owner = Bukkit.getOfflinePlayer(entry.owner).getName();
            page.button(SHARE_SLOT, Page.Look.of(entry.shared, false), new ItemStack(entry.shared ? Material.OAK_DOOR : Material.IRON_DOOR), plugin.msg("share"),
                    List.of(plugin.msg(entry.shared ? "share-on" : "share-off"), plugin.msg("share-refund"), plugin.msg("share-owner", "owner", owner == null ? "?" : owner),
                            plugin.msg("share-click")), click -> {
                        // Zwischen Zeichnen und Klicken kann der Beacon neu gesetzt worden sein.
                        Entry now = plugin.store.beacons.get(Pos.of(view.block));
                        if (!mayShare(p, now)) return;
                        now.shared = !now.shared;
                        plugin.store.save();
                    });
        }
        if (isAdmin(p)) {
            boolean fixed = entry != null && entry.radius > 0;
            page.button(RADIUS_SLOT, Page.Look.NORMAL, new ItemStack(Material.TARGET), "&eBereich dieses Beacons", List.of(
                    "&7Aktuell: &f" + blocks + (fixed ? "" : " (automatisch)"),
                    "&eLinksklick +1, Rechtsklick -1", "&eMit Umschalttaste 10er-Schritte", "&eWegwerfen-Taste (Q): automatisch",
                    "&7Wirkt nur, solange der Beacon", "&7in einem geladenen Chunk steht", "&7Nur für Operatoren"), click -> setRadius(p, view.block, click));
            page.dropSlot = RADIUS_SLOT;
            page.button(SETTINGS_SLOT, Page.Look.NORMAL, new ItemStack(Material.COMPARATOR), "&eEinstellungen", List.of("&7Nur für Operatoren"),
                    click -> plugin.settingsMenu.openServer(p));
        }
        boolean buyable = chosen != null && view.level > chosen.level;
        int cost = buyable ? price(p, chosen, chosen.level, view.level) : 0;
        String costText = cost == 0 ? null : plugin.msg("cost", "amount", cost, "item", Setting.itemName(chosen.item));
        if (cost > 0) {
            // Mehr als 99 kann das Spiel an einem Item nicht anzeigen, dann steht mit Pack nur die Zahl da.
            boolean numberOnly = cost > 99 && page.pack;
            if (numberOnly) page.centered(112, Page.x(5) + 9, 24, ChatColor.DARK_GRAY, String.valueOf(cost));
            page.put(PRICE_SLOT, Page.label(numberOnly ? Page.model("empty") : new ItemStack(chosen.item, cost > 99 ? 1 : cost), costText, List.of()), null);
        }
        page.button(CONFIRM_SLOT, buyable ? Page.Look.NORMAL : Page.Look.LOCKED, page.pack ? null : new ItemStack(buyable ? Material.LIME_DYE : Material.GRAY_DYE),
                plugin.msg(buyable ? "confirm" : "confirm-nothing"), !buyable ? List.of() : costText == null ? List.of(chosen.name + " " + roman(view.level))
                        : List.of(chosen.name + " " + roman(view.level), costText), click -> {
                    String problem = buyable ? buy(p, view) : null;
                    if (problem != null) p.sendMessage(plugin.msg("prefix") + problem);
                });
        page.glyph(buyable ? Page.check(5) : Page.CHECK_LOCKED, Page.x(7) + 2);
        page.button(CLOSE_SLOT, Page.Look.NORMAL, page.pack ? null : new ItemStack(Material.BARRIER), plugin.msg("close"), List.of(),
                click -> Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory()));
        page.glyph(Page.CROSS, Page.x(8) + 2);
    }

    /** Andere freigeben darf der Besitzer, dazu jeder Operator. Ist die Regel aus, darf sowieso jeder an jeden Beacon. */
    private boolean mayShare(Player p, Entry entry) {
        return plugin.flag("players.only-own-beacon") && entry != null && entry.owner != null && (isAdmin(p) || entry.owner.equals(p.getUniqueId()));
    }

    /** Linke Seite: je Pyramidenstufe eine Reihe. */
    private void drawEffects(Page page, View view, Player p, int tier) {
        page.centered(8, 62, 100, ChatColor.WHITE, plugin.msg("title-effects"));
        List<List<Effect>> rows = new ArrayList<>();
        int pages = 1;
        for (int row = 1; row <= 4; row++) {
            int wanted = row;
            List<Effect> list = plugin.effects.values().stream().filter(e -> available(p, e) && e.minTier() == wanted).toList();
            rows.add(list);
            pages = Math.max(pages, (list.size() + PER_ROW - 1) / PER_ROW);
        }
        view.page = Math.clamp(view.page, 0, pages - 1);
        for (int row = 0; row < 4; row++) {
            page.glyph(Page.pyramid(row + 1, tier > row), 12);
            List<Effect> list = rows.get(row);
            for (int col = 0; col < PER_ROW && view.page * PER_ROW + col < list.size(); col++) {
                Effect e = list.get(view.page * PER_ROW + col);
                Offer o = offer(p, view.block, e.id());
                boolean locked = tier <= row;
                ItemStack symbol = page.symbol(e, locked);
                if (symbol != null && o.level > 1) symbol.setAmount(Math.min(o.level, 64));
                List<String> lore = new ArrayList<>();
                if (e.special() != null) lore.add("&7" + e.special().hint);
                lore.addAll(lore(o, locked));
                page.button(row * 9 + col, locked ? Page.Look.LOCKED : Page.Look.of(o.level > 0, e.id().equals(view.selected)), symbol, e.name(), lore, click -> {
                    // Ein gesperrter Effekt lässt sich nicht wählen, aber noch entfernen, falls die Pyramide geschrumpft ist.
                    if (!locked || click.isRightClick()) select(p, view, e.id(), click);
                });
            }
        }
        if (pages == 1) return;
        String position = (view.page + 1) + "/" + pages;
        page.centered(90, Page.x(2), 60, ChatColor.GRAY, position);
        if (view.page > 0) turn(page, view, 36, -1, Page.PREVIOUS, "page-back", position);
        if (view.page < pages - 1) turn(page, view, 39, 1, Page.NEXT, "page-next", position);
    }

    private void turn(Page page, View view, int slot, int step, Page.Glyph arrow, String name, String position) {
        page.arrow(slot, arrow, plugin.msg(name), position, click -> view.page += step);
    }

    /** Rechte Seite: das Gewählte, seine Stufen und was die gewählte Stufe bringt. */
    private void drawLevels(Page page, View view, Player p, Offer o) {
        view.level = Math.clamp(view.level, 1, o.max);
        Effect e = plugin.effects.get(o.id);
        page.put(7, Page.label(e != null ? page.symbol(e, false) : new ItemStack(Material.SPYGLASS), o.name, List.of("&a" + o.result.apply(view.level))), null);
        page.centered(40, 169, 100, ChatColor.WHITE, o.name);
        int shown = Math.min(o.max, LEVEL_BUTTONS);
        // Bei mehr als sechs Stufen wandert der Ausschnitt mit, die nächste ist immer dabei.
        int first = Math.clamp(o.level, 1, o.max - shown + 1);
        int[] columns = shown == 1 ? new int[] {7} : shown == 2 ? new int[] {6, 8} : new int[] {6, 7, 8};
        for (int i = 0; i < shown; i++) {
            int level = first + i;
            int row = 2 + i / 3;
            int col = columns[i % columns.length];
            int cost = level > o.level ? price(p, o, o.level, level) : 0;
            List<String> lore = new ArrayList<>(List.of("&a" + o.result.apply(level)));
            if (level <= o.level) lore.add(plugin.msg("owned"));
            else if (cost > 0) {
                lore.add(plugin.msg("cost", "amount", cost, "item", Setting.itemName(o.item)));
                if (level > o.level + 1) lore.add(plugin.msg("cost-sum", "from", roman(o.level + 1), "to", roman(level)));
            }
            Page.Look look = Page.Look.of(level == o.level, level == view.level);
            // Ohne Bilder gibt es keine Schrift auf dem Knopf, dann zeigt die Zahl am Item die Stufe.
            page.button(row * 9 + col, look, page.pack ? null : new ItemStack(look.plain, Math.min(level, 99)), plugin.msg("title-level") + " " + roman(level), lore, click -> {
                if (level >= o.level) view.level = level;
            });
            page.centered(Page.textLine(row), Page.x(col) + 9, 18, ChatColor.WHITE, roman(level));
        }
        page.centered(shown > 3 ? 90 : 76, 169, 100, ChatColor.GREEN, o.result.apply(view.level));
    }

    /** Die gemeinsamen Zeilen im Hinweis: Stufe, was man tun kann oder was fehlt. */
    private List<String> lore(Offer o, boolean locked) {
        List<String> lore = new ArrayList<>(List.of(plugin.msg("level", "level", o.level, "max", o.max)));
        if (locked) lore.add(plugin.msg("needs-tier", "tier", o.minTier));
        else lore.add(plugin.msg(o.level >= o.max ? "maxed" : "select"));
        if (o.level > 0) lore.add(plugin.msg("remove"));
        return lore;
    }

    /** Linksklick wählt aus und schlägt die nächste Stufe vor, Rechtsklick entfernt. */
    private void select(Player p, View view, String id, ClickType click) {
        Offer o = offer(p, view.block, id);
        if (o == null) return;
        if (click.isRightClick()) {
            String problem = denied(p, view.block);
            if (problem != null) p.sendMessage(plugin.msg("prefix") + problem);
            else remove(p, view.block, o);
            if (id.equals(view.selected)) view.level = 1;
            return;
        }
        view.selected = id;
        view.level = Math.min(o.level + 1, o.max);
    }

    /** Stellt den Bereich dieses Beacons fest ein, 1 bis 500 Blöcke. 0 bedeutet wieder automatisch. */
    private void setRadius(Player p, Block block, ClickType click) {
        if (!isAdmin(p)) return;
        Pos pos = Pos.of(block);
        Entry entry = plugin.store.beacons.getOrDefault(pos, new Entry());
        if (click == ClickType.DROP) {
            entry.radius = 0;
        } else {
            int current = (int) plugin.range(plugin.activeTier(block), entry.range, entry);
            entry.radius = Math.clamp(current + (click.isRightClick() ? -1 : 1) * (click.isShiftClick() ? 10 : 1), 1, 500);
        }
        plugin.store.beacons.put(pos, entry);
        plugin.store.save();
    }

    /** Bestätigungen sieht nur der Spieler selbst, und nur wenn sie eingeschaltet sind. */
    private void confirm(Player p, String text) {
        if (plugin.flag("notify.confirmations")) p.sendMessage(plugin.msg("prefix") + text);
    }

    /** Kauft bis zur gewählten Stufe. Liefert den Ablehnungsgrund oder null. */
    private String buy(Player p, View view) {
        // Seit dem Zeichnen kann sich alles geändert haben, deshalb hier noch einmal komplett prüfen.
        String problem = denied(p, view.block);
        if (problem != null) return problem;
        Offer o = offer(p, view.block, view.selected);
        if (o == null || view.level <= o.level || view.level > o.max) return null;
        if (plugin.activeTier(view.block) < o.minTier) return plugin.msg("tier-too-low", "tier", o.minTier);

        Pos pos = Pos.of(view.block);
        Entry old = plugin.store.beacons.get(pos);
        Entry entry = old != null ? old : new Entry();
        boolean isRange = o.id.equals(BeaconStore.RANGE);
        if (!isAdmin(p) && !isRange && o.level == 0) {
            int limit = plugin.num("players.max-effects-per-beacon");
            long active = entry.effects.keySet().stream().filter(plugin.effects::containsKey).count();
            if (active >= limit) return plugin.msg("too-many-effects", "max", limit);
        }
        // Ab hier wird bezahlt. Was gezahlt wurde, merkt sich der Eintrag für die Erstattung.
        int cost = price(p, o, o.level, view.level);
        if (cost > 0) {
            if (!p.getInventory().containsAtLeast(new ItemStack(o.item), cost)) {
                return plugin.msg("too-expensive", "amount", cost, "item", Setting.itemName(o.item));
            }
            for (ItemStack stack : stacks(o.item, cost)) p.getInventory().removeItem(stack);
            entry.paid.computeIfAbsent(o.id, k -> new HashMap<>()).merge(o.item, cost, Integer::sum);
        }
        if (entry.owner == null) entry.owner = p.getUniqueId();
        if (isRange) entry.range = view.level;
        else entry.effects.put(o.id, view.level);
        plugin.store.beacons.put(pos, entry);
        plugin.store.save();
        confirm(p, plugin.msg("bought", "name", o.name, "level", view.level));
        return null;
    }

    /** Nimmt einen Effekt oder die Reichweite ganz weg und erstattet die Items. */
    private void remove(Player p, Block block, Offer o) {
        Entry entry = plugin.store.beacons.get(Pos.of(block));
        if (entry == null || o.level == 0) return;
        if (o.id.equals(BeaconStore.RANGE)) entry.range = 0;
        else entry.effects.remove(o.id);
        Map<Material, Integer> paid = entry.paid.remove(o.id);
        plugin.store.save();
        if (paid != null) drop(p.getLocation(), paid);
        confirm(p, plugin.msg("removed", "name", o.name));
    }

    /** Teilt eine Menge in Stapel auf, zum Beispiel 100 Diamanten in 64 und 36. */
    private static List<ItemStack> stacks(Material item, int amount) {
        List<ItemStack> out = new ArrayList<>();
        for (int left = amount; left > 0; left -= item.getMaxStackSize()) {
            out.add(new ItemStack(item, Math.min(left, item.getMaxStackSize())));
        }
        return out;
    }

    // Drei Wege, wie ein Beacon verschwindet: abgebaut, gesprengt durch TNT oder Creeper, gesprengt durch einen Block.
    // MONITOR läuft als Letztes, der Abbau steht dann also wirklich fest.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        refund(List.of(event.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        refund(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        refund(event.blockList());
    }

    /** Der Beacon ist weg: Eintrag löschen und Bezahltes fallen lassen. */
    private void refund(List<Block> blocks) {
        for (Block b : blocks) {
            if (b.getType() != Material.BEACON) continue;
            Entry entry = plugin.store.beacons.remove(Pos.of(b));
            if (entry == null) continue;
            plugin.store.save();
            entry.paid.values().forEach(paid -> drop(b.getLocation().add(0.5, 0.5, 0.5), paid));
        }
    }

    /** Lässt die Items fallen, gekürzt auf den eingestellten Anteil der Erstattung. */
    private void drop(Location at, Map<Material, Integer> paid) {
        paid.forEach((item, n) -> {
            for (ItemStack stack : stacks(item, (int) ((long) n * plugin.num("payment.refund-percent") / 100))) {
                // Einen Tick später, sonst zerstört eine Explosion die Erstattung gleich mit.
                // Ohne Schwung, sonst rollt sie dem Spieler von der Pyramide.
                Bukkit.getScheduler().runTask(plugin, () -> at.getWorld().dropItem(at, stack).setVelocity(new Vector()));
            }
        });
    }
}
