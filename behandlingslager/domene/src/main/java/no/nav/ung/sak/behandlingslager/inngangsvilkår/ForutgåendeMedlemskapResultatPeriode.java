package no.nav.ung.sak.behandlingslager.inngangsvilkår;

import jakarta.persistence.*;
import no.nav.ung.kodeverk.vilkår.ForutgåendeMedlemskapIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.BaseEntitet;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.domene.typer.tid.PostgreSQLRangeType;
import no.nav.ung.sak.domene.typer.tid.Range;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Type;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

@Immutable
@Entity(name = "ForutgåendeMedlemskapResultatPeriode")
@Table(name = "forutg_medl_resultat_periode")
public class ForutgåendeMedlemskapResultatPeriode extends BaseEntitet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_FORUTG_MEDL_RESULTAT_PERIODE")
    @SequenceGenerator(name = "SEQ_FORUTG_MEDL_RESULTAT_PERIODE", sequenceName = "seq_forutg_medl_resultat_periode", allocationSize = 50)
    private Long id;

    @Type(PostgreSQLRangeType.class)
    @Column(name = "periode", columnDefinition = "daterange", nullable = false, updatable = false)
    private Range<LocalDate> periode;

    @Column(name = "godkjent", nullable = false, updatable = false)
    private boolean godkjent;

    @Enumerated(EnumType.STRING)
    @Column(name = "ikke_oppfylt_aarsak", updatable = false)
    private ForutgåendeMedlemskapIkkeOppfyltÅrsak ikkeOppfyltÅrsak;

    @Column(name = "manuell_vurdering", nullable = false, updatable = false)
    private boolean manuellVurdering;

    @Column(name = "begrunnelse", updatable = false)
    private String begrunnelse;

    @Column(name = "fritekst_vurdering_brev", updatable = false)
    private String fritekstVurderingBrev;

    @Column(name = "vurdert_av", nullable = false, updatable = false)
    private String vurdertAv;

    @Column(name = "vurdert_tidspunkt", nullable = false, updatable = false)
    private LocalDateTime vurdertTidspunkt;

    @Column(name = "skal_sende_varsel", nullable = false, updatable = false)
    private boolean skalSendeVarsel;

    @Column(name = "regel_input", updatable = false)
    private String regelInput;

    @Column(name = "regel_evaluering", updatable = false)
    private String regelEvaluering;

    protected ForutgåendeMedlemskapResultatPeriode() {
        // Hibernate
    }

    ForutgåendeMedlemskapResultatPeriode(ForutgåendeMedlemskapResultatPeriode kilde) {
        this(kilde.getPeriode(), kilde);
    }

    /**
     * Oppretter en kopi med ny periode, men med verdiene fra kildeentiteten. Brukes ved sammenslåing av tidslinjer.
     */
    public ForutgåendeMedlemskapResultatPeriode(DatoIntervallEntitet periode, ForutgåendeMedlemskapResultatPeriode kilde) {
        this(periode, kilde.godkjent, kilde.ikkeOppfyltÅrsak, kilde.manuellVurdering, kilde.begrunnelse, kilde.fritekstVurderingBrev, kilde.vurdertAv, kilde.vurdertTidspunkt, kilde.getRegelsporing().orElse(null), kilde.skalSendeVarsel);
    }

    public ForutgåendeMedlemskapResultatPeriode(DatoIntervallEntitet periode, VilkårsvurderingResultat vilkårsvurderingResultat, Regelsporing regelsporing) {
        this(periode,
            vilkårsvurderingResultat.godkjent(),
            (ForutgåendeMedlemskapIkkeOppfyltÅrsak) vilkårsvurderingResultat.ikkeOppfyltÅrsak(),
            vilkårsvurderingResultat.erManuellVurdering(),
            vilkårsvurderingResultat.begrunnelse(),
            vilkårsvurderingResultat.fritekstVurderingBrev(),
            vilkårsvurderingResultat.vurdertAv(),
            vilkårsvurderingResultat.vurdertTidspunkt(),
            regelsporing,
            vilkårsvurderingResultat.skalSendeVarsel());
    }

    private ForutgåendeMedlemskapResultatPeriode(DatoIntervallEntitet periode, boolean godkjent, ForutgåendeMedlemskapIkkeOppfyltÅrsak ikkeOppfyltÅrsak, boolean manuellVurdering, String begrunnelse, String fritekstVurderingBrev, String vurdertAv, LocalDateTime vurdertTidspunkt, Regelsporing regelsporing, boolean skalSendeVarsel) {
        Objects.requireNonNull(periode, "periode");
        Objects.requireNonNull(vurdertAv, "vurdertAv");
        Objects.requireNonNull(vurdertTidspunkt, "vurdertTidspunkt");
        if (!godkjent) {
            Objects.requireNonNull(ikkeOppfyltÅrsak, "ikkeOppfyltÅrsak må settes når godkjent=false");
        }
        this.periode = Range.closed(periode.getFomDato(), periode.getTomDato());
        this.godkjent = godkjent;
        this.ikkeOppfyltÅrsak = ikkeOppfyltÅrsak;
        this.manuellVurdering = manuellVurdering;
        this.begrunnelse = begrunnelse;
        this.fritekstVurderingBrev = fritekstVurderingBrev;
        this.vurdertAv = vurdertAv;
        this.vurdertTidspunkt = vurdertTidspunkt;
        this.skalSendeVarsel = skalSendeVarsel;
        this.regelInput = regelsporing != null ? regelsporing.input() : null;
        this.regelEvaluering = regelsporing != null ? regelsporing.evaluering() : null;
    }

    public Long getId() {
        return id;
    }

    public VilkårType getVilkårType() {
        return VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET;
    }

    public DatoIntervallEntitet getPeriode() {
        return DatoIntervallEntitet.fra(periode);
    }

    public boolean isGodkjent() {
        return godkjent;
    }

    public ForutgåendeMedlemskapIkkeOppfyltÅrsak getIkkeOppfyltÅrsak() {
        return ikkeOppfyltÅrsak;
    }

    public boolean erManuellVurdering() {
        return manuellVurdering;
    }

    public String getBegrunnelse() {
        return begrunnelse;
    }

    public String getFritekstVurderingBrev() {
        return fritekstVurderingBrev;
    }

    public VilkårsvurderingResultat tilVilkårsvurderingResultat() {
        return new GenereltVilkårsvurderingResultat(getVilkårType(), godkjent, ikkeOppfyltÅrsak, manuellVurdering, begrunnelse, fritekstVurderingBrev, vurdertAv, vurdertTidspunkt, skalSendeVarsel);
    }

    public String getVurdertAv() {
        return vurdertAv;
    }

    public LocalDateTime getVurdertTidspunkt() {
        return vurdertTidspunkt;
    }

    public boolean skalSendeVarsel() {
        return skalSendeVarsel;
    }

    public Optional<Regelsporing> getRegelsporing() {
        return regelInput == null ? Optional.empty() : Optional.of(new Regelsporing(regelInput, regelEvaluering));
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof ForutgåendeMedlemskapResultatPeriode annen
            && DatoIntervallEntitet.fra(periode).equals(DatoIntervallEntitet.fra(annen.periode))
            && godkjent == annen.godkjent
            && ikkeOppfyltÅrsak == annen.ikkeOppfyltÅrsak
            && manuellVurdering == annen.manuellVurdering
            && Objects.equals(begrunnelse, annen.begrunnelse)
            && Objects.equals(fritekstVurderingBrev, annen.fritekstVurderingBrev)
            && Objects.equals(vurdertAv, annen.vurdertAv)
            && Objects.equals(vurdertTidspunkt, annen.vurdertTidspunkt)
            && skalSendeVarsel == annen.skalSendeVarsel
            && Objects.equals(regelInput, annen.regelInput)
            && Objects.equals(regelEvaluering, annen.regelEvaluering);
    }

    @Override
    public int hashCode() {
        return Objects.hash(DatoIntervallEntitet.fra(periode), vurdertTidspunkt);
    }

    public static Builder builder(DatoIntervallEntitet periode) {
        return new Builder(periode);
    }

    public static class Builder {
        private final DatoIntervallEntitet periode;
        private boolean godkjent;
        private ForutgåendeMedlemskapIkkeOppfyltÅrsak ikkeOppfyltÅrsak;
        private boolean manuellVurdering;
        private String begrunnelse;
        private String fritekstVurderingBrev;
        private String vurdertAv;
        private LocalDateTime vurdertTidspunkt;
        private Regelsporing regelsporing;
        private boolean skalSendeVarsel;

        private Builder(DatoIntervallEntitet periode) {
            this.periode = periode;
        }

        public Builder medGodkjent(boolean godkjent) {
            this.godkjent = godkjent;
            return this;
        }

        public Builder medIkkeOppfyltÅrsak(ForutgåendeMedlemskapIkkeOppfyltÅrsak ikkeOppfyltÅrsak) {
            this.ikkeOppfyltÅrsak = ikkeOppfyltÅrsak;
            return this;
        }

        public Builder medManuellVurdering(boolean manuellVurdering) {
            this.manuellVurdering = manuellVurdering;
            return this;
        }

        public Builder medBegrunnelse(String begrunnelse) {
            this.begrunnelse = begrunnelse;
            return this;
        }

        public Builder medFritekstVurderingBrev(String fritekstVurderingBrev) {
            this.fritekstVurderingBrev = fritekstVurderingBrev;
            return this;
        }

        public Builder medVurdertAv(String vurdertAv) {
            this.vurdertAv = vurdertAv;
            return this;
        }

        public Builder medVurdertTidspunkt(LocalDateTime vurdertTidspunkt) {
            this.vurdertTidspunkt = vurdertTidspunkt;
            return this;
        }

        public Builder medRegelsporing(Regelsporing regelsporing) {
            this.regelsporing = regelsporing;
            return this;
        }

        public Builder medSkalSendeVarsel(boolean skalSendeVarsel) {
            this.skalSendeVarsel = skalSendeVarsel;
            return this;
        }

        public ForutgåendeMedlemskapResultatPeriode build() {
            return new ForutgåendeMedlemskapResultatPeriode(periode, godkjent, ikkeOppfyltÅrsak, manuellVurdering, begrunnelse,
                fritekstVurderingBrev, vurdertAv, vurdertTidspunkt, regelsporing, skalSendeVarsel);
        }
    }
}
