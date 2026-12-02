package net.godlycow.org.essc.modules.shop;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.plugin.gui.GuiButton;
import net.godlycow.org.essc.plugin.gui.GuiTemplate;
import net.godlycow.org.essc.util.FormatUtil;
import net.godlycow.org.essc.util.InventoryViewCompat;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

public class ShopManager {
    private final EssentialsC plugin;
    private final ShopDatabase database;
    private final ShopTransactionLogger transactionLogger;
    private final Map<String, ShopCategory> categories;
    private final Map<String, ShopDatabase.StockEntry> stockEntries = new ConcurrentHashMap<>();
    private CompletableFuture<Void> lastStockWrite;
    private File shopFolder;
    private YamlConfiguration mainConfig;
    private ShopMainConfig shopMainConfig;
    private ShopListener shopListener;
    private ShopGuiManager shopGuiManager;

    public ShopManager(EssentialsC plugin) {
        this.plugin = plugin;
        this.database = new ShopDatabase(plugin);
        this.transactionLogger = new ShopTransactionLogger(plugin);
        this.categories = new LinkedHashMap<>();

        if (!plugin.getConfigManager().isShopEnabled()) {
            plugin.debug("Shop system is disabled");
            return;
        }

        try {
            database.connect();
            stockEntries.putAll(database.loadStock());
            loadShop();
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to initialize shop: " + e.getMessage());
        }
    }

    public void setShopListener(ShopListener listener) {
        this.shopListener = listener;
    }

    public ShopListener getShopListener() {
        return shopListener;
    }

    public ShopTransactionLogger getTransactionLogger() {
        return transactionLogger;
    }

    public void setShopGuiManager(ShopGuiManager shopGuiManager) {
        this.shopGuiManager = shopGuiManager;
    }

    private void loadShop() {
        shopFolder = new File(plugin.getDataFolder(), "shop");
        if (!shopFolder.exists()) {
            shopFolder.mkdirs();
        }

        saveResourceFiles();

        File mainFile = new File(shopFolder, "main.yml");
        if (!mainFile.exists()) {
            createDefaultMainFile(mainFile);
        }
        mainConfig = YamlConfiguration.loadConfiguration(mainFile);
        shopMainConfig = new ShopMainConfig(mainConfig);

        ConfigurationSection catsSection = mainConfig.getConfigurationSection("categories");
        if (catsSection != null) {
            for (String key : catsSection.getKeys(false)) {
                loadCategory(key, catsSection.getConfigurationSection(key));
            }
        }

        plugin.debug("Loaded " + categories.size() + " shop categories");
    }

    private void saveResourceFiles() {
        File shopDir = new File(plugin.getDataFolder(), "shop");
        if (!shopDir.exists()) {
            shopDir.mkdirs();
        }

        String[] files = {"main.yml", "farming.yml", "mining.yml", "spawners.yml", "enchanted_books.yml", "tools.yml", "blocks.yml", "redstone.yml", "misc.yml", "combat.yml", "food.yml", "colored_blocks.yml" };

        //on an existing shop, only restore files that main.yml still uses
        File mainFile = new File(shopDir, "main.yml");
        Set<String> referenced = mainFile.exists() ? referencedFiles(mainFile) : null;

        for (String fileName : files) {
            if (referenced != null && !referenced.contains(fileName)) continue;
            File file = new File(shopDir, fileName);
            if (!file.exists()) {
                plugin.saveResource("shop/" + fileName, false);
            }
        }
    }

    private Set<String> referencedFiles(File mainFile) {
        Set<String> result = new HashSet<>();
        ConfigurationSection section = YamlConfiguration.loadConfiguration(mainFile).getConfigurationSection("categories");

        if (section == null) {
            return result;
        }

        for (String key : section.getKeys(false)) {
            result.add(section.getString(key + ".file", key + ".yml"));
        }
        return result;
    }

    private Material parseMaterial( String name, String owner) {

        Material material =  name == null ? null : Material.matchMaterial(name);

        if (material == null || material.isAir() || !material.isItem()) {
            plugin.getLogger().warning("[Shop] Invalid material '" + name + "' for " + owner);
            return null;
        }
        return material;
    }

    private void loadCategory(String id, ConfigurationSection section) {
        if (section == null) {
            plugin.getLogger().warning("[Shop] Category '" + id + "' is not a valid section, skipping it");
            return;
        }

        ShopCategory category = new ShopCategory(id);
        category.setDisplayName(section.getString("name", id));
        Material icon = parseMaterial(section.getString("material", "CHEST"), "category '" + id + "', using CHEST");
        category.setIcon(icon != null ? icon : Material.CHEST);
        category.setTextureUrl(section.getString("texture"));
        category.setLore(readLore(section));
        category.setSlot(section.getInt("slot", 0));
        category.setFileName(section.getString("file", id + ".yml"));
        category.setPermission(section.getString("permission"));
        category.setEnabled(section.getBoolean("enabled", true));

        File itemFile = new File(shopFolder, category.getFileName());
        if (itemFile.exists()) {
            YamlConfiguration itemConfig = YamlConfiguration.loadConfiguration(itemFile);
            loadItems(category, itemConfig);
        }

        categories.put(id, category);
    }

    private void loadItems(ShopCategory category, YamlConfiguration config) {
        ConfigurationSection itemsSection = config.getConfigurationSection("items");
        if (itemsSection == null) return;

        List<ShopItem> collected = new ArrayList<>();
        List<ShopItem> unplaced = new ArrayList<>();

        for (String itemId : itemsSection.getKeys(false)) {
            ConfigurationSection itemSec = itemsSection.getConfigurationSection(itemId);
            if (itemSec == null) continue;

            String owner = "item '" + itemId + "' in category '" + category.getId() + "'";
            Material material = parseMaterial(itemSec.getString("material", "STONE"), owner + ", skipping it");
            if (material == null) continue;

            ShopItem item = new ShopItem(itemId);
            item.setCategory(category.getId());
            item.setMaterial(material);
            item.setAmount(Math.max(1, itemSec.getInt("amount", 1)));
            item.setDisplayName(itemSec.getString("name"));
            item.setLore(readLore(itemSec));
            item.setBuyPrice(itemSec.getDouble("buy-price", 0));
            item.setSellPrice(itemSec.getDouble("sell-price", 0));
            item.setBuyable(itemSec.getBoolean("buyable", true));
            item.setSellable(itemSec.getBoolean("sellable", true));
            loadStock(item, Math.max(-1, itemSec.getInt("stock", -1)));
            item.setStrictMatch(itemSec.getBoolean("strict-match", false));
            item.setPermission(itemSec.getString("permission"));
            item.setGlow(itemSec.getBoolean("glow", false));
            item.setTextureUrl(itemSec.getString("texture-url"));
            item.setSkullOwner(itemSec.getString("skull-owner"));
            item.setMaxStack(Math.max(1, Math.min(36 * 64, itemSec.getInt("max-stack", 64))));

            item.setSpawner(itemSec.getBoolean("spawner", false));
            String spawnerTypeFallback = itemSec.getString("spawner-type", itemSec.getString("spawnerType", "PIG"));
            item.setSpawnerType(spawnerTypeFallback);

            item.setEnchantedBook(itemSec.getBoolean("enchanted-book", false));
            loadEnchants(itemSec.getConfigurationSection("enchanted-book-enchants"), owner, item::addStoredEnchantment);
            loadEnchants(itemSec.getConfigurationSection("enchantments"), owner, item::addEnchantment);

            item.setCommands(itemSec.getStringList("commands"));

            item.setSlot(itemSec.getInt("slot", 0));
            item.setPage(Math.max(1, itemSec.getInt("page", 1)));

            if (!itemSec.contains("slot")) {
                unplaced.add(item);
            } else if (category.getPageItems(item.getPage()).containsKey(item.getSlot())) {
                plugin.getLogger().warning("[Shop] Slot " + item.getSlot() + " on page " + item.getPage()
                        + " is already used, moving " + owner);
                unplaced.add(item);
            } else {
                category.addItem(item);
            }
        }

        autoPlace(category, unplaced);
    }

    private void autoPlace(ShopCategory category, List<ShopItem> items) {
        if (items.isEmpty()) return;

        List<Integer> slots = buildAutoSlots();
        if (slots.isEmpty()) {
            plugin.getLogger().warning("[Shop] No free slots in shop_category.yml for category '" + category.getId() + "'");
            return;
        }

        int perPage = Math.min(shopMainConfig.getItemsPerPage(), slots.size());
        plugin.debug("Auto-assigning " + items.size() + " slots for category '" + category.getId() + "'");

        for (ShopItem item : items) {
            while (true) {
                Map<Integer, ShopItem> used = category.getPageItems(item.getPage());
                OptionalInt free = slots.stream().mapToInt(Integer::intValue)
                        .filter(slot -> !used.containsKey(slot)).findFirst();
                if (used.size() < perPage && free.isPresent()) {
                    item.setSlot(free.getAsInt());
                    category.addItem(item);
                    break;
                }
                item.setPage(item.getPage() + 1);
            }
        }
    }

    private void loadEnchants(ConfigurationSection section, String owner,  BiConsumer<Enchantment, Integer> target) {
        if (section == null)
            return;

        for (String name : section.getKeys(false)) {
            NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
            Enchantment enchantment = key == null ? null : Enchantment.getByKey(key);
            if (enchantment == null) {
                plugin.getLogger().warning("[Shop] Unknown enchantment '" + name + "' for " + owner);
                continue;
            }
            target.accept(enchantment, section.getInt(name));
        }
    }

    private String stockKey(ShopItem item) {
        return item.getCategory() + ":" + item.getId();
    }

    //changing the configured stock resets the saved one
    private void loadStock(ShopItem item, int configured) {
        ShopDatabase.StockEntry saved = stockEntries.get(stockKey(item));
        item.setConfiguredStock(configured);
        item.setStock(configured != -1 && saved != null && saved.configured() == configured ? saved.stock() : configured);
    }

    private void saveStock(ShopItem item) {
        if (item.getConfiguredStock() == -1) return;
        synchronized (stockEntries) {
            ShopDatabase.StockEntry entry = new ShopDatabase.StockEntry(item.getConfiguredStock(), item.getStock());
            stockEntries.put(stockKey(item), entry);
            lastStockWrite = database.saveStock(stockKey(item), entry);
        }
    }


    private List<String> readLore(ConfigurationSection section)
    {
        Object raw = section.get("lore");
        if (raw instanceof String single)
        {
            return single.isEmpty() ? List.of() : List.of(single);
        }

        return section.getStringList("lore");
    }

    private List<Integer> buildAutoSlots() {
        GuiTemplate template = plugin.getGuiFramework() == null ? null : plugin.getGuiFramework().getTemplate("shop_category");
        int size = template == null ? 54 : template.getSize();
        Set<Integer> buttons = new HashSet<>();
        Set<Integer> decorations = new HashSet<>();
        if (template != null) {
            for (GuiButton button : template.getItems().values()) {
                (button.isDecoration() ? decorations : buttons).addAll(button.getSlots());
            }
        }

        List<Integer> free = new ArrayList<>();
        List<Integer> covered = new ArrayList<>();
        for (int slot = 0; slot < size; slot++) {
            if (buttons.contains(slot)) continue;
            (decorations.contains(slot) ? covered : free).add(slot);
        }

        return free.isEmpty() ? covered : free;
    }

    private void createDefaultMainFile(File file) {
        YamlConfiguration config = new YamlConfiguration();

        ConfigurationSection categories = config.createSection("categories");

        ConfigurationSection farming = categories.createSection("farming");
        farming.set("name", "<b><#FFD000>Farming");
        farming.set("material", "WHEAT");
        farming.set("slot", 20);
        farming.set("file", "farming.yml");
        farming.set("lore", Arrays.asList(
                "<white>Buy and sell farming items",
                "",
                "<dark_gray>» <#FFD000>Click to open"
        ));

        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to create default shop files");
        }
    }

    public void openMainShop(Player player) {
        if (!plugin.getConfigManager().isShopEnabled()) {
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.disabled"));
            return;
        }

        if (shopGuiManager == null) {
            plugin.getLogger().warning("ShopGuiManager is not initialized!");
            return;
        }

        if (plugin.getEconomyManager() == null) {
            shopGuiManager.openMainShop(player, 0.0);
            if (shopListener != null) {
                shopListener.setSession(player, new ShopSession(null, 1));
            }
            return;
        }

        plugin.getEconomyManager().getBalance(player.getUniqueId()).thenAccept(balance -> {
            player.getScheduler().run(plugin, task -> {
                shopGuiManager.openMainShop(player, balance.doubleValue());
                if (shopListener != null) {
                    shopListener.setSession(player, new ShopSession(null, 1));
                }
            }, null);
        });
    }

    public void openCategory(Player player, String categoryId, int page) {
        ShopCategory category = categories.get(categoryId);
        if (category == null || !category.isEnabled()) {
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.invalid-category"));
            return;
        }

        if (category.getPermission() != null && !player.hasPermission(category.getPermission())) {
            player.sendMessage(plugin.getLanguageManager().get(player, "error.no_permission"));
            return;
        }

        if (shopGuiManager == null) {
            plugin.getLogger().warning("ShopGuiManager is not initialized!");
            return;
        }

        if (plugin.getEconomyManager() == null) {
            shopGuiManager.openCategory(player, category, page, 0.0);
            if (shopListener != null) {
                shopListener.setSession(player, new ShopSession(categoryId, page));
            }
            return;
        }

        plugin.getEconomyManager().getBalance(player.getUniqueId()).thenAccept(balance -> {
            player.getScheduler().run(plugin, task -> {
                shopGuiManager.openCategory(player, category, page, balance.doubleValue());
                if (shopListener != null) {
                    shopListener.setSession(player, new ShopSession(categoryId, page));
                }
            }, null);
        });
    }

    public void processPurchase(Player player, ShopItem item, int amount) {
        if (!item.isBuyable()) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.not-buyable"));
            return;
        }

        if (item.getPermission() != null && !player.hasPermission(item.getPermission())) {
            shopListener.getSounds().playNoPermission(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "error.no_permission"));
            return;
        }

        if (item.getStock() == 0) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.out-of-stock"));
            return;
        }

        if (item.getStock() > 0 && item.getStock() < amount) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.not-enough-stock"));
            return;
        }

        double totalPrice = item.getBuyPrice() * amount;

        if (!Double.isFinite(totalPrice)) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "error.internal"));
            return;
        }

        ItemStack giveItem = item.createGiveItem(amount * item.getAmount());

        if (plugin.getConfigManager().isShopStripItemNames()) {

            ItemMeta giveMeta = giveItem.getItemMeta();
            if (giveMeta != null && giveMeta.hasDisplayName())

            {
                giveMeta.displayName(null);
                giveItem.setItemMeta(giveMeta);
            }

        }

        if (plugin.getConfigManager().isShopBlockBuyWhenInventoryFull() && !canFitInInventory(player, giveItem)) {
            shopListener.getSounds().playInventoryFull(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.inventory-full"));
            return;
        }

        if (!item.takeStock(amount)) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.not-enough-stock"));
            return;
        }

        if (plugin.getEconomyManager() == null) {
            completePurchase(player, item, amount, totalPrice, giveItem);
            return;
        }

        BigDecimal price = BigDecimal.valueOf(totalPrice);
        UUID uuid = player.getUniqueId();

        plugin.getEconomyManager().has(uuid, price)
                .thenCompose(hasEnough -> hasEnough
                        ? plugin.getEconomyManager().withdraw(uuid, price).thenApply(ok -> ok ? "" : "error.internal")
                        : CompletableFuture.completedFuture("shop.not-enough-money"))
                .whenComplete((result, error) -> {
                    String failure = error != null ? "error.internal" : result;

                    if (!failure.isEmpty()) {
                        item.returnStock(amount);
                        saveStock(item);
                        player.getScheduler().run(plugin, task -> {
                            if (failure.equals("shop.not-enough-money")) {
                                shopListener.getSounds().playInsufficientFunds(player);
                            } else {
                                shopListener.getSounds().playError(player);
                            }
                            player.sendMessage(plugin.getLanguageManager().get(player, failure));
                        }, null);
                        return;
                    }

                    Runnable refund = () -> {
                        item.returnStock(amount);
                        saveStock(item);
                        plugin.getEconomyManager().deposit(uuid, price);
                    };
                    if (player.getScheduler().run(plugin,
                            task -> completePurchase(player, item, amount, totalPrice, giveItem), refund) == null) {
                        refund.run();
                    }
                });
    }

    private boolean canFitInInventory(Player player, ItemStack item) {
        int space = 0;
        for (ItemStack invItem : player.getInventory().getStorageContents()) {
            if (invItem == null || invItem.getType().isAir()) {
                space += item.getMaxStackSize();
            } else if (invItem.isSimilar(item)) {
                space += Math.max(0, invItem.getMaxStackSize() - invItem.getAmount());
            }
        }
        return space >= item.getAmount();
    }

    private void giveOrDrop(Player player, ItemStack item) {
        for (ItemStack rest : player.getInventory().addItem(item).values()) {
            int left = rest.getAmount();
            while (left > 0) {
                ItemStack drop = rest.clone();
                drop.setAmount(Math.min(left, rest.getMaxStackSize()));
                left -= drop.getAmount();
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }
        }
    }

    private void completePurchase(Player player, ShopItem item, int amount, double totalPrice, ItemStack giveItem) {
        giveOrDrop(player, giveItem);
        saveStock(item);

        if (plugin.getConfigManager().isShopLogTransactions()) {
            database.logPurchase(player.getUniqueId(), item.getId(), amount, totalPrice);
        }

        int totalItems = amount * item.getAmount();

        transactionLogger.log(ShopTransaction.of(ShopTransaction.Type.BUY, player, ShopTransaction.Source.SHOP,
                List.of(ShopTransaction.Entry.of(item, totalItems, totalPrice))));

        for (String cmd : item.getCommands()) {
            String formatted = cmd.replace("%player%", player.getName())
                    .replace("%amount%", String.valueOf(totalItems));
            plugin.getServer().getGlobalRegionScheduler().execute(plugin, () ->
                    plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), formatted));
        }

        shopListener.getSounds().playPurchase(player);

        String formattedBuyPrice = FormatUtil.formatMoney(totalPrice, plugin.getConfigManager().getEconomyFormat());

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("item", item.getDisplayName() != null ? item.getDisplayName() : item.getId());
        placeholders.put("amount", String.valueOf(totalItems));
        placeholders.put("price", String.valueOf(formattedBuyPrice));
        placeholders.put("currency", totalPrice == 1.0
                ? plugin.getConfigManager().getShopCurrencySingular()
                : plugin.getConfigManager().getShopCurrencyPlural());
        player.sendMessage(plugin.getLanguageManager().get(player, "shop.purchase-success", placeholders));

        refreshPlayerGUI(player);

        plugin.debug(player.getName() + " bought " + totalItems + "x " + item.getId() + " for " + totalPrice);
    }

    public void processSale(Player player, ShopItem item, int requested) {
        if (!item.isSellable()) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.not-sellable"));
            return;
        }

        //selling a stack but you have less left, just sell what you have instead of failing
        int available = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (matchesForSale(item, stack)) available += stack.getAmount();
        }
        int amount = Math.min(requested, available / item.getAmount());
        if (amount <= 0) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.not-enough-items"));
            return;
        }

        int totalItemsRequired = amount * item.getAmount();

        double totalPrice = item.getSellPrice() * amount;

        if (!Double.isFinite(totalPrice)) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "error.internal"));
            return;
        }

        List<ItemStack> taken = takeMatchingItems(player, item, totalItemsRequired);
        if (taken.isEmpty()) {
            shopListener.getSounds().playError(player);
            player.sendMessage(plugin.getLanguageManager().get(player, "shop.not-enough-items"));
            return;
        }

        if (plugin.getEconomyManager() == null) {
            completeSale(player, item, amount, totalPrice);
            return;
        }

        plugin.getEconomyManager().deposit(player.getUniqueId(), BigDecimal.valueOf(totalPrice))
                .whenComplete((deposited, error) -> {
                    boolean success = error == null && deposited;
                    Runnable offline = () -> {
                        if (!success) {
                            plugin.getLogger().warning("[Shop] " + player.getName() + " left before a failed sale of "
                                    + totalItemsRequired + "x " + item.getId() + " could be returned");
                        }
                    };
                    if (player.getScheduler().run(plugin, task -> {
                        if (success) {
                            completeSale(player, item, amount, totalPrice);
                            return;
                        }
                        taken.forEach(stack -> giveOrDrop(player, stack));
                        shopListener.getSounds().playError(player);
                        player.sendMessage(plugin.getLanguageManager().get(player, "error.internal"));
                    }, offline) == null) {
                        offline.run();
                    }
                });
    }

    private boolean matchesForSale(ShopItem item, ItemStack stack) {
        return item.matches(stack, !plugin.getConfigManager().isShopStripItemNames());
    }

    private List<ItemStack> takeMatchingItems(Player player, ShopItem item, int amount) {
        ItemStack[] contents = player.getInventory().getContents();
        int available = 0;
        for (ItemStack stack : contents) {
            if (matchesForSale(item, stack)) available += stack.getAmount();
        }
        if (available < amount) return List.of();

        List<ItemStack> taken = new ArrayList<>();
        int left = amount;
        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack stack = contents[slot];
            if (!matchesForSale(item, stack)) continue;

            ItemStack part = stack.clone();
            part.setAmount(Math.min(stack.getAmount(), left));
            left -= part.getAmount();
            taken.add(part);

            if (part.getAmount() == stack.getAmount()) {
                player.getInventory().setItem(slot, null);
            } else {
                stack.setAmount(stack.getAmount() - part.getAmount());
                player.getInventory().setItem(slot, stack);
            }
        }
        return taken;
    }

    private void completeSale(Player player, ShopItem item, int amount, double totalPrice) {
        if (plugin.getConfigManager().isShopLogTransactions()) {
            database.logSale(player.getUniqueId(), item.getId(), amount, totalPrice);
        }

        shopListener.getSounds().playSale(player);

        int totalItems = amount * item.getAmount();

        transactionLogger.log(ShopTransaction.of(ShopTransaction.Type.SELL, player, ShopTransaction.Source.SHOP,
                List.of(ShopTransaction.Entry.of(item, totalItems, totalPrice))));

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("item", item.getDisplayName() != null ? item.getDisplayName() : item.getId());
        placeholders.put("amount", String.valueOf(totalItems));
        placeholders.put("price", FormatUtil.formatMoney(totalPrice, plugin.getConfigManager().getEconomyFormat()));
        placeholders.put("currency", totalPrice == 1.0
                ? plugin.getConfigManager().getShopCurrencySingular()
                : plugin.getConfigManager().getShopCurrencyPlural());
        player.sendMessage(plugin.getLanguageManager().get(player, "shop.sale-success", placeholders));

        refreshPlayerGUI(player);
    }

    public void refreshPlayerGUI(Player player) {
        if (plugin.getEconomyManager() == null) {
            return;
        }

        plugin.getEconomyManager().getBalance(player.getUniqueId()).thenAccept(balance -> {
            player.getScheduler().run(plugin, task -> {
                org.bukkit.inventory.Inventory open = InventoryViewCompat.getTopInventory(player);
                if (open == null || !(InventoryViewCompat.safeHolder(open) instanceof ShopHolder holder)) {
                    return;
                }

                String templateId = holder.isMain() ? "shop_main" : "shop_category";
                shopGuiManager.updateBalanceSlot(player, balance.doubleValue(), templateId);

                if (holder.isCategory()) {
                    ShopCategory category = categories.get(holder.getCategoryId());
                    if (category == null) {
                        return;
                    }
                    shopGuiManager.refreshCategoryItems(open, player, category, holder.getPage(), balance.doubleValue());
                }
            }, null);
        });
    }

    public Map<String, ShopCategory> getCategories() {
        return categories;
    }

    public ShopCategory getCategory(String id) {
        return categories.get(id);
    }

    public ShopMainConfig getMainConfig() {
        return shopMainConfig;
    }

    public void reload() {
        if (shopGuiManager != null) {
            shopGuiManager.reload();
        }

        categories.clear();

        File mainFile = new File(shopFolder, "main.yml");
        if (mainFile.exists()) {
            mainConfig = YamlConfiguration.loadConfiguration(mainFile);
            shopMainConfig = new ShopMainConfig(mainConfig);
        }

        ConfigurationSection catsSection = mainConfig.getConfigurationSection("categories");
        if (catsSection != null) {
            for (String key : catsSection.getKeys(false)) {
                loadCategory(key, catsSection.getConfigurationSection(key));
            }
        }

        plugin.debug("Shop reloaded with " + categories.size() + " categories");
    }

    public void shutdown() {
        CompletableFuture<Void> pending = lastStockWrite;
        if (pending != null) {
            try {
                pending.get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                plugin.getLogger().warning("[Shop] Could not save stock before shutdown: " + e.getMessage());
            }
        }
        database.disconnect();
        transactionLogger.shutdown();
    }
}