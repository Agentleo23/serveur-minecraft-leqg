package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Le relevé des trois parcours pour le banc en jeu (tools/dev/bot/deathrun-banc.js) : écrit seulement avec
 * {@code -Ddeathrun.releve=<fichier>} (sinon, rien). Pour chaque carte : le sol colonne par colonne, où l'on peut se
 * tenir (z), les pièges (zone, bouton, blocs qu'ils changent et leur état au repos), les herses, les points.
 */
class ReleveCartesDeathRunTest {

    @Test
    void ecrireLeReleve() throws Exception {
        String f = System.getProperty("deathrun.releve");
        if (f == null || f.isBlank()) {
            return;
        }
        StringBuilder sb = new StringBuilder("{");
        boolean premiere = true;
        for (CarteDeathRun carte : CarteDeathRun.values()) {
            Circuit c = carte.dessiner(7);
            Maquette m = c.maquette();
            if (!premiere) {
                sb.append(',');
            }
            premiere = false;
            sb.append('"').append(carte.id()).append("\":{");
            sb.append("\"xMin\":").append(c.xMin()).append(",\"xDepart\":").append(c.xDepart())
                    .append(",\"xArrivee\":").append(c.xArrivee()).append(",\"sol\":[");
            for (int i = 0; i < c.sol().length; i++) {
                sb.append(i == 0 ? "" : ",").append(c.sol()[i]);
            }
            sb.append("],\"debout\":{");
            boolean pc = true;
            for (int x = c.xDepart(); x <= c.xArrivee() + 6; x++) {
                StringBuilder zs = new StringBuilder();
                for (int z = -3; z <= 3; z++) {
                    int h = hauteur(c, x, z);
                    if (h != Integer.MIN_VALUE) {
                        zs.append(zs.isEmpty() ? "" : ",").append("[").append(z).append(",").append(h).append("]");
                    }
                }
                sb.append(pc ? "" : ",").append('"').append(x).append("\":[").append(zs).append("]");
                pc = false;
            }
            sb.append("},\"pieges\":[");
            for (int i = 0; i < c.pieges().size(); i++) {
                Piege p = c.pieges().get(i);
                sb.append(i == 0 ? "" : ",").append("{\"numero\":").append(p.numero())
                        .append(",\"type\":\"").append(p.type().name()).append("\",\"nom\":").append(json(p.nom()))
                        .append(",\"mecanisme\":\"").append(p.type().mecanisme().name()).append('"')
                        .append(",\"unique\":").append(p.type().unique())
                        .append(",\"actifMs\":").append(p.type().actifMs())
                        .append(",\"rechargeMs\":").append(p.type().rechargeMs())
                        .append(",\"x1\":").append(p.x1()).append(",\"x2\":").append(p.x2())
                        .append(",\"z1\":").append(p.z1()).append(",\"z2\":").append(p.z2())
                        .append(",\"sol\":").append(p.sol())
                        .append(",\"bouton\":").append(bloc(p.bouton(), p.bouton().etat()))
                        .append(",\"blocs\":[");
                for (int k = 0; k < p.blocs().size(); k++) {
                    Bloc b = p.blocs().get(k);
                    String repos = m.etat(b.x(), b.y(), b.z());
                    sb.append(k == 0 ? "" : ",").append(bloc(b, repos == null ? "minecraft:air" : repos));
                }
                sb.append("],\"voyants\":[");
                for (int k = 0; k < p.voyants().size(); k++) {
                    Bloc b = p.voyants().get(k);
                    sb.append(k == 0 ? "" : ",").append(bloc(b, b.etat()));
                }
                sb.append("]}");
            }
            sb.append("],\"herseDepart\":[");
            liste(sb, c.herseDepart());
            sb.append("],\"herseCabine\":[");
            liste(sb, c.herseCabine());
            sb.append("],\"piegeur\":[");
            for (int i = 0; i < c.piegeur().size(); i++) {
                var pt = c.piegeur().get(i);
                sb.append(i == 0 ? "" : ",").append(String.format(Locale.ROOT, "[%.2f,%.2f,%.2f]", pt.x(), pt.y(), pt.z()));
            }
            var a = c.arrivee();
            sb.append("],\"arrivee\":").append(String.format(Locale.ROOT, "[%.2f,%.2f,%.2f]", a.x(), a.y(), a.z()));
            sb.append(",\"cabine\":").append(boites(c.cabine())).append(",\"acces\":").append(boites(c.accesCabine()))
                    .append(",\"coureurs\":").append(boites(c.coureurs()));
            sb.append('}');
        }
        sb.append('}');
        Files.writeString(Path.of(f), sb.toString(), StandardCharsets.UTF_8);
    }

    private static String boites(List<Boite> l) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < l.size(); i++) {
            Boite b = l.get(i);
            sb.append(i == 0 ? "" : ",").append(String.format(Locale.ROOT, "[%.2f,%.2f,%.2f,%.2f,%.2f,%.2f]",
                    b.x1(), b.y1(), b.z1(), b.x2(), b.y2(), b.z2()));
        }
        return sb.append(']').toString();
    }

    private static void liste(StringBuilder sb, List<Bloc> l) {
        for (int i = 0; i < l.size(); i++) {
            sb.append(i == 0 ? "" : ",").append(bloc(l.get(i), l.get(i).etat()));
        }
    }

    private static String bloc(Bloc b, String etat) {
        return "{\"x\":" + b.x() + ",\"y\":" + b.y() + ",\"z\":" + b.z() + ",\"etat\":" + json(etat) + "}";
    }

    private static String json(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** Comme dans CartesDeathRunTest : où l'on se tient dans cette colonne (le dessus d'une marche compris). */
    private static int hauteur(Circuit c, int x, int z) {
        int s = c.solA(x);
        Maquette m = c.maquette();
        if (m.etat(x, s + 1, z) != null && m.etat(x, s + 1, z).contains("stairs") && debout(m, x, s + 1, z)) {
            return s + 1;
        }
        return debout(m, x, s, z) ? s : Integer.MIN_VALUE;
    }

    private static boolean debout(Maquette m, int x, int y, int z) {
        String sol = m.etat(x, y, z);
        if (sol == null || sol.contains("trapdoor") && sol.contains("open=true")) {
            return false;
        }
        return libre(m.etat(x, y + 1, z)) && libre(m.etat(x, y + 2, z));
    }

    private static boolean libre(String e) {
        return e == null || e.contains("torch") || e.contains("_button");
    }
}
