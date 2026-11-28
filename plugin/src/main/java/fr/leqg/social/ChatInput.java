package fr.leqg.social;

/**
 * Lecture d'un message tapé dans le chat (logique pure, sans Bukkit, thread-safe) : préfixe global, et
 * choix entre le message signé du joueur et une ligne envoyée par le serveur.
 *
 * @param global true si le message est lu par tout le serveur
 * @param text   le texte à livrer, préfixe global retiré
 */
record ChatInput(boolean global, String text) {

    /**
     * @param typed            le texte tapé par le joueur
     * @param prefix           préfixe global (« ! ») ; vide = pas de préfixe
     * @param proximityEnabled false = chat classique : tout message est global
     */
    static ChatInput parse(String typed, String prefix, boolean proximityEnabled) {
        boolean global = !proximityEnabled;
        String text = typed;
        if (!prefix.isEmpty() && typed.startsWith(prefix)) {
            String rest = typed.substring(prefix.length()).strip();
            if (!rest.isEmpty()) { // « ! » tout seul reste un message normal
                global = true;
                text = rest;
            }
        }
        return new ChatInput(global, text);
    }

    /**
     * Le message peut-il partir tel quel, signé par le joueur ? Seulement si le texte livré est mot pour mot
     * celui qu'il a tapé et signé. Sinon (mot censuré, préfixe « ! » retiré…), Paper enverrait quand même
     * l'original signé, que le jeu montre au survol de la marque « Message modifié par le serveur » et à la
     * place de notre ligne avec l'option « Tchat sécurisé » : la ligne doit alors partir en messages du serveur.
     *
     * @param signed    texte signé par le joueur (ce qu'il a tapé)
     * @param delivered texte que les lecteurs doivent voir
     */
    static boolean canStaySigned(String signed, String delivered) {
        return delivered.equals(signed);
    }
}
