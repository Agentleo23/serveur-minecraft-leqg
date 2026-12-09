package mjtest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.leqg.core.espace.PassageHooks;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Statistic;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Boat;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Vector;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Plugin de TEST du banc des mini-jeux (jamais en production). Écrit à part du code de LEQG, exprès : ses relevés
 * servent d'oracle indépendant.
 * <ul>
 *   <li>{@code mjtest remplir <joueur>} : un état de survie riche (armure enchantée et ornée, boîte de Shulker et
 *       sac remplis, livre écrit, potions, bannière, carte, feux d'artifice, objet renommé avec modificateurs,
 *       élytres abîmées, coffre de l'Ender, effets dont un infini, expérience, vie, faim, statistiques, étiquettes,
 *       attribut de base, dernier lieu de mort, point de réapparition) ;</li>
 *   <li>{@code mjtest etat <joueur> <fichier>} : relevé JSON de l'état du joueur (API Bukkit), écrit dans
 *       plugins/MiniJeuxTest/&lt;fichier&gt;.json ;</li>
 *   <li>{@code mjtest halte <ETAPE|off> [n]} : arrêt brutal de la JVM (Runtime.halt, comme kill -9) quand un passage
 *       atteint cette étape pour la n-ième fois ;</li>
 *   <li>{@code mjtest perle|monture|bateau|laisse|feu|degats|planer|chute|lit <joueur>} : les situations qui doivent
 *       empêcher un départ.</li>
 * </ul>
 */
public final class MiniJeuxTest extends JavaPlugin implements PassageHooks {

    private volatile PassageHooks.Etape halte;
    private final AtomicInteger restant = new AtomicInteger();

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        registerCommand("mjtest", (BasicCommand) this::cmd);
        Bukkit.getServicesManager().register(PassageHooks.class, this, this, ServicePriority.Normal);
    }

    @Override
    public void etape(Player player, Etape etape) {
        getLogger().info("ETAPE " + etape + " " + player.getName());
        if (etape == halte && restant.decrementAndGet() <= 0) {
            getLogger().warning("HALTE " + etape + " : arrêt brutal de la JVM (comme kill -9)");
            System.out.flush();
            Runtime.getRuntime().halt(137);
        }
    }

    private void cmd(CommandSourceStack src, String[] args) {
        CommandSender s = src.getSender();
        if (args.length == 0) {
            s.sendMessage("mjtest remplir|etat|halte|perle|monture|bateau|laisse|feu|degats|planer|chute|lit");
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("halte")) {
            if (args.length < 2 || args[1].equalsIgnoreCase("off")) {
                halte = null;
                s.sendMessage("halte off");
                return;
            }
            halte = PassageHooks.Etape.valueOf(args[1].toUpperCase(Locale.ROOT));
            restant.set(args.length >= 3 ? Integer.parseInt(args[2]) : 1);
            s.sendMessage("halte " + halte + " x" + restant.get());
            return;
        }
        if (sub.equals("memoire")) {
            // mjtest memoire (banc du Manhunt) : la mémoire utilisée après un ramasse-miettes, et les chunks chargés
            System.gc();
            Runtime rt = Runtime.getRuntime();
            long mo = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
            int chunks = 0;
            for (org.bukkit.World w : org.bukkit.Bukkit.getWorlds()) {
                chunks += w.getLoadedChunks().length;
            }
            s.sendMessage("memoire " + mo + " Mo, " + chunks + " chunks, max " + rt.maxMemory() / (1024 * 1024) + " Mo");
            return;
        }
        if (sub.equals("mondes")) {
            // mjtest mondes : les mondes chargés (sceptique 2.4.1 : l'arène est-elle bien déchargée après la partie ?)
            List<String> noms = new java.util.ArrayList<>();
            for (var w : Bukkit.getWorlds()) {
                noms.add(w.getKey().asString() + "(" + w.getLoadedChunks().length + " chunks)");
            }
            s.sendMessage("mondes " + String.join(" ", noms));
            return;
        }
        if (sub.equals("temps")) {
            // mjtest temps : l'heure de chaque monde chargé (sceptique 2.18.0 : un monde des mini-jeux ne doit jamais
            // changer l'heure de la survie, en 26.3 les mondes partagent des horloges)
            List<String> noms = new java.util.ArrayList<>();
            for (var w : Bukkit.getWorlds()) {
                String t;
                try {
                    t = w.getTime() + "/" + w.getFullTime();
                } catch (RuntimeException e) {
                    t = "sans-horloge";
                }
                noms.add(w.getKey().asString() + "=" + t);
            }
            s.sendMessage("temps " + String.join(" ", noms));
            return;
        }
        if (sub.equals("figer")) {
            // mjtest figer <secondes> : bloque le thread principal (banc Discord D4 : serveur « figé »), au tick suivant
            int sec = args.length >= 2 ? Integer.parseInt(args[1]) : 40;
            Bukkit.getScheduler().runTask(this, () -> {
                try {
                    Thread.sleep(sec * 1000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            s.sendMessage("figer " + sec);
            return;
        }
        if (sub.equals("memoire")) {
            // mjtest memoire : le tas Java utilisé après un ramasse-miettes (Mo), et le maximum (sceptique 2.4.1)
            Runtime rt = Runtime.getRuntime();
            System.gc();
            s.sendMessage("memoire " + (rt.totalMemory() - rt.freeMemory()) / 1_048_576 + " " + rt.maxMemory() / 1_048_576);
            return;
        }
        Player p = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
        if (p == null) {
            s.sendMessage("joueur introuvable");
            return;
        }
        try {
            switch (sub) {
                case "remplir" -> remplir(p, s);
                case "stat" -> {
                    // mjtest stat <joueur> <STATISTIC> <n> [sous-type] : ajoute n à une statistique de Minecraft
                    // (banc Discord D8 : morts « aux mini-jeux » et en survie, sans dépendre d'un vrai combat)
                    org.bukkit.Statistic st = org.bukkit.Statistic.valueOf(args[2].toUpperCase(Locale.ROOT));
                    int n = Integer.parseInt(args[3]);
                    if (args.length >= 5 && st.getType() == org.bukkit.Statistic.Type.ENTITY) {
                        p.incrementStatistic(st, org.bukkit.entity.EntityType.valueOf(args[4].toUpperCase(Locale.ROOT)), n);
                    } else if (args.length >= 5) {
                        p.incrementStatistic(st, org.bukkit.Material.valueOf(args[4].toUpperCase(Locale.ROOT)), n);
                    } else {
                        p.incrementStatistic(st, n);
                    }
                    s.sendMessage("stat " + st + " = " + (args.length >= 5 ? "?" : p.getStatistic(st)) + " (" + p.getWorld().getName() + ")");
                }
                case "textures" -> {
                    // mjtest textures <joueur> <base64|aucune> : pose (ou retire) la propriété « textures » du profil,
                    // comme SkinsRestorer (banc du skin, 2.5.2 : un bot hors ligne n'a pas de textures)
                    com.destroystokyo.paper.profile.PlayerProfile pr = p.getPlayerProfile();
                    if (args[2].equalsIgnoreCase("aucune")) {
                        pr.removeProperty("textures");
                    } else {
                        pr.setProperty(new com.destroystokyo.paper.profile.ProfileProperty("textures", args[2]));
                    }
                    p.setPlayerProfile(pr);
                    boolean a = false;
                    for (var x : p.getPlayerProfile().getProperties()) {
                        a |= x.getName().equals("textures");
                    }
                    s.sendMessage("textures " + (a ? "posees" : "absentes"));
                }
                case "etat" -> {
                    String name = args.length >= 3 ? args[2] : "etat";
                    File f = new File(getDataFolder(), name + ".json");
                    Files.writeString(f.toPath(), new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                            .toJson(etat(p)), StandardCharsets.UTF_8);
                    s.sendMessage("etat ecrit " + f.getAbsolutePath());
                }
                case "comparer" -> {
                    // mjtest comparer <joueur> <relevéA> <relevéB> : objets comparés pour ce qu'ils sont (ItemStack.equals)
                    s.sendMessage(comparer(args[2], args[3]));
                }
                case "perle" -> {
                    p.launchProjectile(EnderPearl.class, new Vector(0, 1.5, 0));
                    s.sendMessage("perle lancee");
                }
                case "monture" -> {
                    Horse h = p.getWorld().spawn(p.getLocation(), Horse.class, x -> {
                        x.setTamed(true);
                        x.setAdult();
                    });
                    h.addPassenger(p);
                    s.sendMessage("monture " + p.isInsideVehicle());
                }
                case "bateau" -> {
                    Boat b = (Boat) p.getWorld().spawnEntity(p.getLocation(), EntityType.OAK_BOAT);
                    b.addPassenger(p);
                    s.sendMessage("bateau " + p.isInsideVehicle());
                }
                case "descendre" -> {
                    var v = p.getVehicle();
                    p.leaveVehicle();
                    if (v != null) {
                        v.remove();
                    }
                    s.sendMessage("descendu");
                }
                case "laisse" -> {
                    Pig pig = p.getWorld().spawn(p.getLocation().add(1.5, 0, 0), Pig.class);
                    s.sendMessage("laisse " + pig.setLeashHolder(p));
                }
                case "feu" -> {
                    p.setFireTicks(200);
                    s.sendMessage("feu " + p.getFireTicks());
                }
                case "eteindre" -> {
                    p.setFireTicks(0);
                    s.sendMessage("eteint");
                }
                case "degats" -> {
                    p.damage(1.0);
                    s.sendMessage("degats " + p.getHealth());
                }
                case "planer" -> {
                    p.getInventory().setChestplate(ItemStack.of(Material.ELYTRA));
                    p.teleport(p.getLocation().add(0, 30, 0));
                    p.setGliding(true);
                    s.sendMessage("planer " + p.isGliding());
                }
                case "chute" -> {
                    p.teleport(p.getLocation().add(0, 25, 0));
                    s.sendMessage("chute");
                }
                case "lit" -> {
                    Location l = p.getLocation();
                    Block foot = l.getBlock();
                    foot.setType(Material.RED_BED);
                    p.getWorld().setTime(18000);
                    s.sendMessage("lit " + p.sleep(foot.getLocation(), true) + " " + p.isSleeping());
                }
                case "reveil" -> {
                    p.wakeup(false);
                    s.sendMessage("reveil");
                }
                case "heure" -> {
                    // mjtest heure <joueur> <ticks|reset> : l'heure vue par ce joueur seulement (captures du vrai client ;
                    // en 26.3, « time set » règle l'horloge minecraft:overworld, pas celle d'une arène)
                    if (args.length < 3 || args[2].equalsIgnoreCase("reset")) {
                        p.resetPlayerTime();
                    } else {
                        p.setPlayerTime(Long.parseLong(args[2]), false);
                    }
                    s.sendMessage("heure " + p.getPlayerTime());
                }
                case "bloc" -> {
                    // mjtest bloc <joueur> <x> <y> <z> : le bloc (avec son état) à cette position du monde du joueur
                    Block b = p.getWorld().getBlockAt(Integer.parseInt(args[2]), Integer.parseInt(args[3]),
                            Integer.parseInt(args[4]));
                    s.sendMessage("bloc " + b.getBlockData().getAsString());
                }
                case "tableau" -> {
                    // mjtest tableau <joueur> : les lignes du tableau de droite de ce joueur (les bots ne le lisent pas)
                    var sb = p.getScoreboard();
                    var o = sb.getObjective(org.bukkit.scoreboard.DisplaySlot.SIDEBAR);
                    StringBuilder b = new StringBuilder("tableau");
                    if (o != null) {
                        java.util.List<org.bukkit.scoreboard.Score> lignes = new java.util.ArrayList<>();
                        for (String e : sb.getEntries()) {
                            var sc = o.getScore(e);
                            if (sc.isScoreSet()) {
                                lignes.add(sc);
                            }
                        }
                        lignes.sort((x, y) -> Integer.compare(y.getScore(), x.getScore()));
                        for (var sc : lignes) {
                            var nom = sc.customName();
                            b.append(" | ").append(nom == null ? sc.getEntry() : net.kyori.adventure.text.serializer.plain
                                    .PlainTextComponentSerializer.plainText().serialize(nom));
                        }
                    }
                    s.sendMessage(b.toString());
                }
                case "infos" -> {
                    // mjtest infos <joueur> : ce que le relevé ne voit pas (sceptique 2.3.0) : heure propre au joueur,
                    // barres de boss, vol, tableau, météo et bordure propres, objets au sol et perles près de lui
                    try {
                    int barres = 0;
                    for (var ignored : p.activeBossBars()) {
                        barres++;
                    }
                    int sol = 0;
                    for (var e : p.getNearbyEntities(16, 16, 16)) {
                        if (e instanceof org.bukkit.entity.Item) {
                            sol++;
                        }
                    }
                    s.sendMessage("infos temps=" + (p.isPlayerTimeRelative() ? "relatif" : "fige") + "/" + p.getPlayerTimeOffset()
                            + " barres=" + barres + " vol=" + p.getAllowFlight() + "/" + p.isFlying()
                            + " mode=" + p.getGameMode().name()
                            + " tableau=" + (p.getScoreboard() == Bukkit.getScoreboardManager().getMainScoreboard() ? "principal" : "autre")
                            + " meteo=" + (p.getPlayerWeather() == null ? "monde" : p.getPlayerWeather().name())
                            + " bordure=" + (p.getWorldBorder() == null ? "monde" : "perso")
                            + " sol=" + sol + " perles=" + p.getEnderPearls().size()
                            + " grille=" + grille(p)
                            + " curseur=" + (p.getItemOnCursor().isEmpty() ? "vide" : p.getItemOnCursor().getType().name())
                            + " nomsbarres=" + nomsBarres(p));
                    } catch (Throwable t) {
                        s.sendMessage("infos ERREUR " + t);
                        getLogger().log(java.util.logging.Level.WARNING, "infos", t);
                    }
                }
                case "entites" -> {
                    // mjtest entites <joueur> : les entités (hors joueurs) du monde du joueur, par type
                    Map<String, Integer> n = new TreeMap<>();
                    for (var e : p.getWorld().getEntities()) {
                        if (!(e instanceof Player)) {
                            n.merge(e.getType().name().toLowerCase(Locale.ROOT)
                                    + (e instanceof org.bukkit.entity.Mob mob && !mob.hasAI() ? "(sans IA)" : ""), 1, Integer::sum);
                        }
                    }
                    s.sendMessage("entites " + n);
                }
                case "sac" -> {
                    // mjtest sac <joueur> (banc du Manhunt) : chaque objet de l'inventaire, « sac type*n[clé,clé] ; … »
                    // (les clés du plugin dans les données de l'objet : la boussole du chasseur est marquée)
                    List<String> out = new java.util.ArrayList<>();
                    for (var it : p.getInventory().getContents()) {
                        if (it == null || it.getType().isAir()) {
                            continue;
                        }
                        List<String> cles = new java.util.ArrayList<>();
                        for (var k : it.getPersistentDataContainer().getKeys()) {
                            cles.add(k.getKey());
                        }
                        out.add(it.getType().name().toLowerCase(Locale.ROOT) + "*" + it.getAmount() + cles);
                    }
                    s.sendMessage("sac " + String.join(" ; ", out));
                }
                case "objets" -> {
                    // mjtest objets <joueur> : chaque objet au sol du monde du joueur : type, nombre, position (arrondie
                    // au dixième), sur une ligne « objets type*n@x,y,z ; … » (sceptique 2.4.1 : générateurs)
                    List<String> out = new java.util.ArrayList<>();
                    for (var e : p.getWorld().getEntitiesByClass(org.bukkit.entity.Item.class)) {
                        var l = e.getLocation();
                        out.add(e.getItemStack().getType().name().toLowerCase(Locale.ROOT) + "*" + e.getItemStack().getAmount()
                                + "@" + Math.round(l.getX() * 10) / 10.0 + "," + Math.round(l.getY() * 10) / 10.0 + ","
                                + Math.round(l.getZ() * 10) / 10.0);
                    }
                    s.sendMessage("objets " + String.join(" ; ", out));
                }
                case "couleur" -> {
                    // mjtest couleur <joueur> <oui|non> (banc du Block Party) : lit la couleur demandée (le bloc dans la
                    // barre d'objets) et téléporte le joueur sur le carré le plus proche de cette couleur (oui) ou d'une
                    // autre (non), sous ses pieds ; « couleur aucune » quand la musique joue encore
                    Material m = null;
                    for (int i = 0; i < 9; i++) {
                        var it = p.getInventory().getItem(i);
                        if (it != null && it.getType().isBlock()) {
                            m = it.getType();
                            break;
                        }
                    }
                    if (m == null) {
                        s.sendMessage("couleur aucune");
                        return;
                    }
                    boolean oui = args.length < 3 || !args[2].equalsIgnoreCase("non");
                    int y = p.getLocation().getBlockY() - 1;
                    int px = p.getLocation().getBlockX();
                    int pz = p.getLocation().getBlockZ();
                    Block best = null;
                    double bd = Double.MAX_VALUE;
                    for (int dx = -14; dx <= 14; dx++) {
                        for (int dz = -14; dz <= 14; dz++) {
                            Block b = p.getWorld().getBlockAt(px + dx, y, pz + dz);
                            Material t = b.getType();
                            boolean ok = oui ? t == m : !t.isAir() && t != m && b.getRelative(0, 1, 0).getType().isAir();
                            double d = dx * dx + dz * dz;
                            if (ok && d < bd) {
                                bd = d;
                                best = b;
                            }
                        }
                    }
                    if (best == null) {
                        s.sendMessage("couleur " + m.name().toLowerCase(Locale.ROOT) + " introuvable");
                        return;
                    }
                    var l = p.getLocation();
                    p.teleport(new org.bukkit.Location(p.getWorld(), best.getX() + 0.5, y + 1, best.getZ() + 0.5, l.getYaw(), l.getPitch()));
                    s.sendMessage("couleur " + m.name().toLowerCase(Locale.ROOT) + " " + best.getX() + "," + best.getZ());
                }
                case "coffres" -> {
                    // mjtest coffres <joueur> <rayon> (banc du Sky Wars) : chaque coffre à moins de <rayon> blocs (à
                    // l'horizontale, 12 en hauteur) du joueur : « coffres x,y,z=type*n+type*n ; … » (vide : « x,y,z=- »)
                    int r = args.length > 2 ? Integer.parseInt(args[2]) : 12;
                    List<String> out = new ArrayList<>();
                    var l = p.getLocation();
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            for (int dy = -12; dy <= 12; dy++) {
                                Block b = p.getWorld().getBlockAt(l.getBlockX() + dx, l.getBlockY() + dy, l.getBlockZ() + dz);
                                if (b.getType() != Material.CHEST || !(b.getState(false) instanceof org.bukkit.block.Chest c)) {
                                    continue;
                                }
                                List<String> it = new ArrayList<>();
                                for (ItemStack x : c.getBlockInventory().getContents()) {
                                    if (x != null && !x.isEmpty()) {
                                        it.add(x.getType().name().toLowerCase(Locale.ROOT) + "*" + x.getAmount());
                                    }
                                }
                                out.add(b.getX() + "," + b.getY() + "," + b.getZ() + "=" + (it.isEmpty() ? "-" : String.join("+", it)));
                            }
                        }
                    }
                    s.sendMessage("coffres " + String.join(" ; ", out));
                }
                case "autour" -> {
                    // mjtest autour <joueur> <rayon> (banc du Sky Wars) : les blocs non vides dans un cube autour des
                    // pieds du joueur, comptés par type : « autour type=n … »
                    int r = args.length > 2 ? Integer.parseInt(args[2]) : 2;
                    Map<String, Integer> n = new TreeMap<>();
                    var l = p.getLocation();
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            for (int dy = -1; dy <= r + 1; dy++) {
                                Material m = p.getWorld().getBlockAt(l.getBlockX() + dx, l.getBlockY() + dy, l.getBlockZ() + dz).getType();
                                if (!m.isAir()) {
                                    n.merge(m.name().toLowerCase(Locale.ROOT), 1, Integer::sum);
                                }
                            }
                        }
                    }
                    s.sendMessage("autour " + n);
                }
                case "cachette" -> {
                    // mjtest cachette <joueur> (captures du Cache-cache) : le bloc du déguisement (case 9 de la barre)
                    // le plus proche dans le décor, avec une case libre à côté (vide, tête libre, vrai sol) : le
                    // joueur y est posé, comme un cacheur qui se fond parmi les objets pareils
                    var it = p.getInventory().getItem(8);
                    if (it == null || it.isEmpty()) {
                        s.sendMessage("cachette aucun déguisement");
                        return;
                    }
                    Material m = it.getType();
                    var l = p.getLocation();
                    Block best = null;
                    double bd = Double.MAX_VALUE;
                    for (int dx = -40; dx <= 40; dx++) {
                        for (int dz = -40; dz <= 40; dz++) {
                            for (int dy = -8; dy <= 8; dy++) {
                                Block b = p.getWorld().getBlockAt(l.getBlockX() + dx, l.getBlockY() + dy, l.getBlockZ() + dz);
                                if (b.getType() != m) {
                                    continue;
                                }
                                for (var f : new org.bukkit.block.BlockFace[]{org.bukkit.block.BlockFace.NORTH,
                                        org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.EAST,
                                        org.bukkit.block.BlockFace.WEST}) {
                                    Block c = b.getRelative(f);
                                    if (c.isEmpty() && c.getRelative(0, 1, 0).isEmpty()
                                            && c.getRelative(0, -1, 0).getType().isSolid()
                                            && !c.getRelative(0, -1, 0).isPassable()) {
                                        double d = dx * dx + dz * dz + dy * dy * 4;
                                        if (d > 9 && d < bd) {
                                            bd = d;
                                            best = c;
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (best == null) {
                        s.sendMessage("cachette " + m.name().toLowerCase(Locale.ROOT) + " introuvable");
                        return;
                    }
                    p.teleport(new org.bukkit.Location(p.getWorld(), best.getX() + 0.5, best.getY(), best.getZ() + 0.5,
                            l.getYaw(), l.getPitch()));
                    s.sendMessage("cachette " + m.name().toLowerCase(Locale.ROOT) + " " + best.getX() + "," + best.getY()
                            + "," + best.getZ());
                }
                case "dessine" -> {
                    // mjtest dessine <joueur> [peindre <ms> [gomme]] (banc du Dessine et devine) : l'état de la partie
                    // du monde du joueur (phase, dessinateur, mot, trouveurs, cases peintes, points) ; « peindre » : le
                    // dessinateur garde le clic droit (le pinceau suit son regard)
                    Object partie = partieDe(p.getWorld());
                    if (partie == null) {
                        s.sendMessage("dessine pas de partie");
                        return;
                    }
                    fr.leqg.minijeux.jeu.Partie pa = (fr.leqg.minijeux.jeu.Partie) partie;
                    if (args.length >= 4 && args[2].equals("peindre")) {
                        boolean ok = fr.leqg.minijeux.jeux.dessine.PorteDessine.pinceau(pa, Long.parseLong(args[3]),
                                args.length >= 5 && args[4].equals("gomme"));
                        s.sendMessage("dessine peindre " + ok);
                        return;
                    }
                    s.sendMessage("dessine " + fr.leqg.minijeux.jeux.dessine.PorteDessine.etat(pa));
                }
                case "mur" -> {
                    // mjtest mur <joueur> (banc du Mur) : l'état de la partie du monde du joueur, avec l'écart du
                    // joueur à chaque mur (positif : le mur est encore devant lui)
                    Object partie = partieDe(p.getWorld());
                    if (partie == null) {
                        s.sendMessage("mur pas de partie");
                        return;
                    }
                    s.sendMessage("mur " + fr.leqg.minijeux.jeux.lemur.PorteLeMur.etat(
                            (fr.leqg.minijeux.jeu.Partie) partie, p));
                }
                case "parkour" -> {
                    // mjtest parkour <joueur> [cibles] (banc du Parkour et Dropper) : l'état de la partie et du joueur,
                    // ou les points de sauvegarde (Parkour) / l'eau de chaque puits (Dropper)
                    Object partie = partieDe(p.getWorld());
                    if (partie == null) {
                        s.sendMessage("parkour pas de partie");
                        return;
                    }
                    fr.leqg.minijeux.jeu.Partie pa = (fr.leqg.minijeux.jeu.Partie) partie;
                    if (args.length >= 3 && args[2].equals("cibles")) {
                        s.sendMessage("cibles " + fr.leqg.minijeux.jeux.parkour.PorteParkour.cibles(pa));
                        return;
                    }
                    s.sendMessage("parkour " + fr.leqg.minijeux.jeux.parkour.PorteParkour.etat(pa, p));
                }
                case "manhunt" -> {
                    // mjtest manhunt <joueur> [dragon|portail nether|portail end|mondes] (banc du Manhunt) : l'état de la
                    // partie et du joueur ; tuer le dragon de l'End de la partie (un vrai coup du joueur, si le dragon
                    // est là) ; poser un vrai portail sur le joueur ; les mondes de la partie
                    Object partie = partieDe(p.getWorld());
                    if (partie == null) {
                        s.sendMessage("manhunt pas de partie");
                        return;
                    }
                    fr.leqg.minijeux.jeu.Partie pa = (fr.leqg.minijeux.jeu.Partie) partie;
                    if (args.length >= 3 && args[2].equals("mondes")) {
                        StringBuilder sb = new StringBuilder("mondes");
                        for (org.bukkit.World w : pa.mondes()) {
                            sb.append(' ').append(w.getName()).append(':').append(w.getEnvironment());
                        }
                        s.sendMessage(sb.toString());
                        return;
                    }
                    if (args.length >= 3 && args[2].equals("dragon")) {
                        org.bukkit.World end = null;
                        for (org.bukkit.World w : pa.mondes()) {
                            if (w.getEnvironment() == org.bukkit.World.Environment.THE_END) {
                                end = w;
                            }
                        }
                        org.bukkit.entity.EnderDragon d = null;
                        if (end != null) {
                            end.getChunkAt(0, 0).load(true);
                            var bat = end.getEnderDragonBattle();
                            d = bat == null ? null : bat.getEnderDragon();
                            if (d == null) {
                                for (org.bukkit.entity.EnderDragon x : end.getEntitiesByClass(org.bukkit.entity.EnderDragon.class)) {
                                    d = x;
                                }
                            }
                        }
                        if (d != null && p.getWorld().equals(end)) {
                            d.damage(100_000, p);
                            if (!d.isDead()) {
                                d.setHealth(0);
                            }
                            s.sendMessage("dragon tue");
                        } else {
                            s.sendMessage("dragon simule " + fr.leqg.minijeux.jeux.manhunt.PorteManhunt.dragonTue(pa, p)
                                    + " (present=" + (d != null) + ")");
                        }
                        return;
                    }
                    if (args.length >= 4 && args[2].equals("avancer")) {
                        s.sendMessage("avance " + fr.leqg.minijeux.jeux.manhunt.PorteManhunt.avancer(pa,
                                Integer.parseInt(args[3])));
                        return;
                    }
                    if (args.length >= 4 && args[2].equals("portail")) {
                        org.bukkit.Location l = p.getLocation().getBlock().getLocation();
                        if (args[3].equals("end")) {
                            l.getBlock().setType(Material.END_PORTAL, false);
                            s.sendMessage("portail end pose " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ());
                            return;
                        }
                        // un cadre d'obsidienne 4×5 juste à côté, rempli de portail, puis le joueur dedans
                        int x0 = l.getBlockX() + 2;
                        int y0 = l.getBlockY();
                        int z0 = l.getBlockZ();
                        org.bukkit.World w = p.getWorld();
                        for (int dx = 0; dx < 4; dx++) {
                            for (int dy = 0; dy < 5; dy++) {
                                boolean bord = dx == 0 || dx == 3 || dy == 0 || dy == 4;
                                w.getBlockAt(x0 + dx, y0 - 1 + dy, z0).setType(bord ? Material.OBSIDIAN : Material.AIR, false);
                            }
                        }
                        for (int dx = 1; dx <= 2; dx++) {
                            for (int dy = 1; dy <= 3; dy++) {
                                org.bukkit.block.Block b = w.getBlockAt(x0 + dx, y0 - 1 + dy, z0);
                                b.setType(Material.NETHER_PORTAL, false);
                                var data = (org.bukkit.block.data.Orientable) b.getBlockData();
                                data.setAxis(org.bukkit.Axis.X);
                                b.setBlockData(data, false);
                            }
                        }
                        p.teleport(new org.bukkit.Location(w, x0 + 1.5, y0, z0 + 0.5));
                        s.sendMessage("portail nether pose " + (x0 + 1) + " " + y0 + " " + z0);
                        return;
                    }
                    s.sendMessage("manhunt " + fr.leqg.minijeux.jeux.manhunt.PorteManhunt.etat(pa, p));
                }
                default -> s.sendMessage("inconnu : " + sub);
            }
        } catch (Exception e) {
            s.sendMessage("erreur : " + e);
            getLogger().log(java.util.logging.Level.WARNING, "mjtest", e);
        }
    }

    /** La partie de mini-jeu de ce monde (module des mini-jeux de LEQG, par réflexion), ou null. */
    private static Object partieDe(org.bukkit.World w) throws Exception {
        var leqg = Bukkit.getPluginManager().getPlugin("LEQG");
        if (leqg == null) {
            return null;
        }
        Object module = leqg.getClass().getMethod("miniJeux").invoke(leqg);
        var m = module.getClass().getDeclaredMethod("partieDuMonde", org.bukkit.World.class);
        m.setAccessible(true);
        return m.invoke(module, w);
    }

    /** Le nombre d'objets dans la grille d'artisanat 2×2 de l'inventaire du joueur (cases 1 à 4 de son menu). */
    private static String nomsBarres(Player p) {
        StringBuilder b = new StringBuilder();
        for (var x : p.activeBossBars()) {
            b.append('[').append(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                    .serialize(x.name()).replace(' ', '_')).append(']');
        }
        return b.toString();
    }

    private static int grille(Player p) {
        int n = 0;
        var menu = p.getOpenInventory();
        if (menu.getTopInventory().getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) {
            for (int i = 1; i <= 4; i++) {
                ItemStack it = menu.getTopInventory().getItem(i);
                if (it != null && !it.isEmpty()) {
                    n += it.getAmount();
                }
            }
        }
        return n;
    }

    /** Un état de survie riche, posé par des commandes vanilla (composants d'objets de 26.3) et l'API. */
    private void remplir(Player p, CommandSender s) {
        String n = p.getName();
        p.getInventory().clear();
        p.getEnderChest().clear();
        List<String> cmds = List.of(
                "item replace entity " + n + " armor.head with minecraft:turtle_helmet[enchantments={respiration:3},damage=12]",
                "item replace entity " + n + " armor.chest with minecraft:diamond_chestplate[enchantments={protection:4,unbreaking:3},trim={material:\"minecraft:gold\",pattern:\"minecraft:coast\"}]",
                "item replace entity " + n + " armor.legs with minecraft:iron_leggings[custom_name='\"Jambières de test\"']",
                "item replace entity " + n + " armor.feet with minecraft:netherite_boots[enchantments={feather_falling:4}]",
                "item replace entity " + n + " weapon.offhand with minecraft:shield[banner_patterns=[{pattern:\"minecraft:stripe_top\",color:\"red\"}],base_color=\"white\"]",
                "item replace entity " + n + " hotbar.0 with minecraft:netherite_sword[enchantments={sharpness:5,looting:3},custom_name='\"Épée de Léo\"',damage=50]",
                "item replace entity " + n + " hotbar.1 with minecraft:shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond\",count:64}},{slot:26,item:{id:\"minecraft:golden_apple\",count:3}}]]",
                "item replace entity " + n + " hotbar.2 with minecraft:bundle[bundle_contents=[{id:\"minecraft:apple\",count:3},{id:\"minecraft:arrow\",count:10}]]",
                "item replace entity " + n + " hotbar.3 with minecraft:written_book[written_book_content={title:\"Carnet\",author:\"Léo\",pages:[\"Page une, accentuée : é à ç\",\"Page deux\"]}]",
                "item replace entity " + n + " hotbar.4 with minecraft:potion[potion_contents={potion:\"minecraft:strong_healing\"}] 2",
                "item replace entity " + n + " hotbar.5 with minecraft:white_banner[banner_patterns=[{pattern:\"minecraft:creeper\",color:\"green\"}]]",
                "item replace entity " + n + " hotbar.6 with minecraft:firework_rocket[fireworks={flight_duration:2,explosions:[{shape:\"star\",colors:[I;16711680]}]}] 16",
                "item replace entity " + n + " hotbar.7 with minecraft:stick[custom_name='\"Bâton magique\"',attribute_modifiers=[{type:\"minecraft:attack_damage\",amount:5,operation:\"add_value\",id:\"mjtest:baton\",slot:\"mainhand\"}]]",
                "item replace entity " + n + " hotbar.8 with minecraft:cooked_beef 37",
                "item replace entity " + n + " inventory.0 with minecraft:elytra[damage=300]",
                "item replace entity " + n + " inventory.1 with minecraft:filled_map[map_id=0]",
                "item replace entity " + n + " inventory.2 with minecraft:player_head",
                "item replace entity " + n + " inventory.3 with minecraft:enchanted_book[stored_enchantments={mending:1}]",
                "item replace entity " + n + " inventory.4 with minecraft:oak_log 64",
                "item replace entity " + n + " inventory.26 with minecraft:torch 63",
                "item replace entity " + n + " enderchest.0 with minecraft:diamond_block 64",
                "item replace entity " + n + " enderchest.13 with minecraft:totem_of_undying",
                "item replace entity " + n + " enderchest.26 with minecraft:emerald 12",
                "effect give " + n + " minecraft:night_vision infinite 0 true",
                "effect give " + n + " minecraft:speed 900 1",
                "effect give " + n + " minecraft:speed 300 2",
                "xp set " + n + " 37 levels",
                "xp add " + n + " 55 points",
                "tag " + n + " add mjtest_tag",
                "attribute " + n + " minecraft:max_health base set 24",
                "spawnpoint " + n + " " + p.getLocation().getBlockX() + " " + p.getLocation().getBlockY() + " "
                        + p.getLocation().getBlockZ());
        for (String c : cmds) {
            boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c);
            if (!ok) {
                s.sendMessage("commande refusée : " + c);
            }
        }
        p.getInventory().setHeldItemSlot(3);
        p.setHealth(13.5);
        p.setFoodLevel(15);
        p.setSaturation(2.5f);
        p.setExhaustion(1.25f);
        p.setStatistic(Statistic.TIME_SINCE_REST, 70_000);
        p.setStatistic(Statistic.PLAY_ONE_MINUTE, 123_456);
        p.setStatistic(Statistic.JUMP, 4242);
        p.setLastDeathLocation(p.getLocation().clone().add(-30, 0, 12));
        p.setWardenWarningLevel(2);
        p.setEnchantmentSeed(-424242);
        s.sendMessage("rempli " + n);
    }

    /** Les cases d'inventaire et de coffre de l'Ender qui diffèrent entre deux relevés (vide : identiques). */
    private String comparer(String a, String b) throws java.io.IOException {
        com.google.gson.JsonObject x = com.google.gson.JsonParser.parseString(Files.readString(new File(getDataFolder(),
                a + ".json").toPath())).getAsJsonObject();
        com.google.gson.JsonObject y = com.google.gson.JsonParser.parseString(Files.readString(new File(getDataFolder(),
                b + ".json").toPath())).getAsJsonObject();
        List<String> diffs = new ArrayList<>();
        for (String part : List.of("inventaire", "ender")) {
            JsonArray ax = x.getAsJsonArray(part);
            JsonArray ay = y.getAsJsonArray(part);
            for (int i = 0; i < Math.max(ax.size(), ay.size()); i++) {
                ItemStack ix = i < ax.size() ? item(ax.get(i).getAsString()) : ItemStack.empty();
                ItemStack iy = i < ay.size() ? item(ay.get(i).getAsString()) : ItemStack.empty();
                if (!ix.equals(iy)) {
                    diffs.add(part + "[" + i + "] " + ix.getType() + "x" + ix.getAmount() + " -> " + iy.getType() + "x"
                            + iy.getAmount());
                }
            }
        }
        return diffs.isEmpty() ? "objets identiques" : "objets differents : " + String.join(" ; ", diffs);
    }

    private static ItemStack item(String b64) {
        return b64.isEmpty() ? ItemStack.empty() : ItemStack.deserializeBytes(Base64.getDecoder().decode(b64));
    }

    /** Relevé JSON indépendant de LEQG. */
    private JsonObject etat(Player p) {
        JsonObject o = new JsonObject();
        Location l = p.getLocation();
        o.addProperty("monde", l.getWorld().getKey().asString());
        o.addProperty("x", l.getX());
        o.addProperty("y", l.getY());
        o.addProperty("z", l.getZ());
        o.addProperty("yaw", l.getYaw());
        o.addProperty("pitch", l.getPitch());
        JsonArray inv = new JsonArray();
        ItemStack[] contents = p.getInventory().getContents();
        for (ItemStack it : contents) {
            inv.add(it == null || it.isEmpty() ? "" : Base64.getEncoder().encodeToString(it.serializeAsBytes()));
        }
        o.add("inventaire", inv);
        JsonArray ender = new JsonArray();
        for (ItemStack it : p.getEnderChest().getContents()) {
            ender.add(it == null || it.isEmpty() ? "" : Base64.getEncoder().encodeToString(it.serializeAsBytes()));
        }
        o.add("ender", ender);
        o.addProperty("curseur", p.getItemOnCursor().isEmpty() ? "" : p.getItemOnCursor().getType().name());
        o.addProperty("tenu", p.getInventory().getHeldItemSlot());
        o.addProperty("niveau", p.getLevel());
        o.addProperty("progression", p.getExp());
        o.addProperty("xpTotal", p.getTotalExperience());
        o.addProperty("vie", p.getHealth());
        o.addProperty("absorption", p.getAbsorptionAmount());
        o.addProperty("faim", p.getFoodLevel());
        o.addProperty("saturation", p.getSaturation());
        o.addProperty("mode", p.getGameMode().name());
        o.addProperty("vol", p.getAllowFlight());
        o.addProperty("vitesseMarche", p.getWalkSpeed());
        o.addProperty("feu", p.getFireTicks());
        o.addProperty("enchantSeed", p.getEnchantmentSeed());
        o.addProperty("warden", p.getWardenWarningLevel());
        Location d = p.getLastDeathLocation();
        o.addProperty("derniereMort", d == null ? "" : d.getWorld().getKey() + " " + d.getBlockX() + " " + d.getBlockY() + " " + d.getBlockZ());
        Location r = p.getRespawnLocation(false);
        o.addProperty("reapparition", r == null ? "" : r.getWorld().getKey() + " " + r.getBlockX() + " " + r.getBlockY() + " " + r.getBlockZ());
        JsonArray effects = new JsonArray();
        List<String> ef = new ArrayList<>();
        for (PotionEffect e : p.getActivePotionEffects()) {
            PotionEffect h = e.getHiddenPotionEffect();
            ef.add(e.getType().getKey() + " amp=" + e.getAmplifier() + " inf=" + e.isInfinite() + " ambient=" + e.isAmbient()
                    + (h == null ? "" : " cache=" + h.getType().getKey() + "/" + h.getAmplifier()));
        }
        ef.sort(null);
        ef.forEach(effects::add);
        o.add("effets", effects);
        Map<String, Double> attrs = new TreeMap<>();
        for (Attribute a : Registry.ATTRIBUTE) {
            AttributeInstance ai = p.getAttribute(a);
            if (ai != null) {
                attrs.put(a.getKey().asString(), ai.getBaseValue());
            }
        }
        JsonObject at = new JsonObject();
        attrs.forEach(at::addProperty);
        o.add("attributs", at);
        JsonObject st = new JsonObject();
        for (Statistic s : Statistic.values()) {
            if (s.getType() == Statistic.Type.UNTYPED) {
                st.addProperty(s.name(), p.getStatistic(s));
            }
        }
        st.addProperty("MINE_BLOCK:STONE", p.getStatistic(Statistic.MINE_BLOCK, Material.STONE));
        st.addProperty("USE_ITEM:COOKED_BEEF", p.getStatistic(Statistic.USE_ITEM, Material.COOKED_BEEF));
        st.addProperty("KILL_ENTITY:ZOMBIE", p.getStatistic(Statistic.KILL_ENTITY, EntityType.ZOMBIE));
        o.add("statistiques", st);
        JsonArray tags = new JsonArray();
        new java.util.TreeSet<>(p.getScoreboardTags()).forEach(tags::add);
        o.add("etiquettes", tags);
        return o;
    }
}
