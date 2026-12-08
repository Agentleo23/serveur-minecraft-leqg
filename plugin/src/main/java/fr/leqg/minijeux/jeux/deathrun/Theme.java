package fr.leqg.minijeux.jeux.deathrun;

import java.util.List;

/**
 * Les matériaux d'une carte du Death Run (logique pure) : le parcours, ses murs, la fosse, la cabine du piégeur et les
 * pièces des pièges. Les états sont des blocs de Minecraft (« stone_bricks », « spruce_trapdoor »…).
 *
 * @param sols        le sol du couloir (choisi au hasard, un peu de variété)
 * @param bord        le sol au ras des murs
 * @param trappe      la trappe (identifiant : « spruce_trapdoor »)
 * @param dalle       les dalles sûres
 * @param dalleFelee  les dalles qui disparaissent (fêlées : on les reconnaît)
 * @param fragile     le sol qui s'effondre
 * @param fond        le fond de la fosse (lave, magma, neige…)
 * @param paroi       les parois de la fosse et les fondations
 * @param murBas      le bas du mur de gauche
 * @param mur         le mur de gauche
 * @param pilier      les piliers du mur de gauche (tous les six blocs)
 * @param murHaut     le haut du mur de gauche
 * @param murCabine   le mur sous la cabine et derrière elle
 * @param vitre       la vitre de la cabine
 * @param toit        le toit de la cabine
 * @param solCabine   le plancher de la cabine
 * @param pupitre     le pupitre sous chaque bouton
 * @param bouton      le bouton (identifiant : « stone_button »)
 * @param lampe       la lumière dans le toit de la cabine et des salles
 * @param torche      la lumière accrochée au mur de gauche (état complet, tournée vers le couloir)
 * @param plafond     le plafond au-dessus des chutes (enclumes, sable, glaçons)
 * @param machine     le carter des presses, des murs mobiles et des pendules
 * @param murMobile   les murs qui se referment
 * @param presse      la presse
 * @param escalier    les marches (identifiant : « stone_brick_stairs »)
 * @param herse       la herse du départ et la grille de la cabine
 * @param chute       ce qu'on voit dans le plafond au-dessus des chutes (enclumes, tonneaux, glace)
 * @param alerte      la bande au sol qui marque l'entrée et la sortie de chaque piège
 * @param glissant    posé sur la glace du piège « sol de glace » (une flaque noire, un tapis) ; vide : rien
 * @param foyer       le sol des pièges de feu (grille, netherrack) ; vide : le sol normal
 */
public record Theme(List<String> sols, String bord, String trappe, String dalle, String dalleFelee,
                    String fragile, String fond, String paroi, String murBas, String mur, String pilier,
                    String murHaut, String murCabine, String vitre, String toit, String solCabine, String pupitre,
                    String bouton, String lampe, String torche, String plafond, String machine, String murMobile,
                    String presse, String escalier, String herse, String chute, String alerte,
                    String glissant, String foyer) {

    public Theme {
        sols = List.copyOf(sols);
    }
}
