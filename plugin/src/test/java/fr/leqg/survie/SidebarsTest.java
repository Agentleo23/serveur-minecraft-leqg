package fr.leqg.survie;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.RenderType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le tableau LEQG d'un joueur garde ce que le tableau principal affiche dans la liste des joueurs (touche Tab) et sous
 * les pseudos : « /scoreboard objectives setdisplay list morts » ne disparaît pas pour ceux qui voient le tableau à
 * droite. Rien n'est renvoyé quand rien n'a changé.
 */
class SidebarsTest {

    private static final Criteria DUMMY = FakeScoreboard.criteria("dummy");
    private static final Set<String> ONLINE = Set.of("Alice", "Bob");

    private FakeScoreboard main;
    private FakeScoreboard player;

    @BeforeEach
    void boards() {
        main = new FakeScoreboard();
        player = new FakeScoreboard();
        // le tableau LEQG du joueur : ses lignes à droite
        FakeScoreboard.Obj side = player.add(Sidebars.OBJECTIVE, "LEQG Survie", RenderType.INTEGER);
        player.show(DisplaySlot.SIDEBAR, side);
        for (int i = 0; i < 3; i++) {
            side.scores.put("leqg_l" + i, 3 - i);
        }
    }

    private void mirror(Set<String> online) {
        Sidebars.mirrorDisplays(player.board, main.board, online, DUMMY);
    }

    @Test
    void rienAfficheRienRecopie() {
        mirror(ONLINE);
        assertEquals(List.of(), player.writes);
        assertEquals(Set.of(Sidebars.OBJECTIVE), player.objectives.keySet());
    }

    @Test
    void compteurDeMortsDansLaListeDesJoueurs() {
        FakeScoreboard.Obj morts = main.add("morts", "Morts", RenderType.INTEGER);
        main.show(DisplaySlot.PLAYER_LIST, morts);
        morts.scores.put("Alice", 3);
        morts.scores.put("Bob", 0);
        morts.scores.put("Absent", 7); // hors ligne : pas dans la liste des joueurs

        mirror(ONLINE);
        FakeScoreboard.Obj copy = player.get("leqg_liste");
        assertNotNull(copy, "objectif recopié");
        assertSame(copy, player.slots.get(DisplaySlot.PLAYER_LIST), "affiché dans la liste des joueurs");
        assertSame(DUMMY, copy.criteria, "critère dummy : les scores ne viennent que du tableau principal");
        assertEquals(Component.text("Morts"), copy.title);
        assertEquals(RenderType.INTEGER, copy.render);
        assertEquals(Map.of("Alice", 3, "Bob", 0), copy.scores);
        // à droite, toujours le tableau LEQG, avec ses lignes intactes
        assertSame(player.get(Sidebars.OBJECTIVE), player.slots.get(DisplaySlot.SIDEBAR));
        assertEquals(Map.of("leqg_l0", 3, "leqg_l1", 2, "leqg_l2", 1), player.get(Sidebars.OBJECTIVE).scores);
        assertNull(player.slots.get(DisplaySlot.BELOW_NAME));

        player.writes.clear();
        mirror(ONLINE);
        assertEquals(List.of(), player.writes, "rien n'a changé : rien n'est renvoyé");

        morts.scores.put("Alice", 4);
        mirror(ONLINE);
        assertEquals(List.of("score leqg_liste Alice 4"), player.writes, "seul le score qui change part");
    }

    @Test
    void vieEnCoeursSousLesPseudosAvecSesFormats() {
        FakeScoreboard.Obj vie = main.add("vie", "❤", RenderType.HEARTS);
        vie.format = NumberFormat.styled(Style.style(NamedTextColor.RED));
        main.show(DisplaySlot.BELOW_NAME, vie);
        vie.scores.put("Alice", 20);
        vie.scores.put("Bob", 7);
        vie.formats.put("Bob", NumberFormat.fixed(Component.text("blessé")));

        mirror(ONLINE);
        FakeScoreboard.Obj copy = player.get("leqg_sous_pseudo");
        assertNotNull(copy);
        assertSame(copy, player.slots.get(DisplaySlot.BELOW_NAME));
        assertEquals(RenderType.HEARTS, copy.render);
        assertEquals(vie.format, copy.format);
        assertEquals(Map.of("Alice", 20, "Bob", 7), copy.scores);
        assertEquals(Map.of("Bob", NumberFormat.fixed(Component.text("blessé"))), copy.formats);

        // l'admin change le rendu, le titre et retire le format d'un score
        vie.render = RenderType.INTEGER;
        vie.title = Component.text("PV");
        vie.formats.remove("Bob");
        player.writes.clear();
        mirror(ONLINE);
        assertEquals(RenderType.INTEGER, copy.render);
        assertEquals(Component.text("PV"), copy.title);
        assertEquals(Map.of(), copy.formats);
        assertEquals(3, player.writes.size(), player.writes.toString());
    }

    @Test
    void lesDeuxEmplacementsAvecLeMemeObjectif() {
        FakeScoreboard.Obj vie = main.add("vie", "Vie", RenderType.HEARTS);
        main.show(DisplaySlot.PLAYER_LIST, vie);
        main.show(DisplaySlot.BELOW_NAME, vie);
        vie.scores.put("Alice", 18);

        mirror(ONLINE);
        assertEquals(Map.of("Alice", 18), player.get("leqg_liste").scores);
        assertEquals(Map.of("Alice", 18), player.get("leqg_sous_pseudo").scores);
        assertSame(player.get("leqg_liste"), player.slots.get(DisplaySlot.PLAYER_LIST));
        assertSame(player.get("leqg_sous_pseudo"), player.slots.get(DisplaySlot.BELOW_NAME));
    }

    @Test
    void autreObjectifPuisPlusRien() {
        FakeScoreboard.Obj morts = main.add("morts", "Morts", RenderType.INTEGER);
        morts.scores.put("Alice", 3);
        morts.scores.put("Bob", 1);
        main.show(DisplaySlot.PLAYER_LIST, morts);
        mirror(ONLINE);

        // « /scoreboard objectives setdisplay list kills » : Bob n'y a pas de score
        FakeScoreboard.Obj kills = main.add("kills", "Victimes", RenderType.INTEGER);
        kills.scores.put("Alice", 2);
        main.show(DisplaySlot.PLAYER_LIST, kills);
        mirror(ONLINE);
        FakeScoreboard.Obj copy = player.get("leqg_liste");
        assertEquals(Component.text("Victimes"), copy.title);
        assertEquals(Map.of("Alice", 2), copy.scores);

        // « /scoreboard objectives setdisplay list » : plus rien dans la liste
        main.show(DisplaySlot.PLAYER_LIST, null);
        mirror(ONLINE);
        assertNull(player.get("leqg_liste"));
        assertNull(player.slots.get(DisplaySlot.PLAYER_LIST));
        assertTrue(player.writes.contains("retrait leqg_liste"), player.writes.toString());
        assertSame(player.get(Sidebars.OBJECTIVE), player.slots.get(DisplaySlot.SIDEBAR), "le tableau à droite reste");
    }

    @Test
    void joueurPartiOuScoreRetire() {
        FakeScoreboard.Obj morts = main.add("morts", "Morts", RenderType.INTEGER);
        morts.scores.put("Alice", 3);
        morts.scores.put("Bob", 1);
        main.show(DisplaySlot.PLAYER_LIST, morts);
        mirror(ONLINE);

        mirror(Set.of("Alice")); // Bob s'est déconnecté
        assertEquals(Map.of("Alice", 3), player.get("leqg_liste").scores);

        morts.scores.remove("Alice"); // « /scoreboard players reset Alice morts »
        mirror(Set.of("Alice"));
        assertEquals(Map.of(), player.get("leqg_liste").scores);
        assertEquals(Map.of("leqg_l0", 3, "leqg_l1", 2, "leqg_l2", 1), player.get(Sidebars.OBJECTIVE).scores,
                "les lignes du tableau à droite ne sont jamais touchées");
    }

    @Test
    void objectifRecopieRemisDansSonEmplacement() {
        FakeScoreboard.Obj morts = main.add("morts", "Morts", RenderType.INTEGER);
        main.show(DisplaySlot.PLAYER_LIST, morts);
        mirror(ONLINE);
        player.show(DisplaySlot.PLAYER_LIST, null); // un autre plugin l'a retiré de la liste
        mirror(ONLINE);
        assertSame(player.get("leqg_liste"), player.slots.get(DisplaySlot.PLAYER_LIST));
    }

    @Test
    void nomsDesObjectifsRecopies() {
        assertEquals(List.of(DisplaySlot.PLAYER_LIST, DisplaySlot.BELOW_NAME), Sidebars.MIRRORED_SLOTS);
        assertEquals("leqg_liste", Sidebars.mirrorName(DisplaySlot.PLAYER_LIST));
        assertEquals("leqg_sous_pseudo", Sidebars.mirrorName(DisplaySlot.BELOW_NAME));
    }
}
