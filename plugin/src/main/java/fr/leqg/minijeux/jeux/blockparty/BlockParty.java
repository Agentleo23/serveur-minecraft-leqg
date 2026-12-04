package fr.leqg.minijeux.jeux.blockparty;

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
 * Le Block Party : on danse sur une piste de carrés de couleur ; quand la musique s'arrête, une couleur s'affiche et il
 * faut vite se mettre sur un carré de cette couleur : tous les autres disparaissent, qui tombe est éliminé. Le sol
 * revient, la musique reprend, le temps pour trouver la couleur raccourcit à chaque manche. Le dernier debout gagne ;
 * ceux encore debout après la dernière manche gagnent ensemble. Des bonus apparaissent parfois sur la piste. Trois
 * cartes au vote : la Boîte de nuit du QG, la Fête foraine, la Plage au coucher du soleil. Seul : un entraînement.
 */
public final class BlockParty implements TypeDeJeu, AvecCartes {

    public static final String ID = "blockparty";

    private final ReglagesBlockParty reglages;

    public BlockParty(ReglagesBlockParty reglages) {
        this.reglages = reglages;
    }

    public ReglagesBlockParty reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Block Party";
    }

    @Override
    public String description() {
        return "Danse ! Quand la musique s'arrête, file sur la bonne couleur : les autres carrés disparaissent.";
    }

    @Override
    public Material icone() {
        return Material.MAGENTA_GLAZED_TERRACOTTA;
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
        CarteBlockParty c = CarteBlockParty.choisir(reglages.carte(), CarteBlockParty.lire(voulue), graine);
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
        throw new IllegalStateException("carte du Block Party introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteBlockParty c : CarteBlockParty.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteBlockParty c) {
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
        CarteBlockParty c = CarteBlockParty.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteBlockParty c = impose == null ? null : CarteBlockParty.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteBlockParty> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteBlockParty x = CarteBlockParty.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteBlockParty.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieBlockParty(partie, reglages, arene(partie.plan()));
    }
}
