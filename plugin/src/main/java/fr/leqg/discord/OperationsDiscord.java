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
 * <p>2.5.0 (livraison L1, les logs) : {@code etat} et {@code evenements}. Les ops prévues pour plus tard (liaison,
 * stats, inventaire, fiche) répondent {@code {"erreur":"inconnue"}} sans compter comme un échec ; toute autre op
 * aussi, mais elle compte comme un échec pour l'anti-force brute.</p>
 *
 * <p>Appelée sur les fils de l'API : ne lit que des copies publiées par le thread principal et le journal (sûr entre
 * threads).</p>
 */
final class OperationsDiscord {

    /** Ops prévues pour les livraisons L2 à L4 (pas encore là). */
    static final Set<String> A_VENIR = Set.of("liens", "lier", "delier", "stats", "stats-tous", "inventaire", "fiche");

    /** La réponse en clair, et si la requête compte comme un échec (op jamais prévue). */
    record Resultat(JsonObject json, boolean echec) {
    }

    private final Supplier<JsonObject> etat;
    private final JournalEvenements journal;
    private final LongConsumer surDepuis;

    /**
     * @param etat      l'état publié chaque seconde par le thread principal (jamais modifié après publication)
     * @param surDepuis appelé avec le {@code depuis} de chaque demande d'événements (pour « en attente » du diag)
     */
    OperationsDiscord(Supplier<JsonObject> etat, JournalEvenements journal, LongConsumer surDepuis) {
        this.etat = etat;
        this.journal = journal;
        this.surDepuis = surDepuis;
    }

    Resultat traiter(String op, JsonObject args, long maintenant) {
        switch (op == null ? "" : op) {
            case "etat" -> {
                JsonObject e = etat.get();
                JsonObject o = e == null ? new JsonObject() : e.deepCopy();
                o.addProperty("maintenant", maintenant);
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
                return new Resultat(o, !A_VENIR.contains(op));
            }
        }
    }
}
