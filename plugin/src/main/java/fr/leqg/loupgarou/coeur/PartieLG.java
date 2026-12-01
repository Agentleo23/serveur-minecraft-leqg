package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * L'état complet d'une partie de Loup-Garou, sérialisable ({@link #versMap} / {@link #depuisMap}) : écrit sur disque
 * à chaque changement ({@code PartieStore}), relu tel quel après un redémarrage ou un plantage. Logique pure, aucune
 * dépendance à Minecraft. Une seule partie à la fois sur le serveur.
 */
public final class PartieLG {

    /** Version du format de partie.yml. */
    public static final int FORMAT = 1;

    public enum Etat {
        /** Créée : on s'inscrit, l'hôte règle le mode. */
        INSCRIPTIONS,
        /** Lancée après 6 000 : les rôles seront distribués à la prochaine aube. */
        ATTENTE_AUBE,
        /** Rôles distribués : la partie tourne. */
        EN_COURS,
        /** Terminée (victoire, égalité ou arrêt) : il reste à tout défaire. */
        FINIE
    }

    public enum Vainqueur {
        VILLAGE("Le village a gagné"),
        LOUPS("Les loups ont gagné"),
        AMOUREUX("Les amoureux ont gagné"),
        PERSONNE("Personne n'a gagné : tout le village est mort"),
        MAUDIT("Égalité : le village est maudit"),
        ARRET("Partie arrêtée");

        private final String texte;

        Vainqueur(String texte) {
            this.texte = texte;
        }

        public String texte() {
            return texte;
        }
    }

    private final String id;
    private UUID hote;
    private Etat etat = Etat.INSCRIPTIONS;
    private Mode mode;
    private Mode.Options options;
    /** La composition choisie en mode Perso. */
    private final List<Role> perso = new ArrayList<>();
    private final Map<UUID, Habitant> habitants = new LinkedHashMap<>();
    private long creeLe;

    // ── temps ──
    /** L'horloge du jeu (ne recule jamais, voir {@link Horloge}). */
    private long horloge;
    /** L'heure absolue du monde vue avec l'horloge. */
    private long monde;
    /** La dernière étape jouée (heure de l'horloge), pour le rattrapage. */
    private long derniereEtape;
    /** Le jour absolu de l'horloge qui est le jour 1 de la partie. */
    private long jourZero;
    private boolean pause;

    // ── jeu ──
    private @Nullable UUID maire;
    private @Nullable UUID amoureux1;
    private @Nullable UUID amoureux2;
    /** L'Ancien a été tué par le village : les villageois n'ont plus de pouvoirs. */
    private boolean pouvoirsPerdus;
    /** Choisis par le Bouc Émissaire : seuls eux votent au prochain vote (null = tout le monde). */
    private @Nullable Set<UUID> votantsAutorises;
    private Nuit nuit = new Nuit();
    /** Le vote ouvert à la mairie, ou null. */
    private @Nullable Scrutin scrutin;
    /** Petites marques de la partie (« cupidon » : premier amoureux touché, « maire-elu »…), gardées sur disque. */
    private final Map<String, String> marques = new LinkedHashMap<>();
    private final List<Attente> attentes = new ArrayList<>();
    private int prochainNumero = 1;
    private @Nullable Vainqueur vainqueur;
    /** Le récit de la partie (une ligne par événement), pour /lg histoire. */
    private final List<String> recit = new ArrayList<>();

    // ── remise en état ──
    /** Le journal des choses à défaire (équipe d'origine, objets donnés…). */
    private final List<Map<String, String>> journal = new ArrayList<>();
    /** Objets du jeu pas encore donnés (inventaire plein, hors ligne). */
    private final Map<UUID, List<ObjetJeu>> aDonner = new LinkedHashMap<>();

    public PartieLG(String id, UUID hote, Mode mode, Mode.Options options, long creeLe) {
        this.id = id;
        this.hote = hote;
        this.mode = mode;
        this.options = options;
        this.creeLe = creeLe;
    }

    // ════════════════════════════════════════════════════════════
    //  Inscription et réglages
    // ════════════════════════════════════════════════════════════

    public String id() {
        return id;
    }

    public UUID hote() {
        return hote;
    }

    public void hote(UUID hote) {
        this.hote = hote;
    }

    public Etat etat() {
        return etat;
    }

    public void etat(Etat etat) {
        this.etat = etat;
    }

    /** La partie tourne (lancée, rôles distribués ou à distribuer, pas finie). */
    public boolean lancee() {
        return etat == Etat.ATTENTE_AUBE || etat == Etat.EN_COURS;
    }

    public Mode mode() {
        return mode;
    }

    public void mode(Mode mode) {
        this.mode = mode;
    }

    public Mode.Options options() {
        return options;
    }

    public void options(Mode.Options options) {
        this.options = options;
    }

    public List<Role> perso() {
        return Collections.unmodifiableList(perso);
    }

    public void perso(List<Role> roles) {
        perso.clear();
        perso.addAll(roles);
    }

    public long creeLe() {
        return creeLe;
    }

    /** Inscrit un joueur ; false s'il l'était déjà. */
    public boolean inscrire(UUID id, String nom) {
        if (habitants.containsKey(id)) {
            habitants.get(id).nom(nom);
            return false;
        }
        habitants.put(id, new Habitant(id, nom));
        return true;
    }

    /** Désinscrit un joueur (avant le lancement seulement). */
    public boolean desinscrire(UUID id) {
        return habitants.remove(id) != null;
    }

    public boolean participe(UUID id) {
        return habitants.containsKey(id);
    }

    public @Nullable Habitant habitant(UUID id) {
        return habitants.get(id);
    }

    public List<Habitant> habitants() {
        return List.copyOf(habitants.values());
    }

    public List<UUID> ids() {
        return List.copyOf(habitants.keySet());
    }

    public List<Habitant> vivants() {
        List<Habitant> out = new ArrayList<>();
        for (Habitant h : habitants.values()) {
            if (h.vivant()) {
                out.add(h);
            }
        }
        return out;
    }

    public boolean vivant(@Nullable UUID id) {
        Habitant h = id == null ? null : habitants.get(id);
        return h != null && h.vivant();
    }

    public String nom(@Nullable UUID id) {
        Habitant h = id == null ? null : habitants.get(id);
        return h == null ? "?" : h.nom();
    }

    /** La composition à jouer avec les inscrits actuels (Perso : la liste choisie). */
    public List<Role> composition(Compositions c) {
        return mode == Mode.PERSO ? perso() : c.pour(mode, habitants.size());
    }

    // ════════════════════════════════════════════════════════════
    //  Distribution
    // ════════════════════════════════════════════════════════════

    /**
     * Distribue les rôles au hasard (secret) : les cartes sont mélangées puis données dans l'ordre des inscrits.
     *
     * @throws IllegalStateException si la composition n'a pas autant de cartes que d'inscrits
     */
    public void distribuer(List<Role> compo, Random hasard) {
        if (compo.size() != habitants.size()) {
            throw new IllegalStateException("composition de " + compo.size() + " cartes pour " + habitants.size() + " joueurs");
        }
        List<Role> cartes = new ArrayList<>(compo);
        Collections.shuffle(cartes, hasard);
        int i = 0;
        for (Habitant h : habitants.values()) {
            h.distribuer(cartes.get(i++));
            if (h.role() == Role.VILLAGEOIS_VILLAGEOIS) {
                h.reveler(); // son rôle est annoncé à tous
            }
        }
        etat = Etat.EN_COURS;
    }

    /** Les habitants qui ont ce rôle (dans l'ordre d'inscription). */
    public List<Habitant> avecRole(Role r) {
        List<Habitant> out = new ArrayList<>();
        for (Habitant h : habitants.values()) {
            if (h.role() == r) {
                out.add(h);
            }
        }
        return out;
    }

    /** Les loups (camp effectif), vivants ou non. */
    public List<Habitant> loups() {
        List<Habitant> out = new ArrayList<>();
        for (Habitant h : habitants.values()) {
            if (h.estLoup()) {
                out.add(h);
            }
        }
        return out;
    }

    /** Les objets du jeu d'un habitant : la radio du village pour tous, puis ceux de son rôle. */
    public static List<ObjetJeu> objetsDe(@Nullable Role role) {
        List<ObjetJeu> out = new ArrayList<>();
        out.add(ObjetJeu.RADIO_VILLAGE);
        if (role != null) {
            out.addAll(role.objets());
        }
        return out;
    }

    /**
     * Les objets du jeu qu'un habitant doit avoir sur lui maintenant : rien avant la distribution, après
     * {@code /lg quitter} ni une fois mort (sauf l'arc du Chasseur tant qu'il doit tirer) ; sinon la radio du village et
     * les objets de son rôle, moins les potions déjà bues et le cœur de Cupidon une fois les amoureux liés.
     */
    public List<ObjetJeu> objetsAttendus(UUID id) {
        Habitant h = habitants.get(id);
        if (h == null || etat != Etat.EN_COURS || h.parti() || h.role() == null) {
            return List.of();
        }
        List<ObjetJeu> out = new ArrayList<>();
        if (!h.vivant()) {
            for (Attente a : attentes) {
                if (a.qui().equals(id) && a.type() == Attente.Type.CHASSEUR && !out.contains(ObjetJeu.ARC)) {
                    out.add(ObjetJeu.ARC);
                }
            }
            return out;
        }
        for (ObjetJeu o : objetsDe(h.role())) {
            if ((o == ObjetJeu.POTION_VIE && !h.potionVie()) || (o == ObjetJeu.POTION_MORT && !h.potionMort())
                    || (o == ObjetJeu.COEUR && amoureux1 != null)) {
                continue;
            }
            out.add(o);
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Temps
    // ════════════════════════════════════════════════════════════

    public long horloge() {
        return horloge;
    }

    public long monde() {
        return monde;
    }

    /** Fixe l'horloge et l'heure du monde vue en même temps. */
    public void temps(long horloge, long monde) {
        this.horloge = horloge;
        this.monde = monde;
    }

    public long derniereEtape() {
        return derniereEtape;
    }

    public void derniereEtape(long t) {
        this.derniereEtape = t;
    }

    public long jourZero() {
        return jourZero;
    }

    public void jourZero(long j) {
        this.jourZero = j;
    }

    /** Le jour de la partie (1 = le jour de la distribution) à une heure de l'horloge. */
    public int jour(long t) {
        return (int) (Horloge.jourAbsolu(t) - jourZero + 1);
    }

    /** Le jour de la partie maintenant. */
    public int jour() {
        return jour(horloge);
    }

    public boolean pause() {
        return pause;
    }

    public void pause(boolean pause) {
        this.pause = pause;
    }

    // ════════════════════════════════════════════════════════════
    //  Jeu
    // ════════════════════════════════════════════════════════════

    public @Nullable UUID maire() {
        return maire;
    }

    public void maire(@Nullable UUID maire) {
        this.maire = maire;
    }

    public @Nullable UUID amoureux1() {
        return amoureux1;
    }

    public @Nullable UUID amoureux2() {
        return amoureux2;
    }

    /** Lie deux amoureux (Cupidon). */
    public void lierAmoureux(UUID a, UUID b) {
        if (a.equals(b)) {
            throw new IllegalArgumentException("un amoureux ne peut pas s'aimer lui-même");
        }
        this.amoureux1 = a;
        this.amoureux2 = b;
    }

    /** L'amoureux de ce joueur, ou null. */
    public @Nullable UUID amoureuxDe(UUID id) {
        if (id.equals(amoureux1)) {
            return amoureux2;
        }
        if (id.equals(amoureux2)) {
            return amoureux1;
        }
        return null;
    }

    /** Les amoureux sont de deux camps différents (ils doivent alors éliminer tous les autres). */
    public boolean coupleMixte() {
        Habitant a = amoureux1 == null ? null : habitants.get(amoureux1);
        Habitant b = amoureux2 == null ? null : habitants.get(amoureux2);
        return a != null && b != null && a.camp() != b.camp();
    }

    public boolean pouvoirsPerdus() {
        return pouvoirsPerdus;
    }

    public void pouvoirsPerdus(boolean v) {
        this.pouvoirsPerdus = v;
    }

    /**
     * Ce joueur peut-il encore utiliser son pouvoir de villageois ? (vivant, et pas après la mort de l'Ancien par le
     * village ; les loups gardent toujours le leur).
     */
    public boolean aSonPouvoir(UUID id) {
        Habitant h = habitants.get(id);
        if (h == null || !h.vivant()) {
            return false;
        }
        return h.estLoup() || !pouvoirsPerdus;
    }

    public @Nullable Set<UUID> votantsAutorises() {
        return votantsAutorises == null ? null : Collections.unmodifiableSet(votantsAutorises);
    }

    public void votantsAutorises(@Nullable Set<UUID> ids) {
        this.votantsAutorises = ids == null ? null : new LinkedHashSet<>(ids);
    }

    public Nuit nuit() {
        return nuit;
    }

    /** Une nouvelle nuit commence (les actions de la précédente sont oubliées). */
    public void nouvelleNuit() {
        this.nuit = new Nuit();
    }

    public @Nullable Scrutin scrutin() {
        return scrutin;
    }

    public void scrutin(@Nullable Scrutin s) {
        this.scrutin = s;
    }

    public @Nullable String marque(String cle) {
        return marques.get(cle);
    }

    /** Pose (ou retire, avec null) une marque. */
    public void marque(String cle, @Nullable String valeur) {
        if (valeur == null) {
            marques.remove(cle);
        } else {
            marques.put(cle, valeur);
        }
    }

    public List<Attente> attentes() {
        return Collections.unmodifiableList(attentes);
    }

    public Attente ajouterAttente(Attente.Type type, UUID qui, List<UUID> choix) {
        Attente a = new Attente(type, qui, choix, prochainNumero++);
        attentes.add(a);
        return a;
    }

    public boolean retirerAttente(Attente a) {
        return attentes.remove(a);
    }

    public @Nullable Attente attente(int numero) {
        for (Attente a : attentes) {
            if (a.numero() == numero) {
                return a;
            }
        }
        return null;
    }

    public @Nullable Vainqueur vainqueur() {
        return vainqueur;
    }

    /** Fin de la partie. */
    public void finir(Vainqueur v) {
        this.vainqueur = v;
        this.etat = Etat.FINIE;
        for (Habitant h : habitants.values()) {
            h.reveler();
        }
    }

    public List<String> recit() {
        return Collections.unmodifiableList(recit);
    }

    public void raconter(String ligne) {
        recit.add(ligne);
    }

    // ════════════════════════════════════════════════════════════
    //  Remise en état
    // ════════════════════════════════════════════════════════════

    public List<Map<String, String>> journal() {
        return Collections.unmodifiableList(journal);
    }

    /** Note une chose à défaire (type et données) ; elle reste jusqu'à {@link #oublier}. */
    public void noter(String type, Map<String, String> donnees) {
        Map<String, String> e = new LinkedHashMap<>();
        e.put("type", type);
        e.putAll(donnees);
        journal.add(e);
    }

    /** Retire du journal les choses de ce type pour ce joueur (déjà défaites). */
    public void oublier(String type, @Nullable UUID joueur) {
        journal.removeIf(e -> type.equals(e.get("type"))
                && (joueur == null || joueur.toString().equals(e.get("joueur"))));
    }

    public Map<UUID, List<ObjetJeu>> aDonner() {
        return Collections.unmodifiableMap(aDonner);
    }

    public void aDonner(UUID id, List<ObjetJeu> objets) {
        if (objets.isEmpty()) {
            aDonner.remove(id);
        } else {
            aDonner.put(id, List.copyOf(objets));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Disque
    // ════════════════════════════════════════════════════════════

    public Map<String, Object> versMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("id", id);
        m.put("hote", hote.toString());
        m.put("etat", etat.name());
        m.put("mode", mode.cle());
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("maire", options.maire());
        o.put("voyante-voit-role", options.voyanteVoitRole());
        o.put("victoire-totale", options.victoireTotale());
        o.put("premiere-nuit", options.premiereNuit());
        o.put("zone-rayon", options.zoneRayon());
        m.put("options", o);
        List<String> p = new ArrayList<>();
        for (Role r : perso) {
            p.add(r.cle());
        }
        m.put("perso", p);
        m.put("cree-le", creeLe);
        m.put("horloge", horloge);
        m.put("monde", monde);
        m.put("derniere-etape", derniereEtape);
        m.put("jour-zero", jourZero);
        m.put("pause", pause);
        if (maire != null) {
            m.put("maire", maire.toString());
        }
        if (amoureux1 != null && amoureux2 != null) {
            m.put("amoureux", List.of(amoureux1.toString(), amoureux2.toString()));
        }
        m.put("pouvoirs-perdus", pouvoirsPerdus);
        if (votantsAutorises != null) {
            m.put("votants-autorises", Lecture.uuidsTexte(votantsAutorises));
        }
        m.put("nuit", nuit.versMap());
        if (scrutin != null) {
            m.put("scrutin", scrutin.versMap());
        }
        m.put("marques", new LinkedHashMap<>(marques));
        List<Object> at = new ArrayList<>();
        for (Attente a : attentes) {
            at.add(a.versMap());
        }
        m.put("attentes", at);
        m.put("prochain-numero", prochainNumero);
        if (vainqueur != null) {
            m.put("vainqueur", vainqueur.name());
        }
        Map<String, Object> hs = new LinkedHashMap<>();
        habitants.forEach((id, h) -> hs.put(id.toString(), h.versMap()));
        m.put("habitants", hs);
        m.put("recit", new ArrayList<>(recit));
        List<Object> j = new ArrayList<>();
        for (Map<String, String> e : journal) {
            j.add(new LinkedHashMap<>(e));
        }
        m.put("journal", j);
        Map<String, Object> ad = new LinkedHashMap<>();
        aDonner.forEach((id, l) -> {
            List<String> ks = new ArrayList<>();
            for (ObjetJeu x : l) {
                ks.add(x.cle());
            }
            ad.put(id.toString(), ks);
        });
        m.put("a-donner", ad);
        return m;
    }

    /**
     * Relit une partie. Les valeurs abîmées prennent une valeur sûre ; seuls l'identifiant et l'hôte sont
     * indispensables.
     *
     * @throws IllegalArgumentException si le fichier n'est pas une partie lisible
     */
    public static PartieLG depuisMap(Map<?, ?> m) {
        String id = Lecture.texte(m.get("id"), null);
        UUID hote = Lecture.uuid(m.get("hote"));
        if (id == null || hote == null) {
            throw new IllegalArgumentException("partie sans identifiant ou sans hôte");
        }
        Mode mode = Mode.parCle(Lecture.texte(m.get("mode"), "normal"));
        if (mode == null) {
            mode = Mode.NORMAL;
        }
        Map<?, ?> o = m.get("options") instanceof Map<?, ?> om ? om : Map.of();
        Mode.Options defo = mode.options(500);
        Mode.Options opts = new Mode.Options(Lecture.bool(o.get("maire"), defo.maire()),
                Lecture.bool(o.get("voyante-voit-role"), defo.voyanteVoitRole()),
                Lecture.bool(o.get("victoire-totale"), defo.victoireTotale()),
                Lecture.bool(o.get("premiere-nuit"), defo.premiereNuit()),
                (int) Lecture.nombre(o.get("zone-rayon"), defo.zoneRayon()));
        PartieLG p = new PartieLG(id, hote, mode, opts, Lecture.nombre(m.get("cree-le"), 0));
        Etat etat = Lecture.enumeration(Etat.class, m.get("etat"), null);
        if (etat == null) {
            throw new IllegalArgumentException("état de partie illisible : " + m.get("etat"));
        }
        p.etat = etat;
        if (m.get("perso") instanceof List<?> pl) {
            for (Object x : pl) {
                Role r = Role.parCle(String.valueOf(x));
                if (r != null) {
                    p.perso.add(r);
                }
            }
        }
        p.horloge = Lecture.nombre(m.get("horloge"), 0);
        p.monde = Lecture.nombre(m.get("monde"), 0);
        p.derniereEtape = Lecture.nombre(m.get("derniere-etape"), p.horloge);
        p.jourZero = Lecture.nombre(m.get("jour-zero"), Horloge.jourAbsolu(p.horloge));
        p.pause = Lecture.bool(m.get("pause"), false);
        p.maire = Lecture.uuid(m.get("maire"));
        List<UUID> am = Lecture.uuids(m.get("amoureux"));
        if (am.size() == 2 && !am.get(0).equals(am.get(1))) {
            p.amoureux1 = am.get(0);
            p.amoureux2 = am.get(1);
        }
        p.pouvoirsPerdus = Lecture.bool(m.get("pouvoirs-perdus"), false);
        if (m.get("votants-autorises") != null) {
            p.votantsAutorises = new LinkedHashSet<>(Lecture.uuids(m.get("votants-autorises")));
        }
        p.nuit = Nuit.depuisMap(m.get("nuit") instanceof Map<?, ?> nm ? nm : null);
        p.scrutin = Scrutin.depuisMap(m.get("scrutin") instanceof Map<?, ?> sm ? sm : null);
        if (m.get("marques") instanceof Map<?, ?> mm) {
            mm.forEach((k, v) -> p.marques.put(String.valueOf(k), String.valueOf(v)));
        }
        if (m.get("attentes") instanceof List<?> al) {
            for (Object x : al) {
                if (x instanceof Map<?, ?> am2) {
                    Attente a = Attente.depuisMap(am2);
                    if (a != null) {
                        p.attentes.add(a);
                    }
                }
            }
        }
        int maxNum = 0;
        for (Attente a : p.attentes) {
            maxNum = Math.max(maxNum, a.numero());
        }
        p.prochainNumero = (int) Math.max(maxNum + 1, Lecture.nombre(m.get("prochain-numero"), 1));
        p.vainqueur = Lecture.enumeration(Vainqueur.class, m.get("vainqueur"), null);
        if (m.get("habitants") instanceof Map<?, ?> hs) {
            for (Map.Entry<?, ?> e : hs.entrySet()) {
                UUID hid = Lecture.uuid(e.getKey());
                if (hid != null && e.getValue() instanceof Map<?, ?> hm) {
                    p.habitants.put(hid, Habitant.depuisMap(hid, hm));
                }
            }
        }
        if (m.get("recit") instanceof List<?> rl) {
            for (Object x : rl) {
                p.recit.add(String.valueOf(x));
            }
        }
        if (m.get("journal") instanceof List<?> jl) {
            for (Object x : jl) {
                if (x instanceof Map<?, ?> jm) {
                    Map<String, String> e = new LinkedHashMap<>();
                    jm.forEach((k, v) -> e.put(String.valueOf(k), String.valueOf(v)));
                    if (e.containsKey("type")) {
                        p.journal.add(e);
                    }
                }
            }
        }
        if (m.get("a-donner") instanceof Map<?, ?> ad) {
            for (Map.Entry<?, ?> e : ad.entrySet()) {
                UUID hid = Lecture.uuid(e.getKey());
                if (hid != null && e.getValue() instanceof List<?> l) {
                    List<ObjetJeu> objs = new ArrayList<>();
                    for (Object x : l) {
                        ObjetJeu oj = ObjetJeu.parCle(String.valueOf(x));
                        if (oj != null) {
                            objs.add(oj);
                        }
                    }
                    if (!objs.isEmpty()) {
                        p.aDonner.put(hid, objs);
                    }
                }
            }
        }
        if (p.lancee()) {
            for (Habitant h : p.habitants.values()) {
                if (p.etat == Etat.EN_COURS && h.role() == null) {
                    throw new IllegalArgumentException("partie en cours, mais " + h.nom() + " n'a pas de rôle");
                }
            }
        }
        return p;
    }

    /** Nombre de vivants de chaque camp. */
    public Map<Camp, Integer> vivantsParCamp() {
        Map<Camp, Integer> out = new EnumMap<>(Camp.class);
        for (Habitant h : vivants()) {
            if (h.camp() != null) {
                out.merge(h.camp(), 1, Integer::sum);
            }
        }
        return out;
    }
}
