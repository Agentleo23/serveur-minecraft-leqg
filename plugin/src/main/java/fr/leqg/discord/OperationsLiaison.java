package fr.leqg.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * La liaison des comptes, côté API (livraison L2, docs/dev/DISCORD.md § 4 et § 14.8) : ops {@code lier},
 * {@code delier}, {@code admin-lier}, {@code admin-delier}, {@code liens}, et les mêmes gestes faits en jeu.
 *
 * <p>Appelée sur le THREAD PRINCIPAL (l'API y passe par {@code callSyncMethod}) ; la logique est testée avec un faux
 * monde ({@link Joueurs}). Seules écritures : le fichier des liens. Chaque liaison ou déliaison est notée dans le
 * journal comme événement {@code lien} / {@code delien} marqué {@code equipe: true} (pour le salon de l'équipe
 * seulement, jamais le salon public), et le joueur est prévenu en jeu (tout de suite, ou à sa prochaine connexion).</p>
 */
final class OperationsLiaison {

    private static final Pattern ID_DISCORD = Pattern.compile("\\d{15,22}");

    /** Qui demande, d'après le bot ({@code par} de la requête) : informatif, n'accorde aucun droit en soi. */
    record Par(String discord, String nom, boolean admin) {
        static Par de(@Nullable JsonObject o) {
            if (o == null) {
                return new Par("", "", false);
            }
            String d = texte(o, "discord");
            String n = texte(o, "nom");
            boolean a = o.get("admin") instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
            return new Par(d == null ? "" : d, n == null ? "" : nomDiscord(n), a);
        }
    }

    /** Un joueur déjà venu sur le serveur. */
    record Joueur(UUID uuid, String pseudo) {
    }

    /** Pourquoi prévenir le joueur en jeu. */
    enum Avis {
        /** Il a lié son compte lui-même (code). */
        LIE,
        /** Un admin a lié son compte. */
        LIE_PAR_ADMIN,
        /** Il a délié son compte depuis Discord. */
        DELIE_DEPUIS_DISCORD,
        /** Un admin a délié son compte. */
        DELIE_PAR_ADMIN
    }

    /** Ce dont la liaison a besoin du serveur (le vrai : DiscordModule ; les tests : un faux). */
    interface Joueurs {
        /** Un joueur déjà venu, par pseudo ou UUID (null : jamais venu, ou inconnu). */
        @Nullable Joueur trouver(String pseudoOuUuid);

        /** Prévient le joueur en jeu (maintenant s'il est connecté, sinon à sa prochaine connexion). */
        void prevenir(UUID uuid, Avis avis, String nomDiscord, String par);

        /** Les liens ont changé : les écrire (hors du thread principal). */
        void sauver();
    }

    private final Liens liens;
    private final CodesLiaison codes;
    private final Joueurs joueurs;
    private final BiConsumer<String, Object[]> evenement;
    private final BooleanSupplier modeSecurite;
    private final LongSupplier horloge;

    /**
     * @param evenement (type, clés et valeurs) → journal des événements ({@code EvenementsServeur.signaler})
     */
    OperationsLiaison(Liens liens, CodesLiaison codes, Joueurs joueurs, BiConsumer<String, Object[]> evenement,
                      BooleanSupplier modeSecurite, LongSupplier horloge) {
        this.liens = liens;
        this.codes = codes;
        this.joueurs = joueurs;
        this.evenement = evenement;
        this.modeSecurite = modeSecurite;
        this.horloge = horloge;
    }

    Liens liens() {
        return liens;
    }

    CodesLiaison codes() {
        return codes;
    }

    // ════════════════════════════════════════════════════════════
    //  Ops de l'API
    // ════════════════════════════════════════════════════════════

    /** {@code lier {code, discord, nom}} : le joueur tape sur Discord le code donné en jeu. */
    JsonObject lier(JsonObject args, Par par) {
        if (modeSecurite.getAsBoolean()) {
            return erreur("securite");
        }
        String discord = texte(args, "discord");
        String nom = texte(args, "nom");
        if (!idDiscordValide(discord) || nom == null) {
            return erreur("forme");
        }
        CodesLiaison.Verdict v = codes.verifier(texte(args, "code"), discord);
        if (v.refus() != null) {
            JsonObject e = erreur(switch (v.refus()) {
                case CODE -> "code";
                case TROP_ESSAIS -> "trop-d-essais";
                case BLOQUE -> "bloque";
            });
            if (v.reessayerA() > 0) {
                e.addProperty("reessayerA", v.reessayerA());
            }
            return e;
        }
        CodesLiaison.Code code = v.code();
        Liens.Lien existant = liens.parDiscord(discord);
        if (existant != null) {
            JsonObject e = erreur(existant.uuid().equals(code.uuid()) ? "deja-lie-a-ce-compte" : "deja-lie");
            e.addProperty("pseudo", existant.pseudo());
            return e;
        }
        if (liens.parUuid(code.uuid()) != null) {
            return erreur("compte-deja-lie");
        }
        Liens.Lien l = new Liens.Lien(code.uuid(), code.pseudo(), discord, nomDiscord(nom), horloge.getAsLong(), "");
        if (liens.lier(l) != Liens.Issue.LIE) {
            return erreur("deja-lie");
        }
        codes.consommer(code);
        joueurs.sauver();
        signalerLien(l, null);
        joueurs.prevenir(l.uuid(), Avis.LIE, l.nomDiscord(), "");
        return ok(l);
    }

    /** {@code delier {discord}} : le joueur délie son propre compte depuis Discord. */
    JsonObject delier(JsonObject args, Par par) {
        if (modeSecurite.getAsBoolean()) {
            return erreur("securite");
        }
        String discord = texte(args, "discord");
        if (!idDiscordValide(discord)) {
            return erreur("forme");
        }
        Liens.Lien l = liens.delierDiscord(discord);
        if (l == null) {
            return erreur("pas-lie");
        }
        joueurs.sauver();
        signalerDelien(l, "discord", null);
        joueurs.prevenir(l.uuid(), Avis.DELIE_DEPUIS_DISCORD, l.nomDiscord(), "");
        return ok(l);
    }

    /**
     * {@code admin-lier {discord, nom, joueur}} : un administrateur Discord lie lui-même un compte, sans code (§ 11 bis
     * point 8), même joueur hors ligne s'il est déjà venu. Le bot n'envoie cette op que pour un administrateur
     * ({@code par.admin}) ; le joueur est prévenu, l'événement va au salon de l'équipe.
     */
    JsonObject adminLier(JsonObject args, Par par) {
        if (!par.admin()) {
            return erreur("admin");
        }
        if (modeSecurite.getAsBoolean()) {
            return erreur("securite");
        }
        String discord = texte(args, "discord");
        String nom = texte(args, "nom");
        String qui = texte(args, "joueur");
        if (!idDiscordValide(discord) || nom == null || qui == null || qui.isBlank()) {
            return erreur("forme");
        }
        Joueur j = joueurs.trouver(qui.strip());
        if (j == null) {
            return erreur("joueur-inconnu");
        }
        Liens.Lien existant = liens.parDiscord(discord);
        if (existant != null) {
            JsonObject e = erreur(existant.uuid().equals(j.uuid()) ? "deja-lie-a-ce-compte" : "deja-lie");
            e.addProperty("pseudo", existant.pseudo());
            return e;
        }
        Liens.Lien autre = liens.parUuid(j.uuid());
        if (autre != null) {
            JsonObject e = erreur("compte-deja-lie");
            e.addProperty("discord", autre.discord());
            e.addProperty("nomDiscord", autre.nomDiscord());
            return e;
        }
        String auteur = auteur(par);
        Liens.Lien l = new Liens.Lien(j.uuid(), j.pseudo(), discord, nomDiscord(nom), horloge.getAsLong(), auteur);
        if (liens.lier(l) != Liens.Issue.LIE) {
            return erreur("deja-lie");
        }
        codes.annuler(j.uuid());
        joueurs.sauver();
        signalerLien(l, auteur);
        joueurs.prevenir(l.uuid(), Avis.LIE_PAR_ADMIN, l.nomDiscord(), auteur);
        return ok(l);
    }

    /** {@code admin-delier {discord} | {joueur}} : un administrateur Discord délie un compte. */
    JsonObject adminDelier(JsonObject args, Par par) {
        if (!par.admin()) {
            return erreur("admin");
        }
        if (modeSecurite.getAsBoolean()) {
            return erreur("securite");
        }
        String discord = texte(args, "discord");
        String qui = texte(args, "joueur");
        Liens.Lien l;
        if (discord != null) {
            if (!idDiscordValide(discord)) {
                return erreur("forme");
            }
            l = liens.parDiscord(discord);
        } else if (qui != null && !qui.isBlank()) {
            l = trouverLien(qui.strip());
        } else {
            return erreur("forme");
        }
        if (l == null) {
            return erreur("pas-lie");
        }
        String auteur = auteur(par);
        return delierParAdmin(l, auteur);
    }

    /** {@code liens} : tous les liens (le bot resynchronise sa copie ; le plugin fait foi). */
    JsonObject listeLiens() {
        JsonObject o = new JsonObject();
        JsonArray a = new JsonArray();
        for (Liens.Lien l : liens.tous()) {
            a.add(enJson(l));
        }
        o.add("liens", a);
        o.addProperty("maj", liens.maj());
        return o;
    }

    // ════════════════════════════════════════════════════════════
    //  Les mêmes gestes, en jeu
    // ════════════════════════════════════════════════════════════

    /** {@code /discord delier} : le joueur délie son compte en jeu. @return le lien retiré, ou null */
    @Nullable Liens.Lien delierEnJeu(UUID uuid) {
        Liens.Lien l = liens.delierUuid(uuid);
        if (l != null) {
            joueurs.sauver();
            signalerDelien(l, "jeu", null);
        }
        return l;
    }

    /** {@code leqg discord delier <pseudo>} (console ou admin en jeu). @return le lien retiré, ou null */
    @Nullable Liens.Lien delierParAdminEnJeu(String qui, String auteur) {
        Liens.Lien l = trouverLien(qui);
        if (l == null) {
            return null;
        }
        delierParAdmin(l, auteur);
        return l;
    }

    private JsonObject delierParAdmin(Liens.Lien l, String auteur) {
        if (liens.delierUuid(l.uuid()) == null) {
            return erreur("pas-lie");
        }
        joueurs.sauver();
        signalerDelien(l, "admin", auteur);
        joueurs.prevenir(l.uuid(), Avis.DELIE_PAR_ADMIN, l.nomDiscord(), auteur);
        return ok(l);
    }

    /**
     * Le lien d'un joueur désigné par son UUID ou son pseudo. Le pseudo ACTUEL (celui que le serveur connaît) passe
     * avant celui retenu dans le lien : si un joueur lié a changé de pseudo et qu'un autre a pris l'ancien, c'est bien
     * le joueur qui porte ce pseudo aujourd'hui qui est désigné (le pseudo d'un lien n'est mis à jour qu'à la
     * connexion). Le pseudo retenu ne sert qu'en dernier recours (joueur inconnu du serveur).
     */
    private @Nullable Liens.Lien trouverLien(String qui) {
        try {
            return liens.parUuid(UUID.fromString(qui));
        } catch (IllegalArgumentException e) {
            // un pseudo
        }
        Joueur j = joueurs.trouver(qui);
        if (j != null) {
            return liens.parUuid(j.uuid());
        }
        return liens.parPseudo(qui);
    }

    // ════════════════════════════════════════════════════════════
    //  Événements (salon de l'équipe seulement)
    // ════════════════════════════════════════════════════════════

    private void signalerLien(Liens.Lien l, @Nullable String auteur) {
        evenement.accept("lien", new Object[]{"uuid", l.uuid().toString(), "joueur", l.pseudo(), "discord", l.discord(),
                "nomDiscord", l.nomDiscord(), "admin", auteur != null ? Boolean.TRUE : Boolean.FALSE, "par", auteur,
                "equipe", Boolean.TRUE});
    }

    /** @param origine « jeu » (le joueur en jeu), « discord » (le joueur sur Discord), « admin » */
    private void signalerDelien(Liens.Lien l, String origine, @Nullable String auteur) {
        evenement.accept("delien", new Object[]{"uuid", l.uuid().toString(), "joueur", l.pseudo(), "discord", l.discord(),
                "nomDiscord", l.nomDiscord(), "origine", origine, "par", auteur, "equipe", Boolean.TRUE});
    }

    // ════════════════════════════════════════════════════════════
    //  Outils
    // ════════════════════════════════════════════════════════════

    /** « Léo (Discord) » : l'admin Discord qui a fait le geste (son nom d'utilisateur unique). */
    static String auteur(Par par) {
        return (par.nom().isBlank() ? "un admin" : par.nom()) + " (Discord)";
    }

    static boolean idDiscordValide(@Nullable String s) {
        return s != null && ID_DISCORD.matcher(s).matches();
    }

    /** Un nom venu de Discord, rendu sûr à garder : sans caractères de contrôle, 40 caractères au plus. */
    static String nomDiscord(String s) {
        String n = s.replaceAll("[\\p{Cntrl}\\p{Cf}]", "").strip();
        return n.length() > 40 ? n.substring(0, 40) : n;
    }

    static @Nullable String texte(@Nullable JsonObject o, String cle) {
        if (o == null) {
            return null;
        }
        JsonElement e = o.get(cle);
        return e instanceof JsonPrimitive p && p.isString() ? p.getAsString() : null;
    }

    static JsonObject erreur(String code) {
        JsonObject o = new JsonObject();
        o.addProperty("erreur", code);
        return o;
    }

    static JsonObject enJson(Liens.Lien l) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", l.uuid().toString());
        o.addProperty("pseudo", l.pseudo());
        o.addProperty("discord", l.discord());
        o.addProperty("nomDiscord", l.nomDiscord());
        o.addProperty("depuis", l.depuis());
        if (!l.par().isEmpty()) {
            o.addProperty("par", l.par());
        }
        return o;
    }

    private static JsonObject ok(Liens.Lien l) {
        JsonObject o = enJson(l);
        o.addProperty("ok", true);
        return o;
    }

    /** Pour les tests. */
    static List<String> ops() {
        return List.of("lier", "delier", "admin-lier", "admin-delier", "liens");
    }
}
