package fr.leqg.social;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le chat.yml livré : se charge sans avertissement, et sa liste par défaut est pertinente sans faux positifs. */
class DefaultChatConfigTest {

    private static ChatSettings settings;
    private static InsultFilter filter;
    private static final List<String> warnings = new ArrayList<>();

    @BeforeAll
    static void load() throws Exception {
        try (InputStream in = DefaultChatConfigTest.class.getResourceAsStream("/chat.yml")) {
            assertNotNull(in, "chat.yml introuvable dans les ressources");
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            settings = ChatSettings.from(yml, warnings::add);
        }
        filter = InsultFilter.of(settings.filter().words(), settings.filter().allowed());
    }

    @Test
    void chargementSansAvertissement() {
        assertEquals(List.of(), warnings);
        assertTrue(settings.proximity().enabled());
        assertEquals(48.0, settings.proximity().radius());
        assertEquals("!", settings.proximity().globalPrefix());
        assertEquals(ChatSettings.FilterAction.CENSURER, settings.filter().action());
        assertEquals("***", settings.filter().replacement());
        assertTrue(settings.filter().words().size() > 50, "liste d'insultes trop courte");
        assertEquals(List.of(), filter.invalidEntries());
        assertTrue(settings.commands().direct().containsAll(List.of("msg", "tell", "w")));
        assertTrue(settings.commands().team().containsAll(List.of("teammsg", "tm")));
        assertTrue(settings.commands().pub().contains("me"));
        assertEquals(2, settings.transparency().lines().size());
        assertTrue(settings.join().enabled());
        assertEquals(40, settings.spy().indicatorTicks());
    }

    /** Règlement : le vocal n'est jamais enregistré, le chat écrit reste dans le journal (texte livré = texte de secours). */
    @Test
    void transparenceFideleAuReglement() {
        String first = settings.transparency().lines().getFirst();
        assertTrue(first.contains("Le vocal n’est jamais enregistré"), first);
        assertTrue(first.contains("le chat écrit reste dans le journal du serveur"), first);
        assertFalse(first.toLowerCase(java.util.Locale.ROOT).contains("rien n’est enregistré"), "promesse fausse : le chat est journalisé");
        assertEquals(ChatSettings.DEF_TRANSPARENCY, settings.transparency().lines(), "texte de secours différent du chat.yml livré");
    }

    @Test
    void pasDeFauxPositifsDansUnChatOrdinaire() {
        List<String> normal = List.of(
                "salut tout le monde, quelqu'un a du fer ?",
                "je suis contre l'idée de miner la nuit",
                "bon conseil : pose des torches partout",
                "le bascon est dans le coffre",
                "on s'est attardé à la mine, désolé",
                "j'ai cassé la pédale de mon vélo",
                "passe-moi la tapette à mouches",
                "c'est la bamboula ce soir au Sanctuaire !",
                "les Mongols avaient de super chevaux",
                "attention au cône de lave",
                "j'ai posé des cônes de signalisation",
                "le fleuve Niger est immense",
                "il me faut un fagot de bois",
                "putain j'ai perdu tout mon stuff",
                "merde, un creeper !",
                "quel bordel ce coffre",
                "il faut savoir déconner un peu",
                "la connexion est lente ce soir",
                "je connais la recette du gâteau",
                "le compte est bon",
                "le député a parlé, il est très réputé",
                "j'ai mis ma salopette",
                "c'est abrutissant de miner",
                "on va enfouir le coffre",
                "PDG de la mine de diamants",
                "j'ai 100 diamants et 64 blocs, x=120 y=64 z=-300",
                "mdr ptdr lol",
                "la salle du trône est finie",
                "on fait une salle noire pour les champignons ?",
                "des concombres et un conifère",
                "un pédiatre et un pédestre",
                "c'est triste",
                "cherche sur google",
                "la négociation avec Orvin",
                "le garçon de la ferme",
                "il a acheté du bitcoin",
                "le Nigeria",
                "une sale nuit de Brume",
                "le noir de la nuit",
                "fils de pub",
                "Contre-attaque !",
                "Bacon et oeufs",
                "on a un bon flacon de potion",
                "va chercher l'icône",
                "concon ce creeper",
                "la chienne de la ferme a eu des petits",
                "bravo, t'es trop fort !");
        for (String line : normal) {
            InsultFilter.Result r = filter.check(line);
            assertFalse(r.found(), () -> "faux positif : « " + line + " » → " + r.entries());
        }
    }

    @Test
    void insultesCourantesReconnues() {
        List<String> insults = List.of(
                "t'es qu'un connard", "CONNASSE", "sale pute", "fdp", "f.d.p", "fils de pute", "fils-de-pute",
                "nique ta mère", "NTM", "enculé", "va te faire enculer", "va te faire foutre", "pd", "PéDé",
                "sale arabe", "gros con", "espèce de conne", "c o n n a r d", "s4l0p3", "b4t4rd", "bâtarde",
                "triso", "gogol", "ferme ta gueule", "ftg", "nigger", "faggot", "enfoiré", "enfoirée",
                "pouffiasse", "poufiasse", "connards", "salooooope", "ta gueule", "abruti", "bouffon",
                "nique ta race", "niquetamère", "tafiole", "youpin", "bougnoule", "nègre", "trou du cul",
                "sac à merde", "salaud", "motherfucker", "fuck you", "bitch", "cassos", "boloss");
        for (String line : insults) {
            assertTrue(filter.check(line).found(), () -> "non reconnu : « " + line + " »");
        }
    }

    @Test
    void censureLisible() {
        assertEquals("t'es qu'un *** !", filter.censor("t'es qu'un connard !", settings.filter().replacement()));
        // les gros mots du quotidien ne sont pas filtrés (choix documenté dans chat.yml)
        assertEquals("putain de bordel de lag", filter.censor("putain de bordel de lag", "***"));
        assertEquals("allez, *** les creepers", filter.censor("allez, nique ta mère les creepers", "***"));
        assertEquals("c'est *** ce truc", filter.censor("c'est con ce truc", "***"));
    }
}
