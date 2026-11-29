package fr.leqg.survie;

import fr.leqg.core.Msg;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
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

/** survie.yml : le fichier livré, ses valeurs par défaut dans le code, et la lecture tolérante. */
class SurvieSettingsTest {

    private static YamlConfiguration embedded;

    @BeforeAll
    static void load() throws Exception {
        try (InputStream in = SurvieSettingsTest.class.getClassLoader().getResourceAsStream("survie.yml")) {
            assertNotNull(in, "survie.yml doit être dans les ressources du plugin");
            embedded = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static SurvieSettings read(String yaml, List<String> warnings) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        return SurvieSettings.from(y, warnings::add);
    }

    @Test
    void fichierLivreSansAvertissementEtIdentiqueAuxValeursDuCode() {
        List<String> warnings = new ArrayList<>();
        SurvieSettings s = SurvieSettings.from(embedded, warnings::add);
        assertEquals(List.of(), warnings);
        assertEquals(SurvieSettings.defaults(), s, "les valeurs de secours du code doivent être celles de survie.yml");
        assertTrue(s.automaticWorlds());
        assertEquals(100, s.sleepPercentage());
        assertEquals(5, s.sidebar().periodTicks());
        assertTrue(s.sidebar().enabled() && s.tabList().enabled() && s.welcome().enabled());
        assertEquals(70, s.welcome().delayTicks());
    }

    @Test
    void fichierVideDonneLesValeursParDefaut() {
        List<String> warnings = new ArrayList<>();
        assertEquals(SurvieSettings.defaults(), SurvieSettings.from(new MemoryConfiguration(), warnings::add));
        assertEquals(List.of(), warnings);
    }

    @Test
    void textesEnFrancaisSansBaliseOublieeNiAccordALAncienne() {
        SurvieSettings s = SurvieSettings.defaults();
        List<String> all = new ArrayList<>(s.sidebar().lines());
        all.add(s.sidebar().title());
        all.addAll(s.tabList().header());
        all.addAll(s.tabList().footer());
        all.addAll(s.welcome().firstTime());
        all.addAll(s.welcome().back());
        for (String t : all) {
            String plain = Msg.plain(Msg.mm(t, Msg.p("joueur", "Alex"), Msg.p("prefixe", "!"), Msg.p("rayon", "48"),
                    Msg.p("joueurs", "3 joueurs"), Msg.p("en-ligne", 3), Msg.p("max", 20), Msg.p("x", 1), Msg.p("y", 2),
                    Msg.p("z", 3), Msg.p("direction", "Nord"), Msg.p("dir", "N"), Msg.p("biome", "Plaines"), Msg.p("jour", 4)));
            assertFalse(plain.contains("<") || plain.contains(">"), "balise non remplacée : " + plain);
            assertFalse(plain.matches("(?s).*\\((e|s|x)\\).*"), "accord à l'ancienne : " + plain);
            assertFalse(plain.contains("Brume") || plain.contains("Sanctuaire") || plain.contains("Éveillé"), plain);
        }
        // l'accueil explique comment parler (proximité, « ! », talkie-walkie) et /hud
        String first = String.join(" ", s.welcome().firstTime());
        assertTrue(first.contains("proximité") && first.contains("<prefixe>") && first.contains("talkie-walkie")
                && first.contains("/hud"), first);
        // … et sa recette (celle de voix.yml : un bâton au-dessus d'une planche), plus l'ancienne
        assertTrue(first.contains("un bâton au-dessus d’une planche"), first);
        assertFalse(first.contains("établi") || first.contains("paratonnerre"), first);
        assertTrue(String.join(" ", s.welcome().back()).contains("Bon retour"));
    }

    @Test
    void mauvaisesValeursSignaleesAvecLaCle() throws Exception {
        List<String> warnings = new ArrayList<>();
        SurvieSettings s = read("""
                mondes: [world, World, "  ", world_nether]
                tableau:
                  actif: peut-etre
                  periode-ticks: 1
                  titre: [pas, un, texte]
                  lignes: "une seule ligne"
                liste-des-joueurs:
                  actif: non
                  entete: 12
                accueil:
                  delai-ticks: beaucoup
                sommeil:
                  pourcentage: 150
                """, warnings);
        String all = String.join("\n", warnings);
        assertEquals(List.of("world", "world_nether"), s.worlds());
        assertTrue(all.contains("survie.yml : mondes : « World » est en double"), all);
        assertTrue(s.sidebar().enabled());
        assertTrue(all.contains("survie.yml : tableau.actif doit valoir true ou false (« peut-etre »)"), all);
        assertEquals(5, s.sidebar().periodTicks());
        assertTrue(all.contains("survie.yml : tableau.periode-ticks = 1 hors limites (5 à 100) : 5 utilisé"), all);
        assertEquals(SurvieSettings.DEF_TITLE, s.sidebar().title());
        assertTrue(all.contains("survie.yml : tableau.titre doit être un texte"), all);
        assertEquals(List.of("une seule ligne"), s.sidebar().lines());
        assertTrue(all.contains("survie.yml : tableau.lignes : une liste est attendue"), all);
        assertFalse(s.tabList().enabled()); // « non » est compris
        assertEquals(SurvieSettings.DEF_HEADER, s.tabList().header());
        assertEquals(SurvieSettings.DEFAULT_WELCOME_DELAY, s.welcome().delayTicks());
        assertTrue(all.contains("survie.yml : accueil.delai-ticks doit être un nombre entier (« beaucoup »)"), all);
        assertEquals(100, s.sleepPercentage());
        assertTrue(all.contains("survie.yml : sommeil.pourcentage = 150 hors limites (-1 à 100) : 100 utilisé"), all);
        for (String w : warnings) {
            assertTrue(w.startsWith("survie.yml : "), w);
            assertFalse(w.contains("(s)") || w.contains("(e)"), w);
        }
    }

    @Test
    void sommeilLaisseAuMondeAvecMoinsUn() throws Exception {
        List<String> warnings = new ArrayList<>();
        assertEquals(-1, read("sommeil:\n  pourcentage: -1\n", warnings).sleepPercentage());
        assertEquals(0, read("sommeil:\n  pourcentage: 0\n", warnings).sleepPercentage());
        assertEquals(List.of(), warnings);
    }

    @Test
    void tropDeLignesPourLeTableau() throws Exception {
        StringBuilder sb = new StringBuilder("tableau:\n  lignes:\n");
        for (int i = 0; i < 20; i++) {
            sb.append("    - \"ligne ").append(i).append("\"\n");
        }
        List<String> warnings = new ArrayList<>();
        SurvieSettings s = read(sb.toString(), warnings);
        assertEquals(SurvieSettings.MAX_LINES, s.sidebar().lines().size());
        assertTrue(warnings.getFirst().contains("20 lignes, Minecraft n'en affiche que 15"), warnings.toString());
    }

    @Test
    void elementsDeListeQuiNeSontPasDesTextes() throws Exception {
        List<String> warnings = new ArrayList<>();
        SurvieSettings s = read("""
                accueil:
                  retour:
                    - "Salut <joueur>"
                    - 42
                    - { a: b }
                """, warnings);
        assertEquals(List.of("Salut <joueur>", "42"), s.welcome().back());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().startsWith("survie.yml : accueil.retour : élément ignoré"), warnings.toString());
    }
}
