package fr.leqg.minijeux.jeu;

import java.util.UUID;

/** Des participants pour les tests (élimination et départ sont réservés au cadre). */
public final class JoueursDeTest {

    private JoueursDeTest() {
    }

    public static Participant p(UUID id, String nom, int numero) {
        return new Participant(id, nom, numero);
    }

    public static void eliminer(Participant p, int rang) {
        p.eliminer(rang);
    }

    public static void partir(Participant p, int rang) {
        p.partir(rang);
    }
}
