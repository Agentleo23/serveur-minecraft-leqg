package fr.leqg.social.voice;

import fr.leqg.core.Diagnostics;
import fr.leqg.core.Msg;
import fr.leqg.core.ResourcePackSettings;
import fr.leqg.core.TextUtil;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;

import java.net.URI;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le pack de ressources LEQG (talkie-walkie en 3D), proposé à chaque joueur à la connexion (config.yml,
 * {@code pack-de-ressources}).
 *
 * <p>Il passe par l'API « plusieurs packs » de Paper ({@code sendResourcePacks} avec {@code replace(false)}) : il
 * s'AJOUTE au pack de server.properties (celui de Dungeons and Taverns, s'il est mis) au lieu de le remplacer. Son
 * identifiant est fixe ({@link ResourcePackSettings#PACK_ID}) : à chaque connexion, Minecraft reconnaît le même pack
 * et ne le retélécharge que si son empreinte a changé.</p>
 *
 * <p>Bon à savoir (vérifié dans le jeu 26.3) : Minecraft pose UNE question par serveur. Si le pack de
 * server.properties arrive d'abord, la réponse du joueur vaut aussi pour celui-ci (« Oui » : les deux sont chargés ;
 * « Non » : aucun des deux, sauf pack obligatoire). La réponse est retenue pour le serveur (liste Multijoueur →
 * Modifier → « Packs de ressources »).</p>
 *
 * <p>Thread principal uniquement.</p>
 */
final class ResourcePackOffer {

    private final VoiceModule module;
    private volatile ResourcePackSettings settings = ResourcePackSettings.defaults();
    /** Dernier état connu du pack LEQG de chaque joueur connecté (absent = pas encore de réponse). */
    private final Map<UUID, Status> statuses = new ConcurrentHashMap<>();

    ResourcePackOffer(VoiceModule module) {
        this.module = module;
    }

    /** Relit config.yml (les avertissements sont déjà dans la console et dans /leqg diag config). */
    void reload() {
        settings = ResourcePackSettings.load(module.plugin().getConfig(), w -> {
        });
    }

    ResourcePackSettings settings() {
        return settings;
    }

    /** true si ce joueur a chargé le pack LEQG (il voit le talkie-walkie en 3D). */
    boolean isLoaded(UUID player) {
        return statuses.get(player) == Status.SUCCESSFULLY_LOADED;
    }

    /** À la connexion : propose le pack (s'il est activé et bien réglé). */
    void offer(Player player) {
        ResourcePackSettings s = settings;
        if (!s.usable()) {
            return;
        }
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(ResourcePackSettings.PACK_ID, URI.create(s.url()), s.sha1());
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .replace(false) // s'ajoute au pack de server.properties, sans l'enlever
                .required(s.required())
                .prompt(Msg.mm(s.prompt())));
        module.context().debug(() -> "Pack de ressources LEQG proposé à " + player.getName() + " (" + s.url() + ")");
    }

    void forget(UUID player) {
        statuses.remove(player);
    }

    /** Réponse du jeu d'un joueur (seulement pour le pack LEQG). */
    void onStatus(PlayerResourcePackStatusEvent event) {
        if (!ResourcePackSettings.PACK_ID.equals(event.getID())) {
            return; // un autre pack (celui de server.properties…)
        }
        Player p = event.getPlayer();
        Status status = event.getStatus();
        statuses.put(p.getUniqueId(), status);
        switch (status) {
            case SUCCESSFULLY_LOADED -> module.context().debug(() -> p.getName() + " a chargé le pack de ressources LEQG");
            case DECLINED -> {
                module.context().debug(() -> p.getName() + " a refusé le pack de ressources LEQG");
                kickIfRequired(p, "<gold>Le pack de ressources LEQG est obligatoire sur ce serveur.</gold><newline>"
                        + "<gray>Dans la liste Multijoueur, sélectionne le serveur, puis <white>Modifier</white> →"
                        + " <white>Packs de ressources : Activés</white>, et reconnecte-toi.");
            }
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> {
                module.context().debug(() -> "Pack de ressources LEQG : " + status + " chez " + p.getName()
                        + " (adresse ou empreinte de config.yml ? réseau du joueur ?)");
                if (!kickIfRequired(p, "<gold>Le pack de ressources LEQG n'a pas pu se télécharger.</gold><newline>"
                        + "<gray>Reconnecte-toi pour réessayer ; si ça recommence, préviens l'admin.")) {
                    module.msg().send(p, "<yellow>Le pack LEQG n'a pas pu se télécharger :</yellow> <gray>ton"
                            + " talkie-walkie garde l'apparence d'un éclat d'écho (il marche quand même). Reconnecte-toi"
                            + " pour réessayer ; si ça recommence, préviens l'admin.");
                }
            }
            case DISCARDED -> module.context().debug(() -> "Pack de ressources LEQG retiré chez " + p.getName());
            default -> {
                // ACCEPTED, DOWNLOADED : étapes intermédiaires
            }
        }
        if (status != Status.ACCEPTED && status != Status.DOWNLOADED) {
            module.refreshRadios(p); // lueur et modèle 3D d'après la réponse
        }
    }

    private boolean kickIfRequired(Player p, String reason) {
        if (!settings.required()) {
            return false;
        }
        p.kick(Msg.mm(reason));
        return true;
    }

    /** {@code leqg diag voice} : réglages du pack et réponses des joueurs connectés. */
    void diagnose(Diagnostics d) {
        ResourcePackSettings s = settings;
        if (!s.enabled()) {
            d.info("Pack de ressources LEQG désactivé (config.yml) : le talkie-walkie ressemble à un éclat d'écho");
            return;
        }
        if (s.problem() != null) {
            d.warn("Pack de ressources LEQG non proposé : " + s.problem() + " (config.yml)");
            return;
        }
        boolean shipped = s.url().equals(ResourcePackSettings.DEFAULT_URL) && s.sha1().equals(ResourcePackSettings.DEFAULT_SHA1);
        d.ok("Pack de ressources LEQG proposé à la connexion (" + (s.required() ? "obligatoire" : "facultatif") + ") — "
                + (shipped ? "celui de cette version" : "adresse et empreinte personnalisées") + " : " + s.url()
                + " (SHA-1 " + s.sha1() + ")");
        Map<Status, Integer> counts = new EnumMap<>(Status.class);
        int waiting = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Status st = statuses.get(p.getUniqueId());
            if (st == null) {
                waiting++;
            } else {
                counts.merge(st, 1, Integer::sum);
            }
        }
        int loaded = counts.getOrDefault(Status.SUCCESSFULLY_LOADED, 0);
        int declined = counts.getOrDefault(Status.DECLINED, 0);
        int failed = counts.getOrDefault(Status.FAILED_DOWNLOAD, 0) + counts.getOrDefault(Status.INVALID_URL, 0)
                + counts.getOrDefault(Status.FAILED_RELOAD, 0);
        int pending = waiting + counts.getOrDefault(Status.ACCEPTED, 0) + counts.getOrDefault(Status.DOWNLOADED, 0)
                + counts.getOrDefault(Status.DISCARDED, 0);
        String line = "Joueurs connectés : " + TextUtil.count(loaded, "avec le pack", "avec le pack") + ", "
                + TextUtil.count(declined, "l'a refusé", "l'ont refusé") + ", "
                + TextUtil.count(failed, "échec de téléchargement", "échecs de téléchargement") + ", "
                + TextUtil.count(pending, "sans réponse", "sans réponse");
        if (failed > 0) {
            d.warn(line + " — un échec chez tout le monde : vérifie l'adresse et l'empreinte (config.yml)");
        } else {
            d.info(line);
        }
    }
}
