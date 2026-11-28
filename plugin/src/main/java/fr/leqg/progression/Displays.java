package fr.leqg.progression;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import net.kyori.adventure.text.Component;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Set;

/**
 * Affichages flottants du Sanctuaire : texte au-dessus du Cœur, cœur de la mer qui tourne lentement,
 * Hall des héros au sud de la plateforme.
 *
 * <p>Ces entités sont NON persistantes (jamais sauvegardées avec le chunk) : elles disparaissent quand
 * le chunk se décharge et sont recréées dès qu'il est de nouveau chargé. Plus de doublons possibles
 * après un redémarrage ; les éventuels restes portant nos rôles PDC sont supprimés.</p>
 */
final class Displays {

    static final String ROLE_TEXT = "affichage:coeur";
    static final String ROLE_ITEM = "affichage:coeur-objet";
    static final String ROLE_HALL = "affichage:hall";
    static final Set<String> ROLES = Set.of(ROLE_TEXT, ROLE_ITEM, ROLE_HALL);

    private static final float ITEM_SCALE = 0.62f;
    private static final int ROTATE_PERIOD_TICKS = 20;

    private final LeqgPlugin plugin;
    private @Nullable TextDisplay coeurText;
    private @Nullable ItemDisplay coeurItem;
    private @Nullable TextDisplay hall;
    private Component lastCoeur = Component.empty();
    private Component lastHall = Component.empty();
    private int step;

    Displays(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    /** Position du texte au-dessus du Cœur (géométrie du noyau). */
    private Location coeurTextLoc() {
        return plugin.sanctuary().at(0.5, 4.2, -5.5);
    }

    private Location coeurItemLoc() {
        return plugin.sanctuary().at(0.5, 3.55, -5.5);
    }

    private Location hallLoc() {
        return plugin.sanctuary().at(0.5, 3, 7.5);
    }

    /** Met à jour les textes (et crée les affichages manquants si leur chunk est chargé). */
    void update(Component coeur, Component hallText) {
        lastCoeur = coeur;
        lastHall = hallText;
        ensure();
        if (valid(coeurText)) {
            coeurText.text(coeur);
        }
        if (valid(hall)) {
            hall.text(hallText);
        }
    }

    /**
     * Recrée les affichages absents (appelé régulièrement). Aussi entre « leqg reset confirmer » et le redémarrage :
     * l'ancien Sanctuaire est encore debout (voir {@link fr.leqg.core.Sanctuary#isStanding()}), son Cœur garde son texte.
     */
    void ensure() {
        if (!plugin.sanctuary().isStanding()) {
            return;
        }
        if (!valid(coeurText) && ready(coeurTextLoc())) {
            int strays = removeStrays(coeurTextLoc(), ROLE_TEXT);
            coeurText = spawnText(coeurTextLoc(), ROLE_TEXT, lastCoeur, Display.Billboard.CENTER);
            logCreated("texte du Cœur", coeurTextLoc(), strays);
        }
        if (!valid(coeurItem) && ready(coeurItemLoc())) {
            int strays = removeStrays(coeurItemLoc(), ROLE_ITEM);
            coeurItem = spawnItem(coeurItemLoc());
            logCreated("cœur de la mer tournant", coeurItemLoc(), strays);
        }
        if (!valid(hall) && ready(hallLoc())) {
            int strays = removeStrays(hallLoc(), ROLE_HALL);
            hall = spawnText(hallLoc(), ROLE_HALL, lastHall, Display.Billboard.VERTICAL);
            logCreated("Hall des héros", hallLoc(), strays);
        }
    }

    /**
     * Pour /leqg diag : null si le chunk du Cœur n'est pas chargé (rien à vérifier),
     * sinon la liste des affichages absents (vide = tout est là).
     */
    @Nullable java.util.List<String> missing() {
        if (!plugin.sanctuary().isStanding() || !ready(coeurTextLoc())) {
            return null;
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        if (!valid(coeurText)) {
            out.add("texte du Cœur");
        }
        if (!valid(coeurItem)) {
            out.add("cœur de la mer tournant");
        }
        if (ready(hallLoc()) && !valid(hall)) {
            out.add("Hall des héros");
        }
        return out;
    }

    /** Fait tourner doucement le cœur de la mer (interpolation côté client : fluide et peu coûteux). */
    void rotate() {
        if (!valid(coeurItem) || coeurItem.getLocation().getNearbyPlayers(48).isEmpty()) {
            return;
        }
        step++;
        float angle = (float) (step * Math.PI / 6.0); // 30° par seconde : un tour en 12 s
        float bob = (float) (Math.sin(step * Math.PI / 4.0) * 0.06);
        coeurItem.setInterpolationDelay(0);
        coeurItem.setInterpolationDuration(ROTATE_PERIOD_TICKS);
        coeurItem.setTransformation(new Transformation(new Vector3f(0, bob, 0), new Quaternionf().rotateY(angle),
                new Vector3f(ITEM_SCALE), new Quaternionf()));
    }

    static int rotatePeriodTicks() {
        return ROTATE_PERIOD_TICKS;
    }

    /** Supprime nos affichages (arrêt du module, déplacement du Sanctuaire). */
    void removeAll() {
        for (Entity e : new Entity[]{coeurText, coeurItem, hall}) {
            if (e != null && e.isValid()) {
                e.remove();
            }
        }
        coeurText = null;
        coeurItem = null;
        hall = null;
    }

    /** true si l'entité fait partie de nos affichages actuels. */
    boolean isCurrent(Entity e) {
        return e.equals(coeurText) || e.equals(coeurItem) || e.equals(hall);
    }

    /** Rôle PDC d'une entité (null si ce n'est pas un affichage du Sanctuaire). */
    static @Nullable String roleOf(Entity e) {
        String role = e.getPersistentDataContainer().get(Keys.ENTITY_ROLE, PersistentDataType.STRING);
        return role != null && ROLES.contains(role) ? role : null;
    }

    // ── internes ──

    private static boolean valid(@Nullable Entity e) {
        return e != null && e.isValid();
    }

    /** Chunk chargé ET entités chargées (sinon on créerait des doublons). */
    private static boolean ready(Location loc) {
        World w = loc.getWorld();
        int cx = loc.getBlockX() >> 4;
        int cz = loc.getBlockZ() >> 4;
        if (w == null || !w.isChunkLoaded(cx, cz)) {
            return false;
        }
        return w.getChunkAt(cx, cz).isEntitiesLoaded();
    }

    /** Supprime les restes portant ce rôle dans le chunk. @return nombre d'entités supprimées */
    private int removeStrays(Location loc, String role) {
        Chunk chunk = loc.getChunk();
        int n = 0;
        for (Entity e : chunk.getEntities()) {
            if (role.equals(roleOf(e)) && !isCurrent(e)) {
                e.remove();
                n++;
            }
        }
        return n;
    }

    private void logCreated(String what, Location at, int strays) {
        plugin.debug().log("progression", () -> "affichage « " + what + " » absent (chunk rechargé, redémarrage ou suppression) : "
                + "recréé en " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ()
                + (strays > 0 ? ", " + TextUtil.count(strays, "ancien supprimé", "anciens supprimés") : ""));
    }

    private TextDisplay spawnText(Location loc, String role, Component text, Display.Billboard billboard) {
        return loc.getWorld().spawn(loc, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.getPersistentDataContainer().set(Keys.ENTITY_ROLE, PersistentDataType.STRING, role);
            d.setBillboard(billboard);
            d.text(text);
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setLineWidth(260);
            d.setShadowed(true);
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(110, 12, 8, 24));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(0.75f);
        });
    }

    private ItemDisplay spawnItem(Location loc) {
        return loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.getPersistentDataContainer().set(Keys.ENTITY_ROLE, PersistentDataType.STRING, ROLE_ITEM);
            d.setItemStack(ItemStack.of(Material.HEART_OF_THE_SEA));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(ITEM_SCALE),
                    new Quaternionf()));
            d.setViewRange(0.6f);
        });
    }
}
