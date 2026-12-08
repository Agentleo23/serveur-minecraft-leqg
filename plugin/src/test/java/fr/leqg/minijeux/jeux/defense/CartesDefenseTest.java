package fr.leqg.minijeux.jeux.defense;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les cartes de la Défense du QG : de vrais blocs ; les monstres vont à pied de leur antre jusqu'à leur barricade (avec
 * la place pour un zombie costaud) ; tant que les barricades et les portes sont fermées, le QG est clos ; une barricade
 * cassée laisse passer jusqu'au cœur ; une porte ouverte mène à sa salle ; le faisceau du cœur monte au ciel ; les
 * points d'apparition sont libres.
 */
class CartesDefenseTest {

    static final List<PlanDefense> TOUTES = new ArrayList<>();

    static {
        for (long g : new long[]{7, 42, -99, 20261208}) {
            for (CarteDefense c : CarteDefense.values()) {
                TOUTES.add(c.dessiner(g));
            }
        }
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (PlanDefense d : TOUTES) {
            for (String etat : d.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, d.carte().nom() + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("[") && (m.data == org.bukkit.block.data.BlockData.class
                                || !org.bukkit.block.data.BlockData.class.isAssignableFrom(m.data)),
                        d.carte().nom() + " : propriétés sur un bloc qui n'en a pas : " + etat);
                String id = Maquette.id(etat);
                assertFalse(id.equals("minecraft:fire") || id.equals("minecraft:tnt") || id.equals("minecraft:lava")
                        || id.equals("minecraft:powder_snow"), d.carte().nom() + " : " + etat);
            }
        }
    }

    @Test
    void quatreSallesEtHuitEntrees() {
        for (PlanDefense d : TOUTES) {
            assertEquals(4, d.salles().size(), d.carte().nom());
            assertEquals(8, d.entrees().size(), d.carte().nom());
            assertEquals(0, d.salles().getFirst().prix());
            Set<Boutique.Bonus> bonus = new HashSet<>();
            for (PlanDefense.Salle s : d.salles()) {
                bonus.add(s.bonus());
            }
            assertTrue(bonus.contains(Boutique.Bonus.ARMURERIE) && bonus.contains(Boutique.Bonus.INFIRMERIE));
            for (int i = 1; i < d.salles().size(); i++) {
                assertEquals(9, d.salles().get(i).porte().size(), d.carte().nom() + " : porte de " + d.salles().get(i).nom());
                assertTrue(d.salles().get(i).prix() > 0);
            }
            boolean coin = false;
            for (PlanDefense.Salle s : d.salles()) {
                if (s.bonus() == Boutique.Bonus.INFIRMERIE) {
                    assertNotNull(s.coin(), d.carte().nom());
                    PlanArene.Point c = s.coin();
                    assertTrue(s.contient(c.x(), c.y(), c.z()), d.carte().nom() + " : coin hors de l'Infirmerie");
                    coin = true;
                }
            }
            assertTrue(coin);
            // la Réserve (ou la Grange, le Hangar) : un vrai bonus, la caisse du ravitaillement à son coin
            boolean reserve = false;
            for (PlanDefense.Salle s : d.salles()) {
                if (s.bonus() == Boutique.Bonus.RESERVE) {
                    PlanArene.Point c = s.coin();
                    assertNotNull(c, d.carte().nom());
                    assertTrue(s.contient(c.x(), c.y(), c.z()), d.carte().nom() + " : caisse hors de sa salle");
                    assertTrue(d.maquette().est((int) Math.floor(c.x()), (int) Math.floor(c.y()), (int) Math.floor(c.z()),
                            "chest"), d.carte().nom() + " : pas de caisse au coin de " + s.nom());
                    reserve = true;
                }
                // le panneau de la porte, sur le linteau (au-dessus du passage)
                if (s.prix() > 0) {
                    assertTrue(s.panneau().y() > Atelier.SOL + 4, d.carte().nom() + " : panneau trop bas");
                }
            }
            assertTrue(reserve, d.carte().nom() + " : pas de Réserve");
            // chaque salle a au moins une entrée, la salle du départ deux
            int[] n = new int[d.salles().size()];
            for (PlanDefense.Entree e : d.entrees()) {
                n[e.salle()]++;
                assertEquals(Atelier.OUV_H * Atelier.OUV_L, e.planches().size());
                assertEquals(e.salle(), d.salleDe(e.dedans().x(), e.dedans().y(), e.dedans().z()),
                        d.carte().nom() + " : " + e.nom() + " ne donne pas dans sa salle");
                assertEquals(-1, d.salleDe(e.dehors().x(), e.dehors().y(), e.dehors().z()));
                for (PlanDefense.Pose p : e.planches()) {
                    assertNotNull(p.etat(), e.nom());
                    assertTrue(e.ouverture().contient(p.x(), p.y(), p.z()));
                }
                assertTrue(d.limite().contient(e.apparition().x(), e.apparition().y(), e.apparition().z()),
                        d.carte().nom() + " : antre hors de la carte : " + e.nom());
            }
            assertTrue(n[0] >= 2);
            for (int c : n) {
                assertTrue(c >= 1, d.carte().nom());
            }
        }
    }

    @Test
    void lesMonstresVontAPiedDeLeurAntreASaBarricade() {
        for (PlanDefense d : TOUTES) {
            for (PlanDefense.Entree e : d.entrees()) {
                Marche mar = new Marche(d, 3, Set.of());
                Set<Long> vus = mar.depuis(e.apparition());
                assertTrue(mar.atteint(vus, e.dehors()), d.carte().nom() + " : " + e.nom()
                        + " : l'antre ne mène pas à la barricade");
            }
        }
    }

    @Test
    void barricadesEtPortesFermeesLeQGEstClos() {
        for (PlanDefense d : TOUTES) {
            Marche mar = new Marche(d, 2, Set.of());
            Set<Long> vus = mar.depuis(d.apparitions().getFirst());
            for (PlanDefense.Entree e : d.entrees()) {
                assertFalse(mar.atteint(vus, e.dehors()), d.carte().nom() + " : on sort par " + e.nom());
                assertFalse(mar.atteint(vus, e.apparition()), d.carte().nom());
            }
            for (int i = 1; i < d.salles().size(); i++) {
                PlanDefense.Boite b = d.salles().get(i).interieur().getFirst();
                assertFalse(mar.atteint(vus, centre(b)), d.carte().nom() + " : on entre dans " + d.salles().get(i).nom());
            }
            // jamais hors du Hall
            for (long k : vus) {
                int[] p = Marche.pos(k);
                assertTrue(d.salleDe(p[0] + 0.5, p[1], p[2] + 0.5) == 0 || dansUnTrou(d, p),
                        d.carte().nom() + " : hors du Hall en " + p[0] + " " + p[1] + " " + p[2]);
            }
        }
    }

    private static boolean dansUnTrou(PlanDefense d, int[] p) {
        for (PlanDefense.Entree e : d.entrees()) {
            if (e.ouverture().contient(p[0], p[1], p[2])) {
                return true;
            }
        }
        return false;
    }

    @Test
    void uneBarricadeCasseeMeneAuCoeurEtUnePorteOuverteASaSalle() {
        for (PlanDefense d : TOUTES) {
            Set<Long> ouvert = new HashSet<>();
            for (PlanDefense.Salle s : d.salles()) {
                for (PlanDefense.Pose p : s.porte()) {
                    ouvert.add(Marche.cle(p.x(), p.y(), p.z()));
                }
            }
            for (PlanDefense.Entree e : d.entrees()) {
                Set<Long> av = new HashSet<>(ouvert);
                for (PlanDefense.Pose p : e.planches()) {
                    av.add(Marche.cle(p.x(), p.y(), p.z()));
                }
                Marche mar = new Marche(d, 3, av);
                Set<Long> vus = mar.depuis(e.apparition());
                assertTrue(mar.atteint(vus, e.dedans()), d.carte().nom() + " : " + e.nom() + " : on n'entre pas");
                PlanDefense.Bloc c = d.coeur();
                boolean pres = false;
                for (int[] v : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
                    pres |= vus.contains(Marche.cle(c.x() + v[0], c.y(), c.z() + v[1]));
                }
                assertTrue(pres, d.carte().nom() + " : " + e.nom() + " : le cœur est hors d'atteinte");
            }
            // toutes les portes ouvertes : chaque salle, chaque coin, depuis les joueurs
            Marche mar = new Marche(d, 2, ouvert);
            Set<Long> vus = mar.depuis(d.apparitions().getFirst());
            for (PlanDefense.Salle s : d.salles()) {
                assertTrue(mar.atteint(vus, centreLibre(d, s)), d.carte().nom() + " : " + s.nom() + " inaccessible");
            }
            assertTrue(mar.atteint(vus, d.marchand()), d.carte().nom() + " : marchand");
            assertTrue(mar.atteint(vus, d.boss()), d.carte().nom() + " : point des boss");
        }
    }

    @Test
    void leFaisceauDuCoeurMonteAuCiel() {
        for (PlanDefense d : TOUTES) {
            PlanDefense.Bloc c = d.coeur();
            assertTrue(d.maquette().est(c.x(), c.y(), c.z(), "beacon"));
            for (int y = c.y() + 1; y <= Maquette.Y_MAX; y++) {
                String id = d.maquette().id(c.x(), y, c.z());
                assertTrue(id == null || id.endsWith("glass"), d.carte().nom() + " : " + id + " sur le faisceau");
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    assertTrue(d.maquette().est(c.x() + dx, c.y() - 1, c.z() + dz, "iron_block"));
                }
            }
        }
    }

    @Test
    void lesPointsDApparitionSontLibres() {
        for (PlanDefense d : TOUTES) {
            List<PlanArene.Point> pts = new ArrayList<>(d.apparitions());
            pts.add(d.marchand());
            pts.add(d.boss());
            for (PlanDefense.Entree e : d.entrees()) {
                pts.add(e.apparition());
                pts.add(e.dehors());
                pts.add(e.dedans());
            }
            for (PlanArene.Point p : pts) {
                int x = (int) Math.floor(p.x());
                int y = (int) Math.floor(p.y());
                int z = (int) Math.floor(p.z());
                assertTrue(Marche.passe(d.maquette().id(x, y, z)) && Marche.passe(d.maquette().id(x, y + 1, z)),
                        d.carte().nom() + " : point bouché " + p);
                assertFalse(d.maquette().vide(x, y - 1, z), d.carte().nom() + " : point dans le vide " + p);
            }
            assertTrue(d.apparitions().size() >= ReglagesDefense.JOUEURS_MAX);
            for (PlanArene.Point p : d.apparitions()) {
                assertEquals(0, d.salleDe(p.x(), p.y(), p.z()));
            }
            assertEquals(0, d.salleDe(d.marchand().x(), d.marchand().y(), d.marchand().z()));
            assertEquals(0, d.salleDe(d.boss().x(), d.boss().y(), d.boss().z()));
        }
    }

    @Test
    void permisAuJoueur() {
        PlanDefense d = TOUTES.getFirst();
        Set<Integer> hall = Set.of(0);
        PlanArene.Point p = d.apparitions().getFirst();
        assertTrue(d.permisAuJoueur(p.x(), p.y(), p.z(), hall));
        PlanDefense.Entree e = d.entrees().getFirst();
        assertFalse(d.permisAuJoueur(e.dehors().x(), e.dehors().y(), e.dehors().z(), hall));
        PlanDefense.Boite t = e.ouverture();
        assertTrue(d.permisAuJoueur(t.x1() + 0.5, t.y1(), t.z1() + 0.5, hall));
        PlanDefense.Boite b1 = d.salles().get(1).interieur().getFirst();
        PlanArene.Point c1 = centre(b1);
        assertFalse(d.permisAuJoueur(c1.x(), c1.y(), c1.z(), hall));
        assertTrue(d.permisAuJoueur(c1.x(), c1.y(), c1.z(), Set.of(0, 1)));
        assertEquals(2, d.entreesActives(hall).size());
        assertEquals(8, d.entreesActives(Set.of(0, 1, 2, 3)).size());
    }

    static PlanArene.Point centre(PlanDefense.Boite b) {
        return new PlanArene.Point((b.x1() + b.x2()) / 2 + 0.5, b.y1(), (b.z1() + b.z2()) / 2 + 0.5, 0f, 0f);
    }

    /** Un point libre près du centre d'une salle (le centre peut être un meuble). */
    static PlanArene.Point centreLibre(PlanDefense d, PlanDefense.Salle s) {
        PlanDefense.Boite b = s.interieur().getFirst();
        int cx = (b.x1() + b.x2()) / 2;
        int cz = (b.z1() + b.z2()) / 2;
        for (int r = 0; r < 6; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Marche.passe(d.maquette().id(cx + dx, b.y1(), cz + dz))
                            && Marche.passe(d.maquette().id(cx + dx, b.y1() + 1, cz + dz))
                            && !d.maquette().id(cx + dx, b.y1() - 1, cz + dz).endsWith("beacon")) {
                        return new PlanArene.Point(cx + dx + 0.5, b.y1(), cz + dz + 0.5, 0f, 0f);
                    }
                }
            }
        }
        return centre(b);
    }

    /** Une marche simplifiée : un pas d'un bloc vers le haut, des chutes jusqu'à 3 blocs ; {@code hauteur} : la place. */
    static final class Marche {
        final PlanDefense d;
        final Maquette m;
        final int hauteur;
        final Set<Long> air;

        Marche(PlanDefense d, int hauteur, Set<Long> air) {
            this.d = d;
            this.m = d.maquette();
            this.hauteur = hauteur;
            this.air = air;
        }

        static long cle(int x, int y, int z) {
            return ((long) (x + 4096) << 40) | ((long) (z + 4096) << 16) | (y + 1024);
        }

        static int[] pos(long k) {
            return new int[]{(int) (k >>> 40) - 4096, (int) (k & 0xffff) - 1024, (int) ((k >>> 16) & 0xffffff) - 4096};
        }

        static boolean passe(String id) {
            if (id == null) {
                return true;
            }
            String n = id.replace("minecraft:", "");
            return n.equals("short_grass") || n.equals("fern") || n.equals("dead_bush") || n.endsWith("tulip")
                    || n.equals("poppy") || n.equals("dandelion") || n.equals("cornflower") || n.equals("oxeye_daisy")
                    || n.equals("azure_bluet") || n.endsWith("carpet") || n.endsWith("torch") || n.equals("snow")
                    || n.endsWith("banner");
        }

        String id(int x, int y, int z) {
            return air.contains(cle(x, y, z)) ? null : m.id(x, y, z);
        }

        boolean sol(int x, int y, int z) {
            String id = id(x, y, z);
            if (id == null || passe(id)) {
                return false;
            }
            String n = id.replace("minecraft:", "");
            return !(n.endsWith("fence") || n.endsWith("_wall") || n.equals("barrier") || n.endsWith("campfire")
                    || n.equals("water") || n.endsWith("bars") || n.endsWith("pane"));
        }

        boolean debout(int x, int y, int z) {
            if (!d.limite().contient(x, y, z)) {
                return false;
            }
            for (int k = 0; k < hauteur; k++) {
                if (!passe(id(x, y + k, z))) {
                    return false;
                }
            }
            return sol(x, y - 1, z);
        }

        Set<Long> depuis(PlanArene.Point p) {
            int sx = (int) Math.floor(p.x());
            int sy = (int) Math.floor(p.y());
            int sz = (int) Math.floor(p.z());
            Set<Long> vus = new HashSet<>();
            assertTrue(debout(sx, sy, sz), d.carte().nom() + " : départ impossible " + p);
            ArrayDeque<int[]> file = new ArrayDeque<>();
            vus.add(cle(sx, sy, sz));
            file.add(new int[]{sx, sy, sz});
            while (!file.isEmpty()) {
                int[] c = file.poll();
                for (int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nx = c[0] + v[0];
                    int nz = c[2] + v[1];
                    for (int dy : new int[]{0, 1, -1, -2, -3}) {
                        int ny = c[1] + dy;
                        if (dy == 1 && !passe(id(c[0], c[1] + hauteur, c[2]))) {
                            continue;
                        }
                        if (debout(nx, ny, nz)) {
                            if (vus.add(cle(nx, ny, nz))) {
                                file.add(new int[]{nx, ny, nz});
                            }
                            break;
                        }
                        if (dy <= 0 && !passe(id(nx, ny, nz))) {
                            break;
                        }
                    }
                }
            }
            return vus;
        }

        boolean atteint(Set<Long> vus, PlanArene.Point p) {
            int x = (int) Math.floor(p.x());
            int y = (int) Math.floor(p.y());
            int z = (int) Math.floor(p.z());
            for (int dy = -1; dy <= 1; dy++) {
                if (vus.contains(cle(x, y + dy, z))) {
                    return true;
                }
            }
            return false;
        }
    }
}
