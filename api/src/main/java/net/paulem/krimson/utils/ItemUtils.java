package net.paulem.krimson.utils;

import net.kyori.adventure.text.Component;
import net.paulem.krimson.KrimsonPlugin;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.stream.Collectors;

public class ItemUtils {
    /**
     * Names the item after its key ({@code tin_pickaxe} -> "Tin Pickaxe"), so it doesn't show the name of its
     * base material. Uses {@code minecraft:item_name}: a display name set afterwards still takes precedence.
     */
    public static void setDefaultName(ItemMeta meta, NamespacedKey key) {
        String name = Arrays.stream(key.getKey().split("_"))
                .filter(word -> !word.isEmpty())
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));

        meta.itemName(Component.text(name));
    }

    public static ItemStack getWithItemModel(ItemStack item, NamespacedKey modelPath) {
        if (item == null) {
            return null;
        }
        ItemStack newItem = item.clone();
        ItemMeta meta = newItem.getItemMeta();

        if (meta != null) {
            NamespacedKey newKey = new NamespacedKey(KrimsonPlugin.getInstance(), "block/" + modelPath.getKey());
            meta.setItemModel(newKey);

            newItem.setItemMeta(meta);
        }

        return newItem;
    }

    /**
     * Sets the item model to the given key verbatim (no {@code "block/"} prefix), for custom tools/armor whose
     * model lives under a different path (e.g. {@code item/...}) in the resource pack.
     */
    public static ItemStack getWithRawItemModel(ItemStack item, NamespacedKey modelKey) {
        if (item == null) {
            return null;
        }
        ItemStack newItem = item.clone();
        ItemMeta meta = newItem.getItemMeta();

        if (meta != null) {
            meta.setItemModel(modelKey);

            newItem.setItemMeta(meta);
        }

        return newItem;
    }
}
