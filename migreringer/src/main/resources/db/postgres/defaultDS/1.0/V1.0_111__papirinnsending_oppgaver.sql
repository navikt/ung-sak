alter table avp_papirsoknad alter column fagsak_id drop not null;
alter table avp_papirsoknad alter column startdato drop not null;
alter table avp_papirsoknad add column aktoer_id varchar(50);
alter table avp_papirsoknad add column oppgavestatus varchar(20) not null default 'AAPEN';
alter table avp_papirsoknad add column event_versjon bigint not null default 0;
alter table avp_papirsoknad add constraint chk_avp_papirsoknad_oppgavestatus
    check (oppgavestatus in ('AAPEN', 'LUKKET'));
alter table avp_papirsoknad add constraint chk_avp_papirsoknad_sak
    check ((fagsak_id is null and startdato is null and aktoer_id is not null)
        or (fagsak_id is not null and startdato is not null));

comment on column avp_papirsoknad.oppgavestatus is 'Punsjeoppgaven er aapen frem til strukturert soknad er mottatt i ung-sak.';
comment on column avp_papirsoknad.event_versjon is 'Monotont stigende versjon av oppgavehendelser per registrering.';
