package fr.leqg.core.moderation;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le modèle commun des écrans de déconnexion. */
class EcranTest {

    private static String texte(String miniMessage) {
        return Msg.plain(Msg.mm(miniMessage));
    }

    @Test
    void cadreCommunAvecEnTeteSeparateursEtPiedDiscord() {
        String mm = Ecran.composer(Ecran.Cadre.DEFAUT, Ecran.DEFAUTS.get("expulsion"),
                Map.of("par", "Leo", "raison", "Spam"), "discord.gg/leqg");
        String t = texte(mm);
        String[] l = t.split("\n");
        assertEquals("LEQG — le QG des potes", l[0]);
        assertTrue(l[1].isBlank(), "séparateur (espaces barrés)");
        assertEquals("", l[2]);
        assertEquals("✖ Tu as été expulsé du QG", l[3]);
        assertTrue(t.contains("Par : Leo"), t);
        assertTrue(t.contains("Raison : Spam"), t);
        assertEquals("Discord du QG : discord.gg/leqg", l[l.length - 1]);
    }

    @Test
    void sansDiscordPasDePiedEtSansRaisonPasDeLigneRaison() {
        String t = texte(Ecran.composer(Ecran.Cadre.DEFAUT, Ecran.DEFAUTS.get("expulsion"), Map.of("par", "l'admin"), ""));
        assertFalse(t.contains("Raison"), t);
        assertFalse(t.contains("Discord"), t);
        assertFalse(t.contains("\n\n\n"), "jamais deux lignes vides de suite : " + t);
        assertTrue(t.strip().endsWith(""), t);
    }

    @Test
    void lesValeursSontEchappees() {
        String t = texte(Ecran.composer(Ecran.Cadre.DEFAUT, List.of("<gray>Raison : <white><raison>"),
                Map.of("raison", "<red>gros <par> mot</red>", "par", "X"), ""));
        assertTrue(t.contains("Raison : <red>gros <par> mot</red>"), t);
    }

    @Test
    void ligneAvecBaliseVideRetiree() {
        assertNull(Ecran.remplir("Raison : <raison>", Map.of()));
        assertNull(Ecran.remplir("Raison : <raison>", Map.of("raison", "  ")));
        assertEquals("Par : Leo", Ecran.remplir("Par : <par>", Map.of("par", "Leo")));
        assertEquals("<gold>sans balise", Ecran.remplir("<gold>sans balise", Map.of()));
    }

    @Test
    void tousLesEcransSeComposentEnFrancais() {
        Map<String, String> v = Map.of("raison", "test", "par", "Leo", "duree", "3 jours", "reste", "2 jours",
                "fin", "demain à 9 h 05", "pseudo", "Bob", "joueurs", "6 joueurs", "message", "x", "avertissements", "2");
        for (String cle : Ecran.ECRANS) {
            String mm = Ecran.composer(Ecran.Cadre.DEFAUT, Ecran.DEFAUTS.get(cle), v, "");
            Component c = Msg.mm(mm);
            String t = Msg.plain(c);
            assertFalse(t.contains("<"), cle + " : balise oubliée dans " + t);
            assertFalse(t.contains("(s)"), cle + " : accord à l'ancienne");
            assertFalse(t.toLowerCase().contains("kick") || t.toLowerCase().contains("banned"), cle + " en anglais : " + t);
        }
    }

    @Test
    void banTemporaireDonneRaisonDureeEtTempsRestant() {
        String t = texte(Ecran.composer(Ecran.Cadre.DEFAUT, Ecran.DEFAUTS.get("ban-temporaire"),
                Map.of("raison", "Grief", "par", "Leo", "duree", "3 jours", "reste", "2 jours et 3 heures",
                        "fin", "jeudi 3 décembre à 14 h 30"), ""));
        assertTrue(t.contains("⛔ Tu es banni du QG"), t);
        assertTrue(t.contains("Durée du ban : 3 jours"), t);
        assertTrue(t.contains("Il te reste 2 jours et 3 heures"), t);
        assertTrue(t.contains("Fin du ban : jeudi 3 décembre à 14 h 30"), t);
    }
}
