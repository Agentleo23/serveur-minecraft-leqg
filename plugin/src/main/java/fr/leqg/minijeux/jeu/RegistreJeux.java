package fr.leqg.minijeux.jeu;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Les jeux connus, dans l'ordre du menu. */
public final class RegistreJeux {

    /** Un identifiant de jeu sert aussi dans la clé du monde de son arène : minuscules, chiffres, « _ ». */
    static final Pattern ID = Pattern.compile("^[a-z][a-z0-9_]{1,23}$");

    private final Map<String, TypeDeJeu> jeux = new LinkedHashMap<>();

    public void enregistrer(TypeDeJeu type) {
        if (!ID.matcher(type.id()).matches()) {
            throw new IllegalArgumentException("identifiant de jeu invalide : " + type.id());
        }
        if (type.minJoueurs() < 1 || type.maxJoueurs() < type.minJoueurs()) {
            throw new IllegalArgumentException(type.id() + " : joueurs " + type.minJoueurs() + " à " + type.maxJoueurs());
        }
        if (jeux.putIfAbsent(type.id(), type) != null) {
            throw new IllegalArgumentException("jeu en double : " + type.id());
        }
    }

    public @Nullable TypeDeJeu get(String id) {
        return id == null ? null : jeux.get(id.toLowerCase(Locale.ROOT));
    }

    public List<TypeDeJeu> tous() {
        return List.copyOf(jeux.values());
    }

    /** Les jeux proposés aux joueurs (les jeux d'essai cachés en sont retirés). */
    public List<TypeDeJeu> visibles() {
        List<TypeDeJeu> out = new ArrayList<>();
        for (TypeDeJeu t : jeux.values()) {
            if (t.visible()) {
                out.add(t);
            }
        }
        return out;
    }
}
