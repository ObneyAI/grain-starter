#!/bin/sh
set -eu

brick=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
version=0.1.0-beta.23
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT
cd "$build_dir"
npm install --ignore-scripts --no-audit --no-fund --no-save --prefix "$build_dir" \
    "@ui-sdk/core@$version" "@ui-sdk/web@$version"
cat > vendor.js <<'JS'
export { definePrimitive } from "@ui-sdk/core";
export { createParts } from "@ui-sdk/web";
export { createAgent } from "@ui-sdk/web/agent";
JS
assets="$brick/resources/web-api/public/assets"
bun build vendor.js --target browser --minify --define 'process.env.NODE_ENV="production"' \
    --outfile "$assets/ui-sdk-$version.js"
cmp node_modules/@ui-sdk/core/LICENSE node_modules/@ui-sdk/web/LICENSE
cp node_modules/@ui-sdk/core/LICENSE "$assets/LICENSE-ui-sdk"
