package fr.leqg.discord;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les ops de liaison (lier, delier, admin-lier, admin-delier, liens) avec un faux serveur. */
class OperationsLiaisonTest {

    @TempDir
    Path dir;

    private long maintenant = 1_800_000_000_000L;
    private boolean securite;
    private final UUID adou = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID bob = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String DA = "100000000000000001";
    private static final String DB = "100000000000000002";

    /** Les avis donnés aux joueurs et les événements notés. */
    private final List<String> avis = new ArrayList<>();
    private final List<Map<String, Object>> evenements = new ArrayList<>();
    private int sauvegardes;

    private final OperationsLiaison.Joueurs monde = new OperationsLiaison.Joueurs() {
        @Override
        public OperationsLiaison.Joueur trouver(String qui) {
            if (qui.equalsIgnoreCase("Adou") || qui.equals(adou.toString())) {
                return new OperationsLiaison.Joueur(adou, "Adou");
            }
            if (qui.equalsIgnoreCase("Bob")) {
                return new OperationsLiaison.Joueur(bob, "Bob"); // hors ligne, déjà venu
            }
            return null;
        }

        @Override
        public void prevenir(UUID uuid, OperationsLiaison.Avis a, String nomDiscord, String par) {
            avis.add(uuid + " " + a + " " + nomDiscord + " " + par);
        }

        @Override
        public void sauver() {
            sauvegardes++;
        }
    };

    private final Liens liens = new Liens(Path.of("inutilise"), w -> { });
    private final CodesLiaison codes = new CodesLiaison(600_000, new SecureRandom(), () -> maintenant);
    private final OperationsLiaison ops = new OperationsLiaison(liens, codes, monde, (type, kv) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i + 1] != null) {
                m.put(String.valueOf(kv[i]), kv[i + 1]);
            }
        }
        evenements.add(m);
    }, () -> securite, () -> maintenant);

    private static JsonObject args(String... kv) {
        JsonObject o = new JsonObject();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            o.addProperty(kv[i], kv[i + 1]);
        }
        return o;
    }

    private static final OperationsLiaison.Par JOUEUR = new OperationsLiaison.Par(DA, "adou", false);
    private static final OperationsLiaison.Par ADMIN = new OperationsLiaison.Par("999999999999999999", "leo", true);

    @Test
    void lierAvecUnCode() {
        String c = codes.creer(adou, "Adou").code();
        JsonObject r = ops.lier(args("code", CodesLiaison.afficher(c).toLowerCase(), "discord", DA, "nom", "adou"), JOUEUR);
        assertTrue(r.get("ok").getAsBoolean(), r.toString());
        assertEquals("Adou", r.get("pseudo").getAsString());
        assertEquals(adou, liens.parDiscord(DA).uuid());
        assertEquals(1, sauvegardes);
        assertEquals(List.of(adou + " LIE adou "), avis);
        Map<String, Object> ev = evenements.getFirst();
        assertEquals("lien", ev.get("type"));
        assertEquals(Boolean.TRUE, ev.get("equipe"), "pour le salon de l'équipe seulement");
        assertEquals(Boolean.FALSE, ev.get("admin"));
        assertEquals("Adou", ev.get("joueur"));
        assertEquals(DA, ev.get("discord"));
        // usage unique
        assertEquals("code", ops.lier(args("code", c, "discord", DB, "nom", "bob"), JOUEUR).get("erreur").getAsString());
    }

    @Test
    void refusDeLier() {
        assertEquals("forme", ops.lier(args("code", "AAAAAA", "discord", "abc", "nom", "x"), JOUEUR).get("erreur")
                .getAsString());
        assertEquals("forme", ops.lier(args("code", "AAAAAA", "discord", DA), JOUEUR).get("erreur").getAsString());
        assertEquals("code", ops.lier(args("code", "AAAAAA", "discord", DA, "nom", "x"), JOUEUR).get("erreur")
                .getAsString());
        // déjà lié
        String c = codes.creer(adou, "Adou").code();
        ops.lier(args("code", c, "discord", DA, "nom", "adou"), JOUEUR);
        String c2 = codes.creer(bob, "Bob").code();
        JsonObject r = ops.lier(args("code", c2, "discord", DA, "nom", "adou"), JOUEUR);
        assertEquals("deja-lie", r.get("erreur").getAsString());
        assertEquals("Adou", r.get("pseudo").getAsString());
        // le code de Bob n'a pas été consommé par ce refus
        assertTrue(ops.lier(args("code", c2, "discord", DB, "nom", "bob"), JOUEUR).has("ok"));
        // compte Minecraft déjà lié à quelqu'un d'autre
        String c3 = codes.creer(adou, "Adou").code();
        assertEquals("compte-deja-lie", ops.lier(args("code", c3, "discord", "100000000000000003", "nom", "z"), JOUEUR)
                .get("erreur").getAsString());
        // mode sécurité
        securite = true;
        assertEquals("securite", ops.lier(args("code", c3, "discord", "100000000000000004", "nom", "z"), JOUEUR)
                .get("erreur").getAsString());
    }

    @Test
    void nomDiscordRenduSur() {
        String c = codes.creer(adou, "Adou").code();
        ops.lier(args("code", c, "discord", DA, "nom", "<click:run_command:/op x>\u0000‮" + "a".repeat(60)), JOUEUR);
        String n = liens.parDiscord(DA).nomDiscord();
        assertFalse(n.contains("\u0000") || n.contains("‮"), n);
        assertTrue(n.length() <= 40);
        // le texte est gardé tel quel (il est inséré sans interprétation en jeu, échappé par le bot sur Discord)
        assertTrue(n.startsWith("<click:run_command:/op x>"));
    }

    @Test
    void delierDepuisDiscord() {
        String c = codes.creer(adou, "Adou").code();
        ops.lier(args("code", c, "discord", DA, "nom", "adou"), JOUEUR);
        evenements.clear();
        avis.clear();
        JsonObject r = ops.delier(args("discord", DA), JOUEUR);
        assertTrue(r.has("ok"));
        assertNull(liens.parUuid(adou));
        assertEquals("delien", evenements.getFirst().get("type"));
        assertEquals("discord", evenements.getFirst().get("origine"));
        assertEquals(Boolean.TRUE, evenements.getFirst().get("equipe"));
        assertEquals(List.of(adou + " DELIE_DEPUIS_DISCORD adou "), avis);
        assertEquals("pas-lie", ops.delier(args("discord", DA), JOUEUR).get("erreur").getAsString());
    }

    @Test
    void adminLieEtDelieUnJoueurHorsLigne() {
        JsonObject r = ops.adminLier(args("discord", DB, "nom", "bob", "joueur", "bob"), ADMIN);
        assertTrue(r.has("ok"), r.toString());
        assertEquals("leo (Discord)", r.get("par").getAsString());
        assertEquals(bob, liens.parDiscord(DB).uuid());
        assertEquals(List.of(bob + " LIE_PAR_ADMIN bob leo (Discord)"), avis);
        Map<String, Object> ev = evenements.getFirst();
        assertEquals("lien", ev.get("type"));
        assertEquals(Boolean.TRUE, ev.get("admin"));
        assertEquals("leo (Discord)", ev.get("par"));
        assertEquals(Boolean.TRUE, ev.get("equipe"));
        // refus
        assertEquals("admin", ops.adminLier(args("discord", DA, "nom", "a", "joueur", "Adou"), JOUEUR).get("erreur")
                .getAsString(), "seulement pour un admin");
        assertEquals("joueur-inconnu", ops.adminLier(args("discord", DA, "nom", "a", "joueur", "Personne"), ADMIN)
                .get("erreur").getAsString());
        JsonObject deja = ops.adminLier(args("discord", DA, "nom", "a", "joueur", "Bob"), ADMIN);
        assertEquals("compte-deja-lie", deja.get("erreur").getAsString());
        assertEquals(DB, deja.get("discord").getAsString());
        // délier par pseudo
        avis.clear();
        evenements.clear();
        assertTrue(ops.adminDelier(args("joueur", "BOB"), ADMIN).has("ok"));
        assertEquals("admin", evenements.getFirst().get("origine"));
        assertEquals(List.of(bob + " DELIE_PAR_ADMIN bob leo (Discord)"), avis);
        assertEquals("pas-lie", ops.adminDelier(args("discord", DB), ADMIN).get("erreur").getAsString());
        assertEquals("admin", ops.adminDelier(args("discord", DB), JOUEUR).get("erreur").getAsString());
        assertEquals("forme", ops.adminDelier(new JsonObject(), ADMIN).get("erreur").getAsString());
    }

    @Test
    void adminLierAnnuleLeCodeEnCours() {
        String c = codes.creer(adou, "Adou").code();
        ops.adminLier(args("discord", DA, "nom", "adou", "joueur", adou.toString()), ADMIN);
        assertEquals("code", ops.lier(args("code", c, "discord", DB, "nom", "b"), JOUEUR).get("erreur").getAsString());
    }

    @Test
    void lesGestesEnJeu() {
        ops.adminLier(args("discord", DA, "nom", "adou", "joueur", "Adou"), ADMIN);
        evenements.clear();
        avis.clear();
        assertEquals(DA, ops.delierEnJeu(adou).discord());
        assertEquals("jeu", evenements.getFirst().get("origine"));
        assertTrue(avis.isEmpty(), "il est là : la commande lui répond elle-même");
        assertNull(ops.delierEnJeu(adou));
        ops.adminLier(args("discord", DA, "nom", "adou", "joueur", "Adou"), ADMIN);
        evenements.clear();
        assertEquals(adou, ops.delierParAdminEnJeu("adou", "console").uuid());
        assertEquals("console", evenements.getFirst().get("par"));
        assertNull(ops.delierParAdminEnJeu("Personne", "console"));
    }

    @Test
    void pseudoChangeDesigneLeJoueurDAujourdhui() {
        // Bob, lié, s'appelait « Adou » (son lien garde ce pseudo tant qu'il ne revient pas) ; le vrai Adou d'aujourd'hui
        // n'est pas lié : « delier Adou » ne doit pas délier Bob
        liens.lier(new Liens.Lien(bob, "Adou", DB, "bob", maintenant, ""));
        assertEquals("pas-lie", ops.adminDelier(args("joueur", "Adou"), ADMIN).get("erreur").getAsString());
        assertNull(ops.delierParAdminEnJeu("Adou", "console"));
        assertEquals(bob, liens.parDiscord(DB).uuid(), "Bob reste lié");
        // un joueur que le serveur ne connaît plus : le pseudo retenu dans le lien sert encore
        UUID vieux = UUID.fromString("33333333-3333-3333-3333-333333333333");
        liens.lier(new Liens.Lien(vieux, "Ancien", DA, "ancien", maintenant, ""));
        assertEquals(vieux, ops.delierParAdminEnJeu("Ancien", "console").uuid());
    }

    @Test
    void listeDesLiens() {
        ops.adminLier(args("discord", DA, "nom", "adou", "joueur", "Adou"), ADMIN);
        JsonObject r = ops.listeLiens();
        assertEquals(1, r.getAsJsonArray("liens").size());
        JsonObject l = r.getAsJsonArray("liens").get(0).getAsJsonObject();
        assertEquals(adou.toString(), l.get("uuid").getAsString());
        assertEquals(DA, l.get("discord").getAsString());
        assertEquals(maintenant, l.get("depuis").getAsLong());
        assertTrue(r.get("maj").getAsLong() > 0);
    }
}
