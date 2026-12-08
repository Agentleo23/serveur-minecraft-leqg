package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Le traceur d'un parcours de Death Run (logique pure, testée) : on enchaîne des morceaux (plat, marches, sauts,
 * pierres, corniche, pont, pièges) le long de l'axe x, puis {@link #terminer} dessine la structure commune : le couloir
 * (z de -3 à 3), le mur de gauche, la fosse sous les pièges et les sauts, la cabine du piégeur qui longe le parcours
 * à droite (plus haut, derrière une vitre) avec un pupitre et un bouton face à chaque piège, les voyants, les salles de
 * départ et d'arrivée, et un plafond invisible très haut (jamais à portée de saut). Les cartes ({@code Dessin…})
 * ajoutent leur décor autour.
 *
 * <p>Coupe d'une colonne (s : le bloc du sol, h : s, ou s + 1 sur une marche) : couloir de h+1 à h+5 ; mur de gauche
 * en z = -4 jusqu'à h+6 ; sous la cabine, en z = 4, une plinthe jusqu'à h+2 puis la vitre de h+3 à h+7 (le piégeur,
 * contre la vitre, voit le couloir sous lui) ; la cabine en z de 5 à 7, plancher en h+4 (le pupitre de chaque piège y
 * est encastré, son bouton posé dessus), toit en h+8 ; le plafond invisible en h+9 au-dessus du couloir.
 */
public final class Parcours {

    /** Le sol au départ. */
    public static final int BASE = 80;
    /** Le couloir va de z = -3 à z = 3. */
    public static final int LARGE = 3;
    public static final int MUR_G = -4;
    public static final int MUR_D = 4;
    public static final int CAB_Z1 = 5;
    public static final int CAB_Z2 = 7;
    public static final int CAB_MUR = 8;
    /** La salle de départ : de x = -18 à -1 ; la herse en x = 0. */
    public static final int HALL_X1 = -18;
    /** La cabine commence au-dessus de la salle de départ. */
    public static final int CAB_X1 = -10;
    /** Le plafond invisible, au-dessus du dessus de chaque colonne (huit blocs au-dessus des pieds). */
    public static final int PLAFOND = 9;
    /** Profondeur de la fosse sous le sol. */
    public static final int FOSSE = 7;
    /** La salle d'arrivée : longueur (x), et la grille de la cabine à {@code xArrivee + GRILLE}. */
    public static final int HALL_ARRIVEE = 18;
    public static final int GRILLE = 7;

    /** Ce qu'il y a dans une case du couloir. */
    public enum Cel {
        /** Le sol, plein dessous. */
        SOL,
        /** Rien : la fosse. */
        VIDE,
        /** Un sol de piège : il peut disparaître, la fosse est dessous. */
        PIEGE
    }

    /** Un morceau du parcours (pour le décor des cartes). */
    public record Morceau(String sorte, int x1, int x2, int sol) {
    }

    private final Maquette m = new Maquette();
    private final Pinceau p = new Pinceau(m);
    private final Bruit bruit;
    private final Theme t;
    private final Map<Integer, Integer> sols = new HashMap<>();
    private final Map<Integer, String> marches = new HashMap<>();
    private final Map<Long, Cel> cels = new HashMap<>();
    private final Map<Long, String> solsEtats = new HashMap<>();
    private final List<Piege> pieges = new ArrayList<>();
    private final List<Morceau> morceaux = new ArrayList<>();
    private final List<Bloc> zonesSansTorche = new ArrayList<>();
    private int x;
    private int s = BASE;
    private int xArrivee = Integer.MIN_VALUE;
    private int sArrivee;

    public Parcours(Theme theme, long graine) {
        this.t = theme;
        this.bruit = new Bruit(graine);
    }

    public Maquette maquette() {
        return m;
    }

    public Pinceau pinceau() {
        return p;
    }

    public Bruit bruit() {
        return bruit;
    }

    public Theme theme() {
        return t;
    }

    public List<Morceau> morceaux() {
        return List.copyOf(morceaux);
    }

    public List<Piege> pieges() {
        return List.copyOf(pieges);
    }

    /** La colonne où le prochain morceau commence. */
    public int x() {
        return x;
    }

    /** Le sol actuel. */
    public int s() {
        return s;
    }

    public int xArrivee() {
        return xArrivee;
    }

    public int sArrivee() {
        return sArrivee;
    }

    static long cle(int x, int z) {
        return ((long) x << 8) ^ (z & 0xff);
    }

    /** Le sol à cette colonne (hors du parcours : celui du bout le plus proche). */
    public int sol(int cx) {
        Integer v = sols.get(cx);
        if (v != null) {
            return v;
        }
        return cx < 0 ? BASE : (xArrivee != Integer.MIN_VALUE && cx >= xArrivee ? sArrivee : s);
    }

    /** Le dessus de la colonne : le sol, ou le sol + 1 sur une marche. */
    public int haut(int cx) {
        return sol(cx) + (marches.containsKey(cx) ? 1 : 0);
    }

    public boolean marche(int cx) {
        return marches.containsKey(cx);
    }

    public Cel cel(int cx, int z) {
        Cel c = cels.get(cle(cx, z));
        return c == null ? Cel.SOL : c;
    }

    // ════════════════════════════════════════════════════════════
    //  Les morceaux
    // ════════════════════════════════════════════════════════════

    private void colonne(int cx, int sol, Cel tout) {
        sols.put(cx, sol);
        for (int z = -LARGE; z <= LARGE; z++) {
            cels.put(cle(cx, z), tout);
        }
    }

    private void cel(int cx, int z, Cel c) {
        cels.put(cle(cx, z), c);
    }

    /** Le départ : la herse est en x = 0, le couloir commence là. */
    public Parcours depart() {
        x = 0;
        s = BASE;
        morceaux.add(new Morceau("depart", HALL_X1, -1, BASE));
        return plat(4);
    }

    public Parcours plat(int n) {
        int a = x;
        for (int i = 0; i < n; i++) {
            colonne(x++, s, Cel.SOL);
        }
        morceaux.add(new Morceau("plat", a, x - 1, s));
        return this;
    }

    /** Des marches qui montent (une marche, puis deux colonnes de palier, par marche). */
    public Parcours monter(int n) {
        int a = x;
        for (int i = 0; i < n; i++) {
            colonne(x, s, Cel.SOL);
            marches.put(x, "east");
            x++;
            s++;
            for (int k = 0; k < 2; k++) {
                colonne(x++, s, Cel.SOL);
            }
        }
        morceaux.add(new Morceau("monter", a, x - 1, s));
        return this;
    }

    public Parcours descendre(int n) {
        int a = x;
        for (int i = 0; i < n; i++) {
            s--;
            colonne(x, s, Cel.SOL);
            marches.put(x, "west");
            x++;
            for (int k = 0; k < 2; k++) {
                colonne(x++, s, Cel.SOL);
            }
        }
        morceaux.add(new Morceau("descendre", a, x - 1, s));
        return this;
    }

    /** Des sauts au-dessus de la fosse : un trou d'un bloc, puis de deux, en alternance, avec un palier de trois. */
    public Parcours sauts(int k) {
        int a = x;
        for (int i = 0; i < k; i++) {
            int w = i % 2 == 0 ? 1 : 2;
            for (int j = 0; j < w; j++) {
                colonne(x++, s, Cel.VIDE);
            }
            for (int j = 0; j < 3; j++) {
                colonne(x++, s, Cel.SOL);
            }
        }
        morceaux.add(new Morceau("sauts", a, x - 1, s));
        return this;
    }

    /** Des pierres au-dessus de la fosse (deux colonnes, puis un trou), qui vont de gauche à droite. */
    public Parcours pierres(int n) {
        int a = x;
        int[][] places = {{-3, -1}, {-1, 1}, {1, 3}, {-1, 1}};
        for (int i = 0; i < n; i++) {
            int[] zz = places[i % places.length];
            for (int j = 0; j < 2; j++) {
                colonne(x, s, Cel.VIDE);
                for (int z = zz[0]; z <= zz[1]; z++) {
                    cel(x, z, Cel.SOL);
                }
                x++;
            }
            if (i < n - 1) {
                colonne(x++, s, Cel.VIDE);
            }
        }
        morceaux.add(new Morceau("pierres", a, x - 1, s));
        return plat(2);
    }

    /** Une corniche de deux blocs le long du mur de gauche, au-dessus de la fosse. */
    public Parcours corniche(int n) {
        int a = x;
        for (int i = 0; i < n; i++) {
            colonne(x, s, Cel.VIDE);
            cel(x, -3, Cel.SOL);
            cel(x, -2, Cel.SOL);
            x++;
        }
        morceaux.add(new Morceau("corniche", a, x - 1, s));
        return plat(2);
    }

    /** Un pont de trois blocs au milieu, au-dessus de la fosse. */
    public Parcours pont(int n) {
        int a = x;
        for (int i = 0; i < n; i++) {
            colonne(x, s, Cel.VIDE);
            for (int z = -1; z <= 1; z++) {
                cel(x, z, Cel.SOL);
            }
            x++;
        }
        morceaux.add(new Morceau("pont", a, x - 1, s));
        return plat(2);
    }

    /** Un chemin en zigzag (trois blocs de large) au-dessus de la fosse : à gauche, au milieu, à droite… */
    public Parcours zigzag(int tours) {
        int a = x;
        int[][] places = {{-3, -1}, {-1, 1}, {1, 3}, {-1, 1}};
        for (int i = 0; i < tours * 2; i++) {
            int[] zz = places[i % places.length];
            int len = zz[0] == -1 ? 1 : 4;
            for (int j = 0; j < len; j++) {
                colonne(x, s, Cel.VIDE);
                for (int z = zz[0]; z <= zz[1]; z++) {
                    cel(x, z, Cel.SOL);
                }
                x++;
            }
        }
        morceaux.add(new Morceau("zigzag", a, x - 1, s));
        return plat(2);
    }

    /** Un piège : trois blocs d'attente, sa zone, deux blocs de sortie. */
    public Parcours piege(TypePiege type, String nom) {
        return piege(type, nom, false);
    }

    /**
     * Le premier piège : plus doux (une trappe laisse une bande sûre le long du mur de gauche), pour que les coureurs
     * partis ensemble ne meurent pas tous d'un coup.
     */
    public Parcours piegeFacile(TypePiege type, String nom) {
        return piege(type, nom, true);
    }

    private Parcours piege(TypePiege type, String nom, boolean facile) {
        plat(3);
        int x1 = x;
        int len = type.longueur();
        int x2 = x1 + len - 1;
        for (int cx = x1; cx <= x2; cx++) {
            colonne(cx, s, Cel.SOL);
        }
        List<Bloc> blocs = new ArrayList<>();
        List<Bloc> sources = new ArrayList<>();
        int sol = s;
        int h = sol;
        switch (type.mecanisme()) {
            case OUVERTURE -> {
                for (int cx = x1; cx <= x2; cx++) {
                    for (int z = -LARGE; z <= LARGE; z++) {
                        if (facile && z == -LARGE) {
                            continue; // la bande sûre, le long du mur
                        }
                        cel(cx, z, Cel.PIEGE);
                        String etatSol;
                        String apres;
                        if (type == TypePiege.TRAPPES) {
                            etatSol = Etats.trappe(t.trappe(), z < 0 ? "south" : "north", true, false);
                            // les trappes s'ouvrent vers le bas, charnière au bord de chaque moitié du couloir
                            apres = Etats.trappe(t.trappe(), z < 0 ? "south" : "north", true, true);
                        } else if (type == TypePiege.DALLES) {
                            boolean felee = (((cx - x1) / 2) + ((z + LARGE + 1) / 2)) % 2 == 0;
                            etatSol = felee ? t.dalleFelee() : t.dalle();
                            apres = felee ? "minecraft:air" : null;
                        } else {
                            etatSol = t.fragile();
                            apres = "minecraft:air";
                        }
                        solsEtats.put(cle(cx, z), etatSol);
                        if (apres != null) {
                            blocs.add(new Bloc(cx, sol, z, apres));
                        }
                    }
                }
            }
            case PROJECTILES -> {
                videCote(x1, x2);
                for (int cx = x1; cx <= x2; cx++) {
                    sources.add(new Bloc(cx, h + 1 + (cx - x1) % 2, MUR_G, "minecraft:dispenser[facing=south,triggered=false]"));
                }
            }
            case POUSSEE -> {
                for (int cx = x1; cx <= x2; cx++) {
                    for (int z = 1; z <= LARGE; z++) {
                        cel(cx, z, Cel.VIDE);
                    }
                    if (type == TypePiege.PISTONS) {
                        for (int dy = 1; dy <= 2; dy++) {
                            sources.add(new Bloc(cx, h + dy, MUR_G, "minecraft:piston[extended=false,facing=south]"));
                            blocs.add(new Bloc(cx, h + dy, MUR_G + 1, "minecraft:piston_head[facing=south,short=false,type=normal]"));
                        }
                    } else {
                        sources.add(new Bloc(cx, h + 1, MUR_G, type == TypePiege.VAPEUR
                                ? "minecraft:waxed_exposed_copper_grate[waterlogged=false]" : "minecraft:blue_ice"));
                    }
                }
            }
            case REMPLISSAGE -> {
                for (int cx = x1; cx <= x2; cx++) {
                    if (type == TypePiege.FEU && Math.floorMod(cx - x1, 2) == 0) {
                        // les braseros éteints sur le mur de gauche : on les voit avant qu'ils s'allument
                        sources.add(new Bloc(cx, h + 6, MUR_G, Etats.feuDeCamp(false, "south")));
                    }
                    for (int z = -LARGE; z <= LARGE; z++) {
                        if (type == TypePiege.FEU && !t.foyer().isEmpty()) {
                            solsEtats.put(cle(cx, z), Math.abs(z) == LARGE ? t.bord() : t.foyer());
                        }
                        switch (type) {
                            case FEU -> blocs.add(new Bloc(cx, h + 1, z, "minecraft:fire[age=0,east=false,north=false,south=false,up=false,west=false]"));
                            case CONGERE -> blocs.add(new Bloc(cx, h + 1, z, "minecraft:powder_snow"));
                            default -> {
                                if (Math.floorMod(cx * 7 + z * 3, 5) != 0) {
                                    blocs.add(new Bloc(cx, h + 1, z, "minecraft:cobweb"));
                                }
                                if (Math.floorMod(cx * 3 + z * 5, 3) == 0) {
                                    blocs.add(new Bloc(cx, h + 2, z, "minecraft:cobweb"));
                                }
                            }
                        }
                    }
                }
            }
            case GLISSADE -> {
                videCote(x1, x2);
                for (int cx = x1; cx <= x2; cx++) {
                    for (int z = -LARGE; z <= 1; z++) {
                        if (facile && z == -LARGE) {
                            continue; // la bande sûre, le long du mur
                        }
                        blocs.add(new Bloc(cx, sol, z, "minecraft:blue_ice"));
                        if (!t.glissant().isEmpty()) {
                            blocs.add(new Bloc(cx, sol + 1, z, t.glissant()));
                        }
                    }
                    sources.add(new Bloc(cx, h + 1, MUR_G, "minecraft:blue_ice"));
                }
            }
            case CHUTE -> {
                // rien dans le couloir : le plafond est dessiné avec la structure
            }
            case ECRASEMENT -> {
                if (type == TypePiege.PRESSE) {
                    for (int cx = x1; cx <= x2; cx++) {
                        for (int z = -LARGE; z <= LARGE; z++) {
                            for (int y = h + 5; y >= h + 1; y--) {
                                blocs.add(new Bloc(cx, y, z, t.presse()));
                            }
                        }
                    }
                } else {
                    for (int cx = x1; cx <= x2; cx++) {
                        for (int z = -LARGE; z <= LARGE; z++) {
                            for (int y = h + 1; y <= h + 4; y++) {
                                blocs.add(new Bloc(cx, y, z, t.murMobile()));
                            }
                        }
                    }
                }
            }
            case PENDULE -> {
                for (int cx = x1; cx <= x2; cx++) {
                    for (int z = -LARGE; z <= LARGE; z++) {
                        if (Math.abs(z) >= 2) {
                            cel(cx, z, Cel.VIDE);
                        }
                    }
                }
                sources.add(new Bloc(x1 + 2, h + PLAFOND + 2, 0, t.machine()));
                sources.add(new Bloc(x2 - 2, h + PLAFOND + 2, 0, t.machine()));
            }
        }
        x = x2 + 1;
        int bx = (x1 + x2) / 2;
        // le bouton posé sur le pupitre encastré dans le plancher, contre la vitre : rien ne cache la vue
        Bloc bouton = new Bloc(bx, h + 5, CAB_Z1, t.bouton() + "[face=floor,facing=south,powered=false]");
        List<Bloc> voyants = List.of(new Bloc(bx, h + 4, CAB_Z1, ""), new Bloc(x1 - 1, h + 4, MUR_G, ""),
                new Bloc(x1 - 1, h + 2, MUR_D, ""));
        pieges.add(new Piege(pieges.size() + 1, type, nom, x1, x2, -LARGE, LARGE, sol, bouton, voyants, blocs, sources));
        morceaux.add(new Morceau("piege:" + type.name(), x1, x2, sol));
        for (int cx = x1 - 1; cx <= x2 + 1; cx++) {
            zonesSansTorche.add(new Bloc(cx, 0, 0, ""));
        }
        return plat(2);
    }

    /** Le côté droit de la zone (z = 2 et 3) est la fosse : on ne passe qu'à gauche. */
    private void videCote(int x1, int x2) {
        for (int cx = x1; cx <= x2; cx++) {
            for (int z = 2; z <= LARGE; z++) {
                cel(cx, z, Cel.VIDE);
            }
        }
    }

    /** L'arrivée : trois blocs de plat, puis la ligne et la salle d'arrivée. */
    public Parcours arrivee() {
        plat(3);
        xArrivee = x;
        sArrivee = s;
        morceaux.add(new Morceau("arrivee", xArrivee, xArrivee + HALL_ARRIVEE - 1, s));
        return this;
    }

    // ════════════════════════════════════════════════════════════
    //  La structure
    // ════════════════════════════════════════════════════════════

    private String solDe(int cx, int z) {
        String e = solsEtats.get(cle(cx, z));
        if (e != null) {
            return e;
        }
        if (Math.abs(z) == LARGE) {
            return t.bord();
        }
        List<String> l = t.sols();
        return l.get((int) Math.floor(bruit.hasard(cx, z) * l.size()) % l.size());
    }

    private boolean sansTorche(int cx) {
        for (Bloc b : zonesSansTorche) {
            if (b.x() == cx) {
                return true;
            }
        }
        return false;
    }

    /** Une colonne du couloir et de la cabine. */
    private void structure(int cx) {
        int sol = sol(cx);
        int h = haut(cx);
        // fondations, sous tout (couloir, murs, cabine)
        p.boite(cx, sol - FOSSE - 3, MUR_G, cx, sol - 1, CAB_MUR, t.paroi());
        for (int z = -LARGE; z <= LARGE; z++) {
            Cel c = cel(cx, z);
            if (c != Cel.SOL) {
                for (int y = sol - FOSSE + 1; y <= sol - 1; y++) {
                    m.poser(cx, y, z, null);
                }
                m.poser(cx, sol - FOSSE, z, t.fond());
            }
            if (c != Cel.VIDE) {
                m.poser(cx, sol, z, solDe(cx, z));
            }
            String marche = marches.get(cx);
            if (marche != null && c != Cel.VIDE) {
                m.poser(cx, h, z, Etats.escalier(t.escalier(), marche, false));
            }
            m.poser(cx, h + PLAFOND, z, "minecraft:barrier");
        }
        // le mur de gauche
        boolean pilier = Math.floorMod(cx, 6) == 0;
        m.poser(cx, h + 1, MUR_G, pilier ? t.pilier() : t.murBas());
        for (int y = h + 2; y <= h + 5; y++) {
            m.poser(cx, y, MUR_G, pilier ? t.pilier() : t.mur());
        }
        m.poser(cx, sol, MUR_G, t.murBas());
        m.poser(cx, h + 6, MUR_G, t.murHaut());
        if (Math.floorMod(cx, 6) == 3 && !sansTorche(cx)) {
            m.poser(cx, h + 4, MUR_G + 1, t.torche());
        }
        murCabine(cx, sol, h);
        cabine(cx, sol, h);
    }

    /**
     * Le mur entre le couloir et la cabine : une plinthe (deux blocs), puis la vitre jusqu'au toit, et un pilastre tous
     * les six blocs (en face de ceux du mur de gauche).
     */
    private void murCabine(int cx, int sol, int h) {
        boolean pilier = Math.floorMod(cx, 6) == 0;
        for (int y = sol; y <= h + 7; y++) {
            String e;
            if (pilier && y > h) {
                e = t.pilier();
            } else if (y <= h + 2) {
                e = y == h + 1 ? t.murBas() : t.murCabine();
            } else {
                e = t.vitre();
            }
            m.poser(cx, y, MUR_D, e);
        }
    }

    /** La cabine du piégeur à cette colonne (z de 5 à 7). */
    private void cabine(int cx, int sol, int h) {
        p.boite(cx, sol, CAB_Z1, cx, h + 3, CAB_Z2, t.murCabine());
        String marche = marches.get(cx);
        for (int z = CAB_Z1; z <= CAB_Z2; z++) {
            m.poser(cx, h + 4, z, marche != null ? Etats.escalier(t.escalier(), marche, false) : t.solCabine());
            for (int y = h + 5; y <= h + 7; y++) {
                m.poser(cx, y, z, null);
            }
        }
        if (marche != null) {
            p.boite(cx, h + 3, CAB_Z1, cx, h + 3, CAB_Z2, t.solCabine());
        }
        for (int y = sol; y <= h + 7; y++) {
            m.poser(cx, y, CAB_MUR, t.murCabine());
        }
        if (Math.floorMod(cx, 4) == 1) {
            m.poser(cx, h + 6, CAB_MUR, t.vitre());
        }
        for (int z = MUR_D; z <= CAB_MUR; z++) {
            m.poser(cx, h + 8, z, Math.floorMod(cx, 5) == 0 && z == 6 ? t.lampe() : t.toit());
        }
    }

    /** Les pièces de chaque piège : pupitre, bouton, voyants, sources, plafonds, carters, signes. */
    private void pieces(Piege pg) {
        int h = pg.sol();
        String pret = EtatPieges.voyant(EtatPieges.Etat.PRET);
        // la bande d'alerte au sol, à l'entrée et à la sortie
        for (int z = -LARGE; z <= LARGE; z++) {
            for (int cx : new int[]{pg.x1() - 1, pg.x2() + 1}) {
                if (cel(cx, z) == Cel.SOL && !marche(cx) && !m.vide(cx, sol(cx), z)) {
                    m.poser(cx, sol(cx), z, t.alerte());
                }
            }
        }
        for (Bloc so : pg.sources()) {
            if (pg.type() != TypePiege.PENDULE) {
                m.poser(so.x(), so.y(), so.z(), so.etat());
            }
        }
        switch (pg.type().mecanisme()) {
            case CHUTE -> {
                // un plafond à trappes au-dessus de la zone : on voit ce qui va tomber (les chutes partent de h+7)
                String menace = switch (pg.type()) {
                    case EBOULEMENT -> "rooted_dirt";
                    default -> t.chute();
                };
                for (int cx = pg.x1(); cx <= pg.x2(); cx++) {
                    for (int z = -LARGE; z <= LARGE; z++) {
                        boolean trou = Math.floorMod(cx + z, 2) != 0;
                        m.poser(cx, h + 8, z, trou ? menace : t.plafond());
                        if (trou && pg.type() == TypePiege.EBOULEMENT) {
                            m.poser(cx, h + 7, z, "hanging_roots[waterlogged=false]");
                        }
                    }
                    m.poser(cx, h + 7, MUR_G, t.machine());
                }
                p.boite(pg.x1() - 1, h + 8, -LARGE, pg.x1() - 1, h + 8, LARGE, t.machine());
                p.boite(pg.x2() + 1, h + 8, -LARGE, pg.x2() + 1, h + 8, LARGE, t.machine());
                for (int cx = pg.x1() - 1; cx <= pg.x2() + 1; cx++) {
                    m.poser(cx, h + 7, MUR_G, t.machine());
                    m.poser(cx, h + 8, MUR_G, t.machine());
                    m.poser(cx, h + 8, MUR_D, t.machine());
                }
            }
            case ECRASEMENT -> {
                if (pg.type() == TypePiege.PRESSE) {
                    p.boite(pg.x1() - 1, h + 6, -LARGE - 1, pg.x2() + 1, h + 8, LARGE, t.machine());
                    for (int cx = pg.x1(); cx <= pg.x2(); cx++) {
                        for (int z = -LARGE + 1; z <= LARGE - 1; z += 2) {
                            m.poser(cx, h + 6, z, "minecraft:iron_bars");
                        }
                    }
                    // des chaînes de chaque côté (la presse glisse dessus)
                    for (int y = h + 1; y <= h + 5; y++) {
                        m.poser(pg.x1() - 1, y, -LARGE - 1, t.machine());
                    }
                } else {
                    for (int cx = pg.x1() - 1; cx <= pg.x2() + 1; cx++) {
                        for (int y = h + 1; y <= h + 6; y++) {
                            m.poser(cx, y, MUR_G, cx == pg.x1() - 1 || cx == pg.x2() + 1 ? t.machine() : t.murMobile());
                        }
                    }
                }
            }
            case PENDULE -> {
                for (Bloc so : pg.sources()) {
                    // la poutre où pend le pendule, d'un mur à l'autre, au-dessus du plafond invisible
                    p.boite(so.x(), so.y(), MUR_G, so.x(), so.y(), MUR_D, t.machine());
                    p.colonne(so.x(), MUR_G, h + 6, so.y(), t.machine());
                    p.colonne(so.x(), MUR_D, h + 8, so.y(), t.machine());
                    m.poser(so.x(), so.y() - 1, 0, "minecraft:iron_chain[axis=y,waterlogged=false]");
                }
            }
            case REMPLISSAGE -> {
                if (pg.type() == TypePiege.TOILES) {
                    // le nid se voit : des toiles dans les coins, en hauteur, et des crânes au mur
                    for (int cx = pg.x1(); cx <= pg.x2(); cx++) {
                        if (Math.floorMod(cx - pg.x1(), 2) == 0) {
                            m.poser(cx, h + 5, -LARGE, "minecraft:cobweb");
                            m.poser(cx, h + 6, MUR_G, "minecraft:cobweb");
                        } else {
                            m.poser(cx, h + 5, -LARGE, "minecraft:skeleton_wall_skull[facing=south,powered=false]");
                            m.poser(cx, h + 5, LARGE, "minecraft:cobweb");
                        }
                    }
                }
            }
            case POUSSEE, GLISSADE -> {
                if (pg.type() != TypePiege.PISTONS) {
                    // les bouches du mur, dans un cadre sombre
                    for (int cx = pg.x1(); cx <= pg.x2(); cx++) {
                        m.poser(cx, h + 2, MUR_G, t.machine());
                    }
                    for (int y = h + 1; y <= h + 2; y++) {
                        m.poser(pg.x1() - 1, y, MUR_G, t.machine());
                        m.poser(pg.x2() + 1, y, MUR_G, t.machine());
                    }
                }
            }
            case OUVERTURE, PROJECTILES -> {
            }
        }
        // le voyant du mur de gauche, dans un cadre
        Bloc vg = pg.voyants().get(1);
        m.poser(vg.x(), vg.y() - 1, vg.z(), t.machine());
        m.poser(vg.x(), vg.y() + 1, vg.z(), t.machine());
        for (Bloc v : pg.voyants()) {
            m.poser(v.x(), v.y(), v.z(), pret);
        }
        Bloc b = pg.bouton();
        m.poser(b.x(), b.y(), b.z(), b.etat());
    }

    // ════════════════════════════════════════════════════════════
    //  Les salles
    // ════════════════════════════════════════════════════════════

    /** La salle de départ (x de -18 à -1, z de -8 à 3) et sa herse. */
    private List<Bloc> salleDepart() {
        int sol = BASE;
        p.boite(HALL_X1 - 1, sol - 4, -9, -1, sol - 1, MUR_D, t.paroi());
        for (int cx = HALL_X1; cx <= -1; cx++) {
            for (int z = -8; z <= 3; z++) {
                m.poser(cx, sol, z, Math.abs(z + 2) == 5 || cx == HALL_X1 ? t.bord() : solDe(cx, z));
            }
        }
        // murs (le côté de la cabine : le même mur que le couloir, avec la vitre)
        p.boite(HALL_X1 - 1, sol, -9, HALL_X1 - 1, sol + 8, MUR_D, t.mur());
        p.boite(HALL_X1 - 1, sol, -9, -1, sol + 8, -9, t.mur());
        p.boite(0, sol, -9, 0, sol + 8, MUR_G, t.mur());
        for (int cx = HALL_X1; cx <= -1; cx++) {
            p.colonne(cx, -9, sol + 1, sol + 1, t.murBas());
            if (Math.floorMod(cx, 4) == 0) {
                p.colonne(cx, -9, sol + 1, sol + 7, t.pilier());
            } else if (Math.floorMod(cx, 4) == 2) {
                // les bannières du QG
                m.poser(cx, sol + 6, -8, Etats.banniereMurale(Math.floorMod(cx, 8) == 2 ? "yellow" : "red", "south"));
            }
            if (cx >= CAB_X1) {
                murCabine(cx, sol, sol);
            } else {
                for (int y = sol; y <= sol + 4; y++) {
                    m.poser(cx, y, MUR_D, t.murCabine());
                }
                p.colonne(cx, MUR_D, sol + 5, sol + 8, t.murCabine());
            }
        }
        // le fond de la salle : une bannière de chaque côté
        m.poser(HALL_X1, sol + 6, -6, Etats.banniereMurale("red", "east"));
        m.poser(HALL_X1, sol + 6, 1, Etats.banniereMurale("yellow", "east"));
        // le toit, avec des lampes
        for (int cx = HALL_X1 - 1; cx <= 0; cx++) {
            for (int z = -9; z <= MUR_D; z++) {
                boolean lampe = Math.floorMod(cx, 4) == 2 && Math.floorMod(z, 4) == 1 && z <= 3;
                m.poser(cx, sol + 8, z, lampe ? t.lampe() : t.toit());
            }
        }
        // le linteau au-dessus de la herse, avec les trois lampes du départ (éteintes)
        p.boite(0, sol + 6, -LARGE, 0, sol + 8, LARGE, t.pilier());
        for (Bloc l : lampesDepart()) {
            m.poser(l.x(), l.y(), l.z(), LAMPE_ETEINTE);
        }
        List<Bloc> herse = new ArrayList<>();
        for (int z = -LARGE; z <= LARGE; z++) {
            for (int y = sol + 1; y <= sol + 5; y++) {
                herse.add(new Bloc(0, y, z, t.herse()));
                m.poser(0, y, z, t.herse());
            }
        }
        // la cabine au-dessus de la salle (elle commence en x = -10)
        for (int cx = CAB_X1; cx <= -1; cx++) {
            cabine(cx, sol, sol);
        }
        p.boite(CAB_X1 - 1, sol, MUR_D, CAB_X1 - 1, sol + 8, CAB_MUR, t.murCabine());
        return herse;
    }

    /** Une lampe du départ éteinte (puis rouge, orange, verte pendant le compte à rebours). */
    public static final String LAMPE_ETEINTE = "minecraft:black_concrete";

    /** Les trois lampes du compte à rebours, au-dessus de la herse (de gauche à droite pour qui la regarde). */
    public static List<Bloc> lampesDepart() {
        return List.of(new Bloc(0, BASE + 6, -2, ""), new Bloc(0, BASE + 6, 0, ""), new Bloc(0, BASE + 6, 2, ""));
    }

    /** La salle d'arrivée (de xArrivee à xArrivee + 17, z de -8 à 8), avec la tribune du piégeur et la grille. */
    private List<Bloc> salleArrivee() {
        int xa = xArrivee;
        int sol = sArrivee;
        int xb = xa + HALL_ARRIVEE - 1;
        p.boite(xa, sol - 4, -9, xb + 1, sol - 1, 9, t.paroi());
        for (int cx = xa; cx <= xb; cx++) {
            for (int z = -8; z <= 8; z++) {
                m.poser(cx, sol, z, cx == xa ? "minecraft:gold_block" : solDe(cx, z));
            }
        }
        // murs hauts (salle de fête), toit à sol + 12
        p.boite(xb + 1, sol, -9, xb + 1, sol + 12, 9, t.mur());
        p.boite(xa, sol, -9, xb + 1, sol + 12, -9, t.mur());
        p.boite(xa, sol, 9, xb + 1, sol + 12, 9, t.mur());
        p.boite(xa - 1, sol + 6, -9, xa - 1, sol + 12, 9, t.mur());
        p.boite(xa - 1, sol, -9, xa - 1, sol + 5, MUR_G - 1, t.mur());
        for (int cx = xa; cx <= xb + 1; cx++) {
            for (int z = -9; z <= 9; z++) {
                boolean lampe = Math.floorMod(cx - xa, 4) == 2 && Math.floorMod(z, 4) == 0 && Math.abs(z) < 9;
                m.poser(cx, sol + 12, z, lampe ? t.lampe() : t.toit());
            }
            if (Math.floorMod(cx - xa, 4) == 0) {
                p.colonne(cx, -9, sol + 1, sol + 11, t.pilier());
                p.colonne(cx, 9, sol + 1, sol + 11, t.pilier());
            }
        }
        // la tribune du piégeur : la cabine continue au-dessus de la salle jusqu'à la grille
        for (int cx = xa - 1; cx <= xa + GRILLE - 1; cx++) {
            murCabine(cx, sol, sol);
            cabine(cx, sol, sol);
        }
        // les marches qui descendent de la grille vers la salle
        for (int i = 0; i < 4; i++) {
            int cx = xa + GRILLE + i;
            int y = sol + 4 - i;
            for (int z = CAB_Z1; z <= CAB_Z2; z++) {
                p.colonne(cx, z, sol, y - 1, t.murCabine());
                m.poser(cx, y, z, Etats.escalier(t.escalier(), "west", false));
                for (int yy = y + 1; yy <= sol + 8; yy++) {
                    m.poser(cx, yy, z, null);
                }
            }
        }
        List<Bloc> grille = new ArrayList<>();
        for (int z = CAB_Z1; z <= CAB_Z2; z++) {
            for (int y = sol + 5; y <= sol + 7; y++) {
                grille.add(new Bloc(xa + GRILLE, y, z, t.herse()));
                m.poser(xa + GRILLE, y, z, t.herse());
            }
            m.poser(xa + GRILLE, sol + 8, z, t.toit());
        }
        return grille;
    }

    /** Ce bloc (x, z) appartient-il au parcours, à la cabine ou aux salles (le décor ne s'y pose pas) ? */
    public boolean structure(int cx, int z) {
        if (cx >= HALL_X1 - 1 && cx <= 0 && z >= -9 && z <= CAB_MUR) {
            return true;
        }
        if (cx >= 0 && cx < xArrivee && z >= MUR_G && z <= CAB_MUR) {
            return true;
        }
        return cx >= xArrivee - 1 && cx <= xArrivee + HALL_ARRIVEE && z >= -9 && z <= 9;
    }

    // ════════════════════════════════════════════════════════════
    //  La fin
    // ════════════════════════════════════════════════════════════

    /**
     * Dessine toute la structure et rend la carte. Le décor des cartes se pose ensuite dans {@link #maquette()} (sans
     * toucher au couloir, à la cabine ni aux salles), puis la carte appelle {@code maquette().relier()}.
     */
    public Circuit terminer(CarteDeathRun carte, long heure, int decor) {
        if (xArrivee == Integer.MIN_VALUE) {
            throw new IllegalStateException("parcours sans arrivée");
        }
        for (int cx = 0; cx < xArrivee; cx++) {
            structure(cx);
        }
        for (Piege pg : pieges) {
            pieces(pg);
        }
        List<Bloc> herse = salleDepart();
        List<Bloc> grille = salleArrivee();
        int xMin = HALL_X1;
        int xMax = xArrivee + HALL_ARRIVEE - 1;
        int[] tab = new int[xMax - xMin + 1];
        for (int cx = xMin; cx <= xMax; cx++) {
            tab[cx - xMin] = cx < 0 ? BASE : cx >= xArrivee ? sArrivee : sol(cx);
        }
        int sMin = BASE;
        int sMax = BASE;
        for (int v : tab) {
            sMin = Math.min(sMin, v);
            sMax = Math.max(sMax, v);
        }
        List<Boite> coureurs = List.of(
                new Boite(HALL_X1, BASE - 2, -8.0, 0.0, BASE + 8, 4.0),
                new Boite(-0.5, sMin - FOSSE - 2, -3.3, xArrivee + 0.5, sMax + PLAFOND, 4.2),
                new Boite(xArrivee - 0.5, sArrivee - 2, -8.0, xMax + 1.0, sArrivee + 12, 9.0));
        List<Boite> cabine = List.of(new Boite(CAB_X1, sMin + 3, CAB_Z1 - 0.2, xArrivee + GRILLE + 0.3, sMax + 9,
                CAB_MUR + 0.2));
        List<Boite> acces = List.of(new Boite(xArrivee + GRILLE - 0.5, sArrivee, CAB_Z1 - 0.3, xArrivee + GRILLE + 5,
                sArrivee + 9, CAB_Z2 + 1.3));
        List<PlanArene.Point> apparitions = new ArrayList<>();
        int[] xs = {-15, -12, -9, -6, -3};
        int[] zs = {-2, 0, 2};
        for (int z : zs) {
            for (int px : xs) {
                apparitions.add(new PlanArene.Point(px + 0.5, BASE + 1, z + 0.5, -90f, 0f));
            }
        }
        List<PlanArene.Point> piegeur = List.of(
                new PlanArene.Point(-6.5, BASE + 5, 6.5, -90f, 20f),
                new PlanArene.Point(-4.5, BASE + 5, 7.5, -90f, 20f));
        PlanArene.Point arrivee = new PlanArene.Point(xArrivee + 12.5, sArrivee + 1, -3.5, 90f, 0f);
        // au-dessus de l'axe du couloir, juste après le départ, le regard le long du parcours
        PlanArene.Point spect = new PlanArene.Point(6.5, BASE + 13, 0.5, -90f, 38f);
        return new Circuit(carte, m, xMin, tab, 0, xArrivee, pieges, herse, grille, coureurs, cabine, acces,
                apparitions, piegeur, arrivee, spect, heure, decor);
    }
}
