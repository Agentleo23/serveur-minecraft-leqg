package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.core.Msg;
import org.bukkit.Art;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Painting;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.List;
import java.util.Locale;

/**
 * Pose les ornements d'une carte dans le monde de l'arène (thread principal) : le texte des pancartes (cirées : on ne
 * les modifie pas), les tableaux, les cadres fixes, les mannequins immobiles. Rien ne se casse ni ne se prend (voir
 * {@link EcouteurMeurtre}) ; le monde de l'arène est jeté à la fin de la partie, et eux avec.
 */
public final class Ornements {

    private Ornements() {
    }

    public static void poser(World w, Ornement o) {
        switch (o) {
            case Ornement.Pancarte p -> pancarte(w, p);
            case Ornement.Tableau t -> tableau(w, t);
            case Ornement.Cadre c -> cadre(w, c);
            case Ornement.Mannequin m -> mannequin(w, m);
        }
    }

    private static BlockFace face(String f) {
        return BlockFace.valueOf(f.toUpperCase(Locale.ROOT));
    }

    private static void pancarte(World w, Ornement.Pancarte p) {
        BlockState st = w.getBlockAt(p.x(), p.y(), p.z()).getState();
        if (!(st instanceof Sign sign)) {
            return; // le bloc a été remplacé par autre chose
        }
        // une enseigne suspendue se lit des deux côtés
        for (Side cote : st instanceof org.bukkit.block.HangingSign ? new Side[]{Side.FRONT, Side.BACK}
                : new Side[]{Side.FRONT}) {
            SignSide side = sign.getSide(cote);
            List<String> l = p.lignes();
            for (int i = 0; i < 4; i++) {
                String t = i < l.size() ? l.get(i) : "";
                boolean gras = t.startsWith(Ornement.GRAS);
                if (gras) {
                    t = t.substring(Ornement.GRAS.length());
                }
                side.line(i, t.isEmpty() ? Msg.mm("") : Msg.mm("<" + p.couleur() + ">" + (gras ? "<bold>" : "")
                        + Msg.mini().escapeTags(t)));
            }
            side.setGlowingText(p.lumineux());
        }
        sign.setWaxed(true);
        sign.update(true, false);
    }

    private static void tableau(World w, Ornement.Tableau t) {
        Art art = Registry.ART.get(NamespacedKey.minecraft(t.motif()));
        if (art == null) {
            return;
        }
        Location l = new Location(w, t.x() + 0.5, t.y() + 0.5, t.z() + 0.5);
        BlockFace f = face(t.face());
        w.spawn(l, Painting.class, x -> {
            x.setFacingDirection(f, true);
            x.setArt(art, true);
            x.setPersistent(false);
        });
    }

    private static void cadre(World w, Ornement.Cadre c) {
        Material m = Material.matchMaterial(c.objet());
        if (m == null) {
            return;
        }
        Location l = new Location(w, c.x() + 0.5, c.y() + 0.5, c.z() + 0.5);
        BlockFace f = face(c.face());
        w.spawn(l, ItemFrame.class, x -> {
            x.setFacingDirection(f, true);
            x.setItem(ItemStack.of(m), false);
            x.setFixed(true);
            x.setInvulnerable(true);
            x.setPersistent(false);
        });
    }

    private static void mannequin(World w, Ornement.Mannequin m) {
        Location l = new Location(w, m.x() + 0.5, m.y(), m.z() + 0.5, m.yaw(), 0f);
        w.spawn(l, ArmorStand.class, a -> {
            a.setArms(false);
            a.setBasePlate(true);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setPersistent(false);
            a.setCanPickupItems(false);
            ItemStack tunique = ItemStack.of(Material.LEATHER_CHESTPLATE);
            tunique.editMeta(LeatherArmorMeta.class, x -> x.setColor(switch (m.tunique()) {
                case "purple" -> Color.fromRGB(0x8E5BB5);
                case "red" -> Color.fromRGB(0xA33A3A);
                default -> Color.fromRGB(0xE8E2D4);
            }));
            a.getEquipment().setChestplate(tunique);
            for (EquipmentSlot s : EquipmentSlot.values()) {
                try {
                    a.addEquipmentLock(s, ArmorStand.LockType.REMOVING_OR_CHANGING);
                    a.addEquipmentLock(s, ArmorStand.LockType.ADDING_OR_CHANGING);
                } catch (IllegalArgumentException e) {
                    // emplacement sans objet pour un support d'armure
                }
            }
        });
    }
}
