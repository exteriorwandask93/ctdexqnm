// In-mod access requests: a denied client may ask for access, which stores one inactive `pending` row.
// The request path only ever reads and inserts. It has no update or delete operation, so it cannot
// activate access or change a row the operator already owns.

export type AccessStatus =
  | "active"
  | "pending"
  | "revoked"
  | "expired"
  | "none";

export type AccessRow = {
  id: string;
  player_uuid: string | null;
  label: string | null;
  is_active: boolean;
  expires_at: string | null;
  /** Missing until the 20261218_access_requests migration is applied. */
  status?: string | null;
};

export type AccessRequestOutcome =
  | "created"
  | "already_pending"
  | "already_active"
  | "revoked"
  | "expired"
  | "unavailable"
  | "rate_limited"
  | "invalid_username";

export type AccessRequestResult = {
  outcome: AccessRequestOutcome;
  /** Seconds before another request is worth sending; only for `rate_limited`. */
  retryAfterSecs?: number;
};

export type PendingRequest = {
  device_hash: string;
  player_uuid: string;
  requested_username: string;
  requested_at: string;
  request_ip_hash: string | null;
};

/** Everything the request path may do to the table. */
export type AccessRequestStore = {
  find(deviceHash: string): Promise<AccessRow | null>;
  /** Requests submitted at or after `sinceIso`, optionally only from one hashed address. */
  countRequestsSince(sinceIso: string, ipHash: string | null): Promise<number>;
  /** Rows still waiting for the operator, optionally only for one player UUID. */
  countPending(playerUuid: string | null): Promise<number>;
  /** Inserts a new pending row; `conflict` when the device hash already has a row. */
  insertPending(request: PendingRequest): Promise<"inserted" | "conflict">;
};

export const REQUEST_LIMITS = {
  windowSecs: 60 * 60,
  perAddressPerWindow: 3,
  perPlayerPending: 3,
  globalPerWindow: 30,
  globalPending: 300,
} as const;

const USERNAME_PATTERN = /^[A-Za-z0-9_]{1,16}$/;

export const isValidUsername = (value: unknown): value is string =>
  typeof value === "string" && USERNAME_PATTERN.test(value);

/**
 * State of an allowlist row for one player. A row bound to another UUID (or to none) reads as `none`,
 * so a status check never reveals that somebody else owns the device hash.
 */
export const accessStatus = (
  row: AccessRow | null,
  uuid: string,
  now = Date.now(),
): AccessStatus => {
  if (!row || row.player_uuid !== uuid) return "none";
  const status = row.status ?? (row.is_active ? "active" : "revoked");
  if (status === "pending") return "pending";
  if (status !== "active" || row.is_active !== true) return "revoked";
  if (row.expires_at && !(Date.parse(row.expires_at) > now)) return "expired";
  return "active";
};

const existingOutcome = (
  row: AccessRow,
  uuid: string,
  now: number,
): AccessRequestOutcome => {
  switch (accessStatus(row, uuid, now)) {
    case "active":
      return "already_active";
    case "pending":
      return "already_pending";
    case "revoked":
      return "revoked";
    case "expired":
      return "expired";
    default:
      // The device hash belongs to another identity or to an unbound legacy row.
      return "unavailable";
  }
};

export const submitAccessRequest = async (
  store: AccessRequestStore,
  input: {
    deviceHash: string;
    uuid: string;
    username: unknown;
    ipHash: string | null;
  },
  now = Date.now(),
): Promise<AccessRequestResult> => {
  if (!isValidUsername(input.username)) return { outcome: "invalid_username" };

  // An existing row is reported as it is, before any limit: repeated clicks stay "already pending".
  const existing = await store.find(input.deviceHash);
  if (existing) return { outcome: existingOutcome(existing, input.uuid, now) };

  const limited: AccessRequestResult = {
    outcome: "rate_limited",
    retryAfterSecs: REQUEST_LIMITS.windowSecs,
  };
  const since = new Date(now - REQUEST_LIMITS.windowSecs * 1000).toISOString();
  if (
    input.ipHash &&
    await store.countRequestsSince(since, input.ipHash) >=
      REQUEST_LIMITS.perAddressPerWindow
  ) return limited;
  if (
    await store.countPending(input.uuid) >= REQUEST_LIMITS.perPlayerPending
  ) return limited;
  if (
    await store.countRequestsSince(since, null) >=
      REQUEST_LIMITS.globalPerWindow
  ) return limited;
  if (await store.countPending(null) >= REQUEST_LIMITS.globalPending) {
    return limited;
  }

  const inserted = await store.insertPending({
    device_hash: input.deviceHash,
    player_uuid: input.uuid,
    requested_username: input.username,
    requested_at: new Date(now).toISOString(),
    request_ip_hash: input.ipHash,
  });
  if (inserted === "inserted") return { outcome: "created" };

  // Lost a race with another submission for the same device: report what is stored now.
  const raced = await store.find(input.deviceHash);
  return {
    outcome: raced ? existingOutcome(raced, input.uuid, now) : "unavailable",
  };
};

/** Wire value of `request_status` for each outcome. */
export const requestStatus = (outcome: AccessRequestOutcome) =>
  outcome === "created" || outcome === "already_pending"
    ? "pending"
    : outcome === "already_active"
    ? "active"
    : outcome;

export const requestHttpStatus = (outcome: AccessRequestOutcome) => {
  switch (outcome) {
    case "created":
    case "already_pending":
    case "already_active":
      return 200;
    case "invalid_username":
      return 400;
    case "rate_limited":
      return 429;
    default:
      return 403;
  }
};

export const requestMessage = (outcome: AccessRequestOutcome) => {
  switch (outcome) {
    case "created":
      return "Access request sent. Waiting for operator approval.";
    case "already_pending":
      return "Your access request is already pending approval.";
    case "already_active":
      return "This device already has access.";
    case "revoked":
      return "Access for this device was revoked. Contact the operator.";
    case "expired":
      return "Access for this device has expired. Contact the operator.";
    case "unavailable":
      return "This device cannot request access. Send your IDs to the operator.";
    case "rate_limited":
      return "Too many access requests. Try again later.";
    case "invalid_username":
      return "Invalid Minecraft username.";
  }
};

/** Message for a normal access check that found no active binding. */
export const deniedMessage = (status: AccessStatus) => {
  switch (status) {
    case "pending":
      return "Your access request is pending approval.";
    case "revoked":
      return "Access for this device was revoked.";
    case "expired":
      return "Access for this device has expired.";
    default:
      return "This device is not on the Furrynix Client allowlist.";
  }
};

/** First forwarded address, or null when the platform did not report one. */
export const clientAddress = (headers: Headers): string | null => {
  const forwarded = headers.get("x-forwarded-for")?.split(",")[0]?.trim();
  const address = forwarded || headers.get("x-real-ip")?.trim() || "";
  return address && address.length <= 64 ? address : null;
};

/** Keyed hash of an address, so the table never stores the address itself. */
export const hashAddress = async (
  address: string,
  secret: string,
): Promise<string> => {
  const encoder = new TextEncoder();
  const key = await crypto.subtle.importKey(
    "raw",
    encoder.encode(`gh-access-request:${secret}`),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const digest = new Uint8Array(
    await crypto.subtle.sign("HMAC", key, encoder.encode(address)),
  );
  return Array.from(
    digest.slice(0, 16),
    (byte) => byte.toString(16).padStart(2, "0"),
  ).join("");
};
