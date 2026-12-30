package de.tobi.beaconplus;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/** Holt das neueste GitHub-Release in den Update-Ordner, aber nur mit gültiger Signatur. Den Austausch beim Neustart macht der Server selbst. */
final class Updater {

    private Updater() {}

    /** Liefert die geladene Version oder null, wenn die laufende aktuell ist. */
    static String fetch(String api, String downloadBase, String repo, String current, Path target)
            throws IOException, InterruptedException {
        if (!repo.matches("[\\w.-]+/[\\w.-]+")) throw new IOException("update.repo muss \"Name/Repo\" sein");
        try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10)).build()) {
            // Schritt 1: GitHub fragen, welche Version die neueste ist.
            HttpResponse<String> answer = http.send(request(api + "/repos/" + repo + "/releases/latest"), HttpResponse.BodyHandlers.ofString());
            if (answer.statusCode() == 404) throw new IOException("kein Release unter github.com/" + repo + " gefunden");
            if (answer.statusCode() != 200) throw new IOException("GitHub antwortet mit " + answer.statusCode());

            JsonObject release = JsonParser.parseString(answer.body()).getAsJsonObject();
            // Test-Builds sind Vorabversionen. "latest" enthält sie ohnehin nicht, das hier ist der zweite Riegel.
            if (release.has("prerelease") && release.get("prerelease").getAsBoolean()) return null;
            String version = release.get("tag_name").getAsString().replaceFirst("^v", "");
            if (!isNewer(version, current)) return null;

            // Schritt 2: die Jar im Release suchen und laden.
            for (JsonElement el : release.getAsJsonArray("assets")) {
                JsonObject asset = el.getAsJsonObject();
                if (!asset.get("name").getAsString().endsWith(".jar")) continue;
                String url = asset.get("browser_download_url").getAsString();
                if (!url.startsWith(downloadBase + repo + "/")) throw new IOException("unerwartete Download-Adresse");

                HttpResponse<byte[]> jar = http.send(request(url), HttpResponse.BodyHandlers.ofByteArray());
                if (jar.statusCode() != 200) throw new IOException("Download antwortet mit " + jar.statusCode());

                // Schritt 3: erst daneben ablegen und prüfen, dann in den Update-Ordner schieben.
                Files.createDirectories(target.getParent());
                Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
                try {
                    Files.write(tmp, jar.body());
                    // Die signierte Version muss zum Release passen, sonst ließe sich eine alte Jar als neue ausgeben.
                    if (!Signature.verify(tmp.toFile()).equals(version)) throw new IOException("Version in der Jar passt nicht zum Release");
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(tmp);
                }
                return version;
            }
            throw new IOException("Release " + version + " enthält keine Jar");
        }
    }

    /** Eine Anfrage mit Zeitlimit. GitHub verlangt einen User-Agent, mehr als den Namen des Plugins erfährt es nicht. */
    private static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).header("User-Agent", "BeaconPlus").build();
    }

    /** SHA-256 als Text: eine Prüfsumme, die sich bei jeder kleinsten Änderung völlig ändert. */
    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Vergleicht Zahl für Zahl: 1.10.0 ist neuer als 1.9.0. Alles außer reinen Zahlen gilt nie als neuer. */
    static boolean isNewer(String candidate, String current) {
        if (!candidate.matches("\\d{1,9}(\\.\\d{1,9})*") || !current.matches("\\d{1,9}(\\.\\d{1,9})*")) return false;
        String[] a = candidate.split("\\."), b = current.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i]) : 0, y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }
}
