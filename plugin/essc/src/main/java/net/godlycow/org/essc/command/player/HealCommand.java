package net.godlycow.org.essc.command.player;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.command.Command;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HealCommand extends Command {

    public HealCommand(EssentialsC plugin) {
        super(plugin, "heal", "essentialsc.heal", true, 0, "command.usage.heal");
    }

    //GENERIC_MAX_HEALTH is called MAX_HEALTH since 1.21.3 and its gone on 26.4
    private static Attribute maxHealth() {
        Attribute attribute = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("max_health"));
        return attribute != null ? attribute : Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic.max_health"));
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        Player target;

        if (args.length > 0) {
            target = requireOnlinePlayer(args[0]);
            if (target != player)
                requirePermission(player, "essentialsc.heal.others");
        } else {
            target = player;
        }

        plugin.debug("Healing initiated for " + target.getName() + " by " + player.getName());

        AttributeInstance maxHealthAttribute = target.getAttribute(maxHealth());
        double maxHealth = maxHealthAttribute != null ? maxHealthAttribute.getValue() : 20.0;
        target.setHealth(maxHealth);
        plugin.debug("Set health to " + maxHealth);

        if (plugin.getConfig().getBoolean("heal.feed-player", true)) {
            target.setFoodLevel(20);
            target.setSaturation(20);
            plugin.debug("Fed player to full saturation");
        }

        target.setFireTicks(0);

        if (plugin.getConfig().getBoolean("heal.clear-negative-effects", true)) {
            var badEffects = target.getActivePotionEffects().stream()
                    .filter(e -> isNegativeEffect(e.getType()))
                    .toList();

            badEffects.forEach(e -> target.removePotionEffect(e.getType()));
            plugin.debug("Cleared " + badEffects.size() + " negative effects");
        }

        if (target == player) {
            player.sendMessage(lang.get(player, "heal.success"));
        } else {
            Map<String, String> senderPlaceholders = new HashMap<>();
            senderPlaceholders.put("player", target.getName());
            player.sendMessage(lang.get(player, "heal.success.others", senderPlaceholders));

            Map<String, String> targetPlaceholders = new HashMap<>();
            targetPlaceholders.put("healer", player.getName());
            target.sendMessage(lang.get(target, "heal.success.by", targetPlaceholders));
        }

        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 1 && sender.hasPermission("essentialsc.heal.others")) {
            return plugin.getServer().getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase().startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return Collections.emptyList();
    }

    private boolean isNegativeEffect(PotionEffectType type) {
        return type == PotionEffectType.POISON
                || type == PotionEffectType.WITHER
                || type == PotionEffectType.BLINDNESS
                || type == PotionEffectType.SLOWNESS
                || type == PotionEffectType.HUNGER
                || type == PotionEffectType.WEAKNESS
                || type == PotionEffectType.UNLUCK
                || type == PotionEffectType.MINING_FATIGUE;
    }
}