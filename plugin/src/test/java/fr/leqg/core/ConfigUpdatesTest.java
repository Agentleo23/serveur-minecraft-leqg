package fr.leqg.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mise à jour automatique des fichiers de configuration jamais modifiés : chaque cas de la décision, sur un vrai
 * dossier temporaire (installation neuve, fichier identique, ancienne version jamais modifiée, fichier modifié, sans
 * suivi, version du plugin changée ou non, suivi illisible ou abîmé, écriture impossible).
 */
class ConfigUpdatesTest {

    private static final byte[] V1 = "# v1\nmessage: \"Rien n'est enregistré.\"\n".getBytes(StandardCharsets.UTF_8);
    private static final byte[] V2 = "# v2\nmessage: \"Le vocal n'est jamais enregistré.\"\n".getBytes(StandardCharsets.UTF_8);
    private static final byte[] MINE = "# v1\nmessage: \"Mon texte à moi.\"\n".getBytes(StandardCharsets.UTF_8);
    private static final String NAME = "chat.yml";

    @TempDir
    Path dir;
    private final List<String> logs = new ArrayList<>();
    private Logger logger;

    @BeforeEach
    void logger() {
        logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.ALL);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                logs.add(r.getLevel().getName() + " " + r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }

    private ConfigUpdates updates() {
        return updates(Map.of());
    }

    private ConfigUpdates updates(Map<String, Set<String>> published) {
        return new ConfigUpdates(dir.toFile(), logger, "plugins/LEQG", published,
                () -> LocalDateTime.of(2026, 11, 28, 14, 5, 12));
    }

    private Path file(String name) {
        return dir.resolve(name);
    }

    private void write(String name, byte[] content) throws Exception {
        Files.createDirectories(file(name).getParent());
        Files.write(file(name), content);
    }

    private byte[] read(String name) throws Exception {
        return Files.readAllBytes(file(name));
    }

    private void record(String name, byte[] version) throws Exception {
        write(ConfigUpdates.RECORD_FILE, ConfigUpdates.formatRecord(Map.of(name, ConfigUpdates.sha256(version)))
                .getBytes(StandardCharsets.UTF_8));
    }

    private Map<String, String> recorded() throws Exception {
        return ConfigUpdates.parseRecord(Files.readAllLines(file(ConfigUpdates.RECORD_FILE)));
    }

    private long count(String level) {
        return logs.stream().filter(l -> l.startsWith(level + " ")).count();
    }

    // ── décision pure ──

    @Test
    void decisionSelonLesEmpreintes() {
        Set<String> none = Set.of();
        assertEquals(ConfigUpdates.Decision.UP_TO_DATE, ConfigUpdates.decide("b", "b", null, none));
        assertEquals(ConfigUpdates.Decision.UP_TO_DATE, ConfigUpdates.decide("b", "b", "a", none));
        assertEquals(ConfigUpdates.Decision.UPDATE, ConfigUpdates.decide("a", "b", "a", none), "version notée, jamais modifié");
        assertEquals(ConfigUpdates.Decision.EDITED, ConfigUpdates.decide("x", "b", "b", none), "modifié sur la version actuelle");
        assertEquals(ConfigUpdates.Decision.EDITED_NEWER, ConfigUpdates.decide("x", "b", "a", none), "modifié, plugin plus récent");
        assertEquals(ConfigUpdates.Decision.UNTRACKED, ConfigUpdates.decide("x", "b", null, none), "sans suivi, inconnu");
        assertEquals(ConfigUpdates.Decision.UPDATE, ConfigUpdates.decide("a", "b", null, Set.of("a")), "sans suivi, version publiée");
        // avec un suivi, les versions publiées ne comptent plus : un ancien fichier remis par l'admin est respecté
        assertEquals(ConfigUpdates.Decision.EDITED, ConfigUpdates.decide("a", "b", "b", Set.of("a")));
    }

    @Test
    void jamaisDataYmlNiUnNomBizarre() throws Exception {
        assertFalse(ConfigUpdates.isConfigName("data.yml"));
        assertFalse(ConfigUpdates.isConfigName("plugin.yml"));
        assertFalse(ConfigUpdates.isConfigName("../chat.yml"));
        assertFalse(ConfigUpdates.isConfigName("modeles/chat.yml"));
        assertFalse(ConfigUpdates.isConfigName("data.yml.bak"));
        assertTrue(ConfigUpdates.isConfigName("survie.yml"));
        write("data.yml", V1);
        record("data.yml", V1);
        ConfigUpdates.Result r = updates().check("data.yml", V1, V2, true);
        assertEquals(ConfigUpdates.State.NO_TRACKING, r.state());
        assertArrayEquals(V1, read("data.yml"));
        assertFalse(Files.exists(dir.resolve(ConfigUpdates.OLD_DIR)));
    }

    // ── installation neuve, fichier identique ──

    @Test
    void installationNeuveNoteLaVersion() throws Exception {
        write(NAME, V2); // ce que ConfigFiles vient de recréer depuis le jar
        ConfigUpdates.Result r = updates().created(NAME, V2);
        assertEquals(ConfigUpdates.State.CREATED, r.state());
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
        assertNull(ConfigUpdates.describe(r));
        assertFalse(Files.exists(dir.resolve(ConfigUpdates.OLD_DIR)));
        assertFalse(Files.exists(dir.resolve(ConfigUpdates.MODEL_DIR)));
        assertTrue(logs.isEmpty(), logs.toString());
    }

    @Test
    void fichierIdentiqueEstNoteEtRienNeBouge() throws Exception {
        write(NAME, V2);
        ConfigUpdates u = updates();
        assertEquals(ConfigUpdates.State.UP_TO_DATE, u.check(NAME, V2, V2, true).state());
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
        File rec = file(ConfigUpdates.RECORD_FILE).toFile();
        assertTrue(rec.setLastModified(1_000_000_000_000L));
        // redémarrage suivant, version du plugin inchangée : rien n'est réécrit
        assertEquals(ConfigUpdates.State.UP_TO_DATE, updates().check(NAME, V2, V2, true).state());
        assertEquals(1_000_000_000_000L, rec.lastModified());
        assertArrayEquals(V2, read(NAME));
        assertTrue(logs.isEmpty(), logs.toString());
    }

    // ── ancienne version jamais modifiée ──

    @Test
    void ancienneVersionJamaisModifieeEstMiseAJour() throws Exception {
        write(NAME, V1);
        record(NAME, V1);
        ConfigUpdates.Result r = updates().check(NAME, V1, V2, true);
        assertEquals(ConfigUpdates.State.UPDATED, r.state());
        assertArrayEquals(V2, read(NAME));
        assertEquals("plugins/LEQG/anciens/chat-20261128-140512.yml", r.path());
        assertArrayEquals(V1, read("anciens/chat-20261128-140512.yml"));
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
        assertEquals(1, count("INFO"), logs.toString());
        assertTrue(logs.getFirst().contains("chat.yml mis à jour avec la nouvelle version du plugin"), logs.toString());
        assertTrue(logs.getFirst().contains("plugins/LEQG/anciens/chat-20261128-140512.yml"), logs.toString());
        assertFalse(Files.exists(dir.resolve("chat.yml.tmp")));
        // deuxième redémarrage : plus rien à faire
        ConfigUpdates.Result again = updates().check(NAME, read(NAME), V2, true);
        assertEquals(ConfigUpdates.State.UP_TO_DATE, again.state());
        try (var files = Files.list(dir.resolve(ConfigUpdates.OLD_DIR))) {
            assertEquals(1, files.count());
        }
        assertEquals(1, logs.size(), logs.toString());
    }

    @Test
    void deuxMisesAJourLaMemeSecondeGardentLesDeuxCopies() throws Exception {
        write(NAME, V1);
        record(NAME, V1);
        updates().check(NAME, V1, V2, true);
        byte[] v3 = "# v3\n".getBytes(StandardCharsets.UTF_8);
        ConfigUpdates.Result r = updates().check(NAME, V2, v3, true);
        assertEquals(ConfigUpdates.State.UPDATED, r.state());
        assertEquals("plugins/LEQG/anciens/chat-20261128-140512-2.yml", r.path());
        assertArrayEquals(V1, read("anciens/chat-20261128-140512.yml"));
        assertArrayEquals(V2, read("anciens/chat-20261128-140512-2.yml"));
    }

    @Test
    void sansSuiviUneVersionPublieeEstMiseAJour() throws Exception {
        write(NAME, V1);
        ConfigUpdates.Result r = updates(Map.of(NAME, Set.of(ConfigUpdates.sha256(V1)))).check(NAME, V1, V2, true);
        assertEquals(ConfigUpdates.State.UPDATED, r.state());
        assertArrayEquals(V2, read(NAME));
        assertArrayEquals(V1, read("anciens/chat-20261128-140512.yml"));
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
    }

    @Test
    void unFichierLuEnWindows1252NestJamaisRemplace() throws Exception {
        write(NAME, V1);
        record(NAME, V1);
        ConfigUpdates.Result r = updates().check(NAME, V1, V2, false);
        assertEquals(ConfigUpdates.State.UNTRACKED, r.state());
        assertArrayEquals(V1, read(NAME));
    }

    // ── fichier modifié par l'admin ──

    @Test
    void fichierModifieSurLaVersionActuelleNestPasTouche() throws Exception {
        write(NAME, MINE);
        record(NAME, V2);
        ConfigUpdates.Result r = updates().check(NAME, MINE, V2, true);
        assertEquals(ConfigUpdates.State.EDITED, r.state());
        assertArrayEquals(MINE, read(NAME));
        assertEquals("plugins/LEQG/modeles/chat.yml", r.path());
        assertArrayEquals(V2, read("modeles/chat.yml"));
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
        assertTrue(logs.isEmpty(), "rien dans la console pour un fichier modifié à jour : " + logs);
        String text = ConfigUpdates.describe(r);
        assertTrue(text.startsWith("chat.yml modifié par toi : le plugin n'y touche jamais"), text);
    }

    @Test
    void fichierModifieEtNouvelleVersionAvertitUneSeuleFois() throws Exception {
        write(NAME, MINE);
        record(NAME, V1);
        ConfigUpdates u = updates();
        ConfigUpdates.Result r = u.check(NAME, MINE, V2, true);
        assertEquals(ConfigUpdates.State.EDITED_NEWER, r.state());
        assertArrayEquals(MINE, read(NAME));
        assertArrayEquals(V2, read("modeles/chat.yml"));
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V1)), recorded(), "la version d'origine reste notée");
        assertEquals(1, count("WARNING"), logs.toString());
        String warning = logs.getFirst();
        assertTrue(warning.contains("chat.yml : tu l'as modifié"), warning);
        assertTrue(warning.contains("plus récente (modèle : plugins/LEQG/modeles/chat.yml)"), warning);
        assertTrue(warning.contains("supprime chat.yml (ou remplace-le par le modèle), tape /leqg reload"), warning);
        // /leqg reload : même situation, pas de deuxième ligne dans la console
        assertEquals(ConfigUpdates.State.EDITED_NEWER, u.check(NAME, MINE, V2, true).state());
        assertEquals(1, logs.size(), logs.toString());
    }

    @Test
    void adopterLaNouvelleVersionEnRemplacantParLeModele() throws Exception {
        write(NAME, MINE);
        record(NAME, V1);
        ConfigUpdates u = updates();
        u.check(NAME, MINE, V2, true);
        // l'admin copie le modèle à la place de son fichier puis /leqg reload
        write(NAME, read("modeles/chat.yml"));
        assertEquals(ConfigUpdates.State.UP_TO_DATE, u.check(NAME, read(NAME), V2, true).state());
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
        assertFalse(Files.exists(dir.resolve("modeles/chat.yml")), "le modèle identique ne sert plus");
        // puis refait ses changements : modifié sur la version actuelle, plus d'avertissement
        assertEquals(ConfigUpdates.State.EDITED, u.check(NAME, MINE, V2, true).state());
    }

    @Test
    void adopterEnSupprimantLeFichier() throws Exception {
        write(NAME, MINE);
        record(NAME, V1);
        ConfigUpdates u = updates();
        u.check(NAME, MINE, V2, true);
        Files.delete(file(NAME));
        write(NAME, V2); // ConfigFiles le recrée depuis le jar
        assertEquals(ConfigUpdates.State.CREATED, u.created(NAME, V2).state());
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
        assertFalse(Files.exists(dir.resolve("modeles/chat.yml")));
    }

    @Test
    void leModeleSuitLaVersionDuPlugin() throws Exception {
        write(NAME, MINE);
        record(NAME, V1);
        updates().check(NAME, MINE, V1, true);
        assertArrayEquals(V1, read("modeles/chat.yml"));
        updates().check(NAME, MINE, V2, true); // pack suivant
        assertArrayEquals(V2, read("modeles/chat.yml"));
        assertArrayEquals(MINE, read(NAME));
    }

    // ── sans suivi (fichiers créés avant ce mécanisme) ──

    @Test
    void sansSuiviUnFichierModifieRecoitUneNotePlusDouce() throws Exception {
        write(NAME, MINE);
        ConfigUpdates.Result r = updates(Map.of(NAME, Set.of(ConfigUpdates.sha256(V1)))).check(NAME, MINE, V2, true);
        assertEquals(ConfigUpdates.State.UNTRACKED, r.state());
        assertArrayEquals(MINE, read(NAME));
        assertArrayEquals(V2, read("modeles/chat.yml"));
        assertEquals(0, count("WARNING"), logs.toString());
        assertEquals(1, count("INFO"), logs.toString());
        String text = ConfigUpdates.describe(r);
        assertTrue(text.contains("impossible de savoir s'il a les dernières corrections"), text);
        assertTrue(text.contains("modèle : plugins/LEQG/modeles/chat.yml"), text);
        assertFalse(Files.exists(file(ConfigUpdates.RECORD_FILE)), "rien à noter pour un fichier dont on ignore l'origine");
    }

    @Test
    void sansSuiviUnFichierIdentiqueEstNote() throws Exception {
        write(NAME, V2);
        assertEquals(ConfigUpdates.State.UP_TO_DATE, updates().check(NAME, V2, V2, true).state());
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V2)), recorded());
    }

    // ── erreurs : on retombe sur l'ancien comportement (rien n'est remplacé) ──

    @Test
    void suiviAbimeRienNestRemplace() throws Exception {
        write(NAME, V1);
        byte[] broken = "chat.yml: pas-une-empreinte\n".getBytes(StandardCharsets.UTF_8);
        write(ConfigUpdates.RECORD_FILE, broken);
        ConfigUpdates u = updates(Map.of(NAME, Set.of(ConfigUpdates.sha256(V1))));
        ConfigUpdates.Result r = u.check(NAME, V1, V2, true);
        assertEquals(ConfigUpdates.State.NO_TRACKING, r.state());
        assertArrayEquals(V1, read(NAME), "même une version publiée n'est pas remplacée");
        assertArrayEquals(broken, read(ConfigUpdates.RECORD_FILE), "le suivi abîmé est laissé tel quel");
        assertEquals("ligne 1 abîmée", u.recordProblem());
        assertEquals(1, count("WARNING"), logs.toString());
        assertTrue(logs.getFirst().contains("Supprime-le puis tape /leqg reload"), logs.toString());
        assertEquals(ConfigUpdates.State.NO_TRACKING, u.created("voix.yml", V2).state());
        assertEquals(1, logs.size(), "un seul avertissement : " + logs);
        // l'admin supprime le suivi abîmé : tout repart
        Files.delete(file(ConfigUpdates.RECORD_FILE));
        assertEquals(ConfigUpdates.State.UPDATED, u.check(NAME, V1, V2, true).state());
        assertNull(u.recordProblem());
    }

    @Test
    void suiviIllisible() throws Exception {
        write(NAME, V1);
        Files.createDirectories(file(ConfigUpdates.RECORD_FILE)); // un dossier à la place du fichier
        ConfigUpdates u = updates();
        assertEquals(ConfigUpdates.State.NO_TRACKING, u.check(NAME, V1, V2, true).state());
        assertArrayEquals(V1, read(NAME));
        assertNotNull(u.recordProblem());
        assertTrue(ConfigUpdates.recordProblemText(u.recordProblem()).startsWith("suivi-des-modeles.txt illisible ("));
    }

    @Test
    void suiviEcritSousWindowsToujoursLisible() {
        String hash = ConfigUpdates.sha256(V2);
        Map<String, String> m = ConfigUpdates.parseRecord(List.of("﻿# en-tête\r", "", "chat.yml : " + hash.toUpperCase() + "\r"));
        assertEquals(Map.of(NAME, hash), m);
        assertThrows(IllegalArgumentException.class, () -> ConfigUpdates.parseRecord(List.of("chat.yml: " + hash, "n'importe quoi")));
        Map<String, String> two = new HashMap<>(Map.of("voix.yml", hash, NAME, ConfigUpdates.sha256(V1)));
        assertEquals(two, ConfigUpdates.parseRecord(List.of(ConfigUpdates.formatRecord(two).split("\n"))));
    }

    @Test
    void miseAJourImpossibleLaisseLeFichierTelQuel() throws Exception {
        write(NAME, V1);
        record(NAME, V1);
        write(ConfigUpdates.OLD_DIR, "un fichier, pas un dossier".getBytes(StandardCharsets.UTF_8));
        ConfigUpdates u = updates();
        ConfigUpdates.Result r = u.check(NAME, V1, V2, true);
        assertEquals(ConfigUpdates.State.UPDATE_FAILED, r.state());
        assertArrayEquals(V1, read(NAME));
        assertEquals(Map.of(NAME, ConfigUpdates.sha256(V1)), recorded(), "rien n'est noté : on réessaiera");
        assertEquals(1, count("WARNING"), logs.toString());
        assertTrue(ConfigUpdates.describe(r).contains("supprime chat.yml puis tape /leqg reload"), ConfigUpdates.describe(r));
        u.check(NAME, V1, V2, true);
        assertEquals(1, logs.size(), "pas de deuxième avertissement à /leqg reload : " + logs);
    }

    // ── textes ──

    @Test
    void textesSansParenthesesDAccord() {
        for (ConfigUpdates.State s : ConfigUpdates.State.values()) {
            String t = ConfigUpdates.describe(new ConfigUpdates.Result("survie.yml", s, "plugins/LEQG/modeles/survie.yml", "IOException"));
            if (t != null) {
                assertFalse(t.contains("(s)") || t.contains("(e)") || t.contains("§"), t);
                assertTrue(t.startsWith("survie.yml"), t);
            }
        }
        String noModel = ConfigUpdates.describe(new ConfigUpdates.Result("survie.yml", ConfigUpdates.State.EDITED_NEWER, null,
                "AccessDeniedException"));
        assertTrue(noModel.contains("modèle non écrit : AccessDeniedException"), noModel);
    }

    // ── les vrais fichiers du plugin ──

    @Test
    void lesFichiersDuPluginSontSuivisEtLesVersionsPublieesBienFormees() throws Exception {
        // les fichiers que le plugin livre (survie.yml, minijeux.yml et loupgarou.yml sont nés avec le suivi : ils n'ont
        // pas de version publiée avant lui ; minijeux.yml arrive avec la 2.2.0, loupgarou.yml avec la 2.4.0,
        // moderation.yml avec la 2.4.1, discord.yml avec la 2.5.0)
        List<String> shipped = List.of("chat.yml", "config.yml", "discord.yml", "loupgarou.yml", "minijeux.yml",
                "moderation.yml", "survie.yml", "voix.yml");
        for (String f : shipped) {
            assertTrue(ConfigUpdates.isConfigName(f), f);
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(f)) {
                assertNotNull(in, "fichier du plugin absent : " + f);
            }
        }
        // les versions des packs publiés : seulement les fichiers encore livrés (ceux de « La Brume » en sont retirés)
        assertEquals(Set.of("chat.yml", "config.yml", "discord.yml", "minijeux.yml", "survie.yml", "voix.yml"),
                PublishedConfigs.HASHES.keySet());
        for (String f : PublishedConfigs.HASHES.keySet()) {
            assertTrue(shipped.contains(f), "version publiée d'un fichier qui n'est plus livré : " + f);
            for (String h : PublishedConfigs.HASHES.get(f)) {
                assertTrue(h.matches("[0-9a-f]{64}"), f + " : " + h);
            }
        }
        for (String gone : List.of("brume.yml", "chapitres.yml", "coffres.yml", "evenements.yml", "marchand.yml",
                "pnj.yml", "quetes.yml")) {
            assertNull(getClass().getClassLoader().getResource(gone), "plus livré : " + gone);
        }
        // chat.yml du pack 83a521b (message de transparence « Rien n'est enregistré ») : mis à jour sans suivi
        assertTrue(PublishedConfigs.HASHES.get("chat.yml")
                .contains("eb0a9ac7bef4b0bfb8220cc1c406314bd556b90feefb231234027c119d218653"));
        // aucune version publiée n'est celle que le plugin livre aujourd'hui (sinon elle serait « à jour » de toute façon)
        for (String f : PublishedConfigs.HASHES.keySet()) {
            assertFalse(PublishedConfigs.HASHES.get(f).contains(ConfigUpdates.sha256(shipped(f))), f);
        }
    }

    // ── les vraies mises à jour 2.0.0 → 2.1.0 et 2.0.1 → 2.1.0 (fichiers des packs publiés) ──

    /** Fichier livré par un pack déjà publié, gardé tel quel dans les ressources de test (publies/<version>/). */
    private static byte[] published(String version, String name) throws Exception {
        try (InputStream in = ConfigUpdatesTest.class.getClassLoader().getResourceAsStream("publies/" + version + "/" + name)) {
            assertNotNull(in, "copie de test absente : publies/" + version + "/" + name);
            return in.readAllBytes();
        }
    }

    /** Fichier livré par ce plugin. */
    private static byte[] shipped(String name) throws Exception {
        try (InputStream in = ConfigUpdatesTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, "fichier du plugin absent : " + name);
            return in.readAllBytes();
        }
    }

    @Test
    void miseAJourDepuisLa200_voixEtSurvieJamaisModifiesSontRemplaces() throws Exception {
        assertUpdatedFrom("2.0.0", List.of("voix.yml", "survie.yml"));
    }

    @Test
    void miseAJourDepuisLa201_voixSurvieEtConfigJamaisModifiesSontRemplaces() throws Exception {
        // la 2.1.0 : grésillement de la radio (voix.yml), pack de ressources (config.yml), accueil (survie.yml)
        assertUpdatedFrom("2.0.1", List.of("voix.yml", "survie.yml", "config.yml"));
        assertTrue(new String(shipped("voix.yml"), StandardCharsets.UTF_8).contains("gresillement:"));
        assertTrue(new String(shipped("config.yml"), StandardCharsets.UTF_8).contains("pack-de-ressources:"));
    }

    @Test
    void miseAJourDepuisLa220_voixJamaisModifieEstRemplace() throws Exception {
        // la 2.2.1 : vrais sons de talkie-walkie (radio.sons), grésillement coupé, clics de l'émetteur plus discrets
        assertUpdatedFrom("2.2.0", List.of("voix.yml"));
        String old = new String(published("2.2.0", "voix.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("voix.yml"), StandardCharsets.UTF_8);
        assertTrue(old.contains("volume: 0.35") && !old.contains("  sons:"), "la 2.2.0 : grésillement à 0.35");
        assertTrue(now.contains("  sons:") && now.contains("volume: 0.18") && now.contains("clic-emetteur-fin:"));
    }

    @Test
    void miseAJourDepuisLa220_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.3.0 ajoute le BedWars et le Build Battle (jeux.bedwars, jeux.buildbattle) dans minijeux.yml ;
        // la 2.2.1 livrait le même minijeux.yml que la 2.2.0
        assertUpdatedFrom("2.2.0", List.of("minijeux.yml"));
        assertTrue(new String(shipped("minijeux.yml"), StandardCharsets.UTF_8).contains("bedwars:"));
        assertTrue(new String(shipped("minijeux.yml"), StandardCharsets.UTF_8).contains("buildbattle:"));
        assertFalse(new String(published("2.2.0", "minijeux.yml"), StandardCharsets.UTF_8).contains("buildbattle:"));
    }

    @Test
    void miseAJourDepuisLa240_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.4.1 : plusieurs cartes de BedWars (carte, grande-carte-a-partir-de, vote-de-la-carte), 16 joueurs au plus ;
        // les 2.3.0, 2.3.1 et 2.4.0 livraient le même minijeux.yml
        assertUpdatedFrom("2.4.0", List.of("minijeux.yml"));
        String old = new String(published("2.4.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertTrue(old.contains("joueurs-max: 6") && !old.contains("carte: auto"));
        assertTrue(now.contains("carte: auto") && now.contains("grande-carte-a-partir-de: 7")
                && now.contains("vote-de-la-carte: true") && now.contains("joueurs-max: 16"));
    }

    @Test
    void miseAJourDepuisLa2131_configJamaisModifieEstRemplace() throws Exception {
        // la 2.13.2 : la mise à jour automatique (section « maj ») ; config.yml n'avait pas changé depuis la 2.5.3
        assertUpdatedFrom("2.13.1", List.of("config.yml"));
        String old = new String(published("2.13.1", "config.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("config.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("\nmaj:\n"));
        assertTrue(now.contains("\nmaj:\n  # true") && now.contains("  auto: true\n")
                && now.contains("verifier-toutes-les-heures: 3") && now.contains("redemarrer: \"\"")
                && now.contains("heure-nuit: 5") && now.contains(fr.leqg.core.maj.ReglagesMaj.URL_DEFAUT));
        assertTrue(old.contains("leqg-ressources-7322700884e6.zip"), "la 2.13.1 annonçait déjà le pack 7322700884e6");
    }

    @Test
    void miseAJourDepuisLa2170_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.18.0 : Manhunt (jeux.manhunt)
        assertUpdatedFrom("2.17.0", List.of("minijeux.yml"));
        String old = new String(published("2.17.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("manhunt:"));
        assertTrue(old.contains("\n  parkour:\n"), "la 2.17.0 avait déjà le Parkour");
        assertTrue(now.contains("\n  manhunt:\n") && now.contains("avance-secondes: 25")
                && now.contains("temps-limite-minutes: 90") && now.contains("parties-en-meme-temps: 1"));
    }

    @Test
    void miseAJourDepuisLa2160_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.17.0 : Parkour et Dropper (jeux.parkour)
        assertUpdatedFrom("2.16.0", List.of("minijeux.yml"));
        String old = new String(published("2.16.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("parkour:"));
        assertTrue(old.contains("\n  lemur:\n"), "la 2.16.0 avait déjà Le Mur");
        assertTrue(now.contains("\n  parkour:\n") && now.contains("temps-parkour-secondes: 300")
                && now.contains("fin-apres-le-premier-secondes: 60") && now.contains("autres-caches: false"));
    }

    @Test
    void miseAJourDepuisLa2150_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.16.0 : Le Mur (jeux.lemur)
        assertUpdatedFrom("2.15.0", List.of("minijeux.yml"));
        String old = new String(published("2.15.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("lemur:"));
        assertTrue(old.contains("\n  deathrun:\n"), "la 2.15.0 avait déjà le Death Run");
        assertTrue(now.contains("\n  lemur:\n") && now.contains("vagues: 20")
                && now.contains("moins-de-places-des-la-vague: 6") && now.contains("apercu-au-sol: true"));
    }

    @Test
    void miseAJourDepuisLa2140_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.15.0 : le Death Run (jeux.deathrun)
        assertUpdatedFrom("2.14.0", List.of("minijeux.yml"));
        String old = new String(published("2.14.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("deathrun:"));
        assertTrue(old.contains("\n  defense:\n"), "la 2.14.0 avait déjà la Défense du QG");
        assertTrue(now.contains("\n  deathrun:\n") && now.contains("duree-manche-secondes: 300")
                && now.contains("recharge-pourcent: 100") && now.contains("pieges-tout-seuls: true"));
    }

    @Test
    void miseAJourDepuisLa2132_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.14.0 : la Défense du QG (jeux.defense)
        assertUpdatedFrom("2.13.2", List.of("minijeux.yml"));
        String old = new String(published("2.13.2", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("defense:"));
        assertTrue(old.contains("\n  drapeau:\n"), "la 2.13.2 avait déjà la Capture du drapeau");
        assertTrue(now.contains("\n  defense:\n") && now.contains("vie-du-coeur: 100")
                && now.contains("a-terre-secondes: 30") && now.contains("prix-des-portes: 100"));
    }

    @Test
    void miseAJourDepuisLa2120_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.13.0 : la Capture du drapeau (jeux.drapeau)
        assertUpdatedFrom("2.12.0", List.of("minijeux.yml"));
        String old = new String(published("2.12.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("drapeau:"));
        assertTrue(old.contains("\n  dessine:\n"), "la 2.12.0 avait déjà le Dessine et devine");
        assertTrue(now.contains("\n  drapeau:\n") && now.contains("retour-drapeau-secondes: 25")
                && now.contains("mort-subite-minutes: 3") && now.contains("reapparition-porteur-secondes: 8"));
    }

    @Test
    void miseAJourDepuisLa2110_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.12.0 : le Dessine et devine (jeux.dessine)
        assertUpdatedFrom("2.11.0", List.of("minijeux.yml"));
        String old = new String(published("2.11.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("dessine:"));
        assertTrue(old.contains("\n  skywars:\n"), "la 2.11.0 avait déjà le Sky Wars");
        assertTrue(now.contains("\n  dessine:\n") && now.contains("dessin-secondes: 80")
                && now.contains("vocal-des-devineurs: true") && now.contains("        - creeper\n"));
    }

    @Test
    void miseAJourDepuisLa2100_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.11.0 : le Sky Wars (jeux.skywars)
        assertUpdatedFrom("2.10.0", List.of("minijeux.yml"));
        String old = new String(published("2.10.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("skywars:"));
        assertTrue(old.contains("\n  cachecache:\n"), "la 2.10.0 avait déjà le Cache-cache");
        assertTrue(now.contains("\n  skywars:\n") && now.contains("remplissage-secondes: 210")
                && now.contains("bordure-secondes: 360") && now.contains("joueurs-par-equipe: 1"));
    }

    @Test
    void miseAJourDepuisLa290_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.10.0 : le Cache-cache déguisé (jeux.cachecache)
        assertUpdatedFrom("2.9.0", List.of("minijeux.yml"));
        String old = new String(published("2.9.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("cachecache:"));
        assertTrue(old.contains("\n  blockparty:\n"), "la 2.9.0 avait déjà le Block Party");
        assertTrue(now.contains("\n  cachecache:\n") && now.contains("temps-pour-se-cacher-secondes: 40")
                && now.contains("coups-pour-trouver: 4") && now.contains("deux-chercheurs-a-partir-de: 9"));
    }

    @Test
    void miseAJourDepuisLa280_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.9.0 : le Block Party (jeux.blockparty)
        assertUpdatedFrom("2.8.0", List.of("minijeux.yml"));
        String old = new String(published("2.8.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("blockparty:"));
        assertTrue(old.contains("\n  meurtre:\n"), "la 2.8.0 avait déjà le Meurtre au QG");
        assertTrue(now.contains("\n  blockparty:\n") && now.contains("temps-debut-ms: 5000")
                && now.contains("manches: 25") && now.contains("musique: notes"));
    }

    @Test
    void miseAJourDepuisLa270_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.8.0 : le Meurtre au QG (jeux.meurtre)
        assertUpdatedFrom("2.7.0", List.of("minijeux.yml"));
        String old = new String(published("2.7.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("meurtre:"));
        assertTrue(old.contains("\n  tntrun:\n"), "la 2.7.0 avait déjà le TNT Run");
        assertTrue(now.contains("\n  meurtre:\n") && now.contains("or-pour-un-arc: 10")
                && now.contains("boussole-secondes: 60") && now.contains("deux-meurtriers: false"));
    }

    @Test
    void miseAJourDepuisLa260_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.7.0 : le TNT Run (jeux.tntrun)
        assertUpdatedFrom("2.6.0", List.of("minijeux.yml"));
        String old = new String(published("2.6.0", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("tntrun:"));
        assertTrue(old.contains("\n  loupgarou:\n"), "la 2.6.0 avait déjà le Loup-Garou en rond");
        assertTrue(now.contains("\n  tntrun:\n") && now.contains("delai-chute-ms: 500")
                && now.contains("sol-solide-secondes: 3") && now.contains("doubles-sauts: 2"));
    }

    @Test
    void miseAJourDepuisLa253_minijeuxJamaisModifieEstRemplace() throws Exception {
        // la 2.6.0 : le Loup-Garou en rond (jeux.loupgarou) ; minijeux.yml n'avait pas changé de la 2.4.1 à la 2.5.3
        assertUpdatedFrom("2.5.3", List.of("minijeux.yml"));
        String old = new String(published("2.5.3", "minijeux.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("minijeux.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("loupgarou:"));
        assertTrue(old.contains("carte: auto"), "la 2.5.3 avait déjà les trois cartes du BedWars");
        assertTrue(now.contains("\n  loupgarou:\n") && now.contains("mode: vote") && now.contains("debat-secondes: 120"));
    }

    @Test
    void miseAJourDepuisLa240_configJamaisModifieEstRemplace() throws Exception {
        // la 2.4.1 : redemarrage.fin passe de « arret » à « redemarrage » (Minestrator relance tout seul un serveur
        // arrêté par le plugin) ; config.yml n'avait pas changé de la 2.1.0 à la 2.4.0
        assertUpdatedFrom("2.4.0", List.of("config.yml"));
        String old = new String(published("2.4.0", "config.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("config.yml"), StandardCharsets.UTF_8);
        assertTrue(old.contains("\n  fin: arret\n"), "la 2.4.0 : fin: arret");
        assertTrue(now.contains("\n  fin: redemarrage\n"), "la 2.4.1 : fin: redemarrage");
        assertTrue(now.contains("bouton\n  #                 « Arrêter » du panneau") || now.contains("« Arrêter »"),
                "le commentaire dit comment faire un vrai arrêt");
    }

    @Test
    void miseAJourDepuisLa252_configJamaisModifieEstRemplace() throws Exception {
        // la 2.5.3 : nouveau pack de ressources (radio rouge de la meute) ; config.yml n'avait pas changé de la 2.4.1
        // à la 2.5.2
        assertUpdatedFrom("2.5.2", List.of("config.yml"));
        String old = new String(published("2.5.2", "config.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("config.yml"), StandardCharsets.UTF_8);
        assertTrue(old.contains("leqg-ressources-746bfa95780a.zip"));
        assertTrue(now.contains("leqg-ressources-" + ResourcePackSettings.DEFAULT_SHA1.substring(0, 12) + ".zip"));
        assertFalse(now.contains("746bfa95780a"));
    }

    @Test
    void miseAJourDepuisLa250_discordJamaisModifieEstRemplace() throws Exception {
        // la 2.5.1 : liaison des comptes (liaison.duree-code) et stats (stats.compter-insultes, stats.instantanes-jours)
        assertUpdatedFrom("2.5.0", List.of("discord.yml"));
        String old = new String(published("2.5.0", "discord.yml"), StandardCharsets.UTF_8);
        String now = new String(shipped("discord.yml"), StandardCharsets.UTF_8);
        assertFalse(old.contains("duree-code"));
        assertTrue(now.contains("duree-code: 10m") && now.contains("compter-insultes: false")
                && now.contains("instantanes-jours: 60") && now.contains("\nactif: false\n"));
    }

    @Test
    void discord250ActiveParLAdminNestJamaisRemplace() throws Exception {
        // l'admin a allumé le module en 2.5.0 (actif: true, son port) : son fichier reste tel quel, avec un modèle à côté
        String f = "discord.yml";
        byte[] old = published("2.5.0", f);
        byte[] mine = new String(old, StandardCharsets.UTF_8).replace("actif: false", "actif: true")
                .replace("  port: 0", "  port: 26310").getBytes(StandardCharsets.UTF_8);
        Path sub = Files.createDirectories(dir.resolve("discord-250-active"));
        Files.write(sub.resolve(f), mine);
        Files.writeString(sub.resolve(ConfigUpdates.RECORD_FILE),
                ConfigUpdates.formatRecord(Map.of(f, ConfigUpdates.sha256(old))), StandardCharsets.UTF_8);
        ConfigUpdates u = new ConfigUpdates(sub.toFile(), logger, "plugins/LEQG", PublishedConfigs.HASHES,
                () -> LocalDateTime.of(2026, 12, 3, 10, 0, 0));
        ConfigUpdates.Result r = u.check(f, mine, shipped(f), true);
        assertFalse(r.state() == ConfigUpdates.State.UPDATED);
        assertArrayEquals(mine, Files.readAllBytes(sub.resolve(f)), "le fichier de l'admin reste tel quel");
    }

    @Test
    void config240ModifieParLAdminNestJamaisRemplace() throws Exception {
        // l'admin a changé son config.yml de la 2.4.0 (ici : la distance du chat... ou n'importe quoi) : jamais touché
        String f = "config.yml";
        byte[] old = published("2.4.0", f);
        byte[] mine = new String(old, StandardCharsets.UTF_8).replace("fin: arret", "fin: arret  # je garde l'arrêt")
                .getBytes(StandardCharsets.UTF_8);
        byte[] jar = shipped(f);
        for (boolean withRecord : new boolean[]{true, false}) {
            Path sub = Files.createDirectories(dir.resolve("config-240-modifie" + (withRecord ? "-suivi" : "-sans-suivi")));
            Files.write(sub.resolve(f), mine);
            if (withRecord) {
                Files.writeString(sub.resolve(ConfigUpdates.RECORD_FILE),
                        ConfigUpdates.formatRecord(Map.of(f, ConfigUpdates.sha256(old))), StandardCharsets.UTF_8);
            }
            ConfigUpdates u = new ConfigUpdates(sub.toFile(), logger, "plugins/LEQG", PublishedConfigs.HASHES,
                    () -> LocalDateTime.of(2026, 12, 1, 10, 0, 0));
            ConfigUpdates.Result r = u.check(f, mine, jar, true);
            assertFalse(r.state() == ConfigUpdates.State.UPDATED, withRecord ? "avec suivi" : "sans suivi");
            assertArrayEquals(mine, Files.readAllBytes(sub.resolve(f)), "le fichier de l'admin reste tel quel");
            assertFalse(Files.exists(sub.resolve("anciens").resolve("config-20261201-100000.yml")));
        }
    }

    /** Chaque fichier de {@code files} livré par la version publiée {@code version}, jamais modifié, est remplacé. */
    private void assertUpdatedFrom(String version, List<String> files) throws Exception {
        for (String f : files) {
            byte[] old = published(version, f);
            byte[] jar = shipped(f);
            assertFalse(java.util.Arrays.equals(old, jar), f + " : ce plugin en apporte une nouvelle version");
            assertTrue(PublishedConfigs.HASHES.get(f).contains(ConfigUpdates.sha256(old)),
                    f + " : la version " + version + " est dans la liste des versions publiées");
            // avec le suivi de cette version (cas normal), puis sans (fichier de suivi perdu) : remplacé dans les deux cas
            for (boolean withRecord : new boolean[]{true, false}) {
                Path sub = Files.createDirectories(dir.resolve(version + "-" + f + (withRecord ? "-suivi" : "-sans-suivi")));
                Files.write(sub.resolve(f), old);
                if (withRecord) {
                    Files.writeString(sub.resolve(ConfigUpdates.RECORD_FILE),
                            ConfigUpdates.formatRecord(Map.of(f, ConfigUpdates.sha256(old))), StandardCharsets.UTF_8);
                }
                ConfigUpdates u = new ConfigUpdates(sub.toFile(), logger, "plugins/LEQG", PublishedConfigs.HASHES,
                        () -> LocalDateTime.of(2026, 11, 29, 10, 0, 0));
                ConfigUpdates.Result r = u.check(f, old, jar, true);
                String what = f + (withRecord ? " (suivi)" : " (sans suivi)");
                assertEquals(ConfigUpdates.State.UPDATED, r.state(), what);
                assertArrayEquals(jar, Files.readAllBytes(sub.resolve(f)), what + " : nouvelle version installée");
                String base = f.substring(0, f.length() - 4);
                assertEquals("plugins/LEQG/anciens/" + base + "-20261129-100000.yml", r.path(), what);
                assertArrayEquals(old, Files.readAllBytes(sub.resolve("anciens").resolve(base + "-20261129-100000.yml")),
                        what + " : ancienne version gardée");
                assertEquals(ConfigUpdates.sha256(jar), ConfigUpdates.parseRecord(
                        Files.readAllLines(sub.resolve(ConfigUpdates.RECORD_FILE))).get(f), what + " : suivi à jour");
                assertEquals(f + " mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne"
                        + " version est gardée dans plugins/LEQG/anciens/" + base + "-20261129-100000.yml.",
                        ConfigUpdates.describe(r));
                // au démarrage suivant : à jour, plus rien à dire
                assertEquals(ConfigUpdates.State.UP_TO_DATE, u.check(f, jar, jar, true).state(), what);
            }
        }
    }
    // ── la vraie mise à jour 2.0.1 → 2.1.0 (config.yml : section « redemarrage ») ──

    @Test
    void miseAJourDepuisLa201_configJamaisModifieEstRemplace() throws Exception {
        String f = "config.yml";
        byte[] old = published("2.0.1", f);
        byte[] jar = shipped(f);
        assertFalse(java.util.Arrays.equals(old, jar), "ce plugin apporte une nouvelle version de config.yml");
        assertTrue(new String(jar, StandardCharsets.UTF_8).contains("redemarrage:"), "nouvelle section « redemarrage »");
        assertTrue(PublishedConfigs.HASHES.get(f).contains(ConfigUpdates.sha256(old)),
                "la version 2.0.1 (pack 4112350) est dans la liste des versions publiées");
        for (boolean withRecord : new boolean[]{true, false}) {
            Path sub = Files.createDirectories(dir.resolve("config-201" + (withRecord ? "-suivi" : "-sans-suivi")));
            Files.write(sub.resolve(f), old);
            if (withRecord) {
                Files.writeString(sub.resolve(ConfigUpdates.RECORD_FILE),
                        ConfigUpdates.formatRecord(Map.of(f, ConfigUpdates.sha256(old))), StandardCharsets.UTF_8);
            }
            ConfigUpdates u = new ConfigUpdates(sub.toFile(), logger, "plugins/LEQG", PublishedConfigs.HASHES,
                    () -> LocalDateTime.of(2026, 11, 29, 10, 0, 0));
            ConfigUpdates.Result r = u.check(f, old, jar, true);
            assertEquals(ConfigUpdates.State.UPDATED, r.state(), withRecord ? "avec suivi" : "sans suivi");
            assertArrayEquals(jar, Files.readAllBytes(sub.resolve(f)));
            assertArrayEquals(old, Files.readAllBytes(sub.resolve("anciens").resolve("config-20261129-100000.yml")));
        }
    }
}
