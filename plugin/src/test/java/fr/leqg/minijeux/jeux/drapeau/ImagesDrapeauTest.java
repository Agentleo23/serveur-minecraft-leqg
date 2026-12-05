package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Dessine les cartes en images (vue de dessus, coffres en jaune, cages en rouge ; et une vue en perspective pour voir
 * les dessous des îles) pour les regarder pendant qu'on les dessine. Seulement avec {@code -Ddrapeau.images=<dossier>}.
 */
class ImagesDrapeauTest {

    @Test
    void dessinerLesCartes() throws Exception {
        String dir = System.getProperty("drapeau.images");
        if (dir == null || dir.isBlank()) {
            return;
        }
        new File(dir).mkdirs();
        for (CarteDrapeau c : CarteDrapeau.values()) {
            PlanDrapeau d = c.dessiner(42);
            Maquette m = d.maquette();
            int x0 = m.minX();
            int z0 = m.minZ();
            int w = m.maxX() - x0 + 1;
            int h = m.maxZ() - z0 + 1;
            int s = 5;
            BufferedImage top = new BufferedImage(w * s, h * s, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = top.createGraphics();
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < h; z++) {
                    for (int y = m.maxY(); y >= m.minY(); y--) {
                        String id = m.id(x + x0, y, z + z0);
                        if (id != null && !id.endsWith("barrier")) {
                            Color col = couleur(id);
                            float f = 0.45f + 0.75f * (y - 40) / 60f;
                            g.setColor(new Color(Math.max(0, Math.min(255, (int) (col.getRed() * f))),
                                    Math.max(0, Math.min(255, (int) (col.getGreen() * f))), Math.max(0, Math.min(255, (int) (col.getBlue() * f)))));
                            g.fillRect(x * s, z * s, s, s);
                            break;
                        }
                    }
                }
            }
            for (PlanDrapeau.Base b : d.bases()) {
                g.setColor(Color.MAGENTA);
                g.drawRect((b.socle().x() - x0) * s - 3, (b.socle().z() - z0) * s - 3, s + 6, s + 6);
                g.setColor(Color.YELLOW);
                for (var p : b.apparitions()) {
                    g.fillRect((int) ((p.x() - x0) * s) - 1, (int) ((p.z() - z0) * s) - 1, 3, 3);
                }
            }
            g.dispose();
            ImageIO.write(top, "png", new File(dir, c.id() + "-dessus.png"));
            ImageIO.write(perspective(m, 3), "png", new File(dir, c.id() + "-perspective.png"));
        }
    }

    /** Une vue en perspective isométrique (depuis le sud-est, un peu au-dessus). */
    static BufferedImage perspective(Maquette m, int t) {
        List<int[]> blocs = new ArrayList<>();
        List<String> etats = new ArrayList<>();
        m.pourChaque((x, y, z, e) -> {
            if (e.endsWith("barrier")) {
                return;
            }
            blocs.add(new int[]{x, y, z, etats.size()});
            etats.add(e);
        });
        int minU = Integer.MAX_VALUE;
        int maxU = Integer.MIN_VALUE;
        int minV = Integer.MAX_VALUE;
        int maxV = Integer.MIN_VALUE;
        for (int[] q : blocs) {
            int u = (q[0] - q[2]) * t;
            int v = (q[0] + q[2]) * t / 2 - q[1] * t;
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }
        BufferedImage img = new BufferedImage(maxU - minU + 2 * t, maxV - minV + 2 * t, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(140, 185, 235));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        blocs.sort(Comparator.<int[]>comparingInt(q -> q[0] + q[2]).thenComparingInt(q -> q[1]));
        for (int[] q : blocs) {
            Color c = couleur(Maquette.id(etats.get(q[3])));
            int u = (q[0] - q[2]) * t - minU;
            int v = (q[0] + q[2]) * t / 2 - q[1] * t - minV;
            g.setColor(c.darker());
            g.fillRect(u, v + t / 2, 2 * t, t + t / 2);
            g.setColor(c);
            g.fillRect(u, v, 2 * t, t);
        }
        g.dispose();
        return img;
    }

    static Color couleur(String id) {
        String n = id.replace("minecraft:", "");
        if (n.contains("water")) {
            return new Color(50, 100, 220);
        }
        if (n.startsWith("red_") && !n.contains("sand")) {
            return new Color(200, 40, 40);
        }
        if (n.startsWith("blue_")) {
            return new Color(40, 70, 210);
        }
        if (n.contains("red_sand")) {
            return new Color(190, 100, 40);
        }
        if (n.contains("orange_terracotta")) {
            return new Color(160, 85, 40);
        }
        if (n.contains("white_terracotta")) {
            return new Color(210, 180, 160);
        }
        if (n.contains("yellow_terracotta")) {
            return new Color(185, 135, 40);
        }
        if (n.contains("terracotta") || n.contains("mud")) {
            return new Color(150, 95, 70);
        }
        if (n.contains("brick") && !n.contains("stone")) {
            return new Color(150, 70, 60);
        }
        if (n.contains("concrete") && n.contains("gray")) {
            return new Color(70, 75, 80);
        }
        if (n.contains("white") || n.contains("quartz")) {
            return new Color(235, 235, 230);
        }
        if (n.contains("sand") || n.contains("gravel")) {
            return new Color(215, 200, 150);
        }
        if (n.equals("chest")) {
            return new Color(255, 220, 0);
        }
        if (n.contains("glass")) {
            return new Color(170, 220, 255);
        }
        if (n.contains("grass_block") || n.contains("moss")) {
            return new Color(90, 160, 60);
        }
        if (n.contains("leaves")) {
            return n.contains("cherry") ? new Color(240, 170, 200) : n.contains("spruce") ? new Color(50, 90, 60)
                    : new Color(60, 130, 40);
        }
        if (n.contains("snow") || n.contains("powder")) {
            return new Color(245, 250, 255);
        }
        if (n.contains("blue_ice")) {
            return new Color(110, 160, 250);
        }
        if (n.contains("ice")) {
            return new Color(160, 200, 250);
        }
        if (n.contains("lava") || n.contains("magma")) {
            return new Color(230, 100, 20);
        }
        if (n.contains("obsidian")) {
            return new Color(40, 20, 60);
        }
        if (n.contains("basalt") || n.contains("blackstone")) {
            return new Color(60, 60, 65);
        }
        if (n.contains("dirt") || n.contains("path") || n.contains("root")) {
            return new Color(130, 90, 60);
        }
        if (n.contains("purpur")) {
            return new Color(170, 120, 170);
        }
        if (n.contains("birch")) {
            return new Color(220, 210, 160);
        }
        if (n.contains("spruce") || n.contains("dark_oak")) {
            return new Color(100, 70, 40);
        }
        if (n.contains("oak") || n.contains("planks") || n.contains("log")) {
            return new Color(170, 130, 80);
        }
        if (n.contains("lantern") || n.contains("shroom") || n.contains("glow")) {
            return new Color(255, 230, 150);
        }
        if (n.contains("tuff") || n.contains("andesite") || n.contains("calcite")) {
            return new Color(150, 150, 145);
        }
        if (n.contains("vine") || n.contains("flower") || n.contains("grass") || n.contains("fern")) {
            return new Color(70, 150, 50);
        }
        return new Color(125, 125, 125);
    }
}
