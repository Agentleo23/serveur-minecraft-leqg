package fr.leqg.core.espace;

import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Ce que le module mini-jeux offre au noyau quand il tourne : le salon où arrivent les joueurs, ce qu'il faut faire à
 * leur arrivée et avant leur retour, et ses commandes de joueur. Sans module (mode sécurité, module en erreur), le
 * noyau refuse les départs mais rend toujours les coffres.
 */
public interface MiniJeuxPorte {

    /** null si l'on peut partir aux mini-jeux, sinon pourquoi c'est fermé (MiniMessage). */
    @Nullable String fermeture(Player player);

    /** Le point d'arrivée au salon (monde chargé), null s'il n'est pas prêt. */
    @Nullable Location arrivee();

    /** Le joueur vient d'arriver au salon (état vidé) : objets du salon, tableau, temps et météo… */
    void arrive(Player player);

    /** Le joueur va rentrer en survie : il quitte sa file d'attente ou sa partie (abandon), ses menus se ferment. */
    void quitte(Player player);

    /** Où réapparaît un joueur des mini-jeux qui meurt quand même (/kill…) : sa partie ou le salon. */
    @Nullable Location reapparition(Player player);

    /** Secondes de préparation avant le départ (le joueur ne doit pas bouger). */
    int preparationSecondes();

    /** Secondes sans dégâts exigées avant le départ. */
    int combatSecondes();

    /** /qg &lt;jeux|rejoindre|quitter|regarder…&gt; et /minijeux pour un joueur déjà aux mini-jeux. */
    void commande(Player player, String label, String[] args);

    List<String> completer(CommandSender sender, String[] args);
}
