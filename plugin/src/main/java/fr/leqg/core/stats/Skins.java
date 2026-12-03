package fr.leqg.core.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Le skin vu en jeu de chaque joueur (2.5.2, docs/dev/DISCORD.md § 14.10) : l'adresse de sa texture sur
 * {@code textures.minecraft.net} et son modèle ({@code classic} ou {@code slim}), pour que le bot Discord dessine la
 * vraie tête du joueur sur la carte de {@code /stat}.
 *
 * <p>La source est la propriété {@code textures} du profil du joueur connecté : c'est elle que SkinsRestorer remplace,
 * donc elle donne le skin que les autres voient vraiment (Mojang ne connaît pas un skin posé par {@code /skin set}).
 * La dernière valeur vue est gardée dans {@code plugins/LEQG/stats/skins.json} pour les joueurs hors ligne. Un profil
 * sans textures (serveur hors ligne, banc de test) n'efface jamais la valeur gardée.</p>
 *
 * <p>Sûr entre threads : la table est concurrente ; {@link #noter} est appelé sur le thread principal (lecture du
 * profil), {@link #sauver} sur le fil des stats.</p>
 */
public final class Skins {

    /** Le seul hôte accepté (et le bot applique la même règle). */
    public static final String HOTE = "textures.minecraft.net";
    private static final Pattern HEX = Pattern.compile("[0-9a-fA-F]{1,128}");
    /** Une propriété textures de Mojang fait ~500 caractères ; au-delà de 32 Kio, ce n'est pas un vrai profil. */
    private static final int TAILLE_MAX = 32 * 1024;

    /** Un skin : adresse en {@code https://textures.minecraft.net/texture/<hex>} et modèle {@code classic|slim}. */
    public record Skin(String url, String modele) {

        public JsonObject enJson() {
            JsonObject o = new JsonObject();
            o.addProperty("url", url);
            o.addProperty("modele", modele);
            return o;
        }
    }

    private final Path fichier;
    private final Consumer<String> avert;
    private final Map<UUID, Skin> skins = new ConcurrentHashMap<>();
    /** La dernière valeur brute lue par joueur : on ne décode que si elle change. */
    private final Map<UUID, String> derniereBrute = new ConcurrentHashMap<>();
    private final AtomicBoolean sale = new AtomicBoolean();

    public Skins(Path fichier, Consumer<String> avert) {
        this.fichier = fichier;
        this.avert = avert;
    }

    // ════════════════════════════════════════════════════════════
    //  Décodage (pur)
    // ════════════════════════════════════════════════════════════

    /**
     * L'adresse d'une texture, si elle est sur {@code textures.minecraft.net} : {@code http} devient {@code https} ;
     * chemin {@code /texture/<hex de 1 à 128>} ; ni port, ni identifiant, ni paramètres. {@code null} sinon.
     */
    public static @Nullable String urlValide(@Nullable String brute) {
        if (brute == null || brute.length() > 300) {
            return null;
        }
        URI u;
        try {
            u = new URI(brute.strip());
        } catch (URISyntaxException e) {
            return null;
        }
        String schema = u.getScheme();
        if (schema == null || !(schema.equalsIgnoreCase("https") || schema.equalsIgnoreCase("http"))) {
            return null;
        }
        if (u.getHost() == null || !u.getHost().equalsIgnoreCase(HOTE) || u.getPort() != -1
                || u.getRawUserInfo() != null || u.getRawQuery() != null || u.getRawFragment() != null) {
            return null;
        }
        String chemin = u.getRawPath();
        if (chemin == null || !chemin.startsWith("/texture/")) {
            return null;
        }
        String hex = chemin.substring("/texture/".length());
        if (!HEX.matcher(hex).matches()) {
            return null;
        }
        return "https://" + HOTE + "/texture/" + hex;
    }

    /**
     * Le skin d'une propriété {@code textures} (base64 d'un JSON {@code {"textures":{"SKIN":{"url":…,
     * "metadata":{"model":"slim"}}}}}) ; {@code null} si elle est absente, abîmée ou pointe ailleurs.
     */
    public static @Nullable Skin depuisTextures(@Nullable String base64) {
        if (base64 == null || base64.isBlank() || base64.length() > TAILLE_MAX) {
            return null;
        }
        byte[] json;
        try {
            json = Base64.getMimeDecoder().decode(base64.strip());
        } catch (IllegalArgumentException e) {
            try {
                json = Base64.getUrlDecoder().decode(base64.strip());
            } catch (IllegalArgumentException e2) {
                return null;
            }
        }
        try {
            JsonElement racine = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
            if (!(racine instanceof JsonObject o) || !(o.get("textures") instanceof JsonObject t)
                    || !(t.get("SKIN") instanceof JsonObject skin)) {
                return null;
            }
            if (!(skin.get("url") instanceof JsonElement ue) || !ue.isJsonPrimitive()) {
                return null;
            }
            String url = urlValide(ue.getAsString());
            if (url == null) {
                return null;
            }
            String modele = "classic";
            if (skin.get("metadata") instanceof JsonObject m && m.get("model") instanceof JsonElement me
                    && me.isJsonPrimitive() && "slim".equalsIgnoreCase(me.getAsString())) {
                modele = "slim";
            }
            return new Skin(url, modele);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Vrai si la propriété {@code textures} est bien lisible ({@code {"textures":{…}}}) mais sans {@code SKIN} : le
     * joueur a le skin par défaut. Faux si elle est abîmée (on ne sait rien : on ne touche à rien).
     */
    static boolean sansSkin(@Nullable String base64) {
        if (base64 == null || base64.isBlank() || base64.length() > TAILLE_MAX) {
            return false;
        }
        try {
            byte[] json = Base64.getMimeDecoder().decode(base64.strip());
            JsonElement racine = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
            return racine instanceof JsonObject o && o.get("textures") instanceof JsonObject t && !t.has("SKIN");
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Table des skins
    // ════════════════════════════════════════════════════════════

    /**
     * Note la propriété {@code textures} vue sur le profil d'un joueur ({@code null} : pas de textures, la valeur
     * gardée reste). @return vrai si le skin gardé a changé
     */
    public boolean noter(UUID id, @Nullable String texturesBase64) {
        if (texturesBase64 == null || texturesBase64.isEmpty()) {
            return false;
        }
        if (texturesBase64.equals(derniereBrute.get(id))) {
            return false; // déjà vue (le profil ne change que si SkinsRestorer ou Mojang le remplace)
        }
        derniereBrute.put(id, texturesBase64);
        Skin s = depuisTextures(texturesBase64);
        if (s == null) {
            // textures lisibles mais sans SKIN : le joueur a le skin par défaut (compte sans skin, ou « /skin clear »
            // de SkinsRestorer) ; l'ancien skin gardé n'est plus le bon, on l'oublie (le bot dessine alors son repli)
            if (sansSkin(texturesBase64) && skins.remove(id) != null) {
                sale.set(true);
                return true;
            }
            return false;
        }
        Skin avant = skins.put(id, s);
        if (!s.equals(avant)) {
            sale.set(true);
            return true;
        }
        return false;
    }

    /** Le dernier skin vu de ce joueur, ou {@code null}. */
    public @Nullable Skin de(UUID id) {
        return skins.get(id);
    }

    /** Le joueur se déconnecte : sa valeur brute est oubliée (le skin, lui, reste). */
    public void oublierBrute(UUID id) {
        derniereBrute.remove(id);
    }

    // ── disque ──

    /** Lit {@code skins.json} (au démarrage) ; abîmé : mis de côté en {@code .illisible}, avertissement, on repart de zéro. */
    public void charger() {
        String texte;
        try {
            texte = Files.readString(fichier, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return;
        } catch (IOException e) {
            avert.accept("stats/skins.json illisible : " + e.getMessage());
            return;
        }
        try {
            JsonObject o = JsonParser.parseString(texte).getAsJsonObject();
            JsonObject js = o.get("joueurs") instanceof JsonObject j ? j : o;
            for (Map.Entry<String, JsonElement> e : js.entrySet()) {
                UUID id;
                try {
                    id = UUID.fromString(e.getKey());
                } catch (IllegalArgumentException ex) {
                    continue;
                }
                if (!(e.getValue() instanceof JsonObject x) || !(x.get("url") instanceof JsonElement u)
                        || !u.isJsonPrimitive()) {
                    continue;
                }
                String url = urlValide(u.getAsString());
                if (url == null) {
                    continue;
                }
                String modele = x.get("modele") instanceof JsonElement m && m.isJsonPrimitive()
                        && "slim".equalsIgnoreCase(m.getAsString()) ? "slim" : "classic";
                skins.put(id, new Skin(url, modele));
            }
        } catch (RuntimeException e) {
            avert.accept("stats/skins.json illisible (" + e.getMessage() + ") : mis de côté en skins.json.illisible, "
                    + "les skins seront relus à la prochaine connexion de chacun");
            try {
                Files.move(fichier, fichier.resolveSibling(fichier.getFileName() + ".illisible"),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ex) {
                // il sera réécrit à la prochaine sauvegarde
            }
        }
    }

    /** Écrit le fichier s'il a changé (hors du thread principal de préférence). @return vrai si écrit */
    public synchronized boolean sauver() {
        if (!sale.getAndSet(false)) {
            return false;
        }
        JsonObject js = new JsonObject();
        new TreeMap<>(skins).forEach((id, s) -> js.add(id.toString(), s.enJson()));
        JsonObject o = new JsonObject();
        o.addProperty("version", 1);
        o.add("joueurs", js);
        try {
            Fichiers.ecrireAtomique(fichier, o.toString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException | RuntimeException e) {
            sale.set(true);
            avert.accept("stats/skins.json non écrit : " + e.getMessage());
            return false;
        }
    }

    /** Pour les tests et le diagnostic. */
    public int taille() {
        return skins.size();
    }
}
