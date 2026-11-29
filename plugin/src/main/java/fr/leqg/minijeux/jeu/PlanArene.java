package fr.leqg.minijeux.jeu;

import org.bukkit.generator.ChunkGenerator;

import java.util.List;

/**
 * La carte d'une partie, entièrement générée par le code (rien à télécharger ni à envoyer sur l'hébergeur) : le
 * générateur des chunks et ce qu'il faut savoir pour jouer dessus.
 *
 * @param generateur    les chunks de l'arène (le vide autour)
 * @param apparitions   un point d'apparition par joueur (réutilisés en boucle s'il y a plus de joueurs)
 * @param spectateurs   où arrivent les spectateurs
 * @param bordure       taille de la bordure du monde (blocs), centrée sur {@code centreX}/{@code centreZ}
 * @param yElimination  sous cette hauteur, un joueur est éliminé (chute dans le vide)
 * @param rayonChunks   chunks à charger avant d'y mettre les joueurs (autour du centre)
 */
public record PlanArene(ChunkGenerator generateur, List<Point> apparitions, Point spectateurs, double centreX,
                        double centreZ, double bordure, int yElimination, int rayonChunks) {

    public PlanArene {
        if (apparitions.isEmpty()) {
            throw new IllegalArgumentException("au moins un point d'apparition");
        }
        apparitions = List.copyOf(apparitions);
    }

    /** Point d'apparition du n-ième joueur. */
    public Point apparition(int n) {
        return apparitions.get(Math.floorMod(n, apparitions.size()));
    }

    /** Un point d'une carte (sans monde : celui de la partie). */
    public record Point(double x, double y, double z, float yaw, float pitch) {
    }
}
