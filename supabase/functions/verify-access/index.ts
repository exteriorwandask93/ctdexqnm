import { withSupabase } from "npm:@supabase/server";
import {
  type AccessRequestStore,
  type AccessRow,
  accessStatus,
  clientAddress,
  deniedMessage,
  hashAddress,
  requestHttpStatus,
  requestMessage,
  requestStatus,
  submitAccessRequest,
} from "../_shared/access-request.ts";
import {
  type AccessSession,
  displayNickname,
  isCanonicalUuid,
  signAccessSession,
} from "../_shared/access-session.ts";
import {
  evaluateClientVersion,
  readReleasePolicy,
  resolveDownloadUrl,
  storageSigner,
  updateFields,
  updateRequiredMessage,
} from "../_shared/release-policy.ts";

type VerifyRequest = {
  device_hash?: string;
  uuid?: string;
  nonce?: string;
  device_code?: string;
  mod_version?: string;
  client_version?: unknown;
  platform?: string;
  /** Absent for a normal access check; "request_access" submits an in-mod access request (0.1.5+). */
  action?: unknown;
  username?: unknown;
};

const json = (body: Record<string, unknown>, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "no-store",
    },
  });

const isHexHash = (value: string) => /^[0-9a-f]{64}$/.test(value);
const isNonce = (value: string) => /^[0-9a-f]{32}$/.test(value);

const randomHex = (bytes: number) => {
  const value = crypto.getRandomValues(new Uint8Array(bytes));
  return Array.from(value, (byte) => byte.toString(16).padStart(2, "0")).join(
    "",
  );
};

type AdminClient = {
  // deno-lint-ignore no-explicit-any
  from: (table: string) => any;
};

/** The only table operations the request path can reach: reads, counts and one insert. */
const requestStore = (admin: AdminClient): AccessRequestStore => {
  const count = async (
    // deno-lint-ignore no-explicit-any
    filter: (query: any) => any,
  ): Promise<number> => {
    const { count, error } = await filter(
      admin.from("device_access").select("id", { count: "exact", head: true }),
    );
    if (error || typeof count !== "number") {
      throw new Error("Access request count failed.");
    }
    return count;
  };
  return {
    find: async (deviceHash) => {
      const { data, error } = await admin
        .from("device_access")
        .select("*")
        .eq("device_hash", deviceHash)
        .maybeSingle();
      if (error) throw new Error("Access request lookup failed.");
      return data as AccessRow | null;
    },
    countRequestsSince: (sinceIso, ipHash) =>
      count((query) => {
        const recent = query.gte("requested_at", sinceIso);
        return ipHash ? recent.eq("request_ip_hash", ipHash) : recent;
      }),
    countPending: (playerUuid) =>
      count((query) => {
        const pending = query.eq("status", "pending");
        return playerUuid ? pending.eq("player_uuid", playerUuid) : pending;
      }),
    insertPending: async (pending) => {
      const { error } = await admin.from("device_access").insert({
        ...pending,
        status: "pending",
        is_active: false,
      });
      if (!error) return "inserted";
      if (error.code === "23505") return "conflict";
      throw new Error("Access request insert failed.");
    },
  };
};

export default {
  fetch: withSupabase({ auth: "publishable" }, async (request, ctx) => {
    if (request.method !== "POST") {
      return json({ allowed: false, message: "Method not allowed." }, 405);
    }

    let body: VerifyRequest;
    try {
      const parsed = await request.json();
      if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
        return json({ allowed: false, message: "Invalid JSON body." }, 400);
      }
      body = parsed;
    } catch {
      return json({ allowed: false, message: "Invalid JSON body." }, 400);
    }

    const deviceHash = typeof body.device_hash === "string"
      ? body.device_hash.trim().toLowerCase()
      : "";
    if (!isHexHash(deviceHash)) {
      return json({ allowed: false, message: "Invalid device hash." }, 400);
    }
    const uuid = body.uuid ?? "";
    if (typeof uuid !== "string" || !isCanonicalUuid(uuid)) {
      return json({ allowed: false, message: "Invalid player UUID." }, 400);
    }
    const nonce = body.nonce ?? "";
    if (typeof nonce !== "string" || !isNonce(nonce)) {
      return json({ allowed: false, message: "Invalid request nonce." }, 400);
    }

    const requesting = body.action === "request_access";
    if (body.action !== undefined && !requesting) {
      return json({ allowed: false, message: "Unknown action." }, 400);
    }

    const nowIso = new Date().toISOString();
    const now = Math.floor(Date.now() / 1000);
    // device_hash is unique. `*` keeps this lookup working before the access-request migration is applied.
    const { data: row, error } = await ctx.supabaseAdmin
      .from("device_access")
      .select("*")
      .eq("device_hash", deviceHash)
      .maybeSingle<AccessRow>();

    if (error) {
      return json({ allowed: false, message: "Access lookup failed." }, 500);
    }

    const status = accessStatus(row, uuid);
    const active = status === "active";
    const data = active ? row : null;

    const policy = readReleasePolicy();
    const version = evaluateClientVersion(body.client_version, policy);
    const sign = storageSigner(ctx.supabaseAdmin);
    if (version.updateRequired) {
      const downloadUrl = await resolveDownloadUrl(
        active,
        policy,
        version,
        sign,
      );
      // 403 so pre-0.1.1 clients drop their cached session instead of treating this as an outage.
      return json(
        {
          allowed: false,
          error: "update_required",
          message: updateRequiredMessage(version, !!downloadUrl),
          checked_at: nowIso,
          ...updateFields(policy, version, downloadUrl),
        },
        403,
      );
    }

    if (requesting) {
      try {
        const address = clientAddress(request.headers);
        const salt = Deno.env.get("ACCESS_REQUEST_SALT") ??
          Deno.env.get("ACCESS_ED25519_PRIVATE_KEY");
        const result = await submitAccessRequest(
          requestStore(ctx.supabaseAdmin),
          {
            deviceHash,
            uuid,
            username: body.username,
            ipHash: address && salt ? await hashAddress(address, salt) : null,
          },
        );
        return json(
          {
            allowed: false,
            request_status: requestStatus(result.outcome),
            message: requestMessage(result.outcome),
            checked_at: nowIso,
            ...(result.retryAfterSecs
              ? { retry_after_secs: result.retryAfterSecs }
              : {}),
          },
          requestHttpStatus(result.outcome),
        );
      } catch {
        return json(
          {
            allowed: false,
            request_status: "error",
            message: "Access requests are unavailable right now.",
          },
          503,
        );
      }
    }

    if (!active || !data) {
      return json(
        {
          allowed: false,
          access_status: status,
          message: deniedMessage(status),
          checked_at: nowIso,
        },
        403,
      );
    }

    const privateKey = Deno.env.get("ACCESS_ED25519_PRIVATE_KEY");
    if (!privateKey) {
      return json(
        { allowed: false, message: "Access service unavailable." },
        503,
      );
    }
    const exp = data.expires_at
      ? Math.min(
        now + 24 * 60 * 60,
        Math.floor(Date.parse(data.expires_at) / 1000),
      )
      : now + 24 * 60 * 60;
    if (exp <= now) {
      return json({
        allowed: false,
        message: "This device is not on the Furrynix Client allowlist.",
      }, 403);
    }

    const session: AccessSession = {
      v: 1,
      sub: uuid,
      dev: deviceHash,
      nonce,
      iat: now,
      exp,
      flags: 1,
      k: randomHex(16),
    };
    let token: string;
    try {
      token = await signAccessSession(session, privateKey);
    } catch {
      return json(
        { allowed: false, message: "Access service unavailable." },
        503,
      );
    }

    await ctx.supabaseAdmin
      .from("device_access")
      .update({
        last_seen_at: nowIso,
        last_seen_version: version.clientVersion ??
          (typeof body.mod_version === "string"
            ? body.mod_version.slice(0, 128)
            : null),
        last_seen_platform: typeof body.platform === "string"
          ? body.platform.slice(0, 128)
          : null,
      })
      .eq("id", data.id);

    return json({
      allowed: true,
      token,
      message: data.label
        ? `Access granted for ${data.label}.`
        : "Access granted.",
      nickname: displayNickname(data.label),
      checked_at: nowIso,
      refresh_after_secs: 900,
      ...updateFields(
        policy,
        version,
        await resolveDownloadUrl(true, policy, version, sign),
      ),
    });
  }),
};
