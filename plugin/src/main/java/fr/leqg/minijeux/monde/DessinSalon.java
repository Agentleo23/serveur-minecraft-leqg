package fr.leqg.minijeux.monde;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

/**
 * Le salon des mini-jeux par défaut (logique pure, testée) : une grande plateforme flottante de 25 × 25 blocs au
 * niveau 64, bordée de bleu clair, avec des lanternes marines, une étoile au centre (le point d'arrivée) et un mur
 * invisible (barrières) tout autour pour ne pas tomber. L'admin peut ensuite le décorer en créatif : il n'est dessiné
 * qu'une fois (ou par {@code /leqg minijeux salon regenerer}).
 */
public final class DessinSalon implements Dessin {

    /** Demi-côté de la plateforme. */
    public static final int RAYON = 12;
    /** Hauteur du sol. */
    public static final int SOL = 64;
    /** Hauteur du mur invisible au-dessus du sol. */
    static final int MUR = 3;

    @Override
    public int minX() {
        return -RAYON;
    }

    @Override
    public int maxX() {
        return RAYON;
    }

    @Override
    public int minY() {
        return SOL - 1;
    }

    @Override
    public int maxY() {
        return SOL + MUR;
    }

    @Override
    public int minZ() {
        return -RAYON;
    }

    @Override
    public int maxZ() {
        return RAYON;
    }

    @Override
    public @Nullable Material bloc(int x, int y, int z) {
        if (!contient(x, y, z)) {
            return null;
        }
        int ax = Math.abs(x);
        int az = Math.abs(z);
        boolean bord = ax == RAYON || az == RAYON;
        if (y == SOL - 1) {
            // sous-couche : de la pierre lisse, pour que la plateforme ait de l'épaisseur
            return Material.SMOOTH_STONE;
        }
        if (y == SOL) {
            if (bord) {
                return Material.LIGHT_BLUE_CONCRETE;
            }
            if (ax == 0 && az == 0) {
                return Material.SEA_LANTERN; // le point d'arrivée
            }
            if ((ax == RAYON - 3 && az == RAYON - 3)) {
                return Material.SEA_LANTERN; // quatre lanternes près des coins
            }
            if ((ax == 0 && az <= 2) || (az == 0 && ax <= 2)) {
                return Material.PURPLE_CONCRETE; // une petite étoile violette autour de l'arrivée
            }
            return (ax + az) % 2 == 0 ? Material.SMOOTH_QUARTZ : Material.WHITE_CONCRETE;
        }
        // au-dessus du bord : mur invisible
        return bord ? Material.BARRIER : null;
    }
}
