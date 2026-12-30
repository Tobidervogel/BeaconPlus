package de.tobi.beaconplus;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Läuft bei jedem Build. Bricht ihn ab, wenn die Logik kaputt ist. */
final class SelfCheck {

    public static void main(String[] args) throws Exception {
        assert Updater.isNewer("1.10.0", "1.9.0");
        assert Updater.isNewer("1.0.1", "1.0");
        assert !Updater.isNewer("1.0", "1.0.0");
        assert !Updater.isNewer("0.9.9", "1.0.0");
        assert !Updater.isNewer("2.0-beta", "1.0.0");

        assert Setting.costFor(16, 3, "fixed") == 16;
        assert Setting.costFor(16, 3, "linear") == 48;
        assert Setting.costFor(16, 3, "double") == 64;
        for (String growth : Setting.GROWTH) {
            assert Setting.costFor(0, 255, growth) == 0 : "0 heißt kostenlos";
            for (int level = 1; level < 255; level++) {
                int cost = Setting.costFor(Setting.MAX_COST, level, growth);
                assert cost > 0 && cost <= Setting.MAX_COST : growth + " läuft über bei Stufe " + level;
                assert Setting.costFor(7, level + 1, growth) >= Setting.costFor(7, level, growth) : "Preis sinkt";
            }
        }

        assert BeaconPlus.inRange(50.5, 0, -50.5, 50);
        assert !BeaconPlus.inRange(50.6, 0, 0, 50);
        assert BeaconPlus.inRange(0, 300, 0, 50) : "nach oben offen";
        assert !BeaconPlus.inRange(0, -51, 0, 50);

        Setting heights = Setting.find(Setting.EFFECT, "heights");
        assert heights.parse("[10, 20]").equals(java.util.List.of(10, 20)) : "so steht es in der Datei";
        assert heights.parse("10,20").equals(heights.parse("[10, 20]")) && heights.parse("").equals(java.util.List.of());
        for (String wrong : new String[] {"0", "10,x", "-5", "1000"}) {
            try {
                heights.parse(wrong);
                throw new AssertionError("Flughöhe angenommen: " + wrong);
            } catch (IllegalArgumentException expected) { }
        }
        var fly = new BeaconPlus.Effect("f", "f", null, Specials.Special.FLY, null, 9, null, 8, true, true, 3, java.util.List.of(10, 25), java.util.List.of(5, 40));
        assert fly.height(1) == 10 && fly.height(2) == 25 && fly.height(4) == 45 : "fehlende Höhen gehen in Zehnerschritten weiter";
        assert fly.cost(1, "linear") == 5 && fly.cost(2, "linear") == 40 && fly.cost(3, "linear") == 24 : "ohne eigenen Preis gilt der Grundpreis";
        Setting prices = Setting.find(Setting.EFFECT, "prices");
        assert prices.parse("0,16,2304").equals(java.util.List.of(0, 16, 2304)) && prices.parse("auto").equals(java.util.List.of());
        // Alle kurzen Wirkungen müssen ungekürzt auf die rechte Seite des Menüs passen.
        for (String text : SettingsMenu.briefs()) assert Page.width(text) <= 100 : text + " ist " + Page.width(text) + " Pixel breit";

        for (String effect : SettingsMenu.known()) assert SettingsMenu.icon(effect) != null : effect; // wirft bei einem Tippfehler

        updater(Path.of(args[0]), args[1]);
        System.out.println("Selbsttest bestanden");
    }

    /** Spielt GitHub auf localhost nach, mit der echten signierten Jar. */
    private static void updater(Path signed, String version) throws Exception {
        byte[] good = Files.readAllBytes(signed);
        byte[][] served = {good};
        String[] tag = {version};
        boolean[] testBuild = {false};
        String[] host = {null};
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        host[0] = base;
        server.createContext("/", ex -> {
            byte[] body = ex.getRequestURI().getPath().endsWith(".jar") ? served[0]
                    : ("{\"prerelease\":" + testBuild[0] + ",\"tag_name\":\"v" + tag[0] + "\",\"assets\":[{\"name\":\"BeaconPlus.jar\",\"browser_download_url\":\""
                            + host[0] + "/t/r/x.jar\"}]}").getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.start();
        Path dir = Files.createTempDirectory("beaconplus");
        Path target = dir.resolve("update").resolve("BeaconPlus.jar");
        try {
            assert Updater.fetch(base, base + "/", "t/r", version, target) == null : "gleiche Version darf nicht laden";
            assert !Files.exists(target);

            testBuild[0] = true;
            assert Updater.fetch(base, base + "/", "t/r", "0.0.1", target) == null : "Test-Build darf nicht laden";
            assert !Files.exists(target);
            testBuild[0] = false;

            served[0] = rezip(good, "plugin.yml", false, false);
            assertRejected(base, target, "veränderte Datei");
            served[0] = rezip(good, null, true, false);
            assertRejected(base, target, "zusätzliche Datei");
            served[0] = rezip(good, null, false, true);
            assertRejected(base, target, "Signatur entfernt");
            served[0] = good;
            tag[0] = "99.0.0";
            assertRejected(base, target, "alte Jar als neue Version ausgegeben");
            tag[0] = version;
            host[0] = "http://example.invalid";
            assertRejected(base, target, "fremde Adresse");
            host[0] = base;

            assert version.equals(Updater.fetch(base, base + "/", "t/r", "0.0.1", target));
            assert java.util.Arrays.equals(Files.readAllBytes(target), good);
        } finally {
            server.stop(0);
            Files.deleteIfExists(target);
            Files.deleteIfExists(target.getParent());
            Files.deleteIfExists(dir);
        }
    }

    private static byte[] rezip(byte[] jar, String change, boolean extra, boolean strip) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar)); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null;) {
                if (strip && e.getName().matches("META-INF/.*\\.(SF|RSA)")) continue;
                zip.putNextEntry(new ZipEntry(e.getName()));
                in.transferTo(zip);
                if (e.getName().equals(change)) zip.write("# geändert\n".getBytes(StandardCharsets.UTF_8));
            }
            if (extra) {
                zip.putNextEntry(new ZipEntry("Boese.class"));
                zip.write(1);
            }
        }
        return out.toByteArray();
    }

    private static void assertRejected(String base, Path target, String what) throws InterruptedException {
        try {
            Updater.fetch(base, base + "/", "t/r", "0.0.1", target);
        } catch (IOException expected) {
            System.out.println("abgelehnt, " + what + ": " + expected.getMessage());
            assert !Files.exists(target) : what;
            return;
        }
        throw new AssertionError("nicht abgelehnt: " + what);
    }
}
