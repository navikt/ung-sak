package no.nav.ung.sak.behandlingslager.inngangsvilkår;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.felles.jpa.HibernateVerktøy;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.domene.typer.tid.TidslinjeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

@Dependent
public class InngangsvilkårVurderingRepository {

    private static final Logger log = LoggerFactory.getLogger(InngangsvilkårVurderingRepository.class);
    private final EntityManager entityManager;

    @Inject
    public InngangsvilkårVurderingRepository(EntityManager entityManager) {
        Objects.requireNonNull(entityManager, "entityManager");
        this.entityManager = entityManager;
    }

    public Optional<AktivitetspengerInngangsvilkårResultatGrunnlag> hentEksisterendeGrunnlag(Long behandlingId) {
        var query = entityManager.createQuery(
            "SELECT g FROM AktivitetspengerInngangsvilkårResultatGrunnlag g " +
                "WHERE g.behandlingId = :behandlingId " +
                "AND g.aktiv = true",
            AktivitetspengerInngangsvilkårResultatGrunnlag.class);
        query.setParameter("behandlingId", behandlingId);
        return HibernateVerktøy.hentUniktResultat(query);
    }

    /**
     * Tidslinje over vurderte inngangsvilkår for behandlingen, koblet til {@link VilkårType}.
     * Tom tidslinje dersom det ikke finnes grunnlag.
     */
    public LocalDateTimeline<Map<VilkårType, VilkårsvurderingResultat>> hentVurderingTidslinje(Long behandlingId) {
        return hentEksisterendeGrunnlag(behandlingId)
            .map(grunnlag -> tilVilkårTidslinje(grunnlag.hentBistandTidslinje())
                .crossJoin(tilVilkårTidslinje(grunnlag.hentLivsoppholdTidslinje()), InngangsvilkårVurderingRepository::slåSammen)
                .crossJoin(tilVilkårTidslinje(grunnlag.hentBostedTidslinjeVilkårResultat()), InngangsvilkårVurderingRepository::slåSammen)
                .crossJoin(tilVilkårTidslinje(grunnlag.hentAktivitetsvilkårTidslinje()), InngangsvilkårVurderingRepository::slåSammen)
                .crossJoin(tilVilkårTidslinje(grunnlag.hentForutgåendeMedlemskapTidslinje()), InngangsvilkårVurderingRepository::slåSammen))
            .orElseGet(LocalDateTimeline::empty);
    }


    public LocalDateTimeline<VilkårsvurderingResultat> hentVurderingTidslinje(Long behandlingId, VilkårType vilkårType) {
        AktivitetspengerInngangsvilkårResultatGrunnlag grunnlag = hentEksisterendeGrunnlag(behandlingId).orElse(null);
        if (grunnlag == null) {
            return LocalDateTimeline.empty();
        }
        return switch (vilkårType) {
            case BOSTEDSVILKÅR -> grunnlag.hentBostedTidslinjeVilkårResultat();
            case ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR -> grunnlag.hentLivsoppholdTidslinje();
            case BISTANDSVILKÅR -> grunnlag.hentBistandTidslinje();
            case AKTIVITETSVILKÅR -> grunnlag.hentAktivitetsvilkårTidslinje();
            case FORUTGÅENDE_MEDLEMSKAPSVILKÅRET -> grunnlag.hentForutgåendeMedlemskapTidslinje();
            default -> throw new IllegalArgumentException("Ikke-støttet vilkårtype: " + vilkårType);
        };
    }

    private static LocalDateTimeline<Map<VilkårType, VilkårsvurderingResultat>> tilVilkårTidslinje(LocalDateTimeline<VilkårsvurderingResultat> tidslinje) {
        return tidslinje.mapValue(v -> Map.of(v.vilkårType(), v));
    }

    private static LocalDateSegment<Map<VilkårType, VilkårsvurderingResultat>> slåSammen(
        LocalDateInterval interval,
        LocalDateSegment<Map<VilkårType, VilkårsvurderingResultat>> lhs,
        LocalDateSegment<Map<VilkårType, VilkårsvurderingResultat>> rhs) {
        var kombinert = new LinkedHashMap<VilkårType, VilkårsvurderingResultat>();
        if (lhs != null) {
            kombinert.putAll(lhs.getValue());
        }
        if (rhs != null) {
            kombinert.putAll(rhs.getValue());
        }
        return new LocalDateSegment<>(interval, Map.copyOf(kombinert));
    }

    public void lagreBistandsVurderinger(Long behandlingId, Collection<BistandsvilkårResultatPeriode> nyeVurderinger) {
        var eksisterende = hentEksisterendeGrunnlag(behandlingId);
        var eksisterendeVurderinger = eksisterende
            .flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBistandsvilkårResultatHolder)
            .map(BistandsvilkårResultatHolder::getVurderinger)
            .orElse(Set.of());

        var kombinerte = kombinerBistand(eksisterendeVurderinger, nyeVurderinger);
        var nyHolder = new BistandsvilkårResultatHolder(kombinerte);
        var aktivitetHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAktivitetsvilkårResultatHolder).orElse(null);
        var livsoppholdHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAndreLivsoppholdsytelserResultatHolder).orElse(null);
        var bostedHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBostedsvilkårResultatHolder).orElse(null);
        var medlemskapHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getForutgåendeMedlemskapResultatHolder).orElse(null);
        persister(eksisterende, new AktivitetspengerInngangsvilkårResultatGrunnlag(behandlingId, nyHolder, aktivitetHolder, livsoppholdHolder, bostedHolder, medlemskapHolder));
    }

    public void lagreAktivitetVurderinger(Long behandlingId, Collection<AktivitetsvilkårResultatPeriode> nyeVurderinger) {
        var eksisterende = hentEksisterendeGrunnlag(behandlingId);
        var eksisterendeVurderinger = eksisterende
            .flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAktivitetsvilkårResultatHolder)
            .map(AktivitetsvilkårResultatHolder::getVurderinger)
            .orElse(Set.of());

        var kombinerte = kombinerAktivitet(eksisterendeVurderinger, nyeVurderinger);
        var bistandHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBistandsvilkårResultatHolder).orElse(null);
        var nyHolder = new AktivitetsvilkårResultatHolder(kombinerte);
        var livsoppholdHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAndreLivsoppholdsytelserResultatHolder).orElse(null);
        var bostedHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBostedsvilkårResultatHolder).orElse(null);
        var medlemskapHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getForutgåendeMedlemskapResultatHolder).orElse(null);
        persister(eksisterende, new AktivitetspengerInngangsvilkårResultatGrunnlag(behandlingId, bistandHolder, nyHolder, livsoppholdHolder, bostedHolder, medlemskapHolder));
    }

    public void lagreYtelseVurderinger(Long behandlingId, Collection<AndreLivsoppholdsytelserResultatPeriode> nyeVurderinger) {
        var eksisterende = hentEksisterendeGrunnlag(behandlingId);
        var eksisterendeVurderinger = eksisterende
            .flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAndreLivsoppholdsytelserResultatHolder)
            .map(AndreLivsoppholdsytelserResultatHolder::getVurderinger)
            .orElse(Set.of());

        var kombinerte = kombinerYtelser(eksisterendeVurderinger, nyeVurderinger);
        var bistandHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBistandsvilkårResultatHolder).orElse(null);
        var aktivitetHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAktivitetsvilkårResultatHolder).orElse(null);
        var nyHolder = new AndreLivsoppholdsytelserResultatHolder(kombinerte);
        var bostedHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBostedsvilkårResultatHolder).orElse(null);
        var medlemskapHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getForutgåendeMedlemskapResultatHolder).orElse(null);
        persister(eksisterende, new AktivitetspengerInngangsvilkårResultatGrunnlag(behandlingId, bistandHolder, aktivitetHolder, nyHolder, bostedHolder, medlemskapHolder));
    }

    public void lagreBostedVurderinger(Long behandlingId, Collection<BostedsvilkårResultatPeriode> nyeVurderinger) {
        var eksisterende = hentEksisterendeGrunnlag(behandlingId);
        var eksisterendeVurderinger = eksisterende
            .flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBostedsvilkårResultatHolder)
            .map(BostedsvilkårResultatHolder::getVurderinger)
            .orElse(Set.of());

        var kombinerte = kombinerBosted(eksisterendeVurderinger, nyeVurderinger);
        var bistandHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBistandsvilkårResultatHolder).orElse(null);
        var aktivitetHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAktivitetsvilkårResultatHolder).orElse(null);
        var livsoppholdHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAndreLivsoppholdsytelserResultatHolder).orElse(null);
        var nyHolder = new BostedsvilkårResultatHolder(kombinerte);
        var medlemskapHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getForutgåendeMedlemskapResultatHolder).orElse(null);
        persister(eksisterende, new AktivitetspengerInngangsvilkårResultatGrunnlag(behandlingId, bistandHolder, aktivitetHolder, livsoppholdHolder, nyHolder, medlemskapHolder));
    }

    public void lagreForutgåendeMedlemskapVurderinger(Long behandlingId, Collection<ForutgåendeMedlemskapResultatPeriode> nyeVurderinger) {
        var eksisterende = hentEksisterendeGrunnlag(behandlingId);
        var eksisterendeVurderinger = eksisterende
            .flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getForutgåendeMedlemskapResultatHolder)
            .map(ForutgåendeMedlemskapResultatHolder::getVurderinger)
            .orElse(Set.of());

        var kombinerte = kombinerForutgåendeMedlemskap(eksisterendeVurderinger, nyeVurderinger);
        var bistandHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBistandsvilkårResultatHolder).orElse(null);
        var aktivitetHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAktivitetsvilkårResultatHolder).orElse(null);
        var livsoppholdHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getAndreLivsoppholdsytelserResultatHolder).orElse(null);
        var bostedHolder = eksisterende.flatMap(AktivitetspengerInngangsvilkårResultatGrunnlag::getBostedsvilkårResultatHolder).orElse(null);
        var nyHolder = new ForutgåendeMedlemskapResultatHolder(kombinerte);
        persister(eksisterende, new AktivitetspengerInngangsvilkårResultatGrunnlag(behandlingId, bistandHolder, aktivitetHolder, livsoppholdHolder, bostedHolder, nyHolder));
    }

    public void kopier(Long eksisterendeBehandlingId, Long nyBehandlingId) {
        hentEksisterendeGrunnlag(eksisterendeBehandlingId).ifPresent(eksisterende -> {
            var nyttGrunnlag = new AktivitetspengerInngangsvilkårResultatGrunnlag(
                nyBehandlingId,
                eksisterende.getBistandsvilkårResultatHolder().orElse(null),
                eksisterende.getAktivitetsvilkårResultatHolder().orElse(null),
                eksisterende.getAndreLivsoppholdsytelserResultatHolder().orElse(null),
                eksisterende.getBostedsvilkårResultatHolder().orElse(null),
                eksisterende.getForutgåendeMedlemskapResultatHolder().orElse(null)
            );
            persister(Optional.empty(), nyttGrunnlag);
        });
    }

    private Set<BistandsvilkårResultatPeriode> kombinerBistand(Collection<BistandsvilkårResultatPeriode> eksisterende, Collection<BistandsvilkårResultatPeriode> nye) {
        var eksisterendeTidslinje = tilBistandTidslinje(eksisterende);
        var nyTidslinje = tilBistandTidslinje(nye);
        // Behold eksisterende der nye ikke overlapper, nye tar alltid presedens
        return eksisterendeTidslinje.disjoint(nyTidslinje).crossJoin(nyTidslinje).stream()
            .map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new BistandsvilkårResultatPeriode(periode, v);
            })
            .collect(Collectors.toSet());
    }

    private Set<AktivitetsvilkårResultatPeriode> kombinerAktivitet(Collection<AktivitetsvilkårResultatPeriode> eksisterende, Collection<AktivitetsvilkårResultatPeriode> nye) {
        var eksisterendeTidslinje = tilAktivitetTidslinje(eksisterende);
        var nyTidslinje = tilAktivitetTidslinje(nye);
        // Behold eksisterende der nye ikke overlapper, nye tar alltid presedens
        return eksisterendeTidslinje.disjoint(nyTidslinje).crossJoin(nyTidslinje).stream()
            .map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new AktivitetsvilkårResultatPeriode(periode, v);
            })
            .collect(Collectors.toSet());
    }

    private Set<AndreLivsoppholdsytelserResultatPeriode> kombinerYtelser(Collection<AndreLivsoppholdsytelserResultatPeriode> eksisterende, Collection<AndreLivsoppholdsytelserResultatPeriode> nye) {
        var eksisterendeTidslinje = tilLivsoppholdTidslinje(eksisterende);
        var nyTidslinje = tilLivsoppholdTidslinje(nye);
        return eksisterendeTidslinje.disjoint(nyTidslinje).crossJoin(nyTidslinje).stream()
            .map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new AndreLivsoppholdsytelserResultatPeriode(periode, v);
            })
            .collect(Collectors.toSet());
    }

    private static LocalDateTimeline<BistandsvilkårResultatPeriode> tilBistandTidslinje(Collection<BistandsvilkårResultatPeriode> vurderinger) {
        return new LocalDateTimeline<>(vurderinger.stream()
            .map(v -> new LocalDateSegment<>(v.getPeriode().getFomDato(), v.getPeriode().getTomDato(), v))
            .toList());
    }

    private static LocalDateTimeline<AktivitetsvilkårResultatPeriode> tilAktivitetTidslinje(Collection<AktivitetsvilkårResultatPeriode> vurderinger) {
        return new LocalDateTimeline<>(vurderinger.stream()
            .map(v -> new LocalDateSegment<>(v.getPeriode().getFomDato(), v.getPeriode().getTomDato(), v))
            .toList());
    }

    private static LocalDateTimeline<AndreLivsoppholdsytelserResultatPeriode> tilLivsoppholdTidslinje(Collection<AndreLivsoppholdsytelserResultatPeriode> vurderinger) {
        return new LocalDateTimeline<>(vurderinger.stream()
            .map(v -> new LocalDateSegment<>(v.getPeriode().getFomDato(), v.getPeriode().getTomDato(), v))
            .toList());
    }

    private List<BostedsvilkårResultatPeriode> kombinerBosted(
        Collection<BostedsvilkårResultatPeriode> eksisterende,
        Collection<BostedsvilkårResultatPeriode> nye) {
        var eksisterendeTidslinje = tilBostedTidslinje(eksisterende);
        var nyTidslinje = tilBostedTidslinje(nye);
        return eksisterendeTidslinje.disjoint(nyTidslinje).crossJoin(nyTidslinje).stream()
            .map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new BostedsvilkårResultatPeriode(periode, v);
            })
            .toList();
    }

    private static LocalDateTimeline<BostedsvilkårResultatPeriode> tilBostedTidslinje(Collection<BostedsvilkårResultatPeriode> vurderinger) {
        return new LocalDateTimeline<>(vurderinger.stream()
            .map(v -> new LocalDateSegment<>(v.getPeriode().getFomDato(), v.getPeriode().getTomDato(), v))
            .toList());
    }

    private Set<ForutgåendeMedlemskapResultatPeriode> kombinerForutgåendeMedlemskap(Collection<ForutgåendeMedlemskapResultatPeriode> eksisterende, Collection<ForutgåendeMedlemskapResultatPeriode> nye) {
        var eksisterendeTidslinje = tilForutgåendeMedlemskapTidslinje(eksisterende);
        var nyTidslinje = tilForutgåendeMedlemskapTidslinje(nye);
        return eksisterendeTidslinje.disjoint(nyTidslinje).crossJoin(nyTidslinje).stream()
            .map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new ForutgåendeMedlemskapResultatPeriode(periode, v);
            })
            .collect(Collectors.toSet());
    }

    private static LocalDateTimeline<ForutgåendeMedlemskapResultatPeriode> tilForutgåendeMedlemskapTidslinje(Collection<ForutgåendeMedlemskapResultatPeriode> vurderinger) {
        return new LocalDateTimeline<>(vurderinger.stream()
            .map(v -> new LocalDateSegment<>(v.getPeriode().getFomDato(), v.getPeriode().getTomDato(), v))
            .toList());
    }

    private void persister(Optional<AktivitetspengerInngangsvilkårResultatGrunnlag> eksisterendeGrunnlag, AktivitetspengerInngangsvilkårResultatGrunnlag nyttGrunnlag) {
        if (eksisterendeGrunnlag.isPresent()
            && eksisterendeGrunnlag.get().getBehandlingId().equals(nyttGrunnlag.getBehandlingId())
            && eksisterendeGrunnlag.get().isAktiv() == nyttGrunnlag.isAktiv()
            && eksisterendeGrunnlag.get().equals(nyttGrunnlag)) {
            log.info("AktivitetspengerInngangsvilkårResultatGrunnlag er uendret, så ingenting å lagre.");
            return;
        }
        eksisterendeGrunnlag.ifPresent(this::deaktiverEksisterende);
        entityManager.persist(nyttGrunnlag);
        entityManager.flush();
    }

    private void deaktiverEksisterende(AktivitetspengerInngangsvilkårResultatGrunnlag grunnlag) {
        grunnlag.deaktiver();
        entityManager.persist(grunnlag);
        entityManager.flush();
    }

    public void fjernResultatForPerioder(long behandlingId, Map<VilkårType, NavigableSet<DatoIntervallEntitet>> perioderSomFjernes) {
        Map<VilkårType, LocalDateTimeline<Boolean>> tidslinjer = perioderSomFjernes.entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, e -> TidslinjeUtil.tilTidslinje(e.getValue())));
        fjernResultatForTidslinjer(behandlingId, tidslinjer);
    }

    public void fjernResultatForTidslinjer(long behandlingId, Map<VilkårType, LocalDateTimeline<Boolean>> perioderSomFjernes) {
        var eksisterendeGrunnlagOpt = hentEksisterendeGrunnlag(behandlingId);
        if (eksisterendeGrunnlagOpt.isEmpty()) {
            log.info("Har ikke eksisterende grunnlag, så ingenting kan fjernes.");
            return;
        }
        if (perioderSomFjernes.values().stream().allMatch(LocalDateTimeline::isEmpty)) {
            log.info("Ingen perioder som skal fjernes, så ingenting å gjøre.");
            return;
        }
        AktivitetspengerInngangsvilkårResultatGrunnlag eksisterendeGrunnlag = eksisterendeGrunnlagOpt.get();
        BostedsvilkårResultatHolder bostedVilkårHolder = fjernPerioderForBostedVilkår(eksisterendeGrunnlag, perioderSomFjernes.getOrDefault(VilkårType.BOSTEDSVILKÅR, LocalDateTimeline.empty()));
        BistandsvilkårResultatHolder bistandsvilkårResultatHolder = fjernPerioderForBistandsVilkår(eksisterendeGrunnlag, perioderSomFjernes.getOrDefault(VilkårType.BISTANDSVILKÅR, LocalDateTimeline.empty()));
        AktivitetsvilkårResultatHolder aktivitetsvilkårResultatHolder = fjernPerioderForAktivitetsVilkår(eksisterendeGrunnlag, perioderSomFjernes.getOrDefault(VilkårType.AKTIVITETSVILKÅR, LocalDateTimeline.empty()));
        AndreLivsoppholdsytelserResultatHolder livsoppholdYtelser = fjernPerioderForLivsoppholdYtelserVilkår(eksisterendeGrunnlag, perioderSomFjernes.getOrDefault(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR, LocalDateTimeline.empty()));
        ForutgåendeMedlemskapResultatHolder medlemskapHolder = fjernPerioderForForutgåendeMedlemskap(eksisterendeGrunnlag, perioderSomFjernes.getOrDefault(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET, LocalDateTimeline.empty()));

        persister(eksisterendeGrunnlagOpt, new AktivitetspengerInngangsvilkårResultatGrunnlag(behandlingId, bistandsvilkårResultatHolder, aktivitetsvilkårResultatHolder, livsoppholdYtelser, bostedVilkårHolder, medlemskapHolder));
    }

    private static ForutgåendeMedlemskapResultatHolder fjernPerioderForForutgåendeMedlemskap(AktivitetspengerInngangsvilkårResultatGrunnlag eksisterende, LocalDateTimeline<Boolean> perioderSomSkalFjernes) {
        var eksisterendeVurderingerTidslinje = tilForutgåendeMedlemskapTidslinje(eksisterende.getForutgåendeMedlemskapResultatHolder()
            .map(ForutgåendeMedlemskapResultatHolder::getVurderinger)
            .orElse(Set.of()));
        if (eksisterendeVurderingerTidslinje.intersects(perioderSomSkalFjernes)) {
            var oppdaterte = eksisterendeVurderingerTidslinje.disjoint(perioderSomSkalFjernes).segmenter().stream().map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new ForutgåendeMedlemskapResultatPeriode(periode, v);
            }).collect(Collectors.toSet());
            return new ForutgåendeMedlemskapResultatHolder(oppdaterte);
        } else {
            log.info("Ingen perioder å fjerne fra vilkårresultat i grunnlaget for forutgående medlemskap.");
            return eksisterende.getForutgåendeMedlemskapResultatHolder().orElse(null);
        }
    }

    private static BostedsvilkårResultatHolder fjernPerioderForBostedVilkår(AktivitetspengerInngangsvilkårResultatGrunnlag eksisterende, LocalDateTimeline<Boolean> perioderSomSkalFjernes) {
        var eksisterendeVurderingerTidslinje = tilBostedTidslinje(eksisterende.getBostedsvilkårResultatHolder()
            .map(BostedsvilkårResultatHolder::getVurderinger)
            .orElse(Set.of()));

        if (eksisterendeVurderingerTidslinje.intersects(perioderSomSkalFjernes)) {
            var oppdaterte = eksisterendeVurderingerTidslinje.disjoint(perioderSomSkalFjernes).segmenter().stream().map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new BostedsvilkårResultatPeriode(periode, v);
            }).collect(Collectors.toSet());
            return new BostedsvilkårResultatHolder(oppdaterte);
        } else {
            log.info("Ingen perioder å fjerne fra vilkårresultat i grunnlaget for bostedsvilkår.");
            return eksisterende.getBostedsvilkårResultatHolder().orElse(null);
        }
    }

    private static BistandsvilkårResultatHolder fjernPerioderForBistandsVilkår(AktivitetspengerInngangsvilkårResultatGrunnlag eksisterende, LocalDateTimeline<Boolean> perioderSomSkalFjernes) {
        var eksisterendeVurderingerTidslinje = tilBistandTidslinje(eksisterende.getBistandsvilkårResultatHolder()
            .map(BistandsvilkårResultatHolder::getVurderinger)
            .orElse(Set.of()));

        if (eksisterendeVurderingerTidslinje.intersects(perioderSomSkalFjernes)) {
            var oppdaterte = eksisterendeVurderingerTidslinje.disjoint(perioderSomSkalFjernes).segmenter().stream().map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new BistandsvilkårResultatPeriode(periode, v);
            }).collect(Collectors.toSet());
            return new BistandsvilkårResultatHolder(oppdaterte);
        } else {
            log.info("Ingen perioder å fjerne fra vilkårresultat i grunnlaget for bistandsvilkår.");
            return eksisterende.getBistandsvilkårResultatHolder().orElse(null);
        }
    }

    private static AktivitetsvilkårResultatHolder fjernPerioderForAktivitetsVilkår(AktivitetspengerInngangsvilkårResultatGrunnlag eksisterende, LocalDateTimeline<Boolean> perioderSomSkalFjernes) {
        var eksisterendeVurderingerTidslinje = tilAktivitetTidslinje(eksisterende.getAktivitetsvilkårResultatHolder()
            .map(AktivitetsvilkårResultatHolder::getVurderinger)
            .orElse(Set.of()));
        if (eksisterendeVurderingerTidslinje.intersects(perioderSomSkalFjernes)) {
            var oppdaterte = eksisterendeVurderingerTidslinje.disjoint(perioderSomSkalFjernes).segmenter().stream().map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new AktivitetsvilkårResultatPeriode(periode, v);
            }).collect(Collectors.toSet());
            return new AktivitetsvilkårResultatHolder(oppdaterte);
        } else {
            log.info("Ingen perioder å fjerne fra vilkårresultat i grunnlaget for aktivitetsvilkår.");
            return eksisterende.getAktivitetsvilkårResultatHolder().orElse(null);
        }
    }

    private static AndreLivsoppholdsytelserResultatHolder fjernPerioderForLivsoppholdYtelserVilkår(AktivitetspengerInngangsvilkårResultatGrunnlag eksisterende, LocalDateTimeline<Boolean> perioderSomSkalFjernes) {
        var eksisterendeVurderingerTidslinje = tilLivsoppholdTidslinje(eksisterende.getAndreLivsoppholdsytelserResultatHolder()
            .map(AndreLivsoppholdsytelserResultatHolder::getVurderinger)
            .orElse(Set.of()));
        if (eksisterendeVurderingerTidslinje.intersects(perioderSomSkalFjernes)) {
            var oppdaterte = eksisterendeVurderingerTidslinje.disjoint(perioderSomSkalFjernes).segmenter().stream().map(seg -> {
                var periode = DatoIntervallEntitet.fraOgMedTilOgMed(seg.getFom(), seg.getTom());
                var v = seg.getValue();
                return v.getPeriode().equals(periode) ? v : new AndreLivsoppholdsytelserResultatPeriode(periode, v);
            }).collect(Collectors.toSet());
            return new AndreLivsoppholdsytelserResultatHolder(oppdaterte);
        } else {
            log.info("Ingen perioder å fjerne fra vilkårresultat i grunnlaget for andre livsoppholdsytelser.");
            return eksisterende.getAndreLivsoppholdsytelserResultatHolder().orElse(null);
        }
    }
}
