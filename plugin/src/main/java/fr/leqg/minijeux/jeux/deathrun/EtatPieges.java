package fr.leqg.minijeux.jeux.deathrun;

import java.util.ArrayList;
import java.util.List;

/**
 * L'état de chaque piège d'une manche (logique pure, testée) : prêt, en marche, en recharge, ou épuisé (un piège qui ne
 * sert qu'une fois par manche). Le temps de recharge est réglable (en pour cent de la normale). Le jeu appelle
 * {@link #avancer} à chaque tick : un piège qui a fini d'agir se remet (le jeu remet ses blocs), puis se recharge.
 */
public final class EtatPieges {

    public enum Etat { PRET, ACTIF, RECHARGE, EPUISE }

    /** Ce qui vient de changer pour un piège (à faire dans le monde). */
    public record Changement(int index, Etat avant, Etat apres) {
    }

    private final List<Piege> pieges;
    private final int pourcent;
    private final long avertissement;
    private final Etat[] etats;
    private final long[] depuis;
    private final long[] jusqua;
    private final int[] declenches;

    public EtatPieges(List<Piege> pieges, int rechargePourcent) {
        this(pieges, rechargePourcent, 0);
    }

    /**
     * @param avertissementMs le délai entre le déclenchement et l'action (le piège est déjà « en marche », voyant
     *                        orange : il prévient avant d'agir)
     */
    public EtatPieges(List<Piege> pieges, int rechargePourcent, long avertissementMs) {
        this.pieges = List.copyOf(pieges);
        this.pourcent = Math.max(50, Math.min(300, rechargePourcent));
        this.avertissement = Math.max(0, Math.min(1000, avertissementMs));
        int n = pieges.size();
        etats = new Etat[n];
        depuis = new long[n];
        jusqua = new long[n];
        declenches = new int[n];
        remettre();
    }

    /** Une nouvelle manche : tous prêts. */
    public void remettre() {
        for (int i = 0; i < etats.length; i++) {
            etats[i] = Etat.PRET;
            depuis[i] = 0;
            jusqua[i] = 0;
            declenches[i] = 0;
        }
    }

    /** La recharge de ce type, d'après le réglage. */
    public long recharge(TypePiege t) {
        return t.rechargeMs() * pourcent / 100;
    }

    /** Déclenche un piège prêt ; false s'il ne l'est pas (en marche, en recharge, épuisé). */
    public boolean declencher(int i, long now) {
        if (i < 0 || i >= etats.length || etats[i] != Etat.PRET) {
            return false;
        }
        etats[i] = Etat.ACTIF;
        depuis[i] = now;
        jusqua[i] = now + avertissement + pieges.get(i).type().actifMs();
        declenches[i]++;
        return true;
    }

    /** Le temps qui passe : les pièges qui ont fini d'agir, puis de se recharger. */
    public List<Changement> avancer(long now) {
        List<Changement> out = new ArrayList<>();
        for (int i = 0; i < etats.length; i++) {
            if (etats[i] == Etat.ACTIF && now >= jusqua[i]) {
                TypePiege t = pieges.get(i).type();
                Etat apres = t.unique() ? Etat.EPUISE : Etat.RECHARGE;
                etats[i] = apres;
                depuis[i] = now;
                jusqua[i] = apres == Etat.RECHARGE ? now + recharge(t) : Long.MAX_VALUE;
                out.add(new Changement(i, Etat.ACTIF, apres));
            }
            if (etats[i] == Etat.RECHARGE && now >= jusqua[i]) {
                etats[i] = Etat.PRET;
                depuis[i] = now;
                out.add(new Changement(i, Etat.RECHARGE, Etat.PRET));
            }
        }
        return out;
    }

    /** Arrête tout (fin de manche) : les pièges en marche sont rendus (le jeu remet leurs blocs). */
    public List<Integer> arreter() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < etats.length; i++) {
            if (etats[i] == Etat.ACTIF) {
                out.add(i);
            }
            etats[i] = Etat.EPUISE;
        }
        return out;
    }

    public Etat etat(int i) {
        return etats[i];
    }

    /** Depuis quand le piège est dans son état. */
    public long depuis(int i) {
        return depuis[i];
    }

    /** Millisecondes avant le prochain changement (0 si prêt ou épuisé). */
    public long reste(int i, long now) {
        return etats[i] == Etat.ACTIF || etats[i] == Etat.RECHARGE ? Math.max(0, jusqua[i] - now) : 0;
    }

    public boolean actif(int i) {
        return etats[i] == Etat.ACTIF;
    }

    /** Le délai d'avertissement (le piège prévient, puis agit). */
    public long avertissement() {
        return avertissement;
    }

    /** Le piège est-il en marche et encore en train de prévenir (il n'agit pas encore) ? */
    public boolean previent(int i, long now) {
        return etats[i] == Etat.ACTIF && now - depuis[i] < avertissement;
    }

    /** Combien de fois ce piège a été déclenché dans la manche. */
    public int declenches(int i) {
        return declenches[i];
    }

    public int prets() {
        int n = 0;
        for (Etat e : etats) {
            if (e == Etat.PRET) {
                n++;
            }
        }
        return n;
    }

    public int taille() {
        return etats.length;
    }

    /** La couleur du voyant (un bloc de béton) pour cet état. */
    public static String voyant(Etat e) {
        return switch (e) {
            case PRET -> "minecraft:lime_concrete";
            case ACTIF -> "minecraft:orange_concrete";
            case RECHARGE -> "minecraft:red_concrete";
            case EPUISE -> "minecraft:gray_concrete";
        };
    }
}
