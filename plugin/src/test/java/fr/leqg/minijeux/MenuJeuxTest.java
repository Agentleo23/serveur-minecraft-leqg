package fr.leqg.minijeux;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le menu des mini-jeux (la boussole) : chaque jeu a sa case, sans toucher au vote de la carte (rangée du haut) ni aux
 * boutons du bas ; il reste de la place pour les jeux qui arrivent.
 */
class MenuJeuxTest {

    @Test
    void chaqueJeuASaCase() throws Exception {
        Set<Integer> prises = new HashSet<>();
        Set<Integer> boutons = Set.of(MenuJeux.CASE_FERMER, MenuJeux.CASE_REGARDER, MenuJeux.CASE_SURVIE);
        for (int i = 0; i < MenuJeux.CAPACITE; i++) {
            int c = MenuJeux.caseDuJeu(i);
            assertTrue(c >= 9 && c < MenuJeux.TAILLE - 9, "jeu " + i + " : case " + c + " hors des rangées des jeux");
            assertTrue(c % 9 != 0 && c % 9 != 8, "jeu " + i + " : case " + c + " sur le bord");
            assertTrue(prises.add(c), "case " + c + " deux fois");
            assertFalse(boutons.contains(c), "case " + c + " sur un bouton");
        }
        assertEquals(-1, MenuJeux.caseDuJeu(MenuJeux.CAPACITE));
        assertEquals(10, MenuJeux.caseDuJeu(0));
        assertEquals(19, MenuJeux.caseDuJeu(7));
        assertEquals(28, MenuJeux.caseDuJeu(14));
        for (int b : boutons) {
            assertTrue(b >= MenuJeux.TAILLE - 9 && b < MenuJeux.TAILLE, "bouton " + b + " pas sur la rangée du bas");
        }

        // tous les jeux enregistrés par le module tiennent dans le menu, et il reste de la place pour les suivants
        // (après Parkour et Dropper, la liste du propriétaire ne prévoit plus que Manhunt)
        String module = Files.readString(Path.of("src/main/java/fr/leqg/minijeux/MiniJeuxModule.java"));
        Matcher m = Pattern.compile("fresh\\.enregistrer\\(new ").matcher(module);
        int jeux = 0;
        while (m.find()) {
            jeux++;
        }
        assertTrue(jeux >= 10, "jeux enregistrés : " + jeux);
        assertTrue(jeux <= MenuJeux.CAPACITE, jeux + " jeux : plus de place dans le menu");
        // le bouton « Je veux être coureur » (Manhunt) est sur la dernière rangée, jamais sur un autre bouton
        assertTrue(MenuJeux.CASE_VOLONTAIRE >= MenuJeux.TAILLE - 9);
        assertFalse(Set.of(MenuJeux.CASE_FERMER, MenuJeux.CASE_REGARDER, MenuJeux.CASE_SURVIE)
                .contains(MenuJeux.CASE_VOLONTAIRE));
    }
}
