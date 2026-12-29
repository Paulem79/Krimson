package net.paulem.krimson.ui.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/**
 * A click on a slot of a {@link CustomGui}. Nothing has moved: the handler decides what the click does,
 * usually through {@link Player#setItemOnCursor}.
 *
 * @param hotbarButton the hotbar slot whose number was pressed, for {@link ClickType#NUMBER_KEY}; -1 otherwise
 */
public record GuiClick(Player player, ClickType type, int hotbarButton) {
}
