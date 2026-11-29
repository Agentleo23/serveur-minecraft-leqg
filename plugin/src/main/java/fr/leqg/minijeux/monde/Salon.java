package fr.leqg.minijeux.monde;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import io.papermc.paper.math.Position;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Le salon des mini-jeux : un monde vide persistant, de clé {@code leqg:minijeux} (dossier
 * {@code world/dimensions/leqg/minijeux/}), créé ou rechargé au démarrage du module. La plateforme par défaut
 * ({@link DessinSalon}) est dessinée une seule fois ; l'admin peut ensuite le décorer en créatif.
 *
 * <p>Piège de Paper 26.3 : le nom et la clé d'un monde créé par un plugin doivent correspondre, d'où
 * {@code WorldCreator.ofKey} (le nom Bukkit est alors « leqg:minijeux »).</p>
 */
public final class Salon {

    public static final String CLE = "minijeux";
    /** Version du dessin par défaut : posée dans les données du monde une fois dessiné. */
    static final int VERSION_DESSIN = 1;

    private final LeqgPlugin plugin;
    private @Nullable World world;
    private final List<Entity> etiquettes = new ArrayList<>();

    public Salon(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    public static NamespacedKey cle() {
        return new NamespacedKey(fr.leqg.core.espace.Espaces.NAMESPACE, CLE);
    }

    /** Crée ou recharge le salon (thread principal, au démarrage du module). */
    public World ouvrir(boolean tempsDuMonde) {
        World w = Bukkit.getWorld(cle());
        if (w == null) {
            w = WorldCreator.ofKey(cle())
                    .environment(World.Environment.NORMAL)
                    .generator(new Generateur(new DessinSalon()))
                    .biomeProvider(new Generateur.UnBiome())
                    .generateStructures(false)
                    .bonusChest(false)
                    .seed(0)
                    .forcedSpawnPosition(Position.block(0, DessinSalon.SOL + 1, 0), 0f, 0f)
                    .createWorld();
        }
        if (w == null) {
            throw new IllegalStateException("le monde du salon n'a pas pu être créé");
        }
        this.world = w;
        w.setAutoSave(true);
        ReglesMonde.appliquerSalon(w, tempsDuMonde);
        w.setSpawnLocation(new Location(w, 0.5, DessinSalon.SOL + 1, 0.5, 0f, 0f));
        for (int cx = -1; cx <= 0; cx++) {
            for (int cz = -1; cz <= 0; cz++) {
                w.addPluginChunkTicket(cx, cz, plugin); // le salon reste chargé tant que le module tourne
            }
        }
        NamespacedKey drawn = Keys.of("salon_dessin");
        Integer version = w.getPersistentDataContainer().get(drawn, PersistentDataType.INTEGER);
        if (version == null || w.getBlockAt(0, DessinSalon.SOL, 0).getType().isAir()) {
            dessiner(w);
            w.getPersistentDataContainer().set(drawn, PersistentDataType.INTEGER, VERSION_DESSIN);
        }
        poserEtiquettes(w);
        return w;
    }

    /** Redessine la plateforme par défaut (les décorations dans la boîte du dessin sont remplacées). */
    public void dessiner(World w) {
        DessinSalon d = new DessinSalon();
        for (int x = d.minX(); x <= d.maxX(); x++) {
            for (int z = d.minZ(); z <= d.maxZ(); z++) {
                for (int y = d.minY(); y <= d.maxY(); y++) {
                    Material m = d.bloc(x, y, z);
                    w.getBlockAt(x, y, z).setType(m == null ? Material.AIR : m, false);
                }
            }
        }
    }

    /** Les étiquettes flottantes du salon (recréées à chaque démarrage, jamais enregistrées). */
    private void poserEtiquettes(World w) {
        NamespacedKey role = Keys.of("role");
        for (Entity e : w.getEntities()) {
            String r = e.getPersistentDataContainer().get(role, PersistentDataType.STRING);
            if (r != null && r.startsWith("minijeux:")) {
                e.remove();
            }
        }
        etiquettes.clear();
        etiquettes.add(etiquette(w, new Location(w, 0.5, DessinSalon.SOL + 3.4, -4.5),
                "<gradient:#8ec5fc:#e0c3fc><bold>Mini-jeux LEQG</bold></gradient>\n<gray>entre potes, sans toucher à la survie",
                role));
        etiquettes.add(etiquette(w, new Location(w, 0.5, DessinSalon.SOL + 2.2, -4.5),
                "<white>🧭 Boussole</white> <gray>: choisir un jeu</gray>\n<white>🛏 Lit</white> <gray>: retour en survie"
                        + " (<white>/survie</white>)", role));
    }

    private Entity etiquette(World w, Location at, String text, NamespacedKey role) {
        return w.spawn(at, TextDisplay.class, t -> {
            t.setPersistent(false);
            t.text(Msg.mm(text));
            t.setBillboard(Display.Billboard.CENTER);
            t.setShadowed(true);
            t.setBackgroundColor(org.bukkit.Color.fromARGB(96, 0, 0, 0));
            t.getPersistentDataContainer().set(role, PersistentDataType.STRING, "minijeux:etiquette");
        });
    }

    public @Nullable World world() {
        return world;
    }

    /** Le point d'arrivée (null si le salon n'est pas chargé). */
    public @Nullable Location arrivee() {
        World w = world;
        if (w == null || Bukkit.getWorld(w.getUID()) == null) {
            return null;
        }
        return new Location(w, 0.5, DessinSalon.SOL + 1, 0.5, 0f, 0f);
    }

    /** Arrêt du module : étiquettes retirées, tickets rendus (le monde reste chargé jusqu'à l'arrêt du serveur). */
    public void fermer() {
        for (Entity e : etiquettes) {
            if (e.isValid()) {
                e.remove();
            }
        }
        etiquettes.clear();
        World w = world;
        if (w != null) {
            w.removePluginChunkTickets(plugin);
        }
    }
}
