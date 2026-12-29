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
