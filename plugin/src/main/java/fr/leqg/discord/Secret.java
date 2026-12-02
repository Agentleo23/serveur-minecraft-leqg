package fr.leqg.discord;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;

/**
 * Le secret partagé avec le bot (DISCORD.md § 2.3) : 32 octets aléatoires, en base64url sur une ligne, dans
 * {@code plugins/LEQG/discord/secret.txt} (droits 600 si le système le permet). Jamais dans discord.yml, jamais
 * affiché ni écrit dans le journal du serveur : seuls ses 4 premiers caractères sont montrés, pour vérifier qu'on a
 * copié le bon.
 */
final class Secret {

    static final String FICHIER = "secret.txt";

    private Secret() {
    }

    /** Le secret lu dans le fichier. @throws IOException absent, illisible ou pas 32 octets en base64url */
    static byte[] lire(Path f) throws IOException {
        String s = Files.readString(f, StandardCharsets.UTF_8).strip();
        byte[] b;
        try {
            b = Enveloppe.deb64(s);
        } catch (Enveloppe.Refus e) {
            throw new IOException("secret.txt n'est pas du base64url");
        }
        if (b.length != Enveloppe.OCTETS_SECRET) {
            throw new IOException("secret.txt ne fait pas " + Enveloppe.OCTETS_SECRET + " octets (" + b.length + ")");
        }
        return b;
    }

    /** Le secret, créé s'il n'existe pas encore. @throws IOException fichier abîmé (jamais écrasé : leqg discord secret nouveau) */
    static byte[] lireOuCreer(Path f) throws IOException {
        if (!Files.exists(f)) {
            return nouveau(f);
        }
        return lire(f);
    }

    /** Fabrique et écrit un nouveau secret (l'ancien cesse aussitôt de marcher). */
    static byte[] nouveau(Path f) throws IOException {
        byte[] b = new byte[Enveloppe.OCTETS_SECRET];
        new SecureRandom().nextBytes(b);
        Files.createDirectories(f.getParent());
        Path tmp = f.resolveSibling(FICHIER + ".tmp");
        Files.deleteIfExists(tmp);
        try {
            Files.createFile(tmp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } catch (UnsupportedOperationException e) {
            Files.createFile(tmp);
        }
        Files.writeString(tmp, Enveloppe.b64(b) + "\n", StandardCharsets.UTF_8);
        try {
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        }
        return b;
    }

    /** Les 4 premiers caractères du secret tel qu'il est écrit (pour vérifier la copie dans le .env du bot). */
    static String debut(byte[] secret) {
        return Enveloppe.b64(secret).substring(0, 4);
    }
}
