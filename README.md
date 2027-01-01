# CookieCSG

[![Version 1.4](https://img.shields.io/badge/Version-1.4-0E8A16.svg)](pom.xml)
[![Java 21](https://img.shields.io/badge/Java-21-orange.svg)](https://adoptium.net/)
[![Paper 1.21.4-26.4](https://img.shields.io/badge/Paper-1.21.4--26.4-blue.svg)](https://papermc.io/)
[![Maven Build](https://img.shields.io/badge/Build-Maven%203.9%2B-C71A36.svg)](pom.xml)
[![JUnit 5](https://img.shields.io/badge/Tests-JUnit%205%20%7C%20103%20Tests-25A162.svg)](src/test/java/com/cookie/csg/)

**CookieCSG** (`CookieCSG-1.4.jar`) is a Paper `1.21.4–26.4` Java tactical weapon plugin supporting both **lightweight vanilla no-model gameplay (`mode: default`)** and a **premium 20 TPS 3D frame-animation engine (`mode: model`)**, complete with reflection-based cross-version compatibility (`VersionCompat`), toggleable Core Shader RGB signaling with instant fallback (`/csg shader`), packet-smoothed visuals/recoil/ADS FOV ramping, 3D bullet tracers & per-client capped wall bullet holes (`BulletVisualManager`), sprint animations, first-shot accuracy & deterministic spray patterns, synced multi-cue audio, bundled Vanilla LOD starter weapons (`p1911` & `bayonet`), and an in-game chest GUI editor.

---

## Key Features

- **Dual Weapon Modes (`mode: default` vs `mode: model`):**
  - **`mode: default` (Vanilla / Simple Mode):** Pure combat weapon without `inspect`, without 3D frame animations, and without an `animation:` section in YAML. Right-click aiming uses pure FOV optical zoom (`AdsManager`), while shooting, recoil, reload timers, melee combos, and sounds work out of the box with zero custom resource pack required.
  - **`mode: model` (Premium 3D Animated Mode):** Full 20 TPS tick-synchronized `deploy`, `fire`, `ads-in` / `ads-fire` / `ads-out`, `inspect`, `reload`, `reload-tactical`, and phased shotgun `intro` / `loop` / `end` shell animations via Paper `1.21.4–26.4` `ItemModel` + `CustomModelData` dispatch (including optional `single-item-model: true` mode using one item definition per weapon).
- **Cross-Version Compatibility (`VersionCompat`):** Zero compile-time NMS imports. Reflection-based DataComponent, `custom_model_data`, relative rotation packet, and hotbar slot packet updates with graceful fallback to Bukkit `ItemMeta` and `Player.setRotation`.
- **Smoothness Pipeline (v1.3):** Packet-based visual frame updates (`smoothness.packet-visuals`), weighted multi-tick recoil & recovery (`smoothness.recoil-smoothing`), smoothstep 3–4 tick ADS FOV ramping with mid-ADS reversal continuity (`smoothness.ads-fov-ramp`), continuous auto-fire frame cycling, optimized shotgun tracer rays (`MAX_SHOTGUN_TRACER_RAYS = 3`, `TRACER_STEP_BLOCKS = 3.2`), and death/respawn state cleanup.
- **Combat Visual FX (`BulletVisualManager`):** 3D `ItemDisplay` bullet tracers (`visuals.bullet-tracers.enabled`) with automatic long-range particle fallback (`MAX_TRACER_RANGE = 160.0`), and persistent wall bullet holes (`visuals.bullet-holes.enabled`) with per-client FIFO eviction cap (`max-per-client: 28`, server cap `512`, `48`-block view range) and automatic cleanup on quit or world change.
- **Sprint Animation Lifecycle (`WeaponState.SPRINTING` & `ShaderSignal.Mode.SPRINT = 0xE5`):** Full `run-start-frames` / `run-frames` / `run-end-frames` + `run-tick-rate` sprint animations via `PlayerToggleSprintEvent`, seamless post-deploy sprint entry, and instant combat interrupt on fire or ADS.
- **Core Shader Toggle & Vanilla Fallback (`ShaderSignal`):** Encodes weapon state (`IDLE`, `FIRE`, `ADS_IN`, `ADS_OUT`, `DEPLOY`, `SPRINT`), `floorMod(gameTime, 256)`, and strength into RGB `custom_model_data` tint color on **MC `1.21.4–26.2`**. Players can toggle shaders instantly with `/csg shader <on|off|status>` for Iris/OptiFine/vanilla fallback, and servers on **MC `26.3+`** auto-disable shader signaling to safe vanilla passthrough.
- **Bundled Vanilla LOD Starter Pack (`Default/`):** CookieCSG `1.4` ships with two ready-to-use, arm-free Vanilla LOD starter weapons — **Colt M1911 (`p1911`)** (`PISTOL`, `22` LOD cubes, `220` frames, `128x128` texture, 2D hotbar icon) and **Bayonet (`bayonet`)** (`KNIFE`, `20` LOD cubes, `211` frames, `64x64` texture, 2D hotbar icon). Both configs load automatically into `plugins/CookieCSG/weapons/` on first boot, and their ItemsAdder pack assets auto-extract into `plugins/CookieCSG/default-pack/` (and `plugins/ItemsAdder/contents/cookie_csg/` if ItemsAdder is installed). Both are also included cleanly in this repository under [Default/CookieCSG](Default/CookieCSG) and [Default/ItemsAdder](Default/ItemsAdder).
- **Ballistics, First-Shot Accuracy & Spray Pattern (`RaycastRecoilEngine`):** Orthonormal perpendicular cone spread (`buildOrthonormalBasis` + `sampleConeDirection`), first-shot accuracy (pinpoint ADS first shot for rifles/pistols/snipers plus crouch bonus), deterministic horizontal/vertical spray pattern table (`computeSprayPatternOffset`), split kick (`{0.62, 0.28, 0.10}`) and cancellable multi-tick recovery (`{0.35, 0.30, 0.20, 0.15}`, `55%` recovery ratio) cancelled cleanly during sustained auto fire, multi-pellet shotgun patterns, height-based headshot detection, and relative camera recoil packets (`ClientboundPlayerPositionPacket` with `Player.setRotation` fallback).
- **Controls & Zero-Flash Deploy (`WeaponInteractionListener` & `AnimationEngine`):** Default controls use `right-click-fire: true` and `hold-to-ads: false` with right-click full-auto fire, semi-auto burst scheduling, toggle ADS hold-repeat latch, and holstered hotbar slot priming (`primeHolsteredSlot` / `primeUnselectedHotbarWeapons`) for zero-flash deploy.
- **Synced Multi-Cue Audio (`WeaponAudio.SoundCue`):** Tick-timed multi-sound cue lists (`deploy-sounds`, `inspect-sounds`, `reload-sounds`, `reload-tactical-sounds` using `tick:sound[:volume[:pitch]]`) plus `reload-clip-out-tick`, pre-configured on bundled `p1911` and `bayonet`.
- **Universal ADS & Optical Zoom (`AdsManager`):** Supports both hold-to-ADS watchdog timing and toggle ADS, compensates client FOV reduction across zoom levels `1–5+` via `walkSpeed` + `Attribute.MOVEMENT_SPEED` modifiers, and supports optional scope overlays.
- **Melee Combo & Heavy Mechanics (`MeleeEngine`):** Alternates `SLASH_1` and `SLASH_2` attacks inside an `1800ms` combo window, computes directional horizontal dot-product backstabs for knives, and executes shield-disabling (`100` ticks) heavy axe cleaves with knockback and slowness.
- **In-Game GUI Weapon Editor (`GuiManager`):** Paginated 54-slot weapon browser (`MainMenu`), drag-and-drop quick-import hopper (`WeaponEditorMenu`), live `DEFAULT` / `MODEL` mode toggle (`Slot 20`), `cookie_csg` / `none` ItemModel dispatch toggle (`Slot 31`), frame list editor (`AnimationFramesMenu`), combat stats tuner (`StatsEditorMenu`), and ADS configurator (`AdsEditorMenu`) with instant YAML saving.
- **YAML Weapon Registry (`WeaponManager`):** Hot-reloadable `weapons/*.yml` registry with legacy alias lookup (`m1911`/`colt1911` -> `p1911`, `m249` -> `csgo_m249`, etc.), `PersistentDataContainer` + `(Material, CustomModelData)` + `ItemModel` matching, and automatic `ATTACK_SPEED` / `BLOCK_BREAK_SPEED` cooldown suppression.

---

## Weapon Animation Showcase

### Included Default Vanilla LOD Models (Bundled in `CookieCSG-1.4.jar`)

> **Included in Plugin:** Both **Colt M1911 (`p1911`)** and **Bayonet (`bayonet`)** below (arm-free Vanilla LOD 3D models, animations, sounds, 2D hotbar icons, and YAML configs under [Default/CookieCSG](Default/CookieCSG) and [Default/ItemsAdder](Default/ItemsAdder)) are **bundled directly inside `CookieCSG-1.4.jar`** and auto-extracted on first boot.

| Weapon | Mode | Category | Included Clips & Assets | Preview |
| :--- | :---: | :---: | :--- | :---: |
| **Colt M1911 (`p1911`)** | `model` | `PISTOL` | Deploy, Fire, ADS Zoom & Fire, Reload, Inspect + Hotbar Icon | ![Colt M1911](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/abd3c328791f858a77ec9ac540f82c11c9b41042/docs/media/p1911.gif) |
| **Bayonet (`bayonet`)** | `model` | `KNIFE` | Deploy, Slash 1, Slash 2, Heavy Backstab, Inspect + Hotbar Icon | ![Bayonet](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/abd3c328791f858a77ec9ac540f82c11c9b41042/docs/media/bayonet.gif) |

### Optional Add-On 3D Weapon Packs (Not Bundled in Plugin JAR)

> **Optional Add-On Packs:** The high-detail showcase weapons below are **external add-on 3D packs** and are **not** bundled inside `CookieCSG-1.4.jar`.
> Updated **v1.4** GIFs (480×270 SSAA 2x, 20 FPS, authentic 1:1 durations including Sprint) are live in the per-pack galleries: [Pack 1 GIFs (18 weapons)](gif/gif-pack1.md) · [Pack 2 GIFs (16 weapons)](gif/gif-pack2.md) · [Pack 3 GIFs (16 weapons)](gif/gif-pack3.md)

| Weapon | Pack | Category | Highlighted Animation Clips (v1.4) | Preview |
| :--- | :---: | :---: | :--- | :---: |
| **AK-47** | Pack 1 | `RIFLE` | Deploy, Sprint, Fire, ADS, Reload, Inspect | ![AK-47](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/3014929765e599ef070c74f9511d045eb1726bab/docs/media/v1.4/pack1/ak47.gif) |
| **AWP** | Pack 1 | `SNIPER` | Deploy, Sprint, Fire, Bolt-Action, Reload, Inspect | ![AWP](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/3014929765e599ef070c74f9511d045eb1726bab/docs/media/v1.4/pack1/awp.gif) |
| **Butterfly Knife** | Pack 2 | `KNIFE` | Deploy, Sprint, Slash Combo, Heavy, Inspect | ![Butterfly Knife](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/3014929765e599ef070c74f9511d045eb1726bab/docs/media/v1.4/pack2/butterfly.gif) |
| **Dragunov SVD** | Pack 2 | `SNIPER` | Deploy, Sprint, Fire, ADS, Reload, Inspect | ![Dragunov SVD](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/3014929765e599ef070c74f9511d045eb1726bab/docs/media/v1.4/pack2/svd.gif) |
| **PKM Machine Gun** | Pack 3 | `RIFLE` | Deploy, Sprint, Full-Auto, Reload, Inspect | ![PKM Machine Gun](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/3014929765e599ef070c74f9511d045eb1726bab/docs/media/v1.4/pack3/pkm.gif) |
| **Dragon's Fang (`quenching`)** | Pack 3 | `KNIFE` | Deploy, Sprint, Slash Combo, Heavy, Inspect | ![Dragon's Fang](https://raw.githubusercontent.com/KhoaSuperT1/CookieCSG/3014929765e599ef070c74f9511d045eb1726bab/docs/media/v1.4/pack3/quenching.gif) |

---

## Architecture & CodeGraph

CookieCSG separates input handling (`listener`), command dispatch (`command`), YAML registry & item visuals (`manager`), simulation engines (`engine`), inventory editors (`gui`), and configuration data models (`model`).

> See the complete metrics, class index, and runtime sequence pipeline in [Full CodeGraph Documentation](CodeGraph.md).

### Package Dependency Architecture

```mermaid
flowchart TD
    Plugin["CookieCSGPlugin (JavaPlugin Entrypoint)"]
    Cmd["command: CSGCommand"]
    Listener["listener: WeaponInteractionListener"]
    WM["manager: WeaponManager"]
    Anim["engine: AnimationEngine + PlayerWeaponState + ShaderSignal"]
    Ads["engine: AdsManager"]
    Recoil["engine: RaycastRecoilEngine"]
    BulletFX["engine: BulletVisualManager"]
    Melee["engine: MeleeEngine"]
    Compat["compat: VersionCompat (reflection, 0 NMS imports)"]
    Gui["gui: GuiManager, GuiListener, 5 Menus"]
    Model["model: WeaponDefinition, Animation, Stats, Ads, Recoil, Audio (SoundCue)"]

    Plugin --> Cmd
    Plugin --> Listener
    Plugin --> WM
    Plugin --> Anim
    Plugin --> Ads
    Plugin --> Recoil
    Plugin --> BulletFX
    Plugin --> Melee
    Plugin --> Gui

    Cmd --> WM
    Cmd --> Gui
    Cmd --> Anim

    Listener --> WM
    Listener --> Anim
    Listener --> Ads
    Listener --> Recoil
    Listener --> BulletFX
    Listener --> Melee

    Anim --> Ads
    Anim --> WM
    Anim --> Compat
    Ads --> Anim
    Ads --> WM
    Recoil --> Anim
    Recoil --> BulletFX
    Recoil --> WM
    Recoil --> Compat
    BulletFX --> Compat
    Melee --> Anim
    Melee --> WM

    Gui --> WM
    Gui --> Anim
    WM --> Model
    WM --> Compat
```

### Weapon Lifecycle State Machine (`WeaponState`)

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
    INSPECTING --> IDLE : Inspect finishes or second press F
    INSPECTING --> FIRING : Left-click fire/slash (interrupt via actionToken)
    INSPECTING --> AIMING_ADS : Right-click ADS (interrupt via actionToken)

    IDLE --> AIMING_ADS : ADS enter (AdsManager.setAiming true)
    AIMING_ADS --> IDLE : ADS exit or hold timeout

    IDLE --> FIRING : Hipfire or Melee SLASH_1 / SLASH_2 / HEAVY
    AIMING_ADS --> FIRING : ADS fire (ads-fire-frames)
    FIRING --> IDLE : Animation finishes while not aiming
    FIRING --> AIMING_ADS : ADS fire finishes while aiming

    IDLE --> RELOADING : Sneak + F or empty clip
    AIMING_ADS --> RELOADING : Sneak + F or empty clip
    INSPECTING --> RELOADING : Sneak + F (interrupt via actionToken)
    RELOADING --> FIRING : Shotgun loop reload fire interrupt
    RELOADING --> IDLE : Reload finishes and refills clip
```

---

## Controls, Commands & Permissions

### Default In-Game Controls

- **Right-Click:** Fire gun (`right-click-fire: true`, supports full-auto hold & semi-auto burst) or Melee Heavy Attack (knife backstab / axe shield-breaking cleave).
- **Left-Click:** Aim Down Sights — pure FOV zoom in `mode: default`, or animated ADS in `mode: model` (toggle by default, or hold when `hold-to-ads: true`) — or Melee Slash (`SLASH_1` / `SLASH_2` combo).
- **Swap Hand (`F`):** Inspect held weapon in `mode: model` (press `F` again to cancel immediately; disabled in `mode: default`).
- **Sneak + Swap Hand (`Shift + F`):** Reload firearm (supports tactical vs. empty reloads and interruptible shotgun shell loops in both modes).
- **Double-Sneak (`Shift x2` within `400ms`):** Cycle fire mode (`AUTO` / `SEMI_AUTO` / `SINGLE`) on multi-mode firearms.
- **Sprint (`Ctrl` / double-tap `W`):** Plays weapon `run-start` / `run` / `run-end` sprint animations in `mode: model` with instant combat interrupt on fire or ADS.

### Commands & Permissions

Defined in [plugin.yml](src/main/resources/plugin.yml) and handled by [CSGCommand.java](src/main/java/com/cookie/csg/command/CSGCommand.java):

| Command | Aliases / Usage | Description | Permission |
| :--- | :--- | :--- | :--- |
| `/csg` | `/cookiecsg`, `/gun`, `/guns` | Opens the in-game GUI weapons manager (`MainMenu`) for players, or prints help in console | `cookiecsg.use` (`default: true`) |
| `/csg editor` | `/csg gui` | Opens the in-game GUI weapons manager (`MainMenu`) | `cookiecsg.use` |
| `/csg create <id> [type] [default\|model]` | — | Creates a new weapon (`default` if omitted) and opens `WeaponEditorMenu` | `cookiecsg.use` |
| `/csg edit <id>` | — | Opens `WeaponEditorMenu` directly for `<id>` | `cookiecsg.use` |
| `/csg give <player> <id>` | — | Gives `<id>` (including aliases) to `<player>` and syncs held weapon state | `cookiecsg.use` |
| `/csg list` | — | Lists all registered weapons, types, and display names | `cookiecsg.use` |
| `/csg reload` | — | Hot-reloads `config.yml` and all weapon YAML files | `cookiecsg.use` |
| `/csg shader <on\|off\|status>` | — | Toggles per-player Core Shader visuals on/off (instant Iris/OptiFine/vanilla fallback) | `cookiecsg.use` |

Additional declared permission node in `plugin.yml`: `cookiecsg.admin` (`default: op`, reserved for administrative setups).

---

## Configuration

### Global Plugin Config (`src/main/resources/config.yml`)

```yaml
gun-controls:
  right-click-fire: true
  hold-to-ads: false
  hold-ads-release-ms: 350
smoothness:
  packet-visuals: true
  recoil-smoothing: true
  ads-fov-ramp: true
shader:
  enabled: true
  default-player-enabled: true
visuals:
  bullet-holes:
    enabled: true
    max-per-client: 28
  bullet-tracers:
    enabled: true
```

- `gun-controls.right-click-fire`: When `true` (default), Right-Click fires and Left-Click controls ADS; when `false`, swaps to Left-Click fire and Right-Click ADS.
- `gun-controls.hold-to-ads`: Enables hold-to-ADS behavior (`false` by default for toggle ADS with hold-repeat latch).
- `gun-controls.hold-ads-release-ms`: Release watchdog timeout in milliseconds (minimum clamped to `100ms` in `CookieCSGPlugin`).
- `smoothness.packet-visuals`: Sends visual frame updates via packets to reduce inventory metadata churn.
- `smoothness.recoil-smoothing`: Applies split kick (`{0.62, 0.28, 0.10}`) and cancellable multi-tick recovery (`{0.35, 0.30, 0.20, 0.15}`, `55%` recovery ratio).
- `smoothness.ads-fov-ramp`: Smoothly ramps ADS FOV over 3–4 ticks with smoothstep easing.
- `shader.enabled` / `shader.default-player-enabled`: Controls global Core Shader RGB signaling (auto-disabled on MC `26.3+`) and default per-player state.
- `visuals.bullet-holes.enabled` / `max-per-client`: Controls persistent wall `ItemDisplay` bullet holes (`max-per-client: 28` FIFO cap, server cap `512`, `48`-block view range).
- `visuals.bullet-tracers.enabled`: Controls 3D `ItemDisplay` bullet tracers with automatic long-range particle fallback (`MAX_TRACER_RANGE = 160.0`).

### Weapon YAML Schema (`plugins/CookieCSG/weapons/<id>.yml`)

Every weapon declares `mode: default` (simple vanilla weapon, **no `animation:` section**) or `mode: model` (animated 3D weapon, **with `animation:` section**).

#### 1. Vanilla / Simple Weapon (`mode: default`)

```yaml
id: simple_pistol
display-name: '&e&lSimple Service Pistol'
mode: default
type: PISTOL
material: IRON_HOE
stats:
  damage: 7.5
  headshot-multiplier: 2.5
  fire-rate-ticks: 4
  clip-size: 12
  max-ammo: 48
  reload-ticks: 35
  range: 48.0
  fire-modes: [SEMI_AUTO]
  default-fire-mode: SEMI_AUTO
ads:
  enabled: true
  zoom-level: 1
  spread-multiplier: 0.25
  recoil-multiplier: 0.65
  scope-overlay: false
recoil:
  vertical: 1.1
  horizontal: 0.35
  spread: 0.025
  sprint-spread-multiplier: 2.0
audio:
  shoot: minecraft:entity.firework_rocket.blast
  empty: minecraft:block.dispenser.fail
```

#### 2. Premium 3D Animated Weapon (`mode: model`)

```yaml
id: p1911
display-name: '&6&lColt M1911 &7| Vanilla LOD'
mode: model
type: PISTOL
material: IRON_HOE
animation:
  idle-model: 240100
  deploy-model: 380001
  deploy-ticks: 15
  deploy-tick-rate: 1
  deploy-frames: [380001, 380002]
  ads-model: 380030
  ads-fire-model: 380031
  ads-in-frames: [380026, 380027, 380028, 380029]
  ads-fire-frames: [380031, 380032, 380033, 380034]
  ads-out-frames: [380035, 380036, 380037]
  fire-frames: [380016, 380017]
  inspect-frames: [380129, 380130]
  reload-frames: [380038, 380039]
  reload-tactical-frames: [380088, 380089]
  run-tick-rate: 1
  run-start-frames: [380200, 380201]
  run-frames: [380202, 380203]
  run-end-frames: [380204, 380205]
stats:
  damage: 8.0
  headshot-multiplier: 3.5
  fire-rate-ticks: 4
  clip-size: 7
  max-ammo: 35
  reload-ticks: 50
  reload-tactical-ticks: 41
  range: 48.0
  movement-speed-multiplier: 0.97
  ads-movement-speed-multiplier: 0.84
  fire-modes: [SEMI_AUTO]
  default-fire-mode: SEMI_AUTO
ads:
  enabled: true
  zoom-level: 1
  spread-multiplier: 0.18
  recoil-multiplier: 0.55
  scope-overlay: false
recoil:
  vertical: 1.35
  horizontal: 0.35
  spread: 0.022
  sprint-spread-multiplier: 2.0
audio:
  shoot: csgo.weapon.p1911.shoot
  ads-in: csgo.weapon.aim.in
  ads-out: csgo.weapon.aim.out
  deploy: csgo.weapon.p1911.deploy
  reload-clip-out: csgo.weapon.p1911.clipout
  reload-clip-in: csgo.weapon.p1911.clipin
  reload-bolt: csgo.weapon.p1911.boltpull
  inspect: csgo.weapon.p1911.inspect
  empty: csgo.weapon.dryfire
  reload-clip-in-tick: 22
  reload-bolt-tick: 39
  inspect-sounds:
  - "0:csgo.weapon.p1911.inspect:1.0:1.0"
  - "24:csgo.weapon.p1911.boltpull:0.5:1.0"
  - "56:csgo.weapon.aim.out:0.45:0.95"
  - "77:csgo.weapon.aim.out:0.4:0.95"
  reload-sounds:
  - "0:csgo.weapon.p1911.clipout:1.0:1.0"
  - "22:csgo.weapon.p1911.clipin:1.0:1.0"
  - "39:csgo.weapon.p1911.boltpull:1.0:1.0"
  reload-tactical-sounds:
  - "0:csgo.weapon.p1911.clipout:1.0:1.0"
  - "18:csgo.weapon.p1911.clipin:1.0:1.0"
  - "35:csgo.weapon.aim.out:0.45:0.98"
```

---

## Bundled Default Vanilla LOD Pack (`Default/`)

`CookieCSG-1.4.jar` ships with a ready-to-play Vanilla LOD pack (no arm/hand 3D models, low-poly LOD cube reduction, and 2D hotbar icons):

| Weapon | ID | Mode | Type | Material | LOD Cubes | Frames | Folder |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| **Colt M1911** | `p1911` (`m1911`, `colt1911`) | `model` | `PISTOL` | `IRON_HOE` | `22` | `220` | [Default/CookieCSG](Default/CookieCSG) / [Default/ItemsAdder](Default/ItemsAdder) |
| **Bayonet** | `bayonet` | `model` | `KNIFE` | `IRON_SWORD` | `20` | `211` | [Default/CookieCSG](Default/CookieCSG) / [Default/ItemsAdder](Default/ItemsAdder) |

- First plugin startup extracts `p1911.yml` and `bayonet.yml` into `plugins/CookieCSG/weapons/` (when empty) and extracts the bundled ItemsAdder tree into `plugins/CookieCSG/default-pack/ItemsAdder/` (and directly into `plugins/ItemsAdder/contents/cookie_csg/` if ItemsAdder is present).

---

## Building & Testing

### Build Plugin JAR

Requires **Java 21** and **Maven 3.9+**:

```bash
mvn package
```

This runs the standalone-compatible test suite and produces `target/CookieCSG-1.4.jar` ready for deployment on Paper `1.21.4–26.4` servers.

### Running Tests

```bash
mvn test
```

The **8 JUnit 5 suites (103 tests)** validate core models, YAML `mode: default` / `mode: model` serialization, `single-item-model` resolution, `VersionCompat` fallback, smoothness pipelines (`Stage2SmoothnessTest`), Core Shader toggle/version gating (`Stage3ShaderTest`), 3D bullet tracers/holes, orthonormal spread, first-shot accuracy, spray recoil recovery, holstered deploy priming, sprint animation lifecycle (`Stage4CombatFxSprintTest`), bundled default extraction, GUI/command flows, and simulation engines (external `CookieCSG_DONE/Pack 1..3` checks are automatically skipped via JUnit assumptions when those large external asset packs are absent).
