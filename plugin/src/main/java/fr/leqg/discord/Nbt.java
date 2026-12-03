package fr.leqg.discord;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Lecture du fichier d'un joueur hors ligne ({@code world/players/data/<uuid>.dat}, NBT compressé), pour la fiche et
 * l'inventaire demandés par un admin depuis Discord (DISCORD.md § 14.12). Paper n'a aucune API pour l'inventaire d'un
 * joueur déconnecté : on lit le NBT ici, en lecture seule, et chaque objet est découpé tel quel (ses octets d'origine)
 * pour que {@code ItemStack.deserializeBytes} le relise exactement comme Minecraft (convertisseur de données compris).
 *
 * <p>Logique pure (aucun appel à Bukkit), testée. Limites : 64 niveaux d'imbrication, 32 Mo décompressés.</p>
 */
final class Nbt {

    static final int PROFONDEUR_MAX = 64;
    static final int TAILLE_MAX = 32 * 1024 * 1024;

    private Nbt() {
    }

    /** Un « compound » : ses valeurs, et la place de son contenu dans les octets lus ({@code [debut, fin)}). */
    static final class Compose extends LinkedHashMap<String, Object> {
        int debut;
        int fin;
    }

    /** Le fichier lu : les octets décompressés (pour découper les objets) et la racine. */
    record Fichier(byte[] donnees, Compose racine) {
    }

    /** Lit un NBT (compressé gzip ou non) dont la racine est un compound. */
    static Fichier lire(byte[] brut) throws IOException {
        byte[] d = brut;
        if (brut.length >= 2 && (brut[0] & 0xff) == 0x1f && (brut[1] & 0xff) == 0x8b) {
            try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(brut))) {
                d = in.readNBytes(TAILLE_MAX + 1);
            }
            if (d.length > TAILLE_MAX) {
                throw new IOException("NBT trop grand");
            }
        }
        Lecteur l = new Lecteur(d);
        int type = l.u8();
        if (type != 10) {
            throw new IOException("la racine n'est pas un compound (" + type + ")");
        }
        l.chaine();
        Compose racine = l.compose(0);
        return new Fichier(d, racine);
    }

    /**
     * Les octets d'un objet seul, au format de {@code ItemStack.serializeAsBytes} (compound compressé avec
     * {@code DataVersion}) : le contenu d'origine, plus la version des données du fichier.
     */
    static byte[] objetAutonome(Fichier f, Compose objet, int dataVersion) throws IOException {
        if (objet.debut < 0 || objet.fin > f.donnees().length || objet.fin - 1 < objet.debut) {
            throw new IOException("objet hors du fichier");
        }
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(10);
        b.write(0);
        b.write(0);
        // le contenu sans son TAG_End final, puis DataVersion, puis TAG_End
        b.write(f.donnees(), objet.debut, objet.fin - 1 - objet.debut);
        if (!objet.containsKey("DataVersion")) {
            byte[] nom = "DataVersion".getBytes(StandardCharsets.UTF_8);
            b.write(3);
            b.write(0);
            b.write(nom.length);
            b.write(nom);
            b.write(dataVersion >>> 24);
            b.write(dataVersion >>> 16);
            b.write(dataVersion >>> 8);
            b.write(dataVersion);
        }
        b.write(0);
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        try (GZIPOutputStream g = new GZIPOutputStream(z)) {
            g.write(b.toByteArray());
        }
        return z.toByteArray();
    }

    // ── accès sans surprise (mauvais type = absent) ──

    static @Nullable Compose compose(@Nullable Object o) {
        return o instanceof Compose c ? c : null;
    }

    static @Nullable Compose compose(@Nullable Compose c, String cle) {
        return c == null ? null : compose(c.get(cle));
    }

    static List<?> liste(@Nullable Compose c, String cle) {
        return c != null && c.get(cle) instanceof List<?> l ? l : List.of();
    }

    static @Nullable Number nombre(@Nullable Compose c, String cle) {
        return c != null && c.get(cle) instanceof Number n ? n : null;
    }

    static double nombre(@Nullable Compose c, String cle, double defaut) {
        Number n = nombre(c, cle);
        return n == null ? defaut : n.doubleValue();
    }

    static @Nullable String texte(@Nullable Compose c, String cle) {
        return c != null && c.get(cle) instanceof String s ? s : null;
    }

    // ── le lecteur ──

    private static final class Lecteur {
        private final byte[] d;
        private int i;

        Lecteur(byte[] d) {
            this.d = d;
        }

        private void besoin(long n) throws IOException {
            if (n < 0 || i + n > d.length) {
                throw new IOException("NBT tronqué");
            }
        }

        int u8() throws IOException {
            besoin(1);
            return d[i++] & 0xff;
        }

        int u16() throws IOException {
            besoin(2);
            int v = ((d[i] & 0xff) << 8) | (d[i + 1] & 0xff);
            i += 2;
            return v;
        }

        int i32() throws IOException {
            besoin(4);
            int v = ((d[i] & 0xff) << 24) | ((d[i + 1] & 0xff) << 16) | ((d[i + 2] & 0xff) << 8) | (d[i + 3] & 0xff);
            i += 4;
            return v;
        }

        long i64() throws IOException {
            long h = i32() & 0xffffffffL;
            long b = i32() & 0xffffffffL;
            return (h << 32) | b;
        }

        String chaine() throws IOException {
            int n = u16();
            besoin(n);
            String s = decoderMutf8(d, i, n);
            i += n;
            return s;
        }

        Compose compose(int profondeur) throws IOException {
            if (profondeur > PROFONDEUR_MAX) {
                throw new IOException("NBT trop imbriqué");
            }
            Compose c = new Compose();
            c.debut = i;
            for (;;) {
                int type = u8();
                if (type == 0) {
                    c.fin = i;
                    return c;
                }
                String nom = chaine();
                c.put(nom, valeur(type, profondeur + 1));
            }
        }

        Object valeur(int type, int profondeur) throws IOException {
            return switch (type) {
                case 1 -> {
                    besoin(1);
                    yield d[i++];
                }
                case 2 -> (short) u16();
                case 3 -> i32();
                case 4 -> i64();
                case 5 -> Float.intBitsToFloat(i32());
                case 6 -> Double.longBitsToDouble(i64());
                case 7 -> {
                    int n = i32();
                    besoin(n);
                    byte[] b = new byte[n];
                    System.arraycopy(d, i, b, 0, n);
                    i += n;
                    yield b;
                }
                case 8 -> chaine();
                case 9 -> {
                    if (profondeur > PROFONDEUR_MAX) {
                        throw new IOException("NBT trop imbriqué");
                    }
                    int t = u8();
                    int n = i32();
                    if (n < 0 || n > d.length - i) {
                        throw new IOException("liste NBT impossible");
                    }
                    List<Object> l = new ArrayList<>(Math.min(n, 1024));
                    for (int k = 0; k < n; k++) {
                        l.add(valeur(t, profondeur + 1));
                    }
                    yield l;
                }
                case 10 -> compose(profondeur);
                case 11 -> {
                    int n = i32();
                    besoin(4L * n);
                    int[] a = new int[n];
                    for (int k = 0; k < n; k++) {
                        a[k] = i32();
                    }
                    yield a;
                }
                case 12 -> {
                    int n = i32();
                    besoin(8L * n);
                    long[] a = new long[n];
                    for (int k = 0; k < n; k++) {
                        a[k] = i64();
                    }
                    yield a;
                }
                default -> throw new IOException("type NBT inconnu : " + type);
            };
        }
    }

    /** Le « UTF-8 modifié » de Java (DataInput.readUTF), sans exception sur une séquence abîmée. */
    static String decoderMutf8(byte[] d, int debut, int n) {
        StringBuilder sb = new StringBuilder(n);
        int i = debut;
        int fin = debut + n;
        while (i < fin) {
            int a = d[i] & 0xff;
            if (a < 0x80) {
                sb.append((char) a);
                i++;
            } else if ((a & 0xe0) == 0xc0 && i + 1 < fin) {
                sb.append((char) (((a & 0x1f) << 6) | (d[i + 1] & 0x3f)));
                i += 2;
            } else if ((a & 0xf0) == 0xe0 && i + 2 < fin) {
                sb.append((char) (((a & 0x0f) << 12) | ((d[i + 1] & 0x3f) << 6) | (d[i + 2] & 0x3f)));
                i += 3;
            } else {
                sb.append('�');
                i++;
            }
        }
        return sb.toString();
    }
}
