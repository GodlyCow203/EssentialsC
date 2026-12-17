package net.godlycow.org.essc.language;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import me.clip.placeholderapi.PlaceholderAPI;
import net.godlycow.org.essc.EssentialsC;
import net.godlycow.org.essc.util.LegacyColorConverter;
import net.godlycow.org.essc.util.SmallCapsConverter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import net.kyori.adventure.text.minimessage.internal.parser.ParsingExceptionImpl;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LanguageManager {
    private final EssentialsC plugin;
    private final MiniMessage miniMessage;
    private final Gson gson = new Gson();

    private static final Pattern KEY_REFERENCE = Pattern.compile("<([A-Za-z0-9_.-]+)>");
    private static final Pattern TAGS_BEFORE_ITEM = Pattern.compile("((?:<[^<>/]+>)+)<item>");
    private static final TagResolver COLOR_TAGS = TagResolver.resolver(StandardTags.color(), StandardTags.gradient(), StandardTags.rainbow(), StandardTags.transition());
    private static final MiniMessage COLOR_STRIPPER = MiniMessage.builder().tags(TagResolver.resolver(COLOR_TAGS, StandardTags.reset())).build();

    private final Map<String, Map<String, String>> cache = new HashMap<>();
    private final Map<UUID, String> playerLanguages = new HashMap<>();
    private final Map<String, File> addonLangFolders = new LinkedHashMap<>(); // addon name -> its lang folder
    private String defaultLang;

    public LanguageManager(EssentialsC plugin) {
        this.plugin = plugin;
        this.miniMessage = plugin.getMiniMessage();
    }

    private boolean isPlaceholderAPIAvailable() {
        return plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") != null;
    }

    public void load(String defaultLanguage) {
        this.defaultLang = defaultLanguage;
        cache.clear();

        File langFolder = new File(plugin.getDataFolder(), "lang");
        if (!langFolder.exists()) langFolder.mkdirs();

        String[] languages = {
                "th_TH","sv_SE","fil_PH","vi_VN","id_ID","uk_UA","pl_PL","nl_NL",
                "it_IT","te_IN","ta_IN","gu_IN","bn_BD","mr_IN","hi_IN","de_DE",
                "ur_PK","tr_TR","ar_SA","ko_KR","ru_RU","ja_JP","fr_FR",
                "zh_CN","pt_BR","es_ES","en_US", "LB_lb"
        };


        updatedLangFiles.clear();
        updatedLangVersion = 0;
        for (String lang : languages) {
            File file = new File(langFolder, lang + ".json");
            if (!file.exists()) {
                plugin.saveResource("lang/" + lang + ".json", false);
            }
            migrateLangFile(plugin, "lang/" + lang + ".json", file);
        }
        if (!updatedLangFiles.isEmpty()) {
            LangUpdateNotice.record(plugin, updatedLangVersion, updatedLangFiles);
            plugin.getLogger().info("The default messages were updated (lang-version " + updatedLangVersion + "). "
                    + "Your lang files were kept; the new defaults for " + updatedLangFiles.size()
                    + " language(s) are in lang/" + LangUpdateNotice.FOLDER + "/");
        }
        loadIntoCache(defaultLanguage);
        for (String lang : languages) {
            if (!cache.containsKey(lang)) {
                loadIntoCache(lang);
            }
        }

        plugin.debug("Loaded default language: " + defaultLanguage);
    }


    private void loadIntoCache(String code) {
        String resolved = resolveLanguageCode(code);
        if (resolved != null) {
            code = resolved;
        }
        File file = new File(plugin.getDataFolder(), "lang/" + code + ".json");
        if (!file.exists()) {
            if (code.equals(defaultLang)) {
                plugin.getLogger().severe("Default language file missing: " + code + ".json");
            }
            plugin.debug("Language file not found: " + code + ".json");
            return;
        }

        Map<String, String> messages = new HashMap<>();
        try (var reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            JsonObject json = gson.fromJson(reader, JsonObject.class);
            if (json != null) {
                json.entrySet().forEach(e -> messages.put(e.getKey(), e.getValue().getAsString()));
            }
            mergeAddonMessages(code, messages);
            cache.put(code, messages);
            plugin.debug("Cached language: " + code + " (" + messages.size() + " keys)");
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to load language " + code + ": " + e.getMessage());
            plugin.debug("Exception loading " + code + ": " + e.getMessage());
        }
    }

    private void mergeAddonMessages(String code , Map<String,  String> messages) {

        for (var entry : addonLangFolders.entrySet())

        {
            File file = new File(entry.getValue(), code + ".json");
            if (!file.exists())
                continue;

            try (var reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))

            {
                JsonObject json = gson.fromJson(reader, JsonObject.class);

                if (json == null)
                    continue;

                for (var e : json.entrySet())
                {
                    if (messages.putIfAbsent(e.getKey(), e.getValue().getAsString()) != null && code.equals(defaultLang))
                    {
                        plugin.getLogger().warning("[EssentialsC] " + entry.getKey() + " lang key '" + e.getKey() + "' already exists, skipping it");
                    }
                }

            } catch (Exception e) {
                plugin.getLogger().warning("Failed to load " + entry.getKey() + " language " + code + ": " + e.getMessage());
            }
        }
    }

    public void registerAddon(Plugin addon, String... languageCodes)
    {
        File langFolder = new File(addon.getDataFolder(), "lang");

        if (!langFolder.exists())
             langFolder.mkdirs();

        for (String code : languageCodes)
        {

            String resourcePath = "lang/" + code + ".json";
            File file = new File(langFolder, code + ".json");
            if (!file.exists())

            {
                if (addon.getResource(resourcePath) == null) {
                    plugin.getLogger().warning("[EssentialsC] " + addon.getName() + " has no " + resourcePath + " in its jar !!!");
                    continue;
                }

                addon.saveResource(resourcePath, false);
            }
            migrateLangFile(addon, resourcePath, file);
        }

        addonLangFolders.put(addon.getName(), langFolder);
        for (String code : new ArrayList<>(cache.keySet())) {
            loadIntoCache(code);
        }
        plugin.debug("Registered language files for " + addon.getName());
    }

    private final ThreadLocal<Boolean> resolvingErrorInternal = ThreadLocal.withInitial(() -> false);

    public @NotNull Component get(CommandSender sender, String key, Map<String, String> placeholders) {
        String raw = resolve(sender,  key, placeholders);

        Component component;
        try
        {
            component = miniMessage.deserialize(raw);
        }
        catch (ParsingExceptionImpl e) {
            plugin.getLogger().warning("[EssentialsC] Failed to parse lang key '" + key + "' - legacy formatting codes (§,& ) detected. This only crashes on newer Adventure/MiniMessage versions (bundled with newer server forks) : (. Replace §/& codes with MiniMessage tags (e.g. <light_purple> instead of §d) , raw: " + raw);
            if (!resolvingErrorInternal.get()) {
                resolvingErrorInternal.set(true);
                try {
                    return get(sender, "error.internal");
                } finally {
                    resolvingErrorInternal.remove();
                }
            }
            String fallback = resolve(sender, "error.internal", null);
            return Component.text(fallback);
        }


        if (sender != null && !(sender instanceof Player) && plugin.getConfigManager().isChatStripColorsFromConsole()) {
            String plain = PlainTextComponentSerializer.plainText().serialize(component);
            return Component.text(plain);
        }

        return component;
    }

    public Component get(CommandSender sender, String key) {
        return get(sender, key, null);
    }

    public void sendLine(CommandSender sender, Component message) {
        if (!PlainTextComponentSerializer.plainText().serialize(message).isBlank()) {
            sender.sendMessage(message);
        }
    }

    public String getRaw(CommandSender sender, String key) {
        return resolve(sender, key, null);
    }

    public String getRaw(CommandSender sender, String key, Map<String, String> placeholders) {
        return resolve(sender, key, placeholders);
    }

    public boolean hasKey(String key)
    {
        for (Map<String, String> messages : cache.values())

        {
            if (messages.containsKey(key))
                return true;
        }

        return false;
    }

    public Set<String> getLoadedLanguages() {
        return new HashSet<>(cache.keySet());
    }

    public String getEffectiveLanguage(CommandSender sender)
    {

        String locale = resolveLocale(sender);

        if (cache.containsKey(locale))
            return locale;
        String fallbackLang = plugin.getConfigManager().getFallbackLanguage();

        if (cache.containsKey(fallbackLang))
            return fallbackLang;


        return defaultLang;
    }

    public void broadcast(String permission, String key, Map < String, String > placeholders) {

        for (Player player : plugin.getServer().getOnlinePlayers())
        {
            if (player.hasPermission(permission))

            {
                player.sendMessage(get(player, key, placeholders));
            }
        }

        CommandSender console = plugin.getServer().getConsoleSender();
        console.sendMessage(get(console, key, placeholders));
    }

    private String resolve(CommandSender sender, String key, Map<String, String> placeholders) {
        return resolve(sender, null, key, placeholders);
    }

    private String resolveLocale(CommandSender sender) {
        String locale = defaultLang;

        if (sender instanceof Player player) {
            String playerLang = playerLanguages.get(player.getUniqueId());
            if (playerLang != null) {
                locale = playerLang;
            } else {
                locale = player.locale().toString();
            }
        }

        if (!cache.containsKey(locale)) {
            String resolvedLocale = resolveLanguageCode(locale);
            if (resolvedLocale != null) {
                locale = resolvedLocale;
            }
            if (!cache.containsKey(locale)) {
                loadIntoCache(locale);
            }
        }
        return locale;
    }

    private String resolve(CommandSender sender, Player target, String key, Map<String, String> placeholders) {
        String locale = resolveLocale(sender);

        String fallbackLang = plugin.getConfigManager().getFallbackLanguage();

        Map<String, String> messages = cache.get(locale);
        if (messages == null) {
            plugin.getLogger().warning("[EssentialsC] Language '" + locale + "' not loaded, falling back to '" + fallbackLang + "'");
            if (!cache.containsKey(fallbackLang)) loadIntoCache(fallbackLang);
            messages = cache.get(fallbackLang);
        }
        if (messages == null) {
            plugin.getLogger().warning("[EssentialsC] Fallback language '" + fallbackLang + "' not loaded, falling back to default '" + defaultLang + "'");
            messages = cache.get(defaultLang);
        }
        if (messages == null) {
            plugin.getLogger().severe("[EssentialsC] No language files loaded at all — cannot resolve key '" + key + "'");
            return "<red>Missing lang files</red>";
        }

        String raw = messages.get(key);

        if (raw == null && !locale.equals(fallbackLang)) {
            Map<String, String> fallbackMessages = cache.get(fallbackLang);
            if (fallbackMessages != null) {
                raw = fallbackMessages.get(key);
                if (raw != null) {
                    plugin.getLogger().warning("[EssentialsC] Missing key '" + key + "' in '" + locale + "', using fallback '" + fallbackLang + "'");
                }
            }
        }

        if (raw == null && !locale.equals(defaultLang) && !fallbackLang.equals(defaultLang)) {
            Map<String, String> defaultMessages = cache.get(defaultLang);
            if (defaultMessages != null) {
                raw = defaultMessages.get(key);
                if (raw != null) {
                    plugin.getLogger().warning("[EssentialsC] Missing key '" + key + "' in '" + locale + "' and '" + fallbackLang + "', using default '" + defaultLang + "'");
                }
            }
        }

        if (raw == null) {
            plugin.getLogger().warning("[EssentialsC] Missing key '" + key + "' in all languages (locale='" + locale + "', fallback='" + fallbackLang + "', default='" + defaultLang + "')");
            raw = messages.getOrDefault("error.missing_key", "<red>Missing key: <key></red>");
            raw = raw.replace("<key>", key);
        }

        //has to run before the placeholders, or players could put lang keys in their input
        Set<String> placeholderNames = placeholders != null ? placeholders.keySet() : Set.of();
        raw = expandKeys(raw, messages, fallbackLang, placeholderNames, new HashSet<>(Set.of(key)));

        boolean smallCaps = plugin.getConfigManager().isSmallCapsMessages();
        if (smallCaps) raw = SmallCapsConverter.convert(raw);

        if (key.startsWith("shop.") && placeholders != null && placeholders.get("item") != null) {
            raw = applyItemColor(raw, placeholders.get("item"));
        }

        if (placeholders != null) {
            for (var entry : placeholders.entrySet()) {
                if (entry.getValue() == null) continue;
                raw = raw.replace("<" + entry.getKey() + ">", entry.getValue());
            }
        }

        String prefix = lookup("prefix", messages, fallbackLang);
        if (prefix != null) prefix = expandKeys(prefix, messages, fallbackLang, Set.of(), new HashSet<>());
        if (prefix != null) raw = raw.replace("<prefix>", smallCaps ? SmallCapsConverter.convert(prefix) : prefix);

        if (isPlaceholderAPIAvailable()) {
            Player papiPlayer = target;
            if (papiPlayer == null && placeholders != null) {
                papiPlayer = findTargetPlayer(placeholders);
            }
            if (papiPlayer == null && sender instanceof Player p) {
                papiPlayer = p;
            }
            if (papiPlayer != null) {
                raw = PlaceholderAPI.setPlaceholders(papiPlayer, raw);
                raw = LegacyColorConverter.toMiniMessage(raw);
            }
        }

        return raw;
    }

    //a color right before <item> wins over the color from the shop config
    private String applyItemColor(String raw, String itemName) {
        Matcher matcher = TAGS_BEFORE_ITEM.matcher(raw);

        return matcher.replaceAll(match -> {
            String tags = match.group(1);
            boolean hasColor = Arrays.stream(tags.substring(1, tags.length() - 1).split("><"))
                    .anyMatch(tag -> COLOR_TAGS.has(tag.split(":")[0]));

            if (!hasColor) {
                return Matcher.quoteReplacement(match.group());
            }
            return Matcher.quoteReplacement(tags + COLOR_STRIPPER.stripTags(LegacyColorConverter.toMiniMessage(itemName)));
        });
    }

    private String lookup(String key, Map<String, String> messages, String fallbackLang) {
        String value = messages.get(key);

        if (value == null && cache.containsKey(fallbackLang)) {
            value = cache.get(fallbackLang).get(key);
        }
        if (value == null && cache.containsKey(defaultLang)) {
            value = cache.get(defaultLang).get(key);
        }
        return value;
    }

    //lets messages use any other lang key, like <shop.prefix> or <rtp.main>
    private String expandKeys(String raw, Map<String, String> messages, String fallbackLang, Set<String> skip, Set<String> open) {
        Matcher matcher = KEY_REFERENCE.matcher(raw);
        StringBuilder out = new StringBuilder();

        while (matcher.find()) {
            String key = matcher.group(1);
            String value = skip.contains(key) ? null : lookup(key, messages, fallbackLang);

            if (value == null || !open.add(key)) {
                matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group()));
                continue;
            }

            matcher.appendReplacement(out, Matcher.quoteReplacement(expandKeys(value, messages, fallbackLang, skip, open)));
            open.remove(key);
        }

        return matcher.appendTail(out).toString();
    }

    public void setPlayerLanguage(UUID playerUuid, String languageCode) {
        String resolved = resolveLanguageCode(languageCode);
        String code = resolved != null ? resolved : languageCode;
        playerLanguages.put(playerUuid, code);
        if (!cache.containsKey(code)) {
            loadIntoCache(code);
        }
    }

    public String resolveLanguageCode(String langCode) {

        if (langCode == null || langCode.isEmpty()) {
            return null;
        }

        File langFolder = new File(plugin.getDataFolder(), "lang");
        File[] files = langFolder.listFiles((dir, name) -> name.endsWith(".json"));

        if (files == null) {
            return null;
        }

        for (File file : files) {
            String base = file.getName().substring(0, file.getName().length() - ".json".length());
            if (base.equalsIgnoreCase(langCode)) {
                return base;
            }
        }

        return null;
    }

    public void removePlayerLanguage(UUID playerUuid) {
        playerLanguages.remove(playerUuid);
    }

    public String getPlayerLanguage(UUID playerUuid) {
        return playerLanguages.get(playerUuid);
    }

    public boolean hasPlayerLanguage(UUID playerUuid) {
        return playerLanguages.containsKey(playerUuid);
    }

    public Map<UUID, String> getPlayerLanguages() {
        return new HashMap<>(playerLanguages);
    }

    public String getDefaultLang() {
        return defaultLang;
    }

    private Player findTargetPlayer(Map<String, String> placeholders) {
        for (String key : new String[]{"player", "target", "name"}) {
            String name = placeholders.get(key);
            if (name != null) {
                Player p = plugin.getServer().getPlayer(name);
                if (p != null) return p;
            }
        }
        return null;
    }

    public void reload() {
        plugin.debug("Reloading language manager...");
        load(defaultLang);
    }

    private static final com.google.gson.Gson PRETTY_GSON = new com.google.gson.GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private static final String LANG_VERSION_KEY = "lang-version";

    private static int langVersion(JsonObject json) {
        try {
            return json.has(LANG_VERSION_KEY) ? json.get(LANG_VERSION_KEY).getAsInt() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private final Set<String> updatedLangFiles = new TreeSet<>();
    private int updatedLangVersion = 0;


    private void writeUpdatedDefaults(File file, JsonObject defaults) throws IOException {
        File dir = new File(file.getParentFile(), LangUpdateNotice.FOLDER);

        if (!dir.exists()) dir.mkdirs();

        try (var writer =   new FileWriter(new File(dir, file.getName()), StandardCharsets.UTF_8)) {
            PRETTY_GSON.toJson(defaults, writer);
        }
    }

    private static JsonObject withLangVersion( JsonObject json, int version) {
        JsonObject out = new JsonObject();

        out.addProperty(LANG_VERSION_KEY, version);
        for (var e : json.entrySet()) {
            if (!e.getKey().equals(LANG_VERSION_KEY)) out.add(e.getKey(), e.getValue());
        }
        return out;
    }

    private void migrateLangFile(Plugin source, String resourcePath, File file) {
        if (!file.exists()) return;

        var resource = source.getResource(resourcePath);
        if (resource == null) return;

        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            JsonObject defaults = gson.fromJson(reader, JsonObject.class);
            if (defaults == null) return;

            JsonObject existing;
            try (var fr = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                existing = gson.fromJson(fr, JsonObject.class);
                if (existing == null) existing = new JsonObject();
            }

            int bundledVersion = langVersion(defaults);
            int fileVersion = langVersion(existing);
            boolean dirty = false;

            if (bundledVersion > fileVersion)
            {
                writeUpdatedDefaults(file, defaults);
                existing = withLangVersion(existing, bundledVersion);
                dirty = true;

                if (source == plugin)
                {
                    updatedLangFiles.add(file.getName());
                    updatedLangVersion = Math.max(updatedLangVersion, bundledVersion);
                }
            }

            for (var entry : defaults.entrySet()) {
                if (!existing.has(entry.getKey())) {
                    existing.add(entry.getKey(), entry.getValue());
                    dirty = true;
                    plugin.debug("Migrated missing lang key '" + entry.getKey() + "' in " + file.getPath());
                }
            }

            if (dirty) {
                try (var writer = new java.io.FileWriter(file, StandardCharsets.UTF_8)) {
                    PRETTY_GSON.toJson(existing, writer);
                }
                plugin.debug("[EssentialsC] Migrated missing keys in " + file.getPath());
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to migrate lang file " + file.getPath() + ": " + e.getMessage());
        }
    }
}