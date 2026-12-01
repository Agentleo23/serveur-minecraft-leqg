package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * La résolution secrète de la nuit (§ 4.2, lot 2.4.0) : protection du Salvateur, griffe de la meute (l'Ancien survit
 * à la première, la Petite Fille prise sur le fait remplace la victime), potions de la Sorcière (la vie annule la
 * griffe, la mort s'applique ensuite), puis les chaînes de morts. Logique pure.
 */
public final class Aube {

    private Aube() {
    }

    /**
     * @param morts         les morts de la nuit, dans l'ordre (chaînes comprises)
     * @param victime       la victime de la meute (même sauvée), null pour une nuit sans griffe
     * @param sauve         sauvée par le Salvateur ou la Sorcière
     * @param ancienBlesse  l'Ancien a perdu sa première vie
     */
    public record Resultat(List<Mort> morts, @Nullable UUID victime, boolean sauve, boolean ancienBlesse) {

        /** « Personne n'est mort cette nuit. » */
        public boolean calme() {
            return morts.isEmpty();
        }
    }

    public static Resultat resoudre(PartieLG p, int jour) {
        Nuit n = p.nuit();
        List<Mort> morts = new ArrayList<>();
        // 1. le Salvateur : on retient sa cible pour lui interdire la même la nuit suivante
        for (Habitant s : p.avecRole(Role.SALVATEUR)) {
            s.derniereProtection(n.protege());
        }
        // 2. la meute
        UUID victime = n.victimeMeute();
        boolean sauve = false;
        boolean ancienBlesse = false;
        Habitant v = victime == null ? null : p.habitant(victime);
        if (v != null && v.vivant()) {
            boolean petiteFille = victime.equals(n.petiteFillePrise());
            boolean protege = !petiteFille && victime.equals(n.protege()) && salvateurActif(p);
            Habitant sorciere = sorciere(p);
            boolean soin = !protege && n.soin() && sorciere != null && sorciere.potionVie();
            if (soin) {
                sorciere.potionVie(false);
            }
            if (protege || soin) {
                sauve = true;
            } else if (v.role() == Role.ANCIEN && v.vies() > 1 && p.aSonPouvoir(victime)) {
                v.vies(v.vies() - 1);
                ancienBlesse = true;
            } else {
                morts.add(new Mort(victime, Cause.GRIFFE));
            }
        } else {
            victime = null;
        }
        // 5. potion de mort
        UUID poison = n.poison();
        Habitant sorciere = sorciere(p);
        if (poison != null && sorciere != null && sorciere.potionMort() && p.vivant(poison)) {
            sorciere.potionMort(false);
            if (morts.stream().noneMatch(m -> m.id().equals(poison))) {
                morts.add(new Mort(poison, Cause.POISON));
            }
        }
        // 7. chaînes de morts
        List<Mort> faites = Morts.tuer(p, morts, jour);
        return new Resultat(faites, victime, sauve, ancienBlesse);
    }

    /** La Sorcière vivante (la résolution passe avant les morts de la nuit), si elle a son pouvoir. */
    private static @Nullable Habitant sorciere(PartieLG p) {
        for (Habitant h : p.avecRole(Role.SORCIERE)) {
            if (!p.pouvoirsPerdus() && h.vivant()) {
                return h;
            }
        }
        return null;
    }

    private static boolean salvateurActif(PartieLG p) {
        for (Habitant h : p.avecRole(Role.SALVATEUR)) {
            if (p.aSonPouvoir(h.id())) {
                return true;
            }
        }
        return false;
    }
}
