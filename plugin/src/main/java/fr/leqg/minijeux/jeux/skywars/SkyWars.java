package fr.leqg.minijeux.jeux.skywars;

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
 * Le Sky Wars : chacun (ou chaque équipe de deux) commence sur son île flottante, dans une cage de verre qui s'ouvre au
 * départ. Les coffres de l'île donnent de quoi construire un pont, une arme et un peu d'armure ; les îles du milieu et
 * celle du centre ont mieux. Pas de réapparition : tomber dans le vide ou mourir, c'est fini. Le dernier debout (ou la
 * dernière équipe) gagne. Les coffres se remplissent une fois en cours de partie, puis la bordure rétrécit vers le
 * centre. Trois cartes au vote : l'Archipel du QG (12 îles), les Îles volcaniques, le Royaume des glaces (8 îles).
 * Pas de kits : tout le monde part à égalité, avec le même butin de départ.
 */
public final class SkyWars implements TypeDeJeu, AvecCartes {

    public static final String ID = "skywars";

    private final ReglagesSkyWars reglages;

    public SkyWars(ReglagesSkyWars reglages) {
        this.reglages = reglages;
    }

    public ReglagesSkyWars reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Sky Wars";
    }

    @Override
    public String description() {
        return reglages.parDeux()
                ? "Par deux, chacun sur son île : pille les coffres, construis des ponts, sois la dernière équipe debout !"
                : "Chacun sur son île : pille les coffres, construis des ponts, sois le dernier debout !";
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
        return reglages.joueursMaxEffectif();
    }

    @Override
    public boolean visible() {
        return reglages.visible();
    }

    @Override
    public Regles regles() {
        // combat, blocs (seulement ceux posés par les joueurs se cassent : le jeu s'en occupe), faim, chute, artisanat
        // (bâtons, planches, établi…), on jette ce qu'on veut ; pas d'explosions
        return new Regles(true, true, true, true, true, true, true, GameMode.SURVIVAL, reglages.dureeMaxMin() * 60,
                true);
    }

    // ── la carte (dessinée hors du thread principal) ──

    PlanSkyWars dessiner(long graine, int joueurs, @Nullable String voulue) {
        int groupes = Groupes.nombre(joueurs, reglages.joueursParEquipe());
        CarteSkyWars c = CarteSkyWars.choisir(reglages.carte(), CarteSkyWars.lire(voulue), groupes, graine);
        return c.dessiner(graine);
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
        PlanSkyWars d = dessin instanceof PlanSkyWars x ? x : dessiner(graine, joueurs, null);
        return plan(d, joueurs, reglages.joueursParEquipe());
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(graine, joueurs, null);
    }

    /** Le plan d'une carte dessinée (les états des blocs sont lus ici : thread principal). */
    static PlanArene plan(PlanSkyWars d, int joueurs, int parEquipe) {
        return new PlanArene(new GenerateurMaquette(d.maquette(), d), d.apparitions(joueurs, parEquipe), d.spectateurs(),
                0.5, 0.5, d.bordureDepart(), d.yElimination(), d.rayonChunks());
    }

    /** La carte d'un plan créé par ce jeu. */
    static PlanSkyWars carte(PlanArene plan) {
        if (plan.generateur() instanceof GenerateurMaquette g && g.carte() instanceof PlanSkyWars d) {
            return d;
        }
        throw new IllegalStateException("carte du Sky Wars introuvable");
    }

    // ── le choix de la carte (vote au salon, ou admin) ──

    @Override
    public List<Choix> cartes() {
        List<Choix> out = new ArrayList<>();
        for (CarteSkyWars c : CarteSkyWars.values()) {
            out.add(choix(c));
        }
        return out;
    }

    private static Choix choix(CarteSkyWars c) {
        return new Choix(c.id(), c.nom(), c.description(), c.icone());
    }

    @Override
    public List<String> textePasDePreference() {
        return List.of("La carte sera tirée au sort", "parmi celles qui ont assez d'îles.");
    }

    @Override
    public String phrasePasDePreference() {
        return "la carte sera tirée au sort parmi celles qui ont assez d'îles.";
    }

    @Override
    public boolean voteOuvert() {
        return reglages.voteOuvert();
    }

    @Override
    public @Nullable Choix carte(String id) {
        CarteSkyWars c = CarteSkyWars.lire(id);
        return c == null ? null : choix(c);
    }

    @Override
    public @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose) {
        CarteSkyWars c = impose == null ? null : CarteSkyWars.lire(impose);
        if (c == null && voteOuvert()) {
            Map<UUID, CarteSkyWars> v = new HashMap<>();
            votes.forEach((id, nom) -> {
                CarteSkyWars x = CarteSkyWars.lire(nom);
                if (x != null) {
                    v.put(id, x);
                }
            });
            c = CarteSkyWars.depouiller(v, graine);
        }
        return c == null ? null : choix(c);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieSkyWars(partie, reglages, carte(partie.plan()));
    }
}
