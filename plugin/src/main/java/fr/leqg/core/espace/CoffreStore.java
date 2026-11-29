package fr.leqg.core.espace;

import fr.leqg.core.espace.CoffreCodec.EtatCoffre;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Les coffres de survie sur le disque, hors de data.yml (lisibles même en mode sécurité), dans
 * {@code plugins/LEQG/minijeux/coffres/} :
 * <ul>
 *   <li>{@code <uuid>.json} : le coffre en cours (un par joueur) ;</li>
 *   <li>{@code secours/<uuid>.json} : sa seconde copie, écrite juste après ;</li>
 *   <li>{@code archives/<uuid>/<session>.json} : les coffres rendus, gardés {@value #JOURS_ARCHIVES} jours (et au
 *       moins les {@value #ARCHIVES_GARDEES} derniers de chaque joueur, et jamais un coffre encore désigné par un
 *       marqueur) ;</li>
 *   <li>{@code orphelins/<uuid>/<session>.json} : les coffres jamais appliqués, jamais supprimés : l'admin décide
 *       ({@code /leqg coffre}) ;</li>
 *   <li>{@code journal.log} : une ligne par passage.</li>
 * </ul>
 *
 * <p>Écriture durable : fichier temporaire, écriture forcée sur le disque, déplacement atomique, puis la seconde copie
 * de la même façon, puis relecture des deux et comparaison avec ce qui devait être écrit. Le moindre échec annule le
 * départ (rien n'a encore changé pour le joueur). Thread principal ; les accès disque passent par {@link Disque}
 * (remplaçable dans les tests, pour simuler une panne à chaque étape).</p>
 */
public final class CoffreStore {

    static final int JOURS_ARCHIVES = 30;
    static final int ARCHIVES_GARDEES = 5;
    /** En dessous, plus aucun départ (on ne prend pas le risque d'un coffre à moitié écrit). */
    static final long ESPACE_MINIMUM = 50L * 1024 * 1024;
    private static final Pattern UUID_FILE = Pattern.compile("^[0-9a-fA-F-]{36}\\.json$");
    private static final DateTimeFormatter JOURNAL_TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Accès au disque (vrai disque, ou faux disque des tests). */
    public interface Disque {
        /** Contenu du fichier ; {@link NoSuchFileException} s'il n'existe pas. */
        byte[] lire(Path p) throws IOException;

        boolean existe(Path p);

        /** Écrit de façon durable (temporaire, écriture forcée, déplacement atomique). */
        void ecrireDurable(Path p, byte[] data) throws IOException;

        void supprimer(Path p) throws IOException;

        /** Fichiers (pas les dossiers) directement dans {@code dir} ; vide si le dossier n'existe pas. */
        List<Path> fichiers(Path dir) throws IOException;

        /** Sous-dossiers directs de {@code dir} ; vide s'il n'existe pas. */
        List<Path> dossiers(Path dir) throws IOException;

        long dateModif(Path p) throws IOException;

        /** Espace libre (octets) du disque de {@code dir}, -1 si inconnu. */
        long espaceLibre(Path dir);

        /** true si l'on peut écrire dans {@code dir} (créé au besoin). */
        boolean inscriptible(Path dir);

        void ajouterLigne(Path p, String ligne) throws IOException;
    }

    /** Le vrai disque. */
    public static final class DisqueReel implements Disque {

        @Override
        public byte[] lire(Path p) throws IOException {
            return Files.readAllBytes(p);
        }

        @Override
        public boolean existe(Path p) {
            return Files.isRegularFile(p);
        }

        @Override
        public void ecrireDurable(Path p, byte[] data) throws IOException {
            Path dir = p.toAbsolutePath().getParent();
            Files.createDirectories(dir);
            Path tmp = dir.resolve(p.getFileName() + ".tmp");
            try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buf = ByteBuffer.wrap(data);
                while (buf.hasRemaining()) {
                    ch.write(buf);
                }
                ch.force(true);
            }
            try {
                Files.move(tmp, p, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
            }
            try (FileChannel d = FileChannel.open(dir, StandardOpenOption.READ)) {
                d.force(true); // le renommage aussi est sur le disque (Linux)
            } catch (IOException | RuntimeException ignored) {
                // pas possible sur tous les systèmes : le fichier lui-même est déjà forcé
            }
        }

        @Override
        public void supprimer(Path p) throws IOException {
            Files.deleteIfExists(p);
        }

        @Override
        public List<Path> fichiers(Path dir) throws IOException {
            return list(dir, false);
        }

        @Override
        public List<Path> dossiers(Path dir) throws IOException {
            return list(dir, true);
        }

        private static List<Path> list(Path dir, boolean dirs) throws IOException {
            if (!Files.isDirectory(dir)) {
                return List.of();
            }
            List<Path> out = new ArrayList<>();
            try (DirectoryStream<Path> s = Files.newDirectoryStream(dir)) {
                for (Path p : s) {
                    if (dirs ? Files.isDirectory(p) : Files.isRegularFile(p)) {
                        out.add(p);
                    }
                }
            }
            out.sort(Comparator.comparing(Path::toString));
            return out;
        }

        @Override
        public long dateModif(Path p) throws IOException {
            return Files.getLastModifiedTime(p).toMillis();
        }

        @Override
        public long espaceLibre(Path dir) {
            try {
                Files.createDirectories(dir);
                return Files.getFileStore(dir).getUsableSpace();
            } catch (IOException | RuntimeException e) {
                return -1;
            }
        }

        @Override
        public boolean inscriptible(Path dir) {
            try {
                Files.createDirectories(dir);
                return Files.isWritable(dir);
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }

        @Override
        public void ajouterLigne(Path p, String ligne) throws IOException {
            Files.createDirectories(p.toAbsolutePath().getParent());
            Files.writeString(p, ligne + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }

    /** Résumé d'un coffre en cours (lu au démarrage, gardé en mémoire : l'événement de connexion asynchrone le lit). */
    public record EnAttente(String session, String nom, CoffreSurvie.Lieu lieu, long creeLe) {
    }

    /** Où un coffre a été trouvé. */
    public enum Ou { EN_COURS, SECOURS, ARCHIVE, ORPHELIN }

    /** Résultat d'une recherche de coffre. */
    public sealed interface Recherche permits Trouve, Illisible, Absent {
    }

    /** Trouvé et lisible. {@code notes} : réparations faites (copie principale abîmée remplacée…). */
    public record Trouve(CoffreCodec.Ok lu, Ou ou, Path fichier, List<String> notes) implements Recherche {
        public CoffreSurvie coffre() {
            return lu.coffre();
        }
    }

    /** Il existe, mais aucune copie n'est lisible (les fichiers sont gardés tels quels). */
    public record Illisible(String detail) implements Recherche {
    }

    public record Absent() implements Recherche {
    }

    /** Un fichier de coffre d'un joueur (pour /leqg coffre liste). */
    public record Fichier(Ou ou, String session, Path chemin, @Nullable CoffreCodec.Lecture lecture) {
    }

    /** Échec d'écriture d'un coffre : le départ est annulé, rien n'a changé pour le joueur. */
    public static final class EchecCoffre extends Exception {
        public EchecCoffre(String message, @Nullable Throwable cause) {
            super(message, cause);
        }
    }

    private final Path base;
    private final Disque disque;
    private final LongSupplier horloge;
    private final Map<UUID, EnAttente> enAttente = new ConcurrentHashMap<>();
    /** Coffres en cours illisibles trouvés au démarrage (joueur → détail), pour le diagnostic. */
    private final Map<UUID, String> illisibles = new ConcurrentHashMap<>();
    private final List<String> notesChargement = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile String derniereErreur;
    private volatile long derniereEcritureMicros;

    private static final DateTimeFormatter SESSION_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** Un nouvel identifiant de session : « 20261129-103000-a1b2c3 » (date, puis 6 chiffres hexadécimaux au hasard). */
    public static String nouvelleSession() {
        byte[] r = new byte[3];
        java.util.concurrent.ThreadLocalRandom.current().nextBytes(r);
        return LocalDateTime.now().format(SESSION_TS) + "-" + java.util.HexFormat.of().formatHex(r);
    }

    public CoffreStore(Path base, Disque disque, LongSupplier horloge) {
        this.base = base;
        this.disque = disque;
        this.horloge = horloge;
    }

    public Path base() {
        return base;
    }

    Path enCours(UUID id) {
        return base.resolve(id + ".json");
    }

    Path secours(UUID id) {
        return base.resolve("secours").resolve(id + ".json");
    }

    Path archive(UUID id, String session) {
        return base.resolve("archives").resolve(id.toString()).resolve(session + ".json");
    }

    Path orphelin(UUID id, String session) {
        return base.resolve("orphelins").resolve(id.toString()).resolve(session + ".json");
    }

    Path journalFile() {
        return base.resolve("journal.log");
    }

    // ════════════════════════════════════════════════════════════
    //  Index des coffres en cours
    // ════════════════════════════════════════════════════════════

    /** Lit l'en-tête de chaque coffre en cours (démarrage). Ne lève jamais d'exception. */
    public void charger() {
        enAttente.clear();
        illisibles.clear();
        notesChargement.clear();
        List<Path> files;
        try {
            files = disque.fichiers(base);
        } catch (IOException e) {
            derniereErreur = "dossier des coffres illisible : " + e.getMessage();
            return;
        }
        for (Path f : files) {
            String name = f.getFileName().toString();
            if (!UUID_FILE.matcher(name).matches()) {
                continue;
            }
            UUID id;
            try {
                id = UUID.fromString(name.substring(0, name.length() - 5));
            } catch (IllegalArgumentException e) {
                continue;
            }
            Recherche r = lireEnCours(id);
            if (r instanceof Trouve t) {
                enAttente.put(id, resume(t.lu()));
                for (String note : t.notes()) {
                    notesChargement.add(t.coffre().meta().nom() + " (" + id + ") : " + note);
                }
            } else if (r instanceof Illisible i) {
                illisibles.put(id, i.detail());
            }
        }
    }

    private static EnAttente resume(CoffreCodec.Ok lu) {
        CoffreSurvie c = lu.coffre();
        return new EnAttente(c.session(), c.meta().nom(), c.lieu(), c.meta().creeLe());
    }

    /** Coffres en cours (joueur → résumé). Lisible depuis n'importe quel thread. */
    public Map<UUID, EnAttente> enAttente() {
        return enAttente;
    }

    public @Nullable EnAttente enAttente(UUID id) {
        return enAttente.get(id);
    }

    /** Coffres en cours illisibles trouvés au démarrage (joueur → détail). */
    public Map<UUID, String> illisibles() {
        return Map.copyOf(illisibles);
    }

    /** Réparations faites au chargement (copie principale abîmée remplacée par la seconde…). */
    public List<String> notesChargement() {
        return List.copyOf(notesChargement);
    }

    // ════════════════════════════════════════════════════════════
    //  Écriture
    // ════════════════════════════════════════════════════════════

    /**
     * Écrit le coffre en cours d'un joueur, durablement, avec sa seconde copie, puis relit les deux et les compare.
     * En cas d'échec, ce qui a pu être écrit est rangé dans les archives (« abandonné ») et une {@link EchecCoffre}
     * explique pourquoi : le départ doit alors être annulé.
     */
    public void ecrire(CoffreSurvie c) throws EchecCoffre {
        long t0 = System.nanoTime();
        UUID id = c.joueur();
        byte[] data = CoffreCodec.encode(c, EtatCoffre.EN_COURS);
        boolean primaryWritten = false;
        try {
            if (disque.existe(enCours(id))) {
                throw new EchecCoffre("un coffre est déjà en cours pour ce joueur", null);
            }
            disque.ecrireDurable(enCours(id), data);
            primaryWritten = true;
            disque.ecrireDurable(secours(id), data);
            verifier(enCours(id), data, c);
            verifier(secours(id), data, c);
        } catch (IOException | RuntimeException e) {
            derniereErreur = e.getClass().getSimpleName() + " : " + e.getMessage();
            if (primaryWritten) {
                abandonnerSansErreur(id, c, data);
            }
            throw new EchecCoffre("écriture du coffre impossible (" + derniereErreur + ")", e);
        } catch (EchecCoffre e) {
            derniereErreur = e.getMessage();
            if (primaryWritten) {
                abandonnerSansErreur(id, c, data);
            }
            throw e;
        }
        enAttente.put(id, new EnAttente(c.session(), c.meta().nom(), c.lieu(), c.meta().creeLe()));
        illisibles.remove(id);
        derniereErreur = null;
        derniereEcritureMicros = (System.nanoTime() - t0) / 1000;
    }

    /** Relit un fichier et vérifie qu'il redonne exactement le coffre écrit. */
    private void verifier(Path p, byte[] attendu, CoffreSurvie c) throws IOException, EchecCoffre {
        byte[] relu = disque.lire(p);
        if (!Arrays.equals(relu, attendu)) {
            throw new EchecCoffre("relecture de " + base.relativize(p) + " : contenu différent de ce qui a été écrit", null);
        }
        if (!(CoffreCodec.decode(relu) instanceof CoffreCodec.Ok ok) || !ok.coffre().equals(c)) {
            throw new EchecCoffre("relecture de " + base.relativize(p) + " : le coffre relu n'est pas le même", null);
        }
    }

    /** Range dans les archives un coffre dont le départ a échoué (jamais supprimé). */
    private void abandonnerSansErreur(UUID id, CoffreSurvie c, byte[] data) {
        try {
            disque.ecrireDurable(archive(id, c.session()), CoffreCodec.encode(c, EtatCoffre.ABANDONNE));
            disque.supprimer(secours(id));
            disque.supprimer(enCours(id));
        } catch (IOException | RuntimeException e) {
            // il reste en cours sans marqueur : il deviendra orphelin à la prochaine connexion (rien n'est perdu)
        }
        enAttente.remove(id);
    }

    // ════════════════════════════════════════════════════════════
    //  Lecture
    // ════════════════════════════════════════════════════════════

    /**
     * Le coffre en cours d'un joueur : la copie principale, sinon la seconde copie (la principale abîmée est alors
     * réécrite depuis elle). Les deux abîmées : {@link Illisible}, fichiers gardés tels quels.
     */
    public Recherche lireEnCours(UUID id) {
        Path main = enCours(id);
        Path copy = secours(id);
        boolean mainExists = disque.existe(main);
        boolean copyExists = disque.existe(copy);
        if (!mainExists && !copyExists) {
            return new Absent();
        }
        String mainProblem = null;
        if (mainExists) {
            CoffreCodec.Lecture l = lireFichier(main);
            if (l instanceof CoffreCodec.Ok ok && ok.coffre().joueur().equals(id)) {
                return new Trouve(ok, Ou.EN_COURS, main, List.of());
            }
            mainProblem = l instanceof CoffreCodec.Echec e ? e.probleme() + " (" + e.detail() + ")" : "autre joueur";
        }
        if (copyExists) {
            CoffreCodec.Lecture l = lireFichier(copy);
            if (l instanceof CoffreCodec.Ok ok && ok.coffre().joueur().equals(id)) {
                List<String> notes = new ArrayList<>();
                notes.add(mainExists ? "copie principale abîmée (" + mainProblem + ") : seconde copie utilisée"
                        : "copie principale absente : seconde copie utilisée");
                try {
                    if (mainExists) {
                        // l'abîmée est gardée à côté, pour l'admin
                        disque.ecrireDurable(base.resolve("abimes").resolve(id + "-" + horloge.getAsLong() + ".json"),
                                safeRead(main));
                    }
                    disque.ecrireDurable(main, disque.lire(copy));
                    notes.add("copie principale réécrite depuis la seconde");
                } catch (IOException | RuntimeException e) {
                    notes.add("copie principale non réécrite : " + e.getMessage());
                }
                return new Trouve(ok, Ou.SECOURS, copy, List.copyOf(notes));
            }
            String copyProblem = l instanceof CoffreCodec.Echec e ? e.probleme() + " (" + e.detail() + ")" : "autre joueur";
            return new Illisible("copie principale : " + (mainExists ? mainProblem : "absente") + " ; seconde copie : "
                    + copyProblem);
        }
        return new Illisible("copie principale : " + mainProblem + " ; seconde copie : absente");
    }

    private byte[] safeRead(Path p) {
        try {
            return disque.lire(p);
        } catch (IOException | RuntimeException e) {
            return new byte[0];
        }
    }

    /**
     * Le coffre d'une session précise d'un joueur : le coffre en cours s'il est de cette session, sinon les archives,
     * sinon les orphelins.
     */
    public Recherche chercher(UUID id, String session) {
        Recherche cur = lireEnCours(id);
        if (cur instanceof Trouve t && t.coffre().session().equals(session)) {
            return cur;
        }
        String illisible = cur instanceof Illisible i ? i.detail() : null;
        for (Ou ou : List.of(Ou.ARCHIVE, Ou.ORPHELIN)) {
            Path p = ou == Ou.ARCHIVE ? archive(id, session) : orphelin(id, session);
            if (!disque.existe(p)) {
                continue;
            }
            CoffreCodec.Lecture l = lireFichier(p);
            if (l instanceof CoffreCodec.Ok ok && ok.coffre().joueur().equals(id) && ok.coffre().session().equals(session)) {
                return new Trouve(ok, ou, p, List.of());
            }
            illisible = (illisible == null ? "" : illisible + " ; ") + base.relativize(p) + " : "
                    + (l instanceof CoffreCodec.Echec e ? e.probleme() + " (" + e.detail() + ")" : "autre coffre");
        }
        return illisible != null ? new Illisible(illisible) : new Absent();
    }

    private CoffreCodec.Lecture lireFichier(Path p) {
        try {
            return CoffreCodec.decode(disque.lire(p));
        } catch (IOException | RuntimeException e) {
            return new CoffreCodec.Echec(CoffreCodec.Probleme.ILLISIBLE, "lecture impossible : " + e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Rangement
    // ════════════════════════════════════════════════════════════

    /**
     * Range le coffre en cours de cette session dans les archives ({@code etat} RENDU ou ABANDONNE) ou les orphelins
     * (ORPHELIN), puis retire le coffre en cours et sa seconde copie. Recommencer ne fait rien de plus (déjà rangé).
     *
     * @return true si le coffre est rangé (ou l'était déjà)
     */
    public boolean ranger(UUID id, String session, EtatCoffre etat) throws IOException {
        Path dest = etat == EtatCoffre.ORPHELIN ? orphelin(id, session) : archive(id, session);
        Recherche cur = lireEnCours(id);
        if (cur instanceof Trouve t && t.coffre().session().equals(session)) {
            disque.ecrireDurable(dest, CoffreCodec.avecEtat(t.lu(), etat));
            verifierRange(dest, t.coffre());
            disque.supprimer(secours(id));
            disque.supprimer(enCours(id));
            enAttente.remove(id);
            illisibles.remove(id);
            return true;
        }
        if (disque.existe(dest)) {
            // déjà rangé (rangement interrompu juste avant la suppression, ou fait deux fois)
            if (cur instanceof Absent) {
                enAttente.remove(id);
            }
            return true;
        }
        return false;
    }

    private void verifierRange(Path dest, CoffreSurvie c) throws IOException {
        CoffreCodec.Lecture l = CoffreCodec.decode(disque.lire(dest));
        if (!(l instanceof CoffreCodec.Ok ok) || !ok.coffre().equals(c)) {
            throw new IOException("relecture de " + base.relativize(dest) + " : coffre différent");
        }
    }

    /**
     * Range un coffre en cours ILLISIBLE (et sa seconde copie) dans {@code abimes/}, une fois que l'admin a tranché
     * (« rendre » un autre coffre, « liberer ») : les fichiers sont gardés, mais ne bloquent plus le joueur. Un coffre en
     * cours lisible n'est jamais déplacé ici.
     *
     * @return true si quelque chose a été déplacé
     */
    public boolean mettreDeCoteIllisible(UUID id) throws IOException {
        if (lireEnCours(id) instanceof Trouve) {
            return false;
        }
        boolean moved = false;
        long now = horloge.getAsLong();
        for (Path p : List.of(enCours(id), secours(id))) {
            if (disque.existe(p)) {
                String suffix = p.equals(enCours(id)) ? "" : "-secours";
                disque.ecrireDurable(base.resolve("abimes").resolve(id + "-" + now + suffix + ".json"), disque.lire(p));
                disque.supprimer(p);
                moved = true;
            }
        }
        illisibles.remove(id);
        enAttente.remove(id);
        return moved;
    }

    /**
     * Fait un coffre d'archive ou d'orphelin le coffre en cours (« /leqg coffre rendre » d'un joueur hors ligne,
     * remis à sa prochaine connexion). Le fichier d'origine est gardé.
     */
    public void remettreEnCours(Trouve t) throws IOException, EchecCoffre {
        UUID id = t.coffre().joueur();
        if (disque.existe(enCours(id))) {
            throw new EchecCoffre("un autre coffre est déjà en cours pour ce joueur", null);
        }
        byte[] data = CoffreCodec.avecEtat(t.lu(), EtatCoffre.EN_COURS);
        disque.ecrireDurable(enCours(id), data);
        disque.ecrireDurable(secours(id), data);
        enAttente.put(id, resume(t.lu()));
    }

    /**
     * Supprime les archives de plus de {@value #JOURS_ARCHIVES} jours, en gardant les {@value #ARCHIVES_GARDEES}
     * dernières de chaque joueur et toute session encore désignée par un marqueur. Les orphelins ne sont jamais
     * supprimés.
     *
     * @return nombre d'archives supprimées
     */
    public int nettoyer(Set<String> sessionsGardees) {
        long limite = horloge.getAsLong() - JOURS_ARCHIVES * 24L * 3600 * 1000;
        int removed = 0;
        try {
            for (Path dir : disque.dossiers(base.resolve("archives"))) {
                List<Path> files = new ArrayList<>(disque.fichiers(dir));
                files.removeIf(p -> !p.getFileName().toString().endsWith(".json"));
                // les plus récentes d'abord (le nom commence par la date de la session)
                files.sort(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed());
                for (int i = ARCHIVES_GARDEES; i < files.size(); i++) {
                    Path f = files.get(i);
                    String session = f.getFileName().toString().replaceFirst("\\.json$", "");
                    if (sessionsGardees.contains(session) || disque.dateModif(f) >= limite) {
                        continue;
                    }
                    disque.supprimer(f);
                    removed++;
                }
            }
        } catch (IOException | RuntimeException e) {
            derniereErreur = "nettoyage des archives : " + e.getMessage();
        }
        return removed;
    }

    /** Tous les fichiers de coffre d'un joueur (en cours, seconde copie, archives, orphelins). */
    public List<Fichier> fichiers(UUID id) {
        List<Fichier> out = new ArrayList<>();
        try {
            if (disque.existe(enCours(id))) {
                CoffreCodec.Lecture l = lireFichier(enCours(id));
                out.add(new Fichier(Ou.EN_COURS, l instanceof CoffreCodec.Ok ok ? ok.coffre().session() : "?", enCours(id), l));
            }
            if (disque.existe(secours(id))) {
                CoffreCodec.Lecture l = lireFichier(secours(id));
                out.add(new Fichier(Ou.SECOURS, l instanceof CoffreCodec.Ok ok ? ok.coffre().session() : "?", secours(id), l));
            }
            for (Ou ou : List.of(Ou.ORPHELIN, Ou.ARCHIVE)) {
                Path dir = base.resolve(ou == Ou.ARCHIVE ? "archives" : "orphelins").resolve(id.toString());
                List<Path> files = new ArrayList<>(disque.fichiers(dir));
                files.sort(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed());
                for (Path f : files) {
                    String name = f.getFileName().toString();
                    if (name.endsWith(".json")) {
                        out.add(new Fichier(ou, name.substring(0, name.length() - 5), f, lireFichier(f)));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            derniereErreur = "liste des coffres : " + e.getMessage();
        }
        return out;
    }

    /** Joueurs qui ont au moins un coffre orphelin. */
    public List<UUID> joueursAvecOrphelins() {
        List<UUID> out = new ArrayList<>();
        try {
            for (Path dir : disque.dossiers(base.resolve("orphelins"))) {
                try {
                    UUID id = UUID.fromString(dir.getFileName().toString());
                    if (!disque.fichiers(dir).isEmpty()) {
                        out.add(id);
                    }
                } catch (IllegalArgumentException ignored) {
                    // dossier étranger
                }
            }
        } catch (IOException | RuntimeException e) {
            derniereErreur = "liste des orphelins : " + e.getMessage();
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Santé, journal
    // ════════════════════════════════════════════════════════════

    /** null si l'on peut écrire un coffre ; sinon pourquoi pas (en français). */
    public @Nullable String probleme() {
        if (!disque.inscriptible(base)) {
            return "le dossier " + base + " n'est pas accessible en écriture";
        }
        long free = disque.espaceLibre(base);
        if (free >= 0 && free < ESPACE_MINIMUM) {
            return "il reste moins de 50 Mo sur le disque (" + (free / (1024 * 1024)) + " Mo)";
        }
        return null;
    }

    public long espaceLibre() {
        return disque.espaceLibre(base);
    }

    public @Nullable String derniereErreur() {
        return derniereErreur;
    }

    public long derniereEcritureMicros() {
        return derniereEcritureMicros;
    }

    /** Ajoute une ligne datée au journal des passages. Ne lève jamais d'exception. */
    public void journal(String ligne) {
        try {
            String ts = LocalDateTime.ofInstant(Instant.ofEpochMilli(horloge.getAsLong()), ZoneId.systemDefault())
                    .format(JOURNAL_TS);
            disque.ajouterLigne(journalFile(), ts + " " + ligne);
        } catch (IOException | RuntimeException e) {
            derniereErreur = "journal des coffres : " + e.getMessage();
        }
    }
}
