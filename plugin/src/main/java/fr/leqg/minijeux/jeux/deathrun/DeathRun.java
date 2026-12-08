package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.jeu.AvecCartes;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Le Death Run : le piégeur contre les coureurs. Un long parcours plein de pièges ; le piégeur, dans sa cabine qui
 * longe le parcours, les déclenche quand les coureurs passent ; les coureurs foncent vers l'arrivée, le premier arrivé
 * gagne. Trois cartes au vote : le Temple du QG, l'Usine du QG, le Château de glace. Seul : une visite du parcours.
 */
public final class DeathRun implements TypeDeJeu, AvecCartes {

    public static final String ID = "deathrun";

    private final ReglagesDeathRun reglages;

    public DeathRun(ReglagesDeathRun reglages) {
        this.reglages = reglages;
    }

    public ReglagesDeathRun reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Death Run";
    }

    @Override
    public String description() {
        return "Un piégeur, des coureurs, un parcours plein de pièges : le premier arrivé gagne !";
    }

    @Override
    public Material icone() {
        return Material.TRIPWIRE_HOOK;
    }

    @Override
    public int minJoueurs() {
        return reglages.joueursMin();
    }

    @Override
    public int maxJoueurs() {
        return reglages.joueursMax();
    }

    @Override
    public boolean visible() {
        return reglages.visible();
    }

    @Override
    public Regles regles() {
        // coups permis (le jeu ne garde que ceux des arrivés sur le piégeur), rien à casser ni à poser, pas de faim
        // ni de dégâts de chute ; la durée n'est qu'un filet de sécurité (chaque manche a la sienne)
        return new Regles(true, false, false, false, false, false, false, GameMode.ADVENTURE, reglages.dureeMaxSec(),
                true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    /** La carte de cette partie (voulue : identifiant du vote ou de l'admin, null : les réglages ou le hasard). */
    Circuit dessiner(long graine, @Nullable String voulue) {
        CarteDeathRun c = CarteDeathRun.choisir(reglages.carte(), CarteDeathRun.lire(voulue), graine);
        return c.dessiner(graine);
    }

    @Override
    public boolean dessinLong() {
        return true;
    }

    @Override
    public Object dessin(long graine, int joueurs) {
        return dessiner(graine, null);
    }

    @Override
    public Object dessin(long graine, int joueurs, @Nullable String carte) {
        return dessiner(graine, carte);
    }

    @Override
    public PlanArene plan(long graine, int joueurs, @Nullable Object dessin) {
        Circuit a = dessin instanceof Circuit x ? x : dessiner(graine, null);
        return plan(a);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    /** Le plan d'une carte dessinée (les états des blocs sont lus ici : thread principal). */
    static PlanArene plan(Circuit a) {
        return new PlanArene(new GenerateurMaquette(a.maquette(), a), a.apparitions(), a.spectateurs(), a.centreX(),
                0.5, a.bordure(), a.yElimination(), a.rayonChunks());
    }

    /** La carte d'un plan créé par ce jeu. */
    static Circuit circuit(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof Circuit a) {
            return a;
        }
        throw new IllegalStateException("carte du Death Run introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteDeathRun c : CarteDeathRun.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteDeathRun c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public List<String> textePasDePreference() {
        return List.of("La carte sera tirée au sort", "parmi les trois.");
    }

    @Override
    public String phrasePasDePreference() {
        return "la carte sera tirée au sort parmi les trois.";
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteDeathRun c = CarteDeathRun.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteDeathRun c = impose == null ? null : CarteDeathRun.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteDeathRun> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteDeathRun x = CarteDeathRun.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteDeathRun.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieDeathRun(partie, reglages, circuit(partie.plan()));
    }
}
