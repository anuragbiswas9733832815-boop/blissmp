# Server schematic inventory

The operator reported these files in their FAWE schematics folder. The files are
not bundled in this repository; names are case-sensitive on many servers.

| Schematic | Evidence in updated Skripts / integration |
|---|---|
| `awakening.schem` | Default Awakening dimension build. `/awakening build awakening.schem` or `/blissdev awakening build awakening.schem`. |
| `control_room_bliss_not_the_best.schem` | Default Control Room build in updated `Dev/blissdev.sk`. `/assessment controlroom build schem` uses this name by default. |
| `control.schem` | Reported server file; no direct filename reference found in `updated/`. Can be explicitly selected for the Control Room, but its contents and intended use have not been verified. |
| `mugArena.schem` | Reported server file; no direct filename reference found in `updated/`; intended placement unknown. |
| `Mugm_WorldEdit.schem` | Reported server file; no direct filename reference found in `updated/`; intended placement unknown. |
| `Mugm_WorldEdit2.schem` | Reported server file; no direct filename reference found in `updated/`; intended placement unknown. |
| `portal.schem` | Reported server file; no direct filename reference found in `updated/`; intended placement unknown. |
| `spawn.schem` | Reported server file; no direct filename reference found in `updated/`; intended placement unknown. |
| `wispspawn.schem` | Reported server file; no direct filename reference found in `updated/`; intended placement unknown. |

## Awakening setup

1. Run `/awakening create` as an operator to load or create `bliss_awakening`.
   A new world gets a small temporary platform and saved arrival; an existing
   world is not modified. `/awakening status` shows the configured world.
2. Put `awakening.schem` in `plugins/FastAsyncWorldEdit/schematics/` (or
   `plugins/WorldEdit/schematics/`) and run `/awakening build awakening.schem`.
   This is a BlissMP command, not `//schem load`; the file is not bundled here.
3. Run `/awakening tp`. If an existing world has no usable saved arrival, try
   `/awakening tp spawn`, then stand in a safe place and run `/awakening set`.
   If spawn is also unsafe, use your world manager to reach a safe place first.
   A previous/failed paste requires `confirm` after the filename; inspect first.

The schematic paste uses FAWE or WorldEdit if installed. It centers the clipboard
bounds horizontally around zero, sets the bottom to Y=40, and ignores air,
matching the Awakening and Control Room Skript functions. It can overwrite
blocks and a failed paste can be partial; back up the target world first.

The existing `/assessment controlroom build` native/NBT builder is unchanged.
For the schematic path use `/assessment controlroom schem <filename>` to choose a
file, then `/assessment controlroom build schem`. A repeated or interrupted
schematic paste requires `confirm` after `schem`. Existing station locations are
preserved; inspect and adjust them after pasting. This bridge and the actual
server files need live Paper/FAWE testing.
