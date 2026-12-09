package fr.leqg.minijeux.jeux.manhunt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.leqg.core.espace.MondesLies;
import fr.leqg.minijeux.jeu.PlanArene;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManhuntLogiqueTest {

    private static List<UUID> joueurs(int n) {
        List<UUID> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            l.add(new UUID(7, i));
        }
        return l;
    }

    @Test
    void nombreDeCoureurs() {
        ReglagesManhunt r = ReglagesManhunt.defaut();
        assertEquals(1, r.nombreDeCoureurs(1), "seul : coureur (entraînement)");
        assertEquals(1, r.nombreDeCoureurs(2));
        assertEquals(1, r.nombreDeCoureurs(5));
        assertEquals(2, r.nombreDeCoureurs(6));
        assertEquals(2, r.nombreDeCoureurs(15));
        ReglagesManhunt cinq = new ReglagesManhunt(true, 2, 15, 5, 6, true, 25, 90, 1, 120, false,
                org.bukkit.Difficulty.NORMAL, 1, null, true);
        assertEquals(1, cinq.nombreDeCoureurs(2), "toujours au moins un chasseur");
        assertEquals(3, cinq.nombreDeCoureurs(4));
        assertEquals(5, cinq.nombreDeCoureurs(15));
        assertEquals(25 + 90 * 60, r.dureeMaxSec());
        assertTrue(r.voteOuvert());
    }

    @Test
    void rolesVolontairesDAbord() {
        List<UUID> j = joueurs(8);
        for (long g = 0; g < 200; g++) {
            Set<UUID> c = Roles.coureurs(j, List.of(j.get(3)), 2, g);
            assertEquals(2, c.size());
            assertTrue(c.contains(j.get(3)), "le volontaire court toujours");
            Set<UUID> trois = Roles.coureurs(j, List.of(j.get(1), j.get(2), j.get(5)), 2, g);
            assertEquals(2, trois.size());
            assertTrue(Set.of(j.get(1), j.get(2), j.get(5)).containsAll(trois), "trop de volontaires : tirés entre eux");
            Set<UUID> etranger = Roles.coureurs(j, List.of(new UUID(9, 9)), 1, g);
            assertEquals(1, etranger.size());
            assertTrue(j.containsAll(etranger), "un volontaire hors de la partie est ignoré");
        }
        assertEquals(3, Roles.coureurs(joueurs(3), List.of(), 10, 1).size(), "jamais plus que de joueurs");
        assertTrue(Roles.coureurs(List.of(), List.of(), 2, 1).isEmpty());
        // le tirage change avec la graine
        Set<Set<UUID>> vus = new HashSet<>();
        for (long g = 0; g < 50; g++) {
            vus.add(Roles.coureurs(joueurs(8), List.of(), 1, g));
        }
        assertTrue(vus.size() > 4, "tirage au sort : " + vus.size());
    }

    @Test
    void issues() {
        assertEquals(Issue.COUREURS, Issue.fin(true, 0, 0, false), "le dragon mort l'emporte sur tout");
        assertEquals(Issue.CHASSEURS, Issue.fin(false, 0, 3, false));
        assertEquals(Issue.ENTRAINEMENT_FINI, Issue.fin(false, 0, 0, true));
        assertEquals(Issue.FORFAIT_CHASSEURS, Issue.fin(false, 1, 0, false));
        assertNull(Issue.fin(false, 1, 0, true), "seul : pas de chasseur, la partie continue");
        assertNull(Issue.fin(false, 2, 4, false));
        assertTrue(Issue.COUREURS.coureursGagnent());
        assertTrue(Issue.FORFAIT_CHASSEURS.coureursGagnent());
        assertFalse(Issue.CHASSEURS.coureursGagnent());
        assertFalse(Issue.ENTRAINEMENT_FINI.coureursGagnent());
    }

    @Test
    void traqueurLePlusProcheMemeDimension() {
        UUID a = new UUID(1, 1);
        UUID b = new UUID(1, 2);
        Traqueur.Pos ch = new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 64, 0);
        List<Traqueur.Coureur> cs = List.of(
                new Traqueur.Coureur(a, "Alice", new Traqueur.Pos(Traqueur.Dim.SURFACE, 300, 64, 0), true, false),
                new Traqueur.Coureur(b, "Bob", new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 64, 100), true, false));
        Traqueur.Visee v = Traqueur.viser(ch, cs, null, Map.of());
        Traqueur.Cible c = assertInstanceOf(Traqueur.Cible.class, v);
        assertEquals(b, c.id());
        assertEquals(100, c.distance());
        assertFalse(c.portail());
        // choisi : Alice même si plus loin
        Traqueur.Cible ca = assertInstanceOf(Traqueur.Cible.class, Traqueur.viser(ch, cs, a, Map.of()));
        assertEquals(a, ca.id());
        // un coureur hors course n'est jamais visé
        List<Traqueur.Coureur> unMort = List.of(
                new Traqueur.Coureur(a, "Alice", new Traqueur.Pos(Traqueur.Dim.SURFACE, 300, 64, 0), true, false),
                new Traqueur.Coureur(b, "Bob", new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 64, 10), false, false));
        assertEquals(a, assertInstanceOf(Traqueur.Cible.class, Traqueur.viser(ch, unMort, b, Map.of())).id(),
                "choisi hors course : le plus proche en course");
    }

    @Test
    void traqueurParLePortail() {
        UUID a = new UUID(1, 1);
        Traqueur.Pos ch = new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 64, 0);
        List<Traqueur.Coureur> cs = List.of(
                new Traqueur.Coureur(a, "Alice", new Traqueur.Pos(Traqueur.Dim.NETHER, 10, 70, 10), true, false));
        Traqueur.Rien r = assertInstanceOf(Traqueur.Rien.class, Traqueur.viser(ch, cs, null, Map.of()));
        assertTrue(r.raison().startsWith("Alice est dans le Nether"), r.raison());
        Map<UUID, Map<Traqueur.Dim, Traqueur.Pos>> portails = new HashMap<>();
        portails.put(a, Map.of(Traqueur.Dim.SURFACE, new Traqueur.Pos(Traqueur.Dim.SURFACE, 200, 64, 0)));
        Traqueur.Cible c = assertInstanceOf(Traqueur.Cible.class, Traqueur.viser(ch, cs, null, portails));
        assertTrue(c.portail());
        assertEquals(Traqueur.Dim.NETHER, c.ou());
        assertEquals(200, c.distance());
        assertInstanceOf(Traqueur.Rien.class, Traqueur.viser(ch, List.of(), null, Map.of()));
        assertEquals("tout près", Traqueur.distance(3));
        assertEquals("à environ 40 blocs", Traqueur.distance(38));
        assertEquals("à environ 350 blocs", Traqueur.distance(362));
    }

    @Test
    void cartes() {
        assertEquals(CarteManhunt.FORET, CarteManhunt.lire("Forêt"));
        assertEquals(CarteManhunt.DESERT, CarteManhunt.lire("desert"));
        assertEquals(CarteManhunt.NORD, CarteManhunt.lire("neige"));
        assertEquals(CarteManhunt.NORD, CarteManhunt.lire("Le Grand Nord"));
        assertEquals(CarteManhunt.DESERT, CarteManhunt.lire("Les Terres brûlées"));
        assertEquals(CarteManhunt.FORET, CarteManhunt.lire("La Forêt du QG"));
        assertNull(CarteManhunt.lire("lune"));
        assertNull(CarteManhunt.lire(null));
        for (CarteManhunt c : CarteManhunt.values()) {
            assertFalse(c.biomes().isEmpty(), c.id());
            for (String b : c.biomes()) {
                assertFalse(CarteManhunt.interdit(b), c.id() + " : " + b);
                assertTrue(c.accepte("minecraft:" + b));
            }
        }
        assertTrue(CarteManhunt.interdit("minecraft:deep_ocean"));
        assertTrue(CarteManhunt.interdit("minecraft:river"));
        Map<String, CarteManhunt> votes = Map.of("a", CarteManhunt.NORD, "b", CarteManhunt.NORD, "c", CarteManhunt.FORET);
        assertEquals(CarteManhunt.NORD, CarteManhunt.depouiller(votes, 3));
        assertNull(CarteManhunt.depouiller(Map.of(), 3));
        assertEquals(CarteManhunt.FORET, CarteManhunt.choisir(CarteManhunt.NORD, CarteManhunt.FORET, 1));
        assertEquals(CarteManhunt.NORD, CarteManhunt.choisir(CarteManhunt.NORD, null, 1));
        Set<CarteManhunt> tirees = new HashSet<>();
        for (long g = 0; g < 100; g++) {
            tirees.add(CarteManhunt.choisir(null, null, g));
        }
        assertEquals(CarteManhunt.values().length, tirees.size(), "chaque paysage peut sortir");
    }

    @Test
    void phrasesDeMort() {
        assertEquals("a été tué par Bob", Morts.phrase("ENTITY_ATTACK", "Bob", null));
        assertEquals("est tombé dans le vide (poussé par Bob)", Morts.phrase("VOID", "Bob", null));
        assertEquals("est tombé de trop haut", Morts.phrase("FALL", null, null));
        assertEquals("a fini dans la lave", Morts.phrase("LAVA", null, null));
        assertEquals("a respiré le souffle du dragon", Morts.phrase("DRAGON_BREATH", null, "ender_dragon"));
        assertTrue(Morts.phrase("ENTITY_ATTACK", null, "zombie").startsWith("a été tué par "));
        assertFalse(Morts.phrase(null, null, null).isBlank());
        for (String c : List.of("FALL", "VOID", "LAVA", "DROWNING", "STARVATION", "ENTITY_ATTACK", "PROJECTILE",
                "WHATEVER")) {
            assertFalse(Morts.phrase(c, null, "skeleton").contains("(s)"));
        }
    }

    @Test
    void spirale() {
        List<int[]> p = Spirale.points(48, 3000);
        assertEquals(0, p.get(0)[0]);
        assertEquals(0, p.get(0)[1]);
        Set<Long> vus = new HashSet<>();
        double avant = 0;
        int anneau = 0;
        for (int[] xz : p) {
            assertTrue(vus.add(((long) xz[0] << 32) ^ (xz[1] & 0xffffffffL)), "point en double");
            assertEquals(0, xz[0] % 48);
            assertEquals(0, xz[1] % 48);
            int k = Math.max(Math.abs(xz[0]), Math.abs(xz[1])) / 48;
            assertTrue(k >= anneau, "du centre vers l'extérieur");
            anneau = k;
            avant = k;
        }
        int n = 3000 / 48;
        assertEquals((2 * n + 1) * (2 * n + 1), p.size());
        assertTrue(avant > 0);
    }

    @Test
    void campEtPlaces() {
        Camp camp = new Camp(CarteManhunt.PLAINES.style());
        assertFalse(camp.blocs().isEmpty());
        assertFalse(camp.cage().isEmpty());
        for (Camp.Bloc b : camp.blocs()) {
            assertTrue(Camp.rayon(b.dx(), b.dz()) <= Camp.RAYON_DEGAGE, "bloc hors de la zone dégagée");
            assertTrue(b.dy() < Camp.HAUT_DEGAGE);
        }
        assertTrue(Camp.placesCoureurs().size() >= 15);
        assertTrue(Camp.placesChasseurs().size() >= 15);
        for (PlanArene.Point pt : Camp.placesChasseurs()) {
            assertTrue(Camp.dansLaCage(pt.x(), pt.y(), pt.z()), "chasseur hors de la cage : " + pt);
            libre(camp, pt);
        }
        for (PlanArene.Point pt : Camp.placesCoureurs()) {
            libre(camp, pt);
            assertFalse(Camp.dansLaCage(pt.x(), pt.y(), pt.z()), "coureur dans la cage : " + pt);
        }
        for (CarteManhunt c : CarteManhunt.values()) {
            assertEquals(camp.blocs().size(), new Camp(c.style()).blocs().size(), "même plan pour chaque paysage");
        }
    }

    /** Les pieds et la tête sont libres, le bloc dessous est plein. */
    private static void libre(Camp camp, PlanArene.Point pt) {
        int x = (int) Math.floor(pt.x());
        int y = (int) Math.floor(pt.y());
        int z = (int) Math.floor(pt.z());
        for (int dy = 0; dy < 2; dy++) {
            Camp.Bloc b = camp.bloc(x, y + dy, z);
            assertTrue(b == null || b.donnees().endsWith(":air"), pt + " : " + b);
        }
        Camp.Bloc sol = camp.bloc(x, y - 1, z);
        assertTrue(sol != null && !sol.donnees().endsWith(":air"), pt + " : rien sous les pieds");
    }

    @Test
    void directionEnMots() {
        Traqueur.Pos o = new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 64, 0);
        assertEquals("au nord", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 64, -100)));
        assertEquals("au sud", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 3, 64, 100)));
        assertEquals("à l'est", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 100, 64, 0)));
        assertEquals("à l'ouest", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, -100, 64, 5)));
        assertEquals("au nord-est", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 70, 64, -70)));
        assertEquals("au sud-ouest", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, -70, 64, 70)));
        assertEquals("au nord-ouest", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, -70, 64, -70)));
        assertEquals("au sud-est", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 70, 64, 70)));
        assertEquals("juste ici", Traqueur.direction(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 1, 90, 1)));
        assertEquals("au-dessus", Traqueur.hauteur(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 80, 0)));
        assertEquals("en dessous", Traqueur.hauteur(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 20, 0)));
        assertNull(Traqueur.hauteur(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 0, 70, 0)));
        assertEquals("au nord-est, à environ 150 blocs, en dessous",
                Traqueur.ou(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 100, 30, -110), 152));
        assertEquals("tout près", Traqueur.ou(o, new Traqueur.Pos(Traqueur.Dim.SURFACE, 5, 64, 5), 7));
        // un seul mot pour le monde de départ : la Surface
        assertEquals("à la Surface", Traqueur.Dim.SURFACE.dans());
        assertEquals("La Surface", Traqueur.Dim.SURFACE.nomMaj());
        assertEquals("L'End", Traqueur.Dim.END.nomMaj());
        for (Traqueur.Dim d : Traqueur.Dim.values()) {
            assertFalse(d.nom().contains("monde normal"));
        }
    }

    @Test
    void campLisible() {
        Camp camp = new Camp(CarteManhunt.FORET.style());
        // la rose des vents : le nord en rouge, les trois autres en blanc, la balise au milieu
        assertEquals("minecraft:beacon", camp.bloc(0, 0, 0).donnees());
        assertEquals("minecraft:red_concrete", camp.bloc(0, 0, -5).donnees());
        assertEquals("minecraft:white_concrete", camp.bloc(0, 0, 5).donnees());
        assertEquals("minecraft:white_concrete", camp.bloc(5, 0, 0).donnees());
        assertEquals("minecraft:white_concrete", camp.bloc(-5, 0, 0).donnees());
        // la balise et son fer, protégés
        assertEquals(10, camp.proteges().size());
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                assertEquals("minecraft:iron_block", camp.bloc(dx, -1, dz).donnees());
            }
        }
        // au-dessus de la balise, rien d'opaque : le faisceau monte (verre teinté, mât, lanterne)
        for (int y = 1; y <= Camp.HAUT_DEGAGE; y++) {
            Camp.Bloc b = camp.bloc(0, y, 0);
            assertTrue(b == null || b.donnees().contains("glass") || b.donnees().contains("fence")
                    || b.donnees().contains("lantern"), "faisceau bouché à " + y + " : " + b);
        }
        // les fanions et le drapeau du mât au-dessus des têtes : la vue de la cage vers les coureurs est dégagée
        for (Camp.Bloc b : camp.blocs()) {
            if ((b.donnees().contains("banner") || b.donnees().contains("wool")) && Math.abs(b.dx()) <= 5
                    && Math.abs(b.dz()) <= 2) {
                assertTrue(b.dy() >= 6, "fanion devant la cage : " + b);
            }
        }
        // chaque coureur part tout droit vers le sud sans rien heurter jusqu'hors du camp (porte ouverte)
        for (PlanArene.Point pt : Camp.placesCoureurs()) {
            int x = (int) Math.floor(pt.x());
            for (int z = (int) Math.floor(pt.z()); z <= 12; z++) {
                for (int y = 1; y <= 2; y++) {
                    Camp.Bloc b = camp.bloc(x, y, z);
                    assertTrue(b == null || b.donnees().contains("wall_banner"), pt + " bloqué en z=" + z + " : " + b);
                }
            }
        }
        assertEquals(4, Camp.lettres().size());
    }

    @Test
    void paysagesDeSecours() {
        assertTrue(CarteManhunt.DESERT.accepte("minecraft:desert"));
        assertTrue(CarteManhunt.DESERT.accepte("badlands"));
        assertFalse(CarteManhunt.DESERT.accepte("savanna"), "la savane n'est pas le désert promis");
        assertTrue(CarteManhunt.DESERT.secours("minecraft:savanna"));
        assertFalse(CarteManhunt.PLAINES.secours("savanna"));
        for (CarteManhunt c : CarteManhunt.values()) {
            assertFalse(c.description().contains("villages"), "promesse de villages : " + c.id());
        }
    }

    @Test
    void portailsRestentDansLeTrio() {
        assertEquals(MondesLies.Role.NETHER, MondesLies.destination(MondesLies.Role.SURFACE, MondesLies.Portail.NETHER));
        assertEquals(MondesLies.Role.SURFACE, MondesLies.destination(MondesLies.Role.NETHER, MondesLies.Portail.NETHER));
        assertEquals(MondesLies.Role.END, MondesLies.destination(MondesLies.Role.SURFACE, MondesLies.Portail.END));
        assertEquals(MondesLies.Role.SURFACE, MondesLies.destination(MondesLies.Role.END, MondesLies.Portail.END));
        assertNull(MondesLies.destination(MondesLies.Role.NETHER, MondesLies.Portail.END));
    }

    @Test
    void durees() {
        assertEquals("1:05:09", PartieManhunt.horloge((3600 + 5 * 60 + 9) * 1000L));
        assertEquals("12:30", PartieManhunt.horloge(750_000));
        assertEquals("0:00", PartieManhunt.horloge(-5));
        assertEquals("30 secondes", PartieManhunt.minutesSecondes(30));
        assertEquals("1 seconde", PartieManhunt.minutesSecondes(1));
        assertEquals("2 minutes", PartieManhunt.minutesSecondes(120));
        assertEquals("1 minute 30", PartieManhunt.minutesSecondes(90));
        assertEquals("5 s", PartieManhunt.secondes(4200));
    }

    /** Sceptique 2.18.0 : une sortie de portail du Nether près de sa bordure (× 8) ne tombe jamais hors de la surface. */
    @Test
    void portailRameneDansLaBordure() {
        double surface = PartieManhunt.BORDURE;
        double nether = PartieManhunt.BORDURE_NETHER;
        // le pire cas : au bord du Nether, × 8
        double x = nether / 2 * 8;
        assertTrue(x > surface / 2, "le Nether × 8 dépasse bien la surface (sinon ce test ne sert à rien)");
        double l = MondesLies.dansLaBordure(x, 0, surface, 16);
        assertTrue(l <= surface / 2 - 16, "ramené à 16 blocs du bord : " + l);
        assertEquals(-(surface / 2 - 16), MondesLies.dansLaBordure(-x, 0, surface, 16));
        // dedans : rien ne bouge
        assertEquals(1234.5, MondesLies.dansLaBordure(1234.5, 0, surface, 16));
        // une bordure décalée
        assertEquals(150 - 16, MondesLies.dansLaBordure(900, 100, 100, 16));
        // une bordure minuscule : le centre
        assertEquals(7, MondesLies.dansLaBordure(50, 7, 10, 16));
        // Surface → Nether : jamais dehors non plus
        assertTrue(MondesLies.dansLaBordure(surface / 2 / 8, 0, nether, 16) <= nether / 2 - 16);
    }

    /** Sceptique 2.18.0 : un totem d'immortalité en main sauve comme en survie, sauf contre le vide, /kill et la bordure. */
    @Test
    void totem() {
        assertTrue(Morts.totemSauve("FALL", true));
        assertTrue(Morts.totemSauve("ENTITY_ATTACK", true));
        assertTrue(Morts.totemSauve("LAVA", true));
        assertFalse(Morts.totemSauve("FALL", false));
        assertFalse(Morts.totemSauve("VOID", true));
        assertFalse(Morts.totemSauve("KILL", true));
        assertFalse(Morts.totemSauve("WORLD_BORDER", true));
    }
}
