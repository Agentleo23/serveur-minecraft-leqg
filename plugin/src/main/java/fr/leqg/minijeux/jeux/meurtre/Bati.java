package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;

/**
 * Les gestes pour bâtir les cartes du Meurtre au QG (logique pure) : pièces, portes, fenêtres, escaliers, échelles, et
 * meubles (chaises, tables, lits, étagères, lustres…), plus les points de la carte (départs, or). Les faces : « north »,
 * « south », « east », « west ». Une hauteur {@code y} de sol est celle du bloc du sol : les pieds sont à {@code y + 1}.
 */
public final class Bati {

    public final Maquette m = new Maquette();
    public final Pinceau p = new Pinceau(m);
    public final List<PlanArene.Point> departs = new ArrayList<>();
    public final List<int[]> or = new ArrayList<>();
    public final List<Ornement> ornements = new ArrayList<>();

    // ════════════════════════════════════════════════════════════
    //  Les bases
    // ════════════════════════════════════════════════════════════

    public void bloc(int x, int y, int z, String etat) {
        m.poser(x, y, z, etat);
    }

    public void boite(int x1, int y1, int z1, int x2, int y2, int z2, String etat) {
        p.boite(x1, y1, z1, x2, y2, z2, etat);
    }

    /** Vide un pavé (air). */
    public void vider(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    m.effacer(x, y, z);
                }
            }
        }
    }

    public void sol(int x1, int z1, int x2, int z2, int y, String etat) {
        p.boite(x1, y, z1, x2, y, z2, etat);
    }

    /** Un sol en damier de deux matières. */
    public void damier(int x1, int z1, int x2, int z2, int y, String a, String b) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                m.poser(x, y, z, ((x + z) & 1) == 0 ? a : b);
            }
        }
    }

    /** Un parquet : des lames (bûches dépouillées couchées) ou des planches en bandes alternées. */
    public void parquet(int x1, int z1, int x2, int z2, int y, String a, String b, boolean selonX) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                int k = selonX ? z : x;
                m.poser(x, y, z, Math.floorMod(k, 3) == 0 ? b : a);
            }
        }
    }

    /** Les murs d'une pièce, de {@code y1} à {@code y2}. */
    public void murs(int x1, int y1, int z1, int x2, int y2, int z2, String etat) {
        p.murs(x1, y1, z1, x2, y2, z2, etat);
    }

    /** Un mur droit (x constant ou z constant). */
    public void mur(int x1, int z1, int x2, int z2, int y1, int y2, String etat) {
        p.boite(x1, y1, z1, x2, y2, z2, etat);
    }

    /** Une ouverture (passage sans porte) dans un mur : vide de {@code y} (pieds) sur {@code h} blocs. */
    public void passage(int x1, int z1, int x2, int z2, int y, int h) {
        vider(x1, y, z1, x2, y + h - 1, z2);
    }

    /**
     * Une porte (deux moitiés) aux pieds {@code y} ; {@code face} : le côté vers lequel la porte s'ouvre. Ouverte au
     * départ si {@code ouverte}.
     */
    public void porte(int x, int y, int z, String bois, String face, boolean ouverte, boolean droite) {
        m.poser(x, y, z, Etats.porte(bois + "_door", face, false, droite, ouverte));
        m.poser(x, y + 1, z, Etats.porte(bois + "_door", face, true, droite, ouverte));
    }

    /** Une porte double : deux portes côte à côte (selon x si {@code selonX}), ouvertes. */
    public void porteDouble(int x, int y, int z, String bois, String face, boolean selonX, boolean ouverte) {
        porte(x, y, z, bois, face, ouverte, false);
        if (selonX) {
            porte(x + 1, y, z, bois, face, ouverte, true);
        } else {
            porte(x, y, z + 1, bois, face, ouverte, true);
        }
    }

    /** Une fenêtre de vitres dans un mur (pavé), avec un rebord en dalle sous la fenêtre côté {@code dehors}. */
    public void fenetre(int x1, int y1, int z1, int x2, int y2, int z2, String vitre) {
        p.boite(x1, y1, z1, x2, y2, z2, vitre);
    }

    /**
     * Un escalier droit qui monte vers {@code dir} : {@code hauteur} marches de {@code largeur} blocs (la largeur part
     * vers la droite de celui qui monte : est si on monte vers le nord). Le sol du bas est en {@code yBas} ; la dernière
     * marche est à {@code yBas + hauteur} (le sol du haut). Les marches sont pleines dessous ; le plafond au-dessus est
     * percé (deux blocs de passage, trois sous le palier).
     */
    public void escalier(int x, int z, int yBas, String dir, int largeur, int hauteur, String marche, String plein) {
        int dx = Etats.dx(dir);
        int dz = Etats.dz(dir);
        // la droite de celui qui monte
        int rx = -dz;
        int rz = dx;
        for (int i = 0; i < hauteur; i++) {
            for (int w = 0; w < largeur; w++) {
                int bx = x + dx * i + rx * w;
                int bz = z + dz * i + rz * w;
                int y = yBas + 1 + i;
                for (int yy = yBas + 1; yy < y; yy++) {
                    m.poser(bx, yy, bz, plein);
                }
                m.poser(bx, y, bz, Etats.escalier(marche, dir, false));
                vider(bx, y + 1, bz, bx, y + 3, bz);
            }
        }
        // l'arrivée : trois blocs de passage au-dessus du palier
        for (int w = 0; w < largeur; w++) {
            int bx = x + dx * hauteur + rx * w;
            int bz = z + dz * hauteur + rz * w;
            vider(bx, yBas + hauteur + 1, bz, bx, yBas + hauteur + 3, bz);
        }
    }

    /** Une échelle contre un mur, de {@code y1} à {@code y2} ; {@code face} : le côté opposé au mur. */
    public void echelle(int x, int z, int y1, int y2, String face) {
        for (int y = y1; y <= y2; y++) {
            m.poser(x, y, z, "ladder[facing=" + face + ",waterlogged=false]");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Lumières
    // ════════════════════════════════════════════════════════════

    /** Une lanterne suspendue à une chaîne de {@code n} maillons sous le plafond {@code yPlafond}. */
    public void suspension(int x, int yPlafond, int z, int n, String lanterne) {
        for (int i = 1; i <= n; i++) {
            m.poser(x, yPlafond - i, z, Etats.chaine("iron_chain", 'y'));
        }
        m.poser(x, yPlafond - n - 1, z, Etats.lanterne(lanterne, true));
    }

    /** Un lustre : une chaîne, une croix de barrières et quatre lanternes (ou bougies) autour. */
    public void lustre(int x, int yPlafond, int z, int n, String bois) {
        for (int i = 1; i <= n; i++) {
            m.poser(x, yPlafond - i, z, Etats.chaine("iron_chain", 'y'));
        }
        int y = yPlafond - n - 1;
        m.poser(x, y, z, bois + "_fence");
        m.poser(x + 1, y, z, bois + "_fence");
        m.poser(x - 1, y, z, bois + "_fence");
        m.poser(x, y, z + 1, bois + "_fence");
        m.poser(x, y, z - 1, bois + "_fence");
        m.poser(x + 1, y - 1, z, Etats.lanterne("lantern", true));
        m.poser(x - 1, y - 1, z, Etats.lanterne("lantern", true));
        m.poser(x, y - 1, z + 1, Etats.lanterne("lantern", true));
        m.poser(x, y - 1, z - 1, Etats.lanterne("lantern", true));
    }

    /** Une applique : une lanterne (non suspendue) posée sur une petite console en trappe. */
    public void applique(int x, int y, int z, String face) {
        m.poser(x, y, z, Etats.torcheMurale("wall_torch", face));
    }

    // ════════════════════════════════════════════════════════════
    //  Meubles (posés sur le sol {@code y} : le meuble est en {@code y + 1})
    // ════════════════════════════════════════════════════════════

    /** Une chaise : une marche tournée (on s'assoit en regardant vers {@code regarde}). */
    public void chaise(int x, int y, int z, String bois, String regarde) {
        m.poser(x, y + 1, z, Etats.escalier(bois + "_stairs", Etats.oppose(regarde), false));
    }

    /** Un fauteuil : une marche et deux accoudoirs en trappes ouvertes. */
    public void fauteuil(int x, int y, int z, String bois, String regarde, String accoudoir) {
        chaise(x, y, z, bois, regarde);
        int lx = Etats.dz(regarde);
        int lz = Etats.dx(regarde);
        m.poserSiVide(x + lx, y + 1, z + lz, Etats.trappe(accoudoir + "_trapdoor", direction(lx, lz), false, true));
        m.poserSiVide(x - lx, y + 1, z - lz, Etats.trappe(accoudoir + "_trapdoor", direction(-lx, -lz), false, true));
    }

    private static String direction(int dx, int dz) {
        if (dx > 0) {
            return "west";
        }
        if (dx < 0) {
            return "east";
        }
        return dz > 0 ? "north" : "south";
    }

    /** Une table : un plateau en dalle du haut sur un pied (barrière). */
    public void table(int x, int y, int z, String bois) {
        m.poser(x, y + 1, z, bois + "_fence");
        m.poser(x, y + 2, z, Etats.dalle(bois + "_slab", "bottom"));
    }

    /** Une longue table de {@code x1..x2 × z1..z2} : un plateau de dalles du haut, posé à la hauteur des chaises. */
    public void longueTable(int x1, int z1, int x2, int z2, int y, String plateau) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                m.poser(x, y + 1, z, Etats.dalle(plateau, "top"));
            }
        }
    }

    /** Des bougies posées. */
    public void bougies(int x, int y, int z, String couleur, int n) {
        m.poser(x, y, z, Etats.bougies(couleur.isEmpty() ? "candle" : couleur + "_candle", n, true));
    }

    /** Un lit (deux moitiés) ; {@code tete} : le côté de la tête du lit. */
    public void lit(int x, int y, int z, String couleur, String tete) {
        int dx = Etats.dx(tete);
        int dz = Etats.dz(tete);
        m.poser(x, y + 1, z, couleur + "_bed[facing=" + tete + ",occupied=false,part=foot]");
        m.poser(x + dx, y + 1, z + dz, couleur + "_bed[facing=" + tete + ",occupied=false,part=head]");
    }

    /** Une bibliothèque contre un mur : étagères sur {@code h} blocs, avec des étagères ciselées de temps en temps. */
    public void bibliotheque(int x1, int z1, int x2, int z2, int y, int h, String face) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                for (int yy = y + 1; yy <= y + h; yy++) {
                    boolean cisele = Math.floorMod(x * 7 + z * 13 + yy * 5, 9) == 0;
                    m.poser(x, yy, z, cisele ? "chiseled_bookshelf[facing=" + face
                            + ",slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=true,slot_3_occupied=true,"
                            + "slot_4_occupied=false,slot_5_occupied=true]" : "bookshelf");
                }
            }
        }
    }

    /** Un tapis rectangulaire avec une bordure. */
    public void tapis(int x1, int z1, int x2, int z2, int y, String fond, String bord) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                boolean edge = x == Math.min(x1, x2) || x == Math.max(x1, x2) || z == Math.min(z1, z2)
                        || z == Math.max(z1, z2);
                m.poserSiVide(x, y + 1, z, (edge ? bord : fond) + "_carpet");
            }
        }
    }

    /** Un pot de fleur (plante en pot) posé. */
    public void pot(int x, int y, int z, String plante) {
        m.poser(x, y, z, "potted_" + plante);
    }

    /** Une plante haute en pot : un tonneau ou un pot, et des feuilles d'azalée par-dessus. */
    public void planteHaute(int x, int y, int z) {
        m.poser(x, y + 1, z, "decorated_pot[facing=north,cracked=false,waterlogged=false]");
        m.poser(x, y + 2, z, Etats.feuilles("flowering_azalea_leaves"));
    }

    /** Une cheminée contre un mur (tournée vers {@code face}) : foyer, feu de camp, manteau et conduit. */
    public void cheminee(int x, int y, int z, String face, int hauteur, String pierre) {
        int lx = Etats.dz(face);
        int lz = Etats.dx(face);
        int bx = x - Etats.dx(face);
        int bz = z - Etats.dz(face);
        for (int s = -2; s <= 2; s++) {
            for (int yy = y + 1; yy <= y + hauteur; yy++) {
                m.poser(bx + lx * s, yy, bz + lz * s, pierre);
            }
        }
        for (int s = -2; s <= 2; s++) {
            boolean bord = Math.abs(s) == 2;
            m.poser(x + lx * s, y + 1, z + lz * s, bord ? pierre : null);
            m.poser(x + lx * s, y + 2, z + lz * s, bord ? pierre : null);
            m.poser(x + lx * s, y + 3, z + lz * s, Etats.escalier(pierre.replace("bricks", "brick")
                    .replace("_planks", "") + "_stairs", Etats.oppose(face), true));
        }
        m.poser(x, y + 1, z, Etats.feuDeCamp(true, face));
        m.poser(x + lx, y + 1, z + lz, Etats.lanterne("lantern", false));
        m.poser(x - lx, y + 1, z - lz, "iron_bars");
    }

    // ════════════════════════════════════════════════════════════
    //  Points de la carte
    // ════════════════════════════════════════════════════════════

    // ════════════════════════════════════════════════════════════
    //  Ornements (texte des pancartes, tableaux, cadres, mannequins)
    // ════════════════════════════════════════════════════════════

    /**
     * Une pancarte murale accrochée au bloc derrière ({@code x}, {@code y}, {@code z}), qui regarde vers {@code face},
     * avec son texte (lumineux, de la couleur donnée : « white », « gold », « aqua »…).
     */
    public void pancarte(int x, int y, int z, String bois, String face, String couleur, String... lignes) {
        m.poser(x, y, z, bois + "_wall_sign[facing=" + face + ",waterlogged=false]");
        ornements.add(new Ornement.Pancarte(x, y, z, List.of(lignes), couleur, true));
    }

    /** Un tableau (voir {@link Ornement.Tableau}). */
    public void tableau(int x, int y, int z, String face, String motif) {
        ornements.add(new Ornement.Tableau(x, y, z, face, motif));
    }

    /** Un cadre fixe avec un objet (voir {@link Ornement.Cadre}). */
    public void cadre(int x, int y, int z, String face, String objet) {
        ornements.add(new Ornement.Cadre(x, y, z, face, objet));
    }

    /** Un mannequin de couture posé sur le sol {@code y} (pieds à {@code y + 1}). */
    public void mannequin(int x, int y, int z, float yaw, String tunique) {
        ornements.add(new Ornement.Mannequin(x, y + 1, z, yaw, tunique));
    }

    /** Une lampe d'alarme rouge : une lampe allumée derrière un verre rouge (le verre côté {@code face}). */
    public void alarme(int x, int y, int z, String face) {
        m.poser(x, y, z, "redstone_lamp[lit=true]");
        m.poser(x + Etats.dx(face), y, z + Etats.dz(face), "red_stained_glass");
    }

    /** Un point de départ (pieds à {@code y + 1}), tourné vers {@code yaw}. */
    public void depart(int x, int y, int z, float yaw) {
        departs.add(new PlanArene.Point(x + 0.5, y + 1, z + 0.5, yaw, 0f));
    }

    /**
     * La place libre la plus proche de ({@code x}, {@code z}) sur le sol {@code y} (pieds et tête vides, un vrai sol
     * dessous, à au moins un bloc d'un meuble si possible), cherchée jusqu'à 5 blocs autour ; sinon le point lui-même.
     */
    public int[] libre(int x, int y, int z) {
        int[] mieux = null;
        int score = Integer.MAX_VALUE;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                int px = x + dx;
                int pz = z + dz;
                if (!m.vide(px, y + 1, pz) || !m.vide(px, y + 2, pz) || m.vide(px, y, pz)) {
                    continue;
                }
                String sol = m.id(px, y, pz);
                if (sol == null || sol.contains("farmland") || sol.contains("water")) {
                    continue;
                }
                int s = dx * dx + dz * dz;
                // on préfère une place dégagée tout autour (pas collée à un meuble)
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    if (!m.vide(px + d[0], y + 1, pz + d[1])) {
                        s += 6;
                    }
                }
                if (s < score) {
                    score = s;
                    mieux = new int[]{px, pz};
                }
            }
        }
        return mieux == null ? new int[]{x, z} : mieux;
    }

    /** Un départ sur la place libre la plus proche. */
    public void departLibre(int x, int y, int z, float yaw) {
        int[] p = libre(x, y, z);
        depart(p[0], y, p[1], yaw);
    }

    /** De l'or sur la place libre la plus proche (jamais deux fois au même endroit). */
    public void orLibre(int x, int y, int z) {
        int[] p = libre(x, y, z);
        for (int[] o : or) {
            if (o[0] == p[0] && o[1] == y + 1 && o[2] == p[1]) {
                return;
            }
        }
        or(p[0], y, p[1]);
    }

    /** Un point où un lingot d'or peut apparaître (pieds à {@code y + 1}). */
    public void or(int x, int y, int z) {
        or.add(new int[]{x, y + 1, z});
    }

    // ════════════════════════════════════════════════════════════
    //  Le regard des départs
    // ════════════════════════════════════════════════════════════

    /** Les huit directions (dx, dz). */
    public static final int[][] HUIT = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}};

    /**
     * Voit-on à travers ce bloc (à hauteur des yeux) ? L'air, et les petites choses (tapis, lanternes, chaînes,
     * bougies, pancartes, barrières, barreaux, portes ouvertes…). Une vitre, un mur, un meuble, une haie arrêtent le
     * regard (on veut voir la pièce, pas le mur ni la nuit dehors).
     */
    public static boolean transparent(@org.jetbrains.annotations.Nullable String id) {
        if (id == null) {
            return true;
        }
        String n = id.substring(id.indexOf(':') + 1);
        return n.endsWith("_carpet") || n.endsWith("torch") || n.endsWith("lantern") || n.endsWith("chain")
                || n.endsWith("_button") || n.equals("lever") || n.endsWith("candle") || n.endsWith("rail")
                || n.endsWith("pressure_plate") || n.equals("vine") || n.equals("ladder") || n.endsWith("_sign")
                || n.equals("light") || n.equals("glow_lichen") || n.endsWith("_fence") || n.endsWith("_bars")
                || n.startsWith("potted_") || n.equals("flower_pot") || n.equals("snow")
                || n.equals("short_grass") || n.equals("fern") || n.endsWith("_tulip") || n.equals("allium")
                || n.equals("cornflower") || n.equals("azure_bluet") || n.equals("blue_orchid")
                || n.equals("lily_of_the_valley") || n.equals("sea_pickle") || n.equals("end_rod");
    }

    /**
     * Combien de blocs on voit devant soi, à hauteur des yeux ({@code yOeil} : le bloc de la tête), dans la direction
     * ({@code dx}, {@code dz}), jusqu'à {@code max}. En diagonale, un coin fermé des deux côtés arrête le regard.
     */
    public static int vue(Maquette m, int x, int yOeil, int z, int dx, int dz, int max) {
        int n = 0;
        int cx = x;
        int cz = z;
        while (n < max) {
            if (dx != 0 && dz != 0 && (!transparent(m.id(cx + dx, yOeil, cz)) || !transparent(m.id(cx, yOeil, cz + dz)))) {
                break;
            }
            cx += dx;
            cz += dz;
            if (!transparent(m.id(cx, yOeil, cz))) {
                break;
            }
            n++;
        }
        return n;
    }

    /** L'angle (yaw de Minecraft) d'une direction : 0 vers le sud (+z), 90 vers l'ouest (-x). */
    public static float yaw(int dx, int dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /**
     * Tourne chaque départ vers la plus longue vue dégagée (huit directions, à hauteur des yeux) : personne ne démarre le
     * nez dans un mur. À vue presque égale, on préfère regarder vers le centre de la carte ({@code cx}, {@code cz}).
     */
    public void orienter(int cx, int cz) {
        List<PlanArene.Point> tournes = new ArrayList<>();
        for (PlanArene.Point d : departs) {
            int x = (int) Math.floor(d.x());
            int yOeil = (int) Math.floor(d.y()) + 1;
            int z = (int) Math.floor(d.z());
            double vx = cx - (x + 0.5);
            double vz = cz - (z + 0.5);
            double vn = Math.max(1e-6, Math.sqrt(vx * vx + vz * vz));
            double mieux = -1;
            float yaw = d.yaw();
            for (int[] h : HUIT) {
                double diag = h[0] != 0 && h[1] != 0 ? Math.sqrt(2) : 1;
                double loin = vue(m, x, yOeil, z, h[0], h[1], 16) * diag;
                double versCentre = (h[0] * vx + h[1] * vz) / (vn * diag);
                double score = Math.min(loin, 12) + 0.75 * versCentre + (diag > 1 ? -0.3 : 0);
                if (score > mieux) {
                    mieux = score;
                    yaw = yaw(h[0], h[1]);
                }
            }
            tournes.add(new PlanArene.Point(d.x(), d.y(), d.z(), yaw, 0f));
        }
        departs.clear();
        departs.addAll(tournes);
    }

    // ════════════════════════════════════════════════════════════
    //  La clôture invisible
    // ════════════════════════════════════════════════════════════

    /**
     * Des murs invisibles (barrières) tout autour d'un pavé et un plafond invisible : personne n'en sort. Seulement là où
     * il n'y a rien (le décor reste).
     */
    public void enclos(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                m.poserSiVide(x, y, z1, "barrier");
                m.poserSiVide(x, y, z2, "barrier");
            }
            for (int z = z1; z <= z2; z++) {
                m.poserSiVide(x1, y, z, "barrier");
                m.poserSiVide(x2, y, z, "barrier");
            }
        }
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                m.poserSiVide(x, y2, z, "barrier");
            }
        }
    }
}
