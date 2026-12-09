package fr.leqg.minijeux.jeux.manhunt;

import fr.leqg.minijeux.jeu.AvecCartes;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.generator.ChunkGenerator;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Le Manhunt : un ou deux coureurs doivent tuer le dragon de l'End avant que les chasseurs, guidés par leur boussole,
 * les attrapent. Chaque partie a son monde entier à elle (monde normal, Nether et End neufs, liés entre eux), supprimé à
 * la fin : jamais rien de la survie. La carte choisit le paysage du départ et le style du Camp du QG.
 */
public final class Manhunt implements TypeDeJeu, AvecCartes {

    public static final String ID = "manhunt";

    private final ReglagesManhunt reglages;

    public Manhunt(ReglagesManhunt reglages) {
        this.reglages = reglages;
    }

    public ReglagesManhunt reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Manhunt";
    }

    @Override
    public String description() {
        return "Coureurs contre chasseurs : tue le dragon de l'End avant de te faire attraper !";
    }

    @Override
    public List<String> infos() {
        return List.of("Un monde tout neuf à chaque partie", "Durée : environ 1 h (" + reglages.tempsLimiteMin()
                + " min au plus)", "Mieux à 3 à 8 joueurs");
    }

    @Override
    public Material icone() {
        return Material.DRAGON_HEAD; // (la boussole est celle du salon, l'œil de l'Ender « Regarder une partie »)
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
        // la vraie survie : coups, blocs, faim, chute, artisanat, objets jetés, explosions
        return new Regles(true, true, true, true, true, true, true, GameMode.SURVIVAL, reglages.dureeMaxSec(), true,
                true);
    }

    @Override
    public boolean mondeComplet() {
        return true;
    }

    @Override
    public long preparationMaxMs() {
        return 120_000;
    }

    @Override
    public int partiesMax() {
        return reglages.partiesMax();
    }

    @Override
    public Difficulty difficulteMonde() {
        return reglages.difficulte();
    }

    // ── la carte : le paysage du départ et le style du camp ──

    /** Porte la carte choisie jusqu'à la partie (le monde, lui, est généré comme en survie). */
    static final class CarteChoisie extends ChunkGenerator {
        final CarteManhunt carte;

        CarteChoisie(CarteManhunt carte) {
            this.carte = carte;
        }
    }

    @Override
    public Object dessin(long graine, int joueurs) {
        return CarteManhunt.choisir(reglages.carte(), null, graine);
    }

    @Override
    public Object dessin(long graine, int joueurs, @Nullable String carte) {
        return CarteManhunt.choisir(reglages.carte(), CarteManhunt.lire(carte), graine);
    }

    @Override
    public PlanArene plan(long graine, int joueurs, @Nullable Object dessin) {
        CarteManhunt c = dessin instanceof CarteManhunt x ? x : CarteManhunt.choisir(reglages.carte(), null, graine);
        // un plan provisoire : le vrai (le départ trouvé dans le monde neuf) vient de PartieManhunt#chercherDepart
        PlanArene.Point p = new PlanArene.Point(0.5, 100, 0.5, 0f, 0f);
        return new PlanArene(new CarteChoisie(c), List.of(p), p, 0, 0, PartieManhunt.BORDURE, Integer.MIN_VALUE / 2, 0);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    static CarteManhunt carte(PlanArene plan) {
        return plan.generateur() instanceof CarteChoisie c ? c.carte : CarteManhunt.PLAINES;
    }

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteManhunt c : CarteManhunt.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteManhunt c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public List<String> textePasDePreference() {
        return List.of("Le paysage du départ sera", "tiré au sort parmi les cinq.");
    }

    @Override
    public String phrasePasDePreference() {
        return "le paysage du départ sera tiré au sort parmi les cinq.";
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteManhunt c = CarteManhunt.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteManhunt c = impose == null ? null : CarteManhunt.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteManhunt> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteManhunt x = CarteManhunt.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteManhunt.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieManhunt(partie, reglages, carte(partie.plan()));
    }
}
