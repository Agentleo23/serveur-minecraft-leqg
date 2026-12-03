package fr.leqg.discord;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La liste fermée des ops (2.5.3) : les ops L2 et L4 vont au module, avec « par » ; sans module, elles ne comptent pas comme échec. */
class OperationsDiscordTest {

    @TempDir
    Path dir;

    @Test
    void opsL2EtListeDansEtat() {
        JournalEvenements j = new JournalEvenements(dir, w -> { }, System::currentTimeMillis);
        j.ouvrir();
        List<String> recus = new ArrayList<>();
        OperationsDiscord ops = new OperationsDiscord(JsonObject::new, j, d -> { }, (op, args, par, t) -> {
            recus.add(op + " " + args + " " + par);
            JsonObject o = new JsonObject();
            o.addProperty("ok", true);
            return o;
        });
        JsonObject par = new JsonObject();
        par.addProperty("discord", "100000000000000001");
        par.addProperty("nom", "leo");
        par.addProperty("admin", true);
        for (String op : OperationsDiscord.L2) {
            OperationsDiscord.Resultat r = ops.traiter(op, new JsonObject(), par, 1);
            assertTrue(r.json().has("ok"), op);
            assertFalse(r.echec());
        }
        assertEquals(9, recus.size());
        assertTrue(recus.getFirst().endsWith("Par[discord=100000000000000001, nom=leo, admin=true]"), recus.getFirst());
        JsonObject e = ops.traiter("etat", new JsonObject(), null, 5).json();
        assertEquals(List.of("etat", "evenements", "liens", "lier", "delier", "admin-lier", "admin-delier", "stats",
                "stats-tous", "inventaire", "fiche"), e.getAsJsonArray("ops").asList().stream().map(x -> x.getAsString()).toList());
        // inventée : échec
        assertEquals("inconnue", ops.traiter("console", new JsonObject(), null, 5).json().get("erreur").getAsString());
        assertTrue(ops.traiter("console", new JsonObject(), null, 5).echec());
        // sans le module (L1 seule) : les ops L2 répondent « inconnue » sans compter comme un échec
        OperationsDiscord l1 = new OperationsDiscord(JsonObject::new, j, d -> { });
        for (String op : List.of("lier", "inventaire", "fiche")) {
            OperationsDiscord.Resultat r = l1.traiter(op, new JsonObject(), par, 1);
            assertEquals("inconnue", r.json().get("erreur").getAsString());
            assertFalse(r.echec(), op);
        }
        j.fermer();
    }
}
