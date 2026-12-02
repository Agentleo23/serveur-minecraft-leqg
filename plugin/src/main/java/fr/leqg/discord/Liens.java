package fr.leqg.discord;

import fr.leqg.core.stats.Fichiers;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Les comptes liés : Minecraft (UUID) ↔ Discord (identifiant), dans {@code plugins/LEQG/discord/liens.yml}
 * (docs/dev/DISCORD.md § 4.2). Le plugin fait foi ; le bot en garde une copie qu'il resynchronise.
 *
 * <ul>
 *   <li>Un compte Discord ↔ un seul compte Minecraft, et inversement (unicité des deux côtés, vérifiée aussi à la
 *       lecture : un doublon garde le lien le plus ancien, avec un avertissement).</li>
 *   <li>Écriture « tout ou rien », l'ancienne version gardée en {@code liens.yml.bak} ; un fichier illisible est
 *       mis de côté ({@code liens-illisible-<date>.yml}) et la copie {@code .bak} est relue à sa place.</li>
 * </ul>
 *
 * <p>Synchronisé (lu par les fils de l'API, modifié par le thread principal).</p>
 */
final class Liens {

    /**
     * Un lien.
     *
     * @param par l'admin qui l'a fait (« Léo (Discord) », « console »…), vide si le joueur l'a fait lui-même
     */
    record Lien(UUID uuid, String pseudo, String discord, String nomDiscord, long depuis, String par) {
    }

    enum Issue { LIE, DISCORD_DEJA_LIE, COMPTE_DEJA_LIE }

    private final Path fichier;
    private final Consumer<String> avert;
    private final Map<UUID, Lien> parUuid = new LinkedHashMap<>();
    private final Map<String, Lien> parDiscord = new LinkedHashMap<>();
    private long maj;
    private @Nullable String probleme;

    Liens(Path fichier, Consumer<String> avert) {
        this.fichier = fichier;
        this.avert = avert;
    }

    // ── lecture ──

    /** Lit le fichier (au démarrage du module). */
    synchronized void charger() {
        parUuid.clear();
        parDiscord.clear();
        probleme = null;
        if (!Files.exists(fichier)) {
            return;
        }
        try {
            lireTexte(Files.readString(fichier, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path cote = fichier.resolveSibling("liens-illisible-" + date + ".yml");
            try {
                Files.move(fichier, cote, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ex) {
                // il reste en place : il sera remplacé à la prochaine écriture
            }
            Path bak = fichier.resolveSibling(fichier.getFileName() + ".bak");
            boolean secours = false;
            parUuid.clear();
            parDiscord.clear();
            if (Files.exists(bak)) {
                try {
                    lireTexte(Files.readString(bak, StandardCharsets.UTF_8));
                    secours = true;
                } catch (IOException | InvalidConfigurationException | RuntimeException ex) {
                    parUuid.clear();
                    parDiscord.clear();
                }
            }
            probleme = "discord/liens.yml était illisible (" + e.getMessage() + ") : mis de côté en " + cote.getFileName()
                    + (secours ? ", liens relus dans liens.yml.bak" : ", aucun lien pour l'instant") ;
            avert.accept(probleme);
            if (secours) {
                ecrireMaintenant();
            }
        }
    }

    private void lireTexte(String texte) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(texte);
        maj = y.getLong("maj", 0);
        ConfigurationSection s = y.getConfigurationSection("liens");
        if (s == null) {
            return;
        }
        List<Lien> lus = new ArrayList<>();
        for (String k : s.getKeys(false)) {
            ConfigurationSection l = s.getConfigurationSection(k);
            UUID id;
            try {
                id = UUID.fromString(k);
            } catch (IllegalArgumentException e) {
                avert.accept("discord/liens.yml : « " + k + " » n'est pas un UUID : ignoré");
                continue;
            }
            if (l == null || !OperationsLiaison.idDiscordValide(l.getString("discord"))) {
                avert.accept("discord/liens.yml : lien de " + k + " sans identifiant Discord valable : ignoré");
                continue;
            }
            lus.add(new Lien(id, l.getString("pseudo", ""), l.getString("discord"), l.getString("nom-discord", ""),
                    l.getLong("depuis", 0), l.getString("par", "")));
        }
        lus.sort(Comparator.comparingLong(Lien::depuis));
        for (Lien x : lus) {
            if (parDiscord.containsKey(x.discord())) {
                avert.accept("discord/liens.yml : le compte Discord " + x.discord() + " était lié deux fois : seul le lien"
                        + " le plus ancien est gardé (" + parDiscord.get(x.discord()).pseudo() + ")");
                continue;
            }
            parUuid.put(x.uuid(), x);
            parDiscord.put(x.discord(), x);
        }
    }

    synchronized @Nullable String probleme() {
        return probleme;
    }

    synchronized @Nullable Lien parUuid(UUID id) {
        return parUuid.get(id);
    }

    synchronized @Nullable Lien parDiscord(String id) {
        return parDiscord.get(id);
    }

    synchronized @Nullable Lien parPseudo(String pseudo) {
        for (Lien l : parUuid.values()) {
            if (l.pseudo().equalsIgnoreCase(pseudo)) {
                return l;
            }
        }
        return null;
    }

    synchronized List<Lien> tous() {
        return List.copyOf(parUuid.values());
    }

    synchronized int taille() {
        return parUuid.size();
    }

    /** Heure (ms) de la dernière modification. */
    synchronized long maj() {
        return maj;
    }

    // ── modification ──

    /** Lie, si ni le compte Discord ni le compte Minecraft ne sont déjà liés. */
    synchronized Issue lier(Lien l) {
        if (parDiscord.containsKey(l.discord())) {
            return Issue.DISCORD_DEJA_LIE;
        }
        if (parUuid.containsKey(l.uuid())) {
            return Issue.COMPTE_DEJA_LIE;
        }
        parUuid.put(l.uuid(), l);
        parDiscord.put(l.discord(), l);
        maj = Math.max(maj + 1, System.currentTimeMillis());
        return Issue.LIE;
    }

    /** Retire le lien de ce compte Minecraft. @return le lien retiré, ou null */
    synchronized @Nullable Lien delierUuid(UUID id) {
        Lien l = parUuid.remove(id);
        if (l != null) {
            parDiscord.remove(l.discord());
            maj = Math.max(maj + 1, System.currentTimeMillis());
        }
        return l;
    }

    /** Retire le lien de ce compte Discord. @return le lien retiré, ou null */
    synchronized @Nullable Lien delierDiscord(String id) {
        Lien l = parDiscord.get(id);
        return l == null ? null : delierUuid(l.uuid());
    }

    /** Le joueur a changé de pseudo Minecraft : le lien affiche le nouveau. @return vrai s'il a changé */
    synchronized boolean majPseudo(UUID id, String pseudo) {
        Lien l = parUuid.get(id);
        if (l == null || l.pseudo().equals(pseudo)) {
            return false;
        }
        Lien n = new Lien(l.uuid(), pseudo, l.discord(), l.nomDiscord(), l.depuis(), l.par());
        parUuid.put(id, n);
        parDiscord.put(n.discord(), n);
        maj = Math.max(maj + 1, System.currentTimeMillis());
        return true;
    }

    // ── écriture ──

    /** Le contenu du fichier, à écrire hors du thread principal ({@link #ecrire}). */
    synchronized String contenu() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Comptes Discord liés aux comptes Minecraft (LEQG). Ne pas modifier à la main :",
                "« leqg discord liens » pour les voir, « leqg discord delier <pseudo> » pour en retirer un."));
        y.set("maj", maj);
        for (Lien l : parUuid.values()) {
            String k = "liens." + l.uuid();
            y.set(k + ".pseudo", l.pseudo());
            y.set(k + ".discord", l.discord());
            y.set(k + ".nom-discord", l.nomDiscord());
            y.set(k + ".depuis", l.depuis());
            if (!l.par().isEmpty()) {
                y.set(k + ".par", l.par());
            }
        }
        return y.saveToString();
    }

    /** Écrit ce contenu (tout ou rien), l'ancienne version gardée en {@code .bak}. N'importe quel fil (un à la fois). */
    void ecrire(String contenu) throws IOException {
        synchronized (fichier) {
            if (Files.exists(fichier)) {
                try {
                    Files.copy(fichier, fichier.resolveSibling(fichier.getFileName() + ".bak"),
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    // la copie de secours n'est qu'un plus
                }
            }
            Fichiers.ecrireAtomique(fichier, contenu.getBytes(StandardCharsets.UTF_8));
        }
    }

    private void ecrireMaintenant() {
        try {
            Fichiers.ecrireAtomique(fichier, contenu().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            avert.accept("discord/liens.yml non réécrit : " + e.getMessage());
        }
    }
}
