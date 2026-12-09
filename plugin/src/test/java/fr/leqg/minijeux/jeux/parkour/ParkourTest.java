package fr.leqg.minijeux.jeux.parkour;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure du Parkour et du Dropper : sauts, chronos, classement, records, cartes. */
class ParkourTest {

    @Test
    void lesPorteesDuSautSontCellesDeMinecraft() {
        // un saut en courant sur du plat : un peu plus de 3,5 blocs de déplacement du centre (4 blocs de vide au plus)
        double plat = Physique.portee(0, Physique.Elan.LANCE);
        assertTrue(plat > 3.5 && plat < 4.0, "plat lancé " + plat);
        double arrete = Physique.portee(0, Physique.Elan.ARRETE);
        assertTrue(arrete > 2.6 && arrete < plat, "plat arrêté " + arrete);
        // plus haut, moins loin ; plus bas, plus loin
        assertTrue(Physique.portee(1, Physique.Elan.LANCE) < plat);
        assertTrue(Physique.portee(-2, Physique.Elan.LANCE) > plat);
        // on monte d'un bloc et quart au plus
        assertTrue(Physique.HAUTEUR_MAX > 1.2 && Physique.HAUTEUR_MAX < 1.3, "hauteur " + Physique.HAUTEUR_MAX);
        assertEquals(-1, Physique.portee(1.5, Physique.Elan.LANCE));
        // la vitesse de chute plafonne vers 3,9 blocs par tick
        assertTrue(Math.abs(Physique.vitesseLimite() - 3.92) < 0.01);
        double[] d = Physique.descente(10);
        assertTrue(d.length >= 15 && d.length <= 20, "10 blocs en " + d.length + " ticks");
    }

    @Test
    void lEcartEntreDeuxAppuis() {
        Plateforme a = new Plateforme(0, 0, 0, 0, 10, Plateforme.Forme.BLOC, 0, false, false);
        Plateforme b = new Plateforme(3, 0, 3, 0, 10, Plateforme.Forme.BLOC, 0, false, false);
        // deux blocs de vide : le centre franchit 2 - 0,6
        assertEquals(1.4, a.ecart(b), 1e-9);
        Plateforme c = new Plateforme(3, 0, 3, 0, 10, Plateforme.Forme.BARRIERE, 0, false, false);
        assertEquals(1.775, a.ecart(c), 1e-9);
        assertEquals(11.5, c.dessus(), 1e-9);
        Plateforme d = new Plateforme(1, 0, 1, 0, 10, Plateforme.Forme.BLOC, 0, false, false);
        assertEquals(0, a.ecart(d), 1e-9);
        assertTrue(a.dessus(0.5, 11, 0.5, 1));
        assertFalse(a.dessus(2, 11, 0.5, 1));
        assertEquals(3, new Plateforme(0, 0, 2, 0, 1, Plateforme.Forme.BLOC, 0, false, false).elan(b), 0.01);
    }

    @Test
    void leChrono() {
        assertEquals("0:07.25", Chrono.texte(7_250));
        assertEquals("1:23.40", Chrono.texte(83_400));
        assertEquals("0:00.00", Chrono.texte(-5));
        assertEquals("1:05", Chrono.court(65));
        assertEquals("1er", Chrono.rang(1));
        assertEquals("3e", Chrono.rang(3));
        assertEquals("+1.20 s", Chrono.ecart(1_200));
        assertEquals("-0.35 s", Chrono.ecart(-350));
    }

    @Test
    void leClassementDUneCourse() {
        Course.Coureur a = new Course.Coureur("A", 52_000, 5, 52_000, 2);
        Course.Coureur b = new Course.Coureur("B", 50_000, 5, 50_000, 1);
        Course.Coureur c = new Course.Coureur("C", -1, 3, 40_000, 0);
        Course.Coureur d = new Course.Coureur("D", -1, 3, 30_000, 0);
        Course.Coureur e = new Course.Coureur("E", -1, 0, 0, 0);
        List<Course.Coureur> l = Course.classer(List.of(e, c, a, d, b));
        assertEquals(List.of("B", "A", "D", "C", "E"), l.stream().map(Course.Coureur::nom).toList());
        assertEquals("B", Course.vainqueur(l).nom());
        assertEquals("D", Course.vainqueur(List.of(c, d, e)).nom());
        assertNull(Course.vainqueur(List.of(e)));
        assertFalse(Course.tousArrives(List.of(a, c)));
        assertTrue(Course.tousArrives(List.of(a, b)));
        assertFalse(Course.tousArrives(List.of()));
    }

    @Test
    void lesRecords() {
        assertEquals("mj.parkour.meilleur-temps-toits", Records.cle(CarteParkour.TOITS));
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        Map<UUID, Long> t = new HashMap<>();
        assertNull(Records.meilleur(t));
        t.put(u1, 61_000L);
        t.put(u2, 58_500L);
        assertEquals(new Records.Record(u2, 58_500), Records.meilleur(t));
        assertTrue(Records.bat(58_000, 58_500L));
        assertFalse(Records.bat(59_000, 58_500L));
        assertTrue(Records.bat(70_000, null));
        assertFalse(Records.bat(0, null));
    }

    @Test
    void lesCartes() {
        assertEquals(3, CarteParkour.du(Mode.PARKOUR).size());
        assertEquals(3, CarteParkour.du(Mode.DROPPER).size());
        assertEquals(6, CarteParkour.du(null).size());
        assertEquals(CarteParkour.TOITS, CarteParkour.lire("Les Toits du QG"));
        assertEquals(CarteParkour.TOUR, CarteParkour.lire("la tour"));
        assertEquals(CarteParkour.MINE, CarteParkour.lire("puits de la mine"));
        assertEquals(CarteParkour.CIEL, CarteParkour.lire("ciel"));
        assertEquals(CarteParkour.VOLCAN, CarteParkour.lire("VOLCAN"));
        assertNull(CarteParkour.lire("auto"));
        assertNull(CarteParkour.lire(null));
        for (long g = 0; g < 50; g++) {
            assertEquals(Mode.DROPPER, CarteParkour.choisir(null, Mode.DROPPER, null, g).mode());
            assertEquals(CarteParkour.CIEL, CarteParkour.choisir(CarteParkour.CIEL, null, null, g));
            assertEquals(CarteParkour.JUNGLE, CarteParkour.choisir(CarteParkour.CIEL, null, CarteParkour.JUNGLE, g));
        }
        Map<String, CarteParkour> votes = new HashMap<>();
        assertNull(CarteParkour.depouiller(votes, 1));
        votes.put("a", CarteParkour.MINE);
        votes.put("b", CarteParkour.MINE);
        votes.put("c", CarteParkour.TOITS);
        assertEquals(CarteParkour.MINE, CarteParkour.depouiller(votes, 1));
    }

    @Test
    void lesReglagesParDefaut() {
        ReglagesParkour r = ReglagesParkour.defaut();
        assertEquals(1, r.joueursMin());
        assertEquals(15, r.joueursMax());
        assertEquals(300, r.tempsLimite(Mode.PARKOUR));
        assertEquals(240, r.tempsLimite(Mode.DROPPER));
        assertTrue(r.voteOuvert());
        assertTrue(r.dureeMaxSec() > 300);
    }

    @Test
    void leRetourAuPointEtLaChute() {
        Parcours pc = (Parcours) CarteParkour.TOITS.dessiner(1);
        Plateforme d = pc.depart();
        assertEquals(0, pc.pointSous(d.milieuX(), d.dessus(), d.milieuZ()));
        assertTrue(pc.perdu(0, d.milieuX(), pc.seuil(0) - 0.1, d.milieuZ()));
        assertTrue(pc.perdu(0, d.milieuX(), d.dessus(), d.milieuZ() + 30));
        assertEquals(0, pc.avancee(0, d.milieuX(), d.milieuZ()), 1e-9);
        assertEquals(1, pc.avancee(pc.etapes(), 0, 0), 1e-9);
    }

    @Test
    void lesPuits() {
        Chute ch = (Chute) CarteParkour.TOUR.dessiner(1);
        Niveau n = ch.niveaux().getFirst();
        assertFalse(n.tombe(n.haut()));
        assertFalse(n.tombe(n.haut() - 2));
        assertTrue(n.tombe(n.haut() - 3));
        double ex = (n.eau().x1() + n.eau().x2()) / 2;
        double ez = (n.eau().z1() + n.eau().z2()) / 2;
        assertTrue(n.dansLEau(ex, n.eau().y2() - 0.5, ez));
        assertFalse(n.dansLEau(ex, n.haut(), ez));
        assertTrue(n.horsDuPuits(ex + 13, n.haut() - 10, ez));
        assertFalse(n.horsDuPuits(ex, n.haut() - 10, ez));
        assertEquals(0, n.avancee(n.haut()), 1e-9);
    }
}
