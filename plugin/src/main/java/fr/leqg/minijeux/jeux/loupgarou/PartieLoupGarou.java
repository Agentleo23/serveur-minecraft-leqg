package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Role;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.social.SallesJeu;
import fr.leqg.social.voice.VoiceRouter;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Une partie de Loup-Garou en rond (thread principal) : le lien entre le meneur automatique ({@link Meneur}, logique
 * pure) et Minecraft. Chacun reste assis à sa place autour du feu ({@link EcouteurLoupGarou}) ; la nuit, ceux qui
 * dorment sont aveuglés et n'entendent personne ; les loups se voient (pseudos en rouge) et se parlent ; les morts
 * deviennent spectateurs, se parlent entre eux et entendent tout, sans que les vivants les entendent. Le chat et le vocal
 * passent par les salons ({@link SallesJeu}) tant que la partie tourne.
 *
 * <p>Règle d'or : on ne touche jamais un joueur qui n'est pas dans l'arène ({@link Partie#dansLArene}).</p>
 */
public final class PartieLoupGarou extends Jeu implements Meneur.Sortie {

    /** Le livre du menu (marque de l'objet). */
    static final String OBJET = "lg_rond";
    static final String MENU = "menu";
    /** L'équipe des loups dans le tableau de chaque loup : leurs pseudos en rouge. */
    static final String EQUIPE_MEUTE = "lgr_meute";
    /** La nuit de chacun : l'heure du joueur, et l'aveuglement de ceux qui dorment. */
    static final long HEURE_NUIT = 18000;
    static final long HEURE_JOUR = 6000;
    static final int AVEUGLE_TICKS = 100;

    private final ReglagesLoupGarou reglages;
    private @Nullable Meneur meneur;
    private final String prefixeSalle;
    private final BossBar barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Map<UUID, Long> heures = new HashMap<>();
    private final Set<UUID> aveugles = new HashSet<>();
    private final Set<UUID> enMeute = new HashSet<>();
    private @Nullable Meneur.Etape derniere;
    private long dernierAffichage;
    private boolean fini;
    private boolean rolesComptes;
    /** Le chat écrit de la meute et des morts : dans le journal du serveur, mais seulement à la fin (il trahirait les loups). */
    private final List<String> journalSecret = new ArrayList<>();

    PartieLoupGarou(Partie partie, ReglagesLoupGarou reglages) {
        super(partie);
        this.reglages = reglages;
        this.prefixeSalle = "lg:" + partie.id() + "/";
    }

    public Partie partie() {
        return partie;
    }

    @Nullable Meneur meneur() {
        return meneur;
    }

    private @Nullable LeqgPlugin leqg() {
        return partie.cadre().plugin() instanceof LeqgPlugin l ? l : null;
    }

    // ════════════════════════════════════════════════════════════
    //  Départ, tick, fin
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        Map<UUID, String> joueurs = new LinkedHashMap<>();
        List<Participant> parts = new ArrayList<>(partie.participants());
        parts.sort(java.util.Comparator.comparingInt(Participant::numero));
        for (Participant part : parts) {
            if (part.statut() != Participant.Statut.PARTI) {
                joueurs.put(part.id(), part.nom());
            }
        }
        meneur = new Meneur(reglages, this, this::present, partie.graine(), joueurs);
        for (Player p : ici()) {
            donnerLivre(p);
        }
        partie.cadre().plugin().getLogger().info("[minijeux] Loup-Garou " + partie.id() + " : "
                + joueurs.size() + " joueurs, mode " + reglages.modeTexte() + ".");
        meneur.demarrer(System.currentTimeMillis());
        synchroniser(System.currentTimeMillis(), true);
    }

    /** Ce joueur est-il à sa place : pas parti, connecté, dans l'arène ? */
    boolean present(UUID id) {
        Participant part = partie.participant(id);
        if (part == null || part.statut() == Participant.Statut.PARTI) {
            return false;
        }
        Player p = Bukkit.getPlayer(id);
        return p != null && partie.dansLArene(p);
    }

    /** Les participants (vivants ou morts, pas partis) dans l'arène. */
    private List<Player> ici() {
        List<Player> out = new ArrayList<>();
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            Player p = Bukkit.getPlayer(part.id());
            if (p != null && partie.dansLArene(p)) {
                out.add(p);
            }
        }
        return out;
    }

    @Override
    public void tick(long now) {
        Meneur m = meneur;
        if (m == null) {
            return;
        }
        m.tick(now);
        boolean seconde = now - dernierAffichage >= 1000;
        if (seconde) {
            dernierAffichage = now;
        }
        synchroniser(now, seconde);
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        Meneur m = meneur;
        if (m == null || !m.termine()) {
            return null;
        }
        compterRoles(m); // en même temps que les parties et les victoires du cadre
        return m.resultat();
    }

    @Override
    public Classement.Resultat finAuTemps() {
        Meneur m = meneur;
        if (m != null) {
            m.arreter(PartieLG.Vainqueur.MAUDIT, System.currentTimeMillis());
            compterRoles(m);
        }
        return Classement.Resultat.sansGagnant("Temps écoulé : le village est maudit");
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        Meneur m = meneur;
        if (m == null) {
            return super.ligneVivants(vivants);
        }
        int n = m.partie().vivants().size();
        return "<green>●</green> <white>" + Classement.enVie(n);
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        Meneur m = meneur;
        if (m == null || m.etape() == Meneur.Etape.FIN) {
            return null;
        }
        long reste = Math.max(0, m.fin() - now);
        return "<gray>⏱ <white>" + minutes((reste + 999) / 1000);
    }

    @Override
    public List<String> lignes(Player viewer) {
        Meneur m = meneur;
        if (m == null) {
            return List.of();
        }
        List<String> l = new ArrayList<>();
        Meneur.Etape e = m.etape();
        String moment = e == Meneur.Etape.CHOIX_DU_MODE || e == Meneur.Etape.DISTRIBUTION ? ""
                : e.nuit() ? "<blue>☾ Nuit " + m.jour() + "</blue> <dark_gray>— "
                : "<yellow>☀ Jour " + m.jour() + "</yellow> <dark_gray>— ";
        l.add(moment + "<white>" + e.nom());
        Habitant h = m.habitant(viewer.getUniqueId());
        if (h != null && h.role() != null) {
            String c = h.estLoup() ? "red" : "green";
            l.add("<gray>Ton rôle : <" + c + ">" + h.role().nom() + "</" + c + ">" + (h.vivant() ? "" : " <dark_gray>(mort)"));
        }
        UUID maire = m.partie().maire();
        if (maire != null) {
            l.add("<gray>Maire : <gold>" + Msg.mini().escapeTags(m.partie().nom(maire)));
        }
        return l;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Meneur m = meneur;
        Habitant h = m == null ? null : m.habitant(viewer.getUniqueId());
        if (h == null || h.role() == null) {
            return null;
        }
        return "<gray>Tu étais <white>" + h.role().article() + "</white>" + (h.vivant() ? ", toujours en vie." : ".");
    }

    @Override
    public void elimine(Participant part, @Nullable Player killer) {
        if (part.statut() != Participant.Statut.PARTI) {
            return; // une mort du jeu : déjà prise en compte par le meneur
        }
        // un joueur parti : il meurt dans le jeu (ses décisions tombent) ; on ne retire que ce que le jeu lui montre
        Meneur m = meneur;
        if (m != null) {
            m.abandon(part.id(), System.currentTimeMillis());
        }
        oublier(part.id());
    }

    /** Retire ce que la partie montre à ce joueur (barre, heure, salon, équipe) sans toucher à son état. */
    private void oublier(UUID id) {
        LeqgPlugin l = leqg();
        if (l != null) {
            l.sallesJeu().poser(id, null);
        }
        Player pl = Bukkit.getPlayer(id);
        if (pl != null) {
            pl.hideBossBar(barre);
            pl.resetPlayerTime();
            retirerEquipe(pl);
        }
        barreVue.remove(id);
        heures.remove(id);
        aveugles.remove(id);
        enMeute.remove(id);
    }

    @Override
    public void finir() {
        fini = true;
        Meneur m = meneur;
        if (m != null) {
            compterRoles(m);
        }
        viderJournal();
        for (Participant part : partie.participants()) {
            Player p = Bukkit.getPlayer(part.id());
            if (p != null) {
                retirerEquipe(p);
            }
        }
        retirerSalles();
        // ceux qui dorment rouvrent les yeux pour l'écran de fin (seulement dans l'arène)
        for (Player p : partie.joueursDansLArene()) {
            if (aveugles.remove(p.getUniqueId())) {
                p.removePotionEffect(PotionEffectType.BLINDNESS);
            }
            p.setPlayerTime(HEURE_JOUR, false);
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuLoupGarou) {
                p.closeInventory();
            }
        }
    }

    @Override
    public void nettoyer() {
        fini = true;
        viderJournal();
        retirerSalles();
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.hideBossBar(barre);
            }
        }
        barreVue.clear();
        for (Participant part : partie.participants()) {
            Player pl = Bukkit.getPlayer(part.id());
            if (pl != null) {
                pl.resetPlayerTime();
                retirerEquipe(pl);
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            p.resetPlayerTime();
            if (aveugles.remove(p.getUniqueId())) {
                p.removePotionEffect(PotionEffectType.BLINDNESS);
            }
        }
        heures.clear();
        aveugles.clear();
        enMeute.clear();
    }

    private void retirerSalles() {
        LeqgPlugin l = leqg();
        if (l != null) {
            l.sallesJeu().retirerSi(s -> s.nom().startsWith(prefixeSalle));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Ce que voit et entend chacun
    // ════════════════════════════════════════════════════════════

    private void synchroniser(long now, boolean seconde) {
        Meneur m = meneur;
        if (m == null || fini) {
            return;
        }
        Meneur.Etape e = m.etape();
        boolean change = e != derniere;
        derniere = e;
        LeqgPlugin l = leqg();
        SallesJeu salles = l == null ? null : l.sallesJeu();
        String monde = partie.world().getName();
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            Participant part = partie.participant(id);
            boolean joueur = part != null && part.statut() != Participant.Statut.PARTI;
            // un mort pour de bon devient spectateur (au cas où l'annonce l'aurait raté)
            if (joueur && part.enVie() && m.spectateur(id)) {
                partie.eliminer(p, null, null);
            }
            boolean enJeu = joueur && part.enVie();
            // la nuit : les yeux fermés de ceux qui dorment, l'heure de chacun
            boolean dort = enJeu && e.nuit() && !m.eveille(id);
            if (dort) {
                PotionEffect pe = p.getPotionEffect(PotionEffectType.BLINDNESS);
                if (pe == null || pe.getDuration() < 60) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, AVEUGLE_TICKS, 0, false, false, false));
                }
                aveugles.add(id);
            } else if (aveugles.remove(id)) {
                p.removePotionEffect(PotionEffectType.BLINDNESS);
            }
            long heure = e.nuit() ? HEURE_NUIT : HEURE_JOUR;
            Long avant = heures.get(id);
            if (avant == null || avant != heure) {
                p.setPlayerTime(heure, false);
                heures.put(id, heure);
            }
            // le salon (chat et vocal)
            if (salles != null) {
                salles.poser(id, salle(m, id, joueur, monde));
            }
            if (enJeu && seconde) {
                garderLivre(p);
                statut(m, p);
            }
            // un menu ouvert : à jour, ou fermé quand il n'y a plus rien à y faire
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuLoupGarou menu
                    && menu.jeu() == this) {
                if (change && m.action(id) == Meneur.Action.AUCUNE && menu.action()) {
                    p.closeInventory();
                } else if (seconde || change) {
                    menu.dessiner();
                }
            }
        }
        if (seconde || change) {
            meute(m);
            afficherBarre(m, now);
        }
    }

    /**
     * Les rôles joués (stats des mini-jeux, à part de la survie : {@code mj.loupgarou.role.<rôle>}), une seule fois et
     * seulement à la fin de la partie : pendant, un compteur qui bouge dans {@code /stat} trahirait un loup.
     */
    private void compterRoles(Meneur m) {
        if (rolesComptes) {
            return;
        }
        rolesComptes = true;
        try {
            for (Map.Entry<UUID, Role> e : m.rolesACompter().entrySet()) {
                fr.leqg.core.stats.Compteurs.ajouter(e.getKey(), "mj." + LoupGarouTranquille.ID + ".role." + e.getValue().cle(), 1);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(java.util.logging.Level.FINE, "Loup-Garou : stats des rôles", t);
        }
    }

    /** Le salon de ce joueur : celui que le meneur lui donne, « village » sinon ; les visiteurs sont avec les morts. */
    private SallesJeu.Salle salle(Meneur m, UUID id, boolean joueur, String monde) {
        String s = joueur ? m.salle(id) : "morts";
        if (joueur && m.habitant(id) == null) {
            s = "morts"; // inscrit à la partie mais sans place dans le jeu (parti pendant le vote du mode, revenu)
        }
        if (s == null) {
            return new SallesJeu.Salle(monde, prefixeSalle + "village", "<gold>[Village]</gold>");
        }
        return switch (s) {
            case "meute" -> new SallesJeu.Salle(monde, prefixeSalle + "meute", "<dark_red>🐺 [Meute]</dark_red>");
            case "morts" -> new SallesJeu.Salle(monde, prefixeSalle + "morts", "<dark_gray>☠ [Morts]</dark_gray>");
            default -> new SallesJeu.Salle(monde, prefixeSalle + "dort/" + id, "<dark_blue>💤</dark_blue>");
        };
    }

    /** Les pseudos des loups en rouge, dans le tableau des loups vivants seulement. */
    private void meute(Meneur m) {
        List<String> loups = new ArrayList<>();
        for (Habitant h : m.partie().loups()) {
            if (h.vivant()) {
                loups.add(h.nom());
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            Habitant h = m.habitant(id);
            boolean loup = h != null && h.vivant() && h.estLoup() && m.etape() != Meneur.Etape.FIN;
            if (!loup) {
                if (enMeute.remove(id)) {
                    retirerEquipe(p);
                }
                continue;
            }
            Scoreboard sb = partie.cadre().tableau().scoreboard(id);
            if (sb == null) {
                continue;
            }
            Team t = sb.getTeam(EQUIPE_MEUTE);
            if (t == null) {
                t = sb.registerNewTeam(EQUIPE_MEUTE);
                t.color(NamedTextColor.RED);
                t.prefix(Msg.mm("<dark_red>🐺 "));
            }
            for (String e : List.copyOf(t.getEntries())) {
                if (!loups.contains(e)) {
                    t.removeEntry(e);
                }
            }
            for (String n : loups) {
                if (!t.hasEntry(n)) {
                    t.addEntry(n);
                }
            }
            enMeute.add(id);
        }
    }

    private void retirerEquipe(Player p) {
        Scoreboard sb = partie.cadre().tableau().scoreboard(p.getUniqueId());
        if (sb == null) {
            return;
        }
        Team t = sb.getTeam(EQUIPE_MEUTE);
        if (t != null) {
            t.unregister();
        }
    }

    /** La barre du haut : l'étape et le temps qui reste. */
    private void afficherBarre(Meneur m, long now) {
        Meneur.Etape e = m.etape();
        Set<UUID> doivent = new HashSet<>();
        if (e != Meneur.Etape.FIN) {
            for (Player p : partie.joueursDansLArene()) {
                doivent.add(p.getUniqueId());
            }
        }
        for (UUID id : new ArrayList<>(barreVue)) {
            if (!doivent.contains(id)) {
                Player pl = Bukkit.getPlayer(id);
                if (pl != null) {
                    pl.hideBossBar(barre);
                }
                barreVue.remove(id);
            }
        }
        if (doivent.isEmpty()) {
            return;
        }
        long total = Math.max(1, m.fin() - m.debut());
        long reste = Math.max(0, m.fin() - now);
        String moment = e == Meneur.Etape.CHOIX_DU_MODE || e == Meneur.Etape.DISTRIBUTION ? "<gold>🐺 Loup-Garou"
                : e.nuit() ? "<blue>☾ Nuit " + m.jour() : "<yellow>☀ Jour " + m.jour();
        barre.name(Msg.mm(moment + " <dark_gray>— <white>" + e.nom() + " <gray>— " + minutes((reste + 999) / 1000)));
        barre.progress(Math.max(0f, Math.min(1f, (float) reste / total)));
        barre.color(e.nuit() ? BossBar.Color.BLUE : e == Meneur.Etape.VOTE || e == Meneur.Etape.SECOND_TOUR
                ? BossBar.Color.RED : BossBar.Color.YELLOW);
        for (UUID id : doivent) {
            if (barreVue.add(id)) {
                Player pl = Bukkit.getPlayer(id);
                if (pl != null) {
                    pl.showBossBar(barre);
                }
            }
        }
    }

    /** La ligne au-dessus de la barre d'objets : ce que ce joueur a à faire (ou qu'il dort). */
    private void statut(Meneur m, Player p) {
        UUID id = p.getUniqueId();
        Meneur.Action a = m.action(id);
        String t = switch (a) {
            case MODE -> m.voteMode(id) == null ? "<yellow>Vote pour le mode de jeu</yellow> <gray>(clic droit sur le livre)"
                    : "<gray>Tu as voté : <white>" + m.voteMode(id).nom();
            case CUPIDON -> "<light_purple>Désigne deux amoureux</light_purple> <gray>(clic droit sur le livre)";
            case VOYANTE -> "<aqua>Choisis qui sonder</aqua> <gray>(clic droit sur le livre)";
            case SALVATEUR -> "<yellow>Choisis qui protéger</yellow> <gray>(clic droit sur le livre)";
            case LOUPS -> "<red>Choisissez votre victime</red> <gray>(clic droit sur le livre)";
            case PETITE_FILLE -> "<light_purple>Tu ne dors pas… espionner ?</light_purple> <gray>(clic droit sur le livre)";
            case SORCIERE -> "<dark_green>Tes potions</dark_green> <gray>(clic droit sur le livre)";
            case DECISION -> "<gold>Ta décision</gold> <gray>(clic droit sur le livre)";
            case BOUC -> "<gold>Choisis qui votera demain</gold> <gray>(clic droit sur le livre)";
            case ELECTION -> "<gold>Élis le Maire</gold> <gray>(clic droit sur le livre)";
            case DEBAT -> m.pret(id) ? "<green>Tu es prêt à voter</green> <gray>(" + m.prets() + " sur "
                    + m.presentsVivants().size() + ")" : "<yellow>Débattez !</yellow> <gray>Prêt à voter ? Ton livre.";
            case VOTE -> "<red>Vote : qui élimine-t-on ?</red> <gray>(clic droit sur le livre)";
            case AUCUNE -> m.etape().nuit() && !m.eveille(id) ? "<blue>💤 Tu dors…" : null;
        };
        if (t != null) {
            partie.cadre().msg().actionBar(p, t);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le livre du menu
    // ════════════════════════════════════════════════════════════

    static ItemStack livre() {
        ItemStack it = ItemStack.of(Material.BOOK);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<gold>Mon menu</gold> <gray>(clic droit)"));
        it.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(Msg.mm("<!i><gray>Ton rôle, tes actions"),
                Msg.mm("<!i><gray>et les votes du village."))));
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, MENU));
        Keys.markCustom(it);
        return it;
    }

    static boolean estLivre(@Nullable ItemStack it) {
        return it != null && !it.isEmpty() && it.hasItemMeta()
                && MENU.equals(it.getPersistentDataContainer().get(Keys.of(OBJET), PersistentDataType.STRING));
    }

    private void donnerLivre(Player p) {
        p.getInventory().setItem(4, livre());
        p.getInventory().setHeldItemSlot(4);
    }

    private void garderLivre(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (estLivre(it)) {
                return;
            }
        }
        p.getInventory().setItem(4, livre());
    }

    @Override
    public void evenement(Player p, Event e) {
        if (e instanceof PlayerInteractEvent ie) {
            if (ie.getAction() == Action.PHYSICAL) {
                return;
            }
            ie.setCancelled(true); // rien à ouvrir ni à allumer autour du feu
            if (ie.getAction() == Action.RIGHT_CLICK_AIR || ie.getAction() == Action.RIGHT_CLICK_BLOCK
                    || estLivre(ie.getItem())) {
                ouvrir(p.getUniqueId());
            }
        } else if (e instanceof InventoryClickEvent ce) {
            ce.setCancelled(true); // le livre reste où il est
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le chat des salons
    // ════════════════════════════════════════════════════════════

    /** Un message écrit par ce joueur dans son salon (thread principal) : à ceux qui l'entendent, et à l'écoute admin. */
    public void ecrire(Player p, String texte) {
        LeqgPlugin l = leqg();
        if (l == null || fini) {
            return;
        }
        SallesJeu.Salle s = l.sallesJeu().salle(p.getUniqueId(), p.getWorld().getName());
        if (s == null || !partie.dansLArene(p)) {
            return;
        }
        if (s.nom().startsWith(prefixeSalle + "dort/")) {
            partie.cadre().msg().actionBar(p, "<blue>💤 Tu dors : pas un mot avant le lever du jour.");
            return;
        }
        String t = texte.strip();
        if (t.isEmpty()) {
            return;
        }
        if (l.chat() != null && l.isModuleActive("chat")) {
            t = l.chat().filtrer(p, t, "Loup-Garou");
            if (t == null) {
                return;
            }
        }
        Component ligne = Msg.mm(s.etiquette() + " <white><n></white><dark_gray> : </dark_gray><gray><m>",
                Msg.p("n", p.getName()), Msg.p("m", t));
        String monde = partie.world().getName();
        for (Player x : partie.joueursDansLArene()) {
            SallesJeu.Salle sx = l.sallesJeu().salle(x.getUniqueId(), monde);
            if (x.equals(p) || (sx != null && VoiceRouter.entend(sx.nom(), s.nom()))) {
                x.sendMessage(ligne);
            }
        }
        // l'écoute admin (annoncée comme d'habitude) le lit aussi, si l'admin n'est pas dans l'arène
        for (UUID admin : l.spy().spies()) {
            Player a = Bukkit.getPlayer(admin);
            if (a != null && !partie.dansLArene(a) && l.spy().shouldHear(admin, p.getUniqueId())) {
                a.sendMessage(Msg.mm("<dark_aqua>👂 [Écoute]</dark_aqua> <gray>(Loup-Garou)</gray> ").append(ligne));
            }
        }
        // comme tout le chat écrit : dans le journal du serveur ; la meute et les morts seulement à la fin
        String journal = "[Loup-Garou " + partie.id() + "] " + Msg.plain(Msg.mm(s.etiquette())) + " " + p.getName() + " : " + t;
        if (journalTout(s.nom(), prefixeSalle)) {
            partie.cadre().plugin().getLogger().info(journal);
        } else {
            journalSecret.add(journal);
        }
    }

    /** Le chat de ce salon va-t-il tout de suite dans le journal du serveur ? Oui pour le village ; la meute et les morts, à la fin. */
    static boolean journalTout(String salle, String prefixe) {
        return salle.equals(prefixe + "village");
    }

    private void viderJournal() {
        if (journalSecret.isEmpty()) {
            return;
        }
        partie.cadre().plugin().getLogger().info("[Loup-Garou " + partie.id() + "] Le chat de la meute et des morts,"
                + " gardé jusqu'à la fin :");
        for (String l : journalSecret) {
            partie.cadre().plugin().getLogger().info(l);
        }
        journalSecret.clear();
    }

    // ════════════════════════════════════════════════════════════
    //  Ce que le meneur montre (Meneur.Sortie)
    // ════════════════════════════════════════════════════════════

    @Override
    public void annonce(String texte) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().raw(p, "<gold>🔥</gold> " + texte);
        }
    }

    @Override
    public void titre(String titre, String sousTitre) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, titre, sousTitre, 5, 50, 10);
        }
    }

    @Override
    public void prive(UUID id, String texte) {
        Player p = joueur(id);
        if (p != null) {
            partie.cadre().msg().raw(p, "<dark_gray>🔒</dark_gray> " + texte);
        }
    }

    @Override
    public void titrePrive(UUID id, String titre, String sousTitre) {
        Player p = joueur(id);
        if (p != null) {
            partie.cadre().msg().title(p, titre, sousTitre, 5, 60, 10);
        }
    }

    @Override
    public void ouvrir(UUID id) {
        Player p = joueur(id);
        Meneur m = meneur;
        if (p == null || m == null || p.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuLoupGarou menu && menu.jeu() == this) {
            menu.dessiner();
            return;
        }
        MenuLoupGarou menu = new MenuLoupGarou(this, id);
        p.openInventory(menu.getInventory());
    }

    @Override
    public void mort(UUID id) {
        Player p = joueur(id);
        Participant part = partie.participant(id);
        if (p == null || part == null || !part.enVie()) {
            return;
        }
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuLoupGarou) {
            p.closeInventory();
        }
        aveugles.remove(id);
        partie.eliminer(p, null, null);
        partie.cadre().msg().title(p, "<dark_gray>☠ Tu es mort", "<gray>Tu entends tout ; seuls les morts t'entendent",
                5, 60, 10);
        partie.cadre().msg().raw(p, "<dark_gray>☠ Tu rejoins les morts :</dark_gray> <gray>tu regardes la partie, tu"
                + " entends tout le monde, mais seuls les morts t'entendent (chat et vocal). Pas un mot aux vivants !");
        LeqgPlugin l = leqg();
        if (l != null) {
            l.sallesJeu().poser(id, salle(meneur, id, true, partie.world().getName()));
        }
    }

    @Override
    public void son(String quoi) {
        for (Player p : partie.joueursDansLArene()) {
            Location at = p.getLocation();
            switch (quoi) {
                case "nuit" -> p.playSound(at, Sound.AMBIENT_CAVE, 0.6f, 1f);
                case "loups" -> p.playSound(at, Sound.ENTITY_WOLF_GROWL, 0.8f, 0.7f);
                case "aube" -> p.playSound(at, Sound.BLOCK_BELL_USE, 0.8f, 1.2f);
                case "mort" -> p.playSound(at, Sound.ENTITY_WITHER_DEATH, 0.25f, 1.6f);
                case "cloche" -> p.playSound(at, Sound.BLOCK_BELL_RESONATE, 0.7f, 1f);
                case "fin" -> p.playSound(at, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1f);
                default -> p.playSound(at, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1f);
            }
        }
    }

    /** Ce participant, s'il est dans l'arène (jamais un joueur ailleurs). */
    private @Nullable Player joueur(UUID id) {
        Player p = Bukkit.getPlayer(id);
        return p != null && partie.dansLArene(p) ? p : null;
    }

    /** La place de ce participant autour du feu (pour {@link EcouteurLoupGarou}), ou null. */
    @Nullable Location place(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        if (part == null) {
            return null;
        }
        PlanArene.Point pt = partie.plan().apparition(part.numero());
        return new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
    }

    static String minutes(long sec) {
        return sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60;
    }

    /** Le rôle de ce joueur, pour le menu. */
    @Nullable Role role(UUID id) {
        Meneur m = meneur;
        Habitant h = m == null ? null : m.habitant(id);
        return h == null ? null : h.role();
    }
}
