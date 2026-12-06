# ZenithProxy Auto Enchant

A ZenithProxy plugin that runs an anvil enchanting workshop unattended: it reads its jobs from item frames, withdraws equipment in batches, cleans off-order enchantments on a grindstone, fetches exactly the enchantment books the batch still needs, merges them against the live anvil preview, farms XP with the proxy's own KillAura, and unloads the finished pieces.

Target: Minecraft Java 1.21.4 (`gradle.properties: mc`, a 1.21.11 preset dataset is also bundled) on ZenithProxy 3.8.1+, built with Java 25.

## How the workshop is laid out

Everything is declared by item frames; no coordinates have to be typed in. A frame first tries the block it is mounted on, then the first container **below** it (chest, trapped chest, barrel or shulker box, up to 8 blocks down).

| Frame holds | Meaning |
| --- | --- |
| A damageable piece of equipment (enchanted or named) | A job template. Its enchantments become the target set and its name becomes the rename target. **The frame is the switch**: on the platform = job enabled, taken down = disabled but never deleted. |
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
autoEnchant batchOrder step      # advance the whole batch one merge step at a time
autoEnchant on
autoEnchant                      # live status
```

Start with `enabled` off and a test world: this plugin moves real items through real anvils.

## Commands

- `autoEnchant on|off`, `scan`, `list`, `stations`, `stats`, `stats reset`, `debug`
- `autoEnchant add <id> <item> <inputPos> <outputPos>`, `del <id>`, `clear`
- `autoEnchant set <id> on|off | inputItem <item> | inputItemChest <x> <y> <z> | outputChest <x> <y> <z> | postEnchantStore <none|to_restock|to_overflow>`
- `autoEnchant set <id> outputEnchants add|del|clear|list`
- `autoEnchant batchSize <n>`, `batchOrder <row|step>`
- `autoEnchant experienceSource <none|kill|exp>`, `killWindow <ticks>`, `killGap <ticks>`, `killMinKills <n>`, `ExpFarmSpot <x> <y> <z>`
- `autoEnchant repair on|off`, `repairTimeout <seconds>`
- `autoEnchant grindstone <x> <y> <z>`, `anvil <x> <y> <z>`, `anvilChest <x> <y> <z>`, `craftingTable <x> <y> <z>`, `anvilRestock <stacks>`
- `autoEnchant scanRange <horizontal> <vertical>`
- `autoEnchant actionDelay|restartDelay|openRetry|waitForInteractTimeout <ticks>`
- `autoEnchant renameOnly on|off`, `logTradeStatusToDiscord on|off`

## Configuration

`plugins/config/Auto Enchant.json`, edited through the commands above (the proxy loads plugin config at startup). Jobs live in an `enchants` map keyed by item id; book chests in `enchantBook`; the batch, XP and timing knobs sit at the top level. See [design.md](design.md) §3 for the full field table and an example.

## How it works, in one paragraph

A batch is topped up to `batchSize` counting every piece already carried. All pieces are compared with the template first, and those carrying anything outside it are ground blank in a single grindstone window. Books are then withdrawn per step of the wiki merge tree — only the enchantment types the batch's current step still needs, at most `free slots - 1`, one whole type or none. Every merge is checked against the server's preview (cost, result enchantments, name); a piece that cannot be aligned with the tree goes to the semi-finished side instead of being re-ordered by hand. XP comes from the proxy's KillAura in short kill windows, and only its `enabled` flag is touched. A workflow that has nothing to do — a missing book chest, an empty pickup chest, every job waiting for a book — keeps the aura on and clears the mobs at the exp spot until the wait is over. A required book that no known chest supplies is different: the batch re-searches every book chest the platform knows for five full rounds, then unloads to the deposit chest and the job is switched off with its template still hanging. Stock the book and run `autoEnchant set <id> on` (or hang the book's frame) to bring the job back. Jobless stacks the bag is carrying — junk from an old pickup, an item of a deleted job — are unloaded to the deposit chest when space runs short, so a stale stack cannot starve the next book withdrawal. Finished pieces stay in the bag until the batch is done; damaged ones carrying Mending are then swapped through the offhand one at a time while the aura clears the exp spot (`repair on`, `repairTimeout`), so the batch is unloaded repaired in one pass. The bot's own AutoTotem and AutoMend are switched off for that pass and handed back after it.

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
