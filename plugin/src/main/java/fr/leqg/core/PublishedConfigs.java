package fr.leqg.core;

import java.util.Map;
import java.util.Set;

/**
 * Empreintes SHA-256 des fichiers de configuration livrés par les packs serveur publiés AVANT le suivi des mises à
 * jour ({@link ConfigUpdates}) : le LEQG.jar de dist/leqg-server-pack.zip aux commits 9902e76, b27d84b, 83a521b
 * et 30462ac (indiqués en commentaire : le premier pack où apparaît chaque version).
 *
 * <p>Un fichier sans suivi identique, octet pour octet, à l'une de ces versions n'a jamais été modifié par l'admin :
 * il peut être remplacé sans rien perdre (une copie est gardée dans anciens/). Liste figée : les fichiers créés par
 * les versions suivantes du plugin ont leur suivi ({@value ConfigUpdates#RECORD_FILE}), elle n'a pas à grandir.</p>
 */
final class PublishedConfigs {

    private PublishedConfigs() {
    }

    static final Map<String, Set<String>> HASHES = Map.ofEntries(
            Map.entry("brume.yml", Set.of(
                    "d93b8940b85249c80de4e6c157998246e99b4d81f3677a9ee0b59d73e52be0d9", // b27d84b
                    "f49ae9d66e408b0901f1d023a6be84887199016628254c692728051b910f1523" // 83a521b
            )),
            Map.entry("chapitres.yml", Set.of(
                    "0c3faaf45e97bad09d71fd634869eb16a521528c57e5b1a8303be683fc9247b5", // b27d84b
                    "fb3304e9a34e13df2546469fa01b0582236ff2ffcffcc5725d49a8fc16fd8231", // 83a521b
                    "32e0565cf703a0be30e7d85a42f1a8b4995776cd73a441a383e85aa6f5e10695" // 30462ac
            )),
            Map.entry("chat.yml", Set.of(
                    "47e6e2929c38fc1835a4f28b5b9cf3f9c996d5b02955829e05d1ca9f3ebdf29a", // b27d84b
                    "eb0a9ac7bef4b0bfb8220cc1c406314bd556b90feefb231234027c119d218653", // 83a521b
                    "a4c87d318570f3c787cd92ec88a2802e4b5431310a900670bff56832d0b5f98c" // 30462ac
            )),
            Map.entry("coffres.yml", Set.of(
                    "12e90af0073685ff78a0d100f75644f391b0a3d545372a28c7dca7f2fc63fb36", // b27d84b
                    "ebc717b7e4e8025dc2351be626eacc69edbd1aa5cf75d74e75d6368e5e2f218a", // 83a521b
                    "b8597e857675a4e0f701c280ea72867f422f94bc3c4031d66e583e72010c94bd" // 30462ac
            )),
            Map.entry("config.yml", Set.of(
                    "82b90db7f015e488c1f5955523df11245d5dd08b48df38921d7cc6dc6f692cea", // 9902e76
                    "850a5c18343e4f2c9fcdd6724a63d40c6a65e6edd28f7ed7df2a295e0a4618eb", // b27d84b
                    "474648be07aa7a3843204ea68852cee3facf98af1ed0c11e7ed9a3487938f0ed" // 30462ac
            )),
            Map.entry("evenements.yml", Set.of(
                    "23ab257f031b2e053c81a625b6a10845dfbf62ca178fff7590d5b65fbd4df659", // b27d84b
                    "f453637d139d066d549b514f88cac2d067e6b50edd50ce3aaf0a1d4516697d51" // 30462ac
            )),
            Map.entry("marchand.yml", Set.of(
                    "656a973e8b1c5e3e37928ee845e7806af7b0b6afe515ff8b9c54a88b05bc1aab", // b27d84b
                    "7203be4d8459164578fa85c490128998f567e9919ad598ad9ce3c280e26800cf", // 83a521b
                    "fcc36b1c9d5dd0ef1f7559ea09f2e0d1828ac921d8a91f3a8832f05c691969f8" // 30462ac
            )),
            Map.entry("pnj.yml", Set.of(
                    "421857d725a84185cd193d266c3e17f6192d72884c0b67dc3a296b459510509d", // b27d84b
                    "7e21e3f6c2847ece6e1d44d20978918b2239567f33b070bbe29fa0eedb70f460", // 83a521b
                    "17278e97c1050dedd87120c480d551180298c69a9ed99474cd38cb4ce0ef2880" // 30462ac
            )),
            Map.entry("quetes.yml", Set.of(
                    "b59ca3c0d5919c0655ee0f7dd3626cf3db1d6ea59eb85ff8887b2f8c7a85f1f8", // b27d84b
                    "04beb879aa35ae8ade2300e944ff67ee39957aa08c8a1130f6436e66b7d05d11", // 83a521b
                    "2b5ce4355b6394bf58f85482059908c6b0009e162a4420a4084f3d2a703e7e71" // 30462ac
            )),
            Map.entry("voix.yml", Set.of(
                    "d40b98b5e7ba5acdc7fcb83c6117f49a8af97717c68880d09491896a107e5bb4", // b27d84b
                    "8c758d5339177bae5efe831d35d2574a24462ce930f502783f63c1506aa5f62a" // 30462ac
            ))
    );
}
