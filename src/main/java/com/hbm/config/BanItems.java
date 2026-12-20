package com.hbm.config;

import java.io.InputStreamReader;
import java.util.*;
import com.google.gson.*;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.ItemCustomMissile;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.block.Block;
import net.minecraft.item.*;
import net.minecraft.inventory.IInventory;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** Startup-only availability policy. Objects and enum ordinals remain intact. */
public final class BanItems {
    private BanItems() { }
    public static boolean enabled = true;
    private static final Set<String> names = new HashSet<String>();
    private static final Set<String> defaultNames = new HashSet<String>();
    // Supported hooks are deliberately independent of which items are disabled by default.
    private static final Set<String> supportedNames = new HashSet<String>();
    private static final Set<String> optionalNames = new TreeSet<String>();
    private static final List<String> defaultMetadata = new ArrayList<String>();
    private static final Map<Block, String> internalBlocks = new IdentityHashMap<Block, String>();
    private static final Map<String, Set<Integer>> metas = new HashMap<String, Set<Integer>>();
    private static final Map<String, Item> internalItems = new HashMap<String, Item>();
    private static final Map<Item, String> internalNames = new IdentityHashMap<Item, String>();
    static {
        try(InputStreamReader reader = new InputStreamReader(BanItems.class.getResourceAsStream("/assets/hbm/banitems-default.json"), "UTF-8")) {
            JsonObject defaults = new JsonParser().parse(reader).getAsJsonObject();
            for(JsonElement e : defaults.getAsJsonArray("disabled")) { names.add(e.getAsString()); defaultNames.add(e.getAsString()); }
            supportedNames.addAll(defaultNames);
            if(defaults.has("optionalRegistrations")) for(JsonElement e : defaults.getAsJsonArray("optionalRegistrations")) {
                String name = e.getAsString(); validateName(name);
                if(!optionalNames.add(name) || defaultNames.contains(name))
                    throw new IllegalArgumentException("Duplicate optional BanItems hook: " + name);
                supportedNames.add(name);
            }
            for(JsonElement e : defaults.getAsJsonArray("metadata")) { addMeta(e.getAsString()); defaultMetadata.add(e.getAsString()); }
        } catch(Exception e) { throw new ExceptionInInitializerError(e); }
    }
    public static void load(Configuration config) {
        enabled = config.get("wdg_banitems", "enableItemProfile", true,
            "Startup-only BanItems registry/metadata policy. Match this on server and clients. Remove individual names from disabledRegistrations and restart to re-enable their registrations. Deleting the category/file regenerates the default bans; use false to disable this item profile. Back up saves before changing registrations.").getBoolean(true);
        String[] defaults = defaultNames.toArray(new String[0]); Arrays.sort(defaults);
        boolean existing = config.hasKey("wdg_banitems", "disabledRegistrations") || config.hasKey("wdg_banitems", "disabledMetadata");
        Property registrations = config.get("wdg_banitems", "disabledRegistrations", defaults,
            "Exact audit-supported hbm registry names only. Removing a name restores registration on next launch (it does not restore already deleted world contents). Block names suppress Block and ItemBlock registration. Additional supported opt-in names, enabled by default: " + optionalNames + ". Other names require a code hook and dependency audit before use.");
        List<String> selected = new ArrayList<String>(defaultMetadata);
        Collections.sort(selected);
        Property metadata = config.get("wdg_banitems", "disabledMetadata", selected.toArray(new String[0]),
            "Exact hbm registry@metadata variants; shared parents and unlisted variants stay registered. Do not remove or reorder enum entries.");
        Property revision = config.get("wdg_banitems", "registrationRevision", existing ? 1 : 5,
            "Last applied BanItems update. Subsequent edits to disabledRegistrations and disabledMetadata are preserved.");
        if(enabled && revision.getInt() < 2) {
            // Forge retains the old list verbatim. Apply only this release's changes once.
            Set<String> updated = new TreeSet<String>(Arrays.asList(registrations.getStringList()));
            updated.remove("hbm:item.insert_cmb");
            Collections.addAll(updated, "hbm:item.lunge_mine", "hbm:item.wings_limp", "hbm:item.zirconium_legs");
            for(String set : new String[]{"hev", "dnt", "ajro", "ncrpa", "t51", "ajr"})
                for(String part : new String[]{"helmet", "plate", "legs", "boots"})
                    updated.add("hbm:item." + set + "_" + part);
            registrations.set(updated.toArray(new String[0]));
            revision.set(2);
        }
        if(enabled && revision.getInt() < 3) {
            Set<String> updated = new TreeSet<String>(Arrays.asList(registrations.getStringList()));
            updated.add("hbm:tile.mine_shrap");
            registrations.set(updated.toArray(new String[0]));
            revision.set(3);
        }
        if(enabled && revision.getInt() < 4) {
            // Older saved lists can also predate the default jacket and HIMRAAL bans.
            Set<String> updated = new TreeSet<String>(Arrays.asList(registrations.getStringList()));
            Collections.addAll(updated, "hbm:item.jackt", "hbm:item.jackt2", "hbm:item.gun_fliegerfaust",
                "hbm:item.mask_of_infamy", "hbm:item.nossy_hat");
            for(String set : new String[]{"robes", "cobalt"})
                for(String part : new String[]{"helmet", "plate", "legs", "boots"})
                    updated.add("hbm:item." + set + "_" + part);
            registrations.set(updated.toArray(new String[0]));
            revision.set(4);
        }
        if(enabled && revision.getInt() < 5) {
            applyRevisionFive(registrations, metadata);
            revision.set(5);
        }
        names.clear();
        for(String name : registrations.getStringList()) {
            validateName(name);
            if(!supportedNames.contains(name)) throw new IllegalArgumentException(
                "Unsupported BanItems registration: " + name + ". Remove this entry from wdg_banitems.disabledRegistrations to start. "
                + "This name has no audited removal hook in this build; adding a registry name alone cannot safely unregister it. "
                + "Additional supported opt-in names: " + optionalNames);
            names.add(name);
        }
        metas.clear(); for(String entry : metadata.getStringList()) {
            int separator = entry.lastIndexOf('@');
            if(separator < 0) throw new IllegalArgumentException("Expected registry@metadata: " + entry);
            String parent = entry.substring(0, separator);
            boolean supported = false;
            for(String original : defaultMetadata) if(original.startsWith(parent + "@")) { supported = true; break; }
            if(!supported) throw new IllegalArgumentException("Name outside audited metadata hooks: " + entry);
            addMeta(entry);
        }
    }
    private static void applyRevisionFive(Property registrations, Property metadata) {
        // Merge only this revision's additions. Prior choices, including optional bans, stay intact.
        Set<String> updated = new TreeSet<String>(Arrays.asList(registrations.getStringList()));
        Collections.addAll(updated, "hbm:tile.machine_teleporter", "hbm:tile.teleanchor", "hbm:tile.flame_war",
            "hbm:tile.book_guide", "hbm:item.linker", "hbm:item.coupling_tool", "hbm:item.wrench_flipped",
            "hbm:item.cobalt_sword", "hbm:item.cobalt_decorated_sword", "hbm:item.dnt_sword", "hbm:item.butter_sword",
            "hbm:item.diamond_gavel", "hbm:item.lead_gavel", "hbm:item.warhead_volcano", "hbm:item.missile_volcano",
            "hbm:item.missile_kit", "hbm:item.loot_10", "hbm:item.loot_15", "hbm:item.loot_misc");
        for(String material : new String[]{"volcanic", "bismuth", "chlorophyte", "mese"})
            Collections.addAll(updated, "hbm:item." + material + "_pickaxe", "hbm:item." + material + "_axe");
        for(String part : new String[]{"sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "plate", "legs", "boots"})
            updated.add("hbm:item.alloy_" + part);
        for(String part : new String[]{"tnt", "nuke", "hydro", "amat", "dirty", "schrab", "fall"})
            updated.add("hbm:item.custom_" + part);
        for(String part : new String[]{"he", "incendiary", "buster", "nuclear", "nuclear_large", "taint", "cloud"})
            updated.add("hbm:item.mp_warhead_10_" + part);
        for(String part : new String[]{"he", "incendiary", "nuclear", "nuclear_shark", "balefire", "boxcar", "n2"})
            updated.add("hbm:item.mp_warhead_15_" + part);
        for(int tier = 1; tier <= 5; tier++) updated.add("hbm:item.mp_c_" + tier);
        registrations.set(updated.toArray(new String[0]));

        // Micro Rocket was already a default, but older saved metadata lists can omit it.
        Set<String> variants = new TreeSet<String>(Arrays.asList(metadata.getStringList()));
        variants.add("hbm:item.ammo_standard@96");
        metadata.set(variants.toArray(new String[0]));
    }
    /** Immutable catalogue for config tooling; membership does not disable an item. */
    public static Set<String> supportedRegistrationNames() {
        return Collections.unmodifiableSet(new TreeSet<String>(supportedNames));
    }
    private static void validateName(String name) {
        if(!name.matches("hbm:(item|tile)\\.[a-zA-Z0-9_]+")) throw new IllegalArgumentException("Invalid BanItems name: " + name);
    }
    private static void addMeta(String entry) {
        int separator = entry.lastIndexOf('@');
        if(separator < 0) throw new IllegalArgumentException("Expected registry@metadata: " + entry);
        String name = entry.substring(0, separator); validateName(name);
        int meta = Integer.parseInt(entry.substring(separator + 1));
        if(meta < 0 || meta >= 32767) throw new IllegalArgumentException("Exact metadata required: " + entry);
        Set<Integer> set = metas.get(name); if(set == null) metas.put(name, set = new HashSet<Integer>()); set.add(meta);
    }
    public static boolean disabledName(String name) { return enabled && names.contains(name); }
    public static String name(Item item) {
        if(item == null) return null;
        String registered = Item.itemRegistry.getNameForObject(item);
        return registered != null ? registered : internalNames.get(item);
    }
    public static boolean disabled(Item item) { return item != null && disabledName(name(item)); }
    public static boolean disabled(Block block) {
        if(block == null) return false;
        String registered = Block.blockRegistry.getNameForObject(block);
        return disabledName(registered != null ? registered : internalBlocks.get(block));
    }
    public static boolean disabled(ItemStack stack) {
        if(!enabled || stack == null) return false;
        if(stack.getItem() == null) return true;
        String name = name(stack.getItem());
        if(names.contains(name)) return true;
        if(stack.getItem() == ModItems.missile_custom && ItemCustomMissile.hasUnavailablePart(stack)) return true;
        Set<Integer> selected = metas.get(name);
        return selected != null && selected.contains(stack.getItemDamage());
    }
    public static void registerItem(Item item, String name) {
        internalItems.put("hbm:" + name, item);
        internalNames.put(item, "hbm:" + name);
        if(!disabledName("hbm:" + name)) GameRegistry.registerItem(item, name);
    }
    public static Block registerBlock(Block block, String name) {
        return registerBlock(block, ItemBlock.class, name);
    }
    public static Block registerBlock(Block block, Class<? extends ItemBlock> itemClass, String name, Object... args) {
        internalBlocks.put(block, "hbm:" + name);
        if(!disabledName("hbm:" + name)) return GameRegistry.registerBlock(block, itemClass, name, args);
        // Data-only identity for old JSON loot/recipes; never register it or attach it to the global block-item map.
        Item record = new ItemBlock(block);
        internalItems.put("hbm:" + name, record); internalNames.put(record, "hbm:" + name);
        return block;
    }
    public static Item itemForData(Block block) {
        Item registered = Item.getItemFromBlock(block);
        return registered != null ? registered : internalItems.get(internalBlocks.get(block));
    }
    public static Item findItem(String name) {
        Item registered = (Item)Item.itemRegistry.getObject(name);
        return registered != null ? registered : internalItems.get(name);
    }
    public static void registerOre(String key, Item item) { if(!disabled(item)) net.minecraftforge.oredict.OreDictionary.registerOre(key, item); }
    public static void registerOre(String key, Block block) { if(!disabled(block)) net.minecraftforge.oredict.OreDictionary.registerOre(key, block); }
    public static void registerOre(String key, ItemStack stack) { if(!disabled(stack)) net.minecraftforge.oredict.OreDictionary.registerOre(key, stack); }
    public static Item achievementIcon(Item item) { return disabled(item) ? ModItems.achievement_icon : item; }
    public static Item achievementIcon(Block block) { return disabled(block) ? ModItems.achievement_icon : Item.getItemFromBlock(block); }
    public static void addCreative(List list, ItemStack stack) { if(!disabled(stack)) list.add(stack); }
    public static void addLoot(Collection<ItemStack> list, ItemStack stack) { if(stack != null && !disabled(stack)) list.add(stack); }
    public static ItemStack copyAllowed(ItemStack stack) { return stack == null || disabled(stack) ? null : stack.copy(); }
    public static List<ItemStack> selectedVariants() {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        if(enabled) for(Map.Entry<String, Set<Integer>> entry : metas.entrySet()) {
            Item item = findItem(entry.getKey());
            if(item != null) for(int meta : entry.getValue()) stacks.add(new ItemStack(item, 1, meta));
        }
        return stacks;
    }
    public static void clean(IInventory inventory) {
        if(!enabled || inventory == null) return;
        boolean changed = false;
        for(int slot = 0; slot < inventory.getSizeInventory(); slot++)
            if(disabled(inventory.getStackInSlot(slot))) { inventory.setInventorySlotContents(slot, null); changed = true; }
        if(changed) inventory.markDirty();
    }
    /** Keeps the original probability mass while generating zero stacks. */
    public static final class EmptyLootEntry extends WeightedRandomChestContent {
        private EmptyLootEntry(ItemStack source, int min, int max, int weight) { super(source, min, max, weight); }
        @Override protected ItemStack[] generateChestContent(Random random, IInventory inventory) { return new ItemStack[0]; }
    }
    public static WeightedRandomChestContent[] noLoot() {
        // The internal marker is never inserted into inventories or persisted as a pool entry.
        return new WeightedRandomChestContent[] { new EmptyLootEntry(new ItemStack(ModItems.nothing), 0, 0, 1) };
    }
    public static WeightedRandomChestContent loot(WeightedRandomChestContent entry) {
        if(!disabled(entry.theItemId)) return entry;
        return new EmptyLootEntry(entry.theItemId, entry.theMinimumChanceToGenerateItem, entry.theMaximumChanceToGenerateItem, entry.itemWeight);
    }
}
