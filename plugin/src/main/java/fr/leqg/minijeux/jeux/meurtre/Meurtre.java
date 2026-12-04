package fr.leqg.minijeux.jeux.meurtre;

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
 * Le Meurtre au QG (le « Murder Mystery ») : un meurtrier caché parmi les joueurs, armé d'une épée ; un détective avec
 * un arc ; les autres sont innocents et ramassent de l'or pour gagner un arc. Les innocents gagnent si le meurtrier
 * meurt ou si le temps passe ; le meurtrier gagne s'il ne reste plus personne. Pseudos cachés, morts muets. Trois cartes
 * au vote : le Manoir du QG, le Train de nuit, la Base secrète. Seul, c'est un entraînement (l'or, l'arc).
 */
public final class Meurtre implements TypeDeJeu, AvecCartes {

    public static final String ID = "meurtre";

    private final ReglagesMeurtre reglages;

    public Meurtre(ReglagesMeurtre reglages) {
        this.reglages = reglages;
    }

    public ReglagesMeurtre reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Meurtre au QG";
    }

    @Override
    public String description() {
        return "Un meurtrier se cache parmi vous : trouve-le avant qu'il ne reste plus personne !";
    }

    @Override
    public Material icone() {
        return Material.IRON_SWORD;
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
        // les coups passent par le jeu (seule l'épée du meurtrier et les flèches tuent) ; rien à casser ni à poser, pas
        // de faim ni de chute, rien à jeter ; la durée n'est qu'un filet de sécurité (le jeu a sa minuterie)
        return new Regles(true, false, false, false, false, false, false, GameMode.ADVENTURE, reglages.dureeMaxSec(),
                true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    CarteDessinee dessiner(long graine, @Nullable String voulue) {
        CarteMeurtre c = CarteMeurtre.choisir(reglages.carte(), CarteMeurtre.lire(voulue), graine);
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
        CarteDessinee d = dessin instanceof CarteDessinee x ? x : dessiner(graine, null);
        return plan(d);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    /** Le plan d'une carte dessinée (les états des blocs sont lus ici : thread principal). */
    static PlanArene plan(CarteDessinee d) {
        return new PlanArene(new GenerateurMaquette(d.maquette(), d), d.departs(), d.spectateurs(), 0.5, 0.5,
                d.bordure(), d.yElimination(), d.rayonChunks());
    }

    /** La carte d'un plan créé par ce jeu. */
    static CarteDessinee carte(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof CarteDessinee d) {
            return d;
        }
        throw new IllegalStateException("carte du Meurtre au QG introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteMeurtre c : CarteMeurtre.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteMeurtre c) {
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
        CarteMeurtre c = CarteMeurtre.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteMeurtre c = impose == null ? null : CarteMeurtre.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteMeurtre> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteMeurtre x = CarteMeurtre.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteMeurtre.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieMeurtre(partie, reglages, carte(partie.plan()));
    }
}
