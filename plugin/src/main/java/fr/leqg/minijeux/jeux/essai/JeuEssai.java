package fr.leqg.minijeux.jeux.essai;

import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.monde.Dessin;
import fr.leqg.minijeux.monde.Generateur;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Le jeu d'essai du cadre des mini-jeux (pas un vrai jeu : caché aux joueurs par défaut, minijeux.yml
 * {@code jeux.essai.visible}) : une plateforme ronde au-dessus du vide, coups de poing permis, le dernier encore
 * dessus gagne. Il sert au banc de test (élimination dans le vide, spectateurs, gagnant, égalité au temps, arène
 * créée puis supprimée).
 */
public final class JeuEssai implements TypeDeJeu {

    /** Rayon de la plateforme. */
    static final int RAYON = 7;
    static final int SOL = 64;

    private final boolean visible;
    private final int dureeSec;

    public JeuEssai(boolean visible, int dureeSec) {
        this.visible = visible;
        this.dureeSec = dureeSec;
    }

    @Override
    public String id() {
        return "essai";
    }

    @Override
    public String nom() {
        return "Plateforme (essai)";
    }

    @Override
    public String description() {
        return "Jeu d'essai : reste sur la plateforme et pousse les autres dans le vide !";
    }

    @Override
    public Material icone() {
        return Material.WHITE_WOOL;
    }

    @Override
    public int minJoueurs() {
        return 2;
    }

    @Override
    public int maxJoueurs() {
        return 8;
    }

    @Override
    public Regles regles() {
        return new Regles(true, false, false, false, false, false, false, GameMode.ADVENTURE, dureeSec, true);
    }

    @Override
    public boolean visible() {
        return visible;
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        List<PlanArene.Point> spawns = new ArrayList<>();
        int n = Math.max(2, joueurs);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            double x = 0.5 + Math.cos(a) * (RAYON - 2);
            double z = 0.5 + Math.sin(a) * (RAYON - 2);
            float yaw = (float) Math.toDegrees(Math.atan2(-(0.5 - x), 0.5 - z)); // face au centre
            spawns.add(new PlanArene.Point(x, SOL + 1, z, yaw, 0f));
        }
        return new PlanArene(new Generateur(new Plateforme()), spawns,
                new PlanArene.Point(0.5, SOL + 12, 0.5, 0f, 60f), 0.5, 0.5, 64, SOL - 20, 1);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new Jeu(partie) {
        };
    }

    /** La plateforme ronde (logique pure, testée). */
    static final class Plateforme implements Dessin {
        @Override
        public int minX() {
            return -RAYON;
        }

        @Override
        public int maxX() {
            return RAYON;
        }

        @Override
        public int minY() {
            return SOL;
        }

        @Override
        public int maxY() {
            return SOL;
        }

        @Override
        public int minZ() {
            return -RAYON;
        }

        @Override
        public int maxZ() {
            return RAYON;
        }

        @Override
        public @Nullable Material bloc(int x, int y, int z) {
            if (y != SOL || x * x + z * z > RAYON * RAYON) {
                return null;
            }
            return (x * x + z * z) <= 4 ? Material.LIGHT_BLUE_WOOL : Material.WHITE_WOOL;
        }
    }
}
