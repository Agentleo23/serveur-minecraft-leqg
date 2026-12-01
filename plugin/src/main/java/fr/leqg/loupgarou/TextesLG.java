package fr.leqg.loupgarou;

import fr.leqg.core.TextUtil;
import fr.leqg.loupgarou.coeur.Camp;
import fr.leqg.loupgarou.coeur.ObjetJeu;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Role;

import java.util.ArrayList;
import java.util.List;

/** Les textes du Loup-Garou (MiniMessage, en français, tutoiement). Logique pure, testée. */
public final class TextesLG {

    private TextesLG() {
    }

    /** Les règles (/lg regles), telles que les joueurs les lisent (§ 1, avec les décisions des § 0 bis et 0 ter). */
    public static List<String> regles(int zoneRayon) {
        List<String> l = new ArrayList<>();
        l.add("<dark_red><bold>🐺 Loup-Garou au QG</bold></dark_red> <gray>— ce soir, notre survie devient Thiercelieux."
                + " Le plugin fait le meneur : tout le monde joue.");
        l.add("<gold>Avant</gold> <gray>: va dans ta maison et tape <white>/maison</white>, puis devant ta porte"
                + " <white>/entree</white>. Quelqu'un pose la mairie avec <white>/mairie</white>. On crée la partie"
                + " (<white>/lg creer</white>), chacun la rejoint (<white>/lg rejoindre</white>), puis on lance"
                + " (<white>/lg lancer</white>).");
        l.add("<gold>Ta carte est secrète</gold> <gray>: tu peux tout dire, même mentir, mais tu ne montres jamais ton"
                + " écran. Ton rôle te donne de vrais objets (griffes, longue-vue, bouclier, potions…) : on agit en allant"
                + " sur place et en s'en servant, jamais par une commande. <white>Cache-les</white> : qui te voit avec,"
                + " sait. Pendant la partie, les pseudos au-dessus des têtes et la barre de repérage disparaissent.");
        l.add("<yellow>☀ Le jour</yellow> <gray>, tu vis ta survie et tu enquêtes. Au lever du soleil, on apprend qui"
                + " est mort cette nuit. <white>Quand la cloche sonne, va à la mairie</white> : on débat, puis on vote"
                + " sur place. Le plus désigné est éliminé et sa carte est retournée. Le blanc est permis.");
        l.add("<blue>☾ La nuit</blue> <gray>, le village s'endort : <white>rentre dormir chez toi</white> (le lit ne fait"
                + " pas passer la nuit). Les loups vont jusqu'à leur proie pour la griffer, les rôles de nuit sortent agir"
                + " sur place. Rester dehors, c'est risqué.");
        l.add("<aqua>📻 Les radios</aqua> <gray>: la radio du village (tous les vivants de la partie, le jour"
                + " seulement) et la radio des loups (les loups, jour et nuit). Qui parle dans sa radio s'entend aussi"
                + " autour de lui. Le talkie-walkie normal, <white>!</white>, <white>/g</white>, <white>/msg</white> et les"
                + " groupes du vocal sont coupés pour toute la partie.");
        l.add("<dark_gray>☠ Mort dans le jeu</dark_gray><gray>, tu restes vivant dans Minecraft : tu gardes tout, une tombe"
                + " de décor se dresse devant ta maison. Tu continues ta survie, invisible et muet pour les vivants de la"
                + " partie ; tu parles avec les autres morts. <white>/lg quitter</white> te rend ta survie normale.");
        l.add("<gold>Entre joueurs de la partie, les coups ne font rien.</gold> <gray>Les monstres, la lave et les chutes"
                + " restent réels : une vraie mort de survie ne compte pas dans le jeu.");
        l.add("<gold>La zone</gold> <gray>: on joue à " + zoneRayon + " blocs au plus de la mairie. Pas de mini-jeux"
                + " pendant la partie ; on ne casse rien, ne pose rien et n'ouvre aucun coffre chez un autre joueur.");
        l.add("<gold>Fair-play</gold> <gray>: vocal Discord coupé, pas de partage d'écran, pas de carte web.");
        l.add("<gold>Victoire</gold> <gray>: le village gagne quand le dernier loup est mort ; les loups, quand ils sont"
                + " aussi nombreux que les autres vivants ; deux amoureux de camps différents, s'ils restent seuls.");
        return l;
    }

    /** La carte d'un rôle (/lg role et distribution). */
    public static List<String> carte(Role r, List<String> autresLoups, boolean voyanteVoitRole) {
        List<String> l = new ArrayList<>();
        String couleur = r.camp() == Camp.LOUPS ? "dark_red" : "green";
        l.add("<gray>Tu es <" + couleur + "><bold>" + r.article() + "</bold></" + couleur + ">.</gray> <dark_gray>(camp :"
                + " " + r.camp().nom() + ")");
        String d = r.description();
        if (r == Role.VOYANTE) {
            d += voyanteVoitRole ? " Tu vois son rôle." : " Tu vois seulement son camp (village ou loups).";
        }
        l.add("<gray>" + d);
        if (r.camp() == Camp.LOUPS) {
            l.add(autresLoups.isEmpty() ? "<dark_red>Tu es le seul loup : chasse seul, et ne te fais pas prendre."
                    : "<dark_red>" + (autresLoups.size() == 1 ? "L'autre loup" : "Les autres loups") + " : <white>"
                    + String.join(", ", autresLoups) + "</white>. <gray>Pour leur écrire, commence ton message par"
                    + " <white>#</white> ; pour leur parler, la radio des loups.");
        }
        List<ObjetJeu> objets = PartieLG.objetsDe(r);
        List<String> noms = new ArrayList<>();
        for (ObjetJeu o : objets) {
            noms.add(o.nom());
        }
        l.add("<gray>Tes objets du jeu : <white>" + String.join(", ", noms) + "</white>. <dark_gray>Garde-les dans ton"
                + " inventaire et sors-les seulement pour agir.");
        return l;
    }

    /** Le rappel d'une partie en pause (à la connexion, dans /lg etat). */
    public static String enPause(String raison, String hote) {
        String pourquoi = "manuelle".equals(raison) ? "mise en pause" : "en attente depuis le redémarrage du serveur";
        return "<gold>⏸ La partie est " + pourquoi + "</gold> <gray>: <white>" + hote + "</white> (ou un admin) la relance"
                + " avec <click:run_command:'/lg reprendre'><white><u>/lg reprendre</u></white></click>.";
    }

    /** « 3 joueurs inscrits ». */
    public static String inscrits(int n) {
        return TextUtil.count(n, "joueur inscrit", "joueurs inscrits");
    }

    /** La ligne des objets pas encore donnés : « 2 objets du jeu t'attendent ». */
    public static String enAttente(int n) {
        return "<gold>" + TextUtil.count(n, "objet du jeu t'attend", "objets du jeu t'attendent")
                + "</gold> <gray>: fais de la place dans ton inventaire.";
    }

    /** « dans 3:10 » pour un nombre de ticks. */
    public static String dans(long ticks) {
        long s = Math.max(0, ticks) / 20;
        if (s < 60) {
            return "dans " + TextUtil.count(s, "seconde", "secondes");
        }
        long m = Math.round(s / 60.0);
        return "dans " + TextUtil.count(m, "minute", "minutes") + " environ";
    }
}
