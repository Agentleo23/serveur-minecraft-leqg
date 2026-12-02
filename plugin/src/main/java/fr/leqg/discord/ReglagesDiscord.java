package fr.leqg.discord;

import org.bukkit.configuration.ConfigurationSection;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Réglages du module Discord (discord.yml), lus de façon tolérante : une valeur du mauvais type ou hors limites
 * donne la valeur par défaut et un avertissement en français (visible dans {@code leqg diag}).
 *
 * @param actif     le module répond au bot et note les événements
 * @param port      le port de l'API (0 = pas réglé)
 * @param adresses  adresses IP autorisées (vide = toutes), sous leur forme normalisée
 * @param carteLien adresse publique de la carte squaremap (vide = aucune)
 */
public record ReglagesDiscord(boolean actif, int port, Set<String> adresses, String carteLien) {

    public static ReglagesDiscord defauts() {
        return new ReglagesDiscord(false, 0, Set.of(), "");
    }

    public static ReglagesDiscord lire(ConfigurationSection cfg, Consumer<String> avert) {
        if (cfg == null) {
            return defauts();
        }
        boolean actif = false;
        Object a = cfg.get("actif");
        if (a instanceof Boolean b) {
            actif = b;
        } else if (a != null) {
            avert.accept("discord.yml : actif doit valoir true ou false (« " + a + " ») : false utilisé");
        }
        int port = 0;
        Object p = cfg.get("api.port");
        if (p instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())) {
            long v = n.longValue();
            if (v < 0 || v > 65535) {
                avert.accept("discord.yml : api.port = " + v + " hors limites (1 à 65535, ou 0 = pas réglé) : 0 utilisé");
            } else {
                port = (int) v;
            }
        } else if (p != null) {
            avert.accept("discord.yml : api.port doit être un nombre entier (« " + p + " ») : 0 utilisé");
        }
        Set<String> adresses = new LinkedHashSet<>();
        Object l = cfg.get("api.adresses-autorisees");
        if (l instanceof List<?> liste) {
            for (Object o : liste) {
                String s = o == null ? "" : String.valueOf(o).strip();
                String norme = normaliser(s);
                if (norme == null) {
                    avert.accept("discord.yml : api.adresses-autorisees : « " + s + " » n'est pas une adresse IP : ignorée");
                } else {
                    adresses.add(norme);
                }
            }
        } else if (l instanceof String s && !s.isBlank()) {
            String norme = normaliser(s.strip());
            if (norme == null) {
                avert.accept("discord.yml : api.adresses-autorisees : « " + s + " » n'est pas une adresse IP : ignorée");
            } else {
                adresses.add(norme);
            }
        } else if (l != null && !(l instanceof String)) {
            avert.accept("discord.yml : api.adresses-autorisees doit être une liste d'adresses IP : vide utilisée");
        }
        String carte = "";
        Object c = cfg.get("carte.lien");
        if (c instanceof String s) {
            carte = s.strip();
            if (!carte.isEmpty() && !carte.matches("(?i)https?://[^\\s]+")) {
                avert.accept("discord.yml : carte.lien doit commencer par http:// ou https:// (« " + carte + " ») : ignoré");
                carte = "";
            }
        } else if (c != null) {
            avert.accept("discord.yml : carte.lien doit être un texte : ignoré");
        }
        return new ReglagesDiscord(actif, port, Set.copyOf(adresses), carte);
    }

    /**
     * Adresse IP littérale normalisée (IPv4 ou IPv6, une IPv4 « mappée » en IPv6 redevient IPv4), null si ce n'en est
     * pas une. Aucune résolution de nom (jamais de requête DNS).
     */
    public static String normaliser(String s) {
        if (s == null || s.isEmpty() || !s.matches("[0-9A-Fa-f:.]+")) {
            return null;
        }
        if (s.indexOf(':') < 0 && !s.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return null;
        }
        try {
            return InetAddress.ofLiteral(s).getHostAddress();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Pour les messages : les adresses autorisées, ou « toutes ». */
    public String adressesTexte() {
        return adresses.isEmpty() ? "toutes" : String.join(", ", new ArrayList<>(adresses));
    }
}
