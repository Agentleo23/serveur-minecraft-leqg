package fr.leqg.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.loupgarou.coeur.Attente;
import fr.leqg.loupgarou.coeur.Aube;
import fr.leqg.loupgarou.coeur.Cause;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Horloge;
import fr.leqg.loupgarou.coeur.Lieux;
import fr.leqg.loupgarou.coeur.Maison;
import fr.leqg.loupgarou.coeur.Mort;
import fr.leqg.loupgarou.coeur.Morts;
import fr.leqg.loupgarou.coeur.ObjetJeu;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Point;
import fr.leqg.loupgarou.coeur.Role;
import fr.leqg.loupgarou.coeur.Scrutin;
import fr.leqg.loupgarou.coeur.Victoire;
import fr.leqg.loupgarou.coeur.Vote;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Bell;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Le jeu physique (docs/dev/LOUP-GAROU.md, § 4, § 5 et § 0 ter) : chaque étape du jour de jeu (réveil, cloche, vote,
 * verdict, coucher, nuit, heure de la Sorcière), les actions de chaque rôle <b>avec son objet, sur place</b> (jamais
 * par une commande), les décisions qui suivent une mort (menus), les annonces (titres, barre de boss, sons, cloche)
 * et la tombe décor devant l'entrée des morts.
 *
 * <p>Tout ce qui compte pour le jeu est dans {@link PartieLG} et écrit sur le disque à chaque changement ; ce qui
 * reste en mémoire (barres de boss, actions en cours de quelques secondes, délais des menus) se refait tout seul
 * après un redémarrage. Thread principal uniquement.</p>
 */
final class JeuLG implements Listener {

    /** Voyante : regarder sa cible dans la longue-vue pendant 5 s, à 16 blocs au plus. */
    static final int VOYANTE_TICKS = 100;
    static final double VOYANTE_PORTEE = 16;
    /** Salvateur : bouclier levé devant l'entrée (4 blocs) pendant 5 s. */
    static final int SALVATEUR_TICKS = 100;
    static final double ENTREE_PORTEE = 4;
    /** Petite Fille : accroupie, immobile, dehors, pendant 10 s ; loups sentis à 40 blocs, elle est repérée à 8. */
    static final int PETITE_FILLE_TICKS = 200;
    static final double PETITE_FILLE_ECOUTE = 40;
    static final double PETITE_FILLE_REPEREE = 8;
    /** Sorcière : la potion de mort se lance sur un joueur visé à 8 blocs. */
    static final double POTION_PORTEE = 8;
    /** Cupidon : toucher (3 blocs). */
    static final double TOUCHER_PORTEE = 3.5;
    /** Chasseur : il vise loin (64 blocs) ; sinon, son menu. */
    static final double ARC_PORTEE = 64;
    /** Délais des décisions (ms). */
    static final long DELAI_DECISION = 30_000;
    static final long DELAI_HORS_LIGNE = 120_000;
    static final long DELAI_TRANCHE = 20_000;
    /** Second tour : 30 s de jeu (600 ticks). */
    static final long SECOND_TOUR_TICKS = 600;

    private final LeqgPlugin plugin;
    private final LoupGarouModule m;
    private final Random hasard = new Random();

    /** Action en cours (quelques secondes, en mémoire). */
    private record EnCours(String type, @Nullable UUID cible, int ticks, Location depart) {
    }

    private final Map<UUID, EnCours> enCours = new HashMap<>();
    /** Petites Filles repérées cette nuit (prises sur le fait si les loups les griffent). */
    private final Set<UUID> reperees = new HashSet<>();
    /** Échéance (ms) de chaque décision en attente (numéro → heure). */
    private final Map<Integer, Long> echeances = new HashMap<>();
    /** Choix en cours du Bouc Émissaire (votants cochés). */
    private final Map<Integer, Set<UUID>> coches = new HashMap<>();
    private final Map<UUID, BossBar> barres = new HashMap<>();
    private long derniereRelance;
    private long derniereNuitRefusee;

    JeuLG(LeqgPlugin plugin, LoupGarouModule m) {
        this.plugin = plugin;
        this.m = m;
    }

    /** La partie si elle se joue en ce moment (ni finie, ni en pause : en pause, aucune action ne compte). */
    private @Nullable PartieLG enCours() {
        PartieLG p = m.partie();
        return p != null && p.etat() == PartieLG.Etat.EN_COURS && !p.pause() ? p : null;
    }

    /** /lg pause : les actions qui durent s'arrêtent, les menus de vote se ferment. */
    void pause() {
        enCours.clear();
        fermerMenusVote();
    }

    /** Le lever du soleil qui suit une reprise après /lg pause. */
    void reprise(int jour) {
        PartieLG p = enCours();
        if (p == null) {
            return;
        }
        enCours.clear();
        reperees.clear();
        finDeLaVision(p);
        sonnerCloche();
        titreAux(p, "<gold>☀ La partie reprend", "<gray>jour " + jour);
        m.aux("<gold>☀ Jour " + jour + "</gold> <gray>— la partie reprend. La journée d'avant la pause est oubliée"
                + " (ni vote, ni nuit).");
    }

    /** La phase jouée (celle de la dernière étape rattrapée : un saut de temps se rattrape dans l'ordre). */
    Horloge.Phase phase(PartieLG p) {
        return m.horloge().phase(p.derniereEtape());
    }

    private int jour(PartieLG p) {
        return p.jour(p.derniereEtape());
    }

    private Lieux lieux() {
        return m.reglages().lieux();
    }

    private static String n(PartieLG p, UUID id) {
        return p.nom(id);
    }

    // ════════════════════════════════════════════════════════════
    //  Les étapes du jour
    // ════════════════════════════════════════════════════════════

    /** Une étape du jour de jeu (partie en cours). */
    void moment(Horloge.Echeance e) {
        PartieLG p = enCours();
        if (p == null) {
            return;
        }
        int jour = p.jour(e.t());
        switch (e.moment()) {
            case REVEIL -> reveil(p, jour);
            case RASSEMBLEMENT -> rassemblement(p, jour);
            case VOTE -> ouvrirVote(p, jour);
            case VERDICT -> verdict(p, jour, e.t());
            case COUCHER -> coucher(p);
            case NUIT -> nuit(p, jour, e.t());
            case FIN_GRIFFES -> finGriffes(p);
            case SORCIERE -> heureSorciere(p);
            case RESOLUTION -> {
                enCours.clear();
                finDeLaVision(p);
            }
        }
    }

    /** 0 : le village se réveille ; la nuit passée est résolue (ordre officiel) et annoncée. */
    /** La vision de nuit des loups s'arrête à la résolution (même si le temps a sauté). */
    private void finDeLaVision(PartieLG p) {
        for (Habitant l : p.loups()) {
            Player pl = Bukkit.getPlayer(l.id());
            if (pl != null) {
                Deguisements.retirerVisionDuJeu(pl);
            }
        }
    }

    private void reveil(PartieLG p, int jour) {
        enCours.clear();
        finDeLaVision(p);
        if (jour < 2) {
            return; // le jour de la distribution : pas de nuit à résoudre
        }
        Aube.Resultat r = Aube.resoudre(p, jour - 1);
        p.nouvelleNuit();
        reperees.clear();
        m.ecrire();
        for (Player pl : enLigne(p)) {
            pl.playSound(pl.getLocation(), Sound.BLOCK_BELL_USE, SoundCategory.MASTER, 0.8f, 1f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> pl.playSound(pl.getLocation(), Sound.BLOCK_BELL_USE,
                    SoundCategory.MASTER, 0.8f, 1f), 12L);
            Bukkit.getScheduler().runTaskLater(plugin, () -> pl.playSound(pl.getLocation(), Sound.BLOCK_BELL_USE,
                    SoundCategory.MASTER, 0.8f, 1f), 24L);
        }
        String sous;
        if (r.calme()) {
            sous = "<gray>Personne n'est mort cette nuit.";
        } else if (r.morts().size() == 1) {
            sous = "<red>" + n(p, r.morts().getFirst().id()) + " est mort cette nuit.";
        } else {
            sous = "<red>" + TextUtil.count(r.morts().size(), "mort", "morts") + " cette nuit.";
        }
        titreAux(p, "<gold>☀ Le village se réveille", sous);
        m.aux("<gold>☀ Jour " + jour + "</gold> <gray>— le village se réveille." + (r.calme()
                ? " Personne n'est mort cette nuit." : ""));
        p.raconter("Nuit " + (jour - 1) + " : " + (r.calme() ? "personne n'est mort" : decrireMorts(p, r.morts())) + ".");
        apresMorts(p, r.morts(), "la nuit n° " + (jour - 1));
        if (Victoire.maudit(p, jour, m.reglages().joursMax()) && Victoire.verifier(p) == null) {
            m.aux("<dark_purple>Le village est maudit :</dark_purple> <gray>" + TextUtil.count(m.reglages().joursMax(),
                    "jour", "jours") + " sans vainqueur.");
            m.finir(PartieLG.Vainqueur.MAUDIT);
            return;
        }
        m.verifierFin();
    }

    /** 6 000 : la cloche sonne, rendez-vous à la mairie. */
    private void rassemblement(PartieLG p, int jour) {
        sonnerCloche();
        boolean election = jour == 1 && p.options().maire() && p.maire() == null;
        boolean vote = jour >= 2;
        String quoi = election ? "élection du Maire" : vote ? "débat puis vote" : "on se retrouve";
        titreAux(p, "<gold>🔔 La cloche sonne", "<yellow>Rendez-vous à la mairie <gray>(" + quoi + ")");
        for (Player pl : enLigne(p)) {
            if (Deguisements.vivantEnJeu(p, pl.getUniqueId()) && m.mairie() != null) {
                plugin.msg().send(pl, "<gold>🔔 La cloche de la mairie sonne</gold> <gray>: la mairie est "
                        + LoupGarouModule.ouEst(pl, m.mairie()) + ". " + (election ? "On y élit le Maire."
                        : vote ? "On y débat, puis on vote (seuls ceux qui sont à la mairie votent)."
                        : "Pas de vote aujourd'hui : faites connaissance."));
            }
        }
    }

    /** 9 600 : le vote s'ouvre (jour 1 : élection du Maire ; ensuite : vote du village). */
    private void ouvrirVote(PartieLG p, int jour) {
        Scrutin.Type t;
        if (jour == 1) {
            if (!p.options().maire() || p.maire() != null) {
                return;
            }
            t = Scrutin.Type.MAIRE;
        } else {
            t = Scrutin.Type.VILLAGE;
        }
        p.scrutin(new Scrutin(t, List.of(), 0, false));
        m.ecrire();
        String texte = t == Scrutin.Type.MAIRE ? "Élisez le Maire" : "Votez : qui est un loup ?";
        titreAux(p, "<gold>🗳 " + texte, "<gray>à la mairie, <white>/lg vote</white> ou clic droit sur la cloche");
        m.aux("<gold>🗳 Le vote est ouvert</gold> <gray>(" + t.nom() + ", 1 minute) : à la mairie, "
                + "<click:run_command:'/lg vote'><white><u>/lg vote</u></white></click> ou clic droit sur une cloche.");
        sonnerCloche();
        for (Player pl : enLigne(p)) {
            if (aLaMairie(pl) && Deguisements.vivantEnJeu(p, pl.getUniqueId())) {
                ouvrirVote(pl);
            }
        }
    }

    /** 10 800 : verdict (ou fin d'un second tour). */
    private void verdict(PartieLG p, int jour, long t) {
        Scrutin s = p.scrutin();
        if (s == null) {
            return;
        }
        fermerScrutin(p, jour, t);
    }

    /** Clôt le vote ouvert : compte des présents, annonce, conséquences. */
    void fermerScrutin(PartieLG p, int jour, long t) {
        Scrutin s = p.scrutin();
        if (s == null) {
            return;
        }
        p.scrutin(null);
        fermerMenusVote();
        List<UUID> presents = presents(p);
        // seuls comptent (et sont montrés) les votes des présents qui ont le droit de voter
        List<String> lignes = new ArrayList<>();
        s.votes().forEach((qui, pour) -> {
            boolean compte = s.type() == Scrutin.Type.MAIRE ? presents.contains(qui) && p.vivant(qui)
                    : Vote.peutVoter(p, qui, presents);
            if (compte) {
                lignes.add(n(p, qui) + " → " + (Vote.BLANC.equals(pour) ? "blanc" : n(p, pour)));
            }
        });
        if (!lignes.isEmpty()) {
            m.aux("<gold>🗳 Les votes</gold> <gray>: <white>" + String.join("</white>, <white>", lignes) + "</white>.");
        }
        if (s.type() == Scrutin.Type.MAIRE) {
            UUID maire = Vote.elireMaire(p, s.votes(), presents, hasard);
            m.ecrire();
            if (maire != null) {
                titreAux(p, "<gold>👑 " + n(p, maire), "<yellow>est élu Maire");
                m.aux("<gold>👑 " + n(p, maire) + " est élu Maire</gold> <gray>: sa voix compte double et il tranche"
                        + " les égalités.");
                p.raconter("Jour " + jour + " : " + n(p, maire) + " est élu Maire.");
            }
            return;
        }
        if (s.type() == Scrutin.Type.VILLAGE) {
            p.votantsAutorises(null); // le choix du Bouc ne valait que pour ce vote
        }
        Vote.Resultat r = Vote.compter(p, s.votes(), presents, s.candidats().isEmpty() ? null : s.candidats());
        switch (r.issue()) {
            case PERSONNE -> {
                m.ecrire();
                titreAux(p, "<gray>Personne n'est éliminé", r.blancs() > 0 ? "<gray>le blanc l'emporte" : "<gray>aucun vote");
                m.aux("<gray>Le village n'élimine personne aujourd'hui" + (r.blancs() > 0 ? " (le blanc l'emporte)." : "."));
                p.raconter("Jour " + jour + " : personne n'est éliminé.");
            }
            case ELIMINE -> eliminer(p, r.elimine(), jour);
            case EGALITE -> egalite(p, jour, t, r.exaequo(), s.type() == Scrutin.Type.SECOND_TOUR, s.maireAPasse());
        }
    }

    private void eliminer(PartieLG p, UUID condamne, int jour) {
        Vote.Elimination el = Vote.eliminer(p, condamne, jour);
        m.ecrire();
        if (el.gracie()) {
            titreAux(p, "<yellow>" + n(p, condamne), "<gray>est l'Idiot du Village : gracié !");
            m.aux("<yellow>🃏 " + n(p, condamne) + " est l'Idiot du Village</yellow> <gray>: le village le gracie, mais"
                    + " il ne votera plus.");
            p.raconter("Jour " + jour + " : " + n(p, condamne) + " (Idiot du Village) est gracié.");
            ouvrirDecisions(p);
            m.verifierFin();
            return;
        }
        Habitant h = p.habitant(condamne);
        titreAux(p, "<red>" + n(p, condamne), "<gray>est éliminé par le village");
        m.aux("<red>⚖ " + n(p, condamne) + " est éliminé par le village.</red> <gray>C'était <white>"
                + (h == null || h.role() == null ? "?" : h.role().article()) + "</white>.");
        p.raconter("Jour " + jour + " : " + decrireMorts(p, el.morts()) + ".");
        apresMorts(p, el.morts(), "le jour " + jour);
        m.verifierFin();
    }

    private void egalite(PartieLG p, int jour, long t, List<UUID> exaequo, boolean secondTourFait, boolean maireAPasse) {
        List<String> noms = new ArrayList<>();
        for (UUID u : exaequo) {
            noms.add(n(p, u));
        }
        m.aux("<gold>⚖ Égalité</gold> <gray>entre <white>" + String.join("</white> et <white>", noms) + "</white>.");
        switch (Vote.apresEgalite(p, secondTourFait, maireAPasse)) {
            case BOUC -> {
                List<Mort> morts = Vote.sacrifierBouc(p, jour);
                m.ecrire();
                m.aux("<red>🐐 Le Bouc Émissaire paie pour l'égalité.");
                p.raconter("Jour " + jour + " : égalité, " + decrireMorts(p, morts) + ".");
                apresMorts(p, morts, "le jour " + jour);
                m.verifierFin();
            }
            case MAIRE -> {
                Attente a = p.ajouterAttente(Attente.Type.TRANCHE, p.maire(), exaequo);
                echeances.put(a.numero(), System.currentTimeMillis() + DELAI_TRANCHE);
                m.ecrire();
                m.aux("<gold>👑 Le Maire " + n(p, p.maire()) + " tranche</gold> <gray>(20 secondes).");
                ouvrirDecisions(p);
            }
            case SECOND_TOUR -> {
                p.scrutin(new Scrutin(Scrutin.Type.SECOND_TOUR, exaequo, t + SECOND_TOUR_TICKS, maireAPasse));
                m.ecrire();
                titreAux(p, "<gold>🗳 Second tour", "<gray>entre " + String.join(" et ", noms) + " (30 s)");
                m.aux("<gold>🗳 Second tour</gold> <gray>entre <white>" + String.join("</white> et <white>", noms)
                        + "</white>, 30 secondes, à la mairie : <click:run_command:'/lg vote'><white><u>/lg vote</u></white></click>.");
                for (Player pl : enLigne(p)) {
                    if (aLaMairie(pl) && Deguisements.vivantEnJeu(p, pl.getUniqueId())) {
                        ouvrirVote(pl);
                    }
                }
            }
            case PERSONNE -> {
                m.ecrire();
                m.aux("<gray>L'égalité reste : personne n'est éliminé aujourd'hui.");
                p.raconter("Jour " + jour + " : égalité, personne n'est éliminé.");
            }
        }
    }

    /** 12 000 : rentrer chez soi. Un second tour encore ouvert se clôt. */
    private void coucher(PartieLG p) {
        if (p.scrutin() != null) {
            fermerScrutin(p, jour(p), p.derniereEtape());
        }
        for (Player pl : enLigne(p)) {
            if (Deguisements.vivantEnJeu(p, pl.getUniqueId())) {
                plugin.msg().title(pl, "<gold>🌅 Le soleil se couche", "<yellow>Rentre chez toi avant la nuit", 10, 60, 20);
                pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.MASTER, 0.6f, 0.7f);
                Maison ma = m.maisons().get(pl.getUniqueId());
                if (ma != null && !chezSoi(pl)) {
                    plugin.msg().send(pl, "<gold>🌅 Le soleil se couche :</gold> <gray>rentre dormir chez toi, ta maison"
                            + " est " + LoupGarouModule.ouEst(pl, ma.centre()) + ".");
                }
            }
        }
    }

    /** 13 000 : le village s'endort, la chasse commence. */
    private void nuit(PartieLG p, int jour, long t) {
        p.nouvelleNuit();
        reperees.clear();
        enCours.clear();
        // Cupidon n'a pas choisi : les amoureux sont tirés au sort
        if (jour == 1 && p.amoureux1() == null) {
            for (Habitant c : p.avecRole(Role.CUPIDON)) {
                if (p.aSonPouvoir(c.id())) {
                    List<Habitant> v = new ArrayList<>(p.vivants());
                    if (v.size() >= 2) {
                        java.util.Collections.shuffle(v, hasard);
                        lier(p, c.id(), v.get(0).id(), v.get(1).id(), true);
                    }
                }
            }
        }
        m.ecrire();
        boolean griffes = jour > 1 || p.options().premiereNuit();
        for (Player pl : enLigne(p)) {
            UUID id = pl.getUniqueId();
            if (!Deguisements.vivantEnJeu(p, id)) {
                continue;
            }
            Habitant h = p.habitant(id);
            pl.playSound(pl.getLocation(), Sound.ENTITY_WOLF_ANGRY_AMBIENT, SoundCategory.MASTER, 0.7f, 0.6f);
            if (h.estLoup()) {
                plugin.msg().title(pl, "<dark_red>🌙 La nuit tombe", griffes ? "<red>Chasse : frappe ta proie avec tes griffes"
                        : "<gray>Pas de victime cette première nuit", 10, 70, 20);
                visionDeNuit(pl, t);
                if (griffes) {
                    plugin.msg().send(pl, "<dark_red>🐺 La chasse est ouverte</dark_red> <gray>jusqu'à la fin de la nuit"
                            + " (<white>20 000</white>) : va jusqu'à ta proie et frappe-la avec tes <white>Griffes du"
                            + " loup</white>. Si elle n'est pas là, frappe l'entrée de sa maison. Une seule victime par nuit.");
                }
            } else {
                plugin.msg().title(pl, "<blue>🌙 Le village s'endort", chezSoi(pl) ? "<gray>Dors bien…"
                        : "<yellow>Rentre chez toi !", 10, 70, 20);
            }
        }
    }

    private void finGriffes(PartieLG p) {
        for (Habitant l : p.loups()) {
            Player pl = Bukkit.getPlayer(l.id());
            if (pl != null && l.vivant() && !l.parti()) {
                plugin.msg().send(pl, "<dark_red>🐺 La chasse est finie pour cette nuit.");
            }
        }
    }

    /** 21 500 : la Sorcière apprend qui a été griffé. */
    private void heureSorciere(PartieLG p) {
        UUID victime = p.nuit().victimeMeute();
        for (Habitant s : p.avecRole(Role.SORCIERE)) {
            Player pl = Bukkit.getPlayer(s.id());
            if (pl == null || !p.aSonPouvoir(s.id()) || p.nuit().fait("potion")) {
                continue;
            }
            if (!s.potionVie()) {
                continue;
            }
            if (victime == null) {
                plugin.msg().send(pl, "<dark_purple>⚗ Heure de la Sorcière</dark_purple> <gray>: les loups n'ont griffé"
                        + " personne cette nuit.");
            } else {
                plugin.msg().send(pl, "<dark_purple>⚗ Heure de la Sorcière</dark_purple> <gray>: les loups ont griffé"
                        + " <white>" + (victime.equals(s.id()) ? "toi" : n(p, victime)) + "</white>. Pour "
                        + (victime.equals(s.id()) ? "te" : "le") + " sauver, utilise ta <red>potion de vie</red> chez toi"
                        + " (clic droit) avant la fin de la nuit.");
                pl.playSound(pl.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, SoundCategory.MASTER, 0.6f, 1f);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les morts
    // ════════════════════════════════════════════════════════════

    private String decrireMorts(PartieLG p, List<Mort> morts) {
        List<String> l = new ArrayList<>();
        for (Mort mo : morts) {
            Habitant h = p.habitant(mo.id());
            l.add(n(p, mo.id()) + " (" + (h == null || h.role() == null ? "?" : h.role().nom()) + ", "
                    + mo.cause().texte() + ")");
        }
        return l.isEmpty() ? "personne n'est mort" : String.join(", ", l);
    }

    /**
     * Après des morts du jeu : annonce et carte retournée, tombe devant l'entrée, mort caché aux vivants, objets
     * retirés, éclair sans dégât sur sa maison, puis les décisions qui en découlent.
     */
    void apresMorts(PartieLG p, List<Mort> morts, String quand) {
        for (Mort mo : morts) {
            Habitant h = p.habitant(mo.id());
            if (h == null) {
                continue;
            }
            String role = h.role() == null ? "?" : h.role().article();
            if (mo.cause() != Cause.VOTE) {
                m.aux("<dark_gray>☠</dark_gray> <white>" + h.nom() + "</white> <gray>est mort (" + mo.cause().texte()
                        + "). C'était <white>" + role + "</white>.");
            }
            Maison ma = m.maisons().get(h.id());
            if (ma != null && ma.entree() != null && mo.cause() != Cause.ABANDON) {
                String epitaphe = "<gray>Ici repose</gray>\n<white><bold>" + h.nom() + "</bold></white>\n<gray>"
                        + (h.role() == null ? "" : h.role().nom()) + "</gray>\n<dark_gray>" + mo.cause().texte() + ", "
                        + quand + "</dark_gray>";
                int nb = m.tombes().dresser(p.id(), ma.entree(), epitaphe);
                if (nb > 0) {
                    p.noter("tombe", Map.of("joueur", h.id().toString(), "monde", ma.entree().monde(),
                            "x", String.valueOf(ma.entree().x()), "y", String.valueOf(ma.entree().y()),
                            "z", String.valueOf(ma.entree().z())));
                }
                World w = Bukkit.getWorld(ma.centre().monde());
                if (w != null) {
                    w.strikeLightningEffect(new Location(w, ma.centre().x(), ma.centre().y(), ma.centre().z()));
                }
            }
            Player pl = Bukkit.getPlayer(h.id());
            if (pl != null) {
                enCours.remove(h.id());
                plugin.msg().title(pl, "<dark_gray>☠ Tu es mort", "<gray>" + mo.cause().texte(), 10, 80, 30);
                pl.playSound(pl.getLocation(), Sound.ENTITY_WITHER_SPAWN, SoundCategory.MASTER, 0.35f, 1.4f);
                plugin.msg().send(pl, "<dark_gray>☠ Tu es mort dans le jeu</dark_gray> <gray>(" + mo.cause().texte() + "),"
                        + " mais pas dans Minecraft : tu gardes tout. Tu continues ta survie, invisible et muet pour les"
                        + " vivants de la partie ; tu vois et entends les autres morts. <click:run_command:'/lg quitter'>"
                        + "<white><u>/lg quitter</u></white></click> te rend ta survie normale.");
                Deguisements.retirerVisionDuJeu(pl);
                m.ajusterObjets(pl);
                if (plugin.survie() != null && plugin.isModuleActive("survie")) {
                    plugin.survie().rafraichirCouleur(pl);
                }
            }
        }
        m.deguisements().visibilite(p);
        m.ecrire();
        ouvrirDecisions(p);
    }

    // ════════════════════════════════════════════════════════════
    //  Décisions (Chasseur, successeur du Maire, Bouc, Maire qui tranche)
    // ════════════════════════════════════════════════════════════

    /** Ouvre le menu de chaque décision en attente à son joueur (s'il est en ligne) et fixe les délais. */
    void ouvrirDecisions(PartieLG p) {
        for (Attente a : p.attentes()) {
            Player pl = Bukkit.getPlayer(a.qui());
            if (!echeances.containsKey(a.numero())) {
                long d = a.type() == Attente.Type.TRANCHE ? DELAI_TRANCHE : pl == null ? DELAI_HORS_LIGNE : DELAI_DECISION;
                echeances.put(a.numero(), System.currentTimeMillis() + d);
                annoncerDecision(p, a, pl);
            }
            if (pl != null && !(pl.getOpenInventory().getTopInventory().getHolder() instanceof MenuLG)) {
                ouvrirDecision(pl, a);
            }
        }
    }

    private void annoncerDecision(PartieLG p, Attente a, @Nullable Player pl) {
        switch (a.type()) {
            case CHASSEUR -> {
                m.aux("<gold>🏹 " + n(p, a.qui()) + " était le Chasseur</gold> <gray>: il a un dernier tir…");
                if (pl != null) {
                    plugin.msg().title(pl, "<gold>🏹 Ton dernier tir", "<gray>vise avec ton arc (clic droit) ou choisis", 5, 80, 10);
                }
            }
            case SUCCESSEUR -> m.aux("<gold>👑 " + n(p, a.qui()) + " désigne son successeur</gold> <gray>(30 secondes).");
            case BOUC -> m.aux("<gold>🐐 " + n(p, a.qui()) + " choisit qui votera demain</gold> <gray>(30 secondes).");
            case TRANCHE -> {
            }
        }
    }

    /** Le menu d'une décision. */
    void ouvrirDecision(Player pl, Attente a) {
        PartieLG p = enCours();
        if (p == null || p.attente(a.numero()) == null) {
            return;
        }
        String titre = switch (a.type()) {
            case CHASSEUR -> "<gold>🏹 Ton dernier tir";
            case SUCCESSEUR -> "<gold>👑 Ton successeur";
            case BOUC -> "<gold>🐐 Qui votera demain ?";
            case TRANCHE -> "<gold>👑 Tranche l'égalité";
        };
        new MenuLG(6, titre, menu -> dessinerDecision(menu, a.numero())).ouvrir(pl);
    }

    private void dessinerDecision(MenuLG menu, int numero) {
        PartieLG p = enCours();
        Attente a = p == null ? null : p.attente(numero);
        if (a == null) {
            return;
        }
        int slot = 10;
        Set<UUID> coche = coches.computeIfAbsent(numero, k -> new LinkedHashSet<>());
        for (UUID c : a.choix()) {
            if (!p.vivant(c) || slot > 43) {
                continue;
            }
            boolean pris = coche.contains(c);
            String nom = (a.type() == Attente.Type.BOUC ? (pris ? "<green>✔ " : "<gray>○ ") : "<white>") + n(p, c);
            menu.poser(slot, tete(c, nom, a.type() == Attente.Type.BOUC ? "<gray>Clic pour cocher" : "<gray>Clic pour choisir"),
                    (pl, droit) -> {
                        if (a.type() == Attente.Type.BOUC) {
                            if (!coche.add(c)) {
                                coche.remove(c);
                            }
                            menu.dessiner();
                        } else {
                            pl.closeInventory();
                            decider(pl, numero, c);
                        }
                    });
            slot++;
            if (slot % 9 == 8) {
                slot += 2;
            }
        }
        if (a.type() == Attente.Type.BOUC) {
            menu.poser(49, MenuLG.bouton(Material.LIME_CONCRETE, "<green><bold>Valider", "<gray>"
                    + TextUtil.count(coche.size(), "joueur coché", "joueurs cochés")), (pl, d) -> {
                pl.closeInventory();
                PartieLG pp = enCours();
                Attente aa = pp == null ? null : pp.attente(numero);
                if (aa != null) {
                    Morts.deciderBouc(pp, aa, coche);
                    coches.remove(numero);
                    echeances.remove(numero);
                    m.aux("<gold>🐐 Le Bouc Émissaire a choisi</gold> <gray>: " + (coche.isEmpty()
                            ? "tout le monde votera demain." : "seuls <white>" + noms(pp, coche) + "</white> voteront demain."));
                    apresDecision(pp);
                }
            });
        } else if (a.type() == Attente.Type.CHASSEUR) {
            menu.poser(49, MenuLG.bouton(Material.BARRIER, "<gray>Ne pas tirer"), (pl, d) -> {
                pl.closeInventory();
                decider(pl, numero, null);
            });
        }
    }

    private static String noms(PartieLG p, Set<UUID> ids) {
        List<String> l = new ArrayList<>();
        for (UUID u : ids) {
            l.add(p.nom(u));
        }
        return String.join(", ", l);
    }

    /** Réponse à une décision (menu, ou tir de l'arc). */
    void decider(Player pl, int numero, @Nullable UUID choix) {
        PartieLG p = enCours();
        Attente a = p == null ? null : p.attente(numero);
        if (a == null || !a.qui().equals(pl.getUniqueId())) {
            return;
        }
        echeances.remove(numero);
        int jour = jour(p);
        List<Mort> morts = Morts.decider(p, a, choix, hasard, jour);
        switch (a.type()) {
            case CHASSEUR -> {
                if (choix != null && !morts.isEmpty()) {
                    m.aux("<gold>🏹 Le Chasseur " + n(p, a.qui()) + " tire sur " + n(p, choix) + " !");
                    for (Player o : enLigne(p)) {
                        o.playSound(o.getLocation(), Sound.ENTITY_ARROW_SHOOT, SoundCategory.MASTER, 1f, 0.8f);
                    }
                } else {
                    m.aux("<gray>🏹 Le Chasseur " + n(p, a.qui()) + " ne tire pas.");
                }
                p.raconter("Jour " + jour + " : le Chasseur " + n(p, a.qui()) + (morts.isEmpty() ? " ne tire pas."
                        : " tire : " + decrireMorts(p, morts) + "."));
            }
            case SUCCESSEUR -> annoncerMaire(p);
            case TRANCHE -> {
                if (!morts.isEmpty()) {
                    m.aux("<gold>👑 Le Maire tranche :</gold> <red>" + n(p, choix) + " est éliminé.");
                    p.raconter("Jour " + jour + " : le Maire tranche, " + decrireMorts(p, morts) + ".");
                }
            }
            case BOUC -> {
            }
        }
        m.ecrire();
        if (!morts.isEmpty()) {
            apresMorts(p, morts, a.type() == Attente.Type.CHASSEUR && phase(p).nuit() ? "la nuit n° " + jour : "le jour " + jour);
        }
        apresDecision(p);
    }

    private void annoncerMaire(PartieLG p) {
        if (p.maire() != null) {
            m.aux("<gold>👑 " + n(p, p.maire()) + " est le nouveau Maire.");
            p.raconter("Jour " + jour(p) + " : " + n(p, p.maire()) + " devient Maire.");
        }
    }

    private void apresDecision(PartieLG p) {
        m.ecrire();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            m.ajusterObjets(pl);
        }
        m.verifierFin();
    }

    /** Les décisions dont le délai est passé : réponse par défaut (§ 5.2, § 5.5, § 5.6). */
    private void expirer(PartieLG p) {
        long now = System.currentTimeMillis();
        for (Attente a : new ArrayList<>(p.attentes())) {
            Long fin = echeances.get(a.numero());
            if (fin == null) {
                ouvrirDecisions(p);
                continue;
            }
            if (now < fin) {
                continue;
            }
            echeances.remove(a.numero());
            coches.remove(a.numero());
            Player pl = Bukkit.getPlayer(a.qui());
            if (pl != null && pl.getOpenInventory().getTopInventory().getHolder() instanceof MenuLG) {
                pl.closeInventory();
            }
            Morts.expirer(p, a, hasard);
            switch (a.type()) {
                case CHASSEUR -> m.aux("<gray>🏹 Le Chasseur " + n(p, a.qui()) + " n'a pas tiré.");
                case SUCCESSEUR -> {
                    m.aux("<gray>Pas de réponse : le successeur est tiré au sort.");
                    annoncerMaire(p);
                }
                case BOUC -> m.aux("<gray>Le Bouc Émissaire n'a pas choisi : tout le monde votera demain.");
                case TRANCHE -> {
                    m.aux("<gray>Le Maire n'a pas tranché.");
                    egalite(p, jour(p), p.horloge(), a.choix(), false, true);
                }
            }
            apresDecision(p);
            if (enCours() == null) {
                return;
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le vote à la mairie
    // ════════════════════════════════════════════════════════════

    boolean aLaMairie(Player pl) {
        Point mairie = m.mairie();
        return mairie != null && lieux().dansMairie(mairie, LoupGarouModule.point(pl.getLocation()));
    }

    /** Les vivants de la partie présents à la mairie maintenant. */
    List<UUID> presents(PartieLG p) {
        List<UUID> out = new ArrayList<>();
        for (Habitant h : p.vivants()) {
            Player pl = Bukkit.getPlayer(h.id());
            if (pl != null && !h.parti() && aLaMairie(pl)) {
                out.add(h.id());
            }
        }
        return out;
    }

    /** /lg vote (ou clic droit sur une cloche à la mairie). */
    void ouvrirVote(Player pl) {
        PartieLG p = enCours();
        if (p == null || !p.participe(pl.getUniqueId())) {
            plugin.msg().send(pl, "<gray>Tu ne joues pas au Loup-Garou en ce moment.");
            return;
        }
        Scrutin s = p.scrutin();
        if (s == null) {
            plugin.msg().send(pl, "<gray>Aucun vote ouvert pour l'instant. La cloche sonne à <white>6 000</white>, le vote"
                    + " s'ouvre à <white>9 600</white> (" + TextesLG.dans(m.horloge().avantProchain(p.horloge(),
                    Horloge.Moment.VOTE)) + ").");
            return;
        }
        if (!Deguisements.vivantEnJeu(p, pl.getUniqueId())) {
            plugin.msg().send(pl, "<gray>Les morts ne votent pas.");
            return;
        }
        if (!aLaMairie(pl)) {
            plugin.msg().send(pl, "<red>On vote à la mairie, et nulle part ailleurs</red> <gray>: elle est "
                    + LoupGarouModule.ouEst(pl, m.mairie()) + ".");
            return;
        }
        new MenuLG(6, "<gold>🗳 " + s.type().nom(), this::dessinerVote).ouvrir(pl);
    }

    private void dessinerVote(MenuLG menu) {
        PartieLG p = enCours();
        Scrutin s = p == null ? null : p.scrutin();
        if (s == null) {
            return;
        }
        int slot = 10;
        for (Habitant h : p.vivants()) {
            if (h.parti() || (!s.candidats().isEmpty() && !s.candidats().contains(h.id())) || slot > 43) {
                continue;
            }
            long voix = s.votes().values().stream().filter(h.id()::equals).count();
            UUID cible = h.id();
            menu.poser(slot, tete(cible, "<white>" + h.nom() + (cible.equals(p.maire()) ? " <gold>👑" : ""),
                    "<gray>" + TextUtil.count(voix, "voix", "voix") + " pour l'instant", "<yellow>Clic pour voter"), (pl, d) -> voter(pl, cible));
            slot++;
            if (slot % 9 == 8) {
                slot += 2;
            }
        }
        if (s.type() != Scrutin.Type.MAIRE) {
            menu.poser(49, MenuLG.bouton(Material.WHITE_BANNER, "<white>Voter blanc", "<gray>Si le blanc arrive en tête,"
                    + " personne n'est éliminé."), (pl, d) -> voter(pl, Vote.BLANC));
        }
    }

    private void voter(Player pl, UUID cible) {
        PartieLG p = enCours();
        Scrutin s = p == null ? null : p.scrutin();
        if (s == null) {
            pl.closeInventory();
            return;
        }
        if (!aLaMairie(pl)) {
            pl.closeInventory();
            plugin.msg().send(pl, "<red>Tu n'es plus à la mairie : ton vote n'est pas pris.");
            return;
        }
        String refus = s.voter(p, pl.getUniqueId(), cible);
        if (refus != null) {
            plugin.msg().send(pl, "<red>" + refus);
            return;
        }
        m.ecrire();
        plugin.msg().send(pl, "<green>✔ Ton vote : <white>" + (Vote.BLANC.equals(cible) ? "blanc" : n(p, cible))
                + "</white>.</green> <gray>Tu peux changer d'avis jusqu'à la fin du vote.");
        pl.playSound(pl.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.6f, 1.2f);
        pl.closeInventory();
        rafraichirVotes();
    }

    private void rafraichirVotes() {
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.getOpenInventory().getTopInventory().getHolder() instanceof MenuLG menu
                    && pl.getOpenInventory().title() != null && Msg.plain(pl.getOpenInventory().title()).startsWith("🗳")) {
                menu.dessiner();
            }
        }
    }

    private void fermerMenusVote() {
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.getOpenInventory().getTopInventory().getHolder() instanceof MenuLG
                    && Msg.plain(pl.getOpenInventory().title()).startsWith("🗳")) {
                pl.closeInventory();
            }
        }
    }

    /** La cloche de la mairie : un son pour tous les participants (plus fort à la mairie) ; une vraie cloche proche sonne. */
    private void sonnerCloche() {
        PartieLG p = m.partie();
        Point mairie = m.mairie();
        if (p == null || mairie == null) {
            return;
        }
        World w = Bukkit.getWorld(mairie.monde());
        Location centre = w == null ? null : new Location(w, mairie.x(), mairie.y(), mairie.z());
        for (Player pl : enLigne(p)) {
            boolean proche = centre != null && pl.getWorld().equals(w) && pl.getLocation().distance(centre) < 60;
            pl.playSound(proche ? centre : pl.getLocation(), Sound.BLOCK_BELL_USE, SoundCategory.MASTER, proche ? 3f : 0.5f, 1f);
        }
        if (centre != null && w.isChunkLoaded(centre.getBlockX() >> 4, centre.getBlockZ() >> 4)) {
            Block cloche = chercherCloche(centre);
            if (cloche != null && cloche.getState() instanceof Bell b) {
                b.ring();
            }
        }
    }

    private static @Nullable Block chercherCloche(Location c) {
        World w = c.getWorld();
        for (int dy = -6; dy <= 8; dy++) {
            for (int dx = -12; dx <= 12; dx++) {
                for (int dz = -12; dz <= 12; dz++) {
                    int x = c.getBlockX() + dx;
                    int z = c.getBlockZ() + dz;
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) {
                        continue;
                    }
                    Block b = w.getBlockAt(x, c.getBlockY() + dy, z);
                    if (b.getType() == Material.BELL) {
                        return b;
                    }
                }
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCloche(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.BELL) {
            return;
        }
        PartieLG p = enCours();
        Player pl = event.getPlayer();
        if (p == null || p.scrutin() == null || !Deguisements.vivantEnJeu(p, pl.getUniqueId()) || !aLaMairie(pl)) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> ouvrirVote(pl));
    }

    // ════════════════════════════════════════════════════════════
    //  Actions avec les objets du jeu
    // ════════════════════════════════════════════════════════════

    /** L'objet du jeu de cet objet, s'il est de la partie en cours. */
    private @Nullable ObjetJeu objet(PartieLG p, @Nullable ItemStack i) {
        return p.id().equals(m.objets().partie(i)) ? m.objets().objet(i) : null;
    }

    /** Le joueur peut-il agir avec son pouvoir maintenant ? (vivant, à la Surface du monde de la partie) */
    private boolean peutAgir(PartieLG p, Player pl) {
        return Deguisements.vivantEnJeu(p, pl.getUniqueId()) && p.aSonPouvoir(pl.getUniqueId()) && m.surface(pl);
    }

    private void refus(Player pl, String texte) {
        plugin.msg().actionBar(pl, "<gray>" + texte);
    }

    /** Coup porté avec un objet du jeu sur un joueur (Griffes du loup). */
    void coup(Player att, Player cible) {
        PartieLG p = enCours();
        if (p == null) {
            return;
        }
        if (objet(p, att.getInventory().getItemInMainHand()) != ObjetJeu.GRIFFES) {
            return;
        }
        griffer(p, att, cible.getUniqueId(), cible.getLocation());
    }

    private void griffer(PartieLG p, Player loup, UUID proie, Location ou) {
        Habitant h = p.habitant(loup.getUniqueId());
        if (h == null || !h.estLoup() || !peutAgir(p, loup)) {
            return;
        }
        if (phase(p) != Horloge.Phase.NUIT) {
            refus(loup, phase(p).nuit() ? "La chasse est finie pour cette nuit." : "Les griffes ne servent que la nuit.");
            return;
        }
        if (jour(p) == 1 && !p.options().premiereNuit()) {
            refus(loup, "Pas de victime la première nuit.");
            return;
        }
        Habitant v = p.habitant(proie);
        if (v == null || !v.vivant() || v.parti()) {
            return;
        }
        if (v.estLoup()) {
            refus(loup, "Un loup ne griffe pas un loup.");
            return;
        }
        if (p.nuit().proie() != null) {
            refus(loup, "La meute a déjà griffé cette nuit (" + n(p, p.nuit().proie()) + ").");
            return;
        }
        p.nuit().griffer(proie, loup.getUniqueId());
        if (v.role() == Role.PETITE_FILLE && reperees.contains(proie)) {
            p.nuit().prendrePetiteFille(proie);
        }
        m.ecrire();
        ou.getWorld().playSound(ou, Sound.ENTITY_WOLF_GROWL, SoundCategory.HOSTILE, 0.75f, 0.6f); // ≈ 12 blocs
        plugin.msg().title(loup, "", "<dark_red>🐺 " + n(p, proie) + " est griffé", 0, 40, 10);
        for (Habitant l : p.loups()) {
            Player o = Bukkit.getPlayer(l.id());
            if (o != null && l.vivant() && !l.parti()) {
                plugin.msg().send(o, "<dark_red>🐺 " + loup.getName() + " a griffé <white>" + n(p, proie)
                        + "</white>.</dark_red> <gray>Rentrez vite…");
            }
        }
        plugin.getLogger().fine("[loupgarou] griffe de la nuit enregistrée");
    }

    /** Clic droit sur un joueur avec un objet du jeu (Cupidon, potion de mort, arc du Chasseur). */
    void utiliserSur(Player pl, Player cible, ItemStack item) {
        PartieLG p = enCours();
        if (p == null) {
            return;
        }
        ObjetJeu o = objet(p, item);
        if (o == null) {
            return;
        }
        switch (o) {
            case COEUR -> cupidon(p, pl, cible.getUniqueId());
            case POTION_MORT -> empoisonner(p, pl, cible.getUniqueId());
            case ARC -> tirer(p, pl, cible.getUniqueId());
            default -> {
            }
        }
    }

    /** Clic (air ou bloc) avec un objet du jeu en main. */
    void utiliser(PlayerInteractEvent event, ItemStack item) {
        PartieLG p = enCours();
        if (p == null) {
            return;
        }
        ObjetJeu o = objet(p, item);
        if (o == null) {
            return;
        }
        Player pl = event.getPlayer();
        boolean droit = event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK;
        boolean gauche = event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK;
        switch (o) {
            case GRIFFES -> {
                if (gauche && event.getClickedBlock() != null && phase(p) == Horloge.Phase.NUIT
                        && p.habitant(pl.getUniqueId()) != null && p.habitant(pl.getUniqueId()).estLoup()) {
                    // frapper l'entrée d'une maison dont l'habitant n'est pas là (hors ligne, ou ailleurs)
                    UUID proprio = maisonOu(p, event.getClickedBlock().getLocation(), true);
                    if (proprio != null) {
                        Player present = Bukkit.getPlayer(proprio);
                        if (present == null || !m.surface(present)) {
                            griffer(p, pl, proprio, event.getClickedBlock().getLocation());
                        } else {
                            refus(pl, n(p, proprio) + " n'est pas absent : trouve-le et frappe-le.");
                        }
                    }
                }
            }
            case POTION_VIE -> {
                if (droit) {
                    event.setCancelled(true);
                    soigner(p, pl);
                }
            }
            case POTION_MORT -> {
                if (droit) {
                    event.setCancelled(true);
                    UUID c = vise(pl, POTION_PORTEE);
                    if (c != null) {
                        empoisonner(p, pl, c);
                    } else {
                        refus(pl, "Vise un joueur à " + (int) POTION_PORTEE + " blocs au plus.");
                    }
                }
            }
            case ARC -> {
                if (droit) {
                    event.setCancelled(true);
                    UUID c = vise(pl, ARC_PORTEE);
                    if (c != null) {
                        tirer(p, pl, c);
                    } else if (attente(p, pl.getUniqueId(), Attente.Type.CHASSEUR) != null) {
                        ouvrirDecision(pl, attente(p, pl.getUniqueId(), Attente.Type.CHASSEUR));
                    }
                }
            }
            case COEUR -> {
                if (droit && pl.isSneaking() && event.getClickedBlock() == null) {
                    cupidon(p, pl, pl.getUniqueId());
                }
            }
            default -> {
            }
        }
    }

    /** Le joueur (vivant de la partie) visé à moins de {@code portee} blocs, sans traverser les murs. */
    private @Nullable UUID vise(Player pl, double portee) {
        PartieLG p = enCours();
        if (p == null) {
            return null;
        }
        Location eye = pl.getEyeLocation();
        RayTraceResult r = pl.getWorld().rayTrace(eye, eye.getDirection(), portee, FluidCollisionMode.NEVER, true, 0.4,
                e -> e instanceof Player o && !o.equals(pl) && Deguisements.vivantEnJeu(p, o.getUniqueId()) && pl.canSee(o));
        Entity e = r == null ? null : r.getHitEntity();
        return e instanceof Player o ? o.getUniqueId() : null;
    }

    private @Nullable Attente attente(PartieLG p, UUID qui, Attente.Type t) {
        for (Attente a : p.attentes()) {
            if (a.qui().equals(qui) && a.type() == t) {
                return a;
            }
        }
        return null;
    }

    private void tirer(PartieLG p, Player pl, UUID cible) {
        Attente a = attente(p, pl.getUniqueId(), Attente.Type.CHASSEUR);
        if (a == null) {
            refus(pl, "Ton arc ne sert qu'à ta mort : un dernier tir.");
            return;
        }
        decider(pl, a.numero(), cible);
    }

    private void cupidon(PartieLG p, Player pl, UUID touche) {
        Habitant h = p.habitant(pl.getUniqueId());
        if (h == null || h.role() != Role.CUPIDON || !peutAgir(p, pl)) {
            return;
        }
        if (p.amoureux1() != null) {
            refus(pl, "Tes flèches sont déjà parties : les amoureux sont liés.");
            return;
        }
        if (jour(p) != 1 || phase(p).ordinal() >= Horloge.Phase.COUCHER.ordinal()) {
            refus(pl, "Cupidon agit le premier jour, avant le coucher du soleil.");
            return;
        }
        if (!p.vivant(touche)) {
            return;
        }
        if (!touche.equals(pl.getUniqueId())) {
            Player c = Bukkit.getPlayer(touche);
            if (c == null || !c.getWorld().equals(pl.getWorld()) || c.getLocation().distance(pl.getLocation()) > TOUCHER_PORTEE + 1) {
                refus(pl, "Approche-toi pour toucher.");
                return;
            }
        }
        String premier = p.marque("cupidon");
        if (premier == null) {
            p.marque("cupidon", touche.toString());
            m.ecrire();
            plugin.msg().actionBar(pl, "<light_purple>♥ " + n(p, touche) + " est touché.</light_purple> <gray>Touche maintenant le"
                    + " deuxième amoureux.");
            pl.playSound(pl.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.MASTER, 0.6f, 1.4f);
            return;
        }
        UUID a = UUID.fromString(premier);
        if (a.equals(touche)) {
            refus(pl, "Touche quelqu'un d'autre pour le deuxième amoureux.");
            return;
        }
        lier(p, pl.getUniqueId(), a, touche, false);
    }

    private void lier(PartieLG p, UUID cupidon, UUID a, UUID b, boolean hasardeux) {
        p.lierAmoureux(a, b);
        p.marque("cupidon", null);
        p.raconter("Jour 1 : Cupidon lie " + n(p, a) + " et " + n(p, b) + (hasardeux ? " (au hasard)." : "."));
        m.ecrire();
        Player c = Bukkit.getPlayer(cupidon);
        if (c != null) {
            plugin.msg().send(c, "<light_purple>♥ " + n(p, a) + " et " + n(p, b) + " sont amoureux" + (hasardeux
                    ? " (tirés au sort : tu n'avais pas choisi)." : "."));
        }
        for (UUID[] paire : new UUID[][]{{a, b}, {b, a}}) {
            Player pl = Bukkit.getPlayer(paire[0]);
            if (pl != null) {
                plugin.msg().title(pl, "<light_purple>♥ Tu es amoureux", "<white>de " + n(p, paire[1]), 10, 80, 20);
                plugin.msg().send(pl, "<light_purple>♥ Tu es amoureux de <white>" + n(p, paire[1]) + "</white>.</light_purple>"
                        + " <gray>Si l'un meurt, l'autre meurt de chagrin. Si vous êtes de deux camps, gagnez ensemble"
                        + " contre tous les autres.");
                pl.playSound(pl.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.MASTER, 0.5f, 1.6f);
            }
        }
        for (Player pl : Bukkit.getOnlinePlayers()) {
            m.ajusterObjets(pl);
        }
    }

    private void soigner(PartieLG p, Player pl) {
        Habitant h = p.habitant(pl.getUniqueId());
        if (h == null || h.role() != Role.SORCIERE || !peutAgir(p, pl) || !h.potionVie()) {
            return;
        }
        if (phase(p) != Horloge.Phase.SORCIERE) {
            refus(pl, "La potion de vie se prend à l'heure de la Sorcière (fin de la nuit), chez toi.");
            return;
        }
        if (!chezSoi(pl)) {
            refus(pl, "Tes potions se préparent chez toi : rentre d'abord.");
            return;
        }
        if (p.nuit().victimeMeute() == null) {
            refus(pl, "Personne n'a été griffé cette nuit.");
            return;
        }
        if (!p.nuit().faire("potion")) {
            refus(pl, "Une seule potion par nuit.");
            return;
        }
        p.nuit().soigner(true);
        m.ecrire();
        plugin.msg().send(pl, "<red>⚗ Tu verses ta potion de vie :</red> <gray>" + n(p, p.nuit().victimeMeute())
                + " sera sauvé des loups.");
        pl.playSound(pl.getLocation(), Sound.ITEM_BOTTLE_EMPTY, SoundCategory.MASTER, 0.7f, 1f);
    }

    private void empoisonner(PartieLG p, Player pl, UUID cible) {
        Habitant h = p.habitant(pl.getUniqueId());
        if (h == null || h.role() != Role.SORCIERE || !peutAgir(p, pl) || !h.potionMort()) {
            return;
        }
        if (!phase(p).nuit() || phase(p) == Horloge.Phase.AUBE) {
            refus(pl, "La potion de mort se lance la nuit.");
            return;
        }
        if (cible.equals(pl.getUniqueId()) || !p.vivant(cible)) {
            return;
        }
        if (!p.nuit().faire("potion")) {
            refus(pl, "Une seule potion par nuit.");
            return;
        }
        p.nuit().empoisonner(cible);
        m.ecrire();
        plugin.msg().send(pl, "<dark_green>☠ Ta potion de mort atteint " + n(p, cible) + ".</dark_green> <gray>Effet au matin.");
        pl.playSound(pl.getLocation(), Sound.ENTITY_SPLASH_POTION_THROW, SoundCategory.PLAYERS, 0.5f, 0.8f);
    }

    /** La maison (d'un vivant de la partie) qui contient ce point (ou dont l'entrée est à 4 blocs), ou null. */
    private @Nullable UUID maisonOu(PartieLG p, Location l, boolean entreeComprise) {
        Point ici = LoupGarouModule.point(l);
        for (Habitant h : p.vivants()) {
            Maison ma = m.maisons().get(h.id());
            if (ma == null || h.parti()) {
                continue;
            }
            if (lieux().dansMaison(ma, ici) || (entreeComprise && ma.entree() != null
                    && ma.entree().distance2D(ici) <= ENTREE_PORTEE && Math.abs(ma.entree().y() - ici.y()) <= 4)) {
                return h.id();
            }
        }
        return null;
    }

    boolean chezSoi(Player pl) {
        Maison ma = m.maisons().get(pl.getUniqueId());
        return ma != null && lieux().dansMaison(ma, LoupGarouModule.point(pl.getLocation()));
    }

    // ════════════════════════════════════════════════════════════
    //  Actions qui durent (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    void tick() {
        PartieLG p = enCours();
        if (p == null) {
            enCours.clear();
            return;
        }
        Horloge.Phase ph = phase(p);
        for (Habitant h : p.vivants()) {
            Player pl = Bukkit.getPlayer(h.id());
            if (pl == null || h.parti() || h.role() == null || !peutAgir(p, pl)) {
                enCours.remove(h.id());
                continue;
            }
            switch (h.role()) {
                case VOYANTE -> voyante(p, pl, ph);
                case SALVATEUR -> salvateur(p, pl, h, ph);
                case PETITE_FILLE -> petiteFille(p, pl, ph);
                default -> {
                }
            }
        }
    }

    private boolean tient(PartieLG p, Player pl, ObjetJeu o) {
        return objet(p, pl.getInventory().getItemInMainHand()) == o || objet(p, pl.getInventory().getItemInOffHand()) == o;
    }

    private void avancer(Player pl, String type, @Nullable UUID cible, int total, String libelle, Runnable fini) {
        EnCours e = enCours.get(pl.getUniqueId());
        if (e == null || !e.type().equals(type) || !java.util.Objects.equals(e.cible(), cible)) {
            e = new EnCours(type, cible, 0, pl.getLocation());
        }
        int t = e.ticks() + 5;
        if (t >= total) {
            enCours.remove(pl.getUniqueId());
            fini.run();
            return;
        }
        enCours.put(pl.getUniqueId(), new EnCours(type, cible, t, e.depart()));
        int plein = Math.round(10f * t / total);
        plugin.msg().actionBar(pl, 800, libelle + " <white>" + "▮".repeat(plein) + "<dark_gray>" + "▯".repeat(10 - plein));
    }

    private void voyante(PartieLG p, Player pl, Horloge.Phase ph) {
        if (!ph.nuit() || ph == Horloge.Phase.AUBE || p.nuit().fait("voyante") || !tient(p, pl, ObjetJeu.LONGUE_VUE)
                || !pl.isHandRaised()) {
            enCours.remove(pl.getUniqueId());
            return;
        }
        UUID cible = vise(pl, VOYANTE_PORTEE);
        if (cible == null) {
            UUID maison = maisonOu(p, pl.getLocation(), false);
            Player absent = maison == null ? null : Bukkit.getPlayer(maison);
            if (maison != null && !maison.equals(pl.getUniqueId()) && (absent == null || !m.surface(absent))) {
                cible = maison; // l'habitant n'est pas là : sa maison suffit
            }
        }
        if (cible == null) {
            enCours.remove(pl.getUniqueId());
            return;
        }
        UUID c = cible;
        avancer(pl, "voyante", c, VOYANTE_TICKS, "<light_purple>🔭 " + n(p, c), () -> {
            if (!p.nuit().faire("voyante")) {
                return;
            }
            m.ecrire();
            Habitant v = p.habitant(c);
            String vu = p.options().voyanteVoitRole()
                    ? "est <white>" + (v.role() == null ? "?" : v.role().article()) + "</white>"
                    : "est du camp <white>" + (v.estLoup() ? "des loups" : "du village") + "</white>";
            plugin.msg().send(pl, "<light_purple>🔭 Dans ta longue-vue :</light_purple> <white>" + n(p, c) + "</white> <gray>"
                    + vu + ".");
            plugin.msg().title(pl, "", "<light_purple>" + n(p, c) + " <gray>" + vu, 5, 60, 10);
            pl.playSound(pl.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.MASTER, 0.8f, 1f);
        });
    }

    private void salvateur(PartieLG p, Player pl, Habitant h, Horloge.Phase ph) {
        if (ph != Horloge.Phase.NUIT || p.nuit().fait("salvateur") || !tient(p, pl, ObjetJeu.BOUCLIER)
                || !(pl.isHandRaised() || pl.isBlocking())) {
            enCours.remove(pl.getUniqueId());
            return;
        }
        UUID cible = chezSoi(pl) ? pl.getUniqueId() : null;
        if (cible == null) {
            Point ici = LoupGarouModule.point(pl.getLocation());
            for (Habitant v : p.vivants()) {
                Maison ma = m.maisons().get(v.id());
                if (!v.parti() && ma != null && ma.entree() != null && ma.entree().distance2D(ici) <= ENTREE_PORTEE
                        && Math.abs(ma.entree().y() - ici.y()) <= 4) {
                    cible = v.id();
                    break;
                }
            }
        }
        if (cible == null) {
            enCours.remove(pl.getUniqueId());
            return;
        }
        if (cible.equals(h.derniereProtection())) {
            refus(pl, "Pas la même personne deux nuits de suite.");
            enCours.remove(pl.getUniqueId());
            return;
        }
        UUID c = cible;
        avancer(pl, "salvateur", c, SALVATEUR_TICKS, "<aqua>🛡 " + (c.equals(pl.getUniqueId()) ? "chez toi" : n(p, c)), () -> {
            if (!p.nuit().faire("salvateur")) {
                return;
            }
            p.nuit().proteger(c);
            m.ecrire();
            plugin.msg().send(pl, "<aqua>🛡 Tu protèges " + (c.equals(pl.getUniqueId()) ? "ta propre maison"
                    : "la maison de <white>" + n(p, c) + "</white>") + " cette nuit.");
            pl.playSound(pl.getLocation(), Sound.ITEM_SHIELD_BLOCK, SoundCategory.MASTER, 0.6f, 1.2f);
        });
    }

    private void petiteFille(PartieLG p, Player pl, Horloge.Phase ph) {
        if (ph != Horloge.Phase.NUIT || p.nuit().fait("petite-fille") || !pl.isSneaking() || chezSoi(pl)) {
            enCours.remove(pl.getUniqueId());
            return;
        }
        EnCours e = enCours.get(pl.getUniqueId());
        if (e != null && e.depart().getWorld().equals(pl.getWorld()) && e.depart().distance(pl.getLocation()) > 0.6) {
            enCours.remove(pl.getUniqueId());
            refus(pl, "Tu as bougé : l'écoute recommence.");
            return;
        }
        // un loup tout près l'entend écouter
        for (Habitant l : p.loups()) {
            Player lo = Bukkit.getPlayer(l.id());
            if (lo != null && l.vivant() && !l.parti() && lo.getWorld().equals(pl.getWorld())
                    && lo.getLocation().distance(pl.getLocation()) <= PETITE_FILLE_REPEREE && reperees.add(pl.getUniqueId())) {
                String dir = Lieux.direction(LoupGarouModule.point(lo.getLocation()), LoupGarouModule.point(pl.getLocation()));
                for (Habitant l2 : p.loups()) {
                    Player o = Bukkit.getPlayer(l2.id());
                    if (o != null && l2.vivant() && !l2.parti()) {
                        plugin.msg().send(o, "<dark_red>👂 Quelqu'un vous espionne</dark_red> <gray>(vu de " + lo.getName()
                                + " : " + dir + ").");
                    }
                }
            }
        }
        avancer(pl, "petite-fille", null, PETITE_FILLE_TICKS, "<yellow>👂 Tu tends l'oreille", () -> {
            if (!p.nuit().faire("petite-fille")) {
                return;
            }
            m.ecrire();
            Player proche = null;
            double d = Double.MAX_VALUE;
            for (Habitant l : p.loups()) {
                Player lo = Bukkit.getPlayer(l.id());
                if (lo != null && l.vivant() && !l.parti() && lo.getWorld().equals(pl.getWorld())) {
                    double dd = lo.getLocation().distance(pl.getLocation());
                    if (dd < d) {
                        d = dd;
                        proche = lo;
                    }
                }
            }
            if (proche == null || d > PETITE_FILLE_ECOUTE) {
                plugin.msg().send(pl, "<yellow>👂 Tu tends l'oreille…</yellow> <gray>aucun loup à moins de "
                        + (int) PETITE_FILLE_ECOUTE + " blocs.");
            } else {
                long arrondi = Math.max(5, Math.round(d / 5.0) * 5);
                plugin.msg().send(pl, "<yellow>👂 Tu entends un loup</yellow> <gray>" + Lieux.direction(
                        LoupGarouModule.point(pl.getLocation()), LoupGarouModule.point(proche.getLocation()))
                        + ", à environ " + TextUtil.count(arrondi, "bloc", "blocs") + ".");
            }
        });
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque seconde : barres, rappels, délais, second tour
    // ════════════════════════════════════════════════════════════

    void seconde() {
        PartieLG pp = m.partie();
        if (pp != null && pp.lancee() && pp.pause()) {
            barrePause(pp);
            return;
        }
        PartieLG p = enCours();
        if (p == null) {
            cacherBarres();
            return;
        }
        Scrutin s = p.scrutin();
        if (s != null && s.type() == Scrutin.Type.SECOND_TOUR && s.fin() > 0 && p.horloge() >= s.fin()) {
            fermerScrutin(p, jour(p), p.horloge());
            if (enCours() == null) {
                return;
            }
        }
        expirer(p);
        if (enCours() == null) {
            return;
        }
        barres(p);
        long now = System.currentTimeMillis();
        if (now - derniereRelance >= 20_000 && phase(p) == Horloge.Phase.NUIT) {
            derniereRelance = now;
            for (Habitant h : p.vivants()) {
                Player pl = Bukkit.getPlayer(h.id());
                if (pl != null && !h.parti() && !h.estLoup() && m.surface(pl) && !chezSoi(pl)
                        && !enCours.containsKey(h.id())) {
                    plugin.msg().actionBar(pl, "<blue>🌙 C'est la nuit :</blue> <gray>rentre dormir chez toi, dehors c'est risqué.");
                }
            }
        }
    }

    private void barres(PartieLG p) {
        Horloge.Phase ph = m.horloge().phase(p.horloge());
        int jour = p.jour();
        String suite = switch (ph) {
            case JOURNEE -> "cloche " + TextesLG.dans(m.horloge().avantProchain(p.horloge(), Horloge.Moment.RASSEMBLEMENT));
            case DEBAT -> "vote " + TextesLG.dans(m.horloge().avantProchain(p.horloge(), Horloge.Moment.VOTE));
            case VOTE -> "verdict " + TextesLG.dans(m.horloge().avantProchain(p.horloge(), Horloge.Moment.VERDICT));
            case VERDICT -> p.scrutin() != null ? "second tour en cours" : "coucher du soleil "
                    + TextesLG.dans(m.horloge().avantProchain(p.horloge(), Horloge.Moment.COUCHER));
            case COUCHER -> "la nuit tombe " + TextesLG.dans(m.horloge().avantProchain(p.horloge(), Horloge.Moment.NUIT));
            default -> "réveil " + TextesLG.dans(m.horloge().avantProchain(p.horloge(), Horloge.Moment.REVEIL));
        };
        float progres = (float) (Horloge.heureDuJour(p.horloge()) / (double) Horloge.JOUR);
        BossBar.Color couleur = ph.nuit() ? BossBar.Color.BLUE : ph == Horloge.Phase.DEBAT || ph == Horloge.Phase.VOTE
                ? BossBar.Color.YELLOW : BossBar.Color.WHITE;
        for (UUID id : p.ids()) {
            Player pl = Bukkit.getPlayer(id);
            Habitant h = p.habitant(id);
            if (pl == null || h == null || h.parti()) {
                BossBar b = barres.remove(id);
                if (b != null && pl != null) {
                    pl.hideBossBar(b);
                }
                continue;
            }
            String texte = (ph.nuit() ? "<blue>🌙" : "<yellow>☀") + " Jour " + jour + " <gray>· " + ph.nom() + " · " + suite
                    + (h.vivant() ? "" : " <dark_gray>· ☠ tu es mort");
            BossBar b = barres.get(id);
            if (b == null) {
                b = BossBar.bossBar(Msg.mm(texte), progres, couleur, BossBar.Overlay.PROGRESS);
                barres.put(id, b);
                pl.showBossBar(b);
            } else {
                b.name(Msg.mm(texte));
                b.progress(Math.max(0f, Math.min(1f, progres)));
                b.color(couleur);
            }
        }
    }

    /** Partie en pause : la barre le dit à chaque participant. */
    private void barrePause(PartieLG p) {
        String texte = "<gold>⏸ Partie en pause</gold> <gray>· /lg reprendre (" + p.nom(p.hote()) + " ou un admin)";
        for (UUID id : p.ids()) {
            Player pl = Bukkit.getPlayer(id);
            Habitant h = p.habitant(id);
            if (pl == null || h == null || h.parti()) {
                BossBar b = barres.remove(id);
                if (b != null && pl != null) {
                    pl.hideBossBar(b);
                }
                continue;
            }
            BossBar b = barres.get(id);
            if (b == null) {
                b = BossBar.bossBar(Msg.mm(texte), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
                barres.put(id, b);
                pl.showBossBar(b);
            } else {
                b.name(Msg.mm(texte));
                b.color(BossBar.Color.YELLOW);
                b.progress(1f);
            }
        }
    }

    void cacherBarres() {
        for (Map.Entry<UUID, BossBar> e : barres.entrySet()) {
            Player pl = Bukkit.getPlayer(e.getKey());
            if (pl != null) {
                pl.hideBossBar(e.getValue());
            }
        }
        barres.clear();
    }

    /** La nuit ne passe pas en dormant : on le dit (une fois de temps en temps) à ceux qui dorment. */
    void nuitRefusee() {
        long now = System.currentTimeMillis();
        if (now - derniereNuitRefusee < 15_000) {
            return;
        }
        derniereNuitRefusee = now;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.isSleeping()) {
                plugin.msg().actionBar(pl, "<blue>🌙 Une partie de Loup-Garou est en cours :</blue> <gray>dormir ne fait pas"
                        + " passer la nuit.");
            }
        }
    }

    /** À la connexion (partie en cours) : vision de nuit d'un loup, menus de décision en attente. */
    void connexion(Player pl) {
        PartieLG p = enCours();
        if (p == null || !p.participe(pl.getUniqueId())) {
            return;
        }
        Habitant h = p.habitant(pl.getUniqueId());
        if (h.vivant() && h.estLoup() && !h.parti() && phase(p).nuit() && phase(p) != Horloge.Phase.AUBE) {
            visionDeNuit(pl, p.horloge());
        }
        for (Attente a : p.attentes()) {
            if (a.qui().equals(pl.getUniqueId())) {
                echeances.put(a.numero(), System.currentTimeMillis() + DELAI_DECISION);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (pl.isOnline()) {
                        ouvrirDecision(pl, a);
                    }
                }, 40L);
            }
        }
    }

    /** Vision de nuit du loup, sans particules ni icône, qui finit d'elle-même à la résolution (23 000). */
    private void visionDeNuit(Player pl, long t) {
        // d'après l'heure réelle du monde (un rattrapage peut jouer la tombée de la nuit en retard)
        World w = m.monde();
        long h = Horloge.heureDuJour(w == null ? t : w.getFullTime());
        Horloge.Heures hs = m.horloge().heures();
        if (h < hs.nuit() || h >= hs.resolution()) {
            return;
        }
        long reste = hs.resolution() - h;
        pl.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, (int) reste, 0, false, false, false));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuitte(PlayerQuitEvent event) {
        enCours.remove(event.getPlayer().getUniqueId());
        BossBar b = barres.remove(event.getPlayer().getUniqueId());
        if (b != null) {
            event.getPlayer().hideBossBar(b);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Outils
    // ════════════════════════════════════════════════════════════

    private List<Player> enLigne(PartieLG p) {
        List<Player> out = new ArrayList<>();
        for (UUID id : p.ids()) {
            Player pl = Bukkit.getPlayer(id);
            Habitant h = p.habitant(id);
            if (pl != null && h != null && !h.parti()) {
                out.add(pl);
            }
        }
        return out;
    }

    private void titreAux(PartieLG p, String titre, String sous) {
        for (Player pl : enLigne(p)) {
            plugin.msg().title(pl, titre, sous, 10, 70, 20);
        }
    }

    private static ItemStack tete(UUID id, String nom, String... lignes) {
        ItemStack t = MenuLG.bouton(Material.PLAYER_HEAD, nom, lignes);
        Player en = Bukkit.getPlayer(id);
        if (en != null && en.getPlayerProfile().hasTextures()) {
            // le profil du joueur connecté (avec son skin) : aucune requête vers les serveurs de Mojang
            t.editMeta(meta -> {
                if (meta instanceof SkullMeta sm) {
                    sm.setPlayerProfile(en.getPlayerProfile());
                }
            });
        }
        return t;
    }

    /** Pour /leqg lg etat : actions en cours (diagnostic). */
    int actionsEnCours() {
        return enCours.size();
    }
}
