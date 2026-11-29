package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.monde.Generateur;
import fr.leqg.minijeux.monde.Toile;
import org.bukkit.GameMode;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Le BedWars : chaque équipe a son île, son lit et sa forge. Tant que son lit tient, on réapparaît après quelques
 * secondes ; quand il est cassé, la prochaine mort est la dernière (élimination finale). On achète blocs, armes et
 * armures à la boutique avec le fer et l'or de sa forge, les diamants des îles d'à côté et les émeraudes du QG du
 * centre ; les diamants paient les améliorations de l'équipe. La dernière équipe en vie gagne. Seul, c'est un
 * entraînement (boutique, forge, ponts : jusqu'au temps ou à « /qg quitter »).
 */
public final class BedWars implements TypeDeJeu {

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

    @Override
    public PlanArene plan(long graine, int joueurs) {
        int equipes = reglages.nombreEquipes(joueurs);
        CarteQG carte = CarteQG.dessiner(equipes, graine);
        synchronized (CARTES) {
            CARTES.put(carte.toile(), carte);
        }
        return plan(carte, joueurs);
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
