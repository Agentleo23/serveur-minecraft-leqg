package fr.leqg.discord;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Le journal des événements du serveur lu par le bot Discord (DISCORD.md § 2.6) :
 * {@code plugins/LEQG/discord/evenements.jsonl}, une ligne JSON par événement
 * {@code {"n": 412, "t": …, "type": "…", "donnees": {…}}}.
 *
 * <ul>
 *   <li>Numérotation persistante : le dernier numéro est relu au démarrage.</li>
 *   <li>Un identifiant aléatoire ({@code discord/journal.txt}), renouvelé quand le fichier des événements est
 *       absent : si le bot voit l'identifiant changer, ou les numéros reculer (sauvegarde restaurée), il repart du
 *       début du journal.</li>
 *   <li>Gardés : 14 jours et 2 000 lignes au plus (purge au démarrage, puis quand il y en a 200 de trop) ; le dernier
 *       reste toujours, pour garder la numérotation.</li>
 *   <li>Écriture en ajout + {@code force}, sur un seul fil à part (l'ordre est gardé) : le thread qui signale
 *       n'attend jamais le disque. {@link #fermer()} attend la fin des écritures (arrêt du serveur).</li>
 * </ul>
 *
 * <p>Sûr entre threads (le thread principal ajoute, les fils de l'API lisent).</p>
 */
public final class JournalEvenements {

    public static final String FICHIER = "evenements.jsonl";
    public static final String FICHIER_ID = "journal.txt";
    static final int MAX_LIGNES = 2000;
    static final int MARGE = 200;
    static final long MAX_AGE_MS = 14L * 24 * 3600 * 1000;
    /** Au plus autant d'événements par réponse à « evenements ». */
    public static final int MAX_PAR_PAGE = 200;

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** Un événement, et sa ligne telle qu'elle est écrite. */
    public record Evenement(long n, long t, String type, JsonObject donnees, String ligne) {
    }

    /** Une page de réponse : les événements après {@code depuis}, le dernier numéro, l'identifiant du journal. */
    public record Page(List<Evenement> evenements, long dernier, String journal, long plusAncien, boolean suite) {
    }

    private final Path dossier;
    private final Consumer<String> avert;
    private final LongSupplier horloge;
    private final ArrayDeque<Evenement> memoire = new ArrayDeque<>();
    private long dernier;
    private String id = "";
    private ExecutorService ecrivain;
    private volatile String problemeEcriture;
    private boolean ouvert;

    public JournalEvenements(Path dossier, Consumer<String> avert, LongSupplier horloge) {
        this.dossier = dossier;
        this.avert = avert;
        this.horloge = horloge;
    }

    /** Relit le fichier (lignes abîmées ignorées, avec un avertissement), purge, prépare l'écriture. */
    public synchronized void ouvrir() {
        if (ouvert) {
            return;
        }
        memoire.clear();
        dernier = 0;
        Path f = dossier.resolve(FICHIER);
        boolean existait = Files.isRegularFile(f);
        int abimees = 0;
        if (existait) {
            try {
                for (String ligne : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                    if (ligne.isBlank()) {
                        continue;
                    }
                    Evenement e = lireLigne(ligne);
                    if (e == null || e.n() <= dernier) {
                        abimees++;
                        continue;
                    }
                    memoire.add(e);
                    dernier = e.n();
                }
            } catch (IOException | RuntimeException e) {
                avert.accept("discord/" + FICHIER + " illisible (" + e.getClass().getSimpleName() + ") : on repart d'un"
                        + " journal neuf (le bot reprendra du début)");
                memoire.clear();
                dernier = 0;
                existait = false;
            }
        }
        if (abimees > 0) {
            avert.accept("discord/" + FICHIER + " : " + abimees + (abimees > 1 ? " lignes abîmées ignorées"
                    : " ligne abîmée ignorée"));
        }
        id = lireId(existait);
        ecrivain = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "LEQG-discord-journal");
            t.setDaemon(true);
            return t;
        });
        ouvert = true;
        boolean purge = purgerMemoire();
        if (purge || abimees > 0 || !existait) {
            reecrire();
        }
    }

    /** Attend la fin des écritures en cours (5 s au plus). */
    public void fermer() {
        ExecutorService e;
        synchronized (this) {
            if (!ouvert) {
                return;
            }
            ouvert = false;
            e = ecrivain;
        }
        e.shutdown();
        try {
            if (!e.awaitTermination(5, TimeUnit.SECONDS)) {
                avert.accept("discord/" + FICHIER + " : écriture pas finie après 5 s à l'arrêt");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /** Ajoute un événement (numéroté, daté maintenant) et le fait écrire. @return l'événement, ou null si fermé */
    public synchronized Evenement ajouter(String type, Map<String, Object> donnees) {
        if (!ouvert) {
            return null;
        }
        long t = horloge.getAsLong();
        JsonObject d = donnees == null ? new JsonObject() : GSON.toJsonTree(donnees).getAsJsonObject();
        JsonObject o = new JsonObject();
        o.addProperty("n", dernier + 1);
        o.addProperty("t", t);
        o.addProperty("type", type);
        o.add("donnees", d);
        Evenement e = new Evenement(dernier + 1, t, type, d, GSON.toJson(o));
        dernier = e.n();
        memoire.add(e);
        if (purgerMemoire()) {
            reecrire();
        } else {
            String ligne = e.ligne() + "\n";
            ecrivain.execute(() -> ajouterAuFichier(ligne));
        }
        return e;
    }

    /** Les événements de numéro &gt; {@code depuis} (au plus {@link #MAX_PAR_PAGE}, les plus anciens d'abord). */
    public synchronized Page depuis(long depuis) {
        List<Evenement> l = new ArrayList<>();
        boolean suite = false;
        for (Evenement e : memoire) {
            if (e.n() > depuis) {
                if (l.size() >= MAX_PAR_PAGE) {
                    suite = true;
                    break;
                }
                l.add(e);
            }
        }
        return new Page(l, dernier, id, memoire.isEmpty() ? dernier + 1 : memoire.peekFirst().n(), suite);
    }

    /** La page en JSON pour la réponse à l'op « evenements ». */
    public static JsonObject enJson(Page p) {
        JsonObject o = new JsonObject();
        o.addProperty("journal", p.journal());
        o.addProperty("dernier", p.dernier());
        o.addProperty("plusAncien", p.plusAncien());
        o.addProperty("suite", p.suite());
        JsonArray a = new JsonArray();
        for (Evenement e : p.evenements()) {
            a.add(JsonParser.parseString(e.ligne()));
        }
        o.add("evenements", a);
        return o;
    }

    public synchronized long dernier() {
        return dernier;
    }

    public synchronized String id() {
        return id;
    }

    public synchronized int taille() {
        return memoire.size();
    }

    /** Dernier problème d'écriture (null si tout va bien). */
    public String problemeEcriture() {
        return problemeEcriture;
    }

    // ── interne ──

    /** Retire ce qui est trop vieux ou en trop (avec une marge, pour ne pas tout réécrire à chaque ajout). */
    private boolean purgerMemoire() {
        long limite = horloge.getAsLong() - MAX_AGE_MS;
        boolean purge = false;
        // le dernier reste toujours : c'est lui qui garde la numérotation d'un démarrage à l'autre
        while (memoire.size() > 1 && memoire.peekFirst().t() < limite) {
            memoire.pollFirst();
            purge = true;
        }
        if (memoire.size() > MAX_LIGNES + MARGE || (purge && memoire.size() > MAX_LIGNES)) {
            while (memoire.size() > MAX_LIGNES) {
                memoire.pollFirst();
            }
            purge = true;
        }
        return purge;
    }

    /** Réécrit tout le fichier depuis la mémoire (fichier temporaire puis remplacement). */
    private void reecrire() {
        StringBuilder sb = new StringBuilder();
        for (Evenement e : memoire) {
            sb.append(e.ligne()).append('\n');
        }
        String tout = sb.toString();
        ecrivain.execute(() -> {
            try {
                Files.createDirectories(dossier);
                Path tmp = dossier.resolve(FICHIER + ".tmp");
                Files.writeString(tmp, tout, StandardCharsets.UTF_8);
                try (FileChannel c = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                    c.force(true);
                }
                try {
                    Files.move(tmp, dossier.resolve(FICHIER), StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, dossier.resolve(FICHIER), StandardCopyOption.REPLACE_EXISTING);
                }
                problemeEcriture = null;
            } catch (IOException | RuntimeException e) {
                signalerProbleme(e);
            }
        });
    }

    private void ajouterAuFichier(String ligne) {
        try {
            Files.createDirectories(dossier);
            try (FileChannel c = FileChannel.open(dossier.resolve(FICHIER), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
                ByteBuffer b = ByteBuffer.wrap(ligne.getBytes(StandardCharsets.UTF_8));
                while (b.hasRemaining()) {
                    c.write(b);
                }
                c.force(false);
            }
            problemeEcriture = null;
        } catch (IOException | RuntimeException e) {
            signalerProbleme(e);
        }
    }

    private void signalerProbleme(Exception e) {
        String p = "écriture de discord/" + FICHIER + " impossible : " + e.getClass().getSimpleName()
                + (e.getMessage() == null ? "" : " (" + e.getMessage() + ")");
        if (!p.equals(problemeEcriture)) {
            avert.accept(p);
        }
        problemeEcriture = p;
    }

    private String lireId(boolean journalExistait) {
        Path f = dossier.resolve(FICHIER_ID);
        if (journalExistait) {
            try {
                String s = Files.readString(f, StandardCharsets.UTF_8).strip();
                if (s.matches("[A-Za-z0-9_-]{8,64}")) {
                    return s;
                }
            } catch (IOException | RuntimeException e) {
                // nouvel identifiant ci-dessous
            }
        }
        byte[] b = new byte[9];
        new SecureRandom().nextBytes(b);
        String nouveau = Enveloppe.b64(b);
        try {
            Files.createDirectories(dossier);
            Files.writeString(f, nouveau + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            avert.accept("discord/" + FICHIER_ID + " : écriture impossible (" + e.getClass().getSimpleName() + ")");
        }
        return nouveau;
    }

    static Evenement lireLigne(String ligne) {
        try {
            JsonElement el = JsonParser.parseString(ligne);
            if (!el.isJsonObject()) {
                return null;
            }
            JsonObject o = el.getAsJsonObject();
            long n = o.get("n").getAsLong();
            long t = o.get("t").getAsLong();
            String type = o.get("type").getAsString();
            JsonObject d = o.has("donnees") && o.get("donnees").isJsonObject() ? o.getAsJsonObject("donnees") : new JsonObject();
            if (n <= 0 || type.isBlank()) {
                return null;
            }
            JsonObject propre = new JsonObject();
            propre.addProperty("n", n);
            propre.addProperty("t", t);
            propre.addProperty("type", type);
            propre.add("donnees", d);
            return new Evenement(n, t, type, d, GSON.toJson(propre));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
