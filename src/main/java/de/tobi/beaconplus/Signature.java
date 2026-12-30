package de.tobi.beaconplus;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.CodeSigner;
import java.security.cert.CertificateException;
import java.util.Collections;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Prüft, ob jede Datei einer Jar mit dem BeaconPlus-Schlüssel signiert ist.
 *
 * <p>Eine Signatur ist wie ein Siegel: Nur wer den geheimen Schlüssel hat, kann es anbringen, aber jeder kann es prüfen.
 * Wird danach auch nur ein Zeichen geändert, passt es nicht mehr. Das Prüfen übernimmt Java selbst.
 */
final class Signature {

    /** SHA-256 des Zertifikats. Der geheime Schlüssel dazu gehört nie ins Projekt. */
    private static final String SIGNER = "13c2f1ffb88c8ef9ef937ad4566f97b5ac7d09516af51fec8a239500a4381f69";

    private Signature() {}

    /** Liefert die Version aus der geprüften Jar. Wirft, wenn etwas fehlt, verändert oder fremd signiert ist. */
    static String verify(File file) throws IOException {
        try (JarFile jar = new JarFile(file, true)) {
            String version = null;
            for (JarEntry entry : Collections.list(jar.entries())) {
                byte[] data;
                try (InputStream in = jar.getInputStream(entry)) {
                    data = in.readAllBytes(); // erst das vollständige Lesen löst Javas Prüfung aus
                }
                if (entry.isDirectory() || entry.getName().matches("META-INF/(MANIFEST\\.MF|[^/]+\\.(SF|RSA))")) continue;
                if (!signedByUs(entry)) throw new IOException("nicht gültig signiert: " + entry.getName());
                if (entry.getName().equals("plugin.yml")) {
                    version = new String(data, StandardCharsets.UTF_8).lines().filter(l -> l.startsWith("version:"))
                            .map(l -> l.substring(8).replace("\"", "").trim()).findFirst().orElse(null);
                }
            }
            if (version == null) throw new IOException("plugin.yml fehlt");
            return version;
        } catch (SecurityException | CertificateException ex) {
            throw new IOException("Signatur ungültig: " + ex.getMessage(), ex);
        }
    }

    /** Hat jemand mit genau unserem Zertifikat unterschrieben? Eine gültige, aber fremde Signatur reicht nicht. */
    private static boolean signedByUs(JarEntry entry) throws CertificateException {
        CodeSigner[] signers = entry.getCodeSigners();
        if (signers == null) return false;
        for (CodeSigner s : signers) {
            if (Updater.sha256(s.getSignerCertPath().getCertificates().getFirst().getEncoded()).equals(SIGNER)) return true;
        }
        return false;
    }
}
