package fr.leqg.discord;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Codes de liaison : forme, expiration, usage unique, 5 essais par compte Discord, 30 en tout. */
class CodesLiaisonTest {

    private long maintenant = 1_800_000_000_000L;
    private final CodesLiaison codes = new CodesLiaison(10 * 60_000L, new SecureRandom(), () -> maintenant);
    private final UUID adou = UUID.randomUUID();
    private static final String D1 = "111111111111111111";

    @Test
    void formeDuCode() {
        Set<String> vus = new HashSet<>();
        for (int i = 0; i < 300; i++) {
            String c = codes.creer(UUID.randomUUID(), "x").code();
            assertEquals(6, c.length());
            for (char ch : c.toCharArray()) {
                assertTrue(CodesLiaison.ALPHABET.indexOf(ch) >= 0, c);
            }
            assertTrue(c.matches("[^O0I1L]+"), "pas de caractère qu'on confond : " + c);
            vus.add(c);
        }
        assertTrue(vus.size() > 290, "codes tirés au hasard");
        assertEquals("K7M-Q2P", CodesLiaison.afficher("K7MQ2P"));
    }

    @Test
    void saisieTolerante() {
        assertEquals("K7MQ2P", CodesLiaison.normaliser("k7m-q2p"));
        assertEquals("K7MQ2P", CodesLiaison.normaliser(" K7M Q2P "));
        assertNull(CodesLiaison.normaliser("K7MQ2"));
        assertNull(CodesLiaison.normaliser("K7MQ20"), "0 n'est pas dans l'alphabet");
        assertNull(CodesLiaison.normaliser(null));
        assertNull(CodesLiaison.normaliser("A".repeat(100)));
        assertNull(CodesLiaison.normaliser("<click>"));
    }

    @Test
    void codeValableUneFoisPendantDixMinutes() {
        CodesLiaison.Code c = codes.creer(adou, "Adou");
        CodesLiaison.Verdict v = codes.verifier(c.code().toLowerCase(), D1);
        assertNotNull(v.code());
        assertEquals(adou, v.code().uuid());
        // vérifier ne consomme pas (la liaison peut encore être refusée)
        assertNotNull(codes.verifier(c.code(), D1).code());
        codes.consommer(v.code());
        assertEquals(CodesLiaison.Refus.CODE, codes.verifier(c.code(), D1).refus(), "usage unique");
        CodesLiaison.Code c2 = codes.creer(adou, "Adou");
        maintenant += 10 * 60_000L;
        assertEquals(CodesLiaison.Refus.CODE, codes.verifier(c2.code(), "222222222222222222").refus(), "expiré");
        assertNull(codes.enCours(adou));
    }

    @Test
    void unNouveauCodeAnnuleLAncien() {
        CodesLiaison.Code a = codes.creer(adou, "Adou");
        CodesLiaison.Code b = codes.creer(adou, "Adou");
        assertNotEquals(a.code(), b.code());
        assertEquals(CodesLiaison.Refus.CODE, codes.verifier(a.code(), D1).refus());
        assertNotNull(codes.verifier(b.code(), D1).code());
        codes.annuler(adou);
        assertEquals(CodesLiaison.Refus.CODE, codes.verifier(b.code(), "333333333333333333").refus());
    }

    @Test
    void cinqEssaisParCompteDiscordEtParHeure() {
        CodesLiaison.Code bon = codes.creer(adou, "Adou");
        for (int i = 0; i < 5; i++) {
            assertEquals(CodesLiaison.Refus.CODE, codes.verifier("AAAAAA", D1).refus());
        }
        CodesLiaison.Verdict v = codes.verifier(bon.code(), D1);
        assertEquals(CodesLiaison.Refus.TROP_ESSAIS, v.refus(), "même le bon code : trop d'essais");
        assertEquals(maintenant + CodesLiaison.HEURE_MS, v.reessayerA());
        // un autre compte Discord n'est pas gêné
        assertNotNull(codes.verifier(bon.code(), "444444444444444444").code());
        maintenant += CodesLiaison.HEURE_MS;
        assertEquals(CodesLiaison.Refus.CODE, codes.verifier("BBBBBB", D1).refus(), "une heure après : de nouveau permis");
    }

    @Test
    void trenteCodesFauxEnToutFermentLesLiaisonsUneHeure() {
        CodesLiaison.Code bon = codes.creer(adou, "Adou");
        for (int i = 0; i < 30; i++) {
            // 30 comptes Discord différents (chacun sous ses 5 essais)
            codes.verifier("AAAAAA", String.valueOf(100000000000000000L + i));
        }
        assertEquals(1, codes.blocages());
        assertTrue(codes.bloqueJusqua() > maintenant);
        assertEquals(CodesLiaison.Refus.BLOQUE, codes.verifier(bon.code(), "555555555555555555").refus());
        codes.debloquer();
        assertEquals(0, codes.bloqueJusqua());
        assertNotNull(codes.verifier(bon.code(), "555555555555555555").code());
    }

    @Test
    void blocageLeveApresUneHeure() {
        for (int i = 0; i < 30; i++) {
            codes.verifier("AAAAAA", String.valueOf(100000000000000000L + i));
        }
        maintenant += CodesLiaison.HEURE_MS;
        assertEquals(0, codes.bloqueJusqua());
        CodesLiaison.Code bon = codes.creer(adou, "Adou");
        assertNotNull(codes.verifier(bon.code(), "666666666666666666").code());
    }
}
