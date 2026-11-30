package fr.leqg.minijeux.jeu;

import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;

/**
 * Un menu propre à un jeu (la boutique du BedWars…). Tous ses clics sont annulés par le cadre : rien n'en sort ni n'y
 * entre ; un clic gauche ou droit dans le menu est passé au jeu au tick suivant (thread principal). Le menu vérifie
 * lui-même que le joueur est toujours en jeu dans son arène ({@link Partie#dansLArene}) avant d'agir.
 */
public interface MenuDeJeu extends InventoryHolder {

    /**
     * @param slot  la case du menu
     * @param droit clic droit (sinon gauche)
     * @param maj   avec Maj enfoncée
     */
    void clic(Player p, int slot, boolean droit, boolean maj);
}
