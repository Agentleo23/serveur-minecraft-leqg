package fr.leqg.minijeux;

import fr.leqg.minijeux.jeux.bedwars.CarteBedWars;
import fr.leqg.minijeux.jeux.blockparty.CarteBlockParty;
import fr.leqg.minijeux.jeux.blockparty.ReglagesBlockParty;
import fr.leqg.minijeux.jeux.cachecache.CarteCacheCache;
import fr.leqg.minijeux.jeux.cachecache.ReglagesCacheCache;
import fr.leqg.minijeux.jeux.dessine.CarteDessine;
import fr.leqg.minijeux.jeux.dessine.Mots;
import fr.leqg.minijeux.jeux.dessine.ReglagesDessine;
import fr.leqg.minijeux.jeux.drapeau.CarteDrapeau;
import fr.leqg.minijeux.jeux.drapeau.ReglagesDrapeau;
import fr.leqg.minijeux.jeux.deathrun.CarteDeathRun;
import fr.leqg.minijeux.jeux.deathrun.ReglagesDeathRun;
import fr.leqg.minijeux.jeux.lemur.CarteLeMur;
import fr.leqg.minijeux.jeux.lemur.ReglagesLeMur;
import fr.leqg.minijeux.jeux.manhunt.CarteManhunt;
import fr.leqg.minijeux.jeux.manhunt.ReglagesManhunt;
import fr.leqg.minijeux.jeux.parkour.CarteParkour;
import fr.leqg.minijeux.jeux.parkour.Mode;
import fr.leqg.minijeux.jeux.parkour.ReglagesParkour;
import fr.leqg.minijeux.jeux.defense.CarteDefense;
import fr.leqg.minijeux.jeux.defense.ReglagesDefense;
import fr.leqg.minijeux.jeux.skywars.CarteSkyWars;
import fr.leqg.minijeux.jeux.skywars.ReglagesSkyWars;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import fr.leqg.minijeux.jeux.bedwars.ReglagesBedWars;
import fr.leqg.minijeux.jeux.buildbattle.ReglagesBuildBattle;
import fr.leqg.minijeux.jeux.buildbattle.Themes;
import fr.leqg.minijeux.jeux.loupgarou.CompositionsRond;
import fr.leqg.minijeux.jeux.loupgarou.ReglagesLoupGarou;
import fr.leqg.minijeux.jeux.meurtre.CarteMeurtre;
import fr.leqg.minijeux.jeux.meurtre.ReglagesMeurtre;
import fr.leqg.minijeux.jeux.spleef.ReglagesSpleef;
import fr.leqg.minijeux.jeux.tntrun.CarteTntRun;
import fr.leqg.minijeux.jeux.tntrun.ReglagesTntRun;
import org.bukkit.configuration.ConfigurationSection;

import java.util.function.Consumer;

/**
 * Réglages du module mini-jeux (minijeux.yml), lus de façon tolérante : une valeur du mauvais type ou hors limites
 * donne un avertissement en français (fichier + clé) et une valeur sûre (logique pure, testée).
 *
 * @param ouvert              les joueurs peuvent partir aux mini-jeux (l'interrupteur de l'admin)
 * @param preparationSecondes secondes immobile avant le départ (0 à 30)
 * @param combatSecondes      secondes sans dégâts exigées avant le départ (0 à 60)
 * @param annonceConnexion    une ligne à la connexion pour faire connaître /minijeux
 * @param annonceTexte        cette ligne (MiniMessage)
 * @param annoncesSurvie      annoncer en survie le début des parties
 * @param fileDelaiSecondes   compte à rebours de la file quand le minimum est atteint (5 à 300)
 * @param fileCompletSecondes compte à rebours quand la file est pleine (3 à 120)
 * @param attenteSecondes     compte à rebours dans l'arène (3 à 30)
 * @param finSecondes         écran de fin (3 à 30)
 * @param essaiVisible        le jeu d'essai est proposé aux joueurs (sinon : admins seulement)
 * @param essaiDureeSecondes  durée maximale d'une partie d'essai (30 à 1800)
 * @param spleef              les réglages du Spleef
 * @param bedwars             les réglages du BedWars
 * @param buildBattle         les réglages du Build Battle
 * @param loupGarou           les réglages du Loup-Garou en rond
 * @param tntrun              les réglages du TNT Run
 * @param meurtre             les réglages du Meurtre au QG
 * @param blockparty         les réglages du Block Party
 * @param cachecache         les réglages du Cache-cache déguisé
 * @param skywars            les réglages du Sky Wars
 * @param dessine            les réglages du Dessine et devine
 * @param drapeau            les réglages de la Capture du drapeau
 * @param defense            les réglages de la Défense du QG
 * @param deathrun           les réglages du Death Run
 * @param lemur              les réglages du Mur
 * @param parkour            les réglages du Parkour et Dropper
 * @param manhunt            les réglages du Manhunt
 */
public record MiniJeuxSettings(boolean ouvert, int preparationSecondes, int combatSecondes, boolean annonceConnexion,
                               String annonceTexte, boolean annoncesSurvie, int fileDelaiSecondes,
                               int fileCompletSecondes, int attenteSecondes, int finSecondes, boolean essaiVisible,
                               int essaiDureeSecondes, ReglagesSpleef spleef, ReglagesBedWars bedwars,
                               ReglagesBuildBattle buildBattle, ReglagesLoupGarou loupGarou,
                               ReglagesTntRun tntrun, ReglagesMeurtre meurtre,
                               ReglagesBlockParty blockparty, ReglagesCacheCache cachecache,
                               ReglagesSkyWars skywars, ReglagesDessine dessine,
                               ReglagesDrapeau drapeau, ReglagesDefense defense,
                               ReglagesDeathRun deathrun, ReglagesLeMur lemur,
                               ReglagesParkour parkour, ReglagesManhunt manhunt) {

    static final String DEF_ANNONCE = "<dark_gray>🎮 Envie d'une pause ? <white>/minijeux</white> : des mini-jeux entre"
            + " potes (tes affaires de survie restent au chaud).";

    static MiniJeuxSettings defaults() {
        return new MiniJeuxSettings(true, 5, 10, true, DEF_ANNONCE, false, 30, 10, 10, 8, false, 120,
                ReglagesSpleef.defaut(), ReglagesBedWars.defaut(), ReglagesBuildBattle.defaut(),
                ReglagesLoupGarou.defaut(), ReglagesTntRun.defaut(), ReglagesMeurtre.defaut(),
                ReglagesBlockParty.defaut(), ReglagesCacheCache.defaut(), ReglagesSkyWars.defaut(),
                ReglagesDessine.defaut(), ReglagesDrapeau.defaut(), ReglagesDefense.defaut(),
                ReglagesDeathRun.defaut(), ReglagesLeMur.defaut(), ReglagesParkour.defaut(),
                ReglagesManhunt.defaut());
    }

    /**
     * Les réglages du Mur ({@code jeux.lemur}), avec des valeurs sûres et un avertissement si besoin. Les vitesses et la
     * poussée se règlent en pour cent (100 : normal), plus simples à lire qu'une vitesse en blocs par seconde.
     */
    private static ReglagesLeMur lemur(Reader r, Consumer<String> warn) {
        ReglagesLeMur d = ReglagesLeMur.defaut();
        int min = r.integer("jeux.lemur.joueurs-min", d.joueursMin(), 1, ReglagesLeMur.JOUEURS_MAX);
        int max = r.integer("jeux.lemur.joueurs-max", d.joueursMax(), 1, ReglagesLeMur.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.lemur.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.lemur.carte", "auto");
        CarteLeMur carte = null;
        if (!nomCarte.equalsIgnoreCase("auto")) {
            carte = CarteLeMur.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.lemur.carte doit valoir auto, studio, docks ou temple (« "
                        + nomCarte + " ») : auto utilisé");
            }
        }
        double vitesse = r.integer("jeux.lemur.vitesse-pourcent", 100, 50, 200) / 100.0;
        double acceleration = r.integer("jeux.lemur.acceleration-pourcent", 100, 0, 300) / 100.0;
        double force = r.integer("jeux.lemur.poussee-pourcent", 100, 30, 200) / 100.0;
        return new ReglagesLeMur(r.bool("jeux.lemur.visible", d.visible()), min, max,
                r.integer("jeux.lemur.manches", d.manches(), 1, ReglagesLeMur.MANCHES_MAX),
                r.integer("jeux.lemur.vagues", d.vagues(), 3, 60),
                d.vitesseDepart() * vitesse, d.vitesseEnPlus() * acceleration, d.vitesseMax() * vitesse,
                r.integer("jeux.lemur.moins-de-places-des-la-vague", d.serreDes(), 1, 60),
                r.bool("jeux.lemur.apercu-au-sol", d.apercu()),
                force,
                r.bool("jeux.lemur.se-pousser", d.coups()),
                r.bool("jeux.lemur.bonus", d.bonus()),
                carte,
                r.bool("jeux.lemur.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du Manhunt ({@code jeux.manhunt}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesManhunt manhunt(Reader r, Consumer<String> warn) {
        ReglagesManhunt d = ReglagesManhunt.defaut();
        int min = r.integer("jeux.manhunt.joueurs-min", d.joueursMin(), 1, ReglagesManhunt.JOUEURS_MAX);
        int max = r.integer("jeux.manhunt.joueurs-max", d.joueursMax(), 1, ReglagesManhunt.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.manhunt.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.manhunt.carte", "auto");
        CarteManhunt carte = null;
        if (!nomCarte.equalsIgnoreCase("auto")) {
            carte = CarteManhunt.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.manhunt.carte doit valoir auto, plaines, foret, montagnes, nord ou"
                        + " desert (« " + nomCarte + " ») : auto utilisé");
            }
        }
        String nomDiff = r.str("jeux.manhunt.difficulte", "normale").strip().toLowerCase(java.util.Locale.ROOT);
        org.bukkit.Difficulty diff = switch (nomDiff) {
            case "facile", "easy" -> org.bukkit.Difficulty.EASY;
            case "normale", "normal" -> org.bukkit.Difficulty.NORMAL;
            case "difficile", "hard" -> org.bukkit.Difficulty.HARD;
            default -> {
                warn.accept("minijeux.yml : jeux.manhunt.difficulte doit valoir facile, normale ou difficile (« "
                        + nomDiff + " ») : normale utilisée");
                yield org.bukkit.Difficulty.NORMAL;
            }
        };
        Object brut = r.c.get("jeux.manhunt.coureurs");
        String nomCoureurs = brut instanceof Number || brut instanceof String ? String.valueOf(brut).strip() : "auto";
        int coureurs = 0;
        if (!nomCoureurs.equalsIgnoreCase("auto")) {
            try {
                coureurs = Math.max(1, Math.min(5, Integer.parseInt(nomCoureurs)));
            } catch (NumberFormatException e) {
                warn.accept("minijeux.yml : jeux.manhunt.coureurs doit valoir auto ou un nombre de 1 à 5 (« "
                        + nomCoureurs + " ») : auto utilisé");
            }
        }
        return new ReglagesManhunt(r.bool("jeux.manhunt.visible", d.visible()), min, max, coureurs,
                r.integer("jeux.manhunt.deux-coureurs-des", d.deuxCoureursDes(), 3, ReglagesManhunt.JOUEURS_MAX),
                r.bool("jeux.manhunt.volontaires", d.volontaires()),
                r.integer("jeux.manhunt.avance-secondes", d.avanceSec(), 0, 120),
                r.integer("jeux.manhunt.temps-limite-minutes", d.tempsLimiteMin(), 10, 240),
                r.integer("jeux.manhunt.vies-coureur", d.vies(), 1, 5),
                r.integer("jeux.manhunt.absence-secondes", d.absenceSec(), 0, 600),
                r.bool("jeux.manhunt.depart-rapide", d.kitRapide()),
                diff,
                r.integer("jeux.manhunt.parties-en-meme-temps", d.partiesMax(), 1, 3),
                carte,
                r.bool("jeux.manhunt.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du Parkour et Dropper ({@code jeux.parkour}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesParkour parkour(Reader r, Consumer<String> warn) {
        ReglagesParkour d = ReglagesParkour.defaut();
        int min = r.integer("jeux.parkour.joueurs-min", d.joueursMin(), 1, ReglagesParkour.JOUEURS_MAX);
        int max = r.integer("jeux.parkour.joueurs-max", d.joueursMax(), 1, ReglagesParkour.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.parkour.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.parkour.carte", "auto");
        CarteParkour carte = null;
        if (!nomCarte.equalsIgnoreCase("auto")) {
            carte = CarteParkour.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.parkour.carte doit valoir auto, toits, jungle, volcan, tour, mine ou"
                        + " ciel (« " + nomCarte + " ») : auto utilisé");
            }
        }
        String nomMode = r.str("jeux.parkour.mode", "les-deux").strip().toLowerCase(java.util.Locale.ROOT);
        Mode mode = switch (nomMode) {
            case "parkour" -> Mode.PARKOUR;
            case "dropper" -> Mode.DROPPER;
            case "les-deux", "les deux", "auto", "tous" -> null;
            default -> {
                warn.accept("minijeux.yml : jeux.parkour.mode doit valoir les-deux, parkour ou dropper (« " + nomMode
                        + " ») : les-deux utilisé");
                yield null;
            }
        };
        return new ReglagesParkour(r.bool("jeux.parkour.visible", d.visible()), min, max,
                r.integer("jeux.parkour.temps-parkour-secondes", d.tempsParkourSec(), 60, 1800),
                r.integer("jeux.parkour.temps-dropper-secondes", d.tempsDropperSec(), 60, 1800),
                r.integer("jeux.parkour.fin-apres-le-premier-secondes", d.finApresPremier(), 0, 600),
                mode, carte,
                r.bool("jeux.parkour.vote-de-la-carte", d.vote()),
                r.bool("jeux.parkour.autres-caches", d.caches()));
    }

    /** Les réglages du Death Run ({@code jeux.deathrun}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesDeathRun deathrun(Reader r, Consumer<String> warn) {
        ReglagesDeathRun d = ReglagesDeathRun.defaut();
        int min = r.integer("jeux.deathrun.joueurs-min", d.joueursMin(), 1, ReglagesDeathRun.JOUEURS_MAX);
        int max = r.integer("jeux.deathrun.joueurs-max", d.joueursMax(), 1, ReglagesDeathRun.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.deathrun.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : on garde " + max + ".");
            min = max;
        }
        String nomCarte = r.str("jeux.deathrun.carte", "auto");
        CarteDeathRun carte = null;
        if (!nomCarte.isBlank() && !nomCarte.trim().equalsIgnoreCase("auto")) {
            carte = CarteDeathRun.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.deathrun.carte doit valoir auto, temple, usine ou glace (« "
                        + nomCarte + " ») : on choisit au hasard.");
            }
        }
        return new ReglagesDeathRun(r.bool("jeux.deathrun.visible", d.visible()), min, max,
                r.integer("jeux.deathrun.manches", d.manches(), 1, ReglagesDeathRun.MANCHES_MAX),
                r.integer("jeux.deathrun.chacun-son-tour-jusqua", d.chacunSonTourJusqua(), 0,
                        ReglagesDeathRun.JOUEURS_MAX),
                r.integer("jeux.deathrun.duree-manche-secondes", d.dureeMancheSec(), 60, 900),
                r.integer("jeux.deathrun.deux-piegeurs-des", d.deuxPiegeursDes(), 0, ReglagesDeathRun.JOUEURS_MAX),
                r.integer("jeux.deathrun.recharge-pourcent", d.rechargePourcent(), 50, 300),
                r.bool("jeux.deathrun.chasse", d.chasse()),
                r.bool("jeux.deathrun.pieges-tout-seuls", d.piegesSeul()),
                carte,
                r.bool("jeux.deathrun.vote-de-la-carte", d.vote()),
                r.integer("jeux.deathrun.avertissement-ms", d.avertissementMs(), 0, 1000),
                r.integer("jeux.deathrun.chasse-fin-secondes", d.chasseFinSec(), 0, 60));
    }

    /** Les réglages de la Défense du QG ({@code jeux.defense}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesDefense defense(Reader r, Consumer<String> warn) {
        ReglagesDefense d = ReglagesDefense.defaut();
        int min = r.integer("jeux.defense.joueurs-min", d.joueursMin(), 1, ReglagesDefense.JOUEURS_MAX);
        int max = r.integer("jeux.defense.joueurs-max", d.joueursMax(), 1, ReglagesDefense.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.defense.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : on garde " + max + ".");
            min = max;
        }
        String nomCarte = r.str("jeux.defense.carte", "auto");
        CarteDefense carte = null;
        if (!nomCarte.isBlank() && !"auto".equalsIgnoreCase(nomCarte.strip())) {
            carte = CarteDefense.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.defense.carte doit valoir auto, qg, village ou base (« "
                        + nomCarte + " ») : on choisit au hasard.");
            }
        }
        String nomDiff = r.str("jeux.defense.difficulte", d.difficulte().id());
        ReglagesDefense.Difficulte diff = ReglagesDefense.Difficulte.lire(nomDiff);
        if (diff == null) {
            warn.accept("minijeux.yml : jeux.defense.difficulte doit valoir facile, normale ou difficile (« "
                    + nomDiff + " ») : on garde normale.");
            diff = ReglagesDefense.Difficulte.NORMALE;
        }
        return new ReglagesDefense(r.bool("jeux.defense.visible", d.visible()), min, max,
                r.integer("jeux.defense.vagues", d.vagues(), 0, ReglagesDefense.VAGUES_MAX),
                r.integer("jeux.defense.preparation-secondes", d.preparationSec(), 5, 120),
                r.integer("jeux.defense.repit-secondes", d.repitSec(), 5, 120),
                r.integer("jeux.defense.vie-du-coeur", d.coeurVie(), 10, 1000),
                r.integer("jeux.defense.a-terre-secondes", d.aTerreSec(), 5, 120),
                r.integer("jeux.defense.relever-secondes", d.releveSec(), 1, 10),
                r.integer("jeux.defense.pieces-au-depart", d.argentDepart(), 0, 10_000),
                r.integer("jeux.defense.monstres-en-meme-temps", d.monstresMax(), 4, 80),
                diff,
                r.integer("jeux.defense.prix-des-portes", d.prixPortes(), 10, 500),
                carte,
                r.bool("jeux.defense.vote-de-la-carte", d.vote()));
    }

    /** Les réglages de la Capture du drapeau ({@code jeux.drapeau}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesDrapeau drapeau(Reader r, Consumer<String> warn) {
        ReglagesDrapeau d = ReglagesDrapeau.defaut();
        int min = r.integer("jeux.drapeau.joueurs-min", d.joueursMin(), 1, ReglagesDrapeau.JOUEURS_MAX);
        int max = r.integer("jeux.drapeau.joueurs-max", d.joueursMax(), 2, ReglagesDrapeau.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.drapeau.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.drapeau.carte", "auto");
        CarteDrapeau carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteDrapeau.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.drapeau.carte doit valoir auto, forts, ville ou canyon (« "
                        + nomCarte + " ») : auto utilisé");
            }
        }
        int reapparition = r.integer("jeux.drapeau.reapparition-secondes", d.reapparitionSec(), 1, 30);
        int porteur = r.integer("jeux.drapeau.reapparition-porteur-secondes", d.reapparitionPorteurSec(), 1, 60);
        if (porteur < reapparition) {
            warn.accept("minijeux.yml : jeux.drapeau.reapparition-porteur-secondes (" + porteur + ") est plus petit que"
                    + " reapparition-secondes (" + reapparition + ") : " + reapparition + " utilisé");
            porteur = reapparition;
        }
        return new ReglagesDrapeau(r.bool("jeux.drapeau.visible", d.visible()), min, max,
                r.integer("jeux.drapeau.duree-minutes", d.dureeMin(), 1, 30),
                r.integer("jeux.drapeau.captures", d.captures(), 1, 10),
                r.integer("jeux.drapeau.mort-subite-minutes", d.mortSubiteMin(), 0, 10),
                reapparition, porteur,
                r.integer("jeux.drapeau.retour-drapeau-secondes", d.retourAutoSec(), 10, 60),
                r.integer("jeux.drapeau.protection-secondes", d.protectionSec(), 0, 10),
                r.bool("jeux.drapeau.classes", d.classes()),
                carte,
                r.bool("jeux.drapeau.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du Dessine et devine ({@code jeux.dessine}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesDessine dessine(Reader r, ConfigurationSection c, Consumer<String> warn) {
        ReglagesDessine d = ReglagesDessine.defaut();
        int min = r.integer("jeux.dessine.joueurs-min", d.joueursMin(), 1, ReglagesDessine.JOUEURS_MAX);
        int max = r.integer("jeux.dessine.joueurs-max", d.joueursMax(), 2, ReglagesDessine.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.dessine.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.dessine.carte", "auto");
        CarteDessine carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteDessine.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.dessine.carte doit valoir auto, atelier, cinema ou classe (« "
                        + nomCarte + " ») : auto utilisé");
            }
        }
        Object brut = c.get("jeux.dessine.mots");
        Mots mots = brut == null ? Mots.defaut() : Mots.lire(brut, warn);
        return new ReglagesDessine(r.bool("jeux.dessine.visible", d.visible()), min, max,
                r.integer("jeux.dessine.tours", d.tours(), 0, 5),
                r.integer("jeux.dessine.dessin-secondes", d.dessinSec(), 30, 240),
                r.integer("jeux.dessine.choix-secondes", d.choixSec(), 5, 60),
                r.bool("jeux.dessine.indices", d.indices()),
                r.bool("jeux.dessine.vocal-des-devineurs", d.vocalDevineurs()),
                carte,
                r.bool("jeux.dessine.vote-de-la-carte", d.vote()),
                mots);
    }

    /** Les réglages du Sky Wars ({@code jeux.skywars}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesSkyWars skywars(Reader r, Consumer<String> warn) {
        ReglagesSkyWars d = ReglagesSkyWars.defaut();
        int min = r.integer("jeux.skywars.joueurs-min", d.joueursMin(), 1, ReglagesSkyWars.JOUEURS_MAX);
        int max = r.integer("jeux.skywars.joueurs-max", d.joueursMax(), 2, ReglagesSkyWars.JOUEURS_MAX);
        int parEquipe = r.integer("jeux.skywars.joueurs-par-equipe", d.joueursParEquipe(), 1, 2);
        if (max > ReglagesSkyWars.ILES_MAX * parEquipe) {
            warn.accept("minijeux.yml : jeux.skywars.joueurs-max (" + max + ") : au plus "
                    + ReglagesSkyWars.ILES_MAX * parEquipe + (parEquipe == 1 ? " chacun pour soi (12 îles)"
                    : " par deux (12 îles)") + ", " + ReglagesSkyWars.ILES_MAX * parEquipe + " utilisé");
            max = ReglagesSkyWars.ILES_MAX * parEquipe;
        }
        if (min > max) {
            warn.accept("minijeux.yml : jeux.skywars.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.skywars.carte", "auto");
        CarteSkyWars carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteSkyWars.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.skywars.carte doit valoir auto, archipel, volcans ou glaces (« "
                        + nomCarte + " ») : auto utilisé");
            }
        }
        return new ReglagesSkyWars(r.bool("jeux.skywars.visible", d.visible()), min, max, parEquipe,
                r.integer("jeux.skywars.duree-minutes", d.dureeMaxMin(), 3, 30),
                r.integer("jeux.skywars.remplissage-secondes", d.remplissageSec(), 0, 1800),
                r.integer("jeux.skywars.bordure-secondes", d.bordureSec(), 0, 1800),
                r.integer("jeux.skywars.bordure-duree-secondes", d.bordureDureeSec(), 10, 900),
                carte,
                r.bool("jeux.skywars.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du Cache-cache déguisé ({@code jeux.cachecache}), avec des valeurs sûres et un avertissement. */
    private static ReglagesCacheCache cachecache(Reader r, Consumer<String> warn) {
        ReglagesCacheCache d = ReglagesCacheCache.defaut();
        int min = r.integer("jeux.cachecache.joueurs-min", d.joueursMin(), 1, ReglagesCacheCache.JOUEURS_MAX);
        int max = r.integer("jeux.cachecache.joueurs-max", d.joueursMax(), 2, ReglagesCacheCache.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.cachecache.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.cachecache.carte", "auto");
        CarteCacheCache carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteCacheCache.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.cachecache.carte doit valoir auto, village, manoir ou entrepot (« "
                        + nomCarte + " ») : auto utilisé");
            }
        }
        return new ReglagesCacheCache(r.bool("jeux.cachecache.visible", d.visible()), min, max,
                r.integer("jeux.cachecache.temps-pour-se-cacher-secondes", d.cachetteSec(), 10, 120),
                r.integer("jeux.cachecache.duree-secondes", d.dureeSec(), 60, 900),
                r.integer("jeux.cachecache.deux-chercheurs-a-partir-de", d.deuxChercheursDes(), 3, 17),
                r.integer("jeux.cachecache.secondes-pour-se-figer", d.solideSec(), 1, 10),
                r.integer("jeux.cachecache.coups-pour-trouver", d.coupsPourTrouver(), 1, 10),
                r.bool("jeux.cachecache.epee-en-bois", d.defense()),
                r.integer("jeux.cachecache.bruit-toutes-les-secondes", d.provocationSec(), 0, 120),
                r.bool("jeux.cachecache.trouve-devient-chercheur", d.trouveDevientChercheur()),
                carte,
                r.bool("jeux.cachecache.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du Block Party ({@code jeux.blockparty}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesBlockParty blockparty(Reader r, Consumer<String> warn) {
        ReglagesBlockParty d = ReglagesBlockParty.defaut();
        int min = r.integer("jeux.blockparty.joueurs-min", d.joueursMin(), 1, ReglagesBlockParty.JOUEURS_MAX);
        int max = r.integer("jeux.blockparty.joueurs-max", d.joueursMax(), 2, ReglagesBlockParty.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.blockparty.joueurs-min (" + min + ") est plus grand que joueurs-max ("
                    + max + ") : " + max + " utilisé");
            min = max;
        }
        int debut = r.integer("jeux.blockparty.temps-debut-ms", d.delaiDebutMs(), 1000, 10000);
        int fin = r.integer("jeux.blockparty.temps-fin-ms", d.delaiFinMs(), 500, 10000);
        if (fin > debut) {
            warn.accept("minijeux.yml : jeux.blockparty.temps-fin-ms (" + fin + ") est plus grand que temps-debut-ms ("
                    + debut + ") : " + debut + " utilisé");
            fin = debut;
        }
        int danseMin = r.integer("jeux.blockparty.danse-min-secondes", d.danseMinSec(), 1, 30);
        int danseMax = r.integer("jeux.blockparty.danse-max-secondes", d.danseMaxSec(), 1, 30);
        if (danseMin > danseMax) {
            warn.accept("minijeux.yml : jeux.blockparty.danse-min-secondes (" + danseMin + ") est plus grand que"
                    + " danse-max-secondes (" + danseMax + ") : " + danseMax + " utilisé");
            danseMin = danseMax;
        }
        String nomMusique = r.str("jeux.blockparty.musique", d.musique().id());
        ReglagesBlockParty.Musique musique = ReglagesBlockParty.Musique.lire(nomMusique);
        if (musique == null) {
            warn.accept("minijeux.yml : jeux.blockparty.musique doit valoir notes, disques ou aucune (« " + nomMusique
                    + " ») : notes utilisé");
            musique = d.musique();
        }
        String nomCarte = r.str("jeux.blockparty.carte", "auto");
        CarteBlockParty carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteBlockParty.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.blockparty.carte doit valoir auto, boite, foire ou plage (« "
                        + nomCarte + " ») : auto utilisé");
            }
        }
        return new ReglagesBlockParty(r.bool("jeux.blockparty.visible", d.visible()), min, max,
                r.integer("jeux.blockparty.manches", d.manches(), 3, 60),
                debut, fin, danseMin, danseMax,
                r.bool("jeux.blockparty.bonus", d.bonus()),
                r.integer("jeux.blockparty.bonus-pourcent", d.bonusPourcent(), 0, 100),
                r.integer("jeux.blockparty.bonus-a-partir-de", d.bonusDes(), 1, 60),
                r.bool("jeux.blockparty.terre-cuite", d.terreCuite()),
                musique, carte,
                r.bool("jeux.blockparty.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du Meurtre au QG ({@code jeux.meurtre}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesMeurtre meurtre(Reader r, Consumer<String> warn) {
        ReglagesMeurtre d = ReglagesMeurtre.defaut();
        int min = r.integer("jeux.meurtre.joueurs-min", d.joueursMin(), 1, ReglagesMeurtre.JOUEURS_MAX);
        int max = r.integer("jeux.meurtre.joueurs-max", d.joueursMax(), 2, ReglagesMeurtre.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.meurtre.joueurs-min (" + min + ") est plus grand que joueurs-max (" + max
                    + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.meurtre.carte", "auto");
        CarteMeurtre carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteMeurtre.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.meurtre.carte doit valoir auto, manoir, train ou base (« " + nomCarte
                        + " ») : auto utilisé");
            }
        }
        return new ReglagesMeurtre(r.bool("jeux.meurtre.visible", d.visible()), min, max,
                r.integer("jeux.meurtre.duree-secondes", d.dureeSec(), 60, 1200),
                r.integer("jeux.meurtre.secondes-par-joueur", d.secondesParJoueur(), 0, 60),
                r.integer("jeux.meurtre.armes-apres-secondes", d.armesApresSec(), 0, 60),
                r.integer("jeux.meurtre.or-pour-un-arc", d.orPourArc(), 1, 64),
                r.integer("jeux.meurtre.or-toutes-les-secondes", d.orIntervalleSec(), 1, 60),
                r.bool("jeux.meurtre.lancer-l-epee", d.lancerEpee()),
                r.integer("jeux.meurtre.retour-epee-secondes", d.retourEpeeSec(), 1, 30),
                r.integer("jeux.meurtre.recharge-fleche-secondes", d.rechargeFlecheSec(), 1, 30),
                r.integer("jeux.meurtre.boussole-secondes", d.boussoleSec(), 0, 300),
                r.bool("jeux.meurtre.deux-meurtriers", d.deuxMeurtriers()),
                r.integer("jeux.meurtre.deux-meurtriers-des", d.deuxMeurtriersDes(), 4, ReglagesMeurtre.JOUEURS_MAX),
                carte,
                r.bool("jeux.meurtre.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du TNT Run ({@code jeux.tntrun}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesTntRun tntrun(Reader r, Consumer<String> warn) {
        ReglagesTntRun d = ReglagesTntRun.defaut();
        int min = r.integer("jeux.tntrun.joueurs-min", d.joueursMin(), 1, ReglagesTntRun.JOUEURS_MAX);
        int max = r.integer("jeux.tntrun.joueurs-max", d.joueursMax(), 2, ReglagesTntRun.JOUEURS_MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.tntrun.joueurs-min (" + min + ") est plus grand que joueurs-max (" + max
                    + ") : " + max + " utilisé");
            min = max;
        }
        String nomCarte = r.str("jeux.tntrun.carte", "auto");
        CarteTntRun carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteTntRun.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.tntrun.carte doit valoir auto, qg, mine ou nuages (« " + nomCarte
                        + " ») : auto utilisé");
            }
        }
        return new ReglagesTntRun(r.bool("jeux.tntrun.visible", d.visible()), min, max,
                r.integer("jeux.tntrun.manches", d.manches(), 1, 9),
                r.integer("jeux.tntrun.duree-manche-secondes", d.dureeMancheSec(), 30, 600),
                r.integer("jeux.tntrun.etages", d.etages(), ReglagesTntRun.ETAGES_MIN, ReglagesTntRun.ETAGES_MAX),
                r.integer("jeux.tntrun.delai-chute-ms", d.delaiMs(), 150, 2000),
                r.integer("jeux.tntrun.sol-solide-secondes", d.graceSec(), 0, 10),
                r.integer("jeux.tntrun.doubles-sauts", d.doublesSauts(), 0, 5),
                carte,
                r.bool("jeux.tntrun.vote-de-la-carte", d.vote()));
    }

    /** Les réglages du BedWars ({@code jeux.bedwars}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesBedWars bedwars(Reader r, Consumer<String> warn) {
        ReglagesBedWars d = ReglagesBedWars.defaut();
        int parEquipe = r.integer("jeux.bedwars.joueurs-par-equipe", d.joueursParEquipe(), 1, 4);
        int min = r.integer("jeux.bedwars.joueurs-min", d.joueursMin(), 1, 12);
        int max = r.integer("jeux.bedwars.joueurs-max", d.joueursMax(), 2, 24);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.bedwars.joueurs-min (" + min + ") est plus grand que joueurs-max (" + max
                    + ") : " + max + " utilisé");
            min = max;
        }
        int equipes = r.integer("jeux.bedwars.equipes", d.equipes(), 0, Equipe.MAX);
        String nomCarte = r.str("jeux.bedwars.carte", "auto");
        CarteBedWars carte = null;
        if (!nomCarte.strip().equalsIgnoreCase("auto")) {
            carte = CarteBedWars.lire(nomCarte);
            if (carte == null) {
                warn.accept("minijeux.yml : jeux.bedwars.carte doit valoir auto, qg, camping ou grande (« " + nomCarte
                        + " ») : auto utilisé");
            }
        }
        int grandeDes = r.integer("jeux.bedwars.grande-carte-a-partir-de", d.grandeDes(), 2, 24);
        boolean vote = r.bool("jeux.bedwars.vote-de-la-carte", d.vote());
        if (equipes == 1) {
            warn.accept("minijeux.yml : jeux.bedwars.equipes = 1 : au moins 2 (ou 0 pour automatique) : 0 utilisé");
            equipes = 0;
        }
        int duree = r.integer("jeux.bedwars.duree-max-minutes", d.dureeMaxMin(), 5, 120);
        int lits = r.integer("jeux.bedwars.lits-detruits-apres-minutes", d.litsDetruitsMin(), 0, 120);
        int reap = r.integer("jeux.bedwars.reapparition-secondes", d.reapparitionSec(), 1, 30);
        String amb = r.str("jeux.bedwars.ambiance", d.ambiance().nom());
        ReglagesBedWars.Ambiance a = ReglagesBedWars.Ambiance.lire(amb);
        if (a == null) {
            warn.accept("minijeux.yml : jeux.bedwars.ambiance doit valoir jour, crepuscule ou nuit (« " + amb + " ») : "
                    + d.ambiance().nom() + " utilisé");
            a = d.ambiance();
        }
        return new ReglagesBedWars(r.bool("jeux.bedwars.visible", d.visible()), min, max, parEquipe, equipes, duree, lits,
                reap, a, carte, grandeDes, vote);
    }

    /** Les réglages du Loup-Garou en rond ({@code jeux.loupgarou}), avec des valeurs sûres et un avertissement si besoin. */
    private static ReglagesLoupGarou loupGarou(Reader r, Consumer<String> warn) {
        ReglagesLoupGarou d = ReglagesLoupGarou.defaut();
        int min = r.integer("jeux.loupgarou.joueurs-min", d.joueursMin(), CompositionsRond.MIN, CompositionsRond.MAX);
        int max = r.integer("jeux.loupgarou.joueurs-max", d.joueursMax(), CompositionsRond.MIN, CompositionsRond.MAX);
        if (min > max) {
            warn.accept("minijeux.yml : jeux.loupgarou.joueurs-min (" + min + ") est plus grand que joueurs-max (" + max
                    + ") : " + max + " utilisé");
            min = max;
        }
        String texte = r.str("jeux.loupgarou.mode", "vote");
        fr.leqg.loupgarou.coeur.Mode mode = null;
        if (!texte.strip().equalsIgnoreCase("vote")) {
            mode = fr.leqg.loupgarou.coeur.Mode.parCle(texte);
            if (mode == fr.leqg.loupgarou.coeur.Mode.PERSO) {
                mode = null;
            }
            if (mode == null) {
                warn.accept("minijeux.yml : jeux.loupgarou.mode doit valoir vote, simple, normal ou max (« " + texte
                        + " ») : vote utilisé");
            }
        }
        return new ReglagesLoupGarou(r.bool("jeux.loupgarou.visible", d.visible()), min, max, mode,
                r.integer("jeux.loupgarou.vote-du-mode-secondes", d.choixModeSec(), 10, 60),
                r.integer("jeux.loupgarou.role-secondes", d.roleSec(), 10, 90),
                r.integer("jeux.loupgarou.loups-secondes", d.loupsSec(), 15, 120),
                r.integer("jeux.loupgarou.decision-secondes", d.decisionSec(), 10, 90),
                r.integer("jeux.loupgarou.election-secondes", d.electionSec(), 15, 180),
                r.integer("jeux.loupgarou.debat-secondes", d.debatSec(), 30, 600),
                r.integer("jeux.loupgarou.vote-secondes", d.voteSec(), 15, 180),
                r.integer("jeux.loupgarou.jours-max", d.joursMax(), 3, 30));
    }

    static MiniJeuxSettings from(ConfigurationSection c, Consumer<String> warn) {
        Reader r = new Reader(c, warn);
        MiniJeuxSettings d = defaults();
        ReglagesSpleef ds = d.spleef();
        int spMin = r.integer("jeux.spleef.joueurs-min", ds.joueursMin(), 1, 8);
        int spMax = r.integer("jeux.spleef.joueurs-max", ds.joueursMax(), 2, 8);
        if (spMin > spMax) {
            warn.accept("minijeux.yml : jeux.spleef.joueurs-min (" + spMin + ") est plus grand que joueurs-max (" + spMax
                    + ") : " + spMax + " utilisé");
            spMin = spMax;
        }
        ReglagesSpleef spleef = new ReglagesSpleef(
                r.bool("jeux.spleef.visible", ds.visible()),
                spMin,
                spMax,
                r.integer("jeux.spleef.manches", ds.manches(), 1, 9),
                r.integer("jeux.spleef.duree-manche-secondes", ds.dureeMancheSec(), 30, 600),
                r.integer("jeux.spleef.etages", ds.etages(), 1, 4),
                r.bool("jeux.spleef.boules-de-neige", ds.boulesDeNeige()),
                r.integer("jeux.spleef.blocs-par-boule", ds.blocsParBoule(), 1, 10));
        ReglagesBuildBattle db = d.buildBattle();
        int bbMin = r.integer("jeux.buildbattle.joueurs-min", db.joueursMin(), 1, 8);
        int bbMax = r.integer("jeux.buildbattle.joueurs-max", db.joueursMax(), 2, 8);
        if (bbMin > bbMax) {
            warn.accept("minijeux.yml : jeux.buildbattle.joueurs-min (" + bbMin + ") est plus grand que joueurs-max ("
                    + bbMax + ") : " + bbMax + " utilisé");
            bbMin = bbMax;
        }
        ReglagesBuildBattle buildBattle = new ReglagesBuildBattle(
                r.bool("jeux.buildbattle.visible", db.visible()),
                bbMin,
                bbMax,
                r.integer("jeux.buildbattle.construction-secondes", db.constructionSec(), 60, 1800),
                r.bool("jeux.buildbattle.vote-du-theme", db.voteTheme()),
                r.integer("jeux.buildbattle.vote-du-theme-secondes", db.voteThemeSec(), 5, 60),
                r.integer("jeux.buildbattle.vote-secondes", db.voteSec(), 8, 90),
                r.integer("jeux.buildbattle.entites-max", db.entitesMax(), 0, 60),
                Themes.lire(c.get("jeux.buildbattle.themes"), warn));
        return new MiniJeuxSettings(
                r.bool("ouvert", d.ouvert()),
                r.integer("preparation-secondes", d.preparationSecondes(), 0, 30),
                r.integer("combat-secondes", d.combatSecondes(), 0, 60),
                r.bool("annonce-connexion.actif", d.annonceConnexion()),
                r.str("annonce-connexion.texte", d.annonceTexte()),
                r.bool("annonces-en-survie", d.annoncesSurvie()),
                r.integer("file-attente.delai-secondes", d.fileDelaiSecondes(), 5, 300),
                r.integer("file-attente.delai-complet-secondes", d.fileCompletSecondes(), 3, 120),
                r.integer("partie.compte-a-rebours-secondes", d.attenteSecondes(), 3, 30),
                r.integer("partie.fin-secondes", d.finSecondes(), 3, 30),
                r.bool("jeux.essai.visible", d.essaiVisible()),
                r.integer("jeux.essai.duree-secondes", d.essaiDureeSecondes(), 30, 1800),
                spleef,
                bedwars(r, warn),
                buildBattle,
                loupGarou(r, warn),
                tntrun(r, warn),
                meurtre(r, warn),
                blockparty(r, warn),
                cachecache(r, warn),
                skywars(r, warn),
                dessine(r, c, warn),
                drapeau(r, warn),
                defense(r, warn),
                deathrun(r, warn),
                lemur(r, warn),
                parkour(r, warn),
                manhunt(r, warn));
    }

    /** Lecture tolérante : la valeur lue, ou une valeur sûre avec un avertissement. */
    private record Reader(ConfigurationSection c, Consumer<String> warn) {

        boolean bool(String path, boolean def) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (v instanceof Boolean b) {
                return b;
            }
            warn.accept("minijeux.yml : " + path + " doit valoir true ou false (« " + v + " ») : " + def + " utilisé");
            return def;
        }

        int integer(String path, int def, int min, int max) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (!(v instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue())) {
                warn.accept("minijeux.yml : " + path + " doit être un nombre entier (« " + v + " ») : " + def + " utilisé");
                return def;
            }
            int i = n.intValue();
            if (i < min || i > max) {
                int clamped = Math.max(min, Math.min(max, i));
                warn.accept("minijeux.yml : " + path + " = " + i + " hors limites (" + min + " à " + max + ") : " + clamped
                        + " utilisé");
                return clamped;
            }
            return i;
        }

        String str(String path, String def) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (v instanceof String s) {
                return s;
            }
            warn.accept("minijeux.yml : " + path + " doit être un texte : texte par défaut utilisé");
            return def;
        }
    }
}
