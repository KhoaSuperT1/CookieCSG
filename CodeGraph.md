# CookieCSG — CodeGraph & Architecture Reference

> **Version:** `1.6` | **Snapshot Date:** `2026-12`  
> **Platform:** Paper API `1.21.4-R0.1-SNAPSHOT` (Runtime: Paper `1.21.4–26.4`) | **Language:** Java `21` | **Test Framework:** JUnit Jupiter `5.11.4`  
> **Scope:** Original Paper tactical weapon, animation, recoil, ADS, melee combat, visual FX, sprint lifecycle, shader signaling, and in-game GUI editor codebase (`com.cookie.csg`).

---

## 1. Overview & Package Metrics

All metrics below are verified directly against the Java sources under `src/main/java/com/cookie/csg/` and `src/test/java/com/cookie/csg/`.

| Package | Classes / Files | Lines | Public Constructors | Public Methods | Key Responsibilities |
| :--- | :---: | :---: | :---: | :---: | :--- |
| `com.cookie.csg` | 1 | 319 | 0 | 41 | Plugin bootstrap, config/visuals/shader lifecycle, manager/engine wiring, re-entrant damage guard |
| `com.cookie.csg.command` | 1 | 309 | 1 | 2 | `/csg` command routing (`gui`, `editor`, `create`, `edit`, `give`, `list`, `reload`, `shader`) & tab completion |
| `com.cookie.csg.compat` | 1 | 503 | 0 | 5 | Zero-NMS reflection layer for DataComponents, `custom_model_data`, relative camera recoil, and slot visual packets |
| `com.cookie.csg.listener` | 1 | 626 | 1 | 15 | Input handling, auto-fire & burst scheduling, double-sneak fire-mode cycling, sprint toggle, death/respawn/world-change cleanup |
| `com.cookie.csg.manager` | 1 | 1,030 | 3 | 20 | YAML weapon loading/saving (`default`/`model`), alias resolution, bundled default extraction, `ItemModel` + `CustomModelData` dispatch |
| `com.cookie.csg.engine` | 8 | 3,609 | 6 | 174 | 20 TPS animation engine, sprint state, ADS zoom/FOV ramp, raycast ballistics/spray/recovery, bullet tracers/holes, shader signaling, melee combos |
| `com.cookie.csg.gui` | 7 | 1,481 | 7 | 25 | Paginated chest-UI weapon manager, quick-import hopper, mode/ItemModel toggles, animation/stats/ADS editors |
| `com.cookie.csg.model` | 9 | 1,479 | 12 | 193 | Weapon data models (`WeaponDefinition`, `WeaponMode`, `WeaponAnimation`, `WeaponStats`, `WeaponAds`, `WeaponRecoil`, `WeaponAudio` + `SoundCue`, enums) |
| **Total Main Source** | **29** | **9,356** | **30** | **475** | **505 top-level public callables** (plus nested types `MeleeAttackType`, `BulletHoleEntry`, `ShaderSignal.Mode`, `SoundCue`) |
| `src/test/java` (`com.cookie.csg.*`) | **8** | **7,183** | — | **103 `@Test`** | Unit tests, YAML round-trips, smoothness/shader/FX/sprint suites, and 20 TPS Paper proxy combat/animation simulator |

---

## 2. Architecture & Package Dependency Graph

```mermaid
flowchart TD
    Plugin["CookieCSGPlugin (JavaPlugin Entrypoint)"]

    subgraph CommandLayer["command"]
        Cmd["CSGCommand (/csg executor and TabCompleter)"]
    end

    subgraph ListenerLayer["listener"]
        Listener["WeaponInteractionListener (Interact, Sneak, Swap, Drop, Held, Damage)"]
    end

    subgraph ManagerLayer["manager"]
        WM["WeaponManager (YAML Registry, PDC, ItemModel and CMD Sync)"]
    end

    subgraph CompatLayer["compat"]
        Compat["VersionCompat (Reflection, 0 NMS Imports)"]
    end

    subgraph EngineLayer["engine"]
        Anim["AnimationEngine (20 TPS Frame Sequencer, Sprint, MeleeAttackType)"]
        State["PlayerWeaponState (Per-Player Clips, FireMode, Recoil Accum, actionToken)"]
        WState["WeaponState (7-State Lifecycle Enum incl. SPRINTING)"]
        Shader["ShaderSignal (RGB Mode/Time/Strength + MC 26.3+ Gate)"]
        Ads["AdsManager (Hold/Toggle ADS, Stepped FOV Ramp, Speed Attribute)"]
        Recoil["RaycastRecoilEngine (Orthonormal Spread, Spray, Kick/Recovery)"]
        BulletFX["BulletVisualManager (3D Tracers & 28/client FIFO Bullet Holes)"]
        Melee["MeleeEngine (Slash Combo, Backstab Dot, Axe Shield Break)"]
    end

    subgraph GuiLayer["gui"]
        GuiMgr["GuiManager (Menu Navigation Coordinator)"]
        GuiList["GuiListener (Click and Drag Guard)"]
        MainM["MainMenu (Paginated Weapon Browser)"]
        EditM["WeaponEditorMenu (Mode, Type, ItemModel Toggle, Quick Import, Save)"]
        FrameM["AnimationFramesMenu (ModelData and Frame Lists)"]
        StatM["StatsEditorMenu (Damage, FireRate, Clip, Range)"]
        AdsM["AdsEditorMenu (Zoom, Scope HUD, Spread/Recoil)"]
    end

    subgraph ModelLayer["model"]
        WDef["WeaponDefinition (Aggregate Root)"]
        WMode["WeaponMode (DEFAULT, MODEL)"]
        WAnim["WeaponAnimation (Frames incl. Run/Sprint, Single-Item-Model, Key Resolver)"]
        WStat["WeaponStats (Combat Stats and FireMode Rules)"]
        WAds["WeaponAds (Zoom and ADS Multipliers)"]
        WRec["WeaponRecoil (Vertical, Horizontal, Spread)"]
        WAud["WeaponAudio (Sound Keys, Reload Ticks & Multi-Cue SoundCue Lists)"]
        WType["WeaponType (RIFLE, PISTOL, SNIPER, SHOTGUN, SMG, KNIFE, AXE)"]
        FMode["FireMode (SINGLE, SEMI_AUTO, AUTO)"]
    end

    Plugin --> Cmd
    Plugin --> Listener
    Plugin --> WM
    Plugin --> Anim
    Plugin --> Ads
    Plugin --> Recoil
    Plugin --> BulletFX
    Plugin --> Melee
    Plugin --> GuiMgr
    Plugin --> GuiList

    Cmd --> WM
    Cmd --> GuiMgr
    Cmd --> Anim

    Listener --> WM
    Listener --> Anim
    Listener --> Ads
    Listener --> Recoil
    Listener --> BulletFX
    Listener --> Melee
    Listener --> State

    Anim --> Ads
    Anim --> Shader
    Anim --> State
    Anim --> WState
    Anim --> WM
    Anim --> Compat
    Ads --> Anim
    Ads --> State
    Ads --> WM
    Recoil --> Anim
    Recoil --> BulletFX
    Recoil --> State
    Recoil --> WM
    Recoil --> Compat
    BulletFX --> Compat
    Melee --> Anim
    Melee --> State
    Melee --> WM

    GuiMgr --> MainM
    GuiMgr --> EditM
    GuiMgr --> FrameM
    GuiMgr --> StatM
    GuiMgr --> AdsM
    GuiList --> MainM
    GuiList --> EditM
    GuiList --> FrameM
    GuiList --> StatM
    GuiList --> AdsM
    MainM --> WM
    MainM --> GuiMgr
    MainM --> Anim
    EditM --> WM
    EditM --> GuiMgr
    FrameM --> GuiMgr
    StatM --> GuiMgr
    AdsM --> GuiMgr

    WM --> WDef
    WM --> Compat
    WDef --> WMode
    WDef --> WAnim
    WDef --> WStat
    WDef --> WAds
    WDef --> WRec
    WDef --> WAud
    WDef --> WType
    WStat --> FMode
    State --> FMode
```

---

## 3. Weapon State Machine & Action-Token Cancellation

`WeaponState` defines 7 runtime states (`IDLE`, `DRAWING`, `AIMING_ADS`, `FIRING`, `INSPECTING`, `RELOADING`, `SPRINTING`). Melee combos (`AnimationEngine.MeleeAttackType`: `SLASH_1`, `SLASH_2`, `HEAVY`) run inside `FIRING`.

Every cancellable transition calls `PlayerWeaponState.interrupt()`, which atomically increments `actionToken`, cancels `activeTask` and all queued `pendingTasks`, resets `currentFrameIndex = 0`, and resolves back to `AIMING_ADS` when `isAiming` is true or `IDLE` otherwise. Any Bukkit scheduler tick observing `state.getActionToken() != token` or a mismatched `WeaponState` exits immediately without mutating visuals or ammo.

```mermaid
stateDiagram-v2
    [*] --> DRAWING : Hotbar switch to weapon (startDeploy)
    DRAWING --> IDLE : Deploy ticks complete
    DRAWING --> SPRINTING : Deploy completes while sprinting

    IDLE --> SPRINTING : PlayerToggleSprintEvent (startSprint)
    SPRINTING --> IDLE : Stop sprint (run-end-frames)
    SPRINTING --> FIRING : Instant combat interrupt on fire/slash
    SPRINTING --> AIMING_ADS : Instant combat interrupt on ADS

    IDLE --> INSPECTING : Swap hand key F (startInspect)
    AIMING_ADS --> INSPECTING : Swap hand key F (clears ADS silently)
    INSPECTING --> IDLE : Inspect frames finish or second press F
    INSPECTING --> FIRING : Left-click fire/slash (interrupt increments actionToken)
    INSPECTING --> AIMING_ADS : Right-click ADS (interrupt increments actionToken)

    IDLE --> AIMING_ADS : ADS enter (AdsManager.setAiming true)
    AIMING_ADS --> IDLE : ADS exit or hold timeout (AdsManager.setAiming false)

    IDLE --> FIRING : Gun hipfire or Melee SLASH_1 / SLASH_2 / HEAVY
    AIMING_ADS --> FIRING : Gun ADS fire (ads-fire-frames)
    FIRING --> IDLE : Fire or melee frames finish when not aiming
    FIRING --> AIMING_ADS : ADS fire frames finish while isAiming is true

    IDLE --> RELOADING : Sneak + F or empty clip fire
    AIMING_ADS --> RELOADING : Sneak + F or empty clip (clears ADS silently)
    INSPECTING --> RELOADING : Sneak + F (interrupt increments actionToken)
    RELOADING --> FIRING : Shotgun loop reload fire interrupt (canInterruptReloadForFire)
    RELOADING --> IDLE : Linear, tactical, or shell-loop reload completes

    IDLE --> [*] : Hotbar switch away, drop, or quit
    AIMING_ADS --> [*] : Cleanup restores walk speed and removes Slowness
    INSPECTING --> [*] : Cancel active and pending tasks via actionToken
    RELOADING --> [*] : Cancel reload frame and audio tasks via actionToken
```

---

## 4. Runtime Combat & Animation Pipeline

```mermaid
sequenceDiagram
    autonumber
    actor Player
    participant Listener as WeaponInteractionListener
    participant Ads as AdsManager
    participant Recoil as RaycastRecoilEngine
    participant Melee as MeleeEngine
    participant Anim as AnimationEngine
    participant State as PlayerWeaponState
    participant WM as WeaponManager

    alt Hotbar Equip
        Player->>Listener: PlayerItemHeldEvent
        Listener->>Ads: cleanup(player)
        Listener->>Anim: startDeploy(player, weapon, newItem)
        Anim->>State: interrupt() increments actionToken and sets DRAWING
        Anim->>WM: applyWeaponVisual(item, weapon, deployFrame)
        WM-->>Player: Updates ItemModel (cookie_csg:...) and CustomModelData
    else Gun ADS + Raycast Fire
        Player->>Listener: Right-Click Interact
        Listener->>Ads: handleHoldAdsPulse or toggleAds
        Ads->>Ads: applyZoomEffects (Attribute.MOVEMENT_SPEED and WalkSpeed)
        Ads->>Anim: playAdsTransition(player, weapon, true)
        Anim->>State: Sets AIMING_ADS and schedules ads-in-frames
        Player->>Listener: Left-Click Interact
        Listener->>Recoil: executeFire(player, weapon, isAds, fireMode, scheduled)
        Recoil->>State: Checks cadence, consumes clip ammo, updates spray count
        Recoil->>Player: World rayTrace pellets, headshot check, applyWeaponDamage
        Recoil->>Player: Relative ClientboundPlayerPositionPacket or setRotation
        Recoil->>Anim: playFireAnimation(player, weapon, isAds, scheduledShot)
        Anim->>WM: applyWeaponVisual per tick then restoreCurrentBaseModel
    else Melee Combo / Heavy Attack
        Player->>Listener: Left-Click or Right-Click with KNIFE/AXE
        Listener->>Melee: executeSlash / executeStab / executeAxeCleave
        Melee->>State: Updates 1800ms combo step (SLASH_1 / SLASH_2 / HEAVY)
        Melee->>Player: Cone sweep, dot >= 0.5 backstab, or shield cooldown 100t
        Melee->>Anim: playMeleeAnimation(player, weapon, attackType)
        Anim->>WM: applyWeaponVisual through slash/heavy frames
    end
```

---

## 5. Complete Class & Responsibility Index

### 5.1 Core Plugin (`com.cookie.csg`)

| Class | Lines | Ctors / Methods | Key Symbols & Verified Responsibilities |
| :--- | :---: | :---: | :--- |
| `CookieCSGPlugin` | 319 | `0 / 41` | `onEnable`, `onDisable`, `reloadPluginConfig`, `applyWeaponDamage`, `isApplyingWeaponDamage`, `isShaderEnabledFor`, `isPacketVisualsEnabled`, `isRecoilSmoothingEnabled`, `isAdsFovRampEnabled`, `isBulletHolesEnabled`, `getMaxBulletHolesPerClient`, `isBulletTracersEnabled`. Loads `gun-controls` (`right-click-fire: true`, `hold-to-ads: false`), `smoothness`, `shader`, and `visuals`; initializes `WeaponManager`, `AdsManager`, `RaycastRecoilEngine`, `MeleeEngine`, `AnimationEngine`, `BulletVisualManager`, and `GuiManager`. |

### 5.2 Command, Compatibility & Listener (`com.cookie.csg.command`, `com.cookie.csg.compat`, `com.cookie.csg.listener`)

| Class | Lines | Ctors / Methods | Key Symbols & Verified Responsibilities |
| :--- | :---: | :---: | :--- |
| `CSGCommand` | 309 | `1 / 2` | `onCommand`, `onTabComplete`. Implements `/csg` subcommands (`editor`/`gui`, `create <id> [type] [default\|model]`, `edit <id>`, `give <player> <id>`, `list`, `reload`, `shader <on\|off\|status>`), syncs held weapon state on `/csg give`, and provides tab completions. |
| `VersionCompat` | 503 | `0 / 5` | Zero compile-time NMS imports; reflection-based DataComponent / `custom_model_data` tint & float updates (`applyDataComponentVisual`), relative camera recoil packet dispatch (`RECOIL_TELEPORT_ID`), and hotbar slot visual packet dispatch (`sendSlotVisualPacket`) with safe Bukkit fallback. |
| `WeaponInteractionListener` | 626 | `1 / 15` | `onPlayerInteract`, `onInteractEntity`, `onToggleSneak`, `onToggleSprint`, `onSwapHand`, `onDropItem`, `onItemHeldChange`, `onPlayerJoin`, `onPlayerQuit`, `onWorldChange`, `onPlayerDeath`, `onPlayerRespawn`, `onEntityPickupItem`, `onInventoryClick`, `onEntityDamage`. Drives right-click full-auto fire, semi-auto burst tasks, toggle ADS hold-repeat latch, sprint animation entry/exit, holstered slot priming, and full cleanup on quit/death/world change. |

### 5.3 Registry & Persistence (`com.cookie.csg.manager`)

| Class | Lines | Ctors / Methods | Key Symbols & Verified Responsibilities |
| :--- | :---: | :---: | :--- |
| `WeaponManager` | 1,030 | `3 / 20` | `loadWeapons`, `saveWeapon`, `createDefaultWeapons`, `buildItemStack`, `buildVisualFrameCopy`, `resolveItemModel`, `resolveItemModelKey`, `applyWeaponVisual`, `resolveSoundKey`, `isWeapon`, `getWeaponId`, `getWeapon`, `createWeapon`, `deleteWeapon`. Handles `mode: default` / `mode: model`, `single-item-model` dispatch, bundled `Default` extraction, alias resolution, and PDC / `ATTACK_SPEED` / `BLOCK_BREAK_SPEED` setup. |

### 5.4 Simulation & Combat Engines (`com.cookie.csg.engine`)

| Class | Lines | Ctors / Methods | Key Symbols & Verified Responsibilities |
| :--- | :---: | :---: | :--- |
| `AnimationEngine` | 1,221 | `1 / 38` | `MeleeAttackType` (`SLASH_1`, `SLASH_2`, `HEAVY`), `startDeploy`, `primeHolsteredSlot`, `primeUnselectedHotbarWeapons`, `startSprint`, `stopSprint`, `startInspect`, `playAdsTransition`, `playFireAnimation`, `playReloadAnimation`, `sendVisualFrame`, `refreshShaderVisual`, `computeAdsStartIndex`, `computeNextFireStartIndex`. Drives 20 TPS packet-smoothed frames, sprint start/loop/end transitions, multi-cue `SoundCue` audio playback, and instant combat interrupts. |
| `PlayerWeaponState` | 591 | `1 / 85` | `interrupt`, `getActionToken`, `getAmmoInClip`, `getFireMode`, `cycleFireMode`, `cancelAutoFire`, `cancelBurstFire`, `cancelAdsHold`, `addRecoilAccum`, `resetRecoilAccum`, `addRecoilRecoveryTask`, `cancelRecoilRecovery`, `getLastAdsInputMs`. Tracks per-weapon clips, tasks, spray state, recoil accumulator/recovery tasks, and ADS input latch. |
| `AdsManager` | 548 | `1 / 17` | `toggleAds`, `handleHoldAdsPulse`, `setAiming`, `clearAimingSilently`, `computeAdsRampTicks`, `computeStepWalkSpeed`, `computeWalkSpeedForFov`, `applyZoomEffects`, `removeZoomEffects`, `cleanup`, `cleanupAll`. Supports stepped 3–4 tick smoothstep FOV ramping with mid-ADS reversal continuity and `Attribute.MOVEMENT_SPEED` compensation. |
| `RaycastRecoilEngine` | 475 | `1 / 11` | `TRACER_STEP_BLOCKS = 3.2`, `MAX_TRACER_RANGE = 160.0`, `MAX_SHOTGUN_TRACER_RAYS = 3`, `KICK_WEIGHTS = {0.62, 0.28, 0.10}`, `RECOVERY_WEIGHTS = {0.35, 0.30, 0.20, 0.15}`, `RECOVERY_RATIO = 0.55`, `executeFire`, `buildOrthonormalBasis`, `sampleConeDirection`, `applyFirstShotAccuracy`, `computeSprayPatternOffset`, `computeRecoilSchedule`, `computeRecoverySchedule`, `computeTracerStep`, `computeTracerRayCount`. |
| `BulletVisualManager` | 457 | `1 / 13` | `DEFAULT_MAX_HOLES_PER_CLIENT = 28`, `MAX_SERVER_BULLET_HOLES = 512`, `HOLE_VIEW_DISTANCE = 48.0`, `pushWithFifoCap`, `registerHoleForViewer`, `spawnBulletHole`, `spawnBulletTracer`, `spawnFallbackTracer`, `cleanupPlayer`, `cleanupAll`. Spawns `ItemDisplay` bullet tracers (`fx_bullet_tracer`) and per-client FIFO-capped wall bullet holes (`fx_bullet_hole`) with long-range particle fallback. |
| `MeleeEngine` | 190 | `1 / 3` | `MIN_MELEE_COOLDOWN_MS = 150L`, `MELEE_COMBO_WINDOW_MS = 1800L`, `executeSlash`, `executeStab`, `executeAxeCleave`. Executes cone slashes, backstabs (`dot >= 0.5`), and shield-disabling (`100` ticks) axe cleaves. |
| `ShaderSignal` | 116 | `0 / 7` | `Mode` (`IDLE=0xE0`, `FIRE=0xE1`, `ADS_IN=0xE2`, `ADS_OUT=0xE3`, `DEPLOY=0xE4`, `SPRINT=0xE5`), `encode`, `decodeMode`, `decodePhaseTick`, `decodeStrength`, `isMagicColor`, `supportsCoreShaderVersion` (MC `1.21.4–26.2`; vanilla passthrough on `26.3+`). |
| `WeaponState` | 11 | `0 / 0` | Enum with 7 lifecycle states: `IDLE`, `DRAWING`, `AIMING_ADS`, `FIRING`, `INSPECTING`, `RELOADING`, `SPRINTING`. |

### 5.5 In-Game GUI Editors (`com.cookie.csg.gui`)

| Class | Lines | Ctors / Methods | Key Symbols & Verified Responsibilities |
| :--- | :---: | :---: | :--- |
| `GuiManager` | 47 | `1 / 7` | `openMainMenu`, `openWeaponEditor`, `openAnimationFramesMenu`, `openFramesEditor`, `openStatsEditor`, `openAdsEditor`. |
| `GuiListener` | 108 | `1 / 2` | `onInventoryClick`, `onInventoryDrag`. Cancels unauthorized clicks/drags across all 5 menus while allowing slot `8` quick-import drags. |
| `MainMenu` | 193 | `1 / 2` | `handleClick`, `getInventory`. 54-slot paginated browser (`45` weapons/page), weapon creation, test item grant, editor launch. |
| `WeaponEditorMenu` | 315 | `1 / 5` | `render`, `handleQuickImport`, `handleQuickImportDrag`, `handleClick`, `getInventory`. Includes `DEFAULT`/`MODEL` toggle (`slot 20`) and `cookie_csg`/`none` ItemModel dispatch toggle (`slot 31`). |
| `AnimationFramesMenu` | 241 | `1 / 3` | `render`, `handleClick`, `getInventory`. Interactive editor for base CMDs, frame lists, and tick rates with cursor-item CMD capture. |
| `StatsEditorMenu` | 400 | `1 / 3` | `render`, `handleClick`, `getInventory`. Adjusts `damage`, `headshotMultiplier`, `fireRateTicks`, `clipSize`, `maxAmmo`, `reloadTicks`, and `range`. |
| `AdsEditorMenu` | 177 | `1 / 3` | `render`, `handleClick`, `getInventory`. Toggles ADS `enabled` and `scopeOverlay`, and tunes `zoomLevel`, `spreadMultiplier`, and `recoilMultiplier`. |

### 5.6 Data Models (`com.cookie.csg.model`)

| Class | Lines | Ctors / Methods | Key Symbols & Verified Responsibilities |
| :--- | :---: | :---: | :--- |
| `WeaponAnimation` | 608 | `2 / 74` | Holds base CMDs, frame lists (including `runStartFrames`, `runFrames`, `runEndFrames`, `runTickRate`), `singleItemModel`, `frameModels` overrides, and cached `resolveModelKey`. |
| `WeaponStats` | 221 | `2 / 34` | Stores combat stats, `reloadTacticalTicks`, `fireModes`, `defaultFireMode`, `burstCount`, and mode resolvers. |
| `WeaponAudio` | 303 | `2 / 36` | Stores sound keys, `reloadClipOutTick`, `reloadClipInTick`, `reloadBoltTick`, and nested `SoundCue` lists (`deploySounds`, `inspectSounds`, `reloadSounds`, `reloadTacticalSounds`). |
| `WeaponDefinition` | 135 | `2 / 24` | Root weapon aggregate combining `id`, `displayName`, `WeaponMode`, `WeaponType`, `material`, and sub-configs. |
| `WeaponMode` | 30 | `0 / 2` | Enum (`DEFAULT`, `MODEL`) distinguishing pure vanilla zoom weapons from 3D animated weapons. |
| `WeaponAds` | 66 | `2 / 10` | Stores `enabled`, `zoomLevel`, `spreadMultiplier`, `recoilMultiplier`, and `scopeOverlay`. |
| `WeaponRecoil` | 55 | `2 / 8` | Stores `vertical`, `horizontal`, `spread`, and `sprintSpreadMultiplier`. |
| `FireMode` | 32 | `0 / 2` | Enum (`SINGLE`, `SEMI_AUTO`, `AUTO`) with `getDisplayName` and normalizing `fromString`. |
| `WeaponType` | 29 | `0 / 3` | Enum (`RIFLE`, `PISTOL`, `SNIPER`, `SHOTGUN`, `SMG`, `KNIFE`, `AXE`) with `isMelee`, `isGun`, and `getDefaultDamage`. |

### 5.7 JUnit 5 Test Suites (`src/test/java/com/cookie/csg/`)

| Test Suite | Lines | `@Test` Count | Verified Coverage |
| :--- | :---: | :---: | :--- |
| `AnimationSimulatorTest` | 3,796 | 52 | Paper proxy harness + deterministic 20 TPS `FakeScheduler` verifying deploy, inspect, second-`F` cancel, zero-flash interrupt, hold/toggle ADS & latch, burst fire, right-click full-auto, linear/tactical/shell-loop reload, multi-cue audio, melee combos, swing suppression, and GUI clicks. |
| `Stage2SmoothnessTest` | 991 | 8 | Packet visual frame updates, recoil smoothing schedules, stepped ADS FOV ramp, mid-ADS reversal, auto-fire cycling, and death/respawn cleanup. |
| `Stage3ShaderTest` | 831 | 6 | `ShaderSignal` RGB encoding/decoding, MC `1.21.4–26.2` vs `26.3+` version gate, `/csg shader` command toggle, and Iris/OptiFine/vanilla fallback. |
| `Stage4CombatFxSprintTest` | 520 | 6 | Per-client `28` FIFO bullet hole eviction & cleanup, orthonormal cone spread, first-shot accuracy, deterministic spray pattern, auto-fire recovery cancellation, holstered deploy priming, sprint lifecycle/interrupt, and sprint YAML round-trip. |
| `WeaponManagerTest` | 718 | 14 | Default weapon generation, `mode: default`/`model` YAML round-trips, `single-item-model`, neutralized YAML ignore, alias resolution, and bundled pack checks. |
| `EngineCombatTest` | 156 | 8 | `WeaponState` enum coverage, `PlayerWeaponState` interrupt lifecycle, backstab geometry, headshot math, spread multipliers, monotonic ADS zoom FOV reduction, pitch clamping, and fire-mode invariants. |
| `WeaponModelTest` | 127 | 6 | Unit assertions for `WeaponAnimation`, `WeaponStats`, `WeaponAds`, `WeaponRecoil`, `WeaponAudio`, and `WeaponDefinition`. |
| `WeaponTypeTest` | 44 | 3 | Melee vs gun classification and default damage values across all 7 `WeaponType` constants. |
