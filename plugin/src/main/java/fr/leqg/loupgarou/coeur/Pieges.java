package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La mémoire des « pièges » posés par des joueurs (lave au seau, feu au briquet, lit ou ancre qui explose) et des
 * joueurs « bousculés », pour attribuer à quelqu'un des dégâts que Minecraft donne sans auteur (lave, feu, explosion de
 * bloc, chute après un recul). Sceptique 2.4.0, point 1 : entre participants, ces dégâts ne doivent jamais tuer pour
 * de vrai. Logique pure (aucune API Bukkit), thread principal.
 */
public final class Pieges {

    /** Un piège posé : où, par qui, quand (ms). */
    public record Piege(String monde, double x, double y, double z, UUID auteur, long quand) {
    }

    /** Un piège compte pendant ce temps (la lave reste, le feu brûle encore un moment). */
    public static final long DUREE_PIEGE_MS = 120_000;
    /** Rayon autour du piège (la lave coule jusqu'à 7 blocs au Nether ; on prend large). */
    public static final double RAYON = 9;
    /** Un joueur bousculé (coup, recul, piège) est protégé de la chute pendant ce temps. */
    public static final long DUREE_BOUSCULE_MS = 12_000;

    private final List<Piege> pieges = new ArrayList<>();
    private final Map<UUID, Long> bouscules = new HashMap<>();

    public void poser(String monde, double x, double y, double z, UUID auteur, long maintenant) {
        purger(maintenant);
        pieges.add(new Piege(monde, x, y, z, auteur, maintenant));
        if (pieges.size() > 512) {
            pieges.remove(0);
        }
    }

    /** Les auteurs des pièges encore actifs près de ce point (sans doublon, du plus récent au plus ancien). */
    public List<UUID> auteursPres(String monde, double x, double y, double z, long maintenant) {
        purger(maintenant);
        List<UUID> out = new ArrayList<>(2);
        double r2 = RAYON * RAYON;
        for (int i = pieges.size() - 1; i >= 0; i--) {
            Piege p = pieges.get(i);
            if (!p.monde().equals(monde)) {
                continue;
            }
            double dx = p.x() - x;
            double dy = p.y() - y;
            double dz = p.z() - z;
            if (dx * dx + dy * dy + dz * dz <= r2 && !out.contains(p.auteur())) {
                out.add(p.auteur());
            }
        }
        return out;
    }

    /** Ce joueur vient d'être bousculé (ou piégé) par un autre : sa chute ne le tuera pas. */
    public void bousculer(UUID victime, long maintenant) {
        bouscules.put(victime, maintenant + DUREE_BOUSCULE_MS);
    }

    public boolean bouscule(UUID victime, long maintenant) {
        Long fin = bouscules.get(victime);
        if (fin == null) {
            return false;
        }
        if (fin < maintenant) {
            bouscules.remove(victime);
            return false;
        }
        return true;
    }

    public int taille() {
        return pieges.size();
    }

    public void vider() {
        pieges.clear();
        bouscules.clear();
    }

    private void purger(long maintenant) {
        Iterator<Piege> it = pieges.iterator();
        while (it.hasNext()) {
            if (maintenant - it.next().quand() > DUREE_PIEGE_MS) {
                it.remove();
            }
        }
        bouscules.values().removeIf(fin -> fin < maintenant);
    }

    /** Le premier auteur de la liste pour qui {@code protege} est vrai, ou null. */
    public static @Nullable UUID premier(List<UUID> auteurs, java.util.function.Predicate<UUID> protege) {
        for (UUID a : auteurs) {
            if (protege.test(a)) {
                return a;
            }
        }
        return null;
    }
}
