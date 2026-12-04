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
    final List<PlanCache.Zone> zones = new ArrayList<>();
    PlanArene.Point salle;

    Atelier(long graine) {
        this.r = new SplittableRandom(graine);
    }

    /** Un déguisement proposé sur cette carte (dans l'ordre du menu). */
    void deguisement(String id, String nom, String etat) {
        deguisements.put(id, new Deguisement(id, nom, etat));
    }

    /** Un coin de la carte, avec son nom (« le marché ») : les premiers posés l'emportent s'ils se chevauchent. */
    void zone(String nom, int x1, int z1, int x2, int z2) {
        zones.add(new PlanCache.Zone(nom, x1, z1, x2, z2));
    }

    /** Un coin de la carte entre deux hauteurs (une pièce d'un étage). */
    void zone(String nom, int x1, int z1, int x2, int z2, int y1, int y2) {
        zones.add(new PlanCache.Zone(nom, x1, z1, x2, z2, y1, y2));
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
    //  Façades : portes encadrées, volets, jardinières, boiseries
    // ════════════════════════════════════════════════════════════

    /** Le pas le long d'un mur droit de ({@code x1}, {@code z1}) à ({@code x2}, {@code z2}) : {dx, dz}. */
    private static int[] long_(int x1, int z1, int x2, int z2) {
        return x1 == x2 ? new int[]{0, 1} : new int[]{1, 0};
    }

    /**
     * Encadre une porte percée dans un mur droit ({@code x1..x2 × z1..z2}, de {@code y + 1} à {@code y + h}) : deux
     * montants et un linteau en {@code poteau} (une bûche), un auvent de dalles côté dehors ({@code ox}, {@code oz}) et
     * une lanterne sous l'auvent.
     */
    void cadrePorte(int x1, int z1, int x2, int z2, int y, int h, String bois, int ox, int oz) {
        int[] d = long_(x1, z1, x2, z2);
        int ax = Math.min(x1, x2) - d[0];
        int az = Math.min(z1, z2) - d[1];
        int bx = Math.max(x1, x2) + d[0];
        int bz = Math.max(z1, z2) + d[1];
        String poteau = "stripped_" + bois + "_log";
        for (int yy = y + 1; yy <= y + h; yy++) {
            m.poser(ax, yy, az, Etats.axe(poteau, 'y'));
            m.poser(bx, yy, bz, Etats.axe(poteau, 'y'));
        }
        char axe = d[0] != 0 ? 'x' : 'z';
        for (int i = 0; ; i++) {
            int x = ax + d[0] * i;
            int z = az + d[1] * i;
            m.poser(x, y + h + 1, z, Etats.axe(poteau, axe));
            if (!m.vide(x + ox, y + h + 1, z + oz) && i > 0) {
                // déjà quelque chose dehors (un autre auvent) : on n'écrase pas
            } else {
                m.poser(x + ox, y + h + 1, z + oz, Etats.dalle(bois + "_slab", "bottom"));
            }
            if (x == bx && z == bz) {
                break;
            }
        }
        if (m.vide(bx + ox, y + h, bz + oz)) {
            m.poser(bx + ox, y + h, bz + oz, Etats.lanterne("lantern", true));
        }
    }

    /**
     * Des volets (trappes ouvertes contre le mur) de chaque côté des fenêtres d'un mur droit, et une jardinière fleurie
     * sous chacune. {@code y} : la hauteur du bas des fenêtres ; ({@code ox}, {@code oz}) : vers dehors.
     */
    void volets(int x1, int z1, int x2, int z2, int y, int ox, int oz, String bois, boolean jardinieres) {
        int[] d = long_(x1, z1, x2, z2);
        String face = ox > 0 ? "east" : ox < 0 ? "west" : oz > 0 ? "south" : "north";
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        int x0 = Math.min(x1, x2);
        int z0 = Math.min(z1, z2);
        String[] fleurs = {"poppy", "cornflower", "oxeye_daisy", "allium", "dandelion", "azure_bluet"};
        for (int i = 0; i <= n; i++) {
            int x = x0 + d[0] * i;
            int z = z0 + d[1] * i;
            if (!vitre(m.id(x, y, z))) {
                continue;
            }
            for (int s = -1; s <= 1; s += 2) {
                int vx = x + d[0] * s;
                int vz = z + d[1] * s;
                if (vitre(m.id(vx, y, vz))) {
                    continue; // la fenêtre continue
                }
                for (int yy = y; yy <= y + 1; yy++) {
                    if (m.vide(vx + ox, yy, vz + oz) && !m.vide(vx, yy, vz)) {
                        m.poser(vx + ox, yy, vz + oz, Etats.trappe(bois + "_trapdoor", face, false, true));
                    }
                }
            }
            if (jardinieres && m.vide(x + ox, y - 1, z + oz) && m.vide(x + ox, y, z + oz)
                    && !m.vide(x + ox, y - 2, z + oz)) {
                m.poser(x + ox, y - 1, z + oz, "composter[level=7]");
                m.poser(x + ox, y, z + oz, fleurs[r.nextInt(fleurs.length)]);
            }
        }
    }

    private static boolean vitre(String id) {
        return id != null && (id.endsWith("_pane") || id.endsWith("glass"));
    }

    /**
     * Un soubassement : le bas des murs d'une pièce ({@code x1..x2 × z1..z2}, la rangée {@code y + 1}) refait en
     * {@code bas}, là où le mur est en {@code mur}.
     */
    void soubassement(int x1, int z1, int x2, int z2, int y, String mur, String bas) {
        String n = fr.leqg.minijeux.monde.maquette.Maquette.norme(mur);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean bord = x == x1 || x == x2 || z == z1 || z == z2;
                if (bord && n.equals(m.etat(x, y + 1, z))) {
                    m.poser(x, y + 1, z, bas);
                }
            }
        }
    }

    /** Des poutres sous le plafond {@code yPlafond} d'une pièce, tous les {@code pas} blocs, là où il n'y a rien. */
    void poutres(int x1, int z1, int x2, int z2, int yPlafond, String bois, boolean selonX, int pas) {
        for (int a = (selonX ? z1 : x1) + 1; a < (selonX ? z2 : x2); a += pas) {
            for (int l = (selonX ? x1 : z1) + 1; l < (selonX ? x2 : z2); l++) {
                int x = selonX ? l : a;
                int z = selonX ? a : l;
                if (m.vide(x, yPlafond - 1, z) && !m.vide(x, yPlafond, z)) {
                    m.poser(x, yPlafond - 1, z, Etats.axe("stripped_" + bois + "_log", selonX ? 'x' : 'z'));
                }
            }
        }
    }

    /**
     * Un toit brisé (à la Mansart, comme une grange) : deux pentes raides en bas, deux douces en haut ; même
     * convention que {@link #toit}.
     */
    void toitBrise(int x1, int z1, int x2, int z2, int y, String marche, String plein, String pignon, boolean selonX) {
        int a1 = selonX ? z1 : x1;
        int a2 = selonX ? z2 : x2;
        int l1 = selonX ? x1 : z1;
        int l2 = selonX ? x2 : z2;
        int demi = (a2 - a1 + 2) / 2;
        java.util.function.IntUnaryOperator h = i -> i <= 2 ? 2 * i : 4 + (i - 2);
        for (int i = 0; i <= demi; i++) {
            int bas = a1 - 1 + i;
            int haut = a2 + 1 - i;
            if (bas > haut) {
                break;
            }
            int top = y + h.applyAsInt(i);
            int dessous = i == 0 ? top : y + h.applyAsInt(i - 1);
            for (int l = l1 - 1; l <= l2 + 1; l++) {
                if (bas == haut) {
                    for (int yy = dessous; yy < top; yy++) {
                        poserT(selonX, l, yy, bas, plein);
                    }
                    String dalle = dalleDe(plein);
                    poserT(selonX, l, top, bas, dalle == null ? plein : Etats.dalle(dalle, "bottom"));
                    continue;
                }
                for (int yy = dessous; yy < top; yy++) {
                    poserT(selonX, l, yy, bas, plein);
                    poserT(selonX, l, yy, haut, plein);
                }
                poserT(selonX, l, top, bas, Etats.escalier(marche, selonX ? "south" : "east", false));
                poserT(selonX, l, top, haut, Etats.escalier(marche, selonX ? "north" : "west", false));
            }
        }
        // les pignons, jusque sous les tuiles
        for (int a = a1; a <= a2; a++) {
            int i = Math.min(a - (a1 - 1), (a2 + 1) - a);
            int top = y + h.applyAsInt(i);
            for (int yy = y; yy < top; yy++) {
                poserT(selonX, l1, yy, a, pignon);
                poserT(selonX, l2, yy, a, pignon);
            }
        }
    }

    /** Un toit pointu (pyramide de marches) au-dessus d'un carré {@code x1..x2 × z1..z2}, posé sur {@code y}. */
    void toitPointu(int x1, int z1, int x2, int z2, int y, String marche, String plein) {
        for (int i = 0; ; i++) {
            int a = x1 - 1 + i;
            int b2 = x2 + 1 - i;
            int c = z1 - 1 + i;
            int d = z2 + 1 - i;
            if (a > b2 || c > d) {
                break;
            }
            int yy = y + i;
            if (a == b2 || c == d) {
                for (int x = a; x <= b2; x++) {
                    for (int z = c; z <= d; z++) {
                        m.poser(x, yy, z, plein);
                        m.poser(x, yy + 1, z, Etats.dalle(dalleDe(plein) == null ? "spruce_slab" : dalleDe(plein),
                                "bottom"));
                    }
                }
                break;
            }
            for (int x = a; x <= b2; x++) {
                m.poser(x, yy, c, Etats.escalier(marche, "south", false));
                m.poser(x, yy, d, Etats.escalier(marche, "north", false));
            }
            for (int z = c + 1; z < d; z++) {
                m.poser(a, yy, z, Etats.escalier(marche, "east", false));
                m.poser(b2, yy, z, Etats.escalier(marche, "west", false));
            }
            if (i > 0) {
                b.p.cadre(a, c, b2, d, yy - 1, plein);
            }
        }
    }

    /**
     * Une tourelle ronde fermée (décor) de rayon {@code r}, murs de {@code y + 1} à {@code y + h}, coiffée d'un cône de
     * marches et d'une flèche.
     */
    void tourelle(int cx, int cz, int y, int h, double r, String mur, String marche, String plein) {
        int ri = (int) Math.ceil(r);
        for (int yy = y + 1; yy <= y + h; yy++) {
            for (int x = -ri; x <= ri; x++) {
                for (int z = -ri; z <= ri; z++) {
                    double dd = Math.sqrt(x * x + z * z);
                    if (dd <= r + 0.01) {
                        m.poser(cx + x, yy, cz + z, dd > r - 1.0 ? mur : null);
                    }
                }
            }
        }
        // une couronne qui déborde
        for (int x = -ri - 1; x <= ri + 1; x++) {
            for (int z = -ri - 1; z <= ri + 1; z++) {
                double dd = Math.sqrt(x * x + z * z);
                if (dd <= r + 1.01 && dd > r - 0.3) {
                    m.poser(cx + x, y + h + 1, cz + z, plein);
                }
            }
        }
        // le cône
        double rr = r + 0.6;
        int yy = y + h + 2;
        while (rr > 0.6) {
            int k = (int) Math.ceil(rr);
            for (int x = -k; x <= k; x++) {
                for (int z = -k; z <= k; z++) {
                    double dd = Math.sqrt(x * x + z * z);
                    if (dd > rr + 0.01) {
                        continue;
                    }
                    boolean bord = dd > rr - 1.0;
                    String f = Math.abs(x) >= Math.abs(z) ? (x > 0 ? "west" : "east") : (z > 0 ? "north" : "south");
                    m.poser(cx + x, yy, cz + z, bord ? Etats.escalier(marche, f, false) : plein);
                }
            }
            rr -= 0.75;
            yy++;
        }
        m.poser(cx, yy, cz, plein);
        m.poser(cx, yy + 1, cz, "lightning_rod[facing=up,powered=false,waterlogged=false]");
    }

    /**
     * Une enseigne suspendue à une potence : une barrière qui sort du mur ({@code x}, {@code y}, {@code z} : le bloc du
     * mur) vers {@code face}, et une pancarte suspendue dessous, lisible depuis la rue. La première ligne est en gras.
     */
    void enseigne(int x, int y, int z, String face, String bois, String couleur, String... lignes) {
        int dx = Etats.dx(face);
        int dz = Etats.dz(face);
        m.poser(x + dx, y, z + dz, bois + "_fence");
        m.poser(x + 2 * dx, y, z + 2 * dz, bois + "_fence");
        m.poser(x + dx, y - 1, z + dz, Etats.lanterne("lantern", true));
        int rot = switch (face) {
            case "north" -> 8;
            case "west" -> 4;
            case "east" -> 12;
            default -> 0;
        };
        // la pancarte pend en travers de la rue : on la lit en longeant la façade
        int travers = (rot + 4) % 16;
        m.poser(x + 2 * dx, y - 1, z + 2 * dz, bois + "_hanging_sign[attached=false,rotation=" + travers
                + ",waterlogged=false]");
        List<String> l = new ArrayList<>();
        for (int i = 0; i < lignes.length; i++) {
            l.add(i == 0 ? fr.leqg.minijeux.jeux.meurtre.Ornement.GRAS + lignes[i] : lignes[i]);
        }
        b.ornements.add(new fr.leqg.minijeux.jeux.meurtre.Ornement.Pancarte(x + 2 * dx, y - 1, z + 2 * dz, l,
                couleur, true));
    }

    /** Du lierre (vigne vierge) collé à un mur droit, côté dehors ({@code ox}, {@code oz}), en taches, de y1 à y2. */
    void lierre(int x1, int z1, int x2, int z2, int y1, int y2, int ox, int oz, double chance) {
        int[] d = long_(x1, z1, x2, z2);
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        String cote = ox > 0 ? "west" : ox < 0 ? "east" : oz > 0 ? "north" : "south";
        String etat = "vine[east=" + cote.equals("east") + ",north=" + cote.equals("north") + ",south="
                + cote.equals("south") + ",up=false,west=" + cote.equals("west") + "]";
        for (int i = 0; i <= n; i++) {
            if (r.nextDouble() >= chance) {
                continue;
            }
            int x = Math.min(x1, x2) + d[0] * i;
            int z = Math.min(z1, z2) + d[1] * i;
            int bas = y1 + r.nextInt(Math.max(1, (y2 - y1) / 2));
            for (int yy = bas; yy <= y2; yy++) {
                if (!m.vide(x, yy, z) && !vitre(m.id(x, yy, z)) && m.vide(x + ox, yy, z + oz)) {
                    m.poser(x + ox, yy, z + oz, etat);
                }
            }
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
        b.tableau(cx - 4, y + 3, cz, "east", "wanderer");
        b.tableau(cx + 4, y + 3, cz, "west", "kebab");
        salle = new PlanArene.Point(cx + 0.5, y + 1, cz + 0.5, 180f, 0f);
    }

    /**
     * La même, à l'image de la carte : {@code "cave"} (tonneaux, toiles d'araignée, bougies), {@code "bureau"} (bureaux,
     * chaises, horloge, plans), {@code "grange"} (foin, outils, lanterne). Le milieu (où l'on arrive) reste libre.
     */
    void salleAttente(int cx, int y, int cz, String mur, String sol, String theme) {
        salleAttente(cx, y, cz, mur, sol);
        switch (theme) {
            case "cave" -> {
                for (int[] c : new int[][]{{-4, -3}, {4, -3}, {-4, 3}, {4, 3}}) {
                    m.poser(cx + c[0], y + 4, cz + c[1], "cobweb");
                }
                for (int z = -2; z <= 2; z++) {
                    m.poser(cx - 4, y + 1, cz + z, "barrel[facing=east,open=false]");
                    m.poser(cx + 4, y + 1, cz + z, "barrel[facing=west,open=false]");
                }
                m.poser(cx - 4, y + 2, cz - 1, "barrel[facing=east,open=false]");
                m.poser(cx - 4, y + 2, cz + 1, "barrel[facing=east,open=false]");
                m.poser(cx + 4, y + 2, cz - 1, "barrel[facing=west,open=false]");
                b.bougies(cx - 4, y + 3, cz - 1, "white", 3);
                b.bougies(cx + 4, y + 3, cz - 1, "black", 2);
            }
            case "bureau" -> {
                b.longueTable(cx - 4, cz - 2, cx - 4, cz + 2, y, "smooth_stone_slab");
                b.longueTable(cx + 4, cz - 2, cx + 4, cz + 2, y, "smooth_stone_slab");
                b.chaise(cx - 3, y, cz - 1, "spruce", "west");
                b.chaise(cx + 3, y, cz + 1, "spruce", "east");
                b.cadre(cx, y + 3, cz + 4, "north", "clock");
                b.cadre(cx - 4, y + 3, cz - 2, "east", "map");
                b.cadre(cx + 4, y + 3, cz + 2, "west", "map");
                m.poser(cx - 4, y + 2, cz + 2, "lantern[hanging=false,waterlogged=false]");
            }
            case "grange" -> {
                for (int z = -2; z <= 2; z++) {
                    m.poser(cx - 4, y + 1, cz + z, "hay_block[axis=z]");
                    m.poser(cx + 4, y + 1, cz + z, z == 0 ? "crafting_table" : "hay_block[axis=z]");
                }
                m.poser(cx - 4, y + 2, cz, "hay_block[axis=x]");
                m.poser(cx + 4, y + 2, cz - 1, "composter[level=4]");
            }
            default -> {
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Pas de cachette dans le noir
    // ════════════════════════════════════════════════════════════

    /**
     * Accroche des lanternes au plafond partout où l'on marche à l'abri dans une lumière sous {@code seuil} (un faux
     * bloc dans le noir serait introuvable : injuste pour les chercheurs). Les lanternes pendent au moins un bloc
     * au-dessus des têtes. Rend le nombre de lanternes ajoutées.
     *
     * @param boite {minX, minY, minZ, maxX, maxY, maxZ} : où regarder
     * @param ciel  la lumière du jour compte (cartes de jour)
     */
    int eclairerLeNoir(int[] boite, boolean ciel, int seuil, String lanterne) {
        Eclairage e = new Eclairage(m, boite, ciel);
        int force = Eclairage.source(lanterne);
        List<int[]> noirs = new ArrayList<>();
        for (int x = boite[0]; x <= boite[3]; x++) {
            for (int z = boite[2]; z <= boite[5]; z++) {
                for (int y = boite[1]; y <= boite[4]; y++) {
                    if (e.place(x, y, z) && e.couvert(x, y, z) && e.vue(x, y, z) < seuil) {
                        noirs.add(new int[]{x, y, z});
                    }
                }
            }
        }
        noirs.sort(java.util.Comparator.<int[]>comparingInt(p -> e.vue(p[0], p[1], p[2])).thenComparingInt(p -> p[1])
                .thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        int n = 0;
        for (int[] p : noirs) {
            if (e.vue(p[0], p[1], p[2]) >= seuil) {
                continue;
            }
            int[] ou = accroche(e, p[0], p[1], p[2]);
            if (ou == null) {
                continue;
            }
            int chaines = Math.max(0, ou[1] - 1 - (ou[3] + 3));
            b.suspension(ou[0], ou[1], ou[2], chaines, lanterne);
            e.ajouter(ou[0], ou[1] - chaines - 1, ou[2], force);
            n++;
        }
        return n;
    }

    /**
     * Où accrocher une lanterne pour éclairer la place ({@code x}, {@code y}, {@code z}) : elle-même, ou une place
     * voisine (2 blocs) au plafond assez haut. Rend {x, yPlafond, z, yPieds} ou null.
     */
    private int @org.jetbrains.annotations.Nullable [] accroche(Eclairage e, int x, int y, int z) {
        for (int r2 = 0; r2 <= 2; r2++) {
            for (int ax = -r2; ax <= r2; ax++) {
                for (int az = -r2; az <= r2; az++) {
                    if (Math.max(Math.abs(ax), Math.abs(az)) != r2) {
                        continue;
                    }
                    for (int ay = -1; ay <= 1; ay++) {
                        int px = x + ax;
                        int py = y + ay;
                        int pz = z + az;
                        if (!e.place(px, py, pz)) {
                            continue;
                        }
                        int c = py + 2;
                        while (c <= py + 12 && m.vide(px, c, pz)) {
                            c++;
                        }
                        String plafond = String.valueOf(m.id(px, c, pz));
                        if (c >= py + 3 && c <= py + 12 && !m.vide(px, c, pz) && !plafond.endsWith("lantern")
                                && !plafond.endsWith("chain") && !plafond.endsWith("_sign") && !plafond.endsWith("vine")) {
                            return new int[]{px, c, pz, py};
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Une case où l'on passe sans se cogner (air, herbe, fleurs, tapis). */
    boolean degagee(int x, int y, int z) {
        String id = m.id(x, y, z);
        if (id == null) {
            return true;
        }
        String n = id.substring(id.indexOf(':') + 1);
        return n.equals("short_grass") || n.equals("fern") || n.endsWith("_carpet") || n.endsWith("_tulip")
                || n.equals("dandelion") || n.equals("poppy") || n.equals("allium") || n.equals("cornflower")
                || n.equals("azure_bluet") || n.equals("oxeye_daisy") || n.equals("lily_of_the_valley")
                || n.equals("blue_orchid") || n.equals("dead_bush") || n.equals("pink_petals");
    }

    /** Un départ bien dégagé : les huit cases autour, aux pieds et à la tête, sont libres (personne n'a le nez dans un étal). */
    boolean departDegage(int x, int yPieds, int z) {
        for (int ax = -1; ax <= 1; ax++) {
            for (int az = -1; az <= 1; az++) {
                if (!degagee(x + ax, yPieds, z + az) || !degagee(x + ax, yPieds + 1, z + az)) {
                    return false;
                }
            }
        }
        return !m.vide(x, yPieds - 1, z);
    }

    /**
     * Pousse chaque départ collé à un meuble vers la place bien dégagée la plus proche (4 blocs au plus, jamais sur un
     * autre départ). À appeler avant {@code orienter}.
     */
    void degagerDeparts() {
        List<PlanArene.Point> out = new ArrayList<>();
        java.util.Set<Long> pris = new java.util.HashSet<>();
        for (PlanArene.Point d : b.departs) {
            int x = (int) Math.floor(d.x());
            int y = (int) Math.floor(d.y());
            int z = (int) Math.floor(d.z());
            int[] mieux = null;
            for (int r2 = 0; r2 <= 4 && mieux == null; r2++) {
                for (int ax = -r2; ax <= r2 && mieux == null; ax++) {
                    for (int az = -r2; az <= r2 && mieux == null; az++) {
                        if (Math.max(Math.abs(ax), Math.abs(az)) == r2 && departDegage(x + ax, y, z + az)
                                && !pris.contains(((long) (x + ax) << 32) ^ ((z + az) & 0xffffffffL))) {
                            mieux = new int[]{x + ax, z + az};
                        }
                    }
                }
            }
            if (mieux == null) {
                mieux = new int[]{x, z};
            }
            pris.add(((long) mieux[0] << 32) ^ (mieux[1] & 0xffffffffL));
            out.add(new PlanArene.Point(mieux[0] + 0.5, d.y(), mieux[1] + 0.5, d.yaw(), d.pitch()));
        }
        b.departs.clear();
        b.departs.addAll(out);
    }

    /** D'où partent les chercheurs (pieds en {@code y + 1}). */
    void sortie(int x, int y, int z, float yaw) {
        sorties.add(new PlanArene.Point(x + 0.5, y + 1, z + 0.5, yaw, 0f));
    }
}
