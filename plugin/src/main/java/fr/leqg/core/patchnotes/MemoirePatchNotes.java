package fr.leqg.core.patchnotes;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ce que le serveur se rappelle des notes de mise à jour, dans {@code plugins/LEQG/patchnotes/} :
 * <ul>
 *   <li>{@code annonces.yml} : les versions déjà envoyées au journal du module Discord ({@code annoncees}) ;</li>
 *   <li>{@code vus.yml} : pour chaque joueur (UUID), la dernière version dont il a vu les notes.</li>
 * </ul>
 * Écritures sûres (fichier temporaire puis remplacement). Un fichier illisible est mis de côté
 * ({@code .illisible}) et l'on repart de zéro, sans jamais planter. Thread principal (ou tests).
 */
public final class MemoirePatchNotes {

    public static final String ANNONCES = "annonces.yml";
    public static final String VUS = "vus.yml";

    private final Path dossier;
    private final Consumer<String> avert;
    private final Set<String> annoncees = new LinkedHashSet<>();
    private final Map<UUID, String> vus = new LinkedHashMap<>();
    private boolean premiereFois;

    public MemoirePatchNotes(Path dossier, Consumer<String> avert) {
        this.dossier = dossier;
        this.avert = avert;
    }

    /** Relit les deux fichiers. */
    public void charger() {
        annoncees.clear();
        vus.clear();
        Path a = dossier.resolve(ANNONCES);
        YamlConfiguration ya = lire(a);
        premiereFois = ya == null; // absent, ou abîmé (mis de côté) : comme la toute première fois
        if (ya != null) {
            for (String v : ya.getStringList("annoncees")) {
                if (!v.isBlank()) {
                    annoncees.add(v.strip());
                }
            }
        }
        YamlConfiguration yv = lire(dossier.resolve(VUS));
        ConfigurationSection s = yv == null ? null : yv.getConfigurationSection("joueurs");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                try {
                    String v = s.getString(k);
                    if (v != null && !v.isBlank()) {
                        vus.put(UUID.fromString(k), v.strip());
                    }
                } catch (IllegalArgumentException ignored) {
                    // clé qui n'est pas un UUID : oubliée
                }
            }
        }
    }

    private @Nullable YamlConfiguration lire(Path f) {
        if (!Files.exists(f)) {
            return null;
        }
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.loadFromString(Files.readString(f, StandardCharsets.UTF_8));
            return y;
        } catch (Exception e) {
            avert.accept("patchnotes/" + f.getFileName() + " illisible (" + e.getMessage() + ") : mis de côté, on repart de zéro");
            try {
                Files.move(f, f.resolveSibling(f.getFileName() + ".illisible"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // tant pis : il sera réécrit
            }
            return null;
        }
    }

    /** Pas encore de {@code annonces.yml} (toute première fois, ou fichier mis de côté). */
    public boolean premiereFois() {
        return premiereFois;
    }

    public Set<String> annoncees() {
        return Set.copyOf(annoncees);
    }

    /** Note des versions comme annoncées et écrit le fichier. @return false si l'écriture a échoué */
    public boolean noterAnnoncees(Collection<String> versions) {
        annoncees.addAll(versions);
        premiereFois = false;
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(java.util.List.of(
                "Versions de LEQG dont les notes de mise à jour ont déjà été envoyées au bot Discord.",
                "Écrit par le plugin : ne pas modifier (effacer une version la fait renvoyer au prochain démarrage)."));
        y.set("annoncees", java.util.List.copyOf(annoncees));
        return ecrire(dossier.resolve(ANNONCES), y);
    }

    public @Nullable String dernierVu(UUID id) {
        return vus.get(id);
    }

    /** Ce joueur a vu les notes jusqu'à cette version. @return false si l'écriture a échoué */
    public boolean noterVu(UUID id, String version) {
        String avant = vus.get(id);
        if (avant != null && PatchNotes.comparer(avant, version) >= 0) {
            return true;
        }
        vus.put(id, version);
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(java.util.List.of(
                "Pour chaque joueur (UUID) : la dernière version de LEQG dont il a vu les nouveautés en jeu.",
                "Écrit par le plugin : ne pas modifier."));
        for (Map.Entry<UUID, String> e : vus.entrySet()) {
            y.set("joueurs." + e.getKey(), e.getValue());
        }
        return ecrire(dossier.resolve(VUS), y);
    }

    private boolean ecrire(Path f, YamlConfiguration y) {
        try {
            Files.createDirectories(dossier);
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, y.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            avert.accept("patchnotes/" + f.getFileName() + " : écriture impossible (" + e.getMessage() + ")");
            return false;
        }
    }
}
