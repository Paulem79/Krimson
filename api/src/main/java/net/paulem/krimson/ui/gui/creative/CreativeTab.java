package net.paulem.krimson.ui.gui.creative;

import net.kyori.adventure.text.Component;
import net.paulem.krimson.items.CustomItem;
import net.paulem.krimson.items.Items;
import net.paulem.krimson.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A tab of the {@link CreativeGui}. It is hidden while it has nothing to show.
 *
 * @param icon   the item whose model is drawn on the tab
 * @param filter which of the registered {@link Items} it shows, in the order of their registration
 */
public record CreativeTab(NamespacedKey key, Component title, Supplier<ItemStack> icon,
                          Predicate<CustomItem> filter) implements RegistryKey<NamespacedKey> {
    @Override
    public NamespacedKey getKey() {
        return key;
    }

    List<CustomItem> items() {
        return Items.REGISTRY.values().stream().filter(filter).toList();
    }

    /** Only borrows the icon's model: its tooltip would otherwise list its attributes. */
    ItemStack button() {
        ItemStack source = icon.get();
        ItemMeta sourceMeta = source.getItemMeta();
        ItemStack button = new ItemStack(Material.PAPER);
        button.editMeta(meta -> {
            meta.setItemModel(sourceMeta.hasItemModel() ? sourceMeta.getItemModel() : source.getType().getKey());
            meta.itemName(title);
        });
        return button;
    }
}
