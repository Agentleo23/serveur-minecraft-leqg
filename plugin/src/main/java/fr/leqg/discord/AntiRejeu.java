package fr.leqg.discord;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Refuse les requêtes rejouées (DISCORD.md § 2.3) : heure de la requête à plus de 60 s de la nôtre, requête datée
 * d'avant le démarrage du module (les nonces vus sont perdus au redémarrage), nonce déjà vu dans les 120 dernières
 * secondes (au plus 10 000 gardés). Appelé seulement après un déchiffrement réussi. Sûr entre threads.
 */
final class AntiRejeu {

    static final long FENETRE_MS = 60_000;
    static final long GARDE_MS = 120_000;
    static final int MAX_NONCES = 10_000;

    enum Verdict { OK, HORLOGE, AVANT_DEMARRAGE, REJEU, PLEIN }

    private final long debut;
    /** nonce → heure de réception, dans l'ordre d'arrivée. */
    private final LinkedHashMap<String, Long> vus = new LinkedHashMap<>();

    /** @param debut démarrage du module (ms) : toute requête plus ancienne est refusée */
    AntiRejeu(long debut) {
        this.debut = debut;
    }

    long debut() {
        return debut;
    }

    synchronized Verdict verifier(long t, String nonce, long maintenant) {
        if (Math.abs(t - maintenant) > FENETRE_MS) {
            return Verdict.HORLOGE;
        }
        if (t < debut) {
            return Verdict.AVANT_DEMARRAGE;
        }
        Iterator<Map.Entry<String, Long>> it = vus.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() < maintenant - GARDE_MS) {
                it.remove();
            } else {
                break; // dans l'ordre d'arrivée : les suivants sont plus récents
            }
        }
        if (vus.containsKey(nonce)) {
            return Verdict.REJEU;
        }
        if (vus.size() >= MAX_NONCES) {
            return Verdict.PLEIN;
        }
        vus.put(nonce, maintenant);
        return Verdict.OK;
    }

    synchronized int taille() {
        return vus.size();
    }
}
