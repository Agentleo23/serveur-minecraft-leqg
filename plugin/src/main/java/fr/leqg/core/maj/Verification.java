package fr.leqg.core.maj;

import fr.leqg.core.JarEnMemoire;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Une vérification complète, hors du thread principal : lire le manifeste, comparer les versions, télécharger le jar,
 * le vérifier (taille, SHA-256, plugin.yml), garder une copie du jar en place dans {@code maj/precedente/}, puis poser
 * le nouveau d'un coup dans {@code plugins/update/<nom du jar en place>} (Paper le met en place au redémarrage
 * suivant). Ne touche à rien d'autre ; ne lève jamais d'exception.
 *
 * @param url             adresse du manifeste
 * @param versionEnPlace  version de LEQG qui tourne
 * @param jarEnPlace      plugins/LEQG.jar (le fichier d'où LEQG a démarré)
 * @param dossierUpdate   plugins/update/
 * @param dossierMaj      plugins/LEQG/maj/
 * @param shaEnAttente    SHA-256 de la mise à jour déjà posée par nous (null si aucune)
 * @param echouees        versions qui n'ont pas démarré (jamais réinstallées toutes seules)
 * @param ecartees        versions refusées par l'admin (leqg maj annuler)
 * @param forcer          leqg maj installer : passe outre « auto: false », les échecs et les refus
 * @param jarIntact       le jar en place est bien celui qui tourne (pas un autre posé à la main)
 * @param telecharger     false = mise à jour automatique coupée (maj.auto: false) : on regarde seulement, rien n'est
 *                        téléchargé (sauf {@code forcer})
 */
public record Verification(String url, String versionEnPlace, File jarEnPlace, File dossierUpdate, File dossierMaj,
                           @Nullable String shaEnAttente, Set<String> echouees, Set<String> ecartees, boolean forcer,
                           Predicate<File> jarIntact, boolean telecharger) {

    static final Duration DELAI_MANIFESTE = Duration.ofSeconds(30);
    static final Duration DELAI_JAR = Duration.ofMinutes(3);
    public static final String PRECEDENTE = "precedente";

    public enum Type {
        /** La version en place est la dernière (ou plus récente). */
        A_JOUR,
        /** Pas de manifeste publié (404) : rien d'alarmant. */
        ABSENT,
        /** Réseau coupé, site injoignable : on réessaiera. */
        RESEAU,
        /** Manifeste abîmé, adresse refusée… */
        ERREUR,
        /** La nouvelle version demande une étape à la main : on prévient seulement. */
        MANUELLE,
        /** Mise à jour automatique coupée : une nouvelle version existe, rien n'est téléchargé. */
        DISPONIBLE,
        /** Version déjà échouée ou refusée par l'admin. */
        IGNOREE,
        /** Cette version est déjà posée et attend le redémarrage. */
        DEJA_PRETE,
        /** Un LEQG.jar posé à la main attend déjà : on n'y touche pas. */
        BLOQUEE,
        /** Le jar téléchargé n'est pas celui annoncé : refusé, rien n'est posé. */
        REFUSEE,
        /** Nouvelle version téléchargée, vérifiée et posée dans plugins/update/. */
        TELECHARGEE
    }

    public record Resultat(Type type, @Nullable Manifeste manifeste, String message, @Nullable String sha256) {
        static Resultat de(Type t, @Nullable Manifeste m, String message) {
            return new Resultat(t, m, message, null);
        }
    }

    /** Nom d'un autre fichier .jar de {@code dossier} dont le plugin.yml dit « name: LEQG » (null si aucun). */
    static @Nullable String autreLeqgDansUpdate(File dossier, File cible) {
        File[] fichiers = dossier.listFiles();
        if (fichiers == null) {
            return null;
        }
        for (File f : fichiers) {
            if (!f.isFile() || f.getName().equals(cible.getName())) {
                continue;
            }
            try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
                java.util.zip.ZipEntry e = z.getEntry("plugin.yml");
                if (e == null || e.getSize() > 1_000_000) {
                    continue;
                }
                try (java.io.InputStream in = z.getInputStream(e)) {
                    if ("LEQG".equals(JarLeqg.champ(new String(in.readAllBytes(), StandardCharsets.UTF_8), "name"))) {
                        return f.getName();
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // pas un jar lisible : Paper l'ignorera aussi
            }
        }
        return null;
    }

    public Resultat executer() {
        try {
            return executerSansFilet();
        } catch (Throwable t) {
            return Resultat.de(Type.ERREUR, null, "erreur inattendue (" + t.getClass().getSimpleName() + ")");
        }
    }

    private Resultat executerSansFilet() throws IOException {
        URI origine;
        try {
            origine = URI.create(url);
        } catch (RuntimeException e) {
            return Resultat.de(Type.ERREUR, null, "adresse du manifeste invalide");
        }
        Telechargeur t = new Telechargeur(versionEnPlace);
        Telechargeur.Reponse rm = t.lire(origine, origine, Manifeste.MANIFESTE_MAX, DELAI_MANIFESTE);
        if (!rm.reussie()) {
            Type ty = switch (rm.echec()) {
                case ABSENT -> Type.ABSENT;
                case RESEAU -> Type.RESEAU;
                case null, default -> Type.ERREUR;
            };
            return Resultat.de(ty, null, rm.raison());
        }
        Manifeste.Lecture lu = Manifeste.lire(new String(rm.contenu(), StandardCharsets.UTF_8));
        Manifeste m = lu.manifeste();
        if (m == null) {
            return Resultat.de(Type.ERREUR, null, lu.erreur());
        }
        if (JarEnMemoire.comparerVersions(m.version(), versionEnPlace) <= 0) {
            return Resultat.de(Type.A_JOUR, m, "la " + versionEnPlace + " est la dernière version");
        }
        if (!telecharger && !forcer) {
            return Resultat.de(Type.DISPONIBLE, m, "la " + m.version() + " est sortie (mise à jour automatique coupée : rien"
                    + " n'est téléchargé)");
        }
        if (!m.auto() && !forcer) {
            return Resultat.de(Type.MANUELLE, m, "la " + m.version() + " demande une étape à la main");
        }
        if (!forcer && echouees.contains(m.version())) {
            return Resultat.de(Type.IGNOREE, m, "la " + m.version() + " a mal démarré (ou a été retirée) : elle n'est plus"
                    + " installée toute seule");
        }
        if (!forcer && ecartees.contains(m.version())) {
            return Resultat.de(Type.IGNOREE, m, "la " + m.version() + " a été refusée (leqg maj annuler)");
        }
        File cible = new File(dossierUpdate, jarEnPlace.getName());
        if (cible.isFile()) {
            String sha = JarLeqg.sha256(Files.readAllBytes(cible.toPath()));
            if (sha.equals(m.sha256()) && sha.equals(shaEnAttente)) {
                return new Resultat(Type.DEJA_PRETE, m, "la " + m.version() + " attend déjà le redémarrage", sha);
            }
            if (!sha.equals(shaEnAttente)) {
                return Resultat.de(Type.BLOQUEE, m, "un autre LEQG.jar est déjà posé dans plugins/update/ : on n'y touche"
                        + " pas");
            }
        }
        String autre = autreLeqgDansUpdate(dossierUpdate, cible);
        if (autre != null) {
            // Paper met en place le premier LEQG qu'il trouve dans plugins/update/, quel que soit son nom
            return Resultat.de(Type.BLOQUEE, m, "un autre LEQG est déjà posé dans plugins/update/ (" + autre + ") : on n'y"
                    + " touche pas");
        }
        if (!jarIntact.test(jarEnPlace)) {
            return Resultat.de(Type.BLOQUEE, m, "plugins/LEQG.jar a été remplacé à la main et attend le redémarrage : on"
                    + " n'y touche pas");
        }
        URI adresseJar;
        try {
            adresseJar = (rm.adresse() == null ? origine : rm.adresse()).resolve(m.url()); // relative au manifeste
        } catch (RuntimeException e) {
            return Resultat.de(Type.ERREUR, m, "adresse du jar invalide dans le manifeste");
        }
        Telechargeur.Reponse rj = t.lire(origine, adresseJar, m.taille(), DELAI_JAR);
        if (!rj.reussie()) {
            return Resultat.de(rj.echec() == Telechargeur.Echec.RESEAU ? Type.RESEAU : Type.ERREUR, m,
                    "jar de la " + m.version() + " : " + rj.raison());
        }
        byte[] jar = rj.contenu();
        String probleme = JarLeqg.probleme(jar, m);
        if (probleme != null) {
            return Resultat.de(Type.REFUSEE, m, "jar de la " + m.version() + " refusé : " + probleme);
        }
        // l'ancienne version d'abord (pour revenir en arrière), puis la nouvelle d'un coup dans plugins/update/
        Path prec = dossierMaj.toPath().resolve(PRECEDENTE);
        Files.createDirectories(prec);
        Path tmpPrec = prec.resolve("LEQG.jar.tmp");
        try {
            Files.copy(jarEnPlace.toPath(), tmpPrec, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            EtatMaj.deplacer(tmpPrec, prec.resolve("LEQG.jar"));
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(tmpPrec);
            return Resultat.de(Type.ERREUR, m, "impossible de garder la version en place dans plugins/LEQG/maj/precedente/"
                    + " (disque plein ?) : rien n'est installé");
        }
        Files.writeString(prec.resolve("version.txt"), versionEnPlace + "\n", StandardCharsets.UTF_8);
        Files.createDirectories(dossierUpdate.toPath());
        Path tmp = dossierMaj.toPath().resolve("telechargement.tmp");
        try {
            Files.write(tmp, jar);
            EtatMaj.deplacer(tmp, cible.toPath());
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(tmp); // disque plein : ne pas laisser un morceau de jar
            return Resultat.de(Type.ERREUR, m, "impossible de poser le jar dans plugins/update/ (disque plein ?) : "
                    + e.getClass().getSimpleName());
        }
        String relu = JarLeqg.sha256(Files.readAllBytes(cible.toPath()));
        if (!relu.equals(m.sha256())) {
            Files.deleteIfExists(cible.toPath());
            return Resultat.de(Type.ERREUR, m, "le jar posé dans plugins/update/ ne se relit pas : retiré");
        }
        return new Resultat(Type.TELECHARGEE, m, "la " + m.version() + " est téléchargée, vérifiée et posée dans"
                + " plugins/update/", relu);
    }
}
