package fr.leqg.loupgarou.coeur;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Fabrique de parties pour les tests : des joueurs nommés, avec un rôle imposé. */
final class Partie {

    final PartieLG p;
    final Map<String, UUID> ids = new LinkedHashMap<>();

    private Partie(Mode mode, Mode.Options options) {
        p = new PartieLG("test", UUID.nameUUIDFromBytes("hote".getBytes()), mode, options, 0L);
    }

    /** Partie Normal (Maire) avec ces rôles, dans l'ordre : nom=role (« Léo=voyante »). */
    static Partie avec(String... joueurs) {
        return avec(Mode.NORMAL.options(500), joueurs);
    }

    static Partie avec(Mode.Options o, String... joueurs) {
        Partie t = new Partie(Mode.NORMAL, o);
        List<Role> roles = new ArrayList<>();
        for (String j : joueurs) {
            String[] kv = j.split("=");
            UUID id = UUID.nameUUIDFromBytes(kv[0].getBytes());
            t.ids.put(kv[0], id);
            t.p.inscrire(id, kv[0]);
            roles.add(Role.parCle(kv[1]));
        }
        int i = 0;
        for (Habitant h : t.p.habitants()) {
            h.distribuer(roles.get(i++));
        }
        t.p.etat(PartieLG.Etat.EN_COURS);
        return t;
    }

    UUID id(String nom) {
        UUID id = ids.get(nom);
        if (id == null) {
            throw new IllegalArgumentException(nom);
        }
        return id;
    }

    Habitant h(String nom) {
        return p.habitant(id(nom));
    }

    boolean vivant(String nom) {
        return p.vivant(id(nom));
    }

    List<UUID> tous() {
        return new ArrayList<>(ids.values());
    }

    /** Les noms des morts, dans l'ordre. */
    List<String> noms(List<Mort> morts) {
        List<String> out = new ArrayList<>();
        for (Mort m : morts) {
            out.add(p.nom(m.id()));
        }
        return out;
    }
}
