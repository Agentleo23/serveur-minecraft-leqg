package fr.leqg.minijeux.jeux.parkour;

import org.junit.jupiter.api.Test;

/** Écrit la faisabilité des puits ; seulement avec {@code -Dparkour.trace=<carte>}. */
class TracePuitsTest {
    @Test
    void ecrire() {
        String c = System.getProperty("parkour.trace");
        if (c == null || CarteParkour.lire(c).mode() != Mode.DROPPER) {
            return;
        }
        Chute ch = (Chute) CarteParkour.lire(c).dessiner(42);
        for (Niveau n : ch.niveaux()) {
            Trajectoire.Resultat r = Trajectoire.calculer(ch.maquette(), n);
            System.out.println("PUITS " + n.numero() + " " + n.nom() + " faisable=" + r.faisable() + " droit="
                    + r.droit() + " ticks=" + r.ticks());
        }
    }
}
