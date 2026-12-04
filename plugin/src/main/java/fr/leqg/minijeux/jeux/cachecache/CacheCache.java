package fr.leqg.minijeux.jeux.cachecache;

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
 * Le Cache-cache déguisé (le « Block Hunt » / « Prop Hunt ») : les cacheurs se déguisent en un objet du décor (un
 * tonneau, une citrouille…) et se cachent ; immobiles quelques secondes, ils deviennent un vrai bloc aligné sur les
 * autres. Les chercheurs, enfermés pendant ce temps, les cherchent ensuite à l'épée ; un cacheur trouvé devient
 * chercheur. Les cacheurs gagnent s'il en reste un à la fin du temps. Trois cartes au vote : le Village du QG, le
 * Manoir hanté, l'Entrepôt du QG. Seul, c'est une visite de la carte (déguisements compris).
 */
public final class CacheCache implements TypeDeJeu, AvecCartes {

    public static final String ID = "cachecache";

    private final ReglagesCacheCache reglages;

    public CacheCache(ReglagesCacheCache reglages) {
        this.reglages = reglages;
    }

    public ReglagesCacheCache reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Cache-cache déguisé";
    }

    @Override
    public String description() {
        return "Déguise-toi en objet du décor et cache-toi… ou trouve ceux qui se cachent !";
    }

    @Override
    public Material icone() {
        return Material.BARREL;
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
        // les coups passent par le jeu (personne ne prend de vrais dégâts) ; rien à casser ni à poser, pas de faim ni de
        // chute, rien à jeter ; la durée n'est qu'un filet de sécurité (le jeu a sa minuterie)
        return new Regles(true, false, false, false, false, false, false, GameMode.ADVENTURE, reglages.dureeMaxSec(),
                true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    PlanCache dessiner(long graine, @Nullable String voulue) {
        CarteCacheCache c = CarteCacheCache.choisir(reglages.carte(), CarteCacheCache.lire(voulue), graine);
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
        PlanCache d = dessin instanceof PlanCache x ? x : dessiner(graine, null);
        return plan(d);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    /** Le plan d'une carte dessinée (les états des blocs sont lus ici : thread principal). */
    static PlanArene plan(PlanCache d) {
        return new PlanArene(new GenerateurMaquette(d.maquette(), d), d.departs(), d.spectateurs(), 0.5, 0.5,
                d.bordure(), d.yElimination(), d.rayonChunks());
    }

    /** La carte d'un plan créé par ce jeu. */
    static PlanCache carte(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof PlanCache d) {
            return d;
        }
        throw new IllegalStateException("carte du Cache-cache introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteCacheCache c : CarteCacheCache.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteCacheCache c) {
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
        CarteCacheCache c = CarteCacheCache.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteCacheCache c = impose == null ? null : CarteCacheCache.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteCacheCache> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteCacheCache x = CarteCacheCache.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteCacheCache.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieCacheCache(partie, reglages, carte(partie.plan()));
    }
}
