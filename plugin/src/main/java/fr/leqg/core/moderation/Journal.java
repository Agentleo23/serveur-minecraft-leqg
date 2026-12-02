package fr.leqg.core.moderation;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Le journal des sanctions (plugins/LEQG/sanctions.yml) : qui, quand, par qui, pourquoi, jusqu'à quand. Les bans
 * eux-mêmes sont dans la liste de bans de Minecraft (banned-players.json), qui tient même sans LEQG ; ce journal sert
 * à l'historique ({@code /sanctions}), aux avertissements (comptés, retirables, montrés à la prochaine connexion d'un
 * joueur averti hors ligne) et aux seuils automatiques.
 *
 * <p>Écrit en entier à chaque changement (fichier temporaire puis renommage : jamais à moitié écrit). Un fichier
 * illisible est mis de côté (sanctions.yml.illisible-…) et le journal repart vide, avec un avertissement : les bans de
 * Minecraft, eux, ne sont pas touchés. Thread principal uniquement.</p>
 */
public final class Journal {

    /** Les types de sanctions notées. */
    public enum Type {
        AVERTISSEMENT("avertissement", "Avertissement"),
        EXPULSION("expulsion", "Expulsion"),
        BAN("ban", "Ban"),
        DEBAN("deban", "Ban levé"),
        MUTE("mute", "Mute"),
        DEMUTE("demute", "Mute levé");

        private final String cle;
        private final String nom;

        Type(String cle, String nom) {
            this.cle = cle;
            this.nom = nom;
        }

        public String cle() {
            return cle;
        }

        public String nom() {
            return nom;
        }

        static Type de(String cle) {
            for (Type t : values()) {
                if (t.cle.equals(cle)) {
                    return t;
                }
            }
            return null;
        }
    }

    /**
     * Une sanction. {@code fin} : fin d'un ban ou d'un mute (ms), 0 = définitif / sans objet. {@code retire} : un
     * avertissement retiré par un admin (gardé dans l'historique, plus compté). {@code vu} : l'avertissement a été
     * montré au joueur.
     */
    public record Sanction(Type type, long date, String par, String raison, long fin, boolean retire, boolean vu) {
        Sanction retiree() {
            return new Sanction(type, date, par, raison, fin, true, vu);
        }

        Sanction vue() {
            return new Sanction(type, date, par, raison, fin, retire, true);
        }
    }

    private final File fichier;
    private final Consumer<String> avert;
    private final Map<UUID, String> pseudos = new LinkedHashMap<>();
    private final Map<UUID, List<Sanction>> sanctions = new LinkedHashMap<>();
    private String probleme;

    public Journal(File fichier, Consumer<String> avert) {
        this.fichier = fichier;
        this.avert = avert;
    }

    /** Lit le fichier (absent = journal vide). */
    public void charger() {
        pseudos.clear();
        sanctions.clear();
        probleme = null;
        if (!fichier.isFile()) {
            return;
        }
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(Files.readString(fichier.toPath(), StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            File copie = new File(fichier.getParentFile(), fichier.getName() + ".illisible-" + System.currentTimeMillis());
            try {
                Files.copy(fichier.toPath(), copie.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // tant pis pour la copie : le message le dit quand même
            }
            probleme = fichier.getName() + " illisible (" + e.getClass().getSimpleName() + ") : copie gardée dans "
                    + copie.getName() + ", journal des sanctions reparti de zéro (les bans de Minecraft sont intacts)";
            avert.accept(probleme);
            return;
        }
        ConfigurationSection joueurs = y.getConfigurationSection("joueurs");
        if (joueurs == null) {
            return;
        }
        for (String cle : joueurs.getKeys(false)) {
            UUID id;
            try {
                id = UUID.fromString(cle);
            } catch (IllegalArgumentException e) {
                continue;
            }
            ConfigurationSection j = joueurs.getConfigurationSection(cle);
            if (j == null) {
                continue;
            }
            pseudos.put(id, j.getString("pseudo", "?"));
            List<Sanction> liste = new ArrayList<>();
            for (Map<?, ?> m : j.getMapList("sanctions")) {
                Type t = Type.de(String.valueOf(m.get("type")));
                if (t == null) {
                    continue;
                }
                liste.add(new Sanction(t, nombre(m.get("date")), texte(m.get("par")), texte(m.get("raison")),
                        nombre(m.get("fin")), Boolean.TRUE.equals(m.get("retire")), !Boolean.FALSE.equals(m.get("vu"))));
            }
            sanctions.put(id, liste);
        }
    }

    private static long nombre(Object o) {
        return o instanceof Number n ? n.longValue() : 0;
    }

    private static String texte(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    /** Problème au dernier chargement (pour leqg diag), null si aucun. */
    public String probleme() {
        return probleme;
    }

    /** Note une sanction et écrit le fichier. */
    public Sanction noter(UUID id, String pseudo, Type type, String par, String raison, long fin, boolean vu) {
        Sanction s = new Sanction(type, System.currentTimeMillis(), par == null ? "" : par,
                raison == null ? "" : raison.strip(), fin, false, vu);
        if (pseudo != null && !pseudo.isBlank()) {
            pseudos.put(id, pseudo);
        } else {
            pseudos.putIfAbsent(id, "?");
        }
        sanctions.computeIfAbsent(id, k -> new ArrayList<>()).add(s);
        ecrire();
        // pour le salon de modération de l'équipe sur Discord (jamais le salon public des logs)
        fr.leqg.core.event.EvenementsServeur.signaler("sanction", "sanction", type.cle(), "joueur", pseudos.get(id),
                "uuid", id.toString(), "par", s.par(), "raison", s.raison(), "fin", fin > 0 ? fin : null);
        return s;
    }

    /** Toutes les sanctions d'un joueur, de la plus ancienne à la plus récente. */
    public List<Sanction> de(UUID id) {
        return List.copyOf(sanctions.getOrDefault(id, List.of()));
    }

    /** Le dernier pseudo connu d'un joueur sanctionné (null s'il n'a jamais été sanctionné). */
    public String pseudo(UUID id) {
        return pseudos.get(id);
    }

    /** Le joueur sanctionné qui porte ce pseudo (sans tenir compte des majuscules), null sinon. */
    public UUID parPseudo(String pseudo) {
        for (Map.Entry<UUID, String> e : pseudos.entrySet()) {
            if (e.getValue().equalsIgnoreCase(pseudo)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** Les avertissements encore valables (non retirés). */
    public List<Sanction> avertissements(UUID id) {
        return compter(de(id));
    }

    static List<Sanction> compter(List<Sanction> toutes) {
        List<Sanction> out = new ArrayList<>();
        for (Sanction s : toutes) {
            if (s.type() == Type.AVERTISSEMENT && !s.retire()) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * Retire le dernier avertissement valable (ou tous) d'un joueur. @return le nombre d'avertissements retirés
     */
    public int retirerAvertissements(UUID id, boolean tous) {
        List<Sanction> l = sanctions.get(id);
        if (l == null) {
            return 0;
        }
        int n = 0;
        for (int i = l.size() - 1; i >= 0; i--) {
            Sanction s = l.get(i);
            if (s.type() == Type.AVERTISSEMENT && !s.retire()) {
                l.set(i, s.retiree());
                n++;
                if (!tous) {
                    break;
                }
            }
        }
        if (n > 0) {
            ecrire();
        }
        return n;
    }

    /** Les avertissements pas encore montrés au joueur (averti hors ligne), marqués vus. */
    public List<Sanction> aMontrer(UUID id) {
        List<Sanction> l = sanctions.get(id);
        if (l == null) {
            return List.of();
        }
        List<Sanction> out = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) {
            Sanction s = l.get(i);
            if (s.type() == Type.AVERTISSEMENT && !s.vu()) {
                out.add(s);
                l.set(i, s.vue());
            }
        }
        if (!out.isEmpty()) {
            ecrire();
        }
        return out;
    }

    /** Nombre de joueurs dans le journal (diagnostic). */
    public int joueurs() {
        return sanctions.size();
    }

    /** Écrit tout le journal (en entier ou pas du tout). */
    void ecrire() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Journal des sanctions LEQG (/sanctions <joueur>). Écrit par le plugin :"
                + " ne le modifie pas pendant que le serveur tourne."));
        for (Map.Entry<UUID, List<Sanction>> e : sanctions.entrySet()) {
            String base = "joueurs." + e.getKey();
            y.set(base + ".pseudo", pseudos.getOrDefault(e.getKey(), "?"));
            List<Map<String, Object>> liste = new ArrayList<>();
            for (Sanction s : e.getValue()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("type", s.type().cle());
                m.put("date", s.date());
                m.put("par", s.par());
                if (!s.raison().isEmpty()) {
                    m.put("raison", s.raison());
                }
                if (s.fin() > 0) {
                    m.put("fin", s.fin());
                }
                if (s.retire()) {
                    m.put("retire", true);
                }
                if (!s.vu()) {
                    m.put("vu", false);
                }
                liste.add(m);
            }
            y.set(base + ".sanctions", liste);
        }
        try {
            ecrireAtomique(fichier, y.saveToString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException ex) {
            avert.accept("Écriture de " + fichier.getName() + " impossible (" + ex.getMessage() + ")");
        }
    }

    /** Écrit un fichier en entier ou pas du tout (fichier temporaire puis renommage). */
    static void ecrireAtomique(File cible, byte[] data) throws IOException {
        Files.createDirectories(cible.getAbsoluteFile().getParentFile().toPath());
        File tmp = new File(cible.getAbsoluteFile().getParentFile(), cible.getName() + ".tmp");
        try {
            Files.write(tmp.toPath(), data, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE, StandardOpenOption.SYNC);
            try {
                Files.move(tmp.toPath(), cible.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), cible.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp.toPath());
        }
    }

    /** « Ban (3 jours) » etc. : une ligne d'historique (pour /sanctions). */
    static String ligne(Sanction s) {
        StringBuilder b = new StringBuilder(Temps.dateCourte(s.date())).append(" — ").append(s.type().nom());
        if (s.type() == Type.BAN || s.type() == Type.MUTE) {
            b.append(s.fin() > 0 ? " (" + Temps.enLettres(Math.max(1, Math.round((s.fin() - s.date()) / 1000.0))) + ")"
                    : s.type() == Type.BAN ? " (définitif)" : " (jusqu'à nouvel ordre)");
        }
        if (!s.par().isEmpty()) {
            b.append(" par ").append(s.par());
        }
        if (!s.raison().isEmpty()) {
            b.append(" : ").append(s.raison());
        }
        if (s.retire()) {
            b.append(" [retiré]");
        } else if (s.type() == Type.AVERTISSEMENT && !s.vu()) {
            b.append(" [pas encore vu]");
        }
        return b.toString();
    }
}
