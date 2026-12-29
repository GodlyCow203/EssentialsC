package net.godlycow.org.essc.migration;

import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.command.Command;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MigrationCommand extends Command {
    private static final int WARNINGS_PER_PAGE = 8;

    private final File essentialsFolder;
    private volatile boolean running;
    private volatile List<String> lastWarnings = List.of();

    public MigrationCommand(EssentialsC plugin) {
        super(plugin, "migrate", "essentialsc.migration", false, 0, "usage.migration");
        this.essentialsFolder = new File(plugin.getDataFolder().getParentFile(), "Essentials");
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(lang.get(sender, "migration.usage"));
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "essentialsx" -> handleEssentialsX(sender, args);
            case "status" -> handleStatus(sender);
            case "warnings" -> sendWarnings(sender, args.length > 1 ? parsePage(args[1]) : 1);
            default -> sender.sendMessage(lang.get(sender, "migration.unknown_subcommand"));
        }
        return true;
    }

    private void handleEssentialsX(CommandSender sender, String[] args) {
        Set<String> parts = new LinkedHashSet<>(EssMigrator.PARTS);
        boolean only = false;
        boolean dryRun = false;
        boolean overwrite = false;

        for (int i = 1; i < args.length; i++) {
            String arg = args[i].toLowerCase();

            if (arg.equals("--dry-run")) {
                dryRun = true;
            } else if (arg.equals("--overwrite")) {
                overwrite = true;
            } else if (arg.startsWith("--no-") && EssMigrator.PARTS.contains(arg.substring(5))) {
                parts.remove(arg.substring(5));
            } else if (arg.startsWith("--only-") && EssMigrator.PARTS.contains(arg.substring(7))) {
                if (!only) {
                    parts.clear();
                }
                only = true;
                parts.add(arg.substring(7));
            } else {
                //dont ignore it, a typo in --dry-run would start the real migration
                sender.sendMessage(lang.get(sender, "migration.unknown_option",
                        Map.of("option", plugin.getMiniMessage().escapeTags(args[i]))));
                return;
            }
        }

        if (!essentialsFolder.exists()) {
            sender.sendMessage(lang.get(sender, "migration.essentialsx.not_found",
                    Map.of("path", essentialsFolder.getPath())));
            return;
        }

        if (running){
            sender.sendMessage(lang.get(sender, "migration.already_running"));
            return;
        }

        running = true;
        if (dryRun) {
            sender.sendMessage(lang.get(sender, "migration.essentialsx.dry_run"));
        }
        sender.sendMessage(lang.get(sender, "migration.essentialsx.starting"));

        EssMigrator migrator = new EssMigrator(plugin, essentialsFolder, parts, dryRun, overwrite);
        boolean isDryRun = dryRun;
        migrator.run().whenComplete((v, ex) -> {
            running = false;
            lastWarnings = List.copyOf(migrator.getWarnings());

            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "EssentialsX migration failed", cause);
                sender.sendMessage(lang.get(sender, "migration.error", Map.of("error", String.valueOf(cause.getMessage()))));
                return;
            }

            sendResult(sender, migrator, isDryRun);
        });
    }

    private void sendResult(CommandSender sender, EssMigrator migrator, boolean dryRun) {
        sender.sendMessage(lang.get(sender, dryRun ? "migration.essentialsx.dry_run" : "migration.essentialsx.complete"));
        migrator.getCounts().forEach((part, count) -> {
            Component line = lang.get(sender, "migration.result_entry",
                    Map.of("part", part, "imported", String.valueOf(count[0]), "total", String.valueOf(count[1])));
            if (count[2] > 0) {
                line = line.append(lang.get(sender, "migration.result_existing", Map.of("count", String.valueOf(count[2]))));
            }

            sender.sendMessage(line);
        });

        if (!lastWarnings.isEmpty()) {
            sendWarnings(sender, 1);
        }
    }

    private void sendWarnings(CommandSender sender, int page) {
        List<String> warnings =  lastWarnings;
        int start = Math.min((page - 1) * WARNINGS_PER_PAGE, warnings.size());
        int end = Math.min(start + WARNINGS_PER_PAGE, warnings.size());
        if (start == end){
            sender.sendMessage(lang.get(sender, "migration.no_warnings"));
            return;
        }

        sender.sendMessage(lang.get(sender, "migration.warnings_header"));
        for (String warning : warnings.subList(start, end)) {
            sender.sendMessage(lang.get(sender, "migration.warning_entry",
                    Map.of("msg", plugin.getMiniMessage().escapeTags(warning))));
        }

        if (end < warnings.size()) {
            String next = "/migrate warnings " + (page + 1);
            sender.sendMessage(lang.get(sender, "migration.warnings_more", Map.of("count", String.valueOf(warnings.size() - end)))
                    .append(lang.get(sender, "migration.warnings_next", Map.of("command", next)))
                    .clickEvent(ClickEvent.runCommand(next)));
        }
    }

    private int parsePage(String input) {
        return Math.min(Math.max(1, parseInt(input)), 100000);
    }

    private void handleStatus(CommandSender sender) {
        boolean found = essentialsFolder.exists();
        boolean hasBans = !Bukkit.getBanList(BanList.Type.PROFILE).getEntries().isEmpty();

        sender.sendMessage(lang.get(sender, "migration.status.header"));
        sender.sendMessage(lang.get(sender, "migration.status.essentialsx", Map.of("status", foundText(found))));

        if (found) {
            sender.sendMessage(lang.get(sender, "migration.status.users",
                    Map.of("count", String.valueOf(EssMigrator.ymlFiles(essentialsFolder, "userdata").length))));
            sender.sendMessage(lang.get(sender, "migration.status.warps",
                    Map.of("count", String.valueOf(EssMigrator.ymlFiles(essentialsFolder, "warps").length))));
        }
        sender.sendMessage(lang.get(sender, "migration.status.bans", Map.of("status", foundText(hasBans))));
    }

    private String foundText(boolean found) {
        return found ? "<green>Found" : "<red>Not found";
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return List.of("essentialsx", "status", "warnings");
        }
        if (!args[0].equalsIgnoreCase("essentialsx")) {
            return List.of();
        }

        List<String> options = new ArrayList<>(List.of("--dry-run", "--overwrite"));
        for (String part : EssMigrator.PARTS) {
            options.add("--no-" + part);
            options.add("--only-" + part);
        }
        return options;
    }
}
