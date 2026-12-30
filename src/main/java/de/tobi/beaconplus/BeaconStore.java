package de.tobi.beaconplus;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Aufgewertete Beacons, gespeichert in beacons.yml. */
final class BeaconStore {

    /** Wo ein Beacon steht. Dient als Schlüssel, deshalb der Name der Welt und nicht das Welt-Objekt. */
    record Pos(String world, int x, int y, int z) {
        static Pos of(Block b) {
            return new Pos(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        }
    }

    /** Was an einem Beacon eingestellt ist. */
    static final class Entry {
        /** Wer hier zuerst etwas aktiviert hat. Null, solange nur ein Operator den Bereich eingestellt hat. */
        UUID owner;
        /** Hat der Besitzer andere Spieler freigegeben? */
        boolean shared;
        /** Kennung des Effekts und seine Stufe. */
        final Map<String, Integer> effects = new LinkedHashMap<>();
        /** Bezahlte Items je Effekt-Kennung. Die Reichweite steht unter RANGE. */
        final Map<String, Map<Material, Integer>> paid = new HashMap<>();
        /** Gekaufte Aufwertungen der Reichweite, nicht Blöcke. */
        int range;
        /** Vom Operator festgelegter Bereich in Blöcken, 0 heißt automatisch. */
        int radius;
    }

    /** Kann mit keiner Effekt-Kennung zusammenfallen, dort ist # verboten. */
    static final String RANGE = "#range";

    final Map<Pos, Entry> beacons = new HashMap<>();
    private final File file;
    private final Logger log;

    BeaconStore(File file, Logger log) {
        this.file = file;
        this.log = log;
    }

    /** Wirft bei kaputter Datei, statt sie später mit leeren Daten zu überschreiben. */
    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) return;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (Map<?, ?> m : yaml.getMapList("beacons")) {
            try {
                Entry e = new Entry();
                if (m.get("owner") instanceof String owner) e.owner = UUID.fromString(owner);
                e.shared = Boolean.TRUE.equals(m.get("shared"));
                e.range = (Integer) m.get("range");
                if (m.get("radius") instanceof Integer r) e.radius = r;
                ((Map<?, ?>) m.get("effects")).forEach((k, v) -> e.effects.put(k.toString(), (Integer) v));
                ((Map<?, ?>) m.get("paid")).forEach((id, items) -> {
                    Map<Material, Integer> to = e.paid.computeIfAbsent(id.toString(), x -> new HashMap<>());
                    ((Map<?, ?>) items).forEach((k, v) -> to.put(Material.valueOf(k.toString()), (Integer) v));
                });
                beacons.put(new Pos((String) m.get("world"), (Integer) m.get("x"), (Integer) m.get("y"), (Integer) m.get("z")), e);
            } catch (RuntimeException ex) {
                throw new InvalidConfigurationException("Ungültiger Eintrag: " + m, ex);
            }
        }
    }

    // ponytail: schreibt bei jeder Änderung die ganze Datei, ab einigen tausend Beacons lieber gebündelt speichern
    /** Schreibt alle Beacons in beacons.yml. */
    void save() {
        List<Map<String, Object>> list = new ArrayList<>();
        beacons.forEach((pos, e) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", pos.world());
            m.put("x", pos.x());
            m.put("y", pos.y());
            m.put("z", pos.z());
            if (e.owner != null) m.put("owner", e.owner.toString());
            m.put("shared", e.shared);
            m.put("range", e.range);
            m.put("radius", e.radius);
            m.put("effects", new LinkedHashMap<>(e.effects));
            Map<String, Object> paid = new LinkedHashMap<>();
            e.paid.forEach((id, items) -> {
                Map<String, Integer> plain = new LinkedHashMap<>();
                items.forEach((mat, n) -> plain.put(mat.name(), n));
                paid.put(id, plain);
            });
            m.put("paid", paid);
            list.add(m);
        });
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("beacons", list);
        try {
            // Erst daneben schreiben, dann tauschen: ein Absturz mitten im Schreiben zerstört nichts.
            File tmp = new File(file.getPath() + ".tmp");
            Files.writeString(tmp.toPath(), yaml.saveToString(), StandardCharsets.UTF_8);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            log.log(Level.SEVERE, "beacons.yml konnte nicht gespeichert werden", ex);
        }
    }
}
