package no.nav.ung.sak.behandlingslager.formidling;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Entities;
import org.jsoup.safety.Safelist;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renser HTML før lagring for å unngå ikke-støttede tegn og html-elementer
 */
public class XhtmlBrevRenser {

    private final static Logger LOG = LoggerFactory.getLogger(XhtmlBrevRenser.class);

    private static final Document.OutputSettings XHTML_SETTINGS = new Document.OutputSettings()
        .syntax(Document.OutputSettings.Syntax.xml)
        .charset(StandardCharsets.UTF_8)
        .prettyPrint(false);

    private static final Safelist SAFELIST = Safelist.none()
        .addTags(
            "b", "em", "i", "strong", "u", "br", "li", "ol", "p", "ul", "h1", "h2", "h3", "a"
        )
        .addAttributes("a", "href", "title")
        .addProtocols("a", "href", "http", "https");

    private static final Pattern CDATA_PATTERN = Pattern.compile("<!\\[CDATA\\[(.*?)(?:\\]\\]>|\\z)", Pattern.DOTALL);

    public static String rens(String input) {
        Objects.requireNonNull(input, "Input må være satt");
        String rensetHtml = Jsoup.clean(normaliserCdata(input), "", SAFELIST, XHTML_SETTINGS);
        loggHvisRenset(input, rensetHtml);
        return rensetHtml;
    }

    public static String normaliserCdata(String input) {
        Matcher matcher = CDATA_PATTERN.matcher(input);
        StringBuilder normalisert = new StringBuilder(input.length());
        while (matcher.find()) {
            String cdataInnhold = Entities.escape(matcher.group(1));
            matcher.appendReplacement(normalisert, Matcher.quoteReplacement(cdataInnhold));
        }
        matcher.appendTail(normalisert);
        return normalisert.toString();
    }

    private static void loggHvisRenset(String input, String rensetHtml) {
        var original = Jsoup.parseBodyFragment(input);
        var renset = Jsoup.parseBodyFragment(rensetHtml);
        int orgAntallElementer = original.select("*").size();
        int cleanedAntallElementer = renset.select("*").size();
        if (orgAntallElementer != cleanedAntallElementer) {
            LOG.warn("Rensing endret antall elementer i original! Antall elementer i original: {}, antall i renset: {}", orgAntallElementer, cleanedAntallElementer);
        }
    }

}
