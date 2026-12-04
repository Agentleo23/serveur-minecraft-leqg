package fr.leqg.minijeux.jeux.dessine;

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
 * Le Dessine et devine : chacun son tour, un joueur choisit un mot parmi trois et le dessine sur un grand tableau ; les
 * autres, assis sur les gradins, devinent dans le chat. Plus on trouve vite, plus on marque ; le dessinateur marque pour
 * chaque joueur qui trouve. Le mot n'est jamais montré à ceux qui cherchent encore. Trois salles au vote : l'Atelier du
 * QG, le Cinéma du QG, la Salle de classe. Seul : un entraînement, pour dessiner librement.
 */
public final class Dessine implements TypeDeJeu, AvecCartes {

    public static final String ID = "dessine";
    /** Garde-fou : une partie ne dure jamais plus que ça (12 joueurs, 2 tours, tous les temps au maximum). */
    static final int DUREE_MAX_MIN = 60;

    private final ReglagesDessine reglages;

    public Dessine(ReglagesDessine reglages) {
        this.reglages = reglages;
    }

    public ReglagesDessine reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Dessine et devine";
    }

    @Override
    public String description() {
        return "Chacun son tour dessine un mot au tableau ; les autres le devinent dans le chat. Le plus rapide gagne !";
    }

    @Override
    public Material icone() {
        return Material.PAINTING;
    }

    @Override
    public int minJoueurs() {
        return reglages.joueursMin();
    }

    @Override
    public int maxJoueurs() {
        return reglages.joueursMaxEffectif();
    }

    @Override
    public boolean visible() {
        return reglages.visible();
    }

    @Override
    public Regles regles() {
        // rien ne se casse, rien ne se pose, pas de combat, pas de faim ni de chute : on dessine et on devine
        return new Regles(false, false, false, false, false, false, false, GameMode.ADVENTURE, DUREE_MAX_MIN * 60,
                true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    PlanDessine dessiner(long graine, @Nullable String voulue) {
        return CarteDessine.choisir(reglages.carte(), CarteDessine.lire(voulue), graine).dessiner(graine);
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
        PlanDessine d = dessin instanceof PlanDessine x ? x : dessiner(graine, null);
        return plan(d);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    static PlanArene plan(PlanDessine d) {
        return new PlanArene(new GenerateurMaquette(d.maquette(), d), d.places(), d.spectateurs(), 0.5, 16.5,
                d.bordure(), d.yElimination(), d.rayonChunks());
    }

    static PlanDessine carte(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof PlanDessine d) {
            return d;
        }
        throw new IllegalStateException("salle du Dessine et devine introuvable");
    }

    // ── le choix de la salle (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteDessine c : CarteDessine.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteDessine c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public List<String> textePasDePreference() {
        return List.of("La salle sera tirée au sort.");
    }

    @Override
    public String phrasePasDePreference() {
        return "la salle sera tirée au sort.";
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteDessine c = CarteDessine.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteDessine c = impose == null ? null : CarteDessine.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteDessine> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteDessine x = CarteDessine.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteDessine.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieDessine(partie, reglages, carte(partie.plan()));
    }
}
