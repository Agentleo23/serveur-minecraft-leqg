package fr.leqg.minijeux.jeux.lemur;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le Mur, la logique pure : les formes et leurs places, le tirage des murs, la collision (chaque place se passe dans
 * sa posture et pas dans une autre, un saut a une vraie fenêtre), le rythme des vagues, les sens, le choix des cartes.
 */
class LeMurTest {

    private static final double DEBOUT = 1.8;
    private static final double ACCROUPI = 1.5;

    // ════════════════════════════════════════════════════════════
    //  Formes
    // ════════════════════════════════════════════════════════════

    @Test
    void lesFormesOntDesPlacesEtDesIdentifiantsUniques() {
        Set<String> ids = new HashSet<>();
        for (Forme f : Forme.CATALOGUE) {
            assertTrue(ids.add(f.id()), "en double : " + f.id());
            assertTrue(f.capacite() >= 1, f.id() + " sans place");
            assertTrue(f.hauteur() <= Forme.RANGS && f.largeur() <= 9, f.id());
            assertEquals(f, Forme.lire(f.id()));
        }
        assertEquals(1, Forme.BONHOMME.capacite());
        assertEquals(2, Forme.ETOILE.capacite());
        assertEquals(1, Forme.COEUR.capacite());
        assertEquals(4, Forme.QG.capacite());
        assertEquals(List.of(Posture.ACCROUPI), Forme.TUNNEL.postures());
        assertEquals(List.of(Posture.SAUT), Forme.GRENOUILLE.postures());
        assertEquals(List.of(Posture.DEBOUT), Forme.COEUR.postures());
        assertNull(Forme.lire("licorne"));
        // les trois postures sont représentées, et les plus simples d'abord (l'entraînement suit l'ordre)
        assertEquals(Posture.DEBOUT, Forme.CATALOGUE.getFirst().postures().getFirst());
        Set<Posture> toutes = new HashSet<>();
        Forme.CATALOGUE.forEach(f -> toutes.addAll(f.postures()));
        assertEquals(Set.of(Posture.values()), toutes);
    }

    @Test
    void ouvertures() {
        for (int n = 1; n <= 15; n++) {
            Forme o = Forme.ouverture(n);
            assertEquals(n, o.capacite());
            assertEquals(List.of(Posture.DEBOUT), o.postures());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Collision : chaque place se passe dans sa posture
    // ════════════════════════════════════════════════════════════

    /** Le mur passe-t-il sur un joueur immobile (sur toute la traversée) ? */
    private static boolean touchePendantLePassage(Paroi p, double u, double pieds, double hauteur) {
        for (double e = 1.5; e >= -1.5; e -= 0.01) {
            if (Collision.touche(p, u, pieds, hauteur, e)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Un saut qui part au tick {@code depart} (le mur avance de {@code v} blocs par seconde, l'écart part de 2 blocs
     * devant) : touché ?
     */
    private static boolean sautTouche(Paroi p, double u, double v, int depart) {
        return sautTouche(p, u, v, depart, false);
    }

    /** Comme le serveur : en l'air, les pieds comptent un peu plus haut au-dessus d'une demi-dalle ({@code indulgent}). */
    private static boolean sautTouche(Paroi p, double u, double v, int depart, boolean indulgent) {
        double pieds = 0;
        double vy = 0;
        boolean enLAir = false;
        for (int t = 0; t < 200; t++) {
            double ecart = 2.0 - v * t / 20.0;
            if (t == depart) {
                vy = 0.42;
                enLAir = true;
            }
            if (enLAir) {
                pieds += vy;
                vy = (vy - 0.08) * 0.98;
                if (pieds <= 0) {
                    pieds = 0;
                    enLAir = false;
                }
            }
            if (Collision.touche(p, u, pieds, DEBOUT, ecart, indulgent && enLAir && pieds > 0.05)) {
                return true;
            }
            if (ecart < -1.0) {
                break;
            }
        }
        return false;
    }

    @Test
    void chaquePlaceSePasseDansSaPostureEtPasDansUneAutre() {
        for (Forme f : Forme.CATALOGUE) {
            Paroi p = Paroi.seule(17, f);
            for (Paroi.Place pl : p.places()) {
                double u = pl.colonne() + 0.5;
                switch (pl.posture()) {
                    case DEBOUT -> {
                        assertFalse(touchePendantLePassage(p, u, 0, DEBOUT), f.id() + " : debout au milieu");
                        assertFalse(touchePendantLePassage(p, u + 0.25, 0, DEBOUT), f.id() + " : un peu à droite");
                        assertFalse(touchePendantLePassage(p, u - 0.25, 0, DEBOUT), f.id() + " : un peu à gauche");
                        assertFalse(touchePendantLePassage(p, u, 0, ACCROUPI), f.id() + " : accroupi passe aussi");
                    }
                    case ACCROUPI -> {
                        assertFalse(touchePendantLePassage(p, u, 0, ACCROUPI), f.id() + " : accroupi");
                        assertTrue(touchePendantLePassage(p, u, 0, DEBOUT), f.id() + " : debout, la tête touche");
                    }
                    case SAUT -> {
                        assertTrue(touchePendantLePassage(p, u, 0, DEBOUT), f.id() + " : sans sauter, les pieds");
                        assertTrue(touchePendantLePassage(p, u, 0, ACCROUPI), f.id() + " : accroupi, les pieds");
                    }
                }
            }
            // hors des trous (la colonne du bord du mur, toujours pleine) : touché
            assertTrue(touchePendantLePassage(p, 0.5, 0, ACCROUPI), f.id() + " : hors du trou");
        }
    }

    @Test
    void entreDeuxColonnesDUnTrouEtroitOnEstTouche() {
        Paroi p = Paroi.seule(17, Forme.BONHOMME);
        double u = p.places().getFirst().colonne() + 0.5;
        assertTrue(touchePendantLePassage(p, u + 0.6, 0, DEBOUT), "à moitié dans le mur");
        assertTrue(touchePendantLePassage(p, u - 1.0, 0, DEBOUT), "une colonne à côté");
    }

    @Test
    void unSautAUneVraieFenetreALaVitesseMaximaleDesMursASauter() {
        for (Forme f : List.of(Forme.SAUTE_MOUTON, Forme.HAIE, Forme.GRENOUILLE)) {
            Paroi p = Paroi.seule(17, f);
            double u = p.places().getFirst().colonne() + 0.5;
            for (double v : new double[]{2.5, 3.5, ReglagesLeMur.VITESSE_SAUT}) {
                int bons = 0;
                for (int d = 0; d < 80; d++) {
                    if (!sautTouche(p, u, v, d)) {
                        bons++;
                    }
                }
                assertTrue(bons >= 4, f.id() + " à " + v + " blocs/s : " + bons + " ticks pour sauter");
                assertTrue(sautTouche(p, u, v, 199), f.id() + " : sans sauter, touché");
            }
        }
    }

    /** Le premier tick où le mur arrive à cet écart (le mur part à 2 blocs, comme dans {@link #sautTouche}). */
    private static int tickA(double ecart, double v) {
        int t = 0;
        while (2.0 - v * t / 20.0 > ecart) {
            t++;
        }
        return t;
    }

    @Test
    void auSignalSauteOnPasseMemeAvecDeuxTicksDeRetardOuDAvance() {
        for (Forme f : List.of(Forme.SAUTE_MOUTON, Forme.HAIE, Forme.GRENOUILLE)) {
            Paroi p = Paroi.seule(17, f);
            for (Paroi.Place pl : p.places()) {
                if (pl.posture() != Posture.SAUT) {
                    continue;
                }
                double u = pl.colonne() + 0.5;
                for (double v : new double[]{2.5, ReglagesLeMur.VITESSE_ENTRAINEMENT, ReglagesLeMur.VITESSE_SAUT}) {
                    // le signal « Saute ! », puis le temps de réagir : on appuie au bon moment, à deux ticks près
                    int signal = tickA(Collision.ecartDuSignal(v / 20.0), v);
                    int bon = tickA(Collision.ecartDuSaut(v / 20.0), v);
                    assertEquals(Collision.REACTION, bon - signal, 1.0, f.id() + " à " + v);
                    for (int retard = -2; retard <= 2; retard++) {
                        assertFalse(sautTouche(p, u, v, bon + retard, true), f.id() + " à " + v + " blocs/s, "
                                + retard + " ticks de retard");
                    }
                    // et même trois ticks : le serveur voit le joueur un peu en retard
                    assertFalse(sautTouche(p, u, v, bon + 3, true), f.id() + " à " + v + " : 3 ticks de retard");
                    assertFalse(sautTouche(p, u, v, bon - 3, true), f.id() + " à " + v + " : 3 ticks d'avance");
                    // sans sauter : poussé
                    assertTrue(sautTouche(p, u, v, 199, true), f.id() + " : sans sauter, touché");
                }
            }
        }
    }

    @Test
    void auDessusDuMurRienNeTouche() {
        Paroi p = Paroi.seule(17, Forme.BONHOMME);
        assertFalse(touchePendantLePassage(p, 0.5, Forme.RANGS + 0.2, DEBOUT));
        assertTrue(touchePendantLePassage(p, 0.5, Forme.RANGS - 1.0, DEBOUT));
    }

    @Test
    void laFenetreDeContact() {
        Paroi p = Paroi.seule(17, Forme.BONHOMME);
        assertFalse(Collision.touche(p, 0.5, 0, DEBOUT, 1.1), "encore devant");
        // poussé un peu avant que le mur n'arrive sur lui : la caméra n'entre jamais dans le mur
        assertTrue(Collision.touche(p, 0.5, 0, DEBOUT, 0.9));
        assertTrue(Collision.touche(p, 0.5, 0, DEBOUT, 0.5));
        assertTrue(Collision.touche(p, 0.5, 0, DEBOUT, -0.1));
        assertFalse(Collision.touche(p, 0.5, 0, DEBOUT, -0.3), "déjà passé");
    }

    @Test
    void unJoueurPousseQuiNASuitPasNeTraversePasLeMur() {
        Paroi p = Paroi.seule(17, Forme.BONHOMME);
        // dans le plein du mur (colonne 0, toujours pleine), déjà poussé, mais encore vu derrière le milieu du mur
        assertTrue(Collision.resteDansLeMur(true, p, 0.5, 0, DEBOUT, -0.3));
        assertTrue(Collision.resteDansLeMur(true, p, 0.5, 0, DEBOUT, -2.5));
        // jamais poussé : il a passé le mur normalement (dans un trou)
        assertFalse(Collision.resteDansLeMur(false, p, 0.5, 0, DEBOUT, -0.3));
        // encore dans la fenêtre : poussé normalement, pas rattrapé
        assertFalse(Collision.resteDansLeMur(true, p, 0.5, 0, DEBOUT, 0.2));
        // trop loin derrière : on n'y touche plus
        assertFalse(Collision.resteDansLeMur(true, p, 0.5, 0, DEBOUT, -3.5));
        // poussé, puis glissé dans un trou : il passe
        Paroi.Place pl = p.places().get(0);
        Posture po = pl.posture();
        double hauteur = po == Posture.ACCROUPI ? 1.5 : DEBOUT;
        double pieds = po == Posture.SAUT ? 1.0 : 0;
        if (po != Posture.SAUT) {
            assertFalse(Collision.resteDansLeMur(true, p, pl.colonne() + 0.5, pieds, hauteur, -0.3));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le tirage des murs
    // ════════════════════════════════════════════════════════════

    @Test
    void unMurAJusteLesPlacesVoulues() {
        for (int largeur : new int[]{13, 15, 17, 19}) {
            for (int voulues = 1; voulues <= 16; voulues++) {
                for (int vague = 1; vague <= 12; vague += 3) {
                    for (long g = 0; g < 25; g++) {
                        Paroi p = Paroi.tirer(new SplittableRandom(g * 31 + voulues), largeur, voulues, vague);
                        int attendu = Math.min(voulues, largeur - 2);
                        assertEquals(attendu, p.places().size(), largeur + "/" + voulues + "/" + vague + "/" + g
                                + " : " + p.noms());
                        // jamais de trou dans les deux colonnes du bord
                        for (int r = 0; r < Forme.RANGS; r++) {
                            assertEquals(Cellule.PLEIN, p.cellule(0, r));
                            assertEquals(Cellule.PLEIN, p.cellule(largeur - 1, r));
                        }
                        // deux trous ne se touchent jamais
                        for (int i = 1; i < p.trous().size(); i++) {
                            Paroi.Trou a = p.trous().get(i - 1);
                            Paroi.Trou b = p.trous().get(i);
                            assertTrue(b.colonne() >= a.colonne() + a.forme().largeur() + 1, p.noms());
                        }
                        assertTrue(p.trous().stream().filter(t -> t.forme().postures().contains(Posture.SAUT))
                                .count() <= 1, "une seule forme à sauter : " + p.noms());
                        for (Paroi.Trou t : p.trous()) {
                            assertTrue(t.forme().vagueMin() <= vague, t.forme().id() + " trop tôt");
                        }
                    }
                }
            }
        }
    }

    @Test
    void lesDebutantsCommencentDebout() {
        for (long g = 0; g < 200; g++) {
            Paroi p = Paroi.tirer(new SplittableRandom(g), 15, 3, 1);
            assertEquals(List.of(Posture.DEBOUT), p.postures(), p.noms());
        }
        // plus tard, on voit les trois postures
        Set<Posture> vues = new HashSet<>();
        Set<String> formes = new HashSet<>();
        for (long g = 0; g < 400; g++) {
            Paroi p = Paroi.tirer(new SplittableRandom(g), 17, 1 + (int) (g % 6), 8);
            vues.addAll(p.postures());
            p.trous().forEach(t -> formes.add(t.forme().id()));
        }
        assertEquals(Set.of(Posture.values()), vues);
        for (Forme f : Forme.CATALOGUE) {
            assertTrue(formes.contains(f.id()), "jamais tirée : " + f.id());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Vagues et sens
    // ════════════════════════════════════════════════════════════

    @Test
    void leRythmeDesVagues() {
        ReglagesLeMur r = ReglagesLeMur.defaut();
        assertEquals(2.5, Vagues.vitesse(r, 1, false), 1e-9);
        assertEquals(2.8, Vagues.vitesse(r, 2, false), 1e-9);
        assertEquals(7.0, Vagues.vitesse(r, 40, false), 1e-9);
        assertEquals(ReglagesLeMur.VITESSE_SAUT, Vagues.vitesse(r, 40, true), 1e-9);
        assertTrue(ReglagesLeMur.VITESSE_SAUT <= 3.0, "un mur à sauter ne va jamais plus vite que 3 blocs/s");
        // l'entraînement : toujours la même vitesse, de 2,5 à 3 blocs/s
        for (int v = 1; v <= 60; v++) {
            double e = Vagues.vitesse(r, v, v % 2 == 0, true);
            assertEquals(ReglagesLeMur.VITESSE_ENTRAINEMENT, e, 1e-9);
            assertTrue(e >= 2.5 && e <= 3.0);
        }
        assertEquals(6, r.serreDes());
        assertEquals(1, Vagues.places(1, 1, true, 4, 15));
        assertEquals(6, Vagues.places(1, 5, false, 4, 15));
        assertEquals(6, Vagues.places(5, 5, false, 6, 15), "avant la vague 6 : une place de plus");
        // à partir de la vague 6 : une vague sur deux une de moins, l'autre juste autant
        assertEquals(4, Vagues.places(6, 5, false, 6, 15));
        assertEquals(5, Vagues.places(7, 5, false, 6, 15));
        assertEquals(4, Vagues.places(8, 5, false, 6, 15));
        assertEquals(4, Vagues.places(4, 5, false, 4, 15));
        assertEquals(2, Vagues.places(9, 2, false, 4, 15));
        assertEquals(1, Vagues.places(10, 2, false, 4, 15));
        assertEquals(15, Vagues.places(1, 15, false, 4, 15));
        SplittableRandom rng = new SplittableRandom(3);
        for (int i = 0; i < 100; i++) {
            assertEquals(Sens.NORD, Vagues.sens(rng, 3, Sens.NORD, false));
            assertEquals(Sens.NORD, Vagues.sens(rng, 15, Sens.NORD, true));
            assertFalse(Vagues.double_(rng, 2, false));
        }
        Set<Sens> vus = new HashSet<>();
        int doubles = 0;
        for (int i = 0; i < 400; i++) {
            vus.add(Vagues.sens(rng, 12, Sens.NORD, false));
            doubles += Vagues.double_(rng, 10, false) ? 1 : 0;
        }
        assertEquals(Set.of(Sens.values()), vus);
        assertTrue(doubles > 50 && doubles < 300, String.valueOf(doubles));
    }

    @Test
    void lesSensRangentLesColonnesDeGaucheADroite() {
        int h = 6;
        for (Sens s : Sens.values()) {
            for (int i = 0; i < 2 * h + 3; i++) {
                int b = s.bloc(i, h);
                assertTrue(Math.abs(b) <= h + 1);
                // le milieu du bloc tombe dans sa colonne
                double u = s.selonX() ? s.colonne(0, b + 0.5, h) : s.colonne(b + 0.5, 0, h);
                assertEquals(i, (int) Math.floor(u), s + " colonne " + i);
            }
            assertTrue(s.parcouru(s.depart(h, Plateau.APPROCHE), s.bordProche(h)) > 10);
            assertTrue(s.parcouru(s.bordProche(h), s.bordLoin(h)) > 2 * h);
            assertTrue(s.parcouru(s.bordLoin(h), s.arrivee(h, Plateau.APRES)) > 0);
        }
        // pour qui regarde le mur arriver, la colonne 0 est à gauche : venant du nord (on regarde vers le nord),
        // la gauche est à l'ouest
        assertTrue(Sens.NORD.bloc(0, h) < Sens.NORD.bloc(1, h));
        assertTrue(Sens.SUD.bloc(0, h) > Sens.SUD.bloc(1, h));
        assertTrue(Sens.EST.bloc(0, h) < Sens.EST.bloc(1, h));
        assertTrue(Sens.OUEST.bloc(0, h) > Sens.OUEST.bloc(1, h));
    }

    // ════════════════════════════════════════════════════════════
    //  Cartes et réglages
    // ════════════════════════════════════════════════════════════

    @Test
    void choixDesCartes() {
        assertEquals(CarteLeMur.STUDIO, CarteLeMur.lire("Le Plateau télé"));
        assertEquals(CarteLeMur.STUDIO, CarteLeMur.lire("studio"));
        assertEquals(CarteLeMur.DOCKS, CarteLeMur.lire("le Quai des Docks"));
        assertEquals(CarteLeMur.TEMPLE, CarteLeMur.lire("le temple"));
        assertNull(CarteLeMur.lire("lune"));
        assertEquals(CarteLeMur.DOCKS, CarteLeMur.choisir(CarteLeMur.TEMPLE, CarteLeMur.DOCKS, 1));
        assertEquals(CarteLeMur.TEMPLE, CarteLeMur.choisir(CarteLeMur.TEMPLE, null, 1));
        Set<CarteLeMur> vues = new HashSet<>();
        for (long g = 0; g < 60; g++) {
            vues.add(CarteLeMur.choisir(null, null, g));
        }
        assertEquals(Set.of(CarteLeMur.values()), vues);
        assertNull(CarteLeMur.depouiller(Map.of(), 1));
        assertEquals(CarteLeMur.DOCKS, CarteLeMur.depouiller(Map.of("a", CarteLeMur.DOCKS, "b", CarteLeMur.DOCKS,
                "c", CarteLeMur.TEMPLE), 1));
        for (CarteLeMur c : CarteLeMur.values()) {
            for (Sens s : Sens.values()) {
                assertTrue(c.porte(s).startsWith("par "), c + " " + s);
            }
            assertNotNull(c.mur(1));
            assertNotNull(c.mur(99));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Qui gagne une manche (les chutes)
    // ════════════════════════════════════════════════════════════

    private static final java.util.UUID A = new java.util.UUID(0, 1);
    private static final java.util.UUID B = new java.util.UUID(0, 2);
    private static final java.util.UUID C = new java.util.UUID(0, 3);

    @Test
    void ceuxPoussesParLeMemeDernierMurGagnentEnsemble() {
        // A tombe à la vague 3 ; B et C sont poussés par le mur 7, à quelques ticks d'écart : B et C gagnent
        List<Chutes.Chute> l = List.of(new Chutes.Chute(A, false, 100, 3, 3), new Chutes.Chute(B, false, 400, 7, 6),
                new Chutes.Chute(C, false, 404, 7, 6));
        assertEquals(List.of(B, C), Chutes.gagnants(l));
        assertEquals(List.of(A, B, C), Chutes.ordre(l).stream().map(Chutes.Chute::id).toList());
        // le premier tombé du mur n'est pas déclaré perdant parce que l'autre est tombé un tick plus tard
        assertTrue(Chutes.gagnants(l).contains(B));
    }

    @Test
    void ceuxEncoreDeboutGagnent() {
        List<Chutes.Chute> l = List.of(new Chutes.Chute(A, false, 100, 3, 3), new Chutes.Chute(B, true, -1, 0, 0),
                new Chutes.Chute(C, false, 404, 7, 6));
        assertEquals(List.of(B), Chutes.gagnants(l));
        assertEquals(List.of(A, C), Chutes.ordre(l).stream().map(Chutes.Chute::id).toList());
    }

    @Test
    void sansMurSeulsCeuxTombesAuMemeTickGagnent() {
        // poussés par un joueur (mur 0) : seulement le même tick
        List<Chutes.Chute> l = List.of(new Chutes.Chute(A, false, 300, 0, 5), new Chutes.Chute(B, false, 301, 0, 5),
                new Chutes.Chute(C, false, 301, 0, 5));
        assertEquals(List.of(B, C), Chutes.gagnants(l));
        assertEquals(List.of(), Chutes.gagnants(List.of()));
        // poussé par un joueur après le mur : le mur d'avant ne compte plus
        List<Chutes.Chute> m = List.of(new Chutes.Chute(A, false, 300, 4, 5), new Chutes.Chute(B, false, 320, 0, 5));
        assertEquals(List.of(B), Chutes.gagnants(m));
    }

    // ════════════════════════════════════════════════════════════
    //  La lisibilité des murs
    // ════════════════════════════════════════════════════════════

    @Test
    void leTourDesTrousEstALaCouleurDeLeurPosture() {
        for (Forme f : Forme.CATALOGUE) {
            Paroi p = Paroi.seule(17, f);
            int tours = 0;
            for (int c = 0; c < p.largeur(); c++) {
                for (int r = 0; r < Forme.RANGS; r++) {
                    Posture po = p.lisere(c, r);
                    if (po == null) {
                        continue;
                    }
                    tours++;
                    assertEquals(Cellule.PLEIN, p.cellule(c, r), f.id());
                    assertFalse(p.cadre(c, r), f.id() + " : jamais sur le cadre");
                    assertTrue(f.postures().contains(po), f.id() + " : " + po);
                }
            }
            assertTrue(tours >= 3, f.id() + " : " + tours + " cases de tour");
            // une case du mur loin de tout trou n'a pas de tour (la colonne 1, loin du trou au milieu)
            assertNull(p.lisere(1, 0), f.id());
        }
        // les places à sauter ont un tour bleu, celles où l'on s'accroupit un tour jaune
        Paroi haie = Paroi.seule(17, Forme.HAIE);
        Set<Posture> vues = new HashSet<>();
        for (int c = 0; c < haie.largeur(); c++) {
            for (int r = 0; r < Forme.RANGS; r++) {
                if (haie.lisere(c, r) != null) {
                    vues.add(haie.lisere(c, r));
                }
            }
        }
        assertTrue(vues.contains(Posture.SAUT), vues.toString());
    }

    @Test
    void leNomDesFormesEstEcritEnHautDuMur() {
        assertEquals("LE CŒUR", Paroi.seule(17, Forme.COEUR).enseigne());
        assertEquals("L'ÉTOILE", Paroi.seule(17, Forme.ETOILE).enseigne());
        for (long g = 0; g < 50; g++) {
            Paroi p = Paroi.tirer(new SplittableRandom(g), 19, 4, 9);
            String e = p.enseigne();
            assertFalse(e.isBlank());
            for (Paroi.Trou t : p.trous()) {
                assertTrue(e.contains(t.forme().nom().toUpperCase(java.util.Locale.FRENCH)), e);
            }
            // sans doublon
            List<String> noms = List.of(e.split(" · "));
            assertEquals(new HashSet<>(noms).size(), noms.size(), e);
        }
    }

    @Test
    void lesMursNOntJamaisLesCouleursDeLApercu() {
        for (CarteLeMur c : CarteLeMur.values()) {
            for (int v = 1; v <= 12; v++) {
                for (String bloc : List.of(c.mur(v), c.motif(v), c.bord())) {
                    String couleur = bloc.replace("minecraft:", "");
                    for (String interdite : CarteLeMur.COULEURS_INTERDITES) {
                        assertFalse(couleur.startsWith(interdite + "_"), c + " : " + bloc);
                    }
                }
                assertFalse(c.mur(v).equals(c.motif(v)), c + " : un motif qu'on voit");
            }
        }
        // les couleurs de l'aperçu et des demi-cases sont bien celles qu'on interdit aux murs
        for (Posture p : Posture.values()) {
            assertTrue(CarteLeMur.COULEURS_INTERDITES.stream().anyMatch(i -> p.sol().startsWith(i + "_")), p.sol());
        }
    }

    @Test
    void reglagesParDefaut() {
        ReglagesLeMur r = ReglagesLeMur.defaut();
        assertTrue(r.voteOuvert());
        assertTrue(r.dureeMaxSec() > 300);
        // l'entraînement : chaque forme jusqu'à trois fois, à sa vitesse, tient dans le temps
        assertTrue(r.dureeMaxSec() >= Forme.CATALOGUE.size() * ReglagesLeMur.ESSAIS_ENTRAINEMENT * 12);
        assertEquals(2, r.joueursMin());
        assertEquals(15, r.joueursMax());
    }

    /** Le super saut (bonus) d'une colonne pleine : combien de ticks de départ passent par-dessus le mur ? */
    private static int departsQuiPassent(Paroi p, double u, double v, double elan) {
        int bons = 0;
        for (int depart = 0; depart < 120; depart++) {
            double pieds = 0;
            double vy = 0;
            boolean enLAir = false;
            boolean touche = false;
            for (int t = 0; t < 300 && !touche; t++) {
                double ecart = 6.0 - v * t / 20.0;
                if (t == depart) {
                    vy = elan;
                    enLAir = true;
                }
                if (enLAir) {
                    pieds += vy;
                    vy = (vy - 0.08) * 0.98;
                    if (pieds <= 0) {
                        pieds = 0;
                        enLAir = false;
                    }
                }
                touche = Collision.touche(p, u, pieds, DEBOUT, ecart, enLAir && pieds > 0.05);
                if (ecart < -1.0) {
                    break;
                }
            }
            if (!touche) {
                bons++;
            }
        }
        return bons;
    }

    @Test
    void leSuperSautPasseParDessusUnMurPleinAvecUnPeuDeMarge() {
        Paroi p = Paroi.seule(17, Forme.COEUR);
        double u = 2.5;
        for (int r = 0; r < Forme.RANGS; r++) {
            assertEquals(Cellule.PLEIN, p.cellule(2, r), "colonne pleine");
        }
        for (double v : new double[] {2.8, 4.0, 6.0}) {
            int bons = departsQuiPassent(p, u, v, PartieLeMur.SUPER_SAUT);
            assertTrue(bons >= 6, v + " blocs/s : " + bons + " ticks de départ seulement");
            assertEquals(0, departsQuiPassent(p, u, v, 0.42), v + " blocs/s : un saut normal ne passe jamais");
        }
    }
}
