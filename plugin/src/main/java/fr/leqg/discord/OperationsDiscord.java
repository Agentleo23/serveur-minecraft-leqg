package fr.leqg.discord;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Set;
import java.util.function.LongConsumer;
import java.util.function.Supplier;

/**
 * La liste FERMÉE des opérations que le bot peut demander (DISCORD.md § 2.3). Aucune n'exécute de commande, ne
 * change un réglage, ne sanctionne, ne téléporte ni ne donne d'objet ; ajouter une op = une nouvelle version du
 * plugin, relue (jamais d'op générique).
 *
 * <p>2.5.0 (livraison L1, les logs) : {@code etat} et {@code evenements}. 2.5.1 (L2, liaison et stats) : {@code liens},
 * {@code lier}, {@code delier}, {@code admin-lier}, {@code admin-delier}, {@code stats}, {@code stats-tous}. 2.5.3 (L4, admins) : {@code inventaire}, {@code fiche}.
 * Toute autre op répond {@code {"erreur":"inconnue"}} et compte comme un échec pour l'anti-force brute.</p>
 *
 * <p>Appelée sur les fils de l'API : ne lit que des copies publiées par le thread principal et le journal (sûr entre
 * threads).</p>
 */
final class OperationsDiscord {

    /** Ops prévues plus tard (aucune pour l'instant) : elles répondent « inconnue » sans compter comme un échec. */
    static final Set<String> A_VENIR = Set.of();

    /**
     * Les ops servies par {@link Extensions} : L2 (2.5.1) liaison et stats, puis L4 (2.5.3) {@code inventaire} et
     * {@code fiche} (admins seulement).
     */
    static final java.util.List<String> L2 = java.util.List.of("liens", "lier", "delier", "admin-lier", "admin-delier",
            "stats", "stats-tous", "inventaire", "fiche");

    /** Les ops L2 : liaison des comptes et stats (le module, qui passe par le thread principal quand il le faut). */
    interface Extensions {
        JsonObject traiter(String op, JsonObject args, OperationsLiaison.Par par, long maintenant);
    }

    /** La réponse en clair, et si la requête compte comme un échec (op jamais prévue). */
    record Resultat(JsonObject json, boolean echec) {
    }

    private final Supplier<JsonObject> etat;
    private final JournalEvenements journal;
    private final LongConsumer surDepuis;
    private final @org.jetbrains.annotations.Nullable Extensions extensions;

    /**
     * @param etat      l'état publié chaque seconde par le thread principal (jamais modifié après publication)
     * @param surDepuis appelé avec le {@code depuis} de chaque demande d'événements (pour « en attente » du diag)
     */
    OperationsDiscord(Supplier<JsonObject> etat, JournalEvenements journal, LongConsumer surDepuis) {
        this(etat, journal, surDepuis, null);
    }

    OperationsDiscord(Supplier<JsonObject> etat, JournalEvenements journal, LongConsumer surDepuis,
                      @org.jetbrains.annotations.Nullable Extensions extensions) {
        this.etat = etat;
        this.journal = journal;
        this.surDepuis = surDepuis;
        this.extensions = extensions;
    }

    Resultat traiter(String op, JsonObject args, long maintenant) {
        return traiter(op, args, null, maintenant);
    }

    Resultat traiter(String op, JsonObject args, @org.jetbrains.annotations.Nullable JsonObject par, long maintenant) {
        if (op != null && extensions != null && L2.contains(op)) {
            return new Resultat(extensions.traiter(op, args == null ? new JsonObject() : args,
                    OperationsLiaison.Par.de(par), maintenant), false);
        }
        switch (op == null ? "" : op) {
            case "etat" -> {
                JsonObject e = etat.get();
                JsonObject o = e == null ? new JsonObject() : e.deepCopy();
                o.addProperty("maintenant", maintenant);
                com.google.gson.JsonArray ops = new com.google.gson.JsonArray();
                ops.add("etat");
                ops.add("evenements");
                if (extensions != null) {
                    L2.forEach(ops::add);
                }
                o.add("ops", ops);
                return new Resultat(o, false);
            }
            case "evenements" -> {
                long depuis = 0;
                JsonElement d = args == null ? null : args.get("depuis");
                if (d instanceof JsonPrimitive p && p.isNumber()) {
                    try {
                        depuis = Math.max(0, p.getAsBigDecimal().longValue());
                    } catch (NumberFormatException e) {
                        depuis = 0;
                    }
                }
                surDepuis.accept(depuis);
                return new Resultat(JournalEvenements.enJson(journal.depuis(depuis)), false);
            }
            default -> {
                JsonObject o = new JsonObject();
                o.addProperty("erreur", "inconnue");
                return new Resultat(o, !A_VENIR.contains(op) && !L2.contains(op));
            }
        }
    }
}
