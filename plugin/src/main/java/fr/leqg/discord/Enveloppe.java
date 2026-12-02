package fr.leqg.discord;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.HKDFParameterSpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

/**
 * L'enveloppe chiffrée des messages entre le plugin et le bot Discord (docs/dev/DISCORD.md § 2.3), dans les deux
 * sens :
 * <pre>{ "v": 1, "t": 1764612345678, "n": "&lt;12 octets base64url&gt;", "c": "&lt;AES-256-GCM(texte JSON) base64url&gt;" }</pre>
 *
 * <ul>
 *   <li>Deux clés tirées du secret partagé (32 octets) par HKDF-SHA256, sans sel, avec les infos
 *       {@value #INFO_REQUETE} et {@value #INFO_REPONSE}.</li>
 *   <li>AES-256-GCM, tag de 128 bits (un message modifié ou fabriqué sans le secret est rejeté).</li>
 *   <li>Données associées : {@code "leqg1|" + t + "|" + n} pour une requête, {@code "leqg1|rep|" + t_requete + "|" +
 *       n_requete} pour une réponse (une réponse ne peut pas servir pour une autre requête).</li>
 *   <li>base64url sans « = » (le décodage accepte les deux).</li>
 * </ul>
 *
 * <p>Logique pure, sans Bukkit, sûre entre threads (testée par JUnit avec les vecteurs communs
 * {@code vecteurs-discord-v1.json}, joués aussi par le faux bot Node).</p>
 */
public final class Enveloppe {

    public static final int VERSION = 1;
    public static final String INFO_REQUETE = "leqg-discord-v1 requete";
    public static final String INFO_REPONSE = "leqg-discord-v1 reponse";
    public static final int OCTETS_SECRET = 32;
    public static final int OCTETS_NONCE = 12;
    private static final int BITS_TAG = 128;

    private Enveloppe() {
    }

    /** Les deux clés tirées du secret. */
    public record Cles(SecretKey requete, SecretKey reponse) {
    }

    /** Pourquoi une enveloppe est refusée. */
    public enum Raison {
        /** Pas une enveloppe (JSON, champs, base64, tailles, version). */
        FORME,
        /** Le tag ne correspond pas : mauvais secret, ou message modifié. */
        SECRET
    }

    /** Enveloppe refusée. */
    public static final class Refus extends Exception {
        private final Raison raison;

        public Refus(Raison raison, String message) {
            super(message);
            this.raison = raison;
        }

        public Raison raison() {
            return raison;
        }
    }

    /** Une enveloppe ouverte : son heure, son nonce (tel que transmis) et le texte clair. */
    public record Ouverte(long t, String n, String clair) {
    }

    // ── clés ──

    /** Les clés de requête et de réponse tirées du secret (32 octets). */
    public static Cles deriver(byte[] secret) {
        if (secret == null || secret.length != OCTETS_SECRET) {
            throw new IllegalArgumentException("le secret doit faire " + OCTETS_SECRET + " octets");
        }
        return new Cles(cle(secret, INFO_REQUETE), cle(secret, INFO_REPONSE));
    }

    private static SecretKey cle(byte[] secret, String info) {
        try {
            KDF hkdf = KDF.getInstance("HKDF-SHA256");
            // sans sel : HKDF prend alors 32 octets nuls (RFC 5869), comme crypto.hkdfSync de Node avec un sel vide
            return hkdf.deriveKey("AES", HKDFParameterSpec.ofExtract().addIKM(secret)
                    .thenExpand(info.getBytes(StandardCharsets.UTF_8), 32));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HKDF-SHA256 indisponible dans ce Java", e);
        }
    }

    // ── données associées ──

    public static String aadRequete(long t, String n) {
        return "leqg1|" + t + "|" + n;
    }

    public static String aadReponse(long tRequete, String nRequete) {
        return "leqg1|rep|" + tRequete + "|" + nRequete;
    }

    // ── sceller ──

    /** Enveloppe d'une requête (côté bot ; ici pour les tests et le faux bot). */
    public static String scellerRequete(Cles cles, long t, byte[] nonce, String clair) {
        String n = b64(nonce);
        return sceller(cles.requete(), t, nonce, aadRequete(t, n), clair);
    }

    /** Enveloppe de la réponse à la requête ({@code tRequete}, {@code nRequete}). */
    public static String scellerReponse(Cles cles, long tRequete, String nRequete, long t, byte[] nonce, String clair) {
        return sceller(cles.reponse(), t, nonce, aadReponse(tRequete, nRequete), clair);
    }

    private static String sceller(SecretKey cle, long t, byte[] nonce, String aad, String clair) {
        if (nonce == null || nonce.length != OCTETS_NONCE) {
            throw new IllegalArgumentException("nonce de " + OCTETS_NONCE + " octets attendu");
        }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, cle, new GCMParameterSpec(BITS_TAG, nonce));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] chiffre = c.doFinal(clair.getBytes(StandardCharsets.UTF_8));
            JsonObject o = new JsonObject();
            o.addProperty("v", VERSION);
            o.addProperty("t", t);
            o.addProperty("n", b64(nonce));
            o.addProperty("c", b64(chiffre));
            return o.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM indisponible", e);
        }
    }

    // ── ouvrir ──

    /** Ouvre une requête : la forme, puis le tag. N'examine pas l'heure (voir {@link AntiRejeu}). */
    public static Ouverte ouvrirRequete(Cles cles, String json) throws Refus {
        Brut b = lire(json);
        return new Ouverte(b.t, b.n, ouvrir(cles.requete(), b, aadRequete(b.t, b.n)));
    }

    /** Ouvre la réponse à la requête ({@code tRequete}, {@code nRequete}). */
    public static Ouverte ouvrirReponse(Cles cles, String json, long tRequete, String nRequete) throws Refus {
        Brut b = lire(json);
        return new Ouverte(b.t, b.n, ouvrir(cles.reponse(), b, aadReponse(tRequete, nRequete)));
    }

    private record Brut(long t, String n, byte[] nonce, byte[] chiffre) {
    }

    private static Brut lire(String json) throws Refus {
        JsonObject o;
        try {
            JsonElement e = JsonParser.parseString(json);
            if (!e.isJsonObject()) {
                throw new Refus(Raison.FORME, "pas un objet JSON");
            }
            o = e.getAsJsonObject();
        } catch (RuntimeException e) {
            throw new Refus(Raison.FORME, "JSON illisible");
        }
        long v = entier(o, "v");
        if (v != VERSION) {
            throw new Refus(Raison.FORME, "version " + v + " inconnue");
        }
        long t = entier(o, "t");
        String n = texte(o, "n");
        byte[] nonce = deb64(n);
        if (nonce.length != OCTETS_NONCE) {
            throw new Refus(Raison.FORME, "nonce de " + nonce.length + " octets");
        }
        byte[] chiffre = deb64(texte(o, "c"));
        if (chiffre.length < BITS_TAG / 8) {
            throw new Refus(Raison.FORME, "texte chiffré trop court");
        }
        return new Brut(t, n, nonce, chiffre);
    }

    private static String ouvrir(SecretKey cle, Brut b, String aad) throws Refus {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, cle, new GCMParameterSpec(BITS_TAG, b.nonce));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] clair = c.doFinal(b.chiffre);
            return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(clair)).toString();
        } catch (AEADBadTagException e) {
            throw new Refus(Raison.SECRET, "tag invalide (mauvais secret ou message modifié)");
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new Refus(Raison.FORME, "texte clair pas en UTF-8");
        } catch (GeneralSecurityException e) {
            throw new Refus(Raison.SECRET, "déchiffrement impossible : " + e.getClass().getSimpleName());
        }
    }

    private static long entier(JsonObject o, String cle) throws Refus {
        JsonElement e = o.get(cle);
        if (!(e instanceof JsonPrimitive p) || !p.isNumber()) {
            throw new Refus(Raison.FORME, "champ « " + cle + " » absent ou pas un nombre");
        }
        try {
            return p.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException ex) {
            throw new Refus(Raison.FORME, "champ « " + cle + " » pas un entier");
        }
    }

    private static String texte(JsonObject o, String cle) throws Refus {
        JsonElement e = o.get(cle);
        if (!(e instanceof JsonPrimitive p) || !p.isString()) {
            throw new Refus(Raison.FORME, "champ « " + cle + " » absent ou pas un texte");
        }
        return p.getAsString();
    }

    // ── base64url ──

    public static String b64(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static byte[] deb64(String s) throws Refus {
        try {
            return Base64.getUrlDecoder().decode(s);
        } catch (IllegalArgumentException e) {
            throw new Refus(Raison.FORME, "base64url invalide");
        }
    }
}
