package fr.leqg.minijeux.jeux.dessine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeSet;

import static fr.leqg.minijeux.jeux.dessine.Devinette.Verdict.PRESQUE;
import static fr.leqg.minijeux.jeux.dessine.Devinette.Verdict.RIEN;
import static fr.leqg.minijeux.jeux.dessine.Devinette.Verdict.TROUVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure du Dessine et devine : mots, propositions, indices, points, tableau. */
class LogiqueDessineTest {

    // ── les propositions ──

    @Test
    void accentsMajusculesEspacesEtPetitsMotsIgnores() {
        assertEquals(TROUVE, Devinette.verdict("chateau", "château"));
        assertEquals(TROUVE, Devinette.verdict("  Le CHÂTEAU !!", "château"));
        assertEquals(TROUVE, Devinette.verdict("talkie walkie", "talkie-walkie"));
        assertEquals(TROUVE, Devinette.verdict("talkiewalkie", "talkie-walkie"));
        assertEquals(TROUVE, Devinette.verdict("portail nether", "portail du Nether"));
        assertEquals(TROUVE, Devinette.verdict("un oeuf", "œuf"));
        assertEquals(TROUVE, Devinette.verdict("dragon de l ender", "dragon de l'Ender"));
        assertEquals(TROUVE, Devinette.verdict("qg", "le QG"));
    }

    @Test
    void plurielsSimples() {
        assertEquals(TROUVE, Devinette.verdict("chats", "chat"));
        assertEquals(TROUVE, Devinette.verdict("chevaux", "cheval"));
        assertEquals(TROUVE, Devinette.verdict("gâteaux", "gâteau"));
        assertEquals(TROUVE, Devinette.verdict("frite", "frites"));
        assertEquals(TROUVE, Devinette.verdict("spaghetti", "spaghettis"));
        assertEquals(TROUVE, Devinette.verdict("cheveux", "cheveu"));
        assertEquals(TROUVE, Devinette.verdict("nez", "nez"));
    }

    @Test
    void uneLettreDePres() {
        assertEquals(PRESQUE, Devinette.verdict("chta", "chat"));
        assertEquals(PRESQUE, Devinette.verdict("chateu", "château"));
        assertEquals(PRESQUE, Devinette.verdict("je crois que c'est un chatea", "château"));
        assertEquals(RIEN, Devinette.verdict("dinosore", "dinosaure"));
        assertEquals(RIEN, Devinette.verdict("chien", "chat"));
        assertEquals(RIEN, Devinette.verdict("", "chat"));
        assertEquals(RIEN, Devinette.verdict("!!!", "chat"));
    }

    @Test
    void leMotDansUnePhraseEstTrouveEtJamaisMontre() {
        assertEquals(TROUVE, Devinette.verdict("c'est un chat ?", "chat"));
        assertEquals(TROUVE, Devinette.verdict("je dirais une tour eiffel", "tour Eiffel"));
        // un mot plus long qui commence pareil n'est pas le mot
        assertEquals(RIEN, Devinette.verdict("chateau", "chat"));
        assertEquals(RIEN, Devinette.verdict("litière", "lit"));
        assertEquals(RIEN, Devinette.verdict("chatterton", "chat"));
    }

    @Test
    void reactionsDuDessinateur() {
        assertTrue(Devinette.reaction("?!"));
        assertTrue(Devinette.reaction(":)"));
        assertTrue(Devinette.reaction("<3"));
        assertTrue(Devinette.reaction("^^"));
        assertTrue(Devinette.reaction("😂"));
        assertFalse(Devinette.reaction("chat"));
        assertFalse(Devinette.reaction("c h a t"));
        assertFalse(Devinette.reaction("xD"));
        assertFalse(Devinette.reaction("1"));
        assertFalse(Devinette.reaction(""));
        assertFalse(Devinette.reaction("!!!!!!!!!!!!!!!!!!!!!!!!!"), "pas de longs messages");
    }

    @Test
    void leDessinateurNePeutPasEcrireDeLettresDeguisees() {
        // contre-vérification : des lettres qui ne sont pas des « lettres » pour Java passaient (le mot s'écrivait)
        for (String deguise : List.of("ⓒⓗⓐⓣ", "𝐜𝐡𝐚𝐭", "𝓬𝓱𝓪𝓽", "ｃｈａｔ", "🅒🅗🅐🅣", "🄲🄷🄰🅃", "🇨🇭🇦🇹", "ᶜʰᵃᵗ", "ⅽⅼⅿ",
                "①②", "²³", "℃", "ᴄʜᴀᴛ")) {
            assertFalse(Devinette.reaction(deguise), deguise);
        }
        assertTrue(Devinette.reaction("😂😂"));
        assertTrue(Devinette.reaction("?! :( ^^"));
        assertFalse(Devinette.reaction("?! :o"), "« :o » : un « o » est une lettre");
    }

    @Test
    void pendantSonTourLeDessinateurNeDitQueDesReactions() {
        List<Mots.Mot> choix = List.of(new Mots.Mot("chat", Mots.Difficulte.FACILE),
                new Mots.Mot("talkie-walkie", Mots.Difficulte.MOYEN), new Mots.Mot("danser", Mots.Difficulte.DIFFICILE));
        assertTrue(PartieDessine.reactionPermise(":)", choix));
        assertTrue(PartieDessine.reactionPermise("?!", choix));
        // pendant le choix, plus de « chaaat » ni de « je prends le premier » avant de choisir
        assertFalse(PartieDessine.reactionPermise("chaaat", choix));
        assertFalse(PartieDessine.reactionPermise("je prends le premier", choix));
        assertFalse(PartieDessine.reactionPermise("ⓒⓗⓐⓣ", choix));
        assertFalse(PartieDessine.reactionPermise("chat", choix));
    }

    // ── le mot caché ──

    @Test
    void masqueEtLongueur() {
        assertEquals("_ _ _ _", Devinette.masque("chat", Set.of()));
        assertEquals("_ h _ _", Devinette.masque("chat", Set.of(1)));
        assertEquals("_ _ _ _ _ _ - _ _ _ _ _ _", Devinette.masque("talkie-walkie", Set.of()));
        assertEquals("_ _ _ _ _ _ _    _ _    n _ _ _ _ _", Devinette.masque("portail du Nether", Set.of(11)));
        assertEquals("4 lettres", Devinette.longueur("chat"));
        assertEquals("2 mots : 6 + 6 lettres", Devinette.longueur("talkie-walkie"));
        assertEquals("1 lettre", Devinette.longueur("a"));
        assertEquals(List.of(6, 2, 1, 5), Devinette.longueurs("dragon de l'Ender"));
    }

    @Test
    void indicesProgressifsJamaisToutLeMot() {
        String mot = "dinosaure";
        assertEquals(3, Points.indicesMax(9));
        assertEquals(0, Points.indicesMax(2));
        assertEquals(1, Points.indicesMax(3));
        assertEquals(1, Points.indicesMax(4));
        assertTrue(Points.indices(mot, 7, 0.0).isEmpty());
        assertTrue(Points.indices(mot, 7, 0.49).isEmpty());
        assertEquals(1, Points.indices(mot, 7, 0.5).size());
        assertEquals(2, Points.indices(mot, 7, 0.7).size());
        assertEquals(3, Points.indices(mot, 7, 0.88).size());
        assertEquals(3, Points.indices(mot, 7, 1.0).size());
        // toujours les mêmes, qui s'ajoutent
        TreeSet<Integer> a = Points.indices(mot, 7, 0.7);
        assertTrue(Points.indices(mot, 7, 1.0).containsAll(a));
        assertTrue(a.containsAll(Points.indices(mot, 7, 0.5)));
        // jamais une espace ou un tiret
        for (int g = 0; g < 50; g++) {
            for (int i : Points.indices("talkie-walkie", g, 1.0)) {
                assertTrue(Devinette.lettre("talkie-walkie".charAt(i)));
            }
        }
        for (int l = 1; l < 30; l++) {
            assertTrue(Points.indicesMax(l) <= Math.max(0, l - 2), l + " lettres");
        }
    }

    // ── points ──

    @Test
    void pointsDesTrouveursEtDuDessinateur() {
        assertEquals(10, Points.trouveur(1, Mots.Difficulte.FACILE));
        assertEquals(8, Points.trouveur(2, Mots.Difficulte.FACILE));
        assertEquals(4, Points.trouveur(6, Mots.Difficulte.FACILE));
        assertEquals(3, Points.trouveur(11, Mots.Difficulte.FACILE));
        assertEquals(14, Points.trouveur(1, Mots.Difficulte.DIFFICILE));
        assertEquals(12, Points.trouveur(1, Mots.Difficulte.MOYEN));
        assertEquals(0, Points.dessinateur(0, Mots.Difficulte.DIFFICILE), "personne n'a trouvé : rien");
        assertEquals(6, Points.dessinateur(3, Mots.Difficulte.FACILE));
        assertEquals(10, Points.dessinateur(3, Mots.Difficulte.DIFFICILE));
        for (int r = 1; r < 12; r++) {
            assertTrue(Points.trouveur(r, Mots.Difficulte.FACILE) >= Points.trouveur(r + 1, Mots.Difficulte.FACILE));
        }
    }

    @Test
    void toursEtClassement() {
        assertEquals(2, Points.tours(0, 3, 5));
        assertEquals(2, Points.tours(0, 5, 5));
        assertEquals(1, Points.tours(0, 6, 5));
        assertEquals(3, Points.tours(3, 10, 5));
        Map<String, Integer> pts = new LinkedHashMap<>();
        pts.put("Alice", 12);
        pts.put("Bob", 20);
        pts.put("Chloé", 12);
        pts.put("Dan", 3);
        List<Points.Ligne> c = Points.classement(pts);
        assertEquals("Bob", c.get(0).nom());
        assertEquals("Alice", c.get(1).nom(), "à égalité, l'ordre d'arrivée");
        int[] places = Points.places(c);
        assertEquals(1, places[0]);
        assertEquals(2, places[1]);
        assertEquals(2, places[2]);
        assertEquals(4, places[3]);
    }

    // ── les mots ──

    @Test
    void motsLivresNombreuxVariesEtSansDoublon() {
        Mots m = Mots.defaut();
        assertTrue(m.total() >= 300, "au moins 300 mots : " + m.total());
        Set<String> formes = new HashSet<>();
        for (Mots.Difficulte d : Mots.Difficulte.values()) {
            assertTrue(m.liste(d).size() >= 60, d + " : " + m.liste(d).size());
            for (String s : m.liste(d)) {
                String f = Devinette.forme(s);
                assertTrue(f.length() >= 2, "forme trop courte : " + s);
                assertTrue(s.length() <= Mots.LONGUEUR_MAX, s);
                assertTrue(formes.add(f), "doublon : " + s + " (" + f + ")");
                // le mot se trouve lui-même, en majuscules, sans accents
                assertEquals(TROUVE, Devinette.verdict(s.toUpperCase(), s), s);
                assertEquals(TROUVE, Devinette.verdict(Devinette.simple(s), s), s);
            }
        }
        // des mots de Minecraft et du QG
        assertTrue(m.liste(Mots.Difficulte.FACILE).contains("creeper"));
        assertTrue(m.liste(Mots.Difficulte.MOYEN).contains("talkie-walkie"));
        assertTrue(m.liste(Mots.Difficulte.DIFFICILE).contains("le QG"));
    }

    @Test
    void troisMotsUnParDifficulteSansRepetition() {
        Mots m = Mots.defaut();
        SplittableRandom r = new SplittableRandom(4);
        List<String> joues = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            List<Mots.Mot> p = m.proposer(r, joues);
            assertEquals(3, p.size());
            assertEquals(Mots.Difficulte.FACILE, p.get(0).difficulte());
            assertEquals(Mots.Difficulte.MOYEN, p.get(1).difficulte());
            assertEquals(Mots.Difficulte.DIFFICILE, p.get(2).difficulte());
            for (Mots.Mot x : p) {
                assertFalse(joues.contains(x.texte()), "déjà joué : " + x.texte());
            }
            joues.add(p.get(i % 3).texte());
        }
    }

    @Test
    void motsLusDansLesReglages() {
        List<String> w = new ArrayList<>();
        Map<String, Object> t = new HashMap<>();
        t.put("facile", List.of("Chat", "chats", "chien", "", "<b>gras</b>", "lune", "soleil", "arbre", "fleur", "pomme"));
        t.put("moyen", List.of("trop", "peu"));
        t.put("difficile", "pas une liste");
        Mots m = Mots.lire(t, w::add);
        String all = String.join("\n", w);
        assertEquals(List.of("Chat", "chien", "lune", "soleil", "arbre", "fleur", "pomme"), m.liste(Mots.Difficulte.FACILE));
        assertEquals(Mots.MOYENS, m.liste(Mots.Difficulte.MOYEN), "trop court : la liste livrée");
        assertEquals(Mots.DIFFICILES, m.liste(Mots.Difficulte.DIFFICILE));
        assertTrue(all.contains("jeux.dessine.mots.moyen : il faut au moins 6 mots"), all);
        assertTrue(all.contains("jeux.dessine.mots.difficile doit être une liste"), all);
        assertTrue(all.contains("2 mots ignorés"), all);
        w.clear();
        assertEquals(Mots.defaut().total(), Mots.lire(null, w::add).total());
        assertTrue(w.isEmpty());
    }

    // ── le tableau ──

    @Test
    void traitSansTrouEtTailles() {
        Planche p = new Planche(32, 18);
        p.commencer();
        List<Planche.Case> c = p.trait(0.5, 0.5, 20.5, 9.5, 1, Couleur.ROUGE);
        p.finir();
        // chaque colonne de 0 à 20 a au moins une case rouge, et elles se touchent
        for (int u = 0; u <= 20; u++) {
            boolean une = false;
            for (int v = 0; v < 18; v++) {
                une |= p.couleur(u, v) == Couleur.ROUGE;
            }
            assertTrue(une, "colonne " + u);
        }
        assertEquals(p.peintes(), c.size());
        assertEquals(1, p.tampon(5, 15, 1, Couleur.BLEU).size());
        assertEquals(9, p.tampon(10, 15, 3, Couleur.VERT).size());
        assertEquals(21, p.tampon(25, 10, 5, Couleur.JAUNE).size(), "un rond de 5 : 21 cases");
        assertEquals(0, p.tampon(25, 10, 5, Couleur.JAUNE).size(), "déjà peint : rien ne change");
        assertTrue(p.tampon(0, 0, 5, Couleur.NOIR).size() < 21, "au bord : coupé");
        assertTrue(p.tampon(-10, -10, 5, Couleur.NOIR).isEmpty());
    }

    @Test
    void potDePeintureEtAnnuler() {
        Planche p = new Planche(10, 10);
        p.commencer();
        // un carré fermé de 4 × 4 au milieu
        p.trait(2.5, 2.5, 7.5, 2.5, 1, Couleur.NOIR);
        p.trait(7.5, 2.5, 7.5, 7.5, 1, Couleur.NOIR);
        p.trait(7.5, 7.5, 2.5, 7.5, 1, Couleur.NOIR);
        p.trait(2.5, 7.5, 2.5, 2.5, 1, Couleur.NOIR);
        p.finir();
        assertEquals(20, p.peintes());
        assertEquals(16, p.remplir(5, 5, Couleur.ROUGE).size(), "l'intérieur seulement");
        assertEquals(64, p.remplir(0, 0, Couleur.BLEU).size(), "l'extérieur");
        assertEquals(Couleur.ROUGE, p.couleur(4, 4));
        assertEquals(0, p.remplir(4, 4, Couleur.ROUGE).size());
        assertEquals(3, p.annulables());
        assertEquals(64, p.annuler().size());
        assertEquals(Couleur.FOND, p.couleur(0, 0));
        assertEquals(36, p.effacerTout().size(), "tout effacer : 36 cases étaient peintes");
        assertEquals(0, p.peintes());
        p.annuler();
        assertEquals(36, p.peintes(), "annuler « tout effacer » rend le dessin");
        p.annuler();
        p.annuler();
        assertEquals(0, p.peintes());
        assertTrue(p.annuler().isEmpty());
        p.tampon(1, 1, 1, Couleur.ROSE);
        assertFalse(p.neuf().isEmpty());
        assertEquals(0, p.annulables());
    }

    @Test
    void historiqueLimite() {
        Planche p = new Planche(60, 2);
        for (int i = 0; i < Planche.ANNULATIONS + 10; i++) {
            p.commencer();
            p.tampon(i, 0, 1, Couleur.ROUGE);
            p.finir();
        }
        assertEquals(Planche.ANNULATIONS, p.annulables());
        Couleur[][] img = {{Couleur.JAUNE, null}, {null, Couleur.JAUNE}};
        assertEquals(2, p.image(img, 0, 0).size());
        assertEquals(Couleur.JAUNE, p.couleur(0, 1), "la ligne du haut de l'image en haut");
        assertEquals(Couleur.JAUNE, p.couleur(1, 0));
        assertEquals(Planche.ANNULATIONS, p.annulables(), "une image ne s'annule pas");
    }

    @Test
    void couleursDeLaPalette() {
        assertEquals(16, Couleur.values().length);
        Set<String> blocs = new HashSet<>();
        for (Couleur c : Couleur.values()) {
            assertTrue(blocs.add(c.bloc()));
            assertNotEquals(null, c.materiau());
            assertNotEquals(null, c.teinture());
            assertNotEquals(null, c.laine());
        }
        assertEquals(Couleur.BLANC, Couleur.FOND);
        assertEquals(Couleur.ROSE, Couleur.BLANC.suivante(-1));
        assertEquals(Couleur.GRIS_CLAIR, Couleur.BLANC.suivante(1));
    }

    @Test
    void reglagesParDefaut() {
        ReglagesDessine r = ReglagesDessine.defaut();
        assertEquals(2, r.toursPour(4));
        assertEquals(1, r.toursPour(8));
        assertTrue(r.dessinSec() >= 75 && r.dessinSec() <= 90);
        assertTrue(r.voteOuvert());
        assertEquals(12, r.joueursMaxEffectif());
    }

    // ── retouches du directeur artistique ──

    @Test
    void lettresACoinsCarresEtTropheeDeFin() {
        for (char c : "CGOQ".toCharArray()) {
            assertTrue(Lettres.plein(c, 0, 0) && Lettres.plein(c, 2, 0), c + " : coins du haut carrés");
        }
        Couleur[][] t = Lettres.trophee();
        assertEquals(11, t.length);
        for (Couleur[] l : t) {
            assertEquals(11, l.length);
        }
        // le trophée et le texte tiennent ensemble sur le tableau (texte en bas, une ligne d'écart)
        assertTrue(t.length + 1 + Lettres.HAUTEUR <= PlanDessine.HAUTEUR);
        assertEquals("ALICE", Lettres.texteDeFin(List.of("Alice"), 30));
        assertEquals("BRAVO", Lettres.texteDeFin(List.of("Alice", "Bob"), 30), "égalité");
        assertEquals("BRAVO", Lettres.texteDeFin(List.of("Bartholomeus"), 30), "trop long");
        assertEquals("BRAVO", Lettres.texteDeFin(List.of("Le_Roi"), 30), "un signe inconnu");
        assertTrue(Lettres.largeur(Lettres.texteDeFin(List.of("Peintre12"), 30)) <= 30);
    }

    @Test
    void masqueEnCouleurEtNomsCourts() {
        assertEquals("<white>_ _ <gold>a<white> _", PartieDessine.masqueEnCouleur("chat", Set.of(2), "<white>"));
        assertEquals("<white>_ _ _ _", PartieDessine.masqueEnCouleur("chat", Set.of(), "<white>"));
        assertEquals("Peintre1", PartieDessine.court("Peintre1", 10));
        assertEquals("Bartholom…", PartieDessine.court("Bartholomeus", 10));
        assertEquals(10, PartieDessine.court("Bartholomeus", 10).length());
    }

    @Test
    void lesPremieresPlacesSontAuxRangs3Et4() {
        for (CarteDessine c : CarteDessine.values()) {
            PlanDessine d = c.dessiner(7);
            // les quatre premières places : rangs 3 ou 4 (de là, le tableau ne passe pas sous le tableau de droite)
            for (int i = 0; i < 4; i++) {
                double y = d.places().get(i).y();
                int marche = (int) Math.floor(y - 0.6); // debout sur la marche, ou sur un siège (une dalle)
                int rang = marche - Salle.SOL - 1;
                assertTrue(rang == 3 || rang == 4, c.nom() + " place " + i + " au rang " + rang);
            }
            assertEquals(-25f, d.dessinateur().pitch(), 1e-6);
        }
    }
}
