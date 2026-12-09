package fr.leqg.core.stats;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Les compteurs du QG (docs/dev/DISCORD.md § 5.2) : ce que Minecraft ne compte pas (messages, radio, mini-jeux,
 * loup-garou, sessions, causes de mort…). Dans le noyau : ils tournent même module Discord désactivé, pour avoir de
 * l'historique le jour où il sera allumé.
 *
 * <p>SÛR ENTRE THREADS (le chat et la radio comptent depuis leurs propres fils). Les modules appellent les méthodes
 * statiques ({@link #ajouter}, {@link #max}…) : elles ne font rien tant que le service n'est pas démarré (tests,
 * mode sécurité). Une valeur est un nombre ; quelques textes (dernière mort) et ensembles (biomes visités, exportés
 * comme leur taille) en plus. Stockage : {@code plugins/LEQG/stats/compteurs/<uuid>.json}, écrit hors du thread
 * principal par la sauvegarde de chaque minute et à l'arrêt.</p>
 *
 * <p>Jamais de contenu : on compte des messages, pas ce qu'ils disent ; jamais rien sur le vocal de proximité.</p>
 */
public final class Compteurs {

    /** Comment une valeur évolue : additionnée (par défaut), plus grande ou plus petite valeur vue. */
    public enum Genre { SOMME, MAX, MIN }

    private static volatile @Nullable Compteurs actuel;
    /** discord.yml {@code stats.compter-insultes} : compter les mots remplacés par le filtre (faux par défaut). */
    private static volatile boolean compterInsultes;

    /** Les compteurs d'un joueur. */
    static final class Joueur {
        final Map<String, AtomicLong> valeurs = new ConcurrentHashMap<>();
        final Map<String, Genre> genres = new ConcurrentHashMap<>();
        final Map<String, String> textes = new ConcurrentHashMap<>();
        final Map<String, Set<String>> ensembles = new ConcurrentHashMap<>();
        volatile String pseudo = "";
        volatile boolean sale;
    }

    private final Path dossier;
    private final Consumer<String> avert;
    private final Map<UUID, Joueur> joueurs = new ConcurrentHashMap<>();

    public Compteurs(Path dossier, Consumer<String> avert) {
        this.dossier = dossier;
        this.avert = avert;
    }

    /** Le service en place (null s'il n'est pas démarré). */
    public static @Nullable Compteurs actuel() {
        return actuel;
    }

    /** Branche (ou débranche, avec null) le service sur les méthodes statiques. */
    public static void brancher(@Nullable Compteurs c) {
        actuel = c;
    }

    public static boolean compterInsultes() {
        return compterInsultes;
    }

    public static void compterInsultes(boolean oui) {
        compterInsultes = oui;
    }

    // ── les méthodes appelées par les modules (ne lèvent jamais d'exception) ──

    /** Ajoute {@code n} au compteur {@code cle} du joueur. */
    public static void ajouter(@Nullable UUID id, String cle, long n) {
        Compteurs c = actuel;
        if (c != null && id != null && n != 0) {
            c.joueur(id).valeurs.computeIfAbsent(cle, k -> new AtomicLong()).addAndGet(n);
            c.marquer(id);
        }
    }

    /** Garde la plus grande valeur vue. */
    public static void max(@Nullable UUID id, String cle, long v) {
        Compteurs c = actuel;
        if (c != null && id != null) {
            Joueur j = c.joueur(id);
            j.genres.put(cle, Genre.MAX);
            AtomicLong a = j.valeurs.computeIfAbsent(cle, k -> new AtomicLong(v));
            if (a.getAndAccumulate(v, Math::max) < v) {
                c.marquer(id);
            }
        }
    }

    /** Garde la plus petite valeur vue. */
    public static void min(@Nullable UUID id, String cle, long v) {
        Compteurs c = actuel;
        if (c != null && id != null) {
            Joueur j = c.joueur(id);
            j.genres.put(cle, Genre.MIN);
            boolean[] neuf = {false};
            AtomicLong a = j.valeurs.computeIfAbsent(cle, k -> {
                neuf[0] = true;
                return new AtomicLong(v);
            });
            if (neuf[0] || a.getAndAccumulate(v, Math::min) > v) {
                c.marquer(id);
            }
        }
    }

    /**
     * Efface une clé chez tous les joueurs (ex. les records d'une carte, par un admin). @return combien de joueurs
     * l'avaient
     */
    public static int effacerPourTous(String cle) {
        Compteurs c = actuel;
        if (c == null) {
            return 0;
        }
        int n = 0;
        for (Map.Entry<UUID, Joueur> e : c.joueurs.entrySet()) {
            Joueur j = e.getValue();
            boolean avait = j.valeurs.remove(cle) != null;
            j.genres.remove(cle);
            if (avait) {
                n++;
                c.marquer(e.getKey());
            }
        }
        return n;
    }

    /** Un texte court (ex. la dernière mort : « chute|world|980|64|-2900|1796… »). */
    public static void texte(@Nullable UUID id, String cle, String valeur) {
        Compteurs c = actuel;
        if (c != null && id != null && valeur != null) {
            c.joueur(id).textes.put(cle, valeur.length() > 200 ? valeur.substring(0, 200) : valeur);
            c.marquer(id);
        }
    }

    /** Ajoute un élément à un ensemble (ex. les biomes visités) ; exporté comme le nombre d'éléments. */
    public static void ensemble(@Nullable UUID id, String cle, String element) {
        Compteurs c = actuel;
        if (c != null && id != null && element != null) {
            if (c.joueur(id).ensembles.computeIfAbsent(cle, k -> ConcurrentHashMap.newKeySet()).add(element)) {
                c.marquer(id);
            }
        }
    }

    /** Retient le pseudo du joueur (à la connexion). */
    public static void pseudo(@Nullable UUID id, String pseudo) {
        Compteurs c = actuel;
        if (c != null && id != null && pseudo != null && !pseudo.equals(c.joueur(id).pseudo)) {
            c.joueur(id).pseudo = pseudo;
            c.marquer(id);
        }
    }

    private Joueur joueur(UUID id) {
        return joueurs.computeIfAbsent(id, k -> new Joueur());
    }

    private void marquer(UUID id) {
        Joueur j = joueurs.get(id);
        if (j != null) {
            j.sale = true;
        }
    }

    // ── lecture ──

    /** Les valeurs d'un joueur (ensembles = leur taille), copie triée ; vide s'il n'a rien. */
    public Map<String, Long> valeurs(UUID id) {
        Joueur j = joueurs.get(id);
        Map<String, Long> out = new TreeMap<>();
        if (j == null) {
            return out;
        }
        j.valeurs.forEach((k, v) -> {
            if (v.get() != 0) {
                out.put(k, v.get());
            }
        });
        j.ensembles.forEach((k, s) -> {
            if (!s.isEmpty()) {
                out.put(k, (long) s.size());
            }
        });
        return out;
    }

    /** Les textes d'un joueur (copie triée). */
    public Map<String, String> textes(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? new TreeMap<>() : new TreeMap<>(j.textes);
    }

    /** Les clés d'un joueur qui ne s'additionnent pas (plus grande / plus petite valeur). */
    public Set<String> nonAdditives(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? Set.of() : Set.copyOf(j.genres.keySet());
    }

    /** Tous les joueurs qui ont des compteurs. */
    public Set<UUID> joueurs() {
        return Set.copyOf(joueurs.keySet());
    }

    public @Nullable String pseudoDe(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null || j.pseudo.isEmpty() ? null : j.pseudo;
    }

    // ── disque ──

    /** Lit tous les fichiers (au démarrage) ; un fichier abîmé est mis de côté ({@code .illisible}) avec un avertissement. */
    public void charger() {
        if (!Files.isDirectory(dossier)) {
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dossier, "*.json")) {
            for (Path f : ds) {
                String nom = f.getFileName().toString();
                UUID id;
                try {
                    id = UUID.fromString(nom.substring(0, nom.length() - 5));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                try {
                    lireJoueur(id, Files.readString(f, StandardCharsets.UTF_8));
                } catch (IOException | RuntimeException e) {
                    avert.accept("stats/compteurs/" + nom + " illisible (" + e.getMessage() + ") : mis de côté en "
                            + nom + ".illisible, les compteurs de ce joueur repartent de zéro");
                    try {
                        Files.move(f, f.resolveSibling(nom + ".illisible"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException ex) {
                        // tant pis : il sera réécrit à la prochaine sauvegarde
                    }
                }
            }
        } catch (IOException e) {
            avert.accept("stats/compteurs illisible : " + e.getMessage());
        }
    }

    void lireJoueur(UUID id, String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        Joueur j = new Joueur();
        if (o.get("pseudo") instanceof JsonElement p && p.isJsonPrimitive()) {
            j.pseudo = p.getAsString();
        }
        if (o.get("valeurs") instanceof JsonObject v) {
            for (Map.Entry<String, JsonElement> e : v.entrySet()) {
                j.valeurs.put(e.getKey(), new AtomicLong(e.getValue().getAsLong()));
            }
        }
        if (o.get("genres") instanceof JsonObject g) {
            for (Map.Entry<String, JsonElement> e : g.entrySet()) {
                try {
                    j.genres.put(e.getKey(), Genre.valueOf(e.getValue().getAsString()));
                } catch (IllegalArgumentException ex) {
                    // genre inconnu : somme
                }
            }
        }
        if (o.get("textes") instanceof JsonObject t) {
            for (Map.Entry<String, JsonElement> e : t.entrySet()) {
                j.textes.put(e.getKey(), e.getValue().getAsString());
            }
        }
        if (o.get("ensembles") instanceof JsonObject s) {
            for (Map.Entry<String, JsonElement> e : s.entrySet()) {
                Set<String> set = ConcurrentHashMap.newKeySet();
                for (JsonElement x : e.getValue().getAsJsonArray()) {
                    set.add(x.getAsString());
                }
                j.ensembles.put(e.getKey(), set);
            }
        }
        joueurs.put(id, j);
    }

    static String enJson(Joueur j) {
        JsonObject o = new JsonObject();
        o.addProperty("pseudo", j.pseudo);
        JsonObject v = new JsonObject();
        new TreeMap<>(j.valeurs).forEach((k, a) -> v.addProperty(k, a.get()));
        o.add("valeurs", v);
        if (!j.genres.isEmpty()) {
            JsonObject g = new JsonObject();
            new TreeMap<>(j.genres).forEach((k, x) -> g.addProperty(k, x.name()));
            o.add("genres", g);
        }
        if (!j.textes.isEmpty()) {
            JsonObject t = new JsonObject();
            new TreeMap<>(j.textes).forEach(t::addProperty);
            o.add("textes", t);
        }
        if (!j.ensembles.isEmpty()) {
            JsonObject s = new JsonObject();
            new TreeMap<>(j.ensembles).forEach((k, set) -> {
                JsonArray a = new JsonArray();
                new java.util.TreeSet<>(set).forEach(a::add);
                s.add(k, a);
            });
            o.add("ensembles", s);
        }
        return o.toString();
    }

    /** Écrit les joueurs modifiés (hors du thread principal de préférence). @return le nombre de fichiers écrits */
    public int sauver() {
        int n = 0;
        List<UUID> ids = new ArrayList<>(joueurs.keySet());
        for (UUID id : ids) {
            Joueur j = joueurs.get(id);
            if (j == null || !j.sale) {
                continue;
            }
            j.sale = false;
            try {
                Fichiers.ecrireAtomique(dossier.resolve(id + ".json"), enJson(j).getBytes(StandardCharsets.UTF_8));
                n++;
            } catch (IOException | RuntimeException e) {
                j.sale = true;
                avert.accept("stats/compteurs/" + id + ".json non écrit : " + e.getMessage());
            }
        }
        return n;
    }

    /** Pour les tests : vide tout. */
    void vider() {
        joueurs.clear();
    }
}
