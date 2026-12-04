package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.meurtre.Bati;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les gestes communs aux cartes du Cache-cache (logique pure) : maisons et toits, étals, piles d'objets, rayonnages,
 * arbres, la salle d'attente des chercheurs, les déguisements de la carte. Reprend la boîte à outils du Meurtre au QG
 * ({@link Bati}) pour les meubles. Une hauteur {@code y} de sol est celle du bloc du sol : les pieds sont à {@code y+1}.
 *
 * <p>Les déguisements sont les états exacts posés dans le décor ({@link #TONNEAU}…) : un cacheur devenu « vrai bloc »
 * ressemble trait pour trait aux objets autour de lui.
 */
final class Atelier {

    // ── les objets du décor qui servent aussi de déguisements (mêmes états partout) ──
    static final String TONNEAU = "barrel[facing=up,open=false]";
    static final String FOIN = "hay_block[axis=y]";
    static final String CITROUILLE = "carved_pumpkin[facing=south]";
    static final String CITROUILLE_LUMINEUSE = "jack_o_lantern[facing=south]";
    static final String POTIRON = "pumpkin";
    static final String MELON = "melon";
    static final String ENCLUME = "anvil[facing=north]";
    static final String BIBLIOTHEQUE = "bookshelf";
    static final String ETABLI = "crafting_table";
    static final String LANTERNE = "lantern[hanging=false,waterlogged=false]";
    static final String LANTERNE_AME = "soul_lantern[hanging=false,waterlogged=false]";
    static final String CHAUDRON = "cauldron";
    static final String POT = "potted_red_tulip";
    static final String POT_CACTUS = "potted_cactus";
    static final String POT_MORT = "potted_dead_bush";
    static final String COMPOSTEUR = "composter[level=0]";
    static final String FOURNEAU = "furnace[facing=south,lit=false]";
    static final String FUMOIR = "smoker[facing=south,lit=false]";
    static final String METIER = "loom[facing=south]";
    static final String FORGERON = "smithing_table";
    static final String CIBLE = "target[power=0]";
    static final String RUCHE = "bee_nest[facing=south,honey_level=0]";
    static final String ALGUES = "dried_kelp_block";

    final Bati b = new Bati();
    final Maquette m = b.m;
    final SplittableRandom r;
    final List<PlanArene.Point> sorties = new ArrayList<>();
    final Map<String, Deguisement> deguisements = new LinkedHashMap<>();
    PlanArene.Point salle;

    Atelier(long graine) {
        this.r = new SplittableRandom(graine);
    }

    /** Un déguisement proposé sur cette carte (dans l'ordre du menu). */
    void deguisement(String id, String nom, String etat) {
        deguisements.put(id, new Deguisement(id, nom, etat));
    }

    void bloc(int x, int y, int z, String etat) {
        m.poser(x, y, z, etat);
    }

    void siVide(int x, int y, int z, String etat) {
        m.poserSiVide(x, y, z, etat);
    }

    // ════════════════════════════════════════════════════════════
    //  Bâtiments
    // ════════════════════════════════════════════════════════════

    /**
     * Les murs d'un bâtiment de {@code x1..x2 × z1..z2}, de {@code y + 1} à {@code y + h}, avec poteaux d'angle et
     * un plancher en {@code y}. L'intérieur est vidé.
     */
    void coque(int x1, int z1, int x2, int z2, int y, int h, String mur, String poteau, String sol) {
        b.vider(x1, y + 1, z1, x2, y + h, z2);
        b.sol(x1, z1, x2, z2, y, sol);
        b.murs(x1, y + 1, z1, x2, y + h, z2, mur);
        for (int[] c : new int[][]{{x1, z1}, {x1, z2}, {x2, z1}, {x2, z2}}) {
            b.p.colonne(c[0], c[1], y + 1, y + h, poteau);
        }
    }

    /**
     * Un toit à deux pans (pignons) au-dessus de {@code x1..x2 × z1..z2}, posé sur {@code y} (le haut des murs) ; le
     * faîtage suit l'axe x si {@code selonX}. Débord d'un bloc ; les pignons sont fermés en {@code pignon}.
     */
    /** La dalle d'un bloc plein (planches, briques, tuiles, ou « bloc_slab »), ou null s'il n'en a pas. */
    static @org.jetbrains.annotations.Nullable String dalleDe(String plein) {
        String id = plein.contains(":") ? plein.substring(plein.indexOf(':') + 1) : plein;
        String d = id.endsWith("_planks") ? id.replace("_planks", "_slab") : id.endsWith("bricks")
                ? id.substring(0, id.length() - 1) + "_slab" : id.endsWith("tiles") ? id.substring(0, id.length() - 1)
                + "_slab" : id + "_slab";
        org.bukkit.Material m = org.bukkit.Material.matchMaterial(d);
        return m != null && m.name().endsWith("_SLAB") ? d : null;
    }

    void toit(int x1, int z1, int x2, int z2, int y, String marche, String plein, String pignon, boolean selonX) {
        int a1 = selonX ? z1 : x1;
        int a2 = selonX ? z2 : x2;
        int l1 = selonX ? x1 : z1;
        int l2 = selonX ? x2 : z2;
        int demi = (a2 - a1 + 2) / 2;
        for (int i = 0; i <= demi; i++) {
            int yy = y + i;
            int bas = a1 - 1 + i;
            int haut = a2 + 1 - i;
            if (bas > haut) {
                break;
            }
            for (int l = l1 - 1; l <= l2 + 1; l++) {
                if (bas == haut) {
                    String dalle = dalleDe(plein);
                    poserT(selonX, l, yy, bas, dalle == null ? plein : Etats.dalle(dalle, "bottom"));
                    continue;
                }
                poserT(selonX, l, yy, bas, Etats.escalier(marche, selonX ? "south" : "east", false));
                poserT(selonX, l, yy, haut, Etats.escalier(marche, selonX ? "north" : "west", false));
                if (i > 0) {
                    // l'intérieur du pan (sous les tuiles)
                    poserT(selonX, l, yy - 1, bas, plein);
                    poserT(selonX, l, yy - 1, haut, plein);
                }
            }
            // les pignons
            for (int a = bas + 1; a <= haut - 1; a++) {
                poserT(selonX, l1, yy, a, pignon);
                poserT(selonX, l2, yy, a, pignon);
            }
        }
    }

    private void poserT(boolean selonX, int l, int y, int a, String etat) {
        if (selonX) {
            m.poser(l, y, a, etat);
        } else {
            m.poser(a, y, l, etat);
        }
    }

    /** Des fenêtres régulières sur un mur droit (x constant ou z constant), à la hauteur {@code y}. */
    void fenetres(int x1, int z1, int x2, int z2, int y, int pas, String vitre) {
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int i = 2; i < n - 1; i += pas) {
            int x = x1 == x2 ? x1 : Math.min(x1, x2) + i;
            int z = z1 == z2 ? z1 : Math.min(z1, z2) + i;
            m.poser(x, y, z, vitre);
            m.poser(x, y + 1, z, vitre);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Objets
    // ════════════════════════════════════════════════════════════

    /**
     * Sème des objets sur un sol : à chaque place libre (sol plein, deux blocs d'air) choisie au hasard, un objet tiré
     * parmi {@code objets}, sans jamais boucher un passage (jamais deux voisins pleins de part et d'autre).
     */
    void semer(int x1, int z1, int x2, int z2, int y, double chance, String... objets) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                if (r.nextDouble() >= chance || !placeLibre(x, y, z)) {
                    continue;
                }
                boolean ns = !m.vide(x, y + 1, z - 1) && !m.vide(x, y + 1, z + 1);
                boolean eo = !m.vide(x - 1, y + 1, z) && !m.vide(x + 1, y + 1, z);
                if (ns || eo) {
                    continue;
                }
                m.poser(x, y + 1, z, objets[r.nextInt(objets.length)]);
            }
        }
    }

    /** Une place libre : sol plein, pieds et tête vides. */
    boolean placeLibre(int x, int y, int z) {
        return !m.vide(x, y, z) && m.vide(x, y + 1, z) && m.vide(x, y + 2, z)
                && !String.valueOf(m.id(x, y, z)).contains("slab") && !String.valueOf(m.id(x, y, z)).contains("stairs");
    }

    /** Une pile de {@code n} objets (sur le sol {@code y}). */
    void pile(int x, int y, int z, String etat, int n) {
        for (int i = 1; i <= n; i++) {
            m.poser(x, y + i, z, etat);
        }
    }

    /**
     * Un tas d'objets d'une seule sorte en escalier (un « tas de foin », des tonneaux entassés) au-dessus du rectangle,
     * avec des trous ici et là (des places pour se glisser dans le tas).
     */
    void tas(int x1, int z1, int x2, int z2, int y, int hMax, String etat) {
        int cx2 = x1 + x2;
        int cz2 = z1 + z2;
        double rx = Math.max(1, (x2 - x1) / 2.0 + 0.5);
        double rz = Math.max(1, (z2 - z1) / 2.0 + 0.5);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double d = Math.max(Math.abs(2 * x - cx2) / (2 * rx), Math.abs(2 * z - cz2) / (2 * rz));
                int h = (int) Math.round(hMax * (1 - d) + 0.6);
                if (r.nextDouble() < 0.12 && ouvertDehors(x, y, z, x1, z1, x2, z2)) {
                    continue; // un trou (seulement au bord du tas, ouvert vers dehors : on en ressort)
                }
                for (int i = 1; i <= Math.max(1, h); i++) {
                    m.poser(x, y + i, z, etat);
                }
            }
        }
    }

    private boolean ouvertDehors(int x, int y, int z, int x1, int z1, int x2, int z2) {
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int nx = x + d[0];
            int nz = z + d[1];
            boolean dehors = nx < x1 || nx > x2 || nz < z1 || nz > z2;
            if (dehors && m.vide(nx, y + 1, nz) && m.vide(nx, y + 2, nz) && !m.vide(nx, y, nz)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Un étal de marché : quatre poteaux, un auvent rayé de deux laines, un comptoir de dalles et des objets posés
     * devant et dessous. {@code face} : le côté des clients.
     */
    void etal(int x, int z, int y, String face, String laineA, String laineB, String... objets) {
        int dx = Etats.dx(face);
        int dz = Etats.dz(face);
        int lx = dz == 0 ? 0 : 1;
        int lz = dz == 0 ? 1 : 0;
        // 3 de large, 2 de profondeur
        for (int s = -1; s <= 1; s += 2) {
            for (int p = 0; p <= 1; p++) {
                int px = x + lx * s * 1 - dx * p;
                int pz = z + lz * s * 1 - dz * p;
                b.p.colonne(px, pz, y + 1, y + 3, "spruce_fence");
            }
        }
        for (int s = -2; s <= 2; s++) {
            for (int p = -1; p <= 2; p++) {
                int px = x + lx * s - dx * p;
                int pz = z + lz * s - dz * p;
                m.poser(px, y + 4, pz, (s + 10) % 2 == 0 ? laineA : laineB);
            }
        }
        // l'auvent qui retombe côté clients
        for (int s = -2; s <= 2; s++) {
            m.poser(x + lx * s + dx * 2, y + 4, z + lz * s + dz * 2, Etats.dalle("spruce_slab", "top"));
        }
        // le comptoir
        for (int s = -1; s <= 1; s++) {
            m.poser(x + lx * s, y + 1, z + lz * s, s == 0 ? "spruce_planks" : objets[r.nextInt(objets.length)]);
            m.poser(x + lx * s, y + 2, z + lz * s, s == 0 ? LANTERNE : null);
        }
        // derrière le comptoir : de la réserve
        m.poser(x - dx, y + 1, z - dz, objets[r.nextInt(objets.length)]);
        // devant : quelques objets posés par terre
        for (int s = -2; s <= 2; s += 2) {
            if (r.nextDouble() < 0.7) {
                siVide(x + lx * s + dx * 2, y + 1, z + lz * s + dz * 2, objets[r.nextInt(objets.length)]);
            }
        }
    }

    /**
     * Un rayonnage de {@code x1..x2 × z1..z2} (un bloc de profondeur conseillé : 2) de {@code etages} étages de
     * {@code h} blocs : poteaux, planchers de planches, et des objets sur chaque étage (avec des trous : des places
     * pour se glisser). Les étages se rejoignent par une échelle au bout.
     */
    void rayonnage(int x1, int z1, int x2, int z2, int y, int etages, int h, String poteau, String plancher,
                   double rempli, String... objets) {
        for (int e = 0; e < etages; e++) {
            int ys = y + e * h;
            if (e > 0) {
                b.sol(x1, z1, x2, z2, ys, plancher);
            }
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean coin = (x == x1 || x == x2) && (z == z1 || z == z2);
                    if (coin) {
                        b.p.colonne(x, z, ys + 1, ys + h, poteau);
                    } else if (r.nextDouble() < rempli) {
                        m.poser(x, ys + 1, z, objets[r.nextInt(objets.length)]);
                        if (h >= 3 && r.nextDouble() < 0.35) {
                            m.poser(x, ys + 2, z, objets[r.nextInt(objets.length)]);
                        }
                    }
                }
            }
        }
        // le dessus
        b.sol(x1, z1, x2, z2, y + etages * h, plancher);
    }

    // ════════════════════════════════════════════════════════════
    //  Nature
    // ════════════════════════════════════════════════════════════

    /** Un arbre rond (tronc et boule de feuilles). */
    void arbre(int x, int y, int z, int h, String tronc, String feuilles) {
        b.p.colonne(x, z, y + 1, y + h, Etats.axe(tronc, 'y'));
        double rr = 2.2 + r.nextDouble() * 0.8;
        b.p.boule(x, y + h, z, rr, rr * 0.8, rr, Etats.feuilles(feuilles), true);
        m.poser(x, y + h + 1, z, Etats.feuilles(feuilles));
    }

    /** Un sapin (cônes de feuilles). */
    void sapin(int x, int y, int z, int h) {
        b.p.colonne(x, z, y + 1, y + h, Etats.axe("spruce_log", 'y'));
        for (int i = 2; i <= h; i++) {
            double rr = Math.max(0.6, (h - i) * 0.45 + 0.6);
            if ((i & 1) == 0 || i == h) {
                b.p.disque(x, z, y + i, rr, Etats.feuilles("spruce_leaves"));
            }
        }
        m.poser(x, y + h, z, Etats.axe("spruce_log", 'y'));
        m.poser(x, y + h + 1, z, Etats.feuilles("spruce_leaves"));
    }

    // ════════════════════════════════════════════════════════════
    //  La salle d'attente des chercheurs
    // ════════════════════════════════════════════════════════════

    /**
     * La salle d'attente des chercheurs, fermée de partout (sous la carte) : bancs, lanternes, une pancarte. Ils y
     * attendent, aveuglés, que les cacheurs se cachent ; on ne peut pas en sortir à pied.
     */
    void salleAttente(int cx, int y, int cz, String mur, String sol) {
        b.boite(cx - 5, y, cz - 5, cx + 5, y + 5, cz + 5, mur);
        b.vider(cx - 4, y + 1, cz - 4, cx + 4, y + 4, cz + 4);
        b.damier(cx - 4, cz - 4, cx + 4, cz + 4, y, sol, "polished_deepslate");
        for (int i = -3; i <= 3; i++) {
            m.poser(cx + i, y + 1, cz - 4, Etats.escalier("dark_oak_stairs", "north", false));
            m.poser(cx + i, y + 1, cz + 4, Etats.escalier("dark_oak_stairs", "south", false));
        }
        b.suspension(cx, y + 5, cz, 1, "lantern");
        b.suspension(cx - 3, y + 5, cz - 2, 1, "lantern");
        b.suspension(cx + 3, y + 5, cz + 2, 1, "lantern");
        b.pancarte(cx, y + 3, cz - 4, "dark_oak", "south", "gold", "<bold>Chercheurs", "Patiente ici,",
                "les autres se", "cachent…");
        b.tableau(cx - 5, y + 3, cz, "east", "wanderer");
        b.tableau(cx + 5, y + 3, cz, "west", "kebab");
        salle = new PlanArene.Point(cx + 0.5, y + 1, cz + 0.5, 180f, 0f);
    }

    /** D'où partent les chercheurs (pieds en {@code y + 1}). */
    void sortie(int x, int y, int z, float yaw) {
        sorties.add(new PlanArene.Point(x + 0.5, y + 1, z + 0.5, yaw, 0f));
    }
}
