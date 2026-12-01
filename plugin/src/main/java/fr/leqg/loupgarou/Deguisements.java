package fr.leqg.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.PartieLG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

/**
 * Ce que la partie cache, et sa remise en état (docs/dev/LOUP-GAROU.md, § 8) : c'est le journal des choses à défaire.
 *
 * <ul>
 *   <li><b>Pseudos au-dessus des têtes</b> : l'équipe {@code leqg_lg} du tableau principal ({@code NAME_TAG_VISIBILITY
 *   = NEVER}), recopiée dans le tableau à part de chaque joueur par le module survie. L'équipe d'origine du joueur est
 *   notée dans partie.yml (« equipe ») et rendue à la fin.</li>
 *   <li><b>Barre de repérage</b> : un modificateur d'attribut {@code leqg:loupgarou} à −100 % sur la portée d'émission
 *   et de réception des points ; clé connue, retirée à la connexion de qui n'est plus en jeu.</li>
 *   <li><b>« ● Pseudo » dans la liste</b> : le crochet du module survie met le simple pseudo (puis « ☠ Pseudo » pour un
 *   mort révélé) ; la couleur revient à la fin.</li>
 *   <li><b>squaremap</b> : participants cachés sans persistance (un plantage remet tout comme avant) ; un joueur déjà
 *   caché avant la partie le reste.</li>
 *   <li><b>Morts</b> : {@code hidePlayer} pour chaque vivant de la partie (jamais persistant, aucun mode de jeu
 *   changé).</li>
 * </ul>
 * Thread principal uniquement. Rien n'abîme la survie : aucun inventaire, aucune donnée de joueur autre que ces
 * marques, toutes retirables par leurs clés connues même sans partie.yml.
 */
final class Deguisements {

    static final String EQUIPE = "leqg_lg";
    static final NamespacedKey CLE_REPERE = Keys.of("loupgarou");

    private final LeqgPlugin plugin;
    private boolean squaremapAbsent;

    Deguisements(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    // ════════════════════════════════════════════════════════════
    //  Poser
    // ════════════════════════════════════════════════════════════

    /**
     * Cache ce participant (pseudo, point de repérage, carte web, couleur dans la liste) et cache les morts de la
     * partie à ce joueur s'il est vivant (ou le montre aux morts s'il est mort). Note d'abord sur le disque ce qui
     * sera défait (appelant : {@code ecrire()} ensuite). Sans effet si c'est déjà fait.
     */
    void poser(Player p, PartieLG partie) {
        UUID id = p.getUniqueId();
        Habitant h = partie.habitant(id);
        if (h == null || h.parti()) {
            return;
        }
        // équipe : on note l'équipe d'origine une seule fois (avant d'y toucher)
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team origine = main.getEntryTeam(p.getName());
        if (!aDansLeJournal(partie, "equipe", id)) {
            partie.noter("equipe", Map.of("joueur", id.toString(), "nom", p.getName(),
                    "origine", origine == null || EQUIPE.equals(origine.getName()) ? "" : origine.getName()));
        }
        Team t = equipe(main);
        if (!t.hasEntry(p.getName())) {
            t.addEntry(p.getName());
        }
        // barre de repérage
        if (!aDansLeJournal(partie, "repere", id)) {
            partie.noter("repere", Map.of("joueur", id.toString()));
        }
        poserRepere(p);
        // squaremap (sans persistance)
        if (!aDansLeJournal(partie, "squaremap", id)) {
            Boolean avant = squaremapCache(id);
            if (avant != null) {
                partie.noter("squaremap", Map.of("joueur", id.toString(), "cache-avant", String.valueOf(avant)));
            }
        }
        squaremap(id, true);
        visibilite(partie);
    }

    private static boolean aDansLeJournal(PartieLG partie, String type, UUID id) {
        for (Map<String, String> e : partie.journal()) {
            if (type.equals(e.get("type")) && id.toString().equals(e.get("joueur"))) {
                return true;
            }
        }
        return false;
    }

    private static Team equipe(Scoreboard main) {
        Team t = main.getTeam(EQUIPE);
        if (t == null) {
            t = main.registerNewTeam(EQUIPE);
        }
        t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        t.setOption(Team.Option.DEATH_MESSAGE_VISIBILITY, Team.OptionStatus.ALWAYS);
        t.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.ALWAYS);
        t.setAllowFriendlyFire(true);
        t.setCanSeeFriendlyInvisibles(false);
        return t;
    }

    private static void poserRepere(Player p) {
        for (Attribute a : new Attribute[]{Attribute.WAYPOINT_TRANSMIT_RANGE, Attribute.WAYPOINT_RECEIVE_RANGE}) {
            AttributeInstance i = p.getAttribute(a);
            if (i != null && i.getModifier(CLE_REPERE) == null) {
                i.addTransientModifier(new AttributeModifier(CLE_REPERE, -1.0,
                        AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
            }
        }
    }

    /**
     * Qui voit qui : un vivant de la partie ne voit aucun mort de la partie ; un mort voit tout le monde ; les
     * joueurs qui ne participent pas voient tout le monde. Appelé à chaque mort, connexion et fin.
     */
    void visibilite(@Nullable PartieLG partie) {
        for (Player a : Bukkit.getOnlinePlayers()) {
            for (Player b : Bukkit.getOnlinePlayers()) {
                if (a.equals(b)) {
                    continue;
                }
                boolean cacher = partie != null && partie.etat() == PartieLG.Etat.EN_COURS && mortCache(partie, b.getUniqueId())
                        && vivantEnJeu(partie, a.getUniqueId());
                if (cacher && a.canSee(b)) {
                    a.hidePlayer(plugin, b);
                } else if (!cacher && !a.canSee(b)) {
                    a.showPlayer(plugin, b);
                }
            }
        }
    }

    /** Un mort de la partie (même parti avec /lg quitter : il reste invisible et muet pour les vivants). */
    static boolean mortCache(PartieLG partie, UUID id) {
        Habitant h = partie.habitant(id);
        return h != null && !h.vivant();
    }

    static boolean vivantEnJeu(PartieLG partie, UUID id) {
        Habitant h = partie.habitant(id);
        return h != null && h.vivant() && !h.parti();
    }

    /** Le nom dans la liste (Tab) d'un participant pendant la partie (crochet du module survie), null sinon. */
    static @Nullable Component nomDansLaListe(@Nullable PartieLG partie, Player p) {
        if (partie == null || partie.etat() != PartieLG.Etat.EN_COURS) {
            return null;
        }
        Habitant h = partie.habitant(p.getUniqueId());
        if (h == null || h.parti()) {
            return null;
        }
        if (!h.vivant() && h.revele()) {
            return Component.text("☠ ", NamedTextColor.DARK_GRAY).append(Component.text(p.getName(), NamedTextColor.GRAY));
        }
        return Component.text(p.getName());
    }

    // ════════════════════════════════════════════════════════════
    //  Défaire
    // ════════════════════════════════════════════════════════════

    /**
     * Défait tout pour ce joueur (fin de partie, /lg quitter, connexion de qui n'est plus en jeu) : équipe d'origine
     * rendue, modificateur retiré, squaremap rétabli, effets de nuit retirés. Les entrées du journal sont oubliées.
     */
    void defaire(Player p, @Nullable PartieLG partie) {
        UUID id = p.getUniqueId();
        String origine = null;
        Boolean cacheAvant = null;
        if (partie != null) {
            for (Map<String, String> e : partie.journal()) {
                if (!id.toString().equals(e.get("joueur"))) {
                    continue;
                }
                if ("equipe".equals(e.get("type"))) {
                    origine = e.getOrDefault("origine", "");
                } else if ("squaremap".equals(e.get("type"))) {
                    cacheAvant = Boolean.parseBoolean(e.get("cache-avant"));
                }
            }
        }
        nettoyer(p, origine);
        if (partie != null && (cacheAvant == null || !cacheAvant)) {
            squaremap(id, false);
        }
        if (partie != null) {
            partie.oublier("equipe", id);
            partie.oublier("repere", id);
            partie.oublier("squaremap", id);
        }
    }

    /**
     * Nettoyage par les clés connues (même sans journal) : sortie de l'équipe {@code leqg_lg} (vers l'équipe
     * d'origine si on la connaît), modificateur {@code leqg:loupgarou} retiré, vision de nuit du jeu retirée.
     */
    void nettoyer(Player p, @Nullable String origine) {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = main.getTeam(EQUIPE);
        if (t != null && t.hasEntry(p.getName())) {
            t.removeEntry(p.getName());
            if (origine != null && !origine.isEmpty()) {
                Team o = main.getTeam(origine);
                if (o != null && main.getEntryTeam(p.getName()) == null) {
                    o.addEntry(p.getName());
                }
            }
        }
        for (Attribute a : new Attribute[]{Attribute.WAYPOINT_TRANSMIT_RANGE, Attribute.WAYPOINT_RECEIVE_RANGE}) {
            AttributeInstance i = p.getAttribute(a);
            if (i != null && i.getModifier(CLE_REPERE) != null) {
                i.removeModifier(CLE_REPERE);
            }
        }
        retirerVisionDuJeu(p);
    }

    /** L'équipe vide est retirée du tableau principal (fin de partie). */
    void retirerEquipeVide() {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = main.getTeam(EQUIPE);
        if (t != null && t.getEntries().isEmpty()) {
            t.unregister();
        }
    }

    /** La vision de nuit des loups : sans particules ni icône (c'est sa signature) ; une vraie potion est gardée. */
    static void retirerVisionDuJeu(Player p) {
        // seulement la vision que le jeu a donnée (marque sur le joueur) : jamais une vision de survie du joueur
        if (!p.getPersistentDataContainer().has(CLE_VISION)) {
            return;
        }
        p.getPersistentDataContainer().remove(CLE_VISION);
        PotionEffect e = p.getPotionEffect(PotionEffectType.NIGHT_VISION);
        if (e != null && !e.hasParticles() && !e.hasIcon() && !e.isAmbient() && !e.isInfinite()
                && e.getDuration() <= 24_000) {
            p.removePotionEffect(PotionEffectType.NIGHT_VISION);
        }
    }

    /**
     * La vision de nuit d'un loup (sans particules ni icône, jusqu'à {@code ticks}) : seulement s'il n'en a pas déjà
     * une à lui, et marquée sur le joueur pour n'enlever qu'elle.
     */
    static void donnerVisionDuJeu(Player p, int ticks) {
        PotionEffect e = p.getPotionEffect(PotionEffectType.NIGHT_VISION);
        if (e != null && !p.getPersistentDataContainer().has(CLE_VISION)) {
            return; // sa propre vision de nuit (potion, commande) : on n'y touche pas
        }
        p.getPersistentDataContainer().set(CLE_VISION, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, ticks, 0, false, false, false));
    }

    static final NamespacedKey CLE_VISION = Keys.of("lg_vision");

    static boolean aLeRepereCache(Player p) {
        AttributeInstance i = p.getAttribute(Attribute.WAYPOINT_TRANSMIT_RANGE);
        return i != null && i.getModifier(CLE_REPERE) != null;
    }

    // ════════════════════════════════════════════════════════════
    //  squaremap (par réflexion : le plugin est facultatif)
    // ════════════════════════════════════════════════════════════

    private @Nullable Object joueursSquaremap() {
        if (squaremapAbsent || Bukkit.getPluginManager().getPlugin("squaremap") == null) {
            return null;
        }
        try {
            Class<?> prov = Class.forName("xyz.jpenilla.squaremap.api.SquaremapProvider", true,
                    Bukkit.getPluginManager().getPlugin("squaremap").getClass().getClassLoader());
            Object api = prov.getMethod("get").invoke(null);
            return api.getClass().getMethod("playerManager").invoke(api);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            squaremapAbsent = true;
            plugin.getLogger().warning("[loupgarou] squaremap présent mais son API ne répond pas : les joueurs de la"
                    + " partie ne seront pas cachés sur la carte web (" + e + ").");
            return null;
        }
    }

    /** Ce joueur est-il caché sur squaremap ? null si squaremap n'est pas là. */
    @Nullable Boolean squaremapCache(UUID id) {
        Object pm = joueursSquaremap();
        if (pm == null || Bukkit.getPlayer(id) == null) {
            return null;
        }
        try {
            Method m = interfaceMethode(pm, "hidden", UUID.class);
            return (Boolean) m.invoke(pm, id);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Cache (sans persistance) ou montre un joueur sur squaremap. squaremap n'accepte que les joueurs connectés :
     * false si le joueur n'est pas là (à refaire à sa connexion).
     */
    boolean squaremap(UUID id, boolean cacher) {
        Object pm = joueursSquaremap();
        if (pm == null) {
            return true;
        }
        if (Bukkit.getPlayer(id) == null) {
            return false;
        }
        try {
            Method m = interfaceMethode(pm, cacher ? "hide" : "show", UUID.class, boolean.class);
            m.invoke(pm, id, false);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Throwable c = e instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null
                    ? ite.getCause() : e;
            plugin.getLogger().warning("[loupgarou] squaremap : " + (cacher ? "cacher" : "montrer") + " " + id
                    + " impossible (" + c + ").");
            return false;
        }
    }

    /** La méthode publique de l'interface (l'objet est une classe interne de squaremap). */
    private static Method interfaceMethode(Object o, String nom, Class<?>... types) throws NoSuchMethodException {
        for (Class<?> c : o.getClass().getInterfaces()) {
            try {
                return c.getMethod(nom, types);
            } catch (NoSuchMethodException ignored) {
                // interface suivante
            }
        }
        return o.getClass().getMethod(nom, types);
    }

    /** Pour leqg diag. */
    String etatSquaremap() {
        if (Bukkit.getPluginManager().getPlugin("squaremap") == null) {
            return "squaremap absent";
        }
        return joueursSquaremap() == null ? "squaremap : API injoignable" : "squaremap : joueurs de la partie cachés";
    }
}
