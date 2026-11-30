package fr.leqg.survie;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La couleur de chaque joueur sur la barre de repérage (les points au-dessus de la barre d'expérience qui montrent où
 * sont les autres) : chacun a une couleur fixe, gardée dans data.yml, et la même couleur devant son nom dans la liste
 * des joueurs (Tab), pour savoir qui est qui. Deux joueurs n'ont jamais la même couleur tant qu'il en reste une libre.
 * Logique pure, testée ; le module l'applique ({@code /waypoint modify … color hex …}, nom dans la liste).
 */
final class CouleursRepere {

    /** Une couleur : son nom en français et sa valeur (les couleurs vives du chat de Minecraft, faciles à distinguer). */
    record Couleur(String nom, int rgb) {
        String hex() {
            return String.format("%06x", rgb);
        }

        TextColor texte() {
            return TextColor.color(rgb);
        }
    }

    /** Dans l'ordre où elles sont données : les plus faciles à distinguer d'abord. */
    static final List<Couleur> PALETTE = List.of(
            new Couleur("vert", 0x55FF55),
            new Couleur("jaune", 0xFFFF55),
            new Couleur("bleu ciel", 0x55FFFF),
            new Couleur("rose", 0xFF55FF),
            new Couleur("rouge", 0xFF5555),
            new Couleur("orange", 0xFFAA00),
            new Couleur("bleu", 0x5555FF),
            new Couleur("blanc", 0xFFFFFF),
            new Couleur("vert foncé", 0x00AA00),
            new Couleur("turquoise", 0x00AAAA),
            new Couleur("violet", 0xAA00AA),
            new Couleur("gris", 0xAAAAAA));

    /** Couleur de chaque joueur (numéro dans la palette), dans l'ordre d'arrivée. */
    private final Map<UUID, Integer> parJoueur = new LinkedHashMap<>();

    /** Relit data.yml (« couleurs-repere » : uuid → nom de couleur) ; ce qui est abîmé est ignoré. */
    void lire(Map<String, Object> data) {
        parJoueur.clear();
        for (Map.Entry<String, Object> e : data.entrySet()) {
            Integer i = index(String.valueOf(e.getValue()));
            if (i == null) {
                continue;
            }
            try {
                parJoueur.put(UUID.fromString(e.getKey().strip()), i);
            } catch (IllegalArgumentException ignored) {
                // identifiant abîmé : ignoré
            }
        }
    }

    /** Pour data.yml : uuid → nom de couleur. */
    Map<String, Object> ecrire() {
        Map<String, Object> out = new LinkedHashMap<>();
        parJoueur.forEach((id, i) -> out.put(id.toString(), PALETTE.get(i).nom()));
        return out;
    }

    /** La couleur du joueur, choisie (et retenue) à sa première venue. */
    Couleur de(UUID joueur) {
        Integer i = parJoueur.get(joueur);
        if (i == null) {
            i = choisir(parJoueur.values());
            parJoueur.put(joueur, i);
        }
        return PALETTE.get(i);
    }

    boolean connait(UUID joueur) {
        return parJoueur.containsKey(joueur);
    }

    /** Change la couleur d'un joueur (/couleur) : null si le nom n'est pas dans la palette. */
    @Nullable Couleur changer(UUID joueur, String nom) {
        Integer i = index(nom);
        if (i == null) {
            return null;
        }
        parJoueur.put(joueur, i);
        return PALETTE.get(i);
    }

    /** Le joueur qui a déjà cette couleur (autre que {@code sauf}), ou null. */
    @Nullable UUID proprietaire(Couleur c, UUID sauf) {
        int i = PALETTE.indexOf(c);
        for (Map.Entry<UUID, Integer> e : parJoueur.entrySet()) {
            if (e.getValue() == i && !e.getKey().equals(sauf)) {
                return e.getKey();
            }
        }
        return null;
    }

    int taille() {
        return parJoueur.size();
    }

    /** La première couleur que personne n'a ; si toutes sont prises, la moins utilisée (la première à égalité). */
    static int choisir(Collection<Integer> prises) {
        int[] compte = new int[PALETTE.size()];
        for (int i : prises) {
            if (i >= 0 && i < compte.length) {
                compte[i]++;
            }
        }
        int best = 0;
        for (int i = 1; i < compte.length; i++) {
            if (compte[i] < compte[best]) {
                best = i;
            }
        }
        return best;
    }

    /** Numéro d'une couleur d'après son nom (sans tenir compte des majuscules, accents ni tirets). */
    static @Nullable Integer index(String nom) {
        String n = simple(nom);
        for (int i = 0; i < PALETTE.size(); i++) {
            if (simple(PALETTE.get(i).nom()).equals(n)) {
                return i;
            }
        }
        return null;
    }

    static List<String> noms() {
        List<String> out = new ArrayList<>();
        for (Couleur c : PALETTE) {
            out.add(c.nom());
        }
        return out;
    }

    private static String simple(String s) {
        String t = java.text.Normalizer.normalize(s == null ? "" : s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT).replace('-', ' ').replace('_', ' ').strip();
        return t.replaceAll("\\s+", " ");
    }

    /** Le nom du joueur dans la liste (Tab) : « ● Pseudo », le rond et le pseudo à sa couleur. */
    static Component nomDansLaListe(String pseudo, Couleur c) {
        return Component.text("● ", c.texte()).append(Component.text(pseudo, c.texte()));
    }

    /** La commande de Minecraft qui donne sa couleur au point du joueur sur la barre de repérage des autres. */
    static String commande(UUID joueur, Couleur c) {
        return "waypoint modify " + joueur + " color hex " + c.hex();
    }

    /** Copie pour les tests. */
    Map<UUID, Integer> vue() {
        return new HashMap<>(parJoueur);
    }
}
