#!/usr/bin/env bash

set -euo pipefail

build_dir="out/build/portmaster-release"
package_root="out/portmaster"
package_dir="$package_root/vcmi"

rm -rf "$build_dir" "$package_root"

cmake --preset portmaster-release
cmake --build --preset portmaster-release --parallel "$(nproc)"

mkdir -p "$package_dir/bin" "$package_dir/libs/AI"

for executable in vcmiclient vcmiserver; do
    install -m 755 "$build_dir/bin/$executable" "$package_dir/bin/$executable"
done

install -m 755 vcmibuilder "$package_dir/bin/vcmibuilder"
for executable in innoextract unshield; do
	install -m 755 "$(command -v "$executable")" "$package_dir/bin/$executable"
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
install -m 755 platforms/portmaster/VCMI.sh "$package_root/VCMI.sh"
install -m 644 platforms/portmaster/port.json platforms/portmaster/gameinfo.xml "$package_dir/"
install -m 644 platforms/portmaster/README.md "$package_dir/vcmi.md"
install -m 644 platforms/portmaster/cover.png platforms/portmaster/screenshot.jpg "$package_dir/"
mkdir -p "$package_dir/save"
install -m 644 platforms/portmaster/settings.json "$package_dir/save/settings.json"

{
    printf 'commit=%s\n' "$(git -c safe.directory=/vcmi rev-parse HEAD)"
    printf 'built=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
} > "$package_dir/build-info.txt"

find "$package_dir/bin" "$package_dir/libs" -type f -exec file '{}' \;
if find "$package_dir/bin" "$package_dir/libs" -type f -exec ldd '{}' \; 2>&1 | grep -F 'not found'; then
    echo 'One or more runtime libraries are missing from the build environment.' >&2
    exit 1
fi
