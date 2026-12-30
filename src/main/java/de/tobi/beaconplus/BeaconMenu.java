package de.tobi.beaconplus;

import de.tobi.beaconplus.BeaconPlus.Effect;
import de.tobi.beaconplus.BeaconStore.Entry;
import de.tobi.beaconplus.BeaconStore.Pos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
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
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Das Menü am Beacon: öffnen, kaufen, aufwerten. Dazu die Erstattung beim Abbau. */
final class BeaconMenu implements Listener {

    /** Fünf Reihen zu neun Feldern. Die sechste Reihe gehört den Knöpfen. */
    static final int MAX_EFFECTS = 45;

    /** Kennzeichnet unsere Inventare. effectIds hält fest, was beim Öffnen in welchem Feld lag. */
    private static final class Menu implements InventoryHolder {
        final Block block;
        final List<String> effectIds;
        Inventory inventory;

        Menu(Block block, List<String> effectIds) {
            this.block = block;
            this.effectIds = effectIds;
        }

        // Die Knöpfe der untersten Reihe, vom Ende her gezählt: Mitte, ganz links, ganz rechts.
        int rangeSlot() {
            return inventory.getSize() - 5;
        }

        int radiusSlot() {
            return inventory.getSize() - 9;
        }

        int settingsSlot() {
            return inventory.getSize() - 1;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final BeaconPlus plugin;

    BeaconMenu(BeaconPlus plugin) {
        this.plugin = plugin;
    }

    /** 0 heißt kostenlos. */
    private int price(Player p, Material item, int baseCost, int level) {
        if (!plugin.flag("payment.enabled") || isAdmin(p) && plugin.flag("payment.operators-free")) return 0;
        // Nie mehr verlangen, als in ein Inventar passt, sonst wäre die Stufe unbezahlbar.
        return Math.min(Setting.costFor(baseCost, level, (String) plugin.value("payment.growth")), 36 * item.getMaxStackSize());
    }

    /** Öffnet das Menü. Ein Rechtsklick ohne Schleichen läuft hier durch und öffnet das normale Beacon-Menü. */
    // HIGHEST: WorldGuard und Co. haben dann schon entschieden.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player p = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block.getType() != Material.BEACON || !p.isSneaking()) return;
        if (event.useInteractedBlock() == Event.Result.DENY) return;
        if (!mayUse(p)) return; // Schleichen + Rechtsklick setzt dann wie gewohnt einen Block
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        String reason = denied(p, block);
        if (reason != null) p.sendMessage(plugin.msg("prefix") + reason);
        else open(p, block);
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
        if (plugin.flag("players.only-own-beacon") && entry != null && !entry.owner.equals(p.getUniqueId())) {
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

    /** Baut das Menü auf. Es wächst mit der Zahl der Effekte, die dieser Spieler sehen darf. */
    private void open(Player p, Block block) {
        List<String> ids = plugin.effects.values().stream().filter(e -> available(p, e)).map(Effect::id).limit(MAX_EFFECTS).toList();
        Menu menu = new Menu(block, ids);
        int effectRows = Math.max(1, (ids.size() + 8) / 9);
        menu.inventory = Bukkit.createInventory(menu, (effectRows + 1) * 9, plugin.msg("menu-title"));
        fill(menu, p);
        p.openInventory(menu.inventory);
    }

    /** Zeichnet alle Knöpfe neu, beim Öffnen und nach jedem Klick. */
    private void fill(Menu menu, Player p) {
        Entry entry = plugin.store.beacons.get(Pos.of(menu.block));
        for (int i = 0; i < menu.effectIds.size(); i++) {
            Effect e = plugin.effects.get(menu.effectIds.get(i));
            menu.inventory.setItem(i, !available(p, e) ? null : button(p, e.icon(), e.name(), List.of(),
                    entry == null ? 0 : entry.effects.getOrDefault(e.id(), 0), e.maxLevel(), e.item(), e.baseCost()));
        }
        int rangeMax = plugin.num("range.max-level");
        int level = entry == null ? 0 : entry.range;
        String info = plugin.msg("range-info", "blocks", (int) plugin.range(plugin.activeTier(menu.block), entry));
        menu.inventory.setItem(menu.rangeSlot(), rangeMax == 0 ? null : button(p, Material.SPYGLASS, plugin.msg("range-name"), List.of(info),
                level, rangeMax, (Material) plugin.value("range.item"), plugin.num("range.base-cost")));
        if (isAdmin(p)) {
            boolean fixed = entry != null && entry.radius > 0;
            menu.inventory.setItem(menu.radiusSlot(), SettingsMenu.icon(Material.TARGET, "&eBereich dieses Beacons", List.of(
                    "&7Aktuell: &f" + (int) plugin.range(plugin.activeTier(menu.block), entry) + " Blöcke" + (fixed ? "" : " (automatisch)"),
                    "&eLinksklick +1, Rechtsklick -1", "&eMit Umschalttaste 10er-Schritte", "&eWegwerfen-Taste (Q): automatisch",
                    "&7Wirkt nur, solange der Beacon", "&7in einem geladenen Chunk steht", "&7Nur für Operatoren")));
            menu.inventory.setItem(menu.settingsSlot(), SettingsMenu.icon(Material.COMPARATOR, "&eEinstellungen", List.of("&7Nur für Operatoren")));
        }
    }

    /** Ein Knopf mit Stufe, Preis und Hinweisen. Was aktiv ist, glänzt wie ein verzaubertes Item. */
    private ItemStack button(Player p, Material icon, String name, List<String> info, int level, int max, Material item, int baseCost) {
        List<String> lore = new ArrayList<>(info);
        lore.add(plugin.msg("level", "level", level, "max", max));
        if (level >= max) {
            lore.add(plugin.msg("maxed"));
        } else {
            int cost = price(p, item, baseCost, level + 1);
            if (cost > 0) lore.add(plugin.msg("cost", "amount", cost, "item", Setting.itemName(item)));
            lore.add(plugin.msg(level == 0 ? "buy" : "upgrade"));
        }
        if (level > 0) lore.add(plugin.msg("remove"));
        ItemStack stack = SettingsMenu.icon(icon, name, lore);
        if (level > 0) {
            ItemMeta meta = stack.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    /** Verhindert, dass jemand Items in das Menü zieht oder die Knöpfe herausnimmt. */
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }

    /** Jeder Klick im Menü: Links kauft oder wertet auf, Rechts entfernt. */
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != menu.inventory || !(event.getWhoClicked() instanceof Player p)) return;

        // Seit dem Öffnen kann sich alles geändert haben, deshalb hier noch einmal komplett prüfen.
        Location at = menu.block.getLocation();
        if (p.getWorld() != at.getWorld() || p.getLocation().distanceSquared(at) > 100 || menu.block.getType() != Material.BEACON) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            return;
        }
        if (event.getSlot() == menu.settingsSlot()) {
            if (isAdmin(p)) plugin.settingsMenu.openServer(p);
            return;
        }
        if (event.getSlot() == menu.radiusSlot()) {
            if (isAdmin(p)) setRadius(p, menu, event.getClick());
            fill(menu, p);
            return;
        }
        String problem = denied(p, menu.block);
        if (problem == null && event.isLeftClick()) problem = buy(p, menu, event.getSlot());
        else if (problem == null && event.isRightClick()) remove(p, menu, event.getSlot());
        if (problem != null) p.sendMessage(plugin.msg("prefix") + problem);
        fill(menu, p);
    }

    /** Stellt den Bereich dieses Beacons fest ein, 1 bis 500 Blöcke. 0 bedeutet wieder automatisch. */
    private void setRadius(Player p, Menu menu, ClickType click) {
        Pos pos = Pos.of(menu.block);
        Entry entry = plugin.store.beacons.getOrDefault(pos, new Entry(p.getUniqueId()));
        if (click == ClickType.DROP) entry.radius = 0;
        else if (click.isLeftClick() || click.isRightClick()) {
            int current = (int) plugin.range(plugin.activeTier(menu.block), entry);
            entry.radius = Math.clamp(current + (click.isRightClick() ? -1 : 1) * (click.isShiftClick() ? 10 : 1), 1, 500);
        } else return;
        plugin.store.beacons.put(pos, entry);
        plugin.store.save();
    }

    /** Bestätigungen sieht nur der Spieler selbst, und nur wenn sie eingeschaltet sind. */
    private void confirm(Player p, String text) {
        if (plugin.flag("notify.confirmations")) p.sendMessage(plugin.msg("prefix") + text);
    }

    /** Kauft die nächste Stufe. Liefert den Ablehnungsgrund oder null. */
    private String buy(Player p, Menu menu, int slot) {
        Pos pos = Pos.of(menu.block);
        Entry old = plugin.store.beacons.get(pos);
        Entry entry = old != null ? old : new Entry(p.getUniqueId());

        // Reichweite und Effekte kauft man auf dieselbe Weise, nur Preis und Grenze kommen woanders her.
        boolean isRange = slot == menu.rangeSlot();
        Effect e = slot < menu.effectIds.size() ? plugin.effects.get(menu.effectIds.get(slot)) : null;
        if (!isRange && !available(p, e)) return null;

        int level = (isRange ? entry.range : entry.effects.getOrDefault(e.id(), 0)) + 1;
        int max = isRange ? plugin.num("range.max-level") : e.maxLevel();
        if (level > max) return null;

        if (!isRange && plugin.activeTier(menu.block) < e.minTier()) return plugin.msg("tier-too-low", "tier", e.minTier());
        if (!isAdmin(p) && !isRange && level == 1) {
            int limit = plugin.num("players.max-effects-per-beacon");
            long active = entry.effects.keySet().stream().filter(plugin.effects::containsKey).count();
            if (active >= limit) return plugin.msg("too-many-effects", "max", limit);
        }
        // Ab hier wird bezahlt. Was gezahlt wurde, merkt sich der Eintrag für die Erstattung.
        Material item = isRange ? (Material) plugin.value("range.item") : e.item();
        int cost = price(p, item, isRange ? plugin.num("range.base-cost") : e.baseCost(), level);
        if (cost > 0) {
            if (!p.getInventory().containsAtLeast(new ItemStack(item), cost)) {
                return plugin.msg("too-expensive", "amount", cost, "item", Setting.itemName(item));
            }
            for (ItemStack stack : stacks(item, cost)) p.getInventory().removeItem(stack);
            entry.paid.computeIfAbsent(isRange ? BeaconStore.RANGE : e.id(), k -> new HashMap<>()).merge(item, cost, Integer::sum);
        }
        if (isRange) entry.range = level;
        else entry.effects.put(e.id(), level);
        plugin.store.beacons.put(pos, entry);
        plugin.store.save();
        confirm(p, plugin.msg("bought", "name", isRange ? plugin.msg("range-name") : e.name(), "level", level));
        return null;
    }

    /** Nimmt einen Effekt oder die Reichweite ganz weg und erstattet die Items. */
    private void remove(Player p, Menu menu, int slot) {
        Entry entry = plugin.store.beacons.get(Pos.of(menu.block));
        boolean isRange = slot == menu.rangeSlot();
        Effect e = slot < menu.effectIds.size() ? plugin.effects.get(menu.effectIds.get(slot)) : null;
        if (entry == null || !isRange && !available(p, e)) return;
        if (isRange ? entry.range == 0 : entry.effects.remove(e.id()) == null) return;
        if (isRange) entry.range = 0;
        Map<Material, Integer> paid = entry.paid.remove(isRange ? BeaconStore.RANGE : e.id());
        plugin.store.save();
        if (paid != null) drop(p.getLocation(), paid);
        confirm(p, plugin.msg("removed", "name", isRange ? plugin.msg("range-name") : e.name()));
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
                Bukkit.getScheduler().runTask(plugin, () -> at.getWorld().dropItemNaturally(at, stack));
            }
        });
    }
}
