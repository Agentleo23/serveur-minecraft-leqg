package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.meurtre.Ornement;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ce que le directeur artistique a demandé, vérifié : pas de cachette dans le noir, des pancartes sans balises visibles,
 * des départs dégagés, un menu centré qui dit où se cacher, les égalités et les frôlements du récapitulatif.
 */
class RetouchesCacheCacheTest {

    /** Deux graines : la carte du jour change, les règles restent vraies. */
    static final long[] GRAINES = {7, 2026};

    @Test
    void aucuneCachetteDansLeNoir() {
        for (long g : GRAINES) {
            for (CarteCacheCache c : CarteCacheCache.values()) {
                PlanCache d = c.dessiner(g);
                Parcours pa = new Parcours(d.maquette(), d.jeu());
                PlanArene.Point s = d.departs().getFirst();
                Set<Long> vu = pa.atteint((int) Math.floor(s.x()), (int) Math.floor(s.y()), (int) Math.floor(s.z()));
                // le Manoir est de nuit : seule la lumière des lampes compte
                Eclairage l = new Eclairage(d.maquette(), d.jeu(), c != CarteCacheCache.MANOIR);
                List<String> sombres = new ArrayList<>();
                int abrites = 0;
                for (long k : vu) {
                    int[] p = Parcours.pos(k);
                    if (!l.couvert(p[0], p[1], p[2])) {
                        continue;
                    }
                    abrites++;
                    if (l.vue(p[0], p[1], p[2]) < 7) {
                        sombres.add(p[0] + " " + p[1] + " " + p[2] + " (" + l.vue(p[0], p[1], p[2]) + ")");
                    }
                }
                assertTrue(abrites > 300, c + " : on marche à l'abri quelque part");
                assertTrue(sombres.isEmpty(), c + " (graine " + g + ") : des cases dans le noir, par exemple "
                        + sombres.stream().limit(10).toList());
            }
        }
    }

    @Test
    void laLumiereSeCalculeCommeDansMinecraft() {
        Maquette m = new Maquette();
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                m.poser(x, 0, z, "stone");
                m.poser(x, 4, z, "stone");
            }
        }
        m.poser(0, 3, 0, "lantern[hanging=true,waterlogged=false]");
        m.poser(3, 1, 0, "stone");
        m.poser(3, 2, 0, "stone");
        Eclairage e = new Eclairage(m, new int[]{-5, 1, -5, 5, 3, 5}, false);
        assertEquals(15, e.lampes(0, 3, 0));
        assertEquals(13, e.lampes(0, 1, 0), "deux cases plus bas");
        assertEquals(11, e.lampes(2, 1, 0));
        assertEquals(9, e.lampes(4, 1, 0), "le mur se contourne par-dessus : 6 pas");
        assertTrue(e.couvert(0, 1, 0));
        assertTrue(e.place(1, 1, 1));
        assertFalse(e.place(3, 1, 0), "dans un mur");
        assertEquals(9, Eclairage.source("candle[candles=3,lit=true,waterlogged=false]"));
        assertEquals(0, Eclairage.source("candle[candles=3,lit=false,waterlogged=false]"));
        assertEquals(0, Eclairage.source("furnace[facing=south,lit=false]"));
        assertEquals(10, Eclairage.source("soul_lantern[hanging=false,waterlogged=false]"));
    }

    @Test
    void lesPancartesSeLisentSansBalises() {
        for (long g : GRAINES) {
            for (CarteCacheCache c : CarteCacheCache.values()) {
                int n = 0;
                for (Ornement o : c.dessiner(g).ornements()) {
                    if (!(o instanceof Ornement.Pancarte p)) {
                        continue;
                    }
                    n++;
                    for (String ligne : p.lignes()) {
                        boolean gras = ligne.startsWith(Ornement.GRAS);
                        String t = gras ? ligne.substring(Ornement.GRAS.length()) : ligne;
                        assertFalse(t.contains("<") || t.contains(">"), c + " : balise visible dans « " + ligne + " »");
                        assertTrue(largeur(t, gras) <= 90, c + " : ligne trop longue pour une pancarte : « " + t
                                + " » (" + largeur(t, gras) + " pixels sur 90)");
                    }
                }
                assertTrue(n >= 5, c + " : des pancartes");
            }
        }
    }

    /** La largeur d'une ligne en pixels, avec la police de Minecraft (une pancarte en montre 90). */
    static int largeur(String t, boolean gras) {
        int l = 0;
        for (char ch : t.toCharArray()) {
            int w = switch (ch) {
                case 'i', '!', '\'', '.', ',', ':', ';', '|' -> 2;
                case 'l', '`' -> 3;
                case 't', 'I', ' ', '[', ']', '"', '*' -> 4;
                case 'f', 'k', '<', '>', '(', ')', '{', '}' -> 5;
                case '@', '~' -> 7;
                default -> 6;
            };
            l += w + (gras ? 1 : 0);
        }
        return l;
    }

    @Test
    void lesDepartsSontDegages() {
        for (long g : GRAINES) {
            for (CarteCacheCache c : CarteCacheCache.values()) {
                PlanCache d = c.dessiner(g);
                Set<String> vus = new HashSet<>();
                for (PlanArene.Point p : d.departs()) {
                    int x = (int) Math.floor(p.x());
                    int y = (int) Math.floor(p.y());
                    int z = (int) Math.floor(p.z());
                    assertTrue(vus.add(x + " " + z), c + " : deux départs au même endroit");
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            assertTrue(libre(d.maquette(), x + dx, y, z + dz) && libre(d.maquette(), x + dx, y + 1,
                                    z + dz), c + " : le départ " + x + " " + y + " " + z + " est collé à "
                                    + d.maquette().id(x + dx, y, z + dz) + " / " + d.maquette().id(x + dx, y + 1, z + dz));
                        }
                    }
                }
            }
        }
    }

    private static boolean libre(Maquette m, int x, int y, int z) {
        String id = m.id(x, y, z);
        return id == null || id.endsWith("_carpet") || id.endsWith("short_grass") || id.endsWith("fern")
                || id.endsWith("dead_bush") || id.endsWith("dandelion") || id.endsWith("poppy")
                || id.endsWith("_tulip") || id.endsWith("cornflower") || id.endsWith("oxeye_daisy")
                || id.endsWith("azure_bluet") || id.endsWith("allium");
    }

    @Test
    void chaqueDeguisementDitOuSeCacher() {
        for (CarteCacheCache c : CarteCacheCache.values()) {
            PlanCache d = c.dessiner(7);
            Map<String, PlanCache.Cachettes> m = d.cachettes();
            assertEquals(d.deguisements().size(), m.size());
            int avecCoin = 0;
            for (Deguisement g : d.deguisements()) {
                PlanCache.Cachettes ca = m.get(g.id());
                assertNotNull(ca);
                assertTrue(ca.nombre() >= 3, c + " : " + g.id() + " n'a que " + ca.nombre() + " exemplaires");
                assertTrue(ca.coins().size() <= 2);
                if (!ca.coins().isEmpty()) {
                    avecCoin++;
                }
            }
            assertEquals(d.deguisements().size(), avecCoin, c + " : chaque déguisement a au moins un bon coin");
        }
    }

    @Test
    void lesZonesTiennentCompteDeLaHauteur() {
        PlanCache.Zone z = new PlanCache.Zone("l'étage", 0, 0, 10, 10, 70, 75);
        assertTrue(z.contient(5, 72, 5));
        assertFalse(z.contient(5, 65, 5), "le rez-de-chaussée n'est pas l'étage");
        assertTrue(new PlanCache.Zone("partout", 0, 0, 10, 10).contient(5, -60, 5));
    }

    @Test
    void leMenuEstCentre() {
        assertArrayEquals(new int[]{10, 11, 12, 13, 14, 15, 16}, MenuDeguisement.cases(7, 1));
        assertArrayEquals(new int[]{12, 14}, MenuDeguisement.cases(2, 1), "deux choix : le milieu reste libre");
        assertArrayEquals(new int[]{11, 12, 13, 14, 15}, MenuDeguisement.cases(5, 1));
        int[] treize = MenuDeguisement.cases(13, 2);
        assertEquals(13, treize.length);
        assertEquals(10, treize[0], "le premier choix reste en case 10");
        assertEquals(11, treize[1]);
        Set<Integer> vus = new HashSet<>();
        for (int s : treize) {
            assertTrue(vus.add(s));
            assertTrue(s % 9 != 0 && s % 9 != 8, "jamais au bord");
            assertTrue(s >= 9 && s < 27);
        }
        assertFalse(vus.contains(22), "six choix sur la deuxième rangée : le milieu reste libre");
    }

    // ── le récapitulatif : égalités et frôlements ──

    @Test
    void lesEgalitesSontToutesCitees() {
        Traque t = TraqueTest.traque(5, 1);
        t.avancer(TraqueTest.CACHETTE);
        List<UUID> c = t.listeCacheurs();
        t.deguiser(c.get(0), "citrouille lumineuse");
        t.deguiser(c.get(1), "tonneau");
        t.deguiser(c.get(2), "foin");
        t.solide(c.get(0), 130_400);
        t.solide(c.get(1), 130_900);
        t.solide(c.get(2), 4_000);
        List<Traque.Recompense> r = t.meilleursDeguisements();
        assertEquals(2, r.size(), "égalité à la seconde près");
        assertEquals("citrouille lumineuse", r.get(0).deguisement());
        assertEquals(130_400, r.get(0).solideMs());
        long fin = TraqueTest.CACHETTE + TraqueTest.CHASSE;
        Map.Entry<List<String>, Long> s = t.plusLonguesSurvies(fin);
        assertNotNull(s);
        assertEquals(4, s.getKey().size(), "personne n'est trouvé : tous à égalité");
        assertEquals(TraqueTest.CHASSE, s.getValue());
    }

    @Test
    void lesFrolementsSeComptentPendantLaChasse() {
        Traque t = TraqueTest.traque(4, 1);
        List<UUID> c = t.listeCacheurs();
        UUID ch = TraqueTest.unChercheur(t);
        t.froler(c.get(0));
        assertEquals(0, t.frolements(c.get(0)), "pas pendant qu'on se cache");
        t.avancer(TraqueTest.CACHETTE);
        t.froler(c.get(0));
        t.froler(c.get(0));
        t.froler(c.get(1));
        t.froler(c.get(1));
        t.froler(c.get(2));
        t.froler(ch);
        assertEquals(0, t.frolements(ch), "un chercheur ne se fait pas frôler");
        Map.Entry<List<String>, Integer> f = t.plusFroles();
        assertNotNull(f);
        assertEquals(2, f.getValue());
        assertEquals(2, f.getKey().size());
        // trouvé : il ne compte plus pour le sang-froid
        assertTrue(t.trouver(c.get(0), ch, TraqueTest.CACHETTE + 10_000));
        f = t.plusFroles();
        assertNotNull(f);
        assertEquals(List.of(t.nom(c.get(1))), f.getKey());
        assertNull(TraqueTest.traque(3, 1).plusFroles(), "personne de frôlé : rien à dire");
    }

    @Test
    void lesDeguisementsSeDisentSansArticle() {
        for (CarteCacheCache c : CarteCacheCache.values()) {
            for (Deguisement d : c.dessiner(7).deguisements()) {
                String s = d.simple();
                assertFalse(s.startsWith("un ") || s.startsWith("une ") || s.startsWith("des "), s);
                assertEquals(s.substring(0, 1).toLowerCase(java.util.Locale.ROOT), s.substring(0, 1), s);
            }
        }
    }
}
