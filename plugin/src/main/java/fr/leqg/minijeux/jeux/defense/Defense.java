package fr.leqg.minijeux.jeux.defense;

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
 * La Défense du QG : tous ensemble (1 à 8 joueurs) contre des vagues de monstres. Ils arrivent de leurs antres par des
 * chemins connus et arrachent les planches des barricades ; on les recloue (accroupi tout près, ou clic droit), on se
 * bat, on gagne des pièces ; entre deux vagues, la boutique (armes, armures, soins, améliorations, golem) et des portes
 * à acheter vers d'autres salles. À terre, un copain te relève ; sinon tu regardes jusqu'à la fin de la vague. Le QG
 * tombe si son cœur est détruit ou si plus personne n'est debout ; il tient s'il repousse la dernière vague. Trois
 * cartes au vote : le QG assiégé, le Village du QG, la Base enneigée.
 */
public final class Defense implements TypeDeJeu, AvecCartes {

    public static final String ID = "defense";

    private final ReglagesDefense reglages;

    public Defense(ReglagesDefense reglages) {
        this.reglages = reglages;
    }

    public ReglagesDefense reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Défense du QG";
    }

    @Override
    public String description() {
        return "Tous ensemble contre des vagues de monstres : recloue les barricades et protège le cœur du QG !";
    }

    @Override
    public Material icone() {
        return Material.BEACON;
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
        // pas de combat entre joueurs, aucun bloc cassé ni posé (les barricades et les portes, c'est le jeu), pas de faim,
        // pas de chute ; ni artisanat, ni objets jetés, ni explosions qui cassent (les creepers ne cassent rien)
        return new Regles(false, false, false, false, false, false, false, GameMode.SURVIVAL, reglages.dureeMaxSec(), true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    PlanDefense dessiner(long graine, @Nullable String voulue) {
        return CarteDefense.choisir(reglages.carte(), CarteDefense.lire(voulue), graine).dessiner(graine);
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
        PlanDefense d = dessin instanceof PlanDefense x ? x : dessiner(graine, null);
        return plan(d, joueurs);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    /** Le plan d'une carte dessinée (les états des blocs sont lus ici : thread principal). */
    static PlanArene plan(PlanDefense d, int joueurs) {
        return new PlanArene(new GenerateurMaquette(d.maquette(), d), d.apparitions(), d.spectateurs(),
                0.0, 0.0, d.bordure(), d.yVide(), d.rayonChunks());
    }

    /** La carte d'un plan créé par ce jeu. */
    static PlanDefense carte(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof PlanDefense d) {
            return d;
        }
        throw new IllegalStateException("carte de la Défense du QG introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteDefense c : CarteDefense.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteDefense c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteDefense c = CarteDefense.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteDefense c = impose == null ? null : CarteDefense.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteDefense> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteDefense x = CarteDefense.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteDefense.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieDefense(partie, reglages, carte(partie.plan()));
    }
}
