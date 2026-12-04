package net.godlycow.org.essc.modules.shop.sell;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.util.InventoryViewCompat;
import net.godlycow.org.essc.modules.shop.ShopCategory;
import net.godlycow.org.essc.modules.shop.ShopItem;
import net.godlycow.org.essc.modules.shop.ShopTransaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class SellManager {
    private final EssentialsC plugin;
    private final SellListener sellListener;
    private final Map<Player, SellGUI> activeGUIs = new HashMap<>();

    public SellManager(EssentialsC plugin, SellListener sellListener) {
        this.plugin = plugin;
        this.sellListener = sellListener;
    }

    public void openSellGUI(Player player) {
        if (!plugin.getConfigManager().isSellEnabled()) {
            player.sendMessage(plugin.getLanguageManager().get(player, "sell.disabled"));
            return;
        }

        SellGUI gui = new SellGUI(plugin, this, player);
        activeGUIs.put(player, gui);
        sellListener.registerGUI(player, gui);
        gui.open();
    }


    public SellGUI getActiveGUI(Player player) {
        return activeGUIs.get(player);
    }


    public void reload() {
        for (Map.Entry<Player, SellGUI> entry : new HashMap<>(activeGUIs).entrySet()) {
            Player player = entry.getKey();
            SellGUI gui = entry.getValue();

            gui.onClose();

            if (InventoryViewCompat.getTopInventory(player)instanceof Inventory inv && InventoryViewCompat.safeHolder(inv) instanceof SellHolder) {
                player.closeInventory();
            }

            player.sendMessage(plugin.getLanguageManager().get(player, "sell.reload-closed"));
        }

        activeGUIs.clear();

        plugin.debug("SellManager reloaded - closed all open sell GUIs");
    }

    public void unregisterGUI(Player player) {
        activeGUIs.remove(player);
    }

    public double getItemWorth(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) return 0.0;

        ShopItem shopItem = findMatchingShopItem(player, item);
        if (shopItem == null || !shopItem.isSellable()) return 0.0;

        return shopItem.getUnitSellPrice() * item.getAmount();
    }

    public SellResult sellItem(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return new SellResult(0, 0, true);
        }

        ShopItem shopItem = findMatchingShopItem(player, item);
        if (shopItem == null || !shopItem.isSellable()) {
            return new SellResult(0, 0, false);
        }

        double totalPrice = shopItem.getUnitSellPrice() * item.getAmount();

        return new SellResult(item.getAmount(), totalPrice, true,
                ShopTransaction.Entry.of(shopItem, item.getAmount(), totalPrice));
    }

    public void logSale(Player player, ShopTransaction.Source source, List<ShopTransaction.Entry> entries) {
        if (plugin.getShopManager() == null || entries.isEmpty()) return;

        plugin.getShopManager().getTransactionLogger()
                .log(ShopTransaction.of(ShopTransaction.Type.SELL, player, source, entries));
    }

    public void payout(Player player, double total, List<ItemStack> sold, ShopTransaction.Source source,
                       List<ShopTransaction.Entry> entries, Runnable onPaid) {
        var eco = plugin.getEconomyManager();

        if (eco == null || total <= 0) {
            logSale(player, source, entries);
            onPaid.run();

            return;
        }

        eco.deposit(player.getUniqueId(), BigDecimal.valueOf(total)).whenComplete((deposited, error) -> {
            boolean success = error == null && Boolean.TRUE.equals(deposited);

            Runnable offline = () -> {
                if (!success) {
                    plugin.getLogger().warning("[Sell] " + player.getName() + " left before a failed sale could be returned");
                }
            };

            if (player.getScheduler().run(plugin, task -> {
                if (success) {
                    logSale(player, source, entries);
                    onPaid.run();

                    return;
                }

                sold.forEach(stack ->  player.getInventory().addItem(stack).values()
                        .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left)));

                if (eco.getMaxBalance() != null) {
                    player.sendMessage(plugin.getLanguageManager().get(player, "economy.max_balance", Map.of("player", player.getName(), "max", eco.formatCompact(eco.getMaxBalance()))));

                } else {
                    player.sendMessage(plugin.getLanguageManager().get(player, "error.internal"));
                }
                
            }, offline) == null) {
                offline.run();
            }
        });
    }

    public SellResult sellHand(Player player, Consumer<SellResult> onPaid) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            return new SellResult(0, 0, false);
        }

        SellResult result = sellItem(player, hand);
        if (result.isSuccess()) {
            ItemStack sold = hand.clone();
            player.getInventory().setItemInMainHand(null);
            List<ShopTransaction.Entry> entries = result.getEntry() != null ? List.of(result.getEntry()) : List.of();
            payout(player, result.getPrice(), List.of(sold), ShopTransaction.Source.QUICKSELL_HAND, entries,
                    () -> onPaid.accept(result));
        }
        return result;
    }

    public SellResult sellInventory(Player player, Consumer<SellResult> onPaid) {
        double totalWorth = 0.0;
        int totalItems = 0;
        List<ShopTransaction.Entry> entries = new ArrayList<>();
        List<ItemStack> sold = new ArrayList<>();

        for (int i = 0; i < 36; i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (item == null || item.getType().isAir()) continue;

            ShopItem shopItem = findMatchingShopItem(player, item);
            if (shopItem == null || !shopItem.isSellable()) continue;

            double price = shopItem.getUnitSellPrice() * item.getAmount();
            totalWorth += price;
            totalItems += item.getAmount();
            entries.add(ShopTransaction.Entry.of(shopItem, item.getAmount(), price));
            sold.add(item.clone());
            player.getInventory().setItem(i, null);
        }

        SellResult result = new SellResult(totalItems, totalWorth, totalItems > 0);
        if (result.isSuccess()) {
            payout(player, totalWorth, sold, ShopTransaction.Source.QUICKSELL_INVENTORY, entries,
                    () -> onPaid.accept(result));
        }
        return result;
    }

    public double calculateInventoryWorth(Player player) {
        double total = 0.0;
        for (ItemStack item : player.getInventory().getContents()) {
            total += getItemWorth(player, item);
        }
        return total;
    }

    public ShopItem findMatchingShopItem(ItemStack item) {
        return findMatchingShopItem(null, item);
    }

    //with a player, only entries that player may use in /shop are considered
    public ShopItem findMatchingShopItem(Player player, ItemStack item) {
        if (plugin.getShopManager() == null) return null;

        boolean compareName = !plugin.getConfigManager().isShopStripItemNames();
        ShopItem best = null;

        for (ShopCategory category : plugin.getShopManager().getCategories().values()) {
            if (player != null && (!category.isEnabled() || !isAllowed(player, category.getPermission()))) continue;

            for (int page = 1; page <= category.getMaxPage(); page++) {
                for (ShopItem shopItem : category.getPageItems(page).values()) {
                    if (player != null && !isAllowed(player, shopItem.getPermission())) continue;
                    if (best != null && shopItem.getMatchPriority() <= best.getMatchPriority()) continue;
                    if (shopItem.matches(item, compareName)) best = shopItem;
                }
            }
        }
        return best;
    }

    private boolean isAllowed(Player player, String permission) {
        return permission == null || player.hasPermission(permission);
    }

    public static class SellResult {
        private final int amount;
        private final double price;
        private final boolean success;
        private final ShopTransaction.Entry entry;

        public SellResult(int amount, double price, boolean success) {
            this(amount, price, success, null);
        }

        public SellResult(int amount, double price, boolean success, ShopTransaction.Entry entry) {
            this.amount = amount;
            this.price = price;
            this.success = success;
            this.entry = entry;
        }

        public int getAmount() {
            return amount;
        }

        public double getPrice() {
            return price;
        }

        public boolean isSuccess() {
            return success;
        }

        public ShopTransaction.Entry getEntry() {
            return entry;
        }
    }
}