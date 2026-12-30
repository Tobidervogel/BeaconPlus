package de.tobi.beaconplus;

import de.tobi.beaconplus.BeaconStore.Pos;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Effekte, die es in Minecraft nicht gibt. In effects.yml heißen sie beaconplus:glide und so weiter. */
final class Specials implements Listener {

    /** Die Spezialeffekte mit Name, Symbol, kurzer und langer Erklärung fürs Menü. */
    enum Special {
        GLIDE("Gleiten", Material.ELYTRA, "ohne Elytra gleiten", "In der Luft Springen drücken: gleiten ohne Elytra"),
        LAUNCH("Abheben", Material.WIND_CHARGE, "schleudert hoch", "Schleichen und Springen schleudert dich hoch"),
        FLY("Fliegen", Material.FEATHER, "", "Fliegen wie im Kreativmodus, nur im Bereich des Beacons"),
        NO_FALL("Kein Fallschaden", Material.GOLDEN_BOOTS, "sicher landen", "Stürze tun nicht weh"),
        NO_HUNGER("Kein Hunger", Material.COOKED_BEEF, "immer satt", "Die Hungerleiste sinkt nicht"),
        MORE_XP("Mehr Erfahrung", Material.EXPERIENCE_BOTTLE, "", "Stufe 1 gibt doppelte Erfahrung, Stufe 2 dreifache");

        final String label;
        final Material icon;
        /** Kurz genug für die rechte Seite des Menüs. Leer, wenn die Wirkung von der Stufe abhängt. */
        final String brief;
        final String hint;

        Special(String label, Material icon, String brief, String hint) {
            this.label = label;
            this.icon = icon;
            this.brief = brief;
            this.hint = hint;
        }

        String key() {
            return "beaconplus:" + name().toLowerCase(java.util.Locale.ROOT);
        }

        static Special byKey(String key) {
            for (Special s : values()) if (s.key().equals(key)) return s;
            return null;
        }
    }

    /** Alle 5 Ticks wird geprüft, also viermal pro Sekunde. */
    private static final int STEP = 5;

    /** Ein laufender Effekt: seine Stufe und der Tick, an dem er endet. */
    private record Active(int level, long until) {}

    /** Bereich eines Beacons, in dem man fliegen darf, und die höchste erlaubte Höhe darin. */
    private record Zone(Pos beacon, double range, int ceiling, long until) {
        boolean contains(Player p) {
            return p.getWorld().getName().equals(beacon.world()) && BeaconPlus.inRange(p.getLocation(), beacon, range);
        }
    }

    private final BeaconPlus plugin;
    /** Bleibt auch nach einem Absturz beim Spieler, damit Fliegen nicht für immer erlaubt bleibt. */
    private final NamespacedKey flyMark;
    /** Bleibt beim Abmelden in der Luft gespeichert, damit der Sturz nach dem Wiederkommen nicht weh tut. */
    private final NamespacedKey landingMark;
    /** Welche Spezialeffekte gerade bei wem laufen. */
    private final Map<UUID, Map<Special, Active>> active = new HashMap<>();
    /** Wo jemand fliegen darf, je Beacon ein Bereich. So reißt das Fliegen zwischen zwei Beacons nicht ab. */
    private final Map<UUID, Map<Pos, Zone>> zones = new HashMap<>();
    /** Wer nach dem Fliegen gerade langsam zu Boden sinkt. */
    private final Set<UUID> floating = new HashSet<>();
    /** Wer gerade durch dieses Plugin gleitet. Echte Elytren stehen hier nicht. */
    private final Set<UUID> gliding = new HashSet<>();
    /** Nächster Sturz tut nicht weh: der Effekt hat den Spieler erst in die Luft gebracht. */
    private final Set<UUID> softLanding = new HashSet<>();
    /** Wer die Sprungtaste gedrückt hält. Nur ein neuer Druck zählt, Festhalten nicht. */
    private final Set<UUID> jumpHeld = new HashSet<>();
    /** Eigener Zähler in Ticks. Die Uhrzeit wäre falsch, wenn der Server stockt. */
    private long now;

    Specials(BeaconPlus plugin) {
        this.plugin = plugin;
        flyMark = new NamespacedKey(plugin, "fly");
        landingMark = new NamespacedKey(plugin, "landing");
        Bukkit.getOnlinePlayers().forEach(this::revokeFlight);
        Bukkit.getScheduler().runTaskTimer(plugin, this::step, STEP, STEP);
    }

    /** Kommt alle vier Sekunden vom Beacon und verlängert den Effekt. */
    void give(Player p, Special s, int level, int ticks) {
        Map<Special, Active> mine = active.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Special.class));
        // Mehrere Beacons: die stärkste laufende Stufe gewinnt.
        mine.merge(s, new Active(level, now + ticks), (a, b) -> a.until() > now && a.level() > b.level() ? a : b);
    }

    /** Dasselbe fürs Fliegen. Es gilt nur im Bereich des Beacons, deshalb merkt sich das Plugin den Bereich dazu. */
    void allowFlight(Player p, Pos beacon, double range, int ceiling, int ticks) {
        zones.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).put(beacon, new Zone(beacon, range, ceiling, now + ticks));
        fly(p);
    }

    /** Erlaubt das Fliegen im Bereich und beendet es außerhalb. */
    private void fly(Player p) {
        // Überlappen sich mehrere Beacons, zählt die größte Höhe.
        OptionalInt ceiling = zones.getOrDefault(p.getUniqueId(), Map.of()).values().stream()
                .filter(z -> z.until() > now && z.contains(p)).mapToInt(Zone::ceiling).max();
        if (ceiling.isEmpty()) {
            revokeFlight(p);
            return;
        }
        if (canFly(p) && !p.getAllowFlight()) {
            p.setAllowFlight(true);
            p.getPersistentDataContainer().set(flyMark, PersistentDataType.BYTE, (byte) 1);
        }
        limitHeight(p, ceiling.getAsInt());
    }

    /** Stufe des laufenden Effekts, 0 heißt nicht aktiv. */
    private int level(Player p, Special s) {
        Active a = active.getOrDefault(p.getUniqueId(), Map.of()).get(s);
        return a == null || a.until() <= now ? 0 : a.level();
    }

    /** Räumt auf: beendet Fliegen und Gleiten, wenn der Effekt abgelaufen oder der Spieler gelandet ist. */
    private void step() {
        now += STEP;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            fly(p);
            if (floating.contains(id)) {
                if (grounded(p) || p.isFlying() || p.isGliding()) floating.remove(id);
                else sink(p);
            }
            if (gliding.contains(id) && (level(p, Special.GLIDE) == 0 || grounded(p))) {
                gliding.remove(id);
                p.setGliding(false);
            }
            // Erst nach dem Aufprall aufheben, der Schaden kommt im selben Moment wie die Landung.
            if (softLanding.contains(id) && !gliding.contains(id) && !p.isFlying() && grounded(p) && p.getVelocity().getY() <= 0) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (grounded(p) && !gliding.contains(id)) softLanding.remove(id);
                }, 2);
            }
        }
        active.values().removeIf(m -> {
            m.values().removeIf(a -> a.until() <= now);
            return m.isEmpty();
        });
        zones.values().removeIf(m -> {
            m.values().removeIf(z -> z.until() <= now);
            return m.isEmpty();
        });
    }

    /** Drückt beim Fliegen sanft nach unten, sobald die Höhe der Stufe erreicht ist. */
    private void limitHeight(Player p, int ceiling) {
        double above = p.getLocation().getY() - ceiling;
        if (above <= 0 || !p.isFlying() || !p.getPersistentDataContainer().has(flyMark, PersistentDataType.BYTE) || !canFly(p)) return;
        if (above < 4) {
            p.setVelocity(p.getVelocity().setY(-0.8));
        } else {
            // Wer den Stoß nicht mitmacht oder von einem Berg losfliegt, fällt. Ein Teleport könnte ihn in Blöcke setzen.
            softLanding.add(p.getUniqueId());
            p.setFlying(false);
        }
    }

    /** Kreativ und Zuschauer fliegen sowieso, die fasst das Plugin nicht an. */
    private static boolean canFly(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    /** Nimmt nur zurück, was wir selbst gegeben haben. Fliegen von anderen Plugins oder Kreativmodus bleibt. */
    private void revokeFlight(Player p) {
        if (!p.getPersistentDataContainer().has(flyMark, PersistentDataType.BYTE)) return;
        p.getPersistentDataContainer().remove(flyMark);
        if (!canFly(p)) return;
        if (p.isFlying()) {
            softLanding.add(p.getUniqueId());
            floating.add(p.getUniqueId());
            sink(p);
        }
        p.setFlying(false);
        p.setAllowFlight(false);
    }

    /** Sanfter Fall für anderthalb Sekunden, wird bis zur Landung verlängert. Ein längerer eigener Trank bleibt unberührt. */
    private static void sink(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 30, 0, true, false, true));
    }

    /** Verlässt sich nicht auf den Client: ein manipulierter Client könnte die Landung verschweigen. */
    private static boolean grounded(Player p) {
        if (p.isOnGround() || p.isInWater() || p.isInsideVehicle()) return true;
        // Ein Spieler ist 0,6 Blöcke breit. Geprüft werden die vier Ecken seiner Füße, knapp darunter.
        Location l = p.getLocation();
        for (double dx : new double[] {-0.29, 0.29}) {
            for (double dz : new double[] {-0.29, 0.29}) {
                if (!l.clone().add(dx, -0.1, dz).getBlock().isPassable()) return true;
            }
        }
        return false;
    }

    /** Sprungtaste: am Boden mit Schleichen schleudert sie hoch (Abheben), in der Luft startet sie das Gleiten. */
    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        if (!event.getInput().isJump()) {
            jumpHeld.remove(id);
            return;
        }
        if (!jumpHeld.add(id) || p.isFlying() || p.isInsideVehicle()) return;
        if (grounded(p)) {
            int launch = level(p, Special.LAUNCH);
            if (launch > 0 && event.getInput().isSneak()) {
                softLanding.add(id);
                p.setVelocity(new Vector(0, Math.min(0.8 + 0.5 * launch, 3.9), 0));
            }
        } else if (level(p, Special.GLIDE) > 0 && !p.isGliding()) {
            gliding.add(id);
            softLanding.add(id);
            p.setGliding(true);
        }
    }

    /** Der Server will das Gleiten jeden Tick beenden, weil keine Elytra da ist. */
    @EventHandler
    public void onToggleGlide(EntityToggleGlideEvent event) {
        if (!event.isGliding() && gliding.contains(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    /** Raketen würden beim Gleiten nach oben ziehen. Ob das erlaubt ist, entscheidet der Operator. */
    @EventHandler
    public void onRocket(PlayerInteractEvent event) {
        if (event.getItem() == null || event.getItem().getType() != Material.FIREWORK_ROCKET) return;
        if (gliding.contains(event.getPlayer().getUniqueId()) && !plugin.flag("effect.glide-rockets")) {
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    /** Kein Fallschaden, entweder durch den Effekt selbst oder weil Gleiten, Fliegen oder Abheben den Sturz verursacht hat. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        if (softLanding.remove(p.getUniqueId()) || level(p, Special.NO_FALL) > 0) event.setCancelled(true);
    }

    /** Nur das Sinken wird verhindert, Essen füllt die Leiste weiter auf. */
    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player p && event.getFoodLevel() < p.getFoodLevel() && level(p, Special.NO_HUNGER) > 0) {
            event.setCancelled(true);
        }
    }

    /** Stufe 1 verdoppelt, Stufe 2 verdreifacht und so weiter. */
    @EventHandler
    public void onExp(PlayerExpChangeEvent event) {
        if (event.getAmount() > 0) event.setAmount(event.getAmount() * (1 + level(event.getPlayer(), Special.MORE_XP)));
    }

    /** Nach einem Absturz des Servers konnte niemand das Fliegen zurücknehmen, das passiert dann hier. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        revokeFlight(p);
        if (p.getPersistentDataContainer().has(landingMark, PersistentDataType.BYTE)) {
            p.getPersistentDataContainer().remove(landingMark);
            softLanding.add(p.getUniqueId());
            floating.add(p.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        stop(event.getPlayer());
    }

    /** Beim Abmelden und beim Abschalten des Plugins. */
    void stop(Player p) {
        UUID id = p.getUniqueId();
        revokeFlight(p);
        if (gliding.remove(id)) p.setGliding(false);
        active.remove(id);
        zones.remove(id);
        floating.remove(id);
        if (softLanding.remove(id)) p.getPersistentDataContainer().set(landingMark, PersistentDataType.BYTE, (byte) 1);
        jumpHeld.remove(id);
    }
}
