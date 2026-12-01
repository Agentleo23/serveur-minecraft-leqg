package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Le menu de {@code leqg redemarrer} (en jeu, sans argument, et le bouton du menu Serveur) : d'abord la durée du compte
 * à rebours, puis ce qui se passe à la fin : redémarrer, arrêter, ou maintenance (et sa durée ; le serveur reste
 * allumé).
 */
final class MenusRedemarrage {

    /** Durées prêtes du compte à rebours (secondes). */
    static final long[] COMPTES = {30, 60, 5 * 60, 10 * 60, 15 * 60, 30 * 60};

    private final LeqgPlugin plugin;
    private final AdminMenus menus;
    private final RestartCountdown countdown;

    MenusRedemarrage(LeqgPlugin plugin, AdminMenus menus, RestartCountdown countdown) {
        this.plugin = plugin;
        this.menus = menus;
        this.countdown = countdown;
    }

    /** Étape 1 : dans combien de temps ? */
    Menu duree(Supplier<Menu> retour) {
        return new Menu("redemarrer-duree", 3, "<dark_aqua>⏳ Compte à rebours</dark_aqua>",
                null, m -> {
            List<String> etat = new ArrayList<>();
            if (countdown.isActive()) {
                etat.add("<gold>En cours : <white>" + Menu.esc(countdown.describe()));
                etat.add("<gray>Demandé par <white>" + Menu.esc(countdown.requestedBy()));
                if (!countdown.reason().isEmpty()) {
                    etat.add("<gray>Raison : <white>" + Menu.esc(countdown.reason()));
                }
            } else {
                etat.add("<gray>Aucun compte à rebours en cours.");
            }
            etat.add("");
            etat.add("<gray>1. Dans combien de temps ?");
            etat.add("<gray>2. puis ce qui se passe à la fin :");
            etat.add("<gray>redémarrer, arrêter ou maintenance.");
            m.set(4, Menu.button(ItemStack.of(Material.CLOCK), "<aqua><b>Compte à rebours", etat));
            for (int i = 0; i < COMPTES.length; i++) {
                long sec = COMPTES[i];
                int n = sec < 60 ? (int) sec : (int) (sec / 60);
                List<String> lore = new ArrayList<>(List.of("<gray>Annoncé à tout le monde (chat,",
                        "<gray>barre en haut de l'écran, son)."));
                if (countdown.isActive()) {
                    lore.add("<gold>Remplace le compte à rebours en cours.");
                }
                lore.add("");
                lore.add("<yellow>Clic : choisir la fin");
                m.set(10 + i, Menu.button(ItemStack.of(Material.CLOCK, Math.max(1, Math.min(64, n))), "<gold>Dans "
                        + RestartTime.format(sec), lore), (a, c) -> fin(sec, () -> duree(retour)).open(a));
            }
            if (countdown.isActive()) {
                m.set(16, Menu.button(Material.RED_CONCRETE, "<red><b>Annuler le compte à rebours",
                        "<gray>En cours : <white>" + Menu.esc(countdown.describe()), "",
                        "<yellow>Clic : annuler (annoncé à tout le monde)"), (a, c) -> {
                    if (countdown.cancel(a.getName())) {
                        menus.journaliser(a, "annule le compte à rebours");
                        plugin.msg().send(a, "<green>✔ Compte à rebours annulé.");
                    }
                    m.render();
                });
            } else {
                m.set(16, Menu.button(Material.BOOK, "<gray>Autre durée, avec une raison ?",
                        "<gray>Dans le chat ou la console :", "<white>leqg redemarrer 45m mise à jour",
                        "<white>leqg redemarrer 10m arreter", "<white>leqg redemarrer 10m maintenance 1h travaux"));
            }
            m.set(18, Menu.button(Material.ARROW, "<gray>← Retour"), (a, c) -> retour.get().open(a));
            m.set(22, Menu.button(Material.BARRIER, "<red>Fermer"), (a, c) -> a.closeInventory());
        });
    }

    /** Étape 2 : et à la fin ? */
    Menu fin(long secondes, Supplier<Menu> retour) {
        String dans = RestartTime.format(secondes);
        RestartCountdown.End defaut = countdown.end();
        return new Menu("redemarrer-fin", 3, "<dark_aqua>Et à la fin ?</dark_aqua> <dark_gray>(" + Menu.esc(dans) + ")",
                null, m -> {
            m.set(4, Menu.button(ItemStack.of(Material.PAPER), "<white>Compte à rebours : " + Menu.esc(dans), List.of(
                    "<gray>Que se passe-t-il à la fin ?", "<gray>Tout le monde voit le compte à rebours", "<gray>et ce qui va arriver.")));
            m.set(11, marquer(Menu.button(ItemStack.of(Material.REPEATER), "<green><b>Redémarrer", List.of(
                    "<gray>Sauvegarde, départ des joueurs, puis le",
                    "<gray>serveur s'arrête et Minestrator le",
                    "<gray>relance tout seul (une nouvelle version",
                    "<gray>de LEQG posée d'ici là est prise).", "",
                    "<yellow>Clic : lancer")), defaut == RestartCountdown.End.REDEMARRAGE),
                    (a, c) -> lancer(a, secondes, RestartCountdown.Plan.simple(RestartCountdown.End.REDEMARRAGE)));
            m.set(13, marquer(Menu.button(ItemStack.of(Material.REDSTONE_BLOCK), "<red><b>Arrêter", List.of(
                    "<gray>Sauvegarde, départ des joueurs, puis le",
                    "<gray>serveur s'arrête.",
                    "<gold>Minestrator relance tout seul un serveur",
                    "<gold>arrêté par LEQG : pour qu'il reste éteint,",
                    "<gold>bouton « Arrêter » du panneau.", "",
                    "<yellow>Clic : lancer")), defaut == RestartCountdown.End.ARRET),
                    (a, c) -> lancer(a, secondes, RestartCountdown.Plan.simple(RestartCountdown.End.ARRET)));
            if (plugin.moderation() != null) {
                m.set(15, Menu.button(Material.IRON_BARS, "<gold><b>⚒ Maintenance",
                        "<gray>Le serveur reste allumé et passe en",
                        "<gray>maintenance : les joueurs partent avec",
                        "<gray>l'écran de maintenance, seuls les ops",
                        "<gray>et les autorisés restent.", "",
                        "<yellow>Clic : choisir la durée"), (a, c) -> maintenance(secondes, () -> fin(secondes, retour)).open(a));
            }
            m.set(18, Menu.button(Material.ARROW, "<gray>← Retour"), (a, c) -> retour.get().open(a));
            m.set(22, Menu.button(Material.BARRIER, "<red>Fermer"), (a, c) -> a.closeInventory());
        });
    }

    /** Étape 3 (maintenance) : combien de temps ? */
    Menu maintenance(long secondes, Supplier<Menu> retour) {
        String dans = RestartTime.format(secondes);
        return new Menu("redemarrer-maintenance", 3, "<dark_red>⚒ Durée de la maintenance</dark_red>", null, m -> {
            m.set(4, Menu.button(ItemStack.of(Material.IRON_BARS), "<gold><b>Maintenance dans " + Menu.esc(dans), List.of(
                    "<gray>Combien de temps dure la maintenance ?",
                    "<gray>Elle tient même après un redémarrage,",
                    "<gray>jusqu'à sa fin (ou <white>maintenance off</white>).")));
            for (int i = 0; i < MenusModeration.DUREES_MAINTENANCE.length; i++) {
                long d = MenusModeration.DUREES_MAINTENANCE[i];
                String nom = LancerFin.nomDuree(d);
                m.set(10 + i, Menu.button(ItemStack.of(d == 0 ? Material.IRON_BARS : Material.CLOCK),
                        "<gold>Maintenance : " + Menu.esc(nom), List.of(
                                d == 0 ? "<gray>Fin : <white>maintenance off</white>." : "<gray>Se termine toute seule.",
                                "", "<yellow>Clic : lancer le compte à rebours")),
                        (a, c) -> lancer(a, secondes, new RestartCountdown.Plan(RestartCountdown.End.MAINTENANCE, d)));
            }
            m.set(18, Menu.button(Material.ARROW, "<gray>← Retour"), (a, c) -> retour.get().open(a));
            m.set(22, Menu.button(Material.BARRIER, "<red>Fermer"), (a, c) -> a.closeInventory());
        });
    }

    private static ItemStack marquer(ItemStack item, boolean defaut) {
        if (!defaut) {
            return item;
        }
        item.editMeta(meta -> {
            List<net.kyori.adventure.text.Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.addFirst(fr.leqg.core.Msg.mm("<!i><dark_gray>(par défaut, config.yml)"));
            meta.lore(lore);
        });
        return item;
    }

    private void lancer(Player a, long secondes, RestartCountdown.Plan plan) {
        LancerFin.lancer(plugin, countdown, a, secondes, "", plan);
        if (countdown.isActive()) {
            menus.journaliser(a, "lance le compte à rebours : " + countdown.describe() + " ("
                    + plan.decrire() + ")");
        }
        a.closeInventory();
    }

}
