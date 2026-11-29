package fr.leqg.minijeux.monde;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import io.papermc.paper.math.Position;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Les arènes : un monde jetable par partie, de clé {@code leqg:partie_<jeu>_<n>}, généré par le code du jeu, jamais
 * enregistré, déchargé puis supprimé à la fin de la partie. Au démarrage du module, toute arène restée sur le disque
 * (arrêt brutal) est supprimée.
 */
public final class Arenes {

    static final String PREFIXE = "partie_";
    static final Pattern NOM = Pattern.compile("^partie_[a-z0-9_]+$");

    private final LeqgPlugin plugin;
    private final AtomicInteger compteur = new AtomicInteger();
    private int creees;
    private int supprimees;
    private long dernierCreationMs;
    private final List<String> erreurs = new ArrayList<>();

    public Arenes(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    /** Clé d'une nouvelle arène (aucun monde chargé ni dossier ne l'utilise). */
    NamespacedKey nouvelleCle(String jeu, @Nullable Path dossierLeqg) {
        while (true) {
            String key = PREFIXE + jeu + "_" + compteur.incrementAndGet();
            NamespacedKey k = new NamespacedKey(Espaces.NAMESPACE, key);
            if (Bukkit.getWorld(k) == null && (dossierLeqg == null || !Files.exists(dossierLeqg.resolve(key)))) {
                return k;
            }
        }
    }

    /**
     * Crée l'arène d'une partie (thread principal : quelques dizaines de millisecondes), réglée pour ce jeu.
     *
     * @param dossierLeqg le dossier des mondes leqg (à côté du salon), pour éviter un nom déjà pris
     */
    public World creer(String jeu, PlanArene plan, Regles regles, long graine, @Nullable Path dossierLeqg,
                       boolean tempsDuMonde) {
        long t0 = System.nanoTime();
        NamespacedKey key = nouvelleCle(jeu, dossierLeqg);
        if (plan.generateur() instanceof Generateur g) {
            g.prechauffer(); // les états des blocs d'une carte détaillée, lus ici plutôt que pendant la génération
        }
        PlanArene.Point s = plan.spectateurs();
        World w = WorldCreator.ofKey(key)
                .environment(World.Environment.NORMAL)
                .generator(plan.generateur())
                .biomeProvider(new Generateur.UnBiome())
                .generateStructures(false)
                .bonusChest(false)
                .seed(graine)
                .forcedSpawnPosition(Position.block((int) Math.floor(s.x()), (int) Math.floor(s.y()),
                        (int) Math.floor(s.z())), s.yaw(), s.pitch())
                .createWorld();
        if (w == null) {
            throw new IllegalStateException("arène " + key + " non créée");
        }
        w.setAutoSave(false);
        ReglesMonde.appliquerArene(w, regles, tempsDuMonde);
        WorldBorder border = w.getWorldBorder();
        border.setCenter(plan.centreX(), plan.centreZ());
        border.setSize(plan.bordure());
        border.setWarningDistance(0);
        creees++;
        dernierCreationMs = (System.nanoTime() - t0) / 1_000_000;
        return w;
    }

    /**
     * Décharge l'arène (sans l'enregistrer) et supprime son dossier en arrière-plan. Les joueurs doivent déjà en
     * être sortis.
     *
     * @return false si le monde n'a pas pu être déchargé (il le sera au prochain démarrage)
     */
    public boolean supprimer(World w, boolean async) {
        if (!Espaces.isMiniJeux(w) || !w.getKey().getKey().startsWith(PREFIXE)) {
            throw new IllegalStateException("refus de supprimer le monde " + w.getName() + " (pas une arène)");
        }
        Path folder = w.getWorldPath();
        for (Player p : w.getPlayers()) {
            plugin.getLogger().warning("Arène " + w.getName() + " : " + p.getName() + " y est encore, renvoyé au salon.");
        }
        boolean ok = Bukkit.unloadWorld(w, false);
        if (!ok) {
            erreurs.add("arène " + w.getName() + " non déchargée");
            return false;
        }
        Runnable delete = () -> {
            try {
                supprimerDossier(folder);
                supprimees++;
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Dossier de l'arène " + folder + " non supprimé (il le sera au"
                        + " prochain démarrage)", e);
            }
        };
        if (async && plugin.isEnabled()) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, delete);
        } else {
            delete.run();
        }
        return true;
    }

    /** Supprime les arènes restées d'un arrêt brutal (dossiers partie_* à côté du salon). */
    public int nettoyerRestes(@Nullable Path dossierLeqg, org.bukkit.Location salon) {
        int n = 0;
        for (World w : new ArrayList<>(Bukkit.getWorlds())) {
            if (Espaces.isMiniJeux(w) && w.getKey().getKey().startsWith(PREFIXE)) {
                for (Player p : w.getPlayers()) {
                    p.teleport(salon); // dans le même espace : vers le salon
                }
                if (Bukkit.unloadWorld(w, false)) {
                    n++;
                }
            }
        }
        if (dossierLeqg == null || !Files.isDirectory(dossierLeqg)) {
            return n;
        }
        try (var s = Files.list(dossierLeqg)) {
            for (Path p : s.toList()) {
                String name = p.getFileName().toString();
                if (Files.isDirectory(p) && NOM.matcher(name).matches()) {
                    try {
                        supprimerDossier(p);
                        n++;
                    } catch (IOException e) {
                        plugin.getLogger().log(Level.WARNING, "Ancienne arène " + p + " non supprimée", e);
                    }
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Liste des anciennes arènes", e);
        }
        return n;
    }

    /** Suppression récursive (seulement sous un dossier « partie_* »). */
    static void supprimerDossier(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        if (!NOM.matcher(folder.getFileName().toString()).matches()) {
            throw new IOException("refus de supprimer " + folder + " (pas une arène)");
        }
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public int creees() {
        return creees;
    }

    public int supprimees() {
        return supprimees;
    }

    public long dernierCreationMs() {
        return dernierCreationMs;
    }

    public List<String> erreurs() {
        return List.copyOf(erreurs);
    }
}
