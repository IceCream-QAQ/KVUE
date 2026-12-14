#!/usr/bin/env bash
set -euo pipefail

home="${GRADLE_USER_HOME:-$HOME/.gradle}"
for dir in "$home" "$home/kvue-test-kit"; do
  mkdir -p "$dir/init.d"
  cp .github/gradle/central-mirror.init.gradle "$dir/init.d/"
done
