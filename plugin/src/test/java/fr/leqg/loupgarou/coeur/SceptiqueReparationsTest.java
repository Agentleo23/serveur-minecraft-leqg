package fr.leqg.loupgarou.coeur;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les réparations du sceptique de la 2.4.0 qui sont de la logique pure : pièges, zone au Nether, pause oubliée. */
class SceptiqueReparationsTest {

    private static final UUID LOUP = UUID.randomUUID();
    private static final UUID AUTRE = UUID.randomUUID();

    // ── point 1 : dégâts « sans auteur » ──

    @Test
    void piege_attribueAPortee_puisOublie() {
        Pieges p = new Pieges();
        p.poser("world", 10.5, 64.5, 10.5, LOUP, 1_000);
        assertEquals(List.of(LOUP), p.auteursPres("world", 11, 64, 11, 2_000), "lave sous les pieds de la victime");
        assertEquals(List.of(LOUP), p.auteursPres("world", 17, 64, 10, 2_000), "la lave a coulé de quelques blocs");
        assertTrue(p.auteursPres("world", 40, 64, 10, 2_000).isEmpty(), "trop loin du piège");
        assertTrue(p.auteursPres("world_nether", 11, 64, 11, 2_000).isEmpty(), "autre monde");
        assertTrue(p.auteursPres("world", 11, 64, 11, 1_000 + Pieges.DUREE_PIEGE_MS + 1).isEmpty(), "piège oublié");
        assertEquals(0, p.taille());
    }

    @Test
    void piege_plusRecentDAbord_sansDoublon() {
        Pieges p = new Pieges();
        p.poser("world", 0, 64, 0, LOUP, 1_000);
        p.poser("world", 1, 64, 0, AUTRE, 2_000);
        p.poser("world", 2, 64, 0, LOUP, 3_000);
        assertEquals(List.of(LOUP, AUTRE), p.auteursPres("world", 0, 64, 0, 4_000));
        assertEquals(AUTRE, Pieges.premier(p.auteursPres("world", 0, 64, 0, 4_000), a -> a.equals(AUTRE)));
        assertNull(Pieges.premier(List.of(LOUP), a -> false), "le poseur n'est pas protégé contre lui-même");
    }

    @Test
    void bousculer_protegeDeLaChuteUnMoment() {
        Pieges p = new Pieges();
        p.bousculer(AUTRE, 1_000);
        assertTrue(p.bouscule(AUTRE, 1_000 + Pieges.DUREE_BOUSCULE_MS - 1));
        assertFalse(p.bouscule(LOUP, 1_500));
        assertFalse(p.bouscule(AUTRE, 1_000 + Pieges.DUREE_BOUSCULE_MS + 1));
    }

    // ── point 4 : la zone limite ──

    @Test
    void zone_dansLeMondeDeLaMairie_seulement() {
        Point mairie = new Point("world", 800, 70, -400);
        Zone.Cercle c = Zone.cercle(mairie, 100, "world");
        assertNotNull(c);
        assertFalse(c.dehors(890, -400, 0));
        assertTrue(c.dehors(914, -400, Zone.MARGE_RETOUR), "114 blocs (retour du Nether) : ramené dans la zone");
        assertTrue(c.dehors(908, -400, Zone.MARGE_RETOUR), "108 blocs : ramené");
        assertFalse(c.dehors(902, -400, Zone.MARGE_RETOUR), "juste au bord (marche retenue) : rien");
        assertNull(Zone.cercle(mairie, 100, "world_nether"), "pas de limite au Nether (jamais coincé près d'un portail)");
        assertNull(Zone.cercle(mairie, 100, "world_the_end"), "ni à l'End");
    }

    // ── point 6 : la pause oubliée ──

    @Test
    void pause_rappelPuisArret() {
        long seuil = Pause.MAX_SECONDES - Pause.RAPPEL_AVANT;
        assertFalse(Pause.rappel(seuil - 2, seuil - 1));
        assertTrue(Pause.rappel(seuil - 1, seuil));
        assertFalse(Pause.rappel(seuil, seuil + 1), "un seul rappel");
        assertFalse(Pause.expiree(Pause.MAX_SECONDES - 1));
        assertTrue(Pause.expiree(Pause.MAX_SECONDES));
        assertEquals(7200, Pause.MAX_SECONDES);
    }
}
