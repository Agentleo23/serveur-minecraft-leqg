package fr.leqg.core.patchnotes;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les notes de mise à jour : lecture de patchnotes.yml, versions à annoncer sur Discord et à montrer aux joueurs,
 * mémoire sur le disque, et la règle « chaque version du plugin a son entrée » (lue dans pom.xml).
 */
class PatchNotesTest {

    @TempDir
    Path dossier;

    private static PatchNotes.Notes n(String v) {
        return new PatchNotes.Notes(v, "2026-12-01", "Titre " + v, List.of("nouveau " + v), List.of(), List.of());
    }

    /** Du plus récent au plus ancien, comme lire() le rend. */
    private static final List<PatchNotes.Notes> CAT = List.of(n("2.15.0"), n("2.14.0"), n("2.13.10"), n("2.13.3"),
            n("2.13.1"), n("2.13.0"));

    private static List<String> versions(List<PatchNotes.Notes> l) {
        return l.stream().map(PatchNotes.Notes::version).toList();
    }

    // ── le vrai fichier ─────────────────────────────────────────────

    private static String ressource() throws Exception {
        return Files.readString(Path.of("src/main/resources/patchnotes.yml"), StandardCharsets.UTF_8);
    }

    private static String versionDuPom() throws Exception {
        String pom = Files.readString(Path.of("pom.xml"), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("<artifactId>leqg</artifactId>\\s*<version>([^<]+)</version>").matcher(pom);
        assertTrue(m.find(), "version du plugin introuvable dans pom.xml");
        return m.group(1).strip();
    }

    @Test
    void laVersionDuPomADesNotes() throws Exception {
        List<String> problemes = new ArrayList<>();
        List<PatchNotes.Notes> cat = PatchNotes.lire(ressource(), problemes);
        assertEquals(List.of(), problemes);
        String v = versionDuPom();
        PatchNotes.Notes notes = PatchNotes.de(cat, v);
        assertNotNull(notes, "patchnotes.yml doit avoir une entrée pour la version " + v
                + " (chaque nouvelle version ajoute la sienne, en haut du fichier)");
        assertFalse(notes.vide(), "les notes de la " + v + " ne disent rien");
    }

    @Test
    void leFichierEstPropre() throws Exception {
        String yaml = ressource();
        List<String> problemes = new ArrayList<>();
        List<PatchNotes.Notes> cat = PatchNotes.lire(yaml, problemes);
        assertEquals(List.of(), problemes);
        assertFalse(cat.isEmpty());
        // la plus récente en haut du fichier : l'ordre du fichier est déjà le bon
        Matcher m = Pattern.compile("(?m)^\\s*-\\s*version:\\s*\"([^\"]+)\"").matcher(yaml);
        List<String> ordreFichier = new ArrayList<>();
        while (m.find()) {
            ordreFichier.add(m.group(1));
        }
        assertEquals(versions(cat), ordreFichier, "les versions doivent être écrites de la plus récente à la plus ancienne");
        assertEquals(ordreFichier.size(), Set.copyOf(ordreFichier).size(), "une version en double");
        for (PatchNotes.Notes n : cat) {
            assertTrue(n.version().matches("\\d+\\.\\d+\\.\\d+"), "version « " + n.version() + " »");
            assertTrue(n.date().matches("\\d{4}-\\d{2}-\\d{2}"), "date de la " + n.version() + " : « " + n.date() + " »");
            assertFalse(n.titre().isBlank());
            assertTrue(n.titre().length() <= 60, "titre de la " + n.version() + " trop long (60 caractères au plus)");
            assertFalse(n.vide(), "la " + n.version() + " ne dit rien");
            for (List<String> l : List.of(n.nouveautes(), n.corrections(), n.autres())) {
                // contrat avec le bot (DISCORD.md « Patch notes ») : au plus 20 lignes par section, 300 caractères
                assertTrue(l.size() <= 20, "la " + n.version() + " : 20 lignes au plus par section");
                for (String ligne : l) {
                    assertFalse(ligne.isBlank());
                    assertTrue(ligne.length() <= 300, "ligne trop longue : " + ligne);
                    assertFalse(ligne.contains("(s)"), "pas de « (s) » : " + ligne);
                    assertFalse(ligne.contains("@everyone") || ligne.contains("@here"), "pas de mention : " + ligne);
                }
            }
        }
    }

    // ── lecture ─────────────────────────────────────────────────────

    @Test
    void lectureToleranteEtTriee() {
        String yaml = """
                versions:
                  - version: "2.13.1"
                    date: 2026-12-06
                    titre: "Un"
                    corrections: ["a", "", "b"]
                  - version: "2.13.10"
                    date: "2026-12-20"
                    titre: "Dix"
                    nouveautes: "une seule ligne"
                  - titre: "sans version"
                  - version: "2.13.2"
                    titre: "Deux"
                """;
        List<String> problemes = new ArrayList<>();
        List<PatchNotes.Notes> cat = PatchNotes.lire(yaml, problemes);
        assertEquals(List.of("2.13.10", "2.13.2", "2.13.1"), versions(cat));
        assertEquals(1, problemes.size());
        PatchNotes.Notes un = PatchNotes.de(cat, "2.13.1");
        assertEquals("2026-12-06", un.date(), "date sans guillemets remise en texte");
        assertEquals(List.of("a", "b"), un.corrections());
        assertEquals(List.of(), un.autres());
        assertEquals(List.of("une seule ligne"), PatchNotes.de(cat, "2.13.10").nouveautes());
        assertTrue(PatchNotes.de(cat, "2.13.2").vide());
        assertEquals(List.of(), PatchNotes.lire("versions: [ : :", problemes));
        // deux entrées pour la même version : une seule compte (jamais deux annonces de la même version)
        List<String> p2 = new ArrayList<>();
        List<PatchNotes.Notes> doubles = PatchNotes.lire("""
                versions:
                  - version: "2.13.3"
                    titre: "Première"
                    nouveautes: ["a"]
                  - version: "2.13.3"
                    titre: "Copie"
                    nouveautes: ["b"]
                """, p2);
        assertEquals(List.of("2.13.3"), versions(doubles));
        assertEquals("Première", doubles.getFirst().titre());
        assertEquals(1, p2.size());
        assertEquals(List.of("2.13.3"), versions(PatchNotes.aAnnoncer(doubles, "2.13.3", Set.of())));
        assertEquals("07/12/2026", PatchNotes.dateFr("2026-12-07"));
    }

    // ── Discord ─────────────────────────────────────────────────────

    @Test
    void premierDemarrageNAnnonceQueLaVersionEnPlace() {
        List<String> deja = PatchNotes.dejaAnnonceesAuDepart(CAT, "2.13.3");
        assertEquals(List.of("2.13.1", "2.13.0"), deja);
        assertEquals(List.of("2.13.3"), versions(PatchNotes.aAnnoncer(CAT, "2.13.3", Set.copyOf(deja))));
    }

    @Test
    void versionsManqueesDansLOrdreEtAuPlusTrois() {
        Set<String> annoncees = Set.of("2.13.0");
        assertEquals(List.of("2.13.3", "2.13.10", "2.14.0"), versions(PatchNotes.aAnnoncer(CAT, "2.14.0", annoncees)),
                "de la plus ancienne à la plus récente, pas la 2.15.0 (pas encore en place), pas plus de 3");
        assertEquals(List.of("2.13.1", "2.13.3"), versions(PatchNotes.aAnnoncer(CAT, "2.13.3", annoncees)));
        assertEquals(List.of(), PatchNotes.aAnnoncer(CAT, "2.13.3", Set.of("2.13.0", "2.13.1", "2.13.3")));
        assertEquals(List.of(), PatchNotes.aAnnoncer(CAT, "2.12.0", Set.of()), "version plus vieille que le catalogue");
    }

    // ── joueurs ─────────────────────────────────────────────────────

    @Test
    void notesPourUnJoueur() {
        assertEquals(List.of("2.13.3"), versions(PatchNotes.pourJoueur(CAT, "2.13.3", null)),
                "ancien joueur dont on ne sait rien : la version en place seulement");
        assertEquals(List.of(), PatchNotes.pourJoueur(CAT, "2.13.3", "2.13.3"), "déjà vue");
        assertEquals(List.of(), PatchNotes.pourJoueur(CAT, "2.13.3", "2.14.0"), "vue plus récente (retour en arrière)");
        assertEquals(List.of("2.13.3"), versions(PatchNotes.pourJoueur(CAT, "2.13.3", "2.13.1")));
        assertEquals(List.of("2.15.0", "2.14.0", "2.13.10"), versions(PatchNotes.pourJoueur(CAT, "2.15.0", "2.13.0")),
                "la plus récente d'abord, 3 au plus");
        assertEquals(List.of(), PatchNotes.pourJoueur(CAT, "2.13.2", null), "version sans notes");
        assertEquals(List.of("2.14.0"), versions(PatchNotes.dernieres(CAT, "2.14.0", 1)));
        assertEquals(List.of("2.14.0", "2.13.10", "2.13.3"), versions(PatchNotes.dernieres(CAT, "2.14.0", 3)));
    }

    // ── mémoire ─────────────────────────────────────────────────────

    @Test
    void memoireSurLeDisque() throws Exception {
        List<String> avert = new ArrayList<>();
        MemoirePatchNotes m = new MemoirePatchNotes(dossier, avert::add);
        m.charger();
        assertTrue(m.premiereFois());
        assertTrue(m.noterAnnoncees(List.of("2.13.1")));
        UUID a = UUID.randomUUID();
        assertNull(m.dernierVu(a));
        assertTrue(m.noterVu(a, "2.13.3"));
        m.noterVu(a, "2.13.1"); // jamais en arrière

        MemoirePatchNotes relue = new MemoirePatchNotes(dossier, avert::add);
        relue.charger();
        assertFalse(relue.premiereFois());
        assertEquals(Set.of("2.13.1"), relue.annoncees());
        assertEquals("2.13.3", relue.dernierVu(a));
        relue.noterAnnoncees(List.of("2.13.3"));
        relue.charger();
        assertEquals(Set.of("2.13.1", "2.13.3"), relue.annoncees());
        assertEquals(List.of(), avert);
    }

    @Test
    void fichierAbimeMisDeCote() throws Exception {
        Files.writeString(dossier.resolve(MemoirePatchNotes.ANNONCES), "annoncees: [ : : ");
        Files.writeString(dossier.resolve(MemoirePatchNotes.VUS), "joueurs:\n  pas-un-uuid: \"2.13.3\"\n");
        List<String> avert = new ArrayList<>();
        MemoirePatchNotes m = new MemoirePatchNotes(dossier, avert::add);
        m.charger();
        assertTrue(m.premiereFois(), "annonces.yml abîmé : comme la première fois (seule la version en place)");
        assertEquals(1, avert.size());
        assertTrue(Files.exists(dossier.resolve(MemoirePatchNotes.ANNONCES + ".illisible")));
    }
}
