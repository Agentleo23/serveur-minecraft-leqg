package fr.leqg.minijeux.jeux.deathrun;

/** Un bloc d'une carte et un état (« minecraft:iron_trapdoor[…] », ou vide quand l'état ne compte pas). */
public record Bloc(int x, int y, int z, String etat) {

    public boolean meme(int bx, int by, int bz) {
        return x == bx && y == by && z == bz;
    }
}
