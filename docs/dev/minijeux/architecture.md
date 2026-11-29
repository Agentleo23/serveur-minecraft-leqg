# Phase 2 architecture: survival-state vault, worlds, games (28/11/2026)

> Raw research report, kept in English as written. The French summary and the decisions are in
> [`../MINIJEUX.md`](../MINIJEUX.md). Facts were checked on 28/11/2026 (Paper 26.3 builds 263/264); recheck
> versions before relying on them.

## Summary

Phase 2 design for LEQG mini-games, based on the plugin code (LeqgPlugin, core, social, voice, the pack configs) and on javap checks of the Paper 26.3 build 264 API jar (extracted from the paperclip jar) and of server internals (the patched 26.3 server jar of build 263 in the scratchpad). Nothing in the repository was modified. Core idea: add an always-on core service, fr.leqg.core.espace. It holds a survival vault per player: one JSON file per UUID, written atomically with fsync plus a second copy, versioned and checksummed, with items encoded by ItemStack.serializeItemsAsBytes. A session marker is stored in the player's own PDC, so it lives in the same atomic .dat file as the state it describes. Transfers follow a strict order. Leaving survival: snapshot, durable write, marker, clear, teleport. Coming back: teleport, restore, remove marker, Player#saveData, archive. One pure decision function, run at join, at startup and by an invariant checker, makes every crash window either restore, archive or orphan the vault, so nothing is lost or duplicated. Global guards cover: cross-space teleports, portals, ender pearls, respawn and spawn point, advancements, statistics, recipes, ender chest and deaths. Graves are blocked by fake deaths plus keepInventory (GravesX checks it) plus cancelling GravesX's own GraveCreateEvent. The vault service also works in safe mode. The new 'minijeux' module, like the others, is off in safe mode. It owns a persistent void lobby world leqg:minijeux and throwaway generated arena worlds leqg:partie_<game>_<n> (folders under world/dimensions/leqg/), using per-world game rules, weather, time, difficulty and border, which in 26.3 are verified to stay inside each world. It also holds a small game framework and the games: Build Battle and BedWars, plus Spleef, TNT Run, Block Party, Parkour, Sky Wars and Hide and Seek (Murder Mystery later). Effort: about 15-17 agent-days for the foundation with Spleef, about 33-40 for everything. The test plan covers unit tests (codec, store, decision table, generators), bench scenarios with bots, RCON NBT and stats-file diffs, deterministic crash injection and kill -9, and real-client checks.

## Recommendation

Keep a single Paper server with separate worlds, but put the safety outside the mini-games module. The vault, the transfer sequences, the guards, the join restore and the '/leqg coffre' command go in an always-on core package, fr.leqg.core.espace, registered before the safe-mode branch, so survival belongings come back even if data.yml is broken or the minijeux module fails to start. Rules to hold to:
- Store the survival snapshot in a per-UUID JSON vault, written durably (tmp file, force, atomic move, second copy, read-back check). Put the session marker in the player's own PDC, so the .dat saying 'mini-games state' and the vault holding the survival state can never disagree.
- Follow the transfer order strictly: snapshot, write, marker, clear, teleport to leave; teleport, restore, remove marker, saveData, archive to come back. Do not call saveData at departure, so that a crash leaves the player consistent with the world.
- Settle every situation with one pure, unit-tested decide() function, used at join, at startup and by a 1-second invariant checker.
- Never let players really die in mini-games. If they do anyway, keep the inventory and redirect the respawn. Block graves three ways (no real deaths, keepInventory, and cancelling GravesX's GraveCreateEvent), and leave GravesX's world whitelist alone unless the level name is checked.
- Use a persistent void lobby, leqg:minijeux, and throwaway generated arena worlds, leqg:partie_*. Maps are code, so there are no assets to upload on Minestrator and a reset costs nothing. Change only per-world settings, which are verified to stay in their world in 26.3. Check paper-global.yml time.affects-all-worlds at startup.

Delivery: first 2.1.0, the foundation with Spleef, released only after the bench scenarios pass, including the deterministic crash injection (Runtime.halt at each step) and the full NBT and stats diffs. Then TNT Run, Block Party and Parkour; then Build Battle; then BedWars; then Sky Wars and Hide and Seek. Each one is a plain LEQG.jar update.

Before any code:
1. Save this design in the repository as docs/dev/MINIJEUX.md (in French), with a SPEC.md section and a CLAUDE.md Phase 2 pointer plus a Journal line, as the owner explicitly asked so a new session can continue.
2. Agree now with the phase-1 team on the HUD contract (Espaces plus EspaceChangeEvent; the survie module draws only for SURVIE players), the module order, and the squaremap setting that hides leqg worlds.

## Findings

### 0. Repository facts phase 2 must plug into

- LeqgPlugin.onEnable builds Debug, ConfigFiles, Msg, GameState (plugins/LEQG/data.yml), the shared services, AdminCommand + CoreSubcommands/DiagSubcommands, registers itself as a Listener (onJoin at LOWEST kicks non-ops when state.isLoadFailed(), i.e. safe mode), then enables a fixed module list; in safe mode NO module is enabled. onDisable: sayGoodbye() kicks everyone when Bukkit.isStopping() (processed after Paper's 'Saving players'), modules disabled in reverse order, data.yml saved synchronously.
- Module contract fr.leqg.core.Module: id/load/enable/disable/reload/save/diagnose; module state in data.yml modules.<id>. Every module /leqg subcommand must be listed in AdminCommand.MODULE_SUBCOMMANDS (SousCommandesDesModulesTest).
- GameState.writeAtomically is the durable-write recipe to reuse: temp file + FileChannel.force(true) + Files.move(ATOMIC_MOVE) + .bak + monotonic sequence; unreadable data.yml and .bak => safe mode.
- Chat: ChatSnapshot every 5 ticks; ProximityRouter delivers PROCHE only if sameWorld and distance <= 48; '!' is GLOBAL to everybody; ECOUTE copies to /ecoute admins; ChatModule.worldLabel() falls back to w.getName() (would print 'leqg:minijeux').
- Voice: VoiceSnapshot (world UUID, positions, radios) read by the SVC network thread; VoiceRouter honours radio.inter-dimension (false in voix.yml); radioCapable is false only for spectators today; radios are LEQG items (PDC leqg:radio*, Keys.CUSTOM_ITEM), given by /radio donner, crafted from a recipe touched only at startup (Paper 26.3 reloads online players' advancements from disk on recipe add/remove).
- Pack: voicechat-server.properties max_voice_distance=48, spectator_interaction=false, enable_groups=true; GravesX overrides in aa-leqg.yml (first value read wins).
- Phase 1 (survie module: per-player sidebar, Tab header/footer, /hud) is in progress; local branches leqg11/survie and leqg11/monde are still identical to 7af751c, so phase 2 needs an explicit HUD hand-over contract, not their code.
- Bench available: tools/dev/start-test-server.sh (--fresh, --prod, --sans-gravesx, --sans-voicechat), rcon.py, mineflayer bots (protocol 1.20.4 via ViaVersion/ViaBackwards), robustesse-crash.sh (random kill -9 loop), test plugins (monde-testplugin, voice-e2e LeqgTestHooks), fake SVC client, real 26.3 client (portablemc + Xvfb).

Sources: /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/LeqgPlugin.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/Module.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/GameState.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/command/AdminCommand.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/ProximityRouter.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/ChatModule.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/voice/VoiceModule.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/voice/VoiceRouter.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/voice/RadioListener.java, /home/user/serveur-minecraft-leqg/plugin/src/main/resources/voix.yml, /home/user/serveur-minecraft-leqg/server/pack/plugins/voicechat/voicechat-server.properties, /home/user/serveur-minecraft-leqg/server/pack/plugins/GravesX/config/aa-leqg.yml, /home/user/serveur-minecraft-leqg/CLAUDE.md, /home/user/serveur-minecraft-leqg/docs/dev/SPEC.md, /home/user/serveur-minecraft-leqg/docs/dev/TESTING.md

### 1. Verified Paper 26.3 facts (javap)

API jar of build 264 extracted to (dossier temporaire de la session) (re-extract with unzip from cache264/paper.jar if the scratchpad is gone). Internals read in the patched 26.3 server jar of build 263 (scratchpad/ts-smoke/versions/26.3/paper-26.3.jar); re-check on 264 with java -Dpaperclip.patchonly=true -jar paper.jar in an empty folder, which patches without starting a server.
- WorldCreator: ofKey(NamespacedKey), ofNameAndKey, new WorldCreator(String) (key minecraft:<lowercase name, spaces to _>; for ofKey with another namespace the Bukkit name is 'ns:key'), generator, biomeProvider, environment, type, seed, generateStructures, hardcore, bonusChest, forcedSpawnPosition(Position, yaw, pitch) (used by MinecraftServer.initWorld, avoids the spawn search), createWorld(). keepSpawnLoaded(TriState) is deprecated and never read. World#setKeepSpawnInMemory is a deprecated no-op (empty body). 26.3 has no spawn chunks and no spawn-chunk game rule; use World#addPluginChunkTicket(x, z, plugin).
- CraftServer.createWorld: refused during STARTUP (LEQG loads POSTWORLD: OK in onEnable); returns the loaded world if the name exists; data at LevelStorageAccess.getDimensionPath(key) = world/dimensions/<namespace>/<path> (DimensionType.getStorageFolder); WorldFolderMigration.migrateApiWorld moves legacy root folders; prepareLevel only waits for ticketed chunks. Plugin worlds are not in the registry LevelStems loaded by PaperWorldLoader.loadInitialWorlds, so the module recreates them each start (confirm on bench).
- World#getWorldPath() = dimension folder. Bukkit.unloadWorld(World, boolean save) returns false for minecraft:overworld, when players are present or WorldUnloadEvent is cancelled. World#setAutoSave(false) stops autosaves (the final shutdown save may still be forced), so arenas are unloaded with save=false in the module's disable and leftovers are deleted at enable.
- Per-dimension saved data: <dim>/data/minecraft/{game_rules,weather,world_clocks,world_border,world_gen_settings,raids,chunk_tickets,scheduled_events}.dat, <dim>/data/paper/{level_overrides,metadata (world UUID),persistent_data_container}.dat, <dim>/paper-world.yml. Global: world/level.dat, world/players/{data,stats,advancements}/<uuid>, world/data/minecraft/{scoreboard,custom_boss_events,stopwatches,random_sequences,world_clocks}.dat.
- Per level: ServerLevel.gameRules (from the level's GameRuleMap saved data), WeatherData, PaperLevelOverrides (spawn, game time, game type, difficulty; syncRootData only when the dimension is minecraft:overworld). ServerLevel.clockManager() is per level unless paper-global.yml time.affects-all-worlds is true (false in the generated bench config).
- Rules: org.bukkit.GameRules.* (ADVANCE_TIME, ADVANCE_WEATHER, KEEP_INVENTORY, SPAWN_MOBS, SPAWN_MONSTERS, SPAWN_PHANTOMS, SPAWN_PATROLS, SPAWN_WANDERING_TRADERS, SPAWN_WARDENS, RAIDS, PVP, IMMEDIATE_RESPAWN, SHOW_DEATH_MESSAGES, SHOW_ADVANCEMENT_MESSAGES, LOCATOR_BAR, ALLOW_ENTERING_NETHER_USING_PORTALS, FIRE_SPREAD_RADIUS_AROUND_PLAYER, RANDOM_TICK_SPEED, RESPAWN_RADIUS, FALL_DAMAGE, NATURAL_HEALTH_REGENERATION, BLOCK_DROPS, ENTITY_DROPS, MOB_DROPS, MOB_GRIEFING, TNT_EXPLODES, COMMAND_BLOCKS_WORK, SPAWNER_BLOCKS_WORK, SPECTATORS_GENERATE_CHUNKS...); the org.bukkit.GameRule legacy constants are deprecated.
- Default Bukkit names: world, world_nether, world_the_end (PaperWorldLoader.defaultWorldName).
- ChunkGenerator: generateNoise/Surface/Bedrock/Caves(WorldInfo, Random, x, z, ChunkData), shouldGenerate*(), getDefaultBiomeProvider, getFixedSpawnLocation, isParallelCapable; BiomeProvider; Biome.THE_VOID; io.papermc.paper.math.Position.block(x,y,z).
- Events present: PlayerChangedWorldEvent, PlayerTeleportEvent (causes ENDER_PEARL COMMAND PLUGIN NETHER_PORTAL END_PORTAL SPECTATE END_GATEWAY CONSUMABLE_EFFECT DISMOUNT EXIT_BED UNKNOWN CHORUS_FRUIT), PlayerPortalEvent, EntityPortalEvent, EntityTeleportEvent, io.papermc.paper.event.entity.EntityPortalReadyEvent, PlayerTeleportEndGatewayEvent, PortalCreateEvent, PlayerJoinEvent, PlayerQuitEvent (QuitReason DISCONNECTED KICKED TIMED_OUT ERRONEOUS_STATE), org.spigotmc...PlayerSpawnLocationEvent (deprecated), io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent (getConnection().getProfile(), get/setSpawnLocation, isNewPlayer), com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent (cancellable), PlayerStatisticIncrementEvent, PlayerRecipeDiscoverEvent, PlayerDeathEvent (setKeepInventory, getDrops, setKeepLevel, setShouldDropExperience, deathMessage, setShowDeathMessages), PlayerRespawnEvent#setRespawnLocation, PlayerPostRespawnEvent, com.destroystokyo.paper.event.player.PlayerSetSpawnEvent (cancellable; Cause BED RESPAWN_ANCHOR PLAYER_RESPAWN COMMAND PLUGIN UNKNOWN), PlayerSpawnChangeEvent (deprecated), PlayerBedEnterEvent, InventoryOpenEvent, PrepareItemCraftEvent, CraftItemEvent, InventoryCreativeEvent, EntityPickupItemEvent, PlayerAttemptPickupItemEvent, PlayerDropItemEvent, EntityDamageEvent (getFinalDamage, causes incl. KILL VOID WORLD_BORDER), FoodLevelChangeEvent, BlockFromToEvent, EntityExplodeEvent, PlayerClientLoadedWorldEvent, WorldLoadEvent/WorldUnloadEvent, EntitiesLoadEvent, CreatureSpawnEvent. Entities: TextDisplay, BlockDisplay, Interaction, Mannequin; Entity#setPersistent.
- Respawn internals: ServerPlayer.findRespawnPositionAndUseSpawnBlock0 fires PlayerRespawnEvent and runs the respawn-anchor charge consumer only if the location was NOT changed. PlayerList.respawn clears the respawn point when the bed/anchor is missing via setRespawnPosition(null, false, PlayerSetSpawnEvent.Cause.PLAYER_RESPAWN); TeleportTransition.withChangedLocation keeps that flag.
- Statistics: CraftEventFactory never fires PlayerStatisticIncrementEvent for 22 stats: FALL_ONE_CM, BOAT_ONE_CM, CLIMB_ONE_CM, WALK_ON_WATER_ONE_CM, WALK_UNDER_WATER_ONE_CM, FLY_ONE_CM, HORSE_ONE_CM, MINECART_ONE_CM, PIG_ONE_CM, PLAY_ONE_MINUTE, SWIM_ONE_CM, WALK_ONE_CM, SPRINT_ONE_CM, CROUCH_ONE_CM, TIME_SINCE_DEATH, SNEAK_TIME, TOTAL_WORLD_TIME, TIME_SINCE_REST, AVIATE_ONE_CM, STRIDER_ONE_CM, HAPPY_GHAST_ONE_CM, NAUTILUS_ONE_CM. CraftPlayer.setStatistic calls ServerStatsCounter.setValue (no event). 86 Statistic constants: 8 typed, 78 untyped.
- Player#saveData() = PlayerDataStorage.save (only the .dat; stats and advancements are saved by PlayerList.save at autosave/quit). OfflinePlayer#getPersistentDataContainer() (read-only view). OfflinePlayer#getRespawnLocation() defaults to getRespawnLocation(false): no chunk load, no validation.
- Login: PrepareSpawnTask (configuration phase) fires the async spawn-location event, then loads chunks around the chosen spawn before the join.
- ItemStack.serializeItemsAsBytes(ItemStack[]) / deserializeItemsFromBytes(byte[]): versioned, length-prefixed; empty slots kept (length 0 decodes to ItemStack.empty()); each item goes through deserializeBytes (DataVersion + DataFixer).
- Also: UnsafeValues#getDataVersion, serializeEntity/deserializeEntity; Registry.ATTRIBUTE/STATISTIC/MOB_EFFECT; PotionEffect#getHiddenPotionEffect and the 7-argument constructor; AttributeInstance get/setBaseValue, getModifiers, removeModifier(Key), addTransientModifier; Player#getEnderPearls(); HumanEntity#releaseLeft/RightShoulderEntity, closeInventory(InventoryCloseEvent.Reason.PLUGIN), getItemOnCursor; TeleportFlag.EntityState RETAIN_PASSENGERS/RETAIN_VEHICLE/RETAIN_OPEN_INVENTORY; Entity#teleportAsync(Location, TeleportCause, TeleportFlag...); World#setViewDistance/setSimulationDistance/getWorldBorder/setDifficulty/setSpawnLocation/setStorm/setClearWeatherDuration/getChunkAtAsync; Player#setPlayerTime/resetPlayerTime, setPlayerWeather/resetPlayerWeather, setWorldBorder, setScoreboard; ScoreboardManager#getNewScoreboard; Team.Option NAME_TAG_VISIBILITY/DEATH_MESSAGE_VISIBILITY/COLLISION_RULE.
- GravesX 2026.4.9.3: com.ranull.graves.listener.EntityDeathListener (isKeepInventory(PlayerDeathEvent) reads getKeepInventory(); permission graves.keepinventory.bypass is default false in its plugin.yml; isValidWorld reads settings.default.default.world, default [ALL]); PlayerDeathListener at MONITOR; dev.cwhead.GravesX.event.GraveCreateEvent extends GraveEntityEvent, whose parent GraveEvent implements org.bukkit.event.Cancellable.
- Simple Voice Chat 2.6.27 API: VoicechatServerApi#groupBuilder() with setName/setPassword/setPersistent/setHidden/setType(Group.Type NORMAL|OPEN|ISOLATED)/build, removeGroup, getConnectionOf(UUID), VoicechatConnection#getGroup/setGroup.

Sources: (dossier temporaire de la session) (dossier temporaire de la session) (dossier temporaire de la session) (dossier temporaire de la session) (26.3 folder layout), (dossier temporaire de la session) (dossier temporaire de la session) /root/.m2/repository/de/maxhenkel/voicechat/voicechat-api/2.6.27/voicechat-api-2.6.27.jar, org.bukkit.craftbukkit.CraftServer#createWorld/unloadWorld, net.minecraft.server.level.ServerLevel#clockManager/getGameRules, io.papermc.paper.world.saveddata.PaperLevelOverrides#syncRootData, net.minecraft.server.level.ServerPlayer#findRespawnPositionAndUseSpawnBlock0, net.minecraft.server.players.PlayerList#respawn, org.bukkit.craftbukkit.event.CraftEventFactory$1 (statistic switch), net.minecraft.server.network.config.PrepareSpawnTask$Preparing

### 2. Worlds: layout, creation, reset, keeping survival untouched

- Space rule: every world whose key namespace is 'leqg' is MINIJEUX (namespace reserved for this module); anything else is SURVIE (unknown worlds default to survival, so survival rules never weaken). Survival stays world/dimensions/minecraft/{overworld,the_nether,the_end} (Bukkit names world, world_nether, world_the_end).
- Lobby: key leqg:minijeux (Bukkit name 'leqg:minijeux', folder world/dimensions/leqg/minijeux/). Persistent (autosave on), so the owner can decorate it in creative mode. Created or loaded at module enable with WorldCreator.ofKey(new NamespacedKey(plugin, 'minijeux')).environment(World.Environment.NORMAL).generator(new LobbyGenerator()).biomeProvider(single biome).generateStructures(false).bonusChest(false).seed(0).forcedSpawnPosition(Position.block(0, 65, 0), 0f, 0f).createWorld(). The generator draws a default hub near 0,0 (floating platform, one pad per game, a return pad) and air elsewhere. Module entities (TextDisplay labels, Interaction hitboxes, Mannequin hosts, leaderboards) are spawned at each enable with setPersistent(false) and Keys.ENTITY_ROLE 'minijeux:...' (never duplicated). addPluginChunkTicket on the spawn chunks while the module runs. Admin command to regenerate.
- Arenas: one throwaway world per running game, key leqg:partie_<game>_<n>. Built by a per-game generated ChunkGenerator: the map is code (floors, islands, plots, parkour course), tested by unit tests, with no binary assets to upload on Minestrator. A fresh map = a fresh world (chunk generation runs off the main thread); needed chunks are preloaded with World#getChunkAtAsync before teleporting. Reset = teleport everyone out, Bukkit.unloadWorld(w, false), then an asynchronous recursive delete of the saved w.getWorldPath(). setAutoSave(false). At enable, any leftover world/dimensions/leqg/partie_* is unloaded if loaded and deleted. Admin-built template maps can come later: a copied dimension folder must drop data/paper/metadata.dat (it holds the world UUID).
- Per-world settings, reapplied at every creation or enable, all verified per level. Lobby: ADVANCE_TIME false, ADVANCE_WEATHER false, SPAWN_MOBS/SPAWN_MONSTERS/SPAWN_PHANTOMS/SPAWN_PATROLS/SPAWN_WANDERING_TRADERS/SPAWN_WARDENS/RAIDS false, KEEP_INVENTORY true, IMMEDIATE_RESPAWN true, SHOW_DEATH_MESSAGES false, SHOW_ADVANCEMENT_MESSAGES false, PVP false, FALL_DAMAGE/FIRE_DAMAGE/DROWNING_DAMAGE/FREEZE_DAMAGE false, MOB_GRIEFING false, FIRE_SPREAD_RADIUS_AROUND_PLAYER 0, RANDOM_TICK_SPEED 0, BLOCK_DROPS/ENTITY_DROPS/MOB_DROPS false, TNT_EXPLODES false, ALLOW_ENTERING_NETHER_USING_PORTALS false, COMMAND_BLOCKS_WORK false, SPAWNER_BLOCKS_WORK false, SPECTATORS_GENERATE_CHUNKS false, RESPAWN_RADIUS 0. Arenas start from this preset and each game overrides some rules (PVP, FALL_DAMAGE, TNT_EXPLODES, LOCATOR_BAR false for hide-and-seek games...). Also: setDifficulty (PEACEFUL lobby, NORMAL arenas with hunger handled by FoodLevelChangeEvent), setSpawnLocation, setStorm(false) + setClearWeatherDuration, getWorldBorder().setCenter/setSize per arena, setViewDistance(6), setSimulationDistance(4).
- Survival untouched: no World setter is ever called on a non-leqg world. Spawn, difficulty and game time are per level (PaperLevelOverrides only writes back to level.dat for minecraft:overworld); game rules and weather are per level; time is per level while time.affects-all-worlds is false. The module reads config/paper-global.yml at enable. If that option is true, it never touches world time and uses only Player#setPlayerTime(6000, false) and setPlayerWeather(WeatherType.CLEAR) for players in mini-games, and /leqg diag minijeux warns. On return: resetPlayerTime, resetPlayerWeather, setWorldBorder(null). Sleeping percentage, phantoms and patrols count players per world, so absent players no longer block survival sleep.
- Third-party world loops: squaremap must not render leqg worlds (world-settings default map.enabled false, with explicit true for world, world_nether, world_the_end); Chunky only on survival; any phase-1 code that loops over Bukkit.getWorlds() must filter on the space.

Sources: org.bukkit.WorldCreator, org.bukkit.World, org.bukkit.generator.ChunkGenerator, org.bukkit.GameRules, io.papermc.paper.world.saveddata.PaperLevelOverrides, (dossier temporaire de la session)

### 3. Survival vault: exactly what is saved and how it is restored

Captured at departure, restored on return:
- Identity/meta: UUID, name, session id, time, reason, plugin version, Bukkit.getVersion(), Bukkit.getUnsafe().getDataVersion().
- Position: World#getKey(), getName(), getUID(), x, y, z, yaw, pitch.
- Inventory: PlayerInventory#getStorageContents() (36), getArmorContents() (4), getExtraContents() (off-hand), getHeldItemSlot(); getContents().length kept as a check. Ender chest: getEnderChest().getContents() (27). Item arrays are stored as ItemStack.serializeItemsAsBytes.
- XP: getLevel(), getExp(), getTotalExperience(), getExpCooldown().
- Health and food: getHealth(), getAbsorptionAmount(), getFoodLevel(), getSaturation(), getExhaustion(), getStarvationRate(), getSaturatedRegenRate(), getUnsaturatedRegenRate().
- Attributes: for each Attribute in Registry.ATTRIBUTE with getAttribute(a) != null, getBaseValue() (MAX_HEALTH, SCALE, MOVEMENT_SPEED...). Modifier keys are recorded for diagnostics only.
- Effects: getActivePotionEffects() with type key, duration (INFINITE_DURATION kept), amplifier, ambient, particles, icon, and the getHiddenPotionEffect() chain, recursively.
- Body: get/setRemainingAir with getMaximumAir, getFireTicks, isVisualFire, getFreezeTicks, getFallDistance, getVelocity, getArrowsInBody, getBeeStingersInBody, getNoDamageTicks, getPortalCooldown.
- Abilities: getGameMode, getAllowFlight, isFlying, getFlySpeed, getWalkSpeed, hasFlyingFallDamage.
- Other: getLastDeathLocation (recovery compass); getWardenWarningLevel, getWardenWarningCooldown and getWardenTimeSinceLastWarning; getEnchantmentSeed; isGlowing, isInvisible, isInvulnerable, isSilent, hasGravity, isCollidable; getScoreboardTags.
- Statistics: all 78 UNTYPED statistics via getStatistic. This covers the 22 that never fire the increment event, including PLAY_ONE_MINUTE, TIME_SINCE_REST (phantoms) and TIME_SINCE_DEATH.
- Respawn point: getRespawnLocation() (no load, no validation), for diagnostics only.
Protected instead of stored:
- Respawn point and its forced flag (the flag is not exposed by the API): never allowed to change during a session (see deaths).
- Advancements, recipe book and typed statistics: global, so their events are cancelled.
- Shoulder parrots: released in survival with releaseLeft/RightShoulderEntity() at departure, as vanilla does when jumping. UnsafeValues#serializeEntity would be the exact alternative.
- Cooldowns, per-player time/weather/world border/compass target, scoreboard: reset to defaults.
- Other plugins' PDC: untouched.
Restore order (same tick, once the player is confirmed in the survival world):
1. game mode;
2. attribute base values, and removal of any 'leqg:' modifier;
3. storage, armour, off-hand and held slot (every slot is overwritten, never added to);
4. ender chest;
5. effects;
6. absorption and health, clamped to the current maximum and applied again one tick later (equipment modifiers only apply on the next tick);
7. food;
8. XP (setTotalExperience, setLevel, setExp);
9. air, fire, visual fire, freeze, fall distance, velocity, setArrowsInBody(n, false), stingers, no-damage ticks, portal cooldown;
10. flight and speeds;
11. warden fields, enchantment seed, last death location;
12. untyped statistics (setStatistic writes directly, no event);
13. flags and scoreboard tags;
14. reset of time, weather, border and scoreboard.
A fresh capture is then compared with the vault and every difference is logged.

Sources: org.bukkit.entity.Player, org.bukkit.entity.HumanEntity, org.bukkit.entity.LivingEntity, org.bukkit.entity.Entity, org.bukkit.OfflinePlayer, org.bukkit.inventory.PlayerInventory, org.bukkit.inventory.ItemStack#serializeItemsAsBytes, org.bukkit.potion.PotionEffect, org.bukkit.attribute.AttributeInstance, org.bukkit.Registry, org.bukkit.Statistic

### 4. Vault on disk: format, durability, versions

- Files live outside data.yml and stay readable in safe mode:
  - plugins/LEQG/minijeux/coffres/<uuid>.json: the pending vault, one per player.
  - coffres/secours/<uuid>.json: a second copy, written right after the first.
  - coffres/archives/<uuid>/<date>-<session>.json: restored vaults, kept 30 days and at least the last 5, and never while a player's marker still points to them.
  - coffres/orphelins/<uuid>/...: vaults never applied, kept 90 days; the admin decides.
  - coffres/journal.log: one line per transition.
- JSON through Gson (bundled with Paper, so no new dependency). Header: format (1), session, joueur{uuid, nom}, etat (EN_COURS, RENDU, ORPHELIN or ABANDONNE), cree-le, raison (COMMANDE or ADMIN), versions{plugin, serveur, donnees-mc}, resume (a short French summary for admins), sha256. 'contenu' is the base64 of the canonical payload JSON; item arrays inside it are base64 of serializeItemsAsBytes. Readers accept every format up to the current one and refuse a newer one without ever deleting it. Fixtures for each format go in src/test/resources.
- Write, using the GameState recipe: <uuid>.json.tmp, then FileChannel.force(true), then Files.move with ATOMIC_MOVE and REPLACE_EXISTING (non-atomic fallback); the second copy the same way; then read back, check the checksum and compare the decoded content. Done synchronously on the main thread (a few KB up to about 100 KB, typically 1-20 ms), so nothing can change between capture and clear. The time is reported in /leqg diag perf.
- Read: the primary file, then the second copy if the checksum fails (the bad file is rewritten). Both bad: quarantine, files kept.
- An in-memory ConcurrentHashMap<UUID, header> is loaded at enable; the async spawn event reads it. Before any departure, a free-space check (File#getUsableSpace above 50 MB) and a writable-folder check.

Sources: /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/GameState.java (writeAtomically), org.bukkit.inventory.ItemStack#serializeItemsAsBytes/deserializeItemsFromBytes

### 5. When to write and restore: the transfer sequences

DEPARTURE (/qg minijeux; the admin command uses the same code):
1. Checks:
- the minijeux module is active (not safe mode) and departures are open;
- the player is in the survival space, has no marker and no pending vault;
- the vault store is healthy and the lobby is loaded;
- the player is alive and not sleeping;
- isOnGround(), unless in creative or spectator mode;
- not gliding or riptiding;
- not in a vehicle and carrying no passengers;
- not holding a leash (nearby LivingEntity#isLeashed() with getLeashHolder() equal to the player);
- Player#getEnderPearls() is empty;
- no trident thrown by the player is still moving in his world (added in 2.2.0 after a skeptic run: a thrown trident is out of the inventory, so out of the vault; with Loyalty it keeps homing on its owner even in another world, flies through the survival world towards the lobby's coordinates and freezes in non-ticking chunks; without Loyalty it would land far from him). Checked at the request and again at the end of the warm-up, and for the admin '/leqg minijeux envoyer';
- getFireTicks() is 0 or less;
- no damage in the last 10 s;
- not standing in a portal block.
Each refusal has its own French sentence.
2. 5-second warm-up, cancelled by moving more than 0.5 block, by damage, a world change or a quit.
3. From here, everything happens in the same tick: mark the player 'in transfer'; closeInventory(Reason.PLUGIN) (vanilla puts cursor and crafting-grid items back into the inventory, or drops them in survival only if it is full); clearActiveItem(); remove the fishing hook; release shoulder parrots; abort if the cursor is still not empty.
4. Capture, encode, durable write (plus second copy), read-back check. Any failure aborts with nothing changed.
5. Write the PDC marker leqg:minijeux_session.
6. Clear the survival state: inventory, armour and off-hand, ender chest, effects, XP, fire, freeze, fall, velocity, arrows; full health and food; ADVENTURE; flight off; default speeds.
7. teleportAsync(lobby, PLUGIN) with a one-shot token for the teleport guard. Success: lobby kit (menu compass, 'Retour en survie' bed), scoreboard, time and weather, EspaceChangeEvent(SURVIE to MINIJEUX). Failure: immediate restore in place, marker removed, vault set to ABANDONNE.
No Player#saveData() at departure, on purpose: until the next normal save, the .dat holds the pre-departure state, which matches the world's last save.

RETURN (/qg survie, lobby bed, end of game, admin '/leqg minijeux renvoyer', invariant self-heal, module disable):
1. Mark the player in transfer and leave the game (counts as a forfeit); closeInventory, clearActiveItem, leaveVehicle and eject, remove every getEnderPearls() pearl and the fishing hook.
2. Load the vault of the marker (memory, then primary file, then second copy). Unreadable: quarantine.
3. Clear the mini-games state.
4. teleportAsync(safe(vault location)) with a token; a synchronous teleport from onDisable. safe() keeps the exact spot unless feet or head are now blocked or dangerous (someone built there, lava, fire, powder snow, cactus...); then it searches upward for a two-block gap above a solid block, then the highest block, then the world spawn. This is pure logic.
5. Restore every field, in the order of topic 3.
6. Remove the marker, set leqg:minijeux_rendu=<session>, call Player#saveData() (a synchronous .dat write), archive the vault (RENDU), write the journal, run the check capture.
7. EspaceChangeEvent(MINIJEUX to SURVIE), so the survie module re-attaches its HUD; clear 'in transfer' on the next tick; French confirmation.

JOIN: in the async spawn-location event (configuration phase, reading only the index and cached World objects), if the proposed spawn is in a leqg world and the index has a pending vault, setSpawnLocation(vault location). The player never appears in mini-games, and the survival chunks load before the join. Then PlayerJoinEvent at LOW (after the safe-mode kick at LOWEST) applies the decision function.

STOP or DISABLE: LeqgPlugin.onDisable first returns every mini-games player (try/catch per player), BEFORE sayGoodbye(). Failures keep their marker and are handled at the next join.

STARTUP after a crash: load the index; sort the pending vaults with OfflinePlayer#getPersistentDataContainer(): marker present means restore at join, already restored means archive, never applied means orphan. Then delete arena leftovers and recreate the lobby.

Sources: org.bukkit.entity.Entity#teleportAsync, io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent, org.bukkit.event.inventory.InventoryCloseEvent$Reason, org.bukkit.entity.Player#saveData, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/LeqgPlugin.java (onDisable, sayGoodbye)

### 6. Crash safety and idempotency: one pure decision function

The marker lives in the player's PDC, which is saved in the same atomic .dat file as the live state. So the .dat always says whether that state is a survival state (no marker) or a mini-games state (marker = the session whose vault holds the survival state). The function decide(marker M, last restored R, pending vault session, vault M found and readable, current space) is unit-tested exhaustively:
- M set and vault M found (pending, archived or orphan) and readable: RESTORE(M). It is idempotent because it overwrites slots instead of adding.
- M set and vault missing, or both copies unreadable: QUARANTINE. The player goes to SPECTATOR at the current survival spot (or the survival world spawn) with the inventory untouched; PDC leqg:minijeux_quarantaine is set; console and online admins are alerted; '/leqg coffre <joueur>' resolves it. Nothing is ever deleted.
- No M, and a pending vault whose session equals R: ARCHIVE_ONLY (the crash came after saveData, before archiving).
- No M, and a pending vault whose session is not R: ORPHAN. The departure never reached the .dat (crash before the next save), so the .dat is the survival state the world was saved with. Applying the newer vault would duplicate or lose items against rolled-back chests. The live state is kept, the vault moves to orphelins/, with a log line, a diag line and an admin message; '/leqg coffre <joueur> voir|rendre <session>' lets an admin inspect or apply it. Neither state is lost: this is the 'joins with a pending vault while in survival' case.
- No M, no vault, player in a leqg world: anomaly. Send him to the survival spawn keeping his inventory, and warn (a leak hurts less than a loss).
Crash windows:
- before the marker: the vault is aborted or orphaned;
- after the marker, before the next save: ORPHAN;
- after an autosave or a quit in mini-games: RESTORE;
- during a return, before saveData: RESTORE again;
- between saveData and archiving: ARCHIVE_ONLY.
Invariant checker (PlayerChangedWorldEvent at MONITOR, plus every 20 ticks): a player in a leqg world without a marker follows the anomaly path; a player in survival with a marker and not in transfer gets RESTORE, which self-heals a departure or a return interrupted by an exception (the 'in transfer' flag is always cleared in a finally block).

Sources: org.bukkit.persistence.PersistentDataContainer, org.bukkit.OfflinePlayer#getPersistentDataContainer, org.bukkit.event.player.PlayerChangedWorldEvent

### 7. Blocking every leak, channel by channel

- Inventory, armour, off-hand, cursor, crafting grid: vault plus clear at departure; clear plus a restore that overwrites at return.
- Ender chest (global): vault plus clear; InventoryOpenEvent with InventoryType.ENDER_CHEST and PlayerInteractEvent on Material.ENDER_CHEST are cancelled in leqg worlds. Games that need a personal chest (BedWars) use a virtual inventory (Bukkit.createInventory).
- XP, effects, attributes: vault.
- Vehicles, passengers, leashes, shoulder parrots: departure conditions plus release; at return, leaveVehicle and eject.
- Teleports: a global PlayerTeleportEvent guard at LOWEST and HIGHEST cancels any teleport between the two spaces without a one-shot token (/tp, /execute in ... tp, plugins, ENDER_PEARL, SPECTATE...) and logs it. Teleports inside the mini-games space (lobby and arenas) are free. EntityTeleportEvent and EntityPortalEvent between spaces are cancelled for non-player entities.
- Portals: in leqg worlds, PlayerPortalEvent, EntityPortalEvent, EntityPortalReadyEvent, PlayerTeleportEndGatewayEvent and PortalCreateEvent are cancelled, and ALLOW_ENTERING_NETHER_USING_PORTALS is false.
- Ender pearls: departure is refused while getEnderPearls() is not empty; all pearls are removed at return; any pearl teleport across spaces is cancelled.
- Respawn: PlayerRespawnEvent is redirected for players with a marker. PlayerSetSpawnEvent and PlayerSpawnChangeEvent are cancelled for players with a marker or in leqg worlds. Beds and respawn anchors are not usable there (PlayerBedEnterEvent, PlayerInteractEvent).
- Deaths and graves: see topic 8. Advancements, statistics, recipes: see topic 9.
- Talkie-walkie: vaulted; crafting result cleared in leqg worlds; /radio and /radio donner refuse targets in mini-games; snapshot radioCapable=false there.
- During a transfer: EntityPickupItemEvent, PlayerAttemptPickupItemEvent, PlayerDropItemEvent, InventoryClickEvent, PlayerInteractEvent and EntityDamageEvent are cancelled; there is one transfer at a time per player.
- Commands: anything given by /give, /item or /xp in mini-games is wiped at return. Admin-only commands that copy between dimensions (/clone ... to <dim>, /tp @e, /data modify) bypass the isolation; admins are trusted, and this is documented.
- Hoppers, item frames, chests, dropped items, XP orbs, projectiles: they stay in their own world, and arenas are deleted after each game. The lobby is in adventure mode.
- Scoreboard: the main scoreboard is never touched by mini-games; they use per-game boards.
- Logout mid-game: nothing special at quit (the .dat saves with its marker); restore at the next join; the game counts it as a forfeit. Crash: see topic 6.

Sources: org.bukkit.event.player.PlayerTeleportEvent, org.bukkit.event.entity.EntityPortalEvent, io.papermc.paper.event.entity.EntityPortalReadyEvent, org.bukkit.event.world.PortalCreateEvent, org.bukkit.event.inventory.InventoryOpenEvent, com.destroystokyo.paper.event.player.PlayerSetSpawnEvent, org.bukkit.entity.Player#getEnderPearls

### 8. Deaths in mini-games and GravesX

- Primary: no real deaths. EntityDamageEvent at HIGHEST for a player in a game: if getFinalDamage() is at least getHealth() + getAbsorptionAmount(), or the cause is VOID or WORLD_BORDER, cancel and call partie.eliminate(player, cause, killer) (spectator, or respawn after a delay, depending on the game). In the lobby, damage is cancelled and the void sends the player back to spawn.
- Fallback (/kill, other plugins): PlayerDeathEvent in a leqg world at LOWEST: setKeepInventory(true), getDrops().clear(), setKeepLevel(true), setShouldDropExperience(false), deathMessage(null), setShowDeathMessages(false). PlayerRespawnEvent for a player with a marker: setRespawnLocation(game or lobby point). Verified: a changed location skips the respawn-anchor charge consumption. The missing-bed clear goes through PlayerSetSpawnEvent.Cause.PLAYER_RESPAWN, which the guard cancels. DEATHS is blocked by the statistic guard; TIME_SINCE_DEATH and the last death location come back from the vault.
- GravesX, layer 2: its EntityDeathListener skips a PlayerDeathEvent whose getKeepInventory() is true, unless the player has graves.keepinventory.bypass (default false, so not even ops have it).
- GravesX, layer 3: if GravesX is present, register at runtime (PluginManager#registerEvent with Class.forName on GravesX's class loader) a LOWEST listener on dev.cwhead.GravesX.event.GraveCreateEvent (cancellable through GraveEvent), and cancel it when the entity is in a leqg world. Diag says if the class is missing.
- GravesX, layer 4 (optional config): settings.default.default.world in aa-leqg.yml set to world, world_nether, world_the_end instead of ALL. Not recommended by default: a different level-name would silently disable survival graves. If used, /leqg diag minijeux must cross-check it against Bukkit.getWorlds().

Sources: org.bukkit.event.entity.EntityDamageEvent, org.bukkit.event.entity.PlayerDeathEvent, org.bukkit.event.player.PlayerRespawnEvent, com.ranull.graves.listener.EntityDeathListener (GravesX 2026.4.9.3), dev.cwhead.GravesX.event.GraveCreateEvent, (dossier temporaire de la session) (dossier temporaire de la session)

### 9. Advancements, statistics, recipe book

- PlayerAdvancementCriterionGrantEvent is cancelled for players in a leqg world AND for players in transfer: restoring the inventory would otherwise trigger inventory_changed criteria, and recipe-unlock advancements are criteria too. SHOW_ADVANCEMENT_MESSAGES false as a second layer.
- It is also cancelled (as are statistics and recipe discoveries) while the player carries the mini-games state: a session marker or a quarantine marker, even when he stands in survival. Found by a skeptic run: a player who disconnects in the lobby reappears directly in survival (AsyncPlayerSpawnLocationEvent), and Minecraft runs the inventory_changed criteria over the loaded inventory (the lobby compass, Spleef snowballs) as he enters the world, before PlayerJoinEvent, where the vault decision and the transfer flag happen. Without this, the map recipe (has_compass) or the snow recipes (has_snowball) were unlocked in survival with their toast.
- PlayerStatisticIncrementEvent is cancelled in leqg worlds (kills, deaths, blocks, items, jumps, damage, LEAVE_GAME at quit). The 22 statistics that never fire it are restored at return from the snapshot of all untyped statistics. Leftover risk: after a crash between a return and the next player save, a few minutes of distance and play-time statistics from mini-games can remain, because Player#saveData does not save stats.
- PlayerRecipeDiscoverEvent is cancelled in leqg worlds, during transfers and while the player carries a session or quarantine marker.
- Never add or remove recipes at runtime for mini-games (in Paper 26.3 that reloads online players' advancements from disk); disable crafting per game with PrepareItemCraftEvent and CraftItemEvent instead.

Sources: com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent, org.bukkit.event.player.PlayerStatisticIncrementEvent, org.bukkit.event.player.PlayerRecipeDiscoverEvent, org.bukkit.craftbukkit.event.CraftEventFactory$1, /home/user/serveur-minecraft-leqg/CLAUDE.md (section 6 pitfalls)

### 10. Interaction with LEQG modules and third-party plugins

- Core API for every module: fr.leqg.core.espace.Espaces with of(World) and of(Player) returning SURVIE or MINIJEUX, and isInTransfer(UUID); plus fr.leqg.core.event.EspaceChangeEvent(player, from, to), fired after a completed transfer and after a join-time restore. Modules use this, never world names.
- Survie module (phase 1) contract:
  - it draws its sidebar and Tab text only for SURVIE players;
  - it stops on EspaceChangeEvent towards MINIJEUX and re-attaches (setScoreboard + header/footer) on return;
  - optional: 'En ligne : 6 (dont 2 aux mini-jeux)'.
  The minijeux module owns the Scoreboard of players in mini-games (boards from ScoreboardManager#getNewScoreboard()) and may set its own Tab footer. Module order: core, chat, voice, survie, minijeux.
- Proximity chat: unchanged (per world, 48 blocks), so lobby and arena chatter never reaches survival. '!' stays server-wide on purpose. ChatModule.worldLabel shows 'Mini-jeux' for leqg worlds. Later (v2): a game channel in ChatSnapshot (chat for the whole game, a team prefix, and spectators heard only by spectators).
- Simple Voice Chat:
  - proximity is per world, so survival and mini-games voices never mix;
  - spectator_interaction=false already keeps eliminated players (spectators) from being heard by players still alive;
  - SVC groups are global (friends keep talking across spaces, by choice);
  - optional team voice: groupBuilder().setName('Équipe rouge').setType(Group.Type.ISOLATED).setPersistent(false).build() and VoicechatConnection#setGroup, saving and giving back the previous group, behind the existing VoiceBackend.
- Talkie-walkie: vaulted; VoiceModule.rebuildSnapshot gets radioCapable=false in leqg worlds (one line), so a mini-games player can neither send nor receive, even with radio.inter-dimension on; give commands refuse; crafting is blocked there.
- /ecoute: unchanged and still announced to players; it works across spaces (moderation). Mutes apply everywhere.
- Safe mode:
  - no module starts, so no departures ('/qg' says mini-games are closed for maintenance);
  - the core espace service (store, join restore, guards, '/leqg coffre') is registered before the safe-mode branch and works for ops;
  - non-ops are kicked at LOWEST before any restore and keep their pending vault;
  - the store has its own health state: folder not writable means departures refused; an unreadable vault means quarantine for that player, never a global safe mode.
- Backups: SmartBackup and leqg-sauvegarde.sh already save world/ and plugins/LEQG/ together. The .dat marker and the vault must come from the same backup; ADMIN.md must say so.
- Alternative rejected: a second Paper server behind a proxy would isolate inventories for free, but doubles the Minestrator setup and needs proxy support for voice.

Sources: /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/ChatModule.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/voice/VoiceModule.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/voice/VoiceBackend.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/social/voice/svc/SvcBridge.java, /home/user/serveur-minecraft-leqg/server/pack/leqg-sauvegarde.sh, /home/user/serveur-minecraft-leqg/docs/DEPLOIEMENT-MINESTRATOR.md, de.maxhenkel.voicechat.api.VoicechatServerApi

### 11. Code layout, commands, permissions, config

- Core (always on), package fr.leqg.core.espace:
  - Espace, Espaces;
  - CoffreSurvie: a record of every field, items as byte[];
  - CoffreCodec: pure JSON + base64 + SHA-256;
  - CoffreStore: the files, behind an injectable Disque interface for tests;
  - Decision: the pure decide();
  - RetourSur: the pure safe-spot search;
  - Passage: the sequences, tokens and in-transfer set, plus a PassageHooks interface (no-op by default; the bench test plugin installs one through the ServicesManager);
  - GardeEspaces: the listeners;
  - CoffreCommand: '/leqg coffre <joueur> [liste|voir <session>|rendre <session>|liberer]', works in safe mode; 'voir' opens a read-only GUI.
  Plus fr.leqg.core.event.EspaceChangeEvent. LeqgPlugin creates it before the safe-mode branch and calls passage.returnAll() at the start of onDisable.
- Module fr.leqg.minijeux.MiniJeuxModule (id 'minijeux', last in the list):
  - monde/: LobbyGenerator, Lobby, Arenes, ReglesMonde;
  - jeu/: TypeDeJeu, Partie, Etat, Participant, Equipe, FileAttente, Minuteur, TableauDeJeu, Kit, Regles, MenuJeux, EcouteurJeux;
  - jeux/: one package per game.
- Commands, registered in code: /qg [minijeux|survie|jeux|rejoindre <jeu>|quitter|regarder], aliases /minijeux and /survie. Admin: '/leqg minijeux info|jeux|lancer <jeu> [graine]|arreter <partie|tout>|envoyer <joueur>|renvoyer <joueur|tous>|ouvrir|fermer|lobby regenerer'; add 'minijeux' to MODULE_SUBCOMMANDS and '/qg' to playerCommands. Also '/leqg diag minijeux' and '/leqg debug minijeux'. Permissions: everyone for /qg, leqg.admin for the rest.
- minijeux.yml: French comments, kept up to date by ConfigUpdates like the other files. Keys: ouvert, temps-preparation-secondes (5), combat-secondes (10), annonces in survival (off by default), lobby, and per game: min/max players, durations, map size, kits, themes, loot tables, prices, messages.
- Mini-games wins go into data.yml modules.minijeux; nothing ever flows back to survival.
- pom: consider moving paper.version to 26.3.build.264-stable.

Sources: /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/command/LeqgCommand.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/command/Subcommand.java, /home/user/serveur-minecraft-leqg/plugin/src/main/resources/plugin.yml, /home/user/serveur-minecraft-leqg/plugin/pom.xml

### 12. Mini-games framework

- TypeDeJeu: id; French name and description; min/max players; team size; map generator (a ChunkGenerator plus a layout object with spawns, bounds and special blocks); Regles (pvp, break/place, 'only player-placed blocks', hunger, fall, drops, crafting, allowed items, spectators); kit; a Partie factory.
- Partie state machine (ticks every 5 ticks, injectable clock):
  1. PREPARATION: arena created, chunks preloaded with getChunkAtAsync;
  2. ATTENTE: teleportAsync, players frozen, 10 s countdown;
  3. EN_COURS: the game;
  4. FIN: titles, fireworks (their damage cancelled), 8 s;
  5. NETTOYAGE: back to the lobby, inventories cleared, unloadWorld(false), asynchronous delete.
- Lobby queue per game (pad, menu or /qg rejoindre): 30 s countdown once the minimum is reached, 10 s when full; the arena is created when the countdown starts.
- Participants: EN_VIE, ELIMINE (SPECTATOR inside the arena border, /qg quitter) or PARTI (a quit or /qg survie counts as a forfeit). /qg regarder lets lobby players watch.
- Teams: automatic balance, colours; per-game Scoreboard teams with Team#color, friendly fire off, NAME_TAG_VISIBILITY for hiding games. Sidebar per game: timer, players alive, beds, score.
- Elimination through the damage interception; void and border handled.
- Texts: French, in minijeux.yml and through Msg; plurals with TextUtil; the ActionBars reservations are respected.
- Diag: games running, worlds loaded, leftovers, players per space, invariants, pending/orphan/quarantined vaults, free disk space, Paper time setting, GravesX hook, squaremap, SVC spectator_interaction.

Sources: /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/Diagnostics.java, /home/user/serveur-minecraft-leqg/plugin/src/main/java/fr/leqg/core/Msg.java, org.bukkit.scoreboard.Team$Option

### 13. Build Battle (owner's request)

- Players: 2-8, solo.
- Theme: drawn from a French list in minijeux.yml (château, dragon, fusée, pizza...).
- Map: a grid of 24x24 plots, 24 blocks high, separated by 8 blocks of void with barrier walls.
- Build phase: 5 minutes in CREATIVE, kept inside the plot:
  - BlockPlaceEvent and BlockBreakEvent cancelled outside the plot;
  - PlayerMoveEvent pushes the player back;
  - BlockFromToEvent keeps fluids inside;
  - InventoryCreativeEvent blocks spawn eggs, command and structure blocks, TNT, ender chests and items with unusual data;
  - CreatureSpawnEvent blocks mobs;
  - an item to change the plot floor.
- Vote phase: 20 s on each plot, vote items in the hotbar (Nul, Bof, Bien, Très bien, Superbe, Légendaire), no vote on one's own plot; pure scoring that handles ties; title for the winner; wins statistic.
- To build: plot generator, plot guard, theme list, voting, sidebar (theme, timer), border particles.
- Effort: about 3 agent-days.

Sources: org.bukkit.event.inventory.InventoryCreativeEvent, org.bukkit.event.block.BlockFromToEvent

### 14. BedWars (owner's request)

- Players: 2-8, in 2-4 teams of 1-2.
- Map: 4 team islands (bed, iron/gold generator, shopkeeper spot, team chest), 4 diamond islands, a centre emerald island, void, a height limit and a world border.
- Rules:
  - generators drop items on a timer (World#dropItem with zero speed);
  - shop GUI (Bukkit.createInventory with an InventoryHolder, like RadioMenu): wool, sandstone, end stone, planks, swords, permanent armour, tool tiers, bow and arrows, TNT, fireballs, ender pearls, golden apples, water bucket, ladders;
  - respawn after 5 s (spectator meanwhile) while the team's bed stands; breaking an enemy bed (BlockBreakEvent) ends their respawns;
  - only player-placed blocks can be broken (set of placed positions per arena; EntityExplodeEvent/BlockExplodeEvent filter blockList());
  - void and kills give the victim's resources to the killer;
  - personal ender chest = virtual inventory; team upgrades (sharpness, protection, forge) in a second step.
- Sidebar: teams with bed alive or destroyed, players left, kills.
- Effort: about 4-5 agent-days, plus 1 for upgrades.

Sources: org.bukkit.Bukkit#createInventory, org.bukkit.event.entity.EntityExplodeEvent, org.bukkit.entity.Mannequin

### 15. Recommended extra games for 2-6 friends (with solo options)

1. Spleef (2-6): 3 layers of snow; efficiency shovel; snowballs break snow (ProjectileHitEvent); falling below the bottom eliminates; last one standing wins. A layered-floor generator. About 1 day. Best first game to prove the foundation.
2. TNT Run (2-6): sand/gravel floors over TNT; the block under each player disappears about 0.5 s after it was stepped on (scheduled per player); several layers; 2 double jumps. About 1 day.
3. Block Party / Danse des couleurs (2-8): a floor of coloured squares redrawn each round; a colour is announced (title + hotbar item) with a shrinking timer; all other colours vanish; whoever falls is out; note-block music through playSound. About 1.5 days.
4. Parkour (1-6, solo or race): a generated course with checkpoints (falls go back to the last one, no death), a timer, best times per course of the day (date seed). Unit tests check every jump is possible (at most 1 up, a horizontal gap of 3-4 depending on height). About 2 days.
5. Sky Wars (2-6): one island each with a chest (loot tiers from YAML), a richer centre island, glass cages until the countdown ends, PvP, void, chest refill at mid-game, shrinking border. About 2.5 days.
6. Cache-cache / Hide and Seek (3-8): seekers blinded and frozen for 30-45 s; hiders' nametags hidden (NAME_TAG_VISIBILITY never) and LOCATOR_BAR false; a tagged hider becomes a seeker; 5-minute timer. Map: a generated small town, or later a real village from vanilla generation found with World#locateNearestStructure (costs CPU). About 2.5 days, plus 1 for the village option. Prop hunt (BlockDisplay disguise) later.
Later: Murder Mystery (4-8; murderer, detective, innocents; same maps; spectators heard only by spectators; about 3 days) and Capture the Flag (4-8). Game texts never name a commercial network and maps are original, generated by code.

Sources: org.bukkit.entity.BlockDisplay, org.bukkit.World#locateNearestStructure (docs/dev/SPEC.md section 1)

### 16. Effort estimate and delivery plan

In agent-days (code plus unit tests; bench runs are listed separately):
- core espace service: 5, plus 3 bench;
- worlds (lobby, arenas, cleanup): 2;
- framework: 3-4;
- integration and docs: 2-3;
- so the foundation is about 15-17 with Spleef.
Games: TNT Run 1, Block Party 1.5, Parkour 2, Build Battle 3, BedWars 4-5 (+1), Sky Wars 2.5, Hide and Seek 2.5 (+1). About 33-40 in total; Murder Mystery adds about 3.
Deliveries (each one is just a LEQG.jar update, survival world untouched):
1. 2.1.0: foundation and Spleef, shipped only after bench scenarios B1-B12 all pass;
2. 2.2.0: TNT Run, Block Party, Parkour;
3. 2.3.0: Build Battle;
4. 2.4.0: BedWars;
5. 2.5.0: Sky Wars and Hide and Seek.

Sources: /home/user/serveur-minecraft-leqg/CLAUDE.md (roadmap, version 2.0.0 for phase 1)

### 17. Test plan: unit tests (JUnit 5, no server)

- CoffreCodec: a record with every field set to a non-default value (fractional and negative coordinates, all game modes, health 13.5, infinite and ambient effects with a two-level hidden chain, all 78 statistics, about 30 attributes, every flag, tags, warden, seed, velocity, items as random byte arrays) round-trips equal. encode(decode(x)) equals x byte for byte. One flipped byte gives CHECKSUM, never a crash. A truncated file, an empty file, a file of zeros or invalid JSON give UNREADABLE. Format 99 is refused and kept. A missing optional field gets its default plus a warning. Fixtures of every past format still decode.
- CoffreStore with a fake Disque that can fail at each step (tmp written but not moved, primary moved but second copy missing, primary corrupt, both corrupt, archive done twice, clean-up keeping referenced sessions).
- Decision.decide: the full table (marker, last restored, pending/archived/orphan vault, readable or not, space), including 'pending vault while in survival' giving ORPHAN with both states kept.
- Departure conditions (one French refusal each), RetourSur on fake block grids, the list of untyped statistics including the 22 without an event.
- Framework: Partie transitions with a fake clock (minimum and maximum, quit during the countdown, everyone quits, winner, ties), team balance (5 players into 3+2), queue.
- Generators: Spleef floors solid and spawns on them; BedWars islands separate and beds/generators placed; Parkour jumps all possible; Build Battle plots disjoint and inside the border.
- French plurals of every new message.

Sources: /home/user/serveur-minecraft-leqg/plugin/src/test/java/fr/leqg (existing test style)

### 18. Test plan: bench with bots, RCON and crash injection

Tools: the existing start-test-server.sh, rcon.py and mineflayer bots, plus a test plugin (like monde-testplugin) with three commands:
- /p2test remplir <joueur>: a rich state (enchanted and trimmed armour, shulker and bundle with contents, written book, potions, banner, filled map, head, firework, renamed item with attribute modifiers, damaged elytra, a charged respawn anchor as spawn point, effects, XP);
- /p2test etat <joueur>: a JSON dump through the API, written separately from LEQG's own code;
- a PassageHooks service that calls Runtime.getRuntime().halt(137) at a chosen step (the same as kill -9, but at a precise moment).
The oracles are RCON 'data get entity' compared with ALL keys and only volatile ones excluded (so new 26.x fields show up), plus world/players/stats and advancements JSON after save-all.
Scenarios:
- B1: full round trip; dump and NBT identical, ender chest identical.
- B2: every refusal (falling, elytra, horse, boat, bed, fire, recent damage, pearl in flight, leash, a thrown trident still moving: at the request, at the end of the warm-up and for '/leqg minijeux envoyer'): message shown, nothing changed, no file, the trident comes back.
- B3: leak attempts in mini-games (ender chest block, /item into enderchest by RCON, pickups, crafting a radio, /radio, a pearl followed by /qg survie, cross-space /tp and execute in, a portal if building is allowed): all refused or wiped; back in survival, the dump equals the one taken before leaving (call it A).
- B4: fake death in the void and real death by /kill: no grave (reuse arret-tombes.js counting), inventory kept, respawn in the lobby, survival spawn point and anchor charges unchanged, DEATHS unchanged.
- B5: actions that would grant advancements or stats in mini-games (give diamond, summon then kill a zombie, eat, jump, walk 300 blocks); after return and save-all, the advancements and stats JSON are identical.
- B6: quit mid-game, rejoin: in survival at the departure point, dump equals A; a player who never had a compass quits in the lobby and rejoins: advancements JSON and recipe book unchanged (Spleef: the same with snowballs, S10).
- B7: kill -9 mid-game before any save (orphan, state of the last save, no duplicates when counting player plus nearby chests) and after a save-all (restore).
- B8: halt at each step (after vault write, after marker, after clear, during the async teleport; on return after clear, during teleport, after restore before saveData, after saveData before archive), 10 times each: final state as expected, no duplicates.
- B9: /stop with players in mini-games: all back in survival, no pending vault.
- B10: safe mode with an op who has a pending vault (restored) and a non-op (kicked, vault kept, restored after repair).
- B11: corrupted vault: second copy used; both corrupted: quarantine, then '/leqg coffre rendre'.
- B12: 6 bots leave and come back in the same second while a survival bot walks; /leqg diag perf and a JFR recording (robustesse-jfr.py); 50 arena create/delete cycles: no world or folder left, heap stable.
- B13: chat and voice: lobby proximity not seen in survival, '!' seen everywhere; voice-e2e: a survival voice and the radio not received in mini-games.
- B14: vault fixtures from the previous version.
- B15: --sans-gravesx and --sans-voicechat.
Each game: scripted bot rounds checking the flow and that the arena is cleaned up.

Sources: /home/user/serveur-minecraft-leqg/tools/dev/start-test-server.sh, /home/user/serveur-minecraft-leqg/tools/dev/bot/arret-tombes.js, /home/user/serveur-minecraft-leqg/tools/dev/bot/voice-e2e.js, /home/user/serveur-minecraft-leqg/tools/dev/bot/monde-testplugin/MondeTestPlugin.java, /home/user/serveur-minecraft-leqg/docs/dev/TESTING.md

### 19. Test plan: real client and what only a human can check

- Real 26.3 client (portablemc + Xvfb, Fabric and the SVC mod from the mrpack), screenshots before and after:
  - survie sidebar and Tab hidden and back, game sidebars, titles and countdowns;
  - lobby menu, BedWars shop, Build Battle votes and floor item;
  - item tooltips identical after return;
  - no advancement or recipe toasts in mini-games;
  - locator bar and nametags hidden in Hide and Seek, team colours;
  - voice icon connected in arenas, spectator voice rules;
  - French accents.
- Only by hand:
  - fun and balance, timings;
  - real voice proximity with real microphones (the bench has no sound card);
  - the Minestrator update procedure (replace LEQG.jar and restart);
  - performance on the real MyBox CPU with 6 real players;
  - a real host crash or power loss;
  - the look of the generated maps;
  - the owner approving the French wording.

Sources: /home/user/serveur-minecraft-leqg/docs/dev/TESTING.md (Avec un vrai client Minecraft 26.3)

### 20. Documentation so another session can continue (owner's explicit request)

The owner asked that everything be documented so a new session can pick up. This design must go into the repository before any code:
- docs/dev/MINIJEUX.md in French: this whole design, the verified API list, file layout, the decision table, the transfer sequences, the bench scenarios;
- a new SPEC.md section 'Module MINIJEUX et noyau espace';
- TESTING.md: the B1-B15 scenarios and the test plugin;
- CLAUDE.md section 2, Phase 2: a link to MINIJEUX.md, the planned deliveries, the javap facts and how to re-extract the jars, and a Journal line;
- ADMIN.md and GUIDE-JOUEUR.md once 2.1.0 ships (commands, what happens after a crash, restore backups as one piece).
This subagent did not write any file, as its task required.

Sources: /home/user/serveur-minecraft-leqg/CLAUDE.md, /home/user/serveur-minecraft-leqg/docs/dev/SPEC.md, /home/user/serveur-minecraft-leqg/docs/dev/TESTING.md

## Risks

- Player state not covered by the vault. 26.x keeps adding per-player data (new cooldowns, riding, waypoints...). Mitigation: bench diff of ALL 'data get entity' keys, so any new field shows up as a difference.
- Item round trip across future Minecraft or Paper updates depends on serializeItemsAsBytes keeping DataVersion and running DataFixer. Keep vault fixtures and re-test after each update; a newer vault format must never be read by an older plugin.
- Server internals were read in the build 263 server jar (API checked on 264). Confirm on 264: the respawn-anchor and missing-bed paths, the async spawn-location event, plugin worlds not loading by themselves at startup, and createWorld cost on the real host.
- Player#saveData() ignores write errors (Paper only logs them). That is why archived vaults are kept 30 days and looked up by marker; a full disk can still delay recovery until an admin acts.
- After a crash before the next autosave following a departure, the vault becomes an orphan and the player rolls back to the last save, like everyone else. This is correct, but the admin must understand '/leqg coffre ... voir|rendre'.
- Paper setting time.affects-all-worlds=true would make mini-games time changes hit survival. Mitigation: detect it, fall back to per-player time, warn in diag, and document it.
- GravesX layers: the GraveCreateEvent class name may change with another GravesX version (fallback to keepInventory, flagged in diag). A wrong world whitelist would disable survival graves, so the config whitelist is not used by default.
- Other plugins and admin commands can bypass the isolation: cross-dimension /clone, /tp @e, /data modify, offline inventory editors editing a .dat while a vault is pending, or a future EssentialsX with /back and /home (cross-space teleports are cancelled, but direct inventory edits are not). Document that admins are trusted.
- squaremap renders every world by default: without its config the mini-games worlds appear on the web map and use CPU. Phase 1 must ship world-settings with default map disabled and explicit true for world, world_nether and world_the_end.
- Phase-1 code that loops over Bukkit.getWorlds(), or that sets the scoreboard for every player, would fight the mini-games HUD or rules. It needs the Espaces contract and minijeux enabled last.
- Performance on the MyBox: createWorld and unloadWorld each cost tens of milliseconds on the main thread, arena chunk generation uses CPU, and the vault fsync plus saveData happen on the main thread. Measure with /leqg diag perf and JFR, keep arenas small, create them during the queue countdown.
- LEQG failing to load entirely, for example a corrupt jar: players who were in mini-games would join in a mini-games state and could play survival with it. Fix LEQG before letting them in.
- Backups: restoring world/ without plugins/LEQG/ from the same moment breaks the marker-vault pair (SmartBackup and leqg-sauvegarde.sh do both). Must be stated in ADMIN.md.
- Attribute modifiers added by an admin with /attribute inside mini-games persist after return (only 'leqg:' modifiers are removed). The forced flag of the respawn point is not exposed by the API, so the design never changes the respawn point instead of restoring it.
- Leftover statistics: after a crash between a return and the next player save, a few minutes of play-time and distance stats can stay counted. Typed stats and advancements are fully protected.
- Mineflayer bots run protocol 1.20.4 through ViaBackwards and cannot see 26.x items, GUIs or the scoreboard. Exactness checks must use RCON NBT dumps and the real client.
- Scope: BedWars, Build Battle and Sky Wars are large; generated maps may feel plain. Deliver step by step, get the owner's feedback, and add admin-built template maps later (copies must drop data/paper/metadata.dat).
- Creative mode in Build Battle lets the client create arbitrary items. They are wiped at exit and the arena is deleted, but they need filtering (InventoryCreativeEvent) to avoid griefing in the game.
