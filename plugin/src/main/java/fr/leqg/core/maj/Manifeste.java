package fr.leqg.core.maj;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Le petit fichier que le dépôt public publie à côté du pack ({@code dist/maj/derniere.json}, écrit par
 * {@code scripts/build-pack.sh}) : la dernière version de LEQG, l'empreinte et la taille de son jar, où le prendre, et
 * si elle peut s'installer toute seule.
 *
 * <pre>{"version": "2.13.2", "sha256": "…", "taille": 2792166, "url": "LEQG-2.13.2-0123456789ab.jar",
 *  "publie": "2026-12-07T06:40:00+01:00", "notes": "…", "auto": true}</pre>
 *
 * <p>{@code url} peut être relative (au manifeste) ; {@code auto: false} = cette version demande une étape à la main
 * (le guide le dit) : on prévient seulement les admins.</p>
 */
public record Manifeste(String version, String sha256, long taille, String url, String publie, String notes,
                        boolean auto) {

    /** Le plus gros jar accepté (le vrai pèse environ 3 Mo). */
    public static final long TAILLE_MAX = 50L * 1024 * 1024;
    /** Le plus gros manifeste lu. */
    public static final int MANIFESTE_MAX = 16 * 1024;

    private static final Pattern VERSION = Pattern.compile("\\d{1,4}(\\.\\d{1,4}){1,3}(-[A-Za-z0-9.]{1,20})?");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    /** Lecture du manifeste : soit le manifeste, soit ce qui ne va pas (en français). */
    public record Lecture(@Nullable Manifeste manifeste, @Nullable String erreur) {
    }

    /** Lit le JSON du manifeste et vérifie chaque champ. Ne lève jamais d'exception. */
    public static Lecture lire(@Nullable String json) {
        if (json == null || json.isBlank()) {
            return erreur("manifeste vide");
        }
        if (json.length() > MANIFESTE_MAX) {
            return erreur("manifeste trop gros");
        }
        JsonObject o;
        try {
            JsonElement e = JsonParser.parseString(json);
            if (!e.isJsonObject()) {
                return erreur("manifeste illisible (pas un objet JSON)");
            }
            o = e.getAsJsonObject();
        } catch (RuntimeException e) {
            return erreur("manifeste illisible (JSON abîmé)");
        }
        String version = texte(o, "version");
        if (version == null || !VERSION.matcher(version).matches()) {
            return erreur("manifeste : « version » manquante ou invalide");
        }
        String sha = texte(o, "sha256");
        sha = sha == null ? null : sha.toLowerCase(Locale.ROOT);
        if (sha == null || !SHA256.matcher(sha).matches()) {
            return erreur("manifeste : « sha256 » manquante ou invalide");
        }
        long taille;
        try {
            JsonElement t = o.get("taille");
            if (t == null || !t.isJsonPrimitive() || !t.getAsJsonPrimitive().isNumber()) {
                return erreur("manifeste : « taille » manquante");
            }
            taille = t.getAsLong();
        } catch (RuntimeException e) {
            return erreur("manifeste : « taille » invalide");
        }
        if (taille <= 0 || taille > TAILLE_MAX) {
            return erreur("manifeste : « taille » hors limites (" + taille + " octets)");
        }
        String url = texte(o, "url");
        if (url == null || url.isBlank() || url.length() > 500) {
            return erreur("manifeste : « url » manquante");
        }
        boolean auto = true;
        JsonElement a = o.get("auto");
        if (a != null && !a.isJsonNull()) {
            if (!a.isJsonPrimitive() || !a.getAsJsonPrimitive().isBoolean()) {
                return erreur("manifeste : « auto » doit être true ou false");
            }
            auto = a.getAsBoolean();
        }
        String publie = texte(o, "publie");
        String notes = texte(o, "notes");
        return new Lecture(new Manifeste(version, sha, taille, url.strip(), publie == null ? "" : court(publie, 40),
                notes == null ? "" : court(notes, 300), auto), null);
    }

    private static Lecture erreur(String e) {
        return new Lecture(null, e);
    }

    private static @Nullable String texte(JsonObject o, String cle) {
        JsonElement e = o.get(cle);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            return null;
        }
        return e.getAsString().strip();
    }

    /** Un texte du manifeste affiché tel quel : sur une ligne, sans balises MiniMessage, coupé s'il est trop long. */
    static String court(String s, int max) {
        String t = s.replaceAll("[\\p{Cntrl}]+", " ").replace("<", "‹").replace(">", "›").strip();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
