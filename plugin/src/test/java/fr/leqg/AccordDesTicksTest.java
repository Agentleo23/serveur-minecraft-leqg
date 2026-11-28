package fr.leqg;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * « tick » est masculin (« le tick actuel » dans le jeu en français) : jamais « toutes les 5 ticks », ni dans un
 * texte pour l'admin ou les joueurs, ni dans un commentaire ou un fichier de réglages livré. On cherche dans les
 * sources du plugin, y compris quand le nombre est collé au texte (« "toutes les " + n + " ticks" »).
 */
class AccordDesTicksTest {

    /** « toutes les » puis, dans la même instruction (sans « ; »), le mot « tick(s) ». */
    static final Pattern FEMININ = Pattern.compile("(?is)toutes\\s+les\\s+[^;]{0,80}?\\bticks?\\b");

    private static Path plugin() {
        for (Path p : List.of(Path.of(""), Path.of("plugin"))) {
            if (Files.isDirectory(p.resolve("src/main/java/fr/leqg"))) {
                return p;
            }
        }
        throw new AssertionError("sources du plugin introuvables depuis " + Path.of("").toAbsolutePath());
    }

    @Test
    void leMotifReconnaitLesFautes() {
        assertTrue(FEMININ.matcher("instantané toutes les 4 ticks").find());
        assertTrue(FEMININ.matcher("mis à jour toutes les \" + s.sidebar().periodTicks()\n          + \" ticks, ").find());
        assertTrue(FEMININ.matcher("(toutes les ~4 ticks)").find());
        assertTrue(!FEMININ.matcher("instantané tous les 4 ticks").find());
        assertTrue(!FEMININ.matcher("toutes les \" + seconds + \" s\");\n long ticks = 20").find());
        assertTrue(!FEMININ.matcher("toutes les lignes, periodTicks()").find());
    }

    @Test
    void aucunTicksAuFeminin() throws IOException {
        Path root = plugin();
        List<String> found = new ArrayList<>();
        for (Path dir : List.of(root.resolve("src/main/java"), root.resolve("src/main/resources"))) {
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path f : files.filter(Files::isRegularFile).toList()) {
                    String name = f.getFileName().toString();
                    if (!name.endsWith(".java") && !name.endsWith(".yml") && !name.endsWith(".txt")) {
                        continue;
                    }
                    String text = Files.readString(f, StandardCharsets.UTF_8);
                    Matcher m = FEMININ.matcher(text);
                    while (m.find()) {
                        found.add(root.relativize(f) + " : « " + m.group().replaceAll("\\s+", " ") + " »");
                    }
                }
            }
        }
        assertEquals(List.of(), found, "écrire « tous les N ticks »");
    }
}
