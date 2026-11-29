package fr.leqg.core.espace;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Coffres de test : chaque champ a une valeur qui n'est pas celle par défaut. */
final class Coffres {

    static final UUID JOUEUR = UUID.fromString("8e1c469f-1492-3b9f-a834-8c4517d99799");

    private Coffres() {
    }

    static String bytes(long seed, int n) {
        byte[] b = new byte[n];
        new Random(seed).nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    static CoffreSurvie complet() {
        return complet(JOUEUR, "20261129-103000-a1b2c3");
    }

    static CoffreSurvie complet(UUID joueur, String session) {
        CoffreSurvie.Meta meta = new CoffreSurvie.Meta(session, joueur, "Élodie_42", 1_796_000_123_456L, "COMMANDE",
                "2.2.0", "26.3-264-26e0e63 (MC: 26.3)", 4671);
        CoffreSurvie.Lieu lieu = new CoffreSurvie.Lieu("minecraft:overworld", "world", "0b8b5c6e-1f9d-4b8e-9d2a-3c4b5a6d7e8f",
                -1234.567891234, 63.0625, 98765.4321, -179.99f, 89.5f);
        CoffreSurvie.Objets objets = new CoffreSurvie.Objets(bytes(1, 4096), bytes(2, 300), bytes(3, 80), 7, 41,
                bytes(4, 2500), 23, 4);
        CoffreSurvie.Corps corps = new CoffreSurvie.Corps(
                37, 0.123456789f, 4321, 2,
                13.5, 4.0, 17, 3.25f, 1.75f,
                60, 15, 70,
                212, 300, 45, "TRUE", 80, 2.5f,
                0.1, -0.0784000015258789, -0.2, 3, 2, 10, 120,
                "CREATIVE", true, true, 0.05f, 0.25f, "FALSE",
                2, 400, 1200, -123456789,
                true, true, true, true, false, false);
        Map<String, Double> attributs = new LinkedHashMap<>();
        attributs.put("minecraft:max_health", 24.0);
        attributs.put("minecraft:scale", 1.0);
        attributs.put("minecraft:movement_speed", 0.10000000149011612);
        attributs.put("minecraft:armor", 0.0);
        attributs.put("minecraft:luck", -1.5);
        CoffreSurvie.Effet hidden2 = new CoffreSurvie.Effet("minecraft:speed", 72000, 0, false, true, true, null);
        CoffreSurvie.Effet hidden1 = new CoffreSurvie.Effet("minecraft:speed", 9600, 1, false, true, true, hidden2);
        List<CoffreSurvie.Effet> effets = List.of(
                new CoffreSurvie.Effet("minecraft:night_vision", -1, 0, true, false, false, null),
                new CoffreSurvie.Effet("minecraft:speed", 600, 2, false, true, true, hidden1));
        Map<String, Integer> stats = new LinkedHashMap<>();
        for (int i = 0; i < 78; i++) {
            stats.put("minecraft:stat_" + i, i * 7919 + 1);
        }
        stats.put("minecraft:time_since_rest", 71_999);
        stats.put("minecraft:play_time", 1_234_567);
        return new CoffreSurvie(meta, lieu, objets, corps, attributs, List.of("minecraft:max_health leqg:essai",
                "minecraft:movement_speed minecraft:sprinting"), effets, stats,
                new CoffreSurvie.Lieu("minecraft:the_nether", "world_nether", null, 12.5, 40, -8.25, 0f, 0f),
                new CoffreSurvie.Lieu("minecraft:overworld", "world", null, 100, 70, 100, 90f, 0f),
                List.of("leqg_test", "équipe_rouge"));
    }

    /** Le plus petit coffre possible (sans dernier lieu de mort, sans point de réapparition, sans effets). */
    static CoffreSurvie minimal(UUID joueur, String session) {
        CoffreSurvie c = complet(joueur, session);
        return new CoffreSurvie(c.meta(), c.lieu(), c.objets(), CoffreSurvie.Corps.neuf(), Map.of(), List.of(), List.of(),
                Map.of(), null, null, List.of());
    }
}
