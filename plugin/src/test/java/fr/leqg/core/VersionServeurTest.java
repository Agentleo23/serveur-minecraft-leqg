package fr.leqg.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VersionServeurTest {

    private static final String MOTD = "§3≈ §b§lLEQG§r §8• §a§lSurvie§r §3≈\n§7Un monde immense à explorer, entre potes";

    @Test
    void laVersionAuBoutDeLaPremiereLigne() {
        assertEquals("§3≈ §b§lLEQG§r §8• §a§lSurvie§r §3≈§r §8· §7v2.3.1\n§7Un monde immense à explorer, entre potes",
                VersionServeur.motd(MOTD, "2.3.1"));
        assertEquals("A Minecraft Server§r §8· §7v2.3.1", VersionServeur.motd("A Minecraft Server", "2.3.1"));
        assertEquals("§bLEQG §7v2.3.1 §8!", VersionServeur.motd("§bLEQG §7{version} §8!", "2.3.1"), "{version} : à sa place");
        String once = VersionServeur.motd(MOTD, "2.3.1");
        assertEquals(once, VersionServeur.motd(once, "2.3.1"), "jamais deux fois");
    }

    @Test
    void laLigneDuTab() {
        assertEquals("<dark_gray>LEQG 2.3.1 · Minecraft 26.3</dark_gray>", VersionServeur.ligneTab("2.3.1", "26.3"));
        VersionServeur v = new VersionServeur(() -> "2.3.1", () -> "26.3");
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        assertEquals("LEQG 2.3.1 · Minecraft 26.3", plain.serialize(v.sousLePied(Component.empty())));
        assertEquals("pied\nLEQG 2.3.1 · Minecraft 26.3", plain.serialize(v.sousLePied(Component.text("pied"))));
    }
}
