package fr.leqg.core.moderation;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Les réglages de moderation.yml, lus de façon tolérante (logique pure, testée) : une valeur absente ou fausse prend
 * la valeur par défaut, avec un avertissement en français (console et {@code leqg diag config}).
 */
public record ReglagesModeration(
        int compteARebours,
        List<String> autorises,
        String motdLigne1,
        String motdLigne2,
        boolean versionRouge,
        String version,
        boolean annonceExpulsion,
        boolean annonceBan,
        boolean annonceAvertissement,
        List<String> raisons,
        List<Long> dureesBan,
        boolean seuilsActifs,
        int seuilExpulsion,
        int seuilBan,
        long dureeBanSeuil,
        Ecran.Cadre cadre,
        Map<String, List<String>> ecrans) {

    static final String FICHIER = "moderation.yml";

    static final String DEF_MOTD_1 = "<gradient:#8ec5fc:#e0c3fc><bold>LEQG</bold></gradient> <gold>⚒ En maintenance";
    static final String DEF_MOTD_2 = "<gray>Le QG revient bientôt : <white><temps>";
    static final String DEF_VERSION = "⚒ Maintenance";
    static final List<String> DEF_RAISONS = List.of("Insultes", "Triche", "Grief (destruction ou vol)",
            "Spam dans le chat", "Comportement toxique");
    static final List<Long> DEF_DUREES = List.of(3600L, 86_400L, 3 * 86_400L, 7 * 86_400L, Temps.SANS_FIN);

    /** Les valeurs par défaut (les mêmes que le moderation.yml livré). */
    public static ReglagesModeration defauts() {
        return new ReglagesModeration(10, List.of(), DEF_MOTD_1, DEF_MOTD_2, true, DEF_VERSION, true, true, false,
                DEF_RAISONS, DEF_DUREES, false, 3, 5, 86_400L, Ecran.Cadre.DEFAUT, Ecran.DEFAUTS);
    }

    /** Les lignes d'un écran (celles par défaut si moderation.yml n'en donne pas). */
    public List<String> ecran(String cle) {
        List<String> l = ecrans.get(cle);
        return l != null ? l : Ecran.DEFAUTS.getOrDefault(cle, List.of());
    }

    /** Lit moderation.yml ; chaque problème est signalé à {@code avert}. */
    public static ReglagesModeration lire(ConfigurationSection cfg, Consumer<String> avert) {
        ReglagesModeration d = defauts();
        if (cfg == null) {
            return d;
        }
        ConfigurationSection m = section(cfg, "maintenance", avert);
        int cr = entier(m, "maintenance.compte-a-rebours", "compte-a-rebours", d.compteARebours, 0, 300, avert);
        List<String> autorises = textes(m, "maintenance.autorises", "autorises", d.autorises, avert);
        String l1 = texte(m, "maintenance.motd-ligne-1", "motd-ligne-1", d.motdLigne1, avert);
        String l2 = texte(m, "maintenance.motd-ligne-2", "motd-ligne-2", d.motdLigne2, avert);
        boolean vr = oui(m, "maintenance.version-rouge", "version-rouge", d.versionRouge, avert);
        String v = texte(m, "maintenance.version", "version", d.version, avert);

        ConfigurationSection s = section(cfg, "sanctions", avert);
        ConfigurationSection an = s == null ? null : section(s, "annonces", avert);
        boolean aE = oui(an, "sanctions.annonces.expulsion", "expulsion", d.annonceExpulsion, avert);
        boolean aB = oui(an, "sanctions.annonces.ban", "ban", d.annonceBan, avert);
        boolean aA = oui(an, "sanctions.annonces.avertissement", "avertissement", d.annonceAvertissement, avert);
        List<String> raisons = textes(s, "sanctions.raisons", "raisons", d.raisons, avert);
        List<Long> durees = d.dureesBan;
        if (s != null && s.isSet("durees-ban")) {
            List<Long> lues = new ArrayList<>();
            List<?> brut = s.isList("durees-ban") ? s.getList("durees-ban") : null;
            if (brut == null) {
                avert.accept(FICHIER + " : sanctions.durees-ban doit être une liste, par exemple [1h, 1j, 7j, definitif]"
                        + " : valeurs par défaut utilisées");
            } else {
                for (Object o : brut) {
                    long sec = Temps.parseSecondes(String.valueOf(o));
                    if (sec == Temps.INVALIDE) {
                        avert.accept(FICHIER + " : sanctions.durees-ban : « " + o + " » n'est pas une durée (30m, 2h, 1j,"
                                + " definitif) : ignorée");
                    } else if (!lues.contains(sec)) {
                        lues.add(sec);
                    }
                }
                durees = lues.isEmpty() ? d.dureesBan : List.copyOf(lues);
            }
        }
        ConfigurationSection se = s == null ? null : section(s, "seuils", avert);
        boolean sA = oui(se, "sanctions.seuils.actif", "actif", d.seuilsActifs, avert);
        int sE = entier(se, "sanctions.seuils.expulsion", "expulsion", d.seuilExpulsion, 1, 100, avert);
        int sB = entier(se, "sanctions.seuils.ban", "ban", d.seuilBan, 1, 100, avert);
        long sD = d.dureeBanSeuil;
        if (se != null && se.isSet("duree-ban")) {
            long lu = Temps.parseSecondes(String.valueOf(se.get("duree-ban")));
            if (lu == Temps.INVALIDE) {
                avert.accept(FICHIER + " : sanctions.seuils.duree-ban = « " + se.get("duree-ban") + " » n'est pas une"
                        + " durée (30m, 2h, 1j, definitif) : 1j utilisé");
            } else {
                sD = lu;
            }
        }

        ConfigurationSection e = section(cfg, "ecrans", avert);
        Ecran.Cadre cadre = new Ecran.Cadre(
                texte(e, "ecrans.en-tete", "en-tete", Ecran.DEF_EN_TETE, avert),
                texte(e, "ecrans.separateur", "separateur", Ecran.DEF_SEPARATEUR, avert),
                texteVidePermis(e, "ecrans.pied", "pied", Ecran.DEF_PIED, avert));
        Map<String, List<String>> ecrans = new LinkedHashMap<>();
        for (String cle : Ecran.ECRANS) {
            List<String> def = Ecran.DEFAUTS.get(cle);
            List<String> lu = def;
            if (e != null && e.isSet(cle)) {
                if (e.isList(cle)) {
                    List<String> l = new ArrayList<>();
                    for (Object o : e.getList(cle)) {
                        l.add(o == null ? "" : String.valueOf(o));
                    }
                    if (l.stream().allMatch(String::isBlank)) {
                        avert.accept(FICHIER + " : ecrans." + cle + " est vide : texte par défaut utilisé");
                    } else {
                        lu = List.copyOf(l);
                    }
                } else if (e.get(cle) instanceof String str && !str.isBlank()) {
                    lu = List.of(str); // une seule ligne écrite comme un texte : acceptée
                } else {
                    avert.accept(FICHIER + " : ecrans." + cle + " doit être une liste de lignes (- \"…\") : texte par"
                            + " défaut utilisé");
                }
            }
            ecrans.put(cle, lu);
        }
        if (sE >= sB && sA) {
            avert.accept(FICHIER + " : sanctions.seuils : l'expulsion (" + sE + ") devrait venir avant le ban (" + sB + ")");
        }
        return new ReglagesModeration(cr, autorises, l1, l2, vr, v, aE, aB, aA, raisons, durees, sA, sE, sB, sD, cadre,
                Map.copyOf(ecrans));
    }

    private static ConfigurationSection section(ConfigurationSection cfg, String cle, Consumer<String> avert) {
        if (!cfg.isSet(cle)) {
            return null;
        }
        ConfigurationSection s = cfg.getConfigurationSection(cle);
        if (s == null) {
            avert.accept(FICHIER + " : « " + cle + " » doit être une section : valeurs par défaut utilisées");
        }
        return s;
    }

    private static int entier(ConfigurationSection s, String nom, String cle, int def, int min, int max,
                              Consumer<String> avert) {
        if (s == null || !s.isSet(cle)) {
            return def;
        }
        Object v = s.get(cle);
        if (!(v instanceof Integer || v instanceof Long)) {
            avert.accept(FICHIER + " : " + nom + " doit être un nombre entier (« " + v + " ») : " + def + " utilisé");
            return def;
        }
        long n = ((Number) v).longValue();
        if (n < min || n > max) {
            long borne = Math.max(min, Math.min(max, n));
            avert.accept(FICHIER + " : " + nom + " = " + n + " hors limites (" + min + " à " + max + ") : " + borne + " utilisé");
            return (int) borne;
        }
        return (int) n;
    }

    private static boolean oui(ConfigurationSection s, String nom, String cle, boolean def, Consumer<String> avert) {
        if (s == null || !s.isSet(cle)) {
            return def;
        }
        if (s.get(cle) instanceof Boolean b) {
            return b;
        }
        avert.accept(FICHIER + " : " + nom + " doit valoir true ou false (« " + s.get(cle) + " ») : " + def + " utilisé");
        return def;
    }

    private static String texte(ConfigurationSection s, String nom, String cle, String def, Consumer<String> avert) {
        if (s == null || !s.isSet(cle)) {
            return def;
        }
        if (s.get(cle) instanceof String str && !str.isBlank()) {
            return str;
        }
        avert.accept(FICHIER + " : " + nom + " doit être un texte (entre guillemets) : texte par défaut utilisé");
        return def;
    }

    private static String texteVidePermis(ConfigurationSection s, String nom, String cle, String def, Consumer<String> avert) {
        if (s == null || !s.isSet(cle)) {
            return def;
        }
        if (s.get(cle) instanceof String str) {
            return str;
        }
        avert.accept(FICHIER + " : " + nom + " doit être un texte (entre guillemets) : texte par défaut utilisé");
        return def;
    }

    private static List<String> textes(ConfigurationSection s, String nom, String cle, List<String> def,
                                       Consumer<String> avert) {
        if (s == null || !s.isSet(cle)) {
            return def;
        }
        if (!s.isList(cle)) {
            avert.accept(FICHIER + " : " + nom + " doit être une liste, par exemple [A, B] : valeur par défaut utilisée");
            return def;
        }
        List<String> out = new ArrayList<>();
        for (Object o : s.getList(cle)) {
            if (o != null && !String.valueOf(o).isBlank()) {
                out.add(String.valueOf(o).strip());
            }
        }
        return List.copyOf(out);
    }
}
