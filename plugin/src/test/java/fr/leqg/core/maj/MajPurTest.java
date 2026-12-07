package fr.leqg.core.maj;

import fr.leqg.core.JarEnMemoire;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure de la mise à jour automatique : versions, manifeste, adresses, jar, état, réglages, décision. */
class MajPurTest {

    @TempDir
    Path dir;

    /** Un faux LEQG.jar complet (plugin.yml + classe principale). */
    static byte[] jar(String nom, String version, boolean avecMain) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("plugin.yml"));
            z.write(("name: " + nom + "\nversion: '" + version + "'\nmain: fr.leqg.LeqgPlugin\napi-version: '26.3'\n")
                    .getBytes(StandardCharsets.UTF_8));
            if (avecMain) {
                z.putNextEntry(new ZipEntry("fr/leqg/LeqgPlugin.class"));
                z.write(new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE});
            }
            z.putNextEntry(new ZipEntry("config.yml"));
            z.write(("version " + version + "\n").repeat(50).getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }

    static String manifeste(String version, byte[] jar, String url, boolean auto) {
        return "{\"version\": \"" + version + "\", \"sha256\": \"" + JarLeqg.sha256(jar) + "\", \"taille\": " + jar.length
                + ", \"url\": \"" + url + "\", \"publie\": \"2026-12-07T06:40:00+01:00\", \"notes\": \"Essai.\", \"auto\": "
                + auto + "}";
    }

    // ── versions ──

    @Test
    void comparaisonDesVersions() {
        assertTrue(JarEnMemoire.comparerVersions("2.13.10", "2.13.9") > 0, "2.13.10 > 2.13.9 (pas l'ordre des lettres)");
        assertTrue(JarEnMemoire.comparerVersions("2.13.2", "2.13.1") > 0);
        assertTrue(JarEnMemoire.comparerVersions("2.14.0", "2.13.99") > 0);
        assertTrue(JarEnMemoire.comparerVersions("3.0", "2.99.99") > 0);
        assertEquals(0, JarEnMemoire.comparerVersions("2.13.2", "2.13.2"));
        assertEquals(0, JarEnMemoire.comparerVersions("2.13", "2.13.0"));
        assertTrue(JarEnMemoire.comparerVersions("2.13.1", "2.13.2") < 0);
        assertTrue(JarEnMemoire.comparerVersions("2.9.0", "2.10.0") < 0);
    }

    // ── manifeste ──

    @Test
    void manifesteValide() throws Exception {
        byte[] j = jar("LEQG", "2.13.3", true);
        Manifeste.Lecture l = Manifeste.lire(manifeste("2.13.3", j, "LEQG-2.13.3-abc.jar", true));
        assertNull(l.erreur());
        Manifeste m = l.manifeste();
        assertEquals("2.13.3", m.version());
        assertEquals(j.length, m.taille());
        assertEquals("LEQG-2.13.3-abc.jar", m.url());
        assertTrue(m.auto());
        assertEquals("Essai.", m.notes());
        // « auto » absent : true
        Manifeste sans = Manifeste.lire(manifeste("2.13.3", j, "x.jar", true).replace(", \"auto\": true", "")).manifeste();
        assertTrue(sans.auto());
        assertFalse(Manifeste.lire(manifeste("2.13.3", j, "x.jar", false)).manifeste().auto());
    }

    @Test
    void manifesteAbime() throws Exception {
        byte[] j = jar("LEQG", "2.13.3", true);
        String bon = manifeste("2.13.3", j, "x.jar", true);
        for (String abime : List.of("", "   ", "{", "[]", "\"texte\"", "<html>404</html>", bon.substring(0, bon.length() / 2),
                bon.replace("\"2.13.3\"", "\"deux\""), bon.replace("\"2.13.3\"", "2.13"),
                bon.replace(JarLeqg.sha256(j), "abcd"), bon.replace(JarLeqg.sha256(j), JarLeqg.sha256(j).toUpperCase() + "0"),
                bon.replace("\"taille\": " + j.length, "\"taille\": -5"),
                bon.replace("\"taille\": " + j.length, "\"taille\": 999999999999"),
                bon.replace("\"taille\": " + j.length, "\"taille\": \"beaucoup\""),
                bon.replace("\"url\": \"x.jar\"", "\"url\": \"\""), bon.replace("\"auto\": true", "\"auto\": \"oui\""),
                "{\"version\": \"2.13.3\"}", "x".repeat(Manifeste.MANIFESTE_MAX + 1))) {
            Manifeste.Lecture l = Manifeste.lire(abime);
            assertNull(l.manifeste(), abime.length() > 80 ? abime.substring(0, 80) : abime);
            assertNotNull(l.erreur());
        }
        assertNull(Manifeste.lire(null).manifeste());
        // SHA-256 en majuscules : accepté (mis en minuscules)
        assertNotNull(Manifeste.lire(bon.replace(JarLeqg.sha256(j), JarLeqg.sha256(j).toUpperCase())).manifeste());
    }

    @Test
    void notesSansBalisesNiRetoursALaLigne() {
        assertEquals("‹red›Salut‹/red› à tous", Manifeste.court("<red>Salut</red>\nà tous", 300));
        assertEquals("abc…", Manifeste.court("abcdefgh", 4));
    }

    // ── adresses ──

    @Test
    void adressesAutorisees() {
        URI gh = URI.create(ReglagesMaj.URL_DEFAUT);
        assertTrue(Telechargeur.adresseManifesteValide(ReglagesMaj.URL_DEFAUT));
        assertTrue(Telechargeur.adresseManifesteValide("http://127.0.0.1:29950/derniere.json"));
        assertFalse(Telechargeur.adresseManifesteValide("http://example.com/derniere.json"), "http hors de la machine");
        assertFalse(Telechargeur.adresseManifesteValide("ftp://example.com/x"));
        assertFalse(Telechargeur.adresseManifesteValide("pas une adresse"));
        assertTrue(Telechargeur.autorisee(gh, gh.resolve("LEQG-2.13.3-abc.jar")));
        assertTrue(Telechargeur.autorisee(gh, URI.create("https://github.com/Agentleo23/x/raw/y.jar")));
        assertTrue(Telechargeur.autorisee(gh, URI.create("https://objects.githubusercontent.com/x")));
        assertFalse(Telechargeur.autorisee(gh, URI.create("https://evil.example.com/x.jar")), "autre site");
        assertFalse(Telechargeur.autorisee(gh, URI.create("http://raw.githubusercontent.com/x.jar")), "GitHub sans https");
        assertFalse(Telechargeur.autorisee(gh, URI.create("http://127.0.0.1/x.jar")), "vers la machine depuis GitHub");
        assertFalse(Telechargeur.autorisee(gh, URI.create("https://user:pw@raw.githubusercontent.com/x.jar")));
        URI local = URI.create("http://127.0.0.1:29950/maj/derniere.json");
        assertTrue(Telechargeur.autorisee(local, local.resolve("LEQG.jar")));
        assertFalse(Telechargeur.autorisee(local, URI.create("http://127.0.0.1:29951/LEQG.jar")), "autre port");
        assertFalse(Telechargeur.autorisee(URI.create("https://a.example/m.json"), URI.create("https://b.example/j.jar")));
        assertTrue(Telechargeur.autorisee(URI.create("https://a.example/m.json"), URI.create("https://a.example:443/j.jar")));
    }

    // ── jar ──

    @Test
    void jarVerifie() throws Exception {
        byte[] j = jar("LEQG", "2.13.3", true);
        Manifeste m = Manifeste.lire(manifeste("2.13.3", j, "x.jar", true)).manifeste();
        assertNull(JarLeqg.probleme(j, m));
        // mauvais SHA-256 (même taille)
        byte[] abime = j.clone();
        abime[abime.length / 2] ^= 1;
        assertTrue(JarLeqg.probleme(abime, m).contains("empreinte"));
        // mauvaise taille
        assertTrue(JarLeqg.probleme(java.util.Arrays.copyOf(j, j.length - 1), m).contains("taille"));
        // autre version annoncée que celle du jar
        byte[] autre = jar("LEQG", "2.13.4", true);
        Manifeste m2 = Manifeste.lire(manifeste("2.13.3", autre, "x.jar", true)).manifeste();
        assertTrue(JarLeqg.probleme(autre, m2).contains("2.13.4"), JarLeqg.probleme(autre, m2));
        // pas LEQG
        byte[] pasLeqg = jar("GravesX", "2.13.3", true);
        assertTrue(JarLeqg.probleme(pasLeqg, Manifeste.lire(manifeste("2.13.3", pasLeqg, "x.jar", true)).manifeste())
                .contains("pas le plugin LEQG"));
        // jar incomplet
        byte[] sansMain = jar("LEQG", "2.13.3", false);
        assertTrue(JarLeqg.probleme(sansMain, Manifeste.lire(manifeste("2.13.3", sansMain, "x.jar", true)).manifeste())
                .contains("incomplet"));
        // pas un jar du tout (page HTML)
        byte[] html = "<html>Not Found</html>".getBytes(StandardCharsets.UTF_8);
        assertTrue(JarLeqg.probleme(html, Manifeste.lire(manifeste("2.13.3", html, "x.jar", true)).manifeste())
                .contains("pas un jar"));
    }

    // ── état ──

    @Test
    void etatEcritEtRelu() throws Exception {
        Path f = dir.resolve("maj").resolve("etat.properties");
        EtatMaj e = new EtatMaj();
        e.verifieLe = 1234;
        e.verifieResultat = "TELECHARGEE";
        e.vueVersion = "2.13.3";
        e.vueNotes = "Accents : é à ç ✔";
        e.vueAuto = false;
        e.attente = new EtatMaj.Attente("2.13.2", "2.13.3", "abc", List.of("survie", "chat"), 99, false);
        e.echouees.add("2.13.1");
        e.ecartees.add("2.12.0");
        e.precedente = "2.13.2";
        e.retourArriere = "2.13.3 → 2.13.2";
        assertTrue(e.ecrire(f));
        EtatMaj r = EtatMaj.lire(f);
        assertEquals(1234, r.verifieLe);
        assertEquals("TELECHARGEE", r.verifieResultat);
        assertEquals("2.13.3", r.vueVersion);
        assertEquals("Accents : é à ç ✔", r.vueNotes);
        assertFalse(r.vueAuto);
        assertEquals(e.attente, r.attente);
        assertEquals(List.of("2.13.1"), new ArrayList<>(r.echouees));
        assertEquals(List.of("2.12.0"), new ArrayList<>(r.ecartees));
        assertEquals("2.13.2", r.precedente);
        assertEquals("2.13.3 → 2.13.2", r.retourArriere);
        assertFalse(Files.exists(f.resolveSibling("etat.properties.tmp")));
        // sans attente
        r.attente = null;
        assertTrue(r.ecrire(f));
        assertNull(EtatMaj.lire(f).attente);
    }

    @Test
    void etatAbsentOuAbimeDonneUnEtatVide() throws Exception {
        assertNull(EtatMaj.lire(dir.resolve("absent.properties")).attente);
        Path f = dir.resolve("abime.properties");
        Files.write(f, new byte[]{(byte) 0xFF, (byte) 0xFE, 0, 1, 2, '\\', 'u', 'Z'});
        EtatMaj e = EtatMaj.lire(f);
        assertNull(e.attente);
        assertEquals(0, e.verifieLe);
    }

    // ── réglages ──

    @Test
    void reglagesParDefautEtValeursFausses() throws Exception {
        List<String> w = new ArrayList<>();
        ReglagesMaj d = ReglagesMaj.lire(null, w::add);
        assertTrue(d.auto());
        assertEquals(ReglagesMaj.URL_DEFAUT, d.url());
        assertEquals(3, d.heures());
        assertEquals(ReglagesMaj.Mode.DES_QUE_VIDE, d.mode());
        assertEquals(5, d.heureNuit());
        assertTrue(w.isEmpty());
        // le config.yml livré
        YamlConfiguration livre = new YamlConfiguration();
        try (var in = getClass().getClassLoader().getResourceAsStream("config.yml")) {
            livre.loadFromString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        ReglagesMaj l = ReglagesMaj.lire(livre.getConfigurationSection("maj"), w::add);
        assertEquals(d, l);
        assertTrue(w.isEmpty(), w.toString());
        // valeurs fausses : averties, bornées
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("maj:\n  auto: peut-etre\n  url: \"http://exemple.fr/x.json\"\n  verifier-toutes-les-heures: 500\n"
                + "  redemarrer: demain\n  heure-nuit: 25\n");
        ReglagesMaj f = ReglagesMaj.lire(y.getConfigurationSection("maj"), w::add);
        assertEquals(5, w.size(), w.toString());
        assertTrue(f.auto());
        assertEquals(ReglagesMaj.URL_DEFAUT, f.url());
        assertEquals(168, f.heures());
        assertEquals(ReglagesMaj.Mode.DES_QUE_VIDE, f.mode());
        assertEquals(5, f.heureNuit());
        // les choix
        y.loadFromString("maj:\n  auto: false\n  redemarrer: nuit\n  heure-nuit: 4\n  verifier-toutes-les-heures: 1\n");
        ReglagesMaj c = ReglagesMaj.lire(y.getConfigurationSection("maj"), x -> { });
        assertFalse(c.auto());
        assertEquals(ReglagesMaj.Mode.NUIT, c.mode());
        assertEquals(4, c.heureNuit());
        assertEquals(1, c.heures());
        assertEquals(ReglagesMaj.Mode.JAMAIS, ReglagesMaj.mode("jamais"));
        assertEquals(ReglagesMaj.Mode.DES_QUE_VIDE, ReglagesMaj.mode(""));
        assertNull(ReglagesMaj.mode(3));
    }

    // ── décision de redémarrage ──

    private static DecisionRedemarrage.Situation s(boolean prete, int joueurs, boolean compte, boolean maintenance,
                                                   boolean partie, boolean finArret, ReglagesMaj.Mode mode, int heure,
                                                   long vide) {
        return new DecisionRedemarrage.Situation(prete, joueurs, compte, maintenance, partie, finArret, mode, heure, 5,
                vide, 60_000);
    }

    @Test
    void decisionsDeRedemarrage() {
        var M = ReglagesMaj.Mode.DES_QUE_VIDE;
        assertEquals(DecisionRedemarrage.Action.RIEN, DecisionRedemarrage.decider(s(false, 0, false, false, false, false, M, 12, 999_999)));
        assertEquals(DecisionRedemarrage.Action.REDEMARRER, DecisionRedemarrage.decider(s(true, 0, false, false, false, false, M, 12, 60_000)));
        assertEquals(DecisionRedemarrage.Action.ATTENTE, DecisionRedemarrage.decider(s(true, 0, false, false, false, false, M, 12, 59_999)));
        assertEquals(DecisionRedemarrage.Action.JOUEURS, DecisionRedemarrage.decider(s(true, 1, false, false, false, false, M, 12, -1)));
        assertEquals(DecisionRedemarrage.Action.COMPTE_A_REBOURS, DecisionRedemarrage.decider(s(true, 0, true, false, false, false, M, 12, 999_999)));
        assertEquals(DecisionRedemarrage.Action.MAINTENANCE, DecisionRedemarrage.decider(s(true, 0, false, true, false, false, M, 12, 999_999)));
        assertEquals(DecisionRedemarrage.Action.PARTIE, DecisionRedemarrage.decider(s(true, 0, false, false, true, false, M, 12, 999_999)));
        assertEquals(DecisionRedemarrage.Action.HEBERGEUR, DecisionRedemarrage.decider(s(true, 0, false, false, false, true, M, 12, 999_999)));
        assertEquals(DecisionRedemarrage.Action.JAMAIS, DecisionRedemarrage.decider(s(true, 0, false, false, false, false, ReglagesMaj.Mode.JAMAIS, 12, 999_999)));
        assertEquals(DecisionRedemarrage.Action.NUIT, DecisionRedemarrage.decider(s(true, 0, false, false, false, false, ReglagesMaj.Mode.NUIT, 12, 999_999)));
        assertEquals(DecisionRedemarrage.Action.REDEMARRER, DecisionRedemarrage.decider(s(true, 0, false, false, false, false, ReglagesMaj.Mode.NUIT, 5, 999_999)));
        // la nuit, des joueurs : on attend quand même
        assertEquals(DecisionRedemarrage.Action.JOUEURS, DecisionRedemarrage.decider(s(true, 2, false, false, false, false, ReglagesMaj.Mode.NUIT, 5, -1)));
    }

    @Test
    void durees() {
        assertEquals("moins d'une minute", MajAuto.duree(30_000));
        assertEquals("1 minute", MajAuto.duree(60_000));
        assertEquals("2 heures et 5 minutes", MajAuto.duree(125 * 60_000L));
        assertEquals("3 heures", MajAuto.duree(180 * 60_000L));
        assertEquals("3 jours", MajAuto.duree(72 * 3_600_000L));
    }
}
