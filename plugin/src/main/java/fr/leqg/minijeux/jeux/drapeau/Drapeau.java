package fr.leqg.minijeux.jeux.drapeau;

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
 * La Capture du drapeau : deux équipes, Rouge et Bleue, chacune son drapeau sur son socle, au milieu de sa base. On
 * vole le drapeau ennemi en le touchant et on le ramène à son propre socle : un point, seulement si son propre drapeau
 * est à sa place. Le porteur brille, va un peu moins vite et se soigne mal ; tué, il lâche le drapeau (un défenseur
 * qui le touche le renvoie chez lui, un attaquant le reprend, seul il revient tout seul). On réapparaît dans sa base,
 * avec l'équipement de sa classe. La première équipe à trois captures gagne (ou celle qui mène à la fin du temps ;
 * à égalité : mort subite). Trois cartes symétriques au vote : les Deux Forts, la Ville du QG, le Canyon.
 */
public final class Drapeau implements TypeDeJeu, AvecCartes {

    public static final String ID = "drapeau";

    private final ReglagesDrapeau reglages;
    /** La dernière classe choisie par chaque joueur (en mémoire : on la retrouve à la partie suivante). */
    private final Map<UUID, Classe> classes = new java.util.concurrent.ConcurrentHashMap<>();

    public Drapeau(ReglagesDrapeau reglages) {
        this.reglages = reglages;
    }

    public ReglagesDrapeau reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Capture du drapeau";
    }

    @Override
    public String description() {
        return "Rouges contre Bleus : vole le drapeau ennemi et ramène-le chez toi, sans te faire voler le tien !";
    }

    @Override
    public Material icone() {
        return Material.RED_BANNER;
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
        // combat, blocs (seuls ceux posés par les joueurs se cassent : le jeu s'en occupe), pas de faim, chute ; ni
        // artisanat, ni objets jetés, ni explosions
        return new Regles(true, true, true, false, true, false, false, GameMode.SURVIVAL, reglages.dureeMaxSec(), true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    PlanDrapeau dessiner(long graine, @Nullable String voulue) {
        return CarteDrapeau.choisir(reglages.carte(), CarteDrapeau.lire(voulue), graine).dessiner(graine);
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
        PlanDrapeau d = dessin instanceof PlanDrapeau x ? x : dessiner(graine, null);
        return plan(d, joueurs);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    /** Le plan d'une carte dessinée (les états des blocs sont lus ici : thread principal). */
    static PlanArene plan(PlanDrapeau d, int joueurs) {
        return new PlanArene(new GenerateurMaquette(d.maquette(), d), d.apparitions(joueurs), d.spectateurs(),
                0.0, 0.0, d.bordure(), d.yVide(), d.rayonChunks());
    }

    /** La carte d'un plan créé par ce jeu. */
    static PlanDrapeau carte(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof PlanDrapeau d) {
            return d;
        }
        throw new IllegalStateException("carte de la Capture du drapeau introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteDrapeau c : CarteDrapeau.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteDrapeau c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteDrapeau c = CarteDrapeau.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteDrapeau c = impose == null ? null : CarteDrapeau.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteDrapeau> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteDrapeau x = CarteDrapeau.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteDrapeau.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieDrapeau(partie, reglages, carte(partie.plan()), classes);
    }
}
