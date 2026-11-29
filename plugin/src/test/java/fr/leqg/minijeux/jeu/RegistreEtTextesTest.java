package fr.leqg.minijeux.jeu;

import fr.leqg.minijeux.jeux.essai.JeuEssai;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le registre des jeux, les participants et les petits textes du cadre. */
class RegistreEtTextesTest {

    @Test
    void registre() {
        RegistreJeux r = new RegistreJeux();
        r.enregistrer(new JeuEssai(false, 120));
        assertEquals(1, r.tous().size());
        assertTrue(r.visibles().isEmpty(), "le jeu d'essai est caché par défaut");
        assertEquals("essai", r.get("ESSAI").id());
        assertNull(r.get("inconnu"));
        assertThrows(IllegalArgumentException.class, () -> r.enregistrer(new JeuEssai(true, 60)), "en double");
        RegistreJeux v = new RegistreJeux();
        v.enregistrer(new JeuEssai(true, 60));
        assertEquals(1, v.visibles().size());
    }

    @Test
    void identifiantsDeJeux() {
        assertTrue(RegistreJeux.ID.matcher("spleef").matches());
        assertTrue(RegistreJeux.ID.matcher("tnt_run").matches());
        assertFalse(RegistreJeux.ID.matcher("TNT").matches());
        assertFalse(RegistreJeux.ID.matcher("a").matches());
        assertFalse(RegistreJeux.ID.matcher("bed wars").matches());
        assertFalse(RegistreJeux.ID.matcher("../x").matches());
    }

    @Test
    void participant() {
        Participant p = new Participant(UUID.randomUUID(), "Alice", 3);
        assertTrue(p.enVie());
        p.ajouterScore(2);
        p.ajouterElimination();
        p.eliminer(1);
        assertEquals(Participant.Statut.ELIMINE, p.statut());
        assertEquals(1, p.rangElimination());
        p.eliminer(5);
        assertEquals(1, p.rangElimination(), "une seule élimination");
        p.partir(6);
        assertEquals(Participant.Statut.PARTI, p.statut());
        assertEquals(1, p.rangElimination(), "parti après son élimination : son rang ne change pas");
        assertEquals(2, p.score());
        assertEquals(1, p.eliminations());
    }

    @Test
    void minutes() {
        assertEquals("0:00", Partie.minutes(0));
        assertEquals("1:05", Partie.minutes(65));
        assertEquals("12:00", Partie.minutes(720));
        assertEquals("0:00", Partie.minutes(-3));
    }

    @Test
    void planDuJeuDEssai() {
        JeuEssai j = new JeuEssai(false, 120);
        PlanArene plan = j.plan(42, 5);
        assertEquals(5, plan.apparitions().size());
        assertEquals(plan.apparition(0), plan.apparition(5), "les points se réutilisent en boucle");
        for (PlanArene.Point pt : plan.apparitions()) {
            // chaque point d'apparition est au-dessus de la plateforme
            int x = (int) Math.floor(pt.x());
            int z = (int) Math.floor(pt.z());
            assertTrue(x * x + z * z <= 7 * 7, pt.toString());
            assertEquals(65, pt.y());
        }
        assertTrue(plan.yElimination() < 64);
        assertEquals(Material.WHITE_WOOL, j.icone());
        assertTrue(j.regles().pvp());
        assertFalse(j.regles().casser());
        assertEquals(120, j.regles().dureeMaxSec());
    }

    @Test
    void lesEntreesDuTableauSontUniques() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 15; i++) {
            assertTrue(seen.add(Tableau.entry(i)));
            assertTrue(Tableau.entry(i).length() <= 16);
        }
    }
}
