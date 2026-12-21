#!/usr/bin/env sh
set -eu

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd -P)
repo_root=$(CDPATH= cd -- "$script_dir/../.." && pwd -P)
key_dir=${1:-"$HOME/.config/furrynixclient/access-keys"}
umask 077

case "$key_dir" in
  /*) ;;
  *) key_dir="$PWD/$key_dir" ;;
esac
mkdir -p "$key_dir"
key_dir=$(CDPATH= cd -- "$key_dir" && pwd -P)
case "$key_dir/" in
  "$repo_root/"*) echo "Choose a key directory outside the repository." >&2; exit 1 ;;
esac

private_key="$key_dir/access-ed25519-private.pkcs8.b64"
public_key="$key_dir/access-ed25519-public.spki.b64"
secrets_file="$key_dir/supabase-secrets.env"
if [ -e "$private_key" ] || [ -e "$public_key" ] || [ -e "$secrets_file" ]; then
  echo "Refusing to overwrite existing key files in the selected directory." >&2
  exit 1
fi

pem=
private_der=
public_der=
private_tmp=
public_tmp=
secrets_tmp=
cleanup() {
  [ -z "$pem" ] || rm -f "$pem"
  [ -z "$private_der" ] || rm -f "$private_der"
  [ -z "$public_der" ] || rm -f "$public_der"
  [ -z "$private_tmp" ] || rm -f "$private_tmp"
  [ -z "$public_tmp" ] || rm -f "$public_tmp"
  [ -z "$secrets_tmp" ] || rm -f "$secrets_tmp"
}
trap cleanup EXIT HUP INT TERM

pem=$(mktemp "$key_dir/access-ed25519.XXXXXX.pem")
private_der=$(mktemp "$key_dir/access-ed25519-private.XXXXXX.der")
public_der=$(mktemp "$key_dir/access-ed25519-public.XXXXXX.der")
private_tmp=$(mktemp "$key_dir/access-ed25519-private.XXXXXX.b64")
public_tmp=$(mktemp "$key_dir/access-ed25519-public.XXXXXX.b64")
secrets_tmp=$(mktemp "$key_dir/supabase-secrets.XXXXXX.env")

openssl genpkey -algorithm Ed25519 -out "$pem"
openssl pkey -in "$pem" -outform DER -out "$private_der"
openssl pkey -in "$pem" -pubout -outform DER -out "$public_der"
openssl base64 -A -in "$private_der" -out "$private_tmp"
openssl base64 -A -in "$public_der" -out "$public_tmp"
chmod 600 "$private_tmp" "$public_tmp" "$secrets_tmp"

{
  printf 'ACCESS_ED25519_PRIVATE_KEY='
  cat "$private_tmp"
  printf '\nACCESS_ED25519_PUBLIC_KEY='
  cat "$public_tmp"
  printf '\n'
} > "$secrets_tmp"

mv "$private_tmp" "$private_key"
private_tmp=
mv "$public_tmp" "$public_key"
public_tmp=
mv "$secrets_tmp" "$secrets_file"
secrets_tmp=
rm -f "$pem" "$private_der" "$public_der"
pem=
private_der=
public_der=

shell_quote() {
  printf "'"
  printf '%s' "$1" | sed "s/'/'\\\\''/g"
  printf "'"
}

printf 'Generated Ed25519 keys in: %s\n' "$key_dir"
printf 'Provision secrets without displaying key material:\n  supabase secrets set --env-file '
shell_quote "$secrets_file"
printf '\nKeep %s available for the client build. After provisioning succeeds, securely remove %s and %s; retain the public key only.\n' \
  "$public_key" "$private_key" "$secrets_file"
