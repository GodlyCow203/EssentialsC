package net.godlycow.org.essc.migration;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.godlycow.org.essc.EssentialsC;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Consumer;

//turns essentials kit lines like "dpickaxe 1 efficiency:1 name:&4Gigadrill" into kits.yml items
class EssKitParser {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final Set<String> FIREWORK_KEYS = Set.of("color", "colour", "c", "fade", "f", "shape", "type", "s", "t", "effect", "e");
    private static final Set<String> POTION_KEYS = Set.of("effect", "e", "power", "p", "amplifier", "a", "duration", "d", "splash", "s");

    //first one is the real name, the rest is what essentials also accepts
    private static final Map<String, String> ENCHANT_ALIASES = new HashMap<>();
    static {
        for (String line : """
                sharpness damageall alldamage alldmg sharp dal
                baneofarthropods damagearthropods ardmg baneofarthropod arthropod dar
                smite damageundead undeaddamage du
                efficiency digspeed minespeed cutspeed ds eff
                unbreaking durability dura d
                thorns highcrit thorn highercrit t
                fireaspect fire meleefire meleeflame fa
                knockback kback kb k
                fortune lootbonusblocks blockslootbonus fort lbb
                looting lootbonusmobs mobslootbonus mobloot lbm
                respiration oxygen breathing breath o
                protection protectionenvironmental prot protect p
                blastprotection protectionexplosions explosionsprotection explosionprotection expprot bprotection bprotect blastprotect pe
                featherfalling protectionfall fallprotection fallprot featherfall pfa
                fireprotection protectionfire flameprotection fireprotect flameprotect fireprot flameprot pf
                projectileprotection protectionprojectile projprot pp
                silktouch softtouch st
                aquaaffinity waterworker watermine ww
                flame arrowfire firearrow flamearrow af
                power arrowdamage arrowpower ad
                punch arrowknockback arrowkb arrowpunch ak
                infinity arrowinfinite infinitearrows infarrows infinite unlimited unlimitedarrows ai
                luckofthesea luck luckofsea luckofseas rodluck
                lure rodlure
                depthstrider depth strider
                frostwalker frost walker
                bindingcurse bindcurse binding bind
                vanishingcurse vanishcurse vanishing vanish
                sweepingedge sweepedge sweeping
                loyalty loyal return
                impaling impale oceandamage oceandmg
                riptide rip tide launch
                channeling channelling chanelling chaneling channel
                multishot tripleshot
                quickcharge quickdraw fastcharge fastdraw
                soulspeed soilspeed sandspeed
                windburst wind burst
                """.split("\n")) {
            String[] names = line.split(" ");
            for (String name : names) ENCHANT_ALIASES.put(name, names[0]);
        }
    }

    private final EssentialsC plugin;
    private final Consumer<String> warn;
    private final JsonObject items;
    private final YamlConfiguration customItems;

    EssKitParser(EssentialsC plugin, File essentialsFolder, Consumer<String> warn) throws IOException {
        this.plugin = plugin;
        this.warn = warn;
        this.items = readItems(new File(essentialsFolder, "items.json"));
        this.customItems = YamlConfiguration.loadConfiguration(new File(essentialsFolder, "custom_items.yml"));
    }

    private static JsonObject readItems(File file) throws IOException {
        if (!file.exists()) return new JsonObject();
        try (JsonReader reader = new JsonReader(Files.newBufferedReader(file.toPath()))) {
            //the file has # comments at the start and end, only this way of parsing accepts them
            reader.setLenient(true);
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static String toMiniMessage(String legacy) {
        return MiniMessage.miniMessage().serialize(LEGACY.deserialize(legacy.replace('§', '&')));
    }

    List<Map<String, Object>> parse(String kit, String line) {
        if (line.startsWith("/") || line.startsWith("$")) {
            warn.accept("kit '" + kit + "': commands and money aren't supported in kits, skipped '" + line + "'");
            return List.of();
        }

        try {
            if (line.startsWith("@")) {
                byte[] bytes = Base64.getMimeDecoder().decode(line.substring(1));
                return List.of(dataItem(ItemStack.deserializeBytes(bytes)));
            }
            return parseItem(kit, line.trim().split(" +"));
        } catch (Exception e) {
            warn.accept("kit '" + kit + "': skipped '" + line + "' (" + e.getMessage() + ")");
            return List.of();
        }
    }

    private List<Map<String, Object>> parseItem(String kit, String[] parts) {
        String[] id = parts[0].toLowerCase(Locale.ROOT).replace("minecraft:", "").split(":", 2);
        JsonObject entry = findItem(id[0]);

        Material material = Material.matchMaterial(entry == null ? id[0] : entry.get("material").getAsString());

        if (material == null || !material.isItem()) {
            throw new IllegalArgumentException("unknown item");
        }

        int amount = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;

        //vanilla syntax, stone 1 [custom_name=...]
        if (parts.length > 2 && (parts[2].startsWith("[") || parts[2].startsWith("{"))) {
            String components = String.join(" ", Arrays.copyOfRange(parts, 2, parts.length));
            return stacks(amount, dataItem(Bukkit.getItemFactory().createItemStack(material.getKey() + components)), material);
        }

        ItemMeta meta = new ItemStack(material).getItemMeta();
        Map<String, Object> item = new LinkedHashMap<>();
        Map<String, Object> enchants = new LinkedHashMap<>();
        List<String[]> extras = new ArrayList<>(); //stuff that only fits into data
        item.put("type", material.name());
        item.put("amount", amount);

        if (entry != null && entry.has("potionData")) {
            item.put("potion-type", potionType(entry.getAsJsonObject("potionData")));
        }
        if (entry != null && entry.has("entity")) {
            extras.add(new String[]{"entity", entry.get("entity").getAsString()});
        }
        if (id.length > 1 && !id[1].equals("0")){
            extras.add(new String[]{"damage", id[1]});
        }

        for (int i = 2; i < parts.length; i++) {
            String[] option = parts[i].split("[:+',;.]", 2);
            String key = option[0].toLowerCase(Locale.ROOT);
            String value = option.length > 1 ? option[1] : "";

            switch (key) {
                case "name" -> item.put("name", text(value));
                case "lore", "desc" -> item.put("lore", lines(value));
                case "custom-model-data", "cmd" -> item.put("custom-model-data", Integer.parseInt(value));
                case "unbreakable" -> item.put("unbreakable", Boolean.parseBoolean(value));
                case "itemflags" -> item.put("flags", List.of(value.toUpperCase(Locale.ROOT).split(",")));
                default -> {
                    if (isExtra(meta, key)) {
                        extras.add(new String[]{key, value});
                        continue;
                    }
                    Enchantment enchant = findEnchant(key);
                    if (enchant == null) {
                        warn.accept("kit '" + kit + "': '" + parts[i] + "' on " + parts[0] + " isn't supported, skipped it");
                        continue;
                    }
                    enchants.put(enchant.getKey().getKey(), value.matches("\\d+") ? Integer.parseInt(value) : enchant.getMaxLevel());
                }
            }
        }
        if (!enchants.isEmpty()) {
            item.put("enchantments", enchants);
        }

        if (extras.isEmpty()) {
            return stacks(amount, item, material);
        }

        ItemStack stack = plugin.getKitManager().loadItem(item);
        if (stack == null){
            throw new IllegalArgumentException("couldn't create the item");
        }

        return stacks(amount, dataItem(applyExtras(stack, extras)), material);
    }

    //kits cut every item down to one stack so 128 stone has to be 2 items
    private List<Map<String, Object>> stacks(int amount,  Map<String, Object> item, Material material) {
        List<Map<String, Object>> result = new ArrayList<>();
        int max = Math.max(1, material.getMaxStackSize());

        for (int left = amount; left > 0; left -= max) {
            int size = Math.min(left, max);
            if (item.get("data") instanceof String data) {
                ItemStack stack = ItemStack.deserializeBytes(Base64.getDecoder().decode(data));
                stack.setAmount(size);
                result.add(dataItem(stack));
            } else {
                Map<String, Object> copy = new LinkedHashMap<>(item);
                copy.put("amount", size);
                result.add(copy);
            }
        }
        return result;
    }

    private Map<String, Object> dataItem(ItemStack item) {
        return Map.of("data", Base64.getEncoder().encodeToString(item.serializeAsBytes()));
    }

    private JsonObject findItem(String name) {
        JsonElement entry = items.get(customItems.getString("aliases."  + name, name));
        //aliases point to the real entry
        if (entry != null && entry.isJsonPrimitive()) entry = items.get(entry.getAsString());
        return entry != null && entry.isJsonObject() ? entry.getAsJsonObject() : null;
    }

    private String potionType(JsonObject potion) {
        String prefix = potion.get("upgraded").getAsBoolean() ? "STRONG_" : potion.get("extended").getAsBoolean() ? "LONG_" : "";
        return prefix + potion.get("type").getAsString();
    }

    private Enchantment findEnchant(String name) {
        String clean = name.replace("_", "");
        clean = ENCHANT_ALIASES.getOrDefault(clean, clean);
        for (Enchantment enchant : Registry.ENCHANTMENT) {
            if (enchant.getKey().getKey().replace("_", "").equals(clean)) return enchant;
        }
        return null;
    }

    private String text(String input) {
        return toMiniMessage(input.replaceAll("(?<!\\\\)_", " ").replace("\\_", "_").replace("\\|", "|"));
    }

    private List<String> lines(String input) {
        return Arrays.stream(input.split("(?<!\\\\)\\|")).map(this::text).toList();
    }

    private boolean isExtra(ItemMeta meta, String key) {
        if (meta instanceof FireworkMeta){
            return key.equals("power") || FIREWORK_KEYS.contains(key);
        }
        if (meta instanceof FireworkEffectMeta){
            return FIREWORK_KEYS.contains(key);
        }
        if (meta instanceof PotionMeta) {
            return POTION_KEYS.contains(key);
        }
        if (meta instanceof SkullMeta) {
            return key.equals("player") || key.equals("owner");
        }
        if (meta instanceof LeatherArmorMeta) {
            return key.equals("color") || key.equals("colour");
        }
        if (meta instanceof BookMeta){
            return key.equals("title") || key.equals("author") || key.matches("page\\d+");
        }
        return false;
    }

    private ItemStack applyExtras(ItemStack item, List<String[]> extras) {
        ItemMeta meta = item.getItemMeta();
        List<String[]> rest = new ArrayList<>();

        for (String[] extra : extras) {
            String value = extra[1];
            if (extra[0].equals("damage") && meta instanceof Damageable damageable) {
                damageable.setDamage(Integer.parseInt(value));
            } else if (extra[0].equals("entity") && meta instanceof BlockStateMeta block
                    && block.getBlockState() instanceof CreatureSpawner spawner) {
                spawner.setSpawnedType(EntityType.valueOf(value));
                block.setBlockState(spawner);
            } else {
                rest.add(extra);
            }
        }

        boolean splash = false;
        if (meta instanceof FireworkMeta firework) {
            for (String[] extra : rest) {
                if (extra[0].equals("power")) firework.setPower(Integer.parseInt(extra[1]));
            }
            firework.addEffects(fireworkEffects(rest));
        } else if (meta instanceof FireworkEffectMeta charge) {
            fireworkEffects(rest).stream().findFirst().ifPresent(charge::setEffect);
        } else if (meta instanceof PotionMeta potion) {
            splash = applyPotion(potion, rest);
        } else {
            for (String[] extra : rest) applySimple(meta, extra[0], extra[1]);
        }

        item.setItemMeta(meta);
        return splash ? item.withType(Material.SPLASH_POTION) : item;
    }

    private void applySimple(ItemMeta meta, String key, String value) {
        if (meta instanceof SkullMeta skull) {
            skull.setPlayerProfile(headProfile(value));
        } else if (meta instanceof LeatherArmorMeta leather) {
            leather.setColor(leatherColor(value));
        } else if (meta instanceof BookMeta book) {
            switch (key) {
                case "title" -> book.title(plugin.getMiniMessage().deserialize(text(value)));
                case "author" -> book.author(plugin.getMiniMessage().deserialize(text(value)));
                default -> {
                    int page = Integer.parseInt(key.substring(4));
                    while (book.getPageCount() < page) book.addPages(net.kyori.adventure.text.Component.empty());
                    book.page(page, plugin.getMiniMessage().deserialize(String.join("\n", lines(value))));
                }
            }
        }
    }

    //either a player name or the hash of a skin texture
    private PlayerProfile headProfile(String value) {
        if (!value.matches("[0-9a-fA-F]{64}")) return Bukkit.createProfile(value);

        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + value + "\"}}}";
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        PlayerProfile profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(bytes));
        profile.setProperty(new ProfileProperty("textures", Base64.getEncoder().encodeToString(bytes)));
        return profile;
    }

    private Color leatherColor(String value) {
        String[] rgb = value.split("[|,]");
        if (rgb.length != 3) return Color.fromRGB(Integer.decode(value));
        return Color.fromRGB(Integer.parseInt(rgb[0]), Integer.parseInt(rgb[1]), Integer.parseInt(rgb[2]));
    }

    //every color starts a new effect
    private List<FireworkEffect> fireworkEffects(List<String[]> options) {
        List<FireworkEffect> effects = new ArrayList<>();
        FireworkEffect.Builder effect = FireworkEffect.builder();
        boolean hasColor = false;

        for (String[] option : options) {
            String value = option[1].toLowerCase(Locale.ROOT);
            switch (option[0]) {
                case "color", "colour", "c" -> {
                    if (hasColor) {
                        effects.add(effect.build());
                        effect = FireworkEffect.builder();
                    }
                    effect.withColor(fireworkColors(value));
                    hasColor = true;
                }
                case "fade", "f" -> effect.withFade(fireworkColors(value));
                case "shape", "type", "s", "t" -> effect.with(value.equals("large")
                        ? FireworkEffect.Type.BALL_LARGE
                        : FireworkEffect.Type.valueOf(value.toUpperCase(Locale.ROOT)));
                case "effect", "e" -> effect.trail(value.contains("trail")).flicker(value.contains("twinkle"));
            }
        }
        if (hasColor) effects.add(effect.build());
        return effects;
    }

    private List<Color> fireworkColors(String value) {
        return Arrays.stream(value.split(","))
                .map(c -> c.startsWith("#") || c.startsWith("0x")
                        ? Color.fromRGB(Integer.decode(c))
                        : DyeColor.valueOf(c.toUpperCase(Locale.ROOT)).getFireworkColor())
                .toList();
    }

    private boolean applyPotion(PotionMeta potion, List<String[]> options) {
        boolean splash = false;
        PotionEffectType type = null;
        Integer amplifier = null;
        Integer duration = null;

        for (String[] option : options) {
            switch (option[0]) {
                case "effect", "e" -> {
                    type = PotionEffectType.getByName(option[1].toUpperCase(Locale.ROOT));
                    if (type == null){
                        throw new IllegalArgumentException("unknown potion effect " + option[1]);
                    }
                }
                case "power", "p" -> amplifier = Math.max(0, Integer.parseInt(option[1]) - 1);
                case "amplifier", "a" -> amplifier = Integer.parseInt(option[1]);
                case "duration", "d" -> {
                    int seconds = Integer.parseInt(option[1]);
                    duration = seconds == -1 ? PotionEffect.INFINITE_DURATION : seconds * 20;
                }
                case "splash", "s" -> splash = Boolean.parseBoolean(option[1]);
            }

            if (type != null && amplifier != null && duration != null) {
                potion.addCustomEffect(new PotionEffect(type, duration, amplifier), true);
                type = null;
                amplifier = null;
                duration = null;
            }
        }

        if (type != null) throw new IllegalArgumentException("potion effect needs power and duration");
        return splash;
    }
}
