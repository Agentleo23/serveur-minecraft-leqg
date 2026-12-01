package fr.leqg.social;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;

import java.util.Locale;

/**
 * Mise en forme des lignes de chat à partir des modèles MiniMessage de chat.yml.
 * THREAD-SAFE (MiniMessage l'est ; aucune API Bukkit) : utilisé par le rendu du chat asynchrone.
 *
 * <p>Le pseudo et le message des joueurs sont insérés comme composants ({@link Msg#c}) ou texte brut
 * ({@link Msg#p}) : jamais interprétés comme du MiniMessage.</p>
 */
final class ChatFormats {

    private ChatFormats() {
    }

    /** Pseudo cliquable (propose « /msg Pseudo ») avec infobulle. */
    static Component playerName(String name, Component display) {
        Component base = display == null ? Component.text(name) : display;
        return base.hoverEvent(HoverEvent.showText(Msg.mm("<gray>Clique pour écrire à <white><n></white> en privé",
                        Msg.p("n", name))))
                .clickEvent(ClickEvent.suggestCommand("/msg " + name + " "));
    }

    static Component proche(ChatSettings s, Component name, Component message) {
        return Msg.mm(s.formats().proche(), Msg.c("joueur", name), Msg.c("message", message),
                Msg.p("rayon", radiusText(s)));
    }

    static Component global(ChatSettings s, Component name, Component message) {
        return Msg.mm(s.formats().global(), Msg.c("joueur", name), Msg.c("message", message),
                Msg.p("rayon", radiusText(s)));
    }

    static Component ecoute(ChatSettings s, Component name, Component message, String distance) {
        return Msg.mm(s.formats().ecoute(), Msg.c("joueur", name), Msg.c("message", message),
                Msg.p("distance", distance), Msg.p("rayon", radiusText(s)));
    }

    static Component consoleProche(ChatSettings s, Component name, Component message, int hearers, int spies) {
        String who = spies > 0 ? hearers + " +" + spies + " écoute" : String.valueOf(hearers);
        return Msg.mm(s.formats().consoleProche(), Msg.c("joueur", name), Msg.c("message", message),
                Msg.p("auditeurs", who), Msg.p("rayon", radiusText(s)));
    }

    static Component consoleGlobal(ChatSettings s, Component name, Component message) {
        return Msg.mm(s.formats().consoleGlobal(), Msg.c("joueur", name), Msg.c("message", message),
                Msg.p("rayon", radiusText(s)));
    }

    /** Loup-Garou : un mort du jeu écrit aux autres morts (§ 7.3). */
    static Component auDela(Component name, Component message) {
        return Msg.mm("<dark_gray>☠ [Au-delà]</dark_gray> <gray><joueur></gray><dark_gray> : </dark_gray><gray><message>",
                Msg.c("joueur", name), Msg.c("message", message));
    }

    /** Pour l'écoute admin : le message d'un mort du jeu, marqué. */
    static Component auDelaMessage(Component message) {
        return Msg.mm("<dark_gray>☠ [Au-delà]</dark_gray> <message>", Msg.c("message", message));
    }

    static Component consoleAuDela(Component name, Component message, int morts) {
        return Msg.mm("[Au-delà] <joueur> : <message> (lu par <n>)", Msg.c("joueur", name), Msg.c("message", message),
                Msg.p("n", TextUtil.count(morts, "mort du jeu", "morts du jeu")));
    }

    /** « 48 » (ou « 32,5 » si non entier). */
    static String radiusText(ChatSettings s) {
        double r = s.proximity().radius();
        return r == Math.rint(r) ? String.valueOf((long) r) : String.format(Locale.FRANCE, "%.1f", r);
    }
}
