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
        return new Menu("maintenance", 3, "<gold>⚒ Maintenance</gold> <dark_gray>— menu admin", null, m -> {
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
            int compte = mod().reglages().compteARebours();
            for (int i = 0; i < DUREES_MAINTENANCE.length; i++) {
                long d = DUREES_MAINTENANCE[i];
                String nom = d == 0 ? "durée indéterminée" : Temps.enLettres(d);
                List<String> lore = new ArrayList<>();
                lore.add(compte > 0 ? "<gray>Annonce, puis " + TextUtil.count(compte, "seconde", "secondes")
                        + " avant le départ" : "<gray>Départ immédiat");
                lore.add("<gray>des joueurs (sauf ops et autorisés).");
                lore.add(d == 0 ? "<gray>Fin : <white>/maintenance off</white> ou ce menu." : "<gray>Fin toute seule au bout de "
                        + nom + ".");
                if (mt.active()) {
                    lore.add("<gold>Remplace la maintenance en cours.");
                }
                lore.add("");
                lore.add("<yellow>Clic : lancer (confirmation)");
                m.set(10 + i, Menu.button(ItemStack.of(d == 0 ? Material.IRON_BARS : Material.CLOCK,
                                d == 0 ? 1 : (int) Math.max(1, Math.min(64, d / 900))),
                        "<gold>Maintenance : " + Menu.esc(nom), lore), (a, c) -> menus.confirmer(
                        "Maintenance : " + nom + " ?", "Oui, fermer le serveur",
                        List.of("<gray>Les joueurs (sauf ops et autorisés) partent", "<gray>avec l'écran de maintenance."),
                        b -> {
                            mt.activer(d, "", b.getName());
                            menus.journaliser(b, "active la maintenance (" + nom + ")");
                            plugin.msg().send(b, "<green>✔ Maintenance activée (<d>).", Msg.p("d", mt.descriptionCourte()));
                            maintenance(retour).open(b);
                        }, () -> maintenance(retour)).open(a));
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
                m.set(9 + i, Menu.button(d == 0 ? Material.BEDROCK : Material.CLOCK, (d == 0 ? "<dark_red>" : "<gold>")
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
