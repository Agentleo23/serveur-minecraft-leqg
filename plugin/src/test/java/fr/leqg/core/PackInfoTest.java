package fr.leqg.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le pack installé, lu dans leqg-pack.txt (leqg diag, leqg info). */
class PackInfoTest {

    private static final List<String> PACK = List.of(
            "LEQG — server pack « La Brume »",
            "Généré par scripts/build-pack.sh : décrit ce que le pack a installé dans /data.",
            "Plugin LEQG : version 1.0.0 (plugins/LEQG.jar)",
            "Pack construit le 28/11/2026 à 14:05 (heure de Zurich) depuis le commit 8e1ba8d",
            "",
            "SHA-256                                                           fichier");

    @Test
    void packConstruitParLeScript() {
        assertEquals("construit le 28/11/2026 à 14:05 (heure de Zurich) depuis le commit 8e1ba8d", PackInfo.describe(PACK));
    }

    @Test
    void packPlusAncienSansDate() {
        // leqg-pack.txt des packs publiés avant cette ligne (30462ac et avant)
        assertEquals("date de construction inconnue (leqg-pack.txt d'un pack plus ancien)",
                PackInfo.describe(List.of(PACK.get(0), PACK.get(1), PACK.get(2), "", PACK.get(5))));
    }

    @Test
    void serveurDeBancSansPack() {
        assertEquals("inconnu : pas de leqg-pack.txt dans le dossier du serveur (plugin installé à la main ?)",
                PackInfo.describe((List<String>) null));
    }

    @Test
    void chercheDansLeDossierDuServeurPuisLeDossierDeTravail(@TempDir Path dir) throws Exception {
        Path serveur = Files.createDirectories(dir.resolve("data"));
        Path travail = Files.createDirectories(dir.resolve("ailleurs"));
        assertTrue(PackInfo.describe(serveur.toFile(), travail.toFile()).startsWith("inconnu"));
        Files.write(travail.resolve(PackInfo.FILE), PACK, StandardCharsets.UTF_8);
        assertTrue(PackInfo.describe(serveur.toFile(), travail.toFile()).startsWith("construit le 28/11/2026"));
        Files.write(serveur.resolve(PackInfo.FILE), List.of("Pack construit le 01/12/2026 à 20:10 (heure de Zurich)"
                + " depuis le commit abc1234, avec des modifications non commitées (hors dist/)"), StandardCharsets.UTF_8);
        assertEquals("construit le 01/12/2026 à 20:10 (heure de Zurich) depuis le commit abc1234, avec des modifications"
                + " non commitées (hors dist/)", PackInfo.describe(serveur.toFile(), travail.toFile()));
    }

    @Test
    void memeDebutDeLigneQueLesScriptsDuPack() throws Exception {
        // scripts/build-pack.sh écrit la ligne, scripts/compare-packs.py (CI) la met de côté, le plugin la lit
        Path scripts = Path.of("..", "scripts");
        if (!Files.isDirectory(scripts)) {
            scripts = Path.of("scripts");
        }
        String build = Files.readString(scripts.resolve("build-pack.sh"), StandardCharsets.UTF_8);
        assertTrue(build.contains("\"" + PackInfo.BUILD_PREFIX), "build-pack.sh doit écrire « " + PackInfo.BUILD_PREFIX + "… »");
        String compare = Files.readString(scripts.resolve("compare-packs.py"), StandardCharsets.UTF_8);
        assertTrue(compare.contains("BUILD_PREFIX = \"" + PackInfo.BUILD_PREFIX + "\""), "compare-packs.py doit ignorer la"
                + " même ligne");
        for (String wf : List.of("build.yml", "publish-packs.yml")) {
            String w = Files.readString(scripts.resolveSibling(".github").resolve("workflows").resolve(wf), StandardCharsets.UTF_8);
            assertTrue(w.contains("scripts/compare-packs.py"), wf + " doit comparer les packs avec scripts/compare-packs.py");
        }
    }

    @Test
    void versionDuPackEtLigneApresUneMiseAJourAutomatique() {
        assertEquals("1.0.0", PackInfo.versionDuPack(PACK));
        assertEquals(null, PackInfo.versionDuPack(List.of("rien")));
        String l = PackInfo.describe(PACK);
        // même version : la ligne ne change pas
        assertEquals(l, PackInfo.avecVersion(l, "1.0.0", "1.0.0"));
        assertEquals(l, PackInfo.avecVersion(l, null, "2.13.3"));
        // LEQG mis à jour tout seul depuis le pack : dit simplement, sans avertissement
        assertEquals(l + " ; LEQG mis à jour depuis : la 2.13.3 tourne (le pack donnait la 1.0.0)",
                PackInfo.avecVersion(l, "1.0.0", "2.13.3"));
    }
}
