package fr.leqg.minijeux.jeux.tntrun;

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
 * Le TNT Run : des étages de sable posés sur de la TNT ; chaque bloc sur lequel on passe tombe juste après (sans
 * explosion : rien n'est abîmé). Il faut courir sans s'arrêter ; qui tombe sous le dernier étage est éliminé de la
 * manche, le dernier debout la gagne. Deux doubles sauts par manche (la plume) pour se rattraper. Trois cartes au vote :
 * le QG, la Mine, les Nuages. Seul, c'est un entraînement (une manche, jusqu'à ce qu'on tombe tout en bas).
 */
public final class TntRun implements TypeDeJeu, AvecCartes {

    public static final String ID = "tntrun";

    private final ReglagesTntRun reglages;

    public TntRun(ReglagesTntRun reglages) {
        this.reglages = reglages;
    }

    public ReglagesTntRun reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "TNT Run";
    }

    @Override
    public String description() {
        return "Le sol tombe derrière toi : cours sans t'arrêter, le dernier debout gagne la manche !";
    }

    @Override
    public Material icone() {
        return Material.TNT;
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
        // pas de coups, rien à casser ni à poser, pas de faim ni de dégâts de chute ; la durée n'est qu'un filet de
        // sécurité (chaque manche a la sienne)
        return new Regles(false, false, false, false, false, false, false, GameMode.ADVENTURE, reglages.dureeMaxSec(),
                true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    /** La carte de cette partie (voulue : identifiant du vote ou de l'admin, null : les réglages ou le hasard). */
    Arene dessiner(long graine, int joueurs, @Nullable String voulue) {
        CarteTntRun c = CarteTntRun.choisir(reglages.carte(), CarteTntRun.lire(voulue), graine);
        return c.dessiner(joueurs, reglages.etages(), graine);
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
        for (CarteTntRun c : CarteTntRun.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteTntRun c) {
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
        CarteTntRun c = CarteTntRun.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteTntRun c = impose == null ? null : CarteTntRun.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteTntRun> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteTntRun x = CarteTntRun.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteTntRun.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieTntRun(partie, reglages, arene(partie.plan()));
    }
}
