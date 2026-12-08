package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Death Run (thread principal). Chaque manche : un piégeur (deux à partir de dix joueurs, en option)
 * part dans la cabine qui longe le parcours ; les coureurs attendent derrière la herse, puis partent ensemble. Le
 * piégeur déclenche les pièges (bouton face à chacun, ou la télécommande) ; chaque piège agit, se remet tout seul, puis
 * se recharge (voyant vert, orange, rouge, gris). Qui tombe ou se fait écraser est éliminé de la manche ; le premier
 * arrivé gagne. Les arrivés peuvent monter attraper le piégeur dans sa cabine (option). Seul : une visite du parcours,
 * les pièges se déclenchent tout seuls et l'on repart du dernier endroit sûr.
 */
final class PartieDeathRun extends Jeu {

    enum Phase { ROLES, COURSE, ENTRE, FINIE }

    static final long ROLES_MS = 6_000;
    static final long ENTRACTE_MS = 6_000;
    static final long REVANCHE_TICKS = 40;
    /** Après la capture du piégeur, le temps de fêter avant la fin de la manche. */
    static final long FETE_ATTRAPE_MS = 3_000;
    /** Combien de temps la barre d'action annonce le prochain piège à un coureur. */
    static final long ANNONCE_PIEGE_MS = 3_000;
    /** Les libellés du tableau (gris clair, lisibles sur le ciel). */
    static final String LIBELLE = "<#d4dbe0>";
    /** Un coureur touché par un piège dans ce délai, puis éliminé : le piège (et son piégeur) le comptent. */
    static final long CREDIT_MS = 5_000;
    static final String OBJET = "deathrun_objet";
    static final int CASE_TELECOMMANDE = 4;

    /** Les piégeurs de la dernière partie (évités à la suivante, si possible). Gardé d'une partie à l'autre. */
    private static final Set<UUID> AVANT = new HashSet<>();

    private final ReglagesDeathRun reglages;
    private final Circuit circuit;
    private final EtatPieges etat;
    private final Robot robot;
    private final SplittableRandom rng;
    private @Nullable Mecanique mecanique;
    private @Nullable BukkitTask tache;

    private Phase phase = Phase.ROLES;
    private long phaseJusqua;
    private int manche = 1;
    private int manchesTotal = 1;
    private long debutCourse = -1;
    private long dernierCompte = -1;
    private long dernierAffichage;
    private long dernierRobot;
    private boolean compte;
    private boolean attrape;
    private boolean grilleOuverte;
    private boolean robotAnnonce;
    private long chasseJusqua = -1;
    private long attrapeA = -1;
    private Classement.@Nullable Resultat resultat;
    private @Nullable Boolean soloAuDepart;

    /** Les piégeurs de cette manche, ceux qui l'ont déjà été, les coureurs de la manche, les arrivés dans l'ordre. */
    private final List<UUID> piegeurs = new ArrayList<>();
    private final Set<UUID> dejaPieges = new LinkedHashSet<>();
    private final Set<UUID> coureurs = new LinkedHashSet<>();
    private final List<UUID> arrives = new ArrayList<>();
    private final Map<UUID, Long> chronos = new HashMap<>();
    private int mortsManche;

    /** Qui a déclenché chaque piège en dernier ; le dernier piège qui a touché chaque coureur. */
    private final Map<Integer, UUID> declencheur = new HashMap<>();
    private final Map<UUID, long[]> touches = new HashMap<>();
    private final Map<UUID, Location> sur = new HashMap<>();
    private final Map<UUID, Location> enCabine = new HashMap<>();
    private final Map<UUID, Location> lieuMort = new HashMap<>();
    /** Le prochain piège annoncé à chaque coureur (barre d'action), et jusqu'à quand. */
    private final Map<UUID, long[]> annonce = new HashMap<>();

    // statistiques et bilan (toute la partie)
    private final Map<UUID, Integer> statArrivees = new HashMap<>();
    private final Map<UUID, Integer> statPieges = new HashMap<>();
    private final Map<UUID, Integer> statMorts = new HashMap<>();
    private final Map<UUID, Integer> statVictCoureur = new HashMap<>();
    private final Map<UUID, Integer> statVictPiegeur = new HashMap<>();
    private final Map<UUID, Long> meilleurTemps = new HashMap<>();
    private final Map<UUID, Integer> chutesSolo = new HashMap<>();

    private final BossBar barre = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();

    PartieDeathRun(Partie partie, ReglagesDeathRun reglages, Circuit circuit) {
        super(partie);
        this.reglages = reglages;
        this.circuit = circuit;
        this.etat = new EtatPieges(circuit.pieges(), reglages.rechargePourcent(), reglages.avertissementMs());
        this.robot = new Robot(partie.graine());
        this.rng = new SplittableRandom(partie.graine() ^ 0x632BE59BD9B4E019L);
    }

    private boolean solo() {
        return soloAuDepart != null ? soloAuDepart : partie.presents() <= 1;
    }

    private Mecanique meca() {
        if (mecanique == null) {
            mecanique = new Mecanique(partie.world(), circuit, partie.graine(), new Mecanique.Cible() {
                @Override
                public void touche(Player p, int index) {
                    touches.put(p.getUniqueId(), new long[]{index, System.currentTimeMillis()});
                }

                @Override
                public void ecrase(Player p, int index) {
                    touches.put(p.getUniqueId(), new long[]{index, System.currentTimeMillis()});
                    partie.mortelle(p, "s'est fait écraser", killerDe(index));
                }
            });
        }
        return mecanique;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation et départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.plan().generateur() instanceof GenerateurMaquette g && !g.invalides().isEmpty()) {
            partie.cadre().plugin().getLogger().warning("[minijeux] Death Run : " + TextUtil.count(g.invalides().size(),
                    "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : " + String.join(", ",
                    g.invalides()));
        }
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(circuit.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            try {
                w.setViewDistance(10);
            } catch (RuntimeException e) {
                // réglage refusé : on garde celui de l'arène
            }
        }
    }

    @Override
    public void demarrer() {
        soloAuDepart = partie.presents() <= 1;
        manchesTotal = solo() ? 1 : reglages.manchesPour(partie.presents());
        long now = System.currentTimeMillis();
        tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
        meca().poserEtiquettes();
        String carte = "<dark_red>Death Run</dark_red> <gray>· <aqua>" + circuit.carte().nom() + "</aqua>";
        if (solo()) {
            annoncer(carte + "<gray>, visite. Personne dans la cabine : "
                    + (reglages.piegesSeul() ? "les pièges se déclenchent tout seuls quand tu passes dessus. "
                    : "les pièges dorment. ") + "Si tu tombes, tu repars du dernier endroit sûr.");
        } else {
            annoncer(carte + "<gray>. Le <red>piégeur</red> déclenche les pièges depuis sa cabine ; les"
                    + " <green>coureurs</green> foncent vers l'arrivée. Le premier arrivé gagne"
                    + (manchesTotal > 1 ? " la manche (" + TextUtil.count(manchesTotal, "manche", "manches")
                    + ", " + (reglages.manchesPour(partie.presents()) > reglages.manches()
                    ? "chacun sera piégeur une fois" : "le plus de points gagne") + ")" : "") + ". "
                    + (reglages.avertissementMs() > 0 ? "Un cliquetis et de la fumée annoncent chaque piège : "
                    + "ouvre l'œil !" : "Les pièges partent sans prévenir : ouvre l'œil !"));
        }
        commencerManche(now, false);
    }

    /** Les rôles de la manche, la herse fermée, les pièges au repos ; le départ dans quelques secondes. */
    private void commencerManche(long now, boolean nouvelle) {
        if (nouvelle) {
            partie.nouvelleManche(0);
        }
        partie.entracte(false);
        meca().toutRemettre();
        etat.remettre();
        fermer(circuit.herseDepart());
        fermer(circuit.herseCabine());
        grilleOuverte = false;
        attrape = false;
        robotAnnonce = false;
        chasseJusqua = -1;
        attrapeA = -1;
        annonce.clear();
        lieuMort.clear();
        lampes(0);
        arrives.clear();
        chronos.clear();
        touches.clear();
        declencheur.clear();
        sur.clear();
        enCabine.clear();
        mortsManche = 0;
        debutCourse = -1;
        dernierCompte = -1;
        piegeurs.clear();
        coureurs.clear();
        List<UUID> presents = new ArrayList<>();
        List<Participant> tous = new ArrayList<>(partie.participants());
        tous.sort(Comparator.comparingInt(Participant::numero));
        for (Participant part : tous) {
            Player p = Bukkit.getPlayer(part.id());
            if (part.statut() != Participant.Statut.PARTI && p != null && partie.dansLArene(p)) {
                presents.add(part.id());
            }
        }
        if (!solo()) {
            piegeurs.addAll(Roles.choisir(presents, dejaPieges, AVANT,
                    reglages.piegeursPour(presents.size()), partie.graine() + manche * 7919L));
            dejaPieges.addAll(piegeurs);
        }
        int k = 0;
        for (UUID id : presents) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) {
                continue;
            }
            p.getInventory().clear();
            p.setFireTicks(0);
            if (piegeurs.contains(id)) {
                PlanArene.Point pt = circuit.piegeur().get(Math.min(k++, circuit.piegeur().size() - 1));
                p.teleport(new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch()));
                p.getInventory().setItem(CASE_TELECOMMANDE, telecommande());
                p.getInventory().setHeldItemSlot(CASE_TELECOMMANDE);
                partie.cadre().msg().title(p, piegeurs.size() > 1 ? "<red>Tu es piégeur !" : "<red>Tu es le piégeur !",
                        "<gray>Clique les boutons face aux pièges", 5, 60, 10);
                partie.cadre().msg().send(p, (piegeurs.size() > 1 ? "<red>Tu es l'un des deux piégeurs.</red>"
                        : "<red>Tu es le piégeur.</red>") + " <gray>Longe ta cabine et clique le"
                        + " <white>bouton</white> en face d'un piège (ou clic droit avec la <white>télécommande</white>)"
                        + " quand un coureur passe. Voyant <green>vert</green> : prêt ; <gold>orange</gold> : en marche ;"
                        + " <red>rouge</red> : il se recharge ; <dark_gray>gris</dark_gray> : déjà utilisé.");
                p.playSound(p.getLocation(), Sound.ENTITY_EVOKER_PREPARE_ATTACK, 0.8f, 1f);
            } else {
                coureurs.add(id);
                partie.cadre().msg().title(p, solo() ? "<green>Visite du parcours" : "<green>Tu es coureur !",
                        solo() ? "<gray>" + circuit.carte().nom() : "<gray>" + libellePiegeurs(piegeurs.size()) + " : <white>" + nomsPiegeurs(), 5, 60,
                        10);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f);
            }
        }
        if (!solo() && !piegeurs.isEmpty()) {
            String qui = (piegeurs.size() > 1 ? "les piégeurs sont " : "le piégeur est ") + "<red>" + nomsPiegeurs()
                    + "</red>.";
            annoncer("<gray>" + (manchesTotal > 1 ? mancheTexteMaj() + " : " + qui
                    : Character.toUpperCase(qui.charAt(0)) + qui.substring(1)));
        }
        phase = Phase.ROLES;
        phaseJusqua = now + ROLES_MS;
    }

    /** Fin du compte à rebours : la herse s'ouvre, on court. */
    private void partir(long now) {
        phase = Phase.COURSE;
        debutCourse = now;
        ouvrir(circuit.herseDepart());
        lampes(4);
        World w = partie.world();
        w.playSound(new Location(w, 0.5, Parcours.BASE + 3, 0.5), Sound.BLOCK_IRON_DOOR_OPEN, 1.5f, 0.6f);
        for (Player p : partie.joueursDansLArene()) {
            boolean piegeur = piegeurs.contains(p.getUniqueId());
            partie.cadre().msg().title(p, "<green>Partez !", piegeur ? "<gray>À tes boutons !"
                    : "<gray>Fonce vers l'arrivée", 0, 25, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        }
        if (piegeurs.isEmpty() && solo() && reglages.piegesSeul()) {
            robotAnnonce = true;
        } else if (!solo() && !piegeurs.isEmpty() && robotActif() && !robotAnnonce) {
            // le piégeur est parti avant le départ
            robotAnnonce = true;
            annoncer("<gray>Plus de piégeur : <white>les pièges se déclenchent tout seuls</white>.");
        }
    }

    /**
     * Les trois lampes au-dessus de la herse : éteintes (0), puis rouge (1), orange (2), jaune (3) au fil du compte à
     * rebours, et toutes vertes au départ (4).
     */
    private void lampes(int etape) {
        String[] c = {"minecraft:red_concrete", "minecraft:orange_concrete", "minecraft:yellow_concrete"};
        List<Bloc> l = Parcours.lampesDepart();
        World w = partie.world();
        for (int i = 0; i < l.size(); i++) {
            String e = etape >= 4 ? "minecraft:lime_concrete" : i < etape ? c[i] : Parcours.LAMPE_ETEINTE;
            Block b = w.getBlockAt(l.get(i).x(), l.get(i).y(), l.get(i).z());
            if (!b.getBlockData().getAsString().equals(e)) {
                b.setBlockData(Bukkit.createBlockData(e), false);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick : pièges, fosse, arrivée, cabine
    // ════════════════════════════════════════════════════════════

    private void chaqueTick() {
        if (partie.nettoyee()) {
            return;
        }
        if (partie.etat() != Cycle.Etat.EN_COURS) {
            // pendant les résultats aussi : la barre et l'heure du jeu ne suivent pas qui repart en survie
            seulementDansLArene();
            return;
        }
        long now = System.currentTimeMillis();
        try {
            for (EtatPieges.Changement ch : etat.avancer(now)) {
                Piege p = circuit.pieges().get(ch.index());
                if (ch.avant() == EtatPieges.Etat.ACTIF) {
                    meca().remettre(ch.index());
                }
                meca().voyants(p, ch.apres());
                if (ch.apres() == EtatPieges.Etat.PRET) {
                    for (UUID id : piegeurs) {
                        Player pl = Bukkit.getPlayer(id);
                        if (pl != null && partie.dansLArene(pl) && Math.abs(pl.getLocation().getX() - p.milieu()) < 10) {
                            pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.5f, 1.6f);
                        }
                    }
                }
            }
            List<Player> enCourse = new ArrayList<>();
            for (UUID id : coureurs) {
                Participant part = partie.participant(id);
                Player p = Bukkit.getPlayer(id);
                if (part == null || !part.enVie() || p == null || !partie.dansLArene(p)
                        || p.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
                if (!surveillerCoureur(p, now)) {
                    continue;
                }
                if (!arrives.contains(id) && phase == Phase.COURSE) {
                    enCourse.add(p);
                }
            }
            for (UUID id : piegeurs) {
                Participant part = partie.participant(id);
                Player p = Bukkit.getPlayer(id);
                if (part != null && part.enVie() && p != null && partie.dansLArene(p)
                        && p.getGameMode() != GameMode.SPECTATOR) {
                    surveillerPiegeur(p);
                }
            }
            if (phase == Phase.COURSE) {
                meca().tick(etat, enCourse, now);
                if (robotActif() && now - dernierRobot >= 500) {
                    dernierRobot = now;
                    boolean[] prets = new boolean[etat.taille()];
                    for (int i = 0; i < prets.length; i++) {
                        prets[i] = etat.etat(i) == EtatPieges.Etat.PRET;
                    }
                    List<Double> xs = enCourse.stream().map(p -> p.getLocation().getX()).toList();
                    int i = robot.choisir(circuit.pieges(), prets, xs);
                    if (i >= 0) {
                        declencher(i, null, now);
                    }
                }
            }
            if (now - dernierAffichage >= 500) {
                dernierAffichage = now;
                afficher(now);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "Death Run : erreur pendant la manche", t);
        }
    }

    /** Les pièges se déclenchent-ils tout seuls (seul, ou plus de piégeur dans la cabine) ? */
    private boolean robotActif() {
        if (attrape) {
            return false;
        }
        if (solo() || !reglages.piegesSeul()) {
            return solo() && reglages.piegesSeul();
        }
        for (UUID id : piegeurs) {
            Participant part = partie.participant(id);
            if (part != null && (part.enVie() || part.statut() == Participant.Statut.ELIMINE)) {
                return false; // un piégeur encore là, ou attrapé (ses pièges ne repartent pas tout seuls)
            }
        }
        return true;
    }

    /** Un coureur : fosse, arrivée, endroit sûr, et jamais hors du parcours. false s'il vient d'être éliminé. */
    private boolean surveillerCoureur(Player p, long now) {
        Location l = p.getLocation();
        UUID id = p.getUniqueId();
        if (phase == Phase.COURSE && circuit.dansLaFosse(l.getX(), l.getY())) {
            partie.mortelle(p, "est tombé dans la fosse", null);
            Participant part = partie.participant(id);
            return part != null && part.enVie();
        }
        boolean arrive = arrives.contains(id);
        if (phase == Phase.COURSE && !arrive && circuit.arrive(l.getX())) {
            arriver(p, now);
            arrive = true;
        }
        // un arrivé reste dans la salle d'arrivée (et la cabine, pour la chasse) : revenu dans le couloir, il tomberait
        // dans une fosse d'où rien ne le sort (il ne peut plus être éliminé)
        boolean permis = circuit.permisCoureur(l.getX(), l.getY(), l.getZ(), arrive && grilleOuverte)
                && (!arrive || circuit.permisArrive(l.getX(), l.getY(), l.getZ(), grilleOuverte));
        if (!permis) {
            Location back = sur.get(id);
            if (back != null && arrive && !circuit.permisArrive(back.getX(), back.getY(), back.getZ(), false)) {
                back = null;
            }
            if (back == null) {
                PlanArene.Point pt = arrive ? circuit.arrivee() : circuit.apparitions().getFirst();
                back = new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
            }
            back = back.clone();
            back.setYaw(l.getYaw());
            back.setPitch(l.getPitch());
            p.teleport(back);
            p.setVelocity(new Vector());
            p.setFallDistance(0);
            return true;
        }
        // le dernier endroit sûr : posé, hors d'une zone de piège, sur le sol du parcours
        if (p.isOnGround() && circuit.piegeA(l.getX(), l.getY(), l.getZ()) == null
                && l.getY() >= circuit.solA(l.getX()) + 0.9 && !circuit.dansLaCabine(l.getX(), l.getY(), l.getZ())) {
            sur.put(id, l.clone());
        }
        if (p.getAllowFlight() && p.getGameMode() != GameMode.CREATIVE) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
        return true;
    }

    /** Un piégeur : toujours dans sa cabine. */
    private void surveillerPiegeur(Player p) {
        Location l = p.getLocation();
        if (circuit.dansLaCabine(l.getX(), l.getY(), l.getZ())) {
            if (p.isOnGround()) {
                enCabine.put(p.getUniqueId(), l.clone());
            }
            return;
        }
        Location back = enCabine.get(p.getUniqueId());
        if (back == null) {
            PlanArene.Point pt = circuit.piegeur().getFirst();
            back = new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
        }
        back = back.clone();
        back.setYaw(l.getYaw());
        back.setPitch(l.getPitch());
        p.teleport(back);
        p.setVelocity(new Vector());
        if (p.getAllowFlight()) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }

    /** Un coureur passe la ligne d'arrivée. */
    private void arriver(Player p, long now) {
        UUID id = p.getUniqueId();
        arrives.add(id);
        sur.remove(id); // le dernier endroit sûr était dans le couloir : désormais, la salle d'arrivée
        int rang = arrives.size();
        long ms = now - debutCourse;
        chronos.put(id, ms);
        meilleurTemps.merge(id, ms, Math::min);
        statArrivees.merge(id, 1, Integer::sum);
        Participant part = partie.participant(id);
        if (!solo() && part != null) {
            part.ajouterScore(Bareme.arrivee(rang));
        }
        p.setFireTicks(0);
        p.setHealth(Math.min(p.getHealth() + 20, 20));
        String nom = Msg.mini().escapeTags(p.getName());
        if (solo()) {
            partie.cadre().msg().title(p, "<gold>Arrivé !", "<gray>en <white>" + Bareme.chrono(ms)
                    + (chutesSolo.getOrDefault(id, 0) > 0 ? "</white> · " + TextUtil.count(chutesSolo.get(id),
                    "chute", "chutes") : ""), 5, 60, 15);
        } else {
            partie.cadre().msg().title(p, rang == 1 ? "<gold>Premier !" : "<yellow>Arrivé " + Bareme.rang(rang) + " !",
                    "<gray>en <white>" + Bareme.chrono(ms), 5, 50, 10);
            annoncer("<green>" + nom + "</green> <gray>arrive " + Bareme.rang(rang) + " en <white>" + Bareme.chrono(ms)
                    + "</white>" + (rang == 1 ? " !" : "."));
        }
        p.playSound(p.getLocation(), rang == 1 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP,
                0.8f, 1.2f);
        if (rang == 1) {
            feux(new Location(partie.world(), circuit.xArrivee() + 9.5, circuit.solA(circuit.xArrivee()) + 3, 0.5), 3);
        }
        // la chasse : la grille de la cabine s'ouvre aux arrivés, avec une épée en bois
        if (!solo() && reglages.chasse() && !attrape && piegeurEnVie()) {
            if (!grilleOuverte) {
                grilleOuverte = true;
                ouvrir(circuit.herseCabine());
                World w = partie.world();
                w.playSound(new Location(w, circuit.xArrivee() + Parcours.GRILLE + 0.5,
                        circuit.solA(circuit.xArrivee()) + 6, 6.5), Sound.BLOCK_IRON_DOOR_OPEN, 1.5f, 0.7f);
                for (UUID pid : piegeurs) {
                    Player pl = Bukkit.getPlayer(pid);
                    if (pl != null && partie.dansLArene(pl)) {
                        partie.cadre().msg().title(pl, "", "<red>Les arrivés viennent te chercher !", 0, 40, 10);
                    }
                }
            }
            ItemStack epee = ItemStack.of(Material.WOODEN_SWORD);
            epee.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<white>Épée de la chasse"));
            epee.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                    Msg.mm("<!i><gray>Monte l'escalier au fond de la salle"),
                    Msg.mm("<!i><gray>et attrape le piégeur. Un coup suffit !"))));
            Keys.markCustom(epee);
            p.getInventory().setItem(0, epee);
            p.getInventory().setHeldItemSlot(0);
            partie.cadre().msg().send(p, "<gray>La grille de la cabine est ouverte : monte l'escalier au fond de la"
                    + " salle et <red>attrape le piégeur</red>. Un coup d'épée suffit !");
        }
    }

    /** Les autres piégeurs encore en jeu (en vie, pas partis) que celui-ci. */
    private List<UUID> autresPiegeursEnJeu(UUID sauf) {
        List<UUID> out = new ArrayList<>();
        for (UUID u : piegeurs) {
            Participant part = partie.participant(u);
            if (!u.equals(sauf) && part != null && part.enVie()) {
                out.add(u);
            }
        }
        return out;
    }

    private boolean piegeurEnVie() {
        for (UUID id : piegeurs) {
            Participant part = partie.participant(id);
            if (part != null && part.enVie()) {
                return true;
            }
        }
        return false;
    }

    // ════════════════════════════════════════════════════════════
    //  Les pièges
    // ════════════════════════════════════════════════════════════

    /**
     * Déclenche un piège (par un piégeur, ou tout seul) ; false s'il ne part pas.
     *
     * @param qui le piégeur, ou null pour le déclenchement automatique
     */
    boolean declencher(int i, @Nullable Player qui, long now) {
        if (phase != Phase.COURSE || attrape) {
            if (qui != null) {
                partie.cadre().msg().actionBar(qui, phase == Phase.ROLES ? "<yellow>Attends le départ des coureurs !"
                        : "<gray>Les pièges sont arrêtés.");
            }
            return false;
        }
        Piege p = circuit.pieges().get(i);
        if (!etat.declencher(i, now)) {
            if (qui != null) {
                EtatPieges.Etat e = etat.etat(i);
                String txt = switch (e) {
                    case ACTIF -> "<gold>" + p.nom() + " : déjà en marche";
                    case RECHARGE -> "<red>" + p.nom() + " : se recharge (" + (etat.reste(i, now) + 999) / 1000 + " s)";
                    case EPUISE -> "<dark_gray>" + p.nom() + " : déjà utilisé dans cette manche";
                    case PRET -> "";
                };
                partie.cadre().msg().actionBar(qui, txt);
                qui.playSound(qui.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.6f, 1f);
            }
            return false;
        }
        meca().declencher(i, now, etat.avertissement());
        meca().voyants(p, EtatPieges.Etat.ACTIF);
        if (qui != null) {
            declencheur.put(i, qui.getUniqueId());
            statPieges.merge(qui.getUniqueId(), 1, Integer::sum);
            qui.playSound(qui.getLocation(), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 1f, 1f);
            partie.cadre().msg().actionBar(qui, "<green>" + p.nom() + " !");
        } else {
            declencheur.remove(i);
        }
        return true;
    }

    /** Le piégeur qui a déclenché ce piège (s'il est là), ou null. */
    private @Nullable Player killerDe(int index) {
        UUID id = declencheur.get(index);
        if (id == null) {
            return null;
        }
        Player p = Bukkit.getPlayer(id);
        return p != null && partie.dansLArene(p) ? p : null;
    }

    // ════════════════════════════════════════════════════════════
    //  Morts
    // ════════════════════════════════════════════════════════════

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        if (piegeurs.contains(id)) {
            // attrapé dans sa cabine par un arrivé ; quand c'était le dernier piégeur, plus de pièges pour cette manche
            // (à deux piégeurs, l'autre continue : la chasse aussi)
            List<UUID> autres = autresPiegeursEnJeu(id);
            boolean dernier = autres.isEmpty();
            if (dernier) {
                attrape = true;
                for (int i : etat.arreter()) {
                    meca().remettre(i);
                }
                for (Piege pg : circuit.pieges()) {
                    meca().voyants(pg, EtatPieges.Etat.EPUISE);
                }
            }
            if (killer != null) {
                Participant k = partie.participant(killer.getUniqueId());
                if (k != null) {
                    k.ajouterScore(2);
                }
            }
            Location la = p.getLocation();
            partie.eliminer(p, "s'est fait attraper dans sa cabine", killer);
            if (dernier) {
                annoncer("<gray>Plus de piégeur : <green>les pièges sont arrêtés</green> pour cette manche !");
                attrapeA = now;
            } else {
                annoncer("<gray>Un piégeur de moins ! Il reste <red>" + nomsDe(autres) + "</red> dans la cabine.");
            }
            String par = killer != null ? "<gray>par <white>" + Msg.mini().escapeTags(killer.getName()) : "";
            for (Player x : partie.joueursDansLArene()) {
                partie.cadre().msg().title(x, "<green>Piégeur attrapé !", par, 5, 50, 10);
                x.playSound(x.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
            }
            feux(la, 3);
            return true;
        }
        if (phase != Phase.COURSE || arrives.contains(id)) {
            soigner(p);
            Location ici = p.getLocation();
            if (arrives.contains(id) && !circuit.permisArrive(ici.getX(), ici.getY(), ici.getZ(), grilleOuverte)) {
                PlanArene.Point pt = circuit.arrivee();
                p.teleport(new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch()));
            }
            return true; // jamais avant le départ, ni une fois arrivé
        }
        long[] t = touches.get(id);
        int index = t != null && now - t[1] <= CREDIT_MS ? (int) t[0] : -1;
        if (solo()) {
            chutesSolo.merge(id, 1, Integer::sum);
            Location back = sur.get(id);
            if (back == null) {
                PlanArene.Point pt = circuit.apparitions().getFirst();
                back = new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
            }
            soigner(p);
            p.teleport(back);
            partie.cadre().msg().title(p, "<red>Raté !", index >= 0 ? "<gray>" + circuit.pieges().get(index).nom()
                    : "<gray>On repart d'un peu avant", 0, 30, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8f, 0.9f);
            return true;
        }
        lieuMort.put(id, p.getLocation());
        Player k = index >= 0 ? killerDe(index) : null;
        if (k == null && killer != null && piegeurs.contains(killer.getUniqueId())) {
            k = killer;
        }
        String c = index >= 0 ? "s'est fait piéger : « " + circuit.pieges().get(index).nom() + " »" : cause;
        mortsManche++;
        if (k != null) {
            statMorts.merge(k.getUniqueId(), 1, Integer::sum);
            Participant kp = partie.participant(k.getUniqueId());
            if (kp != null) {
                kp.ajouterScore(Bareme.piegeur(1, false));
            }
        }
        partie.eliminer(p, c, k);
        return true;
    }

    private void soigner(Player p) {
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setVelocity(new Vector());
        var attr = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        p.setHealth(attr == null ? 20 : attr.getValue());
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        Player pl = Bukkit.getPlayer(p.id());
        if (p.statut() == Participant.Statut.PARTI) {
            if (pl != null) {
                pl.hideBossBar(barre);
                if (heureVue.remove(p.id())) {
                    pl.resetPlayerTime();
                }
            }
            barreVue.remove(p.id());
            if (piegeurs.contains(p.id()) && phase == Phase.COURSE && !attrape && robotActif() && !robotAnnonce) {
                robotAnnonce = true;
                annoncer("<gray>Le piégeur est parti : <white>les pièges se déclenchent tout seuls</white>.");
            }
            return;
        }
        if (pl != null && p.statut() == Participant.Statut.ELIMINE && partie.dansLArene(pl)) {
            partie.cadre().msg().title(pl, "<red>Éliminé !", "<gray>Regarde la fin de la manche", 0, 40, 10);
            // la caméra au-dessus du couloir, juste derrière l'endroit de la chute, le regard vers l'arrivée
            Location l = lieuMort.remove(p.id());
            if (l != null && !piegeurs.contains(p.id())) {
                double x = Math.max(circuit.xDepart() + 6, Math.min(circuit.xArrivee() - 2, l.getX()));
                pl.teleport(new Location(partie.world(), x - 7, circuit.solA(x) + 10, 0.5, -90f, 38f));
            }
            partie.cadre().msg().send(pl, "<gray>Tu regardes la fin de la manche : <white>clic gauche</white> sur un"
                    + " coureur pour le suivre, <white>Maj</white> pour le lâcher.");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le déroulement (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    /** Les coureurs de la manche encore en course (en vie, pas arrivés). */
    private int enCourse() {
        return enCourseSans(null);
    }

    private int enCourseSans(@Nullable UUID sauf) {
        int n = 0;
        for (UUID id : coureurs) {
            if (id.equals(sauf)) {
                continue;
            }
            Participant part = partie.participant(id);
            if (part != null && part.enVie() && !arrives.contains(id)) {
                n++;
            }
        }
        return n;
    }

    /**
     * La chasse de la fin : plus personne ne court, mais un arrivé peut encore monter attraper le piégeur. Seulement
     * en vraie partie, si la chasse est permise, la grille ouverte, un piégeur en jeu et un arrivé dans l'arène.
     */
    private boolean chassePossible() {
        if (solo() || !reglages.chasse() || reglages.chasseFinSec() <= 0 || !grilleOuverte || attrape) {
            return false;
        }
        boolean piegeur = false;
        for (UUID id : piegeurs) {
            Participant part = partie.participant(id);
            Player pl = Bukkit.getPlayer(id);
            if (part != null && part.enVie() && pl != null && partie.dansLArene(pl)) {
                piegeur = true;
            }
        }
        if (!piegeur) {
            return false;
        }
        for (UUID id : arrives) {
            Participant part = partie.participant(id);
            Player pl = Bukkit.getPlayer(id);
            if (part != null && part.statut() != Participant.Statut.PARTI && pl != null && partie.dansLArene(pl)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public @Nullable String texteAbandon(UUID id, String nom, boolean entreDeuxManches) {
        String n = "<gray><white>" + Msg.mini().escapeTags(nom) + "</white>";
        if (piegeurs.contains(id) && !solo()) {
            return n + ", le piégeur, est parti.";
        }
        if (phase != Phase.COURSE || entreDeuxManches || arrives.contains(id) || !coureurs.contains(id)) {
            return n + " est parti.";
        }
        return n + " abandonne. " + TextUtil.count(enCourseSans(id), "coureur en course", "coureurs en course") + ".";
    }

    @Override
    public void tick(long now) {
        switch (phase) {
            case ROLES -> {
                long s = (phaseJusqua - now + 999) / 1000;
                if (now >= phaseJusqua) {
                    partir(now);
                } else if (s != dernierCompte && s <= 3) {
                    dernierCompte = s;
                    lampes((int) (4 - s));
                    for (Player p : partie.joueursDansLArene()) {
                        partie.cadre().msg().title(p, "<yellow>" + s, "<gray>" + (piegeurs.contains(p.getUniqueId())
                                ? "Les coureurs vont partir" : "La herse va s'ouvrir"), 0, 25, 0);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
                    }
                }
            }
            case COURSE -> {
                boolean temps = now - debutCourse >= reglages.dureeMancheSec() * 1000L;
                if (temps) {
                    finirManche(now, true);
                } else if (enCourse() == 0) {
                    if (attrape) {
                        // le piégeur vient d'être attrapé : on fête un peu
                        if (attrapeA < 0 || now - attrapeA >= FETE_ATTRAPE_MS) {
                            finirManche(now, false);
                        }
                    } else if (chassePossible()) {
                        if (chasseJusqua < 0) {
                            chasseJusqua = now + reglages.chasseFinSec() * 1000L;
                            annoncer("<gray>Plus personne ne court : les arrivés ont <white>"
                                    + TextUtil.count(reglages.chasseFinSec(), "seconde", "secondes")
                                    + "</white> pour <red>attraper le piégeur</red> !");
                            for (UUID id : piegeurs) {
                                Player pl = Bukkit.getPlayer(id);
                                if (pl != null && partie.dansLArene(pl)) {
                                    partie.cadre().msg().title(pl, "<red>La chasse !", "<gray>Tiens bon "
                                            + TextUtil.count(reglages.chasseFinSec(), "seconde", "secondes"), 0, 40, 10);
                                }
                            }
                        } else if (now >= chasseJusqua) {
                            finirManche(now, false);
                        }
                    } else {
                        finirManche(now, false);
                    }
                }
            }
            case ENTRE -> {
                if (now >= phaseJusqua) {
                    manche++;
                    commencerManche(now, true);
                }
            }
            case FINIE -> {
            }
        }
    }

    /** La manche est finie : points du piégeur, annonce, puis la suivante (ou la fin). */
    private void finirManche(long now, boolean temps) {
        partie.entracte(true);
        for (int i : etat.arreter()) {
            meca().remettre(i);
        }
        meca().vider();
        for (Piege pg : circuit.pieges()) {
            meca().voyants(pg, EtatPieges.Etat.EPUISE);
        }
        if (solo()) {
            resultat = Classement.Resultat.sansGagnant(arrives.isEmpty() ? "Visite terminée" : "Parcours terminé");
            phase = Phase.FINIE;
            return;
        }
        List<UUID> piegeursLa = new ArrayList<>();
        for (UUID id : piegeurs) {
            Participant part = partie.participant(id);
            if (part != null && part.statut() != Participant.Statut.PARTI) {
                piegeursLa.add(id);
            }
        }
        Bareme.Manche m = Bareme.manche(arrives, attrape ? List.of() : piegeursLa);
        if (arrives.isEmpty() && !attrape) {
            for (UUID id : piegeursLa) {
                Participant part = partie.participant(id);
                if (part != null) {
                    part.ajouterScore(Bareme.BONUS_PIEGEUR);
                }
            }
        }
        for (UUID id : m.gagnants()) {
            (m.piegeurGagne() ? statVictPiegeur : statVictCoureur).merge(id, 1, Integer::sum);
        }
        // chacun son tour : qui part avant son tour de piégeur ne laisse pas une manche de trop (quelqu'un serait
        // piégeur deux fois)
        int restent = 0;
        for (Participant part : partie.participants()) {
            if (part.statut() != Participant.Statut.PARTI && !dejaPieges.contains(part.id())) {
                restent++;
            }
        }
        manchesTotal = reglages.manchesApresDeparts(manchesTotal, manche, restent);
        String phrase;
        if (manchesTotal <= 1) {
            // une seule manche : le cadre annonce déjà le gagnant, on ne dit que comment ça s'est passé
            if (!arrives.isEmpty()) {
                phrase = "arrivée en <white>" + Bareme.chrono(chronos.getOrDefault(arrives.getFirst(), 0L))
                        + "</white>";
            } else if (attrape) {
                phrase = "piégeur attrapé, personne n'arrive au bout";
            } else {
                phrase = temps ? "temps écoulé" : "personne n'arrive au bout";
            }
        } else if (!arrives.isEmpty()) {
            phrase = "<green>" + nom(arrives.getFirst()) + "</green> gagne la manche en <white>"
                    + Bareme.chrono(chronos.getOrDefault(arrives.getFirst(), 0L)) + "</white>";
        } else if (m.piegeurGagne()) {
            phrase = (temps ? "temps écoulé, " : "personne n'arrive, ") + "<red>" + nomsDe(m.gagnants()) + "</red> "
                    + (m.gagnants().size() > 1 ? "gagnent" : "gagne") + " la manche";
        } else {
            phrase = "personne n'arrive au bout";
        }
        annoncer("<dark_red>Death Run</dark_red> <gray>· " + phrase
                + (mortsManche > 0 ? " · " + TextUtil.count(mortsManche, "coureur éliminé", "coureurs éliminés") : "")
                + "." + (manchesTotal > 1 ? " Points : " + points() + "." : ""));
        boolean derniere = manche >= manchesTotal || partie.presents() < 2;
        if (derniere) {
            resultat = resultatFinal(m);
            phase = Phase.FINIE;
            feux(new Location(partie.world(), circuit.xArrivee() + 9.5, circuit.solA(circuit.xArrivee()) + 4, 0.5),
                    4);
            return;
        }
        String titre = !arrives.isEmpty() ? "<gold>" + nom(arrives.getFirst()) + " gagne la manche !"
                : m.piegeurGagne() ? "<red>Le piégeur gagne la manche !" : "<gray>Personne n'arrive";
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, titre, "<gray>Manche suivante : un nouveau piégeur…", 5, 60, 10);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.2f);
        }
        phase = Phase.ENTRE;
        phaseJusqua = now + ENTRACTE_MS;
    }

    /** Le résultat de la partie : en une manche, le gagnant de la manche ; sinon le plus de points. */
    private Classement.Resultat resultatFinal(Bareme.Manche derniere) {
        if (manchesTotal <= 1) {
            List<String> noms = new ArrayList<>();
            for (UUID id : derniere.gagnants()) {
                Participant part = partie.participant(id);
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    noms.add(part.nom());
                }
            }
            if (noms.isEmpty()) {
                return Classement.Resultat.sansGagnant("Personne ne gagne");
            }
            if (derniere.piegeurGagne() && noms.size() > 1) {
                return Classement.Resultat.equipe(noms, false, "Les piégeurs gagnent !");
            }
            return new Classement.Resultat(noms, false);
        }
        boolean point = partie.participants().stream()
                .anyMatch(p -> p.statut() != Participant.Statut.PARTI && p.score() > 0);
        return point ? Classement.meilleurScore(partie.participants())
                : Classement.Resultat.sansGagnant("Personne n'a marqué de point");
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (partie.presents() == 0) {
            return null;
        }
        if (phase == Phase.FINIE) {
            compte = true;
            return resultat;
        }
        if (!solo() && partie.presents() == 1) {
            // les autres sont partis : le dernier gagne par forfait
            phase = Phase.FINIE;
            partie.entracte(true);
            for (int i : etat.arreter()) {
                meca().remettre(i);
            }
            meca().vider();
            compte = true;
            Participant seul = partie.participants().stream()
                    .filter(p -> p.statut() != Participant.Statut.PARTI).findFirst().orElse(null);
            resultat = seul == null ? Classement.Resultat.aucun() : new Classement.Resultat(List.of(seul.nom()), false);
            return resultat;
        }
        return null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        compte = true;
        if (solo()) {
            return Classement.Resultat.sansGagnant("Visite terminée");
        }
        return resultatFinal(Bareme.manche(arrives, piegeurs));
    }

    @Override
    public boolean compteLesStats() {
        return !solo();
    }

    @Override
    public String chute() {
        return "est tombé dans la fosse";
    }

    @Override
    public @Nullable String compteVivants(int vivants) {
        return phase == Phase.COURSE ? TextUtil.count(enCourse(), "coureur en course", "coureurs en course") : null;
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        if (phase != Phase.COURSE) {
            return null;
        }
        return "<green>●</green> <white>" + TextUtil.count(enCourse(), "coureur en course", "coureurs en course");
    }

    @Override
    public boolean spectateurHorsLimite(Location l) {
        return l.getX() < circuit.xMin() - 40 || l.getX() > circuit.xMax() + 40 || Math.abs(l.getZ()) > 60;
    }

    // ════════════════════════════════════════════════════════════
    //  Gestes des joueurs
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case PlayerInteractEvent i -> interagir(p, i);
            case PlayerInteractEntityEvent ie -> ie.setCancelled(true);
            case BlockPlaceEvent pl -> pl.setCancelled(true);
            case EntityDamageByEntityEvent d -> {
                // seuls les coups des arrivés sur le piégeur, grille ouverte, comptent : un coup, et il est attrapé
                d.setCancelled(true);
                if (d.getEntity() instanceof Player victime && piegeurs.contains(victime.getUniqueId())
                        && arrives.contains(p.getUniqueId()) && grilleOuverte && !attrape && phase == Phase.COURSE) {
                    victime.getWorld().playSound(victime.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
                    partie.mortelle(victime, "s'est fait attraper dans sa cabine", p);
                }
            }
            default -> {
            }
        }
    }

    private void interagir(Player p, PlayerInteractEvent i) {
        if (i.getAction() == Action.PHYSICAL) {
            i.setCancelled(true);
            return;
        }
        boolean piegeur = piegeurs.contains(p.getUniqueId());
        Block b = i.getClickedBlock();
        if (b != null) {
            // rien ne s'ouvre ni ne s'actionne à la main (trappes, portes…), sauf les boutons du piégeur
            i.setUseInteractedBlock(Event.Result.DENY);
            if (piegeur && (i.getAction() == Action.RIGHT_CLICK_BLOCK || i.getAction() == Action.LEFT_CLICK_BLOCK)) {
                Piege pg = circuit.pieceDuBouton(b.getX(), b.getY(), b.getZ());
                if (pg != null) {
                    i.setCancelled(true);
                    declencher(pg.numero() - 1, p, System.currentTimeMillis());
                    return;
                }
            }
        }
        if (piegeur && estTelecommande(i.getItem()) && (i.getAction() == Action.RIGHT_CLICK_AIR
                || i.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            i.setCancelled(true);
            Piege pg = circuit.piegeEnFace(p.getLocation().getX());
            if (pg == null) {
                partie.cadre().msg().actionBar(p, "<gray>Aucun piège en face : avance dans la cabine.");
                return;
            }
            declencher(pg.numero() - 1, p, System.currentTimeMillis());
        }
    }

    static ItemStack telecommande() {
        ItemStack it = ItemStack.of(Material.LEVER);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<red>Télécommande des pièges"));
        it.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Msg.mm("<!i><gray>Clic droit : déclenche le piège"),
                Msg.mm("<!i><gray>en face de toi (5 blocs au plus)."),
                Msg.mm("<!i><gray>Ou clique les boutons des pupitres."))));
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING,
                "telecommande"));
        Keys.markCustom(it);
        return it;
    }

    static boolean estTelecommande(@Nullable ItemStack it) {
        if (it == null || it.getType() != Material.LEVER || !it.hasItemMeta()) {
            return false;
        }
        return "telecommande".equals(it.getItemMeta().getPersistentDataContainer().get(Keys.of(OBJET),
                PersistentDataType.STRING));
    }

    /** Une flèche d'un piège touche un coureur : le piège le compte, et la flèche pousse vers la fosse. */
    void flecheTouche(Player p, int index) {
        if (index < 0 || index >= circuit.pieges().size() || !coureurs.contains(p.getUniqueId())) {
            return;
        }
        touches.put(p.getUniqueId(), new long[]{index, System.currentTimeMillis()});
        Vector v = p.getVelocity();
        p.setVelocity(new Vector(v.getX() * 0.5, 0.3, 0.65));
    }

    Circuit circuit() {
        return circuit;
    }

    Phase phase() {
        return phase;
    }

    // ════════════════════════════════════════════════════════════
    //  Herses
    // ════════════════════════════════════════════════════════════

    private void ouvrir(List<Bloc> blocs) {
        World w = partie.world();
        for (Bloc b : blocs) {
            Block bl = w.getBlockAt(b.x(), b.y(), b.z());
            if (!bl.getType().isAir()) {
                bl.setType(Material.AIR, false);
            }
        }
    }

    private void fermer(List<Bloc> blocs) {
        for (Bloc b : blocs) {
            meca().remettre(b.x(), b.y(), b.z());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage
    // ════════════════════════════════════════════════════════════

    private void afficher(long now) {
        String nom;
        float progres = 1f;
        BossBar.Color couleur = BossBar.Color.RED;
        switch (phase) {
            case ROLES -> {
                long s = Math.max(1, (phaseJusqua - now + 999) / 1000); // jamais « 0 seconde »
                nom = "<yellow>Départ dans " + TextUtil.count(s, "seconde", "secondes") + "</yellow>"
                        + (solo() ? "" : " <gray>· " + libellePiegeurs(piegeurs.size()) + " : <red>" + nomsPiegeurs());
                couleur = BossBar.Color.YELLOW;
                progres = (float) Math.max(0, Math.min(1, (phaseJusqua - now) / (double) ROLES_MS));
            }
            case COURSE -> {
                if (chasseJusqua >= 0 && !attrape) {
                    long r = Math.max(0, chasseJusqua - now);
                    nom = "<red>Chasse au piégeur</red> <gray>:</gray> <white>" + minutes((r + 999) / 1000);
                    progres = (float) Math.max(0, Math.min(1, r / (reglages.chasseFinSec() * 1000.0)));
                    break;
                }
                long reste = reglages.dureeMancheSec() * 1000L - (now - debutCourse);
                nom = "<dark_red>Death Run</dark_red> <gray>·</gray> <white>" + (solo() ? "Visite"
                        : manchesTotal > 1 ? mancheTexteMaj() : circuit.carte().nom()) + "</white> <gray>·</gray> <white>"
                        + minutes(reste / 1000);
                progres = (float) Math.max(0, Math.min(1, reste / (reglages.dureeMancheSec() * 1000.0)));
            }
            case ENTRE -> {
                nom = "<gold>Manche " + manche + " terminée</gold> <gray>· le piégeur change…";
                couleur = BossBar.Color.YELLOW;
            }
            default -> {
                nom = "<gold>Partie terminée";
                couleur = BossBar.Color.YELLOW;
            }
        }
        barre.name(Msg.mm(nom));
        barre.progress(progres);
        barre.color(couleur);
        boolean temps = partie.cadre().tempsDuMonde();
        for (Player p : partie.joueursDansLArene()) {
            if (barreVue.add(p.getUniqueId())) {
                p.showBossBar(barre);
            }
            if (!temps && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(circuit.heure(), false);
            }
            Participant part = partie.participant(p.getUniqueId());
            if (phase == Phase.COURSE && part != null && part.enVie() && p.getGameMode() != GameMode.SPECTATOR) {
                String ab = barreAction(p, now);
                if (ab != null) {
                    partie.cadre().msg().actionBar(p, ab);
                }
            }
        }
        seulementDansLArene();
    }

    /** La barre et l'heure du jeu ne suivent jamais un joueur sorti de l'arène. */
    private void seulementDansLArene() {
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                if (pl != null) {
                    pl.hideBossBar(barre);
                    if (heureVue.remove(id)) {
                        pl.resetPlayerTime();
                    }
                } else {
                    heureVue.remove(id);
                }
                barreVue.remove(id);
            }
        }
    }

    /** Piégeur : le piège en face et son état ; coureur : le prochain piège. */
    private @Nullable String barreAction(Player p, long now) {
        double x = p.getLocation().getX();
        if (piegeurs.contains(p.getUniqueId())) {
            Piege pg = circuit.piegeEnFace(x);
            String coureursTxt = "<gray>" + TextUtil.count(enCourse(), "coureur en course", "coureurs en course");
            if (pg == null) {
                return coureursTxt;
            }
            int i = pg.numero() - 1;
            String et = switch (etat.etat(i)) {
                case PRET -> "<green>prêt";
                case ACTIF -> "<gold>en marche";
                case RECHARGE -> "<red>recharge " + (etat.reste(i, now) + 999) / 1000 + " s";
                case EPUISE -> "<dark_gray>utilisé";
            };
            return "<white>" + pg.nom() + "</white> <dark_gray>·</dark_gray> " + et + " <dark_gray>·</dark_gray> "
                    + coureursTxt;
        }
        if (arrives.contains(p.getUniqueId())) {
            // rappelé 3 s seulement (la barre d'action est juste au-dessus du chat)
            return grilleOuverte && !attrape && courte(p, -1, now)
                    ? "<gray>Monte l'escalier au fond : <red>attrape le piégeur !" : null;
        }
        Piege suivant = null;
        for (Piege pg : circuit.pieges()) {
            if (pg.x2() + 1 > x) {
                suivant = pg;
                break;
            }
        }
        if (!courte(p, suivant == null ? 0 : suivant.numero(), now)) {
            return null;
        }
        if (suivant == null) {
            return "<gold>L'arrivée est juste devant !";
        }
        return "<gray>Piège <white>" + suivant.numero() + "</white>/" + circuit.pieges().size() + " : <white>"
                + suivant.nom();
    }

    /** Vrai pendant 3 s chaque fois que ce qu'on annonce au joueur (la clé) change. */
    private boolean courte(Player p, int cle, long now) {
        long[] a = annonce.get(p.getUniqueId());
        if (a == null || a[0] != cle) {
            a = new long[]{cle, now + ANNONCE_PIEGE_MS};
            annonce.put(p.getUniqueId(), a);
        }
        return now < a[1];
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        String head = manchesTotal > 1 ? "<#8ec5fc>Manche " + manche + "/" + manchesTotal + " :</#8ec5fc> "
                : "<#8ec5fc>Temps :</#8ec5fc> ";
        return switch (phase) {
            case ROLES -> head + "<yellow>départ…";
            case COURSE -> head + "<white>" + minutes(reglages.dureeMancheSec() - (now - debutCourse) / 1000);
            case ENTRE -> head + "<gray>terminée";
            case FINIE -> "<gold>Partie terminée";
        };
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        out.add("");
        UUID vid = viewer.getUniqueId();
        Participant moi = partie.participant(vid);
        if (!solo()) {
            String role;
            if (moi == null) {
                role = "<dark_gray>Tu regardes";
            } else if (piegeurs.contains(vid)) {
                role = moi.enVie() ? LIBELLE + "Tu es <red>piégeur" : "<dark_gray>Tu as été attrapé";
            } else if (arrives.contains(vid)) {
                role = LIBELLE + "Tu es <gold>arrivé";
            } else if (!moi.enVie()) {
                role = "<dark_gray>Tu es éliminé";
            } else {
                role = LIBELLE + "Tu es <green>coureur";
            }
            out.add(role);
            out.add(LIBELLE + libellePiegeurs(piegeurs.size()) + " : <red>" + nomsPiegeurs());
        }
        if (phase == Phase.COURSE && moi != null && moi.enVie() && coureurs.contains(vid) && !arrives.contains(vid)) {
            out.add(LIBELLE + "Avancée : <white>" + avancee(viewer.getLocation().getX()) + " %");
        }
        out.add(LIBELLE + "Pièges prêts : <white>" + etat.prets() + "</white>/" + etat.taille());
        if (!arrives.isEmpty()) {
            out.add("");
            out.add("<gold>Arrivés");
            int r = 1;
            for (UUID id : arrives) {
                if (r > 5) {
                    break;
                }
                out.add("<white>" + Bareme.rang(r++) + " " + nom(id) + " <gray>" + Bareme.chrono(
                        chronos.getOrDefault(id, 0L)));
            }
        }
        if (manchesTotal > 1) {
            out.add("");
            out.add("<gold>Points");
            int max = 6;
            for (Participant p : classement()) {
                if (max-- <= 0) {
                    break;
                }
                out.add("<white>" + Msg.mini().escapeTags(p.nom()) + " <gold>" + p.score());
            }
        }
        return out;
    }

    /** Le chemin fait, de la herse de départ à la ligne d'arrivée, en pour cent. */
    private int avancee(double x) {
        double d = circuit.xArrivee() - circuit.xDepart();
        if (d <= 0) {
            return 0;
        }
        return (int) Math.round(Math.max(0, Math.min(1, (x - circuit.xDepart()) / d)) * 100);
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        UUID id = viewer.getUniqueId();
        if (partie.participant(id) == null) {
            return null;
        }
        if (solo()) {
            Long t = meilleurTemps.get(id);
            int c = chutesSolo.getOrDefault(id, 0);
            String chutes = c == 0 ? "sans tomber" : "après " + TextUtil.count(c, "chute", "chutes");
            return t == null ? "<gray>Visite : " + (c == 0 ? "pas de chute" : TextUtil.count(c, "chute", "chutes"))
                    + ", pas encore d'arrivée."
                    : "<gray>Visite : arrivée en <white>" + Bareme.chrono(t) + "</white>, " + chutes + ".";
        }
        List<String> parts = new ArrayList<>();
        int a = statArrivees.getOrDefault(id, 0);
        if (a > 0) {
            parts.add("<white>" + TextUtil.count(a, "arrivée", "arrivées") + "</white> (meilleur temps <white>"
                    + Bareme.chrono(meilleurTemps.getOrDefault(id, 0L)) + "</white>)");
        }
        if (dejaPieges.contains(id)) {
            int pg = statPieges.getOrDefault(id, 0);
            int m = statMorts.getOrDefault(id, 0);
            if (pg == 0) {
                parts.add("aucun piège déclenché");
            } else {
                parts.add("<white>" + TextUtil.count(pg, "piège déclenché", "pièges déclenchés") + "</white>, "
                        + (m == 0 ? "aucun coureur piégé"
                        : "<white>" + TextUtil.count(m, "coureur piégé", "coureurs piégés") + "</white>"));
            }
        }
        if (parts.isEmpty()) {
            return "<gray>Ton Death Run : pas d'arrivée cette fois.";
        }
        return "<gray>Ton Death Run : " + String.join(" · ", parts) + ".";
    }

    // ════════════════════════════════════════════════════════════
    //  Fin : statistiques, nettoyage, revanche
    // ════════════════════════════════════════════════════════════

    @Override
    public void finir() {
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
        if (mecanique != null) {
            mecanique.vider();
            mecanique.retirerEtiquettes();
        }
        if (!solo()) {
            AVANT.clear();
            AVANT.addAll(dejaPieges);
        }
        if (compte && !solo()) {
            compterStats();
        }
        // le bilan de la partie : le meilleur piégeur, le coureur le plus rapide
        if (!solo()) {
            UUID meilleur = statMorts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey)
                    .orElse(null);
            UUID rapide = meilleurTemps.entrySet().stream().min(Map.Entry.comparingByValue()).map(Map.Entry::getKey)
                    .orElse(null);
            List<String> l = new ArrayList<>();
            if (meilleur != null && statMorts.get(meilleur) > 0) {
                l.add("meilleur piégeur : <red>" + nom(meilleur) + "</red> (" + TextUtil.count(statMorts.get(meilleur),
                        "coureur piégé", "coureurs piégés") + ")");
            }
            if (rapide != null) {
                l.add("le plus rapide : <green>" + nom(rapide) + "</green> (" + Bareme.chrono(meilleurTemps.get(rapide))
                        + ")");
            }
            if (!l.isEmpty()) {
                annoncer("<gray>" + Character.toUpperCase(l.getFirst().charAt(0)) + String.join(" · ", l).substring(1)
                        + ".");
            }
        }
    }

    private void compterStats() {
        try {
            String k = "mj." + DeathRun.ID + ".";
            for (Participant part : partie.participants()) {
                UUID id = part.id();
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "arrivees", statArrivees.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "pieges", statPieges.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "morts-piegees", statMorts.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "victoires-coureur", statVictCoureur.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "victoires-piegeur", statVictPiegeur.getOrDefault(id, 0));
                Long t = meilleurTemps.get(id);
                if (t != null) {
                    fr.leqg.core.stats.Compteurs.min(id, k + "meilleur-temps-" + circuit.carte().id(), t);
                }
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Death Run : stats", t);
        }
    }

    @Override
    public void nettoyer() {
        if (mecanique != null) {
            mecanique.vider();
            mecanique.retirerEtiquettes();
        }
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.hideBossBar(barre);
            }
        }
        barreVue.clear();
        for (UUID id : new ArrayList<>(heureVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null && partie.dansLArene(pl)) {
                pl.resetPlayerTime();
            }
        }
        heureVue.clear();
        if (compte && !solo()) {
            List<UUID> joueurs = new ArrayList<>();
            for (Player p : partie.joueursDansLArene()) {
                Participant part = partie.participant(p.getUniqueId());
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    joueurs.add(p.getUniqueId());
                }
            }
            if (!joueurs.isEmpty() && partie.cadre().plugin().isEnabled()) {
                Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> proposerRevanche(joueurs),
                        REVANCHE_TICKS);
            }
        }
    }

    private void proposerRevanche(List<UUID> joueurs) {
        Location salon = partie.cadre().salon();
        if (salon == null || salon.getWorld() == null) {
            return;
        }
        for (UUID id : joueurs) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.isOnline() || !Espaces.isMiniJeux(p)
                    || !p.getWorld().getUID().equals(salon.getWorld().getUID())) {
                continue;
            }
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + DeathRun.ID + "'>"
                    + "<hover:show_text:'<gray>Rejoindre la file du Death Run'><green>[Rejouer au Death Run]</green>"
                    + "</hover></click>");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Petits outils
    // ════════════════════════════════════════════════════════════

    private void feux(Location at, int n) {
        World w = at.getWorld();
        for (int i = 0; i < n; i++) {
            Location l = at.clone().add(rng.nextDouble(-6, 6), 0, rng.nextDouble(-6, 6));
            w.spawn(l, Firework.class, fw -> {
                FireworkMeta meta = fw.getFireworkMeta();
                meta.setPower(1);
                meta.addEffect(FireworkEffect.builder()
                        .with(rng.nextBoolean() ? FireworkEffect.Type.BALL_LARGE : FireworkEffect.Type.STAR)
                        .withColor(Color.fromRGB(0xFFD700), Color.RED, Color.ORANGE).withFade(Color.WHITE)
                        .trail(true).build());
                fw.setFireworkMeta(meta);
                fw.setPersistent(false);
            });
        }
    }

    private String nom(UUID id) {
        Participant p = partie.participant(id);
        return Msg.mini().escapeTags(p == null ? "?" : p.nom());
    }

    private String nomsDe(List<UUID> ids) {
        List<String> l = new ArrayList<>();
        for (UUID id : ids) {
            Participant p = partie.participant(id);
            if (p != null) {
                l.add(p.nom());
            }
        }
        return Msg.mini().escapeTags(Classement.liste(l));
    }

    /** « Piégeur », ou « Piégeurs » quand ils sont deux. */
    static String libellePiegeurs(int n) {
        return n > 1 ? "Piégeurs" : "Piégeur";
    }

    private String nomsPiegeurs() {
        if (piegeurs.isEmpty()) {
            return "tirage au sort…";
        }
        return nomsDe(piegeurs);
    }

    private List<Participant> classement() {
        List<Participant> list = new ArrayList<>(partie.participants().stream()
                .filter(p -> p.statut() != Participant.Statut.PARTI).toList());
        list.sort(Comparator.comparingInt(Participant::score).reversed().thenComparingInt(Participant::numero));
        return list;
    }

    private String points() {
        List<String> l = new ArrayList<>();
        for (Participant p : classement()) {
            l.add(Msg.mini().escapeTags(p.nom()) + " " + p.score());
        }
        return String.join(", ", l);
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    private String mancheTexteMaj() {
        return "Manche " + manche + " sur " + manchesTotal;
    }

    static String minutes(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}
