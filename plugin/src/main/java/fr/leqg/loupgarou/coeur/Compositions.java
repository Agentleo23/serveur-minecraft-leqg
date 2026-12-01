package fr.leqg.loupgarou.coeur;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import static fr.leqg.loupgarou.coeur.Role.ANCIEN;
import static fr.leqg.loupgarou.coeur.Role.BOUC_EMISSAIRE;
import static fr.leqg.loupgarou.coeur.Role.CHASSEUR;
import static fr.leqg.loupgarou.coeur.Role.CUPIDON;
import static fr.leqg.loupgarou.coeur.Role.IDIOT;
import static fr.leqg.loupgarou.coeur.Role.LOUP_GAROU;
import static fr.leqg.loupgarou.coeur.Role.PETITE_FILLE;
import static fr.leqg.loupgarou.coeur.Role.SALVATEUR;
import static fr.leqg.loupgarou.coeur.Role.SIMPLE_VILLAGEOIS;
import static fr.leqg.loupgarou.coeur.Role.SORCIERE;
import static fr.leqg.loupgarou.coeur.Role.VOYANTE;

/**
 * Les compositions des modes tout prêts, de 4 à 12 joueurs (§ 6, et § 0 ter point 6 pour 6 et 7 joueurs en Normal),
 * leur lecture dans loupgarou.yml et la validation d'une composition. Logique pure.
 */
public final class Compositions {

    public static final int MIN = 4;
    public static final int MAX = 12;

    /** Les compositions livrées (aussi écrites dans loupgarou.yml : un test vérifie qu'elles sont identiques). */
    public static final Map<Mode, Map<Integer, List<Role>>> DEFAUT = tablesDuPlugin();

    private final Map<Mode, Map<Integer, List<Role>>> tables;

    public Compositions(Map<Mode, Map<Integer, List<Role>>> tables) {
        Map<Mode, Map<Integer, List<Role>>> copie = new EnumMap<>(Mode.class);
        tables.forEach((m, t) -> {
            Map<Integer, List<Role>> c = new TreeMap<>();
            t.forEach((n, l) -> c.put(n, List.copyOf(l)));
            copie.put(m, Collections.unmodifiableMap(c));
        });
        this.tables = Collections.unmodifiableMap(copie);
    }

    public static Compositions defaut() {
        return new Compositions(DEFAUT);
    }

    /** La composition d'un mode tout prêt pour n joueurs (liste vide si n est hors de 4 à 12 ou en Perso). */
    public List<Role> pour(Mode mode, int n) {
        Map<Integer, List<Role>> t = tables.get(mode);
        List<Role> l = t == null ? null : t.get(n);
        return l == null ? List.of() : l;
    }

    public Map<Mode, Map<Integer, List<Role>>> tables() {
        return tables;
    }

    private static Map<Mode, Map<Integer, List<Role>>> tablesDuPlugin() {
        Map<Mode, Map<Integer, List<Role>>> m = new EnumMap<>(Mode.class);
        Map<Integer, List<Role>> simple = new TreeMap<>();
        simple.put(4, l(LOUP_GAROU, VOYANTE, n(SIMPLE_VILLAGEOIS, 2)));
        simple.put(5, l(LOUP_GAROU, VOYANTE, n(SIMPLE_VILLAGEOIS, 3)));
        simple.put(6, l(LOUP_GAROU, VOYANTE, CHASSEUR, n(SIMPLE_VILLAGEOIS, 3)));
        for (int j = 7; j <= 11; j++) {
            simple.put(j, l(n(LOUP_GAROU, 2), VOYANTE, n(SIMPLE_VILLAGEOIS, j - 3)));
        }
        simple.put(12, l(n(LOUP_GAROU, 3), VOYANTE, n(SIMPLE_VILLAGEOIS, 8)));
        m.put(Mode.SIMPLE, Collections.unmodifiableMap(simple));

        Map<Integer, List<Role>> normal = new TreeMap<>();
        normal.put(4, l(LOUP_GAROU, VOYANTE, SALVATEUR, SIMPLE_VILLAGEOIS));
        normal.put(5, l(LOUP_GAROU, VOYANTE, SORCIERE, CHASSEUR, SIMPLE_VILLAGEOIS));
        normal.put(6, l(LOUP_GAROU, VOYANTE, SALVATEUR, SORCIERE, CHASSEUR, SIMPLE_VILLAGEOIS));
        normal.put(7, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, n(SIMPLE_VILLAGEOIS, 2)));
        normal.put(8, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, n(SIMPLE_VILLAGEOIS, 2)));
        for (int j = 9; j <= 11; j++) {
            normal.put(j, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, SALVATEUR, PETITE_FILLE,
                    n(SIMPLE_VILLAGEOIS, j - 8)));
        }
        normal.put(12, l(n(LOUP_GAROU, 3), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, SALVATEUR, PETITE_FILLE,
                n(SIMPLE_VILLAGEOIS, 3)));
        m.put(Mode.NORMAL, Collections.unmodifiableMap(normal));

        Map<Integer, List<Role>> max = new TreeMap<>();
        max.put(4, l(LOUP_GAROU, VOYANTE, SALVATEUR, SORCIERE));
        max.put(5, l(LOUP_GAROU, VOYANTE, SORCIERE, CHASSEUR, SALVATEUR));
        max.put(6, l(LOUP_GAROU, VOYANTE, SORCIERE, CHASSEUR, SALVATEUR, PETITE_FILLE));
        max.put(7, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, SALVATEUR, CUPIDON));
        max.put(8, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, PETITE_FILLE, ANCIEN));
        max.put(9, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, SALVATEUR, PETITE_FILLE, ANCIEN));
        max.put(10, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, SALVATEUR, PETITE_FILLE, ANCIEN, IDIOT));
        max.put(11, l(n(LOUP_GAROU, 2), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, SALVATEUR, PETITE_FILLE, ANCIEN, IDIOT,
                BOUC_EMISSAIRE));
        max.put(12, l(n(LOUP_GAROU, 3), VOYANTE, SORCIERE, CHASSEUR, CUPIDON, SALVATEUR, PETITE_FILLE, ANCIEN, IDIOT,
                BOUC_EMISSAIRE));
        m.put(Mode.MAX, Collections.unmodifiableMap(max));
        return Collections.unmodifiableMap(m);
    }

    private static List<Role> n(Role r, int fois) {
        return Collections.nCopies(fois, r);
    }

    @SuppressWarnings("unchecked")
    private static List<Role> l(Object... parts) {
        List<Role> out = new ArrayList<>();
        for (Object o : parts) {
            if (o instanceof Role r) {
                out.add(r);
            } else {
                out.addAll((List<Role>) o);
            }
        }
        out.sort(null); // dans l'ordre des rôles (loups d'abord, simples villageois à la fin)
        return List.copyOf(out);
    }

    // ════════════════════════════════════════════════════════════
    //  Validation
    // ════════════════════════════════════════════════════════════

    /**
     * Pourquoi cette composition ne peut pas être jouée à n joueurs (phrases en français), liste vide si elle est
     * jouable. Une partie sans simple villageois est permise (§ 0 ter, point 6).
     */
    public static List<String> erreurs(List<Role> compo, int n) {
        List<String> out = new ArrayList<>();
        if (n < MIN) {
            out.add("Il faut au moins " + MIN + " joueurs (" + n + " pour l'instant).");
        } else if (n > MAX) {
            out.add("Pas plus de " + MAX + " joueurs (" + n + " inscrits).");
        }
        if (compo.size() != n) {
            out.add("La composition compte " + compter(compo.size(), "carte", "cartes") + " pour "
                    + compter(n, "joueur", "joueurs") + ".");
        }
        long loups = compo.stream().filter(r -> r.camp() == Camp.LOUPS).count();
        long autres = compo.size() - loups;
        if (loups == 0) {
            out.add("Il faut au moins un Loup-Garou.");
        }
        if (autres < 2) {
            out.add("Il faut au moins deux joueurs qui ne sont pas des loups.");
        } else if (loups > 0 && loups >= autres) {
            out.add("Trop de loups : ils auraient déjà gagné (" + Role.LOUP_GAROU.compte(loups) + " contre "
                    + autres + ").");
        }
        Map<Role, Integer> nb = compte(compo);
        nb.forEach((r, c) -> {
            if (r.unique() && c > 1) {
                out.add(r.nom() + " ne peut être qu'une fois dans la partie (" + c + " cartes).");
            }
        });
        return out;
    }

    /** Ce qui est déconseillé (la partie reste possible). */
    public static List<String> conseils(List<Role> compo, int n) {
        List<String> out = new ArrayList<>();
        Map<Role, Integer> nb = compte(compo);
        if (nb.containsKey(CUPIDON) && n < 7) {
            out.add("Cupidon est déconseillé à moins de 7 joueurs.");
        }
        int loups = nb.getOrDefault(LOUP_GAROU, 0);
        if (n <= 6 && loups > 1) {
            out.add("À " + n + " joueurs, un seul loup est conseillé.");
        }
        if (!nb.containsKey(VOYANTE)) {
            out.add("Sans Voyante, le village a peu d'indices.");
        }
        return out;
    }

    /** Nombre de cartes de chaque rôle, dans l'ordre des rôles. */
    public static Map<Role, Integer> compte(List<Role> compo) {
        Map<Role, Integer> nb = new EnumMap<>(Role.class);
        for (Role r : compo) {
            nb.merge(r, 1, Integer::sum);
        }
        return nb;
    }

    /** « 2 Loups-Garous, Voyante, Sorcière, Chasseur, 2 Villageois ». */
    public static String decrire(List<Role> compo) {
        if (compo.isEmpty()) {
            return "aucune carte";
        }
        List<String> parts = new ArrayList<>();
        compte(compo).forEach((r, c) -> parts.add(c == 1 ? r.nom() : r.compte(c)));
        return String.join(", ", parts);
    }

    private static String compter(long n, String s, String p) {
        return n + " " + (Math.abs(n) >= 2 ? p : s);
    }

    // ════════════════════════════════════════════════════════════
    //  Lecture (loupgarou.yml, section « compositions »)
    // ════════════════════════════════════════════════════════════

    /**
     * Lit les compositions : {@code mode -> nombre de joueurs -> liste de rôles} (« loup-garou », « 2 villageois »…).
     * Une entrée illisible ou injouable est signalée et remplacée par celle du plugin ; ce qui manque vient du plugin.
     */
    public static Compositions lire(Map<String, ?> section, Consumer<String> avert) {
        Map<Mode, Map<Integer, List<Role>>> out = new EnumMap<>(Mode.class);
        DEFAUT.forEach((m, t) -> out.put(m, new TreeMap<>(t)));
        if (section == null) {
            return new Compositions(out);
        }
        for (Map.Entry<String, ?> e : section.entrySet()) {
            Mode mode = Mode.parCle(e.getKey());
            if (mode == null || mode == Mode.PERSO) {
                avert.accept("loupgarou.yml : compositions." + e.getKey() + " : mode inconnu (simple, normal ou max)");
                continue;
            }
            if (!(e.getValue() instanceof Map<?, ?> table)) {
                avert.accept("loupgarou.yml : compositions." + e.getKey() + " doit donner une liste par nombre de joueurs");
                continue;
            }
            for (Map.Entry<?, ?> ligne : table.entrySet()) {
                String ou = "loupgarou.yml : compositions." + mode.cle() + "." + ligne.getKey();
                int n;
                try {
                    n = Integer.parseInt(String.valueOf(ligne.getKey()).strip());
                } catch (NumberFormatException ex) {
                    avert.accept(ou + " : le nombre de joueurs doit être un nombre entier");
                    continue;
                }
                if (n < MIN || n > MAX) {
                    avert.accept(ou + " : de " + MIN + " à " + MAX + " joueurs seulement");
                    continue;
                }
                if (!(ligne.getValue() instanceof List<?> liste)) {
                    avert.accept(ou + " doit être une liste de rôles : composition du plugin utilisée");
                    continue;
                }
                List<Role> compo = new ArrayList<>();
                String faute = null;
                for (Object o : liste) {
                    String t = String.valueOf(o).strip();
                    int fois = 1;
                    int sp = t.indexOf(' ');
                    if (sp > 0 && t.substring(0, sp).chars().allMatch(Character::isDigit)) {
                        fois = Integer.parseInt(t.substring(0, sp));
                        t = t.substring(sp + 1).strip();
                    }
                    Role r = Role.parCle(t);
                    if (r == null || fois < 1 || fois > MAX) {
                        faute = "« " + o + " »";
                        break;
                    }
                    compo.addAll(Collections.nCopies(fois, r));
                }
                if (faute != null) {
                    avert.accept(ou + " : rôle inconnu " + faute + " : composition du plugin utilisée");
                    continue;
                }
                List<String> err = erreurs(compo, n);
                if (!err.isEmpty()) {
                    avert.accept(ou + " : " + err.getFirst() + " Composition du plugin utilisée");
                    continue;
                }
                out.get(mode).put(n, List.copyOf(compo));
            }
        }
        return new Compositions(out);
    }

    /** Les compositions écrites comme dans loupgarou.yml (« 2 villageois »…), pour les tests et l'aide. */
    public static Map<String, Map<Integer, List<String>>> ecrire(Compositions c) {
        Map<String, Map<Integer, List<String>>> out = new LinkedHashMap<>();
        c.tables.forEach((m, t) -> {
            Map<Integer, List<String>> mt = new TreeMap<>();
            t.forEach((n, l) -> {
                List<String> ls = new ArrayList<>();
                compte(l).forEach((r, k) -> ls.add(k == 1 ? r.cle() : k + " " + r.cle()));
                mt.put(n, ls);
            });
            out.put(m.cle(), mt);
        });
        return out;
    }
}
