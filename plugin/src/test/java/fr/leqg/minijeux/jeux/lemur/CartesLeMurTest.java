package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les cartes du Mur : de vrais blocs, un plateau plein et libre au-dessus, des couloirs où passent les murs
 * entièrement vides (jamais de mur invisible ni de bloc où l'on se cogne), rien autour du plateau où se rattraper,
 * des départs sur le plateau, un point des spectateurs dans le vide, et le même dessin pour la même graine.
 */
class CartesLeMurTest {

    private static final int[] JOUEURS = {1, 4, 8, 12, 15};
    private static final List<Arene> TOUTES = new ArrayList<>();

    static {
        for (CarteLeMur c : CarteLeMur.values()) {
            for (int j : JOUEURS) {
                TOUTES.add(c.dessiner(j, 7L * j + c.ordinal()));
            }
        }
    }

    private static String quoi(Arene a) {
        return a.carte().nom() + " (demi-côté " + a.h() + ")";
    }

    /** Vide, ou un bloc de lumière (invisible, on le traverse). */
    private static boolean libre(Maquette m, int x, int y, int z) {
        return m.vide(x, y, z) || "minecraft:light".equals(m.id(x, y, z));
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (Arene a : TOUTES) {
            for (String etat : a.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, quoi(a) + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("[") && (m.data == org.bukkit.block.data.BlockData.class
                                || !org.bukkit.block.data.BlockData.class.isAssignableFrom(m.data)),
                        quoi(a) + " : propriétés sur un bloc qui n'en a pas : " + etat);
                String id = Maquette.id(etat);
                assertFalse(id.equals("minecraft:barrier") || id.equals("minecraft:fire") || id.equals("minecraft:tnt")
                        || id.equals("minecraft:lava") || id.equals("minecraft:powder_snow")
                        || id.equals("minecraft:structure_void"), quoi(a) + " : " + etat);
            }
        }
    }

    @Test
    void lePlateauEstPleinEtLibreAuDessus() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            int h = a.h();
            for (int x = -h; x <= h; x++) {
                for (int z = -h; z <= h; z++) {
                    assertFalse(m.vide(x, Plateau.SOL, z), quoi(a) + " : trou dans le plateau en " + x + "," + z);
                    for (int y = Plateau.SOL + 1; y <= Plateau.SOL + Plateau.DEGAGE_HAUT; y++) {
                        assertTrue(m.vide(x, y, z), quoi(a) + " : bloc sur le plateau en " + x + "," + y + "," + z
                                + " : " + m.etat(x, y, z));
                    }
                }
            }
        }
    }

    @Test
    void lesCouloirsDesMursSontVides() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            int h = a.h();
            int p = Plateau.porte(h);
            for (int x = -p; x <= p; x++) {
                for (int z = -p; z <= p; z++) {
                    for (int y = Plateau.SOL + 1; y <= Plateau.SOL + Forme.RANGS; y++) {
                        if (Plateau.couloir(h, x, y, z)) {
                            assertTrue(m.vide(x, y, z), quoi(a) + " : bloc dans le couloir en " + x + "," + y + ","
                                    + z + " : " + m.etat(x, y, z));
                        }
                    }
                }
            }
        }
    }

    @Test
    void rienAutourDuPlateauOuSeRattraper() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            int h = a.h();
            for (int x = -h - Plateau.DEGAGE; x <= h + Plateau.DEGAGE; x++) {
                for (int z = -h - Plateau.DEGAGE; z <= h + Plateau.DEGAGE; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) <= h) {
                        continue;
                    }
                    // tout le long de la chute, jusqu'à la hauteur où le joueur est éliminé
                    for (int y = (int) Math.floor(a.yChute()) - 1; y <= Plateau.SOL + Plateau.DEGAGE_HAUT; y++) {
                        assertTrue(m.vide(x, y, z), quoi(a) + " : bloc au bord du plateau en " + x + "," + y + ","
                                + z + " : " + m.etat(x, y, z));
                    }
                }
            }
        }
    }

    @Test
    void lesMursPartentEtArriventDansLeursCouloirs() {
        for (Arene a : TOUTES) {
            int h = a.h();
            for (Sens s : Sens.values()) {
                double depart = s.depart(h, Plateau.APPROCHE);
                double arrivee = s.arrivee(h, Plateau.APRES);
                // le mur occupe une épaisseur d'un bloc à partir de sa position
                assertTrue(Math.abs(depart) <= Plateau.porte(h) + 0.5, quoi(a) + " " + s + " départ " + depart);
                assertTrue(Math.abs(arrivee) <= Plateau.porte(h) + 0.5, quoi(a) + " " + s + " arrivée " + arrivee);
                assertTrue(Math.abs(depart) > h + 1 && Math.abs(arrivee) > h + 1, quoi(a) + " " + s);
            }
            assertEquals(2 * h + 3, a.largeurMur());
        }
    }

    @Test
    void lesDepartsSontSurLePlateauEtTousDifferents() {
        for (Arene a : TOUTES) {
            assertTrue(a.apparitions().size() >= ReglagesLeMur.JOUEURS_MAX - 1 || a.apparitions().size()
                    >= (2 * a.h() - 1) * (2 * a.h() - 1) / 4, quoi(a));
            Set<String> vus = new HashSet<>();
            for (PlanArene.Point pt : a.apparitions()) {
                int x = (int) Math.floor(pt.x());
                int z = (int) Math.floor(pt.z());
                assertTrue(Math.abs(x) <= a.h() - 1 && Math.abs(z) <= a.h() - 1, quoi(a) + " : départ hors du plateau");
                assertEquals(a.dessus(), pt.y(), 1e-9, quoi(a));
                assertTrue(vus.add(x + "," + z), quoi(a) + " : deux départs au même endroit");
            }
        }
        // quinze joueurs ont chacun leur place
        for (CarteLeMur c : CarteLeMur.values()) {
            assertTrue(c.dessiner(15, 3).apparitions().size() >= 15, c.nom());
        }
    }

    @Test
    void lesSpectateursSontDansLeVideEtVoientLePlateau() {
        for (Arene a : TOUTES) {
            PlanArene.Point s = a.spectateurs();
            Maquette m = a.maquette();
            int x = (int) Math.floor(s.x());
            int y = (int) Math.floor(s.y());
            int z = (int) Math.floor(s.z());
            assertTrue(libre(m, x, y, z) && libre(m, x, y + 1, z), quoi(a) + " : spectateurs dans un bloc : " + m.etat(x, y, z)
                    + " / " + m.etat(x, y + 1, z));
            assertTrue(s.y() > Plateau.SOL + 3, quoi(a));
            assertFalse(a.horsLimite(s.x(), s.y(), s.z()), quoi(a) + " : spectateurs hors limite");
            assertTrue(s.pitch() > 0, quoi(a) + " : les spectateurs regardent vers le bas");
        }
    }

    @Test
    void toutLeDecorEstDansLaCarte() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            int borne = (int) (a.bordure() / 2);
            assertTrue(m.minX() >= -borne && m.maxX() <= borne && m.minZ() >= -borne && m.maxZ() <= borne,
                    quoi(a) + " : décor hors de la bordure");
            assertTrue((Math.max(Math.max(-m.minX(), m.maxX()), Math.max(-m.minZ(), m.maxZ())) >> 4)
                    < a.rayonChunks() + 1, quoi(a) + " : décor hors des chunks préparés");
            assertTrue(m.blocs() > 3000, quoi(a) + " : carte presque vide (" + m.blocs() + " blocs)");
        }
    }

    @Test
    void lesFigurantsNeSontPasDansUnBloc() {
        for (Arene a : TOUTES) {
            Maquette m = a.maquette();
            for (Arene.Figurant f : a.figurants()) {
                int x = (int) Math.floor(f.x());
                int z = (int) Math.floor(f.z());
                int pieds = (int) Math.floor(f.y());
                String ici = quoi(a) + " : figurant « " + f.role() + " » en " + x + "," + pieds + "," + z;
                // assis sur une marche ou une dalle (pieds à mi-hauteur), ou debout sur un bloc plein
                if (f.y() - pieds >= 0.5) {
                    String sous = m.id(x, pieds, z);
                    assertTrue(sous != null && (sous.endsWith("_stairs") || sous.endsWith("_slab")), ici + " : " + sous);
                } else {
                    assertTrue(libre(m, x, pieds, z), ici + " : dans " + m.etat(x, pieds, z));
                    assertFalse(libre(m, x, pieds - 1, z), ici + " : dans le vide");
                }
                for (int y = pieds + 1; y <= (int) Math.floor(f.y() + 1.8); y++) {
                    assertTrue(libre(m, x, y, z), ici + " : tête dans " + m.etat(x, y, z));
                }
                assertTrue(Math.max(Math.abs(x), Math.abs(z)) > a.h() + Plateau.DEGAGE, ici);
            }
        }
    }

    @Test
    void leDessinNeChangePasAvecLaMemeGraine() {
        for (CarteLeMur c : CarteLeMur.values()) {
            Maquette m1 = c.dessiner(6, 42).maquette();
            Maquette m2 = c.dessiner(6, 42).maquette();
            assertEquals(m1.blocs(), m2.blocs(), c.nom());
            AtomicReference<String> diff = new AtomicReference<>();
            m1.pourChaque((x, y, z, e) -> {
                if (diff.get() == null && !e.equals(m2.etat(x, y, z))) {
                    diff.set(x + "," + y + "," + z);
                }
            });
            assertNull(diff.get(), c.nom());
        }
    }

    @Test
    void troisCartesBienDifferentes() {
        assertEquals(3, CarteLeMur.values().length);
        Set<String> chutes = new HashSet<>();
        for (CarteLeMur c : CarteLeMur.values()) {
            chutes.add(c.chute());
            Set<String> portes = new HashSet<>();
            for (Sens s : Sens.values()) {
                portes.add(c.porte(s));
            }
            assertEquals(4, portes.size(), c.nom() + " : quatre portes reconnaissables");
        }
        assertEquals(3, chutes.size());
    }
}
