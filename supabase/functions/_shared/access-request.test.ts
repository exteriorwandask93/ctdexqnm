import {
  type AccessRequestStore,
  type AccessRow,
  accessStatus,
  clientAddress,
  deniedMessage,
  hashAddress,
  isValidUsername,
  type PendingRequest,
  REQUEST_LIMITS,
  requestHttpStatus,
  requestStatus,
  submitAccessRequest,
} from "./access-request.ts";

const assert = (condition: unknown, message = "Assertion failed") => {
  if (!condition) throw new Error(message);
};

const assertEquals = (actual: unknown, expected: unknown) =>
  assert(
    actual === expected,
    `Expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}`,
  );

const UUID = "123e4567-e89b-12d3-a456-426614174000";
const OTHER_UUID = "223e4567-e89b-12d3-a456-426614174000";
const HASH = "a".repeat(64);
const NOW = Date.parse("2026-12-18T12:00:00Z");

type StoredRow = AccessRow & {
  device_hash: string;
  requested_at?: string;
  request_ip_hash?: string | null;
};

/** In-memory table with the same unique device_hash rule as Postgres. */
const memoryStore = (rows: StoredRow[] = []) => {
  const writes: PendingRequest[] = [];
  const snapshot = () => JSON.stringify(rows);
  const store: AccessRequestStore = {
    find: (deviceHash) =>
      Promise.resolve(
        rows.find((row) => row.device_hash === deviceHash) ?? null,
      ),
    countRequestsSince: (sinceIso, ipHash) =>
      Promise.resolve(
        rows.filter((row) =>
          !!row.requested_at && row.requested_at >= sinceIso &&
          (!ipHash || row.request_ip_hash === ipHash)
        ).length,
      ),
    countPending: (playerUuid) =>
      Promise.resolve(
        rows.filter((row) =>
          row.status === "pending" &&
          (!playerUuid || row.player_uuid === playerUuid)
        ).length,
      ),
    insertPending: (request) => {
      if (rows.some((row) => row.device_hash === request.device_hash)) {
        return Promise.resolve("conflict");
      }
      writes.push(request);
      rows.push({
        id: `row-${rows.length}`,
        label: null,
        is_active: false,
        expires_at: null,
        status: "pending",
        ...request,
      });
      return Promise.resolve("inserted");
    },
  };
  return { store, rows, writes, snapshot };
};

const existing = (overrides: Partial<StoredRow>): StoredRow => ({
  id: "row-existing",
  device_hash: HASH,
  player_uuid: UUID,
  label: "friend",
  is_active: true,
  expires_at: null,
  status: "active",
  ...overrides,
});

const request = (overrides: Record<string, unknown> = {}) => ({
  deviceHash: HASH,
  uuid: UUID,
  username: "Steve_1",
  ipHash: "ip-1",
  ...overrides,
});

Deno.test("usernames follow the Minecraft character set and length", () => {
  assert(isValidUsername("Steve_1"));
  assert(isValidUsername("a"));
  assert(isValidUsername("A".repeat(16)));
  assert(!isValidUsername(""));
  assert(!isValidUsername("A".repeat(17)));
  assert(!isValidUsername("bad name"));
  assert(!isValidUsername("drop';--"));
  assert(!isValidUsername("Стив"));
  assert(!isValidUsername(42));
  assert(!isValidUsername(null));
});

Deno.test("status separates pending, active, revoked and expired rows", () => {
  assertEquals(accessStatus(null, UUID, NOW), "none");
  assertEquals(accessStatus(existing({}), UUID, NOW), "active");
  assertEquals(
    accessStatus(existing({ status: "pending", is_active: false }), UUID, NOW),
    "pending",
  );
  assertEquals(
    accessStatus(existing({ status: "revoked", is_active: false }), UUID, NOW),
    "revoked",
  );
  assertEquals(
    accessStatus(
      existing({ expires_at: "2026-12-18T11:59:59Z" }),
      UUID,
      NOW,
    ),
    "expired",
  );
  assertEquals(
    accessStatus(existing({ expires_at: "2026-12-19T00:00:00Z" }), UUID, NOW),
    "active",
  );
});

Deno.test("status never treats an inconsistent or foreign row as active", () => {
  // A pending row is inactive even if is_active were somehow true.
  assertEquals(
    accessStatus(existing({ status: "pending", is_active: true }), UUID, NOW),
    "pending",
  );
  assertEquals(
    accessStatus(existing({ status: "active", is_active: false }), UUID, NOW),
    "revoked",
  );
  assertEquals(
    accessStatus(existing({ status: "something" }), UUID, NOW),
    "revoked",
  );
  // Bound to another player or to nobody: reads as "none" and leaks nothing.
  assertEquals(accessStatus(existing({}), OTHER_UUID, NOW), "none");
  assertEquals(
    accessStatus(existing({ player_uuid: null }), UUID, NOW),
    "none",
  );
});

Deno.test("rows from before the migration fall back to is_active", () => {
  assertEquals(
    accessStatus(existing({ status: undefined }), UUID, NOW),
    "active",
  );
  assertEquals(
    accessStatus(
      existing({ status: undefined, is_active: false }),
      UUID,
      NOW,
    ),
    "revoked",
  );
});

Deno.test("a first request stores one inactive pending row", async () => {
  const db = memoryStore();
  const result = await submitAccessRequest(db.store, request(), NOW);

  assertEquals(result.outcome, "created");
  assertEquals(db.rows.length, 1);
  assertEquals(db.rows[0].status, "pending");
  assertEquals(db.rows[0].is_active, false);
  assertEquals(db.writes[0].device_hash, HASH);
  assertEquals(db.writes[0].player_uuid, UUID);
  assertEquals(db.writes[0].requested_username, "Steve_1");
  assertEquals(db.writes[0].requested_at, new Date(NOW).toISOString());
  assertEquals(requestStatus(result.outcome), "pending");
  assertEquals(requestHttpStatus(result.outcome), 200);
});

Deno.test("repeated clicks report already pending without duplicates", async () => {
  const db = memoryStore();
  await submitAccessRequest(db.store, request(), NOW);
  for (let i = 0; i < 10; i++) {
    const again = await submitAccessRequest(db.store, request(), NOW + i);
    assertEquals(again.outcome, "already_pending");
    assertEquals(requestStatus(again.outcome), "pending");
  }
  assertEquals(db.rows.length, 1);
  assertEquals(db.writes.length, 1);
});

Deno.test("a request never changes an active, revoked or expired row", async () => {
  const cases: [Partial<StoredRow>, string][] = [
    [{}, "already_active"],
    [{ status: "revoked", is_active: false }, "revoked"],
    [{ expires_at: "2026-01-01T00:00:00Z" }, "expired"],
  ];
  for (const [overrides, outcome] of cases) {
    const db = memoryStore([existing(overrides)]);
    const before = db.snapshot();
    const result = await submitAccessRequest(db.store, request(), NOW);

    assertEquals(result.outcome, outcome);
    assertEquals(db.snapshot(), before);
    assertEquals(db.writes.length, 0);
  }
  assertEquals(requestHttpStatus("revoked"), 403);
  assertEquals(requestHttpStatus("expired"), 403);
  assertEquals(requestStatus("already_active"), "active");
});

Deno.test("a device bound to another identity cannot be requested or taken over", async () => {
  for (const owner of [OTHER_UUID, null]) {
    for (const status of ["active", "pending", "revoked"]) {
      const db = memoryStore([
        existing({
          player_uuid: owner,
          status,
          is_active: status === "active",
        }),
      ]);
      const before = db.snapshot();
      const result = await submitAccessRequest(db.store, request(), NOW);

      assertEquals(result.outcome, "unavailable");
      assertEquals(db.snapshot(), before);
    }
  }
  assertEquals(requestHttpStatus("unavailable"), 403);
});

Deno.test("invalid usernames are rejected before any lookup or write", async () => {
  const db = memoryStore();
  let lookups = 0;
  const counting: AccessRequestStore = {
    ...db.store,
    find: (deviceHash) => {
      lookups++;
      return db.store.find(deviceHash);
    },
  };
  for (const username of ["", "bad name", "x".repeat(17), undefined, 7]) {
    const result = await submitAccessRequest(
      counting,
      request({ username }),
      NOW,
    );
    assertEquals(result.outcome, "invalid_username");
  }
  assertEquals(lookups, 0);
  assertEquals(db.rows.length, 0);
  assertEquals(requestHttpStatus("invalid_username"), 400);
});

Deno.test("one address is limited per hour, then allowed again", async () => {
  const db = memoryStore();
  for (let i = 0; i < REQUEST_LIMITS.perAddressPerWindow; i++) {
    const result = await submitAccessRequest(
      db.store,
      request({
        deviceHash: String(i).repeat(64),
        uuid: `${i}${UUID.slice(1)}`,
      }),
      NOW,
    );
    assertEquals(result.outcome, "created");
  }
  const blocked = await submitAccessRequest(
    db.store,
    request({ deviceHash: "f".repeat(64), uuid: OTHER_UUID }),
    NOW + 1000,
  );
  assertEquals(blocked.outcome, "rate_limited");
  assertEquals(blocked.retryAfterSecs, REQUEST_LIMITS.windowSecs);
  assertEquals(requestHttpStatus(blocked.outcome), 429);
  assertEquals(db.rows.length, REQUEST_LIMITS.perAddressPerWindow);

  // Another address is unaffected, and the first one recovers after the window.
  const other = await submitAccessRequest(
    db.store,
    request({ deviceHash: "e".repeat(64), uuid: OTHER_UUID, ipHash: "ip-2" }),
    NOW + 1000,
  );
  assertEquals(other.outcome, "created");
  const later = await submitAccessRequest(
    db.store,
    request({
      deviceHash: "f".repeat(64),
      uuid: "9".repeat(8) + UUID.slice(8),
    }),
    NOW + (REQUEST_LIMITS.windowSecs + 1) * 1000,
  );
  assertEquals(later.outcome, "created");
});

Deno.test("a player cannot queue unlimited devices", async () => {
  const db = memoryStore();
  for (let i = 0; i < REQUEST_LIMITS.perPlayerPending; i++) {
    const result = await submitAccessRequest(
      db.store,
      request({ deviceHash: String(i).repeat(64), ipHash: `ip-${i}` }),
      NOW,
    );
    assertEquals(result.outcome, "created");
  }
  const blocked = await submitAccessRequest(
    db.store,
    request({ deviceHash: "f".repeat(64), ipHash: "ip-fresh" }),
    NOW,
  );
  assertEquals(blocked.outcome, "rate_limited");
});

Deno.test("global caps hold without address information", async () => {
  const hourly = memoryStore();
  for (let i = 0; i < REQUEST_LIMITS.globalPerWindow; i++) {
    const id = i.toString(16).padStart(2, "0");
    const result = await submitAccessRequest(
      hourly.store,
      request({
        deviceHash: id.repeat(32),
        uuid: `${id}${UUID.slice(2)}`,
        ipHash: null,
      }),
      NOW,
    );
    assertEquals(result.outcome, "created");
  }
  const blocked = await submitAccessRequest(
    hourly.store,
    request({ deviceHash: "f".repeat(64), uuid: OTHER_UUID, ipHash: null }),
    NOW,
  );
  assertEquals(blocked.outcome, "rate_limited");

  const backlog = memoryStore(
    Array.from({ length: REQUEST_LIMITS.globalPending }, (_, i) =>
      existing({
        id: `old-${i}`,
        device_hash: i.toString(16).padStart(64, "0"),
        player_uuid: OTHER_UUID,
        status: "pending",
        is_active: false,
        requested_at: "2026-01-01T00:00:00.000Z",
      })),
  );
  const full = await submitAccessRequest(
    backlog.store,
    request({ deviceHash: "f".repeat(64) }),
    NOW,
  );
  assertEquals(full.outcome, "rate_limited");
});

Deno.test("limits never block the status of an existing request", async () => {
  const db = memoryStore();
  await submitAccessRequest(db.store, request(), NOW);
  for (let i = 1; i < REQUEST_LIMITS.perAddressPerWindow; i++) {
    await submitAccessRequest(
      db.store,
      request({
        deviceHash: String(i).repeat(64),
        uuid: `${i}${UUID.slice(1)}`,
      }),
      NOW,
    );
  }
  const again = await submitAccessRequest(db.store, request(), NOW);
  assertEquals(again.outcome, "already_pending");
});

Deno.test("a lost insert race reports the stored row", async () => {
  const db = memoryStore();
  let first = true;
  const racing: AccessRequestStore = {
    ...db.store,
    find: (deviceHash) => {
      if (first) {
        first = false;
        // Another submission lands between the lookup and the insert.
        db.rows.push(existing({ status: "pending", is_active: false }));
        return Promise.resolve(null);
      }
      return db.store.find(deviceHash);
    },
  };
  const result = await submitAccessRequest(racing, request(), NOW);
  assertEquals(result.outcome, "already_pending");
  assertEquals(db.rows.length, 1);
  assertEquals(db.writes.length, 0);
});

Deno.test("store failures surface instead of reporting success", async () => {
  const db = memoryStore();
  const failing: AccessRequestStore = {
    ...db.store,
    insertPending: () => Promise.reject(new Error("insert failed")),
  };
  let threw = false;
  try {
    await submitAccessRequest(failing, request(), NOW);
  } catch {
    threw = true;
  }
  assert(threw, "Expected the insert failure to propagate.");
});

Deno.test("denied checks describe the stored state", () => {
  assert(deniedMessage("pending").includes("pending approval"));
  assert(deniedMessage("revoked").includes("revoked"));
  assert(deniedMessage("expired").includes("expired"));
  assert(deniedMessage("none").includes("not on the Furrynix Client allowlist"));
});

Deno.test("addresses are read from the forwarding header and stored hashed", async () => {
  assertEquals(
    clientAddress(new Headers({ "x-forwarded-for": "203.0.113.7, 10.0.0.1" })),
    "203.0.113.7",
  );
  assertEquals(
    clientAddress(new Headers({ "x-real-ip": "203.0.113.8" })),
    "203.0.113.8",
  );
  assertEquals(clientAddress(new Headers()), null);
  assertEquals(
    clientAddress(new Headers({ "x-forwarded-for": "x".repeat(65) })),
    null,
  );

  const hash = await hashAddress("203.0.113.7", "salt-a");
  assert(/^[0-9a-f]{32}$/.test(hash));
  assert(!hash.includes("203"));
  assertEquals(await hashAddress("203.0.113.7", "salt-a"), hash);
  assert(await hashAddress("203.0.113.8", "salt-a") !== hash);
  assert(await hashAddress("203.0.113.7", "salt-b") !== hash);
});
