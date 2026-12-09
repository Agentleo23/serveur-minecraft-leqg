package fr.leqg.minijeux.jeux.parkour;

import org.junit.jupiter.api.Test;

/** Écrit les appuis d'un parcours (pour le dessiner) ; seulement avec {@code -Dparkour.trace=<carte>}. */
class TraceParkourTest {
    @Test
    void ecrire() {
        String c = System.getProperty("parkour.trace");
        if (c == null) {
            return;
        }
        Parcours pc = (Parcours) CarteParkour.lire(c).dessiner(42);
        for (int i = 0; i < pc.appuis().size(); i++) {
            Plateforme p = pc.appuis().get(i);
            System.out.println("APPUI " + i + " " + p + (i > 0 ? String.format(" diff=%.2f",
                    CartesParkourTest.difficulte(pc.appuis().get(i - 1), p)) : ""));
        }
    }
}
