package fr.leqg.core.moderation;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * L'état de la maintenance, gardé sur le disque (plugins/LEQG/etat-maintenance.yml) pour qu'elle reste active après
 * un redémarrage ou un plantage : active ou non, début, fin prévue (0 = durée indéterminée), raison, auteur, et les
 * pseudos autorisés par {@code /maintenance autoriser}. Logique pure (testée), sans Bukkit en dehors du YAML.
 *
 * <p>Lu par la connexion (thread asynchrone de Paper) : les champs sont {@code volatile} et la liste est copiée à
 * l'écriture. Écrit sur le thread principal, en entier ou pas du tout.</p>
 */
public final class EtatMaintenance {

    static final String FICHIER = "etat-maintenance.yml";

    private final File fichier;
    private final Consumer<String> avert;

    private volatile boolean active;
    private volatile long debut;
    private volatile long fin;
    private volatile String raison = "";
    private volatile String par = "";
    private final List<String> autorises = new CopyOnWriteArrayList<>();

    public EtatMaintenance(File dossier, Consumer<String> avert) {
        this.fichier = new File(dossier, FICHIER);
        this.avert = avert;
    }

    /** Lit le fichier (absent : maintenance désactivée, personne d'autorisé en plus). */
    public void charger() {
        active = false;
        debut = 0;
        fin = 0;
        raison = "";
        par = "";
        autorises.clear();
        if (!fichier.isFile()) {
            return;
        }
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(Files.readString(fichier.toPath(), StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            // par prudence, une maintenance illisible reste ACTIVE (sans fin) : l'admin la lève avec /maintenance off
            avert.accept(FICHIER + " illisible (" + e.getClass().getSimpleName() + ") : par prudence la maintenance est"
                    + " considérée comme active, sans fin. Tape « maintenance off » pour la lever.");
            active = true;
            debut = System.currentTimeMillis();
            return;
        }
        active = y.getBoolean("active", false);
        debut = y.getLong("debut", 0);
        fin = Math.max(0, y.getLong("fin", 0));
        raison = y.getString("raison", "");
        par = y.getString("par", "");
        for (String s : y.getStringList("autorises")) {
            if (s != null && !s.isBlank() && !contient(autorises, s)) {
                autorises.add(s.strip());
            }
        }
    }

    /** Écrit l'état (en entier ou pas du tout). @return false si l'écriture a échoué (avertissement déjà donné) */
    public boolean ecrire() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("État de la maintenance LEQG, écrit par le plugin (/maintenance).",
                "Ne le modifie pas pendant que le serveur tourne : utilise /maintenance off."));
        y.set("active", active);
        y.set("debut", debut);
        y.set("fin", fin);
        y.set("raison", raison);
        y.set("par", par);
        y.set("autorises", new ArrayList<>(autorises));
        try {
            Journal.ecrireAtomique(fichier, y.saveToString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException | RuntimeException e) {
            avert.accept("Écriture de " + FICHIER + " impossible (" + e.getMessage() + ") : la maintenance ne survivra"
                    + " pas à un redémarrage");
            return false;
        }
    }

    /** Active (ou met à jour) la maintenance et l'écrit. {@code dureeSecondes} 0 = durée indéterminée. */
    public void activer(long maintenant, long dureeSecondes, String raisonTexte, String auteur) {
        if (!active) {
            debut = maintenant;
        }
        active = true;
        fin = dureeSecondes > 0 ? maintenant + Math.min(Temps.MAX_SECONDES, dureeSecondes) * 1000L : 0;
        raison = raisonTexte == null ? "" : raisonTexte.strip();
        par = auteur == null ? "" : auteur;
        ecrire();
    }

    /** Désactive la maintenance et l'écrit. @return false si elle ne l'était pas */
    public boolean desactiver() {
        if (!active) {
            return false;
        }
        active = false;
        fin = 0;
        ecrire();
        return true;
    }

    /** La fin prévue est passée. */
    public boolean expiree(long maintenant) {
        return active && fin > 0 && maintenant >= fin;
    }

    /** Ajoute un pseudo autorisé. @return false s'il l'était déjà */
    public boolean autoriser(String pseudo) {
        if (pseudo == null || pseudo.isBlank() || contient(autorises, pseudo)) {
            return false;
        }
        autorises.add(pseudo.strip());
        ecrire();
        return true;
    }

    /** Retire un pseudo autorisé. @return false s'il ne l'était pas */
    public boolean retirer(String pseudo) {
        boolean ok = autorises.removeIf(s -> s.equalsIgnoreCase(pseudo == null ? "" : pseudo.strip()));
        if (ok) {
            ecrire();
        }
        return ok;
    }

    /** Ce pseudo est dans {@code liste} (sans tenir compte des majuscules). */
    static boolean contient(List<String> liste, String pseudo) {
        String p = pseudo == null ? "" : pseudo.strip().toLowerCase(Locale.ROOT);
        for (String s : liste) {
            if (s.strip().toLowerCase(Locale.ROOT).equals(p)) {
                return true;
            }
        }
        return false;
    }

    public boolean active() {
        return active;
    }

    public long debut() {
        return debut;
    }

    /** Fin prévue (ms), 0 = indéterminée. */
    public long fin() {
        return fin;
    }

    public String raison() {
        return raison;
    }

    public String par() {
        return par;
    }

    public List<String> autorises() {
        return List.copyOf(autorises);
    }

    File fichier() {
        return fichier;
    }
}
