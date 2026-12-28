-- behandling_merknad: én rad per merknadstype (samme modell som k9-sak). Tabellen er tom, så ingen data migreres.
alter table behandling_merknad add column merknad_type_kode varchar(50) not null;
alter table behandling_merknad add column manuelt_registrert boolean not null;
alter table behandling_merknad alter column fritekst set not null;
alter table behandling_merknad drop column hastesak;

create unique index uidx_behandling_merknad_unik_aktiv on behandling_merknad (behandling_id, merknad_type_kode) where aktiv = true;

comment on column behandling_merknad.merknad_type_kode is 'Type merknad, se MerknadType';
comment on column behandling_merknad.manuelt_registrert is 'Om merknaden er registrert manuelt av saksbehandler/veileder';

create table fagsak_merknad
(
    id                 bigint                              not null primary key,
    fagsak_id          bigint                              not null,
    aktiv              boolean      default true           not null,
    fritekst           varchar(2000)                       not null,
    merknad_type       varchar(100)                        not null,
    manuelt_registrert boolean                             not null,
    versjon            bigint       default 0              not null,
    opprettet_av       varchar(20)  default 'VL'           not null,
    opprettet_tid      timestamp(3) default localtimestamp not null,
    endret_av          varchar(20),
    endret_tid         timestamp(3),
    constraint fk_fagsak_merknad_1 foreign key (fagsak_id) references fagsak (id)
);

create index idx_fagsak_merknad_1 on fagsak_merknad (fagsak_id);
create unique index uidx_fagsak_merknad_unik_aktiv on fagsak_merknad (fagsak_id, merknad_type) where aktiv = true;

create sequence if not exists seq_fagsak_merknad increment by 50 minvalue 1000000;

comment on table fagsak_merknad is 'Merknader på fagsak som brukes i produksjonsstyring (LOS)';
comment on column fagsak_merknad.merknad_type is 'Type merknad, se MerknadType';
comment on column fagsak_merknad.manuelt_registrert is 'Om merknaden er registrert manuelt av saksbehandler/veileder';
