package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Capture du drapeau (thread principal). Le cadre s'occupe de l'arène, du compte à rebours, des
 * spectateurs et de la fin ; ici : les équipes, les drapeaux (vol, porteur, lâcher, retours, captures), les morts et
 * les réapparitions, les classes, la mort subite, le tableau, la barre de boss et la boussole. Règle d'or : on ne
 * touche un joueur (inventaire, téléportation, effets, mode de jeu) que si la partie le voit dans son arène
 * ({@link Partie#dansLArene}).
 */
final class PartieDrapeau extends Jeu {

    /** Qui a frappé un joueur dans ces dernières millisecondes est compté s'il tombe dans le vide. */
    static final long DERNIER_COUP_MS = 10_000;
    /**
     * On touche un socle à moins de ce rayon (horizontal, blocs : il suffit de monter sur le bord de l'estrade, qui fait
     * 2,5 blocs de rayon) ; un drapeau au sol, à moins de {@link #RAYON_SOL}.
     */
    static final double RAYON_SOCLE = 2.4;
    static final double RAYON_SOL = 1.5;

    private final ReglagesDrapeau reglages;
    private final PlanDrapeau plan;
    private final Chantier chantier;
    private @Nullable Arbitre arbitre;
    private boolean solo = true;
    private long debut = -1;
    private long finReglementaire;
    private boolean tempsFini;
    /** Égalité à la fin du temps sans mort subite (réglée à 0 minute). */
    private boolean egaliteFinale;
    private boolean forfait;
    private boolean fini;

    private final Map<UUID, Classe> classes = new HashMap<>();
    /** La dernière classe choisie par chacun (gardée par le jeu d'une partie à l'autre). */
    private final Map<UUID, Classe> memoire;
    /** Ceux à qui le menu des classes a été ouvert pendant le compte à rebours. */
    private final Set<UUID> menuVu = new HashSet<>();
    /** Les morts qui attendent leur réapparition : quand. */
    private final Map<UUID, Long> attente = new HashMap<>();
    /** Protégé jusqu'à (réapparition). */
    private final Map<UUID, Long> protection = new HashMap<>();
    private final Map<UUID, Long> dernierCoup = new HashMap<>();
    private final Map<UUID, UUID> dernierCoupDe = new HashMap<>();
    /** Le dernier endroit où le joueur avait les pieds sur le sol (pour y lâcher le drapeau s'il meurt en l'air). */
    private final Map<UUID, Location> dernierSol = new HashMap<>();
    private final Map<UUID, Long> dernierAvis = new HashMap<>();
    private final Map<UUID, Integer> prochainPoint = new HashMap<>();
    /** La cible de la boussole de chacun (pour ne la changer que quand elle bouge). */
    private final Map<UUID, String> boussoles = new HashMap<>();

    private final Map<Equipe, ItemDisplay> auSol = new EnumMap<>(Equipe.class);
    private final Map<Equipe, TextDisplay> auSolTexte = new EnumMap<>(Equipe.class);
    private final Map<Equipe, TextDisplay> etiquettes = new EnumMap<>(Equipe.class);

    private final Map<Equipe, BossBar> barres = new EnumMap<>(Equipe.class);
    /** La barre du porteur de ce drapeau (lui seul la voit : ce qu'il doit faire). */
    private final Map<Equipe, BossBar> barresPorteur = new EnumMap<>(Equipe.class);
    private final BossBar barreNeutre = BossBar.bossBar(Msg.mm("<gold>Capture du drapeau"), 1f, BossBar.Color.YELLOW,
            BossBar.Overlay.PROGRESS);
    /** La barre que chacun voit (sa couleur d'équipe, ou la neutre). */
    private final Map<UUID, BossBar> barreVue = new HashMap<>();
    private final Set<UUID> heureVue = new HashSet<>();
    private long dernierAffichage;
    private float angle;

    PartieDrapeau(Partie partie, ReglagesDrapeau reglages, PlanDrapeau plan) {
        this(partie, reglages, plan, new HashMap<>());
    }

    PartieDrapeau(Partie partie, ReglagesDrapeau reglages, PlanDrapeau plan, Map<UUID, Classe> memoire) {
        super(partie);
        this.reglages = reglages;
        this.plan = plan;
        this.memoire = memoire;
        this.chantier = new Chantier(plan);
        for (Equipe e : Arbitre.EQUIPES) {
            barres.put(e, BossBar.bossBar(Msg.mm("<gold>Capture du drapeau"), 1f, e == Equipe.ROUGE ? BossBar.Color.RED
                    : BossBar.Color.BLUE, BossBar.Overlay.PROGRESS));
            barresPorteur.put(e, BossBar.bossBar(Msg.mm("<gold>Tu as le drapeau !"), 1f, BossBar.Color.YELLOW,
                    BossBar.Overlay.PROGRESS));
        }
    }

    /** « Rouge », « Bleu » : le drapeau (masculin), pas l'équipe. */
    static String masculin(Equipe e) {
        return e == Equipe.ROUGE ? "Rouge" : "Bleu";
    }

    /** « <red>Rouge</red> », « <blue>Bleu</blue> ». */
    static String drapeauEnCouleur(Equipe e) {
        return "<" + e.balise() + ">" + masculin(e) + "</" + e.balise() + ">";
    }

    /** Chaque participant dans son équipe (une fois : les participants n'existent qu'après la création du jeu). */
    private void inscrire() {
        if (arbitre != null) {
            return;
        }
        int total = partie.participants().size();
        solo = total <= 1;
        arbitre = new Arbitre(solo ? 1000 : reglages.captures(), reglages.retourAutoSec() * 1000L);
        for (Participant p : partie.participants()) {
            arbitre.inscrire(p.id(), Arbitre.EQUIPES.get(Repartir.equipe(p.numero(), total)));
            classes.putIfAbsent(p.id(), memoire.getOrDefault(p.id(), Classe.GUERRIER));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation : balises, bannières, étiquettes
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        inscrire();
        World w = partie.world();
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(plan.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            // la barre de repérage (la position des autres joueurs) dirait où sont les adversaires
            w.setGameRule(org.bukkit.GameRules.LOCATOR_BAR, false);
            w.setViewDistance(8);
            int r = plan.rayonChunks();
            for (int cx = -r; cx <= r; cx++) {
                for (int cz = -r; cz <= r; cz++) {
                    w.addPluginChunkTicket(cx, cz, partie.cadre().plugin());
                }
            }
        }
        // les blocs à contenu (bannières, balises, coffres…) reposés par le monde : leur contenu est créé
        plan.maquette().pourChaque((x, y, z, etat) -> {
            String id = fr.leqg.minijeux.monde.maquette.Maquette.id(etat);
            if (id.endsWith("banner") || id.equals("beacon") || id.equals("chest") || id.endsWith("campfire")
                    || id.equals("barrel") || id.equals("lectern") || id.endsWith("_sign") || id.equals("decorated_pot")) {
                try {
                    w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData(etat.contains(":") ? etat : "minecraft:" + etat), false);
                } catch (IllegalArgumentException e) {
                    partie.cadre().plugin().getLogger().warning("[drapeau] bloc illisible : " + etat);
                }
            }
        });
        for (Equipe e : Arbitre.EQUIPES) {
            etiquettes.put(e, w.spawn(lieuEtiquette(e), TextDisplay.class, t -> {
                t.text(Msg.mm(texteSocle(e)));
                t.setBillboard(Display.Billboard.CENTER);
                t.setPersistent(false);
                t.setShadowed(true);
                t.setBackgroundColor(Color.fromARGB(90, 0, 0, 0));
                t.setAlignment(TextDisplay.TextAlignment.CENTER);
                t.setViewRange(1.2f);
            }));
        }
        // les panneaux de la carte (« Métro »…)
        for (PlanDrapeau.Enseigne en : plan.enseignes()) {
            Location at = new Location(w, en.x(), en.y(), en.z(), en.yaw(), 0f);
            w.spawn(at, TextDisplay.class, t -> {
                t.text(Msg.mm(en.texte()));
                t.setBillboard(Display.Billboard.FIXED);
                t.setPersistent(false);
                t.setShadowed(true);
                t.setBackgroundColor(Color.fromARGB(200, 20, 24, 40));
                t.setAlignment(TextDisplay.TextAlignment.CENTER);
                t.setBrightness(new Display.Brightness(15, 15));
                t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                        new Vector3f(en.taille(), en.taille(), en.taille()), new AxisAngle4f()));
            });
        }
        // le menu des classes, ouvert à chacun dès son arrivée (pendant le compte à rebours)
        if (reglages.classes() && partie.cadre().plugin().isEnabled()) {
            Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), tache -> {
                if (partie.nettoyee() || partie.etat() != Cycle.Etat.ATTENTE) {
                    tache.cancel();
                    return;
                }
                accueillir();
            }, 10L, 10L);
        }
        // pendant les résultats, le jeu n'a plus de tick : celui qui part alors (en survie, au salon) n'emporte pas la
        // barre de boss ni l'heure de la carte
        if (partie.cadre().plugin().isEnabled()) {
            Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), tache -> {
                if (partie.nettoyee()) {
                    tache.cancel();
                    return;
                }
                if (partie.etat() != Cycle.Etat.EN_COURS) {
                    seulementDansLArene();
                }
            }, 5L, 5L);
        }
    }

    /**
     * Pendant le compte à rebours : chaque joueur de la partie arrivé dans l'arène reçoit l'étoile des classes en main,
     * et le menu des classes s'ouvre une fois pour lui (il peut le fermer : l'étoile le rouvre).
     */
    private void accueillir() {
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part == null || part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            ItemStack main = p.getInventory().getItem(0);
            if (!"classes".equals(Objets.role(main))) {
                p.getInventory().setItem(0, Objets.etoile(classe(p)));
                p.getInventory().setHeldItemSlot(0);
            }
            if (menuVu.add(p.getUniqueId())) {
                p.openInventory(new MenuClasse(this, p).getInventory());
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            }
        }
    }

    /** Ouvre le menu des classes (l'étoile, clic droit), pendant le compte à rebours comme pendant la partie. */
    void ouvrirMenu(Player p) {
        if (reglages.classes() && partie.dansLArene(p) && partie.participant(p.getUniqueId()) != null) {
            p.openInventory(new MenuClasse(this, p).getInventory());
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
        }
    }

    /**
     * Où flotte l'étiquette d'un socle : au-dessus de l'estrade, un peu à côté du faisceau de la balise (sinon le
     * faisceau la coupe en deux).
     */
    private Location lieuEtiquette(Equipe e) {
        PlanDrapeau.Bloc s = plan.base(e).socle();
        double cote = e == Equipe.ROUGE ? 1.7 : -1.7;
        return new Location(partie.world(), s.x() + 0.5, s.y() + 2.1, s.z() + 0.5 + cote);
    }

    private String texteSocle(Equipe e) {
        Arbitre a = arbitre;
        String etat = "<green>à sa place";
        if (a != null) {
            Arbitre.Drapeau d = a.drapeau(e);
            etat = switch (d.lieu()) {
                case BASE -> "<green>à sa place";
                case PORTE -> "<gold>volé par " + nomDe(d.porteur()) + "<gold> !";
                case SOL -> "<yellow>tombé au sol";
            };
        }
        return "<" + e.balise() + "><bold>Drapeau " + masculin(e) + "</bold></" + e.balise() + ">\n" + etat;
    }

    private Location loc(PlanArene.Point p) {
        return new Location(partie.world(), p.x(), p.y(), p.z(), p.yaw(), p.pitch());
    }

    /** Le milieu du bloc de la bannière d'une équipe. */
    private Location socle(Equipe e) {
        PlanDrapeau.Bloc s = plan.base(e).socle();
        return new Location(partie.world(), s.x() + 0.5, s.y(), s.z() + 0.5);
    }

    // ════════════════════════════════════════════════════════════
    //  Le départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        inscrire();
        Arbitre a = arbitre;
        long now = System.currentTimeMillis();
        debut = now;
        finReglementaire = now + reglages.dureeMin() * 60_000L;
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                a.partir(part.id(), now);
            }
        }
        int presents = a.membres(Equipe.ROUGE).size() + a.membres(Equipe.BLEUE).size();
        if (!solo && presents <= 1) {
            // les autres sont partis pendant le compte à rebours : un entraînement
            solo = true;
            UUID reste = null;
            for (Equipe e : Arbitre.EQUIPES) {
                if (!a.membres(e).isEmpty()) {
                    reste = a.membres(e).getFirst();
                }
            }
            arbitre = a = new Arbitre(1000, reglages.retourAutoSec() * 1000L);
            if (reste != null) {
                a.inscrire(reste, Equipe.ROUGE);
            }
        } else if (!solo) {
            equilibrer(now, false);
        }
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part == null || part.statut() == Participant.Statut.PARTI || a.equipe(p.getUniqueId()) == null) {
                continue;
            }
            // le menu des classes du compte à rebours se ferme : c'est parti
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuClasse) {
                p.closeInventory();
            }
            // chacun repart du point de sa base (rééquilibrage pendant le compte à rebours compris)
            p.teleport(loc(pointDe(p.getUniqueId())));
            Partie.remettreAZero(p, GameMode.SURVIVAL);
            equiper(p);
            protection.put(p.getUniqueId(), now + reglages.protectionSec() * 1000L);
            if (!partie.cadre().tempsDuMonde()) {
                p.setPlayerTime(plan.heure(), false);
                heureVue.add(p.getUniqueId());
            }
        }
        annoncer("<gold>Capture du drapeau</gold> <gray>: carte <aqua>" + plan.carte().nom() + "</aqua>.");
        if (solo) {
            annoncer("<gray>Entraînement : vole le drapeau <blue>Bleu</blue> (touche-le) et ramène-le à ton socle"
                    + " <red>rouge</red>. La partie dure " + TextUtil.count(reglages.dureeMin(), "minute", "minutes")
                    + " au plus :"
                    + " <white>/qg quitter</white> pour arrêter.");
        } else {
            annoncer("<gray>Vole le drapeau ennemi en le <white>touchant</white>, ramène-le à <white>ton socle</white> :"
                    + " un point, <white>seulement si ton propre drapeau est à sa place</white>. La première équipe à "
                    + TextUtil.count(reglages.captures(), "capture", "captures") + " gagne"
                    + " (sinon, celle qui mène au bout de "
                    + TextUtil.count(reglages.dureeMin(), "minute", "minutes") + ").");
            annoncer("<gray>Le porteur brille et va moins vite. Tué, il lâche le drapeau : <white>touche ton drapeau"
                    + " tombé</white> pour le renvoyer chez toi." + (reglages.classes()
                    ? " <yellow>Étoile</yellow> (clic droit) : changer de classe." : ""));
            for (Equipe e : Arbitre.EQUIPES) {
                List<String> noms = new ArrayList<>();
                for (UUID id : a.membres(e)) {
                    Participant part = partie.participant(id);
                    if (part != null) {
                        noms.add(Msg.mini().escapeTags(part.nom()));
                    }
                }
                if (!noms.isEmpty()) {
                    annoncer("<gray>Équipe " + e.nomEnCouleur() + " : <white>" + Classement.liste(noms) + "</white>.");
                }
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            Equipe e = a.equipe(p.getUniqueId());
            if (e != null) {
                partie.cadre().msg().title(p, "<" + e.balise() + ">Équipe " + e.nom(), solo
                        ? "<gray>Entraînement : vole le drapeau bleu" : "<gray>Vole le drapeau " + drapeauEnCouleur(
                        Arbitre.adverse(e)) + " <gray>!", 0, 50, 10);
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.5f, 1.2f);
            }
        }
        rafraichirEtiquettes();
    }

    /** Le prochain point d'apparition de ce joueur dans sa base (on fait le tour des points). */
    private PlanArene.Point pointDe(UUID id) {
        Equipe e = arbitre == null ? Equipe.ROUGE : arbitre.equipe(id);
        List<PlanArene.Point> pts = plan.base(e == null ? Equipe.ROUGE : e).apparitions();
        int n = prochainPoint.merge(id, 1, Integer::sum) - 1;
        Participant part = partie.participant(id);
        int k = Math.floorMod((part == null ? 0 : part.numero()) + n * 3, pts.size());
        return pts.get(k);
    }

    /** Le joueur est en jeu dans l'arène (pas en attente de réapparition, pas parti). */
    private boolean enJeu(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.enVie() && arbitre != null && arbitre.equipe(p.getUniqueId()) != null
                && !attente.containsKey(p.getUniqueId()) && partie.dansLArene(p) && p.getGameMode() == GameMode.SURVIVAL;
    }

    Classe classe(Player p) {
        return reglages.classes() ? classes.getOrDefault(p.getUniqueId(), Classe.GUERRIER) : Classe.GUERRIER;
    }

    /** Équipe le joueur de sa classe (départ, réapparition, changement de classe dans sa base). */
    private void equiper(Player p) {
        Equipe e = arbitre == null ? null : arbitre.equipe(p.getUniqueId());
        if (e == null || !partie.dansLArene(p)) {
            return;
        }
        Classe c = classe(p);
        Objets.equiper(p.getInventory(), c, e, reglages.classes());
        p.removePotionEffect(PotionEffectType.SPEED);
        p.removePotionEffect(PotionEffectType.SLOWNESS);
        if (c == Classe.ECLAIREUR) {
            vitesse(p);
        }
        p.setGlowing(false);
        boussoles.remove(p.getUniqueId());
    }

    /** La vitesse de l'Éclaireur (sauf quand il porte un drapeau). */
    private static void vitesse(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, true, false, true));
    }

    /** Le choix d'une classe dans le menu de l'étoile. */
    void choisir(Player p, Classe c) {
        if (!reglages.classes() || partie.participant(p.getUniqueId()) == null || !partie.dansLArene(p)) {
            return;
        }
        Classe avant = classe(p);
        classes.put(p.getUniqueId(), c);
        memoire.put(p.getUniqueId(), c);
        if (debut < 0) {
            // pendant le compte à rebours : on partira avec
            if ("classes".equals(Objets.role(p.getInventory().getItem(0)))) {
                p.getInventory().setItem(0, Objets.etoile(c));
            }
            partie.cadre().msg().actionBar(p, "<green>Tu commenceras en " + c.couleur() + c.nom() + "<green>.");
            p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.8f, 1f);
            return;
        }
        Equipe e = arbitre == null ? null : arbitre.equipe(p.getUniqueId());
        boolean base = e != null && plan.base(e).depart().contient(p.getX(), p.getY(), p.getZ());
        if (enJeu(p) && base && arbitre.porte(p.getUniqueId()) == null) {
            equiper(p);
            partie.cadre().msg().actionBar(p, "<green>Tu es maintenant " + c.couleur() + c.nom() + "<green>.");
            p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1f);
        } else if (c != avant) {
            partie.cadre().msg().actionBar(p, "<gray>Tu seras " + c.couleur() + c.nom()
                    + "<gray> à ta prochaine réapparition.");
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1f);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La boucle (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        Arbitre a = arbitre;
        if (debut < 0 || a == null || fini || partie.etat() != Cycle.Etat.EN_COURS) {
            return;
        }
        if (!tempsFini && now >= finReglementaire) {
            finDuTemps();
        }
        for (Arbitre.Fait f : a.tick(now)) {
            traiter(f, null);
        }
        for (Player p : partie.joueursDansLArene()) {
            if (!enJeu(p)) {
                continue;
            }
            if (((org.bukkit.entity.Entity) p).isOnGround()) {
                dernierSol.put(p.getUniqueId(), p.getLocation());
            }
            toucher(p, now);
        }
        for (UUID id : new ArrayList<>(attente.keySet())) {
            Long quand = attente.get(id);
            if (quand != null && now >= quand) {
                attente.remove(id);
                reapparaitre(id);
            }
        }
        particules();
        if (now - dernierAffichage >= 1000) {
            dernierAffichage = now;
            chaqueSeconde(now);
        }
    }

    /** Ce que touche un joueur en jeu : le drapeau ennemi à sa base, un drapeau au sol, son propre socle. */
    private void toucher(Player p, long now) {
        Arbitre a = arbitre;
        UUID id = p.getUniqueId();
        Equipe moi = a.equipe(id);
        if (moi == null) {
            return;
        }
        Location l = p.getLocation();
        for (Equipe e : Arbitre.EQUIPES) {
            Arbitre.Drapeau d = a.drapeau(e);
            Arbitre.Fait f = null;
            if (d.lieu() == Arbitre.Lieu.BASE && e != moi && proche(l, socle(e), RAYON_SOCLE)) {
                f = a.toucher(id, e, now);
            } else if (d.lieu() == Arbitre.Lieu.SOL
                    && proche(l, new Location(l.getWorld(), d.x(), d.y(), d.z()), RAYON_SOL)) {
                f = a.toucher(id, e, now);
            }
            if (f != null) {
                traiter(f, p);
            }
        }
        if (a.porte(id) != null && proche(l, socle(moi), RAYON_SOCLE)) {
            Arbitre.Fait f = a.auSocle(id, now);
            if (f != null) {
                traiter(f, p);
            }
        }
    }

    static boolean proche(Location joueur, Location cible, double rayon) {
        double dx = joueur.getX() - cible.getX();
        double dz = joueur.getZ() - cible.getZ();
        double dy = joueur.getY() - cible.getY();
        return dx * dx + dz * dz <= rayon * rayon && dy >= -1.6 && dy <= 2.2;
    }

    /** Ce qui vient d'arriver à un drapeau : le monde, les joueurs, les annonces. */
    private void traiter(Arbitre.Fait f, @Nullable Player p) {
        Arbitre a = arbitre;
        Equipe d = f.drapeau();
        Equipe proprio = d;
        Equipe autre = Arbitre.adverse(d);
        String nom = p != null ? nomEnCouleur(p) : nomDe(f.joueur());
        long now = System.currentTimeMillis();
        switch (f.sorte()) {
            case VOL -> {
                retirerBanniere(d);
                if (p != null) {
                    porter(p, d);
                }
                annoncer(nom + " <gray>vole le drapeau " + drapeauEnCouleur(d) + "<gray> !");
                for (Player x : partie.joueursDansLArene()) {
                    Equipe ex = a.equipe(x.getUniqueId());
                    if (x == p) {
                        partie.cadre().msg().title(x, "<gold>Tu as le drapeau !", a.drapeau(autre).lieu()
                                == Arbitre.Lieu.BASE ? "<gray>Ramène-le à ton socle" : "<red>Mais ton drapeau n'est pas"
                                + " chez toi…", 0, 40, 10);
                        x.playSound(x.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
                    } else if (ex == proprio) {
                        partie.cadre().msg().title(x, "<red>Ton drapeau est volé !", "<gray>par " + nom
                                + " <gray>: suis ta boussole", 0, 40, 10);
                        x.playSound(x.getLocation(), Sound.BLOCK_BELL_USE, 0.8f, 0.7f);
                    } else {
                        x.playSound(x.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
                    }
                }
            }
            case REPRISE -> {
                retirerSol(d);
                if (p != null) {
                    porter(p, d);
                    partie.cadre().msg().title(p, "<gold>Tu as repris le drapeau !", "<gray>Ramène-le à ton socle", 0,
                            30, 10);
                }
                annoncer(nom + " <gray>reprend le drapeau " + drapeauEnCouleur(d) + "<gray> !");
                son(Sound.BLOCK_NOTE_BLOCK_PLING, 1.4f);
            }
            case RETOUR -> {
                retirerSol(d);
                remettreBanniere(d);
                annoncer(nom + " <gray>renvoie le drapeau " + drapeauEnCouleur(d) + "<gray> à sa base.");
                for (Player x : partie.joueursDansLArene()) {
                    if (a.equipe(x.getUniqueId()) == proprio) {
                        partie.cadre().msg().title(x, "", "<green>Ton drapeau est rentré à la maison", 0, 30, 10);
                    }
                }
                son(Sound.BLOCK_BEACON_ACTIVATE, 1.4f);
            }
            case RETOUR_AUTO -> {
                retirerSol(d);
                remettreBanniere(d);
                annoncer("<gray>Le drapeau " + drapeauEnCouleur(d) + "<gray> est revenu tout seul à sa base.");
                son(Sound.BLOCK_BEACON_ACTIVATE, 1.2f);
            }
            case RETOUR_DEPART -> {
                retirerSol(d);
                remettreBanniere(d);
                Player porteur = f.joueur() == null ? null : Bukkit.getPlayer(f.joueur());
                if (porteur != null) {
                    deporter(porteur);
                }
                annoncer("<gray>Le drapeau " + drapeauEnCouleur(d) + "<gray> revient à sa base.");
            }
            case CAPTURE -> {
                remettreBanniere(d);
                if (p != null) {
                    deporter(p);
                }
                Equipe marque = autre;
                String score = scoreTexte();
                annoncer("<gold><bold>Capture !</bold></gold> " + nom + " <gray>ramène le drapeau " + drapeauEnCouleur(d)
                        + "<gray> : " + score + "<gray>.");
                boolean gagne = a.gagnante() != null;
                for (Player x : partie.joueursDansLArene()) {
                    if (!gagne) {
                        partie.cadre().msg().title(x, "<" + marque.balise() + ">" + marque.nom() + " marque !",
                                nom + " <gray>· " + score, 0, 40, 10);
                    }
                    Equipe ex = a.equipe(x.getUniqueId());
                    x.playSound(x.getLocation(), ex == marque ? Sound.UI_TOAST_CHALLENGE_COMPLETE
                            : Sound.ENTITY_WITHER_SPAWN, ex == marque ? 0.6f : 0.25f, ex == marque ? 1.2f : 1.6f);
                }
                fusees(socle(marque), marque, 3);
                if (a.mortSubite() && !gagne) {
                    annoncer("<red>Mort subite</red><gray> : la prochaine capture gagne !");
                }
            }
            case MAISON_VIDE -> {
                if (p != null) {
                    Long avant = dernierAvis.get(p.getUniqueId());
                    if (avant == null || now - avant > 2500) {
                        dernierAvis.put(p.getUniqueId(), now);
                        partie.cadre().msg().title(p, "", "<red>Ton drapeau n'est pas à sa place : récupère-le d'abord !",
                                0, 40, 10);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.8f);
                    }
                }
            }
            case LACHE -> {
                // posé au sol par mort() (il sait où)
            }
        }
        rafraichirEtiquettes();
    }

    /** Efface la barre d'action de ce joueur (un avis du porteur qui n'a plus lieu d'être). */
    private void effacerBarreDAction(Player p) {
        p.sendActionBar(net.kyori.adventure.text.Component.empty());
    }

    private void son(Sound s, float hauteur) {
        for (Player x : partie.joueursDansLArene()) {
            x.playSound(x.getLocation(), s, 0.6f, hauteur);
        }
    }

    /** Le porteur : la bannière ennemie sur la tête, il brille, va un peu moins vite et perd sa protection. */
    private void porter(Player p, Equipe drapeau) {
        if (!partie.dansLArene(p)) {
            return;
        }
        p.getInventory().setHelmet(Objets.banniere(drapeau));
        p.setGlowing(true);
        // l'Éclaireur aussi ralentit (sa vitesse annulait la lenteur : il était le porteur idéal)
        p.removePotionEffect(PotionEffectType.SPEED);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, PotionEffect.INFINITE_DURATION, 0, true, false,
                true));
        protection.remove(p.getUniqueId());
    }

    /** Le porteur rend le drapeau (capture, départ) : son casque, sa vitesse, plus de lueur. */
    private void deporter(Player p) {
        if (!partie.dansLArene(p) || p.getGameMode() != GameMode.SURVIVAL || arbitre == null) {
            return;
        }
        effacerBarreDAction(p);
        Equipe e = arbitre.equipe(p.getUniqueId());
        if (e != null) {
            p.getInventory().setHelmet(Objets.casque(classe(p), e));
        }
        p.removePotionEffect(PotionEffectType.SLOWNESS);
        if (e != null && classe(p) == Classe.ECLAIREUR) {
            vitesse(p);
        }
        p.setGlowing(false);
    }

    private void retirerBanniere(Equipe e) {
        PlanDrapeau.Bloc s = plan.base(e).socle();
        Block b = partie.world().getBlockAt(s.x(), s.y(), s.z());
        b.setType(Material.AIR, false);
        verres(e, false);
        partie.world().spawnParticle(Particle.CLOUD, b.getLocation().add(0.5, 0.6, 0.5), 12, 0.2, 0.3, 0.2, 0.02);
    }

    private void remettreBanniere(Equipe e) {
        PlanDrapeau.Bloc s = plan.base(e).socle();
        String etat = plan.maquette().etat(s.x(), s.y(), s.z());
        BlockData d;
        try {
            d = Bukkit.createBlockData("minecraft:" + (etat == null ? Objets.banniereBloc(e).getKey().getKey() : etat));
        } catch (IllegalArgumentException ex) {
            d = Objets.banniereBloc(e).createBlockData();
        }
        Block b = partie.world().getBlockAt(s.x(), s.y(), s.z());
        b.setBlockData(d, false);
        verres(e, true);
        partie.world().spawnParticle(Particle.END_ROD, b.getLocation().add(0.5, 0.8, 0.5), 20, 0.3, 0.6, 0.3, 0.03);
    }

    /**
     * Les deux verres sous la bannière (le faisceau de la balise passe au travers) : à la couleur de l'équipe quand le
     * drapeau est chez lui, blancs quand il n'y est pas (un faisceau blanc se voit de partout : « drapeau parti »).
     */
    private void verres(Equipe e, boolean couleur) {
        PlanDrapeau.Bloc s = plan.base(e).socle();
        Material m = !couleur ? Material.WHITE_STAINED_GLASS : e == Equipe.ROUGE ? Material.RED_STAINED_GLASS
                : Material.BLUE_STAINED_GLASS;
        for (int dy = 1; dy <= 2; dy++) {
            Block v = partie.world().getBlockAt(s.x(), s.y() - dy, s.z());
            if (v.getType().name().endsWith("_STAINED_GLASS")) {
                v.setType(m, false);
            }
        }
    }

    /** Le drapeau tombé au sol : la bannière qui tourne, et le temps avant son retour. */
    private void poserSol(Equipe e, double x, double y, double z) {
        retirerSol(e);
        World w = partie.world();
        Location at = new Location(w, x, y + 0.9, z);
        auSol.put(e, w.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(Objets.banniere(e));
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.1f, 1.1f, 1.1f),
                    new AxisAngle4f()));
            // il brille (on le voit à travers les murs, à la couleur de son équipe)
            d.setGlowing(true);
            d.setGlowColorOverride(e.cuir());
            d.setViewRange(2f);
        }));
        auSolTexte.put(e, w.spawn(at.clone().add(0, 1.5, 0), TextDisplay.class, t -> {
            t.text(Msg.mm(texteSol(e, System.currentTimeMillis())));
            t.setBillboard(Display.Billboard.CENTER);
            t.setPersistent(false);
            t.setShadowed(true);
            t.setBackgroundColor(Color.fromARGB(90, 0, 0, 0));
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
        }));
    }

    private String texteSol(Equipe e, long now) {
        long s = arbitre == null ? 0 : (arbitre.avantRetour(e, now) + 999) / 1000;
        return "<" + e.balise() + "><bold>Drapeau " + masculin(e) + " tombé</bold></" + e.balise()
                + ">\n<yellow>retour à sa base dans " + s + " s";
    }

    private void retirerSol(Equipe e) {
        ItemDisplay d = auSol.remove(e);
        if (d != null) {
            d.remove();
        }
        TextDisplay t = auSolTexte.remove(e);
        if (t != null) {
            t.remove();
        }
    }

    private void rafraichirEtiquettes() {
        for (Map.Entry<Equipe, TextDisplay> en : etiquettes.entrySet()) {
            TextDisplay t = en.getValue();
            if (t.isValid()) {
                boolean cache = cacheParLeSol(en.getKey());
                t.text(cache ? net.kyori.adventure.text.Component.empty() : Msg.mm(texteSocle(en.getKey())));
                t.setBackgroundColor(Color.fromARGB(cache ? 0 : 90, 0, 0, 0));
            }
        }
    }

    /** Le drapeau est tombé tout près de son socle : son étiquette à lui suffit (les deux se chevaucheraient). */
    private boolean cacheParLeSol(Equipe e) {
        Arbitre a = arbitre;
        if (a == null || a.drapeau(e).lieu() != Arbitre.Lieu.SOL) {
            return false;
        }
        Arbitre.Drapeau d = a.drapeau(e);
        PlanDrapeau.Bloc s = plan.base(e).socle();
        double dx = d.x() - (s.x() + 0.5);
        double dz = d.z() - (s.z() + 0.5);
        return dx * dx + dz * dz < 64;
    }

    /** Des particules : autour des porteurs et au-dessus des drapeaux tombés (on les voit de loin). */
    private void particules() {
        Arbitre a = arbitre;
        World w = partie.world();
        for (Equipe e : Arbitre.EQUIPES) {
            Arbitre.Drapeau d = a.drapeau(e);
            Particle.DustOptions dust = new Particle.DustOptions(e.cuir(), 1.4f);
            if (d.lieu() == Arbitre.Lieu.PORTE && d.porteur() != null) {
                Player p = Bukkit.getPlayer(d.porteur());
                if (p != null && partie.dansLArene(p)) {
                    w.spawnParticle(Particle.DUST, p.getLocation().add(0, 2.3, 0), 4, 0.25, 0.25, 0.25, 0, dust);
                }
            } else if (d.lieu() == Arbitre.Lieu.SOL) {
                // une colonne de poussière à sa couleur, haute de 14 blocs : on la voit de loin
                for (int i = 0; i < 12; i++) {
                    w.spawnParticle(Particle.DUST, d.x(), d.y() + 1.8 + i * 1.2, d.z(), 1, 0.06, 0.2, 0.06, 0, dust,
                            true);
                }
            }
        }
    }

    private void chaqueSeconde(long now) {
        Arbitre a = arbitre;
        angle += (float) Math.toRadians(30);
        for (Equipe e : Arbitre.EQUIPES) {
            ItemDisplay d = auSol.get(e);
            if (d != null && d.isValid()) {
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(20);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(angle, 0, 1, 0),
                        new Vector3f(1.1f, 1.1f, 1.1f), new AxisAngle4f()));
            }
            TextDisplay t = auSolTexte.get(e);
            if (t != null && t.isValid()) {
                t.text(Msg.mm(texteSol(e, now)));
            }
        }
        // compte à rebours des morts
        for (Player p : partie.joueursDansLArene()) {
            Long quand = attente.get(p.getUniqueId());
            if (quand != null) {
                long s = Math.max(1, (quand - now + 999) / 1000);
                partie.cadre().msg().title(p, "<red>Tu es mort !", "<yellow>Réapparition dans " + s + " s", 0, 25, 0);
            }
        }
        // le porteur : ce qu'il doit faire
        for (Equipe e : Arbitre.EQUIPES) {
            Arbitre.Drapeau d = a.drapeau(e);
            if (d.lieu() != Arbitre.Lieu.PORTE || d.porteur() == null) {
                continue;
            }
            Player p = Bukkit.getPlayer(d.porteur());
            if (p == null || !enJeu(p)) {
                continue;
            }
            Equipe moi = a.equipe(p.getUniqueId());
            boolean maison = moi != null && a.drapeau(moi).lieu() == Arbitre.Lieu.BASE;
            // (la barre du haut lui dit déjà quoi faire ; en bas, seulement l'avertissement)
            if (!maison) {
                partie.cadre().msg().actionBar(p, "<red>⚑ Ton drapeau n'est pas à sa place : on ne marque pas tant"
                        + " qu'il n'est pas revenu.");
            }
        }
        boussoles(now);
        afficherBarre(now);
        couleursDesPseudos();
    }

    // ════════════════════════════════════════════════════════════
    //  Boussole, barre de boss
    // ════════════════════════════════════════════════════════════

    /** Où la boussole d'un joueur de cette équipe doit pointer, et pourquoi (nom de la boussole). */
    private @Nullable Object[] cible(Equipe moi) {
        Arbitre a = arbitre;
        Arbitre.Drapeau mien = a.drapeau(moi);
        Equipe ennemi = Arbitre.adverse(moi);
        Arbitre.Drapeau leur = a.drapeau(ennemi);
        if (mien.lieu() == Arbitre.Lieu.PORTE && mien.porteur() != null) {
            Player p = Bukkit.getPlayer(mien.porteur());
            if (p != null && partie.dansLArene(p)) {
                return new Object[]{p.getLocation(), "<red>Boussole : ton drapeau volé"};
            }
        }
        if (mien.lieu() == Arbitre.Lieu.SOL) {
            return new Object[]{new Location(partie.world(), mien.x(), mien.y(), mien.z()), "<yellow>Boussole : ton drapeau"
                    + " tombé"};
        }
        if (leur.lieu() == Arbitre.Lieu.BASE) {
            return new Object[]{socle(ennemi), "<white>Boussole : le drapeau " + drapeauEnCouleur(ennemi)};
        }
        if (leur.lieu() == Arbitre.Lieu.SOL) {
            return new Object[]{new Location(partie.world(), leur.x(), leur.y(), leur.z()), "<yellow>Boussole : le drapeau "
                    + drapeauEnCouleur(ennemi) + " <yellow>tombé"};
        }
        return new Object[]{socle(moi), "<green>Boussole : ton socle"};
    }

    private void boussoles(long now) {
        Arbitre a = arbitre;
        for (Player p : partie.joueursDansLArene()) {
            if (!enJeu(p)) {
                continue;
            }
            Equipe moi = a.equipe(p.getUniqueId());
            Object[] c = cible(moi);
            Location l = (Location) c[0];
            String nom = (String) c[1];
            String cle = nom + "@" + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ();
            if (cle.equals(boussoles.get(p.getUniqueId()))) {
                continue;
            }
            ItemStack b = p.getInventory().getItem(Objets.CASE_BOUSSOLE);
            if (!"boussole".equals(Objets.role(b))) {
                continue;
            }
            boussoles.put(p.getUniqueId(), cle);
            b.editMeta(CompassMeta.class, cm -> {
                cm.setLodestone(l);
                cm.setLodestoneTracked(false);
            });
            Objets.nomFixe(b, nom);
            p.getInventory().setItem(Objets.CASE_BOUSSOLE, b);
        }
    }

    /** Le texte de la barre de boss d'une équipe (ou la neutre, pour {@code null}). */
    private String texteBarre(@Nullable Equipe moi, long now) {
        Arbitre a = arbitre;
        if (moi != null && !solo) {
            Arbitre.Drapeau mien = a.drapeau(moi);
            Arbitre.Drapeau leur = a.drapeau(Arbitre.adverse(moi));
            if (mien.lieu() == Arbitre.Lieu.PORTE) {
                return "<red><bold>Ton drapeau est volé !</bold></red> <gray>Porté par " + nomDe(mien.porteur())
                        + " <gray>: suis ta boussole";
            }
            if (mien.lieu() == Arbitre.Lieu.SOL) {
                return "<yellow><bold>Ton drapeau est au sol !</bold></yellow> <gray>Touche-le avant "
                        + (a.avantRetour(moi, now) + 999) / 1000 + " s";
            }
            if (leur.lieu() == Arbitre.Lieu.PORTE) {
                return "<green>" + nomDe(leur.porteur()) + " <green>a le drapeau ennemi : escorte-le !";
            }
        }
        if (a.mortSubite()) {
            return "<red><bold>MORT SUBITE</bold></red> <gray>: la prochaine capture gagne · " + scoreTexte();
        }
        if (solo) {
            return "<gold>Entraînement <gray>· " + TextUtil.count(a.score(Equipe.ROUGE), "capture", "captures");
        }
        return scoreTexte() + " <gray>· premier à <white>" + a.objectif();
    }

    /** « Rouge 2 – 1 Bleue ». */
    private String scoreTexte() {
        Arbitre a = arbitre;
        return "<red>Rouge <white>" + a.score(Equipe.ROUGE) + "</white></red> <gray>–</gray> <blue><white>"
                + a.score(Equipe.BLEUE) + "</white> Bleue</blue>";
    }

    private void afficherBarre(long now) {
        long total = Math.max(1, finReglementaire - debut);
        float progres;
        if (arbitre.mortSubite()) {
            long fin = debut + (reglages.dureeMin() + reglages.mortSubiteMin()) * 60_000L;
            progres = (float) Math.max(0, fin - now) / Math.max(1, reglages.mortSubiteMin() * 60_000L);
        } else {
            progres = (float) Math.max(0, finReglementaire - now) / total;
        }
        progres = Math.max(0f, Math.min(1f, progres));
        for (Equipe e : Arbitre.EQUIPES) {
            BossBar b = barres.get(e);
            b.name(Msg.mm(texteBarre(e, now)));
            b.progress(progres);
            Arbitre.Drapeau mien = arbitre.drapeau(e);
            b.color(mien.lieu() != Arbitre.Lieu.BASE && !solo ? BossBar.Color.YELLOW : arbitre.mortSubite()
                    ? BossBar.Color.PINK : e == Equipe.ROUGE ? BossBar.Color.RED : BossBar.Color.BLUE);
        }
        barreNeutre.name(Msg.mm(texteBarre(null, now)));
        barreNeutre.progress(progres);
        for (Equipe d : Arbitre.EQUIPES) {
            Arbitre.Drapeau dr = arbitre.drapeau(d);
            Equipe moi = Arbitre.adverse(d);
            boolean maison = arbitre.drapeau(moi).lieu() == Arbitre.Lieu.BASE;
            BossBar b = barresPorteur.get(d);
            b.progress(progres);
            if (dr.lieu() == Arbitre.Lieu.PORTE) {
                b.name(Msg.mm(maison ? "<gold><bold>Tu as le drapeau " + drapeauEnCouleur(d) + "<gold> !</bold> <gray>Ramène-le"
                        + " à ton socle" : "<gold><bold>Tu as le drapeau !</bold> <red>Mais le tien n'est pas chez toi :"
                        + " tiens bon, tes coéquipiers vont le chercher"));
                b.color(maison ? BossBar.Color.YELLOW : BossBar.Color.RED);
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            Equipe e = partie.participant(p.getUniqueId()) == null ? null : arbitre.equipe(p.getUniqueId());
            Arbitre.Drapeau porte = e == null ? null : arbitre.porte(p.getUniqueId());
            BossBar voulue = e == null ? barreNeutre : porte != null ? barresPorteur.get(porte.equipe()) : barres.get(e);
            BossBar vue = barreVue.get(p.getUniqueId());
            if (vue != voulue) {
                if (vue != null) {
                    p.hideBossBar(vue);
                }
                p.showBossBar(voulue);
                barreVue.put(p.getUniqueId(), voulue);
            }
            if (!partie.cadre().tempsDuMonde() && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(plan.heure(), false);
            }
        }
        seulementDansLArene();
    }

    /** Ce que le jeu montre (barre, heure, couleurs) ne suit jamais un joueur sorti de l'arène. */
    private void seulementDansLArene() {
        for (UUID id : new ArrayList<>(barreVue.keySet())) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                cacher(id, pl);
            }
        }
    }

    /** Retire à ce joueur ce que le jeu lui montre (barre, heure, couleurs des équipes). */
    private void cacher(UUID id, @Nullable Player pl) {
        BossBar vue = barreVue.remove(id);
        if (pl != null) {
            if (vue != null) {
                pl.hideBossBar(vue);
            }
            if (heureVue.remove(id)) {
                pl.resetPlayerTime();
            }
            retirerEquipes(pl);
        } else {
            heureVue.remove(id);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le temps, la mort subite
    // ════════════════════════════════════════════════════════════

    private void finDuTemps() {
        tempsFini = true;
        if (solo) {
            return;
        }
        Equipe g = arbitre.finDuTemps();
        if (g != null) {
            return; // fin() le dit
        }
        if (reglages.mortSubiteMin() <= 0) {
            egaliteFinale = true;
            return;
        }
        annoncer("<red><bold>Mort subite !</bold></red> <gray>Égalité à la fin du temps : la prochaine capture gagne ("
                + TextUtil.count(reglages.mortSubiteMin(), "minute", "minutes") + " au plus).");
        for (Player x : partie.joueursDansLArene()) {
            partie.cadre().msg().title(x, "<red>Mort subite !", "<gray>La prochaine capture gagne", 5, 50, 10);
            x.playSound(x.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.2f);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Morts et réapparitions
    // ════════════════════════════════════════════════════════════

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        Arbitre a = arbitre;
        UUID id = p.getUniqueId();
        if (a == null || a.equipe(id) == null) {
            return false;
        }
        if (attente.containsKey(id)) {
            return true; // déjà mort (en attente) : rien de plus
        }
        long now = System.currentTimeMillis();
        Equipe moi = a.equipe(id);
        boolean vide = p.getLocation().getY() < plan.yVide() + 2 || cause.contains("vide");
        Player tueur = killer;
        if (tueur == null || tueur.getUniqueId().equals(id)) {
            tueur = null;
            Long coup = dernierCoup.get(id);
            UUID par = dernierCoupDe.get(id);
            if (coup != null && par != null && now - coup <= DERNIER_COUP_MS) {
                tueur = Bukkit.getPlayer(par);
            }
        }
        if (tueur != null && (!partie.dansLArene(tueur) || partie.participant(tueur.getUniqueId()) == null
                || a.equipe(tueur.getUniqueId()) == moi)) {
            tueur = null;
        }
        dernierCoup.remove(id);
        dernierCoupDe.remove(id);
        a.mort(id, tueur == null ? null : tueur.getUniqueId());
        boolean porteur = a.porte(id) != null;
        Arbitre.Drapeau porte = a.porte(id);
        if (porte != null) {
            Equipe d = porte.equipe();
            Location l = vide ? null : endroitDuLacher(p);
            if (l == null) {
                a.lacher(id, p.getX(), p.getY(), p.getZ(), now);
                a.rapatrier(d);
                retirerSol(d);
                remettreBanniere(d);
                annoncer(nomEnCouleur(p) + " <gray>est tombé avec le drapeau " + drapeauEnCouleur(d)
                        + "<gray> : il revient à sa base.");
            } else {
                a.lacher(id, l.getX(), l.getY(), l.getZ(), now);
                poserSol(d, l.getX(), l.getY(), l.getZ());
                annoncer(nomEnCouleur(p) + " <gray>lâche le drapeau " + drapeauEnCouleur(d) + "<gray> !");
                for (Player x : partie.joueursDansLArene()) {
                    if (a.equipe(x.getUniqueId()) == d) {
                        partie.cadre().msg().title(x, "", "<yellow>Ton drapeau est tombé : touche-le !", 0, 40, 10);
                    }
                }
            }
            rafraichirEtiquettes();
        }
        String phrase;
        if (tueur != null) {
            phrase = nomEnCouleur(p) + (vide ? " <gray>a été poussé dans le vide par " : " <gray>a été tué par ")
                    + nomEnCouleur(tueur) + "<gray>.";
        } else {
            phrase = nomEnCouleur(p) + (vide ? " <gray>est tombé dans le vide." : " <gray>est mort.");
        }
        annoncer(phrase);
        int delai = porteur ? reglages.reapparitionPorteurSec() : reglages.reapparitionSec();
        attente.put(id, now + delai * 1000L);
        protection.remove(id);
        dernierSol.remove(id);
        if (partie.dansLArene(p)) {
            p.setGlowing(false);
            effacerBarreDAction(p);
            Partie.remettreAZero(p, GameMode.SPECTATOR);
            p.teleport(loc(plan.base(moi).attente()));
            partie.cadre().msg().title(p, "<red>Tu es mort !", "<yellow>Réapparition dans " + delai + " s", 0, 25, 0);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8f, 0.8f);
        }
        if (tueur != null) {
            tueur.playSound(tueur.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1f);
        }
        return true;
    }

    /**
     * Où le porteur lâche le drapeau : là où il est s'il a du sol pas loin sous les pieds, sinon le dernier endroit où il
     * se tenait ; null s'il n'y a nulle part (le drapeau revient alors à sa base).
     */
    private @Nullable Location endroitDuLacher(Player p) {
        Location l = p.getLocation();
        if (!plan.limite().contient(l.getX(), l.getY(), l.getZ()) && l.getY() < plan.limite().y1()) {
            return null;
        }
        for (int dy = 0; dy <= 4; dy++) {
            Block b = l.getWorld().getBlockAt(l.getBlockX(), l.getBlockY() - 1 - dy, l.getBlockZ());
            if (b.getType().isSolid()) {
                return new Location(l.getWorld(), l.getX(), b.getY() + 1, l.getZ());
            }
            if (b.isLiquid() && b.getType() == Material.LAVA) {
                return null;
            }
        }
        Location sol = dernierSol.get(p.getUniqueId());
        return sol != null && sol.getWorld() == l.getWorld() ? sol : null;
    }

    private void reapparaitre(UUID id) {
        Player p = Bukkit.getPlayer(id);
        Participant part = partie.participant(id);
        if (p == null || part == null || !part.enVie() || !partie.dansLArene(p) || arbitre == null
                || arbitre.equipe(id) == null) {
            return;
        }
        p.teleport(loc(pointDe(id)));
        Partie.remettreAZero(p, GameMode.SURVIVAL);
        equiper(p);
        protection.put(id, System.currentTimeMillis() + reglages.protectionSec() * 1000L);
        partie.cadre().msg().title(p, "<green>De retour !", reglages.classes() ? "<gray>" + classe(p).nom() : "", 0, 20,
                10);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
    }

    // ════════════════════════════════════════════════════════════
    //  Départs, rééquilibrage, forfait
    // ════════════════════════════════════════════════════════════

    /**
     * Retire les perles de l'Ender encore en vol de ce joueur (ou de tous, si null) : une perle qui retomberait dans
     * l'arène après son départ le ramènerait du salon dans l'arène.
     */
    private void retirerPerles(@Nullable UUID de) {
        for (org.bukkit.entity.EnderPearl perle : partie.world().getEntitiesByClass(org.bukkit.entity.EnderPearl.class)) {
            if (de == null || (perle.getShooter() instanceof Player s && s.getUniqueId().equals(de))) {
                perle.remove();
            }
        }
    }

    @Override
    public void elimine(Participant part, @Nullable Player killer) {
        retirerPerles(part.id());
        if (part.statut() != Participant.Statut.PARTI) {
            return;
        }
        UUID id = part.id();
        Player pl = Bukkit.getPlayer(id);
        // parti : on ne retire que ce que le jeu lui montrait (barre, heure, couleurs, lueur), jamais son état
        cacher(id, pl);
        if (pl != null && partie.dansLArene(pl)) {
            pl.setGlowing(false);
        }
        attente.remove(id);
        protection.remove(id);
        dernierSol.remove(id);
        Arbitre a = arbitre;
        if (a == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Arbitre.Fait f = a.partir(id, now);
        if (f != null) {
            traiter(f, null);
        }
        if (!solo && debut >= 0) {
            equilibrer(now, true);
        }
    }

    /** Rééquilibre les équipes (un joueur passe de l'autre côté), ou donne la victoire par forfait. */
    private void equilibrer(long now, boolean annonce) {
        Arbitre a = arbitre;
        while (true) {
            List<UUID> r = a.membres(Equipe.ROUGE);
            List<UUID> b = a.membres(Equipe.BLEUE);
            if (r.size() + b.size() == 1 && debut >= 0) {
                a.forfait(r.isEmpty() ? Equipe.BLEUE : Equipe.ROUGE);
                forfait = true;
                return;
            }
            Repartir.Deplacement<UUID> d = Repartir.reequilibrer(r, b, x -> a.porte(x) == null);
            if (d == null) {
                return;
            }
            changer(d.joueur(), Arbitre.EQUIPES.get(d.vers()), now, annonce);
        }
    }

    private void changer(UUID id, Equipe vers, long now, boolean annonce) {
        Arbitre a = arbitre;
        Arbitre.Fait f = a.changer(id, vers, now);
        if (f != null) {
            traiter(f, null);
        }
        Player p = Bukkit.getPlayer(id);
        if (annonce) {
            annoncer(nomDe(id) + " <gray>passe dans l'équipe " + vers.nomEnCouleur() + "<gray> pour équilibrer.");
        }
        if (p == null || !partie.dansLArene(p)) {
            return;
        }
        partie.cadre().msg().title(p, "<" + vers.balise() + ">Équipe " + vers.nom(), "<gray>Tu changes d'équipe pour"
                + " équilibrer", 0, 50, 10);
        if (annonce && enJeu(p)) {
            p.setGlowing(false);
            p.teleport(loc(pointDe(id)));
            Partie.remettreAZero(p, GameMode.SURVIVAL);
            equiper(p);
            protection.put(id, now + reglages.protectionSec() * 1000L);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La fin
    // ════════════════════════════════════════════════════════════

    @Override
    public Classement.@Nullable Resultat fin() {
        Arbitre a = arbitre;
        if (solo && tempsFini) {
            // l'entraînement s'arrête au temps annoncé (le cadre, lui, compte aussi la mort subite)
            return Classement.Resultat.sansGagnant("Entraînement terminé");
        }
        if (solo || debut < 0 || a == null) {
            return null;
        }
        Equipe g = a.gagnante();
        if (g != null) {
            return Classement.Resultat.equipe(nomsDe(List.of(g)), false, forfait
                    ? "L'équipe " + g.nom() + " gagne : les autres sont partis !" : "L'équipe " + g.nom() + " gagne !");
        }
        if (egaliteFinale) {
            return egalite();
        }
        if (a.membres(Equipe.ROUGE).isEmpty() && a.membres(Equipe.BLEUE).isEmpty()) {
            return Classement.Resultat.aucun();
        }
        return null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        Arbitre a = arbitre;
        if (solo || a == null) {
            return Classement.Resultat.sansGagnant("Entraînement terminé");
        }
        Equipe g = a.gagnante() != null ? a.gagnante() : a.finDuTemps();
        if (g != null) {
            return Classement.Resultat.equipe(nomsDe(List.of(g)), false, "L'équipe " + g.nom() + " gagne !");
        }
        return egalite();
    }

    private Classement.Resultat egalite() {
        int n = arbitre.score(Equipe.ROUGE);
        return Classement.Resultat.equipe(nomsDe(Arbitre.EQUIPES), true, n == 0 ? "Égalité : aucune capture !"
                : "Égalité, " + n + " partout !");
    }

    /** Les joueurs de ces équipes encore là. */
    private List<String> nomsDe(List<Equipe> eqs) {
        List<String> out = new ArrayList<>();
        for (Equipe e : eqs) {
            for (UUID id : arbitre.membres(e)) {
                Participant part = partie.participant(id);
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    out.add(part.nom());
                }
            }
        }
        return out;
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        fini = true;
        Arbitre a = arbitre;
        if (solo || a == null) {
            barreDeFin("<gold>Entraînement terminé", BossBar.Color.YELLOW);
            return null;
        }
        String score = "<white>" + a.score(Equipe.ROUGE) + " – " + a.score(Equipe.BLEUE);
        meilleurs();
        if (r.gagnants().isEmpty()) {
            barreDeFin("<gray>Personne ne gagne cette fois", BossBar.Color.WHITE);
            return null;
        }
        if (r.egalite()) {
            barreDeFin("<gold>Égalité ! " + scoreTexte(), BossBar.Color.YELLOW);
            return new String[]{"<gold>Égalité !", score + " <gray>" + plan.carte().lieu()};
        }
        Equipe g = a.gagnante();
        if (g == null) {
            return null;
        }
        barreDeFin("<gold>Victoire de l'équipe " + g.nomEnCouleur() + " <gold>! " + scoreTexte(), BossBar.Color.YELLOW);
        feuxDArtifice(g);
        return new String[]{"<" + g.balise() + ">L'équipe " + g.nom() + " gagne !", forfait
                ? "<gray>Les autres sont partis" : score + " <gray>" + plan.carte().lieu()};
    }

    /** Les meilleurs joueurs de la partie, dans le chat. */
    private void meilleurs() {
        Arbitre a = arbitre;
        List<String> lignes = new ArrayList<>();
        for (String[] q : new String[][]{{"captures", "Meilleur porteur", "Meilleurs porteurs", "capture", "captures"},
                {"retours", "Meilleur défenseur", "Meilleurs défenseurs", "retour", "retours"},
                {"eliminations", "Meilleur combattant", "Meilleurs combattants", "élimination", "éliminations"}}) {
            List<UUID> m = a.meilleurs(q[0]);
            if (m.isEmpty()) {
                continue;
            }
            List<String> noms = new ArrayList<>();
            for (UUID id : m) {
                noms.add(nomDe(id));
            }
            int v = Arbitre.valeur(a.fiche(m.getFirst()), q[0]);
            lignes.add("<gold>" + (m.size() > 1 ? q[2] : q[1]) + " :</gold> " + String.join("<gray>, ", noms)
                    + " <gray>(" + TextUtil.count(v, q[3], q[4]) + ")");
        }
        if (!lignes.isEmpty()) {
            annoncer("<yellow><bold>Les meilleurs de la partie");
            for (String l : lignes) {
                annoncer(l);
            }
        }
    }

    private void barreDeFin(String nom, BossBar.Color couleur) {
        for (Player p : partie.joueursDansLArene()) {
            effacerBarreDAction(p);
        }
        List<BossBar> toutes = new ArrayList<>(barres.values());
        toutes.addAll(barresPorteur.values());
        for (BossBar b : toutes) {
            b.name(Msg.mm(nom));
            b.progress(1f);
            b.color(couleur);
        }
        barreNeutre.name(Msg.mm(nom));
        barreNeutre.progress(1f);
        barreNeutre.color(couleur);
    }

    /** Des feux d'artifice aux couleurs de l'équipe gagnante, autour de son socle et de ses joueurs. */
    private void feuxDArtifice(Equipe g) {
        if (!partie.cadre().plugin().isEnabled()) {
            return;
        }
        fusees(socle(g), g, 6);
        for (UUID id : arbitre.membres(g)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && partie.dansLArene(p)) {
                fusees(p.getLocation(), g, 2);
            }
        }
    }

    private void fusees(Location centre, Equipe e, int n) {
        if (!partie.cadre().plugin().isEnabled()) {
            return;
        }
        SplittableRandom rng = new SplittableRandom(partie.graine() ^ centre.getBlockX() * 31L ^ n);
        for (int k = 0; k < n; k++) {
            double ang = rng.nextDouble(Math.PI * 2);
            double dist = 2 + rng.nextDouble(2.5);
            Location at = centre.clone().add(Math.cos(ang) * dist, 0.5, Math.sin(ang) * dist);
            boolean etoile = rng.nextBoolean();
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> feu(at, e, etoile), 4L + k * 8L);
        }
    }

    private void feu(Location at, Equipe e, boolean etoile) {
        if (partie.nettoyee() || at.getWorld() == null) {
            return;
        }
        try {
            at.getWorld().spawn(at, org.bukkit.entity.Firework.class, fw -> {
                org.bukkit.inventory.meta.FireworkMeta meta = fw.getFireworkMeta();
                meta.addEffect(org.bukkit.FireworkEffect.builder()
                        .with(etoile ? org.bukkit.FireworkEffect.Type.STAR : org.bukkit.FireworkEffect.Type.BALL_LARGE)
                        .withColor(e.cuir(), Color.WHITE).withFade(Color.fromRGB(0xffc81e)).trail(true).build());
                meta.setPower(1);
                fw.setFireworkMeta(meta);
                fw.setPersistent(false);
            });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Capture du drapeau : feu d'artifice", t);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes des joueurs
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case BlockPlaceEvent b -> poser(p, b);
            case BlockBreakEvent b -> casser(p, b);
            case PlayerInteractEvent i -> utiliser(p, i);
            case EntityDamageByEntityEvent d -> coup(p, d);
            case InventoryClickEvent c -> {
                if (c.getSlotType() == InventoryType.SlotType.ARMOR) {
                    c.setCancelled(true); // l'armure (et la bannière du porteur) ne s'enlève pas
                }
            }
            default -> {
            }
        }
    }

    private void poser(Player p, BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (!enJeu(p)) {
            e.setCancelled(true);
            return;
        }
        Chantier.Pose pose = chantier.peutPoser(b.getX(), b.getY(), b.getZ());
        if (pose != Chantier.Pose.OK) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(p, switch (pose) {
                case TROP_HAUT -> "<red>Tu ne peux pas construire plus haut.";
                case TROP_BAS -> "<red>Tu ne peux pas construire plus bas.";
                case BORD -> "<red>C'est le bord de la carte.";
                case SOCLE -> "<red>Pas autour d'un drapeau : on ne l'enferme pas.";
                case DEPART -> "<red>Pas dans une zone de départ.";
                default -> "<red>Pas ici.";
            });
            return;
        }
        chantier.pose(b.getX(), b.getY(), b.getZ());
    }

    private void casser(Player p, BlockBreakEvent e) {
        Block b = e.getBlock();
        e.setDropItems(false);
        e.setExpToDrop(0);
        if (!enJeu(p) || !chantier.retire(b.getX(), b.getY(), b.getZ())) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(p, "<gray>Tu ne peux casser que les blocs posés par les joueurs.");
        }
    }

    private void utiliser(Player p, PlayerInteractEvent e) {
        ItemStack it = e.getItem();
        if (it != null && "classes".equals(Objets.role(it)) && e.getAction().isRightClick()) {
            e.setCancelled(true);
            if (reglages.classes() && partie.dansLArene(p)) {
                p.openInventory(new MenuClasse(this, p).getInventory());
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            }
            return;
        }
        Block cible = e.getClickedBlock();
        if (cible == null) {
            return;
        }
        if (e.getAction() == Action.PHYSICAL) {
            if (cible.getType() == Material.FARMLAND) {
                e.setCancelled(true); // on ne piétine pas les champs du décor
            }
            return;
        }
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && cible.getType().isInteractable()) {
            e.setUseInteractedBlock(Event.Result.DENY); // le décor ne s'ouvre pas (on peut quand même poser contre)
        }
    }

    /** Un coup entre joueurs : pas entre coéquipiers, pas sur un joueur protégé ; on retient qui a frappé. */
    private void coup(Player attaquant, EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victime) || victime.getUniqueId().equals(attaquant.getUniqueId())) {
            return;
        }
        Arbitre a = arbitre;
        if (a == null) {
            e.setCancelled(true);
            return;
        }
        Equipe ea = a.equipe(attaquant.getUniqueId());
        Equipe ev = a.equipe(victime.getUniqueId());
        if (ea == null || ev == null || ea == ev || !enJeu(attaquant) || !enJeu(victime)) {
            e.setCancelled(true);
            return;
        }
        long now = System.currentTimeMillis();
        Long prot = protection.get(victime.getUniqueId());
        if (prot != null && now < prot) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(attaquant, "<gray>Il vient de réapparaître : protégé encore un instant.");
            return;
        }
        // le porteur d'un drapeau n'est protégé nulle part : ni dans sa zone de départ, ni dans celle de l'adversaire
        // (sinon il s'y cache avec le drapeau, et plus personne ne marque)
        boolean porteur = a.porte(victime.getUniqueId()) != null;
        if (!porteur && plan.base(ev).depart().contient(victime.getX(), victime.getY(), victime.getZ())) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(attaquant, "<gray>Il est dans sa zone de départ : protégé.");
            return;
        }
        if (!porteur && plan.base(ea).depart().contient(attaquant.getX(), attaquant.getY(), attaquant.getZ())) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(attaquant, "<gray>Sors de ta zone de départ pour attaquer.");
            return;
        }
        protection.remove(attaquant.getUniqueId());
        dernierCoup.put(victime.getUniqueId(), now);
        dernierCoupDe.put(victime.getUniqueId(), attaquant.getUniqueId());
    }

    /** Le porteur se soigne peu : un quart des soins naturels (appelé par l'écouteur). */
    void soin(Player p, EntityRegainHealthEvent e) {
        Arbitre a = arbitre;
        if (a == null || debut < 0 || a.porte(p.getUniqueId()) == null || !partie.dansLArene(p)) {
            return;
        }
        EntityRegainHealthEvent.RegainReason r = e.getRegainReason();
        if (r == EntityRegainHealthEvent.RegainReason.SATIATED || r == EntityRegainHealthEvent.RegainReason.REGEN) {
            e.setAmount(e.getAmount() * 0.25);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Tableau, couleurs, textes
    // ════════════════════════════════════════════════════════════

    private String nomEnCouleur(Player p) {
        Equipe e = arbitre == null ? null : arbitre.equipe(p.getUniqueId());
        String n = Msg.mini().escapeTags(p.getName());
        return e == null ? "<white>" + n + "</white>" : "<" + e.balise() + ">" + n + "</" + e.balise() + ">";
    }

    private String nomDe(@Nullable UUID id) {
        if (id == null) {
            return "<white>?</white>";
        }
        Participant part = partie.participant(id);
        String n = Msg.mini().escapeTags(part == null ? "?" : part.nom());
        Equipe e = arbitre == null ? null : arbitre.equipe(id);
        return e == null ? "<white>" + n + "</white>" : "<" + e.balise() + ">" + n + "</" + e.balise() + ">";
    }

    @Override
    public boolean compteLesStats() {
        return !solo;
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        Arbitre a = arbitre;
        if (a == null || solo) {
            return null;
        }
        return "<green>●</green> <white>" + presents(Equipe.ROUGE) + " contre " + presents(Equipe.BLEUE);
    }

    @Override
    public @Nullable String compteVivants(int vivants) {
        Arbitre a = arbitre;
        if (a == null || solo) {
            return null;
        }
        return presents(Equipe.ROUGE) + " contre " + presents(Equipe.BLEUE);
    }

    /**
     * Les joueurs encore là d'une équipe. Le cadre annonce « X abandonne. 2 contre 1. » avant de prévenir le jeu : celui
     * qui part est encore dans son équipe à ce moment, il ne doit pas être compté.
     */
    private int presents(Equipe e) {
        int n = 0;
        for (UUID id : arbitre.membres(e)) {
            Participant part = partie.participant(id);
            if (part != null && part.statut() != Participant.Statut.PARTI) {
                n++;
            }
        }
        return n;
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        if (debut < 0) {
            return null;
        }
        if (fini) {
            return "<gold>Partie terminée";
        }
        if (arbitre != null && arbitre.mortSubite()) {
            long fin = debut + (reglages.dureeMin() + reglages.mortSubiteMin()) * 60_000L;
            return "<red><bold>Mort subite</bold></red> <white>" + minutes(Math.max(0, fin - now) / 1000);
        }
        return "<#8ec5fc>Temps :</#8ec5fc> <white>" + minutes(Math.max(0, finReglementaire - now) / 1000);
    }

    static String minutes(long s) {
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        Arbitre a = arbitre;
        if (a == null) {
            return out;
        }
        long now = System.currentTimeMillis();
        out.add("");
        Equipe moi = a.equipe(viewer.getUniqueId());
        for (Equipe e : Arbitre.EQUIPES) {
            if (solo && e == Equipe.BLEUE) {
                out.add("<blue><bold>B</bold> Bleue</blue> " + etatCourt(e, now)
                        + (a.drapeau(e).lieu() == Arbitre.Lieu.BASE ? " <gray>(à voler)" : ""));
                continue;
            }
            out.add("<" + e.balise() + "><bold>" + e.lettre() + "</bold> " + e.nom() + "</" + e.balise() + "> <white>"
                    + a.score(e) + (solo ? "" : "<gray>/" + a.objectif()) + " " + etatCourt(e, now)
                    + (e == moi && !solo ? " <gray>(toi)" : ""));
        }
        out.add("");
        if (partie.participant(viewer.getUniqueId()) != null && moi != null) {
            if (reglages.classes()) {
                Classe c = classe(viewer);
                out.add("<gray>Classe : " + c.couleur() + c.nom());
            }
            Arbitre.Fiche f = a.fiche(viewer.getUniqueId());
            out.add("<gray>Captures <white>" + f.captures() + "</white>  Retours <white>" + f.retours()
                    + "</white>  Élim. <white>" + f.eliminations());
        }
        out.add("<gray>Carte : <white>" + plan.carte().nom());
        return out;
    }

    /** L'état d'un drapeau en quelques signes (tableau). */
    private String etatCourt(Equipe e, long now) {
        Arbitre.Drapeau d = arbitre.drapeau(e);
        return switch (d.lieu()) {
            case BASE -> "<green>⚑";
            case PORTE -> "<gold>⚑ volé";
            case SOL -> "<yellow>⚑ au sol " + (arbitre.avantRetour(e, now) + 999) / 1000 + " s";
        };
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        UUID id = viewer.getUniqueId();
        Arbitre a = arbitre;
        if (partie.participant(id) == null || a == null || debut < 0) {
            return null; // (une partie annulée pendant le compte à rebours n'a pas eu lieu : pas de bilan)
        }
        Arbitre.Fiche f = a.fiche(id);
        if (solo) {
            return "<gray>Entraînement terminé (" + TextUtil.count(f.captures(), "capture", "captures")
                    + ") : à toi les vraies parties !";
        }
        return bilan(f.captures(), f.retours(), f.eliminations());
    }

    /** « Tu as ramené 1 drapeau, renvoyé 2 drapeaux chez toi et éliminé 3 joueurs. » */
    static String bilan(int captures, int retours, int eliminations) {
        List<String> parts = new ArrayList<>();
        if (captures > 0) {
            parts.add("ramené <white>" + TextUtil.count(captures, "drapeau", "drapeaux") + "</white>");
        }
        if (retours > 0) {
            parts.add("renvoyé <white>" + TextUtil.count(retours, "fois", "fois") + "</white> ton drapeau chez toi");
        }
        if (eliminations > 0) {
            parts.add("éliminé <white>" + TextUtil.count(eliminations, "joueur", "joueurs") + "</white>");
        }
        if (parts.isEmpty()) {
            return "<gray>Pas de capture, de retour ni d'élimination cette fois : à la prochaine !";
        }
        return "<gray>Tu as " + Classement.liste(parts) + ".";
    }

    /** Les pseudos à la couleur de leur équipe (dans le tableau à part de chaque joueur de l'arène). */
    private void couleursDesPseudos() {
        Arbitre a = arbitre;
        for (Player viewer : partie.joueursDansLArene()) {
            Scoreboard sb = partie.cadre().tableau().scoreboard(viewer.getUniqueId());
            if (sb == null) {
                continue;
            }
            for (Equipe e : Arbitre.EQUIPES) {
                String nom = "dr_" + e.name().toLowerCase(java.util.Locale.ROOT);
                Team t = sb.getTeam(nom);
                if (t == null) {
                    t = sb.registerNewTeam(nom);
                    t.color(e.couleur());
                    t.prefix(Msg.mm("<" + e.balise() + "><bold>" + e.lettre() + "</bold> "));
                    t.setAllowFriendlyFire(false);
                    t.setCanSeeFriendlyInvisibles(true);
                }
                for (UUID id : a.membres(e)) {
                    Participant part = partie.participant(id);
                    if (part != null && part.statut() != Participant.Statut.PARTI && !t.hasEntry(part.nom())) {
                        t.addEntry(part.nom());
                    }
                }
            }
        }
    }

    /** Retire les équipes du jeu du tableau d'un joueur. */
    private void retirerEquipes(Player p) {
        Scoreboard sb = partie.cadre().tableau().scoreboard(p.getUniqueId());
        if (sb == null) {
            return;
        }
        for (Team t : List.copyOf(sb.getTeams())) {
            if (t.getName().startsWith("dr_")) {
                t.unregister();
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Fin : statistiques, nettoyage
    // ════════════════════════════════════════════════════════════

    @Override
    public void finir() {
        fini = true;
        retirerPerles(null);
        for (Equipe e : Arbitre.EQUIPES) {
            retirerSol(e);
        }
        for (Participant part : partie.participants()) {
            Player p = Bukkit.getPlayer(part.id());
            if (p != null) {
                retirerEquipes(p);
                if (partie.dansLArene(p)) {
                    p.setGlowing(false);
                }
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            retirerEquipes(p);
        }
        if (Espaces.isMiniJeux(partie.world())) {
            partie.world().removePluginChunkTickets(partie.cadre().plugin());
        }
        Cycle.Issue issue = partie.issue();
        if (!solo && debut >= 0 && arbitre != null && (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS)) {
            compterStats();
        }
    }

    /** Les statistiques de la Capture du drapeau (une vraie partie jouée jusqu'au bout seulement). */
    private void compterStats() {
        try {
            for (Map.Entry<UUID, Arbitre.Fiche> en : arbitre.fiches().entrySet()) {
                UUID id = en.getKey();
                Participant part = partie.participant(id);
                if (part == null) {
                    continue;
                }
                Arbitre.Fiche f = en.getValue();
                String k = "mj." + Drapeau.ID + ".";
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "captures", f.captures());
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "retours", f.retours());
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "vols", f.vols());
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "eliminations", f.eliminations());
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "morts", f.morts());
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Capture du drapeau : stats", t);
        }
    }

    @Override
    public void nettoyer() {
        for (UUID id : new ArrayList<>(barreVue.keySet())) {
            cacher(id, Bukkit.getPlayer(id));
        }
        for (UUID id : new ArrayList<>(heureVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.resetPlayerTime();
            }
        }
        heureVue.clear();
        Cycle.Issue issue = partie.issue();
        if (!solo && debut >= 0 && (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS)) {
            List<UUID> joueurs = new ArrayList<>();
            for (Player p : partie.joueursDansLArene()) {
                Participant part = partie.participant(p.getUniqueId());
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    joueurs.add(p.getUniqueId());
                }
            }
            if (!joueurs.isEmpty() && partie.cadre().plugin().isEnabled()) {
                Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> proposerRevanche(joueurs), 40);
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
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + Drapeau.ID + "'>"
                    + "<hover:show_text:'<gray>Rejoindre la file de la Capture du drapeau'><green>[Rejouer]</green>"
                    + "</hover></click>");
        }
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    // pour les tests et l'écouteur
    Partie partie() {
        return partie;
    }

    @Nullable Arbitre arbitre() {
        return arbitre;
    }

    Chantier chantier() {
        return chantier;
    }

    PlanDrapeau plan() {
        return plan;
    }
}
