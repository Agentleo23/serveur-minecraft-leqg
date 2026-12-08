package fr.leqg.minijeux.jeux.defense;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Le déroulement d'une Défense du QG (logique pure, testée ; le temps est passé en millisecondes) : la préparation,
 * puis les vagues et les répits l'un après l'autre, le cœur du QG, la victoire après la dernière vague et la défaite
 * (cœur détruit, ou plus personne debout). Le cœur a plus de vie quand on est nombreux ({@link #coeurMax(int, int)}). Le jeu fait apparaître les monstres que {@link #aFaireApparaitre} lui
 * donne et dit quand ils meurent ({@link #mort}) ou quand il a dû en retirer un ({@link #retire}, il reviendra).
 */
public final class Siege {

    public enum Phase { PREPARATION, VAGUE, REPIT, GAGNE, PERDU }

    /** Le boss d'une vague sort de son antre ce temps après le début de la vague (on l'annonce avant). */
    public static final long BOSS_APRES_MS = 10_000;

    /** Ce qui vient de se passer, pour le jeu. */
    public enum Quoi { VAGUE, FIN_VAGUE, DECOMPTE, VICTOIRE, DEFAITE_COEUR, DEFAITE_TOUS }

    public record Fait(Quoi quoi, int vague, int valeur) {
    }

    private final ReglagesDefense reglages;
    private final long graine;
    private int joueurs;
    private Phase phase = Phase.PREPARATION;
    private int vague;
    private long finRepit;
    private long debutVague;
    private long prochaine;
    private final Deque<Monstre> file = new ArrayDeque<>();
    private @Nullable Monstre bossAVenir;
    private int enVie;
    private int total;
    private int tues;
    private int coeur;
    private final int coeurMax;
    private int dernierDecompte = -1;
    /** La dernière vague tenue (repoussée jusqu'au bout). */
    private int tenues;

    public Siege(ReglagesDefense reglages, int joueurs, long graine, long now) {
        this.reglages = reglages;
        this.graine = graine;
        this.joueurs = Math.max(1, joueurs);
        this.coeurMax = coeurMax(reglages.coeurVie(), this.joueurs);
        this.coeur = coeurMax;
        this.finRepit = now + reglages.preparationSec() * 1000L;
    }

    public Phase phase() {
        return phase;
    }

    public boolean fini() {
        return phase == Phase.GAGNE || phase == Phase.PERDU;
    }

    /** La vague en cours (ou la dernière, pendant le répit) ; 0 avant la première. */
    public int vague() {
        return vague;
    }

    /** Les vagues repoussées jusqu'au bout. */
    public int tenues() {
        return tenues;
    }

    public int coeur() {
        return coeur;
    }

    public int coeurMax() {
        return coeurMax;
    }

    /**
     * La vie du cœur pour {@code joueurs} joueurs au départ : le réglage, plus un quart par joueur (100 + 25 par joueur
     * avec le réglage de 100).
     */
    public static int coeurMax(int reglage, int joueurs) {
        return reglage + (int) Math.round(reglage * 0.25 * Math.max(1, joueurs));
    }

    /** Ce que le cœur regagne à chaque répit : 15 % du réglage (15 points avec 100). */
    int soinDuRepit() {
        return Math.max(1, (int) Math.round(reglages.coeurVie() * 0.15));
    }

    /** Les joueurs encore là (pour la taille des vagues suivantes). */
    public void joueurs(int n) {
        joueurs = Math.max(1, n);
    }

    public int joueurs() {
        return joueurs;
    }

    /** Monstres encore à abattre dans cette vague (vivants, ou pas encore arrivés). */
    public int restants() {
        return phase == Phase.VAGUE ? file.size() + enVie + (bossAVenir != null ? 1 : 0) : 0;
    }

    /** Monstres de toute la vague (boss compris). */
    public int total() {
        return total;
    }

    public int enVie() {
        return enVie;
    }

    /** Secondes avant la prochaine vague (en préparation ou en répit). */
    public long secondesAvantVague(long now) {
        return phase == Phase.PREPARATION || phase == Phase.REPIT ? Math.max(0, (finRepit - now + 999) / 1000) : 0;
    }

    /** Le temps du répit écoulé, de 0 (début) à 1 (la vague arrive). */
    public float avanceeRepit(long now) {
        long duree = (phase == Phase.PREPARATION ? reglages.preparationSec() : reglages.repitSec()) * 1000L;
        if (duree <= 0) {
            return 1f;
        }
        return Math.max(0f, Math.min(1f, 1f - (float) (finRepit - now) / duree));
    }

    public long debutVague() {
        return debutVague;
    }

    /**
     * Le « tour » du ravitaillement de la Réserve : un par tour, du début d'un répit (ou de la préparation) jusqu'à la
     * fin de la vague qui le suit (la caisse se remplit quand une vague est repoussée).
     */
    public int tourDeRavitaillement() {
        return phase == Phase.VAGUE ? Math.max(0, vague - 1) : vague;
    }

    /** Est-ce la dernière vague ? */
    public boolean derniere() {
        return !reglages.sansFin() && vague >= reglages.vagues();
    }

    /** Le boss de cette vague (déjà apparu ou à venir), s'il y en a un. */
    public @Nullable Monstre bossDeLaVague() {
        return phase == Phase.VAGUE ? Vagues.boss(vague, reglages.sansFin() ? 0 : reglages.vagues()) : null;
    }

    /** Secondes avant que le boss de cette vague sorte de son antre (0 : il est là, ou pas de boss à venir). */
    public long secondesAvantBoss(long now) {
        return phase == Phase.VAGUE && bossAVenir != null ? Math.max(0, (debutVague + BOSS_APRES_MS - now + 999) / 1000)
                : 0;
    }

    /** Un boss doit-il encore arriver dans cette vague ? */
    public boolean bossAttendu() {
        return phase == Phase.VAGUE && bossAVenir != null;
    }

    /** Le boss qui doit sortir de son antre maintenant (une fois), ou null. */
    public @Nullable Monstre bossAFaireVenir(long now) {
        if (phase != Phase.VAGUE || bossAVenir == null || now < debutVague + BOSS_APRES_MS) {
            return null;
        }
        Monstre b = bossAVenir;
        bossAVenir = null;
        enVie++;
        return b;
    }

    /** Avance le temps : début et fin des vagues, décompte, victoire. */
    public List<Fait> tick(long now) {
        List<Fait> out = new ArrayList<>();
        if (fini()) {
            return out;
        }
        if (phase == Phase.PREPARATION || phase == Phase.REPIT) {
            long s = secondesAvantVague(now);
            if (s <= 5 && s >= 1 && s != dernierDecompte) {
                dernierDecompte = (int) s;
                out.add(new Fait(Quoi.DECOMPTE, vague + 1, (int) s));
            }
            if (now >= finRepit) {
                commencer(now);
                out.add(new Fait(Quoi.VAGUE, vague, total));
            }
        } else if (phase == Phase.VAGUE && restants() == 0) {
            tenues = vague;
            if (derniere()) {
                phase = Phase.GAGNE;
                out.add(new Fait(Quoi.FIN_VAGUE, vague, Vagues.primeDeVague(vague)));
                out.add(new Fait(Quoi.VICTOIRE, vague, 0));
            } else {
                phase = Phase.REPIT;
                finRepit = now + reglages.repitSec() * 1000L;
                dernierDecompte = -1;
                coeur = Math.min(coeurMax(), coeur + soinDuRepit());
                out.add(new Fait(Quoi.FIN_VAGUE, vague, Vagues.primeDeVague(vague)));
            }
        }
        return out;
    }

    /** Raccourcit le répit (tout le monde est prêt) : la vague arrive dans {@code secondes}. */
    public void presser(long now, int secondes) {
        if ((phase == Phase.PREPARATION || phase == Phase.REPIT) && finRepit > now + secondes * 1000L) {
            finRepit = now + secondes * 1000L;
        }
    }

    private void commencer(long now) {
        vague++;
        phase = Phase.VAGUE;
        debutVague = now;
        prochaine = now + 1500;
        file.clear();
        file.addAll(Vagues.composer(vague, joueurs, reglages.difficulte(), graine));
        bossAVenir = Vagues.boss(vague, reglages.sansFin() ? 0 : reglages.vagues());
        enVie = 0;
        total = file.size() + (bossAVenir != null ? 1 : 0);
    }

    /**
     * Le prochain monstre à faire apparaître maintenant (null : pas encore, plus personne à faire venir, ou déjà assez
     * de monstres en même temps). Compté comme vivant tout de suite.
     */
    public @Nullable Monstre aFaireApparaitre(long now, int capacite) {
        if (phase != Phase.VAGUE || file.isEmpty() || now < prochaine || enVie >= capacite) {
            return null;
        }
        prochaine = now + Vagues.intervalleMs(vague, joueurs);
        enVie++;
        return file.poll();
    }

    /** Un monstre est mort (ou a explosé). */
    public void mort(Monstre m) {
        if (phase == Phase.VAGUE && enVie > 0) {
            enVie--;
            tues++;
        }
    }

    /** Un monstre a dû être retiré (bloqué, sorti de la carte) : il reviendra plus tard dans la vague. */
    public void retire(Monstre m) {
        if (phase == Phase.VAGUE && enVie > 0) {
            enVie--;
            if (m.boss()) {
                bossAVenir = m; // il ressort de son antre tout de suite
            } else {
                file.addLast(m);
            }
        }
    }

    /** Les monstres tués depuis le début de la partie. */
    public int tues() {
        return tues;
    }

    /**
     * Le cœur du QG prend des dégâts.
     *
     * @return true s'il vient d'être détruit (la partie est perdue)
     */
    public boolean toucherCoeur(int degats) {
        if (fini() || degats <= 0 || coeur <= 0) {
            return false;
        }
        coeur = Math.max(0, coeur - degats);
        if (coeur == 0) {
            phase = Phase.PERDU;
            return true;
        }
        return false;
    }

    /** Le cœur est soigné (achat), jamais au-delà de sa vie. */
    public void soignerCoeur(int pv) {
        if (!fini()) {
            coeur = Math.min(coeurMax(), coeur + Math.max(0, pv));
        }
    }

    /** Plus personne debout : la partie est perdue. */
    public void perdre() {
        if (!fini()) {
            phase = Phase.PERDU;
        }
    }
}
