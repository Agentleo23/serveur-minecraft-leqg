package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.social.SallesJeu;
import fr.leqg.social.voice.VoiceRouter;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Une partie de Meurtre au QG (thread principal). L'état du jeu (rôles, armes, or, fin) est dans {@link Enquete} ; ici,
 * ce qui se voit et se touche : les rôles annoncés en secret, l'épée et l'arc, l'or posé sur la carte, l'épée lancée,
 * l'arc tombé, les corps, les pseudos cachés, le salon des morts (chat et vocal), le tableau, la barre de boss, et le
 * dénouement (qui était qui, qui a tué qui).
 *
 * <p>Règle d'or : on ne touche qu'aux joueurs de CETTE partie, dans l'arène ({@link Partie#dansLArene}) ; un joueur parti
 * (survie, déconnexion) n'est jamais touché, on retire seulement ce que le jeu lui montrait.
 */
public final class PartieMeurtre extends Jeu {

    static final String OBJET = "meurtre_objet";
    static final String EQUIPE_CACHEE = "mm_cache";
    static final int CASE_ARME = 1;
    static final int CASE_FLECHE = 2;
    static final int CASE_BOUSSOLE = 3;
    static final int CASE_OR = 8;
    /** Distance (au carré) à laquelle on ramasse un lingot ou l'arc. */
    static final double RAMASSER2 = 1.5 * 1.5;
    /** L'épée lancée : vitesse (blocs par tick), portée. */
    static final double VITESSE_EPEE = 1.15;
    static final int PORTEE_EPEE_TICKS = 34;

    enum Phase { DEBUT, JEU, FINIE }

    /** Une épée lancée en vol. */
    private static final class Couteau {
        final UUID lanceur;
        final ItemDisplay vue;
        final Location pos;
        final Vector dir;
        int ticks;

        Couteau(UUID lanceur, ItemDisplay vue, Location pos, Vector dir) {
            this.lanceur = lanceur;
            this.vue = vue;
            this.pos = pos;
            this.dir = dir;
        }
    }

    private final ReglagesMeurtre reglages;
    private final CarteDessinee carte;
    private final String prefixeSalle;
    private final SplittableRandom hasard;

    private @Nullable Enquete enquete;
    private Phase phase = Phase.DEBUT;
    private long debut = -1;
    private long armes = -1;
    private long finMinuterie = -1;
    private long ticks;
    private @Nullable BukkitTask tache;

    private final BossBar barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
    private final Set<UUID> barreVue = new HashSet<>();
    private final Set<UUID> heureVue = new HashSet<>();
    private final Set<UUID> equipeVue = new HashSet<>();

    /** L'or posé sur la carte : numéro du point → l'objet au sol. */
    private final Map<Integer, Item> orAuSol = new HashMap<>();
    private long prochainOr;
    private final List<Couteau> couteaux = new ArrayList<>();
    private final Map<UUID, Long> epeeRetour = new HashMap<>();
    private final Map<UUID, Long> flecheRetour = new HashMap<>();
    private final Map<UUID, Location> derniereLoc = new HashMap<>();
    private @Nullable ItemDisplay arcVue;
    private @Nullable Location arcLieu;
    private boolean boussoleAnnoncee;
    private final List<Entity> corps = new ArrayList<>();
    /** Le chat des morts, écrit dans le journal du serveur à la fin seulement (il pourrait trahir le meurtrier). */
    private final List<String> journalSecret = new ArrayList<>();

    private @Nullable Classement.Resultat resultat;
    private boolean compte;
    private boolean statsComptees;

    PartieMeurtre(Partie partie, ReglagesMeurtre reglages, CarteDessinee carte) {
        super(partie);
        this.reglages = reglages;
        this.carte = carte;
        this.prefixeSalle = "mm:" + partie.id() + "/";
        this.hasard = new SplittableRandom(partie.graine() ^ 0x4F52L);
    }

    private @Nullable LeqgPlugin leqg() {
        return partie.cadre().plugin() instanceof LeqgPlugin l ? l : null;
    }

    @Nullable Enquete enquete() {
        return enquete;
    }

    Phase phase() {
        return phase;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation et départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        World w = partie.world();
        if (partie.plan().generateur() instanceof GenerateurMaquette g && !g.invalides().isEmpty()) {
            partie.cadre().plugin().getLogger().warning("[minijeux] Meurtre au QG : " + TextUtil.count(
                    g.invalides().size(), "état de bloc inconnu", "états de bloc inconnus") + " dans la carte : "
                    + String.join(", ", g.invalides()));
        }
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(carte.heure());
        }
        if (Espaces.isMiniJeux(w)) {
            // la barre de repérage dirait où se cachent les autres (et qui s'approche)
            w.setGameRule(org.bukkit.GameRules.LOCATOR_BAR, false);
            try {
                w.setViewDistance(Math.min(10, carte.rayonChunks() + 2));
            } catch (RuntimeException e) {
                // réglage refusé : on garde celui de l'arène
            }
        }
        // les blocs à contenu (lits, tonneaux, fourneaux, pupitres…) reposés par le monde : leur contenu est créé
        carte.maquette().pourChaque((x, y, z, etat) -> {
            String id = Maquette.id(etat);
            id = id.substring(id.indexOf(':') + 1);
            if (id.endsWith("_bed") || id.endsWith("banner") || id.equals("chest") || id.endsWith("campfire")
                    || id.equals("chiseled_bookshelf") || id.equals("barrel") || id.equals("enchanting_table")
                    || id.equals("jukebox") || id.equals("brewing_stand") || id.equals("furnace") || id.equals("smoker")
                    || id.equals("blast_furnace") || id.equals("lectern") || id.equals("decorated_pot")
                    || id.equals("bell")) {
                try {
                    BlockData d = Bukkit.createBlockData(etat.startsWith("minecraft:") ? etat : "minecraft:" + etat);
                    w.getBlockAt(x, y, z).setBlockData(d, false);
                } catch (IllegalArgumentException e) {
                    partie.cadre().plugin().getLogger().warning("[meurtre] bloc illisible : " + etat);
                }
            }
        });
        for (Ornement o : carte.ornements()) {
            try {
                Ornements.poser(w, o);
            } catch (RuntimeException e) {
                partie.cadre().plugin().getLogger().warning("[meurtre] ornement non posé en " + o.x() + " " + o.y() + " "
                        + o.z() + " : " + e.getMessage());
            }
        }
    }

    @Override
    public void demarrer() {
        long now = System.currentTimeMillis();
        Map<UUID, String> joueurs = new LinkedHashMap<>();
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                joueurs.put(part.id(), part.nom());
            }
        }
        Enquete e = new Enquete(joueurs, partie.graine(), reglages.deuxMeurtriersA(joueurs.size()),
                reglages.orPourArc());
        enquete = e;
        debut = now;
        armes = now + reglages.armesApresSec() * 1000L;
        finMinuterie = armes + reglages.dureePartieSec(joueurs.size()) * 1000L;
        prochainOr = now + 1000;
        phase = Phase.DEBUT;
        String carteTexte = "<gray>Carte : <aqua>" + carte.carte().nom() + "</aqua>.";
        for (Player p : partie.joueursDansLArene()) {
            Role r = e.role(p.getUniqueId());
            if (r == null) {
                continue;
            }
            p.getInventory().clear();
            habiller(p);
            p.getInventory().setHeldItemSlot(0);
            annoncerRole(p, r, e);
            partie.cadre().msg().send(p, carteTexte);
            derniereLoc.put(p.getUniqueId(), p.getLocation());
        }
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : Meurtre au QG, "
                + carte.carte().nom() + ", " + TextUtil.count(joueurs.size(), "joueur", "joueurs") + ".");
        // de l'or tout de suite, un peu partout
        int debutOr = Math.min(maxOr(), 3 + joueurs.size());
        for (int i = 0; i < debutOr; i++) {
            poserOr();
        }
        tache = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), this::chaqueTick, 1L, 1L);
    }

    private void annoncerRole(Player p, Role r, Enquete e) {
        int sec = reglages.armesApresSec();
        String quand = sec <= 0 ? "Tout de suite" : "Dans " + TextUtil.count(sec, "seconde", "secondes");
        if (e.solo()) {
            partie.cadre().msg().title(p, "<aqua>Entraînement", "<gray>Ramasse l'or et essaie l'arc", 5, 60, 10);
            partie.cadre().msg().send(p, "<red>Meurtre au QG</red> <gray>: entraînement. " + quand
                    + ", tu reçois l'arc du détective (la flèche revient toute seule). Ramasse l'or : à "
                    + TextUtil.count(e.orPourArc(), "lingot", "lingots") + ", un innocent gagne un arc.");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.2f);
            return;
        }
        switch (r) {
            case MEURTRIER -> {
                partie.cadre().msg().title(p, "<red>Tu es le meurtrier", "<gray>Élimine tout le monde sans te faire prendre",
                        5, 70, 15);
                partie.cadre().msg().send(p, "<red>Tu es le meurtrier.</red> <gray>" + quand
                        + ", tu reçois ton épée : un coup suffit." + (reglages.lancerEpee() ? " Clic droit : tu la lances"
                        + " (elle revient au bout de " + TextUtil.count(reglages.retourEpeeSec(), "seconde", "secondes")
                        + ")." : "") + " Ne te fais pas voir !");
                List<String> complices = e.meurtriers().stream().filter(x -> !x.equals(p.getUniqueId())).map(e::nom)
                        .toList();
                if (!complices.isEmpty()) {
                    partie.cadre().msg().send(p, "<red>Ton complice :</red> <white>" + Msg.mini().escapeTags(
                            Classement.liste(complices)) + "</white><gray>. Vous ne pouvez pas vous blesser.");
                }
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.35f, 1.4f);
            }
            case DETECTIVE -> {
                partie.cadre().msg().title(p, "<aqua>Tu es le détective", "<gray>Trouve le meurtrier et tire-lui dessus",
                        5, 70, 15);
                partie.cadre().msg().send(p, "<aqua>Tu es le détective.</aqua> <gray>" + quand
                        + ", tu reçois ton arc et une flèche qui revient toute seule. Une flèche tue d'un coup. Attention :"
                        + " si tu tues un innocent, tu meurs avec lui (et l'arc tombe).");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.9f, 1.2f);
            }
            case INNOCENT -> {
                partie.cadre().msg().title(p, "<green>Tu es innocent", "<gray>Survis, et ramasse de l'or", 5, 70, 15);
                partie.cadre().msg().send(p, "<green>Tu es innocent.</green> <gray>Un meurtrier se cache parmi vous. "
                        + "Ramasse " + TextUtil.count(e.orPourArc(), "lingot", "lingots") + " d'or pour gagner un arc, et"
                        + " méfie-toi de tout le monde. Les innocents gagnent si le meurtrier meurt, ou s'ils tiennent "
                        + "jusqu'à la fin du temps.");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Chaque tick
    // ════════════════════════════════════════════════════════════

    private void chaqueTick() {
        Enquete e = enquete;
        if (e == null || phase == Phase.FINIE) {
            return;
        }
        if (partie.etat() != fr.leqg.minijeux.jeu.Cycle.Etat.EN_COURS) {
            // partie arrêtée (admin, désertée) : plus rien ne bouge pendant l'écran de fin (ni armes, ni or, ni épée
            // lancée qui tuerait encore quelqu'un)
            for (Couteau c : couteaux) {
                c.vue.remove();
            }
            couteaux.clear();
            return;
        }
        try {
            ticks++;
            long now = System.currentTimeMillis();
            if (phase == Phase.DEBUT && now >= armes) {
                armer(e);
            }
            avancerCouteaux(e);
            if (ticks % 2 == 0) {
                ramasser(e);
            }
            retours(e, now);
            if (ticks % 10 == 0) {
                arcQuiBrille();
            }
            if (ticks % 40 == 0) {
                orQuiBrille();
            }
            if (ticks % 20 == 0) {
                if (now >= prochainOr) {
                    poserOr();
                    prochainOr = now + Math.max(1, reglages.orIntervalleSec()) * 1000L;
                }
                boussole(e, now);
                afficher(e, now);
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.WARNING, "Meurtre au QG : erreur pendant la partie", t);
        }
    }

    /** Les armes sont distribuées : l'épée du meurtrier, l'arc du détective. */
    private void armer(Enquete e) {
        phase = Phase.JEU;
        e.armer();
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (!vivantEnJeu(p)) {
                continue;
            }
            if (e.meurtrier(id)) {
                p.getInventory().setItem(CASE_ARME, epee());
                partie.cadre().msg().title(p, "", "<red>Ton épée est prête", 0, 30, 10);
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 0.8f);
            } else if (e.arc(id) != null) {
                donnerArc(p, e.arc(id) == Enquete.Arc.DETECTIVE);
                partie.cadre().msg().title(p, "", "<aqua>Ton arc est prêt", 0, 30, 10);
            } else {
                partie.cadre().msg().title(p, "", e.solo() ? "" : "<gray>Le meurtrier est armé…", 0, 30, 10);
            }
            if (!e.solo()) {
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 0.5f, 0.6f);
            }
        }
    }

    // ── l'or ──

    private int maxOr() {
        int n = enquete == null ? 4 : enquete.roles().size();
        return Math.max(4, Math.min(carte.or().size() / 2, 6 + 2 * n));
    }

    /** Pose un lingot sur un point libre au hasard (s'il en reste et qu'on n'a pas déjà trop d'or au sol). */
    private void poserOr() {
        orAuSol.values().removeIf(it -> !it.isValid());
        if (orAuSol.size() >= maxOr()) {
            return;
        }
        List<Integer> libres = new ArrayList<>();
        for (int i = 0; i < carte.or().size(); i++) {
            if (!orAuSol.containsKey(i)) {
                libres.add(i);
            }
        }
        if (libres.isEmpty()) {
            return;
        }
        int i = libres.get(hasard.nextInt(libres.size()));
        int[] o = carte.or().get(i);
        World w = partie.world();
        Location l = new Location(w, o[0] + 0.5, o[1] + 0.15, o[2] + 0.5);
        ItemStack lingot = ItemStack.of(Material.GOLD_INGOT);
        lingot.editMeta(m -> m.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, "or_sol"));
        Item it = w.dropItem(l, lingot, x -> {
            x.setCanPlayerPickup(false);
            x.setCanMobPickup(false);
            x.setUnlimitedLifetime(true);
            x.setVelocity(new Vector());
            x.setPersistent(false);
            x.setGlowing(false);
        });
        orAuSol.put(i, it);
        lumiereOr(i, true);
    }

    /**
     * Une petite lumière invisible là où un lingot est posé (niveau 8) : on le voit dans un coin sombre, sans contour
     * lumineux à travers les murs (qui ferait de la carte une chasse au trésor et guiderait le meurtrier).
     */
    private void lumiereOr(int i, boolean allumer) {
        int[] o = carte.or().get(i);
        Block bl = partie.world().getBlockAt(o[0], o[1], o[2]);
        if (allumer && bl.getType().isAir()) {
            bl.setBlockData(Bukkit.createBlockData("minecraft:light[level=8]"), false);
        } else if (!allumer && bl.getType() == Material.LIGHT) {
            bl.setType(Material.AIR, false);
        }
    }

    /** Une petite étincelle dorée au-dessus de chaque lingot, toutes les deux secondes. */
    private void orQuiBrille() {
        for (Item it : orAuSol.values()) {
            if (it.isValid()) {
                it.getWorld().spawnParticle(Particle.WAX_ON, it.getLocation().add(0, 0.6, 0), 2, 0.12, 0.15, 0.12, 0);
            }
        }
    }

    /** Ceux qui passent sur un lingot ou sur l'arc tombé les ramassent. */
    private void ramasser(Enquete e) {
        for (Player p : partie.joueursDansLArene()) {
            if (!vivantEnJeu(p)) {
                continue;
            }
            UUID id = p.getUniqueId();
            Location pl = p.getLocation();
            if (p.isOnGround()) {
                derniereLoc.put(id, pl);
            }
            for (Iterator<Map.Entry<Integer, Item>> iter = orAuSol.entrySet().iterator(); iter.hasNext(); ) {
                Map.Entry<Integer, Item> en = iter.next();
                Item it = en.getValue();
                if (!it.isValid()) {
                    lumiereOr(en.getKey(), false);
                    iter.remove();
                    continue;
                }
                Location il = it.getLocation();
                double dx = il.getX() - pl.getX();
                double dz = il.getZ() - pl.getZ();
                double dy = il.getY() - pl.getY();
                if (dx * dx + dz * dz <= RAMASSER2 && dy > -1.2 && dy < 1.8) {
                    it.remove();
                    lumiereOr(en.getKey(), false);
                    iter.remove();
                    prendreOr(p, e);
                }
            }
            Location a = arcLieu;
            if (a != null && e.arcAuSol() && a.getWorld().equals(pl.getWorld())) {
                double dx = a.getX() - pl.getX();
                double dz = a.getZ() - pl.getZ();
                double dy = a.getY() - pl.getY();
                if (dx * dx + dz * dz <= RAMASSER2 && Math.abs(dy) < 2) {
                    if (e.ramasserArc(id)) {
                        retirerArcAuSol();
                        donnerArc(p, true);
                        partie.cadre().msg().title(p, "", "<aqua>Tu as l'arc du détective !", 0, 40, 10);
                        for (Player x : partie.joueursDansLArene()) {
                            if (!x.equals(p)) {
                                partie.cadre().msg().actionBar(x, 3000, "<aqua>Quelqu'un a ramassé l'arc du détective.");
                            }
                        }
                    } else if (e.meurtrier(id) && ticks % 40 == 0) {
                        partie.cadre().msg().actionBar(p, "<gray>Tu ne peux pas prendre l'arc.");
                    }
                }
            }
        }
    }

    private void prendreOr(Player p, Enquete e) {
        Enquete.Lingot l = e.ramasserOr(p.getUniqueId());
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.6f);
        mettreOr(p, l.or());
        if (l.arcGagne()) {
            donnerArc(p, false);
            partie.cadre().msg().title(p, "", "<gold>Tu as gagné un arc !", 0, 40, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
        } else if (!e.meurtrier(p.getUniqueId()) && e.arc(p.getUniqueId()) == null) {
            partie.cadre().msg().actionBar(p, 1500, "<gold>+1 lingot <gray>(" + l.or() + "/" + e.orPourArc() + ")");
        } else {
            partie.cadre().msg().actionBar(p, 1500, "<gold>+1 lingot");
        }
    }

    private void mettreOr(Player p, int n) {
        if (n <= 0) {
            p.getInventory().setItem(CASE_OR, null);
            return;
        }
        ItemStack or = objet(Material.GOLD_INGOT, "or", "<gold>Or", List.of("<gray>Ramasse-en " + reglages.orPourArc()
                + " pour gagner un arc."));
        or.setAmount(Math.min(64, n));
        p.getInventory().setItem(CASE_OR, or);
    }

    // ── les armes ──

    private void donnerArc(Player p, boolean detective) {
        p.getInventory().setItem(CASE_ARME, arc(detective));
        p.getInventory().setItem(CASE_FLECHE, fleche());
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.8f, 1f);
    }

    /** L'épée lancée revient, la flèche aussi. */
    private void retours(Enquete e, long now) {
        for (Iterator<Map.Entry<UUID, Long>> it = epeeRetour.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> x = it.next();
            if (now < x.getValue()) {
                continue;
            }
            it.remove();
            Player p = Bukkit.getPlayer(x.getKey());
            if (p != null && vivantEnJeu(p) && e.meurtrier(x.getKey()) && phase == Phase.JEU) {
                p.getInventory().setItem(CASE_ARME, epee());
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.6f, 1.2f);
            }
        }
        for (Iterator<Map.Entry<UUID, Long>> it = flecheRetour.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> x = it.next();
            if (now < x.getValue()) {
                continue;
            }
            it.remove();
            Player p = Bukkit.getPlayer(x.getKey());
            if (p != null && vivantEnJeu(p) && e.arc(x.getKey()) != null && phase == Phase.JEU) {
                ItemStack f = p.getInventory().getItem(CASE_FLECHE);
                if (f == null || f.getType() != Material.ARROW) {
                    p.getInventory().setItem(CASE_FLECHE, fleche());
                }
            }
        }
    }

    // ── l'épée lancée ──

    private void lancer(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Location start = eye.clone().add(dir.clone().multiply(0.6)).add(0, -0.25, 0);
        p.getInventory().setItem(CASE_ARME, null);
        epeeRetour.put(p.getUniqueId(), System.currentTimeMillis() + reglages.retourEpeeSec() * 1000L);
        ItemDisplay vue = partie.world().spawn(start, ItemDisplay.class, d -> {
            d.setItemStack(ItemStack.of(Material.IRON_SWORD));
            d.setPersistent(false);
            d.setTeleportDuration(1);
            float yaw = (float) Math.toRadians(-start.getYaw());
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(yaw, 0, 1, 0),
                    new Vector3f(0.9f, 0.9f, 0.9f), new AxisAngle4f((float) Math.toRadians(-45), 0, 0, 1)));
        });
        couteaux.add(new Couteau(p.getUniqueId(), vue, start, dir));
        partie.world().playSound(start, Sound.ITEM_TRIDENT_THROW, 1f, 1.1f);
        partie.world().playSound(start, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.3f);
        partie.world().spawnParticle(Particle.SWEEP_ATTACK, start, 1, 0, 0, 0, 0);
    }

    private void avancerCouteaux(Enquete e) {
        for (Iterator<Couteau> it = couteaux.iterator(); it.hasNext(); ) {
            Couteau c = it.next();
            c.ticks++;
            Player lanceur = Bukkit.getPlayer(c.lanceur);
            if (c.ticks > PORTEE_EPEE_TICKS || !c.vue.isValid() || lanceur == null || !e.vivant(c.lanceur)) {
                c.vue.remove();
                it.remove();
                continue;
            }
            World w = c.pos.getWorld();
            RayTraceResult r = w.rayTrace(c.pos, c.dir, VITESSE_EPEE, FluidCollisionMode.NEVER, true, 0.35,
                    x -> x instanceof Player t && !t.getUniqueId().equals(c.lanceur) && vivantEnJeu(t)
                            && !e.meurtrier(t.getUniqueId())); // elle traverse le complice (ils ne se blessent pas)
            if (r != null && r.getHitEntity() instanceof Player cible) {
                c.vue.remove();
                it.remove();
                tuer(e.poignarder(c.lanceur, cible.getUniqueId(), Enquete.Arme.EPEE_LANCEE, now()), lanceur,
                        Enquete.Arme.EPEE_LANCEE);
                continue;
            }
            if (r != null && r.getHitBlock() != null) {
                w.playSound(r.getHitPosition().toLocation(w), Sound.ITEM_TRIDENT_HIT_GROUND, 0.7f, 1.2f);
                c.vue.remove();
                it.remove();
                continue;
            }
            // une traînée tout le long du vol : on voit d'où elle vient, même entre deux images
            Location avant = c.pos.clone();
            c.pos.add(c.dir.clone().multiply(VITESSE_EPEE));
            c.vue.teleport(c.pos);
            for (double t = 0; t < 1; t += 0.34) {
                w.spawnParticle(Particle.CRIT, avant.clone().add(c.dir.clone().multiply(VITESSE_EPEE * t)), 1, 0.02, 0.02,
                        0.02, 0);
            }
        }
    }

    private long now() {
        return System.currentTimeMillis() - Math.max(0, debut);
    }

    // ── la mort ──

    /** Applique un coup : les morts deviennent des corps et des spectateurs ; l'arc du détective tombe s'il le faut. */
    private void tuer(Enquete.Coup c, @Nullable Player tueur, Enquete.Arme arme) {
        Enquete e = enquete;
        if (e == null || c.rien()) {
            return;
        }
        for (UUID id : c.morts()) {
            Player d = Bukkit.getPlayer(id);
            boolean ici = d != null && partie.dansLArene(d);
            Location l = ici ? d.getLocation() : derniereLoc.get(id);
            if (l == null) {
                continue;
            }
            if (ici) {
                deposerCorps(d, l);
            }
            if (id.equals(c.arcTombe())) {
                poserArcAuSol(sol(l));
            }
            partie.world().playSound(l, Sound.ENTITY_PLAYER_HURT, 1f, 0.8f);
            partie.world().spawnParticle(Particle.DAMAGE_INDICATOR, l.clone().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.1);
            if (!ici) {
                continue;
            }
            Location la = l.clone();
            partie.eliminer(d, null, null);
            if (partie.dansLArene(d)) {
                d.teleport(la.add(0, 0.5, 0)); // il regarde depuis l'endroit où il est tombé
                poserSalle(d);
                // ce que le mort apprend
                String qui = tueur == null ? "" : Msg.mini().escapeTags(tueur.getName());
                String sous;
                if (c.bavure() && tueur != null && id.equals(tueur.getUniqueId())) {
                    partie.cadre().msg().title(d, "<red>Tu as tué un innocent !", "<gray>Tu meurs avec lui", 5, 60, 15);
                    continue;
                } else if (c.bavure()) {
                    sous = "<white>" + qui + "</white> <gray>t'a tiré dessus par erreur";
                } else if (e.meurtrier(id)) {
                    sous = "<gray>Abattu par <white>" + qui + "</white>";
                } else {
                    sous = "<gray>Le meurtrier, c'était <red>" + qui + "</red>";
                }
                partie.cadre().msg().title(d, "<red>Tu es mort", sous, 5, 60, 15);
                partie.cadre().msg().send(d, "<dark_gray>☠</dark_gray> <gray>Tu es mort " + arme.texte() + ". Tu regardes"
                        + " la fin de la partie : les vivants ne te voient pas et ne t'entendent pas.");
            }
        }
        // les vivants : quelqu'un est mort (sans dire qui)
        for (Player x : partie.joueursDansLArene()) {
            if (vivantEnJeu(x)) {
                partie.cadre().msg().actionBar(x, 2500, "<red>☠</red> <gray>Quelqu'un est mort… <white>"
                        + TextUtil.count(e.innocentsVivants(), "innocent en vie", "innocents en vie"));
            }
        }
        if (c.heros() != null) {
            Player h = Bukkit.getPlayer(c.heros());
            if (h != null && partie.dansLArene(h)) {
                h.playSound(h.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
            }
        }
    }

    /** Le sol sous ce point (pour poser l'arc sur un plancher, même si le joueur était en l'air). */
    private Location sol(Location l) {
        Location x = l.clone();
        for (int i = 0; i < 8 && x.getBlockY() > partie.world().getMinHeight(); i++) {
            Block b = x.clone().add(0, -1, 0).getBlock();
            if (b.getType().isSolid()) {
                break;
            }
            x.add(0, -1, 0);
        }
        return x;
    }

    /** Un corps allongé là où le joueur est tombé (un mannequin avec son skin, sans nom). */
    private void deposerCorps(Player d, Location l) {
        try {
            Location at = sol(l);
            at.setPitch(0);
            Mannequin m = partie.world().spawn(at, Mannequin.class, x -> {
                x.setProfile(ResolvableProfile.resolvableProfile(d.getPlayerProfile()));
                x.setImmovable(true);
                x.setInvulnerable(true);
                x.setSilent(true);
                x.setPersistent(false);
                x.setCollidable(false);
                x.setAI(false);
                x.setDescription(null);
                x.customName(null);
                x.setCustomNameVisible(false);
                x.setPose(Pose.SLEEPING, true);
            });
            corps.add(m);
            // le corps n'a pas de pseudo au-dessus de la tête
            for (Player x : partie.joueursDansLArene()) {
                Scoreboard sb = partie.cadre().tableau().scoreboard(x.getUniqueId());
                Team t = sb == null ? null : sb.getTeam(EQUIPE_CACHEE);
                if (t != null) {
                    t.addEntry(m.getUniqueId().toString());
                }
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Meurtre au QG : corps", t);
        }
    }

    // ── l'arc tombé ──

    private void poserArcAuSol(Location l) {
        retirerArcAuSol();
        Location at = l.clone();
        at.setX(at.getBlockX() + 0.5);
        at.setZ(at.getBlockZ() + 0.5);
        at.setY(at.getBlockY() + 0.9);
        arcLieu = at.clone();
        arcVue = partie.world().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(ItemStack.of(Material.BOW));
            d.setPersistent(false);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.AQUA);
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.1f, 1.1f, 1.1f),
                    new AxisAngle4f()));
        });
        for (Player x : partie.joueursDansLArene()) {
            partie.cadre().msg().title(x, "<aqua>L'arc est tombé !", "<gray>L'arc du détective : un innocent peut le"
                    + " ramasser", 0, 50, 10);
            x.playSound(x.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.7f);
        }
    }

    private void retirerArcAuSol() {
        if (arcVue != null) {
            arcVue.remove();
        }
        arcVue = null;
        arcLieu = null;
    }

    /** Un rayon de lumière au-dessus de l'arc tombé, pour qu'on le trouve. */
    private void arcQuiBrille() {
        Location a = arcLieu;
        if (a == null) {
            return;
        }
        World w = a.getWorld();
        for (double y = 0.3; y < 8; y += 0.5) {
            w.spawnParticle(Particle.END_ROD, a.clone().add(0, y, 0), 1, 0.02, 0.02, 0.02, 0);
        }
    }

    // ── la dernière minute : la boussole du meurtrier ──

    private void boussole(Enquete e, long now) {
        if (e.solo() || phase != Phase.JEU || reglages.boussoleSec() <= 0
                || finMinuterie - now > reglages.boussoleSec() * 1000L) {
            return;
        }
        if (!boussoleAnnoncee) {
            boussoleAnnoncee = true;
            for (Player x : partie.joueursDansLArene()) {
                partie.cadre().msg().title(x, "", e.meurtrier(x.getUniqueId()) && vivantEnJeu(x)
                        ? "<red>Ta boussole montre le plus proche" : "<red>Le meurtrier a une boussole !", 0, 50, 10);
                x.playSound(x.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
            }
        }
        for (UUID m : e.meurtriers()) {
            Player p = Bukkit.getPlayer(m);
            if (p == null || !vivantEnJeu(p)) {
                continue;
            }
            Player proche = null;
            double best = Double.MAX_VALUE;
            for (UUID i : e.innocentsEnVie()) {
                Player x = Bukkit.getPlayer(i);
                if (x != null && vivantEnJeu(x)) {
                    double d = x.getLocation().distanceSquared(p.getLocation());
                    if (d < best) {
                        best = d;
                        proche = x;
                    }
                }
            }
            if (proche == null) {
                continue;
            }
            ItemStack b = objet(Material.COMPASS, "boussole", "<red>Boussole", List.of("<gray>Elle montre l'innocent le plus "
                    + "proche."));
            Location cible = proche.getLocation();
            b.editMeta(CompassMeta.class, cm -> {
                cm.setLodestone(cible);
                cm.setLodestoneTracked(false);
            });
            p.getInventory().setItem(CASE_BOUSSOLE, b);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes des joueurs
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event ev) {
        Enquete e = enquete;
        switch (ev) {
            case EntityDamageByEntityEvent d -> {
                d.setCancelled(true); // personne ne prend de vrais dégâts : seuls l'épée et les flèches tuent
                if (e == null || phase != Phase.JEU || !(d.getEntity() instanceof Player cible) || !vivantEnJeu(cible)) {
                    return;
                }
                if (d.getDamager() instanceof AbstractArrow fl) {
                    fl.remove();
                    tuer(e.tirer(p.getUniqueId(), cible.getUniqueId(), now()), p, Enquete.Arme.ARC);
                } else if (d.getDamager().equals(p) && coupDirect(d.getCause())
                        && estObjet(p.getInventory().getItemInMainHand(), "epee")) {
                    // un coup direct seulement : le balayage de l'épée (les voisins de la cible) ne tue personne
                    tuer(e.poignarder(p.getUniqueId(), cible.getUniqueId(), Enquete.Arme.EPEE, now()), p,
                            Enquete.Arme.EPEE);
                }
            }
            case ProjectileLaunchEvent l -> {
                if (!(l.getEntity() instanceof Arrow a)) {
                    l.setCancelled(true);
                    return;
                }
                if (e == null || phase != Phase.JEU || e.arc(p.getUniqueId()) == null) {
                    l.setCancelled(true);
                    return;
                }
                a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                a.setDamage(0.5);
                int t = Math.max(1, reglages.rechargeFlecheSec());
                flecheRetour.put(p.getUniqueId(), System.currentTimeMillis() + t * 1000L);
                p.setCooldown(Material.BOW, t * 20);
                Bukkit.getScheduler().runTaskLater(partie.cadre().plugin(), () -> {
                    if (a.isValid()) {
                        a.remove();
                    }
                }, 100L);
            }
            case ProjectileHitEvent h -> {
                if (h.getHitBlock() != null) {
                    h.getEntity().remove();
                }
            }
            case PlayerInteractEvent i -> {
                if (i.getAction() == Action.PHYSICAL) {
                    i.setCancelled(true); // la terre labourée ne s'abîme pas
                    return;
                }
                Block b = i.getClickedBlock();
                if (b != null && i.getAction() == Action.RIGHT_CLICK_BLOCK && !ouvrable(b.getType())) {
                    i.setUseInteractedBlock(Event.Result.DENY); // les portes s'ouvrent, rien d'autre
                }
                if (i.getHand() == EquipmentSlot.HAND && estObjet(i.getItem(), "epee")
                        && (i.getAction() == Action.RIGHT_CLICK_AIR || i.getAction() == Action.RIGHT_CLICK_BLOCK)) {
                    i.setCancelled(true);
                    if (e != null && phase == Phase.JEU && reglages.lancerEpee() && e.meurtrier(p.getUniqueId())
                            && !epeeRetour.containsKey(p.getUniqueId())) {
                        lancer(p);
                    }
                }
                if (estObjet(i.getItem(), "boussole")) {
                    i.setCancelled(true);
                }
            }
            case PlayerInteractEntityEvent i -> i.setCancelled(true);
            case InventoryClickEvent c -> c.setCancelled(true); // la tenue et les objets restent en place
            default -> {
            }
        }
    }

    /** Un coup d'épée direct (pas les dégâts de balayage qui touchent les voisins de la cible). */
    static boolean coupDirect(org.bukkit.event.entity.EntityDamageEvent.DamageCause cause) {
        return cause == org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK;
    }

    /** Ce qu'on a le droit d'ouvrir : les portes et les portillons. */
    static boolean ouvrable(Material m) {
        String n = m.name();
        return n.endsWith("_DOOR") || n.endsWith("_FENCE_GATE");
    }

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        Enquete e = enquete;
        if (e == null) {
            return false;
        }
        // une chute dans le vide (ou /kill) : il meurt sans tueur ; son corps reste là où il se tenait en dernier
        Location l = derniereLoc.getOrDefault(p.getUniqueId(), p.getLocation());
        boolean vivant = e.vivant(p.getUniqueId());
        UUID tombe = e.mortSansTueur(p.getUniqueId());
        if (vivant && partie.dansLArene(p) && l.getWorld() != null && l.getWorld().equals(partie.world())) {
            deposerCorps(p, l);
        }
        if (tombe != null) {
            poserArcAuSol(sol(l));
        }
        partie.eliminer(p, null, null);
        if (partie.dansLArene(p)) {
            poserSalle(p);
            partie.cadre().msg().title(p, "<red>Tu es mort", "<gray>Tu regardes la fin de la partie", 5, 50, 10);
        }
        return true;
    }

    @Override
    public void elimine(Participant part, @Nullable Player killer) {
        if (part.statut() != Participant.Statut.PARTI) {
            return; // une mort du jeu : déjà prise en compte
        }
        Enquete e = enquete;
        if (e != null && phase != Phase.FINIE) {
            boolean vivant = e.vivant(part.id());
            UUID tombe = e.partir(part.id());
            Location l = derniereLoc.get(part.id());
            if (tombe != null && l != null) {
                poserArcAuSol(sol(l));
            }
            if (vivant && e.meurtrier(part.id()) && e.meurtriersVivants() == 0) {
                partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : le meurtrier "
                        + part.nom() + " a quitté la partie.");
            }
        }
        oublier(part.id());
    }

    /** Retire ce que la partie montre à ce joueur (barre, heure, salon, équipe), sans toucher à son état. */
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
            retirerEquipe(id);
        }
        barreVue.remove(id);
        equipeVue.remove(id);
    }

    // ════════════════════════════════════════════════════════════
    //  Ce que voit et entend chacun
    // ════════════════════════════════════════════════════════════

    /** Un joueur de cette partie, en vie, dans l'arène, en jeu (pas spectateur). */
    boolean vivantEnJeu(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.enVie() && partie.dansLArene(p) && p.getGameMode() != GameMode.SPECTATOR
                && enquete != null && enquete.vivant(p.getUniqueId());
    }

    private void poserSalle(Player p) {
        LeqgPlugin l = leqg();
        if (l == null) {
            return;
        }
        l.sallesJeu().poser(p.getUniqueId(), vivantEnJeu(p) ? null : new SallesJeu.Salle(partie.world().getName(),
                prefixeSalle + "morts", "<dark_gray>☠ [Morts]</dark_gray>"));
    }

    private void afficher(Enquete e, long now) {
        // la barre de boss : le temps qui reste
        String nom;
        float progres;
        BossBar.Color couleur;
        if (phase == Phase.DEBUT) {
            long reste = Math.max(0, armes - now);
            nom = e.solo() ? "<aqua>L'arc arrive dans <white>" + secondes(reste) : "<yellow>Les armes arrivent dans <white>"
                    + secondes(reste);
            progres = reglages.armesApresSec() <= 0 ? 1f : Math.clamp(reste / (reglages.armesApresSec() * 1000f), 0f, 1f);
            couleur = BossBar.Color.YELLOW;
        } else {
            long reste = Math.max(0, finMinuterie - now);
            long total = Math.max(1, finMinuterie - armes);
            progres = Math.clamp(reste / (float) total, 0f, 1f);
            boolean derniere = !e.solo() && reglages.boussoleSec() > 0 && reste <= reglages.boussoleSec() * 1000L;
            couleur = derniere ? BossBar.Color.RED : BossBar.Color.BLUE;
            nom = derniere ? "<red>Le meurtrier a une boussole · <white>" + minutes(reste / 1000)
                    : "<#8ec5fc>Temps restant · <white>" + minutes(reste / 1000);
        }
        barre.name(Msg.mm(nom));
        barre.progress(progres);
        barre.color(couleur);
        LeqgPlugin l = leqg();
        for (Player p : partie.joueursDansLArene()) {
            UUID id = p.getUniqueId();
            if (barreVue.add(id)) {
                p.showBossBar(barre);
            }
            if (!partie.cadre().tempsDuMonde() && heureVue.add(id)) {
                p.setPlayerTime(carte.heure(), false);
            }
            if (l != null) {
                poserSalle(p);
            }
            cacherLesPseudos(p);
            if (vivantEnJeu(p)) {
                partie.cadre().msg().actionBar(p, barreAction(p, e, now));
            }
        }
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !partie.dansLArene(pl)) {
                if (pl != null) {
                    pl.hideBossBar(barre);
                }
                barreVue.remove(id);
            }
        }
    }

    private String barreAction(Player p, Enquete e, long now) {
        UUID id = p.getUniqueId();
        Long ep = epeeRetour.get(id);
        Long fl = flecheRetour.get(id);
        if (e.meurtrier(id) && phase == Phase.JEU) {
            return ep != null ? "<gray>Ton épée revient dans <white>" + secondes(ep - now) : "<red>Épée prête";
        }
        if (e.arc(id) != null && phase == Phase.JEU) {
            return fl != null ? "<gray>Flèche dans <white>" + secondes(fl - now) : "<aqua>Flèche prête";
        }
        if (!e.meurtrier(id)) {
            return "<gold>Or : <white>" + e.or(id) + "</white>/" + e.orPourArc();
        }
        return "";
    }

    /** Les pseudos des joueurs ne s'affichent pas au-dessus des têtes, pour les vivants (les morts les voient). */
    private void cacherLesPseudos(Player viewer) {
        UUID id = viewer.getUniqueId();
        Scoreboard sb = partie.cadre().tableau().scoreboard(id);
        if (sb == null) {
            return;
        }
        boolean cacher = phase != Phase.FINIE && vivantEnJeu(viewer);
        Team t = sb.getTeam(EQUIPE_CACHEE);
        if (!cacher) {
            if (t != null) {
                t.unregister();
            }
            equipeVue.remove(id);
            return;
        }
        if (t == null) {
            t = sb.registerNewTeam(EQUIPE_CACHEE);
            t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            // on passe à travers les autres (personne ne bouche un couloir étroit)
            t.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            t.setCanSeeFriendlyInvisibles(false);
        }
        for (Participant part : partie.participants()) {
            if (!t.hasEntry(part.nom())) {
                t.addEntry(part.nom());
            }
        }
        for (Entity c : corps) {
            String k = c.getUniqueId().toString();
            if (!t.hasEntry(k)) {
                t.addEntry(k);
            }
        }
        equipeVue.add(id);
    }

    private void retirerEquipe(UUID id) {
        Scoreboard sb = partie.cadre().tableau().scoreboard(id);
        Team t = sb == null ? null : sb.getTeam(EQUIPE_CACHEE);
        if (t != null) {
            t.unregister();
        }
    }

    @Override
    public @Nullable String ligneVivants(int vivants) {
        return null; // les innocents en vie sont dans les lignes du jeu
    }

    @Override
    public @Nullable String ligneTemps(long now) {
        Enquete e = enquete;
        if (e == null || phase == Phase.FINIE) {
            return "<gold>Partie terminée";
        }
        if (phase == Phase.DEBUT) {
            return "<#8ec5fc>" + (e.solo() ? "L'arc" : "Les armes") + " dans :</#8ec5fc> <white>" + secondes(armes - now);
        }
        // le temps est déjà dans la barre du haut : ici, l'or qui attend sur la carte
        orAuSol.values().removeIf(it -> !it.isValid());
        return "<#8ec5fc>Lingots sur la carte :</#8ec5fc> <gold>" + orAuSol.size();
    }

    @Override
    public List<String> lignes(Player viewer) {
        Enquete e = enquete;
        List<String> out = new ArrayList<>();
        if (e == null) {
            return out;
        }
        UUID id = viewer.getUniqueId();
        Role r = e.role(id);
        out.add("");
        if (r != null) {
            String role = e.solo() ? "<aqua>Entraînement" : "<" + r.couleur() + ">" + r.nom();
            out.add("<gray>Ton rôle : " + role + (e.vivant(id) ? "" : " <dark_gray>(mort)"));
        }
        if (!e.solo()) {
            out.add("<gray>Innocents en vie : <white>" + e.innocentsVivants());
        }
        if (r != null && e.vivant(id) && !e.meurtrier(id)) {
            out.add(e.arc(id) != null ? "<gray>Ton arme : <aqua>un arc"
                    : "<gray>Or : <gold>" + e.or(id) + "</gold><gray>/" + e.orPourArc());
        }
        if (!e.solo() && phase != Phase.DEBUT) {
            String arc = e.porteurArcDetective() != null ? "<white>en main" : e.arcAuSol() ? "<yellow>au sol !"
                    : "<dark_gray>perdu";
            out.add("<gray>Arc du détective : " + arc);
        }
        out.add("");
        out.add("<gray>Carte : <aqua>" + carte.carte().nom());
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Le chat des morts
    // ════════════════════════════════════════════════════════════

    /** Un message écrit par un mort (ou un visiteur) : aux autres morts seulement, et à l'écoute admin. */
    public void ecrire(Player p, String texte) {
        LeqgPlugin l = leqg();
        if (l == null || phase == Phase.FINIE && partie.nettoyee()) {
            return;
        }
        SallesJeu.Salle s = l.sallesJeu().salle(p.getUniqueId(), p.getWorld().getName());
        if (s == null || !partie.dansLArene(p)) {
            return;
        }
        String t = texte.strip();
        if (t.isEmpty()) {
            return;
        }
        if (l.chat() != null && l.isModuleActive("chat")) {
            t = l.chat().filtrer(p, t, "Meurtre au QG");
            if (t == null) {
                return;
            }
        }
        Component ligne = Msg.mm(s.etiquette() + " <white><n></white><dark_gray> : </dark_gray><gray><m>",
                Msg.p("n", p.getName()), Msg.p("m", t));
        String monde = partie.world().getName();
        for (Player x : partie.joueursDansLArene()) {
            SallesJeu.Salle sx = l.sallesJeu().salle(x.getUniqueId(), monde);
            if (x.equals(p) || (sx != null && VoiceRouter.entend(sx.nom(), s.nom()))) {
                x.sendMessage(ligne);
            }
        }
        for (UUID admin : l.spy().spies()) {
            Player a = Bukkit.getPlayer(admin);
            if (a != null && !partie.dansLArene(a) && l.spy().shouldHear(admin, p.getUniqueId())) {
                a.sendMessage(Msg.mm("<dark_aqua>👂 [Écoute]</dark_aqua> <gray>(Meurtre au QG)</gray> ").append(ligne));
            }
        }
        journalSecret.add("[Meurtre au QG " + partie.id() + "] [Morts] " + p.getName() + " : " + t);
    }

    private void viderJournal() {
        for (String s : journalSecret) {
            partie.cadre().plugin().getLogger().info(s);
        }
        journalSecret.clear();
    }

    // ════════════════════════════════════════════════════════════
    //  La fin
    // ════════════════════════════════════════════════════════════

    @Override
    public Classement.@Nullable Resultat fin() {
        Enquete e = enquete;
        if (e == null || partie.presents() == 0) {
            return null; // désertée : le cadre s'en occupe, rien n'est compté
        }
        if (resultat != null) {
            return resultat;
        }
        boolean temps = finMinuterie > 0 && System.currentTimeMillis() >= finMinuterie;
        e.juger(temps);
        if (!e.finie()) {
            return null;
        }
        return conclure(e);
    }

    @Override
    public Classement.Resultat finAuTemps() {
        Enquete e = enquete;
        if (e == null) {
            return Classement.Resultat.aucun();
        }
        if (resultat != null) {
            return resultat;
        }
        e.juger(true);
        return conclure(e);
    }

    private Classement.Resultat conclure(Enquete e) {
        phase = Phase.FINIE;
        compte = true;
        resultat = e.solo() ? Classement.Resultat.sansGagnant("Entraînement terminé")
                : Classement.Resultat.equipe(e.gagnants(), false, e.phraseVictoire());
        // plus d'armes, plus d'or ; les pseudos réapparaissent ; le dénouement
        for (Couteau c : couteaux) {
            c.vue.remove();
        }
        couteaux.clear();
        for (Player p : partie.joueursDansLArene()) {
            Participant part = partie.participant(p.getUniqueId());
            if (part != null && part.statut() != Participant.Statut.PARTI && p.getGameMode() != GameMode.SPECTATOR) {
                for (int s : new int[]{CASE_ARME, CASE_FLECHE, CASE_BOUSSOLE}) {
                    p.getInventory().setItem(s, null);
                }
            }
            cacherLesPseudos(p);
        }
        // la partie est jouée : les morts retrouvent la parole (chat et vocal) pour en parler avec tout le monde
        retirerSalles();
        for (String ligne : denouement(e)) {
            for (Player p : partie.joueursDansLArene()) {
                partie.cadre().msg().raw(p, ligne);
            }
            partie.cadre().plugin().getLogger().info("[Meurtre au QG " + partie.id() + "] " + Msg.plain(Msg.mm(ligne)));
        }
        return resultat;
    }

    @Override
    public String @Nullable [] titreDeFin(Classement.Resultat r) {
        Enquete e = enquete;
        if (e == null || e.solo() || e.raison() == Enquete.Raison.AUCUNE) {
            return null;
        }
        return new String[]{"<gold>" + Msg.mini().escapeTags(e.phraseVictoire()), e.sousTitreFin()};
    }

    /** Le dénouement : qui était qui, qui a tué qui, la durée. */
    List<String> denouement(Enquete e) {
        List<String> out = new ArrayList<>();
        out.add("<dark_gray>━━━━━━━━ <red>Meurtre au QG</red> <dark_gray>━━━━━━━━");
        if (e.solo()) {
            out.add("<gray>Entraînement : tu as ramassé <gold>" + TextUtil.count(e.orTotal(e.roles().keySet().iterator()
                    .next()), "lingot", "lingots") + "</gold>.");
            return out;
        }
        out.add("<white>" + e.phraseVictoire() + "</white> <gray>" + Msg.mini().escapeTags(e.explication()));
        List<String> ms = e.meurtriers().stream().map(e::nom).toList();
        out.add("<gray>" + (ms.size() > 1 ? "Les meurtriers étaient" : "Le meurtrier était") + " <red>"
                + Msg.mini().escapeTags(Classement.liste(ms)) + "</red>.");
        List<String> ds = e.roles().entrySet().stream().filter(x -> x.getValue() == Role.DETECTIVE)
                .map(x -> e.nom(x.getKey())).toList();
        if (!ds.isEmpty()) {
            out.add("<gray>Le détective était <aqua>" + Msg.mini().escapeTags(Classement.liste(ds)) + "</aqua>.");
        }
        if (!e.journal().isEmpty()) {
            out.add("<gray>Ce qui s'est passé :");
            for (Enquete.Meurtre m : e.journal()) {
                out.add("<dark_gray>·</dark_gray> <gray>" + minutes(Math.max(0, m.quand() / 1000
                        - reglages.armesApresSec())) + "</gray> <white>" + Msg.mini().escapeTags(e.nom(m.tueur()))
                        + "</white> <gray>a tué</gray> <white>" + Msg.mini().escapeTags(e.nom(m.victime()))
                        + "</white> <gray>" + m.arme().texte() + (m.bavure() ? " <red>(par erreur)" : "") + ".");
            }
        }
        List<String> partis = e.roles().keySet().stream().filter(e::parti).map(e::nom).toList();
        if (!partis.isEmpty()) {
            out.add("<gray>" + Msg.mini().escapeTags(Classement.liste(partis)) + (partis.size() > 1
                    ? " ont quitté la partie." : " a quitté la partie."));
        }
        long duree = Math.max(0, (System.currentTimeMillis() - Math.max(armes, debut)) / 1000);
        out.add("<gray>Durée : <white>" + minutes(duree));
        return out;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Enquete e = enquete;
        Role r = e == null ? null : e.role(viewer.getUniqueId());
        if (e == null || r == null || e.solo()) {
            return null;
        }
        UUID id = viewer.getUniqueId();
        String or = TextUtil.count(e.orTotal(id), "lingot ramassé", "lingots ramassés");
        if (r == Role.MEURTRIER) {
            return "<gray>Tu étais <red>le meurtrier</red> : " + TextUtil.count(e.meurtres(id), "victime", "victimes")
                    + ", " + or + ".";
        }
        boolean heros = e.heros().contains(id);
        return "<gray>Tu étais " + (r == Role.DETECTIVE ? "<aqua>le détective</aqua>" : "<green>innocent</green>")
                + (heros ? " et tu es <gold>le héros</gold>" : "") + " · " + or + ".";
    }

    @Override
    public void finir() {
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
        for (Couteau c : couteaux) {
            c.vue.remove();
        }
        couteaux.clear();
        retirerArcAuSol();
        for (Map.Entry<Integer, Item> en : orAuSol.entrySet()) {
            en.getValue().remove();
            try {
                lumiereOr(en.getKey(), false);
            } catch (RuntimeException e) {
                // le monde de l'arène s'en va de toute façon
            }
        }
        orAuSol.clear();
        for (Participant part : partie.participants()) {
            retirerEquipe(part.id());
        }
        retirerSalles();
        viderJournal();
        compterStats();
    }

    /** Les statistiques (seulement une vraie partie jouée jusqu'au bout, comptées à la fin : rien ne trahit un rôle). */
    private void compterStats() {
        Enquete e = enquete;
        if (statsComptees || !compte || e == null || e.solo()) {
            return;
        }
        statsComptees = true;
        try {
            for (Map.Entry<UUID, Role> x : e.roles().entrySet()) {
                UUID id = x.getKey();
                String base = "mj." + Meurtre.ID + ".";
                fr.leqg.core.stats.Compteurs.ajouter(id, base + "role." + x.getValue().cle(), 1);
                if (e.gagne(id)) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, base + "victoires." + x.getValue().cle(), 1);
                }
                if (x.getValue() == Role.MEURTRIER) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, base + "meurtres", e.meurtres(id));
                }
                long h = e.heros().stream().filter(id::equals).count();
                if (h > 0) {
                    fr.leqg.core.stats.Compteurs.ajouter(id, base + "heros", h);
                }
                fr.leqg.core.stats.Compteurs.ajouter(id, base + "or", e.orTotal(id));
            }
        } catch (Throwable t) {
            partie.cadre().plugin().getLogger().log(Level.FINE, "Meurtre au QG : stats", t);
        }
    }

    @Override
    public void nettoyer() {
        retirerSalles();
        viderJournal();
        for (UUID id : new ArrayList<>(barreVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.hideBossBar(barre);
            }
        }
        barreVue.clear();
        for (UUID id : new ArrayList<>(heureVue)) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null && partie.dansLArene(pl)) {
                pl.resetPlayerTime();
            }
        }
        heureVue.clear();
        for (Participant part : partie.participants()) {
            retirerEquipe(part.id());
        }
        equipeVue.clear();
    }

    private void retirerSalles() {
        LeqgPlugin l = leqg();
        if (l != null) {
            l.sallesJeu().retirerSi(s -> s.nom().startsWith(prefixeSalle));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les objets
    // ════════════════════════════════════════════════════════════

    private void habiller(Player p) {
        Color gris = Color.fromRGB(0x3B, 0x40, 0x4C);
        p.getInventory().setChestplate(tenue(Material.LEATHER_CHESTPLATE, gris));
        p.getInventory().setLeggings(tenue(Material.LEATHER_LEGGINGS, gris));
        p.getInventory().setBoots(tenue(Material.LEATHER_BOOTS, Color.fromRGB(0x22, 0x22, 0x22)));
    }

    private static ItemStack tenue(Material m, Color c) {
        ItemStack it = objet(m, "tenue", "<gray>Tenue du QG", List.of());
        it.editMeta(LeatherArmorMeta.class, lm -> {
            lm.setColor(c);
            lm.setUnbreakable(true);
            lm.addItemFlags(ItemFlag.HIDE_DYE, ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        });
        return it;
    }

    static ItemStack epee() {
        ItemStack it = objet(Material.IRON_SWORD, "epee", "<red>Épée du meurtrier", List.of(
                "<gray>Clic gauche : un coup tue.", "<gray>Clic droit : tu la lances.", "<gray>Elle revient toute seule."));
        it.editMeta(m -> {
            m.setUnbreakable(true);
            m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        });
        return it;
    }

    static ItemStack arc(boolean detective) {
        ItemStack it = objet(Material.BOW, "arc", detective ? "<aqua>Arc du détective" : "<gold>Arc", List.of(
                "<gray>Une flèche tue d'un coup.", "<gray>La flèche revient toute seule.",
                "<red>Si tu tues un innocent, tu meurs aussi."));
        it.editMeta(m -> {
            m.setUnbreakable(true);
            m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        });
        return it;
    }

    static ItemStack fleche() {
        return objet(Material.ARROW, "fleche", "<white>Flèche", List.of("<gray>Elle revient après chaque tir."));
    }

    static ItemStack objet(Material m, String quoi, String nom, List<String> lignes) {
        ItemStack it = ItemStack.of(m);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
        if (!lignes.isEmpty()) {
            it.setData(DataComponentTypes.LORE, ItemLore.lore(lignes.stream().map(s -> Msg.mm("<!i>" + s)).toList()));
        }
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, quoi));
        Keys.markCustom(it);
        return it;
    }

    static boolean estObjet(@Nullable ItemStack it, String quoi) {
        if (it == null || !it.hasItemMeta()) {
            return false;
        }
        return quoi.equals(it.getItemMeta().getPersistentDataContainer().get(Keys.of(OBJET), PersistentDataType.STRING));
    }

    static String minutes(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    static String secondes(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return s + " s";
    }
}
