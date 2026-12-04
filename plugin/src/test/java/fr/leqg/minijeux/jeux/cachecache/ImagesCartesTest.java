package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Dessine les cartes en images (vue de dessus et un plan par niveau : sol, murs, cases atteintes, départs en rouge, or en
 * jaune) pour les regarder pendant qu'on les dessine. Seulement avec {@code -Dcachecache.images=<dossier>}.
 */
class ImagesCartesTest {

    static final int PX = 6;

    @Test
    void dessinerLesCartes() throws Exception {
        String dir = System.getProperty("cachecache.images");
        if (dir == null || dir.isBlank()) {
            return;
        }
        new File(dir).mkdirs();
        for (CarteCacheCache c : CarteCacheCache.values()) {
            PlanCache d = c.dessiner(42);
            Maquette m = d.maquette();
            Parcours pa = new Parcours(m, d.jeu());
            PlanArene.Point s = d.departs().getFirst();
            Set<Long> vu = pa.atteint((int) Math.floor(s.x()), (int) Math.floor(s.y()), (int) Math.floor(s.z()));
            int x0 = m.minX();
            int z0 = m.minZ();
            int w = m.maxX() - x0 + 1;
            int h = m.maxZ() - z0 + 1;
            // vue de dessus
            BufferedImage top = new BufferedImage(w * 4, h * 4, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = top.createGraphics();
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < h; z++) {
                    for (int y = m.maxY(); y >= m.minY(); y--) {
                        String id = m.id(x + x0, y, z + z0);
                        if (id != null && !id.endsWith("barrier")) {
                            Color col = couleur(id);
                            float f = 0.55f + 0.45f * (y - m.minY()) / Math.max(1f, m.maxY() - m.minY());
                            g.setColor(new Color(Math.min(255, (int) (col.getRed() * f)),
                                    Math.min(255, (int) (col.getGreen() * f)), Math.min(255, (int) (col.getBlue() * f))));
                            g.fillRect(x * 4, z * 4, 4, 4);
                            break;
                        }
                    }
                }
            }
            g.dispose();
            ImageIO.write(top, "png", new File(dir, c.id() + "-dessus.png"));
            // un plan par niveau de départ ou d'or
            Set<Integer> niveaux = new TreeSet<>();
            for (int yy = d.jeu()[1]; yy <= d.jeu()[1] + 12; yy++) {
                niveaux.add(yy);
            }
            d.departs().forEach(p -> niveaux.add((int) Math.floor(p.y())));
            
            int jx0 = d.jeu()[0] - 1;
            int jz0 = d.jeu()[2] - 1;
            int jw = d.jeu()[3] - jx0 + 2;
            int jh = d.jeu()[5] - jz0 + 2;
            for (int y : niveaux) {
                final int yy = y;
                if (vu.stream().noneMatch(k -> Parcours.pos(k)[1] == yy)) {
                    continue;
                }
                BufferedImage img = new BufferedImage(jw * PX, jh * PX, BufferedImage.TYPE_INT_RGB);
                Graphics2D gg = img.createGraphics();
                for (int x = 0; x < jw; x++) {
                    for (int z = 0; z < jh; z++) {
                        int wx = x + jx0;
                        int wz = z + jz0;
                        String sol = m.id(wx, y - 1, wz);
                        String pieds = m.id(wx, y, wz);
                        String tete = m.id(wx, y + 1, wz);
                        Color col = sol == null ? Color.BLACK : couleur(sol);
                        if (pieds != null && Parcours.classer(pieds) != Parcours.LIBRE) {
                            col = couleur(pieds).darker();
                        } else if (tete != null && Parcours.classer(tete) != Parcours.LIBRE) {
                            col = couleur(tete).darker().darker();
                        } else if (pieds != null) {
                            col = couleur(pieds);
                        }
                        gg.setColor(col);
                        gg.fillRect(x * PX, z * PX, PX, PX);
                        if (vu.contains(Parcours.cle(wx, y, wz))) {
                            gg.setColor(new Color(0, 255, 0, 90));
                            gg.fillRect(x * PX + 1, z * PX + 1, PX - 2, PX - 2);
                        }
                    }
                }
                for (PlanArene.Point p : d.departs()) {
                    if ((int) Math.floor(p.y()) == y) {
                        gg.setColor(Color.RED);
                        gg.fillOval((int) (Math.floor(p.x()) - jx0) * PX - 2, (int) (Math.floor(p.z()) - jz0) * PX - 2,
                                PX + 4, PX + 4);
                    }
                }
                for (PlanArene.Point p : d.sorties()) {
                    if ((int) Math.floor(p.y()) == y) {
                        gg.setColor(Color.YELLOW);
                        gg.fillOval((int) (Math.floor(p.x()) - jx0) * PX + 1, (int) (Math.floor(p.z()) - jz0) * PX + 1,
                                PX - 2, PX - 2);
                    }
                }
                gg.dispose();
                ImageIO.write(img, "png", new File(dir, c.id() + "-niveau-" + y + ".png"));
            }
        }
    }

    private static final Map<String, Color> COULEURS = Map.ofEntries(
            Map.entry("white", new Color(235, 235, 235)), Map.entry("light_gray", new Color(160, 160, 160)),
            Map.entry("gray", new Color(90, 90, 90)), Map.entry("black", new Color(30, 30, 30)),
            Map.entry("red", new Color(170, 40, 40)), Map.entry("orange", new Color(230, 120, 30)),
            Map.entry("yellow", new Color(240, 210, 50)), Map.entry("lime", new Color(120, 200, 40)),
            Map.entry("green", new Color(70, 110, 30)), Map.entry("cyan", new Color(30, 140, 150)),
            Map.entry("light_blue", new Color(100, 170, 230)), Map.entry("blue", new Color(50, 60, 170)),
            Map.entry("purple", new Color(120, 50, 170)), Map.entry("magenta", new Color(190, 70, 180)),
            Map.entry("pink", new Color(240, 150, 180)), Map.entry("brown", new Color(110, 70, 40)));

    static Color couleur(String etat) {
        String n = Maquette.id(etat);
        n = n.substring(n.indexOf(':') + 1);
        for (String c : new String[]{"light_blue", "light_gray", "white", "gray", "black", "red", "orange", "yellow",
                "lime", "green", "cyan", "blue", "purple", "magenta", "pink", "brown"}) {
            if (n.startsWith(c + "_")) {
                return COULEURS.get(c);
            }
        }
        if (n.contains("leaves") || n.contains("grass") || n.contains("moss") || n.contains("fern")) {
            return new Color(60, 140, 50);
        }
        if (n.contains("water")) {
            return new Color(40, 80, 200);
        }
        if (n.contains("glass")) {
            return new Color(170, 220, 230);
        }
        if (n.contains("dark_oak")) {
            return new Color(70, 45, 25);
        }
        if (n.contains("spruce")) {
            return new Color(110, 80, 45);
        }
        if (n.contains("birch")) {
            return new Color(210, 195, 140);
        }
        if (n.contains("oak") || n.contains("planks") || n.contains("barrel") || n.contains("bookshelf")) {
            return new Color(160, 120, 70);
        }
        if (n.contains("deepslate") || n.contains("blackstone") || n.contains("basalt")) {
            return new Color(60, 60, 65);
        }
        if (n.contains("calcite") || n.contains("quartz") || n.contains("diorite") || n.contains("snow")) {
            return new Color(230, 230, 225);
        }
        if (n.contains("copper")) {
            return new Color(190, 110, 70);
        }
        if (n.contains("iron")) {
            return new Color(200, 200, 205);
        }
        if (n.contains("gravel") || n.contains("path") || n.contains("dirt")) {
            return new Color(130, 110, 90);
        }
        if (n.contains("lantern") || n.contains("torch") || n.contains("lamp") || n.contains("light")
                || n.contains("froglight") || n.contains("bulb")) {
            return new Color(255, 230, 120);
        }
        if (n.contains("stone") || n.contains("andesite") || n.contains("tuff") || n.contains("cobble")) {
            return new Color(125, 125, 125);
        }
        return new Color(150, 130, 160);
    }
}
