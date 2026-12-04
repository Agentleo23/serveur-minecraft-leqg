package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les cartes du Block Party : la piste libre et fermée, une fosse sous la piste, un décor riche. */
class CartesBlockPartyTest {

    static final int[] JOUEURS = {2, 6, 15};

    static List<Arene> toutes() {
        List<Arene> out = new ArrayList<>();
        for (CarteBlockParty c : CarteBlockParty.values()) {
            for (int j : JOUEURS) {
                out.add(c.dessiner(j, 11));
            }
        }
        return out;
    }

    static final List<Arene> TOUTES = toutes();

    private static String nom(Arene a) {
        return a.carte().nom() + " (côté " + a.cote() + ")";
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (Arene a : TOUTES) {
            for (String etat : a.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, nom(a) + " : bloc inconnu : " + etat);
            }
        }
    }

    @Test
    void laPisteEstLibreAuDessusEtVideDessous() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            int d = a.debut();
            for (int x = d; x < d + a.cote(); x++) {
                for (int z = d; z < d + a.cote(); z++) {
                    String sol = m.id(x, Piste.SOL, z);
                    assertNotNull(sol, nom(a) + " : trou dans la piste " + x + " " + z);
                    Couleur.deBloc(sol);
                    for (int y = Piste.SOL + 1; y <= Piste.SOL + Piste.MUR; y++) {
                        String id = m.id(x, y, z);
                        assertTrue(id == null || id.endsWith(":light"), nom(a) + " : " + id + " au-dessus de la piste "
                                + x + " " + y + " " + z);
                    }
                    for (int y = Piste.SOL - Piste.FOSSE; y < Piste.SOL; y++) {
                        assertTrue(m.vide(x, y, z), nom(a) + " : " + m.id(x, y, z) + " sous la piste " + x + " " + y
                                + " " + z);
                    }
                }
            }
        }
    }

    @Test
    void unMurInvisibleFermeLaPiste() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            for (int x = -Piste.ZONE; x < Piste.ZONE; x++) {
                for (int z = -Piste.ZONE; z < Piste.ZONE; z++) {
                    if (Piste.mur(a.cote(), x, z)) {
                        for (int y = Piste.SOL + 1; y <= Piste.SOL + Piste.MUR; y++) {
                            assertTrue(m.est(x, y, z, "barrier"), nom(a) + " : mur ouvert en " + x + " " + y + " " + z);
                        }
                    }
                }
            }
        }
    }

    @Test
    void lesDepartsEtLeDjSontALeurPlace() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            for (PlanArene.Point p : a.apparitions()) {
                assertTrue(a.piste((int) Math.floor(p.x()), Piste.SOL, (int) Math.floor(p.z())), nom(a) + " " + p);
            }
            PlanArene.Point s = a.spectateurs();
            int sx = (int) Math.floor(s.x());
            int sy = (int) Math.floor(s.y());
            int sz = (int) Math.floor(s.z());
            assertTrue(m.vide(sx, sy, sz) && m.vide(sx, sy + 1, sz), nom(a) + " : spectateurs dans un bloc");
            assertFalse(a.horsLimite(s.x(), s.y(), s.z()), nom(a));
            for (PlanArene.Point f : a.foule()) {
                int x = (int) Math.floor(f.x());
                int y = (int) Math.floor(f.y());
                int z = (int) Math.floor(f.z());
                assertTrue(traversable(m.id(x, y, z)),
                        nom(a) + " : personnage dans " + m.id(x, y, z) + " en " + x + " " + y + " " + z);
                assertTrue(traversable(m.id(x, y + 1, z)),
                        nom(a) + " : tête de personnage dans " + m.id(x, y + 1, z) + " en " + x + " " + y + " " + z);
                String dessous = m.etat(x, y - 1, z);
                assertNotNull(dessous, nom(a) + " : personnage dans le vide en " + x + " " + y + " " + z);
            }
            if (a.dj() != null) {
                PlanArene.Point dj = a.dj();
                assertTrue(m.vide((int) Math.floor(dj.x()), (int) Math.floor(dj.y()), (int) Math.floor(dj.z())),
                        nom(a) + " : DJ dans " + m.id((int) Math.floor(dj.x()), (int) Math.floor(dj.y()),
                                (int) Math.floor(dj.z())));
            }
            assertFalse(a.feux().isEmpty());
        }
    }

    private static boolean traversable(String id) {
        return id == null || id.endsWith("carpet") || id.endsWith(":light") || id.endsWith("pressure_plate")
                || id.endsWith("short_grass") || id.endsWith("fern") || id.contains("flower") || id.endsWith("snow");
    }

    @Test
    void lePodiumEstLibreSurLaScene() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            PlanArene.Point p = a.podium();
            for (int dx = -2; dx <= 2; dx++) {
                // la place d'honneur et sa largeur (plusieurs gagnants côte à côte)
                double rad = Math.toRadians(p.yaw());
                int x = (int) Math.floor(p.x() + Math.cos(rad) * dx);
                int z = (int) Math.floor(p.z() + Math.sin(rad) * dx);
                int y = (int) Math.floor(p.y());
                assertTrue(traversable(m.id(x, y, z)) && traversable(m.id(x, y + 1, z)),
                        nom(a) + " : podium dans " + m.id(x, y, z) + " / " + m.id(x, y + 1, z) + " en " + x + " " + y + " " + z);
                assertNotNull(m.etat(x, y - 1, z), nom(a) + " : podium dans le vide en " + x + " " + z);
            }
            assertTrue(p.y() > Piste.SOL + 1, nom(a) + " : le podium est sur la scène, au-dessus de la piste");
        }
    }

    @Test
    void lesSpectateursVoientLEnseigneDeLaBoiteEnEntier() {
        for (int j : JOUEURS) {
            Arene a = CarteBlockParty.BOITE.dessiner(j, 11);
            Maquette m = a.maquette();
            PlanArene.Point s = a.spectateurs();
            double ex = s.x();
            double ey = s.y() + 1.62;
            double ez = s.z();
            int vus = 0;
            for (Arene.Lumiere l : a.lumieres()) {
                if (l.z() != DessinBoite.Z1 || l.y() < Piste.SOL + 7) {
                    continue; // seulement les lettres de l'enseigne
                }
                double tx = l.x() + 0.5;
                double ty = l.y() + 0.5;
                double tz = l.z() + 1.0;
                double d = Math.sqrt((tx - ex) * (tx - ex) + (ty - ey) * (ty - ey) + (tz - ez) * (tz - ez));
                for (double t = 0.5; t < d - 0.6; t += 0.1) {
                    double k = t / d;
                    int x = (int) Math.floor(ex + (tx - ex) * k);
                    int y = (int) Math.floor(ey + (ty - ey) * k);
                    int z = (int) Math.floor(ez + (tz - ez) * k);
                    String id = m.id(x, y, z);
                    assertTrue(id == null || id.endsWith(":light") || id.endsWith("barrier") || id.endsWith("chain"),
                            "lettre " + l + " cachée par " + id + " en " + x + " " + y + " " + z);
                }
                vus++;
            }
            assertTrue(vus > 40, "lettres de l'enseigne : " + vus);
        }
    }

    @Test
    void leDecorEstRicheEtLesLumieresNombreuses() {
        for (CarteBlockParty c : CarteBlockParty.values()) {
            Arene a = c.dessiner(15, 3);
            Map<String, Integer> compte = a.maquette().compte();
            assertTrue(compte.size() >= 60, nom(a) + " : " + compte.size() + " sortes de blocs");
            assertTrue(a.lumieres().size() >= 80, nom(a) + " : " + a.lumieres().size() + " lumières");
            assertTrue(a.lumieres().size() <= 1500, nom(a) + " : " + a.lumieres().size() + " lumières");
            for (Arene.Lumiere l : a.lumieres()) {
                String id = a.maquette().id(l.x(), l.y(), l.z());
                if (l.estAmpoule()) {
                    // une ampoule affichée : rien dans la maquette, ou ce qui la tient (chaîne, poteau)
                    assertTrue(id == null || id.endsWith("chain") || id.endsWith("fence"),
                            nom(a) + " : ampoule dans " + id + " en " + l);
                    continue;
                }
                assertNotNull(id, nom(a) + " : lumière effacée en " + l);
                assertTrue(id.endsWith(l.famille()), nom(a) + " : lumière remplacée par " + id + " en " + l);
                assertFalse(Piste.dedans(a.cote(), l.x(), l.z()) && l.y() > Piste.SOL - Piste.FOSSE
                        && l.y() <= Piste.SOL + Piste.MUR, nom(a) + " : lumière dans la colonne de jeu " + l);
            }
        }
    }

    @Test
    void chaqueCarteASonCaractere() {
        Map<String, Integer> boite = CarteBlockParty.BOITE.dessiner(6, 1).maquette().compte();
        Map<String, Integer> foire = CarteBlockParty.FOIRE.dessiner(6, 1).maquette().compte();
        Map<String, Integer> plage = CarteBlockParty.PLAGE.dessiner(6, 1).maquette().compte();
        assertTrue(boite.getOrDefault("minecraft:polished_blackstone", 0) > 100, "la salle");
        assertTrue(foire.getOrDefault("minecraft:grass_block", 0) > 5000, "la pelouse");
        assertTrue(plage.getOrDefault("minecraft:water", 0) > 50_000, "la mer");
        assertTrue(plage.getOrDefault("minecraft:jungle_log", 0) > 50, "les palmiers");
    }

    @Test
    void lesCartesSeDessinentVite() {
        for (CarteBlockParty c : CarteBlockParty.values()) {
            long t = System.nanoTime();
            Arene a = c.dessiner(15, 123);
            long ms = (System.nanoTime() - t) / 1_000_000;
            assertTrue(ms < 4000, c.nom() + " : " + ms + " ms");
            assertEquals(c, a.carte());
        }
    }

    /** Images (vue de dessus et coupe) pour regarder les cartes : seulement avec -Dblockparty.images=dossier. */
    @Test
    void images() throws Exception {
        String dir = System.getProperty("blockparty.images");
        if (dir == null || dir.isBlank()) {
            return;
        }
        new File(dir).mkdirs();
        for (CarteBlockParty c : CarteBlockParty.values()) {
            Arene a = c.dessiner(8, 42);
            Maquette m = a.maquette();
            int x0 = m.minX();
            int z0 = m.minZ();
            int w = m.maxX() - x0 + 1;
            int h = m.maxZ() - z0 + 1;
            int px = w > 160 ? 2 : 4;
            BufferedImage top = new BufferedImage(w * px, h * px, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = top.createGraphics();
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < h; z++) {
                    for (int y = m.maxY(); y >= m.minY(); y--) {
                        String id = m.id(x + x0, y, z + z0);
                        if (id != null && !id.endsWith("barrier") && !id.endsWith(":light")) {
                            Color col = couleur(id);
                            float f = 0.55f + 0.45f * (y - m.minY()) / Math.max(1f, m.maxY() - m.minY());
                            g.setColor(new Color(Math.min(255, (int) (col.getRed() * f)),
                                    Math.min(255, (int) (col.getGreen() * f)), Math.min(255, (int) (col.getBlue() * f))));
                            g.fillRect(x * px, z * px, px, px);
                            break;
                        }
                    }
                }
            }
            g.setColor(Color.RED);
            for (PlanArene.Point p : a.apparitions()) {
                g.fillOval((int) ((p.x() - x0) * px) - 2, (int) ((p.z() - z0) * px) - 2, 5, 5);
            }
            g.dispose();
            ImageIO.write(top, "png", new File(dir, c.id() + "-dessus.png"));
            // vue de face (depuis le sud, en regardant le nord) et de côté
            for (boolean face : new boolean[]{true, false}) {
                int lw = face ? w : h;
                int hy = m.maxY() - m.minY() + 1;
                BufferedImage img = new BufferedImage(lw * px, hy * px, BufferedImage.TYPE_INT_RGB);
                Graphics2D gg = img.createGraphics();
                gg.setColor(new Color(40, 40, 70));
                gg.fillRect(0, 0, lw * px, hy * px);
                for (int i = 0; i < lw; i++) {
                    for (int y = m.minY(); y <= m.maxY(); y++) {
                        int prof = face ? h : w;
                        for (int k = 0; k < prof; k++) {
                            int x = face ? i + x0 : (x0 + w - 1 - k);
                            int z = face ? (z0 + h - 1 - k) : i + z0;
                            String id = m.id(x, y, z);
                            if (id != null && !id.endsWith("barrier") && !id.endsWith(":light")) {
                                Color col = couleur(id);
                                float f = 1f - 0.5f * k / prof;
                                gg.setColor(new Color((int) (col.getRed() * f), (int) (col.getGreen() * f),
                                        (int) (col.getBlue() * f)));
                                gg.fillRect(i * px, (m.maxY() - y) * px, px, px);
                                break;
                            }
                        }
                    }
                }
                gg.dispose();
                ImageIO.write(img, "png", new File(dir, c.id() + (face ? "-face.png" : "-cote.png")));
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
        if (n.contains("sand")) {
            return new Color(220, 205, 150);
        }
        if (n.contains("hay") || n.contains("bamboo") || n.contains("gold")) {
            return new Color(220, 190, 60);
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
