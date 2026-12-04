package fr.leqg.minijeux.jeux.skywars;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Ce qu'il y a dans les coffres du Sky Wars (logique pure, testée). Trois sortes de coffres :
 * <ul>
 *   <li><b>île de départ</b> : de quoi se lancer. Chaque île reçoit le même <i>noyau</i> (tiré une fois par partie :
 *   la même arme, les mêmes deux pièces d'armure, les mêmes blocs et la même nourriture pour tout le monde), plus le
 *   même nombre de petits « bonus » tirés au hasard dans la même table : personne n'est avantagé au départ ;</li>
 *   <li><b>îles intermédiaires</b> : mieux (fer, enchantements légers, arc, potions, pommes d'or, perles) ;</li>
 *   <li><b>centre</b> : le meilleur (diamant, enchantements, potions de force), au moins un objet en diamant par coffre.</li>
 * </ul>
 * Chaque coffre reste lisible : jamais deux armes, jamais deux fois la même pièce d'armure, les objets pareils dans une
 * seule pile, un arc toujours avec ses flèches, et au plus {@link #LANCERS_MAX} objets à lancer par île de départ.
 * Les tables sont pondérées : un objet de poids 6 sort deux fois plus souvent qu'un objet de poids 3.
 */
public final class Butin {

    /** Les sortes de coffres. */
    public enum Sorte { ILE, MILIEU, CENTRE }

    /** À quoi sert un objet (pour les garanties et les tests). */
    public enum Categorie { BLOCS, ARME, ARMURE, NOURRITURE, ARC, FLECHES, LANCER, OUTIL, SOIN, MOBILITE, SEAU, DIVERS }

    /** Cases d'un coffre simple. */
    public static final int CASES = 27;

    /**
     * Un objet à mettre dans un coffre.
     *
     * @param id            l'identifiant Minecraft (« iron_sword »)
     * @param nombre        combien
     * @param enchantements « sharpness:1 »…
     * @param potion        pour une potion : son effet (« swiftness », « healing », « strength », « regeneration »)
     */
    public record Objet(String id, int nombre, Categorie categorie, List<String> enchantements, @Nullable String potion) {

        public Objet {
            enchantements = List.copyOf(enchantements);
            if (nombre < 1) {
                throw new IllegalArgumentException("nombre " + nombre);
            }
        }

        static Objet de(String id, int nombre, Categorie c) {
            return new Objet(id, nombre, c, List.of(), null);
        }

        /** La partie du corps d'une pièce d'armure (« plastron »), ou null. */
        public @Nullable String emplacement() {
            return Butin.emplacement(id);
        }

        /** Le métal d'une arme ou d'une armure (« diamond », « iron »…), ou null. */
        public @Nullable String matiere() {
            int i = id.indexOf('_');
            return i < 0 ? null : id.substring(0, i);
        }
    }

    /** Un tirage de la table : son poids, et ce qu'il donne (un objet, ou un lot : un arc et ses flèches). */
    private record Lot(int poids, Tirage tirage) {
    }

    @FunctionalInterface
    private interface Tirage {
        List<Objet> tirer(SplittableRandom r);
    }

    static final String[] PIECES = {"helmet", "chestplate", "leggings", "boots"};

    /** Objets à lancer (boules de neige, œufs) au plus sur une île de départ, tous ses coffres ensemble. */
    public static final int LANCERS_MAX = 32;
    /** Bonus par coffre d'une île de départ, seul. */
    static final int BONUS_ILE = 3;
    /** Bonus par coffre d'une île de départ, par deux (le noyau est déjà en double : des coffres lisibles). */
    static final int BONUS_ILE_DEUX = 2;

    private Butin() {
    }

    /** « iron_chestplate » → « plastron » ; null si ce n'est pas une armure. */
    static @Nullable String emplacement(String id) {
        if (id.endsWith("_helmet")) {
            return "casque";
        }
        if (id.endsWith("_chestplate")) {
            return "plastron";
        }
        if (id.endsWith("_leggings")) {
            return "jambieres";
        }
        if (id.endsWith("_boots")) {
            return "bottes";
        }
        return null;
    }

    /** La taille d'une pile dans Minecraft (sans le registre du serveur). */
    static int pile(String id) {
        if (id.endsWith("_sword") || id.endsWith("_axe") || id.endsWith("_pickaxe") || id.endsWith("_shovel")
                || id.equals("bow") || id.equals("fishing_rod") || id.endsWith("potion") || id.endsWith("_bucket")
                || emplacement(id) != null) {
            return 1;
        }
        if (id.equals("ender_pearl") || id.equals("snowball") || id.equals("egg")) {
            return 16;
        }
        return 64;
    }

    private static int entre(SplittableRandom r, int min, int max) {
        return min + r.nextInt(max - min + 1);
    }

    private static Tirage fixe(String id, int min, int max, Categorie c) {
        return r -> List.of(Objet.de(id, entre(r, min, max), c));
    }

    private static Tirage enchante(String id, Categorie c, String... enchantements) {
        return r -> List.of(new Objet(id, 1, c, List.of(enchantements), null));
    }

    private static Tirage piece(String matiere, String... enchantements) {
        return r -> List.of(new Objet(matiere + "_" + PIECES[r.nextInt(PIECES.length)], 1, Categorie.ARMURE,
                List.of(enchantements), null));
    }

    private static Tirage potion(String effet) {
        return r -> List.of(new Objet("potion", 1, Categorie.SOIN, List.of(), effet));
    }

    private static Tirage blocs(int min, int max) {
        return r -> List.of(Objet.de(BLOCS[r.nextInt(BLOCS.length)], entre(r, min, max), Categorie.BLOCS));
    }

    /** Un arc et de quoi tirer avec (jamais des flèches seules sur une île de départ). */
    private static Tirage arc(int min, int max, String... enchantements) {
        return r -> List.of(new Objet("bow", 1, Categorie.ARC, List.of(enchantements), null),
                Objet.de("arrow", entre(r, min, max), Categorie.FLECHES));
    }

    /** Les blocs de construction (on fait des ponts avec). */
    static final String[] BLOCS = {"oak_planks", "spruce_planks", "birch_planks", "cobblestone", "stone_bricks",
            "andesite"};

    // ════════════════════════════════════════════════════════════
    //  Les tables
    // ════════════════════════════════════════════════════════════

    /** Les bonus des îles de départ. */
    static final List<Lot> ILE = List.of(
            new Lot(10, blocs(12, 20)),
            new Lot(5, fixe("snowball", 8, 16, Categorie.LANCER)),
            new Lot(5, fixe("egg", 8, 16, Categorie.LANCER)),
            new Lot(5, arc(6, 10)),
            new Lot(5, fixe("stone_pickaxe", 1, 1, Categorie.OUTIL)),
            new Lot(2, fixe("iron_pickaxe", 1, 1, Categorie.OUTIL)),
            new Lot(3, fixe("stone_axe", 1, 1, Categorie.OUTIL)),
            new Lot(4, fixe("water_bucket", 1, 1, Categorie.SEAU)),
            new Lot(3, fixe("lava_bucket", 1, 1, Categorie.SEAU)),
            new Lot(2, fixe("ender_pearl", 1, 1, Categorie.MOBILITE)),
            new Lot(2, fixe("golden_apple", 1, 1, Categorie.SOIN)),
            new Lot(5, fixe("cooked_beef", 2, 4, Categorie.NOURRITURE)),
            new Lot(4, fixe("bread", 3, 6, Categorie.NOURRITURE)),
            new Lot(3, fixe("baked_potato", 3, 6, Categorie.NOURRITURE)),
            new Lot(4, piece("leather")),
            new Lot(4, piece("chainmail")),
            new Lot(3, fixe("fishing_rod", 1, 1, Categorie.DIVERS)),
            new Lot(2, fixe("cobweb", 2, 4, Categorie.DIVERS)));

    /** Les îles intermédiaires. */
    static final List<Lot> MILIEU = List.of(
            new Lot(8, blocs(16, 32)),
            new Lot(6, fixe("iron_sword", 1, 1, Categorie.ARME)),
            new Lot(4, enchante("iron_sword", Categorie.ARME, "sharpness:1")),
            new Lot(8, piece("iron")),
            new Lot(4, piece("iron", "protection:1")),
            new Lot(2, piece("diamond")),
            new Lot(5, arc(8, 12)),
            new Lot(3, arc(8, 12, "power:1")),
            new Lot(3, fixe("arrow", 8, 16, Categorie.FLECHES)),
            new Lot(5, fixe("golden_apple", 1, 2, Categorie.SOIN)),
            new Lot(4, fixe("ender_pearl", 1, 1, Categorie.MOBILITE)),
            new Lot(2, fixe("chorus_fruit", 2, 3, Categorie.MOBILITE)),
            new Lot(4, potion("swiftness")),
            new Lot(4, potion("healing")),
            new Lot(4, fixe("cooked_porkchop", 3, 5, Categorie.NOURRITURE)),
            new Lot(3, fixe("water_bucket", 1, 1, Categorie.SEAU)),
            new Lot(3, fixe("lava_bucket", 1, 1, Categorie.SEAU)),
            new Lot(3, fixe("iron_pickaxe", 1, 1, Categorie.OUTIL)),
            new Lot(4, fixe("snowball", 8, 16, Categorie.LANCER)));

    /** Le centre. */
    static final List<Lot> CENTRE = List.of(
            new Lot(5, fixe("diamond_sword", 1, 1, Categorie.ARME)),
            new Lot(2, enchante("diamond_sword", Categorie.ARME, "sharpness:1")),
            new Lot(4, enchante("iron_sword", Categorie.ARME, "sharpness:2")),
            new Lot(8, piece("diamond")),
            new Lot(3, piece("diamond", "protection:1")),
            new Lot(4, piece("iron", "protection:2")),
            new Lot(3, arc(12, 20, "power:2")),
            new Lot(2, arc(12, 20, "punch:1")),
            new Lot(3, fixe("arrow", 12, 24, Categorie.FLECHES)),
            new Lot(4, fixe("golden_apple", 1, 2, Categorie.SOIN)),
            new Lot(3, fixe("ender_pearl", 1, 1, Categorie.MOBILITE)),
            new Lot(3, potion("strength")),
            new Lot(3, potion("swiftness")),
            new Lot(4, potion("healing")),
            new Lot(2, potion("regeneration")),
            new Lot(3, fixe("lava_bucket", 1, 1, Categorie.SEAU)),
            new Lot(2, fixe("water_bucket", 1, 1, Categorie.SEAU)),
            new Lot(2, fixe("diamond_pickaxe", 1, 1, Categorie.OUTIL)),
            new Lot(4, blocs(24, 32)),
            new Lot(3, fixe("cooked_beef", 4, 6, Categorie.NOURRITURE)));

    static List<Lot> table(Sorte s) {
        return switch (s) {
            case ILE -> ILE;
            case MILIEU -> MILIEU;
            case CENTRE -> CENTRE;
        };
    }

    /** Un tirage pondéré dans une table : un objet, ou un lot de deux (un arc et ses flèches). */
    static List<Objet> tirer(List<Lot> table, SplittableRandom r) {
        int total = 0;
        for (Lot l : table) {
            total += l.poids();
        }
        int x = r.nextInt(total);
        for (Lot l : table) {
            x -= l.poids();
            if (x < 0) {
                return l.tirage().tirer(r);
            }
        }
        return table.getLast().tirage().tirer(r);
    }

    /** La probabilité de chaque objet d'une table (pour les tests et la doc), par identifiant. */
    static Map<String, Double> chances(Sorte s, int tirages, long graine) {
        SplittableRandom r = new SplittableRandom(graine);
        Map<String, Double> out = new LinkedHashMap<>();
        for (int i = 0; i < tirages; i++) {
            for (Objet o : tirer(table(s), r)) {
                out.merge(o.id(), 1.0 / tirages, Double::sum);
            }
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Un coffre lisible : pas deux armes, pas deux fois la même pièce d'armure, les piles pareilles regroupées
    // ════════════════════════════════════════════════════════════

    /** Ce qu'on compte sur toute une île (les objets à lancer). */
    static final class Compte {
        int lancers;
    }

    /** Deux objets qui se rangent dans la même pile (même objet, mêmes enchantements, même potion). */
    private static boolean pareils(Objet a, Objet b) {
        return a.id().equals(b.id()) && a.enchantements().equals(b.enchantements())
                && java.util.Objects.equals(a.potion(), b.potion());
    }

    /** Ce lot peut-il aller dans ce coffre ? */
    static boolean accepte(List<Objet> coffre, List<Objet> lot, Compte compte) {
        int lancers = 0;
        for (Objet o : lot) {
            for (Objet d : coffre) {
                if (o.categorie() == Categorie.ARME && d.categorie() == Categorie.ARME) {
                    return false;
                }
                if (o.categorie() == Categorie.ARMURE && d.categorie() == Categorie.ARMURE
                        && java.util.Objects.equals(o.emplacement(), d.emplacement())) {
                    return false;
                }
                if (pile(o.id()) == 1 && o.id().equals(d.id()) && java.util.Objects.equals(o.potion(), d.potion())) {
                    return false; // deux arcs, deux seaux d'eau, deux potions de soin…
                }
                if ((o.categorie() == Categorie.SOIN || o.categorie() == Categorie.MOBILITE) && o.id().equals(d.id())
                        && java.util.Objects.equals(o.potion(), d.potion())) {
                    return false; // une seule pile de pommes d'or, de perles… par coffre
                }
            }
            if (o.categorie() == Categorie.LANCER) {
                lancers += o.nombre();
            }
        }
        return compte.lancers + lancers <= LANCERS_MAX;
    }

    /** Range ce lot dans le coffre, en complétant les piles pareilles (jusqu'à la taille d'une pile). */
    static void mettre(List<Objet> coffre, List<Objet> lot, Compte compte) {
        for (Objet o : lot) {
            if (o.categorie() == Categorie.LANCER) {
                compte.lancers += o.nombre();
            }
            int reste = o.nombre();
            int max = pile(o.id());
            for (int i = 0; i < coffre.size() && reste > 0 && max > 1; i++) {
                Objet d = coffre.get(i);
                if (pareils(d, o) && d.nombre() < max) {
                    int n = Math.min(max - d.nombre(), reste);
                    coffre.set(i, new Objet(d.id(), d.nombre() + n, d.categorie(), d.enchantements(), d.potion()));
                    reste -= n;
                }
            }
            while (reste > 0) {
                int n = Math.min(max, reste);
                coffre.add(new Objet(o.id(), n, o.categorie(), o.enchantements(), o.potion()));
                reste -= n;
            }
        }
    }

    /**
     * Ajoute au coffre un tirage de la table qui respecte les règles d'un coffre lisible (au plus {@code essais}
     * tirages) ; false si aucun ne convenait.
     */
    private static boolean ajouter(List<Objet> coffre, List<Lot> table, SplittableRandom r, Compte compte,
                                   java.util.function.Predicate<List<Objet>> filtre) {
        for (int essai = 0; essai < 40; essai++) {
            List<Objet> lot = tirer(table, r);
            if (filtre.test(lot) && accepte(coffre, lot, compte)) {
                mettre(coffre, lot, compte);
                return true;
            }
        }
        return false;
    }

    private static boolean tout(List<Objet> lot) {
        return true;
    }

    /** Remplit le coffre jusqu'à {@code cible} piles (au plus 80 tirages : une table trop pauvre ne bloque jamais). */
    private static void completer(List<Objet> coffre, int cible, List<Lot> table, SplittableRandom r, Compte compte) {
        for (int essai = 0; essai < 80 && coffre.size() < cible; essai++) {
            ajouter(coffre, table, r, compte, lot -> coffre.size() + lot.size() <= cible);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le noyau des îles de départ (le même pour tous)
    // ════════════════════════════════════════════════════════════

    /**
     * Le noyau d'une partie (pour un joueur) : deux lots de blocs (au moins 40 blocs), une arme, deux pièces d'armure
     * différentes (cotte de mailles ou fer), de la nourriture et un objet à lancer (ou une canne à pêche).
     */
    public static List<Objet> noyau(SplittableRandom r) {
        List<Objet> out = new ArrayList<>();
        out.add(Objet.de(new String[]{"oak_planks", "spruce_planks", "birch_planks"}[r.nextInt(3)], entre(r, 24, 32),
                Categorie.BLOCS));
        out.add(Objet.de(new String[]{"cobblestone", "stone_bricks", "andesite"}[r.nextInt(3)], entre(r, 16, 24),
                Categorie.BLOCS));
        int a = r.nextInt(100);
        out.add(Objet.de(a < 55 ? "stone_sword" : a < 80 ? "iron_sword" : "stone_axe", 1, Categorie.ARME));
        int p1 = r.nextInt(PIECES.length);
        int p2 = (p1 + 1 + r.nextInt(PIECES.length - 1)) % PIECES.length;
        for (int p : new int[]{p1, p2}) {
            // l'or ne protège pas mieux que le cuir : cotte de mailles ou fer
            String matiere = r.nextInt(100) < 55 ? "chainmail" : "iron";
            out.add(Objet.de(matiere + "_" + PIECES[p], 1, Categorie.ARMURE));
        }
        out.add(r.nextBoolean() ? Objet.de("cooked_beef", entre(r, 4, 6), Categorie.NOURRITURE)
                : Objet.de("bread", entre(r, 6, 8), Categorie.NOURRITURE));
        int l = r.nextInt(3);
        out.add(l == 0 ? Objet.de("snowball", 16, Categorie.LANCER) : l == 1 ? Objet.de("egg", 16, Categorie.LANCER)
                : Objet.de("fishing_rod", 1, Categorie.DIVERS));
        return out;
    }

    /**
     * Les coffres d'une île de départ : le noyau (une fois par joueur de l'île) réparti dans les coffres (le
     * coéquipier décalé d'un coffre : jamais deux armes ensemble), puis des bonus ({@link #BONUS_ILE} par coffre seul,
     * {@link #BONUS_ILE_DEUX} par deux) qui respectent les règles d'un coffre lisible, et au plus
     * {@link #LANCERS_MAX} objets à lancer sur l'île.
     *
     * @param noyau   le noyau de la partie ({@link #noyau}), le même pour toutes les îles
     * @param joueurs joueurs sur cette île (2 par deux)
     */
    public static List<List<Objet>> ile(SplittableRandom r, List<Objet> noyau, int coffres, int joueurs) {
        List<List<Objet>> out = vides(coffres);
        Compte compte = new Compte();
        int n = Math.max(1, joueurs);
        for (int j = 0; j < n; j++) {
            for (int k = 0; k < noyau.size(); k++) {
                // le noyau passe toujours (c'est la garantie du départ), même au-delà des règles
                mettre(out.get((k + j) % out.size()), List.of(noyau.get(k)), compte);
            }
        }
        int bonus = n >= 2 ? BONUS_ILE_DEUX : BONUS_ILE;
        for (List<Objet> c : out) {
            for (int k = 0; k < bonus; k++) {
                ajouter(c, ILE, r, compte, Butin::tout);
            }
        }
        return out;
    }

    /** Les coffres d'une île intermédiaire : au moins une arme, une armure, un arc ou un soin par coffre. */
    public static List<List<Objet>> milieu(SplittableRandom r, int coffres) {
        List<List<Objet>> out = vides(coffres);
        Compte compte = new Compte();
        for (List<Objet> c : out) {
            compte.lancers = 0; // une île du milieu n'est pas une île de départ : le plafond compte par coffre
            ajouter(c, MILIEU, r, compte, lot -> bon(lot.getFirst()));
            completer(c, 1 + entre(r, 3, 4), MILIEU, r, compte);
        }
        return out;
    }

    /** Coffres du centre : un objet en diamant, puis de quoi arriver à 4 ou 5 piles. */
    public static List<List<Objet>> centre(SplittableRandom r, int coffres) {
        List<List<Objet>> out = vides(coffres);
        Compte compte = new Compte();
        for (List<Objet> c : out) {
            compte.lancers = 0;
            ajouter(c, CENTRE, r, compte, lot -> lot.getFirst().id().startsWith("diamond_"));
            completer(c, entre(r, 4, 5), CENTRE, r, compte);
        }
        return out;
    }

    /**
     * Le remplissage du milieu de partie : les coffres de départ reçoivent des blocs et des bonus (pas de nouveau
     * noyau), les autres un nouveau tirage de leur table.
     */
    public static List<List<Objet>> remplissage(Sorte s, SplittableRandom r, int coffres) {
        return switch (s) {
            case ILE -> {
                List<List<Objet>> out = vides(coffres);
                Compte compte = new Compte();
                for (List<Objet> c : out) {
                    mettre(c, blocs(16, 24).tirer(r), compte);
                    for (int k = 0; k < BONUS_ILE; k++) {
                        ajouter(c, ILE, r, compte, Butin::tout);
                    }
                }
                yield out;
            }
            case MILIEU -> milieu(r, coffres);
            case CENTRE -> centre(r, coffres);
        };
    }

    private static boolean bon(Objet o) {
        return switch (o.categorie()) {
            case ARME, ARMURE, ARC, SOIN, MOBILITE -> true;
            default -> false;
        };
    }

    private static List<List<Objet>> vides(int coffres) {
        List<List<Objet>> out = new ArrayList<>();
        for (int i = 0; i < Math.max(1, coffres); i++) {
            out.add(new ArrayList<>());
        }
        return out;
    }

    /**
     * Range les objets d'un coffre dans des cases tirées au hasard (jamais deux sur la même case ; au-delà de 27 objets,
     * le reste est laissé de côté).
     */
    public static Map<Integer, Objet> ranger(List<Objet> objets, SplittableRandom r) {
        List<Integer> cases = new ArrayList<>();
        for (int i = 0; i < CASES; i++) {
            cases.add(i);
        }
        for (int i = cases.size() - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            Integer t = cases.get(i);
            cases.set(i, cases.get(j));
            cases.set(j, t);
        }
        Map<Integer, Objet> out = new LinkedHashMap<>();
        for (int i = 0; i < objets.size() && i < CASES; i++) {
            out.put(cases.get(i), objets.get(i));
        }
        return out;
    }
}
