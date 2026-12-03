package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.loupgarou.coeur.Attente;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Role;
import fr.leqg.loupgarou.coeur.Scrutin;
import fr.leqg.loupgarou.coeur.Vote;
import fr.leqg.minijeux.jeu.MenuDeJeu;
import fr.leqg.minijeux.jeu.Participant;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Le menu d'un joueur du Loup-Garou en rond (le livre de sa barre d'objets) : une tête par place autour du feu (case =
 * numéro de la place), et en bas son rôle, les boutons de l'étape (voter blanc, prêt, potions, passer, valider) et le
 * temps qui reste. Rien n'en sort (clics annulés par le cadre) ; chaque clic passe par le meneur, qui dit oui ou
 * pourquoi non. Thread principal.
 */
final class MenuLoupGarou implements MenuDeJeu {

    static final int TAILLE = 27;
    static final int ROLE = 18;
    static final int GAUCHE = 20;
    static final int MILIEU = 22;
    static final int DROITE = 24;
    static final int HORLOGE = 26;
    /** Les cases du vote du mode. */
    static final int SIMPLE = 11;
    static final int NORMAL = 13;
    static final int MAX = 15;

    private final PartieLoupGarou jeu;
    private final UUID viewer;
    private final Inventory inventory;
    /** Le menu a été ouvert pour agir (pas seulement pour voir son rôle). */
    private boolean action;
    /** L'étape et l'action pour lesquelles le menu a été dessiné (un clic sur un menu périmé est ignoré). */
    private int tourDessine = -1;
    private Meneur.Action actionDessinee = Meneur.Action.AUCUNE;
    /** Quand le menu (déjà affiché) a changé d'étape ou d'action : un clic juste après visait encore l'ancien. */
    private long changeLe;
    /** Après un changement du menu ouvert, les clics sont ignorés pendant ce temps (ms). */
    static final long GRACE_MS = 300;

    MenuLoupGarou(PartieLoupGarou jeu, UUID viewer) {
        this.jeu = jeu;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, TAILLE, Msg.mm("<dark_gray>🐺 Loup-Garou"));
        dessiner();
    }

    PartieLoupGarou jeu() {
        return jeu;
    }

    boolean action() {
        return action;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    // ════════════════════════════════════════════════════════════
    //  Dessin
    // ════════════════════════════════════════════════════════════

    void dessiner() {
        Meneur m = jeu.meneur();
        inventory.clear();
        if (m == null) {
            return;
        }
        Meneur.Action a = m.action(viewer);
        if (tourDessine != -1 && (tourDessine != m.tour() || actionDessinee != a)) {
            changeLe = System.currentTimeMillis();
        }
        tourDessine = m.tour();
        actionDessinee = a;
        if (a != Meneur.Action.AUCUNE) {
            action = true;
        }
        if (a == Meneur.Action.MODE) {
            dessinerModes(m);
            inventory.setItem(HORLOGE, horloge(m));
            return;
        }
        PartieLG p = m.partie();
        Map<UUID, Integer> voix = voix(m);
        for (Participant part : jeu.partie().participants()) {
            if (part.numero() >= ROLE) {
                continue;
            }
            Habitant h = p.habitant(part.id());
            if (h == null) {
                continue;
            }
            inventory.setItem(part.numero(), tete(m, a, h, voix.getOrDefault(h.id(), 0)));
        }
        inventory.setItem(ROLE, carteDuRole(m));
        boutons(m, a);
        inventory.setItem(HORLOGE, horloge(m));
    }

    private void dessinerModes(Meneur m) {
        Mode moi = m.voteMode(viewer);
        Mode[] modes = {Mode.SIMPLE, Mode.NORMAL, Mode.MAX};
        int[] cases = {SIMPLE, NORMAL, MAX};
        Material[] icones = {Material.LIME_DYE, Material.YELLOW_DYE, Material.RED_DYE};
        for (int i = 0; i < modes.length; i++) {
            Mode md = modes[i];
            int n = m.voixMode(md);
            ItemStack it = objet(icones[i], "<white>" + md.nom() + (md == Mode.NORMAL ? " <gray>(conseillé)" : ""),
                    md == moi, "<gray>" + md.description(), "",
                    "<yellow>" + TextUtil.count(n, "voix", "voix"),
                    md == moi ? "<green>✔ Ton vote" : "<gray>Clic : voter pour ce mode");
            inventory.setItem(cases[i], it);
        }
    }

    /** Les voix de l'étape en cours : vote du village ou du Maire, ou choix des loups (pour les loups). */
    private Map<UUID, Integer> voix(Meneur m) {
        Map<UUID, Integer> out = new HashMap<>();
        Meneur.Etape e = m.etape();
        if (e == Meneur.Etape.LOUPS) {
            Habitant moi = m.habitant(viewer);
            if (moi != null && moi.estLoup()) {
                for (UUID c : m.votesLoups().values()) {
                    out.merge(c, 1, Integer::sum);
                }
            }
            return out;
        }
        Scrutin s = m.partie().scrutin();
        if (s != null && (e == Meneur.Etape.ELECTION || e == Meneur.Etape.VOTE || e == Meneur.Etape.SECOND_TOUR)) {
            for (UUID c : s.votes().values()) {
                if (!Vote.BLANC.equals(c)) {
                    out.merge(c, 1, Integer::sum);
                }
            }
        }
        return out;
    }

    private ItemStack tete(Meneur m, Meneur.Action a, Habitant h, int voix) {
        PartieLG p = m.partie();
        boolean moi = h.id().equals(viewer);
        Habitant vu = m.habitant(viewer);
        boolean jeSuisLoup = vu != null && vu.estLoup();
        List<String> lore = new ArrayList<>();
        String nom = "<white>" + h.nom() + (moi ? " <yellow>(toi)" : "");
        if (h.id().equals(p.maire())) {
            nom += " <gold>👑 Maire";
        }
        if (!h.vivant()) {
            Role r = h.role();
            ItemStack it = objet(Material.SKELETON_SKULL, "<gray>" + h.nom() + " <dark_gray>(mort)", false,
                    r == null ? "<dark_gray>Mort" : "<dark_gray>C'était " + r.article() + ".");
            return it;
        }
        if (jeSuisLoup && h.estLoup() && !moi) {
            lore.add("<red>🐺 Loup, comme toi");
        }
        UUID amoureux = p.amoureuxDe(viewer);
        if (h.id().equals(amoureux)) {
            lore.add("<light_purple>💘 Ton amoureux");
        }
        if (h.role() == Role.VILLAGEOIS_VILLAGEOIS) {
            lore.add("<green>Villageois-Villageois (tout le monde le sait)");
        }
        boolean coche = false;
        Meneur.Etape e = m.etape();
        if (voix > 0) {
            lore.add("<yellow>" + TextUtil.count(voix, "voix", "voix"));
        }
        switch (a) {
            case CUPIDON -> {
                coche = m.choixCupidon().contains(h.id());
                lore.add(coche ? "<light_purple>💘 Choisi (clic : retirer)" : "<gray>Clic : flèche de Cupidon");
            }
            case VOYANTE -> lore.add(moi ? "" : "<aqua>Clic : sonder ce joueur");
            case SALVATEUR -> lore.add("<yellow>Clic : protéger ce joueur cette nuit");
            case LOUPS -> {
                coche = h.id().equals(m.voteLoup(viewer));
                lore.add(h.estLoup() ? "<dark_gray>Un loup ne dévore pas un loup"
                        : coche ? "<red>✔ Ton choix" : "<red>Clic : dévorer ce joueur");
            }
            case SORCIERE -> {
                if (vu != null && vu.potionMort() && !moi) {
                    lore.add("<dark_green>Clic : l'empoisonner (potion de mort)");
                }
                if (h.id().equals(m.victime())) {
                    lore.add("<red>Choisi par les loups cette nuit");
                }
            }
            case DECISION -> {
                Attente at = m.attenteDe(viewer);
                if (at != null && at.choix().contains(h.id())) {
                    lore.add("<gold>Clic : " + switch (at.type()) {
                        case CHASSEUR -> "tirer sur ce joueur";
                        case SUCCESSEUR -> "en faire le nouveau Maire";
                        default -> "le désigner";
                    });
                }
            }
            case BOUC -> {
                coche = m.choixBouc().contains(h.id());
                lore.add(coche ? "<gold>✔ Votera demain (clic : retirer)" : "<gray>Clic : il votera demain");
            }
            case ELECTION, VOTE -> {
                Scrutin s = p.scrutin();
                coche = s != null && h.id().equals(s.votes().get(viewer));
                boolean candidat = s == null || s.candidats().isEmpty() || s.candidats().contains(h.id());
                if (candidat) {
                    lore.add(coche ? "<green>✔ Ton vote" : "<gray>Clic : voter " + (e == Meneur.Etape.ELECTION
                            ? "pour lui comme Maire" : "contre lui"));
                } else {
                    lore.add("<dark_gray>Pas candidat au second tour");
                }
            }
            default -> {
            }
        }
        lore.removeIf(String::isEmpty);
        ItemStack it = objet(Material.PLAYER_HEAD, nom, coche, lore.toArray(new String[0]));
        // la tête du skin, seulement si le profil a déjà sa texture (jamais de recherche auprès de Mojang à chaque dessin)
        Player online = Bukkit.getPlayer(h.id());
        if (online != null && online.getPlayerProfile().hasTextures()) {
            it.editMeta(SkullMeta.class, sm -> sm.setPlayerProfile(online.getPlayerProfile()));
        }
        return it;
    }

    private ItemStack carteDuRole(Meneur m) {
        Habitant h = m.habitant(viewer);
        Role r = h == null ? null : h.role();
        if (r == null) {
            return objet(Material.PAPER, "<gray>Pas encore de rôle", false, "<gray>Les rôles vont être distribués.");
        }
        boolean loup = h.estLoup();
        List<String> lore = new ArrayList<>();
        for (String ligne : couper(TextesRond.description(r, m.partie().options().voyanteVoitRole()), 38)) {
            lore.add("<gray>" + ligne);
        }
        if (r == Role.SORCIERE) {
            lore.add("");
            lore.add((h.potionVie() ? "<green>✔" : "<dark_gray>✘") + " <gray>Potion de vie");
            lore.add((h.potionMort() ? "<green>✔" : "<dark_gray>✘") + " <gray>Potion de mort");
        }
        lore.add("");
        lore.add("<dark_gray>Garde-le secret !");
        return objet(loup ? Material.RED_BANNER : Material.WHITE_BANNER, "<" + (loup ? "red" : "green") + ">Ton rôle : "
                + r.nom(), false, lore.toArray(new String[0]));
    }

    private void boutons(Meneur m, Meneur.Action a) {
        Habitant moi = m.habitant(viewer);
        switch (a) {
            case ELECTION, VOTE -> {
                Scrutin s = m.partie().scrutin();
                boolean blanc = s != null && Vote.BLANC.equals(s.votes().get(viewer));
                inventory.setItem(MILIEU, objet(Material.WHITE_WOOL, "<white>Voter blanc", blanc,
                        blanc ? "<green>✔ Ton vote" : "<gray>Personne ne reçoit ta voix."));
            }
            case DEBAT -> {
                boolean pret = m.pret(viewer);
                inventory.setItem(MILIEU, objet(pret ? Material.LIME_CONCRETE : Material.LIME_DYE,
                        pret ? "<green>Tu es prêt à voter" : "<green>Je suis prêt à voter", pret,
                        "<gray>" + m.prets() + " sur " + m.presentsVivants().size() + " prêts.",
                        "<gray>Si la plupart sont prêts, le vote commence."));
            }
            case SORCIERE -> {
                UUID v = m.victime();
                if (moi != null && moi.potionVie() && v != null) {
                    inventory.setItem(GAUCHE, objet(Material.GOLDEN_APPLE, "<green>Potion de vie", false,
                            "<gray>Sauver <white>" + m.partie().nom(v) + "</white>, choisi par les loups."));
                }
                inventory.setItem(MILIEU, objet(Material.BARRIER, "<gray>Ne rien faire cette nuit", false,
                        "<gray>Tu gardes tes potions."));
            }
            case DECISION -> inventory.setItem(MILIEU, objet(Material.BARRIER, "<gray>Passer", false,
                    "<gray>Ne choisir personne."));
            case BOUC -> inventory.setItem(MILIEU, objet(Material.LIME_CONCRETE, "<green>Valider", false,
                    "<gray>" + TextUtil.count(m.choixBouc().size(), "joueur choisi", "joueurs choisis") + "."));
            case PETITE_FILLE -> inventory.setItem(MILIEU, objet(Material.ENDER_EYE, "<light_purple>Espionner les loups",
                    false, "<gray>Tu apprends peut-être un nom…", "<red>…mais s'ils te repèrent, c'est toi qu'ils mangent."));
            default -> {
            }
        }
    }

    private ItemStack horloge(Meneur m) {
        long reste = Math.max(0, m.fin() - System.currentTimeMillis());
        Meneur.Etape e = m.etape();
        String moment = e == Meneur.Etape.CHOIX_DU_MODE || e == Meneur.Etape.DISTRIBUTION ? "<gold>Loup-Garou"
                : e.nuit() ? "<blue>Nuit " + m.jour() : "<yellow>Jour " + m.jour();
        return objet(Material.CLOCK, moment + " <dark_gray>— <white>" + e.nom(), false,
                "<gray>Encore <white>" + PartieLoupGarou.minutes((reste + 999) / 1000) + "</white>.");
    }

    // ════════════════════════════════════════════════════════════
    //  Clics
    // ════════════════════════════════════════════════════════════

    @Override
    public void clic(Player p, int slot, boolean droit, boolean maj) {
        Meneur m = jeu.meneur();
        if (m == null || !p.getUniqueId().equals(viewer) || !jeu.partie().dansLArene(p)) {
            return;
        }
        long now = System.currentTimeMillis();
        Meneur.Action a = m.action(viewer);
        if (perime(tourDessine, actionDessinee, changeLe, m.tour(), a, now)) {
            // le clic part au tick suivant : l'étape a pu changer entre-temps (« Prêt » devenu « vote blanc »…)
            dessiner();
            return;
        }
        String err;
        boolean fermer = false;
        if (a == Meneur.Action.MODE) {
            Mode md = slot == SIMPLE ? Mode.SIMPLE : slot == NORMAL ? Mode.NORMAL : slot == MAX ? Mode.MAX : null;
            if (md == null) {
                return;
            }
            err = m.voterMode(viewer, md, now);
        } else if (slot < ROLE) {
            UUID cible = place(slot);
            if (cible == null) {
                return;
            }
            switch (a) {
                case CUPIDON -> err = m.cupidon(viewer, cible, now);
                case VOYANTE -> {
                    err = m.voyante(viewer, cible, now);
                    fermer = true;
                }
                case SALVATEUR -> {
                    err = m.salvateur(viewer, cible, now);
                    fermer = true;
                }
                case LOUPS -> err = m.loup(viewer, cible, now);
                case SORCIERE -> {
                    err = m.empoisonner(viewer, cible, now);
                    fermer = true;
                }
                case DECISION -> {
                    err = m.decider(viewer, cible, now);
                    fermer = true;
                }
                case BOUC -> err = m.boucCocher(viewer, cible, now);
                case ELECTION, VOTE -> err = m.voter(viewer, cible, now);
                default -> {
                    return;
                }
            }
        } else if (slot == MILIEU || slot == GAUCHE) {
            switch (a) {
                case ELECTION, VOTE -> err = slot == MILIEU ? m.voter(viewer, Vote.BLANC, now) : null;
                case DEBAT -> err = slot == MILIEU ? m.pret(viewer, now) : null;
                case SORCIERE -> {
                    err = slot == GAUCHE ? m.sauver(viewer, now) : m.rien(viewer, now);
                    fermer = true;
                }
                case DECISION -> {
                    if (slot != MILIEU) {
                        return;
                    }
                    err = m.passer(viewer, now);
                    fermer = true;
                }
                case BOUC -> {
                    if (slot != MILIEU) {
                        return;
                    }
                    err = m.boucValider(viewer, now);
                    fermer = true;
                }
                case PETITE_FILLE -> {
                    if (slot != MILIEU) {
                        return;
                    }
                    err = m.espionner(viewer, now);
                    fermer = true;
                }
                default -> {
                    return;
                }
            }
        } else {
            return;
        }
        if (err != null) {
            jeu.partie().cadre().msg().actionBar(p, "<red>" + Msg.mini().escapeTags(err));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
            return;
        }
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
        // une autre décision attend encore ce joueur (le Chasseur qui était aussi Maire) : le menu reste ouvert
        if (fermer && m.action(viewer) == Meneur.Action.AUCUNE) {
            p.closeInventory();
        } else {
            dessiner();
        }
    }

    /**
     * Un menu dessiné à une autre étape, ou pour une autre action, ne doit pas agir ; ni un clic arrivé juste après que
     * le menu ouvert a changé (le joueur visait encore l'ancien : le clic part au tick suivant, après le redessin).
     */
    static boolean perime(int tourDessine, Meneur.Action actionDessinee, long changeLe, int tour, Meneur.Action action,
                          long now) {
        return tourDessine != tour || actionDessinee != action || now - changeLe < GRACE_MS;
    }

    /** Le joueur assis à cette place. */
    private @Nullable UUID place(int numero) {
        for (Participant part : jeu.partie().participants()) {
            if (part.numero() == numero) {
                return part.id();
            }
        }
        return null;
    }

    // ════════════════════════════════════════════════════════════
    //  Objets
    // ════════════════════════════════════════════════════════════

    static ItemStack objet(Material mat, String nom, boolean brille, String... lore) {
        ItemStack it = ItemStack.of(mat);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
        List<Component> l = new ArrayList<>();
        for (String s : lore) {
            l.add(Msg.mm("<!i>" + s));
        }
        if (!l.isEmpty()) {
            it.setData(DataComponentTypes.LORE, ItemLore.lore(l));
        }
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().build());
        if (brille) {
            it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return it;
    }

    /** Coupe un texte en lignes d'environ {@code largeur} caractères (sans balises MiniMessage dedans). */
    static List<String> couper(String texte, int largeur) {
        String brut = Msg.plain(Msg.mm(texte));
        List<String> out = new ArrayList<>();
        StringBuilder ligne = new StringBuilder();
        for (String mot : brut.split(" ")) {
            if (ligne.length() > 0 && ligne.length() + 1 + mot.length() > largeur) {
                out.add(Msg.mini().escapeTags(ligne.toString()));
                ligne.setLength(0);
            }
            if (ligne.length() > 0) {
                ligne.append(' ');
            }
            ligne.append(mot);
        }
        if (ligne.length() > 0) {
            out.add(Msg.mini().escapeTags(ligne.toString()));
        }
        return out;
    }
}
