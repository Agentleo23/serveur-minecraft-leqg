package fr.leqg.minijeux.jeux.parkour;

/** Les deux façons de jouer : la course d'obstacles, ou la chute dans les puits. */
public enum Mode {
    PARKOUR("Parkour"),
    DROPPER("Dropper");

    private final String nom;

    Mode(String nom) {
        this.nom = nom;
    }

    public String nom() {
        return nom;
    }
}
