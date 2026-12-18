-- Tilbakerulling krever at kolonnen gjenopprettes; slettet innhold kan ikke gjenopprettes uten backup.
alter table avp_papirsoknad drop constraint chk_avp_papirsoknad_innhold;
alter table avp_papirsoknad drop column opplysninger;

comment on table avp_papirsoknad is 'Registrering og journalpostreferanser for papirsøknad om aktivitetspenger.';
