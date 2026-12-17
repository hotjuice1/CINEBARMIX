#!/usr/bin/env bash
# Run once from Git Bash with GitHub CLI and a JDK. Never commit the keystore.
set -euo pipefail
umask 077
repo=hotjuice1/CINEBARMIX
name=CINEBARMIX_TEST_KEYSTORE_B64
key=${1:-"$HOME/.cinebarmix/test.keystore"}
export GH_HOST=github.com
command -v gh >/dev/null || { echo "Install GitHub CLI (gh)." >&2; exit 1; }
if ! gh auth status --hostname github.com >/dev/null 2>&1; then
    gh auth login --hostname github.com --web
fi
list_secrets() {
    gh api --hostname github.com --paginate "repos/$repo/actions/secrets" --jq '.secrets[].name'
}
names=$(list_secrets)
if grep -Fxq "$name" <<< "$names"; then
    echo "Secret already exists. No changes made."
    exit 0
fi
command -v keytool >/dev/null || { echo "Add the JDK bin directory to PATH." >&2; exit 1; }
if [[ ! -e "$key" ]]; then
    mkdir -p "$(dirname "$key")"
    keytool -genkeypair -keystore "$key" -alias androiddebugkey -keyalg RSA -keysize 3072 \
        -storepass android -keypass android -validity 10000 -dname 'CN=CINEBARMIX Test'
fi
keytool -exportcert -keystore "$key" -alias androiddebugkey -storepass android | sha256sum
base64 < "$key" | tr -d '\r\n' | gh secret set "$name" --repo "github.com/$repo"
names=$(list_secrets)
grep -Fxq "$name" <<< "$names"
echo "Secret registered. Keep a private backup of $key"
