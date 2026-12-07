package fr.leqg.core.maj;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Vérifie qu'un jar téléchargé est bien le LEQG annoncé par le manifeste, avant de le poser. */
public final class JarLeqg {

    static final String CLASSE_PRINCIPALE = "fr.leqg.LeqgPlugin";

    private JarLeqg() {
    }

    /** Ce que dit le plugin.yml d'un jar (null si absent). */
    public record Infos(@Nullable String nom, @Nullable String version, @Nullable String main, boolean mainPresente) {
    }

    /**
     * Logique pure (testée) : null si {@code jar} est exactement le jar annoncé par {@code m} (taille, SHA-256) et un
     * LEQG complet de cette version (plugin.yml : name LEQG, version, main présente ; chaque fichier décompressé et sa
     * somme de contrôle vérifiée) ; sinon ce qui ne va pas, en français.
     */
    public static @Nullable String probleme(byte[] jar, Manifeste m) {
        if (jar.length != m.taille()) {
            return "taille différente de celle annoncée (" + jar.length + " octets au lieu de " + m.taille() + ")";
        }
        if (!sha256(jar).equals(m.sha256())) {
            return "empreinte SHA-256 différente de celle annoncée (fichier abîmé ou remplacé)";
        }
        Infos i = lire(jar);
        if (i == null) {
            return "ce n'est pas un jar lisible";
        }
        if (!"LEQG".equals(i.nom())) {
            return "ce n'est pas le plugin LEQG (name: " + i.nom() + ")";
        }
        if (!m.version().equals(i.version())) {
            return "le jar est la version " + i.version() + " au lieu de la " + m.version();
        }
        if (!CLASSE_PRINCIPALE.equals(i.main()) || !i.mainPresente()) {
            return "jar incomplet (classe principale absente)";
        }
        return null;
    }

    /** plugin.yml d'un jar complet (chaque fichier relu, sommes de contrôle comprises), null si illisible. */
    public static @Nullable Infos lire(byte[] jar) {
        String yml = null;
        Set<String> noms = new HashSet<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(jar))) {
            ZipEntry e;
            int n = 0;
            while ((e = z.getNextEntry()) != null) {
                if (++n > 20_000) {
                    return null;
                }
                noms.add(e.getName());
                byte[] b = z.readAllBytes();
                if (e.getName().equals("plugin.yml")) {
                    yml = new String(b, StandardCharsets.UTF_8);
                }
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        if (yml == null || noms.isEmpty()) {
            return null;
        }
        String main = champ(yml, "main");
        return new Infos(champ(yml, "name"), champ(yml, "version"), main,
                main != null && noms.contains(main.replace('.', '/') + ".class"));
    }

    static @Nullable String champ(String yml, String cle) {
        Matcher m = Pattern.compile("(?m)^" + cle + ":\\s*['\"]?([^'\"\\r\\n#]+?)['\"]?\\s*(#.*)?$").matcher(yml);
        return m.find() ? m.group(1).strip() : null;
    }

    public static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
