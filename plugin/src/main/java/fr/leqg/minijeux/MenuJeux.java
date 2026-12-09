package fr.leqg.minijeux;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.minijeux.jeu.AvecCartes;
import fr.leqg.minijeux.jeu.FileAttente;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Le menu des mini-jeux (la boussole du salon, /qg jeux) : un jeu par case, avec sa file d'attente ; un clic pour
 * rejoindre la file (ou en sortir), les parties en cours à regarder, et le retour en survie. Rien ne peut sortir du
 * menu (tous les clics sont annulés). Thread principal.
 */
final class MenuJeux implements InventoryHolder {

    /** Cinq rangées : le vote de la carte en haut, trois rangées de jeux, les boutons en bas. */
    static final int TAILLE = 45;
    /** Jeux au plus dans le menu (trois rangées de sept). */
    static final int CAPACITE = 21;
    static final int CASE_FERMER = 36;
    static final int CASE_REGARDER = 40;
    static final int CASE_SURVIE = 44;
    static final int CASE_AUCUN = 22;
    /** Se proposer comme coureur (Manhunt), quand on est dans sa file. */
    static final int CASE_VOLONTAIRE = 38;

    private final Inventory inventory;
    private final Map<Integer, Consumer<Player>> actions = new HashMap<>();

    MenuJeux() {
        this.inventory = Bukkit.createInventory(this, TAILLE, Msg.mm("<dark_purple>Mini-jeux LEQG"));
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    /** La case du i-ème jeu (cases 10 à 16, puis 19 à 25, puis 28 à 34), ou -1 s'il n'y a plus de place. */
    static int caseDuJeu(int i) {
        if (i < 0 || i >= CAPACITE) {
            return -1;
        }
        return 10 + (i / 7) * 9 + i % 7;
    }

    void clic(Player p, int slot) {
        Consumer<Player> a = actions.get(slot);
        if (a != null) {
            a.accept(p);
        }
    }

    /** Dessine le menu pour ce joueur. */
    void dessiner(MiniJeuxModule m, Player viewer) {
        actions.clear();
        inventory.clear();
        ItemStack filler = bouton(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        filler.editMeta(meta -> meta.setHideTooltip(true));
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }
        boolean admin = viewer.hasPermission("leqg.admin");
        List<TypeDeJeu> types = new ArrayList<>();
        for (TypeDeJeu t : m.registre().tous()) {
            if (t.visible() || admin) {
                types.add(t);
            }
        }
        if (types.isEmpty()) {
            inventory.setItem(CASE_AUCUN, bouton(Material.CLOCK, "<yellow>Aucun jeu ouvert pour le moment", List.of(
                    "<gray>L'admin a mis les jeux de côté.", "",
                    "<gray>En attendant, le salon est à toi !")));
        }
        int rang = 0;
        for (TypeDeJeu t : types) {
            int slot = caseDuJeu(rang++);
            if (slot < 0) {
                m.plugin().getLogger().warning("Menu des mini-jeux : plus de place pour " + t.id());
                break;
            }
            FileAttente f = m.file(t.id());
            boolean in = f != null && f.contient(viewer.getUniqueId());
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + Msg.mini().escapeTags(t.description()));
            if (t instanceof AvecCartes ac && ac.voteOuvert() && ac.cartes().size() > 1) {
                List<String> noms = new ArrayList<>();
                for (AvecCartes.Choix c : ac.cartes()) {
                    String n = c.nom();
                    noms.add(n.isEmpty() ? n : Character.toLowerCase(n.charAt(0)) + n.substring(1));
                }
                lore.add("<gray>Cartes : <white>" + Msg.mini().escapeTags(fr.leqg.minijeux.jeu.Classement.liste(noms))
                        + "</white> (au vote)");
            }
            lore.add("");
            lore.add("<gray>Joueurs : <white>" + (t.minJoueurs() == t.maxJoueurs() ? String.valueOf(t.minJoueurs())
                    : t.minJoueurs() + " à " + t.maxJoueurs()));
            for (String info : t.infos()) {
                lore.add("<gray>" + info);
            }
            int queued = f == null ? 0 : f.taille();
            long secs = f == null ? -1 : f.secondes(System.currentTimeMillis());
            lore.add("<gray>Dans la file : <white>" + queued + "</white>" + (secs >= 0 ? " <yellow>(départ dans " + secs
                    + " s)" : queued < t.minJoueurs() ? " <dark_gray>(encore " + TextUtil.count(t.minJoueurs() - queued,
                    "joueur", "joueurs") + ")" : ""));
            int running = (int) m.parties().stream().filter(p -> p.type() == t).count();
            if (running > 0) {
                lore.add("<gray>En cours : <white>" + TextUtil.count(running, "partie", "parties"));
            }
            if (!t.visible()) {
                lore.add("<dark_gray>(jeu d'essai : seuls les admins le voient)");
            }
            lore.add("");
            lore.add(in ? "<yellow>Tu es dans la file</yellow> <gray>: clic pour en sortir" : "<green>Clic : rejoindre la file");
            ItemStack icon = bouton(t.icone(), "<gold><b>" + Msg.mini().escapeTags(t.nom()), lore);
            if (in) {
                icon.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            }
            inventory.setItem(slot, icon);
            actions.put(slot, p -> {
                m.basculerFile(p, t);
                dessiner(m, p);
            });
        }
        voteDeCarte(m, viewer, types);
        volontaire(m, viewer, types);
        List<Partie> watchable = m.parties().stream().filter(p -> p.type().regles().spectateurs()).toList();
        if (!watchable.isEmpty()) {
            List<String> lore = new ArrayList<>();
            for (Partie p : watchable) {
                lore.add("<gray>" + Msg.mini().escapeTags(p.resume()));
            }
            lore.add("");
            lore.add("<green>Clic : regarder en spectateur");
            inventory.setItem(CASE_REGARDER, bouton(Material.ENDER_EYE, "<aqua>Regarder une partie", lore));
            Partie first = watchable.getFirst();
            actions.put(CASE_REGARDER, p -> {
                p.closeInventory();
                m.regarder(p, first);
            });
        }
        inventory.setItem(CASE_SURVIE, bouton(Material.RED_BED, "<green>Retour en survie", List.of(
                "<gray>Tu retrouves toutes tes affaires", "<gray>de survie, là où tu étais.")));
        actions.put(CASE_SURVIE, p -> {
            p.closeInventory();
            m.retourEnSurvie(p);
        });
        inventory.setItem(CASE_FERMER, bouton(Material.BARRIER, "<gray>Fermer", List.of()));
        actions.put(CASE_FERMER, Player::closeInventory);
    }

    /**
     * Le vote de la carte, sur la rangée du haut, pour le jeu dont le joueur est dans la file (s'il a plusieurs cartes et
     * que le vote est ouvert) : une case par carte, et « Pas de préférence ».
     */
    private void voteDeCarte(MiniJeuxModule m, Player viewer, List<TypeDeJeu> types) {
        for (TypeDeJeu t : types) {
            FileAttente f = m.file(t.id());
            if (!(t instanceof AvecCartes ac) || !ac.voteOuvert() || f == null || !f.contient(viewer.getUniqueId())) {
                continue;
            }
            List<AvecCartes.Choix> cartes = new ArrayList<>(ac.cartes());
            String monVote = m.voteCarte(t, viewer.getUniqueId());
            int n = cartes.size() + 1;
            int slot = Math.max(0, 4 - (n - 1) / 2);
            for (AvecCartes.Choix c : cartes) {
                if (slot > 8) {
                    break;
                }
                int voix = m.voixCarte(t, c.id());
                boolean moi = c.id().equals(monVote);
                List<String> lore = new ArrayList<>();
                lore.add("<gray>" + Msg.mini().escapeTags(c.description()));
                lore.add("");
                lore.add("<gray>Voix : <white>" + voix + "</white>");
                lore.add(moi ? "<yellow>Tu as voté pour cette carte" : "<green>Clic : voter pour cette carte");
                ItemStack it = bouton(c.icone(), "<aqua>Carte : " + Msg.mini().escapeTags(c.nom()), lore);
                if (moi) {
                    it.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
                }
                inventory.setItem(slot, it);
                actions.put(slot, p -> {
                    m.voterCarte(p, t, c.id());
                    dessiner(m, p);
                });
                slot++;
            }
            if (slot <= 8) {
                List<String> pasDePref = new ArrayList<>();
                for (String l : ac.textePasDePreference()) {
                    pasDePref.add("<gray>" + Msg.mini().escapeTags(l));
                }
                pasDePref.add("");
                pasDePref.add(monVote == null ? "<yellow>C'est ton choix" : "<green>Clic : retirer ton vote");
                inventory.setItem(slot, bouton(Material.STRUCTURE_VOID, "<gray>Pas de préférence", pasDePref));
                actions.put(slot, p -> {
                    m.voterCarte(p, t, null);
                    dessiner(m, p);
                });
            }
            return;
        }
    }

    /** Au Manhunt, dans sa file : se proposer comme coureur (ou ne plus se proposer). */
    private void volontaire(MiniJeuxModule m, Player viewer, List<TypeDeJeu> types) {
        for (TypeDeJeu t : types) {
            FileAttente f = m.file(t.id());
            if (!(t instanceof fr.leqg.minijeux.jeux.manhunt.Manhunt mh) || !mh.reglages().volontaires() || f == null
                    || !f.contient(viewer.getUniqueId())) {
                continue;
            }
            boolean moi = m.volontaire(t, viewer.getUniqueId());
            ItemStack it = bouton(moi ? Material.DIAMOND_BOOTS : Material.LEATHER_BOOTS, moi
                    ? "<aqua>✔ Tu te proposes comme coureur"
                    : "<aqua>Je veux être coureur", List.of(
                    "<gray>Les coureurs doivent tuer le dragon", "<gray>avant de se faire attraper.", "",
                    "<gray>Plus de volontaires que de places :", "<gray>tirage au sort entre eux.",
                    "<gray>À choisir avant le départ de la partie.", "",
                    moi ? "<yellow>Clic : ne plus te proposer" : "<green>Clic : te proposer"));
            if (moi) {
                it.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            }
            inventory.setItem(CASE_VOLONTAIRE, it);
            actions.put(CASE_VOLONTAIRE, p -> {
                m.basculerVolontaire(p, t);
                dessiner(m, p);
            });
            return;
        }
    }

    private static ItemStack bouton(Material m, String name, List<String> lore) {
        ItemStack it = ItemStack.of(m);
        it.editMeta(meta -> {
            meta.itemName(Msg.mm("<!i>" + name));
            List<Component> l = new ArrayList<>();
            for (String s : lore) {
                l.add(s.isEmpty() ? Component.empty() : Msg.mm("<!i>" + s));
            }
            meta.lore(l);
        });
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY,
                TooltipDisplay.tooltipDisplay().addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        return it;
    }
}
