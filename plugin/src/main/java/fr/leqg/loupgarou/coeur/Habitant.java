package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Un participant de la partie (gardé par UUID : un pseudo qui change ne perd rien). Logique pure, sérialisable.
 */
public final class Habitant {

    private final UUID id;
    private String nom;
    private @Nullable Role role;
    private @Nullable Camp camp;
    private boolean vivant = true;
    /** Sa carte a été retournée (mort, ou Idiot gracié). */
    private boolean revele;
    /** Il peut voter (l'Idiot gracié ne vote plus). */
    private boolean peutVoter = true;
    /** L'Idiot a déjà été gracié une fois. */
    private boolean gracie;
    /** Vies contre les loups (l'Ancien en a 2). */
    private int vies = 1;
    private boolean potionVie;
    private boolean potionMort;
    /** Le dernier joueur protégé par le Salvateur (jamais deux nuits de suite). */
    private @Nullable UUID derniereProtection;
    private int mortJour;
    private @Nullable Cause causeMort;
    /** Il a fait /lg quitter : sa survie redevient normale (mais il reste muet pour les vivants jusqu'à la fin). */
    private boolean parti;

    public Habitant(UUID id, String nom) {
        this.id = id;
        this.nom = nom;
    }

    public UUID id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public void nom(String nom) {
        this.nom = nom;
    }

    public @Nullable Role role() {
        return role;
    }

    /** Donne un rôle au lancement : camp, vies et potions de départ. */
    public void distribuer(Role role) {
        this.role = role;
        this.camp = role.camp();
        this.vies = role == Role.ANCIEN ? 2 : 1;
        this.potionVie = role == Role.SORCIERE;
        this.potionMort = role == Role.SORCIERE;
    }

    /** Le camp effectif (null avant la distribution). */
    public @Nullable Camp camp() {
        return camp;
    }

    public void camp(Camp camp) {
        this.camp = camp;
    }

    public boolean estLoup() {
        return camp == Camp.LOUPS;
    }

    public boolean vivant() {
        return vivant;
    }

    public boolean revele() {
        return revele;
    }

    public void reveler() {
        this.revele = true;
    }

    public boolean peutVoter() {
        return vivant && peutVoter;
    }

    public boolean gracie() {
        return gracie;
    }

    /** L'Idiot gracié : carte retournée, il ne vote plus. */
    public void gracier() {
        this.gracie = true;
        this.peutVoter = false;
        this.revele = true;
    }

    public int vies() {
        return vies;
    }

    public void vies(int vies) {
        this.vies = vies;
    }

    public boolean potionVie() {
        return potionVie;
    }

    public void potionVie(boolean v) {
        this.potionVie = v;
    }

    public boolean potionMort() {
        return potionMort;
    }

    public void potionMort(boolean v) {
        this.potionMort = v;
    }

    public @Nullable UUID derniereProtection() {
        return derniereProtection;
    }

    public void derniereProtection(@Nullable UUID id) {
        this.derniereProtection = id;
    }

    public int mortJour() {
        return mortJour;
    }

    public @Nullable Cause causeMort() {
        return causeMort;
    }

    /** Meurt dans le jeu (jamais une vraie mort Minecraft) : carte retournée. */
    public void mourir(Cause cause, int jour) {
        this.vivant = false;
        this.revele = true;
        this.causeMort = cause;
        this.mortJour = jour;
    }

    public boolean parti() {
        return parti;
    }

    public void partir() {
        this.parti = true;
    }

    // ── disque ──

    Map<String, Object> versMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nom", nom);
        if (role != null) {
            m.put("role", role.cle());
        }
        if (camp != null) {
            m.put("camp", camp.name());
        }
        m.put("vivant", vivant);
        m.put("revele", revele);
        m.put("peut-voter", peutVoter);
        m.put("gracie", gracie);
        m.put("vies", vies);
        m.put("potion-vie", potionVie);
        m.put("potion-mort", potionMort);
        if (derniereProtection != null) {
            m.put("derniere-protection", derniereProtection.toString());
        }
        m.put("parti", parti);
        if (causeMort != null) {
            m.put("cause-mort", causeMort.name());
            m.put("mort-jour", mortJour);
        }
        return m;
    }

    static Habitant depuisMap(UUID id, Map<?, ?> m) {
        Habitant h = new Habitant(id, Lecture.texte(m.get("nom"), id.toString().substring(0, 8)));
        Role r = Role.parCle(Lecture.texte(m.get("role"), null));
        if (r != null) {
            h.role = r;
        }
        h.camp = Lecture.enumeration(Camp.class, m.get("camp"), r == null ? null : r.camp());
        h.vivant = Lecture.bool(m.get("vivant"), true);
        h.revele = Lecture.bool(m.get("revele"), false);
        h.peutVoter = Lecture.bool(m.get("peut-voter"), true);
        h.gracie = Lecture.bool(m.get("gracie"), false);
        h.vies = (int) Lecture.nombre(m.get("vies"), 1);
        h.potionVie = Lecture.bool(m.get("potion-vie"), false);
        h.potionMort = Lecture.bool(m.get("potion-mort"), false);
        h.derniereProtection = Lecture.uuid(m.get("derniere-protection"));
        h.causeMort = Lecture.enumeration(Cause.class, m.get("cause-mort"), null);
        h.mortJour = (int) Lecture.nombre(m.get("mort-jour"), 0);
        h.parti = Lecture.bool(m.get("parti"), false);
        if (!h.vivant && h.causeMort == null) {
            h.causeMort = Cause.ABANDON;
        }
        return h;
    }
}
