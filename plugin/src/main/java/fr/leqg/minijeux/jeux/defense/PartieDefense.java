package fr.leqg.minijeux.jeux.defense;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Spider;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Vindicator;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Défense du QG (thread principal). Le cadre s'occupe de l'arène, du compte à rebours, des spectateurs et
 * de la fin ; ici : les vagues (apparitions, conduite des monstres, barricades, cœur du QG), les pièces, la boutique,
 * les portes, les joueurs à terre et relevés, le tableau, la barre de boss. Règle d'or : on ne touche un joueur
 * (inventaire, téléportation, effets, mode de jeu) que si la partie le voit dans son arène ({@link Partie#dansLArene}).
 * Les monstres ne cassent rien (le monde de l'arène interdit le « griefing »), ne lâchent rien, ne brûlent pas, ne
 * sortent pas de la carte : un monstre coincé est remis sur son chemin, puis retiré (il reviendra plus tard).
 */
final class PartieDefense extends Jeu {

    /** Étiquette des monstres de la Défense (pour les bancs de test et les commandes de l'admin). */
    static final String TAG_MONSTRE = "leqg_defense_monstre";

    /** Un monstre arrache les planches quand il est à moins de ce rayon (horizontal) du point devant la barricade. */
    static final double RAYON_CASSE = 1.9;
    /** On recloue accroupi à moins de ce rayon (horizontal) du milieu du trou. */
    static final double RAYON_RECLOUE = 2.6;
    /** On relève un copain accroupi à moins de ce rayon. */
    static final double RAYON_RELEVE = 2.2;
    /** Un monstre frappe le cœur du QG à moins de ce rayon (horizontal) de la balise. */
    static final double RAYON_COEUR = 2.4;
    /** Une planche reclouée accroupi toutes les … ms ; au clic droit, pas plus souvent que … */
    static final long CLOU_ACCROUPI_MS = 750;
    static final long CLOU_CLIC_MS = 400;
    /** Un monstre qui ne bouge plus pendant ce temps (sans rien faire) est coincé. */
    static final long COINCE_MS = 9000;
    /** Dégâts au cœur d'un creeper qui explose contre lui. */
    static final int CREEPER_AU_COEUR = 12;
    /** Vie rendue au cœur par l'achat « Soigner le cœur ». */
    static final int SOIN_COEUR = 25;
    /** La vie du joueur relevé (demi-cœurs). */
    static final double VIE_RELEVE = 8;
    /** Seul dans la partie : on se relève tout seul en ce temps-là, une fois par vague. */
    static final long RELEVE_SEUL_MS = 8000;
    /** La fête de la victoire, sur la carte, avant l'écran des résultats. */
    static final long FETE_MS = 7000;

    /** Ce que le jeu sait d'un monstre. */
    static final class Suivi {
        final Mob mob;
        final Monstre type;
        /** L'entrée d'où il vient (-1 : un boss, tombé dans le QG). */
        final int entree;
        boolean dedans;
        long prochainCoup;
        long dernierChemin;
        @Nullable Location ancre;
        long ancreT;
        int coince;
        boolean amorce;

        Suivi(Mob mob, Monstre type, int entree) {
            this.mob = mob;
            this.type = type;
            this.entree = entree;
            this.dedans = entree < 0;
        }
    }

    private final ReglagesDefense reglages;
    private final PlanDefense plan;
    private final SplittableRandom rng;
    private @Nullable Siege siege;
    private final Bourse bourse;
    private final Secours secours;
    private final Map<UUID, Boutique.Equipement> equipements = new HashMap<>();
    private final Barricade[] barricades;
    private final Set<Integer> ouvertes = new HashSet<>(Set.of(0));
    /** Les blocs des portes fermées : « x,y,z » → la salle. */
    private final Map<String, Integer> blocsDePorte = new HashMap<>();

    private final Map<UUID, Suivi> monstres = new HashMap<>();
    private @Nullable IronGolem golem;
    /** Le golem part à la fin de cette vague. */
    private int golemJusqua;
    private @Nullable Villager marchand;
    private @Nullable TextDisplay texteCoeur;
    private final TextDisplay[] textesBarricades;
    private final Map<Integer, TextDisplay> textesPortes = new HashMap<>();

    private final Map<UUID, Long> prochainClou = new HashMap<>();
    private final Map<UUID, Location> dernierPermis = new HashMap<>();
    /** Les affaires d'un joueur hors jeu (il les retrouve à la fin de la vague). */
    private final Map<UUID, ItemStack[]> sacs = new HashMap<>();
    /** Les joueurs à terre avec une trousse : quand ils se relèvent tout seuls. */
    private final Map<UUID, Long> trousses = new HashMap<>();
    private final Set<UUID> prets = new HashSet<>();
    private boolean presse;
    private final Map<UUID, Long> dernierAvis = new HashMap<>();
    private long dernierAvisCoeur;
    private long dernierAvisBreche;
    /** Les entrées d'où sortent les monstres de cette vague (une seule à la première, deux à la deuxième). */
    private List<Integer> entreesDeLaVague = List.of();
    /** L'entrée dont l'antre fait sortir le boss de cette vague (-1 : pas de boss). */
    private int entreeBoss = -1;
    /** Seul : ceux qui se relèvent tout seuls en ce moment, et ceux qui l'ont déjà fait cette vague. */
    private final Set<UUID> seul = new HashSet<>();
    private final Set<UUID> seulFait = new HashSet<>();
    /** L'étiquette « À terre » au-dessus d'un joueur à terre (vue des autres, à travers les murs). */
    private final Map<UUID, TextDisplay> etiquettesATerre = new HashMap<>();
    /** Le ravitaillement de la Réserve : la vague où chacun l'a pris. */
    private final Map<UUID, Integer> ravitailles = new HashMap<>();
    /** Les vagues tenues quand un joueur est parti (ses stats de vagues et de record s'arrêtent là). */
    private final Map<UUID, Integer> tenuesAuDepart = new HashMap<>();
    /** La fête de la victoire finit à ce moment (-1 : pas de fête). */
    private long fete = -1;

    private final BossBar barre = BossBar.bossBar(Msg.mm("<gold>Défense du QG"), 1f, BossBar.Color.GREEN,
            BossBar.Overlay.NOTCHED_10);
    private final BossBar barreBoss = BossBar.bossBar(Msg.mm("<dark_red>Boss"), 1f, BossBar.Color.PURPLE,
            BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> barreBossVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();

    private long debut = -1;
    private boolean fini;
    private long dernierAffichage;
    private int tick;

    PartieDefense(Partie partie, ReglagesDefense reglages, PlanDefense plan) {
        super(partie);
        this.reglages = reglages;
        this.plan = plan;
        this.rng = new SplittableRandom(partie.graine() ^ 0x5DEECE66DL);
        this.bourse = new Bourse(reglages.argentDepart());
        this.secours = new Secours(reglages.aTerreSec() * 1000L, reglages.releveSec() * 1000L);
        this.barricades = new Barricade[plan.entrees().size()];
        for (int i = 0; i < barricades.length; i++) {
            barricades[i] = new Barricade(plan.entrees().get(i).planches().size());
        }
        this.textesBarricades = new TextDisplay[barricades.length];
        for (int s = 1; s < plan.salles().size(); s++) {
            for (PlanDefense.Pose po : plan.salles().get(s).porte()) {
                blocsDePorte.put(cle(po.x(), po.y(), po.z()), s);
            }
        }
    }

    static String cle(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation : décor, marchand, étiquettes
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(plan.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            w.setViewDistance(8);
            int r = plan.rayonChunks();
            for (int cx = -r; cx <= r; cx++) {
                for (int cz = -r; cz <= r; cz++) {
                    w.addPluginChunkTicket(cx, cz, partie.cadre().plugin());
                }
            }
        }
        // les blocs à contenu (balise, feux de camp, tonneaux…) reposés par le monde : leur contenu est créé
        plan.maquette().pourChaque((x, y, z, etat) -> {
            String id = fr.leqg.minijeux.monde.maquette.Maquette.id(etat);
            if (id.endsWith("banner") || id.equals("beacon") || id.equals("chest") || id.endsWith("campfire")
                    || id.equals("barrel") || id.equals("lectern") || id.endsWith("_sign") || id.equals("decorated_pot")
                    || id.endsWith("shulker_box") || id.equals("bell")) {
                try {
                    w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData(etat.contains(":") ? etat : "minecraft:" + etat), false);
                } catch (IllegalArgumentException e) {
                    partie.cadre().plugin().getLogger().warning("[defense] bloc illisible : " + etat);
                }
            }
        });
        // le marchand du QG (immobile, invincible)
        PlanArene.Point m = plan.marchand();
        marchand = w.spawn(loc(m), Villager.class, false, v -> {
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setPersistent(false);
            v.setRemoveWhenFarAway(false);
            v.setCollidable(false);
            v.setProfession(Villager.Profession.WEAPONSMITH);
            v.setVillagerType(Villager.Type.PLAINS);
            v.customName(Msg.mm("<green><bold>Marchand du QG"));
            v.setCustomNameVisible(true);
        });
        // l'étiquette du cœur, haut au-dessus de la balise (on la lit de loin sans qu'elle cache le faisceau)
        texteCoeur = etiquette(w, new Location(w, plan.coeur().x() + 0.5, plan.coeur().y() + 4.0, plan.coeur().z() + 0.5),
                texteCoeur(), 1.6f);
        texteCoeur.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(0.85f, 0.85f, 0.85f), new AxisAngle4f()));
        for (int i = 0; i < barricades.length; i++) {
            textesBarricades[i] = etiquette(w, lieuBarricade(i), texteBarricade(i), 0.9f);
        }
        // le panneau d'une porte : à plat sur son linteau, petit, lisible de près seulement (pas à travers les murs)
        for (int s = 1; s < plan.salles().size(); s++) {
            PlanDefense.Salle salle = plan.salles().get(s);
            textesPortes.put(s, w.spawn(loc(salle.panneau()), TextDisplay.class, t -> {
                t.setBillboard(Display.Billboard.FIXED);
                t.setPersistent(false);
                t.setShadowed(true);
                t.setBackgroundColor(Color.fromARGB(190, 12, 12, 18));
                t.setAlignment(TextDisplay.TextAlignment.CENTER);
                t.setBrightness(new Display.Brightness(15, 15));
                t.setViewRange(0.2f);
                t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                        new Vector3f(0.5f, 0.5f, 0.5f), new AxisAngle4f()));
            }));
            textesPortes.get(s).text(Msg.mm(textePorte(s)));
        }
        for (int s = 0; s < plan.salles().size(); s++) {
            PlanDefense.Salle salle = plan.salles().get(s);
            PlanArene.Point coin = salle.coin();
            if (coin == null) {
                continue;
            }
            String texte = salle.bonus() == Boutique.Bonus.RESERVE
                    ? "<gold><bold>Ravitaillement</bold></gold>\n<gray>Clic droit à chaque répit"
                    : "<light_purple><bold>Coin des soins</bold>\n<gray>Reste ici pour te soigner";
            etiquette(w, new Location(w, coin.x(), coin.y() + 1.6, coin.z()), texte, 1.2f);
        }
        for (PlanArene.Point wg : plan.wagonnets()) {
            w.spawn(loc(wg), org.bukkit.entity.minecart.RideableMinecart.class, c -> {
                c.setPersistent(false);
                c.setInvulnerable(true);
                c.setSlowWhenEmpty(true);
                c.setMaxSpeed(0);
            });
        }
        for (PlanDefense.Enseigne en : plan.enseignes()) {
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

    private TextDisplay etiquette(World w, Location at, String texte, float vue) {
        return w.spawn(at, TextDisplay.class, t -> {
            t.text(Msg.mm(texte));
            t.setBillboard(Display.Billboard.CENTER);
            t.setPersistent(false);
            t.setShadowed(true);
            t.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(vue);
        });
    }

    private Location loc(PlanArene.Point p) {
        return new Location(partie.world(), p.x(), p.y(), p.z(), p.yaw(), p.pitch());
    }

    /** Le milieu du trou d'une barricade, au niveau des pieds. */
    private Location milieuTrou(int i) {
        PlanDefense.Boite o = plan.entrees().get(i).ouverture();
        return new Location(partie.world(), (o.x1() + o.x2() + 1) / 2.0, o.y1(), (o.z1() + o.z2() + 1) / 2.0);
    }

    /** L'étiquette d'une barricade : au-dessus du trou, un peu côté salle. */
    private Location lieuBarricade(int i) {
        PlanDefense.Entree en = plan.entrees().get(i);
        Location m = milieuTrou(i);
        double dx = en.dedans().x() - m.getX();
        double dz = en.dedans().z() - m.getZ();
        double n = Math.max(0.01, Math.hypot(dx, dz));
        return new Location(partie.world(), m.getX() + dx / n * 0.7, en.ouverture().y2() + 1.35, m.getZ() + dz / n * 0.7);
    }

    private String texteCoeur() {
        int c = siege == null ? reglages.coeurVie() : siege.coeur();
        int max = siege == null ? Siege.coeurMax(reglages.coeurVie(), Math.max(1, presents().size())) : siege.coeurMax();
        String couleur = c * 3 > max * 2 ? "<green>" : c * 3 > max ? "<yellow>" : "<red>";
        return "<aqua><bold>Cœur du QG</bold></aqua>\n" + couleur + "❤ " + c + "<gray>/" + max;
    }

    private String texteBarricade(int i) {
        Barricade b = barricades[i];
        PlanDefense.Entree en = plan.entrees().get(i);
        StringBuilder s = new StringBuilder();
        s.append(b.ouverte() ? "<red>" : b.entiere() ? "<green>" : "<yellow>");
        for (int k = 0; k < b.max(); k++) {
            if (k == b.planches()) {
                s.append("<dark_gray>");
            }
            s.append("▮");
        }
        String etat = b.ouverte() ? "\n<red>Ouverte ! Recloue-la (accroupi)" : "";
        if (!ouvertes.contains(en.salle())) {
            return "<gray>" + en.nom() + "\n<dark_gray>(salle fermée)";
        }
        return "<white>" + en.nom() + "\n" + s + etat;
    }

    /** Le panneau d'une porte, en deux lignes : la salle et son prix, puis ce qu'elle apporte. */
    private String textePorte(int s) {
        PlanDefense.Salle salle = plan.salles().get(s);
        String bonus = salle.bonus() == Boutique.Bonus.AUCUN ? "<gray>Clic droit sur la porte" : "<aqua>"
                + salle.bonus().court();
        return "<gold>🔒 <bold>" + salle.nom() + "</bold></gold> <gray>·</gray> <yellow>"
                + reglages.prixPorte(salle.prix()) + " pièces</yellow>\n" + bonus;
    }

    // ════════════════════════════════════════════════════════════
    //  Le départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        long now = System.currentTimeMillis();
        debut = now;
        siege = new Siege(reglages, Math.max(1, presents().size()), partie.graine(), now);
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part == null || part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            Partie.remettreAZero(p, GameMode.SURVIVAL);
            p.teleport(loc(pointDe(part)));
            equiper(p);
            p.getInventory().setItem(ObjetsDefense.CASE_PRET, ObjetsDefense.pret(false));
            p.getInventory().setHeldItemSlot(0);
            bourse.fiche(p.getUniqueId());
            dernierPermis.put(p.getUniqueId(), p.getLocation());
            if (!partie.cadre().tempsDuMonde()) {
                p.setPlayerTime(plan.heure(), false);
                heureVue.add(p.getUniqueId());
            }
        }
        annoncer("<gold>Défense du QG</gold> <gray>: carte <aqua>" + plan.carte().nom() + "</aqua>"
                + (reglages.sansFin() ? ", <white>sans fin</white> (bats ton record)" : ", <white>"
                + TextUtil.count(reglages.vagues(), "vague", "vagues") + "</white> à repousser") + ".");
        annoncer("<gray>Accroupis-toi près d'une barricade pour la <white>reclouer</white>, protège le <aqua>cœur"
                + "</aqua>, relève les copains à terre (accroupi à côté). <green>Émeraude</green> : la boutique.");
        for (Player p : partie.joueursDansLArene()) {
            if (partie.participant(p.getUniqueId()) != null) {
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.5f, 1.3f);
            }
        }
        // trois titres courts pendant la préparation, plutôt qu'un pavé dans le chat
        String[][] titres = {
                {"<aqua><bold>Défends le QG !", "<gray>Première vague dans " + duree(reglages.preparationSec())},
                {"<gold>Recloue les planches", "<gray>Accroupi tout près d'une barricade"},
                {"<aqua>Protège le cœur", "<gray>La balise au milieu du QG"},
                {"<green>Émeraude : la boutique", "<gray>Armes, armures, soins, portes"}};
        for (int k = 0; k < titres.length; k++) {
            String[] t = titres[k];
            Runnable r = () -> {
                if (partie.nettoyee() || partie.etat() != Cycle.Etat.EN_COURS || fini || siege == null
                        || siege.phase() != Siege.Phase.PREPARATION) {
                    return;
                }
                for (Player p : partie.joueursDansLArene()) {
                    if (partie.participant(p.getUniqueId()) != null) {
                        partie.cadre().msg().title(p, t[0], t[1], 5, 50, 10);
                    }
                }
            };
            if (k == 0) {
                r.run();
            } else if (partie.cadre().plugin().isEnabled()) {
                Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), r, 70L * k);
            }
        }
        afficherBarre(now);
    }

    /** Le point de départ d'un joueur (un par participant, en cercle autour du cœur). */
    private PlanArene.Point pointDe(Participant part) {
        List<PlanArene.Point> pts = plan.apparitions();
        return pts.get(Math.floorMod(part.numero(), pts.size()));
    }

    private Boutique.Equipement equipement(UUID id) {
        return equipements.computeIfAbsent(id, k -> new Boutique.Equipement());
    }

    /** Ses armes et son armure, d'après son équipement (le reste de son inventaire ne bouge pas). */
    private void equiper(Player p) {
        if (!partie.dansLArene(p)) {
            return;
        }
        ObjetsDefense.equiper(p.getInventory(), equipement(p.getUniqueId()));
    }

    /** Les participants encore là (pas partis). */
    private List<UUID> presents() {
        List<UUID> out = new ArrayList<>();
        for (Participant part : partie.participants()) {
            if (part.statut() != Participant.Statut.PARTI) {
                out.add(part.id());
            }
        }
        return out;
    }

    /** Ce joueur est debout et joue (en survie, dans l'arène). */
    private boolean debout(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.statut() != Participant.Statut.PARTI && partie.dansLArene(p)
                && p.getGameMode() == GameMode.SURVIVAL && secours.debout(p.getUniqueId()) && !p.isDead();
    }

    // ════════════════════════════════════════════════════════════
    //  La boucle (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        Siege s = siege;
        if (debut < 0 || s == null || fini || partie.etat() != Cycle.Etat.EN_COURS) {
            return;
        }
        tick++;
        List<UUID> presents = presents();
        s.joueurs(Math.max(1, presents.size()));
        for (Siege.Fait f : s.tick(now)) {
            traiter(f, now);
        }
        if (s.fini()) {
            return;
        }
        // les monstres
        if (s.phase() == Siege.Phase.VAGUE) {
            Monstre boss = s.bossAFaireVenir(now);
            if (boss != null) {
                faireVenirLeBoss(boss);
            } else if (s.bossAttendu()) {
                signalerLeBoss(s, now);
            }
            int capacite = Vagues.enMemeTemps(presents.size(), reglages.monstresMax());
            if (s.vague() == 1) {
                capacite = Math.min(capacite, Math.max(1, presents.size())); // un par un pour commencer
            }
            for (int k = 0; k < 2; k++) {
                Monstre m = s.aFaireApparaitre(now, capacite);
                if (m == null) {
                    break;
                }
                faireApparaitre(m);
            }
        }
        piloter(now);
        golem(now);
        // les joueurs
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part == null || part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            UUID id = p.getUniqueId();
            if (secours.aTerre(id)) {
                aTerre(p, now);
            } else if (debout(p)) {
                limiter(p);
                if (p.isSneaking()) {
                    reclouerAccroupi(p, now);
                }
                soigner(p);
            }
        }
        for (UUID id : secours.horsJeu(now, trousses::containsKey)) {
            sortir(id);
        }
        // plus personne debout (et pas de trousse qui relève) : le QG tombe
        if (!presents.isEmpty() && secours.debout(presents) == 0 && trousses.isEmpty() && fete < 0) {
            s.perdre();
            annoncer("<red><bold>Plus personne n'est debout :</bold></red> <gray>le QG est tombé à la vague <white>"
                    + s.vague() + "</white>.");
            son(Sound.ENTITY_WITHER_DEATH, 0.25f, 1.2f);
            return;
        }
        if (now - dernierAffichage >= 1000) {
            dernierAffichage = now;
            chaqueSeconde(now);
        }
    }

    private void traiter(Siege.Fait f, long now) {
        Siege s = siege;
        switch (f.quoi()) {
            case DECOMPTE -> {
                for (Player p : partie.joueursDansLArene()) {
                    if (f.valeur() <= 3) {
                        partie.cadre().msg().title(p, "<red>" + f.valeur(), "<gray>Vague " + f.vague(), 0, 22, 0);
                    }
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, f.valeur() <= 3 ? 1.4f : 1f);
                }
            }
            case VAGUE -> {
                prets.clear();
                presse = false;
                seulFait.clear();
                choisirLesEntrees(f.vague());
                Monstre boss = s.bossDeLaVague();
                String sous = boss != null ? "<dark_red>" + boss.nom() + " arrive !"
                        : "<gray>" + TextUtil.count(f.valeur(), "monstre", "monstres");
                boolean derniere = s.derniere();
                for (Player p : partie.joueursDansLArene()) {
                    String sousTitre = sous;
                    if (boss != null && entreeBoss >= 0) {
                        sousTitre = boss.couleur() + boss.nom() + " <gray>arrive par <white>"
                                + plan.entrees().get(entreeBoss).nom();
                    }
                    partie.cadre().msg().title(p, (derniere ? "<gold><bold>Dernière vague !" : "<red><bold>Vague "
                            + f.vague()), sousTitre, 5, 45, 10);
                    p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.8f, boss != null ? 0.8f : 1f);
                    if (partie.participant(p.getUniqueId()) != null && "pret".equals(ObjetsDefense.role(
                            p.getInventory().getItem(ObjetsDefense.CASE_PRET)))) {
                        p.getInventory().setItem(ObjetsDefense.CASE_PRET, null);
                    }
                }
                annoncer("<red><bold>Vague " + f.vague() + "</bold></red> <gray>: " + TextUtil.count(f.valeur(),
                        "monstre arrive", "monstres arrivent") + (boss != null ? ", dont " + boss.couleur()
                        + "<bold>" + boss.nomDansLaPhrase() + "</bold>" : "") + ".");
                if (boss != null && entreeBoss >= 0) {
                    annoncer(boss.couleur() + "<bold>" + boss.nom() + "</bold> <gray>arrive par <white>"
                            + plan.entrees().get(entreeBoss).nom() + "</white> dans <white>"
                            + (Siege.BOSS_APRES_MS / 1000) + " s</white> !");
                }
            }
            case FIN_VAGUE -> {
                int prime = f.valeur();
                for (UUID id : presents()) {
                    bourse.gagner(id, prime);
                }
                revenirTous();
                if (golem != null && golemJusqua <= f.vague()) {
                    golem.remove();
                    golem = null;
                    annoncer("<gray>Le golem du QG repart se reposer.");
                }
                boolean victoire = s.phase() == Siege.Phase.GAGNE;
                for (Player p : partie.joueursDansLArene()) {
                    if (!victoire) {
                        partie.cadre().msg().title(p, "<green>Vague " + f.vague() + " repoussée !",
                                "<gold>+" + prime + " pièces <gray>· la suivante dans " + duree(reglages.repitSec()), 5,
                                50, 10);
                    }
                    p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.5f, 1.2f);
                    Participant part = partie.participant(p.getUniqueId());
                    if (!victoire && part != null && part.statut() != Participant.Statut.PARTI
                            && p.getGameMode() == GameMode.SURVIVAL) {
                        p.getInventory().setItem(ObjetsDefense.CASE_PRET, ObjetsDefense.pret(false));
                    }
                }
                if (!victoire) {
                    annoncer("<green>Vague " + f.vague() + " repoussée !</green> <gray>Chacun gagne <gold>" + prime
                            + " pièces</gold>, le cœur reprend des forces (<aqua>❤ " + s.coeur() + "</aqua>). Boutique,"
                            + " portes, barricades : la vague " + (f.vague() + 1) + " arrive dans "
                            + duree(reglages.repitSec()) + ".");
                }
                for (int i = 0; i < barricades.length; i++) {
                    rafraichirBarricade(i);
                }
                rafraichirCoeur();
            }
            case VICTOIRE -> feter(now);
            default -> {
            }
        }
    }

    /** À la fin d'une vague : ceux à terre se relèvent, ceux hors jeu reviennent avec leurs affaires ; tous soignés. */
    private void revenirTous() {
        trousses.clear();
        seul.clear();
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            UUID id = part.id();
            boolean etaitDebout = secours.debout(id);
            secours.relever(id);
            Player p = Bukkit.getPlayer(id);
            if (p == null || !partie.dansLArene(p)) {
                continue;
            }
            if (p.getGameMode() == GameMode.SPECTATOR) {
                Partie.remettreAZero(p, GameMode.SURVIVAL);
                p.teleport(loc(pointDe(part)));
                ItemStack[] sac = sacs.remove(id);
                if (sac != null) {
                    p.getInventory().setContents(sac);
                }
                equiper(p);
                partie.cadre().msg().title(p, "<green>De retour !", "<gray>Tu reprends la défense", 0, 30, 10);
            } else if (!etaitDebout) {
                finATerre(p);
            }
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            p.setHealth(max == null ? 20 : max.getValue());
            p.setFoodLevel(20);
            dernierPermis.put(id, p.getLocation());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les monstres
    // ════════════════════════════════════════════════════════════

    /**
     * Les entrées de la vague {@code n} : une seule à la première, deux à la deuxième (on apprend le jeu), puis toutes ;
     * le boss sort de l'antre de l'une d'elles.
     */
    private void choisirLesEntrees(int n) {
        List<Integer> actives = new ArrayList<>(plan.entreesActives(ouvertes));
        for (int i = actives.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            Integer t = actives.get(i);
            actives.set(i, actives.get(j));
            actives.set(j, t);
        }
        int k = Vagues.entrees(n, actives.size());
        entreesDeLaVague = List.copyOf(actives.subList(0, Math.min(k, actives.size())));
        Siege s = siege;
        entreeBoss = s != null && s.bossDeLaVague() != null && !actives.isEmpty() ? actives.getFirst() : -1;
    }

    private void faireApparaitre(Monstre type) {
        List<Integer> actives = plan.entreesActives(ouvertes);
        if (actives.isEmpty()) {
            siege.retire(type);
            return;
        }
        List<Integer> choix = new ArrayList<>();
        for (int e : entreesDeLaVague) {
            if (actives.contains(e)) {
                choix.add(e);
            }
        }
        if (choix.isEmpty()) {
            choix = actives;
        }
        int e = choix.get(rng.nextInt(choix.size()));
        PlanArene.Point a = plan.entrees().get(e).apparition();
        Location at = new Location(partie.world(), a.x() + rng.nextDouble(-0.4, 0.4), a.y(), a.z()
                + rng.nextDouble(-0.4, 0.4), a.yaw(), 0f);
        Mob m = creer(type, at);
        if (m == null) {
            siege.retire(type);
            return;
        }
        monstres.put(m.getUniqueId(), new Suivi(m, type, e));
        partie.world().spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 1, 0), 8, 0.3, 0.5, 0.3, 0.01);
    }

    /** L'antre du boss qui va sortir : une colonne de fumée et d'étincelles, un grondement. */
    private void signalerLeBoss(Siege s, long now) {
        if (entreeBoss < 0) {
            return;
        }
        PlanArene.Point a = plan.entrees().get(entreeBoss).apparition();
        World w = partie.world();
        Location bas = new Location(w, a.x(), a.y(), a.z());
        for (int k = 0; k < 12; k++) {
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, bas.clone().add(0, 0.5 + k * 1.1, 0), 3, 0.35, 0.3, 0.35, 0.01);
        }
        w.spawnParticle(Particle.LARGE_SMOKE, bas.clone().add(0, 1, 0), 6, 0.6, 0.6, 0.6, 0.02);
        if (tick % 4 == 0) {
            w.playSound(bas, Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.6f);
            long sec = s.secondesAvantBoss(now);
            Monstre boss = s.bossDeLaVague();
            if (boss != null && sec > 0) {
                for (Player p : partie.joueursDansLArene()) {
                    partie.cadre().msg().actionBar(p, boss.couleur() + "<bold>" + boss.nom() + "</bold> <gray>sort de "
                            + "son antre dans <white>" + sec + " s</white> · " + plan.entrees().get(entreeBoss).nom());
                }
            }
        }
    }

    /** Le boss sort de son antre (devant l'entrée annoncée) et marche vers le QG comme les autres. */
    private void faireVenirLeBoss(Monstre type) {
        int e = entreeBoss;
        List<Integer> actives = plan.entreesActives(ouvertes);
        if (e < 0 || !actives.contains(e)) {
            e = actives.isEmpty() ? -1 : actives.getFirst();
        }
        Location at;
        if (e < 0) {
            at = loc(plan.boss());
        } else {
            PlanArene.Point a = plan.entrees().get(e).apparition();
            at = new Location(partie.world(), a.x(), a.y(), a.z(), a.yaw(), 0f);
        }
        Mob m = creer(type, at);
        if (m == null) {
            siege.retire(type);
            return;
        }
        Suivi s = new Suivi(m, type, e);
        monstres.put(m.getUniqueId(), s);
        World w = partie.world();
        w.strikeLightningEffect(at);
        w.spawnParticle(Particle.EXPLOSION, at.clone().add(0, 1, 0), 3, 0.5, 0.5, 0.5, 0);
        String par = e < 0 ? "" : " <gray>par <white>" + plan.entrees().get(e).nom() + "</white>";
        annoncer(type.couleur() + "<bold>" + type.nom() + "</bold> <gray>sort de son antre" + par + " !");
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, type.couleur() + "<bold>" + type.nom(), "<gray>" + type.pronom() + " arrive"
                    + (e < 0 ? "" : " par <white>" + plan.entrees().get(e).nom()) + " <gray>: tous ensemble !", 0, 40,
                    10);
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.35f, 1.1f);
        }
    }

    /** Crée un monstre (sans équipement au hasard, sans bébé ni cavalier), réglé pour la vague. */
    private @Nullable Mob creer(Monstre type, Location at) {
        Siege s = siege;
        int n = s == null ? 1 : Math.max(1, s.vague());
        int joueurs = s == null ? 1 : s.joueurs();
        Class<? extends Mob> classe = switch (type) {
            case ZOMBIE -> Zombie.class;
            case SQUELETTE, ROI -> Skeleton.class;
            case ARAIGNEE -> Spider.class;
            case CREEPER -> Creeper.class;
            case COSTAUD -> Husk.class;
            case BRUTE -> Vindicator.class;
            case BOURREAU -> WitherSkeleton.class;
        };
        try {
            return partie.world().spawn(at, classe, false, m -> {
                m.setPersistent(false);
                m.setRemoveWhenFarAway(false);
                m.setCanPickupItems(false);
                m.addScoreboardTag(TAG_MONSTRE);
                regler(m, Attribute.MAX_HEALTH, Vagues.vie(type, n, joueurs, reglages.difficulte()));
                AttributeInstance vie = m.getAttribute(Attribute.MAX_HEALTH);
                if (vie != null) {
                    m.setHealth(vie.getValue());
                }
                regler(m, Attribute.ATTACK_DAMAGE, Vagues.degats(type, n, reglages.difficulte()));
                regler(m, Attribute.MOVEMENT_SPEED, Vagues.vitesse(type, n));
                regler(m, Attribute.FOLLOW_RANGE, 32);
                if (type.taille() != 1.0) {
                    regler(m, Attribute.SCALE, type.taille());
                }
                if (type.boss()) {
                    regler(m, Attribute.KNOCKBACK_RESISTANCE, 0.8);
                    m.customName(Msg.mm(type.couleur() + "<bold>" + type.nom()));
                    m.setCustomNameVisible(true);
                }
                if (m instanceof Zombie z) {
                    z.setShouldBurnInDay(false);
                    z.setCanBreakDoors(false);
                    z.setAdult();
                }
                if (m instanceof AbstractSkeleton sk) {
                    sk.setShouldBurnInDay(false);
                }
                EntityEquipment eq = m.getEquipment();
                if (eq != null) {
                    switch (type) {
                        case SQUELETTE -> eq.setItemInMainHand(ItemStack.of(Material.BOW));
                        case COSTAUD -> eq.setHelmet(ItemStack.of(Material.IRON_HELMET));
                        case BRUTE -> eq.setItemInMainHand(ItemStack.of(Material.IRON_AXE));
                        case BOURREAU -> eq.setItemInMainHand(ItemStack.of(Material.STONE_SWORD));
                        case ROI -> {
                            eq.setItemInMainHand(ItemStack.of(Material.IRON_SWORD));
                            eq.setHelmet(ItemStack.of(Material.GOLDEN_HELMET));
                            eq.setChestplate(ItemStack.of(Material.GOLDEN_CHESTPLATE));
                        }
                        default -> {
                        }
                    }
                    eq.setItemInMainHandDropChance(0f);
                    eq.setItemInOffHandDropChance(0f);
                    eq.setHelmetDropChance(0f);
                    eq.setChestplateDropChance(0f);
                    eq.setLeggingsDropChance(0f);
                    eq.setBootsDropChance(0f);
                }
                sansFlanerie(m);
            });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "Défense du QG : monstre impossible à créer", t);
            return null;
        }
    }

    private static void regler(Mob m, Attribute a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) {
            i.setBaseValue(v);
        }
    }

    /** Retire les envies de promenade du monstre (il suit le chemin que le jeu lui donne). */
    private static void sansFlanerie(Mob m) {
        try {
            var goals = Bukkit.getMobGoals();
            for (var g : List.copyOf(goals.getAllGoals(m))) {
                String k = g.getKey().getNamespacedKey().getKey();
                if (k.contains("stroll") || k.contains("village") || k.contains("restriction")) {
                    goals.removeGoal(m, g);
                }
            }
        } catch (Throwable ignored) {
            // sans l'API des envies, le jeu le reconduit quand même sur son chemin
        }
    }

    /** Conduit chaque monstre : vers sa barricade, l'arracher, entrer, s'en prendre aux joueurs ou au cœur. */
    private void piloter(long now) {
        Location coeur = centreCoeur();
        // une copie : un monstre coincé trop longtemps est retiré en chemin ({@link #coince}), sans casser la boucle
        for (Suivi s : List.copyOf(monstres.values())) {
            if (monstres.get(s.mob.getUniqueId()) != s) {
                continue; // déjà retiré (mort entre-temps)
            }
            Mob m = s.mob;
            if (!m.isValid()) {
                monstres.remove(m.getUniqueId());
                if (!m.isDead()) {
                    siege.retire(s.type);
                } else {
                    siege.mort(s.type); // mort sans que l'écouteur le voie (ne devrait pas arriver)
                }
                continue;
            }
            Location l = m.getLocation();
            if (!plan.limite().contient(l.getX(), l.getY(), l.getZ()) || l.getY() < plan.yVide()) {
                monstres.remove(m.getUniqueId());
                m.remove();
                siege.retire(s.type);
                continue;
            }
            if (!s.dedans) {
                if (plan.salleDe(l.getX(), l.getY() + 0.1, l.getZ()) >= 0) {
                    s.dedans = true;
                    s.coince = 0;
                    s.ancre = null;
                }
            }
            if (!s.dedans && s.entree >= 0) {
                dehors(s, l, now);
            } else {
                dedans(s, l, coeur, now);
            }
        }
    }

    private void dehors(Suivi s, Location l, long now) {
        Mob m = s.mob;
        PlanDefense.Entree en = plan.entrees().get(s.entree);
        Barricade b = barricades[s.entree];
        if (!b.ouverte()) {
            if (m.getTarget() != null) {
                m.setTarget(null);
            }
            Location devant = loc(en.dehors());
            double dy = l.getY() - devant.getY();
            if (horizontal(l, devant) <= RAYON_CASSE && dy > -1.5 && dy < 2.5) {
                m.getPathfinder().stopPathfinding();
                m.lookAt(milieuTrou(s.entree).add(0, 1.2, 0));
                ancrer(s, l, now);
                long casse = Vagues.casseMs(s.type, siege == null ? 1 : siege.vague());
                if (s.prochainCoup == 0) {
                    s.prochainCoup = now + casse; // il vient d'arriver : le premier coup prend du temps
                } else if (now >= s.prochainCoup) {
                    s.prochainCoup = now + casse;
                    arracher(s.entree, m);
                }
            } else {
                if (now - s.dernierChemin > 1500 || !m.getPathfinder().hasPath()) {
                    m.getPathfinder().moveTo(devant, 1.0);
                    s.dernierChemin = now;
                }
                coince(s, l, now);
            }
            return;
        }
        // la barricade est ouverte : un joueur tout près, sinon on entre
        LivingEntity t = m.getTarget();
        if (t != null && !cibleValide(t)) {
            m.setTarget(null);
            t = null;
        }
        if (t == null) {
            t = cibler(s, l, 6);
        }
        if (t != null) {
            if (l.distanceSquared(t.getLocation()) < 9) {
                ancrer(s, l, now);
            } else {
                coince(s, l, now);
            }
            return;
        }
        if (now - s.dernierChemin > 1500 || !m.getPathfinder().hasPath()) {
            m.getPathfinder().moveTo(loc(en.dedans()), 1.0);
            s.dernierChemin = now;
        }
        coince(s, l, now);
    }

    private void dedans(Suivi s, Location l, Location coeur, long now) {
        Mob m = s.mob;
        LivingEntity t = m.getTarget();
        if (t != null && !cibleValide(t)) {
            m.setTarget(null);
            t = null;
        }
        if (t == null) {
            t = cibler(s, l, s.type.boss() ? 48 : 24); // un boss s'en prend d'abord aux joueurs
        }
        if (t != null) {
            if (l.distanceSquared(t.getLocation()) < 9) {
                ancrer(s, l, now);
            } else {
                coince(s, l, now);
            }
            return;
        }
        double dy = l.getY() - coeur.getY();
        if (horizontal(l, coeur) <= RAYON_COEUR && dy > -1.5 && dy < 3) {
            m.getPathfinder().stopPathfinding();
            m.lookAt(coeur.clone().add(0, 0.5, 0));
            ancrer(s, l, now);
            if (m instanceof Creeper c) {
                if (!c.isIgnited()) {
                    s.amorce = true;
                    c.ignite();
                }
            } else if (now >= s.prochainCoup) {
                s.prochainCoup = now + Monstre.COUP_AU_COEUR_MS;
                m.swingMainHand();
                toucherCoeur(s.type.degatsAuCoeur(siege == null ? 1 : siege.vague()));
            }
            return;
        }
        if (now - s.dernierChemin > 1500 || !m.getPathfinder().hasPath()) {
            m.getPathfinder().moveTo(coteDuCoeur(l), 1.0);
            s.dernierChemin = now;
        }
        coince(s, l, now);
    }

    /** Le milieu de la balise du cœur. */
    private Location centreCoeur() {
        PlanDefense.Bloc c = plan.coeur();
        return new Location(partie.world(), c.x() + 0.5, c.y(), c.z() + 0.5);
    }

    /** Le côté du cœur le plus proche du monstre (on ne marche pas jusque dans la balise). */
    private Location coteDuCoeur(Location l) {
        Location c = centreCoeur();
        double dx = l.getX() - c.getX();
        double dz = l.getZ() - c.getZ();
        if (Math.abs(dx) > Math.abs(dz)) {
            return c.clone().add(Math.signum(dx) * 2, 0, 0);
        }
        return c.clone().add(0, 0, Math.signum(dz == 0 ? 1 : dz) * 2);
    }

    static double horizontal(Location a, Location b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** Le monstre fait ce qu'il doit (il frappe, il arrache) : il n'est pas coincé. */
    private static void ancrer(Suivi s, Location l, long now) {
        s.ancre = l;
        s.ancreT = now;
    }

    /** Le monstre devrait avancer : s'il reste sur place trop longtemps, il est coincé. */
    private void coince(Suivi s, Location l, long now) {
        if (s.ancre == null || s.ancre.getWorld() != l.getWorld() || s.ancre.distanceSquared(l) > 1.44) {
            ancrer(s, l, now);
            return;
        }
        if (now - s.ancreT < COINCE_MS) {
            return;
        }
        s.coince++;
        ancrer(s, l, now);
        if (s.coince >= 4) {
            monstres.remove(s.mob.getUniqueId());
            s.mob.remove();
            siege.retire(s.type);
            return;
        }
        // remis sur son chemin
        Location vers;
        if (s.entree < 0) {
            vers = loc(plan.boss());
        } else {
            PlanDefense.Entree en = plan.entrees().get(s.entree);
            vers = loc(!s.dedans && !barricades[s.entree].ouverte() ? en.dehors() : en.dedans());
        }
        s.mob.getPathfinder().stopPathfinding();
        s.mob.teleport(vers);
        s.dernierChemin = 0;
    }

    /** La cible la plus proche (joueur debout ou golem) à moins de {@code rayon}, donnée au monstre. */
    private @Nullable LivingEntity cibler(Suivi s, Location l, double rayon) {
        LivingEntity best = null;
        double bd = rayon * rayon;
        for (Player p : partie.joueursDansLArene()) {
            if (!debout(p)) {
                continue;
            }
            double d = p.getLocation().distanceSquared(l);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        IronGolem g = golem;
        if (g != null && g.isValid() && g.getLocation().distanceSquared(l) < bd) {
            best = g;
        }
        if (best != null) {
            s.mob.setTarget(best);
            if (s.mob.getTarget() != best) {
                return null;
            }
        }
        return best;
    }

    /** Une cible que nos monstres ont le droit de poursuivre : un joueur debout de la partie, ou le golem. */
    boolean cibleValide(@Nullable Entity t) {
        if (t instanceof Player p) {
            return debout(p);
        }
        return t != null && t == golem && t.isValid();
    }

    /** Un monstre veut prendre une cible (écouteur) : seulement un joueur debout ou le golem, et pas à travers le mur. */
    void cible(EntityTargetEvent event) {
        Suivi s = monstres.get(event.getEntity().getUniqueId());
        if (s == null) {
            if (event.getEntity() instanceof Mob && !(event.getEntity() instanceof IronGolem)) {
                event.setCancelled(true); // une créature qui n'est pas à nous ne chasse personne
            }
            return;
        }
        Entity t = event.getTarget();
        if (t == null) {
            return;
        }
        if (!cibleValide(t)) {
            event.setCancelled(true);
            return;
        }
        if (!s.dedans && s.entree >= 0) {
            boolean ouverte = barricades[s.entree].ouverte();
            if (!ouverte || t.getLocation().distanceSquared(s.mob.getLocation()) > 36) {
                event.setCancelled(true);
            }
        }
    }

    /** Un monstre arrache une planche. */
    private void arracher(int i, Mob m) {
        Barricade b = barricades[i];
        int k = b.arracher();
        if (k < 0) {
            return;
        }
        PlanDefense.Pose po = plan.entrees().get(i).planches().get(k);
        Block bl = partie.world().getBlockAt(po.x(), po.y(), po.z());
        bl.setType(Material.AIR, false);
        World w = partie.world();
        Location c = bl.getLocation().add(0.5, 0.5, 0.5);
        w.spawnParticle(Particle.BLOCK, c, 14, 0.3, 0.3, 0.3, 0, Bukkit.createBlockData(Material.OAK_PLANKS));
        w.playSound(c, b.ouverte() ? Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR : Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR,
                0.7f, 0.9f + rng.nextFloat() * 0.2f);
        m.swingMainHand();
        rafraichirBarricade(i);
        if (b.ouverte()) {
            long now = System.currentTimeMillis();
            if (now - dernierAvisBreche > 3000) {
                dernierAvisBreche = now;
                String nom = plan.entrees().get(i).nom();
                for (Player p : partie.joueursDansLArene()) {
                    partie.cadre().msg().actionBar(p, "<red>Brèche : " + nom + " est ouverte !");
                }
            }
        }
    }

    private void rafraichirBarricade(int i) {
        TextDisplay t = textesBarricades[i];
        if (t != null && t.isValid()) {
            t.text(Msg.mm(texteBarricade(i)));
        }
    }

    private void rafraichirCoeur() {
        if (texteCoeur != null && texteCoeur.isValid()) {
            texteCoeur.text(Msg.mm(texteCoeur()));
        }
    }

    /** Le cœur prend un coup. */
    private void toucherCoeur(int degats) {
        Siege s = siege;
        if (s == null || s.fini()) {
            return;
        }
        boolean detruit = s.toucherCoeur(degats);
        rafraichirCoeur();
        Location c = centreCoeur().add(0, 0.6, 0);
        World w = partie.world();
        w.spawnParticle(Particle.DAMAGE_INDICATOR, c, 4, 0.4, 0.3, 0.4, 0.05);
        w.playSound(c, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.9f, 0.6f);
        long now = System.currentTimeMillis();
        if (detruit) {
            w.spawnParticle(Particle.EXPLOSION_EMITTER, c, 1);
            w.playSound(c, Sound.BLOCK_BEACON_DEACTIVATE, 1.5f, 0.7f);
            partie.world().getBlockAt(plan.coeur().x(), plan.coeur().y(), plan.coeur().z()).setType(Material.AIR, false);
            annoncer("<red><bold>Le cœur du QG est détruit !</bold></red> <gray>Le QG tombe à la vague <white>"
                    + s.vague() + "</white>.");
            return;
        }
        if (now - dernierAvisCoeur > 4000) {
            dernierAvisCoeur = now;
            for (Player p : partie.joueursDansLArene()) {
                partie.cadre().msg().title(p, "", "<red>Le cœur du QG est attaqué ! <gray>(❤ " + s.coeur() + ")", 0, 30,
                        10);
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 0.6f, 0.6f);
            }
        }
    }

    /** Un monstre est mort (écouteur) : la prime à celui qui l'a abattu. */
    void mortMonstre(LivingEntity e, @Nullable Player tueur) {
        if (e == golem) {
            golem = null;
            annoncer("<gray>Le golem du QG est tombé au combat.");
            return;
        }
        Suivi s = monstres.remove(e.getUniqueId());
        if (s == null || siege == null) {
            return;
        }
        siege.mort(s.type);
        if (tueur != null && debout(tueur)) {
            UUID id = tueur.getUniqueId();
            bourse.tue(id, s.type);
            partie.cadre().msg().actionBar(tueur, "<gold>+" + s.type.prime() + " pièces <gray>(" + s.type.nom()
                    + ")");
            tueur.playSound(tueur.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
        }
        if (s.type.boss()) {
            for (UUID id : presents()) {
                if (tueur == null || !id.equals(tueur.getUniqueId())) {
                    bourse.gagner(id, Bourse.BOSS_AUX_AUTRES);
                }
            }
            String qui = tueur != null && partie.participant(tueur.getUniqueId()) != null
                    ? Msg.mini().escapeTags(tueur.getName()) + " <gray>abat" : "<gray>Vous abattez";
            annoncer("<gold>" + qui + " <dark_red>" + s.type.nomDansLaPhrase() + "</dark_red> <gray>! Chacun gagne <gold>"
                    + Bourse.BOSS_AUX_AUTRES + " pièces</gold>.");
            for (Player p : partie.joueursDansLArene()) {
                partie.cadre().msg().title(p, "<gold>" + s.type.vaincu(), "", 0, 40, 10);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_DEATH, 0.25f, 1.6f);
            }
            fusees(e.getLocation(), 4);
        }
    }

    /** Un creeper explose (écouteur) : contre le cœur, il l'abîme. Il compte comme abattu (sans prime). */
    void explose(Entity e) {
        Suivi s = monstres.remove(e.getUniqueId());
        if (s == null || siege == null) {
            return;
        }
        siege.mort(s.type);
        Location c = centreCoeur();
        double dy = e.getLocation().getY() - c.getY();
        if (horizontal(e.getLocation(), c) <= RAYON_COEUR + 1 && dy > -2 && dy < 3) {
            toucherCoeur(CREEPER_AU_COEUR);
        }
    }

    boolean estMonstre(Entity e) {
        return monstres.containsKey(e.getUniqueId());
    }

    boolean estGolem(Entity e) {
        return e == golem;
    }

    // ════════════════════════════════════════════════════════════
    //  Le golem du QG
    // ════════════════════════════════════════════════════════════

    private void invoquerGolem() {
        if (golem != null && golem.isValid()) {
            return;
        }
        Location at = coteDuCoeur(loc(plan.marchand()));
        golem = partie.world().spawn(at, IronGolem.class, false, g -> {
            g.setPlayerCreated(true);
            g.setPersistent(false);
            g.setRemoveWhenFarAway(false);
            g.customName(Msg.mm("<aqua>Golem du QG"));
            g.setCustomNameVisible(true);
        });
        Siege s = siege;
        int v = s == null ? 0 : s.vague();
        golemJusqua = s != null && s.phase() == Siege.Phase.VAGUE ? v + 1 : v + 1;
        partie.world().spawnParticle(Particle.HAPPY_VILLAGER, at.clone().add(0, 1.5, 0), 20, 0.6, 1, 0.6, 0);
    }

    private void golem(long now) {
        IronGolem g = golem;
        if (g == null) {
            return;
        }
        if (!g.isValid()) {
            golem = null;
            return;
        }
        Location l = g.getLocation();
        if (!plan.permisAuJoueur(l.getX(), l.getY() + 0.1, l.getZ(), ouvertes) && tick % 8 == 0) {
            g.getPathfinder().stopPathfinding();
            g.teleport(coteDuCoeur(loc(plan.marchand())));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les joueurs : limites, soins, barricades, à terre
    // ════════════════════════════════════════════════════════════

    /** Un joueur debout ne sort pas des salles ouvertes (ni par une brèche, ni dans une salle fermée). */
    private void limiter(Player p) {
        Location l = p.getLocation();
        if (plan.permisAuJoueur(l.getX(), l.getY() + 0.1, l.getZ(), ouvertes)) {
            dernierPermis.put(p.getUniqueId(), l);
            return;
        }
        Location avant = dernierPermis.get(p.getUniqueId());
        Participant part = partie.participant(p.getUniqueId());
        if (avant == null || avant.getWorld() != l.getWorld()) {
            avant = part == null ? loc(plan.apparitions().getFirst()) : loc(pointDe(part));
        }
        Location retour = avant.clone();
        retour.setYaw(l.getYaw());
        retour.setPitch(l.getPitch());
        p.teleport(retour);
        avis(p, "<red>Reste dans le QG : les monstres sont dehors !");
    }

    private void avis(Player p, String texte) {
        long now = System.currentTimeMillis();
        Long avant = dernierAvis.get(p.getUniqueId());
        if (avant == null || now - avant > 2000) {
            dernierAvis.put(p.getUniqueId(), now);
            partie.cadre().msg().actionBar(p, texte);
        }
    }

    /** Le coin des soins de l'Infirmerie (une fois ouverte). */
    private void soigner(Player p) {
        for (int s : ouvertes) {
            PlanArene.Point coin = plan.salles().get(s).coin();
            if (coin == null || plan.salles().get(s).bonus() != Boutique.Bonus.INFIRMERIE) {
                continue;
            }
            Location c = loc(coin);
            if (horizontal(p.getLocation(), c) <= 2.5 && Math.abs(p.getY() - c.getY()) < 2.5) {
                PotionEffect r = p.getPotionEffect(PotionEffectType.REGENERATION);
                if (r == null || r.getDuration() < 30) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 1, true, true, true));
                }
                if (tick % 4 == 0) {
                    p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2, 0), 1, 0.3, 0.2, 0.3, 0);
                }
            }
        }
    }

    /** La barricade la plus proche de ce joueur, à portée de clou (ou -1). */
    private int barricadeProche(Location l, double rayon) {
        int best = -1;
        double bd = rayon;
        for (int i = 0; i < barricades.length; i++) {
            PlanDefense.Entree en = plan.entrees().get(i);
            if (!ouvertes.contains(en.salle()) || barricades[i].entiere()) {
                continue;
            }
            Location m = milieuTrou(i);
            double dy = l.getY() - m.getY();
            double d = horizontal(l, m);
            if (d <= bd && dy > -2 && dy < 2.5) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    private void reclouerAccroupi(Player p, long now) {
        int i = barricadeProche(p.getLocation(), RAYON_RECLOUE);
        if (i < 0) {
            return;
        }
        Long quand = prochainClou.get(p.getUniqueId());
        if (quand != null && now < quand) {
            return;
        }
        prochainClou.put(p.getUniqueId(), now + (bonusOuverts().contains(Boutique.Bonus.RESERVE) ? CLOU_ACCROUPI_MS / 2
                : CLOU_ACCROUPI_MS));
        reclouer(p, i);
    }

    /** Recloue la planche suivante de la barricade {@code i} (si aucun monstre n'est dans son trou). */
    private void reclouer(Player p, int i) {
        Barricade b = barricades[i];
        if (b.entiere()) {
            return;
        }
        PlanDefense.Pose po = plan.entrees().get(i).planches().get(b.planches());
        Location c = new Location(partie.world(), po.x() + 0.5, po.y() + 0.5, po.z() + 0.5);
        Entity gene = dansLeTrou(i);
        if (gene != null) {
            avis(p, gene instanceof Player ? "<yellow>Quelqu'un est dans le trou : impossible de clouer."
                    : "<yellow>Un monstre bloque le trou : abats-le d'abord !");
            return;
        }
        b.reclouer();
        try {
            partie.world().getBlockAt(po.x(), po.y(), po.z()).setBlockData(Bukkit.createBlockData(
                    po.etat().contains(":") ? po.etat() : "minecraft:" + po.etat()), false);
        } catch (IllegalArgumentException e) {
            partie.world().getBlockAt(po.x(), po.y(), po.z()).setType(Material.OAK_PLANKS, false);
        }
        bourse.planche(p.getUniqueId());
        partie.world().playSound(c, Sound.BLOCK_WOOD_PLACE, 0.9f, 1f);
        partie.world().playSound(c, Sound.BLOCK_ANVIL_LAND, 0.15f, 1.8f);
        partie.cadre().msg().actionBar(p, "<gold>+" + Bourse.PAR_PLANCHE + " pièces <gray>(planche reclouée "
                + b.planches() + "/" + b.max() + ")");
        rafraichirBarricade(i);
    }

    /**
     * Quelqu'un (joueur, monstre, golem) là où va la prochaine planche de la barricade {@code i} : on ne cloue pas sur
     * lui (il resterait coincé dans la planche). null : personne.
     */
    private @Nullable Entity dansLeTrou(int i) {
        Barricade b = barricades[i];
        if (b.entiere()) {
            return null;
        }
        PlanDefense.Pose po = plan.entrees().get(i).planches().get(b.planches());
        // le bloc de la planche lui-même (un peu rétréci) : celui qui se tient tout contre la barricade, côté salle ou
        // côté dehors, ne gêne pas ; seul celui qui est dans le trou gêne
        org.bukkit.util.BoundingBox bloc = new org.bukkit.util.BoundingBox(po.x() + 0.02, po.y() + 0.02, po.z() + 0.02,
                po.x() + 0.98, po.y() + 0.98, po.z() + 0.98);
        for (Entity e : partie.world().getNearbyEntities(bloc)) {
            if (e instanceof LivingEntity && (monstres.containsKey(e.getUniqueId()) || e instanceof Player
                    || e == golem)) {
                return e;
            }
        }
        return null;
    }

    /** Un instant pour un joueur à terre : un copain accroupi à côté le relève ; sa trousse aussi. */
    private void aTerre(Player p, long now) {
        UUID id = p.getUniqueId();
        Long trousse = trousses.get(id);
        montrerATerre(p, now);
        if (trousse != null && now >= trousse) {
            trousses.remove(id);
            boolean toutSeul = seul.remove(id);
            if (!toutSeul) {
                equipement(id).utiliserTrousse();
            }
            secours.relever(id);
            finATerre(p);
            p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.2);
            p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.6f, 1.2f);
            annoncer(nom(p) + (toutSeul ? " <gray>se relève tout seul (une fois par vague)."
                    : " <gray>se relève grâce à sa <light_purple>trousse de secours</light_purple>."));
            return;
        }
        Player aide = null;
        for (Player x : partie.joueursDansLArene()) {
            if (x != p && debout(x) && x.isSneaking() && x.getLocation().distanceSquared(p.getLocation())
                    <= RAYON_RELEVE * RAYON_RELEVE) {
                aide = x;
                break;
            }
        }
        if (secours.aider(id, aide != null, 250)) {
            finATerre(p);
            if (aide != null) {
                bourse.releve(aide.getUniqueId());
                partie.cadre().msg().actionBar(aide, "<gold>+" + Bourse.PAR_RELEVE + " pièces <gray>(tu as relevé "
                        + Msg.mini().escapeTags(p.getName()) + ")");
                aide.playSound(aide.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
            }
            annoncer(nom(p) + " <gray>est relevé" + (aide != null ? " par " + nom(aide) : "") + " !");
            partie.cadre().msg().title(p, "<green>Relevé !", "", 0, 20, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.2f);
            return;
        }
        float prog = secours.progres(id);
        long reste = (secours.resteMs(id, now) + 999) / 1000;
        if (aide != null) {
            String barre = barreDeProgres(prog);
            partie.cadre().msg().actionBar(p, "<green>" + Msg.mini().escapeTags(aide.getName()) + " te relève " + barre);
            partie.cadre().msg().actionBar(aide, "<green>Tu relèves " + Msg.mini().escapeTags(p.getName()) + " "
                    + barre);
        } else if (trousse != null && seul.contains(id)) {
            partie.cadre().msg().actionBar(p, "<yellow>Tu te relèves tout seul… <white>(" + Math.max(1,
                    (trousse - now + 999) / 1000) + " s)");
        } else if (trousse != null) {
            partie.cadre().msg().actionBar(p, "<light_purple>Ta trousse te relève…");
        } else {
            partie.cadre().msg().actionBar(p, "<red>À terre ! <gray>Un copain accroupi à côté te relève <white>("
                    + reste + " s)");
        }
    }

    /** Un temps en minutes et secondes : « 1:55 », « 0:08 ». */
    static String duree(long sec) {
        long t = Math.max(0, sec);
        return (t / 60) + ":" + String.format("%02d", t % 60);
    }

    /**
     * Un joueur à terre se voit de loin : couché, des particules rouges, et au-dessus de lui « ⚠ À terre — 24 s »,
     * visible des autres à travers les murs (pas de lui-même).
     */
    private void montrerATerre(Player p, long now) {
        UUID id = p.getUniqueId();
        Location at = p.getLocation().add(0, 1.1, 0);
        long reste = Math.max(0, (secours.resteMs(id, now) + 999) / 1000);
        String texte = "<red><bold>⚠ À terre</bold> <gray>— <white>" + reste + " s";
        TextDisplay t = etiquettesATerre.get(id);
        if (t == null || !t.isValid()) {
            t = partie.world().spawn(at, TextDisplay.class, d -> {
                d.setBillboard(Display.Billboard.CENTER);
                d.setPersistent(false);
                d.setSeeThrough(true);
                d.setShadowed(true);
                d.setBackgroundColor(Color.fromARGB(150, 60, 0, 0));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(3);
            });
            p.hideEntity(partie.cadre().plugin(), t);
            etiquettesATerre.put(id, t);
        } else {
            t.teleport(at);
        }
        t.text(Msg.mm(texte));
        if (tick % 2 == 0) {
            partie.world().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.4, 0), 6, 0.4, 0.2, 0.4, 0,
                    new Particle.DustOptions(Color.fromRGB(0xe53935), 1.4f));
        }
    }

    private void retirerATerre(UUID id) {
        TextDisplay t = etiquettesATerre.remove(id);
        if (t != null) {
            t.remove();
        }
    }

    static String barreDeProgres(float f) {
        int n = Math.round(Math.max(0f, Math.min(1f, f)) * 10);
        return "<green>" + "▮".repeat(n) + "<dark_gray>" + "▮".repeat(10 - n);
    }

    /** Le joueur se relève : plus de lenteur ni de lueur, un peu de vie. */
    private void finATerre(Player p) {
        retirerATerre(p.getUniqueId());
        if (!partie.dansLArene(p)) {
            return;
        }
        p.setPose(Pose.STANDING, false);
        p.removePotionEffect(PotionEffectType.SLOWNESS);
        p.removePotionEffect(PotionEffectType.WEAKNESS);
        p.setGlowing(false);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(Math.min(max == null ? 20 : max.getValue(), Math.max(p.getHealth(), VIE_RELEVE)));
        p.setNoDamageTicks(40);
    }

    /** Personne ne l'a relevé à temps : il regarde jusqu'à la fin de la vague (ses affaires l'attendent). */
    private void sortir(UUID id) {
        trousses.remove(id);
        seul.remove(id);
        retirerATerre(id);
        bourse.horsJeu(id);
        Player p = Bukkit.getPlayer(id);
        if (p == null || !partie.dansLArene(p)) {
            return;
        }
        ItemStack[] sac = p.getInventory().getContents();
        ItemStack[] copie = new ItemStack[sac.length];
        for (int k = 0; k < sac.length; k++) {
            copie[k] = sac[k] == null ? null : sac[k].clone();
        }
        sacs.put(id, copie);
        p.setGlowing(false);
        p.setPose(Pose.STANDING, false);
        Partie.remettreAZero(p, GameMode.SPECTATOR);
        p.teleport(partie.pointSpectateurs());
        partie.cadre().msg().title(p, "<red>Hors jeu", "<gray>Tu reviens à la fin de la vague", 0, 50, 10);
        annoncer(nom(p) + " <gray>est hors jeu jusqu'à la fin de la vague.");
    }

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        UUID id = p.getUniqueId();
        if (siege == null || fini) {
            return true;
        }
        if (!secours.debout(id)) {
            return true;
        }
        long now = System.currentTimeMillis();
        secours.tomber(id, now);
        bourse.aTerre(id);
        p.setHealth(Math.min(p.getHealth(), 2));
        p.setFireTicks(0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, PotionEffect.INFINITE_DURATION, 5, true, false,
                false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, PotionEffect.INFINITE_DURATION, 4, true, false,
                false));
        p.setGlowing(true);
        p.setPose(Pose.SWIMMING, true);
        if (equipement(id).trousse()) {
            trousses.put(id, now + 3000);
        } else if (presents().size() == 1 && seulFait.add(id)) {
            // seul dans la partie : on se relève tout seul, une fois par vague
            trousses.put(id, now + RELEVE_SEUL_MS);
            seul.add(id);
        }
        montrerATerre(p, now);
        // les monstres le lâchent
        for (Suivi s : monstres.values()) {
            if (s.mob.getTarget() == p) {
                s.mob.setTarget(null);
            }
        }
        partie.cadre().msg().title(p, "<red>À terre !", seul.contains(id) ? "<yellow>Tu te relèves tout seul dans "
                + (RELEVE_SEUL_MS / 1000) + " s" : trousses.containsKey(id) ? "<light_purple>Ta trousse te relève"
                + " dans 3 s" : "<gray>Un copain accroupi à côté te relève", 0, 50, 10);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8f, 0.7f);
        annoncer(nom(p) + " <red>est à terre !</red> <gray>" + (seul.contains(id) ? "Il se relève tout seul dans "
                + (RELEVE_SEUL_MS / 1000) + " s." : "Relevez-le (accroupi à côté de lui)."));
        for (Player x : partie.joueursDansLArene()) {
            if (x != p) {
                x.playSound(x.getLocation(), Sound.BLOCK_BELL_USE, 0.4f, 1.6f);
            }
        }
        return true;
    }

    /** Un coup qui ne doit pas toucher ce joueur (à terre : il est sonné, pas achevé). */
    boolean protege(Player p) {
        return siege != null && !secours.debout(p.getUniqueId()) && partie.participant(p.getUniqueId()) != null;
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque seconde : barre, tableau, étiquettes
    // ════════════════════════════════════════════════════════════

    private void chaqueSeconde(long now) {
        afficherBarre(now);
        seulementDansLArene();
    }

    private void afficherBarre(long now) {
        Siege s = siege;
        if (s == null) {
            return;
        }
        switch (s.phase()) {
            case PREPARATION, REPIT -> {
                long sec = s.secondesAvantVague(now);
                barre.name(Msg.mm("<green>Vague " + (s.vague() + 1) + " dans <white>" + duree(sec) + "</white> <gray>·"
                        + " boutique ouverte (émeraude)"));
                barre.progress(Math.max(0f, Math.min(1f, s.avanceeRepit(now))));
                barre.color(BossBar.Color.GREEN);
            }
            case VAGUE -> {
                int reste = s.restants();
                barre.name(Msg.mm("<red>Vague " + s.vague() + (reglages.sansFin() ? "" : "/" + reglages.vagues())
                        + "</red> <gray>· <white>" + TextUtil.count(reste, "monstre", "monstres") + "</white>"
                        + " <gray>· cœur <white>❤ " + s.coeur()));
                barre.progress(s.total() <= 0 ? 0f : Math.max(0f, Math.min(1f, (float) reste / s.total())));
                barre.color(BossBar.Color.RED);
            }
            case GAGNE -> {
                barre.name(Msg.mm("<gold><bold>Le QG a tenu !</bold> <gray>· <white>" + lieuEtVagues(s.tenues())));
                barre.progress(1f);
                barre.color(BossBar.Color.YELLOW);
            }
            default -> {
            }
        }
        Mob boss = null;
        for (Suivi x : monstres.values()) {
            if (x.type.boss() && x.mob.isValid()) {
                boss = x.mob;
                AttributeInstance max = boss.getAttribute(Attribute.MAX_HEALTH);
                double m = max == null ? 20 : max.getValue();
                barreBoss.name(Msg.mm(x.type.couleur() + "<bold>" + x.type.nom() + "</bold> <gray>❤ <white>"
                        + (int) Math.ceil(boss.getHealth())));
                barreBoss.color(switch (x.type) {
                    case BRUTE -> BossBar.Color.RED;
                    case ROI -> BossBar.Color.YELLOW;
                    default -> BossBar.Color.PURPLE;
                });
                barreBoss.progress((float) Math.max(0, Math.min(1, boss.getHealth() / m)));
                break;
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            if (barreVue.add(p.getUniqueId())) {
                p.showBossBar(barre);
            }
            if (boss != null) {
                if (barreBossVue.add(p.getUniqueId())) {
                    p.showBossBar(barreBoss);
                }
            } else if (barreBossVue.remove(p.getUniqueId())) {
                p.hideBossBar(barreBoss);
            }
        }
    }

    /** Ce que le jeu montre (barres, heure) ne suit jamais un joueur sorti de l'arène. */
    private void seulementDansLArene() {
        Set<UUID> tous = new HashSet<>(barreVue);
        tous.addAll(heureVue);
        tous.addAll(barreBossVue);
        for (UUID id : tous) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                cacher(id, pl);
            }
        }
    }

    private void cacher(UUID id, @Nullable Player pl) {
        boolean vue = barreVue.remove(id);
        boolean vueBoss = barreBossVue.remove(id);
        boolean heure = heureVue.remove(id);
        if (pl != null) {
            if (vue) {
                pl.hideBossBar(barre);
            }
            if (vueBoss) {
                pl.hideBossBar(barreBoss);
            }
            if (heure) {
                pl.resetPlayerTime();
            }
        }
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        Siege s = siege;
        if (s == null) {
            return null;
        }
        if (fini || s.fini()) {
            return "<gold>Partie terminée";
        }
        if (s.phase() == Siege.Phase.VAGUE) {
            return "<red>Vague " + s.vague() + (reglages.sansFin() ? "" : "<gray>/" + reglages.vagues()) + " <gray>· <white>"
                    + TextUtil.count(s.restants(), "monstre", "monstres");
        }
        long sec = s.secondesAvantVague(now);
        return "<#8ec5fc>Vague " + (s.vague() + 1) + " dans</#8ec5fc> <white>" + duree(sec);
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        List<UUID> pr = presents();
        return "<green>●</green> <white>" + secours.debout(pr) + " debout <gray>sur " + pr.size();
    }

    @Override
    public @Nullable String compteVivants(int vivants) {
        return TextUtil.count(Math.max(0, vivants), "défenseur", "défenseurs");
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        Siege s = siege;
        if (s == null) {
            return out;
        }
        out.add("");
        int c = s.coeur();
        String couleur = c * 3 > s.coeurMax() * 2 ? "<green>" : c * 3 > s.coeurMax() ? "<yellow>" : "<red>";
        out.add("<aqua>Cœur du QG</aqua> " + couleur + "❤ " + c + "<gray>/" + s.coeurMax());
        out.add("<gray>Vagues tenues : <white>" + s.tenues());
        int bres = 0;
        for (int i = 0; i < barricades.length; i++) {
            if (ouvertes.contains(plan.entrees().get(i).salle()) && barricades[i].ouverte()) {
                bres++;
            }
        }
        if (bres > 0) {
            out.add("<red>" + TextUtil.count(bres, "brèche ouverte", "brèches ouvertes"));
        }
        out.add("");
        if (partie.participant(viewer.getUniqueId()) != null) {
            Bourse.Fiche f = bourse.fiche(viewer.getUniqueId());
            out.add("<gold>Pièces : <yellow>" + f.argent());
            out.add("<gray>Tués <white>" + f.tues() + "</white>  Planches <white>" + f.planches()
                    + "</white>  Relevés <white>" + f.releves());
        }
        out.add("<gray>Carte : <white>" + plan.carte().nom());
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes des joueurs
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case PlayerInteractEvent i -> utiliser(p, i);
            case PlayerInteractEntityEvent i -> {
                if (i.getRightClicked() == marchand) {
                    i.setCancelled(true);
                    ouvrirBoutique(p);
                }
            }
            case InventoryClickEvent c -> {
                if (c.getSlotType() == InventoryType.SlotType.ARMOR) {
                    c.setCancelled(true);
                }
            }
            default -> {
            }
        }
    }

    private void utiliser(Player p, PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() == Action.PHYSICAL) {
            e.setCancelled(true);
            return;
        }
        // une porte ou une barricade cliquée passe avant l'objet tenu (l'émeraude ne doit pas ouvrir la boutique)
        if (b != null && e.getAction() == Action.RIGHT_CLICK_BLOCK && cliquerUnBloc(p, e, b)) {
            return;
        }
        String role = ObjetsDefense.role(e.getItem());
        if (e.getAction().isRightClick() && "boutique".equals(role)) {
            e.setCancelled(true);
            ouvrirBoutique(p);
            return;
        }
        if (e.getAction().isRightClick() && "pret".equals(role)) {
            e.setCancelled(true);
            pret(p);
            return;
        }
        if (b != null && e.getAction() == Action.RIGHT_CLICK_BLOCK && b.getType().isInteractable()) {
            e.setUseInteractedBlock(Event.Result.DENY); // le décor ne s'ouvre pas
        }
    }

    /** Clic droit sur une porte à acheter ou sur une barricade : traité ici (vrai si c'en était une). */
    private boolean cliquerUnBloc(Player p, PlayerInteractEvent e, Block b) {
        Integer salle = blocsDePorte.get(cle(b.getX(), b.getY(), b.getZ()));
        if (salle != null && !ouvertes.contains(salle)) {
            e.setCancelled(true);
            acheterPorte(p, salle);
            return true;
        }
        for (int s : ouvertes) {
            PlanDefense.Salle sa = plan.salles().get(s);
            PlanArene.Point coin = sa.coin();
            if (sa.bonus() == Boutique.Bonus.RESERVE && coin != null && b.getX() == (int) Math.floor(coin.x())
                    && b.getY() == (int) Math.floor(coin.y()) && b.getZ() == (int) Math.floor(coin.z())) {
                e.setCancelled(true);
                ravitailler(p);
                return true;
            }
        }
        // un clic droit sur une barricade (ou son trou) la recloue
        if (!debout(p)) {
            return false;
        }
        for (int i = 0; i < barricades.length; i++) {
            PlanDefense.Entree en = plan.entrees().get(i);
            PlanDefense.Boite o = en.ouverture();
            if (ouvertes.contains(en.salle()) && b.getX() >= o.x1() - 1 && b.getX() <= o.x2() + 1
                    && b.getY() >= o.y1() - 1 && b.getY() <= o.y2() + 1 && b.getZ() >= o.z1() - 1
                    && b.getZ() <= o.z2() + 1 && horizontal(p.getLocation(), milieuTrou(i)) <= RAYON_RECLOUE + 1) {
                e.setCancelled(true);
                long now = System.currentTimeMillis();
                Long quand = prochainClou.get(p.getUniqueId());
                if (quand == null || now >= quand) {
                    prochainClou.put(p.getUniqueId(), now + (bonusOuverts().contains(Boutique.Bonus.RESERVE)
                            ? CLOU_CLIC_MS / 2 : CLOU_CLIC_MS));
                    reclouer(p, i);
                }
                return true;
            }
        }
        return false;
    }

    /** La caisse de la Réserve : une pomme dorée, une potion de soin (et des flèches pour un archer), une fois par vague. */
    private void ravitailler(Player p) {
        Siege s = siege;
        if (s == null || !debout(p)) {
            return;
        }
        UUID id = p.getUniqueId();
        int tour = s.tourDeRavitaillement();
        Integer deja = ravitailles.get(id);
        if (deja != null && deja >= tour) {
            p.playSound(p.getLocation(), Sound.BLOCK_CHEST_LOCKED, 0.6f, 1f);
            avis(p, "<yellow>Déjà pris : la caisse se remplit à la fin de la vague.");
            return;
        }
        ravitailles.put(id, tour);
        p.getInventory().addItem(ObjetsDefense.pomme(), ObjetsDefense.potionSoin());
        if (equipement(id).arc()) {
            p.getInventory().addItem(ObjetsDefense.fleches(16));
        }
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.6f, 1.1f);
        partie.cadre().msg().actionBar(p, "<gold>Ravitaillement : <white>une pomme dorée et une potion de soin"
                + (equipement(id).arc() ? ", 16 flèches" : ""));
    }

    private void pret(Player p) {
        Siege s = siege;
        if (s == null || !debout(p) || (s.phase() != Siege.Phase.PREPARATION && s.phase() != Siege.Phase.REPIT)) {
            return;
        }
        UUID id = p.getUniqueId();
        boolean pret = !prets.remove(id);
        if (pret) {
            prets.add(id);
        }
        p.getInventory().setItem(ObjetsDefense.CASE_PRET, ObjetsDefense.pret(pret));
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, pret ? 1.4f : 0.9f);
        if (pret) {
            List<UUID> pr = presents();
            annoncer(nom(p) + " <gray>est prêt <white>(" + prets(pr) + "/" + pr.size() + ")</white>.");
        }
        toutLeMondePret();
    }

    private int prets(List<UUID> presents) {
        int n = 0;
        for (UUID x : presents) {
            if (prets.contains(x)) {
                n++;
            }
        }
        return n;
    }

    /** Tous ceux qui restent sont prêts (après un clic, ou le départ du dernier qui ne l'était pas) : la vague arrive. */
    private void toutLeMondePret() {
        Siege s = siege;
        if (s == null || presse || fini || (s.phase() != Siege.Phase.PREPARATION && s.phase() != Siege.Phase.REPIT)) {
            return;
        }
        List<UUID> pr = presents();
        if (!pr.isEmpty() && prets(pr) >= pr.size()) {
            presse = true;
            s.presser(System.currentTimeMillis(), 3);
            annoncer("<green>Tout le monde est prêt :</green> <gray>la vague arrive !");
        }
    }

    private void acheterPorte(Player p, int salle) {
        if (!debout(p) || siege == null) {
            return;
        }
        PlanDefense.Salle sa = plan.salles().get(salle);
        int prix = reglages.prixPorte(sa.prix());
        UUID id = p.getUniqueId();
        if (!bourse.payer(id, prix)) {
            avis(p, "<red>Il te manque <gold>" + MenuBoutique.manque(prix - bourse.argent(id)) + "</gold> pour ouvrir " + sa.nom()
                    + ".");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
            return;
        }
        ouvrir(salle);
        annoncer(nom(p) + " <gray>ouvre <gold>" + sa.nom() + "</gold> <gray>!"
                + (sa.bonus() == Boutique.Bonus.AUCUN ? "" : " <aqua>Nouveau : " + sa.bonus().apporte() + ".")
                + " <red>Attention : de nouvelles entrées s'ouvrent aux monstres.");
        for (Player x : partie.joueursDansLArene()) {
            partie.cadre().msg().title(x, "", "<gold>" + sa.nom() + " est ouverte !", 0, 30, 10);
        }
    }

    /** Ouvre une salle : sa porte disparaît, ses entrées comptent pour les monstres. */
    private void ouvrir(int salle) {
        if (!ouvertes.add(salle)) {
            return;
        }
        PlanDefense.Salle sa = plan.salles().get(salle);
        World w = partie.world();
        for (PlanDefense.Pose po : sa.porte()) {
            Block b = w.getBlockAt(po.x(), po.y(), po.z());
            b.setType(Material.AIR, false);
            w.spawnParticle(Particle.CLOUD, b.getLocation().add(0.5, 0.5, 0.5), 2, 0.2, 0.2, 0.2, 0.01);
            blocsDePorte.remove(cle(po.x(), po.y(), po.z()));
        }
        if (!sa.porte().isEmpty()) {
            PlanDefense.Pose po = sa.porte().getFirst();
            w.playSound(new Location(w, po.x(), po.y(), po.z()), Sound.BLOCK_IRON_DOOR_OPEN, 1f, 0.8f);
            w.playSound(new Location(w, po.x(), po.y(), po.z()), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.2f);
        }
        TextDisplay t = textesPortes.remove(salle);
        if (t != null) {
            t.remove();
        }
        for (int i = 0; i < barricades.length; i++) {
            rafraichirBarricade(i);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La boutique
    // ════════════════════════════════════════════════════════════

    void ouvrirBoutique(Player p) {
        if (!debout(p) || siege == null || fini) {
            return;
        }
        p.openInventory(new MenuBoutique(this, p).getInventory());
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 0.6f, 1.1f);
    }

    Set<Boutique.Bonus> bonusOuverts() {
        Set<Boutique.Bonus> out = EnumSet.noneOf(Boutique.Bonus.class);
        for (int s : ouvertes) {
            out.add(plan.salles().get(s).bonus());
        }
        return out;
    }

    boolean golemEnVie() {
        return golem != null && golem.isValid();
    }

    boolean coeurPlein() {
        return siege != null && siege.coeur() >= siege.coeurMax();
    }

    boolean barricadesEntieres() {
        for (int i = 0; i < barricades.length; i++) {
            if (ouvertes.contains(plan.entrees().get(i).salle()) && !barricades[i].entiere()) {
                return false;
            }
        }
        return true;
    }

    Boutique.Verdict verdict(Player p, Boutique.Article a) {
        return Boutique.verdict(a, equipement(p.getUniqueId()), bourse.argent(p.getUniqueId()), bonusOuverts(),
                golemEnVie(), coeurPlein(), barricadesEntieres());
    }

    int argent(Player p) {
        return bourse.argent(p.getUniqueId());
    }

    /** Un achat dans la boutique. */
    void acheter(Player p, Boutique.Article a) {
        if (!debout(p) || siege == null || fini) {
            p.closeInventory();
            return;
        }
        UUID id = p.getUniqueId();
        Boutique.Equipement e = equipement(id);
        Boutique.Verdict v = Boutique.acheter(a, e, bourse, id, bonusOuverts(), golemEnVie(), coeurPlein(),
                barricadesEntieres());
        if (v != Boutique.Verdict.OK) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            partie.cadre().msg().actionBar(p, "<red>" + MenuBoutique.raison(v, a, bourse.argent(id)));
            return;
        }
        switch (a) {
            case ARC -> {
                equiper(p);
                p.getInventory().addItem(ObjetsDefense.fleches(16));
            }
            case FLECHES -> p.getInventory().addItem(ObjetsDefense.fleches(16));
            case POMME -> p.getInventory().addItem(ObjetsDefense.pomme());
            case POTION_SOIN -> p.getInventory().addItem(ObjetsDefense.potionSoin());
            case REGENERATION -> p.getInventory().addItem(ObjetsDefense.regeneration());
            case TROUSSE -> {
            }
            case BARRICADES -> {
                for (int i = 0; i < barricades.length; i++) {
                    if (!ouvertes.contains(plan.entrees().get(i).salle())) {
                        continue;
                    }
                    Barricade b = barricades[i];
                    while (!b.entiere() && dansLeTrou(i) == null) { // jamais sur quelqu'un qui se tient dans le trou
                        PlanDefense.Pose po = plan.entrees().get(i).planches().get(b.reclouer());
                        try {
                            partie.world().getBlockAt(po.x(), po.y(), po.z()).setBlockData(Bukkit.createBlockData(
                                    po.etat().contains(":") ? po.etat() : "minecraft:" + po.etat()), false);
                        } catch (IllegalArgumentException ex) {
                            partie.world().getBlockAt(po.x(), po.y(), po.z()).setType(Material.OAK_PLANKS, false);
                        }
                    }
                    rafraichirBarricade(i);
                }
                annoncer(nom(p) + " <gray>fait reclouer <white>toutes les barricades</white> du QG !");
            }
            case COEUR -> {
                siege.soignerCoeur(SOIN_COEUR);
                rafraichirCoeur();
                annoncer(nom(p) + " <gray>soigne le <aqua>cœur du QG</aqua> (❤ " + siege.coeur() + ").");
                partie.world().spawnParticle(Particle.HEART, centreCoeur().add(0, 1.5, 0), 10, 0.6, 0.4, 0.6, 0);
            }
            case GOLEM -> {
                invoquerGolem();
                annoncer(nom(p) + " <gray>appelle le <aqua>golem du QG</aqua> : il se bat avec vous jusqu'à la fin de"
                        + " la vague " + golemJusqua + ".");
            }
            default -> equiper(p);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.3f);
        partie.cadre().msg().actionBar(p, "<green>Acheté : " + a.nom() + " <gold>(-" + a.prix() + " pièces)");
    }

    // ════════════════════════════════════════════════════════════
    //  Les coups portés aux monstres
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenementArene(Event e) {
        // un « /kill » de l'admin (ou le vide) emporte bien nos monstres : la vague se termine comme d'habitude
        if (e instanceof org.bukkit.event.entity.EntityDamageEvent k && monstres.containsKey(k.getEntity().getUniqueId())
                && (k.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.KILL
                || k.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.VOID)) {
            k.setCancelled(false);
            return;
        }
        if (!(e instanceof EntityDamageByEntityEvent d)) {
            return;
        }
        Entity victime = d.getEntity();
        Entity source = d.getDamager();
        Entity auteur = source instanceof Projectile pr && pr.getShooter() instanceof Entity sh ? sh : source;
        if (monstres.containsKey(victime.getUniqueId())) {
            if (auteur instanceof Player p && debout(p)) {
                d.setCancelled(false);
                bourse.coup(p.getUniqueId());
            } else if (auteur == golem && golem != null) {
                d.setCancelled(false);
            }
        } else if (victime == golem && golem != null && monstres.containsKey(auteur.getUniqueId())) {
            d.setCancelled(false);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Fin
    // ════════════════════════════════════════════════════════════

    /**
     * La fête de la victoire, sur la carte, avant l'écran des résultats : des feux d'artifice au-dessus du toit et
     * autour du fort, puis les meilleurs de la partie, chacun son titre.
     */
    private void feter(long now) {
        if (fete >= 0) {
            return;
        }
        fete = now + FETE_MS;
        afficherBarre(now);
        Siege s = siege;
        int t = s == null ? 0 : s.tenues();
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, "<gold><bold>Le QG a tenu !", "<yellow>" + lieuEtVagues(t), 5, 50, 10);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        }
        Location c = centreCoeur();
        fusees(c.clone().add(0, plan.salles().getFirst().interieur().getFirst().y2() - c.getY() + 4, 0), 10);
        PlanDefense.Boite l = plan.limite();
        double r = Math.max(10, Math.min(l.x2() - l.x1(), l.z2() - l.z1()) / 3.0);
        for (int k = 0; k < 8; k++) {
            double ang = Math.PI * 2 * k / 8;
            Location at = c.clone().add(Math.cos(ang) * r, 1, Math.sin(ang) * r);
            fusees(at, 2);
        }
        List<String[]> titres = new ArrayList<>();
        for (String[] q : new String[][]{{"tues", "Meilleur chasseur", "monstre", "monstres"},
                {"planches", "Meilleur menuisier", "planche", "planches"},
                {"releves", "Meilleur secouriste", "copain relevé", "copains relevés"}}) {
            List<UUID> m = bourse.meilleurs(q[0]);
            if (m.isEmpty() || partie.participants().size() < 2) {
                continue;
            }
            Participant part = partie.participant(m.getFirst());
            int v = Bourse.valeur(bourse.fiche(m.getFirst()), q[0]);
            titres.add(new String[]{"<gold>" + q[1], "<white>" + Msg.mini().escapeTags(part == null ? "?" : part.nom())
                    + " <gray>(" + TextUtil.count(v, q[2], q[3]) + ")"});
        }
        for (int k = 0; k < titres.size() && partie.cadre().plugin().isEnabled(); k++) {
            String[] tt = titres.get(k);
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> {
                if (partie.nettoyee() || partie.etat() != Cycle.Etat.EN_COURS) {
                    return;
                }
                for (Player p : partie.joueursDansLArene()) {
                    partie.cadre().msg().title(p, tt[0], tt[1], 3, 32, 5);
                }
            }, 45L + 40L * k);
        }
    }

    /** « Le QG assiégé : 15 vagues repoussées » (le nom de la carte, puis les vagues). */
    private String lieuEtVagues(int t) {
        return plan.carte().nom() + " : " + TextUtil.count(t, "vague repoussée", "vagues repoussées");
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        Siege s = siege;
        if (s == null || debut < 0) {
            return null;
        }
        if (s.phase() == Siege.Phase.GAGNE && fete >= 0 && System.currentTimeMillis() < fete) {
            return null; // la fête sur la carte d'abord
        }
        if (s.phase() == Siege.Phase.GAGNE) {
            return Classement.Resultat.equipe(noms(), false, "Le QG a tenu " + TextUtil.count(s.tenues(), "vague",
                    "vagues") + " !");
        }
        if (s.phase() == Siege.Phase.PERDU) {
            if (reglages.sansFin()) {
                return Classement.Resultat.sansGagnant("Record : " + TextUtil.count(s.tenues(), "vague tenue",
                        "vagues tenues"));
            }
            return Classement.Resultat.sansGagnant("Le QG est tombé à la vague " + s.vague());
        }
        return null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        Siege s = siege;
        int t = s == null ? 0 : s.tenues();
        return Classement.Resultat.equipe(noms(), false, "Le QG a tenu jusqu'au bout du temps (" + TextUtil.count(t,
                "vague", "vagues") + ") !");
    }

    private List<String> noms() {
        List<String> out = new ArrayList<>();
        for (Participant part : partie.participants()) {
            if (part.statut() != Participant.Statut.PARTI) {
                out.add(part.nom());
            }
        }
        return out;
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        fini = true;
        Siege s = siege;
        if (s == null) {
            return null;
        }
        meilleurs();
        int t = s.tenues();
        if (!r.gagnants().isEmpty()) {
            barreDeFin("<gold>Le QG a tenu ! <gray>(" + TextUtil.count(t, "vague", "vagues") + ")", BossBar.Color.YELLOW);
            fusees(centreCoeur(), 4);
            return new String[]{"<gold><bold>Le QG a tenu !", "<gray>" + lieuEtVagues(t)};
        }
        if (reglages.sansFin()) {
            barreDeFin("<gold>Record : " + TextUtil.count(t, "vague tenue", "vagues tenues"), BossBar.Color.YELLOW);
            return new String[]{"<gold>" + TextUtil.count(t, "vague tenue", "vagues tenues") + " !",
                    "<gray>Le QG est tombé à la vague " + s.vague()};
        }
        barreDeFin("<red>Le QG est tombé à la vague " + s.vague(), BossBar.Color.RED);
        return new String[]{"<red><bold>Le QG est tombé…", "<gray>Vague " + s.vague() + " · " + TextUtil.count(t,
                "vague tenue", "vagues tenues")};
    }

    private void barreDeFin(String nom, BossBar.Color couleur) {
        barre.name(Msg.mm(nom));
        barre.progress(1f);
        barre.color(couleur);
        for (Player p : partie.joueursDansLArene()) {
            p.hideBossBar(barreBoss);
            barreBossVue.remove(p.getUniqueId());
        }
    }

    /** Les meilleurs de la partie, dans le chat (à deux ou plus). */
    private void meilleurs() {
        if (partie.participants().size() < 2) {
            return;
        }
        List<String> lignes = new ArrayList<>();
        for (String[] q : new String[][]{{"tues", "Meilleur chasseur", "Meilleurs chasseurs", "monstre", "monstres"},
                {"planches", "Meilleur menuisier", "Meilleurs menuisiers", "planche", "planches"},
                {"releves", "Meilleur secouriste", "Meilleurs secouristes", "copain relevé", "copains relevés"}}) {
            List<UUID> m = bourse.meilleurs(q[0]);
            if (m.isEmpty()) {
                continue;
            }
            List<String> noms = new ArrayList<>();
            for (UUID id : m) {
                Participant part = partie.participant(id);
                noms.add("<white>" + Msg.mini().escapeTags(part == null ? "?" : part.nom()) + "</white>");
            }
            int v = Bourse.valeur(bourse.fiche(m.getFirst()), q[0]);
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

    private void fusees(Location centre, int n) {
        if (!partie.cadre().plugin().isEnabled()) {
            return;
        }
        SplittableRandom r = new SplittableRandom(partie.graine() ^ centre.getBlockX() * 31L ^ n);
        for (int k = 0; k < n; k++) {
            double ang = r.nextDouble(Math.PI * 2);
            double dist = 1.5 + r.nextDouble(3);
            Location at = centre.clone().add(Math.cos(ang) * dist, 0.5, Math.sin(ang) * dist);
            boolean etoile = r.nextBoolean();
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> feu(at, etoile), 4L + k * 7L);
        }
    }

    private void feu(Location at, boolean etoile) {
        if (partie.nettoyee() || at.getWorld() == null) {
            return;
        }
        try {
            at.getWorld().spawn(at, org.bukkit.entity.Firework.class, fw -> {
                org.bukkit.inventory.meta.FireworkMeta meta = fw.getFireworkMeta();
                meta.addEffect(org.bukkit.FireworkEffect.builder()
                        .with(etoile ? org.bukkit.FireworkEffect.Type.STAR : org.bukkit.FireworkEffect.Type.BALL_LARGE)
                        .withColor(Color.fromRGB(0x4fc3f7), Color.WHITE).withFade(Color.fromRGB(0xffc81e)).trail(true)
                        .build());
                meta.setPower(1);
                fw.setFireworkMeta(meta);
                fw.setPersistent(false);
            });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Défense du QG : feu d'artifice", t);
        }
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        UUID id = viewer.getUniqueId();
        if (partie.participant(id) == null || siege == null || debut < 0) {
            return null;
        }
        Bourse.Fiche f = bourse.fiche(id);
        return bilan(f.tues(), f.boss(), f.planches(), f.releves());
    }

    /** « Tu as abattu 12 monstres (dont 1 boss), recloué 8 planches et relevé 2 copains. » */
    static String bilan(int tues, int boss, int planches, int releves) {
        List<String> parts = new ArrayList<>();
        if (tues > 0) {
            parts.add("abattu <white>" + TextUtil.count(tues, "monstre", "monstres") + "</white>"
                    + (boss > 0 ? " (dont " + TextUtil.count(boss, "boss", "boss") + ")" : ""));
        }
        if (planches > 0) {
            parts.add("recloué <white>" + TextUtil.count(planches, "planche", "planches") + "</white>");
        }
        if (releves > 0) {
            parts.add("relevé <white>" + TextUtil.count(releves, "copain", "copains") + "</white>");
        }
        if (parts.isEmpty()) {
            return "<gray>Pas de monstre abattu ni de planche reclouée cette fois : à la prochaine !";
        }
        return "<gray>Tu as " + Classement.liste(parts) + ".";
    }

    @Override
    public void elimine(Participant part, @Nullable Player killer) {
        if (part.statut() != Participant.Statut.PARTI) {
            return;
        }
        UUID id = part.id();
        Player pl = Bukkit.getPlayer(id);
        cacher(id, pl);
        if (pl != null && partie.dansLArene(pl)) {
            pl.setGlowing(false);
        }
        secours.oublier(id);
        trousses.remove(id);
        seul.remove(id);
        retirerATerre(id);
        if (pl != null && pl.getPose() == Pose.SWIMMING) {
            pl.setPose(Pose.STANDING, false); // couché à terre : il ne garde jamais cette pose ailleurs
        }
        prets.remove(id);
        sacs.remove(id);
        dernierPermis.remove(id);
        if (siege != null) {
            tenuesAuDepart.putIfAbsent(id, siege.tenues()); // ses stats s'arrêtent là où il est parti
        }
        toutLeMondePret(); // il était le dernier à ne pas être prêt : les autres n'attendent plus
        for (Suivi s : monstres.values()) {
            if (pl != null && s.mob.getTarget() == pl) {
                s.mob.setTarget(null);
            }
        }
    }

    @Override
    public void finir() {
        fini = true;
        for (Suivi s : monstres.values()) {
            s.mob.remove();
        }
        monstres.clear();
        if (golem != null) {
            golem.remove();
            golem = null;
        }
        for (Participant part : partie.participants()) {
            Player p = Bukkit.getPlayer(part.id());
            retirerATerre(part.id());
            if (p != null && p.getPose() == Pose.SWIMMING && !secours.debout(part.id())) {
                p.setPose(Pose.STANDING, false);
            }
            if (p != null && partie.dansLArene(p)) {
                p.setGlowing(false);
            }
        }
        for (TextDisplay t : etiquettesATerre.values()) {
            t.remove();
        }
        etiquettesATerre.clear();
        if (Espaces.isMiniJeux(partie.world())) {
            partie.world().removePluginChunkTickets(partie.cadre().plugin());
        }
        Cycle.Issue issue = partie.issue();
        if (debut >= 0 && siege != null && (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS)) {
            compterStats();
        }
    }

    /** Les statistiques de la Défense du QG (une partie jouée jusqu'au bout seulement). */
    private void compterStats() {
        try {
            String k = "mj." + Defense.ID + ".";
            for (Participant part : partie.participants()) {
                UUID id = part.id();
                int tenues = tenuesAuDepart.getOrDefault(id, siege.tenues());
                Bourse.Fiche f = bourse.fiche(id);
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "vagues", tenues);
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "monstres", f.tues());
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "boss", f.boss());
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "releves", f.releves());
                fr.leqg.core.stats.Compteurs.ajouter(id, k + "planches", f.planches());
                fr.leqg.core.stats.Compteurs.max(id, k + "record", tenues);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Défense du QG : stats", t);
        }
    }

    @Override
    public void nettoyer() {
        for (UUID id : new ArrayList<>(barreVue)) {
            cacher(id, Bukkit.getPlayer(id));
        }
        for (UUID id : new ArrayList<>(barreBossVue)) {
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
        if (debut >= 0 && (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS)) {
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
            partie.cadre().msg().send(p, "<gray>On recommence ? <click:run_command:'/qg rejoindre " + Defense.ID + "'>"
                    + "<hover:show_text:'<gray>Rejoindre la file de la Défense du QG'><green>[Rejouer]</green>"
                    + "</hover></click>");
        }
    }

    private String nom(Player p) {
        return "<white>" + Msg.mini().escapeTags(p.getName()) + "</white>";
    }

    private void son(Sound s, float volume, float hauteur) {
        for (Player x : partie.joueursDansLArene()) {
            x.playSound(x.getLocation(), s, volume, hauteur);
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

    @Nullable Siege siege() {
        return siege;
    }

    PlanDefense plan() {
        return plan;
    }

    Set<Integer> ouvertes() {
        return ouvertes;
    }

    int monstresEnJeu() {
        return monstres.size();
    }
}
