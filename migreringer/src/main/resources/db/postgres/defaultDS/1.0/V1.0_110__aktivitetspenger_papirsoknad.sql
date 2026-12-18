create table avp_papirsoknad
(
    id uuid primary key,
    fagsak_id bigint not null references fagsak (id),
    original_journalpost_id varchar(100) not null unique,
    strukturert_journalpost_id varchar(100) unique,
    startdato date not null,
    mottatt_tidspunkt timestamp(3) not null,
    innsendt_tidspunkt timestamp(3),
    opplysninger text,
    status varchar(50) not null,
    versjon bigint not null default 0,
    opprettet_av varchar(20) not null,
    opprettet_tid timestamp(3) not null,
    endret_av varchar(20),
    endret_tid timestamp(3),
    constraint chk_avp_papirsoknad_innhold check (
        (opplysninger is null and innsendt_tidspunkt is null)
        or (opplysninger is not null and innsendt_tidspunkt is not null)
    )
);

create index idx_avp_papirsoknad_fagsak on avp_papirsoknad (fagsak_id);

comment on table avp_papirsoknad is 'Registrering og uforanderlige innsendte opplysninger fra papirsøknad om aktivitetspenger.';
comment on column avp_papirsoknad.mottatt_tidspunkt is 'Opprinnelig mottakstidspunkt fra papiroriginalens journalpost, ikke tidspunkt for punsjing.';
comment on column avp_papirsoknad.opplysninger is 'Versjonert JSON med innsendte skjemasvar. Endres ikke etter innsending.';
