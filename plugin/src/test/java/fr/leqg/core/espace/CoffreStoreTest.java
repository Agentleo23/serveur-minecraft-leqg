package fr.leqg.core.espace;

import fr.leqg.core.espace.CoffreCodec.EtatCoffre;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les coffres sur le disque, avec un faux disque qui tombe en panne à chaque étape. */
class CoffreStoreTest {

    private static final Path BASE = Path.of("/srv/plugins/LEQG/minijeux/coffres");
    private static final UUID ID = Coffres.JOUEUR;
    private static final String S = "20261129-103000-a1b2c3";

    private final FauxDisque disque = new FauxDisque();
    private final CoffreStore store = new CoffreStore(BASE, disque, () -> disque.horloge);

    private Path main() {
        return BASE.resolve(ID + ".json");
    }

    private Path copy() {
        return BASE.resolve("secours").resolve(ID + ".json");
    }

    private Path archive(String s) {
        return BASE.resolve("archives").resolve(ID.toString()).resolve(s + ".json");
    }

    private Path orphan(String s) {
        return BASE.resolve("orphelins").resolve(ID.toString()).resolve(s + ".json");
    }

    @Test
    void ecritureDurableAvecSecondeCopieEtRelecture() throws Exception {
        CoffreSurvie c = Coffres.complet();
        store.ecrire(c);
        assertTrue(disque.existe(main()));
        assertTrue(disque.existe(copy()));
        assertEquals(java.util.List.of("ecrire " + ID + ".json", "ecrire " + ID + ".json"), disque.operations);
        assertEquals(S, store.enAttente(ID).session());
        CoffreStore.Trouve t = assertInstanceOf(CoffreStore.Trouve.class, store.lireEnCours(ID));
        assertEquals(c, t.coffre());
        assertEquals(CoffreStore.Ou.EN_COURS, t.ou());
        // un second départ ne peut pas écraser un coffre en cours
        assertThrows(CoffreStore.EchecCoffre.class, () -> store.ecrire(Coffres.complet(ID, "autre")));
        assertEquals(c, ((CoffreStore.Trouve) store.lireEnCours(ID)).coffre());
    }

    @Test
    void panneALaPremiereEcriture() {
        disque.panneEcriture = p -> p.equals(main());
        assertThrows(CoffreStore.EchecCoffre.class, () -> store.ecrire(Coffres.complet()));
        assertTrue(disque.fichiers.isEmpty(), "rien d'écrit : le départ est annulé, rien n'a changé");
        assertNull(store.enAttente(ID));
        assertNotNull(store.derniereErreur());
    }

    @Test
    void panneALaSecondeCopie() {
        disque.panneEcriture = p -> p.equals(copy());
        assertThrows(CoffreStore.EchecCoffre.class, () -> store.ecrire(Coffres.complet()));
        assertFalse(disque.existe(main()), "la copie principale est rangée, pas laissée en cours");
        assertTrue(disque.existe(archive(S)), "… dans les archives (abandonné) : jamais supprimée");
        CoffreCodec.Ok a = (CoffreCodec.Ok) CoffreCodec.decode(disque.fichiers.get(archive(S)));
        assertEquals(EtatCoffre.ABANDONNE, a.entete().etat());
        assertNull(store.enAttente(ID));
    }

    @Test
    void relectureDifferenteAnnuleLeDepart() {
        disque.ecritureAbimee = p -> p.equals(copy());
        CoffreStore.EchecCoffre e = assertThrows(CoffreStore.EchecCoffre.class, () -> store.ecrire(Coffres.complet()));
        assertTrue(e.getMessage().contains("relecture"), e.getMessage());
        assertNull(store.enAttente(ID));
    }

    @Test
    void copiePrincipaleAbimeeOnPrendLaSecondeEtOnRepare() throws Exception {
        CoffreSurvie c = Coffres.complet();
        store.ecrire(c);
        disque.abimer(main());
        CoffreStore.Trouve t = assertInstanceOf(CoffreStore.Trouve.class, store.lireEnCours(ID));
        assertEquals(c, t.coffre());
        assertEquals(CoffreStore.Ou.SECOURS, t.ou());
        assertTrue(t.notes().getFirst().startsWith("copie principale abîmée"), t.notes().toString());
        // la principale est réécrite depuis la seconde, l'abîmée est gardée à part
        assertEquals(c, ((CoffreCodec.Ok) CoffreCodec.decode(disque.fichiers.get(main()))).coffre());
        assertTrue(disque.fichiers.keySet().stream().anyMatch(p -> p.toString().contains("/abimes/")));
        assertEquals(CoffreStore.Ou.EN_COURS, ((CoffreStore.Trouve) store.lireEnCours(ID)).ou());
        // au démarrage, la réparation est notée (pour la console et leqg diag coffres)
        disque.abimer(BASE.resolve(ID + ".json"));
        CoffreStore again = new CoffreStore(BASE, disque, () -> disque.horloge);
        again.charger();
        assertTrue(again.notesChargement().stream().anyMatch(n -> n.contains("seconde copie utilisée")),
                again.notesChargement().toString());
        assertTrue(again.notesChargement().stream().allMatch(n -> n.startsWith("Élodie_42 (" + ID + ")")));
    }

    @Test
    void copiePrincipaleAbsenteOnPrendLaSeconde() throws Exception {
        store.ecrire(Coffres.complet());
        disque.fichiers.remove(main());
        CoffreStore.Trouve t = assertInstanceOf(CoffreStore.Trouve.class, store.lireEnCours(ID));
        assertEquals(CoffreStore.Ou.SECOURS, t.ou());
        assertTrue(disque.existe(main()));
    }

    @Test
    void lesDeuxCopiesAbimeesQuarantaineFichiersGardes() throws Exception {
        store.ecrire(Coffres.complet());
        disque.abimer(main());
        disque.abimer(copy());
        CoffreStore.Illisible i = assertInstanceOf(CoffreStore.Illisible.class, store.lireEnCours(ID));
        assertTrue(i.detail().contains("seconde copie"), i.detail());
        assertTrue(disque.existe(main()) && disque.existe(copy()), "rien n'est supprimé");
        assertInstanceOf(CoffreStore.Illisible.class, store.chercher(ID, S));
        // au démarrage : signalé, pas dans les coffres en cours lisibles
        CoffreStore again = new CoffreStore(BASE, disque, () -> disque.horloge);
        again.charger();
        assertNull(again.enAttente(ID));
        assertTrue(again.illisibles().containsKey(ID));
    }

    @Test
    void unCoffreIllisibleSeMetDeCoteSansRienSupprimer() throws Exception {
        store.ecrire(Coffres.complet());
        assertFalse(store.mettreDeCoteIllisible(ID), "un coffre lisible n'est jamais mis de côté");
        disque.abimer(main());
        disque.abimer(copy());
        byte[] bad = disque.fichiers.get(main()).clone();
        assertTrue(store.mettreDeCoteIllisible(ID));
        assertFalse(disque.existe(main()) || disque.existe(copy()), "il ne bloque plus le joueur");
        assertEquals(2, disque.fichiers(BASE.resolve("abimes")).size(), "les deux copies sont gardées à part");
        assertTrue(disque.fichiers(BASE.resolve("abimes")).stream().anyMatch(f -> java.util.Arrays.equals(bad, disque.fichiers.get(f))));
        assertInstanceOf(CoffreStore.Absent.class, store.lireEnCours(ID));
    }

    @Test
    void rangementEtRecherche() throws Exception {
        CoffreSurvie c = Coffres.complet();
        store.ecrire(c);
        assertTrue(store.ranger(ID, S, EtatCoffre.RENDU));
        assertFalse(disque.existe(main()));
        assertFalse(disque.existe(copy()));
        assertTrue(disque.existe(archive(S)));
        assertNull(store.enAttente(ID));
        CoffreStore.Trouve t = assertInstanceOf(CoffreStore.Trouve.class, store.chercher(ID, S));
        assertEquals(CoffreStore.Ou.ARCHIVE, t.ou());
        assertEquals(c, t.coffre());
        assertEquals(EtatCoffre.RENDU, t.lu().entete().etat());
        // deux fois : rien de plus, toujours vrai
        assertTrue(store.ranger(ID, S, EtatCoffre.RENDU));
        assertInstanceOf(CoffreStore.Absent.class, store.chercher(ID, "inconnue"));
    }

    @Test
    void rangementInterrompuAvantLaSuppression() throws Exception {
        store.ecrire(Coffres.complet());
        disque.panneSuppression = p -> p.equals(main());
        assertThrows(java.io.IOException.class, () -> store.ranger(ID, S, EtatCoffre.RENDU));
        assertTrue(disque.existe(archive(S)), "l'archive est écrite");
        assertTrue(disque.existe(main()), "le coffre en cours reste (la décision le rangera de nouveau)");
        disque.panneSuppression = p -> false;
        assertTrue(store.ranger(ID, S, EtatCoffre.RENDU));
        assertFalse(disque.existe(main()));
    }

    @Test
    void orphelinsJamaisSupprimes() throws Exception {
        store.ecrire(Coffres.complet());
        assertTrue(store.ranger(ID, S, EtatCoffre.ORPHELIN));
        assertTrue(disque.existe(orphan(S)));
        assertEquals(java.util.List.of(ID), store.joueursAvecOrphelins());
        disque.horloge += 400L * 24 * 3600 * 1000;
        store.nettoyer(Set.of());
        assertTrue(disque.existe(orphan(S)), "un orphelin n'est jamais supprimé, même vieux");
        CoffreStore.Trouve t = assertInstanceOf(CoffreStore.Trouve.class, store.chercher(ID, S));
        assertEquals(CoffreStore.Ou.ORPHELIN, t.ou());
    }

    @Test
    void nettoyageDesArchives30JoursEtLes5Dernieres() throws Exception {
        for (int i = 0; i < 9; i++) {
            String s = "202611" + (10 + i) + "-100000-00000" + i;
            store.ecrire(Coffres.complet(ID, s));
            store.ranger(ID, s, EtatCoffre.RENDU);
        }
        assertEquals(9, disque.fichiers(BASE.resolve("archives").resolve(ID.toString())).size());
        assertEquals(0, store.nettoyer(Set.of()), "moins de 30 jours : tout est gardé");
        disque.horloge += 31L * 24 * 3600 * 1000;
        String kept = "20261111-100000-000001"; // une ancienne session encore désignée par un marqueur
        assertEquals(3, store.nettoyer(Set.of(kept)), "9 - 5 dernières - 1 désignée = 3 supprimées");
        assertTrue(disque.existe(archive(kept)));
        assertTrue(disque.existe(archive("20261118-100000-000008")), "la plus récente est gardée");
        assertFalse(disque.existe(archive("20261110-100000-000000")));
    }

    @Test
    void remettreEnCoursUneArchive() throws Exception {
        CoffreSurvie c = Coffres.complet();
        store.ecrire(c);
        store.ranger(ID, S, EtatCoffre.ORPHELIN);
        CoffreStore.Trouve t = (CoffreStore.Trouve) store.chercher(ID, S);
        store.remettreEnCours(t);
        assertEquals(S, store.enAttente(ID).session());
        assertTrue(disque.existe(orphan(S)), "l'orphelin d'origine est gardé");
    }

    @Test
    void chargementDesCoffresEnCours() throws Exception {
        store.ecrire(Coffres.complet());
        UUID other = UUID.fromString("00000000-0000-0000-0000-000000000042");
        store.ecrire(Coffres.minimal(other, "20261129-110000-ffffff"));
        disque.fichiers.put(BASE.resolve("pas-un-coffre.json"), "x".getBytes());
        disque.fichiers.put(BASE.resolve("journal.log"), "x".getBytes());
        CoffreStore again = new CoffreStore(BASE, disque, () -> disque.horloge);
        again.charger();
        assertEquals(Set.of(ID, other), again.enAttente().keySet());
        assertEquals("Élodie_42", again.enAttente(ID).nom());
        assertEquals("minecraft:overworld", again.enAttente(ID).lieu().monde());
    }

    @Test
    void santeDuDossier() {
        assertNull(store.probleme());
        disque.espace = 10L * 1024 * 1024;
        assertTrue(store.probleme().contains("moins de 50 Mo"), store.probleme());
        disque.espace = -1; // inconnu : on ne bloque pas
        assertNull(store.probleme());
        disque.inscriptible = false;
        assertTrue(store.probleme().contains("pas accessible en écriture"), store.probleme());
    }

    @Test
    void journalDate() {
        store.journal("DEPART Bob");
        assertEquals(1, disque.journal.size());
        assertTrue(disque.journal.getFirst().matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2} DEPART Bob"),
                disque.journal.getFirst());
    }
}
