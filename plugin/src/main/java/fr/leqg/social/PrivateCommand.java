package fr.leqg.social;

import java.util.Locale;
import java.util.Set;

/**
 * Commande de message « privé » vanilla reconnue dans une ligne de commande (logique pure).
 *
 * <ul>
 *   <li>{@link Type#DIRECT} : {@code /msg <cible> <message>} (et /tell, /w…) ;</li>
 *   <li>{@link Type#TEAM} : {@code /teammsg <message>} (et /tm) ;</li>
 *   <li>{@link Type#PUBLIC} : {@code /me <action>} (déjà diffusé à tous par le jeu : filtré mais pas copié).</li>
 * </ul>
 *
 * @param label        nom de la commande sans « / » ni espace de noms (ex. "msg")
 * @param target       destinataire tel que tapé (null hors DIRECT)
 * @param message      texte du message
 * @param messageStart position du message dans la ligne de commande d'origine
 */
public record PrivateCommand(Type type, String label, String target, String message, int messageStart) {

    public enum Type { DIRECT, TEAM, PUBLIC }

    /**
     * @param line ligne complète, avec le « / » (ex. "/minecraft:msg Bob salut")
     * @return null si ce n'est pas une commande surveillée ou si le message est vide
     */
    public static PrivateCommand parse(String line, Set<String> direct, Set<String> team, Set<String> pub) {
        if (line == null || line.length() < 2 || line.charAt(0) != '/') {
            return null;
        }
        int labelEnd = indexOfSpace(line, 1);
        String label = line.substring(1, labelEnd).toLowerCase(Locale.ROOT);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1); // « minecraft:msg » → « msg »
        }
        Type type;
        if (direct.contains(label)) {
            type = Type.DIRECT;
        } else if (team.contains(label)) {
            type = Type.TEAM;
        } else if (pub.contains(label)) {
            type = Type.PUBLIC;
        } else {
            return null;
        }
        int pos = skipSpaces(line, labelEnd);
        String target = null;
        if (type == Type.DIRECT) {
            if (pos >= line.length()) {
                return null;
            }
            int targetEnd = indexOfSpace(line, pos);
            target = line.substring(pos, targetEnd);
            pos = skipSpaces(line, targetEnd);
        }
        if (pos >= line.length()) {
            return null;
        }
        String message = line.substring(pos);
        if (message.isBlank()) {
            return null;
        }
        return new PrivateCommand(type, label, target, message, pos);
    }

    /** Ligne de commande d'origine avec le message remplacé (pour la censure). */
    public String withMessage(String line, String newMessage) {
        return line.substring(0, messageStart) + newMessage;
    }

    private static int indexOfSpace(String s, int from) {
        int i = from;
        while (i < s.length() && s.charAt(i) != ' ') {
            i++;
        }
        return i;
    }

    private static int skipSpaces(String s, int from) {
        int i = from;
        while (i < s.length() && s.charAt(i) == ' ') {
            i++;
        }
        return i;
    }
}
