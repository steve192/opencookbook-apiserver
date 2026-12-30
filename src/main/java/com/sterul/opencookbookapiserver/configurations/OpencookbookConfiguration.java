package com.sterul.opencookbookapiserver.configurations;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.convert.DurationUnit;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Everything about this instance that an operator can set.
 */
@ConfigurationProperties(prefix = "opencookbook")
@Getter
@Setter
public class OpencookbookConfiguration {


    /**
     * Public address of this instance, without the {@code /app} the web app is served under (e.g. https://cookbook.example.com)
     */
    private String instanceURL = "";

    /**
     * Upload directory for images and co
     */
    private String uploadDir = "";

    /**
     * Directory for image thumbnails
     */
    private String thumbnailDir = "";

    /**
     * Maximum image size for image uploads in bytes
     */
    private Long maxImageSize;

    /**
     * How long a sign in lasts without being used; a plain number counts as seconds. Every use moves it forward.
     */
    @DurationUnit(ChronoUnit.SECONDS)
    private Duration refreshTokenDuration;

    /**
     * How long an access token (JWT) is valid; a plain number counts as seconds.
     */
    @DurationUnit(ChronoUnit.SECONDS)
    private Duration jwtDuration;

    /**
     * Url of recipe scraper service
     */
    private String recipeScaperServiceUrl;

    /**
     * SMTP Host. Empty means this instance sends no mail: signups wait for an administrator, and
     * invitation and password reset links are handed over from the admin panel.
     */
    private String smtpHost = "";

    /**
     * SMTP Port
     */
    private Integer smtpPort = 465;

    /**
     * SMTP Username
     */
    private String smtpUsername = "";

    /**
     * SMTP Password
     */
    private String smtpPassword = "";

    /**
     * SMTP Protocol (SMTP/SMTPS)
     */
    private String smtpProtocol = "smtps";

    /**
     * Use start tls? (true/false)
     */
    private String smtpStartTLS = "false";

    /**
     * Email address from which mails are sent from
     */
    private String mailFrom = "";

    /**
     * The directory holding {@code terms.html}, {@code privacy.html} and {@code imprint.html}.
     * A missing or empty file shows a placeholder.
     */
    private String legalDirectory = "";

    /**
     * The width thumbnails are scaled down to (height is calculated by preserving width/height ratio)
     */
    private int imageScaleWidth = 1200;
    /**
     * The width images are scaled down to (height is calculated by preserving width/height ratio)
     */
    private int imageThumbnailScaleWidth = 512;

    /**
     * Settings for recipe sharing
     */
    private Sharing sharing = new Sharing();

    /** Shared cookbooks and shared weekplans. */
    private Households households = new Households();

    /**
     * What may be done by somebody who is not signed in yet.
     */
    private Auth auth = new Auth();

    /** The shipped food catalogue. */
    private Catalogue catalogue = new Catalogue();

    /** Shopping lists. */
    private Shopping shopping = new Shopping();

    /** Long-lived keys for headless clients such as Home Assistant. */
    private ApiKeys apiKeys = new ApiKeys();

    /** Deleting accounts nobody uses any more. */
    private Retention retention = new Retention();

    /** Backups an administrator takes or schedules. */
    private Backup backup = new Backup();

    /** Voice models for spoken commands, which the app downloads from this server. */
    private VoiceModels voiceModels = new VoiceModels();

    /** Packaged foods from Open Food Facts, for the food diary. */
    private OpenFoodFacts openFoodFacts = new OpenFoodFacts();

    /** The budgets of the rate limit tiers. */
    private RateLimits rateLimits = new RateLimits();

    /** The kitchen tools: calculators and the seasonal calendar. */
    private Tools tools = new Tools();

    /**
     * Connection to the machine learning subsystem. Leaving the url empty is how an instance
     * says it has none, and every feature that would need one disappears rather than failing.
     */
    private Ml ml = new Ml();

    /**
     * The optional machine learning subsystem: a separate service that runs OCR and, later,
     * other model-backed work. It is reached with an api token held only here, so the app
     * never learns that it exists.
     */
    @Getter
    @Setter
    public static class Ml {

        /**
         * Where the subsystem is reachable (e.g. https://ml.cookpal.io). Empty means this
         * instance has no subsystem, which is the default and a supported way to run cookpal.
         */
        private String serviceUrl = "";

        /**
         * The api token issued for this instance. Never leaves the server.
         */
        private String apiToken = "";

        /**
         * How long to wait for a connection to the subsystem before giving up.
         */
        private int connectTimeoutSeconds = 5;

        /**
         * How long a single request to the subsystem may take. Submitting an image is the
         * slow one, because the bytes travel with it.
         */
        private int requestTimeoutSeconds = 30;

        /**
         * How often we ask the subsystem whether a job has finished.
         */
        private int pollIntervalSeconds = 2;

        /**
         * After this long an unfinished job is abandoned. Without it a subsystem that
         * silently loses work would leave a user watching a spinner for ever.
         */
        private int jobTimeoutSeconds = 600;

        /**
         * How long a finished job is kept before it is deleted. Long enough that the app can
         * still collect a result after a restart, short enough that we are not storing
         * everybody's recipes twice.
         */
        private int jobRetentionHours = 24;

        /**
         * How many recipe and ingredient scans one user may start per day. The instance's own allowance with
         * the subsystem is finite and shared, so one user must not be able to spend it.
         */
        private int jobsPerUserPerDay = 20;

        /**
         * Settings for reading a recipe from a photograph.
         */
        private RecipeOcr recipeOcr = new RecipeOcr();

        /**
         * Settings for recognising ingredients in a photograph.
         */
        private IngredientScan ingredientScan = new IngredientScan();

        /**
         * Settings for reading packages: the nutrition table, brand and name.
         */
        private PackageScan packageScan = new PackageScan();

        /**
         * Whether this instance has a subsystem at all. The url is the switch, so that there
         * is no second flag that can disagree with it.
         */
        public boolean isConfigured() {
            return serviceUrl != null && !serviceUrl.isBlank();
        }

        @Getter
        @Setter
        public static class RecipeOcr {

            /**
             * Whether photographed recipes may be imported. Off takes the endpoints away.
             */
            private boolean enabled = true;

            /**
             * How many photographs may make up one recipe.
             */
            private int maxPages = 6;
        }

        @Getter
        @Setter
        public static class IngredientScan {

            /**
             * Whether ingredients may be recognised in photographs. Off takes the endpoint away.
             */
            private boolean enabled = true;
        }

        @Getter
        @Setter
        public static class PackageScan {

            /**
             * Whether packages may be read from photographs. Off, the default as it still misreads
             * too much, takes the endpoints away and hides it in the app.
             */
            private boolean enabled = false;

            /**
             * How many of them one user may start per day, apart from their other scans.
             */
            private int jobsPerUserPerDay = 50;
        }
    }

    @Getter
    @Setter
    public static class Shopping {

        /**
         * Tells open apps at once when a list changes. Off, or behind a proxy that does not pass
         * WebSockets on, apps notice changes when they next sync.
         */
        private boolean liveEnabled = true;

        /** How many devices of one account may listen at once. */
        private int liveSocketsPerUser = 5;
    }

    @Getter
    @Setter
    public static class ApiKeys {

        /** Off rejects every key and removes the endpoints to manage them; stored keys are kept. */
        private boolean enabled = true;

        /** How many keys one account may hold. */
        private int maxPerUser = 20;
    }

    @Getter
    @Setter
    public static class VoiceModels {

        /** Where they are stored. Mount it, or they are downloaded again when the container is recreated. */
        private String directory;

        /** Where the server gets them from; empty turns the download off. */
        private String sourceUrl;
    }

    @Getter
    @Setter
    public static class OpenFoodFacts {

        /**
         * Downloads the data and offers it beside the products people entered. Off removes it. Takes about 1.3 GB of
         * database while it loads.
         */
        private boolean enabled;

        /** The folder with products.json and the file it names. */
        private String sourceUrl;
    }

    @Getter
    @Setter
    public static class Backup {

        /** Where backups are stored. Mount it, or they go when the container is recreated. */
        private String directory;

        /** Where pg_dump, pg_restore and psql are; empty finds them on the path. */
        private String postgresToolsDirectory = "";
    }

    /** The budgets of the rate limit tiers; see docs/rate-limits.md. */
    @Getter
    @Setter
    public static class RateLimits {

        /**
         * Cheap reads anybody may make. Generous for callers without an account: a household or a mobile network
         * can put many people behind one address.
         */
        private CallerBudget cheap = new CallerBudget(120, 600);

        /** Endpoints that could be used to guess a password, a token or an id. */
        private CallerBudget guessable = new CallerBudget(60, 60);

        /** Costly work. Also protects this server's address: Instagram, for one, sees every read as coming from it. */
        private CallerBudget expensive = new CallerBudget(10, 60);

        /**
         * Requests per day to one share link, from anyone: the recipe, its nutrition and each image. Enough for the
         * few people a recipe is shared with, too few to publish it.
         */
        private int shareLinkPerDay = 300;
    }

    /** A tier's requests per hour: per address for callers without an account, per account for signed-in users. */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CallerBudget {

        private int anonymousPerHour;

        private int signedInPerHour;
    }

    @Getter
    @Setter
    public static class Retention {

        /**
         * After this many months without a sign in or any use, an account is deleted with everything it holds.
         * Administrators and demo accounts are kept. 0, the default, turns it off.
         */
        private int inactiveAccountMonths;

        public boolean isEnabled() {
            return inactiveAccountMonths > 0;
        }
    }

    @Getter
    @Setter
    public static class Tools {

        /** Whether the kitchen tools, and the catalogue data they read, work without an account. */
        private boolean isPublic;
    }

    @Getter
    @Setter
    public static class Catalogue {

        /** Imports a newly shipped dataset in the background once the server is up. Tests import what they need. */
        private boolean importOnStartup = true;
    }

    /** Public sharing of recipes. */
    @Getter
    @Setter
    public static class Sharing {

        /**
         * Whether recipes can be shared at all. Turning this off takes the endpoints away, so
         * links already handed out stop resolving. Existing shares themselves are kept, and the
         * administration api still lists and removes them.
         */
        private boolean enabled = true;

        /**
         * How many days a share link stays valid. The clock starts when the link is created and
         * is never extended, so a link that is still in use lapses too - which is why the app
         * shows the owner when it will.
         */
        private int validityDays = 90;
    }

    /** Households: small private groups sharing a cookbook and a weekplan. The caps keep them small. */
    @Getter
    @Setter
    public static class Households {

        /** Off removes the endpoints and stops members reading each other's cookbooks; rows are kept. */
        private boolean enabled = true;

        /** How many people one household may hold. */
        private int maxMembers = 10;

        /** How many households one account may be in. */
        private int maxPerUser = 5;

        /** How many unexpired invites one household may have outstanding. */
        private int maxLiveInvites = 5;

        /** How many days an invite link stays valid. */
        private int inviteValidityDays = 14;
    }

    @Getter
    @Setter
    public static class Auth {

        /**
         * How many activation or password reset mails one address may be sent per hour, whoever
         * asks. Counted per recipient, not per caller: a caller with many addresses of their own
         * would slip a per-caller budget.
         */
        private int mailsPerHourPerAddress = 5;

        /**
         * How long after entering the password an administrator may use the admin api. After that it
         * asks for the password again, however long the sign in itself has been kept alive.
         */
        private Duration adminSignInValidity = Duration.ofHours(2);

        /** Signing in with Google. Off unless a web client id is set. */
        private Google google = new Google();

        /** OAuth client ids from the Google Cloud console. They are public: the app sends them to Google. */
        @Getter
        @Setter
        public static class Google {

            /** The web application client, used by the web app and the PWA. The switch for the whole feature. */
            private String clientId = "";

            /** The Android client, for the Android app. Without it the app does not offer Google. */
            private String androidClientId = "";

            public boolean isEnabled() {
                return !clientId.isBlank();
            }

            /** Whom an ID token may be issued to. */
            public List<String> audiences() {
                return Stream.of(clientId, androidClientId).filter(id -> !id.isBlank()).toList();
            }
        }
    }

}
