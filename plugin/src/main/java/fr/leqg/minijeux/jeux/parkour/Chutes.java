package fr.leqg.minijeux.jeux.parkour;

/**
 * Les trois dessins de puits (logique pure), du plus facile au plus dur, que chaque carte habille à sa façon (blocs,
 * rotation, miroir). Les tests vérifient qu'on peut finir chacun, et que le 2e et le 3e demandent de se diriger.
 */
final class Chutes {

    private Chutes() {
    }

    /** Les blocs des obstacles d'une carte. */
    record Obstacles(String plancher, String poutre, String poutre2, String lampe, String deco) {
    }

    /** 1 : des poutres et un grand trou ; l'eau partout au fond. */
    static Niveau facile(Puits p, Obstacles o, String nom) {
        p.poutreU(10, -3, o.poutre());
        p.poutreU(10, 3, o.poutre());
        p.lustre(-3, 0, 11, 15, o.lampe());
        p.lustre(3, 0, 11, 15, o.lampe());
        p.poutreV(20, -3, o.poutre2());
        p.poutreV(20, 3, o.poutre2());
        p.plancher(30, o.plancher(), new int[]{-2, -2, 2, 2});
        p.bloc(-4, 38, -4, o.deco());
        p.bloc(4, 38, 4, o.deco());
        p.poutreU(44, 0, o.poutre());
        return p.construire(1, nom, null);
    }

    /** 2 : trois planchers aux trous décalés : il faut glisser d'un trou à l'autre. */
    static Niveau moyen(Puits p, Obstacles o, String nom) {
        p.plancher(6, o.plancher(), new int[]{-4, -4, -1, -1});
        p.lustre(2, 2, 7, 10, o.lampe());
        p.plancher(20, o.plancher(), new int[]{-2, -2, 1, 1});
        p.poutreV(28, 3, o.poutre());
        p.plancher(36, o.plancher(), new int[]{0, 0, 3, 3});
        p.lustre(-3, -3, 37, 40, o.lampe());
        p.poutreU(46, -3, o.poutre2());
        return p.construire(2, nom, null);
    }

    /** 3 : des trous de plus en plus petits, des poutres en travers, et un petit bassin dans un coin. */
    static Niveau dur(Puits p, Obstacles o, String nom) {
        p.plancher(6, o.plancher(), new int[]{-4, 0, -2, 4});
        p.poutreV(14, -1, o.poutre());
        p.poutreV(14, 1, o.poutre());
        p.plancher(20, o.plancher(), new int[]{-3, 0, 0, 3});
        p.lustre(3, -3, 21, 25, o.lampe());
        p.plancher(30, o.plancher(), new int[]{-1, -1, 1, 1});
        p.poutreU(38, -2, o.poutre2());
        p.poutreU(38, 2, o.poutre2());
        p.plancher(44, o.plancher(), new int[]{-1, -3, 2, 0});
        return p.construire(3, nom, new int[]{-1, -2, 2, 0});
    }
}
