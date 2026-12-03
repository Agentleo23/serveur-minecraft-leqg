package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.core.TextUtil;
import fr.leqg.loupgarou.coeur.Attente;
import fr.leqg.loupgarou.coeur.Aube;
import fr.leqg.loupgarou.coeur.Camp;
import fr.leqg.loupgarou.coeur.Cause;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.Mort;
import fr.leqg.loupgarou.coeur.Morts;
import fr.leqg.loupgarou.coeur.Nuit;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Role;
import fr.leqg.loupgarou.coeur.Scrutin;
import fr.leqg.loupgarou.coeur.Victoire;
import fr.leqg.loupgarou.coeur.Vote;
import fr.leqg.minijeux.jeu.Classement;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Le meneur automatique du Loup-Garou « en rond » (logique pure, testée avec une horloge factice) : il enchaîne les
 * étapes du jeu classique (la nuit : Cupidon, la Voyante, le Salvateur, les loups et la Petite Fille, la Sorcière ; le
 * jour : la révélation, l'élection du Maire le premier jour, le débat, le vote), annonce chacune ({@link Sortie}) et
 * applique les règles du cœur du Loup-Garou de la survie ({@code fr.leqg.loupgarou.coeur} : {@link Aube}, {@link Vote},
 * {@link Morts}, {@link Victoire}), sans rien changer à celui-ci. Les joueurs agissent par leur menu ; chaque méthode
 * d'action rend null si l'action est prise, sinon pourquoi elle est refusée (en français).
 */
public final class Meneur {

    /** Les étapes de la partie. */
    public enum Etape {
        CHOIX_DU_MODE("Choix du mode", false),
        DISTRIBUTION("Distribution des rôles", false),
        TOMBEE("La nuit tombe", true),
        CUPIDON("Cupidon", true),
        VOYANTE("La Voyante", true),
        SALVATEUR("Le Salvateur", true),
        LOUPS("Les loups", true),
        SORCIERE("La Sorcière", true),
        AUBE("Le jour se lève", false),
        DECISIONS("Décision", false),
        ELECTION("Élection du Maire", false),
        DEBAT("Débat", false),
        VOTE("Vote du village", false),
        SECOND_TOUR("Second tour", false),
        VERDICT("Verdict", false),
        FIN("Fin de la partie", false);

        private final String nom;
        private final boolean nuit;

        Etape(String nom, boolean nuit) {
            this.nom = nom;
            this.nuit = nuit;
        }

        public String nom() {
            return nom;
        }

        public boolean nuit() {
            return nuit;
        }
    }

    /** Ce qu'un joueur peut faire maintenant (le contenu de son menu). */
    public enum Action {
        AUCUNE, MODE, CUPIDON, VOYANTE, SALVATEUR, LOUPS, PETITE_FILLE, SORCIERE, DECISION, BOUC, ELECTION, DEBAT, VOTE
    }

    /** Ce que le meneur montre et fait faire (la partie Minecraft ; un enregistreur dans les tests). */
    public interface Sortie {
        /** Une ligne de chat pour toute la table (vivants, morts, spectateurs). MiniMessage. */
        void annonce(String texte);

        /** Un titre pour toute la table. */
        void titre(String titre, String sousTitre);

        /** Une ligne pour un seul joueur. */
        void prive(UUID id, String texte);

        /** Un titre pour un seul joueur. */
        void titrePrive(UUID id, String titre, String sousTitre);

        /** Ouvre le menu d'action de ce joueur (c'est à lui d'agir). */
        void ouvrir(UUID id);

        /** Ce joueur est mort pour de bon : il devient spectateur et rejoint les morts. */
        void mort(UUID id);

        /** Un son d'ambiance pour toute la table (« nuit », « loups », « aube », « mort », « cloche », « fin »). */
        void son(String quoi);
    }

    /** Pause après une action faite (le temps de lire la réponse) avant l'étape suivante. */
    static final long APRES_ACTION_MS = 1500;
    static final long DISTRIBUTION_MS = 12_000;
    static final long TOMBEE_MS = 4000;
    static final long AUBE_MS = 7000;
    static final long PAR_MORT_MS = 2500;
    static final long VERDICT_MS = 7000;
    static final long FIN_MS = 9000;
    /** Le village prêt : le vote commence après ce délai. */
    static final long PRETS_MS = 5000;
    /** Probabilités de l'espionnage de la Petite Fille : repérée, puis un nom de loup appris (sinon rien). */
    static final double PF_REPEREE = 0.2;
    static final double PF_NOM = 0.5;

    private static final Etape[] ORDRE_NUIT = {Etape.CUPIDON, Etape.VOYANTE, Etape.SALVATEUR, Etape.LOUPS, Etape.SORCIERE};

    private final ReglagesLoupGarou r;
    private final Sortie s;
    private final Predicate<UUID> present;
    private final Random rnd;
    private final PartieLG p;
    /** Les joueurs dans l'ordre de leurs places autour du feu. */
    private final List<UUID> ordre;

    private Etape etape = Etape.CHOIX_DU_MODE;
    /** Numéro de l'étape en cours (augmente à chaque étape) : un menu dessiné à une autre étape est périmé. */
    private int tour;
    private long debut;
    private long fin;
    private boolean commence;
    private boolean termine;
    private int jour;
    private int nuit;
    private List<Role> compo = List.of();
    private final Map<UUID, Mode> votesMode = new LinkedHashMap<>();
    private final Map<UUID, UUID> votesLoups = new LinkedHashMap<>();
    private final List<UUID> cupidon = new ArrayList<>();
    /** Le rôle de l'étape de nuit a agi. */
    private boolean agi;
    private boolean espionne;
    private final Set<UUID> prets = new HashSet<>();
    private boolean pretsAnnonces;
    /** Échéance de chaque décision en attente (numéro de l'attente → heure). */
    private final Map<Integer, Long> delais = new HashMap<>();
    private final Set<UUID> boucChoix = new LinkedHashSet<>();
    /** Les morts qui ont encore une décision à prendre : spectateurs seulement après. */
    private final Set<UUID> mortsEnAttente = new LinkedHashSet<>();
    private final Set<UUID> spectateurs = new HashSet<>();
    private Etape suite = Etape.TOMBEE;
    private boolean secondTourFait;
    private boolean maireAPasse;
    private boolean secondTourDemande;
    private boolean electionFaite;
    private boolean pouvoirsAnnonces;
    private List<UUID> exaequo = List.of();
    private boolean versSecondTour;

    /**
     * @param joueurs les joueurs (UUID → pseudo), dans l'ordre de leurs places
     * @param present un joueur est-il à sa place (connecté, dans l'arène) ? Seuls les présents votent.
     */
    public Meneur(ReglagesLoupGarou r, Sortie s, Predicate<UUID> present, long graine, Map<UUID, String> joueurs) {
        this.r = r;
        this.s = s;
        this.present = present;
        this.rnd = new Random(graine);
        Mode m = r.mode() == null ? Mode.NORMAL : r.mode();
        UUID hote = joueurs.isEmpty() ? new UUID(0, 1) : joueurs.keySet().iterator().next();
        this.p = new PartieLG("rond", hote, m, m.options(0), 0);
        for (Map.Entry<UUID, String> e : joueurs.entrySet()) {
            p.inscrire(e.getKey(), e.getValue());
        }
        this.ordre = List.copyOf(joueurs.keySet());
    }

    // ════════════════════════════════════════════════════════════
    //  Accès
    // ════════════════════════════════════════════════════════════

    public PartieLG partie() {
        return p;
    }

    public Etape etape() {
        return etape;
    }

    /** Heure de fin de l'étape (ms). */
    public long fin() {
        return fin;
    }

    public long debut() {
        return debut;
    }

    /** Le jour (ou la nuit) en cours : 1 pour la première nuit et le premier jour. */
    public int jour() {
        return Math.max(1, Math.max(jour, nuit));
    }

    public List<UUID> ordre() {
        return ordre;
    }

    public List<Role> composition() {
        return compo;
    }

    public boolean termine() {
        return termine;
    }

    /** Numéro de l'étape en cours : il change à chaque étape (un clic venu d'un menu d'une autre étape est ignoré). */
    public int tour() {
        return tour;
    }

    /**
     * Les rôles à compter dans les stats ({@code mj.loupgarou.role.<rôle>}) : seulement une fois la partie finie pour de
     * bon. Jamais pendant (un chiffre qui bouge dans {@code /stat} trahirait un rôle) ; une partie arrêtée ou qui n'a
     * pas pu commencer ne compte pas.
     */
    public Map<UUID, Role> rolesACompter() {
        PartieLG.Vainqueur v = p.vainqueur();
        if (etape != Etape.FIN || v == null || v == PartieLG.Vainqueur.ARRET) {
            return Map.of();
        }
        Map<UUID, Role> out = new LinkedHashMap<>();
        for (Habitant h : p.habitants()) {
            if (h.role() != null) {
                out.put(h.id(), h.role());
            }
        }
        return out;
    }

    public @Nullable Habitant habitant(UUID id) {
        return p.habitant(id);
    }

    /** Vivant dans le jeu (et pas en train de prendre sa dernière décision). */
    public boolean vivant(UUID id) {
        return p.vivant(id);
    }

    /** Spectateur : mort pour de bon (sa dernière décision prise). */
    public boolean spectateur(UUID id) {
        return spectateurs.contains(id);
    }

    /** Les cupidonnés choisis jusqu'ici (menu de Cupidon). */
    public List<UUID> choixCupidon() {
        return List.copyOf(cupidon);
    }

    /** Ceux que le Bouc Émissaire a cochés. */
    public Set<UUID> choixBouc() {
        return Set.copyOf(boucChoix);
    }

    /** Le vote de ce loup cette nuit. */
    public @Nullable UUID voteLoup(UUID loup) {
        return votesLoups.get(loup);
    }

    public Map<UUID, UUID> votesLoups() {
        return Map.copyOf(votesLoups);
    }

    public @Nullable Mode voteMode(UUID id) {
        return votesMode.get(id);
    }

    public int voixMode(Mode m) {
        int n = 0;
        for (Mode x : votesMode.values()) {
            if (x == m) {
                n++;
            }
        }
        return n;
    }

    public boolean pret(UUID id) {
        return prets.contains(id);
    }

    public int prets() {
        return prets.size();
    }

    /** Les ex aequo du second tour (vide sinon). */
    public List<UUID> exaequo() {
        return exaequo;
    }

    /** La victime des loups cette nuit (pour la Sorcière), si elle est encore en vie. */
    public @Nullable UUID victime() {
        UUID v = p.nuit().victimeMeute();
        return v != null && p.vivant(v) ? v : null;
    }

    /** La décision en attente de ce joueur, s'il en a une. */
    public @Nullable Attente attenteDe(UUID id) {
        for (Attente a : p.attentes()) {
            if (a.qui().equals(id)) {
                return a;
            }
        }
        return null;
    }

    /** Les vivants présents à la table. */
    public List<UUID> presentsVivants() {
        List<UUID> out = new ArrayList<>();
        for (Habitant h : p.vivants()) {
            if (present.test(h.id())) {
                out.add(h.id());
            }
        }
        return out;
    }

    private boolean acteur(Role role, UUID id) {
        Habitant h = p.habitant(id);
        return h != null && h.role() == role && h.vivant() && p.aSonPouvoir(id);
    }

    private @Nullable Habitant acteur(Role role) {
        for (Habitant h : p.avecRole(role)) {
            if (h.vivant() && p.aSonPouvoir(h.id())) {
                return h;
            }
        }
        return null;
    }

    /** Ce que ce joueur peut faire maintenant dans son menu. */
    public Action action(UUID id) {
        Habitant h = p.habitant(id);
        if (h == null) {
            return Action.AUCUNE;
        }
        return switch (etape) {
            case CHOIX_DU_MODE -> Action.MODE;
            case CUPIDON -> !agi && acteur(Role.CUPIDON, id) ? Action.CUPIDON : Action.AUCUNE;
            case VOYANTE -> !agi && acteur(Role.VOYANTE, id) ? Action.VOYANTE : Action.AUCUNE;
            case SALVATEUR -> !agi && acteur(Role.SALVATEUR, id) ? Action.SALVATEUR : Action.AUCUNE;
            case LOUPS -> h.vivant() && h.estLoup() ? Action.LOUPS
                    : !espionne && acteur(Role.PETITE_FILLE, id) ? Action.PETITE_FILLE : Action.AUCUNE;
            case SORCIERE -> !agi && acteur(Role.SORCIERE, id) && (h.potionVie() || h.potionMort())
                    ? Action.SORCIERE : Action.AUCUNE;
            case DECISIONS -> {
                Attente a = attenteDe(id);
                yield a == null ? Action.AUCUNE : a.type() == Attente.Type.BOUC ? Action.BOUC : Action.DECISION;
            }
            case ELECTION -> h.vivant() && h.peutVoter() ? Action.ELECTION : Action.AUCUNE;
            case DEBAT -> h.vivant() ? Action.DEBAT : Action.AUCUNE;
            case VOTE, SECOND_TOUR -> Vote.peutVoter(p, id, presentsVivants()) ? Action.VOTE : Action.AUCUNE;
            default -> Action.AUCUNE;
        };
    }

    /**
     * Ce joueur a-t-il les yeux ouverts ? La nuit, seuls ceux dont c'est le tour se réveillent (les loups, et la Petite
     * Fille qui épie pendant leur tour) ; les morts et les spectateurs voient toujours.
     */
    public boolean eveille(UUID id) {
        Habitant h = p.habitant(id);
        if (!etape.nuit() || h == null || !h.vivant()) {
            return true;
        }
        return switch (etape) {
            case CUPIDON -> acteur(Role.CUPIDON, id);
            case VOYANTE -> acteur(Role.VOYANTE, id);
            case SALVATEUR -> acteur(Role.SALVATEUR, id);
            case LOUPS -> h.estLoup() || acteur(Role.PETITE_FILLE, id);
            case SORCIERE -> acteur(Role.SORCIERE, id);
            default -> false;
        };
    }

    /**
     * Le salon vocal et écrit de ce joueur : null (on parle à tout le monde, à portée de voix), « meute » (les loups la
     * nuit), « morts » (les morts, toujours), « dort » (la nuit, personne ne l'entend). À la fin, tout le monde se parle.
     */
    public @Nullable String salle(UUID id) {
        Habitant h = p.habitant(id);
        if (h == null || etape == Etape.FIN || etape == Etape.CHOIX_DU_MODE) {
            return null;
        }
        if (!h.vivant()) {
            return "morts";
        }
        if (etape.nuit()) {
            return h.estLoup() ? "meute" : "dort";
        }
        return null;
    }

    // ════════════════════════════════════════════════════════════
    //  Déroulement
    // ════════════════════════════════════════════════════════════

    /** Le départ : vote du mode, ou distribution tout de suite. */
    public void demarrer(long now) {
        if (commence) {
            return;
        }
        commence = true;
        int n = ordre.size();
        if (n < CompositionsRond.MIN) {
            s.annonce("<red>Il faut au moins " + CompositionsRond.MIN + " joueurs pour jouer au Loup-Garou.");
            finir(PartieLG.Vainqueur.ARRET, now);
            return;
        }
        if (r.mode() == null) {
            entrer(Etape.CHOIX_DU_MODE, now, r.choixModeSec() * 1000L);
            s.titre("<gold>Loup-Garou", "<gray>Vote pour le mode de jeu");
            s.annonce("<gold>🐺 Loup-Garou</gold> <gray>: vote pour le mode dans ton menu (<white>Simple</white> pour"
                    + " une première partie, <white>Normal</white> conseillé, <white>Max</white> pour les habitués).");
            for (UUID id : ordre) {
                s.ouvrir(id);
            }
        } else {
            distribuer(r.mode(), now);
        }
    }

    /** Tous les 5 ticks environ. */
    public void tick(long now) {
        if (!commence || termine) {
            return;
        }
        if (etape == Etape.FIN) {
            if (now >= fin) {
                termine = true;
            }
            return;
        }
        // une victoire possible à tout moment (un loup qui part…), jamais pendant une décision
        if (etape != Etape.CHOIX_DU_MODE && etape != Etape.DISTRIBUTION && etape != Etape.DECISIONS
                && p.attentes().isEmpty() && verifierVictoire(now)) {
            return;
        }
        switch (etape) {
            case CHOIX_DU_MODE -> {
                if (now >= fin || votesMode.size() >= presents()) {
                    distribuer(modeVote(), now);
                }
            }
            case DISTRIBUTION -> {
                if (now >= fin) {
                    tombee(now);
                }
            }
            case TOMBEE -> {
                if (now >= fin) {
                    nuitSuivante(Etape.TOMBEE, now);
                }
            }
            case CUPIDON, VOYANTE, SALVATEUR, SORCIERE -> {
                if (now >= fin) {
                    finEtapeNuit(now);
                }
            }
            case LOUPS -> {
                if (!loupsVivants() || now >= fin) {
                    finEtapeNuit(now);
                }
            }
            case AUBE -> {
                if (now >= fin) {
                    apresMorts(suiteDuJour(), now);
                }
            }
            case DECISIONS -> {
                for (Attente a : List.copyOf(p.attentes())) {
                    Long d = delais.get(a.numero());
                    if (d == null) {
                        planifier(a, now);
                    } else if (now >= d) {
                        expirer(a, now);
                    }
                }
                if (p.attentes().isEmpty()) {
                    finirDecisions(now);
                }
            }
            case ELECTION -> {
                if (now >= fin) {
                    elire(now);
                }
            }
            case DEBAT -> {
                if (now >= fin) {
                    entrerVote(Etape.VOTE, now);
                }
            }
            case VOTE, SECOND_TOUR -> {
                if (now >= fin) {
                    verdict(now);
                }
            }
            case VERDICT -> {
                if (now >= fin) {
                    if (versSecondTour) {
                        versSecondTour = false;
                        entrerVote(Etape.SECOND_TOUR, now);
                    } else {
                        apresMorts(Etape.TOMBEE, now);
                    }
                }
            }
            default -> {
            }
        }
    }

    private void entrer(Etape e, long now, long duree) {
        etape = e;
        tour++;
        debut = now;
        fin = now + Math.max(0, duree);
        agi = false;
    }

    private int presents() {
        int n = 0;
        for (UUID id : ordre) {
            if (present.test(id)) {
                n++;
            }
        }
        return n;
    }

    /** Le mode le plus voté (Normal en cas d'égalité avec lui, sinon au hasard parmi les premiers ; Normal sans vote). */
    Mode modeVote() {
        Map<Mode, Integer> voix = new EnumMap<>(Mode.class);
        votesMode.forEach((id, m) -> {
            if (present.test(id)) {
                voix.merge(m, 1, Integer::sum);
            }
        });
        int max = voix.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        if (max == 0) {
            return Mode.NORMAL;
        }
        List<Mode> tete = new ArrayList<>();
        voix.forEach((m, n) -> {
            if (n == max) {
                tete.add(m);
            }
        });
        if (tete.contains(Mode.NORMAL)) {
            return Mode.NORMAL;
        }
        return tete.get(rnd.nextInt(tete.size()));
    }

    private void distribuer(Mode mode, long now) {
        // ceux qui sont partis pendant le vote du mode ne reçoivent pas de carte
        for (UUID id : ordre) {
            if (!present.test(id)) {
                p.desinscrire(id);
            }
        }
        int n = p.habitants().size();
        compo = CompositionsRond.pour(mode, n);
        if (compo.size() != n) {
            s.annonce("<red>Il faut au moins " + CompositionsRond.MIN + " joueurs pour jouer au Loup-Garou.");
            finir(PartieLG.Vainqueur.ARRET, now);
            return;
        }
        p.mode(mode);
        p.options(mode.options(0));
        p.distribuer(compo, rnd);
        entrer(Etape.DISTRIBUTION, now, DISTRIBUTION_MS);
        s.son("cloche");
        s.annonce("<gold>🐺 Loup-Garou</gold> <gray>— mode <white>" + mode.nom() + "</white>, "
                + TextUtil.count(n, "joueur", "joueurs") + " : <white>" + TextesRond.composition(compo) + "</white>.");
        if (p.options().maire()) {
            s.annonce("<gray>Le premier jour, on élit un <white>Maire</white> : sa voix compte double.");
        }
        for (Habitant h : p.habitants()) {
            Role role = h.role();
            if (role == null) {
                continue;
            }
            String couleur = role.camp() == Camp.LOUPS ? "red" : "green";
            s.titrePrive(h.id(), "<" + couleur + ">" + role.nom(), "<gray>C'est ton rôle : garde-le secret !");
            s.prive(h.id(), "<gray>Tu es <" + couleur + "><bold>" + role.article() + "</bold></" + couleur + ">. "
                    + TextesRond.description(role, p.options().voyanteVoitRole()));
            if (role.camp() == Camp.LOUPS) {
                List<String> autres = new ArrayList<>();
                for (Habitant l : p.loups()) {
                    if (!l.id().equals(h.id())) {
                        autres.add(l.nom());
                    }
                }
                s.prive(h.id(), autres.isEmpty() ? "<red>Tu es le seul loup : ne te fais pas prendre."
                        : "<red>" + (autres.size() == 1 ? "L'autre loup" : "Les autres loups") + " : <white>"
                        + String.join(", ", autres) + "</white>.");
            }
        }
        for (Habitant h : p.avecRole(Role.VILLAGEOIS_VILLAGEOIS)) {
            s.annonce("<green>" + h.nom() + "</green> <gray>est le <white>Villageois-Villageois</white> : un vrai"
                    + " villageois, tout le monde le sait.");
        }
    }

    // ── la nuit ──

    private void tombee(long now) {
        if (r.joursMax() > 0 && nuit + 1 > r.joursMax()) {
            s.annonce("<dark_purple>La " + (nuit + 1) + "e nuit ne viendra pas : le village est maudit.");
            finir(PartieLG.Vainqueur.MAUDIT, now);
            return;
        }
        nuit++;
        p.nouvelleNuit();
        votesLoups.clear();
        espionne = false;
        secondTourFait = false;
        maireAPasse = false;
        exaequo = List.of();
        prets.clear();
        pretsAnnonces = false;
        entrer(Etape.TOMBEE, now, TOMBEE_MS);
        s.son("nuit");
        s.titre("<blue>☾ Nuit " + nuit, "<gray>Le village s'endort…");
        s.annonce("<blue>☾ La nuit " + nuit + " tombe sur le QG.</blue> <gray>Tout le monde ferme les yeux.");
    }

    /** L'étape de nuit suivante qui a quelqu'un pour la jouer, sinon l'aube. */
    private void nuitSuivante(Etape apres, long now) {
        boolean passe = apres == Etape.TOMBEE;
        for (Etape e : ORDRE_NUIT) {
            if (!passe) {
                passe = e == apres;
                continue;
            }
            if (jouable(e)) {
                entrerNuit(e, now);
                return;
            }
        }
        aube(now);
    }

    private boolean jouable(Etape e) {
        return switch (e) {
            case CUPIDON -> nuit == 1 && p.amoureux1() == null && acteur(Role.CUPIDON) != null;
            case VOYANTE -> acteur(Role.VOYANTE) != null;
            case SALVATEUR -> acteur(Role.SALVATEUR) != null;
            case LOUPS -> loupsVivants();
            case SORCIERE -> acteur(Role.SORCIERE) != null;
            default -> false;
        };
    }

    private boolean loupsVivants() {
        for (Habitant h : p.loups()) {
            if (h.vivant()) {
                return true;
            }
        }
        return false;
    }

    private void entrerNuit(Etape e, long now) {
        switch (e) {
            case CUPIDON -> {
                entrer(e, now, r.roleSec() * 1000L);
                cupidon.clear();
                s.titre("<light_purple>Cupidon se réveille", "<gray>…et désigne deux amoureux");
                Habitant c = acteur(Role.CUPIDON);
                if (c != null) {
                    s.prive(c.id(), "<light_purple>Choisis deux amoureux dans ton menu (toi aussi, si tu veux).");
                    s.ouvrir(c.id());
                }
            }
            case VOYANTE -> {
                entrer(e, now, r.roleSec() * 1000L);
                s.titre("<aqua>La Voyante se réveille", "<gray>…et sonde un joueur");
                Habitant v = acteur(Role.VOYANTE);
                if (v != null) {
                    s.prive(v.id(), "<aqua>Choisis qui sonder dans ton menu.");
                    s.ouvrir(v.id());
                }
            }
            case SALVATEUR -> {
                entrer(e, now, r.roleSec() * 1000L);
                s.titre("<yellow>Le Salvateur se réveille", "<gray>…et protège un joueur");
                Habitant sv = acteur(Role.SALVATEUR);
                if (sv != null) {
                    s.prive(sv.id(), "<yellow>Choisis qui protéger dans ton menu.");
                    s.ouvrir(sv.id());
                }
            }
            case LOUPS -> {
                entrer(e, now, r.loupsSec() * 1000L);
                votesLoups.clear();
                s.son("loups");
                s.titre("<red>Les loups se réveillent", "<gray>…et choisissent leur victime");
                for (Habitant l : p.loups()) {
                    if (l.vivant()) {
                        s.prive(l.id(), "<red>Choisissez votre victime dans le menu, entre loups (vous vous entendez).");
                        s.ouvrir(l.id());
                    }
                }
                Habitant pf = acteur(Role.PETITE_FILLE);
                if (pf != null) {
                    s.prive(pf.id(), "<light_purple>Tu ne dors pas : observe les loups, ou espionne-les dans ton menu."
                            + " Gare à toi s'ils te repèrent !");
                }
            }
            case SORCIERE -> {
                Habitant so = acteur(Role.SORCIERE);
                boolean potions = so != null && (so.potionVie() || so.potionMort());
                // sans potion, l'étape dure quand même un peu : personne ne sait qu'elle n'a plus rien
                entrer(e, now, potions ? r.roleSec() * 1000L : 5000 + rnd.nextInt(4000));
                s.titre("<dark_green>La Sorcière se réveille", "<gray>…et regarde ses potions");
                if (potions) {
                    UUID v = victime();
                    s.prive(so.id(), v == null ? "<dark_green>Les loups n'ont tué personne cette nuit."
                            : "<dark_green>Les loups ont choisi <white>" + p.nom(v) + "</white>.");
                    s.ouvrir(so.id());
                }
            }
            default -> {
            }
        }
    }

    private void finEtapeNuit(long now) {
        Etape e = etape;
        switch (e) {
            case CUPIDON -> {
                if (p.amoureux1() == null) {
                    // sans choix : deux amoureux au hasard
                    List<UUID> v = new ArrayList<>();
                    for (Habitant h : p.vivants()) {
                        v.add(h.id());
                    }
                    if (v.size() >= 2) {
                        java.util.Collections.shuffle(v, rnd);
                        lier(v.get(0), v.get(1));
                        Habitant c = acteur(Role.CUPIDON);
                        if (c != null) {
                            s.prive(c.id(), "<light_purple>Tu n'as pas choisi : la flèche est partie au hasard ("
                                    + p.nom(v.get(0)) + " et " + p.nom(v.get(1)) + ").");
                        }
                    }
                }
            }
            case LOUPS -> resoudreLoups();
            default -> {
            }
        }
        nuitSuivante(e, now);
    }

    private void lier(UUID a, UUID b) {
        p.lierAmoureux(a, b);
        s.prive(a, "<light_purple>💘 Tu es amoureux de <white>" + p.nom(b) + "</white> (" + roleDe(b)
                + "). Si l'un meurt, l'autre meurt de chagrin.");
        s.prive(b, "<light_purple>💘 Tu es amoureux de <white>" + p.nom(a) + "</white> (" + roleDe(a)
                + "). Si l'un meurt, l'autre meurt de chagrin.");
        if (p.coupleMixte()) {
            s.prive(a, "<light_purple>Vous n'êtes pas du même camp : pour gagner, il faut rester seuls tous les deux.");
            s.prive(b, "<light_purple>Vous n'êtes pas du même camp : pour gagner, il faut rester seuls tous les deux.");
        }
    }

    private String roleDe(UUID id) {
        Habitant h = p.habitant(id);
        return h == null || h.role() == null ? "?" : h.role().article();
    }

    /** La victime des loups : la plus désignée ; à égalité, au hasard parmi elles ; sans vote, personne. */
    private void resoudreLoups() {
        Map<UUID, Integer> voix = new LinkedHashMap<>();
        votesLoups.forEach((loup, cible) -> {
            if (p.vivant(loup) && p.vivant(cible)) {
                voix.merge(cible, 1, Integer::sum);
            }
        });
        int max = voix.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        UUID choisie = null;
        UUID griffeur = null;
        if (max > 0) {
            List<UUID> tete = new ArrayList<>();
            voix.forEach((c, n) -> {
                if (n == max) {
                    tete.add(c);
                }
            });
            choisie = tete.get(rnd.nextInt(tete.size()));
            for (Map.Entry<UUID, UUID> e : votesLoups.entrySet()) {
                if (e.getValue().equals(choisie)) {
                    griffeur = e.getKey();
                    break;
                }
            }
        }
        Nuit n = p.nuit();
        if (n.petiteFillePrise() == null) {
            n.griffer(choisie, griffeur);
        }
        for (Habitant l : p.loups()) {
            if (l.vivant()) {
                UUID v = n.victimeMeute();
                s.prive(l.id(), v == null ? "<red>La meute ne s'est pas décidée : personne cette nuit."
                        : "<red>La meute a choisi <white>" + p.nom(v) + "</white>.");
            }
        }
    }

    private void aube(long now) {
        jour = nuit;
        Aube.Resultat res = Aube.resoudre(p, jour);
        s.son("aube");
        s.titre("<gold>☀ Jour " + jour, res.calme() ? "<gray>Personne n'est mort cette nuit"
                : "<gray>" + TextUtil.count(res.morts().size(), "mort cette nuit", "morts cette nuit"));
        s.annonce("<gold>☀ Le jour " + jour + " se lève sur le QG.</gold> <gray>Tout le monde ouvre les yeux.");
        if (res.calme()) {
            s.annonce("<gray>Personne n'est mort cette nuit.");
        }
        entrer(Etape.AUBE, now, AUBE_MS + PAR_MORT_MS * res.morts().size());
        morts(res.morts());
    }

    // ── les morts et les décisions qui suivent ──

    /** Annonce des morts (rôle révélé) ; ceux qui ont une décision à prendre ne deviennent spectateurs qu'après. */
    private void morts(List<Mort> morts) {
        for (Mort m : morts) {
            Habitant h = p.habitant(m.id());
            if (h == null || h.role() == null) {
                continue;
            }
            s.son("mort");
            s.annonce("<dark_red>☠</dark_red> <gray>" + TextesRond.mortRevelee(m.cause(), "<white>" + h.nom() + "</white>",
                    h.role()));
            votesLoups.remove(m.id());
            prets.remove(m.id());
            Scrutin sc = p.scrutin();
            if (sc != null) {
                sc.retirer(m.id());
            }
            if (m.cause() == Cause.ABANDON) {
                spectateurs.add(m.id()); // il est parti : rien à lui montrer
                continue;
            }
            if (attenteDe(m.id()) != null) {
                mortsEnAttente.add(m.id());
            } else if (spectateurs.add(m.id())) {
                s.mort(m.id());
            }
        }
        if (p.pouvoirsPerdus() && !pouvoirsAnnonces) {
            pouvoirsAnnonces = true;
            s.annonce("<dark_purple>Le village a tué l'Ancien : tous les villageois perdent leurs pouvoirs !");
        }
    }

    /** Après des morts : les décisions à prendre d'abord, puis la victoire, puis l'étape {@code apres}. */
    private void apresMorts(Etape apres, long now) {
        this.suite = apres;
        if (!p.attentes().isEmpty()) {
            entrer(Etape.DECISIONS, now, 0);
            for (Attente a : List.copyOf(p.attentes())) {
                planifier(a, now);
            }
            if (p.attentes().isEmpty()) {
                finirDecisions(now);
            }
            return;
        }
        finirDecisions(now);
    }

    /** Annonce une décision et ouvre le menu de celui qui la prend (ou l'expire s'il n'est plus là). */
    private void planifier(Attente a, long now) {
        if (delais.containsKey(a.numero())) {
            return;
        }
        delais.put(a.numero(), now + r.decisionSec() * 1000L);
        String n = "<white>" + p.nom(a.qui()) + "</white>";
        switch (a.type()) {
            case CHASSEUR -> s.annonce("<gold>🏹 " + n + ", le Chasseur, va tirer une dernière fois…");
            case SUCCESSEUR -> s.annonce("<gold>🎖 " + n + " désigne le prochain Maire…");
            case BOUC -> s.annonce("<gold>🐐 " + n + ", le Bouc Émissaire, choisit qui votera demain…");
            case TRANCHE -> s.annonce("<gold>⚖ Égalité : le Maire, " + n + ", tranche…");
        }
        if (!present.test(a.qui())) {
            expirer(a, now);
            return;
        }
        boucChoix.clear();
        s.ouvrir(a.qui());
    }

    private void expirer(Attente a, long now) {
        delais.remove(a.numero());
        switch (a.type()) {
            case CHASSEUR -> {
                Morts.expirer(p, a, rnd);
                s.annonce("<gray>Le Chasseur ne tire pas.");
            }
            case SUCCESSEUR -> {
                Morts.expirer(p, a, rnd);
                annoncerMaire(true);
            }
            case BOUC -> {
                Morts.expirer(p, a, rnd);
                s.annonce("<gray>Le Bouc Émissaire ne choisit personne : tout le monde votera demain.");
            }
            case TRANCHE -> {
                Morts.expirer(p, a, rnd);
                maireAPasse = true;
                secondTourDemande = true;
                s.annonce("<gray>Le Maire ne tranche pas : second tour entre les ex aequo.");
            }
        }
        finDeDecision(a.qui());
    }

    private void finDeDecision(UUID qui) {
        if (attenteDe(qui) == null && mortsEnAttente.remove(qui) && spectateurs.add(qui)) {
            s.mort(qui);
        }
    }

    private void annoncerMaire(boolean successeur) {
        UUID m = p.maire();
        if (m == null) {
            return;
        }
        s.annonce("<gold>🎖 <white>" + p.nom(m) + "</white> " + (successeur ? "est le nouveau Maire" : "est élu Maire")
                + " : sa voix compte double.");
    }

    private void finirDecisions(long now) {
        for (UUID id : List.copyOf(mortsEnAttente)) {
            mortsEnAttente.remove(id);
            if (spectateurs.add(id)) {
                s.mort(id);
            }
        }
        if (secondTourDemande) {
            secondTourDemande = false;
            entrerVote(Etape.SECOND_TOUR, now);
            return;
        }
        if (verifierVictoire(now)) {
            return;
        }
        switch (suite) {
            case TOMBEE -> tombee(now);
            case ELECTION -> entrerElection(now);
            default -> entrerDebat(now);
        }
    }

    private Etape suiteDuJour() {
        return p.options().maire() && p.maire() == null && !electionFaite ? Etape.ELECTION : Etape.DEBAT;
    }

    // ── le jour ──

    private void entrerElection(long now) {
        electionFaite = true;
        entrer(Etape.ELECTION, now, r.electionSec() * 1000L);
        p.scrutin(new Scrutin(Scrutin.Type.MAIRE, List.of(), 0, false));
        s.son("cloche");
        s.titre("<gold>Élection du Maire", "<gray>Vote dans ton menu");
        s.annonce("<gold>🎖 Élection du Maire</gold> <gray>: présente-toi, puis vote dans ton menu. Sa voix comptera"
                + " double.");
        for (UUID id : presentsVivants()) {
            s.ouvrir(id);
        }
    }

    private void elire(long now) {
        Scrutin sc = p.scrutin();
        Vote.elireMaire(p, sc == null ? Map.of() : sc.votes(), presentsVivants(), rnd);
        p.scrutin(null);
        annoncerMaire(false);
        entrerDebat(now);
    }

    private void entrerDebat(long now) {
        entrer(Etape.DEBAT, now, r.debatSec() * 1000L);
        prets.clear();
        pretsAnnonces = false;
        s.son("cloche");
        s.titre("<yellow>Débat", "<gray>" + duree(r.debatSec()) + " pour démasquer les loups");
        s.annonce("<yellow>💬 Débat</yellow> <gray>: " + duree(r.debatSec()) + " pour trouver les loups. Quand tu es prêt"
                + " à voter, dis-le dans ton menu.");
    }

    private void entrerVote(Etape e, long now) {
        if (e == Etape.SECOND_TOUR) {
            secondTourFait = true;
            entrer(e, now, r.secondTourSec() * 1000L);
            p.scrutin(new Scrutin(Scrutin.Type.SECOND_TOUR, exaequo, 0, maireAPasse));
            List<String> noms = new ArrayList<>();
            for (UUID id : exaequo) {
                noms.add(p.nom(id));
            }
            s.titre("<gold>Second tour", "<gray>" + Classement.liste(noms));
            s.annonce("<gold>⚖ Second tour</gold> <gray>entre <white>" + Classement.liste(noms) + "</white> : vote vite !");
        } else {
            entrer(e, now, r.voteSec() * 1000L);
            p.scrutin(new Scrutin(Scrutin.Type.VILLAGE, List.of(), 0, false));
            s.son("cloche");
            s.titre("<gold>Vote du village", "<gray>Qui est un loup ?");
            s.annonce("<gold>🗳 Vote du village</gold> <gray>: désigne celui que tu crois loup (ou vote blanc).");
            if (p.votantsAutorises() != null) {
                List<String> noms = new ArrayList<>();
                for (UUID id : p.votantsAutorises()) {
                    noms.add(p.nom(id));
                }
                s.annonce("<gray>Aujourd'hui, seuls <white>" + Classement.liste(noms) + "</white> votent (choix du Bouc"
                        + " Émissaire).");
            }
        }
        for (UUID id : presentsVivants()) {
            if (Vote.peutVoter(p, id, presentsVivants())) {
                s.ouvrir(id);
            }
        }
    }

    private void verdict(long now) {
        Scrutin sc = p.scrutin();
        List<UUID> presents = presentsVivants();
        Map<UUID, UUID> votes = sc == null ? Map.of() : sc.votes();
        Vote.Resultat res = Vote.compter(p, votes, presents, sc == null || sc.candidats().isEmpty() ? null : sc.candidats());
        if (sc != null) {
            List<String> lignes = sc.lignes(p);
            s.annonce("<gray>Les votes : <white>" + (lignes.isEmpty() ? "aucun" : String.join("<gray>, </gray>", lignes)));
        }
        p.scrutin(null);
        entrer(Etape.VERDICT, now, VERDICT_MS);
        versSecondTour = false;
        switch (res.issue()) {
            case ELIMINE -> {
                p.votantsAutorises(null);
                condamner(res.elimine());
            }
            case PERSONNE -> {
                p.votantsAutorises(null);
                s.titre("<gray>Personne", "<gray>n'est éliminé aujourd'hui");
                s.annonce("<gray>Personne n'est éliminé aujourd'hui.");
            }
            case EGALITE -> {
                exaequo = res.exaequo();
                Vote.Suite suiteEgalite = Vote.apresEgalite(p, secondTourFait, maireAPasse);
                switch (suiteEgalite) {
                    case BOUC -> {
                        p.votantsAutorises(null);
                        s.annonce("<gold>Égalité</gold> <gray>: c'est le Bouc Émissaire qui paie.");
                        morts(Vote.sacrifierBouc(p, jour));
                    }
                    case MAIRE -> {
                        UUID maire = p.maire();
                        if (maire != null) {
                            p.ajouterAttente(fr.leqg.loupgarou.coeur.Attente.Type.TRANCHE, maire, exaequo);
                        }
                    }
                    case SECOND_TOUR -> {
                        s.annonce("<gold>Égalité</gold> <gray>: second tour dans un instant.");
                        versSecondTour = true;
                        fin = now + 3000;
                    }
                    case PERSONNE -> {
                        p.votantsAutorises(null);
                        s.annonce("<gray>Toujours l'égalité : personne n'est éliminé aujourd'hui.");
                    }
                }
            }
        }
    }

    /** Le village élimine ce joueur (l'Idiot du Village est gracié une fois). */
    private void condamner(@Nullable UUID c) {
        if (c == null || !p.vivant(c)) {
            return;
        }
        Vote.Elimination e = Vote.eliminer(p, c, jour);
        if (e.gracie()) {
            s.titre("<gold>" + p.nom(c), "<gray>est l'Idiot du Village : gracié !");
            s.annonce("<gold>Le village a désigné <white>" + p.nom(c) + "</white>… mais c'est l'Idiot du Village !"
                    + " <gray>Gracié, sa carte est retournée : il ne votera plus.");
            return;
        }
        Habitant h = p.habitant(c);
        s.titre("<dark_red>" + p.nom(c), "<gray>" + (h == null || h.role() == null ? "" : "était " + h.role().article()));
        morts(e.morts());
    }

    private boolean verifierVictoire(long now) {
        PartieLG.Vainqueur v = Victoire.verifier(p);
        if (v == null) {
            return false;
        }
        finir(v, now);
        return true;
    }

    private void finir(PartieLG.Vainqueur v, long now) {
        p.finir(v);
        entrer(Etape.FIN, now, FIN_MS);
        mortsEnAttente.clear();
        s.son("fin");
        String titre = switch (v) {
            case VILLAGE -> "<green>Le village gagne !";
            case LOUPS -> "<red>Les loups gagnent !";
            case AMOUREUX -> "<light_purple>Les amoureux gagnent !";
            case PERSONNE -> "<gray>Personne ne gagne";
            case MAUDIT -> "<dark_purple>Le village est maudit";
            case ARRET -> "<gray>Partie arrêtée";
        };
        s.titre(titre, "");
        if (v != PartieLG.Vainqueur.ARRET) {
            s.annonce("<gold>🐺 " + titre.replaceAll("<[^>]+>", "") + "</gold> <gray>Les rôles :");
            for (UUID id : ordre) {
                Habitant h = p.habitant(id);
                if (h == null || h.role() == null) {
                    continue;
                }
                String coeur = id.equals(p.amoureux1()) || id.equals(p.amoureux2()) ? " 💘" : "";
                String maire = id.equals(p.maire()) ? " 🎖" : "";
                s.annonce("<gray> • <white>" + h.nom() + "</white> : " + (h.role().camp() == Camp.LOUPS ? "<red>" : "<green>")
                        + h.role().nom() + "</" + (h.role().camp() == Camp.LOUPS ? "red" : "green") + ">" + coeur + maire
                        + (h.vivant() ? "" : " <dark_gray>(mort)"));
            }
        }
    }

    /** La partie a été arrêtée de l'extérieur (temps écoulé…). */
    public void arreter(PartieLG.Vainqueur v, long now) {
        if (etape != Etape.FIN) {
            finir(v, now);
        }
    }

    /** Le résultat pour les mini-jeux (les joueurs du camp gagnant, morts compris). */
    public Classement.Resultat resultat() {
        PartieLG.Vainqueur v = p.vainqueur();
        if (v == null) {
            return Classement.Resultat.aucun();
        }
        List<String> gagnants = new ArrayList<>();
        switch (v) {
            case AMOUREUX -> {
                gagnants.add(p.nom(p.amoureux1()));
                gagnants.add(p.nom(p.amoureux2()));
                return Classement.Resultat.equipe(gagnants, false, "Les amoureux gagnent !");
            }
            case VILLAGE, LOUPS -> {
                Camp c = v == PartieLG.Vainqueur.VILLAGE ? Camp.VILLAGE : Camp.LOUPS;
                boolean mixte = p.coupleMixte();
                for (UUID id : ordre) {
                    Habitant h = p.habitant(id);
                    if (h == null || h.camp() != c) {
                        continue;
                    }
                    if (mixte && p.amoureuxDe(id) != null) {
                        continue; // un amoureux d'un couple mixte joue pour le couple
                    }
                    gagnants.add(h.nom());
                }
                return Classement.Resultat.equipe(gagnants, false, c == Camp.VILLAGE ? "Le village gagne !"
                        : "Les loups gagnent !");
            }
            case MAUDIT -> {
                return Classement.Resultat.sansGagnant("Le village est maudit : égalité");
            }
            case PERSONNE -> {
                return Classement.Resultat.sansGagnant("Personne ne gagne : tout le village est mort");
            }
            default -> {
                return Classement.Resultat.aucun();
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Actions des joueurs (null : prise ; sinon pourquoi c'est refusé)
    // ════════════════════════════════════════════════════════════

    public @Nullable String voterMode(UUID id, Mode m, long now) {
        if (etape != Etape.CHOIX_DU_MODE || p.habitant(id) == null) {
            return "Le mode est déjà choisi.";
        }
        if (m == Mode.PERSO) {
            return "Ce mode n'existe pas ici.";
        }
        votesMode.put(id, m);
        return null;
    }

    private @Nullable String cibleVivante(@Nullable UUID cible) {
        return cible == null || !p.vivant(cible) ? "On ne choisit qu'un joueur en vie." : null;
    }

    private void agir(long now) {
        agi = true;
        fin = Math.min(fin, now + APRES_ACTION_MS);
    }

    public @Nullable String cupidon(UUID id, UUID cible, long now) {
        if (action(id) != Action.CUPIDON) {
            return "Ce n'est pas ton tour.";
        }
        String err = cibleVivante(cible);
        if (err != null) {
            return err;
        }
        if (!cupidon.remove(cible)) {
            cupidon.add(cible);
        }
        if (cupidon.size() == 2) {
            lier(cupidon.get(0), cupidon.get(1));
            s.prive(id, "<light_purple>Ta flèche est partie : <white>" + p.nom(cupidon.get(0)) + "</white> et <white>"
                    + p.nom(cupidon.get(1)) + "</white> sont amoureux.");
            agir(now);
        }
        return null;
    }

    public @Nullable String voyante(UUID id, UUID cible, long now) {
        if (action(id) != Action.VOYANTE) {
            return "Ce n'est pas ton tour.";
        }
        String err = cibleVivante(cible);
        if (err != null) {
            return err;
        }
        if (cible.equals(id)) {
            return "Tu te connais déjà.";
        }
        Habitant h = p.habitant(cible);
        if (h == null || h.role() == null) {
            return "Joueur inconnu.";
        }
        String vu = p.options().voyanteVoitRole() ? "est <white>" + h.role().article() + "</white>"
                : "est " + TextesRond.camp(h.role().camp());
        s.prive(id, "<aqua>🔮 <white>" + h.nom() + "</white> " + vu + ".");
        s.titrePrive(id, "<aqua>" + h.nom(), "<gray>" + vu.replaceAll("<[^>]+>", ""));
        agir(now);
        return null;
    }

    public @Nullable String salvateur(UUID id, UUID cible, long now) {
        if (action(id) != Action.SALVATEUR) {
            return "Ce n'est pas ton tour.";
        }
        String err = cibleVivante(cible);
        if (err != null) {
            return err;
        }
        Habitant sv = p.habitant(id);
        if (sv != null && cible.equals(sv.derniereProtection())) {
            return "Pas la même personne deux nuits de suite.";
        }
        p.nuit().proteger(cible);
        s.prive(id, "<yellow>🛡 Tu protèges <white>" + p.nom(cible) + "</white> cette nuit.");
        agir(now);
        return null;
    }

    public @Nullable String loup(UUID id, UUID cible, long now) {
        if (action(id) != Action.LOUPS) {
            return "Ce n'est pas ton tour.";
        }
        String err = cibleVivante(cible);
        if (err != null) {
            return err;
        }
        Habitant h = p.habitant(cible);
        if (h != null && h.estLoup()) {
            return "On ne dévore pas un autre loup.";
        }
        votesLoups.put(id, cible);
        for (Habitant l : p.loups()) {
            if (l.vivant()) {
                s.prive(l.id(), "<red>🐺 <white>" + p.nom(id) + "</white> veut dévorer <white>" + p.nom(cible) + "</white>.");
            }
        }
        // tous les loups vivants d'accord : on passe à la suite
        Set<UUID> cibles = new HashSet<>();
        int vivants = 0;
        for (Habitant l : p.loups()) {
            if (l.vivant()) {
                vivants++;
                UUID c = votesLoups.get(l.id());
                cibles.add(c);
            }
        }
        if (vivants > 0 && cibles.size() == 1 && !cibles.contains(null)) {
            fin = Math.min(fin, now + APRES_ACTION_MS);
        }
        return null;
    }

    /** La Petite Fille épie les loups : parfois un nom, parfois rien, parfois repérée (elle devient leur victime). */
    public @Nullable String espionner(UUID id, long now) {
        if (action(id) != Action.PETITE_FILLE) {
            return "Ce n'est pas le moment.";
        }
        espionne = true;
        double h = rnd.nextDouble();
        List<Habitant> loups = new ArrayList<>();
        for (Habitant l : p.loups()) {
            if (l.vivant()) {
                loups.add(l);
            }
        }
        if (h < PF_REPEREE) {
            p.nuit().prendrePetiteFille(id);
            s.prive(id, "<red>Les loups t'ont repérée ! Ils changent de proie…");
            for (Habitant l : loups) {
                s.prive(l.id(), "<red>🐺 La Petite Fille vous espionnait : c'est <white>" + p.nom(id) + "</white>. Elle"
                        + " sera votre victime cette nuit.");
            }
        } else if (h < PF_REPEREE + PF_NOM && !loups.isEmpty()) {
            Habitant l = loups.get(rnd.nextInt(loups.size()));
            s.prive(id, "<light_purple>👀 Entre deux doigts, tu as vu <white>" + l.nom() + "</white> : c'est un loup !");
        } else {
            s.prive(id, "<light_purple>👀 Tu n'as rien vu de clair cette fois.");
        }
        return null;
    }

    public @Nullable String sauver(UUID id, long now) {
        if (action(id) != Action.SORCIERE) {
            return "Ce n'est pas ton tour.";
        }
        Habitant so = p.habitant(id);
        UUID v = victime();
        if (so == null || !so.potionVie()) {
            return "Tu n'as plus de potion de vie.";
        }
        if (v == null) {
            return "Personne à sauver cette nuit.";
        }
        p.nuit().soigner(true);
        s.prive(id, "<dark_green>🧪 Tu sauves <white>" + p.nom(v) + "</white>.");
        agir(now);
        return null;
    }

    public @Nullable String empoisonner(UUID id, UUID cible, long now) {
        if (action(id) != Action.SORCIERE) {
            return "Ce n'est pas ton tour.";
        }
        Habitant so = p.habitant(id);
        if (so == null || !so.potionMort()) {
            return "Tu n'as plus de potion de mort.";
        }
        String err = cibleVivante(cible);
        if (err != null) {
            return err;
        }
        if (cible.equals(id)) {
            return "Pas toi !";
        }
        p.nuit().empoisonner(cible);
        s.prive(id, "<dark_green>☠ Tu empoisonnes <white>" + p.nom(cible) + "</white>.");
        agir(now);
        return null;
    }

    /** La Sorcière ne fait rien cette nuit. */
    public @Nullable String rien(UUID id, long now) {
        if (action(id) != Action.SORCIERE) {
            return "Ce n'est pas ton tour.";
        }
        s.prive(id, "<dark_green>Tu gardes tes potions.");
        agir(now);
        return null;
    }

    /** Une décision (tir du Chasseur, successeur, Maire qui tranche) : un joueur choisi. */
    public @Nullable String decider(UUID id, UUID cible, long now) {
        Attente a = attenteDe(id);
        if (etape != Etape.DECISIONS || a == null || a.type() == Attente.Type.BOUC) {
            return "Tu n'as rien à décider.";
        }
        if (!a.choix().contains(cible) || !p.vivant(cible)) {
            return "On ne choisit qu'un joueur en vie.";
        }
        delais.remove(a.numero());
        switch (a.type()) {
            case CHASSEUR -> {
                List<Mort> m = Morts.decider(p, a, cible, rnd, jour);
                s.titre("<gold>🏹 Le Chasseur tire", "<gray>sur " + p.nom(cible));
                morts(m);
            }
            case SUCCESSEUR -> {
                Morts.decider(p, a, cible, rnd, jour);
                annoncerMaire(true);
            }
            case TRANCHE -> {
                p.retirerAttente(a);
                p.votantsAutorises(null);
                s.annonce("<gold>⚖ Le Maire tranche : <white>" + p.nom(cible) + "</white>.");
                condamner(cible);
            }
            default -> {
            }
        }
        finDeDecision(id);
        return null;
    }

    /** Le joueur renonce à sa décision (le Chasseur ne tire pas, le Maire ne tranche pas…). */
    public @Nullable String passer(UUID id, long now) {
        Attente a = attenteDe(id);
        if (etape != Etape.DECISIONS || a == null) {
            return "Tu n'as rien à décider.";
        }
        expirer(a, now);
        return null;
    }

    /** Le Bouc Émissaire coche ou décoche un futur votant. */
    public @Nullable String boucCocher(UUID id, UUID cible, long now) {
        Attente a = attenteDe(id);
        if (etape != Etape.DECISIONS || a == null || a.type() != Attente.Type.BOUC) {
            return "Tu n'as rien à décider.";
        }
        if (!a.choix().contains(cible) || !p.vivant(cible)) {
            return "On ne choisit qu'un joueur en vie.";
        }
        if (!boucChoix.remove(cible)) {
            boucChoix.add(cible);
        }
        return null;
    }

    public @Nullable String boucValider(UUID id, long now) {
        Attente a = attenteDe(id);
        if (etape != Etape.DECISIONS || a == null || a.type() != Attente.Type.BOUC) {
            return "Tu n'as rien à décider.";
        }
        delais.remove(a.numero());
        Morts.deciderBouc(p, a, boucChoix);
        Set<UUID> v = p.votantsAutorises();
        if (v == null) {
            s.annonce("<gray>Le Bouc Émissaire ne choisit personne : tout le monde votera demain.");
        } else {
            List<String> noms = new ArrayList<>();
            for (UUID x : v) {
                noms.add(p.nom(x));
            }
            s.annonce("<gold>🐐</gold> <gray>Demain, seuls <white>" + Classement.liste(noms) + "</white> voteront.");
        }
        boucChoix.clear();
        finDeDecision(id);
        return null;
    }

    /** Un vote (élection, vote du village, second tour) ; {@link Vote#BLANC} pour un vote blanc. */
    public @Nullable String voter(UUID id, UUID cible, long now) {
        Scrutin sc = p.scrutin();
        if (sc == null || (etape != Etape.ELECTION && etape != Etape.VOTE && etape != Etape.SECOND_TOUR)) {
            return "Pas de vote en ce moment.";
        }
        if (etape != Etape.ELECTION && action(id) != Action.VOTE) {
            return "Tu ne votes pas aujourd'hui.";
        }
        String err = sc.voter(p, id, cible);
        if (err != null) {
            return err;
        }
        // tout le monde a voté : on clôt bientôt
        int attendus = 0;
        int faits = 0;
        for (UUID v : presentsVivants()) {
            boolean peut = etape == Etape.ELECTION ? p.habitant(v) != null && p.habitant(v).peutVoter()
                    : Vote.peutVoter(p, v, presentsVivants());
            if (peut) {
                attendus++;
                if (sc.votes().containsKey(v)) {
                    faits++;
                }
            }
        }
        if (attendus > 0 && faits >= attendus) {
            fin = Math.min(fin, now + 2000);
        }
        return null;
    }

    /** Le joueur est prêt à voter : quand plus de la moitié des vivants le sont, le débat s'achève. */
    public @Nullable String pret(UUID id, long now) {
        if (action(id) != Action.DEBAT) {
            return "Pas de débat en ce moment.";
        }
        if (!prets.remove(id)) {
            prets.add(id);
        }
        int vivants = presentsVivants().size();
        if (!pretsAnnonces && prets.size() * 2 > vivants) {
            pretsAnnonces = true;
            fin = Math.min(fin, now + PRETS_MS);
            s.annonce("<yellow>Le village est prêt : on vote dans quelques secondes.");
        }
        return null;
    }

    /** Un joueur quitte la partie (déconnexion, /survie) : il meurt dans le jeu, ses décisions tombent. */
    public void abandon(UUID id, long now) {
        Habitant h = p.habitant(id);
        if (h == null || etape == Etape.FIN) {
            return;
        }
        votesMode.remove(id);
        if (!commence || etape == Etape.CHOIX_DU_MODE) {
            return; // pas encore de carte : il ne sera pas servi
        }
        if (h.vivant()) {
            morts(Morts.tuer(p, List.of(new Mort(id, Cause.ABANDON)), jour()));
        }
        cupidon.remove(id);
        boucChoix.remove(id);
        Attente a;
        while ((a = attenteDe(id)) != null) {
            expirer(a, now);
        }
        mortsEnAttente.remove(id);
        spectateurs.add(id);
        if (etape == Etape.DECISIONS && p.attentes().isEmpty()) {
            finirDecisions(now);
        }
    }

    private static String duree(int secondes) {
        if (secondes % 60 == 0) {
            return TextUtil.count(secondes / 60, "minute", "minutes");
        }
        if (secondes < 60) {
            return TextUtil.count(secondes, "seconde", "secondes");
        }
        return secondes / 60 + " min " + String.format("%02d", secondes % 60);
    }
}
