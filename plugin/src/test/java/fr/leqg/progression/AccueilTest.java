package fr.leqg.progression;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Accueil d'un joueur à sa connexion : selon la partie (en cours, gagnée, remise à zéro) et son premier passage. */
class AccueilTest {

    private static String text(ProgressionModule.Welcome w) {
        StringBuilder sb = new StringBuilder();
        for (String line : w.lines()) {
            sb.append(Msg.plain(Msg.mm(line, Msg.p("name", "Lina")))).append('\n');
        }
        return sb.toString();
    }

    @Test
    void premierPassageEnCoursDePartie() {
        ProgressionModule.Welcome w = ProgressionModule.welcome(true, false, false, false, false, false);
        String t = text(w);
        assertTrue(t.contains("Bienvenue au Sanctuaire, Lina !"), t);
        assertTrue(t.contains("clic droit sur le Cœur pour voir son offrande"), t);
        assertTrue(w.offering(), "suivi de l'offrande en cours");
        // le récit de l'Éveil suit : accueil court (le récit explique déjà comment commencer)
        ProgressionModule.Welcome court = ProgressionModule.welcome(true, true, false, false, false, false);
        assertEquals(List.of("✦ Bienvenue au Sanctuaire, Lina ! Le Cœur de Valbrume compte sur toi."),
                List.of(text(court).trim().split("\n")));
        assertTrue(court.offering());
        // un habitué : seulement l'offrande en cours
        ProgressionModule.Welcome habitue = ProgressionModule.welcome(false, false, false, false, false, false);
        assertTrue(habitue.lines().isEmpty());
        assertTrue(habitue.offering());
    }

    @Test
    void premierPassageApresLaVictoire() {
        ProgressionModule.Welcome w = ProgressionModule.welcome(true, false, true, false, false, false);
        String t = text(w);
        assertEquals(1, w.lines().size(), "un accueil court, en une ligne");
        assertFalse(w.offering(), "plus d'offrande à montrer");
        assertFalse(t.contains("offrande"), t);
        assertFalse(t.contains("/brume"), t);
        assertTrue(t.contains("Bienvenue au Sanctuaire, Lina !"), t);
        assertTrue(t.contains("La Brume s'est dissipée"), t);
        assertTrue(t.contains("Valbrume est libérée"), t);
        assertTrue(t.contains("le monde entier est à toi"), t);
        assertTrue(t.contains("gravés au Sanctuaire"), t);
        assertTrue(t.contains("/journal"), t);
        assertFalse(t.contains("(s)") || t.contains("(e)"), t);
    }

    @Test
    void retourApresLaVictoire() {
        String heros = text(ProgressionModule.welcome(false, false, true, true, false, false));
        assertTrue(heros.contains("Ton nom brille au Hall des héros"), heros);
        String ami = text(ProgressionModule.welcome(false, false, true, false, false, false));
        assertTrue(ami.contains("Les noms de ses héros brillent au Sanctuaire"), ami);
        assertFalse(ProgressionModule.welcome(false, false, true, false, false, false).offering());
    }

    /**
     * Victoire simulée sans aucun nom gravé (ni offrande, ni joueur en jeu) : l'accueil et l'épilogue du journal ne
     * parlent pas des noms des héros, que le Hall ne montre pas.
     */
    @Test
    void apresUneVictoireSansAucunNomGrave() {
        ProgressionModule.Welcome nouveau = ProgressionModule.welcome(true, false, true, false, false, true);
        String t = text(nouveau);
        assertEquals("✦ Bienvenue au Sanctuaire, Lina ! La Brume s'est dissipée : Valbrume est libérée, et le monde entier"
                + " est à toi. /journal raconte toute l'histoire.\n", t);
        assertFalse(nouveau.offering());
        String retour = text(ProgressionModule.welcome(false, false, true, false, false, true));
        assertEquals("✦ Valbrume est libérée ! Le monde entier est à toi !\n", retour);
        for (String s : List.of(t, retour)) {
            assertFalse(s.contains("héros") || s.contains("noms"), s);
        }
        String fin = Msg.plain(Msg.mm(ProgressionModule.epilogue(true)));
        assertFalse(fin.contains("noms") || fin.contains("gravés"), fin);
        assertTrue(fin.contains("L'Ombre Ailée est tombée.") && fin.endsWith("Merci, Éveillés."), fin);
        String avecHeros = Msg.plain(Msg.mm(ProgressionModule.epilogue(false)));
        assertTrue(avecHeros.contains("Les noms des héros sont gravés au Sanctuaire."), avecHeros);
        // avec des héros, rien ne change
        assertTrue(text(ProgressionModule.welcome(true, false, true, false, false, false)).contains("gravés au Sanctuaire"));
    }

    @Test
    void partieRemiseAZeroEnAttente() {
        // ni offrande de l'ancienne partie, ni « clic droit sur le Cœur » : la nouvelle partie commence au redémarrage
        for (boolean first : new boolean[]{true, false}) {
            for (boolean victory : new boolean[]{true, false}) {
                ProgressionModule.Welcome w = ProgressionModule.welcome(first, first, victory, false, true, false);
                String t = text(w);
                assertFalse(w.offering(), t);
                assertEquals(1, w.lines().size(), t);
                assertTrue(t.contains("La partie vient d'être remise à zéro"), t);
                assertTrue(t.contains("au redémarrage du serveur"), t);
                assertFalse(t.contains("offrande"), t);
                assertFalse(t.contains("Valbrume est libérée"), t);
                assertEquals(first, t.contains("Bienvenue au Sanctuaire, Lina !"), t);
            }
        }
    }

    @Test
    void recompensesApresLAccueil() {
        // transparence du chat à 40 ticks, accueil à 70 : les récompenses mises de côté arrivent après les deux
        assertTrue(ProgressionModule.PENDING_DELAY > ProgressionModule.WELCOME_DELAY);
        assertTrue(ProgressionModule.PENDING_DELAY - ProgressionModule.WELCOME_DELAY >= 20, "au moins 1 s après l'accueil");
        // et avant la première ligne du récit de l'Éveil (accueil + 3 s)
        assertTrue(ProgressionModule.PENDING_DELAY < ProgressionModule.WELCOME_DELAY + ProgressionModule.NARRATION_SPACING);
    }
}
