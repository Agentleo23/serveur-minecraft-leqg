package fr.leqg.social;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PrivateCommandTest {

    private static final Set<String> DIRECT = Set.of("msg", "tell", "w");
    private static final Set<String> TEAM = Set.of("teammsg", "tm");
    private static final Set<String> PUB = Set.of("me");

    private static PrivateCommand parse(String line) {
        return PrivateCommand.parse(line, DIRECT, TEAM, PUB);
    }

    @Test
    void messageDirect() {
        PrivateCommand pc = parse("/msg Bob salut toi");
        assertEquals(PrivateCommand.Type.DIRECT, pc.type());
        assertEquals("msg", pc.label());
        assertEquals("Bob", pc.target());
        assertEquals("salut toi", pc.message());
        assertEquals("/msg Bob ***", pc.withMessage("/msg Bob salut toi", "***"));
    }

    @Test
    void espaceDeNomsMajusculesEtEspaces() {
        PrivateCommand pc = parse("/MINECRAFT:Tell   Alice    coucou  là");
        assertEquals("tell", pc.label());
        assertEquals("Alice", pc.target());
        assertEquals("coucou  là", pc.message());
        assertEquals("/MINECRAFT:Tell   Alice    [x]", pc.withMessage("/MINECRAFT:Tell   Alice    coucou  là", "[x]"));
    }

    @Test
    void equipeEtEmote() {
        PrivateCommand team = parse("/tm on attaque à l'aube");
        assertEquals(PrivateCommand.Type.TEAM, team.type());
        assertNull(team.target());
        assertEquals("on attaque à l'aube", team.message());
        PrivateCommand me = parse("/me danse la gigue");
        assertEquals(PrivateCommand.Type.PUBLIC, me.type());
        assertEquals("danse la gigue", me.message());
    }

    @Test
    void ignoreLeReste() {
        assertNull(parse("/msg"));
        assertNull(parse("/msg Bob"));
        assertNull(parse("/msg Bob    "));
        assertNull(parse("/give Bob diamond"));
        assertNull(parse("/message Bob salut")); // pas dans la liste
        assertNull(parse("msg Bob salut"));      // pas une commande
        assertNull(parse("/"));
        assertNull(parse(null));
    }
}
