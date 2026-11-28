package fr.leqg.core;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Étiquettes et détection du temps libre du mini-profileur (/leqg diag perf). */
class ProfilerTest {

    private static StackTraceElement frame(String cls, String method) {
        return new StackTraceElement(cls, method, "X.java", 1);
    }

    @Test
    void etiquetteCourteRegroupeLesLambdas() {
        assertEquals("brume.MistRenderer.run", Profiler.label(frame("fr.leqg.brume.MistRenderer", "run")));
        assertEquals("brume.GuardListener.lambda", Profiler.label(frame("fr.leqg.brume.GuardListener$1", "lambda$onMove$3")));
        assertEquals("ProgressionModule.tick", Profiler.label(frame("fr.leqg.ProgressionModule", "tick")));
        assertEquals("CraftWorld.spawnParticle", Profiler.label(frame("org.bukkit.craftbukkit.CraftWorld", "spawnParticle")));
    }

    @Test
    void attenteDuProchainTickNestPasDeLaCharge() {
        StackTraceElement[] idle = {
                frame("jdk.internal.misc.Unsafe", "park"),
                frame("java.util.concurrent.locks.LockSupport", "parkNanos"),
                frame("net.minecraft.server.MinecraftServer", "waitUntilNextTick"),
        };
        assertTrue(Profiler.isIdle(idle));
        StackTraceElement[] busy = {
                frame("fr.leqg.brume.MistRenderer", "run"),
                frame("org.bukkit.craftbukkit.scheduler.CraftTask", "run"),
                frame("net.minecraft.server.MinecraftServer", "tickServer"),
        };
        assertFalse(Profiler.isIdle(busy));
    }

    @Test
    void pourcentageDuneLigne() {
        assertEquals(" 2.50 %  brume.MistRenderer.run", Profiler.line(Map.entry("brume.MistRenderer.run", 25), 1000));
        assertEquals(" 0.00 %  x", Profiler.line(Map.entry("x", 3), 0));
    }

    @Test
    void secondesAAnnoncerArrondiesAuDessus() {
        assertEquals(1, Profiler.waitSeconds(-1));
        assertEquals(1, Profiler.waitSeconds(0)); // en train de se terminer : « prêt dans 1 s »
        assertEquals(1, Profiler.waitSeconds(1));
        assertEquals(1, Profiler.waitSeconds(1000));
        assertEquals(2, Profiler.waitSeconds(1001));
        assertEquals(10, Profiler.waitSeconds(9500));
    }

    @Test
    void profilEnCoursPuisTermine() throws Exception {
        assertEquals(-1, Profiler.remainingMillis(System.currentTimeMillis()), "aucun profil au départ");
        CountDownLatch done = new CountDownLatch(1);
        assertTrue(Profiler.start(Thread.currentThread(), 1, r -> done.countDown()));
        long left = Profiler.remainingMillis(System.currentTimeMillis());
        assertTrue(left > 0 && left <= 1000, "temps restant : " + left);
        assertFalse(Profiler.start(Thread.currentThread(), 1, r -> { }), "un seul profil à la fois");
        assertTrue(done.await(10, TimeUnit.SECONDS), "le profil se termine");
        long until = System.currentTimeMillis() + 5000;
        while (Profiler.remainingMillis(System.currentTimeMillis()) != -1 && System.currentTimeMillis() < until) {
            Thread.sleep(10);
        }
        assertEquals(-1, Profiler.remainingMillis(System.currentTimeMillis()), "plus de profil en cours");
    }
}
