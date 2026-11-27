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
 */
public record QuestDef(String id, String giver, QuestType type, int chapterMin, int chapterMax, double weight,
                       String title, String description, String intro, String completion,
                       List<Objective> objectives, Reward reward, boolean adapt, boolean insideTerritory) {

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
    }

    public boolean availableAt(int chapter) {
        return chapter >= chapterMin && chapter <= chapterMax;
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
