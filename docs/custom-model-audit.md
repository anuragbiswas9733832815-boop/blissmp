# Custom model data audit

Compared against the `updated` Skripts from `origin/main`; this is an ongoing
source-to-code audit, **not** proof that every resource-pack model is correct.
The actual server resource pack and live Paper rendering were not available.
Numeric custom model data, its base material, string components and item-model
keys are distinct; identical numbers on different materials do not imply the
same appearance.

## Template comparison

`python3 tools/audit_item_models.py /path/to/updated` compares literal named
numeric templates in `System/items.sk` against direct `ItemsFeature` builders.
At this revision it finds 195 literal source entries and compares 193 directly:
192 match. The one direct mismatch is intentional because the updated scripts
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
  **300**, matching the source loop; the comparison reports them as dynamic.

The dormant template uses prismarine crystals **10**, and the full template
uses **11**, matching `System/items.sk`. The new dormant template no longer
contains `(Awakened)` as well as `(Dormant)`. Existing contradictory-lore
items are not automatically reclassified or modified.

## Other checked source families

* Ordinary Gold generated stages use prismarine crystals **4000 + bitmask**;
  the awakened builder and ritual use **4256**, and the dormant full-harvest
  stage is **4255**. Harvest shards use flint **1–48** in eight groups of six.
* Gold ritual helpers include the source's **700 + stage** and effect model
  data; `/testsky` uses paper **570**. These were checked in the corresponding
  Java helpers, not exhaustively runtime-tested.
* Control Room preview displays use paper **730/731**; the Bliss orb uses paper
  **571**; menu gem fragment and energy icons use nautilus shell **240/300**.

This audit does **not** yet cover every dynamic formula, command, configured
model, display item, material, custom item-model key, color/string component,
or unported feature across all scripts. The helper only finds direct numeric
literals in one source file and can miss conditional or programmatic builders.
Do not infer that a model is present in the resource pack merely because its
number matches. Continue the audit and test new and existing items, trade
matching and client rendering on the target server before declaring full parity.
