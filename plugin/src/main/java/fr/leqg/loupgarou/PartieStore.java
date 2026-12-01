package fr.leqg.loupgarou;

import fr.leqg.loupgarou.coeur.PartieLG;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.representer.Representer;

import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * La partie sur disque : {@code plugins/LEQG/loupgarou/partie.yml}, écrite de façon atomique à chaque changement
 * (fichier .tmp écrit et forcé sur le disque, ancienne version copiée en .bak, puis renommage), relue au démarrage
 * (le .bak si le fichier est abîmé), archivée dans {@code historique/} à la fin. Jamais d'exception à la lecture.
 */
public final class PartieStore {

    public static final String FICHIER = "partie.yml";
    private static final DateTimeFormatter NOM = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    public enum Statut {
        /** Pas de partie sur le disque. */
        AUCUNE,
        /** partie.yml relu. */
        OK,
        /** partie.yml abîmé : la sauvegarde précédente (.bak) a été relue. */
        RESTAUREE,
        /** partie.yml et partie.yml.bak illisibles. */
        ILLISIBLE
    }

    /**
     * @param partie la partie relue (null si aucune ou illisible)
     * @param erreur ce qui n'allait pas (fichier abîmé), sinon null
     */
    public record Chargement(@Nullable PartieLG partie, Statut statut, @Nullable String erreur) {
    }

    private final File dossier;

    public PartieStore(File dossier) {
        this.dossier = dossier;
    }

    public File fichier() {
        return new File(dossier, FICHIER);
    }

    public File bak() {
        return new File(dossier, FICHIER + ".bak");
    }

    public File historique() {
        return new File(dossier, "historique");
    }

    /** Relit la partie : partie.yml, sinon partie.yml.bak. */
    public Chargement charger() {
        File f = fichier();
        File b = bak();
        if (!f.exists() && !b.exists()) {
            return new Chargement(null, Statut.AUCUNE, null);
        }
        String erreur = null;
        if (f.exists()) {
            try {
                return new Chargement(lire(f), Statut.OK, null);
            } catch (RuntimeException | IOException e) {
                erreur = FICHIER + " : " + message(e);
            }
        } else {
            erreur = FICHIER + " absent";
        }
        if (b.exists()) {
            try {
                return new Chargement(lire(b), Statut.RESTAUREE, erreur);
            } catch (RuntimeException | IOException e) {
                erreur = erreur + " ; " + b.getName() + " : " + message(e);
            }
        }
        return new Chargement(null, Statut.ILLISIBLE, erreur);
    }

    private static String message(Exception e) {
        String m = e.getMessage();
        if (m != null && m.length() > 200) {
            m = m.substring(0, 200) + "…";
        }
        return e.getClass().getSimpleName() + (m == null ? "" : " (" + m.replace('\n', ' ') + ")");
    }

    static PartieLG lire(File f) throws IOException {
        String texte = Files.readString(f.toPath(), StandardCharsets.UTF_8);
        Object o = yaml().load(texte);
        if (!(o instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException("ce n'est pas une partie");
        }
        return PartieLG.depuisMap(m);
    }

    /** Écrit la partie de façon atomique (l'ancienne version reste dans partie.yml.bak). */
    public void ecrire(PartieLG p) throws IOException {
        Files.createDirectories(dossier.toPath());
        byte[] data = texte(p).getBytes(StandardCharsets.UTF_8);
        File tmp = new File(dossier, FICHIER + ".tmp");
        try (FileChannel ch = FileChannel.open(tmp.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            ch.write(java.nio.ByteBuffer.wrap(data));
            ch.force(true);
        }
        File f = fichier();
        if (f.exists()) {
            File bakTmp = new File(dossier, FICHIER + ".bak.tmp");
            Files.copy(f.toPath(), bakTmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            deplacer(bakTmp, bak());
        }
        deplacer(tmp, f);
    }

    /** Le texte YAML d'une partie (avec un en-tête qui explique le fichier). */
    static String texte(PartieLG p) {
        return "# Partie de Loup-Garou en cours (LEQG). Ne pas modifier à la main pendant que le serveur tourne.\n"
                + "# Une copie de la version précédente est dans partie.yml.bak.\n" + yaml().dump(p.versMap());
    }

    /**
     * Archive la partie dans historique/&lt;date&gt;.yml, puis efface partie.yml et partie.yml.bak.
     *
     * @return le fichier d'archive
     */
    public File archiver(PartieLG p, LocalDateTime quand) throws IOException {
        File h = historique();
        Files.createDirectories(h.toPath());
        File out = new File(h, quand.format(NOM) + ".yml");
        for (int i = 2; out.exists(); i++) {
            out = new File(h, quand.format(NOM) + "-" + i + ".yml");
        }
        Files.writeString(out.toPath(), texte(p), StandardCharsets.UTF_8);
        effacer();
        return out;
    }

    /** Efface partie.yml et sa sauvegarde (après l'archivage, ou un nettoyage). */
    public void effacer() throws IOException {
        Files.deleteIfExists(fichier().toPath());
        Files.deleteIfExists(bak().toPath());
        Files.deleteIfExists(new File(dossier, FICHIER + ".tmp").toPath());
    }

    /** Met un fichier illisible de côté (partie.yml.illisible-&lt;date&gt;) pour que l'admin puisse le regarder. */
    public @Nullable File mettreDeCote(LocalDateTime quand) {
        File f = fichier().exists() ? fichier() : bak();
        if (!f.exists()) {
            return null;
        }
        File out = new File(dossier, FICHIER + ".illisible-" + quand.format(NOM));
        try {
            Files.move(f.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(bak().toPath());
            return out;
        } catch (IOException e) {
            return null;
        }
    }

    private static void deplacer(File de, File vers) throws IOException {
        try {
            Files.move(de.toPath(), vers.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(de.toPath(), vers.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Yaml yaml() {
        DumperOptions d = new DumperOptions();
        d.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        d.setIndent(2);
        d.setWidth(120);
        d.setAllowUnicode(true);
        LoaderOptions l = new LoaderOptions();
        return new Yaml(new SafeConstructor(l), new Representer(d), d, l);
    }
}
