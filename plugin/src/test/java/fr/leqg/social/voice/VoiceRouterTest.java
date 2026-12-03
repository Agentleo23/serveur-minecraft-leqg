package fr.leqg.social.voice;

import fr.leqg.core.SpyService;
import fr.leqg.social.voice.Frequencies.FrequencySet;
import fr.leqg.social.voice.VoiceRouter.GroupKind;
import fr.leqg.social.voice.VoiceRouter.Route;
import fr.leqg.social.voice.VoiceSnapshot.PlayerVoiceState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Qui reçoit quoi : mute, écoute admin, radio, proximité, groupes, dimensions. */
class VoiceRouterTest {

    private static final UUID OVERWORLD = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID NETHER = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private final UUID alice = id(1);   // émettrice
    private final UUID bob = id(2);
    private final UUID carol = id(3);
    private final UUID admin = id(9);

    private FakeLinks links;
    private SpyService spy;
    private List<PlayerVoiceState> players;
    private VoiceRouter.Settings settings;

    private static UUID id(int n) {
        return new UUID(0x1234L, n);
    }

    /** Faux serveur vocal : connexions et groupes. */
    private static final class FakeLinks implements VoiceRouter.Links {
        final Set<UUID> connected = new HashSet<>();
        final Map<UUID, UUID> groups = new HashMap<>();
        final Map<UUID, GroupKind> kinds = new HashMap<>();

        @Override
        public boolean canReceive(UUID player) {
            return connected.contains(player);
        }

        @Override
        public UUID groupOf(UUID player) {
            return groups.get(player);
        }

        @Override
        public GroupKind groupKind(UUID group) {
            return kinds.get(group);
        }
    }

    private static PlayerVoiceState at(UUID id, UUID world, double x, int tx, int... listen) {
        return new PlayerVoiceState(id, "j" + id.getLeastSignificantBits(), world, x, 64, 0, true, tx, FrequencySet.of(listen));
    }

    @BeforeEach
    void setUp() {
        links = new FakeLinks();
        links.connected.addAll(List.of(alice, bob, carol, admin));
        spy = new SpyService();
        players = new ArrayList<>();
        settings = new VoiceRouter.Settings(48, 24, true, false, 0, true, true);
    }

    private Route route(boolean muted, boolean whispering) {
        return VoiceRouter.route(alice, muted, whispering, VoiceSnapshot.of(1, players), links, spy, settings);
    }

    private Route route() {
        return route(false, false);
    }

    // ── mute ──

    @Test
    void emetteurMuet_paquetAnnuleEtPersonneNeRecoit() {
        players.add(at(alice, OVERWORLD, 0, 7, 7));
        players.add(at(bob, OVERWORLD, 500, 0, 7));
        spy.listenAll(admin);
        players.add(at(admin, OVERWORLD, 900, 0));
        Route r = route(true, false);
        assertSame(Route.MUTED, r);
        assertTrue(r.cancel());
        assertTrue(r.radioReceivers().isEmpty());
        assertTrue(r.spyReceivers().isEmpty());
    }

    @Test
    void emetteurInconnuDeLInstantane_rienDePlus() {
        players.add(at(bob, OVERWORLD, 0, 0, 7));
        assertSame(Route.NONE, route());
    }

    // ── écoute admin ──

    @Test
    void ecouteAdmin_loinRecoit_procheNeRecoitPas() {
        spy.listenAll(admin);
        players.add(at(alice, OVERWORLD, 0, 0));
        players.add(at(admin, OVERWORLD, 300, 0));
        assertEquals(List.of(admin), route().spyReceivers());
        assertFalse(route().cancel());

        players.set(1, at(admin, OVERWORLD, 20, 0)); // à portée de voix : il l'entend déjà
        assertTrue(route().spyReceivers().isEmpty());
        players.set(1, at(admin, OVERWORLD, 48, 0)); // pile à la distance vocale : entendu normalement
        assertTrue(route().spyReceivers().isEmpty());
        players.set(1, at(admin, NETHER, 0, 0)); // autre monde : jamais entendu normalement
        assertEquals(List.of(admin), route().spyReceivers());
    }

    @Test
    void ecouteAdmin_chuchotement_distanceReduite() {
        spy.listenAll(admin);
        players.add(at(alice, OVERWORLD, 0, 0));
        players.add(at(admin, OVERWORLD, 30, 0)); // 24 < 30 < 48
        assertTrue(route(false, false).spyReceivers().isEmpty(), "voix normale : entendue à 30 blocs");
        assertEquals(List.of(admin), route(false, true).spyReceivers(), "chuchotement : pas entendu à 30 blocs");
    }

    @Test
    void ecouteAdmin_cibleSeulement() {
        spy.listenTarget(admin, bob);
        players.add(at(alice, OVERWORLD, 0, 0));
        players.add(at(admin, OVERWORLD, 300, 0));
        assertTrue(route().spyReceivers().isEmpty(), "il n'écoute que Bob");
        spy.listenTarget(admin, alice);
        assertEquals(List.of(admin), route().spyReceivers());
        spy.off(admin);
        assertTrue(route().spyReceivers().isEmpty());
    }

    @Test
    void ecouteAdmin_horsLigneOuSansVocalOuSoiMeme() {
        spy.listenAll(admin);
        players.add(at(alice, OVERWORLD, 0, 0));
        assertTrue(route().spyReceivers().isEmpty(), "admin absent de l'instantané");
        players.add(at(admin, OVERWORLD, 300, 0));
        links.connected.remove(admin);
        assertTrue(route().spyReceivers().isEmpty(), "admin sans connexion vocale");
        links.connected.add(admin);
        spy.listenAll(alice); // l'émettrice écoute elle aussi : ne s'entend pas elle-même
        assertEquals(List.of(admin), route().spyReceivers());
        settings = new VoiceRouter.Settings(48, 24, true, false, 0, true, false);
        assertTrue(route().spyReceivers().isEmpty(), "écoute désactivée dans voix.yml");
    }

    @Test
    void ecouteAdmin_groupes() {
        spy.listenAll(admin);
        players.add(at(alice, OVERWORLD, 0, 0));
        players.add(at(admin, OVERWORLD, 10, 0)); // tout près
        UUID g = id(100);
        links.groups.put(alice, g);
        links.kinds.put(g, GroupKind.NORMAL);
        assertEquals(List.of(admin), route().spyReceivers(), "groupe normal : les non-membres ne l'entendent pas");
        links.kinds.put(g, GroupKind.ISOLATED);
        assertEquals(List.of(admin), route().spyReceivers());
        links.kinds.put(g, GroupKind.OPEN);
        assertTrue(route().spyReceivers().isEmpty(), "groupe ouvert : la proximité marche aussi");
        links.groups.put(admin, g);
        players.set(1, at(admin, NETHER, 0, 0));
        assertTrue(route().spyReceivers().isEmpty(), "même groupe : entendu partout");
        links.kinds.remove(g);
        links.groups.remove(admin);
        players.set(1, at(admin, OVERWORLD, 10, 0));
        assertTrue(route().spyReceivers().isEmpty(), "groupe introuvable : comme sans groupe (proximité)");

        // admin seul dans un groupe isolé, émettrice sans groupe
        links.groups.clear();
        UUID iso = id(101);
        links.groups.put(admin, iso);
        links.kinds.put(iso, GroupKind.ISOLATED);
        assertEquals(List.of(admin), route().spyReceivers(), "un groupe isolé ne reçoit pas la proximité");
    }

    // ── radio ──

    @Test
    void radio_memeFrequenceRecoitAutreFrequenceNon() {
        players.add(at(alice, OVERWORLD, 0, 7, 7));
        players.add(at(bob, OVERWORLD, 500, 0, 7, 12));
        players.add(at(carol, OVERWORLD, 600, 0, 12));
        Route r = route();
        assertEquals(7, r.radioFrequency());
        assertTrue(r.isTransmitting());
        assertEquals(List.of(bob), r.radioReceivers());
    }

    @Test
    void radio_pasDEmissionSansRadioEnMain() {
        players.add(at(alice, OVERWORLD, 0, 0, 7)); // radio allumée dans le sac, pas en main
        players.add(at(bob, OVERWORLD, 500, 0, 7));
        Route r = route();
        assertEquals(0, r.radioFrequency());
        assertTrue(r.radioReceivers().isEmpty());
    }

    @Test
    void radio_ignorerSiProche() {
        players.add(at(alice, OVERWORLD, 0, 7, 7));
        players.add(at(bob, OVERWORLD, 10, 0, 7));
        assertTrue(route().radioReceivers().isEmpty(), "Bob l'entend déjà de vive voix");
        settings = new VoiceRouter.Settings(48, 24, true, false, 0, false, true);
        assertEquals(List.of(bob), route().radioReceivers(), "ignorer-si-proche: false");
        settings = new VoiceRouter.Settings(48, 24, true, false, 0, true, true);
        assertTrue(route(false, true).radioReceivers().isEmpty(), "chuchotement à 10 blocs (< 24) : déjà entendu");
        players.set(1, at(bob, OVERWORLD, 30, 0, 7));
        assertTrue(route(false, false).radioReceivers().isEmpty(), "voix normale à 30 blocs : déjà entendue");
        assertEquals(List.of(bob), route(false, true).radioReceivers(), "chuchotement à 30 blocs : seule la radio porte");
    }

    @Test
    void radio_dimensionsEtPortee() {
        players.add(at(alice, OVERWORLD, 0, 7, 7));
        players.add(at(bob, NETHER, 0, 0, 7));
        players.add(at(carol, OVERWORLD, 2000, 0, 7));
        assertEquals(List.of(carol), route().radioReceivers(), "inter-dimension: false");
        settings = new VoiceRouter.Settings(48, 24, true, true, 1000, true, true);
        assertEquals(List.of(bob), route().radioReceivers(), "portée 1000 : Carol (2000 blocs) hors de portée, Bob dans le Nether passe");
        settings = new VoiceRouter.Settings(48, 24, true, true, 0, true, true);
        assertEquals(List.of(bob, carol), route().radioReceivers());
    }

    @Test
    void radio_recepteurSansVocalOuSpectateurOuGroupeIsole() {
        players.add(at(alice, OVERWORLD, 0, 7, 7));
        players.add(at(bob, OVERWORLD, 500, 0, 7));
        players.add(new PlayerVoiceState(carol, "carol", OVERWORLD, 600, 64, 0, false, 0, FrequencySet.of(7)));
        links.connected.remove(bob);
        assertTrue(route().radioReceivers().isEmpty(), "Bob sans vocal, Carol spectatrice");
        links.connected.add(bob);
        UUID iso = id(200);
        links.groups.put(bob, iso);
        links.kinds.put(iso, GroupKind.ISOLATED);
        assertTrue(route().radioReceivers().isEmpty(), "Bob dans un groupe isolé");
        links.groups.put(alice, iso);
        settings = new VoiceRouter.Settings(48, 24, true, false, 0, false, true);
        assertEquals(List.of(bob), route().radioReceivers(), "même groupe isolé que l'émettrice : accepté");
    }

    @Test
    void radio_desactiveeDansLaConfig() {
        settings = new VoiceRouter.Settings(48, 24, false, false, 0, true, true);
        players.add(at(alice, OVERWORLD, 0, 7, 7));
        players.add(at(bob, OVERWORLD, 500, 0, 7));
        assertSame(Route.NONE, route());
    }

    @Test
    void adminEnEcouteEtSurLaFrequence_neRecoitQueLaRadio() {
        spy.listenAll(admin);
        players.add(at(alice, OVERWORLD, 0, 7, 7));
        players.add(at(admin, OVERWORLD, 800, 0, 7));
        players.add(at(bob, OVERWORLD, 900, 0));
        spy.listenAll(bob);
        Route r = route();
        assertEquals(List.of(admin), r.radioReceivers());
        assertEquals(List.of(bob), r.spyReceivers(), "l'admin sur la fréquence n'est pas doublé par l'écoute");
    }

    @Test
    void entendNormalement_casDeBase() {
        PlayerVoiceState s = at(alice, OVERWORLD, 0, 0);
        PlayerVoiceState r = at(bob, OVERWORLD, 47.9, 0);
        assertTrue(VoiceRouter.hearsNormally(s, r, false, links, settings));
        assertFalse(VoiceRouter.hearsNormally(s, at(bob, OVERWORLD, 48.1, 0), false, links, settings));
        assertFalse(VoiceRouter.hearsNormally(s, r, true, links, settings));
        assertFalse(VoiceRouter.hearsNormally(s, at(bob, NETHER, 0, 0), false, links, settings));
    }

    // ── Loup-Garou (§ 7 de LOUP-GAROU.md) ──

    private static PlayerVoiceState jeu(UUID id, UUID world, double x, int tx, boolean mort, int... listen) {
        return new PlayerVoiceState(id, "j" + id.getLeastSignificantBits(), world, x, 64, 0, true, tx,
                FrequencySet.of(listen), true, mort);
    }

    @Test
    void mortDuJeu_annuleEtRelayeAuxSeulsMorts() {
        players.add(jeu(alice, OVERWORLD, 0, 0, true));
        players.add(jeu(bob, OVERWORLD, 900, 0, true));          // autre mort, très loin
        players.add(jeu(carol, OVERWORLD, 3, 0, false));         // vivant de la partie, tout près
        players.add(at(admin, OVERWORLD, 2, 0));                 // ne joue pas, tout près
        Route r = route();
        assertTrue(r.cancel(), "les vivants (et ceux qui ne jouent pas) ne l'entendent plus");
        assertEquals(List.of(bob), r.ghostReceivers(), "les autres morts, où qu'ils soient");
        assertTrue(r.radioReceivers().isEmpty());
    }

    @Test
    void mortDuJeu_ecouteAdminRecoitMemeDePres() {
        spy.listenAll(admin);
        players.add(jeu(alice, OVERWORLD, 0, 0, true));
        players.add(at(admin, OVERWORLD, 2, 0)); // de près, il ne l'entend plus « normalement » : le paquet est annulé
        Route r = route();
        assertTrue(r.cancel());
        assertEquals(List.of(admin), r.spyReceivers());
    }

    @Test
    void mortDuJeu_sansVocal_rienPourLui() {
        players.add(jeu(alice, OVERWORLD, 0, 0, true));
        players.add(jeu(bob, OVERWORLD, 10, 0, true));
        links.connected.remove(bob);
        Route r = route();
        assertTrue(r.cancel());
        assertTrue(r.ghostReceivers().isEmpty());
    }

    @Test
    void participant_jamaisEnEcoute() {
        spy.listenAll(admin);
        players.add(at(alice, OVERWORLD, 0, 0));
        players.add(jeu(admin, OVERWORLD, 500, 0, false)); // admin qui joue : l'écoute ne lui relaie rien
        assertTrue(route().spyReceivers().isEmpty());
    }

    @Test
    void radiosDuJeu_canauxVillageEtMeute() {
        players.add(jeu(alice, OVERWORLD, 0, Frequencies.CANAL_MEUTE, false, Frequencies.CANAL_MEUTE,
                Frequencies.CANAL_VILLAGE));
        players.add(jeu(bob, OVERWORLD, 400, 0, false, Frequencies.CANAL_MEUTE));   // autre loup
        players.add(jeu(carol, OVERWORLD, 400, 0, false, Frequencies.CANAL_VILLAGE)); // villageois
        players.add(at(admin, OVERWORLD, 400, 0, 99)); // talkie normal : jamais les canaux du jeu
        Route r = route();
        assertEquals(Frequencies.CANAL_MEUTE, r.radioFrequency());
        assertEquals(List.of(bob), r.radioReceivers());
        assertFalse(r.cancel(), "un loup qui parle à sa radio reste audible autour de lui");

        players.set(0, jeu(alice, OVERWORLD, 0, Frequencies.CANAL_VILLAGE, false, Frequencies.CANAL_MEUTE,
                Frequencies.CANAL_VILLAGE));
        r = route();
        assertEquals(Frequencies.CANAL_VILLAGE, r.radioFrequency());
        assertEquals(List.of(carol), r.radioReceivers());
    }

    @Test
    void etatVocal_mortImpliqueParticipant() {
        PlayerVoiceState s = new PlayerVoiceState(alice, "a", OVERWORLD, 0, 0, 0, true, 0, FrequencySet.EMPTY, false, true);
        assertTrue(s.gameLocked());
        assertEquals(Frequencies.CANAL_MEUTE, jeu(alice, OVERWORLD, 0, Frequencies.CANAL_MEUTE, false).transmitFrequency());
        assertEquals(0, at(alice, OVERWORLD, 0, 102).transmitFrequency(), "102 n'est pas un canal");
    }

    // ── Sceptique 2.4.0 (point 3) : un parti (/lg quitter) ──

    private static PlayerVoiceState parti(UUID id, UUID world, double x) {
        return new PlayerVoiceState(id, "p" + id.getLeastSignificantBits(), world, x, 64, 0, true, 0,
                FrequencySet.EMPTY, true, false, true);
    }

    @Test
    void parti_entenduDeCeuxQuiNeJouentPasAPortee_jamaisDesVivants() {
        UUID dave = id(4);
        players.add(parti(alice, OVERWORLD, 0));
        players.add(jeu(bob, OVERWORLD, 900, 0, true));          // mort, très loin : au-delà
        players.add(jeu(carol, OVERWORLD, 3, 0, false));         // vivant tout près : rien
        players.add(at(admin, OVERWORLD, 2, 0));                 // ne joue pas, tout près : il l'entend
        players.add(at(dave, OVERWORLD, 300, 0));                // ne joue pas, trop loin : rien
        Route r = route();
        assertTrue(r.cancel(), "le paquet reste annulé (les vivants de la partie ne l'entendent pas)");
        assertEquals(List.of(bob), r.ghostReceivers());
        assertEquals(List.of(admin), r.nearReceivers());
        assertTrue(r.spyReceivers().isEmpty());
        assertTrue(players.get(0).ghost() && players.get(0).gameLocked(), "un parti est un « fantôme » pour la partie");
    }

    @Test
    void parti_adminEnEcouteDePres_pasDoubleParLEcoute() {
        spy.listenAll(admin);
        players.add(parti(alice, OVERWORLD, 0));
        players.add(at(admin, OVERWORLD, 2, 0));
        Route r = route();
        assertEquals(List.of(admin), r.nearReceivers());
        assertTrue(r.spyReceivers().isEmpty());
    }

    @Test
    void mortSansQuitter_personneHorsJeuNeLEntend() {
        players.add(jeu(alice, OVERWORLD, 0, 0, true));
        players.add(at(admin, OVERWORLD, 2, 0));
        assertTrue(route().nearReceivers().isEmpty());
    }
    // ── salons des mini-jeux (Loup-Garou en rond, 2.6.0) ──

    private static PlayerVoiceState salle(UUID id, UUID world, double x, String salle) {
        return new PlayerVoiceState(id, "j" + id.getLeastSignificantBits(), world, x, 64, 0, false, 0,
                FrequencySet.EMPTY, false, false, false, salle);
    }

    @Test
    void salon_seulsLesMembresEntendent() {
        players.add(salle(alice, OVERWORLD, 0, "lg:1/meute"));
        players.add(salle(bob, OVERWORLD, 500, "lg:1/meute"));    // autre loup, loin : il entend
        players.add(salle(carol, OVERWORLD, 1, "lg:1/dort/c"));   // dort, tout près : il n'entend pas
        Route r = route();
        assertTrue(r.cancel(), "personne d'autre ne l'entend de près");
        assertEquals(List.of(bob), r.ghostReceivers());
    }

    @Test
    void salon_lesMortsEntendentToutLaPartieMaisPasLInverse() {
        players.add(salle(alice, OVERWORLD, 0, "lg:1/village"));
        players.add(salle(bob, OVERWORLD, 2, "lg:1/morts"));
        players.add(salle(carol, OVERWORLD, 2, "lg:2/morts"));    // les morts d'une autre partie : rien
        assertEquals(List.of(bob), route().ghostReceivers());
        players.clear();
        players.add(salle(alice, OVERWORLD, 0, "lg:1/morts"));
        players.add(salle(bob, OVERWORLD, 2, "lg:1/village"));
        players.add(salle(carol, OVERWORLD, 2, "lg:1/morts"));
        assertEquals(List.of(carol), route().ghostReceivers(), "un mort ne parle qu'aux morts");
        assertTrue(VoiceRouter.entend("lg:1/morts", "lg:1/dort/x"));
        assertFalse(VoiceRouter.entend("lg:1/meute", "lg:1/morts"));
        assertFalse(VoiceRouter.entend(null, "lg:1/village"));
        assertFalse(VoiceRouter.entend("lg:10/morts", "lg:1/village"), "pas de mélange entre parties 1 et 10");
    }

    @Test
    void salon_ecouteAdminHorsPartie_etJamaisPourUnAdminQuiJoue() {
        spy.listenAll(admin);
        players.add(salle(alice, OVERWORLD, 0, "lg:1/meute"));
        players.add(at(admin, OVERWORLD, 900, 0));
        assertEquals(List.of(admin), route().spyReceivers(), "l'écoute (annoncée) entend le salon");
        players.remove(1);
        players.add(salle(admin, OVERWORLD, 2, "lg:1/dort/a"));
        assertTrue(route().spyReceivers().isEmpty(), "un admin qui joue n'écoute pas la meute");
    }

    @Test
    void salon_quiNEstPasDansUnSalonNEntendPasLeSalon() {
        players.add(salle(alice, OVERWORLD, 0, "lg:1/village"));
        players.add(at(bob, OVERWORLD, 1, 0)); // pas dans la partie
        Route r = route();
        assertTrue(r.cancel());
        assertTrue(r.ghostReceivers().isEmpty());
    }

    @Test
    void unSalonDeMiniJeuFermeLesGroupesDuVocal() {
        // contre-vérification 2.6.0 : sans cela, un groupe du vocal ferait parler un ami resté en survie à l'oreille
        // d'un dormeur, ou d'un vivant de la partie
        assertTrue(salle(alice, OVERWORLD, 0, "lg:1/dort/a").gameLocked());
        assertTrue(salle(alice, OVERWORLD, 0, "lg:1/village").gameLocked());
        assertFalse(salle(alice, OVERWORLD, 0, null).gameLocked());
    }
}
