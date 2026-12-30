package de.tobi.beaconplus;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

/**
 * Bringt die Bilder der Oberfläche zu den Spielern. Beim Beitreten schickt der Server nur eine Adresse und eine Prüfsumme,
 * das Spiel lädt die Datei dann selbst. Deshalb liegt sie neben jeder Version auf GitHub.
 */
final class Pack implements Listener {

    static final String FILE = "BeaconPlus-Oberflaeche.zip";
    /** Eigene Kennung, damit andere Resourcepacks des Servers unberührt bleiben. */
    private static final UUID ID = UUID.fromString("5d0c3b1e-6c0f-4a52-9f0e-bea000b1a500");

    private final BeaconPlus plugin;
    /** Dieselbe Datei steckt in der Jar. Aus ihr kommt die Prüfsumme, eine andere Datei nimmt das Spiel dann nicht an. */
    private final byte[] sha1;
    private final Set<UUID> loaded = new HashSet<>();
    /** Nur wenn die Bilder wirklich ladbar sind, dürfen sie Pflicht sein. Sonst käme niemand mehr auf den Server. */
    private volatile boolean available;

    Pack(BeaconPlus plugin) {
        this.plugin = plugin;
        try (InputStream in = plugin.getResource(FILE)) {
            sha1 = sha1(in.readAllBytes());
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        // ponytail: Prüfung nur beim Start und jede Stunde. Fällt die Adresse dazwischen aus, gilt die Pflicht noch bis zur nächsten Prüfung.
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, 0, 20 * 60 * 60);
    }

    private static byte[] sha1(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-1").digest(data);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Lädt die Bilder einmal selbst, so wie es gleich die Spieler tun, und vergleicht die Prüfsumme. */
    private void check() {
        String url = url();
        boolean wanted = plugin.flag("menu.pack") && plugin.flag("menu.pack-required");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok = false;
            try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
                HttpResponse<byte[]> answer = http.send(Updater.request(url), HttpResponse.BodyHandlers.ofByteArray());
                ok = answer.statusCode() == 200 && Arrays.equals(sha1, sha1(answer.body()));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | IllegalArgumentException ex) {
                // bleibt false
            }
            available = ok;
            if (!ok && wanted) {
                plugin.getLogger().warning("Die Bilder für das Menü sind nicht erreichbar: " + url
                        + ". Damit niemand ausgesperrt wird, sind sie keine Pflicht. Nächster Versuch in einer Stunde.");
            }
        });
    }

    private String url() {
        String url = plugin.getConfig().getString("menu.pack-url", "");
        if (!url.isBlank()) return url;
        return "https://github.com/" + plugin.getConfig().getString("update.repo") + "/releases/download/v" + plugin.getDescription().getVersion() + "/" + FILE;
    }

    boolean loadedBy(Player p) {
        return loaded.contains(p.getUniqueId()) && plugin.flag("menu.pack");
    }

    /** Nach dem Start und nach jeder Änderung der Einstellung: an alle schicken oder bei allen entfernen. */
    void refresh() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.flag("menu.pack")) send(p);
            else p.removeResourcePack(ID);
        }
    }

    private void send(Player p) {
        // Bedrock-Spieler kommen über Floodgate, ihre Kennung beginnt mit Nullen. Sie können Java-Packs nicht laden.
        if (!plugin.flag("menu.pack") || p.getUniqueId().getMostSignificantBits() == 0) return;
        p.addResourcePack(ID, url(), sha1, plugin.msg("pack-prompt"), available && plugin.flag("menu.pack-required"));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        send(event.getPlayer());
    }

    /** Das Spiel meldet, ob es geklappt hat. Ohne Erfolg bleibt es für diesen Spieler beim Kistenmenü. */
    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (!event.getID().equals(ID)) return;
        UUID player = event.getPlayer().getUniqueId();
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> loaded.add(player);
            case ACCEPTED, DOWNLOADED -> { }
            // Das Spiel merkt sich ein Nein je Server und lehnt danach still ab. Ohne Hinweis wüsste niemand, warum die Oberfläche fehlt.
            case DECLINED -> {
                loaded.remove(player);
                event.getPlayer().sendMessage(plugin.msg("pack-declined"));
            }
            default -> {
                loaded.remove(player);
                if (event.getStatus() != PlayerResourcePackStatusEvent.Status.DISCARDED) {
                    plugin.getLogger().warning(event.getPlayer().getName() + " konnte die Oberfläche nicht laden (" + event.getStatus()
                            + ") und sieht das einfache Menü.");
                }
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        loaded.remove(event.getPlayer().getUniqueId());
    }
}
