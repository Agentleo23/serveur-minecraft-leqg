package fr.leqg.progression;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.GameState;
import fr.leqg.core.ItemSpec;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Menu du Cœur (coffre de 54 cases) : offrande en cours, dépôt, carte de la Brume, classement,
 * journal, relance, infos du chapitre et Lueurs. Rien ne peut y être pris ou posé.
 *
 * <pre>
 *  ┌───────────────────────────────┐
 *  │ ▒ ▒ ▒ ▒ [Chap] ▒ ▒ ▒ ▒        │  rangée 1 : chapitre
 *  │ ▒ · · · [Offr] · · · ▒        │  rangée 2 : offrande (récompense, progression)
 *  │ ▒ [objets demandés ......] ▒  │  rangées 3-4 : objets (clic = déposer cet objet)
 *  │ ▒ · · · [DÉPOSER] · · · ▒     │  rangée 5
 *  │ Carte ▒ Classement ▒ Lueurs ▒ Journal ▒ Relancer │
 *  └───────────────────────────────┘
 * </pre>
 */
final class CoeurMenu implements InventoryHolder {

    static final int SLOT_CHAPTER = 4;
    static final int SLOT_OFFERING = 13;
    static final int SLOT_DEPOSIT = 40;
    static final int SLOT_MAP = 45;
    static final int SLOT_BOARD = 47;
    static final int SLOT_LUEURS = 49;
    static final int SLOT_JOURNAL = 51;
    static final int SLOT_REROLL = 53;

    /**
     * Le bouton « Déposer ». Dans la main secondaire, il ne prend que ce qui s'empile (torches, pain…), sauf une
     * boussole, une horloge ou une carte : jamais un bouclier, un totem, un outil, un lit, un wagonnet ou un ragoût
     * ({@link DepositRules#depositAllTakesOffHand}). Un clic sur leur ligne les prend, et le chat le rappelle quand
     * « Déposer » en laisse ({@link ProgressionModule#HELD_LEFT}).
     */
    static final List<String> DEPOSIT_LORE = List.of("<gray>Offre au Cœur tout ce qui sert",
            "<gray>dans ton inventaire, et seulement", "<gray>ce qui s'empile dans ta main",
            "<gray>secondaire (torches, pain…).", "",
            "<dark_gray>Seuls les objets demandés sont pris,", "<dark_gray>et jamais plus que nécessaire.",
            "<dark_gray>Jamais tes objets usés, enchantés,", "<dark_gray>renommés ou précieux (pommes dorées…).");

    private final ProgressionModule module;
    private final LeqgPlugin plugin;
    private final Inventory inventory;
    private int[] lineSlots = new int[0];
    private long rerollConfirmUntil;

    CoeurMenu(ProgressionModule module, Player viewer) {
        this.module = module;
        this.plugin = LeqgPlugin.get();
        this.inventory = Bukkit.createInventory(this, 54,
                Msg.mm("<dark_purple>✦ Le Cœur de Valbrume ✦</dark_purple>"));
        render(viewer);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    // ════════════════════════════════════════════════════════════
    //  Rendu
    // ════════════════════════════════════════════════════════════

    void render(Player viewer) {
        GameState st = plugin.state();
        int chapter = st.getChapter();
        ChaptersConfig.ChapterDef ch = module.config().chapter(chapter);
        boolean near = module.isNearCoeur(viewer);
        boolean victory = st.isVictory();
        // remise à zéro en attente : l'offrande en mémoire est celle de l'ancienne partie, on ne la montre plus
        boolean reset = st.isResetPending() && !victory;
        Offering off = module.current();

        ItemStack border = pane(Material.PURPLE_STAINED_GLASS_PANE);
        ItemStack inner = pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) {
            int col = i % 9;
            boolean edge = i < 9 || i >= 45 || col == 0 || col == 8;
            inventory.setItem(i, edge ? border : inner);
        }

        // ── chapitre ──
        String color = ch.color();
        List<String> chLore = new ArrayList<>();
        if (!reset) {
            chLore.add("<gray><i>" + esc(ch.subtitle()) + "</i>");
            chLore.add("");
        }
        if (victory) {
            chLore.add("<gold>✦ Valbrume est libérée !");
        } else if (reset) {
            // le chapitre est déjà celui de la nouvelle partie : on ne le montre pas (comme le tableau latéral)
            chLore.add("<gray>La nouvelle aventure commence");
            chLore.add("<gray>au redémarrage du serveur.");
        } else if (ch.quota() <= 0) {
            if (ch.objective() != null) {
                chLore.add("<light_purple>Objectif : <white>" + esc(ch.objective()));
            }
            chLore.add("<gray>Offrandes bonus : <yellow>" + TextUtil.count(ch.lueursPerOffering(), "Lueur", "Lueurs")
                    + "</yellow> chacune");
        } else if (off != null && off.isRite()) {
            chLore.add("<light_purple>Le Rite est arrivé ! <gray>Remplis-le pour ouvrir le chapitre suivant.");
        } else {
            chLore.add("<gray>Offrandes remplies : <white>" + module.offeringsCompletedInChapter() + " / " + ch.quota());
            chLore.add("<gray>Ensuite : <light_purple>" + (ch.rite() != null ? esc(ch.rite().name()) : "le chapitre suivant"));
        }
        inventory.setItem(SLOT_CHAPTER, item(ch.icon(), reset ? "<yellow><bold>Partie remise à zéro</bold>"
                : "<" + color + "><bold>Chapitre " + ProgressionModule.roman(chapter) + " — " + esc(ch.name()) + "</bold>",
                chLore, true));

        if (victory) {
            renderVictory();
        } else if (reset) {
            renderSleeping();
        } else if (off != null) {
            renderOffering(viewer, ch, off, near);
        }

        // ── dépôt ──
        if (victory) {
            inventory.setItem(SLOT_DEPOSIT, item(Material.NETHER_STAR, "<gold>Le Cœur rayonne",
                    List.of("<gray>Il n'a plus besoin d'offrandes.", "<gray>Merci, Éveillé !"), true));
        } else if (reset) {
            // le clic explique encore pourquoi (voir ProgressionModule.deposit)
            inventory.setItem(SLOT_DEPOSIT, item(Material.GRAY_DYE, "<gray>Le Cœur sommeille",
                    List.of("<gray>Pas d'offrande avant", "<gray>le redémarrage du serveur.", "",
                            "<dark_gray>Tes objets restent à toi."), false));
        } else if (near) {
            inventory.setItem(SLOT_DEPOSIT, item(Material.HOPPER, "<green><bold>Déposer</bold>", DEPOSIT_LORE, false));
        } else {
            inventory.setItem(SLOT_DEPOSIT, item(Material.BARRIER, "<red>Trop loin du Cœur",
                    List.of("<gray>Approche-toi à moins de <white>" + (int) module.config().settings().depositDistance()
                            + " blocs</white> du Cœur", "<gray>(au Sanctuaire) pour déposer."), false));
        }

        // ── rangée du bas ──
        inventory.setItem(SLOT_MAP, item(Material.FILLED_MAP, "<aqua>Carte de la Brume", victory
                ? List.of("<gray>La Brume s'est dissipée :", "<gray>tout Valbrume est libre.", "", "<yellow>Clic : ouvrir la carte")
                : reset ? List.of("<gray>La Brume est suspendue", "<gray>jusqu'au redémarrage du serveur.")
                : List.of("<gray>Dépense les Lueurs de l'équipe", "<gray>pour libérer des chunks.", "", "<yellow>Clic : ouvrir la carte"),
                false));

        List<Map.Entry<String, Integer>> top = st.leaderboard();
        List<String> boardLore = new ArrayList<>();
        if (reset) {
            // les contributions sont déjà celles de la nouvelle partie (aucune) : rien à classer d'ici le redémarrage
            boardLore.add("<gray>Il repart de zéro avec la");
            boardLore.add("<gray>nouvelle partie, au redémarrage.");
        } else {
            for (int i = 0; i < top.size() && i < 3; i++) {
                boardLore.add("<gray>" + (i + 1) + ". <white>" + esc(top.get(i).getKey()) + "</white> — <yellow>" + top.get(i).getValue());
            }
            if (top.isEmpty()) {
                boardLore.add("<gray><i>Personne n'a encore rien offert…");
            }
            boardLore.add("");
            boardLore.add("<gray>Tes points : <yellow>" + st.getContribution(viewer.getUniqueId()));
            boardLore.add("<yellow>Clic : classement complet");
        }
        inventory.setItem(SLOT_BOARD, item(Material.GOLDEN_HELMET, "<gold>Classement des Éveillés", boardLore, false));

        ItemStack lueurs = reset
                // Lueurs et chunks libérés sont déjà ceux de la nouvelle partie (à zéro) : pas de chiffres
                ? item(Material.GLOWSTONE_DUST, "<yellow>✦ Lueurs de l'équipe",
                        List.of("<gray>Elles repartent de zéro avec la", "<gray>nouvelle partie, au redémarrage."), false)
                : item(Material.GLOWSTONE_DUST, "<yellow>✦ " + st.getLueurs() + " " + TextUtil.plural(st.getLueurs(), "Lueur", "Lueurs")
                        + " <gray>(équipe)",
                List.of(victory ? "<gray>Plus besoin de Lueurs : la Brume est partie." : "<gray>1 Lueur = 1 chunk libéré de la Brume.",
                        "<gray>Lueurs gagnées depuis le début : <white>" + st.getLueursEarnedTotal(),
                        "<gray>Chunks libérés : <white>" + plugin.brume().unlockedCount()), st.getLueurs() > 0);
        lueurs.setAmount(reset ? 1 : Math.max(1, Math.min(64, st.getLueurs())));
        inventory.setItem(SLOT_LUEURS, lueurs);

        inventory.setItem(SLOT_JOURNAL, item(Material.WRITABLE_BOOK, "<#c9b6ff>Journal des Éveillés",
                List.of("<gray>Relire l'histoire de Valbrume", "<gray>et les conseils d'Elya.", "", "<yellow>Clic : ouvrir"), false));

        renderReroll(near, victory || reset, off);
    }

    /** Partie remise à zéro, en attendant le redémarrage : plus d'offrande à remplir ni à relancer. */
    private void renderSleeping() {
        inventory.setItem(22, item(Material.CRYING_OBSIDIAN, "<light_purple><bold>Le Cœur sommeille</bold>",
                List.of("<gray>La partie vient d'être remise à zéro.", "<gray>Une toute nouvelle aventure commence",
                        "<gray>au redémarrage du serveur."), false));
        lineSlots = new int[0];
    }

    private void renderOffering(Player viewer, ChaptersConfig.ChapterDef ch, Offering off, boolean near) {
        double progress = off.progress();
        int pct = TextUtil.percent(progress);
        List<String> lore = new ArrayList<>();
        String title;
        Material icon;
        if (off.isRite() && ch.rite() != null) {
            title = "<light_purple><bold>" + esc(ch.rite().name()) + "</bold>";
            icon = Material.NETHER_STAR;
            lore.add("<gray>L'offrande finale du chapitre.");
            lore.add("<gray>Récompense : <yellow>+" + TextUtil.count(ch.rite().lueurs(), "Lueur", "Lueurs") + "</yellow>"
                    + (ch.rite().rewards().isEmpty() ? "" : " <gray>et des cadeaux pour chacun"));
            lore.add("<gray>Puis : <white>chapitre suivant !");
        } else {
            title = "<light_purple><bold>" + esc(module.stepLabel()) + "</bold>";
            icon = Material.AMETHYST_SHARD;
            lore.add("<gray>Récompense : <yellow>+" + ch.lueursPerOffering() + " "
                    + TextUtil.plural(ch.lueursPerOffering(), "Lueur", "Lueurs"));
            int left = module.config().settings().rerollsPerOffering() - off.rerolls();
            lore.add("<gray>Relances restantes : <white>" + Math.max(0, left));
        }
        lore.add("");
        lore.add(TextUtil.bar(progress, 20, "light_purple") + " <white>" + pct + " %");
        inventory.setItem(SLOT_OFFERING, item(icon, title, lore, true));

        List<Offering.Line> lines = off.lines();
        lineSlots = TextUtil.lineSlots(lines.size());
        for (int i = 0; i < lineSlots.length; i++) {
            Offering.Line l = lines.get(i);
            ItemSpec spec = l.item();
            int have = module.countOffrable(viewer.getInventory(), spec); // sans les objets que le Cœur ne prend pas
            List<Component> ll = new ArrayList<>();
            ll.add(line("<gray>Progression : <white>" + l.deposited() + "</white> / <white>" + l.required()));
            ll.add(line(TextUtil.bar(l.deposited() / (double) l.required(), 16, l.complete() ? "green" : "yellow")));
            if (l.complete()) {
                ll.add(line("<green>✔ Complet !"));
            } else {
                ll.add(line("<gray>Il en manque : <white>" + l.remaining()));
                ll.add(line(have > 0 ? "<gray>Sur toi : <yellow>" + have : "<dark_gray>Tu n'en as pas sur toi."));
                DepositRules.Tally kept = module.keptFor(viewer.getInventory(), spec);
                if (!kept.isEmpty()) {
                    ll.add(line("<dark_gray>Gardés exprès (pas offerts) : " + esc(kept.describe())));
                }
            }
            if (spec.kind() != ItemSpec.Kind.MATERIAL) {
                ll.add(line("<dark_gray>Toutes les variantes sont acceptées."));
            }
            ll.add(line("<dark_gray>+" + l.points() + " point" + (l.points() >= 2 ? "s" : "") + " de contribution par objet"));
            if (!l.complete() && have > 0) {
                ll.add(Component.empty());
                ll.add(line(near ? "<yellow>Clic : déposer seulement cet objet" : "<gray>Approche-toi du Cœur pour le déposer."));
            }
            ItemStack it = ItemStack.of(iconFor(spec));
            Component name = spec.displayName().colorIfAbsent(l.complete()
                    ? net.kyori.adventure.text.format.NamedTextColor.GREEN
                    : net.kyori.adventure.text.format.NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
            decorate(it, name, ll, l.complete());
            it.setAmount(l.complete() ? 1 : Math.max(1, Math.min(64, l.remaining())));
            inventory.setItem(lineSlots[i], it);
        }
    }

    private void renderVictory() {
        List<String> heroes = plugin.state().getHeroes();
        List<String> lore = new ArrayList<>();
        lore.add("<gray>L'Ombre Ailée est tombée,");
        lore.add("<gray>la Brume s'est dissipée.");
        if (!heroes.isEmpty()) { // aucun nom gravé : victoire forcée par l'admin sans personne pour la voir
            lore.add("");
            lore.add("<gold>Héros : <white>" + heroes.size());
            for (String line : TextUtil.wrapNames(heroes, ", ", 30)) {
                lore.add("<white>" + esc(line));
            }
        }
        inventory.setItem(22, item(Material.NETHER_STAR, "<gradient:#ffd86b:#fff6c9><bold>Valbrume est libérée !</bold>", lore, true));
        lineSlots = new int[0];
    }

    private void renderReroll(boolean near, boolean victory, Offering off) {
        int max = module.config().settings().rerollsPerOffering();
        if (victory || off == null) {
            inventory.setItem(SLOT_REROLL, pane(Material.PURPLE_STAINED_GLASS_PANE));
            return;
        }
        String reason = null;
        if (off.isRite()) {
            reason = "Le Rite ne se relance pas.";
        } else if (off.rerolls() >= max) {
            reason = "Plus de relance pour cette offrande.";
        } else if (off.untouchedCount() == 0) {
            reason = "Tous les objets sont déjà entamés.";
        } else if (!near) {
            reason = "Approche-toi du Cœur.";
        }
        if (reason != null) {
            inventory.setItem(SLOT_REROLL, item(Material.GRAY_DYE, "<gray>Relancer l'offrande",
                    List.of("<dark_gray>" + reason), false));
            return;
        }
        boolean confirming = System.currentTimeMillis() < rerollConfirmUntil;
        List<String> lore = List.of("<gray>Remplace les objets <white>pas encore entamés</white>",
                "<gray>par d'autres (ceux déjà commencés restent).",
                "<gray>Relances : <white>" + off.rerolls() + " / " + max, "",
                confirming ? "<yellow><bold>Clique encore pour confirmer" : "<yellow>Clic : relancer (confirmation)");
        inventory.setItem(SLOT_REROLL, item(confirming ? Material.RECOVERY_COMPASS : Material.CLOCK,
                confirming ? "<yellow><bold>Confirmer la relance ?" : "<gold>Relancer l'offrande", lore, confirming));
    }

    // ════════════════════════════════════════════════════════════
    //  Clics
    // ════════════════════════════════════════════════════════════

    void click(Player p, int slot, ClickType click) {
        module.debug(() -> "menu du Cœur : " + p.getName() + " clique sur « " + slotName(slot) + " » (case " + slot + ", "
                + click.name().toLowerCase(java.util.Locale.ROOT) + ")");
        switch (slot) {
            case SLOT_DEPOSIT -> {
                p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1f);
                module.deposit(p, -1);
                render(p);
            }
            case SLOT_MAP -> {
                p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1f);
                p.closeInventory();
                module.later(1, () -> {
                    if (p.isOnline()) {
                        plugin.brumeModule().openMap(p);
                    }
                });
            }
            case SLOT_BOARD -> {
                p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1f);
                p.closeInventory();
                module.sendLeaderboard(p);
            }
            case SLOT_JOURNAL -> {
                p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1f);
                p.closeInventory();
                module.later(1, () -> {
                    if (p.isOnline()) {
                        module.openJournal(p);
                    }
                });
            }
            case SLOT_REROLL -> {
                Offering off = module.current();
                if (off == null || off.isRite() || plugin.state().isVictory() || plugin.state().isResetPending()) {
                    return;
                }
                if (System.currentTimeMillis() < rerollConfirmUntil) {
                    rerollConfirmUntil = 0;
                    module.reroll(p, false);
                } else {
                    rerollConfirmUntil = System.currentTimeMillis() + 4000;
                    p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
                    module.later(85, () -> {
                        if (p.isOnline() && p.getOpenInventory().getTopInventory().getHolder() == this) {
                            render(p);
                        }
                    });
                }
                render(p);
            }
            default -> {
                for (int i = 0; i < lineSlots.length; i++) {
                    if (lineSlots[i] == slot) {
                        module.deposit(p, i);
                        render(p);
                        return;
                    }
                }
            }
        }
    }

    /** Nom lisible d'une case (journal de débogage). */
    private String slotName(int slot) {
        return switch (slot) {
            case SLOT_DEPOSIT -> "Déposer";
            case SLOT_MAP -> "Carte de la Brume";
            case SLOT_BOARD -> "Classement";
            case SLOT_JOURNAL -> "Journal";
            case SLOT_REROLL -> System.currentTimeMillis() < rerollConfirmUntil ? "Relancer (confirmation)" : "Relancer";
            case SLOT_LUEURS -> "Lueurs";
            case SLOT_CHAPTER -> "Chapitre";
            case SLOT_OFFERING -> "Offrande";
            default -> {
                for (int i = 0; i < lineSlots.length; i++) {
                    if (lineSlots[i] == slot) {
                        Offering off = module.current();
                        yield "ligne " + (i + 1) + (off != null && i < off.lines().size() ? " : " + off.lines().get(i).spec() : "");
                    }
                }
                yield "décor";
            }
        };
    }

    // ════════════════════════════════════════════════════════════
    //  Fabrication des icônes (toutes marquées « spéciales LEQG » : jamais offrables)
    // ════════════════════════════════════════════════════════════

    /** Icônes « typiques » préférées pour les tags (sinon le premier objet du tag par ordre alphabétique). */
    private static final Material[] PREFERRED_ICONS = {Material.OAK_LOG, Material.OAK_PLANKS, Material.WHITE_WOOL,
            Material.RED_BED, Material.OAK_SAPLING, Material.POPPY, Material.COAL, Material.COBBLESTONE,
            Material.COOKED_BEEF, Material.COD, Material.EGG, Material.LANTERN, Material.RAIL, Material.STONE_BRICKS,
            Material.SOUL_SAND, Material.CRIMSON_STEM, Material.WARPED_STEM, Material.WHITE_GLAZED_TERRACOTTA,
            Material.WHITE_CONCRETE};

    private static Material iconFor(ItemSpec spec) {
        if (spec.kind() == ItemSpec.Kind.TAG) {
            for (Material m : PREFERRED_ICONS) {
                if (spec.matches(ItemStack.of(m))) {
                    return m;
                }
            }
        }
        Material m = spec.icon();
        return m != null ? m : Material.CHEST;
    }

    private static ItemStack pane(Material m) {
        ItemStack it = ItemStack.of(m);
        it.editMeta(meta -> meta.setHideTooltip(true));
        Keys.markCustom(it);
        return it;
    }

    private static ItemStack item(Material m, String name, List<String> lore, boolean glint) {
        ItemStack it = ItemStack.of(m);
        List<Component> ll = new ArrayList<>();
        for (String s : lore) {
            ll.add(s.isEmpty() ? Component.empty() : line(s));
        }
        decorate(it, line(name), ll, glint);
        return it;
    }

    private static void decorate(ItemStack it, Component name, List<Component> lore, boolean glint) {
        it.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (glint) {
                meta.setEnchantmentGlintOverride(true);
            }
        });
        Keys.markCustom(it);
    }

    private static Component line(String mini, TagResolver... r) {
        return Msg.mm(mini, r).decoration(TextDecoration.ITALIC, false);
    }

    /** Échappe un texte de config pour l'insérer dans du MiniMessage. */
    private static String esc(String s) {
        return Msg.mini().escapeTags(s == null ? "" : s);
    }
}
