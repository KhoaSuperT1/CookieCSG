package com.cookie.csg.engine;

import com.cookie.csg.CookieCSGPlugin;
import com.cookie.csg.compat.VersionCompat;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

public class BulletVisualManager {

    public static final int DEFAULT_MAX_HOLES_PER_CLIENT = 28;
    public static final int MAX_SERVER_BULLET_HOLES = 512;
    public static final double HOLE_VIEW_DISTANCE = 48.0;

    private static final NamespacedKey TRACER_MODEL_KEY = new NamespacedKey("cookie_csg", "fx_bullet_tracer");
    private static final NamespacedKey HOLE_MODEL_KEY = new NamespacedKey("cookie_csg", "fx_bullet_hole");

    private final CookieCSGPlugin plugin;
    private final Map<UUID, ArrayDeque<BulletHoleEntry>> holesByViewer = new ConcurrentHashMap<>();
    private final Deque<BulletHoleEntry> allHoles = new ArrayDeque<>();
    private final Set<ItemDisplay> activeTracers = ConcurrentHashMap.newKeySet();
    private final AtomicLong sequence = new AtomicLong(0L);

    public BulletVisualManager(CookieCSGPlugin plugin) {
        this.plugin = plugin;
    }

    public static final class BulletHoleEntry {
        public final ItemDisplay display;
        public final Set<UUID> viewers;
        public final long sequenceId;
        private boolean removed;

        public BulletHoleEntry(ItemDisplay display, long sequenceId) {
            this.display = display;
            this.viewers = ConcurrentHashMap.newKeySet();
            this.sequenceId = sequenceId;
        }

        public boolean isRemoved() {
            return removed;
        }

        void markRemoved() {
            this.removed = true;
            if (display != null) {
                try {
                    display.remove();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static <T> List<T> pushWithFifoCap(Deque<T> deque, T entry, int maxSize) {
        List<T> evicted = new ArrayList<>();
        int cap = Math.max(0, maxSize);
        if (cap == 0) {
            evicted.add(entry);
            return evicted;
        }
        deque.addLast(entry);
        while (deque.size() > cap) {
            T old = deque.pollFirst();
            if (old != null) {
                evicted.add(old);
            }
        }
        return evicted;
    }

    public void registerHoleForViewer(UUID viewerId, BulletHoleEntry entry, Player viewerEntity, int maxPerClient) {
        if (viewerId == null || entry == null) {
            return;
        }
        int cap = Math.max(1, maxPerClient);
        ArrayDeque<BulletHoleEntry> deque = holesByViewer.computeIfAbsent(viewerId, k -> new ArrayDeque<>());
        List<BulletHoleEntry> evicted;
        synchronized (deque) {
            entry.viewers.add(viewerId);
            if (viewerEntity != null && entry.display != null && plugin != null) {
                try {
                    viewerEntity.showEntity(plugin, entry.display);
                } catch (Throwable ignored) {
                }
            }
            evicted = pushWithFifoCap(deque, entry, cap);
        }
        for (BulletHoleEntry old : evicted) {
            evictEntryFromViewer(viewerId, old, viewerEntity);
        }
    }

    private void evictEntryFromViewer(UUID viewerId, BulletHoleEntry old, Player viewerEntity) {
        if (old == null) {
            return;
        }
        old.viewers.remove(viewerId);
        if (viewerEntity != null && old.display != null && plugin != null) {
            try {
                viewerEntity.hideEntity(plugin, old.display);
            } catch (Throwable ignored) {
            }
        }
        if (old.viewers.isEmpty()) {
            old.markRemoved();
            synchronized (allHoles) {
                allHoles.remove(old);
            }
        }
    }

    public int getViewerHoleCount(UUID viewerId) {
        ArrayDeque<BulletHoleEntry> deque = holesByViewer.get(viewerId);
        if (deque == null) {
            return 0;
        }
        synchronized (deque) {
            return deque.size();
        }
    }

    public List<Long> getViewerHoleSequenceIds(UUID viewerId) {
        ArrayDeque<BulletHoleEntry> deque = holesByViewer.get(viewerId);
        if (deque == null) {
            return List.of();
        }
        synchronized (deque) {
            List<Long> ids = new ArrayList<>(deque.size());
            for (BulletHoleEntry e : deque) {
                ids.add(e.sequenceId);
            }
            return ids;
        }
    }

    public int getTotalTrackedHoles() {
        synchronized (allHoles) {
            return allHoles.size();
        }
    }

    public void trackGlobalEntryForTest(BulletHoleEntry entry) {
        synchronized (allHoles) {
            allHoles.addLast(entry);
        }
    }

    public void spawnBulletHole(World world, Vector hitPos, BlockFace face, Player shooter) {
        if (world == null || hitPos == null || face == null) {
            return;
        }
        if (plugin != null && !plugin.isBulletHolesEnabled()) {
            return;
        }
        int maxPerClient = plugin != null ? plugin.getMaxBulletHolesPerClient() : DEFAULT_MAX_HOLES_PER_CLIENT;
        if (maxPerClient <= 0) {
            return;
        }

        long seq = sequence.incrementAndGet();
        Vector normal = faceNormal(face);
        double offset = 0.006 + (seq % 7L) * 0.0006;
        Location loc = new Location(
            world,
            hitPos.getX() + normal.getX() * offset,
            hitPos.getY() + normal.getY() * offset,
            hitPos.getZ() + normal.getZ() * offset
        );

        Vector3f targetNormal = new Vector3f((float) normal.getX(), (float) normal.getY(), (float) normal.getZ()).normalize();
        Quaternionf alignRot = new Quaternionf().rotationTo(new Vector3f(0.0f, 0.0f, 1.0f), targetNormal);
        float rollAngle = (float) (ThreadLocalRandom.current().nextDouble() * Math.PI * 2.0);
        Quaternionf rollRot = new Quaternionf().set(new AxisAngle4f(rollAngle, targetNormal));
        Quaternionf finalRot = rollRot.mul(alignRot);

        ItemDisplay display;
        try {
            ItemStack holeItem = buildFxItem(HOLE_MODEL_KEY);
            display = world.spawn(loc, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.setShadowRadius(0.0f);
                d.setShadowStrength(0.0f);
                d.setViewRange(0.75f);
                d.setItemStack(holeItem);
                d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    finalRot,
                    new Vector3f(0.22f, 0.22f, 0.22f),
                    new Quaternionf()
                ));
            });
        } catch (Throwable ignored) {
            return;
        }
        if (display == null) {
            return;
        }

        BulletHoleEntry entry = new BulletHoleEntry(display, seq);
        double maxDistSq = HOLE_VIEW_DISTANCE * HOLE_VIEW_DISTANCE;
        List<Player> viewers = new ArrayList<>();
        try {
            for (Player p : world.getPlayers()) {
                if (p != null && p.isOnline() && p.getLocation().distanceSquared(loc) <= maxDistSq) {
                    viewers.add(p);
                }
            }
        } catch (Throwable ignored) {
        }
        if (shooter != null && shooter.isOnline() && world.equals(shooter.getWorld()) && !viewers.contains(shooter)) {
            viewers.add(shooter);
        }

        if (viewers.isEmpty()) {
            entry.markRemoved();
            return;
        }

        synchronized (allHoles) {
            List<BulletHoleEntry> globalEvicted = pushWithFifoCap(allHoles, entry, MAX_SERVER_BULLET_HOLES);
            for (BulletHoleEntry old : globalEvicted) {
                forceRemoveEntry(old);
            }
        }

        for (Player viewer : viewers) {
            registerHoleForViewer(viewer.getUniqueId(), entry, viewer, maxPerClient);
        }
    }

    public boolean spawnBulletTracer(Player shooter, Location muzzleLoc, Location hitLoc, Vector dir) {
        if (muzzleLoc == null || hitLoc == null || dir == null || muzzleLoc.getWorld() == null) {
            return false;
        }
        if (plugin != null && !plugin.isBulletTracersEnabled()) {
            return false;
        }
        double dist = muzzleLoc.distance(hitLoc);
        if (dist < 0.8) {
            return false;
        }
        Vector normDir = dir.clone();
        if (normDir.lengthSquared() < 1e-8) {
            return false;
        }
        normDir.normalize();

        float lengthScale = Math.min(1.8f, Math.max(0.45f, (float) (dist * 0.25)));
        Vector3f dirVec = new Vector3f((float) normDir.getX(), (float) normDir.getY(), (float) normDir.getZ()).normalize();
        Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0.0f, 0.0f, -1.0f), dirVec);

        ItemDisplay display;
        try {
            ItemStack tracerItem = buildFxItem(TRACER_MODEL_KEY);
            display = muzzleLoc.getWorld().spawn(muzzleLoc, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setShadowRadius(0.0f);
                d.setShadowStrength(0.0f);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                d.setViewRange(1.2f);
                d.setItemStack(tracerItem);
                d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    rot,
                    new Vector3f(1.0f, 1.0f, lengthScale),
                    new Quaternionf()
                ));
            });
        } catch (Throwable ignored) {
            return false;
        }
        if (display == null) {
            return false;
        }

        activeTracers.add(display);
        Vector3f travelDelta = new Vector3f(
            (float) (hitLoc.getX() - muzzleLoc.getX()),
            (float) (hitLoc.getY() - muzzleLoc.getY()),
            (float) (hitLoc.getZ() - muzzleLoc.getZ())
        );

        if (plugin != null) {
            try {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!display.isValid()) {
                        return;
                    }
                    display.setInterpolationDelay(0);
                    display.setInterpolationDuration(2);
                    display.setTransformation(new Transformation(
                        travelDelta,
                        rot,
                        new Vector3f(1.0f, 1.0f, lengthScale),
                        new Quaternionf()
                    ));
                }, 1L);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    activeTracers.remove(display);
                    try {
                        display.remove();
                    } catch (Throwable ignored) {
                    }
                }, 3L);
            } catch (Throwable ignored) {
                activeTracers.remove(display);
                try {
                    display.remove();
                } catch (Throwable ignored2) {
                }
                return false;
            }
        }
        return true;
    }

    public static void spawnFallbackTracer(World world, Location eyeLoc, Vector bulletDir, double maxTracerDist, boolean isAds) {
        if (world == null || eyeLoc == null || bulletDir == null) {
            return;
        }
        double tracerStart = isAds ? 2.4 : 1.6;
        double step = RaycastRecoilEngine.computeTracerStep(maxTracerDist);
        for (double d = tracerStart; d < maxTracerDist; d += step) {
            Location tracerPoint = eyeLoc.clone().add(bulletDir.clone().multiply(d));
            try {
                world.spawnParticle(Particle.CRIT, tracerPoint, 1, 0, 0, 0, 0, null, true);
            } catch (UnsupportedOperationException | AbstractMethodError ignored) {
                world.spawnParticle(Particle.CRIT, tracerPoint, 1, 0, 0, 0, 0);
            }
        }
    }

    public void cleanupPlayer(Player player) {
        if (player == null) {
            return;
        }
        cleanupPlayer(player.getUniqueId(), player);
    }

    public void cleanupPlayer(UUID viewerId, Player viewerEntity) {
        if (viewerId == null) {
            return;
        }
        ArrayDeque<BulletHoleEntry> deque = holesByViewer.remove(viewerId);
        if (deque == null) {
            return;
        }
        List<BulletHoleEntry> copy;
        synchronized (deque) {
            copy = new ArrayList<>(deque);
            deque.clear();
        }
        for (BulletHoleEntry entry : copy) {
            evictEntryFromViewer(viewerId, entry, viewerEntity);
        }
    }

    public void cleanupAll() {
        for (Map.Entry<UUID, ArrayDeque<BulletHoleEntry>> e : new ArrayList<>(holesByViewer.entrySet())) {
            ArrayDeque<BulletHoleEntry> deque = e.getValue();
            synchronized (deque) {
                deque.clear();
            }
        }
        holesByViewer.clear();
        List<BulletHoleEntry> holeCopy;
        synchronized (allHoles) {
            holeCopy = new ArrayList<>(allHoles);
            allHoles.clear();
        }
        for (BulletHoleEntry entry : holeCopy) {
            entry.viewers.clear();
            entry.markRemoved();
        }
        for (ItemDisplay tracer : new ArrayList<>(activeTracers)) {
            try {
                tracer.remove();
            } catch (Throwable ignored) {
            }
        }
        activeTracers.clear();
    }

    private void forceRemoveEntry(BulletHoleEntry old) {
        if (old == null) {
            return;
        }
        for (UUID viewerId : new ArrayList<>(old.viewers)) {
            ArrayDeque<BulletHoleEntry> dq = holesByViewer.get(viewerId);
            if (dq != null) {
                synchronized (dq) {
                    dq.remove(old);
                }
            }
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null && old.display != null && plugin != null) {
                try {
                    viewer.hideEntity(plugin, old.display);
                } catch (Throwable ignored) {
                }
            }
        }
        old.viewers.clear();
        old.markRemoved();
    }

    private static ItemStack buildFxItem(NamespacedKey modelKey) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setItemModel(modelKey);
            stack.setItemMeta(meta);
        }
        VersionCompat.applyDataComponentVisual(stack, modelKey, 0, null);
        return stack;
    }

    public static Vector faceNormal(BlockFace face) {
        if (face == null) {
            return new Vector(0.0, 0.0, 1.0);
        }
        Vector v = new Vector(face.getModX(), face.getModY(), face.getModZ());
        if (v.lengthSquared() < 1e-6) {
            return new Vector(0.0, 0.0, 1.0);
        }
        return v.normalize();
    }
}
