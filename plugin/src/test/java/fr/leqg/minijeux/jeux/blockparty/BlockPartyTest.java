package fr.leqg.minijeux.jeux.blockparty;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique du Block Party : couleurs, sols, manches, musique, verdicts, cartes. */
class BlockPartyTest {

    private static final ReglagesBlockParty R = ReglagesBlockParty.defaut();

    // ── Couleurs et matières ──

    @Test
    void lesCouleursOntDesNomsEtDesBlocs() {
        assertEquals("le rouge", Couleur.ROUGE.avecArticle());
        assertEquals("l'orange", Couleur.ORANGE.avecArticle());
        assertEquals("red_concrete", Couleur.ROUGE.bloc(Matiere.BETON));
        assertEquals("light_blue_wool", Couleur.BLEU_CLAIR.bloc(Matiere.LAINE));
        assertEquals("lime_terracotta", Couleur.VERT_CLAIR.bloc(Matiere.TERRE_CUITE));
        for (Couleur c : Couleur.values()) {
            for (Matiere m : Matiere.values()) {
                assertEquals(c, Couleur.deBloc(c.bloc(m)), c + " " + m);
                assertEquals(c, Couleur.deBloc("minecraft:" + c.bloc(m)), c + " " + m);
            }
            assertTrue(c.texte().matches("#[0-9a-f]{6}"), c.texte());
        }
        assertEquals(16, Couleur.values().length);
    }

    // ── Sols ──

    @Test
    void chaqueMotifDonneUnSolValideEtVarie() {
        for (Motif motif : Motif.values()) {
            for (int cote : new int[]{24, 28, 32}) {
                for (int manche : new int[]{1, 5, 12, 25}) {
                    int nb = Danse.nbCouleurs(manche);
                    List<Couleur> pal = List.of(Couleur.values()).subList(0, nb);
                    int[][] sol = Sols.dessiner(motif, cote, pal, manche, new SplittableRandom(manche * 31L + cote));
                    assertEquals(cote, sol.length);
                    int[] n = Sols.compter(sol, nb);
                    int presentes = 0;
                    for (int c : n) {
                        if (c > 0) {
                            presentes++;
                        }
                    }
                    for (int[] ligne : sol) {
                        assertEquals(cote, ligne.length);
                        for (int v : ligne) {
                            assertTrue(v >= 0 && v < nb, motif + " : " + v);
                        }
                    }
                    assertTrue(presentes >= Math.min(nb, 4), motif + " cote " + cote + " manche " + manche + " : "
                            + presentes + " couleurs");
                }
            }
        }
    }

    @Test
    void leLogoEcritLEQGQuandIlTient() {
        String[] l = Sols.logo(32);
        assertTrue(l[0].length() <= 32);
        assertTrue(String.join("", l).contains("#"));
    }

    // ── Manches ──

    @Test
    void leDelaiRaccourcitDeCinqAUneSecondeEtDemie() {
        assertEquals(5000, Danse.delaiMs(1, 5000, 1500, 25));
        long avant = Long.MAX_VALUE;
        for (int m = 1; m <= 25; m++) {
            long d = Danse.delaiMs(m, 5000, 1500, 25);
            assertTrue(d <= avant, "manche " + m);
            assertTrue(d >= 1500 && d <= 5000);
            avant = d;
        }
        assertEquals(1500, Danse.delaiMs(25, 5000, 1500, 25));
        assertEquals(1500, Danse.delaiMs(20, 5000, 1500, 25));
        assertEquals("2,5 s", Danse.secondes(2500));
        assertEquals("1,5 s", Danse.secondes(1500));
        assertEquals("5,0 s", Danse.secondes(5000));
    }

    @Test
    void deplusEnPlusDeCouleurs() {
        assertEquals(6, Danse.nbCouleurs(1));
        assertTrue(Danse.nbCouleurs(10) > Danse.nbCouleurs(1));
        assertEquals(16, Danse.nbCouleurs(25));
        for (int m = 1; m < 40; m++) {
            assertTrue(Danse.nbCouleurs(m + 1) >= Danse.nbCouleurs(m));
            assertTrue(Danse.nbCouleurs(m) <= 16);
        }
    }

    @Test
    void chaqueMancheAAssezDePlacesSurLaBonneCouleur() {
        for (long graine = 1; graine <= 40; graine++) {
            for (int joueurs : new int[]{1, 4, 8, 15}) {
                int cote = Piste.cote(joueurs);
                Danse.Manche avant = null;
                for (int m = 1; m <= 25; m++) {
                    Danse.Manche ma = Danse.preparer(graine, m, cote, joueurs, R, avant);
                    assertEquals(cote, ma.cote());
                    assertTrue(ma.palette().contains(ma.couleur()));
                    int n = Sols.compter(ma.sol(), ma.palette().size())[ma.indexCouleur()];
                    assertTrue(n >= Danse.blocsMinimum(joueurs) || n == maxi(ma),
                            "graine " + graine + " manche " + m + " : " + n + " blocs de " + ma.couleur());
                    if (ma.bonus() != null) {
                        assertTrue(ma.bonusX() >= 0 && ma.bonusX() < cote && ma.bonusZ() >= 0 && ma.bonusZ() < cote);
                        assertTrue(m >= R.bonusDes());
                    }
                    if (ma.matiere() == Matiere.TERRE_CUITE) {
                        assertTrue(m >= 10);
                    }
                    avant = ma;
                }
            }
        }
    }

    private static int maxi(Danse.Manche ma) {
        int best = 0;
        for (int c : Sols.compter(ma.sol(), ma.palette().size())) {
            best = Math.max(best, c);
        }
        return best;
    }

    @Test
    void laCouleurChangeSouventEtLesMotifsVarient() {
        int memes = 0;
        int total = 0;
        Set<Motif> vus = EnumSet.noneOf(Motif.class);
        for (long graine = 1; graine <= 30; graine++) {
            Danse.Manche avant = null;
            for (int m = 1; m <= 25; m++) {
                Danse.Manche ma = Danse.preparer(graine, m, 28, 6, R, avant);
                vus.add(ma.motif());
                if (avant != null) {
                    total++;
                    if (avant.couleur() == ma.couleur()) {
                        memes++;
                    }
                    assertNotEquals(avant.motif(), ma.motif(), "même motif deux fois de suite");
                }
                avant = ma;
            }
        }
        assertTrue(memes * 10 < total, memes + " / " + total);
        assertEquals(EnumSet.allOf(Motif.class), vus);
    }

    @Test
    void lesManchesSontLesMemesPourLaMemeGraine() {
        Danse.Manche a = Danse.preparer(77, 7, 28, 6, R, null);
        Danse.Manche b = Danse.preparer(77, 7, 28, 6, R, null);
        assertEquals(a.couleur(), b.couleur());
        assertEquals(a.motif(), b.motif());
        for (int x = 0; x < 28; x++) {
            assertArrayEquals(a.sol()[x], b.sol()[x]);
        }
        assertEquals(a.danseMs(), b.danseMs());
        assertTrue(a.danseMs() >= R.danseMinSec() * 1000L && a.danseMs() <= R.danseMaxSec() * 1000L);
    }

    @Test
    void sansBonusNiTerreCuiteQuandOnLesCoupe() {
        ReglagesBlockParty sans = new ReglagesBlockParty(true, 2, 15, 25, 5000, 1500, 3, 7, false, 35, 2, false,
                ReglagesBlockParty.Musique.NOTES, null, true);
        for (long g = 1; g < 20; g++) {
            for (int m = 1; m <= 25; m++) {
                Danse.Manche ma = Danse.preparer(g, m, 32, 10, sans, null);
                assertNull(ma.bonus());
                assertNotEquals(Matiere.TERRE_CUITE, ma.matiere());
            }
        }
    }

    // ── Musique ──

    @Test
    void lesAirsTiennentSurUnBlocMusical() {
        for (Melodies.Melodie mel : Melodies.TOUTES) {
            assertEquals(mel.notes().length, mel.basse().length, mel.nom());
            assertEquals(64, mel.longueur(), mel.nom());
            assertEquals(8, mel.batterie().length(), mel.nom());
            for (int n : mel.notes()) {
                assertTrue(n >= -2 && n <= 24, mel.nom() + " : " + n);
            }
        }
        assertEquals(0, Melodies.hauteur("F#3"));
        assertEquals(24, Melodies.hauteur("F#5"));
        assertEquals(6, Melodies.hauteur("C4"));
        assertThrows(IllegalArgumentException.class, () -> Melodies.hauteur("C6"));
        assertEquals(1.0f, Melodies.pitch(12), 1e-6);
        assertEquals(0.5f, Melodies.pitch(0), 1e-6);
        assertEquals(2.0f, Melodies.pitch(24), 1e-6);
        // l'air change toutes les trois manches
        assertEquals(Melodies.air(1, 9), Melodies.air(3, 9));
        assertNotEquals(Melodies.air(3, 9), Melodies.air(4, 9));
    }

    // ── Verdicts ──

    private static Podium.Danseur d(String nom, int tombe, long tick) {
        return new Podium.Danseur(UUID.nameUUIDFromBytes(nom.getBytes()), nom, tombe, tick, false);
    }

    @Test
    void lesVerdicts() {
        // la partie continue
        assertNull(Podium.juger(List.of(d("Alice", 0, 0), d("Bob", 0, 0), d("Chloé", 3, 10)), 3, 25, false));
        // un seul debout
        Podium.Verdict v = Podium.juger(List.of(d("Alice", 0, 0), d("Bob", 4, 10), d("Chloé", 3, 10)), 4, 25, false);
        assertEquals(List.of("Alice"), v.gagnants());
        assertEquals("Alice gagne !", v.phrase());
        // plusieurs à la dernière manche
        v = Podium.juger(List.of(d("Alice", 0, 0), d("Bob", 0, 0), d("Chloé", 3, 10)), 25, 25, false);
        assertTrue(v.ensemble());
        assertEquals("Après 25 manches, Alice et Bob gagnent ensemble !", v.phrase());
        // tout le monde tombe ensemble
        v = Podium.juger(List.of(d("Alice", 9, 100), d("Bob", 9, 104), d("Chloé", 3, 10)), 9, 25, false);
        assertEquals(List.of("Alice", "Bob"), v.gagnants());
        assertEquals("Tout le monde est tombé à la manche 9 : Alice et Bob gagnent ensemble !", v.phrase());
        // entraînement
        assertNull(Podium.juger(List.of(d("Alice", 0, 0)), 5, 25, true));
        assertEquals("Entraînement terminé", Podium.juger(List.of(d("Alice", 5, 3)), 5, 25, true).phrase());
        // quelqu'un est parti
        List<Podium.Danseur> l = new ArrayList<>(List.of(d("Alice", 0, 0)));
        l.add(new Podium.Danseur(UUID.randomUUID(), "Bob", 0, 0, true));
        assertEquals("Alice gagne !", Podium.juger(l, 2, 25, false).phrase());
    }

    @Test
    void leClassementSuitLOrdreDesChutes() {
        List<Podium.Danseur> l = List.of(d("Alice", 0, 0), d("Bob", 12, 500), d("Chloé", 9, 300), d("Dan", 9, 300),
                d("Eve", 2, 40), new Podium.Danseur(UUID.randomUUID(), "Fred", 0, 0, true), d("Gus", 12, 480));
        List<Podium.Place> p = Podium.classement(l);
        assertEquals("1. Alice · 2. Bob (manche 12) · 3. Gus (manche 12) · 4. Chloé et Dan (manche 9) · 6. Eve (manche 2)",
                Podium.texte(p));
    }

    // ── Cartes et réglages ──

    @Test
    void lesNomsDeCartes() {
        assertEquals(CarteBlockParty.BOITE, CarteBlockParty.lire("boite"));
        assertEquals(CarteBlockParty.BOITE, CarteBlockParty.lire("La Boîte de nuit"));
        assertEquals(CarteBlockParty.FOIRE, CarteBlockParty.lire("fête foraine"));
        assertEquals(CarteBlockParty.PLAGE, CarteBlockParty.lire("Plage"));
        assertNull(CarteBlockParty.lire("auto"));
        assertNull(CarteBlockParty.lire("nimportequoi"));
        for (CarteBlockParty c : CarteBlockParty.values()) {
            assertEquals(c, CarteBlockParty.lire(c.id()));
            assertEquals(c, CarteBlockParty.lire(c.nom()));
        }
        assertEquals(CarteBlockParty.BOITE, CarteBlockParty.choisir(CarteBlockParty.PLAGE, CarteBlockParty.BOITE, 3));
        assertEquals(CarteBlockParty.PLAGE, CarteBlockParty.choisir(CarteBlockParty.PLAGE, null, 3));
        assertEquals(CarteBlockParty.BOITE, CarteBlockParty.choisir(null, CarteBlockParty.BOITE, 3));
        assertNotNull(CarteBlockParty.choisir(null, null, 3));
        Map<String, CarteBlockParty> votes = new HashMap<>();
        votes.put("a", CarteBlockParty.FOIRE);
        votes.put("b", CarteBlockParty.FOIRE);
        votes.put("c", CarteBlockParty.PLAGE);
        assertEquals(CarteBlockParty.FOIRE, CarteBlockParty.depouiller(votes, 1));
        assertNull(CarteBlockParty.depouiller(Map.of(), 1));
    }

    @Test
    void lesBonusEtLaMusiqueSeLisent() {
        for (Bonus b : Bonus.values()) {
            assertEquals(b, Bonus.lire(b.id()));
            assertFalse(b.nom().isBlank());
            assertFalse(b.effet().isBlank());
        }
        assertEquals(ReglagesBlockParty.Musique.DISQUES, ReglagesBlockParty.Musique.lire("disques"));
        assertEquals(ReglagesBlockParty.Musique.AUCUNE, ReglagesBlockParty.Musique.lire("aucune"));
        assertNull(ReglagesBlockParty.Musique.lire("jazz"));
        assertTrue(R.dureeMaxSec() > 25 * 8);
        assertTrue(R.voteOuvert());
    }

    @Test
    void lesDepartsSontSurLaPiste() {
        for (int j = 1; j <= 16; j++) {
            int cote = Piste.cote(j);
            List<fr.leqg.minijeux.jeu.PlanArene.Point> a = Piste.apparitions(cote, j);
            assertEquals(Math.min(16, j), a.size());
            for (var p : a) {
                assertTrue(Piste.dedans(cote, (int) Math.floor(p.x()), (int) Math.floor(p.z())), p.toString());
                assertEquals(Piste.SOL + 1, p.y());
            }
        }
        assertTrue(Piste.cote(15) + 2 <= 2 * Piste.ZONE);
    }

    @Test
    void lEchauffementLaisseDuTempsEtDeGrandsCarres() {
        ReglagesBlockParty r = ReglagesBlockParty.defaut();
        for (long g = 1; g <= 40; g++) {
            Danse.Manche m1 = Danse.preparer(g, 1, 24, 2, r, null);
            Danse.Manche m2 = Danse.preparer(g, 2, 24, 2, m1 == null ? r : r, m1);
            Danse.Manche m3 = Danse.preparer(g, 3, 24, 2, r, m2);
            assertTrue(m1.delaiMs() >= 6000 && m2.delaiMs() >= 6000, "échauffement trop court");
            assertTrue(m3.delaiMs() < 6000, "la manche 3 accélère");
            // la couleur tirée a de la place : au moins un carré de 4 x 4 (ou une rayure de 4) en entier
            int n = 0;
            for (int x = 0; x < 24; x++) {
                for (int z = 0; z < 24; z++) {
                    if (m1.a(x, z) == m1.couleur()) {
                        n++;
                    }
                }
            }
            assertTrue(n >= 16, "manche 1 : " + n + " blocs de la bonne couleur");
        }
        assertEquals(4, Sols.taille(1, new java.util.SplittableRandom(1)));
        assertEquals(4, Sols.taille(2, new java.util.SplittableRandom(1)));
    }

    @Test
    void lesCouleursDesTextesSontCellesDuBeton() {
        assertEquals("#2d2f8f", Couleur.BLEU.vraie());
        assertEquals("#080a0f", Couleur.NOIR.vraie());
        for (Couleur c : Couleur.values()) {
            assertTrue(c.vraie().matches("#[0-9a-f]{6}"), c.vraie());
            assertTrue(c.titre().contains(c.nom().toUpperCase(java.util.Locale.ROOT)));
            assertFalse(c.titre().contains("■"), "pas de ■ dans le titre (trop large)");
            assertTrue(c.carre().contains(c.vraie()));
            // le mot se lit sur un fond sombre : clair assez (le noir, le gris et le marron s'écrivent en blanc)
            int rgb = Integer.parseInt(c.texte().substring(1), 16);
            double l = 0.2126 * (rgb >> 16 & 255) + 0.7152 * (rgb >> 8 & 255) + 0.0722 * (rgb & 255);
            assertTrue(l >= 80, c + " : mot trop sombre (" + l + ")");
            assertEquals(c.sombre(), c.texte().equals("#ffffff"), c.toString());
        }
        assertTrue(Couleur.GRIS.avecArticle().contains("foncé"));
        assertTrue(Couleur.GRIS_CLAIR.avecArticle().contains("pâle"));
    }

    // ── Sceptique : qui flotte ou s'enfonce au-dessus du trou est tombé ──

    @Test
    void unJoueurAuDessusDuTrouNEstPasPorte() {
        // un seul carré gardé : (5, 5)
        Piste.Plein plein = (x, z) -> x == 5 && z == 5;
        assertTrue(Piste.porte(5.5, 5.5, plein), "au milieu de son carré");
        assertTrue(Piste.porte(6.25, 5.5, plein), "à cheval sur le bord (accroupi) : encore porté");
        assertFalse(Piste.porte(6.3, 5.5, plein), "la boîte touche seulement le bord du carré : plus portée");
        assertFalse(Piste.porte(8.5, 8.5, plein), "au-dessus du trou");
    }

    @Test
    void auRasDuSolOnTombeEnSautantOnMonte() {
        int sol = Piste.SOL;
        assertTrue(Piste.auRasDuSol(sol + 1.0), "debout (ou flottant) au niveau de la piste");
        assertTrue(Piste.auRasDuSol(sol + 0.4), "en train de tomber dans le trou");
        // le premier tick d'un saut monte de 0,42 : un sauteur n'est jamais compté au ras du sol plus d'un tick
        assertFalse(Piste.auRasDuSol(sol + 1.0 + 0.42));
        assertTrue(Piste.dansLeSol(sol + 0.5), "les pieds dans l'épaisseur de la piste");
        assertFalse(Piste.dansLeSol(sol + 1.0), "debout sur la piste");
        assertTrue(PartieBlockParty.SANS_APPUI_TICKS >= 5 && PartieBlockParty.SANS_APPUI_TICKS * 50L
                < PartieBlockParty.CHUTE_MS, "un flotteur est pris pendant la chute, un sauteur jamais");
    }
}
