package com.cookie.csg;

import com.cookie.csg.command.CSGCommand;
import com.cookie.csg.engine.AdsManager;
import com.cookie.csg.engine.AnimationEngine;
import com.cookie.csg.engine.PlayerWeaponState;
import com.cookie.csg.engine.RaycastRecoilEngine;
import com.cookie.csg.engine.ShaderSignal;
import com.cookie.csg.engine.WeaponState;
import com.cookie.csg.manager.WeaponManager;
import com.cookie.csg.model.FireMode;
import com.cookie.csg.model.WeaponDefinition;
import com.cookie.csg.model.WeaponMode;
import com.cookie.csg.model.WeaponType;
import io.papermc.paper.ServerBuildInfo;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Server;
import org.bukkit.UnsafeValues;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.misc.Unsafe;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

public class Stage3ShaderTest {

    @TempDir
    File tempDir;

    private Server previousServer;
    private Stage2SmoothnessTest.Stage2Scheduler scheduler;
    private Map<UUID, Player> onlinePlayers;
    private CookieCSGPlugin plugin;
    private WeaponManager weaponManager;
    private AdsManager adsManager;
    private RecordingAnimationEngine animationEngine;
    private RaycastRecoilEngine recoilEngine;
    private CSGCommand csgCommand;
    private ShaderMockPlayer mockPlayer;
    private String mockMcVersion;

    @BeforeAll
    static void initPaperRegistries() throws Exception {
        installMockRegistryAccess();
        installMockServerBuildInfo();
    }

    @BeforeEach
    void setUp() throws Exception {
        previousServer = Bukkit.getServer();
        scheduler = new Stage2SmoothnessTest.Stage2Scheduler();
        onlinePlayers = new HashMap<>();
        mockMcVersion = null;

        ItemFactory itemFactory = (ItemFactory) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{ItemFactory.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getItemMeta" -> Stage2SmoothnessTest.Stage2MetaState.newProxy();
                case "isApplicable" -> true;
                case "equals" -> args[0] == args[1];
                case "asMetaFor" -> args[0] instanceof ItemMeta m ? m.clone() : Stage2SmoothnessTest.Stage2MetaState.newProxy();
                default -> defaultVal(method.getReturnType());
            }
        );

        UnsafeValues unsafeValues = (UnsafeValues) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{UnsafeValues.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "createEmptyStack" -> new Stage2SmoothnessTest.Stage2ItemStack(Material.AIR, 0);
                case "isSupportedApiVersion" -> true;
                default -> defaultVal(method.getReturnType());
            }
        );

        Logger logger = Logger.getLogger("Stage3Test");
        Server server = (Server) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{Server.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getScheduler" -> scheduler.asBukkitScheduler();
                case "getCurrentTick" -> (int) scheduler.currentTick;
                case "getItemFactory" -> itemFactory;
                case "getUnsafe" -> unsafeValues;
                case "getLogger" -> logger;
                case "getPlayer" -> args != null && args.length == 1 && args[0] instanceof UUID id ? onlinePlayers.get(id) : null;
                case "getOnlinePlayers" -> new ArrayList<>(onlinePlayers.values());
                case "getMinecraftVersion" -> mockMcVersion;
                case "getVersion", "getBukkitVersion", "getName" -> "Paper-1.21.4-Stage3Test";
                case "isPrimaryThread" -> true;
                default -> defaultVal(method.getReturnType());
            }
        );
        replaceBukkitServer(server);

        Unsafe unsafe = getUnsafe();
        plugin = (CookieCSGPlugin) unsafe.allocateInstance(CookieCSGPlugin.class);
        weaponManager = new WeaponManager(new File(tempDir, "weapons"));
        adsManager = new AdsManager(plugin);
        animationEngine = new RecordingAnimationEngine(plugin, adsManager);
        recoilEngine = new RaycastRecoilEngine(plugin);

        setField(plugin, CookieCSGPlugin.class, "weaponManager", weaponManager);
        setField(plugin, CookieCSGPlugin.class, "adsManager", adsManager);
        setField(plugin, CookieCSGPlugin.class, "animationEngine", animationEngine);
        setField(plugin, CookieCSGPlugin.class, "recoilEngine", recoilEngine);
        setField(plugin, CookieCSGPlugin.class, "rightClickFireForGuns", false);
        setField(plugin, CookieCSGPlugin.class, "holdToAds", true);
        setField(plugin, CookieCSGPlugin.class, "holdAdsReleaseMs", 350L);
        setField(plugin, CookieCSGPlugin.class, "packetVisualsEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "recoilSmoothingEnabled", false);
        setField(plugin, CookieCSGPlugin.class, "adsFovRampEnabled", false);
        setField(plugin, CookieCSGPlugin.class, "shaderEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "defaultPlayerShaderEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "playerShaderPreferences", new ConcurrentHashMap<>());
        setField(plugin, JavaPlugin.class, "dataFolder", tempDir);
        setField(plugin, JavaPlugin.class, "configFile", new File(tempDir, "config.yml"));
        setField(plugin, JavaPlugin.class, "logger", logger);
        setField(plugin, JavaPlugin.class, "classLoader", Stage3ShaderTest.class.getClassLoader());

        csgCommand = new CSGCommand(plugin);
        mockPlayer = new ShaderMockPlayer();
        onlinePlayers.put(mockPlayer.uuid, mockPlayer.proxy);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (adsManager != null) {
            adsManager.cleanupAll();
        }
        if (animationEngine != null) {
            animationEngine.cleanupAll();
        }
        replaceBukkitServer(previousServer);
    }

    @Test
    void testShaderSignalEncodeDecodeBoundsAndSafeGameTime() {
        for (ShaderSignal.Mode mode : ShaderSignal.Mode.values()) {
            int encoded = ShaderSignal.encode(mode, 137L, 1.0);
            assertTrue(ShaderSignal.isMagicColor(encoded));
            assertEquals(mode, ShaderSignal.decodeMode(encoded));
            assertEquals(137, ShaderSignal.decodePhaseTick(encoded));
            assertEquals(128, encoded & 0xFF);
            assertEquals(1.0, ShaderSignal.decodeStrength(encoded), 0.01);
        }

        assertEquals(0xE0, ShaderSignal.Mode.IDLE.getCode());
        assertEquals(0xE1, ShaderSignal.Mode.FIRE.getCode());
        assertEquals(0xE2, ShaderSignal.Mode.ADS_IN.getCode());
        assertEquals(0xE3, ShaderSignal.Mode.ADS_OUT.getCode());
        assertEquals(0xE4, ShaderSignal.Mode.DEPLOY.getCode());
        assertEquals(0xE5, ShaderSignal.Mode.SPRINT.getCode());

        assertFalse(ShaderSignal.isMagicColor(0xFFFFFF));
        assertNull(ShaderSignal.decodeMode(0xFFFFFF));
        assertFalse(ShaderSignal.isMagicColor(0xDF0000));
        assertFalse(ShaderSignal.isMagicColor(0xF00000));
        assertTrue(ShaderSignal.isMagicColor(0xE00000));
        assertTrue(ShaderSignal.isMagicColor(0xEFFFFF));
        assertEquals(ShaderSignal.Mode.SPRINT, ShaderSignal.decodeMode(0xE50000));
        assertNull(ShaderSignal.decodeMode(0xE60000));

        assertEquals(0, ShaderSignal.decodePhaseTick(ShaderSignal.encode(ShaderSignal.Mode.FIRE, 256L, 1.0)));
        assertEquals(192, ShaderSignal.decodePhaseTick(ShaderSignal.encode(ShaderSignal.Mode.FIRE, 24000L, 1.0)));
        assertEquals(255, ShaderSignal.decodePhaseTick(ShaderSignal.encode(ShaderSignal.Mode.FIRE, -1L, 1.0)));
        assertEquals(42, ShaderSignal.decodePhaseTick(ShaderSignal.encode(ShaderSignal.Mode.DEPLOY, 256L * 90 + 42L, 0.8)));

        assertEquals(0, ShaderSignal.encode(ShaderSignal.Mode.FIRE, 0L, -5.0) & 0xFF);
        assertEquals(0, ShaderSignal.encode(ShaderSignal.Mode.FIRE, 0L, 0.0) & 0xFF);
        assertEquals(0, ShaderSignal.encode(ShaderSignal.Mode.FIRE, 0L, Double.NaN) & 0xFF);
        assertEquals(255, ShaderSignal.encode(ShaderSignal.Mode.FIRE, 0L, 2.0) & 0xFF);
        assertEquals(255, ShaderSignal.encode(ShaderSignal.Mode.FIRE, 0L, 99.0) & 0xFF);
        assertEquals(128, ShaderSignal.encode(ShaderSignal.Mode.IDLE, 0L, 1.0) & 0xFF);

        assertEquals(0L, ShaderSignal.safeGameTime(null));
        Player nullWorldPlayer = (Player) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{Player.class},
            (p, m, a) -> defaultVal(m.getReturnType())
        );
        assertEquals(0L, ShaderSignal.safeGameTime(nullWorldPlayer));
        mockPlayer.gameTime = 24015L;
        assertEquals(24015L, ShaderSignal.safeGameTime(mockPlayer.proxy));
    }

    @Test
    void testConfigDefaultsAndReloadPluginConfig() throws Exception {
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
        assertTrue(defaults.getBoolean("shader.enabled", false));
        assertTrue(defaults.getBoolean("shader.default-player-enabled", false));

        File cfgFile = new File(tempDir, "config.yml");
        Files.writeString(cfgFile.toPath(), "shader:\n  enabled: false\n  default-player-enabled: false\n");
        plugin.reloadPluginConfig();
        assertFalse(plugin.isShaderEnabled());
        assertFalse(plugin.isDefaultPlayerShaderEnabled());
        assertFalse(plugin.isShaderEnabledFor(mockPlayer.proxy));

        plugin.setShaderEnabledFor(mockPlayer.uuid, true);
        assertFalse(plugin.isShaderEnabledFor(mockPlayer.proxy));

        Files.writeString(cfgFile.toPath(), "shader:\n  enabled: true\n  default-player-enabled: false\n");
        plugin.reloadPluginConfig();
        assertTrue(plugin.isShaderEnabled());
        assertFalse(plugin.isDefaultPlayerShaderEnabled());
        assertTrue(plugin.isShaderEnabledFor(mockPlayer.proxy));

        UUID otherPlayer = UUID.randomUUID();
        assertFalse(plugin.isShaderEnabledFor(otherPlayer));

        Files.writeString(cfgFile.toPath(), "shader:\n  enabled: true\n  default-player-enabled: true\n");
        plugin.reloadPluginConfig();
        assertTrue(plugin.isShaderEnabled());
        assertTrue(plugin.isDefaultPlayerShaderEnabled());
        assertTrue(plugin.isShaderEnabledFor(otherPlayer));
    }

    @Test
    void testShaderCommandExecutionTabCompletePermissionsAndInstantFallback() {
        WeaponDefinition rifle = createTestRifle("cmd_rifle");
        mockPlayer.slots[0] = weaponManager.buildItemStack(rifle);
        mockPlayer.heldSlot = 0;
        mockPlayer.gameTime = 77L;
        mockPlayer.permissions.put("cookiecsg.use", true);
        mockPlayer.permissions.put("cookiecsg.admin", false);

        List<String> rootTab = csgCommand.onTabComplete(mockPlayer.proxy, null, "csg", new String[]{"sh"});
        assertEquals(List.of("shader"), rootTab);
        List<String> arg2All = csgCommand.onTabComplete(mockPlayer.proxy, null, "csg", new String[]{"shader", ""});
        assertEquals(List.of("on", "off", "status"), arg2All);
        List<String> arg2Off = csgCommand.onTabComplete(mockPlayer.proxy, null, "csg", new String[]{"shader", "o"});
        assertEquals(List.of("on", "off"), arg2Off);

        mockPlayer.messages.clear();
        assertTrue(csgCommand.onCommand(mockPlayer.proxy, null, "csg", new String[]{"shader", "status"}));
        assertTrue(mockPlayer.messages.get(0).contains("ON"));

        animationEngine.frames.clear();
        mockPlayer.messages.clear();
        assertTrue(csgCommand.onCommand(mockPlayer.proxy, null, "csg", new String[]{"shader", "off"}));
        assertFalse(plugin.isShaderEnabledFor(mockPlayer.proxy));
        assertTrue(mockPlayer.messages.get(0).contains("disabled"));
        assertFalse(animationEngine.frames.isEmpty());
        assertNull(animationEngine.lastFrame().shaderColors);
        assertEquals(rifle.getAnimation().getIdleModelData(), animationEngine.lastFrame().modelData);

        animationEngine.frames.clear();
        mockPlayer.messages.clear();
        assertTrue(csgCommand.onCommand(mockPlayer.proxy, null, "csg", new String[]{"shader", "on"}));
        assertTrue(plugin.isShaderEnabledFor(mockPlayer.proxy));
        assertTrue(mockPlayer.messages.get(0).contains("enabled"));
        assertFalse(animationEngine.frames.isEmpty());
        int[] onColors = animationEngine.lastFrame().shaderColors;
        assertNotNull(onColors);
        assertEquals(1, onColors.length);
        assertEquals(ShaderSignal.Mode.IDLE, ShaderSignal.decodeMode(onColors[0]));
        assertEquals(77, ShaderSignal.decodePhaseTick(onColors[0]));

        plugin.setShaderEnabled(false);
        animationEngine.frames.clear();
        mockPlayer.messages.clear();
        assertTrue(csgCommand.onCommand(mockPlayer.proxy, null, "csg", new String[]{"shader", "on"}));
        assertFalse(plugin.isShaderEnabledFor(mockPlayer.proxy));
        assertTrue(mockPlayer.messages.get(0).contains("DISABLED globally"));
        assertNull(animationEngine.lastFrame().shaderColors);

        mockPlayer.permissions.put("cookiecsg.use", false);
        animationEngine.frames.clear();
        mockPlayer.messages.clear();
        assertTrue(csgCommand.onCommand(mockPlayer.proxy, null, "csg", new String[]{"shader", "off"}));
        assertTrue(mockPlayer.messages.get(0).contains("permission"));
        assertTrue(animationEngine.frames.isEmpty());

        List<String> consoleMsgs = new ArrayList<>();
        CommandSender console = (CommandSender) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{CommandSender.class},
            (p, m, a) -> {
                if ("sendMessage".equals(m.getName()) && a != null && a.length == 1 && a[0] instanceof String s) {
                    consoleMsgs.add(s);
                }
                return defaultVal(m.getReturnType());
            }
        );
        assertTrue(csgCommand.onCommand(console, null, "csg", new String[]{"shader", "on"}));
        assertEquals(1, consoleMsgs.size());
        assertTrue(consoleMsgs.get(0).contains("Only players"));
    }

    @Test
    void testAnimationEngineShaderWiringAcrossModesAndFallback() {
        WeaponDefinition rifle = createTestRifle("shader_rifle");
        rifle.getRecoil().setVertical(3.0);
        rifle.getRecoil().setHorizontal(0.0);
        rifle.getStats().setFireModes(List.of(FireMode.SEMI_AUTO));
        rifle.getStats().setDefaultFireMode(FireMode.SEMI_AUTO);
        weaponManager.saveWeapon(rifle);

        WeaponDefinition defaultGun = weaponManager.createWeapon("vanilla_gun", WeaponType.RIFLE, WeaponMode.DEFAULT);
        weaponManager.saveWeapon(defaultGun);

        mockPlayer.slots[0] = weaponManager.buildItemStack(rifle);
        mockPlayer.heldSlot = 0;

        assertNull(animationEngine.resolveShaderColors(mockPlayer.proxy, defaultGun, ShaderSignal.Mode.FIRE, 1.0));

        mockPlayer.gameTime = 300L;
        animationEngine.frames.clear();
        animationEngine.startDeploy(mockPlayer.proxy, rifle, mockPlayer.slots[0], 0);
        assertNotNull(animationEngine.lastFrame().shaderColors);
        assertEquals(ShaderSignal.Mode.DEPLOY, ShaderSignal.decodeMode(animationEngine.lastFrame().shaderColors[0]));
        assertEquals(44, ShaderSignal.decodePhaseTick(animationEngine.lastFrame().shaderColors[0]));
        scheduler.advanceTicks(5);
        assertEquals(ShaderSignal.Mode.IDLE, ShaderSignal.decodeMode(animationEngine.lastFrame().shaderColors[0]));

        mockPlayer.gameTime = 320L;
        animationEngine.frames.clear();
        animationEngine.playAdsTransition(mockPlayer.proxy, rifle, true);
        assertNotNull(animationEngine.lastFrame().shaderColors);
        assertEquals(ShaderSignal.Mode.ADS_IN, ShaderSignal.decodeMode(animationEngine.lastFrame().shaderColors[0]));
        assertEquals(64, ShaderSignal.decodePhaseTick(animationEngine.lastFrame().shaderColors[0]));

        mockPlayer.gameTime = 335L;
        animationEngine.frames.clear();
        animationEngine.playAdsTransition(mockPlayer.proxy, rifle, false);
        assertNotNull(animationEngine.lastFrame().shaderColors);
        assertEquals(ShaderSignal.Mode.ADS_OUT, ShaderSignal.decodeMode(animationEngine.lastFrame().shaderColors[0]));
        assertEquals(79, ShaderSignal.decodePhaseTick(animationEngine.lastFrame().shaderColors[0]));

        mockPlayer.gameTime = 350L;
        animationEngine.frames.clear();
        animationEngine.playFireAnimation(mockPlayer.proxy, rifle, false);
        int[] directFireColors = animationEngine.lastFrame().shaderColors;
        assertNotNull(directFireColors);
        assertEquals(ShaderSignal.Mode.FIRE, ShaderSignal.decodeMode(directFireColors[0]));
        assertEquals(94, ShaderSignal.decodePhaseTick(directFireColors[0]));
        assertEquals(1.8, ShaderSignal.decodeStrength(directFireColors[0]), 0.02);

        PlayerWeaponState state = animationEngine.getOrCreateState(mockPlayer.uuid);
        state.setActiveWeaponId(rifle.getId());
        state.setAmmoInClip(rifle.getId(), 30);
        state.setLastFireTime(0L);
        state.setLastFireTick(-100L);
        state.interrupt();
        mockPlayer.gameTime = 360L;
        animationEngine.frames.clear();
        assertTrue(recoilEngine.executeFire(mockPlayer.proxy, rifle, false, FireMode.SEMI_AUTO, false));
        int[] recoilFireColors = animationEngine.lastFrame().shaderColors;
        assertNotNull(recoilFireColors);
        assertEquals(ShaderSignal.Mode.FIRE, ShaderSignal.decodeMode(recoilFireColors[0]));
        assertEquals(104, ShaderSignal.decodePhaseTick(recoilFireColors[0]));
        assertEquals((3.0 * 0.68) / 1.5, ShaderSignal.decodeStrength(recoilFireColors[0]), 0.02);

        state.interrupt();
        animationEngine.frames.clear();
        animationEngine.startInspect(mockPlayer.proxy, rifle);
        assertEquals(WeaponState.INSPECTING, state.getCurrentState());
        assertNull(animationEngine.lastFrame().shaderColors);
        scheduler.advanceTicks(1);
        assertNull(animationEngine.lastFrame().shaderColors);

        state.interrupt();
        animationEngine.frames.clear();
        animationEngine.playReloadAnimation(mockPlayer.proxy, rifle, mockPlayer.slots[0]);
        assertEquals(WeaponState.RELOADING, state.getCurrentState());
        assertNull(animationEngine.lastFrame().shaderColors);
        scheduler.advanceTicks(1);
        assertNull(animationEngine.lastFrame().shaderColors);

        state.interrupt();
        animationEngine.frames.clear();
        animationEngine.playMeleeAnimation(mockPlayer.proxy, rifle, AnimationEngine.MeleeAttackType.SLASH_1);
        assertNull(animationEngine.lastFrame().shaderColors);

        state.interrupt();
        plugin.setShaderEnabledFor(mockPlayer.uuid, false);
        animationEngine.frames.clear();
        animationEngine.startDeploy(mockPlayer.proxy, rifle, mockPlayer.slots[0], 0);
        assertNull(animationEngine.lastFrame().shaderColors);
        animationEngine.playAdsTransition(mockPlayer.proxy, rifle, true);
        assertNull(animationEngine.lastFrame().shaderColors);
        animationEngine.playFireAnimation(mockPlayer.proxy, rifle, true);
        assertNull(animationEngine.lastFrame().shaderColors);
        animationEngine.restoreCurrentBaseModel(mockPlayer.proxy, rifle);
        assertNull(animationEngine.lastFrame().shaderColors);
        assertNull(animationEngine.resolveShaderColors(mockPlayer.proxy, rifle, ShaderSignal.Mode.IDLE, 1.0));

        plugin.setShaderEnabledFor(mockPlayer.uuid, true);
        animationEngine.frames.clear();
        animationEngine.startDeploy(mockPlayer.proxy, rifle, mockPlayer.slots[0], 0);
        assertNotNull(animationEngine.lastFrame().shaderColors);
        plugin.setShaderEnabledFor(mockPlayer.uuid, false);
        scheduler.advanceTicks(2);
        assertNull(animationEngine.lastFrame().shaderColors);

        plugin.setShaderEnabledFor(mockPlayer.uuid, true);
        state.interrupt();
        state.setAiming(false);
        state.setCurrentState(WeaponState.IDLE);
        adsManager.clearAimingSilently(mockPlayer.proxy);
        animationEngine.frames.clear();
        animationEngine.syncHeldWeaponState(mockPlayer.proxy);
        assertFalse(animationEngine.frames.isEmpty());
        assertEquals(ShaderSignal.Mode.IDLE, ShaderSignal.decodeMode(animationEngine.lastFrame().shaderColors[0]));
    }

    @Test
    void testAdsManagerCleanupRemovesZoomEvenWhenOffline() {
        WeaponDefinition sniper = createTestRifle("cleanup_sniper");
        sniper.getAds().setZoomLevel(3);
        weaponManager.saveWeapon(sniper);
        mockPlayer.slots[0] = weaponManager.buildItemStack(sniper);
        mockPlayer.heldSlot = 0;

        adsManager.setAiming(mockPlayer.proxy, sniper, true);
        assertTrue(adsManager.isAiming(mockPlayer.proxy));
        assertNotEquals(0.2f, mockPlayer.walkSpeed, 1e-3f);
        assertFalse(mockPlayer.moveSpeedMods.isEmpty());

        mockPlayer.online = false;
        adsManager.cleanup(mockPlayer.proxy);
        assertFalse(adsManager.isAiming(mockPlayer.proxy));
        assertEquals(0.2f, mockPlayer.walkSpeed, 1e-4f);
        assertTrue(mockPlayer.moveSpeedMods.isEmpty());
    }

    @Test
    void testSupportsCoreShaderVersionAndServerVersionGate() {
        assertFalse(ShaderSignal.supportsCoreShaderVersion("1.21.3"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("1.21"));
        assertTrue(ShaderSignal.supportsCoreShaderVersion("1.21.4"));
        assertTrue(ShaderSignal.supportsCoreShaderVersion("1.21.4-pre1"));
        assertTrue(ShaderSignal.supportsCoreShaderVersion("1.21.11"));
        assertTrue(ShaderSignal.supportsCoreShaderVersion("26.0"));
        assertTrue(ShaderSignal.supportsCoreShaderVersion("26.1"));
        assertTrue(ShaderSignal.supportsCoreShaderVersion("26.2"));
        assertTrue(ShaderSignal.supportsCoreShaderVersion("26.2.1"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("26.3"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("26.4"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("26.3-rc1"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("27.0"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion(""));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("   "));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("invalid"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("1.21.4."));
        assertFalse(ShaderSignal.supportsCoreShaderVersion("26.-1"));
        assertFalse(ShaderSignal.supportsCoreShaderVersion(null));

        WeaponDefinition rifle = createTestRifle("gate_rifle");
        mockPlayer.slots[0] = weaponManager.buildItemStack(rifle);
        mockPlayer.heldSlot = 0;
        mockPlayer.permissions.put("cookiecsg.use", true);
        plugin.setShaderEnabled(true);
        plugin.setShaderEnabledFor(mockPlayer.uuid, true);

        mockMcVersion = "26.3";
        assertFalse(plugin.isShaderSupportedOnServer());
        assertFalse(plugin.isShaderEnabledFor(mockPlayer.proxy));
        assertNull(animationEngine.resolveShaderColors(mockPlayer.proxy, rifle, ShaderSignal.Mode.FIRE, 1.0));
        mockPlayer.messages.clear();
        assertTrue(csgCommand.onCommand(mockPlayer.proxy, null, "csg", new String[]{"shader", "status"}));
        assertTrue(mockPlayer.messages.get(0).contains("AUTO-DISABLED"));
        mockPlayer.messages.clear();
        animationEngine.frames.clear();
        assertTrue(csgCommand.onCommand(mockPlayer.proxy, null, "csg", new String[]{"shader", "on"}));
        assertTrue(mockPlayer.messages.get(0).contains("AUTO-DISABLED"));
        assertNull(animationEngine.lastFrame().shaderColors);

        mockMcVersion = "26.4";
        assertFalse(plugin.isShaderSupportedOnServer());
        assertFalse(plugin.isShaderEnabledFor(mockPlayer.proxy));

        mockMcVersion = "26.2";
        assertTrue(plugin.isShaderSupportedOnServer());
        assertTrue(plugin.isShaderEnabledFor(mockPlayer.proxy));
        assertNotNull(animationEngine.resolveShaderColors(mockPlayer.proxy, rifle, ShaderSignal.Mode.FIRE, 1.0));
    }

    private WeaponDefinition createTestRifle(String id) {
        WeaponDefinition gun = weaponManager.createWeapon(id, WeaponType.RIFLE, WeaponMode.MODEL);
        gun.getAnimation().setSingleItemModel(true);
        gun.getAnimation().setIdleModelData(7000);
        gun.getAnimation().setDeployFrames(List.of(7001, 7002));
        gun.getAnimation().setDeployTicks(4);
        gun.getAnimation().setAdsInFrames(List.of(7010, 7011));
        gun.getAnimation().setAdsModelData(7020);
        gun.getAnimation().setAdsOutFrames(List.of(7021, 7022));
        gun.getAnimation().setAdsFireFrames(List.of(7030, 7031));
        gun.getAnimation().setFireFrames(List.of(7040, 7041, 7042));
        gun.getAnimation().setInspectFrames(List.of(7050, 7051, 7052));
        gun.getAnimation().setReloadFrames(List.of(7060, 7061, 7062));
        gun.getStats().setClipSize(30);
        gun.getStats().setFireRateTicks(2);
        gun.getStats().setReloadTicks(10);
        gun.getStats().setRange(48.0);
        weaponManager.saveWeapon(gun);
        return gun;
    }

    static final class FrameRecord {
        final int modelData;
        final int[] shaderColors;

        FrameRecord(int modelData, int[] shaderColors) {
            this.modelData = modelData;
            this.shaderColors = shaderColors != null ? Arrays.copyOf(shaderColors, shaderColors.length) : null;
        }
    }

    static final class RecordingAnimationEngine extends AnimationEngine {
        final List<FrameRecord> frames = new ArrayList<>();

        RecordingAnimationEngine(CookieCSGPlugin plugin, AdsManager adsManager) {
            super(plugin, adsManager);
        }

        @Override
        public void sendVisualFrame(Player player, ItemStack targetItem, WeaponDefinition weapon, int modelData, int[] shaderColors, int hotbarSlot) {
            frames.add(new FrameRecord(modelData, shaderColors));
            super.sendVisualFrame(player, targetItem, weapon, modelData, shaderColors, hotbarSlot);
        }

        FrameRecord lastFrame() {
            return frames.get(frames.size() - 1);
        }
    }

    static final class ShaderMockPlayer {
        final UUID uuid = UUID.randomUUID();
        final ItemStack[] slots = new ItemStack[9];
        int heldSlot = 0;
        long gameTime = 0L;
        boolean online = true;
        float yaw = 0f;
        float pitch = 0f;
        float walkSpeed = 0.2f;
        double moveSpeedBase = 0.1;
        final Map<NamespacedKey, AttributeModifier> moveSpeedMods = new LinkedHashMap<>();
        final Map<PotionEffectType, PotionEffect> potionEffects = new HashMap<>();
        final Map<String, Boolean> permissions = new HashMap<>();
        final List<String> messages = new ArrayList<>();
        final World world;
        final PlayerInventory inventory;
        final AttributeInstance moveSpeedAttr;
        final Player proxy;

        ShaderMockPlayer() {
            for (int i = 0; i < slots.length; i++) {
                slots[i] = new Stage2SmoothnessTest.Stage2ItemStack(Material.AIR, 0);
            }
            world = (World) Proxy.newProxyInstance(
                Stage3ShaderTest.class.getClassLoader(),
                new Class<?>[]{World.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getGameTime" -> gameTime;
                    default -> defaultVal(m.getReturnType());
                }
            );
            inventory = (PlayerInventory) Proxy.newProxyInstance(
                Stage3ShaderTest.class.getClassLoader(),
                new Class<?>[]{PlayerInventory.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getItemInMainHand" -> slots[heldSlot];
                    case "getItem" -> slots[(int) a[0]];
                    case "setItem" -> { slots[(int) a[0]] = (ItemStack) a[1]; yield null; }
                    case "getHeldItemSlot" -> heldSlot;
                    case "setHeldItemSlot" -> { heldSlot = (int) a[0]; yield null; }
                    default -> defaultVal(m.getReturnType());
                }
            );
            moveSpeedAttr = (AttributeInstance) Proxy.newProxyInstance(
                Stage3ShaderTest.class.getClassLoader(),
                new Class<?>[]{AttributeInstance.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getBaseValue", "getDefaultValue" -> moveSpeedBase;
                    case "setBaseValue" -> { moveSpeedBase = (double) a[0]; yield null; }
                    case "addModifier", "addTransientModifier" -> {
                        AttributeModifier mod = (AttributeModifier) a[0];
                        moveSpeedMods.put(mod.getKey(), mod);
                        yield null;
                    }
                    case "removeModifier" -> {
                        if (a[0] instanceof NamespacedKey nk) {
                            moveSpeedMods.remove(nk);
                        } else if (a[0] instanceof AttributeModifier mod) {
                            moveSpeedMods.remove(mod.getKey());
                        }
                        yield null;
                    }
                    case "getModifier" -> a[0] instanceof NamespacedKey nk ? moveSpeedMods.get(nk) : null;
                    case "getModifiers" -> List.copyOf(moveSpeedMods.values());
                    case "getValue" -> {
                        double add = 0.0;
                        double multBase = 1.0;
                        double multTotal = 1.0;
                        for (AttributeModifier mod : moveSpeedMods.values()) {
                            switch (mod.getOperation()) {
                                case ADD_NUMBER -> add += mod.getAmount();
                                case ADD_SCALAR -> multBase += mod.getAmount();
                                case MULTIPLY_SCALAR_1 -> multTotal *= (1.0 + mod.getAmount());
                            }
                        }
                        yield Math.max(0.0, (moveSpeedBase + add) * multBase * multTotal);
                    }
                    default -> defaultVal(m.getReturnType());
                }
            );
            proxy = (Player) Proxy.newProxyInstance(
                Stage3ShaderTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> uuid;
                    case "getName" -> "ShaderTester";
                    case "isOnline" -> online;
                    case "isDead" -> false;
                    case "isOnGround" -> true;
                    case "getWorld" -> world;
                    case "getInventory" -> inventory;
                    case "getLocation" -> new Location(world, 0, 64, 0, yaw, pitch);
                    case "getEyeLocation" -> new Location(world, 0, 65.62, 0, yaw, pitch);
                    case "getYaw" -> yaw;
                    case "getPitch" -> pitch;
                    case "setRotation" -> { yaw = (float) a[0]; pitch = (float) a[1]; yield null; }
                    case "getWalkSpeed" -> walkSpeed;
                    case "setWalkSpeed" -> {
                        walkSpeed = (float) a[0];
                        moveSpeedBase = Math.max(0.0, walkSpeed / 2.0);
                        yield null;
                    }
                    case "getAttribute" -> Attribute.MOVEMENT_SPEED.equals(a[0]) ? moveSpeedAttr : null;
                    case "getPotionEffect" -> potionEffects.get(a[0]);
                    case "addPotionEffect" -> {
                        PotionEffect pe = (PotionEffect) a[0];
                        potionEffects.put(pe.getType(), pe);
                        yield true;
                    }
                    case "removePotionEffect" -> { potionEffects.remove(a[0]); yield null; }
                    case "hasPermission" -> a != null && a.length == 1 && a[0] instanceof String perm && permissions.getOrDefault(perm, false);
                    case "sendMessage" -> {
                        if (a != null && a.length == 1 && a[0] instanceof String s) {
                            messages.add(s);
                        }
                        yield null;
                    }
                    case "equals" -> a[0] == p;
                    case "hashCode" -> uuid.hashCode();
                    default -> defaultVal(m.getReturnType());
                }
            );
        }
    }

    private static Unsafe getUnsafe() throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (Unsafe) f.get(null);
    }

    private static void setField(Object target, Class<?> owner, String name, Object value) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static void replaceBukkitServer(Server server) throws Exception {
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        serverField.set(null, server);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void installMockRegistryAccess() throws Exception {
        Class<?> holderClass = Class.forName("io.papermc.paper.registry.RegistryAccessHolder");
        Field instanceField = holderClass.getDeclaredField("INSTANCE");
        Unsafe unsafe = getUnsafe();
        Optional<?> current = (Optional<?>) unsafe.getObject(unsafe.staticFieldBase(instanceField), unsafe.staticFieldOffset(instanceField));
        if (current != null && current.isPresent()) {
            return;
        }
        Map<NamespacedKey, Object> itemTypeCache = new HashMap<>();
        Map<Class<?>, Registry<?>> registryCache = new HashMap<>();
        RegistryAccess mockAccess = (RegistryAccess) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{RegistryAccess.class},
            (proxy, method, args) -> {
                Object keyObj = args != null && args.length > 0 ? args[0] : null;
                Class<?> targetClass = keyObj instanceof Class<?> c ? c : Object.class;
                if (keyObj instanceof RegistryKey<?> rk) {
                    if (rk == RegistryKey.ITEM) {
                        targetClass = ItemType.class;
                    } else if (rk == RegistryKey.MOB_EFFECT) {
                        targetClass = PotionEffectType.class;
                    } else if (rk == RegistryKey.ATTRIBUTE) {
                        targetClass = Attribute.class;
                    }
                }
                Class<?> finalTarget = targetClass;
                return registryCache.computeIfAbsent(finalTarget, cls -> createMockRegistry(finalTarget, itemTypeCache));
            }
        );
        unsafe.putObject(unsafe.staticFieldBase(instanceField), unsafe.staticFieldOffset(instanceField), Optional.of(mockAccess));
    }

    private static void installMockServerBuildInfo() throws Exception {
        Class<?> holderClass = Class.forName("io.papermc.paper.ServerBuildInfo$1Holder");
        Field instanceField = holderClass.getDeclaredField("INSTANCE");
        Unsafe unsafe = getUnsafe();
        Optional<?> current = (Optional<?>) unsafe.getObject(unsafe.staticFieldBase(instanceField), unsafe.staticFieldOffset(instanceField));
        if (current != null && current.isPresent()) {
            return;
        }
        ServerBuildInfo mockInfo = (ServerBuildInfo) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{ServerBuildInfo.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "brandId" -> ServerBuildInfo.BRAND_PAPER_ID;
                case "brandName" -> "Paper-Stage3Test";
                case "minecraftVersionId", "minecraftVersionName" -> "1.21.4";
                case "asString" -> "Paper-1.21.4-Stage3Test";
                case "isBrandCompatible" -> true;
                case "buildNumber" -> OptionalInt.of(1);
                case "buildTime" -> java.time.Instant.now();
                case "gitBranch", "gitCommit" -> Optional.empty();
                default -> defaultVal(method.getReturnType());
            }
        );
        unsafe.putObject(unsafe.staticFieldBase(instanceField), unsafe.staticFieldOffset(instanceField), Optional.of(mockInfo));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Registry createMockRegistry(Class<?> targetClass, Map<NamespacedKey, Object> itemTypeCache) {
        Map<NamespacedKey, Object> keyedCache = new HashMap<>();
        return (Registry) Proxy.newProxyInstance(
            Stage3ShaderTest.class.getClassLoader(),
            new Class<?>[]{Registry.class},
            (proxy, method, args) -> {
                String name = method.getName();
                if ("get".equals(name) || "getOrThrow".equals(name)) {
                    NamespacedKey key = (NamespacedKey) args[0];
                    if (targetClass == ItemType.class) {
                        Material mat = Material.matchMaterial(key.getKey());
                        return itemTypeCache.computeIfAbsent(key, k -> Proxy.newProxyInstance(
                            Stage3ShaderTest.class.getClassLoader(),
                            new Class<?>[]{ItemType.class},
                            (ip, im, ia) -> switch (im.getName()) {
                                case "createItemStack" -> new Stage2SmoothnessTest.Stage2ItemStack(mat != null ? mat : Material.STONE, 1);
                                case "getKey" -> k;
                                case "asMaterial" -> mat;
                                case "getMaxStackSize" -> 64;
                                default -> defaultVal(im.getReturnType());
                            }
                        ));
                    }
                    if (!targetClass.isInterface()) {
                        return null;
                    }
                    return keyedCache.computeIfAbsent(key, k -> Proxy.newProxyInstance(
                        Stage3ShaderTest.class.getClassLoader(),
                        new Class<?>[]{targetClass},
                        (kp, km, ka) -> switch (km.getName()) {
                            case "getKey" -> k;
                            case "equals" -> ka[0] == kp;
                            case "hashCode" -> k.hashCode();
                            case "toString" -> k.toString();
                            default -> defaultVal(km.getReturnType());
                        }
                    ));
                }
                if ("iterator".equals(name)) {
                    return Collections.emptyIterator();
                }
                return defaultVal(method.getReturnType());
            }
        );
    }

    private static Object defaultVal(Class<?> rt) {
        if (rt == boolean.class) return false;
        if (rt == int.class) return 0;
        if (rt == long.class) return 0L;
        if (rt == float.class) return 0f;
        if (rt == double.class) return 0d;
        if (rt == byte.class) return (byte) 0;
        if (rt == short.class) return (short) 0;
        if (rt == char.class) return '\0';
        return null;
    }
}
