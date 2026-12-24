package com.sterul.opencookbookapiserver.services.languages;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;

import lombok.extern.slf4j.Slf4j;

/**
 * Which of the server's languages a user gets: mails, catalogue names, matching, suggestions and parsing all follow
 * it. The server's languages are the catalogue's; each also has its mail bundle and language files.
 *
 * There are two questions here and they have different answers. Writing to an account, the
 * account's own language wins, because a mail is usually composed long after the request that
 * caused it: a password reset lands in an inbox, not in a browser. Writing outside any account,
 * all there is to go on is what the client asked for.
 */
@Component
@Slf4j
public class UserLanguages {

    /**
     * What an account that has never expressed a preference gets. English rather than the
     * server's locale: an operator's machine settings say nothing about who reads the mail.
     */
    public static final Locale DEFAULT = Locale.ENGLISH;

    private final List<Locale> supported;

    public UserLanguages(CatalogueDatasetReader datasetReader) {
        this.supported = datasetReader.manifest().languages().stream().map(Locale::forLanguageTag).toList();
    }

    /**
     * The language this account gets its mails, food names and readings in: what it last told us, else
     * what the client asking right now wants, else the default.
     */
    public Locale forUser(CookpalUser user) {
        return supported(user.getLanguage()).orElseGet(this::forCurrentRequest);
    }

    /**
     * The language for a request with no account behind it, taken from the client's Accept-Language.
     */
    public Locale forCurrentRequest() {
        return fromCurrentRequest().orElse(DEFAULT);
    }

    /**
     * What the client actually asked for, empty when it asked for nothing or for nothing we
     * have. Kept apart from {@link #forCurrentRequest()} so that storing a preference can tell
     * "this client wants English" from "this client said nothing": only the first is worth
     * writing down.
     */
    public Optional<Locale> fromCurrentRequest() {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            // A cron job or a test, with no browser anywhere in sight.
            return Optional.empty();
        }
        return fromAcceptLanguage(servletAttributes.getRequest().getHeader("Accept-Language"));
    }

    /**
     * The best supported match for an Accept-Language header, quality values and all, so that
     * "de-AT,de;q=0.9,en;q=0.5" finds German rather than falling through to the default.
     */
    public Optional<Locale> fromAcceptLanguage(String header) {
        if (header == null || header.isBlank()) {
            return Optional.empty();
        }
        try {
            var ranges = Locale.LanguageRange.parse(header);
            return Optional.ofNullable(Locale.lookup(ranges, supported));
        } catch (IllegalArgumentException _) {
            // A malformed header is a client's problem, not a reason to fail the request.
            log.debug("Ignoring unparseable Accept-Language header '{}'", header);
            return Optional.empty();
        }
    }

    /**
     * The server language a stored language tag refers to, empty when there is none, as for a tag
     * of a language this server no longer has.
     */
    public Optional<Locale> supported(String languageTag) {
        if (languageTag == null || languageTag.isBlank()) {
            return Optional.empty();
        }
        var wanted = Locale.forLanguageTag(languageTag).getLanguage();
        return supported.stream()
                .filter(candidate -> candidate.getLanguage().equals(wanted))
                .findFirst();
    }
}
