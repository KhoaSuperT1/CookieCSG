package com.cookie.csg;

import com.cookie.csg.engine.AdsManager;
import com.cookie.csg.engine.AnimationEngine;
import com.cookie.csg.engine.BulletVisualManager;
import com.cookie.csg.engine.PlayerWeaponState;
import com.cookie.csg.engine.RaycastRecoilEngine;
import com.cookie.csg.engine.ShaderSignal;
import com.cookie.csg.engine.WeaponState;
import com.cookie.csg.manager.WeaponManager;
import com.cookie.csg.model.FireMode;
import com.cookie.csg.model.WeaponAnimation;
import com.cookie.csg.model.WeaponDefinition;
import com.cookie.csg.model.WeaponMode;
import com.cookie.csg.model.WeaponType;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.UnsafeValues;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.misc.Unsafe;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

public class Stage4CombatFxSprintTest {

    @TempDir
    File tempDir;

    private Server previousServer;
    private Stage2SmoothnessTest.Stage2Scheduler scheduler;
    private CookieCSGPlugin plugin;
    private WeaponManager weaponManager;
    private AdsManager adsManager;
    private SprintRecordingEngine animationEngine;
    private RaycastRecoilEngine recoilEngine;
    private BulletVisualManager bulletVisualManager;
    private Stage4MockPlayer mockPlayer;

    @BeforeAll
    static void initPaperRegistries() throws Exception {
        Stage3ShaderTest.initPaperRegistries();
    }

    @BeforeEach
    void setUp() throws Exception {
        previousServer = Bukkit.getServer();
        scheduler = new Stage2SmoothnessTest.Stage2Scheduler();

        ItemFactory itemFactory = (ItemFactory) Proxy.newProxyInstance(
            Stage4CombatFxSprintTest.class.getClassLoader(),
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
            Stage4CombatFxSprintTest.class.getClassLoader(),
            new Class<?>[]{UnsafeValues.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "createEmptyStack" -> new Stage2SmoothnessTest.Stage2ItemStack(Material.AIR, 0);
                case "isSupportedApiVersion" -> true;
                default -> defaultVal(method.getReturnType());
            }
        );

        Logger logger = Logger.getLogger("Stage4Test");
        Server server = (Server) Proxy.newProxyInstance(
            Stage4CombatFxSprintTest.class.getClassLoader(),
            new Class<?>[]{Server.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getScheduler" -> scheduler.asBukkitScheduler();
                case "getCurrentTick" -> (int) scheduler.currentTick;
                case "getItemFactory" -> itemFactory;
                case "getUnsafe" -> unsafeValues;
                case "getLogger" -> logger;
                case "getPlayer" -> args != null && args.length == 1 && args[0] instanceof UUID id && id.equals(mockPlayer.uuid) ? mockPlayer.proxy : null;
                case "getOnlinePlayers" -> List.of(mockPlayer.proxy);
                case "getMinecraftVersion" -> "1.21.4";
                case "getVersion", "getBukkitVersion", "getName" -> "Paper-1.21.4-Stage4Test";
                case "isPrimaryThread" -> true;
                default -> defaultVal(method.getReturnType());
            }
        );
        replaceBukkitServer(server);

        Unsafe unsafe = getUnsafe();
        plugin = (CookieCSGPlugin) unsafe.allocateInstance(CookieCSGPlugin.class);
        weaponManager = new WeaponManager(new File(tempDir, "weapons"));
        adsManager = new AdsManager(plugin);
        animationEngine = new SprintRecordingEngine(plugin, adsManager);
        recoilEngine = new RaycastRecoilEngine(plugin);
        bulletVisualManager = new BulletVisualManager(plugin);

        setField(plugin, CookieCSGPlugin.class, "weaponManager", weaponManager);
        setField(plugin, CookieCSGPlugin.class, "adsManager", adsManager);
        setField(plugin, CookieCSGPlugin.class, "animationEngine", animationEngine);
        setField(plugin, CookieCSGPlugin.class, "recoilEngine", recoilEngine);
        setField(plugin, CookieCSGPlugin.class, "bulletVisualManager", bulletVisualManager);
        setField(plugin, CookieCSGPlugin.class, "rightClickFireForGuns", true);
        setField(plugin, CookieCSGPlugin.class, "holdToAds", false);
        setField(plugin, CookieCSGPlugin.class, "packetVisualsEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "recoilSmoothingEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "adsFovRampEnabled", false);
        setField(plugin, CookieCSGPlugin.class, "shaderEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "defaultPlayerShaderEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "bulletHolesEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "maxBulletHolesPerClient", 28);
        setField(plugin, CookieCSGPlugin.class, "bulletTracersEnabled", true);
        setField(plugin, CookieCSGPlugin.class, "playerShaderPreferences", new ConcurrentHashMap<>());
        setField(plugin, JavaPlugin.class, "dataFolder", tempDir);
        setField(plugin, JavaPlugin.class, "configFile", new File(tempDir, "config.yml"));
        setField(plugin, JavaPlugin.class, "logger", logger);
        setField(plugin, JavaPlugin.class, "classLoader", Stage4CombatFxSprintTest.class.getClassLoader());

        mockPlayer = new Stage4MockPlayer();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (bulletVisualManager != null) {
            bulletVisualManager.cleanupAll();
        }
        if (animationEngine != null) {
            animationEngine.cleanupAll();
        }
        if (adsManager != null) {
            adsManager.cleanupAll();
        }
        replaceBukkitServer(previousServer);
    }

    @Test
    void testBulletHolePerClient28FifoEvictionAndCleanup() {
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 1; i <= 29; i++) {
            List<Integer> ev = BulletVisualManager.pushWithFifoCap(q, i, 28);
            if (i <= 28) {
                assertTrue(ev.isEmpty());
            } else {
                assertEquals(List.of(1), ev);
            }
        }
        assertEquals(28, q.size());
        assertEquals(2, q.peekFirst());
        assertEquals(29, q.peekLast());

        UUID clientA = UUID.randomUUID();
        UUID clientB = UUID.randomUUID();

        for (long i = 1; i <= 50; i++) {
            BulletVisualManager.BulletHoleEntry entry = new BulletVisualManager.BulletHoleEntry(null, i);
            bulletVisualManager.trackGlobalEntryForTest(entry);
            bulletVisualManager.registerHoleForViewer(clientA, entry, null, 28);
            if (i > 40) {
                bulletVisualManager.registerHoleForViewer(clientB, entry, null, 28);
            }
        }

        assertEquals(28, bulletVisualManager.getViewerHoleCount(clientA));
        List<Long> idsA = bulletVisualManager.getViewerHoleSequenceIds(clientA);
        assertEquals(23L, idsA.get(0));
        assertEquals(50L, idsA.get(27));

        assertEquals(10, bulletVisualManager.getViewerHoleCount(clientB));
        assertEquals(41L, bulletVisualManager.getViewerHoleSequenceIds(clientB).get(0));

        bulletVisualManager.cleanupPlayer(clientA, null);
        assertEquals(0, bulletVisualManager.getViewerHoleCount(clientA));
        assertEquals(10, bulletVisualManager.getViewerHoleCount(clientB));
        assertEquals(10, bulletVisualManager.getTotalTrackedHoles());

        bulletVisualManager.cleanupPlayer(clientB, null);
        assertEquals(0, bulletVisualManager.getTotalTrackedHoles());
    }

    @Test
    void testPerpendicularSpreadFirstShotAccuracyAndSprayPattern() {
        Vector straightUp = new Vector(0.0, 1.0, 0.0);
        Vector[] basisUp = RaycastRecoilEngine.buildOrthonormalBasis(straightUp);
        assertEquals(0.0, basisUp[0].dot(straightUp), 1e-6);
        assertEquals(0.0, basisUp[1].dot(straightUp), 1e-6);
        assertEquals(0.0, basisUp[0].dot(basisUp[1]), 1e-6);

        Vector forward = new Vector(0.0, 0.0, -1.0);
        Vector[] basisFwd = RaycastRecoilEngine.buildOrthonormalBasis(forward);
        for (int i = 0; i < 64; i++) {
            Vector dir = RaycastRecoilEngine.sampleConeDirection(forward, basisFwd[0], basisFwd[1], 0.05);
            assertEquals(1.0, dir.length(), 1e-5);
            assertTrue(dir.angle(forward) <= 0.051);
        }

        assertEquals(0.0, RaycastRecoilEngine.applyFirstShotAccuracy(0.035, WeaponType.RIFLE, true, 0, true, false, false), 1e-9);
        assertEquals(0.0, RaycastRecoilEngine.applyFirstShotAccuracy(0.025, WeaponType.PISTOL, true, 0, true, false, false), 1e-9);
        assertEquals(0.0, RaycastRecoilEngine.applyFirstShotAccuracy(0.120, WeaponType.SNIPER, true, 0, true, false, false), 1e-9);
        assertEquals(0.035 * 0.15, RaycastRecoilEngine.applyFirstShotAccuracy(0.035, WeaponType.SMG, true, 0, true, false, false), 1e-6);
        assertEquals(0.035 * 0.30, RaycastRecoilEngine.applyFirstShotAccuracy(0.035, WeaponType.RIFLE, false, 0, true, false, false), 1e-6);
        assertEquals(0.035 * 0.30 * 0.65, RaycastRecoilEngine.applyFirstShotAccuracy(0.035, WeaponType.RIFLE, false, 0, true, false, true), 1e-6);
        assertEquals(0.035, RaycastRecoilEngine.applyFirstShotAccuracy(0.035, WeaponType.RIFLE, false, 3, true, false, false), 1e-6);
        assertEquals(0.035, RaycastRecoilEngine.applyFirstShotAccuracy(0.035, WeaponType.RIFLE, true, 0, false, false, false), 1e-6);
        assertEquals(0.090, RaycastRecoilEngine.applyFirstShotAccuracy(0.090, WeaponType.SHOTGUN, true, 0, true, false, false), 1e-6);

        float[] s0 = RaycastRecoilEngine.computeSprayPatternOffset(WeaponType.RIFLE, 0, 1.5, 0.5);
        float[] s5 = RaycastRecoilEngine.computeSprayPatternOffset(WeaponType.RIFLE, 5, 1.5, 0.5);
        float[] s10 = RaycastRecoilEngine.computeSprayPatternOffset(WeaponType.RIFLE, 10, 1.5, 0.5);
        assertEquals(0.0f, s0[0], 1e-5f);
        assertEquals(-1.5f, s0[1], 1e-5f);
        assertTrue(s5[0] > 0.0f && s5[1] < 0.0f);
        assertTrue(s10[0] < 0.0f && s10[1] < 0.0f);
        assertTrue(Math.abs(s10[1]) < Math.abs(s5[1]));
    }

    @Test
    void testAutoFireCancelsPendingRecoilRecovery() {
        WeaponDefinition rifle = createSprintRifle("auto_recoil");
        rifle.getRecoil().setVertical(1.5);
        rifle.getRecoil().setHorizontal(0.0);
        rifle.getStats().setFireRateTicks(2);
        rifle.getStats().setFireModes(List.of(FireMode.AUTO));
        rifle.getStats().setDefaultFireMode(FireMode.AUTO);
        weaponManager.saveWeapon(rifle);

        mockPlayer.slots[0] = weaponManager.buildItemStack(rifle);
        mockPlayer.heldSlot = 0;
        mockPlayer.pitch = 20.0f;
        PlayerWeaponState state = animationEngine.getOrCreateState(mockPlayer.uuid);
        state.setActiveWeaponId(rifle.getId());
        state.setAmmoInClip(rifle.getId(), 30);

        assertTrue(recoilEngine.executeFire(mockPlayer.proxy, rifle, false, FireMode.AUTO, false));
        float afterShot1 = mockPlayer.pitch;
        scheduler.advanceTicks(2);
        float beforeShot2 = mockPlayer.pitch;
        assertTrue(beforeShot2 < afterShot1);

        assertTrue(recoilEngine.executeFire(mockPlayer.proxy, rifle, false, FireMode.AUTO, true));
        float afterShot2 = mockPlayer.pitch;
        assertTrue(afterShot2 < beforeShot2);

        scheduler.advanceTicks(10);
        assertTrue(mockPlayer.pitch > afterShot2);
        assertTrue(mockPlayer.pitch < 20.0f);
    }

    @Test
    void testDeployHolsterPrimingUsesFirstDeployModelData() {
        WeaponDefinition rifle = createSprintRifle("deploy_prime");
        weaponManager.saveWeapon(rifle);
        ItemStack stack = weaponManager.buildItemStack(rifle);
        weaponManager.applyWeaponVisual(stack, rifle, rifle.getAnimation().getIdleModelData());
        assertEquals(100100, stack.getItemMeta().getCustomModelData());

        animationEngine.primeHolsteredSlot(mockPlayer.proxy, 2, stack, rifle);
        assertEquals(300001, stack.getItemMeta().getCustomModelData());

        animationEngine.frames.clear();
        animationEngine.primeHolsteredSlot(mockPlayer.proxy, 2, stack, rifle);
        assertEquals(300001, stack.getItemMeta().getCustomModelData());
    }

    @Test
    void testSprintLifecycleAndInstantCombatInterrupt() {
        WeaponDefinition rifle = createSprintRifle("sprint_rifle");
        weaponManager.saveWeapon(rifle);
        mockPlayer.slots[0] = weaponManager.buildItemStack(rifle);
        mockPlayer.heldSlot = 0;
        mockPlayer.sprinting = true;
        PlayerWeaponState state = animationEngine.getOrCreateState(mockPlayer.uuid);
        state.setActiveWeaponId(rifle.getId());

        animationEngine.frames.clear();
        animationEngine.startSprint(mockPlayer.proxy, rifle);
        assertEquals(WeaponState.SPRINTING, state.getCurrentState());
        assertEquals(300101, animationEngine.lastFrame().modelData);
        assertNotNull(animationEngine.lastFrame().shaderColors);
        assertEquals(ShaderSignal.Mode.SPRINT, ShaderSignal.decodeMode(animationEngine.lastFrame().shaderColors[0]));

        scheduler.advanceTicks(1);
        assertEquals(300102, animationEngine.lastFrame().modelData);
        scheduler.advanceTicks(1);
        assertEquals(300111, animationEngine.lastFrame().modelData);
        scheduler.advanceTicks(2);
        assertEquals(300113, animationEngine.lastFrame().modelData);
        scheduler.advanceTicks(1);
        assertEquals(300111, animationEngine.lastFrame().modelData);

        mockPlayer.sprinting = false;
        scheduler.advanceTicks(1);
        assertEquals(WeaponState.IDLE, state.getCurrentState());
        assertEquals(300121, animationEngine.lastFrame().modelData);
        scheduler.advanceTicks(1);
        assertEquals(300122, animationEngine.lastFrame().modelData);
        scheduler.advanceTicks(1);
        assertEquals(100100, animationEngine.lastFrame().modelData);

        mockPlayer.sprinting = true;
        animationEngine.startSprint(mockPlayer.proxy, rifle);
        assertEquals(WeaponState.SPRINTING, state.getCurrentState());
        state.setLastFireTime(0L);
        assertTrue(recoilEngine.executeFire(mockPlayer.proxy, rifle, false, FireMode.AUTO, false));
        assertNotEquals(WeaponState.SPRINTING, state.getCurrentState());
    }

    @Test
    void testSprintYamlRoundTrip() {
        WeaponDefinition rifle = createSprintRifle("yaml_sprint");
        weaponManager.saveWeapon(rifle);

        WeaponManager reloaded = new WeaponManager(new File(tempDir, "weapons"));
        reloaded.loadWeapons();
        WeaponDefinition loaded = reloaded.getWeapon("yaml_sprint");
        assertNotNull(loaded);
        assertTrue(loaded.getAnimation().hasRunAnimation());
        assertEquals(List.of(300101, 300102), loaded.getAnimation().getRunStartFrames());
        assertEquals(List.of(300111, 300112, 300113), loaded.getAnimation().getRunFrames());
        assertEquals(List.of(300121, 300122), loaded.getAnimation().getRunEndFrames());
        assertEquals(1, loaded.getAnimation().getRunTickRate());
        assertEquals("yaml_sprint_run_start_1", loaded.getAnimation().resolveModelKey("yaml_sprint", WeaponType.RIFLE, 300101));
        assertEquals("yaml_sprint_run_2", loaded.getAnimation().resolveModelKey("yaml_sprint", WeaponType.RIFLE, 300112));
        assertEquals("yaml_sprint_run_end_1", loaded.getAnimation().resolveModelKey("yaml_sprint", WeaponType.RIFLE, 300121));
        assertEquals("yaml_sprint", reloaded.getWeaponId(reloaded.buildItemStack(loaded)));
    }

    private WeaponDefinition createSprintRifle(String id) {
        WeaponDefinition def = weaponManager.createWeapon(id, WeaponType.RIFLE, WeaponMode.MODEL);
        WeaponAnimation anim = def.getAnimation();
        anim.setIdleModelData(100100);
        anim.setDeployModelData(300001);
        anim.setDeployFrames(List.of(300001, 300002, 300003));
        anim.setDeployTicks(3);
        anim.setFireFrames(List.of(300011, 300012, 300013));
        anim.setRunStartFrames(List.of(300101, 300102));
        anim.setRunFrames(List.of(300111, 300112, 300113));
        anim.setRunEndFrames(List.of(300121, 300122));
        anim.setRunTickRate(1);
        return def;
    }

    private static final class FrameEvent {
        final int modelData;
        final int[] shaderColors;

        FrameEvent(int modelData, int[] shaderColors) {
            this.modelData = modelData;
            this.shaderColors = shaderColors != null ? shaderColors.clone() : null;
        }
    }

    private static final class SprintRecordingEngine extends AnimationEngine {
        final List<FrameEvent> frames = new ArrayList<>();

        SprintRecordingEngine(CookieCSGPlugin plugin, AdsManager adsManager) {
            super(plugin, adsManager);
        }

        @Override
        public void sendVisualFrame(Player player, ItemStack targetItem, WeaponDefinition weapon, int modelData, int[] shaderColors, int hotbarSlot) {
            frames.add(new FrameEvent(modelData, shaderColors));
            super.sendVisualFrame(player, targetItem, weapon, modelData, shaderColors, hotbarSlot);
        }

        FrameEvent lastFrame() {
            return frames.get(frames.size() - 1);
        }
    }

    private static final class Stage4MockPlayer {
        final UUID uuid = UUID.randomUUID();
        final ItemStack[] slots = new ItemStack[9];
        final Map<String, Boolean> perms = new HashMap<>();
        int heldSlot = 0;
        float yaw = 0.0f;
        float pitch = 0.0f;
        boolean sprinting = false;
        boolean sneaking = false;
        boolean onGround = true;
        final org.bukkit.World world;
        final PlayerInventory inventory;
        final Player proxy;

        Stage4MockPlayer() {
            world = (org.bukkit.World) Proxy.newProxyInstance(
                Stage4CombatFxSprintTest.class.getClassLoader(),
                new Class<?>[]{org.bukkit.World.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getGameTime" -> 100L;
                    case "getPlayers" -> List.of();
                    case "getName" -> "world";
                    default -> defaultVal(m.getReturnType());
                }
            );
            for (int i = 0; i < slots.length; i++) {
                slots[i] = new Stage2SmoothnessTest.Stage2ItemStack(Material.AIR, 0);
            }
            inventory = (PlayerInventory) Proxy.newProxyInstance(
                Stage4CombatFxSprintTest.class.getClassLoader(),
                new Class<?>[]{PlayerInventory.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getHeldItemSlot" -> heldSlot;
                    case "setHeldItemSlot" -> {
                        heldSlot = (Integer) a[0];
                        yield null;
                    }
                    case "getItemInMainHand" -> slots[heldSlot];
                    case "setItemInMainHand" -> {
                        slots[heldSlot] = (ItemStack) a[0];
                        yield null;
                    }
                    case "getItem" -> slots[(Integer) a[0]];
                    case "setItem" -> {
                        slots[(Integer) a[0]] = (ItemStack) a[1];
                        yield null;
                    }
                    default -> defaultVal(m.getReturnType());
                }
            );
            proxy = (Player) Proxy.newProxyInstance(
                Stage4CombatFxSprintTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> uuid;
                    case "getName" -> "Stage4Tester";
                    case "isOnline" -> true;
                    case "isDead" -> false;
                    case "isSprinting" -> sprinting;
                    case "isSneaking" -> sneaking;
                    case "isOnGround" -> onGround;
                    case "getInventory" -> inventory;
                    case "getYaw" -> yaw;
                    case "getPitch" -> pitch;
                    case "setRotation" -> {
                        yaw = (Float) a[0];
                        pitch = (Float) a[1];
                        yield null;
                    }
                    case "getEyeLocation", "getLocation" -> new org.bukkit.Location(world, 0, 64, 0, yaw, pitch);
                    case "getWorld" -> world;
                    case "hasPermission" -> perms.getOrDefault(String.valueOf(a[0]), true);
                    case "equals" -> p == a[0];
                    case "hashCode" -> uuid.hashCode();
                    default -> defaultVal(m.getReturnType());
                }
            );
        }
    }

    private static void replaceBukkitServer(Server server) throws Exception {
        Field field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(null, server);
    }

    private static void setField(Object target, Class<?> cls, String name, Object value) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Unsafe getUnsafe() throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (Unsafe) f.get(null);
    }

    private static Object defaultVal(Class<?> rt) {
        if (rt == boolean.class) {
            return false;
        }
        if (rt == int.class) {
            return 0;
        }
        if (rt == long.class) {
            return 0L;
        }
        if (rt == float.class) {
            return 0.0f;
        }
        if (rt == double.class) {
            return 0.0d;
        }
        if (rt == byte.class) {
            return (byte) 0;
        }
        if (rt == short.class) {
            return (short) 0;
        }
        if (rt == char.class) {
            return '\0';
        }
        return null;
    }
}
