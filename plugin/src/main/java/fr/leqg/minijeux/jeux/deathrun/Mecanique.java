package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.core.Keys;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.Color;
import fr.leqg.core.Msg;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Ce que font les pièges dans le monde (thread principal) : poser et remettre leurs blocs, tirer les flèches, pousser,
 * faire tomber les enclumes, refermer les murs, balancer les pendules. Les états (prêt, en marche…) sont tenus par
 * {@link EtatPieges} ; les coups sont dits au jeu par {@link Cible} (qui sait qui a piégé qui).
 */
final class Mecanique {

    /** Marque des flèches et des blocs qui tombent : le numéro du piège (dans la liste). */
    static final String CLE = "deathrun_piege";

    /** Ce que la mécanique dit au jeu. */
    interface Cible {
        /** Un coureur est dans la zone d'un piège en marche (ou vient d'être touché) : à qui le compter. */
        void touche(Player p, int index);

        /** Un coureur est écrasé (mort sur le coup). */
        void ecrase(Player p, int index);
    }

    /**
     * Un pendule : la tige et la lame (deux affichages), son pivot, son rang dans le piège et le moment où il se met à
     * balancer (-1 : au repos, garé haut au-dessus du mur de gauche, bien visible).
     */
    private static final class Pendule {
        final BlockDisplay tige;
        final BlockDisplay lame;
        final double px;
        final double py;
        final double pz;
        final int rang;
        long debut = -1;

        Pendule(BlockDisplay tige, BlockDisplay lame, double px, double py, double pz, int rang) {
            this.tige = tige;
            this.lame = lame;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.rang = rang;
        }
    }

    /** Longueur des pendules (du pivot au milieu de la lame), amplitude et période. */
    static final double LONGUEUR_PENDULE = 8.0;
    /** Marque des affichages qui restent toute la partie (écriteaux, pendules garés) : le banc les laisse de côté. */
    static final String DECOR = "leqg_deathrun_decor";
    static final double AMPLITUDE = Math.toRadians(58);
    static final long PERIODE_MS = 2400;

    private final World w;
    private final Circuit c;
    private final Cible cible;
    private final Map<String, BlockData> cache = new HashMap<>();
    private final Map<Integer, List<Entity>> entites = new HashMap<>();
    private final Map<Integer, List<Pendule>> pendules = new HashMap<>();
    private final Map<Integer, Integer> etapes = new HashMap<>();
    private final Map<Integer, Long> prochaine = new HashMap<>();
    private final Map<UUID, Long> dernierCoup = new HashMap<>();
    /** Les pièges qui préviennent encore (le moment où ils agissent) et le début de leur action. */
    private final Map<Integer, Long> armes = new HashMap<>();
    private final Map<Integer, Long> debuts = new HashMap<>();
    /** Les étiquettes du pupitre (numéro et nom, à la couleur du voyant) et les numéros dans le couloir. */
    private final Map<Integer, TextDisplay> etiquettes = new HashMap<>();
    private final Map<Integer, TextDisplay> numeros = new HashMap<>();
    private final List<TextDisplay> textes = new ArrayList<>();
    private final SplittableRandom rng;

    Mecanique(World w, Circuit c, long graine, Cible cible) {
        this.w = w;
        this.c = c;
        this.cible = cible;
        this.rng = new SplittableRandom(graine ^ 0xC2B2AE3D27D4EB4FL);
    }

    // ════════════════════════════════════════════════════════════
    //  Blocs
    // ════════════════════════════════════════════════════════════

    private BlockData donnees(String etat) {
        return cache.computeIfAbsent(etat, k -> {
            try {
                return Bukkit.createBlockData(Maquette.norme(k));
            } catch (IllegalArgumentException e) {
                return Bukkit.createBlockData(Maquette.id(Maquette.norme(k)));
            }
        });
    }

    private void poser(int x, int y, int z, String etat) {
        Block b = w.getBlockAt(x, y, z);
        BlockData d = donnees(etat);
        if (!b.getBlockData().equals(d)) {
            b.setBlockData(d, false);
        }
    }

    /** Remet un bloc tel que la carte l'a dessiné. */
    void remettre(int x, int y, int z) {
        String e = c.maquette().etat(x, y, z);
        Block b = w.getBlockAt(x, y, z);
        if (e == null) {
            if (!b.getType().isAir()) {
                b.setType(Material.AIR, false);
            }
            return;
        }
        poser(x, y, z, e);
    }

    /** La couleur des voyants (pupitre, murs du couloir). */
    void voyants(Piege p, EtatPieges.Etat e) {
        for (Bloc v : p.voyants()) {
            poser(v.x(), v.y(), v.z(), EtatPieges.voyant(e));
        }
        TextDisplay t = etiquettes.get(p.numero() - 1);
        if (t != null && t.isValid()) {
            t.text(Msg.mm(etiquette(p, e)));
        }
        TextDisplay n = numeros.get(p.numero() - 1);
        if (n != null && n.isValid()) {
            n.text(Msg.mm(couleur(e) + "<bold>" + p.numero()));
        }
    }

    static String couleur(EtatPieges.Etat e) {
        return switch (e) {
            case PRET -> "<green>";
            case ACTIF -> "<gold>";
            case RECHARGE -> "<red>";
            case EPUISE -> "<dark_gray>";
        };
    }

    /** Le texte du pupitre : « 3 · Les flèches », à la couleur du voyant. */
    static String etiquette(Piege p, EtatPieges.Etat e) {
        return couleur(e) + "<bold>" + p.numero() + "</bold> · " + Msg.mini().escapeTags(p.nom());
    }

    private TextDisplay texte(Location at, String txt, float taille, float portee) {
        TextDisplay t = w.spawn(at, TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.addScoreboardTag(DECOR);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(150, 10, 10, 14));
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(portee);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(taille, taille, taille), new Quaternionf()));
        });
        t.text(Msg.mm(txt));
        textes.add(t);
        return t;
    }

    /**
     * Les écriteaux (une fois par partie) : au pupitre de chaque piège, son numéro et son nom (à la couleur du voyant)
     * ; dans le couloir, son numéro au-dessus du voyant du mur ; « Départ » au-dessus de la herse.
     */
    void poserEtiquettes() {
        if (!textes.isEmpty()) {
            return;
        }
        for (int i = 0; i < c.pieges().size(); i++) {
            Piege p = c.pieges().get(i);
            Bloc b = p.bouton();
            etiquettes.put(i, texte(new Location(w, b.x() + 0.5, b.y() + 0.45, b.z() + 0.35),
                    etiquette(p, EtatPieges.Etat.PRET), 0.42f, 0.12f));
            Bloc v = p.voyants().get(1);
            numeros.put(i, texte(new Location(w, v.x() + 0.5, v.y() + 1.35, v.z() + 1.15),
                    "<green><bold>" + p.numero(), 0.9f, 0.4f));
        }
        texte(new Location(w, -0.35, Parcours.BASE + 7.35, 0.5),
                "<gold><bold>DÉPART</bold></gold>\n<gray>" + Msg.mini().escapeTags(c.carte().nom()), 1.1f, 0.4f);
        texte(new Location(w, c.xArrivee() + 0.5, c.solA(c.xArrivee()) + 5.6, 0.5), "<gold><bold>ARRIVÉE", 1.0f,
                0.5f);
    }

    /** Les écriteaux disparaissent (fin de partie). */
    void retirerEtiquettes() {
        textes.forEach(TextDisplay::remove);
        textes.clear();
        etiquettes.clear();
        numeros.clear();
    }

    // ════════════════════════════════════════════════════════════
    //  Déclencher, remettre
    // ════════════════════════════════════════════════════════════

    /**
     * Déclenche un piège : il prévient d'abord ({@code avertissement} ms : cliquetis, fumée, voyant orange), puis agit
     * (dans {@link #tick}) ; sans avertissement, il agit tout de suite.
     */
    void declencher(int i, long now, long avertissement) {
        if (avertissement <= 0) {
            agir(i, now);
            return;
        }
        armes.put(i, now + avertissement);
        avertir(i);
    }

    /** Le signe qui annonce le piège : un cliquetis, un grondement et de la fumée sur toute la zone. */
    private void avertir(int i) {
        Piege p = c.pieges().get(i);
        Location mid = new Location(w, p.milieu(), p.sol() + 1.2, 0.5);
        w.playSound(mid, Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.4f, 0.6f);
        w.playSound(mid, Sound.BLOCK_PISTON_EXTEND, 0.7f, 0.5f);
        switch (p.type().mecanisme()) {
            case CHUTE -> w.spawnParticle(Particle.FALLING_DUST, mid.clone().add(0, 6, 0), 50, p.longueur() / 2.0, 0.1,
                    2.5, donnees("gravel"));
            case PENDULE -> w.playSound(mid.clone().add(0, 6, 0), Sound.BLOCK_CHAIN_PLACE, 1.4f, 0.5f);
            default -> w.spawnParticle(Particle.LARGE_SMOKE, mid, 30, p.longueur() / 2.0, 0.15, 2.3, 0.01);
        }
    }

    /** Le piège agit. */
    private void agir(int i, long now) {
        debuts.put(i, now);
        Piege p = c.pieges().get(i);
        Location mid = new Location(w, p.milieu(), p.sol() + 2, 0.5);
        switch (p.type().mecanisme()) {
            case OUVERTURE -> {
                for (Bloc b : p.blocs()) {
                    poser(b.x(), b.y(), b.z(), b.etat());
                }
                w.playSound(mid, p.type() == TypePiege.TRAPPES ? Sound.BLOCK_WOODEN_TRAPDOOR_OPEN
                        : Sound.BLOCK_GLASS_BREAK, 1.2f, 0.7f);
                w.spawnParticle(Particle.BLOCK, mid.clone().add(0, -1.5, 0), 40, p.longueur() / 2.0, 0.2, 2.5,
                        donnees(p.type() == TypePiege.TRAPPES ? "spruce_planks" : "stone"));
            }
            case PROJECTILES -> w.playSound(mid, Sound.BLOCK_DISPENSER_LAUNCH, 1f, 0.8f);
            case POUSSEE -> {
                if (p.type() == TypePiege.PISTONS) {
                    for (Bloc s : p.sources()) {
                        poser(s.x(), s.y(), s.z(), s.etat().replace("extended=false", "extended=true"));
                    }
                    for (Bloc b : p.blocs()) {
                        poser(b.x(), b.y(), b.z(), b.etat());
                    }
                    w.playSound(mid, Sound.BLOCK_PISTON_EXTEND, 1.2f, 0.8f);
                } else {
                    w.playSound(mid, p.type() == TypePiege.VAPEUR ? Sound.BLOCK_FIRE_EXTINGUISH
                            : Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.7f);
                }
            }
            case REMPLISSAGE -> {
                for (Bloc b : p.blocs()) {
                    poser(b.x(), b.y(), b.z(), b.etat());
                }
                for (Bloc s : p.sources()) {
                    // les braseros s'allument
                    poser(s.x(), s.y(), s.z(), s.etat().replace("lit=false", "lit=true"));
                }
                w.playSound(mid, switch (p.type()) {
                    case FEU -> Sound.ITEM_FIRECHARGE_USE;
                    case CONGERE -> Sound.BLOCK_POWDER_SNOW_PLACE;
                    default -> Sound.ENTITY_SPIDER_AMBIENT;
                }, 1.2f, 0.8f);
            }
            case GLISSADE -> {
                for (Bloc b : p.blocs()) {
                    poser(b.x(), b.y(), b.z(), b.etat());
                }
                w.playSound(mid, Sound.BLOCK_GLASS_PLACE, 1.2f, 0.6f);
                w.playSound(mid, Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.2f);
            }
            case CHUTE -> {
                // un craquement, de la poussière : on a une demi-seconde pour comprendre
                w.playSound(mid.clone().add(0, 5, 0), Sound.BLOCK_GRAVEL_BREAK, 1.4f, 0.6f);
                w.spawnParticle(Particle.FALLING_DUST, mid.clone().add(0, 5.5, 0), 40, p.longueur() / 2.0, 0.1, 2.5,
                        donnees("gravel"));
                prochaine.put(i, now + 450);
            }
            case ECRASEMENT -> {
                etapes.put(i, 0);
                prochaine.put(i, now + (p.type() == TypePiege.PRESSE ? 300 : 400));
                w.playSound(mid, p.type() == TypePiege.PRESSE ? Sound.BLOCK_ANVIL_LAND : Sound.BLOCK_PISTON_EXTEND,
                        1.2f, 0.5f);
                w.spawnParticle(Particle.FALLING_DUST, mid.clone().add(0, 3, 0), 30, p.longueur() / 2.0, 0.5, 2.5,
                        donnees("gravel"));
            }
            case PENDULE -> lancerPendules(i, p, now);
        }
    }

    /** Remet un piège au repos : ses blocs comme dessinés, ses flèches, ses blocs qui tombent, ses pendules. */
    void remettre(int i) {
        Piege p = c.pieges().get(i);
        for (Bloc b : p.blocs()) {
            remettre(b.x(), b.y(), b.z());
        }
        for (Bloc s : p.sources()) {
            remettre(s.x(), s.y(), s.z());
        }
        List<Entity> l = entites.remove(i);
        if (l != null) {
            l.forEach(Entity::remove);
        }
        if (p.type() == TypePiege.PENDULE) {
            garer(i, p);
        }
        etapes.remove(i);
        prochaine.remove(i);
        armes.remove(i);
        debuts.remove(i);
        if (p.type().mecanisme() == TypePiege.Mecanisme.POUSSEE && p.type() == TypePiege.PISTONS) {
            w.playSound(new Location(w, p.milieu(), p.sol() + 2, -2), Sound.BLOCK_PISTON_CONTRACT, 0.8f, 0.9f);
        }
        if (p.type().mecanisme() == TypePiege.Mecanisme.ECRASEMENT) {
            w.playSound(new Location(w, p.milieu(), p.sol() + 3, 0.5), Sound.BLOCK_PISTON_CONTRACT, 1f, 0.6f);
        }
    }

    /** Tout au repos (début de manche, fin de partie). */
    void toutRemettre() {
        for (int i = 0; i < c.pieges().size(); i++) {
            remettre(i);
            voyants(c.pieges().get(i), EtatPieges.Etat.PRET);
        }
        dernierCoup.clear();
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick
    // ════════════════════════════════════════════════════════════

    /**
     * Les pièges en marche agissent.
     *
     * @param etat     l'état des pièges
     * @param coureurs les coureurs en course dans l'arène
     */
    void tick(EtatPieges etat, List<Player> coureurs, long now) {
        for (int i = 0; i < c.pieges().size(); i++) {
            if (!etat.actif(i)) {
                continue;
            }
            Piege p = c.pieges().get(i);
            Long arme = armes.get(i);
            if (arme != null) {
                if (now < arme) {
                    continue; // il prévient encore
                }
                armes.remove(i);
                agir(i, now);
            }
            long depuis = now - debuts.getOrDefault(i, etat.depuis(i));
            List<Player> dedans = new ArrayList<>();
            for (Player pl : coureurs) {
                Location l = pl.getLocation();
                if (p.dedans(l.getX(), l.getY(), l.getZ())) {
                    dedans.add(pl);
                    cible.touche(pl, i);
                }
            }
            switch (p.type().mecanisme()) {
                case PROJECTILES -> tirer(i, p, depuis);
                case POUSSEE -> pousser(p, dedans, depuis);
                case REMPLISSAGE -> {
                    if (p.type() == TypePiege.FEU) {
                        bruler(i, p, dedans, now);
                    }
                }
                case GLISSADE -> {
                    for (Player pl : dedans) {
                        Vector v = pl.getVelocity();
                        if (v.getZ() < 0.18) {
                            pl.setVelocity(v.setZ(Math.min(0.18, v.getZ() + 0.06)));
                        }
                    }
                    if (depuis % 200 < 50) {
                        w.spawnParticle(Particle.SNOWFLAKE, new Location(w, p.milieu(), p.sol() + 1.5, -3), 10,
                                p.longueur() / 2.0, 0.6, 0.2, 0.05);
                    }
                }
                case CHUTE -> chute(i, p, now);
                case ECRASEMENT -> ecraser(i, p, coureurs, now);
                case PENDULE -> balancer(i, coureurs, now);
                case OUVERTURE -> {
                }
            }
        }
        // les blocs qui tombent touchent ceux qui sont dessous
        for (Map.Entry<Integer, List<Entity>> e : entites.entrySet()) {
            for (Entity en : new ArrayList<>(e.getValue())) {
                if (!en.isValid()) {
                    e.getValue().remove(en);
                    continue;
                }
                if (en instanceof FallingBlock fb) {
                    Location fl = fb.getLocation();
                    for (Player pl : coureurs) {
                        Location l = pl.getLocation();
                        if (Math.abs(l.getX() - fl.getX()) < 0.8 && Math.abs(l.getZ() - fl.getZ()) < 0.8
                                && fl.getY() < l.getY() + 1.9 && fl.getY() > l.getY() - 0.2) {
                            cible.touche(pl, e.getKey());
                            w.playSound(l, Sound.BLOCK_ANVIL_LAND, 0.8f, 1.3f);
                            w.spawnParticle(Particle.BLOCK, fl, 20, 0.3, 0.3, 0.3, fb.getBlockData());
                            fb.remove();
                            pl.damage(degatsChute(c.pieges().get(e.getKey()).type()));
                            break;
                        }
                    }
                    if (fb.isValid() && (fb.getTicksLived() > 80 || fb.getLocation().getY() < c.solA(fl.getX()) - 2)) {
                        fb.remove();
                    }
                } else if (en.getTicksLived() > 50) {
                    en.remove(); // les flèches plantées
                }
            }
        }
    }

    static double degatsChute(TypePiege t) {
        return switch (t) {
            case ENCLUMES -> 9;
            case STALACTITES -> 8;
            default -> 6;
        };
    }

    private void tirer(int i, Piege p, long depuis) {
        if (depuis < 150 || depuis / 120 == (depuis - 50) / 120) {
            return; // au plus une flèche par piège à chaque passage, espacées de 120 ms
        }
        List<Bloc> s = p.sources();
        Bloc src = s.get(rng.nextInt(s.size()));
        Location at = new Location(w, src.x() + 0.5, src.y() + 0.5, src.z() + 1.25);
        Arrow a = w.spawnArrow(at, new Vector(0, 0.04, 1), 1.5f, 3f);
        a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        a.setDamage(1.6);
        a.setPersistent(false);
        a.getPersistentDataContainer().set(Keys.of(CLE), PersistentDataType.INTEGER, i);
        entites.computeIfAbsent(i, k -> new ArrayList<>()).add(a);
        w.playSound(at, Sound.ENTITY_ARROW_SHOOT, 0.6f, 1.2f);
    }

    private void pousser(Piege p, List<Player> dedans, long depuis) {
        if (p.type() == TypePiege.PISTONS) {
            if (depuis < 100) {
                for (Player pl : dedans) {
                    if (pl.getLocation().getZ() < 0.5) {
                        pl.setVelocity(new Vector(pl.getVelocity().getX() * 0.3, 0.42, 1.25));
                    }
                }
            }
            return;
        }
        boolean vapeur = p.type() == TypePiege.VAPEUR;
        for (Player pl : dedans) {
            Vector v = pl.getVelocity();
            if (v.getZ() < 0.3) {
                pl.setVelocity(v.setZ(Math.min(0.3, v.getZ() + 0.16)));
            }
        }
        if (depuis % 100 < 50) {
            for (Bloc s : p.sources()) {
                w.spawnParticle(vapeur ? Particle.CLOUD : Particle.GUST, s.x() + 0.5, s.y() + 0.5, s.z() + 1.2,
                        vapeur ? 6 : 1, 0.1, 0.25, 0.1, vapeur ? 0.25 : 0);
            }
        }
    }

    private void bruler(int i, Piege p, List<Player> dedans, long now) {
        for (Player pl : dedans) {
            Long d = dernierCoup.get(pl.getUniqueId());
            if (d != null && now - d < 400) {
                continue;
            }
            if (pl.getLocation().getY() < p.sol() + 2.2) {
                dernierCoup.put(pl.getUniqueId(), now);
                pl.setFireTicks(Math.max(pl.getFireTicks(), 30));
                pl.damage(3.5);
                cible.touche(pl, i);
            }
        }
    }

    private void chute(int i, Piege p, long now) {
        Long next = prochaine.get(i);
        if (next == null || now < next) {
            return;
        }
        prochaine.put(i, now + 160);
        String quoi = switch (p.type()) {
            case ENCLUMES -> c.carte() == CarteDeathRun.USINE ? (rng.nextBoolean() ? "barrel[facing=up,open=false]"
                    : "spruce_planks") : "anvil[facing=north]";
            case STALACTITES -> rng.nextBoolean() ? "packed_ice" : "ice";
            default -> rng.nextBoolean() ? "gravel" : "sand";
        };
        for (int k = 0; k < 2; k++) {
            int x = p.x1() + rng.nextInt(p.longueur());
            int z = -Parcours.LARGE + rng.nextInt(2 * Parcours.LARGE + 1);
            Location at = new Location(w, x + 0.5, p.sol() + 7.0, z + 0.5);
            FallingBlock fb = w.spawn(at, FallingBlock.class, f -> {
                f.setBlockData(donnees(quoi));
                f.setDropItem(false);
                f.setHurtEntities(false);
                f.setCancelDrop(true);
                f.setPersistent(false);
                f.getPersistentDataContainer().set(Keys.of(CLE), PersistentDataType.INTEGER, i);
            });
            entites.computeIfAbsent(i, kk -> new ArrayList<>()).add(fb);
        }
    }

    private void ecraser(int i, Piege p, List<Player> coureurs, long now) {
        Long next = prochaine.get(i);
        Integer etape = etapes.get(i);
        if (next == null || etape == null || now < next || etape >= p.etapes()) {
            return;
        }
        long pas = p.type().ecraseApresMs() / 3;
        prochaine.put(i, next + pas);
        etapes.put(i, etape + 1);
        boolean presse = p.type() == TypePiege.PRESSE;
        List<Bloc> poses = new ArrayList<>();
        for (Bloc b : p.blocs()) {
            if (p.etape(b) == etape) {
                poser(b.x(), b.y(), b.z(), b.etat());
                poses.add(b);
            }
        }
        w.playSound(new Location(w, p.milieu(), p.sol() + 3, 0.5), presse ? Sound.BLOCK_PISTON_EXTEND
                : Sound.BLOCK_STONE_PLACE, 1f, 0.5f + etape * 0.1f);
        for (Player pl : coureurs) {
            Location l = pl.getLocation();
            for (Bloc b : poses) {
                if (touche(l, b)) {
                    if (presse || etape >= 3) {
                        cible.ecrase(pl, i);
                    } else {
                        // le mur arrive : il pousse vers le milieu (on n'est écrasé qu'à la fin)
                        double z = b.z() > 0 ? b.z() - 0.31 : b.z() + 1.31;
                        Location to = l.clone();
                        to.setZ(z);
                        pl.teleport(to);
                    }
                    break;
                }
            }
        }
    }

    /** Un bloc touche-t-il le corps d'un joueur (pieds à {@code l}) ? */
    static boolean touche(Location l, Bloc b) {
        return l.getX() + 0.3 > b.x() && l.getX() - 0.3 < b.x() + 1 && l.getZ() + 0.3 > b.z()
                && l.getZ() - 0.3 < b.z() + 1 && l.getY() + 1.8 > b.y() && l.getY() < b.y() + 1;
    }

    // ════════════════════════════════════════════════════════════
    //  Les pendules
    // ════════════════════════════════════════════════════════════

    /** Les pendules d'un piège, au repos : garés haut au-dessus du mur de gauche (créés la première fois). */
    private void garer(int i, Piege p) {
        List<Pendule> l = pendules.get(i);
        if (l == null) {
            l = new ArrayList<>();
            int rang = 0;
            for (Bloc s : p.sources()) {
                double px = s.x() + 0.5;
                double py = s.y() - 0.5;
                double pz = 0.5;
                Location at = new Location(w, px, py, pz);
                BlockDisplay tige = w.spawn(at, BlockDisplay.class, d -> {
                    d.setBlock(donnees("iron_chain[axis=y,waterlogged=false]"));
                    d.setPersistent(false);
                    d.addScoreboardTag(DECOR);
                    d.setViewRange(3f);
                });
                BlockDisplay lame = w.spawn(at, BlockDisplay.class, d -> {
                    d.setBlock(donnees(c.carte() == CarteDeathRun.GLACE ? "packed_ice" : "iron_block"));
                    d.setPersistent(false);
                    d.addScoreboardTag(DECOR);
                    d.setViewRange(3f);
                    d.setBrightness(new Display.Brightness(12, 12));
                });
                l.add(new Pendule(tige, lame, px, py, pz, rang++));
            }
            pendules.put(i, l);
            for (Pendule pe : l) {
                placer(pe, AMPLITUDE, false);
            }
            return;
        }
        for (Pendule pe : l) {
            pe.debut = -1;
            placer(pe, AMPLITUDE, true);
            // le retour au repos se voit (un demi-temps)
            pe.tige.setInterpolationDuration(10);
            pe.lame.setInterpolationDuration(10);
        }
    }

    private void lancerPendules(int i, Piege p, long now) {
        if (!pendules.containsKey(i)) {
            garer(i, p);
        }
        for (Pendule pe : pendules.get(i)) {
            // le premier part tout de suite, le second une demi-période plus tard : ils ne passent pas ensemble
            pe.debut = now + pe.rang * PERIODE_MS / 2;
        }
        w.playSound(new Location(w, p.milieu(), p.sol() + 6, 0.5), Sound.ITEM_TRIDENT_RIPTIDE_1, 1f, 0.6f);
    }

    /** L'angle d'un pendule : garé à l'amplitude, puis il balance (il part du repos, sans à-coup). */
    static double angle(long debut, long now) {
        if (debut < 0 || now < debut) {
            return AMPLITUDE;
        }
        return AMPLITUDE * Math.cos(2 * Math.PI * ((now - debut) % PERIODE_MS) / PERIODE_MS);
    }

    private void placer(Pendule pe, double a, boolean doux) {
        Quaternionf q = new Quaternionf().rotationX((float) a);
        float r = (float) LONGUEUR_PENDULE;
        Vector3f ot = new Vector3f(-0.5f, -(r - 0.8f), -0.5f);
        Vector3f st = new Vector3f(1f, r - 0.8f, 1f);
        pe.tige.setTransformation(new Transformation(q.transform(new Vector3f(ot)), new Quaternionf(q), st,
                new Quaternionf()));
        Vector3f ol = new Vector3f(-0.15f, -(r + 0.75f), -1.0f);
        Vector3f sl = new Vector3f(0.3f, 1.5f, 2.0f);
        pe.lame.setTransformation(new Transformation(q.transform(new Vector3f(ol)), new Quaternionf(q), sl,
                new Quaternionf()));
        if (doux) {
            pe.tige.setInterpolationDelay(0);
            pe.tige.setInterpolationDuration(1);
            pe.lame.setInterpolationDelay(0);
            pe.lame.setInterpolationDuration(1);
        }
    }

    private void balancer(int i, List<Player> coureurs, long now) {
        List<Pendule> l = pendules.get(i);
        if (l == null) {
            return;
        }
        for (Pendule pe : l) {
            if (pe.debut < 0 || now < pe.debut) {
                continue; // encore garé
            }
            double a = angle(pe.debut, now);
            placer(pe, a, true);
            // le milieu de la lame : rotation de (0, -r, 0) autour de x
            double yb = pe.py - LONGUEUR_PENDULE * Math.cos(a);
            double zb = pe.pz - LONGUEUR_PENDULE * Math.sin(a);
            // l'angle croît quand le sinus de la phase est négatif (a = A cos)
            double va = -Math.sin(2 * Math.PI * ((now - pe.debut) % PERIODE_MS) / (double) PERIODE_MS);
            for (Player pl : coureurs) {
                Location lo = pl.getLocation();
                if (Math.abs(lo.getX() - pe.px) < 0.55 && Math.abs(lo.getZ() - zb) < 1.3
                        && yb - 0.75 < lo.getY() + 1.8 && yb + 0.75 > lo.getY()) {
                    Long d = dernierCoup.get(pl.getUniqueId());
                    if (d != null && now - d < 700) {
                        continue;
                    }
                    dernierCoup.put(pl.getUniqueId(), now);
                    cible.touche(pl, i);
                    // la lame va vers les z négatifs quand l'angle croît (z = -r sin a)
                    double sens = va > 0 ? -1 : 1;
                    pl.setVelocity(new Vector(0, 0.45, sens * 1.15));
                    pl.damage(5);
                    w.playSound(lo, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f);
                }
            }
        }
    }

    /** Le piège de cette flèche ou de ce bloc qui tombe, ou -1. */
    static int piegeDe(Entity e) {
        Integer i = e.getPersistentDataContainer().get(Keys.of(CLE), PersistentDataType.INTEGER);
        return i == null ? -1 : i;
    }

    /** Tout ce que la mécanique a fait apparaître disparaît (fin de partie). */
    void vider() {
        for (List<Entity> l : entites.values()) {
            l.forEach(Entity::remove);
        }
        entites.clear();
        for (List<Pendule> l : pendules.values()) {
            for (Pendule pe : l) {
                pe.tige.remove();
                pe.lame.remove();
            }
        }
        pendules.clear();
        armes.clear();
        debuts.clear();
    }
}
