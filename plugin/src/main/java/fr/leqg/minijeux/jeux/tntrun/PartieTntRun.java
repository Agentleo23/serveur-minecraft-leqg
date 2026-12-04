package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Manches;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de TNT Run, en manches (thread principal). Une petite tâche, à chaque tick, regarde sous les pieds des
 * joueurs en jeu et fait tomber les blocs le moment venu (le sable et la TNT dessous disparaissent sans explosion ni
 * physique : rien d'autre ne bouge). Au début de chaque manche, le sol tient quelques secondes. Entre deux manches : on
 * voit qui l'a gagnée, les étages sont remis à neuf, tout le monde revient sur l'étage du haut, immobile pendant le
 * compte à rebours. La plume des doubles sauts est donnée par le jeu (jamais celle de la survie) et disparaît à la fin
 * de chaque manche.
 */
final class PartieTntRun extends Jeu {

    /** Pause après une manche, pour voir qui l'a gagnée. */
    static final long ENTRACTE_MS = 4_000;
    /** Compte à rebours avant chaque nouvelle manche. */
    static final long DEPART_MS = 3_000;
    /** La revanche est proposée au salon ce temps-là après le retour (ticks). */
    static final long REVANCHE_TICKS = 40;
    static final String OBJET = "tntrun_objet";
    /** Case de la plume dans la barre. */
    static final int CASE_PLUME = 4;

    enum Phase {
        /** On joue (le sol tient encore pendant les premières secondes). */
        MANCHE,
        /** La manche est finie, la suivante se prépare. */
        ENTRE,
        /** Compte à rebours de la manche suivante (joueurs immobiles). */
        DEPART,
        /** La partie est jouée. */
        FINIE
    }

    private final ReglagesTntRun reglages;
    private final Arene arene;
    private final Effondrement effondrement;
    private Phase phase = Phase.MANCHE;
    private long phaseJusqua;
    private int manche = 1;
    private int manchesJouees;
    private long debutManche = -1;
    private long tientJusqua = -1;
    private long dernierCompte = -1;
    private long tenuMs = -1;
    private long dernierAffichage;
    private Classement.@Nullable Resultat resultat;
    private @Nullable BukkitTask tache;
    private boolean compte;
    /** Les plumes et le droit de « voler » ont été retirés à la fin de la partie. */
    private boolean objetsRetires;

    /** Qui a fait tomber chaque bloc prévu (pour ses statistiques). */
    private final Map<Effondrement.Bloc, UUID> auteurs = new HashMap<>();
    private final Map<UUID, Integer> blocs = new HashMap<>();
    private final Map<UUID, Integer> sauts = new HashMap<>();
    private final Map<UUID, Integer> sautsFaits = new HashMap<>();
    private final Map<UUID, Long> plusLongue = new HashMap<>();
    /** Ticks depuis le début de la partie (pour départager les chutes au tick près). */
    private long ticks;
    /** Le tick où chacun est passé sous le dernier étage, dans cette manche. */
    private final Map<UUID, Long> chutes = new HashMap<>();
    /** Blocs que chacun a fait tomber dans cette manche (qui n'en a fait tomber aucun ne marque pas de point). */
    private final Map<UUID, Integer> blocsManche = new HashMap<>();
    /** La fin du délai de grâce a été annoncée (« Le sol tombe ! »). */
    private boolean solAnnonce;
    /** Une courte nouvelle dans la barre d'action (« Ami4 est tombé · 3 joueurs en vie »), jusqu'à {@link #flashJusqua}. */
    private @Nullable String flash;
    private long flashJusqua;
    /** Une nouvelle pour un seul joueur dans sa barre d'action (« Attends que le sol tombe ! »). */
    private final Map<UUID, Nouvelle> perso = new HashMap<>();

    private record Nouvelle(String texte, long jusqua) {
    }
    private final int[] restants;
    private final int[] totaux;
    private final Map<String, BlockData> etats = new HashMap<>();

    private final BossBar barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();

    PartieTntRun(Partie partie, ReglagesTntRun reglages, Arene arene) {
        super(partie);
        this.reglages = reglages;
        this.arene = arene;
        this.effondrement = new Effondrement(reglages.delaiMs());
        this.restants = new int[arene.etages().size()];
        this.totaux = new int[arene.etages().size()];
        for (int i = 0; i < totaux.length; i++) {
            totaux[i] = arene.etages().get(i).masque().nombre();
            restants[i] = totaux[i];
        }
    }

    /**
     * Seul au départ (lancée par un admin, ou « joueurs-min: 1 ») : un entraînement, une manche. Fixé au départ : avec
     * « joueurs-min: 1 », une partie à deux dont l'un part pendant le compte à rebours est un entraînement pour l'autre
     * (avant, la partie finissait dès le départ : « personne ne gagne la manche 1 sur 3 », sans qu'il ait pu jouer).
     */
    private @Nullable Boolean soloAuDepart;

    private boolean solo() {
        return soloAuDepart != null ? soloAuDepart : partie.presents() <= 1;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation et départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.plan().generateur() instanceof GenerateurMaquette g && !g.invalides().isEmpty()) {
            partie.cadre().plugin().getLogger().warning("[minijeux] TNT Run : " + TextUtil.count(g.invalides().size(),
                    "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : " + String.join(", ",
                    g.invalides()));
        }
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(arene.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            try {
                w.setViewDistance(8); // le décor se voit de partout, et en tombant
            } catch (RuntimeException e) {
                // réglage refusé : on garde celui de l'arène
            }
        }
    }

    @Override
    public void demarrer() {
        soloAuDepart = partie.presents() <= 1;
        long now = System.currentTimeMillis();
        commencerManche(now);
        tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
        String carte = "<gray>Carte : <aqua>" + arene.carte().nom() + "</aqua>. ";
        String text = solo()
                ? "<red>TNT Run</red> <gray>: entraînement. " + carte + "<gray>Le sol tombe derrière toi : cours ! La"
                + " manche s'arrête quand tu tombes sous le dernier étage (ou au bout de "
                + minutesTexte(reglages.dureeMancheSec()) + ")."
                : "<red>TNT Run</red> <gray>: " + mancheTexte() + ". " + carte + "<gray>Chaque bloc où tu passes tombe"
                + " juste après : cours sans t'arrêter ! Qui tombe sous le dernier étage est éliminé, le dernier debout"
                + " gagne la manche.";
        annoncer(text);
        if (reglages.doublesSauts() > 0) {
            annoncer("<gray>La <white>plume</white> : " + TextUtil.count(reglages.doublesSauts(), "double saut",
                    "doubles sauts") + " par manche (appuie deux fois sur <white>Espace</white>, ou clic droit avec la"
                    + " plume).");
        }
    }

    /** Une manche commence : le sol tient quelques secondes, chacun reçoit sa plume. */
    private void commencerManche(long now) {
        phase = Phase.MANCHE;
        debutManche = now;
        tientJusqua = now + reglages.graceSec() * 1000L;
        effondrement.vider();
        auteurs.clear();
        chutes.clear();
        blocsManche.clear();
        solAnnonce = false;
        flash = null;
        donnerLesPlumes();
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick : le sol qui tombe, le double saut
    // ════════════════════════════════════════════════════════════

    private void chaqueTick() {
        if (partie.nettoyee()) {
            return;
        }
        if (partie.etat() != Cycle.Etat.EN_COURS) {
            if (partie.etat() == Cycle.Etat.FIN && !objetsRetires) {
                // fin au temps, ou partie arrêtée par un admin : plus de plume ni de « vol » permis pendant les
                // résultats (sinon, au sol avec un double saut en réserve, on pouvait voler dans l'arène)
                objetsRetires = true;
                retirerLesObjets();
            }
            return;
        }
        ticks++;
        try {
            if (phase != Phase.MANCHE || partie.enEntracte()) {
                return;
            }
            long now = System.currentTimeMillis();
            boolean tient = now < tientJusqua;
            if (!tient && !solAnnonce) {
                solAnnonce = true;
                annoncerLaChute(now);
            }
            List<Player> tombes = new ArrayList<>();
            int yElim = arene.yElimination();
            for (Participant part : partie.participants()) {
                if (!part.enVie()) {
                    continue;
                }
                Player p = Bukkit.getPlayer(part.id());
                if (p == null || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
                Location l = p.getLocation();
                if (l.getY() < yElim) {
                    // tombé sous le dernier étage : noté à ce tick-ci (départage au tick près), éliminé juste après
                    chutes.putIfAbsent(part.id(), ticks);
                    tombes.add(p);
                    continue;
                }
                if (!tient) {
                    // posé sur un bloc : ce que dit le client, ou des pieds pile sur le dessus d'un bloc (un client
                    // trafiqué qui se dit « en l'air » ne garde pas son bloc au bord d'un trou)
                    boolean pose = Effondrement.pose(p.isOnGround(), l.getY());
                    for (Effondrement.Bloc b : effondrement.porteurs(l.getX(), l.getY(), l.getZ(), pose,
                            x -> arene.sol(x.x(), x.y(), x.z()))) {
                        if (effondrement.marcher(now, b)) {
                            auteurs.put(b, part.id());
                            blocsManche.merge(part.id(), 1, Integer::sum);
                        }
                    }
                }
                // le double saut : permis de « voler » au sol tant qu'il en reste (le vol est aussitôt annulé)
                boolean auSol = p.isOnGround();
                if (auSol && sauts.getOrDefault(part.id(), 0) > 0 && !p.getAllowFlight()) {
                    p.setAllowFlight(true);
                }
            }
            for (Effondrement.Bloc b : effondrement.tomber(now)) {
                tomber(b);
            }
            for (Player p : tombes) {
                partie.eliminer(p, null, null); // pas de ligne dans le chat : une nouvelle dans la barre d'action
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "TNT Run : erreur pendant la manche", t);
        }
    }

    /** Fin du délai de grâce : le sol commence à tomber (sous-titre rouge, petit son, barre de boss rouge). */
    private void annoncerLaChute(long now) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, "", "<red>Le sol tombe !", 0, 25, 8);
            p.playSound(p.getLocation(), Sound.ENTITY_TNT_PRIMED, 0.35f, 1.4f);
        }
        afficher(now);
        dernierAffichage = now;
    }

    /** Une chute sous le dernier étage (ou un coup mortel) : éliminé sans ligne dans le chat (l'ordre est dit à la fin). */
    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        Participant part = partie.participant(p.getUniqueId());
        if (part != null && phase == Phase.MANCHE) {
            chutes.putIfAbsent(part.id(), ticks);
        }
        partie.eliminer(p, null, killer);
        return true;
    }

    /** Le bloc et la TNT dessous disparaissent (sans physique) ; un peu de poussière qui tombe. */
    private void tomber(Effondrement.Bloc b) {
        World w = partie.world();
        Block haut = w.getBlockAt(b.x(), b.y(), b.z());
        Block tnt = w.getBlockAt(b.x(), b.y() - 1, b.z());
        if (haut.getType().isAir()) {
            return;
        }
        BlockData d = haut.getBlockData();
        haut.setType(Material.AIR, false);
        if (tnt.getType() == Material.TNT) {
            tnt.setType(Material.AIR, false);
        }
        Location c = haut.getLocation().add(0.5, 0.2, 0.5);
        w.spawnParticle(Particle.BLOCK, c, 6, 0.3, 0.1, 0.3, d);
        w.spawnParticle(Particle.FALLING_DUST, c.clone().add(0, -1, 0), 3, 0.3, 0.2, 0.3, d);
        if ((b.x() + b.z()) % 3 == 0) {
            w.playSound(c, Sound.BLOCK_SAND_FALL, 0.35f, 0.9f);
        }
        Etage e = arene.etageA(b.y());
        if (e != null) {
            restants[e.numero()] = Math.max(0, restants[e.numero()] - 1);
        }
        UUID qui = auteurs.remove(b);
        if (qui != null) {
            blocs.merge(qui, 1, Integer::sum);
        }
    }

    /** Le double saut d'un joueur en jeu : un bond en avant ; false s'il n'en a plus (ou hors d'une manche). */
    boolean doubleSaut(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        if (phase != Phase.MANCHE || part == null || !part.enVie() || !partie.dansLArene(p)
                || p.getGameMode() == GameMode.SPECTATOR) {
            return false;
        }
        int n = sauts.getOrDefault(p.getUniqueId(), 0);
        p.setFlying(false);
        p.setAllowFlight(false);
        if (System.currentTimeMillis() < tientJusqua) {
            // le sol tient encore : le double saut ne part pas (et n'est pas décompté)
            perso.put(p.getUniqueId(), new Nouvelle("<yellow>Attends que le sol tombe !",
                    System.currentTimeMillis() + 1_500));
            partie.cadre().msg().actionBar(p, "<yellow>Attends que le sol tombe !");
            return false;
        }
        if (n <= 0) {
            return false;
        }
        if (!arene.sautPermis(p.getLocation().getY())) {
            return false; // déjà haut au-dessus de l'étage du haut : pas un saut de plus (la plume est gardée)
        }
        sauts.put(p.getUniqueId(), n - 1);
        sautsFaits.merge(p.getUniqueId(), 1, Integer::sum);
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-6) {
            dir = new Vector(0, 0, 0);
        } else {
            dir.normalize().multiply(0.62);
        }
        p.setVelocity(dir.setY(0.88));
        p.setFallDistance(0);
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.1f);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.1, 0), 12, 0.3, 0.05, 0.3, 0.02);
        mettrePlume(p, n - 1);
        return true;
    }

    // ════════════════════════════════════════════════════════════
    //  Le déroulement (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        switch (phase) {
            case MANCHE -> {
                boolean temps = debutManche >= 0 && now - debutManche >= reglages.dureeMancheSec() * 1000L;
                if (Manches.finie(partie.vivants(), solo(), temps)) {
                    finirManche(now, temps);
                }
            }
            case ENTRE -> {
                if (now >= phaseJusqua) {
                    lancerManche(now);
                }
            }
            case DEPART -> {
                long s = (phaseJusqua - now + 999) / 1000;
                if (now >= phaseJusqua) {
                    partir(now);
                } else if (s != dernierCompte) {
                    dernierCompte = s;
                    for (Player p : partie.joueursDansLArene()) {
                        partie.cadre().msg().title(p, "<yellow>" + s, "<gray>" + mancheTexteMaj(), 0, 25, 0);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
                    }
                }
            }
            case FINIE -> {
            }
        }
        if (now - dernierAffichage >= 500) {
            dernierAffichage = now;
            afficher(now);
        }
    }

    /** La manche est finie : points, annonce, puis la suivante (ou la fin de la partie). */
    private void finirManche(long now, boolean temps) {
        partie.entracte(true);
        // la dernière nouvelle (« X est tombé · 2 joueurs en vie ») ne reste pas affichée pendant les résultats
        flash = null;
        for (Player pl : partie.joueursDansLArene()) {
            partie.cadre().msg().actionBar(pl, 0, "");
        }
        for (Participant p : partie.participants()) {
            if (p.enVie()) {
                tenir(p.id(), now);
            }
        }
        effondrement.vider();
        auteurs.clear();
        retirerLesObjets();
        if (solo()) {
            tenuMs = now - debutManche;
            resultat = Classement.Resultat.sansGagnant("Entraînement terminé");
            phase = Phase.FINIE;
            return;
        }
        List<IssueManche.Coureur> coureurs = new ArrayList<>();
        for (Participant p : partie.participants()) {
            if (p.statut() == Participant.Statut.PARTI) {
                continue;
            }
            coureurs.add(new IssueManche.Coureur(p.id(), p.enVie(), chutes.getOrDefault(p.id(), ticks),
                    blocsManche.getOrDefault(p.id(), 0)));
        }
        IssueManche.Issue issue = IssueManche.juger(coureurs);
        List<Participant> winners = new ArrayList<>();
        for (UUID id : issue.gagnants()) {
            Participant p = partie.participant(id);
            if (p != null) {
                winners.add(p);
            }
        }
        winners.forEach(p -> p.ajouterScore(1));
        manchesJouees = manche;
        List<String> names = winners.stream().map(Participant::nom).toList();
        String who = Msg.mini().escapeTags(Classement.liste(names));
        String line;
        if (names.isEmpty()) {
            line = issue.nulle() && issue.ordre().size() > 1 && coureurs.stream().noneMatch(IssueManche.Coureur::debout)
                    ? "personne ne tient : " + mancheTexte() + " nulle" : "personne ne gagne la " + mancheTexte();
        } else if (temps) {
            line = "temps écoulé : " + who + (names.size() > 1 ? " gagnent" : " gagne") + " la " + mancheTexte();
        } else {
            line = who + (names.size() > 1 ? " gagnent" : " gagne") + " la " + mancheTexte();
        }
        annoncer("<red>TNT Run</red> <gray>: <white>" + line + "</white>. Points : " + points() + ".");
        if (!issue.ordre().isEmpty()) {
            List<String> ordre = new ArrayList<>();
            for (UUID id : issue.ordre()) {
                Participant p = partie.participant(id);
                if (p != null) {
                    ordre.add(Msg.mini().escapeTags(p.nom()));
                }
            }
            annoncer("<gray>Ordre de chute : <white>" + String.join("</white>, <white>", ordre) + "</white>.");
        }
        List<Integer> pts = partie.participants().stream().filter(p -> p.statut() != Participant.Statut.PARTI)
                .map(Participant::score).toList();
        if (Manches.jouee(pts, manchesJouees, reglages.manches())) {
            resultat = resultatFinal();
            phase = Phase.FINIE;
            return;
        }
        String title = names.isEmpty() ? (issue.nulle() ? "<gold>Manche " + manche + " nulle"
                : "<gold>Manche " + manche + " : personne !")
                : names.size() > 1 ? "<gold>Manche " + manche + " : égalité !" : "<gold>Manche " + manche + " : " + who + " !";
        String sous = names.isEmpty() && issue.nulle() ? "Personne ne tient — les étages se reconstruisent…"
                : (temps ? "Temps écoulé — " : "") + "Les étages se reconstruisent…";
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, title, "<gray>" + sous, 5, 50, 10);
            boolean won = names.contains(p.getName());
            p.playSound(p.getLocation(), won ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.2f);
        }
        phase = Phase.ENTRE;
        phaseJusqua = now + ENTRACTE_MS;
    }

    /** La manche suivante : étages remis à neuf, tout le monde sur l'étage du haut, compte à rebours. */
    private void lancerManche(long now) {
        manche++;
        int remis = remettreANeuf();
        List<Player> back = partie.nouvelleManche(DEPART_MS);
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : manche " + manche + " ("
                + TextUtil.count(back.size(), "joueur", "joueurs") + ", " + TextUtil.count(remis, "bloc remis",
                "blocs remis") + ").");
        phase = Phase.DEPART;
        phaseJusqua = now + DEPART_MS;
        dernierCompte = -1;
    }

    /** Fin du compte à rebours : on joue. */
    private void partir(long now) {
        partie.entracte(false);
        commencerManche(now);
        annoncer("<red>TNT Run</red> <gray>: <white>" + mancheTexteMaj() + "</white> : c'est reparti !");
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, "<green>C'est parti !", "<gray>" + mancheTexteMaj(), 0, 20, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        }
    }

    /** Remet chaque étage à neuf (le dessus et la TNT, sans physique) ; le nombre de blocs remis. */
    int remettreANeuf() {
        World w = partie.world();
        int[] n = {0};
        for (Etage e : arene.etages()) {
            e.masque().pourChaque((x, z) -> {
                // la TNT d'abord : le sable n'est jamais posé au-dessus du vide
                n[0] += remettre(w, x, e.y() - 1, z);
                n[0] += remettre(w, x, e.y(), z);
            });
            restants[e.numero()] = totaux[e.numero()];
        }
        return n[0];
    }

    private int remettre(World w, int x, int y, int z) {
        String s = arene.maquette().etat(x, y, z);
        if (s == null) {
            return 0;
        }
        BlockData d = etats.computeIfAbsent(s, k -> {
            try {
                return Bukkit.createBlockData(k);
            } catch (IllegalArgumentException e) {
                return Bukkit.createBlockData(fr.leqg.minijeux.monde.maquette.Maquette.id(k));
            }
        });
        Block b = w.getBlockAt(x, y, z);
        if (b.getType() == d.getMaterial()) {
            return 0;
        }
        b.setBlockData(d, false);
        return 1;
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (partie.presents() == 0) {
            // tout le monde est parti : partie désertée (le cadre s'en occupe) ; rien n'est compté
            return null;
        }
        if (phase == Phase.FINIE) {
            compte = true;
            return resultat;
        }
        // plus qu'un joueur (les autres sont partis) : il gagne la partie
        if (!solo() && partie.presents() == 1) {
            phase = Phase.FINIE;
            partie.entracte(true);
            effondrement.vider();
            retirerLesObjets();
            resultat = Classement.meilleurScore(partie.participants()); // par forfait
            compte = true;
            return resultat;
        }
        return null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        compte = true;
        if (solo()) {
            return Classement.Resultat.sansGagnant("Entraînement terminé");
        }
        return resultatFinal();
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        Player pl = Bukkit.getPlayer(p.id());
        if (phase == Phase.MANCHE) {
            tenir(p.id(), System.currentTimeMillis());
            if (p.statut() == Participant.Statut.ELIMINE) {
                chutes.putIfAbsent(p.id(), ticks);
            }
            if (!solo() && p.statut() != Participant.Statut.PARTI) {
                flash = "<red>" + Msg.mini().escapeTags(p.nom()) + "</red> <gray>est tombé · <white>"
                        + Classement.enVie(partie.vivants());
                flashJusqua = System.currentTimeMillis() + 2_000;
                dernierAffichage = 0; // la nouvelle tout de suite
            }
        }
        if (p.statut() == Participant.Statut.PARTI) {
            // un joueur parti : on ne touche qu'à ce que le jeu lui montre (barre, heure), jamais à son état
            if (pl != null) {
                pl.hideBossBar(barre);
                if (heureVue.remove(p.id())) {
                    pl.resetPlayerTime();
                }
            }
            barreVue.remove(p.id());
            return;
        }
        if (pl == null || p.statut() != Participant.Statut.ELIMINE || solo() || !partie.dansLArene(pl)) {
            return; // seul : le titre de fin suit tout de suite
        }
        partie.cadre().msg().title(pl, "<red>Éliminé !", "<gray>Regarde la fin de la manche", 0, 40, 10);
    }

    /** Le résultat de la partie : le plus de manches gagnées ; personne si aucune manche n'a été gagnée. */
    private Classement.Resultat resultatFinal() {
        boolean point = partie.participants().stream()
                .anyMatch(p -> p.statut() != Participant.Statut.PARTI && p.score() > 0);
        return point ? Classement.meilleurScore(partie.participants())
                : Classement.Resultat.sansGagnant("Personne n'a gagné de manche");
    }

    /** Le temps tenu dans cette manche (pour la statistique « plus longue manche »). */
    private void tenir(UUID id, long now) {
        if (debutManche < 0) {
            return;
        }
        plusLongue.merge(id, Math.max(0, now - debutManche), Math::max);
    }

    @Override
    public boolean spectateurHorsLimite(Location l) {
        return arene.horsLimite(l.getX(), l.getY(), l.getZ());
    }

    @Override
    public String chute() {
        return "est tombé sous le dernier étage";
    }

    // ════════════════════════════════════════════════════════════
    //  Gestes des joueurs, la plume
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case PlayerInteractEvent i -> {
                if (estPlume(i.getItem()) && (i.getAction() == Action.RIGHT_CLICK_AIR
                        || i.getAction() == Action.RIGHT_CLICK_BLOCK)) {
                    i.setCancelled(true);
                    doubleSaut(p);
                }
            }
            case BlockPlaceEvent pl -> pl.setCancelled(true);
            default -> {
            }
        }
    }

    /** Une plume à chaque joueur en jeu, seulement s'il est bien dans l'arène (jamais un joueur rentré en survie). */
    private void donnerLesPlumes() {
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                sauts.put(part.id(), reglages.doublesSauts());
                p.getInventory().clear();
                mettrePlume(p, reglages.doublesSauts());
                p.getInventory().setHeldItemSlot(CASE_PLUME);
            }
        }
    }

    /** La plume avec autant d'exemplaires que de doubles sauts restants (aucune quand il n'y en a plus). */
    private void mettrePlume(Player p, int n) {
        p.getInventory().setItem(CASE_PLUME, n <= 0 ? null : plume(n));
    }

    /** Fin de manche : plus de plume, plus de double saut (seulement pour ceux en jeu dans l'arène). */
    private void retirerLesObjets() {
        for (Participant part : partie.participants()) {
            Player p = part.statut() != Participant.Statut.PARTI ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                p.getInventory().clear();
                p.setItemOnCursor(null);
                if (p.getGameMode() != GameMode.SPECTATOR) {
                    p.setFlying(false);
                    p.setAllowFlight(false);
                }
            }
            sauts.put(part.id(), 0);
        }
    }

    /** La plume du double saut. */
    static ItemStack plume(int n) {
        ItemStack it = ItemStack.of(Material.FEATHER, Math.max(1, Math.min(64, n)));
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<white>Double saut"));
        // un nom affiché vide : en main, le nom de l'objet ne s'affiche plus au-dessus de la barre (il cachait la
        // ligne « Étage … · Doubles sauts ») ; le nom passe en tête de la description
        it.setData(DataComponentTypes.CUSTOM_NAME, Component.empty());
        it.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Msg.mm("<!i><white>Double saut"),
                Msg.mm("<!i><gray>Appuie deux fois sur Espace,"), Msg.mm("<!i><gray>ou clic droit avec la plume."),
                Msg.mm("<!i><gray>Une plume = un double saut."))));
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, "plume"));
        Keys.markCustom(it);
        return it;
    }

    static boolean estPlume(@Nullable ItemStack it) {
        if (it == null || it.getType() != Material.FEATHER || !it.hasItemMeta()) {
            return false;
        }
        return "plume".equals(it.getItemMeta().getPersistentDataContainer().get(Keys.of(OBJET),
                PersistentDataType.STRING));
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage : barre de boss, barre d'action, heure, tableau
    // ════════════════════════════════════════════════════════════

    private void afficher(long now) {
        String nom;
        float progres;
        BossBar.Color couleur;
        switch (phase) {
            case MANCHE -> {
                long reste = reglages.dureeMancheSec() * 1000L - (now - debutManche);
                if (now < tientJusqua) {
                    long s = (tientJusqua - now + 999) / 1000;
                    nom = "<yellow>Le sol tient encore " + TextUtil.count(s, "seconde", "secondes")
                            + " : écarte-toi des autres !";
                    couleur = BossBar.Color.YELLOW;
                } else {
                    nom = "<red>TNT Run</red> <gray>·</gray> <white>" + (solo() ? "Entraînement" : mancheTexteMaj())
                            + "</white> <gray>·</gray> <white>" + minutes(reste / 1000);
                    couleur = BossBar.Color.RED;
                }
                progres = (float) Math.max(0, Math.min(1, reste / (reglages.dureeMancheSec() * 1000.0)));
            }
            case ENTRE -> {
                nom = "<gold>Manche " + manche + " terminée</gold> <gray>· les étages se reconstruisent";
                progres = 1f;
                couleur = BossBar.Color.YELLOW;
            }
            case DEPART -> {
                nom = "<yellow>" + mancheTexteMaj() + " : prépare-toi !";
                progres = 1f;
                couleur = BossBar.Color.YELLOW;
            }
            default -> {
                nom = "<gold>Partie terminée";
                progres = 1f;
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
                p.setPlayerTime(arene.heure(), false);
            }
            Participant part = partie.participant(p.getUniqueId());
            if (phase == Phase.MANCHE && part != null && part.enVie() && p.getGameMode() != GameMode.SPECTATOR) {
                partie.cadre().msg().actionBar(p, barreAction(p, now));
            } else if (phase == Phase.MANCHE && flash != null && now < flashJusqua) {
                partie.cadre().msg().actionBar(p, flash);
            }
        }
        // ceux qui ne sont plus dans l'arène ne voient plus la barre
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                if (pl != null) {
                    pl.hideBossBar(barre);
                }
                barreVue.remove(id);
            }
        }
    }

    /** « Étage bleu ciel · Doubles sauts ✦✦ ». */
    private String barreAction(Player p, long now) {
        Nouvelle n0 = perso.get(p.getUniqueId());
        if (n0 != null) {
            if (now < n0.jusqua()) {
                return n0.texte();
            }
            perso.remove(p.getUniqueId());
        }
        if (flash != null && now < flashJusqua) {
            return flash;
        }
        Etage e = arene.etageDe(p.getLocation().getY());
        StringBuilder sb = new StringBuilder();
        if (e != null) {
            sb.append("<gray>Étage <").append(e.couleur()).append(">").append(e.nom()).append("</")
                    .append(e.couleur()).append(">");
        }
        if (reglages.doublesSauts() > 0) {
            int n = sauts.getOrDefault(p.getUniqueId(), 0);
            if (!sb.isEmpty()) {
                sb.append(" <dark_gray>·</dark_gray> ");
            }
            sb.append("<gray>Doubles sauts ").append("<white>").append("✦".repeat(Math.max(0, n)))
                    .append("<dark_gray>").append("✦".repeat(Math.max(0, reglages.doublesSauts() - n)));
        }
        return sb.toString();
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        if (solo()) {
            long t = debutManche < 0 ? 0 : reglages.dureeMancheSec() - (now - debutManche) / 1000;
            return phase == Phase.MANCHE ? "<#8ec5fc>Entraînement :</#8ec5fc> <white>" + minutes(t)
                    : "<gold>Entraînement terminé";
        }
        String head = "<#8ec5fc>Manche " + manche + "/" + reglages.manches() + " :</#8ec5fc> ";
        return switch (phase) {
            case MANCHE -> head + "<white>" + minutes(reglages.dureeMancheSec() - (now - debutManche) / 1000);
            case ENTRE -> head + "<gray>terminée";
            case DEPART -> head + "<yellow>départ…";
            case FINIE -> "<gold>Partie terminée";
        };
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        out.add("");
        out.add("<gold>Étages</gold> <gray>(sol restant)");
        // du haut vers le bas, deux par ligne
        List<String> cases = new ArrayList<>();
        for (int i = arene.etages().size() - 1; i >= 0; i--) {
            Etage e = arene.etages().get(i);
            int pct = totaux[i] == 0 ? 0 : (int) Math.round(100.0 * restants[i] / totaux[i]);
            cases.add("<" + e.couleur() + ">■</" + e.couleur() + "> <white>" + pct + " %");
        }
        for (int i = 0; i < cases.size(); i += 2) {
            out.add(cases.get(i) + (i + 1 < cases.size() ? "  " + cases.get(i + 1) : ""));
        }
        if (solo()) {
            int n = blocs.values().stream().mapToInt(Integer::intValue).sum();
            out.add("");
            out.add("<#8ec5fc>Blocs tombés :</#8ec5fc> <white>" + n);
            return out;
        }
        out.add("");
        out.add("<gold>Manches gagnées");
        int max = 8;
        for (Participant p : classement()) {
            if (max-- <= 0) {
                break;
            }
            out.add((p.enVie() ? "<white>" : "<gray>") + Msg.mini().escapeTags(p.nom()) + " <gold>" + p.score());
        }
        return out;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Participant p = partie.participant(viewer.getUniqueId());
        if (p == null) {
            return null;
        }
        String b = TextUtil.count(blocs.getOrDefault(viewer.getUniqueId(), 0), "bloc", "blocs");
        int ds = sautsFaits.getOrDefault(viewer.getUniqueId(), 0);
        String sautsTexte = ds == 0 ? "" : ", fait " + TextUtil.count(ds, "double saut", "doubles sauts");
        if (solo()) {
            long held = tenuMs >= 0 ? tenuMs : debutManche < 0 ? 0 : System.currentTimeMillis() - debutManche;
            return "<gray>Entraînement : tu as tenu <white>" + minutes(held / 1000) + "</white>"
                    + (ds == 0 ? " et fait tomber <white>" + b + "</white>."
                    : ", fait tomber <white>" + b + "</white> et fait " + TextUtil.count(ds, "double saut",
                    "doubles sauts") + ".");
        }
        return "<gray>Tu as fait tomber <white>" + b + "</white>" + sautsTexte + " et gagné <white>"
                + TextUtil.count(p.score(), "manche", "manches") + "</white>.";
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
        effondrement.vider();
        if (compte) {
            compterStats();
        }
    }

    /** Les statistiques du TNT Run (seulement une partie jouée jusqu'au bout : comptées à la fin). */
    private void compterStats() {
        try {
            for (Participant part : partie.participants()) {
                UUID id = part.id();
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + TntRun.ID + ".blocs", blocs.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + TntRun.ID + ".manches", part.score());
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + TntRun.ID + ".doubles-sauts",
                        sautsFaits.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.max(id, "mj." + TntRun.ID + ".plus-longue-manche",
                        plusLongue.getOrDefault(id, 0L) / 1000);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "TNT Run : stats", t);
        }
    }

    @Override
    public void nettoyer() {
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
        // la revanche : proposée au salon à ceux qui ont joué jusqu'au bout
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
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + TntRun.ID + "'>"
                    + "<hover:show_text:'<gray>Rejoindre la file du TNT Run'><green>[Rejouer au TNT Run]</green>"
                    + "</hover></click>");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Petits outils
    // ════════════════════════════════════════════════════════════

    /** Les joueurs encore là, du plus de manches gagnées au moins (puis dans l'ordre d'arrivée). */
    private List<Participant> classement() {
        List<Participant> list = new ArrayList<>(partie.participants().stream()
                .filter(p -> p.statut() != Participant.Statut.PARTI).toList());
        list.sort(Comparator.comparingInt(Participant::score).reversed().thenComparingInt(Participant::numero));
        return list;
    }

    /** Points de chacun : « Alice 2, Bob 1, Chloé 0 ». */
    private String points() {
        List<Map.Entry<String, Integer>> l = new ArrayList<>();
        for (Participant p : classement()) {
            l.add(Map.entry(Msg.mini().escapeTags(p.nom()), p.score()));
        }
        return textePoints(l);
    }

    /** Au-delà de ce nombre de joueurs, ceux à zéro point ne sont plus nommés un par un. */
    static final int POINTS_DETAILLES = 6;

    /**
     * « Alice 2, Bob 1, Chloé 0 » (du premier au dernier) ; à plus de {@link #POINTS_DETAILLES} joueurs, seuls ceux qui
     * ont des points sont nommés (« Alice 1, les autres 0 », « 0 pour tout le monde ») : à quinze, la ligne prenait
     * trois lignes du chat.
     */
    static String textePoints(List<Map.Entry<String, Integer>> classement) {
        List<String> parts = new ArrayList<>();
        boolean resume = classement.size() > POINTS_DETAILLES;
        int zeros = 0;
        for (Map.Entry<String, Integer> e : classement) {
            if (resume && e.getValue() == 0) {
                zeros++;
                continue;
            }
            parts.add(e.getKey() + " " + e.getValue());
        }
        if (resume && parts.isEmpty()) {
            return "0 pour tout le monde";
        }
        if (resume && zeros > 0) {
            parts.add(zeros == 1 ? "l'autre 0" : "les autres 0");
        }
        return String.join(", ", parts);
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    /** « manche 2 sur 3 ». */
    private String mancheTexte() {
        return "manche " + manche + " sur " + reglages.manches();
    }

    private String mancheTexteMaj() {
        return "Manche " + manche + " sur " + reglages.manches();
    }

    /** « 1:05 ». */
    static String minutes(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    /** « 2 min 30 s », « 2 min », « 45 s ». */
    static String minutesTexte(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        if (m == 0) {
            return s + " s";
        }
        return m + " min" + (s == 0 ? "" : " " + s + " s");
    }

    Phase phase() {
        return phase;
    }

    int manche() {
        return manche;
    }

    Arene arene() {
        return arene;
    }
}
