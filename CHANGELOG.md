# Changelog

All notable changes to EssentialsC are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). EssentialsC uses its own version numbers (e.g. `4.3.1.2`) and does not strictly follow Semantic Versioning.

Versions before 3.0.0.0 were released as **ServerEssentials**. Older entries were imported from the [Modrinth changelogs](https://modrinth.com/plugin/essentialsc/changelog) and shortened where needed.

## [Unreleased]

### Added

- `/migrate essentialsx` imports EssentialsX kits, including the `kits` folder, the first join kit and when players last used each kit, so one-time kits can't be claimed again
- `--no-kits` and `--only-<part>` for every part of the migration (kits, warps, bans, economy, homes, nicks, mutes)
- `/migrate warnings [page]` shows all warnings from the last migration, and the result says how much was already there
- Kit items in `kits.yml` can be a full saved item with `data:`, the migration uses it for fireworks, custom potions, books, heads and dyed armor

### Changed

- `/migration` is now `/migrate`, the permission is still `essentialsc.migration`
- Rewrote the EssentialsX migration, it's a lot smaller and imports thousands of players in seconds
- A dry run shows the real numbers, and unknown options stop the migration instead of getting ignored
- Balances below 0 or above `max-balance` are adjusted and reported instead of failing

### Removed

- `/migration progress`, `--rename-conflicts` and `--abort-on-conflict`

### Fixed

- Warps failing to migrate
- `--overwrite` not doing anything
- The migration not starting on Folia
- Homes from a missing world without a saved world name ending up in `world`

## [4.3.8] - 2026-12-24

### Added

- Support for Minecraft 26.4 and 26.4.1
- Lang messages can use any other lang key, e.g. add your own `"shop.prefix"` and write `<shop.prefix>` in any message
- A color right before `<item>` in the shop buy/sell messages (`<white><item>`) overrides the item name color from the shop config

### Changed

- Chat color, MiniMessage and format permissions default to op, before they defaulted to nobody so even ops had everything stripped
- `/essc reload` tells you which commands need a restart after changing `enabled`, `priority` or `aliases` in `commands.yml`
- Reworked `/essc dump`: full log, plugin details and config files with secrets redacted, links open in the new dump viewer
- Database writes get 10 seconds to finish on shutdown instead of getting dropped
- Scoreboard placeholders are only resolved when they're actually used

### Fixed

- `/heal` breaking on 26.4+ because the max health attribute got renamed
- Players being able to send click and hover tags in chat and make other players run commands, chat MiniMessage only allows styling tags now
- `/invsee` deleting items the target picked up while the GUI was open, and items being duplicated through the armor slots
- An `/ah sell` dupe where you could swap slots while it saved and keep the item
- Spamming `/kit` giving the kit multiple times
- Buying from the auction house with a full inventory or while logging off deleting the item, it goes to your claim list now
- Claiming expired auction items with a full inventory deleting what didn't fit
- Items dragged into the kit and RTP menus getting deleted
- Other plugins being able to withdraw negative amounts through Vault and give money
- `/msg` and `/reply` not escaping MiniMessage tags for players without the permission
- Messaging someone who ignores you throwing an error
- Tab complete lag on big servers in `/seen`, `/user`, `/sethome`, `/tpoffline` and `/delhome`
- DiscordSRV showing as not installed when it loaded before EssentialsC
- The first run trying to install PlaceholderAPI expansions without PlaceholderAPI installed

## [4.3.7] - 2026-12-05

### Added

- Amount shortcuts like `1k`, `1.5m`, `2b`, `1t` and `1q` in `/pay`, `/eco`, `/ah sell` and `/warpadmin` cost
- Best-effort [Arclight](https://github.com/IzzelAliz/Arclight) support: teleports, RTP and vanish fall back to what Arclight supports instead of throwing errors
- `strict-match` shop option so the item name and lore have to match too
- `esscmysql.status` permission for `/mysql status` (MySQL expansion)
- A "You are vanished" reminder in the action bar while vanished (`vanish.actionbar-reminder`), and a message when you join already vanished

### Changed

- New message style
- The shop balance button refreshes in place instead of reopening the shop, and shows short amounts like `10.1k`
- `/eco` messages show short amounts like `10.1k`
- Shift + right-click selling in the shop sells what you have left when it is less than a full stack
- `/eco` only uses the per-action permissions (`essentialsc.eco.give`, `.take`, `.set`, `.reset`), `essentialsc.eco.admin` gives all of them
- `/top`, `/seen`, `/ptime`, `/pweather` and `/hat` are op-only by default, `/rules`, `/discord`, `/ping` and `/playtime` are available to everyone
- `/shop` and `/sell` check items the same way, custom heads need the right texture
- `/sell`, `/quicksell` and `/worth` respect permissions and disabled categories
- Invalid materials or enchantments in the shop config only log a warning instead of breaking the whole shop
- Deleted shop files are only recreated if `main.yml` uses them
- Startup crashes are now handled by the crash handler and reported, the plugin disables cleanly
- MySQL expansion: economy sync only sends the change, so servers don't overwrite each other
- MySQL expansion: normal players can use the read-only commands, database info is admin only
- Updated mysql-connector-j to 9.7.0
- `/sell`, `/quicksell` and `/quicksell inventory` only say the items were sold once the money is actually added

### Removed

- Unused permission nodes: `tpa.bypasscost`, `warp.others`, `kick.others`, `checkpunish.others`, `shop.bypass`, `ah.expired.others`, `afk.see.hidden`
- Unused SignGUI and SkinsRestorer dependencies

### Fixed

- The shop balance not updating after buying or selling, and the refresh button sending you back to the main page
- Custom GUIs (shop, auction house, sell GUI, `/invsee`) not being detected as open
- The sell GUI crashing on every drag on 1.20.x
- Errors spamming the console when a plugin called TAB is installed but its API is missing
- `/rtp`, teleports and `/vanish` failing on Arclight
- `/eco reset` not working
- Turning the economy on or off with `/essc reload` crashing
- Enabling the economy without Vault installed crashing
- `/user` using a broken permission node
- Bundles giving way too much money in `/sell`, `/quicksell` and `/worth`
- Items being sold twice when clicking fast
- Shop stock being oversold and resetting after restarts
- Glow items getting unbreaking and not being sellable back
- The sell GUI size (36, 45, 54) not working
- The shop auto layout putting items over decorations and other items
- The shop full inventory check, max stack, currency, click hints, balance button and page indicator
- Collecting items to the cursor in the sell GUI
- MySQL expansion losing money, breaking on reload and showing a fake "could not connect" on startup
- The tab list making every name plain white and taking players out of other plugins' teams when `luckperms.tab-formatting` is off
- The tab name from another plugin not coming back after the AFK tag or nickname goes away
- The tab AFK tag ignoring `afk.tab-placeholder-enabled`
- AFK not working after `/essc reload`
- Kit cooldowns being skippable while `/essc reload` is running
- The auction house being empty for a moment during `/essc reload`
- Warp `cancel-on-movement` not applying on reload, and moving during a warp warmup not showing the cancel message
- `/essc reload` not reloading GUI templates when the shop and auction house are off
- `/sell`, `/quicksell` and `/quicksell inventory` taking your items when the money couldn't be added because of `max-balance`
- `/eco give`, `set` and `reset` saying it worked when it didn't, and `/eco set` accepting negative amounts
- `/eco give *` and `/eco set *` notifying players that didn't get anything
- `/pay` to someone at the max balance showing an internal error, and failing silently when the money couldn't be taken
- TPA particles continuing after a cancelled teleport and doubling on the next one
- TPA warmups being cancelled by damage that another plugin (or AFK protection) blocked

### Security

- Amounts are only accepted as plain numbers, values like `1e100000000` could freeze the server for about 40 seconds

## [4.3.6] - 2026-11-20

### Added

- Added a delhome confirmation toggle and bypass permission
- Added a ratelimit/supression option for banned players:

  ```yaml
  logging:
    # Console output caused by EssentialsC rejecting banned / IP-banned players at login
    # ("UUID of player ...", "Disconnecting ...", "... lost connection: ...").
    # Banned players are always blocked regardless of this setting,
    # and normal disconnects or other connection errors are never touched.
    banned-player-connections:
      # normal - log every attempt (vanilla behaviour)
      # rate-limited - log the first attempt per player/IP and ban, hide repeats for interval-seconds,
      # then print a summary of how many attempts were hidden on the next attempt
      # hidden - hide these lines completely
      mode: normal
      interval-seconds: 600
  ```
- Added **full** bedrock player support

### Fixed

- Fixed the scoreboard ignoring the update interval in the `config.yml`
- Fixed broken language keys and added Nickname Sync to [The MySQL Expansion](https://modrinth.com/plugin/essentialsc-mysql-expansion)

## [4.3.5] - 2026-10-24

### Added

- Added a new `blocked-worlds` configuration option for `/spawn` and `/back`
- Added a permission to bypass `blocked-worlds` restrictions for `/spawn`, `/dback`, `/back`, `/tpa`, `/home`, and `/warp`

### Changed

- Updated home storage to store player homes in the user database instead of the old home database

### Fixed

- Fixed an issue where players were charged for commands even when the teleportation failed
- Fixed an issue where offline inventories were restored every time a player joined, causing item duplication
- Fixed an issue where TPA requests were not blocked in restricted worlds

## [4.3.4] - 2026-10-17

### Added

- Added Discord notifications for Shop Buy, Shop Sell, and SellGUI sales.
- Added a new `strip-item-names` configuration option to the shop:
  ```yaml
    # If true, custom names are removed from shop items when purchased,
    # so players receive the items with their default vanilla names.
    # Items still display their custom names in the shop GUI.
    strip-item-names: false
  ```
- Added the Language API.
- Added a new `block-buy-when-inventory-full` configuration option to the shop:
  ```yaml
    # If true, players cannot buy items when their inventory is full.
    # If false, purchases proceed, and items that do not fit are dropped
    # at the player's feet.
    block-buy-when-inventory-full: true
  ```
- Added a world argument to `/rtp` to bypass the GUI and teleport directly to a random location in the specified world.

### Changed

- Improved the output formatting of `/user`.
- Updated modules to unregister only EssentialsC-owned commands from the command map.
- Updated RTP GUI message keys and removed unused ones.

### Fixed

- Fixed spawners not retaining their custom names and lore when purchased.
- Fixed `/itemid` not properly converting legacy color codes.

## [4.3.3] - 2026-10-09

### Added

- Added new `cost` and `cost-bypass` options to `commands.yml`:

  ```yaml
  top:
    enabled: true
    priority: normal
    aliases: []
    cost: 20
    cost-bypass: essentialsc.top.bypass.cost
  ```
- Added new `/freeze` and `/unfreeze` commands with the following configuration options:

  ```yaml
  freeze:
    # Allow frozen players to look around (yaw/pitch) while keeping their position locked.
    allow-look: true

    # Cancel PlayerTeleportEvent for frozen players (pearls, chorus, commands, and plugins).
    block-teleport: true

    # Cancel item drops and prevent item pickups via inventory locking.
    block-drop-pickup: true

    # Cancel inventory clicks and drags for frozen players.
    block-inventory: true

    # Cancel block breaking and placing for frozen players.
    block-break-place: true

    # Cancel right/left-click interactions, entity interactions, and outgoing attacks.
    block-interact: true

    # Keep players frozen after reconnecting (persisted in the user database).
    persist-on-reconnect: true

    # Commands frozen players may still run (without a slash, in lowercase).
    # All other commands are blocked with freeze.command_blocked.
    allowed-commands:
      - msg
      - reply
      - r
      - help
  ```

### Fixed

- Fixed `/invsee` throwing an exception on Folia.
- Fixed home bed lookups throwing an exception on Folia.
- Fixed `/essc dump` throwing a `JsonIOException`.
- Fixed the `essentialsc.scoreboard.toggle` permission not working as expected.

## [4.3.2] - 2026-09-30

This update contains **A LOT** (and I mean, **A LOT**) of improvements - too many to count, but here are some of them:

### Added

- Added a new kit configuration option:

  ```yaml
  strip-item-names: true
  ```

### Changed

- Updated the fallback Server Version placeholder so it no longer displays the alpha/release version
- Updated the Shop with **2 new default sections**
- Updated the Shop layout and buttons
- Updated the Shop balance item so it no longer acts as a back button and now displays a formatted balance
- Updated almost every auction message for a more consistent look
- Updated the default `rules.txt` configuration
- **Module Control**

  You can now **fully disable individual core plugin modules**:

  - Auction
  - Kits
  - Shop
  - Rules
  - Back
  - Homes
  - Punishments
  - Scoreboard
  - Spawn
  - TPA
  - Vanish

### Fixed

- Fixed the Shulker Preview GUI not opening when trying to preview a normal/default Shulker Box

## [4.3.1.2] - 2026-09-22

### Fixed

- Fixed `4.3.1` throwing `UnsupportedOperationException` ( on Folia )

## [4.3.1] - 2026-09-22

### Added

- Added customizable `/<command> help` messages
- Added shulker preview and custom item blacklist support ( auction )
- Added an auction search system
- Added a new `essentialsc.ah.listings.<limit>` permission
- Added an auction buy confirmation GUI (toggable)
- Added an option to fully disable the auction system
- Added an option to fully disable the shop system
- Added an option to fully disable the scoreboard
- Added PlaceholderAPI placeholders support in language keys
- Added support to shift-clicking items into the SellGUI

### Changed

- Improved the database threading by sharing one DB thread across all databases
- Improved first-run PlaceholderAPI setup
- Improved the scoreboard to longer show the red line numbers on the side

### Fixed

- Fixed shop prices accepting `Infinity`/`NaN` values
- Fixed auction purchases potentially losing items when the inventory is full
- Fixed many more small errors

## [4.3.0] - 2026-09-05

### Added

- Added the missing `mysql.` language keys to all files

### Changed

- Rewrote the [EssentialsC MySQL Expansion](https://modrinth.com/plugin/essentialsc-mysql-expansion)

### Fixed

- Fixed players being able to use `<rainbow>`, `<run_command....>` etc. with the `essentialsc.chat.legacycodes` permission

## [4.2.9] - 2026-08-23

### Added

- Added a new "No Permission" item to the kit GUI template.
- Added h/m/b/t suffixes to `/ah sell`.

### Changed

- Updated the auction GUI messages to no longer use legacy color codes.
- Updated the auction refresh button to no longer forcefully close and reopen the inventory to refresh it asynchronously.
- Updated the default Auction GUI templates.
- Updated the default Shop GUI templates.

### Fixed

- Fixed players being able to take items out of the Auction GUI after it had been open for 5 minutes.
- Fixed the Shop Balance item not being configurable.

## [4.2.8] - 2026-08-16

### Added

- Added ( a ) new `essentialsc.setwarp.<count>` permission

### Fixed

- Fixed started kits not getting applied on first join ( [#39](https://github.com/GodlyCow203/EssentialsC/pull/39) )

## [4.2.7.1] - 2026-08-10

### Changed

- Updated kits to support Enchanted Books:
  ```yaml
        - type: ENCHANTED_BOOK
          amount: 1
          name: "<b><#FF9999>Mending"
          lore: []
          enchantments: {
                          MENDING: 1
          }
          unbreakable: false
          flags: []
          custom-model-data: 0
          nbt: {}
  ```

### Fixed

- Fixed `/sethome` not working

## [4.2.7] - 2026-08-09

### Added

- Added new command aliases ( [#36](https://github.com/GodlyCow203/EssentialsC/pull/36) ):
  > **/craftingtable** -> `/workbench`
  > **/balance** -> `/bal`
  > **/baltop** -> `/balancetop`

### Changed

- Updated the `ban.screen_message` and added new `<id>`, `<date>` and `<player>` placeholderrs
- Updated `/worth`, `/sell` and `/quicksell` to show decimals
  > e.g. `0.15` instead of `0`
- Updated `/worth` to use the Items shop config name
- Updated `/sethome`, `/delhome` to allow admins to set/delete a players home
- Updated the Kit GUI System:
  > **Added** support for pagination
  > **Updated** the default Kits
  > **Added** a preview GUI
- Updated `/essc help` to show a link for the wiki

### Fixed

- Fixed the scoreboard balance field showing `0` /not updating when **PlaceholderAPI** was missing

## [4.2.6] - 2026-07-31

### Added

- Added offline player support to `/home <player> <home>`
- Added fallback placeholders to the scoreboard
- Added a `60s` cooldown to `/afk`
- Added a new `/essc commands` subcommand with pagination

### Changed

- Updated the user database to store player languages, bans, and mutes
- Expanded the DEBUG log to include more information

### Fixed

- Made vanished players persistent across server restarts
- Vanished players no longer appear in tab completion (e.g. `/msg`)
- Fixed the shop balance displaying `0.00` instead of the correct balance
- Fixed broken `/essc` language keys
- Fixed the AFK broadcast using the AFK players language instead of each receivers language

## [4.2.5] - 2026-07-19

### Added

- Added new languages keys and overall Improvements

### Changed

- Moved `strip-colors-from-console` config option to the config root
- Improved the chat/nick/tab systems

### Fixed

- Fixed `/back` throwing an Error on Folia
- Fixed SellGUI and ShopGUI NPE Exception
- Fixed the auction expired Items button
- Fixed The broken Ban screen
- Fixed the invalid `%essc_balance_formatted%` placeholder
- Fixed broken Kick screen message

## [4.2.4] - 2026-07-11

### Added

- Added `/discord`, fully configurable in the `config.yml`:
  ```yaml
  discord:
    # The message(s) sent when a player runs /discord.
    # Supports MiniMessage formatting.
    message:
      - "<#5865F2><bold>DISCORD</bold> <#444444>┃ <white>Stay Connected</white>"
      - ""
      - "<gray>Join our community server to stay updated with</gray>"
      - "<gray>announcements, participate in events, and chat</gray>"
      - "<gray>with other players in real-time.</gray>"
      - ""
      - "<#5865F2>➜ <click:open_url:'https://discord.gg/example'><hover:show_text:'<gray>Click to open invite'><white><underlined>https://discord.gg/example</underlined></white></hover></click>"
  ```
- Added 1.20.6+ Support

### Removed

- Removed the home GUI Mode

### Fixed

- Fixed wrong enchantment ID in `/shop` ( `sweeping_edge` )
- Fixed broken blocks in `shop/blocks.yml`
- Vanished players showing on tab complete
- Fixed EssentialsC throwing an error if Vault was not installed

## [4.2.3] - 2026-06-27

### Added

- Added [Faststats](https://faststats.dev/) error tracking

### Changed

- Updated the `/gamemode` Command and refine the permissions | [#22](https://github.com/GodlyCow203/EssentialsC/pull/22)

### Removed

- Removed SkinRestorer softdepend from `plugin.yml`

### Fixed

- Deprecated String-based Vault economy methods
- Fixed shop auto registering unwanted files

## [4.2.2] - 2026-06-21

### Added

- Added MOTD Placeholders to include `{PLAYER}` and `{ONLINE}`
- Added `/smite`
- Added `/gm<gamemode>`
- Added new `/vanish` config option:
  ```yaml
    # Hides vanished players from the external server list player count
    hide-from-server-list: true
  ```
- Added `/stonecutter`
- Added `/unban-ip`

### Changed

- Updated punishment system to store punishments in the user database
- Updated (d)back to handle unsafe locations
- Updated the rtp system to work wayyy better

### Fixed

- Fixed afk detection

## [4.2.1] - 2026-06-06

### Added

- Added a new `/enchant` config option:
  ```yaml
  # Enchant
  #
  # Settings for the /enchant command.

  enchant:
    # Should the /enchant command be able bypass the vanilla limit ?
    allow-unsafe: false
  ```
- Added a bypass permission for the enchant config option:
  ```yaml
    essentialsc.enchant.unsafe:
      description: Allows bypassing the vanilla enchant limit ( config option ignored )
      default: op
  ```
- Added a `/trash` confirmation GUI
- Added a new `essentialsc.home.mount` permission which allows you to teleported to your home when mounted on other entities

### Changed

- Updated the rtp system to handle world names wich spaces correctly
- Updated the motd system to send configurable messages on join
- Updated Join/Leave messages to no longer fall back to vanilla j/l messages when disabled in the config.yml
- Updated `/home` + `/homes` messages and added a new config option

  ```yaml
    # The home name to teleport to when typing /home with no arguments.
    # Set to "" (empty) to show the home list instead.
    # This overrides GUI mode — players will teleport directly.
    default-teleport-name: ""
  ```
- Updated `/playerlist` with cleaner messages + pagination System
- Updated the command help system

### Fixed

- Fixed the AFK Title not getting removed on quit
- Fixed rtp worlds reappearing when deleted from the config.yml
- Fixed broken member kit cooldown
- Fixed `/invsee` not working on offline players
- Fixed AFK Move detection logic
- Fixed NullPointerException when using the auction house while the economy is  disabled

## [4.2.0] - 2026-05-30

### Added

- Added `cooldown:` and `cooldown-bypass:` option for `commands.yml`
  ```yml
  worth:
    enabled: true
    priority: normal
    aliases: []
    cooldown: 10 # 10 Seconds
    cooldown-bypass: essentialsc.worth.bypass-cooldown
  ```
- Added a Kit GUI mode option
  ```yaml
  kits:
    # How players interact with the kit list.
    # "command" — players type /kits to see a chat list.
    # "gui"     — /kits opens an inventory GUI showing all available kits.
    mode: gui

    # Play sounds when opening, claiming, turning pages, or closing the GUI.
    sounds: true
  ```
  - The GUI is configurable in `guis/kit_list.yml`
  - Kits now also have two new options:
   ```yml
  gui-slot: 10
  gui-icon: "CHEST"
  ```

### Changed

- Updated SellGUI to be Non-Italic

### Fixed

- Fixed `/balance` not updating
- Fixed default Shop categories + items not loading

## [4.1.9] - 2026-05-22

### Added

- Added `/suicide` command
- Added new `isCurrencyBeforeAmount` config option ( under `economy` )
- Added a new kit claim cooldown bypass permission
  > `essentialsc.kits.cooldown.bypass` ( all )
  > `essentialsc.kits.cooldown.bypass.<kit>` ( per-kit )
- Added new `essentialsc.baltop.exempt` permission
- Added new nick permissions
  > `essentialsc.nick.color`
  > `essentialsc.nick.format``
- Added PlaceholderAPI Support to Join / Leave Messages
- Added `potion-type` option to Kits
- Added new `essentialsc.home.bed` permission
- Added `/trash`

### Fixed

- Fixed Punishments not getting saved properly when shutting down the server
- Fixed Join/Leave Message not beeing broadcasted to the Console
- Fixed missing name placeholder in `/kits`

## [4.1.8] - 2026-05-17

### Added

- Added proper shutdown to all managers
- Added way better config migration
- Added new bstats charts

### Changed

- Updated the scoreboard and fly manager to store data in the user database
- Replaced all remaining hardcoded messages with language keys
- Updated `/essc placeholders` with pagination support
- Optimized and reworked the Chat System

### Fixed

- Fixed using `plugin.getServer().getScheduler()` instead of the `EssScheduler`
- Fixed the `kit.list.entry` language key
- Fixed the Shop Spawners not working in Survival
- Fixed shop delay
- Fixed shift clicking items into the Shop GUI

## [4.1.7] - 2026-05-09

**Note:** For this update, I recommend backing up the EssentialsC folder.

### Added

- Added a lot of new placeholders (`/essc placeholders`)
  > **Note**: You need to have [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) installed to use placeholders.
- Added a `help` tab completer to every command, which sends a help menu when triggered.
- Added kit notifications (toggle with `/kits notifications toggle`).
- Added offline player support to all moderation commands (`/ban`, `/unmute`, etc.).
- Added better crash handling to the plugin.
- Added a new user system. All user data is now stored in a `users.db` database. This update also includes a one-time **YAML-to-database** migrator for migrating data from versions earlier than `4.1.6`.
- Added `/essc dump`.

### Changed

- Made the Home GUI items non-italic.
- Made the Auction GUI items non-italic.
- Made the Auction and Shop GUIs fully configurable in `/plugins/EssentialsC/guis`.

### Fixed

- Fixed duplicate `/realname` registration.

## [4.1.6] - 2026-04-24

**This Version adds full [Folia](https://papermc.io/downloads/folia) Support !**

### Added

- Added null check to the `/invsee` command
- Added `/dback` ( Teleports you back to your last death Location )

### Removed

- Removed Invalid permissions

### Fixed

- Fixed the ChatManager

- Fixed the FlyManager
- Fixed the Spawn Manager
- Fixed the Tpa Particles
- Fixed the TAB Manager throwing an Exception if Luckperms hasnt finished  loading
- Fixed the nick validation check

## [4.1.5] - 2026-04-18

### Added

- Added Home Tab completion ( `Command Mode` ) + fixed the broken  Placeholders
- Added a SellGUI:
  - `/worth <hand/Inventory>` to check how much an Item is worth
  - `/quicksell <hand/Inventory>` to quickly sell Items
  - `/sell` to open the SellGUI
- Added a fallback language:
  ```yaml
  # The fallback language used if a message is missing in the selected language file.
  # Must match a file in the lang/ folder (e.g. en_US -> lang/en_US.json).
  fallback-language: en_US
  ```
- Added new `/fly` config options:
  ```yaml
    # Whether a player's fly status should be saved and persist between sessions.
    persistent: true

    # Whether to automatically restore fly mode when the player rejoins the server.
    restore-on-join: true
  ```
- Added `/broadcast` config options:
  ```yaml
  broadcast:
    # Prefix prepended to all broadcast messages. Supports MiniMessage.
    prefix: "<#333333>[<#F55E27>Broadcast<#333333>] <white>"
  ```
- Added new `/spawn` config options:
  ```yaml
    # Whether players should be teleported to the configured spawn on respawn.
    teleport-on-respawn: true

    # Whether beds can override the spawn location.
    # If false, players will always respawn at the configured spawn.
    allow-beds-to-override: true
  ```
- Added new Chat config options:
  ```yaml
  chat:
    slow-mode:
      # Whether chat slow mode is enabled.
      enabled: false

      # Delay (in seconds) players must wait between sending messages.
      delay-seconds: 3

    # Caps lock prevention - converts messages with too many uppercase letters to lowercase.
    # Threshold is the ratio of uppercase letters (0.0 to 1.0, e.g. 0.7 = 70%).
    capslock-threshold: 0.7

    # Whether to strip MiniMessage color formatting from console output.
    strip-colors-from-console: true

    mention:
      # Whether player mentions in chat are enabled.
      enabled: true

      # Format used when a player is mentioned.
      # Available placeholder: <player>
      # Supports MiniMessage formatting.
      format: "<#4BA8DE><player><reset>"
  ```
- Added new Auction house config options:
  ```yaml
    # Whether enchanted books are allowed to be sold.
    allow-enchanted-books: false

    # List of materials that cannot be sold.
    # Use Bukkit material names (e.g. DIAMOND, NETHERITE_INGOT).
    blacklisted-materials:
      - DRAGON_EGG
      - BEACON
      - NETHER_STAR

    # Whether to notify the player when they successfully sell items.
    notify-on-sale: true
  ```
- Added new `/nick` config options:
  ```yaml
    # Whether to show the player's real username when hovering over their nickname in chat.
    show-realname-on-hover: true

    # Format for the hover text when hovering a nickname in chat.
    # Available placeholders: <realname>, <nick>, <prefix>, <suffix>
    hover-format: "<gray>Real name: <white><realname>"

    # Whether clicking a nickname in chat suggests the /msg <player> command.
    click-suggest-msg: true
  ```

### Changed

- Made Kit Lorelines, Names, etc. *Non-Italic*
- Made the auction house translatable
- Updated the default join/leave Messages and added other options:
  ```yaml
    # Whether vanished players should be hidden from other players.
    hide-vanished: true

    # Message broadcast when a player joins the server for the first time.
    # Supports MiniMessage formatting (e.g. <yellow>, <player>).
    first-join: "<#F5CF27><b>Welcome!<reset> <#F8DC63><player> just joined for the first time!"
  ```

### Removed

- Removed the Chat Seperator config option

### Fixed

- Fixed the broken heal language key
- Fixed the duplicated displaynames when using [TAB ➚](https://modrinth.com/plugin/tab-was-taken)
- Fixed DiscordSRV messages being sent twice
- Fixed the config migration
- Fixed the `isBackupEnabled` config option
- Fixed the economy + tpa config options

## [4.1.4] - 2026-04-10

**Read me! All databases ( except `warps` ) are now located in the `EssentialsC/database` folder. The data is NOT lost, it just moved !**

### Added

- Added `commands.yml` to manage all EssentialsC related commands:
  ```yaml
  ping:
    enabled: true
    priority: normal
    aliases: []

  playtime:
    enabled: true
    priority: normal
    aliases: []

  vanish:
    enabled: true
    priority: normal
    aliases: []
  ```
- Added a MOTD System ( Change the MOTD in the `motd.txt` file )
  > **Info** --> Your current MOTD will be replaced with "`Change this in the motd.txt file`"
- Added a schedule system that allows you to run commands, play sounds, etc. at a specific time. Example:

  ```yaml
    restart-warning:
      enabled: false
      time: "23:50"
      actions:
        - type: broadcast
          message: "<#FF4444><b>⚠ <reset><#FFCCCC>The server will restart in <#FF4444><b>10 minutes<reset><#FFCCCC>. Please find a safe spot and log off!"
        - type: title
          title: "<#FF4444><b>Restart in 10 min"
          subtitle: "<#AAAAAA>Find a safe spot and log off"
          fade-in: 10
          stay: 120
          fade-out: 20
        - type: actionbar
          message: "<#FF4444>⚠ <#FFCCCC>Server restarting in <#FF4444>10 minutes"
        - type: sound
          sound: BLOCK_NOTE_BLOCK_BASS
          volume: 1.0
          pitch: 0.5
  ```
- Added a Backup system that allows you to backup all **EssentialsC** files.  `/essc backup`

  ```yaml
  backup:
    # Set to false to disable the backup system entirely.
    enabled: true

    # Maximum number of backups to keep in the backups/ folder.
    # Once this limit is exceeded, the oldest backup is deleted automatically.
    # Set to -1 to keep all backups and never delete any.
    keep-last: 10

    # Create a backup automatically when the server shuts down.
    on-shutdown: true
  ```
- Added `/banip`
- Added `/banlist`
- Added `/tpoffline`

### Changed

- Changed `essentialsc.heal` default to `false`

## [4.1.3] - 2026-04-04

### Added

- Added a `/rules` command
- Added a `/spawnentity` command with a configurable spawn limit:
  ```yaml
  spawnentity:
    max-amount: 10
  ```
- Added offline Player support for `/invsee`
- Added a `/playerlist` command with configurable options:
  ```yaml
  playerlist:
    show-luckperms-prefix: true
    players-per-line: 10
  ```
- Added a `/tphereall` command

### Fixed

- Fixed the Nether RTP
- Fixed the `config.yml` and all language files ( `/lang/` ) not updating after installing the latest Version

- Fixed players with `essentialsc.vanish.see` not seeing vanished players in the TAB and in-game

## [4.1.2] - 2026-03-26

### Added

- Added a home GUI:
  - Manage offline and online players
  - Modify other players' homes
  - Rename, remove, delete, or set any player's homes
  - Switch between `command` and `gui` mode in the `config.yml`
- Added a `/tphere` command
- Added an `/itemid` command
- Added custom bStats [economy charts](https://bstats.org/plugin/bukkit/EssentialsC/29401)

### Fixed

- Fixed the vanish system and added 2 new permissions:
  - **essentialsc.vanish.onjoin** – Automatically toggles vanish when the player joins the server
  - **essentialsc.vanish.see** – Allows the player to see other vanished players

## [4.1.1] - 2026-03-22

### Added

- Added a configurable nick indicator:
  ```yaml
    indicator: "~"
  ```
- Added custom world support for `/rtp`
- Added support for [TAB ➚](https://www.spigotmc.org/resources/tab-1-7-x-1-21-11.57806/)
- Added nick placeholders:

  ```
  %essc_nick_name%
  %essc_nick_plain%
  e%essc_nick_formatted%
  %essc_nick_has_nick%
  ```
- Added a configurable chat format:
  ```yaml
  chat-format: '<DISPLAYNAME> &7» &f<MESSAGE>
  ```

### Changed

- **Bedrock** users can no longer use nicknames
- Improved the EssentialsX migration tool
- Bumped `plugin.yml` version to 4.1.1

### Fixed

- Fixed the shop GUI bugging and overriding other GUIs

- **EssentialsCEconomy** now uses `onLoad()` instead of `onEnable()`
- Fixed the DiscordSRV hook not sending messages
- Fixed the messages getting send twice in the console

## [4.1.0] - 2026-03-14

**It is recommended to regenerate your config.yml to get all the latest changes. If you'd rather not, visit the GitHub to view the new config and manually copy over only the new options: [Click](https://github.com/GodlyCow203/EssentialsC/blob/maven/EssC/essc/src/main/resources/config.yml)**

### Added

- **Legacy Color Support** - Added legacy color code support for the scoreboard
- **RTP System** - Brand new `/rtp` (Random Teleport) command with full configuration
- **LuckPerms TAB Integration** - Added support for LuckPerms prefixes in the TAB list
- **Luxembourgish Language** - Added `LU_lb.json` as a supported language file
- **New DiscordSRV Events** - Extended DiscordSRV integration with new message hooks
    - Mute events
    - SetHome events
    - DelHome events
    - Kit claim events
- **Auction House Rework** - Completely overhauled the auction house system
    - Sell history
    - Buy history
    - Sound effects
    - Refresh button
    - General improvements & polish
    - (also added the missing language keys)

### Changed

- **Config Migration** - Moved `chat.luckperms-enabled` → `luckperms.chat-formatting`
- **Message Files** - Updated all message files with new colors and improved prefixes
- **Scoreboard Layout** - Updated the default scoreboard layout
- **Shop** - Added config option to completely disable the shop
- **New & Updated Configuration Options (`config.yml`)**

  ```yaml
  luckperms:
    chat-formatting: true   # Moved from 'chat.luckperms-enabled'
    tab-formatting: true    # New option

  shop:
    enabled: true           # Set to false to fully disable the shop

  rtp:
    # Completely disable the /rtp command (will unregister from command map)
    register-command: true
    enabled: true
    # Teleport settings
    cooldown: 60            # seconds
    warmup: 5               # seconds, 0 to disable
    cancel-on-movement: true
    particles: true
    max-attempts: 10
    min-y: 64
    max-y: 128
    use-world-border: true
    # Global defaults (used if per-world settings are not specified)
    global:
      min-radius: 1000
      max-radius: 10000
      blocked-biomes:
        - ocean
        - deep_ocean
        - river
    # Per-world settings
    worlds:
      world:
        enabled: true
        min-radius: 1000
        max-radius: 10000
        blocked-biomes: []
      world_nether:
        enabled: true
        min-radius: 500
        max-radius: 5000
        blocked-biomes: []
      world_the_end:
        enabled: true
        min-radius: 1000
        max-radius: 8000
        blocked-biomes: []

  discordsrv:
    enabled: true
    # Channel configuration
    # The 'name' field references a channel name defined in DiscordSRV's config.yml
    channels:
      punishments:
        name: "punishments"   # Must match a key in DiscordSRV's Channels section
    # Event-specific settings
    events:
      ban:
        enabled: true
        color: "#E74C3C"
      kick:
        enabled: true
        color: "#F39C12"
      mute:
        enabled: true
        color: "#9B59B6"
      kit:
        enabled: true
        color: "#3498DB"
      home:
        enabled: true
        color: "#2ECC71"
      home_delete:
        enabled: true
        color: "#E74C3C"
    # Avatar settings
    show-avatar: true
    avatar-url: "https://crafthead.net/helm/{uuid}"
  ```

### Fixed

- Fixed `/nick reset` command not working correctly
- Fixed custom nicknames not showing in the TAB list
- Fixed shop items retaining lore lines and display names from the shop config after purchase
- Fixed shop `config.yml` entries for currency name (singular & plural) and main menu title

## [4.0.9] - 2026-03-06

### Added

- **DiscordSRV Integration** - Full support for DiscordSRV
    - Automatic hook registration with DiscordSRV API

### Changed

- **New Configuration Options (`config.yml`)**
  ```yaml
  discordsrv:
    enabled: true
    channels:
      punishments:
        name: "punishments"  # References DiscordSRV Channels section
    events:
      ban:
        enabled: true
        color: "#E74C3C"
      kick:
        enabled: true
        color: "#F39C12"
    show-avatar: true
    avatar-url: "https://crafthead.net/helm/{uuid}"
  ```
- **Example**

## [4.0.8] - 2026-02-15

### Added

- Added Luckperms support:
  > The prefix + suffix now get formatted in the chat
  > Toggable in the `config.yml` file:

  ```
  chat:
    luckperms-enabled: true
  ```

### Removed

- Removed the invalid `config.yml` option:

  ```
  migration:
    enabled: true
  ```

### Fixed

- Fixed the `/kits` command

## [4.0.7] - 2026-02-14

### Added

- Added EssentialsX → EssentialsC migration system
- Added `/migration status` command to detect existing EssentialsX data and verify manager availability
- Added `/migration essentialsx --dry-run` preview mode to simulate migration without writing data
- Added validation phase that checks worlds, counts files, detects missing data, and ensures required managers are loaded
- Added configurable migration flags:

  - `--no-economy`, `--no-homes`, `--no-warps`, `--no-nicks`, `--no-mutes`, `--no-bans`
  - `--only-warps`, `--only-bans`, `--only-mutes`
  - `--overwrite`, `--rename-conflicts`, `--abort-on-conflict`
- Added full warp migration support:

  - Transfers location (`world`, `x`, `y`, `z`, `yaw`, `pitch`)
  - Preserves permission, cost, and hidden status
  - Migrates description and category metadata
- Added user data migration from `userdata/*.yml`:

  - Economy balances with automatic UUID-based account creation
  - Homes for all players (including offline players)
  - Nickname conversion from legacy color codes to MiniMessage format
  - Active mute data including reason, source, and expiration
  - Back/last location when available
- Added ban migration from `banned-players.json`:

  - Transfers UUID, name, reason, source, and expiration
  - Automatically skips expired or revoked bans
- Added offline player migration support:

  - Homes inserted directly into the database (no Player object required)
  - Economy handled via UUID lookups
  - Nicknames stored and applied on next join
- Structured multi-phase migration workflow:

  1. Validation — checks worlds, detects issues, verifies managers
  2. Warps — transfers warp data and metadata
  3. Users — migrates economy, homes, nicknames, and mutes
  4. Bans — imports and filters ban records
- Advanced conflict handling options to prevent accidental overwrites
- Added progress tracking with percentage and ETA during migration
- Detailed post-migration report:

  - Migrated / skipped / failed counts
  - Warning list for partial failures
  - Clear visibility into what changed

### Changed

- Improved large dataset handling using direct database insertion for faster and safer migrations

## [4.0.6] - 2026-02-12

### Added

- Added faststats | [#19c3b11](https://github.com/GodlyCow203/EssentialsC/commit/19c3b117ca5134713ab579e6aff862b3bdc4342a)

### Fixed

- Fixed the `config.yml` afk options | [#a120c09](https://github.com/GodlyCow203/EssentialsC/commit/a120c09d11936e61219bb08cb0bf7d03dff86de6)

## [4.0.5] - 2026-02-11

### Added

- Added `@everyone` / `*` to the `/eco` command | [#536f63d](https://github.com/GodlyCow203/EssentialsC/commit/536f63dab58337b10c61df26ebec56f2f107041d)
  > Example: `/eco give @everyone 100`

### Changed

- Changed `/eco` command permissions | [#536f63d](https://github.com/GodlyCow203/EssentialsC/commit/536f63dab58337b10c61df26ebec56f2f107041d)
  > `/eco give - - `  --> **essentialsc.eco.give**
  > `/eco take - - `  --> **essentialsc.eco.take**
  > `/eco reset - - `  --> **essentialsc.eco.reset**
  > `/eco set - - `  --> **essentialsc.eco.set**
  > `/eco - @everyone -` --> **essentialsc.eco.everyone**

### Fixed

- Fixed the afk broadtcast message | [#f51a272](https://github.com/GodlyCow203/EssentialsC/commit/f51a27276d47c6f0d4b9802ed77d48fdaabcfe11)
- Fixed the auction config.yml checks | [#29761ec](https://github.com/GodlyCow203/EssentialsC/commit/29761ec7285013b454a469e6154606a8be22a520)

## [4.0.4] - 2026-02-10

### Changed

- Updated the spawner config | [#389ee8c](https://github.com/GodlyCow203/EssentialsC/commit/389ee8c9890490f49b49a03abeffd64b74308f23)
- Updated the auction GUI colors | [#b05b8be](https://github.com/GodlyCow203/EssentialsC/commit/b05b8be674d0e55d5cda042d36e080ebb8cdb032)
- Updated the mining config | [#999bd11](https://github.com/GodlyCow203/EssentialsC/commit/999bd11cbe79a8bed89b220ab0e45b997e51a10e)

  **All commits**: [Click](https://github.com/GodlyCow203/EssentialsC/commits/code/)

### Fixed

- Fixed the default shop files gettingg recreated even after deleting them | [#56f962f](https://github.com/GodlyCow203/EssentialsC/commit/56f962ff0fa34841082978d9d74b83991dfe00c8)

## [4.0.3] - 2026-02-09

### Added

- Added a Ban listener to prevent banned players from joining | [#261f0a4](https://github.com/GodlyCow203/EssentialsC/commit/261f0a433d8c092be8b6f870276711f02aa25cf9)
- Added PlaceholderAPI Hook + Vanish placeholders | [#9789a12](https://github.com/GodlyCow203/EssentialsC/commit/9789a12e1785a25332ee5e2a625328570c1b84fd)
  > Do `/essc placeholders` for a placeholder list

### Fixed

- Fixed the default language (`en_EN` to `en_US`) | [#34689c3](https://github.com/GodlyCow203/EssentialsC/commit/34689c3d0263e399f3529e4b939a1a097b3f86fd)

## [4.0.2] - 2026-02-08

### Added

- Added language JSON resources | [#bb3a515](https://github.com/GodlyCow203/EssentialsC/commit/bb3a515b4a91d370f51515791e47984ba8d98f51)

### Changed

- Changed default language to `en_EN` | [#d5758bf](https://github.com/GodlyCow203/EssentialsC/commit/d5758bf59f60f6ce554cdca4f9e1a3545a33f66c)

### Fixed

- Fixed PtimeCommand MiniMessage placeholders | [#0f23563](https://github.com/GodlyCow203/EssentialsC/commit/0f235632893ca2456e199e2ad397ed09eebb89cb)

## [4.0.1] - 2026-02-08

### Added

- Added bstats

### Changed

- Updated the `plugin.yml` description + the author

## [4.0.0] - 2026-02-07

**Full rewrite with breaking changes. Data from EssentialsC 3.x (homes, warps, kits and other player data) does NOT migrate to 4.x, you have to start fresh or recreate it manually.**

### Added

- `/essc reload` to reload the configuration and messages
- `/essc debug` to print debug logs to the console
- New `config.yml` options and more granular permission nodes (e.g. `essentialsc.heal.others`)

### Changed

- Complete rewrite of the plugin for performance and maintainability
- Reduced the database system from 24 SQLite databases to 7
- Permissions changed from `essentialsc.command.<command>.<subcommand>` to `essentialsc.<command>.<subcommand>`
- Reworked the message system, it is much easier to configure now

### Removed

- Unused legacy commands like `/beezooka` and `/tree`
- The daily rewards system

## [3.0.0.2] - 2026-01-19

### Fixed

- Fixed following commands:
  - `/adminchat`
  - `/mail`
  - `/uptime`
  - `/fireball`
  - `/thunder`
  - `/report`
  - `/reportslist`
  - `/serverinfo`
  - `/feed`
  - `/break`
  - `/rules`

## [3.0.0.1] - 2026-01-18

### Changed

- Disabled commands are now completely unregistered, so commands from other plugins can be used instead (e.g. disable `/shop` to use the one from EconomyShopGUI). Needs a server restart to apply

### Fixed

- Some commands (for example `/setwarp`) not working
- The QuantitySelectorGUI

## [3.0.0.0] - 2026-01-17

### Added

- Added support to disable "modules":

  ```
  modules:
    teleport:
      enabled: true
      commands:
        fly: true
        tpa: true
        tpahere: true
        tpaccept: true
        tpdeny: true
        tpacancel: true
        tpall: true
        tpatoggle: true
        tpainfo: true
        tpp: true
        tp: true
        home: true
        spawn: true
        rtp: true

    economy:
      enabled: true
      commands:
        pay: true
        eco: true
        balance: true
        balancetop: true
        sell: true
        paytoggle: true
        payconfirmtoggle: true
        coinflip: true
        auction: true
        kit: true

  ```
- Added a QuantitySelectorGUI to the shop that allows you to buy more items at once

### Changed

- **Small Rework**
  "ServerEssentials" got a small rework:
  - Changed the name to **EssentialsC**
  - Changed the permissions:
   `essc.command.<command>.<subcommand>` to `serveressentials.command.<command>.<subcommand>`

### Fixed

- Fixed broken language keys
- Fixed many permission bugs

## [2.0.8.4] - 2026-01-10

### Fixed

- Fixed the rtp gui not working
- Fixed rtping lagging the server

## [2.0.8.3] - 2026-01-08

### Fixed

- Fixed Version mismatch

## [2.0.8.2] - 2026-01-08

### Added

- Added new languages ( total **10** ) :

  `sv.json`, `pl.json`, `ru.json`, `br.json`, `fr.json`, `en.json`, `de.json`,
  `fi.json`, `nl.json`, `it.json`, `es.json`,

### Changed

- Changed the default messages color ( Clean **blue** )

### Fixed

- Fixed many bugs

## [2.0.8.1] - 2026-01-02

### Fixed

- Fixed the plugin disabling
- Fixed the tpa command

## [2.0.8] - 2025-12-31

### Added

- First release of the ServerEssentials API ([docs](https://net.godlycow.org/api/), [JitPack](https://jitpack.io/#GodlyCow203/ServerEssentials/api-0.3.2))

### Changed

- Moved all databases to `/databases/`

### Fixed

- Players not being able to unlist their items from the auction house
- Minor bugs

## [2.0.7.9] - 2025-12-26

### Added

- Added more config options for the AFK system
- Added more config options for the Home system

- Added an early `/se reload` command (currently only reloads homes)

### Changed

- Changed the nick system --> Now uses a `SqLite` database ( `nicks.db` )
- Pushed the latest code for Github:
  https://github.com/GodlyCow203/ServerEssentials

### Fixed

- Fixed broken TPA `messages`
- Fixed the total in the sellgui **not** showing

## [2.0.7.8] - 2025-12-18

### Added

- Added missing VaultAPI methodes
- Added a new option in the `config.yml` file that allows you to **disable** the shop
- Added a new language File ( `br.json` )

### Changed

- Pushed the latest version to Github:
  > https://github.com/GodlyCow203/ServerEssentials/tree/main

### Fixed

- Fixed the broken `decoration.yml` file under /`shop`/

## [2.0.7.7] - 2025-12-16

### Fixed

- Fixed the shop configs resetting each restart
- Fixed a glitch that allowed players to bypass the rules GUI by spamming ESC

  ```
          Long lastOpen = lastReopenTime.get(player.getUniqueId());
          int spamAttempts = spamCount.getOrDefault(player.getUniqueId(), 0);

          long baseCooldown = 2000;
          long maxCooldown = 10000;
          long cooldown = Math.min(baseCooldown * (long)Math.pow(2, spamAttempts), maxCooldown);

          if (lastOpen != null && System.currentTimeMillis() - lastOpen < cooldown) {
              return;
          }

          if (lastOpen != null && System.currentTimeMillis() - lastOpen < 1000) {
              spamCount.put(player.getUniqueId(), spamAttempts + 1);
          }

          if (config.forceAcceptance() && pendingAcceptance.containsKey(player.getUniqueId())) {
              storage.hasAcceptedRules(player.getUniqueId()).thenAccept(accepted -> {
                  if (!accepted && player.isOnline()) {
                      player.sendMessage(langManager.getMessageFor(player, "rules.close.cannot-close",
                              "<red>You must accept the rules before playing!"));

                      long reopenDelay = Math.max(40L, cooldown / 50);
                      lastReopenTime.put(player.getUniqueId(), System.currentTimeMillis());
                      Bukkit.getScheduler().runTaskLater(plugin, () -> {
                          if (player.isOnline() && pendingAcceptance.containsKey(player.getUniqueId())) {
                              gui.showRules(player);
                          }
                      }, reopenDelay);
                  }
              });
          }
  ```

## [2.0.7.6] - 2025-12-15

### Fixed

- Fixed the plugin shutting down when using **Vault**

  ```
  [19:16:09] [ForkJoinPool.commonPool-worker-1/ERROR]: [ServerEssentials] SQL Error in pool 'economy': ALTER TABLE economy_settings ADD COLUMN pay_confirm_disabled BOOLEAN NOT NULL DEFAULT FALSE
  org.sqlite.SQLiteException: [SQLITE_ERROR] SQL error or missing database (duplicate column name: pay_confirm_disabled)
  	at org.sqlite.core.DB.newSQLException(DB.java:1179) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.DB.newSQLException(DB.java:1190) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.DB.throwex(DB.java:1150) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.NativeDB.prepare_utf8(Native Method) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.NativeDB.prepare(NativeDB.java:135) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.DB.prepare(DB.java:264) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.CorePreparedStatement.<init>(CorePreparedStatement.java:46) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc3.JDBC3PreparedStatement.<init>(JDBC3PreparedStatement.java:32) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc4.JDBC4PreparedStatement.<init>(JDBC4PreparedStatement.java:25) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc4.JDBC4Connection.prepareStatement(JDBC4Connection.java:34) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc3.JDBC3Connection.prepareStatement(JDBC3Connection.java:225) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc3.JDBC3Connection.prepareStatement(JDBC3Connection.java:205) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at ServerEssentials-2.0.7.5.jar//com.zaxxer.hikari.pool.ProxyConnection.prepareStatement(ProxyConnection.java:327) ~[?:?]
  	at ServerEssentials-2.0.7.5.jar//com.zaxxer.hikari.pool.HikariProxyConnection.prepareStatement(HikariProxyConnection.java) ~[?:?]
  	at ServerEssentials-2.0.7.5.jar//net.lunark.io.database.DatabaseManager.lambda$executeUpdate$0(DatabaseManager.java:112) ~[?:?]
  	at java.base/java.util.concurrent.CompletableFuture$AsyncRun.run(CompletableFuture.java:1804) ~[?:?]
  	at java.base/java.util.concurrent.CompletableFuture$AsyncRun.exec(CompletableFuture.java:1796) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinTask.doExec(ForkJoinTask.java:387) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(ForkJoinPool.java:1312) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinPool.scan(ForkJoinPool.java:1843) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinPool.runWorker(ForkJoinPool.java:1808) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinWorkerThread.run(ForkJoinWorkerThread.java:188) ~[?:?]
  [19:16:09] [Server thread/ERROR]: Error occurred while enabling ServerEssentials v2.0.7.5 (Is it up to date?)
  java.util.concurrent.CompletionException: org.sqlite.SQLiteException: [SQLITE_ERROR] SQL error or missing database (duplicate column name: pay_confirm_disabled)
  	at ServerEssentials-2.0.7.5.jar//net.lunark.io.database.DatabaseManager.lambda$executeUpdate$0(DatabaseManager.java:123) ~[?:?]
  	at java.base/java.util.concurrent.CompletableFuture$AsyncRun.run(CompletableFuture.java:1804) ~[?:?]
  	at java.base/java.util.concurrent.CompletableFuture$AsyncRun.exec(CompletableFuture.java:1796) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinTask.doExec(ForkJoinTask.java:387) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(ForkJoinPool.java:1312) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinPool.scan(ForkJoinPool.java:1843) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinPool.runWorker(ForkJoinPool.java:1808) ~[?:?]
  	at java.base/java.util.concurrent.ForkJoinWorkerThread.run(ForkJoinWorkerThread.java:188) ~[?:?]
  Caused by: org.sqlite.SQLiteException: [SQLITE_ERROR] SQL error or missing database (duplicate column name: pay_confirm_disabled)
  	at org.sqlite.core.DB.newSQLException(DB.java:1179) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.DB.newSQLException(DB.java:1190) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.DB.throwex(DB.java:1150) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.NativeDB.prepare_utf8(Native Method) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.NativeDB.prepare(NativeDB.java:135) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.DB.prepare(DB.java:264) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.core.CorePreparedStatement.<init>(CorePreparedStatement.java:46) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc3.JDBC3PreparedStatement.<init>(JDBC3PreparedStatement.java:32) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc4.JDBC4PreparedStatement.<init>(JDBC4PreparedStatement.java:25) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc4.JDBC4Connection.prepareStatement(JDBC4Connection.java:34) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc3.JDBC3Connection.prepareStatement(JDBC3Connection.java:225) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at org.sqlite.jdbc3.JDBC3Connection.prepareStatement(JDBC3Connection.java:205) ~[sqlite-jdbc-3.49.1.0.jar:?]
  	at ServerEssentials-2.0.7.5.jar//com.zaxxer.hikari.pool.ProxyConnection.prepareStatement(ProxyConnection.java:327) ~[?:?]
  	at ServerEssentials-2.0.7.5.jar//com.zaxxer.hikari.pool.HikariProxyConnection.prepareStatement(HikariProxyConnection.java) ~[?:?]
  	at ServerEssentials-2.0.7.5.jar//net.lunark.io.database.DatabaseManager.lambda$executeUpdate$0(DatabaseManager.java:112) ~[?:?]
  	... 7 more
  ```

## [2.0.7.5] - 2025-12-15

### Added

- Added the missing language keys to `en.json`
- Added a new Chatfilter:
  - Add/change **blacklisted** words in the `config.yml`
  - Use the permission `serveressentials.command.chatfilter.bypass` to bypass the filter and `serveressentials.command.chatfilter.see-bad-words` to see the blocked words

### Changed

- Enhanced the `config.yml`` file
- Cleaned up the code

### Removed

- Removed `disabled-commands:` from `config.yml`

### Fixed

- Fixed the `/payconfirmtoggle` command when using the **Internal Ecnomy**

## [2.0.7.4] - 2025-12-14

### Added

- Built-in economy system. If Vault is present it is used as usual, if not the plugin switches to the internal economy automatically

### Changed

- ServerEssentials is now fully standalone: LuckPerms is no longer required, Vault is optional and PlaceholderAPI only affects ServerEssentials placeholders

## [2.0.7.3] - 2025-12-13

### Changed

- Updated the default `en.json` language file

### Fixed

- The Shop now actually saves the updated shop configs and loads them correctly
- Fixed home permissions
- Fixed home placeholders
- Fixed the vanish command

## [2.0.7.2] - 2025-12-12

### Fixed

- Fixed the rtp system
- Fixed the shop configs not getting saved

## [2.0.7.1] - 2025-12-12

### Fixed

- Items could be taken out of the SellGUI

## [2.0.7] - 2025-12-12

### Added

- Per-player languages with `/language`, stored in `.json` files with support for unlimited custom languages
- `/database` to check the database status
- Sell GUI (`/sellg`), sell prices are pulled from all shop config files
- Rules GUI that players have to accept before playing (`force-acceptance`, `must-accept` and more in `config.yml`)
- Kit permissions are generated from the kit name (e.g. `serveressentials.command.kit.starter`)
- New default scoreboard layouts and `/scoreboard color <color>`

### Changed

- Moved data storage to 20+ SQLite databases
- Permissions now follow `serveressentials.command.<command>.<subcommand>`
- The shop now uses MiniMessage colors and the `blocks.yml` section was updated
- Rewrote the daily rewards system and the auction house, both are database-backed now
- Kits are database-backed now
- Improved scoreboard performance (up to 10x smoother)

### Removed

- The config option for disabling commands
- Legacy color codes in the shop

### Fixed

- Permissions across all commands, TPA and other commands now have proper permission checks
- The scoreboard showing three random blue numbers

## [2.0.6] - 2025-11-01

### Added

- `disabled-commands` list in `config.yml` to disable any command

### Changed

- Reworked all messages to a consistent style: red for errors and usage, yellow for information, green for success

### Fixed

- The scoreboard reappearing after being toggled
- The scoreboard not updating every second
- The report system

## [2.0.5] - 2025-10-23

### Fixed

- `/eco` showing `{balance}` and `{amount}` instead of the actual balance and amount
- `/scoreboard toggle` only toggling the scoreboard for about 2 seconds

## [2.0.4] - 2025-10-19

### Fixed

- The plugin not working on server hosts

## [2.0.3.2] - 2025-10-19 (beta)

### Fixed

- The kit system sending duplicated messages and giving kits twice
- Shop purchase messages showing raw color codes (`&f`)

## [2.0.3.1] - 2025-10-18 (beta)

### Added

- `/se reload` to reload `/messages/`, `/config/`, `/shop/` and the plugin configs (`/storage/` is not reloaded to prevent data corruption)

### Fixed

- Servers crashing because of invalid gradle caches
- Small bugs

## [2.0.2] - 2025-10-07

### Added

- Welcome system for new players, configurable in `FJ.yml` (custom items, MiniMessage, custom GUIs with a GUI builder, sounds, particles, boss bars and titles)
- `/firstjoin <reload | gui <id>>`

### Fixed

- Player names showing green instead of white
- Economy and RTP messages looking bad
- Server crashes caused by the plugin

## [2.0.1] - 2025-09-25

### Added

- `/editsign <line1> | <line2> | <line3> | <line4>`
- `/powertool <command> | <uses> | <name> | <tool> | enchanted <yes/no>` (-1 for infinite uses)
- `/nicks <reload | reset <player>>`
- Auto AFK

### Changed

- Reworked `/nick`, the AFK system and TPA, all with new config options

## [2.0] - 2025-09-13

**Total rework. Requires Vault, LuckPerms and PlaceholderAPI. Restart your server after updating and back up your configs.**

### Added

- Vault integration for better economy support with other plugins
- MiniMessage and HEX color support (`<#rrggbb>`), 90% of all messages are customizable in `/messages/`
- Lots of new permission nodes (e.g. `serveressentials.ah.sell`)
- bStats support
- An experimental `/database/` folder (beta)

### Changed

- New file structure: data in `/storage/`, messages in `/messages/`, shop configs in `/shop/`
- Rewrote every command, including the homes, scoreboard and TPA systems
- Performance improvements

### Fixed

- Players being able to run commands without permission
- Mutes not saving properly
- Lots of other bugs

## [1.11] - 2025-08-03

### Added

- HEX color support for kits
- Pre-made shop sections with a variety of items

### Changed

- Reworked the whole shop system: the main GUI, every section and every sub-GUI are customizable, each section has its own config file
- Reworked kits with a customizable GUI and new starter kits
- Players can set one home by default, more need `serveressentials.sethome.<number>`

### Removed

- `/sellgui`, items are sold directly in the shop GUI now
- `/autobroadcast` (temporarily)

### Fixed

- Rank HEX colors (`&#123abc`) showing as text in chat
- `/clear`, `/pingall` and `/afk` not working as intended
- Missing or broken permissions
- Various minor bugs

## [1.10] - 2025-07-18

### Added

- Sound effects for all plugin GUIs
- A GUI for `/gamemode`
- `/daily` rewards (10 days by default, configurable)
- `/restart` to restart the server

### Changed

- Reworked the MOTD (`motd.yml`), scoreboard, ranks and kits with HEX color support (`&#rrggbb`)
- The scoreboard updates every second
- TPA messages are clickable
- `/rename` and `/setloreline` support HEX colors

## [1.9] - 2025-06-23

### Added

- `startermoney.yml` to give players money on their first join
- `prefix.yml` to change the command prefix (default `[SE]`)
- Custom ranks
- Enchantment support and default kits

### Changed

- Reworked the TPA and notes systems
- New scoreboard look

### Fixed

- Items being unmovable in some situations
- Item duplication bugs
- Anvils and renaming not working
- Various stability bugs

## [1.8] - 2025-06-21

### Added

- `/swap`, `/sleep`, `/magnet`, `/notes`, `/glow`, `/reply`, `/iteminfo` and `/lockdown`
- `/loadworld`, `/unloadworld`, `/worldlist` and `/tpp <world> <player>` (`/loadworld` can lag)
- `/uptime` and `/session`

### Changed

- New join and leave messages

## [1.7] - 2025-06-02

### Added

- `/craft`, `/fakeop`, `/speed [1-10]`, `/fly` and `/serverinfo`
- `consolecommands.yml` to run console commands automatically

### Fixed

- All warnings in the server log
- Various bugs

## [1.6.2] - 2025-05-21

### Fixed

- 1.6 not working and crashing some servers

## [1.6] - 2025-05-18

### Added

- Customizable scoreboard (`scoreboard.yml`) with `/scoreboard reload`, `/scoreboard enable` and `/scoreboard disable`
- Selling items from your inventory in the shop by right-clicking
- More RTP options: cooldown, radius and per-world toggle
- `%serveressentials_money%` placeholder

### Changed

- New shop, auction house (10 items per page) and sell GUI design

## [1.5] - 2025-05-11

**Delete the ServerEssentials folder too, not only the jar.**

### Added

- 6 new shop sections (14 total) with multiple pages per section
- Prices, slot, material, page and amount are editable in `shopitems.yml`
- A [Media] rank and `/rank remove <player>`
- Homes GUI (`/homes`), `/deletehome <name>` and `/renamehome <old> <new>`

### Removed

- The default [Member] rank on join

## [1.4] - 2025-05-06

### Added

- Player vaults (`/pv 1-10`), each with its own permission (`serveressentials.vault1`, ...)
- 9 ranks with `/rank set <player> <rank>`, using LuckPerms groups with the same name
- `/setmodt <message>` to set the MOTD
- Placeholders: `%serveressentials_death%`, `%serveressentials_kills%`, `%serveressentials_blocks_placed%`, `%serveressentials_blocks_brocken%` (needs PlaceholderAPI)
- `/kills` and `/death`
- `/broadcast` with color codes
- `/rules` with a config file and `/rules reload`
- `/serveressentials version`, staff get notified about new versions

## [1.3] - 2025-05-03

### Added

- Kits (`kit.yml`) with a permission per kit (`serveressentials.kit1` to `kit7`) and `/kit reload`
- Better join and leave messages
- `/report <player> <reason>`, reports are sent to online staff and the console
- $1000 starting money on first join

## [1.2] - 2025-04-29

### Added

- Shop config file to change buy price, sell price, amount, slot and item, plus `/shop reload`
- `%serveressentials_playtime%` and `%serveressentials_isop%` placeholders (needs PlaceholderAPI)

## [1.1] - 2025-04-28

### Added

- Prefixes for every command
- Support for 1.20.x - 1.21.x

### Fixed

- Reported bugs

## [1.0] - 2025-04-19

### Added

- First release, separate builds for 1.20.x and 1.21.x, works with Bukkit/Spigot/Paper

[Unreleased]: https://github.com/GodlyCow203/EssentialsC/commits/main
[4.3.7]: https://modrinth.com/plugin/essentialsc/version/4.3.7
[4.3.6]: https://modrinth.com/plugin/essentialsc/version/VW2qp3e9
[4.3.5]: https://modrinth.com/plugin/essentialsc/version/QmKxfMyn
[4.3.4]: https://modrinth.com/plugin/essentialsc/version/RdyUy02p
[4.3.3]: https://modrinth.com/plugin/essentialsc/version/nE2JbAyy
[4.3.2]: https://modrinth.com/plugin/essentialsc/version/EpbP8XP0
[4.3.1.2]: https://modrinth.com/plugin/essentialsc/version/ktarMfxD
[4.3.1]: https://modrinth.com/plugin/essentialsc/version/VxaqBd7m
[4.3.0]: https://modrinth.com/plugin/essentialsc/version/2T3awGxV
[4.2.9]: https://modrinth.com/plugin/essentialsc/version/2WAMWuvT
[4.2.8]: https://modrinth.com/plugin/essentialsc/version/x9O75ptq
[4.2.7.1]: https://modrinth.com/plugin/essentialsc/version/kW3DjvqF
[4.2.7]: https://modrinth.com/plugin/essentialsc/version/VzgE2Hfp
[4.2.6]: https://modrinth.com/plugin/essentialsc/version/C5vRg56I
[4.2.5]: https://modrinth.com/plugin/essentialsc/version/ySWINkZP
[4.2.4]: https://modrinth.com/plugin/essentialsc/version/6vOX1MsU
[4.2.3]: https://modrinth.com/plugin/essentialsc/version/s3CVz4Uo
[4.2.2]: https://modrinth.com/plugin/essentialsc/version/ml0yAP8y
[4.2.1]: https://modrinth.com/plugin/essentialsc/version/Uvmxh5DC
[4.2.0]: https://modrinth.com/plugin/essentialsc/version/UmMiZ6c2
[4.1.9]: https://modrinth.com/plugin/essentialsc/version/pa5j5LRv
[4.1.8]: https://modrinth.com/plugin/essentialsc/version/KQ7xOhkS
[4.1.7]: https://modrinth.com/plugin/essentialsc/version/7iVEjpPf
[4.1.6]: https://modrinth.com/plugin/essentialsc/version/kvbUr9jd
[4.1.5]: https://modrinth.com/plugin/essentialsc/version/yoAqJpnW
[4.1.4]: https://modrinth.com/plugin/essentialsc/version/OLHvIKTy
[4.1.3]: https://modrinth.com/plugin/essentialsc/version/W4kaXaIx
[4.1.2]: https://modrinth.com/plugin/essentialsc/version/wepft8Ul
[4.1.1]: https://modrinth.com/plugin/essentialsc/version/sf9BfAx6
[4.1.0]: https://modrinth.com/plugin/essentialsc/version/kbakK75B
[4.0.9]: https://modrinth.com/plugin/essentialsc/version/D10RN3Fl
[4.0.8]: https://modrinth.com/plugin/essentialsc/version/eLRT4VfC
[4.0.7]: https://modrinth.com/plugin/essentialsc/version/coJydCrA
[4.0.6]: https://modrinth.com/plugin/essentialsc/version/jP32SDHN
[4.0.5]: https://modrinth.com/plugin/essentialsc/version/zYin9s7u
[4.0.4]: https://modrinth.com/plugin/essentialsc/version/8DbVurRc
[4.0.3]: https://modrinth.com/plugin/essentialsc/version/ECQELUR9
[4.0.2]: https://modrinth.com/plugin/essentialsc/version/vJZIvv0c
[4.0.1]: https://modrinth.com/plugin/essentialsc/version/baSbRR1J
[4.0.0]: https://modrinth.com/plugin/essentialsc/version/puXUzxQz
[3.0.0.2]: https://modrinth.com/plugin/essentialsc/version/niIz7cF1
[3.0.0.1]: https://modrinth.com/plugin/essentialsc/version/UXebq92G
[3.0.0.0]: https://modrinth.com/plugin/essentialsc/version/hxASuDgV
[2.0.8.4]: https://modrinth.com/plugin/essentialsc/version/5gys2QHn
[2.0.8.3]: https://modrinth.com/plugin/essentialsc/version/nUdhgUNL
[2.0.8.2]: https://modrinth.com/plugin/essentialsc/version/lhp4iG5R
[2.0.8.1]: https://modrinth.com/plugin/essentialsc/version/zgYUCd0l
[2.0.8]: https://modrinth.com/plugin/essentialsc/version/lZU7MvVg
[2.0.7.9]: https://modrinth.com/plugin/essentialsc/version/o1FT3TgA
[2.0.7.8]: https://modrinth.com/plugin/essentialsc/version/Ju4hq5Sr
[2.0.7.7]: https://modrinth.com/plugin/essentialsc/version/qI0KFvXr
[2.0.7.6]: https://modrinth.com/plugin/essentialsc/version/xuBpbtla
[2.0.7.5]: https://modrinth.com/plugin/essentialsc/version/F3eU0JqN
[2.0.7.4]: https://modrinth.com/plugin/essentialsc/version/gLWnudrE
[2.0.7.3]: https://modrinth.com/plugin/essentialsc/version/q9TD6Mzj
[2.0.7.2]: https://modrinth.com/plugin/essentialsc/version/aVeZSEAi
[2.0.7.1]: https://modrinth.com/plugin/essentialsc/version/WqF0gFXn
[2.0.7]: https://modrinth.com/plugin/essentialsc/version/zayYm0k4
[2.0.6]: https://modrinth.com/plugin/essentialsc/version/PLhEBYcJ
[2.0.5]: https://modrinth.com/plugin/essentialsc/version/5lnc3SLv
[2.0.4]: https://modrinth.com/plugin/essentialsc/version/R67m2WcY
[2.0.3.2]: https://modrinth.com/plugin/essentialsc/version/YKd8sOEp
[2.0.3.1]: https://modrinth.com/plugin/essentialsc/version/JZqDFvgY
[2.0.2]: https://modrinth.com/plugin/essentialsc/version/fLJI2t1b
[2.0.1]: https://modrinth.com/plugin/essentialsc/version/sIqc1Gma
[2.0]: https://modrinth.com/plugin/essentialsc/version/Hhi9gRfN
[1.11]: https://modrinth.com/plugin/essentialsc/version/telUI0eq
[1.10]: https://modrinth.com/plugin/essentialsc/version/BeaFOf22
[1.9]: https://modrinth.com/plugin/essentialsc/version/EmNnrT8z
[1.8]: https://modrinth.com/plugin/essentialsc/version/ER9seO8s
[1.7]: https://modrinth.com/plugin/essentialsc/version/p9Et7C4e
[1.6.2]: https://modrinth.com/plugin/essentialsc/version/MTdhbNPg
[1.6]: https://modrinth.com/plugin/essentialsc/version/Jk88DkXj
[1.5]: https://modrinth.com/plugin/essentialsc/version/azuEEZ8D
[1.4]: https://modrinth.com/plugin/essentialsc/version/ZonJQe33
[1.3]: https://modrinth.com/plugin/essentialsc/version/YKUDUhhP
[1.2]: https://modrinth.com/plugin/essentialsc/version/9ZUI9EpI
[1.1]: https://modrinth.com/plugin/essentialsc/version/P6SbJCdJ
[1.0]: https://modrinth.com/plugin/essentialsc/version/Lb5JLZIo
