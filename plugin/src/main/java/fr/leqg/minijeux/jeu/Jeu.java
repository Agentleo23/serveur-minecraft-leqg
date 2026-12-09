package fr.leqg.minijeux.jeu;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * La logique propre d'une partie d'un jeu ; le cadre ({@link Partie}) s'occupe du reste : arène, compte à rebours,
 * élimination (dégâts mortels et vide interceptés : jamais de vraie mort), spectateurs, tableau, titres, fin et
 * retour au salon. Thread principal.
 */
public abstract class Jeu {

    protected final Partie partie;

    protected Jeu(Partie partie) {
        this.partie = partie;
    }

    /**
     * L'arène est chargée, juste avant que les joueurs y entrent (compte à rebours) : le décor qui demande le monde
     * (personnages, étiquettes, blocs à contenu…). Aucun joueur n'y est encore.
     */
    public void preparer() {
    }

    /**
     * Pour un jeu qui joue dans un monde complet (le Manhunt) : cherche, après la création du monde et avant l'entrée
     * des joueurs, le vrai plan de la partie (un bon départ, trouvé en arrière-plan). null (par défaut) : le plan du
     * type suffit. Le futur peut finir sur n'importe quel fil : la partie reprend sur le thread principal.
     */
    public java.util.concurrent.@Nullable CompletableFuture<PlanArene> chercherDepart() {
        return null;
    }

    /**
     * Un joueur en vie de cette partie se déconnecte pendant le jeu : true pour lui garder sa place (le jeu note ce
     * qu'il faut pour le remettre en jeu, et décide quand l'absence devient un abandon : {@link Partie#finAbsence}) ;
     * false (par défaut) : c'est un abandon tout de suite. Le joueur est encore là, avec ses affaires du jeu.
     */
    public boolean garderPlace(Player p) {
        return false;
    }

    /** Où remettre un absent qui revient (null : il ne peut pas revenir). */
    public org.bukkit.@Nullable Location reprise(java.util.UUID id) {
        return null;
    }

    /** Combien de temps (ms) l'absent a encore pour revenir avant d'être éliminé (-1 : inconnu). */
    public long absenceRestanteMs(java.util.UUID id) {
        return -1;
    }

    /** L'absent est de retour dans l'arène (déjà téléporté) : lui rendre ses affaires du jeu. */
    public void repris(Player p) {
    }

    /** Le départ est donné : objets, effets… (les joueurs sont à leur point d'apparition). */
    public void demarrer() {
    }

    /**
     * Un joueur en vie de cette partie, dans l'arène, prend un coup mortel ou tombe sous la carte (jamais de vraie
     * mort). Le jeu peut s'en occuper lui-même (réapparition…) en rendant true ; sinon (false, par défaut) le cadre
     * l'élimine.
     *
     * @param cause  « est tombé dans le vide », « a été éliminé »…
     * @param killer qui l'a frappé (ou lancé le projectile), s'il est connu
     */
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        return false;
    }

    /**
     * La partie est finie, juste avant que tout le monde revienne au salon et que l'arène soit supprimée : arrêter ses
     * tâches, retirer ce que le jeu a mis sur les joueurs (équipes du tableau…). Appelé une seule fois.
     */
    public void finir() {
    }

    /**
     * La partie est nettoyée, juste avant le retour de chacun au salon : ce que le jeu a montré aux joueurs et que le
     * salon ne remet pas (barre de boss, heure propre au joueur…). Thread principal, une seule fois.
     */
    public void nettoyer() {
    }

    /**
     * La ligne des joueurs au tableau (MiniMessage), sous le temps ; null pour ne pas l'afficher. Par défaut
     * « ● 3 joueurs en vie ».
     */
    public @Nullable String ligneVivants(int vivants) {
        return "<green>●</green> <white>" + Classement.enVie(vivants);
    }

    /**
     * Le compte des survivants dans le chat, après une élimination ou un abandon (« 2 joueurs en vie ») ; un jeu par
     * équipes y compte ses équipes. null : celui du cadre.
     */
    public @Nullable String compteVivants(int vivants) {
        return null;
    }

    /**
     * Le message aux autres quand un participant encore en jeu part (abandon : /qg quitter, /survie, déconnexion),
     * appelé juste après son départ ; null : celui du cadre (« Alice abandonne. 2 joueurs en vie. »).
     *
     * @param entreDeuxManches pendant un entracte
     */
    public @Nullable String texteAbandon(java.util.UUID id, String nom, boolean entreDeuxManches) {
        return null;
    }

    /**
     * Les stats communes du QG ({@code mj.<jeu>.parties}, {@code victoires}, {@code elimine}, {@code eliminations},
     * {@code abandons}) sont-elles comptées pour cette partie ? false pour un entraînement (seul sur la carte). Par
     * défaut : oui.
     */
    public boolean compteLesStats() {
        return true;
    }

    /**
     * Un coup qui tuerait ce joueur : true si le jeu laisse faire Minecraft parce qu'un totem d'immortalité le sauve
     * (le cadre ne l'élimine pas et le totem agit comme en survie). Par défaut : non, aucun totem dans les mini-jeux.
     */
    public boolean totemPossible(Player p, org.bukkit.event.entity.EntityDamageEvent.DamageCause cause) {
        return false;
    }

    /**
     * Une créature apparaît dans l'arène pendant le jeu (œuf d'apparition, support d'armure…) : true pour la laisser
     * apparaître. Par défaut, aucune : seules celles que le code fait apparaître (raison CUSTOM ou COMMAND) passent.
     */
    public boolean accepteCreature(CreatureSpawnEvent event) {
        return false;
    }

    /**
     * Un spectateur de l'arène est-il sorti de là où il peut regarder (dans une caverne : à travers la paroi) ? Il
     * revient alors au point des spectateurs. Par défaut : jamais (seule la bordure compte).
     */
    public boolean spectateurHorsLimite(org.bukkit.Location l) {
        return false;
    }

    /** Tous les 5 ticks pendant le jeu. */
    public void tick(long now) {
    }

    /** Un joueur vient d'être éliminé (déjà spectateur) ou est parti. */
    public void elimine(Participant p, @Nullable Player killer) {
    }

    /** null tant que la partie continue ; sinon le ou les gagnants. Par défaut : le dernier debout. */
    public Classement.@Nullable Resultat fin() {
        return Classement.dernierDebout(partie.participants());
    }

    /** Résultat à l'issue du temps imparti. Par défaut : les joueurs encore en vie, à égalité. */
    public Classement.Resultat finAuTemps() {
        List<String> alive = partie.participants().stream().filter(Participant::enVie).map(Participant::nom).toList();
        return new Classement.Resultat(alive, alive.size() > 1);
    }

    /**
     * La ligne « /qg quitter » en bas du tableau est-elle montrée à ce joueur ? Un jeu dont le tableau doit rester
     * étroit (il cacherait le jeu) peut la retirer par moments. Par défaut : toujours.
     */
    public boolean ligneQuitter(Player viewer) {
        return true;
    }

    /**
     * La durée de l'écran de fin (ms) ; un jeu peut la raccourcir (ex. seul) ou l'allonger (une belle fin à montrer).
     * Par défaut : celle des réglages.
     */
    public long dureeFinMs(long parDefaut) {
        return parDefaut;
    }

    /**
     * Le sous-titre du compte à rebours (MiniMessage, sans couleur : il est écrit en gris), par exemple le jeu et la
     * carte. Par défaut : le nom du jeu.
     */
    public String sousTitreDepart() {
        return partie.type().nom();
    }

    /** Le titre du tableau pour ce joueur (MiniMessage), ou null pour le nom du jeu. Par défaut : null. */
    public @Nullable String titreTableau(Player viewer) {
        return null;
    }

    /** Lignes du tableau pendant le jeu (MiniMessage), sous le temps et les joueurs en vie. */
    public List<String> lignes(Player viewer) {
        return List.of();
    }

    /**
     * La ligne du temps au tableau pendant le jeu (MiniMessage), ou null pour celle du cadre (temps restant de la
     * partie). Un jeu en manches y met le temps de la manche.
     */
    public @Nullable String ligneTemps(long now) {
        return null;
    }

    /** Ce qu'on dit d'un joueur qui tombe sous la carte, après son pseudo (« est tombé dans le vide »). */
    public String chute() {
        return "est tombé dans le vide";
    }

    /**
     * Le titre de fin propre au jeu (MiniMessage : {titre, sous-titre}), quand la partie se termine par une victoire ou
     * à la fin du temps ; null pour celui du cadre (« Alice gagne ! »).
     */
    public String @Nullable [] titreDeFin(Classement.Resultat resultat) {
        return null;
    }

    /** Une ligne de bilan pour ce joueur à la fin de la partie (MiniMessage : « Tu as cassé 87 blocs »), ou null. */
    public @Nullable String bilan(Player viewer) {
        return null;
    }

    /**
     * Un événement de jeu d'un joueur en vie de cette partie, dans l'arène, pendant le jeu : bloc cassé ou posé
     * ({@code BlockBreakEvent}, {@code BlockPlaceEvent}), projectile lancé ou qui touche ({@code ProjectileLaunchEvent},
     * {@code ProjectileHitEvent}), clic droit ({@code PlayerInteractEvent}, hors objets du salon), clic sur une
     * entité ({@code PlayerInteractEntityEvent}, annulé avant s'il n'est pas en jeu), coup porté à un autre joueur
     * ({@code EntityDamageByEntityEvent}, quand le combat est permis : {@code p} est celui qui frappe), objet consommé
     * ({@code PlayerItemConsumeEvent}) ou jeté ({@code PlayerDropItemEvent}, quand c'est permis), clic dans son
     * inventaire ({@code InventoryClickEvent}, hors menus). Le jeu peut l'annuler ou agir.
     */
    public void evenement(Player p, Event e) {
    }

    /**
     * Un événement de l'arène sans joueur en jeu derrière lui, pendant le jeu : coup porté à une entité qui n'est pas
     * un joueur ({@code EntityDamageEvent} ; déjà annulé pour les personnages et les objets au sol). Le jeu peut agir.
     */
    public void evenementArene(Event e) {
    }

    /**
     * Une explosion dans l'arène pendant le jeu (TNT, boule de feu) : les blocs qu'elle a le droit de casser parmi
     * ceux qu'elle toucherait. Par défaut, aucun.
     */
    public List<Block> explosion(List<Block> blocs) {
        return List.of();
    }
}
