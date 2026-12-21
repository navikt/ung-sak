package no.nav.ung.sak.web.app.tjenester.behandling.aktivitetspenger;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.sikkerhet.context.SubjectHandler;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.SkjermlenkeType;
import no.nav.ung.kodeverk.historikk.HistorikkAktør;
import no.nav.ung.kodeverk.vilkår.ForutgåendeMedlemskapIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandling.aksjonspunkt.AksjonspunktOppdaterParameter;
import no.nav.ung.sak.behandling.aksjonspunkt.AksjonspunktOppdaterer;
import no.nav.ung.sak.behandling.aksjonspunkt.DtoTilServiceAdapter;
import no.nav.ung.sak.behandling.aksjonspunkt.OppdateringResultat;
import no.nav.ung.sak.behandlingslager.behandling.historikk.Historikkinnslag;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagLinjeBuilder;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårJsonObjectMapper;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.ForutgåendeMedlemskapResultatPeriode;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.InngangsvilkårVurderingRepository;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.Regelsporing;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.domene.typer.tid.TidslinjeUtil;
import no.nav.ung.sak.kontrakt.aktivitetspenger.vilkår.BekreftErMedlemVurderingDto;
import no.nav.ung.sak.kontrakt.aktivitetspenger.vilkår.medlemskap.MedlemskapAvslagsÅrsakType;
import no.nav.ung.sak.kontrakt.vilkår.medlemskap.MedlemskapDto;
import no.nav.ung.sak.kontrakt.vilkår.medlemskap.UtenlandsoppholdDto;
import no.nav.ung.sak.perioder.VilkårsPerioderTilVurderingTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.medlemskap.ForutgåendeMedlemskapTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.navkontor.InngangsvilkårVurderingTjeneste;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NavigableSet;

import static no.nav.ung.ytelse.aktivitetspenger.medlemskap.ForutgåendeMedlemskapsvilkårSteg.MEDLEMSKAP_HISTORIKKINNSLAG_TEMPLATE;

@ApplicationScoped
@DtoTilServiceAdapter(dto = BekreftErMedlemVurderingDto.class, adapter = AksjonspunktOppdaterer.class)
public class ForutgåendeMedlemskapOppdaterer implements AksjonspunktOppdaterer<BekreftErMedlemVurderingDto> {

    private final Instance<VilkårsPerioderTilVurderingTjeneste> perioderTilVurderingTjenester;
    private final ForutgåendeMedlemskapTjeneste forutgåendeMedlemskapTjeneste;
    private final VilkårResultatRepository vilkårResultatRepository;
    private final HistorikkinnslagRepository historikkinnslagRepository;
    private final InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository;
    private final InngangsvilkårVurderingTjeneste inngangsvilkårVurderingTjeneste;

    @Inject
    public ForutgåendeMedlemskapOppdaterer(@Any Instance<VilkårsPerioderTilVurderingTjeneste> perioderTilVurderingTjenester,
                                           ForutgåendeMedlemskapTjeneste forutgåendeMedlemskapTjeneste,
                                           VilkårResultatRepository vilkårResultatRepository,
                                           HistorikkinnslagRepository historikkinnslagRepository,
                                           InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository,
                                           InngangsvilkårVurderingTjeneste inngangsvilkårVurderingTjeneste) {
        this.perioderTilVurderingTjenester = perioderTilVurderingTjenester;
        this.forutgåendeMedlemskapTjeneste = forutgåendeMedlemskapTjeneste;
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.historikkinnslagRepository = historikkinnslagRepository;
        this.inngangsvilkårVurderingRepository = inngangsvilkårVurderingRepository;
        this.inngangsvilkårVurderingTjeneste = inngangsvilkårVurderingTjeneste;
    }

    @Override
    public OppdateringResultat oppdater(BekreftErMedlemVurderingDto dto, AksjonspunktOppdaterParameter param) {
        var periodeTilVurderingTidslinje = lagPeriodeTilVurderingTidslinje(param.getRef().getFagsakYtelseType(), param.getRef().getBehandlingType(), param.getBehandlingId());

        var perioderVurdert = finnOgValiderPeriodeVurdert(dto, param, periodeTilVurderingTidslinje);

        boolean godkjent = dto.getErVilkårInnvilget();
        ForutgåendeMedlemskapIkkeOppfyltÅrsak ikkeOppfyltÅrsak = godkjent ? null : mapIkkeOppfyltÅrsak(dto.getAvslagsårsak());
        String fritekstVurderingBrev = godkjent ? null : dto.getFritekstVurderingBrev();

        var medlemskap = forutgåendeMedlemskapTjeneste.hentMedlemskapForBehandlingSomDto(param.getBehandlingId())
            .stream()
            .map(this::maskerUtenlandskNasjonalId)
            .toList();
        var regelsporing = new Regelsporing(new VilkårJsonObjectMapper().writeValueAsString(medlemskap), null);

        String vurdertAv = SubjectHandler.getSubjectHandler().getUid();
        LocalDateTime vurdertTidspunkt = LocalDateTime.now();
        var vurderinger = perioderVurdert.stream()
            .map(periode -> ForutgåendeMedlemskapResultatPeriode.builder(periode)
                .medGodkjent(godkjent)
                .medIkkeOppfyltÅrsak(ikkeOppfyltÅrsak)
                .medManuellVurdering(true)
                .medBegrunnelse(dto.getBegrunnelse())
                .medFritekstVurderingBrev(fritekstVurderingBrev)
                .medVurdertAv(vurdertAv)
                .medVurdertTidspunkt(vurdertTidspunkt)
                .medRegelsporing(regelsporing)
                .medSkalSendeVarsel(false)
                .build())
            .toList();
        inngangsvilkårVurderingRepository.lagreForutgåendeMedlemskapVurderinger(param.getBehandlingId(), vurderinger);
        inngangsvilkårVurderingTjeneste.settForutgåendeMedlemskapsvilkårResultat(param.getBehandlingId(), param.getVilkårResultatBuilder());

        opprettHistorikkinnslag(param, godkjent ? Utfall.OPPFYLT : Utfall.IKKE_OPPFYLT, perioderVurdert);

        return OppdateringResultat.nyttResultat();
    }

    private List<DatoIntervallEntitet> finnOgValiderPeriodeVurdert(BekreftErMedlemVurderingDto dto, AksjonspunktOppdaterParameter param, LocalDateTimeline<Boolean> periodeTilVurderingTidslinje) {
        var vilkår = vilkårResultatRepository.hent(param.getRef().getBehandlingId())
            .getVilkår(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET).orElseThrow();

        var vilkårTidslinje = new LocalDateTimeline<>(vilkår.getPerioder().stream()
            .filter(it -> it.getUtfall() != Utfall.IKKE_RELEVANT)
            .map(it -> new LocalDateSegment<>(it.getFom(), it.getTom(), it))
            .toList());

        var relevantePerioder = vilkårTidslinje.intersection(periodeTilVurderingTidslinje);
        var perioderVurdert = dto.getPerioderVurdert().stream()
            .map(DatoIntervallEntitet::fra)
            .toList();


        var periodeVurdertTidslinje = TidslinjeUtil.tilTidslinjeKomprimert(perioderVurdert);
        var periodeUtenforRelevantPeriode = periodeVurdertTidslinje.disjoint(relevantePerioder);
        var periodeIkkeVurdert = relevantePerioder.disjoint(periodeVurdertTidslinje);

        if (!periodeUtenforRelevantPeriode.isEmpty() || !periodeIkkeVurdert.isEmpty()) {
            throw new IllegalStateException("Perioder vurdert " + perioderVurdert
                + " samsvarer ikke med periode til vurdering " + relevantePerioder.segmenter()
                + ". Utenfor: " + periodeUtenforRelevantPeriode.segmenter()
                + ", ikke vurdert: " + periodeIkkeVurdert.segmenter());
        }
        return perioderVurdert;
    }

    private LocalDateTimeline<Boolean> lagPeriodeTilVurderingTidslinje(FagsakYtelseType fagsakYtelseType, BehandlingType type, Long id) {
        var perioderTilVurderingTjeneste = getPerioderTilVurderingTjeneste(fagsakYtelseType, type);
        NavigableSet<DatoIntervallEntitet> perioderTilVurdering = perioderTilVurderingTjeneste.utled(id, VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);
        return TidslinjeUtil.tilTidslinje(perioderTilVurdering);
    }

    private MedlemskapDto maskerUtenlandskNasjonalId(MedlemskapDto medlemskapDto) {
        return new MedlemskapDto(
            medlemskapDto.forutgåendePeriode(),
            medlemskapDto.harBoddINorge(),
            medlemskapDto.harJobbetINorge(),
            medlemskapDto.harJobbetUtenforNorge(),
            medlemskapDto.journalpostId(),
            medlemskapDto.utenlandsopphold().stream()
                .map(u -> new UtenlandsoppholdDto(
                        u.periode(),
                        u.land(),
                        u.landkode(),
                        u.harTrygdeavtale(),
                        u.harJobbetIPerioden(),
                        u.utenlandskNasjonalId() != null ? "[MASKERT]" : null
                    )
                ).toList(
                ));
    }

    private ForutgåendeMedlemskapIkkeOppfyltÅrsak mapIkkeOppfyltÅrsak(MedlemskapAvslagsÅrsakType medlemskapAvslagsÅrsakType) {
        return switch (medlemskapAvslagsÅrsakType) {
            case SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP -> ForutgåendeMedlemskapIkkeOppfyltÅrsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP;
        };
    }

    private VilkårsPerioderTilVurderingTjeneste getPerioderTilVurderingTjeneste(FagsakYtelseType fagsakYtelseType, BehandlingType behandlingType) {
        return VilkårsPerioderTilVurderingTjeneste.finnTjeneste(perioderTilVurderingTjenester, fagsakYtelseType, behandlingType);
    }


    private void opprettHistorikkinnslag(AksjonspunktOppdaterParameter param, Utfall utfall, List<DatoIntervallEntitet> perioderVurdert) {

        var innslag = new Historikkinnslag.Builder()
            .medFagsakId(param.getRef().getFagsakId())
            .medBehandlingId(param.getRef().getBehandlingId())
            .medAktør(HistorikkAktør.SAKSBEHANDLER)
            .medTittel(SkjermlenkeType.FORUTGÅENDE_MEDLEMSKAP);

        perioderVurdert.stream()
            .map(DatoIntervallEntitet::getFomDato)
            .forEach(virkningstidspunkt -> innslag.addLinje(HistorikkinnslagLinjeBuilder.plainTekstLinje(
                MEDLEMSKAP_HISTORIKKINNSLAG_TEMPLATE.formatted(
                    HistorikkinnslagLinjeBuilder.format(virkningstidspunkt),
                    HistorikkinnslagLinjeBuilder.format(utfall)
                ))));

        historikkinnslagRepository.lagre(innslag.build());
    }
}
