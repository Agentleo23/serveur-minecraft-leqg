package fr.leqg.core.command;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mode sécurité : « leqg chat », « leqg voix »… d'un module arrêté ne répondent plus « Sous-commande
 * inconnue ». La liste {@link AdminCommand#MODULE_SUBCOMMANDS} doit contenir exactement les sous-commandes que les
 * modules enregistrent : on les cherche dans le code source (chaque {@code new Subcommand("nom"} et chaque
 * {@code super("nom"} d'une classe qui étend Subcommand, hors du noyau).
 */
class SousCommandesDesModulesTest {

    private static final Pattern NEW_SUB = Pattern.compile("new\\s+Subcommand\\(\\s*\"([^\"]+)\"");
    private static final Pattern SUPER = Pattern.compile("super\\(\\s*\"([^\"]+)\"");

    private static Path sources() {
        for (Path p : List.of(Path.of("src", "main", "java"), Path.of("plugin", "src", "main", "java"))) {
            if (Files.isDirectory(p.resolve("fr/leqg"))) {
                return p.resolve("fr/leqg");
            }
        }
        throw new AssertionError("sources du plugin introuvables depuis " + Path.of("").toAbsolutePath());
    }

    /** nom de sous-commande → module qui l'enregistre (d'après le dossier du fichier), hors du noyau. */
    private static Map<String, String> declared(boolean core) throws IOException {
        Path root = sources();
        Map<String, String> out = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String rel = root.relativize(f).toString().replace('\\', '/');
                boolean isCore = rel.startsWith("core/") || !rel.contains("/");
                if (isCore != core) {
                    continue;
                }
                String text = Files.readString(f, StandardCharsets.UTF_8);
                List<Pattern> patterns = text.contains("extends Subcommand") ? List.of(NEW_SUB, SUPER) : List.of(NEW_SUB);
                for (Pattern p : patterns) {
                    Matcher m = p.matcher(text);
                    while (m.find()) {
                        out.put(m.group(1), moduleOf(rel));
                    }
                }
            }
        }
        return out;
    }

    private static String moduleOf(String rel) {
        if (rel.startsWith("social/voice/")) {
            return "voice";
        }
        if (rel.startsWith("social/")) {
            return "chat";
        }
        int slash = rel.indexOf('/');
        return slash < 0 ? "" : rel.substring(0, slash);
    }

    @Test
    void laListeContientChaqueSousCommandeDesModules() throws IOException {
        Map<String, String> found = declared(false);
        assertFalse(found.isEmpty());
        for (Map.Entry<String, String> e : found.entrySet()) {
            assertEquals(e.getValue(), AdminCommand.MODULE_SUBCOMMANDS.get(e.getKey()),
                    "sous-commande « " + e.getKey() + " » du module " + e.getValue() + " : à ajouter dans"
                            + " AdminCommand.MODULE_SUBCOMMANDS");
        }
        assertEquals(new TreeSet<>(found.keySet()), new TreeSet<>(AdminCommand.MODULE_SUBCOMMANDS.keySet()),
                "AdminCommand.MODULE_SUBCOMMANDS ne doit citer que des sous-commandes qui existent");
    }

    @Test
    void lesSousCommandesDuNoyauNeSontJamaisArretees() throws IOException {
        Set<String> core = declared(true).keySet();
        assertEquals(Set.of("info", "save", "reload", "diag", "debug", "redemarrer", "menu", "coffre", "maintenance", "maj"), core);
        for (String c : core) {
            assertFalse(AdminCommand.MODULE_SUBCOMMANDS.containsKey(c), c);
        }
    }

    @Test
    void reponseDUnModuleArreteParLeModeSecurite() {
        String text = Msg.plain(Msg.mm(AdminCommand.stoppedModule(true), Msg.p("m", "chat")));
        assertEquals("Mode sécurité : cette partie de LEQG est arrêtée (module chat). Répare data.yml puis redémarre le"
                + " serveur : voir /leqg diag partie.", text);
        assertFalse(text.contains("inconnue"), text);
        String failed = Msg.plain(Msg.mm(AdminCommand.stoppedModule(false), Msg.p("m", "voice")));
        assertEquals("Le module voice n'a pas démarré : cette commande est indisponible. Voir /leqg diag voice et la"
                + " console du démarrage.", failed);
    }

    @Test
    void aideEnModeSecurite() {
        // mode sécurité : aucun module démarré, aucune de leurs sous-commandes enregistrée
        List<String> all = AdminCommand.stoppedSubcommands(id -> false, Set.of("info", "diag"));
        assertEquals(new TreeSet<>(AdminCommand.MODULE_SUBCOMMANDS.keySet()).stream().toList(), all);
        assertEquals(List.of("chat", "discord", "lg", "minijeux", "voix"), all);
        // (le module discord démarre en fait aussi en mode sécurité : sa sous-commande est alors enregistrée)
        assertEquals(List.of("chat", "lg", "minijeux", "voix"),
                AdminCommand.stoppedSubcommands(id -> id.equals("discord"), Set.of("info", "diag", "discord")));
        // tout a démarré : rien d'indisponible
        assertEquals(List.of(), AdminCommand.stoppedSubcommands(id -> true, AdminCommand.MODULE_SUBCOMMANDS.keySet()));
        // seul le module vocal a échoué
        assertEquals(List.of("voix"), AdminCommand.stoppedSubcommands(id -> !id.equals("voice"), Set.of("chat")));
    }

    /** Les sous-commandes de « La Brume » n'existent plus : ni enregistrées, ni annoncées comme arrêtées. */
    @Test
    void plusDeSousCommandesDeLHistoire() throws IOException {
        Set<String> all = new TreeSet<>(declared(true).keySet());
        all.addAll(declared(false).keySet());
        for (String gone : List.of("reset", "lueurs", "cout", "victoire", "chapitre", "requete", "sanctuaire", "pnj",
                "quete", "brume", "bypass", "marchand", "evenement")) {
            assertFalse(all.contains(gone), gone);
            assertFalse(AdminCommand.MODULE_SUBCOMMANDS.containsKey(gone), gone);
        }
        // « coffre » (les Coffres de Brume) est revenu pour autre chose : les coffres de survie des mini-jeux, dans le
        // noyau (jamais arrêté, même en mode sécurité)
        assertTrue(declared(true).containsKey("coffre"));
        assertFalse(AdminCommand.MODULE_SUBCOMMANDS.containsKey("coffre"));
    }
}
