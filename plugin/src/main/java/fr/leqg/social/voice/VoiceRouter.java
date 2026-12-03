package fr.leqg.social.voice;

import fr.leqg.core.SpyService;
import fr.leqg.social.voice.VoiceSnapshot.PlayerVoiceState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Routage d'un paquet micro : QUI reçoit QUOI (logique pure, testée unitairement).
 *
 * <p>Pour chaque paquet reçu d'un émetteur, Simple Voice Chat (SVC) fait déjà son propre routage
 * « normal » (proximité, groupes). Ce routeur décide uniquement des envois SUPPLÉMENTAIRES de LEQG :</p>
 * <ol>
 *   <li><b>muet</b> : émetteur réduit au silence par la modération → le paquet est annulé, personne ne l'entend ;</li>
 *   <li><b>radio</b> : l'émetteur tient un talkie-walkie allumé sur F → tous ceux qui ont une radio allumée
 *       sur F (règles de dimension / portée / groupes isolés, et « ignorer si proche » contre l'écho) ;</li>
 *   <li><b>écoute admin</b> : chaque admin en mode écoute qui doit entendre cet émetteur, s'il ne l'entend
 *       pas déjà normalement ni par la radio ;</li>
 *   <li><b>salon d'un mini-jeu</b> ({@link PlayerVoiceState#salle()}) : le paquet est annulé et renvoyé aux seuls
 *       joueurs du même salon (Loup-Garou en rond : les loups la nuit, les morts) ;</li>
 *   <li><b>mort du Loup-Garou</b> ({@link PlayerVoiceState#ghost()}) : le paquet est annulé (les vivants ne
 *       l'entendent plus) et renvoyé tel quel aux autres morts du jeu, où qu'ils soient, et à l'écoute admin
 *       (§ 7.3 de LOUP-GAROU.md).</li>
 * </ol>
 *
 * <p>Un participant du jeu ({@link PlayerVoiceState#gameLocked()}) n'est jamais un admin en écoute : l'écoute lui
 * est refusée (§ 7.6), et ce routeur ne lui relaie rien par ce chemin même si elle restait allumée.</p>
 *
 * <p>Règles « entend normalement » reproduites d'après le serveur SVC 2.6.27 (Server#processMicPacket) :
 * même groupe → oui ; émetteur dans un groupe non ouvert → seuls les membres l'entendent ; sinon
 * proximité (même monde, distance ≤ distance vocale, ou distance de chuchotement), sauf si le récepteur
 * est dans un groupe isolé.</p>
 *
 * <p>THREAD : appelé depuis le thread réseau de SVC ; ne lit que des données immuables (instantané)
 * ou thread-safe ({@link SpyService}, {@link Links}).</p>
 */
public final class VoiceRouter {

    /** Types de groupes vocaux SVC. */
    public enum GroupKind { NORMAL, OPEN, ISOLATED }

    /** Informations du serveur vocal pour un paquet donné (adaptateur SVC en prod, faux objet en test). */
    public interface Links {
        /** Le joueur peut-il recevoir du son ? (mod installé, connecté au vocal, vocal non désactivé) */
        boolean canReceive(UUID player);

        /** Groupe vocal du joueur, ou null. */
        @Nullable UUID groupOf(UUID player);

        /** Type du groupe, ou null s'il n'existe plus. */
        @Nullable GroupKind groupKind(UUID group);
    }

    /**
     * Réglages du routage (copie immuable de la config + distances SVC).
     *
     * @param voiceDistance   distance vocale SVC (max_voice_distance)
     * @param whisperDistance distance de chuchotement SVC (whisper_distance)
     * @param radioEnabled    radio active
     * @param crossDimension  la radio passe d'un monde à l'autre
     * @param radioRange      portée max de la radio dans un même monde (≤ 0 = illimitée)
     * @param ignoreIfNearby  ne pas envoyer la radio à qui entend déjà l'émetteur de vive voix
     * @param spyEnabled      écoute admin active
     */
    public record Settings(double voiceDistance, double whisperDistance, boolean radioEnabled, boolean crossDimension,
                           double radioRange, boolean ignoreIfNearby, boolean spyEnabled) {
    }

    /**
     * Résultat du routage.
     *
     * @param cancel         annuler le paquet (émetteur muet) : SVC ne le diffuse alors à personne
     * @param radioFrequency fréquence émise (0 = l'émetteur n'émet pas à la radio)
     * @param radioReceivers récepteurs de la radio (son traité « talkie-walkie »)
     * @param spyReceivers   admins en écoute qui reçoivent le son brut
     * @param ghostReceivers autres morts du jeu qui reçoivent le son brut d'un mort (canal « au-delà »)
     * @param nearReceivers  joueurs hors du jeu, à portée de voix d'un parti du jeu : ils l'entendent comme d'habitude
     *                       (son de proximité attaché à l'émetteur), alors que le paquet est annulé pour les autres
     */
    public record Route(boolean cancel, int radioFrequency, List<UUID> radioReceivers, List<UUID> spyReceivers,
                        List<UUID> ghostReceivers, List<UUID> nearReceivers) {

        public static final Route NONE = new Route(false, 0, List.of(), List.of(), List.of(), List.of());
        public static final Route MUTED = new Route(true, 0, List.of(), List.of(), List.of(), List.of());

        public Route(boolean cancel, int radioFrequency, List<UUID> radioReceivers, List<UUID> spyReceivers,
                     List<UUID> ghostReceivers) {
            this(cancel, radioFrequency, radioReceivers, spyReceivers, ghostReceivers, List.of());
        }

        public Route(boolean cancel, int radioFrequency, List<UUID> radioReceivers, List<UUID> spyReceivers) {
            this(cancel, radioFrequency, radioReceivers, spyReceivers, List.of());
        }

        public boolean isTransmitting() {
            return radioFrequency != 0;
        }
    }

    private VoiceRouter() {
    }

    /**
     * Calcule le routage d'un paquet micro.
     *
     * @param sender       émetteur
     * @param senderMuted  émetteur réduit au silence (MuteService)
     * @param whispering   l'émetteur chuchote
     * @param snapshot     instantané courant
     * @param links        état du vocal (connexions, groupes)
     * @param spy          écoute admin
     * @param settings     réglages
     */
    public static Route route(UUID sender, boolean senderMuted, boolean whispering, VoiceSnapshot snapshot,
                              Links links, SpyService spy, Settings settings) {
        if (senderMuted) {
            return Route.MUTED;
        }
        PlayerVoiceState s = snapshot.get(sender);
        if (s == null) {
            return Route.NONE; // joueur inconnu de l'instantané (vient d'arriver) : routage SVC normal seulement
        }
        if (s.salle() != null) {
            return salleRoute(s, whispering, snapshot, links, spy, settings);
        }
        if (s.ghost()) {
            return ghostRoute(s, whispering, snapshot, links, spy, settings);
        }

        int frequency = 0;
        List<UUID> radio = List.of();
        if (settings.radioEnabled() && s.radioCapable() && s.isTransmitting()) {
            frequency = s.transmitFrequency();
            radio = radioReceivers(s, whispering, snapshot, links, settings);
        }

        List<UUID> spies = List.of();
        if (settings.spyEnabled() && spy != null) {
            spies = spyReceivers(s, whispering, snapshot, links, spy, settings, radio);
        }
        if (frequency == 0 && spies.isEmpty()) {
            return Route.NONE;
        }
        return new Route(false, frequency, radio, spies);
    }

    private static List<UUID> radioReceivers(PlayerVoiceState s, boolean whispering, VoiceSnapshot snapshot,
                                             Links links, Settings settings) {
        int f = s.transmitFrequency();
        List<UUID> out = null;
        UUID senderGroup = null;
        boolean senderGroupKnown = false;
        double range2 = settings.radioRange() > 0 ? settings.radioRange() * settings.radioRange() : -1;
        for (PlayerVoiceState r : snapshot.all()) {
            if (r.id().equals(s.id()) || !r.radioCapable() || !r.listening().contains(f)) {
                continue;
            }
            boolean sameWorld = r.sameWorld(s);
            if (!sameWorld && !settings.crossDimension()) {
                continue;
            }
            if (sameWorld && range2 > 0 && r.distanceSquared(s) > range2) {
                continue;
            }
            if (!links.canReceive(r.id())) {
                continue;
            }
            if (!senderGroupKnown) {
                senderGroup = links.groupOf(s.id());
                senderGroupKnown = true;
            }
            UUID rGroup = links.groupOf(r.id());
            if (rGroup != null && !rGroup.equals(senderGroup) && links.groupKind(rGroup) == GroupKind.ISOLATED) {
                continue; // il a choisi un groupe isolé : on respecte (comme les canaux statiques de SVC)
            }
            if (settings.ignoreIfNearby() && hearsNormally(s, r, whispering, links, settings)) {
                continue; // il l'entend déjà de vive voix : pas d'écho
            }
            if (out == null) {
                out = new ArrayList<>(4);
            }
            out.add(r.id());
        }
        return out == null ? List.of() : List.copyOf(out);
    }

    /**
     * Un mort du jeu parle : personne ne l'entend en proximité, les autres morts et l'écoute le reçoivent. Un parti
     * ({@link PlayerVoiceState#free()}) est entendu en plus, normalement, de ceux qui ne jouent pas et sont à portée.
     */
    /**
     * Salon d'un mini-jeu (Loup-Garou en rond) : le paquet est annulé (personne ne l'entend en proximité) et renvoyé
     * tel quel aux autres joueurs du même salon, et à l'écoute admin (annoncée comme d'habitude).
     */
    /**
     * Ce salon entend-il celui-là ? Le même salon, ou un salon des morts ({@code <partie>/morts}) qui entend tous les
     * salons de sa partie ({@code <partie>/…}) : les morts écoutent la partie, personne ne les entend.
     */
    public static boolean entend(@org.jetbrains.annotations.Nullable String recepteur, String emetteur) {
        if (recepteur == null) {
            return false;
        }
        if (recepteur.equals(emetteur)) {
            return true;
        }
        if (!recepteur.endsWith(MORTS)) {
            return false;
        }
        String partie = recepteur.substring(0, recepteur.length() - MORTS.length() + 1); // « <partie>/ »
        return emetteur.startsWith(partie);
    }

    /** La fin du nom du salon des morts d'une partie. */
    public static final String MORTS = "/morts";

    private static Route salleRoute(PlayerVoiceState s, boolean whispering, VoiceSnapshot snapshot, Links links,
                                    SpyService spy, Settings settings) {
        List<UUID> membres = null;
        for (PlayerVoiceState r : snapshot.all()) {
            if (r.id().equals(s.id()) || !entend(r.salle(), s.salle()) || !links.canReceive(r.id())) {
                continue;
            }
            if (membres == null) {
                membres = new ArrayList<>(4);
            }
            membres.add(r.id());
        }
        List<UUID> spies = List.of();
        if (settings.spyEnabled() && spy != null) {
            spies = spyReceivers(s, whispering, snapshot, links, spy, settings, List.of(), true);
        }
        return new Route(true, 0, List.of(), spies, membres == null ? List.of() : List.copyOf(membres), List.of());
    }

    private static Route ghostRoute(PlayerVoiceState s, boolean whispering, VoiceSnapshot snapshot, Links links,
                                    SpyService spy, Settings settings) {
        List<UUID> ghosts = null;
        List<UUID> near = null;
        for (PlayerVoiceState r : snapshot.all()) {
            if (r.id().equals(s.id()) || !links.canReceive(r.id())) {
                continue;
            }
            if (r.ghost()) {
                if (ghosts == null) {
                    ghosts = new ArrayList<>(4);
                }
                ghosts.add(r.id());
            } else if (s.free() && !r.gameLocked() && hearsNormally(s, r, whispering, links, settings)) {
                if (near == null) {
                    near = new ArrayList<>(4);
                }
                near.add(r.id());
            }
        }
        List<UUID> nearList = near == null ? List.of() : List.copyOf(near);
        List<UUID> spies = List.of();
        if (settings.spyEnabled() && spy != null) {
            // un admin hors du jeu qui l'entend déjà de près (parti) n'est pas doublé par l'écoute
            spies = spyReceivers(s, whispering, snapshot, links, spy, settings, nearList, true);
        }
        return new Route(true, 0, List.of(), spies, ghosts == null ? List.of() : List.copyOf(ghosts), nearList);
    }

    private static List<UUID> spyReceivers(PlayerVoiceState s, boolean whispering, VoiceSnapshot snapshot, Links links,
                                           SpyService spy, Settings settings, List<UUID> radioReceivers) {
        return spyReceivers(s, whispering, snapshot, links, spy, settings, radioReceivers, false);
    }

    /** @param cancelled le paquet est annulé pour la proximité : l'admin ne l'entend pas « déjà » de près */
    private static List<UUID> spyReceivers(PlayerVoiceState s, boolean whispering, VoiceSnapshot snapshot, Links links,
                                           SpyService spy, Settings settings, List<UUID> radioReceivers,
                                           boolean cancelled) {
        List<UUID> admins = spy.spies();
        if (admins.isEmpty()) {
            return List.of();
        }
        List<UUID> out = null;
        for (UUID admin : admins) {
            if (admin.equals(s.id()) || !spy.shouldHear(admin, s.id()) || radioReceivers.contains(admin)) {
                continue;
            }
            PlayerVoiceState a = snapshot.get(admin);
            if (a == null || !links.canReceive(admin) || a.gameLocked() || a.salle() != null) {
                continue; // admin hors ligne, sans vocal, ou qui joue au Loup-Garou, en survie ou en rond (pas d'écoute pour lui)
            }
            if (!cancelled && hearsNormally(s, a, whispering, links, settings)) {
                continue; // il l'entend déjà : ne pas doubler la voix
            }
            if (out == null) {
                out = new ArrayList<>(2);
            }
            out.add(admin);
        }
        return out == null ? List.of() : List.copyOf(out);
    }

    /**
     * {@code r} entend-il {@code s} par le routage normal de SVC (groupe ou proximité) ?
     * (Les spectateurs et l'événement VoiceDistanceEvent ne sont pas modélisés.)
     */
    public static boolean hearsNormally(PlayerVoiceState s, PlayerVoiceState r, boolean whispering, Links links,
                                        Settings settings) {
        UUID gs = links.groupOf(s.id());
        UUID gr = links.groupOf(r.id());
        if (gs != null && gs.equals(gr)) {
            return true;
        }
        if (gs != null) {
            GroupKind kind = links.groupKind(gs);
            // SVC : groupe introuvable → traité comme sans groupe ; groupe ouvert → proximité en plus
            if (kind != null && kind != GroupKind.OPEN) {
                return false;
            }
        }
        if (gr != null && links.groupKind(gr) == GroupKind.ISOLATED) {
            return false;
        }
        if (!s.sameWorld(r)) {
            return false;
        }
        double d = whispering ? settings.whisperDistance() : settings.voiceDistance();
        return r.distanceSquared(s) <= d * d;
    }
}
