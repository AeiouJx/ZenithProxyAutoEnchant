package org.example.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.zenith.Proxy;
import com.zenith.command.api.Command;
import com.zenith.command.api.CommandCategory;
import com.zenith.command.api.CommandContext;
import com.zenith.command.api.CommandUsage;
import com.zenith.command.brigadier.CustomStringArgumentType;
import com.zenith.feature.player.World;
import org.example.AutoEnchantConfig;
import org.example.module.AutoEnchantModule;

import java.util.List;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.zenith.Globals.MODULE;
import static com.zenith.command.brigadier.BlockPosArgument.blockPos;
import static com.zenith.command.brigadier.BlockPosArgument.getBlockPos;
import static com.zenith.command.brigadier.CustomStringArgumentType.wordWithChars;
import static com.zenith.command.brigadier.RegistryDataArgument.enchantment;
import static com.zenith.command.brigadier.RegistryDataArgument.getEnchantment;
import static com.zenith.command.brigadier.TimeArgument.time;
import static com.zenith.command.brigadier.ToggleArgumentType.getToggle;
import static com.zenith.command.brigadier.ToggleArgumentType.toggle;
import static org.example.AutoEnchantPlugin.PLUGIN_CONFIG;
import static org.example.module.AutoEnchantModule.EquipmentType;

public class AutoEnchantCommand extends Command {
    @Override
    public CommandUsage commandUsage() {
        return CommandUsage.builder()
            .name("autoEnchant")
            .category(CommandCategory.MODULE)
            .description("Enchant the items displayed in frames, one job per enchantItem")
            .usageLines(
                "on/off",
                "add <id> <enchantItem> <inputItemChestPos> <outputChestPos>",
                "del <id>",
                "clear",
                "list",
                "set help",
                "waitForInteractTimeout <ticks>",
                "logTradeStatusToDiscord on/off",
                "actionDelay <ticks>",
                "restartDelay <ticks>",
                "openRetry <ticks>",
                "experienceSource <none/kill/exp>",
                "renameOnly on/off",
                "ExpFarmSpot <x> <y> <z>",
                "grindstone <x> <y> <z>",
                "anvil <x> <y> <z>",
                "anvilChest <x> <y> <z>",
                "craftingTable <x> <y> <z>",
                "killWindow <ticks>",
                "killGap <ticks>",
                "killMinKills <kills>",
                "scan",
                "scanRange <horizontal> <vertical>",
                "anvilRestock <stacks>",
                "batchSize <count>"
            )
            .build();
    }

    @Override
    public LiteralArgumentBuilder<CommandContext> register() {
        return command("autoEnchant")
            .then(argument("toggle", toggle()).executes(c -> {
                PLUGIN_CONFIG.enabled = getToggle(c, "toggle");
                MODULE.get(AutoEnchantModule.class).syncEnabledFromConfig();
                c.getSource().getEmbed()
                    .title("Auto Enchant " + toggleStrCaps(PLUGIN_CONFIG.enabled));
            }))
                .then(literal("add").then(argument("id", wordWithChars())
                    .then(argument("enchantItem", enumStrings(EquipmentType.values())).then(argument("inputItemChestPos", blockPos())).then(argument("storeChestPos", blockPos())).executes(c -> {
                        var id = getString(c, "id");
                        var enchantItem = getString(c, "enchantItem");
                        var inputItemPos = getBlockPos(c, "inputItemChestPos");
                        if (World.isChunkLoadedBlockPos(inputItemPos.x(), inputItemPos.z())) {
                            var inputChestBlock = World.getBlock(inputItemPos);
                            c.getSource().getEmbed()
                                .addField("Block At Input Pos", inputChestBlock.name());
                        }
                        var storeChestPos = getBlockPos(c, "storeChestPos");
                        if (World.isChunkLoadedBlockPos(storeChestPos.x(), storeChestPos.z())) {
                            var storeChestBlock = World.getBlock(storeChestPos);
                            c.getSource().getEmbed()
                                .addField("Block At Output Pos", storeChestBlock.name());
                        }
                        var enchantTask = new AutoEnchantConfig.EnchantTask();
                        enchantTask.item = AutoEnchantConfig.shortId(enchantItem);
                        enchantTask.inputItemChest = inputItemPos;
                        enchantTask.outputChest = storeChestPos;
                        inEventLoop(() -> {
                            PLUGIN_CONFIG.enchantTasks.put(id, enchantTask);
                            MODULE.get(AutoEnchantModule.class).onEnchantListChange();
                        });
                        c.getSource().getEmbed()
                            .title("Enchant Added")
                            .description(printEnchant(id, enchantTask));
            }))))
            .then(literal("set")
                .then(literal("help").executes(c-> {
                    List<String> setCommands = List.of(
                        "set <id> on/off",
                        "set <id> <enchantItem>",
                        "set <id> inputItemChest <x> <y> <z>",
                        "set <id> outputChest <x> <y> <z>",
                        "set <id> renameName set <name> | clear",
                        "set <id> outputEnchants add <enchantment> <level>",
                        "set <id> outputEnchants del <enchantment>",
                        "set <id> outputEnchants clear | list"
                    );
                    c.getSource().getEmbed()
                        .title("Enchant Settings")
                        .description(setCommands.stream().map(a -> "`" + a + "`").reduce((a, b) -> a + "\n" + b).orElse(""));
                    c.getSource().getData().put("list", true);
                }))
                .then(argument("id", wordWithChars())
                    .then(argument("enchantToggle", toggle()).executes(c-> {
                        var id = CustomStringArgumentType.getString(c, "id");
                        if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                            c.getSource().getEmbed()
                                .title("Enchant ID Not Found")
                                .addField("Enchant ID", id)
                                .description(printAllEnchants());
                            c.getSource().getData().put("list", true);
                            return ERROR;
                        }
                        var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                        enchantTask.enabled = getToggle(c, "enchantToggle");
                        c.getSource().getEmbed()
                            .title("Trade " + toggleStrCaps(enchantTask.enabled))
                            .description(printEnchant(id, enchantTask));
                        inEventLoop(() -> {
                            MODULE.get(AutoEnchantModule.class).onEnchantListChange();
                        });
                        return OK;
                    }))
                    .then(argument("enchantItem", enumStrings(EquipmentType.values())).executes(c-> {
                        var id = CustomStringArgumentType.getString(c, "id");
                        if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                            c.getSource().getEmbed()
                                .title("Enchant ID Not Found")
                                .addField("Enchant ID", id)
                                .description(printAllEnchants());
                            c.getSource().getData().put("list", true);
                            return ERROR;
                        }
                        var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                        var enchantItem = getString(c, "enchantItem");
                        enchantTask.item = AutoEnchantConfig.shortId(enchantItem);
                        inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                        c.getSource().getEmbed()
                            .title("Enchant Item Set")
                            .description(printEnchant(id, enchantTask));
                        return OK;
                    }))
                    .then(literal("inputItemChest").then(argument("inputItemChest", blockPos()).executes(c -> {
                        var id = CustomStringArgumentType.getString(c, "id");
                        if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                            c.getSource().getEmbed()
                                .title("Enchant ID Not Found")
                                .addField("Enchant ID", id)
                                .description(printAllEnchants());
                            c.getSource().getData().put("list", true);
                            return ERROR;
                        }
                        var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                        var inputItemChest = getBlockPos(c, "inputItemChest");
                        if (World.isChunkLoadedBlockPos(inputItemChest.x(), inputItemChest.z())) {
                            var inputChestBlock = World.getBlock(inputItemChest);
                            c.getSource().getEmbed()
                                .addField("Block At Input Pos", inputChestBlock.name());
                        }
                        enchantTask.inputItemChest = inputItemChest;
                        inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                        c.getSource().getEmbed()
                            .title("Input Item Chest Set")
                            .description(printEnchant(id, enchantTask));
                        return OK;
                    })))
                    .then(literal("outputChest").then(argument("outputChest", blockPos()).executes(c -> {
                        var id = CustomStringArgumentType.getString(c, "id");
                        if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                            c.getSource().getEmbed()
                                .title("Enchant ID Not Found")
                                .addField("Enchant ID", id)
                                .description(printAllEnchants());
                            c.getSource().getData().put("list", true);
                            return ERROR;
                        }
                        var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                        var outputChest = getBlockPos(c, "outputChest");
                        if (World.isChunkLoadedBlockPos(outputChest.x(), outputChest.z())) {
                            var inputChestBlock = World.getBlock(outputChest);
                            c.getSource().getEmbed()
                                .addField("Block At Input Pos", inputChestBlock.name());
                        }
                        enchantTask.outputChest = outputChest;
                        inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                        c.getSource().getEmbed()
                            .title("Output Chest Set")
                            .description(printEnchant(id, enchantTask));
                        return OK;
                    })))
                    .then(literal("renameName")
                        .then(literal("set").then(argument("name", wordWithChars()).executes(c-> {
                        var id = CustomStringArgumentType.getString(c, "id");
                        if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                            c.getSource().getEmbed()
                                .title("Enchant ID Not Found")
                                .addField("Enchant ID", id)
                                .description(printAllEnchants());
                            c.getSource().getData().put("list", true);
                            return ERROR;
                        }
                        var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                        var renameName = CustomStringArgumentType.getString(c, "name");
                        enchantTask.itemName = renameName;
                        inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                        c.getSource().getEmbed()
                            .title("Name Set")
                            .addField("Rename", renameName)
                            .description(printEnchant(id, enchantTask));
                        return OK;
                        })))
                        .then(literal("clear").executes(c -> {
                            var id = CustomStringArgumentType.getString(c, "id");
                            if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                                c.getSource().getEmbed()
                                    .title("Enchant ID Not Found")
                                    .addField("Enchant ID", id)
                                    .description(printAllEnchants());
                                c.getSource().getData().put("list", true);
                                return ERROR;
                            }
                            var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                            enchantTask.itemName = "";
                            inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                            c.getSource().getEmbed()
                                .title("Name clear")
                                .description(printEnchant(id, enchantTask));
                            c.getSource().getData().put("list", true);
                            return OK;
                        }))
                    )
                    .then(literal("outputEnchants")
                        .then(literal("add").then(argument("enchant", enchantment()).then(argument("level", integer(1)).executes(c -> {
                            var id = CustomStringArgumentType.getString(c, "id");
                            if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                                c.getSource().getEmbed()
                                    .title("Enchant ID Not Found")
                                    .addField("ID", id)
                                    .description(printAllEnchants());
                                c.getSource().getData().put("list", true);
                                return ERROR;
                            }
                            var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                            var enchantment = getEnchantment(c, "enchant");
                            var level = getInteger(c, "level");
                            enchantTask.itemEnchantments.put(AutoEnchantConfig.shortId(enchantment.name()), level);
                            inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                            c.getSource().getEmbed()
                                .title("Output Enchantment Added")
                                .description(printEnchantTaskEnchantments(enchantTask));
                            c.getSource().getData().put("list", true);
                            return OK;
                        }))))
                        .then(literal("del").then(argument("enchant", enchantment()).executes(c -> {
                            var id = CustomStringArgumentType.getString(c, "id");
                            if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                                c.getSource().getEmbed()
                                    .title("Enchant ID Not Found")
                                    .addField("ID", id)
                                    .description(printAllEnchants());
                                c.getSource().getData().put("list", true);
                                return ERROR;
                            }
                            var enchant = PLUGIN_CONFIG.enchantTasks.get(id);
                            var enchantment = getEnchantment(c, "enchant");
                            enchant.itemEnchantments.remove(AutoEnchantConfig.shortId(enchantment.name()));
                            inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                            c.getSource().getEmbed()
                                .title("Output Enchantment Removed")
                                .description(printEnchantTaskEnchantments(enchant));
                            c.getSource().getData().put("list", true);
                            return OK;
                        })))
                        .then(literal("clear").executes(c -> {
                            var id = CustomStringArgumentType.getString(c, "id");
                            if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                                c.getSource().getEmbed()
                                    .title("EnchantTask ID Not Found")
                                    .addField("ID", id)
                                    .description(printAllEnchants());
                                c.getSource().getData().put("list", true);
                                return ERROR;
                            }
                            var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                            enchantTask.itemEnchantments.clear();
                            inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                            c.getSource().getEmbed()
                                .title("Enchantments Cleared")
                                .description(printEnchantTaskEnchantments(enchantTask));
                            c.getSource().getData().put("list", true);
                            return OK;
                        }))
                        .then(literal("list").executes(c -> {
                            var id = CustomStringArgumentType.getString(c, "id");
                            if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                                c.getSource().getEmbed()
                                    .title("EnchantTask ID Not Found")
                                    .addField("ID", id);
                                return ERROR;
                            }
                            var enchantTask = PLUGIN_CONFIG.enchantTasks.get(id);
                            c.getSource().getEmbed()
                                .title("Enchantments List")
                                .description(printEnchantTaskEnchantments(enchantTask));
                            c.getSource().getData().put("list", true);
                            return OK;
                        })))
                )
            )
            .then(literal("del").then(argument("id", wordWithChars()).executes(c -> {
                var id = CustomStringArgumentType.getString(c, "id");
                if (!PLUGIN_CONFIG.enchantTasks.containsKey(id)) {
                    c.getSource().getEmbed()
                        .title("EnchantTask ID Not Found")
                        .addField("ID", id)
                        .description(printAllEnchants());
                    c.getSource().getData().put("list", true);
                    return ERROR;
                }
                inEventLoop(() -> {
                    PLUGIN_CONFIG.enchantTasks.remove(id);
                    MODULE.get(AutoEnchantModule.class).onEnchantListChange();
                });
                c.getSource().getEmbed()
                    .title("EnchantTask Removed")
                    .description(printAllEnchants());
                c.getSource().getData().put("list", true);
                return OK;
            })))
            .then(literal("clear").executes(c -> {
                inEventLoop(() -> {
                    PLUGIN_CONFIG.enchantTasks.clear();
                    MODULE.get(AutoEnchantModule.class).onEnchantListChange();
                });
                c.getSource().getEmbed()
                    .title("EnchantTask Cleared");
            }))
            .then(literal("list").executes(c -> {
                c.getSource().getEmbed()
                    .title("EnchantTask List")
                    .description(printAllEnchants());
                c.getSource().getData().put("list", true);
            }))
            .then(literal("waitForInteractTimeout").then(argument("ticks", time()).executes(c -> {
                PLUGIN_CONFIG.waitForInteractTimeoutTicks = getInteger(c, "ticks");
                c.getSource().getEmbed()
                    .title("Wait For Interact Timeout Set");
            })))
            .then(literal("actionDelay").then(argument("ticks", time()).executes(c -> {
                PLUGIN_CONFIG.actionDelayTicks = getInteger(c, "ticks");
                c.getSource().getEmbed()
                    .title("Operation Delay Set")
                    .addField("Delay", PLUGIN_CONFIG.actionDelayTicks + " ticks between queued actions");
            })))
            .then(literal("restartDelay").then(argument("ticks", time()).executes(c -> {
                PLUGIN_CONFIG.restartDelayTicks = getInteger(c, "ticks");
                c.getSource().getEmbed()
                    .title("Restart Delay Set")
                    .addField("Delay", PLUGIN_CONFIG.restartDelayTicks + " ticks before retrying after a failure");
            })))
            .then(literal("openRetry").then(argument("ticks", time()).executes(c -> {
                PLUGIN_CONFIG.openRetryTicks = Math.max(1, getInteger(c, "ticks"));
                c.getSource().getEmbed()
                    .title("Open Retry Set")
                    .addField("Delay", PLUGIN_CONFIG.openRetryTicks + " ticks before an open click is re-sent")
                    .addField("Note", "After 3 attempts at one block the interaction timeout takes over");
            })))
            .then(literal("experienceSource")
                .then(argument("source", enumStrings(AutoEnchantConfig.ExperienceSource.values())).executes(c -> {
                    var source = AutoEnchantConfig.ExperienceSource.valueOf(getString(c, "source").toUpperCase());
                    PLUGIN_CONFIG.experienceSource = source;
                    inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                    c.getSource().getEmbed()
                        .title("Experience Source Set")
                        .addField("Source", source.name().toLowerCase());
                })))
            .then(literal("logTradeStatusToDiscord").then(argument("toggle", toggle()).executes(c -> {
                PLUGIN_CONFIG.logTradeStatusToDiscord = getToggle(c, "toggle");
                c.getSource().getEmbed()
                    .title("Log Trade Status To Discord " + toggleStrCaps(PLUGIN_CONFIG.logTradeStatusToDiscord));
            })))
            .then(literal("renameOnly").then(argument("toggle", toggle()).executes(c -> {
                PLUGIN_CONFIG.renameOnly = getToggle(c, "toggle");
                inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                c.getSource().getEmbed()
                    .title("Rename Only " + toggleStrCaps(PLUGIN_CONFIG.renameOnly))
                    .addField("Effect", PLUGIN_CONFIG.renameOnly
                        ? "items are only renamed; no enchantment is applied"
                        : "items are enchanted to their target set", false);
            })))
            .then(literal("grindstone").then(argument("grindstonePos", blockPos()).executes(c -> {
                // Where a piece carrying enchantments outside the target is ground blank. The block has to be a real
                // grindstone when a piece needs cleaning; the position is checked before every open, so a missing block
                // costs one warning and a backoff instead of a tick-rate retry loop.
                var grindstonePos = getBlockPos(c, "grindstonePos");
                var embed = c.getSource().getEmbed();
                if (World.isChunkLoadedBlockPos(grindstonePos.x(), grindstonePos.z())) {
                    embed.addField("Block At Grindstone Pos", World.getBlock(grindstonePos).name());
                }
                PLUGIN_CONFIG.grindstone = grindstonePos;
                embed.title("Grindstone Set")
                    .addField("Position", grindstonePos)
                    .addField("Applies", "Where an item with extra enchantments is cleaned", false);
                return OK;
            })))
            .then(literal("ExpFarmSpot").then(argument("ExpFarmSpot", blockPos()).executes(c -> {
                var killSpotPos = getBlockPos(c, "ExpFarmSpot");
                if (World.isChunkLoadedBlockPos(killSpotPos.x(), killSpotPos.z())) {
                    var killSpotBlock = World.getBlock(killSpotPos);
                    c.getSource().getEmbed()
                        .addField("Block At ExpFarmSpot Pos", killSpotBlock.name());
                }
                PLUGIN_CONFIG.ExpFarmSpot = killSpotPos.addY(1);
                c.getSource().getEmbed()
                    .title("ExpFarmSpot Set");
            })))
            .then(literal("anvil").then(argument("anvilPos", blockPos()).executes(c -> {
                // The station the anvil is placed on when it breaks. It stays the authority even while no anvil
                // stands there, because that is exactly the position the replacement is built on.
                var anvilPos = getBlockPos(c, "anvilPos");
                if (World.isChunkLoadedBlockPos(anvilPos.x(), anvilPos.z())) {
                    c.getSource().getEmbed()
                        .addField("Block At Anvil Pos", World.getBlock(anvilPos).name());
                }
                PLUGIN_CONFIG.anvil = anvilPos;
                inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                c.getSource().getEmbed()
                    .title("Anvil Set")
                    .addField("Position", anvilPos)
                    .addField("Applies", "Where a replacement is placed when the anvil disappears", false);
                return OK;
            })))
            .then(literal("anvilChest").then(argument("anvilChestPos", blockPos()).executes(c -> {
                // The container the replacement anvil is withdrawn from; without it a broken anvil cannot be restored.
                var anvilChestPos = getBlockPos(c, "anvilChestPos");
                if (World.isChunkLoadedBlockPos(anvilChestPos.x(), anvilChestPos.z())) {
                    c.getSource().getEmbed()
                        .addField("Block At AnvilChest Pos", World.getBlock(anvilChestPos).name());
                }
                PLUGIN_CONFIG.anvilChest = anvilChestPos;
                inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                c.getSource().getEmbed()
                    .title("AnvilChest Set")
                    .addField("Position", anvilChestPos)
                    .addField("Applies", "Supply chest for a replacement anvil", false);
                return OK;
            })))
            .then(literal("craftingTable").then(argument("craftingTablePos", blockPos()).executes(c -> {
                // Used to turn iron from the anvil supply chest into an anvil when the chest holds no finished anvil.
                var tablePos = getBlockPos(c, "craftingTablePos");
                if (World.isChunkLoadedBlockPos(tablePos.x(), tablePos.z())) {
                    c.getSource().getEmbed()
                        .addField("Block At CraftingTable Pos", World.getBlock(tablePos).name());
                }
                PLUGIN_CONFIG.craftingTable = tablePos;
                inEventLoop(() -> MODULE.get(AutoEnchantModule.class).onEnchantListChange());
                c.getSource().getEmbed()
                    .title("Crafting Table Set")
                    .addField("Position", tablePos)
                    .addField("Applies", "Crafts anvils from iron nuggets, ingots or blocks", false);
                return OK;
            })))
            .then(literal("killWindow").then(argument("ticks", time()).executes(c -> {
                // One kill window: KillAura on for this long at the exp spot, a few silverfish die, and the aura goes
                // off again so the enchant work continues. 0 disables the windows.
                long ticks = Math.max(0L, Math.min(1200L, getInteger(c, "ticks")));
                PLUGIN_CONFIG.killWindowTicks = ticks;
                c.getSource().getEmbed()
                    .title("Kill Window Set")
                    .addField("Duration", ticks == 0
                        ? "0 - windows disabled, the aura is only used while farming a level"
                        : String.format(java.util.Locale.ROOT, "%.1fs", ticks * 50L / 1000.0) + " (" + ticks + " ticks)")
                    .addField("Applies", "kill experience source: the BOT clears some silverfish, then goes back to "
                        + "the anvil and the chests", false);
                return OK;
            })))
            .then(literal("killGap").then(argument("ticks", time()).executes(c -> {
                // Minimum gap between two window starts: the farm deletes a mob that was left alive for about nine
                // seconds, so a window has to come around well inside that.
                long ticks = Math.max(20L, Math.min(1200L, getInteger(c, "ticks")));
                PLUGIN_CONFIG.killWindowIntervalTicks = ticks;
                c.getSource().getEmbed()
                    .title("Kill Gap Set")
                    .addField("Gap", String.format(java.util.Locale.ROOT, "%.1fs", ticks * 50L / 1000.0)
                        + " (" + ticks + " ticks)")
                    .addField("Applies", "kill experience source: a window starts at most every this many ticks, and "
                        + "one more before a container is opened", false);
                return OK;
            })))
            .then(literal("killMinKills").then(argument("kills", integer(0, 64)).executes(c -> {
                // A window ends early once this many silverfish died in it, so a productive farm is not waited on.
                int kills = Math.max(0, Math.min(64, getInteger(c, "kills")));
                PLUGIN_CONFIG.killWindowMinKills = kills;
                c.getSource().getEmbed()
                    .title("Kill Minimum Set")
                    .addField("Kills per window", kills == 0
                        ? "0 - every window runs its full duration"
                        : kills + " silverfish")
                    .addField("Applies", "kill experience source only", false);
                return OK;
            })))
            .then(literal("anvilRestock")
                .executes(context -> {
                    context.getSource().getEmbed().title("Anvil Restock")
                        .addField("Stacks per restock", Integer.toString(PLUGIN_CONFIG.anvilRestockStacks), true)
                        .addField("Usage", "autoEnchant anvilRestock <1-8>", false);
                    return OK;
                })
                .then(argument("stacks", integer(1, 8)).executes(context -> {
                    int stacks = getInteger(context, "stacks");
                    PLUGIN_CONFIG.anvilRestockStacks = stacks;
                    context.getSource().getEmbed().title("Anvil Restock Updated")
                        .addField("Stacks per restock", Integer.toString(stacks), true)
                        .addField("Applies", "When the anvil block disappears and the BOT has none", false);
                    return OK;
            })))
            .then(literal("batchSize")
                .then(argument("count", integer(1, 32)).executes(context -> {
                    int count = getInteger(context, "count");
                    PLUGIN_CONFIG.batchSize = count;
                    context.getSource().getEmbed().title("Batch Size Updated")
                        .addField("Pieces per batch", Integer.toString(count))
                        .addField("Applies", count + " pieces of one equipment per batch; execution follows the "
                            + "scanned enchantment tree step by step.", false);
                    return OK;
            })))
            .then(literal("scanRange")
                .then(argument("horizontal", integer(1, 256)).executes(c -> {
                    PLUGIN_CONFIG.scanHorizontalBlocks = getInteger(c, "horizontal");
                    c.getSource().getEmbed()
                        .title("Scan Range Set")
                        .addField("Horizontal", PLUGIN_CONFIG.scanHorizontalBlocks + " blocks")
                        .addField("Vertical", PLUGIN_CONFIG.scanVerticalBlocks + " blocks");
                    return OK;
                }))
                .then(argument("horizontal", integer(1, 256)).then(argument("vertical", integer(1, 64)).executes(c -> {
                    PLUGIN_CONFIG.scanHorizontalBlocks = getInteger(c, "horizontal");
                    PLUGIN_CONFIG.scanVerticalBlocks = getInteger(c, "vertical");
                    c.getSource().getEmbed()
                        .title("Scan Range Set")
                        .addField("Horizontal", PLUGIN_CONFIG.scanHorizontalBlocks + " blocks")
                        .addField("Vertical", PLUGIN_CONFIG.scanVerticalBlocks + " blocks");
                    return OK;
                })))
            )
            .then(literal("scan").executes(context -> {
                AutoEnchantModule module = MODULE.get(AutoEnchantModule.class);
                module.scanNow();
                var embed = context.getSource().getEmbed().title("Auto Enchant Scan").addField("Result", module.status(), false);
                if (!module.markerProblems().isEmpty()) embed.addField("Marker issues", String.join("\n", module.markerProblems()), false);
                embed.addField("Note", "A frame showing equipment is the template for that enchantItem: its enchantments "
                    + "become the exact target set (all target enchantments at those exact levels, nothing extra or "
                    + "missing) and its custom name becomes the rename target. The frame itself is the switch - there "
                    + "is no lamp: a template on the platform enables its job, a template that was taken down disables "
                    + "it in place (never deletes it). "
                    + "Every marker binds the block the frame is mounted on when that block is a container, otherwise "
                    + "the first container below it: redstone dust = shared blank pickup chest, redstone block = shared "
                    + "deposit chest (finished, half-done and failed pieces), an anvil item = anvil supply chest, an "
                    + "enchanted book = that enchantment's book chest. Chests, trapped chests, barrels and shulker boxes "
                    + "count as containers.", false);
                return OK;
            }));
    }

    @Override
    public void defaultHandler(CommandContext ctx) {
        if (!ctx.getData().containsKey("list")) {
            ctx.getEmbed()
                .addField("AutoEnchant", toggleStr(PLUGIN_CONFIG.enabled))
                .addField("Wait For Interact Timeout", PLUGIN_CONFIG.waitForInteractTimeoutTicks + " ticks")
                .addField("Action Delay", PLUGIN_CONFIG.actionDelayTicks + " ticks")
                .addField("Restart Delay", PLUGIN_CONFIG.restartDelayTicks + " ticks")
                .addField("Open Retry", PLUGIN_CONFIG.openRetryTicks + " ticks per open click")
                .addField("Experience Source", PLUGIN_CONFIG.experienceSource.name().toLowerCase())
                .addField("Rename Only", PLUGIN_CONFIG.renameOnly)
                .addField("ExpFarmSpot", PLUGIN_CONFIG.ExpFarmSpot)
                .addField("Kill Window", String.format(java.util.Locale.ROOT, "%.1fs on / %.1fs gap",
                    PLUGIN_CONFIG.killWindowTicks * 50L / 1000.0, PLUGIN_CONFIG.killWindowIntervalTicks * 50L / 1000.0))
                .addField("Kill Min Kills", PLUGIN_CONFIG.killWindowMinKills + " per window")
                .addField("Batch Size (pieces/books)", PLUGIN_CONFIG.batchSize)
                .addField("Batch Order", "tree step order")
                .addField("Throughput", MODULE.get(AutoEnchantModule.class).statsSummary())
                .addField("Grindstone", PLUGIN_CONFIG.grindstone)
                .addField("Anvil", PLUGIN_CONFIG.anvil)
                .addField("AnvilChest", PLUGIN_CONFIG.anvilChest)
                .addField("Crafting Table", PLUGIN_CONFIG.craftingTable)
                .addField("Item Frame Scan Range", "h:" + PLUGIN_CONFIG.scanHorizontalBlocks + "/n" + "v:" + PLUGIN_CONFIG.scanVerticalBlocks + " blocks")
                .addField("Log Trade Status To Discord", PLUGIN_CONFIG.logTradeStatusToDiscord);
        }
        ctx.getEmbed()
            .primaryColor();
    }

    void inEventLoop(Runnable task) {
        try {
            var client = Proxy.getInstance().getClient();
            if (client != null) {
                var eventLoop = client.getClientEventLoop();
                if (eventLoop.inEventLoop() || eventLoop.isShuttingDown()) {
                    task.run();
                    return;
                }
                eventLoop.submit(task).await();
            } else {
                task.run();
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    public String printEnchant(String id, AutoEnchantConfig.EnchantTask enchantTask) {
        StringBuilder sb = new StringBuilder();
        sb
            .append("`")
            .append(id)
            .append("`: [")
            .append(AutoEnchantConfig.shortId(enchantTask.item))
            .append("] ")
            .append("`").append(enchantTask.inputItemChest).append("`");
        sb.append(" -> ");
        sb.append("`").append(enchantTask.outputChest).append("`");
        // The anvil name field content: a real name, or (clear) when an empty name is written to strip it.
        sb.append(" name=");
        sb.append(enchantTask.getRenameName().isEmpty() ? "(clear)" : "\"" + enchantTask.getRenameName() + "\"");
        if (!enchantTask.itemEnchantments.isEmpty()) {
            sb.append(' ').append('[').append(printEnchantTaskEnchantments(enchantTask)).append(']');
        }
        if (!enchantTask.enabled) {
            sb.append(" (disabled)");
        }
        return sb.toString();
    }

    public String printEnchantTaskEnchantments(AutoEnchantConfig.EnchantTask enchantTask) {
        StringBuilder sb = new StringBuilder();
        if (!enchantTask.itemEnchantments.isEmpty()) {
            for (var entry : enchantTask.itemEnchantments.object2IntEntrySet()) {
                sb.append(entry.getKey());
                sb.append(" -> ");
                sb.append(entry.getIntValue());
                sb.append(", ");
            }
            sb.delete(sb.length() - 2, sb.length());
        }
        return sb.toString();
    }

    public String printAllEnchants() {
        StringBuilder sb = new StringBuilder();
        // Priority order, not map order: with two plans for one item type the number in front has to say which one
        // the picker tries first, otherwise the listing cannot explain why a sword came out with the cheaper set.
        var enchantTasks = MODULE.get(AutoEnchantModule.class).taskEntriesByPriority();
        int index = 1;
        for (var entry : enchantTasks) {
            var id = entry.getKey();
            var enchant = entry.getValue();
            sb
                .append(index++)
                .append(". ")
                .append(printEnchant(id, enchant))
                .append("\n");
        }
        return sb.toString();
    }
}
