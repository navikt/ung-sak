package no.nav.ung.sak.behandlingslager.behandling.vilkår;

import java.time.temporal.ChronoUnit;

import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.domene.typer.tid.KantIKantVurderer;

public class MaksDagerMellomKantIKantVurderer implements KantIKantVurderer {

    private final int maksDagerMellom;

    public MaksDagerMellomKantIKantVurderer(int maksDagerMellom) {
        if (maksDagerMellom < 0) {
            throw new IllegalArgumentException("maksDagerMellom kan ikke være negativ: " + maksDagerMellom);
        }
        this.maksDagerMellom = maksDagerMellom;
    }

    @Override
    public boolean erKantIKant(DatoIntervallEntitet periode1, DatoIntervallEntitet periode2) {
        var første = periode1.getFomDato().isAfter(periode2.getFomDato()) ? periode2 : periode1;
        var andre = første == periode1 ? periode2 : periode1;
        long dagerMellom = ChronoUnit.DAYS.between(første.getTomDato(), andre.getFomDato()) - 1;
        return dagerMellom >= 0 && dagerMellom <= maksDagerMellom;
    }
}
