# ZenithProxy Auto Enchant

A ZenithProxy plugin that runs an anvil enchanting workshop unattended: it reads its jobs from item frames, withdraws equipment in batches, cleans off-order enchantments on a grindstone, fetches exactly the enchantment books the batch still needs, merges them against the live anvil preview, farms XP with the proxy's own KillAura, and unloads the finished pieces.

Target: Minecraft Java 1.21.4 (`gradle.properties: mc`, a 1.21.11 preset dataset is also bundled) on ZenithProxy 3.8.1+, built with Java 25.

## How the workshop is laid out

Everything is declared by item frames; no coordinates have to be typed in. A frame first tries the block it is mounted on, then the first container **below** it (chest, trapped chest, barrel or shulker box, up to 8 blocks down).

| Frame holds | Meaning |
| --- | --- |
| A damageable piece of equipment (enchanted or named) | A job template. Its enchantments become the exact target set and its name becomes the rename target. A scan enables the job while its template is on the platform and disables it in place when the template is taken down - a job is never deleted, so hanging the template back restores it. |
| Blank equipment (no enchantments, no name) | Only says where that item type is picked up; never creates or toggles a job. |
| An enchanted book | The supply chest for that enchantment (`sharpness`, `mending`, …). |
| An anvil (any damage stage) | The anvil restock chest. It may hold finished anvils, or iron blocks/ingots/nuggets; iron is crafted into an anvil at the nearest crafting table. |
| Redstone dust | The shared pickup chest (blanks go in here). |
| Redstone block | The shared deposit chest (finished, half-done and failed pieces). |

One item type can hang **several templates with different target sets** — the guide ships `sword.all` and `sword.no_fire_knockback`, for instance. Each becomes its own job with its own books, and the frames are tried **left to right (lower x first)**: the preferred plan runs until one of its books is missing, then the next template of that item takes over; the preferred plan comes back on its own once the book is restocked. Identical target sets are not a second plan: that is reported as a duplicate frame.

A frame that is empty or holds anything else is decoration and is ignored.

## Quick start

```
autoEnchant scan                 # find stations, book frames and job frames
autoEnchant list                 # what was found, and what each job still needs
autoEnchant on
autoEnchant                      # live status
```

Start with `enabled` off and a test world: this plugin moves real items through real anvils.

## Commands

- `autoEnchant on|off`, `scan`, `list`
- `autoEnchant add <id> <item> <inputPos> <outputPos>`, `del <id>`, `clear`
- `autoEnchant set <id> on|off | <enchantItem> | inputItemChest <x> <y> <z> | outputChest <x> <y> <z>`
- `autoEnchant set <id> outputEnchants add|del|clear|list`
- `autoEnchant batchSize <n>` (always follows the scanned tree step order)
- `autoEnchant experienceSource <none|kill|exp>`, `killWindow <ticks>`, `killGap <ticks>`, `killMinKills <n>`, `ExpFarmSpot <x> <y> <z>`
- `autoEnchant grindstone <x> <y> <z>`, `anvil <x> <y> <z>`, `anvilChest <x> <y> <z>`, `craftingTable <x> <y> <z>`, `anvilRestock <stacks>`
- `autoEnchant scanRange <horizontal> <vertical>`
- `autoEnchant actionDelay|restartDelay|openRetry|waitForInteractTimeout <ticks>`
- `autoEnchant renameOnly on|off`, `logTradeStatusToDiscord on|off`

## Configuration

`plugins/config/Auto Enchant.json`, edited through the commands above (the proxy loads plugin config at startup). Jobs live in an `enchantTasks` map keyed by task id; book chests in `enchantBook`; the batch, XP and timing knobs sit at the top level. See [design.md](design.md) §3 for the full field table and an example.

## How it works, in one paragraph

A batch is topped up to `batchSize` counting every piece already carried. Every retrieved piece is classified once: cursed equipment (binding/vanishing) is never ground or enchanted and joins the unload queue; a blank piece is enchanted as it is; a piece already exactly matching the template (all target enchantments at the exact levels, nothing extra or missing) goes straight to the enchant queue; so does a piece standing on one of the template's merge steps (the set the plan produces after a step, at the exact levels), which resumes from that step. Anything else joins one disenchant queue. Pieces already in the bag when a batch is formed (startup, a re-enabled module, work left behind by an earlier trip) go through the same check before the first book is fetched. The comparison is made along the merge tree's step order and only when the piece is retrieved, so the intermediate pieces the batch itself enchants are never ground again; a piece that turns up outside the step order after the batch entered its enchant phase (for example a missing book left it mixed) joins the batch's unload queue instead of being ground a second time. The whole disenchant queue is ground blank in a single grindstone window, then the batch walks the wiki merge tree step by step. Books are withdrawn per step — only the enchantment types the batch's current step still needs, at most `free slots - 1`, one whole type or none. Every merge is checked against the server's preview (cost, result enchantments, name); a piece that cannot be aligned with the tree goes to the semi-finished side instead of being re-ordered by hand. XP comes from the proxy's KillAura in short kill windows, and only its `enabled` flag is touched. A workflow that has nothing to do — an empty pickup chest, a pickup chest temporarily out of reach, no enabled task — keeps the aura on and clears the mobs at the exp spot until the wait is over. A required book that no known chest supplies is different: a post-scan audit opens every known book chest, and only the piece that needs the missing book joins the batch's unload queue — the task stays enabled and in the picker's rotation, and the periodic recheck brings it back as soon as the book is restocked. Cursed and missing-book pieces leave with the batch's single closing unload trip. Jobless stacks the bag is carrying — junk from an old pickup, an item of a deleted job — are unloaded to the deposit chest when space runs short, so a stale stack cannot starve the next book withdrawal. Finished pieces stay in the bag until the batch is done; damaged ones carrying Mending are then swapped through the offhand one at a time while the aura clears the exp spot (`repairMendingBeforeUnload`, `repairMendingTimeoutSeconds`), so the batch is unloaded repaired in one pass. The bot's own AutoTotem and AutoMend are switched off for that pass and handed back after it.

The reasoning behind these rules, the measured numbers (15.4 s per piece, where the time goes, why an open click sometimes needs a retry) and the full state machine are in [design.md](design.md).

## Build

```
./gradlew build          # Linux / macOS
gradlew.bat build        # Windows
```

The plugin jar lands in `build/libs/`. Deployment is not part of the repository: `deploy.sh` reads `ZP_HOST` / `ZP_PLUGINS_DIR` from the environment or from a git-ignored `deploy.local.sh`.

## License

GNU Affero General Public License v3.0 (AGPL-3.0), see [LICENSE](LICENSE).

This plugin runs as part of a Minecraft proxy that users interact with over a network. Under AGPL-3.0, if you modify it and let others use the modified version over a network, you must offer them the corresponding source code.
