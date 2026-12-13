#!/usr/bin/env bash
# Used by the GitHub workflows. Reads the Supabase project's address and keys through the
# Supabase Management API and exports them to the following steps:
#   SUPABASE_URL, SUPABASE_ANON_KEY  – public, built into the apps
#   SUPABASE_SERVICE_KEY             – secret, only used in CI to upload downloads (masked in logs)
# Needs SUPABASE_ACCESS_TOKEN and SUPABASE_PROJECT_REF. Without them it does nothing, and the
# apps are built "not connected".
set -euo pipefail
if [ -z "${SUPABASE_ACCESS_TOKEN:-}" ] || [ -z "${SUPABASE_PROJECT_REF:-}" ]; then
  echo "::warning::Supabase secrets not set: Buddy will show 'not connected'"
  exit 0
fi
keys=$(curl -sSf "https://api.supabase.com/v1/projects/$SUPABASE_PROJECT_REF/api-keys?reveal=true" \
  -H "Authorization: Bearer $SUPABASE_ACCESS_TOKEN")
# Prefer the classic "anon"/"service_role" keys; fall back to the newer publishable/secret keys.
anon=$(jq -r 'map(select(.name=="anon"))[0].api_key // map(select(.type=="publishable"))[0].api_key // empty' <<<"$keys")
service=$(jq -r 'map(select(.name=="service_role"))[0].api_key // map(select(.type=="secret"))[0].api_key // empty' <<<"$keys")
if [ -z "$anon" ]; then echo "::error::Could not read the Supabase anon key"; exit 1; fi
[ -n "$service" ] && echo "::add-mask::$service"
{
  echo "SUPABASE_URL=https://$SUPABASE_PROJECT_REF.supabase.co"
  echo "SUPABASE_ANON_KEY=$anon"
  [ -n "$service" ] && echo "SUPABASE_SERVICE_KEY=$service"
} >> "${GITHUB_ENV:-/dev/stdout}"
echo "Supabase project: https://$SUPABASE_PROJECT_REF.supabase.co"
