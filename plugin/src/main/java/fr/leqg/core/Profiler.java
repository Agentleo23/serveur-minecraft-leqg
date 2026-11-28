package fr.leqg.core;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Mini-profileur par échantillonnage du thread principal (pour {@code /leqg diag perf}) : répond à « est-ce LEQG qui
 * fait ramer le serveur, et quelle partie ? » sans outil externe (le conteneur de production n'a pas forcément jcmd).
 *
 * <p>Un fil démon relève la pile du thread principal toutes les {@link #PERIOD_MS} ms via {@link ThreadMXBean}
 * (API JMX, sûre depuis n'importe quel fil ; coût : quelques microsecondes par relevé). Un seul profil à la fois.</p>
 */
public final class Profiler {

    static final long PERIOD_MS = 10;
    private static final int DEPTH = 96;
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    /** Fin prévue du profil en cours (ms, horloge système) : « perf dernier » dit quand revenir. */
    private static volatile long endsAt;

    /** Résultat : part du thread principal passée dans LEQG, par point d'entrée et par méthode. */
    public record Report(int samples, int busy, int leqg, List<Map.Entry<String, Integer>> entries,
                         List<Map.Entry<String, Integer>> inner) {
        public double leqgPercent() {
            return samples == 0 ? 0 : 100.0 * leqg / samples;
        }

        public double busyPercent() {
            return samples == 0 ? 0 : 100.0 * busy / samples;
        }
    }

    private Profiler() {
    }

    /**
     * Lance un profil de {@code seconds} secondes du fil {@code mainThread} ; {@code done} est appelé depuis le fil
     * du profileur (le replanifier sur le thread principal pour répondre). @return false si un profil tourne déjà.
     */
    public static boolean start(Thread mainThread, int seconds, Consumer<Report> done) {
        if (!RUNNING.compareAndSet(false, true)) {
            return false;
        }
        endsAt = System.currentTimeMillis() + seconds * 1000L;
        Thread t = new Thread(() -> {
            try {
                done.accept(sample(mainThread.threadId(), seconds * 1000L));
            } finally {
                RUNNING.set(false);
            }
        }, "LEQG-profil");
        t.setDaemon(true);
        t.start();
        return true;
    }

    /**
     * Temps (ms) avant la fin du profil en cours, 0 s'il est en train de se terminer ; -1 si aucun profil ne tourne.
     *
     * @param now horloge système (ms)
     */
    public static long remainingMillis(long now) {
        return RUNNING.get() ? Math.max(0, endsAt - now) : -1;
    }

    /** Secondes à annoncer pour un temps restant (arrondi au-dessus, au moins 1 : « prêt dans 1 s »). */
    public static long waitSeconds(long remainingMs) {
        return Math.max(1, (Math.max(0, remainingMs) + 999) / 1000);
    }

    private static Report sample(long threadId, long durationMs) {
        ThreadMXBean mx = ManagementFactory.getThreadMXBean();
        Map<String, Integer> entries = new HashMap<>();
        Map<String, Integer> inner = new HashMap<>();
        int samples = 0;
        int busy = 0;
        int leqg = 0;
        long end = System.currentTimeMillis() + durationMs;
        while (System.currentTimeMillis() < end) {
            ThreadInfo info = mx.getThreadInfo(threadId, DEPTH);
            if (info == null) {
                break; // le thread n'existe plus (arrêt du serveur)
            }
            samples++;
            StackTraceElement[] st = info.getStackTrace();
            if (!isIdle(st)) {
                busy++;
            }
            int innermost = -1;
            int outermost = -1;
            for (int i = 0; i < st.length; i++) {
                if (st[i].getClassName().startsWith("fr.leqg.")) {
                    if (innermost < 0) {
                        innermost = i;
                    }
                    outermost = i;
                }
            }
            if (innermost >= 0) {
                leqg++;
                entries.merge(label(st[outermost]), 1, Integer::sum);
                inner.merge(label(st[innermost]), 1, Integer::sum);
            }
            try {
                Thread.sleep(PERIOD_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return new Report(samples, busy, leqg, top(entries, 8), top(inner, 8));
    }

    /** Le thread principal attend le prochain tick (temps libre, pas de la charge). */
    static boolean isIdle(StackTraceElement[] st) {
        for (int i = 0; i < Math.min(st.length, 12); i++) {
            String m = st[i].getClassName() + "." + st[i].getMethodName();
            if (m.contains("waitUntilNextTick") || m.contains("managedBlock") || m.endsWith("LockSupport.parkNanos")
                    || m.endsWith("Thread.sleep") || m.contains("waitForTasks")) {
                return true;
            }
        }
        return false;
    }

    static String label(StackTraceElement e) {
        String cls = e.getClassName();
        int dot = cls.lastIndexOf('.');
        String pkg = cls.startsWith("fr.leqg.") && dot > 8 ? cls.substring(8, dot) + "." : "";
        String simple = cls.substring(dot + 1);
        int dollar = simple.indexOf('$');
        if (dollar > 0) {
            simple = simple.substring(0, dollar); // lambdas et classes internes regroupées
        }
        String method = e.getMethodName().startsWith("lambda$") ? "lambda" : e.getMethodName();
        return pkg + simple + "." + method;
    }

    private static List<Map.Entry<String, Integer>> top(Map<String, Integer> m, int n) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(m.entrySet());
        list.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
        return list.subList(0, Math.min(n, list.size()));
    }

    /** Ligne de rapport « 1,2 % survie.SurvieModule.tick ». */
    public static String line(Map.Entry<String, Integer> e, int samples) {
        return String.format(Locale.ROOT, "%5.2f %%  %s", samples == 0 ? 0 : 100.0 * e.getValue() / samples, e.getKey());
    }
}
