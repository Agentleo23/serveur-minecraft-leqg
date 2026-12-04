package fr.leqg.minijeux.jeux.blockparty;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du Block Party (logique pure, testée) : leur nom, leur icône, et le choix de la carte d'une partie. En
 * automatique, la carte la plus votée par la file, sinon une au hasard (d'après la graine) ; l'admin peut aussi en
 * imposer une (réglages, ou au lancement).
 */
public enum CarteBlockParty {

    BOITE("boite", "La Boîte de nuit du QG", "Une piste lumineuse, la scène du DJ, les enceintes et les gradins.",
            Material.JUKEBOX),
    FOIRE("foire", "La Fête foraine", "Au milieu des stands, du manège et de la grande roue, à la tombée de la nuit.",
            Material.CAKE),
    PLAGE("plage", "La Plage au coucher du soleil", "Une piste sur un ponton au-dessus de la mer, entre les palmiers.",
            Material.SAND);

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;

    CarteBlockParty(String id, String nom, String description, Material icone) {
        this.id = id;
        this.nom = nom;
        this.description = description;
        this.icone = icone;
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public String description() {
        return description;
    }

    public Material icone() {
        return icone;
    }

    /** La carte dessinée (logique pure : hors du thread principal). */
    public Arene dessiner(int joueurs, long graine) {
        return switch (this) {
            case BOITE -> DessinBoite.dessiner(joueurs, graine);
            case FOIRE -> DessinFoire.dessiner(joueurs, graine);
            case PLAGE -> DessinPlage.dessiner(joueurs, graine);
        };
    }

    /** « boite », « La Boîte de nuit du QG », « fête foraine », « la plage »… → la carte, ou null. */
    public static @Nullable CarteBlockParty lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT);
        for (String art : new String[]{"le ", "la ", "les "}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        n = java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        for (CarteBlockParty c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        if (n.startsWith("boite") || n.equals("discotheque") || n.equals("disco")) {
            return BOITE;
        }
        if (n.startsWith("fete") || n.equals("fete foraine") || n.equals("manege")) {
            return FOIRE;
        }
        if (n.startsWith("plage") || n.equals("ponton")) {
            return PLAGE;
        }
        return null;
    }

    /**
     * La carte d'une partie.
     *
     * @param reglage la carte des réglages (null : automatique)
     * @param voulue  la carte d'un vote ou d'un admin pour cette partie (null : aucune)
     * @param graine  la graine de la partie (même graine, même tirage)
     */
    public static CarteBlockParty choisir(@Nullable CarteBlockParty reglage, @Nullable CarteBlockParty voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        CarteBlockParty[] all = values();
        return all[new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(all.length)];
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteBlockParty depouiller(Map<?, CarteBlockParty> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteBlockParty c : votes.values()) {
            if (c != null) {
                voix[c.ordinal()]++;
            }
        }
        int max = 0;
        for (int v : voix) {
            max = Math.max(max, v);
        }
        if (max == 0) {
            return null;
        }
        List<CarteBlockParty> premieres = new ArrayList<>();
        for (CarteBlockParty c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
