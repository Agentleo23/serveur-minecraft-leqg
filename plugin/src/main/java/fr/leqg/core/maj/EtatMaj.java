package fr.leqg.core.maj;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Ce que la mise à jour automatique retient d'un démarrage à l'autre ({@code plugins/LEQG/maj/etat.properties}) :
 * la dernière vérification, la dernière version vue, la mise à jour qui attend le redémarrage, les versions qui ont
 * échoué (jamais réinstallées toutes seules) ou que l'admin a refusées. Écrit d'un coup (fichier temporaire puis
 * remplacement) : un plantage au milieu laisse l'ancien fichier entier. Thread principal seulement (une copie est
 * passée à la vérification).
 */
public final class EtatMaj {

    /** La mise à jour posée dans plugins/update/ qui attend le redémarrage. */
    public record Attente(String de, String vers, String sha256, List<String> modules, long date, boolean retour) {
    }

    long verifieLe;
    String verifieResultat = "";
    long dernierSucces;
    int echecsReseau;
    @Nullable String vueVersion;
    String vueNotes = "";
    boolean vueAuto = true;
    @Nullable Attente attente;
    final Set<String> echouees = new LinkedHashSet<>();
    final Set<String> ecartees = new LinkedHashSet<>();
    @Nullable String precedente;
    /** Dernière version annoncée aux admins (pour ne pas répéter). */
    @Nullable String annoncee;
    /** Dernier retour en arrière : « 2.13.3 → 2.13.2 » (pour leqg diag). */
    String retourArriere = "";
    /** Version de LEQG au dernier démarrage (pour voir un retour en arrière fait à la main). */
    @Nullable String tourne;

    public long verifieLe() {
        return verifieLe;
    }

    public String verifieResultat() {
        return verifieResultat;
    }

    public @Nullable String vueVersion() {
        return vueVersion;
    }

    public @Nullable Attente attente() {
        return attente;
    }

    public Set<String> echouees() {
        return echouees;
    }

    public Set<String> ecartees() {
        return ecartees;
    }

    public @Nullable String precedente() {
        return precedente;
    }

    /** Lit le fichier ; un fichier absent ou illisible donne un état vide (rien ne casse). */
    public static EtatMaj lire(Path f) {
        EtatMaj e = new EtatMaj();
        if (!Files.isRegularFile(f)) {
            return e;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException | RuntimeException ex) {
            return e;
        }
        e.verifieLe = nombre(p.getProperty("verifie.le"));
        e.verifieResultat = p.getProperty("verifie.resultat", "");
        e.dernierSucces = nombre(p.getProperty("verifie.dernier-succes"));
        e.echecsReseau = (int) nombre(p.getProperty("verifie.echecs-reseau"));
        e.vueVersion = vide(p.getProperty("vue.version"));
        e.vueNotes = p.getProperty("vue.notes", "");
        e.vueAuto = !"false".equals(p.getProperty("vue.auto"));
        String vers = vide(p.getProperty("attente.vers"));
        if (vers != null) {
            e.attente = new Attente(p.getProperty("attente.de", ""), vers, p.getProperty("attente.sha256", ""),
                    liste(p.getProperty("attente.modules")), nombre(p.getProperty("attente.date")),
                    "true".equals(p.getProperty("attente.retour")));
        }
        e.echouees.addAll(liste(p.getProperty("echouees")));
        e.ecartees.addAll(liste(p.getProperty("ecartees")));
        e.precedente = vide(p.getProperty("precedente.version"));
        e.annoncee = vide(p.getProperty("annoncee"));
        e.retourArriere = p.getProperty("retour-arriere", "");
        e.tourne = vide(p.getProperty("tourne.version"));
        return e;
    }

    /** Écrit le fichier d'un coup. @return false si l'écriture a échoué */
    public boolean ecrire(Path f) {
        Properties p = new Properties();
        p.setProperty("verifie.le", String.valueOf(verifieLe));
        p.setProperty("verifie.resultat", verifieResultat);
        p.setProperty("verifie.dernier-succes", String.valueOf(dernierSucces));
        p.setProperty("verifie.echecs-reseau", String.valueOf(echecsReseau));
        p.setProperty("vue.version", vueVersion == null ? "" : vueVersion);
        p.setProperty("vue.notes", vueNotes);
        p.setProperty("vue.auto", String.valueOf(vueAuto));
        if (attente != null) {
            p.setProperty("attente.de", attente.de());
            p.setProperty("attente.vers", attente.vers());
            p.setProperty("attente.sha256", attente.sha256());
            p.setProperty("attente.modules", String.join(",", attente.modules()));
            p.setProperty("attente.date", String.valueOf(attente.date()));
            p.setProperty("attente.retour", String.valueOf(attente.retour()));
        }
        p.setProperty("echouees", String.join(",", echouees));
        p.setProperty("ecartees", String.join(",", ecartees));
        p.setProperty("precedente.version", precedente == null ? "" : precedente);
        p.setProperty("annoncee", annoncee == null ? "" : annoncee);
        p.setProperty("retour-arriere", retourArriere);
        p.setProperty("tourne.version", tourne == null ? "" : tourne);
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                p.store(w, "LEQG : mise à jour automatique (écrit par le plugin, ne pas modifier)");
            }
            deplacer(tmp, f);
            return true;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    /** Remplace {@code cible} par {@code source} d'un coup (déplacement atomique si le système le permet). */
    static void deplacer(Path source, Path cible) throws IOException {
        try {
            Files.move(source, cible, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, cible, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static long nombre(@Nullable String s) {
        try {
            return s == null ? 0 : Long.parseLong(s.strip());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static @Nullable String vide(@Nullable String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static List<String> liste(@Nullable String s) {
        if (s == null || s.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        Arrays.stream(s.split(",")).map(String::strip).filter(x -> !x.isEmpty()).forEach(out::add);
        return out;
    }
}
