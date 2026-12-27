#!/bin/bash
set -euo pipefail

version_file="build.gradle"

run_fastlane() {
  local version_code
  version_code=$(grep -o "versionCode: [0-9]*" "$version_file" | grep -o "[0-9]*")
  if [ -z "$version_code" ]; then
    echo "Could not extract versionCode from $version_file"
    exit 1
  fi

  export VERSION_CODE=$version_code
  bundle exec fastlane release
}

run_fastlane
