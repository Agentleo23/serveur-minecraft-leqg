package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Ce qui s'est passé pendant une nuit (actions déjà faites sur place), résolu à l'aube dans l'ordre officiel
 * ({@link Aube}). Gardé sur disque : un redémarrage en pleine nuit ne perd aucune action. Logique pure.
 */
public final class Nuit {

    /** La victime griffée par la meute (griffe réussie), null = pas de griffe. */
    private @Nullable UUID proie;
    /** Le loup qui a réussi la griffe. */
    private @Nullable UUID griffeur;
    /** Le joueur protégé par le Salvateur cette nuit. */
    private @Nullable UUID protege;
    /** La Petite Fille prise sur le fait : elle remplace la victime. */
    private @Nullable UUID petiteFillePrise;
    /** La Sorcière a utilisé sa potion de vie sur la victime. */
    private boolean soin;
    /** La cible de la potion de mort. */
    private @Nullable UUID poison;
    /** Les actions déjà faites cette nuit (« voyante:&lt;uuid&gt; », « petite-fille »…), une par nuit. */
    private final java.util.Set<String> faits = new java.util.LinkedHashSet<>();

    /** Cette action a-t-elle déjà été faite cette nuit ? */
    public boolean fait(String action) {
        return faits.contains(action);
    }

    /** Note une action faite cette nuit ; false si elle l'était déjà. */
    public boolean faire(String action) {
        return faits.add(action);
    }

    public @Nullable UUID proie() {
        return proie;
    }

    public void griffer(@Nullable UUID proie, @Nullable UUID griffeur) {
        this.proie = proie;
        this.griffeur = griffeur;
    }

    public @Nullable UUID griffeur() {
        return griffeur;
    }

    public @Nullable UUID protege() {
        return protege;
    }

    public void proteger(@Nullable UUID id) {
        this.protege = id;
    }

    public @Nullable UUID petiteFillePrise() {
        return petiteFillePrise;
    }

    public void prendrePetiteFille(@Nullable UUID id) {
        this.petiteFillePrise = id;
    }

    public boolean soin() {
        return soin;
    }

    public void soigner(boolean soin) {
        this.soin = soin;
    }

    public @Nullable UUID poison() {
        return poison;
    }

    public void empoisonner(@Nullable UUID id) {
        this.poison = id;
    }

    /** La victime de la meute : la Petite Fille prise sur le fait, sinon la proie griffée. */
    public @Nullable UUID victimeMeute() {
        return petiteFillePrise != null ? petiteFillePrise : proie;
    }

    Map<String, Object> versMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        put(m, "proie", proie);
        put(m, "griffeur", griffeur);
        put(m, "protege", protege);
        put(m, "petite-fille-prise", petiteFillePrise);
        m.put("soin", soin);
        put(m, "poison", poison);
        m.put("faits", new java.util.ArrayList<>(faits));
        return m;
    }

    static Nuit depuisMap(@Nullable Map<?, ?> m) {
        Nuit n = new Nuit();
        if (m == null) {
            return n;
        }
        n.proie = Lecture.uuid(m.get("proie"));
        n.griffeur = Lecture.uuid(m.get("griffeur"));
        n.protege = Lecture.uuid(m.get("protege"));
        n.petiteFillePrise = Lecture.uuid(m.get("petite-fille-prise"));
        n.soin = Lecture.bool(m.get("soin"), false);
        n.poison = Lecture.uuid(m.get("poison"));
        if (m.get("faits") instanceof java.util.List<?> l) {
            for (Object x : l) {
                n.faits.add(String.valueOf(x));
            }
        }
        return n;
    }

    private static void put(Map<String, Object> m, String k, @Nullable UUID v) {
        if (v != null) {
            m.put(k, v.toString());
        }
    }
}
