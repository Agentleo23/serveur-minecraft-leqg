package fr.leqg.discord;

import org.jetbrains.annotations.Nullable;

import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Les codes de liaison (docs/dev/DISCORD.md § 4.1) — logique pure, testée.
 *
 * <ul>
 *   <li>En jeu, {@code /discord lier} donne un code de 6 caractères (alphabet sans confusion, ni O/0 ni I/1/L),
 *       valable {@code duree} (10 min par défaut), à usage unique ; un nouveau code annule l'ancien du même joueur.</li>
 *   <li>Le joueur le tape sur Discord ({@code /minecraft lier code:…}) ; tirets, espaces et minuscules acceptés.</li>
 *   <li>5 codes faux par compte Discord et par heure au plus ; 30 codes faux par heure en tout : au-delà, plus aucune
 *       liaison pendant 1 h (même un bot compromis ne devine pas un code parmi 31⁶ ≈ 887 millions).</li>
 * </ul>
 *
 * <p>En mémoire seulement : un redémarrage efface les codes (on en redemande un). Thread principal (synchronisé par
 * prudence).</p>
 */
final class CodesLiaison {

    static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final int LONGUEUR = 6;
    static final int ESSAIS_PAR_DISCORD = 5;
    static final int ESSAIS_EN_TOUT = 30;
    static final long HEURE_MS = 3_600_000L;

    /** Un code donné à un joueur. */
    record Code(String code, UUID uuid, String pseudo, long expire) {
    }

    enum Refus {
        /** Code mal écrit, inconnu, expiré ou déjà utilisé (une seule réponse : rien n'est révélé). */
        CODE,
        /** 5 codes faux pour ce compte Discord dans l'heure. */
        TROP_ESSAIS,
        /** 30 codes faux en tout dans l'heure : liaisons fermées 1 h. */
        BLOQUE
    }

    /** Le résultat d'une vérification : le code (accepté) ou le refus, et quand réessayer (ms, refus d'essais). */
    record Verdict(@Nullable Code code, @Nullable Refus refus, long reessayerA) {
    }

    private final long duree;
    private final SecureRandom aleatoire;
    private final LongSupplier horloge;
    private final Map<String, Code> parCode = new HashMap<>();
    private final Map<UUID, String> parJoueur = new HashMap<>();
    private final Map<String, Deque<Long>> echecsParDiscord = new HashMap<>();
    private final Deque<Long> echecs = new ArrayDeque<>();
    private long bloqueJusqua;
    private long blocages;

    CodesLiaison(long duree, SecureRandom aleatoire, LongSupplier horloge) {
        this.duree = duree;
        this.aleatoire = aleatoire;
        this.horloge = horloge;
    }

    long duree() {
        return duree;
    }

    /** Un nouveau code pour ce joueur (l'ancien ne marche plus). */
    synchronized Code creer(UUID uuid, String pseudo) {
        purger();
        annuler(uuid);
        String c;
        do {
            StringBuilder b = new StringBuilder(LONGUEUR);
            for (int i = 0; i < LONGUEUR; i++) {
                b.append(ALPHABET.charAt(aleatoire.nextInt(ALPHABET.length())));
            }
            c = b.toString();
        } while (parCode.containsKey(c));
        Code code = new Code(c, uuid, pseudo, horloge.getAsLong() + duree);
        parCode.put(c, code);
        parJoueur.put(uuid, c);
        return code;
    }

    /** Annule le code en cours d'un joueur (s'il en a un). */
    synchronized void annuler(UUID uuid) {
        String c = parJoueur.remove(uuid);
        if (c != null) {
            parCode.remove(c);
        }
    }

    /** Le code en cours d'un joueur (null s'il n'en a pas ou s'il a expiré). */
    synchronized @Nullable Code enCours(UUID uuid) {
        purger();
        String c = parJoueur.get(uuid);
        return c == null ? null : parCode.get(c);
    }

    /**
     * Vérifie un code tapé sur Discord, SANS le consommer (la liaison peut encore être refusée : compte déjà lié…) ;
     * un code faux compte comme un essai raté.
     */
    synchronized Verdict verifier(@Nullable String saisie, String discord) {
        long maintenant = horloge.getAsLong();
        purger();
        if (maintenant < bloqueJusqua) {
            return new Verdict(null, Refus.BLOQUE, bloqueJusqua);
        }
        Deque<Long> miens = echecsParDiscord.computeIfAbsent(discord, k -> new ArrayDeque<>());
        if (miens.size() >= ESSAIS_PAR_DISCORD) {
            return new Verdict(null, Refus.TROP_ESSAIS, miens.peekFirst() + HEURE_MS);
        }
        String c = normaliser(saisie);
        Code code = c == null ? null : parCode.get(c);
        if (code != null && code.expire() > maintenant) {
            return new Verdict(code, null, 0);
        }
        // raté
        miens.addLast(maintenant);
        echecs.addLast(maintenant);
        if (echecs.size() >= ESSAIS_EN_TOUT) {
            bloqueJusqua = maintenant + HEURE_MS;
            blocages++;
            echecs.clear();
        }
        return new Verdict(null, Refus.CODE, 0);
    }

    /** Le code a servi : il ne marche plus. */
    synchronized void consommer(Code code) {
        parCode.remove(code.code());
        parJoueur.remove(code.uuid(), code.code());
    }

    /** Liaisons fermées jusqu'à (ms), 0 si elles sont ouvertes. */
    synchronized long bloqueJusqua() {
        return horloge.getAsLong() < bloqueJusqua ? bloqueJusqua : 0;
    }

    synchronized long blocages() {
        return blocages;
    }

    synchronized int codesEnCours() {
        purger();
        return parCode.size();
    }

    /** Lève le blocage et oublie les essais ratés ({@code leqg discord debloquer}). */
    synchronized void debloquer() {
        bloqueJusqua = 0;
        echecs.clear();
        echecsParDiscord.clear();
    }

    private void purger() {
        long maintenant = horloge.getAsLong();
        parCode.values().removeIf(c -> c.expire() <= maintenant);
        parJoueur.entrySet().removeIf(e -> !parCode.containsKey(e.getValue()));
        while (!echecs.isEmpty() && echecs.peekFirst() <= maintenant - HEURE_MS) {
            echecs.pollFirst();
        }
        Iterator<Map.Entry<String, Deque<Long>>> it = echecsParDiscord.entrySet().iterator();
        while (it.hasNext()) {
            Deque<Long> d = it.next().getValue();
            while (!d.isEmpty() && d.peekFirst() <= maintenant - HEURE_MS) {
                d.pollFirst();
            }
            if (d.isEmpty()) {
                it.remove();
            }
        }
    }

    /** « k7m-q2p » → « K7MQ2P » ; null si ce n'est pas un code possible. */
    static @Nullable String normaliser(@Nullable String saisie) {
        if (saisie == null || saisie.length() > 20) {
            return null;
        }
        String s = saisie.replaceAll("[\\s\\-_.]", "").toUpperCase(Locale.ROOT);
        if (s.length() != LONGUEUR) {
            return null;
        }
        for (int i = 0; i < s.length(); i++) {
            if (ALPHABET.indexOf(s.charAt(i)) < 0) {
                return null;
            }
        }
        return s;
    }

    /** « K7MQ2P » → « K7M-Q2P » (plus facile à lire). */
    static String afficher(String code) {
        return code.length() == LONGUEUR ? code.substring(0, 3) + "-" + code.substring(3) : code;
    }
}
