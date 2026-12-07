package net.godlycow.org.essc.modules.scoreboard;

import me.clip.placeholderapi.PlaceholderAPI;
import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.util.FormatUtil;
import net.godlycow.org.essc.util.LegacyColorConverter;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.cacheddata.CachedMetaData;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.util.function.Supplier;

public class PlaceholderProcessor {

    private final boolean papiEnabled;
    private final EssentialsC plugin;

    public PlaceholderProcessor(EssentialsC plugin) {
        this.plugin = plugin;
        this.papiEnabled = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;
    }

    public boolean isPapiEnabled() {
        return papiEnabled;
    }

    public String processString(Player player, String text) {
        if (text == null || text.isEmpty()) return "";

        String processed = text;
        if (papiEnabled) {
            try {
                processed = PlaceholderAPI.setPlaceholders(player, processed);
            } catch (Exception e) {
                Bukkit.getLogger().warning("PAPI failed for " + player.getName() + ": " + e.getMessage());
            }
        }

        processed = processBuiltInPlaceholders(player, processed);

        return LegacyColorConverter.toMiniMessage(processed);
    }

    private String processBuiltInPlaceholders(Player player, String text) {
        if (!text.contains("%")){
            return text;  //nothing to replace
        }

        String processed = text;
        processed = rep(processed, "%player_name%", player::getName);
        processed = rep(processed, "%player_displayname%", player::getDisplayName);
        processed = rep(processed, "%server_online%", () -> String.valueOf(Bukkit.getOnlinePlayers().size()));
        processed = rep(processed, "%server_max_players%", () -> String.valueOf(Bukkit.getMaxPlayers()));
        processed = rep(processed, "%world%", () -> player.getWorld().getName());
        processed = rep(processed, "%x%", () -> String.valueOf(player.getLocation().getBlockX()));
        processed = rep(processed, "%y%", () -> String.valueOf(player.getLocation().getBlockY()));
        processed = rep(processed, "%z%", () -> String.valueOf(player.getLocation().getBlockZ()));
        processed = rep(processed, "%ping%", () -> String.valueOf(player.getPing()));
        processed = rep(processed, "%player_ping%", () -> String.valueOf(player.getPing()));
        processed = rep(processed, "%level%", () -> String.valueOf(player.getLevel()));

        //more fallback placeholders to complete missing papi ones
        processed = rep(processed, "%statistic_player_kills%", () -> String.valueOf(player.getStatistic(Statistic.PLAYER_KILLS)));
        processed = rep(processed, "%statistic_deaths%", () -> String.valueOf(player.getStatistic(Statistic.DEATHS)));

        processed = rep(processed, "%server_tps_1%", () -> tps(0));
        processed = rep(processed, "%server_tps_5%", () -> tps(1));
        processed = rep(processed, "%server_tps_15%", () -> tps(2));
        processed = rep(processed, "%server_version%", PlaceholderProcessor::getAWayCleanerServerVersion);

        if (processed.contains("%luckperms_prefix%") || processed.contains("%luckperms_suffix%")) {
            String luckpermsPrefix = getLuckPermsPrefix(player);
            String luckpermsSuffix = getLuckPermsSuffix(player);
            processed = processed
                    .replace("%luckperms_prefix%", luckpermsPrefix)
                    .replace("%luckperms_suffix%", luckpermsSuffix);
        }

        if (processed.contains("%vault_eco_balance%") || processed.contains("%vault_eco_balance_formatted%")) {
            BigDecimal balance = getBalance(player);
            String raw = balance != null ? balance.toPlainString() : "0";
            String formatted = getVaultFormatted(player, balance);
            processed = processed
                    .replace("%vault_eco_balance%", raw)
                    .replace("%vault_eco_balance_formatted%", formatted);
        }

        return processed;
    }
    private String getLuckPermsPrefix(Player player) {
        try {
            //return empty prefix as fallback if luckp is null
            if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
                return "";
            }

            //get players metadata from luckp
            LuckPerms api = LuckPermsProvider.get();
            CachedMetaData metaData = api.getPlayerAdapter(Player.class).getMetaData(player);

            return metaData.getPrefix() != null ? metaData.getPrefix() : "";

        } catch (Exception ignored) {
            // Silent falback
        }

        return "";
    }

    private static String serverVersion;

    //version doesnt change while the server is running so just do the regex once
    private static String getAWayCleanerServerVersion() {
        if (serverVersion == null) {
            serverVersion = Bukkit.getBukkitVersion()
                    .replaceFirst("\\.build\\..*$", "")
                    .replaceFirst("-.*$", "");
        }
        return serverVersion;
    }

    //only get the value if the line actually uses the placeholder, this runs for every line every update
    private static String rep(String text, String placeholder, Supplier<String> value) {

        if (!text.contains(placeholder)){
            return text;
        }

        return text.replace(placeholder, value.get());
    }

    private static String tps(int i) {
        return String.format("%.1f", Bukkit.getServer().getTPS()[i]);
    }


    //same thing but for suffix
    private String getLuckPermsSuffix(Player player) {
        try {
            if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
                return "";
            }
            LuckPerms api = LuckPermsProvider.get();
            CachedMetaData metaData = api.getPlayerAdapter(Player.class).getMetaData(player);

            return metaData.getSuffix() != null ? metaData.getSuffix() : "";
        } catch (Exception ignored) {
            // silent fallback
        }
        return "";
    }

    private BigDecimal getBalance(Player player) {
        //use essentialscs economy because this is the same
        // manager Vault is reading from
        try {
            if (plugin.getEconomyManager() != null) {
                return plugin.getEconomyManager().getCachedBalance(player.getUniqueId());
            }
        } catch (Exception ignored) {
        }
        return BigDecimal.ZERO;
    }

    private String getVaultFormatted(Player player, BigDecimal balance) {
        if (balance == null) {
            return "0";
        }

        try {
            if (plugin.getEconomyManager() != null) {
                return plugin.getEconomyManager().formatCompact(balance);
            }
        } catch (Exception ignored) {
        }

        return FormatUtil.formatCompact(balance.doubleValue());
    }
}