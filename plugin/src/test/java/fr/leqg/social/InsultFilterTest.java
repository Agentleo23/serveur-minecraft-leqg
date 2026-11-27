package fr.leqg.social;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mécanique du filtre (normalisation, mots entiers, expressions, censure) sur une petite liste. */
class InsultFilterTest {

    private final InsultFilter filter = InsultFilter.of(
            List.of("con", "conne", "connard", "pute", "fdp", "encul*", "fils de pute", "nique ta mère", "sale noir", "salope"),
            List.of("cône"));

    private boolean found(String text) {
        return filter.check(text).found();
    }

    private String censor(String text) {
        return filter.censor(text, "***");
    }

    @Test
    void normalisationDeBase() {
        assertEquals("encule", InsultFilter.normalizePlain("ENCULÉ", false));
        assertEquals("salope", InsultFilter.normalizePlain("S4L0P3", false));
        assertEquals("salope", InsultFilter.normalizePlain("$@lope", false));
        assertEquals("coeur", InsultFilter.normalizePlain("Cœur", false));
        assertEquals("con", InsultFilter.normalizePlain("ｃｏｎ", false)); // pleine chasse
        assertEquals("salut toi", InsultFilter.normalizePlain("Salut   toi !", false));
        assertEquals("conard", InsultFilter.collapse("coonnnaaard"));
        assertEquals("cone", InsultFilter.collapse("conne"));
    }

    @Test
    void motsEntiersSeulement() {
        assertTrue(found("t'es con"));
        assertTrue(found("CON !"));
        assertTrue(found("quel con."));
        // le cœur du sujet : pas de faux positifs sur les mots qui CONTIENNENT « con »
        for (String ok : List.of("contre", "conseil", "bascon", "déconner", "second", "confiance", "conte", "connexion",
                "connerie", "concon", "icône", "flacon", "Bacon", "c'est contre-productif", "Con2")) {
            assertFalse(found(ok), () -> "faux positif : " + ok);
        }
        assertFalse(found("un député réputé, une dispute, un putois, un computer"));
        assertFalse(found("ma salopette est sale"));
    }

    @Test
    void lettresRepeteesEtPluriel() {
        assertTrue(found("connnnnard"));
        assertTrue(found("coooon"));
        assertTrue(found("conard"));          // une seule lettre au lieu de deux
        assertTrue(found("les cons"));        // pluriel toléré
        assertTrue(found("des putes"));
        assertTrue(found("connes"));
    }

    @Test
    void motsAutorisesAvantReduction() {
        // « cône » et « conne » se réduisent tous deux en « cone » : cône est autorisé, conne non
        assertFalse(found("un cône de signalisation"));
        assertFalse(found("deux cônes"));
        assertTrue(found("espèce de conne"));
        assertTrue(found("c0nn3"));
    }

    @Test
    void leetspeakEtSeparateurs() {
        assertTrue(found("c0nn4rd"));
        assertTrue(found("p.u.t.e"));
        assertTrue(found("f_d_p"));
        assertTrue(found("f-d-p"));
        assertTrue(found("sa1ope"));          // 1 = l (seconde passe)
        assertTrue(found("con​nard"));   // espace de largeur nulle
        assertTrue(found("c o n n a r d"));   // lettres espacées
        assertTrue(found("f d p"));
        assertFalse(found("a b"));
        assertFalse(found("x y z"));
    }

    @Test
    void prefixes() {
        assertTrue(found("enculé"));
        assertTrue(found("ENCULER"));
        assertTrue(found("3ncul3"));
        assertFalse(found("inculte"));
    }

    @Test
    void expressions() {
        assertTrue(found("fils de pute"));
        assertTrue(found("fils-de-pute"));
        assertTrue(found("nique ta mère"));
        assertTrue(found("NIQUE TA MERE"));
        assertTrue(found("sale noir"));
        // une virgule casse l'expression ; « sale » et « noir » seuls ne sont pas interdits
        assertFalse(found("mon pull est sale, noir de suie"));
        assertFalse(found("le chat noir est sale"));
        assertFalse(found("une salle noire"));
    }

    @Test
    void censureEtPositions() {
        assertEquals("t'es un *** !", censor("t'es un connard !"));
        assertEquals("*** et ***", censor("connard et salope"));
        assertEquals("ah le ***", censor("ah le fils de pute"));
        assertEquals("😀 ***", censor("😀 connard"));
        assertEquals("rien à voir", censor("rien à voir"));
        assertEquals("*** !", censor("c o n n a r d !"));
        InsultFilter.Result r = filter.check("connard et fdp");
        assertEquals(List.of("connard", "fdp"), r.entries());
    }

    @Test
    void remplacementParDefaut() {
        assertEquals("***", filter.check("connard").censor(""));
        assertEquals("[censuré]", filter.check("connard").censor("[censuré]"));
    }

    @Test
    void listeVideOuInvalide() {
        InsultFilter empty = InsultFilter.of(List.of(" ", "", "!!!"), List.of());
        assertTrue(empty.isEmpty());
        assertEquals(List.of("!!!"), empty.invalidEntries());
        assertFalse(empty.check("connard").found());
        assertFalse(InsultFilter.empty().check(null).found());
    }
}
