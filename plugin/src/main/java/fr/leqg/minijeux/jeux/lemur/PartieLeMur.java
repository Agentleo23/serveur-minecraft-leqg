package fr.leqg.minijeux.jeux.lemur;

import com.destroystokyo.paper.profile.PlayerProfile;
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
import io.papermc.paper.datacomponent.item.ResolvableProfile;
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
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie du Mur, en manches et en vagues (thread principal). Les murs n'ont pas de vrais blocs : ce sont des blocs
 * d'affichage qui glissent tout seuls chez les joueurs (une seule animation par mur, sans paquet à chaque tick), et
 * c'est le serveur qui suit le mur, tick après tick, pour voir qui il touche ({@link Collision}). Qui est touché est
 * poussé devant le mur, jusque dans le vide : jamais de bloc où rester coincé, jamais de téléportation. Les joueurs
 * peuvent se pousser (des coups sans dégâts). Entre deux manches : on voit qui l'a gagnée, tout le monde revient sur le
 * plateau, immobile pendant le compte à rebours.
 */
final class PartieLeMur extends Jeu {

    /** Pause après une manche, pour voir qui l'a gagnée. */
    static final long ENTRACTE_MS = 4_000;
    /** Compte à rebours avant chaque nouvelle manche. */
    static final long DEPART_MS = 3_000;
    /** Le premier mur arrive ce temps-là après le départ (ticks). */
    static final int PREMIER_MUR = 50;
    /** Le mur reste ce temps dans sa porte avant de partir (ticks) : on voit les trous. */
    static final int APPARITION = 24;
    /** Pause entre deux vagues (ticks). */
    static final int PAUSE = 16;
    /** La revanche est proposée au salon ce temps-là après le retour (ticks). */
    static final long REVANCHE_TICKS = 40;
    /** Une poussée d'un joueur compte s'il tombe dans ce délai. */
    static final long POUSSEE_MS = 4_000;
    /** Entre deux coups d'un même joueur. */
    static final long COUP_MS = 450;
    static final String OBJET = "lemur_objet";
    static final int CASE_BONUS = 4;
    /** Un bonus reste ce temps sur le plateau (ticks). */
    static final int BONUS_TICKS = 200;
    /** Le sablier : les murs ralentissent d'autant. */
    static final double SABLIER = ReglagesLeMur.SABLIER_PIRE;
    /** Le mur glisse chez les joueurs par morceaux de ce nombre de ticks (toujours d'accord avec le serveur). */
    static final int SEGMENT = 20;
    /** Un joueur hors de la zone autour du plateau (sur le décor) est tombé au bout de ce temps (ticks) au plus. */
    static final int HORS_ZONE_MAX = 30;
    /** Le super saut : un bond d’environ 8 blocs, au-dessus d’un mur (6 blocs) le temps qu’il passe. */
    static final double SUPER_SAUT = 1.2;

    enum Phase {
        /** Les vagues de murs. */
        VAGUES,
        /** La manche est finie, la suivante se prépare. */
        ENTRE,
        /** Compte à rebours de la manche suivante (joueurs immobiles). */
        DEPART,
        /** La partie est jouée. */
        FINIE
    }

    enum Bonus {
        SAUT("Super saut", Material.RABBIT_FOOT, "<aqua>"),
        SABLIER("Sablier", Material.CLOCK, "<gold>");

        final String nom;
        final Material objet;
        final String couleur;

        Bonus(String nom, Material objet, String couleur) {
            this.nom = nom;
            this.objet = objet;
            this.couleur = couleur;
        }
    }

    /** Un mur sur le terrain : son dessin, où il en est, ses blocs d'affichage. */
    private final class Mur {
        final int numero;
        final int vague;
        final Sens sens;
        final Paroi paroi;
        double vitesse; // blocs par tick
        double milieu;
        final double arrivee;
        final List<BlockDisplay> blocs = new ArrayList<>();
        /** Le nom des formes, écrit en haut du mur (il avance avec lui). */
        @Nullable TextDisplay enseigne;
        /** Ceux à qui on a déjà dit « Saute ! » pour ce mur. */
        final Set<UUID> sautSignale = new HashSet<>();
        /** Le tick où il part (avant : il attend dans sa porte). */
        long part;
        /** Le tick où finit le morceau d'animation en cours (on envoie alors le suivant). */
        long finSegment;
        boolean roule;
        boolean loinPasse;
        /** À l'entraînement : on a déjà dit si la forme est passée. */
        boolean juge;
        boolean fini;
        final Set<UUID> devant = new HashSet<>();
        final Set<UUID> passes = new HashSet<>();
        final Set<UUID> touches = new HashSet<>();

        Mur(int numero, int vague, Sens sens, Paroi paroi, double vitesseBlocsParSeconde) {
            this.numero = numero;
            this.vague = vague;
            this.sens = sens;
            this.paroi = paroi;
            this.vitesse = vitesseBlocsParSeconde / 20.0;
            this.milieu = sens.depart(arene.h(), Plateau.APPROCHE);
            this.arrivee = sens.arrivee(arene.h(), Plateau.APRES);
        }

        double reste() {
            return Math.max(0, (arrivee - milieu) * sens.signe());
        }

        /** Vitesse en blocs par seconde. */
        double vitesseSec() {
            return vitesse * 20;
        }
    }

    private final ReglagesLeMur reglages;
    private final Arene arene;
    private final SplittableRandom rng;
    private Phase phase = Phase.VAGUES;
    private long phaseJusqua;
    private int manche = 1;
    private int manchesJouees;
    private long dernierCompte = -1;
    private long dernierAffichage;
    private Classement.@Nullable Resultat resultat;
    private @Nullable BukkitTask tache;
    private boolean compte;
    private boolean objetsRetires;

    /** Ticks depuis le départ. */
    private long ticks;
    /** La dernière vague lancée dans cette manche. */
    private int vague;
    private int numeroMur;
    /** La vague suivante part à ce tick (-1 : pas encore prévue). */
    private long prochaine = -1;
    /** Les murs de cette vague qui attendent de sortir de leur porte (tick de sortie). */
    private final Map<Mur, Long> enAttente = new HashMap<>();
    private final List<Mur> murs = new ArrayList<>();
    private @Nullable Sens dernierSens;
    private boolean vaguesFinies;
    /** Les places peintes au sol (aperçu) et le mur à qui elles appartiennent. */
    private final List<int[]> apercu = new ArrayList<>();
    private @Nullable Mur apercuDe;

    /** Qui a poussé qui en dernier (pour compter les éliminations par poussée). */
    private final Map<UUID, Poussee> pousses = new HashMap<>();
    private final Map<UUID, Long> dernierCoup = new HashMap<>();
    private final Map<UUID, Integer> mursPasses = new HashMap<>();
    private final Map<UUID, Integer> mursManche = new HashMap<>();
    private final Map<UUID, Integer> poussees = new HashMap<>();
    private final Map<UUID, Integer> bonusPris = new HashMap<>();
    /** Depuis combien de ticks chaque joueur est hors de la zone autour du plateau. */
    private final Map<UUID, Integer> horsZone = new HashMap<>();
    /** Les chutes de la manche : tick, numéro du mur qui l'a poussé (0 : aucun), vague. */
    private final Map<UUID, long[]> chutes = new HashMap<>();
    /** Depuis quand on attend que le mur ait fini de pousser pour juger la manche (-1 : on n'attend pas). */
    private long suspensDepuis = -1;
    /** Au plus, on attend ça (ticks) : un joueur poussé est tombé bien avant. */
    static final int SUSPENS_MAX = 100;
    /** Le dernier mur qui a poussé chaque joueur (numéro, tick) : celui qui le fait tomber. */
    private final Map<UUID, long[]> poussePar = new HashMap<>();
    /** Ticks passés pendant le compte à rebours du départ (la barre « Départ dans N s »). */
    private long ticksAttente;
    /** La plus grande vitesse de mur de la partie (blocs par seconde). */
    private double vitesseAtteinte;
    /** Ce qu'on écrit juste après le verdict du cadre (l'ordre des chutes, les records). */
    private @Nullable List<String> recapAAnnoncer;
    /** Les chutes de la dernière manche jouée (pour le récapitulatif). */
    private List<Chutes.Chute> derniereManche = List.of();

    // ── entraînement ──
    /** La forme à passer (son rang dans le catalogue). */
    private int formeSolo;
    /** Essais ratés de cette forme. */
    private int essaisForme;
    /** Formes passées. */
    private int formesPassees;
    /** Le joueur est tombé pendant le mur en cours. */
    private boolean rateCeMur;

    private record Poussee(UUID qui, long quand) {
    }

    private @Nullable Bonus bonusSol;
    private @Nullable ItemDisplay bonusObjet;
    private @Nullable Location bonusOu;
    private long bonusJusqua;
    private int dernierBonus;

    private @Nullable String flash;
    private long flashJusqua;

    private final List<Mannequin> figurants = new ArrayList<>();
    private final Map<String, BlockData> etats = new HashMap<>();
    private final BossBar barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();

    PartieLeMur(Partie partie, ReglagesLeMur reglages, Arene arene) {
        super(partie);
        this.reglages = reglages;
        this.arene = arene;
        this.rng = new SplittableRandom(partie.graine() ^ 0x4C454D55L);
    }

    /**
     * L'état de la partie pour le banc de test (voir {@link PorteLeMur}) : « phase=VAGUES h=5 vague=3 total=20
     * murs=4:nord:-12.34:0.125:roule ; … » et, pour ce joueur, l'écart à chaque mur (positif : devant lui).
     */
    String etatBanc(@Nullable Player p) {
        StringBuilder sb = new StringBuilder("phase=" + phase + " h=" + arene.h() + " vague=" + vague + " total="
                + totalVagues() + " manche=" + manche + " murs=");
        for (Mur m : murs) {
            sb.append(m.numero).append(':').append(m.sens.name().toLowerCase(Locale.ROOT)).append(':')
                    .append(String.format(Locale.ROOT, "%.3f", m.milieu)).append(':')
                    .append(String.format(Locale.ROOT, "%.4f", m.vitesse)).append(':')
                    .append(m.roule ? "roule" : "attend");
            sb.append(':');
            if (p != null) {
                Location l = p.getLocation();
                sb.append(String.format(Locale.ROOT, "%.3f", (m.sens.le(l.getX(), l.getZ()) - m.milieu)
                        * m.sens.signe()));
            }
            // les places (coordonnée de bloc/posture) et les colonnes du plateau toutes pleines
            sb.append(':');
            List<String> pl = new ArrayList<>();
            for (Paroi.Place place : m.paroi.places()) {
                pl.add(m.sens.bloc(place.colonne(), arene.h()) + "/" + place.posture().name().toLowerCase(Locale.ROOT));
            }
            sb.append(String.join(",", pl)).append(':');
            List<String> pleins = new ArrayList<>();
            for (int c = 1; c < m.paroi.largeur() - 1; c++) {
                boolean plein = true;
                for (int r = 0; r < Forme.RANGS; r++) {
                    plein &= m.paroi.cellule(c, r) == Cellule.PLEIN;
                }
                if (plein) {
                    pleins.add(String.valueOf(m.sens.bloc(c, arene.h())));
                }
            }
            sb.append(String.join(",", pleins)).append(';');
        }
        if (p != null) {
            sb.append(" passes=").append(mursPasses.getOrDefault(p.getUniqueId(), 0));
        }
        Location b = bonusOu;
        sb.append(" bonus=").append(b == null || bonusSol == null ? "-" : bonusSol.name().toLowerCase(Locale.ROOT)
                + "@" + String.format(Locale.ROOT, "%.2f,%.2f,%.2f", b.getX(), b.getY(), b.getZ()));
        return sb.toString();
    }

    /** Seul au départ : un entraînement (les formes une à une, dans l'ordre). */
    private @Nullable Boolean soloAuDepart;

    private boolean solo() {
        return soloAuDepart != null ? soloAuDepart : partie.presents() <= 1;
    }

    /** Vagues de cette manche (seul : une par forme). */
    private int totalVagues() {
        return solo() ? Forme.CATALOGUE.size() : reglages.vagues();
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation et départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.plan().generateur() instanceof GenerateurMaquette g && !g.invalides().isEmpty()) {
            partie.cadre().plugin().getLogger().warning("[minijeux] Le Mur : " + TextUtil.count(g.invalides().size(),
                    "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : " + String.join(", ",
                    g.invalides()));
        }
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(arene.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            try {
                w.setViewDistance(8);
            } catch (RuntimeException e) {
                // réglage refusé : on garde celui de l'arène
            }
        }
        poserFigurants(w);
        tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
    }

    /** Le public, le présentateur, les caméramans, les dockers : des mannequins immobiles qui réagissent. */
    private void poserFigurants(World w) {
        int n = 0;
        for (Arene.Figurant f : arene.figurants()) {
            int i = n++;
            try {
                Location at = new Location(w, f.x(), f.y(), f.z(), f.lacet(), 0f);
                Mannequin m = w.spawn(at, Mannequin.class, x -> {
                    x.setImmovable(true);
                    x.setInvulnerable(true);
                    x.setSilent(true);
                    x.setPersistent(false);
                    x.setCollidable(false);
                    x.setAI(false);
                    x.setGravity(false);
                    x.setDescription(switch (f.role()) {
                        case "presentateur" -> Msg.mm("<light_purple>Présentateur");
                        default -> null;
                    });
                    x.customName(null);
                    x.setCustomNameVisible(false);
                    PlayerProfile pr = Bukkit.createProfile(UUID.nameUUIDFromBytes(("leqg-mur-" + i).getBytes()),
                            "Public" + i);
                    x.setProfile(ResolvableProfile.resolvableProfile(pr));
                    if (f.y() - Math.floor(f.y()) >= 0.4) {
                        x.setPose(Pose.SITTING, true);
                    }
                });
                figurants.add(m);
            } catch (Throwable t) {
                partie.cadre().plugin().getLogger().log(Level.FINE, "Le Mur : figurant", t);
            }
        }
    }

    /** Le public applaudit (bras qui bougent) : quelqu'un tombe, un mur est passé… */
    private void applaudir(int combien) {
        for (Mannequin m : figurants) {
            if (m.isValid() && rng.nextInt(100) < combien) {
                m.swingMainHand();
            }
        }
    }

    @Override
    public void demarrer() {
        soloAuDepart = partie.presents() <= 1;
        commencerManche();
        if (tache == null) {
            tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
        }
        String carte = "Carte : <aqua>" + arene.carte().nom() + "</aqua>. ";
        // deux lignes au plus : les conseils (couleurs, pousser) arrivent en sous-titre, au bon moment
        annoncer(solo()
                ? "<gold>Le Mur</gold> <gray>: entraînement. " + carte + "Passe les " + Forme.CATALOGUE.size()
                + " formes une à une : glisse-toi dans le trou, dans la bonne position."
                : "<gold>Le Mur</gold> <gray>: " + (reglages.manches() > 1 ? mancheTexte() + ". " : "") + carte
                + "Glisse-toi dans un trou, dans la bonne position, ou le mur te pousse dans le vide !");
    }

    private void commencerManche() {
        phase = Phase.VAGUES;
        vague = 0;
        vaguesFinies = false;
        prochaine = ticks + PREMIER_MUR;
        dernierSens = null;
        mursManche.clear();
        chutes.clear();
        poussePar.clear();
        horsZone.clear();
        suspensDepuis = -1;
        flash = null;
        dernierBonus = 0;
        rateCeMur = false;
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick : les murs, les chutes
    // ════════════════════════════════════════════════════════════

    private void chaqueTick() {
        if (partie.nettoyee()) {
            return;
        }
        if (partie.etat() == Cycle.Etat.ATTENTE) {
            if (ticksAttente++ % 10 == 0) {
                afficherAttente();
            }
            return;
        }
        if (partie.etat() != Cycle.Etat.EN_COURS) {
            if (partie.etat() == Cycle.Etat.FIN && !objetsRetires) {
                objetsRetires = true;
                retirerLesObjets();
                effacerLesMurs();
                // juste après le verdict du cadre : comment la partie s'est jouée, et les gagnants sur le plateau
                annoncerRecap();
                feterLesGagnants();
            }
            // pendant les résultats aussi : la barre et l'heure du jeu ne suivent pas qui repart en survie
            seulementDansLArene();
            return;
        }
        ticks++;
        try {
            if (phase != Phase.VAGUES || partie.enEntracte()) {
                return;
            }
            // la vague suivante
            if (prochaine >= 0 && ticks >= prochaine && Vagues.lancerLaSuivante(partie.vivants(), solo())) {
                prochaine = -1;
                if (solo() ? formeSolo >= Forme.CATALOGUE.size() : vague >= totalVagues()) {
                    vaguesFinies = true;
                } else {
                    lancerVague();
                }
            }
            for (Map.Entry<Mur, Long> e : new ArrayList<>(enAttente.entrySet())) {
                if (ticks >= e.getValue()) {
                    enAttente.remove(e.getKey());
                    apparaitre(e.getKey());
                }
            }
            for (Mur m : murs) {
                avancer(m);
            }
            murs.removeIf(m -> m.fini);
            if (prochaine < 0 && !vaguesFinies && vague > 0 && enAttente.isEmpty()
                    && murs.stream().allMatch(m -> m.loinPasse)) {
                prochaine = ticks + PAUSE;
            }
            if (vaguesFinies && murs.isEmpty()) {
                return; // la manche finit au prochain tick du cadre (tick(now))
            }
            bonusAuSol();
            // les chutes
            List<Player> tombes = new ArrayList<>();
            for (Participant part : partie.participants()) {
                if (!part.enVie()) {
                    continue;
                }
                Player p = Bukkit.getPlayer(part.id());
                if (p == null || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
                Location l = p.getLocation();
                if (l.getY() < arene.yChute()) {
                    tombes.add(p);
                } else if (Plateau.horsDeLaZone(arene.h(), l.getX(), l.getZ())) {
                    // sur le décor (un super saut, quelques pas en l'air) : là, plus aucun mur ne le toucherait
                    int n = horsZone.merge(part.id(), 1, Integer::sum);
                    if (p.isOnGround() || n >= HORS_ZONE_MAX) {
                        tombes.add(p);
                    }
                } else {
                    horsZone.remove(part.id());
                }
            }
            for (Player p : tombes) {
                tomber(p);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "Le Mur : erreur pendant la vague", t);
        }
    }

    /** Un joueur est tombé du plateau : éliminé (avec celui qui l'a poussé, s'il y en a un). */
    private void tomber(Player p) {
        horsZone.remove(p.getUniqueId());
        if (solo()) {
            reprendre(p);
            return;
        }
        Player killer = null;
        Poussee po = pousses.remove(p.getUniqueId());
        if (po != null && System.currentTimeMillis() - po.quand() <= POUSSEE_MS && !solo()) {
            Player k = Bukkit.getPlayer(po.qui());
            Participant kp = partie.participant(po.qui());
            if (k != null && kp != null && kp.statut() != Participant.Statut.PARTI) {
                killer = k;
                poussees.merge(po.qui(), 1, Integer::sum);
            }
        }
        World w = p.getWorld();
        w.playSound(p.getLocation(), arene.carte() == CarteLeMur.TEMPLE ? Sound.ENTITY_PHANTOM_FLAP
                : Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 0.8f, 1f);
        // le mur qui l'a fait tomber (s'il vient d'en être poussé) : ceux d'un même mur tombent ensemble
        long[] pp = poussePar.remove(p.getUniqueId());
        int mur = killer == null && pp != null && ticks - pp[1] <= SUSPENS_MAX ? (int) pp[0] : 0;
        long quand = ticks;
        int vagueChute = vague;
        partie.eliminer(p, arene.carte().chute(), killer);
        Participant part = partie.participant(p.getUniqueId());
        if (part != null && !part.enVie()) {
            chutes.put(p.getUniqueId(), new long[]{quand, mur, vagueChute});
        }
        applaudir(70);
    }

    /**
     * À l'entraînement, une chute ne finit rien : on revient sur le plateau (derrière le mur s'il passe au milieu, sinon
     * au centre) et la forme compte comme ratée ; on la refait au mur suivant.
     */
    private void reprendre(Player p) {
        if (murs.stream().anyMatch(x -> !x.juge && !x.fini)) {
            rateCeMur = true;
        }
        int h = arene.h();
        Mur m = murDevant();
        Sens sens = m != null ? m.sens : Sens.NORD;
        double le = 0.5;
        if (m != null && m.roule && Math.abs(m.milieu - 0.5) < 3) {
            le = m.milieu - 2.5 * m.sens.signe();
        }
        le = Math.max(-h + 0.5, Math.min(h + 0.5, le));
        Location at = new Location(p.getWorld(), sens.selonX() ? le : 0.5, arene.dessus(), sens.selonX() ? 0.5 : le,
                sens.lacetFace(), 0f);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        p.teleport(at);
        p.setFallDistance(0);
        p.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
        partie.cadre().msg().title(p, "<red>Raté !", "<gray>Tu reviens sur le plateau", 0, 25, 8);
    }

    /** À l'entraînement, le mur a passé le plateau : la forme est-elle passée ? Sinon, on la refait (3 essais). */
    private void jugerEntrainement(Mur m) {
        m.juge = true;
        Participant seul = partie.participants().stream()
                .filter(x -> x.statut() != Participant.Statut.PARTI).findFirst().orElse(null);
        if (seul == null) {
            return;
        }
        UUID id = seul.id();
        boolean ok = m.passes.contains(id) && !m.touches.contains(id) && !rateCeMur;
        rateCeMur = false;
        String nom = m.paroi.trous().getFirst().forme().nom();
        Player p = Bukkit.getPlayer(id);
        if (ok) {
            formesPassees++;
            formeSolo++;
            essaisForme = 0;
            flash("<green>Réussi !</green> <gray>" + majuscule(nom) + " : passé"
                    + (m.paroi.trous().getFirst().forme().feminin() ? "e" : "") + ".", 2_000);
            if (p != null) {
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
            }
            return;
        }
        essaisForme++;
        if (essaisForme >= ReglagesLeMur.ESSAIS_ENTRAINEMENT) {
            formeSolo++;
            essaisForme = 0;
            flash("<gray>Pas grave : on passe à la forme suivante.", 2_500);
        } else {
            flash("<yellow>Raté :</yellow> <gray>on refait " + nom + " (essai " + (essaisForme + 1) + " sur "
                    + ReglagesLeMur.ESSAIS_ENTRAINEMENT + ").", 2_500);
        }
    }

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        if (partie.participant(p.getUniqueId()) != null && phase == Phase.VAGUES) {
            tomber(p);
            return true;
        }
        return false;
    }

    // ════════════════════════════════════════════════════════════
    //  Les vagues
    // ════════════════════════════════════════════════════════════

    private void lancerVague() {
        vague++;
        int h = arene.h();
        int largeur = arene.largeurMur();
        Sens sens = Vagues.sens(rng, vague, Sens.NORD, solo());
        int voulues = Vagues.places(vague, partie.vivants(), solo(), reglages.serreDes(), largeur - 2);
        Paroi p1 = solo() ? Paroi.seule(largeur, Forme.CATALOGUE.get(Math.min(formeSolo, Forme.CATALOGUE.size() - 1)))
                : Paroi.tirer(rng, largeur, voulues, vague);
        rateCeMur = false;
        boolean deux = Vagues.double_(rng, vague, solo());
        Paroi p2 = deux ? Paroi.tirer(rng, largeur, voulues, vague) : null;
        double v = Vagues.vitesse(reglages, vague, p1.aSauter() || (p2 != null && p2.aSauter()), solo());
        vitesseAtteinte = Math.max(vitesseAtteinte, v);
        Mur m1 = new Mur(++numeroMur, vague, sens, p1, v);
        apparaitre(m1);
        if (p2 != null) {
            Mur m2 = new Mur(++numeroMur, vague, sens, p2, v);
            long delai = Math.round(Vagues.ecartDouble(v) / v * 20.0);
            enAttente.put(m2, ticks + delai);
        }
        // ce qu'on dit aux joueurs
        String porte = arene.carte().porte(sens);
        boolean nouveauCote = dernierSens != null && dernierSens != sens;
        dernierSens = sens;
        String titre = solo() ? "<gold>" + majuscule(p1.trous().getFirst().forme().nom())
                : "<gold>Vague " + vague;
        String sous;
        if (nouveauCote) {
            sous = "<red>Attention : il arrive " + porte + " !";
        } else if (deux) {
            sous = "<red>Deux murs à la suite !";
        } else if (vague == 1 || (solo() && formeSolo == 0)) {
            // le premier mur : les couleurs, une fois, là où on les lit
            sous = "<green>Vert</green> <gray>debout ·</gray> <yellow>jaune</yellow> <gray>accroupi ·</gray>"
                    + " <aqua>bleu</aqua> <gray>saute";
        } else if (vague == 2 && !solo() && reglages.coups()) {
            sous = "<gray>Tu peux pousser les autres (clic gauche), sans dégâts";
        } else {
            sous = solo() ? posturesTexte(p1) : nomsTexte(p1) + " <dark_gray>·</dark_gray> " + posturesTexte(p1);
        }
        for (Player pl : partie.joueursDansLArene()) {
            partie.cadre().msg().title(pl, titre, sous, 0, 30, 8);
            pl.playSound(pl.getLocation(), nouveauCote ? Sound.BLOCK_BELL_USE : Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f,
                    nouveauCote ? 0.8f : 1.4f);
        }
        if (!solo() && vague == reglages.serreDes() && reglages.serreDes() > 1) {
            annoncer("<gold>Le Mur</gold> <gray>: à partir de maintenant, il y a <white>moins de places que de"
                    + " joueurs</white>. Pousse-toi, ou pousse les autres !");
        }
        if (reglages.bonus() && !solo() && vague >= 3 && vague - dernierBonus >= 4 && rng.nextInt(100) < 60) {
            poserBonus();
        }
    }

    private static String majuscule(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    /** « Le cœur · L'étoile », chaque nom à la couleur de sa posture. */
    private static String nomsTexte(Paroi p) {
        List<String> l = new ArrayList<>();
        List<String> vus = new ArrayList<>();
        for (Paroi.Trou t : p.trous()) {
            String n = majuscule(t.forme().nom());
            if (!vus.contains(n)) {
                vus.add(n);
                Posture po = t.forme().postures().isEmpty() ? Posture.DEBOUT : t.forme().postures().getFirst();
                l.add(po.couleur() + n);
            }
        }
        return String.join(" <dark_gray>·</dark_gray> ", l);
    }

    /** « Debout · Accroupi », en couleur. */
    private static String posturesTexte(Paroi p) {
        List<String> l = new ArrayList<>();
        for (Posture po : p.postures()) {
            l.add(po.couleur() + majuscule(po.nom()));
        }
        return String.join(" <dark_gray>·</dark_gray> ", l);
    }

    /**
     * Le mur sort de sa porte : ses blocs apparaissent, il attend un instant, puis part. Le mur a un motif (des bandes
     * en biais), le tour de chaque trou est peint de la couleur de sa posture, les demi-cases aussi (jaune : on passe
     * dessous accroupi ; bleu : on saute par-dessus), et le nom des formes est écrit en haut.
     */
    private void apparaitre(Mur m) {
        World w = partie.world();
        int h = arene.h();
        BlockData plein = donnees(arene.carte().mur(m.vague));
        BlockData motif = donnees(arene.carte().motif(m.vague));
        BlockData cadre = donnees(arene.carte().bord());
        double coin = m.milieu - 0.5;
        for (int i = 0; i < m.paroi.largeur(); i++) {
            int t = m.sens.bloc(i, h);
            for (int r = 0; r < Forme.RANGS; r++) {
                Cellule c = m.paroi.cellule(i, r);
                if (c.vide()) {
                    continue;
                }
                BlockData d;
                float dy = 0f;
                float sy = 1f;
                if (c == Cellule.BAS) {
                    d = donnees(Posture.SAUT.sol());
                    sy = 0.5f;
                } else if (c == Cellule.HAUT) {
                    d = donnees(Posture.ACCROUPI.sol());
                    dy = 0.5f;
                    sy = 0.5f;
                } else if (m.paroi.cadre(i, r)) {
                    d = cadre;
                } else {
                    Posture tour = m.paroi.lisere(i, r);
                    d = tour != null ? donnees(tour.sol()) : Math.floorMod(i - r, 6) < 2 ? motif : plein;
                }
                double x = m.sens.selonX() ? coin : t;
                double z = m.sens.selonX() ? t : coin;
                Location at = new Location(w, x, arene.dessus() + r, z);
                BlockData dd = d;
                float fdy = dy;
                float fsy = sy;
                try {
                    m.blocs.add(w.spawn(at, BlockDisplay.class, e -> {
                        e.setBlock(dd);
                        e.setPersistent(false);
                        e.setBrightness(new Display.Brightness(15, 15));
                        e.setViewRange(2f);
                        e.setTransformation(new Transformation(new Vector3f(0f, fdy, 0f), new Quaternionf(),
                                new Vector3f(1f, fsy, 1f), new Quaternionf()));
                    }));
                } catch (Throwable ex) {
                    partie.cadre().plugin().getLogger().log(Level.FINE, "Le Mur : bloc du mur", ex);
                }
            }
        }
        poserEnseigne(m);
        m.part = ticks + Math.max(12, APPARITION - m.vague / 2);
        murs.add(m);
        Location centre = centre(m);
        w.playSound(centre, Sound.BLOCK_PISTON_EXTEND, 1.2f, 0.6f);
        w.playSound(centre, Sound.ENTITY_IRON_GOLEM_REPAIR, 0.8f, 0.7f);
        w.spawnParticle(Particle.CLOUD, centre, 40, h * 0.6, 1.5, 0.3, 0.02);
        if (apercuDe == null) {
            peindre(m);
        }
        // pour le banc de test et l'admin : les places, en coordonnées du monde
        StringBuilder places = new StringBuilder();
        for (Paroi.Place pl : m.paroi.places()) {
            if (!places.isEmpty()) {
                places.append(", ");
            }
            places.append(m.sens.selonX() ? "z=" : "x=").append(m.sens.bloc(pl.colonne(), h)).append(' ')
                    .append(pl.posture().name().toLowerCase(Locale.ROOT));
        }
        partie.cadre().plugin().getLogger().info("[minijeux] Le Mur " + partie.id() + " : mur " + m.numero + " (vague "
                + m.vague + ", " + m.sens.name().toLowerCase(Locale.ROOT) + ", " + String.format(Locale.ROOT, "%.2f",
                m.vitesseSec()) + " blocs/s, " + m.paroi.noms() + ") : places " + places + ".");
    }

    private Location centre(Mur m) {
        double x = m.sens.selonX() ? m.milieu : 0.5;
        double z = m.sens.selonX() ? 0.5 : m.milieu;
        return new Location(partie.world(), x, arene.dessus() + 3, z);
    }

    /**
     * Lance le morceau suivant de l'animation des blocs (au plus {@link #SEGMENT} ticks), depuis là où le mur en est (au
     * départ, à la fin du morceau d'avant, ou après le sablier). Par morceaux, et pas d'un seul coup jusqu'à l'arrivée :
     * si le serveur rame, le mur qu'on voit n'a jamais plus d'un morceau d'avance sur celui qui pousse (sinon on verrait
     * le mur passer, puis on serait poussé par un mur invisible) ; et qui arrive en cours de vague (un spectateur) le voit
     * là où il est vraiment.
     */
    private void animer(Mur m) {
        int duree = Vagues.segment(m.reste(), m.vitesse, SEGMENT);
        double depart = m.sens.depart(arene.h(), Plateau.APPROCHE);
        double cible = m.milieu + m.sens.signe() * Math.min(m.reste(), m.vitesse * duree);
        double total = Math.abs(cible - depart);
        m.finSegment = ticks + duree;
        for (BlockDisplay d : m.blocs) {
            if (d.isValid()) {
                Transformation avant = d.getTransformation();
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(duree);
                d.setTransformation(new Transformation(new Vector3f((float) (m.sens.mx() * total),
                        avant.getTranslation().y(), (float) (m.sens.mz() * total)), new Quaternionf(),
                        avant.getScale(), new Quaternionf()));
            }
        }
        TextDisplay e = m.enseigne;
        if (e != null && e.isValid()) {
            e.setInterpolationDelay(0);
            e.setInterpolationDuration(duree);
            e.setTransformation(transformationEnseigne(total, m.sens));
        }
    }

    /** L'enseigne au-dessus du mur : le nom des formes, en grand, à la couleur de leur posture, tournée vers le plateau. */
    private void poserEnseigne(Mur m) {
        if (m.paroi.trous().isEmpty()) {
            return;
        }
        World w = partie.world();
        // juste devant la face du mur (devant le linteau de la porte, où le mur attend avant de partir)
        double devant = m.milieu + 0.6 * m.sens.signe();
        double x = m.sens.selonX() ? devant : 0.5;
        double z = m.sens.selonX() ? 0.5 : devant;
        Location at = new Location(w, x, arene.dessus() + Forme.RANGS + 0.1, z, 0f, 0f);
        String texte = nomsTexte(m.paroi).toUpperCase(Locale.FRENCH)
                .replace("<GREEN>", "<green>").replace("<YELLOW>", "<yellow>").replace("<AQUA>", "<aqua>")
                .replace("<DARK_GRAY>", "<dark_gray>").replace("</DARK_GRAY>", "</dark_gray>");
        try {
            m.enseigne = w.spawn(at, TextDisplay.class, e -> {
                e.text(Msg.mm("<bold>" + texte));
                e.setPersistent(false);
                e.setBillboard(Display.Billboard.FIXED);
                e.setBrightness(new Display.Brightness(15, 15));
                e.setShadowed(true);
                e.setLineWidth(2000);
                e.setBackgroundColor(org.bukkit.Color.fromARGB(110, 0, 0, 0));
                e.setViewRange(2f);
                e.setTransformation(transformationEnseigne(0, m.sens));
            });
        } catch (Throwable ex) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Le Mur : enseigne", ex);
        }
    }

    /** L'enseigne, glissée de {@code d} blocs, tournée vers ceux qui voient le mur arriver. */
    private static Transformation transformationEnseigne(double d, Sens s) {
        float angle = switch (s) {
            case NORD -> 0f;
            case SUD -> (float) Math.PI;
            case EST -> (float) (-Math.PI / 2);
            case OUEST -> (float) (Math.PI / 2);
        };
        return new Transformation(new Vector3f((float) (s.mx() * d), 0f, (float) (s.mz() * d)),
                new Quaternionf().rotateY(angle), new Vector3f(2.5f, 2.5f, 2.5f), new Quaternionf());
    }

    /** Un tick d'un mur : il part, avance, touche, pousse ; il disparaît au bout. */
    private void avancer(Mur m) {
        World w = partie.world();
        if (!m.roule) {
            if (ticks >= m.part) {
                m.roule = true;
                animer(m);
                w.playSound(centre(m), Sound.BLOCK_PISTON_CONTRACT, 1.2f, 0.5f);
            } else {
                if ((m.part - ticks) % 6 == 0) {
                    w.playSound(centre(m), Sound.ENTITY_RAVAGER_STEP, 0.9f, 0.6f);
                }
                return;
            }
        }
        m.milieu += m.vitesse * m.sens.signe();
        if (ticks >= m.finSegment && m.reste() > 1e-6) {
            animer(m);
        }
        if (ticks % 10 == 0) {
            Location c = centre(m);
            w.playSound(c, Sound.ENTITY_RAVAGER_STEP, 1.0f, 0.55f);
            w.playSound(c, Sound.BLOCK_GRINDSTONE_USE, 0.35f, 0.5f);
        }
        int h = arene.h();
        double[] bords = {m.sens.bordLoin(h)};
        if (!m.loinPasse && (m.milieu - bords[0]) * m.sens.signe() >= 0) {
            m.loinPasse = true;
            if (apercuDe == m) {
                effacerApercu();
                for (Mur autre : murs) {
                    if (autre != m && !autre.loinPasse && !autre.fini) {
                        peindre(autre);
                        break;
                    }
                }
            }
        }
        if (m.loinPasse && !m.juge && solo()) {
            jugerEntrainement(m);
        }
        toucher(m);
        if (m.reste() <= 1e-6) {
            m.fini = true;
            effacer(m);
        }
    }

    /** Qui le mur touche-t-il ? Ceux-là sont poussés devant lui ; ceux qu'il vient de dépasser l'ont passé. */
    private void toucher(Mur m) {
        int h = arene.h();
        for (Participant part : partie.participants()) {
            if (!part.enVie()) {
                continue;
            }
            Player p = Bukkit.getPlayer(part.id());
            if (p == null || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location l = p.getLocation();
            double ecart = (m.sens.le(l.getX(), l.getZ()) - m.milieu) * m.sens.signe();
            double u = m.sens.colonne(l.getX(), l.getZ(), h);
            double pieds = l.getY() - arene.dessus();
            if (ecart > 0) {
                m.devant.add(part.id());
            }
            double hauteur = p.getBoundingBox().getHeight();
            signalerSaut(m, p, u, ecart);
            boolean enLAir = !p.isOnGround() && pieds > 0.05;
            if (Collision.touche(m.paroi, u, pieds, hauteur, ecart, enLAir)) {
                pousser(m, p);
                continue;
            }
            if (Collision.resteDansLeMur(m.touches.contains(part.id()), m.paroi, u, pieds, hauteur, ecart)) {
                // déjà poussé, mais son jeu n'a pas suivi (réseau lent) : le mur ne le traverse pas, il le reprend
                // juste devant lui (là où il n'y a que de l'air : le couloir du mur est vide) et le pousse encore
                double avance = (0.4 - ecart) * m.sens.signe();
                Location devant = l.clone().add(m.sens.selonX() ? avance : 0, 0, m.sens.selonX() ? 0 : avance);
                p.teleport(devant);
                pousser(m, p);
                continue;
            }
            if (ecart <= Collision.DERRIERE && m.devant.contains(part.id()) && m.passes.add(part.id())
                    && l.getY() >= arene.yChute() && !m.touches.contains(part.id())) {
                mursPasses.merge(part.id(), 1, Integer::sum);
                mursManche.merge(part.id(), 1, Integer::sum);
                p.playSound(l, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.4f);
            }
        }
    }

    /**
     * Devant une demi-dalle du bas (à sauter) : « SAUTE ! » en sous-titre et un son, une fois par mur, un peu avant le
     * bon moment (le temps de réagir). Pas de signal pour qui arrive trop tard : il le prendrait au mauvais moment.
     */
    private void signalerSaut(Mur m, Player p, double u, double ecart) {
        if (!m.roule || m.paroi.cellule((int) Math.floor(u), 0) != Cellule.BAS) {
            return;
        }
        if (ecart > Collision.ecartDuSignal(m.vitesse) || ecart < Collision.ecartDuSaut(m.vitesse)
                || !m.sautSignale.add(p.getUniqueId())) {
            return;
        }
        partie.cadre().msg().title(p, "", "<aqua><bold>SAUTE !", 0, 10, 4);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
    }

    /** Le mur pousse ce joueur devant lui, vers le vide (jamais à travers un bloc : le mur n'en a pas). */
    private void pousser(Mur m, Player p) {
        Vector v = p.getVelocity();
        double le = m.sens.selonX() ? v.getX() : v.getZ();
        double voulu = m.vitesse * 1.6 + 0.55 * reglages.force();
        double avance = Math.max(le * m.sens.signe(), voulu);
        double y = p.isOnGround() ? 0.3 * Math.min(1.5, reglages.force()) : Math.max(v.getY(), 0.05);
        Vector nv = new Vector(m.sens.selonX() ? avance * m.sens.signe() : v.getX() * 0.5, y,
                m.sens.selonX() ? v.getZ() * 0.5 : avance * m.sens.signe());
        p.setVelocity(nv);
        poussePar.put(p.getUniqueId(), new long[]{m.numero, ticks});
        if (m.touches.add(p.getUniqueId())) {
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 0.7f);
            p.getWorld().spawnParticle(Particle.CRIT, p.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.1);
            pousses.remove(p.getUniqueId()); // c'est le mur qui l'a eu
        }
    }

    /** Le mur a fini sa course : ses blocs disparaissent dans un nuage. */
    private void effacer(Mur m) {
        if (apercuDe == m) {
            effacerApercu();
        }
        World w = partie.world();
        Location c = centre(m);
        if (w.isChunkLoaded(c.getBlockX() >> 4, c.getBlockZ() >> 4)) {
            w.spawnParticle(Particle.POOF, c, 30, arene.h() * 0.6, 1.5, 0.3, 0.02);
        }
        for (BlockDisplay d : m.blocs) {
            if (d.isValid()) {
                d.remove();
            }
        }
        m.blocs.clear();
        if (m.enseigne != null && m.enseigne.isValid()) {
            m.enseigne.remove();
        }
        m.enseigne = null;
    }

    private void effacerLesMurs() {
        for (Mur m : murs) {
            m.fini = true;
            effacer(m);
        }
        murs.clear();
        enAttente.clear();
        effacerApercu();
        retirerBonus();
    }

    // ════════════════════════════════════════════════════════════
    //  L'aperçu au sol
    // ════════════════════════════════════════════════════════════

    /** Peint au sol les places du mur (vert debout, jaune accroupi, bleu en sautant), en pointillés sur la longueur. */
    private void peindre(Mur m) {
        if (!reglages.apercu()) {
            return;
        }
        effacerApercu();
        apercuDe = m;
        int h = arene.h();
        World w = partie.world();
        for (Paroi.Place pl : m.paroi.places()) {
            int t = m.sens.bloc(pl.colonne(), h);
            if (Math.abs(t) > h) {
                continue;
            }
            BlockData d = donnees(pl.posture().sol());
            for (int a = -h; a <= h; a++) {
                if (Math.floorMod(a, 2) != 0) {
                    continue; // un bloc sur deux : on voit la place sans que tout le plateau change de couleur
                }
                int x = m.sens.selonX() ? a : t;
                int z = m.sens.selonX() ? t : a;
                w.getBlockAt(x, Plateau.SOL, z).setBlockData(d, false);
                apercu.add(new int[]{x, z});
            }
        }
    }

    private void effacerApercu() {
        apercuDe = null;
        if (apercu.isEmpty()) {
            return;
        }
        World w = partie.world();
        for (int[] c : apercu) {
            String s = arene.maquette().etat(c[0], Plateau.SOL, c[1]);
            if (s != null) {
                w.getBlockAt(c[0], Plateau.SOL, c[1]).setBlockData(donnees(s), false);
            }
        }
        apercu.clear();
    }

    private BlockData donnees(String etat) {
        return etats.computeIfAbsent(etat, k -> {
            try {
                return Bukkit.createBlockData(k.contains(":") ? k : "minecraft:" + k);
            } catch (IllegalArgumentException e) {
                return Bukkit.createBlockData(fr.leqg.minijeux.monde.maquette.Maquette.id(k));
            }
        });
    }

    // ════════════════════════════════════════════════════════════
    //  Les bonus
    // ════════════════════════════════════════════════════════════

    private void poserBonus() {
        retirerBonus();
        dernierBonus = vague;
        int h = arene.h();
        Bonus b = rng.nextBoolean() ? Bonus.SAUT : Bonus.SABLIER;
        int x = rng.nextInt(-h + 1, h);
        int z = rng.nextInt(-h + 1, h);
        World w = partie.world();
        Location at = new Location(w, x + 0.5, arene.dessus() + 0.6, z + 0.5);
        try {
            bonusObjet = w.spawn(at, ItemDisplay.class, d -> {
                d.setItemStack(ItemStack.of(b.objet));
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.VERTICAL);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                        new Vector3f(0.8f, 0.8f, 0.8f), new Quaternionf()));
            });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Le Mur : bonus", t);
            return;
        }
        bonusSol = b;
        bonusOu = at;
        bonusJusqua = ticks + BONUS_TICKS;
        w.playSound(at, Sound.ENTITY_ITEM_PICKUP, 1f, 0.6f);
        flash("<gray>Un bonus est apparu : " + b.couleur + b.nom + "</gray> <gray>! Marche dessus.", 2_500);
    }

    private void bonusAuSol() {
        if (bonusSol == null || bonusOu == null) {
            return;
        }
        if (ticks >= bonusJusqua) {
            retirerBonus();
            return;
        }
        if (ticks % 8 == 0) {
            partie.world().spawnParticle(Particle.END_ROD, bonusOu.clone().add(0, 0.4, 0), 3, 0.2, 0.3, 0.2, 0.01);
        }
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p == null || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location l = p.getLocation();
            if (Math.abs(l.getX() - bonusOu.getX()) < 0.9 && Math.abs(l.getZ() - bonusOu.getZ()) < 0.9
                    && Math.abs(l.getY() - arene.dessus()) < 1.6) {
                prendre(p, bonusSol);
                retirerBonus();
                return;
            }
        }
    }

    private void prendre(Player p, Bonus b) {
        bonusPris.merge(p.getUniqueId(), 1, Integer::sum);
        String qui = Msg.mini().escapeTags(p.getName());
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.6f);
        switch (b) {
            case SAUT -> {
                p.getInventory().setItem(CASE_BONUS, superSaut());
                p.getInventory().setHeldItemSlot(CASE_BONUS);
                partie.cadre().msg().title(p, "", "<aqua>Super saut ! <gray>Clic droit pour sauter par-dessus le mur",
                        0, 40, 10);
                flash("<white>" + qui + "</white> <gray>a pris le <aqua>Super saut</aqua>.", 2_000);
            }
            case SABLIER -> {
                for (Mur m : murs) {
                    m.vitesse *= SABLIER;
                    if (m.roule && !m.fini) {
                        animer(m);
                    }
                }
                for (Mur m : enAttente.keySet()) {
                    m.vitesse *= SABLIER;
                }
                for (Player pl : partie.joueursDansLArene()) {
                    pl.playSound(pl.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.6f, 1.4f);
                }
                flash("<white>" + qui + "</white> <gray>a retourné le <gold>Sablier</gold> : les murs ralentissent !",
                        2_500);
            }
        }
    }

    private void retirerBonus() {
        if (bonusObjet != null && bonusObjet.isValid()) {
            bonusObjet.remove();
        }
        bonusObjet = null;
        bonusSol = null;
        bonusOu = null;
    }

    /** Le super saut d'un joueur en jeu : un bond assez haut pour passer par-dessus un mur. */
    private void superSauter(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        if (phase != Phase.VAGUES || part == null || !part.enVie() || !partie.dansLArene(p)
                || p.getGameMode() == GameMode.SPECTATOR || !p.isOnGround()) {
            return;
        }
        ItemStack it = p.getInventory().getItem(CASE_BONUS);
        if (!estSuperSaut(it)) {
            return;
        }
        p.getInventory().setItem(CASE_BONUS, null);
        Vector v = p.getVelocity();
        p.setVelocity(new Vector(v.getX() * 0.3, SUPER_SAUT, v.getZ() * 0.3));
        p.setFallDistance(0);
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 0.9f);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.1, 0), 16, 0.3, 0.05, 0.3, 0.03);
    }

    static ItemStack superSaut() {
        ItemStack it = ItemStack.of(Material.RABBIT_FOOT);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<aqua>Super saut"));
        it.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Msg.mm("<!i><gray>Clic droit : un bond par-dessus le mur."),
                Msg.mm("<!i><gray>Une seule fois !"))));
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, "saut"));
        Keys.markCustom(it);
        return it;
    }

    static boolean estSuperSaut(@Nullable ItemStack it) {
        if (it == null || it.getType() != Material.RABBIT_FOOT || !it.hasItemMeta()) {
            return false;
        }
        return "saut".equals(it.getItemMeta().getPersistentDataContainer().get(Keys.of(OBJET),
                PersistentDataType.STRING));
    }

    // ════════════════════════════════════════════════════════════
    //  Gestes des joueurs : se pousser, le super saut
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case EntityDamageByEntityEvent d -> {
                d.setCancelled(true);
                if (d.getEntity() instanceof Player victime) {
                    coup(p, victime);
                }
            }
            case PlayerInteractEvent i -> {
                if (estSuperSaut(i.getItem()) && (i.getAction() == Action.RIGHT_CLICK_AIR
                        || i.getAction() == Action.RIGHT_CLICK_BLOCK)) {
                    i.setCancelled(true);
                    superSauter(p);
                }
            }
            case BlockPlaceEvent pl -> pl.setCancelled(true);
            default -> {
            }
        }
    }

    /** Un joueur en pousse un autre : un recul sans dégâts, retenu quelques secondes (s'il tombe, c'est grâce à lui). */
    private void coup(Player p, Player victime) {
        if (!reglages.coups() || phase != Phase.VAGUES || partie.enEntracte()) {
            return;
        }
        Participant v = partie.participant(victime.getUniqueId());
        if (v == null || !v.enVie() || !partie.dansLArene(victime) || victime.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        long now = System.currentTimeMillis();
        Long avant = dernierCoup.get(p.getUniqueId());
        if (avant != null && now - avant < COUP_MS) {
            return;
        }
        dernierCoup.put(p.getUniqueId(), now);
        Vector dir = victime.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 1e-6) {
            dir = p.getLocation().getDirection().setY(0);
        }
        if (dir.lengthSquared() < 1e-6) {
            return;
        }
        dir.normalize().multiply(0.55 * (p.isSprinting() ? 1.25 : 1.0));
        victime.setVelocity(victime.getVelocity().multiply(0.3).add(dir.setY(0.32)));
        pousses.put(victime.getUniqueId(), new Poussee(p.getUniqueId(), now));
        victime.getWorld().playSound(victime.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.8f, 1.2f);
    }

    // ════════════════════════════════════════════════════════════
    //  Le déroulement (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        switch (phase) {
            case VAGUES -> {
                boolean finies = vaguesFinies && murs.isEmpty() && enAttente.isEmpty();
                if (finies || Manches.finie(partie.vivants(), solo(), false)) {
                    // on ne juge pas pendant qu'un mur pousse encore quelqu'un dans le vide : il va tomber, lui aussi
                    if (!finies && enSuspens()) {
                        if (suspensDepuis < 0) {
                            suspensDepuis = ticks;
                        }
                        if (ticks - suspensDepuis < SUSPENS_MAX) {
                            break;
                        }
                    }
                    finirManche(now, finies);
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
                    partir();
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
        if (phase == Phase.VAGUES && ticks % 40 < 5) {
            for (Mannequin m : figurants) {
                if (m.isValid() && rng.nextInt(100) < 8) {
                    m.swingMainHand();
                }
            }
        }
    }

    /**
     * Un joueur encore debout est-il en train de tomber : poussé par un mur qui roule encore, ou déjà hors du plateau ?
     * Alors on attend avant de dire qui gagne.
     */
    private boolean enSuspens() {
        int h = arene.h();
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p == null || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            long[] pp = poussePar.get(part.id());
            if (pp != null && ticks - pp[1] <= SUSPENS_MAX) {
                return true;
            }
            Location l = p.getLocation();
            if (l.getX() < -h - 0.3 || l.getX() > h + 1.3 || l.getZ() < -h - 0.3 || l.getZ() > h + 1.3
                    || l.getY() < arene.dessus() - 0.5) {
                return true;
            }
        }
        return false;
    }

    /** La manche est finie : points, annonce, puis la suivante (ou la fin de la partie). */
    private void finirManche(long now, boolean toutesLesVagues) {
        partie.entracte(true);
        flash = null;
        effacerLesMurs();
        retirerLesObjets();
        for (Player pl : partie.joueursDansLArene()) {
            partie.cadre().msg().actionBar(pl, 0, "");
        }
        if (solo()) {
            resultat = Classement.Resultat.sansGagnant(phraseEntrainement());
            phase = Phase.FINIE;
            feuxDArtifice(formesPassees >= Forme.CATALOGUE.size());
            return;
        }
        // qui gagne : ceux encore debout ; sinon ceux qu'a poussés le même dernier mur (ou tombés au même tick)
        List<Chutes.Chute> liste = new ArrayList<>();
        for (Participant p : partie.participants()) {
            if (p.statut() == Participant.Statut.PARTI) {
                continue;
            }
            long[] c = chutes.get(p.id());
            liste.add(new Chutes.Chute(p.id(), p.enVie(), c == null ? -1 : c[0], c == null ? 0 : (int) c[1],
                    c == null ? 0 : (int) c[2]));
        }
        List<UUID> ids = Chutes.gagnants(liste);
        List<Participant> winners = partie.participants().stream().filter(p -> ids.contains(p.id())).toList();
        derniereManche = liste;
        winners.forEach(p -> p.ajouterScore(1));
        manchesJouees = manche;
        List<String> names = winners.stream().map(Participant::nom).toList();
        String who = Msg.mini().escapeTags(Classement.liste(names));
        String verbe = names.size() > 1 ? " gagnent" : " gagne";
        String line;
        if (names.isEmpty()) {
            line = "personne ne gagne la " + mancheTexte();
        } else if (toutesLesVagues) {
            line = "toutes les vagues sont passées : " + who + verbe + (reglages.manches() > 1 ? " la " + mancheTexte()
                    : "") + " ensemble";
            if (names.size() == 1) {
                line = "toutes les vagues sont passées : " + who + verbe + (reglages.manches() > 1 ? " la "
                        + mancheTexte() : "");
            }
        } else {
            line = who + verbe + (reglages.manches() > 1 ? " la " + mancheTexte() : "") + " à la vague " + vague;
        }
        if (reglages.manches() > 1) {
            annoncer("<gold>Le Mur</gold> <gray>: <white>" + line + "</white>. Points : " + points() + ".");
        } else {
            // une seule manche : le cadre dit qui gagne juste après ; ici, comment la partie s'est jouée
            annoncer("<gold>Le Mur</gold> <dark_gray>·</dark_gray> <gray>" + (names.isEmpty()
                    ? "personne ne tient jusqu'au bout (vague " + vague + ")"
                    : toutesLesVagues ? (vague <= 1 ? "la vague est passée" : "les " + vague + " vagues sont passées")
                    + (names.size() > 1 ? ", " + TextUtil.count(names.size(), "survivant", "survivants") : "")
                    : names.size() > 1 ? "les derniers sont tombés en même temps, à la vague " + vague
                    : "dernier debout à la vague " + vague) + ".");
        }
        List<Integer> pts = partie.participants().stream().filter(p -> p.statut() != Participant.Statut.PARTI)
                .map(Participant::score).toList();
        if (Manches.jouee(pts, manchesJouees, reglages.manches())) {
            resultat = resultatFinal();
            recapAAnnoncer = recap();
            phase = Phase.FINIE;
            feuxDArtifice(true);
            return;
        }
        String title = names.isEmpty() ? "<gold>Manche " + manche + " : personne !"
                : names.size() > 1 ? "<gold>Manche " + manche + " : égalité !" : "<gold>Manche " + manche + " : " + who
                + " !";
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, title, "<gray>Les murs reviennent…", 5, 50, 10);
            boolean won = names.contains(p.getName());
            p.playSound(p.getLocation(), won ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.2f);
        }
        phase = Phase.ENTRE;
        phaseJusqua = now + ENTRACTE_MS;
    }

    /** « entraînement fini, tu as passé 12 formes sur 17 » (le cadre l'écrit après « Le Mur : »). */
    private String phraseEntrainement() {
        return "entraînement fini, tu as passé " + formesPassees + " " + TextUtil.plural(formesPassees, "forme",
                "formes") + " sur " + Forme.CATALOGUE.size();
    }

    /**
     * Comment la partie s'est jouée, écrit juste après le verdict : l'ordre des chutes (de la dernière manche), qui a
     * passé le plus de murs, la vitesse atteinte.
     */
    private List<String> recap() {
        List<String> out = new ArrayList<>();
        List<Chutes.Chute> ordre = Chutes.ordre(derniereManche);
        if (!ordre.isEmpty()) {
            List<String> l = new ArrayList<>();
            List<Chutes.Chute> vus = new ArrayList<>();
            for (Chutes.Chute c : ordre) {
                if (partie.participant(c.id()) != null) {
                    vus.add(c);
                }
            }
            for (int i = 0; i < vus.size(); i++) {
                Chutes.Chute c = vus.get(i);
                // « 1. A, 2. B (vague 1), 3. C (vague 2) » : la vague n'est écrite qu'au dernier tombé de cette vague
                boolean dernierDeSaVague = i + 1 == vus.size() || vus.get(i + 1).vague() != c.vague();
                l.add("<white>" + (i + 1) + ". " + Msg.mini().escapeTags(partie.participant(c.id()).nom()) + "</white>"
                        + (c.vague() > 0 && dernierDeSaVague ? " (vague " + c.vague() + ")" : ""));
            }
            if (!l.isEmpty()) {
                out.add("<gray>Ordre des chutes" + (reglages.manches() > 1 ? " (dernière manche)" : "") + " : "
                        + String.join(", ", l) + ".");
            }
        }
        int best = 0;
        List<String> qui = new ArrayList<>();
        for (Participant p : partie.participants()) {
            int n = mursPasses.getOrDefault(p.id(), 0);
            if (n > best) {
                best = n;
                qui.clear();
            }
            if (n == best && n > 0) {
                qui.add(p.nom());
            }
        }
        StringBuilder sb = new StringBuilder();
        if (best > 0) {
            sb.append("<gray>Le plus de murs passés : <white>").append(Msg.mini().escapeTags(Classement.liste(qui)))
                    .append("</white> (").append(best).append(")");
        }
        if (vitesseAtteinte > 0) {
            sb.append(sb.isEmpty() ? "<gray>V" : " · v").append("itesse atteinte : <white>")
                    .append(String.format(Locale.FRANCE, "%.1f", vitesseAtteinte)).append(" blocs/s</white>");
        }
        if (!sb.isEmpty()) {
            out.add(sb + ".");
        }
        return out;
    }

    private void annoncerRecap() {
        List<String> r = recapAAnnoncer;
        recapAAnnoncer = null;
        if (r == null) {
            return;
        }
        for (String line : r) {
            annoncer(line);
        }
    }

    /** Les gagnants tombés avec le dernier mur remontent sur le plateau pour la fête. */
    private void feterLesGagnants() {
        Classement.Resultat r = resultat;
        if (r == null || solo() || r.gagnants().isEmpty()) {
            return;
        }
        int i = 0;
        for (Participant part : partie.participants()) {
            Player p = part.statut() != Participant.Statut.PARTI ? Bukkit.getPlayer(part.id()) : null;
            if (p == null || !partie.dansLArene(p) || !r.gagnants().contains(part.nom())) {
                continue;
            }
            int k = i++;
            if (p.getGameMode() == GameMode.SPECTATOR || p.getLocation().getY() < arene.dessus() - 0.5) {
                Partie.remettreAZero(p, GameMode.ADVENTURE);
                double dx = (k % 3 - 1) * 1.5;
                double dz = (k / 3) * 1.5;
                p.teleport(new Location(p.getWorld(), 0.5 + dx, arene.dessus(), 0.5 + dz, 180f, 0f));
                p.setFallDistance(0);
            }
            p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4,
                    0.3);
        }
    }

    /** La manche suivante : tout le monde sur le plateau, compte à rebours. */
    private void lancerManche(long now) {
        manche++;
        List<Player> back = partie.nouvelleManche(DEPART_MS);
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : manche " + manche + " ("
                + TextUtil.count(back.size(), "joueur", "joueurs") + ").");
        phase = Phase.DEPART;
        phaseJusqua = now + DEPART_MS;
        dernierCompte = -1;
    }

    private void partir() {
        partie.entracte(false);
        commencerManche();
        annoncer("<gold>Le Mur</gold> <gray>: <white>" + mancheTexteMaj() + "</white> : c'est reparti !");
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, "<green>C'est parti !", "<gray>" + mancheTexteMaj(), 0, 20, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        }
    }

    /** Des feux d'artifice au-dessus du plateau pour la fin (seulement s'il y a de quoi fêter). */
    private void feuxDArtifice(boolean fete) {
        if (!fete) {
            return;
        }
        World w = partie.world();
        int h = arene.h();
        for (int i = 0; i < 4; i++) {
            int dx = (i % 2 == 0 ? 1 : -1) * (h + 3);
            int dz = (i < 2 ? 1 : -1) * (h + 3);
            Location at = new Location(w, dx + 0.5, arene.dessus() + 1, dz + 0.5);
            try {
                w.spawn(at, org.bukkit.entity.Firework.class, fw -> {
                    org.bukkit.inventory.meta.FireworkMeta meta = fw.getFireworkMeta();
                    meta.addEffect(org.bukkit.FireworkEffect.builder()
                            .with(rng.nextBoolean() ? org.bukkit.FireworkEffect.Type.BALL_LARGE
                                    : org.bukkit.FireworkEffect.Type.STAR)
                            .withColor(org.bukkit.Color.fromRGB(0xffc81e), org.bukkit.Color.fromRGB(0x7fd6ff))
                            .withFade(org.bukkit.Color.WHITE).trail(true).build());
                    meta.setPower(1);
                    fw.setFireworkMeta(meta);
                    fw.setPersistent(false);
                });
            } catch (Throwable t) {
                partie.cadre().plugin().getLogger().log(Level.FINE, "Le Mur : feu d'artifice", t);
            }
        }
        applaudir(100);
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
            phase = Phase.FINIE;
            partie.entracte(true);
            effacerLesMurs();
            retirerLesObjets();
            resultat = Classement.meilleurScore(partie.participants());
            recapAAnnoncer = recap();
            if (reglages.manches() <= 1) {
                // une seule manche : le seul qui reste gagne (par forfait)
                List<String> reste = partie.participants().stream()
                        .filter(p -> p.statut() != Participant.Statut.PARTI).map(Participant::nom).toList();
                resultat = new Classement.Resultat(reste, false);
            }
            compte = true;
            return resultat;
        }
        return null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        compte = true;
        if (solo()) {
            return Classement.Resultat.sansGagnant(phraseEntrainement());
        }
        recapAAnnoncer = recap();
        if (reglages.manches() <= 1) {
            List<String> alive = partie.participants().stream().filter(Participant::enVie).map(Participant::nom)
                    .toList();
            return new Classement.Resultat(alive, alive.size() > 1);
        }
        return resultatFinal();
    }

    private Classement.Resultat resultatFinal() {
        boolean point = partie.participants().stream()
                .anyMatch(p -> p.statut() != Participant.Statut.PARTI && p.score() > 0);
        return point ? Classement.meilleurScore(partie.participants())
                : Classement.Resultat.sansGagnant("Personne n'a gagné de manche");
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        Player pl = Bukkit.getPlayer(p.id());
        pousses.remove(p.id());
        if (phase == Phase.VAGUES && !solo() && p.statut() != Participant.Statut.PARTI) {
            flash("<red>" + Msg.mini().escapeTags(p.nom()) + "</red> <gray>est tombé · <white>"
                    + Classement.enVie(partie.vivants()), 2_000);
        }
        if (p.statut() == Participant.Statut.PARTI) {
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
            return;
        }
        int n = mursManche.getOrDefault(p.id(), 0);
        partie.cadre().msg().title(pl, "<red>Éliminé !", "<gray>" + TextUtil.count(n, "mur passé", "murs passés")
                + " · regarde la fin", 0, 40, 10);
    }

    @Override
    public boolean spectateurHorsLimite(Location l) {
        return arene.horsLimite(l.getX(), l.getY(), l.getZ());
    }

    @Override
    public String chute() {
        return arene.carte().chute();
    }

    @Override
    public boolean compteLesStats() {
        return !solo();
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage : barre de boss, barre d'action, heure, tableau
    // ════════════════════════════════════════════════════════════

    private void flash(String texte, long ms) {
        flash = texte;
        flashJusqua = System.currentTimeMillis() + ms;
        dernierAffichage = 0;
    }

    private @Nullable Mur murDevant() {
        Mur best = null;
        for (Mur m : murs) {
            if (!m.loinPasse && (best == null || m.numero < best.numero)) {
                best = m;
            }
        }
        return best;
    }

    private void afficher(long now) {
        String nom;
        float progres;
        BossBar.Color couleur;
        switch (phase) {
            case VAGUES -> {
                int total = totalVagues();
                Mur m = murDevant();
                String vit = m == null ? "" : " <gray>·</gray> <white>" + String.format(Locale.FRANCE, "%.1f",
                        m.vitesseSec()) + " blocs/s";
                if (solo()) {
                    int f = Math.min(formeSolo, Forme.CATALOGUE.size() - 1);
                    nom = "<gold>Le Mur</gold> <gray>·</gray> <white>Forme " + (f + 1) + "/" + Forme.CATALOGUE.size()
                            + " <gray>·</gray> <white>" + majuscule(Forme.CATALOGUE.get(f).nom())
                            + (essaisForme > 0 ? " <gray>(essai " + (essaisForme + 1) + ")" : "");
                    progres = (float) Math.max(0, Math.min(1, 1 - (double) formeSolo / Forme.CATALOGUE.size()));
                } else {
                    nom = "<gold>Le Mur</gold> <gray>·</gray> <white>" + (vague == 0 ? "Prépare-toi !"
                            : "Vague " + vague + "/" + total) + vit + " <gray>·</gray> <white>"
                            + Classement.enVie(partie.vivants());
                    progres = (float) Math.max(0, Math.min(1, 1 - (double) vague / Math.max(1, total)));
                }
                couleur = vague >= reglages.serreDes() && !solo() ? BossBar.Color.RED : BossBar.Color.BLUE;
            }
            case ENTRE -> {
                nom = "<gold>Manche " + manche + " terminée";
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
        Mur m = murDevant();
        for (Player p : partie.joueursDansLArene()) {
            if (barreVue.add(p.getUniqueId())) {
                p.showBossBar(barre);
            }
            if (!temps && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(arene.heure(), false);
            }
            if (phase != Phase.VAGUES) {
                continue;
            }
            Participant part = partie.participant(p.getUniqueId());
            if (flash != null && now < flashJusqua) {
                partie.cadre().msg().actionBar(p, flash);
            } else if (part != null && part.enVie() && p.getGameMode() != GameMode.SPECTATOR && m != null) {
                partie.cadre().msg().actionBar(p, conseil(p, m));
            }
        }
        seulementDansLArene();
    }

    /** Pendant le compte à rebours du départ : « Le Mur · Départ dans 5 s ». */
    private void afficherAttente() {
        long s = partie.secondesAvantDepart(System.currentTimeMillis());
        barre.name(Msg.mm("<gold>Le Mur</gold> <gray>·</gray> <white>" + (s > 0 ? "Départ dans " + s + " s"
                : "C'est parti !")));
        barre.progress(1f);
        barre.color(BossBar.Color.YELLOW);
        boolean temps = partie.cadre().tempsDuMonde();
        for (Player p : partie.joueursDansLArene()) {
            if (barreVue.add(p.getUniqueId())) {
                p.showBossBar(barre);
            }
            if (!temps && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(arene.heure(), false);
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
                }
                barreVue.remove(id);
            }
        }
        for (UUID id : new ArrayList<>(heureVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                // jamais l'heure d'une autre partie où il serait déjà
                if (pl != null && !pl.getWorld().getKey().value().startsWith("partie_")) {
                    pl.resetPlayerTime();
                }
                heureVue.remove(id);
            }
        }
    }

    /** Ce que le joueur doit faire là où il est, pour le prochain mur. */
    private String conseil(Player p, Mur m) {
        Location l = p.getLocation();
        int col = (int) Math.floor(m.sens.colonne(l.getX(), l.getZ(), arene.h()));
        for (Paroi.Place pl : m.paroi.places()) {
            if (pl.colonne() == col) {
                return pl.posture().couleur() + pl.posture().conseil() + " !";
            }
        }
        return "<red>Pas de trou ici : trouve une place !";
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        return solo() ? null : super.ligneVivants(vivants);
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        if (!solo()) {
            return null;
        }
        return new String[]{"<gold>Entraînement fini !", "<white>" + formesPassees + " " + TextUtil.plural(
                formesPassees, "forme", "formes") + " sur " + Forme.CATALOGUE.size()};
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        if (solo()) {
            return phase == Phase.FINIE ? "<gold>Entraînement fini"
                    : "<#8ec5fc>Entraînement :</#8ec5fc> <white>forme " + Math.min(formeSolo + 1,
                    Forme.CATALOGUE.size()) + "/" + Forme.CATALOGUE.size();
        }
        String head = reglages.manches() > 1 ? "<#8ec5fc>Manche " + manche + "/" + reglages.manches() + " :</#8ec5fc> "
                : "<#8ec5fc>Vague :</#8ec5fc> ";
        return switch (phase) {
            case VAGUES -> head + "<white>" + (reglages.manches() > 1 ? "vague " : "") + Math.max(1, vague) + "/"
                    + totalVagues();
            case ENTRE -> head + "<gray>terminée";
            case DEPART -> head + "<yellow>départ…";
            case FINIE -> "<gold>Partie terminée";
        };
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        Mur m = murDevant();
        out.add("");
        out.add("<gold>Vitesse</gold> <white>" + (m == null ? "—" : String.format(Locale.FRANCE, "%.1f",
                m.vitesseSec()) + " blocs/s"));
        out.add("<gold>Murs passés</gold> <white>" + mursPasses.getOrDefault(viewer.getUniqueId(), 0));
        if (solo() || reglages.manches() <= 1) {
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
        int n = mursPasses.getOrDefault(viewer.getUniqueId(), 0);
        int po = poussees.getOrDefault(viewer.getUniqueId(), 0);
        String murs = TextUtil.count(n, "mur", "murs");
        if (solo()) {
            return null; // une seule phrase de fin : celle du cadre
        }
        return "<gray>Tu as passé <white>" + murs + "</white>" + (po == 0 ? "" : " et poussé <white>"
                + TextUtil.count(po, "joueur", "joueurs") + "</white> dans le vide") + "."
                + (reglages.manches() > 1 ? " Manches gagnées : <white>" + p.score() + "</white>." : "");
    }

    // ════════════════════════════════════════════════════════════
    //  Fin : statistiques, nettoyage, revanche
    // ════════════════════════════════════════════════════════════

    private void retirerLesObjets() {
        for (Participant part : partie.participants()) {
            Player p = part.statut() != Participant.Statut.PARTI ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                p.getInventory().clear();
                p.setItemOnCursor(null);
            }
        }
    }

    @Override
    public void finir() {
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
        effacerLesMurs();
        for (Mannequin m : figurants) {
            if (m.isValid()) {
                m.remove();
            }
        }
        figurants.clear();
        if (compte && !solo()) {
            compterStats();
        }
    }

    /** Les statistiques du Mur (seulement une partie jouée jusqu'au bout). */
    private void compterStats() {
        try {
            for (Participant part : partie.participants()) {
                UUID id = part.id();
                int n = mursPasses.getOrDefault(id, 0);
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + LeMur.ID + ".murs-passes", n);
                fr.leqg.core.stats.Compteurs.max(id, "mj." + LeMur.ID + ".record-murs", n);
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + LeMur.ID + ".poussees", poussees.getOrDefault(id, 0));
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Le Mur : stats", t);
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
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + LeMur.ID + "'>"
                    + "<hover:show_text:'<gray>Rejoindre la file du Mur'><green>[Rejouer au Mur]</green>"
                    + "</hover></click>");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Petits outils
    // ════════════════════════════════════════════════════════════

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

    private String mancheTexte() {
        return "manche " + manche + " sur " + reglages.manches();
    }

    private String mancheTexteMaj() {
        return "Manche " + manche + " sur " + reglages.manches();
    }

    Phase phase() {
        return phase;
    }

    int vague() {
        return vague;
    }

    Arene arene() {
        return arene;
    }

    /** Un bloc du plateau (pour les tests en jeu). */
    Block plateau(int x, int z) {
        return partie.world().getBlockAt(x, Plateau.SOL, z);
    }
}
