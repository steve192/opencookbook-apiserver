package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.sterul.opencookbookapiserver.controllers.shopping.live.LiveListeners;
import com.sterul.opencookbookapiserver.entities.instance.SignupMode;
import com.sterul.opencookbookapiserver.services.google.GoogleClients;
import com.sterul.opencookbookapiserver.services.instance.InstanceOverview;

/** The configuration overview. Never carries a secret: no SMTP credentials, no ML token, no JWT data. */
public record AdminInstanceResponse(
        String version,
        int apiLevel,
        InstanceUrl instanceUrl,
        Registration registration,
        Mail mail,
        Features features,
        Services services,
        Legal legal,
        Limits limits,
        GoogleClients googleSignIn,
        Retention retention,
        LiveUpdates liveUpdates,
        OpenFoodFacts openFoodFacts) {

    public record InstanceUrl(String configured, String effective) {
    }

    public record Registration(SignupMode signupMode, InstanceOverview.Confirmation confirmation) {
    }

    /** @param configured an SMTP host is set; mail is only sent when it is enabled as well, which needs the instance address */
    public record Mail(boolean configured, boolean enabled, String host, Integer port, String protocol,
            Boolean startTls, String from) {
    }

    public record Features(boolean sharing, boolean households, boolean apiKeys, Scan recipeScan,
            Scan ingredientScan, Scan packageScan, boolean publicTools) {
    }

    public record Scan(boolean configured, boolean enabled) {
    }

    public record Services(String recipeImportUrl, String scanServiceUrl) {
    }

    public record Legal(String directory, List<LegalDocument> documents) {
    }

    /** @param document as in the legal api's path: terms, privacy, imprint */
    public record LegalDocument(String document, boolean published) {
    }

    public record Limits(long maxUploadMb, long maxImageMb) {
    }

    /** @param exported the day of the data in use; null, like the count, while there is none */
    public record OpenFoodFacts(boolean enabled, LocalDate exported, Integer products) {
    }

    /** @param inactiveAccountMonths 0 when accounts are never deleted for disuse */
    public record Retention(int inactiveAccountMonths) {
    }

    /**
     * Open shopping list connections at this moment; null counts when live updates are off.
     *
     * @param maxConnections what the server accepts at once, ordinary requests included; a proxy may stop earlier
     */
    public record LiveUpdates(boolean enabled, Long connections, Long people, Long lists, int maxConnections) {

        public static LiveUpdates of(Optional<LiveListeners.Use> use, int maxConnections) {
            return use
                    .map(open -> new LiveUpdates(true, open.connections(), open.people(), open.lists(), maxConnections))
                    .orElse(new LiveUpdates(false, null, null, null, maxConnections));
        }
    }

    public static AdminInstanceResponse of(InstanceOverview overview, LiveUpdates liveUpdates) {
        var mail = overview.mail();
        var features = overview.features();
        return new AdminInstanceResponse(
                overview.version(),
                overview.apiLevel(),
                new InstanceUrl(overview.instanceUrl().configured(), overview.instanceUrl().effective()),
                new Registration(overview.registration().signupMode(), overview.registration().confirmation()),
                new Mail(mail.configured(), mail.enabled(), mail.host(), mail.port(), mail.protocol(), mail.startTls(),
                        mail.from()),
                new Features(features.sharing(), features.households(), features.apiKeys(),
                        new Scan(features.scanningConfigured(), features.recipeScanEnabled()),
                        new Scan(features.scanningConfigured(), features.ingredientScanEnabled()),
                        new Scan(features.scanningConfigured(), features.packageScanEnabled()),
                        features.publicTools()),
                new Services(overview.services().recipeImportUrl(), overview.services().scanServiceUrl()),
                new Legal(overview.legal().directory(), overview.legal().documents().stream()
                        .map(state -> new LegalDocument(state.document().getPathSegment(), state.published()))
                        .toList()),
                new Limits(overview.limits().maxUploadMb(), overview.limits().maxImageMb()),
                overview.googleSignIn(),
                new Retention(overview.retention().inactiveAccountMonths()),
                liveUpdates,
                new OpenFoodFacts(overview.openFoodFacts().enabled(), overview.openFoodFacts().exported(),
                        overview.openFoodFacts().products()));
    }
}
