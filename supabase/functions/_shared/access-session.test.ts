import {
  type AccessSession,
  displayNickname,
  signAccessSession,
  verifyAccessSession,
} from "./access-session.ts";

const assert = (condition: unknown, message = "Assertion failed") => {
  if (!condition) throw new Error(message);
};

const assertNull = (value: unknown) =>
  assert(value === null, "Expected session verification to fail.");

const keyPair = async () => {
  const pair = await crypto.subtle.generateKey({ name: "Ed25519" }, true, [
    "sign",
    "verify",
  ]) as CryptoKeyPair;
  const privateKeyBase64 = btoa(
    String.fromCharCode(
      ...new Uint8Array(
        await crypto.subtle.exportKey("pkcs8", pair.privateKey),
      ),
    ),
  );
  const publicKeyBase64 = btoa(
    String.fromCharCode(
      ...new Uint8Array(await crypto.subtle.exportKey("spki", pair.publicKey)),
    ),
  );
  return { privateKeyBase64, publicKeyBase64 };
};

const payload = (now: number): AccessSession => ({
  v: 1,
  sub: "123e4567-e89b-12d3-a456-426614174000",
  dev: "a".repeat(64),
  nonce: "b".repeat(32),
  iat: now,
  exp: now + 86_400,
  flags: 1,
  k: "c".repeat(32),
});

const tokenParts = (token: string) => token.split(".");
const encodeUrl = (value: string) =>
  btoa(value).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
const decodeUrl = (value: string) =>
  atob(
    value.replace(/-/g, "+").replace(/_/g, "/") +
      "=".repeat((4 - value.length % 4) % 4),
  );

Deno.test("Ed25519 access session round-trips", async () => {
  const now = 1_800_000_000;
  const keys = await keyPair();
  const expected = payload(now);
  const token = await signAccessSession(expected, keys.privateKeyBase64);
  const actual = await verifyAccessSession(token, keys.publicKeyBase64, {
    now,
    ...expected,
  });
  assert(JSON.stringify(actual) === JSON.stringify(expected));
});

Deno.test("rejects a changed signed payload", async () => {
  const now = 1_800_000_000;
  const keys = await keyPair();
  const token = await signAccessSession(payload(now), keys.privateKeyBase64);
  const [encoded, signature] = tokenParts(token);
  const altered = JSON.parse(decodeUrl(encoded));
  altered.exp -= 1;
  await assertNull(
    await verifyAccessSession(
      `${encodeUrl(JSON.stringify(altered))}.${signature}`,
      keys.publicKeyBase64,
      { now },
    ),
  );
});

Deno.test("rejects a changed signature", async () => {
  const now = 1_800_000_000;
  const keys = await keyPair();
  const [encoded, signature] = tokenParts(
    await signAccessSession(payload(now), keys.privateKeyBase64),
  );
  const changed = `${signature[0] === "A" ? "B" : "A"}${signature.slice(1)}`;
  await assertNull(
    await verifyAccessSession(`${encoded}.${changed}`, keys.publicKeyBase64, {
      now,
    }),
  );
});

Deno.test("checks expected request nonce", async () => {
  const now = 1_800_000_000;
  const keys = await keyPair();
  const token = await signAccessSession(payload(now), keys.privateKeyBase64);
  await assertNull(
    await verifyAccessSession(token, keys.publicKeyBase64, {
      now,
      nonce: "d".repeat(32),
    }),
  );
});

Deno.test("checks the bound UUID and device hash", async () => {
  const now = 1_800_000_000;
  const keys = await keyPair();
  const token = await signAccessSession(payload(now), keys.privateKeyBase64);
  await assertNull(
    await verifyAccessSession(token, keys.publicKeyBase64, {
      now,
      sub: "123e4567-e89b-12d3-a456-426614174001",
    }),
  );
  await assertNull(
    await verifyAccessSession(token, keys.publicKeyBase64, {
      now,
      dev: "d".repeat(64),
    }),
  );
});

Deno.test("rejects expired or future-issued sessions", async () => {
  const keys = await keyPair();
  const expired = payload(1_800_000_000);
  const expiredToken = await signAccessSession(expired, keys.privateKeyBase64);
  await assertNull(
    await verifyAccessSession(expiredToken, keys.publicKeyBase64, {
      now: expired.exp,
    }),
  );

  const future = payload(1_800_000_100);
  const futureToken = await signAccessSession(future, keys.privateKeyBase64);
  await assertNull(
    await verifyAccessSession(futureToken, keys.publicKeyBase64, {
      now: 1_800_000_000,
    }),
  );
});

Deno.test("nickname comes from a cleaned allowlist label", () => {
  assert(displayNickname("  furrynix  ") === "furrynix");
  assert(displayNickname("fur\tty\nnix") === "fur ty nix");
  assert(displayNickname("x".repeat(40)) === "x".repeat(32));
  assertNull(displayNickname("   "));
  assertNull(displayNickname(null));
  assertNull(displayNickname(undefined));
});
