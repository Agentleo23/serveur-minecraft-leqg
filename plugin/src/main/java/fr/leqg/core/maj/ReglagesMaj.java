package fr.leqg.core.maj;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Réglages de la mise à jour automatique (config.yml, section « maj »), bornés. Pour les bancs de test, trois
 * propriétés Java passent devant config.yml (jamais utilisées sur le vrai serveur) : {@code leqg.maj.auto},
 * {@code leqg.maj.url} et {@code leqg.maj.delai-secondes} (délai avant le redémarrage d'un serveur vide, et avant la
 * première vérification).
 *
 * @param auto           la mise à jour automatique est en marche
 * @param url            adresse du manifeste
 * @param heures         une vérification toutes les {@code heures} heures (1 à 168)
 * @param mode           quand redémarrer tout seul
 * @param heureNuit      heure (0 à 23, heure de Paris) du mode « nuit »
 * @param delaiSecondes  le serveur doit être vide depuis ce temps avant de redémarrer
 * @param source         d'où vient {@code auto}/{@code url} quand ce n'est pas config.yml (banc de test), sinon vide
 */
public record ReglagesMaj(boolean auto, String url, int heures, Mode mode, int heureNuit, long delaiSecondes,
                          String source) {

    /** Adresse du manifeste publié avec chaque pack (dépôt public). */
    public static final String URL_DEFAUT =
            "https://raw.githubusercontent.com/Agentleo23/serveur-minecraft-leqg/claude/peaceful-wright-kgx9pd/dist/maj/derniere.json";
    public static final int HEURES_DEFAUT = 3;
    public static final int HEURE_NUIT_DEFAUT = 5;
    public static final long DELAI_DEFAUT = 60;

    /** Quand redémarrer tout seul pour mettre la nouvelle version en place. */
    public enum Mode {
        /** Dès que plus personne ne joue (valeur vide, par défaut). */
        DES_QUE_VIDE(""),
        /** Seulement pendant l'heure de nuit choisie, si plus personne ne joue. */
        NUIT("nuit"),
        /** Jamais tout seul : les admins sont prévenus, {@code leqg maj installer} quand ils veulent. */
        JAMAIS("jamais");

        private final String mot;

        Mode(String mot) {
            this.mot = mot;
        }

        public String mot() {
            return mot;
        }
    }

    /** Lit la section « maj » de config.yml (null = absente : valeurs par défaut) ; chaque souci va à {@code warn}. */
    public static ReglagesMaj lire(@Nullable ConfigurationSection s, Consumer<String> warn) {
        boolean auto = true;
        String url = URL_DEFAUT;
        int heures = HEURES_DEFAUT;
        Mode mode = Mode.DES_QUE_VIDE;
        int nuit = HEURE_NUIT_DEFAUT;
        if (s != null) {
            Object a = s.get("auto");
            if (a instanceof Boolean b) {
                auto = b;
            } else if (a != null) {
                warn.accept("config.yml : « maj.auto » doit être true ou false — true utilisé");
            }
            Object u = s.get("url");
            if (u instanceof String t && !t.isBlank()) {
                if (Telechargeur.adresseManifesteValide(t.strip())) {
                    url = t.strip();
                } else {
                    warn.accept("config.yml : « maj.url » doit commencer par https:// — adresse par défaut utilisée");
                }
            } else if (u != null && !(u instanceof String)) {
                warn.accept("config.yml : « maj.url » doit être un texte — adresse par défaut utilisée");
            }
            Object h = s.get("verifier-toutes-les-heures");
            if (h instanceof Number n) {
                heures = n.intValue();
                if (heures < 1 || heures > 168) {
                    warn.accept("config.yml : « maj.verifier-toutes-les-heures » = " + heures + " : de 1 à 168 — "
                            + Math.max(1, Math.min(168, heures)) + " utilisé");
                    heures = Math.max(1, Math.min(168, heures));
                }
            } else if (h != null) {
                warn.accept("config.yml : « maj.verifier-toutes-les-heures » doit être un nombre d'heures — "
                        + HEURES_DEFAUT + " utilisé");
            }
            Object r = s.get("redemarrer");
            if (r != null) {
                Mode m = mode(r);
                if (m == null) {
                    warn.accept("config.yml : « maj.redemarrer » = « " + r + " » : laisse vide (dès que le serveur est"
                            + " vide), ou mets « nuit » ou « jamais » — vide utilisé");
                } else {
                    mode = m;
                }
            }
            Object hn = s.get("heure-nuit");
            if (hn instanceof Number n && n.intValue() >= 0 && n.intValue() <= 23) {
                nuit = n.intValue();
            } else if (hn != null) {
                warn.accept("config.yml : « maj.heure-nuit » doit être une heure de 0 à 23 — " + HEURE_NUIT_DEFAUT
                        + " utilisé");
            }
        }
        long delai = DELAI_DEFAUT;
        String source = "";
        String pa = System.getProperty("leqg.maj.auto");
        if (pa != null) {
            auto = Boolean.parseBoolean(pa.strip());
            source = "-Dleqg.maj.auto=" + pa.strip();
        }
        String pu = System.getProperty("leqg.maj.url");
        if (pu != null && Telechargeur.adresseManifesteValide(pu.strip())) {
            url = pu.strip(); // « source » ne dit que d'où vient « auto » (c'est ce qu'on affiche quand elle est coupée)
        }
        String pd = System.getProperty("leqg.maj.delai-secondes");
        if (pd != null) {
            try {
                delai = Math.max(1, Math.min(3600, Long.parseLong(pd.strip())));
            } catch (NumberFormatException ignored) {
                // valeur par défaut
            }
        }
        return new ReglagesMaj(auto, url, heures, mode, nuit, delai, source);
    }

    /** « » / « nuit » / « jamais » (et quelques façons de l'écrire) ; null si inconnu. */
    static @Nullable Mode mode(Object v) {
        if (!(v instanceof String s)) {
            return null;
        }
        String t = s.strip().toLowerCase(Locale.ROOT);
        return switch (t) {
            case "", "vide", "auto", "des-que-vide", "dès-que-vide" -> Mode.DES_QUE_VIDE;
            case "nuit", "la-nuit" -> Mode.NUIT;
            case "jamais", "non", "manuel" -> Mode.JAMAIS;
            default -> null;
        };
    }
}
