package net.paulem.krimson.listeners;

import net.kyori.adventure.text.Component;
import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.items.CustomItem;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import net.paulem.krimson.constants.Keys;
import net.paulem.krimson.items.Items;

import java.util.Objects;

public class MigrationListener implements Listener {
    private static void migrateInventory(HumanEntity player, Inventory inventory) {
        boolean hasMigrated = false;

        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            if (item == null || item.getItemMeta() == null || !item.getItemMeta().hasItemModel()) continue;

            ItemMeta meta = item.getItemMeta();

            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            String identifier = pdc.get(Keys.IDENTIFIER.key(), Keys.IDENTIFIER.type());

            if (identifier == null) {
                continue;
            }

            NamespacedKey key = NamespacedKey.fromString(identifier);

            if (key == null) {
                KrimsonPlugin.getInstance().getLogger().warning("Invalid item identifier: " + identifier + " for item: " + item.getType() + " in inventory of player: " + player.getName());
                continue;
            }

            CustomItem customItem = Items.REGISTRY.getOrThrow(key);

            ItemMeta reference = customItem.getItemStack().getItemMeta();

            // Only the name and model follow the reference: everything else (damage, enchantments, anvil
            // rename, amount, ...) belongs to this particular stack and must survive.
            Component itemName = reference.hasItemName() ? reference.itemName() : null;
            Component currentName = meta.hasItemName() ? meta.itemName() : null;

            if (Objects.equals(itemName, currentName) && Objects.equals(reference.getItemModel(), meta.getItemModel())) {
                continue;
            }

            meta.itemName(itemName);
            meta.setItemModel(reference.getItemModel());
            item.setItemMeta(meta);
            inventory.setItem(i, item);

            hasMigrated = true;
            KrimsonPlugin.getInstance().getLogger().info("Migrated item: " + item.getType() + " for player: " + player.getName() + " to his new reference.");
        }

        if (hasMigrated) {
            KrimsonPlugin.getInstance().getLogger().info("Migrated BlockItems in inventory of " + player.getName() + " to his new references.");
        }
    }

    @EventHandler
    public void onPlayerJoinBlockItemMigration(PlayerJoinEvent event) {
        KrimsonPlugin.getScheduler().runTaskAsynchronously(() ->
            migrateInventory(event.getPlayer(), event.getPlayer().getInventory())
        );
    }

    @EventHandler
    public void onInventoryOpenMigration(InventoryOpenEvent event) {
        KrimsonPlugin.getScheduler().runTaskAsynchronously(() ->
            migrateInventory(event.getPlayer(), event.getInventory())
        );
    }
}
