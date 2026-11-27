package fr.leqg.social;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Filtre d'insultes du chat (logique pure, sans Bukkit).
 *
 * <p><b>THREAD-SAFE</b> : immuable après construction (utilisé depuis le thread du chat asynchrone).</p>
 *
 * <h2>Normalisation (texte ET liste de mots)</h2>
 * <ol>
 *   <li>minuscules, accents retirés (é→e, ç→c, œ→oe…) ;</li>
 *   <li>leetspeak : 0→o 1→i (et aussi 1→l, testé en seconde passe) 3→e 4→a 5→s 7→t @→a $→s €→e ;</li>
 *   <li>séparateurs {@code . _ - · ~} et caractères invisibles retirés À L'INTÉRIEUR d'un mot
 *       (« p.u.t.e » = « pute ») ; le mot est aussi testé morceau par morceau (« fils-de-pute ») ;</li>
 *   <li>lettres répétées réduites (« connnnaaard » = « conard » = « connard ») ;</li>
 *   <li>lettres isolées séparées par des espaces recollées (« c o n n a r d », au moins 3 lettres).</li>
 * </ol>
 *
 * <h2>Comparaison</h2>
 * <ul>
 *   <li>par <b>mot entier</b> : « con » ne touche pas « contre », « conseil », « bascon », « déconner » ;
 *       un « s » final est toléré (pluriel : « cons », « putes ») ;</li>
 *   <li>une entrée terminée par {@code *} est un <b>début de mot</b> : « encul* » = enculé, enculer… ;</li>
 *   <li>une entrée de plusieurs mots est une <b>expression</b> (« fils de pute ») : les mots doivent se suivre,
 *       séparés seulement par des espaces, apostrophes ou séparateurs (pas de virgule entre eux) ;</li>
 *   <li><b>mots autorisés</b> : vérifiés AVANT la réduction des lettres répétées, pour lever les collisions
 *       (« cône » donne « cone », comme « conne » une fois réduit : « cône » est donc autorisé, « conne » non).</li>
 * </ul>
 */
public final class InsultFilter {

    /** Un mot ou une expression interdits trouvés : caractères [start, end[ du texte d'origine. */
    public record Match(int start, int end, String entry) {
    }

    /** Résultat d'une analyse. */
    public record Result(String text, List<Match> matches) {

        public boolean found() {
            return !matches.isEmpty();
        }

        /** Entrées de la liste reconnues (sans doublon, dans l'ordre du texte). */
        public List<String> entries() {
            Set<String> set = new LinkedHashSet<>();
            for (Match m : matches) {
                set.add(m.entry());
            }
            return List.copyOf(set);
        }

        /** Texte où chaque passage interdit est remplacé par {@code replacement} (« *** » si vide). */
        public String censor(String replacement) {
            if (matches.isEmpty()) {
                return text;
            }
            String rep = replacement == null || replacement.isEmpty() ? "***" : replacement;
            StringBuilder out = new StringBuilder(text.length());
            int pos = 0;
            for (int[] span : mergedSpans()) {
                out.append(text, pos, span[0]).append(rep);
                pos = span[1];
            }
            out.append(text, pos, text.length());
            return out.toString();
        }

        /** Passages interdits fusionnés (triés, sans chevauchement). */
        public List<int[]> mergedSpans() {
            List<Match> sorted = new ArrayList<>(matches);
            sorted.sort(Comparator.comparingInt(Match::start).thenComparingInt(Match::end));
            List<int[]> spans = new ArrayList<>();
            for (Match m : sorted) {
                if (!spans.isEmpty() && m.start() < spans.getLast()[1]) {
                    spans.getLast()[1] = Math.max(spans.getLast()[1], m.end());
                } else {
                    spans.add(new int[]{m.start(), m.end()});
                }
            }
            return spans;
        }
    }

    private enum Kind { WORD, SEP, SPACE, APOS, OTHER }

    /** Un caractère (point de code) du texte d'origine, classé et normalisé. */
    private record Unit(Kind kind, String norm, int start, int end) {
    }

    /** Morceau de mot (entre deux séparateurs) ; {@code word} = indice du mot qui le contient. */
    private record Part(String norm, int start, int end, int word, int firstUnit, int lastUnit) {
    }

    /** Mot brut du texte : morceaux [first, last]. */
    private record RawWord(int first, int last) {
    }

    /** Entrée de la liste : suite de mots normalisés et réduits ; prefix[i] = « commence par ». */
    private record Entry(String[] words, boolean[] prefix, String label) {
    }

    private final Map<String, String> words = new HashMap<>();
    private final List<Entry> prefixes = new ArrayList<>();
    private final List<Entry> expressions = new ArrayList<>();
    private final Set<String> allowed = new HashSet<>();
    private final List<String> invalid = new ArrayList<>();
    private final int size;

    private InsultFilter(Collection<String> entries, Collection<String> allowedWords) {
        int count = 0;
        for (String raw : entries == null ? List.<String>of() : entries) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            Entry e = parseEntry(raw.trim());
            if (e == null) {
                invalid.add(raw);
                continue;
            }
            count++;
            if (e.words().length == 1) {
                if (e.prefix()[0]) {
                    prefixes.add(e);
                } else {
                    words.putIfAbsent(e.words()[0], e.label());
                }
            } else {
                expressions.add(e);
            }
        }
        for (String raw : allowedWords == null ? List.<String>of() : allowedWords) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String n = normalizePlain(raw.trim(), false);
            if (!n.isEmpty()) {
                allowed.add(n);
            }
        }
        this.size = count;
    }

    /**
     * @param entries      mots / expressions interdits (syntaxe : voir la javadoc de la classe)
     * @param allowedWords mots toujours autorisés (comparés avant réduction des lettres répétées)
     */
    public static InsultFilter of(Collection<String> entries, Collection<String> allowedWords) {
        return new InsultFilter(entries, allowedWords);
    }

    /** Filtre vide (ne trouve jamais rien). */
    public static InsultFilter empty() {
        return new InsultFilter(List.of(), List.of());
    }

    /** Nombre d'entrées valides. */
    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    /** Entrées ignorées car vides après normalisation (pour le diagnostic). */
    public List<String> invalidEntries() {
        return List.copyOf(invalid);
    }

    /** Analyse un texte. Jamais null. */
    public Result check(String text) {
        String t = text == null ? "" : text;
        if (t.isEmpty() || size == 0) {
            return new Result(t, List.of());
        }
        List<Match> found = new ArrayList<>();
        scan(t, false, found);
        if (t.indexOf('1') >= 0) {
            scan(t, true, found); // seconde lecture du leetspeak : 1 → l (« sa1ope »)
        }
        // dédoublonnage (même passage trouvé plusieurs fois)
        List<Match> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        found.sort(Comparator.comparingInt(Match::start).thenComparingInt(Match::end));
        for (Match m : found) {
            if (seen.add(m.start() + ":" + m.end() + ":" + m.entry())) {
                unique.add(m);
            }
        }
        return new Result(t, List.copyOf(unique));
    }

    /** Raccourci : texte censuré (ou inchangé). */
    public String censor(String text, String replacement) {
        return check(text).censor(replacement);
    }

    // ════════════════════════════════════════════════════════════
    //  Analyse
    // ════════════════════════════════════════════════════════════

    private void scan(String text, boolean oneIsL, List<Match> out) {
        List<Unit> units = units(text, oneIsL);
        List<Part> parts = new ArrayList<>();
        List<RawWord> rawWords = new ArrayList<>();
        int n = units.size();
        int i = 0;
        while (i < n) {
            if (units.get(i).kind() != Kind.WORD) {
                i++;
                continue;
            }
            int first = parts.size();
            while (true) {
                int ps = i;
                StringBuilder sb = new StringBuilder();
                while (i < n && units.get(i).kind() == Kind.WORD) {
                    sb.append(units.get(i).norm());
                    i++;
                }
                parts.add(new Part(sb.toString(), units.get(ps).start(), units.get(i - 1).end(), rawWords.size(), ps, i - 1));
                int j = i;
                while (j < n && units.get(j).kind() == Kind.SEP) {
                    j++;
                }
                if (j > i && j < n && units.get(j).kind() == Kind.WORD) {
                    i = j; // séparateur à l'intérieur du mot : on continue le même mot
                } else {
                    break;
                }
            }
            rawWords.add(new RawWord(first, parts.size() - 1));
        }

        // 1) mots simples : le mot entier (morceaux recollés) puis chaque morceau
        for (RawWord w : rawWords) {
            Part a = parts.get(w.first());
            Part b = parts.get(w.last());
            if (w.first() == w.last()) {
                checkWord(a.norm(), a.start(), a.end(), out);
                continue;
            }
            StringBuilder joined = new StringBuilder();
            for (int k = w.first(); k <= w.last(); k++) {
                joined.append(parts.get(k).norm());
            }
            checkWord(joined.toString(), a.start(), b.end(), out);
            for (int k = w.first(); k <= w.last(); k++) {
                Part p = parts.get(k);
                checkWord(p.norm(), p.start(), p.end(), out);
            }
        }

        // 2) lettres isolées séparées par des espaces : « c o n n a r d », « f d p » (au moins 3 lettres)
        int k0 = 0;
        while (k0 < rawWords.size()) {
            if (!isSingleLetter(parts, rawWords.get(k0))) {
                k0++;
                continue;
            }
            int end = k0;
            while (end + 1 < rawWords.size() && isSingleLetter(parts, rawWords.get(end + 1))
                    && onlySpaces(units, parts.get(rawWords.get(end).first()).lastUnit(),
                    parts.get(rawWords.get(end + 1).first()).firstUnit())) {
                end++;
            }
            if (end - k0 + 1 >= 3) {
                StringBuilder sb = new StringBuilder();
                for (int r = k0; r <= end; r++) {
                    sb.append(parts.get(rawWords.get(r).first()).norm());
                }
                checkWord(sb.toString(), parts.get(rawWords.get(k0).first()).start(),
                        parts.get(rawWords.get(end).first()).end(), out);
            }
            k0 = end + 1;
        }

        // 3) expressions (plusieurs mots qui se suivent)
        if (!expressions.isEmpty() && parts.size() > 1) {
            boolean[] gapOk = new boolean[parts.size()];
            for (int k = 0; k + 1 < parts.size(); k++) {
                Part p = parts.get(k);
                Part q = parts.get(k + 1);
                gapOk[k] = p.word() == q.word() || gapAllowed(units, p.lastUnit(), q.firstUnit());
            }
            for (Entry e : expressions) {
                int len = e.words().length;
                for (int s = 0; s + len <= parts.size(); s++) {
                    boolean ok = true;
                    for (int t = 0; t < len && ok; t++) {
                        if (t > 0 && !gapOk[s + t - 1]) {
                            ok = false;
                        } else if (!wordMatches(parts.get(s + t).norm(), e.words()[t], e.prefix()[t])) {
                            ok = false;
                        }
                    }
                    if (ok) {
                        out.add(new Match(parts.get(s).start(), parts.get(s + len - 1).end(), e.label()));
                    }
                }
            }
        }
    }

    private static boolean isSingleLetter(List<Part> parts, RawWord w) {
        return w.first() == w.last() && parts.get(w.first()).norm().length() == 1;
    }

    /** true si les unités strictement entre a et b ne sont que des espaces (au moins une). */
    private static boolean onlySpaces(List<Unit> units, int a, int b) {
        if (b - a < 2) {
            return false;
        }
        for (int u = a + 1; u < b; u++) {
            if (units.get(u).kind() != Kind.SPACE) {
                return false;
            }
        }
        return true;
    }

    /** Entre deux mots d'une expression : seulement espaces, séparateurs ou apostrophes. */
    private static boolean gapAllowed(List<Unit> units, int a, int b) {
        for (int u = a + 1; u < b; u++) {
            Kind k = units.get(u).kind();
            if (k != Kind.SPACE && k != Kind.SEP && k != Kind.APOS) {
                return false;
            }
        }
        return true;
    }

    private void checkWord(String norm, int start, int end, List<Match> out) {
        if (norm.isEmpty() || isAllowed(norm)) {
            return;
        }
        String col = collapse(norm);
        String label = words.get(col);
        if (label == null && col.length() > 1 && col.charAt(col.length() - 1) == 's') {
            label = words.get(col.substring(0, col.length() - 1)); // pluriel
        }
        if (label == null) {
            for (Entry p : prefixes) {
                if (col.startsWith(p.words()[0])) {
                    label = p.label();
                    break;
                }
            }
        }
        if (label != null) {
            out.add(new Match(start, end, label));
        }
    }

    private boolean isAllowed(String norm) {
        if (allowed.isEmpty()) {
            return false;
        }
        return allowed.contains(norm)
                || (norm.length() > 1 && norm.endsWith("s") && allowed.contains(norm.substring(0, norm.length() - 1)));
    }

    private static boolean wordMatches(String norm, String word, boolean prefix) {
        String col = collapse(norm);
        if (prefix) {
            return col.startsWith(word);
        }
        if (col.equals(word)) {
            return true;
        }
        return col.length() == word.length() + 1 && col.endsWith("s") && col.startsWith(word);
    }

    // ════════════════════════════════════════════════════════════
    //  Normalisation
    // ════════════════════════════════════════════════════════════

    private static Entry parseEntry(String raw) {
        List<String> ws = new ArrayList<>();
        List<Boolean> px = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean star = false;
        int i = 0;
        while (i < raw.length()) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '*') {
                star = !cur.isEmpty(); // « encul* » : début de mot (seulement en fin de mot)
                continue;
            }
            String norm = normalizeCodePoint(cp, false);
            boolean wordChar = !isSeparator(cp) && !isApostrophe(cp) && !Character.isWhitespace(cp)
                    && !Character.isSpaceChar(cp) && !norm.isEmpty() && isWordString(norm);
            if (wordChar && !star) {
                cur.append(norm);
                continue;
            }
            if (!cur.isEmpty()) {
                ws.add(collapse(cur.toString()));
                px.add(star);
            }
            cur.setLength(0);
            star = false;
            if (wordChar) {
                cur.append(norm); // lettre après un « * » au milieu : nouveau mot
            }
        }
        if (!cur.isEmpty()) {
            ws.add(collapse(cur.toString()));
            px.add(star);
        }
        if (ws.isEmpty()) {
            return null;
        }
        boolean[] prefix = new boolean[px.size()];
        for (int k = 0; k < prefix.length; k++) {
            prefix[k] = px.get(k);
        }
        return new Entry(ws.toArray(String[]::new), prefix, raw);
    }

    /** Normalisation simple d'un texte (sans réduction des lettres répétées) : sert aux mots autorisés et aux tests. */
    public static String normalizePlain(String text, boolean oneIsL) {
        StringBuilder sb = new StringBuilder();
        for (Unit u : units(text, oneIsL)) {
            if (u.kind() == Kind.WORD) {
                sb.append(u.norm());
            } else if (u.kind() != Kind.SEP && !sb.isEmpty() && sb.charAt(sb.length() - 1) != ' ') {
                sb.append(' '); // espace, apostrophe, ponctuation : séparent les mots
            }
        }
        return sb.toString().strip();
    }

    /** Réduit les lettres répétées : « coonnnard » → « conard ». */
    public static String collapse(String s) {
        StringBuilder b = new StringBuilder(s.length());
        char prev = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != prev) {
                b.append(c);
                prev = c;
            }
        }
        return b.toString();
    }

    private static List<Unit> units(String text, boolean oneIsL) {
        List<Unit> out = new ArrayList<>(text.length());
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            int len = Character.charCount(cp);
            Kind kind;
            String norm = "";
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                kind = Kind.SPACE;
            } else if (isSeparator(cp)) {
                kind = Kind.SEP;
            } else if (isApostrophe(cp)) {
                kind = Kind.APOS;
            } else {
                norm = normalizeCodePoint(cp, oneIsL);
                if (norm.isEmpty()) {
                    kind = Kind.SEP; // accent isolé, caractère invisible… : ignoré à l'intérieur d'un mot
                } else {
                    kind = isWordString(norm) ? Kind.WORD : Kind.OTHER;
                }
            }
            out.add(new Unit(kind, norm, i, i + len));
            i += len;
        }
        return out;
    }

    private static boolean isWordString(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isLetterOrDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSeparator(int cp) {
        return switch (cp) {
            case '.', '_', '-', '·', '•', '~', '‐', '‑', '–', '—' -> true;
            default -> Character.getType(cp) == Character.FORMAT; // espaces de largeur nulle, trait d'union conditionnel…
        };
    }

    private static boolean isApostrophe(int cp) {
        return cp == '\'' || cp == '’' || cp == '‘' || cp == '`' || cp == '´' || cp == 'ʼ';
    }

    /** Un point de code → minuscules sans accents, leetspeak converti ("" si rien à garder). */
    static String normalizeCodePoint(int cp, boolean oneIsL) {
        switch (cp) {
            case '0': return "o";
            case '1': return oneIsL ? "l" : "i";
            case '3': return "e";
            case '4': return "a";
            case '5': return "s";
            case '7': return "t";
            case '@': return "a";
            case '$': return "s";
            case '€': return "e";
            default: break;
        }
        int lower = Character.toLowerCase(cp);
        switch (lower) {
            case 'œ': return "oe";
            case 'æ': return "ae";
            case 'ß': return "ss";
            default: break;
        }
        if (lower < 0x80) {
            return String.valueOf((char) lower); // ASCII : rien à décomposer
        }
        // NFKD : retire les accents ET ramène les lettres « stylisées » (ｃｏｎ pleine chasse, 𝐜𝐨𝐧, ⓒ…) à l'ASCII
        String decomposed = Normalizer.normalize(new String(Character.toChars(lower)), Normalizer.Form.NFKD);
        StringBuilder sb = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char c = decomposed.charAt(i);
            int type = Character.getType(c);
            if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK) {
                continue;
            }
            sb.append(c);
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }
}
