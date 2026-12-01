package fr.leqg.core;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Mise à jour « à chaud » de LEQG : l'admin peut remplacer {@code plugins/LEQG.jar} pendant que le serveur tourne,
 * puis lancer {@code leqg redemarrer 15m mise à jour} ; la nouvelle version démarre au redémarrage suivant.
 *
 * <p>Java lit les classes d'un plugin dans son jar <b>au moment où elles servent pour la première fois</b> (et Paper
 * garde le jar ouvert). Si le fichier est remplacé entre-temps, une classe encore jamais utilisée (par exemple celle
 * qui ne sert qu'à l'arrêt) se lit dans le nouveau fichier, au mauvais endroit : {@code NoClassDefFoundError}, même
 * dans Simple Voice Chat qui appelle LEQG. Une panne vue en vrai : un panneau qui écrase le fichier sur place (même
 * fichier, contenu réécrit) casse les commandes, l'arrêt et le retour des joueurs des mini-jeux.</p>
 *
 * <p>Au démarrage, {@link #charger} lit donc <b>tout</b> le jar une fois pour toutes : chaque classe est chargée
 * (sans être initialisée : aucun code du plugin ne s'exécute), et chaque autre fichier (modèles des réglages, sons)
 * est gardé en mémoire ({@link #ressource}). Ensuite, plus rien ne relit le jar : on peut le remplacer à tout
 * moment.</p>
 *
 * <p>{@link #surDisque} relit le jar posé sur le disque (sans jamais le garder ouvert) pour dire à l'admin qu'une
 * nouvelle version attend le prochain redémarrage ({@code leqg diag}, connexion d'un admin).</p>
 */
public final class JarEnMemoire {

    /** Fichiers du jar (hors classes), par nom (« config.yml », « sons/clic-debut.wav »). Vide avant {@link #charger}. */
    private static volatile Map<String, byte[]> ressources = Map.of();
    private static volatile @Nullable Bilan bilan;
    /** Empreinte SHA-256 du jar chargé (null si inconnue). */
    private static volatile @Nullable String empreinte;
    /** Dernière lecture du jar sur le disque, gardée tant que sa taille et sa date ne changent pas. */
    private static volatile @Nullable Lecture derniere;

    private JarEnMemoire() {
    }

    /**
     * Ce que le démarrage a lu : classes chargées, fichiers gardés en mémoire (et leur poids), durée, et les classes
     * qui n'ont pas pu être chargées (une dépendance facultative absente, par exemple : elles ne serviront pas).
     */
    public record Bilan(int classes, int fichiers, long octets, long millis, List<String> problemes) {

        /** Ligne de la console : « LEQG en mémoire : 480 classes et 14 fichiers (0,9 Mo) lus en 310 ms ... ». */
        public String ligne() {
            String base = "LEQG en mémoire : " + TextUtil.count(classes, "classe", "classes") + " et "
                    + TextUtil.count(fichiers, "fichier", "fichiers") + " ("
                    + String.format(java.util.Locale.FRANCE, "%.1f", octets / (1024.0 * 1024.0)) + " Mo) lus en "
                    + millis + " ms : LEQG.jar peut être remplacé serveur allumé (la nouvelle version démarrera au"
                    + " prochain redémarrage).";
            return problemes.isEmpty() ? base : base + " " + TextUtil.count(problemes.size(), "classe non chargée",
                    "classes non chargées") + " (dépendance facultative absente ?) : "
                    + String.join(", ", problemes.subList(0, Math.min(5, problemes.size())))
                    + (problemes.size() > 5 ? "…" : "") + ".";
        }
    }

    /**
     * Charge toutes les classes du jar {@code jar} avec {@code loader} (sans les initialiser) et garde en mémoire tous
     * les autres fichiers. Ne lève jamais d'exception : au pire, le bilan le dit et les lectures retombent sur le jar.
     */
    public static Bilan charger(File jar, ClassLoader loader) {
        long debut = System.nanoTime();
        int classes = 0;
        long octets = 0;
        List<String> problemes = new ArrayList<>();
        Map<String, byte[]> lus = new ConcurrentHashMap<>();
        try (JarFile f = new JarFile(jar, false)) {
            List<String> aCharger = new ArrayList<>();
            Enumeration<JarEntry> entrees = f.entries();
            while (entrees.hasMoreElements()) {
                JarEntry e = entrees.nextElement();
                String nom = e.getName();
                if (e.isDirectory()) {
                    continue;
                }
                String classe = nomDeClasse(nom);
                if (classe != null) {
                    aCharger.add(classe);
                } else if (!nom.startsWith("META-INF/")) {
                    try (InputStream in = f.getInputStream(e)) {
                        byte[] b = in.readAllBytes();
                        lus.put(nom, b);
                        octets += b.length;
                    }
                }
            }
            for (String c : aCharger) {
                try {
                    Class.forName(c, false, loader);
                    classes++;
                } catch (Throwable t) { // NoClassDefFoundError (dépendance absente), LinkageError...
                    problemes.add(c.substring(c.lastIndexOf('.') + 1));
                }
            }
        } catch (IOException | RuntimeException e) {
            problemes.add("jar illisible (" + e + ")");
        }
        ressources = Map.copyOf(lus);
        try {
            empreinte = sha256(Files.readAllBytes(jar.toPath()));
        } catch (IOException | RuntimeException e) {
            empreinte = null;
        }
        Bilan b = new Bilan(classes, lus.size(), octets, (System.nanoTime() - debut) / 1_000_000L, List.copyOf(problemes));
        bilan = b;
        return b;
    }

    /** « fr/leqg/Truc$1.class » → « fr.leqg.Truc$1 » ; null pour ce qui n'est pas une classe à charger. */
    static @Nullable String nomDeClasse(String entree) {
        if (!entree.endsWith(".class") || entree.startsWith("META-INF/") || entree.endsWith("module-info.class")
                || entree.endsWith("package-info.class")) {
            return null;
        }
        return entree.substring(0, entree.length() - ".class".length()).replace('/', '.');
    }

    /** Un fichier du jar lu au démarrage (copie), null s'il n'a pas été lu (pas encore chargé, ou absent du jar). */
    public static byte @Nullable [] ressource(String nom) {
        byte[] b = ressources.get(nom);
        return b == null ? null : b.clone();
    }

    /** Le jar a été lu au démarrage (sinon les lectures retombent sur le jar, comme avant). */
    public static boolean charge() {
        return !ressources.isEmpty();
    }

    /** Bilan du démarrage (null avant). */
    public static @Nullable Bilan bilan() {
        return bilan;
    }

    // ── le jar posé sur le disque (nouvelle version qui attend le redémarrage) ──

    /** État du jar sur le disque par rapport à celui qui tourne. */
    public enum Etat {
        /** Le même jar que celui chargé (ou on ne sait pas comparer). */
        PAREIL,
        /** Un autre jar est posé, sa version se lit. */
        NOUVEAU,
        /** Un autre fichier est là mais ne se lit pas (copie en cours, fichier abîmé). */
        ILLISIBLE,
        /** Plus de fichier à cet endroit. */
        ABSENT
    }

    /** Ce qui est posé sur le disque : état et version lue dans son plugin.yml (null si illisible). */
    public record SurDisque(Etat etat, @Nullable String version) {
    }

    private record Lecture(long taille, long date, Object cle, SurDisque resultat) {
    }

    /**
     * Le jar posé à la place de celui qui tourne : relu seulement si sa taille ou sa date a changé depuis la dernière
     * fois (le fichier entier est lu en mémoire puis refermé : jamais gardé ouvert, ni verrouillé). Ne lève jamais
     * d'exception.
     */
    public static SurDisque surDisque(File jar) {
        try {
            if (!jar.isFile()) {
                return new SurDisque(Etat.ABSENT, null);
            }
            BasicFileAttributes a = Files.readAttributes(jar.toPath(), BasicFileAttributes.class);
            Object cle = a.fileKey() == null ? "" : a.fileKey();
            Lecture l = derniere;
            if (l != null && l.taille == a.size() && l.date == a.lastModifiedTime().toMillis() && l.cle.equals(cle)) {
                return l.resultat;
            }
            byte[] contenu = Files.readAllBytes(jar.toPath());
            SurDisque r = comparer(contenu, empreinte);
            derniere = new Lecture(a.size(), a.lastModifiedTime().toMillis(), cle, r);
            return r;
        } catch (IOException | RuntimeException e) {
            return new SurDisque(Etat.ILLISIBLE, null);
        }
    }

    /** Logique pure (testée) : le contenu d'un jar sur le disque comparé à l'empreinte du jar chargé. */
    static SurDisque comparer(byte[] contenu, @Nullable String empreinteChargee) {
        if (empreinteChargee == null || empreinteChargee.equals(sha256(contenu))) {
            return new SurDisque(Etat.PAREIL, null);
        }
        String v = versionDans(contenu);
        return v == null ? new SurDisque(Etat.ILLISIBLE, null) : new SurDisque(Etat.NOUVEAU, v);
    }

    private static final Pattern VERSION = Pattern.compile("(?m)^version:\\s*['\"]?([^'\"\\r\\n#]+?)['\"]?\\s*(#.*)?$");

    /**
     * Version écrite dans le plugin.yml d'un jar complet ; null si le jar est incomplet (pas de fin de zip : copie en
     * cours), abîmé ou sans version.
     */
    static @Nullable String versionDans(byte[] jar) {
        if (!finDeZip(jar)) {
            return null;
        }
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(jar))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (e.getName().equals("plugin.yml")) {
                    String texte = new String(z.readAllBytes(), StandardCharsets.UTF_8);
                    Matcher m = VERSION.matcher(texte);
                    return m.find() ? m.group(1).strip() : null;
                }
            }
            return null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Le zip se termine par son répertoire central (signature PK\5\6 dans les 64 Ko de la fin). */
    static boolean finDeZip(byte[] b) {
        int min = Math.max(0, b.length - 22 - 65535);
        for (int i = b.length - 22; i >= min; i--) {
            if (b[i] == 0x50 && b[i + 1] == 0x4b && b[i + 2] == 0x05 && b[i + 3] == 0x06) {
                return true;
            }
        }
        return false;
    }

    /** Ligne ℹ de {@code leqg diag} (et message aux admins), null s'il n'y a rien à dire. */
    public static @Nullable String ligneDiag(SurDisque d, String versionChargee) {
        return switch (d.etat()) {
            case PAREIL -> null;
            case NOUVEAU -> d.version().equals(versionChargee)
                    ? "Un autre LEQG.jar de la même version (" + d.version() + ") est posé : il sera actif au prochain"
                    + " redémarrage — leqg redemarrer 15m mise à jour"
                    : "Nouvelle version de LEQG posée (" + d.version() + ") : elle sera active au prochain redémarrage"
                    + " — leqg redemarrer 15m mise à jour";
            case ILLISIBLE -> "LEQG.jar a été remplacé mais ne se lit pas encore (copie en cours ?) : refais leqg diag"
                    + " dans un instant ; s'il reste illisible, pose-le à nouveau avant de redémarrer.";
            case ABSENT -> "LEQG.jar n'est plus dans plugins/ : remets-le avant de redémarrer, sinon LEQG ne"
                    + " démarrera pas.";
        };
    }

    static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Pour les tests : comme avant le démarrage. */
    static void oublier() {
        ressources = Map.of();
        bilan = null;
        empreinte = null;
        derniere = null;
    }

    /** Pour les tests : l'empreinte du jar « chargé ». */
    static void empreinteChargee(@Nullable String sha) {
        empreinte = sha;
        derniere = null;
    }
}
