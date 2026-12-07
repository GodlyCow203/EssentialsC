package net.godlycow.org.essc.command.auction;

import net.godlycow.org.essc.util.FormatUtil;
import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.modules.auction.gui.AhGuiManager;
import net.godlycow.org.essc.modules.auction.gui.AhItemFactory;
import net.godlycow.org.essc.modules.auction.AhSoundManager;
import net.godlycow.org.essc.modules.auction.Auction;
import net.godlycow.org.essc.command.Command;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.math.BigDecimal;
import java.util.*;

public class AhCommand extends Command {
    private final AhGuiManager guiManager;
    private final AhSoundManager soundManager;

    public AhCommand(EssentialsC plugin, AhGuiManager guiManager) {
        super(plugin, "ah", "essentialsc.ah.use", true, 0, "command.usage.ah");
        this.guiManager = guiManager;
        this.soundManager = guiManager.getSoundManager();
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!checkEnabled(sender)) return true;
        Player player = (Player) sender;

        if (args.length == 0) {
            guiManager.openMainGui(player, 1);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "sell", "s" -> handleSell(player, args);
            case "cancel", "c" -> handleCancel(player, args);
            case "expired", "e" -> guiManager.openExpiredGui(player, 1);
            case "listings", "l", "my" -> guiManager.openListingsGui(player, 1);
            case "search", "find" -> handleSearch(player, args);
            case "notifications", "notif", "notify" -> handleNotifications(player);
            case "reload", "rl" -> handleReload(player);
            case "help", "?" -> sendUsage(player);
            default -> {
                try {
                    guiManager.openMainGui(player, Integer.parseInt(sub));
                } catch (NumberFormatException e) {
                    String query = String.join(" ", args);
                    guiManager.openSearchGui(player, query, 1);
                }
            }
        }
        return true;
    }

    private boolean checkEnabled(CommandSender sender) {
        if (!plugin.getConfigManager().isAHEnabled()) {
            sender.sendMessage(lang.get(sender, "ah.disabled"));
            return false;
        }
        if (plugin.getAuctionManager() == null) {
            sender.sendMessage(lang.get(sender, "ah.not_loaded"));
            return false;
        }
        return true;
    }

    private void handleNotifications(Player player) {
        if (!player.hasPermission("essentialsc.ah.notifications")) {
            player.sendMessage(lang.get(player, "error.no_permission"));
            soundManager.playError(player);
            return;
        }

        boolean current = plugin.getAuctionManager().isNotificationsEnabled(player.getUniqueId());
        boolean newValue = !current;
        plugin.getAuctionManager().setNotificationsEnabled(player.getUniqueId(), newValue);
        player.sendMessage(lang.get(player, newValue
                ? "ah.notifications.enabled"
                : "ah.notifications.disabled"));
        soundManager.playClick(player);
    }

    private void handleSearch(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(lang.get(player, "command.usage.ah_search"));
            soundManager.playError(player);
            return;
        }

        String query = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        guiManager.openSearchGui(player, query, 1);
    }

    private void handleSell(Player player, String[] args) {
        if (!player.hasPermission("essentialsc.ah.sell")) {
            player.sendMessage(lang.get(player, "error.no_permission"));
            soundManager.playError(player);
            return;
        }

        if (args.length < 2) {
            player.sendMessage(lang.get(player, "command.usage.ah_sell"));
            return;
        }

        BigDecimal price = parsePrice(player, args[1]);
        if (price == null) return;

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir()) {
            player.sendMessage(lang.get(player, "ah.no_item"));
            soundManager.playError(player);
            return;
        }

        if (!validatePriceLimits(player, price)) return;

        long duration = plugin.getConfigManager().getAHDuration();
        StringBuilder failReason = new StringBuilder();

        //take the item right away, before it was only removed after the db write so you could swap slots and keep it
        ItemStack listed = item.clone();
        player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));

        plugin.getAuctionManager().createAuction(player, listed, price, duration, failReason)
                .handle((result, ex) -> ex == null && Boolean.TRUE.equals(result))
                .thenAccept(success -> {
                    //if they logged off the item goes to their ah claim list instead of vanishing
                    Runnable giveBackOffline = () -> {
                        if (!success) plugin.getAuctionManager().returnItem(player.getUniqueId(), listed);
                    };
                    var scheduled = player.getScheduler().run(plugin, task -> {
                        if (success) {
                            player.sendMessage(lang.get(player, "ah.listed", Map.of(
                                    "currency",plugin.getConfigManager().getCurrencyPlural(),
                                    "price", plugin.getEconomyManager().formatPlain(price),
                                    "duration", String.valueOf(duration / 3600000)
                            )));
                            guiManager.openMainGui(player, 1);
                            soundManager.playSuccess(player);
                        } else {
                            Map<Integer, ItemStack> left = player.getInventory().addItem(listed);
                            left.values().forEach(i -> player.getWorld().dropItemNaturally(player.getLocation(), i));
                            String reason = failReason.toString();
                            String messageKey = switch (reason) {
                                case "max_auctions" -> "ah.max_auctions_reached";
                                case "enchanted_books_disabled" -> "ah.sell.enchanted_books_disabled";
                                case "material_blacklisted" -> "ah.sell.material_blacklisted";
                                default -> "ah.invalid_subcommand";
                            };
                            player.sendMessage(lang.get(player, messageKey));
                            soundManager.playError(player);
                        }
                    }, giveBackOffline);
                    if (scheduled == null) giveBackOffline.run();
                });
    }

    private BigDecimal parsePrice(Player player, String input) {
        try {
            BigDecimal price = FormatUtil.parseAmount(input);
            if (price.compareTo(BigDecimal.ZERO) <= 0) throw new NumberFormatException();
            return price;
        } catch (NumberFormatException e) {
            player.sendMessage(lang.get(player, "ah.invalid_price"));
            soundManager.playError(player);
            return null;
        }
    }

    private boolean validatePriceLimits(Player player, BigDecimal price) {
        BigDecimal min = plugin.getConfigManager().getAHMinPrice();
        BigDecimal max = plugin.getConfigManager().getAHMaxPrice();

        if (!player.hasPermission("essentialsc.ah.bypass.price.min") && price.compareTo(min) < 0) {
            player.sendMessage(lang.get(player, "ah.price_too_low",
                    Map.of("min", plugin.getEconomyManager().format(min))));
            soundManager.playError(player);
            return false;
        }

        if (max != null && !player.hasPermission("essentialsc.ah.bypass.price.max") && price.compareTo(max) > 0) {
            player.sendMessage(lang.get(player, "ah.price_too_high",
                    Map.of("max", plugin.getEconomyManager().format(max))));
            soundManager.playError(player);
            return false;
        }
        return true;
    }

    private void handleCancel(Player player, String[] args) {
        if (!player.hasPermission("essentialsc.ah.cancel")) {
            player.sendMessage(lang.get(player, "error.no_permission"));
            soundManager.playError(player);
            return;
        }

        if (args.length < 2) {
            player.sendMessage(lang.get(player, "command.usage.ah_cancel"));
            return;
        }

        int id;
        try {
            id = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            player.sendMessage(lang.get(player, "ah.invalid_id"));
            soundManager.playError(player);
            return;
        }

        plugin.getAuctionManager().cancelAuction(player, id).thenAccept(success -> {
            player.getScheduler().run(plugin, task -> {
                if (success) {
                    player.sendMessage(lang.get(player, "ah.cancelled"));
                    soundManager.playCancel(player);
                } else {
                    player.sendMessage(lang.get(player, "ah.not_your_auction"));
                    soundManager.playError(player);
                }
            }, null);
        });
    }

    private void handleReload(Player player) {
        if (!player.hasPermission("essentialsc.ah.reload")) {
            player.sendMessage(lang.get(player, "error.no_permission"));
            soundManager.playError(player);
            return;
        }
        plugin.getAuctionManager().reload();
        guiManager.reload();
        player.sendMessage(lang.get(player, "ah.reloaded"));
        soundManager.playSuccess(player);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("essentialsc.ah.use")) return Collections.emptyList();
        if (!plugin.getConfigManager().isAHEnabled()) return Collections.emptyList();

        if (args.length == 1) {
            List<String> subs = new ArrayList<>(Arrays.asList("sell", "search", "expired", "listings", "help"));
            if (sender.hasPermission("essentialsc.ah.cancel")) subs.add("cancel");
            if (sender.hasPermission("essentialsc.ah.notifications")) subs.add("notifications");
            if (sender.hasPermission("essentialsc.ah.reload")) subs.add("reload");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("cancel") &&
                sender instanceof Player player && sender.hasPermission("essentialsc.ah.cancel")) {
            return plugin.getAuctionManager().getPlayerAuctions(player.getUniqueId()).stream()
                    .map(a -> String.valueOf(a.getId()))
                    .filter(id -> id.startsWith(args[1]))
                    .toList();
        }

        return Collections.emptyList();
    }

    public void openMainGui(Player player, int page) {
        guiManager.openMainGui(player, page);
    }

    public void openExpiredGui(Player player) {
        guiManager.openExpiredGui(player, 1);
    }

    public void openExpiredGui(Player player, int page) {
        guiManager.openExpiredGui(player, page);
    }

    public void openListingsGui(Player player, int page) {
        guiManager.openListingsGui(player, page);
    }

    public void openHistoryTypeGui(Player player) {
        guiManager.openHistoryTypeGui(player);
    }

    public void openSellHistoryGui(Player player, int page) {
        guiManager.openSellHistoryGui(player, page);
    }

    public void openBuyHistoryGui(Player player, int page) {
        guiManager.openBuyHistoryGui(player, page);
    }

    public void openConfirmBuyGui(Player player, Auction auction, String searchQuery) {
        guiManager.openConfirmBuyGui(player, auction, searchQuery);
    }

    public void openSearchGui(Player player, String query, int page) {
        guiManager.openSearchGui(player, query, page);
    }

    public void openShulkerPreviewGui(Player player, Auction auction, String returnNav, int returnPage, String searchQuery) {
        guiManager.openShulkerPreviewGui(player, auction, returnNav, returnPage, searchQuery);
    }

    public AhSoundManager getSoundManager() {
        return soundManager;
    }

    public AhItemFactory getItemFactory() {
        return guiManager.getItemFactory();
    }
}