package fr.leqg.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.loupgarou.coeur.Point;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * La tombe « décor » d'un mort du jeu, devant l'entrée de sa maison (§ 0 bis, point 1) : des <b>entités
 * d'affichage</b> (une stèle en {@link BlockDisplay}, l'épitaphe en {@link TextDisplay}), jamais de vrais blocs, sans
 * aucun lien avec GravesX. Chaque entité porte {@code leqg:lg_tombe} = l'identifiant de la partie : à la fin, au
 * démarrage et au chargement d'un tronçon, toute tombe d'une partie qui n'est plus en cours est retirée (même si
 * partie.yml a été perdu). Thread principal uniquement.
 */
final class Tombes {

    static final NamespacedKey CLE = Keys.of("lg_tombe");

    private final LeqgPlugin plugin;

    Tombes(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Dresse la tombe à l'entrée (posée au sol, tournée vers la porte).
     *
     * @return le nombre d'entités posées (0 si le monde n'est pas chargé)
     */
    int dresser(String partie, Point entree, String epitaphe) {
        World w = Bukkit.getWorld(entree.monde());
        if (w == null) {
            return 0;
        }
        Location base = new Location(w, Math.floor(entree.x()) + 0.5, Math.floor(entree.y()), Math.floor(entree.z()) + 0.5);
        // le sol sous l'entrée (l'entrée a été déclarée debout : ses pieds sont sur le sol)
        int n = 0;
        BlockDisplay stele = w.spawn(base.clone(), BlockDisplay.class, d -> {
            d.setBlock(Material.POLISHED_ANDESITE.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(-0.35f, 0f, -0.08f), new AxisAngle4f(),
                    new Vector3f(0.7f, 0.95f, 0.16f), new AxisAngle4f()));
            marquer(d, partie);
        });
        n += stele == null ? 0 : 1;
        BlockDisplay socle = w.spawn(base.clone(), BlockDisplay.class, d -> {
            d.setBlock(Material.MOSSY_COBBLESTONE_SLAB.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(-0.45f, 0f, -0.3f), new AxisAngle4f(),
                    new Vector3f(0.9f, 0.25f, 0.6f), new AxisAngle4f()));
            marquer(d, partie);
        });
        n += socle == null ? 0 : 1;
        TextDisplay texte = w.spawn(base.clone().add(0, 1.35, 0), TextDisplay.class, d -> {
            d.text(Msg.mm(epitaphe));
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setSeeThrough(false);
            d.setShadowed(true);
            d.setDefaultBackground(false);
            d.setBackgroundColor(org.bukkit.Color.fromARGB(110, 0, 0, 0));
            d.setLineWidth(160);
            d.setViewRange(0.35f); // ≈ 22 blocs : on la découvre en passant
            marquer(d, partie);
        });
        n += texte == null ? 0 : 1;
        return n;
    }

    /** Étiquette des entités des tombes (pour les retrouver à la main : {@code @e[tag=leqg_lg_tombe]}). */
    static final String ETIQUETTE = "leqg_lg_tombe";

    private static void marquer(Entity e, String partie) {
        e.setPersistent(true); // la partie continue après un redémarrage : la tombe aussi
        e.addScoreboardTag(ETIQUETTE);
        e.getPersistentDataContainer().set(CLE, PersistentDataType.STRING, partie);
    }

    /** La partie de cette entité si c'est une tombe du jeu, sinon null. */
    static @Nullable String partie(Entity e) {
        return e.getPersistentDataContainer().get(CLE, PersistentDataType.STRING);
    }

    /** Retire les tombes de ce tronçon dont la partie vérifie {@code aRetirer}. */
    static int retirer(Entity[] entites, Predicate<String> aRetirer) {
        int n = 0;
        for (Entity e : entites) {
            String p = partie(e);
            if (p != null && aRetirer.test(p)) {
                e.remove();
                n++;
            }
        }
        return n;
    }

    /** Retire les tombes à charger autour d'un point (tronçons chargés pour l'occasion). */
    int retirerAutour(Point entree, Predicate<String> aRetirer) {
        World w = Bukkit.getWorld(entree.monde());
        if (w == null) {
            return 0;
        }
        int cx = (int) Math.floor(entree.x()) >> 4;
        int cz = (int) Math.floor(entree.z()) >> 4;
        int n = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Chunk c = w.getChunkAt(cx + dx, cz + dz);
                n += retirer(c.getEntities(), aRetirer);
            }
        }
        return n;
    }

    /** Retire les tombes de tous les tronçons chargés dont la partie vérifie {@code aRetirer}. */
    int retirerChargees(Predicate<String> aRetirer) {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            List<Entity> l = new ArrayList<>();
            for (Entity e : w.getEntitiesByClasses(BlockDisplay.class, TextDisplay.class)) {
                l.add(e);
            }
            n += retirer(l.toArray(new Entity[0]), aRetirer);
        }
        if (n > 0) {
            plugin.getLogger().info("[loupgarou] " + n + " entités de tombes du jeu retirées.");
        }
        return n;
    }
}
