package fr.leqg.minijeux.jeux.parkour;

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
 * Parkour et Dropper : un seul jeu, deux façons de jouer, selon la carte choisie au vote. Au Parkour, on court un
 * parcours de sauts au chrono (points de sauvegarde, on repart du dernier en tombant) ; au Dropper, on se laisse tomber
 * dans trois puits l'un après l'autre, sans rien toucher, jusqu'à l'eau du fond. Tout le monde court en même temps,
 * sans se gêner ; seul, on joue contre ses records. Trois parcours et trois suites de puits, dessinés par le code.
 */
public final class Parkour implements TypeDeJeu, AvecCartes {

    public static final String ID = "parkour";

    private final ReglagesParkour reglages;

    public Parkour(ReglagesParkour reglages) {
        this.reglages = reglages;
    }

    public ReglagesParkour reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Parkour et Dropper";
    }

    @Override
    public String description() {
        return "Saute de toit en toit au chrono, ou tombe dans les puits sans rien toucher !";
    }

    @Override
    public Material icone() {
        return Material.FEATHER;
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
        // ni coups, ni blocs, ni faim, ni dégâts de chute : on court contre le chrono, jamais les uns contre les autres
        return new Regles(false, false, false, false, false, false, false, GameMode.ADVENTURE,
                reglages.dureeMaxSec(), true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    Carte dessiner(long graine, @Nullable String voulue) {
        return CarteParkour.choisir(reglages.carte(), reglages.mode(), CarteParkour.lire(voulue), graine)
                .dessiner(graine);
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
        return plan(dessin instanceof Carte c ? c : dessiner(graine, null));
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    static PlanArene plan(Carte c) {
        return new PlanArene(new GenerateurMaquette(c.maquette(), c), c.apparitions(), c.spectateurs(),
                c.centreX(), c.centreZ(), c.bordure(), c.yElimination(), c.rayonChunks());
    }

    static Carte carte(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof Carte c) {
            return c;
        }
        throw new IllegalStateException("carte du Parkour introuvable");
    }

    // ── le choix de la carte ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteParkour c : CarteParkour.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteParkour c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public List<String> textePasDePreference() {
        return List.of("La carte sera tirée au sort", "parmi les six.");
    }

    @Override
    public String phrasePasDePreference() {
        return "la carte sera tirée au sort parmi les six.";
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteParkour c = CarteParkour.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteParkour c = impose == null ? null : CarteParkour.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteParkour> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteParkour x = CarteParkour.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteParkour.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieParkour(partie, reglages, carte(partie.plan()));
    }
}
