package fr.leqg.minijeux.jeux.lemur;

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
 * Le Mur : des murs avancent vers un plateau suspendu ; chacun est percé de trous de formes variées (debout, accroupi,
 * en sautant, et des formes pour rire : étoile, cœur, logo du QG…). Il faut se mettre dans un trou, dans la bonne
 * position : le mur pousse dans le vide (ou à l'eau) tous ceux qu'il touche. Les vagues vont de plus en plus vite,
 * viennent parfois d'un autre côté, deux par deux, et à la fin il y a moins de places que de joueurs. Le dernier
 * debout gagne ; trois cartes au vote : le Plateau télé, le Quai des Docks, le Temple dans les nuages. Seul, c'est un
 * entraînement (chaque forme dans l'ordre, jusqu'à trois essais par forme).
 */
public final class LeMur implements TypeDeJeu, AvecCartes {

    public static final String ID = "lemur";

    private final ReglagesLeMur reglages;

    public LeMur(ReglagesLeMur reglages) {
        this.reglages = reglages;
    }

    public ReglagesLeMur reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Le Mur";
    }

    @Override
    public String description() {
        return "Des murs troués foncent sur le plateau : glisse-toi dans un trou, ou tu tombes !";
    }

    @Override
    public Material icone() {
        return Material.BRICK_WALL;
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
        // des coups permis (pour se pousser : le jeu les annule et pousse lui-même, sans dégâts), rien à casser ni à
        // poser, pas de faim ni de dégâts de chute ; la durée n'est qu'un filet de sécurité (les vagues ont leur fin)
        return new Regles(reglages.coups(), false, false, false, false, false, false, GameMode.ADVENTURE,
                reglages.dureeMaxSec(), true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    /** La carte de cette partie (voulue : identifiant du vote ou de l'admin, null : les réglages ou le hasard). */
    Arene dessiner(long graine, int joueurs, @Nullable String voulue) {
        CarteLeMur c = CarteLeMur.choisir(reglages.carte(), CarteLeMur.lire(voulue), graine);
        return c.dessiner(joueurs, graine);
    }

    @Override
    public boolean dessinLong() {
        return true;
    }

    @Override
    public Object dessin(long graine, int joueurs) {
        return dessiner(graine, joueurs, null);
    }

    @Override
    public Object dessin(long graine, int joueurs, @Nullable String carte) {
        return dessiner(graine, joueurs, carte);
    }

    @Override
    public PlanArene plan(long graine, int joueurs, @Nullable Object dessin) {
        Arene a = dessin instanceof Arene x ? x : dessiner(graine, joueurs, null);
        return plan(a);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    /** Le plan d'une carte dessinée (les états des blocs sont lus ici : thread principal). */
    static PlanArene plan(Arene a) {
        return new PlanArene(new GenerateurMaquette(a.maquette(), a), a.apparitions(), a.spectateurs(), 0.5, 0.5,
                a.bordure(), a.yElimination(), a.rayonChunks());
    }

    /** La carte d'un plan créé par ce jeu. */
    static Arene arene(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof Arene a) {
            return a;
        }
        throw new IllegalStateException("carte du TNT Run introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteLeMur c : CarteLeMur.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteLeMur c) {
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
        CarteLeMur c = CarteLeMur.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteLeMur c = impose == null ? null : CarteLeMur.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteLeMur> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteLeMur x = CarteLeMur.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteLeMur.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieLeMur(partie, reglages, arene(partie.plan()));
    }
}
