package fr.leqg.social.voice;

/**
 * État d'un talkie-walkie (stocké dans le PDC de l'objet) : allumé ou non, et sa fréquence (1–99).
 */
public record RadioState(boolean on, int frequency) {

    public RadioState {
        frequency = Frequencies.clamp(frequency);
    }

    public static RadioState off(int frequency) {
        return new RadioState(false, frequency);
    }

    public RadioState toggled() {
        return new RadioState(!on, frequency);
    }

    public RadioState withOn(boolean value) {
        return new RadioState(value, frequency);
    }

    public RadioState withFrequency(int value) {
        return new RadioState(on, value);
    }
}
