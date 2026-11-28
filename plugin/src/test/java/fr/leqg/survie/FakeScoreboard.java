package fr.leqg.survie;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Faux tableau des scores en mémoire (sans serveur), qui se comporte comme celui de Paper pour ce dont
 * {@link Sidebars#mirrorDisplays} a besoin, et note chaque écriture (ce qui partirait vers les joueurs) dans
 * {@link #writes}. Une méthode non prévue lève une exception : le test le dit tout de suite.
 */
final class FakeScoreboard {

    /** Un objectif du faux tableau. */
    final class Obj {
        final String name;
        final Criteria criteria;
        Component title;
        RenderType render;
        NumberFormat format;
        final Map<String, Integer> scores = new LinkedHashMap<>();
        final Map<String, NumberFormat> formats = new HashMap<>();
        boolean registered = true;
        final Objective proxy;

        Obj(String name, Criteria criteria, Component title, RenderType render) {
            this.name = name;
            this.criteria = criteria;
            this.title = title;
            this.render = render;
            this.proxy = proxy(Objective.class, this::onObjective);
        }

        /** Le score d'un joueur, ou null s'il n'en a pas. */
        Integer score(String entry) {
            return scores.get(entry);
        }

        private Object onObjective(Method m, Object[] a) {
            if (!registered && !m.getName().equals("getName")) {
                throw new IllegalStateException("objectif retiré : " + name);
            }
            int n = a == null ? 0 : a.length;
            switch (m.getName()) {
                case "getName" -> {
                    return name;
                }
                case "getTrackedCriteria" -> {
                    return criteria;
                }
                case "getScoreboard" -> {
                    return board;
                }
                case "displayName" -> {
                    if (n == 0) {
                        return title;
                    }
                    title = (Component) a[0];
                    writes.add("titre " + name);
                    return null;
                }
                case "getRenderType" -> {
                    return render;
                }
                case "setRenderType" -> {
                    render = (RenderType) a[0];
                    writes.add("rendu " + name + " " + render);
                    return null;
                }
                case "numberFormat" -> {
                    if (n == 0) {
                        return format;
                    }
                    format = (NumberFormat) a[0];
                    writes.add("format " + name);
                    return null;
                }
                case "getDisplaySlot" -> {
                    for (Map.Entry<DisplaySlot, Obj> e : slots.entrySet()) {
                        if (e.getValue() == this) {
                            return e.getKey();
                        }
                    }
                    return null;
                }
                case "setDisplaySlot" -> {
                    // comme Paper : l'objectif quitte ses anciens emplacements
                    slots.values().removeIf(o -> o == this);
                    if (a[0] != null) {
                        slots.put((DisplaySlot) a[0], this);
                    }
                    writes.add("emplacement " + name + " " + a[0]);
                    return null;
                }
                case "getScore" -> {
                    if (!(a[0] instanceof String entry)) {
                        throw new UnsupportedOperationException("getScore(" + a[0] + ")");
                    }
                    return scoreProxy(entry, this);
                }
                case "unregister" -> {
                    registered = false;
                    objectives.remove(name);
                    slots.values().removeIf(o -> o == this);
                    writes.add("retrait " + name);
                    return null;
                }
                default -> throw new UnsupportedOperationException("Objective." + m.getName());
            }
        }
    }

    final Map<String, Obj> objectives = new LinkedHashMap<>();
    final Map<DisplaySlot, Obj> slots = new EnumMap<>(DisplaySlot.class);
    /** Écritures, dans l'ordre (rien ici = rien d'envoyé aux joueurs). */
    final List<String> writes = new ArrayList<>();
    final Scoreboard board = proxy(Scoreboard.class, this::onBoard);

    /** Ajoute un objectif (sans le noter dans {@link #writes}) : pour préparer le tableau principal d'un test. */
    Obj add(String name, String title, RenderType render) {
        Obj o = new Obj(name, FakeScoreboard.criteria("dummy"), Component.text(title), render);
        objectives.put(name, o);
        return o;
    }

    /** Affiche un objectif dans un emplacement (null : vide l'emplacement), sans le noter. */
    void show(DisplaySlot slot, Obj o) {
        if (o == null) {
            slots.remove(slot);
        } else {
            slots.put(slot, o);
        }
    }

    Obj get(String name) {
        return objectives.get(name);
    }

    private Object onBoard(Method m, Object[] a) {
        switch (m.getName()) {
            case "getObjective" -> {
                Obj o = a[0] instanceof DisplaySlot slot ? slots.get(slot) : objectives.get((String) a[0]);
                return o == null ? null : o.proxy;
            }
            case "registerNewObjective" -> {
                if (a.length != 4 || !(a[1] instanceof Criteria c) || !(a[2] instanceof Component title)) {
                    throw new UnsupportedOperationException("registerNewObjective" + List.of(a));
                }
                String name = (String) a[0];
                if (objectives.containsKey(name)) {
                    throw new IllegalArgumentException("objectif déjà là : " + name);
                }
                Obj o = new Obj(name, c, title, (RenderType) a[3]);
                objectives.put(name, o);
                writes.add("nouvel objectif " + name);
                return o.proxy;
            }
            case "getEntries" -> {
                Set<String> all = new LinkedHashSet<>();
                for (Obj o : objectives.values()) {
                    all.addAll(o.scores.keySet());
                }
                return all;
            }
            default -> throw new UnsupportedOperationException("Scoreboard." + m.getName());
        }
    }

    private Score scoreProxy(String entry, Obj o) {
        return proxy(Score.class, (m, a) -> {
            if (!o.registered) {
                throw new IllegalStateException("objectif retiré : " + o.name);
            }
            int n = a == null ? 0 : a.length;
            switch (m.getName()) {
                case "getEntry" -> {
                    return entry;
                }
                case "getObjective" -> {
                    return o.proxy;
                }
                case "isScoreSet" -> {
                    return o.scores.containsKey(entry);
                }
                case "getScore" -> {
                    return o.scores.getOrDefault(entry, 0);
                }
                case "setScore" -> {
                    o.scores.put(entry, (Integer) a[0]);
                    writes.add("score " + o.name + " " + entry + " " + a[0]);
                    return null;
                }
                case "resetScore" -> {
                    o.scores.remove(entry);
                    o.formats.remove(entry);
                    writes.add("effacé " + o.name + " " + entry);
                    return null;
                }
                case "numberFormat" -> {
                    if (n == 0) {
                        return o.scores.containsKey(entry) ? o.formats.get(entry) : null;
                    }
                    o.scores.putIfAbsent(entry, 0); // comme Paper : le score est créé au besoin
                    if (a[0] == null) {
                        o.formats.remove(entry);
                    } else {
                        o.formats.put(entry, (NumberFormat) a[0]);
                    }
                    writes.add("format " + o.name + " " + entry);
                    return null;
                }
                default -> throw new UnsupportedOperationException("Score." + m.getName());
            }
        });
    }

    /** Faux critère (les vrais, comme {@link Criteria#DUMMY}, demandent un serveur lancé). */
    static Criteria criteria(String name) {
        return proxy(Criteria.class, (m, a) -> switch (m.getName()) {
            case "getName" -> name;
            case "isReadOnly" -> false;
            case "getDefaultRenderType" -> RenderType.INTEGER;
            default -> throw new UnsupportedOperationException("Criteria." + m.getName());
        });
    }

    /** Une interface Bukkit simulée par {@code body} ; equals, hashCode et toString suivent l'identité. */
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Body body) {
        InvocationHandler h = (self, m, a) -> switch (m.getName()) {
            case "equals" -> self == a[0];
            case "hashCode" -> System.identityHashCode(self);
            case "toString" -> "faux " + type.getSimpleName();
            default -> body.call(m, a);
        };
        return (T) Proxy.newProxyInstance(FakeScoreboard.class.getClassLoader(), new Class<?>[]{type}, h);
    }

    @FunctionalInterface
    private interface Body {
        Object call(Method m, Object[] args);
    }
}
