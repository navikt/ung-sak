package no.nav.ung.sak.formidling.dokarkiv.dto;

import no.nav.ung.kodeverk.behandling.BehandlingTema;
import no.nav.ung.sak.formidling.bestilling.JournalpostType;

import java.time.LocalDateTime;
import java.util.List;

public class OpprettJournalpostRequestBuilder {
    private JournalpostType journalpostType;
    private OpprettJournalpostRequest.AvsenderMottaker avsenderMottaker;
    private OpprettJournalpostRequest.Bruker bruker;
    private String tema;
    private BehandlingTema behandlingstema;
    private String tittel;
    private String kanal;
    private LocalDateTime datoMottatt;
    private String journalfoerendeEnhet;
    private String eksternReferanseId;
    private List<OpprettJournalpostRequest.Tilleggsopplysning> tilleggsopplysninger;
    private OpprettJournalpostRequest.Sak sak;
    private List<OpprettJournalpostRequest.Dokument> dokumenter;

    public OpprettJournalpostRequestBuilder journalpostType(JournalpostType journalpostType) {
        this.journalpostType = journalpostType;
        return this;
    }

    public OpprettJournalpostRequestBuilder avsenderMottaker(OpprettJournalpostRequest.AvsenderMottaker avsenderMottaker) {
        this.avsenderMottaker = avsenderMottaker;
        return this;
    }

    public OpprettJournalpostRequestBuilder bruker(OpprettJournalpostRequest.Bruker bruker) {
        this.bruker = bruker;
        return this;
    }

    public OpprettJournalpostRequestBuilder tema(String tema) {
        this.tema = tema;
        return this;
    }

    public OpprettJournalpostRequestBuilder behandlingstema(BehandlingTema behandlingstema) {
        this.behandlingstema = behandlingstema;
        return this;
    }

    public OpprettJournalpostRequestBuilder tittel(String tittel) {
        this.tittel = tittel;
        return this;
    }

    public OpprettJournalpostRequestBuilder kanal(String kanal) {
        this.kanal = kanal;
        return this;
    }

    public OpprettJournalpostRequestBuilder datoMottatt(LocalDateTime datoMottatt) {
        this.datoMottatt = datoMottatt;
        return this;
    }

    public OpprettJournalpostRequestBuilder journalfoerendeEnhet(String journalfoerendeEnhet) {
        this.journalfoerendeEnhet = journalfoerendeEnhet;
        return this;
    }

    public OpprettJournalpostRequestBuilder eksternReferanseId(String eksternReferanseId) {
        this.eksternReferanseId = eksternReferanseId;
        return this;
    }

    public OpprettJournalpostRequestBuilder tilleggsopplysninger(List<OpprettJournalpostRequest.Tilleggsopplysning> tilleggsopplysninger) {
        this.tilleggsopplysninger = tilleggsopplysninger;
        return this;
    }

    public OpprettJournalpostRequestBuilder sak(OpprettJournalpostRequest.Sak sak) {
        this.sak = sak;
        return this;
    }

    public OpprettJournalpostRequestBuilder dokumenter(List<OpprettJournalpostRequest.Dokument> dokumenter) {
        this.dokumenter = dokumenter;
        return this;
    }

    public OpprettJournalpostRequest build() {
        String offisiellKode = behandlingstema != null ? behandlingstema.getOffisiellKode() : null;
        return new OpprettJournalpostRequest(journalpostType.name(), avsenderMottaker, bruker, tema, offisiellKode, tittel, kanal, datoMottatt, journalfoerendeEnhet, eksternReferanseId, tilleggsopplysninger, sak, dokumenter);
    }
}
