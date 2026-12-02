package fr.leqg.discord;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * L'API que le bot interroge : {@code POST /leqg/v1} sur le port de discord.yml (DISCORD.md § 2.3).
 *
 * <p>Ordre des contrôles d'une requête : adresse autorisée et pas bloquée (avant toute lecture) → forme HTTP →
 * déchiffrement (mauvais secret ou message modifié : 404) → heure (± 60 s, pas avant le démarrage du module :
 * réponse chiffrée {@code {"erreur":"horloge"}}) → nonce jamais vu (rejeu : 404) → op de la liste fermée. Tout se
 * passe sur les fils de l'API (fils virtuels) : aucun travail sur le thread principal du serveur.</p>
 *
 * <p>Les échecs (déchiffrement, horloge, op inconnue) comptent pour l'anti-force brute ; les compteurs de refus
 * sont montrés par {@code leqg discord diag}.</p>
 */
final class ApiDiscord {

    static final String CHEMIN = "/leqg/v1";

    private final ServeurHttp http;
    private final AntiRejeu antiRejeu;
    private final AntiForceBrute antiForceBrute;
    private final OperationsDiscord operations;
    private final LongSupplier horloge;
    private final Consumer<String> journalServeur;
    private final SecureRandom aleatoire = new SecureRandom();

    private volatile Enveloppe.Cles cles;
    private volatile Set<String> adresses;

    private final Map<String, AtomicLong> refus = new ConcurrentHashMap<>();
    private volatile long derniereRequete;
    private volatile String derniereIp = "";
    private volatile String dernierOp = "";
    private volatile long ecartHorloge;
    private volatile long dernierRefusHorloge;
    private volatile long dernierEcartRefuse;
    private final AtomicLong requetes = new AtomicLong();

    /**
     * @param journalServeur une ligne pour le journal du serveur (blocage d'une adresse ; jamais le secret)
     */
    ApiDiscord(int port, Enveloppe.Cles cles, Set<String> adresses, OperationsDiscord operations,
               AntiForceBrute antiForceBrute, long debutModule, LongSupplier horloge, Consumer<String> journalServeur) {
        this.cles = cles;
        this.adresses = adresses;
        this.operations = operations;
        this.antiForceBrute = antiForceBrute;
        this.antiRejeu = new AntiRejeu(debutModule);
        this.horloge = horloge;
        this.journalServeur = journalServeur;
        this.http = new ServeurHttp(port, CHEMIN, this::traiter, this::filtrer, this::rejet);
    }

    void ouvrir() throws IOException {
        http.ouvrir();
    }

    void fermer() {
        http.fermer();
    }

    int port() {
        return http.port();
    }

    boolean ouverte() {
        return http.ouvert();
    }

    /** Nouveau secret (leqg discord secret nouveau) : l'ancien cesse aussitôt de marcher. */
    void cles(Enveloppe.Cles nouvelles) {
        this.cles = nouvelles;
    }

    /** Nouvelles adresses autorisées (leqg reload), sans fermer le port. */
    void adresses(Set<String> nouvelles) {
        this.adresses = nouvelles;
    }

    // ── filtrage avant lecture ──

    private ServeurHttp.Rejet filtrer(String ip) {
        String norme = ReglagesDiscord.normaliser(ip);
        String cle = norme == null ? ip : norme;
        Set<String> a = adresses;
        if (!a.isEmpty() && !a.contains(cle)) {
            return ServeurHttp.Rejet.ADRESSE;
        }
        if (antiForceBrute.bloquee(cle, horloge.getAsLong())) {
            return ServeurHttp.Rejet.BLOQUEE;
        }
        return null;
    }

    // ── traitement ──

    ServeurHttp.Reponse traiter(String ipBrute, byte[] corps) {
        long maintenant = horloge.getAsLong();
        String norme = ReglagesDiscord.normaliser(ipBrute);
        String ip = norme == null ? ipBrute : norme;
        Enveloppe.Cles c = cles;
        if (c == null) {
            return ServeurHttp.Reponse.INTROUVABLE;
        }
        Enveloppe.Ouverte o;
        try {
            o = Enveloppe.ouvrirRequete(c, new String(corps, StandardCharsets.UTF_8));
        } catch (Enveloppe.Refus r) {
            compter(r.raison() == Enveloppe.Raison.SECRET ? "secret" : "forme");
            echec(ip, maintenant);
            return ServeurHttp.Reponse.INTROUVABLE;
        }
        switch (antiRejeu.verifier(o.t(), o.n(), maintenant)) {
            case HORLOGE, AVANT_DEMARRAGE -> {
                compter("horloge");
                dernierRefusHorloge = maintenant;
                dernierEcartRefuse = o.t() - maintenant;
                echec(ip, maintenant);
                JsonObject e = new JsonObject();
                e.addProperty("erreur", "horloge");
                e.addProperty("maintenant", maintenant);
                return repondre(c, o, e, maintenant);
            }
            case REJEU -> {
                compter("rejeu");
                return ServeurHttp.Reponse.INTROUVABLE;
            }
            case PLEIN -> {
                compter("occupe");
                JsonObject e = new JsonObject();
                e.addProperty("erreur", "occupe");
                return repondre(c, o, e, maintenant);
            }
            default -> {
                // la requête est authentique et neuve
            }
        }
        String op;
        JsonObject args;
        JsonObject par;
        try {
            JsonElement el = JsonParser.parseString(o.clair());
            JsonObject req = el.getAsJsonObject();
            JsonElement eop = req.get("op");
            if (!(eop instanceof JsonPrimitive p) || !p.isString()) {
                throw new IllegalArgumentException("op");
            }
            op = p.getAsString();
            args = req.get("args") instanceof JsonObject a ? a : new JsonObject();
            par = req.get("par") instanceof JsonObject pa ? pa : null;
        } catch (RuntimeException e) {
            compter("forme");
            echec(ip, maintenant);
            JsonObject r = new JsonObject();
            r.addProperty("erreur", "forme");
            return repondre(c, o, r, maintenant);
        }
        OperationsDiscord.Resultat res;
        try {
            res = operations.traiter(op, args, par, maintenant);
        } catch (RuntimeException e) {
            JsonObject r = new JsonObject();
            r.addProperty("erreur", "interne");
            res = new OperationsDiscord.Resultat(r, false);
        }
        if (res.echec()) {
            compter("inconnue");
            echec(ip, maintenant);
        } else {
            requetes.incrementAndGet();
            derniereRequete = maintenant;
            derniereIp = ip;
            dernierOp = op;
            ecartHorloge = o.t() - maintenant;
        }
        return repondre(c, o, res.json(), maintenant);
    }

    private ServeurHttp.Reponse repondre(Enveloppe.Cles c, Enveloppe.Ouverte o, JsonObject clair, long maintenant) {
        byte[] nonce = new byte[Enveloppe.OCTETS_NONCE];
        aleatoire.nextBytes(nonce);
        String env = Enveloppe.scellerReponse(c, o.t(), o.n(), maintenant, nonce, clair.toString());
        return new ServeurHttp.Reponse(env.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Une connexion refusée par le serveur HTTP. Une connexion trop lente (5 s sans requête complète) compte aussi
     * comme un échec pour l'anti-force brute : le bot n'envoie jamais lentement, et une adresse qui garde des
     * connexions ouvertes pour occuper les places finit ignorée 10 minutes.
     */
    void rejet(ServeurHttp.Rejet r, String ipBrute) {
        compter(nomRejet(r));
        if (r == ServeurHttp.Rejet.DELAI) {
            String norme = ReglagesDiscord.normaliser(ipBrute);
            echec(norme == null ? ipBrute : norme, horloge.getAsLong());
        }
    }

    /** Au plus autant de lignes « adresse ignorée » par tranche de 10 minutes dans le journal du serveur. */
    static final int MAX_LIGNES_BLOCAGE = 5;
    private long debutTrancheLignes;
    private int lignesTranche;

    private void echec(String ip, long maintenant) {
        if (antiForceBrute.echec(ip, maintenant)) {
            // une attaque depuis beaucoup d'adresses ne doit pas noyer la console : 5 lignes, puis une seule de résumé
            synchronized (this) {
                if (maintenant - debutTrancheLignes > AntiForceBrute.BLOCAGE_MS) {
                    debutTrancheLignes = maintenant;
                    lignesTranche = 0;
                }
                lignesTranche++;
                if (lignesTranche > MAX_LIGNES_BLOCAGE) {
                    if (lignesTranche == MAX_LIGNES_BLOCAGE + 1) {
                        journalServeur.accept("[Discord] D'autres adresses ratent aussi leurs requêtes : elles sont ignorées"
                                + " 10 minutes sans plus l'écrire ici (liste : leqg discord diag).");
                    }
                    return;
                }
            }
            journalServeur.accept("[Discord] L'adresse " + ip + " a raté " + AntiForceBrute.MAX_ECHECS + " requêtes en une"
                    + " minute (mauvais mot de passe ou connexions trop lentes ?) : elle est ignorée 10 minutes.");
        }
    }

    private void compter(String raison) {
        refus.computeIfAbsent(raison, k -> new AtomicLong()).incrementAndGet();
    }

    private static String nomRejet(ServeurHttp.Rejet r) {
        return switch (r) {
            case ADRESSE -> "adresse";
            case BLOQUEE -> "bloquee";
            case TROP -> "trop";
            case DELAI -> "delai";
            case FORME -> "http";
        };
    }

    // ── pour leqg discord diag ──

    Map<String, Long> refus() {
        Map<String, Long> m = new TreeMap<>();
        refus.forEach((k, v) -> m.put(k, v.get()));
        return m;
    }

    long requetes() {
        return requetes.get();
    }

    long derniereRequete() {
        return derniereRequete;
    }

    String derniereIp() {
        return derniereIp;
    }

    String dernierOp() {
        return dernierOp;
    }

    long ecartHorloge() {
        return ecartHorloge;
    }

    long dernierRefusHorloge() {
        return dernierRefusHorloge;
    }

    long dernierEcartRefuse() {
        return dernierEcartRefuse;
    }

    AntiForceBrute antiForceBrute() {
        return antiForceBrute;
    }
}
