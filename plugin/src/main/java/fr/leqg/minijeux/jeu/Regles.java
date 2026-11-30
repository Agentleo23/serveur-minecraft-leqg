package fr.leqg.minijeux.jeu;

import org.bukkit.GameMode;

/**
 * Les règles d'un jeu, appliquées par le cadre (thread principal).
 *
 * @param pvp           les joueurs peuvent se taper dessus
 * @param casser        casser des blocs (ceux de la carte ou posés)
 * @param poser         poser des blocs
 * @param faim          la faim descend
 * @param chute         dégâts de chute
 * @param artisanat     fabriquer des objets
 * @param jeter         jeter des objets au sol
 * @param mode          mode de jeu pendant la partie
 * @param dureeMaxSec   durée maximale d'une partie (0 = sans limite)
 * @param spectateurs   les joueurs du salon peuvent regarder (/qg regarder)
 * @param explosions    la TNT et les boules de feu explosent (le jeu choisit les blocs qu'elles cassent :
 *                      {@link Jeu#explosion})
 */
public record Regles(boolean pvp, boolean casser, boolean poser, boolean faim, boolean chute, boolean artisanat,
                     boolean jeter, GameMode mode, int dureeMaxSec, boolean spectateurs, boolean explosions) {

    /** Sans explosions. */
    public Regles(boolean pvp, boolean casser, boolean poser, boolean faim, boolean chute, boolean artisanat,
                  boolean jeter, GameMode mode, int dureeMaxSec, boolean spectateurs) {
        this(pvp, casser, poser, faim, chute, artisanat, jeter, mode, dureeMaxSec, spectateurs, false);
    }

    /** Rien n'est permis (base sûre). */
    public static Regles prudentes() {
        return new Regles(false, false, false, false, false, false, false, GameMode.ADVENTURE, 300, true);
    }
}
