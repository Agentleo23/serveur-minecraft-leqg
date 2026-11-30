package fr.leqg.minijeux.jeux.bedwars;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * La boutique du BedWars (logique pure, testée) : les articles de chaque rayon, leur prix, et ce qu'un joueur a le
 * droit d'acheter (une armure ou un outil d'un niveau qu'il a déjà ne se rachète pas). Les objets eux-mêmes sont faits
 * par {@link Objets}.
 */
public final class Boutique {

    /** Les rayons (les onglets du menu). */
    public enum Rayon {
        BLOCS("Blocs", Material.WHITE_WOOL),
        ARMES("Armes", Material.GOLDEN_SWORD),
        ARMURES("Armures", Material.CHAINMAIL_BOOTS),
        OUTILS("Outils", Material.STONE_PICKAXE),
        ARCS("Arcs", Material.BOW),
        POTIONS("Potions", Material.BREWING_STAND),
        UTILES("Utilitaires", Material.TNT);

        private final String nom;
        private final Material icone;

        Rayon(String nom, Material icone) {
            this.nom = nom;
            this.icone = icone;
        }

        public String nom() {
            return nom;
        }

        public Material icone() {
            return icone;
        }
    }

    /** Ce qu'est un article (pour savoir quoi donner et s'il se rachète). */
    public enum Sorte {
        /** De la laine de la couleur de l'équipe. */
        LAINE,
        /** Un bloc ordinaire. */
        BLOC,
        /** Le verre trempé : de la couleur de l'équipe, les explosions ne le cassent pas. */
        VERRE,
        /** Une épée (niveau 1 pierre, 2 fer, 3 diamant) : elle remplace l'épée en bois. */
        EPEE,
        BATON_RECUL,
        /** L'armure (1 mailles, 2 fer, 3 diamant) : jambières et bottes, gardées à la réapparition. */
        ARMURE,
        /** La pioche (1 bois, 2 fer, 3 or, 4 diamant) : on perd un niveau en mourant. */
        PIOCHE,
        /** La hache (1 bois, 2 pierre, 3 fer, 4 diamant) : on perd un niveau en mourant. */
        HACHE,
        /** Les cisailles : gardées à la réapparition. */
        CISAILLES,
        ARC,
        FLECHES,
        POTION_VITESSE,
        POTION_SAUT,
        POTION_INVISIBILITE,
        POMME,
        TNT,
        BOULE_DE_FEU,
        PERLE,
        OEUF_PONT,
        ECHELLE
    }

    /**
     * Un article.
     *
     * @param id        identifiant stable (banc de test, journal)
     * @param niveau    pour une armure, une épée ou un outil : son niveau ; 0 sinon
     * @param quantite  combien on en reçoit
     */
    public record Article(String id, Rayon rayon, Sorte sorte, int niveau, String nom, Material icone, int quantite,
                          Ressource ressource, int prix, List<String> description) {

        public Article {
            description = List.copyOf(description);
        }

        /** « 4 fer ». */
        public String prixTexte() {
            return ressource.texte(prix);
        }
    }

    /** Ce que le joueur possède déjà (ce qui compte pour racheter). */
    public record Possessions(int armure, int epee, int pioche, int hache, boolean cisailles) {
        public static Possessions rien() {
            return new Possessions(0, 0, 0, 0, false);
        }
    }

    /** La réponse à un achat. */
    public enum Verdict {
        OK,
        /** Pas assez de la ressource demandée. */
        PAS_ASSEZ,
        /** Il a déjà ce niveau (ou mieux). */
        DEJA,
        /** Déjà au niveau le plus haut. */
        MAX
    }

    private static final List<Article> ARTICLES = new ArrayList<>();

    private static void ajouter(String id, Rayon r, Sorte s, int niveau, String nom, Material icone, int n,
                                Ressource res, int prix, String... desc) {
        ARTICLES.add(new Article(id, r, s, niveau, nom, icone, n, res, prix, List.of(desc)));
    }

    static {
        // Blocs
        ajouter("laine", Rayon.BLOCS, Sorte.LAINE, 0, "Laine", Material.WHITE_WOOL, 16, Ressource.FER, 4,
                "De la couleur de ton équipe.", "Parfaite pour faire des ponts.");
        ajouter("terre_cuite", Rayon.BLOCS, Sorte.BLOC, 0, "Terre cuite", Material.TERRACOTTA, 16, Ressource.FER, 12,
                "Plus solide que la laine.");
        ajouter("verre", Rayon.BLOCS, Sorte.VERRE, 0, "Verre trempé", Material.WHITE_STAINED_GLASS, 4, Ressource.FER, 12,
                "Les explosions ne le cassent pas.");
        ajouter("planches", Rayon.BLOCS, Sorte.BLOC, 0, "Planches", Material.OAK_PLANKS, 16, Ressource.OR, 4,
                "Solide, surtout contre la pioche.");
        ajouter("pierre_end", Rayon.BLOCS, Sorte.BLOC, 0, "Pierre de l'End", Material.END_STONE, 12, Ressource.FER, 24,
                "Résiste bien aux explosions.");
        ajouter("echelles", Rayon.BLOCS, Sorte.ECHELLE, 0, "Échelles", Material.LADDER, 8, Ressource.FER, 4,
                "Pour grimper le long d'un mur.");
        ajouter("obsidienne", Rayon.BLOCS, Sorte.BLOC, 0, "Obsidienne", Material.OBSIDIAN, 4, Ressource.EMERAUDE, 4,
                "Le meilleur rempart pour ton lit.");
        // Armes
        ajouter("epee_pierre", Rayon.ARMES, Sorte.EPEE, 1, "Épée en pierre", Material.STONE_SWORD, 1, Ressource.FER, 10,
                "Remplace ton épée en bois.");
        ajouter("epee_fer", Rayon.ARMES, Sorte.EPEE, 2, "Épée en fer", Material.IRON_SWORD, 1, Ressource.OR, 7,
                "Remplace ton épée.");
        ajouter("epee_diamant", Rayon.ARMES, Sorte.EPEE, 3, "Épée en diamant", Material.DIAMOND_SWORD, 1,
                Ressource.EMERAUDE, 4, "Remplace ton épée.");
        ajouter("baton", Rayon.ARMES, Sorte.BATON_RECUL, 0, "Bâton de recul", Material.STICK, 1, Ressource.OR, 5,
                "Recul I : envoie les autres dans le vide !");
        // Armures (jambières et bottes ; le casque et le plastron en cuir de l'équipe sont donnés)
        ajouter("armure_mailles", Rayon.ARMURES, Sorte.ARMURE, 1, "Armure en mailles", Material.CHAINMAIL_BOOTS, 1,
                Ressource.FER, 24, "Jambières et bottes, gardées", "quand tu réapparais.");
        ajouter("armure_fer", Rayon.ARMURES, Sorte.ARMURE, 2, "Armure en fer", Material.IRON_BOOTS, 1, Ressource.OR, 12,
                "Jambières et bottes, gardées", "quand tu réapparais.");
        ajouter("armure_diamant", Rayon.ARMURES, Sorte.ARMURE, 3, "Armure en diamant", Material.DIAMOND_BOOTS, 1,
                Ressource.EMERAUDE, 6, "Jambières et bottes, gardées", "quand tu réapparais.");
        // Outils
        ajouter("pioche_1", Rayon.OUTILS, Sorte.PIOCHE, 1, "Pioche en bois", Material.WOODEN_PICKAXE, 1, Ressource.FER, 10,
                "Efficacité I.", "Tu perds un niveau en mourant.");
        ajouter("pioche_2", Rayon.OUTILS, Sorte.PIOCHE, 2, "Pioche en fer", Material.IRON_PICKAXE, 1, Ressource.FER, 10,
                "Efficacité II.", "Tu perds un niveau en mourant.");
        ajouter("pioche_3", Rayon.OUTILS, Sorte.PIOCHE, 3, "Pioche en or", Material.GOLDEN_PICKAXE, 1, Ressource.OR, 3,
                "Efficacité III, Hâte de la mine.", "Tu perds un niveau en mourant.");
        ajouter("pioche_4", Rayon.OUTILS, Sorte.PIOCHE, 4, "Pioche en diamant", Material.DIAMOND_PICKAXE, 1, Ressource.OR, 6,
                "Efficacité III.", "Tu perds un niveau en mourant.");
        ajouter("hache_1", Rayon.OUTILS, Sorte.HACHE, 1, "Hache en bois", Material.WOODEN_AXE, 1, Ressource.FER, 10,
                "Efficacité I : pour les planches.", "Tu perds un niveau en mourant.");
        ajouter("hache_2", Rayon.OUTILS, Sorte.HACHE, 2, "Hache en pierre", Material.STONE_AXE, 1, Ressource.FER, 10,
                "Efficacité I.", "Tu perds un niveau en mourant.");
        ajouter("hache_3", Rayon.OUTILS, Sorte.HACHE, 3, "Hache en fer", Material.IRON_AXE, 1, Ressource.OR, 3,
                "Efficacité II.", "Tu perds un niveau en mourant.");
        ajouter("hache_4", Rayon.OUTILS, Sorte.HACHE, 4, "Hache en diamant", Material.DIAMOND_AXE, 1, Ressource.OR, 6,
                "Efficacité III.", "Tu perds un niveau en mourant.");
        ajouter("cisailles", Rayon.OUTILS, Sorte.CISAILLES, 0, "Cisailles", Material.SHEARS, 1, Ressource.FER, 20,
                "Coupent la laine en un clin d'œil.", "Gardées quand tu réapparais.");
        // Arcs
        ajouter("arc", Rayon.ARCS, Sorte.ARC, 1, "Arc", Material.BOW, 1, Ressource.OR, 12, "Pour viser de loin.");
        ajouter("arc_puissance", Rayon.ARCS, Sorte.ARC, 2, "Arc puissant", Material.BOW, 1, Ressource.OR, 20,
                "Puissance I.");
        ajouter("fleches", Rayon.ARCS, Sorte.FLECHES, 0, "Flèches", Material.ARROW, 8, Ressource.OR, 2,
                "Il faut bien tirer quelque chose.");
        // Potions
        ajouter("potion_vitesse", Rayon.POTIONS, Sorte.POTION_VITESSE, 0, "Potion de vitesse", Material.POTION, 1,
                Ressource.EMERAUDE, 1, "Vitesse II pendant 45 secondes.");
        ajouter("potion_saut", Rayon.POTIONS, Sorte.POTION_SAUT, 0, "Potion de saut", Material.POTION, 1,
                Ressource.EMERAUDE, 1, "Saut IV pendant 45 secondes.");
        ajouter("potion_invisibilite", Rayon.POTIONS, Sorte.POTION_INVISIBILITE, 0, "Potion d'invisibilité",
                Material.POTION, 1, Ressource.EMERAUDE, 2, "Invisible pendant 30 secondes", "(ton armure se voit !).");
        // Utilitaires
        ajouter("pomme", Rayon.UTILES, Sorte.POMME, 0, "Pomme dorée", Material.GOLDEN_APPLE, 1, Ressource.OR, 3,
                "Redonne de la vie, vite.");
        ajouter("tnt", Rayon.UTILES, Sorte.TNT, 0, "TNT", Material.TNT, 1, Ressource.OR, 4,
                "S'allume toute seule une fois posée.", "Casse les blocs posés par les joueurs.");
        ajouter("boule_de_feu", Rayon.UTILES, Sorte.BOULE_DE_FEU, 0, "Boule de feu", Material.FIRE_CHARGE, 1, Ressource.FER,
                40, "Clic droit : lance-la !", "Explose et repousse tout le monde.");
        ajouter("perle", Rayon.UTILES, Sorte.PERLE, 0, "Perle de l'Ender", Material.ENDER_PEARL, 1, Ressource.EMERAUDE, 4,
                "Téléporte-toi là où elle tombe.");
        ajouter("oeuf_pont", Rayon.UTILES, Sorte.OEUF_PONT, 0, "Œuf-pont", Material.EGG, 1, Ressource.EMERAUDE, 1,
                "Lance-le : il pose un pont de laine", "derrière lui !");
    }

    private Boutique() {
    }

    /** Tous les articles, dans l'ordre du menu. */
    public static List<Article> articles() {
        return List.copyOf(ARTICLES);
    }

    /** Les articles d'un rayon (pour la pioche et la hache, tous les niveaux : le menu ne montre que le suivant). */
    public static List<Article> rayon(Rayon r) {
        return ARTICLES.stream().filter(a -> a.rayon() == r).toList();
    }

    public static @Nullable Article article(String id) {
        for (Article a : ARTICLES) {
            if (a.id().equals(id)) {
                return a;
            }
        }
        return null;
    }

    /**
     * L'article d'une sorte d'outil à proposer à ce joueur : le niveau au-dessus du sien, ou null s'il a déjà le plus
     * haut.
     */
    public static @Nullable Article suivant(Sorte outil, int niveauActuel) {
        for (Article a : ARTICLES) {
            if (a.sorte() == outil && a.niveau() == niveauActuel + 1) {
                return a;
            }
        }
        return null;
    }

    /** Niveau le plus haut d'une sorte d'objet à niveaux. */
    public static int niveauMax(Sorte s) {
        return ARTICLES.stream().filter(a -> a.sorte() == s).mapToInt(Article::niveau).max().orElse(0);
    }

    /**
     * Ce joueur peut-il acheter cet article ?
     *
     * @param aDeLaRessource combien il a de la ressource demandée
     */
    public static Verdict verdict(Article a, Possessions p, int aDeLaRessource) {
        switch (a.sorte()) {
            case ARMURE -> {
                if (p.armure() >= a.niveau()) {
                    return Verdict.DEJA;
                }
            }
            case EPEE -> {
                if (p.epee() >= a.niveau()) {
                    return Verdict.DEJA;
                }
            }
            case PIOCHE, HACHE -> {
                int now = a.sorte() == Sorte.PIOCHE ? p.pioche() : p.hache();
                if (now >= niveauMax(a.sorte())) {
                    return Verdict.MAX;
                }
                if (now >= a.niveau() || a.niveau() != now + 1) {
                    return Verdict.DEJA;
                }
            }
            case CISAILLES -> {
                if (p.cisailles()) {
                    return Verdict.DEJA;
                }
            }
            default -> {
            }
        }
        return aDeLaRessource >= a.prix() ? Verdict.OK : Verdict.PAS_ASSEZ;
    }

    /** Ce qu'il possède après l'achat. */
    public static Possessions apres(Article a, Possessions p) {
        return switch (a.sorte()) {
            case ARMURE -> new Possessions(Math.max(p.armure(), a.niveau()), p.epee(), p.pioche(), p.hache(), p.cisailles());
            case EPEE -> new Possessions(p.armure(), Math.max(p.epee(), a.niveau()), p.pioche(), p.hache(), p.cisailles());
            case PIOCHE -> new Possessions(p.armure(), p.epee(), a.niveau(), p.hache(), p.cisailles());
            case HACHE -> new Possessions(p.armure(), p.epee(), p.pioche(), a.niveau(), p.cisailles());
            case CISAILLES -> new Possessions(p.armure(), p.epee(), p.pioche(), p.hache(), true);
            default -> p;
        };
    }

    /**
     * Ce qu'il garde en réapparaissant : l'armure et les cisailles ; l'épée redevient en bois ; la pioche et la hache
     * perdent un niveau (sans disparaître).
     */
    public static Possessions apresLaMort(Possessions p) {
        return new Possessions(p.armure(), 0, p.pioche() > 1 ? p.pioche() - 1 : p.pioche(),
                p.hache() > 1 ? p.hache() - 1 : p.hache(), p.cisailles());
    }
}
