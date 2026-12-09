package fr.leqg.minijeux.jeu;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.espace.Espaces;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Une partie en cours : son arène (un monde jetable), ses joueurs, ses spectateurs et ses étapes ({@link Cycle}).
 * Tout se passe dans l'espace des mini-jeux : les joueurs vont du salon à l'arène et reviennent au salon, jamais en
 * survie. La partie ne touche jamais un joueur qui n'est pas vraiment dans son arène ({@link #dansLArene}) : un
 * joueur de la partie parti ailleurs (rentré en survie, déconnecté…) compte comme un abandon. Thread principal.
 */
public final class Partie implements Presence.Inscrite {

    /** Arène encore occupée à la fin (un joueur en plein passage) : nouvel essai de suppression tous les 10 ticks. */
    private static final int ESSAIS_SUPPRESSION = 40;

    private final Cadre cadre;
    private final String id;
    private final TypeDeJeu type;
    private final long graine;
    private PlanArene plan;
    private final World world;
    /** Les autres mondes de la partie (Nether et End d'un monde complet, le Manhunt) ; vide pour une arène. */
    private final List<World> annexes = new ArrayList<>();
    /** Les joueurs en vie déconnectés dont le jeu garde la place ({@link Jeu#garderPlace}). */
    private final Set<UUID> absents = new LinkedHashSet<>();
    private final Cycle cycle;
    private final Jeu jeu;
    private final Map<UUID, Participant> participants = new LinkedHashMap<>();
    /** Joueurs du salon venus regarder. */
    private final Set<UUID> visiteurs = new LinkedHashSet<>();
    /** Où chaque joueur attend le départ (il ne doit pas en bouger). */
    private final Map<UUID, Location> departs = new HashMap<>();
    /** Les éliminations d'un même passage de la boucle (5 ticks) ont le même rang : ils tombent « ensemble ». */
    private final Rangs rangs = new Rangs();
    private long tours;
    /** Minimum de joueurs de cette partie (moins que celui du jeu si un admin l'a lancée avec moins de joueurs). */
    private int minimum;
    /** Entre deux manches : personne n'est éliminé. */
    private boolean entracte;
    /** Début d'une manche : les joueurs restent sur leur point de départ jusqu'à ce moment (ms). */
    private long gelJusqua;
    private long dernierAffichage;
    private long dernierCompte = -1;
    private Classement.Resultat resultat;
    private boolean nettoyee;

    private Partie(Cadre cadre, String id, TypeDeJeu type, long graine, PlanArene plan, World world, long now) {
        this.cadre = cadre;
        this.id = id;
        this.type = type;
        this.graine = graine;
        this.plan = plan;
        this.world = world;
        this.cycle = new Cycle(now, cadre.attenteMs(), type.regles().dureeMaxSec() * 1000L, cadre.finMs());
        this.jeu = type.nouveau(this);
    }

    /**
     * Lance une partie : crée l'arène (thread principal), charge ses chunks en arrière-plan, puis y met les joueurs.
     *
     * @return la partie (en préparation)
     */
    public static Partie lancer(Cadre cadre, TypeDeJeu type, List<Player> joueurs, long graine, java.nio.file.Path dossierLeqg) {
        return lancer(cadre, type, joueurs, graine, dossierLeqg, null);
    }

    /**
     * Lance une partie d'après le long dessin de sa carte, déjà fait en arrière-plan ({@link TypeDeJeu#dessin}).
     *
     * @param dessin le dessin (null : la carte est faite ici, sur le thread principal)
     */
    public static Partie lancer(Cadre cadre, TypeDeJeu type, List<Player> joueurs, long graine, java.nio.file.Path dossierLeqg,
                                @org.jetbrains.annotations.Nullable Object dessin) {
        PlanArene plan = dessin == null ? type.plan(graine, joueurs.size()) : type.plan(graine, joueurs.size(), dessin);
        List<World> trio = null;
        World w;
        if (type.mondeComplet()) {
            trio = cadre.arenes().creerTrio(type.id(), type.regles(), graine, dossierLeqg, cadre.tempsDuMonde(),
                    type.difficulteMonde());
            w = trio.getFirst();
            try {
                fr.leqg.core.espace.MondesLies.lier(trio.get(0), trio.get(1), trio.get(2));
            } catch (RuntimeException e) {
                for (World x : trio) {
                    cadre.arenes().supprimer(x, true);
                }
                throw e;
            }
        } else {
            w = cadre.arenes().creer(type.id(), plan, type.regles(), graine, dossierLeqg, cadre.tempsDuMonde());
        }
        try {
            String id = w.getKey().getKey().substring("partie_".length());
            Partie p = new Partie(cadre, id, type, graine, plan, w, System.currentTimeMillis());
            if (trio != null) {
                p.annexes.add(trio.get(1));
                p.annexes.add(trio.get(2));
                p.cycle.preparationMax(type.preparationMaxMs());
            }
            int n = 0;
            for (Player j : joueurs) {
                p.participants.put(j.getUniqueId(), new Participant(j.getUniqueId(), j.getName(), n++));
            }
            // une partie lancée par un admin avec moins de joueurs que le minimum du jeu (pour essayer seul…)
            p.minimum = Rangs.minimum(type.minJoueurs(), p.participants.size());
            p.preparer();
            return p;
        } catch (RuntimeException e) {
            // rien ne doit rester derrière une partie qui ne démarre pas : l'arène (et son Nether, son End) part
            List<World> creees = trio != null ? trio : List.of(w);
            fr.leqg.core.espace.MondesLies.delier(w);
            for (World x : creees) {
                try {
                    cadre.arenes().supprimer(x, true);
                } catch (RuntimeException ignored) {
                    // supprimée au prochain démarrage (arène orpheline)
                }
            }
            throw e;
        }
    }

    /** Fait comme si la partie avait commencé {@code ms} plus tôt (banc de test seulement : le temps limite). */
    public void decalerLeTemps(long ms) {
        cycle.decaler(ms);
    }

    private void preparer() {
        CompletableFuture<PlanArene> depart = null;
        try {
            depart = jeu.chercherDepart();
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : recherche du départ", t);
        }
        if (depart == null) {
            chargerPuisEntrer();
            return;
        }
        depart.whenComplete((nouveau, err) -> {
            Runnable go = () -> {
                if (nettoyee || cycle.etat() != Cycle.Etat.PREPARATION) {
                    return;
                }
                if (err != null || nouveau == null) {
                    cadre.plugin().getLogger().log(Level.WARNING, "Partie " + id + " : départ introuvable, partie annulée",
                            err);
                    cycle.arreter(System.currentTimeMillis(), Cycle.Issue.ANNULEE);
                    return;
                }
                plan = nouveau;
                chargerPuisEntrer();
            };
            if (Bukkit.isPrimaryThread()) {
                go.run();
            } else if (cadre.plugin().isEnabled()) {
                Bukkit.getScheduler().runTask(cadre.plugin(), go);
            }
        });
    }

    private void chargerPuisEntrer() {
        List<CompletableFuture<?>> loads = new ArrayList<>();
        int cx = (int) Math.floor(plan.centreX()) >> 4;
        int cz = (int) Math.floor(plan.centreZ()) >> 4;
        int r = Math.max(0, plan.rayonChunks());
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                loads.add(world.getChunkAtAsync(x, z));
            }
        }
        CompletableFuture.allOf(loads.toArray(new CompletableFuture[0])).whenComplete((v, err) -> {
            Runnable go = () -> {
                if (err != null) {
                    cadre.plugin().getLogger().log(Level.WARNING, "Arène " + world.getName() + " : chunks non chargés", err);
                }
                if (cycle.etat() == Cycle.Etat.PREPARATION) {
                    entrer();
                }
            };
            if (Bukkit.isPrimaryThread()) {
                go.run();
            } else if (cadre.plugin().isEnabled()) {
                Bukkit.getScheduler().runTask(cadre.plugin(), go);
            }
        });
    }

    /**
     * Les joueurs entrent dans l'arène (même espace : du salon à l'arène). Seuls ceux qui sont encore au salon avec leur
     * coffre y entrent ; les autres (rentrés en survie, déconnectés, en plein passage) ont abandonné et ne sont pas
     * touchés. Téléporté d'abord, remis à zéro ensuite (dans l'arène seulement).
     */
    private void entrer() {
        long now = System.currentTimeMillis();
        try {
            jeu.preparer(); // l'arène est chargée : le décor du jeu (personnages, étiquettes…), avant l'arrivée des joueurs
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : erreur en préparant l'arène", t);
        }
        Location salon = cadre.salon();
        World salonWorld = salon == null ? null : salon.getWorld();
        for (Participant part : participants.values()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            Player p = Bukkit.getPlayer(part.id());
            if (p == null || ou(p, salonWorld) != Presence.Ou.ICI) {
                if (p != null) {
                    cadre.plugin().getLogger().info("[minijeux] Partie " + id + " : " + p.getName() + " n'est plus au salon,"
                            + " il n'entre pas dans l'arène (abandon).");
                }
                part.partir(rangs.depart());
                continue;
            }
            PlanArene.Point pt = plan.apparition(part.numero());
            Location at = new Location(world, pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
            if (!p.teleport(at) || !dansLArene(p)) {
                part.partir(rangs.depart());
                if (ou(p, salonWorld) == Presence.Ou.ICI) {
                    cadre.auSalon(p);
                }
                continue;
            }
            remettreAZero(p, type.regles().mode());
            departs.put(p.getUniqueId(), at);
            cadre.msg().title(p, "<gold>" + type.nom(), "<gray>Prépare-toi…", 5, 30, 5);
        }
        cycle.pret(now);
        // le tableau de la partie tout de suite (pas celui du salon pendant la première seconde)
        dernierAffichage = now;
        afficher(now);
    }

    /**
     * Vie, faim et inventaire remis à zéro pour une partie (ou une réapparition). Seulement pour un joueur dont la
     * partie a vérifié qu'il est dans son arène ({@link #dansLArene}).
     */
    public static void remettreAZero(Player p, GameMode mode) {
        p.getInventory().clear();
        p.setItemOnCursor(null);
        p.clearActivePotionEffects();
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setFallDistance(0);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExp(0);
        p.setLevel(0);
        p.setGameMode(mode);
        if (mode == GameMode.SPECTATOR) {
            // un spectateur vole (sinon il tombe à travers l'arène et se fait remonter sans cesse)
            p.setAllowFlight(true);
            p.setFlying(true);
        } else {
            p.setAllowFlight(false);
            p.setFlying(false);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Qui la partie peut toucher
    // ════════════════════════════════════════════════════════════

    /** Où est ce joueur pour la partie, par rapport à ce monde (l'arène, ou le salon au moment d'y entrer). */
    static Presence.Ou ou(@Nullable Player p, @Nullable World w) {
        if (p == null || !p.isOnline()) {
            return Presence.Ou.AILLEURS;
        }
        return Presence.ou(true, w != null && p.getWorld().getUID().equals(w.getUID()), Espaces.isMiniJeux(p),
                EspaceService.marque(p), EspaceService.enQuarantaine(p), Espaces.isInTransfer(p.getUniqueId()));
    }

    /** Où est ce joueur pour la partie, par rapport à tous ses mondes (l'arène, ou le trio d'un monde complet). */
    Presence.Ou ou(@Nullable Player p) {
        if (p == null || !p.isOnline()) {
            return Presence.Ou.AILLEURS;
        }
        return Presence.ou(true, contientMonde(p.getWorld()), Espaces.isMiniJeux(p), EspaceService.marque(p),
                EspaceService.enQuarantaine(p), Espaces.isInTransfer(p.getUniqueId()));
    }

    /** Ce monde est-il un monde de cette partie (l'arène, ou le Nether ou l'End d'un monde complet) ? */
    public boolean contientMonde(@Nullable World w) {
        if (w == null) {
            return false;
        }
        if (world.getUID().equals(w.getUID())) {
            return true;
        }
        for (World a : annexes) {
            if (a.getUID().equals(w.getUID())) {
                return true;
            }
        }
        return false;
    }

    /** Tous les mondes de la partie : l'arène d'abord, puis le Nether et l'End d'un monde complet. */
    public List<World> mondes() {
        List<World> l = new ArrayList<>(1 + annexes.size());
        l.add(world);
        l.addAll(annexes);
        return l;
    }

    /**
     * Le joueur est-il vraiment dans cette arène : aux mini-jeux, avec son coffre de survie, pas en plein passage ?
     * Sinon la partie (et le jeu) ne doit jamais le toucher : ni inventaire, ni mode de jeu, ni téléportation.
     */
    public boolean dansLArene(@Nullable Player p) {
        return ou(p) == Presence.Ou.ICI;
    }

    /**
     * Un joueur de la partie qui n'est plus dans l'arène (rentré en survie, déconnecté, sans coffre…) a abandonné : il
     * n'est plus jamais touché.
     */
    private void verifierPresences() {
        for (Participant part : List.copyOf(participants.values())) {
            if (part.statut() == Participant.Statut.PARTI || absents.contains(part.id())) {
                continue;
            }
            if (ou(Bukkit.getPlayer(part.id())) == Presence.Ou.AILLEURS) {
                cadre.plugin().getLogger().warning("[minijeux] Partie " + id + " : " + part.nom() + " n'est plus dans"
                        + " l'arène : compté comme un abandon (il n'est plus touché).");
                abandon(part);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le déroulement
    // ════════════════════════════════════════════════════════════

    /** Tous les 5 ticks. */
    public void tick(long now) {
        if (nettoyee) {
            return;
        }
        tours++;
        Cycle.Etat before = cycle.etat();
        // ceux venus regarder qui sont partis ailleurs ne sont plus spectateurs de la partie
        visiteurs.removeIf(v -> ou(Bukkit.getPlayer(v)) == Presence.Ou.AILLEURS);
        if (before == Cycle.Etat.ATTENTE || before == Cycle.Etat.EN_COURS) {
            verifierPresences();
        }
        if (before == Cycle.Etat.EN_COURS) {
            for (Participant part : entracte ? List.<Participant>of() : List.copyOf(participants.values())) {
                Player p = Bukkit.getPlayer(part.id());
                if (part.enVie() && p != null && dansLArene(p) && p.getLocation().getY() < plan.yElimination()) {
                    mortelle(p, chute(), null);
                }
            }
            try {
                jeu.tick(now);
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : erreur pendant la partie", t);
            }
        }
        garderLesSpectateurs();
        Classement.Resultat fin = before == Cycle.Etat.EN_COURS ? jeu.fin() : null;
        boolean changed = cycle.tick(now, presents(), vivants(), minimum, fin != null);
        Cycle.Etat after = cycle.etat();
        if (after == Cycle.Etat.ATTENTE) {
            long s = cycle.secondesRestantes(now);
            if (s != dernierCompte && s > 0) {
                dernierCompte = s;
                // le tableau suit le titre (« Départ dans 5 s » en même temps que « 5 »)
                dernierAffichage = now;
                afficher(now);
                if (s <= 5 || s % 5 == 0) {
                    String sousTitre = jeu.sousTitreDepart();
                    for (Player p : joueursDansLArene()) {
                        // (de 5 en 5, le titre reste juste une seconde : il ne survit pas au chiffre suivant du tableau)
                        cadre.msg().title(p, "<yellow>" + s, "<gray>" + sousTitre, 0, s <= 5 ? 25 : 20, 0);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
                    }
                }
            }
        }
        if (changed) {
            if (after == Cycle.Etat.EN_COURS) {
                departs.clear();
                for (Player p : joueursDansLArene()) {
                    cadre.msg().title(p, "<green>C'est parti !", "", 0, 20, 10);
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
                }
                try {
                    jeu.demarrer();
                } catch (Throwable t) {
                    cadre.plugin().getLogger().log(Level.SEVERE, "Jeu " + type.id() + " : erreur au départ", t);
                    cycle.arreter(now, Cycle.Issue.ARRETEE);
                }
            }
            if (after == Cycle.Etat.FIN) {
                try {
                    cycle.ecourterFin(jeu.dureeFinMs(cadre.finMs()));
                } catch (RuntimeException e) {
                    cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : durée de fin", e);
                }
                terminer(fin);
                // le tableau de fin tout de suite (les dernières lignes du jeu à jour)
                dernierAffichage = now;
                afficher(now);
            }
            if (after == Cycle.Etat.NETTOYAGE) {
                nettoyer();
                return;
            }
        }
        if (now - dernierAffichage >= 1000) {
            dernierAffichage = now;
            afficher(now);
        }
    }

    /** « est tombé dans le vide », ou la phrase du jeu (« est tombé dans la fosse »). */
    private String chute() {
        try {
            String c = jeu.chute();
            return c == null || c.isBlank() ? "est tombé dans le vide" : c;
        } catch (Throwable t) {
            return "est tombé dans le vide";
        }
    }

    /** Pendant l'attente (et au début de chaque manche), les joueurs restent sur leur point de départ. */
    public boolean doitResterSurPlace(UUID id) {
        if (!departs.containsKey(id)) {
            return false;
        }
        return cycle.etat() == Cycle.Etat.ATTENTE
                || (cycle.etat() == Cycle.Etat.EN_COURS && System.currentTimeMillis() < gelJusqua);
    }

    // ════════════════════════════════════════════════════════════
    //  Manches (jeux en plusieurs manches)
    // ════════════════════════════════════════════════════════════

    /**
     * Entre deux manches (true) : plus personne n'est éliminé (ni chute, ni dégâts), le jeu prépare la suite. Remis à
     * false au départ de la manche suivante.
     */
    public void entracte(boolean on) {
        entracte = on;
    }

    public boolean enEntracte() {
        return entracte;
    }

    /**
     * Nouvelle manche : chaque joueur encore là, éliminé ou non, revient en jeu à son point de départ (inventaire
     * vidé, vie et faim pleines) et y reste immobile pendant {@code gelMs}. Ceux qui regardent depuis le salon
     * restent spectateurs. Thread principal.
     *
     * @return les joueurs remis en jeu
     */
    public List<Player> nouvelleManche(long gelMs) {
        if (cycle.etat() != Cycle.Etat.EN_COURS || nettoyee) {
            return List.of();
        }
        departs.clear();
        List<Player> back = new ArrayList<>();
        for (Participant part : participants.values()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            Player p = Bukkit.getPlayer(part.id());
            Presence.Ou where = ou(p);
            if (absents.contains(part.id())) {
                continue;
            }
            if (p == null || where != Presence.Ou.ICI) {
                if (where == Presence.Ou.AILLEURS) {
                    abandon(part); // il n'est plus dans l'arène : abandon, sans le toucher
                }
                continue;
            }
            part.ranimer();
            remettreAZero(p, type.regles().mode());
            PlanArene.Point pt = plan.apparition(part.numero());
            Location at = new Location(world, pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
            if (!p.teleport(at)) {
                cadre.plugin().getLogger().warning("Partie " + id + " : " + p.getName() + " non remis à son point de départ");
            }
            departs.put(p.getUniqueId(), at);
            back.add(p);
        }
        gelJusqua = System.currentTimeMillis() + Math.max(0, gelMs);
        return back;
    }

    public @Nullable Location pointDeDepart(UUID id) {
        return departs.get(id);
    }

    private void garderLesSpectateurs() {
        double half = plan.bordure() / 2 + 8;
        for (Player p : joueursDansLArene()) {
            if (p.getGameMode() != GameMode.SPECTATOR) {
                continue;
            }
            if (!p.getWorld().getUID().equals(world.getUID())) {
                // dans le Nether ou l'End d'un monde complet : seulement pas trop bas ni trop haut
                Location l = p.getLocation();
                if (l.getY() < p.getWorld().getMinHeight() - 32 || l.getY() > p.getWorld().getMaxHeight() + 64) {
                    p.teleport(p.getWorld().getSpawnLocation());
                }
                continue;
            }
            Location l = p.getLocation();
            boolean hors = false;
            try {
                hors = jeu.spectateurHorsLimite(l);
            } catch (Throwable t) {
                // la limite du jeu ne doit jamais casser la partie
            }
            if (hors || Math.abs(l.getX() - plan.centreX()) > half || Math.abs(l.getZ() - plan.centreZ()) > half
                    || l.getY() < plan.yElimination() - 32 || l.getY() > world.getMaxHeight()) {
                p.teleport(pointSpectateurs());
            }
        }
    }

    /** Un titre de fin plus long que ça passe en sous-titre (sous « Fini ! »). */
    static final int TITRE_COURT = 14;

    private void terminer(Classement.@Nullable Resultat fin) {
        Cycle.Issue issue = cycle.issue();
        resultat = switch (issue) {
            case GAGNANT -> fin != null ? fin : jeu.finAuTemps();
            case TEMPS -> jeu.finAuTemps();
            default -> Classement.Resultat.aucun();
        };
        String equipe = resultat.gagnants().isEmpty() ? null : resultat.equipe();
        String title = switch (issue) {
            case GAGNANT, TEMPS -> equipe != null ? (resultat.egalite() ? "<gold>Égalité !"
                    : "<gold>" + Msg.mini().escapeTags(equipe))
                    : resultat.gagnants().isEmpty() ? (resultat.texte() != null
                    ? "<gold>" + Msg.mini().escapeTags(resultat.texte()) : "<gray>Fin de la partie")
                    : resultat.egalite() ? "<gold>Égalité !" : "<gold>" + Msg.mini().escapeTags(resultat.gagnants().getFirst())
                    + " gagne !";
            case ANNULEE -> "<gray>Partie annulée";
            case ARRETEE -> "<gray>Partie arrêtée";
            case DESERTEE, AUCUNE -> "<gray>Fin de la partie";
        };
        String sub = switch (issue) {
            case GAGNANT -> equipe != null ? "<white>" + Msg.mini().escapeTags(resultat.egalite() ? equipe
                    : Classement.liste(resultat.gagnants()))
                    : resultat.egalite() ? "<white>" + Msg.mini().escapeTags(Classement.liste(resultat.gagnants())) : "";
            case TEMPS -> "<gray>Temps écoulé" + (resultat.gagnants().isEmpty() ? ""
                    : " — " + Msg.mini().escapeTags(resultat.phrase()));
            case ANNULEE -> "<gray>pas assez de joueurs";
            default -> "";
        };
        if (issue == Cycle.Issue.GAGNANT && equipe == null && resultat.gagnants().isEmpty()
                && resultat.texte() != null && resultat.texte().length() > TITRE_COURT) {
            // une phrase longue (« Entraînement terminé ») passerait sous le tableau : en sous-titre
            title = "<gold>Fini !";
            sub = "<white>" + Msg.mini().escapeTags(resultat.texte());
        }
        if (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS) {
            try {
                String[] propre = jeu.titreDeFin(resultat);
                if (propre != null && propre.length == 2) {
                    title = propre[0];
                    sub = propre[1];
                }
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : titre de fin", t);
            }
        }
        for (Player p : joueursDansLArene()) {
            cadre.msg().title(p, title, sub, 5, 60, 20);
            boolean won = resultat.gagnants().contains(p.getName());
            p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 1f);
        }
        String line = switch (issue) {
            case GAGNANT, TEMPS -> "<gold>" + type.nom() + "</gold> <gray>: " + Msg.mini().escapeTags(phrase(resultat));
            case ANNULEE -> "<gold>" + type.nom() + "</gold> <gray>: partie annulée (pas assez de joueurs).";
            case ARRETEE -> "<gold>" + type.nom() + "</gold> <gray>: partie arrêtée.";
            default -> "<gold>" + type.nom() + "</gold> <gray>: fin de la partie.";
        };
        for (Player p : joueursDansLArene()) {
            cadre.msg().send(p, line);
            try {
                String b = jeu.bilan(p);
                if (b != null) {
                    cadre.msg().send(p, b);
                }
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : bilan", t);
            }
        }
        compterFin(issue);
        try {
            cadre.partieFinie(this, resultat);
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Fin de partie " + id, t);
        }
    }

    // ── stats du QG (docs/dev/DISCORD.md § 5.2) : seulement les participants de CETTE partie, jamais en essai ──

    /** Ajoute {@code n} au compteur {@code mj.<jeu>.<quoi>} d'un participant de cette partie. */
    private void compter(UUID id, String quoi, long n) {
        if (participants.containsKey(id) && !"essai".equals(type.id()) && jeuCompte()) {
            fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + type.id() + "." + quoi, n);
        }
    }

    /** Le jeu compte-t-il les stats de cette partie (jamais pour un entraînement) ? Une erreur du jeu : non. */
    private boolean jeuCompte() {
        try {
            return jeu.compteLesStats();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Fin de la partie : une partie jouée pour chaque participant, une victoire pour chaque gagnant. */
    private void compterFin(Cycle.Issue issue) {
        if (issue != Cycle.Issue.GAGNANT && issue != Cycle.Issue.TEMPS) {
            return; // annulée, arrêtée, désertée : pas une vraie partie
        }
        try {
            for (Participant part : participants.values()) {
                compter(part.id(), "parties", 1);
                // les gagnants sont des pseudos : comparés aux participants de cette partie seulement
                if (resultat.gagnants().contains(part.nom())) {
                    compter(part.id(), "victoires", 1);
                }
            }
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.FINE, "Jeu " + type.id() + " : stats", t);
        }
    }

    /** La phrase du résultat, avec sa ponctuation finale (« Entraînement terminé. »). */
    static String phrase(Classement.Resultat r) {
        String s = r.phrase().strip();
        return s.endsWith(".") || s.endsWith("!") || s.endsWith("?") || s.endsWith("…") ? s : s + ".";
    }

    /** Tout le monde revient au salon, l'arène est supprimée. */
    void nettoyer() {
        if (nettoyee) {
            return;
        }
        nettoyee = true;
        try {
            jeu.finir();
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : fin de partie", t);
        }
        try {
            jeu.nettoyer();
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : nettoyage", t);
        }
        for (Player p : joueursDansLArene()) {
            try {
                cadre.auSalon(p);
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Retour au salon de " + p.getName(), t);
            }
        }
        visiteurs.clear();
        absents.clear();
        supprimerArene(0);
        cadre.partieNettoyee(this);
    }

    /**
     * L'arène est supprimée dès qu'elle est vide. Un joueur encore dedans (en plein retour en survie, ou sans coffre :
     * le contrôle des coffres le renvoie en survie) n'est jamais touché : nouvel essai un peu plus tard.
     */
    private void supprimerArene(int essai) {
        boolean occupee = mondes().stream().anyMatch(w -> !w.getPlayers().isEmpty());
        if (occupee && essai < ESSAIS_SUPPRESSION && cadre.plugin().isEnabled()) {
            Bukkit.getScheduler().runTaskLater(cadre.plugin(), () -> supprimerArene(essai + 1), 10L);
            return;
        }
        if (!annexes.isEmpty()) {
            fr.leqg.core.espace.MondesLies.delier(world);
        }
        for (World w : mondes()) {
            try {
                cadre.arenes().supprimer(w, cadre.plugin().isEnabled());
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Arène " + w.getName() + " non supprimée", t);
            }
        }
    }

    /** Arrêt immédiat (admin, arrêt du module) : fin, puis nettoyage tout de suite si {@code maintenant}. */
    public void arreter(boolean maintenant) {
        long now = System.currentTimeMillis();
        if (cycle.etat() != Cycle.Etat.FIN && cycle.etat() != Cycle.Etat.NETTOYAGE) {
            cycle.arreter(now, Cycle.Issue.ARRETEE);
            terminer(null);
        }
        if (maintenant) {
            nettoyer();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Joueurs
    // ════════════════════════════════════════════════════════════

    /**
     * Un joueur en vie prend un coup mortel ou tombe sous la carte (jamais de vraie mort) : le jeu peut s'en occuper
     * (réapparition, au BedWars, tant que le lit de son équipe tient) ; sinon il est éliminé.
     *
     * @param cause « est tombé dans le vide », « a été éliminé »…
     */
    public void mortelle(Player p, String cause, @Nullable Player killer) {
        Participant part = participants.get(p.getUniqueId());
        if (part == null || !part.enVie() || cycle.etat() != Cycle.Etat.EN_COURS || entracte || !dansLArene(p)) {
            return;
        }
        boolean prise = false;
        try {
            prise = jeu.mort(p, cause, killer);
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : mort d'un joueur", t);
        }
        if (!prise) {
            eliminer(p, cause, killer);
        }
    }

    /**
     * Élimine un joueur en vie (jamais de vraie mort : il devient spectateur de la fin de la partie).
     *
     * @param cause « est tombé dans le vide », « a été éliminé »… ; null : le jeu l'a déjà annoncé
     */
    public void eliminer(Player p, @Nullable String cause, @Nullable Player killer) {
        Participant part = participants.get(p.getUniqueId());
        if (part == null || !part.enVie() || cycle.etat() != Cycle.Etat.EN_COURS || entracte || !dansLArene(p)) {
            return;
        }
        part.eliminer(rangs.elimination(tours));
        compter(part.id(), "elimine", 1);
        if (killer != null) {
            Participant k = participants.get(killer.getUniqueId());
            if (k != null) {
                k.ajouterElimination();
                compter(k.id(), "eliminations", 1);
            }
        }
        remettreAZero(p, GameMode.SPECTATOR);
        p.teleport(pointSpectateurs());
        cadre.msg().title(p, "<red>Éliminé !", "<gray>Tu regardes la fin de la partie", 0, 40, 10);
        if (cause != null) {
            String text = "<gray><white>" + Msg.mini().escapeTags(p.getName()) + "</white> " + cause
                    + (killer != null ? " (par <white>" + Msg.mini().escapeTags(killer.getName()) + "</white>)" : "") + "."
                    + (participants.size() > 1 ? " " + compteVivants(vivants()) + "." : ""); // seul : rien à compter
            for (Player x : joueursDansLArene()) {
                cadre.msg().send(x, text);
            }
        }
        try {
            jeu.elimine(part, killer);
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : élimination", t);
        }
    }

    /**
     * Un joueur quitte la partie (abandon : /qg quitter, /survie, déconnexion). L'appelant le remet ailleurs (salon ou
     * survie).
     */
    public void quitter(Player p) {
        UUID id = p.getUniqueId();
        if (visiteurs.remove(id)) {
            return;
        }
        Participant part = participants.get(id);
        if (part == null || part.statut() == Participant.Statut.PARTI) {
            return;
        }
        absents.remove(id);
        abandon(part);
    }

    /**
     * Déconnexion d'un participant : si le jeu lui garde sa place ({@link Jeu#garderPlace}, seulement en vie et
     * pendant le jeu), il devient absent (toujours en vie, jamais touché) ; sinon, c'est un abandon.
     */
    public void deconnexion(Player p) {
        UUID id = p.getUniqueId();
        Participant part = participants.get(id);
        boolean garde = false;
        if (part != null && part.enVie() && cycle.etat() == Cycle.Etat.EN_COURS && !entracte && !nettoyee
                && dansLArene(p)) {
            try {
                garde = jeu.garderPlace(p);
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : place d'un absent", t);
            }
        }
        if (garde) {
            absents.add(id);
            departs.remove(id);
            return;
        }
        quitter(p);
    }

    /** Ce participant est-il absent (déconnecté, sa place gardée) ? */
    public boolean absent(UUID id) {
        return absents.contains(id);
    }

    /** Les absents (déconnectés, leur place gardée). */
    public Set<UUID> absents() {
        return Set.copyOf(absents);
    }

    /** L'absence a trop duré (ou la partie ne peut plus l'attendre) : c'est un abandon. */
    public void finAbsence(UUID id) {
        Participant part = participants.get(id);
        if (!absents.remove(id) || part == null || part.statut() == Participant.Statut.PARTI) {
            return;
        }
        abandon(part);
    }

    /**
     * Un absent revient (de retour aux mini-jeux, au salon, avec son coffre) : remis à sa place dans la partie.
     *
     * @return false s'il ne peut pas revenir (rien n'est touché : il reste au salon)
     */
    public boolean reprendre(Player p) {
        UUID id = p.getUniqueId();
        if (!absents.contains(id) || cycle.etat() != Cycle.Etat.EN_COURS || nettoyee) {
            return false;
        }
        Location l;
        try {
            l = jeu.reprise(id);
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : retour d'un absent", t);
            l = null;
        }
        if (l == null || l.getWorld() == null || !contientMonde(l.getWorld())) {
            return false;
        }
        Location salon = cadre.salon();
        if (ou(p, salon == null ? null : salon.getWorld()) != Presence.Ou.ICI) {
            return false;
        }
        if (!p.teleport(l) || !dansLArene(p)) {
            return false;
        }
        absents.remove(id);
        try {
            jeu.repris(p);
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : retour d'un absent", t);
        }
        dernierAffichage = 0;
        return true;
    }

    /** Le participant part (abandon) : annoncé aux autres s'il était encore en jeu. Il n'est jamais touché. */
    private void abandon(Participant part) {
        boolean wasAlive = part.enVie();
        part.partir(rangs.depart());
        departs.remove(part.id());
        if (wasAlive && cycle.etat() == Cycle.Etat.EN_COURS) {
            compter(part.id(), "abandons", 1);
            String text = null;
            try {
                text = jeu.texteAbandon(part.id(), part.nom(), entracte);
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : texte d'abandon", t);
            }
            if (text == null) {
                text = texteAbandon(part.nom(), entracte, compteVivants(vivants()));
            }
            for (Player x : joueursDansLArene()) {
                if (!x.getUniqueId().equals(part.id())) {
                    cadre.msg().send(x, text);
                }
            }
            try {
                jeu.elimine(part, null);
            } catch (Throwable t) {
                cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : abandon", t);
            }
        }
    }

    /**
     * « Alice abandonne. 2 joueurs en vie. » ; entre deux manches, sans le compte (tout le monde est debout ou
     * spectateur : « 0 joueur en vie » ne voulait rien dire).
     */
    static String texteAbandon(String nom, boolean entreDeuxManches, int vivants) {
        return texteAbandon(nom, entreDeuxManches, Classement.enVie(vivants));
    }

    /** Pareil, avec le compte déjà écrit (« 2 équipes en vie »). */
    static String texteAbandon(String nom, boolean entreDeuxManches, String compte) {
        return "<gray><white>" + Msg.mini().escapeTags(nom) + "</white> abandonne."
                + (entreDeuxManches ? "" : " " + compte + ".");
    }

    /** « 2 joueurs en vie », ou le compte propre au jeu (« 1 équipe en vie »). */
    private String compteVivants(int vivants) {
        try {
            String s = jeu.compteVivants(vivants);
            if (s != null) {
                return s;
            }
        } catch (Throwable t) {
            cadre.plugin().getLogger().log(Level.WARNING, "Jeu " + type.id() + " : compte des vivants", t);
        }
        return Classement.enVie(vivants);
    }

    /** Un joueur du salon vient regarder (spectateur dans l'arène). */
    public boolean regarder(Player p) {
        if (!type.regles().spectateurs() || cycle.etat() == Cycle.Etat.NETTOYAGE || nettoyee) {
            return false;
        }
        Location salon = cadre.salon();
        if (ou(p, salon == null ? null : salon.getWorld()) != Presence.Ou.ICI) {
            return false; // seulement depuis le salon, avec son coffre
        }
        if (!p.teleport(pointSpectateurs()) || !dansLArene(p)) {
            return false;
        }
        visiteurs.add(p.getUniqueId());
        remettreAZero(p, GameMode.SPECTATOR);
        return true;
    }

    public Location pointSpectateurs() {
        PlanArene.Point s = plan.spectateurs();
        return new Location(world, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
    }

    /** Où réapparaît un joueur de cette partie mort quand même (/kill) : au point des spectateurs. */
    public Location reapparition() {
        return pointSpectateurs();
    }

    /**
     * Tous les joueurs dans l'arène (en jeu, éliminés, ou venus regarder), sauf ceux que la partie ne doit pas toucher
     * (en plein retour en survie, sans coffre…).
     */
    public List<Player> joueursDansLArene() {
        List<Player> out = new ArrayList<>();
        for (World w : mondes()) {
            for (Player p : w.getPlayers()) {
                if (dansLArene(p)) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    public int vivants() {
        int n = 0;
        for (Participant p : participants.values()) {
            if (p.enVie()) {
                n++;
            }
        }
        return n;
    }

    /** Joueurs pas encore partis (en vie ou éliminés). */
    public int presents() {
        int n = 0;
        for (Participant p : participants.values()) {
            if (p.statut() != Participant.Statut.PARTI) {
                n++;
            }
        }
        return n;
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage
    // ════════════════════════════════════════════════════════════

    private void afficher(long now) {
        Component titreJeu = Msg.mm("<gradient:#8ec5fc:#e0c3fc><bold>" + type.nom() + "</bold></gradient>");
        for (Player p : joueursDansLArene()) {
            Component title = titreJeu;
            try {
                String t = cycle.etat() == Cycle.Etat.EN_COURS ? jeu.titreTableau(p) : null;
                if (t != null) {
                    title = Msg.mm(t);
                }
            } catch (Throwable t) {
                // le titre du cadre
            }
            List<Component> lines = new ArrayList<>();
            lines.add(Component.empty());
            switch (cycle.etat()) {
                case PREPARATION -> lines.add(Msg.mm("<gray>Préparation de l'arène…"));
                case ATTENTE -> lines.add(Msg.mm("<yellow>Départ dans <white><s> s", Msg.p("s", cycle.secondesRestantes(now))));
                case EN_COURS -> {
                    String custom = null;
                    try {
                        custom = jeu.ligneTemps(now);
                    } catch (Throwable t) {
                        // la ligne du cadre à la place
                    }
                    if (custom != null) {
                        lines.add(Msg.mm(custom));
                    } else {
                        long left = cycle.secondesRestantes(now);
                        lines.add(Msg.mm("<#8ec5fc>Temps :</#8ec5fc> <white><t>", Msg.p("t",
                                minutes(left >= 0 ? left : cycle.tempsDeJeu(now) / 1000))));
                    }
                }
                case FIN, NETTOYAGE -> lines.add(Msg.mm("<gold>Partie terminée"));
            }
            String joueurs;
            try {
                joueurs = jeu.ligneVivants(vivants());
            } catch (Throwable t) {
                joueurs = null;
            }
            if (joueurs != null) {
                lines.add(Msg.mm(joueurs));
            }
            try {
                for (String l : jeu.lignes(p)) {
                    lines.add(Msg.mm(l));
                }
            } catch (Throwable t) {
                // le tableau ne doit jamais casser la partie
            }
            Participant part = participants.get(p.getUniqueId());
            boolean quitter;
            try {
                quitter = cycle.etat() != Cycle.Etat.EN_COURS || jeu.ligneQuitter(p);
            } catch (Throwable t) {
                quitter = true;
            }
            if (quitter) {
                lines.add(Component.empty());
                // la commande en blanc : lisible même sur un ciel clair
                lines.add(Msg.mm(part != null && part.enVie() ? "<white>/qg quitter</white> <gray>: abandonner"
                        : "<white>/qg quitter</white> <gray>: retour au salon"));
            }
            cadre.tableau().afficher(p, title, lines);
        }
    }

    /** « 1:05 ». */
    static String minutes(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    // ════════════════════════════════════════════════════════════
    //  Accès
    // ════════════════════════════════════════════════════════════

    public String id() {
        return id;
    }

    public Cadre cadre() {
        return cadre;
    }

    /** Minimum de joueurs de cette partie (celui du jeu, ou moins si un admin l'a lancée avec moins de joueurs). */
    public int minimum() {
        return minimum;
    }

    public TypeDeJeu type() {
        return type;
    }

    public World world() {
        return world;
    }

    public long graine() {
        return graine;
    }

    public PlanArene plan() {
        return plan;
    }

    /**
     * Le jeu change son plan (les places des joueurs) dans {@link Jeu#preparer}, avant que les joueurs entrent : par
     * exemple, le Manhunt redonne le rôle d'un coureur parti pendant la préparation. Refusé une fois entrés.
     */
    public void changerPlan(PlanArene nouveau) {
        if (cycle.etat() == Cycle.Etat.PREPARATION && departs.isEmpty()) {
            plan = nouveau;
        }
    }

    /** Comment la partie s'est finie (gagnant, temps, arrêtée…), une fois finie. */
    public Cycle.Issue issue() {
        return cycle.issue();
    }

    public Cycle.Etat etat() {
        return cycle.etat();
    }

    /** Pendant le compte à rebours dans l'arène : les secondes avant le départ (0 sinon). */
    public long secondesAvantDepart(long now) {
        return cycle.etat() == Cycle.Etat.ATTENTE ? cycle.secondesRestantes(now) : 0;
    }

    public Jeu jeu() {
        return jeu;
    }

    public Collection<Participant> participants() {
        return participants.values();
    }

    public @Nullable Participant participant(UUID id) {
        return participants.get(id);
    }

    public boolean contient(UUID id) {
        return participants.containsKey(id) || visiteurs.contains(id);
    }

    /** En jeu, éliminé ou venu regarder : il fait encore partie de la partie (pas s'il l'a quittée). */
    @Override
    public boolean actif(UUID id) {
        return Presence.actif(participants.get(id), visiteurs.contains(id));
    }

    public boolean visiteur(UUID id) {
        return visiteurs.contains(id);
    }

    public @Nullable Classement.Resultat resultat() {
        return resultat;
    }

    @Override
    public boolean nettoyee() {
        return nettoyee;
    }

    /** « essai_3 : en cours, 2 joueurs en vie sur 3, 1 spectateur ». */
    public String resume() {
        return id + " (" + type.nom() + ") : " + switch (cycle.etat()) {
            case PREPARATION -> "préparation";
            case ATTENTE -> "départ imminent";
            case EN_COURS -> "en cours";
            case FIN -> "terminée";
            case NETTOYAGE -> "nettoyage";
        } + ", " + Classement.enVie(vivants()) + " sur " + participants.size()
                + (visiteurs.isEmpty() ? "" : ", " + TextUtil.count(visiteurs.size(), "spectateur", "spectateurs"));
    }
}
