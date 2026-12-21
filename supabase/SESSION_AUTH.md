# Signed access sessions

`verify-access` issues compact tokens containing base64url-encoded UTF-8 JSON and a base64url Ed25519 signature over those exact JSON bytes. Requests require a lowercase canonical player UUID, a 64-character lowercase device hash, and a fresh 32-character lowercase hex nonce. The UUID must already be assigned to that device in `device_access`; no function claims or binds a UUID automatically. Tokens last at most 24 hours and are shortened to the allowlist row's expiry.

## Key setup

Generate a new keypair in a private directory outside this repository:

```sh
./supabase/scripts/generate-ed25519-keys.sh
```

The helper creates PKCS#8 private-key DER and SPKI public-key DER, both base64 encoded, with private files created under `umask 077`. It does not change permissions on the selected directory, overwrite existing key files, or print key material. It also writes a mode-600 `supabase-secrets.env`; run the printed `supabase secrets set --env-file ...` command from a trusted shell, then delete `access-ed25519-private.pkcs8.b64` and `supabase-secrets.env` after provisioning succeeds. Keep only the public key file available for the client build. Never commit any generated key or env file, and use encrypted local storage while provisioning artifacts exist.

`ACCESS_ED25519_PRIVATE_KEY` is used only to issue tokens; `ACCESS_ED25519_PUBLIC_KEY` is the verification key the client build must embed. The private key belongs only in Supabase Edge Function secrets and a short-lived, access-controlled provisioning file. Do not paste it into chat, logs, screenshots, shell command arguments, or source control.

## Bind allowlist records and deploy

Apply migrations with `supabase db push`, including `20261208_signed_access_sessions.sql`. Then manually assign each existing allowlist row its already-known Minecraft player UUID, for example:

```sql
update public.device_access
set player_uuid = '123e4567-e89b-12d3-a456-426614174000'
where device_hash = '<64-character-lowercase-device-hash>';
```

Rows with no preassigned UUID remain unable to authenticate. Use the player's existing UUID for offline/cracked launchers; no Mojang session proof is required. This UUID/device-hash pair is an application allowlist binding, not Mojang authentication or hardware attestation: the client-reported device hash is not cryptographic proof of a physical device. Treat the full device hash as a sensitive identifier; restrict it to authorized operations and avoid publishing it in tickets, logs, screenshots, or chat.

Set the two secrets using the helper's printed command, then deploy the access function:

```sh
supabase functions deploy verify-access
```

The client sends the publishable key in the `apikey` header. The function authenticates this header with `withSupabase({ auth: "publishable" })` and verifies the active device binding before issuing a signed session. The mod verifies the signature and bound claims before granting access.

## Client version and update metadata

Clients from 0.1.1 send `client_version` (`major.minor.patch`) in the `verify-access` body. Release policy comes from the Edge Function secrets described in [SUPABASE_SETUP.md](../SUPABASE_SETUP.md#releases-and-updates); the rules live in `functions/_shared/release-policy.ts`.

- With `MIN_CLIENT_VERSION` unset, a missing or malformed `client_version` is accepted (0.1.0 compatibility).
- With it set, a missing, malformed, or lower version is rejected by the access function with HTTP 403, `error: "update_required"`, and the fields below. 403 makes pre-0.1.1 clients drop their cached session rather than treat the reply as an outage.
- A successful `verify-access` response adds `latest_version`, `min_supported_version`, `update_available`, `update_required`, and `changelog` next to `token`. These fields are outside the signed token, so token bytes, Ed25519 verification, and the session cache are unchanged; the client keeps update metadata in memory only.
- `download_url` is a Storage signed URL valid for 10 minutes, created with the service-role client and a `download` filename. It is generated only when an update is available or required **and** the request's UUID/device pair is active in `device_access`. Otherwise the field is omitted. The client opens only absolute `https` URLs.

## Access requests

A body with `"action": "request_access"` and `"username"` submits an in-mod access request instead of a check; the same UUID, device hash, nonce and version rules apply first. The reply never contains a token: `allowed` is `false` and `request_status` is `pending` (HTTP 200, new or already stored), `active` (200, the device already has access and should run a normal check), `revoked`, `expired` or `unavailable` (403), `rate_limited` (429, with `retry_after_secs`), `invalid_username` (400) or `error` (503). The request path can only read and insert: see `functions/_shared/access-request.ts` and [SUPABASE_SETUP.md](../SUPABASE_SETUP.md#access-requests). A denied normal check additionally reports `access_status` (`pending`, `revoked`, `expired` or `none`), which lets the client show "Request pending approval" right after a restart. A device hash bound to another UUID always reads as `none`.

## Tests

Run the Web Crypto protocol and release-policy tests with:

```sh
deno test supabase/functions/_shared/
```
