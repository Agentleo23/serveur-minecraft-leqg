package fr.leqg.loupgarou;

import fr.leqg.loupgarou.coeur.Compositions;
import fr.leqg.loupgarou.coeur.Horloge;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.Role;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** loupgarou.yml livré, sa lecture tolérante, et les textes. */
class ReglagesEtTextesTest {

    private static YamlConfiguration livre() throws Exception {
        try (InputStream in = ReglagesEtTextesTest.class.getClassLoader().getResourceAsStream("loupgarou.yml")) {
            assertNotNull(in, "loupgarou.yml doit être dans les ressources");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void leFichierLivreDonneLesValeursDuPlugin() throws Exception {
        List<String> av = new ArrayList<>();
        ReglagesLG r = ReglagesLG.lire(livre(), av::add);
        assertEquals(List.of(), av);
        assertEquals(ReglagesLG.defaut().modeParDefaut(), r.modeParDefaut());
        assertEquals(ReglagesLG.defaut().lieux(), r.lieux());
        assertEquals(ReglagesLG.defaut().heures(), r.heures());
        assertEquals(Compositions.DEFAUT, r.compositions().tables(), "les compositions de loupgarou.yml sont celles du code");
        assertEquals(ReglagesLG.defaut().zoneRayon(), r.zoneRayon());
        assertEquals(1, r.absenceJours());
        assertEquals(500, r.zoneRayon());
        assertEquals(8, r.joursMax());
    }

    @Test
    void lectureTolerante() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("mode-par-defaut", "perso");
        c.set("joueurs.min", 10);
        c.set("joueurs.max", 6);
        c.set("maisons.rayon", 100);
        c.set("maisons.ecart-min", "seize");
        c.set("heures.vote", 5000);
        c.set("distance.avertir", 900);
        c.set("compositions", "non");
        List<String> av = new ArrayList<>();
        ReglagesLG r = ReglagesLG.lire(c, av::add);
        String tout = String.join("\n", av);
        assertEquals(Mode.NORMAL, r.modeParDefaut());
        assertEquals(6, r.joueursMin());
        assertEquals(32, r.lieux().rayonMaison());
        assertEquals(16, r.lieux().ecartMin());
        assertEquals(Horloge.Heures.DEFAUT, r.heures());
        assertEquals(600, r.lieux().distanceAvertir());
        assertTrue(tout.contains("loupgarou.yml : mode-par-defaut doit valoir simple, normal ou max (« perso ») : normal utilisé"), tout);
        assertTrue(tout.contains("loupgarou.yml : joueurs.min (10) est plus grand que joueurs.max (6) : 6 utilisé"), tout);
        assertTrue(tout.contains("loupgarou.yml : maisons.rayon = 100 hors limites (3 à 32) : 32 utilisé"), tout);
        assertTrue(tout.contains("loupgarou.yml : maisons.ecart-min doit être un nombre entier (« seize ») : 16 utilisé"), tout);
        assertTrue(tout.contains("loupgarou.yml : heures : les heures doivent aller en croissant"), tout);
        assertTrue(tout.contains("loupgarou.yml : compositions doit donner les modes"), tout);
        assertTrue(tout.contains("distance.avertir (900) est plus grand que distance.max (600)"), tout);
    }

    @Test
    void textesSansParenthesesDAccordNiOubli() {
        List<String> tout = new ArrayList<>(TextesLG.regles(500));
        for (Role r : Role.values()) {
            tout.addAll(TextesLG.carte(r, List.of(), true));
            tout.addAll(TextesLG.carte(r, List.of("Max"), false));
            tout.addAll(TextesLG.carte(r, List.of("Max", "Léo"), false));
        }
        tout.add(TextesLG.inscrits(1));
        tout.add(TextesLG.enAttente(2));
        for (String t : tout) {
            assertFalse(t.contains("(s)") || t.contains("(e)") || t.contains("§"), t);
        }
        assertTrue(String.join(" ", TextesLG.regles(500)).contains("500 blocs"));
        assertEquals("1 joueur inscrit", TextesLG.inscrits(1));
        assertEquals("3 joueurs inscrits", TextesLG.inscrits(3));
        assertTrue(TextesLG.enAttente(1).contains("1 objet du jeu t'attend"));
        assertTrue(TextesLG.enAttente(2).contains("2 objets du jeu t'attendent"));
        assertEquals("dans 1 seconde", TextesLG.dans(20));
        assertEquals("dans 3 minutes environ", TextesLG.dans(20 * 190));
        List<String> loup = TextesLG.carte(Role.LOUP_GAROU, List.of("Max"), true);
        assertTrue(String.join(" ", loup).contains("L'autre loup : <white>Max"), loup.toString());
        assertTrue(String.join(" ", TextesLG.carte(Role.LOUP_GAROU, List.of(), true)).contains("Tu es le seul loup"));
        assertTrue(String.join(" ", TextesLG.carte(Role.VOYANTE, List.of(), false)).contains("seulement son camp"));
        assertTrue(String.join(" ", TextesLG.carte(Role.SORCIERE, List.of(), false)).contains("Potion de vie, Potion de mort"));
    }

    @Test
    void absenceJours_bornee() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("absence-jours", 9);
        List<String> av = new ArrayList<>();
        assertEquals(5, ReglagesLG.lire(c, av::add).absenceJours());
        assertTrue(av.getFirst().contains("absence-jours"));
        c.set("absence-jours", 0);
        assertEquals(0, ReglagesLG.lire(c, w -> { }).absenceJours());
    }

    @Test
    void radioDeLaMeute_rouge_avecOuSansLePack() {
        var village = fr.leqg.loupgarou.coeur.ObjetJeu.RADIO_VILLAGE;
        var meute = fr.leqg.loupgarou.coeur.ObjetJeu.RADIO_LOUPS;
        // sans le pack : un colorant rouge ; avec : le talkie rouge (red_dye.json du pack de ressources)
        assertEquals(org.bukkit.Material.RED_DYE, ObjetsLG.materiau(meute));
        assertEquals(org.bukkit.Material.ECHO_SHARD, ObjetsLG.materiau(village));
        assertEquals("leqg:talkie_meute", ObjetsLG.modele(meute));
        assertEquals("leqg:talkie_meute_allume", ObjetsLG.modele(meute, true));
        assertEquals("leqg:talkie", ObjetsLG.modele(village));
        assertEquals("leqg:talkie_allume", ObjetsLG.modele(village, true));
        assertTrue(ObjetsLG.materiauRadio(org.bukkit.Material.RED_DYE));
        assertTrue(ObjetsLG.materiauRadio(org.bukkit.Material.ECHO_SHARD));
        assertFalse(ObjetsLG.materiauRadio(org.bukkit.Material.STICK));
        assertFalse(ObjetsLG.materiauRadio(null));
    }

    @Test
    void radiosDuJeu_villageLeJourSeulement_meutePourLesLoups() {
        assertEquals(fr.leqg.social.voice.Frequencies.CANAL_VILLAGE,
                CalqueLG.canal(fr.leqg.loupgarou.coeur.ObjetJeu.RADIO_VILLAGE, true, false));
        assertEquals(0, CalqueLG.canal(fr.leqg.loupgarou.coeur.ObjetJeu.RADIO_VILLAGE, false, true), "la nuit, le village dort");
        assertEquals(fr.leqg.social.voice.Frequencies.CANAL_MEUTE,
                CalqueLG.canal(fr.leqg.loupgarou.coeur.ObjetJeu.RADIO_LOUPS, false, true));
        assertEquals(0, CalqueLG.canal(fr.leqg.loupgarou.coeur.ObjetJeu.RADIO_LOUPS, true, false));
        assertEquals(0, CalqueLG.canal(fr.leqg.loupgarou.coeur.ObjetJeu.GRIFFES, true, true));
        assertEquals(0, CalqueLG.canal(null, true, true));
    }

    @Test
    void texteDePause() {
        assertTrue(TextesLG.enPause("manuelle", "Bea").contains("mise en pause"));
        assertTrue(TextesLG.enPause("redemarrage", "Bea").contains("redémarrage"));
        assertTrue(TextesLG.enPause(null, "Bea").contains("/lg reprendre"));
    }
}
