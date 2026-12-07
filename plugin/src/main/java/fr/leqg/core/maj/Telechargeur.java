package fr.leqg.core.maj;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lit un fichier en HTTPS (le manifeste, puis le jar) : délais bornés, taille bornée, redirections suivies à la main
 * (trois au plus) et seulement vers le même site ou un site de GitHub. Pour les bancs de test, {@code http://} est
 * accepté vers la machine elle-même (127.0.0.1, localhost) et nulle part ailleurs.
 */
public final class Telechargeur {

    /** Sites de GitHub où un fichier du dépôt public peut se trouver (après une redirection). */
    static final Set<String> SITES_GITHUB = Set.of("raw.githubusercontent.com", "github.com",
            "objects.githubusercontent.com", "release-assets.githubusercontent.com", "codeload.github.com");
    static final int REDIRECTIONS_MAX = 3;
    static final Duration CONNEXION = Duration.ofSeconds(15);

    private final String userAgent;

    public Telechargeur(String versionEnPlace) {
        this.userAgent = "LEQG-maj/" + versionEnPlace;
    }

    /** Ce qui n'a pas marché. */
    public enum Echec {
        /** 404 : rien de publié à cette adresse (pas alarmant). */
        ABSENT,
        /** Réseau coupé, délai dépassé, site injoignable, erreur 5xx… (on réessaiera). */
        RESEAU,
        /** Adresse ou redirection refusée, réponse trop grosse, code HTTP inattendu. */
        REFUSE
    }

    /** Le contenu lu (et l'adresse d'où il vient, après les redirections), ou l'échec et sa raison (en français). */
    public record Reponse(byte @Nullable [] contenu, @Nullable Echec echec, String raison, @Nullable URI adresse) {
        static Reponse ok(byte[] b, URI adresse) {
            return new Reponse(b, null, "", adresse);
        }

        static Reponse echec(Echec e, String raison) {
            return new Reponse(null, e, raison, null);
        }

        public boolean reussie() {
            return contenu != null;
        }
    }

    /** L'adresse du manifeste est acceptable : https://, ou http:// vers la machine elle-même (bancs). */
    public static boolean adresseManifesteValide(String url) {
        try {
            URI u = URI.create(url);
            return u.getHost() != null && (https(u) || locale(u));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean https(URI u) {
        return "https".equalsIgnoreCase(u.getScheme());
    }

    private static boolean locale(URI u) {
        String h = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
        return "http".equalsIgnoreCase(u.getScheme()) && (h.equals("127.0.0.1") || h.equals("localhost") || h.equals("[::1]"));
    }

    /**
     * Logique pure (testée) : depuis {@code origine} (l'adresse du manifeste), peut-on lire {@code cible} ? Oui pour le
     * même site (même schéma, même hôte, même port), et pour un site de GitHub en https ; non pour tout le reste.
     */
    public static boolean autorisee(URI origine, URI cible) {
        if (cible.getHost() == null || cible.getScheme() == null) {
            return false;
        }
        if (cible.getUserInfo() != null) {
            return false;
        }
        String h = cible.getHost().toLowerCase(Locale.ROOT);
        if (https(cible) && SITES_GITHUB.contains(h) && (cible.getPort() == -1 || cible.getPort() == 443)) {
            return true;
        }
        if (!(https(cible) || locale(cible))) {
            return false;
        }
        return origine.getScheme() != null && origine.getHost() != null
                && origine.getScheme().equalsIgnoreCase(cible.getScheme())
                && origine.getHost().equalsIgnoreCase(cible.getHost())
                && port(origine) == port(cible);
    }

    private static int port(URI u) {
        if (u.getPort() != -1) {
            return u.getPort();
        }
        return https(u) ? 443 : 80;
    }

    /**
     * Lit {@code adresse} (redirections comprises, vérifiées depuis {@code origine}), au plus {@code max} octets, en
     * {@code delai} au plus pour chaque requête. Ne lève jamais d'exception. Hors du thread principal seulement.
     */
    public Reponse lire(URI origine, URI adresse, long max, Duration delai) {
        URI u = adresse;
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(CONNEXION)
                .followRedirects(HttpClient.Redirect.NEVER)
                .proxy(ProxySelector.getDefault())
                .build();
        // délai total (en-têtes ET contenu) : le délai de la requête ne couvre que l'arrivée des en-têtes ; un site qui
        // se tait en plein envoi bloquerait la lecture pour toujours (et plus aucune vérification n'aurait lieu)
        AtomicBoolean expire = new AtomicBoolean();
        Thread garde = Thread.ofVirtual().name("LEQG-maj-delai").unstarted(() -> {
            try {
                Thread.sleep(delai.plus(CONNEXION));
                expire.set(true);
                client.shutdownNow();
            } catch (InterruptedException ignored) {
                // lecture finie à temps
            }
        });
        garde.start();
        try {
            for (int saut = 0; saut <= REDIRECTIONS_MAX; saut++) {
                if (!autorisee(origine, u)) {
                    return Reponse.echec(Echec.REFUSE, "adresse refusée (" + u.getScheme() + "://" + u.getHost() + ")");
                }
                HttpRequest req = HttpRequest.newBuilder(u).timeout(delai).GET()
                        .header("User-Agent", userAgent)
                        .header("Cache-Control", "no-cache")
                        .build();
                HttpResponse<InputStream> r = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
                int code = r.statusCode();
                try (InputStream in = r.body()) {
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = r.headers().firstValue("Location").orElse(null);
                        if (loc == null) {
                            return Reponse.echec(Echec.REFUSE, "redirection sans adresse");
                        }
                        u = u.resolve(loc);
                        continue;
                    }
                    if (code == 404 || code == 410) {
                        return Reponse.echec(Echec.ABSENT, "rien de publié à cette adresse (" + code + ")");
                    }
                    if (code >= 500 || code == 429 || code == 408) {
                        return Reponse.echec(Echec.RESEAU, "le site répond " + code);
                    }
                    if (code != 200) {
                        return Reponse.echec(Echec.REFUSE, "le site répond " + code);
                    }
                    long annonce = r.headers().firstValueAsLong("Content-Length").orElse(-1L);
                    if (annonce > max) {
                        return Reponse.echec(Echec.REFUSE, "fichier trop gros (" + annonce + " octets)");
                    }
                    byte[] b = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, max + 1));
                    if (b.length > max) {
                        return Reponse.echec(Echec.REFUSE, "fichier trop gros (plus de " + max + " octets)");
                    }
                    return Reponse.ok(b, u);
                }
            }
            return Reponse.echec(Echec.REFUSE, "trop de redirections");
        } catch (InterruptedException e) {
            if (expire.get()) {
                return Reponse.echec(Echec.RESEAU, "délai dépassé");
            }
            Thread.currentThread().interrupt();
            return Reponse.echec(Echec.RESEAU, "interrompu");
        } catch (java.net.http.HttpTimeoutException e) {
            return Reponse.echec(Echec.RESEAU, "délai dépassé");
        } catch (IOException e) {
            if (expire.get()) {
                return Reponse.echec(Echec.RESEAU, "délai dépassé");
            }
            return Reponse.echec(Echec.RESEAU, "réseau injoignable (" + e.getClass().getSimpleName() + ")");
        } catch (RuntimeException e) {
            if (expire.get()) {
                return Reponse.echec(Echec.RESEAU, "délai dépassé");
            }
            return Reponse.echec(Echec.REFUSE, "adresse invalide (" + e.getClass().getSimpleName() + ")");
        } finally {
            garde.interrupt();
            client.shutdownNow(); // jamais close() : il attendrait une requête bloquée
        }
    }
}
