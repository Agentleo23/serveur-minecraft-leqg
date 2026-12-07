package fr.leqg.core.patchnotes;

import fr.leqg.core.JarEnMemoire;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Les notes de mise à jour (« patch notes ») : lecture de {@code patchnotes.yml} (ressource du plugin) et choix des
 * versions à annoncer ou à montrer. Logique pure, sans Bukkit en marche (testée).
 *
 * <p>Règles : au plus {@link #MAX} versions à la fois (les plus récentes) ; seules les versions jusqu'à la version en
 * place comptent (une entrée plus récente, écrite d'avance, est ignorée).</p>
 */
public final class PatchNotes {

    /** Au plus autant de versions annoncées ou montrées d'un coup. */
    public static final int MAX = 3;

    /** Les notes d'une version. Les listes ne sont jamais null (vides si rien). */
    public record Notes(String version, String date, String titre, List<String> nouveautes, List<String> corrections,
                        List<String> autres) {
        public Notes {
            nouveautes = List.copyOf(nouveautes);
            corrections = List.copyOf(corrections);
            autres = List.copyOf(autres);
        }

        /** Rien à dire ? (aucune ligne dans les trois listes) */
        public boolean vide() {
            return nouveautes.isEmpty() && corrections.isEmpty() && autres.isEmpty();
        }
    }

    private PatchNotes() {
    }

    /** Ordre des versions (« 2.13.10 » après « 2.13.9 »). */
    public static int comparer(String a, String b) {
        return JarEnMemoire.comparerVersions(a, b);
    }

    /**
     * Lit le texte de {@code patchnotes.yml}. Les entrées sans version ou sans titre sont ignorées (avec un mot dans
     * {@code problemes}) ; le résultat est trié de la plus récente à la plus ancienne.
     */
    public static List<Notes> lire(String yaml, List<String> problemes) {
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(yaml);
        } catch (InvalidConfigurationException e) {
            problemes.add("patchnotes.yml illisible : " + e.getMessage());
            return List.of();
        }
        List<Notes> l = new ArrayList<>();
        java.util.Set<String> vues = new java.util.HashSet<>();
        int i = 0;
        for (Map<?, ?> m : y.getMapList("versions")) {
            i++;
            String version = texte(m.get("version"));
            String titre = texte(m.get("titre"));
            if (version.isEmpty() || titre.isEmpty()) {
                problemes.add("patchnotes.yml : entrée n° " + i + " sans version ou sans titre");
                continue;
            }
            if (!vues.add(version)) {
                // deux entrées pour la même version : la première compte (sinon deux annonces de la même version)
                problemes.add("patchnotes.yml : la " + version + " a deux entrées (seule la première compte)");
                continue;
            }
            l.add(new Notes(version, date(m.get("date")), titre, liste(m.get("nouveautes")), liste(m.get("corrections")),
                    liste(m.get("autres"))));
        }
        l.sort(Comparator.comparing(Notes::version, PatchNotes::comparer).reversed());
        return List.copyOf(l);
    }

    private static String texte(@Nullable Object o) {
        return o == null ? "" : String.valueOf(o).strip();
    }

    /** « 2026-12-07 » (une date écrite sans guillemets est lue comme une date par YAML : on la remet en texte). */
    private static String date(@Nullable Object o) {
        if (o instanceof Date d) {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.format(d);
        }
        return texte(o);
    }

    private static List<String> liste(@Nullable Object o) {
        List<String> l = new ArrayList<>();
        if (o instanceof Collection<?> c) {
            for (Object x : c) {
                String s = texte(x);
                if (!s.isEmpty()) {
                    l.add(s);
                }
            }
        } else if (o != null && !texte(o).isEmpty()) {
            l.add(texte(o));
        }
        return l;
    }

    /** L'entrée de cette version, ou null. */
    public static @Nullable Notes de(List<Notes> catalogue, String version) {
        for (Notes n : catalogue) {
            if (comparer(n.version(), version) == 0) {
                return n;
            }
        }
        return null;
    }

    /**
     * Les versions à annoncer sur Discord, de la plus ancienne à la plus récente (l'ordre d'envoi) : celles jusqu'à
     * {@code courante} qui n'ont jamais été annoncées, au plus {@link #MAX} (les plus récentes).
     */
    public static List<Notes> aAnnoncer(List<Notes> catalogue, String courante, Set<String> annoncees) {
        List<Notes> l = new ArrayList<>();
        for (Notes n : catalogue) { // du plus récent au plus ancien
            if (comparer(n.version(), courante) <= 0 && !annoncees.contains(n.version())) {
                l.add(n);
                if (l.size() == MAX) {
                    break;
                }
            }
        }
        return l.reversed();
    }

    /**
     * Les versions déjà « annoncées » la toute première fois (pas encore de mémoire) : toutes celles avant la version
     * en place. Seule la version en place reste donc à annoncer.
     */
    public static List<String> dejaAnnonceesAuDepart(List<Notes> catalogue, String courante) {
        List<String> l = new ArrayList<>();
        for (Notes n : catalogue) {
            if (comparer(n.version(), courante) < 0) {
                l.add(n.version());
            }
        }
        return l;
    }

    /**
     * Les notes qu'un joueur n'a pas encore vues, de la plus récente à la plus ancienne (l'ordre de l'écran), au plus
     * {@link #MAX}. {@code dernierVu} null (ancien joueur dont on ne sait rien) : seulement la version en place.
     */
    public static List<Notes> pourJoueur(List<Notes> catalogue, String courante, @Nullable String dernierVu) {
        List<Notes> l = new ArrayList<>();
        if (dernierVu == null) {
            Notes n = de(catalogue, courante);
            return n == null ? l : List.of(n);
        }
        for (Notes n : catalogue) {
            if (comparer(n.version(), courante) <= 0 && comparer(n.version(), dernierVu) > 0) {
                l.add(n);
                if (l.size() == MAX) {
                    break;
                }
            }
        }
        return l;
    }

    /** Les {@code max} dernières versions jusqu'à la version en place (plus récente d'abord) : pour /nouveautes. */
    public static List<Notes> dernieres(List<Notes> catalogue, String courante, int max) {
        List<Notes> l = new ArrayList<>();
        for (Notes n : catalogue) {
            if (comparer(n.version(), courante) <= 0) {
                l.add(n);
                if (l.size() == max) {
                    break;
                }
            }
        }
        return l;
    }

    /** « 2026-12-07 » → « 07/12/2026 » (tel quel si ce n'est pas une date). */
    public static String dateFr(String iso) {
        if (iso.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4);
        }
        return iso;
    }
}
