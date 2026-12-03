package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.loupgarou.coeur.Attente;
import fr.leqg.loupgarou.coeur.Camp;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Role;
import fr.leqg.minijeux.jeu.Classement;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le meneur automatique du Loup-Garou en rond : des parties entières, jouées par des joueurs simulés. */
class MeneurTest {

    /** Ce que le meneur montre, noté pour les vérifications. */
    static final class Journal implements Meneur.Sortie {
        final List<String> annonces = new ArrayList<>();
        final List<String> titres = new ArrayList<>();
        final Map<UUID, List<String>> prives = new LinkedHashMap<>();
        final List<UUID> ouverts = new ArrayList<>();
        final List<UUID> morts = new ArrayList<>();
        final List<String> sons = new ArrayList<>();

        @Override
        public void annonce(String texte) {
            annonces.add(texte);
        }

        @Override
        public void titre(String titre, String sousTitre) {
            titres.add(titre + " / " + sousTitre);
        }

        @Override
        public void prive(UUID id, String texte) {
            prives.computeIfAbsent(id, k -> new ArrayList<>()).add(texte);
        }

        @Override
        public void titrePrive(UUID id, String titre, String sousTitre) {
            prive(id, "[titre] " + titre);
        }

        @Override
        public void ouvrir(UUID id) {
            ouverts.add(id);
        }

        @Override
        public void mort(UUID id) {
            assertFalse(morts.contains(id), "une seule annonce de mort par joueur");
            morts.add(id);
        }

        @Override
        public void son(String quoi) {
            sons.add(quoi);
        }

        String tout() {
            return String.join("\n", annonces);
        }
    }

    static Map<UUID, String> joueurs(int n) {
        Map<UUID, String> j = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            j.put(new UUID(0xAB, i), "Joueur" + i);
        }
        return j;
    }

    static ReglagesLoupGarou reglages(Mode mode) {
        return new ReglagesLoupGarou(true, 5, 15, mode, 20, 25, 45, 25, 45, 120, 45, 12);
    }

    final Journal journal = new Journal();
    /** Les joueurs simulés se disent prêts dès le début du débat (sinon : tout le débat). */
    boolean presses = true;
    final Set<UUID> partis = new HashSet<>();
    long now = 1_000_000;

    Meneur meneur(Mode mode, int n, long graine) {
        return new Meneur(reglages(mode), journal, id -> !partis.contains(id), graine, joueurs(n));
    }

    /** Le premier vivant (dans l'ordre des places) qui répond à ce critère. */
    static UUID premier(Meneur m, java.util.function.Predicate<Habitant> critere) {
        for (UUID id : m.ordre()) {
            Habitant h = m.habitant(id);
            if (h != null && h.vivant() && critere.test(h)) {
                return id;
            }
        }
        return null;
    }

    /**
     * Joue la partie jusqu'au bout : les loups dévorent le premier villageois, Cupidon lie deux joueurs choisis par
     * {@code cupidon}, le village élit le premier vivant et vote contre {@code cible}, tous se disent prêts, les
     * décisions sont passées, le Bouc valide, la Sorcière garde ses potions.
     */
    void jouer(Meneur m, BiFunction<Meneur, UUID, UUID> cible, BiFunction<Meneur, Habitant, Boolean> cupidon) {
        m.demarrer(now);
        long debutJeu = now;
        for (int i = 0; i < 20_000 && !m.termine(); i++) {
            now += 500;
            for (UUID id : m.ordre()) {
                if (partis.contains(id)) {
                    continue;
                }
                if (!presses && now - m.debut() < 20_000) {
                    continue; // on prend le temps de réfléchir
                }
                switch (m.action(id)) {
                    case MODE -> m.voterMode(id, Mode.NORMAL, now);
                    case CUPIDON -> {
                        for (UUID c : m.ordre()) {
                            Habitant h = m.habitant(c);
                            if (h != null && h.vivant() && cupidon.apply(m, h) && !m.choixCupidon().contains(c)
                                    && m.choixCupidon().size() < 2) {
                                m.cupidon(id, c, now);
                            }
                        }
                    }
                    case LOUPS -> {
                        UUID v = premier(m, h -> !h.estLoup());
                        if (v != null && !v.equals(m.voteLoup(id))) {
                            assertNull(m.loup(id, v, now));
                        }
                    }
                    case SORCIERE -> m.rien(id, now);
                    case DECISION -> m.passer(id, now);
                    case BOUC -> m.boucValider(id, now);
                    case ELECTION -> {
                        UUID c = premier(m, h -> true);
                        m.voter(id, c, now);
                    }
                    case DEBAT -> {
                        if (presses && !m.pret(id)) {
                            m.pret(id, now);
                        }
                    }
                    case VOTE -> {
                        UUID c = cible.apply(m, id);
                        if (c != null) {
                            m.voter(id, c, now);
                        }
                    }
                    default -> {
                    }
                }
            }
            Meneur.Etape avant = m.etape();
            m.tick(now);
            if (System.getenv("LGR_TRACE") != null && m.etape() != avant) {
                System.out.println("[trace] " + (now - debutJeu) / 1000 + " s : " + m.etape() + " jour " + m.jour()
                        + ", vivants " + m.partie().vivants().size());
            }
        }
        assertTrue(m.termine(), "la partie se termine");
    }

    @Test
    void lesLoupsGagnentQuandLeVillageSeTrompe() {
        Meneur m = meneur(Mode.NORMAL, 8, 7);
        long debut = now;
        // le village vote toujours contre un villageois, Cupidon lie deux loups (ou rien)
        jouer(m, (mm, votant) -> premier(mm, h -> !h.estLoup() && !h.id().equals(votant)),
                (mm, h) -> h.estLoup());
        assertEquals(PartieLG.Vainqueur.LOUPS, m.partie().vainqueur());
        Classement.Resultat r = m.resultat();
        assertEquals("Les loups gagnent !", r.phrase());
        for (Habitant h : m.partie().habitants()) {
            assertEquals(h.estLoup(), r.gagnants().contains(h.nom()), h.nom() + " " + h.role());
        }
        assertTrue(journal.tout().contains("C'était") || journal.tout().contains("c'était"), journal.tout());
        assertTrue(now - debut < 30 * 60_000L, "bien moins d'une demi-heure");
        for (UUID id : journal.morts) {
            assertTrue(m.spectateur(id), "mort annoncé = spectateur");
        }
    }

    @Test
    void unePartieDureDeDixAVingtMinutesQuandOnPrendSonTemps() {
        // huit joueurs qui débattent tout le temps prévu (2 min par jour), un village qui se trompe souvent
        presses = false;
        Meneur m = meneur(Mode.NORMAL, 8, 7);
        long debut = now;
        // un jour sur deux, le village trouve un loup
        jouer(m, (mm, votant) -> mm.jour() % 2 == 0 ? premier(mm, h -> h.estLoup() && !h.id().equals(votant))
                : premier(mm, h -> !h.estLoup() && !h.id().equals(votant)), (mm, h) -> h.estLoup());
        long minutes = (now - debut) / 60_000;
        assertTrue(minutes >= 8 && minutes <= 25, "durée : " + minutes + " min");
    }

    @Test
    void leVillageGagneQuandIlTrouveLesLoups() {
        Meneur m = meneur(Mode.SIMPLE, 6, 11);
        jouer(m, (mm, votant) -> {
            UUID loup = premier(mm, Habitant::estLoup);
            return loup != null && !loup.equals(votant) ? loup : premier(mm, h -> !h.id().equals(votant));
        }, (mm, h) -> !h.estLoup());
        PartieLG.Vainqueur v = m.partie().vainqueur();
        assertTrue(v == PartieLG.Vainqueur.VILLAGE || v == PartieLG.Vainqueur.AMOUREUX, String.valueOf(v));
        if (v == PartieLG.Vainqueur.VILLAGE) {
            Classement.Resultat r = m.resultat();
            assertEquals("Le village gagne !", r.phrase());
            for (Habitant h : m.partie().habitants()) {
                if (h.estLoup()) {
                    assertFalse(r.gagnants().contains(h.nom()));
                    assertFalse(h.vivant(), "les loups sont morts");
                }
            }
        }
        assertFalse(m.partie().options().maire(), "pas de Maire en mode Simple");
    }

    @Test
    void lesModesSeJouentDeQuatreAQuinzeJoueurs() {
        for (Mode mode : List.of(Mode.SIMPLE, Mode.NORMAL, Mode.MAX)) {
            for (int n = CompositionsRond.MIN; n <= CompositionsRond.MAX; n++) {
                Journal j = new Journal();
                Meneur m = new Meneur(reglages(mode), j, id -> true, n * 31L + mode.ordinal(), joueurs(n));
                long t = 0;
                m.demarrer(t);
                assertEquals(Meneur.Etape.DISTRIBUTION, m.etape(), mode + " " + n);
                assertEquals(n, m.composition().size());
                int loups = 0;
                for (Habitant h : m.partie().habitants()) {
                    assertNotNull(h.role());
                    if (h.estLoup()) {
                        loups++;
                    }
                }
                assertTrue(loups >= 1 && loups < n - loups, mode + " " + n + " : " + loups + " loups");
                // la nuit tombe après la distribution
                m.tick(t + Meneur.DISTRIBUTION_MS + 1);
                assertEquals(Meneur.Etape.TOMBEE, m.etape());
            }
        }
    }

    @Test
    void voteDuModeEtTropPeuDeJoueurs() {
        Meneur m = new Meneur(reglages(null), journal, id -> true, 3, joueurs(6));
        m.demarrer(now);
        assertEquals(Meneur.Etape.CHOIX_DU_MODE, m.etape());
        assertEquals(6, journal.ouverts.size(), "chacun reçoit le menu du vote");
        List<UUID> o = m.ordre();
        assertNull(m.voterMode(o.get(0), Mode.MAX, now));
        assertNull(m.voterMode(o.get(1), Mode.MAX, now));
        assertNull(m.voterMode(o.get(2), Mode.SIMPLE, now));
        assertEquals(2, m.voixMode(Mode.MAX));
        m.tick(now + 21_000);
        assertEquals(Meneur.Etape.DISTRIBUTION, m.etape());
        assertEquals(Mode.MAX, m.partie().mode());

        Journal j = new Journal();
        Meneur petit = new Meneur(reglages(Mode.NORMAL), j, id -> true, 3, joueurs(3));
        petit.demarrer(now);
        assertEquals(Meneur.Etape.FIN, petit.etape());
        petit.tick(now + Meneur.FIN_MS + 1);
        assertTrue(petit.termine());
        assertTrue(petit.resultat().gagnants().isEmpty());
    }

    @Test
    void laNuit_lesLoupsSeParlentLesAutresDorment() {
        Meneur m = meneur(Mode.NORMAL, 8, 5);
        m.demarrer(now);
        now += Meneur.DISTRIBUTION_MS + 1;
        m.tick(now);
        assertEquals(Meneur.Etape.TOMBEE, m.etape());
        for (UUID id : m.ordre()) {
            Habitant h = m.habitant(id);
            assertEquals(h.estLoup() ? "meute" : "dort", m.salle(id), h.role().nom());
        }
        // jusqu'au tour des loups
        for (int i = 0; i < 400 && m.etape() != Meneur.Etape.LOUPS; i++) {
            now += 1000;
            m.tick(now);
        }
        assertEquals(Meneur.Etape.LOUPS, m.etape());
        for (UUID id : m.ordre()) {
            Habitant h = m.habitant(id);
            boolean pf = h.role() == Role.PETITE_FILLE;
            assertEquals(h.estLoup() || pf, m.eveille(id), h.role().nom());
            assertEquals(h.estLoup() ? Meneur.Action.LOUPS : pf ? Meneur.Action.PETITE_FILLE : Meneur.Action.AUCUNE,
                    m.action(id));
        }
        UUID loup = premier(m, Habitant::estLoup);
        assertNotNull(m.loup(loup, loup, now), "un loup ne dévore pas un loup");
    }

    @Test
    void unJoueurQuiPartMeurtEtLaPartieContinue() {
        Meneur m = meneur(Mode.NORMAL, 7, 21);
        m.demarrer(now);
        now += Meneur.DISTRIBUTION_MS + 1;
        m.tick(now);
        UUID villageois = premier(m, h -> !h.estLoup() && h.role() != Role.CHASSEUR);
        partis.add(villageois);
        m.abandon(villageois, now);
        assertFalse(m.vivant(villageois));
        assertTrue(m.spectateur(villageois));
        assertFalse(journal.morts.contains(villageois), "parti : on ne le touche plus (pas de « mort » à montrer)");
        assertEquals("morts", m.salle(villageois));
        assertTrue(journal.tout().contains("Joueur"), journal.tout());
        // la partie va jusqu'au bout sans lui
        jouer(m, (mm, votant) -> premier(mm, h -> !h.id().equals(votant)), (mm, h) -> true);
        assertNotNull(m.partie().vainqueur());
    }

    @Test
    void leDernierLoupQuiPartFaitGagnerLeVillage() {
        Meneur m = meneur(Mode.SIMPLE, 5, 2);
        m.demarrer(now);
        now += Meneur.DISTRIBUTION_MS + 1;
        m.tick(now);
        List<UUID> loups = new ArrayList<>();
        for (Habitant h : m.partie().loups()) {
            loups.add(h.id());
        }
        for (UUID l : loups) {
            partis.add(l);
            m.abandon(l, now);
        }
        now += 1000;
        m.tick(now);
        assertEquals(Meneur.Etape.FIN, m.etape());
        assertEquals(PartieLG.Vainqueur.VILLAGE, m.partie().vainqueur());
        now += Meneur.FIN_MS + 1;
        m.tick(now);
        assertTrue(m.termine());
        for (UUID id : m.ordre()) {
            assertNull(m.salle(id), "à la fin, tout le monde se parle");
        }
    }

    @Test
    void leChasseurTireAvantDeRejoindreLesMorts() {
        // on cherche une graine où le Chasseur est désigné, puis éliminé par le vote du village
        for (long graine = 1; graine < 200; graine++) {
            journal.morts.clear();
            Meneur m = meneur(Mode.NORMAL, 8, graine);
            m.demarrer(now);
            UUID chasseur = null;
            for (Habitant h : m.partie().habitants()) {
                if (h.role() == Role.CHASSEUR) {
                    chasseur = h.id();
                }
            }
            if (chasseur == null) {
                continue;
            }
            UUID ch = chasseur;
            boolean[] tire = {false};
            for (int i = 0; i < 20_000 && !m.termine() && !tire[0]; i++) {
                now += 500;
                for (UUID id : m.ordre()) {
                    switch (m.action(id)) {
                        case LOUPS -> {
                            UUID v = premier(m, h -> !h.estLoup() && !h.id().equals(ch));
                            if (v != null) {
                                m.loup(id, v, now);
                            }
                        }
                        case SORCIERE -> m.rien(id, now);
                        case ELECTION -> m.voter(id, premier(m, h -> !h.id().equals(ch)), now);
                        case DEBAT -> {
                            if (!m.pret(id)) {
                                m.pret(id, now);
                            }
                        }
                        case VOTE -> m.voter(id, id.equals(ch) ? premier(m, h -> !h.id().equals(ch)) : ch, now);
                        case DECISION -> {
                            Attente a = m.attenteDe(id);
                            if (id.equals(ch) && a != null && a.type() == Attente.Type.CHASSEUR) {
                                assertFalse(m.vivant(ch), "le Chasseur est mort…");
                                assertFalse(m.spectateur(ch), "…mais pas encore spectateur : il tire d'abord");
                                assertFalse(journal.morts.contains(ch));
                                UUID cible = a.choix().get(0);
                                assertNull(m.decider(id, cible, now));
                                assertFalse(m.vivant(cible));
                                assertTrue(journal.morts.contains(ch), "maintenant, il rejoint les morts");
                                tire[0] = true;
                            } else {
                                m.passer(id, now);
                            }
                        }
                        case BOUC -> m.boucValider(id, now);
                        default -> {
                        }
                    }
                }
                m.tick(now);
            }
            if (tire[0]) {
                return;
            }
        }
        throw new AssertionError("aucune partie où le Chasseur tire");
    }

    @Test
    void leResultatNeCompteQueLeCampGagnant() {
        Meneur m = meneur(Mode.NORMAL, 9, 99);
        m.demarrer(now);
        m.arreter(PartieLG.Vainqueur.LOUPS, now);
        assertEquals(Meneur.Etape.FIN, m.etape());
        assertTrue(journal.tout().contains("Les rôles"), "les rôles de tous sont révélés : " + journal.tout());
        Classement.Resultat r = m.resultat();
        for (Habitant h : m.partie().habitants()) {
            boolean loup = h.camp() == Camp.LOUPS;
            if (!loup || m.partie().amoureuxDe(h.id()) == null) {
                assertEquals(loup, r.gagnants().contains(h.nom()));
            }
        }
        Meneur maudit = meneur(Mode.NORMAL, 9, 99);
        maudit.demarrer(now);
        maudit.arreter(PartieLG.Vainqueur.MAUDIT, now);
        assertTrue(maudit.resultat().gagnants().isEmpty());
    }
    // ── contre-vérification sceptique de la 2.6.0 ──

    @Test
    void lesRolesNeSontComptesQuALaFin() {
        // pendant la partie, rien à compter : /stat montrerait sinon « mj.loupgarou.role.loup-garou » monter en direct
        Meneur m = meneur(Mode.NORMAL, 7, 5);
        m.demarrer(now);
        assertTrue(m.rolesACompter().isEmpty(), "avant la distribution");
        now += Meneur.DISTRIBUTION_MS + 1;
        m.tick(now);
        assertTrue(m.etape().nuit(), m.etape().name());
        assertTrue(m.rolesACompter().isEmpty(), "pendant la nuit, aucun rôle compté");
        jouer(m, (mm, votant) -> premier(mm, h -> h.estLoup()), (mm, h) -> true);
        Map<UUID, Role> roles = m.rolesACompter();
        assertEquals(7, roles.size(), "à la fin, le rôle de chacun");
        for (Habitant h : m.partie().habitants()) {
            assertEquals(h.role(), roles.get(h.id()));
        }
        // une partie qui n'a pas pu commencer (trop peu de joueurs) ne compte pas
        Meneur court = new Meneur(reglages(Mode.NORMAL), journal, id -> true, 1, joueurs(3));
        court.demarrer(now);
        assertEquals(Meneur.Etape.FIN, court.etape());
        assertTrue(court.rolesACompter().isEmpty());
    }

    @Test
    void leTourChangeAChaqueEtape() {
        // un menu dessiné à une étape ne doit pas agir à la suivante (le clic part au tick suivant)
        Meneur m = meneur(Mode.NORMAL, 6, 8);
        m.demarrer(now);
        int t0 = m.tour();
        now += Meneur.DISTRIBUTION_MS + 1;
        m.tick(now);
        assertTrue(m.tour() > t0);
        Set<Integer> vus = new HashSet<>();
        Meneur.Etape avant = m.etape();
        vus.add(m.tour());
        for (int i = 0; i < 400 && !m.termine(); i++) {
            now += 500;
            int t = m.tour();
            m.tick(now);
            if (m.etape() != avant) {
                assertTrue(m.tour() > t, avant + " → " + m.etape());
                assertTrue(vus.add(m.tour()));
                avant = m.etape();
            }
        }
        assertTrue(MenuLoupGarou.perime(3, Meneur.Action.DEBAT, 0, 4, Meneur.Action.VOTE, 10_000),
                "« Prêt » cliqué pendant le débat, arrivé au vote : ignoré (pas de vote blanc)");
        assertTrue(MenuLoupGarou.perime(3, Meneur.Action.DEBAT, 0, 3, Meneur.Action.AUCUNE, 10_000));
        assertTrue(MenuLoupGarou.perime(4, Meneur.Action.VOTE, 9_900, 4, Meneur.Action.VOTE, 10_000),
                "juste après le redessin du menu ouvert : ignoré");
        assertFalse(MenuLoupGarou.perime(4, Meneur.Action.VOTE, 9_000, 4, Meneur.Action.VOTE, 10_000));
    }

    @Test
    void leJournalDuServeurAttendLaFinPourLaMeuteEtLesMorts() {
        assertTrue(PartieLoupGarou.journalTout("lg:7/village", "lg:7/"));
        assertFalse(PartieLoupGarou.journalTout("lg:7/meute", "lg:7/"));
        assertFalse(PartieLoupGarou.journalTout("lg:7/morts", "lg:7/"));
        assertFalse(PartieLoupGarou.journalTout("lg:8/village", "lg:7/"), "le village d'une autre partie");
    }
}
