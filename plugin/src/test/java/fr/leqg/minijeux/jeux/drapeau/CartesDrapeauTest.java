package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les cartes de la Capture du drapeau : de vrais blocs, une symétrie parfaite (les deux équipes ont exactement la
 * même carte), les couleurs de chaque côté, des balises dont le faisceau monte jusqu'au ciel, des points de
 * réapparition libres, de l'eau qui ne coule pas, un mur invisible tout autour, et surtout : on peut aller à pied
 * d'un drapeau à l'autre, et par chacun des chemins prévus.
 */
class CartesDrapeauTest {

    static final List<PlanDrapeau> TOUTES = new ArrayList<>();

    static {
        for (long g : new long[]{7, 42, -99, 20261205}) {
            for (CarteDrapeau c : CarteDrapeau.values()) {
                TOUTES.add(c.dessiner(g));
            }
        }
    }

    private static final Set<String> COULEURS_EQUIPE = Set.of("banner", "wall_banner", "stained_glass",
            "glazed_terracotta", "carpet", "concrete", "wool", "terracotta");

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (PlanDrapeau d : TOUTES) {
            for (String etat : d.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                assertFalse(etat.contains("{"), d.carte().nom() + " : repère pas remplacé : " + etat);
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, d.carte().nom() + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("[") && (m.data == org.bukkit.block.data.BlockData.class
                                || !org.bukkit.block.data.BlockData.class.isAssignableFrom(m.data)),
                        d.carte().nom() + " : propriétés sur un bloc qui n'en a pas : " + etat);
                String id = Maquette.id(etat);
                assertFalse(id.equals("minecraft:fire") || id.equals("minecraft:tnt") || id.equals("minecraft:lava"),
                        d.carte().nom() + " : " + etat);
            }
        }
    }

    private static String neutre(String etat) {
        String e = etat.replace("minecraft:red_", "minecraft:EQ_").replace("minecraft:blue_", "minecraft:EQ_");
        int i = e.indexOf('[');
        if (i < 0) {
            return e;
        }
        java.util.TreeSet<String> props = new java.util.TreeSet<>(List.of(e.substring(i + 1, e.length() - 1).split(",")));
        return e.substring(0, i) + props;
    }

    @Test
    void lesDeuxMoitiesSontLaMemeCarteTourneeDUnDemiTour() {
        for (PlanDrapeau d : TOUTES) {
            Maquette m = d.maquette();
            List<String> fautes = new ArrayList<>();
            m.pourChaque((x, y, z, e) -> {
                String autre = m.etat(Symetrie.x(x), y, Symetrie.z(z));
                if (autre == null || !neutre(Symetrie.tourner(e)).equals(neutre(autre))) {
                    if (fautes.size() < 5) {
                        fautes.add(x + " " + y + " " + z + " " + e + " ↔ " + autre);
                    }
                }
            });
            assertTrue(fautes.isEmpty(), d.carte().nom() + " : " + fautes);
            assertEquals(Symetrie.x(m.minX()), m.maxX(), d.carte().nom());
            assertEquals(Symetrie.z(m.minZ()), m.maxZ(), d.carte().nom());
        }
    }

    @Test
    void chaqueEquipeASesCouleursDeSonCote() {
        for (PlanDrapeau d : TOUTES) {
            d.maquette().pourChaque((x, y, z, e) -> {
                String id = Maquette.id(e).replace("minecraft:", "");
                String mauvais = x < 0 ? "blue_" : "red_";
                if (id.startsWith(mauvais) && COULEURS_EQUIPE.contains(id.substring(mauvais.length()))
                        && !id.equals("red_terracotta")) {
                    throw new AssertionError(d.carte().nom() + " : " + e + " en " + x + " " + y + " " + z);
                }
            });
            // et chaque drapeau est à la couleur de son équipe
            for (PlanDrapeau.Base b : d.bases()) {
                String banniere = d.maquette().id(b.socle().x(), b.socle().y(), b.socle().z());
                assertEquals("minecraft:" + (b.equipe().name().equals("ROUGE") ? "red" : "blue") + "_banner", banniere,
                        d.carte().nom());
            }
        }
    }

    @Test
    void lesBalisesVoientLeCiel() {
        for (PlanDrapeau d : TOUTES) {
            Maquette m = d.maquette();
            for (PlanDrapeau.Base b : d.bases()) {
                PlanDrapeau.Bloc s = b.socle();
                PlanDrapeau.Bloc k = b.balise();
                assertEquals("minecraft:beacon", m.id(k.x(), k.y(), k.z()), d.carte().nom());
                assertEquals(s.x(), k.x());
                assertEquals(s.z(), k.z());
                assertEquals(s.y() - 3, k.y());
                // la pyramide de fer
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        assertEquals("minecraft:iron_block", m.id(k.x() + dx, k.y() - 1, k.z() + dz), d.carte().nom());
                    }
                }
                assertTrue(m.id(s.x(), s.y() - 1, s.z()).endsWith("_stained_glass"), d.carte().nom());
                assertTrue(m.id(s.x(), s.y() - 2, s.z()).endsWith("_stained_glass"), d.carte().nom());
                for (int y = s.y() + 1; y <= 319; y++) {
                    assertTrue(m.vide(s.x(), y, s.z()), d.carte().nom() + " : faisceau coupé en " + y + " par "
                            + m.id(s.x(), y, s.z()));
                }
                // de la place autour du drapeau (sur l'estrade, on se tient un bloc sous la bannière)
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx != 0 || dz != 0) {
                            for (int y = s.y() - 1; y <= s.y() + 1; y++) {
                                assertTrue(m.vide(s.x() + dx, y, s.z() + dz), d.carte().nom()
                                        + " : pas de place à côté du drapeau");
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void lesPointsDeReapparitionSontLibresEtDansLaZoneDeDepart() {
        for (PlanDrapeau d : TOUTES) {
            Maquette m = d.maquette();
            for (PlanDrapeau.Base b : d.bases()) {
                Set<String> vus = new HashSet<>();
                for (PlanArene.Point p : b.apparitions()) {
                    int x = (int) Math.floor(p.x());
                    int y = (int) Math.floor(p.y());
                    int z = (int) Math.floor(p.z());
                    String ou = d.carte().nom() + " " + b.equipe() + " " + x + " " + y + " " + z;
                    assertTrue(vus.add(x + " " + z), ou + " : deux fois le même point");
                    assertTrue(Marche.passe(m.id(x, y, z)) && Marche.passe(m.id(x, y + 1, z)), ou + " : occupé par "
                            + m.id(x, y, z) + " / " + m.id(x, y + 1, z));
                    assertTrue(Marche.porte(m.id(x, y - 1, z)), ou + " : rien sous les pieds : " + m.id(x, y - 1, z));
                    assertTrue(b.depart().contient(p.x(), p.y(), p.z()), ou + " : hors de la zone de départ");
                    assertTrue(d.limite().contient(x, y, z), ou);
                }
                // le point d'attente des morts : au-dessus de la base, dans le vide
                PlanArene.Point a = b.attente();
                assertTrue(m.vide((int) Math.floor(a.x()), (int) Math.floor(a.y()), (int) Math.floor(a.z())));
                // le socle n'est pas dans la zone de départ (on ne s'y protège pas)
                assertFalse(b.depart().contient(b.socle().x(), b.socle().y(), b.socle().z()));
            }
            assertTrue(d.bases().get(0).socle().x() < 0 && d.bases().get(1).socle().x() >= 0);
        }
    }

    @Test
    void lEauNeCoulePas() {
        for (PlanDrapeau d : TOUTES) {
            Maquette m = d.maquette();
            m.pourChaque((x, y, z, e) -> {
                if (!Maquette.id(e).equals("minecraft:water")) {
                    return;
                }
                for (int[] v : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}}) {
                    if (m.vide(x + v[0], y + v[1], z + v[2])) {
                        throw new AssertionError(d.carte().nom() + " : l'eau coule en " + (x + v[0]) + " "
                                + (y + v[1]) + " " + (z + v[2]));
                    }
                }
            });
        }
    }

    @Test
    void unMurInvisibleFaitLeTour() {
        for (PlanDrapeau d : TOUTES) {
            Maquette m = d.maquette();
            PlanDrapeau.Zone l = d.limite();
            for (int y = l.y1() + 10; y <= l.y2(); y += 7) {
                for (int x = l.x1(); x <= l.x2(); x += 3) {
                    assertEquals("minecraft:barrier", m.id(x, y, l.z1()), d.carte().nom() + " " + x + " " + y);
                    assertEquals("minecraft:barrier", m.id(x, y, l.z2()), d.carte().nom() + " " + x + " " + y);
                }
                for (int z = l.z1(); z <= l.z2(); z += 3) {
                    assertEquals("minecraft:barrier", m.id(l.x1(), y, z), d.carte().nom());
                    assertEquals("minecraft:barrier", m.id(l.x2(), y, z), d.carte().nom());
                }
            }
            assertTrue(d.yPoseMax() < l.y2() && d.yPoseMin() > l.y1(), d.carte().nom());
            assertTrue(d.bordure() / 2 > Math.max(l.x2(), l.z2()), d.carte().nom());
        }
    }

    @Test
    void onVaAPiedDUnDrapeauALAutreEtParChaqueChemin() {
        for (PlanDrapeau d : TOUTES) {
            Marche marche = new Marche(d);
            PlanDrapeau.Bloc r = d.bases().get(0).socle();
            PlanDrapeau.Bloc b = d.bases().get(1).socle();
            BitSet vus = marche.depuis(r.x() + 1, r.y() - 1, r.z());
            assertTrue(marche.atteint(vus, b.x() - 1, b.y() - 1, b.z()) || marche.atteint(vus, b.x() + 1, b.y() - 1, b.z()),
                    d.carte().nom() + " : on ne va pas d'un drapeau à l'autre");
            for (PlanDrapeau.Bloc c : d.chemins()) {
                assertTrue(marche.atteint(vus, c.x(), c.y(), c.z()), d.carte().nom() + " : chemin " + c + " injoignable ("
                        + marche.m.id(c.x(), c.y() - 1, c.z()) + " / " + marche.m.id(c.x(), c.y(), c.z()) + ")");
                PlanDrapeau.Bloc t = c.tourne();
                assertTrue(marche.atteint(vus, t.x(), t.y(), t.z()), d.carte().nom() + " : chemin " + t + " injoignable");
            }
            // depuis chaque point de réapparition, on atteint son drapeau
            for (PlanDrapeau.Base base : d.bases()) {
                PlanArene.Point p = base.apparitions().get(0);
                BitSet v = marche.depuis((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
                PlanDrapeau.Bloc s = base.socle();
                assertTrue(marche.atteint(v, s.x() + 1, s.y() - 1, s.z()) || marche.atteint(v, s.x() - 1, s.y() - 1, s.z()),
                        d.carte().nom() + " : on ne sort pas de la salle de réapparition " + base.equipe());
            }
        }
    }

    /**
     * La hauteur où l'on a les pieds sur cette colonne, en comptant les demi-blocs (dalles du bas, escaliers comptés
     * pleins), en cherchant le sol sous {@code depuis}.
     */
    static double pieds(Maquette m, int x, int depuis, int z) {
        for (int y = depuis; y > depuis - 8; y--) {
            String id = m.id(x, y, z);
            if (id == null || CartesDrapeauTest.Marche.passe(id)) {
                continue;
            }
            String e = m.etat(x, y, z);
            boolean dalleDuBas = id.endsWith("_slab") && e != null && e.contains("type=bottom");
            return y + (dalleDuBas ? 0.5 : 1.0);
        }
        return Double.NaN;
    }

    /**
     * On monte sur l'estrade du drapeau en marchant, sans sauter (des marches d'un demi-bloc au plus), depuis le sol
     * tout autour, par les quatre côtés ; et une fois sur l'estrade, on est assez près pour toucher le drapeau.
     */
    @Test
    void onMonteSurLEstradeDuDrapeauEnMarchant() {
        for (PlanDrapeau d : TOUTES) {
            Maquette m = d.maquette();
            for (PlanDrapeau.Base b : d.bases()) {
                PlanDrapeau.Bloc s = b.socle();
                double estrade = s.y() - 1;
                for (int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    double avant = Double.NaN;
                    for (int k = 5; k >= 1; k--) {
                        int x = s.x() + v[0] * k;
                        int z = s.z() + v[1] * k;
                        double h = pieds(m, x, s.y() + 1, z);
                        String ou = d.carte().nom() + " " + b.equipe() + " côté " + v[0] + "," + v[1] + " à " + k;
                        assertFalse(Double.isNaN(h), ou + " : pas de sol");
                        int ib = (int) Math.ceil(h - 1e-9);
                        assertTrue(Marche.passe(m.id(x, ib, z)) && Marche.passe(m.id(x, ib + 1, z)), ou + " : obstacle ("
                                + m.id(x, ib, z) + " / " + m.id(x, ib + 1, z) + ")");
                        if (!Double.isNaN(avant)) {
                            assertTrue(h - avant <= 0.5 + 1e-9, ou + " : marche de " + (h - avant) + " bloc");
                            assertTrue(avant - h <= 0.5 + 1e-9, ou + " : trou de " + (avant - h) + " bloc");
                        }
                        avant = h;
                    }
                    assertEquals(estrade, avant, 1e-9, d.carte().nom() + " : on finit sur l'estrade");
                    // le bord de l'estrade (à 2 blocs du centre, un joueur s'y tient à 2,2 au plus) touche le drapeau
                    assertTrue(2.2 < PartieDrapeau.RAYON_SOCLE && PartieDrapeau.RAYON_SOCLE < 2.5);
                }
            }
        }
    }

    /** Les lampadaires de la Ville (trois barrières, une lanterne) ne se relient à rien : pas d'« arête de poisson ». */
    @Test
    void lesLampadairesNeSeRelientARien() {
        for (PlanDrapeau d : TOUTES) {
            if (d.carte() != CarteDrapeau.VILLE) {
                continue;
            }
            Maquette m = d.maquette();
            int[] vus = {0};
            m.pourChaque((x, y, z, e) -> {
                if (!Maquette.id(e).equals("minecraft:lantern") || e.contains("hanging=true")) {
                    return;
                }
                for (int k = 1; k <= 3; k++) {
                    if (!"minecraft:dark_oak_fence".equals(m.id(x, y - k, z))) {
                        return;
                    }
                }
                if ("minecraft:dark_oak_fence".equals(m.id(x, y - 4, z)) || m.vide(x, y - 4, z)) {
                    return; // un mât plus haut (fanions), pas un lampadaire
                }
                vus[0]++;
                for (int k = 1; k <= 3; k++) {
                    String poteau = m.etat(x, y - k, z);
                    assertFalse(poteau.contains("=true"), d.carte().nom() + " : lampadaire relié en " + x + " "
                            + (y - k) + " " + z + " : " + poteau);
                }
            });
            assertTrue(vus[0] >= 20, d.carte().nom() + " : " + vus[0] + " lampadaires seulement");
        }
    }

    /** Le métro de la Ville : on descend de la place, on traverse le couloir et la station, on remonte en face. */
    @Test
    void leMetroDeLaVilleSeTraverse() {
        for (PlanDrapeau d : TOUTES) {
            if (d.carte() != CarteDrapeau.VILLE) {
                continue;
            }
            Marche marche = new Marche(d);
            // en haut des marches (sur la place, côté rouge)
            BitSet vus = marche.depuis(-53, DessinVille.SOL + 1, -12);
            assertTrue(marche.atteint(vus, -43, DessinVille.METRO, -10 + 0), "palier du bas");
            assertTrue(marche.atteint(vus, -26, DessinVille.METRO, -8), "salle du milieu");
            assertTrue(marche.atteint(vus, -4, DessinVille.METRO, -8), "station");
            assertTrue(marche.atteint(vus, 52, DessinVille.SOL + 1, 11), "en haut des marches d'en face");
            // un vrai panneau de chaque côté
            assertEquals(6, d.enseignes().size());
        }
    }

    /** Une marche simplifiée : un pas d'un bloc vers le haut, des chutes jusqu'à 5 blocs, échelles et nage. */
    static final class Marche {
        final PlanDrapeau d;
        final Maquette m;
        final int x0;
        final int y0;
        final int z0;
        final int w;
        final int h;
        final int l;

        Marche(PlanDrapeau d) {
            this.d = d;
            this.m = d.maquette();
            PlanDrapeau.Zone z = d.limite();
            x0 = z.x1();
            y0 = z.y1();
            z0 = z.z1();
            w = z.x2() - z.x1() + 1;
            h = z.y2() - z.y1() + 1;
            l = z.z2() - z.z1() + 1;
        }

        static boolean passe(String id) {
            if (id == null) {
                return true;
            }
            String n = id.replace("minecraft:", "");
            return n.endsWith("grass") || n.equals("fern") || n.endsWith("_bush") || n.endsWith("tulip")
                    || n.equals("poppy") || n.equals("dandelion") || n.equals("cornflower") || n.equals("oxeye_daisy")
                    || n.equals("azure_bluet") || n.endsWith("carpet") || n.equals("ladder") || n.endsWith("torch")
                    || n.endsWith("banner") || n.endsWith("rail") || n.equals("lily_pad") || n.equals("seagrass")
                    || n.equals("water") || n.equals("sugar_cane") || n.equals("lever") || n.equals("iron_chain")
                    || n.equals("dead_bush") || n.equals("light");
        }

        static boolean porte(String id) {
            if (id == null || passe(id) && !id.endsWith("water") && !id.endsWith("ladder")) {
                return false;
            }
            String n = id.replace("minecraft:", "");
            return !(n.endsWith("fence") || n.endsWith("_wall") || n.equals("barrier") || n.equals("cactus")
                    || n.equals("campfire") || n.endsWith("lava"));
        }

        boolean dedans(int x, int y, int z) {
            return x > x0 && x < x0 + w - 1 && y > y0 && y < y0 + h - 1 && z > z0 && z < z0 + l - 1;
        }

        int index(int x, int y, int z) {
            return ((x - x0) * l + (z - z0)) * h + (y - y0);
        }

        boolean debout(int x, int y, int z) {
            return dedans(x, y, z) && passe(m.id(x, y, z)) && passe(m.id(x, y + 1, z))
                    && (porte(m.id(x, y - 1, z)) || grimpe(x, y, z));
        }

        boolean grimpe(int x, int y, int z) {
            String a = m.id(x, y, z);
            return a != null && (a.endsWith("ladder") || a.endsWith("water"));
        }

        BitSet depuis(int sx, int sy, int sz) {
            BitSet vus = new BitSet(w * h * l);
            ArrayDeque<int[]> file = new ArrayDeque<>();
            assertTrue(debout(sx, sy, sz), d.carte().nom() + " : départ impossible en " + sx + " " + sy + " " + sz
                    + " (" + m.id(sx, sy - 1, sz) + " / " + m.id(sx, sy, sz) + ")");
            vus.set(index(sx, sy, sz));
            file.add(new int[]{sx, sy, sz});
            while (!file.isEmpty()) {
                int[] c = file.poll();
                int x = c[0];
                int y = c[1];
                int z = c[2];
                // monter (échelle, nage)
                if (grimpe(x, y, z) && dedans(x, y + 1, z) && passe(m.id(x, y + 2, z))) {
                    aller(vus, file, x, y + 1, z, true);
                }
                if (grimpe(x, y, z) || grimpe(x, y - 1, z)) {
                    aller(vus, file, x, y - 1, z, true);
                }
                for (int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nx = x + v[0];
                    int nz = z + v[1];
                    // un pas vers le haut (il faut de la place pour la tête au départ)
                    if (passe(m.id(x, y + 2, z))) {
                        aller(vus, file, nx, y + 1, nz, false);
                    }
                    aller(vus, file, nx, y, nz, false);
                    // descendre : on tombe tant que c'est vide
                    if (passe(m.id(nx, y, nz)) && passe(m.id(nx, y + 1, nz))) {
                        for (int k = 1; k <= 5; k++) {
                            if (!passe(m.id(nx, y - k + 1, nz))) {
                                break;
                            }
                            if (debout(nx, y - k, nz)) {
                                aller(vus, file, nx, y - k, nz, false);
                                break;
                            }
                        }
                    }
                }
            }
            return vus;
        }

        private void aller(BitSet vus, ArrayDeque<int[]> file, int x, int y, int z, boolean grimper) {
            if (!dedans(x, y, z)) {
                return;
            }
            boolean ok = debout(x, y, z) || grimper && passe(m.id(x, y, z)) && passe(m.id(x, y + 1, z))
                    && (grimpe(x, y, z) || grimpe(x, y - 1, z));
            if (!ok) {
                return;
            }
            int i = index(x, y, z);
            if (!vus.get(i)) {
                vus.set(i);
                file.add(new int[]{x, y, z});
            }
        }

        /** Atteint ce point, ou un point debout à un bloc près (en hauteur). */
        boolean atteint(BitSet vus, int x, int y, int z) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dedans(x, y + dy, z) && vus.get(index(x, y + dy, z))) {
                    return true;
                }
            }
            return false;
        }
    }
}
