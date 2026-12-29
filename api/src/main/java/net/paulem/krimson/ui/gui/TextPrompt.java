package net.paulem.krimson.ui.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.paulem.krimson.KrimsonPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.view.AnvilView;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Asks a player for a line of text, in the only field a server can open: the anvil's. The text is submitted
 * by clicking the result or by closing the window.
 */
public final class TextPrompt implements Listener {
    private static final int INPUT_SLOT = 0;
    private static final int RESULT_SLOT = 2;
    private static final Set<TextPrompt> OPEN = new HashSet<>();

    private final Player player;
    private final ItemStack icon;
    private final Consumer<String> onSubmit;
    private final AnvilView view;
    private String text;
    private boolean submitted;

    private TextPrompt(Player player, Component title, ItemStack icon, String initialText, Consumer<String> onSubmit) {
        this.player = player;
        this.icon = icon;
        this.text = initialText;
        this.onSubmit = onSubmit;
        this.view = MenuType.ANVIL.builder().title(title).checkReachable(false).build(player);
    }

    /**
     * @param icon     shown next to the field
     * @param onSubmit receives the trimmed text; opening another inventory from there is fine
     */
    public static void open(Player player, Component title, ItemStack icon, String initialText, Consumer<String> onSubmit) {
        TextPrompt prompt = new TextPrompt(player, title, icon, initialText, onSubmit);
        Bukkit.getPluginManager().registerEvents(prompt, KrimsonPlugin.getInstance());
        OPEN.add(prompt);
        // The field starts with the name of the item being renamed
        prompt.view.setItem(INPUT_SLOT, prompt.named(initialText));
        player.openInventory(prompt.view);
    }

    /** Listeners are already dead when the plugin stops: without this, players would keep the icons. */
    public static void closeAll() {
        for (TextPrompt prompt : List.copyOf(OPEN)) {
            prompt.dispose();
            prompt.player.closeInventory();
        }
    }

    private ItemStack named(String name) {
        ItemStack stack = icon.clone();
        stack.editMeta(meta -> {
            meta.itemName(Component.empty());
            // Without a custom name, the client sends an empty text when what is typed is the item's name
            if (!name.isEmpty()) {
                meta.displayName(Component.text(name).decoration(TextDecoration.ITALIC, false));
            }
        });
        return stack;
    }

    private void submit() {
        if (submitted) {
            return;
        }
        submitted = true;
        KrimsonPlugin.getScheduler().runTask(player, () -> {
            onSubmit.accept(text.trim());
            if (OPEN.contains(this)) {
                player.closeInventory();
            }
        });
    }

    private void dispose() {
        OPEN.remove(this);
        HandlerList.unregisterAll(this);
        // An anvil gives back what it holds when it closes
        view.getTopInventory().clear();
        view.setCursor(null);
    }

    private boolean isMine(HumanEntity who) {
        return who.getUniqueId().equals(player.getUniqueId());
    }

    @EventHandler
    public void onType(PrepareAnvilEvent event) {
        if (!isMine(event.getView().getPlayer())) {
            return;
        }
        String typed = event.getView().getRenameText();
        if (typed != null) {
            text = typed;
        }
        event.setResult(named(text));
        event.getView().setRepairCost(0);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (isMine(event.getWhoClicked())) {
            event.setCancelled(true);
            if (event.getRawSlot() == RESULT_SLOT) {
                submit();
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (isMine(event.getWhoClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        // Opening the prompt closes the window that was there before
        if (!isMine(event.getPlayer()) || !event.getView().equals(view)) {
            return;
        }
        dispose();
        if (event.getReason() == InventoryCloseEvent.Reason.PLAYER) {
            submit();
        }
    }
}
