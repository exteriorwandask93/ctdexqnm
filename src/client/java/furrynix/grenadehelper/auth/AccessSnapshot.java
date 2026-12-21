package furrynix.grenadehelper.auth;

import java.nio.file.Path;

public record AccessSnapshot(
        AccessState state,
        String title,
        String message,
        String deviceHash,
        String deviceCode,
        Path configDirectory,
        Path settingsPath,
        boolean requestInFlight,
        AccessRequestState accessRequest
) {
}
