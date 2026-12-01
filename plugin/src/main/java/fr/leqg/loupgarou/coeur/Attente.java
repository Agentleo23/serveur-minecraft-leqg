package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Une décision qu'un joueur doit prendre avant que la partie continue (tir du Chasseur, successeur du Maire, choix
 * du Bouc Émissaire, Maire qui tranche une égalité). Tant qu'il en reste, la victoire n'est pas vérifiée.
 *
 * @param type   ce qu'il faut décider
 * @param qui    celui qui décide
 * @param choix  les joueurs qu'il peut désigner
 * @param numero numéro unique dans la partie (pour retrouver la décision après un redémarrage)
 */
public record Attente(Type type, UUID qui, List<UUID> choix, int numero) {

    public enum Type {
        /** Le Chasseur mort tire sur un vivant (ou ne tire pas). */
        CHASSEUR,
        /** Le Maire mort (ou l'Idiot gracié) désigne son successeur ; sans réponse, tirage au sort. */
        SUCCESSEUR,
        /** Le Bouc Émissaire mort choisit qui votera le lendemain. */
        BOUC,
        /** Le Maire tranche une égalité au vote ; sans réponse, second tour. */
        TRANCHE
    }

    public Attente {
        choix = List.copyOf(choix);
    }

    Map<String, Object> versMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type.name());
        m.put("qui", qui.toString());
        m.put("choix", Lecture.uuidsTexte(choix));
        m.put("numero", numero);
        return m;
    }

    static @Nullable Attente depuisMap(Map<?, ?> m) {
        Type t = Lecture.enumeration(Type.class, m.get("type"), null);
        UUID qui = Lecture.uuid(m.get("qui"));
        if (t == null || qui == null) {
            return null;
        }
        return new Attente(t, qui, Lecture.uuids(m.get("choix")), (int) Lecture.nombre(m.get("numero"), 0));
    }
}
