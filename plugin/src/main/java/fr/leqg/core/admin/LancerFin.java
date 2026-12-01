package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.moderation.Maintenance;
import fr.leqg.core.moderation.Moderation;
import fr.leqg.core.moderation.Temps;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Ce que font les choix de {@code leqg maintenance} et de {@code leqg redemarrer} (commandes et menus) : mêmes actions,
 * mêmes réponses à l'admin, que la demande vienne du chat, de la console ou d'un bouton.
 */
final class LancerFin {

    private LancerFin() {
    }

    /** « 1 heure », « durée indéterminée ». */
    static String nomDuree(long secondes) {
        return secondes <= 0 ? "durée indéterminée" : Temps.enLettres(secondes);
    }

    /** Le « / » devant les commandes rappelées : en jeu oui, dans la console non. */
    static String slash(CommandSender s) {
        return s instanceof Player ? "/" : "";
    }

    /**
     * {@code leqg maintenance <durée> <action>} : rester allumé (maintenance tout de suite, comme /maintenance), ou
     * compte à rebours puis redémarrage / arrêt en maintenance.
     */
    static void maintenance(LeqgPlugin plugin, RestartCountdown countdown, CommandSender s, ChoixFin.Maintenance m) {
        Moderation mod = plugin.moderation();
        if (mod == null) {
            plugin.msg().send(s, "<red>La modération n'a pas démarré : maintenance impossible</red> <gray>(voir"
                    + " <white>leqg diag</white>).");
            return;
        }
        Maintenance mt = mod.maintenance();
        String auteur = Moderation.auteur(s);
        String nom = nomDuree(m.duree());
        if (m.action() == ChoixFin.Action.RESTER) {
            if (countdown.isActive() && !countdown.plan().arreteLeServeur()) {
                // un « … puis maintenance » en attente n'a plus lieu d'être ; pas d'annonce « annulée : on continue
                // de jouer ! » juste avant celle de la maintenance qui commence
                countdown.remplacerSansAnnonce(auteur, "la maintenance commence tout de suite");
            }
            boolean deja = mt.active();
            mt.activer(m.duree(), m.raison(), auteur);
            plugin.msg().send(s, (deja ? "<green>✔ Maintenance mise à jour" : "<green>✔ Maintenance activée")
                            + "</green> <gray>(<d>). Le serveur reste allumé : seuls les ops<a> restent ; <white><sl>maintenance"
                            + " off</white> pour rouvrir.", Msg.p("d", mt.descriptionCourte()), Msg.p("sl", slash(s)),
                    Msg.p("a", mt.autorises().isEmpty() ? ""
                            : " et " + TextUtil.count(mt.autorises().size(), "joueur autorisé", "joueurs autorisés")));
            return;
        }
        RestartCountdown.End end = m.action() == ChoixFin.Action.ARRETER ? RestartCountdown.End.ARRET
                : RestartCountdown.End.REDEMARRAGE;
        lancer(plugin, countdown, s, m.compte(), m.raison(), new RestartCountdown.Plan(end, m.duree()));
    }

    /** Lance (ou remplace) le compte à rebours avec cette fin, et l'explique à l'admin. */
    static void lancer(LeqgPlugin plugin, RestartCountdown countdown, CommandSender s, long secondes, String raison,
                       RestartCountdown.Plan plan) {
        if (plan.avecMaintenance() && plugin.moderation() == null) {
            plugin.msg().send(s, "<red>La modération n'a pas démarré : maintenance impossible</red> <gray>(voir"
                    + " <white>leqg diag</white>).");
            return;
        }
        String r = raison == null ? "" : raison.strip();
        if (r.length() > RestartSubcommand.MAX_REASON) {
            r = r.substring(0, RestartSubcommand.MAX_REASON);
        }
        long previous = countdown.start(secondes, r, s instanceof Player p ? p.getName() : "la console", plan);
        plugin.msg().send(s, "<green>✔ Compte à rebours lancé : <white><etat></white>.</green> <gray>Annuler : <white>"
                + slash(s) + "leqg redemarrer annuler</white>.", Msg.p("etat", countdown.describe()));
        if (previous >= 0) {
            plugin.msg().raw(s, "<gray>Il remplace le précédent, qui finissait dans <white><reste></white>.",
                    Msg.p("reste", RestartTime.format(previous)));
        }
        if (s instanceof Player) {
            plugin.msg().raw(s, RestartSubcommand.endNote(plan));
        }
    }
}
