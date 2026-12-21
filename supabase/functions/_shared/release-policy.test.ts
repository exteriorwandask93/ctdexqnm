import {
  compareSemver,
  defaultStoragePath,
  DOWNLOAD_URL_TTL_SECONDS,
  evaluateClientVersion,
  parseSemver,
  readReleasePolicy,
  type ReleasePolicy,
  resolveDownloadUrl,
  type SignDownload,
  updateFields,
} from "./release-policy.ts";

const assert = (condition: unknown, message = "Assertion failed") => {
  if (!condition) throw new Error(message);
};
const assertEquals = (actual: unknown, expected: unknown) =>
  assert(
    JSON.stringify(actual) === JSON.stringify(expected),
    `Expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}`,
  );

const policy = (overrides: Partial<ReleasePolicy> = {}): ReleasePolicy => ({
  latestVersion: "0.1.1",
  minVersion: null,
  changelog: "Update notifications.",
  bucket: "mod-releases",
  storagePath: null,
  ...overrides,
});

const recordingSigner = () => {
  const calls: unknown[][] = [];
  const sign: SignDownload = (...args) => {
    calls.push(args);
    return Promise.resolve(
      "https://example.supabase.co/storage/v1/object/sign/x?token=t",
    );
  };
  return { calls, sign };
};

Deno.test("semver parses major.minor.patch with optional v", () => {
  assertEquals(parseSemver("0.1.1"), [0, 1, 1]);
  assertEquals(parseSemver(" v1.20.3 "), [1, 20, 3]);
  for (const bad of ["", "0.1", "0.1.1-beta", "1.2.3.4", "x.y.z", 11, null]) {
    assert(parseSemver(bad) === null, `Expected ${bad} to be rejected`);
  }
});

Deno.test("semver compares numerically, not lexically", () => {
  assert(compareSemver([0, 1, 10], [0, 1, 9]) > 0);
  assert(compareSemver([0, 2, 0], [0, 10, 0]) < 0);
  assert(compareSemver([1, 0, 0], [0, 99, 99]) > 0);
  assert(compareSemver([0, 1, 1], [0, 1, 1]) === 0);
});

Deno.test("release policy reads and normalizes env values", () => {
  const env: Record<string, string> = {
    LATEST_CLIENT_VERSION: "v0.1.1",
    MIN_CLIENT_VERSION: " ",
    UPDATE_CHANGELOG: "  Fixes  ",
    UPDATE_STORAGE_BUCKET: "mod-releases",
  };
  assertEquals(readReleasePolicy((name) => env[name]), {
    latestVersion: "0.1.1",
    minVersion: null,
    changelog: "Fixes",
    bucket: "mod-releases",
    storagePath: null,
  });
});

Deno.test("missing client version passes while no minimum is set", () => {
  const result = evaluateClientVersion(undefined, policy());
  assert(!result.updateRequired);
  assert(!result.updateAvailable);
  assert(result.clientVersion === null);
});

Deno.test("missing or invalid client version is rejected once a minimum is set", () => {
  for (const raw of [undefined, "", "garbage", 7]) {
    const result = evaluateClientVersion(raw, policy({ minVersion: "0.1.1" }));
    assert(result.updateRequired, `Expected ${raw} to require an update`);
    assert(result.updateAvailable);
  }
});

Deno.test("client below minimum is required to update; at minimum it is not", () => {
  const strict = policy({ minVersion: "0.1.1" });
  assert(evaluateClientVersion("0.1.0", strict).updateRequired);
  const current = evaluateClientVersion("0.1.1", strict);
  assert(!current.updateRequired && !current.updateAvailable);
  const newer = evaluateClientVersion("0.2.0", strict);
  assert(!newer.updateRequired && !newer.updateAvailable);
});

Deno.test("soft update is offered below latest", () => {
  const result = evaluateClientVersion(
    "0.1.1",
    policy({ latestVersion: "0.1.2", minVersion: "0.1.1" }),
  );
  assert(result.updateAvailable && !result.updateRequired);
  assertEquals(result.latestVersion, "0.1.2");
});

Deno.test("latest version is never reported below the minimum", () => {
  const result = evaluateClientVersion(
    "0.1.0",
    policy({ latestVersion: null, minVersion: "0.1.1" }),
  );
  assertEquals(result.latestVersion, "0.1.1");
});

Deno.test("unauthorized devices never get a signed URL", async () => {
  const { calls, sign } = recordingSigner();
  const strict = policy({ minVersion: "0.1.1" });
  const url = await resolveDownloadUrl(
    false,
    strict,
    evaluateClientVersion("0.1.0", strict),
    sign,
  );
  assert(url === null);
  assert(calls.length === 0, "Signer must not be called for revoked devices");
});

Deno.test("up-to-date clients do not trigger a Storage call", async () => {
  const { calls, sign } = recordingSigner();
  const url = await resolveDownloadUrl(
    true,
    policy(),
    evaluateClientVersion("0.1.1", policy()),
    sign,
  );
  assert(url === null && calls.length === 0);
});

Deno.test("authorized outdated clients get a short-lived signed URL for the default path", async () => {
  const { calls, sign } = recordingSigner();
  const url = await resolveDownloadUrl(
    true,
    policy(),
    evaluateClientVersion("0.1.0", policy()),
    sign,
  );
  assert(url?.startsWith("https://"));
  assertEquals(calls, [[
    "mod-releases",
    "releases/v0.1.1/furrynix-client-0.1.1-release-obf.jar",
    DOWNLOAD_URL_TTL_SECONDS,
    "furrynix-client-0.1.1-release-obf.jar",
  ]]);
  assert(DOWNLOAD_URL_TTL_SECONDS <= 600);
});

Deno.test("explicit storage path overrides the default", async () => {
  const { calls, sign } = recordingSigner();
  const custom = policy({ storagePath: "custom/client.jar" });
  await resolveDownloadUrl(
    true,
    custom,
    evaluateClientVersion("0.1.0", custom),
    sign,
  );
  assertEquals(calls[0].slice(1), ["custom/client.jar", 600, "client.jar"]);
  assertEquals(
    defaultStoragePath("1.0.0"),
    "releases/v1.0.0/furrynix-client-1.0.0-release-obf.jar",
  );
});

Deno.test("signing failures and missing bucket yield no URL", async () => {
  const failing: SignDownload = () => Promise.reject(new Error("storage"));
  const evaluation = evaluateClientVersion("0.1.0", policy());
  assert(
    await resolveDownloadUrl(true, policy(), evaluation, failing) === null,
  );
  const { calls, sign } = recordingSigner();
  assert(
    await resolveDownloadUrl(
      true,
      policy({ bucket: null }),
      evaluation,
      sign,
    ) === null,
  );
  assert(calls.length === 0);
});

Deno.test("update fields omit download_url when none was signed", () => {
  const evaluation = evaluateClientVersion("0.1.0", policy());
  const fields = updateFields(policy(), evaluation, null);
  assert(!("download_url" in fields));
  assertEquals(fields, {
    latest_version: "0.1.1",
    min_supported_version: null,
    update_available: true,
    update_required: false,
    changelog: "Update notifications.",
  });
});
