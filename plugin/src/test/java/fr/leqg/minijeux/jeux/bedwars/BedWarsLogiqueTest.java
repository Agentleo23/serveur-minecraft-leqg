package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.jeu.Classement;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure du BedWars : boutique, générateurs, équipes, améliorations, vies, terrain. */
class BedWarsLogiqueTest {

    // ── la boutique ──

    @Test
    void laBoutiqueAUnArticleParRayonEtDesPrixPositifs() {
        Set<String> ids = new HashSet<>();
        for (Boutique.Article a : Boutique.articles()) {
            assertTrue(ids.add(a.id()), "identifiant en double : " + a.id());
            assertTrue(a.prix() > 0, a.id());
            assertTrue(a.quantite() >= 1 && a.quantite() <= 64, a.id());
            assertFalse(a.description().isEmpty(), a.id());
        }
        for (Boutique.Rayon r : Boutique.Rayon.values()) {
            assertFalse(Boutique.rayon(r).isEmpty(), "rayon vide : " + r);
        }
        // les prix classiques
        assertEquals("4 fer", Boutique.article("laine").prixTexte());
        assertEquals(16, Boutique.article("laine").quantite());
        assertEquals("4 émeraudes", Boutique.article("obsidienne").prixTexte());
        assertEquals("1 émeraude", Boutique.article("oeuf_pont").prixTexte());
        assertEquals("24 fer", Boutique.article("armure_mailles").prixTexte());
        assertEquals("12 or", Boutique.article("armure_fer").prixTexte());
        assertEquals("6 émeraudes", Boutique.article("armure_diamant").prixTexte());
        assertEquals(Ressource.OR, Boutique.article("tnt").ressource());
        assertNull(Boutique.article("inconnu"));
    }

    @Test
    void verdictsDAchat() {
        Boutique.Possessions rien = Boutique.Possessions.rien();
        Boutique.Article laine = Boutique.article("laine");
        assertEquals(Boutique.Verdict.OK, Boutique.verdict(laine, rien, 4));
        assertEquals(Boutique.Verdict.PAS_ASSEZ, Boutique.verdict(laine, rien, 3));
        // l'armure ne se rachète pas au même niveau ni plus bas
        Boutique.Article fer = Boutique.article("armure_fer");
        Boutique.Article mailles = Boutique.article("armure_mailles");
        Boutique.Possessions avecFer = Boutique.apres(fer, rien);
        assertEquals(2, avecFer.armure());
        assertEquals(Boutique.Verdict.DEJA, Boutique.verdict(fer, avecFer, 99));
        assertEquals(Boutique.Verdict.DEJA, Boutique.verdict(mailles, avecFer, 99));
        assertEquals(Boutique.Verdict.OK, Boutique.verdict(Boutique.article("armure_diamant"), avecFer, 6));
        assertEquals(2, Boutique.apres(mailles, avecFer).armure(), "jamais plus bas");
        // épées
        Boutique.Possessions epeeFer = Boutique.apres(Boutique.article("epee_fer"), rien);
        assertEquals(Boutique.Verdict.DEJA, Boutique.verdict(Boutique.article("epee_pierre"), epeeFer, 99));
        // cisailles : une fois
        Boutique.Possessions cis = Boutique.apres(Boutique.article("cisailles"), rien);
        assertTrue(cis.cisailles());
        assertEquals(Boutique.Verdict.DEJA, Boutique.verdict(Boutique.article("cisailles"), cis, 99));
    }

    @Test
    void lesOutilsSAchetentNiveauParNiveau() {
        assertEquals(4, Boutique.niveauMax(Boutique.Sorte.PIOCHE));
        assertEquals(4, Boutique.niveauMax(Boutique.Sorte.HACHE));
        Boutique.Possessions p = Boutique.Possessions.rien();
        for (int n = 1; n <= 4; n++) {
            Boutique.Article a = Boutique.suivant(Boutique.Sorte.PIOCHE, p.pioche());
            assertNotNull(a);
            assertEquals(n, a.niveau());
            assertEquals(Boutique.Verdict.OK, Boutique.verdict(a, p, 99));
            p = Boutique.apres(a, p);
        }
        assertNull(Boutique.suivant(Boutique.Sorte.PIOCHE, 4), "déjà au plus haut");
        assertEquals(Boutique.Verdict.MAX, Boutique.verdict(Boutique.article("pioche_4"), p, 99));
        // on ne saute pas un niveau
        assertEquals(Boutique.Verdict.DEJA, Boutique.verdict(Boutique.article("hache_3"), Boutique.Possessions.rien(), 99));
    }

    @Test
    void cequOnGardeEnReapparaissant() {
        Boutique.Possessions p = new Boutique.Possessions(3, 2, 4, 1, true);
        Boutique.Possessions apres = Boutique.apresLaMort(p);
        assertEquals(3, apres.armure(), "l'armure reste");
        assertEquals(0, apres.epee(), "l'épée redevient en bois");
        assertEquals(3, apres.pioche(), "la pioche perd un niveau");
        assertEquals(1, apres.hache(), "jamais moins que le premier niveau");
        assertTrue(apres.cisailles());
        assertEquals(new Boutique.Possessions(0, 0, 0, 0, false), Boutique.apresLaMort(Boutique.Possessions.rien()));
    }

    @Test
    void ressourcesEnFrancais() {
        assertEquals("1 fer", Ressource.FER.texte(1));
        assertEquals("16 fer", Ressource.FER.texte(16));
        assertEquals("1 diamant", Ressource.DIAMANT.texte(1));
        assertEquals("2 diamants", Ressource.DIAMANT.texte(2));
        assertEquals("3 or", Ressource.OR.texte(3));
        assertEquals("Émeraudes", Ressource.EMERAUDE.titre());
        assertEquals(Ressource.EMERAUDE, Ressource.de(org.bukkit.Material.EMERALD));
        assertNull(Ressource.de(org.bukkit.Material.STONE));
    }

    // ── les générateurs ──

    @Test
    void rythmeDesGenerateurs() {
        assertEquals(1500, Generateurs.base(Ressource.FER, 0));
        assertEquals(1000, Generateurs.base(Ressource.FER, 1));
        assertEquals(750, Generateurs.base(Ressource.FER, 2));
        assertEquals(750, Generateurs.base(Ressource.FER, 3));
        assertEquals(500, Generateurs.base(Ressource.FER, 4));
        assertEquals(6000, Generateurs.base(Ressource.OR, 0));
        assertEquals(2000, Generateurs.base(Ressource.OR, 4));
        assertEquals(1, Generateurs.niveau(Ressource.DIAMANT, 0));
        assertEquals(2, Generateurs.niveau(Ressource.DIAMANT, 6 * 60_000));
        assertEquals(3, Generateurs.niveau(Ressource.DIAMANT, 12 * 60_000));
        assertEquals(1, Generateurs.niveau(Ressource.EMERAUDE, 8 * 60_000));
        assertEquals(2, Generateurs.niveau(Ressource.EMERAUDE, 9 * 60_000));
        assertEquals(30_000, Generateurs.ile(Ressource.DIAMANT, 1));
        assertEquals(15_000, Generateurs.ile(Ressource.DIAMANT, 3));
        assertEquals(60_000, Generateurs.ile(Ressource.EMERAUDE, 1));
        assertEquals(30_000, Generateurs.ile(Ressource.EMERAUDE, 9), "au plus le niveau III");
        assertTrue(Generateurs.plafond(Ressource.FER) > Generateurs.plafond(Ressource.EMERAUDE));
    }

    @Test
    void calendrierDeLaPartie() {
        List<Generateurs.Etape> c = Generateurs.calendrier(20);
        assertEquals(List.of("Diamants II", "Émeraudes II", "Diamants III", "Émeraudes III", "Lits détruits"),
                c.stream().map(Generateurs.Etape::nom).toList());
        assertEquals("Diamants II", Generateurs.prochaine(c, 0).nom());
        assertEquals("Lits détruits", Generateurs.prochaine(c, 16 * 60_000).nom());
        assertNull(Generateurs.prochaine(c, 21 * 60_000));
        // lits détruits plus tôt : les étapes d'après disparaissent
        assertEquals(List.of("Diamants II", "Émeraudes II", "Lits détruits"),
                Generateurs.calendrier(10).stream().map(Generateurs.Etape::nom).toList());
        assertEquals(4, Generateurs.calendrier(0).size(), "0 = jamais de lits détruits");
    }

    @Test
    void minuterieDUnGenerateur() {
        Generateurs.Minuterie m = new Generateurs.Minuterie(0, 1000);
        assertEquals(0, m.tick(999));
        assertEquals(1, m.tick(1000));
        assertEquals(0, m.tick(1500));
        assertEquals(1, m.tick(2000));
        assertEquals(3, m.tick(10_000), "au plus 3 d'un coup après un gros retard");
        assertEquals(0, m.tick(10_500), "puis on repart de maintenant");
        assertEquals(1, m.secondes(10_500));
        // plus vite : le prochain n'arrive pas plus tard
        Generateurs.Minuterie n = new Generateurs.Minuterie(0, 6000);
        n.changer(1000, 2000);
        assertEquals(2000, n.intervalle());
        assertEquals(1, n.tick(3000));
    }

    // ── les équipes ──

    @Test
    void repartitionDesJoueurs() {
        assertEquals(1, Repartition.nombreEquipes(1, 1), "seul : entraînement");
        assertEquals(2, Repartition.nombreEquipes(2, 1));
        assertEquals(6, Repartition.nombreEquipes(6, 1));
        assertEquals(8, Repartition.nombreEquipes(8, 1), "huit sur la grande carte");
        assertEquals(5, Repartition.nombreEquipes(9, 1), "plus de joueurs que de bases : des équipes de deux");
        assertEquals(4, Repartition.nombreEquipes(7, 1, 6), "7 joueurs sur le QG (6 bases) : par deux");
        assertEquals(8, Repartition.nombreEquipes(16, 1, 8), "16 joueurs : 8 équipes de deux");
        assertEquals(5, Repartition.nombreEquipes(10, 1, 8), "10 joueurs : 5 équipes de deux");
        assertEquals(4, Repartition.nombreEquipes(16, 1, 4), "16 joueurs au camping : 4 équipes de quatre");
        assertEquals(6, Repartition.nombreEquipes(6, 1, 6));
        assertEquals(2, Repartition.nombreEquipes(2, 2), "deux joueurs par deux : quand même deux équipes");
        assertEquals(2, Repartition.nombreEquipes(4, 2));
        assertEquals(3, Repartition.nombreEquipes(5, 2));
        assertEquals(Equipe.ROUGE, Repartition.equipe(0, 2));
        assertEquals(Equipe.BLEUE, Repartition.equipe(1, 2));
        assertEquals(Equipe.ROUGE, Repartition.equipe(2, 2));
        assertEquals(Equipe.ORANGE, Repartition.equipe(5, 6));
        assertEquals(Equipe.BLANCHE, Repartition.equipe(7, 8));
        assertEquals("l'équipe Cyan", Equipe.CYAN.deLEquipe());
        assertEquals("<white>Blanche</white>", Equipe.BLANCHE.nomEnCouleur());
        assertEquals("l'équipe Bleue", Equipe.BLEUE.deLEquipe());
        assertEquals("<blue>Bleue</blue>", Equipe.BLEUE.nomEnCouleur());
        assertEquals(org.bukkit.Material.LIME_WOOL, Equipe.VERTE.laine());
        assertEquals(org.bukkit.Material.PURPLE_BED, Equipe.VIOLETTE.lit());
        ReglagesBedWars r = ReglagesBedWars.defaut();
        assertEquals(3, r.nombreEquipes(3));
        ReglagesBedWars impose = new ReglagesBedWars(true, 2, 6, 1, 4, 30, 20, 5, ReglagesBedWars.Ambiance.JOUR);
        assertEquals(4, impose.nombreEquipes(2), "bases imposées par l'admin");
    }

    // ── les améliorations ──

    @Test
    void ameliorationsDEquipe() {
        Ameliorations a = new Ameliorations();
        assertEquals(2, a.prix(Ameliorations.Sorte.PROTECTION));
        assertEquals(-1, a.acheter(Ameliorations.Sorte.PROTECTION, 1), "il manque des diamants");
        assertEquals(0, a.protection());
        assertEquals(1, a.acheter(Ameliorations.Sorte.PROTECTION, 2));
        assertEquals(4, a.prix(Ameliorations.Sorte.PROTECTION));
        assertEquals(2, a.acheter(Ameliorations.Sorte.PROTECTION, 50));
        assertEquals(3, a.acheter(Ameliorations.Sorte.PROTECTION, 50));
        assertEquals(4, a.acheter(Ameliorations.Sorte.PROTECTION, 50));
        assertEquals(0, a.acheter(Ameliorations.Sorte.PROTECTION, 50), "déjà au plus haut");
        assertEquals(-1, a.prix(Ameliorations.Sorte.PROTECTION));
        assertEquals(4, a.protection());
        assertEquals(1, a.acheter(Ameliorations.Sorte.TRANCHANT, 4));
        assertEquals(1, a.tranchant());
        assertFalse(a.soins());
        assertEquals(1, a.acheter(Ameliorations.Sorte.SOINS, 1));
        assertTrue(a.soins());
        assertEquals(1.0, Ameliorations.vitesseForge(0));
        assertEquals(3.0, Ameliorations.vitesseForge(4));
        assertFalse(Ameliorations.emeraudesALaBase(2));
        assertTrue(Ameliorations.emeraudesALaBase(3));
    }

    // ── les vies : réapparition, élimination finale, victoire ──

    @Test
    void reapparitionTantQueLeLitTientPuisEliminationFinale() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        Vies v = new Vies(List.of(Equipe.ROUGE, Equipe.BLEUE));
        v.inscrire(alice, Equipe.ROUGE);
        v.inscrire(bob, Equipe.BLEUE);
        assertFalse(v.jouee());
        Vies.Issue i = v.mourir(alice, bob, 1000, 5000);
        Vies.Reapparition rp = assertInstanceOf(Vies.Reapparition.class, i);
        assertEquals(6000, rp.a());
        assertEquals(Vies.Etat.EN_ATTENTE, v.etat(alice));
        assertInstanceOf(Vies.Rien.class, v.mourir(alice, bob, 1500, 5000), "déjà morte : rien");
        assertEquals(5, v.secondesAvantReapparition(alice, 1000));
        assertEquals(List.of(), v.aReapparaitre(5999));
        assertEquals(List.of(alice), v.aReapparaitre(6000));
        assertEquals(Vies.Etat.EN_JEU, v.etat(alice));
        assertEquals(1, v.tues(bob));
        // Bob casse le lit rouge, puis tue Alice : élimination finale
        assertTrue(v.detruireLit(Equipe.ROUGE, bob));
        assertFalse(v.detruireLit(Equipe.ROUGE, bob), "déjà détruit");
        assertEquals(1, v.litsCasses(bob));
        assertInstanceOf(Vies.Finale.class, v.mourir(alice, bob, 7000, 5000));
        assertEquals(Vies.Etat.ELIMINE, v.etat(alice));
        assertEquals(1, v.finales(bob));
        assertEquals(2, v.tues(bob));
        assertEquals(2, v.morts(alice));
        assertTrue(v.jouee());
        assertEquals(Equipe.BLEUE, v.gagnante());
    }

    @Test
    void uneEquipeVitTantQuUnDeSesJoueursReste() {
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        Vies v = new Vies(List.of(Equipe.ROUGE, Equipe.BLEUE, Equipe.VERTE));
        v.inscrire(a1, Equipe.ROUGE);
        v.inscrire(a2, Equipe.ROUGE);
        v.inscrire(b1, Equipe.BLEUE);
        // la Verte n'a personne : éliminée d'office
        assertEquals(List.of(Equipe.ROUGE, Equipe.BLEUE), v.equipesEnVie());
        v.detruireLit(Equipe.ROUGE, b1);
        v.mourir(a1, b1, 0, 5000);
        assertTrue(v.enVie(Equipe.ROUGE), "a2 est encore là");
        assertEquals(1, v.restants(Equipe.ROUGE));
        v.partir(a2); // abandon
        assertFalse(v.enVie(Equipe.ROUGE));
        assertEquals(Equipe.BLEUE, v.gagnante());
        // tout le monde parti : personne ne gagne
        v.partir(b1);
        assertTrue(v.jouee());
        assertNull(v.gagnante());
    }

    @Test
    void sansLitOnMeurtPourDeBonEtUneMortEnAttenteNeCompteQuUneFois() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Vies v = new Vies(List.of(Equipe.ROUGE, Equipe.BLEUE));
        v.inscrire(a, Equipe.ROUGE);
        v.inscrire(b, Equipe.BLEUE);
        assertEquals(List.of(Equipe.ROUGE, Equipe.BLEUE), v.detruireTousLesLits());
        assertEquals(List.of(), v.detruireTousLesLits(), "déjà fait");
        assertInstanceOf(Vies.Finale.class, v.mourir(b, null, 0, 5000));
        assertEquals(0, v.finales(a), "personne ne l'a tué (le vide)");
        assertEquals(Equipe.ROUGE, v.gagnante());
    }

    @Test
    void unEntrainementSeulNeSeGagneJamais() {
        UUID a = UUID.randomUUID();
        Vies v = new Vies(List.of(Equipe.ROUGE));
        v.inscrire(a, Equipe.ROUGE);
        assertFalse(v.jouee());
        assertNull(v.gagnante());
    }

    @Test
    void resultatDEquipe() {
        Classement.Resultat r = Classement.Resultat.equipe(List.of("Alice", "Bob"), false, "L'équipe Bleue gagne !");
        assertEquals("L'équipe Bleue gagne !", r.phrase());
        assertEquals(List.of("Alice", "Bob"), r.gagnants());
        assertNull(r.texte());
        assertEquals("Personne ne gagne cette fois.", Classement.Resultat.equipe(List.of(), false, "x").phrase());
        // un résultat sans équipe garde sa phrase habituelle
        assertEquals("Alice gagne !", new Classement.Resultat(List.of("Alice"), false).phrase());
    }

    // ── le terrain ──

    @Test
    void ceQuOnPeutPoserEtCasser() {
        Terrain t = new Terrain(52, 88, 0.5, 0.5, 68, List.of(new Terrain.Zone(10.5, 10.5, 2.6, 65, 68)));
        assertEquals(Terrain.Pose.OK, t.peutPoser(0, 65, 0));
        assertEquals(Terrain.Pose.TROP_HAUT, t.peutPoser(0, 89, 0));
        assertEquals(Terrain.Pose.TROP_BAS, t.peutPoser(0, 51, 0));
        assertEquals(Terrain.Pose.BORD, t.peutPoser(67, 65, 0));
        assertEquals(Terrain.Pose.OK, t.peutPoser(64, 65, 0));
        assertEquals(Terrain.Pose.PROTEGE, t.peutPoser(10, 65, 10));
        assertEquals(Terrain.Pose.PROTEGE, t.peutPoser(12, 66, 10));
        assertEquals(Terrain.Pose.OK, t.peutPoser(13, 66, 10));
        assertEquals(Terrain.Pose.OK, t.peutPoser(10, 69, 10), "au-dessus de la zone");
        assertFalse(t.posee(1, 65, -3));
        t.pose(1, 65, -3);
        t.pose(-1, 65, 3);
        assertTrue(t.posee(1, 65, -3));
        assertFalse(t.posee(-1, 65, -3));
        assertEquals(2, t.nombre());
        assertTrue(t.retire(1, 65, -3));
        assertFalse(t.retire(1, 65, -3), "un bloc de la carte ne se casse pas");
        // des positions négatives et lointaines ne se mélangent pas
        Set<Long> cles = new HashSet<>();
        for (int x = -70; x <= 70; x += 7) {
            for (int z = -70; z <= 70; z += 7) {
                for (int y = 30; y <= 110; y += 20) {
                    assertTrue(cles.add(Terrain.cle(x, y, z)));
                }
            }
        }
    }
}
