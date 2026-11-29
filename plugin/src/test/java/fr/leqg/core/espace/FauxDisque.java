package fr.leqg.core.espace;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Un disque en mémoire qui peut tomber en panne à une étape choisie (écriture d'un fichier précis, suppression,
 * lecture) ou rendre un fichier abîmé, pour tester {@link CoffreStore} sans vrai disque.
 */
final class FauxDisque implements CoffreStore.Disque {

    final Map<Path, byte[]> fichiers = new TreeMap<>();
    final Map<Path, Long> dates = new TreeMap<>();
    /** Écritures qui échouent (chemin testé), une seule fois chacune si {@code uneFois}. */
    Predicate<Path> panneEcriture = p -> false;
    Predicate<Path> panneSuppression = p -> false;
    Predicate<Path> panneLecture = p -> false;
    /** Écriture « réussie » mais contenu abîmé sur le disque (secteur défectueux). */
    Predicate<Path> ecritureAbimee = p -> false;
    long espace = 10L * 1024 * 1024 * 1024;
    boolean inscriptible = true;
    long horloge = 1_796_000_000_000L;
    final List<String> journal = new ArrayList<>();
    final List<String> operations = new ArrayList<>();

    @Override
    public byte[] lire(Path p) throws IOException {
        if (panneLecture.test(p)) {
            throw new IOException("panne de lecture simulée : " + p);
        }
        byte[] b = fichiers.get(p);
        if (b == null) {
            throw new NoSuchFileException(p.toString());
        }
        return b.clone();
    }

    @Override
    public boolean existe(Path p) {
        return fichiers.containsKey(p);
    }

    @Override
    public void ecrireDurable(Path p, byte[] data) throws IOException {
        operations.add("ecrire " + p.getFileName());
        if (panneEcriture.test(p)) {
            throw new IOException("panne d'écriture simulée : " + p);
        }
        byte[] stored = data.clone();
        if (ecritureAbimee.test(p) && stored.length > 0) {
            stored[stored.length / 2] ^= 0x55;
        }
        fichiers.put(p, stored);
        dates.put(p, horloge);
    }

    @Override
    public void supprimer(Path p) throws IOException {
        operations.add("supprimer " + p.getFileName());
        if (panneSuppression.test(p)) {
            throw new IOException("panne de suppression simulée : " + p);
        }
        fichiers.remove(p);
        dates.remove(p);
    }

    @Override
    public List<Path> fichiers(Path dir) {
        List<Path> out = new ArrayList<>();
        for (Path p : fichiers.keySet()) {
            if (dir.equals(p.getParent())) {
                out.add(p);
            }
        }
        return out;
    }

    @Override
    public List<Path> dossiers(Path dir) {
        Set<Path> out = new HashSet<>();
        for (Path p : fichiers.keySet()) {
            for (Path x = p.getParent(); x != null; x = x.getParent()) {
                if (dir.equals(x.getParent())) {
                    out.add(x);
                }
            }
        }
        return new ArrayList<>(out);
    }

    @Override
    public long dateModif(Path p) throws IOException {
        Long d = dates.get(p);
        if (d == null) {
            throw new NoSuchFileException(p.toString());
        }
        return d;
    }

    @Override
    public long espaceLibre(Path dir) {
        return espace;
    }

    @Override
    public boolean inscriptible(Path dir) {
        return inscriptible;
    }

    @Override
    public void ajouterLigne(Path p, String ligne) {
        journal.add(ligne);
    }

    /** Abîme un fichier (un octet sur deux inversé au milieu). */
    void abimer(Path p) {
        byte[] b = fichiers.get(p);
        b[b.length / 2] ^= 0x55;
        b[b.length / 3] ^= 0x22;
    }
}
