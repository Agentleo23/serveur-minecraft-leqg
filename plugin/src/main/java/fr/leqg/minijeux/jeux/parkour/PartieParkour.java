package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.stats.Compteurs;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Parkour et Dropper (thread principal). Tout le monde court en même temps, sans se toucher ni se gêner
 * (pas de collision, les autres sont transparents ou cachés, au choix de chacun). Le chrono de chacun part au départ et
 * compte au centième (en ticks du serveur : un serveur qui rame ne vole de temps à personne).
 * <ul>
 *     <li><b>Parkour</b> : on passe les points de sauvegarde dans l'ordre ; en tombant (sous le seuil de sa section, ou
 *     posé loin du parcours), on revient au dernier ; « Retour au point » et « Recommencer » dans la main.</li>
 *     <li><b>Dropper</b> : on se laisse tomber dans chaque puits jusqu'à l'eau ; toucher quoi que ce soit d'autre (ou
 *     sortir du puits) et l'on recommence ce niveau, sans mort ni dégâts.</li>
 * </ul>
 * La partie finit quand tout le monde est arrivé, ou un peu après le premier arrivé, ou au temps limite ; seul, dès
 * l'arrivée (contre ses records).
 */
final class PartieParkour extends Jeu {

    private static final String EQUIPE = "leqg_parkour";
    /** Entre deux clics sur un objet. */
    private static final long ANTI_SPAM_MS = 500;
    /** Le relevé des retours : pas plus d'un message par seconde. */
    private static final long REVANCHE_TICKS = 60L;
    /** Le dropper : marge autour du joueur pour dire qu'il touche quelque chose. */
    private static final double TOUCHE = 0.05;
    /** Seul : l'écran de fin dure 4 s. */
    private static final long FIN_SOLO_MS = 4_000;

    private final ReglagesParkour reglages;
    private final Carte carte;
    private final Mode mode;
    private final long limiteMs;

    /** Le chrono : ticks du jeu depuis le départ. */
    private long ticks;
    private long ticksDepart = -1;
    private long debutMs;
    private @Nullable BukkitTask tache;
    private int ticksAttente;
    private boolean finAnnoncee;
    private boolean compte;
    private @Nullable Boolean soloAuDepart;
    private int arrives;
    private long premierArriveMs = -1;
    private @Nullable Classement.Resultat resultat;

    /** Le record du QG sur cette carte au départ (et battu pendant la partie). */
    private @Nullable Records.Record recordQg;
    private @Nullable String recordQgNom;

    private final Map<UUID, Coureur> coureurs = new HashMap<>();
    private final Map<UUID, BossBar> barres = new HashMap<>();
    private final Set<UUID> heureVue = new HashSet<>();
    private final Set<UUID> equipeVue = new HashSet<>();
    /** Qui cache qui (chacun choisit pour lui). */
    private final Map<UUID, Set<UUID>> caches = new HashMap<>();
    private final Set<UUID> veutCacher = new HashSet<>();
    /** Ceux qui ont déjà reçu leurs objets pendant le compte à rebours. */
    private final Set<UUID> habillesAuDepart = new HashSet<>();

    /** Où en est un joueur. */
    private static final class Coureur {
        final UUID id;
        final String nom;
        /** Parkour : le dernier point atteint (0 = départ) ; Dropper : le niveau en cours (0 = le premier). */
        int etape;
        /** Quand il l'a atteint (ms de chrono depuis le départ commun). */
        long atteint;
        /** Le départ de son chrono (en ticks du jeu) : celui de tous, ou celui de son « Recommencer ». */
        long depart;
        /** Son temps (ms), ou -1 s'il n'est pas arrivé. */
        long temps = -1;
        int ordre;
        int chutes;
        /** Points de sauvegarde passés, ou niveaux réussis (le meilleur de la partie, même après « Recommencer »). */
        int points;
        long dernierClic;
        @Nullable Long recordPerso;
        boolean recordPersoBattu;
        boolean recordQgBattu;

        Coureur(UUID id, String nom) {
            this.id = id;
            this.nom = nom;
        }

        boolean arrive() {
            return temps >= 0;
        }
    }

    PartieParkour(Partie partie, ReglagesParkour reglages, Carte carte) {
        super(partie);
        this.reglages = reglages;
        this.carte = carte;
        this.mode = carte.carte().mode();
        this.limiteMs = reglages.tempsLimite(mode) * 1000L;
    }

    @Override
    public String sousTitreDepart() {
        return mode.nom() + " · " + carte.carte().nom();
    }

    @Override
    public long dureeFinMs(long parDefaut) {
        // seul : on ne reste pas longtemps à regarder son temps, la revanche arrive vite
        return solo() ? Math.min(parDefaut, FIN_SOLO_MS) : parDefaut;
    }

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
            partie.cadre().plugin().getLogger().warning("[minijeux] Parkour : " + TextUtil.count(g.invalides().size(),
                    "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : " + String.join(", ",
                    g.invalides()));
        }
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(carte.heure());
        }
        tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
    }

    @Override
    public void demarrer() {
        soloAuDepart = partie.presents() <= 1;
        ticksDepart = ticks;
        debutMs = System.currentTimeMillis();
        lireLesRecords();
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part == null || !part.enVie()) {
                continue;
            }
            Coureur c = coureur(p);
            c.depart = ticks;
            habiller(p, c);
            if (carte instanceof Chute ch) {
                // après « C'est parti ! » : le premier puits et l'astuce
                UUID id = p.getUniqueId();
                Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> {
                    Player q = Bukkit.getPlayer(id);
                    if (q != null && !partie.nettoyee() && partie.dansLArene(q) && !c.arrive() && c.etape == 0) {
                        titreNiveau(q, 0, ch);
                    }
                }, 25L);
            }
            if (reglages.caches()) {
                veutCacher.add(p.getUniqueId());
            }
        }
        if (tache == null) {
            tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
        }
        String nomCarte = "<aqua>" + carte.carte().nom() + "</aqua>";
        String temps = Chrono.court(limiteMs / 1000);
        String consigne = mode == Mode.PARKOUR
                ? "Saute d'appui en appui jusqu'à l'arrivée. En tombant, tu repars de ton dernier point."
                : "Laisse-toi tomber jusqu'à l'eau du fond, sans rien toucher. " + carte.etapes() + " puits à la suite.";
        annoncer("<gold>" + mode.nom() + "</gold> <gray>: " + nomCarte + ". " + consigne
                + (solo() ? " Seul : bats ton record !" : " Le premier arrivé gagne. Temps limite : <white>" + temps
                + "</white>."));
        Records.Record r = recordQg;
        if (r != null) {
            annoncer("<gray>Record du QG : <gold>" + Chrono.texte(r.temps()) + "</gold> par <white>"
                    + Msg.mini().escapeTags(recordQgNom == null ? "?" : recordQgNom) + "</white>.");
        }
    }

    /** Les records de la carte : celui de chacun, et celui du QG (le meilleur de tous). */
    private void lireLesRecords() {
        String cle = Records.cle(carte.carte());
        try {
            Compteurs c = Compteurs.actuel();
            if (c == null) {
                return;
            }
            Map<UUID, Long> tous = new HashMap<>();
            for (UUID id : c.joueurs()) {
                Long t = c.valeurs(id).get(cle);
                if (t != null && t > 0) {
                    tous.put(id, t);
                }
            }
            recordQg = Records.meilleur(tous);
            if (recordQg != null) {
                String nom = c.pseudoDe(recordQg.qui());
                if (nom == null) {
                    nom = Bukkit.getOfflinePlayer(recordQg.qui()).getName();
                }
                recordQgNom = nom;
            }
            for (Participant part : partie.participants()) {
                coureur(part.id(), part.nom()).recordPerso = tous.get(part.id());
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Parkour : records", t);
        }
    }

    private Coureur coureur(Player p) {
        return coureur(p.getUniqueId(), p.getName());
    }

    private Coureur coureur(UUID id, String nom) {
        return coureurs.computeIfAbsent(id, k -> new Coureur(id, nom));
    }

    /** Les objets du jeu, l'effet « transparent », pas de collision. */
    private void habiller(Player p, Coureur c) {
        p.getInventory().clear();
        if (!c.arrive()) {
            p.getInventory().setItem(3, objet(Material.LIME_DYE, mode == Mode.PARKOUR ? "<green>Retour au point"
                    : "<green>Recommencer le niveau", mode == Mode.PARKOUR
                    ? "<gray>Reviens à ton dernier point de sauvegarde." : "<gray>Remonte en haut de ce puits."));
            p.getInventory().setItem(5, objet(Material.RED_DYE, "<red>Recommencer", mode == Mode.PARKOUR
                    ? "<gray>Repars du départ : ton chrono repart à zéro."
                    : "<gray>Repars du premier puits : ton chrono repart à zéro."));
        }
        p.getInventory().setItem(8, objetVue(p.getUniqueId()));
        p.getInventory().setHeldItemSlot(0);
        p.setCollidable(false);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false,
                false, false));
    }

    private ItemStack objetVue(UUID id) {
        return veutCacher.contains(id)
                ? objet(Material.GRAY_DYE, "<white>Montrer les autres", "<gray>Les autres joueurs sont cachés.")
                : objet(Material.LIGHT_GRAY_DYE, "<white>Cacher les autres", "<gray>Les autres joueurs sont transparents.");
    }

    private static ItemStack objet(Material m, String nom, String aide) {
        ItemStack it = ItemStack.of(m);
        it.editMeta(meta -> {
            meta.displayName(Msg.mm("<!i>" + nom + " <dark_gray>(clic droit)"));
            meta.lore(List.of(Msg.mm("<!i>" + aide)));
        });
        return it;
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick : points, chutes, eau, touches
    // ════════════════════════════════════════════════════════════

    private void chaqueTick() {
        if (partie.nettoyee()) {
            return;
        }
        ticks++;
        if (partie.etat() == Cycle.Etat.ATTENTE) {
            if (ticksAttente++ % 10 == 0) {
                afficherAttente();
            }
            return;
        }
        if (partie.etat() != Cycle.Etat.EN_COURS) {
            if (partie.etat() == Cycle.Etat.FIN && !finAnnoncee) {
                finAnnoncee = true;
                annoncerRecap();
            }
            seulementDansLArene();
            return;
        }
        if (ticksDepart < 0 || resultat != null) {
            return;
        }
        try {
            for (Player p : partie.joueursDansLArene()) {
                Participant part = partie.participant(p.getUniqueId());
                if (part == null || !part.enVie() || p.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
                Coureur c = coureur(p);
                if (mode == Mode.PARKOUR) {
                    suivreParkour(p, c, (Parcours) carte);
                } else {
                    suivreDropper(p, c, (Chute) carte);
                }
            }
            if (ticks % 2 == 0) {
                afficherBarres();
            }
        } catch (RuntimeException e) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "Parkour : erreur pendant la partie", e);
        }
    }

    private long chrono(Coureur c) {
        return Math.max(0, (ticks - c.depart) * 50L);
    }

    private long ecoule() {
        return Math.max(0, (ticks - ticksDepart) * 50L);
    }

    private void suivreParkour(Player p, Coureur c, Parcours pc) {
        if (ticks % 8 == 0 && !c.arrive()) {
            prochainPoint(p, c, pc);
        }
        Location l = p.getLocation();
        double x = l.getX();
        double y = l.getY();
        double z = l.getZ();
        if (!c.arrive()) {
            int sous = pc.pointSous(x, y, z);
            if (sous == c.etape + 1 && p.isOnGround()) {
                c.etape = sous;
                c.atteint = ecoule();
                c.points = Math.max(c.points, sous);
                if (sous >= pc.etapes()) {
                    arriver(p, c);
                    return;
                }
                partie.cadre().msg().title(p, "", "<green>✔ Point " + sous + "/" + (pc.etapes() - 1)
                        + " <gray>· <white>" + Chrono.texte(chrono(c)), 0, 25, 8);
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
                p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, 1, 0), 12, 0.4, 0.5, 0.4);
                return;
            }
        }
        if (pc.perdu(c.etape, x, y, z)) {
            if (!c.arrive()) {
                c.chutes++;
            }
            retour(p, c);
        }
    }

    /** Une petite colonne d'étincelles au-dessus du prochain point (lui seul la voit). */
    private void prochainPoint(Player p, Coureur c, Parcours pc) {
        int k = c.etape + 1;
        if (k >= pc.points().size()) {
            return;
        }
        Plateforme a = pc.appuis().get(pc.points().get(k));
        double x = a.milieuX();
        double z = a.milieuZ();
        double y = a.dessus() + 2.2;
        if (p.getLocation().distanceSquared(new Location(p.getWorld(), x, y, z)) > 64 * 64) {
            return;
        }
        p.spawnParticle(Particle.END_ROD, x, y, z, 3, 0.15, 0.6, 0.15, 0.005);
    }

    /** Le joueur revient à son dernier point (au Dropper : en haut de son puits). */
    private void retour(Player p, Coureur c) {
        Location at = lieu(retourDe(c));
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        p.teleport(at);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        // tombé dans la lave du Volcan (ou sur un feu de camp) : les dégâts sont annulés, pas les flammes à l'écran
        p.setFireTicks(0);
        p.playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.4f, 1.6f);
    }

    private PlanArene.Point retourDe(Coureur c) {
        if (carte instanceof Parcours pc) {
            return pc.retours().get(Math.max(0, Math.min(c.etape, pc.etapes())));
        }
        Chute ch = (Chute) carte;
        return ch.niveaux().get(Math.max(0, Math.min(c.etape, ch.niveaux().size() - 1))).depart();
    }

    private Location lieu(PlanArene.Point pt) {
        return new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
    }

    private void suivreDropper(Player p, Coureur c, Chute ch) {
        int i = Math.max(0, Math.min(c.etape, ch.niveaux().size() - 1));
        Niveau n = ch.niveaux().get(i);
        Location l = p.getLocation();
        double x = l.getX();
        double y = l.getY();
        double z = l.getZ();
        if (n.tombe(y) && n.dansLEau(x, y, z)) {
            if (c.arrive()) {
                retour(p, c);
                return;
            }
            p.getWorld().spawnParticle(Particle.SPLASH, l, 30, 0.5, 0.2, 0.5);
            c.etape = i + 1;
            c.atteint = ecoule();
            c.points = Math.max(c.points, c.etape);
            if (c.etape >= ch.niveaux().size()) {
                c.etape = ch.niveaux().size() - 1;
                arriver(p, c);
                return;
            }
            Niveau suivant = ch.niveaux().get(c.etape);
            p.setVelocity(new Vector());
            p.setFallDistance(0);
            p.teleport(lieu(suivant.depart()));
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_SPLASH, 0.6f, 1.2f);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
            titreNiveau(p, c.etape, ch);
            return;
        }
        boolean touche = n.tombe(y) && touche(p);
        if (touche || n.horsDuPuits(x, y, z)) {
            if (!c.arrive()) {
                c.chutes++;
                partie.cadre().msg().actionBar(p, 1_500, touche ? "<red>Touché ! On recommence ce puits."
                        : "<red>Sorti du puits ! On recommence.");
                p.playSound(l, Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
            }
            retour(p, c);
        }
    }

    /** Le titre d'un puits : son numéro, son nom, et l'astuce (le chrono est dans la barre). */
    private void titreNiveau(Player p, int i, Chute ch) {
        Niveau n = ch.niveaux().get(Math.max(0, Math.min(i, ch.niveaux().size() - 1)));
        partie.cadre().msg().title(p, "<aqua>Niveau " + (i + 1) + "/" + ch.niveaux().size(), "<white>" + n.nom()
                + " <gray>· Regarde en bas avant de sauter", 0, 45, 10);
    }

    /** Le joueur touche-t-il un bloc (ou s'y pose-t-il) ? L'eau ne compte pas : elle n'a pas de collision. */
    private boolean touche(Player p) {
        BoundingBox b = p.getBoundingBox().clone().expand(TOUCHE, TOUCHE, TOUCHE, TOUCHE, 0, TOUCHE);
        return p.isOnGround() || p.getWorld().hasCollisionsIn(b);
    }

    private void arriver(Player p, Coureur c) {
        c.temps = chrono(c);
        c.ordre = ++arrives;
        if (premierArriveMs < 0) {
            premierArriveMs = System.currentTimeMillis();
        }
        String t = Chrono.texte(c.temps);
        boolean perso = Records.bat(c.temps, c.recordPerso);
        Records.Record r = recordQg;
        boolean qg = Records.bat(c.temps, r == null ? null : r.temps());
        Long ancien = c.recordPerso;
        if (perso) {
            c.recordPersoBattu = ancien != null;
            c.recordPerso = c.temps;
        }
        if (qg) {
            c.recordQgBattu = true;
            recordQg = new Records.Record(c.id, c.temps);
            recordQgNom = c.nom;
        }
        // le record de chacun est gardé tout de suite (aussi seul : on joue contre ses records)
        try {
            Compteurs.min(c.id, Records.cle(carte.carte()), c.temps);
        } catch (Throwable e) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Parkour : record", e);
        }
        if (mode == Mode.DROPPER) {
            p.setVelocity(new Vector());
            p.setFallDistance(0);
            p.teleport(lieu(retourDe(c)));
        }
        // plus rien à faire : les objets de course s'en vont (la vue des autres reste)
        habiller(p, c);
        // le temps en grand (« 1er · 1:42.35 »), le reste en dessous
        String record = qg ? "<gold>Record du QG !" : perso ? (ancien == null && solo() ? "<green>Ton premier temps ici"
                : "<green>Record perso !") : "<white>Arrivé !";
        partie.cadre().msg().title(p, "<gold>" + (solo() ? "" : Chrono.rang(c.ordre) + " · ") + t, record, 5, 70, 15);
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1f);
        salves(p.getUniqueId(), qg || c.ordre == 1);
        String ecart = perso && ancien != null ? " (" + Chrono.ecart(c.temps - ancien) + ")" : "";
        String fin = "";
        if (!solo() && c.ordre == 1 && reglages.finApresPremier() > 0 && !tousArrives()) {
            fin = " <yellow>" + plusQue(reglages.finApresPremier()) + " pour arriver !";
        }
        // une seule ligne pour soi, une seule pour les autres
        String pourSoi;
        if (solo()) {
            pourSoi = "<gold>Arrivé en " + t + " !" + (qg ? " <yellow>Nouveau record du QG !" : perso
                    ? (ancien == null ? " <green>Ton premier temps ici." : " <green>Nouveau record perso !" + ecart)
                    : c.recordPerso != null ? " <gray>Ton record : " + Chrono.texte(c.recordPerso) + "." : "");
        } else {
            pourSoi = "<gold>Tu arrives " + Chrono.rang(c.ordre) + " en " + t + (c.ordre == 1
                    ? " : tu gagnes la course !" : ".") + (qg ? " <yellow>Nouveau record du QG !" : perso && ancien != null
                    ? " <green>Nouveau record perso !" + ecart : "");
        }
        partie.cadre().msg().send(p, pourSoi);
        if (solo()) {
            return;
        }
        String nom = "<white>" + Msg.mini().escapeTags(c.nom) + "</white>";
        String pourLesAutres = nom + " <gray>est arrivé <gold>" + Chrono.rang(c.ordre) + "</gold> en <white>" + t
                + "</white>" + (c.ordre == 1 ? " et gagne la course !" : ".")
                + (qg ? " <yellow>Nouveau record du QG !" : "") + fin;
        for (Player q : partie.joueursDansLArene()) {
            if (!q.getUniqueId().equals(c.id)) {
                partie.cadre().msg().send(q, pourLesAutres);
            }
        }
    }

    /** « Plus que 60 secondes », « Plus qu'une seconde ». */
    static String plusQue(int secondes) {
        return secondes == 1 ? "Plus qu'une seconde" : "Plus que " + TextUtil.count(secondes, "seconde", "secondes");
    }

    /** Trois salves de feux d'artifice au-dessus de l'arrivant (elles le suivent s'il bouge). */
    private void salves(UUID id, boolean fete) {
        for (int k = 0; k < 3; k++) {
            int salve = k;
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> {
                Player q = Bukkit.getPlayer(id);
                if (q != null && !partie.nettoyee() && partie.dansLArene(q)) {
                    // devant lui, un peu à gauche, au milieu, puis à droite : jamais au ras de sa caméra
                    Location l = q.getLocation();
                    org.bukkit.util.Vector av = l.getDirection().setY(0);
                    if (av.lengthSquared() < 1e-4) {
                        av = new org.bukkit.util.Vector(0, 0, 1);
                    }
                    av.normalize();
                    org.bukkit.util.Vector cote = new org.bukkit.util.Vector(-av.getZ(), 0, av.getX());
                    feuDArtifice(l.clone().add(av.multiply(3)).add(cote.multiply((salve - 1) * 2.5)),
                            fete || salve == 2);
                }
            }, k * 12L);
        }
    }

    private void feuDArtifice(Location at, boolean fete) {
        try {
            at.getWorld().spawn(at.clone().add(0, 1, 0), Firework.class, fw -> {
                FireworkMeta meta = fw.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder()
                        .with(fete ? FireworkEffect.Type.STAR : FireworkEffect.Type.BALL)
                        .withColor(Color.fromRGB(0xffc81e), Color.fromRGB(0x7fd6ff))
                        .withFade(Color.WHITE).trail(fete).build());
                meta.setPower(1);
                fw.setFireworkMeta(meta);
                fw.setPersistent(false);
            });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Parkour : feu d'artifice", t);
        }
    }

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        // jamais éliminé : on revient à son dernier point (ou en haut de son puits)
        Coureur c = coureur(p);
        if (!c.arrive()) {
            c.chutes++;
        }
        retour(p, c);
        return true;
    }

    // ════════════════════════════════════════════════════════════
    //  Les objets
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        if (e instanceof InventoryClickEvent ic) {
            ic.setCancelled(true);
            return;
        }
        if (!(e instanceof PlayerInteractEvent pi)) {
            return;
        }
        if (pi.getAction() == Action.PHYSICAL) {
            return; // les plaques des points : rien à faire
        }
        ItemStack it = pi.getItem();
        if (it == null) {
            return;
        }
        Material m = it.getType();
        if (m != Material.LIME_DYE && m != Material.RED_DYE && m != Material.GRAY_DYE
                && m != Material.LIGHT_GRAY_DYE) {
            return;
        }
        ((Cancellable) pi).setCancelled(true);
        if (pi.getAction() != Action.RIGHT_CLICK_AIR && pi.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Coureur c = coureur(p);
        long now = System.currentTimeMillis();
        if (now - c.dernierClic < ANTI_SPAM_MS) {
            return;
        }
        c.dernierClic = now;
        switch (m) {
            case LIME_DYE -> {
                if (c.arrive() || ticksDepart < 0) {
                    return;
                }
                retour(p, c);
                partie.cadre().msg().actionBar(p, 1_200, mode == Mode.PARKOUR ? "<green>Retour au point "
                        + c.etape : "<green>On recommence ce puits");
            }
            case RED_DYE -> {
                if (c.arrive() || ticksDepart < 0) {
                    return;
                }
                c.etape = 0;
                c.atteint = 0;
                c.depart = ticks;
                retour(p, c);
                partie.cadre().msg().title(p, "", "<red>On recommence ! <gray>Chrono à zéro", 0, 25, 8);
            }
            default -> {
                UUID id = p.getUniqueId();
                if (!veutCacher.remove(id)) {
                    veutCacher.add(id);
                }
                p.getInventory().setItem(8, objetVue(id));
                appliquerVue();
                partie.cadre().msg().actionBar(p, 1_200, veutCacher.contains(id) ? "<gray>Les autres sont cachés"
                        : "<gray>Les autres sont transparents");
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les autres : transparents (équipe) ou cachés, jamais de collision
    // ════════════════════════════════════════════════════════════

    private void appliquerVue() {
        List<Player> la = new ArrayList<>();
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part != null && part.enVie()) {
                la.add(p);
            }
        }
        for (Player v : la) {
            equipe(v);
            Set<UUID> h = caches.computeIfAbsent(v.getUniqueId(), k -> new HashSet<>());
            boolean cacher = veutCacher.contains(v.getUniqueId());
            for (Player o : la) {
                if (o == v) {
                    continue;
                }
                if (cacher) {
                    // vérifié à chaque fois (pas seulement la première) : un autre module qui remontre tout le monde
                    // (le Loup-Garou, à chaque connexion au serveur) ne défait pas le choix du joueur plus d'une seconde
                    h.add(o.getUniqueId());
                    if (v.canSee(o)) {
                        v.hidePlayer(partie.cadre().plugin(), o);
                    }
                } else if (h.remove(o.getUniqueId())) {
                    v.showPlayer(partie.cadre().plugin(), o);
                }
            }
        }
    }

    /** L'équipe sur le tableau de ce joueur : on traverse les autres, et on les voit transparents. */
    private void equipe(Player viewer) {
        Scoreboard sb = partie.cadre().tableau().scoreboard(viewer.getUniqueId());
        if (sb == null) {
            return;
        }
        Team t = sb.getTeam(EQUIPE);
        if (t == null) {
            t = sb.registerNewTeam(EQUIPE);
            t.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            t.setCanSeeFriendlyInvisibles(true);
        }
        for (Participant part : partie.participants()) {
            if (part.statut() != Participant.Statut.PARTI && !t.hasEntry(part.nom())) {
                t.addEntry(part.nom());
            }
        }
        equipeVue.add(viewer.getUniqueId());
    }

    private void retirerEquipe(UUID id) {
        equipeVue.remove(id);
        try {
            Scoreboard sb = partie.cadre().tableau().scoreboard(id);
            Team t = sb == null ? null : sb.getTeam(EQUIPE);
            if (t != null) {
                t.unregister();
            }
        } catch (RuntimeException e) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Parkour : équipe", e);
        }
    }

    /** Ce joueur ne cache plus personne, et personne ne le cache plus. */
    private void toutMontrer(UUID id) {
        Player p = Bukkit.getPlayer(id);
        Set<UUID> h = caches.remove(id);
        if (p != null && h != null) {
            for (UUID o : h) {
                Player op = Bukkit.getPlayer(o);
                if (op != null) {
                    p.showPlayer(partie.cadre().plugin(), op);
                }
            }
        }
        for (Map.Entry<UUID, Set<UUID>> e : caches.entrySet()) {
            if (e.getValue().remove(id) && p != null) {
                Player v = Bukkit.getPlayer(e.getKey());
                if (v != null) {
                    v.showPlayer(partie.cadre().plugin(), p);
                }
            }
        }
    }

    /** Ce que le jeu a mis sur un joueur (seulement s'il est encore dans l'arène : sinon, son coffre s'en charge). */
    private void deshabiller(Player p) {
        if (partie.dansLArene(p)) {
            p.removePotionEffect(PotionEffectType.INVISIBILITY);
            p.setCollidable(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Fin
    // ════════════════════════════════════════════════════════════

    private List<Course.Coureur> course() {
        List<Course.Coureur> l = new ArrayList<>();
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            Coureur c = coureur(part.id(), part.nom());
            l.add(new Course.Coureur(c.nom, c.temps, c.etape + (mode == Mode.DROPPER && c.arrive() ? 1 : 0),
                    c.atteint, c.ordre));
        }
        return Course.classer(l);
    }

    private boolean tousArrives() {
        return Course.tousArrives(course());
    }

    @Override
    public void tick(long now) {
        if (ticksDepart >= 0 && now - dernierAffichageVue >= 1000) {
            dernierAffichageVue = now;
            appliquerVue();
            for (Player p : partie.joueursDansLArene()) {
                Participant part = partie.participant(p.getUniqueId());
                if (part != null && part.enVie() && !p.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION,
                            0, false, false, false));
                }
            }
        }
        if (ticksDepart >= 0 && resultat == null && !solo() && premierArriveMs > 0 && reglages.finApresPremier() > 0) {
            long reste = finCourse() - now;
            long s = (reste + 999) / 1000;
            if (s > 0 && s <= 10 && s != dernierCompte) {
                dernierCompte = s;
                for (Player p : partie.joueursDansLArene()) {
                    Coureur c = coureurs.get(p.getUniqueId());
                    if (c != null && !c.arrive()) {
                        partie.cadre().msg().title(p, "", "<red>" + s, 0, 22, 0);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.4f);
                    }
                }
            }
        }
    }

    private long dernierAffichageVue;
    private long dernierCompte = -1;

    /** Quand la course s'arrête (temps limite, ou peu après le premier arrivé). */
    private long finCourse() {
        long fin = debutMs + limiteMs;
        if (premierArriveMs > 0 && reglages.finApresPremier() > 0 && !solo()) {
            fin = Math.min(fin, premierArriveMs + reglages.finApresPremier() * 1000L);
        }
        return fin;
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (resultat != null) {
            return resultat;
        }
        if (partie.presents() == 0 || ticksDepart < 0) {
            return null;
        }
        boolean tous = tousArrives();
        if (tous || System.currentTimeMillis() >= finCourse()) {
            resultat = resultat();
            compte = true;
            return resultat;
        }
        return null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        if (resultat == null) {
            resultat = resultat();
        }
        compte = true;
        return resultat;
    }

    private Classement.Resultat resultat() {
        List<Course.Coureur> l = course();
        if (solo()) {
            Course.Coureur c = l.isEmpty() ? null : l.getFirst();
            if (c != null && c.arrive()) {
                return Classement.Resultat.sansGagnant(c.nom() + " est arrivé en " + Chrono.texte(c.temps()) + ".");
            }
            return Classement.Resultat.sansGagnant("Temps écoulé : arrêté " + etapeTexte(c == null ? 0 : c.etape())
                    + ".");
        }
        Course.Coureur v = Course.vainqueur(l);
        if (v == null) {
            return Classement.Resultat.sansGagnant("Personne n'est arrivé au bout.");
        }
        return new Classement.Resultat(List.of(v.nom()), false);
    }

    private String etapeTexte(int etape) {
        if (carte instanceof Parcours pc) {
            return etape <= 0 ? "avant le premier point" : "au point " + Math.min(etape, pc.etapes() - 1) + " sur "
                    + (pc.etapes() - 1);
        }
        return "au niveau " + Math.min(etape + 1, carte.etapes()) + " sur " + carte.etapes();
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        if (solo()) {
            Coureur c = seulCoureur();
            if (c != null && c.arrive()) {
                return new String[]{"<gold>Arrivé !", "<white>" + Chrono.texte(c.temps)
                        + (c.recordQgBattu ? " <gold>· record du QG !" : c.recordPersoBattu ? " <green>· record perso !"
                        : "")};
            }
            return new String[]{"<yellow>Temps écoulé", "<white>Arrêté " + etapeTexte(c == null ? 0 : c.etape)};
        }
        if (r.gagnants().isEmpty()) {
            return new String[]{"<yellow>Temps écoulé", "<gray>Personne n'est arrivé au bout"};
        }
        return null;
    }

    /**
     * Seul : le coureur de celui qui est resté (pas celui d'un joueur parti pendant le compte à rebours, qui a aussi sa
     * fiche : sinon « Temps écoulé · Arrêté avant le premier point » à celui qui vient d'arriver).
     */
    private @Nullable Coureur seulCoureur() {
        Coureur premier = null;
        for (Participant part : partie.participants()) {
            Coureur c = coureurs.get(part.id());
            if (c == null) {
                continue;
            }
            if (part.statut() != Participant.Statut.PARTI) {
                return c;
            }
            if (premier == null) {
                premier = c;
            }
        }
        return premier;
    }

    private void annoncerRecap() {
        if (solo()) {
            return;
        }
        List<Course.Coureur> l = course();
        if (l.isEmpty()) {
            return;
        }
        List<String> lignes = new ArrayList<>();
        lignes.add("<gold>Classement — " + carte.carte().nom());
        int rang = 0;
        for (Course.Coureur c : l) {
            rang++;
            if (rang > 10) {
                break;
            }
            String nom = Msg.mini().escapeTags(c.nom());
            lignes.add("<gray>" + Chrono.rang(rang) + " <white>" + nom + "</white> " + (c.arrive()
                    ? "<gold>" + Chrono.texte(c.temps()) : "<gray>arrêté " + etapeTexte(c.etape())));
        }
        Records.Record r = recordQg;
        if (r != null) {
            lignes.add("<gray>Record du QG : <gold>" + Chrono.texte(r.temps()) + "</gold> par <white>"
                    + Msg.mini().escapeTags(recordQgNom == null ? "?" : recordQgNom));
        }
        for (Player p : partie.joueursDansLArene()) {
            for (String s : lignes) {
                partie.cadre().msg().send(p, s);
            }
        }
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        if (p.statut() != Participant.Statut.PARTI) {
            return;
        }
        Player pl = Bukkit.getPlayer(p.id());
        BossBar b = barres.remove(p.id());
        if (pl != null && b != null) {
            pl.hideBossBar(b);
        }
        if (pl != null && heureVue.remove(p.id())) {
            pl.resetPlayerTime();
        }
        toutMontrer(p.id());
        retirerEquipe(p.id());
    }

    @Override
    public @Nullable String compteVivants(int vivants) {
        return TextUtil.count(vivants, "joueur en course", "joueurs en course");
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        if (solo()) {
            return null;
        }
        return "<green>●</green> <white>" + TextUtil.count(vivants, "joueur", "joueurs") + "<gray>, "
                + arrives + " " + TextUtil.plural(arrives, "arrivé", "arrivés");
    }

    @Override
    public boolean compteLesStats() {
        return !solo();
    }

    @Override
    public String chute() {
        return "est tombé";
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage : barre de chacun, tableau, heure
    // ════════════════════════════════════════════════════════════

    private void afficherBarres() {
        boolean temps = partie.cadre().tempsDuMonde();
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (!temps && heureVue.add(id)) {
                p.setPlayerTime(carte.heure(), false);
            }
            Participant part = partie.participant(id);
            Coureur c = coureurs.get(id);
            if (part == null || c == null || part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            BossBar b = barres.computeIfAbsent(id, k -> BossBar.bossBar(Component.empty(), 0f, BossBar.Color.GREEN,
                    BossBar.Overlay.PROGRESS));
            Location l = p.getLocation();
            String nom;
            float progres;
            if (c.arrive()) {
                nom = "<gold>Arrivé</gold> <gray>·</gray> <white>" + Chrono.texte(c.temps)
                        + (solo() ? "" : " <gray>·</gray> <gold>" + Chrono.rang(c.ordre));
                progres = 1f;
                b.color(BossBar.Color.YELLOW);
            } else if (carte instanceof Parcours pc) {
                // « Point 6/6 » ne veut pas dire arrivé : on le dit quand il ne reste plus que l'arrivée
                nom = "<green>Point " + c.etape + "/" + (pc.etapes() - 1) + "</green> <gray>·</gray> "
                        + (c.etape >= pc.etapes() - 1 ? "<gold>Cap sur l'arrivée</gold> <gray>·</gray> " : "")
                        + "<white>" + Chrono.texte(chrono(c));
                progres = (float) pc.avancee(c.etape, l.getX(), l.getZ());
            } else {
                Chute ch = (Chute) carte;
                Niveau n = ch.niveaux().get(Math.min(c.etape, ch.niveaux().size() - 1));
                nom = "<aqua>Niveau " + (c.etape + 1) + "/" + ch.niveaux().size() + "</aqua> <gray>·</gray> <white>"
                        + Chrono.texte(chrono(c));
                progres = (float) ((c.etape + n.avancee(l.getY())) / ch.niveaux().size());
            }
            b.name(Msg.mm(nom));
            b.progress(Math.max(0f, Math.min(1f, progres)));
            if (barres.containsKey(id) && !c.arrive()) {
                b.color(mode == Mode.PARKOUR ? BossBar.Color.GREEN : BossBar.Color.BLUE);
            }
            p.showBossBar(b);
        }
        seulementDansLArene();
    }

    private void afficherAttente() {
        long s = partie.secondesAvantDepart(System.currentTimeMillis());
        boolean temps = partie.cadre().tempsDuMonde();
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (!temps && heureVue.add(id)) {
                p.setPlayerTime(carte.heure(), false);
            }
            Participant part = partie.participant(id);
            if (part != null && part.enVie() && habillesAuDepart.add(id)) {
                // les objets dès le compte à rebours : on a le temps de les lire avant de partir
                habiller(p, coureur(p));
            }
            BossBar b = barres.computeIfAbsent(id, k -> BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW,
                    BossBar.Overlay.PROGRESS));
            b.name(Msg.mm("<gold>" + mode.nom() + "</gold> <gray>·</gray> <white>" + carte.carte().nom()
                    + " <gray>·</gray> <white>" + (s > 0 ? "Départ dans " + s + " s" : "C'est parti !")));
            p.showBossBar(b);
        }
        seulementDansLArene();
    }

    /** La barre et l'heure du jeu ne suivent jamais un joueur sorti de l'arène. */
    private void seulementDansLArene() {
        for (UUID id : new ArrayList<>(barres.keySet())) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                BossBar b = barres.remove(id);
                if (pl != null && b != null) {
                    pl.hideBossBar(b);
                }
            }
        }
        for (UUID id : new ArrayList<>(heureVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                if (pl != null && !pl.getWorld().getKey().value().startsWith("partie_")) {
                    pl.resetPlayerTime();
                }
                heureVue.remove(id);
            }
        }
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        if (ticksDepart < 0) {
            return null;
        }
        if (resultat != null) {
            return "<gold>Course finie";
        }
        long reste = Math.max(0, (finCourse() - now) / 1000);
        return "<#8ec5fc>Temps restant :</#8ec5fc> <white>" + Chrono.court(reste);
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        Coureur c = coureurs.get(viewer.getUniqueId());
        out.add("<gray>" + carte.carte().nom());
        if (c != null) {
            out.add("");
            out.add("<gold>" + (mode == Mode.PARKOUR ? "Chutes" : "Essais ratés") + "</gold> <white>" + c.chutes);
            if (c.recordPerso != null) {
                out.add("<gold>Ton record</gold> <white>" + Chrono.texte(c.recordPerso));
            }
        }
        Records.Record r = recordQg;
        if (r != null) {
            out.add("<gold>Record du QG</gold> <white>" + Chrono.texte(r.temps()));
        }
        if (solo()) {
            return out;
        }
        out.add("");
        out.add("<gold>Course");
        int rang = 0;
        for (Course.Coureur x : course()) {
            if (++rang > 6) {
                break;
            }
            String nom = Msg.mini().escapeTags(x.nom());
            if (nom.length() > 12) {
                nom = nom.substring(0, 12);
            }
            out.add((x.arrive() ? "<gold>" : "<white>") + rang + ". " + nom + " <gray>· " + (x.arrive()
                    ? Chrono.texte(x.temps()) : (mode == Mode.PARKOUR ? "point " + x.etape()
                    : "niveau " + (x.etape() + 1))));
        }
        return out;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Coureur c = coureurs.get(viewer.getUniqueId());
        if (c == null) {
            return null;
        }
        String chutes = c.chutes == 0 ? "<white>sans " + (mode == Mode.PARKOUR ? "chute" : "essai raté") + "</white>"
                : "avec <white>" + TextUtil.count(c.chutes, mode == Mode.PARKOUR ? "chute" : "essai raté",
                mode == Mode.PARKOUR ? "chutes" : "essais ratés") + "</white>";
        if (c.arrive()) {
            return "<gray>Tu es arrivé" + (solo() ? "" : " <white>" + Chrono.rang(c.ordre) + "</white>") + " en <white>"
                    + Chrono.texte(c.temps) + "</white>, " + chutes + "."
                    + (c.recordQgBattu ? " <gold>Record du QG !" : c.recordPersoBattu ? " <green>Record perso !" : "");
        }
        return "<gray>Tu t'es arrêté <white>" + etapeTexte(c.etape) + "</white>, " + chutes + ".";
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
        for (Participant part : partie.participants()) {
            Player p = Bukkit.getPlayer(part.id());
            if (p != null) {
                deshabiller(p);
                if (partie.dansLArene(p)) {
                    p.getInventory().clear();
                    p.setItemOnCursor(null);
                }
            }
        }
        if (compte && !solo()) {
            compterStats();
        }
    }

    /** Les statistiques (seulement une course jouée jusqu'au bout, à plusieurs ; le record, lui, compte toujours). */
    private void compterStats() {
        try {
            for (Participant part : partie.participants()) {
                Coureur c = coureurs.get(part.id());
                if (c == null) {
                    continue;
                }
                String b = "mj." + Parkour.ID + ".";
                if (c.arrive()) {
                    Compteurs.ajouter(c.id, b + "arrivees", 1);
                }
                Compteurs.ajouter(c.id, b + "chutes", c.chutes);
                Compteurs.ajouter(c.id, b + "points", c.points);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Parkour : stats", t);
        }
    }

    @Override
    public void nettoyer() {
        for (Map.Entry<UUID, BossBar> e : new ArrayList<>(barres.entrySet())) {
            Player pl = Bukkit.getPlayer(e.getKey());
            if (pl != null) {
                pl.hideBossBar(e.getValue());
            }
        }
        barres.clear();
        for (UUID id : new ArrayList<>(heureVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null && partie.dansLArene(pl)) {
                pl.resetPlayerTime();
            }
        }
        heureVue.clear();
        for (UUID id : new ArrayList<>(caches.keySet())) {
            toutMontrer(id);
        }
        for (Participant part : partie.participants()) {
            retirerEquipe(part.id());
            Player p = Bukkit.getPlayer(part.id());
            if (p != null) {
                deshabiller(p);
            }
        }
        for (UUID id : new ArrayList<>(equipeVue)) {
            retirerEquipe(id);
        }
        if (compte) {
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
            String invite = solo() ? "<gray>Rejouer pour battre ton record ? " : "<gray>Une revanche ? ";
            partie.cadre().msg().send(p, invite + "<click:run_command:'/qg rejoindre " + Parkour.ID
                    + "'><hover:show_text:'<gray>Rejoindre la file du Parkour et Dropper'><green>[Rejouer]</green>"
                    + "</hover></click>");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Petits outils
    // ════════════════════════════════════════════════════════════

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }


    /**
     * L'état de la partie pour le banc de test (voir {@link PorteParkour}) : « mode=PARKOUR carte=toits etapes=5
     * arrives=1 fin=- » et, pour ce joueur, « etape=2 chutes=3 temps=-1 ordre=0 cache=false collision=false ».
     */
    String etatBanc(@Nullable Player p) {
        StringBuilder sb = new StringBuilder("mode=" + mode + " carte=" + carte.carte().id() + " etapes="
                + carte.etapes() + " arrives=" + arrives + " depart=" + (ticksDepart >= 0) + " fin="
                + (resultat == null ? "-" : resultat.phrase().replace(' ', '_')));
        if (p != null) {
            Coureur c = coureurs.get(p.getUniqueId());
            if (c != null) {
                sb.append(" etape=").append(c.etape).append(" chutes=").append(c.chutes).append(" temps=")
                        .append(c.temps).append(" ordre=").append(c.ordre).append(" points=").append(c.points)
                        .append(" chrono=").append(chrono(c));
            }
            sb.append(" cache=").append(veutCacher.contains(p.getUniqueId())).append(" collision=")
                    .append(p.isCollidable()).append(" invisible=")
                    .append(p.hasPotionEffect(PotionEffectType.INVISIBILITY));
            Records.Record r = recordQg;
            sb.append(" recordqg=").append(r == null ? -1 : r.temps());
        }
        return sb.toString();
    }

    /**
     * Les cibles du banc : au Parkour, les points de sauvegarde (où l'on repart de chacun : 0 = départ, le dernier =
     * l'arrivée) ; au Dropper, le milieu de l'eau de chaque puits. « x,y,z;x,y,z;… ».
     */
    String ciblesBanc() {
        List<String> out = new ArrayList<>();
        if (carte instanceof Parcours pc) {
            for (PlanArene.Point pt : pc.retours()) {
                out.add(String.format(Locale.ROOT, "%.2f,%.2f,%.2f", pt.x(), pt.y(), pt.z()));
            }
        } else {
            for (Niveau n : ((Chute) carte).niveaux()) {
                Zone e = n.eau();
                out.add(String.format(Locale.ROOT, "%.2f,%.2f,%.2f", (e.x1() + e.x2()) / 2, e.y2() - 0.6,
                        (e.z1() + e.z2()) / 2));
            }
        }
        return String.join(";", out);
    }
}
