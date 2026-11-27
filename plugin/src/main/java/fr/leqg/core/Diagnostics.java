package fr.leqg.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Collecteur du bilan de santé (/leqg diag). Chaque module ajoute ses lignes dans
 * {@link Module#diagnose(Diagnostics)} : {@code d.ok("…")}, {@code d.warn("…")}, {@code d.error("…")}, {@code d.info("…")}.
 * Les textes sont en français, courts, et lisibles aussi depuis la console.
 */
public final class Diagnostics {

    public enum Level { OK, INFO, WARN, ERROR }

    public record Line(Level level, String text) {
    }

    private final List<Line> lines = new ArrayList<>();

    public Diagnostics ok(String text) {
        lines.add(new Line(Level.OK, text));
        return this;
    }

    public Diagnostics info(String text) {
        lines.add(new Line(Level.INFO, text));
        return this;
    }

    public Diagnostics warn(String text) {
        lines.add(new Line(Level.WARN, text));
        return this;
    }

    public Diagnostics error(String text) {
        lines.add(new Line(Level.ERROR, text));
        return this;
    }

    /** Ajoute une vérification : OK si {@code condition}, sinon WARN. */
    public Diagnostics check(boolean condition, String okText, String warnText) {
        return condition ? ok(okText) : warn(warnText);
    }

    public List<Line> lines() {
        return Collections.unmodifiableList(lines);
    }

    public long count(Level level) {
        return lines.stream().filter(l -> l.level() == level).count();
    }
}
