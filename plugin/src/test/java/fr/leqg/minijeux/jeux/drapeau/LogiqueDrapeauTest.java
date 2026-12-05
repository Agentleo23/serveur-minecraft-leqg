package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure de la Capture du drapeau : l'arbitre, les équipes, la symétrie, le chantier, les cartes. */
class LogiqueDrapeauTest {

    private static final UUID R1 = new UUID(0, 1);
    private static final UUID R2 = new UUID(0, 2);
    private static final UUID B1 = new UUID(0, 3);
    private static final UUID B2 = new UUID(0, 4);

    private static Arbitre arbitre(int objectif) {
        Arbitre a = new Arbitre(objectif, 25_000);
        a.inscrire(R1, Equipe.ROUGE);
        a.inscrire(R2, Equipe.ROUGE);
        a.inscrire(B1, Equipe.BLEUE);
        a.inscrire(B2, Equipe.BLEUE);
        return a;
    }

    // ════════════════════════════════════════════════════════════
    //  L'arbitre
    // ════════════════════════════════════════════════════════════

    @Test
    void volPuisCaptureDonneUnPoint() {
        Arbitre a = arbitre(3);
        assertNull(a.toucher(R1, Equipe.ROUGE, 0), "son propre drapeau à la base : rien");
        Arbitre.Fait f = a.toucher(R1, Equipe.BLEUE, 1000);
        assertEquals(Arbitre.Sorte.VOL, f.sorte());
        assertEquals(Arbitre.Lieu.PORTE, a.drapeau(Equipe.BLEUE).lieu());
        assertEquals(R1, a.drapeau(Equipe.BLEUE).porteur());
        assertNull(a.toucher(R2, Equipe.BLEUE, 1100), "déjà porté");
        assertNull(a.toucher(B1, Equipe.BLEUE, 1100), "porté : le défenseur ne peut pas le toucher");
        Arbitre.Fait c = a.auSocle(R1, 6000);
        assertEquals(Arbitre.Sorte.CAPTURE, c.sorte());
        assertEquals(1, a.score(Equipe.ROUGE));
        assertEquals(0, a.score(Equipe.BLEUE));
        assertEquals(Arbitre.Lieu.BASE, a.drapeau(Equipe.BLEUE).lieu());
        assertEquals(1, a.fiche(R1).captures());
        assertEquals(1, a.fiche(R1).vols());
        assertEquals(5000, a.fiche(R1).porte());
        assertNull(a.gagnante());
        assertEquals(Equipe.ROUGE, a.meneur());
    }

    @Test
    void pasDePointSiSonDrapeauNEstPasALaMaison() {
        Arbitre a = arbitre(3);
        a.toucher(R1, Equipe.BLEUE, 0);
        a.toucher(B1, Equipe.ROUGE, 0);
        Arbitre.Fait f = a.auSocle(R1, 10);
        assertEquals(Arbitre.Sorte.MAISON_VIDE, f.sorte());
        assertEquals(0, a.score(Equipe.ROUGE));
        assertEquals(Arbitre.Lieu.PORTE, a.drapeau(Equipe.BLEUE).lieu(), "il le garde");
        // le porteur bleu meurt, un rouge renvoie son drapeau à la maison : la capture passe
        assertEquals(Arbitre.Sorte.LACHE, a.lacher(B1, 5, 64, 5, 20).sorte());
        assertEquals(Arbitre.Lieu.SOL, a.drapeau(Equipe.ROUGE).lieu());
        assertEquals(Arbitre.Sorte.RETOUR, a.toucher(R2, Equipe.ROUGE, 30).sorte());
        assertEquals(1, a.fiche(R2).retours());
        assertEquals(Arbitre.Sorte.CAPTURE, a.auSocle(R1, 40).sorte());
        assertEquals(1, a.score(Equipe.ROUGE));
    }

    @Test
    void unAttaquantReprendLeDrapeauTombe() {
        Arbitre a = arbitre(3);
        a.toucher(R1, Equipe.BLEUE, 0);
        a.lacher(R1, 1.5, 64, -3.5, 1000);
        assertNull(a.porte(R1));
        assertEquals(Arbitre.Lieu.SOL, a.drapeau(Equipe.BLEUE).lieu());
        assertEquals(1.5, a.drapeau(Equipe.BLEUE).x());
        Arbitre.Fait f = a.toucher(R2, Equipe.BLEUE, 2000);
        assertEquals(Arbitre.Sorte.REPRISE, f.sorte());
        assertEquals(R2, a.drapeau(Equipe.BLEUE).porteur());
        assertEquals(0, a.fiche(R2).vols(), "une reprise n'est pas un vol");
        assertEquals(0L, a.drapeau(Equipe.BLEUE).voleDepuis(), "volé depuis le premier vol");
    }

    @Test
    void leDrapeauSeulAuSolRevientToutSeul() {
        Arbitre a = arbitre(3);
        a.toucher(R1, Equipe.BLEUE, 0);
        a.lacher(R1, 0, 64, 0, 10_000);
        assertTrue(a.tick(34_000).isEmpty());
        assertEquals(1000, a.avantRetour(Equipe.BLEUE, 34_000));
        List<Arbitre.Fait> f = a.tick(35_000);
        assertEquals(1, f.size());
        assertEquals(Arbitre.Sorte.RETOUR_AUTO, f.get(0).sorte());
        assertNull(f.get(0).joueur());
        assertEquals(Arbitre.Lieu.BASE, a.drapeau(Equipe.BLEUE).lieu());
        assertEquals(0, a.avantRetour(Equipe.BLEUE, 35_000));
        // tombé dans le vide : tout de suite
        a.toucher(R1, Equipe.BLEUE, 40_000);
        a.lacher(R1, 0, -70, 0, 41_000);
        assertEquals(Arbitre.Sorte.RETOUR_AUTO, a.rapatrier(Equipe.BLEUE).sorte());
        assertNull(a.rapatrier(Equipe.BLEUE));
    }

    @Test
    void lePorteurQuiPartRendLeDrapeau() {
        Arbitre a = arbitre(3);
        a.toucher(B1, Equipe.ROUGE, 0);
        Arbitre.Fait f = a.partir(B1, 100);
        assertEquals(Arbitre.Sorte.RETOUR_DEPART, f.sorte());
        assertEquals(Equipe.ROUGE, f.drapeau());
        assertEquals(Arbitre.Lieu.BASE, a.drapeau(Equipe.ROUGE).lieu());
        assertNull(a.equipe(B1));
        assertEquals(List.of(B2), a.membres(Equipe.BLEUE));
        assertTrue(a.fiches().containsKey(B1), "sa fiche reste pour le bilan");
        assertNull(a.partir(R1, 100), "ne portait rien");
        // un parti ne touche plus rien
        assertNull(a.toucher(B1, Equipe.ROUGE, 200));
        // changer d'équipe en portant le drapeau : il revient aussi
        a.toucher(R2, Equipe.BLEUE, 300);
        assertEquals(Arbitre.Sorte.RETOUR_DEPART, a.changer(R2, Equipe.BLEUE, 400).sorte());
        assertEquals(Equipe.BLEUE, a.equipe(R2));
        assertNull(a.toucher(R2, Equipe.BLEUE, 500), "son nouveau drapeau, à la base");
    }

    @Test
    void lObjectifFinitLaPartie() {
        Arbitre a = arbitre(2);
        for (int i = 0; i < 2; i++) {
            a.toucher(B1, Equipe.ROUGE, i * 10);
            a.auSocle(B1, i * 10 + 5);
        }
        assertEquals(Equipe.BLEUE, a.gagnante());
        assertNull(a.toucher(R1, Equipe.BLEUE, 100), "c'est fini");
        assertNull(a.auSocle(B1, 100));
        assertEquals(List.of(B1), a.meilleurs("captures"));
        assertTrue(a.meilleurs("retours").isEmpty());
    }

    @Test
    void finDuTempsMeneurOuMortSubite() {
        Arbitre a = arbitre(3);
        a.toucher(R1, Equipe.BLEUE, 0);
        a.auSocle(R1, 1);
        assertEquals(Equipe.ROUGE, a.finDuTemps());
        assertFalse(a.mortSubite());

        Arbitre b = arbitre(3);
        assertNull(b.finDuTemps(), "0 à 0 : mort subite");
        assertTrue(b.mortSubite());
        assertNull(b.gagnante());
        b.toucher(B2, Equipe.ROUGE, 0);
        assertEquals(Arbitre.Sorte.CAPTURE, b.auSocle(B2, 1).sorte());
        assertEquals(Equipe.BLEUE, b.gagnante(), "la première capture de la mort subite gagne");

        Arbitre c = arbitre(3);
        c.forfait(Equipe.ROUGE);
        assertEquals(Equipe.ROUGE, c.gagnante());
        c.forfait(Equipe.BLEUE);
        assertEquals(Equipe.ROUGE, c.gagnante(), "le premier forfait compte");
    }

    @Test
    void lesMortsEtLesEliminations() {
        Arbitre a = arbitre(3);
        a.mort(B1, R1);
        a.mort(B2, R1);
        a.mort(R2, R2); // tombé tout seul
        a.mort(R1, null);
        assertEquals(2, a.fiche(R1).eliminations());
        assertEquals(1, a.fiche(R1).morts());
        assertEquals(0, a.fiche(R2).eliminations());
        assertEquals(List.of(R1), a.meilleurs("eliminations"));
        assertEquals(1, Arbitre.valeur(a.fiche(B1), "morts"));
    }

    @Test
    void onNePorteQuUnDrapeauALaFois() {
        Arbitre a = new Arbitre(3, 25_000);
        a.inscrire(R1, Equipe.ROUGE);
        a.inscrire(B1, Equipe.BLEUE);
        a.toucher(R1, Equipe.BLEUE, 0);
        // son propre drapeau tombé : il le renvoie (même en portant)
        a.toucher(B1, Equipe.ROUGE, 0);
        a.lacher(B1, 0, 64, 0, 1);
        assertEquals(Arbitre.Sorte.RETOUR, a.toucher(R1, Equipe.ROUGE, 2).sorte());
        assertEquals(Arbitre.Lieu.PORTE, a.drapeau(Equipe.BLEUE).lieu(), "il porte toujours le drapeau bleu");
    }

    // ════════════════════════════════════════════════════════════
    //  Les équipes
    // ════════════════════════════════════════════════════════════

    @Test
    void lesEquipesSontEquilibreesEtLesAmisEnsemble() {
        for (int total = 1; total <= 16; total++) {
            int[] n = new int[2];
            for (int i = 0; i < total; i++) {
                n[Repartir.equipe(i, total)]++;
            }
            assertTrue(Math.abs(n[0] - n[1]) <= 1, total + " : " + n[0] + " contre " + n[1]);
            assertTrue(n[0] >= n[1], "les Rouges d'abord");
        }
        // deux qui arrivent ensemble jouent ensemble (sauf la dernière paire coupée)
        assertEquals(List.of(0, 0, 1, 1, 0, 0, 1, 1), equipes(8));
        assertEquals(List.of(0, 0, 1, 1, 0, 1), equipes(6));
        assertEquals(List.of(0, 1), equipes(2));
        assertEquals(List.of(0, 0, 1), equipes(3));
        List<List<String>> p = Repartir.paires(List.of("a", "b", "c", "d", "e"));
        assertEquals(List.of("a", "b", "e"), p.get(0));
        assertEquals(List.of("c", "d"), p.get(1));
    }

    private static List<Integer> equipes(int total) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            out.add(Repartir.equipe(i, total));
        }
        return out;
    }

    @Test
    void leReequilibrageDeplaceLeDernierArriveQuiPeutBouger() {
        assertNull(Repartir.reequilibrer(List.of("a", "b"), List.of("c"), x -> true));
        Repartir.Deplacement<String> d = Repartir.reequilibrer(List.of("a", "b", "c"), List.of("d"), x -> true);
        assertNotNull(d);
        assertEquals("c", d.joueur());
        assertEquals(1, d.vers());
        d = Repartir.reequilibrer(List.of("a", "b", "c"), List.of("d"), x -> !x.equals("c"));
        assertEquals("b", d.joueur(), "le porteur ne bouge pas");
        d = Repartir.reequilibrer(List.of("a"), List.of("b", "c", "d"), x -> true);
        assertEquals("d", d.joueur());
        assertEquals(0, d.vers());
        assertNull(Repartir.reequilibrer(List.of("a", "b", "c"), List.of(), x -> false));
    }

    // ════════════════════════════════════════════════════════════
    //  La symétrie
    // ════════════════════════════════════════════════════════════

    @Test
    void laSymetrieTourneDUnDemiTour() {
        assertEquals(0, Symetrie.x(-1));
        assertEquals(-1, Symetrie.x(0));
        assertEquals(79, Symetrie.x(-80));
        assertEquals(10.5, Symetrie.x(-10.5));
        assertEquals(90f, Symetrie.yaw(-90f));
        assertEquals(-90f, Symetrie.yaw(90f));
        assertEquals(180f, Symetrie.yaw(0f));
        assertEquals("minecraft:oak_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]",
                Symetrie.tourner("minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]"));
        assertEquals("minecraft:red_banner[rotation=4]", Symetrie.tourner("minecraft:red_banner[rotation=12]"));
        assertEquals("minecraft:oak_fence[south=true,west=false,north=false,east=true]",
                Symetrie.tourner("minecraft:oak_fence[north=true,east=false,south=false,west=true]"));
        assertEquals("minecraft:rail[shape=ascending_west]", Symetrie.tourner("minecraft:rail[shape=ascending_east]"));
        assertEquals("minecraft:rail[shape=north_west]", Symetrie.tourner("minecraft:rail[shape=south_east]"));
        assertEquals("minecraft:oak_log[axis=x]", Symetrie.tourner("minecraft:oak_log[axis=x]"));
        assertEquals("minecraft:stone", Symetrie.tourner("minecraft:stone"));
        // deux demi-tours : on revient au départ
        String e = "minecraft:ladder[facing=east,waterlogged=false]";
        assertEquals(e, Symetrie.tourner(Symetrie.tourner(e)));
    }

    @Test
    void lesBasesSeCorrespondent() {
        for (CarteDrapeau c : CarteDrapeau.values()) {
            PlanDrapeau d = c.dessiner(1);
            PlanDrapeau.Base r = d.base(Equipe.ROUGE);
            PlanDrapeau.Base b = d.base(Equipe.BLEUE);
            assertEquals(r.socle().tourne(), b.socle());
            assertEquals(r.apparitions().size(), b.apparitions().size());
            PlanArene.Point p = r.apparitions().get(0);
            PlanArene.Point q = b.apparitions().get(0);
            assertEquals(-p.x(), q.x());
            assertEquals(-p.z(), q.z());
            assertTrue(r.depart().tourne().contient(q.x(), q.y(), q.z()));
            // la liste des apparitions de départ : la moitié dans chaque base
            List<PlanArene.Point> app = d.apparitions(6);
            int rouges = 0;
            for (PlanArene.Point a : app) {
                if (a.x() < 0) {
                    rouges++;
                }
            }
            assertEquals(3, rouges);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le chantier
    // ════════════════════════════════════════════════════════════

    /**
     * Sceptique : on ne pose rien au-dessus d'un socle, jusqu'au plus haut qu'on puisse poser (avant : seulement jusqu'à
     * 4 blocs ; un toit au-dessus coupait le faisceau de la balise et faisait éclater les fusées des captures sur les
     * joueurs).
     */
    @Test
    void rienAuDessusDUnSocleJusquAuCiel() {
        for (CarteDrapeau carte : CarteDrapeau.values()) {
            PlanDrapeau d = carte.dessiner(5);
            Chantier c = new Chantier(d);
            for (Equipe e : Arbitre.EQUIPES) {
                PlanDrapeau.Bloc s = d.base(e).socle();
                for (int y = s.y() + 1; y <= d.yPoseMax(); y++) {
                    for (int dx = -Chantier.RAYON_SOCLE; dx <= Chantier.RAYON_SOCLE; dx++) {
                        assertEquals(Chantier.Pose.SOCLE, c.peutPoser(s.x() + dx, y, s.z() + dx / 2),
                                carte + " " + e + " : rien au-dessus du socle à y " + y);
                    }
                }
                assertEquals(Chantier.Pose.TROP_HAUT, c.peutPoser(s.x(), d.yPoseMax() + 1, s.z()));
            }
        }
    }

    @Test
    void onNePosePasNImporteOu() {
        PlanDrapeau d = CarteDrapeau.FORTS.dessiner(3);
        Chantier c = new Chantier(d);
        PlanDrapeau.Bloc s = d.base(Equipe.ROUGE).socle();
        assertEquals(Chantier.Pose.SOCLE, c.peutPoser(s.x() + 2, s.y(), s.z()));
        assertEquals(Chantier.Pose.SOCLE, c.peutPoser(s.x(), s.y() + 3, s.z() - 3));
        assertEquals(Chantier.Pose.OK, c.peutPoser(s.x() + 4, s.y(), s.z()));
        PlanDrapeau.Zone dep = d.base(Equipe.BLEUE).depart();
        assertEquals(Chantier.Pose.DEPART, c.peutPoser(dep.x1(), dep.y1() + 1, dep.z1()));
        assertEquals(Chantier.Pose.TROP_HAUT, c.peutPoser(0, d.yPoseMax() + 1, 20));
        assertEquals(Chantier.Pose.TROP_BAS, c.peutPoser(0, d.yPoseMin() - 1, 20));
        assertEquals(Chantier.Pose.BORD, c.peutPoser(d.limite().x1(), 70, 0));
        assertEquals(Chantier.Pose.BORD, c.peutPoser(0, 70, d.limite().z2()));
        assertEquals(Chantier.Pose.OK, c.peutPoser(-20, 70, 20));
        assertFalse(c.posee(1, 2, 3));
        c.pose(1, 2, 3);
        c.pose(-1, 70, -3);
        assertTrue(c.posee(1, 2, 3));
        assertEquals(2, c.nombre());
        assertTrue(c.retire(-1, 70, -3));
        assertFalse(c.retire(-1, 70, -3), "on ne casse pas un bloc de la carte");
        assertFalse(c.posee(-1, 70, 3));
        assertEquals(1, c.nombre());
    }

    // ════════════════════════════════════════════════════════════
    //  Les cartes, les réglages, les classes
    // ════════════════════════════════════════════════════════════

    @Test
    void lesCartesSeLisentEtSeChoisissent() {
        assertEquals(CarteDrapeau.FORTS, CarteDrapeau.lire("Les Deux Forts"));
        assertEquals(CarteDrapeau.FORTS, CarteDrapeau.lire("forts"));
        assertEquals(CarteDrapeau.FORTS, CarteDrapeau.lire("château"));
        assertEquals(CarteDrapeau.VILLE, CarteDrapeau.lire("La Ville du QG"));
        assertEquals(CarteDrapeau.CANYON, CarteDrapeau.lire("le canyon"));
        assertNull(CarteDrapeau.lire("auto"));
        assertNull(CarteDrapeau.lire(null));
        for (CarteDrapeau c : CarteDrapeau.values()) {
            assertEquals(c, CarteDrapeau.lire(c.id()));
            assertEquals(c, CarteDrapeau.lire(c.nom()));
        }
        assertEquals(CarteDrapeau.VILLE, CarteDrapeau.choisir(CarteDrapeau.FORTS, CarteDrapeau.VILLE, 1));
        assertEquals(CarteDrapeau.FORTS, CarteDrapeau.choisir(CarteDrapeau.FORTS, null, 1));
        assertEquals(CarteDrapeau.choisir(null, null, 77), CarteDrapeau.choisir(null, null, 77));
        boolean[] vues = new boolean[CarteDrapeau.values().length];
        for (long g = 0; g < 60; g++) {
            vues[CarteDrapeau.choisir(null, null, g).ordinal()] = true;
        }
        for (boolean v : vues) {
            assertTrue(v, "toutes les cartes sortent au hasard");
        }
        Map<String, CarteDrapeau> votes = new HashMap<>();
        assertNull(CarteDrapeau.depouiller(votes, 1));
        votes.put("a", CarteDrapeau.CANYON);
        votes.put("b", CarteDrapeau.CANYON);
        votes.put("c", CarteDrapeau.VILLE);
        assertEquals(CarteDrapeau.CANYON, CarteDrapeau.depouiller(votes, 1));
        votes.put("d", CarteDrapeau.VILLE);
        CarteDrapeau egalite = CarteDrapeau.depouiller(votes, 5);
        assertTrue(egalite == CarteDrapeau.CANYON || egalite == CarteDrapeau.VILLE);
    }

    @Test
    void lesReglagesParDefaut() {
        ReglagesDrapeau r = ReglagesDrapeau.defaut();
        assertTrue(r.visible());
        assertEquals(2, r.joueursMin());
        assertEquals(16, r.joueursMax());
        assertEquals(3, r.captures());
        assertTrue(r.voteOuvert());
        assertEquals(12 * 60 + 3 * 60 + 2, r.dureeMaxSec());
        assertTrue(r.reapparitionPorteurSec() > r.reapparitionSec());
        assertTrue(r.retourAutoSec() >= 20 && r.retourAutoSec() <= 30);
        assertFalse(new ReglagesDrapeau(true, 2, 16, 12, 3, 3, 5, 8, 25, 3, true, CarteDrapeau.CANYON, true).voteOuvert());
    }

    @Test
    void lesClasses() {
        assertEquals(4, Classe.values().length);
        for (Classe c : Classe.values()) {
            assertEquals(c, Classe.lire(c.id()));
            assertEquals(c, Classe.lire(c.nom()));
            assertFalse(c.description().isEmpty());
            assertNotNull(c.icone());
        }
        assertEquals(Classe.ECLAIREUR, Classe.lire("eclaireur"));
        assertEquals(Classe.ECLAIREUR, Classe.lire("Éclaireur"));
        assertNull(Classe.lire("mage"));
    }
}
