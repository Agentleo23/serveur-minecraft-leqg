package fr.leqg.core.admin;

import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Menu admin : seuls les vrais clics de souris déclenchent un bouton (jamais une touche ni un double-clic). */
class MenuClicsTest {

    @Test
    void seulsLesClicsDeSourisDeclenchentUnBouton() {
        Set<ClickType> actifs = EnumSet.noneOf(ClickType.class);
        for (ClickType c : ClickType.values()) {
            if (Menu.pressesButton(c)) {
                actifs.add(c);
            }
        }
        assertEquals(EnumSet.of(ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT), actifs,
                "touche de la barre d'objets, Q, Ctrl+Q, F, double-clic, clic molette : aucune action");
    }
}
