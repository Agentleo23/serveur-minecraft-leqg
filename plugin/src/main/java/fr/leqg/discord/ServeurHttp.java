package fr.leqg.discord;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.BiConsumer;

/**
 * Le tout petit serveur HTTP/1.1 de l'API Discord (DISCORD.md § 2.3), écrit à la main sur un {@link ServerSocket}
 * plutôt qu'avec {@code com.sun.net.httpserver} : chaque connexion a un délai de lecture total (5 s), on n'en traite
 * que 16 à la fois (les suivantes sont fermées tout de suite), et le module {@code jdk.httpserver} n'est pas
 * nécessaire dans le Java de l'hébergeur.
 *
 * <ul>
 *   <li>Une seule requête par connexion ({@code Connection: close}).</li>
 *   <li>Au plus {@value #MAX_PAR_ADRESSE} connexions à la fois par adresse IP (le bot n'en ouvre qu'une) : une seule
 *       adresse qui envoie lentement ne peut pas prendre toutes les places.</li>
 *   <li>Ligne de requête et en-têtes : 8 Kio au plus ; corps : {@value #MAX_CORPS} octets au plus, avec
 *       {@code Content-Length} (pas de « chunked »).</li>
 *   <li>Tout ce qui ne va pas (méthode, chemin, forme, taille, adresse refusée) : {@code 404} sans corps ni en-tête
 *       qui trahisse LEQG. Un délai dépassé : connexion fermée.</li>
 *   <li>Le travail ({@link Gestionnaire}) se fait sur un fil virtuel, jamais sur le thread principal du serveur.</li>
 * </ul>
 */
final class ServeurHttp {

    static final int MAX_CORPS = 64 * 1024;
    static final int MAX_ENTETES = 8 * 1024;
    static final int MAX_EN_MEME_TEMPS = 16;
    static final int DELAI_MS = 5_000;
    static final int MAX_PAR_ADRESSE = 4;

    /** Une réponse : 200 + corps JSON, ou 404 sans corps (corps null). */
    record Reponse(byte[] corps) {
        static final Reponse INTROUVABLE = new Reponse(null);
    }

    /** Ce que fait le serveur d'une requête POST bien formée sur le bon chemin. */
    interface Gestionnaire {
        Reponse traiter(String ip, byte[] corps);
    }

    /** Pourquoi une connexion n'est pas allée jusqu'au gestionnaire (compteurs de leqg discord diag). */
    enum Rejet { ADRESSE, BLOQUEE, TROP, DELAI, FORME }

    /** Filtre d'adresse, avant toute lecture : null = acceptée, sinon le rejet. */
    interface Filtre {
        Rejet verifier(String ip);
    }

    private final int port;
    private final String chemin;
    private final Gestionnaire gestionnaire;
    private final Filtre filtre;
    private final BiConsumer<Rejet, String> surRejet;
    private final ConcurrentHashMap<String, Integer> parAdresse = new ConcurrentHashMap<>();
    private final Semaphore places = new Semaphore(MAX_EN_MEME_TEMPS);
    private final Set<Socket> ouvertes = ConcurrentHashMap.newKeySet();
    private volatile ServerSocket ecoute;
    private Thread accepteur;

    /** @param surRejet appelé pour chaque connexion refusée, avec l'adresse IP (compteurs, anti-force brute) */
    ServeurHttp(int port, String chemin, Gestionnaire gestionnaire, Filtre filtre, BiConsumer<Rejet, String> surRejet) {
        this.port = port;
        this.chemin = chemin;
        this.gestionnaire = gestionnaire;
        this.filtre = filtre;
        this.surRejet = surRejet;
    }

    /** Ouvre le port (toutes les interfaces). @throws IOException port déjà pris, interdit… */
    void ouvrir() throws IOException {
        ServerSocket s = new ServerSocket();
        try {
            s.setReuseAddress(true);
            s.bind(new InetSocketAddress((InetAddress) null, port), 50);
        } catch (IOException e) {
            s.close();
            throw e;
        }
        ecoute = s;
        accepteur = Thread.ofPlatform().daemon(true).name("LEQG-discord-api-" + port).start(this::accepter);
    }

    /** Le port d'écoute (le vrai, si on a demandé 0 : un port libre, pour les tests). */
    int port() {
        ServerSocket s = ecoute;
        return s != null && s.getLocalPort() > 0 ? s.getLocalPort() : port;
    }

    boolean ouvert() {
        ServerSocket s = ecoute;
        return s != null && !s.isClosed();
    }

    /** Ferme le port et les connexions en cours (le port est libre au retour). */
    void fermer() {
        ServerSocket s = ecoute;
        ecoute = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException e) {
                // déjà fermé
            }
        }
        for (Socket c : ouvertes) {
            fermerSansErreur(c);
        }
        Thread t = accepteur;
        if (t != null) {
            try {
                t.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void accepter() {
        while (true) {
            ServerSocket s = ecoute;
            if (s == null || s.isClosed()) {
                return;
            }
            Socket c;
            try {
                c = s.accept();
            } catch (IOException e) {
                if (ecoute == null || s.isClosed()) {
                    return;
                }
                continue;
            }
            String ip = c.getInetAddress().getHostAddress();
            Rejet r = filtre.verifier(ip);
            if (r != null) {
                surRejet.accept(r, ip);
                repondre404PuisFermer(c);
                continue;
            }
            if (!prendrePlaceAdresse(ip)) {
                surRejet.accept(Rejet.TROP, ip);
                fermerSansErreur(c);
                continue;
            }
            if (!places.tryAcquire()) {
                rendrePlaceAdresse(ip);
                surRejet.accept(Rejet.TROP, ip);
                fermerSansErreur(c);
                continue;
            }
            ouvertes.add(c);
            try {
                Thread.ofVirtual().name("LEQG-discord-requete").start(() -> {
                    try {
                        servir(c, ip);
                    } finally {
                        ouvertes.remove(c);
                        fermerSansErreur(c);
                        places.release();
                        rendrePlaceAdresse(ip);
                    }
                });
            } catch (RuntimeException | Error e) {
                ouvertes.remove(c);
                fermerSansErreur(c);
                places.release();
                rendrePlaceAdresse(ip);
            }
        }
    }

    /** Une place de plus pour cette adresse, si elle en a encore. */
    private boolean prendrePlaceAdresse(String ip) {
        boolean[] ok = {false};
        parAdresse.compute(ip, (k, n) -> {
            int v = n == null ? 0 : n;
            if (v >= MAX_PAR_ADRESSE) {
                return n;
            }
            ok[0] = true;
            return v + 1;
        });
        return ok[0];
    }

    private void rendrePlaceAdresse(String ip) {
        parAdresse.computeIfPresent(ip, (k, n) -> n <= 1 ? null : n - 1);
    }

    private void servir(Socket c, String ip) {
        long limite = System.currentTimeMillis() + DELAI_MS;
        try {
            c.setSoTimeout(DELAI_MS);
            c.setTcpNoDelay(true);
            InputStream in = new java.io.BufferedInputStream(c.getInputStream(), 4096);
            byte[] entetes = lireEntetes(in, limite);
            if (entetes == null) {
                surRejet.accept(Rejet.FORME, ip);
                ecrire404(c);
                return;
            }
            String texte = new String(entetes, StandardCharsets.ISO_8859_1);
            String[] lignes = texte.split("\r\n");
            String[] premiere = lignes[0].split(" ");
            if (premiere.length != 3 || !premiere[0].equals("POST") || !premiere[1].equals(chemin)
                    || !premiere[2].startsWith("HTTP/1.")) {
                surRejet.accept(Rejet.FORME, ip);
                ecrire404(c);
                return;
            }
            long longueur = -1;
            for (int i = 1; i < lignes.length; i++) {
                int deux = lignes[i].indexOf(':');
                if (deux <= 0) {
                    continue;
                }
                String nom = lignes[i].substring(0, deux).strip().toLowerCase(Locale.ROOT);
                String valeur = lignes[i].substring(deux + 1).strip();
                if (nom.equals("content-length")) {
                    try {
                        long v = Long.parseLong(valeur);
                        if (longueur >= 0 && longueur != v) {
                            longueur = -2;
                        } else {
                            longueur = v;
                        }
                    } catch (NumberFormatException e) {
                        longueur = -2;
                    }
                } else if (nom.equals("transfer-encoding")) {
                    longueur = -2;
                }
            }
            if (longueur < 0 || longueur > MAX_CORPS) {
                surRejet.accept(Rejet.FORME, ip);
                ecrire404(c);
                return;
            }
            byte[] corps = lireCorps(in, (int) longueur, limite);
            Reponse rep = gestionnaire.traiter(ip, corps);
            if (rep == null || rep.corps() == null) {
                ecrire404(c);
            } else {
                ecrire200(c, rep.corps());
            }
        } catch (SocketTimeoutException | DelaiDepasse e) {
            surRejet.accept(Rejet.DELAI, ip);
        } catch (IOException | RuntimeException e) {
            // connexion coupée ou requête impossible : rien à répondre
        }
    }

    private static final class DelaiDepasse extends IOException {
        DelaiDepasse() {
            super("délai dépassé");
        }
    }

    /** Lit jusqu'à la ligne vide (CRLF CRLF). @return les en-têtes sans la ligne vide, null si trop longs ou coupés */
    private static byte[] lireEntetes(InputStream in, long limite) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(512);
        int etat = 0; // nombre d'octets de « \r\n\r\n » déjà vus
        while (b.size() < MAX_ENTETES) {
            verifierDelai(limite);
            int x = in.read();
            if (x < 0) {
                return null;
            }
            b.write(x);
            if ((etat == 0 || etat == 2) && x == '\r') {
                etat++;
            } else if ((etat == 1 || etat == 3) && x == '\n') {
                etat++;
                if (etat == 4) {
                    byte[] tout = b.toByteArray();
                    byte[] sans = new byte[tout.length - 4];
                    System.arraycopy(tout, 0, sans, 0, sans.length);
                    return sans;
                }
            } else {
                etat = x == '\r' ? 1 : 0;
            }
        }
        return null;
    }

    private static byte[] lireCorps(InputStream in, int longueur, long limite) throws IOException {
        byte[] corps = new byte[longueur];
        int lu = 0;
        while (lu < longueur) {
            verifierDelai(limite);
            int n = in.read(corps, lu, longueur - lu);
            if (n < 0) {
                throw new IOException("corps coupé");
            }
            lu += n;
        }
        return corps;
    }

    private static void verifierDelai(long limite) throws DelaiDepasse {
        if (System.currentTimeMillis() > limite) {
            throw new DelaiDepasse();
        }
    }

    private static final byte[] R404 = ("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
            .getBytes(StandardCharsets.ISO_8859_1);

    private static void ecrire404(Socket c) throws IOException {
        OutputStream out = c.getOutputStream();
        out.write(R404);
        out.flush();
    }

    private static void ecrire200(Socket c, byte[] corps) throws IOException {
        OutputStream out = c.getOutputStream();
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + corps.length
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.write(corps);
        out.flush();
    }

    private static void repondre404PuisFermer(Socket c) {
        try {
            c.setSoTimeout(1000);
            ecrire404(c);
            c.shutdownOutput();
        } catch (IOException | RuntimeException e) {
            // tant pis
        } finally {
            fermerSansErreur(c);
        }
    }

    private static void fermerSansErreur(Socket c) {
        try {
            c.close();
        } catch (IOException | RuntimeException e) {
            // déjà fermée
        }
    }
}
