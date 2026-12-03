package fr.leqg.loupgarou;

import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.ObjetJeu;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.social.CalqueJeu;
import fr.leqg.social.voice.Frequencies;
import fr.leqg.social.voice.Frequencies.FrequencySet;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.UUID;

/**
 * Le calque du Loup-Garou pour le chat et le vocal (§ 7 et § 0 ter, point 8) : qui joue, qui est mort, et les radios du
 * jeu de chacun. Thread principal (le chat et le vocal le recopient dans leurs instantanés).
 *
 * <ul>
 *   <li>Dès le lancement et jusqu'à la fin, un participant est {@link Statut#VIVANT} (talkie normal, « ! », {@code /g},
 *       {@code /msg}, groupes du vocal et écoute fermés) ; mort dans le jeu, il est {@link Statut#MORT} : sa voix et
 *       son chat ne vont plus qu'aux autres morts ; parti en cours de partie ({@code /lg quitter}), il est
 *       {@link Statut#PARTI} : comme un mort pour la partie, mais ceux qui ne jouent pas l'entendent normalement.</li>
 *   <li><b>Radio du village</b> : tout vivant qui l'a sur lui écoute le canal du village <b>le jour seulement</b> (du
 *       réveil au coucher du soleil, avant 13 000) ; la tenir en main, c'est parler.</li>
 *   <li><b>Radio des loups</b> : les loups vivants, jour et nuit.</li>
 * </ul>
 */
final class CalqueLG implements CalqueJeu {

    private final LoupGarouModule m;

    CalqueLG(LoupGarouModule m) {
        this.m = m;
    }

    @Override
    public Statut statut(UUID joueur) {
        PartieLG p = m.partie();
        if (p == null || !p.lancee()) {
            return Statut.AUCUN;
        }
        Habitant h = p.habitant(joueur);
        if (h == null) {
            return Statut.AUCUN;
        }
        if (p.etat() == PartieLG.Etat.EN_COURS && h.parti()) {
            return Statut.PARTI;
        }
        if (p.etat() == PartieLG.Etat.EN_COURS && !h.vivant()) {
            return Statut.MORT;
        }
        return Statut.VIVANT;
    }

    @Override
    public boolean meute(UUID joueur) {
        PartieLG p = m.partie();
        if (p == null || p.etat() != PartieLG.Etat.EN_COURS) {
            return false;
        }
        Habitant h = p.habitant(joueur);
        return h != null && h.vivant() && !h.parti() && h.estLoup();
    }

    @Override
    public void ecrireMeute(Player p, String texte) {
        m.meute(p, texte);
    }

    @Override
    public Radios radios(Player pl) {
        PartieLG p = m.partie();
        if (p == null || p.etat() != PartieLG.Etat.EN_COURS) {
            return Radios.AUCUNE;
        }
        Habitant h = p.habitant(pl.getUniqueId());
        if (h == null || !h.vivant() || h.parti()) {
            return Radios.AUCUNE;
        }
        boolean jour = !m.horloge().phase(p.horloge()).nuit();
        boolean loup = h.estLoup();
        PlayerInventory inv = pl.getInventory();
        int tenue = canal(objetRadio(inv.getItemInMainHand(), p), jour, loup);
        if (tenue == 0) {
            tenue = canal(objetRadio(inv.getItemInOffHand(), p), jour, loup);
        }
        FrequencySet ecoute = FrequencySet.EMPTY;
        for (ItemStack i : inv.getContents()) {
            int c = canal(objetRadio(i, p), jour, loup);
            if (c != 0) {
                ecoute = ecoute.with(c);
            }
        }
        if (tenue != 0) {
            ecoute = ecoute.with(tenue);
        }
        return new Radios(tenue, ecoute);
    }

    /** Le canal d'une radio du jeu, ou 0 (pas une radio, radio du village la nuit, radio des loups sans être loup). */
    static int canal(ObjetJeu radio, boolean jour, boolean loup) {
        if (radio == ObjetJeu.RADIO_VILLAGE) {
            return jour ? Frequencies.CANAL_VILLAGE : 0;
        }
        if (radio == ObjetJeu.RADIO_LOUPS) {
            return loup ? Frequencies.CANAL_MEUTE : 0;
        }
        return 0;
    }

    private ObjetJeu objetRadio(ItemStack i, PartieLG p) {
        if (i == null || !ObjetsLG.materiauRadio(i.getType())) {
            return null;
        }
        ObjetJeu o = m.objets().objet(i);
        if (o != ObjetJeu.RADIO_VILLAGE && o != ObjetJeu.RADIO_LOUPS) {
            return null;
        }
        return p.id().equals(m.objets().partie(i)) ? o : null;
    }
}
