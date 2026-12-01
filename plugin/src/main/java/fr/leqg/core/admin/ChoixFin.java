package fr.leqg.core.admin;

import fr.leqg.core.moderation.Temps;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lecture des arguments (logique pure, testée) de {@code leqg maintenance} et du choix de la fin de
 * {@code leqg redemarrer}.
 *
 * <p><b>leqg maintenance</b> {@code <durée|indeterminee> [rester|redemarrer|arreter [compte à rebours]] [raison]} :
 * la durée vient d'abord (« 30m », « 1h », « 2 heures », « indeterminee ») ; puis, facultatif, ce que fait le serveur
 * (« rester » par défaut : il reste allumé, seuls les ops et les autorisés restent) ; après « redemarrer » ou
 * « arreter », un compte à rebours facultatif écrit avec son unité (« 30s », « 5m » ; 1 minute sinon) ; le reste est la
 * raison. Sans durée devant, « arreter » est refusé (on le confondrait avec « lever la maintenance »).</p>
 *
 * <p><b>leqg redemarrer</b> {@code <durée> [redemarrer|arreter|maintenance [durée]] [raison]} : seul le PREMIER mot
 * après la durée du compte à rebours est lu comme le choix de la fin. Une raison qui commence par l'un de ces mots
 * s'écrit donc après le choix : {@code leqg redemarrer 10m redemarrer arrêt des fermes}. Après « maintenance », une
 * durée facultative (« 1h », « 30m », « indeterminee » ; indéterminée sinon).</p>
 */
public final class ChoixFin {

    private ChoixFin() {
    }

    /** Ce que fait le serveur quand la maintenance commence (choix de {@code leqg maintenance} et du menu). */
    public enum Action {
        RESTER, REDEMARRER, ARRETER
    }

    /** Compte à rebours par défaut avant « redémarrer » ou « arrêter » en maintenance (menu et texte). */
    static final long COMPTE_DEFAUT = 60;

    /**
     * {@code leqg maintenance …} lu.
     *
     * @param duree  durée de la maintenance en secondes, 0 = indéterminée
     * @param compte compte à rebours avant le redémarrage ou l'arrêt (secondes ; inutilisé pour {@link Action#RESTER})
     */
    record Maintenance(long duree, Action action, long compte, String raison) {
    }

    /**
     * La fin choisie dans {@code leqg redemarrer <durée> …}.
     *
     * @param fin         null = celle de config.yml (redemarrage.fin)
     * @param maintenance durée de la maintenance si {@code fin} est MAINTENANCE (0 = indéterminée), sinon -1
     */
    record FinRedemarrage(RestartCountdown.End fin, long maintenance, String raison) {
    }

    /** Un texte d'arguments refusé : le message (MiniMessage) dit pourquoi et donne un exemple. */
    static final class Refus extends IllegalArgumentException {
        Refus(String message) {
            super(message);
        }
    }

    private static final Pattern AVEC_UNITE = Pattern.compile("\\d+[a-z].*");

    /** Minuscules, sans accents (é è ê ë à â î ï ô û ç). */
    static String mot(String s) {
        String t = s == null ? "" : s.strip().toLowerCase(Locale.ROOT);
        return t.replace('é', 'e').replace('è', 'e').replace('ê', 'e').replace('ë', 'e').replace('à', 'a')
                .replace('â', 'a').replace('î', 'i').replace('ï', 'i').replace('ô', 'o').replace('û', 'u').replace('ç', 'c');
    }

    /** Le mot désigne une action de {@code leqg maintenance}, sinon null. */
    public static @Nullable Action action(String s) {
        return switch (mot(s)) {
            case "rester", "reste", "allume", "rester-allume", "liste-blanche", "listeblanche", "whitelist" -> Action.RESTER;
            case "redemarrer", "redemarrage", "redemarre", "relancer", "restart" -> Action.REDEMARRER;
            case "arreter", "arret", "arrete", "eteindre", "stop" -> Action.ARRETER;
            default -> null;
        };
    }

    /** Le mot désigne une fin de {@code leqg redemarrer}, sinon null. */
    static RestartCountdown.End fin(String s) {
        return switch (mot(s)) {
            case "redemarrer", "redemarrage", "redemarre", "relancer", "restart" -> RestartCountdown.End.REDEMARRAGE;
            case "arreter", "arret", "arrete", "eteindre", "stop" -> RestartCountdown.End.ARRET;
            case "maintenance" -> RestartCountdown.End.MAINTENANCE;
            default -> null;
        };
    }

    /**
     * Une durée de maintenance au début de {@code args[from…]} : « 30m », « 1h30 », « indeterminee », ou en deux mots
     * (« 2 heures »).
     *
     * @return {secondes (0 = indéterminée), indice du mot suivant}, ou null s'il n'y en a pas
     */
    static long @Nullable [] duree(String[] args, int from) {
        if (from >= args.length) {
            return null;
        }
        if (from + 1 < args.length && args[from].chars().allMatch(Character::isDigit)
                && !args[from].isEmpty() && args[from + 1].chars().allMatch(Character::isLetter)) {
            long d2 = Temps.parseSecondes(args[from] + " " + args[from + 1]);
            if (d2 != Temps.INVALIDE) {
                return new long[]{d2, from + 2};
            }
        }
        long d = Temps.parseSecondes(args[from]);
        return d == Temps.INVALIDE ? null : new long[]{d, from + 1};
    }

    static String reste(String[] args, int from) {
        return from >= args.length ? "" : String.join(" ", Arrays.copyOfRange(args, from, args.length)).strip();
    }

    /**
     * Lit {@code leqg maintenance <durée|indeterminee> [action [compte]] [raison]}.
     *
     * @throws Refus si la durée manque ou si le compte à rebours est hors limites
     */
    static Maintenance lireMaintenance(String[] args) {
        int i = 0;
        if (args.length > 0 && mot(args[0]).equals("on")) {
            i = 1;
        }
        long[] d = duree(args, i);
        if (d == null) {
            String premier = i < args.length ? args[i] : "";
            if (action(premier) == Action.ARRETER) {
                throw new Refus("<red>Donne d'abord la durée de la maintenance.</red> <gray>Pour <white>lever</white> la"
                        + " maintenance : <white>leqg maintenance off</white>. Pour arrêter le serveur en maintenance :"
                        + " <white>leqg maintenance 1h arreter</white> (ou <white>indeterminee arreter</white>).");
            }
            throw new Refus("<red>Durée non comprise : <white>" + echapper(premier) + "</white>.</red> <gray>Exemples :"
                    + " <white>leqg maintenance 30m</white>, <white>leqg maintenance 1h redemarrer mise à jour</white>,"
                    + " <white>leqg maintenance indeterminee arreter</white>.");
        }
        i = (int) d[1];
        Action a = Action.RESTER;
        long compte = COMPTE_DEFAUT;
        if (i < args.length && action(args[i]) != null) {
            a = action(args[i]);
            i++;
            if (a != Action.RESTER && i < args.length && AVEC_UNITE.matcher(mot(args[i])).matches()) {
                long c = RestartTime.parseSeconds(args[i]);
                if (c != RestartTime.INVALID) {
                    if (c < 1 || c > RestartTime.MAX_SECONDS) {
                        throw new Refus("<red>Le compte à rebours va de 1 seconde à 24 heures.</red> <gray>Exemple :"
                                + " <white>leqg maintenance 1h redemarrer 5m</white>.");
                    }
                    compte = c;
                    i++;
                }
            }
        }
        return new Maintenance(d[0], a, compte, reste(args, i));
    }

    /**
     * Lit le choix de la fin dans les arguments de {@code leqg redemarrer} qui suivent la durée du compte à rebours
     * (à partir de {@code from}) : seul le premier mot compte.
     */
    static FinRedemarrage lireFin(String[] args, int from) {
        if (from >= args.length) {
            return new FinRedemarrage(null, -1, "");
        }
        RestartCountdown.End f = fin(args[from]);
        if (f == null) {
            return new FinRedemarrage(null, -1, reste(args, from));
        }
        int i = from + 1;
        long m = -1;
        if (f == RestartCountdown.End.MAINTENANCE) {
            m = 0;
            long[] d = duree(args, i);
            if (d != null) {
                m = d[0];
                i = (int) d[1];
            }
        }
        return new FinRedemarrage(f, m, reste(args, i));
    }

    private static String echapper(String s) {
        return s.replace("<", "\\<");
    }
}
