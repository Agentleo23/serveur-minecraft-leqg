package fr.leqg.core.admin;

import fr.leqg.core.Msg;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Redémarrage programmé : ce que disent les annonces selon « redemarrage.fin », textes de config.yml. */
class RestartCountdownTest {

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(text);
        return y;
    }

    private static YamlConfiguration embedded() throws Exception {
        try (InputStream in = RestartCountdownTest.class.getClassLoader().getResourceAsStream("config.yml")) {
            YamlConfiguration y = new YamlConfiguration();
            y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return y;
        }
    }

    @Test
    void parDefautUnRedemarrage_MinestratorRelanceToutSeul() throws Exception {
        assertEquals(RestartCountdown.End.REDEMARRAGE,
                RestartCountdown.endOf(embedded().getConfigurationSection("redemarrage")));
        assertTrue(embedded().getString("redemarrage.fin").equals("redemarrage"), "fichier livré : fin: redemarrage");
        assertEquals(RestartCountdown.End.REDEMARRAGE, RestartCountdown.endOf(null));
        assertEquals(RestartCountdown.End.REDEMARRAGE, RestartCountdown.endOf(yaml("fin: n'importe quoi")));
        assertEquals(RestartCountdown.End.REDEMARRAGE, RestartCountdown.endOf(yaml("fin: 3")));
        assertEquals(RestartCountdown.End.REDEMARRAGE, RestartCountdown.endOf(yaml("fin: redemarrage")));
        assertEquals(RestartCountdown.End.REDEMARRAGE, RestartCountdown.endOf(yaml("fin: Redémarrage")));
        // « arret » reste possible (hébergeur qui ne relance pas tout seul)
        assertEquals(RestartCountdown.End.ARRET, RestartCountdown.endOf(yaml("fin: arret")));
        assertEquals(RestartCountdown.End.ARRET, RestartCountdown.endOf(yaml("fin: Arrêt")));
        assertEquals(RestartCountdown.End.ARRET, RestartCountdown.endOf(yaml("fin: \" arreter \"")));
        assertEquals("Arrêt", RestartCountdown.End.ARRET.word());
        assertEquals("Redémarrage", RestartCountdown.End.REDEMARRAGE.word());
        assertEquals("<gold>Le serveur redémarre, reviens dans une minute !", RestartCountdown.DEF_DEPART_REDEMARRAGE);
    }

    @Test
    void textesDeLaConfigEtParDefaut() throws Exception {
        var textes = embedded().getConfigurationSection("redemarrage.textes");
        assertEquals(RestartCountdown.DEF_ANNONCE, RestartCountdown.textOf(textes, "annonce", "?"),
                "config.yml livré = textes par défaut du code");
        assertEquals(RestartCountdown.DEF_CHANGEMENT, RestartCountdown.textOf(textes, "changement", "?"));
        assertEquals(RestartCountdown.DEF_ANNULE, RestartCountdown.textOf(textes, "annule", "?"));
        assertEquals(RestartCountdown.DEF_BARRE, RestartCountdown.textOf(textes, "barre", "?"));
        assertEquals(RestartCountdown.DEF_TITRE, RestartCountdown.textOf(textes, "titre", "?"));
        assertEquals(RestartCountdown.DEF_SOUS_TITRE, RestartCountdown.textOf(textes, "sous-titre", "?"));
        assertEquals(RestartCountdown.DEF_DEPART_ARRET, RestartCountdown.textOf(textes, "depart-arret", "?"));
        assertEquals(RestartCountdown.DEF_DEPART_REDEMARRAGE, RestartCountdown.textOf(textes, "depart-redemarrage", "?"));
        var bad = yaml("annonce: \"\"\nbarre: 12\n");
        assertEquals("défaut", RestartCountdown.textOf(bad, "annonce", "défaut"), "vide : texte par défaut");
        assertEquals("défaut", RestartCountdown.textOf(bad, "barre", "défaut"), "pas un texte : texte par défaut");
        assertEquals("défaut", RestartCountdown.textOf(null, "barre", "défaut"));
    }

    @Test
    void lesAnnoncesDisentArretOuRedemarrage() {
        String a = Msg.plain(Msg.mm(RestartCountdown.DEF_ANNONCE, Msg.p("quoi", "Arrêt"), Msg.p("temps", "10 minutes"),
                Msg.p("raison", "")));
        assertEquals("⚠ Arrêt du serveur dans 10 minutes.", a);
        String r = Msg.plain(Msg.mm(RestartCountdown.DEF_ANNONCE, Msg.p("quoi", "Redémarrage"), Msg.p("temps", "1 minute"),
                Msg.p("raison", " Raison : mise à jour")));
        assertEquals("⚠ Redémarrage du serveur dans 1 minute. Raison : mise à jour", r);
        assertEquals("✔ Arrêt du serveur annulé : on continue de jouer !",
                Msg.plain(Msg.mm(RestartCountdown.DEF_ANNULE, Msg.p("quoi", "Arrêt"), Msg.p("annule", "annulé"))));
        assertEquals("Arrêt du serveur dans 4:32",
                Msg.plain(Msg.mm(RestartCountdown.DEF_BARRE, Msg.p("quoi", "Arrêt"), Msg.p("temps", RestartTime.clock(272)))));
        assertEquals("Le serveur redémarre, reviens dans une minute !", Msg.plain(Msg.mm(RestartCountdown.DEF_DEPART_REDEMARRAGE)));
        String bye = Msg.plain(Msg.mm(RestartCountdown.DEF_DEPART_ARRET));
        assertTrue(bye.startsWith("Le serveur s'arrête pour un moment.\n"), bye);
        assertFalse(bye.contains("redémarre"), "un arrêt n'est jamais annoncé comme un redémarrage : " + bye);
    }

    @Test
    void ceQuiSePasseALaFin() {
        String arret = Msg.plain(Msg.mm(RestartSubcommand.endNote(RestartCountdown.Plan.simple(RestartCountdown.End.ARRET))));
        assertTrue(arret.startsWith("À la fin : sauvegarde, départ des joueurs, puis le serveur s'arrête."), arret);
        assertTrue(arret.contains("« Arrêter » du panneau"), "Minestrator relance tout seul : le dire : " + arret);
        assertFalse(arret.contains("maintenance"), arret);
        String relance = Msg.plain(Msg.mm(RestartSubcommand.endNote(RestartCountdown.Plan.simple(RestartCountdown.End.REDEMARRAGE))));
        assertTrue(relance.contains("relance tout seul"), relance);
        String rm = Msg.plain(Msg.mm(RestartSubcommand.endNote(new RestartCountdown.Plan(RestartCountdown.End.REDEMARRAGE, 3600))));
        assertTrue(rm.contains("relance tout seul") && rm.contains("La maintenance (1 heure) est posée juste avant")
                && rm.contains("encore en maintenance"), rm);
        String m = Msg.plain(Msg.mm(RestartSubcommand.endNote(new RestartCountdown.Plan(RestartCountdown.End.MAINTENANCE, 0))));
        assertTrue(m.contains("reste allumé en maintenance") && m.contains("durée indéterminée"), m);
    }

    @Test
    void laFinChoisieSeDitDansLesAnnonces() {
        var r = RestartCountdown.Plan.simple(RestartCountdown.End.REDEMARRAGE);
        assertEquals("Redémarrage", r.quoi());
        assertEquals("annulé", r.annule());
        assertFalse(r.avecMaintenance());
        assertTrue(r.arreteLeServeur());
        var a = RestartCountdown.Plan.simple(RestartCountdown.End.ARRET);
        assertEquals("Arrêt", a.quoi());
        var m = new RestartCountdown.Plan(RestartCountdown.End.MAINTENANCE, -1);
        assertEquals(0, m.maintenance(), "maintenance sans durée : indéterminée");
        assertEquals("Maintenance", m.quoi());
        assertEquals("annulée", m.annule());
        assertFalse(m.arreteLeServeur(), "le serveur reste allumé");
        assertEquals("maintenance (durée indéterminée), le serveur reste allumé", m.decrire());
        var rm = new RestartCountdown.Plan(RestartCountdown.End.REDEMARRAGE, 1800);
        assertEquals("Maintenance et redémarrage", rm.quoi());
        assertEquals("annulés", rm.annule());
        assertEquals("redémarrage en maintenance (30 minutes)", rm.decrire());
        var am = new RestartCountdown.Plan(RestartCountdown.End.ARRET, 0);
        assertEquals("Maintenance et arrêt", am.quoi());
        assertEquals("durée indéterminée", am.dureeMaintenance());
        assertEquals(RestartCountdown.End.REDEMARRAGE, new RestartCountdown.Plan(null, -5).end());
        assertEquals(-1, new RestartCountdown.Plan(null, -5).maintenance());

        assertEquals("✔ Maintenance du serveur annulée : on continue de jouer !",
                Msg.plain(Msg.mm(RestartCountdown.DEF_ANNULE, Msg.p("quoi", m.quoi()), Msg.p("annule", m.annule()))));
        assertEquals("✔ Maintenance et redémarrage du serveur annulés : on continue de jouer !",
                Msg.plain(Msg.mm(RestartCountdown.DEF_ANNULE, Msg.p("quoi", rm.quoi()), Msg.p("annule", rm.annule()))));
        assertEquals("Maintenance du serveur dans 0:45",
                Msg.plain(Msg.mm(RestartCountdown.DEF_BARRE, Msg.p("quoi", m.quoi()), Msg.p("temps", RestartTime.clock(45)))));
        assertEquals("Maintenance et arrêt du serveur",
                Msg.plain(Msg.mm(RestartCountdown.DEF_SOUS_TITRE, Msg.p("quoi", am.quoi()))));
    }

    @Test
    void finRepousseeTantQueLeJarNeSeLitPasPuisAnnulee() {
        assertEquals(RestartCountdown.JarCheck.FINIR, RestartCountdown.decideJar(null, 0));
        assertEquals(RestartCountdown.JarCheck.FINIR, RestartCountdown.decideJar(null, 999));
        assertEquals(RestartCountdown.JarCheck.REPOUSSER, RestartCountdown.decideJar("LEQG.jar ne se lit pas", 0));
        assertEquals(RestartCountdown.JarCheck.REPOUSSER, RestartCountdown.decideJar("x",
                RestartCountdown.POSTPONE_MAX_SECONDS - RestartCountdown.POSTPONE_SECONDS));
        assertEquals(RestartCountdown.JarCheck.ANNULER, RestartCountdown.decideJar("x", RestartCountdown.POSTPONE_MAX_SECONDS));
    }
}
