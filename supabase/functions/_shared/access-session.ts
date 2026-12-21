export type AccessSession = {
  v: 1;
  sub: string;
  dev: string;
  nonce: string;
  iat: number;
  exp: number;
  flags: 1;
  k: string;
};

export type SessionExpectations = {
  sub?: string;
  dev?: string;
  nonce?: string;
  now?: number;
};

const UUID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const HEX_128_PATTERN = /^[0-9a-f]{32}$/;
const DEVICE_HASH_PATTERN = /^[0-9a-f]{64}$/;
const MAX_SESSION_SECONDS = 24 * 60 * 60;

const base64UrlEncode = (bytes: Uint8Array) => {
  let binary = "";
  for (let offset = 0; offset < bytes.length; offset += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + 0x8000));
  }
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
};

const base64UrlDecode = (value: string): Uint8Array | null => {
  if (!/^[A-Za-z0-9_-]+$/.test(value) || value.length % 4 === 1) {
    return null;
  }
  try {
    const standard = value.replace(/-/g, "+").replace(/_/g, "/");
    const bytes = Uint8Array.from(
      atob(standard + "=".repeat((4 - standard.length % 4) % 4)),
      (c) => c.charCodeAt(0),
    );
    return base64UrlEncode(bytes) === value ? bytes : null;
  } catch {
    return null;
  }
};

const decodeBase64 = (value: string): Uint8Array => {
  if (
    !/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(
      value,
    )
  ) {
    throw new Error("Invalid key encoding.");
  }
  return Uint8Array.from(atob(value), (c) => c.charCodeAt(0));
};

const encodeBase64 = (bytes: Uint8Array) => {
  let binary = "";
  for (let offset = 0; offset < bytes.length; offset += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + 0x8000));
  }
  return btoa(binary);
};

const asArrayBuffer = (bytes: Uint8Array): ArrayBuffer => {
  const buffer = new ArrayBuffer(bytes.byteLength);
  new Uint8Array(buffer).set(bytes);
  return buffer;
};

export const isCanonicalUuid = (value: string) => UUID_PATTERN.test(value);

const MAX_NICKNAME_LENGTH = 32;

/**
 * Admin-assigned nickname shown in the client info overlay, taken from the allowlist label:
 * control characters removed, whitespace collapsed, at most 32 characters. Null when the label is blank.
 */
export const displayNickname = (label: string | null | undefined) => {
  if (typeof label !== "string") return null;
  const clean = label.replace(/[\u0000-\u001f\u007f]/g, " ").replace(/\s+/g, " ")
    .trim();
  return clean ? Array.from(clean).slice(0, MAX_NICKNAME_LENGTH).join("") : null;
};

export const isValidAccessSession = (
  value: unknown,
  expectations: SessionExpectations = {},
): value is AccessSession => {
  if (!value || typeof value !== "object" || Array.isArray(value)) return false;
  const session = value as Partial<AccessSession>;
  const keys = Object.keys(value).sort().join(",");
  if (keys !== "dev,exp,flags,iat,k,nonce,sub,v") return false;
  if (
    session.v !== 1 || session.flags !== 1 ||
    typeof session.sub !== "string" || !isCanonicalUuid(session.sub) ||
    typeof session.dev !== "string" || !DEVICE_HASH_PATTERN.test(session.dev) ||
    typeof session.nonce !== "string" || !HEX_128_PATTERN.test(session.nonce) ||
    typeof session.k !== "string" || !HEX_128_PATTERN.test(session.k) ||
    !Number.isSafeInteger(session.iat) || !Number.isSafeInteger(session.exp)
  ) return false;

  const now = expectations.now ?? Math.floor(Date.now() / 1000);
  if (
    (expectations.sub !== undefined && session.sub !== expectations.sub) ||
    (expectations.dev !== undefined && session.dev !== expectations.dev) ||
    (expectations.nonce !== undefined &&
      session.nonce !== expectations.nonce) ||
    session.iat! > now + 60 || session.exp! <= now ||
    session.exp! <= session.iat! ||
    session.exp! > session.iat! + MAX_SESSION_SECONDS
  ) return false;
  return true;
};

export const signAccessSession = async (
  session: AccessSession,
  privateKeyBase64: string,
) => {
  if (!isValidAccessSession(session, { now: session.iat })) {
    throw new Error("Invalid access session payload.");
  }
  const der = decodeBase64(privateKeyBase64);
  if (encodeBase64(der) !== privateKeyBase64) {
    throw new Error("Invalid key encoding.");
  }
  const key = await crypto.subtle.importKey(
    "pkcs8",
    asArrayBuffer(der),
    { name: "Ed25519" },
    false,
    ["sign"],
  );
  const payload = new TextEncoder().encode(JSON.stringify(session));
  const signature = new Uint8Array(
    await crypto.subtle.sign("Ed25519", key, payload),
  );
  if (signature.length !== 64) {
    throw new Error("Invalid Ed25519 signature length.");
  }
  return `${base64UrlEncode(payload)}.${base64UrlEncode(signature)}`;
};

export const verifyAccessSession = async (
  token: string,
  publicKeyBase64: string,
  expectations: SessionExpectations = {},
): Promise<AccessSession | null> => {
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const payloadBytes = base64UrlDecode(parts[0]);
  const signature = base64UrlDecode(parts[1]);
  if (!payloadBytes || !signature || signature.length !== 64) return null;

  try {
    const der = decodeBase64(publicKeyBase64);
    if (encodeBase64(der) !== publicKeyBase64) return null;
    const key = await crypto.subtle.importKey(
      "spki",
      asArrayBuffer(der),
      { name: "Ed25519" },
      false,
      ["verify"],
    );
    if (
      !await crypto.subtle.verify(
        "Ed25519",
        key,
        asArrayBuffer(signature),
        asArrayBuffer(payloadBytes),
      )
    ) return null;
    const parsed: unknown = JSON.parse(
      new TextDecoder("utf-8", { fatal: true }).decode(payloadBytes),
    );
    return isValidAccessSession(parsed, expectations) ? parsed : null;
  } catch {
    return null;
  }
};
