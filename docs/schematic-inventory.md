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
   A new world gets a small temporary platform; its arrival is saved only if no
   arrival value or manual setting exists and the configured world matches (or
   is unset). An existing world is not modified.
   `/awakening status` shows the configured world and saved arrival's world.
2. Put `awakening.schem` in `plugins/FastAsyncWorldEdit/schematics/` (or
   `plugins/WorldEdit/schematics/`) and run `/awakening build awakening.schem`.
   This is a BlissMP command, not `//schem load`; the file is not bundled here.
3. Run `/awakening tp`. If an existing world has no usable saved arrival, try
   `/awakening tp spawn`, then stand in a safe place and run `/awakening set`.
   If spawn is also unsafe, use your world manager to reach a safe place first.
   A previous/failed paste requires `confirm` after the filename; inspect first.

`/awakening shrines world` selects the world used by **shrines, `/awakening tp`,
and the Awakening ritual**; it does not change an existing arrival. Creating or
building the canonical world retains a different configured world and existing
arrival settings. Builds always paste into `bliss_awakening`; if a different
world is configured, managed shrine placement is skipped and an operator warning
is shown. Select a different world only deliberately, and use `/awakening set`
at a safe landing in it. A saved arrival in another or unloaded world is kept,
not automatically migrated. A same-world automatic arrival may be updated by a
build; a manually set arrival is retained.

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

Operators can use `/controlroom tp` to reach the fixed native Control Room
center at `(0.5, 73, 0.5)` in `bliss_controlroom`, independent of `/crspawn`.
The shortcut does not create a world or build or modify a room. It checks the
loaded world, generated chunk, border, height, clear feet/head blocks and solid
footing, but not every hazard. A differently positioned schematic might not have
a safe floor there. Cancelled or redirected teleports are reported. During
location repair, a saved location naming an unloaded world is not rebound to the
legacy world. Live testing is needed.

## Worlds referenced by updated scripts

| World | Updated source | Java port |
|---|---|---|
| `bliss_controlvoid` / `bliss:controlvoid` | Void Control Room world; loaded at Skript startup. Uses either an NBT structure or the optional Control Room schematic. | Legacy Java world is **`bliss_controlroom`**, automatically loaded/created on feature startup; it is not automatically migrated to or from the source world. Build is explicit; see above. |
| `bliss_awakening` / `bliss:awakening` | Void Awakening world; loaded at Skript startup. Uses `awakening.schem`. | `/awakening create` and `/awakening build awakening.schem` as described above. |
| `bliss_goldendream` / `bliss:goldendream` | Normal Golden Dream world; loaded at Skript startup. No schematic for it was found. | `/blissdev goldendream world create`, then `tp [player]`, `leave [player]`, or `status`. Explicit loading differs from the source. Bot commands are not ported. |
| `world` | Main world used for join coordinates and return fallbacks. | Existing server world; optional join teleport remains disabled by default. |

Golden Dream spawn/return checks cover world border, height, passable blocks and
solid footing, not every hazard. Creating a new normal world generates terrain;
it can consume disk space and take time. Existing blocks are not intentionally
modified by the command. If a source namespaced world is not loaded and uses a
different folder name, load it with your world manager first to avoid creating a
separate `bliss_goldendream` world; there is no automatic migration. Unlike the source, an unset return does not fall back to
the main world. Awakening and Golden Dream are not automatically created on
startup by default; the existing Java Control Room world is. To opt in to
loading existing canonical folders on startup, set `world-loading.awakening`
and/or `world-loading.golden-dream` to `true` in `config.yml` and restart. The
loader requires an existing `level.dat`, does not create a missing world, does not
apply gamerules, and does not discover different namespaced world folders. For
Awakening it supplies the plugin's void generator settings when loading, which
may affect generation of previously unexplored chunks. Back up and verify your
world configuration before opting in. These paths and
all schematic integrations need live Paper/FAWE/WorldEdit and backup testing.
