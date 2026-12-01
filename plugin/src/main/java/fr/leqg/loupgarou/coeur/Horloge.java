package fr.leqg.loupgarou.coeur;

import java.util.ArrayList;
import java.util.List;

/**
 * Le temps du jeu, calculé à partir de l'heure du monde de survie (§ 0.3 et § 4). Logique pure.
 *
 * <p>La partie garde sur disque son « horloge » : un compteur de ticks qui ne recule jamais, et la dernière heure du
 * monde qu'elle a vue. À chaque contrôle, {@link #suivre} fait avancer l'horloge d'autant que le monde a avancé. Si
 * le monde a reculé ({@code /time set} vers une heure plus tôt), l'horloge va jusqu'au prochain passage à cette heure :
 * pour le jeu, le temps a sauté en avant, et toutes les étapes entre les deux sont rejouées dans l'ordre
 * ({@link #echeances}). Aucune résolution n'est jamais sautée, rien ne dépend d'un minuteur.</p>
 */
public final class Horloge {

    /** Un jour Minecraft. */
    public static final long JOUR = 24_000L;

    /** Les étapes d'un jour de jeu, dans l'ordre. */
    public enum Moment {
        /** 0 : le village se réveille, annonce des morts de la nuit. */
        REVEIL,
        /** 6 000 : la cloche sonne, rendez-vous à la mairie. */
        RASSEMBLEMENT,
        /** 9 600 : ouverture du vote. */
        VOTE,
        /** 10 800 : verdict. */
        VERDICT,
        /** 12 000 : rentrer chez soi. */
        COUCHER,
        /** 13 000 : le village s'endort, la chasse commence. */
        NUIT,
        /** 20 000 : fin des griffes. */
        FIN_GRIFFES,
        /** 21 500 : l'heure de la Sorcière. */
        SORCIERE,
        /** 23 000 : résolution secrète de la nuit. */
        RESOLUTION
    }

    /** La phase en cours (entre deux moments). */
    public enum Phase {
        JOURNEE("la journée"),
        DEBAT("le débat à la mairie"),
        VOTE("le vote"),
        VERDICT("le verdict"),
        COUCHER("le coucher du soleil"),
        NUIT("la nuit"),
        FIN_DE_NUIT("la fin de la nuit"),
        SORCIERE("l'heure de la Sorcière"),
        AUBE("l'aube");

        private final String nom;

        Phase(String nom) {
            this.nom = nom;
        }

        public String nom() {
            return nom;
        }

        /** true pour les phases de nuit (le village dort). */
        public boolean nuit() {
            return ordinal() >= NUIT.ordinal();
        }
    }

    /**
     * Les heures (ticks dans le jour) de chaque moment, réglables dans loupgarou.yml. Le réveil est toujours à 0.
     */
    public record Heures(int rassemblement, int vote, int verdict, int coucher, int nuit, int finGriffes, int sorciere,
                         int resolution) {

        public static final Heures DEFAUT = new Heures(6000, 9600, 10800, 12000, 13000, 20000, 21500, 23000);

        /** Les heures dans l'ordre des moments (réveil = 0 compris). */
        public int[] tableau() {
            return new int[]{0, rassemblement, vote, verdict, coucher, nuit, finGriffes, sorciere, resolution};
        }

        public int de(Moment m) {
            return tableau()[m.ordinal()];
        }

        /** null si les heures sont croissantes et entre 1 et 23 999, sinon pourquoi elles ne le sont pas. */
        public String probleme() {
            int[] t = tableau();
            for (int i = 1; i < t.length; i++) {
                if (t[i] <= t[i - 1] || t[i] >= JOUR) {
                    return "les heures doivent aller en croissant, entre 1 et 23 999 (" + Moment.values()[i].name()
                            .toLowerCase(java.util.Locale.ROOT) + " = " + t[i] + ")";
                }
            }
            return null;
        }
    }

    private final Heures heures;

    public Horloge(Heures heures) {
        this.heures = heures.probleme() == null ? heures : Heures.DEFAUT;
    }

    public Heures heures() {
        return heures;
    }

    /** L'heure dans le jour (0 à 23 999), aussi pour un temps négatif. */
    public static long heureDuJour(long t) {
        return Math.floorMod(t, JOUR);
    }

    /** Numéro du jour absolu d'un temps (0 pour le premier jour). */
    public static long jourAbsolu(long t) {
        return Math.floorDiv(t, JOUR);
    }

    /**
     * La nouvelle horloge du jeu.
     *
     * @param horloge     l'horloge enregistrée
     * @param ancienMonde l'heure absolue du monde ({@code getFullTime}) vue en même temps
     * @param monde       l'heure absolue du monde maintenant
     */
    public static long suivre(long horloge, long ancienMonde, long monde) {
        long d = monde - ancienMonde;
        if (d >= 0) {
            return horloge + d;
        }
        // le monde a reculé : prochain passage à la même heure du jour, jamais avant l'horloge
        long base = horloge - heureDuJour(horloge) + heureDuJour(monde);
        return base >= horloge ? base : base + JOUR;
    }

    /** La phase à une heure donnée. */
    public Phase phase(long t) {
        long h = heureDuJour(t);
        int[] tab = heures.tableau();
        int i = tab.length - 1;
        while (i > 0 && h < tab[i]) {
            i--;
        }
        return Phase.values()[i];
    }

    /** Une étape à jouer : son heure sur l'horloge du jeu et son moment. */
    public record Echeance(long t, Moment moment) {
        public long jourAbsolu() {
            return Horloge.jourAbsolu(t);
        }
    }

    /**
     * Les étapes à jouer, dans l'ordre, strictement après {@code apres} et jusqu'à {@code jusqua} compris. Au plus
     * {@code limite} étapes (les plus anciennes d'abord), pour qu'un saut énorme ne bloque pas le serveur : le reste
     * sera rendu au contrôle suivant.
     */
    public List<Echeance> echeances(long apres, long jusqua, int limite) {
        List<Echeance> out = new ArrayList<>();
        if (jusqua <= apres) {
            return out;
        }
        int[] tab = heures.tableau();
        long jour = jourAbsolu(apres);
        while (out.size() < limite) {
            long base = jour * JOUR;
            if (base > jusqua) {
                break;
            }
            for (int i = 0; i < tab.length && out.size() < limite; i++) {
                long t = base + tab[i];
                if (t > apres && t <= jusqua) {
                    out.add(new Echeance(t, Moment.values()[i]));
                }
            }
            jour++;
        }
        return out;
    }

    /** Ticks avant le prochain moment (pour « Cloche dans 3:10 »). */
    public long avantProchain(long t, Moment m) {
        long h = heureDuJour(t);
        long cible = heures.de(m);
        return cible > h ? cible - h : JOUR - h + cible;
    }

    /** « 3:10 » pour un nombre de ticks (20 ticks = 1 s). */
    public static String duree(long ticks) {
        long s = Math.max(0, ticks) / 20;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}
