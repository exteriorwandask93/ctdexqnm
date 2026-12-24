package furrynix.grenadehelper.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import furrynix.grenadehelper.auth.AccessProtocol.RequestOutcome;
import furrynix.grenadehelper.auth.AccessProtocol.VerifyRequest;
import furrynix.grenadehelper.auth.AccessProtocol.VerifyResponse;
import net.fabricmc.loader.api.FabricLoader;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.config.ClientData;

import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SupabaseAccessController {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Path BASE_DIR = ClientData.directory();
    private static final Path SETTINGS_PATH = BASE_DIR.resolve("access.json");
    private static final Path CACHE_PATH = BASE_DIR.resolve("access-cache.json");
    private static final long MIN_RETRY_NANOS = 5_000_000_000L;
    private static final long MAINTENANCE_NANOS = 10_000_000_000L;
    /** A waiting request is re-checked often, so approval shows up without restarting the game. */
    private static final long PENDING_POLL_NANOS = 60_000_000_000L;

    public static final String RELEASE_ORIGIN = "https://ovpqyaprfdlhnvtblate.supabase.co";
    private final AccessConfig config;
    private final DeviceFingerprint fingerprint;
    private final ExecutorService executor;
    private final HttpClient httpClient;
    private final String modVersion;
    private final EmbeddedSessionKey sessionKey;
    private final RuntimeClassGuard runtimeGuard;
    private final SessionClock sessionClock;
    private final Object stateLock = new Object();
    private volatile SessionCache cache;
    private volatile SessionProof sessionProof;
    private volatile AccessSnapshot snapshot;
    private volatile UpdateInfo update;
    private volatile String nickname;
    private volatile boolean requestInFlight;
    private volatile AccessRequestState accessRequest = AccessRequestState.IDLE;
    private volatile UUID playerUuid;
    private long lastAttemptNanos;
    private long nextMaintenanceNanos = System.nanoTime() + MAINTENANCE_NANOS;
    private long generation;
    private long activeRequestId;
    private long nextRequestId;

    private SupabaseAccessController() {
        ensureBaseDir();
        config = loadOrCreateConfig();
        fingerprint = DeviceFingerprint.create(config.fingerprintSalt);
        cache = SessionCache.read(CACHE_PATH);
        sessionClock = SessionClock.system(cache == null ? 0 : cache.lastSeenEpochSeconds());
        sessionKey = EmbeddedSessionKey.load();
        runtimeGuard = new RuntimeClassGuard(sessionKey);
        executor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "Furrynix Client-Access");
            thread.setDaemon(true);
            return thread;
        });
        httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(timeoutMs())).build();
        modVersion = FabricLoader.getInstance()
                .getModContainer(FurrynixClient.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("0.0.0");
        snapshot = initialSnapshot();
    }

    public static SupabaseAccessController create() {
        return new SupabaseAccessController();
    }

    public void initialize(UUID uuid) {
        changeIdentity(uuid);
    }

    public void tick(UUID uuid) {
        if (changeIdentity(uuid) || !isConfigured() || uuid == null) {
            return;
        }
        long now = System.nanoTime();
        if (now - nextMaintenanceNanos >= 0) {
            nextMaintenanceNanos = now + MAINTENANCE_NANOS;
            executor.execute(() -> {
                runtimeGuard.refresh();
                persistClockProgress();
            });
        }
        long interval = snapshot.state() == AccessState.PENDING
                ? Math.min(PENDING_POLL_NANOS, refreshIntervalNanos()) : refreshIntervalNanos();
        if (!requestInFlight && now - lastAttemptNanos >= interval) {
            requestRefresh(false);
        }
    }

    /** Only network and cache loads create a proof; render/input paths check its current validity. */
    public Optional<SessionProof> proof() {
        SessionProof current = sessionProof;
        if (current == null) {
            return Optional.empty();
        }
        OptionalLong now = sessionClock.nowSeconds();
        if (runtimeGuard.isIntact() && now.isPresent()
                && SessionTokenVerifier.matches(current, playerUuid, fingerprint.hash(), now.getAsLong())) {
            return sessionProof == current ? Optional.of(current) : Optional.empty();
        }
        synchronized (stateLock) {
            if (sessionProof == current) {
                sessionProof = null;
                setSnapshot(AccessState.ERROR, "Access check failed",
                        "A current signed session is required. Retry to check access.", requestInFlight);
            }
        }
        return Optional.empty();
    }

    public AccessSnapshot snapshot() {
        proof();
        return snapshot;
    }

    /** Latest server-announced update for this build, if any. Kept in memory only; the session cache is unchanged. */
    public Optional<UpdateInfo> update() {
        return Optional.ofNullable(update);
    }

    /** Admin-assigned nickname from the last granted check; empty until the server reports one for this identity. */
    public Optional<String> nickname() {
        return Optional.ofNullable(nickname);
    }

    public String clientVersion() {
        return modVersion;
    }

    public String publishableKey() {
        return config.publishableKey;
    }

    public int requestTimeoutMs() {
        return timeoutMs();
    }

    public String functionEndpoint(String functionName) {
        return config.endpoint(functionName);
    }

    public void requestRefresh(boolean force) {
        if (!isConfigured()) {
            snapshot = unconfiguredSnapshot();
            return;
        }

        UUID requestedIdentity;
        String nonce = newNonce();
        long requestGeneration;
        long requestId;
        synchronized (stateLock) {
            requestedIdentity = playerUuid;
            if (requestedIdentity == null || requestInFlight) {
                return;
            }
            long now = System.nanoTime();
            if (!force && now - lastAttemptNanos < MIN_RETRY_NANOS) {
                return;
            }
            lastAttemptNanos = now;
            requestInFlight = true;
            requestGeneration = generation;
            requestId = activeRequestId = ++nextRequestId;
            setSnapshot(snapshot.state(), snapshot.title(), snapshot.message(), true);
        }
        executor.execute(() -> performRefresh(requestedIdentity, requestGeneration, requestId, nonce));
    }

    /**
     * Submits an access request for the current identity. Only a denied device can ask; the server stores one pending
     * row and repeated calls report that same row.
     */
    public void requestAccess(String username) {
        UUID requestedIdentity;
        long requestGeneration;
        synchronized (stateLock) {
            requestedIdentity = playerUuid;
            if (!isConfigured() || requestedIdentity == null || snapshot.state() != AccessState.DENIED
                    || accessRequest == AccessRequestState.SUBMITTING) {
                return;
            }
            if (!AccessProtocol.isValidUsername(username)) {
                setAccessRequest(AccessRequestState.UNAVAILABLE);
                return;
            }
            requestGeneration = generation;
            setAccessRequest(AccessRequestState.SUBMITTING);
        }
        String nonce = newNonce();
        executor.execute(() -> performAccessRequest(requestedIdentity, requestGeneration, username, nonce));
    }

    private void performAccessRequest(UUID identity, long requestGeneration, String username, String nonce) {
        RequestOutcome outcome;
        VerifyResponse parsed = null;
        try {
            HttpResponse<String> response = send(identity, nonce, AccessProtocol.ACTION_REQUEST_ACCESS, username);
            parsed = AccessProtocol.parse(response.body());
            outcome = AccessProtocol.requestOutcome(response.statusCode(), parsed);
        } catch (Exception ignored) {
            outcome = RequestOutcome.NETWORK_ERROR;
        }
        boolean recheck = false;
        synchronized (stateLock) {
            if (!identity.equals(playerUuid) || generation != requestGeneration) {
                return;
            }
            // A check that finished meanwhile may already have moved on (approved, pending, update required).
            if (snapshot.state() != AccessState.DENIED) {
                accessRequest = AccessRequestState.IDLE;
                setSnapshot(snapshot.state(), snapshot.title(), snapshot.message(), requestInFlight);
                return;
            }
            switch (outcome) {
                case PENDING -> markPending(parsed);
                case REVOKED -> markRevoked(parsed);
                case ACTIVE -> {
                    setAccessRequest(AccessRequestState.IDLE);
                    recheck = true;
                }
                case UPDATE_REQUIRED -> {
                    accessRequest = AccessRequestState.IDLE;
                    update = UpdateInfo.from(modVersion, parsed, System.nanoTime());
                    setSnapshot(AccessState.UPDATE_REQUIRED, "Update required",
                            safeMessage(parsed.message, "This Furrynix Client version is no longer supported."), requestInFlight);
                }
                case RATE_LIMITED -> setAccessRequest(AccessRequestState.RATE_LIMITED);
                case UNAVAILABLE -> setAccessRequest(AccessRequestState.UNAVAILABLE);
                case NETWORK_ERROR -> setAccessRequest(AccessRequestState.NETWORK_ERROR);
            }
        }
        if (recheck) {
            requestRefresh(true);
        }
    }

    private void markPending(VerifyResponse response) {
        accessRequest = AccessRequestState.IDLE;
        setSnapshot(AccessState.PENDING, "Request pending approval",
                safeMessage(response == null ? null : response.message, "Your access request is pending approval."),
                requestInFlight);
    }

    private void markRevoked(VerifyResponse response) {
        accessRequest = AccessRequestState.IDLE;
        setSnapshot(AccessState.REVOKED, "Access revoked",
                safeMessage(response == null ? null : response.message, "Access for this device was revoked.")
                        + " Use Copy ID to contact the allowlist operator.", requestInFlight);
    }

    private void setAccessRequest(AccessRequestState value) {
        accessRequest = value;
        setSnapshot(snapshot.state(), snapshot.title(), snapshot.message(), requestInFlight);
    }

    private boolean changeIdentity(UUID uuid) {
        synchronized (stateLock) {
            if (Objects.equals(playerUuid, uuid)) {
                return false;
            }
            playerUuid = uuid;
            generation++;
            activeRequestId = 0;
            requestInFlight = false;
            sessionProof = null;
            lastAttemptNanos = 0;
            update = null;
            nickname = null;
            accessRequest = AccessRequestState.IDLE;
            snapshot = initialSnapshot();
        }
        if (uuid != null && isConfigured()) {
            requestRefresh(true);
        }
        return true;
    }

    private void performRefresh(UUID requestedIdentity, long requestGeneration, long requestId, String nonce) {
        try {
            runtimeGuard.refresh();
            if (!isCurrent(requestedIdentity, requestGeneration, requestId)) {
                return;
            }
            if (!runtimeGuard.isIntact()) {
                applyNetworkFailure(requestedIdentity, requestGeneration, requestId);
                return;
            }
            if (proof().isEmpty()) {
                restoreCachedProof(requestedIdentity, requestGeneration, requestId);
            }
            HttpResponse<String> response = sendVerification(requestedIdentity, nonce);
            if (!isCurrent(requestedIdentity, requestGeneration, requestId)) {
                return;
            }

            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                VerifyResponse parsed = AccessProtocol.parse(response.body());
                if (parsed != null && parsed.updateRequired()) {
                    requireUpdate(parsed, requestedIdentity, requestGeneration, requestId);
                } else if (parsed == null || !Boolean.TRUE.equals(parsed.allowed) || parsed.token == null) {
                    denyAccess(parsed, requestedIdentity, requestGeneration, requestId);
                } else {
                    Optional<SessionProof> verified = verifyToken(parsed.token, requestedIdentity, nonce);
                    if (verified.isEmpty()) {
                        denyAccess(null, requestedIdentity, requestGeneration, requestId);
                    } else {
                        grantAccess(parsed, parsed.token, verified.get(), requestedIdentity,
                                requestGeneration, requestId);
                    }
                }
            } else if (status == 401 || status == 403) {
                VerifyResponse parsed = AccessProtocol.parse(response.body());
                if (parsed != null && parsed.updateRequired()) {
                    requireUpdate(parsed, requestedIdentity, requestGeneration, requestId);
                } else {
                    denyAccess(parsed, requestedIdentity, requestGeneration, requestId);
                }
            } else {
                applyNetworkFailure(requestedIdentity, requestGeneration, requestId);
            }
        } catch (Exception ignored) {
            applyNetworkFailure(requestedIdentity, requestGeneration, requestId);
        } finally {
            synchronized (stateLock) {
                if (activeRequestId == requestId && generation == requestGeneration) {
                    requestInFlight = false;
                    activeRequestId = 0;
                    setSnapshot(snapshot.state(), snapshot.title(), snapshot.message(), false);
                }
            }
        }
    }

    private HttpResponse<String> sendVerification(UUID uuid, String nonce) throws Exception {
        return send(uuid, nonce, null, null);
    }

    private HttpResponse<String> send(UUID uuid, String nonce, String action, String username) throws Exception {
        VerifyRequest payload = new VerifyRequest();
        payload.action = action;
        payload.username = username;
        payload.uuid = uuid.toString();
        payload.nonce = nonce;
        payload.device_hash = fingerprint.hash();
        payload.device_code = fingerprint.code();
        payload.mod_version = modVersion;
        payload.client_version = modVersion;
        payload.platform = fingerprint.platformTag();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(config.endpoint()))
                .timeout(Duration.ofMillis(timeoutMs()))
                .header("Content-Type", "application/json")
                .header("apikey", config.publishableKey)
                .POST(HttpRequest.BodyPublishers.ofString(AccessProtocol.toJson(payload), StandardCharsets.UTF_8))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private void grantAccess(VerifyResponse response, String token, SessionProof proof,
                             UUID identity, long requestGeneration, long requestId) {
        OptionalLong now = sessionClock.nowSeconds();
        if (now.isEmpty()) {
            denyAccess(null, identity, requestGeneration, requestId);
            return;
        }
        synchronized (stateLock) {
            if (!isCurrent(identity, requestGeneration, requestId)) {
                return;
            }
            cache = new SessionCache(token, now.getAsLong());
            persistCache();
            sessionProof = proof;
            update = UpdateInfo.from(modVersion, response, System.nanoTime());
            nickname = AccessProtocol.cleanNickname(response.nickname);
            accessRequest = AccessRequestState.IDLE;
            setSnapshot(AccessState.GRANTED, "Access granted",
                    safeMessage(response.message, "Access granted. Furrynix Client is unlocked."), true);
        }
    }

    private void denyAccess(VerifyResponse response, UUID identity, long requestGeneration, long requestId) {
        synchronized (stateLock) {
            if (!isCurrent(identity, requestGeneration, requestId)) {
                return;
            }
            sessionProof = null;
            cache = null;
            update = null;
            nickname = null;
            try {
                Files.deleteIfExists(CACHE_PATH);
            } catch (Exception ignored) {
            }
            switch (AccessProtocol.deniedState(response)) {
                case PENDING -> markPending(response);
                case REVOKED -> markRevoked(response);
                default -> {
                    // A request error stays visible across background checks; a finished submit keeps its own result.
                    String message = safeMessage(response == null ? null : response.message,
                            "This device is not on the allowlist.");
                    setSnapshot(AccessState.DENIED, "Access denied",
                            message + " Request access, or use Copy ID to send both IDs privately to the allowlist operator.",
                            true);
                }
            }
        }
    }

    /** The server no longer accepts this build: drop the session like a denial and keep the update details. */
    private void requireUpdate(VerifyResponse response, UUID identity, long requestGeneration, long requestId) {
        synchronized (stateLock) {
            if (!isCurrent(identity, requestGeneration, requestId)) {
                return;
            }
            sessionProof = null;
            cache = null;
            try {
                Files.deleteIfExists(CACHE_PATH);
            } catch (Exception ignored) {
            }
            update = UpdateInfo.from(modVersion, response, System.nanoTime());
            accessRequest = AccessRequestState.IDLE;
            setSnapshot(AccessState.UPDATE_REQUIRED, "Update required",
                    safeMessage(response.message, "This Furrynix Client version is no longer supported."), true);
        }
    }

    private void applyNetworkFailure(UUID identity, long requestGeneration, long requestId) {
        synchronized (stateLock) {
            if (!isCurrent(identity, requestGeneration, requestId)) {
                return;
            }
            if (proof().isPresent()) {
                setSnapshot(AccessState.GRACE, "Offline grace",
                        "Supabase could not be reached; the signed session remains valid offline.", true);
            } else {
                setSnapshot(AccessState.ERROR, "Access check failed",
                        "No valid signed session is available. Retry to check access.", true);
            }
        }
    }

    private void restoreCachedProof(UUID identity, long requestGeneration, long requestId) {
        SessionCache stored = cache;
        if (stored == null) {
            return;
        }
        Optional<SessionProof> verified = verifyToken(stored.token(), identity, null);
        synchronized (stateLock) {
            if (!isCurrent(identity, requestGeneration, requestId) || verified.isEmpty() || stored != cache) {
                return;
            }
            sessionProof = verified.get();
            setSnapshot(AccessState.GRACE, "Cached access",
                    "The signed session is ready while the mod refreshes its Supabase status.", true);
        }
        persistClockProgress();
    }

    private Optional<SessionProof> verifyToken(String token, UUID identity, String nonce) {
        if (!runtimeGuard.isIntact() || !sessionKey.configured()) {
            return Optional.empty();
        }
        OptionalLong now = sessionClock.nowSeconds();
        if (now.isEmpty()) {
            return Optional.empty();
        }
        return SessionTokenVerifier.verify(token, sessionKey.spki(), sessionKey.fingerprint(), identity,
                fingerprint.hash(), nonce, now.getAsLong());
    }

    private void persistClockProgress() {
        synchronized (stateLock) {
            SessionCache current = cache;
            if (current == null) {
                return;
            }
            long highWater = sessionClock.highWaterSeconds();
            if (highWater > current.lastSeenEpochSeconds() + 60L) {
                cache = new SessionCache(current.token(), highWater);
                persistCache();
            }
        }
    }

    private void persistCache() {
        SessionCache current = cache;
        if (current == null) {
            return;
        }
        try {
            current.writeAtomically(CACHE_PATH);
        } catch (Exception ignored) {
        }
    }

    private boolean isCurrent(UUID identity, long requestGeneration, long requestId) {
        synchronized (stateLock) {
            return identity.equals(playerUuid) && generation == requestGeneration && activeRequestId == requestId;
        }
    }

    private boolean isConfigured() {
        return config.isConfigured() && sessionKey.configured();
    }

    private AccessSnapshot initialSnapshot() {
        if (!isConfigured()) {
            return unconfiguredSnapshot();
        }
        return new AccessSnapshot(AccessState.CHECKING, "Checking access",
                "Furrynix Client needs a player identity and a signed session before opening the menu.",
                fingerprint.hash(), fingerprint.code(), BASE_DIR, SETTINGS_PATH, false, AccessRequestState.IDLE);
    }

    private AccessSnapshot unconfiguredSnapshot() {
        return new AccessSnapshot(AccessState.UNCONFIGURED, "Supabase setup required",
                "Use a build with a configured signing public key and Supabase settings.",
                fingerprint == null ? "" : fingerprint.hash(), fingerprint == null ? "" : fingerprint.code(),
                BASE_DIR, SETTINGS_PATH, false, AccessRequestState.IDLE);
    }

    private void setSnapshot(AccessState state, String title, String message, boolean inFlight) {
        snapshot = new AccessSnapshot(state, title, message, fingerprint.hash(), fingerprint.code(),
                BASE_DIR, SETTINGS_PATH, inFlight, accessRequest);
    }

    private long refreshIntervalNanos() {
        return Math.max(60_000L, config.refreshIntervalSeconds * 1_000L) * 1_000_000L;
    }

    private int timeoutMs() {
        return Math.max(1_500, config.requestTimeoutMs);
    }

    private static String newNonce() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private void ensureBaseDir() {
        try {
            Files.createDirectories(BASE_DIR);
        } catch (Exception ignored) {
        }
    }

    private AccessConfig loadOrCreateConfig() {
        AccessConfig defaults = new AccessConfig().normalize();
        if (!Files.exists(SETTINGS_PATH)) {
            return defaults;
        }
        try (Reader reader = Files.newBufferedReader(SETTINGS_PATH)) {
            AccessConfig loaded = GSON.fromJson(reader, AccessConfig.class);
            return loaded == null ? defaults : defaults.merge(loaded);
        } catch (Exception ignored) {
            return defaults;
        }
    }

    private static String safeMessage(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static final class AccessConfig {
        @SerializedName("supabaseUrl")
        private String supabaseUrl = RELEASE_ORIGIN;
        @SerializedName("publishableKey")
        private String publishableKey = "sb_publishable_6v7iVZqNNlHulOS_RW1OZA_BnX4Bt8j";
        @SerializedName("functionName")
        private String functionName = "verify-access";
        @SerializedName("requestTimeoutMs")
        private int requestTimeoutMs = 5000;
        @SerializedName("refreshIntervalSeconds")
        private int refreshIntervalSeconds = 900;
        @SerializedName("fingerprintSalt")
        // The salt is part of existing device identities, not display branding.
        private static final String DEFAULT_SALT = "grenadehelper-v1";
        private String fingerprintSalt = DEFAULT_SALT;

        private AccessConfig normalize() {
            if (supabaseUrl == null) {
                supabaseUrl = "";
            }
            if (publishableKey == null) {
                publishableKey = "";
            }
            if (functionName == null || functionName.isBlank()) {
                functionName = "verify-access";
            }
            if (fingerprintSalt == null || fingerprintSalt.isBlank()) {
                fingerprintSalt = DEFAULT_SALT;
            }
            return this;
        }

        private AccessConfig merge(AccessConfig override) {
            if (override == null) {
                return this;
            }
            if (override.supabaseUrl != null && !override.supabaseUrl.isBlank()) {
                supabaseUrl = override.supabaseUrl.trim();
            }
            if (override.publishableKey != null && !override.publishableKey.isBlank()) {
                publishableKey = override.publishableKey.trim();
            }
            if (override.functionName != null && !override.functionName.isBlank()) {
                functionName = override.functionName.trim();
            }
            if (override.requestTimeoutMs > 0) {
                requestTimeoutMs = override.requestTimeoutMs;
            }
            if (override.refreshIntervalSeconds > 0) {
                refreshIntervalSeconds = override.refreshIntervalSeconds;
            }
            if (override.fingerprintSalt != null && !override.fingerprintSalt.isBlank()) {
                fingerprintSalt = override.fingerprintSalt.trim();
            }
            return normalize();
        }

        private boolean isConfigured() {
            return !supabaseUrl.isBlank() && !publishableKey.isBlank()
                    && !supabaseUrl.contains("your-project-ref") && !publishableKey.contains("paste-your");
        }

        private String endpoint() {
            return endpoint(functionName);
        }

        private String endpoint(String targetFunction) {
            return supabaseUrl.replaceAll("/+$", "") + "/functions/v1/" + targetFunction.trim();
        }
    }
}
