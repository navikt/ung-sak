package no.nav.ung.sak.behandlingslager.inngangsvilkår;

import jakarta.persistence.*;
import no.nav.ung.sak.behandlingslager.BaseEntitet;
import org.hibernate.annotations.BatchSize;

import java.util.*;
import java.util.stream.Collectors;

@Entity(name = "ForutgåendeMedlemskapResultatHolder")
@Table(name = "f_medlemskap_resultat_holder")
public class ForutgåendeMedlemskapResultatHolder extends BaseEntitet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_F_MEDLEMSKAP_RESULTAT_HOLDER")
    @SequenceGenerator(name = "SEQ_F_MEDLEMSKAP_RESULTAT_HOLDER", sequenceName = "seq_f_medlemskap_resultat_holder")
    private Long id;

    @BatchSize(size = 20)
    @JoinColumn(name = "f_medlemskap_resultat_holder_id", nullable = false)
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<ForutgåendeMedlemskapResultatPeriode> vurderinger = new HashSet<>();

    public ForutgåendeMedlemskapResultatHolder() {
    }

    public ForutgåendeMedlemskapResultatHolder(Collection<ForutgåendeMedlemskapResultatPeriode> vurderinger) {
        this.vurderinger = vurderinger.stream().map(ForutgåendeMedlemskapResultatPeriode::new).collect(Collectors.toSet());
    }

    public Long getId() {
        return id;
    }

    public Set<ForutgåendeMedlemskapResultatPeriode> getVurderinger() {
        return Collections.unmodifiableSet(vurderinger);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ForutgåendeMedlemskapResultatHolder annen
            && Objects.equals(vurderinger, annen.vurderinger);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(vurderinger);
    }
}
