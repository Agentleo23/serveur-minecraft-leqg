package fr.leqg.social;

import fr.leqg.social.voice.Frequencies.FrequencySet;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Le pont entre un jeu posé sur la survie (le Loup-Garou, 2.4.0) et les modules du chat et du vocal (§ 7 de
 * {@code docs/dev/LOUP-GAROU.md}). Le jeu le pose avec {@link fr.leqg.LeqgPlugin#calqueJeu(CalqueJeu)} ; le chat et le
 * vocal le lisent sur le thread principal (instantanés, commandes) et recopient ce qu'il dit dans leurs instantanés
 * immuables : le thread du chat et celui du vocal ne l'appellent jamais.
 *
 * <ul>
 *   <li>{@link Statut#VIVANT} : il joue ; le talkie-walkie normal, « ! », {@code /g}, {@code /msg}, les groupes du
 *       vocal et l'écoute admin lui sont fermés ; il parle en proximité normalement ;</li>
 *   <li>{@link Statut#MORT} : mort dans le jeu : en plus, sa voix et son chat ne vont qu'aux autres morts
 *       (« au-delà ») ;</li>
 *   <li>{@link Statut#PARTI} : il a quitté la partie en cours ({@code /lg quitter}) : sa survie redevient normale pour
 *       ceux qui ne jouent pas (proximité, « ! », {@code /g}, {@code /msg}), les morts l'entendent comme un des leurs,
 *       mais les vivants de la partie ne le lisent ni ne l'entendent jusqu'à la fin ;</li>
 *   <li>{@link Statut#AUCUN} : il ne joue pas, rien ne change pour lui.</li>
 * </ul>
 */
public interface CalqueJeu {

    enum Statut {
        AUCUN, VIVANT, MORT, PARTI;

        /** Mort ou parti : muet pour les vivants de la partie, entendu des autres morts. */
        public boolean fantome() {
            return this == MORT || this == PARTI;
        }

        /** Peut écrire et parler à ceux qui ne jouent pas (hors partie, ou parti). */
        public boolean libre() {
            return this == AUCUN || this == PARTI;
        }
    }

    /**
     * Les radios du jeu d'un participant : le canal sur lequel il émet (0 = aucun) et ceux qu'il écoute
     * ({@link fr.leqg.social.voice.Frequencies#CANAL_VILLAGE}, {@link fr.leqg.social.voice.Frequencies#CANAL_MEUTE}).
     */
    record Radios(int emet, FrequencySet ecoute) {

        public static final Radios AUCUNE = new Radios(0, FrequencySet.EMPTY);
    }

    /** Aucun jeu en cours : personne n'est concerné. */
    CalqueJeu AUCUN = new CalqueJeu() {
        @Override
        public Statut statut(UUID joueur) {
            return Statut.AUCUN;
        }

        @Override
        public Radios radios(Player p) {
            return Radios.AUCUNE;
        }
    };

    /** Où en est ce joueur dans le jeu (thread principal). */
    Statut statut(UUID joueur);

    /** Ses radios du jeu (thread principal, appelé seulement pour un participant). */
    Radios radios(Player p);

    /** Préfixe du chat écrit de la meute : un loup vivant qui commence son message par lui n'écrit qu'aux loups. */
    String PREFIXE_MEUTE = "#";

    /** Ce joueur écrit-il à la meute avec {@link #PREFIXE_MEUTE} ? (loup vivant ; thread principal) */
    default boolean meute(UUID joueur) {
        return false;
    }

    /** Envoie ce message à la meute (thread principal ; appelé seulement si {@link #meute} était vrai). */
    default void ecrireMeute(Player p, String texte) {
    }

    /**
     * Un message privé ({@code /msg}) entre ces deux joueurs est-il permis ? Seulement entre joueurs « libres » (hors
     * partie, ou partis) : jamais depuis ni vers un vivant ou un mort de la partie (§ 7.4).
     */
    static boolean messagePrivePermis(Statut de, Statut vers) {
        return de.libre() && vers.libre();
    }

    /** true s'il joue (vivant, mort ou parti). */
    default boolean joue(UUID joueur) {
        return statut(joueur) != Statut.AUCUN;
    }
}
