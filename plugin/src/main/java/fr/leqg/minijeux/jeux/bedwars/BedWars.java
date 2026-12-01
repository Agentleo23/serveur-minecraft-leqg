package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.jeu.AvecCartes;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.monde.Generateur;
import fr.leqg.minijeux.monde.Toile;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Le BedWars : chaque équipe a son île, son lit et sa forge. Tant que son lit tient, on réapparaît après quelques
 * secondes ; quand il est cassé, la prochaine mort est la dernière (élimination finale). On achète blocs, armes et
 * armures à la boutique avec le fer et l'or de sa forge, les diamants des îles d'à côté et les émeraudes du QG du
 * centre ; les diamants paient les améliorations de l'équipe. La dernière équipe en vie gagne. Seul, c'est un
 * entraînement (boutique, forge, ponts : jusqu'au temps ou à « /qg quitter »). Trois cartes ({@link CarteBedWars}) :
 * le QG, le Camping et la grande carte du Festival ; en automatique, la carte dépend du nombre de joueurs et du vote
 * de la file. La carte est dessinée hors du thread principal ({@link #dessin}).
 */
public final class BedWars implements TypeDeJeu, AvecCartes {

    public static final String ID = "bedwars";

    /**
     * Marge entre la limite de construction ({@link CarteQG#demiCote()}) et la bordure du monde. Minecraft dessine les
     * rayures de la bordure dès qu'on en est à moins de sa distance d'affichage (huit chunks dans l'arène : 128 blocs) :
     * avec cette marge, on ne les voit de nulle part sur la carte. Rien ne change pour la partie : on ne pose pas de
     * bloc au-delà de la limite de construction, et qui s'y aventure tombe dans le vide.
     */
    static final int MARGE_BORDURE = 128;

    /** La carte dessinée de chaque arène (retrouvée par la partie à partir de son générateur). */
    private static final Map<Toile, CarteQG> CARTES = new WeakHashMap<>();

    private final ReglagesBedWars reglages;

    public BedWars(ReglagesBedWars reglages) {
        this.reglages = reglages;
    }

    public ReglagesBedWars reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "BedWars";
    }

    @Override
    public String description() {
        return "Protège ton lit, casse celui des autres : la dernière équipe debout gagne !";
    }

    @Override
    public Material icone() {
        return Material.RED_BED;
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
        return new Regles(true, true, true, false, true, false, true, GameMode.SURVIVAL, reglages.dureeMaxMin() * 60,
                true, true);
    }

    /** La carte d'une partie de {@code joueurs} joueurs, et son dessin (logique pure : hors du thread principal). */
    CarteQG dessiner(long graine, int joueurs) {
        return dessiner(graine, joueurs, null);
    }

    /**
     * Pareil, avec la carte voulue par le vote ou l'admin ({@code voulue} : identifiant d'une {@link CarteBedWars},
     * null : celle des réglages). Elle est passée par l'appelant, jamais retenue ici : deux parties lancées avec la même
     * graine ne peuvent pas échanger leurs cartes.
     */
    CarteQG dessiner(long graine, int joueurs, @Nullable String voulue) {
        CarteBedWars type = reglages.carte(joueurs, voulue == null ? null : CarteBedWars.lire(voulue), graine);
        int equipes = reglages.nombreEquipes(joueurs, type.basesMax());
        return type.dessiner(equipes, graine);
    }

    @Override
    public boolean dessinLong() {
        return true;
    }

    @Override
    public Object dessin(long graine, int joueurs) {
        return dessiner(graine, joueurs);
    }

    @Override
    public Object dessin(long graine, int joueurs, @Nullable String carte) {
        return dessiner(graine, joueurs, carte);
    }

    @Override
    public PlanArene plan(long graine, int joueurs, @Nullable Object dessin) {
        CarteQG carte = dessin instanceof CarteQG c ? c : dessiner(graine, joueurs);
        synchronized (CARTES) {
            CARTES.put(carte.toile(), carte);
        }
        return plan(carte, joueurs);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteBedWars c : CarteBedWars.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteBedWars c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteBedWars c = CarteBedWars.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteBedWars c = impose == null ? null : CarteBedWars.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteBedWars> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteBedWars x = CarteBedWars.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteBedWars.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    /** Le plan d'une carte : chaque joueur apparaît sur la base de son équipe. */
    static PlanArene plan(CarteQG carte, int joueurs) {
        List<PlanArene.Point> spawns = new ArrayList<>();
        int equipes = carte.bases().size();
        for (int i = 0; i < Math.max(1, joueurs); i++) {
            CarteQG.Point a = carte.bases().get(Repartition.equipe(i, equipes).ordinal()).apparition();
            spawns.add(new PlanArene.Point(a.x(), a.y(), a.z(), a.yaw(), a.pitch()));
        }
        CarteQG.Point s = carte.spectateurs();
        int rayonChunks = (int) Math.ceil((carte.demiCote() - 8) / 16.0) + 1;
        return new PlanArene(new Generateur(carte.toile()), spawns, new PlanArene.Point(s.x(), s.y(), s.z(), s.yaw(),
                s.pitch()), 0.5, 0.5, 2 * (carte.demiCote() + MARGE_BORDURE), CarteQG.Y_VIDE, rayonChunks);
    }

    /** La carte d'un plan créé par ce jeu. */
    static CarteQG carte(PlanArene plan) {
        Toile t = (Toile) ((Generateur) plan.generateur()).dessin();
        synchronized (CARTES) {
            CarteQG c = CARTES.get(t);
            if (c == null) {
                throw new IllegalStateException("carte du BedWars introuvable");
            }
            return c;
        }
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieBedWars(partie, reglages, carte(partie.plan()));
    }
}
