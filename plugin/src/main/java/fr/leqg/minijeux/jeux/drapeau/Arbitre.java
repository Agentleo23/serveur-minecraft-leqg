package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.jeux.bedwars.Equipe;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'arbitre de la Capture du drapeau (logique pure, testée avec une horloge factice) : les deux équipes, l'état des deux
 * drapeaux, le score, la mort subite et les statistiques de chacun. Il ne touche jamais au monde : la partie
 * ({@link PartieDrapeau}) lui dit ce qui arrive (un joueur touche un drapeau, arrive à son socle, meurt, part) et fait
 * ce qu'il répond (bannière sur la tête, annonces, sons).
 *
 * <p>Les règles : on vole le drapeau ennemi en le touchant à sa base ; on marque en le ramenant à son propre socle, à
 * condition que son propre drapeau y soit. Le porteur qui meurt lâche le drapeau : un défenseur qui le touche le
 * renvoie aussitôt à sa base, un attaquant peut le reprendre ; laissé seul au sol, il revient tout seul à sa base au
 * bout de {@code retourAutoMs}. Le porteur qui quitte la partie : le drapeau revient à sa base.</p>
 */
public final class Arbitre {

    /** Les deux équipes de la Capture du drapeau. */
    public static final List<Equipe> EQUIPES = List.of(Equipe.ROUGE, Equipe.BLEUE);

    /** Où est un drapeau. */
    public enum Lieu { BASE, PORTE, SOL }

    /** Ce qui vient d'arriver (la partie l'annonce). */
    public enum Sorte {
        /** Un attaquant vole le drapeau à sa base. */
        VOL,
        /** Un attaquant reprend le drapeau tombé au sol. */
        REPRISE,
        /** Un défenseur touche son drapeau tombé : il revient à sa base. */
        RETOUR,
        /** Le porteur arrive à son socle, son propre drapeau y est : un point. */
        CAPTURE,
        /** Le porteur arrive à son socle, mais son propre drapeau n'y est pas : rien (on le lui dit). */
        MAISON_VIDE,
        /** Le porteur est mort : le drapeau tombe au sol. */
        LACHE,
        /** Le drapeau est resté trop longtemps au sol : il revient tout seul. */
        RETOUR_AUTO,
        /** Le porteur a quitté la partie (ou changé d'équipe) : le drapeau revient à sa base. */
        RETOUR_DEPART
    }

    /**
     * Ce qui vient d'arriver.
     *
     * @param drapeau l'équipe du drapeau concerné
     * @param joueur  qui l'a fait (le voleur, le porteur, le défenseur…), null pour un retour tout seul
     */
    public record Fait(Sorte sorte, Equipe drapeau, @Nullable UUID joueur) {
    }

    /** L'état d'un drapeau. */
    public static final class Drapeau {
        private final Equipe equipe;
        private Lieu lieu = Lieu.BASE;
        private @Nullable UUID porteur;
        private double x;
        private double y;
        private double z;
        private long auSolDepuis;
        private long voleDepuis;

        Drapeau(Equipe equipe) {
            this.equipe = equipe;
        }

        public Equipe equipe() {
            return equipe;
        }

        public Lieu lieu() {
            return lieu;
        }

        public @Nullable UUID porteur() {
            return porteur;
        }

        /** Où il est tombé (s'il est au sol). */
        public double x() {
            return x;
        }

        public double y() {
            return y;
        }

        public double z() {
            return z;
        }

        public long auSolDepuis() {
            return auSolDepuis;
        }

        /** Depuis quand il n'est plus à sa base (volé, puis porté ou au sol). */
        public long voleDepuis() {
            return voleDepuis;
        }

        void maison() {
            lieu = Lieu.BASE;
            porteur = null;
        }
    }

    /** Ce que chacun a fait pendant la partie. */
    public static final class Fiche {
        private int captures;
        private int retours;
        private int vols;
        private int eliminations;
        private int morts;
        /** Temps passé à porter le drapeau ennemi (ms). */
        private long porte;

        public int captures() {
            return captures;
        }

        public int retours() {
            return retours;
        }

        public int vols() {
            return vols;
        }

        public int eliminations() {
            return eliminations;
        }

        public int morts() {
            return morts;
        }

        public long porte() {
            return porte;
        }
    }

    private final int objectif;
    private final long retourAutoMs;
    private final Map<Equipe, Drapeau> drapeaux = new EnumMap<>(Equipe.class);
    private final Map<Equipe, Integer> score = new EnumMap<>(Equipe.class);
    private final Map<UUID, Equipe> equipes = new LinkedHashMap<>();
    private final Map<UUID, Fiche> fiches = new HashMap<>();
    /** Depuis quand chacun porte le drapeau (pour le temps porté). */
    private final Map<UUID, Long> porteDepuis = new HashMap<>();
    private boolean mortSubite;
    private @Nullable Equipe gagnante;

    /**
     * @param objectif     captures pour gagner (au moins 1)
     * @param retourAutoMs temps au sol avant qu'un drapeau revienne tout seul
     */
    public Arbitre(int objectif, long retourAutoMs) {
        this.objectif = Math.max(1, objectif);
        this.retourAutoMs = Math.max(1000, retourAutoMs);
        for (Equipe e : EQUIPES) {
            drapeaux.put(e, new Drapeau(e));
            score.put(e, 0);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les joueurs
    // ════════════════════════════════════════════════════════════

    public void inscrire(UUID id, Equipe e) {
        if (!EQUIPES.contains(e)) {
            throw new IllegalArgumentException("équipe " + e);
        }
        equipes.put(id, e);
        fiches.computeIfAbsent(id, k -> new Fiche());
    }

    public @Nullable Equipe equipe(UUID id) {
        return equipes.get(id);
    }

    /** Les joueurs d'une équipe, dans l'ordre où ils y sont entrés. */
    public List<UUID> membres(Equipe e) {
        List<UUID> out = new ArrayList<>();
        equipes.forEach((id, eq) -> {
            if (eq == e) {
                out.add(id);
            }
        });
        return out;
    }

    public Fiche fiche(UUID id) {
        return fiches.computeIfAbsent(id, k -> new Fiche());
    }

    /** Tous ceux qui ont joué (même partis), avec leur fiche. */
    public Map<UUID, Fiche> fiches() {
        return Map.copyOf(fiches);
    }

    /**
     * Le joueur quitte la partie : il n'est plus dans aucune équipe ; s'il portait un drapeau, celui-ci revient à sa
     * base.
     *
     * @return le retour du drapeau qu'il portait, ou null
     */
    public @Nullable Fait partir(UUID id, long now) {
        Fait f = rendreSiPorteur(id, now);
        equipes.remove(id);
        return f;
    }

    /**
     * Le joueur change d'équipe (rééquilibrage) : s'il portait un drapeau, celui-ci revient à sa base.
     *
     * @return le retour du drapeau qu'il portait, ou null
     */
    public @Nullable Fait changer(UUID id, Equipe vers, long now) {
        Fait f = rendreSiPorteur(id, now);
        inscrire(id, vers);
        return f;
    }

    private @Nullable Fait rendreSiPorteur(UUID id, long now) {
        Drapeau d = porte(id);
        if (d == null) {
            return null;
        }
        finPorte(id, now);
        d.maison();
        return new Fait(Sorte.RETOUR_DEPART, d.equipe, id);
    }

    // ════════════════════════════════════════════════════════════
    //  Les drapeaux
    // ════════════════════════════════════════════════════════════

    public Drapeau drapeau(Equipe e) {
        return drapeaux.get(e);
    }

    /** Le drapeau que porte ce joueur, ou null. */
    public @Nullable Drapeau porte(UUID id) {
        for (Drapeau d : drapeaux.values()) {
            if (d.lieu == Lieu.PORTE && id.equals(d.porteur)) {
                return d;
            }
        }
        return null;
    }

    /** L'équipe adverse. */
    public static Equipe adverse(Equipe e) {
        return e == Equipe.ROUGE ? Equipe.BLEUE : Equipe.ROUGE;
    }

    /**
     * Un joueur en jeu touche un drapeau (à sa base ou au sol).
     *
     * @return ce qui arrive, ou null s'il ne se passe rien (son propre drapeau à la base, un drapeau déjà porté…)
     */
    public @Nullable Fait toucher(UUID id, Equipe drapeau, long now) {
        Equipe moi = equipes.get(id);
        Drapeau d = drapeaux.get(drapeau);
        if (moi == null || d == null || gagnante != null) {
            return null;
        }
        if (moi == drapeau) {
            if (d.lieu == Lieu.SOL) {
                d.maison();
                fiche(id).retours++;
                return new Fait(Sorte.RETOUR, drapeau, id);
            }
            return null;
        }
        if (d.lieu == Lieu.PORTE || porte(id) != null) {
            return null;
        }
        boolean base = d.lieu == Lieu.BASE;
        d.lieu = Lieu.PORTE;
        d.porteur = id;
        if (base) {
            d.voleDepuis = now;
            fiche(id).vols++;
        }
        porteDepuis.put(id, now);
        return new Fait(base ? Sorte.VOL : Sorte.REPRISE, drapeau, id);
    }

    /**
     * Le joueur arrive à son propre socle : s'il porte le drapeau ennemi et que le sien est à la maison, c'est une
     * capture (le drapeau ennemi revient à sa base).
     *
     * @return CAPTURE, MAISON_VIDE (il porte le drapeau, mais le sien n'est pas là), ou null
     */
    public @Nullable Fait auSocle(UUID id, long now) {
        Equipe moi = equipes.get(id);
        if (moi == null || gagnante != null) {
            return null;
        }
        Drapeau d = porte(id);
        if (d == null) {
            return null;
        }
        if (drapeaux.get(moi).lieu != Lieu.BASE) {
            return new Fait(Sorte.MAISON_VIDE, d.equipe, id);
        }
        finPorte(id, now);
        d.maison();
        score.merge(moi, 1, Integer::sum);
        fiche(id).captures++;
        if (mortSubite || score.get(moi) >= objectif) {
            gagnante = moi;
        }
        return new Fait(Sorte.CAPTURE, d.equipe, id);
    }

    /**
     * Le porteur est mort ici : le drapeau tombe au sol (et le compte à rebours de son retour commence).
     *
     * @return LACHE, ou null s'il ne portait rien
     */
    public @Nullable Fait lacher(UUID id, double x, double y, double z, long now) {
        Drapeau d = porte(id);
        if (d == null) {
            return null;
        }
        finPorte(id, now);
        d.lieu = Lieu.SOL;
        d.porteur = null;
        d.x = x;
        d.y = y;
        d.z = z;
        d.auSolDepuis = now;
        return new Fait(Sorte.LACHE, d.equipe, id);
    }

    /**
     * Un drapeau au sol tombé hors de la carte (dans le vide, dans la lave) : il revient tout de suite.
     *
     * @return RETOUR_AUTO, ou null s'il n'était pas au sol
     */
    public @Nullable Fait rapatrier(Equipe e) {
        Drapeau d = drapeaux.get(e);
        if (d.lieu != Lieu.SOL) {
            return null;
        }
        d.maison();
        return new Fait(Sorte.RETOUR_AUTO, e, null);
    }

    /** Les drapeaux restés trop longtemps au sol reviennent tout seuls. */
    public List<Fait> tick(long now) {
        List<Fait> out = new ArrayList<>();
        for (Drapeau d : drapeaux.values()) {
            if (d.lieu == Lieu.SOL && now - d.auSolDepuis >= retourAutoMs) {
                d.maison();
                out.add(new Fait(Sorte.RETOUR_AUTO, d.equipe, null));
            }
        }
        return out;
    }

    /** Millisecondes avant le retour tout seul d'un drapeau au sol (0 s'il n'est pas au sol). */
    public long avantRetour(Equipe e, long now) {
        Drapeau d = drapeaux.get(e);
        return d.lieu == Lieu.SOL ? Math.max(0, retourAutoMs - (now - d.auSolDepuis)) : 0;
    }

    public long retourAutoMs() {
        return retourAutoMs;
    }

    private void finPorte(UUID id, long now) {
        Long depuis = porteDepuis.remove(id);
        if (depuis != null) {
            fiche(id).porte += Math.max(0, now - depuis);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Combats
    // ════════════════════════════════════════════════════════════

    /** Un joueur est mort ; {@code tueur} (s'il est connu) gagne une élimination. */
    public void mort(UUID victime, @Nullable UUID tueur) {
        fiche(victime).morts++;
        if (tueur != null && !tueur.equals(victime)) {
            fiche(tueur).eliminations++;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le score et la fin
    // ════════════════════════════════════════════════════════════

    public int score(Equipe e) {
        return score.getOrDefault(e, 0);
    }

    public int objectif() {
        return objectif;
    }

    public boolean mortSubite() {
        return mortSubite;
    }

    /** L'équipe qui a gagné (objectif atteint, capture en mort subite, temps ou forfait), null tant que ça continue. */
    public @Nullable Equipe gagnante() {
        return gagnante;
    }

    /**
     * La fin du temps réglementaire : l'équipe qui mène gagne ; à égalité, la mort subite commence (la prochaine
     * capture gagne).
     *
     * @return l'équipe gagnante, ou null (mort subite)
     */
    public @Nullable Equipe finDuTemps() {
        if (gagnante != null) {
            return gagnante;
        }
        int r = score(Equipe.ROUGE);
        int b = score(Equipe.BLEUE);
        if (r != b) {
            gagnante = r > b ? Equipe.ROUGE : Equipe.BLEUE;
        } else {
            mortSubite = true;
        }
        return gagnante;
    }

    /** L'équipe adverse est partie : celle-ci gagne par forfait. */
    public void forfait(Equipe restante) {
        if (gagnante == null) {
            gagnante = restante;
        }
    }

    /** Le meneur : l'équipe qui a le plus de captures (null à égalité). */
    public @Nullable Equipe meneur() {
        int r = score(Equipe.ROUGE);
        int b = score(Equipe.BLEUE);
        return r == b ? null : r > b ? Equipe.ROUGE : Equipe.BLEUE;
    }

    /**
     * Les meilleurs d'une statistique (tous ceux à égalité en tête), parmi ceux qui ont joué ; vide si personne n'en a.
     *
     * @param quoi « captures », « retours », « eliminations », « vols »
     */
    public List<UUID> meilleurs(String quoi) {
        int max = 0;
        List<UUID> out = new ArrayList<>();
        for (Map.Entry<UUID, Fiche> en : fiches.entrySet()) {
            int v = valeur(en.getValue(), quoi);
            if (v > max) {
                max = v;
                out.clear();
            }
            if (v == max && v > 0) {
                out.add(en.getKey());
            }
        }
        return out;
    }

    static int valeur(Fiche f, String quoi) {
        return switch (quoi) {
            case "captures" -> f.captures;
            case "retours" -> f.retours;
            case "eliminations" -> f.eliminations;
            case "vols" -> f.vols;
            case "morts" -> f.morts;
            default -> 0;
        };
    }
}
