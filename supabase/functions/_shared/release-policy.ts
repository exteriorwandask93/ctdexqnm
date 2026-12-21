export type SemVer = readonly [number, number, number];

export type ReleasePolicy = {
  latestVersion: string | null;
  minVersion: string | null;
  changelog: string | null;
  bucket: string | null;
  storagePath: string | null;
};

export type VersionEvaluation = {
  clientVersion: string | null;
  latestVersion: string | null;
  minVersion: string | null;
  updateAvailable: boolean;
  updateRequired: boolean;
};

export type SignDownload = (
  bucket: string,
  path: string,
  expiresInSeconds: number,
  filename: string,
) => Promise<string | null>;

export const DOWNLOAD_URL_TTL_SECONDS = 10 * 60;
export const RELEASE_ARTIFACT_PREFIX = "furrynix-client";
const MAX_CHANGELOG_LENGTH = 500;
const SEMVER_PATTERN = /^v?(\d{1,9})\.(\d{1,9})\.(\d{1,9})$/;

/** Strict major.minor.patch with an optional leading `v`; anything else is treated as unknown. */
export const parseSemver = (value: unknown): SemVer | null => {
  if (typeof value !== "string") return null;
  const match = SEMVER_PATTERN.exec(value.trim());
  if (!match) return null;
  return [Number(match[1]), Number(match[2]), Number(match[3])];
};

export const formatSemver = (version: SemVer) => version.join(".");

export const normalizeSemver = (value: unknown): string | null => {
  const parsed = parseSemver(value);
  return parsed ? formatSemver(parsed) : null;
};

export const compareSemver = (a: SemVer, b: SemVer) => {
  for (let i = 0; i < 3; i++) {
    if (a[i] !== b[i]) return a[i] < b[i] ? -1 : 1;
  }
  return 0;
};

const maxVersion = (a: string | null, b: string | null) => {
  const pa = parseSemver(a);
  const pb = parseSemver(b);
  if (!pa) return pb ? formatSemver(pb) : null;
  if (!pb) return formatSemver(pa);
  return formatSemver(compareSemver(pa, pb) >= 0 ? pa : pb);
};

const cleanEnv = (value: string | undefined) => {
  const trimmed = (value ?? "").trim();
  return trimmed ? trimmed : null;
};

export const defaultStoragePath = (version: string) =>
  `releases/v${version}/${RELEASE_ARTIFACT_PREFIX}-${version}-release-obf.jar`;

export const readReleasePolicy = (
  env: (name: string) => string | undefined = (name) => Deno.env.get(name),
): ReleasePolicy => {
  const versionEnv = (name: string) => {
    const raw = cleanEnv(env(name));
    const version = normalizeSemver(raw);
    if (raw && !version) {
      console.error(`${name} is not a major.minor.patch version; ignoring it.`);
    }
    return version;
  };
  return {
    latestVersion: versionEnv("LATEST_CLIENT_VERSION"),
    minVersion: versionEnv("MIN_CLIENT_VERSION"),
    changelog: cleanEnv(env("UPDATE_CHANGELOG"))?.slice(
      0,
      MAX_CHANGELOG_LENGTH,
    ) ?? null,
    bucket: cleanEnv(env("UPDATE_STORAGE_BUCKET")),
    storagePath: cleanEnv(env("UPDATE_STORAGE_PATH"))?.replace(/^\/+/, "") ??
      null,
  };
};

/**
 * Without MIN_CLIENT_VERSION, clients that omit or garble `client_version` (0.1.0 and older)
 * are never rejected. With it, an unknown version counts as below the minimum.
 */
export const evaluateClientVersion = (
  rawClientVersion: unknown,
  policy: ReleasePolicy,
): VersionEvaluation => {
  const client = parseSemver(rawClientVersion);
  const min = parseSemver(policy.minVersion);
  const latestVersion = maxVersion(policy.latestVersion, policy.minVersion);
  const latest = parseSemver(latestVersion);
  const updateRequired = !!min && (!client || compareSemver(client, min) < 0);
  const updateAvailable = updateRequired ||
    (!!client && !!latest && compareSemver(client, latest) < 0);
  return {
    clientVersion: client ? formatSemver(client) : null,
    latestVersion,
    minVersion: min ? formatSemver(min) : null,
    updateAvailable,
    updateRequired,
  };
};

export const releaseObjectPath = (
  policy: ReleasePolicy,
  evaluation: VersionEvaluation,
) =>
  policy.storagePath ??
    (evaluation.latestVersion
      ? defaultStoragePath(evaluation.latestVersion)
      : null);

/**
 * Signs a download URL only for an authorized device that actually needs an update,
 * so revoked clients never receive one and up-to-date clients cost no Storage call.
 */
export const resolveDownloadUrl = async (
  authorized: boolean,
  policy: ReleasePolicy,
  evaluation: VersionEvaluation,
  sign: SignDownload,
): Promise<string | null> => {
  if (!authorized || !policy.bucket) return null;
  if (!evaluation.updateAvailable && !evaluation.updateRequired) return null;
  const path = releaseObjectPath(policy, evaluation);
  if (!path) return null;
  const filename = path.split("/").pop() || `${RELEASE_ARTIFACT_PREFIX}.jar`;
  try {
    const url = await sign(
      policy.bucket,
      path,
      DOWNLOAD_URL_TTL_SECONDS,
      filename,
    );
    return typeof url === "string" && url.startsWith("https://") ? url : null;
  } catch {
    return null;
  }
};

/** The slice of the service-role client used to sign release downloads. */
export type StorageAdmin = {
  storage: {
    from(bucket: string): {
      createSignedUrl(
        path: string,
        expiresIn: number,
        options?: { download?: string | boolean },
      ): Promise<{ data: { signedUrl: string } | null; error: unknown }>;
    };
  };
};

export const storageSigner =
  (supabaseAdmin: StorageAdmin): SignDownload =>
  async (bucket, path, expiresInSeconds, filename) => {
    const { data, error } = await supabaseAdmin.storage
      .from(bucket)
      .createSignedUrl(path, expiresInSeconds, { download: filename });
    if (error || !data?.signedUrl) {
      console.error("Release download URL could not be signed.");
      return null;
    }
    return data.signedUrl;
  };

export const updateFields = (
  policy: ReleasePolicy,
  evaluation: VersionEvaluation,
  downloadUrl: string | null,
): Record<string, unknown> => ({
  latest_version: evaluation.latestVersion,
  min_supported_version: evaluation.minVersion,
  update_available: evaluation.updateAvailable,
  update_required: evaluation.updateRequired,
  changelog: policy.changelog,
  ...(downloadUrl ? { download_url: downloadUrl } : {}),
});

export const updateRequiredMessage = (
  evaluation: VersionEvaluation,
  hasDownload: boolean,
) =>
  `This Furrynix Client version is no longer supported. Update to ${evaluation.minVersion} or newer${
    hasDownload ? " using the download link" : ""
  }.`;
