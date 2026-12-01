package fr.leqg.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JarEnMemoireTest {

    @TempDir
    Path dir;

    @AfterEach
    void oublier() {
        JarEnMemoire.oublier();
    }

    private static byte[] jar(String version, String config) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("plugin.yml"));
            z.write(("name: LEQG\nversion: '" + version + "'\nmain: fr.leqg.core.TextUtil\n").getBytes(StandardCharsets.UTF_8));
            z.putNextEntry(new ZipEntry("config.yml"));
            z.write(config.getBytes(StandardCharsets.UTF_8));
            z.putNextEntry(new ZipEntry("sons/"));
            z.putNextEntry(new ZipEntry("sons/clic.wav"));
            z.write(new byte[]{1, 2, 3});
            z.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            z.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            // une vraie classe de ce plugin (déjà compilée), pour la charger depuis le jar de test
            String self = TextUtil.class.getName().replace('.', '/') + ".class";
            z.putNextEntry(new ZipEntry(self));
            try (var in = TextUtil.class.getClassLoader().getResourceAsStream(self)) {
                z.write(in.readAllBytes());
            }
            // une classe qui dépend de quelque chose d'absent : comptée comme problème, sans planter
            z.putNextEntry(new ZipEntry("fr/leqg/Absente.class"));
            z.write(new byte[]{(byte) 0xCA, (byte) 0xFE, 0, 0});
        }
        return out.toByteArray();
    }

    @Test
    void nomsDesClasses() {
        assertEquals("fr.leqg.LeqgPlugin", JarEnMemoire.nomDeClasse("fr/leqg/LeqgPlugin.class"));
        assertEquals("fr.leqg.core.Msg$1", JarEnMemoire.nomDeClasse("fr/leqg/core/Msg$1.class"));
        assertNull(JarEnMemoire.nomDeClasse("config.yml"));
        assertNull(JarEnMemoire.nomDeClasse("module-info.class"));
        assertNull(JarEnMemoire.nomDeClasse("META-INF/versions/21/fr/X.class"));
        assertNull(JarEnMemoire.nomDeClasse("fr/leqg/package-info.class"));
    }

    @Test
    void toutEstLuAuDemarrageEtPlusRienNeRelitLeJar() throws Exception {
        File f = dir.resolve("LEQG.jar").toFile();
        Files.write(f.toPath(), jar("2.4.1", "fin: redemarrage\n"));
        try (URLClassLoader loader = new URLClassLoader(new URL[]{f.toURI().toURL()}, null)) {
            JarEnMemoire.Bilan b = JarEnMemoire.charger(f, loader);
            assertEquals(1, b.classes(), b.toString());
            assertEquals(1, b.problemes().size(), b.toString());
            assertEquals("Absente", b.problemes().getFirst());
            assertEquals(3, b.fichiers(), "plugin.yml, config.yml, sons/clic.wav (pas META-INF ni les dossiers)");
            assertTrue(JarEnMemoire.charge());
            // le jar est écrasé sur place par une autre version : les fichiers lus au démarrage ne changent pas
            Files.write(f.toPath(), jar("2.5.0", "fin: arret\n"), StandardOpenOption.TRUNCATE_EXISTING);
            assertArrayEquals("fin: redemarrage\n".getBytes(StandardCharsets.UTF_8), JarEnMemoire.ressource("config.yml"));
            assertArrayEquals(new byte[]{1, 2, 3}, JarEnMemoire.ressource("sons/clic.wav"));
            assertNull(JarEnMemoire.ressource("absent.yml"));
            // une copie : modifier le tableau rendu ne change rien
            JarEnMemoire.ressource("sons/clic.wav")[0] = 9;
            assertEquals(1, JarEnMemoire.ressource("sons/clic.wav")[0]);
            assertTrue(b.ligne().startsWith("LEQG en mémoire : 1 classe et 3 fichiers ("), b.ligne());
            assertTrue(b.ligne().contains("1 classe non chargée (dépendance facultative absente ?) : Absente."), b.ligne());
        }
    }

    @Test
    void leJarSurLeDisque() throws Exception {
        File f = dir.resolve("LEQG.jar").toFile();
        byte[] ancien = jar("2.4.1", "a: 1\n");
        Files.write(f.toPath(), ancien);
        JarEnMemoire.empreinteChargee(JarEnMemoire.sha256(ancien));
        assertEquals(JarEnMemoire.Etat.PAREIL, JarEnMemoire.surDisque(f).etat());
        assertNull(JarEnMemoire.ligneDiag(JarEnMemoire.surDisque(f), "2.4.1"));

        // nouvelle version posée (même taille possible : la date ou le contenu changent)
        byte[] nouveau = jar("2.4.2", "a: 2\n");
        Files.write(f.toPath(), nouveau);
        f.setLastModified(System.currentTimeMillis() + 5000);
        JarEnMemoire.SurDisque d = JarEnMemoire.surDisque(f);
        assertEquals(JarEnMemoire.Etat.NOUVEAU, d.etat());
        assertEquals("2.4.2", d.version());
        assertEquals("Nouvelle version de LEQG posée (2.4.2) : elle sera active au prochain redémarrage — leqg redemarrer"
                + " 15m mise à jour", JarEnMemoire.ligneDiag(d, "2.4.1"));

        // copie en cours : le début seulement
        Files.write(f.toPath(), Arrays.copyOf(nouveau, nouveau.length / 2));
        f.setLastModified(System.currentTimeMillis() + 10000);
        assertEquals(JarEnMemoire.Etat.ILLISIBLE, JarEnMemoire.surDisque(f).etat());
        assertTrue(JarEnMemoire.ligneDiag(JarEnMemoire.surDisque(f), "2.4.1").contains("copie en cours"));

        // vide (fichier tronqué avant réécriture), puis absent
        Files.write(f.toPath(), new byte[0]);
        assertEquals(JarEnMemoire.Etat.ILLISIBLE, JarEnMemoire.surDisque(f).etat());
        Files.delete(f.toPath());
        assertEquals(JarEnMemoire.Etat.ABSENT, JarEnMemoire.surDisque(f).etat());
        assertTrue(JarEnMemoire.ligneDiag(JarEnMemoire.surDisque(f), "2.4.1").contains("remets-le"));
    }

    @Test
    void versionsDansPluginYml() throws Exception {
        assertEquals("2.4.1-test", JarEnMemoire.versionDans(jar("2.4.1-test", "")));
        assertNull(JarEnMemoire.versionDans(new byte[100]));
        assertFalse(JarEnMemoire.finDeZip(new byte[10]));
        JarEnMemoire.empreinteChargee(null);
        assertEquals(JarEnMemoire.Etat.PAREIL, JarEnMemoire.comparer(jar("9.9.9", ""), null).etat(),
                "sans empreinte du jar chargé, on ne dit rien");
        assertEquals("Un autre LEQG.jar de la même version (2.4.1) est posé : il sera actif au prochain redémarrage —"
                        + " leqg redemarrer 15m mise à jour",
                JarEnMemoire.ligneDiag(new JarEnMemoire.SurDisque(JarEnMemoire.Etat.NOUVEAU, "2.4.1"), "2.4.1"));
    }

    @Test
    void versionsComparees() {
        assertTrue(JarEnMemoire.comparerVersions("2.4.0", "2.4.1") < 0);
        assertTrue(JarEnMemoire.comparerVersions("2.10.0", "2.9.3") > 0);
        assertEquals(0, JarEnMemoire.comparerVersions("2.4.1-test", "2.4.1"));
        assertEquals(0, JarEnMemoire.comparerVersions("2.4", "2.4.0"));
        assertTrue(JarEnMemoire.comparerVersions("2.5.0-SNAPSHOT", "2.4.9") > 0);
        assertEquals(0, JarEnMemoire.comparerVersions("n'importe", "quoi"));
    }

    @Test
    void ancienneVersionReposeeEstSignalee() {
        String l = JarEnMemoire.ligneDiag(new JarEnMemoire.SurDisque(JarEnMemoire.Etat.NOUVEAU, "2.4.0"), "2.4.1");
        assertTrue(l.startsWith("⚠ Version PLUS ANCIENNE de LEQG posée (2.4.0, celle qui tourne est la 2.4.1)"), l);
        assertTrue(l.contains("repose la 2.4.1"), l);
        assertFalse(l.contains("Nouvelle version"), l);
    }

    @Test
    void dossierUpdateDePaper() {
        assertNull(JarEnMemoire.ligneDiagUpdate(new JarEnMemoire.SurDisque(JarEnMemoire.Etat.ABSENT, null), "2.4.1"));
        assertNull(JarEnMemoire.ligneDiagUpdate(new JarEnMemoire.SurDisque(JarEnMemoire.Etat.PAREIL, null), "2.4.1"));
        assertEquals("Nouvelle version de LEQG posée dans plugins/update/ (2.4.2) : Paper la mettra en place au prochain"
                        + " redémarrage — leqg redemarrer 15m mise à jour",
                JarEnMemoire.ligneDiagUpdate(new JarEnMemoire.SurDisque(JarEnMemoire.Etat.NOUVEAU, "2.4.2"), "2.4.1"));
        assertTrue(JarEnMemoire.ligneDiagUpdate(new JarEnMemoire.SurDisque(JarEnMemoire.Etat.ILLISIBLE, null), "2.4.1")
                .startsWith("plugins/update/LEQG.jar ne se lit pas"));
    }

    @Test
    void redemarrageDangereuxSiLeJarEstAbsentOuIllisible() {
        var ok = new JarEnMemoire.SurDisque(JarEnMemoire.Etat.NOUVEAU, "2.4.2");
        var pareil = new JarEnMemoire.SurDisque(JarEnMemoire.Etat.PAREIL, null);
        var absent = new JarEnMemoire.SurDisque(JarEnMemoire.Etat.ABSENT, null);
        var illisible = new JarEnMemoire.SurDisque(JarEnMemoire.Etat.ILLISIBLE, null);
        assertNull(JarEnMemoire.problemeAvantRedemarrage(pareil, null));
        assertNull(JarEnMemoire.problemeAvantRedemarrage(ok, absent));
        assertNull(JarEnMemoire.problemeAvantRedemarrage(pareil, ok));
        assertTrue(JarEnMemoire.problemeAvantRedemarrage(absent, null).contains("n'est plus dans plugins/"));
        assertTrue(JarEnMemoire.problemeAvantRedemarrage(illisible, absent).contains("ne se lit pas"));
        assertTrue(JarEnMemoire.problemeAvantRedemarrage(pareil, illisible).startsWith("plugins/update/LEQG.jar"));
    }

    @Test
    void jarAbimeOuSansClassePrincipaleEstIllisible() throws Exception {
        byte[] bon = jar("2.4.2", "a: 1\n".repeat(200));
        assertEquals("2.4.2", JarEnMemoire.versionDans(bon));
        // quelques octets abîmés au milieu (données compressées d'un fichier) : la fin du zip est intacte
        byte[] abime = bon.clone();
        for (int i = bon.length / 3; i < bon.length / 3 + 8; i++) {
            abime[i] ^= 0x5A;
        }
        assertTrue(JarEnMemoire.finDeZip(abime));
        assertNull(JarEnMemoire.versionDans(abime), "fichier abîmé : jamais « nouvelle version »");
        // un zip correct sans la classe principale annoncée
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("plugin.yml"));
            z.write("name: LEQG\nversion: '2.4.2'\nmain: fr.leqg.LeqgPlugin\n".getBytes(StandardCharsets.UTF_8));
        }
        assertNull(JarEnMemoire.versionDans(out.toByteArray()));
    }

    @Test
    void deuxJarsSurLeDisqueSansSeMelanger() throws Exception {
        byte[] charge = jar("2.4.1", "a: 1\n");
        JarEnMemoire.empreinteChargee(JarEnMemoire.sha256(charge));
        File ici = dir.resolve("LEQG.jar").toFile();
        Files.createDirectories(dir.resolve("update"));
        File up = dir.resolve("update/LEQG.jar").toFile();
        Files.write(ici.toPath(), charge);
        Files.write(up.toPath(), jar("2.4.2", "a: 2\n"));
        for (int i = 0; i < 2; i++) { // la deuxième fois, depuis le cache de chaque fichier
            assertEquals(JarEnMemoire.Etat.PAREIL, JarEnMemoire.surDisque(ici).etat());
            assertEquals("2.4.2", JarEnMemoire.surDisque(up).version());
        }
    }
}
