package fr.leqg.loupgarou.coeur;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Maisons, entrées, mairie, zone limite et voisins (§ 2, § 0 bis, § 0 ter). */
class LieuxTest {

    private final Lieux l = Lieux.DEFAUT;

    private static Point p(double x, double y, double z) {
        return new Point("world", x, y, z);
    }

    private static UUID id(String n) {
        return UUID.nameUUIDFromBytes(n.getBytes());
    }

    @Test
    void zoneDeLaMaison() {
        Maison m = new Maison(p(0, 64, 0), null);
        assertTrue(l.dansMaison(m, p(10, 64, 0)));
        assertTrue(l.dansMaison(m, p(6, 70, 6)));
        assertFalse(l.dansMaison(m, p(8, 64, 8)), "11,3 blocs à plat");
        assertFalse(l.dansMaison(m, p(0, 71, 0)), "7 blocs plus haut");
        assertFalse(l.dansMaison(m, new Point("world_nether", 0, 64, 0)));
    }

    @Test
    void laMaisonLaPlusProcheQuandDeuxZonesSeTouchent() {
        Map<UUID, Maison> ms = new LinkedHashMap<>();
        ms.put(id("A"), new Maison(p(0, 64, 0), null));
        ms.put(id("B"), new Maison(p(16, 64, 0), null));
        assertEquals(id("A"), l.maisonOu(ms, p(7, 64, 0)));
        assertEquals(id("B"), l.maisonOu(ms, p(9, 64, 0)));
        assertNull(l.maisonOu(ms, p(0, 64, 40)));
    }

    @Test
    void refusDeLaMaison() {
        Map<String, Maison> autres = Map.of("Max", new Maison(p(0, 64, 0), null));
        String r = l.refusMaison(p(10, 64, 0), autres, null);
        assertEquals("Trop près de la maison de Max (10 blocs) : il faut au moins 16 blocs entre deux maisons.", r);
        assertNull(l.refusMaison(p(16, 64, 0), autres, null));
        assertNotNull(l.refusMaison(p(100, 64, 15), Map.of(), p(100, 64, 0)), "dans la zone de la mairie");
        assertNull(l.refusMaison(p(100, 64, 21), Map.of(), p(100, 64, 0)));
    }

    @Test
    void entreeDevantLaPorte() {
        Maison m = new Maison(p(0, 64, 0), null);
        assertNull(l.refusEntree(m, p(12, 63, 0)));
        assertTrue(l.refusEntree(m, p(20, 64, 0)).startsWith("Trop loin de ta maison (20 blocs)"));
        assertEquals("Trop haut par rapport à ta maison (26 blocs d'écart) : l'entrée se déclare devant ta porte,"
                + " à peu près au même niveau.", l.refusEntree(m, p(0, 90, 0)));
        assertTrue(l.refusEntree(m, p(3, 30, 0)).startsWith("Trop bas par rapport à ta maison (34 blocs d'écart)"));
        assertEquals("L'entrée doit être dans le même monde que ta maison.",
                l.refusEntree(m, new Point("autre", 0, 64, 0)));
        assertFalse(m.complete());
        assertTrue(m.avecEntree(p(5, 64, 0)).complete());
    }

    @Test
    void mairie() {
        Point mairie = p(0, 64, 0);
        assertTrue(l.dansMairie(mairie, p(20, 64, 0)));
        assertFalse(l.dansMairie(mairie, p(21, 64, 0)));
        assertNotNull(l.refusMairie(p(0, 64, 0), Map.of("Léo", new Maison(p(15, 64, 0), null))));
        assertNull(l.refusMairie(p(0, 64, 0), Map.of("Léo", new Maison(p(25, 64, 0), null))));
        assertTrue(Lieux.dansZone(mairie, p(499, 200, 0), 500));
        assertFalse(Lieux.dansZone(mairie, p(400, 0, 400), 500));
    }

    @Test
    void voisinsLesDeuxMaisonsVivantesLesPlusProches() {
        Map<UUID, Maison> ms = new LinkedHashMap<>();
        ms.put(id("A"), new Maison(p(0, 64, 0), null));
        ms.put(id("B"), new Maison(p(20, 64, 0), null));
        ms.put(id("C"), new Maison(p(40, 64, 0), null));
        ms.put(id("D"), new Maison(p(-30, 64, 0), null));
        ms.put(id("E"), new Maison(p(500, 64, 0), null));
        List<UUID> vivants = List.of(id("A"), id("B"), id("C"), id("D"), id("E"));
        assertEquals(List.of(id("B"), id("D")), Lieux.voisins(id("A"), ms, vivants));
        assertEquals(List.of(id("D"), id("C")), Lieux.voisins(id("A"), ms, List.of(id("A"), id("C"), id("D"))),
                "B est mort : on passe au suivant");
        assertEquals(List.of(), Lieux.voisins(id("Z"), ms, vivants));
    }

    @Test
    void directions() {
        Point o = p(0, 64, 0);
        assertEquals("au nord", Lieux.direction(o, p(0, 64, -100)));
        assertEquals("à l'est", Lieux.direction(o, p(100, 64, 0)));
        assertEquals("au sud", Lieux.direction(o, p(0, 64, 100)));
        assertEquals("à l'ouest", Lieux.direction(o, p(-100, 64, 0)));
        assertEquals("au nord-est", Lieux.direction(o, p(70, 64, -70)));
        assertEquals("au sud-ouest", Lieux.direction(o, p(-70, 64, 70)));
        assertEquals("ici même", Lieux.direction(o, o));
    }

    @Test
    void pointsSurLeDisque() {
        Maison m = new Maison(p(1.5, 64, -3.25), p(4, 63, -3));
        assertEquals(m, Maison.depuisMap(m.versMap()));
        assertNull(Maison.depuisMap(Map.of("monde", "world")));
        assertNull(Point.depuisMap(null));
        assertEquals("1, 64, -4", p(1.5, 64, -3.25).texte());
        Map<String, Object> autreMonde = new LinkedHashMap<>(m.versMap());
        autreMonde.put("entree", new Point("nether", 0, 0, 0).versMap());
        assertNull(Maison.depuisMap(autreMonde).entree(), "une entrée dans un autre monde est ignorée");
    }
}
