package net.paulem.krimson.ui.gui;

import net.kyori.adventure.text.Component;
import net.paulem.krimson.KrimsonPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.DragType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A chest GUI made of buttons, for one player. Its look comes from its title: draw images in it with a
 * {@link GuiCanvas}.
 *
 * <p>Items can't be taken from or put in the GUI, but the player's own inventory stays usable.
 */
public abstract class CustomGui implements InventoryHolder {
    private static final int COLUMNS = 9;

    protected final Player viewer;
    private final int rows;
    private final Map<Integer, Consumer<GuiClick>> buttons = new HashMap<>();
    private @Nullable Inventory inventory;
    private @Nullable Component shownTitle;

    protected CustomGui(Player viewer, int rows) {
        this.viewer = viewer;
        this.rows = rows;
    }

    /** The title for the current state, background included. */
    protected abstract Component title();

    /** Places every button for the current state, with {@link #button}. */
    protected abstract void draw();

    /**
     * @param item    what to show, or {@code null} for a button that is only part of the background
     * @param onClick what any click on the slot does
     */
    protected final void button(int slot, @Nullable ItemStack item, Consumer<GuiClick> onClick) {
        getInventory().setItem(slot, item);
        buttons.put(slot, onClick);
    }

    public final void open() {
        shownTitle = title();
        inventory = Bukkit.createInventory(this, rows * COLUMNS, shownTitle);
        buttons.clear();
        draw();
        viewer.openInventory(inventory);
    }

    /** Draws the GUI again after a change of state. */
    protected final void refresh() {
        getInventory().clear();
        buttons.clear();
        draw();

        Component title = title();
        if (!title.equals(shownTitle)) {
            shownTitle = title;
            GuiTitleAccess.setTitle(viewer, title);
        }
    }

    @Override
    public final @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("The GUI was never opened");
        }
        return inventory;
    }

    // -------------------------------------------------------------------- events

    public final void handleClick(InventoryClickEvent event) {
        if (isButton(event.getRawSlot())) {
            event.setCancelled(true);
            click(event.getRawSlot(), new GuiClick(viewer, event.getClick(), event.getHotbarButton()));
        } else if (event.isShiftClick() || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            // The two ways a click in the player's inventory reaches into the GUI
            event.setCancelled(true);
        }
    }

    public final void handleDrag(InventoryDragEvent event) {
        if (event.getRawSlots().stream().noneMatch(this::isButton)) {
            return;
        }
        event.setCancelled(true);

        // Moving the mouse a little while clicking with an item is a drag over a single slot
        if (event.getRawSlots().size() == 1) {
            int slot = event.getRawSlots().iterator().next();
            ClickType type = event.getType() == DragType.EVEN ? ClickType.LEFT : ClickType.RIGHT;
            // Cancelling puts the cursor back as it was, once the event is over
            KrimsonPlugin.getScheduler().runTask(viewer, () -> {
                if (viewer.getOpenInventory().getTopInventory().getHolder() == this) {
                    click(slot, new GuiClick(viewer, type, -1));
                }
            });
        }
    }

    private boolean isButton(int rawSlot) {
        return rawSlot >= 0 && rawSlot < rows * COLUMNS;
    }

    private void click(int slot, GuiClick click) {
        Consumer<GuiClick> button = buttons.get(slot);
        if (button != null) {
            button.accept(click);
        }
    }
}
