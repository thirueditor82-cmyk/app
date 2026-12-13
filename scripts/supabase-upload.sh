#!/usr/bin/env bash
# Uploads a file to the public "downloads" bucket on Supabase Storage (replacing the old copy) and
# prints its public link. Usage: scripts/supabase-upload.sh <file> <name-in-bucket> <content-type>
# Skipped when the Supabase secrets aren't set (see supabase-env.sh).
set -euo pipefail
file=$1; name=$2; type=$3
if [ -z "${SUPABASE_SERVICE_KEY:-}" ]; then echo "Supabase not set up: skipping upload of $name"; exit 0; fi
size=$(wc -c < "$file")
if [ "$size" -gt 50000000 ]; then
  echo "::warning::$name is $((size / 1000000)) MB, over Supabase's free 50 MB file limit: kept on GitHub only"
  exit 0
fi
curl -sSf -X POST "$SUPABASE_URL/storage/v1/object/downloads/$name" \
  -H "Authorization: Bearer $SUPABASE_SERVICE_KEY" -H "apikey: $SUPABASE_SERVICE_KEY" \
  -H "x-upsert: true" -H "Content-Type: $type" -H "Cache-Control: max-age=60" \
  --data-binary @"$file" > /dev/null
echo "Download link: $SUPABASE_URL/storage/v1/object/public/downloads/$name"
