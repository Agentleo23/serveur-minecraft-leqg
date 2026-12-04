package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.entity.Player;

/**
 * La porte vers une partie de Dessine et devine depuis le reste du plugin (la partie elle-même reste dans son paquet) :
 * le chat des salons, et pour le banc de test, l'état de la partie et le pinceau tenu par le dessinateur.
 */
public final class PorteDessine {

    private PorteDessine() {
    }

    /** Si c'est une partie de Dessine et devine, le message lui est donné ; sinon rien. */
    public static boolean ecrire(Partie partie, Player p, String texte) {
        if (partie.jeu() instanceof PartieDessine d) {
            d.ecrire(p, texte);
            return true;
        }
        return false;
    }

    /**
     * L'état d'une partie (banc de test) : « phase=DESSIN dessinateur=Alice mot=chat trouveurs=Bob,Carl peintes=37
     * points=Alice:4,Bob:10 », ou null si ce n'est pas une partie de Dessine et devine.
     */
    public static @org.jetbrains.annotations.Nullable String etat(Partie partie) {
        if (!(partie.jeu() instanceof PartieDessine d)) {
            return null;
        }
        java.util.UUID u = d.dessinateur();
        org.bukkit.entity.Player p = u == null ? null : org.bukkit.Bukkit.getPlayer(u);
        StringBuilder pts = new StringBuilder();
        d.points().forEach((id, n) -> {
            org.bukkit.OfflinePlayer o = org.bukkit.Bukkit.getOfflinePlayer(id);
            pts.append(pts.isEmpty() ? "" : ",").append(o.getName()).append(':').append(n);
        });
        Mots.Mot m = d.mot();
        return "phase=" + d.phase() + " dessinateur=" + (p == null ? "-" : p.getName()) + " mot="
                + (m == null ? "-" : m.texte().replace(' ', '_')) + " difficulte=" + (m == null ? "-" : m.difficulte())
                + " trouveurs=" + d.trouveursNoms() + " peintes=" + d.planche().peintes() + " points=" + pts
                + " tableau=" + d.carte().x0() + "," + d.carte().y0() + "," + d.carte().zTableau();
    }

    /** Le dessinateur garde le clic droit pendant {@code ms} (banc de test) ; false si ce n'est pas possible. */
    public static boolean pinceau(Partie partie, long ms, boolean gomme) {
        if (!(partie.jeu() instanceof PartieDessine d) || d.phase() != PartieDessine.Phase.DESSIN) {
            return false;
        }
        d.peindrePendant(ms, gomme);
        return true;
    }
}
