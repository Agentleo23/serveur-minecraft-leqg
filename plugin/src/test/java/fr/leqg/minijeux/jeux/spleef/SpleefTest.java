package fr.leqg.minijeux.jeux.spleef;

import fr.leqg.minijeux.jeu.Manches;
import fr.leqg.minijeux.jeu.JoueursDeTest;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.RegistreJeux;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeux.essai.JeuEssai;
import fr.leqg.minijeux.monde.Generateur;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le Spleef sans serveur : la carte, les points de départ, les manches, les règles. */
class SpleefTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);

    // ── la carte ──

    @Test
    void etagesPleinsDeNeigeLUnAuDessusDeLAutre() {
        for (int etages = 1; etages <= 4; etages++) {
            DessinSpleef d = new DessinSpleef(11, etages, Material.CYAN_STAINED_GLASS);
            assertEquals(DessinSpleef.SOL_BAS, d.hauteurEtage(0));
            assertEquals(DessinSpleef.SOL_BAS + (etages - 1) * DessinSpleef.ECART, d.etageDuHaut());
            int neige = 0;
            for (int y = d.minY(); y <= d.maxY(); y++) {
                for (int x = d.minX(); x <= d.maxX(); x++) {
                    for (int z = d.minZ(); z <= d.maxZ(); z++) {
                        Material m = d.bloc(x, y, z);
                        assertEquals(m == Material.SNOW_BLOCK, d.neige(x, y, z), x + "," + y + "," + z);
                        if (m == Material.SNOW_BLOCK) {
                            neige++;
                            assertTrue(d.etage(y) >= 0);
                        }
                    }
                }
            }
            assertEquals(etages * d.blocsParEtage(), neige, etages + " étages");
            // chaque étage est un disque plein : le centre et le bord sont de la neige
            for (int i = 0; i < etages; i++) {
                int y = d.hauteurEtage(i);
                assertEquals(Material.SNOW_BLOCK, d.bloc(0, y, 0));
                assertEquals(Material.SNOW_BLOCK, d.bloc(11, y, 0));
                assertEquals(Material.SNOW_BLOCK, d.bloc(0, y, -11));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new DessinSpleef(11, 0, Material.GLASS));
        assertThrows(IllegalArgumentException.class, () -> new DessinSpleef(11, 5, Material.GLASS));
        assertThrows(IllegalArgumentException.class, () -> new DessinSpleef(2, 3, Material.GLASS));
    }

    @Test
    void onNePeutPasSortirDeLaTourNiResterSurUnBord() {
        DessinSpleef d = new DessinSpleef(13, 3, Material.LIGHT_BLUE_STAINED_GLASS);
        int r = d.rayon();
        for (int y = d.minY(); y <= d.maxY(); y++) {
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (x * x + z * z > r * r) {
                        continue;
                    }
                    // autour de l'intérieur : de l'intérieur ou du mur, jamais du vide (pas de trou vers l'extérieur)
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            int nx = x + dx;
                            int nz = z + dz;
                            boolean inside = nx * nx + nz * nz <= r * r;
                            if (!inside) {
                                assertEquals(d.mur(), d.bloc(nx, y, nz), "mur en " + nx + "," + y + "," + nz);
                            }
                        }
                    }
                }
            }
        }
        // le mur monte assez haut au-dessus de l'étage du haut : impossible de sauter par-dessus
        assertTrue(d.maxY() - (d.etageDuHaut() + 1) >= 3);
        assertEquals(d.mur(), d.bloc(r + 1, d.maxY(), 0));
        // les seuls blocs à l'intérieur : neige, filet, lumière invisible ; aucun rebord où se poser hors de la neige
        Set<Material> inside = new HashSet<>();
        for (int y = d.minY(); y <= d.maxY(); y++) {
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (x * x + z * z <= r * r) {
                        Material m = d.bloc(x, y, z);
                        if (m != null) {
                            inside.add(m);
                        }
                    }
                }
            }
        }
        assertEquals(Set.of(Material.SNOW_BLOCK, Material.LIGHT_BLUE_STAINED_GLASS, Material.LIGHT), inside);
        assertNull(d.bloc(r + 3, d.etageDuHaut(), 0), "du vide autour de la tour");
        assertNull(d.bloc(0, d.maxY() + 1, 0), "à ciel ouvert");
    }

    @Test
    void leFiletRattrapeSousLaHauteurDElimination() {
        DessinSpleef d = new DessinSpleef(9, 3, Material.WHITE_STAINED_GLASS);
        assertEquals(DessinSpleef.FILET, d.minY());
        assertEquals(Material.LIGHT_BLUE_STAINED_GLASS, d.bloc(0, DessinSpleef.FILET, 0));
        assertEquals(Material.LIGHT_BLUE_STAINED_GLASS, d.bloc(9, DessinSpleef.FILET, 0));
        assertFalse(d.neige(0, DessinSpleef.FILET, 0), "le filet ne se casse pas");
        // éliminé entre l'étage du bas et le filet : on tombe en dessous avant de toucher le filet
        assertTrue(d.hauteurElimination() < DessinSpleef.SOL_BAS);
        assertTrue(d.hauteurElimination() > DessinSpleef.FILET + 1, "au-dessus de qui est posé sur le filet");
        // pas de lave, pas d'eau : rien qui fasse mal
        for (int y = d.minY(); y <= d.maxY(); y++) {
            for (int x = d.minX(); x <= d.maxX(); x++) {
                for (int z = d.minZ(); z <= d.maxZ(); z++) {
                    Material m = d.bloc(x, y, z);
                    assertTrue(m == null || m == Material.SNOW_BLOCK || m == Material.LIGHT || m == d.mur()
                            || m == Material.LIGHT_BLUE_STAINED_GLASS, String.valueOf(m));
                }
            }
        }
    }

    @Test
    void lumieresInvisiblesSousChaqueEtageSeulement() {
        DessinSpleef d = new DessinSpleef(11, 3, Material.CYAN_STAINED_GLASS);
        Set<Integer> heights = new HashSet<>();
        int count = 0;
        for (int y = d.minY(); y <= d.maxY(); y++) {
            for (int x = d.minX(); x <= d.maxX(); x++) {
                for (int z = d.minZ(); z <= d.maxZ(); z++) {
                    if (d.bloc(x, y, z) == Material.LIGHT) {
                        heights.add(y);
                        count++;
                        assertEquals(-1, d.etage(y), "jamais dans un étage");
                    }
                }
            }
        }
        assertEquals(Set.of(60, 68, 76), heights, "à mi-hauteur sous chacun des trois étages");
        assertTrue(count >= 3 * 9, "assez de lumières : " + count);
    }

    @Test
    void numerosDEtages() {
        DessinSpleef d = new DessinSpleef(9, 3, Material.GLASS);
        assertEquals(0, d.etage(64));
        assertEquals(1, d.etage(72));
        assertEquals(2, d.etage(80));
        assertEquals(-1, d.etage(88), "pas de quatrième étage");
        assertEquals(-1, d.etage(65));
        assertEquals(-1, d.etage(56));
        assertFalse(d.neige(0, 65, 0));
    }

    @Test
    void tailleSelonLesJoueursEtCouleurSelonLaGraine() {
        assertEquals(9, DessinSpleef.rayonPour(1));
        assertEquals(9, DessinSpleef.rayonPour(2));
        assertEquals(11, DessinSpleef.rayonPour(4));
        assertEquals(13, DessinSpleef.rayonPour(6));
        assertEquals(15, DessinSpleef.rayonPour(8));
        Set<Material> colors = new HashSet<>();
        for (long g = 0; g < 50; g++) {
            DessinSpleef d = DessinSpleef.pour(g, 3, 3);
            assertEquals(DessinSpleef.pour(g, 3, 3).mur(), d.mur(), "même graine, même arène");
            colors.add(d.mur());
        }
        assertEquals(new HashSet<>(DessinSpleef.MURS), colors, "toutes les couleurs servent");
    }

    // ── le plan ──

    @Test
    void pointsDeDepartSurLaNeigeDeLEtageDuHautFaceAuCentre() {
        for (int n = 1; n <= 8; n++) {
            DessinSpleef d = DessinSpleef.pour(7, n, 3);
            PlanArene plan = Spleef.plan(d, n);
            assertEquals(n, plan.apparitions().size());
            Set<String> distinct = new HashSet<>();
            for (PlanArene.Point pt : plan.apparitions()) {
                int x = (int) Math.floor(pt.x());
                int z = (int) Math.floor(pt.z());
                assertEquals(d.etageDuHaut() + 1, pt.y(), "debout sur l'étage du haut");
                assertTrue(d.neige(x, d.etageDuHaut(), z), "sur la neige : " + pt);
                assertTrue(distinct.add(x + "," + z), "deux joueurs au même endroit : " + pt);
                // regarde vers le centre : le pas en avant le rapproche du centre
                double yaw = Math.toRadians(pt.yaw());
                double fx = pt.x() - Math.sin(yaw);
                double fz = pt.z() + Math.cos(yaw);
                assertTrue(Math.hypot(fx - 0.5, fz - 0.5) < Math.hypot(pt.x() - 0.5, pt.z() - 0.5),
                        "face au centre : " + pt);
            }
            assertEquals(Generateur.class, plan.generateur().getClass());
            assertSame(d, ((Generateur) plan.generateur()).dessin());
            // spectateurs au-dessus, éliminés sous l'étage du bas, bordure autour de la tour, chunks chargés
            assertTrue(plan.spectateurs().y() > d.maxY());
            assertEquals(d.hauteurElimination(), plan.yElimination());
            assertTrue(plan.bordure() / 2 >= d.rayon() + 2);
            assertTrue(plan.rayonChunks() * 16 + 16 >= d.rayon() + 2, "chunks de la tour chargés avant d'entrer");
        }
    }

    // ── les manches ──

    @Test
    void mancheFinie() {
        assertFalse(Manches.finie(3, false, false));
        assertFalse(Manches.finie(2, false, false));
        assertTrue(Manches.finie(1, false, false), "un seul debout");
        assertTrue(Manches.finie(0, false, false), "tombés ensemble");
        assertTrue(Manches.finie(3, false, true), "temps écoulé");
        assertFalse(Manches.finie(1, true, false), "seul : on continue tant qu'on est debout");
        assertTrue(Manches.finie(0, true, false));
        assertTrue(Manches.finie(1, true, true));
    }

    @Test
    void gagnantsDUneManche() {
        Participant a = JoueursDeTest.p(A, "Alice", 0);
        Participant b = JoueursDeTest.p(B, "Bob", 1);
        Participant c = JoueursDeTest.p(C, "Chloé", 2);
        JoueursDeTest.eliminer(a, 1);
        JoueursDeTest.eliminer(b, 2);
        assertEquals(List.of(c), Manches.gagnants(List.of(a, b, c)), "le dernier debout");
        // nouvelle manche, les deux derniers tombent ensemble
        List.of(a, b, c).forEach(JoueursDeTest::ranimer);
        JoueursDeTest.eliminer(a, 3);
        JoueursDeTest.eliminer(b, 4);
        JoueursDeTest.eliminer(c, 4);
        assertEquals(List.of(b, c), Manches.gagnants(List.of(a, b, c)), "tombés ensemble : à égalité");
        // au temps : tous ceux encore debout
        List.of(a, b, c).forEach(JoueursDeTest::ranimer);
        JoueursDeTest.eliminer(c, 5);
        assertEquals(List.of(a, b), Manches.gagnants(List.of(a, b, c)));
        // un joueur parti ne gagne jamais la manche
        List.of(a, b, c).forEach(JoueursDeTest::ranimer);
        JoueursDeTest.eliminer(a, 6);
        JoueursDeTest.partir(b, 7);
        JoueursDeTest.eliminer(c, 8);
        assertEquals(List.of(c), Manches.gagnants(List.of(a, b, c)));
        assertEquals(List.of(), Manches.gagnants(List.of()));
    }

    @Test
    void partieJouee() {
        assertFalse(Manches.jouee(List.of(1, 0, 0), 1, 3), "après une manche sur trois : rien n'est joué");
        assertTrue(Manches.jouee(List.of(2, 0, 0), 2, 3), "2 à 0 avec une manche à jouer : imprattrapable");
        assertFalse(Manches.jouee(List.of(1, 1, 0), 2, 3), "1 partout : la belle");
        assertFalse(Manches.jouee(List.of(2, 1), 2, 3), "2 à 1 : l'autre peut encore égaliser");
        assertTrue(Manches.jouee(List.of(2, 1), 3, 3), "toutes les manches jouées");
        assertTrue(Manches.jouee(List.of(3), 1, 5), "plus d'adversaire");
        assertTrue(Manches.jouee(List.of(), 0, 3));
        assertTrue(Manches.jouee(List.of(1, 0), 1, 1), "une seule manche");
        assertFalse(Manches.jouee(List.of(2, 2, 0), 4, 5), "égalité en tête");
        assertFalse(Manches.jouee(List.of(4, 1, 0), 5, 9), "4 à 1, quatre manches restantes");
        assertTrue(Manches.jouee(List.of(5, 0), 5, 9), "5 à 0, quatre restantes : imprattrapable");
    }

    // ── règles, registre, textes ──

    @Test
    void reglesDuSpleef() {
        Spleef s = new Spleef(ReglagesSpleef.defaut());
        assertEquals("spleef", s.id());
        assertEquals("Spleef", s.nom());
        assertEquals(Material.DIAMOND_SHOVEL, s.icone());
        assertEquals(2, s.minJoueurs());
        assertEquals(6, s.maxJoueurs());
        assertTrue(s.visible());
        Regles r = s.regles();
        assertFalse(r.pvp(), "pas de coups");
        assertTrue(r.casser());
        assertFalse(r.poser());
        assertFalse(r.chute(), "pas de dégâts de chute");
        assertFalse(r.faim());
        assertFalse(r.jeter(), "la pelle ne se jette pas");
        assertFalse(r.artisanat());
        assertEquals(GameMode.ADVENTURE, r.mode(), "aventure : seule la neige se casse (pelle)");
        assertTrue(r.spectateurs());
        assertTrue(r.dureeMaxSec() > 3 * 150, "la durée de la partie laisse jouer toutes les manches");
        Spleef seul = new Spleef(new ReglagesSpleef(false, 1, 4, 1, 60, 2, false, 3));
        assertEquals(1, seul.minJoueurs());
        assertFalse(seul.visible());
        assertEquals(1, seul.plan(1, 1).apparitions().size(), "seul : un point de départ");
    }

    @Test
    void spleefEnTeteDuMenu() {
        RegistreJeux r = new RegistreJeux();
        r.enregistrer(new Spleef(ReglagesSpleef.defaut()));
        r.enregistrer(new JeuEssai(false, 120));
        assertEquals("spleef", r.tous().getFirst().id());
        assertEquals(List.of("spleef"), r.visibles().stream().map(t -> t.id()).toList(), "l'essai reste caché");
    }

    @Test
    void textesDuTemps() {
        assertEquals("2 min 30 s", PartieSpleef.minutesTexte(150));
        assertEquals("2 min", PartieSpleef.minutesTexte(120));
        assertEquals("45 s", PartieSpleef.minutesTexte(45));
        assertEquals("1:05", PartieSpleef.minutes(65));
        assertEquals("0:00", PartieSpleef.minutes(-4));
        assertNotEquals(PartieSpleef.ENTRACTE_MS, 0);
    }
}
