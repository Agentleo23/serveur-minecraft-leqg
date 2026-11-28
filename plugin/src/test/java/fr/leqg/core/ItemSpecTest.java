package fr.leqg.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Ce que le Cœur et les livraisons de quêtes prennent sur un joueur : les 36 cases de l'inventaire, puis la main
 * secondaire (dernière case de {@link ItemSpec#carriedSlots}), jamais l'armure. Logique pure : une case = un nombre
 * d'objets et « on a le droit de la prendre » (le noyau et les règles du Cœur en décident avant).
 */
class ItemSpecTest {

    /** 36 cases d'inventaire vides + la main secondaire (dernière case). */
    private static final int SLOTS = 37;
    private static final int OFF_HAND = SLOTS - 1;

    private static int[] amounts(int offHand, int... storage) {
        int[] a = new int[SLOTS];
        System.arraycopy(storage, 0, a, 0, storage.length);
        a[OFF_HAND] = offHand;
        return a;
    }

    private static boolean[] takeable(int[] amounts) {
        boolean[] ok = new boolean[amounts.length];
        for (int i = 0; i < amounts.length; i++) {
            ok[i] = amounts[i] > 0;
        }
        return ok;
    }

    @Test
    void torchesHeldInTheOffHandAreTakenAndTheRestStaysThere() {
        // le rite de l'Éveil réclame 14 torches ; le joueur les tient toutes dans la main secondaire (64)
        int[] a = amounts(64);
        int[] plan = ItemSpec.takePlan(a, takeable(a), 14);
        assertEquals(14, plan[OFF_HAND]);
        assertEquals(14, Arrays.stream(plan).sum());
        assertEquals(50, a[OFF_HAND] - plan[OFF_HAND], "le reste reste dans la main secondaire");
    }

    @Test
    void theInventoryIsUsedBeforeTheOffHand() {
        // 10 torches dans la barre d'action, 64 en main secondaire, 14 demandées : la main n'est entamée qu'en dernier
        int[] a = amounts(64, 10);
        int[] plan = ItemSpec.takePlan(a, takeable(a), 14);
        assertEquals(10, plan[0]);
        assertEquals(4, plan[OFF_HAND]);
        // assez dans l'inventaire : la main secondaire n'est pas touchée
        int[] b = amounts(64, 0, 0, 20);
        int[] planB = ItemSpec.takePlan(b, takeable(b), 14);
        assertEquals(14, planB[2]);
        assertEquals(0, planB[OFF_HAND]);
    }

    @Test
    void protectedSlotsAreNeverTaken() {
        // main secondaire protégée (talkie, objet renommé, bouclier usé…) : jamais prise, même s'il en manque
        int[] a = amounts(1, 3);
        boolean[] ok = takeable(a);
        ok[OFF_HAND] = false;
        int[] plan = ItemSpec.takePlan(a, ok, 10);
        assertEquals(3, plan[0]);
        assertEquals(0, plan[OFF_HAND]);
        assertEquals(3, Arrays.stream(plan).sum(), "seulement ce qui est permis");
    }

    @Test
    void theDepositButtonCanLeaveTheOffHandAlone() {
        // bouton « Déposer » du Cœur et bouclier neuf en main secondaire (ligne de 2 boucliers, 1 dans l'inventaire) :
        // la case de la main secondaire est retirée du prélèvement, l'inventaire seul est entamé
        int[] a = amounts(1, 0, 1);
        boolean[] ok = takeable(a);
        assertEquals(OFF_HAND, ItemSpec.offHandIndex(new Object[SLOTS]), "la main secondaire est la dernière case");
        ok[ItemSpec.offHandIndex(new Object[a.length])] = false;
        int[] plan = ItemSpec.takePlan(a, ok, 2);
        assertEquals(1, plan[1]);
        assertEquals(0, plan[OFF_HAND], "le bouclier tenu reste");
        // un clic sur la ligne du bouclier, lui, prend aussi la main secondaire
        assertEquals(1, ItemSpec.takePlan(a, takeable(a), 2)[OFF_HAND]);
    }

    @Test
    void neverMoreThanAskedNorMoreThanCarried() {
        int[] a = amounts(5, 16, 16);
        assertEquals(37, Arrays.stream(ItemSpec.takePlan(a, takeable(a), 100)).sum(), "tout ce qu'il y a, pas plus");
        assertEquals(20, Arrays.stream(ItemSpec.takePlan(a, takeable(a), 20)).sum());
        assertArrayEquals(new int[SLOTS], ItemSpec.takePlan(a, takeable(a), 0));
        assertArrayEquals(new int[SLOTS], ItemSpec.takePlan(a, takeable(a), -3));
    }

    @Test
    void badInputsAreHarmless() {
        // tableau des permissions plus court que les cases : les cases sans permission ne sont pas prises
        int[] plan = ItemSpec.takePlan(new int[]{4, 4, 4}, new boolean[]{false, true}, 10);
        assertArrayEquals(new int[]{0, 4, 0}, plan);
        // une case « permise » mais vide (ou de quantité négative) ne donne rien
        assertArrayEquals(new int[]{0, 2}, ItemSpec.takePlan(new int[]{-1, 2}, new boolean[]{true, true}, 5));
    }
}
