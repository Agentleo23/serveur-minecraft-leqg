package fr.leqg.discord;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Anti-force brute (DISCORD.md § 2.3) : 20 échecs (déchiffrement, horloge, op inconnue) par adresse IP en une minute
 * → l'adresse est ignorée 10 minutes (réponse 404 sans rien lire). Au plus 10 000 adresses suivies. Sûr entre threads.
 */
final class AntiForceBrute {

    static final int MAX_ECHECS = 20;
    static final long FENETRE_MS = 60_000;
    static final long BLOCAGE_MS = 10 * 60_000;
    static final int MAX_ADRESSES = 10_000;

    private static final class Suivi {
        long debutFenetre;
        int echecs;
        long bloqueeJusqua;
    }

    private final LinkedHashMap<String, Suivi> suivis = new LinkedHashMap<>(16, 0.75f, true);

    /** L'adresse est-elle ignorée en ce moment ? */
    synchronized boolean bloquee(String ip, long maintenant) {
        Suivi s = suivis.get(ip);
        return s != null && s.bloqueeJusqua > maintenant;
    }

    /**
     * Note un échec. @return true si l'adresse vient d'être bloquée (pour l'écrire une seule fois dans le journal du
     * serveur)
     */
    synchronized boolean echec(String ip, long maintenant) {
        Suivi s = suivis.computeIfAbsent(ip, k -> new Suivi());
        if (s.bloqueeJusqua > maintenant) {
            return false;
        }
        if (maintenant - s.debutFenetre > FENETRE_MS) {
            s.debutFenetre = maintenant;
            s.echecs = 0;
        }
        s.echecs++;
        boolean bloque = s.echecs >= MAX_ECHECS;
        if (bloque) {
            s.bloqueeJusqua = maintenant + BLOCAGE_MS;
            s.echecs = 0;
        }
        if (suivis.size() > MAX_ADRESSES) {
            // les moins récemment vues partent d'abord (sauf celles qui sont bloquées)
            Iterator<Map.Entry<String, Suivi>> it = suivis.entrySet().iterator();
            while (suivis.size() > MAX_ADRESSES && it.hasNext()) {
                if (it.next().getValue().bloqueeJusqua <= maintenant) {
                    it.remove();
                }
            }
        }
        return bloque;
    }

    /** Les adresses bloquées en ce moment, avec leur fin de blocage. */
    synchronized List<Map.Entry<String, Long>> bloquees(long maintenant) {
        List<Map.Entry<String, Long>> l = new ArrayList<>();
        for (Map.Entry<String, Suivi> e : suivis.entrySet()) {
            if (e.getValue().bloqueeJusqua > maintenant) {
                l.add(Map.entry(e.getKey(), e.getValue().bloqueeJusqua));
            }
        }
        return l;
    }

    /** Lève tous les blocages (leqg discord debloquer). @return combien l'étaient */
    synchronized int toutDebloquer(long maintenant) {
        int n = 0;
        for (Suivi s : suivis.values()) {
            if (s.bloqueeJusqua > maintenant) {
                n++;
            }
            s.bloqueeJusqua = 0;
            s.echecs = 0;
        }
        return n;
    }
}
