package fr.leqg.core.moderation;

import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les écrans de déconnexion aux couleurs du QG (logique pure, testée) : un modèle commun (en-tête « LEQG — le QG des
 * potes », séparateurs, lignes bien espacées, pied avec le lien Discord s'il est rempli) autour des lignes propres à
 * chaque écran (maintenance, expulsion, ban…), toutes modifiables dans moderation.yml.
 *
 * <p>Balises remplacées dans les lignes : {@code <raison>}, {@code <par>}, {@code <duree>}, {@code <reste>},
 * {@code <fin>}, {@code <pseudo>}, {@code <joueurs>}, {@code <message>}, {@code <avertissements>}, {@code <discord>}.
 * Une ligne dont une de ces balises est vide (pas de raison, par exemple) n'est pas affichée. Les valeurs sont
 * toujours échappées : un pseudo ou une raison ne peut pas changer la mise en forme.</p>
 */
public final class Ecran {

    /** Les balises que les lignes des écrans peuvent contenir. */
    public static final List<String> BALISES = List.of("raison", "par", "duree", "reste", "fin", "pseudo", "joueurs",
            "message", "avertissements", "discord");

    /** Les écrans, dans l'ordre de moderation.yml. */
    public static final List<String> ECRANS = List.of("maintenance", "maintenance-sans-fin", "expulsion",
            "ban-temporaire", "ban-definitif", "avertissement", "liste-blanche", "serveur-plein", "inactif", "ailleurs",
            "refus", "reparation");

    private static final Pattern BALISE = Pattern.compile("<(" + String.join("|", BALISES) + ")>");

    static final String DEF_EN_TETE = "<gradient:#8ec5fc:#e0c3fc><bold>LEQG</bold></gradient> <gray>— le QG des potes";
    static final String DEF_SEPARATEUR = "<dark_gray><st>                                                  </st>";
    static final String DEF_PIED = "<gray>Discord du QG : <aqua><discord>";

    /** Les lignes par défaut de chaque écran (les mêmes que dans moderation.yml). */
    static final Map<String, List<String>> DEFAUTS;

    static {
        Map<String, List<String>> d = new LinkedHashMap<>();
        d.put("maintenance", List.of(
                "<gold><bold>⚒ Le QG est en maintenance</bold></gold>",
                "",
                "<gray>L'admin fait quelques travaux sur le serveur.",
                "<gray>Raison : <white><raison>",
                "",
                "<gray>Retour prévu <gold><bold><fin></bold></gold>",
                "<gray>(dans <white><reste></white>)",
                "",
                "<yellow>Merci de patienter, à tout à l'heure !"));
        d.put("maintenance-sans-fin", List.of(
                "<gold><bold>⚒ Le QG est en maintenance</bold></gold>",
                "",
                "<gray>L'admin fait quelques travaux sur le serveur.",
                "<gray>Raison : <white><raison>",
                "",
                "<gray>Retour prévu : <gold><bold>dès que possible</bold></gold>",
                "<gray>(maintenance à durée indéterminée)",
                "",
                "<yellow>Merci de patienter, reviens un peu plus tard !"));
        d.put("expulsion", List.of(
                "<red><bold>✖ Tu as été expulsé du QG</bold></red>",
                "",
                "<gray>Raison : <white><raison>",
                "<gray>Par : <white><par>",
                "",
                "<gray>Tu peux te reconnecter, mais respecte les règles du QG."));
        d.put("ban-temporaire", List.of(
                "<red><bold>⛔ Tu es banni du QG</bold></red>",
                "",
                "<gray>Raison : <white><raison>",
                "<gray>Par : <white><par>",
                "<gray>Durée du ban : <white><duree>",
                "",
                "<gray>Il te reste <gold><bold><reste></bold></gold>",
                "<gray>Fin du ban : <white><fin>",
                "",
                "<gray>Tu pourras revenir à ce moment-là."));
        d.put("ban-definitif", List.of(
                "<red><bold>⛔ Tu es banni du QG</bold></red>",
                "",
                "<gray>Raison : <white><raison>",
                "<gray>Par : <white><par>",
                "<gray>Durée du ban : <red><bold>définitif</bold></red>",
                "",
                "<gray>Si tu penses que c'est une erreur, parles-en à l'admin."));
        d.put("avertissement", List.of(
                "<gold><bold>⚠ Avertissement</bold></gold> <gray>de <white><par>",
                "<gray>Raison : <white><raison>",
                "<gray>C'est ton avertissement n° <white><avertissements></white>. Respecte les règles du QG !"));
        d.put("liste-blanche", List.of(
                "<gold><bold>🔒 Tu n'es pas sur la liste des invités</bold></gold>",
                "",
                "<gray>Le QG est privé : seuls les potes inscrits",
                "<gray>par l'admin peuvent entrer.",
                "",
                "<gray>Demande-lui de t'ajouter. Ton pseudo : <white><bold><pseudo>"));
        d.put("serveur-plein", List.of(
                "<gold><bold>⏳ Le QG est plein</bold></gold>",
                "",
                "<gray>Il y a déjà <white><joueurs></white> en ligne.",
                "<gray>Réessaie dans un petit moment !"));
        d.put("inactif", List.of(
                "<gold><bold>☾ Déconnecté pour inactivité</bold></gold>",
                "",
                "<gray>Tu n'as pas bougé depuis un bon moment.",
                "<gray>Reconnecte-toi quand tu veux !"));
        d.put("ailleurs", List.of(
                "<gold><bold>⇄ Connecté ailleurs</bold></gold>",
                "",
                "<gray>Quelqu'un vient de se connecter avec ton compte",
                "<gray>depuis un autre endroit (un autre jeu ouvert ?)."));
        d.put("refus", List.of(
                "<gold><bold>Connexion refusée</bold></gold>",
                "",
                "<gray><message>"));
        d.put("reparation", List.of(
                "<gold><bold>⚒ Le QG est en maintenance</bold></gold>",
                "",
                "<gray>La sauvegarde du serveur doit être réparée par l'admin.",
                "",
                "<yellow>Reviens un peu plus tard !"));
        DEFAUTS = Map.copyOf(d);
    }

    /** Le cadre commun : en-tête, séparateur et pied (le pied n'est montré que si le lien Discord est rempli). */
    public record Cadre(String enTete, String separateur, String pied) {
        public static final Cadre DEFAUT = new Cadre(DEF_EN_TETE, DEF_SEPARATEUR, DEF_PIED);
    }

    private Ecran() {
    }

    /**
     * Compose un écran en MiniMessage : en-tête, séparateur, ligne vide, les lignes (balises remplacées, lignes aux
     * balises vides retirées), ligne vide, séparateur, et le pied si {@code discord} n'est pas vide.
     */
    public static String composer(Cadre cadre, List<String> lignes, Map<String, String> valeurs, String discord) {
        Map<String, String> v = new LinkedHashMap<>(valeurs);
        v.put("discord", discord == null ? "" : discord.strip());
        List<String> corps = new ArrayList<>();
        for (String ligne : lignes) {
            String l = remplir(ligne == null ? "" : ligne, v);
            if (l == null) {
                continue;
            }
            if (l.isBlank() && (corps.isEmpty() || corps.getLast().isBlank())) {
                continue; // jamais deux lignes vides de suite, ni en tête
            }
            corps.add(l);
        }
        while (!corps.isEmpty() && corps.getLast().isBlank()) {
            corps.removeLast();
        }
        List<String> out = new ArrayList<>();
        out.add(cadre.enTete());
        out.add(cadre.separateur());
        out.add("");
        out.addAll(corps);
        out.add("");
        out.add(cadre.separateur());
        String pied = remplir(cadre.pied() == null ? "" : cadre.pied(), v);
        if (pied != null && !pied.isBlank()) {
            out.add(pied);
        }
        return String.join("<reset><newline>", out);
    }

    /**
     * Remplace les balises connues d'une ligne par leurs valeurs échappées ; null si l'une d'elles est vide (la ligne
     * n'est alors pas affichée).
     */
    static String remplir(String ligne, Map<String, String> valeurs) {
        Matcher m = BALISE.matcher(ligne);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String val = valeurs.get(m.group(1));
            if (val == null || val.isBlank()) {
                return null;
            }
            // en un seul passage : une valeur qui contient elle-même « <par> » n'est jamais remplacée à son tour
            m.appendReplacement(sb, Matcher.quoteReplacement(MiniMessage.miniMessage().escapeTags(val.strip())));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
