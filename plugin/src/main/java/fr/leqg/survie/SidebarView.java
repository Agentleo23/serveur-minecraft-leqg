package fr.leqg.survie;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.util.ArrayList;
import java.util.List;

/** Ce que montre le tableau latéral d'un joueur (logique pure, testée). */
final class SidebarView {

    /** Durée d'un jour de Minecraft, en ticks. */
    static final long TICKS_PER_DAY = 24000L;

    private SidebarView() {
    }

    /**
     * Ce dont dépend le tableau d'un joueur : tant que rien de tout cela ne change, rien n'est renvoyé au joueur.
     *
     * @param direction indice de {@link Directions#index}
     * @param biome     clé du biome (« minecraft:plains », « terralith:moonlight_grove »)
     * @param day       numéro du jour (1 = le premier jour du monde)
     * @param online    joueurs connectés sur le serveur
     */
    record Snapshot(int x, int y, int z, int direction, String biome, long day, int online) {
    }

    /** Numéro du jour (« Jour 1 » au premier jour) d'après le temps total du monde, en ticks. */
    static long dayNumber(long fullTime) {
        return Math.max(0, fullTime) / TICKS_PER_DAY + 1;
    }

    /** Balises des lignes du tableau : position, direction, biome (traduisible), jour, joueurs en ligne. */
    static TagResolver placeholders(Snapshot s) {
        return TagResolver.resolver(
                Msg.p("x", s.x()), Msg.p("y", s.y()), Msg.p("z", s.z()),
                Msg.p("direction", Directions.name(s.direction())), Msg.p("dir", Directions.abbreviation(s.direction())),
                Msg.c("biome", BiomeNames.component(s.biome())),
                Msg.p("jour", s.day()),
                Msg.p("en-ligne", s.online()), Msg.p("joueurs", TextUtil.count(s.online(), "joueur", "joueurs")));
    }

    /** Les lignes du tableau (au plus {@link SurvieSettings#MAX_LINES}) ; une ligne vide reste un espace visible. */
    static List<Component> lines(List<String> templates, Snapshot s) {
        TagResolver r = placeholders(s);
        List<Component> out = new ArrayList<>(Math.min(templates.size(), SurvieSettings.MAX_LINES));
        for (String t : templates) {
            if (out.size() >= SurvieSettings.MAX_LINES) {
                break;
            }
            out.add(t == null || t.isBlank() ? BLANK : Msg.mm(t, r));
        }
        return out;
    }

    /** Une ligne « vide » du tableau (un espace : une ligne sans texte afficherait le nom de son entrée). */
    static final Component BLANK = Component.text(" ");
}
