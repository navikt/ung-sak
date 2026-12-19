create sequence seq_f_medlemskap_resultat_holder increment by 50 minvalue 1000000;
create sequence seq_f_medlemskap_resultat_periode increment by 50 minvalue 1000000;

create table f_medlemskap_resultat_holder
(
    id            bigint                                 not null primary key,
    opprettet_av  varchar(20)  default 'VL'              not null,
    opprettet_tid timestamp(3) default current_timestamp not null,
    endret_av     varchar(20),
    endret_tid    timestamp(3)
);

create table f_medlemskap_resultat_periode
(
    id                              bigint                                              not null primary key,
    f_medlemskap_resultat_holder_id bigint references f_medlemskap_resultat_holder (id) not null,
    periode                         daterange                                           not null,
    godkjent                        boolean                                             not null,
    ikke_oppfylt_aarsak             varchar(100),
    manuell_vurdering               boolean                                             not null,
    begrunnelse                     text,
    fritekst_vurdering_brev         text,
    vurdert_av                      varchar(100)                                        not null,
    vurdert_tidspunkt               timestamp(3)                                        not null,
    skal_sende_varsel               boolean                                             not null,
    regel_input                     text,
    regel_evaluering                text,
    opprettet_av                    varchar(20)  default 'VL'                           not null,
    opprettet_tid                   timestamp(3) default current_timestamp              not null,
    endret_av                       varchar(20),
    endret_tid                      timestamp(3)
);

comment on table f_medlemskap_resultat_periode is 'Periodisert vurdering av forutgående medlemskap.';

create index idx_f_medlemskap_resultat_periode_holder on f_medlemskap_resultat_periode (f_medlemskap_resultat_holder_id);

alter table gr_akt_inngangsvilkaar_res
    add column f_medlemskap_resultat_holder_id bigint references f_medlemskap_resultat_holder (id);
