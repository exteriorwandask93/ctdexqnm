# Supabase access and releases

1. Link the Supabase CLI to the intended project and run `supabase db push`. This creates the device allowlist, UUID bindings and access-request fields.
2. Run `./supabase/scripts/generate-ed25519-keys.sh` outside any Git-managed key directory. Use the printed command to set `ACCESS_ED25519_PRIVATE_KEY` (PKCS#8) and `ACCESS_ED25519_PUBLIC_KEY` (SPKI) in Supabase Secrets. Keep the private key out of Git, Gradle, and client jars.
3. Backfill each existing allowlist row with its player's UUID and enroll new users as described below. Deploy the access function: `supabase functions deploy verify-access`.
4. Build the mod with the same public key from step 2:

   ```sh
   ACCESS_ED25519_PUBLIC_KEY="$(cat "$HOME/.config/furrynixclient/access-keys/access-ed25519-public.spki.b64")" \
     ./gradlew obfuscateRelease
   ```

   Distribute the `*-release-obf.jar` from `build/libs/`. You can also supply the public key with `-PaccessEd25519PublicKey`. A build with no public key is useful for code verification but cannot grant player access. Tagged releases are built and uploaded by CI; see [Releases and updates](#releases-and-updates).

See [the signed protocol notes](supabase/SESSION_AUTH.md) for the wire format and server checks.

## Releases and updates

Release jars live only in a private Supabase Storage bucket. Players never get a public link: `verify-access` hands an allowlisted device a signed URL that expires after 10 minutes, and the mod opens it in the system browser.

### One-time setup

1. Create the private bucket: Dashboard → **Storage** → **New bucket**, name `mod-releases`, **Public bucket** off. No storage policies are needed; CI and the Edge Functions use the service-role key.
2. Add the GitHub Actions settings of the repository that hosts the code (repository → **Settings** → **Secrets and variables** → **Actions**):

   | Name | Kind | Value |
   | --- | --- | --- |
   | `ACCESS_ED25519_PUBLIC_KEY` | Secret, required | The SPKI public key from `generate-ed25519-keys.sh` (never the private key) |
   | `SUPABASE_SERVICE_ROLE_KEY` | Secret, required for uploads | The project's service-role (or `sb_secret_…`) key |
   | `SUPABASE_URL` | Secret or variable, required for uploads | `https://YOUR_PROJECT.supabase.co` |
   | `UPDATE_STORAGE_BUCKET` | Secret or variable, optional | Bucket name; defaults to `mod-releases` |

   The workflows contain no repository name, owner or credential: they read only these settings and `gradle.properties`. After moving the code to another GitHub repository (or forking it), re-create the settings above there and keep using the same Supabase project; nothing else needs editing. Actions secrets are never copied between repositories.

3. Set the Edge Function secrets. All are optional and take effect without redeploying:

   | Secret | Meaning |
   | --- | --- |
   | `UPDATE_STORAGE_BUCKET` | Bucket to sign downloads from (`mod-releases`); without it no `download_url` is sent |
   | `LATEST_CLIENT_VERSION` | Newest release, e.g. `1.0.0`; older clients that send a version see an update badge |
   | `MIN_CLIENT_VERSION` | Oldest accepted version; older clients **and clients that send no version (0.1.0)** are rejected by the access function |
   | `UPDATE_CHANGELOG` | One-line summary shown with the update (max 500 characters) |
   | `UPDATE_STORAGE_PATH` | Object path override; default `releases/v<LATEST>/furrynix-client-<LATEST>-release-obf.jar`, which is where CI uploads |

   Versions must be plain `major.minor.patch` (a leading `v` is accepted); an invalid value is logged and ignored.

### Publishing a release

Every push and pull request runs `.github/workflows/ci.yml` (Gradle `test build` and the Deno tests of the shared function code); it needs no secrets.

Pushing a tag `v<mod_version>` runs `.github/workflows/release.yml`: it checks the tag against `mod_version` in `gradle.properties`, runs `./gradlew --no-daemon clean test build obfuscateRelease` with `ACCESS_ED25519_PUBLIC_KEY`, writes a `.sha256`, uploads both files to `<bucket>/releases/v<version>/` (overwriting with `x-upsert`), and keeps them as a 7-day workflow artifact. Nothing is published to GitHub Releases. A manual **Run workflow** builds only, unless **Upload** is ticked.

### Furrynix Client v1.0.0

1. Keep the existing signing key pair and private bucket. Verify the Actions settings above in [Webbripruner/furrynix-client](https://github.com/Webbripruner/furrynix-client).
2. Push tag `v1.0.0` on the release commit. Confirm the Release workflow uploaded `releases/v1.0.0/furrynix-client-1.0.0-release-obf.jar` and its SHA-256 file before announcing the update.
3. Deploy `supabase functions deploy verify-access` for the new artifact prefix. Remove any stale `UPDATE_STORAGE_PATH` override and set `supabase secrets set LATEST_CLIENT_VERSION=1.0.0`. Leave the minimum version unchanged until rollout is complete.
4. Retire the obsolete sharing function in the Supabase dashboard if previously deployed. No client upgrade requires deleting stored data. Users on builds without update notifications need the release delivered privately.

For later releases, bump `mod_version`, push the tag, then set `LATEST_CLIENT_VERSION` (and `MIN_CLIENT_VERSION` only when the old build must stop working). 0.1.1+ clients show an **Update** button in the menu header for optional updates, and an update-required screen with **Download update** when below the minimum.

## Nicknames in the info overlay (0.1.4+)

The in-game info overlay (nickname · FPS · ping) shows the allowlist row's `label` as the player's nickname. `verify-access` returns it as `nickname` next to the signed token; it is display-only and not part of the signed session. Clients fall back to the Minecraft username when the label is empty or the function has not been redeployed yet.

No migration is needed. Redeploy the function once, then set or change a nickname at any time (the client picks it up on its next access check, within 15 minutes):

```sh
supabase functions deploy verify-access
```

```sql
update public.device_access
set label = 'furrynix'
where device_hash = '<full-device-hash>';
```

Labels are trimmed, collapsed to one line and cut to 32 characters before they are sent.

## Access requests

From 0.1.5 a denied player can press **Request access** in the access screen. `verify-access` then stores one row in `public.device_access` with `status = 'pending'` (and `is_active = false`), the device hash, the player UUID, the reported Minecraft username (`requested_username`) and `requested_at`. The player sees "Request pending approval" until you decide; the client re-checks every minute, so approval takes effect without a restart.

Apply the migration and redeploy the function (migration first):

```sh
supabase db push
supabase functions deploy verify-access
```

Pending requests, oldest first:

```sql
select id, requested_username, player_uuid, device_hash, requested_at
from public.device_access
where status = 'pending'
order by requested_at;
```

Approve one and give it the nickname shown in the mod (`label`). The `status = 'pending'` filter makes the statement a no-op for anything that is not waiting:

```sql
update public.device_access
set status = 'active', label = 'friend-name'
where id = '<request-id>' and status = 'pending';
```

Reject a request so that this device cannot ask again, or delete the row to let it ask again later:

```sql
update public.device_access set status = 'revoked' where id = '<request-id>' and status = 'pending';
delete from public.device_access where id = '<request-id>' and status = 'pending';
```

`status` is `pending`, `active` or `revoked`, and a trigger keeps it in step with `is_active`: setting `status` updates `is_active`, and the older `set is_active = false` / `true` still works and updates `status`. Only `active` rows that have not expired can authenticate.

What a request can and cannot do:

- It only inserts. An existing row for the device hash (active, pending, revoked, expired, or bound to another UUID) is reported back and never changed, so a request cannot activate, re-activate or take over anything. Repeated clicks return "already pending" for the same row.
- The username is informational. It must match `[A-Za-z0-9_]{1,16}` and is never used for authentication; approve by UUID and device hash as before.
- Limits: 3 new requests per address per hour, 3 waiting requests per player UUID, 30 new requests per hour and 300 waiting requests in total. Over a limit the function answers HTTP 429. The address is stored only as a keyed hash (`request_ip_hash`); set the optional secret `ACCESS_REQUEST_SALT` to key it, otherwise the signing key is used as key material. The per-address limit relies on the platform's forwarded address, so the global caps are the hard bound.
- Old clients keep working unchanged: they send no `action`, and the extra `access_status` field on a denied check (`pending`, `revoked`, `expired`, `none`) is ignored by them.

## Enroll or revoke access

Instead of waiting for a request, you can still enroll a device by hand. Have the player use **Copy ID** in the access screen and send the two values to the operator privately. Use the UUID reported by the mod, not one looked up by username: offline launchers may use a different UUID for the same name.

```sql
insert into public.device_access (device_hash, player_uuid, label)
values ('<full-device-hash>', '<player-uuid>', 'friend-name');
```

For an existing row, set `player_uuid` with an `update` filtered by its device hash. The mod does not require a Mojang account or session proof. Setting `is_active = false` (equivalently `status = 'revoked'`) or expiring a row prevents session renewal. A client that cannot contact the server can keep using its existing signed proof locally until the proof expires (at most 24 hours).

Treat the full device hash and session tokens as credentials. This is an allowlist for a supplied UUID and device fingerprint, not an attestation of a Mojang account or physical hardware. Keep the Supabase private key and service-role key server-side.

## Client settings and local files

The mod ships with a Supabase URL and publishable key. To point a development client at another project, put these settings in `.minecraft/config/furrynixclient/access.json` and build with that project's signing public key:

```json
{
  "supabaseUrl": "https://YOUR_PROJECT.supabase.co",
  "publishableKey": "YOUR_PUBLISHABLE_KEY",
  "functionName": "verify-access",
  "requestTimeoutMs": 5000,
  "refreshIntervalSeconds": 900,
  "fingerprintSalt": "grenadehelper-v1"
}
```

The first run needs a network connection to receive a signed token. Old unsigned cache files do not grant access. Keep the fingerprint salt unchanged to retain existing allowlist bindings. The release protections raise the cost of client patching but do not make a jar running on a user's machine a trust boundary. Cloud authorization is always enforced by Supabase.
