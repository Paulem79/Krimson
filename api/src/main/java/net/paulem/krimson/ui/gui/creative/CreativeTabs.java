package net.paulem.krimson.ui.gui.creative;

import com.google.common.base.Preconditions;
import net.kyori.adventure.text.Component;
import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.items.CustomArmorItem;
import net.paulem.krimson.items.CustomBlockItem;
import net.paulem.krimson.items.CustomItem;
import net.paulem.krimson.items.CustomToolItem;
import net.paulem.krimson.registry.NewFrozenRegistry;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Registry of the tabs of the {@link CreativeGui}. Krimson sorts every item into vanilla's own tabs; add
 * yours from {@link KrimsonPlugin#initUIs()}:
 *
 * <pre>{@code
 * CreativeTabs.register("tin", Component.text("Tin"), PluginItems.TIN_INGOT::getItemStack,
 *         item -> item.getKey().getKey().contains("tin"));
 * }</pre>
 */
public final class CreativeTabs {
    /** There is a slot for each, before the search tab and the scroll buttons. */
    public static final int MAX_TABS = 6;

    public static final NewFrozenRegistry<CreativeTab, NamespacedKey> REGISTRY = new NewFrozenRegistry<>(LinkedHashMap::new);

    private static final Set<Material> OTHER_WEAPONS =
            Set.of(Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.MACE, Material.SHIELD);

    // Titles are vanilla's translation keys, so that they follow the player's language
    public static final CreativeTab BUILDING_BLOCKS = builtIn("building_blocks", "itemGroup.buildingBlocks",
            Material.BRICKS, CustomBlockItem.class::isInstance);
    public static final CreativeTab TOOLS = builtIn("tools_and_utilities", "itemGroup.tools",
            Material.DIAMOND_PICKAXE, item -> item instanceof CustomToolItem tool && !isWeapon(tool));
    public static final CreativeTab COMBAT = builtIn("combat", "itemGroup.combat",
            Material.NETHERITE_SWORD, item -> item instanceof CustomArmorItem
                    || item instanceof CustomToolItem tool && isWeapon(tool));
    public static final CreativeTab INGREDIENTS = builtIn("ingredients", "itemGroup.ingredients",
            Material.IRON_INGOT, item -> !(item instanceof CustomBlockItem || item instanceof CustomToolItem
                    || item instanceof CustomArmorItem));

    /** Always there, in its own place: not one of the registered tabs. */
    static final CreativeTab SEARCH = new CreativeTab(new NamespacedKey("krimson", "search"),
            Component.translatable("itemGroup.search"), () -> new ItemStack(Material.COMPASS), item -> true);

    private CreativeTabs() {
        /* utility class */
    }

    public static CreativeTab register(String key, Component title, Supplier<ItemStack> icon, Predicate<CustomItem> filter) {
        return register(new CreativeTab(new NamespacedKey(KrimsonPlugin.getInstance(), key), title, icon, filter));
    }

    private static CreativeTab builtIn(String key, String translationKey, Material icon, Predicate<CustomItem> filter) {
        return register(new CreativeTab(new NamespacedKey("krimson", key), Component.translatable(translationKey),
                () -> new ItemStack(icon), filter));
    }

    private static CreativeTab register(CreativeTab tab) {
        Preconditions.checkState(REGISTRY.values().size() < MAX_TABS, "The creative GUI only has room for %s tabs", MAX_TABS);
        REGISTRY.register(tab);
        return tab;
    }

    private static boolean isWeapon(CustomToolItem tool) {
        return Tag.ITEMS_SWORDS.isTagged(tool.getBaseMaterial()) || OTHER_WEAPONS.contains(tool.getBaseMaterial());
    }
}
