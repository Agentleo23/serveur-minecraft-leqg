package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.bedwars.Terrain;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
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
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Sky Wars (thread principal). Le cadre s'occupe de l'arène, du compte à rebours (joueurs gelés dans
 * leur cage), des spectateurs et de la fin ; ici : les cages, les coffres (remplis au départ, puis une fois en cours de
 * partie), les blocs posés (seuls ceux-là se cassent), les seaux, les morts (pas de réapparition, l'inventaire tombe
 * sur place), la bordure qui rétrécit, le tableau et la barre de boss. Règle d'or : on ne touche un joueur que si la
 * partie le voit dans son arène ({@link Partie#dansLArene}).
 */
final class PartieSkyWars extends Jeu {

    /** Qui a frappé un joueur dans ces dernières millisecondes est compté s'il tombe dans le vide. */
    static final long DERNIER_COUP_MS = 10_000;
    /** On prévient avant le remplissage des coffres. */
    static final long AVANT_REMPLISSAGE_MS = 30_000;
    /** Les coffres remplis brillent ce temps-là. */
    static final long ETINCELLES_MS = 10_000;
    /** Dégâts de la bordure (par seconde) pour qui reste dehors. */
    static final double DEGATS_BORDURE = 2.0;

    private final ReglagesSkyWars reglages;
    private final PlanSkyWars carte;
    private final Terrain terrain;
    /** Le programme de la partie (sans la bordure pour un entraînement : fixé au départ). */
    private Calendrier calendrier;
    private final int parEquipe;
    private final Map<UUID, Integer> groupeDe = new LinkedHashMap<>();
    private final Set<Integer> groupesTombes = new HashSet<>();
    private final Map<UUID, long[]> dernierCoup = new HashMap<>();
    private final Map<UUID, UUID> dernierCoupDe = new HashMap<>();
    /** La cause des derniers dégâts de chaque joueur et quand (un coup mortel annulé n'est pas gardé par Minecraft). */
    private final Map<UUID, EntityDamageEvent.DamageCause> derniereCause = new HashMap<>();
    private final Map<UUID, Long> derniereCauseA = new HashMap<>();
    private final Set<String> coffresDeLaCarte = new HashSet<>();
    private final Set<String> ouverts = new HashSet<>();
    private final Map<UUID, Integer> coffresOuverts = new HashMap<>();
    private final Set<UUID> morts = new HashSet<>();
    private final List<Block> cages = new ArrayList<>();
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();
    private final BossBar barre = BossBar.bossBar(Msg.mm("<gold>Sky Wars"), 1f, BossBar.Color.YELLOW,
            BossBar.Overlay.PROGRESS);
    /** Un seul groupe (un joueur, ou une équipe) au départ : un entraînement, qui ne se gagne pas. */
    private boolean solo = true;
    private long debut = -1;
    private int remplissages;
    private boolean averti;
    private boolean remplissageFait;
    private boolean bordureLancee;
    private long dernierBord;
    private @Nullable UUID coupDeBordure;
    /** Jusqu'à quand des étincelles montrent les coffres qui viennent d'être remplis (ms ; 0 : pas d'étincelles). */
    private long etincellesJusqua;
    private long derniereEtincelle;
    /** La partie est gagnée (ou finie au temps) : la barre est dorée, le tableau n'annonce plus rien. */
    private boolean fini;

    PartieSkyWars(Partie partie, ReglagesSkyWars reglages, PlanSkyWars carte) {
        super(partie);
        this.reglages = reglages;
        this.carte = carte;
        this.parEquipe = reglages.joueursParEquipe();
        this.terrain = new Terrain(carte.yPoseMin(), carte.yPoseMax(), 0.5, 0.5, carte.bordureDepart() / 2, List.of());
        this.calendrier = reglages.calendrier();
        for (PlanSkyWars.Coffre c : carte.coffres()) {
            coffresDeLaCarte.add(cle(c.x(), c.y(), c.z()));
        }
    }

    private static String cle(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    /** Chaque participant dans son groupe (une fois : les participants n'existent qu'après la création du jeu). */
    private void inscrire() {
        for (Participant p : partie.participants()) {
            groupeDe.putIfAbsent(p.id(), Groupes.groupe(p.numero(), parEquipe));
        }
    }

    /** Les groupes qui ont encore quelqu'un (en vie ou éliminé, pas parti). */
    private Set<Integer> groupesPresents() {
        Set<Integer> out = new HashSet<>();
        for (Participant p : partie.participants()) {
            if (p.statut() != Participant.Statut.PARTI) {
                Integer g = groupeDe.get(p.id());
                if (g != null) {
                    out.add(g);
                }
            }
        }
        return out;
    }

    private Set<Integer> groupesEnVie() {
        List<UUID> vivants = new ArrayList<>();
        for (Participant p : partie.participants()) {
            if (p.enVie()) {
                vivants.add(p.id());
            }
        }
        return Groupes.enVie(groupeDe, vivants);
    }

    /** L'île de départ d'un groupe. */
    private int ileDe(int groupe) {
        int groupes = Math.min(carte.iles().size(), Groupes.nombre(partie.participants().size(), parEquipe));
        return Groupes.ile(groupe, groupes, carte.iles().size());
    }

    private boolean enJeu(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.enVie() && partie.etat() == Cycle.Etat.EN_COURS && !partie.enEntracte()
                && partie.dansLArene(p);
    }

    private boolean parDeux() {
        return parEquipe >= 2;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation : règles du monde, coffres, cages
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        inscrire();
        solo = groupesPresents().size() <= 1;
        World w = partie.world();
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(carte.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            // la barre de repérage dirait où sont les autres ; le feu et la lave brûlent (un seau de lave est une arme)
            w.setGameRule(org.bukkit.GameRules.LOCATOR_BAR, false);
            w.setGameRule(org.bukkit.GameRules.FIRE_DAMAGE, true);
            // toute la carte reste chargée : les coffres gardent leur contenu même loin des joueurs
            int r = carte.decor() + 2;
            for (int cx = (-r) >> 4; cx <= r >> 4; cx++) {
                for (int cz = (-r) >> 4; cz <= r >> 4; cz++) {
                    w.addPluginChunkTicket(cx, cz, partie.cadre().plugin());
                }
            }
            WorldBorder b = w.getWorldBorder();
            // très loin jusqu'à l'événement : un voile bleu derrière chaque île ferait cage et couperait la vue
            b.setSize(PlanSkyWars.BORDURE_INVISIBLE);
            b.setDamageAmount(0); // la bordure fait mal par le jeu (une élimination annoncée), pas par Minecraft
            b.setDamageBuffer(0);
            b.setWarningDistance(4);
        }
        peindreLesIles();
        remplirLesCoffres(true);
        poserLesCages();
    }

    /** La couleur d'une île de départ occupée (celle de son groupe), ou null si personne n'y part. */
    private @Nullable Groupes.Couleur couleurDeLIle(int ile) {
        for (Participant p : partie.participants()) {
            Integer g = groupeDe.get(p.id());
            if (g != null && p.statut() != Participant.Statut.PARTI && ileDe(g) == ile) {
                return Groupes.Couleur.de(g);
            }
        }
        return null;
    }

    /** Chaque île occupée prend la couleur de son groupe (bannières, tapis, vitres) : « l'île des Rouges ». */
    private void peindreLesIles() {
        World w = partie.world();
        for (PlanSkyWars.IleDepart ile : carte.iles()) {
            Groupes.Couleur c = couleurDeLIle(ile.numero());
            if (c == null) {
                continue;
            }
            for (PlanSkyWars.Peinture pt : carte.peinturesDeLIle(ile.numero())) {
                try {
                    w.getBlockAt(pt.x(), pt.y(), pt.z()).setBlockData(Bukkit.createBlockData("minecraft:"
                            + pt.etat(c.verre())), false);
                } catch (RuntimeException e) {
                    partie.cadre().plugin().getLogger().log(Level.FINE, "[skywars] peinture " + pt, e);
                }
            }
        }
    }

    /** Une cage de verre (3 × 3, du plancher au toit) autour de chaque place de départ occupée. */
    private void poserLesCages() {
        World w = partie.world();
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            Integer g = groupeDe.get(part.id());
            // la couleur seulement sur le plancher, le toit et les montants : à travers les murs, on voit clair
            Material couleur = Material.matchMaterial(Groupes.Couleur.de(g == null ? 0 : g).verre() + "_stained_glass");
            if (couleur == null) {
                couleur = Material.GLASS;
            }
            PlanArene.Point pt = partie.plan().apparition(part.numero());
            int x = (int) Math.floor(pt.x());
            int y = (int) Math.floor(pt.y());
            int z = (int) Math.floor(pt.z());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean bord = dx != 0 || dz != 0;
                    for (int dy = -1; dy <= 2; dy++) {
                        if (!bord && (dy == 0 || dy == 1)) {
                            continue; // la place du joueur
                        }
                        Block b = w.getBlockAt(x + dx, y + dy, z + dz);
                        boolean mur = (dy == 0 || dy == 1) && (dx == 0 || dz == 0);
                        if (b.getType().isAir()) {
                            b.setType(mur ? Material.GLASS : couleur, false);
                            cages.add(b);
                        }
                    }
                }
            }
        }
    }

    private void ouvrirLesCages() {
        World w = partie.world();
        for (Block b : cages) {
            if (b.getType().name().endsWith("STAINED_GLASS") || b.getType() == Material.GLASS) {
                org.bukkit.block.data.BlockData bd = b.getBlockData();
                b.setType(Material.AIR, false);
                w.spawnParticle(org.bukkit.Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.3, 0.3, 0.3, 0,
                        bd);
            }
        }
        // le verre qui se brise, une fois par cage
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            PlanArene.Point pt = partie.plan().apparition(part.numero());
            w.playSound(new Location(w, pt.x(), pt.y() + 1, pt.z()), Sound.BLOCK_GLASS_BREAK, 1f, 0.9f);
        }
        cages.clear();
    }

    // ════════════════════════════════════════════════════════════
    //  Les coffres
    // ════════════════════════════════════════════════════════════

    /** Remplit tous les coffres de la carte : le butin de départ ({@code premier}), ou le remplissage de mi-partie. */
    private void remplirLesCoffres(boolean premier) {
        SplittableRandom r = new SplittableRandom(partie.graine() ^ (premier ? 0x51C0FFEEL : 0x2EF111L));
        World w = partie.world();
        // les îles de départ : le même noyau partout
        List<Butin.Objet> noyau = Butin.noyau(r);
        Map<Integer, Integer> occupants = new HashMap<>();
        for (Participant p : partie.participants()) {
            Integer g = groupeDe.get(p.id());
            if (g != null) {
                occupants.merge(ileDe(g), 1, Integer::sum);
            }
        }
        for (PlanSkyWars.IleDepart ile : carte.iles()) {
            List<PlanSkyWars.Coffre> k = carte.coffresDeLIle(ile.numero());
            if (k.isEmpty()) {
                continue;
            }
            List<List<Butin.Objet>> contenus = premier
                    ? Butin.ile(r, noyau, k.size(), Math.max(1, occupants.getOrDefault(ile.numero(), 1)))
                    : Butin.remplissage(Butin.Sorte.ILE, r, k.size());
            for (int i = 0; i < k.size(); i++) {
                poserDans(w, k.get(i), contenus.get(i), r);
            }
        }
        for (Butin.Sorte s : new Butin.Sorte[]{Butin.Sorte.MILIEU, Butin.Sorte.CENTRE}) {
            List<PlanSkyWars.Coffre> k = carte.coffres(s);
            if (k.isEmpty()) {
                continue;
            }
            List<List<Butin.Objet>> contenus = premier
                    ? (s == Butin.Sorte.MILIEU ? Butin.milieu(r, k.size()) : Butin.centre(r, k.size()))
                    : Butin.remplissage(s, r, k.size());
            for (int i = 0; i < k.size(); i++) {
                poserDans(w, k.get(i), contenus.get(i), r);
            }
        }
        remplissages++;
    }

    /** Vide un coffre de la carte et y range ces objets (le coffre est reposé s'il le faut, pour exister vraiment). */
    private void poserDans(World w, PlanSkyWars.Coffre c, List<Butin.Objet> objets, SplittableRandom r) {
        try {
            Block b = w.getBlockAt(c.x(), c.y(), c.z());
            if (b.getType() != Material.CHEST) {
                String etat = carte.maquette().etat(c.x(), c.y(), c.z());
                b.setBlockData(Bukkit.createBlockData(etat == null ? "minecraft:chest" : "minecraft:"
                        + (etat.startsWith("minecraft:") ? etat.substring(10) : etat)), false);
            }
            // son nom, qu'on lit en l'ouvrant : à qui il est, et ce qu'on peut en attendre
            if (b.getState() instanceof Chest nomme) {
                nomme.customName(Msg.mm(nomDuCoffre(c)));
                nomme.update(true, false);
            }
            BlockState st = b.getState(false);
            if (!(st instanceof Chest chest)) {
                return;
            }
            Inventory inv = chest.getBlockInventory();
            inv.clear();
            for (Map.Entry<Integer, Butin.Objet> e : Butin.ranger(objets, r).entrySet()) {
                ItemStack it = objet(e.getValue());
                if (it != null) {
                    inv.setItem(e.getKey(), it);
                }
            }
        } catch (RuntimeException e) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "[skywars] coffre " + c, e);
        }
    }

    /** « Coffre de l'île rouge », « Coffre du milieu », « Coffre du centre » (MiniMessage). */
    private String nomDuCoffre(PlanSkyWars.Coffre c) {
        return switch (c.sorte()) {
            case ILE -> {
                Groupes.Couleur couleur = couleurDeLIle(c.ile());
                yield couleur == null ? "<!i><green>Coffre d'île"
                        : "<!i><green>Coffre de l'île <" + couleur.balise() + ">"
                        + couleur.nom().toLowerCase(java.util.Locale.ROOT) + "</" + couleur.balise() + ">";
            }
            case MILIEU -> "<!i><aqua>Coffre du milieu";
            case CENTRE -> "<!i><gold>Coffre du centre";
        };
    }

    /** L'objet de Minecraft d'un objet du butin (null s'il n'existe pas). */
    static @Nullable ItemStack objet(Butin.Objet o) {
        Material m = Material.matchMaterial(o.id());
        if (m == null || !m.isItem()) {
            return null;
        }
        ItemStack it = ItemStack.of(m, Math.max(1, Math.min(o.nombre(), m.getMaxStackSize())));
        for (String e : o.enchantements()) {
            String[] p = e.split(":");
            Enchantment ench = io.papermc.paper.registry.RegistryAccess.registryAccess()
                    .getRegistry(io.papermc.paper.registry.RegistryKey.ENCHANTMENT).get(NamespacedKey.minecraft(p[0]));
            if (ench != null) {
                it.addUnsafeEnchantment(ench, p.length > 1 ? Integer.parseInt(p[1]) : 1);
            }
        }
        if (o.potion() != null) {
            PotionType t = switch (o.potion()) {
                case "swiftness" -> PotionType.SWIFTNESS;
                case "healing" -> PotionType.HEALING;
                case "strength" -> PotionType.STRENGTH;
                case "regeneration" -> PotionType.REGENERATION;
                default -> null;
            };
            if (t != null) {
                it.editMeta(PotionMeta.class, pm -> pm.setBasePotionType(t));
            }
        }
        return it;
    }

    // ════════════════════════════════════════════════════════════
    //  Le départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        inscrire();
        debut = System.currentTimeMillis();
        // l'autre est parti pendant le compte à rebours : un entraînement
        solo = groupesPresents().size() <= 1;
        if (solo) {
            calendrier = calendrier.sansBordure(); // seul, rien ne pousse vers le centre (on reviendrait dehors)
        }
        ouvrirLesCages();
        boolean temps = partie.cadre().tempsDuMonde();
        for (Player p : partie.joueursDansLArene()) {
            if (!temps && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(carte.heure(), false);
            }
        }
        String nom = "<gold>Sky Wars</gold> <gray>: ";
        if (solo) {
            annoncer(nom + "entraînement sur <aqua>" + carte.carte().nom() + "</aqua>. Ouvre les coffres, construis des"
                    + " ponts, visite les îles : si tu tombes, tu reviens sur ton île. La partie dure "
                    + TextUtil.count(reglages.dureeMaxMin(), "minute", "minutes") + " au plus : <white>/qg quitter</white>"
                    + " pour arrêter.");
        } else {
            annoncer(nom + "carte <aqua>" + carte.carte().nom() + "</aqua>. Les trois coffres de ton île te donnent de"
                    + " quoi faire un pont, une arme et un peu d'armure ; les îles du milieu et le centre ont mieux. Pas de"
                    + " réapparition : " + (parDeux() ? "la dernière équipe debout gagne." : "le dernier debout gagne."));
            List<String> suite = new ArrayList<>();
            if (calendrier.remplissageMs() > 0) {
                suite.add("les coffres se remplissent à " + Calendrier.minutes(calendrier.remplissageMs()));
            }
            if (calendrier.bordureMs() > 0) {
                suite.add("la bordure rétrécit vers le centre à " + Calendrier.minutes(calendrier.bordureMs()));
            }
            if (!suite.isEmpty()) {
                annoncer("<gray>Au programme : " + Classement.liste(suite) + ".");
            }
            if (parDeux()) {
                for (int g : groupesPresents()) {
                    List<String> noms = new ArrayList<>();
                    for (UUID id : Groupes.membres(groupeDe, g)) {
                        Participant part = partie.participant(id);
                        if (part != null && part.statut() != Participant.Statut.PARTI) {
                            noms.add(Msg.mini().escapeTags(part.nom()));
                        }
                    }
                    annoncer("<gray>Équipe " + Groupes.Couleur.de(g).enCouleur() + " : <white>" + Classement.liste(noms)
                            + "</white>.");
                }
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            Integer g = groupeDe.get(p.getUniqueId());
            if (g == null || partie.participant(p.getUniqueId()) == null) {
                continue;
            }
            if (solo) {
                partie.cadre().msg().title(p, "<gold>Sky Wars", "<gray>Entraînement", 0, 40, 10);
            } else if (parDeux()) {
                Groupes.Couleur c = Groupes.Couleur.de(g);
                partie.cadre().msg().title(p, "<" + c.balise() + ">Équipe " + c.nom(), "<gray>Soyez la dernière équipe"
                        + " debout !", 0, 40, 10);
            } else {
                partie.cadre().msg().title(p, "<gold>Sky Wars", "<gray>Sois le dernier debout !", 0, 40, 10);
            }
        }
        couleursDesPseudos();
        afficherBarre(debut);
    }

    // ════════════════════════════════════════════════════════════
    //  La boucle (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        if (debut < 0) {
            return;
        }
        long joue = now - debut;
        long rem = calendrier.remplissageMs();
        if (rem > 0 && !averti && joue >= rem - AVANT_REMPLISSAGE_MS && joue < rem) {
            averti = true;
            annoncer("<gold>Les coffres se remplissent dans 30 secondes.");
        }
        if (rem > 0 && !remplissageFait && joue >= rem) {
            remplissageFait = true;
            remplirLesCoffres(false);
            ouverts.clear();
            etincellesJusqua = now + ETINCELLES_MS;
            World w = partie.world();
            for (PlanSkyWars.Coffre c : carte.coffres()) {
                w.playSound(new Location(w, c.x() + 0.5, c.y() + 0.5, c.z() + 0.5), Sound.BLOCK_CHEST_CLOSE, 0.7f, 1.1f);
            }
            annoncer("<gold><bold>Les coffres se remplissent !</bold></gold> <gray>Tous les coffres de la carte ont un"
                    + " nouveau butin.");
            for (Player p : partie.joueursDansLArene()) {
                partie.cadre().msg().title(p, "<gold>Coffres remplis !", "<gray>Va vite les piller", 5, 40, 10);
                p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 1f);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.4f);
            }
        }
        if (calendrier.bordureMs() > 0 && !bordureLancee && joue >= calendrier.bordureMs()) {
            bordureLancee = true;
            if (Espaces.isMiniJeux(partie.world())) {
                long ticks = Math.max(20, (calendrier.bordureFinMs() - calendrier.bordureMs()) / 50);
                WorldBorder b = partie.world().getWorldBorder();
                b.setSize(carte.bordureDepart()); // jusqu'ici, trop loin pour être vue
                b.changeSize(carte.bordureFin(), ticks);
            }
            annoncer("<red><bold>La bordure rétrécit !</bold></red> <gray>Elle se resserre autour de l'île du centre en "
                    + Calendrier.minutes(calendrier.bordureFinMs() - calendrier.bordureMs()) + " ; dehors, elle fait"
                    + " mal.");
            for (Player p : partie.joueursDansLArene()) {
                partie.cadre().msg().title(p, "<red>La bordure rétrécit !", "<gray>Rejoins le centre", 5, 50, 10);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1f);
            }
        }
        if (now - dernierBord >= 1000) {
            dernierBord = now;
            bordure();
        }
        if (now < etincellesJusqua && now - derniereEtincelle >= 500) {
            derniereEtincelle = now;
            World w = partie.world();
            for (PlanSkyWars.Coffre c : carte.coffres()) {
                w.spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, c.x() + 0.5, c.y() + 1.1, c.z() + 0.5, 4, 0.3, 0.25,
                        0.3, 0);
            }
        }
        couleursDesPseudos();
        afficherBarre(now);
    }

    /** La bordure fait mal à qui reste dehors (une fois par seconde). */
    private void bordure() {
        if (!bordureLancee || !Espaces.isMiniJeux(partie.world())) {
            return;
        }
        WorldBorder b = partie.world().getWorldBorder();
        double demi = b.getSize() / 2;
        Location c = b.getCenter();
        for (Player p : partie.joueursDansLArene()) {
            if (!enJeu(p) || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location l = p.getLocation();
            if (Math.abs(l.getX() - c.getX()) <= demi && Math.abs(l.getZ() - c.getZ()) <= demi) {
                continue;
            }
            partie.cadre().msg().actionBar(p, "<red>Tu es hors de la bordure : rejoins le centre !");
            // les dégâts sont faits ici (pas par un événement de dégâts : le cadre éliminerait tout de suite)
            if (p.getHealth() - DEGATS_BORDURE > 0.01) {
                p.setHealth(p.getHealth() - DEGATS_BORDURE);
                p.playHurtAnimation(0);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8f, 1f);
                continue;
            }
            coupDeBordure = p.getUniqueId();
            try {
                partie.mortelle(p, "a été rattrapé par la bordure", null);
            } finally {
                coupDeBordure = null;
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Morts : pas de réapparition (sauf à l'entraînement)
    // ════════════════════════════════════════════════════════════

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        UUID id = p.getUniqueId();
        if (!partie.dansLArene(p)) {
            return false;
        }
        boolean vide = cause.contains("vide") || p.getLocation().getY() < carte.sol() - 20;
        if (solo) {
            // entraînement : retour sur son île, avec ses affaires
            Participant part = partie.participant(id);
            PlanArene.Point pt = partie.plan().apparition(part == null ? 0 : part.numero());
            p.setFallDistance(0);
            p.setFireTicks(0);
            org.bukkit.attribute.AttributeInstance max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            p.setHealth(max == null ? 20 : max.getValue());
            p.teleport(new Location(partie.world(), pt.x(), carte.sol() + 1.0, pt.z(), pt.yaw(), 0f));
            partie.cadre().msg().title(p, "<yellow>Oups !", "<gray>Retour sur ton île (entraînement)", 0, 30, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
            return true;
        }
        long now = System.currentTimeMillis();
        boolean bord = id.equals(coupDeBordure);
        Player tueur = killer;
        if (tueur == null || tueur.getUniqueId().equals(id)) {
            tueur = null;
            long[] coup = dernierCoup.get(id);
            UUID par = dernierCoupDe.get(id);
            if (coup != null && par != null && now - coup[0] <= DERNIER_COUP_MS) {
                tueur = Bukkit.getPlayer(par);
            }
        }
        if (tueur != null && (!partie.dansLArene(tueur) || partie.participant(tueur.getUniqueId()) == null
                || coequipiers(tueur.getUniqueId(), id))) {
            tueur = null;
        }
        dernierCoup.remove(id);
        dernierCoupDe.remove(id);
        EntityDamageEvent.DamageCause dc = null;
        Long quand = derniereCauseA.get(id);
        if (quand != null && now - quand <= CAUSE_MS) {
            dc = derniereCause.get(id); // le coup mortel (annulé par le cadre : Minecraft ne l'a pas retenu)
        } else if (p.getLastDamageCause() != null) {
            dc = p.getLastDamageCause().getCause();
        }
        derniereCause.remove(id);
        derniereCauseA.remove(id);
        String pourquoi = pourquoi(bord, vide, tueur != null, dc);
        if (!vide) {
            lacherInventaire(p);
            partie.world().strikeLightningEffect(p.getLocation());
        }
        morts.add(id);
        partie.eliminer(p, pourquoi, tueur);
        if (tueur != null) {
            tueur.playSound(tueur.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.2f);
        }
        return true;
    }

    /** Un coup reçu il y a moins que ça est la cause de la mort. */
    static final long CAUSE_MS = 1_000;

    /** La phrase de la mort (« est tombé dans le vide », « s'est écrasé »…), d'après ce qui l'a causée. */
    static String pourquoi(boolean bordure, boolean vide, boolean tueur, EntityDamageEvent.@Nullable DamageCause dc) {
        if (bordure) {
            return "a été rattrapé par la bordure";
        }
        if (vide) {
            return tueur ? "a été poussé dans le vide" : "est tombé dans le vide";
        }
        if (dc == EntityDamageEvent.DamageCause.PROJECTILE && tueur) {
            return "a été abattu";
        }
        if (tueur) {
            return "a été tué";
        }
        return dc == null ? "est mort" : switch (dc) {
            case LAVA -> "a fini dans la lave";
            case FIRE, FIRE_TICK, CAMPFIRE -> "a brûlé";
            case FALL -> "s'est écrasé";
            case STARVATION -> "est mort de faim";
            default -> "est mort";
        };
    }

    /** Des dégâts reçus par un joueur en jeu (avant que le cadre annule un coup mortel) : on en retient la cause. */
    void degats(Player p, EntityDamageEvent.DamageCause cause) {
        if (partie.participant(p.getUniqueId()) != null && partie.dansLArene(p)) {
            derniereCause.put(p.getUniqueId(), cause);
            derniereCauseA.put(p.getUniqueId(), System.currentTimeMillis());
        }
    }

    /** Les affaires de la victime tombent là où elle est morte (pas dans le vide : elles sont perdues). */
    private void lacherInventaire(Player p) {
        Location l = p.getLocation();
        List<ItemStack> tout = new ArrayList<>();
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && !it.getType().isAir()) {
                tout.add(it.clone());
            }
        }
        ItemStack curseur = p.getItemOnCursor();
        if (!curseur.getType().isAir()) {
            tout.add(curseur.clone());
        }
        // la petite grille d'artisanat de l'inventaire (cases 1 à 4 ; la case 0 est le résultat)
        Inventory haut = p.getOpenInventory().getTopInventory();
        if (haut.getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) {
            for (int i = 1; i < haut.getSize(); i++) {
                ItemStack it = haut.getItem(i);
                if (it != null && !it.getType().isAir()) {
                    tout.add(it.clone());
                    haut.setItem(i, null);
                }
            }
        }
        p.getInventory().clear();
        p.setItemOnCursor(null);
        for (ItemStack it : tout) {
            partie.world().dropItemNaturally(l, it);
        }
    }

    private boolean coequipiers(UUID a, UUID b) {
        if (!parDeux() || a.equals(b)) {
            return false;
        }
        Integer ga = groupeDe.get(a);
        return ga != null && ga.equals(groupeDe.get(b));
    }

    /**
     * Retire les perles de l'Ender encore en vol de ce joueur (ou de tous, si null) : une perle qui retomberait dans
     * l'arène après son départ le ramènerait du salon dans l'arène (c'est le même espace).
     */
    private void retirerPerles(@Nullable UUID de) {
        for (org.bukkit.entity.EnderPearl perle : partie.world().getEntitiesByClass(org.bukkit.entity.EnderPearl.class)) {
            if (de == null || (perle.getShooter() instanceof Player s && s.getUniqueId().equals(de))) {
                perle.remove();
            }
        }
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        retirerPerles(p.id());
        Player pl = Bukkit.getPlayer(p.id());
        if (p.statut() == Participant.Statut.PARTI && pl != null) {
            // parti : on ne retire que ce que le jeu lui montrait (barre, heure, couleurs), jamais son état
            pl.hideBossBar(barre);
            barreVue.remove(p.id());
            if (heureVue.remove(p.id())) {
                pl.resetPlayerTime();
            }
            retirerEquipes(pl);
        }
        Integer g = groupeDe.get(p.id());
        if (g != null && parDeux() && !solo && !groupesEnVie().contains(g) && groupesTombes.add(g)) {
            annoncer("<gray>L'équipe " + Groupes.Couleur.de(g).enCouleur() + " <gray>est éliminée !");
            for (Player x : partie.joueursDansLArene()) {
                x.playSound(x.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.3f, 1.4f);
            }
        }
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (solo || debut < 0) {
            return null;
        }
        Set<Integer> restent = groupesEnVie();
        if (restent.size() > 1) {
            return null;
        }
        if (restent.isEmpty()) {
            return tombesEnsemble();
        }
        return gagnants(List.copyOf(restent), false);
    }

    @Override
    public Classement.Resultat finAuTemps() {
        if (solo) {
            return Classement.Resultat.sansGagnant("Entraînement terminé");
        }
        List<Integer> restent = new ArrayList<>(groupesEnVie());
        if (restent.isEmpty()) {
            return tombesEnsemble();
        }
        return gagnants(restent, restent.size() > 1);
    }

    /**
     * Plus personne debout : les derniers sont tombés ensemble (deux coups mortels au même moment, deux chutes dans le
     * vide…) et gagnent ensemble ; personne si le dernier debout est parti.
     */
    private Classement.Resultat tombesEnsemble() {
        Map<UUID, Integer> rangs = new HashMap<>();
        Set<UUID> partis = new HashSet<>();
        for (Participant p : partie.participants()) {
            rangs.put(p.id(), p.rangElimination());
            if (p.statut() == Participant.Statut.PARTI) {
                partis.add(p.id());
            }
        }
        Set<Integer> g = Groupes.derniersTombes(groupeDe, rangs, partis);
        if (g.isEmpty()) {
            return Classement.Resultat.aucun();
        }
        return gagnants(List.copyOf(g), g.size() > 1);
    }

    /** Le résultat pour ces groupes : leurs joueurs (pas ceux partis), avec la phrase des équipes par deux. */
    private Classement.Resultat gagnants(List<Integer> groupes, boolean egalite) {
        List<String> noms = new ArrayList<>();
        List<String> equipes = new ArrayList<>();
        for (int g : groupes) {
            for (UUID id : Groupes.membres(groupeDe, g)) {
                Participant part = partie.participant(id);
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    noms.add(part.nom());
                }
            }
            equipes.add(Groupes.Couleur.de(g).nom());
        }
        if (!parDeux()) {
            return noms.isEmpty() ? Classement.Resultat.aucun() : new Classement.Resultat(noms, egalite);
        }
        String phrase = egalite ? "Égalité entre les équipes " + Classement.liste(equipes) + " !"
                : "L'équipe " + equipes.getFirst() + " gagne !";
        return Classement.Resultat.equipe(noms, egalite, phrase);
    }

    @Override
    public String chute() {
        return "est tombé dans le vide";
    }

    /**
     * La fin mise en valeur : la barre de boss dorée (« Victoire de Alice ! »), plus d'événement au tableau, des feux
     * d'artifice autour des gagnants, et le titre « Alice gagne ! » sous lequel on lit « Dernier debout sur l'Archipel du
     * QG ».
     */
    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        fini = true;
        String titre = null;
        String sous = null;
        if (solo) {
            barreDeFin("<gold>Entraînement terminé", BossBar.Color.YELLOW);
            return null;
        }
        if (r.gagnants().isEmpty()) {
            barreDeFin("<gray>Personne ne gagne cette fois", BossBar.Color.WHITE);
            return null;
        }
        if (r.egalite()) {
            barreDeFin("<gold>Égalité ! <white>" + Msg.mini().escapeTags(Classement.liste(r.gagnants())),
                    BossBar.Color.YELLOW);
        } else if (parDeux() && r.equipe() != null) {
            Groupes.Couleur c = couleurDesGagnants(r);
            String eq = c == null ? "" : " " + c.enCouleur();
            barreDeFin("<gold>Victoire de l'équipe" + eq + " <gold>!", BossBar.Color.YELLOW);
            titre = c == null ? null : "<gold>L'équipe " + c.enCouleur() + " <gold>gagne !";
            sous = "<white>" + Msg.mini().escapeTags(Classement.liste(r.gagnants())) + " <gray>· derniers debout "
                    + carte.carte().lieu();
        } else {
            String nom = Msg.mini().escapeTags(r.gagnants().getFirst());
            barreDeFin("<gold>Victoire de <white>" + nom + "</white> !", BossBar.Color.YELLOW);
            titre = "<gold>" + nom + " gagne !";
            sous = "<gray>Dernier debout " + carte.carte().lieu();
        }
        feuxDArtifice(r.gagnants());
        return titre == null ? null : new String[]{titre, sous};
    }

    /** La couleur de l'équipe gagnante (d'après ses joueurs), ou null. */
    private Groupes.@Nullable Couleur couleurDesGagnants(Classement.Resultat r) {
        for (Participant p : partie.participants()) {
            if (r.gagnants().contains(p.nom())) {
                Integer g = groupeDe.get(p.id());
                if (g != null) {
                    return Groupes.Couleur.de(g);
                }
            }
        }
        return null;
    }

    private void barreDeFin(String nom, BossBar.Color couleur) {
        barre.name(Msg.mm(nom));
        barre.progress(1f);
        barre.color(couleur);
    }

    /** Fusées tirées autour de chaque gagnant encore dans l'arène, et sur combien de temps (ticks). */
    static final int FUSEES = 10;
    static final int FUSEES_TICKS = 80;

    /** Des feux d'artifice autour des gagnants (ils montent haut : personne n'est touché, et rien ne fait mal à la fin). */
    private void feuxDArtifice(List<String> gagnants) {
        if (!partie.cadre().plugin().isEnabled()) {
            return;
        }
        List<Location> points = new ArrayList<>();
        for (String nom : gagnants) {
            Player p = Bukkit.getPlayerExact(nom);
            if (p != null && partie.dansLArene(p) && partie.participant(p.getUniqueId()) != null) {
                points.add(p.getLocation());
            }
        }
        if (points.isEmpty()) {
            points.add(new Location(partie.world(), 0.5, carte.sol() + 4, 0.5));
        }
        SplittableRandom rng = new SplittableRandom(partie.graine() ^ 0xF1AE5L);
        for (int k = 0; k < FUSEES; k++) {
            Location centre = points.get(k % points.size());
            double a = rng.nextDouble(Math.PI * 2);
            double d = 3 + rng.nextDouble(2.5);
            Location at = centre.clone().add(Math.cos(a) * d, 0.5, Math.sin(a) * d);
            long quand = 6L + (long) k * FUSEES_TICKS / FUSEES;
            int graine = rng.nextInt();
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> feu(at, graine), quand);
        }
    }

    private void feu(Location at, int graine) {
        if (partie.nettoyee() || at.getWorld() == null) {
            return;
        }
        SplittableRandom rng = new SplittableRandom(graine);
        try {
            at.getWorld().spawn(at, org.bukkit.entity.Firework.class, fw -> {
                org.bukkit.inventory.meta.FireworkMeta meta = fw.getFireworkMeta();
                org.bukkit.Color or = org.bukkit.Color.fromRGB(0xffc81e);
                org.bukkit.Color[] autres = {org.bukkit.Color.fromRGB(0xffe36b), org.bukkit.Color.fromRGB(0x7fd6ff),
                        org.bukkit.Color.fromRGB(0xe0c3fc), org.bukkit.Color.WHITE};
                meta.addEffect(org.bukkit.FireworkEffect.builder()
                        .with(rng.nextBoolean() ? org.bukkit.FireworkEffect.Type.BALL_LARGE
                                : org.bukkit.FireworkEffect.Type.STAR)
                        .withColor(or, autres[rng.nextInt(autres.length)])
                        .withFade(org.bukkit.Color.WHITE).trail(true).flicker(rng.nextBoolean()).build());
                meta.setPower(1 + rng.nextInt(2));
                fw.setFireworkMeta(meta);
                fw.setPersistent(false);
            });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Sky Wars : feu d'artifice", t);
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
            case EntityDamageByEntityEvent d -> coup(p, d);
            case PlayerInteractEvent i -> ouvrir(p, i);
            case PlayerItemConsumeEvent c -> {
                if (c.getItem().getType() == Material.POTION) {
                    c.setReplacement(ItemStack.empty()); // pas de fiole vide qui traîne
                }
            }
            default -> {
            }
        }
    }

    private void refus(Player p, Terrain.Pose pose) {
        partie.cadre().msg().actionBar(p, switch (pose) {
            case TROP_HAUT -> "<red>Tu ne peux pas construire plus haut.";
            case TROP_BAS -> "<red>Tu ne peux pas construire plus bas.";
            case BORD -> "<red>C'est le bord de la carte.";
            default -> "<red>Pas ici.";
        });
    }

    private void poser(Player p, BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (!enJeu(p)) {
            e.setCancelled(true);
            return;
        }
        Terrain.Pose pose = terrain.peutPoser(b.getX(), b.getY(), b.getZ());
        if (pose != Terrain.Pose.OK) {
            e.setCancelled(true);
            refus(p, pose);
            return;
        }
        if (b.getType() == Material.TNT) {
            e.setCancelled(true); // pas de TNT dans le Sky Wars (elle ne vient jamais des coffres)
            return;
        }
        terrain.pose(b.getX(), b.getY(), b.getZ());
    }

    private void casser(Player p, BlockBreakEvent e) {
        Block b = e.getBlock();
        e.setExpToDrop(0);
        if (Socle.plante(b.getType().getKey().getKey())) {
            // une herbe ou une fleur fauchée en plein combat : elle part, sans rien donner et sans message
            e.setDropItems(false);
            return;
        }
        if (!terrain.retire(b.getX(), b.getY(), b.getZ())) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(p, "<gray>Tu ne peux casser que les blocs posés par les joueurs.");
            return;
        }
        // le bloc revient dans la main de celui qui le casse (pas de butin de bloc dans les arènes, d'habitude)
        Material m = b.getType();
        if (m.isItem() && !m.isAir() && enJeu(p)) {
            Location l = b.getLocation().add(0.5, 0.3, 0.5);
            for (ItemStack reste : p.getInventory().addItem(ItemStack.of(m)).values()) {
                partie.world().dropItem(l, reste);
            }
        }
    }

    /** Un coup entre joueurs : pas entre coéquipiers ; on retient qui a frappé (pour le vide). */
    private void coup(Player attaquant, EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victime) || victime.getUniqueId().equals(attaquant.getUniqueId())) {
            return;
        }
        if (coequipiers(attaquant.getUniqueId(), victime.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        dernierCoup.put(victime.getUniqueId(), new long[]{System.currentTimeMillis()});
        dernierCoupDe.put(victime.getUniqueId(), attaquant.getUniqueId());
    }

    /** Un coffre de la carte ouvert pour la première fois (depuis le dernier remplissage) : compté. */
    private void ouvrir(Player p, PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || b == null || b.getType() != Material.CHEST
                || !coffresDeLaCarte.contains(cle(b.getX(), b.getY(), b.getZ()))) {
            return;
        }
        if (ouverts.add(p.getUniqueId() + ":" + cle(b.getX(), b.getY(), b.getZ()))) {
            coffresOuverts.merge(p.getUniqueId(), 1, Integer::sum);
        }
    }

    // ── appelés par l'écouteur du Sky Wars ──

    /** Un seau vidé : seulement là où l'on peut poser un bloc (la source compte comme un bloc posé). */
    void vider(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (!enJeu(p)) {
            e.setCancelled(true);
            return;
        }
        if (b.getBlockData() instanceof org.bukkit.block.data.Waterlogged && !terrain.posee(b.getX(), b.getY(), b.getZ())) {
            // de l'eau dans un bloc de la carte (une dalle, une barrière, un feu de camp) : il deviendrait cassable
            e.setCancelled(true);
            partie.cadre().msg().actionBar(p, "<gray>Pas dans un bloc de la carte.");
            return;
        }
        Terrain.Pose pose = terrain.peutPoser(b.getX(), b.getY(), b.getZ());
        if (pose != Terrain.Pose.OK) {
            e.setCancelled(true);
            refus(p, pose);
            return;
        }
        terrain.pose(b.getX(), b.getY(), b.getZ());
    }

    /** Un seau rempli : seulement l'eau ou la lave posée par un joueur (jamais la lave du volcan). */
    void remplir(PlayerBucketFillEvent e) {
        Block b = e.getBlockClicked();
        if (!enJeu(e.getPlayer()) || !terrain.posee(b.getX(), b.getY(), b.getZ())) {
            e.setCancelled(true);
            return;
        }
        if (b.isLiquid()) {
            terrain.retire(b.getX(), b.getY(), b.getZ()); // la source part ; un bloc posé qui avait de l'eau reste posé
        }
    }

    /** L'eau et la lave posées coulent, mais pas jusqu'au fond du vide ni au-delà du bord. */
    void couler(BlockFromToEvent e) {
        Block to = e.getToBlock();
        if (to.getY() < carte.yPoseMin() || terrain.peutPoser(to.getX(), to.getY(), to.getZ()) == Terrain.Pose.BORD) {
            e.setCancelled(true);
        }
    }

    /** La pierre ou l'obsidienne née de l'eau et de la lave se casse, comme un bloc posé. */
    void former(BlockFormEvent e) {
        Block b = e.getBlock();
        Material m = e.getNewState().getType();
        if (m == Material.COBBLESTONE || m == Material.STONE || m == Material.OBSIDIAN || m == Material.BASALT) {
            terrain.pose(b.getX(), b.getY(), b.getZ());
        }
    }

    /** Une téléportation (perle, chorus) d'un joueur de cette arène : seulement pour un joueur en jeu, dans l'arène. */
    boolean teleportationPermise(Player p, @Nullable Location vers) {
        return enJeu(p) && vers != null && vers.getWorld() != null
                && vers.getWorld().getUID().equals(partie.world().getUID());
    }

    // ════════════════════════════════════════════════════════════
    //  Tableau, barre de boss, couleurs
    // ════════════════════════════════════════════════════════════

    /** Un entraînement (seul sur la carte) ne compte aucune stat, pas même un abandon. */
    @Override
    public boolean compteLesStats() {
        return !solo;
    }

    @Override
    public @Nullable String compteVivants(int vivants) {
        if (parDeux() && !solo) {
            return TextUtil.count(groupesEnVie().size(), "équipe en vie", "équipes en vie");
        }
        return null;
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        if (parDeux() && !solo) {
            return "<green>●</green> <white>" + TextUtil.count(groupesEnVie().size(), "équipe en vie", "équipes en vie");
        }
        return super.ligneVivants(vivants);
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        long joue = debut < 0 ? 0 : now - debut;
        out.add("");
        boolean enCours = !fini && partie.etat() == Cycle.Etat.EN_COURS;
        if (enCours && calendrier.bordureEnMouvement(joue)) {
            out.add("<red>Bordure au centre dans :</red> <white>" + Calendrier.minutes(calendrier.bordureFinMs() - joue));
        } else if (enCours) {
            Calendrier.Etape e = calendrier.prochaine(joue);
            if (e != null && e.sorte() != Calendrier.Sorte.FIN) {
                out.add("<#e0c3fc>" + e.sorte().court() + " :</#e0c3fc> <white>" + Calendrier.minutes(e.aMs() - joue));
            }
        }
        Participant part = partie.participant(viewer.getUniqueId());
        if (part != null) {
            out.add("<gray>Éliminations : <white>" + part.eliminations());
            Integer g = groupeDe.get(viewer.getUniqueId());
            if (parDeux() && g != null) {
                out.add("<gray>Équipe : " + Groupes.Couleur.de(g).enCouleur());
            } else if (g != null && !solo) {
                out.add("<gray>Ton île : " + Groupes.Couleur.de(g).enCouleur());
            }
        }
        out.add("<gray>Carte : <white>" + carte.carte().nom());
        return out;
    }

    /** La barre de boss : le prochain événement et le temps qu'il reste avant. */
    private void afficherBarre(long now) {
        long joue = debut < 0 ? 0 : now - debut;
        String nom;
        float progres;
        BossBar.Color couleur;
        if (calendrier.bordureEnMouvement(joue)) {
            long reste = calendrier.bordureFinMs() - joue;
            nom = "<red>La bordure rétrécit : <white>" + Calendrier.minutes(reste);
            progres = (float) reste / Math.max(1, calendrier.bordureFinMs() - calendrier.bordureMs());
            couleur = BossBar.Color.RED;
        } else {
            Calendrier.Etape e = calendrier.prochaine(joue);
            Calendrier.Etape avant = calendrier.precedente(joue);
            if (e == null) {
                nom = "<gold>Partie terminée";
                progres = 1f;
                couleur = BossBar.Color.YELLOW;
            } else {
                long depuis = avant == null ? 0 : (avant.sorte() == Calendrier.Sorte.BORDURE ? calendrier.bordureFinMs()
                        : avant.aMs());
                long reste = e.aMs() - joue;
                nom = switch (e.sorte()) {
                    case REMPLISSAGE -> "<gold>Remplissage des coffres dans <white>" + Calendrier.minutes(reste);
                    case BORDURE -> "<yellow>La bordure rétrécit dans <white>" + Calendrier.minutes(reste);
                    case FIN -> "<gray>Fin de la partie dans <white>" + Calendrier.minutes(reste);
                };
                progres = (float) reste / Math.max(1, e.aMs() - depuis);
                couleur = e.sorte() == Calendrier.Sorte.REMPLISSAGE ? BossBar.Color.YELLOW
                        : e.sorte() == Calendrier.Sorte.BORDURE ? BossBar.Color.PINK : BossBar.Color.WHITE;
            }
        }
        barre.name(Msg.mm(nom));
        barre.progress(Math.max(0f, Math.min(1f, progres)));
        barre.color(couleur);
        for (Player p : partie.joueursDansLArene()) {
            if (barreVue.add(p.getUniqueId())) {
                p.showBossBar(barre);
            }
            if (!partie.cadre().tempsDuMonde() && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(carte.heure(), false);
            }
        }
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                if (pl != null) {
                    pl.hideBossBar(barre);
                    if (heureVue.remove(id)) {
                        pl.resetPlayerTime();
                    }
                    retirerEquipes(pl); // un spectateur reparti au salon ne garde pas les couleurs des équipes
                }
                barreVue.remove(id);
            }
        }
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        UUID id = viewer.getUniqueId();
        Participant part = partie.participant(id);
        if (part == null) {
            return null;
        }
        int k = coffresOuverts.getOrDefault(id, 0);
        if (solo) {
            return "<gray>Entraînement terminé (" + TextUtil.count(k, "coffre ouvert", "coffres ouverts")
                    + ") : à toi les vraies parties !";
        }
        return bilan(part.eliminations(), k);
    }

    /** « Tu as éliminé 2 joueurs et ouvert 3 coffres. », « Tu n'as éliminé personne et tu n'as ouvert aucun coffre. »… */
    static String bilan(int eliminations, int coffres) {
        String e = eliminations == 0 ? "Tu n'as éliminé personne"
                : "Tu as éliminé <white>" + TextUtil.count(eliminations, "joueur", "joueurs") + "</white>";
        String c;
        if (coffres == 0) {
            c = eliminations == 0 ? " et tu n'as ouvert aucun coffre." : ", sans ouvrir aucun coffre.";
        } else {
            c = (eliminations == 0 ? ", mais tu as ouvert <white>" : " et ouvert <white>")
                    + TextUtil.count(coffres, "coffre", "coffres") + "</white>.";
        }
        return "<gray>" + e + c;
    }

    /** Par deux : les pseudos à la couleur de leur équipe (dans le tableau à part de chaque joueur de l'arène). */
    private void couleursDesPseudos() {
        if (!parDeux() || solo) {
            return;
        }
        for (Player viewer : partie.joueursDansLArene()) {
            Scoreboard sb = partie.cadre().tableau().scoreboard(viewer.getUniqueId());
            if (sb == null) {
                continue;
            }
            for (int g : groupesPresents()) {
                Groupes.Couleur c = Groupes.Couleur.de(g);
                String nom = "sw_" + c.name().toLowerCase(java.util.Locale.ROOT);
                Team t = sb.getTeam(nom);
                if (t == null) {
                    t = sb.registerNewTeam(nom);
                    net.kyori.adventure.text.format.TextColor tc = Msg.mm("<" + c.balise() + ">x").color();
                    net.kyori.adventure.text.format.NamedTextColor proche = tc == null
                            ? net.kyori.adventure.text.format.NamedTextColor.WHITE
                            : net.kyori.adventure.text.format.NamedTextColor.nearestTo(tc);
                    t.color(proche);
                    t.setAllowFriendlyFire(false);
                    t.setCanSeeFriendlyInvisibles(true);
                }
                for (UUID id : Groupes.membres(groupeDe, g)) {
                    Participant part = partie.participant(id);
                    if (part != null && part.statut() != Participant.Statut.PARTI && !t.hasEntry(part.nom())) {
                        t.addEntry(part.nom());
                    }
                }
            }
        }
    }

    /** Retire les équipes du Sky Wars du tableau d'un joueur. */
    private void retirerEquipes(Player p) {
        Scoreboard sb = partie.cadre().tableau().scoreboard(p.getUniqueId());
        if (sb == null) {
            return;
        }
        for (Team t : List.copyOf(sb.getTeams())) {
            if (t.getName().startsWith("sw_")) {
                t.unregister();
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Fin : statistiques, nettoyage
    // ════════════════════════════════════════════════════════════

    @Override
    public void finir() {
        retirerPerles(null); // tout le monde revient au salon : plus aucune perle ne doit retomber dans l'arène
        for (Participant part : partie.participants()) {
            Player p = Bukkit.getPlayer(part.id());
            if (p != null) {
                retirerEquipes(p);
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            retirerEquipes(p);
        }
        if (Espaces.isMiniJeux(partie.world())) {
            partie.world().removePluginChunkTickets(partie.cadre().plugin());
        }
        Cycle.Issue issue = partie.issue();
        if (!solo && debut >= 0 && (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS)) {
            compterStats();
        }
    }

    /** Les statistiques du Sky Wars (une vraie partie jouée jusqu'au bout seulement). */
    private void compterStats() {
        try {
            for (Participant part : partie.participants()) {
                UUID id = part.id();
                if (morts.contains(id)) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + SkyWars.ID + ".morts", 1);
                }
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + SkyWars.ID + ".coffres",
                        coffresOuverts.getOrDefault(id, 0));
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Sky Wars : stats", t);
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
            if (pl != null) {
                pl.resetPlayerTime();
            }
        }
        heureVue.clear();
        // la revanche : proposée au salon à ceux qui ont joué jusqu'au bout (une vraie partie seulement)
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
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + SkyWars.ID + "'>"
                    + "<hover:show_text:'<gray>Rejoindre la file du Sky Wars'><green>[Rejouer au Sky Wars]</green>"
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

    Terrain terrain() {
        return terrain;
    }

    PlanSkyWars carte() {
        return carte;
    }

    int remplissages() {
        return remplissages;
    }
}
