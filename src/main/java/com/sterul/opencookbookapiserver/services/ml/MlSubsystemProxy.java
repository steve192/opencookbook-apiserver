package com.sterul.opencookbookapiserver.services.ml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.apache.hc.client5.http.classic.methods.HttpDelete;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PreDestroy;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;

import lombok.extern.slf4j.Slf4j;

/** The only place that speaks to the machine learning subsystem. */
@Component
@ConditionalOnMlConfigured
@Slf4j
// The path constants below are the subsystem's API, which this class is written against.
// Only its host is configurable, through opencookbook.ml.serviceUrl.
@SuppressWarnings("java:S1075")
public class MlSubsystemProxy {

    private static final String JOBS_PATH = "/api/v1/jobs";
    private static final String HEALTH_PATH = "/api/v1/health";
    private static final String PAGE_EDGES_PATH = "/api/v1/page-edges";
    private static final String TRAINING_DATA_PATH = "/api/v1/training-data";
    private static final String ATTACHMENTS_FIELD = "attachments";
    private static final String ERROR_FIELD = "error";

    private final OpencookbookConfiguration configuration;
    private final Gson gson = new Gson();

    /**
     * One client for the life of the component: it owns a connection pool, so building one per
     * call throws away every connection after a single use.
     */
    private final CloseableHttpClient httpClient = HttpClients.createDefault();

    private record RawResponse(int statusCode, String body) {
    }

    private static final HttpClientResponseHandler<RawResponse> RESPONSE_HANDLER =
            response -> new RawResponse(
                    response.getCode(),
                    response.getEntity() == null
                            ? ""
                            : EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8));

    public MlSubsystemProxy(OpencookbookConfiguration configuration) {
        this.configuration = configuration;
    }

    /**
     * What the subsystem currently says about one job.
     *
     * @param resultJson the subsystem's result document, exactly as it arrived, or null
     */
    public record MlJobState(String jobId, MlJobStatus status, String resultJson,
            String errorCode, String errorMessage, boolean errorRetryable,
            Integer queuePosition, boolean readingHandwriting) {
    }

    /** The page the subsystem found, as fractions of the photograph. */
    public record DetectedPage(List<double[]> corners, double confidence, boolean detected) {
    }

    /**
     * Hand over photographs to be read.
     *
     * @param payload what the job type wants to know besides them, sent as json
     * @param submitter the account number of whoever asked
     * @return the subsystem's id for the job
     */
    public String submit(String jobType, Object payload, List<MultipartFile> images, boolean trainingConsent,
            long submitter) {

        var body = MultipartEntityBuilder.create()
                .addTextBody("job_type", jobType)
                .addTextBody("payload", gson.toJson(payload),
                        ContentType.APPLICATION_JSON.withCharset(StandardCharsets.UTF_8))
                .addTextBody("training_consent", Boolean.toString(trainingConsent))
                .addTextBody("submitter", Long.toString(submitter));

        for (var image : images) {
            body.addBinaryBody(ATTACHMENTS_FIELD, readFully(image),
                    contentTypeOf(image), filenameOf(image));
        }

        var request = new HttpPost(url(JOBS_PATH));
        request.setEntity(body.build());

        var response = execute(request);
        return stringOrEmpty(parse(response.body()), "job_id");
    }

    /**
     * Where the page is in a photograph, so the app can offer a crop rather than ask for one.
     *
     * @param image the photograph
     * @return the four corners as fractions of the picture, and how sure the subsystem is
     * @throws MlSubsystemException when the subsystem refuses or cannot be reached
     */
    public DetectedPage detectPageEdges(MultipartFile image) {
        var body = MultipartEntityBuilder.create()
                .addBinaryBody("image", readFully(image), contentTypeOf(image), filenameOf(image))
                .build();

        var request = new HttpPost(url(PAGE_EDGES_PATH));
        request.setEntity(body);

        var parsed = parse(execute(request).body());
        try {
            return new DetectedPage(
                    parsed.getAsJsonArray("corners").asList().stream()
                            .map(corner -> new double[] {
                                    corner.getAsJsonArray().get(0).getAsDouble(),
                                    corner.getAsJsonArray().get(1).getAsDouble(),
                            })
                            .toList(),
                    has(parsed, "confidence") ? parsed.get("confidence").getAsDouble() : 0,
                    flag(parsed, "detected"));
        } catch (RuntimeException e) {
            // Gson throws whatever it likes at an unexpected shape; the caller wants to hear
            // that the subsystem answered oddly.
            throw unreadable(e);
        }
    }

    public MlJobState fetch(String remoteJobId) {
        var response = execute(new HttpGet(url(JOBS_PATH + "/" + remoteJobId)));
        return toState(parse(response.body()));
    }

    /**
     * Re-read a finished scan against areas somebody marked.
     *
     * @param remoteJobId the scan to correct
     * @param corrections what was marked, in the shape the subsystem documents
     * @return the corrected job
     * @throws MlSubsystemException when the subsystem refuses or cannot be reached
     */
    public MlJobState refine(String remoteJobId, Map<String, Object> corrections) {
        var request = new HttpPost(url(JOBS_PATH + "/" + remoteJobId + "/refine"));
        request.setEntity(new StringEntity(gson.toJson(corrections), ContentType.APPLICATION_JSON));

        var response = execute(request);
        return toState(parse(response.body()));
    }

    /** Kept by the subsystem only where the scan was sent with consent to training. */
    public void reportOutcome(String remoteJobId, ScanOutcome outcome) {
        var request = new HttpPost(url(JOBS_PATH + "/" + remoteJobId + "/outcome"));
        request.setEntity(new StringEntity(gson.toJson(outcome), ContentType.APPLICATION_JSON));
        execute(request);
    }

    public void cancel(String remoteJobId) {
        execute(new HttpDelete(url(JOBS_PATH + "/" + remoteJobId)));
    }

    /** Delete everything one person sent, and all that was made of it. */
    public int deleteTrainingData(long submitter) {
        var response = execute(new HttpDelete(trainingDataUrl(submitter)));
        var body = parse(response.body());
        return body.has("deleted") ? body.get("deleted").getAsInt() : 0;
    }

    /**
     * Where one person's donated scans can be deleted once their account is gone. Empty when they
     * donated nothing or the subsystem could not keep it.
     */
    public Optional<String> donationDeletionPage(long submitter) {
        var body = parse(execute(new HttpGet(trainingDataUrl(submitter))).body());
        return Optional.of(stringOrEmpty(body, "deletion_page")).filter(page -> !page.isEmpty());
    }

    /** The person's account is gone and what they donated stays, theirs to delete by proving the address. */
    public void keepTrainingData(long submitter, String emailAddress) {
        var request = new HttpPost(url(TRAINING_DATA_PATH + "/keep"));
        request.setEntity(new StringEntity(gson.toJson(Map.of("submitter", Long.toString(submitter), "address", emailAddress)),
                ContentType.APPLICATION_JSON));
        execute(request);
    }

    private String trainingDataUrl(long submitter) {
        return url(TRAINING_DATA_PATH + "?submitter=" + submitter);
    }

    /**
     * Ask whether the subsystem is up.
     *
     * @return the job types it can run
     * @throws MlSubsystemException when the subsystem cannot be reached or refuses
     */
    public Set<String> health() {
        var ml = configuration.getMl();
        return health(Timeout.of(ml.getConnectTimeoutSeconds(), TimeUnit.SECONDS),
                Timeout.of(ml.getRequestTimeoutSeconds(), TimeUnit.SECONDS));
    }

    /** The same, with the time allowed to connect and, separately, to read; not a limit on the whole call. */
    public Set<String> health(Duration timeout) {
        var limit = Timeout.of(timeout);
        return health(limit, limit);
    }

    private Set<String> health(Timeout connectTimeout, Timeout responseTimeout) {
        var body = parse(execute(new HttpGet(url(HEALTH_PATH)), connectTimeout, responseTimeout).body());
        if (!has(body, "job_types")) {
            return Set.of();
        }
        try {
            return body.getAsJsonArray("job_types").asList().stream()
                    .map(jobType -> stringOrEmpty(jobType.getAsJsonObject(), "job_type"))
                    .collect(Collectors.toUnmodifiableSet());
        } catch (RuntimeException e) {
            throw unreadable(e);
        }
    }

    // -- transport -----------------------------------------------------------

    private RawResponse execute(HttpUriRequestBase request) {
        var ml = configuration.getMl();
        request.addHeader("Authorization", "Bearer " + ml.getApiToken());
        return execute(request, Timeout.of(ml.getConnectTimeoutSeconds(), TimeUnit.SECONDS),
                Timeout.of(ml.getRequestTimeoutSeconds(), TimeUnit.SECONDS));
    }

    private RawResponse execute(HttpUriRequestBase request, Timeout connectTimeout, Timeout responseTimeout) {
        request.setConfig(RequestConfig.custom()
                .setConnectTimeout(connectTimeout)
                .setResponseTimeout(responseTimeout)
                .build());

        RawResponse response;
        try {
            response = httpClient.execute(request, RESPONSE_HANDLER);
        } catch (IOException e) {
            throw new MlUnavailableException(
                    "The machine learning subsystem could not be reached", e);
        }

        if (response.statusCode() >= HttpStatus.SC_OK && response.statusCode() < 300) {
            return response;
        }
        throw failureFor(response);
    }

    private MlSubsystemException failureFor(RawResponse response) {
        var error = errorOf(response.body());
        var code = error == null ? null : stringOrEmpty(error, "code");
        var message = error == null
                ? "The machine learning subsystem returned " + response.statusCode()
                : stringOrEmpty(error, "message");

        // A credential problem is about the instance, not about this request, so it reads as
        // "unavailable" and lets the feature switch itself off rather than failing per user.
        if (response.statusCode() == HttpStatus.SC_UNAUTHORIZED
                || response.statusCode() == HttpStatus.SC_FORBIDDEN) {
            log.error("The machine learning subsystem rejected our token: {}", message);
            return new MlUnavailableException(message);
        }
        if (response.statusCode() >= 500) {
            return new MlUnavailableException(message);
        }
        return new MlSubsystemException(MlErrorCodes.of(code), message);
    }

    private MlJobState toState(JsonObject body) {
        var error = has(body, ERROR_FIELD) ? body.getAsJsonObject(ERROR_FIELD) : null;
        var result = has(body, "result") ? gson.toJson(body.get("result")) : null;

        return new MlJobState(
                stringOrEmpty(body, "job_id"),
                MlJobStatus.fromSubsystem(stringOrEmpty(body, "status")),
                result,
                error == null ? null : stringOrEmpty(error, "code"),
                error == null ? null : stringOrEmpty(error, "message"),
                flag(error, "retryable"),
                // Only present while the job is still waiting; it means nothing once it runs.
                integerOrNull(body, "queue_position"),
                "handwriting".equals(stringOrEmpty(body, "stage")));
    }

    private JsonObject errorOf(String body) {
        try {
            var parsed = JsonParser.parseString(body);
            if (parsed.isJsonObject() && parsed.getAsJsonObject().has(ERROR_FIELD)) {
                return parsed.getAsJsonObject().getAsJsonObject(ERROR_FIELD);
            }
        } catch (JsonSyntaxException | IllegalStateException e) {
            log.debug("The subsystem's error body was not the shape we expect", e);
        }
        return null;
    }

    private JsonObject parse(String body) {
        try {
            return JsonParser.parseString(body).getAsJsonObject();
        } catch (JsonSyntaxException | IllegalStateException e) {
            throw unreadable(e);
        }
    }

    private static MlSubsystemException unreadable(RuntimeException cause) {
        return new MlSubsystemException(ApiErrorCode.SCAN_FAILED,
                "The machine learning subsystem answered with something unreadable", cause);
    }

    /** Whether a field is there and carries a value. Missing and null both happen. */
    private static boolean has(JsonObject body, String field) {
        return body != null && body.has(field) && !body.get(field).isJsonNull();
    }

    private static String stringOrEmpty(JsonObject body, String field) {
        return has(body, field) ? body.get(field).getAsString() : "";
    }

    private static Integer integerOrNull(JsonObject body, String field) {
        return has(body, field) ? body.get(field).getAsInt() : null;
    }

    private static boolean flag(JsonObject body, String field) {
        return has(body, field) && body.get(field).getAsBoolean();
    }

    private static byte[] readFully(MultipartFile image) {
        try {
            return image.getBytes();
        } catch (IOException e) {
            throw new MlSubsystemException(ApiErrorCode.SCAN_IMAGE_UNREADABLE,
                    "An uploaded image could not be read", e);
        }
    }

    private static ContentType contentTypeOf(MultipartFile image) {
        var declared = image.getContentType();
        try {
            return declared == null ? ContentType.IMAGE_JPEG : ContentType.parse(declared);
        } catch (RuntimeException e) {
            return ContentType.IMAGE_JPEG;
        }
    }

    private static String filenameOf(MultipartFile image) {
        var name = image.getOriginalFilename();
        return name == null || name.isBlank() ? "page.jpg" : name;
    }

    private String url(String path) {
        // Trimmed rather than matched: "/+$" backtracks over a run of slashes, and the whole job
        // is to drop them.
        var serviceUrl = configuration.getMl().getServiceUrl();
        var end = serviceUrl.length();
        while (end > 0 && serviceUrl.charAt(end - 1) == '/') {
            end--;
        }
        return serviceUrl.substring(0, end) + path;
    }

    @PreDestroy
    void closeHttpClient() {
        try {
            httpClient.close();
        } catch (IOException e) {
            log.debug("The http client did not close cleanly", e);
        }
    }
}
