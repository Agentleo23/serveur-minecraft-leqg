package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.core.TextUtil;
import fr.leqg.loupgarou.coeur.Camp;
import fr.leqg.loupgarou.coeur.Cause;
import fr.leqg.loupgarou.coeur.Compositions;
import fr.leqg.loupgarou.coeur.Role;

import java.util.ArrayList;
import java.util.List;

/** Les textes du Loup-Garou « en rond » (français, tutoiement ; logique pure, testée). */
public final class TextesRond {

    private TextesRond() {
    }

    /** Ce que fait ce rôle dans la version en rond (menus, pas d'objets). */
    public static String description(Role r, boolean voyanteVoitRole) {
        return switch (r) {
            case LOUP_GAROU -> "Chaque nuit, avec les autres loups, choisis une victime dans ton menu. Le jour, fais-toi"
                    + " passer pour un villageois. Tu vois le pseudo des autres loups en rouge, et la nuit, vous vous"
                    + " parlez entre loups.";
            case VOYANTE -> "Chaque nuit, choisis un joueur : tu découvres " + (voyanteVoitRole ? "son rôle."
                    : "son camp (village ou loups).");
            case SALVATEUR -> "Chaque nuit, protège un joueur des loups (toi aussi, si tu veux), jamais le même deux"
                    + " nuits de suite.";
            case SORCIERE -> "Tu as une potion de vie (sauver la victime des loups) et une potion de mort (tuer"
                    + " quelqu'un), une seule fois chacune dans la partie, et une seule par nuit.";
            case CHASSEUR -> "Si tu meurs, tu tires une dernière fois : tu emportes quelqu'un avec toi.";
            case CUPIDON -> "La première nuit, désigne deux amoureux (toi aussi, si tu veux). Si l'un meurt, l'autre"
                    + " meurt de chagrin.";
            case PETITE_FILLE -> "Pendant que les loups choisissent, tu ne dors pas : regarde autour du feu, ou"
                    + " espionne-les dans ton menu. Attention : s'ils te repèrent, c'est toi qu'ils dévorent.";
            case ANCIEN -> "Tu survis à la première attaque des loups. Mais si le village te tue, tous les villageois"
                    + " perdent leurs pouvoirs.";
            case IDIOT -> "Si le village vote contre toi, tu es gracié et ta carte est retournée, mais tu ne votes plus.";
            case BOUC_EMISSAIRE -> "En cas d'égalité au vote, c'est toi qui meurs. En mourant, tu choisis qui votera le"
                    + " lendemain.";
            case SIMPLE_VILLAGEOIS -> "Tu n'as aucun pouvoir : ton flair et ta voix. Écoute, débats, et vote juste.";
            case VILLAGEOIS_VILLAGEOIS -> "Tout le monde sait que tu es un vrai villageois : ton rôle est annoncé à"
                    + " tous. Tu ferais un bon Maire.";
        };
    }

    /** « Les loups ont dévoré Léo », « La Sorcière a empoisonné Léo »… (sans accord de genre à faire). */
    public static String mort(Cause c, String nom) {
        return switch (c) {
            case GRIFFE -> "Les loups ont dévoré " + nom;
            case POISON -> "La Sorcière a empoisonné " + nom;
            case VOTE -> "Le village a éliminé " + nom;
            case CHAGRIN -> nom + " meurt de chagrin";
            case TIR_CHASSEUR -> "Le Chasseur a abattu " + nom;
            case BOUC -> "Le village a sacrifié " + nom;
            case ABANDON -> nom + " a quitté le village";
        };
    }

    /** « Les loups ont dévoré Léo : c'était la Voyante. » */
    public static String mortRevelee(Cause c, String nom, Role role) {
        return mort(c, nom) + " : c'était " + role.article() + ".";
    }

    /** La composition annoncée à tous : « 2 Loups-Garous, Voyante, Sorcière, Chasseur, 3 Villageois ». */
    public static String composition(List<Role> compo) {
        return Compositions.decrire(compo);
    }

    /** « dans le camp du village », « dans le camp des loups ». */
    public static String camp(Camp c) {
        return c == Camp.LOUPS ? "dans le camp des loups" : "dans le camp du village";
    }

    /** La liste des rôles révélés à la fin, une ligne par joueur. */
    public static List<String> revelation(List<String[]> lignes) {
        List<String> out = new ArrayList<>();
        for (String[] l : lignes) {
            out.add(l[0] + " : " + l[1]);
        }
        return out;
    }

    /** « 3 votes sur 7 ». */
    public static String votes(int n, int sur) {
        return TextUtil.count(n, "vote", "votes") + " sur " + sur;
    }
}
