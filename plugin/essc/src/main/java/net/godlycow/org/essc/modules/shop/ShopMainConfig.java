package net.godlycow.org.essc.modules.shop;

import org.bukkit.configuration.file.YamlConfiguration;

public class ShopMainConfig {

    private final int itemsPerPage;

    public ShopMainConfig(YamlConfiguration config) {
        int configured = config.getInt("items-per-page", 28);
        this.itemsPerPage = configured < 1 ? 28 : Math.min(54, configured);
    }

    public int getItemsPerPage() {
        return itemsPerPage;
    }
}