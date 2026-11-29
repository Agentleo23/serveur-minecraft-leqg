package fr.leqg.core;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Réglages du pack de ressources LEQG (config.yml, section {@code pack-de-ressources}) : le zip qui fait du
 * talkie-walkie un vrai poste en 3D, proposé à chaque joueur à la connexion.
 *
 * <p>Logique pure (testée sans serveur). Une valeur invalide est signalée en français ; une adresse ou une empreinte
 * fausse désactive le pack ({@link #problem()}), car le jeu le refuserait de toute façon.</p>
 *
 * @param enabled  le pack est proposé à la connexion
 * @param url      adresse http(s) du zip
 * @param sha1     empreinte SHA-1 du zip (40 caractères hexadécimaux, en minuscules)
 * @param required un joueur qui le refuse ne peut pas jouer
 * @param prompt   texte MiniMessage affiché sous la question de Minecraft
 * @param problem  pourquoi le pack ne peut pas être proposé (adresse ou empreinte invalide), sinon null
 */
public record ResourcePackSettings(boolean enabled, String url, String sha1, boolean required, String prompt,
                                   @Nullable String problem) {

    /** Identifiant fixe du pack chez les joueurs (le même à chaque version : Minecraft le remplace proprement). */
    public static final UUID PACK_ID = UUID.nameUUIDFromBytes("leqg:pack-de-ressources".getBytes(StandardCharsets.UTF_8));

    /**
     * Le pack de cette version : son nom de fichier contient le début de son SHA-1, donc l'adresse ne désigne
     * jamais un autre contenu (un serveur resté sur une ancienne paire adresse + empreinte continue de marcher).
     * Vérifié par scripts/tests/test_ressources.py (le zip de dist/ressources/ et config.yml).
     */
    public static final String DEFAULT_SHA1 = "746bfa95780a06e418bac0a3700b2c2da3f7e2fe";
    public static final String DEFAULT_URL = "https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/ressources/"
            + "leqg-ressources-" + DEFAULT_SHA1.substring(0, 12) + ".zip";
    public static final String DEFAULT_PROMPT = "<gold>Le pack LEQG ajoute le vrai talkie-walkie en 3D.</gold>"
            + " <gray>Sans lui, le talkie-walkie ressemble à un éclat d'écho.";

    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");
    private static final String SECTION = "pack-de-ressources";

    /** Le pack est à proposer (activé ET adresse et empreinte valides). */
    public boolean usable() {
        return enabled && problem == null;
    }

    /** Réglages par défaut (sans fichier). */
    public static ResourcePackSettings defaults() {
        return load(null, w -> {
        });
    }

    /**
     * Lit la section {@code pack-de-ressources} de config.yml.
     *
     * @param cfg  racine de config.yml (en production, avec les valeurs par défaut du jar), peut être null
     * @param warn reçoit chaque avertissement (en français, préfixé « config.yml : »)
     */
    public static ResourcePackSettings load(@Nullable ConfigurationSection cfg, Consumer<String> warn) {
        boolean enabled = bool(cfg, "actif", true, warn);
        boolean required = bool(cfg, "obligatoire", false, warn);
        String url = text(cfg, "url", DEFAULT_URL, warn).trim();
        String sha1 = text(cfg, "sha1", DEFAULT_SHA1, warn).trim().toLowerCase(Locale.ROOT);
        String prompt = text(cfg, "message", DEFAULT_PROMPT, warn);
        String problem = null;
        if (!isHttpUrl(url)) {
            problem = "« " + SECTION + ".url » n'est pas une adresse http(s) valide (« " + url + " »)";
        } else if (!SHA1.matcher(sha1).matches()) {
            problem = "« " + SECTION + ".sha1 » doit faire 40 caractères (chiffres et lettres de a à f), « " + sha1 + " » lu";
        }
        if (problem != null && enabled) {
            warn.accept("config.yml : " + problem + " — le pack de ressources n'est pas proposé aux joueurs");
        }
        return new ResourcePackSettings(enabled, url, sha1, required, prompt, problem);
    }

    static boolean isHttpUrl(String url) {
        try {
            URI u = new URI(url);
            String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            return (scheme.equals("https") || scheme.equals("http")) && u.getHost() != null && !u.getHost().isBlank();
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private static boolean bool(@Nullable ConfigurationSection cfg, String key, boolean def, Consumer<String> warn) {
        Object v = cfg == null ? null : cfg.get(SECTION + "." + key);
        if (v == null) {
            return def;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        warn.accept("config.yml : « " + SECTION + "." + key + " » doit valoir true ou false (« " + v + " » lu) — "
                + def + " utilisé");
        return def;
    }

    private static String text(@Nullable ConfigurationSection cfg, String key, String def, Consumer<String> warn) {
        Object v = cfg == null ? null : cfg.get(SECTION + "." + key);
        if (v == null) {
            return def;
        }
        if (v instanceof String s) {
            return s;
        }
        warn.accept("config.yml : « " + SECTION + "." + key + " » doit être un texte (entre guillemets) — valeur par"
                + " défaut utilisée");
        return def;
    }
}
