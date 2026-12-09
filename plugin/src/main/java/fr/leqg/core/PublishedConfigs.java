package fr.leqg.core;

import java.util.Map;
import java.util.Set;

/**
 * Empreintes SHA-256 des fichiers de configuration livrés par les packs serveur déjà publiés : d'abord ceux d'AVANT
 * le suivi des mises à jour ({@link ConfigUpdates}), le LEQG.jar de dist/leqg-server-pack.zip aux commits 9902e76,
 * b27d84b, 83a521b et 30462ac, puis ceux de la 2.0.0 (« LEQG — Survie », pack du commit aef9b1f), de la 2.0.1
 * (pack du commit 4112350), de la 2.1.0 (pack 309d2e9), de la 2.2.0 (pack 57a5f75) et de la 2.4.0 (pack ac45ea8) pour les fichiers qu'une
 * version suivante a changés (indiqué en commentaire : le premier pack où apparaît chaque version).
 *
 * <p>Un fichier sans suivi identique, octet pour octet, à l'une de ces versions n'a jamais été modifié par l'admin :
 * il peut être remplacé sans rien perdre (une copie est gardée dans anciens/). Les fichiers créés depuis le suivi
 * l'ont normalement ({@value ConfigUpdates#RECORD_FILE}) : les versions 2.0.0 sont là en secours, pour un serveur
 * qui aurait perdu son fichier de suivi (sans elles, un voix.yml de la 2.0.1 jamais touché resterait tel quel, avec
 * un avertissement). Seuls restent les fichiers que le plugin livre encore : ceux de « La Brume » (brume.yml,
 * chapitres.yml, pnj.yml…) ne sont plus lus, donc plus jamais comparés ni remplacés (ils restent tels quels dans
 * plugins/LEQG).</p>
 *
 * <p>moderation.yml (2.4.1) n'a encore jamais changé depuis sa première version publiée : il n'a pas d'entrée ici (le
 * fichier de suivi suffit). discord.yml de la 2.5.0 (pack f905751) a changé en 2.5.1 (liaison, stats). config.yml change en 2.5.3 (nouveau pack de
 * ressources : radio rouge de la meute) et en 2.13.2 (mise à jour automatique, section « maj »).</p>
 */
final class PublishedConfigs {

    private PublishedConfigs() {
    }

    static final Map<String, Set<String>> HASHES = Map.ofEntries(
            Map.entry("chat.yml", Set.of(
                    "47e6e2929c38fc1835a4f28b5b9cf3f9c996d5b02955829e05d1ca9f3ebdf29a", // b27d84b
                    "eb0a9ac7bef4b0bfb8220cc1c406314bd556b90feefb231234027c119d218653", // 83a521b
                    "a4c87d318570f3c787cd92ec88a2802e4b5431310a900670bff56832d0b5f98c" // 30462ac
            )),
            Map.entry("discord.yml", Set.of(
                    // 2.5.0 : logs seulement (la 2.5.1 ajoute liaison.duree-code et stats)
                    "71e9fa611f5c71e07e15f96454e601de5ed8449211d6b575283ddc400c317dab" // f905751 (2.5.0)
            )),
            Map.entry("config.yml", Set.of(
                    "82b90db7f015e488c1f5955523df11245d5dd08b48df38921d7cc6dc6f692cea", // 9902e76
                    "850a5c18343e4f2c9fcdd6724a63d40c6a65e6edd28f7ed7df2a295e0a4618eb", // b27d84b
                    "474648be07aa7a3843204ea68852cee3facf98af1ed0c11e7ed9a3487938f0ed", // 30462ac
                    // 2.0.0 et 2.0.1 (la 2.1.0 ajoute le pack de ressources du talkie-walkie en 3D
                    // et la section « redemarrage » du redémarrage programmé)
                    "3c2f686a2ac71d8dc1c19edd1ae55124aec5cb14e8a805083918ea7c6102c76d", // aef9b1f (2.0.0), 4112350 (2.0.1)
                    // 2.1.0 à 2.4.0 : redemarrage.fin: arret (la 2.4.1 passe à « redemarrage » : Minestrator relance tout
                    // seul un serveur arrêté par le plugin)
                    "6f4278d8d0c9f2096f82fc3d9f2c7ec419a07b9438c16f2b2a3d74d39b083554", // 309d2e9 (2.1.0) ... ac45ea8 (2.4.0)
                    // 2.4.1 à 2.5.2 : pack de ressources 746bfa95780a (la 2.5.3 annonce le pack 7322700884e6, qui ajoute
                    // la radio rouge de la meute du Loup-Garou)
                    "42638c1a7171e67e480c0f04fa94368e285171ed20278ba5d90d6d565e6624d1", // 12570bf (2.4.1) ... 15bf89a (2.5.2)
                    // 2.5.3 à 2.13.1 : pack de ressources 7322700884e6 (la 2.13.2 ajoute la section « maj » : mise à jour
                    // automatique de LEQG)
                    "772b8ead2e46de452bd3e5caa757ef9a766379e784c19c236b3e3f6a8b59bc4b" // cd2dd72 (2.5.3) ... b9d220d (2.13.1)
            )),
            // 2.0.0 : accueil « recette à l'établi » (la 2.0.1 donne la nouvelle recette du talkie-walkie)
            Map.entry("survie.yml", Set.of(
                    "f97f54993dcd247ea36d8c2b2eafbb0ba230a6771d4c5c638dd4e2d2e31b9962", // aef9b1f (2.0.0)
                    // 2.0.1 : recette du talkie-walkie (la 2.1.0 parle du pack de ressources dans l'accueil)
                    "afe127a55ba124aba6dbd2eb69b6276a4e2cb4582aa012db4c5c7f286ca76d71" // 4112350 (2.0.1)
            )),
            // 2.2.0 et 2.2.1 : le salon, le Spleef et le jeu d'essai (la 2.3.0 ajoute le BedWars et le Build Battle)
            Map.entry("minijeux.yml", Set.of(
                    "3d45b9dce93f7eb419996c4b1aad6fb198ad518a614436e3262ab552504abee3", // 57a5f75 (2.2.0), ee83abf (2.2.1)
                    // 2.3.0 à 2.4.0 : BedWars sur la seule carte « QG », 6 joueurs au plus (la 2.4.1 ajoute les cartes
                    // Camping et Festival, le choix et le vote de la carte, et passe à 16 joueurs au plus)
                    "94da2e7ef2a7c84e282e21f65f9bb6f7d1527e103e545c6dd75798ab859696c0", // 7d61e75 (2.3.0), 0006df6 (2.3.1), ac45ea8 (2.4.0)
                    // 2.4.1 à 2.5.3 : trois cartes de BedWars (la 2.6.0 ajoute le Loup-Garou en rond, jeux.loupgarou)
                    "6330750ae605fdd51273a24d7877795a667fd9ea6e6fde3260aea9957e5818db", // 12570bf (2.4.1) ... cd2dd72 (2.5.3)
                    // 2.6.0 : Loup-Garou en rond (la 2.7.0 ajoute le TNT Run, jeux.tntrun)
                    "db7ebe55d8eee07146bcd9df6a03e9cb8a7bfcf45f5168af0437414ae60e0029", // 3d6aa2b (2.6.0)
                    // 2.7.0 : TNT Run (la 2.8.0 ajoute le Meurtre au QG, jeux.meurtre)
                    "129e3817f6e1433fb68f22f2899c237d9e32eb7f54daa9249d9b34e86f879c09", // 56fe3c6 (2.7.0)
                    // 2.8.0 : Meurtre au QG (la 2.9.0 ajoute le Block Party, jeux.blockparty)
                    "80043f9eb79460fa35eceab42c4c8cea23f342ead7a62089f07b86fded4d405a", // 63c229e (2.8.0)
                    // 2.9.0 : Block Party (la 2.10.0 ajoute le Cache-cache, jeux.cachecache)
                    "99434a1de8d53e7120cb8f98676b1b00110248a38320c1dff29c7af8cfd6aeb2", // 885b509 (2.9.0)
                    // 2.10.0 : Cache-cache déguisé (la 2.11.0 ajoute le Sky Wars, jeux.skywars)
                    "1794fc33d1e4aba780a4f28d81217e12e2ab9d72fd986b8733155a0a0585f22a", // cf40c3b (2.10.0)
                    // 2.11.0 : Sky Wars (la 2.12.0 ajoute le Dessine et devine, jeux.dessine)
                    "80dae0b9f6a52e0f1e578ce246a8cffeeaac214e52a78a13fdf3c29b58083950", // 8764d4f (2.11.0)
                    // 2.12.0 : Dessine et devine (la 2.13.0 ajoute la Capture du drapeau, jeux.drapeau)
                    "4bfb01aa34df1f818c0e14523b980ef84ef127e2a9ddbe71ac0603159a691fdf", // 7eb8ea6 (2.12.0)
                    // 2.13.0 à 2.13.2 : Capture du drapeau (la 2.14.0 ajoute la Défense du QG, jeux.defense)
                    "1cad4e7f6bcd7935166e76a979af9a8275d4d7a209806a60390128a4d51e73f2", // 523ab2a (2.13.0 à 2.13.2)
                    // 2.14.0 : Défense du QG (la 2.15.0 ajoute le Death Run, jeux.deathrun)
                    "a5c6b751a266f37c4b8ff289828ff011de57d4fa28491d5d441ab9805320234e", // 2.14.0
                    // 2.15.0 : Death Run (la 2.16.0 ajoute Le Mur, jeux.lemur)
                    "5e941e5dd69775325412f879ea32f63b570458acbf1510772cb92df5f9428fa2", // 2.15.0
                    // 2.16.0 : Le Mur (la 2.17.0 ajoute Parkour et Dropper, jeux.parkour)
                    "02684b5f9078cf450181acb361df831eaa61949965c6131f84c55395692da835", // 2.16.0
                    // 2.17.0 : Parkour et Dropper (la 2.18.0 ajoute le Manhunt, jeux.manhunt)
                    "25b3f6e85095f4c548c54ebaf7f260d86af72339531cd3a3006b119c8855821c" // 2.17.0
            )),
            Map.entry("voix.yml", Set.of(
                    "d40b98b5e7ba5acdc7fcb83c6117f49a8af97717c68880d09491896a107e5bb4", // b27d84b
                    "8c758d5339177bae5efe831d35d2574a24462ce930f502783f63c1506aa5f62a", // 30462ac
                    "9209d777d0cab7a4e006de31668746722ffae922e56a8a07a111192d8da3a8e8", // aef9b1f (2.0.0, recette au paratonnerre)
                    // 2.0.1 : bips « ding » (la 2.1.0 les remplace par le grésillement de la radio)
                    "d0a45ff4824fe5aa32cc5fadbb63ff9e4c5928597e8ece238bd5986cca5dbdce", // 4112350 (2.0.1)
                    // 2.1.0 et 2.2.0 : grésillement « kshh » au volume 0.35 (la 2.2.1 le remplace par de vrais sons de
                    // talkie-walkie, 15 dB plus bas qu'une voix, et ajoute le clic de fin de l'émetteur)
                    "771365e3804ffe471d32643f9cc1fc32926b6479c629f54fe2ade0fc96777de4" // 309d2e9 (2.1.0), 57a5f75 (2.2.0)
            ))
    );
}
