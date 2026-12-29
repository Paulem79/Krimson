package net.paulem.krimson.ui.gui;

import io.papermc.paper.adventure.PaperAdventure;
import net.kyori.adventure.text.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

/** The only place in the GUI system that touches NMS: Bukkit can't change a title to a component. */
final class GuiTitleAccess {
    private GuiTitleAccess() {
    }

    /**
     * Shows the open window again under another title. The server keeps the same window open, so unlike with
     * {@link Player#openInventory} neither the mouse nor the item on the cursor moves.
     */
    static void setTitle(Player player, Component title) {
        ServerPlayer handle = ((CraftPlayer) player).getHandle();
        handle.connection.send(new ClientboundOpenScreenPacket(
                handle.containerMenu.containerId, handle.containerMenu.getType(), PaperAdventure.asVanilla(title)));
        handle.containerMenu.sendAllDataToRemote();
    }
}
