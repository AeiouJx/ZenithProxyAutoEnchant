package org.example;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zenith.mc.block.BlockPos;
import com.zenith.mc.item.ItemData;
import com.zenith.mc.item.ItemRegistry;
import com.zenith.plugin.api.ConfigSerializer;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;

import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public class AutoEnchantConfig {
    public boolean enabled = false;
    public long waitForInteractTimeoutTicks = 20L;
    public boolean logTradeStatusToDiscord = false;

    public BlockPos ExpFarmSpot = BlockPos.ZERO;
    public BlockPos grindstone = BlockPos.ZERO;
    public BlockPos anvil = BlockPos.ZERO;
    public BlockPos anvilChest = BlockPos.ZERO;
    public BlockPos craftingTable = BlockPos.ZERO;

    public int anvilRestockStacks = 1;
    public int batchSize = 10;

    public boolean renameOnly = false;
    public int actionDelayTicks = 1;
    public long restartDelayTicks = 5L;
    public long openRetryTicks = 4L;
    /** Configurable combat window; 200 ticks gives the farm time to clear a normal nearby wave. */
    public long killWindowTicks = 200L;
    /** Minimum interval between window starts. */
    public long killWindowIntervalTicks = 60L;
    /** Window closes early once this many nearby mobs have been killed. */
    public int killWindowMinKills = 16;
    public boolean repairMendingBeforeUnload = true;
    public long repairMendingTimeoutSeconds = 300L;

    public int scanHorizontalBlocks = 16;
    public int scanVerticalBlocks = 8;

    public ExperienceSource experienceSource = ExperienceSource.KILL;
    public enum ExperienceSource {
        NONE,
        KILL,
        EXP
    }

    public LinkedHashMap<String, List<BlockPos>> enchantBook = new LinkedHashMap<>();
    public LinkedHashMap<String, Boolean> bookOutOfStock = new LinkedHashMap<>();
    public LinkedHashMap<String, EnchantTask> enchantTasks = new LinkedHashMap<>();

    public static class EnchantTask {
        public boolean enabled = true;
        public String item = ItemRegistry.AIR.name();
        public String itemName = ""; // Rename (truncate 50 characters and verify CUSTOM_NAME)
        public BlockPos inputItemChest = BlockPos.ZERO;
        public BlockPos outputChest = BlockPos.ZERO;

        /**
         * The template frame that declares this job.
         *
         * <p>It is the job's identity, not its item: one item type can hang several templates with different target
         * sets (the guide's "all" and "no fire aspect / knockback" sword variants, for instance), and each one is a
         * job of its own. The frame's position also orders them - lower x first, so the leftmost template is the
         * preferred plan. {@link BlockPos#ZERO} marks a job added by command, which sorts after every framed job.
         */
        public BlockPos framePos = BlockPos.ZERO;

        public Object2IntLinkedOpenHashMap<String> itemEnchantments = new Object2IntLinkedOpenHashMap<>();

        public String displayName() {
            return item == null ? "" : item.replace("minecraft:", "");
        }

        public ItemData getEnchantItem() {
            return ItemRegistry.REGISTRY.get(item);
        }

        public String getRenameName() {
            return itemName == null ? "" : itemName;
        }
    }

    /** Registry short id, e.g. {@code minecraft:diamond_sword} -> {@code diamond_sword}. */
    public static String shortId(String id) {
        if (id == null) return "";
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }
}


final class AutoEnchantConfigSerializer implements ConfigSerializer {
    public static final AutoEnchantConfigSerializer INSTANCE = new AutoEnchantConfigSerializer();

    /** Single position fields at the root. */
    private static final List<String> ROOT_POSITIONS =
        List.of("ExpFarmSpot", "grindstone", "anvil", "anvilChest", "craftingTable");
    /** Mirrors the proxy's own config Gson: no HTML escaping, pretty printed, records supported. */
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private AutoEnchantConfigSerializer() { }

    @Override
    public void write(Object config, Writer writer) {
        GSON.toJson(config, writer);
    }

    @Override
    public <T> T read(Class<T> configClass, Reader reader) {
        JsonElement root = JsonParser.parseReader(reader);
        if (root != null && root.isJsonObject()) normalize(root.getAsJsonObject());
        return GSON.fromJson(root, configClass);
    }

    private void normalize(JsonObject root) {
        for (String field : ROOT_POSITIONS) convertPosition(root, field);

        JsonObject books = root.getAsJsonObject("enchantBook");
        if (books != null) {
            // A single {"x":..} object (and the older "x,y,z" string) becomes a one-element array: the map is
            // many-to-many now, so every enchantment always stores its chests as a list, in try order.
            JsonObject normalizedBooks = new JsonObject();
            for (String key : List.copyOf(books.keySet())) {
                List<BlockPos> positions = new ArrayList<>();
                JsonElement value = books.get(key);
                if (value != null && value.isJsonArray()) {
                    for (JsonElement element : value.getAsJsonArray()) addBookPosition(positions, element);
                } else {
                    addBookPosition(positions, value);
                }
                if (positions.isEmpty()) continue;
                JsonArray array = new JsonArray();
                for (BlockPos pos : positions) array.add(toJson(pos));
                normalizedBooks.add(bookKey(key), array);
            }
            root.add("enchantBook", normalizedBooks);
        }

    }

    /** One stored book position: the old {@code "x,y,z"} string or a {@code {"x":..}} object. Duplicates are dropped. */
    private void addBookPosition(List<BlockPos> positions, JsonElement element) {
        if (element == null) return;
        BlockPos pos = null;
        if (isLegacyString(element)) {
            pos = toPos(element);
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("x") && object.has("y") && object.has("z")) {
                try {
                    pos = new BlockPos(object.get("x").getAsInt(), object.get("y").getAsInt(),
                        object.get("z").getAsInt());
                } catch (RuntimeException ignored) {
                    pos = null;
                }
            }
        }
        if (pos == null || positions.contains(pos)) return;
        positions.add(pos);
    }

    /**
     * Rewrites one {@code {"x":..}} position when the stored value is still an {@code "x,y,z"} string. An empty or
     * unreadable legacy value means "no coordinate", so the field is dropped and the default applies.
     */
    private void convertPosition(JsonObject owner, String field) {
        if (owner == null || !owner.has(field)) return;
        JsonElement value = owner.get(field);
        if (!isLegacyString(value)) return;
        BlockPos pos = toPos(value);
        if (pos == null) {
            owner.remove(field);
            return;
        }
        owner.add(field, toJson(pos));
    }

    private JsonObject toJson(BlockPos pos) {
        JsonObject object = new JsonObject();
        object.addProperty("x", pos.x());
        object.addProperty("y", pos.y());
        object.addProperty("z", pos.z());
        return object;
    }

    /** True for a JSON string, which is how older versions stored every position. */
    private boolean isLegacyString(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    /** The position an {@code "x,y,z"} or {@code "(x, y, z)"} string describes, or null when it cannot be read. */
    private BlockPos toPos(JsonElement element) {
        if (!isLegacyString(element)) return null;
        String text = element.getAsString().replace("(", "").replace(")", "").trim();
        if (text.isEmpty()) return null;
        String[] parts = text.split("[,\\s]+");
        if (parts.length < 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Registry short id; the one implementation lives in {@link AutoEnchantConfig#shortId(String)}. */
    private String shortId(String id) {
        return AutoEnchantConfig.shortId(id);
    }

    /** Book chest key without a legacy {@code book:} prefix or {@code :level} suffix; the level is not part of the key. */
    private String bookKey(String key) {
        String normalized = key;
        if (normalized.startsWith("book:")) normalized = normalized.substring("book:".length());
        int level = normalized.lastIndexOf(':');
        if (level > 0 && normalized.substring(level + 1).matches("\\d+")) normalized = normalized.substring(0, level);
        return shortId(normalized);
    }
}
