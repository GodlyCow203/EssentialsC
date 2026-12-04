package net.godlycow.org.essc.modules.shop.sell;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.modules.shop.ShopTransaction;
import net.godlycow.org.essc.util.ComponentHelper;
import net.godlycow.org.essc.util.FormatUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

public class SellGUI {
    private final EssentialsC plugin;
    private final SellManager sellManager;
    private final Player player;
    private final MiniMessage mm;
    private Inventory inv;
    private boolean processed = false;

    private final int size;
    private final int confirmSlot;
    private final int cancelSlot;

    public SellGUI(EssentialsC plugin, SellManager sellManager, Player player) {
        this.plugin = plugin;
        this.sellManager = sellManager;
        this.player = player;
        this.mm = MiniMessage.miniMessage();

        int rows = Math.max(4, Math.min(6, (plugin.getConfigManager().getSellGUISize() + 8) / 9));
        this.size = rows * 9;
        this.confirmSlot = size - 7;
        this.cancelSlot = size - 3;
    }

    public void open() {
        String title = plugin.getConfigManager().getSellGUITitle();

        inv = Bukkit.createInventory(new SellHolder(), size, mm.deserialize(title));

        fillBorders();
        fillEmptySlots();
        updateButtons();

        player.openInventory(inv);

        if (plugin.getConfigManager().isSellGUISounds()) {
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 1.0f, 1.0f);
        }
    }

    private void fillBorders() {
        Material borderMaterial;
        try {
            borderMaterial = Material.valueOf(plugin.getConfigManager().getSellGUIBorderMaterial().toUpperCase());
        } catch (Exception e) {
            borderMaterial = Material.GRAY_STAINED_GLASS_PANE;
        }

        ItemStack border = new ItemStack(borderMaterial);
        ItemMeta meta = border.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            border.setItemMeta(meta);
        }

        for (int slot = 0; slot < size; slot++) {
            if (isBorderSlot(slot)) inv.setItem(slot, border);
        }
    }

    private void fillEmptySlots() {
        if (!plugin.getConfigManager().isSellGUIFillEmpty()) {
            return;
        }

        Material fillMaterial;
        try {
            fillMaterial = Material.valueOf(plugin.getConfigManager().getSellGUIFillMaterial().toUpperCase());
        } catch (Exception e) {
            fillMaterial = Material.BLACK_STAINED_GLASS_PANE;
        }

        ItemStack filler = new ItemStack(fillMaterial);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            filler.setItemMeta(meta);
        }

        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null && !isInputSlot(i) && !isConfirmSlot(i) && !isCancelSlot(i)) {
                inv.setItem(i, filler);
            }
        }
    }

    public void updateButtons() {
        double totalWorth = calculateTotalWorth();
        boolean hasItems = totalWorth > 0;

        ItemStack confirmButton = new ItemStack(hasItems ? Material.LIME_DYE : Material.GRAY_DYE);
        ItemMeta confirmMeta = confirmButton.getItemMeta();

        if (hasItems) {
            confirmMeta.displayName(ComponentHelper.noItalic(plugin.getLanguageManager().get(player, "sell.gui.confirm.name")));
            String currency = totalWorth == 1.0 ?
                    plugin.getConfigManager().getShopCurrencySingular() :
                    plugin.getConfigManager().getShopCurrencyPlural();

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("amount", String.valueOf(countItems()));
            placeholders.put("worth", FormatUtil.formatMoney(totalWorth, plugin.getConfigManager().getEconomyFormat()));
            placeholders.put("currency", currency);

            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(plugin.getLanguageManager().get(player, "sell.gui.confirm.lore.items", placeholders));
            lore.add(plugin.getLanguageManager().get(player, "sell.gui.confirm.lore.worth", placeholders));
            lore.add(Component.empty());
            lore.add(plugin.getLanguageManager().get(player, "sell.gui.confirm.lore.action"));
            confirmMeta.lore(ComponentHelper.noItalic(lore));
        } else {
            confirmMeta.displayName(ComponentHelper.noItalic(plugin.getLanguageManager().get(player, "sell.gui.confirm.name")));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(plugin.getLanguageManager().get(player, "sell.gui.confirm.lore.empty"));
            confirmMeta.lore(ComponentHelper.noItalic(lore));
        }

        confirmButton.setItemMeta(confirmMeta);
        inv.setItem(confirmSlot, confirmButton);

        ItemStack cancelButton = new ItemStack(Material.RED_DYE);
        ItemMeta cancelMeta = cancelButton.getItemMeta();
        cancelMeta.displayName(ComponentHelper.noItalic(plugin.getLanguageManager().get(player, "sell.gui.cancel.name")));

        List<Component> cancelLore = new ArrayList<>();
        cancelLore.add(Component.empty());
        cancelLore.add(plugin.getLanguageManager().get(player, "sell.gui.cancel.lore.action"));
        cancelMeta.lore(ComponentHelper.noItalic(cancelLore));

        cancelButton.setItemMeta(cancelMeta);
        inv.setItem(cancelSlot, cancelButton);
    }

    public double calculateTotalWorth() {
        double total = 0.0;
        for (int slot : getInputSlots()) {
            ItemStack item = inv.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                total += sellManager.getItemWorth(player, item);
            }
        }
        return total;
    }

    public int countItems() {
        int count = 0;
        for (int slot : getInputSlots()) {
            ItemStack item = inv.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                count += item.getAmount();
            }
        }
        return count;
    }

    public void processSale() {
        if (processed) return;
        processed = true;

        double totalWorth;
        try
        {
            totalWorth = calculateTotalWorth();
        }
        catch (Exception e)
        {
            plugin.getLogger().warning("[EssentialsC] SellGUI pricing failed, returning items: " + e.getMessage());
            returnItems();
            player.sendMessage(plugin.getLanguageManager().get(player, "error.internal"));
            player.closeInventory();

            return;
        }

        if (totalWorth <= 0) {
            returnItems();
            if (plugin.getConfigManager().isSellGUISounds()) {
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            }
            player.sendMessage(plugin.getLanguageManager().get(player, "sell.error.no-sellable-items"));
            player.closeInventory();
            return;
        }

        int totalItems = 0;
        double soldWorth = 0;
        List<ShopTransaction.Entry> entries = new ArrayList<>();
        List<ItemStack> sold = new ArrayList<>();

        for (int slot : getInputSlots()) {
            ItemStack item = inv.getItem(slot);
            if (item == null || item.getType().isAir()) continue;

            SellManager.SellResult result = sellManager.sellItem(player, item);
            if (result.isSuccess()) {
                totalItems += result.getAmount();
                soldWorth += result.getPrice();
                if (result.getEntry() != null) {
                    entries.add(result.getEntry());
                }
                sold.add(item.clone());
                inv.setItem(slot, null);
            }
        }

        returnItems();
        player.closeInventory();

        int soldItems = totalItems;
        double worth = soldWorth;
        sellManager.payout(player, worth, sold, ShopTransaction.Source.SELL_GUI, entries, () -> {
            if (plugin.getConfigManager().isSellGUISounds()) {
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.5f);
            }

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("amount", String.valueOf(soldItems));
            placeholders.put("worth", FormatUtil.formatMoney(worth, plugin.getConfigManager().getEconomyFormat()));
            placeholders.put("currency", worth == 1.0 ?
                    plugin.getConfigManager().getShopCurrencySingular() :
                    plugin.getConfigManager().getShopCurrencyPlural());

            player.sendMessage(plugin.getLanguageManager().get(player, "sell.success.gui", placeholders));
        });
    }

    public void cancel() {
        if (processed) return;
        processed = true;

        returnItems();

        if (plugin.getConfigManager().isSellGUISounds()) {
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_CLOSE, 1.0f, 1.0f);
        }

        player.closeInventory();
    }

    public void onClose() {
        if (processed) return;
        processed = true;

        returnItems();
    }
    private void returnItems() {
        for (int slot : getInputSlots()) {
            ItemStack item = inv.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                player.getInventory().addItem(item).values().forEach(i ->
                        player.getWorld().dropItemNaturally(player.getLocation(), i));
            }
        }
    }

    public boolean isInputSlot(int slot) {
        return slot >= 9 && slot < size - 18 && slot % 9 != 0 && slot % 9 != 8;
    }

    public boolean isConfirmSlot(int slot) {
        return slot == confirmSlot;
    }

    public boolean isCancelSlot(int slot) {
        return slot == cancelSlot;
    }

    public boolean isBorderSlot(int slot) {
        return !isInputSlot(slot) && !isConfirmSlot(slot) && !isCancelSlot(slot);
    }

    public Inventory getInventory() {
        return inv;
    }

    public boolean isProcessed() {
        return processed;
    }

    public int[] getInputSlots() {
        return IntStream.range(0, size).filter(this::isInputSlot).toArray();
    }
}