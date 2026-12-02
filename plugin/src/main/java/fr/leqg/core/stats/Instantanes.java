package fr.leqg.core.stats;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Les instantanés quotidiens des stats (docs/dev/DISCORD.md § 5.4) : {@code plugins/LEQG/stats/instantanes/
 * AAAA-MM-JJ.json.gz}, un par jour, pris à <b>20 h, heure de Paris</b> (l'heure du bilan du dimanche du bot) ; si le
 * serveur était éteint à 20 h, il est pris dès que possible ensuite et porte l'heure réelle ({@code t}). Ils ne
 * contiennent que des nombres (ni inventaire ni position) et sont gardés {@code jours} jours.
 *
 * <p>Fichier : {@code {"date": "2026-12-06", "t": 1796…, "joueurs": {"<uuid>": {"pseudo": …, "survie": {…},
 * "minijeux": {…}, "leqg": {…}}}}}. Calculs de dates : logique pure, testée.</p>
 */
public final class Instantanes {

    /** Fuseau des instantanés (le bot compte la semaine en Europe/Zurich : même heure). */
    public static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    public static final LocalTime HEURE = LocalTime.of(20, 0);

    private final Path dossier;

    public Instantanes(Path dossier) {
        this.dossier = dossier;
    }

    public Path dossier() {
        return dossier;
    }

    /** La date du dernier « 20 h à Paris » passé à {@code maintenant} (c'est le nom de l'instantané à avoir). */
    public static LocalDate creneau(long maintenant) {
        ZonedDateTime z = Instant.ofEpochMilli(maintenant).atZone(PARIS);
        return z.toLocalTime().isBefore(HEURE) ? z.toLocalDate().minusDays(1) : z.toLocalDate();
    }

    /** Le moment (ms) du « 20 h à Paris » de cette date. */
    public static long debutCreneau(LocalDate d) {
        return d.atTime(HEURE).atZone(PARIS).toInstant().toEpochMilli();
    }

    public Path fichier(LocalDate d) {
        return dossier.resolve(d + ".json.gz");
    }

    /** Faut-il prendre l'instantané maintenant (celui du dernier créneau manque) ? */
    public boolean manque(long maintenant) {
        return !Files.exists(fichier(creneau(maintenant)));
    }

    /** Les dates des instantanés présents, de la plus ancienne à la plus récente. */
    public List<LocalDate> dates() {
        List<LocalDate> out = new ArrayList<>();
        if (!Files.isDirectory(dossier)) {
            return out;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dossier, "*.json.gz")) {
            for (Path f : ds) {
                String n = f.getFileName().toString();
                try {
                    out.add(LocalDate.parse(n.substring(0, n.length() - ".json.gz".length())));
                } catch (DateTimeParseException | StringIndexOutOfBoundsException e) {
                    // autre fichier
                }
            }
        } catch (IOException e) {
            return out;
        }
        Collections.sort(out);
        return out;
    }

    /** L'instantané de cette date, ou le plus proche AVANT (null s'il n'y en a aucun). */
    public static @Nullable LocalDate auPlusTard(List<LocalDate> dates, LocalDate d) {
        LocalDate best = null;
        for (LocalDate x : dates) {
            if (!x.isAfter(d) && (best == null || x.isAfter(best))) {
                best = x;
            }
        }
        return best;
    }

    public void ecrire(LocalDate d, JsonObject contenu) throws IOException {
        Fichiers.ecrireAtomique(fichier(d), Fichiers.gzip(contenu.toString()));
    }

    public @Nullable JsonObject lire(LocalDate d) throws IOException {
        Path f = fichier(d);
        if (!Files.exists(f)) {
            return null;
        }
        return JsonParser.parseString(Fichiers.lireGzip(f)).getAsJsonObject();
    }

    /** Efface les instantanés de plus de {@code jours} jours. @return combien */
    public int purger(long maintenant, int jours) {
        LocalDate limite = creneau(maintenant).minusDays(jours);
        int n = 0;
        for (LocalDate d : dates()) {
            if (d.isBefore(limite)) {
                try {
                    Files.deleteIfExists(fichier(d));
                    n++;
                } catch (IOException e) {
                    // au prochain passage
                }
            }
        }
        return n;
    }
}
