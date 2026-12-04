package fr.leqg.minijeux.jeux.spleef;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Manches;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.monde.Generateur;
import io.papermc.paper.block.BlockPredicate;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAdventurePredicate;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.BlockTypeKeys;
import io.papermc.paper.registry.set.RegistrySet;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Une partie de Spleef, en manches (thread principal). La première manche part au signal du cadre ; ensuite, entre
 * deux manches : quelques secondes pour voir qui l'a gagnée (personne n'est éliminé), les étages remis à neuf, tout le
 * monde revient sur l'étage du haut, immobile pendant le compte à rebours, puis c'est reparti. Les pelles et les
 * boules de neige sont données par le jeu (jamais celles de la survie) et disparaissent à la fin de chaque manche.
 */
final class PartieSpleef extends Jeu {

    /** Pause après une manche, pour voir qui l'a gagnée. */
    static final long ENTRACTE_MS = 4_000;
    /** Compte à rebours avant chaque nouvelle manche. */
    static final long DEPART_MS = 3_000;
    static final String OBJET = "spleef_objet";

    enum Phase {
        /** On joue. */
        MANCHE,
        /** La manche est finie, la suivante se prépare. */
        ENTRE,
        /** Compte à rebours de la manche suivante (joueurs immobiles). */
        DEPART,
        /** La partie est jouée. */
        FINIE
    }

    private final ReglagesSpleef reglages;
    private final DessinSpleef dessin;
    private Phase phase = Phase.MANCHE;
    private long phaseJusqua;
    private int manche = 1;
    private int manchesJouees;
    private long debutManche = -1;
    private long dernierCompte = -1;
    private long tenuMs = -1;
    private Classement.@Nullable Resultat resultat;
    private final Map<UUID, Integer> blocs = new HashMap<>();
    private final Map<UUID, Integer> versBoule = new HashMap<>();

    PartieSpleef(Partie partie, ReglagesSpleef reglages) {
        super(partie);
        this.reglages = reglages;
        this.dessin = (DessinSpleef) ((Generateur) partie.plan().generateur()).dessin();
    }

    /** Seul dans la partie (lancée par un admin, ou « joueurs-min: 1 ») : un entraînement, une manche. */
    private boolean solo() {
        return partie.participants().size() == 1;
    }

    // ════════════════════════════════════════════════════════════
    //  Le déroulement
    // ════════════════════════════════════════════════════════════

    @Override
    public void demarrer() {
        long now = System.currentTimeMillis();
        phase = Phase.MANCHE;
        debutManche = now;
        donnerLesPelles();
        String text = solo()
                ? "<aqua>Spleef</aqua> <gray>: entraînement. Casse la neige sous tes pieds pour descendre ; la manche"
                + " s'arrête quand tu tombes tout en bas (ou au bout de " + minutesTexte(reglages.dureeMancheSec()) + ")."
                : "<aqua>Spleef</aqua> <gray>: " + mancheTexte() + ". Casse la neige sous les pieds des autres ; qui tombe"
                + " tout en bas est éliminé de la manche, le dernier debout la gagne.";
        annoncer(text);
    }

    @Override
    public void tick(long now) {
        switch (phase) {
            case MANCHE -> {
                boolean temps = debutManche >= 0 && now - debutManche >= reglages.dureeMancheSec() * 1000L;
                if (Manches.finie(partie.vivants(), solo(), temps)) {
                    finirManche(now, temps);
                }
            }
            case ENTRE -> {
                if (now >= phaseJusqua) {
                    lancerManche(now);
                }
            }
            case DEPART -> {
                long s = (phaseJusqua - now + 999) / 1000;
                if (now >= phaseJusqua) {
                    partir(now);
                } else if (s != dernierCompte) {
                    dernierCompte = s;
                    for (Player p : partie.joueursDansLArene()) {
                        partie.cadre().msg().title(p, "<yellow>" + s, "<gray>" + mancheTexteMaj(), 0, 25, 0);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
                    }
                }
            }
            case FINIE -> {
            }
        }
    }

    /** La manche est finie : points, annonce, puis la suivante (ou la fin de la partie). */
    private void finirManche(long now, boolean temps) {
        partie.entracte(true);
        retirerLesObjets();
        if (solo()) {
            tenuMs = now - debutManche;
            resultat = Classement.Resultat.sansGagnant("Entraînement terminé");
            phase = Phase.FINIE;
            return;
        }
        List<Participant> winners = Manches.gagnants(partie.participants());
        winners.forEach(p -> p.ajouterScore(1));
        manchesJouees = manche;
        List<String> names = winners.stream().map(Participant::nom).toList();
        String who = Msg.mini().escapeTags(Classement.liste(names));
        String line;
        if (names.isEmpty()) {
            line = "personne ne gagne la " + mancheTexte();
        } else if (temps) {
            line = "temps écoulé : " + who + (names.size() > 1 ? " gagnent" : " gagne") + " la " + mancheTexte();
        } else {
            line = who + (names.size() > 1 ? " gagnent" : " gagne") + " la " + mancheTexte();
        }
        annoncer("<aqua>Spleef</aqua> <gray>: <white>" + line + "</white>. Points : " + points() + ".");
        List<Integer> pts = partie.participants().stream().filter(p -> p.statut() != Participant.Statut.PARTI)
                .map(Participant::score).toList();
        if (Manches.jouee(pts, manchesJouees, reglages.manches())) {
            resultat = Classement.meilleurScore(partie.participants());
            phase = Phase.FINIE;
            return;
        }
        String title = names.isEmpty() ? "<gold>Manche " + manche + " : personne !"
                : names.size() > 1 ? "<gold>Manche " + manche + " : égalité !" : "<gold>Manche " + manche + " : " + who + " !";
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, title, "<gray>" + (temps ? "Temps écoulé — " : "") + "Manche suivante dans un instant",
                    5, 50, 10);
            boolean won = names.contains(p.getName());
            p.playSound(p.getLocation(), won ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.2f);
        }
        phase = Phase.ENTRE;
        phaseJusqua = now + ENTRACTE_MS;
    }

    /** La manche suivante : étages remis à neuf, tout le monde sur l'étage du haut, compte à rebours. */
    private void lancerManche(long now) {
        manche++;
        int remis = remettreANeuf();
        for (Snowball s : partie.world().getEntitiesByClass(Snowball.class)) {
            s.remove();
        }
        List<Player> back = partie.nouvelleManche(DEPART_MS);
        partie.cadre().plugin().getLogger().info("[minijeux] Partie " + partie.id() + " : manche " + manche + " ("
                + TextUtil.count(back.size(), "joueur", "joueurs") + ", " + TextUtil.count(remis, "bloc de neige remis",
                "blocs de neige remis") + ").");
        phase = Phase.DEPART;
        phaseJusqua = now + DEPART_MS;
        dernierCompte = -1;
    }

    /** Fin du compte à rebours : on joue. */
    private void partir(long now) {
        partie.entracte(false);
        phase = Phase.MANCHE;
        debutManche = now;
        donnerLesPelles();
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().title(p, "<green>C'est parti !", "<gray>" + mancheTexteMaj(), 0, 20, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        }
    }

    /** Remet de la neige partout où il en manque sur les étages (sans physique) ; le nombre de blocs remis. */
    int remettreANeuf() {
        World w = partie.world();
        int n = 0;
        int r = dessin.rayon();
        for (int i = 0; i < dessin.etages(); i++) {
            int y = dessin.hauteurEtage(i);
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (dessin.neige(x, y, z)) {
                        Block b = w.getBlockAt(x, y, z);
                        if (b.getType() != Material.SNOW_BLOCK) {
                            b.setType(Material.SNOW_BLOCK, false);
                            n++;
                        }
                    }
                }
            }
        }
        return n;
    }

    @Override
    public Classement.@Nullable Resultat fin() {
        if (phase == Phase.FINIE) {
            return resultat;
        }
        // plus qu'un joueur (les autres sont partis) : il gagne la partie
        if (!solo() && partie.presents() <= 1) {
            phase = Phase.FINIE;
            partie.entracte(true);
            retirerLesObjets();
            resultat = Classement.meilleurScore(partie.participants());
            return resultat;
        }
        return null;
    }

    @Override
    public Classement.Resultat finAuTemps() {
        if (solo()) {
            return Classement.Resultat.sansGagnant("Entraînement terminé");
        }
        return Classement.meilleurScore(partie.participants());
    }

    @Override
    public void elimine(Participant p, @Nullable Player killer) {
        Player pl = Bukkit.getPlayer(p.id());
        if (pl == null || p.statut() != Participant.Statut.ELIMINE || solo() || !partie.dansLArene(pl)) {
            return; // seul : le titre de fin suit tout de suite
        }
        partie.cadre().msg().title(pl, "<red>Éliminé !", "<gray>Regarde la fin de la manche", 0, 40, 10);
    }

    @Override
    public String chute() {
        return "est tombé tout en bas";
    }

    // ════════════════════════════════════════════════════════════
    //  Neige, pelle, boules de neige
    // ════════════════════════════════════════════════════════════

    @Override
    public void evenement(Player p, Event e) {
        switch (e) {
            case BlockBreakEvent b -> casser(p, b);
            case ProjectileHitEvent h -> boule(p, h);
            case BlockPlaceEvent pl -> pl.setCancelled(true);
            default -> {
            }
        }
    }

    private void casser(Player p, BlockBreakEvent e) {
        Block b = e.getBlock();
        if (phase != Phase.MANCHE || b.getType() != Material.SNOW_BLOCK || !dessin.neige(b.getX(), b.getY(), b.getZ())) {
            e.setCancelled(true);
            return;
        }
        e.setDropItems(false);
        e.setExpToDrop(0);
        compterBloc(p);
    }

    /**
     * Une boule de neige lancée par un joueur en jeu casse la neige des étages là où elle tombe : un seul bloc. La
     * boule disparaît tout de suite (vérifié sur le banc : sinon, le bloc cassé pendant l'événement, elle continue sa
     * course et casse aussi les blocs derrière).
     */
    private void boule(Player p, ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball ball) || phase != Phase.MANCHE) {
            return;
        }
        Block b = e.getHitBlock();
        if (b == null || b.getType() != Material.SNOW_BLOCK || !dessin.neige(b.getX(), b.getY(), b.getZ())) {
            return;
        }
        e.setCancelled(true);
        ball.remove();
        b.setType(Material.AIR, false);
        World w = b.getWorld();
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        w.playSound(c, Sound.BLOCK_SNOW_BREAK, 1f, 1f);
        w.spawnParticle(Particle.BLOCK, c, 12, 0.3, 0.3, 0.3, Material.SNOW_BLOCK.createBlockData());
        blocs.merge(p.getUniqueId(), 1, Integer::sum);
    }

    private void compterBloc(Player p) {
        blocs.merge(p.getUniqueId(), 1, Integer::sum);
        if (!reglages.boulesDeNeige()) {
            return;
        }
        int n = versBoule.merge(p.getUniqueId(), 1, Integer::sum);
        if (n < reglages.blocsParBoule()) {
            return;
        }
        versBoule.put(p.getUniqueId(), 0);
        if (boules(p) < ReglagesSpleef.BOULES_MAX) {
            p.getInventory().addItem(boule());
        }
    }

    private static int boules(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == Material.SNOWBALL) {
                n += it.getAmount();
            }
        }
        return n;
    }

    /** Une pelle à chaque joueur en jeu, seulement s'il est bien dans l'arène (jamais un joueur rentré en survie). */
    private void donnerLesPelles() {
        for (Participant part : partie.participants()) {
            Player p = part.enVie() ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                p.getInventory().clear();
                p.getInventory().setItem(0, pelle());
                p.getInventory().setHeldItemSlot(0);
                versBoule.put(p.getUniqueId(), 0);
            }
        }
    }

    /** Fin de manche : les pelles et les boules de neige disparaissent (on ne creuse plus). */
    private void retirerLesObjets() {
        for (Participant part : partie.participants()) {
            Player p = part.statut() != Participant.Statut.PARTI ? Bukkit.getPlayer(part.id()) : null;
            if (p != null && partie.dansLArene(p)) {
                p.getInventory().clear();
                p.setItemOnCursor(null);
            }
        }
        for (Snowball s : partie.world().getEntitiesByClass(Snowball.class)) {
            s.remove();
        }
    }

    /** La pelle du Spleef : elle ne casse que la neige, d'un coup, même en sautant ; incassable. */
    static ItemStack pelle() {
        ItemStack it = ItemStack.of(Material.DIAMOND_SHOVEL);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<aqua>Pelle de Spleef"));
        it.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Msg.mm("<!i><gray>Casse la neige d'un coup."), Msg.mm("<!i><gray>Creuse sous les pieds des autres !"))));
        it.setData(DataComponentTypes.ENCHANTMENTS, ItemEnchantments.itemEnchantments().add(Enchantment.EFFICIENCY, 5)
                .build());
        it.setData(DataComponentTypes.UNBREAKABLE);
        it.setData(DataComponentTypes.CAN_BREAK, ItemAdventurePredicate.itemAdventurePredicate()
                .addPredicate(BlockPredicate.predicate().blocks(RegistrySet.keySet(RegistryKey.BLOCK,
                        BlockTypeKeys.SNOW_BLOCK)).build()).build());
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().addHiddenComponents(
                DataComponentTypes.UNBREAKABLE, DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        marquer(it, "pelle");
        return it;
    }

    /** Une boule de neige du Spleef. */
    static ItemStack boule() {
        ItemStack it = ItemStack.of(Material.SNOWBALL);
        it.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Msg.mm("<!i><gray>Lance-la sur la neige pour la casser."))));
        marquer(it, "boule");
        return it;
    }

    private static void marquer(ItemStack it, String role) {
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(OBJET), PersistentDataType.STRING, role));
        Keys.markCustom(it);
    }

    // ════════════════════════════════════════════════════════════
    //  Tableau, textes
    // ════════════════════════════════════════════════════════════

    @Override
    public @Nullable String ligneTemps(long now) {
        if (solo()) {
            long t = debutManche < 0 ? 0 : reglages.dureeMancheSec() - (now - debutManche) / 1000;
            return phase == Phase.MANCHE ? "<#8ec5fc>Entraînement :</#8ec5fc> <white>" + minutes(t)
                    : "<gold>Entraînement terminé";
        }
        String head = "<#8ec5fc>Manche " + manche + "/" + reglages.manches() + " :</#8ec5fc> ";
        return switch (phase) {
            case MANCHE -> head + "<white>" + minutes(reglages.dureeMancheSec() - (now - debutManche) / 1000);
            case ENTRE -> head + "<gray>terminée";
            case DEPART -> head + "<yellow>départ…";
            case FINIE -> "<gold>Partie terminée";
        };
    }

    @Override
    public List<String> lignes(Player viewer) {
        List<String> out = new ArrayList<>();
        if (solo()) {
            // (ceux qui regardent depuis le salon voient les blocs du joueur)
            int n = blocs.values().stream().mapToInt(Integer::intValue).sum();
            out.add("<#8ec5fc>Blocs cassés :</#8ec5fc> <white>" + n);
            return out;
        }
        out.add("");
        out.add("<gold>Manches gagnées");
        for (Participant p : classement()) {
            out.add((p.enVie() ? "<white>" : "<gray>") + Msg.mini().escapeTags(p.nom()) + " <gold>" + p.score());
        }
        return out;
    }

    @Override
    public @Nullable String bilan(Player viewer) {
        Participant p = partie.participant(viewer.getUniqueId());
        if (p == null) {
            return null;
        }
        String b = TextUtil.count(blocs.getOrDefault(viewer.getUniqueId(), 0), "bloc de neige", "blocs de neige");
        if (solo()) {
            long held = tenuMs >= 0 ? tenuMs : debutManche < 0 ? 0 : System.currentTimeMillis() - debutManche;
            return "<gray>Entraînement : tu as tenu <white>" + minutes(held / 1000) + "</white> et cassé <white>" + b
                    + "</white>.";
        }
        return "<gray>Tu as cassé <white>" + b + "</white> et gagné <white>" + TextUtil.count(p.score(), "manche",
                "manches") + "</white>.";
    }

    /** Les joueurs encore là, du plus de manches gagnées au moins (puis dans l'ordre d'arrivée). */
    private List<Participant> classement() {
        List<Participant> list = new ArrayList<>(partie.participants().stream()
                .filter(p -> p.statut() != Participant.Statut.PARTI).toList());
        list.sort(Comparator.comparingInt(Participant::score).reversed().thenComparingInt(Participant::numero));
        return list;
    }

    /** Points de chacun : « Alice 2, Bob 1, Chloé 0 ». */
    private String points() {
        List<String> parts = new ArrayList<>();
        for (Participant p : classement()) {
            parts.add(Msg.mini().escapeTags(p.nom()) + " " + p.score());
        }
        return String.join(", ", parts);
    }

    private void annoncer(String text) {
        for (Player p : partie.joueursDansLArene()) {
            partie.cadre().msg().send(p, text);
        }
    }

    /** « manche 2 sur 3 ». */
    private String mancheTexte() {
        return "manche " + manche + " sur " + reglages.manches();
    }

    private String mancheTexteMaj() {
        return "Manche " + manche + " sur " + reglages.manches();
    }

    /** « 1:05 ». */
    static String minutes(long seconds) {
        long s = Math.max(0, seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    /** « 2 min 30 s », « 2 min », « 45 s ». */
    static String minutesTexte(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        if (m == 0) {
            return s + " s";
        }
        return m + " min" + (s == 0 ? "" : " " + s + " s");
    }

    Phase phase() {
        return phase;
    }

    int manche() {
        return manche;
    }
}
