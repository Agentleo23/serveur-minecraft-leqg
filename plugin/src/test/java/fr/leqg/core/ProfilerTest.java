package fr.leqg.core;

import org.junit.jupiter.api.Test;

import java.util.Map;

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
}
