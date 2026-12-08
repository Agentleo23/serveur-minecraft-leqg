package fr.leqg.minijeux.jeux.defense;

/**
 * Une barricade (logique pure) : les planches clouées dans une ouverture du QG. Les monstres les arrachent une à une
 * (la plus haute d'abord), les joueurs les reclouent (la plus basse d'abord). Les monstres n'entrent que par une
 * ouverture sans planche.
 */
public final class Barricade {

    private final int max;
    private int planches;

    public Barricade(int max) {
        this.max = Math.max(1, max);
        this.planches = this.max;
    }

    public int max() {
        return max;
    }

    /** Les planches en place : celles d'indice 0 à {@code planches() - 1}. */
    public int planches() {
        return planches;
    }

    public boolean ouverte() {
        return planches == 0;
    }

    public boolean entiere() {
        return planches == max;
    }

    /**
     * Arrache une planche.
     *
     * @return l'indice de la planche arrachée, ou -1 s'il n'y en a plus
     */
    public int arracher() {
        if (planches == 0) {
            return -1;
        }
        return --planches;
    }

    /**
     * Recloue une planche.
     *
     * @return l'indice de la planche reclouée, ou -1 si la barricade est entière
     */
    public int reclouer() {
        if (planches == max) {
            return -1;
        }
        return planches++;
    }

    /** Tout reclouer (achat) : le nombre de planches remises. */
    public int toutReclouer() {
        int n = max - planches;
        planches = max;
        return n;
    }
}
