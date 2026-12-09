package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les réparations de la contre-vérification sceptique du Mur (2.16.0) : chaque test échoue avec le code d'avant.
 */
class LeMurSceptiqueTest {

    /** « L'étoile : passée » (avant : « passé », seul « la … » était compté féminin). */
    @Test
    void lesFormesFemininesSontAccordees() {
        assertTrue(Forme.ETOILE.feminin(), "l'étoile");
        assertTrue(Forme.PORTE.feminin(), "la porte");
        assertFalse(Forme.ECLAIR.feminin(), "l'éclair");
        assertFalse(Forme.COEUR.feminin(), "le cœur");
        for (Forme f : Forme.CATALOGUE) {
            if (f.nom().startsWith("l'")) {
                // chaque nom élidé est rangé à la main : il faut le revoir quand on ajoute une forme
                assertTrue(f.id().equals("etoile") || f.id().equals("eclair"), "genre inconnu : " + f.nom());
            }
        }
    }

    /** Un mur à sauter ne va jamais plus vite que VITESSE_SAUT, même avec des murs réglés plus rapides. */
    @Test
    void unMurASauterResteLentAvecDesMursRapides() {
        ReglagesLeMur d = ReglagesLeMur.defaut();
        for (double pourcent : new double[]{0.5, 1.0, 1.5, 2.0}) {
            ReglagesLeMur r = new ReglagesLeMur(true, 2, 15, 1, 20, d.vitesseDepart() * pourcent,
                    d.vitesseEnPlus(), d.vitesseMax() * pourcent, 6, true, 1, true, true, null, true);
            for (int v = 1; v <= 60; v++) {
                assertTrue(Vagues.vitesse(r, v, true) <= ReglagesLeMur.VITESSE_SAUT + 1e-9,
                        "vitesse " + pourcent + ", vague " + v + " : " + Vagues.vitesse(r, v, true));
            }
        }
    }

    /**
     * La durée maximale ne coupe jamais une partie avant la fin, même avec les murs les plus lents permis (avant : 20 s par
     * vague comptées, une vague à 1,25 bloc/s en dure près de 35).
     */
    @Test
    void laDureeMaxTientAvecDesMursLents() {
        ReglagesLeMur d = ReglagesLeMur.defaut();
        for (int vagues : new int[]{3, 20, 60}) {
            for (int manches : new int[]{1, 5}) {
                ReglagesLeMur r = new ReglagesLeMur(true, 2, 16, manches, vagues, d.vitesseDepart() * 0.5, 0,
                        d.vitesseMax() * 0.5, 6, true, 1, true, true, null, true);
                double besoin = 0;
                int h = Plateau.demiCote(ReglagesLeMur.JOUEURS_MAX);
                for (int v = 1; v <= vagues; v++) {
                    double vit = Vagues.vitesse(r, v, true) * PartieLeMur.SABLIER;
                    double chemin = Plateau.APPROCHE + 2 * h + 1 + Plateau.APRES + Vagues.ecartDouble(vit);
                    // le mur attend dans sa porte, puis la pause avant le suivant
                    besoin += chemin / vit + (PartieLeMur.APPARITION + PartieLeMur.PAUSE) / 20.0;
                }
                besoin = manches * (besoin + (PartieLeMur.ENTRACTE_MS + PartieLeMur.DEPART_MS) / 1000.0
                        + PartieLeMur.PREMIER_MUR / 20.0);
                assertTrue(r.dureeMaxSec() >= besoin, vagues + " vagues, " + manches + " manches : " + r.dureeMaxSec()
                        + " s < " + besoin + " s");
            }
        }
        // l'entraînement aussi
        ReglagesLeMur r = ReglagesLeMur.defaut();
        double forme = (Plateau.APPROCHE + 2 * Plateau.demiCote(1) + 1 + Plateau.APRES)
                / ReglagesLeMur.VITESSE_ENTRAINEMENT + 3;
        assertTrue(r.dureeMaxSec() >= Forme.CATALOGUE.size() * ReglagesLeMur.ESSAIS_ENTRAINEMENT * forme);
    }

    /** Plus de mur lancé quand la manche va être jugée (avant : « à la vague N+1 » pour une manche jouée à la vague N). */
    @Test
    void pasDeVagueEnPlusQuandLaMancheSeJuge() {
        assertFalse(Vagues.lancerLaSuivante(1, false));
        assertFalse(Vagues.lancerLaSuivante(0, false));
        assertTrue(Vagues.lancerLaSuivante(2, false));
        assertTrue(Vagues.lancerLaSuivante(1, true), "l'entraînement continue");
    }

    /** Le mur glisse chez les joueurs par morceaux d'au plus 20 ticks, et le dernier finit pile à l'arrivée. */
    @Test
    void lAnimationParMorceaux() {
        assertEquals(PartieLeMur.SEGMENT, Vagues.segment(40, 0.125, PartieLeMur.SEGMENT));
        assertEquals(8, Vagues.segment(1.0, 0.125, PartieLeMur.SEGMENT));
        assertEquals(1, Vagues.segment(0.01, 0.3, PartieLeMur.SEGMENT));
        assertEquals(20, Vagues.segment(2.5, 0.125, PartieLeMur.SEGMENT), "2,5 blocs à 0,125 : 20 ticks tout juste");
        // le chemin entier, morceau par morceau, comme le fait la partie : le mur vu n'a jamais d'avance sur le vrai
        for (double v : new double[]{0.125, 0.15, 0.2, 0.35, 0.075}) {
            double reste = 37.0;
            double vu = 0;
            double vrai = 0;
            long tick = 0;
            while (reste > 1e-6) {
                int duree = Vagues.segment(reste, v, PartieLeMur.SEGMENT);
                double cible = vu + Math.min(reste, v * duree);
                for (int t = 0; t < duree && reste > 1e-6; t++) {
                    vrai = Math.min(37.0, vrai + v);
                    reste = 37.0 - vrai;
                    tick++;
                }
                vu = cible;
                assertEquals(vrai, vu, 1e-6, "à " + v + " blocs/tick, tick " + tick);
                assertTrue(tick < 10_000);
            }
        }
    }

    /** Hors de la zone dégagée, c'est le décor : un joueur qui y tient debout est éliminé. */
    @Test
    void laZoneAutourDuPlateau() {
        int h = 5;
        assertFalse(Plateau.horsDeLaZone(h, 0.5, 0.5));
        assertFalse(Plateau.horsDeLaZone(h, h + 0.99, -h));
        assertFalse(Plateau.horsDeLaZone(h, h + 1 + Plateau.DEGAGE - 0.01, 0.5), "en l'air, dans la zone dégagée");
        assertTrue(Plateau.horsDeLaZone(h, h + 1 + Plateau.DEGAGE, 0.5));
        assertTrue(Plateau.horsDeLaZone(h, 0.5, -h - Plateau.DEGAGE - 0.01));
        assertTrue(Plateau.horsDeLaZone(h, -h - Plateau.DEGAGE - 1, -h - Plateau.DEGAGE - 1));
    }

    /**
     * Partout où l'on peut tenir debout sans être tombé (un bloc dont le dessus est au-dessus de la hauteur de chute, de
     * l'air au-dessus), hors du plateau : c'est hors de la zone, donc éliminé (avant : on pouvait finir la partie sur une
     * lampe du Plateau télé, à l'abri de tous les murs).
     */
    @Test
    void aucunePlaceSureHorsDuPlateau() {
        int places = 0;
        for (CarteLeMur c : CarteLeMur.values()) {
            for (int j : new int[]{1, 4, 8, 15}) {
                Arene a = c.dessiner(j, 3L * j + c.ordinal());
                Maquette m = a.maquette();
                int h = a.h();
                int r = h + 24;
                for (int x = -r; x <= r; x++) {
                    for (int z = -r; z <= r; z++) {
                        if (Math.max(Math.abs(x), Math.abs(z)) <= h) {
                            continue;
                        }
                        for (int y = (int) Math.floor(a.yChute()) - 1; y <= Plateau.SOL + 14; y++) {
                            if (m.vide(x, y, z) || "minecraft:light".equals(m.id(x, y, z))
                                    || !m.vide(x, y + 1, z) || !m.vide(x, y + 2, z)) {
                                continue;
                            }
                            places++;
                            assertTrue(Plateau.horsDeLaZone(h, x + 0.5, z + 0.5), a.carte().nom() + " (h=" + h
                                    + ") : place sûre dans la zone en " + x + "," + y + "," + z + " : " + m.etat(x, y, z));
                        }
                    }
                }
            }
        }
        assertTrue(places > 0, "il y a bien du décor où monter : le test sert à quelque chose");
    }
}
