package fr.leqg.loupgarou.coeur;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** L'aube (ordre officiel de résolution) et les chaînes de morts. */
class NuitEtMortsTest {

    private static Partie six() {
        return Partie.avec("Loup=loup-garou", "Voy=voyante", "Salva=salvateur", "Sorc=sorciere", "Chass=chasseur",
                "Vil=villageois");
    }

    @Test
    void griffeSimple() {
        Partie t = six();
        t.p.nuit().griffer(t.id("Vil"), t.id("Loup"));
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertEquals(List.of("Vil"), t.noms(r.morts()));
        assertFalse(t.vivant("Vil"));
        assertEquals(Cause.GRIFFE, t.h("Vil").causeMort());
        assertTrue(t.h("Vil").revele());
        assertFalse(r.sauve());
    }

    @Test
    void nuitCalmeSansGriffe() {
        Partie t = six();
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertTrue(r.calme());
        assertNull(r.victime());
    }

    @Test
    void salvateurProtege() {
        Partie t = six();
        t.p.nuit().griffer(t.id("Voy"), t.id("Loup"));
        t.p.nuit().proteger(t.id("Voy"));
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertTrue(r.calme());
        assertTrue(r.sauve());
        assertTrue(t.vivant("Voy"));
        assertEquals(t.id("Voy"), t.h("Salva").derniereProtection(), "retenu pour la nuit suivante");
        // la Sorcière n'a pas utilisé sa potion
        assertTrue(t.h("Sorc").potionVie());
    }

    @Test
    void salvateurNeProtegePasLaPetiteFillePriseSurLeFait() {
        Partie t = Partie.avec("Loup=loup-garou", "PF=petite-fille", "Salva=salvateur", "A=villageois", "B=villageois");
        t.p.nuit().griffer(t.id("A"), t.id("Loup"));
        t.p.nuit().prendrePetiteFille(t.id("PF"));
        t.p.nuit().proteger(t.id("PF"));
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertEquals(List.of("PF"), t.noms(r.morts()), "elle remplace la victime, et le Salvateur ne la protège pas");
        assertTrue(t.vivant("A"));
    }

    @Test
    void sorciereSauveEtConsommeSaPotion() {
        Partie t = six();
        t.p.nuit().griffer(t.id("Chass"), t.id("Loup"));
        t.p.nuit().soigner(true);
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertTrue(r.calme());
        assertTrue(r.sauve());
        assertFalse(t.h("Sorc").potionVie());
        assertTrue(t.h("Sorc").potionMort());
    }

    @Test
    void sorciereSePeutSauverElleMeme() {
        Partie t = six();
        t.p.nuit().griffer(t.id("Sorc"), t.id("Loup"));
        t.p.nuit().soigner(true);
        assertTrue(Aube.resoudre(t.p, 1).calme());
        assertTrue(t.vivant("Sorc"));
    }

    @Test
    void soinSansVictimeNeConsommeRien() {
        Partie t = six();
        t.p.nuit().soigner(true);
        Aube.resoudre(t.p, 1);
        assertTrue(t.h("Sorc").potionVie());
    }

    @Test
    void soinInutileSiLeSalvateurProtegeDeja() {
        Partie t = six();
        t.p.nuit().griffer(t.id("Vil"), t.id("Loup"));
        t.p.nuit().proteger(t.id("Vil"));
        t.p.nuit().soigner(true);
        assertTrue(Aube.resoudre(t.p, 1).calme());
        assertTrue(t.h("Sorc").potionVie(), "la protection passe avant : la potion n'est pas gâchée");
    }

    @Test
    void potionDeMort() {
        Partie t = six();
        t.p.nuit().griffer(t.id("Vil"), t.id("Loup"));
        t.p.nuit().empoisonner(t.id("Loup"));
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertEquals(List.of("Vil", "Loup"), t.noms(r.morts()));
        assertEquals(Cause.POISON, t.h("Loup").causeMort());
        assertFalse(t.h("Sorc").potionMort());
    }

    @Test
    void potionDeMortSurLaVictimeDejaGriffeeNeCompteQuUneFois() {
        Partie t = six();
        t.p.nuit().griffer(t.id("Vil"), t.id("Loup"));
        t.p.nuit().empoisonner(t.id("Vil"));
        assertEquals(List.of("Vil"), t.noms(Aube.resoudre(t.p, 1).morts()));
    }

    @Test
    void salvateurNeProtegePasDuPoison() {
        Partie t = six();
        t.p.nuit().proteger(t.id("Vil"));
        t.p.nuit().empoisonner(t.id("Vil"));
        assertEquals(List.of("Vil"), t.noms(Aube.resoudre(t.p, 1).morts()));
    }

    @Test
    void ancienSurvitALaPremiereGriffeSeulement() {
        Partie t = Partie.avec("Loup=loup-garou", "Anc=ancien", "A=villageois", "B=villageois", "C=villageois");
        t.p.nuit().griffer(t.id("Anc"), t.id("Loup"));
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertTrue(r.calme());
        assertTrue(r.ancienBlesse());
        assertEquals(1, t.h("Anc").vies());
        t.p.nouvelleNuit();
        t.p.nuit().griffer(t.id("Anc"), t.id("Loup"));
        assertEquals(List.of("Anc"), t.noms(Aube.resoudre(t.p, 2).morts()));
    }

    @Test
    void ancienSoigneParLaSorciereGardeSaVie() {
        Partie t = Partie.avec("Loup=loup-garou", "Anc=ancien", "Sorc=sorciere", "B=villageois", "C=villageois");
        t.p.nuit().griffer(t.id("Anc"), t.id("Loup"));
        t.p.nuit().soigner(true);
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertTrue(r.calme());
        assertFalse(r.ancienBlesse());
        assertEquals(2, t.h("Anc").vies());
    }

    @Test
    void ancienTueParLeVillageLesVillageoisPerdentLeursPouvoirs() {
        Partie t = Partie.avec("Loup=loup-garou", "Anc=ancien", "Chass=chasseur", "Sorc=sorciere", "C=villageois");
        Vote.eliminer(t.p, t.id("Anc"), 1);
        assertTrue(t.p.pouvoirsPerdus());
        assertFalse(t.p.aSonPouvoir(t.id("Chass")));
        assertTrue(t.p.aSonPouvoir(t.id("Loup")), "les loups gardent le leur");
        // le Chasseur tué ensuite ne tire plus
        Morts.tuer(t.p, List.of(new Mort(t.id("Chass"), Cause.GRIFFE)), 2);
        assertTrue(t.p.attentes().isEmpty());
        // et la Sorcière ne soigne plus
        t.p.nuit().griffer(t.id("C"), t.id("Loup"));
        t.p.nuit().soigner(true);
        assertEquals(List.of("C"), t.noms(Aube.resoudre(t.p, 2).morts()));
    }

    @Test
    void ancienDevoreNeFaitPerdreAucunPouvoir() {
        Partie t = Partie.avec("Loup=loup-garou", "Anc=ancien", "A=villageois", "B=villageois", "C=villageois");
        t.h("Anc").vies(1);
        Morts.tuer(t.p, List.of(new Mort(t.id("Anc"), Cause.GRIFFE)), 2);
        assertFalse(t.p.pouvoirsPerdus());
    }

    @Test
    void amoureuxMeurtDeChagrin() {
        Partie t = six();
        t.p.lierAmoureux(t.id("Voy"), t.id("Vil"));
        t.p.nuit().griffer(t.id("Voy"), t.id("Loup"));
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertEquals(List.of("Voy", "Vil"), t.noms(r.morts()));
        assertEquals(Cause.CHAGRIN, t.h("Vil").causeMort());
    }

    @Test
    void chasseurTireEtLaChaineContinue() {
        Partie t = six();
        t.p.lierAmoureux(t.id("Loup"), t.id("Voy"));
        t.p.nuit().griffer(t.id("Chass"), t.id("Loup"));
        Aube.Resultat r = Aube.resoudre(t.p, 1);
        assertEquals(List.of("Chass"), t.noms(r.morts()));
        assertEquals(1, t.p.attentes().size());
        Attente a = t.p.attentes().getFirst();
        assertEquals(Attente.Type.CHASSEUR, a.type());
        assertEquals(t.id("Chass"), a.qui());
        assertFalse(a.choix().contains(t.id("Chass")), "il ne peut pas se viser");
        assertTrue(a.choix().contains(t.id("Loup")));
        assertNull(Victoire.verifier(t.p), "pas de victoire tant que le Chasseur n'a pas tiré");
        List<Mort> tir = Morts.decider(t.p, a, t.id("Loup"), new Random(1), 2);
        assertEquals(List.of("Loup", "Voy"), t.noms(tir), "le loup abattu, puis son amoureuse de chagrin");
        assertEquals(Cause.TIR_CHASSEUR, t.h("Loup").causeMort());
        assertTrue(t.p.attentes().isEmpty());
        assertEquals(PartieLG.Vainqueur.VILLAGE, Victoire.verifier(t.p));
    }

    @Test
    void chasseurSansReponseNeTirePas() {
        Partie t = six();
        Morts.tuer(t.p, List.of(new Mort(t.id("Chass"), Cause.VOTE)), 1);
        Attente a = t.p.attentes().getFirst();
        Morts.expirer(t.p, a, new Random(1));
        assertTrue(t.p.attentes().isEmpty());
        assertEquals(5, t.p.vivants().size(), "personne d'autre n'est mort");
    }

    @Test
    void chasseurNePeutPasViserUnMort() {
        Partie t = six();
        Morts.tuer(t.p, List.of(new Mort(t.id("Chass"), Cause.VOTE)), 1);
        Attente a = t.p.attentes().getFirst();
        Morts.tuer(t.p, List.of(new Mort(t.id("Vil"), Cause.GRIFFE)), 1);
        assertTrue(Morts.decider(t.p, a, t.id("Vil"), new Random(1), 1).isEmpty());
        assertTrue(Morts.decider(t.p, a, t.id("Voy"), new Random(1), 1).isEmpty(), "décision déjà prise");
    }

    @Test
    void successeurDuMaire() {
        Partie t = six();
        t.p.maire(t.id("Voy"));
        Morts.tuer(t.p, List.of(new Mort(t.id("Voy"), Cause.GRIFFE)), 1);
        assertNull(t.p.maire());
        Attente a = t.p.attentes().getFirst();
        assertEquals(Attente.Type.SUCCESSEUR, a.type());
        Morts.decider(t.p, a, t.id("Sorc"), new Random(1), 1);
        assertEquals(t.id("Sorc"), t.p.maire());
    }

    @Test
    void successeurTireAuSortSansReponse() {
        Partie t = six();
        t.p.maire(t.id("Voy"));
        Morts.tuer(t.p, List.of(new Mort(t.id("Voy"), Cause.GRIFFE)), 1);
        Morts.expirer(t.p, t.p.attentes().getFirst(), new Random(7));
        assertTrue(t.p.vivant(t.p.maire()));
    }

    @Test
    void chasseurMaireDeuxDecisionsDansLOrdre() {
        Partie t = six();
        t.p.maire(t.id("Chass"));
        Morts.tuer(t.p, List.of(new Mort(t.id("Chass"), Cause.VOTE)), 1);
        assertEquals(List.of(Attente.Type.CHASSEUR, Attente.Type.SUCCESSEUR),
                t.p.attentes().stream().map(Attente::type).toList());
    }

    @Test
    void abandonNeDeclencheRien() {
        Partie t = six();
        t.p.lierAmoureux(t.id("Chass"), t.id("Vil"));
        List<Mort> m = Morts.tuer(t.p, List.of(new Mort(t.id("Chass"), Cause.ABANDON)), 1);
        assertEquals(List.of("Chass"), t.noms(m));
        assertTrue(t.vivant("Vil"));
        assertTrue(t.p.attentes().isEmpty());
    }

    @Test
    void boucChoisitLesVotantsDuLendemain() {
        Partie t = Partie.avec("Loup=loup-garou", "Bouc=bouc", "A=villageois", "B=villageois", "C=villageois");
        Morts.tuer(t.p, List.of(new Mort(t.id("Bouc"), Cause.GRIFFE)), 1);
        Attente a = t.p.attentes().getFirst();
        assertEquals(Attente.Type.BOUC, a.type());
        Morts.deciderBouc(t.p, a, Set.of(t.id("A"), t.id("Bouc")));
        assertEquals(Set.of(t.id("A")), t.p.votantsAutorises(), "un mort ne vote pas");
    }

    @Test
    void mortDejaMorteIgnoree() {
        Partie t = six();
        Morts.tuer(t.p, List.of(new Mort(t.id("Vil"), Cause.GRIFFE)), 1);
        assertTrue(Morts.tuer(t.p, List.of(new Mort(t.id("Vil"), Cause.POISON)), 2).isEmpty());
        assertEquals(Cause.GRIFFE, t.h("Vil").causeMort());
        assertEquals(1, t.h("Vil").mortJour());
    }
}
