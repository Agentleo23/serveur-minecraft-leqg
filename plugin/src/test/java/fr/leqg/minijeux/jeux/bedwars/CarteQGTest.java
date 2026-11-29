package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.Toile;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La carte « QG » : juste pour toutes les équipes, jouable, et faite de vrais blocs de Minecraft. */
class CarteQGTest {

    private static final int SOL = CarteQG.SOL;

    /** Des blocs qu'on traverse (le faisceau d'une balise passe à travers). */
    private static final Set<String> TRANSPARENTS_BALISE = Set.of("iron_bars", "lightning_rod", "end_rod", "air",
            "iron_chain", "lantern");

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (int equipes = 1; equipes <= 6; equipes++) {
            CarteQG c = CarteQG.dessiner(equipes, 42);
            for (String etat : c.toile().etats()) {
                Material m = Material.matchMaterial(Toile.id(etat));
                assertNotNull(m, "bloc inconnu : " + etat); // (isBlock demande un serveur : vérifié sur le banc)
                Map<String, String> p = Toile.proprietes(etat);
                for (Map.Entry<String, String> e : p.entrySet()) {
                    assertTrue(e.getKey().matches("[a-z_]+") && e.getValue().matches("[a-z0-9_]+"), etat);
                    assertFalse(e.getValue().startsWith("{"), "direction du repère oubliée : " + etat);
                }
            }
        }
    }

    @Test
    void autantDeBasesQueDEquipesToutesALaMemeDistance() {
        for (int equipes = 1; equipes <= 6; equipes++) {
            CarteQG c = CarteQG.dessiner(equipes, 7 + equipes);
            assertEquals(equipes, c.bases().size());
            assertEquals(equipes, c.generateurs().stream().filter(g -> g.ressource() == Ressource.DIAMANT).count(),
                    "une île aux diamants par base");
            long emeraudes = c.generateurs().stream().filter(g -> g.ressource() == Ressource.EMERAUDE).count();
            assertEquals(equipes >= 4 ? 2 : 1, emeraudes);
            double d0 = -1;
            double diam0 = -1;
            for (int i = 0; i < equipes; i++) {
                CarteQG.Base b = c.bases().get(i);
                assertEquals(Equipe.values()[i], b.equipe());
                double d = Math.hypot(b.apparition().x() - 0.5, b.apparition().z() - 0.5);
                double diam = c.generateurs().stream().filter(g -> g.ressource() == Ressource.DIAMANT)
                        .mapToDouble(g -> Math.hypot(g.point().x() - b.apparition().x(), g.point().z() - b.apparition().z()))
                        .min().orElseThrow();
                if (d0 < 0) {
                    d0 = d;
                    diam0 = diam;
                }
                assertEquals(d0, d, 2.5, "chaque base à la même distance du centre (" + equipes + " équipes)");
                assertEquals(diam0, diam, 2.5, "chaque base aussi près de ses diamants (" + equipes + " équipes)");
                assertTrue(diam > 12 && diam < 40, "les diamants se gagnent par un pont : " + diam);
            }
        }
    }

    @Test
    void onApparaitSurLeSolEtLesGenerateursSontPoses() {
        for (int equipes : new int[]{2, 4, 6}) {
            CarteQG c = CarteQG.dessiner(equipes, 3);
            Toile t = c.toile();
            for (CarteQG.Base b : c.bases()) {
                assertSolide(t, b.apparition(), "apparition " + b.equipe());
                assertLibre(t, b.apparition(), "apparition " + b.equipe());
                assertSolide(t, b.forge(), "forge " + b.equipe());
                assertLibre(t, b.forge(), "forge " + b.equipe());
                assertSolide(t, b.marchand(), "marchand " + b.equipe());
                assertSolide(t, b.intendant(), "intendant " + b.equipe());
                // la zone protégée couvre l'apparition (on ne la bouche pas)
                assertEquals(Terrain.Pose.PROTEGE, c.terrain().peutPoser((int) Math.floor(b.apparition().x()),
                        SOL + 1, (int) Math.floor(b.apparition().z())));
            }
            for (CarteQG.Gen g : c.generateurs()) {
                assertSolide(t, g.point(), "générateur");
                assertLibre(t, g.point(), "générateur");
                String sous = t.etat((int) Math.floor(g.point().x()), SOL, (int) Math.floor(g.point().z()));
                assertEquals(g.ressource() == Ressource.DIAMANT ? "diamond_block" : "emerald_block", sous);
            }
        }
    }

    @Test
    void leLitEstDansSonAlcoveEtOnPeutLAttaquerParDevant() {
        CarteQG c = CarteQG.dessiner(4, 11);
        Toile t = c.toile();
        for (CarteQG.Base b : c.bases()) {
            String tete = t.etat(b.tete().x(), b.tete().y(), b.tete().z());
            String pied = t.etat(b.pied().x(), b.pied().y(), b.pied().z());
            assertNotNull(tete);
            assertNotNull(pied);
            assertTrue(tete.startsWith(b.equipe().teinte() + "_bed[") && tete.contains("part=head"), tete);
            assertTrue(pied.startsWith(b.equipe().teinte() + "_bed[") && pied.contains("part=foot"), pied);
            assertEquals(1, Math.abs(b.tete().x() - b.pied().x()) + Math.abs(b.tete().z() - b.pied().z()));
            // la tête pointe dans la direction de « facing » depuis le pied
            String f = Toile.proprietes(tete).get("facing");
            int dx = b.tete().x() - b.pied().x();
            int dz = b.tete().z() - b.pied().z();
            assertEquals(f, dx > 0 ? "east" : dx < 0 ? "west" : dz > 0 ? "south" : "north");
            // devant le pied (côté opposé à la tête) : de l'air pour entrer dans l'alcôve
            assertNull(t.etat(b.pied().x() - dx, b.pied().y(), b.pied().z() - dz), "l'alcôve est ouverte");
            assertNull(t.etat(b.pied().x() - dx, b.pied().y() + 1, b.pied().z() - dz));
            // un toit au-dessus du lit (on ne l'attaque pas par le haut)
            assertNotNull(t.etat(b.tete().x(), b.tete().y() + 2, b.tete().z()));
            // et on peut poser des blocs autour du lit pour le protéger
            assertEquals(Terrain.Pose.OK, c.terrain().peutPoser(b.pied().x() - dx, b.pied().y(), b.pied().z() - dz));
        }
    }

    @Test
    void leQGDuCentreAffiche_QG_SurSesQuatreFaces() {
        CarteQG c = CarteQG.dessiner(4, 5);
        Toile t = c.toile();
        int attendu = 0;
        for (int col = 0; col < Centre.largeurMot(); col++) {
            for (int l = 0; l <= 8; l++) {
                attendu += CarteQG.pleinDansLeMot("QG", col, l) ? 1 : 0;
            }
        }
        assertTrue(attendu > 60, "des lettres grasses : " + attendu);
        assertTrue(Centre.largeurMot() <= 2 * Centre.TOUR - 3, "au moins un bloc de ciel de chaque côté des lettres");
        for (int[] n : new int[][]{{0, -1}, {1, 0}, {0, 1}, {-1, 0}}) {
            int rx = n[1];
            int rz = -n[0];
            int lettres = 0;
            for (int k = -Centre.TOUR + 1; k <= Centre.TOUR - 1; k++) {
                for (int y = SOL + Centre.FACADE_BAS; y <= SOL + Centre.FACADE_HAUT; y++) {
                    int x = n[0] * Centre.TOUR + rx * k;
                    int z = n[1] * Centre.TOUR + rz * k;
                    int col = k + Centre.largeurMot() / 2;
                    String l = Centre.lettreQG(col, Centre.LETTRES_HAUT - (y - SOL));
                    String s = t.etat(x, y, z);
                    String devant = t.etat(x + n[0], y, z + n[1]);
                    if (l != null) {
                        lettres++;
                        assertEquals(l, s);
                        assertNotNull(devant, "du verre devant chaque bloc des lettres");
                        assertTrue(devant.endsWith("_stained_glass"), devant);
                        assertTrue(Math.abs(k) < Centre.TOUR - 1, "une lettre touche le cadre en k " + k);
                    } else {
                        assertNotNull(s, "un trou dans l'écran");
                        assertFalse(s.startsWith("end_rod"), "plus de baguettes plantées dans l'écran");
                        boolean projecteur = y == SOL + Centre.TOIT - 1 && "end_rod[facing=down]".equals(devant);
                        assertTrue(devant == null || projecteur, "rien ne dépasse de l'écran hors des lettres : " + devant);
                    }
                }
            }
            assertEquals(attendu, lettres, "« QG » entier sur chaque face");
        }
        // le Q à gauche et le G à droite pour qui regarde la face (pas de lettres à l'envers), un espace entre les deux
        assertEquals("sea_lantern", Centre.lettreQG(0, 1));
        assertEquals("pearlescent_froglight", Centre.lettreQG(Centre.largeurMot() - 1, 1));
        assertNull(Centre.lettreQG(CarteQG.LETTRE_LARGEUR, 3), "l'espace entre les lettres");
        // le verre fait le dégradé du logo : bleu ciel sur le Q, lilas sur le G
        assertEquals("light_blue_stained_glass", Centre.degrade(0, Centre.largeurMot(), 0));
        assertTrue(Centre.degrade(Centre.largeurMot() - 1, Centre.largeurMot(), 0).matches("(purple|magenta)_stained_glass"));
    }

    @Test
    void uneAlleeMeneAChaqueBaseEtAChaqueIleAuxDiamants() {
        for (int equipes = 1; equipes <= 6; equipes++) {
            CarteQG c = CarteQG.dessiner(equipes, 31 + equipes);
            Toile t = c.toile();
            for (CarteQG.Base b : c.bases()) {
                int bx = (int) Math.floor(b.centreIle().x());
                int bz = (int) Math.floor(b.centreIle().z());
                fr.leqg.minijeux.monde.Repere r = new fr.leqg.minijeux.monde.Repere(t, bx, SOL, bz,
                        fr.leqg.minijeux.monde.Repere.versLePoint(-bx, -bz));
                assertAllee(t, r.x(0, BaseQG.ALLEE_BOUT), r.z(0, BaseQG.ALLEE_BOUT), equipes + " équipes, base " + b.equipe());
            }
            for (CarteQG.Gen g : c.generateurs()) {
                if (g.ressource() == Ressource.DIAMANT) {
                    assertAllee(t, Math.floor(g.point().x()), Math.floor(g.point().z()), equipes + " équipes, île aux diamants");
                }
            }
        }
    }

    /** Du centre vers ce point, de la tour au bord de l'île : un chemin sombre sans interruption. */
    private static void assertAllee(Toile t, double vx, double vz, String quoi) {
        double n = Math.hypot(vx, vz);
        for (double d = Centre.TOUR + 2; d <= Centre.RAYON - 2.5; d += 0.5) {
            int x = (int) Math.round(vx / n * d);
            int z = (int) Math.round(vz / n * d);
            if (Math.max(Math.abs(x), Math.abs(z)) <= Centre.TOUR + 1) {
                continue; // au pied de la tour (on entre dans la salle par l'arche la plus proche)
            }
            String s = t.etat(x, SOL, z);
            assertTrue("polished_deepslate".equals(s) || "deepslate_tiles".equals(s), quoi + " : pas d'allée en " + x
                    + ", " + z + " (" + s + ")");
            String dessus = t.etat(x, SOL + 1, z);
            assertTrue(dessus == null || dessus.equals("short_grass") || dessus.equals("fern"),
                    quoi + " : un obstacle sur l'allée en " + x + ", " + z + " : " + dessus);
        }
    }

    @Test
    void lesPoteauxRestentDroitsEtDegages() {
        for (int equipes : new int[]{2, 5, 6}) {
            CarteQG c = CarteQG.dessiner(equipes, 77);
            Toile t = c.toile();
            int[] poteaux = {0};
            t.parcourir((x, y, z, s) -> {
                if (!Toile.id(s).endsWith("_fence")) {
                    return;
                }
                Map<String, String> p = Toile.proprietes(s);
                int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
                String[] noms = {"north", "east", "south", "west"};
                for (int d = 0; d < 4; d++) {
                    String voisin = t.etat(x + dirs[d][0], y, z + dirs[d][1]);
                    if ("true".equals(p.get(noms[d]))) {
                        assertNotNull(voisin);
                        assertFalse(CarteQG.plante(voisin), "un bras de clôture accroché à " + voisin + " en " + x + ", "
                                + y + ", " + z);
                    }
                }
                String sous = t.etat(x, y - 1, z);
                if (sous != null && !Toile.id(sous).endsWith("_fence")) {
                    poteaux[0]++;
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            String v = t.etat(x + dx, y, z + dz);
                            assertTrue(v == null || !CarteQG.plante(v), "une plante collée au poteau en " + x + ", " + y
                                    + ", " + z + " : " + v);
                        }
                    }
                }
            });
            assertTrue(poteaux[0] >= equipes * 4, "des lampadaires et des mâts : " + poteaux[0]);
        }
    }

    @Test
    void lesMaisonsOntUnFaiteCoiffeEtDesCheminéesSansDanger() {
        for (int equipes : new int[]{2, 3, 6}) {
            CarteQG c = CarteQG.dessiner(equipes, 13);
            Toile t = c.toile();
            for (CarteQG.Base b : c.bases()) {
                // au-dessus du lit : le faîte, coiffé d'une dalle (plus de crête de béton qui dépasse du toit)
                int top = SOL + 40;
                while (top > SOL && t.vide(b.tete().x(), top, b.tete().z())) {
                    top--;
                }
                assertEquals(SOL + 11, top);
                assertEquals("dark_oak_slab[type=bottom]", t.etat(b.tete().x(), top, b.tete().z()));
                assertEquals(b.equipe().teinte() + "_concrete", t.etat(b.tete().x(), top - 1, b.tete().z()));
            }
            List<int[]> feux = new ArrayList<>();
            t.parcourir((x, y, z, s) -> {
                if (Toile.id(s).equals("campfire")) {
                    feux.add(new int[]{x, y, z});
                    assertEquals("false", Toile.proprietes(s).get("signal_fire"), "une fumée courte, pas un signal");
                }
                // la boutique est aux couleurs de l'équipe, les améliorations en rayures neutres
                assertFalse(s.equals("light_blue_wool"), "plus d'auvent bleu ciel sur toutes les bases");
            });
            assertEquals(equipes, feux.size(), "une cheminée par base");
            for (int[] f : feux) {
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    String bord = t.etat(f[0] + d[0], f[1] + 1, f[2] + d[1]);
                    assertNotNull(bord, "le feu est au fond de la cheminée");
                    assertTrue(Toile.id(bord).endsWith("_wall"), bord);
                }
                assertNull(t.etat(f[0], f[1] + 1, f[2]), "la fumée sort");
            }
        }
    }

    @Test
    void leDessousDesIlesEstEnCouchesEtLAmethysteEnPoches() {
        CarteQG c = CarteQG.dessiner(4, 8);
        Toile t = c.toile();
        for (CarteQG.Gen g : c.generateurs()) {
            if (g.ressource() != Ressource.DIAMANT) {
                continue;
            }
            int gx = (int) Math.floor(g.point().x());
            int gz = (int) Math.floor(g.point().z());
            int amethyste = 0;
            int pierre = 0;
            for (int x = gx - 9; x <= gx + 9; x++) {
                for (int z = gz - 9; z <= gz + 9; z++) {
                    for (int y = SOL - 12; y < SOL; y++) {
                        String s = t.etat(x, y, z);
                        if (s == null) {
                            continue;
                        }
                        if (s.equals("amethyst_block") || s.equals("budding_amethyst")) {
                            amethyste++;
                        } else if (s.equals("calcite") || s.equals("tuff") || s.equals("smooth_basalt")) {
                            pierre++;
                        }
                    }
                }
            }
            assertTrue(amethyste > 0 && amethyste < pierre / 5, "l'améthyste seulement en poches : " + amethyste
                    + " sur " + pierre);
        }
    }

    @Test
    void lesBalisesOntLeurPyramideEtLeCielLibre() {
        CarteQG c = CarteQG.dessiner(3, 9);
        Toile t = c.toile();
        List<int[]> balises = new ArrayList<>();
        t.parcourir((x, y, z, etat) -> {
            if (etat.equals("beacon")) {
                balises.add(new int[]{x, y, z});
            }
        });
        assertEquals(3 + 1, balises.size(), "une par base et une sur le QG");
        for (int[] b : balises) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    assertEquals("iron_block", t.etat(b[0] + dx, b[1] - 1, b[2] + dz), "pyramide de la balise");
                }
            }
            assertTrue(t.etat(b[0], b[1] + 1, b[2]).endsWith("_stained_glass"), "le verre qui colore le faisceau");
            for (int y = b[1] + 2; y < SOL + 60; y++) {
                String s = t.etat(b[0], y, b[2]);
                assertTrue(s == null || s.endsWith("_stained_glass") || TRANSPARENTS_BALISE.contains(Toile.id(s)),
                        "le faisceau est arrêté par " + s + " en y " + y);
            }
        }
    }

    @Test
    void laCarteTientDansLaBordureEtAuDessusDuVide() {
        for (int equipes = 1; equipes <= 6; equipes++) {
            CarteQG c = CarteQG.dessiner(equipes, 1);
            Toile t = c.toile();
            assertTrue(t.minX() > -c.demiCote() + 4 && t.maxX() < c.demiCote() - 4, "x dans la bordure");
            assertTrue(t.minZ() > -c.demiCote() + 4 && t.maxZ() < c.demiCote() - 4, "z dans la bordure");
            assertTrue(t.minY() > CarteQG.Y_VIDE, "le dessous des îles au-dessus de la limite du vide");
            assertTrue(CarteQG.Y_POSE_MIN > CarteQG.Y_VIDE);
            PlanArene plan = BedWars.plan(c, Math.max(1, equipes));
            assertEquals(2 * (c.demiCote() + BedWars.MARGE_BORDURE), plan.bordure());
            // les rayures de la bordure ne s'affichent qu'à moins de 128 blocs (8 chunks) : jamais depuis l'espace de jeu
            assertTrue(plan.bordure() / 2 - (c.demiCote() - 2) >= 128, "bordure trop proche : " + plan.bordure());
            assertEquals(CarteQG.Y_VIDE, plan.yElimination());
            assertTrue(plan.spectateurs().y() > SOL + 10);
            // les chunks chargés au départ couvrent toute la carte
            int r = plan.rayonChunks();
            assertTrue((r + 1) * 16 > Math.max(Math.abs(t.minX()), Math.abs(t.maxX())));
        }
        assertThrows(IllegalArgumentException.class, () -> CarteQG.dessiner(0, 1));
        assertThrows(IllegalArgumentException.class, () -> CarteQG.dessiner(7, 1));
    }

    @Test
    void lesIlesNeSeTouchentPas() {
        for (int equipes = 1; equipes <= 6; equipes++) {
            CarteQG c = CarteQG.dessiner(equipes, 21);
            List<double[]> iles = new ArrayList<>(); // x, z, rayon (contour irrégulier compris)
            iles.add(new double[]{0.5, 0.5, Centre.RAYON + 1.3});
            for (CarteQG.Base b : c.bases()) {
                iles.add(new double[]{b.centreIle().x(), b.centreIle().z(), b.rayonIle() + 1.3});
            }
            for (CarteQG.Gen g : c.generateurs()) {
                if (g.ressource() == Ressource.DIAMANT) {
                    iles.add(new double[]{g.point().x(), g.point().z(), Relais.RAYON + 1.3});
                }
            }
            for (int i = 0; i < iles.size(); i++) {
                for (int j = i + 1; j < iles.size(); j++) {
                    double[] a = iles.get(i);
                    double[] b = iles.get(j);
                    double ecart = Math.hypot(a[0] - b[0], a[1] - b[1]) - a[2] - b[2];
                    assertTrue(ecart >= 3, equipes + " équipes : deux îles à " + ecart + " blocs l'une de l'autre");
                }
            }
        }
    }

    @Test
    void chaqueJoueurApparaitSurLaBaseDeSonEquipe() {
        CarteQG c = CarteQG.dessiner(3, 2);
        PlanArene plan = BedWars.plan(c, 6);
        for (int i = 0; i < 6; i++) {
            CarteQG.Point a = c.bases().get(i % 3).apparition();
            assertEquals(a.x(), plan.apparition(i).x());
            assertEquals(a.z(), plan.apparition(i).z());
        }
    }

    @Test
    void memeGraineMemeCarte() {
        CarteQG a = CarteQG.dessiner(4, 123);
        CarteQG b = CarteQG.dessiner(4, 123);
        assertEquals(a.toile().nombre(), b.toile().nombre());
        a.toile().parcourir((x, y, z, s) -> assertEquals(s, b.toile().etat(x, y, z)));
        CarteQG d = CarteQG.dessiner(4, 124);
        assertFalse(a.toile().nombre() == d.toile().nombre() && a.toile().etats().equals(d.toile().etats())
                && sameAll(a.toile(), d.toile()), "une autre graine change les îles");
    }

    private static boolean sameAll(Toile a, Toile b) {
        boolean[] same = {true};
        a.parcourir((x, y, z, s) -> {
            if (!s.equals(b.etat(x, y, z))) {
                same[0] = false;
            }
        });
        return same[0];
    }

    @Test
    void lesClotureEtVitresSontLiees() {
        CarteQG c = CarteQG.dessiner(2, 4);
        List<String> fences = new ArrayList<>();
        c.toile().parcourir((x, y, z, s) -> {
            if (Toile.id(s).endsWith("_fence") || Toile.id(s).equals("iron_bars")) {
                fences.add(s);
            }
        });
        assertFalse(fences.isEmpty());
        for (String s : fences) {
            assertTrue(Toile.proprietes(s).containsKey("north"), "liaisons calculées : " + s);
        }
    }

    private static void assertSolide(Toile t, CarteQG.Point p, String quoi) {
        String s = t.etat((int) Math.floor(p.x()), (int) Math.floor(p.y()) - 1, (int) Math.floor(p.z()));
        assertNotNull(s, quoi + " : rien sous les pieds");
        assertTrue(Toile.id(s).matches(".*(block|bricks|stone|planks|andesite|lantern|concrete|quartz|diorite|blackstone|deepslate|tiles|calcite).*"),
                quoi + " : sur " + s);
    }

    private static void assertLibre(Toile t, CarteQG.Point p, String quoi) {
        int x = (int) Math.floor(p.x());
        int y = (int) Math.floor(p.y());
        int z = (int) Math.floor(p.z());
        assertNull(t.etat(x, y, z), quoi + " : un bloc à hauteur des pieds");
        String tete = t.etat(x, y + 1, z);
        assertTrue(tete == null || tete.startsWith("light"), quoi + " : un bloc à hauteur de tête : " + tete);
    }

    @Test
    void lesEtatsDuRepereSontTournes() {
        Toile t = new Toile(0, 16);
        fr.leqg.minijeux.monde.Repere r0 = new fr.leqg.minijeux.monde.Repere(t, 0, 0, 0, 0);
        fr.leqg.minijeux.monde.Repere r1 = new fr.leqg.minijeux.monde.Repere(t, 0, 0, 0, 1);
        assertEquals("oak_stairs[facing=north]", r0.etat("oak_stairs[facing={avant}]"));
        assertEquals("oak_stairs[facing=east]", r1.etat("oak_stairs[facing={avant}]"));
        assertEquals("oak_stairs[facing=south]", r1.etat("oak_stairs[facing={droite}]"));
        assertEquals("log[axis=z]", r1.etat("log[axis={axeU}]"));
        assertEquals("red_banner[rotation=12]", r1.etat("red_banner[rotation={banniere}]"));
        // avant = vers le centre : depuis (0, 44), le centre est au nord
        assertEquals(0, fr.leqg.minijeux.monde.Repere.versLePoint(0, -44));
        assertEquals(1, fr.leqg.minijeux.monde.Repere.versLePoint(40, -3));
        r1.poser(2, 1, 3, "stone");
        assertEquals("stone", t.etat(3, 1, 2));
        assertSame(null, t.etat(2, 1, 3));
    }
}
