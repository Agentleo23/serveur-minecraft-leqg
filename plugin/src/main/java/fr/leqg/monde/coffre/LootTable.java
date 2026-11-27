package fr.leqg.monde.coffre;

import fr.leqg.monde.util.ItemDef;
import fr.leqg.monde.util.Weighted;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Table de butin d'un Coffre de Brume (par chapitre). Chaque tirage choisit une entrée selon son poids
 * (sans remise : pas deux fois le même objet dans un coffre) et une quantité entre min et max.
 * Logique pure, testée.
 */
public record LootTable(int rollsMin, int rollsMax, List<Entry> entries) {

    /** Une entrée possible : l'objet (quantité ignorée), les bornes de quantité et le poids. */
    public record Entry(ItemDef item, int min, int max, double weight) {
        public Entry {
            min = Math.max(1, min);
            max = Math.max(min, max);
        }
    }

    public LootTable {
        rollsMin = Math.max(0, rollsMin);
        rollsMax = Math.max(rollsMin, rollsMax);
        entries = List.copyOf(entries);
    }

    /** Tire le contenu : liste d'objets avec quantité finale. */
    public List<ItemDef> roll(RandomGenerator rnd) {
        int rolls = rollsMin + (rollsMax > rollsMin ? rnd.nextInt(rollsMax - rollsMin + 1) : 0);
        List<ItemDef> out = new ArrayList<>();
        for (Entry e : Weighted.pickDistinct(entries, Entry::weight, rolls, rnd)) {
            int n = e.min() + (e.max() > e.min() ? rnd.nextInt(e.max() - e.min() + 1) : 0);
            out.add(new ItemDef(e.item().material(), n, e.item().enchants(), e.item().potion(), e.item().name()));
        }
        return out;
    }
}
