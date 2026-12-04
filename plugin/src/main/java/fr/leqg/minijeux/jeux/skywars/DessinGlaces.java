package fr.leqg.minijeux.jeux.skywars;

final class DessinGlaces {
    private DessinGlaces() {
    }

    static PlanSkyWars dessiner(long graine) {
        return DessinArchipel.dessiner(graine);
    }
}
