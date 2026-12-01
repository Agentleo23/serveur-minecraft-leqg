package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Les conditions de victoire (§ 5.7). Logique pure. */
public final class Victoire {

    private Victoire() {
    }

    /**
     * Le camp qui a gagné, ou null si la partie continue. Jamais tant qu'une décision attend (le tir d'un Chasseur
     * peut tout changer).
     */
    public static PartieLG.@Nullable Vainqueur verifier(PartieLG p) {
        if (!p.attentes().isEmpty()) {
            return null;
        }
        List<Habitant> vivants = p.vivants();
        if (vivants.isEmpty()) {
            return PartieLG.Vainqueur.PERSONNE;
        }
        if (vivants.size() == 2 && p.coupleMixte() && p.vivant(p.amoureux1()) && p.vivant(p.amoureux2())) {
            return PartieLG.Vainqueur.AMOUREUX;
        }
        long loups = vivants.stream().filter(Habitant::estLoup).count();
        long autres = vivants.size() - loups;
        if (loups == 0) {
            return PartieLG.Vainqueur.VILLAGE;
        }
        if (p.options().victoireTotale() ? autres == 0 : loups >= autres) {
            return PartieLG.Vainqueur.LOUPS;
        }
        return null;
    }

    /** Le plafond de jours est dépassé : égalité, le village est maudit. */
    public static boolean maudit(PartieLG p, int jour, int joursMax) {
        return joursMax > 0 && jour > joursMax;
    }
}
