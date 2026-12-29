package net.paulem.krimson.ui.gui.creative;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.items.CustomItem;
import net.paulem.krimson.ui.font.BitmapFont;
import net.paulem.krimson.ui.font.Fonts;
import net.paulem.krimson.ui.gui.CustomGui;
import net.paulem.krimson.ui.gui.GuiCanvas;
import net.paulem.krimson.ui.gui.GuiClick;
import net.paulem.krimson.ui.gui.TextPrompt;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * The creative inventory, for custom items: same tabs, same scroll bar, and clicks do what they do there.
 * Add tabs with {@link CreativeTabs}.
 */
public final class CreativeGui extends CustomGui {
    private static final int COLUMNS = 9;
    private static final int GRID_ROWS = 5;
    private static final int GRID_SIZE = COLUMNS * GRID_ROWS;

    /** The last row holds the tabs, then these. */
    private static final int SEARCH_COLUMN = CreativeTabs.MAX_TABS;
    private static final int UP_COLUMN = SEARCH_COLUMN + 1;
    private static final int DOWN_COLUMN = UP_COLUMN + 1;

    // Layout of the images, in GUI pixels
    private static final int SLOTS_X = 7;
    private static final int SLOT_SIZE = 18;
    private static final int TABS_Y = 107;
    private static final int BUTTONS_Y = 110;
    private static final int SCROLLER_X = 174;
    private static final int SCROLLER_Y = 18;
    private static final int SCROLLER_STEP = 3;
    /** A glyph can't move vertically, so there is one for each position of the scroll bar. */
    private static final int SCROLLER_POSITIONS = 25;

    private static final char WINDOW = '\uE100';
    private static final char TAB = '\uE101';
    private static final char SELECTED_TAB = '\uE102';
    private static final char UP = '\uE103';
    private static final char UP_DISABLED = '\uE104';
    private static final char DOWN = '\uE105';
    private static final char DOWN_DISABLED = '\uE106';
    private static final char SCROLLER_DISABLED = '\uE107';
    private static final char FIRST_SCROLLER = '\uE200';

    private static final BitmapFont FONT = createFont();

    private final List<CreativeTab> tabs = CreativeTabs.REGISTRY.values().stream()
            .filter(tab -> !tab.items().isEmpty())
            .toList();
    private CreativeTab selected = tabs.isEmpty() ? CreativeTabs.SEARCH : tabs.getFirst();
    private String query = "";
    private List<ItemStack> items = List.of();
    private int scroll;

    public CreativeGui(Player viewer) {
        super(viewer, GRID_ROWS + 1);
        select(selected);
    }

    /** Registers what the GUI needs in the resource pack; must run before {@link Fonts#REGISTRY} is frozen. */
    public static void init() {
        Fonts.REGISTRY.register(FONT);
    }

    private static BitmapFont createFont() {
        BitmapFont.Builder font = BitmapFont.builder(new NamespacedKey("krimson", "creative_gui"))
                .sheet("creative_window", 222, GuiCanvas.ascent(0), "" + WINDOW)
                .sheet("creative_tabs", 19, GuiCanvas.ascent(TABS_Y), "" + TAB + SELECTED_TAB)
                .sheet("creative_buttons", 16, GuiCanvas.ascent(BUTTONS_Y), "" + UP + UP_DISABLED + DOWN + DOWN_DISABLED);
        for (int position = 0; position < SCROLLER_POSITIONS; position++) {
            font.sheet("creative_scroller", 15, GuiCanvas.ascent(SCROLLER_Y + position * SCROLLER_STEP),
                    "" + (char) (FIRST_SCROLLER + position) + (position == 0 ? SCROLLER_DISABLED : '\0'));
        }
        return font.build();
    }

    // -------------------------------------------------------------------- content

    private void select(CreativeTab tab) {
        selected = tab;
        items = tab.items().stream()
                .filter(item -> tab != CreativeTabs.SEARCH || matches(item, query))
                .map(item -> item.getItemStack().clone())
                .toList();
        scroll = 0;
    }

    private static boolean matches(CustomItem item, String query) {
        String wanted = query.toLowerCase(Locale.ROOT);
        ItemMeta meta = item.getItemStack().getItemMeta();
        Component name = meta.hasDisplayName() ? meta.displayName() : meta.hasItemName() ? meta.itemName() : Component.empty();
        return item.getKey().toString().contains(wanted)
                || PlainTextComponentSerializer.plainText().serialize(name).toLowerCase(Locale.ROOT).contains(wanted);
    }

    private int maxScroll() {
        return Math.max(0, Math.ceilDiv(items.size(), COLUMNS) - GRID_ROWS);
    }

    @Override
    protected Component title() {
        GuiCanvas canvas = new GuiCanvas(FONT).draw(0, WINDOW);
        for (int column = 0; column < tabs.size(); column++) {
            canvas.draw(slotX(column), tabs.get(column) == selected ? SELECTED_TAB : TAB);
        }
        canvas.draw(slotX(SEARCH_COLUMN), selected == CreativeTabs.SEARCH ? SELECTED_TAB : TAB);
        canvas.draw(slotX(UP_COLUMN), scroll > 0 ? UP : UP_DISABLED);
        canvas.draw(slotX(DOWN_COLUMN), scroll < maxScroll() ? DOWN : DOWN_DISABLED);
        canvas.draw(SCROLLER_X, maxScroll() == 0 ? SCROLLER_DISABLED
                : (char) (FIRST_SCROLLER + Math.round((float) scroll * (SCROLLER_POSITIONS - 1) / maxScroll())));

        boolean searching = selected == CreativeTabs.SEARCH && !query.isEmpty();
        return canvas.title(searching ? selected.title().append(Component.text(": " + query)) : selected.title());
    }

    private static int slotX(int column) {
        return SLOTS_X + column * SLOT_SIZE;
    }

    @Override
    protected void draw() {
        for (int slot = 0; slot < GRID_SIZE; slot++) {
            int index = scroll * COLUMNS + slot;
            ItemStack item = index < items.size() ? items.get(index) : null;
            button(slot, item, click -> take(click, item));
        }
        for (int column = 0; column < tabs.size(); column++) {
            CreativeTab tab = tabs.get(column);
            button(GRID_SIZE + column, tab.button(), click -> {
                select(tab);
                refresh();
            });
        }
        button(GRID_SIZE + SEARCH_COLUMN, CreativeTabs.SEARCH.button(), click -> askQuery());
        button(GRID_SIZE + UP_COLUMN, null, click -> scrollBy(click.type().isShiftClick() ? -GRID_ROWS : -1));
        button(GRID_SIZE + DOWN_COLUMN, null, click -> scrollBy(click.type().isShiftClick() ? GRID_ROWS : 1));
    }

    private void scrollBy(int rows) {
        scroll = Math.clamp(scroll + rows, 0, maxScroll());
        refresh();
    }

    private void askQuery() {
        // Another window can't be opened in the middle of a click
        KrimsonPlugin.getScheduler().runTask(viewer, () ->
                TextPrompt.open(viewer, CreativeTabs.SEARCH.title(), CreativeTabs.SEARCH.button(), query, text -> {
                    query = text;
                    select(CreativeTabs.SEARCH);
                    open();
                }));
    }

    // --------------------------------------------------------------------- clicks

    /** What vanilla's {@code CreativeModeInventoryScreen#slotClicked} does for the same click. */
    private void take(GuiClick click, @Nullable ItemStack item) {
        Player player = click.player();
        PlayerInventory inventory = player.getInventory();
        ItemStack cursor = player.getItemOnCursor();

        switch (click.type()) {
            case NUMBER_KEY -> {
                if (item != null) {
                    inventory.setItem(click.hotbarButton(), fullStack(item));
                }
            }
            case SWAP_OFFHAND -> {
                if (item != null) {
                    inventory.setItemInOffHand(fullStack(item));
                }
            }
            case MIDDLE, CREATIVE -> {
                if (item != null && cursor.isEmpty()) {
                    player.setItemOnCursor(fullStack(item));
                }
            }
            case DROP -> drop(player, item == null ? null : item.asOne());
            case CONTROL_DROP -> drop(player, item == null ? null : fullStack(item));
            // The second of two quick clicks is a DOUBLE_CLICK
            case LEFT, DOUBLE_CLICK, SHIFT_LEFT, RIGHT, SHIFT_RIGHT -> player.setItemOnCursor(
                    cursorAfter(cursor, item, click.type().isRightClick(), click.type().isShiftClick()));
            default -> {
                // Nothing in vanilla either
            }
        }
    }

    private static @Nullable ItemStack cursorAfter(ItemStack cursor, @Nullable ItemStack item, boolean right, boolean shift) {
        if (cursor.isEmpty()) {
            return item == null ? null : shift ? fullStack(item) : item.asOne();
        }
        if (right) {
            return cursor.asQuantity(cursor.getAmount() - 1);
        }
        if (item != null && cursor.isSimilar(item)) {
            return shift ? fullStack(item) : cursor.asQuantity(Math.min(cursor.getAmount() + 1, cursor.getMaxStackSize()));
        }
        return null;
    }

    private static ItemStack fullStack(ItemStack item) {
        return item.asQuantity(item.getMaxStackSize());
    }

    private static void drop(Player player, @Nullable ItemStack item) {
        if (item != null) {
            Item dropped = player.getWorld().dropItem(player.getEyeLocation(), item);
            dropped.setVelocity(player.getLocation().getDirection().multiply(0.3));
            dropped.setPickupDelay(40);
        }
    }
}
