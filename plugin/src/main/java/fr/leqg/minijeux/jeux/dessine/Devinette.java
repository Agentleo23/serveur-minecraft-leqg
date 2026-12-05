package fr.leqg.minijeux.jeux.dessine;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Comparer une proposition du chat au mot à deviner (logique pure, testée). On ne tient compte ni des accents, ni des
 * majuscules, ni des espaces, tirets et apostrophes, ni des petits mots (« le », « une », « de »…), ni des pluriels
 * simples (« chats », « chevaux ») : « Le Château » trouve « château », « porte avion » trouve « porte-avions ». Une
 * phrase qui contient le mot (« c'est un chat ! ») le trouve aussi : elle ne doit jamais s'afficher aux autres. Très
 * proche (une seule lettre de différence) : « presque ! », montré au seul joueur.
 */
public final class Devinette {

    /** Ce que vaut une proposition. */
    public enum Verdict {
        /** Le mot est trouvé (seul ou dans une phrase). */
        TROUVE,
        /** À une lettre près. */
        PRESQUE,
        /** Rien à voir. */
        RIEN
    }

    /** Les petits mots ignorés partout. */
    static final Set<String> PETITS_MOTS = Set.of("le", "la", "les", "l", "un", "une", "des", "de", "du", "d", "au",
            "aux", "a", "en", "et");

    private Devinette() {
    }

    /** « Château-fort ! » → « chateau fort » : minuscules, sans accents, que des lettres et des chiffres, un espace entre les mots. */
    public static String simple(String s) {
        String n = s.toLowerCase(Locale.ROOT).replace("œ", "oe").replace("æ", "ae").replace("ß", "ss");
        n = Normalizer.normalize(n, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        n = n.replaceAll("[^a-z0-9]+", " ").strip();
        return n;
    }

    /**
     * La forme comparée d'un mot, la même au singulier et au pluriel : « chats » et « chat » → « chat » ; « chevaux » et
     * « cheval » → « chevau » ; « gâteaux » et « gâteau » → « gateau » ; « nez » reste « nez ».
     */
    static String singulier(String mot) {
        String m = mot;
        if (m.length() > 3 && (m.endsWith("s") || m.endsWith("x"))) {
            m = m.substring(0, m.length() - 1);
        }
        if (m.length() > 3 && m.endsWith("al")) {
            m = m.substring(0, m.length() - 2) + "au";
        }
        return m;
    }

    /** Les mots qui comptent, au singulier : « Les Portes-Avions » → [porte, avion]. */
    public static List<String> mots(String s) {
        List<String> out = new ArrayList<>();
        String n = simple(s);
        if (n.isEmpty()) {
            return out;
        }
        for (String m : n.split(" ")) {
            if (!PETITS_MOTS.contains(m)) {
                out.add(singulier(m));
            }
        }
        return out;
    }

    /** La forme comparée : les mots qui comptent, au singulier, collés (« porte-avions » → « porteavion »). */
    public static String forme(String s) {
        return String.join("", mots(s));
    }

    /** Le verdict d'une proposition pour ce mot. */
    public static Verdict verdict(String proposition, String mot) {
        String cible = forme(mot);
        if (cible.isEmpty()) {
            return Verdict.RIEN;
        }
        List<String> p = mots(proposition);
        // le mot, seul ou dans la phrase : une suite de mots qui, collés, font le mot
        boolean presque = false;
        for (int i = 0; i < p.size(); i++) {
            StringBuilder b = new StringBuilder();
            for (int j = i; j < p.size(); j++) {
                b.append(p.get(j));
                String f = b.toString();
                if (f.equals(cible)) {
                    return Verdict.TROUVE;
                }
                if (!presque && cible.length() >= 3 && Math.abs(f.length() - cible.length()) <= 1
                        && distance(f, cible) == 1) {
                    presque = true;
                }
                if (f.length() > cible.length() + 1) {
                    break;
                }
            }
        }
        // collé en entier (« ch at » → « chat ») ou presque
        String tout = String.join("", p);
        if (tout.equals(cible)) {
            return Verdict.TROUVE;
        }
        if (presque || (cible.length() >= 3 && distance(tout, cible) == 1)) {
            return Verdict.PRESQUE;
        }
        return Verdict.RIEN;
    }

    /** Distance d'édition (insertions, suppressions, remplacements, deux lettres voisines inversées). */
    public static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int c = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + c);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, d[i - 2][j - 2] + 1);
                }
                d[i][j] = v;
            }
        }
        return d[a.length()][b.length()];
    }

    // ════════════════════════════════════════════════════════════
    //  Le mot caché (indices)
    // ════════════════════════════════════════════════════════════

    /** Une lettre à deviner (pas une espace, un tiret ou une apostrophe). */
    public static boolean lettre(char c) {
        return Character.isLetterOrDigit(c);
    }

    /** Lettres du mot (sans espaces ni tirets). */
    public static int lettres(String mot) {
        int n = 0;
        for (char c : mot.toCharArray()) {
            if (lettre(c)) {
                n++;
            }
        }
        return n;
    }

    /** Les longueurs des mots : « talkie-walkie » → [6, 6], « portail du Nether » → [7, 2, 6]. */
    public static List<Integer> longueurs(String mot) {
        List<Integer> out = new ArrayList<>();
        int n = 0;
        for (char c : mot.toCharArray()) {
            if (lettre(c)) {
                n++;
            } else if (n > 0) {
                out.add(n);
                n = 0;
            }
        }
        if (n > 0) {
            out.add(n);
        }
        return out;
    }

    /**
     * Le mot caché : « _ _ a _ » (les lettres révélées à leur place, en minuscules ; les espaces entre deux mots sont
     * larges, tirets et apostrophes visibles).
     *
     * @param revelees les positions (dans le mot) des lettres montrées
     */
    public static String masque(String mot, Set<Integer> revelees) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < mot.length(); i++) {
            char c = mot.charAt(i);
            if (b.length() > 0) {
                b.append(' ');
            }
            if (c == ' ') {
                b.append("  ");
            } else if (!lettre(c)) {
                b.append(c);
            } else if (revelees.contains(i)) {
                b.append(Character.toLowerCase(c));
            } else {
                b.append('_');
            }
        }
        return b.toString();
    }

    /** « 5 lettres », « 2 mots : 6 + 6 lettres ». */
    public static String longueur(String mot) {
        List<Integer> l = longueurs(mot);
        if (l.size() <= 1) {
            int n = lettres(mot);
            return n + (n > 1 ? " lettres" : " lettre");
        }
        StringBuilder b = new StringBuilder(l.size() + " mots : ");
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) {
                b.append(" + ");
            }
            b.append(l.get(i));
        }
        return b.append(" lettres").toString();
    }

    /**
     * Un message du dessinateur est-il une simple réaction (sans lettre ni chiffre : « ?! », « :) », « <3 », « ^^ »,
     * un emoji) ? Il ne peut écrire que ça pendant son tour. Les lettres déguisées comptent aussi comme des lettres :
     * entourées (« ⓒⓗⓐⓣ », « 🅒 »), en gras mathématique (« 𝐜𝐡𝐚𝐭 »), pleine chasse, en exposant, chiffres romains,
     * lettres régionales (« 🇨 ») : sinon le dessinateur pourrait écrire le mot.
     */
    public static boolean reaction(String message) {
        String s = message.strip();
        if (s.isEmpty() || s.codePointCount(0, s.length()) > 16) {
            return false;
        }
        if (s.equals("<3") || s.equals("</3")) {
            return true; // un cœur
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFKD);
        for (int i = 0; i < n.length(); ) {
            int c = n.codePointAt(i);
            i += Character.charCount(c);
            int type = Character.getType(c);
            Character.UnicodeBlock bloc = Character.UnicodeBlock.of(c);
            if (Character.isLetterOrDigit(c) || type == Character.LETTER_NUMBER || type == Character.OTHER_NUMBER
                    || bloc == Character.UnicodeBlock.ENCLOSED_ALPHANUMERICS
                    || bloc == Character.UnicodeBlock.ENCLOSED_ALPHANUMERIC_SUPPLEMENT
                    || bloc == Character.UnicodeBlock.LETTERLIKE_SYMBOLS) {
                return false;
            }
        }
        return true;
    }
}
