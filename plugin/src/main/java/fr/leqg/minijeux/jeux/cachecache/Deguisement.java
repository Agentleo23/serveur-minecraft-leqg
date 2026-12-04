package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.monde.maquette.Maquette;

/**
 * Un déguisement du Cache-cache (logique pure) : un bloc de la carte que le cacheur devient.
 *
 * @param id    identifiant court (« tonneau »)
 * @param nom   nom affiché, avec son article (« un tonneau »)
 * @param etat  l'état du bloc (« minecraft:barrel[facing=up,open=false] »), le même que dans le décor
 */
public record Deguisement(String id, String nom, String etat) {

    public Deguisement {
        etat = Maquette.norme(etat);
    }

    /** Le nom sans article, avec une majuscule (« Tonneau »), pour un menu. */
    public String titre() {
        String n = nom;
        for (String art : new String[]{"un ", "une ", "des ", "le ", "la ", "l'"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length());
                break;
            }
        }
        return n.isEmpty() ? n : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    /** Le nom sans article, en minuscules (« botte de foin ») : « Tu es déguisé en botte de foin ». */
    public String simple() {
        String t = titre();
        return t.isEmpty() ? t : Character.toLowerCase(t.charAt(0)) + t.substring(1);
    }

    /** L'identifiant du bloc sans propriétés (« minecraft:barrel »). */
    public String bloc() {
        return Maquette.id(etat);
    }
}
