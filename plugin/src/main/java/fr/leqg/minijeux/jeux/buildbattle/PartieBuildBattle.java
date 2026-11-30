package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Une partie de Build Battle (thread principal). Les étapes : le vote du thème (aventure, trois papiers dans la
 * barre), la construction (créatif, chacun sur sa parcelle, sans pouvoir en sortir ni toucher aux autres), le vote
 * (tout le monde vole devant chaque parcelle tour à tour, sans savoir à qui elle est, et la note avec six blocs de
 * couleur), puis les résultats (le podium devant le QG, au coucher du soleil, avec des feux d'artifice). Entre deux
 * étapes, l'inventaire est vidé : rien du mode créatif ne reste entre les mains de personne, et la partie ne touche
 * jamais un joueur qui n'est pas vraiment dans l'arène ({@link Partie#dansLArene}).
 */
final class PartieBuildBattle extends Jeu {

    static final String OBJET = "buildbattle_objet";
    static final String OPTIONS = "options";
    static final String NOTE = "note:";
    static final String THEME = "theme:";
    /** L'heure par défaut (midi) et celle des résultats (coucher du soleil). */
    static final long MIDI = 6000;
    static final long CREPUSCULE = 12800;

    enum Phase { THEME, CONSTRUCTION, VOTE, RESULTATS, FINIE }

    private final ReglagesBuildBattle reglages;
    private final CarteQG.Carte carte;
    private final SplittableRandom rng;
    /** Les parcelles (indices de {@code carte.parcelles()}) dans l'ordre du vote. */
    private final List<Integer> ordre;
    /** Parcelle → son numéro affiché (1, 2…), qui est aussi l'ordre du vote. */
    private final Map<Integer, Integer> numeros = new HashMap<>();
    private Phase phase = Phase.THEME;
    private long phaseDebut;
    private long phaseJusqua;
    private List<String> proposes = List.of();
    private final Map<UUID, Integer> choixTheme = new LinkedHashMap<>();
    private String theme = "";
    private final Votes votes = new Votes();
    private int voteCourant = -1;
    private int parcelleVotee = -1;
    private List<Votes.Ligne> classement = List.of();
    private Classement.@Nullable Resultat resultat;
    /** Les choix des bâtisseurs pour leur parcelle : heure, sol, biome (noms en français). */
    private final Map<Integer, Long> heures = new HashMap<>();
    private final Map<Integer, String> sols = new HashMap<>();
    private final Map<Integer, String> biomes = new HashMap<>();
    private final Map<Integer, TextDisplay> etiquettes = new HashMap<>();
    private final BossBar barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Map<UUID, Long> rappels = new HashMap<>();
    private long dernierCompte = -1;
    private long prochainFeu;
    private long dernierEntretien;
    /** Pendant que le jeu fait lui-même apparaître une entité (étiquette, feu d'artifice). */
    private boolean apparitionDuJeu;

    PartieBuildBattle(Partie partie, ReglagesBuildBattle reglages) {
        super(partie);
        this.reglages = reglages;
        Object c = partie.plan().generateur() instanceof GenerateurMaquette g ? g.carte() : null;
        if (!(c instanceof CarteQG.Carte cq)) {
            throw new IllegalStateException("arène sans carte de Build Battle");
        }
        this.carte = cq;
        this.rng = new SplittableRandom(partie.graine() ^ 0x5DEECE66DL);
        List<Integer> o = new ArrayList<>();
        for (int i = 0; i < carte.parcelles().size(); i++) {
            o.add(i);
        }
        Collections.shuffle(o, new java.util.Random(partie.graine()));
        this.ordre = List.copyOf(o);
        for (int k = 0; k < ordre.size(); k++) {
            numeros.put(ordre.get(k), k + 1);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Qui, où
    // ════════════════════════════════════════════════════════════

    /** Seul dans la partie (lancée par un admin, ou « joueurs-min: 1 ») : un entraînement. */
    boolean seul() {
        return partie.participants().size() == 1;
    }

    Phase phase() {
        return phase;
    }

    Partie partie() {
        return partie;
    }

    CarteQG.Carte carte() {
        return carte;
    }

    String theme() {
        return theme;
    }

    /** Un joueur de la partie encore là (pas parti), et son joueur s'il est vraiment dans l'arène. */
    private record Ici(Participant part, Player p) {
    }

    /** Les participants encore dans la partie et vraiment dans l'arène (ceux qu'on a le droit de toucher). */
    private List<Ici> ici() {
        List<Ici> out = new ArrayList<>();
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                continue;
            }
            Player p = Bukkit.getPlayer(part.id());
            if (p != null && partie.dansLArene(p)) {
                out.add(new Ici(part, p));
            }
        }
        return out;
    }

    /** La parcelle de ce participant. */
    Parcelle parcelleDe(Participant part) {
        return carte.parcelles().get(Math.floorMod(part.numero(), carte.parcelles().size()));
    }

    /** La parcelle de ce joueur s'il est un participant encore là, sinon null. */
    @Nullable Parcelle parcelleDe(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        if (part == null || part.statut() == Participant.Statut.PARTI) {
            return null;
        }
        return parcelleDe(part);
    }

    /** Le bâtisseur d'une parcelle (null si personne). */
    private @Nullable Participant batisseur(int parcelle) {
        for (Participant part : partie.participants()) {
            if (part.numero() == parcelle) {
                return part;
            }
        }
        return null;
    }

    /** La parcelle qui contient ce bloc (son indice), -1 sinon. */
    int parcelleA(int x, int y, int z) {
        List<Parcelle> ps = carte.parcelles();
        for (int i = 0; i < ps.size(); i++) {
            if (ps.get(i).contient(x, y, z)) {
                return i;
            }
        }
        return -1;
    }

    boolean enConstruction() {
        return phase == Phase.CONSTRUCTION;
    }

    /** Ce joueur peut-il construire sur ce bloc maintenant (sa parcelle, pendant la construction) ? */
    boolean peutConstruire(Player p, int x, int y, int z) {
        if (phase != Phase.CONSTRUCTION || !partie.dansLArene(p)) {
            return false;
        }
        Parcelle pc = parcelleDe(p);
        return pc != null && pc.contient(x, y, z);
    }

    /**
     * Où ce joueur doit rester pendant l'étape en cours : sa parcelle (thème, construction), la parcelle notée (vote),
     * la place du QG (résultats) ; null pour un joueur qu'on ne retient pas (spectateur, venu regarder).
     */
    @Nullable Zone zone(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        if (part == null || part.statut() == Participant.Statut.PARTI || p.getGameMode() == GameMode.SPECTATOR) {
            return null;
        }
        return switch (phase) {
            case THEME, CONSTRUCTION -> new Zone(parcelleDe(part), Parcelle.MARGE);
            case VOTE -> parcelleVotee < 0 ? null : new Zone(carte.parcelles().get(parcelleVotee), Parcelle.MARGE_VOTE);
            case RESULTATS, FINIE -> new Zone(PLACE, 0);
        };
    }

    /** La place du QG, où l'on reste pendant les résultats (podium compris). */
    static final Parcelle PLACE = new Parcelle(-1, -11, -9, 23, CarteQG.SOL, CarteQG.SOL + 8, "south");

    /** Une zone où l'on garde un joueur : une parcelle et une marge autour. */
    record Zone(Parcelle parcelle, int marge) {
    }

    /** Un rappel (barre d'action) au plus toutes les deux secondes. */
    void rappeler(Player p, String texte) {
        long now = System.currentTimeMillis();
        Long last = rappels.get(p.getUniqueId());
        if (last == null || now - last > 2000) {
            rappels.put(p.getUniqueId(), now);
            partie.cadre().msg().actionBar(p, texte);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Finitions de la carte
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.plan().generateur() instanceof GenerateurMaquette g && !g.invalides().isEmpty()) {
            partie.cadre().plugin().getLogger().warning("[minijeux] Build Battle : " + TextUtil.count(g.invalides().size(),
                    "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : " + String.join(", ", g.invalides()));
        }
        try {
            w.setViewDistance(8);
        } catch (RuntimeException e) {
            // réglage refusé : on garde celui de l'arène
        }
        for (CarteQG.Banniere bn : carte.bannieres()) {
            Block bl = w.getBlockAt(bn.x(), bn.y(), bn.z());
            BlockState st = bl.getState();
            if (st instanceof Banner banner) {
                List<Pattern> motifs = new ArrayList<>();
                for (String[] m : bn.motifs()) {
                    PatternType t = Registry.BANNER_PATTERN.get(NamespacedKey.minecraft(m[1]));
                    if (t != null) {
                        motifs.add(new Pattern(DyeColor.valueOf(m[0].toUpperCase(Locale.ROOT)), t));
                    }
                }
                banner.setPatterns(motifs);
                banner.update(true, false);
            }
        }
        for (int i = 0; i < carte.parcelles().size(); i++) {
            Parcelle pc = carte.parcelles().get(i);
            double d = pc.taille() / 2.0 + 2.5;
            Location at = new Location(w, pc.centreX() + pc.dxDevant() * d, pc.sol() + 2.4,
                    pc.centreZ() + pc.dzDevant() * d);
            int num = numeros.getOrDefault(i, i + 1);
            apparitionDuJeu = true;
            try {
                TextDisplay td = w.spawn(at, TextDisplay.class, t -> {
                    t.setBillboard(Display.Billboard.CENTER);
                    t.setShadowed(true);
                    t.setPersistent(false);
                    t.text(etiquette(num, null));
                });
                etiquettes.put(i, td);
            } finally {
                apparitionDuJeu = false;
            }
        }
    }

    private static Component etiquette(int num, Votes.@Nullable Ligne l) {
        String head = "<gradient:#8ec5fc:#e0c3fc><b>Parcelle " + num + "</b></gradient>";
        if (l == null) {
            return Msg.mm(head);
        }
        return Msg.mm(head + "\n<white>" + Msg.mini().escapeTags(l.nom()) + "</white> <gray>·</gray> <gold>"
                + TextUtil.count(l.points(), "point", "points"));
    }

    boolean apparitionDuJeu() {
        return apparitionDuJeu;
    }

    // ════════════════════════════════════════════════════════════
    //  Le déroulement
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        long now = System.currentTimeMillis();
        if (reglages.voteTheme()) {
            voteDuTheme(now);
        } else {
            theme = Themes.tirer(reglages.themes(), BuildBattle.RECENTS.liste(), rng, 1).getFirst();
            BuildBattle.RECENTS.ajouter(theme);
            construction(now);
        }
    }

    private void voteDuTheme(long now) {
        phase = Phase.THEME;
        partie.entracte(true);
        proposes = Themes.tirer(reglages.themes(), BuildBattle.RECENTS.liste(), rng, Themes.PROPOSES);
        phaseDebut = now;
        phaseJusqua = now + reglages.voteThemeSec() * 1000L;
        for (Ici i : ici()) {
            Player p = i.p();
            p.getInventory().clear();
            donnerThemes(p);
            p.getInventory().setHeldItemSlot(4);
            partie.cadre().msg().title(p, "<gradient:#8ec5fc:#e0c3fc><b>Vote du thème</b></gradient>",
                    "<gray>Clic droit sur ton thème préféré", 5, 50, 10);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.2f);
        }
        annoncer("<gold>Build Battle</gold> <gray>: choisis le thème ! <white>« " + esc(proposes.get(0)) + " »</white>, <white>« "
                + esc(proposes.get(1)) + " »</white> ou <white>« " + esc(proposes.get(2)) + " »</white> ? Clic droit sur le"
                + " papier de ton choix.");
    }

    private void journal(String texte) {
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : " + texte);
    }

    private void construction(long now) {
        journal("thème « " + theme + " », construction (" + minutesTexte(reglages.constructionSec()) + ").");
        phase = Phase.CONSTRUCTION;
        phaseDebut = now;
        phaseJusqua = now + reglages.constructionSec() * 1000L;
        dernierCompte = -1;
        partie.entracte(false);
        String duree = minutesTexte(reglages.constructionSec());
        for (Ici i : ici()) {
            Player p = i.p();
            p.closeInventory();
            p.getInventory().clear();
            p.setItemOnCursor(null);
            p.setGameMode(GameMode.CREATIVE);
            p.getInventory().setItem(8, options());
            p.getInventory().setHeldItemSlot(0);
            heure(p, heures.getOrDefault(i.part().numero(), MIDI));
            partie.cadre().msg().title(p, "<gradient:#8ec5fc:#e0c3fc><b>" + esc(theme) + "</b></gradient>",
                    "<gray>À toi de construire ! (" + duree + ")", 5, 60, 15);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.3f);
        }
        for (Ici i : ici()) {
            int num = numeros.getOrDefault(i.part().numero(), 1);
            partie.cadre().msg().send(i.p(), "<gold>Build Battle</gold> <gray>: le thème est <white>« " + esc(theme)
                    + " »</white>. Tu as <white>" + duree + "</white> pour construire sur ta parcelle (n° " + num
                    + "), en créatif. L'étoile de ta barre (case 9) : le sol, le biome et l'heure de ta parcelle.");
        }
    }

    private void finirConstruction() {
        for (Ici i : ici()) {
            Player p = i.p();
            p.closeInventory();
            p.getInventory().clear();
            p.setItemOnCursor(null);
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(true);
            p.setFlying(true);
            partie.cadre().msg().title(p, "<gold>Temps écoulé !", "<gray>Place au vote", 5, 40, 10);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1f);
        }
        partie.entracte(true);
    }

    private void votes(long now) {
        voteCourant = -1;
        parcelleSuivante(now);
    }

    /** La parcelle suivante à noter (on saute celles dont le bâtisseur est parti), ou les résultats. */
    private void parcelleSuivante(long now) {
        int idx = -1;
        while (++voteCourant < ordre.size()) {
            Participant b = batisseur(ordre.get(voteCourant));
            if (b != null && b.statut() != Participant.Statut.PARTI) {
                idx = ordre.get(voteCourant);
                break;
            }
        }
        if (idx < 0) {
            resultats(now);
            return;
        }
        journal("vote de la parcelle " + numeros.getOrDefault(idx, 1) + " sur " + ordre.size() + ".");
        phase = Phase.VOTE;
        parcelleVotee = idx;
        phaseDebut = now;
        phaseJusqua = now + reglages.voteSec() * 1000L;
        dernierCompte = -1;
        Parcelle pc = carte.parcelles().get(idx);
        int num = numeros.getOrDefault(idx, 1);
        List<Ici> tous = ici();
        PlanArene.Point v = pc.vue();
        for (int k = 0; k < tous.size(); k++) {
            Ici i = tous.get(k);
            Player p = i.p();
            double ecart = (k - (tous.size() - 1) / 2.0) * 1.6;
            Location at = new Location(partie.world(), v.x() + (pc.dzDevant() != 0 ? ecart : 0), v.y(),
                    v.z() + (pc.dxDevant() != 0 ? ecart : 0), v.yaw(), v.pitch());
            p.closeInventory();
            p.getInventory().clear();
            p.setItemOnCursor(null);
            p.setGameMode(GameMode.ADVENTURE);
            p.teleport(at);
            p.setAllowFlight(true);
            p.setFlying(true);
            heure(p, heures.getOrDefault(idx, MIDI));
            boolean sienne = i.part().numero() == idx;
            if (!sienne || seul()) {
                donnerNotes(p, null);
                partie.cadre().msg().title(p, "<gold>Parcelle " + num + "</gold> <gray>sur " + ordre.size(),
                        seul() ? "<gray>Entraînement : note ta construction" : "<gray>Note-la avec les blocs de ta barre",
                        5, 50, 10);
            } else {
                partie.cadre().msg().title(p, "<light_purple>C'est ta construction !", "<gray>Les autres la notent", 5, 50, 10);
            }
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.4f);
        }
        String regle = voteCourant == firstVoted() ? " Clic droit sur un bloc de ta barre : de « Bof » (1 point) à"
                + " « Légendaire » (6 points) ; tu peux changer d'avis. Sans vote, c'est « Bien »." : "";
        annoncer("<gold>Build Battle</gold> <gray>: parcelle <white>" + num + "</white> sur <white>" + ordre.size()
                + "</white>." + regle);
    }

    /** L'indice (dans l'ordre du vote) de la première parcelle notée. */
    private int firstVoted() {
        for (int k = 0; k < ordre.size(); k++) {
            Participant b = batisseur(ordre.get(k));
            if (b != null && b.statut() != Participant.Statut.PARTI) {
                return k;
            }
        }
        return 0;
    }

    /** Les votants de la parcelle notée : tous ceux qui sont là, sauf son bâtisseur (sauf seul). */
    private List<Ici> votantsActuels() {
        List<Ici> out = new ArrayList<>();
        for (Ici i : ici()) {
            if (i.part().numero() != parcelleVotee || seul()) {
                out.add(i);
            }
        }
        return out;
    }

    private void resultats(long now) {
        phase = Phase.RESULTATS;
        partie.entracte(true);
        phaseDebut = now;
        phaseJusqua = now + BuildBattle.RESULTATS_SEC * 1000L;
        parcelleVotee = -1;
        Map<Integer, UUID> bat = new LinkedHashMap<>();
        Map<UUID, String> noms = new HashMap<>();
        List<UUID> votants = new ArrayList<>();
        for (Participant part : partie.participants()) {
            if (part.statut() != Participant.Statut.PARTI) {
                bat.put(part.numero(), part.id());
                noms.put(part.id(), part.nom());
                votants.add(part.id());
            }
        }
        classement = votes.classement(bat, noms, votants, seul());
        List<String> premiers = Votes.premiers(classement);
        journal("résultats : " + String.join(", ", classement.stream().map(l -> Votes.place(l.place()) + " " + l.nom()
                + " " + l.points()).toList()) + ".");
        resultat = seul() ? Classement.Resultat.sansGagnant("Entraînement terminé")
                : premiers.isEmpty() ? Classement.Resultat.aucun() : new Classement.Resultat(premiers, premiers.size() > 1);
        // sur le podium, les trois premiers (dans l'ordre du classement) ; les autres devant
        Map<UUID, Integer> rangPodium = new HashMap<>();
        for (int k = 0; k < Math.min(3, classement.size()); k++) {
            rangPodium.put(classement.get(k).batisseur(), k);
        }
        int autres = 0;
        for (Ici i : ici()) {
            Player p = i.p();
            p.closeInventory();
            p.getInventory().clear();
            p.setItemOnCursor(null);
            p.setGameMode(GameMode.ADVENTURE);
            p.setFlying(false);
            p.setAllowFlight(false);
            heure(p, CREPUSCULE);
            Integer k = rangPodium.get(p.getUniqueId());
            PlanArene.Point pt;
            if (k != null) {
                pt = carte.podium().get(k);
            } else {
                PlanArene.Point pub = carte.publicPt();
                double ecart = ((autres % 5) - 2) * 1.5;
                pt = new PlanArene.Point(pub.x() + ecart, pub.y(), pub.z() + (autres / 5) * 1.5, pub.yaw(), pub.pitch());
                autres++;
            }
            p.teleport(new Location(partie.world(), pt.x(), pt.y(), pt.z(), pt.yaw(), pt.pitch()));
            Votes.Ligne l = ligneDe(p.getUniqueId());
            if (seul()) {
                partie.cadre().msg().title(p, "<gold>Entraînement terminé", l == null ? "" : "<gray>Ta construction : <white>"
                        + TextUtil.count(l.points(), "point", "points"), 5, 70, 15);
            } else if (l != null) {
                partie.cadre().msg().title(p, titrePlace(l.place(), premiers.size() > 1 && l.place() == 1),
                        sousTitrePlace(l.place()), 5, 70, 15);
            }
            p.playSound(p.getLocation(), l != null && l.place() == 1 ? Sound.UI_TOAST_CHALLENGE_COMPLETE
                    : Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1f);
        }
        // le classement dans le chat, les noms enfin révélés sur les étiquettes
        List<String> lignes = new ArrayList<>();
        lignes.add("<gradient:#8ec5fc:#e0c3fc><b>Résultats du Build Battle</b></gradient> <gray>(thème : <white>« "
                + esc(theme) + " »</white>)");
        for (Votes.Ligne l : classement) {
            int num = numeros.getOrDefault(l.parcelle(), l.parcelle() + 1);
            String couleur = l.place() == 1 ? "<gold>" : l.place() == 2 ? "<white>" : l.place() == 3 ? "<#e0a96d>" : "<gray>";
            lignes.add(couleur + "<b>" + Votes.place(l.place()) + "</b> <white>" + esc(l.nom()) + "</white> <gray>— "
                    + TextUtil.count(l.points(), "point", "points") + " (parcelle " + num + ")");
            TextDisplay td = etiquettes.get(l.parcelle());
            if (td != null && td.isValid()) {
                td.text(etiquette(num, l));
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            for (String s : lignes) {
                partie.cadre().msg().raw(p, s);
            }
        }
        prochainFeu = now + 500;
    }

    @Override
    public void tick(long now) {
        afficherBarre(now);
        switch (phase) {
            case THEME -> {
                List<Ici> tous = ici();
                boolean tousOntChoisi = !tous.isEmpty() && tous.stream().allMatch(i -> choixTheme.containsKey(i.p().getUniqueId()));
                if (tousOntChoisi && phaseJusqua - now > 1500) {
                    phaseJusqua = now + 1500;
                }
                if (now >= phaseJusqua) {
                    Map<UUID, Integer> presents = new HashMap<>();
                    for (Ici i : tous) {
                        Integer c = choixTheme.get(i.p().getUniqueId());
                        if (c != null) {
                            presents.put(i.p().getUniqueId(), c);
                        }
                    }
                    theme = Themes.choisir(proposes, presents, rng);
                    BuildBattle.RECENTS.ajouter(theme);
                    construction(now);
                }
            }
            case CONSTRUCTION -> {
                long s = (phaseJusqua - now + 999) / 1000;
                if (s != dernierCompte) {
                    dernierCompte = s;
                    rappelsDuTemps(s);
                }
                if (now - dernierEntretien >= 2000) {
                    dernierEntretien = now;
                    for (Ici i : ici()) {
                        Player p = i.p();
                        if (p.getGameMode() == GameMode.ADVENTURE || p.getGameMode() == GameMode.SURVIVAL) {
                            p.setGameMode(GameMode.CREATIVE); // (un admin peut passer en spectateur pour regarder)
                        }
                        if (!aLesOptions(p) && p.getInventory().getItem(8) == null) {
                            p.getInventory().setItem(8, options());
                        }
                    }
                }
                if (now >= phaseJusqua) {
                    finirConstruction();
                    votes(now);
                }
            }
            case VOTE -> {
                List<Ici> v = votantsActuels();
                boolean tousOntVote = !v.isEmpty() && v.stream().allMatch(i -> votes.vote(parcelleVotee, i.p().getUniqueId()) != null);
                if (tousOntVote && phaseJusqua - now > 3000) {
                    phaseJusqua = now + 3000;
                    for (Ici i : ici()) {
                        partie.cadre().msg().actionBar(i.p(), "<green>Tout le monde a voté !");
                    }
                }
                long s = (phaseJusqua - now + 999) / 1000;
                if (s != dernierCompte) {
                    dernierCompte = s;
                    if (s <= 3 && s > 0) {
                        for (Ici i : ici()) {
                            i.p().playSound(i.p().getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.2f);
                        }
                    }
                }
                if (now >= phaseJusqua) {
                    parcelleSuivante(now);
                }
            }
            case RESULTATS -> {
                if (now >= prochainFeu) {
                    prochainFeu = now + 1400;
                    feuDArtifice();
                }
                if (now >= phaseJusqua) {
                    phase = Phase.FINIE;
                }
            }
            case FINIE -> {
            }
        }
    }

    private void rappelsDuTemps(long s) {
        if (s == 60 || s == 30) {
            for (Ici i : ici()) {
                partie.cadre().msg().send(i.p(), "<gold>Build Battle</gold> <gray>: encore <white>" + s + " secondes</white> !");
                i.p().playSound(i.p().getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1f);
            }
        } else if (s <= 10 && s > 0) {
            for (Ici i : ici()) {
                partie.cadre().msg().title(i.p(), "<yellow>" + s, "<gray>secondes pour finir", 0, 25, 0);
                i.p().playSound(i.p().getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
            }
        }
    }

    private void afficherBarre(long now) {
        Set<UUID> doivent = new HashSet<>();
        if (phase != Phase.FINIE && phase != Phase.RESULTATS) {
            for (Ici i : ici()) {
                doivent.add(i.p().getUniqueId());
            }
        }
        for (UUID id : new ArrayList<>(barreVue)) {
            if (!doivent.contains(id)) {
                Player pl = Bukkit.getPlayer(id);
                if (pl != null) {
                    pl.hideBossBar(barre);
                }
                barreVue.remove(id);
            }
        }
        if (doivent.isEmpty()) {
            return;
        }
        long total = Math.max(1, phaseJusqua - phaseDebut);
        long reste = Math.max(0, phaseJusqua - now);
        String t = minutes((reste + 999) / 1000);
        String nom = switch (phase) {
            case THEME -> "<white>Vote du thème</white> <gray>— " + t;
            case CONSTRUCTION -> "<white>Thème : <gradient:#8ec5fc:#e0c3fc>" + esc(theme) + "</gradient></white> <gray>— " + t;
            case VOTE -> "<white>Vote : parcelle " + numeros.getOrDefault(parcelleVotee, 1) + " sur " + ordre.size()
                    + "</white> <gray>— " + t;
            default -> "";
        };
        barre.name(Msg.mm(nom));
        barre.progress(Math.max(0f, Math.min(1f, (float) reste / total)));
        barre.color(phase == Phase.CONSTRUCTION && reste < 30_000 ? BossBar.Color.RED : BossBar.Color.PURPLE);
        for (UUID id : doivent) {
            if (barreVue.add(id)) {
                Player pl = Bukkit.getPlayer(id);
                if (pl != null) {
                    pl.showBossBar(barre);
                }
            }
        }
    }

    private void feuDArtifice() {
        List<PlanArene.Point> pod = carte.podium();
        PlanArene.Point base = pod.get((int) (rng.nextInt(pod.size())));
        Location at = new Location(partie.world(), base.x() + rng.nextDouble(-4, 4), base.y() + 2, base.z() - 2 - rng.nextDouble(0, 3));
        List<Color> couleurs = List.of(Color.fromRGB(0x8ec5fc), Color.fromRGB(0xe0c3fc), Color.WHITE, Color.fromRGB(0xffd36e));
        apparitionDuJeu = true;
        try {
            partie.world().spawn(at, Firework.class, fw -> {
                FireworkMeta meta = fw.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder().with(rng.nextBoolean() ? FireworkEffect.Type.BALL_LARGE
                                : FireworkEffect.Type.STAR).withColor(couleurs.get(rng.nextInt(couleurs.size())),
                                couleurs.get(rng.nextInt(couleurs.size()))).withFade(Color.WHITE).trail(true)
                        .flicker(rng.nextBoolean()).build());
                meta.setPower(1);
                fw.setFireworkMeta(meta);
                fw.setPersistent(false);
            });
        } finally {
            apparitionDuJeu = false;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Fin
    // ════════════════════════════════════════════════════════════

    @Override
    public Classement.@Nullable Resultat fin() {
        if (phase == Phase.FINIE) {
            return resultat != null ? resultat : Classement.Resultat.aucun();
        }
        // à plusieurs au départ, il n'en reste qu'un (les autres sont partis) : il gagne
        if (gagneParForfait(phase, seul(), partie.presents())) {
            Participant reste = partie.participants().stream().filter(x -> x.statut() != Participant.Statut.PARTI)
                    .findFirst().orElse(null);
            if (reste != null) {
                phase = Phase.FINIE;
                partie.entracte(true);
                for (Ici i : ici()) {
                    i.p().closeInventory();
                    i.p().getInventory().clear();
                    i.p().setItemOnCursor(null);
                    i.p().setGameMode(GameMode.ADVENTURE);
                }
                annoncer("<gold>Build Battle</gold> <gray>: tous les autres sont partis.");
                resultat = new Classement.Resultat(List.of(reste.nom()), false);
                return resultat;
            }
        }
        return null;
    }

    /**
     * Le dernier joueur resté gagne-t-il par forfait ? Seulement avant les résultats : une fois le classement donné
     * (écran des résultats), ceux qui partent n'y changent plus rien, le gagnant reste celui des votes (sinon, le
     * premier qui rentrait en survie pendant les feux d'artifice faisait gagner l'autre). Logique pure, testée.
     */
    static boolean gagneParForfait(Phase phase, boolean seul, int presents) {
        return !seul && presents == 1 && phase != Phase.RESULTATS && phase != Phase.FINIE;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        if (resultat != null) {
            return resultat;
        }
        return seul() ? Classement.Resultat.sansGagnant("Entraînement terminé") : Classement.Resultat.aucun();
    }

    @Override
    public void elimine(Participant part, @Nullable Player killer) {
        // un joueur parti : on ne touche qu'à ce que le jeu lui montre (barre, heure), jamais à son état
        Player pl = Bukkit.getPlayer(part.id());
        if (pl != null) {
            pl.hideBossBar(barre);
            pl.resetPlayerTime();
        }
        barreVue.remove(part.id());
        choixTheme.remove(part.id());
        if (phase == Phase.VOTE && part.numero() == parcelleVotee && part.statut() == Participant.Statut.PARTI) {
            annoncer("<gold>Build Battle</gold> <gray>: le bâtisseur de cette parcelle est parti, on passe à la suivante.");
            phaseJusqua = System.currentTimeMillis();
        }
    }

    @Override
    public void nettoyer() {
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.hideBossBar(barre);
            }
        }
        barreVue.clear();
        for (Ici i : ici()) {
            i.p().resetPlayerTime();
        }
        for (TextDisplay td : etiquettes.values()) {
            if (td.isValid()) {
                td.remove();
            }
        }
        etiquettes.clear();
    }

    // ════════════════════════════════════════════════════════════
    //  Blocs et créatures
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case BlockMultiPlaceEvent mp -> {
                boolean ok = !Interdits.objet(mp.getBlockPlaced().getType()) && mp.getReplacedBlockStates().stream()
                        .allMatch(s -> peutConstruire(p, s.getX(), s.getY(), s.getZ()));
                if (!ok) {
                    mp.setCancelled(true);
                    horsParcelle(p);
                }
            }
            case BlockPlaceEvent pl -> {
                Block b = pl.getBlockPlaced();
                if (Interdits.objet(b.getType()) || !peutConstruire(p, b.getX(), b.getY(), b.getZ())) {
                    pl.setCancelled(true);
                    horsParcelle(p);
                }
            }
            case BlockBreakEvent br -> {
                Block b = br.getBlock();
                if (!peutConstruire(p, b.getX(), b.getY(), b.getZ())) {
                    br.setCancelled(true);
                    horsParcelle(p);
                } else {
                    br.setDropItems(false);
                    br.setExpToDrop(0);
                }
            }
            default -> {
            }
        }
    }

    void horsParcelle(Player p) {
        if (phase == Phase.CONSTRUCTION) {
            rappeler(p, "<yellow>Tu ne peux construire que sur ta parcelle</yellow> <gray>(dans son cadre, jusqu'à "
                    + HAUTEUR_TEXTE + ")");
        }
    }

    static final String HAUTEUR_TEXTE = CarteQG.HAUTEUR + " blocs de haut";

    /** Combien d'entités (créatures, supports d'armure, cadres, véhicules…) sur cette parcelle. */
    int entites(int parcelle) {
        Parcelle pc = carte.parcelles().get(parcelle);
        BoundingBox box = new BoundingBox(pc.minX(), pc.sol(), pc.minZ(), pc.maxX() + 1, pc.haut() + 2, pc.maxZ() + 1);
        int n = 0;
        for (Entity en : partie.world().getNearbyEntities(box)) {
            if (!(en instanceof Player) && !(en instanceof Display)) {
                n++;
            }
        }
        return n;
    }

    /** Une entité peut-elle apparaître là (pendant la construction, dans une parcelle, sans dépasser la limite) ? */
    boolean placePourUneEntite(Location at) {
        if (phase != Phase.CONSTRUCTION) {
            return false;
        }
        int i = parcelleA(at.getBlockX(), at.getBlockY(), at.getBlockZ());
        return i >= 0 && entites(i) < reglages.entitesMax();
    }

    int entitesMax() {
        return reglages.entitesMax();
    }

    @Override
    public boolean accepteCreature(CreatureSpawnEvent event) {
        CreatureSpawnEvent.SpawnReason r = event.getSpawnReason();
        boolean parUnJoueur = r == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG || r == CreatureSpawnEvent.SpawnReason.DEFAULT
                || r == CreatureSpawnEvent.SpawnReason.BUCKET || r.name().startsWith("BUILD_");
        if (!parUnJoueur || Interdits.creature(event.getEntityType()) || !placePourUneEntite(event.getLocation())) {
            return false;
        }
        if (event.getEntity() instanceof Mob mob) {
            // une statue : elle ne bouge pas, ne fait pas de bruit, ne sort jamais de la parcelle
            mob.setAI(false);
            mob.setSilent(true);
        }
        return true;
    }

    // ════════════════════════════════════════════════════════════
    //  Objets : thèmes, notes, options de la parcelle
    // ════════════════════════════════════════════════════════════

    /** Le rôle d'un objet du Build Battle (« options », « note:SUPERBE », « theme:1 »), null pour un autre objet. */
    static @Nullable String role(@Nullable ItemStack it) {
        if (it == null || it.isEmpty() || !it.hasItemMeta()) {
            return null;
        }
        return it.getPersistentDataContainer().get(Keys.of(OBJET), PersistentDataType.STRING);
    }

    private static ItemStack objet(Material m, String nom, String role, boolean brille, String... lore) {
        ItemStack it = ItemStack.of(m);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
        List<Component> l = new ArrayList<>();
        for (String s : lore) {
            l.add(Msg.mm("<!i>" + s));
        }
        it.setData(DataComponentTypes.LORE, ItemLore.lore(l));
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().build());
        if (brille) {
            it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, role));
        Keys.markCustom(it);
        return it;
    }

    static ItemStack options() {
        return objet(Material.NETHER_STAR, "<gradient:#8ec5fc:#e0c3fc>Ma parcelle</gradient> <gray>(clic droit)", OPTIONS,
                false, "<gray>Le sol, le biome et l'heure", "<gray>de ta parcelle.");
    }

    private void donnerThemes(Player p) {
        Integer choix = choixTheme.get(p.getUniqueId());
        for (int k = 0; k < proposes.size(); k++) {
            boolean c = choix != null && choix == k;
            p.getInventory().setItem(2 + 2 * k, objet(Material.PAPER, (c ? "<green>✔ " : "<white>") + esc(proposes.get(k)),
                    THEME + k, c, c ? "<green>Ton choix" : "<gray>Clic droit : voter pour ce thème"));
        }
    }

    private void donnerNotes(Player p, Votes.@Nullable Note choisie) {
        Votes.Note[] ns = Votes.Note.values();
        for (int k = 0; k < ns.length; k++) {
            Votes.Note n = ns[k];
            boolean c = n == choisie;
            Material m = Material.valueOf(n.couleur().toUpperCase(Locale.ROOT) + "_CONCRETE");
            p.getInventory().setItem(1 + k, objet(m, couleurNote(n) + (c ? "✔ " : "") + n.nom(), NOTE + n.name(), c,
                    "<gray>" + TextUtil.count(n.points(), "point", "points"), c ? "<green>Ton vote"
                            : "<gray>Clic droit : donner cette note"));
        }
    }

    static String couleurNote(Votes.Note n) {
        return switch (n) {
            case BOF -> "<red>";
            case PAS_MAL -> "<gold>";
            case BIEN -> "<yellow>";
            case TRES_BIEN -> "<green>";
            case SUPERBE -> "<aqua>";
            case LEGENDAIRE -> "<light_purple>";
        };
    }

    private static boolean aLesOptions(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (OPTIONS.equals(role(it))) {
                return true;
            }
        }
        return OPTIONS.equals(role(p.getItemOnCursor()));
    }

    /** Un clic avec un objet du jeu ; true s'il a été traité. */
    boolean utiliser(Player p, String role) {
        if (!partie.dansLArene(p)) {
            return false;
        }
        Participant part = partie.participant(p.getUniqueId());
        if (part == null || part.statut() == Participant.Statut.PARTI) {
            return false;
        }
        if (role.equals(OPTIONS)) {
            if (phase == Phase.CONSTRUCTION) {
                MenuParcelle menu = new MenuParcelle(this, part.numero());
                p.openInventory(menu.getInventory());
            }
            return true;
        }
        if (role.startsWith(THEME) && phase == Phase.THEME) {
            int k;
            try {
                k = Integer.parseInt(role.substring(THEME.length()));
            } catch (NumberFormatException e) {
                return true;
            }
            if (k >= 0 && k < proposes.size()) {
                choixTheme.put(p.getUniqueId(), k);
                donnerThemes(p);
                partie.cadre().msg().actionBar(p, "<gray>Tu votes pour <white>« " + esc(proposes.get(k)) + " »");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.5f);
            }
            return true;
        }
        if (role.startsWith(NOTE) && phase == Phase.VOTE) {
            if (part.numero() == parcelleVotee && !seul()) {
                rappeler(p, "<gray>C'est ta construction : les autres la notent.");
                return true;
            }
            Votes.Note n;
            try {
                n = Votes.Note.valueOf(role.substring(NOTE.length()));
            } catch (IllegalArgumentException e) {
                return true;
            }
            votes.voter(parcelleVotee, p.getUniqueId(), n);
            donnerNotes(p, n);
            partie.cadre().msg().actionBar(p, "<gray>Ton vote : " + couleurNote(n) + "« " + n.nom() + " »");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 0.6f + n.points() * 0.2f);
            return true;
        }
        return true;
    }

    // ════════════════════════════════════════════════════════════
    //  Options de la parcelle (appelées par le menu)
    // ════════════════════════════════════════════════════════════

    /** La parcelle (et sa position dans la carte) de ce joueur, s'il peut encore la changer. */
    private @Nullable Parcelle aChanger(Player p, int numero) {
        if (phase != Phase.CONSTRUCTION || !partie.dansLArene(p)) {
            return null;
        }
        Participant part = partie.participant(p.getUniqueId());
        if (part == null || part.statut() == Participant.Statut.PARTI || part.numero() != numero) {
            return null;
        }
        return parcelleDe(part);
    }

    /** Change le sol de la parcelle (toute la couche du sol). */
    boolean changerSol(Player p, int numero, String nom, BlockData data) {
        Parcelle pc = aChanger(p, numero);
        if (pc == null) {
            return false;
        }
        World w = partie.world();
        for (int x = pc.minX(); x <= pc.maxX(); x++) {
            for (int z = pc.minZ(); z <= pc.maxZ(); z++) {
                w.getBlockAt(x, pc.sol(), z).setBlockData(data, false);
            }
        }
        sols.put(numero, nom);
        return true;
    }

    /** Change le biome de la parcelle (couleurs de l'herbe, des feuilles, de l'eau, du ciel). */
    boolean changerBiome(Player p, int numero, String nom, org.bukkit.block.Biome biome) {
        Parcelle pc = aChanger(p, numero);
        if (pc == null) {
            return false;
        }
        World w = partie.world();
        for (int x = pc.minX(); x <= pc.maxX(); x++) {
            for (int z = pc.minZ(); z <= pc.maxZ(); z++) {
                for (int y = pc.sol() - 4; y <= pc.haut() + 4; y += 4) {
                    w.setBiome(x, y, z, biome);
                }
            }
        }
        for (int cx = pc.minX() >> 4; cx <= pc.maxX() >> 4; cx++) {
            for (int cz = pc.minZ() >> 4; cz <= pc.maxZ() >> 4; cz++) {
                w.refreshChunk(cx, cz);
            }
        }
        biomes.put(numero, nom);
        return true;
    }

    /** Change l'heure de la parcelle (le bâtisseur la voit tout de suite, les votants la verront au vote). */
    boolean changerHeure(Player p, int numero, long ticks) {
        if (aChanger(p, numero) == null) {
            return false;
        }
        heures.put(numero, ticks);
        heure(p, ticks);
        return true;
    }

    /** Les choix faits pour une parcelle (pour le menu) : sol, biome, heure. */
    @Nullable String sol(int numero) {
        return sols.get(numero);
    }

    @Nullable String biome(int numero) {
        return biomes.get(numero);
    }

    long heure(int numero) {
        return heures.getOrDefault(numero, MIDI);
    }

    private static void heure(Player p, long ticks) {
        p.setPlayerTime(ticks, false);
    }

    // ════════════════════════════════════════════════════════════
    //  Tableau, textes
    // ════════════════════════════════════════════════════════════

    @Override
    public @Nullable String ligneTemps(long now) {
        String t = minutes(Math.max(0, (phaseJusqua - now + 999) / 1000));
        return switch (phase) {
            case THEME -> "<#8ec5fc>Vote du thème :</#8ec5fc> <white>" + t;
            case CONSTRUCTION -> "<#8ec5fc>Construction :</#8ec5fc> <white>" + t;
            case VOTE -> "<#8ec5fc>Vote :</#8ec5fc> <white>" + t;
            case RESULTATS, FINIE -> "<gold>Résultats";
        };
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        return "<green>●</green> <white>" + TextUtil.count(vivants, "joueur", "joueurs");
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        Participant part = partie.participant(viewer.getUniqueId());
        switch (phase) {
            case THEME -> {
                out.add("");
                out.add("<gold>Thèmes proposés");
                Map<String, Integer> v = Themes.voixParTheme(proposes, choixTheme);
                for (String th : proposes) {
                    int n = v.getOrDefault(th, 0);
                    out.add("<white>" + esc(th) + (n > 0 ? " <gray>(" + n + ")" : ""));
                }
            }
            case CONSTRUCTION -> {
                out.add("");
                out.add("<gold>Thème");
                out.add("<white>" + esc(theme));
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    out.add("");
                    out.add("<gray>Ta parcelle : <white>n° " + numeros.getOrDefault(part.numero(), 1));
                }
            }
            case VOTE -> {
                out.add("");
                out.add("<gold>Thème : <white>" + esc(theme));
                out.add("<gray>Parcelle <white>" + numeros.getOrDefault(parcelleVotee, 1) + "</white> sur <white>"
                        + ordre.size());
                if (part != null && part.numero() == parcelleVotee && !seul()) {
                    out.add("<light_purple>C'est ta construction");
                } else if (part != null) {
                    Votes.Note n = votes.vote(parcelleVotee, viewer.getUniqueId());
                    out.add("<gray>Ton vote : " + (n == null ? "<white>pas encore" : couleurNote(n) + n.nom()));
                }
            }
            case RESULTATS, FINIE -> {
                out.add("");
                for (Votes.Ligne l : classement.stream().limit(5).toList()) {
                    out.add("<white>" + Votes.place(l.place()) + " " + esc(l.nom()) + " <gold>" + l.points());
                }
            }
        }
        return out;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Votes.Ligne l = ligneDe(viewer.getUniqueId());
        if (l == null) {
            return null;
        }
        if (seul()) {
            Votes.Note n = votes.vote(l.parcelle(), viewer.getUniqueId());
            return "<gray>Entraînement sur « " + esc(theme) + " » : " + (n == null
                    ? "tu ne l'as pas notée (« Bien » par défaut, 3 points)."
                    : "tu l'as notée <white>« " + n.nom() + " »</white> (" + TextUtil.count(n.points(), "point", "points") + ").");
        }
        StringBuilder detail = new StringBuilder();
        for (Votes.Note n : Votes.Note.values()) {
            Integer c = l.notes().get(n);
            if (c != null && c > 0) {
                detail.append(detail.isEmpty() ? "" : ", ").append(c).append(" « ").append(n.nom()).append(" »");
            }
        }
        return "<gray>Ta construction : <white>" + TextUtil.count(l.points(), "point", "points") + "</white>, <white>"
                + Votes.place(l.place()) + " place</white> sur " + classement.size() + "." + (detail.isEmpty() ? ""
                : " Tes notes : " + detail + ".");
    }

    private Votes.@Nullable Ligne ligneDe(UUID id) {
        for (Votes.Ligne l : classement) {
            if (l.batisseur().equals(id)) {
                return l;
            }
        }
        return null;
    }

    static String titrePlace(int place, boolean exAequo) {
        String s = switch (place) {
            case 1 -> "<gold><b>1re place !</b>";
            case 2 -> "<white><b>2e place</b>";
            case 3 -> "<#e0a96d><b>3e place</b>";
            default -> "<gray>" + Votes.place(place) + " place";
        };
        return exAequo ? s.replace("!", "ex æquo !") : s;
    }

    static String sousTitrePlace(int place) {
        return switch (place) {
            case 1 -> "<yellow>Ta construction remporte la partie";
            case 2, 3 -> "<gray>Sur le podium !";
            default -> "<gray>Bien joué !";
        };
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    private static String esc(String s) {
        return Msg.mini().escapeTags(s);
    }

    /** « 1:05 ». */
    static String minutes(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    /** « 5 min », « 2 min 30 s », « 45 s ». */
    static String minutesTexte(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        if (m == 0) {
            return s + " s";
        }
        return m + " min" + (s == 0 ? "" : " " + s + " s");
    }

    /** Pour le banc et le diagnostic : la parcelle notée en ce moment (-1 sinon). */
    int parcelleVotee() {
        return parcelleVotee;
    }

    Votes votesEnregistres() {
        return votes;
    }

    List<Votes.Ligne> classement() {
        return classement;
    }

    Map<Integer, Integer> numeros() {
        return numeros;
    }
}
