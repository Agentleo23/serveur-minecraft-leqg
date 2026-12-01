package fr.leqg.loupgarou.coeur;

/** Comment un habitant est mort dans le jeu (jamais une vraie mort Minecraft). */
public enum Cause {
    GRIFFE("dévoré par les loups"),
    POISON("empoisonné par la Sorcière"),
    VOTE("éliminé par le village"),
    CHAGRIN("mort de chagrin"),
    TIR_CHASSEUR("abattu par le Chasseur"),
    BOUC("sacrifié comme bouc émissaire"),
    ABANDON("a quitté le village");

    private final String texte;

    Cause(String texte) {
        this.texte = texte;
    }

    /** « dévoré par les loups »… (au masculin : « X, dévoré par les loups »). */
    public String texte() {
        return texte;
    }
}
