package net.godlycow.org.essc.modules.auction;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.modules.shop.ShopItem;
import net.godlycow.org.essc.modules.shop.sell.SellManager;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class AuctionManager implements Listener {
    private final EssentialsC plugin;
    private final AuctionStorage storage;
    private final AuctionEconomy economy;

    private final Map<Integer, Auction> activeAuctions = new ConcurrentHashMap<>();
    private final Map<UUID, List<ItemStack>> expiredItems = new ConcurrentHashMap<>();
    private final Set<UUID> claiming = ConcurrentHashMap.newKeySet();
    private final Map<UUID, List<SellHistoryEntry>> sellHistory = new ConcurrentHashMap<>();
    private final Map<UUID, List<BuyHistoryEntry>> buyHistory = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> notificationsCache = new ConcurrentHashMap<>();

    public AuctionManager(EssentialsC plugin) {
        this.plugin = plugin;
        this.storage = new AuctionStorage(plugin);
        this.economy = new AuctionEconomy(plugin);

        try {
            storage.connect();
            loadAuctions();
            startExpiryTask();
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to initialize AuctionManager: " + e.getMessage());
        }
    }

    public int getMaxAuctions(Player player) {
        if (player.hasPermission("essentialsc.ah.bypass.limit")) {
            return Integer.MAX_VALUE;
        }

        for (int i = 100; i >= 1; i--) {
            if (player.hasPermission("essentialsc.ah.listings." + i)) {
                return i;
            }
        }

        return plugin.getConfigManager().getAHMaxAuctions();
    }

    private boolean isCustomItemBlacklisted(ItemStack item,  List<Map<String, Object>> customBlacklist) {

        ItemMeta meta = item.getItemMeta();



        String displayName = null;
        Integer customModelData = null;

        if (meta != null) {
            if (meta.hasDisplayName()) {
                displayName =
                        LegacyComponentSerializer.legacySection()
                        .serialize(meta.displayName()).toLowerCase();
            }

            if (meta.hasCustomModelData()) {
                customModelData = meta.getCustomModelData();
            }
        }


        for ( Map<String, Object> entry : customBlacklist) {

            String entryMaterial = entry.containsKey("material")
                     ? String.valueOf(entry.get("material")).toUpperCase() : null;

            String entryName = entry.containsKey("name")
                    ? String.valueOf(entry.get("name")).toLowerCase()
                     : null;

            Integer entryCmd = entry.containsKey("custom-model-data")
                    ? Integer.parseInt(String.valueOf(entry.get("custom-model-data"))) : null;

            if (entryMaterial != null && !item.getType().name().equals(entryMaterial))
                continue;

            if (entryName != null && (displayName == null || !displayName.contains(entryName)))
                continue;


            if (entryCmd != null && (customModelData == null || !customModelData.equals(entryCmd)))
                continue;

            return true;
        }
        
        return false;
    }

    private void loadAuctions() {
        storage.loadActiveAuctions().thenAccept(auctions -> {
            auctions.forEach(a -> activeAuctions.put(a.getId(), a));
            plugin.debug("Loaded " + auctions.size() + " auctions");
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        UUID uuid = player.getUniqueId();

        storage.loadExpiredItems(uuid).thenAccept(items -> {
            if (!items.isEmpty()) {
                expiredItems.put(uuid, Collections.synchronizedList(new ArrayList<>(items)));
                player.sendMessage(plugin.getLanguageManager().get(player,
                        "ah.expired_waiting", Map.of("count", String.valueOf(items.size()))));
            }
        });

        storage.loadNotificationsEnabled(uuid).thenAccept(enabled ->
                notificationsCache.put(uuid, enabled));

        deliverPendingSaleNotifications(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        expiredItems.remove(e.getPlayer().getUniqueId());
        claiming.remove(e.getPlayer().getUniqueId());
    }

    private void deliverPendingSaleNotifications(Player player) {
        storage.loadAndClearSaleNotifications(player.getUniqueId()).thenAccept(notifications -> {
            if (notifications.isEmpty()) return;
            player.getScheduler().run(plugin, task -> {
                if (!player.isOnline()) return;
                for (AuctionStorage.SaleNotification n : notifications) {
                    player.sendMessage(plugin.getLanguageManager().get(player, "ah.sold", Map.of(
                            "item", n.itemName(),
                            "currency",plugin.getConfigManager().getCurrencyPlural(),
                            "price", plugin.getEconomyManager().formatPlain(BigDecimal.valueOf(n.price())),
                            "buyer", n.buyerName()
                    )));
                }
            }, null);
        });
    }

    public CompletableFuture<Boolean> createAuction(Player seller, ItemStack item, BigDecimal price, long duration, StringBuilder failReason) {
        int max = getMaxAuctions(seller);
        long count = activeAuctions.values().stream()
                .filter(a -> a.getSellerUuid().equals(seller.getUniqueId()))
                .count();

        if (!seller.hasPermission("essentialsc.ah.bypass.limit") && count >= max) {
            failReason.append("max_auctions");
            return CompletableFuture.completedFuture(false);
        }

        if (!seller.hasPermission("essentialsc.ah.bypass.blacklist")) {
            if (!plugin.getConfigManager().isAHAllowEnchantedBooks()
                    && item.getType() == Material.ENCHANTED_BOOK) {
                failReason.append("enchanted_books_disabled");
                return CompletableFuture.completedFuture(false);
            }
            List<String> blacklist = plugin.getConfigManager().getAHBlacklistedMaterials();
            if (!blacklist.isEmpty() && blacklist.contains(item.getType().name())) {
                failReason.append("material_blacklisted");
                return CompletableFuture.completedFuture(false);
            }
            List<Map<String, Object>> customBlacklist = plugin.getConfigManager().getAHBlacklistedCustomItems();
            if (!customBlacklist.isEmpty() && isCustomItemBlacklisted(item, customBlacklist)) {
                failReason.append("material_blacklisted");
                return CompletableFuture.completedFuture(false);
            }
        }

        ItemStack clone = item.clone();
        long now = System.currentTimeMillis();

        return storage.createAuction(seller.getUniqueId(), seller.getName(), clone,
                        price.doubleValue(), now, duration)
                .thenApply(id -> {
                    if (id > 0) {
                        Auction auction = new Auction(id, seller.getUniqueId(), seller.getName(),
                                clone, price, now, duration);
                        activeAuctions.put(id, auction);
                        return true;
                    }
                    return false;
                });
    }

    public CompletableFuture<Boolean> buyAuction(Player buyer, int id) {
        Auction auction = activeAuctions.get(id);
        if (auction == null || auction.isExpired() ||
                auction.getSellerUuid().equals(buyer.getUniqueId())) {
            return CompletableFuture.completedFuture(false);
        }


        if (!canFitItem(buyer, auction.getItem())) {
            return CompletableFuture.completedFuture(false);
        }

        return economy.processPurchase(buyer, auction)
                .thenCompose(success -> finalizePurchase(buyer, auction, success));
    }

    private boolean canFitItem(Player player, ItemStack  item) {

        PlayerInventory inv = player.getInventory();
        int amount = item.getAmount();
        for (int i = 0; i < 36; i++) {

            ItemStack slot = inv.getItem(i);


            if (slot == null) {
                return true;
            }

            if (slot.isSimilar(item)) {
                amount -= slot.getMaxStackSize() - slot.getAmount();
                if (amount <= 0)
                    return true;
            }
        }

        
        return false;
    }

    private CompletableFuture<Boolean> finalizePurchase(Player buyer, Auction auction, boolean success) {
        if (!success) return CompletableFuture.completedFuture(false);

        return storage.markAuctionClaimed(auction.getId())
                .thenApply(dbSuccess -> {
                    if (dbSuccess) {
                        activeAuctions.remove(auction.getId());
                        economy.unlockAuction(auction.getId());
                        deliverPurchased(buyer, auction.getItem());
                        notifySeller(auction, buyer.getName());
                        recordHistory(auction, buyer);
                    } else {
                        economy.unlockAuction(auction.getId());
                    }
                    return dbSuccess;
                });
    }

    public CompletableFuture<Boolean> cancelAuction(Player player, int id) {
        if (!economy.tryLockAuction(id)) return CompletableFuture.completedFuture(false);

        Auction auction = activeAuctions.get(id);
        if (auction == null) {
            economy.unlockAuction(id);
            return CompletableFuture.completedFuture(false);
        }

        boolean canCancel = auction.getSellerUuid().equals(player.getUniqueId()) ||
                player.hasPermission("essentialsc.ah.admin");
        if (!canCancel) {
            economy.unlockAuction(id);
            return CompletableFuture.completedFuture(false);
        }

        return storage.markAuctionClaimed(id)
                .thenApply(success -> {
                    if (success) {
                        activeAuctions.remove(id);
                        addExpiredItem(auction.getSellerUuid(), auction.getItem());
                    }
                    economy.unlockAuction(id);
                    return success;
                });
    }

    private void addExpiredItem(UUID uuid, ItemStack item) {
        expiredItems.computeIfAbsent(uuid, k -> Collections.synchronizedList(new ArrayList<>())).add(item);
        storage.saveExpiredItem(uuid, item);
    }

    //puts an item in the players ah claim list, used when it cant go in their inventory
    public void returnItem(UUID uuid, ItemStack item) {
        addExpiredItem(uuid, item);
    }

    //this runs on the db thread, so hop to the player first. before it touched the inventory async and
    //anything that didnt fit (or a buyer that logged off) just lost the item
    private void deliverPurchased(Player buyer, ItemStack item) {
        Runnable store = () -> {
            addExpiredItem(buyer.getUniqueId(), item);
            if (buyer.isOnline()) {
                buyer.sendMessage(plugin.getLanguageManager().get(buyer, "ah.expired_waiting",
                        Map.of("count", String.valueOf(getExpiredItems(buyer.getUniqueId()).size()))));
            }
        };
        var scheduled = buyer.getScheduler().run(plugin, task -> {
            Map<Integer, ItemStack> left = buyer.getInventory().addItem(item.clone());
            if (!left.isEmpty()) {
                left.values().forEach(i -> addExpiredItem(buyer.getUniqueId(), i));
                buyer.sendMessage(plugin.getLanguageManager().get(buyer, "ah.expired_waiting",
                        Map.of("count", String.valueOf(getExpiredItems(buyer.getUniqueId()).size()))));
            }
        }, store);
        if (scheduled == null) store.run();
    }

    public boolean claimExpiredItems(Player player) {
        if (!claiming.add(player.getUniqueId())) return false;

        List<ItemStack> items = expiredItems.remove(player.getUniqueId());
        if (items == null || items.isEmpty()) {
            claiming.remove(player.getUniqueId());
            return false;
        }

        //full inventory used to just delete whatever didnt fit, keep those in the claim list now
        List<ItemStack> leftover = new ArrayList<>();
        synchronized (items) {
            for (ItemStack item : items) {
                leftover.addAll(player.getInventory().addItem(item).values());
            }
        }
        if (!leftover.isEmpty()) {
            expiredItems.put(player.getUniqueId(), Collections.synchronizedList(new ArrayList<>(leftover)));
        }

        storage.markExpiredItemsClaimed(player.getUniqueId())
                .thenRun(() -> leftover.forEach(i -> storage.saveExpiredItem(player.getUniqueId(), i)))
                .whenComplete((v, ex) -> claiming.remove(player.getUniqueId()));

        if (!leftover.isEmpty()) {
            player.sendMessage(plugin.getLanguageManager().get(player, "ah.expired_waiting",
                    Map.of("count", String.valueOf(leftover.size()))));
        }
        return true;
    }

    private void startExpiryTask() {
        plugin.getServer().getAsyncScheduler().runAtFixedRate(plugin, task -> {
            List<Auction> expired = activeAuctions.values().stream()
                    .filter(Auction::isExpired)
                    .toList();

            for (Auction auction : expired) {
                if (!economy.tryLockAuction(auction.getId())) continue;

                storage.markAuctionClaimed(auction.getId())
                        .thenRun(() -> {
                            activeAuctions.remove(auction.getId());
                            economy.unlockAuction(auction.getId());
                            addExpiredItem(auction.getSellerUuid(), auction.getItem());

                            Player seller = Bukkit.getPlayer(auction.getSellerUuid());
                            if (seller != null && seller.isOnline()) {
                                seller.sendMessage(plugin.getLanguageManager().get(seller, "ah.expired",
                                        Map.of("item", getItemDisplayName(auction.getItem()))));
                            }
                        });
            }
        }, 1, 1, TimeUnit.MINUTES);
    }

    public String getItemDisplayName(ItemStack item) {

        if (item == null || item.getType() == Material.AIR)
            return "";

        SellManager sellManager = plugin.getSellManager();
        ShopItem shopItem = sellManager == null ? null : sellManager.findMatchingShopItem(item);
        if (shopItem != null && shopItem.getDisplayName() != null && !shopItem.getDisplayName().isBlank()) {
            return shopItem.getDisplayName();
        }

        ItemMeta meta = item.getItemMeta();

        if (meta != null && meta.hasDisplayName()) {
            String custom = ChatColor.stripColor(meta.getDisplayName());
            if (custom != null && !custom.isBlank())
                return escapeMiniMessage(custom);
        }

        return escapeMiniMessage(makeMaterialReadable(item.getType().name()));
    }


    private static String escapeMiniMessage( String text) {
        return MiniMessage.miniMessage().escapeTags(text);
    }

    private static String makeMaterialReadable(String materialName) {

        StringBuilder out = new StringBuilder();
        for (String part : materialName.split("_")) {

            if (part.isEmpty())
                continue;

            if (!out.isEmpty())
                out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1)
                out.append(part.substring(1).toLowerCase(Locale.ROOT));
        }

        return out.toString();
    }



    private void notifySeller(Auction auction, String buyerName) {
        if (!plugin.getConfigManager().isAHNotifyOnSale()) return;

        boolean notificationsEnabled = notificationsCache.getOrDefault(auction.getSellerUuid(), true);
        if (!notificationsEnabled) return;

        Player seller = Bukkit.getPlayer(auction.getSellerUuid());
        String itemName = getItemDisplayName(auction.getItem());

        if (seller != null && seller.isOnline()) {
            seller.getScheduler().run(plugin, task -> {
                seller.sendMessage(plugin.getLanguageManager().get(seller, "ah.sold", Map.of(
                        "item", itemName,
                        "currency",plugin.getConfigManager().getCurrencyPlural(),
                        "price", plugin.getEconomyManager().formatPlain(auction.getPrice()),
                        "buyer", buyerName
                )));
            }, null);
        } else {
            storage.saveSaleNotification(auction.getSellerUuid(), itemName,
                    auction.getPrice().doubleValue(), buyerName);
        }
    }

    private void recordHistory(Auction auction, Player buyer) {
        SellHistoryEntry sellEntry = new SellHistoryEntry(
                auction.getId(), auction.getSellerUuid(), buyer.getName(),
                auction.getItem(), auction.getPrice(), System.currentTimeMillis()
        );
        sellHistory.computeIfAbsent(auction.getSellerUuid(), k -> new ArrayList<>()).add(0, sellEntry);
        trimHistory(sellHistory.get(auction.getSellerUuid()));

        BuyHistoryEntry buyEntry = new BuyHistoryEntry(
                auction.getId(), buyer.getUniqueId(), auction.getSellerName(),
                auction.getItem(), auction.getPrice(), System.currentTimeMillis()
        );
        buyHistory.computeIfAbsent(buyer.getUniqueId(), k -> new ArrayList<>()).add(0, buyEntry);
        trimHistory(buyHistory.get(buyer.getUniqueId()));
    }

    private <T> void trimHistory(List<T> list) {
        if (list.size() > 100) list.subList(100, list.size()).clear();
    }

    public boolean isNotificationsEnabled(UUID uuid) {
        return notificationsCache.getOrDefault(uuid, true);
    }

    public void setNotificationsEnabled(UUID uuid, boolean enabled) {
        notificationsCache.put(uuid, enabled);
        storage.saveNotificationsEnabled(uuid, enabled);
    }

    public void reload() {
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            sellHistory.clear();
            buyHistory.clear();
            //swap in the fresh data instead of clearing first, so the AH doestt look empty while it loads
            storage.loadActiveAuctions().thenAccept(auctions -> {
                Map<Integer, Auction> fresh = new HashMap<>();
                auctions.forEach(a -> fresh.put(a.getId(), a));
                activeAuctions.keySet().retainAll(fresh.keySet());
                activeAuctions.putAll(fresh);
                plugin.debug("Reloaded " + auctions.size() + " auctions");
            });
            Bukkit.getOnlinePlayers().forEach(p -> {
                storage.loadExpiredItems(p.getUniqueId()).thenAccept(items -> {
                    if (items.isEmpty()) expiredItems.remove(p.getUniqueId());
                    else expiredItems.put(p.getUniqueId(), Collections.synchronizedList(new ArrayList<>(items)));
                });
                storage.loadNotificationsEnabled(p.getUniqueId()).thenAccept(enabled ->
                        notificationsCache.put(p.getUniqueId(), enabled));
            });
        });
    }

    public void shutdown() {
        storage.disconnect();
    }

    public List<Auction> getActiveAuctions() {
        return new ArrayList<>(activeAuctions.values());
    }

    public List<Auction> getPlayerAuctions(UUID uuid) {
        return activeAuctions.values().stream()
                .filter(a -> a.getSellerUuid().equals(uuid))
                .toList();
    }

    public Optional<Auction> getAuction(int id) {
        return Optional.ofNullable(activeAuctions.get(id));
    }

    public List<ItemStack> getExpiredItems(UUID uuid) {
        return expiredItems.getOrDefault(uuid, new ArrayList<>());
    }

    public boolean hasExpiredItems(UUID uuid) {
        List<ItemStack> cached = expiredItems.get(uuid);
        return cached != null && !cached.isEmpty();
    }

    public List<SellHistoryEntry> getSellHistory(UUID uuid) {
        return sellHistory.getOrDefault(uuid, new ArrayList<>());
    }

    public List<BuyHistoryEntry> getBuyHistory(UUID uuid) {
        return buyHistory.getOrDefault(uuid, new ArrayList<>());
    }
}