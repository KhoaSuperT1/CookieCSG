package com.cookie.csg;

import com.cookie.csg.compat.VersionCompat;
import com.cookie.csg.engine.AdsManager;
import com.cookie.csg.engine.AnimationEngine;
import com.cookie.csg.engine.PlayerWeaponState;
import com.cookie.csg.engine.RaycastRecoilEngine;
import com.cookie.csg.engine.WeaponState;
import com.cookie.csg.manager.WeaponManager;
import com.cookie.csg.model.FireMode;
import com.cookie.csg.model.WeaponDefinition;
import com.cookie.csg.model.WeaponMode;
import com.cookie.csg.model.WeaponType;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import io.papermc.paper.ServerBuildInfo;
import io.papermc.paper.persistence.PersistentDataContainerView;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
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
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

public class Stage2SmoothnessTest {

    @TempDir
    File tempDir;

    private Server previousServer;
    private Stage2Scheduler scheduler;
    private Map<UUID, Player> onlinePlayers;
    private CookieCSGPlugin plugin;
    private WeaponManager weaponManager;
    private AdsManager adsManager;
    private AnimationEngine animationEngine;
    private RaycastRecoilEngine recoilEngine;
    private MockPlayer mockPlayer;

    @BeforeAll
    static void initPaperRegistries() throws Exception {
        installMockRegistryAccess();
        installMockServerBuildInfo();
    }

    @BeforeEach
    void setUp() throws Exception {
        previousServer = Bukkit.getServer();
        scheduler = new Stage2Scheduler();
        onlinePlayers = new HashMap<>();

        ItemFactory itemFactory = (ItemFactory) Proxy.newProxyInstance(
            Stage2SmoothnessTest.class.getClassLoader(),
            new Class<?>[]{ItemFactory.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getItemMeta" -> Stage2MetaState.newProxy();
                case "isApplicable" -> true;
                case "equals" -> args[0] == args[1];
                case "asMetaFor" -> args[0] instanceof ItemMeta m ? m.clone() : Stage2MetaState.newProxy();
                default -> defaultVal(method.getReturnType());
            }
        );

        UnsafeValues unsafeValues = (UnsafeValues) Proxy.newProxyInstance(
            Stage2SmoothnessTest.class.getClassLoader(),
            new Class<?>[]{UnsafeValues.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "createEmptyStack" -> new Stage2ItemStack(Material.AIR, 0);
                case "isSupportedApiVersion" -> true;
                default -> defaultVal(method.getReturnType());
            }
        );

        Logger logger = Logger.getLogger("Stage2Test");
        Server server = (Server) Proxy.newProxyInstance(
            Stage2SmoothnessTest.class.getClassLoader(),
            new Class<?>[]{Server.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getScheduler" -> scheduler.asBukkitScheduler();
                case "getCurrentTick" -> (int) scheduler.currentTick;
                case "getItemFactory" -> itemFactory;
                case "getUnsafe" -> unsafeValues;
                case "getLogger" -> logger;
                case "getPlayer" -> args != null && args.length == 1 && args[0] instanceof UUID id ? onlinePlayers.get(id) : null;
                case "getOnlinePlayers" -> new ArrayList<>(onlinePlayers.values());
                case "getVersion", "getBukkitVersion", "getName" -> "Paper-1.21.4-Stage2Test";
                case "isPrimaryThread" -> true;
                default -> defaultVal(method.getReturnType());
            }
        );
        replaceBukkitServer(server);

        Unsafe unsafe = getUnsafe();
        plugin = (CookieCSGPlugin) unsafe.allocateInstance(CookieCSGPlugin.class);
        weaponManager = new WeaponManager(new File(tempDir, "weapons"));
        adsManager = new AdsManager(plugin);
        animationEngine = new AnimationEngine(plugin, adsManager);
        recoilEngine = new RaycastRecoilEngine(plugin);

        setField(plugin, "weaponManager", weaponManager);
        setField(plugin, "adsManager", adsManager);
        setField(plugin, "animationEngine", animationEngine);
        setField(plugin, "recoilEngine", recoilEngine);
        setField(plugin, "rightClickFireForGuns", false);
        setField(plugin, "holdToAds", true);
        setField(plugin, "holdAdsReleaseMs", 350L);
        setField(plugin, "packetVisualsEnabled", true);
        setField(plugin, "recoilSmoothingEnabled", true);
        setField(plugin, "adsFovRampEnabled", true);

        mockPlayer = new MockPlayer();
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
    void testConfigDefaultsIncludeSmoothnessFlags() {
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
        assertTrue(cfg.getBoolean("smoothness.packet-visuals", false));
        assertTrue(cfg.getBoolean("smoothness.recoil-smoothing", false));
        assertTrue(cfg.getBoolean("smoothness.ads-fov-ramp", false));
    }

    @Test
    void testSingleItemModelResolutionAndYamlRoundTrip() throws Exception {
        WeaponDefinition legacy = weaponManager.createWeapon("legacy_rifle", WeaponType.RIFLE, WeaponMode.MODEL);
        legacy.getAnimation().setIdleModelData(1000);
        legacy.getAnimation().setFireFrames(List.of(1001, 1002, 1003));
        legacy.getAnimation().setInspectFrames(List.of(1010, 1011));
        legacy.getAnimation().setSingleItemModel(false);
        weaponManager.saveWeapon(legacy);

        WeaponDefinition single = weaponManager.createWeapon("modern_rifle", WeaponType.RIFLE, WeaponMode.MODEL);
        single.getAnimation().setIdleModelData(2000);
        single.getAnimation().setFireFrames(List.of(2001, 2002, 2003));
        single.getAnimation().setInspectFrames(List.of(2010, 2011));
        single.getAnimation().setSingleItemModel(true);
        weaponManager.saveWeapon(single);

        String legacyYaml = Files.readString(new File(weaponManager.getWeaponsFolder(), "legacy_rifle.yml").toPath());
        String singleYaml = Files.readString(new File(weaponManager.getWeaponsFolder(), "modern_rifle.yml").toPath());
        assertFalse(legacyYaml.contains("single-item-model"));
        assertTrue(singleYaml.contains("single-item-model: true"));

        WeaponManager reloaded = new WeaponManager(weaponManager.getWeaponsFolder());
        reloaded.loadWeapons();
        WeaponDefinition loadedLegacy = reloaded.getWeapon("legacy_rifle");
        WeaponDefinition loadedSingle = reloaded.getWeapon("modern_rifle");

        assertFalse(loadedLegacy.getAnimation().isSingleItemModel());
        assertTrue(loadedSingle.getAnimation().isSingleItemModel());

        assertEquals(new NamespacedKey("cookie_csg", "legacy_rifle"), reloaded.resolveItemModel(loadedLegacy, 1000));
        assertEquals(new NamespacedKey("cookie_csg", "legacy_rifle_fire_2"), reloaded.resolveItemModel(loadedLegacy, 1002));
        assertEquals(new NamespacedKey("cookie_csg", "legacy_rifle_inspect_1"), reloaded.resolveItemModel(loadedLegacy, 1010));

        assertEquals(new NamespacedKey("cookie_csg", "modern_rifle"), reloaded.resolveItemModel(loadedSingle, 2000));
        assertEquals(new NamespacedKey("cookie_csg", "modern_rifle"), reloaded.resolveItemModel(loadedSingle, 2001));
        assertEquals(new NamespacedKey("cookie_csg", "modern_rifle"), reloaded.resolveItemModel(loadedSingle, 2002));
        assertEquals(new NamespacedKey("cookie_csg", "modern_rifle"), reloaded.resolveItemModel(loadedSingle, 2010));
    }

    @Test
    void testVersionCompatGracefulFallbackAndVisualFrameCopy() {
        WeaponDefinition gun = createTestRifle("compat_rifle");
        ItemStack built = weaponManager.buildItemStack(gun);
        assertEquals(3000, built.getItemMeta().getCustomModelData());
        assertEquals(new NamespacedKey("cookie_csg", "compat_rifle"), built.getItemMeta().getItemModel());

        ItemStack copy = weaponManager.buildVisualFrameCopy(built, gun, 3002, new int[]{0xFF5500, 0x00FFAA});
        assertNotNull(copy);
        assertNotSame(built, copy);
        assertEquals(3000, built.getItemMeta().getCustomModelData());
        assertEquals(3002, copy.getItemMeta().getCustomModelData());
        assertEquals(new NamespacedKey("cookie_csg", "compat_rifle"), copy.getItemMeta().getItemModel());
        assertTrue(copy.getItemMeta().getPersistentDataContainer().has(weaponManager.getWeaponIdKey(), PersistentDataType.STRING));

        assertFalse(VersionCompat.applyDataComponentVisual(copy, new NamespacedKey("cookie_csg", "compat_rifle"), 3003, new int[]{0x112233}));
        assertEquals(3003, copy.getItemMeta().getCustomModelData());
        assertFalse(VersionCompat.sendMainHandVisualPacket(mockPlayer.proxy, copy));
        assertFalse(VersionCompat.sendRelativeRotationPacket(mockPlayer.proxy, 0.5f, -1.0f));
    }

    @Test
    void testRecoilScheduleSumRecoveryAndSmoothedExecution() {
        float[][] schedule = RaycastRecoilEngine.computeRecoilSchedule(1.0f, -2.0f);
        assertEquals(3, schedule.length);

        float kickYaw = schedule[0][0] + schedule[1][0] + schedule[2][0];
        float kickPitch = schedule[0][1] + schedule[1][1] + schedule[2][1];
        assertEquals(1.0f, kickYaw, 1e-5f);
        assertEquals(-2.0f, kickPitch, 1e-5f);
        assertEquals(0.62f, schedule[0][0], 1e-5f);
        assertEquals(0.28f, schedule[1][0], 1e-5f);
        assertEquals(0.10f, schedule[2][0], 1e-5f);

        float[][] recovery = RaycastRecoilEngine.computeRecoverySchedule(1.0f, -2.0f);
        assertEquals(4, recovery.length);
        float recYaw = recovery[0][0] + recovery[1][0] + recovery[2][0] + recovery[3][0];
        float recPitch = recovery[0][1] + recovery[1][1] + recovery[2][1] + recovery[3][1];
        assertEquals(-0.55f, recYaw, 1e-5f);
        assertEquals(1.10f, recPitch, 1e-5f);

        WeaponDefinition rifle = createTestRifle("recoil_rifle");
        rifle.getRecoil().setVertical(2.0);
        rifle.getRecoil().setHorizontal(0.0);
        rifle.getStats().setFireModes(List.of(FireMode.SEMI_AUTO));
        rifle.getStats().setDefaultFireMode(FireMode.SEMI_AUTO);
        weaponManager.saveWeapon(rifle);

        mockPlayer.slots[0] = weaponManager.buildItemStack(rifle);
        mockPlayer.heldSlot = 0;
        mockPlayer.pitch = 10.0f;
        mockPlayer.yaw = 0.0f;
        PlayerWeaponState state = animationEngine.getOrCreateState(mockPlayer.uuid);
        state.setActiveWeaponId(rifle.getId());
        state.setAmmoInClip(rifle.getId(), 30);

        assertTrue(recoilEngine.executeFire(mockPlayer.proxy, rifle, false, FireMode.SEMI_AUTO, false));
        double expectedKick = 2.0 * 0.68;
        assertEquals(10.0f - (float) (expectedKick * 0.62), mockPlayer.pitch, 1e-3f);
        scheduler.advanceTicks(1);
        assertEquals(10.0f - (float) (expectedKick * 0.90), mockPlayer.pitch, 1e-3f);
        scheduler.advanceTicks(1);
        assertEquals(10.0f - (float) (expectedKick * 1.00), mockPlayer.pitch, 1e-3f);
        scheduler.advanceTicks(2);
        assertTrue(mockPlayer.pitch > 10.0f - (float) expectedKick);
        scheduler.advanceTicks(4);
        assertEquals(10.0f - (float) (expectedKick * 0.45), mockPlayer.pitch, 1e-3f);

        mockPlayer.pitch = 0.0f;
        state.setLastFireTime(0L);
        assertTrue(recoilEngine.executeFire(mockPlayer.proxy, rifle, false, FireMode.SEMI_AUTO, false));
        float pitchAfterSwitch = mockPlayer.pitch;
        mockPlayer.heldSlot = 1;
        mockPlayer.slots[1] = new Stage2ItemStack(Material.AIR, 0);
        scheduler.advanceTicks(10);
        assertEquals(pitchAfterSwitch, mockPlayer.pitch, 1e-5f);
    }

    @Test
    void testMidAdsReversalContinuityAndSteppedFovRamp() {
        assertEquals(0, AnimationEngine.computeAdsStartIndex(false, true, 0.0, 4));
        assertEquals(0, AnimationEngine.computeAdsStartIndex(true, false, 1.0, 3));
        assertEquals(2, AnimationEngine.computeAdsStartIndex(false, true, 0.67, 4));
        assertEquals(2, AnimationEngine.computeAdsStartIndex(true, false, 0.20, 3));
        assertEquals(0, AnimationEngine.computeAdsStartIndex(true, false, 0.80, 3));

        WeaponDefinition rifle = createTestRifle("ads_rifle");
        rifle.getAds().setZoomLevel(2);
        weaponManager.saveWeapon(rifle);
        mockPlayer.slots[0] = weaponManager.buildItemStack(rifle);
        mockPlayer.heldSlot = 0;

        PlayerWeaponState state = animationEngine.getOrCreateState(mockPlayer.uuid);
        state.setActiveWeaponId(rifle.getId());

        adsManager.setAiming(mockPlayer.proxy, rifle, true);
        float targetWalk = AdsManager.computeZoomWalkSpeed(2, mockPlayer.moveSpeedAttr.getValue());
        float walkTick0 = mockPlayer.walkSpeed;
        double progressAtTick0 = state.getAdsProgress();
        assertTrue(progressAtTick0 > 0.0 && progressAtTick0 < 1.0);
        assertNotEquals(targetWalk, walkTick0, 1e-3f);

        scheduler.advanceTicks(1);
        float walkTick1 = mockPlayer.walkSpeed;
        double progressAtTick1 = state.getAdsProgress();
        assertTrue(progressAtTick1 > progressAtTick0);
        assertTrue(walkTick1 > walkTick0 && walkTick1 < targetWalk);

        adsManager.setAiming(mockPlayer.proxy, rifle, false);
        int reverseCmd = mockPlayer.slots[0].getItemMeta().getCustomModelData();
        assertNotEquals(rifle.getAnimation().getAdsOutFrames().get(0), reverseCmd);
        assertEquals(rifle.getAnimation().getAdsOutFrames().get(1), reverseCmd);

        scheduler.advanceTicks(5);
        assertEquals(0.0, state.getAdsProgress(), 1e-6);
        assertEquals(0.2f, mockPlayer.walkSpeed, 1e-4f);
        assertTrue(mockPlayer.moveSpeedMods.isEmpty());

        WeaponDefinition sniper = createTestRifle("ramp_sniper");
        sniper.getAds().setZoomLevel(4);
        weaponManager.saveWeapon(sniper);
        mockPlayer.slots[0] = weaponManager.buildItemStack(sniper);
        adsManager.setAiming(mockPlayer.proxy, sniper, true);
        assertTrue(Float.isFinite(mockPlayer.walkSpeed) && mockPlayer.walkSpeed != 0.0f);
        for (int t = 0; t < 4; t++) {
            scheduler.stepOneTick();
            assertTrue(Float.isFinite(mockPlayer.walkSpeed) && mockPlayer.walkSpeed != 0.0f);
        }
        adsManager.cleanup(mockPlayer.proxy);
        assertEquals(0.2f, mockPlayer.walkSpeed, 1e-4f);
        assertTrue(mockPlayer.moveSpeedMods.isEmpty());
    }

    @Test
    void testPostCooldownInterruptGuardPreservesInspectAndReload() {
        WeaponDefinition shotgun = createTestRifle("guard_shotgun");
        shotgun.setType(WeaponType.SHOTGUN);
        shotgun.getStats().setFireRateTicks(6);
        shotgun.getAnimation().setReloadIntroFrames(List.of(4101, 4102));
        shotgun.getAnimation().setReloadLoopFrames(List.of(4201, 4202));
        shotgun.getAnimation().setReloadEndFrames(List.of(4301));
        shotgun.getAnimation().setReloadIntroTicks(2);
        shotgun.getAnimation().setReloadLoopTicks(4);
        shotgun.getAnimation().setReloadEndTicks(2);
        weaponManager.saveWeapon(shotgun);

        mockPlayer.slots[0] = weaponManager.buildItemStack(shotgun);
        mockPlayer.heldSlot = 0;
        PlayerWeaponState state = animationEngine.getOrCreateState(mockPlayer.uuid);
        state.setActiveWeaponId(shotgun.getId());
        state.setAmmoInClip(shotgun.getId(), 2);

        animationEngine.startInspect(mockPlayer.proxy, shotgun);
        assertEquals(WeaponState.INSPECTING, state.getCurrentState());
        state.setLastFireTime(System.currentTimeMillis());
        state.setLastFireTick(scheduler.currentTick);
        int inspectCmd = mockPlayer.slots[0].getItemMeta().getCustomModelData();

        assertFalse(recoilEngine.executeFire(mockPlayer.proxy, shotgun, false, FireMode.AUTO, false));
        assertEquals(WeaponState.INSPECTING, state.getCurrentState());
        assertEquals(inspectCmd, mockPlayer.slots[0].getItemMeta().getCustomModelData());

        animationEngine.playReloadAnimation(mockPlayer.proxy, shotgun);
        assertEquals(WeaponState.RELOADING, state.getCurrentState());
        state.setLastFireTime(System.currentTimeMillis());
        state.setLastFireTick(scheduler.currentTick);
        int reloadCmd = mockPlayer.slots[0].getItemMeta().getCustomModelData();

        assertFalse(recoilEngine.executeFire(mockPlayer.proxy, shotgun, false, FireMode.AUTO, false));
        assertEquals(WeaponState.RELOADING, state.getCurrentState());
        assertEquals(reloadCmd, mockPlayer.slots[0].getItemMeta().getCustomModelData());

        scheduler.advanceTicks(6);
        assertTrue(recoilEngine.executeFire(mockPlayer.proxy, shotgun, false, FireMode.AUTO, false));
        assertEquals(WeaponState.FIRING, state.getCurrentState());
    }

    @Test
    void testTracerReductionAndAutoFireCyclesPastFirstTwoFrames() {
        assertEquals(3.2, RaycastRecoilEngine.TRACER_STEP_BLOCKS, 1e-6);
        assertEquals(3, RaycastRecoilEngine.computeTracerRayCount(8));
        assertEquals(1, RaycastRecoilEngine.computeTracerRayCount(1));

        int shotgunParticles = RaycastRecoilEngine.countTracerParticlesForShot(WeaponType.SHOTGUN, 48.0, false);
        assertEquals(45, shotgunParticles);
        int legacyShotgunParticles = 8 * 29;
        assertTrue(shotgunParticles < legacyShotgunParticles / 4);

        List<Integer> observedStarts = new ArrayList<>();
        int last = 0;
        observedStarts.add(last);
        for (int shot = 0; shot < 6; shot++) {
            int nextStart = AnimationEngine.computeNextFireStartIndex(last, 6, true);
            observedStarts.add(nextStart);
            last = Math.min(5, nextStart + 1);
        }
        Set<Integer> unique = new HashSet<>(observedStarts);
        assertTrue(unique.size() >= 4);
        assertTrue(unique.contains(3));
        assertTrue(unique.contains(5));

        WeaponDefinition autoGun = createTestRifle("cycle_rifle");
        autoGun.getAnimation().setFireFrames(List.of(5001, 5002, 5003, 5004, 5005, 5006));
        autoGun.getAnimation().setFireTickRate(1);
        weaponManager.saveWeapon(autoGun);
        mockPlayer.slots[0] = weaponManager.buildItemStack(autoGun);
        mockPlayer.heldSlot = 0;
        Set<Integer> rendered = new HashSet<>();
        animationEngine.playFireAnimation(mockPlayer.proxy, autoGun, false, false);
        rendered.add(mockPlayer.slots[0].getItemMeta().getCustomModelData());
        scheduler.advanceTicks(1);
        rendered.add(mockPlayer.slots[0].getItemMeta().getCustomModelData());
        animationEngine.playFireAnimation(mockPlayer.proxy, autoGun, false, true);
        rendered.add(mockPlayer.slots[0].getItemMeta().getCustomModelData());
        scheduler.advanceTicks(1);
        rendered.add(mockPlayer.slots[0].getItemMeta().getCustomModelData());
        animationEngine.playFireAnimation(mockPlayer.proxy, autoGun, false, true);
        rendered.add(mockPlayer.slots[0].getItemMeta().getCustomModelData());
        assertTrue(rendered.contains(5003));
        assertTrue(rendered.contains(5005));
    }

    @Test
    void testDeployTickRateRespectedWhenNotCompressed() {
        WeaponDefinition gun = createTestRifle("deploy_rifle");
        gun.getAnimation().setDeployFrames(List.of(6001, 6002, 6003, 6004));
        gun.getAnimation().setDeployTickRate(2);
        gun.getAnimation().setDeployTicks(8);
        weaponManager.saveWeapon(gun);

        mockPlayer.slots[0] = weaponManager.buildItemStack(gun);
        mockPlayer.heldSlot = 0;
        animationEngine.startDeploy(mockPlayer.proxy, gun, mockPlayer.slots[0], 0);
        assertEquals(6001, mockPlayer.slots[0].getItemMeta().getCustomModelData());
        scheduler.advanceTicks(1);
        assertEquals(6001, mockPlayer.slots[0].getItemMeta().getCustomModelData());
        scheduler.advanceTicks(1);
        assertEquals(6002, mockPlayer.slots[0].getItemMeta().getCustomModelData());
        scheduler.advanceTicks(2);
        assertEquals(6003, mockPlayer.slots[0].getItemMeta().getCustomModelData());
        scheduler.advanceTicks(2);
        assertEquals(6004, mockPlayer.slots[0].getItemMeta().getCustomModelData());
        scheduler.advanceTicks(3);
        assertEquals(3000, mockPlayer.slots[0].getItemMeta().getCustomModelData());
    }

    private WeaponDefinition createTestRifle(String id) {
        WeaponDefinition gun = weaponManager.createWeapon(id, WeaponType.RIFLE, WeaponMode.MODEL);
        gun.getAnimation().setSingleItemModel(true);
        gun.getAnimation().setIdleModelData(3000);
        gun.getAnimation().setDeployFrames(List.of(3001, 3002));
        gun.getAnimation().setDeployTicks(4);
        gun.getAnimation().setAdsInFrames(List.of(3010, 3011, 3012, 3013));
        gun.getAnimation().setAdsModelData(3020);
        gun.getAnimation().setAdsOutFrames(List.of(3021, 3022, 3023));
        gun.getAnimation().setAdsFireFrames(List.of(3030, 3031, 3032, 3033));
        gun.getAnimation().setFireFrames(List.of(3040, 3041, 3042, 3043, 3044, 3045));
        gun.getAnimation().setInspectFrames(List.of(3050, 3051, 3052, 3053));
        gun.getAnimation().setReloadFrames(List.of(3060, 3061, 3062, 3063));
        gun.getStats().setClipSize(30);
        gun.getStats().setFireRateTicks(2);
        gun.getStats().setRange(48.0);
        weaponManager.saveWeapon(gun);
        return gun;
    }

    private static Unsafe getUnsafe() throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (Unsafe) f.get(null);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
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
            Stage2SmoothnessTest.class.getClassLoader(),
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
            Stage2SmoothnessTest.class.getClassLoader(),
            new Class<?>[]{ServerBuildInfo.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "brandId" -> ServerBuildInfo.BRAND_PAPER_ID;
                case "brandName" -> "Paper-Stage2Test";
                case "minecraftVersionId", "minecraftVersionName" -> "1.21.4";
                case "asString" -> "Paper-1.21.4-Stage2Test";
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
            Stage2SmoothnessTest.class.getClassLoader(),
            new Class<?>[]{Registry.class},
            (proxy, method, args) -> {
                String name = method.getName();
                if ("get".equals(name) || "getOrThrow".equals(name)) {
                    NamespacedKey key = (NamespacedKey) args[0];
                    if (targetClass == ItemType.class) {
                        Material mat = Material.matchMaterial(key.getKey());
                        return itemTypeCache.computeIfAbsent(key, k -> Proxy.newProxyInstance(
                            Stage2SmoothnessTest.class.getClassLoader(),
                            new Class<?>[]{ItemType.class},
                            (ip, im, ia) -> switch (im.getName()) {
                                case "createItemStack" -> new Stage2ItemStack(mat != null ? mat : Material.STONE, 1);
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
                        Stage2SmoothnessTest.class.getClassLoader(),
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

    static final class MockPlayer {
        final UUID uuid = UUID.randomUUID();
        final ItemStack[] slots = new ItemStack[9];
        int heldSlot = 0;
        float yaw = 0f;
        float pitch = 0f;
        float walkSpeed = 0.2f;
        double moveSpeedBase = 0.1;
        final Map<NamespacedKey, AttributeModifier> moveSpeedMods = new LinkedHashMap<>();
        final Map<PotionEffectType, PotionEffect> potionEffects = new HashMap<>();
        final World world;
        final PlayerInventory inventory;
        final AttributeInstance moveSpeedAttr;
        final Player proxy;

        MockPlayer() {
            for (int i = 0; i < slots.length; i++) {
                slots[i] = new Stage2ItemStack(Material.AIR, 0);
            }
            world = (World) Proxy.newProxyInstance(
                Stage2SmoothnessTest.class.getClassLoader(),
                new Class<?>[]{World.class},
                (p, m, a) -> defaultVal(m.getReturnType())
            );
            inventory = (PlayerInventory) Proxy.newProxyInstance(
                Stage2SmoothnessTest.class.getClassLoader(),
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
                Stage2SmoothnessTest.class.getClassLoader(),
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
                Stage2SmoothnessTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> uuid;
                    case "isOnline" -> true;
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
                    case "equals" -> a[0] == p;
                    case "hashCode" -> uuid.hashCode();
                    default -> defaultVal(m.getReturnType());
                }
            );
        }
    }

    static final class Stage2Scheduler {
        long currentTick = 0;
        private int nextTaskId = 1;
        private final PriorityQueue<Stage2Task> queue = new PriorityQueue<>(
            Comparator.comparingLong((Stage2Task t) -> t.runAt).thenComparingInt(t -> t.id)
        );

        void stepOneTick() {
            currentTick++;
            while (!queue.isEmpty() && queue.peek().runAt <= currentTick) {
                Stage2Task task = queue.poll();
                if (task.cancelled) {
                    continue;
                }
                task.runnable.run();
                if (!task.cancelled && task.period > 0) {
                    task.runAt = currentTick + task.period;
                    queue.add(task);
                }
            }
        }

        void advanceTicks(int ticks) {
            for (int i = 0; i < ticks; i++) {
                stepOneTick();
            }
        }

        private BukkitTask schedule(Plugin owner, Runnable r, long delay, long period) {
            Stage2Task task = new Stage2Task(nextTaskId++, owner, r, currentTick + Math.max(0L, delay), period);
            queue.add(task);
            return task;
        }

        BukkitScheduler asBukkitScheduler() {
            return (BukkitScheduler) Proxy.newProxyInstance(
                Stage2SmoothnessTest.class.getClassLoader(),
                new Class<?>[]{BukkitScheduler.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "runTask" -> schedule((Plugin) args[0], (Runnable) args[1], 0L, 0L);
                    case "runTaskLater" -> schedule((Plugin) args[0], (Runnable) args[1], (long) args[2], 0L);
                    case "runTaskTimer" -> schedule((Plugin) args[0], (Runnable) args[1], (long) args[2], (long) args[3]);
                    default -> defaultVal(method.getReturnType());
                }
            );
        }

        static final class Stage2Task implements BukkitTask {
            final int id;
            final Plugin owner;
            final Runnable runnable;
            long runAt;
            final long period;
            boolean cancelled = false;

            Stage2Task(int id, Plugin owner, Runnable runnable, long runAt, long period) {
                this.id = id;
                this.owner = owner;
                this.runnable = runnable;
                this.runAt = runAt;
                this.period = period;
            }

            @Override public int getTaskId() { return id; }
            @Override public Plugin getOwner() { return owner; }
            @Override public boolean isSync() { return true; }
            @Override public boolean isCancelled() { return cancelled; }
            @Override public void cancel() { cancelled = true; }
        }
    }

    static final class Stage2ItemStack extends ItemStack {
        private Material type;
        private int amount;
        private Stage2MetaState metaState;

        Stage2ItemStack(Material type, int amount) {
            super();
            this.type = type != null ? type : Material.AIR;
            this.amount = amount;
        }

        @Override public Material getType() { return type; }
        @Override public void setType(Material type) { this.type = type; }
        @Override public int getAmount() { return amount; }
        @Override public void setAmount(int amount) { this.amount = amount; }
        @Override public boolean isEmpty() { return type == Material.AIR || amount <= 0; }
        @Override public boolean hasItemMeta() { return type != Material.AIR && metaState != null; }

        @Override
        public ItemMeta getItemMeta() {
            if (type == Material.AIR) {
                return null;
            }
            return metaState != null ? metaState.copy().asProxy() : Stage2MetaState.newProxy();
        }

        @Override
        public boolean setItemMeta(ItemMeta meta) {
            if (meta == null) {
                this.metaState = null;
                return true;
            }
            this.metaState = Stage2MetaState.fromMeta(meta).copy();
            return true;
        }

        @Override
        public boolean editMeta(Consumer<? super ItemMeta> consumer) {
            ItemMeta meta = getItemMeta();
            if (meta == null) {
                return false;
            }
            consumer.accept(meta);
            return setItemMeta(meta);
        }

        @Override
        public PersistentDataContainerView getPersistentDataContainer() {
            return metaState != null ? metaState.pdc : new Stage2Pdc();
        }

        @Override
        public ItemStack clone() {
            Stage2ItemStack copy = new Stage2ItemStack(type, amount);
            copy.metaState = metaState != null ? metaState.copy() : null;
            return copy;
        }
    }

    static final class Stage2MetaState {
        String displayName;
        List<String> lore;
        Integer customModelData;
        NamespacedKey itemModel;
        boolean unbreakable;
        final Set<ItemFlag> flags = EnumSet.noneOf(ItemFlag.class);
        final Map<Attribute, List<AttributeModifier>> attrs = new LinkedHashMap<>();
        final Stage2Pdc pdc = new Stage2Pdc();

        static ItemMeta newProxy() {
            return new Stage2MetaState().asProxy();
        }

        static Stage2MetaState fromMeta(ItemMeta meta) {
            Stage2MetaState s = new Stage2MetaState();
            if (meta.hasDisplayName()) s.displayName = meta.getDisplayName();
            if (meta.hasLore()) s.lore = meta.getLore();
            if (meta.hasCustomModelData()) s.customModelData = meta.getCustomModelData();
            if (meta.hasItemModel()) s.itemModel = meta.getItemModel();
            s.unbreakable = meta.isUnbreakable();
            s.flags.addAll(meta.getItemFlags());
            if (meta.hasAttributeModifiers() && meta.getAttributeModifiers() != null) {
                for (Map.Entry<Attribute, AttributeModifier> e : meta.getAttributeModifiers().entries()) {
                    s.attrs.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(e.getValue());
                }
            }
            if (meta.getPersistentDataContainer() instanceof Stage2Pdc p) {
                s.pdc.data.putAll(p.data);
            }
            return s;
        }

        Stage2MetaState copy() {
            Stage2MetaState c = new Stage2MetaState();
            c.displayName = displayName;
            c.lore = lore != null ? new ArrayList<>(lore) : null;
            c.customModelData = customModelData;
            c.itemModel = itemModel;
            c.unbreakable = unbreakable;
            c.flags.addAll(flags);
            for (Map.Entry<Attribute, List<AttributeModifier>> e : attrs.entrySet()) {
                c.attrs.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
            c.pdc.data.putAll(pdc.data);
            return c;
        }

        @SuppressWarnings("unchecked")
        ItemMeta asProxy() {
            return (ItemMeta) Proxy.newProxyInstance(
                Stage2SmoothnessTest.class.getClassLoader(),
                new Class<?>[]{ItemMeta.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hasDisplayName", "hasCustomName" -> displayName != null;
                    case "getDisplayName" -> displayName != null ? displayName : "";
                    case "setDisplayName" -> { displayName = (String) args[0]; yield null; }
                    case "hasLore" -> lore != null && !lore.isEmpty();
                    case "getLore" -> lore != null ? new ArrayList<>(lore) : null;
                    case "setLore" -> { lore = args[0] != null ? new ArrayList<>((List<String>) args[0]) : null; yield null; }
                    case "hasCustomModelData" -> customModelData != null;
                    case "getCustomModelData" -> customModelData != null ? customModelData : 0;
                    case "setCustomModelData" -> { customModelData = (Integer) args[0]; yield null; }
                    case "hasItemModel" -> itemModel != null;
                    case "getItemModel" -> itemModel;
                    case "setItemModel" -> { itemModel = (NamespacedKey) args[0]; yield null; }
                    case "isUnbreakable" -> unbreakable;
                    case "setUnbreakable" -> { unbreakable = (boolean) args[0]; yield null; }
                    case "addItemFlags" -> { Collections.addAll(flags, (ItemFlag[]) args[0]); yield null; }
                    case "getItemFlags" -> EnumSet.copyOf(flags);
                    case "hasItemFlag" -> flags.contains(args[0]);
                    case "hasAttributeModifiers" -> !attrs.isEmpty();
                    case "getAttributeModifiers" -> {
                        if (args != null && args.length == 1 && args[0] instanceof Attribute attr) {
                            List<AttributeModifier> list = attrs.get(attr);
                            yield list != null ? new ArrayList<>(list) : null;
                        }
                        Multimap<Attribute, AttributeModifier> all = ArrayListMultimap.create();
                        for (Map.Entry<Attribute, List<AttributeModifier>> e : attrs.entrySet()) {
                            if (args != null && args.length == 1 && args[0] instanceof EquipmentSlot slot) {
                                for (AttributeModifier mod : e.getValue()) {
                                    if (mod.getSlotGroup().test(slot)) {
                                        all.put(e.getKey(), mod);
                                    }
                                }
                            } else {
                                all.putAll(e.getKey(), e.getValue());
                            }
                        }
                        yield all;
                    }
                    case "addAttributeModifier" -> {
                        attrs.computeIfAbsent((Attribute) args[0], k -> new ArrayList<>()).add((AttributeModifier) args[1]);
                        yield true;
                    }
                    case "getPersistentDataContainer" -> pdc;
                    case "clone" -> copy().asProxy();
                    case "serialize" -> Map.of();
                    default -> defaultVal(method.getReturnType());
                }
            );
        }
    }

    static final class Stage2Pdc implements PersistentDataContainer {
        final Map<NamespacedKey, Object> data = new HashMap<>();

        @Override public <P, C> void set(NamespacedKey key, PersistentDataType<P, C> type, C value) { data.put(key, value); }
        @Override public <P, C> boolean has(NamespacedKey key, PersistentDataType<P, C> type) { return data.containsKey(key); }
        @Override public boolean has(NamespacedKey key) { return data.containsKey(key); }
        @Override @SuppressWarnings("unchecked") public <P, C> C get(NamespacedKey key, PersistentDataType<P, C> type) { return (C) data.get(key); }
        @Override public <P, C> C getOrDefault(NamespacedKey key, PersistentDataType<P, C> type, C defaultValue) {
            return has(key, type) ? get(key, type) : defaultValue;
        }
        @Override public Set<NamespacedKey> getKeys() { return data.keySet(); }
        @Override public void remove(NamespacedKey key) { data.remove(key); }
        @Override public boolean isEmpty() { return data.isEmpty(); }
        @Override public PersistentDataAdapterContext getAdapterContext() { return null; }
        @Override public byte[] serializeToBytes() { return new byte[0]; }
        @Override public void readFromBytes(byte[] bytes, boolean clear) {}
        @Override public void copyTo(PersistentDataContainer other, boolean replace) {}
    }
}
