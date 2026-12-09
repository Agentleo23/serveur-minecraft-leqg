package fr.leqg.minijeux;

import fr.leqg.minijeux.jeux.bedwars.ReglagesBedWars;
import fr.leqg.minijeux.jeux.buildbattle.ReglagesBuildBattle;
import fr.leqg.minijeux.jeux.buildbattle.Themes;
import fr.leqg.minijeux.jeux.spleef.ReglagesSpleef;
import fr.leqg.minijeux.monde.DessinSalon;
import org.bukkit.Material;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le minijeux.yml livré, sa lecture tolérante, et le dessin du salon. */
class MondesEtReglagesTest {

    private static YamlConfiguration shipped() throws Exception {
        try (InputStream in = MondesEtReglagesTest.class.getClassLoader().getResourceAsStream("minijeux.yml")) {
            assertNotNull(in, "minijeux.yml doit être dans les ressources");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void leFichierLivreSeLitSansAvertissementEtEgaleLesValeursDuCode() throws Exception {
        List<String> warnings = new ArrayList<>();
        MiniJeuxSettings s = MiniJeuxSettings.from(shipped(), warnings::add);
        assertEquals(List.of(), warnings);
        assertEquals(MiniJeuxSettings.defaults(), s, "les valeurs de secours du code sont celles de minijeux.yml");
        assertTrue(s.ouvert());
        assertEquals(5, s.preparationSecondes());
        assertEquals(10, s.combatSecondes());
        ReglagesSpleef sp = s.spleef();
        assertTrue(sp.visible(), "Spleef est proposé aux joueurs");
        assertEquals(2, sp.joueursMin());
        assertEquals(6, sp.joueursMax());
        assertEquals(3, sp.manches());
        assertEquals(150, sp.dureeMancheSec());
        assertEquals(3, sp.etages());
        assertTrue(sp.boulesDeNeige());
        assertEquals(2, sp.blocsParBoule());
        assertFalse(s.essaiVisible(), "la plateforme d'essai reste cachée");
    }

    @Test
    void reglagesDuSpleefAbimes() {
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.spleef.joueurs-min", 7);
        c.set("jeux.spleef.joueurs-max", 4);
        c.set("jeux.spleef.manches", 0);
        c.set("jeux.spleef.etages", 9);
        c.set("jeux.spleef.duree-manche-secondes", "longtemps");
        c.set("jeux.spleef.boules-de-neige", "non");
        c.set("jeux.spleef.blocs-par-boule", 50);
        List<String> w = new ArrayList<>();
        ReglagesSpleef sp = MiniJeuxSettings.from(c, w::add).spleef();
        assertEquals(4, sp.joueursMin(), "jamais plus que le maximum");
        assertEquals(4, sp.joueursMax());
        assertEquals(1, sp.manches());
        assertEquals(4, sp.etages());
        assertEquals(150, sp.dureeMancheSec());
        assertTrue(sp.boulesDeNeige());
        assertEquals(10, sp.blocsParBoule());
        String all = String.join("\n", w);
        assertTrue(all.contains("minijeux.yml : jeux.spleef.joueurs-min (7) est plus grand que joueurs-max (4) : 4 utilisé"), all);
        assertTrue(all.contains("minijeux.yml : jeux.spleef.manches = 0 hors limites (1 à 9) : 1 utilisé"), all);
        assertTrue(all.contains("minijeux.yml : jeux.spleef.etages = 9 hors limites (1 à 4) : 4 utilisé"), all);
        assertTrue(all.contains("minijeux.yml : jeux.spleef.duree-manche-secondes doit être un nombre entier"), all);
        assertTrue(all.contains("minijeux.yml : jeux.spleef.boules-de-neige doit valoir true ou false (« non ») : true utilisé"), all);
        assertEquals(6, w.size(), all);
        c.set("jeux.spleef.joueurs-min", 1);
        assertEquals(1, MiniJeuxSettings.from(c, x -> { }).spleef().joueursMin(), "1 : on peut s'entraîner seul");
    }

    @Test
    void reglagesDuBedWarsLivresEtAbimes() throws Exception {
        ReglagesBedWars b = MiniJeuxSettings.from(shipped(), x -> { }).bedwars();
        assertEquals(ReglagesBedWars.defaut(), b, "le fichier livré égale les valeurs du code");
        assertTrue(b.visible());
        assertEquals(2, b.joueursMin());
        assertEquals(16, b.joueursMax(), "la grande carte : jusqu'à 16 joueurs");
        assertEquals(1, b.joueursParEquipe());
        assertNull(b.carte(), "carte automatique");
        assertEquals(7, b.grandeDes());
        assertTrue(b.vote() && b.voteOuvert());
        assertEquals(0, b.equipes());
        assertEquals(30, b.dureeMaxMin());
        assertEquals(20, b.litsDetruitsMin());
        assertEquals(5, b.reapparitionSec());
        assertEquals(ReglagesBedWars.Ambiance.CREPUSCULE, b.ambiance());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.bedwars.joueurs-par-equipe", 2);
        c.set("jeux.bedwars.joueurs-max", 20);
        c.set("jeux.bedwars.joueurs-min", 14);
        c.set("jeux.bedwars.equipes", 1);
        c.set("jeux.bedwars.ambiance", "matin");
        c.set("jeux.bedwars.reapparition-secondes", 0);
        c.set("jeux.bedwars.carte", "la plage");
        c.set("jeux.bedwars.grande-carte-a-partir-de", 40);
        List<String> w = new ArrayList<>();
        ReglagesBedWars r = MiniJeuxSettings.from(c, w::add).bedwars();
        String all = String.join("\n", w);
        assertEquals(20, r.joueursMax(), "20 joueurs : des équipes de trois sur la grande carte");
        assertEquals(12, r.joueursMin());
        assertNull(r.carte());
        assertEquals(24, r.grandeDes());
        assertEquals(0, r.equipes());
        assertEquals(ReglagesBedWars.Ambiance.CREPUSCULE, r.ambiance());
        assertEquals(1, r.reapparitionSec());
        assertTrue(all.contains("minijeux.yml : jeux.bedwars.carte doit valoir auto, qg, camping ou grande (« la plage »)"
                + " : auto utilisé"), all);
        assertTrue(all.contains("minijeux.yml : jeux.bedwars.joueurs-min = 14 hors limites (1 à 12) : 12 utilisé"), all);
        assertTrue(all.contains("jeux.bedwars.equipes = 1 : au moins 2 (ou 0 pour automatique) : 0 utilisé"), all);
        assertTrue(all.contains("jeux.bedwars.ambiance doit valoir jour, crepuscule ou nuit (« matin ») : crepuscule utilisé"), all);
        c.set("jeux.bedwars.ambiance", "Crépuscule");
        assertEquals(ReglagesBedWars.Ambiance.CREPUSCULE, MiniJeuxSettings.from(c, x -> { }).bedwars().ambiance());
        c.set("jeux.bedwars.ambiance", "nuit");
        assertEquals(18_000, MiniJeuxSettings.from(c, x -> { }).bedwars().ambiance().heure());
        for (String[] v : new String[][]{{"qg", "QG"}, {"Camping", "CAMPING"}, {"grande", "GRANDE"}, {"Le Festival", "GRANDE"}}) {
            c.set("jeux.bedwars.carte", v[0]);
            ReglagesBedWars x = MiniJeuxSettings.from(c, z -> { }).bedwars();
            assertEquals(v[1], x.carte().name(), v[0]);
            assertFalse(x.voteOuvert(), "carte imposée : pas de vote");
        }
    }

    @Test
    void reglagesDuBuildBattleLivresEtAbimes() throws Exception {
        ReglagesBuildBattle bb = MiniJeuxSettings.from(shipped(), x -> { }).buildBattle();
        assertEquals(ReglagesBuildBattle.defaut(), bb, "minijeux.yml livré = valeurs du code");
        assertTrue(bb.visible(), "Build Battle est proposé aux joueurs");
        assertEquals(2, bb.joueursMin());
        assertEquals(6, bb.joueursMax());
        assertEquals(300, bb.constructionSec(), "cinq minutes pour construire");
        assertTrue(bb.voteTheme());
        assertEquals(12, bb.voteThemeSec());
        assertEquals(20, bb.voteSec());
        assertEquals(20, bb.entitesMax());
        assertEquals(Themes.DEFAUT, bb.themes(), "les thèmes de minijeux.yml sont ceux du code");
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.buildbattle.joueurs-min", 6);
        c.set("jeux.buildbattle.joueurs-max", 3);
        c.set("jeux.buildbattle.construction-secondes", 10);
        c.set("jeux.buildbattle.vote-du-theme", "oui");
        c.set("jeux.buildbattle.vote-secondes", 500);
        c.set("jeux.buildbattle.entites-max", -4);
        c.set("jeux.buildbattle.themes", List.of("Château", "Dragon"));
        List<String> w = new ArrayList<>();
        ReglagesBuildBattle a = MiniJeuxSettings.from(c, w::add).buildBattle();
        assertEquals(3, a.joueursMin(), "jamais plus que le maximum");
        assertEquals(60, a.constructionSec());
        assertTrue(a.voteTheme());
        assertEquals(90, a.voteSec());
        assertEquals(0, a.entitesMax());
        assertEquals(Themes.DEFAUT, a.themes(), "deux thèmes ne suffisent pas");
        String all = String.join("\n", w);
        assertTrue(all.contains("minijeux.yml : jeux.buildbattle.joueurs-min (6) est plus grand que joueurs-max (3) : 3 utilisé"), all);
        assertTrue(all.contains("minijeux.yml : jeux.buildbattle.construction-secondes = 10 hors limites (60 à 1800) : 60 utilisé"), all);
        assertTrue(all.contains("minijeux.yml : jeux.buildbattle.vote-du-theme doit valoir true ou false (« oui ») : true utilisé"), all);
        assertTrue(all.contains("minijeux.yml : jeux.buildbattle.themes : il faut au moins 3 thèmes"), all);
        assertEquals(6, w.size(), all);
        c.set("jeux.buildbattle.joueurs-min", 1);
        c.set("jeux.buildbattle.joueurs-max", 8);
        assertEquals(1, MiniJeuxSettings.from(c, x -> { }).buildBattle().joueursMin(), "1 : on peut s'entraîner seul");
    }

    @Test
    void reglagesDuLoupGarouLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.loupgarou.ReglagesLoupGarou lg = MiniJeuxSettings.from(shipped(), x -> { }).loupGarou();
        assertEquals(fr.leqg.minijeux.jeux.loupgarou.ReglagesLoupGarou.defaut(), lg, "minijeux.yml livré = valeurs du code");
        assertTrue(lg.visible());
        assertEquals(5, lg.joueursMin());
        assertEquals(15, lg.joueursMax());
        assertEquals(null, lg.mode(), "les joueurs votent le mode");
        assertEquals(120, lg.debatSec());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.loupgarou.joueurs-min", 12);
        c.set("jeux.loupgarou.joueurs-max", 8);
        c.set("jeux.loupgarou.mode", "perso");
        c.set("jeux.loupgarou.debat-secondes", 5);
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.loupgarou.ReglagesLoupGarou a = MiniJeuxSettings.from(c, w::add).loupGarou();
        assertEquals(8, a.joueursMin(), "jamais plus que le maximum");
        assertEquals(null, a.mode(), "perso n'existe pas en rond : vote");
        assertEquals(30, a.debatSec());
        String all = String.join("\n", w);
        assertTrue(all.contains("jeux.loupgarou.joueurs-min (12) est plus grand que joueurs-max (8) : 8 utilisé"), all);
        assertTrue(all.contains("jeux.loupgarou.mode doit valoir vote, simple, normal ou max (« perso ») : vote utilisé"), all);
        assertEquals(3, w.size(), all);
        c.set("jeux.loupgarou.mode", "Max");
        assertEquals(fr.leqg.loupgarou.coeur.Mode.MAX, MiniJeuxSettings.from(c, x -> { }).loupGarou().mode());
        c.set("jeux.loupgarou.joueurs-max", 40);
        assertEquals(15, MiniJeuxSettings.from(c, x -> { }).loupGarou().joueursMax(), "15 places autour du feu");
    }

    @Test
    void reglagesDuTntRunLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.tntrun.ReglagesTntRun t = MiniJeuxSettings.from(shipped(), x -> { }).tntrun();
        assertEquals(fr.leqg.minijeux.jeux.tntrun.ReglagesTntRun.defaut(), t, "minijeux.yml livré = valeurs du code");
        assertTrue(t.visible());
        assertEquals(2, t.joueursMin());
        assertEquals(15, t.joueursMax());
        assertEquals(4, t.etages());
        assertEquals(500, t.delaiMs());
        assertEquals(null, t.carte(), "carte automatique");
        assertTrue(t.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.tntrun.joueurs-min", 10);
        c.set("jeux.tntrun.joueurs-max", 4);
        c.set("jeux.tntrun.etages", 9);
        c.set("jeux.tntrun.delai-chute-ms", 10);
        c.set("jeux.tntrun.carte", "volcan");
        c.set("jeux.tntrun.doubles-sauts", "deux");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.tntrun.ReglagesTntRun a = MiniJeuxSettings.from(c, w::add).tntrun();
        assertEquals(4, a.joueursMin(), "jamais plus que le maximum");
        assertEquals(4, a.etages(), "4 étages au plus");
        assertEquals(150, a.delaiMs());
        assertEquals(null, a.carte());
        assertEquals(2, a.doublesSauts());
        String all = String.join("\n", w);
        assertTrue(all.contains("jeux.tntrun.joueurs-min (10) est plus grand que joueurs-max (4) : 4 utilisé"), all);
        assertTrue(all.contains("jeux.tntrun.carte doit valoir auto, qg, mine ou nuages (« volcan ») : auto utilisé"), all);
        assertEquals(5, w.size(), all);
        c.set("jeux.tntrun.carte", "La Mine");
        fr.leqg.minijeux.jeux.tntrun.ReglagesTntRun b = MiniJeuxSettings.from(c, x -> { }).tntrun();
        assertEquals(fr.leqg.minijeux.jeux.tntrun.CarteTntRun.MINE, b.carte());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
        c.set("jeux.tntrun.joueurs-min", 1);
        c.set("jeux.tntrun.joueurs-max", 16);
        assertEquals(1, MiniJeuxSettings.from(c, x -> { }).tntrun().joueursMin(), "1 : on peut s'entraîner seul");
    }

    @Test
    void reglagesDuCacheCacheLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.cachecache.ReglagesCacheCache m = MiniJeuxSettings.from(shipped(), x -> { }).cachecache();
        assertEquals(fr.leqg.minijeux.jeux.cachecache.ReglagesCacheCache.defaut(), m,
                "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(4, m.joueursMin());
        assertEquals(15, m.joueursMax());
        assertEquals(1, m.chercheurs(8));
        assertEquals(2, m.chercheurs(9));
        assertEquals(0, m.chercheurs(1), "seul : une visite");
        assertEquals(null, m.carte(), "carte automatique");
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.cachecache.joueurs-min", 12);
        c.set("jeux.cachecache.joueurs-max", 5);
        c.set("jeux.cachecache.temps-pour-se-cacher-secondes", 2);
        c.set("jeux.cachecache.coups-pour-trouver", 0);
        c.set("jeux.cachecache.carte", "chateau");
        c.set("jeux.cachecache.epee-en-bois", "peut-être");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.cachecache.ReglagesCacheCache a = MiniJeuxSettings.from(c, w::add).cachecache();
        assertEquals(5, a.joueursMin(), "jamais plus que le maximum");
        assertEquals(10, a.cachetteSec());
        assertEquals(1, a.coupsPourTrouver());
        assertEquals(null, a.carte());
        assertTrue(a.defense());
        String all = String.join("\n", w);
        assertTrue(all.contains("jeux.cachecache.joueurs-min (12) est plus grand que joueurs-max (5) : 5 utilisé"), all);
        assertTrue(all.contains("jeux.cachecache.carte doit valoir auto, village, manoir ou entrepot (« chateau »)"), all);
        assertEquals(5, w.size(), all);
        c.set("jeux.cachecache.carte", "manoir");
        fr.leqg.minijeux.jeux.cachecache.ReglagesCacheCache b = MiniJeuxSettings.from(c, x -> { }).cachecache();
        assertEquals(fr.leqg.minijeux.jeux.cachecache.CarteCacheCache.MANOIR, b.carte());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuDessineLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.dessine.ReglagesDessine m = MiniJeuxSettings.from(shipped(), x -> { }).dessine();
        assertEquals(fr.leqg.minijeux.jeux.dessine.ReglagesDessine.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(3, m.joueursMin());
        assertEquals(12, m.joueursMaxEffectif());
        assertEquals(2, m.toursPour(5));
        assertEquals(1, m.toursPour(6));
        assertTrue(m.voteOuvert());
        assertTrue(m.mots().total() >= 300);
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.dessine.joueurs-min", 10);
        c.set("jeux.dessine.joueurs-max", 4);
        c.set("jeux.dessine.dessin-secondes", 5);
        c.set("jeux.dessine.carte", "piscine");
        c.set("jeux.dessine.mots.facile", List.of("chat", "chien", "maison", "arbre", "soleil", "lune", ""));
        c.set("jeux.dessine.mots.moyen", List.of("pomme", "poire"));
        c.set("jeux.dessine.mots.difficile", "pas une liste");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.dessine.ReglagesDessine a = MiniJeuxSettings.from(c, w::add).dessine();
        String all = String.join("\n", w);
        assertEquals(4, a.joueursMin());
        assertEquals(30, a.dessinSec());
        assertEquals(null, a.carte());
        assertEquals(List.of("chat", "chien", "maison", "arbre", "soleil", "lune"),
                a.mots().liste(fr.leqg.minijeux.jeux.dessine.Mots.Difficulte.FACILE));
        assertEquals(fr.leqg.minijeux.jeux.dessine.Mots.MOYENS,
                a.mots().liste(fr.leqg.minijeux.jeux.dessine.Mots.Difficulte.MOYEN));
        assertTrue(all.contains("jeux.dessine.joueurs-min (10) est plus grand que joueurs-max (4)"), all);
        assertTrue(all.contains("jeux.dessine.carte doit valoir auto, atelier, cinema ou classe (« piscine »)"), all);
        assertTrue(all.contains("jeux.dessine.mots.moyen : il faut au moins 6 mots"), all);
        assertTrue(all.contains("jeux.dessine.mots.difficile doit être une liste de mots"), all);
        assertTrue(all.contains("1 mot ignoré"), all);
    }

    @Test
    void reglagesDuDrapeauLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.drapeau.ReglagesDrapeau m = MiniJeuxSettings.from(shipped(), x -> { }).drapeau();
        assertEquals(fr.leqg.minijeux.jeux.drapeau.ReglagesDrapeau.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(2, m.joueursMin());
        assertEquals(16, m.joueursMax());
        assertEquals(3, m.captures());
        assertTrue(m.classes());
        assertTrue(m.voteOuvert());
        assertEquals(12 * 60 + 3 * 60 + 2, m.dureeMaxSec());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.drapeau.joueurs-min", 12);
        c.set("jeux.drapeau.joueurs-max", 6);
        c.set("jeux.drapeau.captures", 50);
        c.set("jeux.drapeau.reapparition-secondes", 10);
        c.set("jeux.drapeau.reapparition-porteur-secondes", 4);
        c.set("jeux.drapeau.carte", "lune");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.drapeau.ReglagesDrapeau a = MiniJeuxSettings.from(c, w::add).drapeau();
        String all = String.join("\n", w);
        assertEquals(6, a.joueursMin());
        assertEquals(10, a.captures());
        assertEquals(10, a.reapparitionPorteurSec());
        assertEquals(null, a.carte());
        assertTrue(all.contains("jeux.drapeau.joueurs-min (12) est plus grand que joueurs-max (6)"), all);
        assertTrue(all.contains("jeux.drapeau.carte doit valoir auto, forts, ville ou canyon (« lune »)"), all);
        assertTrue(all.contains("reapparition-porteur-secondes (4) est plus petit que reapparition-secondes (10)"), all);
        c.set("jeux.drapeau.carte", "Château");
        c.set("jeux.drapeau.classes", false);
        fr.leqg.minijeux.jeux.drapeau.ReglagesDrapeau b = MiniJeuxSettings.from(c, x -> { }).drapeau();
        assertFalse(b.classes());
        c.set("jeux.drapeau.carte", "canyon");
        b = MiniJeuxSettings.from(c, x -> { }).drapeau();
        assertEquals(fr.leqg.minijeux.jeux.drapeau.CarteDrapeau.CANYON, b.carte());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuParkourLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.parkour.ReglagesParkour m = MiniJeuxSettings.from(shipped(), x -> { }).parkour();
        assertEquals(fr.leqg.minijeux.jeux.parkour.ReglagesParkour.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(1, m.joueursMin());
        assertEquals(15, m.joueursMax());
        assertEquals(300, m.tempsParkourSec());
        assertEquals(240, m.tempsDropperSec());
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.parkour.joueurs-min", 9);
        c.set("jeux.parkour.joueurs-max", 5);
        c.set("jeux.parkour.temps-parkour-secondes", 5);
        c.set("jeux.parkour.carte", "lune");
        c.set("jeux.parkour.mode", "course");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.parkour.ReglagesParkour a = MiniJeuxSettings.from(c, w::add).parkour();
        String all = String.join("\n", w);
        assertEquals(5, a.joueursMin());
        assertEquals(60, a.tempsParkourSec());
        assertEquals(null, a.carte());
        assertEquals(null, a.mode());
        assertTrue(all.contains("jeux.parkour.joueurs-min (9) est plus grand que joueurs-max (5)"), all);
        assertTrue(all.contains("jeux.parkour.carte doit valoir auto, toits, jungle, volcan, tour, mine ou ciel (« lune »)"),
                all);
        assertTrue(all.contains("jeux.parkour.mode doit valoir les-deux, parkour ou dropper (« course »)"), all);
        c.set("jeux.parkour.carte", "la chute dans le ciel");
        c.set("jeux.parkour.mode", "dropper");
        c.set("jeux.parkour.autres-caches", true);
        fr.leqg.minijeux.jeux.parkour.ReglagesParkour b = MiniJeuxSettings.from(c, x -> { }).parkour();
        assertEquals(fr.leqg.minijeux.jeux.parkour.CarteParkour.CIEL, b.carte());
        assertEquals(fr.leqg.minijeux.jeux.parkour.Mode.DROPPER, b.mode());
        assertTrue(b.caches());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuManhuntLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.manhunt.ReglagesManhunt m = MiniJeuxSettings.from(shipped(), x -> { }).manhunt();
        assertEquals(fr.leqg.minijeux.jeux.manhunt.ReglagesManhunt.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(2, m.joueursMin());
        assertEquals(15, m.joueursMax());
        assertEquals(25, m.avanceSec());
        assertEquals(90, m.tempsLimiteMin());
        assertEquals(1, m.partiesMax());
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.manhunt.joueurs-min", 9);
        c.set("jeux.manhunt.joueurs-max", 5);
        c.set("jeux.manhunt.carte", "lune");
        c.set("jeux.manhunt.difficulte", "infernale");
        c.set("jeux.manhunt.coureurs", "beaucoup");
        c.set("jeux.manhunt.avance-secondes", 999);
        c.set("jeux.manhunt.temps-limite-minutes", 1);
        c.set("jeux.manhunt.parties-en-meme-temps", 9);
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.manhunt.ReglagesManhunt a = MiniJeuxSettings.from(c, w::add).manhunt();
        String all = String.join("\n", w);
        assertEquals(5, a.joueursMin());
        assertEquals(null, a.carte());
        assertEquals(org.bukkit.Difficulty.NORMAL, a.difficulte());
        assertEquals(0, a.coureurs());
        assertEquals(120, a.avanceSec());
        assertEquals(10, a.tempsLimiteMin());
        assertEquals(3, a.partiesMax());
        assertTrue(all.contains("jeux.manhunt.joueurs-min (9) est plus grand que joueurs-max (5)"), all);
        assertTrue(all.contains("jeux.manhunt.carte doit valoir auto, plaines, foret, montagnes, nord ou desert (« lune »)"),
                all);
        assertTrue(all.contains("jeux.manhunt.difficulte doit valoir facile, normale ou difficile (« infernale »)"), all);
        assertTrue(all.contains("jeux.manhunt.coureurs doit valoir auto ou un nombre de 1 à 5 (« beaucoup »)"), all);
        c.set("jeux.manhunt.carte", "Forêt");
        c.set("jeux.manhunt.difficulte", "difficile");
        c.set("jeux.manhunt.coureurs", 2);
        fr.leqg.minijeux.jeux.manhunt.ReglagesManhunt b = MiniJeuxSettings.from(c, x -> { }).manhunt();
        assertEquals(fr.leqg.minijeux.jeux.manhunt.CarteManhunt.FORET, b.carte());
        assertEquals(org.bukkit.Difficulty.HARD, b.difficulte());
        assertEquals(2, b.coureurs());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuMurLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.lemur.ReglagesLeMur m = MiniJeuxSettings.from(shipped(), x -> { }).lemur();
        assertEquals(fr.leqg.minijeux.jeux.lemur.ReglagesLeMur.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(2, m.joueursMin());
        assertEquals(15, m.joueursMax());
        assertEquals(20, m.vagues());
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.lemur.joueurs-min", 9);
        c.set("jeux.lemur.joueurs-max", 5);
        c.set("jeux.lemur.vitesse-pourcent", 9999);
        c.set("jeux.lemur.vagues", 1);
        c.set("jeux.lemur.carte", "lune");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.lemur.ReglagesLeMur a = MiniJeuxSettings.from(c, w::add).lemur();
        String all = String.join("\n", w);
        assertEquals(5, a.joueursMin());
        assertEquals(3, a.vagues());
        assertEquals(2 * fr.leqg.minijeux.jeux.lemur.ReglagesLeMur.defaut().vitesseDepart(), a.vitesseDepart(), 1e-9);
        assertEquals(null, a.carte());
        assertTrue(all.contains("jeux.lemur.joueurs-min (9) est plus grand que joueurs-max (5)"), all);
        assertTrue(all.contains("jeux.lemur.carte doit valoir auto, studio, docks ou temple (« lune »)"), all);
        c.set("jeux.lemur.carte", "le quai des docks");
        c.set("jeux.lemur.se-pousser", false);
        c.set("jeux.lemur.poussee-pourcent", 50);
        fr.leqg.minijeux.jeux.lemur.ReglagesLeMur b = MiniJeuxSettings.from(c, x -> { }).lemur();
        assertEquals(fr.leqg.minijeux.jeux.lemur.CarteLeMur.DOCKS, b.carte());
        assertFalse(b.coups());
        assertEquals(0.5, b.force(), 1e-9);
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuDeathRunLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.deathrun.ReglagesDeathRun m = MiniJeuxSettings.from(shipped(), x -> { }).deathrun();
        assertEquals(fr.leqg.minijeux.jeux.deathrun.ReglagesDeathRun.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(2, m.joueursMin());
        assertEquals(12, m.joueursMax());
        assertEquals(300, m.dureeMancheSec());
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.deathrun.joueurs-min", 9);
        c.set("jeux.deathrun.joueurs-max", 5);
        c.set("jeux.deathrun.recharge-pourcent", 9999);
        c.set("jeux.deathrun.manches", 0);
        c.set("jeux.deathrun.carte", "lune");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.deathrun.ReglagesDeathRun a = MiniJeuxSettings.from(c, w::add).deathrun();
        String all = String.join("\n", w);
        assertEquals(5, a.joueursMin());
        assertEquals(300, a.rechargePourcent());
        assertEquals(1, a.manches());
        assertEquals(null, a.carte());
        assertTrue(all.contains("jeux.deathrun.joueurs-min (9) est plus grand que joueurs-max (5)"), all);
        assertTrue(all.contains("jeux.deathrun.carte doit valoir auto, temple, usine ou glace (« lune »)"), all);
        c.set("jeux.deathrun.carte", "l'usine");
        c.set("jeux.deathrun.chasse", false);
        fr.leqg.minijeux.jeux.deathrun.ReglagesDeathRun b = MiniJeuxSettings.from(c, x -> { }).deathrun();
        assertEquals(fr.leqg.minijeux.jeux.deathrun.CarteDeathRun.USINE, b.carte());
        assertFalse(b.chasse());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDeLaDefenseLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.defense.ReglagesDefense m = MiniJeuxSettings.from(shipped(), x -> { }).defense();
        assertEquals(fr.leqg.minijeux.jeux.defense.ReglagesDefense.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(1, m.joueursMin());
        assertEquals(8, m.joueursMax());
        assertEquals(15, m.vagues());
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.defense.joueurs-min", 6);
        c.set("jeux.defense.joueurs-max", 3);
        c.set("jeux.defense.vagues", 999);
        c.set("jeux.defense.difficulte", "infernale");
        c.set("jeux.defense.carte", "lune");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.defense.ReglagesDefense a = MiniJeuxSettings.from(c, w::add).defense();
        String all = String.join("\n", w);
        assertEquals(3, a.joueursMin());
        assertEquals(fr.leqg.minijeux.jeux.defense.ReglagesDefense.VAGUES_MAX, a.vagues());
        assertEquals(fr.leqg.minijeux.jeux.defense.ReglagesDefense.Difficulte.NORMALE, a.difficulte());
        assertEquals(null, a.carte());
        assertTrue(all.contains("jeux.defense.joueurs-min (6) est plus grand que joueurs-max (3)"), all);
        assertTrue(all.contains("jeux.defense.carte doit valoir auto, qg, village ou base (« lune »)"), all);
        assertTrue(all.contains("jeux.defense.difficulte doit valoir facile, normale ou difficile (« infernale »)"), all);
        c.set("jeux.defense.vagues", 0);
        c.set("jeux.defense.difficulte", "Difficile");
        c.set("jeux.defense.carte", "village");
        fr.leqg.minijeux.jeux.defense.ReglagesDefense b = MiniJeuxSettings.from(c, x -> { }).defense();
        assertTrue(b.sansFin());
        assertEquals(fr.leqg.minijeux.jeux.defense.ReglagesDefense.Difficulte.DIFFICILE, b.difficulte());
        assertEquals(fr.leqg.minijeux.jeux.defense.CarteDefense.VILLAGE, b.carte());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuSkyWarsLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.skywars.ReglagesSkyWars m = MiniJeuxSettings.from(shipped(), x -> { }).skywars();
        assertEquals(fr.leqg.minijeux.jeux.skywars.ReglagesSkyWars.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(2, m.joueursMin());
        assertEquals(12, m.joueursMaxEffectif());
        assertFalse(m.parDeux());
        assertEquals(null, m.carte(), "carte automatique");
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.skywars.joueurs-min", 10);
        c.set("jeux.skywars.joueurs-max", 20);
        c.set("jeux.skywars.remplissage-secondes", -5);
        c.set("jeux.skywars.carte", "lune");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.skywars.ReglagesSkyWars a = MiniJeuxSettings.from(c, w::add).skywars();
        String all = String.join("\n", w);
        assertEquals(12, a.joueursMax(), "12 îles : 12 joueurs seuls au plus");
        assertEquals(10, a.joueursMin());
        assertEquals(0, a.remplissageSec());
        assertEquals(null, a.carte());
        assertTrue(all.contains("jeux.skywars.joueurs-max (20) : au plus 12 chacun pour soi (12 îles), 12 utilisé"), all);
        assertTrue(all.contains("jeux.skywars.carte doit valoir auto, archipel, volcans ou glaces (« lune »)"), all);
        assertEquals(3, w.size(), all);
        c.set("jeux.skywars.joueurs-par-equipe", 2);
        c.set("jeux.skywars.joueurs-min", 30);
        c.set("jeux.skywars.carte", "volcans");
        w.clear();
        fr.leqg.minijeux.jeux.skywars.ReglagesSkyWars b = MiniJeuxSettings.from(c, w::add).skywars();
        assertTrue(b.parDeux());
        assertEquals(20, b.joueursMaxEffectif(), "par deux : 20 joueurs possibles");
        assertEquals(20, b.joueursMin(), "jamais plus que le maximum");
        assertEquals(fr.leqg.minijeux.jeux.skywars.CarteSkyWars.VOLCANS, b.carte());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuBlockPartyLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.blockparty.ReglagesBlockParty m = MiniJeuxSettings.from(shipped(), x -> { }).blockparty();
        assertEquals(fr.leqg.minijeux.jeux.blockparty.ReglagesBlockParty.defaut(), m,
                "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(2, m.joueursMin());
        assertEquals(25, m.manches());
        assertEquals(null, m.carte(), "carte automatique");
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.blockparty.joueurs-min", 12);
        c.set("jeux.blockparty.joueurs-max", 5);
        c.set("jeux.blockparty.temps-debut-ms", 2000);
        c.set("jeux.blockparty.temps-fin-ms", 3000);
        c.set("jeux.blockparty.musique", "jazz");
        c.set("jeux.blockparty.carte", "volcan");
        c.set("jeux.blockparty.bonus", "peut-être");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.blockparty.ReglagesBlockParty a = MiniJeuxSettings.from(c, w::add).blockparty();
        assertEquals(5, a.joueursMin(), "jamais plus que le maximum");
        assertEquals(2000, a.delaiFinMs());
        assertEquals(fr.leqg.minijeux.jeux.blockparty.ReglagesBlockParty.Musique.NOTES, a.musique());
        assertEquals(null, a.carte());
        assertTrue(a.bonus());
        String all = String.join("\n", w);
        assertTrue(all.contains("jeux.blockparty.joueurs-min (12) est plus grand que joueurs-max (5) : 5 utilisé"), all);
        assertTrue(all.contains("jeux.blockparty.temps-fin-ms (3000) est plus grand que temps-debut-ms (2000)"), all);
        assertTrue(all.contains("jeux.blockparty.musique doit valoir notes, disques ou aucune (« jazz »)"), all);
        assertTrue(all.contains("jeux.blockparty.carte doit valoir auto, boite, foire ou plage (« volcan »)"), all);
        assertEquals(5, w.size(), all);
        c.set("jeux.blockparty.carte", "La Plage au coucher du soleil");
        c.set("jeux.blockparty.musique", "disques");
        fr.leqg.minijeux.jeux.blockparty.ReglagesBlockParty b = MiniJeuxSettings.from(c, x -> { }).blockparty();
        assertEquals(fr.leqg.minijeux.jeux.blockparty.CarteBlockParty.PLAGE, b.carte());
        assertEquals(fr.leqg.minijeux.jeux.blockparty.ReglagesBlockParty.Musique.DISQUES, b.musique());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void reglagesDuMeurtreLivresEtAbimes() throws Exception {
        fr.leqg.minijeux.jeux.meurtre.ReglagesMeurtre m = MiniJeuxSettings.from(shipped(), x -> { }).meurtre();
        assertEquals(fr.leqg.minijeux.jeux.meurtre.ReglagesMeurtre.defaut(), m, "minijeux.yml livré = valeurs du code");
        assertTrue(m.visible());
        assertEquals(3, m.joueursMin());
        assertEquals(15, m.joueursMax());
        assertEquals(10, m.orPourArc());
        assertFalse(m.deuxMeurtriers());
        assertEquals(null, m.carte(), "carte automatique");
        assertTrue(m.voteOuvert());
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("jeux.meurtre.joueurs-min", 12);
        c.set("jeux.meurtre.joueurs-max", 5);
        c.set("jeux.meurtre.or-pour-un-arc", 0);
        c.set("jeux.meurtre.carte", "volcan");
        c.set("jeux.meurtre.lancer-l-epee", "peut-être");
        List<String> w = new ArrayList<>();
        fr.leqg.minijeux.jeux.meurtre.ReglagesMeurtre a = MiniJeuxSettings.from(c, w::add).meurtre();
        assertEquals(5, a.joueursMin(), "jamais plus que le maximum");
        assertEquals(1, a.orPourArc());
        assertEquals(null, a.carte());
        assertTrue(a.lancerEpee());
        String all = String.join("\n", w);
        assertTrue(all.contains("jeux.meurtre.joueurs-min (12) est plus grand que joueurs-max (5) : 5 utilisé"), all);
        assertTrue(all.contains("jeux.meurtre.carte doit valoir auto, manoir, train ou base (« volcan ») : auto utilisé"),
                all);
        assertEquals(4, w.size(), all);
        c.set("jeux.meurtre.carte", "Le Train de nuit");
        fr.leqg.minijeux.jeux.meurtre.ReglagesMeurtre b = MiniJeuxSettings.from(c, x -> { }).meurtre();
        assertEquals(fr.leqg.minijeux.jeux.meurtre.CarteMeurtre.TRAIN, b.carte());
        assertFalse(b.voteOuvert(), "carte imposée : pas de vote");
    }

    @Test
    void valeursAbimees() {
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("ouvert", "oui");
        c.set("preparation-secondes", 120);
        c.set("combat-secondes", 2.5);
        c.set("annonce-connexion.texte", 42);
        List<String> w = new ArrayList<>();
        MiniJeuxSettings s = MiniJeuxSettings.from(c, w::add);
        assertTrue(s.ouvert());
        assertEquals(30, s.preparationSecondes());
        assertEquals(10, s.combatSecondes());
        assertEquals(MiniJeuxSettings.DEF_ANNONCE, s.annonceTexte());
        String all = String.join("\n", w);
        assertTrue(all.contains("minijeux.yml : ouvert doit valoir true ou false (« oui ») : true utilisé"), all);
        assertTrue(all.contains("minijeux.yml : preparation-secondes = 120 hors limites (0 à 30) : 30 utilisé"), all);
        assertTrue(all.contains("minijeux.yml : combat-secondes doit être un nombre entier (« 2.5 ») : 10 utilisé"), all);
        assertTrue(all.contains("minijeux.yml : annonce-connexion.texte doit être un texte"), all);
        assertEquals(4, w.size());
    }

    @Test
    void dessinDuSalon() {
        DessinSalon d = new DessinSalon();
        assertEquals(Material.SEA_LANTERN, d.bloc(0, DessinSalon.SOL, 0), "l'arrivée");
        assertEquals(Material.LIGHT_BLUE_CONCRETE, d.bloc(DessinSalon.RAYON, DessinSalon.SOL, 3), "le bord");
        assertEquals(Material.BARRIER, d.bloc(-DessinSalon.RAYON, DessinSalon.SOL + 1, 0), "le mur invisible");
        assertNull(d.bloc(0, DessinSalon.SOL + 1, 0), "on tient debout à l'arrivée");
        assertNull(d.bloc(0, DessinSalon.SOL + 2, 0));
        assertNull(d.bloc(DessinSalon.RAYON + 1, DessinSalon.SOL, 0), "du vide autour");
        // un sol plein partout sur la plateforme, rien au-dessus à l'intérieur
        for (int x = -DessinSalon.RAYON; x <= DessinSalon.RAYON; x++) {
            for (int z = -DessinSalon.RAYON; z <= DessinSalon.RAYON; z++) {
                assertNotNull(d.bloc(x, DessinSalon.SOL, z), x + "," + z);
                assertEquals(Material.SMOOTH_STONE, d.bloc(x, DessinSalon.SOL - 1, z));
                boolean edge = Math.abs(x) == DessinSalon.RAYON || Math.abs(z) == DessinSalon.RAYON;
                if (!edge) {
                    for (int y = DessinSalon.SOL + 1; y <= DessinSalon.SOL + 3; y++) {
                        assertNull(d.bloc(x, y, z));
                    }
                }
            }
        }
    }
}
