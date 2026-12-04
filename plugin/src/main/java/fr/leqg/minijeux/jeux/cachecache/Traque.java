package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.core.TextUtil;
import fr.leqg.minijeux.jeu.Classement;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * L'état d'une partie de Cache-cache déguisé (logique pure, testée) : qui cherche et qui se cache, le temps pour se
 * cacher puis la chasse, les cacheurs trouvés (qui deviennent chercheurs, comme sur les grands serveurs), les
 * provocations (volontaires, contre des points, ou automatiques dans la seconde moitié de la chasse), la fin et les
 * récompenses (qui a trouvé le plus, qui a tenu le plus longtemps, le meilleur déguisement). Les temps sont en
 * millisecondes, donnés par l'appelant.
 */
public final class Traque {

    /** Points : par cacheur trouvé, par provocation volontaire, pour avoir tenu jusqu'au bout, par tranche de survie. */
    static final int POINTS_TROUVE = 10;
    static final int POINTS_PROVOCATION = 3;
    static final int POINTS_SURVIE = 10;
    static final long TRANCHE_SURVIE_MS = 10_000;

    public enum Role {
        CACHEUR("cacheur", "Cacheur", "green"),
        CHERCHEUR("chercheur", "Chercheur", "red");

        private final String cle;
        private final String nom;
        private final String couleur;

        Role(String cle, String nom, String couleur) {
            this.cle = cle;
            this.nom = nom;
            this.couleur = couleur;
        }

        public String cle() {
            return cle;
        }

        public String nom() {
            return nom;
        }

        public String couleur() {
            return couleur;
        }
    }

    public enum Phase { CACHETTE, CHASSE, FINIE }

    /** Pourquoi la partie s'est finie. */
    public enum Raison { AUCUNE, TOUS_TROUVES, CACHEURS_PARTIS, TEMPS, CHERCHEURS_PARTIS }

    /** Ce qu'on sait d'un joueur. */
    static final class Fiche {
        final UUID id;
        final String nom;
        Role role;
        final boolean chercheurDuDebut;
        boolean parti;
        long partiA = -1;
        /** Trouvé (cacheur du début) : quand, et par qui. */
        long trouveA = -1;
        @Nullable UUID trouvePar;
        /** Éliminé (trouvé sans devenir chercheur). */
        boolean elimine;
        int trouves;
        int provocations;
        long derniereProvocation = Long.MIN_VALUE / 2;
        long prochaineAuto = Long.MAX_VALUE;
        long solideMs;
        /** Combien de fois un chercheur est passé tout près sans le trouver (pendant qu'il était un vrai bloc). */
        int frolements;
        @Nullable String deguisement;

        Fiche(UUID id, String nom, Role role) {
            this.id = id;
            this.nom = nom;
            this.role = role;
            this.chercheurDuDebut = role == Role.CHERCHEUR;
        }

        /** Un cacheur encore caché (ni trouvé, ni parti). */
        boolean cache() {
            return role == Role.CACHEUR && !parti && !elimine;
        }

        /** Un chercheur encore là. */
        boolean cherche() {
            return role == Role.CHERCHEUR && !parti;
        }
    }

    private final Map<UUID, Fiche> fiches = new LinkedHashMap<>();
    private final SplittableRandom hasard;
    private final long debut;
    private final long cachetteMs;
    private final long chasseMs;
    private final boolean trouveDevientChercheur;
    private final long provocationAutoMs;
    private final long attenteProvocationMs;
    private final boolean solo;
    private Phase phase = Phase.CACHETTE;
    private Raison raison = Raison.AUCUNE;
    private long fin = -1;
    private final List<Prise> journal = new ArrayList<>();

    /** Un cacheur trouvé : par qui, quand (depuis le début de la chasse). */
    public record Prise(UUID cacheur, UUID chercheur, long quand) {
    }

    /**
     * @param joueurs                 les joueurs (identifiant → pseudo), dans l'ordre d'arrivée
     * @param graine                  pour tirer les chercheurs au sort
     * @param chercheurs              combien de chercheurs au départ (0 : seul, une visite)
     * @param debut                   le départ (le temps pour se cacher commence)
     * @param cachetteMs              le temps pour se cacher
     * @param chasseMs                la durée de la chasse
     * @param trouveDevientChercheur  un cacheur trouvé devient chercheur (sinon il est éliminé)
     * @param provocationAutoSec      provocation automatique toutes les … secondes dans la seconde moitié (0 : jamais)
     * @param attenteProvocationSec   temps entre deux provocations volontaires d'un même cacheur
     */
    public Traque(Map<UUID, String> joueurs, long graine, int chercheurs, long debut, long cachetteMs, long chasseMs,
                  boolean trouveDevientChercheur, int provocationAutoSec, int attenteProvocationSec) {
        this.hasard = new SplittableRandom(graine ^ 0xCAC4EL);
        this.debut = debut;
        this.cachetteMs = Math.max(0, cachetteMs);
        this.chasseMs = Math.max(1000, chasseMs);
        this.trouveDevientChercheur = trouveDevientChercheur;
        this.provocationAutoMs = Math.max(0, provocationAutoSec) * 1000L;
        this.attenteProvocationMs = Math.max(0, attenteProvocationSec) * 1000L;
        this.solo = joueurs.size() <= 1;
        List<UUID> ids = new ArrayList<>(joueurs.keySet());
        int n = solo ? 0 : Math.clamp(chercheurs, 1, Math.max(1, ids.size() - 1));
        List<UUID> tirage = new ArrayList<>(ids);
        Collections.shuffle(tirage, new java.util.Random(hasard.nextLong()));
        List<UUID> elus = tirage.subList(0, n);
        for (UUID id : ids) {
            fiches.put(id, new Fiche(id, joueurs.get(id), elus.contains(id) ? Role.CHERCHEUR : Role.CACHEUR));
        }
        // les provocations automatiques, décalées d'un cacheur à l'autre (pas tous en même temps)
        if (provocationAutoMs > 0) {
            List<Fiche> cacheurs = fiches.values().stream().filter(f -> f.role == Role.CACHEUR).toList();
            for (int i = 0; i < cacheurs.size(); i++) {
                cacheurs.get(i).prochaineAuto = moitie() + provocationAutoMs * i / Math.max(1, cacheurs.size());
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le temps
    // ════════════════════════════════════════════════════════════

    /** Le début de la chasse (fin du temps pour se cacher). */
    public long debutChasse() {
        return debut + cachetteMs;
    }

    /** La fin prévue de la chasse. */
    public long finChasse() {
        return debutChasse() + chasseMs;
    }

    /** La moitié de la chasse (début des provocations automatiques). */
    public long moitie() {
        return debutChasse() + chasseMs / 2;
    }

    public long chasseMs() {
        return chasseMs;
    }

    public long cachetteMs() {
        return cachetteMs;
    }

    /**
     * Fait avancer la partie : à la fin du temps pour se cacher, la chasse commence.
     *
     * @return true si la chasse vient de commencer
     */
    public boolean avancer(long now) {
        if (phase == Phase.CACHETTE && now >= debutChasse()) {
            phase = Phase.CHASSE;
            return true;
        }
        return false;
    }

    public Phase phase() {
        return phase;
    }

    public boolean solo() {
        return solo;
    }

    // ════════════════════════════════════════════════════════════
    //  Les gestes
    // ════════════════════════════════════════════════════════════

    /**
     * Un chercheur trouve un cacheur (pendant la chasse) : le cacheur devient chercheur (ou est éliminé).
     *
     * @return true si c'est bien une prise (sinon rien ne change)
     */
    public boolean trouver(UUID cacheur, UUID chercheur, long now) {
        Fiche c = fiches.get(cacheur);
        Fiche ch = fiches.get(chercheur);
        if (phase != Phase.CHASSE || c == null || ch == null || !c.cache() || !ch.cherche()) {
            return false;
        }
        c.trouveA = now;
        c.trouvePar = chercheur;
        c.prochaineAuto = Long.MAX_VALUE;
        ch.trouves++;
        journal.add(new Prise(cacheur, chercheur, Math.max(0, now - debutChasse())));
        if (trouveDevientChercheur) {
            c.role = Role.CHERCHEUR;
        } else {
            c.elimine = true;
        }
        return true;
    }

    /**
     * Un joueur quitte la partie. S'il ne reste plus aucun chercheur et au moins deux cacheurs, un cacheur tiré au sort
     * devient chercheur (pour que la partie continue).
     *
     * @return le cacheur devenu chercheur, ou null
     */
    public @Nullable UUID partir(UUID id, long now) {
        Fiche f = fiches.get(id);
        if (f == null || f.parti) {
            return null;
        }
        f.parti = true;
        f.partiA = now;
        f.prochaineAuto = Long.MAX_VALUE;
        if (phase == Phase.FINIE || solo || chercheurs() > 0 || cacheurs() < 2) {
            return null;
        }
        List<Fiche> restants = fiches.values().stream().filter(Fiche::cache).toList();
        Fiche elu = restants.get(hasard.nextInt(restants.size()));
        elu.role = Role.CHERCHEUR;
        elu.prochaineAuto = Long.MAX_VALUE;
        return elu.id;
    }

    /** Combien de temps avant qu'il puisse provoquer de nouveau (0 : tout de suite). */
    public long attenteProvocation(UUID id, long now) {
        Fiche f = fiches.get(id);
        if (f == null) {
            return 0;
        }
        return Math.max(0, f.derniereProvocation + attenteProvocationMs - now);
    }

    /**
     * Un cacheur provoque volontairement (un bruit qui le trahit) : des points en plus. Pas pendant le temps pour se
     * cacher, pas trop souvent.
     *
     * @return true si la provocation compte
     */
    public boolean provoquer(UUID id, long now) {
        Fiche f = fiches.get(id);
        if (f == null || !f.cache() || phase != Phase.CHASSE || solo || attenteProvocation(id, now) > 0) {
            return false;
        }
        f.provocations++;
        f.derniereProvocation = now;
        if (provocationAutoMs > 0 && now >= moitie()) {
            f.prochaineAuto = Math.max(f.prochaineAuto, now + provocationAutoMs); // il vient de se trahir tout seul
        }
        return true;
    }

    /** Les cacheurs dont la provocation automatique tombe maintenant (seconde moitié de la chasse). */
    public List<UUID> provocationsAuto(long now) {
        if (phase != Phase.CHASSE || provocationAutoMs <= 0 || now < moitie()) {
            return List.of();
        }
        List<UUID> out = new ArrayList<>();
        for (Fiche f : fiches.values()) {
            if (f.cache() && now >= f.prochaineAuto) {
                out.add(f.id);
                f.prochaineAuto = now + provocationAutoMs;
            }
        }
        return out;
    }

    /** Le cacheur est resté {@code ms} de plus en vrai bloc. */
    public void solide(UUID id, long ms) {
        Fiche f = fiches.get(id);
        if (f != null && ms > 0) {
            f.solideMs += ms;
        }
    }

    /** Un chercheur vient de passer tout près de ce cacheur figé sans le trouver. */
    public void froler(UUID id) {
        Fiche f = fiches.get(id);
        if (f != null && f.cache() && phase == Phase.CHASSE) {
            f.frolements++;
        }
    }

    public int frolements(UUID id) {
        Fiche f = fiches.get(id);
        return f == null ? 0 : f.frolements;
    }

    /** Ceux qui ont été frôlés le plus souvent sans être trouvés (vide si personne), et ce nombre. */
    public @Nullable Map.Entry<List<String>, Integer> plusFroles() {
        int max = 0;
        for (Fiche f : fiches.values()) {
            if (!f.chercheurDuDebut && f.trouveA < 0 && !f.elimine) {
                max = Math.max(max, f.frolements);
            }
        }
        if (max == 0) {
            return null;
        }
        List<String> noms = new ArrayList<>();
        for (Fiche f : fiches.values()) {
            if (!f.chercheurDuDebut && f.trouveA < 0 && !f.elimine && f.frolements == max) {
                noms.add(f.nom);
            }
        }
        return Map.entry(noms, max);
    }

    /** Le déguisement choisi par ce cacheur (pour les récompenses). */
    public void deguiser(UUID id, String nom) {
        Fiche f = fiches.get(id);
        if (f != null) {
            f.deguisement = nom;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La fin
    // ════════════════════════════════════════════════════════════

    /** Juge la partie : finie si tous les cacheurs sont trouvés (ou partis), s'il n'y a plus de chercheur, ou au temps. */
    public void juger(long now) {
        if (phase == Phase.FINIE) {
            return;
        }
        Raison r = Raison.AUCUNE;
        if (solo) {
            if (now >= finChasse() || cacheurs() == 0) {
                r = Raison.TEMPS;
            }
        } else if (cacheurs() == 0) {
            r = journal.isEmpty() ? Raison.CACHEURS_PARTIS : Raison.TOUS_TROUVES;
        } else if (chercheurs() == 0) {
            r = Raison.CHERCHEURS_PARTIS;
        } else if (now >= finChasse()) {
            r = Raison.TEMPS;
        }
        if (r != Raison.AUCUNE) {
            raison = r;
            phase = Phase.FINIE;
            fin = now;
        }
    }

    /**
     * Un camp est déjà vide pendant le temps pour se cacher (les autres sont partis) : la partie ne peut pas se jouer
     * (elle est arrêtée sans rien compter, pas gagnée par l'autre camp). Jamais en visite seule.
     */
    public boolean injouableAvantLaChasse() {
        return !solo && phase == Phase.CACHETTE && (cacheurs() == 0 || chercheurs() == 0);
    }

    public boolean finie() {
        return phase == Phase.FINIE;
    }

    public Raison raison() {
        return raison;
    }

    /** Les cacheurs gagnent-ils (au moins un cacheur jamais trouvé) ? */
    public boolean cacheursGagnent() {
        return raison == Raison.TEMPS || raison == Raison.CHERCHEURS_PARTIS;
    }

    /**
     * Les gagnants : les cacheurs jamais trouvés, ou les chercheurs du début et ceux qui, une fois trouvés, ont trouvé
     * quelqu'un à leur tour. Personne en visite seule.
     */
    public List<String> gagnants() {
        if (solo || raison == Raison.AUCUNE) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Fiche f : fiches.values()) {
            if (f.parti) {
                continue;
            }
            boolean gagne = cacheursGagnent() ? f.cache()
                    : f.role == Role.CHERCHEUR && (f.chercheurDuDebut || f.trouves > 0);
            if (gagne) {
                out.add(f.nom);
            }
        }
        return out;
    }

    public boolean gagne(UUID id) {
        Fiche f = fiches.get(id);
        return f != null && gagnants().contains(f.nom);
    }

    /** « Les cacheurs gagnent ! », « Les chercheurs gagnent ! ». */
    public String phraseVictoire() {
        if (solo) {
            return "Visite terminée";
        }
        return cacheursGagnent() ? "Les cacheurs gagnent !" : "Les chercheurs gagnent !";
    }

    /** Une phrase qui explique la fin. */
    public String explication() {
        List<String> survivants = fiches.values().stream().filter(Fiche::cache).map(f -> f.nom).toList();
        return switch (raison) {
            case TEMPS -> survivants.size() == 1 ? survivants.getFirst() + " n'a jamais été trouvé."
                    : Classement.liste(survivants) + " n'ont jamais été trouvés.";
            case CHERCHEURS_PARTIS -> "Les chercheurs sont partis.";
            case TOUS_TROUVES -> "Tout le monde a été trouvé.";
            case CACHEURS_PARTIS -> "Les cacheurs sont partis.";
            case AUCUNE -> "";
        };
    }

    /** Le sous-titre de fin (court). */
    public String sousTitreFin() {
        long n = fiches.values().stream().filter(Fiche::cache).count();
        return switch (raison) {
            case TEMPS -> "<white>" + TextUtil.count(n, "cacheur jamais trouvé", "cacheurs jamais trouvés");
            case CHERCHEURS_PARTIS -> "<gray>Les chercheurs sont partis";
            case TOUS_TROUVES -> "<gray>Tout le monde a été trouvé";
            case CACHEURS_PARTIS -> "<gray>Les cacheurs sont partis";
            case AUCUNE -> "";
        };
    }

    // ════════════════════════════════════════════════════════════
    //  Les récompenses
    // ════════════════════════════════════════════════════════════

    /** Combien de temps ce joueur a tenu caché pendant la chasse (cacheurs du début), à {@code now} au plus tard. */
    public long survieMs(UUID id, long now) {
        Fiche f = fiches.get(id);
        if (f == null || f.chercheurDuDebut) {
            return 0;
        }
        long bout = f.trouveA >= 0 ? f.trouveA : f.parti ? f.partiA : fin >= 0 ? fin : now;
        return Math.clamp(bout - debutChasse(), 0, chasseMs);
    }

    /** Les points d'un joueur à la fin (survie, provocations, prises). */
    public int points(UUID id, long now) {
        Fiche f = fiches.get(id);
        if (f == null) {
            return 0;
        }
        int p = f.trouves * POINTS_TROUVE + f.provocations * POINTS_PROVOCATION;
        if (!f.chercheurDuDebut) {
            p += (int) (survieMs(id, now) / TRANCHE_SURVIE_MS);
            if (f.cache() && raison == Raison.TEMPS) {
                p += POINTS_SURVIE;
            }
        }
        return p;
    }

    /** Le meilleur chercheur (le plus de prises ; plusieurs à égalité), vide si personne n'a été trouvé. */
    public List<String> meilleursChercheurs() {
        int max = fiches.values().stream().mapToInt(f -> f.trouves).max().orElse(0);
        if (max == 0) {
            return List.of();
        }
        return fiches.values().stream().filter(f -> f.trouves == max).map(f -> f.nom).toList();
    }

    /** Le plus de prises. */
    public int maxTrouves() {
        return fiches.values().stream().mapToInt(f -> f.trouves).max().orElse(0);
    }

    /** Le cacheur qui a tenu le plus longtemps (vide sans cacheur), et ce temps. */
    public @Nullable Map.Entry<String, Long> plusLongueSurvie(long now) {
        Fiche mieux = null;
        long max = -1;
        for (Fiche f : fiches.values()) {
            if (f.chercheurDuDebut) {
                continue;
            }
            long s = survieMs(f.id, now);
            if (s > max) {
                max = s;
                mieux = f;
            }
        }
        return mieux == null ? null : Map.entry(mieux.nom, max);
    }

    /** Les cacheurs qui ont tenu le plus longtemps, à égalité (à la seconde près), et ce temps ; null sans cacheur. */
    public @Nullable Map.Entry<List<String>, Long> plusLonguesSurvies(long now) {
        long max = -1;
        for (Fiche f : fiches.values()) {
            if (!f.chercheurDuDebut) {
                max = Math.max(max, survieMs(f.id, now) / 1000);
            }
        }
        if (max < 0) {
            return null;
        }
        List<String> noms = new ArrayList<>();
        for (Fiche f : fiches.values()) {
            if (!f.chercheurDuDebut && survieMs(f.id, now) / 1000 == max) {
                noms.add(f.nom);
            }
        }
        return Map.entry(noms, max * 1000);
    }

    /** Un déguisement récompensé : qui, en quoi, combien de temps en vrai bloc. */
    public record Recompense(String nom, String deguisement, long solideMs) {
    }

    /**
     * Les meilleurs déguisements : ceux qui sont restés le plus longtemps en vrai bloc (au moins 5 s), à égalité à la
     * seconde près.
     */
    public List<Recompense> meilleursDeguisements() {
        long max = -1;
        for (Fiche f : fiches.values()) {
            if (f.solideMs >= 5000 && f.deguisement != null) {
                max = Math.max(max, f.solideMs / 1000);
            }
        }
        List<Recompense> out = new ArrayList<>();
        for (Fiche f : fiches.values()) {
            if (f.solideMs >= 5000 && f.deguisement != null && f.solideMs / 1000 == max) {
                out.add(new Recompense(f.nom, f.deguisement, f.solideMs));
            }
        }
        return out;
    }

    /** Le meilleur déguisement : celui qui est resté le plus longtemps en vrai bloc (au moins 5 s). */
    public @Nullable Map.Entry<String, String> meilleurDeguisement() {
        Fiche mieux = null;
        for (Fiche f : fiches.values()) {
            if (f.solideMs >= 5000 && f.deguisement != null && (mieux == null || f.solideMs > mieux.solideMs)) {
                mieux = f;
            }
        }
        return mieux == null ? null : Map.entry(mieux.nom, mieux.deguisement);
    }

    public long solideMs(UUID id) {
        Fiche f = fiches.get(id);
        return f == null ? 0 : f.solideMs;
    }

    // ════════════════════════════════════════════════════════════
    //  Qui est qui
    // ════════════════════════════════════════════════════════════

    public @Nullable Role role(UUID id) {
        Fiche f = fiches.get(id);
        return f == null ? null : f.role;
    }

    public boolean cacheur(UUID id) {
        Fiche f = fiches.get(id);
        return f != null && f.cache();
    }

    public boolean chercheur(UUID id) {
        Fiche f = fiches.get(id);
        return f != null && f.cherche();
    }

    /** Un chercheur du début (pas un cacheur trouvé). */
    public boolean chercheurDuDebut(UUID id) {
        Fiche f = fiches.get(id);
        return f != null && f.chercheurDuDebut;
    }

    /** Trouvé (cacheur du début, devenu chercheur ou éliminé). */
    public boolean trouve(UUID id) {
        Fiche f = fiches.get(id);
        return f != null && f.trouveA >= 0;
    }

    public boolean elimine(UUID id) {
        Fiche f = fiches.get(id);
        return f != null && f.elimine;
    }

    public boolean parti(UUID id) {
        Fiche f = fiches.get(id);
        return f != null && f.parti;
    }

    public int trouves(UUID id) {
        Fiche f = fiches.get(id);
        return f == null ? 0 : f.trouves;
    }

    public int provocations(UUID id) {
        Fiche f = fiches.get(id);
        return f == null ? 0 : f.provocations;
    }

    /** Cacheurs encore cachés. */
    public int cacheurs() {
        return (int) fiches.values().stream().filter(Fiche::cache).count();
    }

    /** Chercheurs encore là. */
    public int chercheurs() {
        return (int) fiches.values().stream().filter(Fiche::cherche).count();
    }

    /** Les cacheurs encore cachés. */
    public List<UUID> listeCacheurs() {
        return fiches.values().stream().filter(Fiche::cache).map(f -> f.id).toList();
    }

    public List<UUID> joueurs() {
        return List.copyOf(fiches.keySet());
    }

    public String nom(UUID id) {
        Fiche f = fiches.get(id);
        return f == null ? "?" : f.nom;
    }

    public List<Prise> journal() {
        return List.copyOf(journal);
    }

    /** Ceux qui ont quitté la partie. */
    public List<String> partis() {
        return fiches.values().stream().filter(f -> f.parti).map(f -> f.nom).toList();
    }
}
