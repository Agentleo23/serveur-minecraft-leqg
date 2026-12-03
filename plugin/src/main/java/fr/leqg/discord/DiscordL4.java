package fr.leqg.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.espace.CoffreSurvie;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.moderation.Moderation;
import fr.leqg.core.stats.StatsService;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.minijeux.MiniJeuxModule;
import fr.leqg.survie.BiomeNames;
import fr.leqg.survie.Directions;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.ShulkerBox;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Livraison L4 du lien Discord (2.5.3, DISCORD.md § 14.12) : {@code inventaire} et {@code fiche} d'un joueur, pour les
 * administrateurs Discord seulement ({@code par.admin}). Décision du propriétaire (03/12/2026) : le joueur n'est pas
 * prévenu ; rien n'est écrit dans le journal des événements ni dans celui du serveur (surtout pas la position).
 *
 * <p>Isolation des mini-jeux : pour un joueur aux mini-jeux, c'est toujours sa SURVIE qui est donnée (son coffre de
 * survie), jamais ce qu'il a sur lui dans le jeu. Loup-Garou : rien sur un participant d'une partie en cours, même pour
 * un admin (comme {@code stats}).</p>
 *
 * <p>Ce qui touche Bukkit passe par le thread principal (2 s au plus) ; le fichier d'un joueur hors ligne est lu hors
 * du thread principal.</p>
 */
final class DiscordL4 {

    private static final PlainTextComponentSerializer TEXTE = PlainTextComponentSerializer.plainText();

    private final LeqgPlugin plugin;
    private final DiscordL2 l2;
    private final Supplier<String> carte;

    DiscordL4(LeqgPlugin plugin, DiscordL2 l2, Supplier<String> carte) {
        this.plugin = plugin;
        this.l2 = l2;
        this.carte = carte;
    }

    // ════════════════════════════════════════════════════════════
    //  Qui est visé
    // ════════════════════════════════════════════════════════════

    /** Le joueur visé (thread principal) : uuid, pseudo, en ligne ou non. */
    private record Cible(UUID uuid, String pseudo, @Nullable Player enLigne, OfflinePlayer joueur) {
    }

    /** Les arguments : {@code {uuid}}, {@code {pseudo}} ou {@code {discord}} (lié). Null + erreur dans {@code err}. */
    private @Nullable Object lireCible(JsonObject args) {
        String uuidTxt = OperationsLiaison.texte(args, "uuid");
        String pseudo = OperationsLiaison.texte(args, "pseudo");
        String discord = OperationsLiaison.texte(args, "discord");
        if (uuidTxt != null) {
            try {
                return UUID.fromString(uuidTxt);
            } catch (IllegalArgumentException e) {
                return OperationsLiaison.erreur("forme");
            }
        }
        if (discord != null) {
            Liens.Lien l = l2.liens().parDiscord(discord);
            return l == null ? OperationsLiaison.erreur("pas-lie") : l.uuid();
        }
        if (pseudo == null || pseudo.isBlank()) {
            return OperationsLiaison.erreur("forme");
        }
        return pseudo.strip();
    }

    /** Thread principal : la cible, ou une erreur ({@code inconnu}, {@code loupgarou}). */
    private Object resoudre(Object voulu) {
        UUID id;
        if (voulu instanceof UUID u) {
            id = u;
        } else {
            OperationsLiaison.Joueur j = l2.trouver((String) voulu); // pseudo actuel d'abord (comme stats, admin-delier)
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
        if (participeAuLoupGarou(id)) {
            return OperationsLiaison.erreur("loupgarou"); // même pour un admin : rien ne doit trahir un rôle
        }
        String nom = p != null ? p.getName() : o.getName();
        if (nom == null && plugin.stats() != null) {
            nom = plugin.stats().pseudo(id);
        }
        return new Cible(id, nom == null ? "" : nom, p, o);
    }

    /** Participant (vivant, mort ou parti) d'une partie de Loup-Garou pas finie. Thread principal. */
    private boolean participeAuLoupGarou(UUID id) {
        try {
            if (plugin.isModuleActive("loupgarou") && plugin.loupGarou() != null) {
                PartieLG partie = plugin.loupGarou().partie();
                if (partie != null && partie.etat() != PartieLG.Etat.FINIE) {
                    for (var h : partie.habitants()) {
                        if (h.id().equals(id)) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable t) {
            return l2.participeAuLoupGarou(id);
        }
        return false;
    }

    private static JsonObject entete(Cible c) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", c.uuid().toString());
        o.addProperty("pseudo", c.pseudo());
        o.addProperty("enLigne", c.enLigne() != null);
        return o;
    }

    /** Ce que le thread principal a préparé : la réponse finie, ou ce qu'il faut lire dans le fichier du joueur. */
    private record Etape(@Nullable JsonObject fini, @Nullable Cible horsLigne) {
    }

    private JsonObject commun(JsonObject args, OperationsLiaison.Par par, boolean inventaire, long maintenant) {
        if (!par.admin()) {
            return OperationsLiaison.erreur("admin");
        }
        Object voulu = lireCible(args);
        if (voulu instanceof JsonObject err) {
            return err;
        }
        Etape[] e = new Etape[1];
        JsonObject r = l2.surLePrincipal(() -> {
            Object x = resoudre(voulu);
            if (x instanceof JsonObject err) {
                return err;
            }
            Cible c = (Cible) x;
            EspaceService.SurvieGardee gardee;
            try {
                gardee = plugin.espaces() == null ? null : plugin.espaces().survieGardee(c.uuid());
            } catch (EspaceService.CoffreIllisible ex) {
                JsonObject err = OperationsLiaison.erreur("coffre-illisible");
                err.addProperty("detail", ex.getMessage());
                return err;
            }
            if (gardee != null) {
                e[0] = new Etape(inventaire ? inventaireCoffre(c, gardee) : ficheCoffre(c, gardee, maintenant), null);
            } else if (c.enLigne() != null) {
                e[0] = new Etape(inventaire ? inventaireEnDirect(c, c.enLigne()) : ficheEnDirect(c, c.enLigne(),
                        maintenant), null);
            } else {
                e[0] = new Etape(null, c);
            }
            return new JsonObject();
        }, DiscordL2.DELAI_PRINCIPAL_MS);
        if (r.has("erreur")) {
            return r;
        }
        if (e[0].fini() != null) {
            return e[0].fini();
        }
        return horsLigne(e[0].horsLigne(), inventaire, maintenant);
    }

    JsonObject inventaire(JsonObject args, OperationsLiaison.Par par, long maintenant) {
        return commun(args, par, true, maintenant);
    }

    JsonObject fiche(JsonObject args, OperationsLiaison.Par par, long maintenant) {
        return commun(args, par, false, maintenant);
    }

    // ════════════════════════════════════════════════════════════
    //  Inventaire
    // ════════════════════════════════════════════════════════════

    private static final String[] PIECES = {"pieds", "jambes", "torse", "tete"};

    private JsonObject inventaireEnDirect(Cible c, Player p) {
        PlayerInventory inv = p.getInventory();
        JsonObject o = entete(c);
        o.addProperty("source", "joueur");
        o.addProperty("auxMiniJeux", false);
        o.addProperty("chiffresDe", System.currentTimeMillis());
        o.addProperty("tenue", inv.getHeldItemSlot());
        remplir(o, inv.getStorageContents(), inv.getArmorContents(), inv.getItemInOffHand(),
                p.getEnderChest().getContents());
        return o;
    }

    private JsonObject inventaireCoffre(Cible c, EspaceService.SurvieGardee g) {
        JsonObject o = entete(c);
        o.addProperty("source", "coffre-survie");
        o.addProperty("auxMiniJeux", true);
        o.addProperty("chiffresDe", g.coffre().meta().creeLe());
        o.addProperty("tenue", g.coffre().objets().tenu());
        remplir(o, g.rangement(), g.armure(), g.secondaire(), g.ender());
        return o;
    }

    /** @param armure dans l'ordre de Bukkit : pieds, jambes, torse, tête */
    private static void remplir(JsonObject o, ItemStack[] rangement, ItemStack[] armure, @Nullable ItemStack secondaire,
                                ItemStack[] ender) {
        o.add("inventaire", VuesAdmin.cases(cases(rangement), true));
        JsonObject a = new JsonObject();
        for (int i = 0; i < Math.min(4, armure.length); i++) {
            if (armure[i] != null && !armure[i].isEmpty()) {
                a.add(PIECES[i], VuesAdmin.enJson(vu(armure[i], true)));
            }
        }
        o.add("armure", a);
        if (secondaire != null && !secondaire.isEmpty()) {
            o.add("mainSecondaire", VuesAdmin.enJson(vu(secondaire, true)));
        } else {
            o.add("mainSecondaire", null);
        }
        o.add("coffreEnder", VuesAdmin.cases(cases(ender), true));
    }

    private static List<VuesAdmin.Case> cases(@Nullable ItemStack[] items) {
        List<VuesAdmin.Case> out = new ArrayList<>();
        if (items == null) {
            return out;
        }
        for (int i = 0; i < items.length; i++) {
            if (items[i] != null && !items[i].isEmpty()) {
                out.add(new VuesAdmin.Case(i, vu(items[i], true)));
            }
        }
        return out;
    }

    private static @Nullable String texte(@Nullable Component c) {
        return c == null ? null : VuesAdmin.nettoyer(TEXTE.serialize(c));
    }

    /** Un objet Minecraft vu pour le bot (thread principal). Le contenu d'une boîte ou d'un sac : un seul niveau. */
    static VuesAdmin.ObjetVu vu(ItemStack i, boolean ouvrir) {
        String id = i.getType().getKey().toString();
        ItemMeta m = i.getItemMeta();
        String nom = null;
        String leqg = null;
        List<Map.Entry<String, Integer>> ench = new ArrayList<>();
        int degats = 0;
        int max = 0;
        boolean incassable = false;
        String titre = null;
        List<VuesAdmin.Case> contenu = null;
        if (m != null) {
            if (m.hasCustomName()) {
                nom = texte(m.customName());
            }
            if (Keys.isCustom(i)) {
                leqg = i.getPersistentDataContainer().has(Keys.of("radio")) ? "talkie" : "objet";
                if (nom == null && m.hasItemName()) {
                    nom = texte(m.itemName());
                }
            }
            for (Map.Entry<Enchantment, Integer> e : m.getEnchants().entrySet()) {
                ench.add(new AbstractMap.SimpleEntry<>(e.getKey().getKey().toString(), e.getValue()));
            }
            if (m instanceof EnchantmentStorageMeta es) {
                for (Map.Entry<Enchantment, Integer> e : es.getStoredEnchants().entrySet()) {
                    ench.add(new AbstractMap.SimpleEntry<>(e.getKey().getKey().toString(), e.getValue()));
                }
            }
            if (m instanceof Damageable d) {
                max = d.hasMaxDamage() ? d.getMaxDamage() : i.getType().getMaxDurability();
                degats = d.hasDamageValue() ? d.getDamage() : 0;
                incassable = max > 0 && m.isUnbreakable();
            }
            if (m instanceof BookMeta b && b.hasTitle()) {
                titre = texte(b.title()); // jamais les pages (texte privé)
            }
            if (ouvrir) {
                if (m instanceof BlockStateMeta bs && bs.hasBlockState() && bs.getBlockState() instanceof ShulkerBox sb) {
                    contenu = new ArrayList<>();
                    ItemStack[] c = sb.getInventory().getContents();
                    for (int k = 0; k < c.length; k++) {
                        if (c[k] != null && !c[k].isEmpty()) {
                            contenu.add(new VuesAdmin.Case(k, vu(c[k], false)));
                        }
                    }
                } else if (m instanceof BundleMeta bm) {
                    contenu = new ArrayList<>();
                    List<ItemStack> c = bm.getItems();
                    for (int k = 0; k < c.size(); k++) {
                        contenu.add(new VuesAdmin.Case(k, vu(c.get(k), false)));
                    }
                }
            }
        }
        return new VuesAdmin.ObjetVu(id, i.getAmount(), nom, ench, degats, max, incassable, titre, leqg, contenu);
    }

    // ════════════════════════════════════════════════════════════
    //  Fiche
    // ════════════════════════════════════════════════════════════

    private JsonObject ficheEnDirect(Cible c, Player p, long maintenant) {
        JsonObject o = entete(c);
        StatsService s = plugin.stats();
        Long cx = s == null ? null : s.connexion(c.uuid());
        o.addProperty("connexion", cx == null ? maintenant : cx);
        o.addProperty("derniereVenue", maintenant);
        o.addProperty("premiereVenue", p.getFirstPlayed());
        o.addProperty("monde", Espaces.isMiniJeux(p) ? "minijeux" : "survie");
        o.addProperty("source", "joueur");
        Location l = p.getLocation();
        String cle = l.getWorld() == null ? null : l.getWorld().getKey().toString();
        JsonObject pos = position(l.getX(), l.getY(), l.getZ(), cle, l.getWorld() == null ? null : l.getWorld().getName());
        pos.addProperty("regard", Directions.regard(l.getYaw()));
        o.add("position", pos);
        try {
            String b = l.getBlock().getBiome().getKey().toString();
            JsonObject bi = new JsonObject();
            bi.addProperty("cle", b);
            bi.addProperty("nom", BiomeNames.lisible(b));
            o.add("biome", bi);
        } catch (RuntimeException e) {
            // biome inconnu
        }
        carte(o, cle, l.getX(), l.getZ());
        o.addProperty("vie", VuesAdmin.dixieme(p.getHealth()));
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        o.addProperty("vieMax", VuesAdmin.dixieme(mh == null ? 20 : mh.getValue()));
        o.addProperty("faim", p.getFoodLevel());
        o.addProperty("saturation", VuesAdmin.dixieme(p.getSaturation()));
        o.addProperty("niveau", p.getLevel());
        AttributeInstance ar = p.getAttribute(Attribute.ARMOR);
        o.addProperty("armure", ar == null ? 0 : (int) Math.round(ar.getValue()));
        o.addProperty("modeDeJeu", VuesAdmin.modeDeJeu(p.getGameMode().name()));
        JsonArray ef = new JsonArray();
        for (PotionEffect e : p.getActivePotionEffects()) {
            ef.add(VuesAdmin.effet(e.getType().getKey().toString(), e.getAmplifier(), e.isInfinite() ? -1 : e.getDuration()));
        }
        o.add("effets", ef);
        ajouterCommun(o, c);
        return o;
    }

    private JsonObject ficheCoffre(Cible c, EspaceService.SurvieGardee g, long maintenant) {
        JsonObject o = entete(c);
        StatsService s = plugin.stats();
        if (c.enLigne() != null) {
            Long cx = s == null ? null : s.connexion(c.uuid());
            o.addProperty("connexion", cx == null ? maintenant : cx);
            o.addProperty("derniereVenue", maintenant);
        } else {
            o.addProperty("derniereVenue", c.joueur().getLastSeen());
        }
        o.addProperty("premiereVenue", c.joueur().getFirstPlayed());
        o.addProperty("monde", "minijeux");
        o.addProperty("source", "coffre-survie"); // sa survie, telle qu'il l'a laissée en partant
        o.addProperty("chiffresDe", g.coffre().meta().creeLe());
        CoffreSurvie.Lieu l = g.coffre().lieu();
        JsonObject pos = position(l.x(), l.y(), l.z(), l.monde(), l.nomMonde());
        pos.addProperty("regard", Directions.regard(l.yaw()));
        o.add("position", pos);
        carte(o, l.monde(), l.x(), l.z());
        CoffreSurvie.Corps k = g.coffre().corps();
        o.addProperty("vie", VuesAdmin.dixieme(k.vie()));
        Double mh = g.coffre().attributs().get("minecraft:max_health");
        o.addProperty("vieMax", VuesAdmin.dixieme(mh == null ? 20 : mh));
        o.addProperty("faim", k.faim());
        o.addProperty("saturation", VuesAdmin.dixieme(k.saturation()));
        o.addProperty("niveau", k.niveau());
        o.addProperty("modeDeJeu", VuesAdmin.modeDeJeu(k.modeDeJeu()));
        JsonArray ef = new JsonArray();
        for (CoffreSurvie.Effet e : g.coffre().effets()) {
            ef.add(VuesAdmin.effet(e.type(), e.amplificateur(), e.duree()));
        }
        o.add("effets", ef);
        ajouterCommun(o, c);
        return o;
    }

    private static JsonObject position(double x, double y, double z, @Nullable String cle, @Nullable String nomMonde) {
        JsonObject pos = new JsonObject();
        pos.addProperty("x", VuesAdmin.dixieme(x));
        pos.addProperty("y", VuesAdmin.dixieme(y));
        pos.addProperty("z", VuesAdmin.dixieme(z));
        pos.addProperty("dimension", VuesAdmin.dimension(cle));
        if (cle != null) {
            pos.addProperty("cle", cle);
        }
        if (nomMonde != null) {
            pos.addProperty("nomMonde", nomMonde);
        }
        return pos;
    }

    private void carte(JsonObject o, @Nullable String cle, double x, double z) {
        String lien = VuesAdmin.lienCarte(carte.get(), cle, x, z);
        if (lien != null) {
            o.addProperty("carte", lien);
        }
    }

    /** Mini-jeu, dernière mort, mute, avertissements (thread principal). */
    private void ajouterCommun(JsonObject o, Cible c) {
        MiniJeuxModule mj = plugin.isModuleActive("minijeux") ? plugin.miniJeux() : null;
        MiniJeuxModule.PartieVue pv = null;
        try {
            pv = mj == null ? null : mj.partieVue(c.uuid());
        } catch (RuntimeException e) {
            pv = null;
        }
        if (pv != null) {
            JsonObject j = new JsonObject();
            j.addProperty("partie", pv.partie());
            j.addProperty("jeu", pv.jeu());
            j.addProperty("nomJeu", pv.nomJeu());
            j.addProperty("etat", pv.etat());
            j.addProperty("spectateur", pv.spectateur());
            o.add("partieMiniJeu", j);
        } else {
            o.add("partieMiniJeu", null);
        }
        o.addProperty("loupGarou", false); // un participant est refusé avant (erreur « loupgarou »)
        StatsService s = plugin.stats();
        if (s != null) {
            String dm = s.compteurs().textes(c.uuid()).get("survie.derniere-mort");
            if (dm != null) {
                String[] m = dm.split("\\|");
                if (m.length >= 6) {
                    JsonObject d = new JsonObject();
                    d.addProperty("cause", m[0]);
                    d.addProperty("nomMonde", m[1]);
                    try {
                        d.addProperty("x", Integer.parseInt(m[2]));
                        d.addProperty("y", Integer.parseInt(m[3]));
                        d.addProperty("z", Integer.parseInt(m[4]));
                        d.addProperty("t", Long.parseLong(m[5]));
                    } catch (NumberFormatException e) {
                        // incomplet
                    }
                    o.add("derniereMort", d);
                }
            }
        }
        try {
            plugin.mutes().get(c.uuid()).filter(mu -> !mu.expired(System.currentTimeMillis())).ifPresent(mu -> {
                JsonObject j = new JsonObject();
                j.addProperty("jusqua", mu.until());
                j.addProperty("raison", VuesAdmin.nettoyer(mu.reason()));
                o.add("mute", j);
            });
        } catch (RuntimeException e) {
            // pas de mute lisible
        }
        try {
            Moderation mo = plugin.moderation();
            if (mo != null) {
                o.addProperty("avertissements", mo.journal().avertissements(c.uuid()).size());
            }
        } catch (RuntimeException e) {
            // pas de journal
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Joueur hors ligne : son fichier
    // ════════════════════════════════════════════════════════════

    /** Le fichier du joueur : {@code <monde>/players/data/<uuid>.dat} (Paper 26.3) ou {@code <monde>/playerdata/…}. */
    private @Nullable Path fichierJoueur(UUID id) {
        StatsService s = plugin.stats();
        Path stats = s == null ? null : s.fichierStats(id);
        if (stats == null || stats.getParent() == null || stats.getParent().getParent() == null) {
            return null;
        }
        Path dossierStats = stats.getParent();
        Path f = dossierStats.getFileName().toString().equals("stats")
                && dossierStats.getParent().getFileName().toString().equals("players")
                ? dossierStats.getParent().resolve("data").resolve(id + ".dat")
                : dossierStats.getParent().resolve("playerdata").resolve(id + ".dat");
        return f;
    }

    private JsonObject horsLigne(Cible c, boolean inventaire, long maintenant) {
        Path f = fichierJoueur(c.uuid());
        Nbt.Fichier lu;
        long date;
        try {
            if (f == null || !Files.isRegularFile(f)) {
                return horsLigneErreur("fichier du joueur introuvable");
            }
            date = Files.getLastModifiedTime(f).toMillis();
            lu = Nbt.lire(Files.readAllBytes(f));
        } catch (IOException | RuntimeException e) {
            return horsLigneErreur("fichier du joueur illisible");
        }
        Nbt.Compose r = lu.racine();
        if (!inventaire) {
            return ficheFichier(c, r, date);
        }
        int version = (int) Nbt.nombre(r, "DataVersion", 0);
        // découpé ici, relu par Minecraft sur le thread principal (convertisseur de données compris)
        List<Map.Entry<Integer, byte[]>> rangement = new ArrayList<>();
        for (Object x : Nbt.liste(r, "Inventory")) {
            Nbt.Compose o = Nbt.compose(x);
            Number slot = Nbt.nombre(o, "Slot");
            if (o != null && slot != null && slot.intValue() >= 0 && slot.intValue() < 36) {
                rangement.add(new AbstractMap.SimpleEntry<>(slot.intValue(), octets(lu, o, version)));
            }
        }
        List<Map.Entry<Integer, byte[]>> ender = new ArrayList<>();
        for (Object x : Nbt.liste(r, "EnderItems")) {
            Nbt.Compose o = Nbt.compose(x);
            Number slot = Nbt.nombre(o, "Slot");
            if (o != null && slot != null && slot.intValue() >= 0 && slot.intValue() < 27) {
                ender.add(new AbstractMap.SimpleEntry<>(slot.intValue(), octets(lu, o, version)));
            }
        }
        Nbt.Compose eq = Nbt.compose(r, "equipment");
        String[] cles = {"feet", "legs", "chest", "head"};
        byte[][] armure = new byte[4][];
        for (int i = 0; i < 4; i++) {
            Nbt.Compose o = Nbt.compose(eq, cles[i]);
            armure[i] = o == null ? null : octets(lu, o, version);
        }
        Nbt.Compose sec = Nbt.compose(eq, "offhand");
        byte[] secondaire = sec == null ? null : octets(lu, sec, version);
        int tenue = (int) Nbt.nombre(r, "SelectedItemSlot", 0);
        JsonObject res = l2.surLePrincipal(() -> {
            ItemStack[] inv = new ItemStack[36];
            for (Map.Entry<Integer, byte[]> e : rangement) {
                inv[e.getKey()] = objet(e.getValue());
            }
            ItemStack[] en = new ItemStack[27];
            for (Map.Entry<Integer, byte[]> e : ender) {
                en[e.getKey()] = objet(e.getValue());
            }
            ItemStack[] ar = new ItemStack[4];
            for (int i = 0; i < 4; i++) {
                ar[i] = objet(armure[i]);
            }
            JsonObject o = entete(c);
            o.addProperty("source", "fichier");
            o.addProperty("auxMiniJeux", false);
            o.addProperty("chiffresDe", date);
            o.addProperty("tenue", tenue);
            remplir(o, inv, ar, objet(secondaire), en);
            return o;
        }, DiscordL2.DELAI_PRINCIPAL_MS);
        return res;
    }

    private static @Nullable byte[] octets(Nbt.Fichier f, Nbt.Compose o, int version) {
        try {
            return Nbt.objetAutonome(f, o, version);
        } catch (IOException e) {
            return null;
        }
    }

    /** Relu par Minecraft (thread principal) ; un objet qui ne se relit pas est une barrière nommée « illisible ». */
    private static @Nullable ItemStack objet(@Nullable byte[] b) {
        if (b == null) {
            return null;
        }
        try {
            return ItemStack.deserializeBytes(b);
        } catch (RuntimeException e) {
            ItemStack x = ItemStack.of(org.bukkit.Material.BARRIER);
            x.editMeta(m -> m.customName(Component.text("objet illisible")));
            return x;
        }
    }

    private static JsonObject horsLigneErreur(String detail) {
        JsonObject e = OperationsLiaison.erreur("hors-ligne");
        e.addProperty("detail", detail);
        return e;
    }

    private JsonObject ficheFichier(Cible c, Nbt.Compose r, long date) {
        JsonObject o = entete(c);
        o.addProperty("derniereVenue", c.joueur().getLastSeen());
        o.addProperty("premiereVenue", c.joueur().getFirstPlayed());
        o.addProperty("monde", "survie");
        o.addProperty("source", "fichier");
        o.addProperty("chiffresDe", date);
        List<?> pos = Nbt.liste(r, "Pos");
        String cle = Nbt.texte(r, "Dimension");
        if (pos.size() == 3 && pos.get(0) instanceof Number x && pos.get(1) instanceof Number y
                && pos.get(2) instanceof Number z) {
            JsonObject p = position(x.doubleValue(), y.doubleValue(), z.doubleValue(), cle, null);
            List<?> rot = Nbt.liste(r, "Rotation");
            if (!rot.isEmpty() && rot.get(0) instanceof Number yaw) {
                p.addProperty("regard", Directions.regard(yaw.floatValue()));
            }
            o.add("position", p);
            carte(o, cle, x.doubleValue(), z.doubleValue());
        }
        o.addProperty("vie", VuesAdmin.dixieme(Nbt.nombre(r, "Health", 20)));
        double vieMax = 20;
        for (Object a : Nbt.liste(r, "attributes")) {
            Nbt.Compose ac = Nbt.compose(a);
            if ("minecraft:max_health".equals(Nbt.texte(ac, "id"))) {
                vieMax = Nbt.nombre(ac, "base", 20);
            }
        }
        o.addProperty("vieMax", VuesAdmin.dixieme(vieMax));
        o.addProperty("faim", (int) Nbt.nombre(r, "foodLevel", 20));
        o.addProperty("saturation", VuesAdmin.dixieme(Nbt.nombre(r, "foodSaturationLevel", 5)));
        o.addProperty("niveau", (int) Nbt.nombre(r, "XpLevel", 0));
        o.addProperty("modeDeJeu", VuesAdmin.modeDeJeu(String.valueOf((int) Nbt.nombre(r, "playerGameType", 0))));
        JsonArray ef = new JsonArray();
        for (Object x : Nbt.liste(r, "active_effects")) {
            Nbt.Compose e = Nbt.compose(x);
            String t = Nbt.texte(e, "id");
            if (t != null) {
                ef.add(VuesAdmin.effet(t, (int) Nbt.nombre(e, "amplifier", 0), (int) Nbt.nombre(e, "duration", 0)));
            }
        }
        o.add("effets", ef);
        JsonObject[] fin = new JsonObject[1];
        JsonObject r2 = l2.surLePrincipal(() -> {
            ajouterCommun(o, c);
            fin[0] = o;
            return new JsonObject();
        }, DiscordL2.DELAI_PRINCIPAL_MS);
        return r2.has("erreur") ? r2 : fin[0];
    }
}
