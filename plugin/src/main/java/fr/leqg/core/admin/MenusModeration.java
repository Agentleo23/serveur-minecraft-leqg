package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.moderation.Maintenance;
import fr.leqg.core.moderation.Moderation;
import fr.leqg.core.moderation.Temps;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Les menus de la modération dans {@code /admin} : la maintenance (durées prêtes, désactiver) et le choix des raisons et
 * des durées pour expulser, bannir ou avertir un joueur. Tout passe par {@link Moderation} : mêmes écrans, même
 * journal, mêmes annonces que les commandes.
 */
final class MenusModeration {

    /** Durées prêtes de la maintenance (secondes, 0 = indéterminée) et leur nom. */
    static final long[] DUREES_MAINTENANCE = {15 * 60, 30 * 60, 3600, 2 * 3600, 0};

    private final LeqgPlugin plugin;
    private final AdminMenus menus;

    MenusModeration(LeqgPlugin plugin, AdminMenus menus) {
        this.plugin = plugin;
        this.menus = menus;
    }

    private Moderation mod() {
        return plugin.moderation();
    }

    /** Le bouton « Maintenance » (menu principal et menu Serveur). */
    ItemStack bouton() {
        Maintenance mt = mod().maintenance();
        if (mt.active()) {
            return Menu.glow(Menu.button(ItemStack.of(Material.IRON_BARS), "<gold><b>⚒ Maintenance : ACTIVE", List.of(
                    "<gray>" + Menu.esc(capitalize(mt.descriptionCourte())), "<gray>Seuls les ops et les autorisés entrent.",
                    "", "<yellow>Clic : gérer (désactiver…)")));
        }
        return Menu.button(Material.IRON_BARS, "<gold><b>⚒ Maintenance", "<gray>Fermer le serveur à tout le monde",
                "<gray>sauf aux admins, avec un bel écran", "<gray>« Le QG est en maintenance ».", "",
                "<yellow>Clic : ouvrir");
    }

    /** Le menu de la maintenance. */
    Menu maintenance(Supplier<Menu> retour) {
        return new Menu("maintenance", 3, "<dark_red>⚒ Maintenance</dark_red> <dark_gray>— menu admin", null, m -> {
            Maintenance mt = mod().maintenance();
            List<String> etat = new ArrayList<>();
            if (mt.active()) {
                etat.add("<gold>Active</gold> <gray>(par <white>" + Menu.esc(mt.par()) + "</white>)");
                etat.add("<gray>" + Menu.esc(capitalize(mt.descriptionCourte())));
            } else {
                etat.add("<green>Désactivée</green> <gray>: tout le monde peut entrer.");
            }
            List<String> aut = mt.autorises();
            etat.add("<gray>Entrent pendant la maintenance : les ops"
                    + (aut.isEmpty() ? "." : ", " + Menu.esc(String.join(", ", aut)) + "."));
            m.set(4, Menu.button(ItemStack.of(mt.active() ? Material.IRON_BARS : Material.OAK_DOOR),
                    mt.active() ? "<gold><b>⚒ Maintenance active" : "<green><b>Serveur ouvert", etat));
            for (int i = 0; i < DUREES_MAINTENANCE.length; i++) {
                long d = DUREES_MAINTENANCE[i];
                String nom = LancerFin.nomDuree(d);
                List<String> lore = new ArrayList<>();
                lore.add(d == 0 ? "<gray>Fin : <white>maintenance off</white> ou ce menu." : "<gray>Se termine toute seule après "
                        + nom + ",");
                if (d != 0) {
                    lore.add("<gray>même si le serveur redémarre entre-temps.");
                }
                if (mt.active()) {
                    lore.add("<gold>Remplace la maintenance en cours.");
                }
                lore.add("");
                lore.add("<yellow>Clic : choisir ensuite : rester allumé,");
                lore.add("<yellow>redémarrer ou arrêter");
                m.set(10 + i, Menu.button(ItemStack.of(d == 0 ? Material.IRON_BARS : Material.CLOCK),
                        "<gold>Maintenance : " + Menu.esc(nom), lore), (a, c) -> action(d, () -> maintenance(retour)).open(a));
            }
            if (mt.active()) {
                m.set(16, Menu.button(Material.LIME_CONCRETE, "<green><b>Rouvrir le serveur", "<gray>Fin de la maintenance :",
                        "<gray>tout le monde peut de nouveau entrer.", "", "<yellow>Clic : rouvrir"), (a, c) -> {
                    if (mt.desactiver(a.getName())) {
                        menus.journaliser(a, "lève la maintenance");
                    }
                    m.render();
                });
            } else {
                m.set(16, Menu.button(Material.BOOK, "<gray>Avec une raison ?", "<gray>Dans le chat ou la console :",
                        "<white>/maintenance 1h mise à jour", "<white>/maintenance indeterminee travaux"));
            }
            m.set(18, Menu.button(Material.ARROW, "<gray>← Retour"), (a, c) -> retour.get().open(a));
            m.set(22, Menu.button(Material.BARRIER, "<red>Fermer"), (a, c) -> a.closeInventory());
        });
    }

    /**
     * Deuxième étape de la maintenance (durée {@code d} choisie, 0 = indéterminée) : le serveur reste allumé (liste
     * blanche des ops et autorisés), ou il redémarre, ou il s'arrête après un compte à rebours d'une minute ; la
     * maintenance tient après le redémarrage jusqu'à sa fin.
     */
    Menu action(long d, Supplier<Menu> retour) {
        String nom = LancerFin.nomDuree(d);
        RestartCountdown countdown = menus.countdown();
        String compte = RestartTime.format(ChoixFin.COMPTE_DEFAUT);
        // titre court : un titre trop long déborde du coffre
        return new Menu("maintenance-action", 3, "<dark_red>⚒ Maintenance</dark_red> <dark_gray>(" + (d == 0 ? "sans fin"
                : Menu.esc(nom)) + ")", null, m -> {
            Maintenance mt = mod().maintenance();
            int depart = mod().reglages().compteARebours();
            m.set(4, Menu.button(ItemStack.of(Material.PAPER), "<white>Maintenance : " + Menu.esc(nom) + " — et ensuite ?",
                    List.of("<gray>Que fait le serveur ? Seuls les ops et les",
                    "<gray>joueurs autorisés peuvent entrer", "<gray>pendant la maintenance.")));
            List<String> rester = new ArrayList<>(List.of("<gray>Mode liste blanche : le serveur reste",
                    "<gray>allumé. " + (depart > 0 ? "Annonce, puis " + TextUtil.count(depart, "seconde", "secondes")
                            + " avant" : "Départ immédiat de"), "<gray>le départ des joueurs (sauf ops et autorisés)."));
            if (mt.active()) {
                rester.add("<gold>Remplace la maintenance en cours.");
            }
            rester.add("");
            rester.add("<yellow>Clic : lancer");
            m.set(11, Menu.button(ItemStack.of(Material.OAK_DOOR), "<green><b>Rester allumé", rester),
                    (a, c) -> {
                        LancerFin.maintenance(plugin, countdown, a, new ChoixFin.Maintenance(d, ChoixFin.Action.RESTER,
                                ChoixFin.COMPTE_DEFAUT, ""));
                        menus.journaliser(a, "active la maintenance (" + nom + ", serveur allumé)");
                        maintenance(retour).open(a);
                    });
            List<String> redem = new ArrayList<>(List.of("<gray>Compte à rebours (" + compte + ") annoncé à tous ;",
                    "<gray>puis les joueurs partent avec l'écran de",
                    "<gray>maintenance et le serveur redémarre",
                    "<gray>(Minestrator le relance tout seul).",
                    "<gray>Au démarrage : toujours en maintenance,",
                    "<gray>jusqu'à la fin" + (d == 0 ? " (maintenance off)." : " (" + nom + ").")));
            if (countdown.isActive()) {
                redem.add("<gold>Remplace le compte à rebours en cours.");
            }
            redem.add("");
            redem.add("<yellow>Clic : lancer");
            m.set(13, Menu.button(ItemStack.of(Material.REPEATER), "<aqua><b>Redémarrer", redem),
                    (a, c) -> lancerCompte(a, d, ChoixFin.Action.REDEMARRER));
            List<String> arret = new ArrayList<>(List.of("<gray>Compte à rebours (" + compte + ") annoncé à tous ;",
                    "<gray>puis les joueurs partent avec l'écran de",
                    "<gray>maintenance et le serveur s'arrête.",
                    "<gold>Minestrator le relance tout seul : il",
                    "<gold>repart en maintenance. Pour qu'il reste",
                    "<gold>éteint : bouton « Arrêter » du panneau."));
            if (countdown.isActive()) {
                arret.add("<gold>Remplace le compte à rebours en cours.");
            }
            arret.add("");
            arret.add("<yellow>Clic : lancer");
            m.set(15, Menu.button(ItemStack.of(Material.REDSTONE_BLOCK), "<red><b>Arrêter", arret),
                    (a, c) -> lancerCompte(a, d, ChoixFin.Action.ARRETER));
            m.set(18, Menu.button(Material.ARROW, "<gray>← Retour"), (a, c) -> retour.get().open(a));
            m.set(22, Menu.button(Material.BARRIER, "<red>Fermer"), (a, c) -> a.closeInventory());
        });
    }

    private void lancerCompte(Player a, long d, ChoixFin.Action action) {
        RestartCountdown countdown = menus.countdown();
        LancerFin.maintenance(plugin, countdown, a, new ChoixFin.Maintenance(d, action, ChoixFin.COMPTE_DEFAUT, ""));
        if (countdown.isActive()) {
            menus.journaliser(a, "lance le compte à rebours : " + countdown.describe() + " (" + countdown.plan().decrire() + ")");
        }
        a.closeInventory();
    }

    // ════════════════════════════════════════════════════════════
    //  Expulser, bannir, avertir : raisons et durées
    // ════════════════════════════════════════════════════════════

    /** Choix de la raison, puis {@code action} (admin, raison ; « » = sans raison). */
    Menu raisons(String titre, String quoi, UUID cible, BiConsumer<Player, String> action) {
        OfflinePlayer o = Bukkit.getOfflinePlayer(cible);
        String n = o.getName() == null ? "?" : o.getName();
        return new Menu("raisons", 3, "<dark_red>" + Menu.esc(titre), cible, m -> {
            List<String> raisons = mod().reglages().raisons();
            m.set(4, Menu.button(ItemStack.of(Material.PAPER), "<white>" + Menu.esc(titre), List.of("<gray>Choisis la raison :",
                    "<gray>" + Menu.esc(n) + " la verra sur son écran.")));
            for (int i = 0; i < raisons.size() && i < 8; i++) {
                String r = raisons.get(i);
                m.set(9 + i, Menu.button(Material.NAME_TAG, "<yellow>" + Menu.esc(r), "", "<yellow>Clic : " + Menu.esc(quoi)),
                        (a, c) -> action.accept(a, r));
            }
            m.set(17, Menu.button(Material.GRAY_DYE, "<gray>Sans raison", "", "<yellow>Clic : " + Menu.esc(quoi)),
                    (a, c) -> action.accept(a, ""));
            m.set(18, Menu.button(Material.ARROW, "<gray>← Retour"), (a, c) -> menus.ouvrirJoueur(a, cible));
            m.set(22, Menu.button(Material.BOOK, "<gray>Autre raison ?", "<gray>Dans le chat : <white>/kick</white>,",
                    "<white>/ban</white> ou <white>/warn " + Menu.esc(n) + " ta raison"));
            m.set(26, Menu.button(Material.BARRIER, "<red>Fermer"), (a, c) -> a.closeInventory());
        });
    }

    /** Expulser : choix de la raison puis expulsion. */
    Menu expulser(UUID cible) {
        return raisons("Expulser " + nom(cible), "l'expulser", cible, (a, r) -> {
            Player t = Bukkit.getPlayer(cible);
            if (t == null) {
                plugin.msg().send(a, "<gray>Il n'est plus connecté.");
                a.closeInventory();
                return;
            }
            String refus = mod().refus(a, t);
            if (refus != null) {
                plugin.msg().send(a, refus, Msg.p("n", t.getName()));
                return;
            }
            mod().expulser(a, t, r);
            menus.journaliser(a, "expulse " + t.getName() + (r.isEmpty() ? "" : " (" + r + ")"));
            plugin.msg().send(a, "<green>✔ <white><n></white> est expulsé.", Msg.p("n", t.getName()));
            menus.ouvrirJoueur(a, cible);
        });
    }

    /** Bannir : choix de la durée, puis de la raison. */
    Menu bannir(UUID cible) {
        String n = nom(cible);
        return new Menu("ban-duree", 3, "<dark_red>Bannir " + Menu.esc(n), cible, m -> {
            m.set(4, Menu.button(ItemStack.of(Material.ANVIL), "<white>Bannir " + Menu.esc(n), List.of(
                    "<gray>Combien de temps ?", "<gray>Il est déconnecté et voit la raison,", "<gray>la durée et le temps restant.")));
            List<Long> durees = mod().reglages().dureesBan();
            for (int i = 0; i < durees.size() && i < 9; i++) {
                long d = durees.get(i);
                String nomD = d == 0 ? "définitivement" : Temps.enLettres(d);
                m.set(9 + i, Menu.button(d == 0 ? Material.BEDROCK : Material.CLOCK, (d == 0 ? "<red>" : "<gold>")
                                + "Bannir " + (d == 0 ? "définitivement" : "pour " + Menu.esc(nomD)),
                        "", "<yellow>Clic : choisir la raison"), (a, c) -> raisons("Bannir " + n + " (" + nomD + ")",
                        "le bannir", cible, (b, r) -> {
                            OfflinePlayer o = Bukkit.getOfflinePlayer(cible);
                            String refus = mod().refus(b, o);
                            if (refus != null) {
                                plugin.msg().send(b, refus, Msg.p("n", n));
                                return;
                            }
                            mod().bannir(b, o, d, r);
                            menus.journaliser(b, "bannit " + n + " (" + nomD + (r.isEmpty() ? "" : ", " + r) + ")");
                            plugin.msg().send(b, "<green>✔ <white><n></white> est banni (<d>).</green> <gray>Pour lever :"
                                    + " <white>/unban <n></white>.", Msg.p("n", n), Msg.p("d", nomD));
                            b.closeInventory();
                        }).open(a));
            }
            m.set(18, Menu.button(Material.ARROW, "<gray>← Retour"), (a, c) -> menus.ouvrirJoueur(a, cible));
            m.set(26, Menu.button(Material.BARRIER, "<red>Fermer"), (a, c) -> a.closeInventory());
        });
    }

    /** Avertir : choix de la raison puis avertissement. */
    Menu avertir(UUID cible) {
        String n = nom(cible);
        return raisons("Avertir " + n, "l'avertir", cible, (a, r) -> {
            OfflinePlayer o = Bukkit.getOfflinePlayer(cible);
            String refus = mod().refus(a, o);
            if (refus != null) {
                plugin.msg().send(a, refus, Msg.p("n", n));
                return;
            }
            int k = mod().avertir(a, o, r);
            menus.journaliser(a, "avertit " + n + (r.isEmpty() ? "" : " (" + r + ")"));
            plugin.msg().send(a, "<green>✔ <white><n></white> est averti</green> <gray>(<c> en tout).", Msg.p("n", n),
                    Msg.p("c", TextUtil.count(k, "avertissement", "avertissements")));
            menus.ouvrirJoueur(a, cible);
        });
    }

    private static String nom(UUID id) {
        OfflinePlayer o = Bukkit.getOfflinePlayer(id);
        return o.getName() == null ? "?" : o.getName();
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
