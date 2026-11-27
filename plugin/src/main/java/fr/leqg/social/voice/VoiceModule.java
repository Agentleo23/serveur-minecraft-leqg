package fr.leqg.social.voice;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Module;
import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;

/**
 * Module "voice" : intégration Simple Voice Chat — radio (talkie-walkie), écoute admin, mute vocal (STUB).
 *
 * <p>IMPORTANT : cette classe ne doit référencer AUCUNE classe de l'API Simple Voice Chat
 * (de.maxhenkel.*) dans ses champs/signatures : elle est chargée même si le plugin "voicechat"
 * est absent. Le code SVC vit dans des classes séparées, instanciées seulement si SVC est présent.</p>
 * Voir docs/dev/SPEC.md §Voice.
 */
public final class VoiceModule implements Module {

    private final LeqgPlugin plugin;

    public VoiceModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "voice";
    }

    @Override
    public void enable() {
        // TODO
    }

    /** true si Simple Voice Chat est présent et notre extension enregistrée. */
    public boolean isAvailable() {
        return false;
    }

    /** Joueurs qui parlent en ce moment (micro actif dans les ~500 dernières ms). Thread-safe. */
    public Set<UUID> currentSpeakers() {
        return Set.of();
    }

    /** true / false si on sait si le joueur a le mod vocal installé, null si inconnu. */
    public Boolean hasVoiceMod(Player player) {
        return null;
    }
}
