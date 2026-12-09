package fr.leqg.minijeux.jeux.parkour;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Contre-vérification sceptique du Parkour et Dropper. */
class SceptiqueParkourTest {

    /**
     * Aucune lave ni feu de camp où un coureur pourrait se tenir sans être compté tombé (au-dessus du seuil de sa
     * section et près de ses appuis) : il brûlerait sans fin (les dégâts sont annulés, pas les flammes).
     */
    @Test
    void aucuneLaveNiFeuOuLOnResteSansEtreRamene() {
        for (CarteParkour c : CarteParkour.du(Mode.PARKOUR)) {
            for (long graine : new long[]{1, 7, 42, 1234, 99999}) {
                Parcours pc = (Parcours) c.dessiner(graine);
                List<String> fautes = new ArrayList<>();
                pc.maquette().pourChaque((x, y, z, etat) -> {
                    if (!(etat.contains("lava") || etat.contains("campfire") || etat.contains("fire"))) {
                        return;
                    }
                    for (int k = 0; k < pc.etapes(); k++) {
                        // les pieds dans le bloc (lave) ou posés dessus (feu de camp)
                        double pieds = etat.contains("lava") ? y + 0.5 : y + 0.5;
                        if (!pc.perdu(k, x + 0.5, pieds, z + 0.5)) {
                            fautes.add(etat + " en " + x + "," + y + "," + z + " (section " + k + ")");
                            return;
                        }
                    }
                });
                assertTrue(fautes.isEmpty(), c.nom() + " graine " + graine + " : " + fautes.size() + " : "
                        + fautes.subList(0, Math.min(8, fautes.size())));
            }
        }
    }

    /** « Plus qu'une seconde » (jamais « Plus que 1 seconde »), « Plus que 60 secondes ». */
    @Test
    void plusQueAccordé() {
        assertEquals("Plus qu'une seconde", PartieParkour.plusQue(1));
        assertEquals("Plus que 2 secondes", PartieParkour.plusQue(2));
        assertEquals("Plus que 60 secondes", PartieParkour.plusQue(60));
    }

    /**
     * Le décor change avec la graine de chaque partie (arbres, maisons, rochers) : rien au-dessus des sauts, aucun décor
     * où tenir debout près du parcours, et chaque puits faisable, sur beaucoup de graines (pas seulement celle des
     * autres tests).
     */
    @Test
    void leDecorDeToutesLesGrainesResteJuste() {
        for (CarteParkour c : CarteParkour.du(Mode.PARKOUR)) {
            for (long graine = 0; graine < 30; graine++) {
                Parcours pc = (Parcours) c.dessiner(graine * 7919 + 3);
                try {
                    CartesParkourTest.rienAuDessusDesSauts(pc);
                    CartesParkourTest.leDecorNeSertPasDAppui(pc);
                } catch (AssertionError e) {
                    throw new AssertionError("graine " + (graine * 7919 + 3) + " : " + e.getMessage(), e);
                }
            }
        }
        for (CarteParkour c : CarteParkour.du(Mode.DROPPER)) {
            for (long graine = 0; graine < 30; graine++) {
                Chute ch = (Chute) c.dessiner(graine * 7919 + 3);
                for (Niveau n : ch.niveaux()) {
                    assertTrue(Trajectoire.calculer(ch.maquette(), n).faisable(), c.nom() + " graine "
                            + (graine * 7919 + 3) + " : " + n.nom() + " impossible");
                }
            }
        }
    }
}
