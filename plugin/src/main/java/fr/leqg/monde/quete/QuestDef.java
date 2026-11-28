package fr.leqg.monde.quete;

import fr.leqg.monde.util.ItemDef;

import java.util.List;

/**
 * Définition d'une quête (lue dans quetes.yml). Logique pure : les cibles restent des chaînes,
 * résolues côté Bukkit par {@link QuestManager}.
 *
 * @param id                 identifiant unique (clé YAML)
 * @param giver              PNJ donneur ("eclaireuse", "forgeron", "oracle")
 * @param type               type de quête
 * @param chapterMin         premier chapitre où la quête peut être proposée
 * @param chapterMax         dernier chapitre où elle peut être proposée
 * @param weight             poids du tirage
 * @param title              titre (MiniMessage)
 * @param description        ce qu'il faut faire, ton neutre (MiniMessage)
 * @param intro              réplique du PNJ qui présente la quête
 * @param completion         réplique du PNJ quand la quête est accomplie
 * @param objectives         objectifs (tous à remplir)
 * @param reward             récompense
 * @param adapt              quantités adaptées au nombre de joueurs actifs
 * @param insideTerritory    explorer : accepter un biome déjà présent dans la zone libérée
 * @param needBiomes         « necessite.biomes » : la quête n'est proposée que si l'un de ces biomes est dans la
 *                           zone libérée ou à portée de la Brume (ex. des chênes pour des pommes)
 * @param needStructures     « necessite.structures » : idem avec une structure (ex. une mine abandonnée pour
 *                           les araignées venimeuses, qui ne naissent que de ses cages)
 * @param afterVictory       « apres-victoire » : la quête peut encore être proposée une fois la partie gagnée
 *                           (false pour les préparatifs du combat final, les Coffres de Brume…)
 */
public record QuestDef(String id, String giver, QuestType type, int chapterMin, int chapterMax, double weight,
                       String title, String description, String intro, String completion,
                       List<Objective> objectives, Reward reward, boolean adapt, boolean insideTerritory,
                       List<String> needBiomes, List<String> needStructures, boolean afterVictory) {

    /** Quête proposée avant comme après la victoire. */
    public QuestDef(String id, String giver, QuestType type, int chapterMin, int chapterMax, double weight,
                    String title, String description, String intro, String completion,
                    List<Objective> objectives, Reward reward, boolean adapt, boolean insideTerritory,
                    List<String> needBiomes, List<String> needStructures) {
        this(id, giver, type, chapterMin, chapterMax, weight, title, description, intro, completion, objectives,
                reward, adapt, insideTerritory, needBiomes, needStructures, true);
    }

    /** Quête sans prérequis de biome ni de structure. */
    public QuestDef(String id, String giver, QuestType type, int chapterMin, int chapterMax, double weight,
                    String title, String description, String intro, String completion,
                    List<Objective> objectives, Reward reward, boolean adapt, boolean insideTerritory) {
        this(id, giver, type, chapterMin, chapterMax, weight, title, description, intro, completion, objectives,
                reward, adapt, insideTerritory, List.of(), List.of(), true);
    }

    /** true si la quête dépend de ce que l'on trouve près de la zone libérée (recherche de biome/structure). */
    public boolean needsLocation() {
        return type == QuestType.EXPLORER || !needBiomes.isEmpty() || !needStructures.isEmpty();
    }

    /**
     * Un objectif : des cibles (types de mobs, de blocs, biomes, objets…) et une quantité.
     *
     * @param targets cibles (chaînes du YAML)
     * @param amount  quantité de base (1 pour explorer)
     * @param name    nom affiché (MiniMessage) ; null = déduit de la première cible
     */
    public record Objective(List<String> targets, int amount, String name) {
        public Objective {
            targets = List.copyOf(targets);
            amount = Math.max(1, amount);
        }
    }

    /** Récompense : Lueurs pour l'équipe, XP et objets pour les participants, points de contribution. */
    public record Reward(int lueurs, int xp, List<ItemDef> items, int contribution) {
        public Reward {
            lueurs = Math.max(0, lueurs);
            xp = Math.max(0, xp);
            items = List.copyOf(items);
            contribution = Math.max(0, contribution);
        }
    }

    public QuestDef {
        objectives = List.copyOf(objectives);
        needBiomes = needBiomes == null ? List.of() : List.copyOf(needBiomes);
        needStructures = needStructures == null ? List.of() : List.copyOf(needStructures);
    }

    public boolean availableAt(int chapter) {
        return chapter >= chapterMin && chapter <= chapterMax;
    }

    /** Proposable à ce chapitre, la partie étant gagnée ({@code victory}) ou non. */
    public boolean availableAt(int chapter, boolean victory) {
        return availableAt(chapter) && (afterVictory || !victory);
    }

    /**
     * Lueurs réellement données : base + bonus pour chaque chapitre au-delà du chapitre minimal
     * (une vieille quête faite tard rapporte un peu plus : les Lueurs valent plus cher en fin de partie).
     */
    public int lueursAt(int chapter, double bonusPerChapter) {
        int extra = (int) Math.floor(Math.max(0, chapter - chapterMin) * Math.max(0, bonusPerChapter));
        return reward.lueurs() + extra;
    }
}
