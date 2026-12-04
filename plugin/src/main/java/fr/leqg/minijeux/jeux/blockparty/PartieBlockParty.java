package fr.leqg.minijeux.jeux.blockparty;

import com.destroystokyo.paper.profile.PlayerProfile;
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
import io.papermc.paper.datacomponent.item.ResolvableProfile;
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
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Block Party (thread principal). Une tâche à chaque tick joue la musique, fait clignoter les lumières
 * du décor, surveille les bonus et les chutes. Une manche : la danse (musique, lumières), l'arrêt (la couleur à trouver
 * s'affiche, un bloc de cette couleur dans chaque case de la barre, le compte à rebours de la barre de boss), la chute
 * (les autres carrés disparaissent : qui tombe est éliminé), puis le sol revient pour la manche suivante. Les blocs de
 * couleur en main sont des objets du jeu (jamais posables, jamais jetés), retirés à chaque chute du sol.
 */
final class PartieBlockParty extends Jeu {

    /** Le sol reste ouvert ce temps-là (on a le temps de tomber). */
    static final long CHUTE_MS = 2_600;
    /** Les carrés gardés par le sursis tombent ce temps-là après les autres. */
    static final long SURSIS_MS = 2_000;
    /** Le sol revenu, la musique reprend après ce temps. */
    static final long RETOUR_MS = 1_200;
    /** La revanche est proposée au salon ce temps-là après le retour (ticks). */
    static final long REVANCHE_TICKS = 40;
    /** Durée des effets de bonus (ticks). */
    static final int BONUS_TICKS = 200;
    static final int GEL_TICKS = 80;
    static final String OBJET = "blockparty_objet";
    /**
     * Sans appui au ras du sol pendant ce nombre de ticks pendant la chute : il n'est pas en train de sauter (un saut
     * dépasse cette hauteur dès le premier tick) mais il tombe ou flotte (client trafiqué, serveur qui rame).
     */
    static final int SANS_APPUI_TICKS = 10;

    enum Phase {
        /** La musique joue : on danse. */
        DANSE,
        /** La musique s'est arrêtée : il faut trouver la couleur. */
        ARRET,
        /** Les autres carrés ont disparu. */
        CHUTE,
        /** Le sol est revenu, la manche suivante va commencer. */
        RETOUR,
        /** La partie est finie. */
        FINIE
    }

    private final ReglagesBlockParty reglages;
    private final Arene arene;
    private final SplittableRandom rng;
    private Phase phase = Phase.RETOUR;
    private Danse.Manche manche;
    private int numero = 1;
    private long phaseJusqua;
    private long ticks;
    private long ticksPhase;
    private Classement.@Nullable Resultat resultat;
    private @Nullable BukkitTask tache;
    private boolean compte;
    private boolean objetsRetires;
    private boolean terreCuiteAnnoncee;
    private @Nullable Boolean soloAuDepart;

    // la musique
    private int air = -1;
    private int croche;
    private int temps;

    // les joueurs
    private final Map<UUID, Integer> tombe = new HashMap<>();
    private final Map<UUID, Long> tickChute = new HashMap<>();
    private final Map<UUID, Integer> survecues = new HashMap<>();
    private final Map<UUID, Integer> bonusPris = new HashMap<>();
    private final Set<UUID> doubleSaut = new HashSet<>();
    private final Set<UUID> sursis = new HashSet<>();
    private final Map<UUID, Integer> sansAppui = new HashMap<>();
    private boolean forfait;

    // le bonus de la manche
    private @Nullable ItemDisplay bonusObjet;
    private @Nullable TextDisplay bonusTexte;
    private boolean bonusPose;
    private int bonusTour;

    // les ampoules du décor (des blocs affichés qui brillent)
    private final Map<Arene.Lumiere, BlockDisplay> ampoules = new HashMap<>();

    // la fin : le classement s'écrit après le verdict du cadre
    private @Nullable String classementAAnnoncer;

    // la chute
    private final List<int[]> enSursis = new ArrayList<>();
    private long sursisJusqua = -1;

    // une nouvelle dans la barre d'action
    private @Nullable String flash;
    private long flashJusqua;

    private final List<Mannequin> figurants = new ArrayList<>();
    private final Map<String, BlockData> etats = new HashMap<>();
    private final BossBar barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.PINK, BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();
    private boolean apparitionDuJeu;

    PartieBlockParty(Partie partie, ReglagesBlockParty reglages, Arene arene) {
        super(partie);
        this.reglages = reglages;
        this.arene = arene;
        this.rng = new SplittableRandom(partie.graine() ^ 0xB10C4A7L);
        this.manche = Danse.preparer(partie.graine(), 1, arene.cote(), Math.max(1, partie.participants().size()),
                reglages, null);
    }

    private boolean solo() {
        return soloAuDepart != null ? soloAuDepart : partie.presents() <= 1;
    }

    /** Une apparition d'entité voulue par le jeu (feux d'artifice) : les écouteurs la laissent passer. */
    boolean apparitionDuJeu() {
        return apparitionDuJeu;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation et départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.plan().generateur() instanceof GenerateurMaquette g && !g.invalides().isEmpty()) {
            partie.cadre().plugin().getLogger().warning("[minijeux] Block Party : " + TextUtil.count(
                    g.invalides().size(), "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : "
                    + String.join(", ", g.invalides()));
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
        // la piste de la première manche (la carte a pu être dessinée pour un autre nombre de joueurs)
        poserSol(manche);
        figurants();
        poserAmpoules();
    }

    /** Les ampoules des guirlandes et des projecteurs : de petits blocs de verre affichés, toujours lumineux. */
    private void poserAmpoules() {
        World w = partie.world();
        for (Arene.Lumiere lu : arene.lumieres()) {
            if (!lu.estAmpoule()) {
                continue;
            }
            float t = lu.ampoule();
            try {
                BlockDisplay d = w.spawn(new Location(w, lu.x() + 0.5, lu.y() + 0.5, lu.z() + 0.5), BlockDisplay.class,
                        x -> {
                            x.setBlock(donnees(lu.bloc(couleurDe(lu))));
                            x.setTransformation(new Transformation(new Vector3f(-t / 2, -t / 2, -t / 2),
                                    new AxisAngle4f(), new Vector3f(t, t, t), new AxisAngle4f()));
                            x.setBrightness(new Display.Brightness(15, 15));
                            x.setViewRange(4f);
                            x.setPersistent(false);
                        });
                ampoules.put(lu, d);
            } catch (Throwable e) {
                partie.cadre().plugin().getLogger().log(Level.FINE, "Block Party : ampoule", e);
            }
        }
    }

    /** La couleur d'une lumière du décor en ce moment de la musique. */
    private Couleur couleurDe(Arene.Lumiere lu) {
        List<Couleur> l = Couleur.LUMIERES;
        return l.get(Math.floorMod(lu.groupe() + temps, l.size()));
    }

    /** Le DJ et la foule : des personnages immobiles qui dansent sur la musique. */
    private void figurants() {
        List<PlanArene.Point> points = new ArrayList<>(arene.foule());
        if (arene.dj() != null) {
            points.addFirst(arene.dj());
        }
        int i = 0;
        for (PlanArene.Point pt : points) {
            final int n = i++;
            try {
                Location at = new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), 0f);
                Mannequin m = partie.world().spawn(at, Mannequin.class, x -> {
                    x.setImmovable(true);
                    x.setInvulnerable(true);
                    x.setSilent(true);
                    x.setPersistent(false);
                    x.setCollidable(false);
                    x.setAI(false);
                    x.setGravity(false);
                    x.setDescription(n == 0 && arene.dj() != null ? Msg.mm("<light_purple>DJ") : null);
                    x.customName(null);
                    x.setCustomNameVisible(false);
                    PlayerProfile pr = Bukkit.createProfile(UUID.nameUUIDFromBytes(("leqg-bp-" + n).getBytes()),
                            "Danseur" + n);
                    x.setProfile(ResolvableProfile.resolvableProfile(pr));
                });
                figurants.add(m);
            } catch (Throwable t) {
                partie.cadre().plugin().getLogger().log(Level.FINE, "Block Party : figurant", t);
            }
        }
    }

    @Override
    public void demarrer() {
        soloAuDepart = partie.presents() <= 1;
        for (Participant p : partie.participants()) {
            tombe.put(p.id(), 0);
        }
        tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
        String carte = "<gray>Carte : <aqua>" + arene.carte().nom() + "</aqua>. ";
        annoncer("<light_purple>Block Party</light_purple> <gray>: " + (solo() ? "entraînement. " : "") + carte
                + "<gray>Danse ! Quand la musique s'arrête, une couleur s'affiche : file sur un carré de cette couleur"
                + " avant la fin du compte à rebours. Les autres carrés disparaissent : qui tombe est éliminé.");
        if (reglages.bonus()) {
            annoncer("<gray>Des <yellow>bonus</yellow> apparaissent parfois sur la piste : marche dessus pour les"
                    + " ramasser.");
        }
        commencerDanse(System.currentTimeMillis());
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick : musique, lumières, bonus, chutes
    // ════════════════════════════════════════════════════════════

    private void chaqueTick() {
        if (partie.nettoyee()) {
            return;
        }
        if (partie.etat() != Cycle.Etat.EN_COURS) {
            // pendant les résultats : celui qui part (en survie, au salon) n'emporte pas la barre de boss
            barreSeulementDansLArene();
            if (partie.etat() == Cycle.Etat.FIN && classementAAnnoncer != null) {
                // après « X gagne ! » du cadre : le classement
                annoncer(classementAAnnoncer);
                classementAAnnoncer = null;
            }
            if (partie.etat() == Cycle.Etat.FIN && !objetsRetires) {
                // fin au temps ou partie arrêtée par un admin : plus d'objets, de double saut ni de musique
                objetsRetires = true;
                retirerLesObjets();
                arreterMusique();
                retirerBonus();
                // la barre de boss ne reste pas sur « Le sol tombe ! » ou « Va sur… » pendant les résultats
                phase = Phase.FINIE;
                try {
                    afficher(System.currentTimeMillis());
                } catch (Throwable t) {
                    partie.cadre().plugin().getLogger().log(Level.FINE, "Block Party : barre de fin", t);
                }
            }
            return;
        }
        ticks++;
        ticksPhase++;
        try {
            effetsDuDecor();
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Block Party : effets du décor", t);
        }
        try {
            long now = System.currentTimeMillis();
            switch (phase) {
                case DANSE -> {
                    jouerMusique();
                    if (ticksPhase % 2 == 0) {
                        regarderLeBonus();
                    }
                    if (now >= phaseJusqua) {
                        arreter(now);
                    }
                }
                case ARRET -> {
                    ticTac(now);
                    if (now >= phaseJusqua) {
                        faireTomber(now);
                    }
                }
                case CHUTE -> {
                    surveillerLesChutes();
                    if (sursisJusqua > 0 && now >= sursisJusqua) {
                        sursisJusqua = -1;
                        for (int[] b : enSursis) {
                            enlever(b[0], b[1], true);
                        }
                        enSursis.clear();
                        phaseJusqua = Math.max(phaseJusqua, now + 1_500);
                    }
                    if (now >= phaseJusqua && sursisJusqua < 0) {
                        finirChute(now);
                    }
                }
                case RETOUR -> {
                    if (now >= phaseJusqua) {
                        commencerDanse(now);
                    }
                }
                case FINIE -> {
                }
            }
            // le double saut : permis de « voler » tant qu'il reste, même en l'air
            for (UUID id : doubleSaut) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && partie.dansLArene(p) && p.getGameMode() != GameMode.SPECTATOR && !p.getAllowFlight()) {
                    p.setAllowFlight(true);
                }
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "Block Party : erreur pendant la manche", t);
        }
    }

    /** La musique et les lumières, croche par croche. */
    private void jouerMusique() {
        Melodies.Melodie mel = Melodies.TOUTES.get(air);
        if ((ticksPhase - 1) % mel.pas() != 0) {
            return;
        }
        int i = croche % mel.longueur();
        croche++;
        if (reglages.musique() == ReglagesBlockParty.Musique.NOTES) {
            Sound s = son(mel.instrument());
            int n = mel.notes()[i];
            int b = mel.basse()[i];
            char d = mel.batterie().charAt(i % mel.batterie().length());
            for (Player p : partie.joueursDansLArene()) {
                Location l = p.getLocation();
                if (n >= 0) {
                    p.playSound(l, s, SoundCategory.RECORDS, 0.75f, Melodies.pitch(n));
                }
                if (b >= 0) {
                    p.playSound(l, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.RECORDS, 0.8f, Melodies.pitch(b));
                }
                switch (d) {
                    case 'K' -> p.playSound(l, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.RECORDS, 0.6f, 0.8f);
                    case 'S' -> p.playSound(l, Sound.BLOCK_NOTE_BLOCK_SNARE, SoundCategory.RECORDS, 0.45f, 1.0f);
                    case 'H' -> p.playSound(l, Sound.BLOCK_NOTE_BLOCK_HAT, SoundCategory.RECORDS, 0.3f, 1.4f);
                    default -> {
                    }
                }
            }
        }
        // une croche sur deux : les lumières changent, la foule danse
        if (i % 2 == 0) {
            temps++;
            lumieres(null);
            boolean bas = temps % 2 == 0;
            for (Mannequin m : figurants) {
                if (m.isValid()) {
                    m.setPose(bas ? Pose.SNEAKING : Pose.STANDING, true);
                    if (temps % 4 == 1) {
                        m.swingMainHand();
                    }
                }
            }
            World w = partie.world();
            int d = arene.debut();
            for (int k = 0; k < 3; k++) {
                double x = d + rng.nextDouble() * arene.cote();
                double z = d + rng.nextDouble() * arene.cote();
                w.spawnParticle(Particle.NOTE, x, Piste.SOL + 2.5 + rng.nextDouble(), z, 0, rng.nextDouble(), 0, 0, 1);
            }
            PlanArene.Point dj = arene.dj();
            if (dj != null) {
                w.spawnParticle(Particle.NOTE, dj.x(), dj.y() + 2.3, dj.z(), 0, rng.nextDouble(), 0, 0, 1);
            }
            faisceaux(null, 3);
        }
    }

    /**
     * Des faisceaux de lumière : de quelques projecteurs vers la piste, chacun de sa couleur (ou tous de la couleur
     * donnée).
     */
    private void faisceaux(@Nullable Couleur toutes, int combien) {
        List<Arene.Lumiere> pr = arene.effets().projecteurs();
        if (pr.isEmpty()) {
            return;
        }
        World w = partie.world();
        int d = arene.debut();
        for (int k = 0; k < combien; k++) {
            Arene.Lumiere lu = pr.get(rng.nextInt(pr.size()));
            Couleur c = toutes != null ? toutes : couleurDe(lu);
            Particle.DustOptions dust = new Particle.DustOptions(rgb(c.vraie()), 1.6f);
            double x0 = lu.x() + 0.5;
            double y0 = lu.y() + 0.2;
            double z0 = lu.z() + 0.5;
            double x1 = d + rng.nextDouble() * arene.cote();
            double z1 = d + rng.nextDouble() * arene.cote();
            double y1 = Piste.SOL + 1.0;
            int n = 24;
            for (int i = 1; i <= n; i++) {
                double t = (double) i / n;
                w.spawnParticle(Particle.DUST, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, z0 + (z1 - z0) * t, 1, 0.05,
                        0.05, 0.05, 0, dust, true);
            }
        }
    }

    /** Les reflets de la boule à facettes et le faisceau du phare (chaque tick). */
    private void effetsDuDecor() {
        World w = partie.world();
        PlanArene.Point b = arene.effets().boule();
        if (b != null && ticks % 2 == 0) {
            for (int k = 0; k < 3; k++) {
                double th = rng.nextDouble() * 2 * Math.PI;
                double ph = Math.acos(rng.nextDouble() * 2 - 1);
                double r = 2.6;
                double dx = Math.sin(ph) * Math.cos(th);
                double dy = Math.cos(ph);
                double dz = Math.sin(ph) * Math.sin(th);
                w.spawnParticle(k == 0 ? Particle.END_ROD : Particle.WAX_OFF, b.x() + dx * r, b.y() + dy * r,
                        b.z() + dz * r, 0, dx, dy, dz, k == 0 ? 0.25 : 1.0, null, true);
            }
        }
        PlanArene.Point ph = arene.effets().phare();
        if (ph != null && ticks % 2 == 0) {
            double a = Math.toRadians((ticks * 4) % 360);
            double cx = Math.cos(a);
            double cz = Math.sin(a);
            for (int i = 3; i <= 27; i += 3) {
                w.spawnParticle(Particle.END_ROD, ph.x() + cx * i, ph.y(), ph.z() + cz * i, 1, 0.1, 0.1, 0.1, 0, null,
                        true);
            }
        }
    }

    private static Color rgb(String hex) {
        return Color.fromRGB(Integer.parseInt(hex.substring(1), 16));
    }

    private static Sound son(Melodies.Instrument i) {
        return switch (i) {
            case PIANO -> Sound.BLOCK_NOTE_BLOCK_HARP;
            case CLOCHE -> Sound.BLOCK_NOTE_BLOCK_BELL;
            case PLING -> Sound.BLOCK_NOTE_BLOCK_PLING;
            case XYLOPHONE -> Sound.BLOCK_NOTE_BLOCK_XYLOPHONE;
            case GUITARE -> Sound.BLOCK_NOTE_BLOCK_GUITAR;
            case FLUTE -> Sound.BLOCK_NOTE_BLOCK_FLUTE;
            case BANJO -> Sound.BLOCK_NOTE_BLOCK_BANJO;
            case BIT -> Sound.BLOCK_NOTE_BLOCK_BIT;
        };
    }

    /** Les disques de Minecraft (réglage « disques ») : un par air. */
    private static final List<Sound> DISQUES = List.of(Sound.MUSIC_DISC_CAT, Sound.MUSIC_DISC_BLOCKS,
            Sound.MUSIC_DISC_CHIRP, Sound.MUSIC_DISC_MALL, Sound.MUSIC_DISC_STAL);

    /** Les lumières du décor : toutes de la couleur donnée, ou (null) chacune la sienne qui tourne avec la musique. */
    private void lumieres(@Nullable Couleur toutes) {
        World w = partie.world();
        List<Couleur> l = Couleur.LUMIERES;
        for (Arene.Lumiere lu : arene.lumieres()) {
            Couleur c = toutes != null ? toutes : l.get(Math.floorMod(lu.groupe() + temps, l.size()));
            BlockData d = donnees(lu.bloc(c));
            if (lu.estAmpoule()) {
                BlockDisplay a = ampoules.get(lu);
                if (a != null && a.isValid() && !a.getBlock().matches(d)) {
                    a.setBlock(d);
                }
                continue;
            }
            Block b = w.getBlockAt(lu.x(), lu.y(), lu.z());
            if (!b.getBlockData().matches(d)) {
                b.setBlockData(d, false);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les phases d'une manche
    // ════════════════════════════════════════════════════════════

    /** La musique reprend (ou commence) : on danse. */
    private void commencerDanse(long now) {
        phase = Phase.DANSE;
        ticksPhase = 0;
        phaseJusqua = now + manche.danseMs();
        int a = Melodies.air(numero, partie.graine());
        if (a != air) {
            air = a;
            croche = 0;
        }
        if (reglages.musique() == ReglagesBlockParty.Musique.DISQUES) {
            Sound disque = DISQUES.get(Math.floorMod(air, DISQUES.size()));
            for (Player p : partie.joueursDansLArene()) {
                // le son suit le joueur (joué à un endroit, il s'éteint à 16 blocs de là)
                p.playSound(p, disque, SoundCategory.RECORDS, 0.9f, 1f);
            }
        }
        // un titre court (le délai est dans le tableau et la barre d'action), jamais pour les spectateurs : il leur
        // cacherait la piste
        String titre = "<light_purple>♫ Manche " + numero;
        for (Player p : partie.joueursDansLArene()) {
            if (enJeu(p)) {
                partie.cadre().msg().title(p, titre, "<gray>Danse !", 0, 30, 10);
            }
        }
        if (manche.bonus() != null) {
            poserBonus(manche.bonus());
        }
        afficher(now);
    }

    /** La musique s'arrête : la couleur à trouver, un bloc de cette couleur dans chaque case de la barre. */
    private void arreter(long now) {
        phase = Phase.ARRET;
        ticksPhase = 0;
        phaseJusqua = now + manche.delaiMs();
        arreterMusique();
        retirerBonus();
        Couleur c = manche.couleur();
        lumieres(c);
        for (Mannequin m : figurants) {
            if (m.isValid()) {
                m.setPose(Pose.STANDING, true);
            }
        }
        ItemStack bloc = blocCouleur(c, manche.matiere());
        // le mot seul en titre (« ■ BLEU CLAIR ■ » passait sous le tableau) ; les ■ dans la vraie teinte du béton
        String titre = c.titre();
        String sous = c.carre() + " <white>Va sur " + c.avecArticle() + " ! " + c.carre();
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p) && p.getGameMode() != GameMode.SPECTATOR) {
                for (int k = 0; k < 9; k++) {
                    p.getInventory().setItem(k, bloc.clone());
                }
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            if (enJeu(p)) {
                partie.cadre().msg().title(p, titre, sous, 0, (int) (manche.delaiMs() / 50) + 10, 5);
            }
            // « le disque qui s'arrête » : un clic, puis trois notes de basse qui descendent (voir ticTac)
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.RECORDS, 0.8f, 0.6f);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.RECORDS, 1f, 1.0f);
        }
        faisceaux(c, 6);
        afficher(now);
    }

    /** Un joueur encore en jeu (pas un spectateur). */
    private boolean enJeu(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.enVie() && p.getGameMode() != GameMode.SPECTATOR;
    }

    /** Le tic-tac du compte à rebours, de plus en plus rapide. */
    private void ticTac(long now) {
        if (ticksPhase == 3 || ticksPhase == 6) {
            float hauteur = ticksPhase == 3 ? 0.7f : 0.5f;
            for (Player p : partie.joueursDansLArene()) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.RECORDS, 1f, hauteur);
            }
        }
        long reste = phaseJusqua - now;
        double f = Math.max(0, Math.min(1, reste / (double) manche.delaiMs()));
        int pas = Math.max(2, (int) Math.round(2 + 8 * f));
        if (ticksPhase % pas == 0) {
            boolean tic = (ticksPhase / pas) % 2 == 0;
            for (Player p : partie.joueursDansLArene()) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, SoundCategory.RECORDS, 0.9f, tic ? 1.7f : 1.3f);
            }
        }
        if (ticksPhase % 2 == 0) {
            afficher(now);
        }
    }

    /** Fin du compte à rebours : tous les autres carrés disparaissent. */
    private void faireTomber(long now) {
        phase = Phase.CHUTE;
        ticksPhase = 0;
        phaseJusqua = now + CHUTE_MS;
        retirerLesBlocs();
        // les carrés autour de ceux qui ont un sursis tiennent un peu plus
        Set<Long> gardes = new HashSet<>();
        for (UUID id : sursis) {
            Player p = Bukkit.getPlayer(id);
            Participant part = partie.participant(id);
            if (p == null || part == null || !part.enVie() || !partie.dansLArene(p)) {
                continue;
            }
            int bx = p.getLocation().getBlockX();
            int bz = p.getLocation().getBlockZ();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    gardes.add(cle(bx + dx, bz + dz));
                }
            }
            partie.cadre().msg().actionBar(p, "<#ffd36e>Sursis : les carrés autour de toi tiennent encore un peu !");
        }
        sursis.clear();
        enSursis.clear();
        int d = arene.debut();
        Couleur c = manche.couleur();
        for (int x = 0; x < arene.cote(); x++) {
            for (int z = 0; z < arene.cote(); z++) {
                if (manche.a(x, z) == c) {
                    continue;
                }
                if (gardes.contains(cle(d + x, d + z))) {
                    enSursis.add(new int[]{d + x, d + z});
                } else {
                    enlever(d + x, d + z, rng.nextInt(12) == 0);
                }
            }
        }
        sursisJusqua = enSursis.isEmpty() ? -1 : now + SURSIS_MS;
        for (Player p : partie.joueursDansLArene()) {
            p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, SoundCategory.RECORDS, 0.7f, 0.7f);
            p.playSound(p.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, SoundCategory.RECORDS, 0.3f, 1.6f);
        }
        afficher(now);
    }

    private static long cle(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    /** Un carré de la piste disparaît (sans physique), avec un peu de poussière. */
    private void enlever(int x, int z, boolean poussiere) {
        Block b = partie.world().getBlockAt(x, Piste.SOL, z);
        if (b.getType().isAir()) {
            return;
        }
        BlockData d = b.getBlockData();
        b.setType(Material.AIR, false);
        if (poussiere) {
            partie.world().spawnParticle(Particle.BLOCK, x + 0.5, Piste.SOL + 0.5, z + 0.5, 6, 0.3, 0.2, 0.3, d);
        }
    }

    /** Pendant la chute : qui passe sous la piste est éliminé (au tick près, pour le classement). */
    private void surveillerLesChutes() {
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
                noterChute(part.id());
                tombes.add(p);
            } else if (Piste.auRasDuSol(l.getY()) && !porte(l)) {
                // rien sous lui au ras du sol : il tombe, ou il flotte au-dessus du trou (client trafiqué)
                if (sansAppui.merge(part.id(), 1, Integer::sum) >= SANS_APPUI_TICKS) {
                    noterChute(part.id());
                    tombes.add(p);
                }
            } else {
                sansAppui.remove(part.id());
            }
        }
        for (Player p : tombes) {
            partie.eliminer(p, null, null);
        }
    }

    /** Au moins un carré de la piste sous ce joueur ? */
    private boolean porte(Location l) {
        World w = partie.world();
        return Piste.porte(l.getX(), l.getZ(), (x, z) -> !w.getBlockAt(x, Piste.SOL, z).getType().isAir());
    }

    /**
     * Le sol va revenir : qui est encore dans le trou (le serveur a ramé, il n'est pas encore passé sous la piste) ou
     * flotte au-dessus sans appui est tombé. Sinon le sol revenu l'enfermerait, ou il resterait en jeu sans avoir trouvé
     * la couleur.
     */
    private void tombesAvantLeRetourDuSol() {
        List<Player> tombes = new ArrayList<>();
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p == null || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location l = p.getLocation();
            if (Piste.auRasDuSol(l.getY()) && !porte(l)
                    && (Piste.dansLeSol(l.getY()) || sansAppui.getOrDefault(part.id(), 0) >= 3)) {
                noterChute(part.id());
                tombes.add(p);
            }
        }
        sansAppui.clear();
        for (Player p : tombes) {
            partie.eliminer(p, null, null);
        }
    }

    private void noterChute(UUID id) {
        if (tombe.getOrDefault(id, 0) == 0) {
            tombe.put(id, numero);
            tickChute.put(id, ticks);
        }
    }

    /** Fin de la chute : verdict, ou le sol revient pour la manche suivante. */
    private void finirChute(long now) {
        tombesAvantLeRetourDuSol();
        for (Participant part : partie.participants()) {
            if (part.enVie()) {
                survecues.merge(part.id(), 1, Integer::sum);
            }
        }
        Podium.Verdict v = Podium.juger(danseurs(), numero, reglages.manches(), solo());
        if (v != null) {
            finirPartie(v);
            return;
        }
        numero++;
        manche = Danse.preparer(partie.graine(), numero, arene.cote(), Math.max(1, partie.vivants()), reglages, manche);
        poserSol(manche);
        lumieres(null);
        phase = Phase.RETOUR;
        ticksPhase = 0;
        phaseJusqua = now + RETOUR_MS;
        for (Player p : partie.joueursDansLArene()) {
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.RECORDS, 1f, 1.2f);
        }
        if (manche.matiere() == Matiere.TERRE_CUITE && !terreCuiteAnnoncee) {
            terreCuiteAnnoncee = true;
            annoncer("<light_purple>Block Party</light_purple> <gray>: la piste passe en <#c58a5c>terre cuite</#c58a5c>"
                    + " : les couleurs se ressemblent, ouvre l'œil !");
        }
        afficher(now);
    }

    /** La partie est jouée : le verdict, le classement, des feux d'artifice. */
    private void finirPartie(Podium.Verdict v) {
        phase = Phase.FINIE;
        partie.entracte(true);
        retirerLesObjets();
        arreterMusique();
        retirerBonus();
        compte = true;
        if (solo()) {
            resultat = Classement.Resultat.sansGagnant("Entraînement terminé");
        } else if (v.gagnants().isEmpty()) {
            resultat = Classement.Resultat.sansGagnant(v.phrase());
        } else {
            resultat = Classement.Resultat.equipe(v.gagnants(), v.ensemble(), v.phrase());
            List<Podium.Place> places = Podium.classement(danseurs());
            // écrit après le verdict du cadre (« X gagne ! » d'abord, puis le classement)
            classementAAnnoncer = "<light_purple>Classement</light_purple> <gray>: <white>"
                    + Msg.mini().escapeTags(Podium.texte(places));
            fete(v.gagnants());
        }
    }

    /** La fête du gagnant : la piste en or, les gagnants sur la scène, des feux d'artifice. */
    private void fete(List<String> gagnants) {
        World w = partie.world();
        // toute la piste passe en or (et le sol revient sous ceux restés dessus)
        BlockData or = Bukkit.createBlockData(Material.GOLD_BLOCK);
        int d = arene.debut();
        for (int x = d; x < d + arene.cote(); x++) {
            for (int z = d; z < d + arene.cote(); z++) {
                w.getBlockAt(x, Piste.SOL, z).setBlockData(or, false);
            }
        }
        lumieres(Couleur.JAUNE);
        // les gagnants montent sur la scène, à la place d'honneur
        PlanArene.Point pod = arene.podium();
        List<Player> sur = new ArrayList<>();
        for (String nom : gagnants) {
            Player p = Bukkit.getPlayerExact(nom);
            Participant part = p == null ? null : partie.participant(p.getUniqueId());
            if (p != null && part != null && part.statut() != Participant.Statut.PARTI && partie.dansLArene(p)
                    && p.getGameMode() != GameMode.SPECTATOR) {
                sur.add(p);
            }
        }
        for (int i = 0; i < sur.size(); i++) {
            Player p = sur.get(i);
            double dec = sur.size() == 1 ? 0 : (i - (sur.size() - 1) / 2.0) * 1.2;
            double rad = Math.toRadians(pod.yaw());
            // le décalage suit la largeur de la scène (perpendiculaire au regard)
            Location at = new Location(w, pod.x() + Math.cos(rad) * dec, pod.y(), pod.z() + Math.sin(rad) * dec,
                    pod.yaw(), 5f);
            p.setVelocity(new Vector());
            p.setFallDistance(0);
            if (p.teleport(at)) {
                w.spawnParticle(Particle.TOTEM_OF_UNDYING, at.clone().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.3);
            }
        }
        feuxDArtifice();
    }

    private List<Podium.Danseur> danseurs() {
        List<Podium.Danseur> out = new ArrayList<>();
        for (Participant p : partie.participants()) {
            out.add(new Podium.Danseur(p.id(), p.nom(), tombe.getOrDefault(p.id(), 0),
                    tickChute.getOrDefault(p.id(), 0L), p.statut() == Participant.Statut.PARTI));
        }
        return out;
    }

    /** Fusées tirées pendant la fête, et sur combien de temps (ticks). */
    static final int FUSEES = 12;
    static final int FUSEES_TICKS = 100;

    /**
     * Des feux d'artifice : une douzaine de fusées sur cinq secondes, tirées des coins de la piste et de la scène, qui
     * éclatent haut (pas au ras des joueurs), aux couleurs de la dernière piste et en or.
     */
    private void feuxDArtifice() {
        List<Location> points = new ArrayList<>();
        World w = partie.world();
        int a = arene.debut() - 2;
        int b = arene.debut() + arene.cote() + 1;
        for (int[] c : new int[][]{{a, a}, {b, a}, {a, b}, {b, b}}) {
            points.add(new Location(w, c[0] + 0.5, Piste.SOL + 1, c[1] + 0.5));
        }
        for (PlanArene.Point pt : arene.feux()) {
            points.add(new Location(w, pt.x(), pt.y(), pt.z()));
        }
        if (!partie.cadre().plugin().isEnabled()) {
            return;
        }
        List<Color> couleurs = new ArrayList<>();
        for (Couleur c : manche.palette()) {
            couleurs.add(rgb(c.vraie()));
        }
        couleurs.add(Color.fromRGB(0xffc81e));
        couleurs.add(Color.fromRGB(0xffe36b));
        for (int k = 0; k < FUSEES; k++) {
            Location at = points.get(k % points.size());
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> feu(at, couleurs),
                    4L + (long) k * FUSEES_TICKS / FUSEES);
        }
    }

    private void feu(Location at, List<Color> couleurs) {
        if (partie.nettoyee() || at.getWorld() == null) {
            return;
        }
        // dans la salle fermée (plafond à 19 blocs), des fusées plus courtes
        int puissance = arene.carte() == CarteBlockParty.BOITE ? 1 : 1 + rng.nextInt(2);
        apparitionDuJeu = true;
        try {
            at.getWorld().spawn(at.clone().add(rng.nextDouble(-0.5, 0.5), 0, rng.nextDouble(-0.5, 0.5)),
                    Firework.class, fw -> {
                        FireworkMeta meta = fw.getFireworkMeta();
                        Color or = Color.fromRGB(0xffc81e);
                        meta.addEffect(FireworkEffect.builder().with(rng.nextBoolean() ? FireworkEffect.Type.BALL_LARGE
                                        : FireworkEffect.Type.STAR)
                                .withColor(couleurs.get(rng.nextInt(couleurs.size())),
                                        couleurs.get(rng.nextInt(couleurs.size())), or)
                                .withFade(Color.WHITE).trail(true).flicker(rng.nextBoolean()).build());
                        meta.setPower(puissance);
                        fw.setFireworkMeta(meta);
                        fw.setPersistent(false);
                    });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Block Party : feu d'artifice", t);
        } finally {
            apparitionDuJeu = false;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le sol, les blocs en main
    // ════════════════════════════════════════════════════════════

    /** Pose la piste d'une manche (seulement les blocs qui changent, sans physique). */
    private void poserSol(Danse.Manche m) {
        World w = partie.world();
        int d = arene.debut();
        for (int x = 0; x < m.cote() && x < arene.cote(); x++) {
            for (int z = 0; z < m.cote() && z < arene.cote(); z++) {
                BlockData bd = donnees(m.a(x, z).bloc(m.matiere()));
                Block b = w.getBlockAt(d + x, Piste.SOL, d + z);
                if (!b.getBlockData().matches(bd)) {
                    b.setBlockData(bd, false);
                }
            }
        }
    }

    private BlockData donnees(String etat) {
        return etats.computeIfAbsent(etat, k -> {
            try {
                return Bukkit.createBlockData(fr.leqg.minijeux.monde.maquette.Maquette.norme(k));
            } catch (IllegalArgumentException e) {
                return Bukkit.createBlockData(Material.WHITE_CONCRETE);
            }
        });
    }

    /** Le bloc de couleur qu'on tient en main pendant le compte à rebours (un objet du jeu, jamais posable). */
    static ItemStack blocCouleur(Couleur c, Matiere m) {
        Material mat = Material.matchMaterial(c.bloc(m));
        ItemStack it = ItemStack.of(mat == null ? Material.WHITE_CONCRETE : mat);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<" + c.texte() + ">" + c.nom()));
        it.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Msg.mm("<!i><gray>Va vite sur un carré de cette couleur !"))));
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING,
                "couleur"));
        Keys.markCustom(it);
        return it;
    }

    /** Plus de blocs en main (seulement pour ceux en jeu dans l'arène). */
    private void retirerLesBlocs() {
        for (Participant part : partie.participants()) {
            Player p = part.statut() != Participant.Statut.PARTI ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                p.getInventory().clear();
                p.setItemOnCursor(null);
            }
        }
    }

    /** Fin de partie : plus d'objets, plus de double saut ni d'effets de bonus. */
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
                for (PotionEffectType t : List.of(PotionEffectType.JUMP_BOOST, PotionEffectType.SPEED,
                        PotionEffectType.SLOWNESS)) {
                    p.removePotionEffect(t);
                }
            }
        }
        doubleSaut.clear();
        sursis.clear();
    }

    private void arreterMusique() {
        if (reglages.musique() == ReglagesBlockParty.Musique.DISQUES) {
            for (Player p : partie.joueursDansLArene()) {
                p.stopSound(SoundCategory.RECORDS);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les bonus
    // ════════════════════════════════════════════════════════════

    private void poserBonus(Bonus b) {
        retirerBonus();
        World w = partie.world();
        double x = arene.debut() + manche.bonusX() + 0.5;
        double z = arene.debut() + manche.bonusZ() + 0.5;
        try {
            bonusTour = 0;
            bonusObjet = w.spawn(new Location(w, x, Piste.SOL + 1.7, z), ItemDisplay.class, d -> {
                d.setItemStack(ItemStack.of(b.icone()));
                d.setBillboard(Display.Billboard.FIXED);
                d.setTransformation(transformationBonus(0));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setGlowing(true);
                d.setPersistent(false);
            });
            bonusTexte = w.spawn(new Location(w, x, Piste.SOL + 3.2, z), TextDisplay.class, d -> {
                d.text(Msg.mm("<" + b.teinte() + "><b>✦ Bonus : " + b.nom() + " ✦"));
                d.setBillboard(Display.Billboard.CENTER);
                d.setSeeThrough(true);
                d.setShadowed(true);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                        new Vector3f(1.5f, 1.5f, 1.5f), new AxisAngle4f()));
                d.setPersistent(false);
            });
            bonusPose = true;
            flash = "<yellow>✦ Un bonus est apparu sur la piste ! <" + b.teinte() + ">" + b.nom();
            flashJusqua = System.currentTimeMillis() + 2_500;
            for (Player p : partie.joueursDansLArene()) {
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.RECORDS, 0.6f, 0.7f);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Block Party : bonus", t);
        }
    }

    /** L'objet du bonus, un quart de tour plus loin à chaque pas, qui monte et descend. */
    private static Transformation transformationBonus(int tour) {
        float t = 1.4f;
        float haut = (float) (0.25 * Math.sin(tour * Math.PI / 2));
        return new Transformation(new Vector3f(0, haut, 0),
                new Quaternionf().rotateY((float) (tour * Math.PI / 2)), new Vector3f(t, t, t), new Quaternionf());
    }

    private void retirerBonus() {
        for (Entity e : new Entity[]{bonusObjet, bonusTexte}) {
            if (e != null && e.isValid()) {
                e.remove();
            }
        }
        bonusObjet = null;
        bonusTexte = null;
        bonusPose = false;
    }

    /** Un joueur en jeu marche sur le bonus : il le ramasse. */
    private void regarderLeBonus() {
        Bonus b = manche.bonus();
        if (!bonusPose || b == null) {
            return;
        }
        double bx = arene.debut() + manche.bonusX() + 0.5;
        double bz = arene.debut() + manche.bonusZ() + 0.5;
        World w = partie.world();
        w.spawnParticle(Particle.HAPPY_VILLAGER, bx, Piste.SOL + 1.4, bz, 2, 0.3, 0.3, 0.3, 0);
        // une colonne de lumière, visible de loin
        for (int k = 0; k < 2; k++) {
            w.spawnParticle(Particle.END_ROD, bx, Piste.SOL + 1 + rng.nextDouble() * 6, bz, 1, 0.05, 0.1, 0.05, 0,
                    null, true);
        }
        // l'objet tourne (un quart de tour toutes les demi-secondes, en douceur)
        if (ticksPhase % 10 == 0 && bonusObjet != null && bonusObjet.isValid()) {
            bonusTour++;
            bonusObjet.setInterpolationDelay(0);
            bonusObjet.setInterpolationDuration(10);
            bonusObjet.setTransformation(transformationBonus(bonusTour));
        }
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p == null || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location l = p.getLocation();
            if (Math.abs(l.getX() - bx) < 0.95 && Math.abs(l.getZ() - bz) < 0.95 && l.getY() >= Piste.SOL + 0.5
                    && l.getY() < Piste.SOL + 3.5) {
                ramasser(p, b);
                return;
            }
        }
    }

    private void ramasser(Player p, Bonus b) {
        retirerBonus();
        bonusPris.merge(p.getUniqueId(), 1, Integer::sum);
        switch (b) {
            case SAUT -> p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, BONUS_TICKS, 1, false, true));
            case VITESSE -> p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, BONUS_TICKS, 1, false, true));
            case DOUBLE_SAUT -> {
                doubleSaut.add(p.getUniqueId());
                p.setAllowFlight(true);
            }
            case GEL -> {
                for (Participant part : partie.participants()) {
                    Player o = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
                    if (o != null && o != p && partie.dansLArene(o) && o.getGameMode() != GameMode.SPECTATOR) {
                        o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, GEL_TICKS, 2, false, true));
                        o.getWorld().spawnParticle(Particle.SNOWFLAKE, o.getLocation().add(0, 1, 0), 20, 0.4, 0.6,
                                0.4, 0.02);
                        o.playSound(o.getLocation(), Sound.BLOCK_GLASS_BREAK, SoundCategory.RECORDS, 0.6f, 1.8f);
                        partie.cadre().msg().actionBar(o, "<#8fd8ff>" + Msg.mini().escapeTags(p.getName())
                                + " t'a gelé !");
                    }
                }
            }
            case SURSIS -> sursis.add(p.getUniqueId());
        }
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.RECORDS, 0.6f, 1.6f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 25, 0.4, 0.6, 0.4, 0.2);
        partie.cadre().msg().title(p, "", "<" + b.teinte() + ">" + b.nom() + " <gray>: " + b.effet(), 0, 40, 10);
        String nom = Msg.mini().escapeTags(p.getName());
        for (Player o : partie.joueursDansLArene()) {
            if (o != p) {
                partie.cadre().msg().send(o, "<gray><white>" + nom + "</white> ramasse le bonus <" + b.teinte() + ">"
                        + b.nom() + "</" + b.teinte() + ">.");
            } else {
                partie.cadre().msg().send(o, "<gray>Bonus <" + b.teinte() + ">" + b.nom() + "</" + b.teinte()
                        + "> : " + b.effet() + ".");
            }
        }
    }

    /** Le double saut du bonus : un bond vers le haut et en avant ; false s'il n'en a pas. */
    boolean doubleSaut(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        if (part == null || !part.enVie() || !partie.dansLArene(p) || p.getGameMode() == GameMode.SPECTATOR
                || phase == Phase.FINIE) {
            return false;
        }
        p.setFlying(false);
        p.setAllowFlight(false);
        if (!doubleSaut.remove(p.getUniqueId())) {
            return false;
        }
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() > 1e-6) {
            dir.normalize().multiply(0.5);
        }
        p.setVelocity(dir.setY(0.9));
        p.setFallDistance(0);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, SoundCategory.PLAYERS, 0.8f, 1.1f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.1, 0), 12, 0.3, 0.05, 0.3, 0.02);
        return true;
    }

    // ════════════════════════════════════════════════════════════
    //  Le cadre
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        if (phase == Phase.DANSE || phase == Phase.RETOUR) {
            afficher(now);
        }
    }

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        noterChute(p.getUniqueId());
        partie.eliminer(p, null, killer);
        return true;
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        Player pl = Bukkit.getPlayer(p.id());
        doubleSaut.remove(p.id());
        sursis.remove(p.id());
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
        noterChute(p.id());
        if (!solo() && phase != Phase.FINIE) {
            flash = "<red>" + Msg.mini().escapeTags(p.nom()) + "</red> <gray>est tombé · <white>"
                    + Classement.enVie(partie.vivants());
            flashJusqua = System.currentTimeMillis() + 2_000;
            // tout de suite pour tous (pendant la chute, rien d'autre n'occupe la barre d'action), sauf pour lui
            for (Player x : partie.joueursDansLArene()) {
                if (!x.getUniqueId().equals(p.id())) {
                    partie.cadre().msg().actionBar(x, flash);
                }
            }
        }
        if (pl != null && partie.dansLArene(pl) && !solo()) {
            partie.cadre().msg().title(pl, "<red>Éliminé !", "<gray>Tu es tombé à la manche " + numero, 0, 40, 10);
        }
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (partie.presents() == 0) {
            return null; // partie désertée : le cadre s'en occupe, rien n'est compté
        }
        if (phase == Phase.FINIE) {
            return resultat;
        }
        // plus qu'un joueur (les autres sont partis) : il gagne
        if (!solo() && partie.presents() == 1) {
            List<String> g = new ArrayList<>();
            for (Participant p : partie.participants()) {
                if (p.statut() != Participant.Statut.PARTI) {
                    g.add(p.nom());
                }
            }
            forfait = !g.isEmpty();
            finirPartie(new Podium.Verdict(g, false, g.isEmpty() ? "Personne ne gagne cette fois."
                    : g.getFirst() + " gagne (les autres sont partis) !"));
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
        Podium.Verdict v = Podium.juger(danseurs(), Math.max(numero, reglages.manches()), reglages.manches(), false);
        if (v == null || v.gagnants().isEmpty()) {
            return Classement.Resultat.sansGagnant(v == null ? "Personne ne gagne cette fois." : v.phrase());
        }
        return Classement.Resultat.equipe(v.gagnants(), v.ensemble(), v.phrase());
    }

    @Override
    public String chute() {
        return "est tombé de la piste";
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        return "<green>●</green> <white>" + TextUtil.count(vivants, "joueur en jeu", "joueurs en jeu");
    }

    @Override
    public boolean spectateurHorsLimite(Location l) {
        return arene.horsLimite(l.getX(), l.getY(), l.getZ());
    }

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case BlockPlaceEvent pl -> pl.setCancelled(true);
            // les blocs de couleur restent dans la barre (pas dans la grille d'artisanat, d'où ils reviendraient
            // plus tard dans l'inventaire avec une couleur périmée)
            case InventoryClickEvent c -> c.setCancelled(true);
            case PlayerInteractEvent i -> {
                if (estBlocDuJeu(i.getItem())) {
                    i.setCancelled(true);
                }
            }
            default -> {
            }
        }
    }

    static boolean estBlocDuJeu(@Nullable ItemStack it) {
        if (it == null || !it.hasItemMeta()) {
            return false;
        }
        return "couleur".equals(it.getItemMeta().getPersistentDataContainer().get(Keys.of(OBJET),
                PersistentDataType.STRING));
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage : barre de boss, barre d'action, heure, tableau
    // ════════════════════════════════════════════════════════════

    private void afficher(long now) {
        String nom;
        float progres = 1f;
        BossBar.Color couleur = BossBar.Color.PINK;
        Couleur c = manche.couleur();
        switch (phase) {
            case DANSE -> nom = "<light_purple>♫ Danse !</light_purple> <gray>· la musique peut s'arrêter à tout"
                    + " moment";
            case ARRET -> {
                long reste = Math.max(0, phaseJusqua - now);
                nom = c.carre() + " <white>Va sur <" + c.texte() + "><b>" + c.nom() + "</b></" + c.texte() + "> "
                        + c.carre() + " <gray>· <white>"
                        + Danse.secondes(reste);
                progres = (float) Math.max(0, Math.min(1, reste / (double) manche.delaiMs()));
                couleur = barre(c);
            }
            case CHUTE -> {
                nom = "<red>Le sol tombe !";
                progres = 0f;
                couleur = BossBar.Color.RED;
            }
            case RETOUR -> nom = "<light_purple>Manche " + numero + "</light_purple> <gray>· le sol revient";
            default -> nom = "<gold>Partie terminée";
        }
        barre.name(Msg.mm(nom));
        barre.progress(progres);
        barre.color(couleur);
        boolean tempsMonde = partie.cadre().tempsDuMonde();
        for (Player p : partie.joueursDansLArene()) {
            if (barreVue.add(p.getUniqueId())) {
                p.showBossBar(barre);
            }
            if (!tempsMonde && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(arene.heure(), false);
            }
            boolean enJeu = enJeu(p);
            if (flash != null && now < flashJusqua && phase != Phase.ARRET) {
                partie.cadre().msg().actionBar(p, flash);
            } else if (phase == Phase.ARRET && enJeu) {
                partie.cadre().msg().actionBar(p, c.carre() + c.carre() + c.carre() + " <" + c.texte() + "><b>"
                        + c.nom() + "</b></" + c.texte() + "> " + c.carre() + c.carre() + c.carre());
            } else if (phase == Phase.ARRET) {
                // les spectateurs : pas de titre (il cacherait la piste), juste la couleur et qui reste
                partie.cadre().msg().actionBar(p, c.carre() + " <" + c.texte() + ">" + c.nom() + "</" + c.texte()
                        + "> " + c.carre() + " <gray>· <white>" + TextUtil.count(partie.vivants(), "joueur debout",
                        "joueurs debout"));
            } else if (phase == Phase.DANSE && !enJeu) {
                partie.cadre().msg().actionBar(p, "<light_purple>♫ Manche " + numero + "</light_purple> <gray>· <white>"
                        + TextUtil.count(partie.vivants(), "joueur debout", "joueurs debout"));
            } else if (phase == Phase.DANSE) {
                partie.cadre().msg().actionBar(p, "<gray>Manche <white>" + numero + "</white> · temps pour trouver"
                        + " la couleur : <white>" + Danse.secondes(manche.delaiMs()) + "</white>"
                        + (doubleSaut.contains(p.getUniqueId()) ? " · <#bfe8ff>double saut prêt" : ""));
            }
        }
        barreSeulementDansLArene();
    }

    /** La barre de boss n'est montrée qu'aux joueurs encore dans l'arène. */
    private void barreSeulementDansLArene() {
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

    private static BossBar.Color barre(Couleur c) {
        return switch (c) {
            case ROUGE, MARRON -> BossBar.Color.RED;
            case BLEU, BLEU_CLAIR, CYAN -> BossBar.Color.BLUE;
            case JAUNE, ORANGE -> BossBar.Color.YELLOW;
            case VERT_CLAIR, VERT -> BossBar.Color.GREEN;
            case VIOLET -> BossBar.Color.PURPLE;
            case ROSE, MAGENTA -> BossBar.Color.PINK;
            default -> BossBar.Color.WHITE;
        };
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        if (phase == Phase.FINIE) {
            return "<gold>Partie terminée";
        }
        return "<#8ec5fc>Manche :</#8ec5fc> <white>" + numero + (solo() ? "" : "/" + reglages.manches());
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        out.add("");
        out.add("<gold>Vitesse :</gold> <white>" + Danse.secondes(manche.delaiMs()));
        out.add("<gold>Couleurs :</gold> <white>" + manche.palette().size() + " <gray>(" + manche.matiere().nom() + ")");
        out.add("<gold>Motif :</gold> <white>" + manche.motif().nom());
        if (partie.participant(viewer.getUniqueId()) != null) {
            out.add("");
            out.add("<#8ec5fc>Manches tenues :</#8ec5fc> <white>" + survecues.getOrDefault(viewer.getUniqueId(), 0));
        }
        return out;
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        if (solo()) {
            int n = survecues.values().stream().mapToInt(Integer::intValue).max().orElse(0);
            return new String[]{"<gold>Entraînement terminé", "<gray>Tu as tenu <white>"
                    + TextUtil.count(n, "manche", "manches")};
        }
        if (forfait && r.gagnants().size() == 1) {
            // « X gagne (les autres sont partis) ! » en entier passerait sous le tableau
            return new String[]{"<gold>" + Msg.mini().escapeTags(r.gagnants().getFirst()) + " gagne !",
                    "<gray>Les autres sont partis"};
        }
        return null;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Participant p = partie.participant(viewer.getUniqueId());
        if (p == null) {
            return null;
        }
        int s = survecues.getOrDefault(p.id(), 0);
        int b = bonusPris.getOrDefault(p.id(), 0);
        int t = tombe.getOrDefault(p.id(), 0);
        String bonus = b == 0 ? "" : " et ramassé " + TextUtil.count(b, "bonus", "bonus");
        String ou = t > 0 ? " Tu es tombé à la manche " + t + "." : "";
        return "<gray>Tu as tenu <white>" + TextUtil.count(s, "manche", "manches") + "</white>" + bonus + "." + ou;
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
        retirerBonus();
        if (compte && !solo()) {
            compterStats();
        }
    }

    /** Les statistiques du Block Party (seulement une vraie partie jouée jusqu'au bout, jamais un entraînement). */
    private void compterStats() {
        try {
            for (Participant part : partie.participants()) {
                UUID id = part.id();
                int s = survecues.getOrDefault(id, 0);
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + BlockParty.ID + ".manches", s);
                fr.leqg.core.stats.Compteurs.max(id, "mj." + BlockParty.ID + ".meilleure-manche", s);
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + BlockParty.ID + ".bonus",
                        bonusPris.getOrDefault(id, 0));
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Block Party : stats", t);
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
        for (Mannequin m : figurants) {
            if (m.isValid()) {
                m.remove();
            }
        }
        figurants.clear();
        for (BlockDisplay d : ampoules.values()) {
            if (d.isValid()) {
                d.remove();
            }
        }
        ampoules.clear();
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
            partie.cadre().msg().send(p, "<gray>Une revanche ? <click:run_command:'/qg rejoindre " + BlockParty.ID
                    + "'><hover:show_text:'<gray>Rejoindre la file du Block Party'><green>[Rejouer au Block Party]"
                    + "</green></hover></click>");
        }
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    Phase phase() {
        return phase;
    }

    int numero() {
        return numero;
    }

    Danse.Manche manche() {
        return manche;
    }

    Arene arene() {
        return arene;
    }
}
