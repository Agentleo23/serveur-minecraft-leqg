package fr.leqg.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * La forme des réponses {@code inventaire} et {@code fiche} (L4, DISCORD.md § 14.12) : logique pure, testée. Les objets
 * et l'état du joueur sont relevés ailleurs (API Bukkit, coffre de survie ou fichier du joueur hors ligne) puis mis
 * en JSON ici, toujours de la même façon.
 */
final class VuesAdmin {

    /** Longueur maximale d'un texte libre (nom donné à l'enclume, titre de livre). */
    static final int TEXTE_MAX = 50;

    private VuesAdmin() {
    }

    /**
     * Un objet tel que le bot le montre.
     *
     * @param id            « minecraft:diamond_sword »
     * @param nom           nom donné à l'enclume (ou nom d'un objet LEQG), déjà nettoyé, ou null
     * @param enchantements [« sharpness », 5]… (enchantements stockés compris pour un livre enchanté)
     * @param degats        usure (0 si aucune) ; {@code max} ≤ 0 = objet sans usure
     * @param titreLivre    titre d'un livre écrit (jamais ses pages), ou null
     * @param leqg          « talkie » pour un talkie-walkie LEQG, « objet » pour un autre objet spécial, ou null
     * @param contenu       contenu d'une boîte de Shulker ou d'un sac (un seul niveau) : null si ce n'en est pas un
     */
    record ObjetVu(String id, int n, @Nullable String nom, List<Map.Entry<String, Integer>> enchantements, int degats,
                   int max, boolean incassable, @Nullable String titreLivre, @Nullable String leqg,
                   @Nullable List<Case> contenu) {
    }

    /** Un objet dans une case ({@code 0-35} pour l'inventaire, {@code 0-26} pour le coffre de l'Ender et les boîtes). */
    record Case(int numero, ObjetVu objet) {
    }

    /** Texte libre venu d'un joueur : sans caractères de contrôle ni d'orientation, espaces réduits, 50 caractères. */
    static @Nullable String nettoyer(@Nullable String s) {
        if (s == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        s.codePoints().forEach(c -> {
            int t = Character.getType(c);
            boolean controle = Character.isISOControl(c) || t == Character.FORMAT || t == Character.SURROGATE
                    || t == Character.PRIVATE_USE || t == Character.UNASSIGNED;
            sb.appendCodePoint(controle || Character.isWhitespace(c) ? ' ' : c);
        });
        String t = sb.toString().replaceAll(" +", " ").strip();
        if (t.isEmpty()) {
            return null;
        }
        if (t.codePointCount(0, t.length()) > TEXTE_MAX) {
            t = t.substring(0, t.offsetByCodePoints(0, TEXTE_MAX - 1)) + "…";
        }
        return t;
    }

    /** « minecraft:sharpness » → « sharpness » ; les autres espaces de noms restent. */
    static String sansMinecraft(String cle) {
        return cle.startsWith("minecraft:") ? cle.substring("minecraft:".length()) : cle;
    }

    static JsonObject enJson(ObjetVu o) {
        JsonObject j = new JsonObject();
        j.addProperty("id", o.id());
        j.addProperty("n", o.n());
        if (o.nom() != null) {
            j.addProperty("nom", o.nom());
        }
        if (!o.enchantements().isEmpty()) {
            JsonArray a = new JsonArray();
            for (Map.Entry<String, Integer> e : o.enchantements()) {
                JsonArray x = new JsonArray();
                x.add(sansMinecraft(e.getKey()));
                x.add(e.getValue());
                a.add(x);
            }
            j.add("enchantements", a);
        }
        if (o.incassable()) {
            j.addProperty("incassable", true);
        } else if (o.max() > 0) {
            JsonArray u = new JsonArray();
            u.add(Math.max(0, Math.min(o.degats(), o.max())));
            u.add(o.max());
            j.add("usure", u);
        }
        if (o.titreLivre() != null) {
            j.addProperty("livre", o.titreLivre());
        }
        if (o.leqg() != null) {
            j.addProperty("leqg", o.leqg());
        }
        if (o.contenu() != null) {
            j.add("contenu", cases(o.contenu(), false));
        }
        return j;
    }

    /** Les cases en tableau, chacune avec son numéro ({@code case}). Le contenu d'un contenu n'est jamais ouvert. */
    static JsonArray cases(List<Case> cases, boolean ouvrir) {
        JsonArray a = new JsonArray();
        for (Case c : cases) {
            ObjetVu o = c.objet();
            JsonObject j = enJson(ouvrir || o.contenu() == null ? o
                    : new ObjetVu(o.id(), o.n(), o.nom(), o.enchantements(), o.degats(), o.max(), o.incassable(),
                    o.titreLivre(), o.leqg(), null));
            JsonObject x = new JsonObject();
            x.addProperty("case", c.numero());
            j.entrySet().forEach(e -> x.add(e.getKey(), e.getValue()));
            a.add(x);
        }
        return a;
    }

    /**
     * La dimension lisible d'une clé de monde : surface, nether, end, minijeux (espace « leqg »), ou la clé elle-même.
     */
    static String dimension(@Nullable String cle) {
        if (cle == null) {
            return "inconnue";
        }
        return switch (cle) {
            case "minecraft:overworld" -> "surface";
            case "minecraft:the_nether" -> "nether";
            case "minecraft:the_end" -> "end";
            default -> cle.startsWith("leqg:") ? "minijeux" : cle;
        };
    }

    /**
     * Le lien squaremap centré sur une position, ou null : seulement pour la surface, le Nether et l'End (les seuls
     * mondes que la carte rend), et seulement si {@code carte.lien} est rempli.
     */
    static @Nullable String lienCarte(@Nullable String carte, @Nullable String cleMonde, double x, double z) {
        if (carte == null || carte.isBlank() || cleMonde == null) {
            return null;
        }
        String d = dimension(cleMonde);
        if (!d.equals("surface") && !d.equals("nether") && !d.equals("end")) {
            return null;
        }
        String base = carte.strip();
        int diese = base.indexOf('#');
        if (diese >= 0) {
            base = base.substring(0, diese);
        }
        int q = base.indexOf('?');
        if (q >= 0) {
            base = base.substring(0, q);
        }
        if (!base.endsWith("/")) {
            base += "/";
        }
        return base + "?world=" + cleMonde.replace(':', '_') + "&zoom=4&x=" + Math.round(Math.floor(x)) + "&z="
                + Math.round(Math.floor(z));
    }

    /** « SURVIVAL » / 0 → « survie », « CREATIVE » / 1 → « creatif »… */
    static String modeDeJeu(@Nullable String bukkit) {
        return switch (bukkit == null ? "" : bukkit.toUpperCase(Locale.ROOT)) {
            case "SURVIVAL", "0" -> "survie";
            case "CREATIVE", "1" -> "creatif";
            case "ADVENTURE", "2" -> "aventure";
            case "SPECTATOR", "3" -> "spectateur";
            default -> "inconnu";
        };
    }

    /** Un effet : type sans « minecraft: », niveau (amplificateur + 1), secondes restantes (−1 = infini). */
    static JsonObject effet(String type, int amplificateur, int dureeTicks) {
        JsonObject e = new JsonObject();
        e.addProperty("type", sansMinecraft(type.toLowerCase(Locale.ROOT)));
        e.addProperty("niveau", amplificateur + 1);
        e.addProperty("secondes", dureeTicks < 0 ? -1 : dureeTicks / 20);
        return e;
    }

    /** Un nombre arrondi au dixième (vie, coordonnées). */
    static double dixieme(double v) {
        return Double.isFinite(v) ? Math.round(v * 10.0) / 10.0 : 0;
    }
}
