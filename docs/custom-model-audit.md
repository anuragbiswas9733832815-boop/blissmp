# Custom model data audit

Compared against the `updated` Skripts from `origin/main`; this is an ongoing
source-to-code audit, **not** proof that every resource-pack model is correct.
The actual server resource pack and live Paper rendering were not available.
Numeric custom model data, its base material, string components and item-model
keys are distinct; identical numbers on different materials do not imply the
same appearance.

## Template comparison

`python3 tools/audit_item_models.py /path/to/updated` compares base material and
numeric model for literal named templates in `System/items.sk` against direct
`ItemsFeature` builders. It also recognizes the specific Energy Bottle loop
syntax and compares its range, material and model; unrecognized loop syntax is
reported as unverified. Run the parser tests with
`python3 -m unittest discover -s tools -p 'test_audit_item_models.py'`.
The build workflow runs those tests; the audit itself is report-only and does
not fail on mismatches. This is a syntax-based audit, not execution or proof of
runtime behavior. At this revision it finds 195 literal source entries
and compares 193 directly: all 193 materials and 192 numeric values match.
The one direct mismatch is intentional because the updated scripts
conflict:

* `System/items.sk` gives the Energy Token model **302**, but
  `Events & lore/prog.sk`'s `getEnergyToken()` uses **301**, as do progression
  and Energy Games trades. Java retains **301** to avoid breaking item/trade
  matching and existing tokens. This conflict needs a server/resource-pack
  decision before changing the identity of issued items.
* Heretic's script template has numeric **20** and string `hereticGem`. Its
  Java model is configured dynamically, so the literal comparison reports it
  for manual review. New/default configuration now uses `updated` (20 plus the
  string); `legacy` preserves the string-only template. Explicit existing
  settings remain effective. Neither setting rewrites previously issued items.
* The generated `energyitem::none::<minutes>` templates use nautilus shell
  **300** for minute indices **0–60**. The recognized source and Java loops
  match on range, material and numeric model. Their lore and rendering are not
  verified by this loop check.

The dormant template uses prismarine crystals **10**, and the full template
uses **11**, matching `System/items.sk`. The new dormant template no longer
contains `(Awakened)` as well as `(Dormant)`. Existing contradictory-lore
items are not automatically reclassified or modified.

## Other checked source families

* Ordinary Gold generated stages use prismarine crystals **4000 + bitmask**;
  the awakened builder and ritual use **4256**, and the dormant full-harvest
  stage is **4255**. Harvest shards use flint **1–48** in eight groups of six.
* Gold ritual frame displays use prismarine shard **700–707**; Wire Fragments
  use amethyst shard **708–714**; the receptacle uses prismarine crystals **10**.
  Fragment Core items and wheel ghost use prismarine shard **720** and **721**,
  respectively. The crown, falling sparks and shared wheel-preview display
  helper use the source's `NamedTextColor.GOLD` (`#FFAA00`) as a glow override,
  rather than the source scoreboard team; viewer/scoreboard behavior can differ.
  The wheel core and fragment display bounds are 0.7 and 0.45 blocks.
  The crown's falling-spark displays use paper **1–8**, in four-tick age
  stages matching the source; these are bounded and sampled every two ticks.
  Pure tests cover these generated ranges and reject invalid stages/IDs. Model-
  only legacy fragment/core recognition now requires an exact finite integer
  float rather than rounding a fractional value to a ritual model. Explicit PDC
  or compatible name-based recognition remains unchanged. Existing items are
  not modified; fractional-model-only items no longer qualify. The
  resource-pack dome uses item-model key `astral:fx/dome_gold`; `/testsky` uses
  paper **570**. The source's frame and fragment materials differ even where
  numeric ranges are adjacent. These were not runtime-tested.
* Control Room preview displays use paper **730/731**; the Bliss orb uses paper
  **571**; menu gem fragment and energy icons use nautilus shell **240/300**.
* The gem tutorial and admin Gems menu use the source's prismarine-shard
  models for their eight gem icons; the tutorial uses the same slot mapping.
  Page-internal decorative shards have no numeric model in the source. This
  verifies code mappings only, not the installed resource pack.
* Revival's eight temporary displays use prismarine shards with models
  **2, 4, 6, 8, 10, 12, 14, 16**, at the source offsets. Pure tests verify the
  mapping; one failed display is cleaned up when possible and does not prevent
  other displays or the ritual timeline. Points in unloaded chunks are skipped,
  displays are nonpersistent, and glow color matching requires exact integer
  model data. Live restoration and client rendering still require testing.
* Astra and NemAstra dagger displays/projectiles use nautilus shell **230**;
  Auratus command-block effect models map legacy IDs to **2–6**, while Heretic's
  Blood Saw uses command block **12347** and its particle item **22**.
* Prismatic Edge is a netherite sword with numeric **13**, item-model key
  `prismatic:weapons/prismatic_edge`, and tooltip key `prismatic:prismatic`;
  it remains separate from the legacy diamond Prismatic Blade. Black Flash and
  Prophet's Ladder use the source item-model keys `astral:fx/vfx_flash` and
  `awkfx:prophet_column`. Their rendering and color components need live tests.

This audit does **not** yet cover every dynamic formula, command, configured
model, display item, material, custom item-model key, color/string component,
or unported feature across all scripts. The helper only finds direct materials and numeric
literals in one source file and can miss conditional or programmatic builders.
Do not infer that a model is present in the resource pack merely because its
number matches. Continue the audit and test new and existing items, trade
matching and client rendering on the target server before declaring full parity.
