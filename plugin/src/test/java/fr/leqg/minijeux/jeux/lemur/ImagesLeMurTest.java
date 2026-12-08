package fr.leqg.minijeux.jeux.lemur;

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
import java.util.Map;

/**
 * Dessine les cartes du Mur en images (vue de dessus et vue en perspective depuis le sud-est) pour les regarder
 * pendant qu'on les dessine. Seulement avec {@code -Dlemur.images=<dossier>}.
 */
class ImagesLeMurTest {

    private static final Map<String, Color> TEINTES = Map.ofEntries(
            Map.entry("white", new Color(235, 235, 235)), Map.entry("orange", new Color(240, 120, 20)),
            Map.entry("magenta", new Color(190, 60, 180)), Map.entry("light_blue", new Color(60, 170, 220)),
            Map.entry("yellow", new Color(245, 195, 40)), Map.entry("lime", new Color(110, 190, 30)),
            Map.entry("pink", new Color(235, 130, 165)), Map.entry("gray", new Color(70, 75, 80)),
            Map.entry("light_gray", new Color(140, 140, 135)), Map.entry("cyan", new Color(20, 135, 145)),
            Map.entry("purple", new Color(110, 35, 160)), Map.entry("blue", new Color(45, 50, 150)),
            Map.entry("brown", new Color(100, 60, 30)), Map.entry("green", new Color(75, 95, 35)),
            Map.entry("red", new Color(150, 35, 35)), Map.entry("black", new Color(20, 20, 25)));

    @Test
    void dessinerLesCartes() throws Exception {
        String dir = System.getProperty("lemur.images");
        if (dir == null || dir.isBlank()) {
            return;
        }
        new File(dir).mkdirs();
        for (CarteLeMur c : CarteLeMur.values()) {
            Arene a = c.dessiner(6, 42);
            Maquette m = a.maquette();
            int x0 = m.minX();
            int z0 = m.minZ();
            int w = m.maxX() - x0 + 1;
            int h = m.maxZ() - z0 + 1;
            int s = 4;
            BufferedImage top = new BufferedImage(w * s, h * s, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = top.createGraphics();
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < h; z++) {
                    for (int y = m.maxY(); y >= m.minY(); y--) {
                        String id = m.id(x + x0, y, z + z0);
                        if (id != null && !id.endsWith(":light")) {
                            Color col = couleur(id);
                            float f = Math.max(0.3f, Math.min(1.2f, 0.6f + (y - 90) / 50f));
                            g.setColor(new Color(Math.min(255, (int) (col.getRed() * f)),
                                    Math.min(255, (int) (col.getGreen() * f)), Math.min(255, (int) (col.getBlue() * f))));
                            g.fillRect(x * s, z * s, s, s);
                            break;
                        }
                    }
                }
            }
            g.dispose();
            ImageIO.write(top, "png", new File(dir, c.id() + "-dessus.png"));
            ImageIO.write(perspective(m, 3, 0, Integer.MAX_VALUE), "png", new File(dir, c.id() + "-perspective.png"));
            ImageIO.write(perspective(m, 4, 45, Plateau.SOL + 14), "png", new File(dir, c.id() + "-coupe.png"));
        }
    }

    /** Une vue en perspective isométrique depuis le sud-est ; seulement les blocs à moins de {@code rayon} (0 : tous), sous {@code yMax}. */
    static BufferedImage perspective(Maquette m, int t, int rayon, int yMax) {
        List<int[]> blocs = new ArrayList<>();
        List<String> etats = new ArrayList<>();
        m.pourChaque((x, y, z, e) -> {
            if (e.startsWith("minecraft:light[") || (rayon > 0 && Math.max(Math.abs(x), Math.abs(z)) > rayon) || y > yMax) {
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
        for (String k : new String[]{"light_blue", "light_gray", "magenta", "orange", "yellow", "lime", "pink", "gray",
                "cyan", "purple", "blue", "brown", "green", "red", "black", "white"}) {
            if (n.startsWith(k + "_") && (n.contains("concrete") || n.contains("wool") || n.contains("terracotta")
                    || n.contains("glass") || n.contains("carpet"))) {
                Color c = TEINTES.get(k);
                return n.contains("terracotta") ? c.darker() : c;
            }
        }
        if (n.contains("water")) {
            return new Color(50, 100, 220);
        }
        if (n.contains("quartz") || n.contains("snow")) {
            return new Color(236, 230, 222);
        }
        if (n.contains("gold")) {
            return new Color(250, 210, 60);
        }
        if (n.contains("sand")) {
            return new Color(215, 200, 150);
        }
        if (n.contains("cherry_leaves")) {
            return new Color(240, 170, 200);
        }
        if (n.contains("leaves") || n.contains("grass") || n.contains("moss") || n.contains("vine")) {
            return new Color(80, 150, 55);
        }
        if (n.contains("purpur")) {
            return new Color(170, 120, 170);
        }
        if (n.contains("prismarine")) {
            return new Color(90, 170, 150);
        }
        if (n.contains("spruce") || n.contains("dark_oak")) {
            return new Color(100, 70, 40);
        }
        if (n.contains("oak") || n.contains("planks") || n.contains("log") || n.contains("cherry")) {
            return new Color(170, 130, 80);
        }
        if (n.contains("lantern") || n.contains("glow") || n.contains("froglight") || n.contains("lamp")) {
            return new Color(255, 230, 150);
        }
        if (n.contains("brick") && !n.contains("stone") && !n.contains("deepslate")) {
            return new Color(150, 70, 60);
        }
        if (n.contains("blackstone") || n.contains("deepslate")) {
            return new Color(50, 50, 55);
        }
        if (n.contains("stone") || n.contains("andesite") || n.contains("cobble")) {
            return new Color(130, 130, 128);
        }
        return new Color(125, 125, 125);
    }
}
