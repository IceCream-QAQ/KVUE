#!/usr/bin/env bash
set -euo pipefail

# Both test pipelines use one version for Maven, the included Gradle build and IDEA.
version=${ORG_GRADLE_PROJECT_kvueVersion:-$(cat gradle/kvue.version)}
shopt -s nocasematch
while [[ $version == *-SNAPSHOT ]]; do
  version=${version%-*}
done
if [[ ! $version =~ ^[a-z0-9][a-z0-9._+-]*$ ]]; then
  echo 'Invalid KVUE base version' >&2
  exit 1
fi

# CNB exports stdout verbatim to subsequent stages.
printf '%s-SNAPSHOT' "$version"
