package fr.leqg.minijeux.jeux.skywars;

final class DessinVolcans {
    private DessinVolcans() {
    }

    static PlanSkyWars dessiner(long graine) {
        return DessinArchipel.dessiner(graine);
    }
}
