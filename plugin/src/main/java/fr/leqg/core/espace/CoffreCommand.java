package fr.leqg.core.espace;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code /leqg coffre <joueur> [liste|voir <session> [ender]|rendre <session>|liberer]} : les coffres de survie d'un
 * joueur, pour l'admin. Marche aussi en mode sécurité. {@code voir} ouvre une copie en lecture seule (rien ne peut en
 * sortir) ; {@code rendre} remet à un joueur connecté le coffre choisi (son état actuel est d'abord gardé dans les
 * archives) ; {@code liberer} sort un joueur de quarantaine en lui laissant son état actuel. Aucun fichier n'est
 * jamais supprimé par ces commandes.
 */
final class CoffreCommand extends Subcommand implements Listener {

    private final LeqgPlugin plugin;
    private final EspaceService service;

    CoffreCommand(LeqgPlugin plugin, EspaceService service) {
        super("coffre", "<joueur> [liste|voir <session> [ender]|rendre <session>|liberer]",
                "Coffres de survie des mini-jeux d'un joueur (voir, rendre, libérer)");
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (args.length == 0) {
            usage(sender);
            return;
        }
        Cible cible = cible(args[0]);
        if (cible == null) {
            plugin.msg().send(sender, "<red>Joueur inconnu : <white><j></white>.</red> <gray>(pseudo exact, ou son UUID)</gray>",
                    Msg.p("j", args[0]));
            return;
        }
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "liste";
        switch (action) {
            case "liste", "list" -> liste(sender, cible);
            case "voir" -> {
                if (args.length < 3) {
                    plugin.msg().send(sender, "<gray>Usage : <white>/leqg coffre <j> voir \\<session> [ender]</white>"
                            + " (sessions : <white>/leqg coffre <j></white>).</gray>", Msg.p("j", cible.name));
                    return;
                }
                voir(sender, cible, args[2], args.length >= 4 && args[3].equalsIgnoreCase("ender"));
            }
            case "rendre" -> {
                if (args.length < 3) {
                    plugin.msg().send(sender, "<gray>Usage : <white>/leqg coffre <j> rendre \\<session></white>.</gray>",
                            Msg.p("j", cible.name));
                    return;
                }
                rendre(sender, cible, args[2]);
            }
            case "liberer", "libérer" -> {
                Player p = Bukkit.getPlayer(cible.id);
                if (p == null) {
                    plugin.msg().send(sender, "<yellow><j> doit être connecté</yellow> <gray>pour être libéré.</gray>",
                            Msg.p("j", cible.name));
                    return;
                }
                String err = service.liberer(p, sender.getName());
                plugin.msg().send(sender, err != null ? err : "<green><j> est libéré</green> <gray>(il garde son état actuel ;"
                        + " ses coffres restent sur le disque).</gray>", Msg.p("j", cible.name));
            }
            default -> usage(sender);
        }
    }

    private void usage(CommandSender sender) {
        plugin.msg().send(sender, "<gray>Usage : <white>/leqg coffre \\<joueur> [liste|voir \\<session> [ender]|rendre"
                + " \\<session>|liberer]</white></gray>");
    }

    private record Cible(UUID id, String name) {
    }

    private @Nullable Cible cible(String arg) {
        Player online = Bukkit.getPlayerExact(arg);
        if (online != null) {
            return new Cible(online.getUniqueId(), online.getName());
        }
        try {
            UUID id = UUID.fromString(arg);
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            return new Cible(id, op.getName() != null ? op.getName() : arg);
        } catch (IllegalArgumentException ignored) {
            // pas un UUID
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(arg);
        if (cached != null) {
            return new Cible(cached.getUniqueId(), cached.getName() != null ? cached.getName() : arg);
        }
        for (var e : service.store().enAttente().entrySet()) {
            if (e.getValue().nom().equalsIgnoreCase(arg)) {
                return new Cible(e.getKey(), e.getValue().nom());
            }
        }
        return null;
    }

    private void liste(CommandSender sender, Cible c) {
        List<CoffreStore.Fichier> files = service.store().fichiers(c.id);
        Player p = Bukkit.getPlayer(c.id);
        String etat;
        if (p == null) {
            etat = "hors ligne";
        } else if (Marqueurs.quarantaine(p)) {
            etat = "EN QUARANTAINE (marqueur " + Marqueurs.session(p) + ")";
        } else if (Marqueurs.session(p) != null) {
            etat = "aux mini-jeux (session " + Marqueurs.session(p) + ")";
        } else {
            etat = "en survie" + (Marqueurs.rendu(p) != null ? " (dernière session rendue : " + Marqueurs.rendu(p) + ")" : "");
        }
        plugin.msg().send(sender, "<gold>Coffres de survie de <white><j></white></gold> <gray>— <e> — <n></gray>",
                Msg.p("j", c.name), Msg.p("e", etat), Msg.p("n", TextUtil.count(files.size(), "fichier", "fichiers")));
        if (files.isEmpty()) {
            plugin.msg().raw(sender, " <gray>Aucun coffre (il n'est jamais allé aux mini-jeux, ou ses archives ont plus de"
                    + " 30 jours).</gray>");
            return;
        }
        for (CoffreStore.Fichier f : files) {
            String where = switch (f.ou()) {
                case EN_COURS -> "en cours";
                case SECOURS -> "seconde copie";
                case ARCHIVE -> "archive";
                case ORPHELIN -> "ORPHELIN";
            };
            String detail = f.lecture() instanceof CoffreCodec.Ok ok
                    ? ok.entete().etat() + " — " + ok.entete().resume()
                    : f.lecture() instanceof CoffreCodec.Echec e ? "ILLISIBLE : " + e.probleme() + " (" + e.detail() + ")" : "?";
            plugin.msg().raw(sender, " <dark_gray>•</dark_gray> <yellow><w></yellow> <white><s></white> <gray><d></gray>",
                    Msg.p("w", where), Msg.p("s", f.session()), Msg.p("d", detail));
        }
        plugin.msg().raw(sender, "<gray>Voir : <white>/leqg coffre <j> voir \\<session></white> · rendre (joueur connecté) :"
                + " <white>/leqg coffre <j> rendre \\<session></white> · sortir de quarantaine : <white>/leqg coffre <j>"
                + " liberer</white>.</gray>", Msg.p("j", c.name));
    }

    private @Nullable CoffreStore.Trouve trouver(CommandSender sender, Cible c, String session) {
        CoffreStore.Recherche r = service.store().chercher(c.id, session);
        if (r instanceof CoffreStore.Trouve t) {
            return t;
        }
        plugin.msg().send(sender, r instanceof CoffreStore.Illisible i
                        ? "<red>Coffre <white><s></white> illisible :</red> <gray><d></gray>"
                        : "<red>Aucun coffre <white><s></white> pour <white><j></white>.</red> <gray>(voir <white>/leqg coffre <j></white>)</gray>",
                Msg.p("s", session), Msg.p("j", c.name), Msg.p("d", r instanceof CoffreStore.Illisible i ? i.detail() : ""));
        return null;
    }

    private void voir(CommandSender sender, Cible c, String session, boolean ender) {
        CoffreStore.Trouve t = trouver(sender, c, session);
        if (t == null) {
            return;
        }
        CoffreSurvie coffre = t.coffre();
        ItemStack[] storage;
        ItemStack[] armor;
        ItemStack[] off;
        ItemStack[] chest;
        try {
            storage = Capture.items(coffre.objets().rangement(), Capture.RANGEMENT);
            armor = Capture.items(coffre.objets().armure(), Capture.ARMURE);
            off = ItemStack.deserializeItemsFromBytes(java.util.Base64.getDecoder().decode(coffre.objets().mainSecondaire()));
            chest = Capture.items(coffre.objets().coffreEnder(), Capture.ENDER);
        } catch (RuntimeException e) {
            plugin.msg().send(sender, "<red>Objets du coffre illisibles :</red> <gray><e></gray>", Msg.p("e", e.getMessage()));
            return;
        }
        plugin.msg().send(sender, "<gold>Coffre <white><s></white> de <white><j></white></gold> <gray>: <r></gray>",
                Msg.p("s", session), Msg.p("j", c.name), Msg.p("r", CoffreCodec.resume(coffre)));
        if (!(sender instanceof Player admin)) {
            ItemStack[] shown = ender ? chest : concat(storage, armor, off);
            List<String> names = new ArrayList<>();
            for (ItemStack it : shown) {
                if (it != null && !it.isEmpty()) {
                    names.add(it.getAmount() + " × " + it.getType().getKey().getKey());
                }
            }
            plugin.msg().raw(sender, "<gray><l></gray>", Msg.p("l", names.isEmpty() ? "(vide)" : String.join(", ", names)));
            return;
        }
        Vue vue = new Vue();
        Inventory inv = Bukkit.createInventory(vue, ender ? 27 : 54, Msg.mm("<dark_purple>" + (ender ? "Coffre de l'Ender"
                : "Coffre de survie") + " de " + Msg.mini().escapeTags(c.name)));
        vue.inventory = inv;
        if (ender) {
            for (int i = 0; i < chest.length && i < 27; i++) {
                inv.setItem(i, chest[i]);
            }
        } else {
            for (int i = 9; i < 36; i++) {
                inv.setItem(i - 9, storage[i]); // en haut : l'inventaire
            }
            for (int i = 0; i < 9; i++) {
                inv.setItem(27 + i, storage[i]); // puis la barre d'objets
            }
            for (int i = 0; i < armor.length; i++) {
                inv.setItem(45 + i, armor[3 - i]); // casque, plastron, jambières, bottes
            }
            if (off.length > 0) {
                inv.setItem(50, off[0]);
            }
            ItemStack info = ItemStack.of(Material.BOOK);
            info.editMeta(m -> {
                m.itemName(Msg.mm("<!i><gray>Lecture seule"));
                m.lore(List.of(Msg.mm("<!i><gray>Inventaire, barre, armure et main"),
                        Msg.mm("<!i><gray>secondaire du coffre " + session + "."),
                        Msg.mm("<!i><gray>Coffre de l'Ender : ajoute « ender »")));
            });
            inv.setItem(53, info);
        }
        admin.openInventory(inv);
    }

    private static ItemStack[] concat(ItemStack[]... parts) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack[] p : parts) {
            out.addAll(List.of(p));
        }
        return out.toArray(new ItemStack[0]);
    }

    private void rendre(CommandSender sender, Cible c, String session) {
        Player p = Bukkit.getPlayer(c.id);
        if (p == null) {
            plugin.msg().send(sender, "<yellow><j> doit être connecté</yellow> <gray>pour qu'on lui rende un coffre (son état"
                    + " actuel est d'abord mis de côté).</gray>", Msg.p("j", c.name));
            return;
        }
        CoffreStore.Trouve t = trouver(sender, c, session);
        if (t == null) {
            return;
        }
        String err = service.rendreChoisi(p, t, sender.getName());
        plugin.msg().send(sender, err != null ? err : "<green>Coffre <white><s></white> rendu à <white><j></white>.</green>"
                + " <gray>(son état d'avant est gardé dans ses archives)</gray>", Msg.p("s", session), Msg.p("j", c.name));
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length <= 1) {
            List<String> names = new ArrayList<>();
            Bukkit.getOnlinePlayers().forEach(p -> names.add(p.getName()));
            service.store().enAttente().values().forEach(e -> names.add(e.nom()));
            return LeqgCommand.filter(names.stream().distinct().toList(), args);
        }
        if (args.length == 2) {
            return LeqgCommand.filter(List.of("liste", "voir", "rendre", "liberer"), args);
        }
        if (args.length == 3 && (args[1].equalsIgnoreCase("voir") || args[1].equalsIgnoreCase("rendre"))) {
            Cible c = cible(args[0]);
            if (c == null) {
                return List.of();
            }
            return LeqgCommand.filter(service.store().fichiers(c.id).stream().map(CoffreStore.Fichier::session)
                    .filter(s -> !s.equals("?")).distinct().toList(), args);
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("voir")) {
            return LeqgCommand.filter(List.of("ender"), args);
        }
        return List.of();
    }

    /** La vue en lecture seule d'un coffre. */
    static final class Vue implements InventoryHolder {
        Inventory inventory;

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Vue) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Vue) {
            event.setCancelled(true);
        }
    }
}
