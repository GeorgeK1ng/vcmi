#!/bin/bash

XDG_DATA_HOME=${XDG_DATA_HOME:-$HOME/.local/share}

if [ -d "/opt/system/Tools/PortMaster/" ]; then
	controlfolder="/opt/system/Tools/PortMaster"
elif [ -d "/opt/tools/PortMaster/" ]; then
	controlfolder="/opt/tools/PortMaster"
elif [ -d "$XDG_DATA_HOME/PortMaster/" ]; then
	controlfolder="$XDG_DATA_HOME/PortMaster"
else
	controlfolder="/roms/ports/PortMaster"
fi

source "$controlfolder/control.txt"
[ -f "${controlfolder}/mod_${CFW_NAME}.txt" ] && source "${controlfolder}/mod_${CFW_NAME}.txt"
get_controls

GAMEDIR="/$directory/ports/vcmi"
CUR_TTY="${CUR_TTY:-/dev/tty0}"

cd "$GAMEDIR" || exit 1
> "$GAMEDIR/log.txt"
exec > >(tee "$GAMEDIR/log.txt") 2>&1

$ESUDO chmod 666 "$CUR_TTY"
export TERM=linux
export PATH="$GAMEDIR/bin:$PATH"
printf "\033c" > "$CUR_TTY"

if [ ! -d "$GAMEDIR/data" ]; then
	files_to_remove=()
	builder_options=()

	if compgen -G "$GAMEDIR/setup_heroes_of_might_and_magic_3_*.exe" > /dev/null; then
		exe_file=$(compgen -G "$GAMEDIR/setup_heroes_of_might_and_magic_3_*.exe" | head -n 1)
		builder_options=(--gog "$exe_file")
		files_to_remove+=("$exe_file")
		while IFS= read -r bin_file; do
			files_to_remove+=("$bin_file")
		done < <(compgen -G "$GAMEDIR/setup_heroes_of_might_and_magic_3_*.bin" || true)
	elif [ -d "$GAMEDIR/cd1" ] && [ -d "$GAMEDIR/cd2" ]; then
		builder_options=(--cd1 "$GAMEDIR/cd1" --cd2 "$GAMEDIR/cd2")
		files_to_remove+=("$GAMEDIR/cd1" "$GAMEDIR/cd2")
	elif [ -d "$GAMEDIR/install" ]; then
		builder_options=(--data "$GAMEDIR/install")
		files_to_remove+=("$GAMEDIR/install")
	else
		echo "Missing game files. See vcmi.md for installation instructions." > "$CUR_TTY"
		sleep 5
		printf "\033c" > "$CUR_TTY"
		$ESUDO systemctl restart oga_events &
		exit 1
	fi

	if LD_LIBRARY_PATH="$GAMEDIR/libs${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" \
		"$GAMEDIR/bin/vcmibuilder" --dest "$GAMEDIR/data" "${builder_options[@]}"; then
		$ESUDO rm -rf -- "${files_to_remove[@]}"
	else
		echo "Game data import failed. See log.txt for details." > "$CUR_TTY"
		sleep 5
		$ESUDO systemctl restart oga_events &
		exit 1
	fi
fi

echo "Starting game." > "$CUR_TTY"

export PORTMASTER_HOME="$GAMEDIR"
export LD_LIBRARY_PATH="$GAMEDIR/libs${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
export SDL_GAMECONTROLLERCONFIG="$sdl_controllerconfig"
$ESUDO chmod 666 /dev/uinput

$GPTOKEYB "vcmiclient" &
"$GAMEDIR/bin/vcmiclient" 2>&1 | $ESUDO tee -a "$GAMEDIR/log.txt"

$ESUDO kill -9 "$(pidof gptokeyb)"
$ESUDO killall -9 tee
$ESUDO systemctl restart oga_events &
printf "\033c" > "$CUR_TTY"
