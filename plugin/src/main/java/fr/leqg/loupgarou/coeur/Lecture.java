package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Lecture tolérante des valeurs de partie.yml : une valeur abîmée donne la valeur par défaut, jamais une erreur. */
final class Lecture {

    private Lecture() {
    }

    static String texte(@Nullable Object o, String defaut) {
        return o == null ? defaut : String.valueOf(o);
    }

    static boolean bool(@Nullable Object o, boolean defaut) {
        if (o instanceof Boolean b) {
            return b;
        }
        if (o instanceof String s) {
            return switch (s.strip().toLowerCase(Locale.ROOT)) {
                case "true", "oui", "yes" -> true;
                case "false", "non", "no" -> false;
                default -> defaut;
            };
        }
        return defaut;
    }

    static long nombre(@Nullable Object o, long defaut) {
        if (o instanceof Number n) {
            return n.longValue();
        }
        if (o instanceof String s) {
            try {
                return Long.parseLong(s.strip());
            } catch (NumberFormatException e) {
                return defaut;
            }
        }
        return defaut;
    }

    static @Nullable UUID uuid(@Nullable Object o) {
        if (o == null) {
            return null;
        }
        try {
            return UUID.fromString(String.valueOf(o).strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static List<UUID> uuids(@Nullable Object o) {
        List<UUID> out = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object x : l) {
                UUID id = uuid(x);
                if (id != null) {
                    out.add(id);
                }
            }
        }
        return out;
    }

    static <E extends Enum<E>> @Nullable E enumeration(Class<E> type, @Nullable Object o, @Nullable E defaut) {
        if (o == null) {
            return defaut;
        }
        try {
            return Enum.valueOf(type, String.valueOf(o).strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return defaut;
        }
    }

    static List<String> uuidsTexte(java.util.Collection<UUID> ids) {
        List<String> out = new ArrayList<>();
        for (UUID id : ids) {
            out.add(id.toString());
        }
        return out;
    }
}
