package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les cartes du Parkour et du Dropper : chaque saut faisable au clavier (calculé), pas trop dur au début, rien au-dessus
 * des sauts, aucun raccourci, aucun mur invisible ; chaque puits faisable, les puits durs à diriger.
 */
class CartesParkourTest {

    static final List<CarteParkour> PARCOURS = CarteParkour.du(Mode.PARKOUR);
    static final List<CarteParkour> PUITS = CarteParkour.du(Mode.DROPPER);

    /** Ce qu'on traverse (ni tête qui cogne, ni appui). */
    static boolean passable(Maquette m, int x, int y, int z) {
        String id = m.id(x, y, z);
        if (id == null || id.equals("minecraft:air")) {
            return true;
        }
        return id.endsWith("_pressure_plate") || id.endsWith("banner") || id.endsWith("_carpet")
                || id.equals("minecraft:light") || id.equals("minecraft:vine") || id.endsWith("_button")
                || id.equals("minecraft:short_grass") || id.endsWith("_sign") || id.endsWith("candle");
    }

    /** L'élan qu'on prend sur un appui pour aller vers l'autre (lancé : 3 blocs au moins). */
    static Physique.Elan elan(Plateforme a, Plateforme b) {
        return a.elan(b) >= 3 ? Physique.Elan.LANCE : Physique.Elan.ARRETE;
    }

    /** La difficulté d'un saut : l'écart à franchir sur la portée (1 : à la limite). */
    static double difficulte(Plateforme a, Plateforme b) {
        return difficulte(a, b, Double.POSITIVE_INFINITY);
    }

    /** La même chose sous un plafond (y du dessous du plafond, l'infini s'il n'y en a pas). */
    static double difficulte(Plateforme a, Plateforme b, double plafond) {
        double dy = b.dessus() - a.dessus();
        double portee = Physique.portee(dy, elan(a, b), plafond - a.dessus());
        return portee <= 0 ? 99 : a.ecart(b) / portee;
    }

    static double difficulte(Parcours pc, int[] s) {
        return difficulte(pc.appuis().get(s[0]), pc.appuis().get(s[1]), pc.plafond(s[1]));
    }

    static String quoi(Carte c) {
        return c.carte().nom();
    }

    static Parcours parcours(CarteParkour c) {
        return (Parcours) c.dessiner(42);
    }

    @Test
    void chaqueEtatEstUnVraiBlocEtAucunMurInvisible() {
        for (CarteParkour c : CarteParkour.values()) {
            Carte carte = c.dessiner(7);
            for (String etat : carte.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                Material mat = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(mat, quoi(carte) + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("[") && (mat.data == org.bukkit.block.data.BlockData.class
                                || !org.bukkit.block.data.BlockData.class.isAssignableFrom(mat.data)),
                        quoi(carte) + " : propriétés sur un bloc qui n'en a pas : " + etat);
                String id = Maquette.id(etat);
                assertFalse(id.equals("minecraft:barrier") || id.equals("minecraft:fire") || id.equals("minecraft:tnt")
                        || id.equals("minecraft:magma_block") || id.equals("minecraft:powder_snow")
                        || id.equals("minecraft:cactus") || id.equals("minecraft:sweet_berry_bush")
                        || id.equals("minecraft:structure_void"), quoi(carte) + " : " + etat);
            }
        }
    }

    @Test
    void chaqueSautEstFaisableEtLeDebutFacile() {
        for (CarteParkour c : PARCOURS) {
            Parcours pc = parcours(c);
            assertTrue(pc.etapes() >= 6 && pc.etapes() <= 8, quoi(pc) + " : " + pc.etapes() + " sections");
            assertTrue(pc.appuis().size() >= 60 && pc.appuis().size() <= 80, quoi(pc) + " : " + pc.appuis().size()
                    + " appuis");
            for (int[] s : pc.sauts()) {
                Plateforme a = pc.appuis().get(s[0]);
                Plateforme b = pc.appuis().get(s[1]);
                double dy = b.dessus() - a.dessus();
                int section = Math.min(a.section(), b.section());
                double d = difficulte(pc, s);
                String q = quoi(pc) + " saut " + s[0] + "→" + s[1] + " (section " + (section + 1) + ", écart "
                        + String.format("%.2f", a.ecart(b)) + ", dy " + dy + ", " + elan(a, b) + ") : " + d;
                assertTrue(dy <= 1.0 + 1e-9, q + " : trop haut");
                assertTrue(d <= (section == 0 ? 0.6 : 0.85), q);
            }
        }
    }

    @Test
    void lesSectionsSontDeDifficulteCroissante() {
        for (CarteParkour c : PARCOURS) {
            Parcours pc = parcours(c);
            double[] max = new double[pc.etapes()];
            for (int[] s : pc.sauts()) {
                Plateforme a = pc.appuis().get(s[0]);
                Plateforme b = pc.appuis().get(s[1]);
                int section = Math.min(a.section(), b.section());
                max[section] = Math.max(max[section], difficulte(pc, s));
            }
            assertTrue(max[0] < max[max.length - 1], quoi(pc) + " : la fin doit être plus dure que le début");
        }
    }

    @Test
    void rienAuDessusDesSauts() {
        for (CarteParkour c : PARCOURS) {
            rienAuDessusDesSauts(parcours(c));
        }
    }

    /** Rien au-dessus des sauts de ce parcours (aussi appelé pour d'autres graines : le décor en dépend). */
    static void rienAuDessusDesSauts(Parcours pc) {
        {
            Maquette m = pc.maquette();
            List<Plateforme> ap = pc.appuis();
            for (int i = 0; i + 1 < ap.size(); i++) {
                Plateforme a = ap.get(i);
                Plateforme b = ap.get(i + 1);
                if (b.echelle()) {
                    continue;
                }
                // le pilier de l'échelle qui suit (on se pose devant lui, on y grimpe)
                Plateforme e = i + 2 < ap.size() && ap.get(i + 2).echelle() ? ap.get(i + 2) : null;
                int x1 = (int) Math.floor(Math.min(a.minX(), b.minX()) - 0.3);
                int x2 = (int) Math.floor(Math.max(a.maxX(), b.maxX()) + 0.3 - 1e-6);
                int z1 = (int) Math.floor(Math.min(a.minZ(), b.minZ()) - 0.3);
                int z2 = (int) Math.floor(Math.max(a.maxZ(), b.maxZ()) + 0.3 - 1e-6);
                int y1 = (int) Math.floor(Math.min(a.dessus(), b.dessus()) + 1e-6);
                int y2 = (int) Math.floor(Math.max(a.dessus(), b.dessus()) + 1.25 + 1.8);
                // sous un plafond déclaré (calculé avec lui), le plafond et ce qui est au-dessus ne gênent pas
                y2 = Math.min(y2, (int) Math.floor(pc.plafond(i + 1)) - 1);
                for (int x = x1; x <= x2; x++) {
                    for (int z = z1; z <= z2; z++) {
                        for (int y = y1; y <= y2; y++) {
                            if (passable(m, x, y, z) || sous(a, x, y, z) || sous(b, x, y, z)
                                    || (e != null && sous(e, x, y, z)) || echelle(m, x, y, z)
                                    || plafond(pc, x, y, z) || podium(ap, i + 1, a, x, y, z)) {
                                continue;
                            }
                            throw new AssertionError(quoi(pc) + " : bloc " + m.etat(x, y, z) + " en " + x + " " + y
                                    + " " + z + " sur le saut " + i + "→" + (i + 1));
                        }
                    }
                }
            }
        }
    }

    /** Le podium de l'arrivée : au fond de l'appui d'arrivée, loin du bord où l'on se pose. */
    static boolean podium(List<Plateforme> ap, int j, Plateforme a, int x, int y, int z) {
        Plateforme b = ap.get(j);
        return j == ap.size() - 1 && x >= b.x1() && x <= b.x2() && z >= b.z1() && z <= b.z2()
                && y <= b.dessus() + 3 && a.distance(x + 0.5, z + 0.5) >= 4;
    }

    /** Le bloc fait partie de l'appui ou de ce qui le porte (sous son dessus). */
    static boolean sous(Plateforme p, int x, int y, int z) {
        return x >= p.x1() && x <= p.x2() && z >= p.z1() && z <= p.z2() && y + 1e-6 < p.dessus();
    }

    @Test
    void aucunRaccourci() {
        for (CarteParkour c : PARCOURS) {
            Parcours pc = parcours(c);
            List<Plateforme> ap = pc.appuis();
            for (int i = 0; i < ap.size(); i++) {
                for (int j = i + 3; j < ap.size(); j++) {
                    Plateforme a = ap.get(i);
                    Plateforme b = ap.get(j);
                    double dy = b.dessus() - a.dessus();
                    if (dy > 1.3) {
                        continue;
                    }
                    double portee = Physique.portee(dy, Physique.Elan.LANCE);
                    assertTrue(a.ecart(b) > portee + 0.5, quoi(pc) + " : raccourci de " + i + " à " + j
                            + " (écart " + a.ecart(b) + ")");
                }
            }
        }
    }

    @Test
    void leDecorNeSertPasDAppui() {
        for (CarteParkour c : PARCOURS) {
            leDecorNeSertPasDAppui(parcours(c));
        }
    }

    /** Le décor de ce parcours ne sert pas d'appui (aussi appelé pour d'autres graines : le décor en dépend). */
    static void leDecorNeSertPasDAppui(Parcours pc) {
        {
            Maquette m = pc.maquette();
            List<String> fautes = new ArrayList<>();
            for (int k = 0; k < pc.etapes(); k++) {
                double seuil = pc.seuil(k);
                for (Plateforme p : pc.section(k)) {
                    for (int x = p.x1() - 5; x <= p.x2() + 5; x++) {
                        for (int z = p.z1() - 5; z <= p.z2() + 5; z++) {
                            if (p.distance(x + 0.5, z + 0.5) >= 4.5) {
                                continue;
                            }
                            for (int y = (int) Math.ceil(seuil); y <= p.dessus() + 2; y++) {
                                if (passable(m, x, y, z) || !passable(m, x, y + 1, z) || !passable(m, x, y + 2, z)) {
                                    continue;
                                }
                                // un dessus où tenir debout : seulement les appuis (et les arches du départ et de
                                // l'arrivée, hors d'atteinte)
                                if (!dessusDUnAppui(pc, x, y, z) && !echelle(m, x, y, z) && !plafond(pc, x, y, z)) {
                                    fautes.add(m.etat(x, y, z) + " en " + x + " " + y + " " + z);
                                }
                            }
                        }
                    }
                }
            }
            assertTrue(fautes.isEmpty(), quoi(pc) + " : décor où tenir debout près du parcours : "
                    + fautes.subList(0, Math.min(8, fautes.size())));
        }
    }

    static boolean echelle(Maquette m, int x, int y, int z) {
        String id = m.id(x, y, z);
        return "minecraft:ladder".equals(id);
    }

    /** Un bloc d'un plafond déclaré (hors d'atteinte : 2,5 blocs au-dessus des pieds, on ne peut pas y monter). */
    static boolean plafond(Parcours pc, int x, int y, int z) {
        for (var e : pc.plafonds().entrySet()) {
            Plateforme b = pc.appuis().get(e.getKey());
            Plateforme a = pc.appuis().get(e.getKey() - 1);
            int yp = (int) Math.floor(e.getValue());
            if (y == yp && x >= Math.min(a.x1(), b.x1()) && x <= Math.max(a.x2(), b.x2())
                    && z >= Math.min(a.z1(), b.z1()) && z <= Math.max(a.z2(), b.z2())) {
                return true;
            }
        }
        return false;
    }

    static boolean dessusDUnAppui(Parcours pc, int x, int y, int z) {
        for (Plateforme p : pc.appuis()) {
            if (x >= p.x1() && x <= p.x2() && z >= p.z1() && z <= p.z2() && y <= p.y()) {
                return true;
            }
        }
        // les poteaux et linteaux des arches : 5 blocs au-dessus de l'appui du départ ou de l'arrivée
        int e = Atelier.ECART_ARCHE;
        for (Plateforme p : List.of(pc.depart(), pc.arrivee())) {
            if (x >= p.x1() - e && x <= p.x2() + e && z >= p.z1() - e && z <= p.z2() + e && y >= p.y() + 4) {
                return true;
            }
        }
        // le podium de l'arrivée (on y monte : c'est la fin)
        Plateforme a = pc.arrivee();
        if (x >= a.x1() && x <= a.x2() && z >= a.z1() && z <= a.z2() && y <= a.y() + 2) {
            return true;
        }
        return false;
    }

    @Test
    void lesPointsSontLargesEtLesRetoursDessus() {
        for (CarteParkour c : PARCOURS) {
            Parcours pc = parcours(c);
            assertEquals(pc.points().size(), pc.retours().size());
            for (int k = 0; k <= pc.etapes(); k++) {
                Plateforme p = pc.point(k);
                assertTrue(p.largeur() >= 3 && p.profondeur() >= 3, quoi(pc) + " point " + k);
                var r = pc.retours().get(k);
                assertEquals(k, pc.pointSous(r.x(), r.y(), r.z()), quoi(pc) + " retour " + k);
                assertFalse(pc.perdu(Math.min(k, pc.etapes() - 1), r.x(), r.y(), r.z()), quoi(pc) + " retour " + k);
            }
            for (var a : pc.apparitions()) {
                assertEquals(0, pc.pointSous(a.x(), a.y(), a.z()));
            }
            assertTrue(pc.apparitions().size() >= 15);
        }
    }

    @Test
    void chaqueAppuiEstDansLeParcoursEtPasPerdu() {
        for (CarteParkour c : PARCOURS) {
            Parcours pc = parcours(c);
            for (int k = 0; k < pc.etapes(); k++) {
                for (Plateforme p : pc.section(k)) {
                    assertFalse(pc.perdu(k, p.milieuX(), p.dessus(), p.milieuZ()), quoi(pc) + " section " + k);
                    assertTrue(p.dessus() > pc.yElimination() + 20);
                }
            }
        }
    }

    @Test
    void leDessinNeChangePasLeTrace() {
        for (CarteParkour c : PARCOURS) {
            assertEquals(((Parcours) c.dessiner(1)).appuis(), ((Parcours) c.dessiner(99)).appuis(), c.nom());
        }
    }

    @Test
    void chaquePuitsEstFaisableEtLesDerniersDemandentDeViser() {
        for (CarteParkour c : PUITS) {
            Chute ch = (Chute) c.dessiner(42);
            assertEquals(5, ch.niveaux().size(), c.nom());
            for (Niveau n : ch.niveaux()) {
                Trajectoire.Resultat r = Trajectoire.calculer(ch.maquette(), n);
                assertTrue(r.faisable(), c.nom() + " : " + n.nom() + " impossible depuis le départ");
                assertTrue(n.haut() - n.eau().y2() >= 100, c.nom() + " : " + n.nom() + " trop court");
                if (n.numero() > 1) {
                    assertFalse(r.droit(), c.nom() + " : " + n.nom() + " se fait sans viser");
                }
                assertTrue(n.plongeoir().dedans(n.depart().x(), n.depart().y() + 0.1, n.depart().z()), n.nom());
            }
        }
    }

    @Test
    void leDepartDeChaquePuitsEstDegage() {
        for (CarteParkour c : PUITS) {
          for (long graine = 0; graine < 40; graine++) {
            Chute ch = (Chute) c.dessiner(graine);
            Maquette m = ch.maquette();
            for (Niveau n : ch.niveaux()) {
                int x = (int) Math.floor(n.depart().x());
                int y = (int) Math.floor(n.depart().y() + 0.01);
                int z = (int) Math.floor(n.depart().z());
                String lieu = c.nom() + " : " + n.nom() + " (" + x + " " + y + " " + z + ")";
                assertTrue(m.vide(x, y, z), lieu + " : pieds dans " + m.etat(x, y, z));
                assertTrue(m.vide(x, y + 1, z), lieu + " : tête dans " + m.etat(x, y + 1, z));
                assertFalse(m.vide(x, y - 1, z), lieu + " : rien sous les pieds");
            }
          }
        }
    }

    /** Rien de solide devant le départ (dans le sens du regard), jusqu'au vide du puits : on y entre en marchant. */
    @Test
    void rienNeBloqueLeDepartDesPuits() {
        for (CarteParkour c : PUITS) {
            Chute ch = (Chute) c.dessiner(42);
            Maquette m = ch.maquette();
            for (Niveau n : ch.niveaux()) {
                int x = (int) Math.floor(n.depart().x());
                int y = (int) Math.floor(n.depart().y() + 0.01);
                int z0 = (int) Math.floor(n.depart().z());
                for (int dx = -1; dx <= 1; dx++) {
                    for (int z = z0; z >= (int) n.puits().z2() - 1; z--) {
                        for (int k = 0; k <= 2; k++) {
                            assertTrue(m.vide(x + dx, y + k, z), c.nom() + " : " + n.nom() + " : "
                                    + m.etat(x + dx, y + k, z) + " devant le départ en " + (x + dx) + " " + (y + k)
                                    + " " + z);
                        }
                    }
                }
            }
        }
    }

    /** Aucun obstacle dans les dix premiers blocs sous le rebord : on a le temps de regarder et de se placer. */
    @Test
    void lesPuitsCommencentParDuVide() {
        for (CarteParkour c : PUITS) {
            Chute ch = (Chute) c.dessiner(42);
            Maquette m = ch.maquette();
            for (Niveau n : ch.niveaux()) {
                Zone pz = n.puits();
                for (int x = (int) pz.x1(); x < pz.x2(); x++) {
                    for (int z = (int) pz.z1(); z < pz.z2(); z++) {
                        for (int y = (int) n.haut() - 10; y < n.haut() + 3; y++) {
                            assertTrue(m.vide(x, y, z), c.nom() + " : " + n.nom() + " : " + m.etat(x, y, z)
                                    + " en " + x + " " + y + " " + z);
                        }
                    }
                }
            }
        }
    }

    /** Chaque puits a son tracé : six obstacles au moins, jamais deux puits pareils, d'une carte à l'autre non plus. */
    @Test
    void chaquePuitsASonTrace() {
        java.util.Set<String> vus = new java.util.HashSet<>();
        for (CarteParkour c : PUITS) {
            Chute ch = (Chute) c.dessiner(42);
            Maquette m = ch.maquette();
            for (Niveau n : ch.niveaux()) {
                Zone pz = n.puits();
                StringBuilder sb = new StringBuilder();
                int couches = 0;
                for (int y = (int) n.haut() - 1; y > n.eau().y2(); y--) {
                    StringBuilder couche = new StringBuilder();
                    boolean plein = false;
                    for (int x = (int) pz.x1(); x < pz.x2(); x++) {
                        for (int z = (int) pz.z1(); z < pz.z2(); z++) {
                            boolean o = !m.vide(x, y, z) && !"minecraft:water".equals(m.id(x, y, z));
                            couche.append(o ? '#' : '.');
                            plein |= o;
                        }
                    }
                    if (plein) {
                        couches++;
                        sb.append(couche).append('/');
                    }
                }
                assertTrue(couches >= 6, c.nom() + " : " + n.nom() + " : " + couches + " couches d'obstacles");
                assertTrue(vus.add(sb.toString()), c.nom() + " : " + n.nom() + " : même tracé qu'un autre puits");
            }
            // le même tracé d'une graine à l'autre (les records se comparent)
            Chute autre = (Chute) c.dessiner(7);
            for (int i = 0; i < ch.niveaux().size(); i++) {
                Zone pz = ch.niveaux().get(i).puits();
                for (int x = (int) pz.x1(); x < pz.x2(); x++) {
                    for (int z = (int) pz.z1(); z < pz.z2(); z++) {
                        for (int y = (int) pz.y1(); y < pz.y2(); y++) {
                            assertEquals(m.id(x, y, z), autre.maquette().id(x, y, z), c.nom() + " " + x + " " + y
                                    + " " + z);
                        }
                    }
                }
            }
        }
    }

    @Test
    void lEauDesPuitsEstGrandeEtEclairee() {
        for (CarteParkour c : PUITS) {
            Chute ch = (Chute) c.dessiner(42);
            Maquette m = ch.maquette();
            for (Niveau n : ch.niveaux()) {
                int eau = 0;
                int lumieres = 0;
                for (int x = (int) n.eau().x1() - 2; x < n.eau().x2() + 2; x++) {
                    for (int z = (int) n.eau().z1() - 2; z < n.eau().z2() + 2; z++) {
                        for (int y = (int) n.eau().y1() - 2; y < n.eau().y2() + 6; y++) {
                            String id = m.id(x, y, z);
                            eau += "minecraft:water".equals(id) ? 1 : 0;
                            lumieres += id != null && (id.endsWith("sea_lantern") || id.endsWith("glowstone")
                                    || id.endsWith("shroomlight") || id.endsWith("lantern")
                                    || id.endsWith("froglight")) ? 1 : 0;
                        }
                    }
                }
                assertTrue(eau >= 9, c.nom() + " : " + n.nom() + " : bassin trop petit");
                assertTrue(lumieres >= 4, c.nom() + " : " + n.nom() + " : bassin dans le noir");
            }
        }
    }
}
