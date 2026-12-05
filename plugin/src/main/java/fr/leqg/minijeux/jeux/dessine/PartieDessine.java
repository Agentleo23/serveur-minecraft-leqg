package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.social.SallesJeu;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Dessine et devine (thread principal). Le cadre s'occupe de l'arène, du compte à rebours, des
 * spectateurs et de la fin ; ici : l'ordre des dessinateurs, le choix du mot, le pinceau (le tableau suit le regard du
 * dessinateur à chaque tick), les propositions dans le chat (le mot n'est jamais montré à qui cherche encore), les
 * indices, les points, le vocal (le dessinateur et ceux qui ont trouvé entendent les autres, pas l'inverse), le podium.
 * Règle d'or : on ne touche un joueur que si la partie le voit dans son arène ({@link Partie#dansLArene}).
 */
final class PartieDessine extends Jeu {

    enum Phase { ATTENTE, CHOIX, DESSIN, REVELATION, FINIE }

    /** Le client répète le clic droit gardé tous les 4 ticks : le pinceau peint tant qu'un clic date de moins que ça. */
    static final long PINCEAU_MS = 260;
    static final long REVELATION_MS = 6_000;
    /** Tout le monde a trouvé : on laisse admirer le dessin un instant. */
    static final long TOUS_TROUVE_MS = 1_500;
    static final long CONFIRMER_EFFACER_MS = 3_000;
    /** Le titre « Trouvé ! » et celui de la révélation restent peu : on revoit vite le dessin. */
    static final int TITRE_TICKS = 30;
    /** Au tableau de droite pendant un dessin : 5 joueurs au plus, noms coupés à 10 caractères (il cache le dessin). */
    static final int TABLEAU_JOUEURS = 5;
    static final int TABLEAU_NOM = 10;

    private final ReglagesDessine reglages;
    private final PlanDessine carte;
    private final Planche planche = new Planche(PlanDessine.LARGEUR, PlanDessine.HAUTEUR);
    private final String prefixe;
    private final SplittableRandom hasard;

    private Phase phase = Phase.ATTENTE;
    private boolean solo;
    private long debut = -1;
    private long phaseDebut;
    private long phaseFin;
    /** L'ordre de passage (un tour = chacun une fois). */
    private final List<UUID> ordre = new ArrayList<>();
    private int tours = 1;
    /** Le prochain dessin dans la suite (tour * ordre.size() + rang). */
    private int index;
    private int dessinsFaits;
    private @Nullable UUID dessinateur;
    private List<Mots.Mot> propositions = List.of();
    private @Nullable Mots.Mot mot;
    private final Set<String> dejaJoues = new HashSet<>();
    private final LinkedHashSet<UUID> trouveurs = new LinkedHashSet<>();
    /** Les spectateurs (pas des joueurs de la partie) qui ont trouvé le mot de ce dessin : ils ne parlent qu'à ceux qui savent. */
    private final Set<UUID> spectateursSachants = new HashSet<>();
    private final Map<UUID, Integer> gainsDuDessin = new HashMap<>();
    private TreeSet<Integer> devoilees = new TreeSet<>();

    private final Map<UUID, Integer> points = new HashMap<>();
    private final Map<UUID, Integer> motsTrouves = new HashMap<>();
    private final Map<UUID, Integer> premiers = new HashMap<>();
    private final Map<UUID, Integer> dessinsDevines = new HashMap<>();
    private final Map<UUID, Integer> dessins = new HashMap<>();

    // le pinceau
    private Couleur couleur = Couleur.NOIR;
    private int taille = 1;
    private long peintJusqua;
    private boolean gomme;
    private double @Nullable [] dernier;
    private long confirmerEffacer;
    private long dernierPot;
    private long derniereAnnulation;
    /** La ligne droite : son point de départ (cases du tableau), posé par un premier clic accroupi. */
    private double @Nullable [] debutLigne;
    /** Le dernier clic accroupi (le client répète le clic gardé : un seul point par appui). */
    private long dernierClicLigne;
    /** Après un changement de couleur à la molette : le nom de l'objet s'affiche au-dessus de la barre ; on se tait. */
    private long barreMuetteJusqua;
    private @Nullable BukkitTask pinceau;

    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();
    private final BossBar barre = BossBar.bossBar(Msg.mm("<gold>Dessine et devine"), 1f, BossBar.Color.YELLOW,
            BossBar.Overlay.PROGRESS);
    /** Le chat d'un dessin, écrit dans le journal du serveur à la fin du dessin (il contient le mot). */
    private final List<String> journal = new ArrayList<>();
    private Classement.@Nullable Resultat resultat;
    /** La partie s'est arrêtée parce que les autres sont partis : le dernier gagne, sans « meilleur artiste ». */
    private boolean forfait;
    private final List<Block> podium = new ArrayList<>();

    PartieDessine(Partie partie, ReglagesDessine reglages, PlanDessine carte) {
        super(partie);
        this.reglages = reglages;
        this.carte = carte;
        this.prefixe = "dessine:" + partie.id() + "/";
        this.hasard = new SplittableRandom(partie.graine() ^ 0xD3551AEL);
    }

    private @Nullable LeqgPlugin leqg() {
        return partie.cadre().plugin() instanceof LeqgPlugin l ? l : null;
    }

    private boolean present(UUID id) {
        Participant p = partie.participant(id);
        if (p == null || p.statut() == Participant.Statut.PARTI) {
            return false;
        }
        Player pl = Bukkit.getPlayer(id);
        return pl != null && partie.dansLArene(pl);
    }

    private List<Participant> presents() {
        List<Participant> out = new ArrayList<>();
        for (Participant p : partie.participants()) {
            if (p.statut() != Participant.Statut.PARTI) {
                out.add(p);
            }
        }
        return out;
    }

    private boolean estDessinateur(Player p) {
        return p.getUniqueId().equals(dessinateur);
    }

    /** Il connaît le mot : le dessinateur, ou un joueur qui l'a trouvé. */
    private boolean saitLeMot(UUID id) {
        return phase == Phase.DESSIN && (id.equals(dessinateur) || trouveurs.contains(id));
    }

    private String nom(UUID id) {
        Participant p = partie.participant(id);
        return p == null ? "?" : p.nom();
    }

    private static String esc(String s) {
        return Msg.mini().escapeTags(s);
    }

    Couleur couleurDe() {
        return couleur;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation, départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(carte.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            w.setGameRule(org.bukkit.GameRules.LOCATOR_BAR, false);
        }
    }

    @Override
    public void demarrer() {
        debut = System.currentTimeMillis();
        List<Participant> ps = presents();
        solo = ps.size() <= 1;
        ps.sort((a, b) -> Integer.compare(a.numero(), b.numero()));
        for (Participant p : ps) {
            ordre.add(p.id());
            points.put(p.id(), 0);
        }
        Collections.shuffle(ordre, new java.util.Random(partie.graine()));
        tours = solo ? 1 : reglages.toursPour(ordre.size());
        pinceau = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::peindre, 1L, 1L);
        for (Player p : partie.joueursDansLArene()) {
            if (!partie.cadre().tempsDuMonde() && heureVue.add(p.getUniqueId())) {
                p.setPlayerTime(carte.heure(), false);
            }
        }
        String nom = "<gold>Dessine et devine</gold> <gray>: ";
        if (solo) {
            annoncer(nom + "entraînement dans <aqua>" + carte.carte().nom() + "</aqua>. Dessine ce que tu veux au"
                    + " tableau (une idée t'est proposée). " + TextUtil.count(ReglagesDessine.ENTRAINEMENT_MINUTES,
                    "minute", "minutes") + " au plus : <white>/qg quitter</white> pour arrêter.");
            if (!ordre.isEmpty()) {
                dessinateur = ordre.getFirst();
                Mots.Mot idee = reglages.mots().proposer(hasard, dejaJoues).get(1);
                commencerDessin(idee);
                phaseFin = debut + ReglagesDessine.ENTRAINEMENT_MINUTES * 60_000L;
            }
        } else {
            annoncer(nom + "chacun son tour dessine un mot au tableau, les autres le devinent dans le chat. Plus tu"
                    + " trouves vite, plus tu marques ; le dessinateur marque pour chaque joueur qui trouve. "
                    + (tours > 1 ? "Chacun dessine " + TextUtil.count(tours, "fois", "fois") + "." : "Chacun dessine une"
                    + " fois."));
            annoncer("<gray>Le dessinateur garde le clic droit pour peindre ; il ne peut rien écrire d'autre que de"
                    + " petites réactions. Ce que tu écris ne s'affiche pas si c'est le mot : « <green>X a trouvé !</green> »");
            prochainDessin();
        }
        afficher(debut);
    }

    // ════════════════════════════════════════════════════════════
    //  Les dessins
    // ════════════════════════════════════════════════════════════

    private int totalDessins() {
        return tours * Math.max(1, ordre.size());
    }

    private void prochainDessin() {
        trouveurs.clear();
        spectateursSachants.clear();
        gainsDuDessin.clear();
        devoilees = new TreeSet<>();
        mot = null;
        while (index < totalDessins()) {
            UUID u = ordre.get(index % ordre.size());
            index++;
            if (present(u)) {
                commencerChoix(u);
                return;
            }
        }
        terminer();
    }

    private int tourActuel() {
        return Math.min(tours, Math.max(1, (index - 1) / Math.max(1, ordre.size()) + 1));
    }

    private void commencerChoix(UUID u) {
        long now = System.currentTimeMillis();
        phase = Phase.CHOIX;
        dessinateur = u;
        phaseDebut = now;
        phaseFin = now + reglages.choixSec() * 1000L;
        propositions = reglages.mots().proposer(hasard, dejaJoues);
        appliquer(planche.neuf());
        Player p = Bukkit.getPlayer(u);
        if (p == null) {
            return;
        }
        p.getInventory().clear();
        p.getInventory().setItem(0, Outils.objet(Material.WRITABLE_BOOK, Outils.Outil.MOT, "<gold>Choisir mon mot",
                List.of("<gray>Clic droit : les trois mots."), 1));
        p.getInventory().setHeldItemSlot(0);
        aLaScene(p);
        p.openInventory(new MenuDessine(this, MenuDessine.Sorte.MOTS, propositions).getInventory());
        envoyerChoix(p);
        String n = esc(nom(u));
        for (Player x : partie.joueursDansLArene()) {
            if (x.equals(p)) {
                partie.cadre().msg().title(x, "<gold>À toi de dessiner !", "<gray>Choisis ton mot", 0, 40, 10);
                x.playSound(x.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
            } else {
                partie.cadre().msg().title(x, "<white>" + n + " <gray>dessine", "<gray>Il choisit son mot…", 0, 30, 10);
            }
        }
        annoncer("<gold>✎</gold> <gray>Dessin " + (dessinsFaits + 1) + " sur " + totalDessins() + " : c'est à <white>" + n
                + "</white> de dessiner.");
    }

    /**
     * Les trois mots aussi dans le chat du dessinateur, cliquables (le menu cache les mots dans les bulles d'aide).
     * Un clic ne vaut que pour ce choix-ci : {@link #index} change à chaque dessin.
     */
    private void envoyerChoix(Player p) {
        int choix = index;
        Component l = Msg.mm("<gold>✎ Choisis ton mot</gold> <gray>(clique) :");
        for (Mots.Mot m : propositions) {
            Component bouton = Msg.mm(" <dark_gray>[</dark_gray><" + m.difficulte().balise() + ">" + m.difficulte().nom()
                    + "</" + m.difficulte().balise() + "><dark_gray>]</dark_gray> <white><bold><m></bold></white>",
                    Msg.p("m", m.texte()))
                    .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Msg.mm("<gray>"
                            + m.difficulte().nom() + " · " + Devinette.longueur(m.texte()) + "<newline><gray>Jusqu'à <white>"
                            + Points.premier(m.difficulte()) + " points</white> pour le premier qui trouve<newline><yellow>Clic :"
                            + " je dessine ce mot")))
                    .clickEvent(net.kyori.adventure.text.event.ClickEvent.callback(a -> {
                        if (a instanceof Player pl && index == choix) {
                            choisir(pl, m);
                        }
                    }, o -> o.uses(1).lifetime(java.time.Duration.ofSeconds(Math.max(5, reglages.choixSec() + 5)))));
            l = l.append(bouton);
        }
        p.sendMessage(l);
    }

    /** Le dessinateur a choisi (depuis le menu ou le chat). */
    void choisir(Player p, Mots.Mot m) {
        if (phase != Phase.CHOIX || !estDessinateur(p) || !partie.dansLArene(p) || !propositions.contains(m)) {
            return;
        }
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuDessine) {
            p.closeInventory();
        }
        commencerDessin(m);
    }

    private void commencerDessin(Mots.Mot m) {
        long now = System.currentTimeMillis();
        phase = Phase.DESSIN;
        mot = m;
        dejaJoues.add(Devinette.forme(m.texte()));
        phaseDebut = now;
        phaseFin = now + reglages.dessinSec() * 1000L;
        couleur = Couleur.NOIR;
        taille = 1;
        peintJusqua = 0;
        dernier = null;
        gomme = false;
        debutLigne = null;
        barreMuetteJusqua = 0;
        appliquer(planche.neuf());
        UUID u = dessinateur;
        Player p = u == null ? null : Bukkit.getPlayer(u);
        if (p != null && partie.dansLArene(p)) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuDessine) {
                p.closeInventory();
            }
            Outils.donner(p, couleur, taille, solo ? null : m.texte());
            aLaScene(p);
            if (solo) {
                partie.cadre().msg().title(p, "<gold>Dessine !", "<gray>Une idée : <white>" + esc(m.texte()), 0, 50, 10);
            } else {
                partie.cadre().msg().title(p, "<gold>Dessine !", "<white>" + esc(m.texte()), 0, 50, 10);
                partie.cadre().msg().send(p, "<gray>Ton mot : <gold>" + esc(m.texte()) + "</gold> (" + m.difficulte().nom()
                        .toLowerCase(java.util.Locale.ROOT) + "). Vise le tableau et garde le clic droit ; accroupi,"
                        + " deux clics font une ligne droite.");
            }
        }
        if (!solo) {
            String n = u == null ? "?" : esc(nom(u));
            String l = Devinette.longueur(m.texte());
            for (Player x : partie.joueursDansLArene()) {
                if (!x.getUniqueId().equals(u)) {
                    partie.cadre().msg().title(x, "<yellow>Devine !", "<gray>" + l, 0, 40, 10);
                    x.playSound(x.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.2f);
                }
            }
            annoncer("<gold>✎</gold> <white>" + n + "</white> <gray>dessine : <white>" + Devinette.masque(m.texte(),
                    Set.of()) + "</white> <gray>(" + l + "). Écris tes idées dans le chat !");
        }
    }

    private void aLaScene(Player p) {
        PlanArene.Point d = carte.dessinateur();
        p.teleport(new Location(partie.world(), d.x(), d.y(), d.z(), d.yaw(), d.pitch()));
    }

    private void aSaPlace(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        PlanArene.Point d = carte.place(part == null ? 0 : part.numero());
        p.teleport(new Location(partie.world(), d.x(), d.y(), d.z(), d.yaw(), d.pitch()));
    }

    /** Fin du dessin : le temps est écoulé, tout le monde a trouvé, ou le dessinateur est parti. */
    private void finDessin(@Nullable String raison) {
        if (phase != Phase.DESSIN || mot == null) {
            return;
        }
        planche.finir();
        long now = System.currentTimeMillis();
        Mots.Mot m = mot;
        UUID u = dessinateur;
        int n = trouveurs.size();
        dessinsFaits++;
        String texteGain = "";
        if (u != null && !solo) {
            dessins.merge(u, 1, Integer::sum);
            int g = present(u) ? Points.dessinateur(n, m.difficulte()) : 0;
            if (g > 0) {
                points.merge(u, g, Integer::sum);
                dessinsDevines.merge(u, 1, Integer::sum);
                texteGain = " <white>" + esc(nom(u)) + "</white> <gray>gagne <gold>+" + g + "</gold> pour son dessin.";
            }
        }
        phase = Phase.REVELATION;
        phaseDebut = now;
        phaseFin = now + REVELATION_MS;
        peintJusqua = 0;
        dernier = null;
        debutLigne = null;
        Player p = u == null ? null : Bukkit.getPlayer(u);
        if (p != null && partie.dansLArene(p) && partie.participant(u) != null) {
            p.getInventory().clear();
            if (!solo) {
                aSaPlace(p);
            }
        }
        if (solo) {
            return;
        }
        String leMot = "<gold>" + esc(m.texte()) + "</gold>";
        if (raison != null) {
            annoncer("<gray>" + raison);
        }
        if (n == 0) {
            annoncer("<gray>Personne n'a trouvé : le mot était " + leMot + "." + texteGain);
        } else {
            List<String> l = new ArrayList<>();
            for (UUID t : trouveurs) {
                l.add("<white>" + esc(nom(t)) + "</white> <gold>+" + gainsDuDessin.getOrDefault(t, 0) + "</gold>");
            }
            annoncer("<gray>Le mot était " + leMot + ". Trouvé par " + String.join("<gray>, ", l) + "<gray>." + texteGain);
        }
        for (Player x : partie.joueursDansLArene()) {
            partie.cadre().msg().title(x, "<gold><bold>" + esc(m.texte()), "<dark_gray>Le mot était…", 0, TITRE_TICKS, 8);
            x.playSound(x.getLocation(), n == 0 ? Sound.BLOCK_NOTE_BLOCK_BASS : Sound.ENTITY_PLAYER_LEVELUP, 0.6f,
                    n == 0 ? 0.7f : 1.2f);
        }
        viderJournal();
    }

    /** Tous les dessins sont faits (ou il ne reste qu'un joueur) : le podium. */
    private void terminer() {
        if (phase == Phase.FINIE) {
            return;
        }
        if (phase == Phase.DESSIN) {
            finDessin(null);
        }
        phase = Phase.FINIE;
        peintJusqua = 0;
        viderJournal();
        List<Points.Ligne> c = classement();
        if (c.isEmpty()) {
            resultat = Classement.Resultat.aucun();
            return;
        }
        int[] places = Points.places(c);
        List<String> gagnants = new ArrayList<>();
        for (int i = 0; i < c.size(); i++) {
            if (places[i] == 1) {
                gagnants.add(c.get(i).nom());
            }
        }
        resultat = new Classement.Resultat(gagnants, gagnants.size() > 1);
        // le classement dans le chat
        annoncer("<gold><bold>Classement</bold></gold>");
        for (int i = 0; i < c.size(); i++) {
            String medaille = switch (places[i]) {
                case 1 -> "<gold>🥇";
                case 2 -> "<gray>🥈";
                case 3 -> "<#cd7f32>🥉";
                default -> "<dark_gray>" + places[i] + ".";
            };
            annoncer(medaille + " <white>" + esc(c.get(i).nom()) + "</white> <gray>· <gold>"
                    + TextUtil.count(c.get(i).points(), "point", "points"));
        }
        poserPodium(c, places);
        // au tableau : un trophée, et le nom du gagnant dessous (ou « BRAVO »)
        appliquer(planche.neuf());
        Couleur[][] coupe = Lettres.trophee();
        appliquer(planche.image(coupe, (PlanDessine.LARGEUR - coupe[0].length) / 2, Lettres.HAUTEUR + 2));
        Couleur[][] texte = Lettres.image(Lettres.texteDeFin(gagnants, PlanDessine.LARGEUR - 2), Couleur.ROUGE,
                Couleur.ORANGE, Couleur.VERT, Couleur.BLEU, Couleur.VIOLET);
        appliquer(planche.image(texte, (PlanDessine.LARGEUR - texte[0].length) / 2, 1));
        feuxDArtifice();
        for (Player x : partie.joueursDansLArene()) {
            x.getInventory().clear();
            x.playSound(x.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1f);
        }
    }

    /** Le classement des joueurs encore là (les points d'un joueur parti ne comptent plus). */
    private List<Points.Ligne> classement() {
        Map<String, Integer> m = new java.util.LinkedHashMap<>();
        for (UUID id : ordre) {
            Participant p = partie.participant(id);
            if (p != null && p.statut() != Participant.Statut.PARTI) {
                m.put(p.nom(), points.getOrDefault(id, 0));
            }
        }
        return Points.classement(m);
    }

    private void poserPodium(List<Points.Ligne> c, int[] places) {
        World w = partie.world();
        Material[] mat = {Material.GOLD_BLOCK, Material.IRON_BLOCK, Material.COPPER_BLOCK};
        int[] hauteurs = {3, 2, 1};
        for (int i = 0; i < 3 && i < carte.podium().size(); i++) {
            PlanArene.Point pt = carte.podium().get(i);
            int x = (int) Math.floor(pt.x());
            int z = (int) Math.floor(pt.z());
            int y0 = (int) Math.floor(pt.y()) - hauteurs[i];
            for (int y = y0; y < y0 + hauteurs[i]; y++) {
                Block b = w.getBlockAt(x, y, z);
                if (b.getType().isAir() || b.getType() == Material.LIGHT) {
                    b.setType(mat[i], false);
                    podium.add(b);
                }
            }
        }
        // une estrade de quartz sous les trois marches, deux bannières de chaque côté
        if (!carte.podium().isEmpty()) {
            PlanArene.Point un = carte.podium().getFirst();
            int y = (int) Math.floor(un.y()) - hauteurs[0];
            int z = (int) Math.floor(un.z());
            int xa = Integer.MAX_VALUE;
            int xb = Integer.MIN_VALUE;
            for (PlanArene.Point pt : carte.podium()) {
                xa = Math.min(xa, (int) Math.floor(pt.x()));
                xb = Math.max(xb, (int) Math.floor(pt.x()));
            }
            for (int x = xa - 2; x <= xb + 2; x++) {
                for (int dz = -1; dz <= 1; dz++) {
                    poserDecor(w.getBlockAt(x, y, z + dz), "minecraft:smooth_quartz_slab[type=bottom,waterlogged=false]");
                }
            }
            String[] couleurs = {"yellow", "orange"};
            for (int k = 0; k < 2; k++) {
                for (int x : new int[]{xa - 3 - k, xb + 3 + k}) {
                    poserDecor(w.getBlockAt(x, y, z), "minecraft:" + couleurs[k] + "_banner[rotation=0]");
                }
            }
        }
        for (int i = 0; i < c.size() && i < 3; i++) {
            Player p = Bukkit.getPlayerExact(c.get(i).nom());
            int marche = Math.min(2, places[i] - 1);
            if (p != null && partie.dansLArene(p) && partie.participant(p.getUniqueId()) != null
                    && p.getGameMode() != GameMode.SPECTATOR) {
                PlanArene.Point pt = carte.podium().get(Math.min(marche, carte.podium().size() - 1));
                p.teleport(new Location(w, pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch()));
            }
        }
    }

    /** Un bloc de décor de la fin, seulement là où il n'y a rien. */
    private void poserDecor(Block b, String etat) {
        if (!b.getType().isAir() && b.getType() != Material.LIGHT) {
            return;
        }
        try {
            b.setBlockData(Bukkit.createBlockData(etat), false);
            podium.add(b);
        } catch (IllegalArgumentException e) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Dessine et devine : décor " + etat, e);
        }
    }

    /** Quelques fusées au-dessus du premier, l'une après l'autre (sans dégâts : pas de combat ici). */
    private void feuxDArtifice() {
        if (carte.podium().isEmpty()) {
            return;
        }
        PlanArene.Point un = carte.podium().getFirst();
        for (int k = 0; k < 4; k++) {
            Location at = new Location(partie.world(), un.x() + (k % 2 == 0 ? -2.5 : 2.5), un.y() + 1, un.z() - 1.5);
            int n = k;
            Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> fusee(at, n), 10L + 14L * k);
        }
    }

    private void fusee(Location at, int n) {
        if (partie.nettoyee() || at.getWorld() == null) {
            return;
        }
        try {
            at.getWorld().spawn(at, org.bukkit.entity.Firework.class, fw -> {
                org.bukkit.inventory.meta.FireworkMeta meta = fw.getFireworkMeta();
                org.bukkit.Color[] cs = {org.bukkit.Color.fromRGB(0xffc81e), org.bukkit.Color.fromRGB(0xff5a5a),
                        org.bukkit.Color.fromRGB(0x7fd6ff), org.bukkit.Color.fromRGB(0x9be15d)};
                meta.addEffect(org.bukkit.FireworkEffect.builder()
                        .with(n % 2 == 0 ? org.bukkit.FireworkEffect.Type.BALL_LARGE : org.bukkit.FireworkEffect.Type.STAR)
                        .withColor(cs[n % cs.length], org.bukkit.Color.WHITE).withFade(cs[(n + 1) % cs.length])
                        .trail(true).build());
                meta.setPower(1);
                fw.setFireworkMeta(meta);
                fw.setPersistent(false);
            });
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Dessine et devine : feu d'artifice", t);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La boucle
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        if (debut < 0) {
            return;
        }
        switch (phase) {
            case CHOIX -> {
                if (dessinateur == null || !present(dessinateur)) {
                    annoncer(departDuDessinateur());
                    prochainDessin();
                } else if (now >= phaseFin) {
                    Mots.Mot m = propositions.size() > 1 ? propositions.get(1) : propositions.getFirst();
                    commencerDessin(m);
                }
            }
            case DESSIN -> {
                if (solo) {
                    if (dessinateur == null || !present(dessinateur)) {
                        phase = Phase.FINIE;
                    }
                } else if (dessinateur == null || !present(dessinateur)) {
                    finDessin(departDuDessinateur());
                } else if (now >= phaseFin) {
                    finDessin(null);
                } else if (!trouveurs.isEmpty() && tousOntTrouve() && now - phaseDebut > 500) {
                    if (phaseFin > now + TOUS_TROUVE_MS) {
                        phaseFin = now + TOUS_TROUVE_MS;
                        annoncer("<green>Tout le monde a trouvé !");
                    }
                } else if (reglages.indices() && mot != null) {
                    double part = (double) (now - phaseDebut) / Math.max(1, phaseFin - phaseDebut);
                    TreeSet<Integer> d = Points.indices(mot.texte(), partie.graine() ^ index, part);
                    if (d.size() > devoilees.size()) {
                        devoilees = d;
                        for (Player x : partie.joueursDansLArene()) {
                            if (!saitLeMot(x.getUniqueId())) {
                                x.playSound(x.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.5f, 1.5f);
                            }
                        }
                    }
                }
            }
            case REVELATION -> {
                if (now >= phaseFin) {
                    if (presents().size() < 2) {
                        annoncer("<gray>Il ne reste qu'un joueur : la partie s'arrête.");
                        forfait = true;
                        terminer();
                    } else {
                        prochainDessin();
                    }
                }
            }
            default -> {
            }
        }
        if (!solo && phase != Phase.FINIE && presents().size() < 2) {
            annoncer("<gray>Il ne reste qu'un joueur : la partie s'arrête.");
            forfait = true;
            terminer();
        }
        garderLesPlaces();
        poserSalles();
        afficher(now);
    }

    /** « Le dessinateur est parti : on passe au suivant. », ou seulement « … est parti. » s'il n'y a plus de dessin. */
    private String departDuDessinateur() {
        boolean suite = false;
        for (int k = index; k < totalDessins() && !suite; k++) {
            UUID u = ordre.get(k % ordre.size());
            suite = present(u) && presents().size() >= 2;
        }
        return "<gray>Le dessinateur est parti" + (suite ? " : on passe au suivant." : ".");
    }

    /** Tous ceux qui cherchaient (présents) ont trouvé. */
    private boolean tousOntTrouve() {
        for (Participant p : presents()) {
            if (!p.id().equals(dessinateur) && !trouveurs.contains(p.id()) && present(p.id())) {
                return false;
            }
        }
        return true;
    }

    /** Le dessinateur reste sur la scène, les autres sur les gradins. */
    private void garderLesPlaces() {
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part == null || part.statut() == Participant.Statut.PARTI || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location l = p.getLocation();
            boolean scene = estDessinateur(p) && (phase == Phase.CHOIX || phase == Phase.DESSIN);
            if (phase == Phase.FINIE) {
                continue;
            }
            if (scene) {
                if (!carte.scene().contient(l.getX(), l.getY(), l.getZ())) {
                    aLaScene(p);
                }
            } else if (!carte.gradins().contient(l.getX(), l.getY(), l.getZ())) {
                aSaPlace(p);
            }
        }
    }

    @Override
    public boolean spectateurHorsLimite(Location l) {
        return !carte.salle().contient(l.getX(), l.getY(), l.getZ());
    }

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        // personne ne meurt au Dessine et devine : on revient à sa place
        if (estDessinateur(p) && (phase == Phase.CHOIX || phase == Phase.DESSIN)) {
            aLaScene(p);
        } else {
            aSaPlace(p);
        }
        p.setHealth(Math.max(1, p.getHealth()));
        return true;
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        if (p.statut() == Participant.Statut.PARTI) {
            oublier(p.id());
        }
    }

    /** Retire ce que la partie montre à ce joueur (barre, heure, salon) sans toucher à son état. */
    private void oublier(UUID id) {
        LeqgPlugin l = leqg();
        if (l != null) {
            l.sallesJeu().poser(id, null);
        }
        Player pl = Bukkit.getPlayer(id);
        if (pl != null) {
            pl.hideBossBar(barre);
            if (heureVue.remove(id)) {
                pl.resetPlayerTime();
            }
        }
        barreVue.remove(id);
    }

    // ════════════════════════════════════════════════════════════
    //  Le pinceau (chaque tick)
    // ════════════════════════════════════════════════════════════

    private void peindre() {
        if (partie.nettoyee()) {
            return;
        }
        if (partie.etat() != Cycle.Etat.EN_COURS) {
            // les résultats : le jeu n'a plus de tick, mais celui qui part n'emporte ni la barre ni l'heure
            seulementDansLArene();
            return;
        }
        if (phase != Phase.DESSIN || dessinateur == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Player p = Bukkit.getPlayer(dessinateur);
        if (p == null || !partie.dansLArene(p)) {
            return;
        }
        montrerDebutLigne(p);
        if (now >= peintJusqua) {
            if (planche.enGeste()) {
                planche.finir();
            }
            dernier = null;
            return;
        }
        double[] uv = vise(p);
        if (uv == null) {
            dernier = null;
            return;
        }
        Couleur c = gomme ? Couleur.FOND : couleur;
        List<Planche.Case> cases;
        if (dernier == null) {
            if (!planche.enGeste()) {
                planche.commencer();
            }
            cases = planche.tampon((int) Math.floor(uv[0]), (int) Math.floor(uv[1]), taille, c);
        } else {
            cases = planche.trait(dernier[0], dernier[1], uv[0], uv[1], taille, c);
        }
        appliquer(cases);
        dernier = uv;
    }

    private double @Nullable [] vise(Player p) {
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection();
        return carte.vise(eye.getX(), eye.getY(), eye.getZ(), d.getX(), d.getY(), d.getZ());
    }

    private void appliquer(List<Planche.Case> cases) {
        World w = partie.world();
        for (Planche.Case k : cases) {
            w.getBlockAt(carte.x0() + k.u(), carte.y0() + k.v(), carte.zTableau()).setType(k.couleur().materiau(), false);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case PlayerInteractEvent i -> interagir(p, i);
            case InventoryClickEvent c -> c.setCancelled(true); // les outils restent à leur place
            default -> {
            }
        }
    }

    private void interagir(Player p, PlayerInteractEvent i) {
        i.setUseItemInHand(Event.Result.DENY);
        i.setUseInteractedBlock(Event.Result.DENY);
        i.setCancelled(true);
        if (i.getHand() != EquipmentSlot.HAND || !estDessinateur(p)) {
            return;
        }
        boolean droit = i.getAction() == Action.RIGHT_CLICK_AIR || i.getAction() == Action.RIGHT_CLICK_BLOCK;
        if (!droit) {
            return;
        }
        Outils.Outil o = Outils.de(i.getItem());
        if (phase == Phase.CHOIX) {
            p.openInventory(new MenuDessine(this, MenuDessine.Sorte.MOTS, propositions).getInventory());
            return;
        }
        if (phase != Phase.DESSIN || o == null) {
            return;
        }
        long now = System.currentTimeMillis();
        switch (o) {
            case PINCEAU -> {
                if (p.isSneaking()) {
                    ligneDroite(p, now);
                    return;
                }
                debutLigne = null;
                if (gomme && planche.enGeste()) {
                    planche.finir();
                    dernier = null;
                }
                gomme = false;
                peintJusqua = now + PINCEAU_MS;
            }
            case GOMME -> {
                if (!gomme && planche.enGeste()) {
                    planche.finir();
                    dernier = null;
                }
                gomme = true;
                peintJusqua = now + PINCEAU_MS;
            }
            case TAILLE -> {
                taille = Outils.tailleSuivante(taille);
                p.getInventory().setItem(Outils.Outil.TAILLE.slot, Outils.taille(taille));
                p.getInventory().setItem(Outils.Outil.PINCEAU.slot, Outils.pinceau(couleur, taille));
                partie.cadre().msg().actionBar(p, "<green>Taille du pinceau : <white>" + taille);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.2f + taille * 0.1f);
            }
            case POT -> {
                if (now - dernierPot < 300) {
                    return;
                }
                dernierPot = now;
                double[] uv = vise(p);
                if (uv != null) {
                    planche.finir();
                    List<Planche.Case> k = planche.remplir((int) Math.floor(uv[0]), (int) Math.floor(uv[1]), couleur);
                    planche.finir();
                    appliquer(k);
                    p.playSound(p.getLocation(), Sound.ITEM_BUCKET_EMPTY, 0.5f, 1.2f);
                }
            }
            case PALETTE -> p.openInventory(new MenuDessine(this, MenuDessine.Sorte.PALETTE, List.of()).getInventory());
            case ANNULER -> {
                if (now - derniereAnnulation < 200) {
                    return;
                }
                derniereAnnulation = now;
                planche.finir();
                List<Planche.Case> k = planche.annuler();
                appliquer(k);
                if (k.isEmpty()) {
                    partie.cadre().msg().actionBar(p, "<gray>Rien à annuler.");
                }
            }
            case EFFACER -> {
                if (now - confirmerEffacer < CONFIRMER_EFFACER_MS && now - confirmerEffacer > 250) {
                    confirmerEffacer = 0;
                    planche.finir();
                    appliquer(planche.effacerTout());
                    p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 0.8f);
                    partie.cadre().msg().actionBar(p, "<gray>Tableau effacé (la flèche « Annuler » le remet).");
                } else if (now - confirmerEffacer >= CONFIRMER_EFFACER_MS) {
                    confirmerEffacer = now;
                    partie.cadre().msg().actionBar(p, "<red>Clique encore pour tout effacer.");
                }
            }
            case REACTIONS -> p.openInventory(new MenuDessine(this, MenuDessine.Sorte.REACTIONS, List.of())
                    .getInventory());
            case MOT -> {
                if (mot != null) {
                    partie.cadre().msg().actionBar(p, "<gray>Ton mot : <gold>" + esc(mot.texte()));
                }
            }
        }
    }

    /**
     * La ligne droite (accroupi + clic droit avec le pinceau) : un premier clic pose le début là où l'on vise, un second
     * trace la ligne jusqu'à la fin (un seul geste : « Annuler » la défait d'un coup). Le client répète le clic tant
     * qu'on le garde : un appui ne compte qu'une fois.
     */
    private void ligneDroite(Player p, long now) {
        boolean nouvelAppui = now - dernierClicLigne > PINCEAU_MS;
        dernierClicLigne = now;
        if (!nouvelAppui) {
            return;
        }
        peintJusqua = 0;
        if (planche.enGeste()) {
            planche.finir();
        }
        dernier = null;
        double[] uv = vise(p);
        if (uv == null) {
            partie.cadre().msg().actionBar(p, "<gray>Vise le tableau pour la ligne droite.");
            return;
        }
        if (debutLigne == null) {
            debutLigne = uv;
            barreMuetteJusqua = now + 2_000;
            partie.cadre().msg().actionBar(p, "<aqua>Ligne droite : <white>vise la fin et clique encore</white>"
                    + " <gray>(toujours accroupi)");
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.6f);
            return;
        }
        double[] a = debutLigne;
        debutLigne = null;
        planche.commencer();
        List<Planche.Case> k = planche.trait(a[0], a[1], uv[0], uv[1], taille, gomme ? Couleur.FOND : couleur);
        planche.finir();
        appliquer(k);
        p.playSound(p.getLocation(), Sound.ITEM_DYE_USE, 0.5f, 1.0f);
    }

    /** Le point de départ de la ligne droite brille, tant qu'on n'a pas cliqué la fin. */
    private void montrerDebutLigne(Player p) {
        double[] a = debutLigne;
        if (a == null) {
            return;
        }
        if (!p.isSneaking()) {
            debutLigne = null;
            partie.cadre().msg().actionBar(p, "<gray>Ligne droite annulée.");
            return;
        }
        Location l = new Location(partie.world(), carte.x0() + a[0], carte.y0() + a[1], carte.zTableau() + 1.15);
        p.spawnParticle(org.bukkit.Particle.DUST, l, 3, 0.05, 0.05, 0.0, 0,
                new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(0x00e5ff), 1.6f));
    }

    /** Accroupi, la molette change la couleur du pinceau (l'écouteur annule le changement d'objet). */
    boolean molette(Player p, int de, int vers) {
        if (phase != Phase.DESSIN || !estDessinateur(p) || !p.isSneaking() || !partie.dansLArene(p)
                || de != Outils.Outil.PINCEAU.slot) {
            return false;
        }
        int pas = (vers - de + 9) % 9;
        prendreCouleur(p, couleur.suivante(pas <= 4 ? 1 : -1));
        return true;
    }

    void prendreCouleur(Player p, Couleur c) {
        if (phase != Phase.DESSIN || !estDessinateur(p) || !partie.dansLArene(p)) {
            return;
        }
        gomme = false;
        couleur = c;
        p.getInventory().setItem(Outils.Outil.PINCEAU.slot, Outils.pinceau(couleur, taille));
        if (p.getInventory().getHeldItemSlot() == Outils.Outil.PINCEAU.slot) {
            // le nom du pinceau (« Pinceau · Orange ») s'affiche déjà au-dessus de la barre : la barre d'action se tait
            // un instant pour ne pas le chevaucher
            barreMuetteJusqua = System.currentTimeMillis() + 1_800;
            partie.cadre().msg().actionBar(p, "");
        } else {
            partie.cadre().msg().actionBar(p, "<gray>Couleur : " + c.enCouleur());
        }
        p.playSound(p.getLocation(), Sound.ITEM_DYE_USE, 0.5f, 1.2f);
    }

    /** Une réaction du dessinateur (menu) : à tout le monde. */
    void reagir(Player p, String phrase) {
        if (!estDessinateur(p) || !partie.dansLArene(p) || (phase != Phase.DESSIN && phase != Phase.CHOIX)) {
            return;
        }
        diffuser(ligne("<gold>✎ </gold>", p.getName(), phrase, "<yellow>"), null, p, phrase);
    }

    // ════════════════════════════════════════════════════════════
    //  Le chat
    // ════════════════════════════════════════════════════════════

    private static Component ligne(String avant, String nom, String texte, String couleurTexte) {
        return Msg.mm(avant + "<white><n></white><dark_gray> : </dark_gray>" + couleurTexte + "<m>", Msg.p("n", nom),
                Msg.p("m", texte));
    }

    /**
     * Un message écrit dans l'arène (le chat de l'arène est tout entier dans le salon de la partie). Pendant un dessin :
     * le mot (ou presque) n'est jamais montré à qui cherche encore ; le dessinateur ne peut écrire que de petites
     * réactions ; ceux qui ont trouvé parlent entre eux.
     */
    void ecrire(Player p, String texte) {
        LeqgPlugin l = leqg();
        if (l == null || !partie.dansLArene(p) || partie.nettoyee()) {
            return;
        }
        String t = texte.strip();
        if (t.isEmpty()) {
            return;
        }
        if (l.chat() != null && l.isModuleActive("chat")) {
            t = l.chat().filtrer(p, t, "Dessine et devine");
            if (t == null) {
                return;
            }
        }
        UUID id = p.getUniqueId();
        boolean joueur = partie.participant(id) != null && partie.participant(id).statut() != Participant.Statut.PARTI;
        if (!solo && estDessinateur(p) && (phase == Phase.CHOIX || (phase == Phase.DESSIN && mot != null))) {
            // son tour : rien que de petites réactions (pendant le choix aussi : « chaaat » ou « ⓒⓗⓐⓣ » puis ce mot-là)
            List<Mots.Mot> secrets = phase == Phase.CHOIX ? propositions : List.of(mot);
            if (reactionPermise(t, secrets)) {
                diffuser(ligne("<gold>✎ </gold>", p.getName(), t, "<yellow>"), null, p, t);
            } else {
                partie.cadre().msg().send(p, phase == Phase.CHOIX
                        ? "<red>C'est ton tour : pas de mots, seulement de petites réactions (« ?! », « :) »…)."
                        : "<red>Tu dessines : pas de mots, seulement de petites réactions (« ?! », « :) »…) ou le livre"
                        + " des réactions.");
            }
            return;
        }
        if (phase != Phase.DESSIN || mot == null || solo) {
            diffuser(ligne(estDessinateur(p) ? "<gold>✎ </gold>" : "", p.getName(), t, "<white>"), null, p, t);
            return;
        }
        if (trouveurs.contains(id) || spectateursSachants.contains(id)) {
            // entre ceux qui savent (un spectateur qui a trouvé aussi : il ne le souffle pas aux autres)
            diffuser(ligne("<green>✔ </green>", p.getName(), t, "<gray>"), Set.copyOf(sachants()), p, t);
            return;
        }
        Devinette.Verdict v = Devinette.verdict(t, mot.texte());
        if (v == Devinette.Verdict.TROUVE) {
            if (joueur) {
                trouve(p);
            } else {
                spectateursSachants.add(id);
                partie.cadre().msg().send(p, "<green>Bien vu !</green> <gray>(tu regardes : pas de points, et personne"
                        + " ne l'a vu ; tu ne parles plus qu'à ceux qui savent)");
                poserSalles();
            }
            journal.add("[Dessine et devine " + partie.id() + "] " + p.getName() + " : " + t + " (trouvé)");
            espionner(Msg.mm("<green><n> a trouvé</green> <gray>(« <m> »)", Msg.p("n", p.getName()), Msg.p("m", texte)),
                    p);
            return;
        }
        if (v == Devinette.Verdict.PRESQUE) {
            p.sendMessage(ligne("", p.getName(), t, "<white>"));
            partie.cadre().msg().actionBar(p, "<yellow>« " + esc(t) + " » : presque !");
            p.sendMessage(Msg.mm("<yellow>  ↳ presque ! (une lettre de différence)"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.6f, 1.6f);
            journal.add("[Dessine et devine " + partie.id() + "] " + p.getName() + " : " + t + " (presque)");
            return;
        }
        diffuser(ligne("", p.getName(), t, "<white>"), null, p, t);
    }

    /**
     * Une réaction du dessinateur passe-t-elle ? Sans lettre ni chiffre (même déguisés), et rien qui ressemble à l'un
     * de ses mots secrets (le mot qu'il dessine, ou les trois qu'on lui propose).
     */
    static boolean reactionPermise(String texte, List<Mots.Mot> secrets) {
        if (!Devinette.reaction(texte)) {
            return false;
        }
        for (Mots.Mot m : secrets) {
            if (Devinette.verdict(texte, m.texte()) != Devinette.Verdict.RIEN) {
                return false;
            }
        }
        return true;
    }

    /** Le dessinateur et ceux qui ont trouvé (les joueurs qui savent le mot, spectateurs compris). */
    private List<UUID> sachants() {
        List<UUID> out = new ArrayList<>(trouveurs);
        out.addAll(spectateursSachants);
        if (dessinateur != null) {
            out.add(dessinateur);
        }
        return out;
    }

    /** Envoie la ligne à toute l'arène (ou à ces joueurs seulement), à l'écoute admin et au journal. */
    private void diffuser(Component ligne, @Nullable Set<UUID> seulement, Player auteur, String texte) {
        for (Player x : partie.joueursDansLArene()) {
            if (seulement == null || seulement.contains(x.getUniqueId()) || x.equals(auteur)) {
                x.sendMessage(ligne);
            }
        }
        espionner(seulement == null ? ligne : Msg.mm("<green>[Trouvé] </green>").append(ligne), auteur);
        journal.add("[Dessine et devine " + partie.id() + "] " + (seulement == null ? "" : "[Trouvé] ")
                + auteur.getName() + " : " + texte);
        if (phase != Phase.DESSIN) {
            viderJournal();
        }
    }

    private void espionner(Component ligne, Player auteur) {
        LeqgPlugin l = leqg();
        if (l == null || l.spy() == null) {
            return;
        }
        for (UUID admin : l.spy().spies()) {
            Player a = Bukkit.getPlayer(admin);
            if (a != null && !partie.dansLArene(a) && l.spy().shouldHear(admin, auteur.getUniqueId())) {
                a.sendMessage(Msg.mm("<dark_aqua>👂 [Écoute]</dark_aqua> <gray>(Dessine et devine)</gray> ").append(ligne));
            }
        }
    }

    private void viderJournal() {
        for (String s : journal) {
            partie.cadre().plugin().getLogger().info(s);
        }
        journal.clear();
    }

    /** Ce joueur vient de trouver le mot. */
    private void trouve(Player p) {
        if (mot == null) {
            return;
        }
        UUID id = p.getUniqueId();
        int rang = trouveurs.size();
        int g = Points.trouveur(rang + 1, mot.difficulte());
        trouveurs.add(id);
        gainsDuDessin.put(id, g);
        points.merge(id, g, Integer::sum);
        motsTrouves.merge(id, 1, Integer::sum);
        if (rang == 0) {
            premiers.merge(id, 1, Integer::sum);
        }
        String n = esc(p.getName());
        for (Player x : partie.joueursDansLArene()) {
            if (x.equals(p)) {
                x.sendMessage(Msg.mm("<green>✔ Tu as trouvé : <gold><m></gold> <green>(+" + g + ")", Msg.p("m",
                        mot.texte())));
                partie.cadre().msg().title(x, "<dark_green><bold>Trouvé !", "<gold>+" + g + " · " + esc(mot.texte()), 0,
                        TITRE_TICKS, 8);
                x.playSound(x.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
            } else {
                x.sendMessage(Msg.mm("<green>✔ " + n + " a trouvé !" + (rang == 0 ? " <gray>(le premier)" : "")));
                x.playSound(x.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, rang == 0 ? 1.4f : 1.0f);
            }
        }
        poserSalles();
    }

    // ════════════════════════════════════════════════════════════
    //  Le vocal et le chat : les salons
    // ════════════════════════════════════════════════════════════

    /**
     * Le salon de chacun dans l'arène : pendant un dessin, le dessinateur et ceux qui ont trouvé (« …/morts ») entendent
     * tout le monde sans être entendus ; les autres s'entendent entre eux (ou chacun seul) ; sinon, tout le monde
     * ensemble.
     */
    private void poserSalles() {
        LeqgPlugin l = leqg();
        if (l == null || partie.nettoyee()) {
            return;
        }
        String monde = partie.world().getName();
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            String nom;
            if (phase == Phase.CHOIX && !solo && id.equals(dessinateur)) {
                // il choisit son mot : il entend tout le monde, personne ne l'entend (il ne lit pas ses mots à voix haute)
                nom = prefixe + "morts";
            } else if (phase == Phase.DESSIN && !solo) {
                if ((saitLeMot(id) && partie.participant(id) != null) || spectateursSachants.contains(id)) {
                    nom = prefixe + "morts";
                } else {
                    nom = reglages.vocalDevineurs() ? prefixe + "devine" : prefixe + "devine/" + id;
                }
            } else {
                nom = prefixe + "tous";
            }
            SallesJeu.Salle s = l.sallesJeu().salle(id, monde);
            if (s == null || !s.nom().equals(nom)) {
                l.sallesJeu().poser(id, new SallesJeu.Salle(monde, nom, "<gray>[Dessine]"));
            }
        }
    }

    private void retirerSalles() {
        LeqgPlugin l = leqg();
        if (l != null) {
            l.sallesJeu().retirerSi(s -> s.nom().startsWith(prefixe));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Tableau, barre de boss, barre d'action
    // ════════════════════════════════════════════════════════════

    private static String duree(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    private void afficher(long now) {
        String nom;
        float progres;
        BossBar.Color c;
        String n = dessinateur == null ? "?" : esc(nom(dessinateur));
        switch (phase) {
            case CHOIX -> {
                nom = "<white>" + n + " <gray>choisit son mot… <white>" + duree(phaseFin - now);
                progres = (float) (phaseFin - now) / Math.max(1, phaseFin - phaseDebut);
                c = BossBar.Color.BLUE;
            }
            case DESSIN -> {
                nom = solo || mot == null ? "<gold>Entraînement <gray>· <white>" + duree(phaseFin - now)
                        : "<gold>✎ <white>" + n + " <dark_gray>· " + masqueEnCouleur(mot.texte(), devoilees, "<white>")
                        + " <dark_gray>· <white>" + duree(phaseFin - now);
                progres = (float) (phaseFin - now) / Math.max(1, phaseFin - phaseDebut);
                c = phaseFin - now < 10_000 ? BossBar.Color.RED : BossBar.Color.YELLOW;
            }
            case REVELATION -> {
                nom = "<gray>Le mot était <gold>" + (mot == null ? "?" : esc(mot.texte()));
                progres = 1f;
                c = BossBar.Color.GREEN;
            }
            case FINIE -> {
                nom = resultat == null || resultat.gagnants().isEmpty() ? "<gold>Partie terminée"
                        : "<gold>Victoire de <white>" + esc(Classement.liste(resultat.gagnants())) + "</white> !";
                progres = 1f;
                c = BossBar.Color.YELLOW;
            }
            default -> {
                nom = "<gold>Dessine et devine";
                progres = 1f;
                c = BossBar.Color.YELLOW;
            }
        }
        barre.name(Msg.mm(nom));
        barre.progress(Math.max(0f, Math.min(1f, progres)));
        barre.color(c);
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (barreVue.add(id)) {
                p.showBossBar(barre);
            }
            if (!partie.cadre().tempsDuMonde() && heureVue.add(id)) {
                p.setPlayerTime(carte.heure(), false);
            }
            if (phase == Phase.DESSIN && mot != null && !solo) {
                if (id.equals(dessinateur) && now < barreMuetteJusqua) {
                    continue; // le nom du pinceau, ou l'aide de la ligne droite, s'affiche : on ne le chevauche pas
                }
                if (id.equals(dessinateur)) {
                    partie.cadre().msg().actionBar(p, "<gray>Ton mot : <gold>" + esc(mot.texte()) + " <dark_gray>· "
                            + couleur.enCouleur() + " <dark_gray>· <gray>taille " + taille);
                } else if (trouveurs.contains(id)) {
                    partie.cadre().msg().actionBar(p, "<green>✔ Trouvé : <gold>" + esc(mot.texte()));
                } else {
                    partie.cadre().msg().actionBar(p, "<bold>" + masqueEnCouleur(mot.texte(), devoilees, "<white>")
                            + "</bold>   <yellow>" + Devinette.longueur(mot.texte()));
                }
            } else if (phase == Phase.DESSIN && solo && id.equals(dessinateur) && mot != null
                    && now >= barreMuetteJusqua) {
                partie.cadre().msg().actionBar(p, "<gray>Une idée : <white>" + esc(mot.texte()) + " <dark_gray>· "
                        + couleur.enCouleur() + " <dark_gray>· <gray>taille " + taille);
            }
        }
        seulementDansLArene();
    }

    /**
     * La barre de boss, l'heure de la salle et le salon de chat ne suivent jamais un joueur sorti de l'arène (retour en
     * survie, au salon), même pendant l'écran des résultats où le jeu ne reçoit plus de tick.
     */
    private void seulementDansLArene() {
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                if (pl != null) {
                    pl.hideBossBar(barre);
                    if (heureVue.remove(id)) {
                        pl.resetPlayerTime();
                    }
                }
                barreVue.remove(id);
                LeqgPlugin l = leqg();
                if (l != null) {
                    SallesJeu.Salle s = l.sallesJeu().salle(id, partie.world().getName());
                    if (s != null && s.nom().startsWith(prefixe)) {
                        l.sallesJeu().poser(id, null);
                    }
                }
            }
        }
    }

    /** Le masque « _ _ a _ _ e », les tirets dans cette couleur, les lettres dévoilées en or. */
    static String masqueEnCouleur(String mot, Set<Integer> devoilees, String couleurTirets) {
        String m = Devinette.masque(mot, devoilees);
        StringBuilder b = new StringBuilder(couleurTirets);
        boolean or = false;
        for (int i = 0; i < m.length(); i++) {
            char c = m.charAt(i);
            boolean lettre = c != '_' && c != ' ';
            if (lettre != or) {
                b.append(lettre ? "<gold>" : couleurTirets);
                or = lettre;
            }
            b.append(c == '<' ? "\\<" : String.valueOf(c));
        }
        return b.toString();
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        return null;
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        return switch (phase) {
            case CHOIX -> "<gray>Choix du mot : <white>" + duree(phaseFin - now);
            case DESSIN -> "<gray>Temps : <white>" + duree(phaseFin - now);
            case REVELATION -> "<gray>Dessin suivant…";
            default -> null;
        };
    }

    /** Pendant un dessin, le tableau de droite reste étroit : sans « /qg quitter » (il cacherait le bord du dessin). */
    private boolean tableauEtroit() {
        return !solo && phase == Phase.DESSIN;
    }

    @Override
    public boolean ligneQuitter(Player viewer) {
        return !tableauEtroit();
    }

    @Override
    public @Nullable String titreTableau(Player viewer) {
        return tableauEtroit() ? "<gradient:#8ec5fc:#e0c3fc><bold>Dessine</bold></gradient>" : null;
    }

    /** Un nom coupé pour le tableau étroit (« Bartholome… »). */
    static String court(String nom, int max) {
        return nom.length() <= max ? nom : nom.substring(0, max - 1) + "…";
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        if (solo) {
            out.add("");
            out.add("<gray>Entraînement libre");
            out.add("<gray>Salle : <white>" + carte.carte().nom());
            return out;
        }
        boolean etroit = tableauEtroit();
        out.add("<gray>Dessin <white>" + Math.max(1, Math.min(totalDessins(), dessinsFaits
                + (phase == Phase.CHOIX || phase == Phase.DESSIN ? 1 : 0))) + "<gray>/" + totalDessins()
                + (tours > 1 && !etroit ? " <dark_gray>· <gray>tour <white>" + tourActuel() + "<gray>/" + tours : ""));
        if (etroit && viewer.getUniqueId().equals(dessinateur) && mot != null) {
            // le dessinateur : son mot, rien d'autre (il dessine jusqu'au bord droit)
            out.add("<gray>Mot : <gold>" + esc(court(mot.texte(), 14)));
            return out;
        }
        if (dessinateur != null && phase == Phase.CHOIX) {
            out.add("<gold>✎ <white>" + esc(nom(dessinateur)));
        }
        out.add("");
        List<Points.Ligne> c = classement();
        int[] places = Points.places(c);
        boolean personne = c.stream().allMatch(l -> l.points() == 0);
        int max = etroit ? TABLEAU_JOUEURS : 8;
        int moi = -1;
        for (int i = 0; i < c.size(); i++) {
            if (c.get(i).nom().equals(viewer.getName())) {
                moi = i;
            }
        }
        for (int i = 0; i < c.size(); i++) {
            boolean dernierePlace = i == max - 1 && moi >= max;
            if (i >= max) {
                break;
            }
            int k = dernierePlace ? moi : i; // on se voit toujours, même hors des premiers
            Points.Ligne lg = c.get(k);
            Player x = Bukkit.getPlayerExact(lg.nom());
            UUID id = x == null ? null : x.getUniqueId();
            String marque = id != null && id.equals(dessinateur) && phase == Phase.DESSIN ? "<gold>✎ "
                    : id != null && trouveurs.contains(id) && phase == Phase.DESSIN ? "<green>✔ " : "";
            boolean lui = k == moi;
            String rang = personne ? "<dark_gray>– " : "<gray>" + places[k] + ". ";
            String n = etroit ? court(lg.nom(), TABLEAU_NOM) : lg.nom();
            out.add(rang + marque + (lui ? "<yellow>" : "<white>") + esc(n) + " <gold>" + lg.points());
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Fin
    // ════════════════════════════════════════════════════════════

    @Override
    public Classement.@Nullable Resultat fin() {
        if (debut < 0) {
            return null;
        }
        if (solo) {
            if (phase == Phase.FINIE || System.currentTimeMillis() >= phaseFin) {
                return Classement.Resultat.sansGagnant("Entraînement terminé");
            }
            return null;
        }
        return phase == Phase.FINIE ? resultat : null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        if (solo) {
            return Classement.Resultat.sansGagnant("Entraînement terminé");
        }
        terminer();
        return resultat == null ? Classement.Resultat.aucun() : resultat;
    }

    @Override
    public boolean compteLesStats() {
        return !solo;
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        if (solo || r.gagnants().isEmpty()) {
            return null;
        }
        int pts = 0;
        for (UUID id : ordre) {
            if (r.gagnants().contains(nom(id))) {
                pts = points.getOrDefault(id, 0);
            }
        }
        if (forfait && !r.egalite()) {
            return new String[]{"<gold>" + esc(r.gagnants().getFirst()) + " gagne !", "<gray>Les autres sont partis"};
        }
        if (r.egalite()) {
            return new String[]{"<gold>Égalité !", "<white>" + esc(Classement.liste(r.gagnants())) + " <gray>· <gold>"
                    + TextUtil.count(pts, "point", "points")};
        }
        return new String[]{"<gold>" + esc(r.gagnants().getFirst()) + " gagne !", "<gold>"
                + TextUtil.count(pts, "point", "points") + " <gray>· meilleur artiste du QG"};
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        UUID id = viewer.getUniqueId();
        if (partie.participant(id) == null) {
            return null;
        }
        if (solo) {
            return "<gray>Entraînement terminé : à toi les vraies parties !";
        }
        if (phase != Phase.FINIE) {
            return null; // arrêtée avant la fin (admin) : pas de place ni de points à annoncer
        }
        List<Points.Ligne> c = classement();
        int[] places = Points.places(c);
        int place = 0;
        for (int i = 0; i < c.size(); i++) {
            if (c.get(i).nom().equals(viewer.getName())) {
                place = places[i];
            }
        }
        return bilan(motsTrouves.getOrDefault(id, 0), Math.max(0, dessinsFaits - dessins.getOrDefault(id, 0)),
                premiers.getOrDefault(id, 0), points.getOrDefault(id, 0), place);
    }

    /** « Tu as trouvé 4 mots sur 6 (dont 2 en premier) : 37 points, 2e place. » */
    static String bilan(int trouves, int aDeviner, int premiers, int points, int place) {
        String t = trouves == 0 ? "Tu n'as trouvé aucun mot" : "Tu as trouvé <white>" + TextUtil.count(trouves, "mot",
                "mots") + "</white>" + (aDeviner > 0 ? " sur " + aDeviner : "");
        String p = premiers == 0 ? "" : premiers == 1 ? " (dont un en premier)" : " (dont " + premiers + " en premier)";
        String pl = place == 1 ? "1re" : place + "e";
        return "<gray>" + t + p + " : <gold>" + TextUtil.count(points, "point", "points") + "</gold>"
                + (place > 0 ? ", " + pl + " place." : ".");
    }

    @Override
    public void finir() {
        if (pinceau != null) {
            pinceau.cancel();
            pinceau = null;
        }
        viderJournal();
        retirerSalles();
        for (Player p : partie.joueursDansLArene()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuDessine) {
                p.closeInventory();
            }
        }
        Cycle.Issue issue = partie.issue();
        if (!solo && debut >= 0 && (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS)) {
            compterStats();
        }
    }

    private void compterStats() {
        try {
            for (UUID id : ordre) {
                Participant p = partie.participant(id);
                if (p == null || p.statut() == Participant.Statut.PARTI) {
                    continue;
                }
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + Dessine.ID + ".mots-trouves",
                        motsTrouves.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + Dessine.ID + ".premiers", premiers.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + Dessine.ID + ".dessins-devines",
                        dessinsDevines.getOrDefault(id, 0));
                fr.leqg.core.stats.Compteurs.ajouter(id, "mj." + Dessine.ID + ".points", points.getOrDefault(id, 0));
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Dessine et devine : stats", t);
        }
    }

    @Override
    public void nettoyer() {
        if (pinceau != null) {
            pinceau.cancel();
            pinceau = null;
        }
        retirerSalles();
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.hideBossBar(barre);
            }
        }
        barreVue.clear();
        for (UUID id : new ArrayList<>(heureVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.resetPlayerTime();
            }
        }
        heureVue.clear();
        Cycle.Issue issue = partie.issue();
        if (!solo && debut >= 0 && (issue == Cycle.Issue.GAGNANT || issue == Cycle.Issue.TEMPS)) {
            List<UUID> joueurs = new ArrayList<>();
            for (Player p : partie.joueursDansLArene()) {
                Participant part = partie.participant(p.getUniqueId());
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    joueurs.add(p.getUniqueId());
                }
            }
            if (!joueurs.isEmpty() && partie.cadre().plugin().isEnabled()) {
                Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> proposerRevanche(joueurs), 40);
            }
        }
    }

    private void proposerRevanche(List<UUID> joueurs) {
        Location salon = partie.cadre().salon();
        if (salon == null || salon.getWorld() == null) {
            return;
        }
        for (UUID id : joueurs) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.isOnline() || !Espaces.isMiniJeux(p)
                    || !p.getWorld().getUID().equals(salon.getWorld().getUID())) {
                continue;
            }
            partie.cadre().msg().send(p, "<gray>Une autre ? <click:run_command:'/qg rejoindre " + Dessine.ID + "'>"
                    + "<hover:show_text:'<gray>Rejoindre la file du Dessine et devine'><green>[Rejouer au Dessine et"
                    + " devine]</green></hover></click>");
        }
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    // pour l'écouteur et les tests
    Partie partie() {
        return partie;
    }

    Phase phase() {
        return phase;
    }

    @Nullable Mots.Mot mot() {
        return mot;
    }

    @Nullable UUID dessinateur() {
        return dessinateur;
    }

    Planche planche() {
        return planche;
    }

    PlanDessine carte() {
        return carte;
    }

    Map<UUID, Integer> points() {
        return points;
    }

    String trouveursNoms() {
        List<String> l = new ArrayList<>();
        for (UUID id : trouveurs) {
            l.add(nom(id));
        }
        return l.isEmpty() ? "-" : String.join(",", l);
    }

    /** Pour le banc : un clic droit gardé pendant {@code ms} (le pinceau suit le regard). */
    void peindrePendant(long ms, boolean avecGomme) {
        gomme = avecGomme;
        peintJusqua = System.currentTimeMillis() + ms;
    }

    /** Un outil est-il dans cet objet ? (écouteur : jamais hors de l'arène) */
    static boolean outil(@Nullable ItemStack it) {
        return Outils.de(it) != null;
    }
}
