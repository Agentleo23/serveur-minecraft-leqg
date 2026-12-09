package fr.leqg.minijeux.jeux.manhunt;

import fr.leqg.minijeux.jeu.PlanArene;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Le Camp du QG, construit par le code au départ de chaque partie (logique pure, testée) : un plancher rond au ras du
 * sol (posé sur des fondations jusqu'au terrain, dégagé au-dessus), une rose des vents au milieu, une balise dont le
 * faisceau magenta se voit de loin, un grand mât à drapeau, des poteaux à lanterne et fanions aux couleurs du QG, des
 * bancs, un établi et un peu de décor selon la carte ; au nord, la cage vitrée des chasseurs, ouverte (retirée) à la
 * fin de l'avance des coureurs ; au sud, les places de départ des coureurs, tournés vers la porte du camp. Les positions sont relatives au centre du plancher (dy = 0 : le plancher ; on se tient à dy = 1).
 */
public final class Camp {

    /** Rayon du plancher (blocs). */
    public static final double RAYON = 8.5;
    /** Rayon du bord en rondins. */
    public static final double RAYON_BORD = 9.5;
    /** Rayon dégagé au-dessus du camp (arbres, herbes…). */
    public static final int RAYON_DEGAGE = 11;
    /** Hauteur dégagée au-dessus du plancher. */
    public static final int HAUT_DEGAGE = 14;
    /** La cage : intérieur dx -3..3, dz -6..-4 ; murs autour, toit à dy = 4. */
    static final int CAGE_X = 3;
    static final int CAGE_Z1 = -6;
    static final int CAGE_Z2 = -4;
    /** Le point des spectateurs, au-dessus du camp. */
    static final int HAUT_SPECTATEURS = 14;
    /** Les poteaux de la porte du camp, au sud (x = -3 et 3) : les coureurs sortent entre eux, sans rien heurter. */
    static final int PORTE = 3;
    /** Le haut du grand mât (son drapeau en dessous, sa lanterne au-dessus). */
    static final int MAT = 11;

    /** Un bloc du camp : position relative et données (« minecraft:oak_stairs[facing=east] »). */
    public record Bloc(int dx, int dy, int dz, String donnees) {
    }

    private final CarteManhunt.Style style;
    private final Map<Long, Bloc> blocs = new LinkedHashMap<>();
    private final List<Bloc> cage = new ArrayList<>();
    private final List<int[]> colonnes = new ArrayList<>();
    private final List<Bloc> proteges = new ArrayList<>();

    public Camp(CarteManhunt.Style style) {
        this.style = style;
        dessiner();
    }

    private static long cle(int dx, int dy, int dz) {
        return ((long) (dx + 512) << 40) | ((long) (dy + 512) << 20) | (dz + 512);
    }

    static String nom(Material m) {
        return "minecraft:" + m.name().toLowerCase(Locale.ROOT);
    }

    private void poser(int dx, int dy, int dz, String donnees) {
        blocs.put(cle(dx, dy, dz), new Bloc(dx, dy, dz, donnees));
    }

    private void poser(int dx, int dy, int dz, Material m) {
        poser(dx, dy, dz, nom(m));
    }

    /** Distance au centre d'une colonne (au centre du bloc). */
    static double rayon(int dx, int dz) {
        return Math.sqrt((double) dx * dx + (double) dz * dz);
    }

    /** La couleur de la rose des vents à cette colonne du plancher, ou null (le plancher du paysage). */
    static @org.jetbrains.annotations.Nullable String rose(int dx, int dz) {
        int ax = Math.abs(dx);
        int az = Math.abs(dz);
        int d = Math.max(ax, az);
        if (d == 0) {
            return null; // la balise
        }
        if (d == 1) {
            // un anneau aux couleurs du QG autour de la balise
            return ax == 1 && az == 1 ? "minecraft:magenta_concrete" : "minecraft:light_blue_concrete";
        }
        boolean nord = dz < 0 && ax <= 1 && az >= ax;
        // les quatre pointes : larges de trois près du centre, d'un seul bloc ensuite, jusqu'à 7
        boolean branche = (ax == 0 || az == 0) && d <= 7 || (Math.min(ax, az) == 1 && d <= 3);
        if (branche) {
            return nord ? "minecraft:red_concrete" : "minecraft:white_concrete";
        }
        // les quatre pointes du milieu (nord-est…), plus courtes
        if (ax == az && d <= 4) {
            return "minecraft:light_gray_concrete";
        }
        return null;
    }

    private void dessiner() {
        int r = (int) Math.ceil(RAYON_BORD);
        // le plancher, son bord en rondins, et les colonnes à fonder jusqu'au sol
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = rayon(dx, dz);
                if (d <= RAYON) {
                    // une rose des vents au milieu (le nord en rouge : elle aide à lire la boussole)
                    String rose = rose(dx, dz);
                    poser(dx, 0, dz, rose != null ? rose : nom(style.sol()));
                    colonnes.add(new int[]{dx, dz});
                } else if (d <= RAYON_BORD) {
                    poser(dx, 0, dz, nom(style.bordure()) + "[axis=y]");
                    colonnes.add(new int[]{dx, dz});
                }
            }
        }
        // au milieu, une balise (visible de très loin, de jour comme de nuit) sur sa pyramide de fer cachée sous le
        // plancher ; personne ne peut la casser, ni la balise ni le fer (voir proteges())
        proteger(0, 0, 0, "minecraft:beacon");
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                proteger(dx, -1, dz, "minecraft:iron_block");
            }
        }
        // six poteaux à lanterne sur le bord, avec un fanion vers l'extérieur ; au sud, la porte du camp
        int[][] poteaux = {{0, -9}, {6, -6}, {9, 0}, {6, 6}, {-6, 6}, {-9, 0}, {-6, -6}};
        String[] couleurs = {"light_blue", "magenta"};
        for (int i = 0; i < poteaux.length; i++) {
            int x = poteaux[i][0];
            int z = poteaux[i][1];
            poser(x, 1, z, nom(style.pilier()) + "[axis=y]");
            poser(x, 2, z, nom(style.barriere()));
            poser(x, 3, z, nom(style.lumiere()) + "[hanging=false]");
            // le fanion, accroché au poteau, tourné vers l'extérieur du camp
            String face = Math.abs(x) >= Math.abs(z) ? (x > 0 ? "east" : "west") : (z > 0 ? "south" : "north");
            int fx = x + (face.equals("east") ? 1 : face.equals("west") ? -1 : 0);
            int fz = z + (face.equals("south") ? 1 : face.equals("north") ? -1 : 0);
            poser(fx, 1, fz, "minecraft:" + couleurs[i % 2] + "_wall_banner[facing=" + face + "]");
        }
        // la porte du camp, au sud (là où partent les coureurs) : deux poteaux, un linteau, une lanterne au milieu
        for (int x : new int[]{-PORTE, PORTE}) {
            for (int y = 1; y <= 3; y++) {
                poser(x, y, 9, nom(style.pilier()) + "[axis=y]");
            }
            poser(x, 1, 10, "minecraft:" + (x < 0 ? "light_blue" : "magenta") + "_wall_banner[facing=south]");
        }
        for (int x = -PORTE; x <= PORTE; x++) {
            poser(x, 4, 9, nom(style.pilier()) + "[axis=x]");
        }
        poser(0, 3, 9, nom(style.lumiere()) + "[hanging=true]");
        poser(-PORTE, 5, 9, nom(style.lumiere()) + "[hanging=false]");
        poser(PORTE, 5, 9, nom(style.lumiere()) + "[hanging=false]");
        // le grand mât au milieu, sur la balise : un verre magenta (le faisceau prend la couleur du QG), puis le mât,
        // ses fanions bien au-dessus des têtes (ils ne cachent rien au départ) et un grand drapeau en laine
        poser(0, 1, 0, "minecraft:magenta_stained_glass");
        for (int y = 2; y <= MAT; y++) {
            poser(0, y, 0, nom(style.barriere()));
        }
        poser(0, MAT + 1, 0, nom(style.lumiere()) + "[hanging=false]");
        poser(0, 7, 1, "minecraft:light_blue_wall_banner[facing=south]");
        poser(0, 7, -1, "minecraft:magenta_wall_banner[facing=north]");
        poser(-1, 7, 0, "minecraft:light_blue_wall_banner[facing=west]");
        String[] bandes = {"minecraft:light_blue_wool", nom(style.tissu()), "minecraft:magenta_wool"};
        for (int i = 0; i < bandes.length; i++) {
            for (int x = 1; x <= 5; x++) {
                poser(x, MAT - i, 0, bandes[i]);
            }
        }
        // des bancs à l'est et à l'ouest, tournés vers le mât
        for (int z = -1; z <= 1; z++) {
            poser(6, 1, z, nom(style.marche()) + "[facing=east,half=bottom,shape=straight]");
            poser(-6, 1, z, nom(style.marche()) + "[facing=west,half=bottom,shape=straight]");
        }
        // un établi, un four, du décor de la carte, des pots de fleurs
        poser(5, 1, 3, Material.CRAFTING_TABLE);
        poser(-5, 1, 3, "minecraft:furnace[facing=south]");
        poser(6, 1, 2, style.deco());
        poser(-6, 1, 2, style.deco());
        poser(6, 1, -2, style.deco());
        poser(-6, 1, -2, style.deco());
        poser(7, 1, 3, style.pot());
        poser(-7, 1, 3, style.pot());
        // la cage des chasseurs : murs de verre, coins en poteaux, toit en dalles
        for (int dx = -CAGE_X - 1; dx <= CAGE_X + 1; dx++) {
            for (int dz = CAGE_Z1 - 1; dz <= CAGE_Z2 + 1; dz++) {
                boolean bordX = dx == -CAGE_X - 1 || dx == CAGE_X + 1;
                boolean bordZ = dz == CAGE_Z1 - 1 || dz == CAGE_Z2 + 1;
                for (int y = 1; y <= 3; y++) {
                    if (bordX && bordZ) {
                        cage(dx, y, dz, nom(style.pilier()) + "[axis=y]");
                    } else if (bordX || bordZ) {
                        cage(dx, y, dz, "minecraft:glass");
                    }
                }
                cage(dx, 4, dz, nom(style.dalle()) + "[type=bottom]");
            }
        }
        // une lanterne sous le toit, au milieu de la cage
        cage(0, 3, (CAGE_Z1 + CAGE_Z2) / 2, nom(style.lumiere()) + "[hanging=true]");
    }

    private void proteger(int dx, int dy, int dz, String donnees) {
        poser(dx, dy, dz, donnees);
        proteges.add(new Bloc(dx, dy, dz, donnees));
    }

    /** Les blocs du camp que personne ne casse (la balise et son fer : sinon, 81 lingots offerts au départ). */
    public List<Bloc> proteges() {
        return List.copyOf(proteges);
    }

    /** Les lettres de la rose des vents (N, S, E, O), posées à plat sur le plancher : {lettre, dx, dz} (centre). */
    public static List<Object[]> lettres() {
        return List.of(new Object[]{"N", 0.5, -7.5}, new Object[]{"S", 0.5, 8.5}, new Object[]{"E", 8.5, 0.5},
                new Object[]{"O", -7.5, 0.5});
    }

    private void cage(int dx, int dy, int dz, String donnees) {
        Bloc b = new Bloc(dx, dy, dz, donnees);
        blocs.put(cle(dx, dy, dz), b);
        cage.add(b);
    }

    /** Tous les blocs du camp (cage comprise). */
    public List<Bloc> blocs() {
        return List.copyOf(blocs.values());
    }

    /** Les blocs de la cage (retirés à l'ouverture). */
    public List<Bloc> cage() {
        return List.copyOf(cage);
    }

    /** Les colonnes du plancher et de son bord (à fonder jusqu'au sol) : {dx, dz}. */
    public List<int[]> colonnes() {
        return List.copyOf(colonnes);
    }

    /** Le bloc posé à cette place, ou null. */
    public Bloc bloc(int dx, int dy, int dz) {
        return blocs.get(cle(dx, dy, dz));
    }

    /** Ce point (relatif, aux pieds) est-il dans la cage ? */
    public static boolean dansLaCage(double dx, double dy, double dz) {
        return dx >= -CAGE_X - 0.3 && dx <= CAGE_X + 1.3 && dz >= CAGE_Z1 - 0.3 && dz <= CAGE_Z2 + 1.3
                && dy >= 0.5 && dy <= 4;
    }

    /**
     * Les places de départ des coureurs (relatives, au centre des blocs, aux pieds) : au sud du mât, tournés vers le
     * sud (la sortie), sur trois rangées.
     */
    public static List<PlanArene.Point> placesCoureurs() {
        List<PlanArene.Point> out = new ArrayList<>();
        int[] xs = {0, -2, 2, -4, 4};
        for (int rang = 0; rang < 3; rang++) {
            for (int x : xs) {
                out.add(new PlanArene.Point(x + 0.5, 1, 3 + rang * 2 + 0.5, 0f, 0f));
            }
        }
        return out;
    }

    /** Les places des chasseurs, dans la cage, tournés vers le sud (vers le camp). */
    public static List<PlanArene.Point> placesChasseurs() {
        List<PlanArene.Point> out = new ArrayList<>();
        for (int dz = CAGE_Z2; dz >= CAGE_Z1; dz--) {
            for (int i = 0; i <= 2 * CAGE_X; i++) {
                int dx = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2);
                out.add(new PlanArene.Point(dx + 0.5, 1, dz + 0.5, 0f, 0f));
            }
        }
        return out;
    }

    /** Le point des spectateurs, au-dessus du camp, regardant vers le bas. */
    public static PlanArene.Point spectateurs() {
        return new PlanArene.Point(0.5, HAUT_SPECTATEURS, 10.5, 180f, 40f);
    }

    /** Où réapparaît un chasseur sans lit (au camp, au nord du mât : la cage n'est plus là). */
    public static List<PlanArene.Point> reapparitions() {
        List<PlanArene.Point> out = new ArrayList<>();
        int[] xs = {0, -2, 2, -4, 4};
        for (int x : xs) {
            out.add(new PlanArene.Point(x + 0.5, 1, -4.5, 0f, 0f));
        }
        return out;
    }
}
