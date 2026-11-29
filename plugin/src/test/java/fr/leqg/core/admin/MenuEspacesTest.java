package fr.leqg.core.admin;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Menu admin : « Aller vers » et « Faire venir » refusés d'un espace à l'autre, avec la marche à suivre. */
class MenuEspacesTest {

    private static String plain(boolean targetInGames, boolean aller) {
        return Msg.plain(Msg.mm(AdminMenus.aideAutreEspace(targetInGames, aller), Msg.p("n", "Bob")));
    }

    @Test
    void refusEnFrancais() {
        assertEquals("Bob est aux mini-jeux : pour l'y rejoindre, tape /minijeux (tes affaires de survie sont mises de"
                + " côté, comme pour tout le monde).", plain(true, true));
        assertEquals("Bob est aux mini-jeux : renvoie-le d'abord en survie avec /leqg minijeux renvoyer Bob (il retrouve"
                + " ses affaires), puis fais-le venir.", plain(true, false));
        assertEquals("Bob est en survie et toi aux mini-jeux : rentre d'abord avec /survie.", plain(false, true));
        assertEquals("Bob est en survie et toi aux mini-jeux : rentre d'abord avec /survie pour le faire venir.",
                plain(false, false));
    }
}
