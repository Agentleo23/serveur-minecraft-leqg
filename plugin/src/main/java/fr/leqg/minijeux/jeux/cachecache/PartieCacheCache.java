package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeux.meurtre.Ornement;
import fr.leqg.minijeux.jeux.meurtre.Ornements;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import fr.leqg.minijeux.monde.maquette.Maquette;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Cache-cache déguisé (thread principal). L'état du jeu (qui cherche, qui est trouvé, la fin, les points)
 * est dans {@link Traque}, et l'immobilité de chaque cacheur dans son {@link Camouflage} ; ici, ce qui se voit et se
 * touche : les cacheurs invisibles et leur bloc qui les suit (un {@link BlockDisplay}), le « vrai bloc » qu'ils
 * deviennent quand ils ne bougent plus (un faux bloc envoyé aux autres joueurs, aligné sur la grille), la salle d'attente
 * des chercheurs, les coups d'épée (même sur un faux bloc), les provocations, le tableau, la barre de boss, la fin.
 *
 * <p>Règle d'or : on ne touche qu'aux joueurs de CETTE partie, dans l'arène ({@link Partie#dansLArene}) ; un joueur parti
 * (survie, déconnexion) n'est jamais touché : on retire seulement son bloc et ce que le jeu montrait aux autres. Rien ne
 * reste : les blocs qui suivent ne sont jamais sauvegardés (et l'arène est supprimée), les faux blocs n'existent que
 * chez les joueurs de l'arène (ils disparaissent quand on change de monde).
 */
public final class PartieCacheCache extends Jeu {

    static final String OBJET = "cachecache_objet";
    static final String EQUIPE_CACHEE = "cc_cache";
    static final int CASE_EPEE = 0;
    static final int CASE_PROVOCATION = 1;
    static final int CASE_DEGUISEMENT = 8;
    /** Entre deux coups d'un même chercheur (un clic compte une fois, même vu par deux chemins). */
    static final long ATTENTE_COUP_MS = 380;
    /** Entre deux provocations volontaires d'un même cacheur. */
    static final int ATTENTE_PROVOCATION_SEC = 8;
    /** La portée d'un coup d'épée. */
    static final double PORTEE = 4.2;

    /** Un cacheur et son déguisement. */
    private static final class Cache {
        final UUID id;
        Deguisement deguisement;
        BlockData bloc;
        final Camouflage camouflage;
        @Nullable BlockDisplay vue;
        int coups;
        long dernierTick = -1;

        Cache(UUID id, Deguisement deguisement, BlockData bloc, long solideMs) {
            this.id = id;
            this.deguisement = deguisement;
            this.bloc = bloc;
            this.camouflage = new Camouflage(solideMs);
        }
    }

    private final ReglagesCacheCache reglages;
    private final PlanCache carte;
    private final SplittableRandom hasard;
    private final Map<String, Integer> exemplaires = new HashMap<>();
    /** Pour le menu : les meilleurs coins de la carte pour chaque déguisement. */
    private Map<String, PlanCache.Cachettes> cachettes = Map.of();

    private @Nullable Traque traque;
    private long debut = -1;
    private long ticks;
    private boolean liberes;
    private int sortieSuivante;
    private @Nullable BukkitTask tache;

    private final Map<UUID, Cache> caches = new LinkedHashMap<>();
    private final Map<UUID, Long> dernierCoup = new HashMap<>();
    private final Map<UUID, Location> derniereLoc = new HashMap<>();
    private final Set<UUID> aMasquer = new HashSet<>();
    /** Jusqu'à quand la barre d'action d'un joueur garde un message ponctuel (« Touché ! ») avant l'état permanent. */
    private final Map<UUID, Long> barreTenue = new HashMap<>();
    /** Les chercheurs déjà tout près de chaque cacheur figé (pour compter les « frôlé »). */
    private final Map<UUID, Set<UUID>> pres = new HashMap<>();

    private final BossBar barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW,
            BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();

    private @Nullable Classement.Resultat resultat;
    private boolean compte;
    private boolean statsComptees;
    private long finA = -1;
    private boolean arretDemande;
    /** Ceux qui ont l'équipe « pseudos cachés » dans leur tableau (joueurs et spectateurs), pour la leur retirer. */
    private final Set<UUID> equipeVue = new HashSet<>();

    PartieCacheCache(Partie partie, ReglagesCacheCache reglages, PlanCache carte) {
        super(partie);
        this.reglages = reglages;
        this.carte = carte;
        this.hasard = new SplittableRandom(partie.graine() ^ 0xCACEL);
        carte.maquette().pourChaque((x, y, z, etat) -> exemplaires.merge(etat, 1, Integer::sum));
        cachettes = carte.cachettes();
    }

    @Nullable Traque traque() {
        return traque;
    }

    PlanCache carte() {
        return carte;
    }

    Partie partie() {
        return partie;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation et départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.plan().generateur() instanceof GenerateurMaquette g && !g.invalides().isEmpty()) {
            partie.cadre().plugin().getLogger().warning("[minijeux] Cache-cache : " + TextUtil.count(
                    g.invalides().size(), "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : "
                    + String.join(", ", g.invalides()));
        }
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(carte.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            // la barre de repérage dirait où sont les cacheurs ; la vie ne revient pas toute seule (les coups comptent)
            w.setGameRule(org.bukkit.GameRules.LOCATOR_BAR, false);
            w.setGameRule(org.bukkit.GameRules.NATURAL_HEALTH_REGENERATION, false);
            try {
                w.setViewDistance(Math.min(10, carte.rayonChunks() + 2));
            } catch (RuntimeException e) {
                // réglage refusé : on garde celui de l'arène
            }
        }
        // les blocs à contenu (tonneaux, fourneaux, lits…) reposés par le monde : leur contenu est créé
        carte.maquette().pourChaque((x, y, z, etat) -> {
            String id = Maquette.id(etat);
            id = id.substring(id.indexOf(':') + 1);
            if (id.endsWith("_bed") || id.endsWith("banner") || id.endsWith("campfire") || id.equals("chiseled_bookshelf")
                    || id.equals("barrel") || id.equals("furnace") || id.equals("smoker") || id.equals("decorated_pot")
                    || id.equals("bee_nest")) {
                try {
                    w.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData(etat.startsWith("minecraft:") ? etat
                            : "minecraft:" + etat), false);
                } catch (IllegalArgumentException e) {
                    partie.cadre().plugin().getLogger().warning("[cachecache] bloc illisible : " + etat);
                }
            }
        });
        for (Ornement o : carte.ornements()) {
            try {
                Ornements.poser(w, o);
            } catch (RuntimeException e) {
                partie.cadre().plugin().getLogger().warning("[cachecache] ornement non posé en " + o.x() + " " + o.y()
                        + " " + o.z() + " : " + e.getMessage());
            }
        }
    }

    @Override
    public void demarrer() {
        long now = System.currentTimeMillis();
        Map<UUID, String> joueurs = new LinkedHashMap<>();
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                joueurs.put(part.id(), part.nom());
            }
        }
        Traque t = new Traque(joueurs, partie.graine(), reglages.chercheurs(joueurs.size()), now,
                reglages.cachetteSec() * 1000L, reglages.dureeSec() * 1000L, reglages.trouveDevientChercheur(),
                reglages.provocationSec(), ATTENTE_PROVOCATION_SEC);
        traque = t;
        debut = now;
        String carteTexte = "<gray>Carte : <aqua>" + carte.carte().nom() + "</aqua>.";
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (t.role(id) == null) {
                continue;
            }
            p.getInventory().clear();
            p.getInventory().setHeldItemSlot(0);
            derniereLoc.put(id, p.getLocation());
            if (t.chercheur(id)) {
                enfermer(p, t);
            } else {
                devenirCacheur(p, t);
            }
            partie.cadre().msg().send(p, carteTexte);
        }
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : Cache-cache déguisé, "
                + carte.carte().nom() + ", " + TextUtil.count(joueurs.size(), "joueur", "joueurs") + ", "
                + TextUtil.count(t.chercheurs(), "chercheur", "chercheurs") + ".");
        tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
    }

    /** Un chercheur attend dans la salle fermée, aveuglé, pendant que les autres se cachent. */
    private void enfermer(Player p, Traque t) {
        PlanArenePoint s = new PlanArenePoint(carte.salle());
        p.teleport(s.location(partie.world()));
        habillerChercheur(p);
        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 0, false, false,
                false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, PotionEffect.INFINITE_DURATION, 3, false, false,
                false));
        long sec = Math.max(0, (t.debutChasse() - System.currentTimeMillis() + 999) / 1000);
        partie.cadre().msg().title(p, "<red>Tu cherches !", "<gray>Les autres se cachent… " + TextUtil.count(sec,
                "seconde", "secondes"), 5, 70, 15);
        partie.cadre().msg().send(p, "<red>Tu es chercheur.</red> <gray>Patiente " + TextUtil.count(sec, "seconde",
                "secondes") + " pendant que les autres se cachent. Les cacheurs sont déguisés en objets du décor : "
                + "immobiles, ils deviennent de vrais blocs, bien alignés. Frappe tout ce qui te paraît louche : "
                + TextUtil.count(reglages.coupsPourTrouver(), "coup d'épée suffit", "coups d'épée suffisent")
                + " pour trouver quelqu'un.");
        p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.8f, 0.7f);
    }

    /** Les chercheurs sortent de la salle d'attente : la chasse commence. */
    private void liberer(Traque t) {
        liberes = true;
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (!enJeu(p)) {
                continue;
            }
            if (t.chercheur(id)) {
                p.removePotionEffect(PotionEffectType.BLINDNESS);
                p.removePotionEffect(PotionEffectType.SLOWNESS);
                p.teleport(sortie());
                p.getInventory().setItem(CASE_EPEE, epeeChercheur());
                p.getInventory().setHeldItemSlot(CASE_EPEE);
                partie.cadre().msg().title(p, "<red>À toi de chercher !", "<gray>Frappe les objets louches", 0, 50, 10);
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.6f, 1.2f);
            } else if (t.cacheur(id)) {
                partie.cadre().msg().title(p, "", "<red>Les chercheurs arrivent !", 0, 40, 10);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuDeguisement) {
                    p.closeInventory();
                }
            }
        }
    }

    private Location sortie() {
        List<fr.leqg.minijeux.jeu.PlanArene.Point> s = carte.sorties();
        fr.leqg.minijeux.jeu.PlanArene.Point pt = s.get(Math.floorMod(sortieSuivante++, s.size()));
        return new PlanArenePoint(pt).location(partie.world());
    }

    /** Un joueur devient (ou commence) cacheur : invisible, déguisé, avec ses objets. */
    private void devenirCacheur(Player p, Traque t) {
        UUID id = p.getUniqueId();
        List<Deguisement> ds = carte.deguisements();
        Deguisement d = ds.get(hasard.nextInt(ds.size()));
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false,
                false, false));
        if (reglages.defense()) {
            p.getInventory().setItem(CASE_EPEE, objet(Material.WOODEN_SWORD, "defense", "<gray>Épée en bois",
                    List.of("<gray>Pour repousser un chercheur.", "<gray>Elle ne fait pas de mal.")));
        }
        if (!t.solo()) {
            p.getInventory().setItem(CASE_PROVOCATION, objet(Material.GOAT_HORN, "provocation",
                    "<light_purple>Provoquer", List.of("<gray>Clic droit : tu fais un bruit.",
                            "<gray>Ça te trahit, mais ça rapporte " + TextUtil.count(Traque.POINTS_PROVOCATION, "point",
                                    "points") + ".")));
        }
        p.getInventory().setHeldItemSlot(CASE_EPEE);
        deguiser(p, d, false);
        long sec = Math.max(0, (t.debutChasse() - System.currentTimeMillis() + 999) / 1000);
        if (t.solo()) {
            partie.cadre().msg().title(p, "<aqua>Visite de la carte", "<gray>Essaie les déguisements", 5, 60, 10);
            partie.cadre().msg().send(p, "<aqua>Cache-cache</aqua> <gray>: visite de la carte. Essaie les déguisements "
                    + "(le bloc dans ta main) et reste immobile " + TextUtil.count(reglages.solideSec(), "seconde",
                    "secondes") + " pour devenir un vrai bloc.");
            ouvrirMenu(p);
        } else {
            partie.cadre().msg().title(p, "<green>Cache-toi !", "<gray>Tu as " + TextUtil.count(sec, "seconde",
                    "secondes"), 5, 60, 10);
            partie.cadre().msg().send(p, "<green>Tu es cacheur.</green> <gray>Tu es déguisé en <white>"
                    + d.simple() + "</white> (clic droit sur le bloc dans ta main pour en changer, pendant le temps pour se "
                    + "cacher). Mets-toi parmi des objets pareils et reste immobile " + TextUtil.count(
                    reglages.solideSec(), "seconde", "secondes") + " : tu deviens un vrai bloc. Tu gagnes si tu n'es pas "
                    + "trouvé à la fin.");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
            ouvrirMenu(p);
        }
    }

    /** Met (ou change) le déguisement d'un cacheur. */
    void deguiser(Player p, Deguisement d, boolean annoncer) {
        Traque t = traque;
        if (t == null) {
            return;
        }
        UUID id = p.getUniqueId();
        BlockData bloc;
        try {
            bloc = Bukkit.createBlockData(d.etat().startsWith("minecraft:") ? d.etat() : "minecraft:" + d.etat());
        } catch (IllegalArgumentException e) {
            bloc = Material.BARREL.createBlockData();
        }
        Cache c = caches.get(id);
        if (c == null) {
            c = new Cache(id, d, bloc, reglages.solideSec() * 1000L);
            caches.put(id, c);
        } else {
            redevenirMobile(p, c);
            c.deguisement = d;
            c.bloc = bloc;
            c.camouflage.oublier();
            if (c.vue != null) {
                c.vue.setBlock(bloc);
            }
        }
        if (c.vue == null || !c.vue.isValid()) {
            BlockData b = bloc;
            Location l = p.getLocation();
            c.vue = partie.world().spawn(new Location(l.getWorld(), l.getX() - 0.5, l.getY(), l.getZ() - 0.5),
                    BlockDisplay.class, x -> {
                        x.setBlock(b);
                        x.setPersistent(false);
                        x.setTeleportDuration(2);
                        x.setViewRange(1.5f);
                    });
        }
        t.deguiser(id, d.simple());
        p.getInventory().setItem(CASE_DEGUISEMENT, objetDeguisement(d));
        aMasquer.add(id);
        if (annoncer) {
            annonce(p, 2500, "<gray>Te voilà déguisé en <white>" + d.simple() + "</white>.");
            p.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.7f, 1.3f);
        }
    }

    /** Un message ponctuel dans la barre d'action, gardé {@code ms} avant que l'état permanent ne revienne. */
    private void annonce(Player p, long ms, String texte) {
        partie.cadre().msg().actionBar(p, ms, texte);
        barreTenue.put(p.getUniqueId(), System.currentTimeMillis() + ms);
    }

    /** Le menu des déguisements de la carte. */
    void ouvrirMenu(Player p) {
        if (!peutChanger(p, false)) {
            return;
        }
        p.openInventory(new MenuDeguisement(this, p).getInventory());
    }

    /** Peut-il changer de déguisement maintenant (pendant le temps pour se cacher, ou en visite) ? */
    boolean peutChanger(Player p, boolean dire) {
        Traque t = traque;
        boolean ok = t != null && enJeu(p) && t.cacheur(p.getUniqueId()) && resultat == null
                && (t.phase() == Traque.Phase.CACHETTE || t.solo());
        if (!ok && dire && t != null && t.cacheur(p.getUniqueId())) {
            annonce(p, 2500, "<gray>Trop tard : on ne change plus de déguisement pendant la "
                    + "chasse.");
        }
        return ok;
    }

    int exemplaires(Deguisement d) {
        return exemplaires.getOrDefault(d.etat(), 0);
    }

    List<String> coins(Deguisement d) {
        PlanCache.Cachettes c = cachettes.get(d.id());
        return c == null ? List.of() : c.coins();
    }

    @Nullable Deguisement deguisementDe(UUID id) {
        Cache c = caches.get(id);
        return c == null ? null : c.deguisement;
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick
    // ════════════════════════════════════════════════════════════

    private void chaqueTick() {
        Traque t = traque;
        if (t == null || resultat != null) {
            return;
        }
        if (partie.etat() != Cycle.Etat.EN_COURS) {
            return;
        }
        try {
            ticks++;
            long now = System.currentTimeMillis();
            if (t.avancer(now) || !liberes && t.phase() == Traque.Phase.CHASSE) {
                liberer(t);
            }
            suivre(t, now);
            if (ticks % 2 == 0 || !aMasquer.isEmpty()) {
                masquerObjets(ticks % 2 == 0);
            }
            for (UUID id : t.provocationsAuto(now)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && enJeu(p)) {
                    bruit(p, false);
                }
            }
            if (ticks % 20 == 0) {
                afficher(t, now);
                rafraichir();
            }
        } catch (Throwable e) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "Cache-cache : erreur pendant la partie", e);
        }
    }

    /** Les blocs suivent les cacheurs ; ceux qui ne bougent plus deviennent de vrais blocs (et inversement). */
    private void suivre(Traque t, long now) {
        for (Cache c : List.copyOf(caches.values())) {
            Player p = Bukkit.getPlayer(c.id);
            if (p == null || !enJeu(p) || !t.cacheur(c.id)) {
                continue;
            }
            Location l = p.getLocation();
            if (p.isOnGround()) {
                derniereLoc.put(c.id, l);
            }
            boolean libre = caseLibre(p, l);
            Camouflage.Changement ch = c.camouflage.position(l.getX(), l.getY(), l.getZ(), now, libre);
            if (ch == Camouflage.Changement.SOLIDE) {
                devenirSolide(p, c);
            } else if (ch == Camouflage.Changement.MOBILE) {
                // le camouflage n'est déjà plus solide : le faux bloc est retiré ici
                redevenirMobile(p, c, true);
                annonce(p, 1500, "<yellow>Tu bouges : tu n'es plus un vrai bloc.");
            }
            if (c.camouflage.solide()) {
                if (c.dernierTick > 0 && t.phase() == Traque.Phase.CHASSE) {
                    t.solide(c.id, now - c.dernierTick);
                }
                c.dernierTick = now;
                if (ticks % 5 == 0 && t.phase() == Traque.Phase.CHASSE) {
                    compterFrolements(t, c);
                }
            } else {
                c.dernierTick = -1;
                pres.remove(c.id);
                if (c.vue != null && c.vue.isValid()) {
                    c.vue.teleport(new Location(l.getWorld(), l.getX() - 0.5, l.getY(), l.getZ() - 0.5));
                }
            }
            // la barre d'expérience se remplit pendant qu'il reste immobile (sur une case où il peut devenir un bloc)
            float prog = libre || c.camouflage.solide() ? c.camouflage.progres(now) : 0f;
            if (c.camouflage.coince(now, libre) && ticks % 20 == 10 && barreTenue.getOrDefault(c.id, 0L) <= now) {
                annonce(p, 1800, "<gold>Pas ici :</gold> <gray>il faut une case vide, sur un sol plein (pas un tapis "
                        + "ni une dalle).");
            }
            p.setExp(Math.min(0.999f, prog));
            p.setLevel(c.camouflage.solide() ? 1 : 0);
        }
    }

    /**
     * Les chercheurs qui passent à moins de 3 blocs d'un cacheur figé sans le trouver : chacun compte une fois par
     * passage (il doit s'éloigner à plus de 4 blocs pour compter de nouveau).
     */
    private void compterFrolements(Traque t, Cache c) {
        Set<UUID> deja = pres.computeIfAbsent(c.id, k -> new HashSet<>());
        double cx = c.camouflage.x() + 0.5;
        double cy = c.camouflage.y();
        double cz = c.camouflage.z() + 0.5;
        for (Player o : partie.joueursDansLArene()) {
            if (!t.chercheur(o.getUniqueId()) || !enJeu(o)) {
                continue;
            }
            Location ol = o.getLocation();
            double d2 = (ol.getX() - cx) * (ol.getX() - cx) + (ol.getY() - cy) * (ol.getY() - cy)
                    + (ol.getZ() - cz) * (ol.getZ() - cz);
            if (d2 <= 9 && deja.add(o.getUniqueId())) {
                t.froler(c.id);
            } else if (d2 > 16) {
                deja.remove(o.getUniqueId());
            }
        }
    }

    /** La case de ses pieds peut-elle devenir un vrai bloc (vide, posée sur un vrai sol, personne d'autre dedans) ? */
    private boolean caseLibre(Player p, Location l) {
        if (!p.isOnGround() || p.isInWater()) {
            return false;
        }
        int x = l.getBlockX();
        int y = (int) Math.floor(l.getY() + 0.01);
        int z = l.getBlockZ();
        if (!carte.dansLeJeu(x + 0.5, y, z + 0.5)) {
            return false;
        }
        World w = partie.world();
        Block pieds = w.getBlockAt(x, y, z);
        Block sol = w.getBlockAt(x, y - 1, z);
        if (!pieds.isEmpty() || !sol.getType().isSolid() || sol.isPassable()) {
            return false;
        }
        for (Cache o : caches.values()) {
            if (!o.id.equals(p.getUniqueId()) && o.camouflage.solide() && o.camouflage.x() == x && o.camouflage.y() == y
                    && o.camouflage.z() == z) {
                return false;
            }
        }
        // personne d'autre (en jeu) dans la case : il y serait coincé
        for (Player o : partie.joueursDansLArene()) {
            if (o.equals(p) || o.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location ol = o.getLocation();
            if (Math.abs(ol.getX() - (x + 0.5)) < 0.85 && Math.abs(ol.getZ() - (z + 0.5)) < 0.85
                    && ol.getY() > y - 1.8 && ol.getY() < y + 1) {
                return false;
            }
        }
        return true;
    }

    private void devenirSolide(Player p, Cache c) {
        Location bl = new Location(partie.world(), c.camouflage.x(), c.camouflage.y(), c.camouflage.z());
        for (Player v : partie.joueursDansLArene()) {
            if (v.equals(p)) {
                continue;
            }
            v.sendBlockChange(bl, c.bloc);
            if (c.vue != null) {
                v.hideEntity(partie.cadre().plugin(), c.vue);
            }
        }
        if (c.vue != null && c.vue.isValid()) {
            c.vue.setTeleportDuration(0);
            c.vue.teleport(bl);
            c.vue.setTeleportDuration(2);
        }
        annonce(p, 2500, "<green>■ Tu es un vrai bloc</green> <gray>: ne bouge plus !");
        p.playSound(p.getLocation(), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 0.5f, 1.6f);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.3f, 0.8f);
    }

    /** Un cacheur figé redevient un bloc qui le suit (il a bougé, il est touché, il change de déguisement…). */
    private void redevenirMobile(@Nullable Player p, Cache c) {
        redevenirMobile(p, c, false);
    }

    /** {@code dejaCasse} : le camouflage vient de se défaire tout seul (il a bougé) : il était bien un vrai bloc. */
    private void redevenirMobile(@Nullable Player p, Cache c, boolean dejaCasse) {
        boolean etait = dejaCasse || c.camouflage.solide();
        if (c.camouflage.solide()) {
            c.camouflage.casser(System.currentTimeMillis());
        }
        retirerFauxBloc(c, etait);
        if (c.vue != null && c.vue.isValid()) {
            for (Player v : partie.joueursDansLArene()) {
                v.showEntity(partie.cadre().plugin(), c.vue);
            }
            if (p != null && etait) {
                Location l = p.getLocation();
                c.vue.teleport(new Location(l.getWorld(), l.getX() - 0.5, l.getY(), l.getZ() - 0.5));
            }
        }
        c.dernierTick = -1;
    }

    /** Remet chez les autres le vrai contenu de la case où ce cacheur était figé. */
    private void retirerFauxBloc(Cache c, boolean etait) {
        if (!etait) {
            return;
        }
        Block b = partie.world().getBlockAt(c.camouflage.x(), c.camouflage.y(), c.camouflage.z());
        for (Player v : partie.joueursDansLArene()) {
            if (!v.getUniqueId().equals(c.id)) {
                v.sendBlockChange(b.getLocation(), b.getBlockData());
            }
        }
    }

    /** Les cacheurs sont invisibles, mais leur main resterait visible : les autres ne voient rien dans leurs mains. */
    private void masquerObjets(boolean tous) {
        Map<EquipmentSlot, ItemStack> rien = new EnumMap<>(EquipmentSlot.class);
        ItemStack air = ItemStack.of(Material.AIR);
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
                EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            rien.put(s, air);
        }
        List<Player> la = partie.joueursDansLArene();
        for (Cache c : caches.values()) {
            if (!tous && !aMasquer.contains(c.id)) {
                continue;
            }
            Player h = Bukkit.getPlayer(c.id);
            if (h == null || !enJeu(h) || traque == null || !traque.cacheur(c.id)) {
                continue;
            }
            for (Player v : la) {
                if (!v.equals(h)) {
                    v.sendEquipmentChange(h, rien);
                }
            }
        }
        aMasquer.clear();
    }

    /** Un cacheur vient de changer d'objet en main : on le recache au prochain tick. */
    void masquerBientot(Player p) {
        aMasquer.add(p.getUniqueId());
    }

    /**
     * Ce que voit chacun, revu chaque seconde (un spectateur qui arrive, un faux bloc effacé par le jeu du client) :
     * les faux blocs, les blocs qui suivent, l'invisibilité des cacheurs, la vie qui dit les coups reçus.
     */
    private void rafraichir() {
        Traque t = traque;
        if (t == null) {
            return;
        }
        List<Player> la = partie.joueursDansLArene();
        for (Cache c : caches.values()) {
            Player h = Bukkit.getPlayer(c.id);
            boolean actif = h != null && enJeu(h) && t.cacheur(c.id);
            if (!actif) {
                continue;
            }
            for (Player v : la) {
                if (v.equals(h)) {
                    continue;
                }
                if (c.camouflage.solide()) {
                    v.sendBlockChange(new Location(partie.world(), c.camouflage.x(), c.camouflage.y(), c.camouflage.z()),
                            c.bloc);
                    if (c.vue != null) {
                        v.hideEntity(partie.cadre().plugin(), c.vue);
                    }
                } else if (c.vue != null) {
                    v.showEntity(partie.cadre().plugin(), c.vue);
                }
            }
            if (!h.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
                h.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0,
                        false, false, false));
            }
            double vie = Math.max(1, 20.0 - c.coups * 20.0 / Math.max(1, reglages.coupsPourTrouver()));
            if (Math.abs(h.getHealth() - vie) > 0.01) {
                h.setHealth(Math.min(vie, h.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH) == null ? 20
                        : h.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
            }
        }
        for (Player p : la) {
            if (enJeu(p)) {
                // personne ne s'envole : on ne se fait pas renvoyer du serveur debout sur un faux bloc (le vol est
                // refusé dès qu'il commence, voir l'écouteur)
                if (!p.getAllowFlight()) {
                    p.setAllowFlight(true);
                }
                if (t.chercheur(p.getUniqueId()) && p.getHealth() < 20) {
                    p.setHealth(Math.min(20, p.getHealth() + 2));
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les coups
    // ════════════════════════════════════════════════════════════

    /** Un chercheur a donné un coup dans le vide ou sur un bloc : touche-t-il un cacheur (figé ou non) ? */
    void geste(Player ch) {
        Traque t = traque;
        if (t == null || resultat != null || t.phase() != Traque.Phase.CHASSE || !enJeu(ch) || !t.chercheur(
                ch.getUniqueId())) {
            return;
        }
        Location eye = ch.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        double limite = PORTEE;
        RayTraceResult rb = partie.world().rayTraceBlocks(eye, dir, PORTEE, FluidCollisionMode.NEVER, true);
        if (rb != null) {
            limite = rb.getHitPosition().distance(eye.toVector());
        }
        Player mieux = null;
        double best = Double.MAX_VALUE;
        for (Cache c : caches.values()) {
            Player h = Bukkit.getPlayer(c.id);
            if (h == null || !enJeu(h) || !t.cacheur(c.id)) {
                continue;
            }
            double d;
            if (c.camouflage.solide()) {
                d = Camouflage.rayon(eye.getX(), eye.getY(), eye.getZ(), dir.getX(), dir.getY(), dir.getZ(), PORTEE,
                        c.camouflage.x(), c.camouflage.y(), c.camouflage.z(), c.camouflage.x() + 1,
                        c.camouflage.y() + 1, c.camouflage.z() + 1);
                // le faux bloc n'existe pas pour le serveur : un vrai bloc devant lui l'arrête, pas lui-même
                if (d >= 0 && d > limite + 0.05) {
                    d = -1;
                }
            } else {
                Location l = h.getLocation();
                d = Camouflage.rayon(eye.getX(), eye.getY(), eye.getZ(), dir.getX(), dir.getY(), dir.getZ(), PORTEE,
                        l.getX() - 0.5, l.getY(), l.getZ() - 0.5, l.getX() + 0.5, l.getY() + 1, l.getZ() + 0.5);
                if (d >= 0 && d > limite + 0.05) {
                    d = -1;
                }
            }
            if (d >= 0 && d < best) {
                best = d;
                mieux = h;
            }
        }
        if (mieux != null) {
            coup(ch, mieux);
        }
    }

    /** Un coup d'un chercheur sur un cacheur (de près, ou sur son faux bloc). */
    private void coup(Player ch, Player cible) {
        Traque t = traque;
        if (t == null || !t.chercheur(ch.getUniqueId()) || !t.cacheur(cible.getUniqueId())
                || t.phase() != Traque.Phase.CHASSE) {
            return;
        }
        long now = System.currentTimeMillis();
        Long avant = dernierCoup.get(ch.getUniqueId());
        if (avant != null && now - avant < ATTENTE_COUP_MS) {
            return;
        }
        dernierCoup.put(ch.getUniqueId(), now);
        Cache c = caches.get(cible.getUniqueId());
        if (c == null) {
            return;
        }
        if (c.camouflage.solide()) {
            redevenirMobile(cible, c);
        } else {
            c.camouflage.casser(now);
        }
        c.coups++;
        Location l = cible.getLocation();
        World w = partie.world();
        w.playSound(l, Sound.ENTITY_PLAYER_HURT, 1f, 1.1f);
        w.playSound(l, c.bloc.getSoundGroup().getHitSound(), 1f, 0.8f);
        w.spawnParticle(Particle.BLOCK, l.clone().add(0, 0.5, 0), 18, 0.3, 0.3, 0.3, c.bloc);
        cible.playHurtAnimation(0);
        Vector pousse = cible.getLocation().toVector().subtract(ch.getLocation().toVector()).setY(0);
        if (pousse.lengthSquared() > 1e-4) {
            cible.setVelocity(pousse.normalize().multiply(0.45).setY(0.25));
        }
        int reste = Math.max(0, reglages.coupsPourTrouver() - c.coups);
        if (reste <= 0) {
            trouver(cible, ch);
            return;
        }
        double vie = Math.max(1, 20.0 - c.coups * 20.0 / Math.max(1, reglages.coupsPourTrouver()));
        cible.setHealth(Math.min(cible.getHealth(), vie));
        annonce(cible, 2200, "<red>Tu es touché ! <gray>Encore " + TextUtil.count(reste, "coup",
                "coups") + " et tu es trouvé.");
        partie.cadre().msg().title(cible, "", "<red>Touché ! <gray>Encore " + TextUtil.count(reste, "coup", "coups"),
                0, 22, 6);
        cible.playSound(cible.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        cible.playSound(cible.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8f, 0.7f);
        annonce(ch, 2000, "<green>Touché !</green> <gray>Encore " + TextUtil.count(reste, "coup",
                "coups") + ".");
        ch.playSound(ch.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.6f, 1.2f);
    }

    /** Le cacheur est trouvé : il devient chercheur (ou regarde la fin). */
    private void trouver(Player cible, Player ch) {
        Traque t = traque;
        long now = System.currentTimeMillis();
        if (t == null || !t.trouver(cible.getUniqueId(), ch.getUniqueId(), now)) {
            return;
        }
        UUID id = cible.getUniqueId();
        retirerDeguisement(id, true);
        Location l = cible.getLocation();
        World w = partie.world();
        w.playSound(l, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.8f);
        w.playSound(l, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 0.6f);
        w.spawnParticle(Particle.POOF, l.clone().add(0, 0.8, 0), 25, 0.3, 0.5, 0.3, 0.03);
        String qui = Msg.mini().escapeTags(cible.getName());
        String par = Msg.mini().escapeTags(ch.getName());
        int restent = t.cacheurs();
        String texte = "<gray><white>" + qui + "</white> a été trouvé par <white>" + par + "</white> ! "
                + (restent == 0 ? "Plus aucun cacheur." : TextUtil.count(restent, "cacheur reste", "cacheurs restent")
                + " caché" + (restent > 1 ? "s" : "") + ".");
        for (Player x : partie.joueursDansLArene()) {
            partie.cadre().msg().send(x, texte);
        }
        partie.cadre().msg().title(ch, "", "<green>Tu as trouvé " + qui + " !", 0, 30, 10);
        ch.playSound(ch.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
        if (reglages.trouveDevientChercheur()) {
            devenirChercheur(cible, "<red>Trouvé !", "<gray>Tu cherches maintenant avec eux");
        } else {
            cible.removePotionEffect(PotionEffectType.INVISIBILITY);
            partie.eliminer(cible, null, ch);
        }
    }

    /** Un joueur devient chercheur en pleine chasse (trouvé, ou parce que les chercheurs sont partis). */
    private void devenirChercheur(Player p, String titre, String sousTitre) {
        if (!partie.dansLArene(p)) {
            return;
        }
        retirerDeguisement(p.getUniqueId(), true);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        p.getInventory().clear();
        p.setExp(0);
        p.setLevel(0);
        AttributeVie.soigner(p);
        Traque t = traque;
        if (!liberes && t != null && t.phase() == Traque.Phase.CACHETTE) {
            // promu pendant le temps pour se cacher (les chercheurs sont partis) : il attend avec les chercheurs, aveuglé,
            // sans épée, comme eux ; il ne doit pas voir où les autres se cachent
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuDeguisement) {
                p.closeInventory();
            }
            enfermer(p, t);
            return;
        }
        habillerChercheur(p);
        p.teleport(sortie());
        p.getInventory().setItem(CASE_EPEE, epeeChercheur());
        p.getInventory().setHeldItemSlot(CASE_EPEE);
        partie.cadre().msg().title(p, titre, sousTitre, 0, 50, 10);
        p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.4f, 1.4f);
    }

    /** Retire le déguisement de ce joueur (bloc qui suit, faux bloc) ; {@code montrer} : son vrai équipement revient. */
    private void retirerDeguisement(UUID id, boolean montrer) {
        Cache c = caches.remove(id);
        if (c == null) {
            return;
        }
        retirerFauxBloc(c, c.camouflage.solide());
        if (c.vue != null) {
            c.vue.remove();
        }
        Player h = Bukkit.getPlayer(id);
        if (montrer && h != null && partie.dansLArene(h)) {
            Map<EquipmentSlot, ItemStack> vrai = new EnumMap<>(EquipmentSlot.class);
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
                    EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack it = h.getInventory().getItem(s);
                vrai.put(s, it == null ? ItemStack.of(Material.AIR) : it);
            }
            for (Player v : partie.joueursDansLArene()) {
                if (!v.equals(h)) {
                    v.sendEquipmentChange(h, vrai);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les provocations
    // ════════════════════════════════════════════════════════════

    private static final Sound[] BRUITS = {Sound.ENTITY_CAT_AMBIENT, Sound.ENTITY_CHICKEN_AMBIENT,
            Sound.ENTITY_VILLAGER_AMBIENT, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, Sound.ENTITY_GOAT_SCREAMING_AMBIENT,
            Sound.BLOCK_NOTE_BLOCK_BELL, Sound.ENTITY_PARROT_AMBIENT, Sound.ENTITY_FROG_AMBIENT};

    /** Un cacheur fait un bruit (volontaire : des points ; automatique : la seconde moitié de la chasse). */
    private void bruit(Player p, boolean volontaire) {
        Traque t = traque;
        if (t == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (volontaire) {
            long attente = t.attenteProvocation(p.getUniqueId(), now);
            if (t.phase() != Traque.Phase.CHASSE) {
                annonce(p, 2000, "<gray>Attends que la chasse commence pour provoquer.");
                return;
            }
            if (!t.provoquer(p.getUniqueId(), now)) {
                if (attente > 0) {
                    annonce(p, 1500, "<gray>Encore " + TextUtil.count((attente + 999) / 1000,
                            "seconde", "secondes") + " avant de provoquer.");
                }
                return;
            }
            annonce(p, 2000, "<light_purple>Provocation !</light_purple> <gray>+"
                    + TextUtil.count(Traque.POINTS_PROVOCATION, "point", "points"));
            partie.cadre().msg().title(p, "", "<light_purple>Provocation ! <gray>+" + TextUtil.count(
                    Traque.POINTS_PROVOCATION, "point", "points"), 0, 30, 6);
            p.setCooldown(Material.GOAT_HORN, ATTENTE_PROVOCATION_SEC * 20);
        }
        Location l = p.getLocation().add(0, 0.6, 0);
        Sound s = BRUITS[hasard.nextInt(BRUITS.length)];
        partie.world().playSound(l, s, 1.6f, 0.8f + (float) hasard.nextDouble() * 0.5f);
        // des notes bien visibles au-dessus de lui (les chercheurs les voient de loin), plus une petite gerbe
        for (int i = 0; i < 4; i++) {
            final int k = i;
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> {
                if (resultat == null && partie.dansLArene(p)) {
                    Location ll = p.getLocation().add(0, 1.4 + k * 0.25, 0);
                    partie.world().spawnParticle(Particle.NOTE, ll, 4, 0.35, 0.25, 0.35, 1);
                }
            }, i * 5L);
        }
        partie.world().spawnParticle(Particle.WAX_OFF, l.clone().add(0, 0.9, 0), 10, 0.3, 0.4, 0.3, 0.5);
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes des joueurs
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event ev) {
        Traque t = traque;
        switch (ev) {
            case EntityDamageByEntityEvent d -> {
                d.setCancelled(true); // personne ne prend de vrais dégâts : le jeu compte les coups
                if (t == null || resultat != null || !(d.getEntity() instanceof Player cible) || !enJeu(cible)
                        || !d.getDamager().equals(p)) {
                    return;
                }
                if (t.chercheur(p.getUniqueId()) && t.cacheur(cible.getUniqueId())) {
                    coup(p, cible);
                } else if (t.cacheur(p.getUniqueId()) && t.chercheur(cible.getUniqueId()) && reglages.defense()
                        && t.phase() == Traque.Phase.CHASSE) {
                    // l'épée en bois repousse un peu, sans faire de mal
                    Vector pousse = cible.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
                    if (pousse.lengthSquared() > 1e-4) {
                        cible.setVelocity(pousse.normalize().multiply(0.7).setY(0.3));
                    }
                    partie.world().playSound(cible.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.8f, 1.2f);
                }
            }
            case PlayerInteractEvent i -> {
                if (i.getAction() == Action.PHYSICAL) {
                    i.setCancelled(true); // la terre labourée ne s'abîme pas
                    return;
                }
                if (i.getAction() == Action.LEFT_CLICK_AIR || i.getAction() == Action.LEFT_CLICK_BLOCK) {
                    i.setCancelled(true);
                    return; // le coup est vu par le geste du bras (écouteur)
                }
                Block b = i.getClickedBlock();
                if (b != null && i.getAction() == Action.RIGHT_CLICK_BLOCK && !ouvrable(b.getType())) {
                    i.setUseInteractedBlock(Event.Result.DENY); // les portes s'ouvrent, rien d'autre
                }
                if (i.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                if (estObjet(i.getItem(), "deguisement")) {
                    i.setCancelled(true);
                    if (peutChanger(p, true)) {
                        ouvrirMenu(p);
                    }
                } else if (estObjet(i.getItem(), "provocation")) {
                    i.setCancelled(true);
                    if (t != null && t.cacheur(p.getUniqueId())) {
                        bruit(p, true);
                    }
                }
            }
            case PlayerInteractEntityEvent i -> i.setCancelled(true);
            case InventoryClickEvent c -> c.setCancelled(true); // les objets restent en place
            default -> {
            }
        }
    }

    /** Ce qu'on a le droit d'ouvrir : les portes et les portillons. */
    static boolean ouvrable(Material m) {
        String n = m.name();
        return n.endsWith("_DOOR") || n.endsWith("_FENCE_GATE");
    }

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        Traque t = traque;
        if (t == null || t.role(p.getUniqueId()) == null) {
            return false;
        }
        // une chute (ou /kill) : personne ne meurt au cache-cache ; il revient en jeu
        AttributeVie.soigner(p);
        p.setFallDistance(0);
        if (t.chercheur(p.getUniqueId())) {
            p.teleport(liberes || t.phase() == Traque.Phase.CHASSE ? sortie() : new PlanArenePoint(carte.salle())
                    .location(partie.world()));
        } else {
            Location l = derniereLoc.get(p.getUniqueId());
            p.teleport(l != null && l.getWorld() != null && l.getWorld().equals(partie.world()) ? l : sortie());
            Cache c = caches.get(p.getUniqueId());
            if (c != null) {
                redevenirMobile(p, c);
            }
        }
        return true;
    }

    @Override
    public void elimine(Participant part, @Nullable Player killer) {
        if (part.statut() != Participant.Statut.PARTI) {
            return; // éliminé par le jeu (trouvé) : déjà pris en compte
        }
        Traque t = traque;
        retirerDeguisement(part.id(), false);
        oublier(part.id());
        if (t == null || resultat != null) {
            return;
        }
        UUID elu = t.partir(part.id(), System.currentTimeMillis());
        if (elu != null) {
            Player p = Bukkit.getPlayer(elu);
            if (p != null && partie.dansLArene(p)) {
                devenirChercheur(p, "<red>Tu cherches !", "<gray>Les chercheurs sont partis");
                for (Player x : partie.joueursDansLArene()) {
                    if (!x.equals(p)) {
                        partie.cadre().msg().send(x, "<gray>Les chercheurs sont partis : <white>"
                                + Msg.mini().escapeTags(p.getName()) + "</white> cherche maintenant.");
                    }
                }
            }
        }
    }

    /** Retire ce que la partie montre à ce joueur (barre, heure, équipe), sans toucher à son état. */
    private void oublier(UUID id) {
        Player pl = Bukkit.getPlayer(id);
        if (pl != null) {
            pl.hideBossBar(barre);
            if (heureVue.remove(id)) {
                pl.resetPlayerTime();
            }
            retirerEquipe(id);
        }
        barreVue.remove(id);
        dernierCoup.remove(id);
    }

    // ════════════════════════════════════════════════════════════
    //  Ce que voit chacun
    // ════════════════════════════════════════════════════════════

    /** Un joueur de cette partie, en vie, dans l'arène, en jeu (pas spectateur). */
    boolean enJeu(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.enVie() && partie.dansLArene(p) && p.getGameMode() != GameMode.SPECTATOR
                && traque != null && traque.role(p.getUniqueId()) != null && !traque.parti(p.getUniqueId());
    }

    private void afficher(Traque t, long now) {
        String nom;
        float progres;
        BossBar.Color couleur;
        if (t.phase() == Traque.Phase.CACHETTE) {
            long reste = Math.max(0, t.debutChasse() - now);
            nom = t.solo() ? "<aqua>Visite · essaie les déguisements" : "<yellow>Les chercheurs sortent dans <white>"
                    + secondes(reste);
            progres = Math.clamp(reste / (float) Math.max(1, t.cachetteMs()), 0f, 1f);
            couleur = BossBar.Color.YELLOW;
        } else {
            long reste = Math.max(0, t.finChasse() - now);
            progres = Math.clamp(reste / (float) Math.max(1, t.chasseMs()), 0f, 1f);
            boolean bruit = !t.solo() && reglages.provocationSec() > 0 && now >= t.moitie();
            couleur = bruit ? BossBar.Color.PURPLE : BossBar.Color.BLUE;
            nom = t.solo() ? "<aqua>Visite · <white>" + minutes(reste / 1000) : (bruit
                    ? "<light_purple>Les cacheurs font du bruit · <white>" : "<#8ec5fc>Temps restant · <white>")
                    + minutes(reste / 1000);
        }
        barre.name(Msg.mm(nom));
        barre.progress(progres);
        barre.color(couleur);
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (barreVue.add(id)) {
                p.showBossBar(barre);
            }
            if (!partie.cadre().tempsDuMonde() && heureVue.add(id)) {
                p.setPlayerTime(carte.heure(), false);
            }
            cacherLesPseudos(p);
            if (enJeu(p)) {
                String ab = barreAction(p, t, now);
                if (!ab.isEmpty() && barreTenue.getOrDefault(id, 0L) <= now) {
                    partie.cadre().msg().actionBar(p, ab);
                }
            }
        }
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                if (pl != null) {
                    pl.hideBossBar(barre);
                }
                barreVue.remove(id);
            }
        }
        // un spectateur reparti au salon : ses pseudos se revoient
        for (UUID id : new ArrayList<>(equipeVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                retirerEquipe(id);
            }
        }
    }

    private String barreAction(Player p, Traque t, long now) {
        UUID id = p.getUniqueId();
        if (t.chercheur(id)) {
            if (t.phase() == Traque.Phase.CACHETTE) {
                return "<gray>Les autres se cachent… <white>" + secondes(t.debutChasse() - now);
            }
            return "<red>" + TextUtil.count(t.cacheurs(), "cacheur encore caché", "cacheurs encore cachés");
        }
        Cache c = caches.get(id);
        if (c == null) {
            return "";
        }
        String quoi = "<white>" + c.deguisement.titre() + "</white>";
        if (c.camouflage.solide()) {
            return "<green>■ Vrai bloc</green> <dark_gray>·</dark_gray> " + quoi;
        }
        return "<yellow>□ Immobile " + TextUtil.count(reglages.solideSec(), "seconde", "secondes")
                + " pour te figer</yellow> <dark_gray>·</dark_gray> " + quoi;
    }

    /** Les pseudos ne s'affichent pas au-dessus des têtes (ils trahiraient les cacheurs), et on se traverse. */
    private void cacherLesPseudos(Player viewer) {
        UUID id = viewer.getUniqueId();
        Scoreboard sb = partie.cadre().tableau().scoreboard(id);
        if (sb == null) {
            return;
        }
        boolean cacher = resultat == null;
        Team t = sb.getTeam(EQUIPE_CACHEE);
        if (!cacher) {
            if (t != null) {
                t.unregister();
            }
            return;
        }
        if (t == null) {
            t = sb.registerNewTeam(EQUIPE_CACHEE);
            t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            // on passe à travers les autres : on ne se cogne pas à un cacheur invisible
            t.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            t.setCanSeeFriendlyInvisibles(false);
        }
        for (Participant part : partie.participants()) {
            if (!t.hasEntry(part.nom())) {
                t.addEntry(part.nom());
            }
        }
        equipeVue.add(id);
    }

    private void retirerEquipe(UUID id) {
        equipeVue.remove(id);
        Scoreboard sb = partie.cadre().tableau().scoreboard(id);
        Team t = sb == null ? null : sb.getTeam(EQUIPE_CACHEE);
        if (t != null) {
            t.unregister();
        }
    }

    /** L'équipe retirée à tous ceux qui l'ont reçue (les spectateurs aussi : ils ne sont pas des participants). */
    private void retirerEquipes() {
        for (Participant part : partie.participants()) {
            retirerEquipe(part.id());
        }
        for (UUID id : new ArrayList<>(equipeVue)) {
            retirerEquipe(id);
        }
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        return null; // les cacheurs restants sont dans les lignes du jeu
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        Traque t = traque;
        if (t == null || resultat != null) {
            return "<gold>Partie terminée";
        }
        long ms = System.currentTimeMillis();
        if (t.phase() == Traque.Phase.CACHETTE) {
            return "<#8ec5fc>" + (t.solo() ? "Visite" : "Les chercheurs dans :") + "</#8ec5fc> <white>"
                    + secondes(t.debutChasse() - ms);
        }
        return "<#8ec5fc>Temps :</#8ec5fc> <white>" + minutes(Math.max(0, t.finChasse() - ms) / 1000);
    }

    @Override
    public List<String> lignes(Player viewer) {
        Traque t = traque;
        List<String> out = new ArrayList<>();
        if (t == null) {
            return out;
        }
        UUID id = viewer.getUniqueId();
        Traque.Role r = t.role(id);
        out.add("");
        if (r != null && !t.parti(id)) {
            String role = t.solo() ? "<aqua>Visite" : t.elimine(id) ? "<dark_gray>Trouvé" : "<" + r.couleur() + ">"
                    + r.nom();
            out.add("<gray>Ton rôle : " + role);
            Cache c = caches.get(id);
            if (c != null) {
                out.add("<gray>Déguisement : <white>" + c.deguisement.titre());
                out.add(c.camouflage.solide() ? "<green>■ Tu es un vrai bloc" : "<yellow>□ Tu bouges");
            }
        }
        if (!t.solo()) {
            out.add("<gray>Cacheurs : <green>" + t.cacheurs() + "</green> <dark_gray>·</dark_gray> <gray>Chercheurs : "
                    + "<red>" + t.chercheurs());
        }
        out.add("");
        out.add("<gray>Carte : <aqua>" + carte.carte().nom());
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  La fin
    // ════════════════════════════════════════════════════════════

    @Override
    public Classement.@Nullable Resultat fin() {
        Traque t = traque;
        if (t == null || partie.presents() == 0) {
            return null; // désertée : le cadre s'en occupe, rien n'est compté
        }
        if (resultat != null) {
            return resultat;
        }
        if (t.injouableAvantLaChasse()) {
            arreterAvantLaChasse(t);
            return null;
        }
        t.juger(System.currentTimeMillis());
        if (!t.finie()) {
            return null;
        }
        return conclure(t);
    }

    /**
     * Un camp est vide avant même la chasse (les autres sont partis) : ce n'est pas une vraie partie. Elle est arrêtée
     * (rien n'est compté, personne ne gagne), au tick suivant (jamais pendant le tick du cadre).
     */
    private void arreterAvantLaChasse(Traque t) {
        if (arretDemande) {
            return;
        }
        arretDemande = true;
        String qui = t.chercheurs() == 0 ? "Plus aucun chercheur" : "Plus aucun cacheur";
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, "<gray>" + qui + " avant la chasse : la partie s'arrête, rien n'est compté.");
        }
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : Cache-cache arrêté avant la "
                + "chasse (" + qui.toLowerCase(java.util.Locale.ROOT) + ").");
        Bukkit.getScheduler().runTask(partie.cadre().plugin(), () -> {
            if (partie.etat() == Cycle.Etat.EN_COURS) {
                partie.arreter(false);
            }
        });
    }

    @Override
    public Classement.Resultat finAuTemps() {
        Traque t = traque;
        if (t == null) {
            return Classement.Resultat.aucun();
        }
        if (resultat != null) {
            return resultat;
        }
        t.juger(Math.max(System.currentTimeMillis(), t.finChasse()));
        return conclure(t);
    }

    private Classement.Resultat conclure(Traque t) {
        compte = true;
        finA = System.currentTimeMillis();
        resultat = t.solo() ? Classement.Resultat.sansGagnant("Visite terminée")
                : Classement.Resultat.equipe(t.gagnants(), false, t.phraseVictoire());
        // tout le monde se montre : plus de blocs qui suivent, plus de faux blocs, plus d'invisibilité
        for (UUID id : new ArrayList<>(caches.keySet())) {
            Player h = Bukkit.getPlayer(id);
            if (h != null && partie.dansLArene(h)) {
                Location l = h.getLocation();
                partie.world().spawnParticle(Particle.POOF, l.clone().add(0, 0.8, 0), 20, 0.3, 0.5, 0.3, 0.02);
                h.removePotionEffect(PotionEffectType.INVISIBILITY);
                h.getInventory().setItem(CASE_PROVOCATION, null);
                h.getInventory().setItem(CASE_DEGUISEMENT, null);
            }
            retirerDeguisement(id, true);
        }
        for (Player p : partie.joueursDansLArene()) {
            p.removePotionEffect(PotionEffectType.BLINDNESS);
            p.removePotionEffect(PotionEffectType.SLOWNESS);
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuDeguisement) {
                p.closeInventory();
            }
            p.setExp(0);
            p.setLevel(0);
            cacherLesPseudos(p);
        }
        for (String ligne : recapitulatif(t)) {
            for (Player p : partie.joueursDansLArene()) {
                partie.cadre().msg().raw(p, ligne);
            }
            partie.cadre().plugin().getLogger().info("[Cache-cache " + partie.id() + "] " + Msg.plain(Msg.mm(ligne)));
        }
        return resultat;
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        Traque t = traque;
        if (t == null || t.solo() || t.raison() == Traque.Raison.AUCUNE) {
            return null;
        }
        return new String[]{(t.cacheursGagnent() ? "<green>" : "<red>") + Msg.mini().escapeTags(t.phraseVictoire()),
                t.sousTitreFin()};
    }

    /** Le récapitulatif : qui a gagné, les survivants, le meilleur chercheur, la plus longue cachette, le déguisement. */
    List<String> recapitulatif(Traque t) {
        long now = finA > 0 ? finA : System.currentTimeMillis();
        List<String> out = new ArrayList<>();
        out.add("<dark_gray>━━━━━━━━ <green>Cache-cache</green> <dark_gray>━━━━━━━━");
        if (t.solo()) {
            if (!t.joueurs().isEmpty()) {
                out.add("<gray>Visite terminée : " + TextUtil.count(t.solideMs(t.joueurs().getFirst()) / 1000,
                        "seconde passée", "secondes passées") + " en vrai bloc.");
            }
            return out;
        }
        out.add((t.cacheursGagnent() ? "<green>" : "<red>") + t.phraseVictoire() + "</" + (t.cacheursGagnent() ? "green"
                : "red") + "> <gray>" + Msg.mini().escapeTags(t.explication()));
        List<String> meilleurs = t.meilleursChercheurs();
        if (!meilleurs.isEmpty() && t.maxTrouves() > 0) {
            out.add("<gray>Meilleur chercheur : <white>" + Msg.mini().escapeTags(Classement.liste(meilleurs))
                    + "</white> (" + TextUtil.count(t.maxTrouves(), "cacheur trouvé", "cacheurs trouvés") + ").");
        }
        Map.Entry<List<String>, Long> survie = t.plusLonguesSurvies(now);
        if (survie != null && survie.getValue() > 0) {
            List<String> noms = survie.getKey();
            String qui = "<white>" + Msg.mini().escapeTags(Classement.liste(noms)) + "</white>";
            boolean bout = t.cacheursGagnent() && survie.getValue() >= t.chasseMs() - 1000;
            if (bout) {
                out.add("<gray>Jusqu'au bout : " + qui + (noms.size() > 1 ? " ont tenu " : " a tenu ")
                        + "toute la chasse (" + minutes(survie.getValue() / 1000) + ").");
            } else {
                out.add("<gray>Plus longue cachette : " + qui + " (" + minutes(survie.getValue() / 1000) + ").");
            }
        }
        List<Traque.Recompense> degs = t.meilleursDeguisements();
        if (!degs.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (Traque.Recompense r : degs) {
                parts.add("<white>" + Msg.mini().escapeTags(r.nom()) + "</white> (" + Msg.mini().escapeTags(
                        r.deguisement()) + ")");
            }
            out.add("<gray>Meilleur" + (degs.size() > 1 ? "s déguisements" : " déguisement") + " : "
                    + String.join(", ", parts) + ", " + minutes(degs.getFirst().solideMs() / 1000)
                    + " en vrai bloc sans bouger.");
        }
        Map.Entry<List<String>, Integer> froles = t.plusFroles();
        if (froles != null) {
            List<String> noms = froles.getKey();
            out.add("<gray>Sang-froid : <white>" + Msg.mini().escapeTags(Classement.liste(noms)) + "</white>, frôlé"
                    + (noms.size() > 1 ? "s" : "") + " " + TextUtil.count(froles.getValue(), "fois", "fois")
                    + " par un chercheur sans " + (noms.size() > 1 ? "être trouvés." : "être trouvé."));
        }
        if (!t.journal().isEmpty()) {
            out.add("<gray>Ce qui s'est passé :");
            for (Traque.Prise p : t.journal()) {
                out.add("<dark_gray>·</dark_gray> <gray>" + minutes(p.quand() / 1000) + "</gray> <white>"
                        + Msg.mini().escapeTags(t.nom(p.chercheur())) + "</white> <gray>a trouvé</gray> <white>"
                        + Msg.mini().escapeTags(t.nom(p.cacheur())) + "</white>");
            }
        }
        List<String> partis = t.partis();
        if (!partis.isEmpty()) {
            out.add("<gray>" + Msg.mini().escapeTags(Classement.liste(partis)) + (partis.size() > 1
                    ? " ont quitté la partie." : " a quitté la partie."));
        }
        return out;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Traque t = traque;
        UUID id = viewer.getUniqueId();
        if (t == null || t.solo() || t.role(id) == null) {
            return null;
        }
        long now = finA > 0 ? finA : System.currentTimeMillis();
        int points = t.points(id, now);
        String pts = TextUtil.count(points, "point", "points");
        if (now < t.debutChasse()) {
            return "<gray>Partie arrêtée avant la chasse : rien n'est compté.";
        }
        if (t.chercheurDuDebut(id)) {
            return "<gray>Tu cherchais : " + TextUtil.count(t.trouves(id), "cacheur trouvé", "cacheurs trouvés") + " · "
                    + pts + ".";
        }
        String tenu = "tu as tenu <white>" + minutes(t.survieMs(id, now) / 1000) + "</white>";
        String prises = t.trouves(id) > 0 ? ", puis " + TextUtil.count(t.trouves(id), "cacheur trouvé",
                "cacheurs trouvés") : "";
        if (!t.trouve(id)) {
            tenu = "T" + tenu.substring(1);
        }
        return "<gray>" + (t.trouve(id) ? "Trouvé : " : "<green>Jamais trouvé !</green> <gray>") + tenu + prises
                + (t.provocations(id) > 0 ? ", " + TextUtil.count(t.provocations(id), "provocation", "provocations") : "")
                + " · " + pts + ".";
    }

    @Override
    public void finir() {
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
        for (UUID id : new ArrayList<>(caches.keySet())) {
            retirerDeguisement(id, false);
        }
        retirerEquipes();
        compterStats();
    }

    /** Les statistiques (seulement une vraie partie, jouée jusqu'au bout). */
    private void compterStats() {
        Traque t = traque;
        if (statsComptees || !compte || t == null || t.solo() || finA > 0 && finA < t.debutChasse()) {
            return;
        }
        statsComptees = true;
        try {
            String base = "mj." + CacheCache.ID + ".";
            for (UUID id : t.joueurs()) {
                String role = t.chercheurDuDebut(id) ? "chercheur" : "cacheur";
                fr.leqg.core.stats.Compteurs.ajouter(id, base + "role." + role, 1);
                if (t.gagne(id)) {
                    // la victoire compte dans le camp où il a fini (un cacheur trouvé gagne avec les chercheurs)
                    fr.leqg.core.stats.Compteurs.ajouter(id, base + "victoires." + (t.chercheur(id) ? "chercheur"
                            : "cacheur"), 1);
                }
                if (t.trouves(id) > 0) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, base + "trouves", t.trouves(id));
                }
                if (!t.chercheurDuDebut(id) && !t.trouve(id) && !t.parti(id)) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, base + "survecu", 1);
                }
                if (t.provocations(id) > 0) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, base + "provocations", t.provocations(id));
                }
            }
        } catch (Throwable e) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Cache-cache : stats", e);
        }
    }

    @Override
    public void nettoyer() {
        for (UUID id : new ArrayList<>(caches.keySet())) {
            retirerDeguisement(id, false);
        }
        Traque tr = traque;
        if (compte && tr != null && !tr.solo()) {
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
        retirerEquipes();
        for (Participant part : partie.participants()) {
            Player pl = Bukkit.getPlayer(part.id());
            if (pl != null && partie.dansLArene(pl)) {
                pl.removePotionEffect(PotionEffectType.INVISIBILITY);
                pl.removePotionEffect(PotionEffectType.BLINDNESS);
                pl.removePotionEffect(PotionEffectType.SLOWNESS);
                if (pl.getGameMode() != GameMode.SPECTATOR && pl.getGameMode() != GameMode.CREATIVE) {
                    pl.setAllowFlight(false);
                }
            }
        }
    }

    static final long REVANCHE_TICKS = 40;

    /** Au salon, une revanche proposée à ceux qui ont joué jusqu'au bout (un clic pour rejoindre la file). */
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
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + CacheCache.ID
                    + "'><hover:show_text:'<gray>Rejoindre la file du Cache-cache'><green>[Rejouer au Cache-cache "
                    + "déguisé]</green></hover></click>");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les objets
    // ════════════════════════════════════════════════════════════

    private void habillerChercheur(Player p) {
        p.getInventory().setChestplate(tenue(Material.LEATHER_CHESTPLATE, Color.fromRGB(0xB0, 0x2E, 0x26)));
        p.getInventory().setBoots(tenue(Material.LEATHER_BOOTS, Color.fromRGB(0x3B, 0x1F, 0x1A)));
    }

    private static ItemStack tenue(Material m, Color c) {
        ItemStack it = objet(m, "tenue", "<red>Tenue de chercheur", List.of());
        it.editMeta(LeatherArmorMeta.class, lm -> {
            lm.setColor(c);
            lm.setUnbreakable(true);
            lm.addItemFlags(ItemFlag.HIDE_DYE, ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        });
        return it;
    }

    static ItemStack epeeChercheur() {
        ItemStack it = objet(Material.IRON_SWORD, "epee", "<red>Épée du chercheur", List.of(
                "<gray>Frappe les objets louches :", "<gray>un cacheur s'y cache peut-être."));
        it.editMeta(m -> {
            m.setUnbreakable(true);
            m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        });
        return it;
    }

    /** L'objet du menu et de la main pour un déguisement (la plante d'un pot, l'objet d'un bloc). */
    static Material icone(Deguisement d) {
        String id = Maquette.id(d.etat());
        String n = id.substring(id.indexOf(':') + 1).toUpperCase(java.util.Locale.ROOT);
        Material m = Material.matchMaterial(n);
        if (m != null && m.isItem() && !m.isAir()) {
            return m;
        }
        if (n.startsWith("POTTED_")) {
            Material p = Material.matchMaterial(n.substring("POTTED_".length()));
            if (p != null && p.isItem()) {
                return p;
            }
            return Material.FLOWER_POT;
        }
        return Material.BARREL;
    }

    static ItemStack objetDeguisement(Deguisement d) {
        return objet(icone(d), "deguisement", "<green>Déguisement : <white>" + d.titre(), List.of(
                "<gray>Clic droit : changer de déguisement", "<gray>(pendant le temps pour se cacher)."));
    }

    static ItemStack objet(Material m, String quoi, String nom, List<String> lignes) {
        ItemStack it = ItemStack.of(m);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
        if (!lignes.isEmpty()) {
            it.setData(DataComponentTypes.LORE, ItemLore.lore(lignes.stream().map(s -> Msg.mm("<!i>" + s)).toList()));
        }
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, quoi));
        Keys.markCustom(it);
        return it;
    }

    static boolean estObjet(@Nullable ItemStack it, String quoi) {
        if (it == null || !it.hasItemMeta()) {
            return false;
        }
        return quoi.equals(it.getItemMeta().getPersistentDataContainer().get(Keys.of(OBJET), PersistentDataType.STRING));
    }

    static String minutes(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    static String secondes(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return s + " s";
    }

    // ── petits outils ──

    /** Un point de la carte en position du monde. */
    private record PlanArenePoint(fr.leqg.minijeux.jeu.PlanArene.Point p) {
        Location location(World w) {
            return new Location(w, p.x(), p.y(), p.z(), p.yaw(), p.pitch());
        }
    }

    /** Remettre la vie au plus haut. */
    private static final class AttributeVie {
        static void soigner(Player p) {
            var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            p.setHealth(max == null ? 20 : max.getValue());
        }
    }
}
