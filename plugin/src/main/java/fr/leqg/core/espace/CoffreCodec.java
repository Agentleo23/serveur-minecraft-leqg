package fr.leqg.core.espace;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import fr.leqg.core.TextUtil;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Le fichier d'un coffre de survie (logique pure, testée) : un JSON lisible par l'admin (en-tête : session, joueur,
 * état, date, raison, versions, résumé en français, empreinte SHA-256) et le contenu complet, en base64 d'un JSON
 * canonique (toujours écrit dans le même ordre, pour que {@code encode(decode(x))} redonne {@code x} octet pour
 * octet).
 *
 * <p>La lecture ne lève jamais d'exception : un fichier abîmé (empreinte fausse, JSON tronqué, vide, rempli de
 * zéros) donne un {@link Echec}, jamais un plantage ; un format plus récent que ce plugin est refusé (et gardé).
 * Un champ facultatif absent (ancien format) prend sa valeur par défaut, avec un avertissement.</p>
 */
public final class CoffreCodec {

    /** Format actuel des fichiers (un plugin plus ancien refuse un format plus récent, sans jamais le supprimer). */
    public static final int FORMAT = 1;

    private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();

    /** État d'un coffre, écrit dans son en-tête. */
    public enum EtatCoffre {
        /** Le joueur est aux mini-jeux : ce coffre tient son état de survie. */
        EN_COURS,
        /** Rendu au joueur (archivé, gardé 30 jours). */
        RENDU,
        /** Jamais appliqué (le départ n'a pas atteint la sauvegarde du joueur) : l'admin décide. */
        ORPHELIN,
        /** Départ annulé avant d'avoir rien changé (gardé pour mémoire). */
        ABANDONNE
    }

    /** Ce qui a empêché la lecture. */
    public enum Probleme {
        /** L'empreinte ne correspond pas au contenu (fichier abîmé). */
        CHECKSUM,
        /** Pas un coffre lisible (vide, tronqué, JSON invalide, champ indispensable absent). */
        ILLISIBLE,
        /** Écrit par une version plus récente de LEQG : refusé, gardé tel quel. */
        TROP_RECENT
    }

    /** L'en-tête du fichier (lisible sans décoder le contenu). */
    public record Entete(int format, String session, UUID joueur, String nom, EtatCoffre etat, String creeLe,
                         String raison, String plugin, String serveur, int donneesMc, String resume, String sha256) {
    }

    /** Résultat d'une lecture. */
    public sealed interface Lecture permits Ok, Echec {
    }

    public record Ok(Entete entete, CoffreSurvie coffre, List<String> avertissements) implements Lecture {
    }

    public record Echec(Probleme probleme, String detail) implements Lecture {
    }

    private CoffreCodec() {
    }

    // ════════════════════════════════════════════════════════════
    //  Écriture
    // ════════════════════════════════════════════════════════════

    /** Le fichier complet (UTF-8) du coffre, avec cet état. */
    public static byte[] encode(CoffreSurvie c, EtatCoffre etat) {
        String payload = COMPACT.toJson(payload(c));
        byte[] raw = payload.getBytes(StandardCharsets.UTF_8);
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        root.addProperty("session", c.meta().session());
        JsonObject joueur = new JsonObject();
        joueur.addProperty("uuid", c.meta().joueur().toString());
        joueur.addProperty("nom", c.meta().nom());
        root.add("joueur", joueur);
        root.addProperty("etat", etat.name());
        root.addProperty("cree-le", Instant.ofEpochMilli(c.meta().creeLe()).toString());
        root.addProperty("raison", c.meta().raison());
        JsonObject versions = new JsonObject();
        versions.addProperty("plugin", c.meta().versionPlugin());
        versions.addProperty("serveur", c.meta().versionServeur());
        versions.addProperty("donnees-mc", c.meta().donneesMc());
        root.add("versions", versions);
        root.addProperty("resume", resume(c));
        root.addProperty("sha256", sha256(raw));
        root.addProperty("contenu", Base64.getEncoder().encodeToString(raw));
        return (PRETTY.toJson(root) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    /** Le même fichier avec un autre état (le contenu et son empreinte ne changent pas). */
    public static byte[] avecEtat(Ok lu, EtatCoffre etat) {
        return encode(lu.coffre(), etat);
    }

    /** « 23 objets, 4 dans le coffre de l'Ender, niveau 12 — minecraft:overworld 103 64 -20 » (logique pure). */
    public static String resume(CoffreSurvie c) {
        CoffreSurvie.Lieu l = c.lieu();
        return TextUtil.count(c.objets().nbObjets(), "objet", "objets") + ", "
                + c.objets().nbEnder() + " dans le coffre de l'Ender, niveau " + c.corps().niveau() + ", "
                + String.format(Locale.ROOT, "%.1f", c.corps().vie()) + " de vie — " + l.monde() + " "
                + (long) Math.floor(l.x()) + " " + (long) Math.floor(l.y()) + " " + (long) Math.floor(l.z());
    }

    private static JsonObject payload(CoffreSurvie c) {
        JsonObject o = new JsonObject();
        CoffreSurvie.Meta m = c.meta();
        JsonObject meta = new JsonObject();
        meta.addProperty("session", m.session());
        meta.addProperty("joueur", m.joueur().toString());
        meta.addProperty("nom", m.nom());
        meta.addProperty("cree-le", m.creeLe());
        meta.addProperty("raison", m.raison());
        meta.addProperty("version-plugin", m.versionPlugin());
        meta.addProperty("version-serveur", m.versionServeur());
        meta.addProperty("donnees-mc", m.donneesMc());
        o.add("meta", meta);
        o.add("lieu", lieu(c.lieu()));
        CoffreSurvie.Objets ob = c.objets();
        JsonObject objets = new JsonObject();
        objets.addProperty("rangement", ob.rangement());
        objets.addProperty("armure", ob.armure());
        objets.addProperty("main-secondaire", ob.mainSecondaire());
        objets.addProperty("tenu", ob.tenu());
        objets.addProperty("taille", ob.taille());
        objets.addProperty("coffre-ender", ob.coffreEnder());
        objets.addProperty("nb-objets", ob.nbObjets());
        objets.addProperty("nb-ender", ob.nbEnder());
        o.add("objets", objets);
        o.add("corps", corps(c.corps()));
        JsonObject attributs = new JsonObject();
        new TreeMap<>(c.attributs()).forEach((k, v) -> attributs.add(k, num(v)));
        o.add("attributs", attributs);
        o.add("modificateurs", strings(c.modificateurs()));
        JsonArray effets = new JsonArray();
        for (CoffreSurvie.Effet e : c.effets()) {
            effets.add(effet(e));
        }
        o.add("effets", effets);
        JsonObject stats = new JsonObject();
        new TreeMap<>(c.statistiques()).forEach(stats::addProperty);
        o.add("statistiques", stats);
        if (c.derniereMort() != null) {
            o.add("derniere-mort", lieu(c.derniereMort()));
        }
        if (c.reapparition() != null) {
            o.add("reapparition", lieu(c.reapparition()));
        }
        o.add("etiquettes", strings(c.etiquettes()));
        return o;
    }

    private static JsonObject lieu(CoffreSurvie.Lieu l) {
        JsonObject o = new JsonObject();
        o.addProperty("monde", l.monde());
        o.addProperty("nom-monde", l.nomMonde());
        if (l.uid() != null) {
            o.addProperty("uid", l.uid());
        }
        o.add("x", num(l.x()));
        o.add("y", num(l.y()));
        o.add("z", num(l.z()));
        o.add("yaw", num(l.yaw()));
        o.add("pitch", num(l.pitch()));
        return o;
    }

    private static JsonObject corps(CoffreSurvie.Corps k) {
        JsonObject o = new JsonObject();
        o.addProperty("niveau", k.niveau());
        o.add("progression", num(k.progression()));
        o.addProperty("experience-totale", k.experienceTotale());
        o.addProperty("delai-experience", k.delaiExperience());
        o.add("vie", num(k.vie()));
        o.add("absorption", num(k.absorption()));
        o.addProperty("faim", k.faim());
        o.add("saturation", num(k.saturation()));
        o.add("epuisement", num(k.epuisement()));
        o.addProperty("vitesse-faim", k.vitesseFaim());
        o.addProperty("regen-rassasie", k.regenRassasie());
        o.addProperty("regen-non-rassasie", k.regenNonRassasie());
        o.addProperty("air", k.air());
        o.addProperty("air-max", k.airMax());
        o.addProperty("feu", k.feu());
        o.addProperty("feu-visuel", k.feuVisuel());
        o.addProperty("gel", k.gel());
        o.add("chute", num(k.chute()));
        o.add("vx", num(k.vx()));
        o.add("vy", num(k.vy()));
        o.add("vz", num(k.vz()));
        o.addProperty("fleches", k.fleches());
        o.addProperty("dards", k.dards());
        o.addProperty("sans-degats", k.sansDegats());
        o.addProperty("delai-portail", k.delaiPortail());
        o.addProperty("mode-de-jeu", k.modeDeJeu());
        o.addProperty("vol-autorise", k.volAutorise());
        o.addProperty("en-vol", k.enVol());
        o.add("vitesse-vol", num(k.vitesseVol()));
        o.add("vitesse-marche", num(k.vitesseMarche()));
        o.addProperty("degats-chute-en-vol", k.degatsChuteEnVol());
        o.addProperty("avertissement-warden", k.avertissementWarden());
        o.addProperty("delai-warden", k.delaiWarden());
        o.addProperty("depuis-warden", k.depuisWarden());
        o.addProperty("graine-enchantement", k.graineEnchantement());
        o.addProperty("brille", k.brille());
        o.addProperty("invisible", k.invisible());
        o.addProperty("invulnerable", k.invulnerable());
        o.addProperty("silencieux", k.silencieux());
        o.addProperty("gravite", k.gravite());
        o.addProperty("collision", k.collision());
        return o;
    }

    private static JsonObject effet(CoffreSurvie.Effet e) {
        JsonObject o = new JsonObject();
        o.addProperty("type", e.type());
        o.addProperty("duree", e.duree());
        o.addProperty("amplificateur", e.amplificateur());
        o.addProperty("ambiant", e.ambiant());
        o.addProperty("particules", e.particules());
        o.addProperty("icone", e.icone());
        if (e.cache() != null) {
            o.add("cache", effet(e.cache()));
        }
        return o;
    }

    /** Un nombre ; NaN et l'infini (jamais attendus) sont écrits en texte, pour rester un JSON valide. */
    private static JsonPrimitive num(double v) {
        return Double.isFinite(v) ? new JsonPrimitive(v) : new JsonPrimitive(Double.toString(v));
    }

    private static JsonArray strings(List<String> list) {
        JsonArray a = new JsonArray();
        list.forEach(a::add);
        return a;
    }

    // ════════════════════════════════════════════════════════════
    //  Lecture
    // ════════════════════════════════════════════════════════════

    /** Lit un fichier de coffre. Ne lève jamais d'exception. */
    public static Lecture decode(byte[] data) {
        try {
            return decodeOrThrow(data);
        } catch (StackOverflowError e) {
            return new Echec(Probleme.ILLISIBLE, "imbrication excessive");
        } catch (RuntimeException e) {
            return new Echec(Probleme.ILLISIBLE, e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " : " + abrege(e.getMessage())));
        }
    }

    private static Lecture decodeOrThrow(byte[] data) {
        if (data == null || data.length == 0) {
            return new Echec(Probleme.ILLISIBLE, "fichier vide");
        }
        JsonElement parsed = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) {
            return new Echec(Probleme.ILLISIBLE, "pas un objet JSON");
        }
        JsonObject root = parsed.getAsJsonObject();
        if (!root.has("format") || !root.get("format").isJsonPrimitive()) {
            return new Echec(Probleme.ILLISIBLE, "format absent");
        }
        int format = root.get("format").getAsInt();
        if (format > FORMAT) {
            return new Echec(Probleme.TROP_RECENT, "format " + format + " (ce plugin lit jusqu'au format " + FORMAT
                    + ") : écrit par une version plus récente de LEQG");
        }
        if (format < 1) {
            return new Echec(Probleme.ILLISIBLE, "format " + format + " inconnu");
        }
        String contenu = string(root, "contenu", null);
        String sha = string(root, "sha256", null);
        if (contenu == null || sha == null) {
            return new Echec(Probleme.ILLISIBLE, "contenu ou empreinte absents");
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(contenu);
        } catch (IllegalArgumentException e) {
            return new Echec(Probleme.CHECKSUM, "contenu abîmé (base64 invalide)");
        }
        if (!sha256(raw).equalsIgnoreCase(sha)) {
            return new Echec(Probleme.CHECKSUM, "l'empreinte SHA-256 ne correspond pas au contenu");
        }
        List<String> warnings = new ArrayList<>();
        JsonElement pe = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8));
        if (!pe.isJsonObject()) {
            return new Echec(Probleme.ILLISIBLE, "contenu : pas un objet JSON");
        }
        JsonObject p = pe.getAsJsonObject();
        JsonObject meta = obj(p, "meta");
        JsonObject lieu = obj(p, "lieu");
        JsonObject objets = obj(p, "objets");
        if (meta == null || lieu == null || objets == null) {
            return new Echec(Probleme.ILLISIBLE, "contenu incomplet (meta, lieu ou objets absents)");
        }
        String session = string(meta, "session", null);
        String uuid = string(meta, "joueur", null);
        if (session == null || uuid == null) {
            return new Echec(Probleme.ILLISIBLE, "session ou joueur absents");
        }
        UUID joueur = UUID.fromString(uuid);
        // l'en-tête doit parler du même coffre que le contenu
        JsonObject hj = obj(root, "joueur");
        if (!session.equals(string(root, "session", null)) || hj == null || !uuid.equals(string(hj, "uuid", null))) {
            return new Echec(Probleme.CHECKSUM, "l'en-tête ne correspond pas au contenu (session ou joueur)");
        }
        Reader r = new Reader(warnings);
        CoffreSurvie.Meta m = new CoffreSurvie.Meta(session, joueur, r.str(meta, "nom", "?", "meta"),
                r.lng(meta, "cree-le", 0L, "meta"), r.str(meta, "raison", "COMMANDE", "meta"),
                r.str(meta, "version-plugin", "?", "meta"), r.str(meta, "version-serveur", "?", "meta"),
                r.integer(meta, "donnees-mc", 0, "meta"));
        CoffreSurvie.Lieu l = lieu(lieu, r, "lieu", true);
        if (l == null) {
            return new Echec(Probleme.ILLISIBLE, "lieu incomplet");
        }
        String rangement = string(objets, "rangement", null);
        String armure = string(objets, "armure", null);
        String main = string(objets, "main-secondaire", null);
        String ender = string(objets, "coffre-ender", null);
        if (rangement == null || armure == null || main == null || ender == null) {
            return new Echec(Probleme.ILLISIBLE, "objets incomplets (inventaire, armure, main secondaire ou coffre de"
                    + " l'Ender absents)");
        }
        CoffreSurvie.Objets ob = new CoffreSurvie.Objets(rangement, armure, main, r.integer(objets, "tenu", 0, "objets"),
                r.integer(objets, "taille", 41, "objets"), ender, r.integer(objets, "nb-objets", 0, "objets"),
                r.integer(objets, "nb-ender", 0, "objets"));
        CoffreSurvie.Corps k = corps(obj(p, "corps"), r);
        Map<String, Double> attributs = new TreeMap<>();
        JsonObject at = obj(p, "attributs");
        if (at == null) {
            warnings.add("attributs absents : valeurs du joueur gardées");
        } else {
            for (Map.Entry<String, JsonElement> e : at.entrySet()) {
                attributs.put(e.getKey(), number(e.getValue()));
            }
        }
        List<String> modifs = r.strings(p, "modificateurs");
        List<CoffreSurvie.Effet> effets = new ArrayList<>();
        JsonElement ef = p.get("effets");
        if (ef != null && ef.isJsonArray()) {
            for (JsonElement e : ef.getAsJsonArray()) {
                effets.add(effet(e.getAsJsonObject(), r, 0));
            }
        } else {
            warnings.add("effets absents : aucun effet remis");
        }
        Map<String, Integer> stats = new TreeMap<>();
        JsonObject st = obj(p, "statistiques");
        if (st == null) {
            warnings.add("statistiques absentes : celles du joueur gardées");
        } else {
            for (Map.Entry<String, JsonElement> e : st.entrySet()) {
                stats.put(e.getKey(), e.getValue().getAsInt());
            }
        }
        JsonObject dm = obj(p, "derniere-mort");
        JsonObject re = obj(p, "reapparition");
        CoffreSurvie c = new CoffreSurvie(m, l, ob, k, attributs, modifs, effets, stats,
                dm == null ? null : lieu(dm, r, "derniere-mort", false),
                re == null ? null : lieu(re, r, "reapparition", false), r.strings(p, "etiquettes"));
        EtatCoffre etat;
        try {
            etat = EtatCoffre.valueOf(string(root, "etat", "EN_COURS"));
        } catch (IllegalArgumentException e) {
            warnings.add("état « " + string(root, "etat", "") + " » inconnu : EN_COURS");
            etat = EtatCoffre.EN_COURS;
        }
        JsonObject versions = obj(root, "versions");
        Entete h = new Entete(format, session, joueur, hj.has("nom") ? string(hj, "nom", "?") : m.nom(), etat,
                string(root, "cree-le", ""), string(root, "raison", m.raison()),
                versions == null ? m.versionPlugin() : string(versions, "plugin", m.versionPlugin()),
                versions == null ? m.versionServeur() : string(versions, "serveur", m.versionServeur()),
                m.donneesMc(), string(root, "resume", resume(c)), sha.toLowerCase(Locale.ROOT));
        return new Ok(h, c, List.copyOf(warnings));
    }

    private static CoffreSurvie.@Nullable Lieu lieu(JsonObject o, Reader r, String where, boolean required) {
        String monde = string(o, "monde", null);
        if (monde == null || !o.has("x") || !o.has("y") || !o.has("z")) {
            if (required) {
                return null;
            }
            r.warnings.add(where + " incomplet : ignoré");
            return null;
        }
        return new CoffreSurvie.Lieu(monde, r.str(o, "nom-monde", monde, where), string(o, "uid", null),
                number(o.get("x")), number(o.get("y")), number(o.get("z")), (float) r.dbl(o, "yaw", 0, where),
                (float) r.dbl(o, "pitch", 0, where));
    }

    private static CoffreSurvie.Corps corps(@Nullable JsonObject o, Reader r) {
        CoffreSurvie.Corps d = CoffreSurvie.Corps.neuf();
        if (o == null) {
            r.warnings.add("corps absent : valeurs d'un joueur neuf");
            return d;
        }
        String w = "corps";
        return new CoffreSurvie.Corps(
                r.integer(o, "niveau", d.niveau(), w), (float) r.dbl(o, "progression", d.progression(), w),
                r.integer(o, "experience-totale", d.experienceTotale(), w),
                r.integer(o, "delai-experience", d.delaiExperience(), w),
                r.dbl(o, "vie", d.vie(), w), r.dbl(o, "absorption", d.absorption(), w),
                r.integer(o, "faim", d.faim(), w), (float) r.dbl(o, "saturation", d.saturation(), w),
                (float) r.dbl(o, "epuisement", d.epuisement(), w),
                r.integer(o, "vitesse-faim", d.vitesseFaim(), w), r.integer(o, "regen-rassasie", d.regenRassasie(), w),
                r.integer(o, "regen-non-rassasie", d.regenNonRassasie(), w),
                r.integer(o, "air", d.air(), w), r.integer(o, "air-max", d.airMax(), w), r.integer(o, "feu", d.feu(), w),
                r.str(o, "feu-visuel", d.feuVisuel(), w), r.integer(o, "gel", d.gel(), w),
                (float) r.dbl(o, "chute", d.chute(), w),
                r.dbl(o, "vx", d.vx(), w), r.dbl(o, "vy", d.vy(), w), r.dbl(o, "vz", d.vz(), w),
                r.integer(o, "fleches", d.fleches(), w), r.integer(o, "dards", d.dards(), w),
                r.integer(o, "sans-degats", d.sansDegats(), w), r.integer(o, "delai-portail", d.delaiPortail(), w),
                r.str(o, "mode-de-jeu", d.modeDeJeu(), w), r.bool(o, "vol-autorise", d.volAutorise(), w),
                r.bool(o, "en-vol", d.enVol(), w), (float) r.dbl(o, "vitesse-vol", d.vitesseVol(), w),
                (float) r.dbl(o, "vitesse-marche", d.vitesseMarche(), w),
                r.str(o, "degats-chute-en-vol", d.degatsChuteEnVol(), w),
                r.integer(o, "avertissement-warden", d.avertissementWarden(), w),
                r.integer(o, "delai-warden", d.delaiWarden(), w), r.integer(o, "depuis-warden", d.depuisWarden(), w),
                r.integer(o, "graine-enchantement", d.graineEnchantement(), w),
                r.bool(o, "brille", d.brille(), w), r.bool(o, "invisible", d.invisible(), w),
                r.bool(o, "invulnerable", d.invulnerable(), w), r.bool(o, "silencieux", d.silencieux(), w),
                r.bool(o, "gravite", d.gravite(), w), r.bool(o, "collision", d.collision(), w));
    }

    private static CoffreSurvie.Effet effet(JsonObject o, Reader r, int depth) {
        if (depth > 16) {
            throw new IllegalStateException("effets cachés imbriqués trop profondément");
        }
        String type = string(o, "type", null);
        if (type == null) {
            throw new IllegalStateException("effet sans type");
        }
        JsonObject cache = obj(o, "cache");
        return new CoffreSurvie.Effet(type, r.integer(o, "duree", 0, "effets"), r.integer(o, "amplificateur", 0, "effets"),
                r.bool(o, "ambiant", false, "effets"), r.bool(o, "particules", true, "effets"),
                r.bool(o, "icone", true, "effets"), cache == null ? null : effet(cache, r, depth + 1));
    }

    /** Lecture tolérante des champs facultatifs : la valeur par défaut, avec un avertissement, si le champ manque. */
    private record Reader(List<String> warnings) {

        private boolean missing(JsonObject o, String key, String where) {
            JsonElement e = o.get(key);
            if (e == null || e.isJsonNull()) {
                warnings.add(where + "." + key + " absent : valeur par défaut");
                return true;
            }
            return false;
        }

        int integer(JsonObject o, String key, int def, String where) {
            return missing(o, key, where) ? def : o.get(key).getAsInt();
        }

        long lng(JsonObject o, String key, long def, String where) {
            return missing(o, key, where) ? def : o.get(key).getAsLong();
        }

        double dbl(JsonObject o, String key, double def, String where) {
            return missing(o, key, where) ? def : number(o.get(key));
        }

        boolean bool(JsonObject o, String key, boolean def, String where) {
            return missing(o, key, where) ? def : o.get(key).getAsBoolean();
        }

        String str(JsonObject o, String key, String def, String where) {
            return missing(o, key, where) ? def : o.get(key).getAsString();
        }

        List<String> strings(JsonObject o, String key) {
            JsonElement e = o.get(key);
            if (e == null || !e.isJsonArray()) {
                warnings.add(key + " absent : liste vide");
                return List.of();
            }
            List<String> out = new ArrayList<>();
            for (JsonElement x : e.getAsJsonArray()) {
                out.add(x.getAsString());
            }
            return out;
        }
    }

    private static double number(JsonElement e) {
        JsonPrimitive p = e.getAsJsonPrimitive();
        if (p.isString()) {
            return Double.parseDouble(p.getAsString()); // « NaN », « Infinity »
        }
        return p.getAsDouble();
    }

    private static @Nullable JsonObject obj(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static String string(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    private static String abrege(String s) {
        return s.length() > 120 ? s.substring(0, 120) + "…" : s;
    }

    /** Empreinte SHA-256 en hexadécimal minuscule. */
    public static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
