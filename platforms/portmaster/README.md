## VCMI - Open Heroes 3

VCMI is an open-source engine for Heroes III, offering new and extended possibilities. To use VCMI, you need to own the original data files.

Thanks to kloptops for the original PortMaster packaging.

## Installing the port

Extract `vcmi.zip` into the ports directory used by your firmware. The resulting layout must contain:

```text
ports/
├── VCMI.sh
└── vcmi/
    ├── bin/
    ├── config/
    ├── libs/
    ├── Mods/
    └── vcmi.md
```

VCMI cannot start without the original Heroes of Might and Magic III data. Before the first launch, use one of the following installation methods.

### GOG offline installer

Download the complete offline installer from your GOG library. Copy its `.exe` file and every accompanying `.bin` file directly into `ports/vcmi`:

```text
ports/vcmi/
├── setup_heroes_of_might_and_magic_3_*.exe
└── setup_heroes_of_might_and_magic_3_*.bin
```

Do not rename the files. All parts belonging to the installer must be present.

### Original CDs or disc images

Copy the complete contents of the first and second CDs into separate directories:

```text
ports/vcmi/
├── cd1/
│   └── ... complete contents of CD 1 ...
└── cd2/
    └── ... complete contents of CD 2 ...
```

If you have disc images, mount or extract them first. Copy their contents, not the image files themselves.

### Existing Heroes III installation

Copy the complete installed game directory into `ports/vcmi/install`:

```text
ports/vcmi/
└── install/
    ├── Data/
    ├── Maps/
    ├── Mp3/
    └── ... other original game files ...
```

The directory names may differ in letter case depending on the source system. Keep the original structure intact.

## First launch

Start `VCMI - Open Heroes 3` from the Ports menu. The first launch imports the supplied files into `ports/vcmi/data`. Importing can take several minutes.

After a successful import, the temporary installer files, `cd1` and `cd2`, or the `install` directory are removed. The imported game data remains in `ports/vcmi/data` and is used by subsequent launches.

If no supported source files are found, the port returns to the system menu. Check the directory names and file placement described above.

## Updating a test build

Install the newer `vcmi.zip` over the existing port. Keep these user directories:

- `ports/vcmi/data` contains imported original game data and user game data such as saves.
- `ports/vcmi/save` contains the VCMI configuration.
- `ports/vcmi/Mods` may contain additional installed mods.

Do not delete the entire `ports/vcmi` directory when updating unless you have backed up these files.

## Controls and settings

VCMI supports gamepad controls. The default mapping is stored in `ports/vcmi/config/shortcutsConfig.json`. Controller and video settings are stored in `ports/vcmi/save/settings.json`.

## Troubleshooting

Runtime output is written to `ports/vcmi/log.txt`. Include this file when reporting a startup or import problem.
