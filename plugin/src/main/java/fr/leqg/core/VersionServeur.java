package fr.leqg.core;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.function.Supplier;

/**
 * La version du serveur, montrée aux joueurs : au bout de la première ligne du MOTD (la liste des serveurs) et en bas
 * de la liste des joueurs (Tab). Le MOTD de server.properties n'est jamais modifié : la version est ajoutée à la
 * volée, à chaque ping. Si le MOTD contient déjà « {version} », c'est là qu'elle est écrite.
 */
public final class VersionServeur implements Listener {

    private final Supplier<String> leqg;
    private final Supplier<String> minecraft;

    public VersionServeur(Supplier<String> leqg, Supplier<String> minecraft) {
        this.leqg = leqg;
        this.minecraft = minecraft;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPing(PaperServerListPingEvent event) {
        try {
            String legacy = LegacyComponentSerializer.legacySection().serialize(event.motd());
            event.motd(LegacyComponentSerializer.legacySection().deserialize(motd(legacy, leqg.get())));
        } catch (RuntimeException ignored) {
            // un MOTD illisible reste tel quel : la liste des serveurs ne doit jamais casser
        }
    }

    /** Le MOTD avec la version (logique pure, testée) : « {version} » remplacé, sinon ajoutée à la 1re ligne. */
    public static String motd(String motd, String version) {
        String v = "v" + version;
        if (motd.contains("{version}")) {
            return motd.replace("{version}", v);
        }
        if (motd.contains("LEQG " + version) || motd.contains(v)) {
            return motd; // déjà là
        }
        int nl = motd.indexOf('\n');
        String first = nl < 0 ? motd : motd.substring(0, nl);
        String rest = nl < 0 ? "" : motd.substring(nl);
        return first + "§r §8· §7" + v + rest;
    }

    /** La ligne du bas de la liste des joueurs (MiniMessage) : « LEQG 2.3.1 · Minecraft 26.3 ». */
    public static String ligneTab(String version, String mc) {
        return "<dark_gray>LEQG " + version + " · Minecraft " + mc + "</dark_gray>";
    }

    /** Ajoute la ligne de la version sous un pied de liste (le pied lui-même peut être vide). */
    public Component sousLePied(Component pied) {
        Component ligne = Msg.mm(ligneTab(leqg.get(), minecraft.get()));
        return pied.equals(Component.empty()) ? ligne : pied.append(Component.newline()).append(ligne);
    }
}
