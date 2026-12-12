#!/usr/bin/env bash
# Local end-to-end release checks. Use an isolated directory for all test state.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
scratch=$(mktemp -d "${TMPDIR:-/tmp}/backstage-launch.XXXXXXXX")
trap 'rm -rf -- "$scratch"' EXIT
export TMPDIR="$scratch"
run_launch_checks() {
  node --test --test-concurrency=3 --test-timeout=110000 --test-reporter=tap "$@" 2>&1 |
    awk '/^(not ok|# (fail |pass |skipped |duration_ms|cancelled |tests )|  location:)/ {print; fflush()}'
}
run_launch_checks gateway/test/{devices,authorization,work,durable,plans,mfa-trial-billing,front-restart}.test.mjs \
  cli/test/{cli,direct-route}.test.mjs relay/test/{connections,java-connection,relay,reliability}.test.mjs
run_launch_checks --test-name-pattern='^(allowPublicPair=false|setup script downloads|phone update manifest|zeroRetention artifacts|artifacts with R2|phone-approved OAuth|native HTTP enrollment|cloud invitation completes|web and native HTTP|POST /work/account/delete|paused assistants|account page renders|dashboard static|dashboard isolates|over HTTP:|admin secret is discarded|operator can rotate|completed uploads do not|relay rejects private-DNS|relay zeroRetention|device routing rejects)' gateway/test/{installer,connections,onboarding,password-auth,security-privacy,zero-retention-vault}.test.mjs relay/test/{dashboard,receipt,hardening,security-hardening,device-selection}.test.mjs
