package fr.leqg.loupgarou.coeur;

import java.util.UUID;

/** Une mort du jeu : qui, et comment. */
public record Mort(UUID id, Cause cause) {
}
