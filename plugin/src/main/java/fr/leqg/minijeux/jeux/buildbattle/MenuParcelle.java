package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.core.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Le menu « Ma parcelle » du Build Battle (l'étoile de la barre, pendant la construction) : le sol de la parcelle (toute
 * sa couche du bas), son biome (couleur de l'herbe, des feuilles, de l'eau) et son heure (que les votants verront
 * aussi). Rien ne peut sortir du menu : tous les clics sont annulés. Thread principal.
 */
final class MenuParcelle implements InventoryHolder {

    /** Un sol proposé : son nom, l'icône du menu, l'état du bloc posé. */
    record Sol(String nom, Material icone, String etat) {
    }

    /** Un biome proposé (sa clé : « plains »…, lue dans le registre au moment du clic). */
    record UnBiome(String nom, Material icone, String cle) {
    }

    /** Une heure proposée. */
    record Heure(String nom, Material icone, long ticks) {
    }

    static final List<Sol> SOLS = List.of(
            new Sol("Herbe", Material.GRASS_BLOCK, "grass_block[snowy=false]"),
            new Sol("Terre", Material.DIRT, "dirt"),
            new Sol("Mousse", Material.MOSS_BLOCK, "moss_block"),
            new Sol("Sable", Material.SAND, "sand"),
            new Sol("Grès lisse", Material.SMOOTH_SANDSTONE, "smooth_sandstone"),
            new Sol("Neige", Material.SNOW_BLOCK, "snow_block"),
            new Sol("Glace compacte", Material.PACKED_ICE, "packed_ice"),
            new Sol("Gravier", Material.GRAVEL, "gravel"),
            new Sol("Pierre", Material.STONE, "stone"),
            new Sol("Pierre lisse", Material.SMOOTH_STONE, "smooth_stone"),
            new Sol("Pavés", Material.COBBLESTONE, "cobblestone"),
            new Sol("Briques", Material.BRICKS, "bricks"),
            new Sol("Planches de chêne", Material.OAK_PLANKS, "oak_planks"),
            new Sol("Planches de sapin", Material.SPRUCE_PLANKS, "spruce_planks"),
            new Sol("Planches de cerisier", Material.CHERRY_PLANKS, "cherry_planks"),
            new Sol("Quartz", Material.QUARTZ_BLOCK, "quartz_block"),
            new Sol("Béton blanc", Material.WHITE_CONCRETE, "white_concrete"),
            new Sol("Béton noir", Material.BLACK_CONCRETE, "black_concrete"),
            new Sol("Béton bleu ciel", Material.LIGHT_BLUE_CONCRETE, "light_blue_concrete"),
            new Sol("Béton violet", Material.PURPLE_CONCRETE, "purple_concrete"),
            new Sol("Laine rose", Material.PINK_WOOL, "pink_wool"),
            new Sol("Terre cuite", Material.TERRACOTTA, "terracotta"),
            new Sol("Netherrack", Material.NETHERRACK, "netherrack"),
            new Sol("Pierre de l'End", Material.END_STONE, "end_stone"),
            new Sol("Prismarine", Material.PRISMARINE, "prismarine"),
            new Sol("Eau", Material.WATER_BUCKET, "water[level=0]"),
            new Sol("Lave", Material.LAVA_BUCKET, "lava[level=0]"));

    static final List<UnBiome> BIOMES = List.of(
            new UnBiome("Plaines", Material.GRASS_BLOCK, "plains"),
            new UnBiome("Forêt", Material.OAK_SAPLING, "forest"),
            new UnBiome("Jungle", Material.JUNGLE_SAPLING, "jungle"),
            new UnBiome("Marais", Material.LILY_PAD, "swamp"),
            new UnBiome("Cerisaie", Material.CHERRY_SAPLING, "cherry_grove"),
            new UnBiome("Désert", Material.DEAD_BUSH, "desert"),
            new UnBiome("Savane", Material.ACACIA_SAPLING, "savanna"),
            new UnBiome("Plaines enneigées", Material.SNOWBALL, "snowy_plains"),
            new UnBiome("Champignons", Material.RED_MUSHROOM, "mushroom_fields"));

    static final List<Heure> HEURES = List.of(
            new Heure("Matin", Material.SUNFLOWER, 0),
            new Heure("Midi", Material.CLOCK, PartieBuildBattle.MIDI),
            new Heure("Coucher du soleil", Material.ORANGE_STAINED_GLASS, 12500),
            new Heure("Nuit étoilée", Material.BLACK_STAINED_GLASS, 18000));

    private final PartieBuildBattle jeu;
    private final int numero;
    private final Inventory inventory;
    private final Map<Integer, Consumer<Player>> actions = new HashMap<>();

    MenuParcelle(PartieBuildBattle jeu, int numero) {
        this.jeu = jeu;
        this.numero = numero;
        this.inventory = Bukkit.createInventory(this, 54, Msg.mm("<dark_purple>Ma parcelle"));
        dessiner();
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    org.bukkit.plugin.Plugin plugin() {
        return jeu.partie().cadre().plugin();
    }

    void clic(Player p, int slot) {
        Consumer<Player> a = actions.get(slot);
        if (a != null) {
            a.accept(p);
        }
    }

    private void dessiner() {
        actions.clear();
        inventory.clear();
        ItemStack vitre = bouton(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        vitre.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 27; i < 54; i++) {
            inventory.setItem(i, vitre);
        }
        String solActuel = jeu.sol(numero);
        for (int i = 0; i < SOLS.size() && i < 27; i++) {
            Sol s = SOLS.get(i);
            boolean actuel = s.nom().equals(solActuel) || (solActuel == null && i == 0);
            inventory.setItem(i, bouton(s.icone(), (actuel ? "<green>✔ " : "<white>") + s.nom(),
                    List.of("<gray>Sol de ta parcelle", actuel ? "<green>Le sol actuel" : "<yellow>Clic : poser ce sol")));
            actions.put(i, p -> {
                BlockData d;
                try {
                    d = Bukkit.createBlockData(s.etat());
                } catch (IllegalArgumentException e) {
                    return;
                }
                if (jeu.changerSol(p, numero, s.nom(), d)) {
                    p.playSound(p.getLocation(), Sound.BLOCK_GRASS_PLACE, 0.8f, 1f);
                    jeu.rappeler(p, "<gray>Sol : <white>" + s.nom());
                    dessiner();
                }
            });
        }
        inventory.setItem(31, bouton(Material.MAP, "<gold>Biome de ta parcelle", List.of(
                "<gray>La couleur de l'herbe, des feuilles", "<gray>et de l'eau (en dessous).")));
        String biomeActuel = jeu.biome(numero);
        for (int i = 0; i < BIOMES.size(); i++) {
            UnBiome b = BIOMES.get(i);
            boolean actuel = b.nom().equals(biomeActuel) || (biomeActuel == null && i == 0);
            int slot = 36 + i;
            inventory.setItem(slot, bouton(b.icone(), (actuel ? "<green>✔ " : "<white>") + b.nom(),
                    List.of("<gray>Biome de ta parcelle", actuel ? "<green>Le biome actuel" : "<yellow>Clic : choisir ce biome")));
            actions.put(slot, p -> {
                Biome biome = Registry.BIOME.get(NamespacedKey.minecraft(b.cle()));
                if (biome != null && jeu.changerBiome(p, numero, b.nom(), biome)) {
                    p.playSound(p.getLocation(), Sound.BLOCK_AZALEA_LEAVES_PLACE, 0.8f, 1f);
                    jeu.rappeler(p, "<gray>Biome : <white>" + b.nom());
                    dessiner();
                }
            });
        }
        long heureActuelle = jeu.heure(numero);
        for (int i = 0; i < HEURES.size(); i++) {
            Heure h = HEURES.get(i);
            boolean actuel = h.ticks() == heureActuelle;
            int slot = 47 + i + (i >= 2 ? 1 : 0);
            inventory.setItem(slot, bouton(h.icone(), (actuel ? "<green>✔ " : "<white>") + h.nom(),
                    List.of("<gray>L'heure de ta parcelle", "<gray>(les votants la verront aussi)",
                            actuel ? "<green>L'heure actuelle" : "<yellow>Clic : choisir cette heure")));
            actions.put(slot, p -> {
                if (jeu.changerHeure(p, numero, h.ticks())) {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
                    jeu.rappeler(p, "<gray>Heure : <white>" + h.nom());
                    dessiner();
                }
            });
        }
        inventory.setItem(49, bouton(Material.BARRIER, "<gray>Fermer", List.of()));
        actions.put(49, Player::closeInventory);
    }

    private static ItemStack bouton(Material m, String name, List<String> lore) {
        ItemStack it = ItemStack.of(m);
        it.editMeta(meta -> {
            meta.itemName(Msg.mm("<!i>" + name));
            List<Component> l = new ArrayList<>();
            for (String s : lore) {
                l.add(s.isEmpty() ? Component.empty() : Msg.mm("<!i>" + s));
            }
            meta.lore(l);
        });
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY,
                TooltipDisplay.tooltipDisplay().addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        return it;
    }
}
