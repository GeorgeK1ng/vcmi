#!/usr/bin/env bash

set -euo pipefail

build_dir="out/build/portmaster-release"
package_dir="out/portmaster"

rm -rf "$build_dir" "$package_dir"

cmake --preset portmaster-release
cmake --build --preset portmaster-release --parallel "$(nproc)"

mkdir -p "$package_dir/bin" "$package_dir/libs/AI"

for executable in vcmibuilder vcmiclient vcmiserver; do
    install -m 755 "$build_dir/bin/$executable" "$package_dir/bin/$executable"
done

find "$build_dir/bin" -maxdepth 1 -type f -name '*.so*' -exec cp -L '{}' "$package_dir/libs/" \;
if [[ -d "$build_dir/bin/AI" ]]; then
    find "$build_dir/bin/AI" -maxdepth 1 -type f -name '*.so*' -exec cp -L '{}' "$package_dir/libs/AI/" \;
fi

while IFS= read -r dependency; do
    cp -L "$dependency" "$package_dir/libs/$(basename "$dependency")"
done < <(
    find "$package_dir/bin" "$package_dir/libs" -type f -print0 \
        | xargs -0 -r ldd 2>/dev/null \
        | awk '/=> \// { print $3 } /^\// { print $1 }' \
        | grep -E '/(libav|libboost_|libbz2|libgcc_s|libicu|libluajit|liblzma|libminizip|libsquish|libstdc\+\+|libsw|libtbb|libz)[^/]*\.so' \
        | sort -u
)

cp -a Mods config "$package_dir/"
cp license.txt "$package_dir/"

{
    printf 'commit=%s\n' "$(git rev-parse HEAD)"
    printf 'built=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
} > "$package_dir/build-info.txt"

find "$package_dir/bin" "$package_dir/libs" -type f -exec file '{}' \;
if find "$package_dir/bin" "$package_dir/libs" -type f -exec ldd '{}' \; 2>&1 | grep -F 'not found'; then
    echo 'One or more runtime libraries are missing from the build environment.' >&2
    exit 1
fi
