package fr.leqg.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.espace.Espaces;
import fr.leqg.loupgarou.coeur.Attente;
import fr.leqg.loupgarou.coeur.Cause;
import fr.leqg.loupgarou.coeur.Compositions;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Horloge;
import fr.leqg.loupgarou.coeur.Lieux;
import fr.leqg.loupgarou.coeur.Maison;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.Mort;
import fr.leqg.loupgarou.coeur.Morts;
import fr.leqg.loupgarou.coeur.ObjetJeu;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Pause;
import fr.leqg.loupgarou.coeur.Point;
import fr.leqg.loupgarou.coeur.Role;
import fr.leqg.loupgarou.coeur.Victoire;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Module « loupgarou » : le Loup-Garou en temps réel dans la survie (docs/dev/LOUP-GAROU.md). Ce n'est pas un mini-jeu :
 * c'est une couche posée sur la survie, qui ne téléporte personne et ne touche ni aux inventaires (hors objets du
 * jeu), ni aux progrès, ni aux recettes.
 *
 * <p>Étapes livrées ici : les lieux (maisons, entrées, mairie, gardés dans data.yml, {@code modules.loupgarou}), la
 * préparation (création, inscriptions, réglages, lancement, distribution secrète, objets du jeu donnés et retirés)
 * et l'horloge (le temps de la partie suit l'heure du monde, avec rattrapage). La partie vit dans
 * {@code plugins/LEQG/loupgarou/partie.yml} (écriture atomique, .bak). Thread principal uniquement.</p>
 */
public final class LoupGarouModule implements Module {

    /** Au plus ce nombre d'étapes rattrapées par seconde (un saut de plusieurs jours se rattrape en quelques secondes). */
    private static final int ETAPES_PAR_CONTROLE = 32;

    /** Marques de la pause (§ 10.2) : sa raison, le jour où elle a commencé, la reprise attendue à l'aube. */
    static final String PAUSE = "pause";
    static final String PAUSE_REDEMARRAGE = "redemarrage";
    static final String PAUSE_MANUELLE = "manuelle";
    static final String PAUSE_JOUR = "pause-jour";
    static final String REPRISE_AUBE = "reprise-aube";
    /** Secondes passées en pause, serveur allumé : au-delà de {@link Pause#MAX_SECONDES}, la partie est arrêtée. */
    static final String PAUSE_SECONDES = "pause-secondes";
    /** Marque « absent-&lt;uuid&gt; » : heure de l'horloge du jeu où un vivant s'est déconnecté. */
    static final String ABSENT = "absent-";

    private final LeqgPlugin plugin;
    private ReglagesLG reglages = ReglagesLG.defaut();
    private List<String> avertissements = List.of();
    private Horloge horloge = new Horloge(Horloge.Heures.DEFAUT);
    private final Map<UUID, Maison> maisons = new LinkedHashMap<>();
    private @Nullable Point mairie;
    /** Joueurs à remontrer sur squaremap à leur connexion (hors ligne à la fin de la partie). */
    private final java.util.Set<UUID> squaremapARendre = new java.util.LinkedHashSet<>();
    private final ObjetsLG objets = new ObjetsLG();
    private Deguisements deguisements;
    private Tombes tombes;
    private GardeLG garde;
    private JeuLG jeu;
    private BukkitTask tacheActions;
    private PartieStore store;
    private @Nullable PartieLG partie;
    /** Dernière erreur d'écriture ou de lecture de partie.yml (pour /leqg diag), null si tout va bien. */
    private @Nullable String erreurDisque;
    private final Random hasard = new Random();
    private Listener ecouteur;
    private BukkitTask tache;
    private long derniereEcriture;
    /** L'heure du monde écrite la dernière fois dans partie.yml. */
    private long mondeEcrit;
    private boolean enabled;

    public LoupGarouModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "loupgarou";
    }

    // ════════════════════════════════════════════════════════════
    //  data.yml : maisons et mairie
    // ════════════════════════════════════════════════════════════

    @Override
    public void load(ConfigurationSection data) {
        maisons.clear();
        ConfigurationSection ms = data.getConfigurationSection("maisons");
        if (ms != null) {
            for (String k : ms.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(k);
                    Object v = ms.get(k);
                    Maison m = v instanceof ConfigurationSection s ? Maison.depuisMap(enMap(s)) : null;
                    if (m != null) {
                        maisons.put(id, m);
                    }
                } catch (IllegalArgumentException ignored) {
                    // identifiant abîmé : ignoré
                }
            }
        }
        Object m = data.get("mairie");
        mairie = m instanceof ConfigurationSection s ? Point.depuisMap(enMap(s)) : null;
        squaremapARendre.clear();
        for (String u : data.getStringList("squaremap-a-rendre")) {
            try {
                squaremapARendre.add(UUID.fromString(u));
            } catch (IllegalArgumentException ignored) {
                // identifiant abîmé : ignoré
            }
        }
    }

    @Override
    public void save(ConfigurationSection data) {
        ConfigurationSection ms = data.createSection("maisons");
        maisons.forEach((id, m) -> ms.createSection(id.toString(), m.versMap()));
        if (mairie != null) {
            data.createSection("mairie", mairie.versMap());
        }
        List<String> ar = new ArrayList<>();
        for (UUID u : squaremapARendre) {
            ar.add(u.toString());
        }
        data.set("squaremap-a-rendre", ar.isEmpty() ? null : ar);
    }

    /** Une section YAML en Map simple (récursivement). */
    static Map<String, Object> enMap(ConfigurationSection s) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : s.getKeys(false)) {
            Object v = s.get(k);
            out.put(k, v instanceof ConfigurationSection c ? enMap(c) : v);
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Cycle de vie
    // ════════════════════════════════════════════════════════════

    @Override
    public void enable() {
        try {
            lireReglages();
            deguisements = new Deguisements(plugin);
            tombes = new Tombes(plugin);
            garde = new GardeLG(plugin, this);
            jeu = new JeuLG(plugin, this);
            store = new PartieStore(new File(plugin.getDataFolder(), "loupgarou"));
            chargerPartie();
            enabled = true;
            ecouteur = new Ecouteur();
            plugin.getServer().getPluginManager().registerEvents(ecouteur, plugin);
            plugin.getServer().getPluginManager().registerEvents(garde, plugin);
            plugin.getServer().getPluginManager().registerEvents(jeu, plugin);
            if (plugin.survie() != null && plugin.isModuleActive("survie")) {
                plugin.survie().crochetNomListe(p -> Deguisements.nomDansLaListe(partie, p));
            }
            plugin.calqueJeu(new CalqueLG(this)); // le chat et le vocal (§ 7)
            CommandesLG.enregistrer(plugin, this);
            tache = Bukkit.getScheduler().runTaskTimer(plugin, this::controle, 20L, 20L);
            tacheActions = Bukkit.getScheduler().runTaskTimer(plugin, this::actions, 23L, 5L);
            Bukkit.getScheduler().runTask(plugin, this::nettoyerTombes);
        } catch (RuntimeException | Error e) {
            disable();
            throw e;
        }
    }

    @Override
    public void disable() {
        enabled = false;
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
        if (tacheActions != null) {
            tacheActions.cancel();
            tacheActions = null;
        }
        if (ecouteur != null) {
            HandlerList.unregisterAll(ecouteur);
            ecouteur = null;
        }
        if (garde != null) {
            HandlerList.unregisterAll(garde);
        }
        if (jeu != null) {
            HandlerList.unregisterAll(jeu);
            try {
                jeu.cacherBarres();
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[loupgarou] Barres non cachées : " + e);
            }
        }
        if (plugin.survie() != null) {
            plugin.survie().crochetNomListe(null);
        }
        plugin.calqueJeu(null);
        try {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getOpenInventory().getTopInventory().getHolder() instanceof MenuLG) {
                    p.closeInventory();
                }
            }
        } catch (RuntimeException e) {
            plugin.getLogger().warning("[loupgarou] Menus non fermés : " + e);
        }
        if (partie != null && store != null) {
            ecrire();
        }
    }

    @Override
    public void reload() {
        lireReglages();
    }

    private void lireReglages() {
        List<String> av = new ArrayList<>();
        ReglagesLG r;
        try {
            r = ReglagesLG.lire(plugin.loadModuleConfig("loupgarou.yml"), av::add);
        } catch (RuntimeException e) {
            av.add("loupgarou.yml illisible (" + e.getMessage() + ") : réglages par défaut");
            r = ReglagesLG.lire(new MemoryConfiguration(), w -> { });
        }
        for (String w : av) {
            plugin.getLogger().warning("[loupgarou] " + w);
        }
        avertissements = List.copyOf(av);
        reglages = r;
        horloge = new Horloge(r.heures());
    }

    /** Relit partie.yml au démarrage. Un fichier illisible est mis de côté : on repart sans partie. */
    private void chargerPartie() {
        PartieStore.Chargement c = store.charger();
        partie = c.partie();
        switch (c.statut()) {
            case AUCUNE, OK -> {
            }
            case RESTAUREE -> {
                erreurDisque = "partie.yml abîmé, version précédente relue (" + c.erreur() + ")";
                plugin.getLogger().warning("[loupgarou] " + erreurDisque);
            }
            case ILLISIBLE -> {
                File cote = store.mettreDeCote(LocalDateTime.now());
                erreurDisque = "partie.yml et sa sauvegarde illisibles (" + c.erreur() + ") : partie abandonnée"
                        + (cote == null ? "" : ", fichier mis de côté : " + cote.getName())
                        + ". Les objets du jeu sont retirés à la connexion de chacun.";
                plugin.getLogger().severe("[loupgarou] " + erreurDisque);
                Bukkit.getScheduler().runTask(plugin, this::nettoyageVisible);
            }
        }
        if (partie != null && partie.etat() == PartieLG.Etat.FINIE) {
            terminer(); // arrêté pendant la fin : on finit de ranger
        } else if (partie != null) {
            if (partie.lancee() && !partie.pause()) {
                // § 10.2 : après un redémarrage (ou un plantage), la partie attend /lg reprendre ; les étapes manquées
                // seront alors jouées dans l'ordre
                partie.pause(true);
                partie.marque(PAUSE, PAUSE_REDEMARRAGE);
                ecrire();
            }
            recalerHeure();
            plugin.getLogger().info("[loupgarou] Partie relue : " + etatCourt()
                    + (partie.lancee() ? " — en attente de /lg reprendre (organisateur ou admin)." : ""));
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    remettreEnOrdre(p);
                }
            });
        }
    }

    /**
     * Après un plantage, le monde repart de sa dernière sauvegarde : son heure peut avoir reculé de quelques minutes
     * par rapport à ce que la partie avait vu. Sans rien faire, l'horloge du jeu prendrait ce recul pour un saut d'un
     * jour en avant. On rend donc au monde l'heure qu'il avait avant l'arrêt (au plus deux jours d'écart).
     */
    private void recalerHeure() {
        World w = monde();
        if (w == null || partie == null || !partie.lancee()) {
            return;
        }
        long maintenant = w.getFullTime();
        long avant = partie.monde();
        if (avant > maintenant && avant - maintenant <= 2 * Horloge.JOUR) {
            w.setFullTime(avant);
            plugin.getLogger().info("[loupgarou] L'heure du monde avait reculé au redémarrage (dernière sauvegarde du"
                    + " monde) : remise à " + Horloge.heureDuJour(avant) + " comme avant l'arrêt (" + (avant - maintenant)
                    + " ticks).");
        }
    }

    /** Écrit la partie sur le disque (atomique). Jamais d'exception. */
    void ecrire() {
        if (partie == null) {
            return;
        }
        try {
            store.ecrire(partie);
            derniereEcriture = System.currentTimeMillis();
            mondeEcrit = partie.monde();
            if (erreurDisque != null && erreurDisque.startsWith("écriture")) {
                erreurDisque = null;
            }
        } catch (IOException | RuntimeException e) {
            erreurDisque = "écriture de partie.yml impossible : " + e;
            plugin.getLogger().log(Level.SEVERE, "[loupgarou] Partie non écrite sur le disque", e);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Accès
    // ════════════════════════════════════════════════════════════

    public ReglagesLG reglages() {
        return reglages;
    }

    public @Nullable PartieLG partie() {
        return partie;
    }

    public ObjetsLG objets() {
        return objets;
    }

    public Map<UUID, Maison> maisons() {
        return maisons;
    }

    public @Nullable Point mairie() {
        return mairie;
    }

    Horloge horloge() {
        return horloge;
    }

    JeuLG jeu() {
        return jeu;
    }

    Deguisements deguisements() {
        return deguisements;
    }

    Tombes tombes() {
        return tombes;
    }

    LeqgPlugin plugin() {
        return plugin;
    }

    /** Ce joueur participe-t-il à une partie lancée (et ne l'a pas quittée) ? */
    public boolean enJeu(UUID id) {
        if (partie == null || !partie.lancee()) {
            return false;
        }
        Habitant h = partie.habitant(id);
        return h != null && !h.parti();
    }

    /** L'organisateur de la partie, ou un admin. */
    boolean peutOrganiser(CommandSender s) {
        if (s.hasPermission("leqg.admin") || !(s instanceof Player p)) {
            return true;
        }
        return partie != null && partie.hote().equals(p.getUniqueId());
    }

    /** Le monde où se joue la partie : celui de la mairie. */
    @Nullable World monde() {
        return mairie == null ? null : Bukkit.getWorld(mairie.monde());
    }

    static Point point(Location l) {
        return new Point(l.getWorld().getName(), l.getX(), l.getY(), l.getZ());
    }

    /** La Surface d'un monde de survie (là où se déclarent les lieux et où l'on rejoint une partie). */
    boolean surface(Player p) {
        World w = p.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL || Espaces.isMiniJeux(p)) {
            return false;
        }
        if (plugin.isModuleActive("survie") && plugin.survie() != null) {
            return plugin.survie().isSurvivalWorld(w);
        }
        return !Bukkit.getWorlds().isEmpty() && Bukkit.getWorlds().getFirst().equals(w);
    }

    String nom(UUID id) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            return p.getName();
        }
        if (partie != null && partie.participe(id)) {
            return partie.nom(id);
        }
        String n = plugin.state().nameOf(id);
        return n == null || n.equals("?") ? "un joueur" : n;
    }

    /** Envoie un message à tous les participants en ligne. */
    void aux(String texte, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... r) {
        if (partie == null) {
            return;
        }
        for (UUID id : partie.ids()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                plugin.msg().send(p, texte, r);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Lieux
    // ════════════════════════════════════════════════════════════

    /** /maison : déclare (ou déplace) sa maison à l'endroit où l'on se tient. */
    String declarerMaison(Player p) {
        if (!surface(p)) {
            return "<red>Ta maison se déclare à la Surface du monde de survie, à l'intérieur de chez toi.";
        }
        if (enJeu(p.getUniqueId()) && !p.hasPermission("leqg.admin")) {
            return "<red>Pendant la partie, les maisons ne bougent plus.";
        }
        Point ici = point(p.getLocation());
        Map<String, Maison> autres = new LinkedHashMap<>();
        maisons.forEach((id, m) -> {
            if (!id.equals(p.getUniqueId())) {
                autres.put(nom(id), m);
            }
        });
        String refus = reglages.lieux().refusMaison(ici, autres, mairie);
        if (refus != null) {
            return "<red>" + refus;
        }
        Maison avant = maisons.get(p.getUniqueId());
        Point entree = avant == null ? null : avant.entree();
        Maison m = new Maison(ici, null);
        boolean entreeGardee = entree != null && reglages.lieux().refusEntree(m, entree) == null;
        maisons.put(p.getUniqueId(), new Maison(ici, entreeGardee ? entree : null));
        plugin.state().markDirty();
        String suite = entreeGardee ? " <gray>Ton entrée reste où elle était."
                : " <gray>Va maintenant devant ta porte et tape <white>/entree</white>.";
        return "<green>🏠 Ta maison est ici</green> <dark_gray>(" + ici.texte() + ", zone de " + reglages.lieux().rayonMaison()
                + " blocs autour).</dark_gray>" + suite;
    }

    /** /entree : déclare l'entrée de sa maison, devant la porte. */
    String declarerEntree(Player p) {
        Maison m = maisons.get(p.getUniqueId());
        if (m == null) {
            return "<red>Déclare d'abord ta maison : entre chez toi et tape <white>/maison</white>.";
        }
        if (enJeu(p.getUniqueId()) && !p.hasPermission("leqg.admin")) {
            return "<red>Pendant la partie, les entrées ne bougent plus.";
        }
        Point ici = point(p.getLocation());
        String refus = reglages.lieux().refusEntree(m, ici);
        if (refus != null) {
            return "<red>" + refus;
        }
        maisons.put(p.getUniqueId(), m.avecEntree(ici));
        plugin.state().markDirty();
        return "<green>🚪 L'entrée de ta maison est ici</green> <dark_gray>(" + ici.texte() + ")</dark_gray> <gray>: c'est"
                + " là qu'on viendra frapper.";
    }

    /** /maison retirer. */
    String retirerMaison(Player p) {
        if (enJeu(p.getUniqueId()) || (partie != null && partie.participe(p.getUniqueId()))) {
            return "<red>Tu es inscrit à une partie : ta maison ne peut pas être retirée maintenant.";
        }
        return maisons.remove(p.getUniqueId()) == null ? "<gray>Tu n'avais pas de maison déclarée."
                : retire(p);
    }

    private String retire(Player p) {
        plugin.state().markDirty();
        return "<green>Ta maison est retirée.";
    }

    /** /mairie : pose (ou déplace) la mairie. */
    String declarerMairie(Player p) {
        if (!surface(p)) {
            return "<red>La mairie se pose à la Surface du monde de survie.";
        }
        if (mairie != null && !peutOrganiser(p)) {
            return "<red>La mairie existe déjà (" + mairie.texte() + ") : seul l'organisateur de la partie ou un admin"
                    + " peut la déplacer.";
        }
        if (partie != null && partie.lancee() && !p.hasPermission("leqg.admin") && !partie.hote().equals(p.getUniqueId())) {
            return "<red>Pendant la partie, seul l'organisateur ou un admin peut déplacer la mairie.";
        }
        Point ici = point(p.getLocation());
        Map<String, Maison> toutes = new LinkedHashMap<>();
        maisons.forEach((id, m) -> toutes.put(nom(id), m));
        String refus = reglages.lieux().refusMairie(ici, toutes);
        if (refus != null) {
            return "<red>" + refus;
        }
        mairie = ici;
        plugin.state().markDirty();
        return "<green>🔔 La mairie est ici</green> <dark_gray>(" + ici.texte() + ", zone de " + reglages.lieux().rayonMairie()
                + " blocs)</dark_gray> <gray>: c'est là qu'on se retrouve au son de la cloche et qu'on vote.";
    }

    /** « à 120 blocs, au nord-est » depuis ce joueur, ou « dans un autre monde ». */
    static String ouEst(@Nullable Player de, Point vers) {
        if (de == null) {
            return vers.texte() + " (" + vers.monde() + ")";
        }
        Point ici = point(de.getLocation());
        double d = ici.distance2D(vers);
        if (Double.isInfinite(d)) {
            return "dans un autre monde";
        }
        if (d < 2) {
            return "ici même";
        }
        long n = Math.round(d);
        return "à " + TextUtil.count(n, "bloc", "blocs") + ", " + Lieux.direction(ici, vers);
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation
    // ════════════════════════════════════════════════════════════

    /** /lg creer [mode] : une seule partie à la fois. */
    void creer(Player p, @Nullable Mode mode) {
        if (partie != null) {
            plugin.msg().send(p, "<red>Une partie existe déjà (" + etatCourt() + "). <white>/lg rejoindre</white> pour"
                    + " la rejoindre.");
            return;
        }
        Mode m = mode == null ? reglages.modeParDefaut() : mode;
        String id = "lg-" + LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        partie = new PartieLG(id, p.getUniqueId(), m, m.options(reglages.zoneRayon()), System.currentTimeMillis());
        partie.perso(reglages.compositions().pour(Mode.NORMAL, 6));
        ecrire();
        plugin.getLogger().info("[loupgarou] " + p.getName() + " crée une partie (mode " + m.nom() + ").");
        Bukkit.getServer().sendMessage(Msg.mm("<dark_red>🐺</dark_red> <white><n></white> <gray>prépare une partie de"
                        + " <dark_red>Loup-Garou</dark_red> (mode <white><m></white>) !</gray> <click:run_command:'/lg rejoindre'>"
                        + "<green><u>[Rejoindre]</u></green></click> <click:run_command:'/lg regles'><gray><u>[Règles]</u></gray></click>",
                Msg.p("n", p.getName()), Msg.p("m", m.nom())));
        String refus = refusRejoindre(p);
        if (refus == null) {
            inscrire(p);
        } else {
            plugin.msg().send(p, "<gray>Tu organises la partie, mais tu n'es pas encore inscrit : " + refus);
        }
        ouvrirMenu(p);
    }

    /** Pourquoi ce joueur ne peut pas rejoindre (MiniMessage), ou null. */
    @Nullable String refusRejoindre(Player p) {
        if (partie == null) {
            return "<red>Aucune partie en préparation. <white>/lg creer</white> pour en lancer une.";
        }
        if (partie.lancee()) {
            return "<red>La partie a déjà commencé : attends la prochaine !";
        }
        if (partie.participe(p.getUniqueId())) {
            return "<gray>Tu es déjà inscrit.";
        }
        if (partie.habitants().size() >= reglages.joueursMax()) {
            return "<red>La partie est complète (" + reglages.joueursMax() + " joueurs).";
        }
        if (Espaces.isMiniJeux(p) || EspaceService.marque(p)) {
            return "<red>Reviens d'abord en survie (<white>/survie</white>) pour rejoindre la partie.";
        }
        if (!surface(p)) {
            return "<red>Rejoins la partie depuis la Surface du monde de survie.";
        }
        if (!maisons.containsKey(p.getUniqueId())) {
            return "<red>Il te faut une maison : entre chez toi et tape <white>/maison</white>, puis devant ta porte"
                    + " <white>/entree</white>.";
        }
        return null;
    }

    /** /lg rejoindre. */
    void rejoindre(Player p) {
        String refus = refusRejoindre(p);
        if (refus != null) {
            plugin.msg().send(p, refus);
            return;
        }
        inscrire(p);
    }

    private void inscrire(Player p) {
        if (plugin.spy().isSpying(p.getUniqueId())) {
            plugin.spy().off(p.getUniqueId());
            plugin.msg().broadcast("<aqua>🎧</aqua> <gray><n> arrête le mode écoute pour jouer au Loup-Garou.",
                    Msg.p("n", p.getName()));
            plugin.getLogger().info("[Écoute] " + p.getName() + " a arrêté l'écoute (il joue au Loup-Garou).");
        }
        partie.inscrire(p.getUniqueId(), p.getName());
        ecrire();
        Maison m = maisons.get(p.getUniqueId());
        plugin.msg().send(p, "<green>Tu es inscrit à la partie de Loup-Garou.</green> <gray>Lis les règles :"
                + " <click:run_command:'/lg regles'><white><u>/lg regles</u></white></click>.");
        if (m != null && !m.complete()) {
            plugin.msg().send(p, "<gold>Il te manque ton entrée :</gold> <gray>va devant ta porte et tape"
                    + " <white>/entree</white> avant le lancement.");
        }
        aux("<dark_red>🐺</dark_red> <white><n></white> <gray>rejoint la partie (<c>).", Msg.p("n", p.getName()),
                Msg.p("c", TextesLG.inscrits(partie.habitants().size())));
        rafraichirMenus();
    }

    /** /lg quitter : se désinscrire, abandonner (vivant) ou rentrer en survie normale (mort). */
    void quitter(Player p) {
        if (partie == null || !partie.participe(p.getUniqueId())) {
            plugin.msg().send(p, "<gray>Tu ne participes à aucune partie.");
            return;
        }
        UUID id = p.getUniqueId();
        Habitant h = partie.habitant(id);
        if (!partie.lancee()) {
            partie.desinscrire(id);
            plugin.msg().send(p, "<gray>Tu n'es plus inscrit à la partie.");
            aux("<gray><n> se désinscrit (<c>).", Msg.p("n", p.getName()), Msg.p("c", TextesLG.inscrits(partie.habitants().size())));
            if (partie.hote().equals(id)) {
                if (partie.habitants().isEmpty()) {
                    plugin.msg().send(p, "<gray>Plus personne n'est inscrit : la partie est annulée.");
                    annulerSansMessage();
                    return;
                }
                partie.hote(partie.habitants().getFirst().id());
                aux("<gray><n> organise maintenant la partie.", Msg.p("n", partie.habitants().getFirst().nom()));
            }
            ecrire();
            rafraichirMenus();
            return;
        }
        if (h.parti()) {
            plugin.msg().send(p, "<gray>Tu as déjà quitté la partie.");
            return;
        }
        if (h.vivant()) {
            // abandon : carte retournée, aucun pouvoir ne se déclenche
            if (partie.etat() == PartieLG.Etat.EN_COURS) {
                Morts.tuer(partie, List.of(new Mort(id, Cause.ABANDON)), partie.jour());
                for (Attente a : new ArrayList<>(partie.attentes())) {
                    if (a.qui().equals(id)) {
                        Morts.expirer(partie, a, hasard);
                    }
                }
                Role r = h.role();
                aux("<dark_gray>☠</dark_gray> <white><n></white> <gray>a quitté le village. C'était <r>.",
                        Msg.p("n", p.getName()), Msg.p("r", r == null ? "un mystère" : r.article()));
                partie.raconter("Jour " + partie.jour() + " : " + p.getName() + " quitte le village (" + (r == null ? "?" : r.nom()) + ").");
            } else {
                partie.desinscrire(id); // les rôles ne sont pas encore distribués
                aux("<gray><n> quitte la partie avant la distribution des rôles.", Msg.p("n", p.getName()));
            }
        }
        if (partie.participe(id)) {
            partie.habitant(id).partir();
        }
        objets.retirer(p, x -> true);
        partie.oublier("objets", id);
        partie.aDonner(id, List.of());
        deguisements.defaire(p, partie);
        deguisements.visibilite(partie);
        rafraichirSurvie(p);
        plugin.msg().send(p, "<green>Tu as quitté la partie</green> <gray>: tes objets du jeu sont rendus, ta survie"
                + " continue normalement." + (partie.etat() == PartieLG.Etat.EN_COURS
                ? " Les vivants de la partie ne te verront ni ne t'entendront jusqu'à la fin ; les autres joueurs, si"
                + " (proximité, <white>!</white>, <white>/g</white>, <white>/msg</white>)." : ""));
        ecrire();
        verifierFin();
    }

    /** /lg annuler (avant le lancement). */
    void annuler(CommandSender s) {
        if (partie == null) {
            plugin.msg().send(s, "<gray>Aucune partie à annuler.");
            return;
        }
        if (!peutOrganiser(s)) {
            plugin.msg().send(s, "<red>Seul l'organisateur de la partie (ou un admin) peut l'annuler.");
            return;
        }
        if (partie.lancee()) {
            plugin.msg().send(s, "<red>La partie a commencé : pour l'arrêter, <white>/lg arreter</white>.");
            return;
        }
        aux("<gray>La partie de Loup-Garou est annulée par <n>.", Msg.p("n", s.getName()));
        annulerSansMessage();
        plugin.msg().send(s, "<green>Partie annulée.");
    }

    private void annulerSansMessage() {
        fermerMenus();
        try {
            store.effacer();
        } catch (IOException e) {
            plugin.getLogger().warning("[loupgarou] partie.yml non effacé : " + e);
        }
        partie = null;
    }

    /** /lg arreter : fin de partie sans vainqueur (organisateur ou admin). */
    void arreter(CommandSender s) {
        if (partie == null) {
            plugin.msg().send(s, "<gray>Aucune partie en cours.");
            return;
        }
        if (!peutOrganiser(s)) {
            plugin.msg().send(s, "<red>Seul l'organisateur de la partie (ou un admin) peut l'arrêter.");
            return;
        }
        if (!partie.lancee()) {
            annuler(s);
            return;
        }
        plugin.getLogger().info("[loupgarou] Partie arrêtée par " + s.getName() + ".");
        aux("<gold>La partie est arrêtée par <n>.", Msg.p("n", s.getName()));
        finir(PartieLG.Vainqueur.ARRET);
    }

    // ════════════════════════════════════════════════════════════
    //  Lancement et distribution
    // ════════════════════════════════════════════════════════════

    /**
     * Les raisons qui empêchent de lancer (phrases MiniMessage), vide si l'on peut lancer. Les avertissements (maison
     * loin de la mairie, rôle déconseillé) vont dans {@code conseils}.
     */
    List<String> refusLancer(List<String> conseils) {
        List<String> out = new ArrayList<>();
        int n = partie.habitants().size();
        if (n < reglages.joueursMin()) {
            out.add("Il faut au moins " + TextUtil.count(reglages.joueursMin(), "joueur", "joueurs") + " ("
                    + TextesLG.inscrits(n) + ").");
        }
        if (mairie == null) {
            out.add("Il n'y a pas de mairie : quelqu'un doit la poser avec <white>/mairie</white>.");
        } else if (monde() == null) {
            out.add("Le monde de la mairie (" + mairie.monde() + ") n'est pas chargé.");
        }
        for (Habitant h : partie.habitants()) {
            Player p = Bukkit.getPlayer(h.id());
            Maison m = maisons.get(h.id());
            if (p == null) {
                out.add(h.nom() + " n'est pas connecté.");
                continue;
            }
            if (Espaces.isMiniJeux(p) || EspaceService.marque(p)) {
                out.add(h.nom() + " est aux mini-jeux.");
            }
            if (m == null) {
                out.add("Il manque la maison de " + h.nom() + " (<white>/maison</white>).");
            } else if (!m.complete()) {
                out.add("Il manque l'entrée de " + h.nom() + " (<white>/entree</white>, devant sa porte).");
            } else if (mairie != null) {
                double d = m.centre().distance2D(mairie);
                if (Double.isInfinite(d)) {
                    out.add("La maison de " + h.nom() + " n'est pas dans le monde de la mairie.");
                } else if (d > reglages.lieux().distanceMax()) {
                    out.add("La maison de " + h.nom() + " est à " + Math.round(d) + " blocs de la mairie (au plus "
                            + reglages.lieux().distanceMax() + ").");
                } else if (d > Math.min(reglages.lieux().distanceAvertir(), partie.options().zoneRayon())) {
                    if (d > partie.options().zoneRayon()) {
                        out.add("La maison de " + h.nom() + " est hors de la zone de la partie (" + Math.round(d)
                                + " blocs, zone de " + partie.options().zoneRayon() + ").");
                    } else {
                        conseils.add("La maison de " + h.nom() + " est loin de la mairie (" + Math.round(d)
                                + " blocs) : la nuit est courte.");
                    }
                }
            }
        }
        List<Role> compo = partie.composition(reglages.compositions());
        if (n >= Compositions.MIN && n <= Compositions.MAX) {
            if (partie.mode() != Mode.PERSO && compo.isEmpty()) {
                out.add("Pas de composition pour " + n + " joueurs en mode " + partie.mode().nom() + ".");
            } else {
                for (String e : Compositions.erreurs(compo, n)) {
                    out.add(partie.mode() == Mode.PERSO ? "Composition : " + e : e);
                }
                conseils.addAll(Compositions.conseils(compo, n));
            }
        } else if (n > Compositions.MAX) {
            out.add("Pas plus de " + Compositions.MAX + " joueurs.");
        }
        return out;
    }

    /** /lg lancer. */
    void lancer(CommandSender s) {
        if (partie == null) {
            plugin.msg().send(s, "<red>Aucune partie. <white>/lg creer</white> pour en préparer une.");
            return;
        }
        if (!peutOrganiser(s)) {
            plugin.msg().send(s, "<red>Seul l'organisateur de la partie (<white><n></white>) ou un admin peut la lancer.",
                    Msg.p("n", nom(partie.hote())));
            return;
        }
        if (partie.lancee()) {
            plugin.msg().send(s, "<gray>La partie est déjà lancée.");
            return;
        }
        List<String> conseils = new ArrayList<>();
        List<String> refus = refusLancer(conseils);
        if (!refus.isEmpty()) {
            plugin.msg().send(s, "<red>Impossible de lancer la partie :");
            for (String r : refus) {
                plugin.msg().raw(s, "<red> • </red><gray>" + r);
            }
            return;
        }
        for (String c : conseils) {
            plugin.msg().send(s, "<gold>⚠</gold> <gray>" + c);
        }
        World w = monde();
        long t = w.getFullTime();
        partie.temps(t, t);
        partie.derniereEtape(t);
        // avant de rien changer : on note sur le disque ce qui sera fait (objets donnés à chacun)
        for (Habitant h : partie.habitants()) {
            partie.noter("objets", Map.of("joueur", h.id().toString()));
        }
        partie.etat(PartieLG.Etat.ATTENTE_AUBE);
        fermerMenus();
        plugin.getLogger().info("[loupgarou] Partie lancée par " + s.getName() + " : " + partie.habitants().size()
                + " joueurs, mode " + partie.mode().nom() + ".");
        if (Horloge.heureDuJour(t) < reglages.heures().rassemblement()) {
            ecrire();
            distribuer(t);
        } else {
            ecrire();
            long attente = Horloge.JOUR - Horloge.heureDuJour(t);
            aux("<dark_red>🐺 La partie est lancée !</dark_red> <gray>Les rôles seront distribués au lever du soleil"
                    + " (<d>). D'ici là, chacun chez soi…", Msg.p("d", TextesLG.dans(attente)));
        }
    }

    /** Distribue les rôles (secret), donne les objets du jeu, et le jour 1 commence. */
    void distribuer(long t) {
        List<Role> compo = partie.composition(reglages.compositions());
        partie.distribuer(compo, hasard);
        partie.jourZero(Horloge.jourAbsolu(t));
        partie.raconter("Jour 1 : distribution des rôles (" + Compositions.decrire(compo) + ").");
        ecrire();
        aux("<dark_red><bold>🐺 Les cartes sont distribuées.</bold></dark_red> <gray>Composition : <white><c></white>.",
                Msg.p("c", Compositions.decrire(compo)));
        for (Habitant h : partie.habitants()) {
            Player p = Bukkit.getPlayer(h.id());
            List<ObjetJeu> aDonner = PartieLG.objetsDe(h.role());
            if (p == null) {
                partie.aDonner(h.id(), aDonner);
                continue;
            }
            annoncerRole(p, h, true);
            List<ObjetJeu> restent = objets.donner(p, aDonner, partie.id());
            partie.aDonner(h.id(), restent);
            if (!restent.isEmpty()) {
                plugin.msg().send(p, TextesLG.enAttente(restent.size()));
            }
        }
        // on cache tout ce qui trahit (pseudos, barre de repérage, carte web, couleur dans la liste)
        for (Habitant h : partie.habitants()) {
            Player p = Bukkit.getPlayer(h.id());
            if (p != null) {
                deguisements.poser(p, partie);
            }
        }
        ecrire();
        rafraichirSurvie();
        for (Habitant vv : partie.avecRole(Role.VILLAGEOIS_VILLAGEOIS)) {
            aux("<green>👑 <white><n></white> est le Villageois-Villageois</green> <gray>: c'est sûr, il est du village.",
                    Msg.p("n", vv.nom()));
        }
        ecrire();
    }

    /** Montre son rôle au joueur, en privé (titre à la distribution, puis la carte dans le chat). */
    void annoncerRole(Player p, Habitant h, boolean titre) {
        Role r = h.role();
        if (r == null) {
            plugin.msg().send(p, "<gray>Les rôles ne sont pas encore distribués.");
            return;
        }
        if (titre) {
            String couleur = h.estLoup() ? "dark_red" : "green";
            plugin.msg().title(p, "<gray>Tu es…", "<" + couleur + "><bold>" + r.article(), 10, 70, 20);
            p.playSound(p.getLocation(), h.estLoup() ? Sound.ENTITY_WOLF_GROWL : Sound.BLOCK_BELL_USE, 0.7f, 1f);
        }
        List<String> autres = new ArrayList<>();
        for (Habitant l : partie.loups()) {
            if (!l.id().equals(h.id())) {
                autres.add(l.nom());
            }
        }
        for (String l : TextesLG.carte(r, autres, partie.options().voyanteVoitRole())) {
            plugin.msg().send(p, l);
        }
        if (!h.vivant()) {
            plugin.msg().send(p, "<dark_gray>☠ Tu es mort dans le jeu.");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Fin
    // ════════════════════════════════════════════════════════════

    /** Vérifie la victoire (partie en cours) et termine si besoin. */
    void verifierFin() {
        if (partie == null || partie.etat() != PartieLG.Etat.EN_COURS) {
            if (partie != null && partie.etat() == PartieLG.Etat.ATTENTE_AUBE && partie.habitants().isEmpty()) {
                finir(PartieLG.Vainqueur.ARRET);
            }
            return;
        }
        PartieLG.Vainqueur v = Victoire.verifier(partie);
        if (v != null) {
            finir(v);
        }
    }

    /** Fin de partie : cartes retournées, objets retirés, partie archivée. */
    void finir(PartieLG.Vainqueur v) {
        partie.finir(v);
        partie.raconter("Fin : " + v.texte() + ".");
        ecrire();
        aux("<gold><bold>🐺 Fin de la partie</bold></gold> <gray>— <white><v></white>.", Msg.p("v", v.texte()));
        List<String> roles = new ArrayList<>();
        for (Habitant h : partie.habitants()) {
            String r = h.role() == null ? "sans rôle" : h.role().nom();
            roles.add(h.nom() + " : " + r + (h.vivant() ? "" : " (mort)"));
            aux("<gray> • <white><n></white> était <r><e>", Msg.p("n", h.nom()),
                    Msg.p("r", h.role() == null ? "sans rôle" : h.role().article()), Msg.p("e", h.vivant() ? "" : " ☠"));
        }
        compterFin(v);
        // les rôles n'entrent dans le journal du serveur qu'à la fin
        plugin.getLogger().info("[loupgarou] Fin de la partie " + partie.id() + " : " + v.texte() + ". Rôles : "
                + String.join(", ", roles) + ".");
        // le chat écrit de la meute reste dans le journal du serveur, mais seulement à la fin (il trahirait les loups)
        for (String l : partie.recit()) {
            if (l.startsWith(MEUTE)) {
                plugin.getLogger().info("[loupgarou] " + l);
            }
        }
        terminer();
    }

    /**
     * Stats du QG (docs/dev/DISCORD.md § 5.2), seulement à la fin : pendant la partie, rien ne bouge (un chiffre qui
     * change en direct trahirait un loup). Une partie arrêtée par un admin ne compte pas.
     */
    private void compterFin(PartieLG.Vainqueur v) {
        if (v == PartieLG.Vainqueur.ARRET) {
            return;
        }
        try {
            // les villageois dévorés pendant la partie (comptés à chaque loup de la meute : trophée du dimanche)
            long devores = partie.habitants().stream().filter(x -> !x.vivant()
                    && x.causeMort() == fr.leqg.loupgarou.coeur.Cause.GRIFFE).count();
            for (Habitant h : partie.habitants()) {
                if (h.role() == null) {
                    continue;
                }
                java.util.UUID id = h.id();
                fr.leqg.core.stats.Compteurs.ajouter(id, "lg.parties", 1);
                if (h.estLoup() && devores > 0) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, "lg.devorations", devores);
                }
                if (!h.vivant() && h.causeMort() == fr.leqg.loupgarou.coeur.Cause.GRIFFE && h.mortJour() == 1) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, "lg.premiere-nuit", 1);
                }
                fr.leqg.core.stats.Compteurs.ajouter(id, "lg.role." + h.role().name().toLowerCase(java.util.Locale.ROOT), 1);
                boolean gagne = (v == PartieLG.Vainqueur.VILLAGE && h.camp() == fr.leqg.loupgarou.coeur.Camp.VILLAGE)
                        || (v == PartieLG.Vainqueur.LOUPS && h.camp() == fr.leqg.loupgarou.coeur.Camp.LOUPS);
                if (gagne) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, "lg.victoires", 1);
                    fr.leqg.core.stats.Compteurs.ajouter(id, "lg.victoires." + (h.camp() == fr.leqg.loupgarou.coeur.Camp.LOUPS
                            ? "loups" : "village"), 1);
                }
                if (h.vivant()) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, "lg.survies", 1);
                } else if (h.causeMort() != null) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, "lg.morts." + h.causeMort().name().toLowerCase(java.util.Locale.ROOT), 1);
                }
            }
        } catch (Throwable t) {
            plugin.getLogger().log(java.util.logging.Level.FINE, "[loupgarou] stats", t);
        }
    }

    /** Défait tout ce que la partie a posé, puis l'archive. */
    private void terminer() {
        if (partie == null) {
            return;
        }
        String id = partie.id();
        jeu.cacherBarres();
        defaireTout(partie);
        for (UUID u : partie.ids()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) {
                objets.retirer(p, x -> true);
                partie.oublier("objets", u);
            }
        }
        fermerMenus();
        try {
            File a = store.archiver(partie, LocalDateTime.now());
            plugin.getLogger().info("[loupgarou] Partie " + id + " archivée : loupgarou/historique/" + a.getName());
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "[loupgarou] Archive de la partie impossible", e);
            try {
                store.effacer();
            } catch (IOException ignored) {
                // rien de plus à faire
            }
        }
        partie = null;
        deguisements.visibilite(null);
        rafraichirSurvie();
    }

    /**
     * Défait tout ce que la partie a posé, connectés ou non : équipe d'origine rendue (par pseudo : ça marche hors
     * ligne), squaremap rétabli, barre de repérage, tombes retirées. Les objets des absents sont retirés à leur
     * connexion.
     */
    private void defaireTout(PartieLG p) {
        for (Map<String, String> e : new ArrayList<>(p.journal())) {
            try {
                switch (e.getOrDefault("type", "")) {
                    case "equipe" -> {
                        UUID u = UUID.fromString(e.get("joueur"));
                        Player pl = Bukkit.getPlayer(u);
                        if (pl != null) {
                            deguisements.defaire(pl, p);
                        } else {
                            rendreEquipe(e.get("nom"), e.getOrDefault("origine", ""));
                            p.oublier("equipe", u);
                            p.oublier("repere", u); // modificateur passager : parti avec la déconnexion
                        }
                    }
                    case "squaremap" -> {
                        UUID u = UUID.fromString(e.get("joueur"));
                        if (!Boolean.parseBoolean(e.get("cache-avant")) && !deguisements.squaremap(u, false)) {
                            squaremapARendre.add(u); // hors ligne : à sa connexion
                            plugin.state().markDirty();
                        }
                        p.oublier("squaremap", u);
                    }
                    case "tombe" -> {
                        Point o = new Point(e.get("monde"), Double.parseDouble(e.get("x")), Double.parseDouble(e.get("y")),
                                Double.parseDouble(e.get("z")));
                        tombes.retirerAutour(o, x -> x.equals(p.id()));
                        p.oublier("tombe", UUID.fromString(e.get("joueur")));
                    }
                    default -> {
                    }
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("[loupgarou] Remise en état incomplète (" + e + ") : " + ex);
            }
        }
        tombes.retirerChargees(x -> x.equals(p.id()));
        deguisements.retirerEquipeVide();
        ecrire();
    }

    private static void rendreEquipe(@Nullable String nom, String origine) {
        if (nom == null) {
            return;
        }
        org.bukkit.scoreboard.Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        org.bukkit.scoreboard.Team t = main.getTeam(Deguisements.EQUIPE);
        if (t != null && t.hasEntry(nom)) {
            t.removeEntry(nom);
        }
        if (!origine.isEmpty() && main.getEntryTeam(nom) == null && main.getTeam(origine) != null) {
            main.getTeam(origine).addEntry(nom);
        }
    }

    /** Au démarrage, fichier de partie illisible : nettoyage par les clés connues (équipe, tombes). */
    private void nettoyageVisible() {
        org.bukkit.scoreboard.Team t = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(Deguisements.EQUIPE);
        if (t != null) {
            plugin.getLogger().warning("[loupgarou] Équipe " + Deguisements.EQUIPE + " retirée (" + t.getEntries().size()
                    + " pseudos) : les équipes d'origine éventuelles ne sont pas connues.");
            t.unregister();
        }
        nettoyerTombes();
        for (Player p : Bukkit.getOnlinePlayers()) {
            remettreEnOrdre(p);
        }
    }

    /** Retire les tombes du jeu des tronçons chargés qui ne sont pas de la partie en cours. */
    int nettoyerTombes() {
        String encours = partie != null && partie.lancee() ? partie.id() : null;
        return tombes.retirerChargees(x -> !x.equals(encours));
    }

    /** Recopie les équipes et le nom dans la liste de chacun (module survie). */
    private void rafraichirSurvie() {
        if (plugin.survie() == null || !plugin.isModuleActive("survie")) {
            return;
        }
        plugin.survie().recopierEquipesMaintenant();
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.survie().rafraichirCouleur(p);
        }
    }

    private void rafraichirSurvie(Player p) {
        if (plugin.survie() == null || !plugin.isModuleActive("survie")) {
            return;
        }
        plugin.survie().recopierEquipesMaintenant();
        plugin.survie().rafraichirCouleur(p);
    }

    /**
     * Les objets du jeu de ce joueur, d'après la partie : ceux qui manquent sont redonnés (ou mis en attente si
     * l'inventaire est plein), ceux en trop sont retirés (potion bue, mort du jeu, objets d'une autre partie).
     *
     * @return true si la partie a changé (à écrire)
     */
    boolean ajusterObjets(Player p) {
        if (partie == null || partie.etat() != PartieLG.Etat.EN_COURS || !partie.participe(p.getUniqueId())) {
            return false;
        }
        UUID id = p.getUniqueId();
        objets.retirer(p, x -> !x.equals(partie.id()));
        List<ObjetJeu> attendus = partie.objetsAttendus(id);
        Map<ObjetJeu, Integer> present = objets.compter(p, partie.id());
        Map<ObjetJeu, Integer> voulu = new java.util.EnumMap<>(ObjetJeu.class);
        for (ObjetJeu o : attendus) {
            voulu.merge(o, 1, Integer::sum);
        }
        for (Map.Entry<ObjetJeu, Integer> e : present.entrySet()) {
            int trop = e.getValue() - voulu.getOrDefault(e.getKey(), 0);
            if (trop > 0) {
                objets.retirerN(p, e.getKey(), partie.id(), trop);
            }
        }
        // dans l'ordre des objets du rôle (la radio du village d'abord)
        List<ObjetJeu> manquent = new ArrayList<>();
        Map<ObjetJeu, Integer> deja = new java.util.EnumMap<>(present);
        for (ObjetJeu o : attendus) {
            if (deja.getOrDefault(o, 0) > 0) {
                deja.merge(o, -1, Integer::sum);
            } else {
                manquent.add(o);
            }
        }
        List<ObjetJeu> avant = partie.aDonner().getOrDefault(id, List.of());
        List<ObjetJeu> restent = manquent.isEmpty() ? List.of() : objets.donner(p, manquent, partie.id());
        if (restent.equals(avant)) {
            return false;
        }
        partie.aDonner(id, restent);
        if (!avant.isEmpty() || !restent.isEmpty()) {
            plugin.msg().send(p, restent.isEmpty() ? "<green>Tes objets du jeu sont dans ton inventaire."
                    : TextesLG.enAttente(restent.size()));
        }
        return true;
    }

    /** /lg choix : rouvre le menu de la décision qui attend ce joueur. */
    void rouvrirDecision(Player p) {
        if (partie == null) {
            plugin.msg().send(p, "<gray>Aucune décision ne t'attend.");
            return;
        }
        for (Attente a : partie.attentes()) {
            if (a.qui().equals(p.getUniqueId())) {
                jeu.ouvrirDecision(p, a);
                return;
            }
        }
        plugin.msg().send(p, "<gray>Aucune décision ne t'attend.");
    }

    /** Tous les 5 ticks : les actions qui durent (longue-vue, bouclier, écoute de la Petite Fille). */
    private void actions() {
        if (!enabled || partie == null) {
            return;
        }
        try {
            jeu.tick();
        } catch (RuntimeException ex) {
            plugin.debug().problem("loupgarou", "Actions du jeu en erreur", ex);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Contrôle (chaque seconde) : horloge, objets en attente
    // ════════════════════════════════════════════════════════════

    private void controle() {
        if (!enabled || partie == null || !partie.lancee()) {
            return;
        }
        try {
            World w = monde();
            if (w == null) {
                return;
            }
            long full = w.getFullTime();
            long nouvelle = Horloge.suivre(partie.horloge(), partie.monde(), full);
            boolean change = false;
            if (partie.pause()) {
                // en pause : l'horloge suit le monde (pour le rattrapage), aucune étape n'est jouée
                partie.temps(nouvelle, full);
                if (pauseTropLongue()) {
                    return;
                }
                if (partie.etat() == PartieLG.Etat.EN_COURS) {
                    for (UUID id : partie.ids()) {
                        Player p = Bukkit.getPlayer(id);
                        if (p != null) {
                            change |= ajusterObjets(p);
                        }
                    }
                    garde.controleZone();
                }
                jeu.seconde();
                if (change || System.currentTimeMillis() - derniereEcriture > 30_000 || Math.abs(full - mondeEcrit) >= 1_200) {
                    ecrire();
                }
                return;
            }
            for (Horloge.Echeance e : horloge.echeances(partie.derniereEtape(), nouvelle, ETAPES_PAR_CONTROLE)) {
                partie.derniereEtape(e.t());
                jouer(e);
                change = true;
                if (partie == null) {
                    return;
                }
            }
            partie.temps(nouvelle, full);
            if (partie.etat() == PartieLG.Etat.EN_COURS) {
                for (UUID id : partie.ids()) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) {
                        change |= ajusterObjets(p);
                    }
                }
                jeu.seconde();
                if (partie == null) {
                    return;
                }
                garde.controleZone();
                change |= absences();
                if (partie == null) {
                    return;
                }
                radioDeNuit();
                radiosAllumees();
            }
            // l'heure du monde aussi va sur le disque (au plus 1 200 ticks d'écart) : après un plantage, le monde
            // retrouve l'heure qu'il avait (recalerHeure)
            if (change || System.currentTimeMillis() - derniereEcriture > 30_000 || Math.abs(full - mondeEcrit) >= 1_200) {
                ecrire();
            }
        } catch (RuntimeException ex) {
            plugin.debug().problem("loupgarou", "Contrôle de la partie en erreur", ex);
        }
    }

    /** Une étape du jour de jeu. La distribution à l'aube ; le reste du jeu arrive avec les étapes suivantes. */
    private void jouer(Horloge.Echeance e) {
        if (partie.marque(REPRISE_AUBE) != null) {
            // reprise après /lg pause : rien jusqu'au prochain lever du soleil
            if (e.moment() != Horloge.Moment.REVEIL) {
                return;
            }
            partie.marque(REPRISE_AUBE, null);
            if (partie.etat() == PartieLG.Etat.EN_COURS) {
                repriseAlAube(e);
                return;
            }
        }
        if (partie.etat() == PartieLG.Etat.ATTENTE_AUBE && e.moment() == Horloge.Moment.REVEIL) {
            List<String> err = Compositions.erreurs(partie.composition(reglages.compositions()), partie.habitants().size());
            if (!err.isEmpty()) {
                aux("<red>La partie ne peut pas commencer : <gray><e>", Msg.p("e", err.getFirst()));
                finir(PartieLG.Vainqueur.ARRET);
                return;
            }
            distribuer(e.t());
            return;
        }
        if (partie.etat() == PartieLG.Etat.EN_COURS) {
            jeu.moment(e);
        }
    }

    /** À la connexion : objets du jeu d'une autre partie retirés, objets en attente donnés. */
    void remettreEnOrdre(Player p) {
        UUID id = p.getUniqueId();
        if (partie == null || !partie.participe(id) || !partie.lancee() || partie.habitant(id).parti()) {
            int n = objets.retirer(p, x -> true);
            if (n > 0) {
                plugin.getLogger().info("[loupgarou] " + TextUtil.count(n, "objet du jeu retiré", "objets du jeu retirés")
                        + " à " + p.getName() + " (partie finie).");
                plugin.msg().send(p, "<gray>La partie de Loup-Garou est finie : tes objets du jeu ont été rendus.");
            }
            // ce qui traîne d'une partie finie ou abandonnée (clés connues) : équipe, barre de repérage, vision
            if (partie != null && partie.participe(id)) {
                deguisements.defaire(p, partie);
                ecrire();
            } else {
                deguisements.nettoyer(p, null);
            }
            deguisements.visibilite(partie);
            rafraichirSurvie(p);
            if (squaremapARendre.remove(id)) {
                deguisements.squaremap(id, false);
                plugin.state().markDirty();
            }
            return;
        }
        partie.habitant(id).nom(p.getName());
        objets.retirer(p, x -> !x.equals(partie.id()));
        if (partie.etat() == PartieLG.Etat.EN_COURS) {
            deguisements.poser(p, partie);
            ajusterObjets(p);
            ecrire();
            rafraichirSurvie();
            jeu.connexion(p);
        }
        if (partie.etat() == PartieLG.Etat.EN_COURS) {
            plugin.msg().send(p, "<dark_red>🐺</dark_red> <gray>Une partie de Loup-Garou est en cours : "
                    + "<click:run_command:'/lg role'><white><u>ton rôle</u></white></click>, "
                    + "<click:run_command:'/lg etat'><white><u>où en est la partie</u></white></click>.");
        }
        if (partie.pause()) {
            plugin.msg().send(p, TextesLG.enPause(partie.marque(PAUSE), nom(partie.hote())));
        }
        if (partie.marque(ABSENT + id) != null) {
            partie.marque(ABSENT + id, null);
            ecrire();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Pause, reprise, absences (§ 10.2)
    // ════════════════════════════════════════════════════════════

    /**
     * Une pause oubliée n'attend pas indéfiniment (sceptique 2.4.0, point 6) : une seconde de plus au compteur ; un
     * rappel 10 min avant la fin ; au bout de {@link Pause#MAX_SECONDES}, la partie est arrêtée (sans vainqueur) et
     * tout est rendu. true si la partie vient d'être arrêtée.
     */
    private boolean pauseTropLongue() {
        long avant = 0;
        try {
            String v = partie.marque(PAUSE_SECONDES);
            avant = v == null ? 0 : Long.parseLong(v.trim());
        } catch (NumberFormatException ignored) {
            // compteur abîmé : on repart de zéro
        }
        long apres = avant + 1;
        partie.marque(PAUSE_SECONDES, String.valueOf(apres));
        if (Pause.rappel(avant, apres)) {
            aux("<gold>⏸ La partie est en pause depuis longtemps</gold> <gray>: sans <white>/lg reprendre</white>, elle"
                    + " sera arrêtée dans " + TextUtil.count((int) (Pause.RAPPEL_AVANT / 60), "minute", "minutes") + ".");
        }
        if (!Pause.expiree(apres)) {
            return false;
        }
        plugin.getLogger().info("[loupgarou] Partie en pause depuis " + (apres / 60) + " min sans reprise : arrêtée.");
        aux("<gold>La partie était en pause depuis " + TextUtil.count((int) (apres / 3600), "heure", "heures")
                + " sans reprise : elle est arrêtée.</gold> <gray>Tout redevient normal.");
        finir(PartieLG.Vainqueur.ARRET);
        return true;
    }

    /** /lg pause : plus aucune étape n'est jouée ; le temps du monde continue (la survie de tous n'est pas figée). */
    void pause(CommandSender s) {
        if (partie == null || !partie.lancee()) {
            plugin.msg().send(s, "<gray>Aucune partie en cours.");
            return;
        }
        if (!peutOrganiser(s)) {
            plugin.msg().send(s, "<red>Seul l'organisateur de la partie (<white><n></white>) ou un admin peut la mettre en"
                    + " pause.", Msg.p("n", nom(partie.hote())));
            return;
        }
        if (partie.pause()) {
            plugin.msg().send(s, "<gray>La partie est déjà en pause : <white>/lg reprendre</white> pour la relancer.");
            return;
        }
        partie.pause(true);
        partie.marque(PAUSE, PAUSE_MANUELLE);
        partie.marque(PAUSE_JOUR, String.valueOf(Math.max(1, partie.jour())));
        ecrire();
        jeu.pause();
        plugin.getLogger().info("[loupgarou] Partie mise en pause par " + s.getName() + ".");
        aux("<gold>⏸ La partie est en pause</gold> <gray>(par <n>). Le temps continue pour la survie ;"
                + " <white>/lg reprendre</white> la relance au prochain lever du soleil.", Msg.p("n", s.getName()));
        if (!(s instanceof Player p) || !partie.participe(p.getUniqueId())) {
            plugin.msg().send(s, "<green>Partie en pause.");
        }
    }

    /**
     * Maintenance du serveur (/maintenance) : une partie lancée et pas déjà en pause est mise en pause, comme avec
     * /lg pause (reprise ensuite par /lg reprendre). @return true si la partie vient d'être mise en pause
     */
    public boolean pausePourMaintenance() {
        if (partie == null || !partie.lancee() || partie.pause()) {
            return false;
        }
        partie.pause(true);
        partie.marque(PAUSE, PAUSE_MANUELLE);
        partie.marque(PAUSE_JOUR, String.valueOf(Math.max(1, partie.jour())));
        ecrire();
        jeu.pause();
        plugin.getLogger().info("[loupgarou] Partie mise en pause pour la maintenance du serveur.");
        aux("<gold>⏸ La partie est en pause</gold> <gray>: le serveur passe en maintenance. L'organisateur la relancera"
                + " avec <white>/lg reprendre</white> au retour.");
        return true;
    }

    /**
     * /lg reprendre. Après {@code /lg pause} : la partie reprend au prochain lever du soleil (le jour en cours est
     * abandonné). Après un redémarrage : les étapes manquées sont jouées dans l'ordre, avec les actions déjà faites.
     * L'organisateur ou un admin ; n'importe quel participant si l'organisateur n'est pas connecté.
     */
    void reprendre(CommandSender s) {
        if (partie == null || !partie.lancee()) {
            plugin.msg().send(s, "<gray>Aucune partie en cours.");
            return;
        }
        if (!partie.pause()) {
            plugin.msg().send(s, "<gray>La partie n'est pas en pause.");
            return;
        }
        boolean hoteAbsent = Bukkit.getPlayer(partie.hote()) == null;
        boolean participant = s instanceof Player p && partie.participe(p.getUniqueId());
        if (!peutOrganiser(s) && !(hoteAbsent && participant)) {
            plugin.msg().send(s, "<red>Seul l'organisateur de la partie (<white><n></white>) ou un admin peut la reprendre.",
                    Msg.p("n", nom(partie.hote())));
            return;
        }
        World w = monde();
        if (w == null) {
            plugin.msg().send(s, "<red>Le monde de la mairie n'est pas chargé : impossible de reprendre.");
            return;
        }
        String raison = partie.marque(PAUSE);
        partie.pause(false);
        partie.marque(PAUSE, null);
        partie.marque(PAUSE_SECONDES, null);
        long full = w.getFullTime();
        long maintenant = Horloge.suivre(partie.horloge(), partie.monde(), full);
        partie.temps(maintenant, full);
        // un absent depuis le début de la pause ne doit pas « quitter le village » à cause d'elle
        for (Habitant h : partie.habitants()) {
            if (partie.marque(ABSENT + h.id()) != null) {
                partie.marque(ABSENT + h.id(), String.valueOf(maintenant));
            }
        }
        plugin.getLogger().info("[loupgarou] Partie reprise par " + s.getName() + ".");
        if (PAUSE_MANUELLE.equals(raison)) {
            partie.derniereEtape(maintenant); // le jour en pause est abandonné
            partie.marque(REPRISE_AUBE, "1");
            ecrire();
            long attente = Horloge.JOUR - Horloge.heureDuJour(maintenant);
            aux("<green>▶ La partie reprendra au lever du soleil</green> <gray>(<d>), par <n>. D'ici là, chacun chez soi…",
                    Msg.p("d", TextesLG.dans(attente)), Msg.p("n", s.getName()));
        } else {
            partie.marque(PAUSE_JOUR, null);
            ecrire();
            aux("<green>▶ La partie reprend</green> <gray>(par <n>) : ce qui s'est passé pendant l'attente est joué dans"
                    + " l'ordre.", Msg.p("n", s.getName()));
        }
        if (!(s instanceof Player p) || !partie.participe(p.getUniqueId())) {
            plugin.msg().send(s, "<green>Partie reprise.");
        }
        for (UUID id : partie.ids()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                jeu.connexion(p); // menus de décision en attente, vision de nuit
            }
        }
    }

    /** Le lever du soleil qui suit une reprise après /lg pause : la journée abandonnée est oubliée. */
    private void repriseAlAube(Horloge.Echeance e) {
        int voulu = 1;
        try {
            voulu = Integer.parseInt(String.valueOf(partie.marque(PAUSE_JOUR))) + 1;
        } catch (NumberFormatException ignored) {
            voulu = Math.max(1, partie.jour(e.t()));
        }
        partie.marque(PAUSE_JOUR, null);
        // les jours de pause ne comptent pas (jours-max, numéro du jour)
        partie.jourZero(partie.jourZero() + (partie.jour(e.t()) - voulu));
        partie.nouvelleNuit();
        partie.scrutin(null);
        partie.raconter("Jour " + partie.jour(e.t()) + " : la partie reprend après une pause.");
        ecrire();
        jeu.reprise(partie.jour(e.t()));
    }

    /**
     * Un vivant hors ligne depuis {@code absence-jours} jours Minecraft a « quitté le village » (§ 10.2) : compté mort,
     * carte révélée, aucun pouvoir à sa mort.
     *
     * @return true si la partie a changé
     */
    private boolean absences() {
        int jours = reglages.absenceJours();
        boolean change = false;
        for (Habitant h : new ArrayList<>(partie.habitants())) {
            if (!h.vivant() || h.parti()) {
                continue;
            }
            String cle = ABSENT + h.id();
            if (Bukkit.getPlayer(h.id()) != null) {
                if (partie.marque(cle) != null) {
                    partie.marque(cle, null);
                    change = true;
                }
                continue;
            }
            String depuis = partie.marque(cle);
            if (depuis == null) {
                partie.marque(cle, String.valueOf(partie.horloge()));
                change = true;
                continue;
            }
            long d;
            try {
                d = Long.parseLong(depuis);
            } catch (NumberFormatException ex) {
                partie.marque(cle, String.valueOf(partie.horloge()));
                continue;
            }
            if (jours > 0 && partie.horloge() - d >= jours * Horloge.JOUR) {
                partie.marque(cle, null);
                abandonHorsLigne(h);
                change = true;
                if (partie == null || partie.etat() != PartieLG.Etat.EN_COURS) {
                    return true;
                }
            }
        }
        return change;
    }

    private void abandonHorsLigne(Habitant h) {
        UUID id = h.id();
        Morts.tuer(partie, List.of(new Mort(id, Cause.ABANDON)), partie.jour());
        for (Attente a : new ArrayList<>(partie.attentes())) {
            if (a.qui().equals(id)) {
                Morts.expirer(partie, a, hasard);
            }
        }
        h.partir();
        partie.aDonner(id, List.of());
        Role r = h.role();
        plugin.getLogger().info("[loupgarou] " + h.nom() + " est absent depuis trop longtemps : il quitte le village.");
        aux("<dark_gray>☠</dark_gray> <white><n></white> <gray>a quitté le village (absent depuis "
                        + TextUtil.count(reglages.absenceJours(), "jour", "jours") + "). C'était <r>.",
                Msg.p("n", h.nom()), Msg.p("r", r == null ? "un mystère" : r.article()));
        partie.raconter("Jour " + partie.jour() + " : " + h.nom() + " quitte le village, absent trop longtemps ("
                + (r == null ? "?" : r.nom()) + ").");
        deguisements.visibilite(partie);
        ecrire();
        verifierFin();
    }

    /**
     * Le voyant et l'écran des radios du jeu (modèle 3D du pack) : allumés quand leur canal marche pour celui qui les
     * porte ({@link CalqueLG#canal} : la radio du village le jour, celle de la meute pour un loup vivant), éteints
     * sinon. Chaque seconde ; une case n'est renvoyée au joueur que si elle change.
     */
    private void radiosAllumees() {
        boolean jour = !horloge.phase(partie.horloge()).nuit();
        for (Habitant h : partie.habitants()) {
            Player p = Bukkit.getPlayer(h.id());
            if (p == null) {
                continue;
            }
            boolean vivant = h.vivant() && !h.parti();
            org.bukkit.inventory.PlayerInventory inv = p.getInventory();
            org.bukkit.inventory.ItemStack[] c = inv.getContents();
            for (int i = 0; i < c.length; i++) {
                org.bukkit.inventory.ItemStack it = c[i];
                ObjetJeu o = objets.objet(it);
                if ((o == ObjetJeu.RADIO_VILLAGE || o == ObjetJeu.RADIO_LOUPS) && partie.id().equals(objets.partie(it))) {
                    boolean allumee = vivant && CalqueLG.canal(o, jour, h.estLoup()) != 0;
                    if (objets.apparence(it, allumee)) {
                        inv.setItem(i, it);
                    }
                }
            }
        }
    }

    /** La radio du village se tait la nuit : on le dit à qui la tient en main. */
    private void radioDeNuit() {
        if (!horloge.phase(partie.horloge()).nuit()) {
            return;
        }
        for (Habitant h : partie.vivants()) {
            Player p = Bukkit.getPlayer(h.id());
            if (p != null && !h.parti()
                    && objets.objet(p.getInventory().getItemInMainHand()) == ObjetJeu.RADIO_VILLAGE
                    && partie.id().equals(objets.partie(p.getInventory().getItemInMainHand()))) {
                plugin.msg().actionBar(p, "<blue>📻 La radio du village se tait la nuit</blue> <gray>: le village dort.");
            }
        }
    }

    /**
     * Le chat écrit des loups vivants (jour et nuit, comme leur radio), où qu'ils soient : « #message » dans le chat
     * (rien dans le journal du serveur avant la fin), ou {@code /lg meute} (que la console affiche, comme toute
     * commande).
     */
    void meute(Player p, String texte) {
        if (partie == null || partie.etat() != PartieLG.Etat.EN_COURS) {
            plugin.msg().send(p, "<gray>Aucune partie en cours.");
            return;
        }
        Habitant h = partie.habitant(p.getUniqueId());
        if (h == null || !h.vivant() || h.parti() || !h.estLoup()) {
            plugin.msg().send(p, "<red>Seuls les loups vivants parlent à la meute.");
            return;
        }
        if (texte.isBlank()) {
            plugin.msg().send(p, "<gray>Commence ton message par <white>#</white> dans le chat : seuls les autres loups"
                    + " le lisent.");
            return;
        }
        String t = texte.strip();
        if (plugin.chat() != null && plugin.isModuleActive("chat")) {
            t = plugin.chat().filtrer(p, t, "/lg meute");
            if (t == null) {
                return;
            }
        }
        net.kyori.adventure.text.Component ligne = Msg.mm("<dark_red>🐺 [Meute] <n></dark_red><dark_gray> : </dark_gray>"
                + "<gray><m>", Msg.p("n", p.getName()), Msg.p("m", t));
        int lus = 0;
        for (Habitant l : partie.loups()) {
            Player pl = Bukkit.getPlayer(l.id());
            if (pl != null && l.vivant() && !l.parti()) {
                pl.sendMessage(ligne);
                if (!pl.equals(p)) {
                    lus++;
                }
            }
        }
        // l'écoute admin (annoncée comme d'habitude) l'entend aussi, si l'admin ne joue pas
        for (UUID admin : plugin.spy().spies()) {
            Player a = Bukkit.getPlayer(admin);
            if (a != null && !partie.participe(admin) && plugin.spy().shouldHear(admin, p.getUniqueId())) {
                a.sendMessage(Msg.mm("<dark_aqua>👂 [Écoute]</dark_aqua> ").append(ligne));
            }
        }
        partie.raconter(MEUTE + "jour " + partie.jour() + ", " + p.getName() + " : " + t);
        ecrire();
        if (lus == 0) {
            plugin.msg().actionBar(p, "<gray>Aucun autre loup ne l'a lu (personne d'autre en ligne).");
        }
    }

    static final String MEUTE = "Meute, ";

    // ════════════════════════════════════════════════════════════
    //  Menu de création
    // ════════════════════════════════════════════════════════════

    private static final int[] ZONES = {250, 500, 750, 1000, 1500, 2000};

    void ouvrirMenu(Player p) {
        if (partie == null || partie.lancee()) {
            plugin.msg().send(p, "<gray>Aucune partie en préparation.");
            return;
        }
        new MenuLG(6, "<dark_red>🐺 Loup-Garou — préparation", this::dessinerMenu).ouvrir(p);
    }

    void rafraichirMenus() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof MenuLG m) {
                if (partie == null || partie.lancee()) {
                    p.closeInventory();
                } else {
                    m.dessiner();
                }
            }
        }
    }

    private void fermerMenus() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof MenuLG) {
                p.closeInventory();
            }
        }
    }

    private void dessinerMenu(MenuLG m) {
        if (partie == null) {
            return;
        }
        int[] slots = {1, 3, 5, 7};
        Mode[] modes = {Mode.SIMPLE, Mode.NORMAL, Mode.MAX, Mode.PERSO};
        for (int i = 0; i < modes.length; i++) {
            Mode mo = modes[i];
            boolean choisi = partie.mode() == mo;
            m.poser(slots[i], MenuLG.bouton(choisi ? org.bukkit.Material.LIME_CONCRETE : org.bukkit.Material.GRAY_CONCRETE,
                    (choisi ? "<green>● " : "<gray>○ ") + "Mode " + mo.nom(), "<gray>" + mo.description()), (p, d) -> {
                if (reglable(p)) {
                    partie.mode(mo);
                    Mode.Options o = mo.options(partie.options().zoneRayon());
                    partie.options(o);
                    ecrire();
                    rafraichirMenus();
                }
            });
        }
        Mode.Options o = partie.options();
        m.poser(10, interrupteur("Maire", o.maire(), "élu le jour 1, voix double, tranche les égalités"), (p, d) ->
                regler(p, new Mode.Options(!o.maire(), o.voyanteVoitRole(), o.victoireTotale(), o.premiereNuit(), o.zoneRayon())));
        m.poser(12, MenuLG.bouton(org.bukkit.Material.SPYGLASS, "<light_purple>La Voyante voit : <white>"
                        + (o.voyanteVoitRole() ? "le rôle" : "le camp"), "<gray>Clic pour changer"), (p, d) ->
                regler(p, new Mode.Options(o.maire(), !o.voyanteVoitRole(), o.victoireTotale(), o.premiereNuit(), o.zoneRayon())));
        m.poser(14, MenuLG.bouton(org.bukkit.Material.BONE, "<dark_red>Victoire des loups : <white>"
                        + (o.victoireTotale() ? "tous les autres morts" : "à égalité de nombre"), "<gray>Clic pour changer"),
                (p, d) -> regler(p, new Mode.Options(o.maire(), o.voyanteVoitRole(), !o.victoireTotale(), o.premiereNuit(),
                        o.zoneRayon())));
        m.poser(16, interrupteur("Victime dès la 1re nuit", o.premiereNuit(), "règle officielle : oui"), (p, d) ->
                regler(p, new Mode.Options(o.maire(), o.voyanteVoitRole(), o.victoireTotale(), !o.premiereNuit(), o.zoneRayon())));
        m.poser(20, MenuLG.bouton(org.bukkit.Material.COMPASS, "<aqua>Zone de la partie : <white>" + o.zoneRayon()
                + " blocs", "<gray>autour de la mairie", "<yellow>Clic gauche</yellow> <gray>: plus grande",
                "<yellow>Clic droit</yellow> <gray>: plus petite"), (p, droit) -> {
            int z = o.zoneRayon();
            for (int k = 0; k < ZONES.length; k++) {
                int cand = droit ? ZONES[ZONES.length - 1 - k] : ZONES[k];
                if (droit ? cand < o.zoneRayon() : cand > o.zoneRayon()) {
                    z = cand;
                    break;
                }
            }
            regler(p, new Mode.Options(o.maire(), o.voyanteVoitRole(), o.victoireTotale(), o.premiereNuit(), z));
        });
        List<String> noms = new ArrayList<>();
        for (Habitant h : partie.habitants()) {
            Maison ma = maisons.get(h.id());
            noms.add("<white>" + h.nom() + (ma == null || !ma.complete() ? " <red>(entrée manquante)" : ""));
        }
        m.poser(22, MenuLG.bouton(org.bukkit.Material.PLAYER_HEAD, "<gold>" + TextesLG.inscrits(noms.size()),
                noms.toArray(new String[0])), null);
        List<Role> compo = partie.composition(reglages.compositions());
        m.poser(24, MenuLG.bouton(org.bukkit.Material.PAPER, "<gold>Composition", "<gray>" + (compo.isEmpty()
                ? "aucune pour " + partie.habitants().size() + " joueurs" : Compositions.decrire(compo))), null);
        if (partie.mode() == Mode.PERSO) {
            Map<Role, Integer> nb = Compositions.compte(compo);
            int slot = 27;
            for (Role r : Role.values()) {
                int c = nb.getOrDefault(r, 0);
                org.bukkit.inventory.ItemStack b = MenuLG.bouton(icone(r), (c > 0 ? "<green>" : "<gray>") + r.nom()
                                + " <white>×" + c, "<yellow>Clic gauche</yellow> <gray>: ajouter",
                        "<yellow>Clic droit</yellow> <gray>: retirer");
                b.setAmount(Math.max(1, Math.min(64, c)));
                m.poser(slot++, b, (p, droit) -> {
                    if (!reglable(p)) {
                        return;
                    }
                    List<Role> l = new ArrayList<>(partie.perso());
                    if (droit) {
                        l.remove(r);
                    } else if (l.size() < Compositions.MAX && !(r.unique() && l.contains(r))) {
                        l.add(r);
                    }
                    l.sort(null);
                    partie.perso(l);
                    ecrire();
                    rafraichirMenus();
                });
            }
        }
        m.poser(45, MenuLG.bouton(org.bukkit.Material.BARRIER, "<red>Annuler la partie"), (p, d) -> {
            p.closeInventory();
            annuler(p);
        });
        m.poser(49, MenuLG.bouton(org.bukkit.Material.BELL, "<green><bold>Lancer la partie",
                "<gray>Les rôles sont distribués tout de suite", "<gray>le matin, sinon au prochain lever du soleil."), (p, d) -> {
            p.closeInventory();
            lancer(p);
        });
        m.poser(53, MenuLG.bouton(org.bukkit.Material.BOOK, "<gray>Les règles"), (p, d) -> {
            p.closeInventory();
            Bukkit.dispatchCommand(p, "lg regles");
        });
    }

    private boolean reglable(Player p) {
        if (partie == null || partie.lancee()) {
            return false;
        }
        if (!peutOrganiser(p)) {
            plugin.msg().send(p, "<red>Seul l'organisateur de la partie (<white><n></white>) peut changer les réglages.",
                    Msg.p("n", nom(partie.hote())));
            return false;
        }
        return true;
    }

    private void regler(Player p, Mode.Options o) {
        if (reglable(p)) {
            partie.options(o);
            ecrire();
            rafraichirMenus();
        }
    }

    private static org.bukkit.inventory.ItemStack interrupteur(String nom, boolean oui, String aide) {
        return MenuLG.bouton(oui ? org.bukkit.Material.LIME_DYE : org.bukkit.Material.GRAY_DYE,
                (oui ? "<green>✔ " : "<red>✘ ") + nom, "<gray>" + aide, "<gray>Clic pour changer");
    }

    static org.bukkit.Material icone(Role r) {
        return switch (r) {
            case LOUP_GAROU -> org.bukkit.Material.IRON_SWORD;
            case VOYANTE -> org.bukkit.Material.SPYGLASS;
            case SALVATEUR -> org.bukkit.Material.SHIELD;
            case SORCIERE -> org.bukkit.Material.BREWING_STAND;
            case CHASSEUR -> org.bukkit.Material.BOW;
            case CUPIDON -> org.bukkit.Material.HEART_OF_THE_SEA;
            case PETITE_FILLE -> org.bukkit.Material.RABBIT_FOOT;
            case ANCIEN -> org.bukkit.Material.TOTEM_OF_UNDYING;
            case IDIOT -> org.bukkit.Material.CARVED_PUMPKIN;
            case BOUC_EMISSAIRE -> org.bukkit.Material.GOAT_HORN;
            case SIMPLE_VILLAGEOIS -> org.bukkit.Material.WHEAT;
            case VILLAGEOIS_VILLAGEOIS -> org.bukkit.Material.EMERALD;
        };
    }

    // ════════════════════════════════════════════════════════════
    //  État et diagnostic
    // ════════════════════════════════════════════════════════════

    /** « en préparation (3 joueurs inscrits) », « jour 2, la nuit, 4 vivants ». */
    String etatCourt() {
        if (partie == null) {
            return "aucune partie";
        }
        return switch (partie.etat()) {
            case INSCRIPTIONS -> "en préparation, mode " + partie.mode().nom() + " (" + TextesLG.inscrits(partie.habitants().size()) + ")";
            case ATTENTE_AUBE -> "lancée, rôles au prochain lever du soleil (" + TextesLG.inscrits(partie.habitants().size()) + ")"
                    + (partie.pause() ? ", en pause" : "");
            case EN_COURS -> "jour " + partie.jour() + ", " + horloge.phase(partie.horloge()).nom() + ", "
                    + TextUtil.count(partie.vivants().size(), "vivant", "vivants")
                    + (partie.pause() ? ", en pause" : partie.marque(REPRISE_AUBE) != null ? ", reprise à l'aube" : "");
            case FINIE -> "finie";
        };
    }

    @Override
    public void diagnose(Diagnostics d) {
        d.ok("Loup-Garou : " + etatCourt());
        if (mairie != null) {
            d.ok("Mairie : " + mairie.texte() + " (" + mairie.monde() + ")");
        } else {
            // pas une anomalie : rien n'est à corriger tant que personne ne veut jouer
            d.info("Pas encore de mairie : un joueur la pose avec /mairie avant la première partie");
        }
        long completes = maisons.values().stream().filter(Maison::complete).count();
        d.info("Maisons déclarées : " + maisons.size() + " (" + TextUtil.count(completes, "avec son entrée",
                "avec leur entrée") + ")");
        if (partie != null && partie.etat() == PartieLG.Etat.EN_COURS) {
            org.bukkit.scoreboard.Team t = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(Deguisements.EQUIPE);
            long enLigne = partie.ids().stream().filter(u -> Bukkit.getPlayer(u) != null && enJeu(u)).count();
            long caches = partie.ids().stream().map(Bukkit::getPlayer).filter(p -> p != null && enJeu(p.getUniqueId())
                    && Deguisements.aLeRepereCache(p)).count();
            d.check(t != null && caches == enLigne, "Loup-Garou : pseudos et barre de repérage cachés ("
                    + TextUtil.count(caches, "participant connecté", "participants connectés") + ") · "
                    + deguisements.etatSquaremap(), "Loup-Garou : déguisements incomplets (" + caches + " sur " + enLigne
                    + ") : /leqg lg nettoyer puis reconnexion des joueurs concernés");
            d.info("Loup-Garou : une partie est en cours : /time et le sommeil ne font pas sauter d'étape, la nuit ne"
                    + " passe pas en dormant.");
        }
        if (erreurDisque != null) {
            d.warn("Loup-Garou : " + erreurDisque);
        }
        for (String w : avertissements) {
            d.warn(w);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Écouteur
    // ════════════════════════════════════════════════════════════

    private final class Ecouteur implements Listener {

        @EventHandler(priority = EventPriority.MONITOR)
        public void onJoin(PlayerJoinEvent event) {
            Player p = event.getPlayer();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (enabled && p.isOnline()) {
                    remettreEnOrdre(p);
                }
            }, 5L);
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onClick(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder() instanceof MenuLG menu)) {
                return;
            }
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player p) || event.getClickedInventory() != event.getView().getTopInventory()) {
                return;
            }
            ClickType c = event.getClick();
            if (c != ClickType.LEFT && c != ClickType.RIGHT && c != ClickType.SHIFT_LEFT && c != ClickType.SHIFT_RIGHT) {
                return;
            }
            int slot = event.getSlot();
            boolean droit = c.isRightClick();
            Bukkit.getScheduler().runTask(plugin, () -> menu.clic(p, slot, droit));
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onDrag(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder() instanceof MenuLG) {
                event.setCancelled(true);
            }
        }
    }
}
