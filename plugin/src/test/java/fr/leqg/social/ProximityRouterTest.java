package fr.leqg.social;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProximityRouterTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID NETHER = UUID.randomUUID();

    private static ChatSnapshot.PlayerSnap snap(UUID id, String world, double x, double z, boolean spy) {
        return new ChatSnapshot.PlayerSnap(id, "p" + id.toString().substring(0, 4), world,
                world.equals("world") ? "Surface" : "Nether", x, 64, z, spy, spy);
    }

    private static final ChatSnapshot SNAP = ChatSnapshot.of(List.of(
            snap(A, "world", 0, 0, false),
            snap(B, "world", 30, 20, false),        // ~36 m de A
            snap(C, "world", 500, 0, false),        // loin
            snap(ADMIN, "world", 1000, 1000, true), // loin, admin
            snap(NETHER, "world_nether", 0, 0, false)), 1L);

    private static final BiPredicate<UUID, UUID> NOBODY_SPIES = (admin, speaker) -> false;
    private static final BiPredicate<UUID, UUID> ADMIN_SPIES_ALL = (admin, speaker) -> admin.equals(ADMIN) && !admin.equals(speaker);

    @Test
    void procheSeulementDansLeRayonEtLeMemeMonde() {
        ProximityRouter.Routing r = ProximityRouter.route(SNAP, A, 48, false, NOBODY_SPIES);
        assertEquals(ProximityRouter.Kind.SELF, r.get(A).kind());
        assertEquals(ProximityRouter.Kind.PROCHE, r.get(B).kind());
        assertEquals(36.06, r.get(B).distance(), 0.01);
        assertFalse(r.receives(C));
        assertFalse(r.receives(ADMIN));
        assertFalse(r.receives(NETHER), "même position mais autre monde");
        assertEquals(1, r.hearers());
        assertEquals(0, r.spies());
    }

    @Test
    void limiteDuRayonIncluse() {
        ChatSnapshot s = ChatSnapshot.of(List.of(snap(A, "world", 0, 0, false), snap(B, "world", 48, 0, false)), 1L);
        assertTrue(ProximityRouter.route(s, A, 48, false, NOBODY_SPIES).receives(B));
        assertFalse(ProximityRouter.route(s, A, 47.9, false, NOBODY_SPIES).receives(B));
    }

    @Test
    void personneNEntend() {
        ProximityRouter.Routing r = ProximityRouter.route(SNAP, C, 48, false, NOBODY_SPIES);
        assertEquals(0, r.hearers());
        assertEquals(1, r.deliveries().size()); // seulement l'auteur
    }

    @Test
    void globalPourTous() {
        ProximityRouter.Routing r = ProximityRouter.route(SNAP, C, 48, true, NOBODY_SPIES);
        assertTrue(r.global());
        assertEquals(4, r.hearers());
        for (UUID id : List.of(A, B, C, ADMIN, NETHER)) {
            assertEquals(ProximityRouter.Kind.GLOBAL, r.get(id).kind());
        }
    }

    @Test
    void ecouteHorsDePortee() {
        ProximityRouter.Routing r = ProximityRouter.route(SNAP, C, 48, false, ADMIN_SPIES_ALL);
        ProximityRouter.Delivery d = r.get(ADMIN);
        assertEquals(ProximityRouter.Kind.ECOUTE, d.kind());
        assertEquals("1,1 km", ProximityRouter.describeDistance(d)); // √(500² + 1000²) ≈ 1118 m
        assertEquals(0, r.hearers());
        assertEquals(1, r.spies());
    }

    @Test
    void ecouteDepuisUnAutreMonde() {
        ProximityRouter.Routing r = ProximityRouter.route(SNAP, NETHER, 48, false, ADMIN_SPIES_ALL);
        ProximityRouter.Delivery d = r.get(ADMIN);
        assertEquals(ProximityRouter.Kind.ECOUTE, d.kind());
        assertEquals("Nether", ProximityRouter.describeDistance(d));
    }

    @Test
    void ecouteSansPermissionIgnoree() {
        // le prédicat dirait oui, mais l'instantané indique que ce joueur n'a pas leqg.ecoute
        BiPredicate<UUID, UUID> everyone = (admin, speaker) -> true;
        ProximityRouter.Routing r = ProximityRouter.route(SNAP, A, 48, false, everyone);
        assertFalse(r.receives(C));
        assertEquals(ProximityRouter.Kind.ECOUTE, r.get(ADMIN).kind());
    }

    @Test
    void adminProcheLitNormalement() {
        ChatSnapshot s = ChatSnapshot.of(List.of(snap(A, "world", 0, 0, false), snap(ADMIN, "world", 5, 5, true)), 1L);
        ProximityRouter.Routing r = ProximityRouter.route(s, A, 48, false, ADMIN_SPIES_ALL);
        assertEquals(ProximityRouter.Kind.PROCHE, r.get(ADMIN).kind());
        assertEquals(1, r.hearers());
        assertEquals(0, r.spies());
    }

    @Test
    void auteurInconnuDeLInstantane() {
        UUID unknown = UUID.randomUUID();
        ProximityRouter.Routing r = ProximityRouter.route(SNAP, unknown, 48, false, ADMIN_SPIES_ALL);
        assertEquals(ProximityRouter.Kind.SELF, r.get(unknown).kind());
        assertNull(r.get(A));
        assertEquals("?", ProximityRouter.describeDistance(r.get(ADMIN)));
    }

    @Test
    void distancesLisibles() {
        assertEquals("12 m", ProximityRouter.describeDistance(new ProximityRouter.Delivery(ProximityRouter.Kind.ECOUTE, 12.4, "Surface")));
        assertEquals("1,5 km", ProximityRouter.describeDistance(new ProximityRouter.Delivery(ProximityRouter.Kind.ECOUTE, 1523, "Surface")));
        assertEquals("End", ProximityRouter.describeDistance(new ProximityRouter.Delivery(ProximityRouter.Kind.ECOUTE, -1, "End")));
    }

    // ── Loup-Garou (§ 7.3 et § 7.6) ──

    private static ChatSnapshot.PlayerSnap jeu(UUID id, double x, boolean spy, CalqueJeu.Statut st) {
        return new ChatSnapshot.PlayerSnap(id, "p" + id.toString().substring(0, 4), "world", "Surface", x, 64, 0, spy, spy, st);
    }

    @Test
    void mortDuJeu_ecritAuxSeulsMorts() {
        UUID mort2 = UUID.randomUUID();
        ChatSnapshot s = ChatSnapshot.of(List.of(
                jeu(A, 0, false, CalqueJeu.Statut.MORT),
                jeu(B, 5, false, CalqueJeu.Statut.VIVANT),          // vivant tout près : ne lit rien
                jeu(C, 3, false, CalqueJeu.Statut.AUCUN),           // ne joue pas, tout près : rien non plus
                jeu(mort2, 5000, false, CalqueJeu.Statut.MORT),     // mort très loin : il lit
                jeu(ADMIN, 9000, true, CalqueJeu.Statut.AUCUN)), 1L);
        ProximityRouter.Routing r = ProximityRouter.route(s, A, 48, false, ADMIN_SPIES_ALL);
        assertTrue(r.auDela());
        assertFalse(r.receives(B));
        assertFalse(r.receives(C));
        assertEquals(ProximityRouter.Kind.AU_DELA, r.get(mort2).kind());
        assertEquals(ProximityRouter.Kind.ECOUTE, r.get(ADMIN).kind());
        assertEquals(1, r.hearers());
        assertEquals(1, r.spies());
    }

    @Test
    void vivantDuJeu_procheNormal_lesMortsLeLisent() {
        ChatSnapshot s = ChatSnapshot.of(List.of(
                jeu(A, 0, false, CalqueJeu.Statut.VIVANT),
                jeu(B, 10, false, CalqueJeu.Statut.MORT),
                jeu(C, 20, false, CalqueJeu.Statut.AUCUN)), 1L);
        ProximityRouter.Routing r = ProximityRouter.route(s, A, 48, false, NOBODY_SPIES);
        assertFalse(r.auDela());
        assertEquals(ProximityRouter.Kind.PROCHE, r.get(B).kind());
        assertEquals(ProximityRouter.Kind.PROCHE, r.get(C).kind());
    }

    @Test
    void adminQuiJoue_naPasLEcoute() {
        ChatSnapshot s = ChatSnapshot.of(List.of(
                jeu(A, 0, false, CalqueJeu.Statut.AUCUN),
                jeu(ADMIN, 9000, true, CalqueJeu.Statut.VIVANT)), 1L);
        assertFalse(ProximityRouter.route(s, A, 48, false, ADMIN_SPIES_ALL).receives(ADMIN));
    }

    // ── Sceptique 2.4.0 (point 3) : un parti (/lg quitter) a retrouvé sa survie pour ceux qui ne jouent pas ──

    @Test
    void parti_procheLuParCeuxQuiNeJouentPas_jamaisParLesVivants() {
        UUID mort = UUID.randomUUID();
        UUID loin = UUID.randomUUID();
        ChatSnapshot s = ChatSnapshot.of(List.of(
                jeu(A, 0, false, CalqueJeu.Statut.PARTI),
                jeu(B, 3, false, CalqueJeu.Statut.VIVANT),          // vivant tout près : rien
                jeu(C, 2, false, CalqueJeu.Statut.AUCUN),           // ne joue pas, tout près : il lit, normalement
                jeu(loin, 500, false, CalqueJeu.Statut.AUCUN),      // ne joue pas, trop loin : rien
                jeu(mort, 5000, false, CalqueJeu.Statut.MORT)), 1L); // mort très loin : au-delà
        ProximityRouter.Routing r = ProximityRouter.route(s, A, 48, false, NOBODY_SPIES);
        assertFalse(r.receives(B));
        assertEquals(ProximityRouter.Kind.PROCHE, r.get(C).kind());
        assertFalse(r.receives(loin));
        assertEquals(ProximityRouter.Kind.AU_DELA, r.get(mort).kind());
        assertEquals(ProximityRouter.Kind.PROCHE, r.get(A).kind(), "il se lit lui-même en proximité");
        assertEquals(2, r.hearers());
    }

    @Test
    void parti_globalPourTousSaufLesVivants() {
        ChatSnapshot s = ChatSnapshot.of(List.of(
                jeu(A, 0, false, CalqueJeu.Statut.PARTI),
                jeu(B, 3, false, CalqueJeu.Statut.VIVANT),
                jeu(C, 9000, false, CalqueJeu.Statut.AUCUN)), 1L);
        ProximityRouter.Routing r = ProximityRouter.route(s, A, 48, true, NOBODY_SPIES);
        assertFalse(r.receives(B));
        assertEquals(ProximityRouter.Kind.GLOBAL, r.get(C).kind());
        assertTrue(r.global());
    }

    @Test
    void mortQuiNaPasQuitte_resteMuetPourCeuxQuiNeJouentPas() {
        ChatSnapshot s = ChatSnapshot.of(List.of(
                jeu(A, 0, false, CalqueJeu.Statut.MORT),
                jeu(C, 2, false, CalqueJeu.Statut.AUCUN)), 1L);
        assertFalse(ProximityRouter.route(s, A, 48, false, NOBODY_SPIES).receives(C));
        assertFalse(ProximityRouter.route(s, A, 48, true, NOBODY_SPIES).receives(C));
    }

    @Test
    void messagesPrives_seulementEntreJoueursLibres() {
        CalqueJeu.Statut aucun = CalqueJeu.Statut.AUCUN;
        CalqueJeu.Statut parti = CalqueJeu.Statut.PARTI;
        assertTrue(CalqueJeu.messagePrivePermis(aucun, aucun));
        assertTrue(CalqueJeu.messagePrivePermis(parti, aucun));
        assertTrue(CalqueJeu.messagePrivePermis(aucun, parti));
        assertFalse(CalqueJeu.messagePrivePermis(parti, CalqueJeu.Statut.VIVANT));
        assertFalse(CalqueJeu.messagePrivePermis(aucun, CalqueJeu.Statut.VIVANT));
        assertFalse(CalqueJeu.messagePrivePermis(CalqueJeu.Statut.MORT, aucun));
        assertFalse(CalqueJeu.messagePrivePermis(aucun, CalqueJeu.Statut.MORT));
        assertTrue(parti.fantome());
        assertTrue(CalqueJeu.Statut.MORT.fantome());
        assertFalse(CalqueJeu.Statut.VIVANT.fantome());
    }
}
