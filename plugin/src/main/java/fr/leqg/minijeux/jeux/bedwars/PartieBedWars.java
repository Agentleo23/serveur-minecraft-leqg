package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Une partie de BedWars (thread principal). Le cadre s'occupe de l'arène, du compte à rebours, des spectateurs et de la
 * fin ; ici : les équipes, la boutique, les générateurs, les lits, les morts et les réapparitions, les améliorations,
 * le tableau. Règle d'or : on ne touche un joueur (inventaire, téléportation, effets, mode de jeu) que si la partie
 * le voit dans son arène ({@link Partie#dansLArene}).
 */
final class PartieBedWars extends Jeu {

    /** Qui a frappé un joueur dans ces dernières millisecondes est compté s'il tombe dans le vide. */
    static final long DERNIER_COUP_MS = 10_000;
    /** Les explosions font moins mal (TNT, boules de feu) : on s'en sert surtout pour casser et repousser. */
    static final double DEGATS_EXPLOSION = 0.45;
    static final String PNJ = "bedwars_pnj";

    private final ReglagesBedWars reglages;
    private final CarteQG carte;
    private final Terrain terrain;
    private final Vies vies;
    private final List<Equipe> equipes;
    /** Une seule équipe a des joueurs : un entraînement, qui ne se gagne pas. */
    private boolean solo;
    private final Map<Equipe, CarteQG.Base> bases = new EnumMap<>(Equipe.class);
    private final Map<Equipe, Ameliorations> ameliorations = new EnumMap<>(Equipe.class);
    private final Map<UUID, Boutique.Possessions> possessions = new HashMap<>();
    private final Map<UUID, long[]> dernierCoup = new HashMap<>();
    private final Map<UUID, UUID> dernierCoupDe = new HashMap<>();
    private final Map<Equipe, Generateurs.Minuterie> fer = new EnumMap<>(Equipe.class);
    private final Map<Equipe, Generateurs.Minuterie> or = new EnumMap<>(Equipe.class);
    private final Map<Equipe, Generateurs.Minuterie> emeraudesForge = new EnumMap<>(Equipe.class);
    private final Map<CarteQG.Gen, Generateurs.Minuterie> iles = new LinkedHashMap<>();
    private final Map<CarteQG.Gen, TextDisplay> etiquettes = new HashMap<>();
    private final Map<CarteQG.Gen, ItemDisplay> toupies = new HashMap<>();
    /**
     * Hauteur, au-dessus des pieds du marchand, du dessus de l'auvent de son étal : son enseigne s'y tient (une émeraude
     * sur la boutique, un livre enchanté sur les améliorations : on les distingue de loin, quelle que soit la couleur de
     * l'équipe), et son étiquette au-dessus.
     */
    private static final double AUVENT = 3.45;
    private final List<Generateurs.Etape> calendrier;
    private final Map<UUID, BukkitTask> oeufs = new HashMap<>();
    private final Map<UUID, Long> dernierFeu = new HashMap<>();
    private int etapeFaite;
    private long debut = -1;
    private long dernierAffichage;
    private float angle;

    PartieBedWars(Partie partie, ReglagesBedWars reglages, CarteQG carte) {
        super(partie);
        this.reglages = reglages;
        this.carte = carte;
        this.terrain = carte.terrain();
        this.equipes = new ArrayList<>();
        for (CarteQG.Base b : carte.bases()) {
            equipes.add(b.equipe());
            bases.put(b.equipe(), b);
            ameliorations.put(b.equipe(), new Ameliorations());
        }
        this.vies = new Vies(equipes);
        this.solo = true;
        this.calendrier = Generateurs.calendrier(reglages.litsDetruitsMin());
    }

    /** Chaque participant dans son équipe (une fois : les participants n'existent qu'après la création du jeu). */
    private void inscrire() {
        for (Participant p : partie.participants()) {
            if (vies.etat(p.id()) == null) {
                vies.inscrire(p.id(), Repartition.equipe(p.numero(), equipes.size()));
                possessions.put(p.id(), Boutique.Possessions.rien());
            }
        }
        // une seule équipe avec des joueurs (seul, ou bases imposées par l'admin) : entraînement
        solo = equipes.stream().filter(e -> !vies.membres(e).isEmpty()).count() <= 1;
    }

    // ════════════════════════════════════════════════════════════
    //  Préparation : blocs à contenu, personnages, étiquettes
    // ════════════════════════════════════════════════════════════

    @Override
    public void preparer() {
        inscrire();
        World w = partie.world();
        if (partie.cadre().tempsDuMonde()) {
            w.setTime(reglages.ambiance().heure());
        }
        if (fr.leqg.core.espace.Espaces.isMiniJeux(w)) {
            // la barre de repérage (la position des autres joueurs) dirait où se cachent les adversaires
            w.setGameRule(org.bukkit.GameRules.LOCATOR_BAR, false);
            // toute la carte se voit de chaque base (huit chunks), et reste chargée : les générateurs tournent partout
            w.setViewDistance(8);
            fr.leqg.minijeux.monde.Toile t = carte.toile();
            for (int cx = t.minX() >> 4; cx <= t.maxX() >> 4; cx++) {
                for (int cz = t.minZ() >> 4; cz <= t.maxZ() >> 4; cz++) {
                    w.addPluginChunkTicket(cx, cz, partie.cadre().plugin());
                }
            }
        }
        // les blocs à contenu (lits, bannières, coffres, feux de camp) reposés par le monde : leur contenu est créé
        carte.toile().parcourir((x, y, z, etat) -> {
            String id = fr.leqg.minijeux.monde.Toile.id(etat);
            if (id.endsWith("_bed") || id.endsWith("banner") || id.equals("chest") || id.endsWith("campfire")
                    || id.equals("chiseled_bookshelf") || id.equals("barrel") || id.equals("enchanting_table")
                    || id.equals("beacon") || id.equals("jukebox") || id.equals("brewing_stand")) {
                try {
                    BlockData d = Bukkit.createBlockData("minecraft:" + etat);
                    w.getBlockAt(x, y, z).setBlockData(d, false);
                } catch (IllegalArgumentException e) {
                    partie.cadre().plugin().getLogger().warning("[bedwars] bloc illisible : " + etat);
                }
            }
        });
        for (CarteQG.Base b : carte.bases()) {
            pnj(w, b.marchand(), b.equipe(), true);
            pnj(w, b.intendant(), b.equipe(), false);
            for (boolean boutique : new boolean[]{true, false}) {
                ItemStack objet = ItemStack.of(boutique ? Material.EMERALD : Material.ENCHANTED_BOOK);
                if (!boutique) {
                    objet.editMeta(m -> m.setEnchantmentGlintOverride(true));
                }
                Location dessus = loc(w, boutique ? b.marchand() : b.intendant()).add(0, AUVENT, 0);
                w.spawn(dessus, ItemDisplay.class, d -> {
                    d.setItemStack(objet);
                    d.setPersistent(false);
                    d.setBillboard(Display.Billboard.VERTICAL);
                    d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                            new Vector3f(0.7f, 0.7f, 0.7f), new AxisAngle4f()));
                });
            }
            Location f = loc(w, b.forge()).add(0, 1.6, 0);
            etiquette(w, f, "<" + b.equipe().balise() + ">Forge</" + b.equipe().balise() + ">\n<gray>fer et or", 0.7f);
        }
        for (CarteQG.Gen g : carte.generateurs()) {
            Location l = loc(w, g.point());
            etiquettes.put(g, etiquette(w, l.clone().add(0, 2.4, 0), titreGen(g, 1, -1), 1f));
            ItemStack bloc = ItemStack.of(g.ressource() == Ressource.DIAMANT ? Material.DIAMOND_BLOCK : Material.EMERALD_BLOCK);
            toupies.put(g, w.spawn(l.clone().add(0, 1.6, 0), ItemDisplay.class, d -> {
                d.setItemStack(bloc);
                d.setPersistent(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.55f, 0.55f, 0.55f),
                        new AxisAngle4f()));
            }));
        }
    }

    private static Location loc(World w, CarteQG.Point p) {
        return new Location(w, p.x(), p.y(), p.z(), p.yaw(), p.pitch());
    }

    /** Le marchand (boutique) ou l'intendant (améliorations) d'une base : un villageois immobile et invulnérable. */
    private void pnj(World w, CarteQG.Point p, Equipe e, boolean marchand) {
        Location at = loc(w, p);
        w.spawn(at, Villager.class, v -> {
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setPersistent(false);
            v.setRemoveWhenFarAway(false);
            v.setProfession(marchand ? Villager.Profession.ARMORER : Villager.Profession.LIBRARIAN);
            v.setVillagerType(Villager.Type.PLAINS);
            v.setVillagerLevel(5);
            v.getPersistentDataContainer().set(Keys.of(PNJ), PersistentDataType.STRING,
                    (marchand ? "marchand:" : "intendant:") + e.name());
        });
        etiquette(w, at.clone().add(0, AUVENT + 0.75, 0), marchand
                ? "<gold><bold>Boutique</bold></gold>\n<gray>clic droit"
                : "<aqua><bold>Améliorations</bold></aqua>\n<gray>clic droit", 1f);
    }

    private TextDisplay etiquette(World w, Location at, String texte, float taille) {
        return w.spawn(at, TextDisplay.class, t -> {
            t.text(Msg.mm(texte));
            t.setBillboard(Display.Billboard.CENTER);
            t.setPersistent(false);
            t.setShadowed(true);
            t.setBackgroundColor(Color.fromARGB(80, 0, 0, 0));
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setViewRange(0.6f);
            if (taille != 1f) {
                t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(taille, taille, taille),
                        new AxisAngle4f()));
            }
        });
    }

    private static String titreGen(CarteQG.Gen g, int niveau, long secondes) {
        String nom = g.ressource() == Ressource.DIAMANT ? "<aqua><bold>Diamants" : "<green><bold>Émeraudes";
        return nom + " " + roman(Math.max(1, Math.min(3, niveau))) + "</bold>\n"
                + (secondes < 0 ? "<gray>…" : "<yellow>dans " + secondes + " s");
    }

    // ════════════════════════════════════════════════════════════
    //  Le départ
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        inscrire();
        long now = System.currentTimeMillis();
        debut = now;
        for (Equipe e : equipes) {
            fer.put(e, new Generateurs.Minuterie(now, Generateurs.base(Ressource.FER, 0)));
            or.put(e, new Generateurs.Minuterie(now, Generateurs.base(Ressource.OR, 0)));
        }
        for (CarteQG.Gen g : carte.generateurs()) {
            iles.put(g, new Generateurs.Minuterie(now, Generateurs.ile(g.ressource(), 1)));
        }
        for (Participant part : partie.participants()) {
            if (part.statut() == Participant.Statut.PARTI) {
                vies.partir(part.id());
                continue;
            }
            Player p = Bukkit.getPlayer(part.id());
            if (p != null && partie.dansLArene(p)) {
                equiper(p);
                if (!partie.cadre().tempsDuMonde()) {
                    p.setPlayerTime(reglages.ambiance().heure(), false);
                }
            }
        }
        // une équipe sans joueur (bases imposées par l'admin) n'a pas de lit à défendre (il reste pour le décor)
        for (Equipe e : equipes) {
            if (vies.membres(e).isEmpty()) {
                vies.detruireLit(e, null);
            }
        }
        annoncer("<gold>BedWars</gold> <gray>: carte <aqua>" + carte.type().nom() + "</aqua> ("
                + TextUtil.count(equipes.size(), "base", "bases") + ").");
        if (solo) {
            annoncer("<gold>BedWars</gold> <gray>: entraînement. Fer et or à ta forge, diamants sur l'île d'à côté,"
                    + " émeraudes " + carte.emeraudes() + " ; achète à la <gold>boutique</gold> (clic droit sur le"
                    + " marchand). La partie dure " + reglages.dureeMaxMin() + " minutes au plus : <white>/qg quitter</white>"
                    + " pour arrêter.");
        } else {
            annoncer("<gold>BedWars</gold> <gray>: protège ton lit, casse celui des autres ! Ton lit est à découvert au"
                    + " milieu de ta base : entoure-le de blocs. Tant que ton lit tient, tu réapparais ; sans lit, la"
                    + " prochaine mort est la dernière. Fer et or à ta forge, diamants sur les îles, émeraudes "
                    + carte.emeraudes() + " ; <gold>boutique</gold> et <aqua>améliorations</aqua> sur ta base (clic"
                    + " droit).");
            for (Equipe e : equipes) {
                List<String> noms = new ArrayList<>();
                for (UUID id : vies.membres(e)) {
                    Participant part = partie.participant(id);
                    if (part != null) {
                        noms.add(Msg.mini().escapeTags(part.nom()));
                    }
                }
                if (!noms.isEmpty()) {
                    annoncer("<gray>Équipe " + e.nomEnCouleur() + " : <white>" + Classement.liste(noms) + "</white>.");
                }
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            Equipe e = vies.equipe(p.getUniqueId());
            if (e != null) {
                partie.cadre().msg().title(p, "<" + e.balise() + ">Équipe " + e.nom(), "<gray>Protège ton lit !", 0, 50, 10);
            }
        }
    }

    /** Le joueur est en jeu dans l'arène (pas en attente de réapparition, pas éliminé). */
    private boolean enJeu(Player p) {
        Participant part = partie.participant(p.getUniqueId());
        return part != null && part.enVie() && vies.etat(p.getUniqueId()) == Vies.Etat.EN_JEU && partie.dansLArene(p);
    }

    /** Équipe le joueur (départ ou réapparition) : épée, armure, outils, améliorations de son équipe. */
    private void equiper(Player p) {
        Equipe e = vies.equipe(p.getUniqueId());
        if (e == null || !partie.dansLArene(p)) {
            return;
        }
        Boutique.Possessions pos = possessions.getOrDefault(p.getUniqueId(), Boutique.Possessions.rien());
        Ameliorations a = ameliorations.get(e);
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setHelmet(Objets.armure(EquipmentSlot.HEAD, 0, e, a.protection()));
        inv.setChestplate(Objets.armure(EquipmentSlot.CHEST, 0, e, a.protection()));
        inv.setLeggings(Objets.armure(EquipmentSlot.LEGS, pos.armure(), e, a.protection()));
        inv.setBoots(Objets.armure(EquipmentSlot.FEET, pos.armure(), e, a.protection()));
        inv.setItem(0, Objets.epee(pos.epee(), a.tranchant()));
        int slot = 1;
        if (pos.pioche() > 0) {
            inv.setItem(slot++, Objets.pioche(pos.pioche()));
        }
        if (pos.hache() > 0) {
            inv.setItem(slot++, Objets.hache(pos.hache(), a.tranchant()));
        }
        if (pos.cisailles()) {
            inv.setItem(slot, Objets.cisailles());
        }
        inv.setHeldItemSlot(0);
        effetsDEquipe(p, e);
    }

    private void effetsDEquipe(Player p, Equipe e) {
        int hate = ameliorations.get(e).hate();
        if (hate > 0) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, PotionEffect.INFINITE_DURATION, hate - 1, true, false,
                    true));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La boucle (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    @Override
    public void tick(long now) {
        if (debut < 0) {
            return;
        }
        World w = partie.world();
        long joue = now - debut;
        // forges des bases
        for (Equipe e : equipes) {
            CarteQG.Base b = bases.get(e);
            Location f = loc(w, b.forge()).add(0, 0.15, 0);
            int forge = ameliorations.get(e).forge();
            fer.get(e).changer(now, Generateurs.base(Ressource.FER, forge));
            or.get(e).changer(now, Generateurs.base(Ressource.OR, forge));
            lacher(f, Ressource.FER, fer.get(e).tick(now));
            lacher(f, Ressource.OR, or.get(e).tick(now));
            if (Ameliorations.emeraudesALaBase(forge)) {
                Generateurs.Minuterie m = emeraudesForge.computeIfAbsent(e, k ->
                        new Generateurs.Minuterie(now, Generateurs.base(Ressource.EMERAUDE, forge)));
                lacher(f, Ressource.EMERAUDE, m.tick(now));
            }
        }
        // diamants et émeraudes, au rythme du calendrier
        for (Map.Entry<CarteQG.Gen, Generateurs.Minuterie> en : iles.entrySet()) {
            CarteQG.Gen g = en.getKey();
            int niveau = Generateurs.niveau(g.ressource(), joue);
            en.getValue().changer(now, Generateurs.ile(g.ressource(), niveau));
            Location l = loc(w, g.point()).add(0, 0.15, 0);
            lacher(l, g.ressource(), en.getValue().tick(now));
        }
        // réapparitions
        for (UUID id : vies.aReapparaitre(now)) {
            reapparaitre(id);
        }
        calendrier(joue);
        oeufsPerdus();
        if (now - dernierAffichage >= 1000) {
            dernierAffichage = now;
            chaqueSeconde(now);
        }
    }

    /** Fait tomber des ressources au générateur, sans dépasser le plafond de ce qui attend au sol. */
    private void lacher(Location l, Ressource r, int n) {
        if (n <= 0) {
            return;
        }
        int au = 0;
        for (Item it : l.getWorld().getNearbyEntitiesByType(Item.class, l, 1.6)) {
            if (it.getItemStack().getType() == r.objet()) {
                au += it.getItemStack().getAmount();
            }
        }
        int place = Math.min(n, Generateurs.plafond(r) - au);
        for (int i = 0; i < place; i++) {
            l.getWorld().dropItem(l, ItemStack.of(r.objet()), it -> {
                it.setVelocity(new Vector(0, 0, 0));
                it.setPickupDelay(0);
            });
        }
    }

    private void chaqueSeconde(long now) {
        long joue = now - debut;
        for (Map.Entry<CarteQG.Gen, Generateurs.Minuterie> en : iles.entrySet()) {
            TextDisplay t = etiquettes.get(en.getKey());
            if (t != null && t.isValid()) {
                t.text(Msg.mm(titreGen(en.getKey(), Generateurs.niveau(en.getKey().ressource(), joue),
                        en.getValue().secondes(now))));
            }
        }
        angle += (float) Math.toRadians(36);
        for (ItemDisplay d : toupies.values()) {
            if (d.isValid()) {
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(20);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(angle, 0, 1, 0),
                        new Vector3f(0.55f, 0.55f, 0.55f), new AxisAngle4f()));
            }
        }
        // compte à rebours des joueurs morts
        for (Player p : partie.joueursDansLArene()) {
            long s = vies.secondesAvantReapparition(p.getUniqueId(), now);
            if (s > 0) {
                partie.cadre().msg().title(p, "<red>Tu es mort !", "<yellow>Réapparition dans " + s + " s", 0, 25, 0);
            }
        }
        // source de soins
        for (Equipe e : equipes) {
            if (!ameliorations.get(e).soins()) {
                continue;
            }
            CarteQG.Base b = bases.get(e);
            for (UUID id : vies.membres(e)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && enJeu(p) && p.getLocation().distanceSquared(loc(partie.world(), b.centreIle()))
                        <= Math.pow(b.rayonIle() + 3, 2)) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 0, true, false, true));
                }
            }
        }
        couleursDesPseudos();
    }

    /** Les étapes du calendrier : niveaux des générateurs, puis tous les lits détruits. */
    private void calendrier(long joue) {
        while (etapeFaite < calendrier.size() && joue >= calendrier.get(etapeFaite).aMs()) {
            Generateurs.Etape e = calendrier.get(etapeFaite++);
            if (e.nom().equals("Lits détruits")) {
                List<Equipe> detruits = vies.detruireTousLesLits();
                for (Equipe eq : detruits) {
                    casserLeLit(eq);
                }
                annoncer("<red><bold>Tous les lits sont détruits !</bold></red> <gray>Plus personne ne réapparaît : la"
                        + " prochaine mort est la dernière.");
                for (Player p : partie.joueursDansLArene()) {
                    partie.cadre().msg().title(p, "<red>Plus de lits !", "<gray>La prochaine mort est la dernière", 5, 50, 10);
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1f);
                }
            } else {
                boolean diamants = e.nom().startsWith("Diamants");
                annoncer("<gray>Les générateurs " + (diamants ? "de <aqua>diamants" : "d'<green>émeraudes") + "</gray>"
                        + " <gray>passent au niveau <white>" + e.nom().substring(e.nom().indexOf(' ') + 1)
                        + "</white> : ils vont plus vite.");
                for (Player p : partie.joueursDansLArene()) {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Morts, réapparitions, éliminations finales
    // ════════════════════════════════════════════════════════════

    @Override
    public boolean mort(Player p, String cause, @Nullable Player killer) {
        UUID id = p.getUniqueId();
        Vies.Etat etat = vies.etat(id);
        if (etat == null) {
            return false;
        }
        if (etat != Vies.Etat.EN_JEU) {
            return true; // déjà mort (en attente) : rien de plus
        }
        long now = System.currentTimeMillis();
        boolean vide = p.getLocation().getY() < CarteQG.Y_VIDE + 2 || cause.contains("vide");
        Player tueur = killer;
        if (tueur == null || tueur.getUniqueId().equals(id)) {
            tueur = null;
            long[] coup = dernierCoup.get(id);
            UUID par = dernierCoupDe.get(id);
            if (coup != null && par != null && now - coup[0] <= DERNIER_COUP_MS) {
                tueur = Bukkit.getPlayer(par);
            }
        }
        if (tueur != null && (!partie.dansLArene(tueur) || partie.participant(tueur.getUniqueId()) == null)) {
            tueur = null;
        }
        dernierCoup.remove(id);
        dernierCoupDe.remove(id);
        Equipe e = vies.equipe(id);
        Vies.Issue issue = vies.mourir(id, tueur == null ? null : tueur.getUniqueId(), now,
                reglages.reapparitionSec() * 1000L);
        // stats du QG : participants de cette partie seulement (tueur vérifié juste au-dessus)
        fr.leqg.core.stats.Compteurs.ajouter(id, "bedwars.morts", 1);
        if (tueur != null) {
            fr.leqg.core.stats.Compteurs.ajouter(tueur.getUniqueId(), "bedwars.kills", 1);
        }
        // le tueur récupère les ressources de sa victime
        if (tueur != null && enJeu(tueur)) {
            butin(p, tueur);
        }
        String nom = nomEnCouleur(p);
        String phrase;
        if (tueur != null) {
            phrase = nom + (vide ? " <gray>a été poussé dans le vide par " : " <gray>a été tué par ") + nomEnCouleur(tueur);
        } else {
            phrase = nom + (vide ? " <gray>est tombé dans le vide" : " <gray>est mort");
        }
        if (issue instanceof Vies.Finale) {
            annoncer(phrase + "<gray>. <aqua><bold>ÉLIMINATION FINALE !");
            possessions.remove(id);
            partie.eliminer(p, null, tueur); // le cadre en fait un spectateur
            equipeEliminee(e);
            if (tueur != null) {
                tueur.playSound(tueur.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.2f);
            }
            return true;
        }
        annoncer(phrase + "<gray>.");
        possessions.put(id, Boutique.apresLaMort(possessions.getOrDefault(id, Boutique.Possessions.rien())));
        if (partie.dansLArene(p)) {
            Partie.remettreAZero(p, GameMode.SPECTATOR);
            CarteQG.Base b = e == null ? null : bases.get(e);
            p.teleport(b != null ? loc(partie.world(), b.attente()) : partie.pointSpectateurs());
            partie.cadre().msg().title(p, "<red>Tu es mort !", "<yellow>Réapparition dans " + reglages.reapparitionSec()
                    + " s", 0, 25, 0);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8f, 0.8f);
        }
        if (tueur != null) {
            tueur.playSound(tueur.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1f);
        }
        return true;
    }

    /** Les ressources de la victime passent au tueur (« +3 fer, +1 or »). */
    private void butin(Player victime, Player tueur) {
        Map<Ressource, Integer> n = new EnumMap<>(Ressource.class);
        for (ItemStack it : victime.getInventory().getContents()) {
            Ressource r = it == null ? null : Ressource.de(it.getType());
            if (r != null) {
                n.merge(r, it.getAmount(), Integer::sum);
            }
        }
        if (n.isEmpty()) {
            return;
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<Ressource, Integer> en : n.entrySet()) {
            donner(tueur, ItemStack.of(en.getKey().objet(), en.getValue()));
            parts.add("+" + en.getKey().texteEnCouleur(en.getValue()));
        }
        partie.cadre().msg().send(tueur, "<gray>Butin : " + String.join(", ", parts) + "<gray>.");
    }

    private void reapparaitre(UUID id) {
        Player p = Bukkit.getPlayer(id);
        Participant part = partie.participant(id);
        if (p == null || part == null || !part.enVie() || !partie.dansLArene(p)) {
            return;
        }
        Equipe e = vies.equipe(id);
        CarteQG.Base b = e == null ? null : bases.get(e);
        if (b == null) {
            return;
        }
        p.teleport(loc(partie.world(), b.apparition()));
        Partie.remettreAZero(p, GameMode.SURVIVAL);
        equiper(p);
        partie.cadre().msg().title(p, "<green>De retour !", "", 0, 20, 10);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
    }

    /** Une équipe vient peut-être de perdre son dernier joueur : on l'annonce. */
    private void equipeEliminee(@Nullable Equipe e) {
        if (e == null || vies.enVie(e) || solo) {
            return;
        }
        annoncer("<gray>L'équipe " + e.nomEnCouleur() + " <gray>est éliminée !");
        for (Player p : partie.joueursDansLArene()) {
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.35f, 1.4f);
        }
    }

    /**
     * Retire les perles de l'Ender encore en vol de ce joueur (ou de tous, si null) : une perle qui retomberait dans
     * l'arène après son départ le ramènerait du salon dans l'arène (c'est le même espace, la garde ne l'arrête pas).
     */
    private void retirerPerles(@Nullable UUID de) {
        for (org.bukkit.entity.EnderPearl perle : partie.world().getEntitiesByClass(org.bukkit.entity.EnderPearl.class)) {
            if (de == null || (perle.getShooter() instanceof Player s && s.getUniqueId().equals(de))) {
                perle.remove();
            }
        }
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        retirerPerles(p.id());
        if (p.statut() == Participant.Statut.PARTI) {
            Equipe e = vies.equipe(p.id());
            boolean etait = vies.etat(p.id()) != Vies.Etat.ELIMINE;
            vies.partir(p.id());
            Player pl = Bukkit.getPlayer(p.id());
            if (pl != null) {
                retirerEquipes(pl);
            }
            if (etait) {
                equipeEliminee(e);
            }
        }
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (solo || !vies.jouee()) {
            return null;
        }
        Equipe g = vies.gagnante();
        if (g == null) {
            return Classement.Resultat.aucun();
        }
        return Classement.Resultat.equipe(nomsDe(List.of(g)), false, "L'équipe " + g.nom() + " gagne !");
    }

    @Override
    public Classement.Resultat finAuTemps() {
        if (solo) {
            return Classement.Resultat.sansGagnant("Entraînement terminé");
        }
        List<Equipe> restent = vies.equipesEnVie();
        if (restent.isEmpty()) {
            return Classement.Resultat.aucun();
        }
        if (restent.size() == 1) {
            return Classement.Resultat.equipe(nomsDe(restent), false, "L'équipe " + restent.getFirst().nom() + " gagne !");
        }
        List<String> noms = restent.stream().map(Equipe::nom).toList();
        return Classement.Resultat.equipe(nomsDe(restent), true, "Égalité entre les équipes " + Classement.liste(noms) + " !");
    }

    /** Les joueurs de ces équipes (sauf ceux partis : un abandon ne gagne pas). */
    private List<String> nomsDe(List<Equipe> eqs) {
        List<String> out = new ArrayList<>();
        for (Equipe e : eqs) {
            for (UUID id : vies.membres(e)) {
                Participant part = partie.participant(id);
                if (part != null && part.statut() != Participant.Statut.PARTI) {
                    out.add(part.nom());
                }
            }
        }
        return out;
    }

    @Override
    public String chute() {
        return "est tombé dans le vide";
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes des joueurs
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case BlockPlaceEvent b -> poser(p, b);
            case BlockBreakEvent b -> casser(p, b);
            case PlayerInteractEntityEvent i -> parler(p, i);
            case PlayerInteractEvent i -> utiliser(p, i);
            case EntityDamageByEntityEvent d -> coup(p, d);
            case ProjectileLaunchEvent l -> lancer(p, l);
            case PlayerItemConsumeEvent c -> boire(p, c);
            case PlayerDropItemEvent d -> jeter(p, d);
            case InventoryClickEvent c -> {
                if (c.getSlotType() == InventoryType.SlotType.ARMOR) {
                    c.setCancelled(true); // l'armure ne s'enlève pas
                }
            }
            default -> {
            }
        }
    }

    private void poser(Player p, BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (!enJeu(p)) {
            e.setCancelled(true);
            return;
        }
        Terrain.Pose pose = terrain.peutPoser(b.getX(), b.getY(), b.getZ());
        if (pose != Terrain.Pose.OK) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(p, switch (pose) {
                case TROP_HAUT -> "<red>Tu ne peux pas construire plus haut.";
                case TROP_BAS -> "<red>Tu ne peux pas construire plus bas.";
                case BORD -> "<red>C'est le bord de la carte.";
                default -> "<red>Pas ici : cet endroit est protégé.";
            });
            return;
        }
        if (b.getType() == Material.TNT) {
            // la TNT s'allume toute seule : le bloc posé devient de la TNT allumée au tick suivant
            Bukkit.getScheduler().runTask(partie.cadre().plugin(), () -> {
                if (b.getType() != Material.TNT || partie.nettoyee()) {
                    return;
                }
                b.setType(Material.AIR, false);
                Location at = b.getLocation().add(0.5, 0, 0.5);
                b.getWorld().spawn(at, TNTPrimed.class, t -> {
                    t.setFuseTicks(50);
                    t.setSource(p);
                });
                b.getWorld().playSound(at, Sound.ENTITY_TNT_PRIMED, 1f, 1f);
            });
            return;
        }
        terrain.pose(b.getX(), b.getY(), b.getZ());
    }

    private void casser(Player p, BlockBreakEvent e) {
        Block b = e.getBlock();
        e.setDropItems(false);
        e.setExpToDrop(0);
        if (Tag.BEDS.isTagged(b.getType())) {
            Equipe proprio = litDe(b);
            Equipe moi = vies.equipe(p.getUniqueId());
            if (proprio == null || !enJeu(p)) {
                e.setCancelled(true);
                return;
            }
            if (proprio == moi) {
                e.setCancelled(true);
                partie.cadre().msg().actionBar(p, "<red>Tu ne peux pas casser ton propre lit !");
                return;
            }
            if (litCouvert(proprio)) {
                // on ne vise pas à travers les blocs : seul un client trafiqué casserait ce lit sans creuser d'abord
                e.setCancelled(true);
                partie.cadre().msg().actionBar(p, "<red>Ce lit est entièrement couvert : casse d'abord un bloc autour.");
                return;
            }
            if (!vies.detruireLit(proprio, p.getUniqueId())) {
                return;
            }
            litDetruit(proprio, p);
            return;
        }
        if (!terrain.retire(b.getX(), b.getY(), b.getZ())) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(p, "<gray>Tu ne peux casser que les blocs posés par les joueurs.");
        }
    }

    /** Le lit de cette équipe est-il entièrement couvert de blocs pleins ({@link LitCouvert}) ? */
    private boolean litCouvert(Equipe e) {
        CarteQG.Base base = bases.get(e);
        World w = partie.world();
        return LitCouvert.couvert(base.tete(), base.pied(), (x, y, z, dx, dy, dz) -> {
            BlockFace face = faceVers(dx, dy, dz);
            return face != null && w.getBlockAt(x, y, z).getBlockData().isFaceSturdy(face, BlockSupport.FULL);
        });
    }

    private static @Nullable BlockFace faceVers(int dx, int dy, int dz) {
        for (BlockFace f : List.of(BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN, BlockFace.SOUTH,
                BlockFace.NORTH)) {
            if (f.getModX() == dx && f.getModY() == dy && f.getModZ() == dz) {
                return f;
            }
        }
        return null;
    }

    /** L'équipe dont c'est le lit (tête ou pied), ou null. */
    private @Nullable Equipe litDe(Block b) {
        for (CarteQG.Base base : carte.bases()) {
            CarteQG.Bloc t = base.tete();
            CarteQG.Bloc f = base.pied();
            if ((b.getX() == t.x() && b.getY() == t.y() && b.getZ() == t.z())
                    || (b.getX() == f.x() && b.getY() == f.y() && b.getZ() == f.z())) {
                return base.equipe();
            }
        }
        return null;
    }

    /** Le lit d'une équipe vient d'être cassé par un joueur. */
    private void litDetruit(Equipe e, Player par) {
        fr.leqg.core.stats.Compteurs.ajouter(par.getUniqueId(), "bedwars.lits-detruits", 1);
        String phrase = "<white><bold>Le lit de l'équipe " + e.nomEnCouleur() + "</bold> <white>a été détruit par "
                + nomEnCouleur(par) + "<white> !";
        annoncer(phrase);
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : le lit de l'équipe " + e.nom()
                + " a été détruit par " + par.getName() + ".");
        for (Player x : partie.joueursDansLArene()) {
            if (vies.equipe(x.getUniqueId()) == e) {
                partie.cadre().msg().title(x, "<red>Ton lit est détruit !", "<gray>Tu ne réapparaîtras plus", 5, 60, 10);
                x.playSound(x.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.7f, 1f);
            } else {
                x.playSound(x.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.2f);
            }
        }
        CarteQG.Base b = bases.get(e);
        Location l = new Location(partie.world(), b.tete().x() + 0.5, b.tete().y() + 0.5, b.tete().z() + 0.5);
        partie.world().spawnParticle(Particle.EXPLOSION, l, 3, 0.4, 0.3, 0.4);
        par.playSound(par.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.6f);
    }

    /** Retire le lit d'une équipe de la carte (mort subite, équipe sans joueur). */
    private void casserLeLit(Equipe e) {
        CarteQG.Base b = bases.get(e);
        World w = partie.world();
        for (CarteQG.Bloc x : List.of(b.tete(), b.pied())) {
            Block bl = w.getBlockAt(x.x(), x.y(), x.z());
            if (Tag.BEDS.isTagged(bl.getType())) {
                bl.setType(Material.AIR, false);
            }
        }
    }

    /** Clic droit sur le marchand ou l'intendant. */
    private void parler(Player p, PlayerInteractEntityEvent e) {
        Entity v = e.getRightClicked();
        String role = v.getPersistentDataContainer().get(Keys.of(PNJ), PersistentDataType.STRING);
        if (role == null) {
            return;
        }
        e.setCancelled(true);
        if (!enJeu(p)) {
            return;
        }
        if (role.startsWith("marchand:")) {
            MenuBoutique m = new MenuBoutique(this, p);
            p.openInventory(m.getInventory());
        } else {
            MenuAmeliorations m = new MenuAmeliorations(this, p);
            p.openInventory(m.getInventory());
        }
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 0.6f, 1f);
    }

    /** Les blocs du décor qu'on n'ouvre pas (seul le coffre de l'équipe s'ouvre). */
    static boolean decorFerme(Material m) {
        if (Tag.DOORS.isTagged(m) || Tag.FLOWER_POTS.isTagged(m) || Tag.TRAPDOORS.isTagged(m)) {
            return true; // les portes des maisons et des caravanes restent fermées (on ne s'y cache pas)
        }
        return switch (m) {
            case BEACON, ENCHANTING_TABLE, ANVIL, SMITHING_TABLE, BLAST_FURNACE, BARREL, CRAFTING_TABLE, NOTE_BLOCK,
                 CHISELED_BOOKSHELF, LECTERN, CAMPFIRE, FLOWER_POT, POTTED_AZURE_BLUET, SMOKER, FURNACE, JUKEBOX,
                 BREWING_STAND -> true;
            default -> false;
        };
    }

    /** Clic droit : le décor ne s'ouvre pas ; une boule de feu se lance ; un bloc se pose sur un lit. */
    private void utiliser(Player p, PlayerInteractEvent e) {
        Block cible = e.getClickedBlock();
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && cible != null
                && Tag.BEDS.isTagged(cible.getType()) && e.getItem() != null && e.getHand() != null) {
            poserSurLeLit(p, e, cible);
            return;
        }
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && cible != null && decorFerme(cible.getType())) {
            e.setUseInteractedBlock(Event.Result.DENY); // on peut quand même poser un bloc contre
        }
        ItemStack it = e.getItem();
        if (it == null || it.getType() != Material.FIRE_CHARGE || !e.getAction().isRightClick()) {
            return;
        }
        e.setCancelled(true);
        if (!enJeu(p)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = dernierFeu.get(p.getUniqueId());
        if (last != null && now - last < 500) {
            return;
        }
        dernierFeu.put(p.getUniqueId(), now);
        it.setAmount(it.getAmount() - 1);
        Fireball f = p.launchProjectile(Fireball.class, p.getEyeLocation().getDirection().multiply(1.2));
        f.setYield(2.2f);
        f.setIsIncendiary(false);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GHAST_SHOOT, 0.7f, 1.2f);
    }

    /**
     * Un clic droit sur un lit avec un bloc en main : le bloc se pose contre le lit, accroupi ou non (le lit ne sert pas
     * aux mini-jeux, et Paper ne pose rien quand l'usage du bloc cliqué est refusé). Comme une vraie pose : l'événement
     * de pose passe par les règles du terrain (et la TNT s'allume), le bloc est retiré de la main.
     */
    private void poserSurLeLit(Player p, PlayerInteractEvent e, Block lit) {
        ItemStack it = e.getItem();
        Material m = it.getType();
        boolean verre = m == Material.GLASS || m.name().endsWith("_STAINED_GLASS");
        if (!m.isBlock() || !m.isSolid() || (!m.isOccluding() && m != Material.TNT && !verre)) {
            return; // une échelle, une torche… : rien (comme contre un lit en vanilla)
        }
        e.setCancelled(true);
        if (!enJeu(p)) {
            return;
        }
        Block cible = lit.getRelative(e.getBlockFace());
        if (!cible.getType().isAir() && !cible.isReplaceable()) {
            return;
        }
        org.bukkit.util.BoundingBox boite = org.bukkit.util.BoundingBox.of(cible);
        if (!cible.getWorld().getNearbyEntities(boite, x -> x instanceof org.bukkit.entity.LivingEntity).isEmpty()) {
            return; // quelqu'un se tient là
        }
        org.bukkit.block.BlockState avant = cible.getState();
        cible.setType(m, false);
        BlockPlaceEvent pose = new BlockPlaceEvent(cible, avant, lit, it, p, true, e.getHand());
        Bukkit.getPluginManager().callEvent(pose);
        if (pose.isCancelled() || !pose.canBuild()) {
            avant.update(true, false);
            return;
        }
        if (p.getGameMode() != GameMode.CREATIVE) {
            ItemStack main = p.getInventory().getItem(e.getHand());
            if (main.getType() == m) {
                main.setAmount(main.getAmount() - 1);
                p.getInventory().setItem(e.getHand(), main.getAmount() > 0 ? main : null);
            }
        }
        p.swingHand(e.getHand());
        org.bukkit.SoundGroup son = cible.getBlockData().getSoundGroup();
        cible.getWorld().playSound(cible.getLocation().add(0.5, 0.5, 0.5), son.getPlaceSound(), 1f, 0.8f);
    }

    /** Un coup entre joueurs : pas entre coéquipiers ; on retient qui a frappé (pour le vide). */
    private void coup(Player attaquant, EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victime)) {
            return;
        }
        boolean explosion = e.getDamager() instanceof TNTPrimed || e.getDamager() instanceof Fireball;
        if (explosion) {
            e.setDamage(e.getDamage() * DEGATS_EXPLOSION);
        }
        if (victime.getUniqueId().equals(attaquant.getUniqueId())) {
            return; // sa propre TNT : ça repousse (et fait un peu mal)
        }
        Equipe a = vies.equipe(attaquant.getUniqueId());
        Equipe v = vies.equipe(victime.getUniqueId());
        if (a != null && a == v) {
            if (!explosion) {
                e.setCancelled(true);
            } else {
                e.setDamage(0); // les coéquipiers sont repoussés, sans mal
            }
            return;
        }
        dernierCoup.put(victime.getUniqueId(), new long[]{System.currentTimeMillis()});
        dernierCoupDe.put(victime.getUniqueId(), attaquant.getUniqueId());
    }

    /** Un œuf-pont lancé : il pose de la laine de l'équipe derrière lui pendant un peu plus d'une seconde. */
    private void lancer(Player p, ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof Egg egg) || !"oeuf_pont".equals(Objets.role(egg.getItem()))) {
            return;
        }
        Equipe eq = vies.equipe(p.getUniqueId());
        if (eq == null) {
            return;
        }
        BlockData laine = eq.laine().createBlockData();
        int[] tours = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(partie.cadre().plugin(), () -> {
            tours[0]++;
            if (!egg.isValid() || tours[0] > 28 || partie.nettoyee()) {
                BukkitTask t = oeufs.remove(egg.getUniqueId());
                if (t != null) {
                    t.cancel();
                }
                egg.remove();
                return;
            }
            Location l = egg.getLocation();
            int y = l.getBlockY() - 2;
            for (int[] d : new int[][]{{0, 0}, {1, 0}, {0, 1}}) {
                Block b = egg.getWorld().getBlockAt(l.getBlockX() + d[0], y, l.getBlockZ() + d[1]);
                if (b.getType().isAir() && terrain.peutPoser(b.getX(), b.getY(), b.getZ()) == Terrain.Pose.OK) {
                    b.setBlockData(laine, false);
                    terrain.pose(b.getX(), b.getY(), b.getZ());
                }
            }
            egg.getWorld().playSound(l, Sound.BLOCK_WOOL_PLACE, 0.5f, 1.2f);
        }, 2L, 1L);
        oeufs.put(egg.getUniqueId(), task);
    }

    /** Oublie les tâches des œufs déjà retombés. */
    private void oeufsPerdus() {
        oeufs.values().removeIf(BukkitTask::isCancelled);
    }

    private void boire(Player p, PlayerItemConsumeEvent e) {
        if (e.getItem().getType() == Material.POTION) {
            e.setReplacement(ItemStack.empty()); // pas de fiole vide qui traîne
        }
    }

    /** On peut jeter ses ressources et ses blocs (pour un coéquipier) ; pas ses armes, outils ou armures. */
    private void jeter(Player p, PlayerDropItemEvent e) {
        String role = Objets.role(e.getItemDrop().getItemStack());
        if (role != null && !role.equals("bloc")) {
            e.setCancelled(true);
            partie.cadre().msg().actionBar(p, "<gray>Garde-le, tu en auras besoin !");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Explosions : seuls les blocs posés cassent (pas le verre trempé)
    // ════════════════════════════════════════════════════════════

    @Override
    public List<Block> explosion(List<Block> blocs) {
        List<Block> ok = new ArrayList<>();
        for (Block b : blocs) {
            if (!terrain.posee(b.getX(), b.getY(), b.getZ()) || Tag.BEDS.isTagged(b.getType())
                    || b.getType().name().endsWith("STAINED_GLASS")) {
                continue;
            }
            terrain.retire(b.getX(), b.getY(), b.getZ());
            ok.add(b);
        }
        return ok;
    }

    // ════════════════════════════════════════════════════════════
    //  Boutique et améliorations (appelés par les menus)
    // ════════════════════════════════════════════════════════════

    /** Le joueur peut-il encore acheter (en jeu dans l'arène, avec une équipe) ? */
    boolean peutAcheter(Player p) {
        return enJeu(p) && vies.equipe(p.getUniqueId()) != null;
    }

    Boutique.Possessions possessions(Player p) {
        return possessions.getOrDefault(p.getUniqueId(), Boutique.Possessions.rien());
    }

    @Nullable Equipe equipe(Player p) {
        return vies.equipe(p.getUniqueId());
    }

    @Nullable Ameliorations ameliorations(Player p) {
        Equipe e = vies.equipe(p.getUniqueId());
        return e == null ? null : ameliorations.get(e);
    }

    /** Combien le joueur a de cette ressource. */
    static int combien(Player p, Ressource r) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it != null && it.getType() == r.objet()) {
                n += it.getAmount();
            }
        }
        return n;
    }

    private static void payer(Player p, Ressource r, int n) {
        p.getInventory().removeItem(ItemStack.of(r.objet(), n));
    }

    /** Donne un objet (ce qui ne rentre pas tombe aux pieds du joueur, dans l'arène). */
    private static void donner(Player p, ItemStack it) {
        for (ItemStack reste : p.getInventory().addItem(it).values()) {
            p.getWorld().dropItem(p.getLocation(), reste);
        }
    }

    /** Achète un article de la boutique. */
    Boutique.Verdict acheter(Player p, Boutique.Article a) {
        if (!peutAcheter(p)) {
            return Boutique.Verdict.DEJA;
        }
        Equipe e = vies.equipe(p.getUniqueId());
        Boutique.Possessions pos = possessions(p);
        Boutique.Verdict v = Boutique.verdict(a, pos, combien(p, a.ressource()));
        if (v != Boutique.Verdict.OK) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return v;
        }
        payer(p, a.ressource(), a.prix());
        Boutique.Possessions apres = Boutique.apres(a, pos);
        possessions.put(p.getUniqueId(), apres);
        Ameliorations am = ameliorations.get(e);
        PlayerInventory inv = p.getInventory();
        switch (a.sorte()) {
            case ARMURE -> {
                inv.setLeggings(Objets.armure(EquipmentSlot.LEGS, apres.armure(), e, am.protection()));
                inv.setBoots(Objets.armure(EquipmentSlot.FEET, apres.armure(), e, am.protection()));
            }
            case EPEE -> remplacer(p, "epee", Objets.epee(apres.epee(), am.tranchant()));
            case PIOCHE -> remplacer(p, "pioche", Objets.pioche(apres.pioche()));
            case HACHE -> remplacer(p, "hache", Objets.hache(apres.hache(), am.tranchant()));
            default -> donner(p, Objets.article(a, e));
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
        partie.cadre().msg().actionBar(p, "<green>Acheté : <white>" + a.nom() + (a.quantite() > 1 ? " × " + a.quantite() : "")
                + "</white> <gray>(" + a.prixTexte() + ")");
        return v;
    }

    /** Remplace l'objet de ce rôle (épée, pioche, hache) à sa place, ou le donne s'il n'y en avait pas. */
    private static void remplacer(Player p, String role, ItemStack neuf) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (role.equals(Objets.role(inv.getItem(i)))) {
                inv.setItem(i, neuf);
                return;
            }
        }
        donner(p, neuf);
    }

    /**
     * Achète le niveau suivant d'une amélioration pour l'équipe du joueur.
     *
     * @return le nouveau niveau, 0 au maximum, -1 s'il manque des diamants
     */
    int ameliorer(Player p, Ameliorations.Sorte s) {
        if (!peutAcheter(p)) {
            return -1;
        }
        Equipe e = vies.equipe(p.getUniqueId());
        Ameliorations am = ameliorations.get(e);
        int prix = am.prix(s);
        int n = am.acheter(s, combien(p, Ressource.DIAMANT));
        if (n <= 0) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return n;
        }
        payer(p, Ressource.DIAMANT, prix);
        // tout de suite pour toute l'équipe en jeu
        for (UUID id : vies.membres(e)) {
            Player x = Bukkit.getPlayer(id);
            if (x == null || !enJeu(x)) {
                continue;
            }
            appliquer(x, e, am);
            partie.cadre().msg().send(x, "<aqua>" + Msg.mini().escapeTags(p.getName()) + "</aqua> <gray>a acheté <white>"
                    + s.nom() + (s.niveauMax() > 1 ? " " + roman(n) : "") + "</white> pour l'équipe.");
            x.playSound(x.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.6f, 1.2f);
        }
        return n;
    }

    /** Les améliorations de l'équipe sur les objets et les effets d'un joueur. */
    private void appliquer(Player p, Equipe e, Ameliorations am) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            String role = Objets.role(it);
            if (role == null) {
                continue;
            }
            if ((role.equals("epee") || role.equals("hache")) && am.tranchant() > 0) {
                it.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.SHARPNESS, am.tranchant());
            }
            if (role.equals("armure") && am.protection() > 0) {
                it.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.PROTECTION, am.protection());
            }
        }
        effetsDEquipe(p, e);
    }

    static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> Integer.toString(n);
        };
    }

    // ════════════════════════════════════════════════════════════
    //  Tableau, couleurs, textes
    // ════════════════════════════════════════════════════════════

    private String nomEnCouleur(Player p) {
        Equipe e = vies.equipe(p.getUniqueId());
        String n = Msg.mini().escapeTags(p.getName());
        return e == null ? "<white>" + n + "</white>" : "<" + e.balise() + ">" + n + "</" + e.balise() + ">";
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        out.add("");
        Equipe moi = vies.equipe(viewer.getUniqueId());
        for (Equipe e : equipes) {
            String etat;
            if (vies.litIntact(e) && vies.enVie(e)) {
                etat = "<green>✔";
            } else if (vies.enVie(e)) {
                etat = "<yellow>" + vies.restants(e);
            } else {
                etat = "<red>✘";
            }
            out.add("<" + e.balise() + "><bold>" + e.lettre() + "</bold></" + e.balise() + "> <white>" + e.nom() + " "
                    + etat + (e == moi ? " <gray>(toi)" : ""));
        }
        out.add("");
        long now = System.currentTimeMillis();
        Generateurs.Etape suite = debut < 0 ? null : Generateurs.prochaine(calendrier, now - debut);
        if (suite != null) {
            long s = (suite.aMs() - (now - debut) + 999) / 1000;
            out.add("<#e0c3fc>" + suite.nom() + " :</#e0c3fc> <white>" + (s / 60) + ":" + String.format("%02d", s % 60));
        }
        if (partie.participant(viewer.getUniqueId()) != null) {
            UUID id = viewer.getUniqueId();
            out.add("<gray>Tués <white>" + vies.tues(id) + "</white>  Finales <white>" + vies.finales(id)
                    + "</white>  Lits <white>" + vies.litsCasses(id));
        }
        return out;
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
        int tues = vies.tues(id);
        int fin = vies.finales(id);
        int lits = vies.litsCasses(id);
        return "<gray>Tu as tué <white>" + TextUtil.count(tues, "joueur", "joueurs") + "</white>" + (fin > 0
                ? " (dont <white>" + TextUtil.count(fin, "élimination finale", "éliminations finales") + "</white>)" : "")
                + " et cassé <white>" + TextUtil.count(lits, "lit", "lits") + "</white>.";
    }

    /** Les pseudos à la couleur de leur équipe (dans le tableau à part de chaque joueur de l'arène). */
    private void couleursDesPseudos() {
        for (Player viewer : partie.joueursDansLArene()) {
            Scoreboard sb = partie.cadre().tableau().scoreboard(viewer.getUniqueId());
            if (sb == null) {
                continue;
            }
            for (Equipe e : equipes) {
                String nom = "bw_" + e.name().toLowerCase(java.util.Locale.ROOT);
                Team t = sb.getTeam(nom);
                if (t == null) {
                    t = sb.registerNewTeam(nom);
                    t.color(e.couleur());
                    t.prefix(Msg.mm("<" + e.balise() + "><bold>" + e.lettre() + "</bold> "));
                    t.setAllowFriendlyFire(false);
                    t.setCanSeeFriendlyInvisibles(true);
                }
                for (UUID id : vies.membres(e)) {
                    Participant part = partie.participant(id);
                    if (part != null && part.statut() != Participant.Statut.PARTI && !t.hasEntry(part.nom())) {
                        t.addEntry(part.nom());
                    }
                }
            }
        }
    }

    /** Retire les équipes du tableau d'un joueur (il quitte la partie). */
    private void retirerEquipes(Player p) {
        Scoreboard sb = partie.cadre().tableau().scoreboard(p.getUniqueId());
        if (sb == null) {
            return;
        }
        for (Team t : List.copyOf(sb.getTeams())) {
            if (t.getName().startsWith("bw_")) {
                t.unregister();
            }
        }
    }

    @Override
    public void finir() {
        for (BukkitTask t : oeufs.values()) {
            t.cancel();
        }
        oeufs.clear();
        retirerPerles(null); // tout le monde revient au salon : plus aucune perle ne doit retomber dans l'arène
        for (Participant part : partie.participants()) {
            Player p = Bukkit.getPlayer(part.id());
            if (p != null) {
                retirerEquipes(p);
            }
        }
        for (Player p : partie.joueursDansLArene()) {
            retirerEquipes(p); // ceux venus regarder
        }
        // les chunks de l'arène ne sont plus retenus : elle peut être déchargée puis supprimée
        if (fr.leqg.core.espace.Espaces.isMiniJeux(partie.world())) {
            partie.world().removePluginChunkTickets(partie.cadre().plugin());
        }
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    // pour les menus et les tests
    Partie partie() {
        return partie;
    }

    Vies vies() {
        return vies;
    }

    Terrain terrain() {
        return terrain;
    }
}
