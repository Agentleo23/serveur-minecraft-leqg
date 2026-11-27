package fr.leqg.monde.marchand;

import fr.leqg.monde.util.ItemDef;

import java.util.List;

/**
 * Une marchandise d'Orvin (marchand.yml).
 *
 * @param id           identifiant (clé YAML)
 * @param chapterMin   premier chapitre où elle peut apparaître
 * @param chapterMax   dernier chapitre
 * @param weight       poids du tirage
 * @param stock        nombre d'échanges possibles pendant une visite (pour toute l'équipe)
 * @param result       ce qu'Orvin donne
 * @param price        ce qu'il demande (1 ou 2 lots)
 * @param sourceBiomes biomes où l'on trouve normalement l'objet : s'ils manquent dans la zone libérée,
 *                     l'offre devient plus probable (Orvin « a le flair »)
 * @param always       toujours proposée (si le chapitre convient)
 */
public record OfferDef(String id, int chapterMin, int chapterMax, double weight, int stock, ItemDef result,
                       List<ItemDef> price, List<String> sourceBiomes, boolean always) {

    public OfferDef {
        price = List.copyOf(price);
        sourceBiomes = List.copyOf(sourceBiomes);
        stock = Math.max(1, stock);
    }

    public boolean availableAt(int chapter) {
        return chapter >= chapterMin && chapter <= chapterMax;
    }
}
