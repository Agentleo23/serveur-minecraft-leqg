package fr.leqg.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.event.EvenementsServeur;
import fr.leqg.core.stats.Fichiers;
import fr.leqg.core.stats.Instantanes;
import fr.leqg.core.stats.StatsService;
import fr.leqg.loupgarou.coeur.PartieLG;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;

/**
 * Livraison L2 du lien Discord (2.5.1, docs/dev/DISCORD.md § 14.8) : liaison des comptes ({@code /discord} en jeu,
 * ops {@code lier}, {@code delier}, {@code admin-lier}, {@code admin-delier}, {@code liens}) et stats ({@code stats},
 * {@code stats-tous}).
 *
 * <p>Les ops arrivent sur les fils de l'API ; ce qui touche Bukkit passe par le thread principal
 * ({@code callSyncMethod}, 2 s au plus, sinon {@code {"erreur":"occupe"}}) ; les fichiers sont lus et écrits hors du
 * thread principal.</p>
 */
final class DiscordL2 implements Listener, OperationsDiscord.Extensions, OperationsLiaison.Joueurs {

    static final long DELAI_PRINCIPAL_MS = 2_000;
    static final long DELAI_TOUS_MS = 6_000;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final LeqgPlugin plugin;
    private final Path dossier;
    private final Liens liens;
    private CodesLiaison codes;
    private OperationsLiaison liaison;
    private final ExecutorService ecrivain;
    private volatile boolean actif;

    /** Avis en attente (joueur hors ligne) : uuid → avis, dans discord/avis.json. Thread principal. */
    private final Map<UUID, List<JsonObject>> avis = new LinkedHashMap<>();

    /** Publiés chaque seconde par le thread principal (lus par les fils de l'API). */
    private volatile Set<UUID> enLigne = Set.of();
    private volatile Set<UUID> participantsLG = Set.of();

    DiscordL2(LeqgPlugin plugin, Path dossier, long dureeCode) {
        this.plugin = plugin;
        this.dossier = dossier;
        this.liens = new Liens(dossier.resolve("liens.yml"), w -> plugin.getLogger().warning("⚠ [Discord] " + w));
        this.codes = new CodesLiaison(dureeCode, new SecureRandom(), System::currentTimeMillis);
        this.liaison = nouvelleLiaison();
        this.ecrivain = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "LEQG-discord-liens");
            t.setDaemon(true);
            return t;
        });
    }

    private OperationsLiaison nouvelleLiaison() {
        return new OperationsLiaison(liens, codes, this, (type, kv) -> EvenementsServeur.signaler(type, kv),
                () -> plugin.state() != null && plugin.state().isLoadFailed(), System::currentTimeMillis);
    }

    /** Nouvelle durée des codes (leqg reload) : les codes en cours sont oubliés. */
    void dureeCode(long ms) {
        if (codes.duree() != ms) {
            codes = new CodesLiaison(ms, new SecureRandom(), System::currentTimeMillis);
            liaison = nouvelleLiaison();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Démarrage / arrêt
    // ════════════════════════════════════════════════════════════

    /** Au démarrage du plugin (module actif ou non) : la commande /discord. */
    void enregistrerCommande() {
        plugin.registerCommand("discord", "Lier ton compte Discord (stats sur le Discord du QG)", List.of(),
                new CommandeJeu());
    }

    void demarrer() {
        liens.charger();
        chargerAvis();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        actif = true;
    }

    void arreter() {
        actif = false;
        HandlerList.unregisterAll(this);
    }

    /** À l'arrêt du plugin : les écritures en cours finissent. */
    void fermer() {
        arreter();
        ecrivain.shutdown();
        try {
            ecrivain.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    boolean actif() {
        return actif;
    }

    /** Les ops de la L4 (inventaire, fiche), branchées par le module. */
    private volatile @Nullable DiscordL4 l4;

    void l4(@Nullable DiscordL4 l4) {
        this.l4 = l4;
    }

    /** Participant d'une partie de Loup-Garou en cours, d'après la liste publiée chaque seconde. */
    boolean participeAuLoupGarou(UUID id) {
        return participantsLG.contains(id);
    }

    Liens liens() {
        return liens;
    }

    CodesLiaison codes() {
        return codes;
    }

    /** Chaque seconde, thread principal : qui est en ligne, qui joue au Loup-Garou. */
    void publier() {
        Set<UUID> l = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            l.add(p.getUniqueId());
        }
        enLigne = Set.copyOf(l);
        Set<UUID> lg = new HashSet<>();
        try {
            if (plugin.isModuleActive("loupgarou") && plugin.loupGarou() != null) {
                PartieLG partie = plugin.loupGarou().partie();
                if (partie != null && partie.etat() != PartieLG.Etat.FINIE) {
                    for (var h : partie.habitants()) {
                        lg.add(h.id());
                    }
                }
            }
        } catch (Throwable t) {
            // pas de partie
        }
        participantsLG = Set.copyOf(lg);
    }

    // ════════════════════════════════════════════════════════════
    //  Ops de l'API (fils de l'API)
    // ════════════════════════════════════════════════════════════

    @Override
    public JsonObject traiter(String op, JsonObject args, OperationsLiaison.Par par, long maintenant) {
        if (!actif) {
            return OperationsLiaison.erreur("inconnue");
        }
        return switch (op) {
            case "liens" -> liaison.listeLiens();
            case "lier" -> surLePrincipal(() -> liaison.lier(args, par), DELAI_PRINCIPAL_MS);
            case "delier" -> surLePrincipal(() -> liaison.delier(args, par), DELAI_PRINCIPAL_MS);
            case "admin-lier" -> surLePrincipal(() -> liaison.adminLier(args, par), DELAI_PRINCIPAL_MS);
            case "admin-delier" -> surLePrincipal(() -> liaison.adminDelier(args, par), DELAI_PRINCIPAL_MS);
            case "stats" -> stats(args, par, maintenant);
            case "stats-tous" -> statsTous(args, maintenant);
            case "inventaire" -> l4 == null ? OperationsLiaison.erreur("inconnue") : l4.inventaire(args, par, maintenant);
            case "fiche" -> l4 == null ? OperationsLiaison.erreur("inconnue") : l4.fiche(args, par, maintenant);
            default -> OperationsLiaison.erreur("inconnue");
        };
    }

    /** Exécute sur le thread principal et attend {@code ms} au plus ; {@code {"erreur":"occupe"}} sinon. */
    JsonObject surLePrincipal(Callable<JsonObject> c, long ms) {
        if (Bukkit.isPrimaryThread()) {
            try {
                return c.call();
            } catch (Exception e) {
                return OperationsLiaison.erreur("interne");
            }
        }
        Future<JsonObject> f;
        try {
            f = Bukkit.getScheduler().callSyncMethod(plugin, c);
        } catch (RuntimeException e) {
            return OperationsLiaison.erreur("occupe");
        }
        try {
            return f.get(ms, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            f.cancel(false);
            return OperationsLiaison.erreur("occupe");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return OperationsLiaison.erreur("occupe");
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "[Discord] op", e);
            return OperationsLiaison.erreur("interne");
        }
    }

    // ── stats ──

    /** Ce que le thread principal relève pour {@code stats}. */
    private record Releve(UUID uuid, String pseudo, boolean enLigne, @Nullable Map<String, Long> photo, long premiere,
                          long derniere) {
    }

    /**
     * {@code stats {uuid | pseudo | discord, periode?}} : les stats d'un joueur (survie, mini-jeux, compteurs du QG),
     * et, avec {@code periode: "semaine"}, la différence avec l'instantané d'il y a 7 jours. Jamais de position.
     */
    JsonObject stats(JsonObject args, OperationsLiaison.Par par, long maintenant) {
        StatsService s = plugin.stats();
        if (s == null) {
            return OperationsLiaison.erreur("stats-indisponibles");
        }
        String uuidTxt = OperationsLiaison.texte(args, "uuid");
        String pseudo = OperationsLiaison.texte(args, "pseudo");
        String discord = OperationsLiaison.texte(args, "discord");
        UUID cible = null;
        if (uuidTxt != null) {
            try {
                cible = UUID.fromString(uuidTxt);
            } catch (IllegalArgumentException e) {
                return OperationsLiaison.erreur("forme");
            }
        } else if (discord != null) {
            Liens.Lien l = liens.parDiscord(discord);
            if (l == null) {
                return OperationsLiaison.erreur("pas-lie");
            }
            cible = l.uuid();
        } else if (pseudo == null || pseudo.isBlank()) {
            return OperationsLiaison.erreur("forme");
        }
        String periode = OperationsLiaison.texte(args, "periode");
        boolean semaine = "semaine".equals(periode);
        if (periode != null && !semaine && !"toujours".equals(periode)) {
            return OperationsLiaison.erreur("forme");
        }
        UUID c0 = cible;
        Object[] r = new Object[1];
        JsonObject err = surLePrincipal(() -> {
            UUID id = c0;
            if (id == null) {
                OperationsLiaison.Joueur j = trouver(pseudo.strip());
                if (j == null) {
                    return OperationsLiaison.erreur("inconnu");
                }
                id = j.uuid();
            }
            Player p = Bukkit.getPlayer(id);
            OfflinePlayer o = p != null ? p : Bukkit.getOfflinePlayer(id);
            if (p == null && !o.hasPlayedBefore()) {
                return OperationsLiaison.erreur("inconnu");
            }
            if (p != null) {
                s.noterSkin(p); // le skin vu en jeu maintenant (SkinsRestorer a pu le changer)
            }
            String nom = p != null ? p.getName() : s.pseudo(id);
            r[0] = new Releve(id, nom == null ? "" : nom, p != null, p != null ? s.photo(p) : null, o.getFirstPlayed(),
                    p != null ? maintenant : o.getLastSeen());
            return new JsonObject();
        }, DELAI_PRINCIPAL_MS);
        if (err.has("erreur")) {
            return err;
        }
        Releve rel = (Releve) r[0];
        // Loup-Garou : pas de stats d'un participant pendant la partie, sauf les siennes (§ 6.1, § 6.3)
        if (participantsLG.contains(rel.uuid())) {
            Liens.Lien moi = par.discord().isEmpty() ? null : liens.parDiscord(par.discord());
            if (moi == null || !moi.uuid().equals(rel.uuid())) {
                return OperationsLiaison.erreur("loupgarou");
            }
        }
        Map<String, Long> vanilla;
        long chiffresDe;
        if (rel.photo() != null) {
            vanilla = rel.photo();
            chiffresDe = maintenant;
        } else {
            vanilla = s.lireFichierStats(rel.uuid());
            Path f = s.fichierStats(rel.uuid());
            long m = 0;
            try {
                m = f != null && Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0;
            } catch (IOException e) {
                // inconnue
            }
            chiffresDe = m;
        }
        JsonObject o = new JsonObject();
        o.addProperty("uuid", rel.uuid().toString());
        o.addProperty("pseudo", rel.pseudo());
        o.addProperty("enLigne", rel.enLigne());
        o.addProperty("premiereVenue", rel.premiere());
        o.addProperty("derniereVenue", rel.derniere());
        o.addProperty("chiffresDe", chiffresDe);
        Liens.Lien l = liens.parUuid(rel.uuid());
        if (l != null) {
            o.addProperty("discord", l.discord());
            o.addProperty("nomDiscord", l.nomDiscord());
        }
        JsonObject b = s.bilan(rel.uuid(), vanilla);
        o.add("survie", b.get("survie"));
        o.add("minijeux", b.get("minijeux"));
        o.add("leqg", b.get("leqg"));
        JsonObject textes = b.getAsJsonObject("textes");
        if (textes.has("survie.derniere-mort")) {
            // la cause et la date seulement : la position est réservée à la fiche des admins (§ 6.3)
            String[] m = textes.get("survie.derniere-mort").getAsString().split("\\|");
            if (m.length >= 6) {
                JsonObject dm = new JsonObject();
                dm.addProperty("cause", m[0]);
                try {
                    dm.addProperty("t", Long.parseLong(m[5]));
                } catch (NumberFormatException e) {
                    // sans date
                }
                o.add("derniereMort", dm);
            }
        }
        ajouterSkin(o, s, rel.uuid());
        o.addProperty("periode", semaine ? "semaine" : "toujours");
        if (semaine) {
            LocalDate depuis = Instantanes.creneau(maintenant).minusDays(7);
            o.add("semaine", differenceDepuis(s, rel.uuid(), b, depuis));
        }
        return o;
    }

    /**
     * Le champ facultatif {@code skin {url, modele}} (2.5.2) : le dernier skin vu en jeu, pour que le bot dessine la
     * vraie tête du joueur. Absent s'il est inconnu.
     */
    static void ajouterSkin(JsonObject o, StatsService s, UUID id) {
        fr.leqg.core.stats.Skins.Skin skin = s.skins().de(id);
        if (skin != null) {
            o.add("skin", skin.enJson());
        }
    }

    /** La différence entre le bilan d'un joueur et l'instantané de cette date (ou le plus proche avant). */
    private JsonObject differenceDepuis(StatsService s, UUID id, JsonObject bilan, LocalDate depuis) {
        LocalDate d = Instantanes.auPlusTard(s.instantanes().dates(), depuis);
        JsonObject avant = null;
        JsonObject inst = null;
        if (d != null) {
            try {
                inst = s.instantanes().lire(d);
                if (inst != null && inst.get("joueurs") instanceof JsonObject js && js.get(id.toString()) instanceof JsonObject a) {
                    avant = a;
                }
            } catch (IOException | RuntimeException e) {
                inst = null;
            }
        }
        JsonObject diff = StatsService.difference(bilan, avant, s.compteurs().nonAdditives(id));
        JsonObject dep = new JsonObject();
        if (inst != null) {
            dep.addProperty("date", d.toString());
            dep.add("t", inst.get("t"));
        }
        diff.add("depuis", inst == null ? null : dep);
        if (inst == null) {
            diff.addProperty("complet", false); // pas encore d'instantané : depuis le début
        }
        return diff;
    }

    /**
     * {@code stats-tous {depuis?: "AAAA-MM-JJ"}} : les stats de tous les joueurs connus (pour le bilan du dimanche),
     * et la différence avec l'instantané de cette date (ou le plus proche avant).
     */
    JsonObject statsTous(JsonObject args, long maintenant) {
        StatsService s = plugin.stats();
        if (s == null) {
            return OperationsLiaison.erreur("stats-indisponibles");
        }
        String depuisTxt = OperationsLiaison.texte(args, "depuis");
        LocalDate depuis = null;
        if (depuisTxt != null) {
            try {
                depuis = LocalDate.parse(depuisTxt);
            } catch (DateTimeParseException e) {
                return OperationsLiaison.erreur("forme");
            }
        }
        CompletableFuture<CompletableFuture<StatsService.Tout>> lance = new CompletableFuture<>();
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        s.noterSkin(p);
                    }
                    lance.complete(s.prendreTout());
                } catch (Throwable t) {
                    lance.completeExceptionally(t);
                }
            });
        } catch (RuntimeException e) {
            return OperationsLiaison.erreur("occupe");
        }
        StatsService.Tout tout;
        try {
            tout = lance.get(DELAI_PRINCIPAL_MS, TimeUnit.MILLISECONDS).get(DELAI_TOUS_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return OperationsLiaison.erreur("occupe");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return OperationsLiaison.erreur("occupe");
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "[Discord] stats-tous", e);
            return OperationsLiaison.erreur("interne");
        }
        JsonObject avant = null;
        LocalDate d = null;
        if (depuis != null) {
            d = Instantanes.auPlusTard(s.instantanes().dates(), depuis);
            if (d != null) {
                try {
                    avant = s.instantanes().lire(d);
                } catch (IOException | RuntimeException e) {
                    avant = null;
                }
            }
        }
        JsonObject o = new JsonObject();
        o.addProperty("t", tout.t());
        if (depuis != null) {
            if (avant != null) {
                JsonObject dep = new JsonObject();
                dep.addProperty("date", d.toString());
                dep.add("t", avant.get("t"));
                o.add("depuis", dep);
            } else {
                o.add("depuis", null);
            }
        }
        JsonArray joueurs = new JsonArray();
        JsonObject anciens = avant != null && avant.get("joueurs") instanceof JsonObject j ? j : new JsonObject();
        for (Map.Entry<String, JsonElement> e : tout.joueurs().entrySet()) {
            JsonObject b = e.getValue().getAsJsonObject();
            JsonObject x = new JsonObject();
            x.addProperty("uuid", e.getKey());
            x.add("pseudo", b.get("pseudo"));
            try {
                Liens.Lien l = liens.parUuid(UUID.fromString(e.getKey()));
                if (l != null) {
                    x.addProperty("discord", l.discord());
                }
            } catch (IllegalArgumentException ex) {
                // pas un UUID
            }
            // participant (vivant, mort ou parti, même déconnecté) d'une partie de Loup-Garou pas finie : le bot le
            // laisse de côté dans le récap du dimanche (sceptique 2.5.3 : « etat » ne montre que les joueurs en ligne)
            try {
                if (participantsLG.contains(UUID.fromString(e.getKey()))) {
                    x.addProperty("loupGarou", true);
                }
            } catch (IllegalArgumentException ex) {
                // pas un UUID
            }
            x.add("survie", b.get("survie"));
            x.add("minijeux", b.get("minijeux"));
            x.add("leqg", b.get("leqg"));
            try {
                ajouterSkin(x, s, UUID.fromString(e.getKey()));
            } catch (IllegalArgumentException ex) {
                // pas un UUID
            }
            if (depuis != null) {
                JsonObject a = anciens.get(e.getKey()) instanceof JsonObject aa ? aa : null;
                x.add("difference", StatsService.difference(b, a, s.compteurs().nonAdditives(UUID.fromString(e.getKey()))));
            }
            joueurs.add(x);
        }
        o.add("joueurs", joueurs);
        return o;
    }

    // ════════════════════════════════════════════════════════════
    //  OperationsLiaison.Joueurs (thread principal)
    // ════════════════════════════════════════════════════════════

    @Override
    public @Nullable OperationsLiaison.Joueur trouver(String qui) {
        try {
            UUID id = UUID.fromString(qui);
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                return new OperationsLiaison.Joueur(id, p.getName());
            }
            OfflinePlayer o = Bukkit.getOfflinePlayer(id);
            return o.hasPlayedBefore() ? new OperationsLiaison.Joueur(id, o.getName() == null ? "" : o.getName()) : null;
        } catch (IllegalArgumentException e) {
            // un pseudo
        }
        if (!qui.matches("[A-Za-z0-9_]{1,16}")) {
            return null;
        }
        Player p = Bukkit.getPlayerExact(qui);
        if (p != null) {
            return new OperationsLiaison.Joueur(p.getUniqueId(), p.getName());
        }
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(qui); // jamais de requête vers Mojang
        if (o != null && o.hasPlayedBefore()) {
            return new OperationsLiaison.Joueur(o.getUniqueId(), o.getName() == null ? qui : o.getName());
        }
        StatsService s = plugin.stats();
        if (s != null) {
            for (UUID id : s.compteurs().joueurs()) {
                if (qui.equalsIgnoreCase(s.compteurs().pseudoDe(id))) {
                    OfflinePlayer x = Bukkit.getOfflinePlayer(id);
                    if (x.hasPlayedBefore()) {
                        return new OperationsLiaison.Joueur(id, s.compteurs().pseudoDe(id));
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void prevenir(UUID uuid, OperationsLiaison.Avis a, String nomDiscord, String par) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            montrer(p, a.name(), nomDiscord, par, 0);
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("avis", a.name());
        o.addProperty("nomDiscord", nomDiscord);
        o.addProperty("par", par);
        o.addProperty("t", System.currentTimeMillis());
        List<JsonObject> l = avis.computeIfAbsent(uuid, k -> new ArrayList<>());
        l.add(o);
        while (l.size() > 10) {
            l.removeFirst();
        }
        sauverAvis();
    }

    @Override
    public void sauver() {
        String contenu = liens.contenu();
        ecrivain.execute(() -> {
            try {
                liens.ecrire(contenu);
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().warning("⚠ [Discord] discord/liens.yml non écrit : " + e.getMessage());
            }
        });
    }

    // ── avis en attente ──

    private Path fichierAvis() {
        return dossier.resolve("avis.json");
    }

    private void chargerAvis() {
        avis.clear();
        Path f = fichierAvis();
        if (!Files.exists(f)) {
            return;
        }
        try {
            JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                List<JsonObject> l = new ArrayList<>();
                for (JsonElement x : e.getValue().getAsJsonArray()) {
                    l.add(x.getAsJsonObject());
                }
                avis.put(UUID.fromString(e.getKey()), l);
            }
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("⚠ [Discord] discord/avis.json illisible (" + e.getMessage() + ") : ignoré");
        }
    }

    private void sauverAvis() {
        JsonObject o = new JsonObject();
        avis.forEach((k, l) -> {
            JsonArray a = new JsonArray();
            l.forEach(a::add);
            o.add(k.toString(), a);
        });
        byte[] data = o.toString().getBytes(StandardCharsets.UTF_8);
        Path f = fichierAvis();
        ecrivain.execute(() -> {
            try {
                Fichiers.ecrireAtomique(f, data);
            } catch (IOException e) {
                plugin.getLogger().warning("⚠ [Discord] discord/avis.json non écrit : " + e.getMessage());
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (liens.majPseudo(p.getUniqueId(), p.getName())) {
            sauver();
        }
        List<JsonObject> l = avis.remove(p.getUniqueId());
        if (l == null || l.isEmpty()) {
            return;
        }
        sauverAvis();
        // après les messages d'accueil (10 s)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) {
                avis.put(p.getUniqueId(), l);
                sauverAvis();
                return;
            }
            for (JsonObject o : l) {
                montrer(p, o.get("avis").getAsString(), o.get("nomDiscord").getAsString(), o.get("par").getAsString(),
                        o.get("t").getAsLong());
            }
        }, 200L); // après l'accueil du module survie et l'annonce des mini-jeux (140 ticks)
    }

    // ════════════════════════════════════════════════════════════
    //  Textes en jeu
    // ════════════════════════════════════════════════════════════

    /** @param t quand c'est arrivé (0 = à l'instant) */
    private void montrer(Player p, String quoi, String nomDiscord, String par, long t) {
        String quand = t == 0 ? "" : "<gray>Pendant ton absence (" + DATE.format(Instant.ofEpochMilli(t)
                .atZone(Instantanes.PARIS)) + ") : </gray>";
        switch (quoi) {
            case "LIE" -> {
                plugin.msg().send(p, quand + "<green>✔ Ton compte est lié à Discord :</green> <white>@<n></white> <gray>(nom"
                        + " d'utilisateur Discord).", Msg.p("n", nomDiscord));
                pasMoi(p);
                ceQueCaChange(p);
            }
            case "LIE_PAR_ADMIN" -> {
                plugin.msg().send(p, quand + "<aqua>🔗 Un admin (<a>) a lié ton compte au compte Discord</aqua> <white>@<n>"
                        + "</white><aqua>.</aqua>", Msg.p("a", par), Msg.p("n", nomDiscord));
                pasMoi(p);
                ceQueCaChange(p);
            }
            case "DELIE_DEPUIS_DISCORD" -> plugin.msg().send(p, quand + "<yellow>🔗 Ton compte n'est plus lié à Discord"
                    + "</yellow> <gray>(@<n>) : tu l'as délié depuis Discord.", Msg.p("n", nomDiscord));
            case "DELIE_PAR_ADMIN" -> plugin.msg().send(p, quand + "<yellow>🔗 Un admin (<a>) a délié ton compte de Discord"
                    + "</yellow> <gray>(@<n>). Tu peux le relier quand tu veux avec <white>/discord lier</white>.",
                    Msg.p("a", par), Msg.p("n", nomDiscord));
            default -> {
            }
        }
    }

    private void pasMoi(Player p) {
        plugin.msg().raw(p, "<gray>Ce n'est pas toi ? </gray><click:run_command:'/discord delier'><hover:show_text:'"
                + "<gray>Délier tout de suite'><red><u>[Ce n'est pas moi → délier]</u></red></hover></click>");
    }

    /** Ce que la liaison change, et ce que les autres peuvent voir (transparence, § 8). */
    private void ceQueCaChange(Player p) {
        plugin.msg().raw(p, "<gold>Ce que ça change :</gold>"
                + "<newline><gray>• Sur Discord, <white>/stat</white> montre tes stats. Tout le monde peut voir tes stats"
                + " générales (<white>/stat</white> avec ton nom), jamais ta position ni ton inventaire."
                + "<newline>• Tes chiffres (morts, blocs, distance…) peuvent apparaître dans le bilan du dimanche à 20 h"
                + " (comme ceux de tout le monde, lié ou pas)."
                + "<newline>• Le vocal n'est jamais enregistré, et personne ne voit ton écran."
                + "<newline>• <white>/discord delier</white> pour tout arrêter.");
    }

    // ════════════════════════════════════════════════════════════
    //  /discord (joueurs)
    // ════════════════════════════════════════════════════════════

    private final class CommandeJeu extends LeqgCommand {

        @Override
        public void execute(CommandSender sender, String[] args) {
            String sous = args.length == 0 ? "" : args[0].toLowerCase(java.util.Locale.ROOT);
            if (!(sender instanceof Player p)) {
                plugin.msg().send(sender, "<gray>Commande des joueurs. Pour l'admin : <white>leqg discord <diag|liens|delier"
                        + " <pseudo>></white>.");
                return;
            }
            switch (sous) {
                case "lier" -> lier(p);
                case "delier", "délier" -> delier(p);
                default -> aide(p);
            }
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            return args.length == 1 ? filter(List.of("lier", "delier"), args) : List.of();
        }
    }

    private void aide(Player p) {
        String invitation = plugin.getConfig().getString("discord", "");
        if (invitation != null && invitation.matches("(?i)https?://\\S+")) {
            p.sendMessage(plugin.msg().prefix().append(Msg.mm("<gray>Le Discord du QG : </gray>"))
                    .append(net.kyori.adventure.text.Component.text(invitation, net.kyori.adventure.text.format.NamedTextColor.AQUA)
                            .decorate(net.kyori.adventure.text.format.TextDecoration.UNDERLINED)
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.openUrl(invitation))));
        }
        if (!actif) {
            plugin.msg().send(p, "<gray>Le lien entre le jeu et le Discord n'est pas allumé sur ce serveur pour l'instant.");
            return;
        }
        Liens.Lien l = liens.parUuid(p.getUniqueId());
        if (l == null) {
            plugin.msg().send(p, "<gray>Ton compte n'est pas lié à Discord. Tape <white>/discord lier</white> pour avoir un"
                    + " code, puis sur le Discord du QG : <white>/minecraft lier</white>.");
        } else {
            plugin.msg().send(p, "<green>Ton compte est lié à</green> <white>@<n></white> <gray>depuis le <d>."
                    + " <white>/discord delier</white> pour délier.", Msg.p("n", l.nomDiscord()),
                    Msg.p("d", DATE.format(Instant.ofEpochMilli(l.depuis()).atZone(Instantanes.PARIS))));
        }
    }

    private void lier(Player p) {
        if (!actif) {
            plugin.msg().send(p, "<gray>Le lien entre le jeu et le Discord n'est pas allumé sur ce serveur pour l'instant :"
                    + " demande à l'admin.");
            return;
        }
        if (plugin.state() != null && plugin.state().isLoadFailed()) {
            plugin.msg().send(p, "<red>Impossible pour le moment</red> <gray>(le serveur est en mode sécurité).");
            return;
        }
        Liens.Lien l = liens.parUuid(p.getUniqueId());
        if (l != null) {
            plugin.msg().send(p, "<gray>Ton compte est déjà lié à <white>@<n></white>. Pour en changer : <white>/discord"
                    + " delier</white> d'abord.", Msg.p("n", l.nomDiscord()));
            return;
        }
        long bloque = codes.bloqueJusqua();
        if (bloque > 0) {
            plugin.msg().send(p, "<red>Les liaisons sont fermées pour un moment</red> <gray>(trop de codes faux tapés sur"
                    + " Discord). Réessaie dans une heure, ou demande à l'admin.");
            return;
        }
        CodesLiaison.Code c = codes.creer(p.getUniqueId(), p.getName());
        long minutes = Math.max(1, Math.round(codes.duree() / 60_000.0));
        // le code ne contient que des lettres et chiffres de CodesLiaison.ALPHABET : sûr dans le texte MiniMessage
        plugin.msg().send(p, "<aqua>🔗 Ton code :</aqua> <click:copy_to_clipboard:'" + c.code() + "'><hover:show_text:'<gray>"
                + "Clique pour le copier'><white><bold>" + CodesLiaison.afficher(c.code()) + "</bold></white></hover></click>"
                + " <gray>(clique pour le copier)");
        plugin.msg().raw(p, "<gray>Sur le Discord du QG, tape :</gray> <white>/minecraft lier code:<c></white>",
                Msg.p("c", c.code()));
        plugin.msg().raw(p, "<gray>Il marche <m>, une seule fois. <red>Ne le donne à personne</red>, même pas à un admin.",
                Msg.p("m", TextUtil.count(minutes, "minute", "minutes")));
    }

    private void delier(Player p) {
        if (!actif) {
            plugin.msg().send(p, "<gray>Le lien entre le jeu et le Discord n'est pas allumé sur ce serveur pour l'instant.");
            return;
        }
        codes.annuler(p.getUniqueId());
        Liens.Lien l = liaison.delierEnJeu(p.getUniqueId());
        if (l == null) {
            plugin.msg().send(p, "<gray>Ton compte n'est lié à aucun compte Discord.");
            return;
        }
        plugin.msg().send(p, "<green>✔ Ton compte n'est plus lié à</green> <white>@<n></white><green>.</green> <gray>Plus rien"
                + " n'est relié à ton Discord (tes stats restent celles d'un joueur du serveur).", Msg.p("n", l.nomDiscord()));
    }

    // ════════════════════════════════════════════════════════════
    //  leqg discord liens | delier <pseudo> (admins)
    // ════════════════════════════════════════════════════════════

    void commandeLiens(CommandSender sender) {
        if (!actif) {
            plugin.msg().send(sender, "<gray>Le module Discord est désactivé (discord.yml).");
            return;
        }
        List<Liens.Lien> tous = liens.tous();
        plugin.msg().send(sender, "<gold>Comptes liés</gold> <gray>(<n>)", Msg.p("n", TextUtil.count(tous.size(),
                "compte", "comptes")));
        for (Liens.Lien l : tous) {
            plugin.msg().raw(sender, "<gray> • <white><p></white> ↔ @<d> <dark_gray>(<i>) depuis le <t><b>",
                    Msg.p("p", l.pseudo()), Msg.p("d", l.nomDiscord()), Msg.p("i", l.discord()),
                    Msg.p("t", DATE.format(Instant.ofEpochMilli(l.depuis()).atZone(Instantanes.PARIS))),
                    Msg.p("b", l.par().isEmpty() ? "" : ", par " + l.par()));
        }
        String pb = liens.probleme();
        if (pb != null) {
            plugin.msg().send(sender, "<yellow>⚠ <t>", Msg.p("t", pb));
        }
    }

    void commandeDelier(CommandSender sender, String qui) {
        if (!actif) {
            plugin.msg().send(sender, "<gray>Le module Discord est désactivé (discord.yml).");
            return;
        }
        String auteur = sender instanceof Player p ? p.getName() + " (jeu)" : "console";
        Liens.Lien l = liaison.delierParAdminEnJeu(qui, auteur);
        if (l == null) {
            plugin.msg().send(sender, "<gray><q> n'est lié à aucun compte Discord.", Msg.p("q", qui));
        } else {
            plugin.msg().send(sender, "<green>✔ <p> n'est plus lié à @<d>.</green> <gray>Le joueur est prévenu en jeu.",
                    Msg.p("p", l.pseudo()), Msg.p("d", l.nomDiscord()));
        }
    }

    /** Lignes pour {@code leqg discord diag}. */
    List<String[]> lignesDiag() {
        List<String[]> out = new ArrayList<>();
        out.add(new String[]{"info", "Liaison : " + TextUtil.count(liens.taille(), "compte lié", "comptes liés") + ", "
                + TextUtil.count(codes.codesEnCours(), "code en cours", "codes en cours")});
        long b = codes.bloqueJusqua();
        if (b > 0) {
            out.add(new String[]{"warn", "Liaisons fermées jusqu'à " + java.time.format.DateTimeFormatter.ofPattern("HH:mm")
                    .format(Instant.ofEpochMilli(b).atZone(Instantanes.PARIS)) + " : 30 codes faux en une heure (un bot"
                    + " qui essaie de deviner ?). leqg discord debloquer les rouvre."});
        }
        String pb = liens.probleme();
        if (pb != null) {
            out.add(new String[]{"warn", pb});
        }
        return out;
    }
}
