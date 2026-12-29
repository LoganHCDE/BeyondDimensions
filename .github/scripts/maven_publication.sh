#!/usr/bin/env bash
# Check whether the current gradle.properties version is fully published to wintercogs Maven for the maven-publish workflow.
# A release includes the mod jar, sources jar, POM and Gradle module metadata, each with a SHA-256 checksum file.
#   plan      Output publish=true if none exist, publish=false if all exist, and fail if only some exist
#   complete  Fail if any file is missing
set -euo pipefail

mode="${1:?usage: maven_publication.sh plan|complete}"
repository="${MAVEN_RELEASES:-https://maven.wintercogs.com/releases}"

property() {
    sed -n "s/^[[:space:]]*$1[[:space:]]*=[[:space:]]*//p" gradle.properties | head -n 1 | tr -d '\r'
}

group="$(property mod_group_id)"
mod_id="$(property mod_id)"
minecraft_version="$(property minecraft_version)"
version="$(property mod_version)"
if [[ -z "$group" || -z "$mod_id" || -z "$minecraft_version" || -z "$version" ]]; then
    echo "::error::mod_group_id, mod_id, minecraft_version or mod_version is missing from gradle.properties"
    exit 1
fi
# Same as base.archivesName in build.gradle, used as the artifactId for publishing
artifact="$mod_id-$minecraft_version-neoforge"
base="$repository/${group//.//}/$artifact/$version"

present=()
missing=()
body="$(mktemp)"
trap 'rm -f "$body"' EXIT
for name in "$artifact-$version.jar" "$artifact-$version-sources.jar" "$artifact-$version.pom" "$artifact-$version.module"; do
    for file in "$name" "$name.sha256"; do
        # Fail on network errors rather than treating the file as missing; retrieve checksum files to validate their format
        if [[ "$file" == *.sha256 ]]; then
            status="$(curl --silent --show-error --retry 2 --output "$body" --write-out '%{http_code}' "$base/$file")"
        else
            status="$(curl --silent --show-error --retry 2 --head --output /dev/null --write-out '%{http_code}' "$base/$file")"
        fi
        case "$status" in
            200)
                if [[ "$file" == *.sha256 ]] && ! grep -qiE '^[0-9a-f]{64}[[:space:]]*$' "$body"; then
                    echo "::error::Invalid SHA-256 file $base/$file. Inspect this version in Reposilite before retrying."
                    exit 1
                fi
                present+=("$file")
                ;;
            404) missing+=("$file") ;;
            *)
                echo "::error::Cannot check $base/$file: HTTP $status"
                exit 1
                ;;
        esac
    done
done

case "$mode" in
    plan)
        if [[ ${#present[@]} -eq 0 ]]; then
            echo "The repository does not have $artifact $version yet; it will be published."
            echo "publish=true" >> "$GITHUB_OUTPUT"
        elif [[ ${#missing[@]} -eq 0 ]]; then
            echo "::notice title=Already published::$artifact $version is already in the repository; nothing to publish."
            echo "publish=false" >> "$GITHUB_OUTPUT"
        else
            echo "::error::$artifact $version is only partly in the repository (missing: ${missing[*]}). Remove this version in Reposilite before retrying."
            exit 1
        fi
        ;;
    complete)
        if [[ ${#missing[@]} -ne 0 ]]; then
            echo "::error::$artifact $version is incomplete in the repository (missing: ${missing[*]})."
            exit 1
        fi
        echo "$artifact $version is complete in the repository."
        ;;
    *)
        echo "::error::Unknown mode: $mode"
        exit 1
        ;;
esac
