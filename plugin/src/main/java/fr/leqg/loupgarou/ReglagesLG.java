package fr.leqg.loupgarou;

import fr.leqg.loupgarou.coeur.Compositions;
import fr.leqg.loupgarou.coeur.Horloge;
import fr.leqg.loupgarou.coeur.Lieux;
import fr.leqg.loupgarou.coeur.Mode;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Les réglages du Loup-Garou (loupgarou.yml), lus de façon tolérante : une valeur du mauvais type ou hors limites
 * donne un avertissement en français (fichier + clé) et une valeur sûre.
 *
 * @param modeParDefaut le mode proposé à la création
 * @param joueursMin    nombre minimal de joueurs (4 à 12)
 * @param joueursMax    nombre maximal de joueurs (4 à 12)
 * @param joursMax      plafond de jours (0 = aucun)
 * @param lieux         rayons, écarts et distances
 * @param zoneRayon     rayon par défaut de la zone limite
 * @param heures        les heures du jour de jeu
 * @param compositions  les compositions des modes tout prêts
 * @param absenceJours  un vivant hors ligne depuis ce nombre de jours Minecraft quitte le village (0 = jamais)
 */
public record ReglagesLG(Mode modeParDefaut, int joueursMin, int joueursMax, int joursMax, Lieux lieux, int zoneRayon,
                         Horloge.Heures heures, Compositions compositions, int absenceJours) {

    public static ReglagesLG defaut() {
        return new ReglagesLG(Mode.NORMAL, 4, 12, 8, Lieux.DEFAUT, 500, Horloge.Heures.DEFAUT, Compositions.defaut(), 1);
    }

    public static ReglagesLG lire(ConfigurationSection c, Consumer<String> avert) {
        ReglagesLG d = defaut();
        Lecteur r = new Lecteur(c, avert);
        String m = r.texte("mode-par-defaut", d.modeParDefaut().cle());
        Mode mode = Mode.parCle(m);
        if (mode == null || mode == Mode.PERSO) {
            avert.accept("loupgarou.yml : mode-par-defaut doit valoir simple, normal ou max (« " + m + " ») : normal utilisé");
            mode = Mode.NORMAL;
        }
        int min = r.entier("joueurs.min", d.joueursMin(), Compositions.MIN, Compositions.MAX);
        int max = r.entier("joueurs.max", d.joueursMax(), Compositions.MIN, Compositions.MAX);
        if (min > max) {
            avert.accept("loupgarou.yml : joueurs.min (" + min + ") est plus grand que joueurs.max (" + max + ") : "
                    + max + " utilisé");
            min = max;
        }
        Lieux dl = d.lieux();
        int rayon = r.entier("maisons.rayon", dl.rayonMaison(), 3, 32);
        int ecart = r.entier("maisons.ecart-min", dl.ecartMin(), 4, 200);
        int avertir = r.entier("distance.avertir", dl.distanceAvertir(), 50, 5000);
        int dmax = r.entier("distance.max", dl.distanceMax(), 50, 5000);
        if (avertir > dmax) {
            avert.accept("loupgarou.yml : distance.avertir (" + avertir + ") est plus grand que distance.max (" + dmax
                    + ") : " + dmax + " utilisé");
            avertir = dmax;
        }
        Lieux lieux = new Lieux(rayon, r.entier("maisons.hauteur", dl.hauteurMaison(), 2, 32), ecart,
                r.entier("maisons.entree-max", dl.entreeMax(), 3, 48), r.entier("mairie.rayon", dl.rayonMairie(), 8, 64),
                avertir, dmax);
        Horloge.Heures dh = d.heures();
        Horloge.Heures h = new Horloge.Heures(
                r.entier("heures.rassemblement", dh.rassemblement(), 1, 23999),
                r.entier("heures.vote", dh.vote(), 1, 23999),
                r.entier("heures.verdict", dh.verdict(), 1, 23999),
                r.entier("heures.coucher", dh.coucher(), 1, 23999),
                r.entier("heures.nuit", dh.nuit(), 1, 23999),
                r.entier("heures.fin-griffes", dh.finGriffes(), 1, 23999),
                r.entier("heures.sorciere", dh.sorciere(), 1, 23999),
                r.entier("heures.resolution", dh.resolution(), 1, 23999));
        String probleme = h.probleme();
        if (probleme != null) {
            avert.accept("loupgarou.yml : heures : " + probleme + " : heures du plugin utilisées");
            h = dh;
        }
        Map<String, Object> comp = new LinkedHashMap<>();
        Object cs = c.get("compositions");
        if (cs instanceof ConfigurationSection sec) {
            for (String k : sec.getKeys(false)) {
                Object v = sec.get(k);
                if (v instanceof ConfigurationSection t) {
                    Map<Object, Object> table = new LinkedHashMap<>();
                    for (String n : t.getKeys(false)) {
                        table.put(n, t.get(n));
                    }
                    comp.put(k, table);
                } else {
                    comp.put(k, v);
                }
            }
        } else if (cs != null) {
            avert.accept("loupgarou.yml : compositions doit donner les modes simple, normal et max : compositions du"
                    + " plugin utilisées");
        }
        return new ReglagesLG(mode, min, max, r.entier("jours-max", d.joursMax(), 0, 30), lieux,
                r.entier("zone.rayon-par-defaut", d.zoneRayon(), 100, 5000), h, Compositions.lire(comp, avert),
                r.entier("absence-jours", d.absenceJours(), 0, 5));
    }

    /** Lecture tolérante. */
    private record Lecteur(ConfigurationSection c, Consumer<String> avert) {

        int entier(String cle, int def, int min, int max) {
            Object v = c.get(cle);
            if (v == null) {
                return def;
            }
            if (!(v instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue())) {
                avert.accept("loupgarou.yml : " + cle + " doit être un nombre entier (« " + v + " ») : " + def + " utilisé");
                return def;
            }
            int i = n.intValue();
            if (i < min || i > max) {
                int borne = Math.max(min, Math.min(max, i));
                avert.accept("loupgarou.yml : " + cle + " = " + i + " hors limites (" + min + " à " + max + ") : " + borne
                        + " utilisé");
                return borne;
            }
            return i;
        }

        String texte(String cle, String def) {
            Object v = c.get(cle);
            if (v == null) {
                return def;
            }
            if (v instanceof String s) {
                return s;
            }
            avert.accept("loupgarou.yml : " + cle + " doit être un texte : « " + def + " » utilisé");
            return def;
        }
    }
}
