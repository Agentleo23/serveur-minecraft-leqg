package fr.leqg.minijeux.jeux.cachecache;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique du Cache-cache : rôles, chasse, prises, départs, provocations, fin et récompenses. */
class TraqueTest {

    static final long CACHETTE = 40_000;
    static final long CHASSE = 360_000;

    static Map<UUID, String> joueurs(int n) {
        Map<UUID, String> m = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            m.put(new UUID(0, i + 1), "J" + (i + 1));
        }
        return m;
    }

    static Traque traque(int n, int chercheurs) {
        return new Traque(joueurs(n), 42, chercheurs, 0, CACHETTE, CHASSE, true, 20, 15);
    }

    static UUID unChercheur(Traque t) {
        return t.joueurs().stream().filter(t::chercheur).findFirst().orElseThrow();
    }

    @Test
    void chercheursTiresAuSort() {
        ReglagesCacheCache r = ReglagesCacheCache.defaut();
        assertEquals(0, r.chercheurs(1));
        assertEquals(1, r.chercheurs(2));
        assertEquals(1, r.chercheurs(8));
        assertEquals(2, r.chercheurs(9));
        assertEquals(2, r.chercheurs(15));
        Traque t = traque(10, 2);
        assertEquals(2, t.chercheurs());
        assertEquals(8, t.cacheurs());
        // même graine, même tirage ; autre graine, souvent un autre
        Traque t2 = traque(10, 2);
        for (UUID id : t.joueurs()) {
            assertEquals(t.role(id), t2.role(id));
        }
        int differents = 0;
        for (long g = 0; g < 20; g++) {
            Traque x = new Traque(joueurs(10), g, 1, 0, CACHETTE, CHASSE, true, 20, 15);
            if (!x.chercheur(new UUID(0, 1))) {
                differents++;
            }
        }
        assertTrue(differents > 10, "le premier arrivé n'est pas toujours chercheur");
        // jamais tout le monde chercheur
        assertEquals(1, traque(2, 5).cacheurs());
    }

    @Test
    void leTempsPourSeCacherPuisLaChasse() {
        Traque t = traque(5, 1);
        assertEquals(Traque.Phase.CACHETTE, t.phase());
        assertFalse(t.avancer(39_999));
        UUID ch = unChercheur(t);
        UUID ca = t.listeCacheurs().getFirst();
        assertFalse(t.trouver(ca, ch, 10_000), "pas de prise pendant qu'on se cache");
        assertTrue(t.avancer(40_000));
        assertFalse(t.avancer(41_000), "une seule fois");
        assertEquals(Traque.Phase.CHASSE, t.phase());
        assertEquals(CACHETTE + CHASSE, t.finChasse());
    }

    @Test
    void unCacheurTrouveDevientChercheur() {
        Traque t = traque(4, 1);
        t.avancer(CACHETTE);
        UUID ch = unChercheur(t);
        List<UUID> caches = t.listeCacheurs();
        assertTrue(t.trouver(caches.get(0), ch, CACHETTE + 30_000));
        assertFalse(t.trouver(caches.get(0), ch, CACHETTE + 31_000), "déjà trouvé");
        assertFalse(t.trouver(caches.get(1), caches.get(2), CACHETTE + 31_000), "un cacheur ne trouve personne");
        assertTrue(t.chercheur(caches.get(0)));
        assertTrue(t.trouve(caches.get(0)));
        assertEquals(2, t.chercheurs());
        assertEquals(2, t.cacheurs());
        // le cacheur trouvé peut trouver à son tour
        assertTrue(t.trouver(caches.get(1), caches.get(0), CACHETTE + 60_000));
        assertEquals(30_000, t.survieMs(caches.get(0), CACHETTE + 100_000));
        assertEquals(1, t.trouves(ch));
        assertEquals(1, t.trouves(caches.get(0)));
        t.juger(CACHETTE + 61_000);
        assertFalse(t.finie());
        assertTrue(t.trouver(caches.get(2), ch, CACHETTE + 90_000));
        t.juger(CACHETTE + 90_000);
        assertTrue(t.finie());
        assertEquals(Traque.Raison.TOUS_TROUVES, t.raison());
        assertFalse(t.cacheursGagnent());
        // gagnants : le chercheur du début et le cacheur trouvé qui a trouvé quelqu'un ; pas les autres
        List<String> g = t.gagnants();
        assertTrue(g.contains(t.nom(ch)));
        assertTrue(g.contains(t.nom(caches.get(0))));
        assertFalse(g.contains(t.nom(caches.get(1))));
        assertEquals("Les chercheurs gagnent !", t.phraseVictoire());
        assertEquals(List.of(t.nom(ch)), t.meilleursChercheurs());
        assertEquals(3, t.journal().size());
    }

    @Test
    void auTempsLesCacheursGagnent() {
        Traque t = traque(4, 1);
        t.avancer(CACHETTE);
        UUID ch = unChercheur(t);
        List<UUID> caches = t.listeCacheurs();
        t.trouver(caches.get(0), ch, CACHETTE + 10_000);
        t.juger(CACHETTE + CHASSE - 1);
        assertFalse(t.finie());
        t.juger(CACHETTE + CHASSE);
        assertTrue(t.finie());
        assertEquals(Traque.Raison.TEMPS, t.raison());
        assertTrue(t.cacheursGagnent());
        assertEquals(List.of(t.nom(caches.get(1)), t.nom(caches.get(2))), t.gagnants());
        assertTrue(t.explication().contains("n'ont jamais été trouvés"), t.explication());
        assertTrue(t.sousTitreFin().contains("2 cacheurs jamais trouvés"), t.sousTitreFin());
        // tenir jusqu'au bout : 36 tranches + 10 points
        assertEquals(36 + Traque.POINTS_SURVIE, t.points(caches.get(1), CACHETTE + CHASSE));
        Map.Entry<String, Long> survie = t.plusLongueSurvie(CACHETTE + CHASSE + 5000);
        assertNotNull(survie);
        assertEquals(CHASSE, survie.getValue());
    }

    @Test
    void unSeulSurvivant() {
        Traque t = traque(3, 1);
        t.avancer(CACHETTE);
        UUID ch = unChercheur(t);
        UUID a = t.listeCacheurs().get(0);
        t.trouver(a, ch, CACHETTE + 1000);
        t.juger(CACHETTE + CHASSE);
        assertTrue(t.explication().endsWith("n'a jamais été trouvé."), t.explication());
        assertTrue(t.sousTitreFin().contains("1 cacheur jamais trouvé"));
    }

    @Test
    void lesChercheursPartent() {
        Traque t = traque(4, 1);
        t.avancer(CACHETTE);
        UUID ch = unChercheur(t);
        UUID remplacant = t.partir(ch, CACHETTE + 5000);
        assertNotNull(remplacant, "trois cacheurs : l'un devient chercheur");
        assertTrue(t.chercheur(remplacant));
        assertEquals(2, t.cacheurs());
        t.juger(CACHETTE + 5000);
        assertFalse(t.finie());
        // le remplaçant part aussi : deux cacheurs, l'un remplace
        UUID r2 = t.partir(remplacant, CACHETTE + 6000);
        assertNotNull(r2);
        assertEquals(1, t.cacheurs());
        // le dernier chercheur part : un seul cacheur, personne pour le remplacer → les cacheurs gagnent
        assertNull(t.partir(r2, CACHETTE + 7000));
        t.juger(CACHETTE + 7000);
        assertTrue(t.finie());
        assertEquals(Traque.Raison.CHERCHEURS_PARTIS, t.raison());
        assertTrue(t.cacheursGagnent());
        assertEquals(1, t.gagnants().size());
        assertFalse(t.gagnants().contains(t.nom(ch)), "un joueur parti ne gagne pas");
    }

    @Test
    void lesCacheursPartent() {
        Traque t = traque(3, 1);
        t.avancer(CACHETTE);
        for (UUID c : t.listeCacheurs()) {
            t.partir(c, CACHETTE + 1000);
        }
        t.juger(CACHETTE + 1000);
        assertEquals(Traque.Raison.CACHEURS_PARTIS, t.raison());
        assertEquals(List.of(t.nom(unChercheur(t))), t.gagnants());
    }

    @Test
    void trouveSansDevenirChercheur() {
        Traque t = new Traque(joueurs(3), 1, 1, 0, CACHETTE, CHASSE, false, 0, 15);
        t.avancer(CACHETTE);
        UUID ch = unChercheur(t);
        UUID a = t.listeCacheurs().getFirst();
        assertTrue(t.trouver(a, ch, CACHETTE + 1000));
        assertTrue(t.elimine(a));
        assertFalse(t.chercheur(a));
        assertFalse(t.cacheur(a));
        assertEquals(1, t.chercheurs());
    }

    @Test
    void provocations() {
        Traque t = traque(4, 1);
        UUID a = t.listeCacheurs().getFirst();
        assertFalse(t.provoquer(a, 1000), "pas pendant qu'on se cache");
        t.avancer(CACHETTE);
        assertTrue(t.provoquer(a, CACHETTE + 1000));
        assertFalse(t.provoquer(a, CACHETTE + 2000), "attendre entre deux");
        assertEquals(14_000, t.attenteProvocation(a, CACHETTE + 2000));
        assertTrue(t.provoquer(a, CACHETTE + 16_000));
        assertEquals(2, t.provocations(a));
        assertFalse(t.provoquer(unChercheur(t), CACHETTE + 20_000), "un chercheur ne provoque pas");
        // automatiques : rien avant la moitié, puis chaque cacheur une fois toutes les 20 s, décalés
        assertTrue(t.provocationsAuto(t.moitie() - 1).isEmpty());
        Map<UUID, Integer> n = new HashMap<>();
        for (long now = t.moitie(); now < t.moitie() + 60_000; now += 250) {
            for (UUID id : t.provocationsAuto(now)) {
                n.merge(id, 1, Integer::sum);
            }
        }
        assertEquals(3, n.size());
        for (int v : n.values()) {
            assertTrue(v >= 2 && v <= 3, "toutes les 20 s : " + v);
        }
        // un cacheur trouvé ne provoque plus
        UUID b = t.listeCacheurs().get(1);
        t.trouver(b, unChercheur(t), t.moitie() + 61_000);
        for (long now = t.moitie() + 61_000; now < t.moitie() + 120_000; now += 250) {
            assertFalse(t.provocationsAuto(now).contains(b));
        }
    }

    @Test
    void seulCestUneVisite() {
        Traque t = new Traque(joueurs(1), 3, 1, 0, CACHETTE, CHASSE, true, 20, 15);
        assertTrue(t.solo());
        assertEquals(0, t.chercheurs());
        assertEquals(1, t.cacheurs());
        t.avancer(CACHETTE);
        t.juger(CACHETTE + 1000);
        assertFalse(t.finie());
        t.juger(CACHETTE + CHASSE);
        assertTrue(t.finie());
        assertTrue(t.gagnants().isEmpty());
        assertEquals("Visite terminée", t.phraseVictoire());
        assertFalse(t.provoquer(t.listeCacheurs().getFirst(), CACHETTE + 2000));
    }

    @Test
    void meilleurDeguisement() {
        Traque t = traque(4, 1);
        List<UUID> c = t.listeCacheurs();
        t.deguiser(c.get(0), "un tonneau");
        t.deguiser(c.get(1), "une enclume");
        t.solide(c.get(0), 4000);
        assertNull(t.meilleurDeguisement(), "moins de 5 s : pas de récompense");
        t.solide(c.get(0), 2000);
        t.solide(c.get(1), 9000);
        assertEquals(Map.entry(t.nom(c.get(1)), "une enclume"), t.meilleurDeguisement());
    }

    @Test
    void camouflage() {
        Camouflage c = new Camouflage(4000);
        assertEquals(Camouflage.Changement.RIEN, c.position(10.3, 64, 5.7, 0, true));
        assertEquals(0.5f, c.progres(2000), 1e-6);
        assertEquals(Camouflage.Changement.RIEN, c.position(10.35, 64, 5.72, 3999, true), "tout petit écart : immobile");
        assertEquals(Camouflage.Changement.SOLIDE, c.position(10.3, 64, 5.7, 4000, true));
        assertTrue(c.solide());
        assertEquals(10, c.x());
        assertEquals(64, c.y());
        assertEquals(5, c.z());
        assertEquals(Camouflage.Changement.RIEN, c.position(10.3, 64, 5.7, 9000, true));
        assertEquals(Camouflage.Changement.MOBILE, c.position(10.6, 64, 5.7, 9050, true));
        assertFalse(c.solide());
        // case occupée : jamais solide
        Camouflage d = new Camouflage(1000);
        d.position(0, 64, 0, 0, false);
        assertEquals(Camouflage.Changement.RIEN, d.position(0, 64, 0, 5000, false));
        assertEquals(Camouflage.Changement.SOLIDE, d.position(0, 64, 0, 5050, true));
        assertTrue(d.casser(6000));
        assertEquals(Camouflage.Changement.RIEN, d.position(0, 64, 0, 6500, true), "il faut rester immobile de nouveau");
        assertEquals(Camouflage.Changement.SOLIDE, d.position(0, 64, 0, 7000, true));
        // un saut casse aussi
        assertEquals(Camouflage.Changement.MOBILE, d.position(0, 64.5, 0, 7100, true));
    }

    @Test
    void rayon() {
        // un regard droit devant vers un bloc à 3 blocs
        double t = Camouflage.rayon(0.5, 65.6, 0.5, 0, 0, 1, 5, 0, 65, 3, 1, 66, 4);
        assertEquals(2.5, t, 1e-9);
        // à côté : manqué
        assertEquals(-1, Camouflage.rayon(0.5, 65.6, 0.5, 0, 0, 1, 5, 2, 65, 3, 3, 66, 4));
        // trop loin
        assertEquals(-1, Camouflage.rayon(0.5, 65.6, 0.5, 0, 0, 1, 2, 0, 65, 3, 1, 66, 4));
        // en biais, vers le bas
        double n = Math.sqrt(2);
        assertTrue(Camouflage.rayon(0.5, 66, 0.5, 0, -1 / n, 1 / n, 5, 0, 63, 2, 1, 64.5, 3) > 0);
        // derrière soi : non
        assertEquals(-1, Camouflage.rayon(0.5, 65.6, 0.5, 0, 0, -1, 5, 0, 65, 3, 1, 66, 4));
    }

    @Test
    void lireLesCartes() {
        assertEquals(CarteCacheCache.VILLAGE, CarteCacheCache.lire("village"));
        assertEquals(CarteCacheCache.MANOIR, CarteCacheCache.lire("Le Manoir hanté"));
        assertEquals(CarteCacheCache.ENTREPOT, CarteCacheCache.lire("l'entrepôt"));
        assertEquals(CarteCacheCache.ENTREPOT, CarteCacheCache.lire("L'Entrepôt du QG"));
        assertNull(CarteCacheCache.lire("volcan"));
        Map<UUID, CarteCacheCache> v = new HashMap<>();
        assertNull(CarteCacheCache.depouiller(v, 1));
        v.put(UUID.randomUUID(), CarteCacheCache.MANOIR);
        v.put(UUID.randomUUID(), CarteCacheCache.MANOIR);
        v.put(UUID.randomUUID(), CarteCacheCache.VILLAGE);
        assertEquals(CarteCacheCache.MANOIR, CarteCacheCache.depouiller(v, 1));
        assertEquals(CarteCacheCache.ENTREPOT, CarteCacheCache.choisir(CarteCacheCache.ENTREPOT, null, 4));
        assertEquals(CarteCacheCache.VILLAGE, CarteCacheCache.choisir(CarteCacheCache.ENTREPOT,
                CarteCacheCache.VILLAGE, 4));
    }

    @Test
    void deguisementTitre() {
        assertEquals("Tonneau", new Deguisement("tonneau", "un tonneau", "barrel[facing=up,open=false]").titre());
        assertEquals("Botte de foin", new Deguisement("foin", "une botte de foin", "hay_block[axis=y]").titre());
        assertEquals("minecraft:barrel", new Deguisement("tonneau", "un tonneau", "barrel[facing=up]").bloc());
    }

    /** Contre-vérification : un camp vide avant la chasse n'est pas une victoire de l'autre camp (partie arrêtée). */
    @Test
    void unCampVideAvantLaChasse() {
        // à deux : le chercheur part pendant le temps pour se cacher
        Traque t = traque(2, 1);
        assertFalse(t.injouableAvantLaChasse());
        UUID ch = unChercheur(t);
        assertNull(t.partir(ch, 5_000), "un seul cacheur : personne à promouvoir");
        assertTrue(t.injouableAvantLaChasse(), "plus de chercheur avant la chasse : on ne joue pas");
        // à trois : le chercheur part pendant le temps pour se cacher ; un cacheur est promu, la partie continue (il
        // attend avec les chercheurs : la phase reste celle du temps pour se cacher)
        Traque u = traque(3, 1);
        UUID elu = u.partir(unChercheur(u), 5_000);
        assertNotNull(elu);
        assertTrue(u.chercheur(elu));
        assertEquals(Traque.Phase.CACHETTE, u.phase());
        assertFalse(u.injouableAvantLaChasse());
        // tous les cacheurs partent avant la chasse
        Traque v = traque(3, 1);
        for (UUID id : v.listeCacheurs()) {
            v.partir(id, 1_000);
        }
        assertTrue(v.injouableAvantLaChasse());
        // pendant la chasse, c'est une vraie fin (l'autre camp gagne)
        Traque w = traque(2, 1);
        w.avancer(CACHETTE);
        w.partir(unChercheur(w), CACHETTE + 1_000);
        assertFalse(w.injouableAvantLaChasse());
        w.juger(CACHETTE + 1_000);
        assertTrue(w.cacheursGagnent());
        // seul : une visite, jamais « injouable »
        assertFalse(traque(1, 0).injouableAvantLaChasse());
    }

    /** Contre-vérification : immobile sur une case où l'on ne peut pas se figer (tapis, dalle), on le lui dit. */
    @Test
    void coinceSurUneCaseImpossible() {
        Camouflage c = new Camouflage(4000);
        c.position(0.5, 64.0625, 0.5, 0, false);
        assertFalse(c.coince(3999, false), "pas encore");
        assertTrue(c.coince(4000, false));
        assertFalse(c.coince(4000, true), "case possible : il va se figer");
        assertEquals(Camouflage.Changement.SOLIDE, c.position(0.5, 64.0625, 0.5, 4100, true));
        assertFalse(c.coince(5000, false), "déjà un vrai bloc");
        assertFalse(new Camouflage(4000).coince(10_000, false), "jamais vu : pas coincé");
    }
}
