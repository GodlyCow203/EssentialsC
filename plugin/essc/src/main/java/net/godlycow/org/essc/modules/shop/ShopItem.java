package net.godlycow.org.essc.modules.shop;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.util.SkullTextureUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ShopItem {
    private final String id;
    private Material material;
    private int amount;
    private String displayName;
    private List<String> lore;
    private Map<Enchantment, Integer> enchantments;
    private List<ItemFlag> itemFlags;
    private String textureUrl;
    private String base64Texture;
    private String skullOwner;
    private boolean glow;
    private Map<String, String> nbtData;

    private double buyPrice;
    private double sellPrice;
    private boolean buyable;
    private boolean sellable;
    private int slot;
    private int page;
    private String permission;
    private int stock;
    private int configuredStock;
    private boolean strictMatch;
    private int maxStack;
    private List<String> commands;
    private String category;

    private boolean spawner;
    private String spawnerType;

    private boolean enchantedBook;
    private Map<Enchantment, Integer> storedEnchantments;

    public ShopItem(String id) {
        this.id = id;
        this.lore = new ArrayList<>();
        this.enchantments = new HashMap<>();
        this.itemFlags = new ArrayList<>();
        this.nbtData = new HashMap<>();
        this.commands = new ArrayList<>();
        this.amount = 1;
        this.buyable = true;
        this.sellable = true;
        this.stock = -1;
        this.maxStack = 64;
        this.page = 1;
        this.spawner = false;
        this.spawnerType = "PIG";
        this.enchantedBook = false;
        this.storedEnchantments = new HashMap<>();
    }

    public ItemStack createItemStack() {
        Material itemMaterial = this.material;
        if (spawner && itemMaterial != Material.SPAWNER) {
            itemMaterial = Material.SPAWNER;
        }

        if (enchantedBook && itemMaterial != Material.ENCHANTED_BOOK) {
            itemMaterial = Material.ENCHANTED_BOOK;
        }

        ItemStack item = new ItemStack(itemMaterial, amount);
        ItemMeta meta = item.getItemMeta();

        if (displayName != null) {
            meta.displayName(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                    .deserialize(displayName)
                    .decoration(TextDecoration.ITALIC, false));
        }

        if (!lore.isEmpty()) {
            List<net.kyori.adventure.text.Component> loreComponents = new ArrayList<>();
            for (String line : lore) {
                loreComponents.add(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                        .deserialize(line)
                        .decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(loreComponents);
        }

        if (glow) {
            applyGlow(meta);
        }

        if (!nbtData.isEmpty()) {
            for (Map.Entry<String, String> entry : nbtData.entrySet()) {
                NamespacedKey key = new NamespacedKey(
                        JavaPlugin.getPlugin(EssentialsC.class),
                        entry.getKey()
                );
                meta.getPersistentDataContainer().set(
                        key,
                        PersistentDataType.STRING,
                        entry.getValue()
                );
            }
        }

        enchantments.forEach((ench, level) -> meta.addEnchant(ench, level, true));
        itemFlags.forEach(meta::addItemFlags);

        if (enchantedBook || itemMaterial == Material.ENCHANTED_BOOK) {
            if (meta instanceof EnchantmentStorageMeta bookMeta) {
                storedEnchantments.forEach((ench, level) -> {
                    bookMeta.addStoredEnchant(ench, level, true);
                });
            }
        }

        if (spawner || itemMaterial == Material.SPAWNER) {
            if (meta instanceof BlockStateMeta blockMeta) {
                if (blockMeta.getBlockState() instanceof CreatureSpawner cs) {
                    try {
                        EntityType entityType = EntityType.valueOf(spawnerType.toUpperCase());
                        cs.setSpawnedType(entityType);
                    } catch (IllegalArgumentException e) {
                        cs.setSpawnedType(EntityType.PIG);
                    }
                    blockMeta.setBlockState(cs);
                }
                blockMeta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
                item.setItemMeta(blockMeta);
                return item;
            }
        }

        if (itemMaterial == Material.PLAYER_HEAD && (textureUrl != null || base64Texture != null || skullOwner != null)) {
            SkullMeta skullMeta = (SkullMeta) meta;
            if (skullOwner != null) {
                skullMeta.setOwningPlayer(org.bukkit.Bukkit.getOfflinePlayer(skullOwner));
            } else {
                String textureValue = textureUrl != null ? textureUrl : base64Texture;
                SkullTextureUtil.applyTexture(skullMeta, textureValue,
                        JavaPlugin.getPlugin(EssentialsC.class).getLogger());
            }
        }

        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createGiveItem(int totalAmount) {
        Material itemMaterial = this.material;
        if (spawner) {
            itemMaterial = Material.SPAWNER;
        }
        if (enchantedBook) {
            itemMaterial = Material.ENCHANTED_BOOK;
        }

        ItemStack item = new ItemStack(itemMaterial, totalAmount);

        if (spawner || itemMaterial == Material.SPAWNER) {
            ItemMeta rawMeta = item.getItemMeta();
            if (rawMeta instanceof BlockStateMeta blockMeta) {
                if (blockMeta.getBlockState() instanceof CreatureSpawner cs) {
                    try {
                        cs.setSpawnedType(EntityType.valueOf(spawnerType.toUpperCase()));
                    } catch (IllegalArgumentException ignored) {
                        cs.setSpawnedType(EntityType.PIG);
                    }
                    blockMeta.setBlockState(cs);
                }
                blockMeta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
                NamespacedKey spawnerKey = new NamespacedKey(
                        JavaPlugin.getPlugin(EssentialsC.class), "essc_spawner_type"
                );
                blockMeta.getPersistentDataContainer().set(
                        spawnerKey, PersistentDataType.STRING, spawnerType.toUpperCase()
                );
                applyDisplayMeta(blockMeta);
                item.setItemMeta(blockMeta);
            }
            return item;
        }

        if (enchantedBook || itemMaterial == Material.ENCHANTED_BOOK) {
            ItemMeta rawMeta = item.getItemMeta();
            if (rawMeta instanceof EnchantmentStorageMeta bookMeta) {
                storedEnchantments.forEach((ench, level) -> bookMeta.addStoredEnchant(ench, level, true));
                applyDisplayMeta(bookMeta);
                item.setItemMeta(bookMeta);
            }
            return item;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            enchantments.forEach((ench, level) -> meta.addEnchant(ench, level, true));
            applyDisplayMeta(meta);
            item.setItemMeta(meta);
        }

        return item;
    }


    private void applyDisplayMeta(ItemMeta meta) {
        if (meta == null) {
            return;
        }

        if (displayName != null)
        {
            meta.displayName(MiniMessage.miniMessage()
                    .deserialize(displayName)
                    .decoration(TextDecoration.ITALIC, false));
        }

        if (!lore.isEmpty())
        {
            List<Component> loreComponents = new ArrayList<>();
            for (String line : lore) {
                loreComponents.add(MiniMessage.miniMessage()
                        .deserialize(line)
                        .decoration(TextDecoration.ITALIC, false));
            }

            meta.lore(loreComponents);
        }

        if (glow)
        {
            applyGlow(meta);
        }

        if (meta instanceof SkullMeta skullMeta
                && (textureUrl != null || base64Texture != null || skullOwner != null))
        {
            if (skullOwner != null)
            {
                skullMeta.setOwningPlayer(Bukkit.getOfflinePlayer(skullOwner));
            } else {
                String textureValue = textureUrl != null ? textureUrl : base64Texture;
                SkullTextureUtil.applyTexture(skullMeta, textureValue,
                        JavaPlugin.getPlugin(EssentialsC.class).getLogger());
            }
        }
    }

    private static void applyGlow(ItemMeta meta) {
        try {
            meta.setEnchantmentGlintOverride(true);
        } catch (NoSuchMethodError e) {
            //servers below 1.20.5
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
    }

    public Material getEffectiveMaterial() {
        if (enchantedBook) return Material.ENCHANTED_BOOK;
        if (spawner) return Material.SPAWNER;
        return material;
    }

    public double getUnitSellPrice() {
        return sellPrice / amount;
    }

    public boolean matches(ItemStack other, boolean compareName) {
        if (other == null || other.getType() != getEffectiveMaterial()) return false;

        ItemMeta meta = other.getItemMeta();
        if (meta == null) return enchantments.isEmpty() && !strictMatch;

        if (meta instanceof EnchantmentStorageMeta bookMeta) {
            if (!bookMeta.getStoredEnchants().equals(storedEnchantments)) return false;
        } else if (other.getType() == Material.SPAWNER) {
            if (!(meta instanceof BlockStateMeta blockMeta)
                    || !(blockMeta.getBlockState() instanceof CreatureSpawner cs)
                    || cs.getSpawnedType() != resolveSpawnerType()) {
                return false;
            }
        } else if (!enchantsWithoutLegacyGlow(meta).equals(enchantments)) {
            return false;
        }

        if (hasHeadTexture() && meta instanceof SkullMeta skullMeta && !matchesHead(skullMeta)) return false;

        return !strictMatch || matchesText(meta, compareName);
    }

    //glowing items sold by older versions carry a hidden Unbreaking I
    private Map<Enchantment, Integer> enchantsWithoutLegacyGlow(ItemMeta meta) {
        Map<Enchantment, Integer> enchants = new HashMap<>(meta.getEnchants());
        if (glow && !enchantments.containsKey(Enchantment.UNBREAKING)
                && meta.hasItemFlag(ItemFlag.HIDE_ENCHANTS)) {
            enchants.remove(Enchantment.UNBREAKING, 1);
        }
        return enchants;
    }

    private boolean hasHeadTexture() {
        return material == Material.PLAYER_HEAD
                && (textureUrl != null || base64Texture != null || skullOwner != null);
    }

    private boolean matchesHead(SkullMeta skullMeta) {
        if (skullOwner != null) {
            return skullMeta.getOwnerProfile() != null
                    && skullOwner.equalsIgnoreCase(skullMeta.getOwnerProfile().getName());
        }
        return SkullTextureUtil.matches(skullMeta, textureUrl != null ? textureUrl : base64Texture,
                JavaPlugin.getPlugin(EssentialsC.class).getLogger());
    }

    private boolean matchesText(ItemMeta meta, boolean compareName) {
        if (compareName && !serialize(meta.displayName()).equals(serialize(
                displayName == null ? null : MiniMessage.miniMessage().deserialize(displayName)))) {
            return false;
        }

        List<Component> otherLore = meta.lore() == null ? List.of() : meta.lore();
        if (otherLore.size() != lore.size()) return false;
        for (int i = 0; i < lore.size(); i++) {
            if (!serialize(otherLore.get(i)).equals(serialize(MiniMessage.miniMessage().deserialize(lore.get(i))))) {
                return false;
            }
        }
        return true;
    }

    private static String serialize(Component component) {
        return component == null ? "" : LegacyComponentSerializer.builder().hexColors().build().serialize(component);
    }

    private EntityType resolveSpawnerType() {
        try {
            return EntityType.valueOf(spawnerType.toUpperCase());
        } catch (IllegalArgumentException e) {
            return EntityType.PIG;
        }
    }

    public int getMatchPriority() {
        return (strictMatch ? 2 : 0) + (hasHeadTexture() ? 1 : 0);
    }

    public synchronized boolean takeStock(int count) {
        if (stock == -1) return true;
        if (stock < count) return false;
        stock -= count;
        return true;
    }

    public synchronized void returnStock(int count) {
        if (stock != -1) stock += count;
    }

    public ItemStack createDisplayItem(double playerBalance,
                                       net.kyori.adventure.text.Component buyLine,
                                       net.kyori.adventure.text.Component sellLine,
                                       net.kyori.adventure.text.Component stockLine,
                                       net.kyori.adventure.text.Component leftClick,
                                       net.kyori.adventure.text.Component rightClick) {
        ItemStack item = createItemStack();
        ItemMeta meta = item.getItemMeta();

        List<net.kyori.adventure.text.Component> newLore = new ArrayList<>();

        if (buyable) {
            newLore.add(buyLine);
        }

        if (sellable) {
            newLore.add(sellLine);
        }

        if (stock != -1) {
            newLore.add(stockLine);
        }

        newLore.add(net.kyori.adventure.text.Component.empty());

        if (meta.lore() != null) {
            newLore.addAll(meta.lore());
        }

        if (buyable) newLore.add(leftClick);
        if (sellable) newLore.add(rightClick);

        meta.lore(newLore);
        item.setItemMeta(meta);
        return item;
    }


    public String getId() {
        return id;
    }
    public Material getMaterial() {
        return material;
    }
    public void setMaterial(Material material) {
        this.material = material;
    }
    public int getAmount() {
        return amount;
    }
    public void setAmount(int amount) {
        this.amount = amount;
    }
    public String getDisplayName() {
        return displayName;
    }
    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }
    public List<String> getLore() {
        return lore;
    }
    public void setLore(List<String> lore) {
        this.lore = lore;
    }
    public double getBuyPrice() {
        return buyPrice;
    }
    public void setBuyPrice(double buyPrice) {
        this.buyPrice = buyPrice;
    }
    public double getSellPrice() {
        return sellPrice;
    }
    public void setSellPrice(double sellPrice) {
        this.sellPrice = sellPrice;
    }
    public boolean isBuyable() {
        return buyable;
    }
    public void setBuyable(boolean buyable) {
        this.buyable = buyable;
    }
    public boolean isSellable() {
        return sellable;
    }
    public void setSellable(boolean sellable) {
        this.sellable = sellable;
    }
    public int getSlot() {
        return slot;
    }
    public void setSlot(int slot) {
        this.slot = slot;
    }
    public int getPage() {
        return page;
    }
    public void setPage(int page) {
        this.page = page;
    }
    public String getPermission() {
        return permission;
    }
    public void setPermission(String permission) {
        this.permission = permission;
    }
    public void setStrictMatch(boolean strictMatch) {
        this.strictMatch = strictMatch;
    }
    public int getConfiguredStock() {
        return configuredStock;
    }
    public void setConfiguredStock(int configuredStock) {
        this.configuredStock = configuredStock;
    }
    public synchronized int getStock() {
        return stock;
    }
    public synchronized void setStock(int stock) {
        this.stock = stock;
    }
    public String getCategory() {
        return category;
    }
    public void setCategory(String category) {
        this.category = category;
    }
    public void setTextureUrl(String textureUrl) {
        this.textureUrl = textureUrl;
    }
    public void setSkullOwner(String skullOwner) {
        this.skullOwner = skullOwner;
    }
    public void setGlow(boolean glow) {
        this.glow = glow;
    }
    public Map<Enchantment, Integer> getEnchantments() {
        return enchantments;
    }
    public void addEnchantment(Enchantment enchantment, int level) {
        this.enchantments.put(enchantment, level);
    }
    public List<String> getCommands() {
        return commands;
    }
    public void setCommands(List<String> commands) {
        this.commands = commands;
    }
    public int getMaxStack() {
        return maxStack;
    }
    public void setMaxStack(int maxStack) {
        this.maxStack = maxStack;
    }
    public boolean isSpawner() {
        return spawner;
    }
    public void setSpawner(boolean spawner) {
        this.spawner = spawner;
    }
    public String getSpawnerType() {
        return spawnerType;
    }
    public void setSpawnerType(String spawnerType) {
        this.spawnerType = spawnerType;
    }
    public boolean isEnchantedBook() {
        return enchantedBook;
    }
    public void setEnchantedBook(boolean enchantedBook) {
        this.enchantedBook = enchantedBook;
    }
    public Map<Enchantment, Integer> getStoredEnchantments() {
        return storedEnchantments;
    }
    public void addStoredEnchantment(Enchantment enchantment, int level) {
        this.storedEnchantments.put(enchantment, level);
    }
}