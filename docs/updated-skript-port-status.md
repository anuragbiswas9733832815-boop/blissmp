# Updated Skript port status

Reference: `updated/` at main commit `d737e07` (see git history for full SHA).
This is a work in progress, not a complete or tested port. The older Java
features remain active unless explicitly changed below.

## Ported in this stage

- `Gems/life.sk`: dragon egg increases Life's normal base to 20 hearts. Heart
  Lock's first-two-second line now requests forced dust and smoke visibility as
  in the source, skips unloaded sample chunks, and limits each viewer to 512
  points; lines longer than about 51 blocks are truncated. Non-finite distances
  are skipped. A failed viewer no longer blocks other viewers, and a line setup
  failure no longer interrupts updates for other locked players; warnings are
  rate-limited. Heart Precinct's visual now has twelve expanding frames followed
  by three final rings on separate ticks at a captured target location, rather
  than all three rings at once. Expansion and final dust request forced visibility
  and skip unloaded sampled chunks; viewer failures are isolated. These cosmetic
  casts cap at 32 and stop on caster/target logout, death or world change, plugin
  disable or unexpected task failure. The first frame starts one tick after the
  ability rather than immediately, and visual-cap/scheduling failures do not undo
  the health effect. Life Circle now follows the source's twelve 50-tick cycles:
  two rings at each cycle's start and nine subsequent rings five ticks apart,
  with one armor repair per cycle. Its first cycle still starts a tick later
  than the source. Its happy-villager particle requests forced visibility, and
  a particle failure no longer stops its timer. Circle timers are tracked per
  owner and attempt cleanup on expiry, death, logout, feature disable, scheduling
  failure or an observed timer/armor failure. Cleanup isolates affected players;
  it is best-effort and failed health restoration still requires inspection.
  Interrupted casts keep their cooldown. Shared Life Circle/Heart
  Drainer ring rendering rejects invalid or greater-than-16-block radii, skips
  unloaded sample chunks and isolates viewer errors. Other Heart Lock and
  health-recalculation failures are not isolated by this change. Live particle,
  combat and health-plugin testing is still required. The ordinary Life gem's
  undead-hit bonus now uses the source's tier multipliers independently of its
  visual, with invalid or overflowing damage skipped. Its dust is deferred one
  tick, requests forced visibility, and requires an uncancelled hit, active
  listener, live victim in the original world and loaded hit chunk. Lethal,
  cancelled or world-changing hits may therefore show no dust. Other Life/Gold
  fragment handlers can still overlap; combat and protection-plugin behavior
  need live testing. Life's food saturation and golden-apple absorption now
  settle one tick after consumption, only for an uncancelled event, the same
  live session/world, an unchanged eligible offhand gem and unchanged event
  item. At most 512 owners and one pending consume per owner are tracked; a
  second same-tick consume, changed item, cancellation or scheduling failure
  can skip the passive. The event check cannot prove the food was actually
  consumed or detect changes subsequently reverted. Apple absorption replaces
  the current absorption effect as in the source, even if another plugin applied
  it in the meantime; potion, food and plugin interactions need live testing.
  Life's offhand bonemeal now waits one tick for interaction decisions and
  requires the same live player session, world, selected slot, main-hand item,
  eligible offhand gem and exact block data in a loaded chunk. Requests are
  bounded to 512 players and one per player; duplicate or cancelled requests can
  be skipped. Identical replacement block data is indistinguishable, and the
  Bukkit bonemeal API and overlapping Life vow listener still require live
  protection-plugin testing. Vitality Vortex's double-click window now matches
  the source's strictly under 200 ms instead of 500 ms. Both clicks are checked
  again one tick after the second click, together with the same live session,
  world, held slot, exact main-hand item and offhand gem. Click/pending state is
  capped at 512 players and clears on death, logout, world change and feature
  disable. Expired first clicks are pruned on subsequent input; pending pairs
  retain their slots until their deferred tasks finish. The cap or scheduling
  failures can skip a cast. For right-click air,
  an item denial already present at the original event may be vanilla's default,
  so later cancellation cannot always be distinguished. Vortex now skips unloaded chunks and
  checks original block data before conversion, records attempted writes, and
  restores only loaded blocks still matching its recorded output. It uses
  physics-suppressed writes, skips tile-state blocks and no longer performs its
  late extra water removal. It skips blocks with existing active shared flags,
  avoids overwriting existing output flags, and records the exact flag key it
  creates so cleanup can remove it even if the block changes or its chunk
  unloads. Casting also refuses pre-existing owner or global Vortex flags; cleanup
  only clears flags this cast attempted to set and that are still true. A global
  flag claimed by another system during setup stops the cast, possibly after its
  cooldown has been applied. Another system setting the same flag to true is
  indistinguishable. Failed or skipped restorations are logged and reported to the caster. Cosmetic
  rendering failures no longer stop the normal restoration timer. One Vortex may
  run at a time because its flags are global. Tracked timers attempt guarded
  cleanup on owner logout, death, world change, feature disable, setup failure,
  scheduling failure or an observed task failure. Interrupted casts retain any
  already-applied cooldown rather than receiving the source's natural-expiry
  cooldown. Cleanup is best-effort and does not load missing chunks. **Vortex is
  still not protection-aware or crash-safe:** identical replacements cannot be
  distinguished, other systems can conflict with its shared flags, and crashes,
  unloaded chunks, unobserved errors or failed cleanup may leave blocks or flags
  changed. Its snapshots do not preserve arbitrary block-entity data. Avoid using
  it in valuable worlds until backed up and its lifecycle is reviewed and tested.
- `Gems/strength.sk`: Nullify's default-density ring now requests forced smoke,
  and the Chad group ring requests forced happy-villager particles as in the
  source. Their source spacing and seven-ring timing remain unchanged. Ring
  rendering rejects invalid or greater-than-16-block radii, skips unloaded sample
  chunks and isolates viewer/particle failures with rate-limited warnings. Only
  viewers in the ring's world are rendered. A failing viewer can miss the rest
  of that ring; scheduling and gameplay effects are not made protection-aware.
  Solo Chad's activation dust and happy particles now request forced visibility,
  and its recurring side particles use the source's 0.5-block lateral offset and
  left/right orientation.
  Chad visuals skip unloaded samples and isolate individual particle/player
  failures; visual failure no longer prevents solo activation. Timer setup and
  gameplay state remain separate failure risks. Bounty's trail now uses the
  source's 0.4-block direction step, eye-minus-0.7 start, 16 samples, size-one
  dust and forced visibility (three particles for trusted viewers, two for the
  hunter). It retains the two-tick throttle, skips unloaded chunks and invalid
  geometry, and isolates viewer failures. At most the first 128 trusted-list
  entries receive the trail. Reaching a same-world target within 16 blocks now
  reapplies the source's 6m30s Bounty cooldown, with the normal configured and
  Dragon Egg scaling; expiry or target logout does not reapply it. As in the
  source, this can replace an existing Bounty cooldown. Completion message,
  cleanup and cooldown updates are isolated but remain best-effort. Bounty picker
  and deposit handlers now require the owner's tracked inventory rather than a
  matching title, and the delayed picker-to-hopper handoff checks the same live
  player, open picker, target and pending inventory. Repeated picker clicks are
  coalesced. Deposit clicks no longer manually split or move head stacks: shift
  clicking heads is blocked, and players must use the cursor to put one matching
  head in an empty slot (right-click to place one from a stack). Already-cancelled
  clicks are ignored. Later plugins can still change interaction decisions.
  Head deposits now require a matching resolved skull-owner UUID; item display
  names no longer prove ownership. Other items require this Java port's owner
  UUID or exact owner-name tag, with UUID taking precedence. Existing owner keys
  (including malformed or name-only values) are not overwritten by tagging.
  Display-name-only items and unresolved/legacy heads may no longer qualify;
  compatibility with external ItemTag metadata is not established. Dropped-item
  owner tagging now waits one tick and requires an uncancelled event, unchanged
  valid drop and the same live player session/world (up to 512 pending drops).
  Fast pickups, merges, cancellation or other changes can skip the tag; a failed
  write is not retried. Speculative craft-result and container cursor/slot
  tagging is disabled rather than modifying items before their transfer is
  confirmed; player-death drop tagging remains. Existing items are not migrated.
  An open deposit remains tracked through quit until its close event; if no close
  arrives it can remain stuck in memory. If the target is offline or too close,
  or any deposited item fails preflight, the whole hopper is retained unchanged
  for withdrawal via `/bountyrecover` rather than automatically transferring
  items. Recovery is withdrawal-only and blocks another Bounty deposit until
  emptied; at most 512 open/pending or retained deposit inventories are admitted.
  Retained inventories are memory-only while running; withdraw them before
  restarting. On orderly feature disable, tracked hopper views are closed without
  settlement, then a bounded binary snapshot of each nonempty open or retained
  hopper is queued for persistence, unless an archive or claim already exists.
  Inventories still viewed after the close attempt, or with conflicting tracked
  hoppers, are not archived. This is best-effort: close events, other plugins,
  writes, serialization, crashes, open cursors and conflicting inventories can
  leave missing or duplicate items.
  Nothing is restored automatically. Operators can use `/bountyrecover archive`,
  `archive review <uuid>`, `archive restore <uuid> confirm`, and `archive clear
  <uuid> confirm` after inspecting the player's items, cursor and old hopper.
  Restore creates a withdrawal inventory and a persistent claim; clear grants
  nothing. Existing archives/claims block new Bounty deposits. If a restored
  recovery is still nonempty on a later disable, its existing archive is not
  overwritten; previously withdrawn items may still appear in that old snapshot.
  Claims and archives use write-behind persistence and are not crash-atomic.
  Valid deposits are snapshotted and checked as a whole before consumption;
  stacked heads are rejected, and no automatic return is attempted during
  settlement. If slot clearing throws, remaining slots are retained and the
  operator must review the partial settlement. Snapshot equality cannot detect
  changed-then-restored items. Slot clearing, activation and persistence remain
  non-atomic and exceptional paths can still lose or duplicate items. Avoid
  valuable deposits until backed up and live-tested.
  Live particle, inventory, combat and protection-plugin testing is still required.
- `Gems/astra.sk`: dagger throw sound pitch is 2. Shared Astra/Nem dagger
  projectile hits revalidate the projectile tag and validity, the shooter's
  online/alive state, the target's validity/alive state and the collision world
  after their one-tick delay; stale hits are discarded. Dagger hits retain a
  longer or ambiguous existing shared disable value instead of replacing it
  with ten seconds. Temporary variable names are case-insensitive, so the
  source's lowercase disable key addresses the same shared timer in Java.
  The direct disable still has no per-effect ownership, and the periodic
  countdown only scans online players. Shared dagger launches reject new shots
  when 128 projectiles are tracked, check tag and teleport setup, and attempt
  cleanup after a setup failure. The shot has already been spent in both cases;
  cleanup is best-effort and a launch exception may leave an unknown entity.
  The cap is a main-thread admission check, not a reservation against reentrant
  plugin events. Sweep and disable cleanup isolate per-projectile failures so
  later projectiles are still attempted; the sweep logs only its first such
  failure per enable. A failed cleanup remains best-effort and may leave a
  tracked or physical entity. Failure while obtaining the batch itself is not
  isolated. This does not make the existing collision and damage path
  protection-aware: the handler cancels its
  own projectile hit event and the damage helper has a fallback damage call.
  Live Paper and protection-plugin testing remain necessary.
- `Gems/NemAstra.sk`: the command-based Phantom Daggers path now blocks
  spectators, uses the updated shot order, ten-tick shot interval and sound pitch,
  tags glinting nonpersistent displays, and registers with the shared Astra orbit
  and boss-bar lifecycle. Global `-Daggering` is not set for this path to avoid
  one player overwriting another's state. The shared Astra timer applies the
  source's 4m35s timeout cooldown; the Nem fifth-shot cooldown is 1m30s.
  Nem Astral Void previously disabled every untrusted player on the server;
  it now checks the original target center's same-world spherical eight-block
  radius, as in the source, and does not shorten a longer existing disable state.
  Void sessions are capped at 64, start only in loaded chunks and stop on caster
  logout, death, world change, center-chunk unload or disable. They pulse up to
  60 times at one-second intervals; visual and per-target failures are isolated.
  This is still a direct disable flag, not a protection-aware event, and the
  shared disable state has no per-cast ownership. Live Paper and plugin testing
  is necessary. Shared Astra/Nem dagger sessions now remove their displays and boss bar on
  logout or feature disable and apply the 4m35s timeout cooldown when interrupted;
  this interruption policy is stricter than the source. Pending Nem shot resets
  are session-scoped. NemAstra bindings remain unfinished; shared interactions,
  interruption and visual behavior need live testing.
- `Gems/fire.sk`: updated Crisp expansion pulse and rotating ring visuals/timing.
  Crisp activation uses the source's under-200ms double-click window; tall grass
  uses its vine conversion category rather than the small-plant category. These
  particles request forced visibility and skip unloaded sample chunks. A
  rendering failure disables that cast's later visuals rather than interrupting
  the existing conversion/restoration timer. Crisp rejects overlapping casts,
  skips unloaded chunks, checks each block against its original snapshot before
  conversion and restores only blocks still matching its recorded output. It
  logs and warns the caster about unconfirmed restoration. Matching block data
  cannot distinguish an identical replacement by another actor, and physics can
  affect neighboring blocks. On orderly feature disable or an observed setup,
  scheduling or task failure, tracked timers are cancelled and the same guarded
  restoration is attempted once. This is not crash-safe or protection-aware:
  unloaded or changed blocks, unobserved failures and failed cleanup can still
  leave changes behind. Backups and live Paper/plugin testing remain necessary
  before using Crisp. Cozy Campfire orbit, expansion and healing particles now
  request forced visibility as in the updated source. A particle error disables
  that campfire's subsequent visuals without stopping its buff timer. Campfire
  timers now belong to their exact stand and location session; replacing a camp
  cancels the old timer so it cannot tear down the new camp. Break, explosion and
  physics cleanup observes the actual block on a later timer tick rather than
  tearing down a camp before an event can be cancelled. Unloading its chunk stops
  that camp's timer and can leave its physical block behind; a later cast does
  not load the old chunk to remove it. An identical replacement soul campfire
  remains indistinguishable from the original. Placement still writes blocks
  directly and is not protection-aware; block and scheduling failures remain
  separate risks. Campfire label, target validation, regeneration and saturation
  failures are isolated per pulse, with repeated failures logged once per stage
  per camp; eligible living targets are checked within the four-block radius.
  Effects may still be rejected by other plugins, and live multiplayer testing
  is required. Fire-gem pickup smelting now
  waits until the pickup event settles, ignores customized inputs, and converts
  only complete plain stacks found in storage slots that were empty before the
  first same-material pickup. The total is capped by uncancelled pickup counts;
  merged or moved items may therefore remain raw. Replacement is a single-slot
  write, checked afterwards; uncertain writes warn the player and operator log
  rather than retrying or dropping overflow. Concurrent inventory changes can
  still make pickup attribution ambiguous. Crisp ground smelting now skips
  customized items and outputs that cannot fit in the original item entity,
  checks the source stack and spherical five-block radius, and isolates one item
  or visual failure from other scans. It does not fire a protection event and
  neither conversion is crash-atomic. Recipe caches are rebuilt on feature
  enable but do not track later recipe changes. Crisp burn pulses now use a
  spherical five-block radius, skip invalid/dead entities and unloaded center
  chunks, and isolate target failures. Hunger pulses use the active caster's
  center within four blocks instead of looking up the victim's UUID as a zone
  owner (which normally prevented the source/previous port from finding it),
  and drain one food level every three seconds for marked players still nearby.
  Marks persist until zone cleanup, including if trust changes. These burn and
  hunger effects do not consult protection plugins and require live gameplay
  review; they can affect players. The Fire gem's independent 15%
  offhand melee and arrow ignition rolls now wait one tick for event cancellation
  and require a valid, living entity in its original world and an enabled feature.
  An arrow removed or hitting before that tick may not ignite; Fire vow and Gold
  procs remain independent. Backups, live inventory, projectile timing, item
  entity and protection-plugin testing remain necessary.
- Ordinary Astra soul orbs now use at most 128 in-memory, owner-scoped sessions,
  each lasting at most 60 half-second pulses and stopping on logout, death,
  world change, center-chunk unload or feature disable. Collection within one
  block claims the orb before rewards and isolates capture, heal, saturation
  and particle failures. Captured mob types are stored directly rather than
  paired by location through the shared Nem lists; old list entries are not
  changed. The source's four-tick energy decrement/restore is deliberately
  omitted: the legacy Java setter rewrites all carried gem templates and could
  destroy metadata or overwrite later energy changes. No items are rewritten by
  the orb. Capture records remain temporary and name-keyed, reward operations
  are not atomic, and overlapping Nem/Astra kill handlers remain separate. Live
  gameplay, overlapping kills and inventory testing are needed. Nem Astra now
  uses the same orb lifecycle with a separate 128-orb cap. Its old capture path
  repeatedly healed without collecting when fewer than two entries were present
  and used a different list key; the new path claims once and writes the
  `-mobkills::<name>::*` list used by capture placement. Existing legacy keys and
  location lists are left untouched rather than guessed or migrated. A player
  eligible for both ordinary and Nem paths can still receive separate orbs.
  Nem `/astra:captureplace` now checks the source's two-block-front location for
  a loaded chunk, world border, floor, passable feet/head and no liquid before
  attempting a spawn. It consumes only the exact selected slot after observing
  a valid matching entity, preserving duplicates and invalid captures. Spawn or
  post-spawn uncertainty locks that player's placement for review; use
  `/astra:captureplace review [player]` and operator-only
  `/astra:captureplace clear [player] confirm` after inspecting both the area
  and capture records. Clearing changes no capture or entity. The review lock is
  in memory and does not survive plugin disable or restart; spawn, marker and
  record writes are not atomic. Space checks do not cover every mob's dimensions
  or hazards, and spawn-event protection compatibility requires live testing.
  Ordinary Astra block-click summoning now defers one tick and checks interaction
  decisions, session/world, selected slot, exact held items, sneaking, clicked
  block data and both capture slots. At most 512 owners may have a pending click;
  death, logout, world change and disable cancel pending work. It keeps invalid
  types, requires a loaded in-border location with solid floor and clear feet and
  head, confirms the spawned entity, and consumes only the selected capture
  index rather than removing an equal entry or clearing the list. Ordinary and
  Nem summoning share one plugin-lifetime in-memory claim and review lock per
  player, capped at 512 owners. Either review command sees the same lock, and
  operators may use `/astracapture review <player>` and `/astracapture clear
  <player> confirm` after inspecting the area and records. `/astracapture` is
  now declared in plugin.yml; the previous build registered it without declaring
  it, so that command was unavailable. Both mob-orb paths wait while a capture
  claim is active; an orb can expire without its capture or heal rewards if the
  lock remains. Review locks do not survive plugin disable or restart. Identical
  replacements cannot be detected; checks do not cover all mob dimensions or
  hazards, and spawn, record and marker updates are not atomic. Spawn-event
  protection behavior and interactions between both paths require live testing.
- Ordinary Astra Void now requires positive gem energy (Gold retains its fixed
  cooldown), preventing a missing-energy cast without a cooldown. Its pulses
  skip invalid targets and preserve longer or ambiguous shared disable values;
  individual target/render failures are isolated. The zone stops when the owner
  leaves, dies or changes world, its center chunk unloads, or the feature is
  disabled. Entity-click Void activation now waits one tick for cancellation,
  coalesces same-target interactions and rejects ambiguous or cancelled clicks;
  it rechecks the player session, world, held slot, exact gem and target. The
  center uses the target's location at the deferred check. The separate spectator
  tag path is unchanged. The eventual pulse still writes a direct disable flag
  rather than firing a protection event, and its timer shares mutable temporary
  state with other systems. Live click, target-motion and protection testing is
  necessary.
- `Gems/speed.sk`: Terminal Velocity target-behind movement, effects, and labels.
  Directional double-tap now uses the updated 33-second cooldown; right-click
  retains its 31-second cooldown. Both use the same cooldown key, so switching
  input does not bypass it. Terminal Velocity now checks loaded chunks, world
  bounds, border, passable feet/head blocks and lava before selecting a destination;
  target-behind mode no longer falls back into an unsafe target location. A
  rejected teleport with no observed movement has no cooldown or follow-up;
  redirected or otherwise uncertain results retain the cooldown but skip velocity
  and effects. Confirmed teleports commit the cooldown before isolated follow-up
  effects, so particle or message failures do not allow free repeat casts. This
  shared engine also affects the existing vow entry point. Normal right-click
  teleport now runs next tick after checking the same player, world, slot and
  item snapshots, and it respects denied block/item interactions or a newly
  denied air item. Duplicate pending clicks are coalesced. Vanilla may already
  deny air-item use before listeners run, so an existing air denial cannot be
  distinguished reliably from another plugin's denial; air clicks are not fully
  protection-aware. Collision and hazard checks are not exhaustive, and
  teleport/protection-plugin testing is needed. Normal Storm and entity-targeted
  Max Storm also defer their input by one tick and check the same player, world,
  slot and held item. Max Storm rejects cancelled or invalid entity interactions;
  a same-tick max intent suppresses the normal cast even if the max event is later
  cancelled. Normal Storm respects denied block/item use and new air-item denial,
  with the same pre-denied-air ambiguity described above. Live interaction and
  protection-plugin testing remains necessary.
  Speed's Dolphin's Grace now requires swimming and
  permits ordinary boots but excludes Depth Strider, matching the updated source;
  it no longer applies while standing on land. Held Speed Gem eligibility is
  reconciled every ten ticks to catch hand changes, inventory edits, reloads and
  option changes, rather than relying solely on pre-change inventory events.
  The source's dust requests forced visibility, skips unloaded chunks, and a
  particle failure does not prevent the buff or another player's pulse. Existing
  effects are refreshed only when absent or near expiry, rather than forcibly
  refreshed every two ticks as in the source. Live swimming, inventory and
  plugin-interaction testing remains outstanding. The existing Terminal arrow
  path no longer cancels the bow event, spawns a replacement arrow or manually
  removes ammunition. When the existing `-Terminal` flag is set, it instead
  accelerates the original arrow to speed 7 on the next tick if the shot was
  allowed and the arrow, shooter and world still qualify. This preserves vanilla
  bow/arrow metadata and consumption, but an arrow that has already landed or
  vanished is skipped and its first tick is not accelerated. Unlike the source,
  direction follows the arrow's current velocity, not a new shot at the player's
  facing. The flag has no activation path in this Java feature; this change does
  not enable it. Cancellation, projectile ordering, inventory consumption and
  bow enchantments require live Paper and protection-plugin testing. Speed
  Storm projectiles now use the updated source's two gray dust-transition
  particles and wax trail per sample, requesting forced visibility. The source
  helper ignores its supplied colors for these forced dust calls, so both use
  its forced-branch palette. Sampling skips unloaded chunks and is capped at 64
  points per tick; a rendering error disables that projectile's later trail
  without stopping its existing lifetime timer. Launch and landing sounds are
  also isolated so an individual sound failure does not prevent the timeline
  or cloud attempt. Projectile flights are capped at 64 and cleaned up on
  logout or feature disable. A cloud is attempted only after an observed hit
  that remains uncancelled, or a valid 200-tick timeout, while the owner and
  sampled chunk remain available. Unobserved removals and canceled impacts
  therefore may produce no cloud, unlike the source. An uncertain spawn/setup
  failure keeps the charge spent rather than risking a duplicate refund; a full
  flight cap rejects the cast before consuming a charge. The normal and existing
  shared vow Storm entry points use this lifecycle. Projectile hit ordering,
  cloud effects, cancellation and live appearance still require Paper and
  protection-plugin testing. Normal and max storm clouds are now capped at 64
  active sessions and stop on owner logout, death, world change, center-chunk
  unload or feature disable. Their own tracked location, timer and ID records
  are cleaned up best-effort on stop or scheduling failure; visual failures
  disable later cloud visuals without stopping effect pulses or their timer.
  At the cap, a new max cast is rejected before consuming charges, but an
  already-launched normal projectile can still spend a charge without producing
  a new cloud. Stacking into an existing normal cloud remains allowed. Already
  scheduled lightning particles can outlast the cloud briefly. Live scheduler,
  cloud stacking and protection-plugin testing is required.
  Storm attack-speed effects now use one six-tick transient modifier per target
  instead of overwriting their base attribute. The latest normal or max storm
  pulse wins; overlapping storms and other modifiers can therefore differ from
  the source, and removal is best-effort on expiry, logout and disable. This
  also changes the shared Storm engine used by the existing vow entry point.
  The previous Java cleanup treated stored boolean values as player IDs, so
  earlier versions may have left modified base attack speeds behind. This update
  does not guess or rewrite those existing values; administrators should inspect
  affected players and restore known baselines manually. Live overlapping-storm,
  attribute-plugin and logout testing remains necessary.
- `Gems/puff.sk`: broken held gems are rejected before Dash tier/cooldown
  checks. Farmland protection handles player physical interactions and checks
  the actual farmland block; each hand's energy must belong to its own Puff gem.
  The source's cross-hand typo is intentionally not reproduced. Puff fall
  protection skips events already cancelled by earlier listeners and awards no
  advancement credit for zero or sub-half-point damage (progress is integer and
  rounded); the protection itself still cancels eligible falls. Later listeners
  can change the event after progress is awarded, so protection-plugin interactions
  still need live testing. Gem double jump
  now uses the updated energy-based and gliding launch vectors. Its airborne
  arming expires after three seconds with a five-second cooldown, disarms on
  landing or loss of eligibility, and does not claim flight that was already
  enabled. The gem jump now starts its five-second cooldown on landing, disconnect,
  death, world change or after 40 trail ticks. A successful Paper jump event now
  schedules a next-tick eligibility recheck, alongside the existing airborne
  polling; it does not take flight from another plugin or arm while grounded.
  The deferred check is cancelled on disconnect, death, world change or disable.
  Existing concurrent cooldowns are not shortened. Other Dash and
  double-jump rewrites remain incomplete. Gem Dash right-click now waits one
  tick and rechecks the player session, world, selected slot and exact held item;
  duplicate pending clicks are coalesced and pending casts are discarded on
  logout, death, world change or disable. Block clicks respect final block/item
  denial and air clicks respect newly denied item use. Vanilla can pre-deny air
  item use, so an existing air denial cannot reliably be attributed to a plugin.
  To observe the final event state, this handler no longer cancels the original
  interaction; a normal block or item interaction can occur as well. Live Paper
  and protection-plugin testing is essential. Gem Dash now requires known,
  positive energy before setting its energy-based 45–65 second cooldown and
  launching; unlike the source's unset-energy condition, missing or negative
  energy cannot launch without a cooldown. Its gameplay timer starts before the
  optional launch sounds and notice, which are individually isolated. A timer
  scheduling failure after movement retains the cooldown and warns the player;
  movement and cooldown are not rolled back. Gem Dash now checks airborne targets
  each tick and impacts on landing or after eight grounded ticks; air and impact
  targeting now filter the nearby-entity box to a 2.5-block spherical radius using
  entity locations. Its updated
  visuals include a capped transient ground-distortion display and particle ring
  using only loaded chunks; the impact now adds the source's dirt burst,
  sampled ground-block dust and twenty directional debris/ten cloud accents.
  Air and impact clouds request forced visibility as in the script. Ground
  sampling skips unloaded chunks, and some source particles remain simplified. Rendering
  failures disable the rest of that dash's visuals without stopping combat.
  Air and impact scans now isolate individual target errors, cap repeated
  error logging per stage, and stop processing if the caster becomes invalid or
  changes worlds. Unexpected timer errors remove the current Dash task; a stale
  timer cannot cancel a newer one. A failed air-target attempt is not retried,
  and target damage and pull are not atomic. Partially created displays are removed best-effort after setup or animation
  errors; removal can itself fail. Damage uses Bukkit's
  cancellable armor-aware pipeline rather than the source's bypass helper. Only
  targets actually damaged by the impact are pulled; the separate vow Dash uses
  its previous engine. Live-server and flight-plugin compatibility testing
  (especially changes to flight while armed) are needed. Gem Breezy Bash now
  requires a direct melee hit, rejects self-hits, supports living non-player
  targets and omits the removed source line effect. It waits one tick to honor
  late combat cancellation, then applies the lift and delayed downward velocity
  only while participants remain valid in the same world. The deferred hit now
  requires the same held-slot and exact gem snapshot. It reserves the downstroke
  task before attempting the lift; if scheduling fails, the lift is skipped and
  the already-committed cooldown remains. A failed lift cancels the downstroke,
  while an uncertain velocity change is not rolled back. Message failures do not
  stop either movement phase. Dash damage cannot trigger gem Bash; velocity,
  scheduler and other damage-listener interactions still need live testing.
  Vow Bash retains its prior path. Gem Group Bash reports its actual radius,
  uses a spherical target boundary, enforces the updated held-item type check,
  and skips missing or zero energy. It cancels its brief animation on caster
  death, logout, world change or feature disable. A rendering failure disables
  the remaining gem-cast rings without aborting its target knockback. Gem target
  scans isolate failures per target, recheck caster and target validity and
  world, and isolate notifications from knockback. A failure between its two
  velocity writes may leave a partial push. An unexpected timer failure stops and
  unregisters the cast; an initial scheduling failure retains the cooldown and
  warns the player. The left-click handler still executes before later listeners
  and is not fully protection-aware. Gem rings
  retain the source density for each particle setting and request forced smoke
  visibility for default viewers; they skip viewers in other worlds and isolate
  a failed viewer for the rest of that cast. The final ring timer is still
  independent of caster validity once started. The vow group path remains
  unchanged. Live combat, particle and interaction testing is still needed.
- `Events & lore/prog.sk`: optional `progression.rules.tab-colors` applies the
  updated Energy Games, phase-one obsidian and phase-two tier-2 gem tab colors
  once per second. It defaults off for compatibility, yields to Dragon Games,
  skips names already decorated by other plugins, and restores only its own last
  value when disabled, no longer applicable, on logout or feature shutdown.
  Leading `<#RRGGBB>` / `<##RRGGBB>`, legacy `&x` / `§x` hex and standard
  legacy color codes in gem names are supported; unrecognized formats use source
  fallback colors. Text formatting is deliberately not copied to player names. This does not port the updated per-viewer glow
  system; legacy glow/team behavior remains. Live tab-plugin compatibility and
  phase transition testing are outstanding. The updated phase-aware server-list
  MOTD is also available behind `progression.motd.enabled` (default false) and
  the existing `BlissMotd` toggle. It uses customizable `motd.progression` text
  in `messages.yml`, chooses the highest active phase, and does not import the
  source's server-specific branding. Existing MOTD behavior is unchanged when
  this option is off; ping/reload and plugin compatibility testing is outstanding.
- `Events & lore/advancements.sk`: the Shattered icon uses the updated broken
  gem model 99, and the copper Zip Away interaction now requires a real Flux
  gem recognized by `getGem` in the offhand, as in the updated source, rather
  than an active Gold fragment. It respects already-denied item/block interactions and only grants progress
  if the teleport succeeds within 0.5 block of the intended destination. This
  protection-aware progress check is stricter than the source. When using the
  optional UltimateAdvancementAPI backend, the join root/tab sync now waits the
  updated two seconds; pending syncs are replaced or cancelled on reconnect,
  logout and feature shutdown. The native Paper backend still syncs immediately,
  and UAA's own player-loading hook may grant or show the tab earlier. Live
  teleport, protection-plugin and advancement-backend testing is outstanding.
- `Particles/domeparticles.sk`: Astra's radius-eight dust sphere retains the
  source's per-viewer `default`/`less`/`none` density and two pole samples.
  Non-finite or greater-than-16-block helper radii are rejected to prevent
  unbounded render loops, and failed viewer renders are isolated with a
  rate-limited warning. Normal Astra activation draws the sphere once rather
  than once for each player already within its radius, avoiding duplicate
  full-viewer particle bursts. The helper still renders many particles per
  viewer, and does not force visibility; live load and visual testing is needed.
- `Particles/line_particles.sk`: shared Puff, Wealth, Life, Flux and Strength
  line visuals request forced dust/smoke visibility, and Puff's reduced particle
  levels use the source's size 1 dust. Visuals are capped at 32 concurrent tasks
  and 500 points per pass, skip unloaded chunks, and end on caster/target death,
  invalidation, world separation or feature shutdown. A failed viewer is skipped;
  other task errors retire that visual, and failed scheduling does not block the
  calling ability. Unlike the source, reduced levels use their actual spacing
  to determine point count instead of extending beyond the target. Viewers are
  still processed sequentially, so large player counts extend visual duration;
  these shared cosmetic changes also affect callers outside ordinary gem paths.
  Live particle and combat testing is needed.
- `Particles/Hourglass.sk`: operator `/hourglasstest [width] [height]`
  previews the horizontal outline, ring, swirl and sparkles for 80 steps every
  two ticks. Sizes are restricted to 0.25–8, one preview per operator and eight
  globally; outline points use one particle instead of the source's 30. It stops
  on logout, chunk unload or plugin disable. Operator `/testendrodcircle [player]`
  previews the separate 300-tick fixed-location end-rod circle, with the same
  shared session limits and cleanup. A rendering exception stops the affected
  preview, logs the failure and releases its session slot rather than leaving a
  stale session. It sends particles to viewers within 120 blocks; unlike the source, previews stop when their operator logs out or the
  center chunk unloads. Live visual and particle-load testing remains outstanding.
- `Gems/geminfo.sk`: the tutorial now uses its own inventory holders, cancels
  clicks and drags without affecting other inventories with the same title, and
  defers navigation until the next tick with a view/session check. The source's
  decorative Back and Close buttons now work; only ordinary left/right clicks
  on the top menu navigate. Live menu and plugin-compatibility testing remains.
- `Events & lore/menu.sk`: the Gems menu still blocks inventory clicks and
  drags, but actions now require an uncancelled ordinary left/right click in
  the top menu. Shift, number-key and other click types no longer trigger grants
  or mutations. Opening the Gold menu and the lore shortcut is deferred one tick
  with player, permission and view checks, rather than opening an inventory inside
  the click handler. A plugin cancelling later in the same event cannot be
  distinguished after this plugin cancels it; live inventory and protection-
  plugin testing remains necessary. Existing grant and item semantics are otherwise
  unchanged.
- `System/actionbar.sk`: unchanged ordinary gem HUD text is resent at least
  on the first refresh after one second while its loop runs; the previous cycle counter never
  advanced, so unchanged messages could expire. Bounty/Awakened Gold overlays
  invalidate the displaced HUD cache. This monotonic-time resend differs from
  the source implementation. Auratus HUD detection also accepts command blocks
  with model 1 and repeating command blocks with model 101, in addition to the
  existing name fallback, and its item signature tracks model eligibility.
  Live HUD/plugin-interaction testing remains outstanding.
- `Events & lore/prog.sk`: the existing global progression glow now tracks
  its obsidian and tier-two-gem reasons separately instead of clearing every
  non-holder's glow each refresh. Pre-existing glow and active Energy Games
  glow are not deliberately cleared. Potion effects are not removed; the owned
  entity flag is cleared independently so it does not outlast a potion. Other plugins that
  set the same global flag after progression acquired it cannot be reliably
  distinguished; per-viewer updated glow is still unported. Live overlap,
  event, logout and plugin-compatibility testing remains outstanding. Enchanted
  obsidian's two-hit break stage is now session-local, limited to one target per
  player and cleared on block cleanup/replacement, death, logout or shutdown;
  legacy persisted break-stage values are ignored. This is stricter than the
  source's per-player/per-location persistent stages. On the second hit the
  normal block-break event runs, vanilla drops are suppressed, and cleanup plus
  the custom drop happen next tick only if the event was allowed, the chunk is
  loaded, the block is air and the stored marker is unchanged. If another listener
  restores vanilla drops before the monitor, the custom drop is skipped. A missing
  or empty custom-drop template cancels the break instead of consuming the block;
  an eligible template is snapshotted before the event completes. This respects late
  cancellation but is not crash-atomic: shutdown, chunk unload or replacement
  before the delayed check can leave stale markers and no custom drop. Creative
  breaks use the same delayed cleanup without a custom drop. Live protection-
  plugin, item-drop cancellation and multiplayer testing remain outstanding.
  Placement now waits one tick after an allowed place event before marking the
  block or spawning its legacy shulker, and later observed breaks/placements
  invalidate that pending check. It only checks loaded chunks and actual obsidian;
  shutdown, chunk unload or unobserved same-tick world edits can still prevent or
  misidentify setup, and the block has no special protection during that tick.
  Existing stored marker cleanup is best-effort and live tests remain necessary.
  The updated obsidian item-display marker is available for new placements via
  `progression.enchanted-obsidian.visual: item-display`; `legacy` remains the
  default. It uses a globally glowing yellow display centered on the block, not
  the source's per-viewer packets and exact positioning. Existing legacy shulkers
  are not migrated, and both marker types are cleaned on tracked block removal.
  Resource-pack, rendering, persistence and plugin compatibility tests remain.
- `Events & lore/lost_souls.sk`: the compass's 64- and 2,000-block
  periodic villager scans and initial 2,000-block refresh now use spherical
  location distance, rather than accepting bounding-box corners. Long scans
  inspect loaded villagers in the beacon world instead of querying a huge
  chunk-spanning box; unloaded villagers remain untracked until loaded, and
  scanning many loaded villagers can still be expensive. Other event-driven
  tracking paths retain their previous behavior. `/lost-souls beginning` now
  renders 240 frames, with three one-based soul positions and one circle and
  four-arm spiral per frame, rather than ending at 190 frames and repeating
  the circle and spiral for each soul. The existing music-disc drop occurs after
  the last frame; no item is dropped if the center chunk unloads or rendering
  fails first. Drop cancellation, shutdown and scheduler failures are not
  crash-atomic and may require operator review. Live event, visual, item-drop
  and performance testing is outstanding. The story now runs 504 frames and
  uses the source's 20-tick intro and 600-tick line-title stays; the first line
  is rendered on the first scheduled tick. Later lines replace earlier titles,
  and the ending still clears them after the existing delay. Resource-pack sound
  and live multiplayer title testing remain necessary. Carried soul tracking also refreshes
  after allowed inventory clicks, drags and hand swaps, inventory close and death;
  requests coalesce for one tick and stale callbacks cannot overwrite a reconnect.
  Unobserved direct inventory changes by other plugins can still leave tracking
  stale. Live inventory, death and plugin-interaction testing remains necessary.
- `Events & lore/death_system.sk`: wither sound volume 3 and pitch 2.
- `System/nodupe.sk`: one global five-second sweep, only while multiple gems
  are disabled; no unconditional inventory deletion on join. The independent
  cursor-gem/bundle click checks now apply to every click type in both
  directions, as in the source (including its broad text-based bundle match).
  Live inventory testing is still needed; this is not a comprehensive dupe
  prevention guarantee.
- `Server Stuff/Macecap.sk`: direct player mace hits are capped and lethal
  base damage is reduced or cancelled per the Skript.
- `Server Stuff/Join.sk`, `broadcast.sk`, and `discord.sk`: egg-holder glow,
  `/eggroll`, `/broadcast`, and a configurable `/discord` link (the source's
  old Discord invite is not imported). Egg rolls now deliver to the winner
  before removing other players' eggs; if their storage is full, a cancelled or
  failed world drop aborts the roll without deliberately removing the old eggs.
  This is not crash-atomic and needs live full-inventory and protection-plugin testing. The source's one-tick join teleport is
  available only by opting into `server.join-teleport.enabled`; its world and
  coordinates default to the source values but are configurable. Existing
  configs may need the keys added manually. Verify the landing location first:
  the teleport can load chunks and does not check for safe footing. Invalid,
  unloaded-world and outside-border destinations are skipped, and cancelled
  teleports are respected. Live join and plugin-compatibility testing remains.
- `Server Stuff/Spawn.sk`: stored spawn, respawn location, and `/spawn`,
  `/setspawn`, and `/s` commands. Pending countdowns are cancelled on death,
  world change, logout, disable, or a successful `/s`, rather than surviving
  into a new player state. Cancelled or redirected teleports no longer report
  arrival at spawn (within 0.5 block); live protection-plugin testing remains.
- `Server Stuff/Ritual.sk`: operator `/rcreator` (aliases `/ritualcreator`,
  `/creator`) opens selection, start, cancel and early-finish menus, with a
  configurable 120-second countdown, boss bar and item/text displays. This is a
  non-escrow adaptation: the item remains in its original inventory slot, and
  completion does **not** drop it. Changing it, owner logout/death/world change,
  display loss or chunk unload cancels the ritual. This avoids item-removal and
  crash-recovery duplication risks but does not reproduce the source's exposed
  ritual item. Menu transitions are deferred until after inventory click events,
  with the owner, permission and open view rechecked before acting. Start and
  end sounds/titles and layered flame effects approximate the source; live-server
  and plugin-compatibility testing are outstanding.
- `Dev/sky.sk`: `/emp` now places a persistent model on solid ground under the
  targeted block (or player), with the updated diagonal pop-in and pop-out.
  `/emp clear` removes only loaded tagged orbs within 120 blocks in the same
  world; delayed work is scoped to each display. Unlike the source, placement
  fails if no solid ground is found within 30 blocks rather than floating, and
  does not load chunks. A sparse terrain-following ring uses the
  updated model, color encoding and reach, but is limited to four concurrent
  rings of at most 192 sampled columns each, built eight columns per tick in loaded chunks.
  Each sampled column has at most three shells (one top and two exposed cliff
  sides), rather than the source's six; this caps each ring at 576 displays.
  Rings are nonpersistent; clearing, orb removal, orb-chunk unload or feature
  disable removes them. A newly placed orb stores its size and rebuilds its ring
  when its entity loads, subject to the four-ring limit. Neighboring chunk unloads
  remove only their own tiles; loading them queues sampled columns and boundary
  neighbors for rebuilding. On feature enable, a snapshot of up to 4096 already
  loaded chunks is checked four chunks per tick without loading entity data;
  marked orbs found there can also rebuild, subject to the same ring cap. Older
  orbs without a size marker and chunks beyond the startup scan cap are not
  automatically restored until a later eligible entity load (older orbs must be
  replaced). Orbs skipped at the ring limit join a bounded FIFO waitlist of 128
  IDs; when slots open, up to eight candidates are checked each second, without
  loading entities. Missing or unloaded candidates are discarded and can rejoin
  on a later entity load; overflow waits for a later load as well. Player block place and break
  events queue next-tick updates for sampled columns and their horizontal
  neighbors, coalesced and limited to the same eight-column-per-tick budget.
  Other terrain changes are not detected, and unloaded neighboring chunks are
  treated as solid for exposure checks. Larger rings are sampled and can appear sparse. The orb
  and ring models need the source resource pack; live visual, performance and
  chunk-lifecycle testing are outstanding.
- `System/bliss.sk`: the Bliss Point display and its orbit/end-rod particles now
  follow the updated one-block, 160-tick bob. To preserve the Java launch pad's
  existing horizontal detection and avoid per-tick persistent writes, the jump
  trigger remains centered on the fixed orb location rather than following the
  bob or using the source's three-dimensional radius. Existing optional
  resource-pack model and fallback remain unchanged by default. Servers with the
  updated resource pack can opt into paper model 571 and scale 8 using
  `bliss-point.use-resource-pack-model: true` and `resource-pack-style: updated`;
  the style applies on orb reactivation or respawn. Existing pack users keep the
  legacy sky model unless they opt in. Cancelled jump events are ignored, and
  launch state, velocity and no-fall protection are now set only after a
  successful teleport reaches the intended location (within half a block); a
  cancelled or substantially redirected teleport is left to the other plugin.
  This stricter protection-aware behavior differs from the source. The orb's
  automatic respawn and particles now wait for its chunk and entity data to be
  loaded, without loading chunks on every tick; queued jumps are discarded while
  unavailable, but existing glide cleanup continues. If another plugin cancels
  or a failure prevents display spawning, recovery retries at most once every
  100 loaded ticks and does not persist the invalid entity ID. Visual, chunk
  lifecycle, teleport-protection and flight-plugin compatibility require live-server testing.
- `gemsky.sk`: `/gemsky`, native tagged displays, persistence and per-player
  following. Spawn now confirms the returned, live callback display before
  saving the new gem selection; failed setup attempts cleanup. Batch commands,
  following and disable cleanup isolate failures per player/display, and command
  output reports failed targets. Join restoration checks the same player
  session. The previous sky is still removed before a new spawn is attempted,
  as in the source; failure may therefore leave no visible sky. Failed cleanup,
  exceptions before the spawn callback or a failed persistence write can leave
  displays or state needing manual review. Teleport cancellation, cross-world
  behavior and invalidated displays are not automatically repaired; resource-pack
  visibility and live Paper/plugin interactions require testing.
- `Events & lore/energy_games.sk`: updated `/eg` alias, `event`, `subevent`
  and `sub-event` command forms, `/energygames give tracker` and rule `accept`
  alias are supported alongside legacy syntax. Rule requests now show clickable
  admin accept/deny cards, preserve owner names and treat player-supplied text
  literally; submission consumes the validated held paper. Pending chat capture
  is now a single-use, thread-safe session: concurrent extra messages are
  cancelled while submission is pending, and logout or feature disable invalidates
  deferred submissions. Both activation and next-tick consumption require the
  exact Rule Request template apart from stack size, so renamed or customized
  lookalike papers no longer qualify; cancellation is case-insensitive. Live
  item-compatibility testing remains outstanding. Participant eliminations now announce deaths from
  any cause, not only player kills; player-kill weapon names are displayed as
  literal text rather than interpreted as formatting or click events. Accepted rules are broadcast only; the source's
  automatic substring-based rule effects are not applied because even a rule
  allowing netherite could trigger irreversible conversion. Event durations and merchant costs are configurable
  using the updated source defaults; durations are bounded to 1–720 hours and
  costs to 1–64 tokens. Merchant setup retains the five-tick delay and eight-second
  lifetime, but now closes on summoner logout, death, world change, feature disable
  or setup failure; a cancelled spawn does not consume the summon cooldown. This
  lifecycle cleanup is stricter than the source and needs live merchant testing.
  Tracker selection uses the updated 54-slot menu and
  deferred close, and skips compass retargeting across worlds while indicating
  the target is elsewhere. Tracker use now requires an exact template match
  (apart from stack size), matching the item removed on expiry; renamed or
  customized lookalikes no longer activate it. Target selection accepts ordinary
  top-menu clicks only and rechecks the held tracker and current view next tick. Tracker status is now shown only to the tracking
  player, matching the updated script; it no longer overwrites the target's
  action bar or warns them that they are being tracked. The target name is
  rendered literally, and expiration still precedes offline-target handling. Energy Set checks now run every five ticks with
  the updated hidden-particle effect presentation. Inventory clicks, drags and
  closes, right-click, drops, joins and respawns additionally trigger a batched
  next-tick equipment recheck; the periodic check remains as a fallback. Instead of the source's
  infinite effects, effect removal and Weaving-event override, they apply a
  30-tick effect for chestplate, leggings and boots only when no effect of that
  type is present; unequipping can therefore leave a brief residual buff, and
  another effect can delay the set bonus. The helmet retains the legacy
  continuously refreshed three-second Health Boost to avoid repeated health
  loss from effect expiration. This does not forcibly remove other effects.
  `/eg armor` and `/eg armour` provide read-only leggings-tag and current Weaving
  diagnostics to the player, including duration and amplifier. Unlike the source,
  they do not apply an infinite effect or intercept/log potion-effect events.
  Admins can explicitly toggle `/eg rule noneth` or disable it with `/eg rule
  reset`. While active, every two seconds and immediately on enabling, netherite
  armor in online players' inventory slots 0–40 is irreversibly converted to
  diamond via Paper's `withType` (including tagged Energy Set pieces); containers
  and offline inventories are not scanned. Ending the event disables the rule,
  but does not restore converted items. As in the source, the rule can be enabled
  outside an active event. Metadata follows Paper's type-conversion behavior.
  Live event and plugin-compatibility testing is outstanding.
- `Debug/prismaticbar.sk`: `/prismaticbar` action-bar test HUD (requires the
  corresponding MythicHUD font resource pack).
- Updated Trader controls now include `trading.enabled`, a master switch for
  ordinary rerolls, the ultimate menu and gem swaps; the individual mode switches
  still apply. Disabling it during a reroll cancels that session without consuming
  its inputs; pending swap offers may still be declined or expire. It does not
  disable Trade Vows or unrelated administrative gem commands. Trader heads with
  the matching instruction lore can no longer be placed as blocks. The guard
  checks the actual item being placed (main or offhand), rather than blocking an
  unrelated block merely because the other hand holds a Trader as in the source.
  Live placement and configuration-reload testing remains outstanding.
- The ultimate Trader's selection grid now supports the updated reversible
  exclusion toggle: excluding costs one energy, restoring refunds one, and at
  least one outcome remains. The menu now selects one gem offhand-first, then
  the first inventory slot, matching the updated flow; only that tier-2 gem is
  locked in the pool and replaced, even if other gems are carried. Its energy
  determines the preview and result. The `trading.ultimate` config section can
  disable this menu or set its minimum remaining energy (1–10, default 3); it
  does not govern other trading paths. Confirmation rechecks the same open
  session, settings, selected gem snapshot and every possible result template
  before consuming a Trader. Stacked, unknown, changed or unavailable gems are
  rejected. The inventory changes are still not crash-atomic. Menu items remain
  protected even if trade state clears. Live multi-gem, inventory, energy and
  trade testing remains essential.
- Gem-swap offers now use the updated one-offer-per-recipient model and
  offhand-first gem selection. The clickable card and expiry timer are tied to
  that specific offer, so replaced offers cannot be accepted or expired by stale
  cards/timers. Accepting revalidates the exact unstacked gem in each original
  slot before consuming the sender's Trader; logout and feature shutdown clear
  pending offers. Offer lifetime is configurable with `trading.swap.offer-seconds`
  (1–300, default 10); the value is captured when the offer is made. The
  `/gemtrade <player|accept|decline>` and `/gemtradeaccept` commands are now
  supported. `trading.swap.require-trader` defaults true, requiring the sender
  to have a Trader at offer and acceptance; set it false for free swaps. Cards
  state the cost. An offer made free is rejected if the setting changes to paid,
  requiring a new offer; a paid offer keeps its original cost if the setting
  becomes free. The `trading.swap.enabled` config option controls new offers and acceptance but
  still permits declines. Manual `/swapgem <player>` remains available. The
  source's `/trade` alias and generic `/decline` command are not registered to
  avoid command conflicts; `/trade` retains its existing behavior. Inventory
  changes are not crash-atomic. Live offer, reconnect, protection and swap tests
  remain.
- Ordinary Trader rerolls now follow the updated offhand-first, single-gem
  selection and retain that gem's tier and energy. The six half-second sounds
  run without removing or visually modifying either input; the held Trader and
  selected gem must remain unchanged in their slots until completion. Logout,
  death, world change, restrictions, input changes or disable cancel without
  consuming them. A missing result template also cancels. This deliberately
  differs from the source's early Trader removal, and from the legacy Java
  multi-gem/model-shuffle animation. `trading.reroll.enabled` controls ordinary
  and Gold rerolls; it does not control swaps or the ultimate menu. Inventory
  writes remain non-crash-atomic; live combat, inventory and logout tests remain.
- The ordinary trader can reroll a carried non-awakened Gold Gem with one to
  seven valid harvested fragments, retaining the count and unrelated metadata.
  It consumes the trader and replaces the Gold Gem immediately, rather than
  temporarily removing items for the source animation. Awakened Gold, invalid
  or stacked Gold, other mythics and the source's stored mythic flag block the
  reroll. This still needs live-server and inventory-persistence testing.
- `Binding Vows/-tradevow.sk`: energy-based cooldown, break risk, and a safe
  single-gem reroll. The original model-changing animation and all-gems reroll
  are not reproduced; the held gem is left untouched until the reroll completes.
- `Binding Vows/-trackvow.sk`: Soul Compass placement, target menu,
  tracking displays and cleanup; assign via `/blissdev bindingvow custom track`.
- `Binding Vows/-linkvow.sk`: linked health, shared death, gem sync and
  `/blissdev bindingvow merged <player> <partner>`.
- `Binding Vows/-pinityvow.sk`: Pinity damage/effect behavior, with admin
  assignment via `/blissdev bindingvow custom pinity [player]`.

- `Prophet/prophett.sk`: manifestation commands, nearby wisp particles and
  private-message dialogue; title requires the Bliss overlay font. Wisp particles
  are sent only to online viewers in the same world within 20 blocks of the
  manifested player. Sculk, end-rod and electric-spark particles now request
  forced visibility as in the updated script. Per-viewer rendering failures are isolated, and unexpected
  timer failures are caught and retried with rate-limited warnings rather than
  stopping the shared effect. The Java dialogue treats messages as literal text,
  and replaces any active dialogue for the same recipient. Live Paper visual,
  viewer range and plugin-compatibility testing is still needed.

- Revival display models: the eight shard materials, model IDs and source
  offsets are now captured in a tested plan. Display failures are isolated per
  shard, failed displays are removed when possible, and unloaded chunks are
  skipped; a failed visual does not itself stop the restoration timeline.
  Displays are nonpersistent, and glow model matching no longer rounds
  fractional floats. The restoration flow, resource-pack visuals, cleanup on
  unusual plugin failures and server interactions still need live testing.

- `System/items.sk`: newly generated Heretic templates default to the updated
  numeric model 20 with `items.heretic-model-style: updated`; explicitly set
  `legacy` to retain the previous string-only model. Both retain `hereticGem` in
  the model string list. Existing explicit settings remain effective. This
  setting is read on startup and does not migrate existing items. New model-10
  dormant Gold templates no longer include contradictory Awakened lore; older
  items are not rewritten or automatically reclassified. Updated lore and the
  remaining mythical abilities are not implied by the Heretic visual option;
  resource-pack testing is outstanding. See `docs/custom-model-audit.md` for
  checked models, the conflicting Energy Token source values, and audit limits.
- `Mythical/heretic.sk`: updated bleeding multiplier, grounded critical multiplier
  and particles, bleeding visuals, and Enduring Strength equip behavior. Other
  Heretic ability rewrites remain; validate combat on a live server.
- Heretic Blood Saw now uses the updated projectile model, damage, speed, lifetime,
  ricochet limit, pairing window, collision steps and particle rings. Fountain throws
  start immediately and use the updated timing/damage; the old proximity bleed aura
  was removed. Hardening uses the updated 60/40 damage cap. Fountain core, helix,
  impact, puddle, shockwave and blood-throw effects follow the updated script.
- Blood Crash now uses the updated sweep radius, impact sounds, recovery time and
  hit cooldown, movement speeds and movement-event hit checks; link reflection resets
  hit invulnerability and link particles use the updated density. Invisible armor
  stands remain excluded from crash targeting to protect plugin helper entities.
  Other Heretic mechanics still differ and require live testing.

- `Mythical/auratus.sk`: began the rewrite with model-based held-item detection for
  cleansing, timed sneak haste, configurable armor mending and durability grasp,
  and updated fall reduction. The sneak haste burst now triggers when entering
  sneak, rather than on release. It applies next tick only if the toggle remains
  uncancelled and the player is still sneaking, alive, in the same world, holding
  Auratus and eligible; a later toggle, logout, death, world change or feature
  disable cancels the pending burst. This stricter event handling needs live
  Paper and protection-plugin testing. Legacy chain, parry, inputs and cooldowns still need
  replacement; these passives and their interaction with other plugins need testing.
- Added `/auratusfix [player]`, with operator-only targeting of another player, and
  transient cleanup on join, respawn and world change. Reset invalidates stale
  chain, shield and slam work without clearing ability charges or cooldowns.
- Auratus inputs now recognize updated item models, support debounced swing
  fallback, and honor chain/double/parry enable flags. The current ability engine
  still uses legacy charge, combo and parry behavior rather than the updated
  independent cooldowns and mechanics; full parity remains outstanding.
  Primary-chain flight now reads the updated speed, acceleration, pierce-window,
  reel-delay and damage settings, and skips creative/spectator targets. Settings
  are snapshotted per cast and bounded for safety; the shared damage helper still
  differs from the updated `TDamage` function. Entity reels now release stalled
  victims after six ticks without meaningful progress, clear fall protection on
  arrival/world change, and respect configured near-release and retraction values;
  legacy shield-combo and reel cleanup behavior still differs.
- Auratus Hauling Strike now targets only untrusted players when the attacker
  holds Auratus, uses the updated shield and sneak-pull values, and parry handles
  trust, projectile ownership and brief grace. Parry models, normal cooldown,
  perfect-parry timing, wind-charge shutdown and short fall protection have been
  updated. Corrected direct shield model IDs to preserve custom-model data and
  full-bright rendering. A partial leash shot marks targets for parry lift,
  applies slowness and uses a hit-based lock. It uses shared legacy charges,
  simplified rope visuals and cannot interrupt an active legacy chain. Full
  `TDamage` semantics remain unported. Melee parries can refund the legacy
  shared charge pool when enabled; the independent chain cooldowns and their
  interaction with legacy special-ability cooldowns still differ. Some legacy
  combo behavior also differs; combat needs live-server testing.

- Initial updated Prismatic Edge item (`/pedge edge [player]`) and separate
  netherite-model detection, charge gain/decay, hit-combo reach and timed parry
  are present. `/pedge charge [n]` sets charge and `/pedge cd` resets Edge
  cooldowns. Perfect parries arm a delayed cone riposte with launch and trails;
  the hit uses the shared `TDamage` implementation and the slash visuals are
  simplified. The legacy diamond blade and `/pedge give` remain unchanged.
  Double-forward dash and dash-chain spin handle charge, timing and movement.
  The full-charge double-swing long hit, on-hit mini effect and resource-pack
  boss-bar HUD are also implemented. Particle-based slash arcs, parry stars and
  spin spirals approximate the script's effects. Perfect parries also spawn
  short-lived diamond displays and expanding star waves (with an optional
  `sparkModel`); other display-entity effects remain incomplete. Experimental
  terrain carving is **off by default** (`prismatic-edge.terrain-carving` in
  config.yml). It limits edits to selected natural blocks, checks cancellable
  break events, journals before changes and restores only air. Player placement,
  bucket, fluid, entity, structure growth and piston changes retire overlapping
  snapshots; changes
  made directly by other plugins can bypass these events. Synthetic break events
  can trigger other plugins, so drops/side effects from such plugins require testing. Synchronous journal writes and world
  saves may affect tick time. This is not script parity and requires backup,
  protection-plugin, crash-recovery and live-server testing before use. The optional in-world
  display bar and ground ring are implemented (off by default); they require
  live-server testing. `/pedgefx` provides operator effect previews and `/pedge
  clear` clears both implementations' displays. Fullscreen flashes and mini
  slash arcs are present, with simplified display-based effects. Dash/spin
  break fragile blocks via the player break pipeline, allowing protection plugins
  to cancel breaks; this differs from the script's natural-break behavior. Reach uses a
  removable attribute modifier rather than overwriting base reach. Requires resource pack and live-server testing.

## Still to port and validate

- The remaining Binding Vows core, Trade Vow parity, and seven gem vow ability scripts.
- Gold work started: `/gemshards` opens the read-only 32-shard reference,
  and `/goldgemgui` opens the updated Gold Gem builder while preserving
  the 256-stage viewer via its button or numeric page argument. Builder updates,
  grants and menu transitions now run on the next tick after rechecking the open
  view and operator status. Duplicate pending clicks and actions from closed
  menus are discarded. The stage viewer likewise defers navigation and grants,
  rechecks permissions, and retains its page per view rather than per player.
  Builder and stage grants now require a free storage slot and verify the item
  in that slot; they do not drop overflow. Failed preflight leaves the menu open,
  and an unconfirmed write warns the operator to inspect inventory before
  retrying. This differs from the source's give/drop behavior and needs live
  inventory and plugin-interaction testing. Selecting all eight fragments unlocks
  the builder's Awakened toggle; deselecting any fragment or clearing resets it.
  Confirmation grants the existing all-fragment Awakened preview through the same
  verified-slot mechanism, not the ritual, and warns that abilities are partial.
  It does not enable any unfinished powers. Live inventory and permission testing
  is outstanding.
  `/wirefragments` and `/fragmentcore` now give the updated ritual items,
  with PDC and legacy model/name recognition for ritual integration. The
  craftable Restoration Core is also recognized by its name, as in the source;
  no player-acquisition path for the seven Wire Fragments was found in the
  updated Skripts. If inventory overflow drops fail or are cancelled, the admin
  commands report unconfirmed IDs rather than unconditional success; successful
  earlier grants are not rolled back, so check inventory and nearby drops before
  retrying. Delivery is not crash-atomic and live protection-plugin testing is
  outstanding. When
  carrying all seven fragments and a core, players see a non-consuming crown of
  seven orbiting displays; it is capped at 16 concurrent players and cleans up
  when prerequisites are lost or a dropped-fragment assembly or wheel is active,
  even if the player has duplicate fragments. The crown can return after an
  interrupted assembly when the inputs are still carried. Crown and shared
  wheel-preview displays use a `#FFAA00` glow override matching the source's
  gold team color; unlike the source, they do not join its scoreboard team.
  Wheel core/fragment bounds match the source. Live overlap testing is outstanding. Falling sparks now use the source's eight animated paper
  models, brightness, glow and billboard, with at most six nonpersistent spark
  displays per crown. They retain the eight-tick spawn cadence, falling speed,
  lifetime and movement checks, sampled every two ticks rather than every tick.
  Stationary players also see a reduced two-arm foot-spark approximation; it
  samples every two ticks, emits four points per sample with the source's
  paired-arm offset, spin and velocity, and uses its friction, lifetime and
  movement thresholds. It caps each crown at 48 points
  instead of 520 display entities. At the cap, the oldest points are replaced
  as in the source rather than pausing emission. Movement clears those points; sampled movement
  and reduced density differ from the original. Both spark effects skip unloaded
  chunks, and visual errors back off independently without stopping the crown.
  Foot sparks still use dust instead of the source's animated models. Cancelled
  or redirected crown-display teleports stop that crown and retry after a delay; a
  failed falling-spark display backs off separately, with best-effort cleanup. Unexpected
  per-player update errors also clear and back off that player without stopping
  other crowns; display removals are attempted independently but can still fail.
  Appearance, movement and plugin interaction need live testing. The
  crown is only a readiness indicator. `/goldritual start|drop|dropstop|stop|end|status`
  provides operator controls; `stop`/`end` cancels all Gold ritual and assembly
  sessions, including from console. Unlike the source's admin test commands,
  `start` still requires actual inventory ingredients and `drop` requires seven
  available dropped fragments; neither is a free test animation. `/restoregem
  <username>` restores or queues this Java plugin's tracked stolen-item snapshots
  for that victim, retaining item metadata and energy rather than applying the
  source's energy penalty; records with missing items are left untouched. Pending
  returns use unique IDs, including multiple gems of the same type, and retain
  compatibility with older fragment-only queue keys. A new steal is skipped if
  the same harvester/victim/fragment already has an item or unresolved index
  entry, rather than overwriting that backup. Optional copy-mode energy drain
  replaces only a single gem exactly matching the current canonical template,
  and only with a validated next-energy template; stacks, customized items and
  missing or invalid templates retain their original item and energy. Harvest
  validates both inventories and prepares the Gold replacement before removing
  a victim gem. Full inventories keep returns queued and retry while online.
  Returns use a claimed record and one verified empty storage slot rather than
  dropping overflow. Ambiguous inventory writes pause that return for review;
  notifications happen after record cleanup. Operators can use `/restoregem
  <username> review` to list claims. Check the player's inventory and nearby
  drops before `/restoregem <username> clear <id> confirm`; clearing may allow
  an automatic retry. Invalid or stacked saved records remain untouched.
  These changes are not crash-atomic: database writes are asynchronous, and
  crashes can still lose or duplicate items. Skript-only temporary harvest
  state is not imported.
  Right-clicking a core with seven distinct fragments and
  a standard gem starts the wheel; right-click again nearby to lodge the core and
  begin a simplified 31-second creation sequence. An uncancelled main-hand click
  on one of that player's own wheel displays also lodges the core within 5.5
  blocks. Unlike the source, clicks on unrelated nearby displays are ignored;
  whether displays receive clicks on the live server/client still needs testing.
  Seven fragment displays orbit
  a Gold frame and fly into it in source impact order, changing the frame models
  700–707, followed by the receptacle and reward models; a bounded gold particle
  sphere and selected source sounds accompany the sequence. The selected standard
  gem is shown rising and breaking into four temporary shard displays. On a
  successful completion, four corresponding shard items are dropped near the
  player; unlike the source, these are not emitted during an interruptible
  animation. Ritual and harvest shard drops report stage IDs whose spawned
  entity is cancelled, invalid, altered or otherwise unconfirmed; they are not
  automatically retried because an uncertain drop might still exist. Check
  inventory and nearby drops before replacing anything. An individual harvest
  animation exception is isolated from other sessions; interrupted or failed
  animations may not produce shards. The extracted gem must still match when the ritual completes.
  Servers with the
  required pack can enable the large temporary `astral:fx/dome_gold` effect via
  `gold-gem.ritual.resource-pack-dome` (default false; existing configs may need
  the key added manually). It affects nearby viewers and is cleaned up on exit.
  At completion, one core, one
  of each fragment and one standard gem are consumed and a Gold Gem is created
  or an existing ordinary Gold Gem absorbs that gem; armor trims turn gold.
  Legacy numeric-only ritual fragment/core identification requires an exact
  finite integer model float; fractional values are no longer rounded into an
  input identity. Explicit PDC/name compatibility is retained, and existing
  items are not rewritten. Paper component and plugin-interaction testing remains.
  Alternatively, dropping seven distinct fragments close together starts a
  simplified 216-tick assembly animation, then the wheel. The seven ground
  stacks must remain present until completion; pickup, despawn, merging or
  removal can interrupt the ritual. The deferred triggering-drop check also
  rejects late cancellation or any change to the triggering stack, including
  a merge; this is stricter than the source. A failed assembly notification no
  longer strands the ground reservation before the windup is scheduled. Live
  drop-event and plugin-interaction testing remains necessary. An uncancelled held-slot change away from a
  core immediately stops a player's wheel and releases its reservations; other
  inventory changes are detected by the periodic prerequisite check. A plugin
  that cancels the slot change after this monitor may still cause interruption. As a safety deviation, each reserved stack
  must also stay within eight blocks of its initial position; moving it farther
  interrupts the ritual rather than consuming it elsewhere. As in the Skript,
  nearby fragments need not belong to the triggering player, so use this path only with consenting players.
  Inputs are revalidated at the end, so normal logout, interruption, death, or
  removal of prerequisites cannot consume them early. Completion now checks the
  resulting storage/offhand inventory (treating null and AIR as empty) and each
  consumed ground fragment. Before this multi-item commit, a best-effort claim
  records the player's UUID, ritual location, attempt and ground entity IDs.
  Failed or ambiguous commits are quarantined and block that player from another
  creation ritual. Recorded ground entity IDs are excluded from new dropped-item
  assemblies for all players while the claim exists, including memory-only
  claims. If a claim's ground data cannot be read, new dropped-item assemblies
  are blocked until review. This does not prevent pickup, merging, or interference
  from other plugins, and cannot track replacement entities or inventory items;
  isolate the area during review. Operators can use `/goldritual review [uuid]`
  and, only after inspecting the inventory, saved data and nearby drops,
  `/goldritual clear <uuid> confirm`.
  Clearing does not grant or restore items. There is no automatic rollback; a
  partial result can still lose or duplicate items, and ground entities may
  become unavailable during verification. Claims are asynchronously persisted,
  not atomic with inventory or world saves; crashes can lose a claim or leave a
  stale one. Shard delivery happens separately after the commit and is not covered
  by this claim; unconfirmed shards still require manual review.
  Assembly particle failures are isolated from the windup; scheduler and display
  cleanup attempt reservation release independently and log failures.
  Main-hand core, a reward slot, and at most one unstacked ordinary Gold are
  required; Awakened Gold blocks this path. This differs from the source's staged
  consumption and its Flux fallback. Inventory and world-entity updates are
  synchronous but not crash-durable or atomic across saves; crashes may cause
  item loss or duplication. The original full cinematics and live-server
  verification remain outstanding.
  Gold harvests now use a timed display/ring animation with wobble, crosshairs and shard trails and drop shard stages 1–3
  on completion; `/testharvest <gem>` previews it. Shards keep their source
  left tilt during descent, and ritual sounds follow the victim rather than the
  fixed display position. The animation respects existing
  copy/remove settings rather than forcing the Skript's delayed victim kill, and
  some effects are simplified; interrupted sessions do not drop shards. Ring,
  crosshair and shard-trail particles skip unloaded chunks and use forced
  visibility; a particle, sound or lightning visual failure no longer stops
  the display sequence or its normal completion. Display/session failures still
  interrupt the animation and its shard drops. Other
  Gold changes, Awakened Gold abilities, ritual logic, fragment assembly and
  shrines remain incomplete. Requires live-server testing.
- Remaining server utilities, item ritual, particle and
  action-bar systems.
- Updated NemAstra bindings, remaining Fire changes, Puff, remaining Speed changes, trading, Auratus, Heretic,
  Prismatic, Energy Games, progression, advancement, developer and config
  features, and remaining core/options/item changes.
- Verify changed or absent scripts, command conflicts, data migration, and
  compatibility with existing Java features before replacing their behavior.
- Compile and run automated tests; conduct Paper 1.21.11 integration tests.

The reference scripts include a hard-coded Discord invitation and teleport
coordinates, and outdated contact/attribution text. Do not silently import them
without resolving server-specific settings and prior branding changes.

- Awakened Gold: recognized by its updated crystal model, Awakened lore or the
  source ritual's `bliss:awakened_gold_gem` byte marker on prismarine crystals.
  Marked original-ritual rewards without `agh:` reuse their `harvested:` field;
  an explicit `agh:` field takes precedence, even when empty. Carrying
  one grants the source's +20 max-health modifier, removed when no longer carried
  or when the feature is disabled. Ordinary Gold selection and death reset skip
  awakened items to avoid rebuilding them as ordinary Gold. This is only a partial
  port: `/awakenedgold [player] [gem,gem,...|none]` gives a preview item using
  the updated model and lore fields. Admin grants require an empty storage slot
  and verify the exact item; they do not drop overflow. Failed preparation and
  full inventories are reported, and uncertain writes warn both target and a
  separate operator to inspect inventory before retrying. This differs from the
  source's give/drop behavior, is not crash-atomic and needs live Paper testing.
  `/aggreset [player] [snap|wrath|rayler|beast|ladder|all]` resets
  the implemented cooldowns. Snap, Gilded Wrath, Rayler, Mark of the Beast and
  Prophet's Ladder are partial. The existing action-bar
  pipeline displays the currently held moveset's cooldowns, with bounty and
  disabled states taking precedence; selected fragments use the normal gem HUD.
  Ready notices are sent while online; expired offline cooldowns are pruned.
  A failed ready notice no longer prevents other abilities' or players' notices,
  and an activation-message failure no longer blocks Mark, Ladder, Rayler or
  Wrath after their cooldown has been set. A failed notice is not retried.
  Unselected Awakened Gold in the main hand cancels vanilla right-click use even
  when the ability is on cooldown; an offhand gem does not cancel the main-hand
  item's vanilla use. Selected fragments continue through existing handlers.
  Harvested fire, speed, strength, wealth and flux provide their periodic buffs
  when no ordinary Gold Gem is carried. Per-player health and fragment refresh
  failures are isolated, including health cleanup on disable, so one player does
  not stop other players' updates. Potion applications and Flux debuff removals
  are also isolated within each eligible player's refresh; item-inspection errors
  can still skip that player's whole cycle. Fragment combat includes fire ignition,
  life undead damage and wither immunity, puff fall/trample/sculk protection,
  flux charged-creeper protection and conduction, and Astra's 10% phase.
  Awakened Puff covers both player physical-interaction and entity-interaction
  farmland events without cancelling unrelated blocks; its event ordering still
  needs live Paper and protection-plugin testing.
  Awakened Fire and Flux melee fragments also apply to non-living entities, as
  in the source; Black Flash still requires a living victim. Ordinary and
  Awakened Gold melee ignition now waits one tick and skips damage cancelled by
  later listeners, a disabled listener, or a dead, invalid or world-changed
  target; it can therefore ignite fewer targets than the source. It preserves
  longer existing fire ticks instead of shortening another effect. Eligibility
  is sampled at the hit, not rechecked against the attacker's later inventory.
  Ordinary and Awakened Gold Fire arrow
  procs now wait one tick for bow-event cancellation and require the same valid,
  live arrow in the original world, not embedded in a block, and an active
  listener. A replaced, removed or already embedded arrow is skipped. Each Fire
  listener tracks at most 512 pending shots and discards a pending ignition when
  it observes an arrow hit or damage event, including a cancelled one, before the
  delay completes. Such an early hit will not receive this Fire proc, and Paper's
  event ordering still needs live testing. Existing arrow fire and other proc
  state are not removed. The proc retains longer existing arrow fire instead of
  shortening it. This does not make later
  projectile impacts protection-aware; actual damage, fire and protection-plugin
  interactions still need live testing.
  Awakened Life and
  Flux numeric settings retain source defaults (0.5 undead bonus, 0.5 Flux step,
  4 Flux maximum) when unset. Invalid, negative, non-finite or overflowing
  settings/results skip the affected bonus instead of applying unsafe damage or
  updating the Flux stack. Awakened Flux calculates the event damage immediately,
  but commits its stack one tick later only for an uncancelled positive final
  damage event, the same live attacker session and world, and an unchanged prior
  stack. Multiple hits sharing one prior state within a tick can all calculate
  the same bonus, but at most the first successful commit advances the stack;
  scheduling failure leaves any event damage change in place without advancing it.
  A positive final event is not proof health was lost, and fragment possession is
  sampled at the hit. Ordinary Gold conduction remains separate. Live entity,
  combat and protection-plugin testing is needed.
  Awakened Ichor acquisition dust requests forced visibility like the source;
  sound and dust failures are isolated from each other and from projectile
  suspension. Appearance and projectile behavior still need live Paper testing.
  Ordinary Astra, Nem Astra, and ordinary and Awakened Gold Astra phases use
  the same ten-tick lifecycle implementation, each with its own tracked sessions.
  It restores only viewers that session hid, including on logout, death, world
  change, failed setup and feature shutdown. Ordinary, Nem, ordinary Gold and
  Awakened Gold dodge only cancel damage if phase setup succeeds. Ordinary/Nem
  and ordinary Gold phase-advancement callbacks run only on natural expiry for
  the same live player session. Ordinary Gold samples its low-health condition
  at the triggering hit and awards at phase expiry as in the source; interrupted
  sessions receive no progress. A later listener may still un-cancel damage
  after the phase starts. Existing legacy visibility or
  phase flags from earlier versions are not guessed or rewritten, and the broad
  unconditional Astra join reveal was removed. Viewers joining during a phase
  are checked on the next tick and
  hidden only if the same phase is still active; they may briefly see the player
  before that check. Visibility ownership is released on viewer logout, with a
  final cleanup attempt at phase expiry if release fails. Self-fired projectiles
  do not trigger ordinary Gold phase. All variants share the existing phase flag, but
  same-plugin visibility effects may still overlap; Paper visibility, reconnect
  and disable behavior need live testing. Other awakened combat effects
  still need porting. Black Flash adds three hearts of damage on a 10% melee
  proc with a 10-second tick cooldown. The cooldown must be scheduled before
  the damage bonus; failed scheduling skips the bonus, and an ambiguous damage
  setter retains the cooldown. Combat notification and visuals wait one tick and
  require uncancelled positive final damage, the same live attacker session and
  world, and a valid living target. Cancelled, lethal, stale or zero-damage hits
  can therefore skip the visual; the already-set cooldown remains even if the
  event is later cancelled or visual scheduling fails. Positive final damage is
  not proof health was lost. Notification and ignition failures do not stop
  later fragment effects. A bounded star/particle animation and
  per-viewer shader display are shared by combat and the operator `/blackflash
  [player|entity-uuid]` visual preview. The effect caps concurrent animations and
  viewers, cleans up displays on interruption, and needs the `astral:fx/vfx_flash`
  resource-pack model. Its thirteen shader frames now advance once per tick,
  including the initial frame shown when the display spawns. The star now has
  randomized source-colored edges and
  interior sparks, plus the source's rising and side dust trails; sampled dust
  skips unloaded chunks. Direction is resampled after the three-tick pause and
  the later sounds use the original impact location; if the source leaves that
  world or disconnects during the pause, the initial direction is retained.
  Visual setup
  and per-animation runtime failures are isolated from combat and other running
  Black Flash animations. Opening and delayed sounds are isolated per cue, so
  one failure does not end the animation. Viewer display setup tracks entities
  inside the spawn callback and confirms the returned display is valid; setup
  and update failures retire only that viewer. Cleanup is best-effort: failed
  removal or an exception before the callback can still leave an unknown
  display, and a cancelled display teleport also removes that display.
  Fault handling and cleanup still require live Paper and plugin-interaction tests.
  Ichor suspends nearby hostile ender
  pearls and wind charges, restoring their prior gravity on release, unload, or
  shutdown; saved recovery markers repair loaded entities after restart. Owners
  and projectiles must be valid and alive; owner death immediately attempts to
  release tracked projectiles, with failed recovery remaining queued. This is
  stricter than the source's online/carry check and needs live death testing. Marker
  writes and gravity transitions are checked, pre-existing markers are recovered
  before reuse, and individual failures and cosmetic effects no longer stop other
  projectiles from being processed. Failed recovery of tracked projectiles remains
  queued for retry while the plugin is active, including projectile recovery
  failures discovered at startup or entity load. These retries share the 256-slot
  cap with active suspensions; when full, an untracked failure must wait for
  another load or acquisition attempt. Non-projectile recovery failures are not
  queued. Repeated failed acquisitions back off for ten seconds. Tracking,
  including pending recoveries, is capped at 256 projectiles.
  Marker/entity saves are not crash-atomic, other plugins can modify gravity or
  markers, and the slowed velocity is not restored; live testing is still needed.
  Midas upgrades dropped apples and carrots one
  tick after an uncancelled drop, only if the same live player session still
  carries Awakened Gold and both owner and valid item entity remain in the
  original world, with the dropped stack unchanged. One-tick claims are capped
  at 512 item entities and cleared on disable; a duplicate claim, full cap,
  pickup, merge, modification, world change, logout or feature disable can skip
  conversion. Custom-metadata items are deliberately skipped to avoid destroying
  plugin data. Scheduling failures skip conversion; an exception during the
  item write is logged as uncertain and is not retried. Equality cannot detect
  a stack changed and later restored, and writes are not crash-atomic.
  Cancellation and item-entity behavior need live protection-plugin testing. The
  existing gem death system recognizes it. Death recovery distinguishes ordinary
  and Awakened Gold and accounts for stack quantities when reconciling drops and
  respawned items. Recovery matches by gem identity, not exact metadata, and its
  backup is in-memory only; live-server and crash behavior still need validation. Player drops and container transfers
  involving an Awakened Gold Gem are blocked, including drag and hotbar/offhand
  swaps; personal crafting inventory rearrangement remains allowed. Gem swapping,
  active abilities and shrines remain incomplete. Snap uses right-click while
  holding an unselected awakened item (not sneaking), locks nearby players' gem
  clicks and hand swaps for 30 seconds, and has a 120-second cooldown. The gem
  click block also cancels player-entity interactions when either hand has a
  named gem; this can block ordinary entity interaction while a gem is in the
  other hand. Hand/event routing and other plugins need live Paper testing. Snap
  applies its gameplay state to all eligible targets before inventory inspection,
  particles, flashes or messages; failures for one target are isolated from the
  others. Targets must be online, valid and alive, in the same world and within
  a finite 12-block spherical distance; excluding dead targets is stricter than
  the source. Gem-list feedback uses the script's uppercase labels and colors.
  Target particle groups request forced visibility, skip unloaded center chunks,
  and run independently; the three opening sounds are also isolated per cue. An
  inventory inspection failure may make the displayed gem list incomplete. It does not suppress passive effects or handlers that ignore
  cancelled events, and live Paper/plugin testing remains necessary.
  Sneak-right-click starts a simplified Gilded Wrath with a 21-tick windup,
  7-block burst, three-heart generic damage, knockback and 50-second cooldown.
  Knockback now requires one confirmed, uncancelled positive-damage event on a
  surviving target still in the same world; ambiguous, nested, cancelled or
  unobserved damage skips the push. This is stricter than the source and needs
  live Paper and protection-plugin testing. Detonation visual failures and one
  target's runtime error no longer stop effects on other targets. Its windup now
  renders the source's 12-frame random disk and nine-frame shrinking four-arm
  spiral before detonation, including gold flecks and white dust. The detonation
  uses the seven-color 110-point randomized burst; individual sampled points
  skip unloaded chunks. Detonation end rods and wax request forced visibility,
  and its four sounds and two particle groups run independently; the firework
  sound occurs before damage, rather than as part of the later dust burst.
  Opening sound failures do not prevent the cast. The
  stationary 40-tick aftermath uses the source's ten 13-point ash rays, random
  jitter, probabilistic secondary flecks and 20 ticks of rising gold sparks.
  Aftermath begins one tick after detonation rather than immediately. Concurrent
  aftermath visuals are capped at 32 (the detonation burst still renders); they
  skip unloaded chunks and stop on logout or plugin disable. Interruption by
  logout/death/world change during windup cancels the burst. Unexpected Wrath
  task failures retire its active slot; failed scheduling retains its cooldown.
  Left-click casts a simplified Rayler beam, advancing 1.1
  blocks per tick to at most 36 blocks with four-heart generic damage once per
  target, an end burst and a 90-second cooldown. It stops at sampled solid blocks
  or unloaded chunks; the latter skips the end burst. Beam knockback is only
  applied after a single confirmed, uncancelled positive-damage event while the
  target remains alive in the same world; ambiguous or cancelled hits skip the
  push. Visual errors no longer stop later beam hits, and failed cast tasks
  release their active slot. Opening, three-tick traveling and end sounds follow
  the source cues and are isolated individually from each other and from beam
  particles, so a particle error does not suppress later sounds. Damage,
  cancellation and scheduler interactions require live Paper testing. The moving beam includes multicolored core
  particles, twin helices and gem-shaped rings. Its casting flare, expanding
  arcs and moving gold front now follow the source particle counts, palettes and
  geometry; sampled dust positions skip unloaded chunks. Its purely visual
  30-tick ending adds three randomized source-shaped gold burst/spike pulses,
  gray and white dust, and colored wake effects. Two ending traces now reuse the
  moving beam's core, twin helices, random flecks and rings rather than a sparse
  approximation. Ending pulses start one tick later than the source; endings are
  capped at 32 concurrent casts, skip unloaded chunks and stop on logout, death,
  world change or plugin disable; they add no damage. Full-length traces are
  substantially denser and need live server performance and visual testing.
  Some other effects remain simplified and need live visual testing. `/changegemselected [goldgem1|goldgem2|fragment]` selects or cycles
  the Awakened movesets and harvested fragments without rebuilding the item.
  The no-argument command also cycles ordinary Gold fragments in harvest order;
  both selection commands retain unrelated item metadata. Ordinary Gold harvest
  and death reset also update a clone instead of rebuilding the item, preserving
  unrelated metadata; ordinary Gold's Puff fragment protects farmland through
  player physical-interaction events without blocking unrelated blocks, and its
  Fire melee proc can ignite non-player entities. Life's undead-hit dust requests
  forced visibility and cannot prevent the configured damage bonus if rendering
  fails. It renders at the saved hit location one tick later only if the event
  remains uncancelled, the listener and victim remain valid, the victim is alive
  in the same world, and the location's chunk is loaded. Thus lethal or
  world-changing hits can lose their visual; the event damage bonus is unchanged.
  Pending-return errors no longer block that player's passive
  refresh, and one player's passive error no longer stops the remaining players'
  refreshes. Individual potion, swimming and Flux-clearing steps are isolated
  within each player's refresh; item or eligibility checks can still skip the
  entire cycle. Live combat and scheduler testing remain necessary. Its Fire/Flux bow procs
  require arrows rather than fireworks and wait a tick for bow-event cancellation.
  Gold Flux charges only the same valid, unembedded arrow in its original world
  while the listener remains active. Up to 512 pending Gold charges are tracked;
  observed arrow-hit or arrow-damage events before the delayed charge discard
  that pending charge, even if later cancelled, so an early hit can miss the
  proc. Hit ordering and reentrant plugin behavior still need live testing. This
  does not remove existing normal Flux or vow charges. The ordinary
  Speed fragment's swimming Dolphin's Grace can be configured with
  `gold-gem.ordinary-fragments.dolphin-barefoot-seconds` and
  `dolphin-boots-seconds` (no boots, or boots without Depth Strider). The source
  provides no durations, so these default to null/off; existing
  `bcfg::goldgem::dur-every02second-1` and `-2` variables take precedence.
  Durations outside 0.05–60 seconds or otherwise invalid are skipped. The
  existing Dolphin's Grace toggle and swimming check still apply; an already
  applied effect expires normally when eligibility is lost. Existing configs
  may need the keys added manually. Live swimming, potion and protection-plugin
  testing is needed. Ordinary Gold Flux conduction now
  applies to entity targets, not just players, and tracks target UUIDs rather
  than retaining entity references. The ordinary source supplies no defaults
  for Life undead bonus or Flux conduction: configure the numeric
  `gold-gem.ordinary-fragments.life-undead-bonus`, `flux-conduction-step`, and
  optionally `flux-conduction-max` in config.yml (existing configs may need
  these keys added). Null leaves the bonus/step off and the max unlimited;
  existing `bcfg::goldgem::goldgem-*` variables take precedence, including when
  invalid. Awakened Gold's source defaults of 0.5, 0.5 and 4 are optional
  examples, not ordinary Gold defaults. A configured max may be exceeded by
  one step as in the source. Negative, non-finite or overflowing settings are
  skipped. Ordinary Gold calculates the damage bonus during the event, then
  commits its target and stack one tick later only for an uncancelled positive
  final-damage event, the same live attacker session/world and unchanged saved
  values and revision. Simultaneous hits using one prior state may all receive
  the same calculated bonus, but at most one advances the stack. A scheduling
  failure can leave the event bonus without a stack update; the two temporary
  variable writes are not atomic and a failed write can leave partial state.
  Value comparisons cannot detect an external change that is later reverted,
  and final event damage does not prove health was lost. Live combat and
  protection-plugin testing is needed. Normal and harvested Gold Flux arrow
  charges are now keyed to the individual arrow instead of the shooter: an
  uncharged arrow cannot consume another arrow's charge. Marks are in-memory,
  expire after two minutes, are capped at 4,096 and clear shortly after impact;
  the cap or expiry can suppress a proc. The existing Flux damage effect and
  later-cancellation behavior have not otherwise been rewritten. Live testing
  must verify Paper's projectile-hit/damage event ordering. A stacked ordinary Gold Gem cannot initiate a harvest, and
  Awakened Gold is never used as the ordinary harvest destination. When no
  ordinary Gold is carried, an Awakened Gold Gem can also harvest missing fragments.
  This uses the existing `gold-gem.harvest` copy/steal, return, lock and broadcast
  settings rather than the source's unconditional removal; unlike ordinary Gold,
  its harvest does not use the `/victim` whitelist. A single gem is required in
  the selected destination slot. Changes preserve the awakened item's metadata.
  Live combat and persistence testing are needed.
  Selected fragments use existing gem handlers where implemented; full ability
  parity is not guaranteed. Set 2 right-click marks a living
  target for six seconds with a 45-second cooldown, the source's moving particle
  arcs and rings, and periodic beacon sound. Mark particles request forced
  visibility and skip positions in unloaded chunks. Mark visuals are capped at 32;
  hitting that cap or a visual failure no longer prevents or removes the mark,
  and failed visual tasks release their slot. When the cap prevents a visual,
  the caster is told the mark is still active. Live scheduler and targeting
  testing remains necessary. Set 2
  left-click starts a partial Prophet's Ladder, preferring that mark then an aimed
  or nearby target. Both abilities reject invalid, dead, self or different-world
  aimed/nearby candidates; the aimed distance uses Paper's target-entity query,
  and nearby selection requires a finite in-radius distance. The active mark
  retains priority without an additional distance limit, as in the source. These
  checks do not make targeting protection- or trust-aware. Ladder deals one heart
  and 100 armor durability damage per piece each second for three seconds, with a
  120-second cooldown. It now uses the
  source's public column and target-only interior display, a 120-particle opening
  shockwave, and four dust points every two ticks on the source's 1.8-block-radius
  column (0–6 blocks high). Opening and column dust request forced visibility
  and skip positions in unloaded chunks. Opening sounds and particles are
  isolated from one another. Retraction and its sound now occur one tick after
  the final pulse, followed by the source's eight-tick display cleanup delay;
  interruption can still remove the display sooner. Ladder opening sounds now
  follow the source order; its opening and pulse cues and Beast's opening cues
  are isolated individually so a failed sound does not suppress later sounds.
  Beast's periodic beacon sound is also isolated, so a sound failure does not
  stop its particle task. A particle failure disables remaining particles for
  that cast but permits its periodic sounds to continue. The beacon remains
  tied to the bounded visual task: a visual cap, scheduling failure or another
  task failure suppresses subsequent cues.
  Randomness and presentation still need live testing. Display setup tracks
  entities inside their spawn callbacks, requires the target chunk to be loaded,
  and confirms the public display and, for player targets, the private display.
  On setup failure it attempts to remove both; an exception before the callback
  or failed cleanup can still leave an unknown display. Display, particle
  and sound failures are isolated from subsequent damage pulses; cancelled or redirected
  display teleports remove the affected display. Logout/death/world change
  cancels and removes its displays. Additional armor wear is applied only after
  a single observed, uncancelled positive-damage event is confirmed as the
  target's last damage event, the target survives, and each armor piece still
  exactly matches its pre-hit snapshot. Reentrant, cancelled, lethal, unobserved
  or changed-armor cases skip extra wear, so armor may wear less than in the
  source (including if normal damage changes its durability). This conservative
  protection behavior requires live Paper and protection-plugin testing. Snap's
  resource-pack fullscreen flash is also shown to the caster and affected players;
  Snap reports recognized gem types in the affected players' inventories. Requires
  live-server testing.

- `Dev/blissdev.sk`: Golden Dream world management now supports explicit
  `/blissdev goldendream world create|status|tp|leave [player]`. A new world uses
  normal generation; existing worlds are not intentionally modified. Unlike the
  source, it is not automatically loaded/created, the optional bot commands are
  not implemented, and a missing return does not fall back to the main world.
  Spawn and return checks cannot detect every hazard. Live world-manager and
  teleport-plugin testing remains outstanding. Optional startup loading of
  existing canonical Awakening and Golden Dream folders is available through
  `world-loading.awakening` and `world-loading.golden-dream` (both default
  false). It requires `level.dat`, never creates missing worlds, and does not
  discover differently named world folders. Awakening uses this plugin's void
  generator settings; generation of unexplored chunks and world-manager
  compatibility require backup and live testing.

- `Gold gem/gold.sk` operator `/testsky` uses the source paper model 570 and
  scale, but now creates a nonpersistent, time-limited display. The duration
  defaults to 10 seconds (`gold-gem.test-sky-duration-seconds`), or the existing
  numeric Skript variable `bcfg::goldgem::len-testSky-1` if set; it is bounded
  to 1–60 seconds. One preview per operator and eight globally are allowed.
  Previews are removed on expiry, logout, world unload or feature disable. The
  position 40 blocks above the operator must be finite, within world height and
  in a loaded chunk. Failed display setup or expiry scheduling attempts cleanup;
  an exception before the spawn callback or failed removal can still leave an
  unknown entity. They may be visible to other nearby players and require the resource pack. Old
  persistent displays created by earlier versions are not automatically deleted.
  Spawn cancellation, cleanup and appearance require live Paper testing.

- Decorative `gemshrine.sk` shrines are partially ported: operator `/gemshrine`
  can create, recolor, move, list and remove persistent particle shrines. List
  reports each saved colour, world and coordinates, flags Awakening-managed
  entries, and identifies missing worlds or invalid locations. The dust ring
  uses the source's 1.1 particle size. Numeric saved colours must be finite,
  integral and within the RGB range; imported comma-separated source colours
  remain supported. Rendering skips non-finite or out-of-bounds saved positions,
  runs only near players in loaded chunks, and isolates an individual shrine's
  render failure from the others. Outline and ring samples skip unloaded
  neighboring chunks. Dust and cloud rings now use the source's one-based
  sample order, a cyclic shift of the same full ring geometry. Commands validate names and colours and cap
  new shrines at 128; existing imported records are not deleted or migrated.
  Live visual testing is still needed. `/awakening shrines` supports source pedestal
  defaults, world selection, place/list/add/set/reset/clear and height/ring
  offsets, without deleting independently managed shrines. Set the loaded world
  with `/awakening shrines world` while standing in it, then use `place`. This
  same world selection also controls `/awakening tp` and the Awakening ritual;
  it does not change a saved arrival. Canonical world creation and schematic
  build preserve a different configured world and existing cross-world/manual
  arrival. Build still pastes only into `bliss_awakening` and skips managed shrine
  placement when a different world is configured. `/awakening status` identifies
  the configured and arrival worlds. These behaviors need live-world testing.
  `/awakening create` loads or creates a void world; new worlds get a small safety
  platform. `/awakening build [filename]` (also `/blissdev awakening build`)
  uses an installed FAWE or WorldEdit
  plugin and loads the actual schematic from its schematics directory, using the
  source's centered paste at minimum Y 40 and skipping air. It can overwrite
  blocks; an existing or failed build requires `confirm` to retry. Missing files
  or disabled FAWE/WorldEdit are now reported before starting a paste or marking
  it incomplete for both Awakening and Control Room. Pasting is not
  rollback-safe and automatic removal is intentionally unavailable. Arrival and
  return commands check world height, world border, clear space and solid footing;
  they do not guarantee protection from all hazards. If an existing world has no
  arrival, operator `/awakening tp spawn` uses its world spawn only if these checks
  pass, without saving it; `/awakening set` saves the player's current location.
  Missing-world errors now suggest `/awakening create` (or loading the configured
  custom world). Cancelled or redirected teleports do not overwrite return state.
  World-manager, teleport-plugin and spawn-safety testing is still needed. `/awr` links the ritual to managed shrines or manual beam
  points and converts a single fully harvested dormant Gold Gem after 646 ticks.
  Beam points resolve from manual overrides, managed pedestals, loaded gem item
  displays, shrine-tagged displays, then a fallback ring. `/awr status` reports
  the resolved coordinates and source; unloaded displays are not force-loaded.
  Its input remains in the same inventory slot until one final replacement, so
  interruption aborts without escrow or item recovery. The final replacement now
  claims the player's UUID before writing and verifies the exact resulting slot;
  an ambiguous result stops automatic retries and requires operator review.
  `/awr review [uuid]` lists claims and their recorded slot; after checking the
  player's inventory, saved data and nearby drops, `/awr clear <uuid> confirm`
  clears a claim without granting or restoring anything. An uncertain write is
  also quarantined in memory if persistence fails. Claims use asynchronous
  variable persistence and are **not crash-atomic** with player inventory saves;
  crashes may still lose or duplicate items, and live Paper/plugin testing is
  required. The drop trigger now runs before this plugin's no-dupe drop guard,
  fixing a conflict that previously prevented normal Gold Gem Q-drops from
  starting the ritual. Other gem drops remain protected; the ritual respects
  earlier cancellations and warns if another protection blocks an otherwise
  eligible drop. World, distance and input failures now provide player feedback.
  It cancels the physical drop, checks that cancellation remains in place and
  starts only after the item returns to its slot. Plugins that change event
  cancellation later can still interfere; live Paper and protection-plugin
  testing is required. A temporary
  display follows the source's arrival, hover, transformation and return timings,
  with end-rod, gold-dust and intermittent wax trails sampled every two ticks.
  Cancelled or redirected display teleports remove the visual without cancelling
  the ritual. A reduced final burst and sounds play only after a confirmed slot
  replacement, unlike the source's pre-award burst. The Awakening ritual also
  shows up to eight temporary orbiting gem displays
  from loaded shrine item displays during ticks 130–311, with colored dust
  fallback, timed sounds and bounded milestone bursts. Bounded approximations of
  the source's shells, rings, colored trails, vortex and gold rain run at reduced
  density; vortex, rain and final ring include source-inspired wax, dust and
  end-rod accents. Rain wax is sampled every twelve ticks. Generated point effects
  skip unloaded chunks. Displays are
  nonpersistent and removed on completion, interruption or an unloaded destination.
  Visual failures stop the effects without deliberately interrupting the item
  transaction. Shrine beams use the source's gem order, staggered timings and
  colors, with bounded-density particles, a colored leading-tip burst while the
  beam grows, and a 40% end-rod spark chance per rendered two-tick sample.
  Beam points, tips and sparks skip unloaded chunks; end swirls include the
  source's end-rod accent at reduced cadence and remain simplified. Full source
  cinematic parity and reward-command override remain unimplemented; live-server
  testing is still needed.
  The Awakening sky display uses `skyboxes:sky_10` and the source color/radius
  settings. It requires the resource pack; `/awakening sky build|clear` manages
  it, and a built dimension restores it when loaded. All of this needs live-server testing;
  pedestal adjustments require `place` to apply.

- The Control Room has an explicit FAWE/WorldEdit build path using the updated
  default `control_room_bliss_not_the_best.schem`: `/assessment controlroom
  build schem`. `/assessment controlroom schem <filename>` selects another file.
  The existing native/NBT `build` path remains unchanged. Operators can use
  `/controlroom tp` to teleport to the fixed native Control Room center in
  `bliss_controlroom` at `(0.5, 73, 0.5)`, independently of `/crspawn`. It
  requires a player operator and checks the loaded world, generated chunk,
  border, height, passable feet/head space and solid footing; these checks do
  not cover every hazard. It does not create a world or build a room and reports
  cancelled or redirected teleports. A differently positioned schematic may not
  have a safe floor at this fixed point. Live testing remains needed. The updated Potion
  Limit station includes Glowing in its selectable effects. Potion and
  enchantment station cap settings are stored but **not enforced** by the current
  Java port; station-open and save messages, broadcasts and Control Room status
  now explicitly say so. Other legacy progression enchantment restrictions are
  separate and unchanged. See `docs/schematic-inventory.md` for
  reported filenames and unresolved mappings. Live testing is outstanding.

### Gem binding-vow core (partial)

`/gemvow` assigns/removes one of the seven updated gem vows without overwriting linked or custom vows. `/vow` (aliases `/gemvows`, `/vowbinds`) lists abilities and supports command casting, trigger assignment and reset. Fire's Fireball, Flux's Kinetic Burst, Kinetic Overdrive, single-target Ground, Charge and Watt Deposit, Puff's Dash, Breezy Bash and Group Breezy Bash, Speed's Terminal Velocity, Blur, Storm and Max Storm, Strength's Bounty Hunter, Frailer, Nullify and Chad Strength, and Wealth's Item Lock, Unfortunate, Rich Rush, Amplification and Pockets are available through this interface; the remaining 9 abilities are explicitly marked unavailable and cannot be assigned to triggers. Puff's fall, trample and sculk guards and input-based double jump, Speed's swimming Dolphin's Grace and Strength's Bloodthorns vow passives are implemented under their existing configuration toggles. The source dialog is represented by clickable chat. Trigger events and interactions with existing gem skills require live-server testing; assignment requires online players. Wealth vow XP doubling, bonus ore drops, ancient-debris scrap conversion and critical/sprinting armor wear are implemented. Life vow saturation, apple absorption, undead damage, wither immunity and sneaking bonemeal are implemented; Fire vow melee and bow-arrow ignition and Flux vow charged-creeper immunity, refreshed Flow State and charged-arrow proc are also implemented; Fire pickup smelting is implemented; other gem-vow passives remain incomplete. Fire vow pickup smelting skips customized input, defers to the existing gem handler when holding a Fire gem, and caps conversion at uncancelled pickup quantities and net inventory gains; quick inventory changes may therefore leave some pickups unsmelted. Charged vow arrows have a 15% proc and use a per-projectile marker that expires after 60 seconds. Vow-only bonus damage is added to the damage event and its lightning/stun wait until cancellation is resolved, so armor can mitigate it unlike the source. Existing gem procs retain their direct health adjustment and can overlap with vow procs; protection-plugin and live-server testing remain necessary. Flux Flow reuses the gem system’s movement, melee and cleanup logic and clears slowness, hunger and weakness once per second; it avoids persisting the source’s `fluxDrop` flag and expires through the shared 60-tick timer after the vow is lost or disabled. Ignition uses the existing gem port’s eight-second duration and occurs one tick after uncancelled damage or shooting; wielding a Fire gem can also roll its independent ignition passive. Bonemeal runs one tick after an allowed main-hand interaction, checks the target has not changed, and uses the server bone-meal API; protection-plugin compatibility and interaction with normal gem bonemeal need live testing. The Life heart-changing abilities remain unavailable pending safe restoration and interactions with other max-health systems. Puff abilities reuse the existing gem implementation, including its velocity and area-effect behavior; single-target Bash currently requires a player, and double-jump input and protection-plugin interactions need live testing. Nullify and Chad use the existing Strength implementation (Nullify currently affects players only, and Chad counts critical hits); live-server parity remains unverified. Frailer targets enemy players and uses per-cast transient armor modifiers, cleaned up on expiry, death, disconnect and plugin disable rather than resetting armor base values. Non-player targets are not yet supported. Bounty uses the existing tracked target-picker/deposit implementation, and Pockets uses the shared persisted Wealth inventory. Rich Rush uses the existing Wealth drop implementation and its 10-minute energy-10 cooldown. Item Lock and Unfortunate share the 70-second cooldown; Amplification shares the Rich Rush key with a 3-minute vow cooldown and uses the existing enchantment restoration system. Unfortunate currently targets players only, Ancient debris converts only when a normal block-drop event contains items (not when a drop is blocked), and bonus ore drops copy the actual event drops instead of recalculating them; these protection-conscious differences need live-server testing. Blur reuses the existing optional Citizens/SkinsRestorer integration and its current cooldown behavior; Max Storm initializes and casts on first use rather than requiring the source script's second invocation.

Flux vow Charge and Watt Deposit share the existing Flux charging and deposit state. Deposit inventories use an owner-specific holder instead of a changing title; settlement is single-use, custom-metadata items are returned instead of consumed as fuel, and open deposits are settled on feature disable. Deposit behavior, interaction with concurrent balance changes, and Flow charging still need live-server testing; persistence remains write-behind rather than crash-atomic.

Fire vow Fireball shares the Fire gem charging display, charge-scaled projectile, and one-minute cooldown, with same-tick gem/vow dispatch deduplication and cleanup on death, disconnect, disable, or loss/disable of the vow. Unlike the source, vow launches do not grant two ticks of global invulnerability; Fire gem launches retain their existing behavior. Live-server and protection-plugin testing are outstanding.

Flux vow Kinetic Burst uses a separate, rolling 15-second ledger of damage received while the vow is active, clears it on casting, death, disconnect and disable, and shares the 31-second gem cooldown. Unlike the source, damage goes through Bukkit’s cancellable damage pipeline and armor; only living untrusted targets actually damaged are knocked back, and zero-charge casts do not push. This avoids bypassing combat protections and preserves other gem state, but needs live-server testing.

Flux vow Kinetic Overdrive has a two-minute cooldown. Without a target, trusted players within four blocks receive the shared 60-tick Flow State without resetting movement or accumulated Flow counters. With a living untrusted target, the target and nearby untrusted players are linked for 30 seconds to that caster alone. Linked attacks build damage points and linked mining builds Haste points; points, event cancellation and link cleanup are tracked separately from the gem's global flags. Bonuses use cancellable damage events, do not strip existing Haste at expiry, and expire on disconnect, death, disabling or loss of the vow. Overlap with the separate gem Overdrive and live-server/protection-plugin behavior need validation.

Flux vow Ground is a protection-conscious partial port: it requires positive stored charge and damages a single untrusted living target through Bukkit’s damage pipeline, then stuns only that target if damage actually lands. The source’s inventory shuffle and area stun are deliberately omitted. Captured charge is reserved after the five-tick delay and refunded when no damage lands; charge gained meanwhile is retained. It shares the 30-second Energy Beam cooldown and needs live-server testing; persistence is not crash-atomic.
