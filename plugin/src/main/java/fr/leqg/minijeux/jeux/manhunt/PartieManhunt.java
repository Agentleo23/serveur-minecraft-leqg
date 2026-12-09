package fr.leqg.minijeux.jeux.manhunt;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.espace.MondesLies;
import fr.leqg.core.stats.Compteurs;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.MenuDeJeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.PlanArene;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.DragonBattle;
import org.bukkit.entity.ComplexEntityPart;
import org.bukkit.entity.Display;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Une partie de Manhunt (thread principal). Le monde est neuf : le code y cherche un bon départ (le paysage de la carte),
 * y construit le Camp du QG, lâche les coureurs pendant que les chasseurs attendent, aveuglés, dans leur cage vitrée,
 * puis ouvre la cage. Les chasseurs réapparaissent (à leur lit ou au camp) avec leur boussole ; un coureur mort regarde
 * la fin (ou réapparaît s'il lui reste des vies). Le dragon mort : les coureurs gagnent ; plus de coureur, ou le temps
 * écoulé : les chasseurs gagnent.
 */
final class PartieManhunt extends Jeu {

    /** La bordure du monde normal (centrée sur 0, 0 : le départ est à 3 000 blocs au plus, les forteresses aussi). */
    static final double BORDURE = 13_000;
    /** La bordure du Nether (un bloc du Nether vaut huit blocs du monde normal). */
    static final double BORDURE_NETHER = BORDURE / 8 + 64;
    private static final long REVANCHE_TICKS = 60L;
    /** Un dernier coup plus vieux que ça ne dit plus rien de la mort. */
    private static final long COUP_MS = 8_000;
    /** Jusqu'où le terrain est retouché autour du camp (talus en pente douce). */
    static final int TALUS = 34;

    /** Ce qu'il faut pour remettre un joueur déconnecté à sa place. */
    private record Absence(long jusqua, Location ou, ItemStack[] contenu, int niveau, float xp, double vie, int faim,
                           float saturation, Collection<PotionEffect> effets) {
    }

    /** Le dernier coup reçu par un joueur (pour dire de quoi il est mort). */
    private record Coup(long quand, String cause, @Nullable UUID joueur, @Nullable String nomJoueur,
                        @Nullable String creature) {
    }

    private final ReglagesManhunt reglages;
    private final CarteManhunt carte;
    private final Camp camp;
    private final NamespacedKey cleBoussole;

    /** Les coureurs (décidés avant l'entrée dans le monde). */
    private final Set<UUID> coureurs = new LinkedHashSet<>();
    private boolean solo;
    /** Le centre du plancher du camp (le bloc du plancher est à {@code cy}). */
    private int cx;
    private int cy;
    private int cz;
    private String biomeDepart = "?";
    private boolean bonPaysage;

    private final Map<UUID, Integer> vies = new HashMap<>();
    private final Map<UUID, Map<Traqueur.Dim, Traqueur.Pos>> portails = new HashMap<>();
    private final Map<UUID, Location> lits = new HashMap<>();
    private final Map<UUID, UUID> choix = new HashMap<>();
    private final Map<UUID, Absence> absences = new HashMap<>();
    private final Set<UUID> pasRevenus = new HashSet<>();
    private final Map<UUID, Coup> coups = new HashMap<>();
    private final Map<UUID, BossBar> barres = new HashMap<>();
    private final Map<UUID, Integer> morts = new HashMap<>();
    private final Map<UUID, Integer> tues = new HashMap<>();
    private final Set<Long> blocsCage = new HashSet<>();
    /** La balise du camp et son fer : jamais cassés (sinon, 81 lingots offerts au départ). */
    private final Set<Long> blocsProteges = new HashSet<>();
    /** Les joueurs qui ont les équipes du jeu (couleurs dans Tab, pseudos cachés pendant l'avance) sur leur tableau. */
    private final Set<UUID> equipeVue = new HashSet<>();
    /** Quand chaque coureur a été éliminé (ms depuis le début), pour le bilan. */
    private final Map<UUID, Long> finCoureur = new HashMap<>();
    /** Le dernier chiffre du compte à rebours de l'avance déjà annoncé. */
    private long avanceDite = -1;
    /** Les résultats commencés : barre de fin posée, feux d'artifice lancés (ms), -1 avant. */
    private long feteDepuis = -1;
    private int salves;
    private final List<Entity> etiquettes = new ArrayList<>();
    private @Nullable TextDisplay etiquetteCage;

    private long debutMs = -1;
    private boolean cageOuverte;
    private boolean dragonMort;
    private long tempsDragonMs = -1;
    private @Nullable String tueurDragon;
    private boolean quelquUnDansLEnd;
    private @Nullable Issue issue;
    private long dernierePasse;
    private static final String EQUIPE_COUREURS = "mh_coureurs";
    private static final String EQUIPE_CHASSEURS = "mh_chasseurs";

    PartieManhunt(Partie partie, ReglagesManhunt reglages, CarteManhunt carte) {
        super(partie);
        this.reglages = reglages;
        this.carte = carte;
        this.camp = new Camp(carte.style());
        this.cleBoussole = new NamespacedKey(partie.cadre().plugin(), "manhunt_boussole");
    }

    // ════════════════════════════════════════════════════════════
    //  Avant l'entrée : rôles, départ, camp
    // ════════════════════════════════════════════════════════════

    @Override
    public @Nullable CompletableFuture<PlanArene> chercherDepart() {
        List<UUID> ids = new ArrayList<>();
        for (Participant part : partie.participants()) {
            ids.add(part.id());
        }
        solo = ids.size() <= 1;
        Set<UUID> volontaires = reglages.volontaires() ? partie.cadre().volontaires(Manhunt.ID) : Set.of();
        coureurs.addAll(Roles.coureurs(ids, volontaires, reglages.nombreDeCoureurs(ids.size()), partie.graine()));
        for (UUID id : coureurs) {
            vies.put(id, Math.max(1, reglages.vies()));
        }
        long t0 = System.currentTimeMillis();
        return new RechercheDepart(partie.cadre().plugin(), partie.world(), carte).chercher().thenApply(d -> {
            cx = d.x();
            cy = d.y();
            cz = d.z();
            biomeDepart = d.biome();
            bonPaysage = d.bonPaysage();
            partie.cadre().plugin().getLogger().info("[minijeux] Manhunt " + partie.id() + " : départ " + cx + " " + cy
                    + " " + cz + " (" + biomeDepart + (bonPaysage ? "" : ", pas le paysage voulu") + ") trouvé en "
                    + (System.currentTimeMillis() - t0) + " ms.");
            return plan();
        });
    }

    /**
     * Juste avant l'entrée : un coureur parti pendant la préparation (rentré en survie, déconnecté) est remplacé par un
     * joueur encore là (un volontaire d'abord), pour que la partie ne commence jamais sans coureur.
     */
    private void revoirLesRoles() {
        Location salon = partie.cadre().salon();
        List<UUID> presents = new ArrayList<>();
        for (Participant part : partie.participants()) {
            Player p = Bukkit.getPlayer(part.id());
            if (part.statut() != Participant.Statut.PARTI && p != null && salon != null
                    && p.getWorld().equals(salon.getWorld())) {
                presents.add(part.id());
            }
        }
        if (presents.isEmpty() || presents.containsAll(coureurs)) {
            return;
        }
        coureurs.retainAll(presents);
        vies.keySet().retainAll(coureurs);
        if (presents.size() <= 1) {
            solo = true;
            coureurs.addAll(presents);
        } else {
            int manque = reglages.nombreDeCoureurs(presents.size()) - coureurs.size();
            if (manque > 0) {
                List<UUID> candidats = new ArrayList<>(presents);
                candidats.removeAll(coureurs);
                Set<UUID> volontaires = reglages.volontaires() ? partie.cadre().volontaires(Manhunt.ID) : Set.of();
                coureurs.addAll(Roles.coureurs(candidats, volontaires, manque, partie.graine() + 1));
            }
        }
        for (UUID id : coureurs) {
            vies.putIfAbsent(id, Math.max(1, reglages.vies()));
        }
        partie.changerPlan(plan());
        partie.cadre().plugin().getLogger().info("[minijeux] Manhunt " + partie.id() + " : un coureur est parti avant le"
                + " départ, rôles revus (" + coureurs.size() + " coureur" + (coureurs.size() > 1 ? "s" : "") + ").");
    }

    /** Le vrai plan : une place par joueur (coureurs au sud du camp, chasseurs dans la cage). */
    private PlanArene plan() {
        List<PlanArene.Point> placesC = Camp.placesCoureurs();
        List<PlanArene.Point> placesH = Camp.placesChasseurs();
        List<PlanArene.Point> out = new ArrayList<>();
        int ic = 0;
        int ih = 0;
        for (Participant part : partie.participants()) {
            PlanArene.Point rel = coureurs.contains(part.id()) ? placesC.get(ic++ % placesC.size())
                    : placesH.get(ih++ % placesH.size());
            out.add(absolu(rel));
        }
        return new PlanArene(partie.plan().generateur(), out, absolu(Camp.spectateurs()), cx + 0.5, cz + 0.5, BORDURE,
                Integer.MIN_VALUE / 2, 2);
    }

    private PlanArene.Point absolu(PlanArene.Point rel) {
        return new PlanArene.Point(cx + rel.x(), cy + rel.y(), cz + rel.z(), rel.yaw(), rel.pitch());
    }

    @Override
    public void preparer() {
        revoirLesRoles();
        // pendant les résultats, le jeu n'a plus de tick : celui qui part alors n'emporte pas la barre
        if (partie.cadre().plugin().isEnabled()) {
            Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), tache -> {
                if (partie.nettoyee()) {
                    tache.cancel();
                    return;
                }
                if (partie.etat() != Cycle.Etat.EN_COURS) {
                    barresHorsDuTrio();
                }
                if (partie.etat() == Cycle.Etat.FIN) {
                    resultats();
                }
            }, 5L, 5L);
        }
        World w = partie.world();
        construireCamp(w);
        w.setSpawnLocation(cx, cy + 1, cz);
        WorldBorder b = w.getWorldBorder();
        b.setCenter(0, 0);
        b.setSize(BORDURE);
        for (World x : partie.mondes()) {
            MondesLies.Trio t = MondesLies.de(x);
            if (t != null && t.role(x.getUID()) == MondesLies.Role.NETHER) {
                x.getWorldBorder().setCenter(0, 0);
                x.getWorldBorder().setSize(BORDURE_NETHER);
            }
        }
        // le rôle de chacun, dès son arrivée dans le camp (pendant le compte à rebours)
        if (partie.cadre().plugin().isEnabled()) {
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), this::annoncerLesRoles, 2L);
        }
    }

    private void construireCamp(World w) {
        long t0 = System.nanoTime();
        int r = Camp.RAYON_DEGAGE;
        // dégager au-dessus (arbres, herbes, neige…) dans un rond un peu plus grand que le camp
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (Camp.rayon(dx, dz) > r + 0.5) {
                    continue;
                }
                for (int dy = 1; dy <= Camp.HAUT_DEGAGE; dy++) {
                    Block bl = w.getBlockAt(cx + dx, cy + dy, cz + dz);
                    if (!bl.getType().isAir()) {
                        bl.setType(Material.AIR, false);
                    }
                }
            }
        }
        // le camp posé dans le paysage : un talus en pente douce autour (jamais de mur de terre ni de socle à nu)
        terrasser(w);
        // les fondations du plancher, jusqu'au terrain (24 blocs au plus)
        for (int[] c : camp.colonnes()) {
            for (int dy = -1; dy >= -24; dy--) {
                Block bl = w.getBlockAt(cx + c[0], cy + dy, cz + c[1]);
                Material m = bl.getType();
                if (m.isSolid() && !Tag.LEAVES.isTagged(m) && !Tag.LOGS.isTagged(m)) {
                    break;
                }
                bl.setType(carte.style().fondation(), false);
            }
        }
        for (Camp.Bloc b : camp.blocs()) {
            Block bl = w.getBlockAt(cx + b.dx(), cy + b.dy(), cz + b.dz());
            try {
                BlockData data = Bukkit.createBlockData(b.donnees());
                bl.setBlockData(data, false);
            } catch (IllegalArgumentException e) {
                partie.cadre().plugin().getLogger().log(Level.FINE, "Manhunt : bloc du camp " + b.donnees(), e);
            }
        }
        for (Camp.Bloc b : camp.cage()) {
            blocsCage.add(cle(cx + b.dx(), cy + b.dy(), cz + b.dz()));
        }
        for (Camp.Bloc b : camp.proteges()) {
            blocsProteges.add(cle(cx + b.dx(), cy + b.dy(), cz + b.dz()));
        }
        // le nom du camp tout en haut du mât (il ne gêne plus rien), celui de la cage derrière elle
        etiquettes.add(etiquette(w, cx + 0.5, cy + Camp.MAT + 2.7, cz + 0.5, "<gold><b>Camp du QG</b>\n<gray>"
                + Msg.mini().escapeTags(carte.nom())));
        if (!solo) {
            etiquetteCage = etiquette(w, cx + 0.5, cy + 5.5, cz + Camp.CAGE_Z1 - 0.5, "<red><b>Cage des chasseurs</b>"
                    + "\n<gray>Elle s'ouvre après l'avance des coureurs");
            etiquettes.add(etiquetteCage);
        }
        // les lettres de la rose des vents, à plat sur le plancher
        for (Object[] l : Camp.lettres()) {
            String lettre = (String) l[0];
            etiquettes.add(lettre(w, cx + (double) l[1], cy + 1.02, cz + (double) l[2], lettre));
        }
        partie.cadre().plugin().getLogger().info("[minijeux] Manhunt " + partie.id() + " : camp construit en "
                + (System.nanoTime() - t0) / 1_000_000 + " ms.");
    }

    /** Une lettre posée à plat sur le sol (le haut de la lettre vers le nord). */
    private TextDisplay lettre(World w, double x, double y, double z, String lettre) {
        return w.spawn(new Location(w, x, y, z, 0f, 0f), TextDisplay.class, td -> {
            td.text(Msg.mm("<white><b>" + lettre)); // blanc : le rouge du nord se perdait sur le plancher
            td.setBillboard(Display.Billboard.FIXED);
            td.setPersistent(false);
            td.setShadowed(false);
            td.setDefaultBackground(false);
            td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            td.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0f, 0f, 0f),
                    new org.joml.Quaternionf().rotateX((float) (-Math.PI / 2)), new org.joml.Vector3f(3f, 3f, 3f),
                    new org.joml.Quaternionf()));
        });
    }

    /** Les blocs naturels du dessus du terrain, recopiés sur les pentes du talus. */
    private static boolean naturel(Material m) {
        return switch (m) {
            case GRASS_BLOCK, PODZOL, MYCELIUM, COARSE_DIRT, DIRT, ROOTED_DIRT, MOSS_BLOCK, SAND, RED_SAND, SNOW_BLOCK,
                 GRAVEL, STONE, ANDESITE, DIORITE, GRANITE, TUFF, CALCITE, DEEPSLATE, TERRACOTTA, WHITE_TERRACOTTA,
                 ORANGE_TERRACOTTA, YELLOW_TERRACOTTA, BROWN_TERRACOTTA, RED_TERRACOTTA, LIGHT_GRAY_TERRACOTTA,
                 SANDSTONE, RED_SANDSTONE, PACKED_ICE, MUD, CLAY -> true;
            default -> false;
        };
    }

    /** Ce qu'on met sous le dessus du talus (la terre sous l'herbe, le grès sous le sable…). */
    private static Material dessous(Material dessus) {
        return switch (dessus) {
            case GRASS_BLOCK, PODZOL, MYCELIUM, COARSE_DIRT, ROOTED_DIRT, MOSS_BLOCK -> Material.DIRT;
            case SAND -> Material.SANDSTONE;
            case RED_SAND -> Material.RED_SANDSTONE;
            case GRAVEL -> Material.STONE;
            default -> dessus;
        };
    }

    /**
     * Pose le camp dans le paysage, autour du plancher : là où le terrain est plus haut, il est taillé en pente
     * (à niveau jusqu'à deux blocs du bord, puis un bloc de plus par bloc d'éloignement), et le dessus refait comme
     * avant (herbe, sable, neige…) ; là où il est plus bas, un talus de la même pente cache les fondations. Les arbres
     * dont le pied est taillé partent avec (leurs feuilles tombent toutes seules).
     */
    private void terrasser(World w) {
        RechercheDepart rd = new RechercheDepart(partie.cadre().plugin(), w, carte);
        BlockData surface = null;
        boolean neige = false;
        Map<Material, Integer> vus = new HashMap<>();
        Map<Material, BlockData> exemples = new HashMap<>();
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            int x = cx + (int) Math.round(Math.cos(a) * 15);
            int z = cz + (int) Math.round(Math.sin(a) * 15);
            Block b = w.getBlockAt(x, rd.sol(x, z), z);
            if (naturel(b.getType())) {
                vus.merge(b.getType(), 1, Integer::sum);
                exemples.putIfAbsent(b.getType(), b.getBlockData());
                if (b.getRelative(0, 1, 0).getType() == Material.SNOW) {
                    neige = true;
                }
            }
        }
        Material plusVu = null;
        for (Map.Entry<Material, Integer> e : vus.entrySet()) {
            if (plusVu == null || e.getValue() > vus.get(plusVu)) {
                plusVu = e.getKey();
            }
        }
        surface = plusVu == null ? Material.GRASS_BLOCK.createBlockData() : exemples.get(plusVu);
        BlockData sous = dessous(surface.getMaterial()).createBlockData();
        int rr = TALUS;
        for (int dx = -rr; dx <= rr; dx++) {
            for (int dz = -rr; dz <= rr; dz++) {
                double d = Camp.rayon(dx, dz);
                if (d > rr || d <= Camp.RAYON_BORD + 0.01) {
                    continue;
                }
                int x = cx + dx;
                int z = cz + dz;
                int haut = d <= Camp.RAYON_BORD + 2 ? 0 : (int) Math.ceil(d - Camp.RAYON_BORD - 2);
                int bas = -(int) Math.ceil(d - Camp.RAYON_BORD);
                int g = rd.sol(x, z) - cy;
                if (g > haut) {
                    Block avant = w.getBlockAt(x, cy + g, z);
                    BlockData dessus = naturel(avant.getType()) ? avant.getBlockData() : null;
                    boolean neigeIci = avant.getRelative(0, 1, 0).getType() == Material.SNOW;
                    int top = Math.min(cy + 48, w.getHighestBlockYAt(x, z, org.bukkit.HeightMap.WORLD_SURFACE));
                    for (int y = top; y > cy + haut; y--) {
                        Block bl = w.getBlockAt(x, y, z);
                        if (!bl.getType().isAir()) {
                            bl.setType(Material.AIR, false);
                        }
                    }
                    Block nouveau = w.getBlockAt(x, cy + haut, z);
                    if (dessus != null && nouveau.getType().isSolid() && !Tag.LOGS.isTagged(nouveau.getType())) {
                        nouveau.setBlockData(dessus, false);
                        if (neigeIci) {
                            nouveau.getRelative(0, 1, 0).setType(Material.SNOW, false);
                        }
                    }
                } else if (g < bas && bas - g <= 24) {
                    for (int y = cy + g + 1; y <= cy + bas; y++) {
                        Block bl = w.getBlockAt(x, y, z);
                        Material m = bl.getType();
                        if (m.isAir() || bl.isLiquid() || !m.isSolid() && !Tag.LOGS.isTagged(m)) {
                            bl.setBlockData(y == cy + bas ? surface : sous, false);
                        }
                    }
                    Block dessus = w.getBlockAt(x, cy + bas + 1, z);
                    if (neige && dessus.getType().isAir()) {
                        dessus.setType(Material.SNOW, false);
                    } else if (!neige && dessus.getType() == Material.SNOW) {
                        dessus.setType(Material.AIR, false);
                    }
                }
            }
        }
    }

    private TextDisplay etiquette(World w, double x, double y, double z, String texte) {
        return w.spawn(new Location(w, x, y, z), TextDisplay.class, td -> {
            td.text(Msg.mm(texte));
            td.setBillboard(Display.Billboard.CENTER);
            td.setPersistent(false);
            td.setShadowed(true);
            td.setDefaultBackground(false);
            td.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
        });
    }

    private static long cle(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private void annoncerLesRoles() {
        if (partie.nettoyee()) {
            return;
        }
        List<String> noms = new ArrayList<>();
        for (UUID id : coureurs) {
            Participant part = partie.participant(id);
            if (part != null) {
                noms.add(part.nom());
            }
        }
        String liste = Msg.mini().escapeTags(Classement.liste(noms));
        for (Player p : partie.joueursDansLArene()) {
            if (!actif(p)) {
                continue;
            }
            if (solo) {
                envoyer(p, "<gold>Manhunt · entraînement</gold> <gray>: personne ne te poursuit. Va tuer le dragon de"
                        + " l'End, à ton rythme (" + minutes(reglages.tempsLimiteMin()) + " au plus).");
            } else if (coureur(p.getUniqueId())) {
                envoyer(p, "<aqua><b>Tu es coureur.</b></aqua> <gray>Tue le dragon de l'End avant que les chasseurs"
                        + " t'attrapent ! Tu as <white>" + reglages.avanceSec() + " s</white> d'avance"
                        + (vies(p.getUniqueId()) > 1 ? " et <white>" + vies(p.getUniqueId()) + " vies</white>" : "")
                        + (coureurs.size() > 1 ? ". Avec toi : <white>" + autres(p.getUniqueId()) + "</white>" : "")
                        + ".");
                partie.cadre().msg().title(p, "<aqua>Tu es coureur", "<gray>Tue le dragon !", 5, 50, 10);
            } else {
                envoyer(p, "<red><b>Tu es chasseur.</b></red> <gray>Attrape " + (coureurs.size() > 1
                        ? "les coureurs (<white>" + liste + "</white>)" : "<white>" + liste + "</white>")
                        + " avant qu'" + (coureurs.size() > 1 ? "ils tuent" : "il tue") + " le dragon. Ta boussole"
                        + (coureurs.size() > 1 ? " les montre" : " le montre") + " ; tu réapparais à ton lit ou au camp.");
                partie.cadre().msg().title(p, "<red>Tu es chasseur", "<gray>Attrape " + liste, 5, 50, 10);
            }
        }
    }

    private String autres(UUID moi) {
        List<String> noms = new ArrayList<>();
        for (UUID id : coureurs) {
            Participant part = partie.participant(id);
            if (part != null && !id.equals(moi)) {
                noms.add(part.nom());
            }
        }
        return Msg.mini().escapeTags(Classement.liste(noms));
    }

    @Override
    public String sousTitreDepart() {
        return "Manhunt · " + carte.nom();
    }

    // ════════════════════════════════════════════════════════════
    //  Le départ, l'avance, la cage
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        debutMs = System.currentTimeMillis();
        for (Player p : partie.joueursDansLArene()) {
            if (!actif(p)) {
                continue;
            }
            if (reglages.kitRapide()) {
                kit(p);
            }
            if (coureur(p.getUniqueId())) {
                partie.cadre().msg().title(p, "<aqua>Cours !", solo ? "<gray>Le dragon t'attend dans l'End"
                        : "<gray>Les chasseurs sortent dans " + reglages.avanceSec() + " s", 0, 40, 10);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4f, 1.4f);
            } else {
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, (reglages.avanceSec() + 2) * 20, 0,
                        false, false, false));
                partie.cadre().msg().title(p, "<red>Attends…", "<gray>La cage s'ouvre dans " + reglages.avanceSec()
                        + " s", 0, 40, 10);
            }
        }
        if (solo || reglages.avanceSec() <= 0) {
            ouvrirCage();
        }
    }

    /** Départ rapide : de quoi commencer tout de suite. */
    private void kit(Player p) {
        p.getInventory().addItem(new ItemStack(Material.STONE_SWORD), new ItemStack(Material.STONE_PICKAXE),
                new ItemStack(Material.STONE_AXE), new ItemStack(Material.STONE_SHOVEL),
                new ItemStack(Material.BREAD, 16), new ItemStack(Material.OAK_LOG, 16));
    }

    private void ouvrirCage() {
        if (cageOuverte) {
            return;
        }
        cageOuverte = true;
        World w = partie.world();
        for (Camp.Bloc b : camp.cage()) {
            Block bl = w.getBlockAt(cx + b.dx(), cy + b.dy(), cz + b.dz());
            if (!bl.getType().isAir()) {
                bl.setType(Material.AIR, false);
            }
        }
        blocsCage.clear();
        if (etiquetteCage != null) {
            etiquetteCage.remove();
            etiquetteCage = null;
        }
        Location centre = new Location(w, cx + 0.5, cy + 2, cz - 4.5);
        w.spawnParticle(Particle.CLOUD, centre, 60, 3, 1.5, 1.2, 0.02);
        w.playSound(centre, Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
        if (solo) {
            return;
        }
        for (Player p : partie.joueursDansLArene()) {
            if (!actif(p)) {
                continue;
            }
            if (coureur(p.getUniqueId())) {
                partie.cadre().msg().title(p, "", "<red>Les chasseurs sont lâchés !", 0, 40, 10);
                p.playSound(p.getLocation(), Sound.ENTITY_WOLF_GROWL, 0.6f, 1f);
            } else {
                p.removePotionEffect(PotionEffectType.BLINDNESS);
                donnerBoussole(p);
                partie.cadre().msg().title(p, "<red>À la chasse !", "<gray>Clic droit avec la boussole", 0, 40, 10);
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.7f, 1f);
                viser(p, true);
            }
        }
    }

    private long avanceRestanteMs(long now) {
        if (cageOuverte || debutMs < 0) {
            return 0;
        }
        return Math.max(0, debutMs + reglages.avanceSec() * 1000L - now);
    }

    /** Un chasseur qui sort de la cage avant l'ouverture (ou un coureur qui y entre) y est remis. */
    void bouge(Player p, PlayerMoveEvent e) {
        if (cageOuverte || coureur(p.getUniqueId()) || !actif(p) || partie.etat() != Cycle.Etat.EN_COURS
                || !p.getWorld().getUID().equals(partie.world().getUID())) {
            return;
        }
        Location to = e.getTo();
        if (!Camp.dansLaCage(to.getX() - cx, to.getY() - cy, to.getZ() - cz)) {
            Participant part = partie.participant(p.getUniqueId());
            PlanArene.Point pt = part == null ? null : partie.plan().apparition(part.numero());
            if (pt != null) {
                Location back = new Location(p.getWorld(), pt.x(), pt.y(), pt.z(), to.getYaw(), to.getPitch());
                e.setTo(back);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La boussole
    // ════════════════════════════════════════════════════════════

    private ItemStack boussole() {
        ItemStack it = new ItemStack(Material.COMPASS);
        it.editMeta(meta -> {
            meta.itemName(Msg.mm("<red>Boussole du chasseur"));
            meta.lore(List.of(Msg.mm("<!i><gray>Clic droit : vers le coureur le plus proche"),
                    Msg.mm("<!i><gray>Accroupi + clic droit : choisir le coureur")));
            meta.getPersistentDataContainer().set(cleBoussole, PersistentDataType.BYTE, (byte) 1);
        });
        return it;
    }

    boolean estBoussole(@Nullable ItemStack it) {
        return it != null && it.getType() == Material.COMPASS && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(cleBoussole, PersistentDataType.BYTE);
    }

    private void donnerBoussole(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (estBoussole(it)) {
                return;
            }
        }
        if (estBoussole(p.getItemOnCursor())) {
            return;
        }
        Map<Integer, ItemStack> reste = p.getInventory().addItem(boussole());
        if (!reste.isEmpty()) {
            // sac plein : la boussole prend la dernière case de la barre, l'objet qui y était tombe par terre
            ItemStack vieux = p.getInventory().getItem(8);
            p.getInventory().setItem(8, boussole());
            if (vieux != null && !vieux.getType().isAir()) {
                p.getWorld().dropItemNaturally(p.getLocation(), vieux);
            }
        }
    }

    private @Nullable Traqueur.Dim dim(@Nullable World w) {
        MondesLies.Trio t = MondesLies.de(w);
        MondesLies.Role r = t == null || w == null ? null : t.role(w.getUID());
        if (r == null || !partie.contientMonde(w)) {
            return null;
        }
        return switch (r) {
            case SURFACE -> Traqueur.Dim.SURFACE;
            case NETHER -> Traqueur.Dim.NETHER;
            case END -> Traqueur.Dim.END;
        };
    }

    private @Nullable World monde(Traqueur.Dim d) {
        for (World w : partie.mondes()) {
            if (dim(w) == d) {
                return w;
            }
        }
        return null;
    }

    private @Nullable Traqueur.Pos pos(Location l) {
        Traqueur.Dim d = dim(l.getWorld());
        return d == null ? null : new Traqueur.Pos(d, l.getX(), l.getY(), l.getZ());
    }

    private List<Traqueur.Coureur> listeCoureurs() {
        List<Traqueur.Coureur> out = new ArrayList<>();
        for (UUID id : coureurs) {
            Participant part = partie.participant(id);
            if (part == null) {
                continue;
            }
            boolean absent = partie.absent(id);
            Location l = null;
            if (absent) {
                Absence a = absences.get(id);
                l = a == null ? null : a.ou();
            } else {
                Player p = Bukkit.getPlayer(id);
                if (p != null && partie.dansLArene(p)) {
                    l = p.getLocation();
                }
            }
            Traqueur.Pos pos = l == null ? null : pos(l);
            if (pos == null) {
                pos = new Traqueur.Pos(Traqueur.Dim.SURFACE, cx, cy, cz);
            }
            out.add(new Traqueur.Coureur(id, part.nom(), pos, part.enVie() && (l != null), absent));
        }
        return out;
    }

    /** Vise avec la boussole : aiguille mise à jour, et ({@code dire}) ce qu'elle montre dans la barre d'action. */
    private void viser(Player p, boolean dire) {
        Traqueur.Pos ici = pos(p.getLocation());
        if (ici == null) {
            return;
        }
        UUID voulu = choix.get(p.getUniqueId());
        Traqueur.Visee v = Traqueur.viser(ici, listeCoureurs(), voulu, portails);
        Location vers = null;
        String texte;
        if (v instanceof Traqueur.Cible c) {
            vers = new Location(p.getWorld(), c.vers().x(), c.vers().y(), c.vers().z());
            String nom = "<white>" + Msg.mini().escapeTags(c.nom()) + "</white>";
            if (c.portail()) {
                texte = "<gold>➜ " + nom + " <gray>est " + c.ou().dans() + " : la boussole montre son portail, "
                        + Traqueur.ou(ici, c.vers(), c.distance());
            } else {
                texte = "<gold>➜ " + nom + " <gray>" + Traqueur.ou(ici, c.vers(), c.distance())
                        + (c.absent() ? " <yellow>(déconnecté)" : "");
            }
        } else {
            texte = "<gray>" + Msg.mini().escapeTags(((Traqueur.Rien) v).raison());
        }
        for (ItemStack it : p.getInventory().getContents()) {
            if (estBoussole(it)) {
                Location cible = vers;
                it.editMeta(CompassMeta.class, m -> {
                    m.setLodestone(cible);
                    m.setLodestoneTracked(false);
                });
            }
        }
        if (dire) {
            partie.cadre().msg().actionBar(p, 2_500, texte);
            p.playSound(p.getLocation(), Sound.ITEM_LODESTONE_COMPASS_LOCK, 0.6f, 1.2f);
        }
    }

    /** Le menu du choix du coureur suivi. */
    private final class MenuCible implements MenuDeJeu {
        private final Inventory inv;
        private final List<UUID> cases = new ArrayList<>();

        MenuCible(Player p) {
            inv = Bukkit.createInventory(this, 9, Msg.mm("<dark_red>Suivre quel coureur ?"));
            ItemStack proche = new ItemStack(Material.COMPASS);
            proche.editMeta(m -> {
                m.itemName(Msg.mm("<gold>Le plus proche"));
                m.lore(List.of(Msg.mm(choix.containsKey(p.getUniqueId()) ? "<!i><green>Clic : suivre le plus proche"
                        : "<!i><yellow>C'est ton choix")));
            });
            inv.setItem(0, proche);
            cases.add(null);
            int slot = 1;
            for (Traqueur.Coureur c : listeCoureurs()) {
                if (!c.enCourse() || slot > 8) {
                    continue;
                }
                ItemStack tete = new ItemStack(Material.PLAYER_HEAD);
                boolean moi = c.id().equals(choix.get(p.getUniqueId()));
                Traqueur.Pos ici = pos(p.getLocation());
                String ou;
                if (ici != null && ici.dim() == c.pos().dim()) {
                    int dist = (int) Math.round(Math.sqrt(Math.pow(c.pos().x() - ici.x(), 2)
                            + Math.pow(c.pos().y() - ici.y(), 2) + Math.pow(c.pos().z() - ici.z(), 2)));
                    ou = c.pos().dim().nomMaj() + " · " + Traqueur.ou(ici, c.pos(), dist);
                } else {
                    ou = c.pos().dim().nomMaj() + " · pas dans ton monde";
                }
                tete.editMeta(SkullMeta.class, m -> {
                    m.setOwningPlayer(Bukkit.getOfflinePlayer(c.id()));
                    // le nom en propre (sinon Minecraft écrit « Tête de … »)
                    m.customName(Msg.mm("<!i><aqua>" + Msg.mini().escapeTags(c.nom())));
                    m.lore(List.of(Msg.mm("<!i><gray>" + ou + (c.absent() ? " · déconnecté" : "")),
                            Msg.mm(moi ? "<!i><yellow>Tu le suis" : "<!i><green>Clic : le suivre")));
                });
                inv.setItem(slot++, tete);
                cases.add(c.id());
            }
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inv;
        }

        @Override
        public void clic(Player p, int slot, boolean droit, boolean maj) {
            if (slot < 0 || slot >= cases.size() || !partie.dansLArene(p) || !actif(p) || coureur(p.getUniqueId())) {
                return;
            }
            UUID id = cases.get(slot);
            if (id == null) {
                choix.remove(p.getUniqueId());
            } else {
                choix.put(p.getUniqueId(), id);
            }
            p.closeInventory();
            viser(p, true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes des joueurs
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        UUID id = p.getUniqueId();
        boolean chasseur = !coureur(id);
        switch (e) {
            case PlayerInteractEvent ie -> {
                if (estBoussole(ie.getItem()) && (ie.getAction() == Action.RIGHT_CLICK_AIR
                        || ie.getAction() == Action.RIGHT_CLICK_BLOCK)) {
                    ie.setCancelled(true);
                    if (!chasseur || !cageOuverte) {
                        return;
                    }
                    long vivantsC = listeCoureurs().stream().filter(Traqueur.Coureur::enCourse).count();
                    if (p.isSneaking() && vivantsC > 1) {
                        p.openInventory(new MenuCible(p).getInventory());
                    } else {
                        viser(p, true);
                    }
                    return;
                }
                if (!cageOuverte && chasseur) {
                    ie.setCancelled(true);
                    return;
                }
                Block b = ie.getClickedBlock();
                if (ie.getAction() == Action.RIGHT_CLICK_BLOCK && b != null && b.getType() == Material.BEACON
                        && protege(b)) {
                    ie.setCancelled(true); // la balise est un repère, pas un bonus
                    return;
                }
                if (ie.getAction() == Action.RIGHT_CLICK_BLOCK && b != null && Tag.BEDS.isTagged(b.getType())
                        && dim(b.getWorld()) == Traqueur.Dim.SURFACE && (chasseur || vies(id) > 1)) {
                    Location l = b.getLocation();
                    Location ancien = lits.put(id, l);
                    if (ancien == null || !ancien.getBlock().equals(b)) {
                        partie.cadre().msg().actionBar(p, 3_000, "<green>Lit noté : tu réapparaîtras ici.");
                    }
                }
            }
            case BlockBreakEvent be -> {
                Block b = be.getBlock();
                if ((!cageOuverte && chasseur) || (blocsCage.contains(cle(b.getX(), b.getY(), b.getZ()))
                        && b.getWorld().getUID().equals(partie.world().getUID()))) {
                    be.setCancelled(true);
                } else if (protege(b)) {
                    be.setCancelled(true);
                    partie.cadre().msg().actionBar(p, 2_000, "<gray>La balise du camp reste là où elle est.");
                }
            }
            case BlockPlaceEvent pe -> {
                if (!cageOuverte && chasseur) {
                    pe.setCancelled(true);
                }
            }
            case EntityDamageByEntityEvent de -> {
                if (!cageOuverte) {
                    de.setCancelled(true); // personne ne se bat pendant l'avance
                }
            }
            case PlayerDropItemEvent de -> {
                if (estBoussole(de.getItemDrop().getItemStack())) {
                    de.setCancelled(true);
                }
            }
            case InventoryClickEvent ce -> {
                // la boussole ne se range nulle part ailleurs que dans son sac
                // (aussi par une touche 1-9 ou F : sceptique 2.18.0, la boussole partait dans un coffre)
                ItemStack touche = ce.getHotbarButton() >= 0 ? p.getInventory().getItem(ce.getHotbarButton())
                        : ce.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
                        ? p.getInventory().getItemInOffHand() : null;
                if (ce.getView().getTopInventory().getHolder() != p && ce.getClickedInventory() != null
                        && (estBoussole(ce.getCurrentItem()) || estBoussole(ce.getCursor()) || estBoussole(touche))
                        && ce.getView().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING) {
                    ce.setCancelled(true);
                }
            }
            default -> {
            }
        }
    }

    @Override
    public boolean totemPossible(Player p, org.bukkit.event.entity.EntityDamageEvent.DamageCause cause) {
        // un totem d'immortalité trouvé dans le monde de la partie sauve son porteur, comme en survie
        var inv = p.getInventory();
        return actif(p) && Morts.totemSauve(cause.name(), inv.getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || inv.getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING);
    }

    @Override
    public void evenementArene(Event e) {
        // le dragon, c'est l'affaire des coureurs
        if (e instanceof EntityDamageByEntityEvent de) {
            Entity cible = de.getEntity() instanceof ComplexEntityPart part ? part.getParent() : de.getEntity();
            if (!(cible instanceof EnderDragon)) {
                return;
            }
            Player qui = attaquant(de.getDamager());
            if (qui != null && partie.participant(qui.getUniqueId()) != null && !coureur(qui.getUniqueId())) {
                de.setCancelled(true);
                partie.cadre().msg().actionBar(qui, 2_000, "<gray>Le dragon, c'est l'affaire des coureurs !");
            }
        }
    }

    static @Nullable Player attaquant(@Nullable Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
            return p;
        }
        if (damager instanceof org.bukkit.entity.TNTPrimed tnt && tnt.getSource() instanceof Player p) {
            return p;
        }
        return null;
    }

    /** Un coup reçu (avant qu'il soit peut-être mortel) : pour dire ensuite de quoi le joueur est mort. */
    void coup(Player victime, EntityDamageEvent e) {
        String creature = null;
        Player joueur = null;
        if (e instanceof EntityDamageByEntityEvent de) {
            Entity d = de.getDamager();
            joueur = attaquant(d);
            if (joueur == null) {
                Entity src = d instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : d;
                if (src instanceof ComplexEntityPart part) {
                    src = part.getParent();
                }
                if (!(src instanceof Player) && !(src instanceof org.bukkit.entity.TNTPrimed)
                        && !(src instanceof org.bukkit.entity.EnderCrystal)) {
                    creature = src.getType().getKey().getKey();
                }
            }
            if (joueur != null && joueur.getUniqueId().equals(victime.getUniqueId())) {
                joueur = null;
            }
        }
        Coup avant = coups.get(victime.getUniqueId());
        long now = System.currentTimeMillis();
        // une chute ou du feu juste après un coup d'un joueur : c'est encore lui
        if (joueur == null && creature == null && avant != null && avant.joueur() != null && now - avant.quand() < COUP_MS) {
            coups.put(victime.getUniqueId(), new Coup(now, e.getCause().name(), avant.joueur(), avant.nomJoueur(), null));
            return;
        }
        coups.put(victime.getUniqueId(), new Coup(now, e.getCause().name(), joueur == null ? null : joueur.getUniqueId(),
                joueur == null ? null : joueur.getName(), creature));
    }

    // ════════════════════════════════════════════════════════════
    //  Les morts et les réapparitions
    // ════════════════════════════════════════════════════════════

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        UUID id = p.getUniqueId();
        Coup c = coups.remove(id);
        if (c != null && System.currentTimeMillis() - c.quand() > COUP_MS) {
            c = null;
        }
        String nomTueur = killer != null ? killer.getName() : c == null ? null : c.nomJoueur();
        UUID idTueur = killer != null ? killer.getUniqueId() : c == null ? null : c.joueur();
        if (idTueur != null && idTueur.equals(id)) {
            idTueur = null;
            nomTueur = null;
        }
        String causeTxt = c == null ? (cause.contains("vide") ? "VOID" : null) : c.cause();
        String phrase = Morts.phrase(causeTxt, nomTueur == null ? null : Msg.mini().escapeTags(nomTueur),
                c == null ? null : c.creature());
        morts.merge(id, 1, Integer::sum);
        boolean estCoureur = coureur(id);
        if (idTueur != null && partie.participant(idTueur) != null && coureur(idTueur) != estCoureur) {
            // un chasseur qui attrape un coureur, ou un coureur qui se défend
            tues.merge(idTueur, 1, Integer::sum);
        }
        Location ici = p.getLocation();
        lacher(p, ici);
        String nom = "<white>" + Msg.mini().escapeTags(p.getName()) + "</white>";
        if (!estCoureur || vies(id) > 1) {
            if (estCoureur) {
                vies.merge(id, -1, Integer::sum);
            }
            reapparaitre(p);
            String reste = estCoureur ? " <gray>(" + TextUtil.count(vies(id), "vie restante", "vies restantes") + ")"
                    : "";
            annoncer("<gray>" + nom + " " + phrase + "." + reste);
            partie.cadre().msg().title(p, "<red>Tu es mort", lits.containsKey(id) && litValide(lits.get(id))
                    ? "<gray>Retour à ton lit" : "<gray>Retour au camp", 0, 40, 10);
            return true;
        }
        // un coureur sans vie : il regarde la fin, là où il est tombé (le compte se fait sans lui : il n'est plus en
        // course, même si la partie ne l'a pas encore éliminé)
        finCoureur.put(id, debutMs < 0 ? 0 : System.currentTimeMillis() - debutMs);
        annoncer("<gray>" + nom + " " + phrase + ". <red>" + compteCoureurs(1) + ".");
        Player k = idTueur == null ? null : Bukkit.getPlayer(idTueur);
        partie.eliminer(p, null, k != null && partie.dansLArene(k) ? k : null);
        if (partie.dansLArene(p) && ici.getWorld() != null && ici.getY() > ici.getWorld().getMinHeight()) {
            p.teleport(ici.clone().add(0, 2, 0));
        }
        for (Player x : partie.joueursDansLArene()) {
            x.playSound(x.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.2f);
        }
        return true;
    }

    /** Ses affaires tombent là où il meurt (pas la boussole) ; rien si c'est dans le vide. */
    private void lacher(Player p, Location ici) {
        World w = ici.getWorld();
        boolean auSol = w != null && ici.getY() > w.getMinHeight();
        List<ItemStack> tout = new ArrayList<>();
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && !it.getType().isAir() && !estBoussole(it)) {
                tout.add(it);
            }
        }
        ItemStack curseur = p.getItemOnCursor();
        if (!curseur.getType().isAir() && !estBoussole(curseur)) {
            tout.add(curseur);
        }
        p.setItemOnCursor(null);
        p.getInventory().clear();
        if (auSol) {
            for (ItemStack it : tout) {
                w.dropItemNaturally(ici, it);
            }
            int xp = Math.min(100, p.getLevel() * 7);
            if (xp > 0) {
                w.spawn(ici, ExperienceOrb.class, o -> o.setExperience(xp));
            }
        }
    }

    private boolean litValide(@Nullable Location l) {
        return l != null && l.getWorld() != null && partie.contientMonde(l.getWorld()) && Tag.BEDS.isTagged(
                l.getBlock().getType());
    }

    private Location lieuDeReapparition(UUID id) {
        Location lit = lits.get(id);
        if (litValide(lit)) {
            return lit.clone().add(0.5, 0.6, 0.5);
        }
        lits.remove(id);
        List<PlanArene.Point> pts = Camp.reapparitions();
        PlanArene.Point pt = absolu(pts.get(Math.floorMod(id.hashCode(), pts.size())));
        return new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
    }

    private void reapparaitre(Player p) {
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setFallDistance(0);
        p.clearActivePotionEffects();
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExp(0);
        p.setLevel(0);
        p.setGameMode(GameMode.SURVIVAL);
        Location l = cageOuverte ? lieuDeReapparition(p.getUniqueId()) : null;
        if (l == null) {
            Participant part = partie.participant(p.getUniqueId());
            PlanArene.Point pt = partie.plan().apparition(part == null ? 0 : part.numero());
            l = new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch());
        }
        p.teleport(l);
        if (!coureur(p.getUniqueId()) && cageOuverte) {
            donnerBoussole(p);
            viser(p, false);
            // et encore juste après (le client peut ne pas avoir fini d'arriver) : la boussole revient déjà pointée
            if (partie.cadre().plugin().isEnabled()) {
                UUID id = p.getUniqueId();
                for (long t : new long[]{2L, 10L}) {
                    Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> {
                        Player x = Bukkit.getPlayer(id);
                        if (x != null && actif(x) && !partie.nettoyee() && partie.etat() == Cycle.Etat.EN_COURS) {
                            donnerBoussole(x);
                            viser(x, false);
                        }
                    }, t);
                }
            }
        }
        if (reglages.kitRapide()) {
            kit(p);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Portails, dragon
    // ════════════════════════════════════════════════════════════

    /** Un joueur de la partie prend un portail (pas annulé) : on note celui des coureurs pour la boussole. */
    void portail(Player p, Location depuis, @Nullable Location vers) {
        if (!actif(p)) {
            return;
        }
        // la plateforme pour tout le monde (sceptique 2.18.0 : un chasseur arrivé le premier dans l'End
        // tombait dans le vide, la plateforme n'était posée que pour les coureurs)
        if (vers != null && dim(vers.getWorld()) == Traqueur.Dim.END) {
            plateforme(vers);
        }
        if (!coureur(p.getUniqueId())) {
            return;
        }
        Traqueur.Pos pos = pos(depuis);
        if (pos != null) {
            portails.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Traqueur.Dim.class)).put(pos.dim(), pos);
        }
    }

    /** Un joueur arrive dans l'End par un portail : la plateforme d'obsidienne, comme en vanilla. */
    void plateforme(Location vers) {
        World w = vers.getWorld();
        if (w == null) {
            return;
        }
        int x0 = vers.getBlockX();
        int y0 = vers.getBlockY() - 1;
        int z0 = vers.getBlockZ();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                w.getBlockAt(x0 + dx, y0, z0 + dz).setType(Material.OBSIDIAN, false);
                for (int dy = 1; dy <= 3; dy++) {
                    Block b = w.getBlockAt(x0 + dx, y0 + dy, z0 + dz);
                    if (!b.getType().isAir()) {
                        b.setType(Material.AIR, false);
                    }
                }
            }
        }
    }

    /** Un joueur de la partie change de monde (dans le trio). */
    void changeMonde(Player p) {
        Traqueur.Dim d = dim(p.getWorld());
        if (d == null || !actif(p)) {
            return;
        }
        if (d == Traqueur.Dim.END && !quelquUnDansLEnd) {
            quelquUnDansLEnd = true;
        }
        boolean c = coureur(p.getUniqueId());
        if (c && d == Traqueur.Dim.END) {
            partie.cadre().msg().title(p, "<light_purple>L'End", "<gray>Le dragon t'attend", 5, 40, 10);
        }
        if (!c || solo) {
            return;
        }
        String nom = "<white>" + Msg.mini().escapeTags(p.getName()) + "</white>";
        annoncer("<light_purple>⚠ " + nom + (d == Traqueur.Dim.SURFACE ? " revient à la Surface !"
                : " entre " + d.dans() + " !"));
        for (Player x : partie.joueursDansLArene()) {
            if (coureur(x.getUniqueId()) || !actif(x)) {
                continue;
            }
            // les chasseurs l'apprennent en grand : le Nether, et surtout l'End (le moment fort de la partie)
            switch (d) {
                case NETHER -> {
                    partie.cadre().msg().title(x, "<red>Nether !", nom + " <gray>y est entré", 0, 40, 10);
                    x.playSound(x.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.6f, 1.3f);
                }
                case END -> {
                    partie.cadre().msg().title(x, "<light_purple>L'End !", nom + " <gray>va affronter le dragon", 0,
                            50, 10);
                    x.playSound(x.getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 0.5f, 0.7f);
                    x.playSound(x.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 0.6f);
                }
                case SURFACE -> x.playSound(x.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.25f, 1.6f);
            }
        }
    }

    /** Le dragon de l'End de la partie est mort. */
    void dragonTue(@Nullable Player tueur) {
        if (dragonMort || partie.etat() != Cycle.Etat.EN_COURS) {
            return;
        }
        dragonMort = true;
        tempsDragonMs = debutMs < 0 ? -1 : System.currentTimeMillis() - debutMs;
        tueurDragon = tueur == null ? null : tueur.getName();
        annoncer("<light_purple><b>Le dragon est mort !</b></light_purple>" + (tueurDragon == null ? ""
                : " <gray>(coup final : <white>" + Msg.mini().escapeTags(tueurDragon) + "</white>)"));
    }

    // ════════════════════════════════════════════════════════════
    //  Les absents (déconnexion)
    // ════════════════════════════════════════════════════════════

    @Override
    public boolean garderPlace(Player p) {
        if (reglages.absenceSec() <= 0) {
            return false;
        }
        ItemStack[] contenu = p.getInventory().getContents().clone();
        for (int i = 0; i < contenu.length; i++) {
            contenu[i] = contenu[i] == null ? null : contenu[i].clone();
        }
        absences.put(p.getUniqueId(), new Absence(System.currentTimeMillis() + reglages.absenceSec() * 1000L,
                p.getLocation().clone(), contenu, p.getLevel(), p.getExp(), p.getHealth(), p.getFoodLevel(),
                p.getSaturation(), List.copyOf(p.getActivePotionEffects())));
        annoncer("<yellow>" + Msg.mini().escapeTags(p.getName()) + " a perdu la connexion</yellow> <gray>: sa place"
                + " est gardée " + minutesSecondes(reglages.absenceSec()) + ".");
        return true;
    }

    @Override
    public @Nullable Location reprise(UUID id) {
        Absence a = absences.get(id);
        return a == null || a.ou().getWorld() == null ? null : a.ou();
    }

    @Override
    public long absenceRestanteMs(UUID id) {
        Absence a = absences.get(id);
        return a == null ? -1 : Math.max(0, a.jusqua() - System.currentTimeMillis());
    }

    @Override
    public void repris(Player p) {
        Absence a = absences.remove(p.getUniqueId());
        if (a == null) {
            return;
        }
        p.getInventory().setContents(a.contenu());
        p.setGameMode(GameMode.SURVIVAL);
        p.setLevel(a.niveau());
        p.setExp(a.xp());
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(Math.max(1, Math.min(a.vie(), max == null ? 20 : max.getValue())));
        p.setFoodLevel(a.faim());
        p.setSaturation(a.saturation());
        p.clearActivePotionEffects();
        p.addPotionEffects(a.effets());
        p.setAllowFlight(false);
        p.setFlying(false);
        if (!coureur(p.getUniqueId()) && cageOuverte) {
            donnerBoussole(p);
        }
        if (!cageOuverte && !coureur(p.getUniqueId())) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, (int) (avanceRestanteMs(
                    System.currentTimeMillis()) / 50) + 40, 0, false, false, false));
        }
        partie.cadre().msg().title(p, "<green>Te revoilà !", "<gray>Tu reprends ta partie", 0, 40, 10);
        annoncer("<green>" + Msg.mini().escapeTags(p.getName()) + " est de retour.");
    }

    @Override
    public @Nullable String texteAbandon(UUID id, String nom, boolean entreDeuxManches) {
        String n = "<white>" + Msg.mini().escapeTags(nom) + "</white>";
        if (pasRevenus.remove(id)) {
            return "<gray>" + n + " n'est pas revenu à temps. " + compteCoureurs() + ".";
        }
        return "<gray>" + n + " abandonne. " + compteCoureurs() + ".";
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tour (5 ticks)
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        if (!cageOuverte && debutMs >= 0 && avanceRestanteMs(now) <= 0) {
            ouvrirCage();
        }
        if (!cageOuverte && !solo && debutMs >= 0) {
            compteARebours(now);
        }
        for (Player p : partie.joueursDansLArene()) {
            equipes(p);
        }
        // les absents partis trop longtemps abandonnent
        for (Map.Entry<UUID, Absence> e : new ArrayList<>(absences.entrySet())) {
            if (!partie.absent(e.getKey())) {
                absences.remove(e.getKey());
            } else if (now >= e.getValue().jusqua()) {
                absences.remove(e.getKey());
                pasRevenus.add(e.getKey());
                partie.finAbsence(e.getKey());
            }
        }
        if (now - dernierePasse < 1000) {
            return;
        }
        dernierePasse = now;
        barresHorsDuTrio();
        for (Player p : partie.joueursDansLArene()) {
            barre(p, now);
            if (!actif(p) || coureur(p.getUniqueId()) || !cageOuverte) {
                continue;
            }
            donnerBoussole(p);
            viser(p, false);
        }
    }

    /**
     * Pendant l'avance : un tic-tac chaque seconde pour les chasseurs dans le noir, le chiffre en grand à 20, 15, 10,
     * puis de 5 à 1 (avec un battement de cœur à la fin) ; pour les coureurs, « Fuis ! N s d'avance ».
     */
    private void compteARebours(long now) {
        long s = (avanceRestanteMs(now) + 999) / 1000;
        if (s <= 0 || s == avanceDite) {
            return;
        }
        avanceDite = s;
        boolean grand = s <= 5 || s == 10 || s == 15 || s == 20;
        for (Player p : partie.joueursDansLArene()) {
            if (!actif(p)) {
                continue;
            }
            if (coureur(p.getUniqueId())) {
                if (grand) {
                    partie.cadre().msg().title(p, "", "<aqua>Fuis ! <white>" + s + " s</white> d'avance", 0, 25, 5);
                }
                continue;
            }
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, s % 2 == 0 ? 1.0f : 0.8f);
            if (s <= 3) {
                p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1f);
            }
            if (grand) {
                partie.cadre().msg().title(p, (s <= 3 ? "<red>" : "<gold>") + s, "<gray>La cage s'ouvre…", 0, 25, 5);
            }
        }
    }

    /**
     * Les résultats (pas de tick du jeu) : la barre passe au message de fin, des feux d'artifice partent sur les
     * gagnants plusieurs fois (la fin dure assez pour voir mourir le dragon).
     */
    private void resultats() {
        long now = System.currentTimeMillis();
        if (feteDepuis < 0) {
            feteDepuis = now;
            Issue i = issue;
            for (Map.Entry<UUID, BossBar> e : barres.entrySet()) {
                BossBar b = e.getValue();
                b.progress(1f);
                boolean gagne = i != null && !solo && coureur(e.getKey()) == i.coureursGagnent()
                        && partie.participant(e.getKey()) != null;
                b.color(i == null ? BossBar.Color.WHITE : i.coureursGagnent() ? BossBar.Color.BLUE : BossBar.Color.RED);
                b.name(Msg.mm(i == null ? "<gray>Partie terminée"
                        : solo ? (dragonMort ? "<light_purple>Dragon vaincu en <white>" + horloge(tempsDragonMs)
                        : "<gold>Entraînement terminé")
                        : (i.coureursGagnent() ? "<aqua>Victoire des coureurs" : "<red>Victoire des chasseurs")
                        + (partie.participant(e.getKey()) == null ? "" : gagne ? " <gray>· <green>bravo !"
                        : " <gray>· perdu, cette fois")));
            }
        }
        Issue i = issue;
        if (i != null && (!solo || dragonMort) && salves < 5 && now - feteDepuis >= salves * 2_000L) {
            salves++;
            feuxDArtifice(solo || i.coureursGagnent());
        }
    }

    /**
     * Les équipes du jeu sur le tableau de ce joueur : les coureurs en bleu clair, les chasseurs en rouge (pseudos et
     * liste Tab) ; pendant l'avance, aucun pseudo au-dessus des têtes (la cage ne trahit pas la direction de la fuite).
     */
    private void equipes(Player viewer) {
        org.bukkit.scoreboard.Scoreboard sb = partie.cadre().tableau().scoreboard(viewer.getUniqueId());
        if (sb == null) {
            return;
        }
        // cachés dès l'arrivée au camp (compte à rebours compris) et jusqu'à l'ouverture de la cage
        boolean caches = !cageOuverte && !solo
                && (partie.etat() == Cycle.Etat.EN_COURS || partie.etat() == Cycle.Etat.ATTENTE);
        for (boolean desCoureurs : new boolean[]{true, false}) {
            String nomEquipe = desCoureurs ? EQUIPE_COUREURS : EQUIPE_CHASSEURS;
            org.bukkit.scoreboard.Team t = sb.getTeam(nomEquipe);
            if (t == null) {
                t = sb.registerNewTeam(nomEquipe);
                t.color(desCoureurs ? net.kyori.adventure.text.format.NamedTextColor.AQUA
                        : net.kyori.adventure.text.format.NamedTextColor.RED);
                t.setAllowFriendlyFire(true);
            }
            org.bukkit.scoreboard.Team.OptionStatus v = caches ? org.bukkit.scoreboard.Team.OptionStatus.NEVER
                    : org.bukkit.scoreboard.Team.OptionStatus.ALWAYS;
            if (t.getOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY) != v) {
                t.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY, v);
            }
            for (Participant part : partie.participants()) {
                if (coureur(part.id()) == desCoureurs && !t.hasEntry(part.nom())) {
                    t.addEntry(part.nom());
                }
            }
        }
        equipeVue.add(viewer.getUniqueId());
    }

    /** Retire les équipes du jeu du tableau de ce joueur (il quitte la partie, ou elle est finie). */
    private void retirerEquipes(UUID id) {
        equipeVue.remove(id);
        org.bukkit.scoreboard.Scoreboard sb = partie.cadre().tableau().scoreboard(id);
        if (sb == null) {
            return;
        }
        for (String n : new String[]{EQUIPE_COUREURS, EQUIPE_CHASSEURS}) {
            org.bukkit.scoreboard.Team t = sb.getTeam(n);
            if (t != null) {
                t.unregister();
            }
        }
    }

    /** La barre ne suit jamais quelqu'un hors du trio (spectateur rentré en survie, parti pendant les résultats…). */
    private void barresHorsDuTrio() {
        for (UUID id : new ArrayList<>(equipeVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                retirerEquipes(id);
            }
        }
        for (UUID id : new ArrayList<>(barres.keySet())) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                BossBar b = barres.remove(id);
                if (pl != null && b != null) {
                    pl.hideBossBar(b);
                }
            }
        }
    }

    private void barre(Player p, long now) {
        UUID id = p.getUniqueId();
        BossBar b = barres.computeIfAbsent(id, k -> {
            BossBar x = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
            p.showBossBar(x);
            return x;
        });
        long avance = avanceRestanteMs(now);
        long total = reglages.tempsLimiteMin() * 60_000L;
        long ecoule = debutMs < 0 ? 0 : now - debutMs - reglages.avanceSec() * 1000L;
        long reste = Math.max(0, total - Math.max(0, ecoule));
        boolean c = coureur(id);
        if (!cageOuverte && !solo) {
            float f = reglages.avanceSec() <= 0 ? 0 : (float) avance / (reglages.avanceSec() * 1000f);
            b.progress(Math.max(0f, Math.min(1f, f)));
            b.color(BossBar.Color.YELLOW);
            b.name(Msg.mm(c ? "<yellow>Avance : <white>" + secondes(avance) + "</white> · fuis !"
                    : "<yellow>La cage s'ouvre dans <white>" + secondes(avance)));
        } else {
            b.progress(total <= 0 ? 0f : Math.max(0f, Math.min(1f, (float) reste / total)));
            boolean partiel = partie.participant(id) == null || !actif(p);
            b.color(c ? BossBar.Color.BLUE : BossBar.Color.RED);
            b.name(Msg.mm(partiel ? "<gray>Le dragon tient encore <white>" + horloge(reste)
                    : c ? "<aqua>Tue le dragon !</aqua> <gray>Plus que <white>" + horloge(reste)
                    : "<red>Attrape " + (coureurs.size() > 1 ? "les coureurs" : "le coureur")
                    + " !</red> <gray>Plus que <white>" + horloge(reste)));
        }
        p.showBossBar(b);
    }

    // ════════════════════════════════════════════════════════════
    //  Fin
    // ════════════════════════════════════════════════════════════

    private int coureursEnCourse() {
        int n = 0;
        for (UUID id : coureurs) {
            Participant part = partie.participant(id);
            if (part != null && part.enVie()) {
                n++;
            }
        }
        return n;
    }

    private int chasseursLa() {
        int n = 0;
        for (Participant part : partie.participants()) {
            if (!coureur(part.id()) && part.statut() != Participant.Statut.PARTI) {
                n++;
            }
        }
        return n;
    }

    private List<String> noms(boolean desCoureurs) {
        List<String> out = new ArrayList<>();
        for (Participant part : partie.participants()) {
            if (coureur(part.id()) == desCoureurs && part.statut() != Participant.Statut.PARTI) {
                out.add(part.nom());
            }
        }
        return out;
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (debutMs < 0) {
            return null;
        }
        Issue i = Issue.fin(dragonMort, coureursEnCourse(), chasseursLa(), solo);
        if (i == null) {
            return null;
        }
        issue = i;
        return resultat(i);
    }

    private Classement.Resultat resultat(Issue i) {
        return switch (i) {
            case COUREURS -> solo ? Classement.Resultat.sansGagnant("Dragon vaincu")
                    : Classement.Resultat.equipe(noms(true), false, coureurs.size() > 1 ? "Les coureurs gagnent !"
                    : "Le coureur gagne !");
            case FORFAIT_CHASSEURS -> Classement.Resultat.equipe(noms(true), false,
                    "Les chasseurs sont partis : " + (coureurs.size() > 1 ? "les coureurs gagnent !" : "le coureur gagne !"));
            case CHASSEURS -> Classement.Resultat.equipe(noms(false), false, "Les chasseurs gagnent !");
            case ENTRAINEMENT_FINI -> Classement.Resultat.sansGagnant("Entraînement terminé");
        };
    }

    @Override
    public Classement.Resultat finAuTemps() {
        if (solo) {
            return Classement.Resultat.sansGagnant("Temps écoulé : le dragon a tenu");
        }
        issue = Issue.CHASSEURS;
        return Classement.Resultat.equipe(noms(false), false, "Le dragon a tenu : les chasseurs gagnent !");
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        Issue i = issue;
        if (i == null) {
            return null;
        }
        String temps = tempsDragonMs >= 0 ? horloge(tempsDragonMs) : "";
        return switch (i) {
            case COUREURS -> new String[]{solo ? "<light_purple>Dragon vaincu !" : "<aqua>" + (coureurs.size() > 1
                    ? "Les coureurs gagnent !" : "Le coureur gagne !"), "<gray>Le dragon est mort en <white>" + temps};
            case FORFAIT_CHASSEURS -> new String[]{"<aqua>Victoire des coureurs", "<gray>Les chasseurs sont partis"};
            case CHASSEURS -> new String[]{"<red>Les chasseurs gagnent !", partie.issue() == Cycle.Issue.TEMPS
                    ? "<gray>Le dragon a tenu jusqu'au bout" : "<gray>" + (coureurs.size() > 1
                    ? "Tous les coureurs sont attrapés" : "Le coureur est attrapé")};
            case ENTRAINEMENT_FINI -> new String[]{"<gold>Fini !", "<gray>Entraînement terminé"};
        };
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        UUID id = viewer.getUniqueId();
        if (partie.participant(id) == null) {
            return null;
        }
        boolean c = coureur(id);
        List<String> bouts = new ArrayList<>();
        int m = morts.getOrDefault(id, 0);
        bouts.add(m == 0 ? "aucune mort" : TextUtil.count(m, "mort", "morts"));
        int t = tues.getOrDefault(id, 0);
        if (t > 0) {
            bouts.add(c ? TextUtil.count(t, "chasseur tué", "chasseurs tués")
                    : TextUtil.count(t, "coureur tué", "coureurs tués"));
        }
        if (c && !solo) {
            Long tombe = finCoureur.get(id);
            long tenu = tombe != null ? tombe : debutMs < 0 ? 0 : System.currentTimeMillis() - debutMs;
            bouts.add((tombe != null ? "attrapé au bout de " : "en course pendant ") + horloge(tenu));
        }
        if (dragonMort && c && tempsDragonMs >= 0) {
            bouts.add("dragon en " + horloge(tempsDragonMs));
        }
        Issue i = issue;
        String verdict = solo || i == null ? "" : c == i.coureursGagnent() ? "<green><b>Victoire !</b></green> "
                : "<red><b>Défaite.</b></red> ";
        String ligne = verdict + "<gray>Ta partie (" + (solo ? "entraînement" : c ? "coureur" : "chasseur") + ") : <white>"
                + String.join(", ", bouts) + "</white>.";
        String meilleur = meilleurChasseur();
        return meilleur == null ? ligne : ligne + "\n" + meilleur;
    }

    /** « Meilleur chasseur : Bob (2 coureurs attrapés) », ou null si personne n'a attrapé de coureur. */
    private @Nullable String meilleurChasseur() {
        if (solo) {
            return null;
        }
        String nom = null;
        int max = 0;
        for (Participant part : partie.participants()) {
            int t = tues.getOrDefault(part.id(), 0);
            if (!coureur(part.id()) && t > max) {
                max = t;
                nom = part.nom();
            }
        }
        return nom == null ? null : "<gray>Meilleur chasseur : <red>" + Msg.mini().escapeTags(nom) + "</red> ("
                + TextUtil.count(max, "coureur attrapé", "coureurs attrapés") + ").";
    }

    @Override
    public boolean compteLesStats() {
        return !solo;
    }

    @Override
    public long dureeFinMs(long parDefaut) {
        // assez longue pour voir le dragon mourir (une dizaine de secondes) et les feux d'artifice
        Cycle.Issue f = partie.issue();
        boolean jouee = f == Cycle.Issue.GAGNANT || f == Cycle.Issue.TEMPS;
        return jouee ? Math.max(parDefaut, solo ? 12_000 : 15_000) : parDefaut;
    }

    @Override
    public void finir() {
        Cycle.Issue fin = partie.issue();
        boolean jouee = fin == Cycle.Issue.GAGNANT || fin == Cycle.Issue.TEMPS;
        if (jouee && !solo) {
            compterStats();
        }
        for (Entity e : etiquettes) {
            if (e.isValid()) {
                e.remove();
            }
        }
        etiquettes.clear();
    }

    private void cacherLesBarres() {
        for (Map.Entry<UUID, BossBar> e : new ArrayList<>(barres.entrySet())) {
            Player pl = Bukkit.getPlayer(e.getKey());
            if (pl != null) {
                pl.hideBossBar(e.getValue());
            }
        }
        barres.clear();
    }

    private void compterStats() {
        try {
            String b = "mj." + Manhunt.ID + ".";
            boolean coureursGagnent = issue != null && issue.coureursGagnent();
            for (Participant part : partie.participants()) {
                UUID id = part.id();
                Compteurs.ajouter(id, b + "morts", morts.getOrDefault(id, 0));
                if (coureur(id)) {
                    if (part.statut() != Participant.Statut.PARTI && coureursGagnent) {
                        Compteurs.ajouter(id, b + "victoires-coureur", 1);
                    }
                    if (dragonMort && part.statut() != Participant.Statut.PARTI) {
                        Compteurs.ajouter(id, b + "dragons", 1);
                        if (tempsDragonMs > 0) {
                            Compteurs.min(id, b + "meilleur-temps-dragon", tempsDragonMs);
                        }
                    }
                } else {
                    Compteurs.ajouter(id, b + "kills-coureur", tues.getOrDefault(id, 0));
                    if (part.statut() != Participant.Statut.PARTI && !coureursGagnent && issue != null) {
                        Compteurs.ajouter(id, b + "victoires-chasseur", 1);
                    }
                }
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Manhunt : stats", t);
        }
    }

    private void feuxDArtifice(boolean coureursGagnent) {
        try {
            for (Player p : partie.joueursDansLArene()) {
                Participant part = partie.participant(p.getUniqueId());
                if (part == null || part.statut() == Participant.Statut.PARTI
                        || coureur(p.getUniqueId()) != coureursGagnent) {
                    continue;
                }
                Location at = p.getLocation();
                at.getWorld().spawn(at.clone().add(0, 1, 0), Firework.class, fw -> {
                    FireworkMeta meta = fw.getFireworkMeta();
                    meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                            .withColor(coureursGagnent ? Color.AQUA : Color.RED).withFade(Color.WHITE).trail(true)
                            .build());
                    meta.setPower(1);
                    fw.setFireworkMeta(meta);
                    fw.setSilent(false);
                });
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Manhunt : feu d'artifice", t);
        }
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        if (p.statut() != Participant.Statut.PARTI) {
            return;
        }
        absences.remove(p.id());
        retirerEquipes(p.id());
        Player pl = Bukkit.getPlayer(p.id());
        BossBar b = barres.remove(p.id());
        if (pl != null && b != null) {
            pl.hideBossBar(b);
        }
    }

    @Override
    public void nettoyer() {
        cacherLesBarres();
        for (UUID id : new ArrayList<>(equipeVue)) {
            retirerEquipes(id);
        }
        World end = monde(Traqueur.Dim.END);
        if (end != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.getWorld().equals(end)) {
                    retirerDeLaBarreDuDragon(end, p);
                }
            }
        }
        absences.clear();
        Cycle.Issue fin = partie.issue();
        if (fin != Cycle.Issue.GAGNANT && fin != Cycle.Issue.TEMPS) {
            return;
        }
        List<UUID> joueurs = new ArrayList<>();
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part != null && part.statut() != Participant.Statut.PARTI) {
                joueurs.add(p.getUniqueId());
            }
        }
        if (!joueurs.isEmpty() && partie.cadre().plugin().isEnabled()) {
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> proposerRevanche(joueurs), REVANCHE_TICKS);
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
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + Manhunt.ID
                    + "'><hover:show_text:'<gray>Rejoindre la file du Manhunt'><green>[Rejouer]</green></hover></click>");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage
    // ════════════════════════════════════════════════════════════

    private String compteCoureurs() {
        return compteCoureurs(0);
    }

    /** « 2 coureurs en course », sans compter {@code enMoins} coureurs qui viennent de tomber. */
    private String compteCoureurs(int enMoins) {
        int n = Math.max(0, coureursEnCourse() - enMoins);
        return n == 0 ? "Plus aucun coureur en course" : TextUtil.count(n, "coureur en course", "coureurs en course");
    }

    @Override
    public @Nullable String compteVivants(int vivants) {
        return compteCoureurs();
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        return solo ? null : "<aqua>●</aqua> <white>" + compteCoureurs();
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        if (debutMs < 0) {
            return null;
        }
        long avance = avanceRestanteMs(now);
        if (!cageOuverte && !solo) {
            return "<yellow>Avance : <white>" + secondes(avance);
        }
        long total = reglages.tempsLimiteMin() * 60_000L;
        long ecoule = now - debutMs - reglages.avanceSec() * 1000L;
        return "<gray>Temps : <white>" + horloge(Math.max(0, total - Math.max(0, ecoule)));
    }

    @Override
    public String titreTableau(Player viewer) {
        return "<gold><b>Manhunt</b>";
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        UUID me = viewer.getUniqueId();
        if (partie.etat() == Cycle.Etat.ATTENTE && partie.participant(me) != null) {
            equipes(viewer); // les couleurs dès l'arrivée au camp, avant le départ (tick ne tourne pas encore)
        }
        if (solo) {
            out.add("<gold>Entraînement <gray>· seul");
        } else if (partie.participant(me) != null) {
            out.add(coureur(me) ? "<gray>Tu es <aqua>coureur" + (vies(me) > 1 ? " <gray>(" + TextUtil.count(vies(me),
                    "vie", "vies") + ")" : "") : "<gray>Tu es <red>chasseur");
        }
        out.add("");
        for (UUID id : coureurs) {
            Participant part = partie.participant(id);
            if (part == null) {
                continue;
            }
            String n = Msg.mini().escapeTags(part.nom());
            if (part.statut() == Participant.Statut.PARTI) {
                out.add("<dark_gray>✘ " + n + " (parti)");
            } else if (!part.enVie()) {
                out.add("<red>✘ <gray>" + n);
            } else if (partie.absent(id)) {
                out.add("<yellow>⌛ <white>" + n + " <gray>" + secondes(absenceRestanteMs(id)));
            } else {
                Player p = Bukkit.getPlayer(id);
                Traqueur.Dim d = p == null ? null : dim(p.getWorld());
                out.add("<aqua>● <white>" + n + (d == null ? "" : " <gray>· " + d.court()));
            }
        }
        if (!solo) {
            out.add("<red>" + TextUtil.count(chasseursLa(), "chasseur", "chasseurs"));
        }
        if (quelquUnDansLEnd && !dragonMort) {
            Double vie = vieDuDragon();
            if (vie != null) {
                out.add("<light_purple>Dragon : <white>" + Math.round(vie * 100) + " %");
            }
        }
        return out;
    }

    /** Retire ce joueur de la barre « Ender Dragon » de cet End (s'il y en a une). */
    static void retirerDeLaBarreDuDragon(World end, Player p) {
        try {
            DragonBattle bat = end.getEnderDragonBattle();
            if (bat != null && bat.getBossBar() != null) {
                bat.getBossBar().removePlayer(p);
            }
        } catch (RuntimeException e) {
            // rien de grave : la barre partira toute seule au prochain tick du combat
        }
    }

    private @Nullable Double vieDuDragon() {
        World end = monde(Traqueur.Dim.END);
        DragonBattle bat = end == null ? null : end.getEnderDragonBattle();
        EnderDragon d = bat == null ? null : bat.getEnderDragon();
        if (d == null) {
            return null;
        }
        AttributeInstance max = d.getAttribute(Attribute.MAX_HEALTH);
        double m = max == null ? 200 : max.getValue();
        return Math.max(0, Math.min(1, d.getHealth() / m));
    }

    // ════════════════════════════════════════════════════════════
    //  Petits outils
    // ════════════════════════════════════════════════════════════

    boolean coureur(UUID id) {
        return coureurs.contains(id);
    }

    private int vies(UUID id) {
        return vies.getOrDefault(id, 0);
    }

    /** En jeu : participant en vie, dans le trio, pendant le jeu. */
    private boolean actif(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.enVie() && partie.dansLArene(p) && p.getGameMode() != GameMode.SPECTATOR;
    }

    Partie laPartie() {
        return partie;
    }

    boolean cageOuverte() {
        return cageOuverte;
    }

    /** Un bloc protégé du camp (la balise et son fer), dans le monde de la partie. */
    boolean protege(Block b) {
        return b.getWorld().getUID().equals(partie.world().getUID())
                && blocsProteges.contains(cle(b.getX(), b.getY(), b.getZ()));
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    private void envoyer(Player p, String text) {
        partie.cadre().msg().send(p, text);
    }

    static String secondes(long ms) {
        long s = (ms + 999) / 1000;
        return s >= 60 ? horloge(ms) : s + " s";
    }

    /** « 1:05:09 », « 12:30 ». */
    static String horloge(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long r = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, r) : String.format(Locale.ROOT, "%d:%02d", m, r);
    }

    /** « 90 minutes », « 1 minute ». */
    static String minutes(int n) {
        return TextUtil.count(n, "minute", "minutes");
    }

    /** « 2 minutes », « 30 secondes », « 1 minute 30 ». */
    static String minutesSecondes(int sec) {
        if (sec < 60) {
            return TextUtil.count(sec, "seconde", "secondes");
        }
        int m = sec / 60;
        int s = sec % 60;
        return s == 0 ? minutes(m) : TextUtil.count(m, "minute", "minutes") + " " + s;
    }

    /** Banc de test : fait comme si la partie avait commencé {@code ms} plus tôt. */
    void decaler(long ms) {
        if (debutMs >= 0) {
            debutMs -= ms;
        }
    }

    /**
     * L'état de la partie pour le banc de test ({@link PorteManhunt}) : « carte=foret camp=12,70,-30 cage=true
     * coureurs=Alice dragon=false fin=- » et, pour ce joueur, « role=chasseur vies=0 dim=SURFACE boussole=… ».
     */
    String etatBanc(@Nullable Player p) {
        List<String> nc = new ArrayList<>();
        for (UUID id : coureurs) {
            Participant part = partie.participant(id);
            nc.add(part == null ? id.toString() : part.nom());
        }
        StringBuilder sb = new StringBuilder("carte=" + carte.id() + " biome=" + biomeDepart + " bonpaysage=" + bonPaysage
                + " camp=" + cx + "," + cy + "," + cz + " debut=" + (debutMs >= 0) + " cage=" + cageOuverte + " coureurs=" + String.join(",", nc)
                + " solo=" + solo + " dragon=" + dragonMort + " end=" + quelquUnDansLEnd + " absents="
                + partie.absents().size() + " issue=" + (issue == null ? "-" : issue.name()));
        if (p != null) {
            UUID id = p.getUniqueId();
            sb.append(" role=").append(partie.participant(id) == null ? "-" : coureur(id) ? "coureur" : "chasseur")
                    .append(" vies=").append(vies(id)).append(" dim=").append(dim(p.getWorld()))
                    .append(" morts=").append(morts.getOrDefault(id, 0)).append(" tues=").append(tues.getOrDefault(id, 0))
                    .append(" lit=").append(lits.containsKey(id));
            String b = "-";
            for (ItemStack it : p.getInventory().getContents()) {
                if (estBoussole(it) && it.getItemMeta() instanceof CompassMeta cm) {
                    Location l = cm.getLodestone();
                    b = l == null ? "rien" : String.format(Locale.ROOT, "%s:%.0f,%.0f,%.0f",
                            l.getWorld() == null ? "?" : l.getWorld().getName(), l.getX(), l.getY(), l.getZ());
                }
            }
            sb.append(" boussole=").append(b);
            Map<Traqueur.Dim, Traqueur.Pos> pp = portails.get(id);
            sb.append(" portails=").append(pp == null ? 0 : pp.size());
        }
        return sb.toString();
    }
}
