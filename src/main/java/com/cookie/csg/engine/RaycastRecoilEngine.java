package com.cookie.csg.engine;

import com.cookie.csg.CookieCSGPlugin;
import com.cookie.csg.compat.VersionCompat;
import com.cookie.csg.manager.WeaponManager;
import com.cookie.csg.model.FireMode;
import com.cookie.csg.model.WeaponDefinition;
import com.cookie.csg.model.WeaponType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class RaycastRecoilEngine {

    static final int RECOIL_TELEPORT_ID = VersionCompat.RECOIL_TELEPORT_ID;
    public static final double TRACER_STEP_BLOCKS = 3.2;
    public static final double MAX_TRACER_RANGE = 160.0;
    public static final int MAX_SHOTGUN_TRACER_RAYS = 3;
    public static final float[] KICK_WEIGHTS = {0.62f, 0.28f, 0.10f};
    public static final float[] RECOVERY_WEIGHTS = {0.35f, 0.30f, 0.20f, 0.15f};
    public static final float RECOVERY_RATIO = 0.55f;
    private static final float[] SPRAY_HORIZONTAL_TABLE = {
        0.0f, 0.08f, -0.10f, 0.18f,
        0.55f, 0.85f, 1.00f, 0.70f, 0.15f, -0.60f,
        -1.05f, -0.95f, -0.40f, 0.50f, 1.00f, 0.85f
    };
    private static final float[] SPRAY_VERTICAL_TABLE = {
        1.00f, 1.05f, 1.02f, 0.96f,
        0.88f, 0.78f, 0.68f, 0.58f, 0.48f, 0.40f,
        0.34f, 0.30f, 0.28f, 0.26f, 0.28f, 0.30f
    };

    private final CookieCSGPlugin plugin;
    private int lastSeenServerTick = Integer.MIN_VALUE;
    private boolean serverTickAdvancing = false;

    public RaycastRecoilEngine(CookieCSGPlugin plugin) {
        this.plugin = plugin;
    }

    public void executeFire(Player player, WeaponDefinition weapon, boolean isAds) {
        executeFire(player, weapon, isAds, null, false);
    }

    public boolean executeFire(Player player, WeaponDefinition weapon, boolean isAds, FireMode fireMode, boolean scheduledShot) {
        if (player == null || weapon == null) {
            return false;
        }

        PlayerWeaponState state = plugin.getAnimationEngine().getOrCreateState(player.getUniqueId());
        if (state.getCurrentState() == WeaponState.DRAWING) {
            return false;
        }
        if (state.getCurrentState() == WeaponState.RELOADING && !plugin.getAnimationEngine().canInterruptReloadForFire(state, weapon)) {
            return false;
        }

        FireMode effectiveMode = fireMode != null ? fireMode : state.getFireMode(weapon);
        int baseRate = Math.max(1, weapon.getStats().getFireRateTicks());
        int requiredTicks = switch (effectiveMode != null ? effectiveMode : FireMode.AUTO) {
            case SINGLE -> Math.max(baseRate, 5);
            case SEMI_AUTO -> baseRate;
            case AUTO -> baseRate;
        };
        long fireDelayMs = requiredTicks * 50L;
        long now = System.currentTimeMillis();
        int currentTick = Bukkit.getCurrentTick();
        if (lastSeenServerTick != Integer.MIN_VALUE && currentTick != lastSeenServerTick) {
            serverTickAdvancing = true;
        }
        lastSeenServerTick = currentTick;

        boolean useTickGate = serverTickAdvancing && state.getLastFireTick() >= 0L;
        if (useTickGate) {
            if (currentTick - state.getLastFireTick() < requiredTicks) {
                return false;
            }
        } else if (scheduledShot) {
            long minAllowed = Math.max(0L, fireDelayMs - 15L);
            if (now - state.getLastFireTime() < minAllowed) {
                return false;
            }
        } else if (now - state.getLastFireTime() < fireDelayMs) {
            return false;
        }

        if (state.getCurrentState() == WeaponState.RELOADING || state.getCurrentState() == WeaponState.INSPECTING || state.getCurrentState() == WeaponState.SPRINTING) {
            state.interrupt();
        }
        state.cancelRecoilRecovery();
        state.setLastFireTime(now);
        state.setLastFireTick(currentTick);

        state.setActiveWeaponId(weapon.getId());
        int clipSize = weapon.getStats().getClipSize();
        int currentAmmo = state.getAmmoInClip(weapon.getId(), clipSize);
        if (currentAmmo <= 0) {
            if (weapon.getAudio() != null && weapon.getAudio().getEmpty() != null && !weapon.getAudio().getEmpty().isEmpty()) {
                player.playSound(player.getLocation(), WeaponManager.resolveSoundKey(weapon.getAudio().getEmpty()), 1.0f, 1.0f);
            } else {
                player.playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 1.0f, 1.8f);
            }
            plugin.getAnimationEngine().playReloadAnimation(player, weapon);
            return false;
        }

        int remainingAmmo = currentAmmo - 1;
        state.setAmmoInClip(weapon.getId(), remainingAmmo);
        String modeSuffix = effectiveMode != null ? "  |  [" + effectiveMode.getDisplayName() + "]" : "";
        player.sendActionBar(Component.text("✦ " + remainingAmmo + " / " + weapon.getStats().getMaxAmmo() + modeSuffix, NamedTextColor.GOLD));

        double modeSpreadMult;
        double modeVertRecoilMult;
        double modeHorizRecoilMult;
        int shotIndex;
        if (effectiveMode == FireMode.SINGLE || effectiveMode == FireMode.SEMI_AUTO) {
            shotIndex = 0;
            state.setConsecutiveShots(0);
            state.setLastShotForSpreadMs(now);
            modeSpreadMult = 0.60;
            modeVertRecoilMult = 0.68;
            modeHorizRecoilMult = 0.60;
        } else {
            int shots = (now - state.getLastShotForSpreadMs() <= 350L) ? state.getConsecutiveShots() + 1 : 0;
            shotIndex = shots;
            state.setConsecutiveShots(shots);
            state.setLastShotForSpreadMs(now);
            modeSpreadMult = 1.0 + Math.min(0.65, shots * 0.06);
            modeVertRecoilMult = 1.08 + Math.min(0.25, shots * 0.02);
            modeHorizRecoilMult = 1.10;
        }

        int pelletCount = (weapon.getType() == WeaponType.SHOTGUN) ? 8 : 1;
        int tracerRayCount = computeTracerRayCount(pelletCount);

        double baseSpread = weapon.getRecoil().getSpread();
        if (weapon.getType() == WeaponType.SNIPER && !isAds) {
            baseSpread = 0.15;
        }

        double adsSpreadMultiplier = isAds ? (weapon.getAdsConfig() != null ? weapon.getAdsConfig().getSpreadMultiplier() : 0.15) : 1.0;
        double sprintMultiplier = player.isSprinting() ? weapon.getRecoil().getSprintSpreadMultiplier() : 1.0;
        double airMultiplier = (!player.isOnGround()) ? 3.5 : 1.0;
        double rawTotalSpread = baseSpread * adsSpreadMultiplier * sprintMultiplier * airMultiplier * modeSpreadMult;
        double totalSpread = applyFirstShotAccuracy(
            rawTotalSpread,
            weapon.getType(),
            isAds,
            shotIndex,
            player.isOnGround(),
            player.isSprinting(),
            player.isSneaking()
        );

        double range = weapon.getStats().getRange() > 0 ? weapon.getStats().getRange() : 64.0;
        Location eyeLoc = player.getEyeLocation();
        Vector forward = eyeLoc.getDirection().clone();
        if (forward.lengthSquared() < 1e-8) {
            forward = new Vector(0.0, 0.0, 1.0);
        }
        forward.normalize();
        Vector[] basis = buildOrthonormalBasis(forward);
        Vector right = basis[0];
        Vector up = basis[1];
        Location muzzleLoc = eyeLoc.clone().add(forward.clone().multiply(isAds ? 0.9 : 0.85)).add(0.0, -0.08, 0.0);

        Map<LivingEntity, Double> damageByVictim = new LinkedHashMap<>();
        Map<LivingEntity, Boolean> headshotByVictim = new LinkedHashMap<>();
        Map<LivingEntity, Location> hitLocationByVictim = new LinkedHashMap<>();

        for (int i = 0; i < pelletCount; i++) {
            Vector bulletDir = sampleConeDirection(forward, right, up, totalSpread);

            RayTraceResult result = player.getWorld().rayTrace(eyeLoc, bulletDir, range, FluidCollisionMode.NEVER, true, 0.15, entity -> !entity.equals(player) && entity instanceof LivingEntity living && !living.isDead());

            if (i < tracerRayCount) {
                double effectiveMaxTracer = Math.min(range, MAX_TRACER_RANGE);
                double rawTracerDist = result != null ? result.getHitPosition().distance(eyeLoc.toVector()) : effectiveMaxTracer;
                double maxTracerDist = Math.min(rawTracerDist, effectiveMaxTracer);
                Location tracerEnd = eyeLoc.clone().add(bulletDir.clone().multiply(maxTracerDist));
                boolean spawnedModel = plugin != null
                    && plugin.getBulletVisualManager() != null
                    && plugin.getBulletVisualManager().spawnBulletTracer(player, muzzleLoc, tracerEnd, bulletDir);
                if (!spawnedModel) {
                    BulletVisualManager.spawnFallbackTracer(player.getWorld(), eyeLoc, bulletDir, maxTracerDist, isAds);
                }
            }

            if (result != null) {
                Vector hitPos = result.getHitPosition();
                if (result.getHitEntity() instanceof LivingEntity victim) {
                    Location victimLoc = victim.getLocation();
                    double victimHeight = victim.getHeight() > 0.0 ? victim.getHeight() : 1.8;
                    double headThreshold = victimHeight >= 1.75 ? 1.45 : Math.max(0.35, victimHeight * 0.78);
                    boolean isHeadshot = (hitPos.getY() - victimLoc.getY() >= headThreshold);

                    double baseDamage = weapon.getStats().getDamage();
                    double finalDamage = isHeadshot ? (baseDamage * weapon.getStats().getHeadshotMultiplier()) : baseDamage;
                    damageByVictim.merge(victim, finalDamage, Double::sum);
                    if (isHeadshot) {
                        headshotByVictim.put(victim, true);
                    } else {
                        headshotByVictim.putIfAbsent(victim, false);
                    }
                    hitLocationByVictim.put(victim, new Location(victim.getWorld(), hitPos.getX(), hitPos.getY(), hitPos.getZ()));
                } else if (result.getHitBlock() != null) {
                    Block hitBlock = result.getHitBlock();
                    Location blockHitLoc = new Location(hitBlock.getWorld(), hitPos.getX(), hitPos.getY(), hitPos.getZ());
                    player.getWorld().spawnParticle(Particle.BLOCK, blockHitLoc, 6, 0.08, 0.08, 0.08, 0.0, hitBlock.getBlockData(), true);
                    if (plugin != null && plugin.getBulletVisualManager() != null && result.getHitBlockFace() != null) {
                        plugin.getBulletVisualManager().spawnBulletHole(hitBlock.getWorld(), hitPos, result.getHitBlockFace(), player);
                    }
                }
            }
        }

        for (Map.Entry<LivingEntity, Double> entry : damageByVictim.entrySet()) {
            LivingEntity victim = entry.getKey();
            double totalDamage = entry.getValue();
            plugin.applyWeaponDamage(player, victim, totalDamage, true);
            boolean isHeadshot = Boolean.TRUE.equals(headshotByVictim.get(victim));
            Location hitLocation = hitLocationByVictim.get(victim);
            if (hitLocation != null) {
                if (isHeadshot) {
                    spawnParticleForced(victim.getWorld(), Particle.CRIT, hitLocation, 20, 0.2, 0.2, 0.2, 0.1, null);
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.6f);
                } else {
                    spawnParticleForced(victim.getWorld(), Particle.DAMAGE_INDICATOR, hitLocation, 5, 0.1, 0.1, 0.1, 0.05, null);
                }
            }
        }

        if (isAds) {
            player.getWorld().spawnParticle(Particle.FLAME, muzzleLoc, 1, 0.02, 0.02, 0.02, 0.0);
        } else {
            player.getWorld().spawnParticle(Particle.FLAME, muzzleLoc, 2, 0.02, 0.02, 0.02, 0.0);
            player.getWorld().spawnParticle(Particle.SMOKE, muzzleLoc, 1, 0.02, 0.02, 0.02, 0.0);
        }

        if (weapon.getAudio() != null && weapon.getAudio().getShoot() != null && !weapon.getAudio().getShoot().isEmpty()) {
            player.playSound(player.getLocation(), WeaponManager.resolveSoundKey(weapon.getAudio().getShoot()), 1.0f, 1.0f);
        } else {
            player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.8f);
        }

        double recoilMultiplier = isAds ? (weapon.getAdsConfig() != null ? weapon.getAdsConfig().getRecoilMultiplier() : 0.6) : 1.0;
        double vRecoil = weapon.getRecoil().getVertical() * recoilMultiplier * modeVertRecoilMult;
        double hRecoil = weapon.getRecoil().getHorizontal() * recoilMultiplier * modeHorizRecoilMult;
        float[] patternDelta = computeSprayPatternOffset(weapon.getType(), shotIndex, vRecoil, hRecoil);
        double jitterYaw = (ThreadLocalRandom.current().nextDouble() - 0.5) * 0.35 * hRecoil;

        float deltaYaw = patternDelta[0] + (float) jitterYaw;
        float deltaPitch = patternDelta[1];
        applyRecoil(player, state, weapon, deltaYaw, deltaPitch, requiredTicks);

        plugin.getAnimationEngine().playFireAnimation(player, weapon, isAds, scheduledShot, AnimationEngine.computeFireStrength(vRecoil));
        return true;
    }

    public static Vector[] buildOrthonormalBasis(Vector forward) {
        Vector fwd = forward.clone().normalize();
        Vector refUp = Math.abs(fwd.getY()) > 0.99 ? new Vector(1.0, 0.0, 0.0) : new Vector(0.0, 1.0, 0.0);
        Vector right = fwd.clone().crossProduct(refUp);
        if (right.lengthSquared() < 1e-8) {
            right = new Vector(1.0, 0.0, 0.0);
        } else {
            right.normalize();
        }
        Vector up = right.clone().crossProduct(fwd).normalize();
        return new Vector[]{right, up};
    }

    public static Vector sampleConeDirection(Vector forward, Vector right, Vector up, double spreadRadius) {
        if (spreadRadius <= 1e-9) {
            return forward.clone().normalize();
        }
        double r = Math.sqrt(ThreadLocalRandom.current().nextDouble()) * spreadRadius;
        double theta = ThreadLocalRandom.current().nextDouble() * Math.PI * 2.0;
        return forward.clone()
            .add(right.clone().multiply(r * Math.cos(theta)))
            .add(up.clone().multiply(r * Math.sin(theta)))
            .normalize();
    }

    public static double applyFirstShotAccuracy(double rawSpread, WeaponType type, boolean isAds, int shotIndex, boolean onGround, boolean sprinting, boolean sneaking) {
        if (rawSpread <= 0.0) {
            return 0.0;
        }
        double crouchMult = sneaking ? 0.65 : 1.0;
        boolean firstShot = shotIndex == 0 && onGround && !sprinting;
        if (!firstShot) {
            return rawSpread * crouchMult;
        }
        if (isAds) {
            if (type == WeaponType.RIFLE || type == WeaponType.PISTOL || type == WeaponType.SNIPER) {
                return 0.0;
            }
            if (type == WeaponType.SMG) {
                return rawSpread * 0.15;
            }
            return rawSpread * crouchMult;
        }
        if (type == WeaponType.SHOTGUN) {
            return rawSpread * crouchMult;
        }
        return rawSpread * 0.30 * crouchMult;
    }

    public static float[] computeSprayPatternOffset(WeaponType type, int shotIndex, double vRecoil, double hRecoil) {
        if (shotIndex <= 0 || type == WeaponType.SNIPER || type == WeaponType.SHOTGUN) {
            return new float[]{0.0f, -(float) vRecoil};
        }
        int idx = Math.min(shotIndex, SPRAY_VERTICAL_TABLE.length - 1);
        float vWeight = SPRAY_VERTICAL_TABLE[idx];
        float hWeight = SPRAY_HORIZONTAL_TABLE[idx];
        if (type == WeaponType.SMG) {
            hWeight *= 0.85f;
        } else if (type == WeaponType.PISTOL) {
            hWeight *= 0.65f;
        }
        float deltaYaw = (float) (hRecoil * hWeight);
        float deltaPitch = -(float) (vRecoil * vWeight);
        return new float[]{deltaYaw, deltaPitch};
    }

    public static int computeTracerRayCount(int pelletCount) {
        return Math.max(0, Math.min(pelletCount, MAX_SHOTGUN_TRACER_RAYS));
    }

    public static double computeTracerStep(double maxTracerDist) {
        return maxTracerDist > 64.0 ? Math.max(TRACER_STEP_BLOCKS, maxTracerDist / 20.0) : TRACER_STEP_BLOCKS;
    }

    public static int countTracerParticlesForShot(WeaponType type, double range, boolean isAds) {
        int pelletCount = (type == WeaponType.SHOTGUN) ? 8 : 1;
        int rays = computeTracerRayCount(pelletCount);
        double maxTracerDist = Math.min(range > 0 ? range : 64.0, MAX_TRACER_RANGE);
        double tracerStart = isAds ? 2.4 : 1.6;
        double step = computeTracerStep(maxTracerDist);
        int perRay = 0;
        for (double d = tracerStart; d < maxTracerDist; d += step) {
            perRay++;
        }
        return rays * perRay;
    }

    private static <T> void spawnParticleForced(org.bukkit.World world, Particle particle, Location location, int count, double ox, double oy, double oz, double extra, T data) {
        try {
            world.spawnParticle(particle, location, count, ox, oy, oz, extra, data, true);
        } catch (UnsupportedOperationException | AbstractMethodError ignored) {
            if (data != null) {
                world.spawnParticle(particle, location, count, ox, oy, oz, extra, data);
            } else {
                world.spawnParticle(particle, location, count, ox, oy, oz, extra);
            }
        }
    }

    public static float[][] computeRecoilSchedule(float totalDeltaYaw, float totalDeltaPitch) {
        float[][] schedule = new float[KICK_WEIGHTS.length][2];
        for (int i = 0; i < KICK_WEIGHTS.length; i++) {
            float weight = KICK_WEIGHTS[i];
            schedule[i][0] = totalDeltaYaw * weight;
            schedule[i][1] = totalDeltaPitch * weight;
        }
        return schedule;
    }

    public static float[][] computeRecoverySchedule(float totalKickYaw, float totalKickPitch) {
        float recoverYaw = -totalKickYaw * RECOVERY_RATIO;
        float recoverPitch = -totalKickPitch * RECOVERY_RATIO;
        float[][] schedule = new float[RECOVERY_WEIGHTS.length][2];
        for (int i = 0; i < RECOVERY_WEIGHTS.length; i++) {
            float weight = RECOVERY_WEIGHTS[i];
            schedule[i][0] = recoverYaw * weight;
            schedule[i][1] = recoverPitch * weight;
        }
        return schedule;
    }

    static float clampDeltaPitch(float currentPitch, float deltaPitch) {
        return Math.max(-90.0f - currentPitch, Math.min(90.0f - currentPitch, deltaPitch));
    }

    private void applyRecoil(Player player, PlayerWeaponState state, WeaponDefinition weapon, float deltaYaw, float deltaPitch, int requiredTicks) {
        state.addRecoilAccum(deltaYaw, deltaPitch);
        if (plugin == null || !plugin.isRecoilSmoothingEnabled()) {
            applyRelativeRecoil(player, deltaYaw, deltaPitch);
            state.resetRecoilAccum();
            return;
        }
        float[][] schedule = computeRecoilSchedule(deltaYaw, deltaPitch);
        applyRelativeRecoil(player, schedule[0][0], schedule[0][1]);
        final int expectedSlot = player.getInventory() != null ? player.getInventory().getHeldItemSlot() : -1;
        final String expectedWeaponId = weapon.getId();
        for (int tick = 1; tick < schedule.length; tick++) {
            final float stepYaw = schedule[tick][0];
            final float stepPitch = schedule[tick][1];
            BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline() || player.isDead()) {
                    return;
                }
                if (expectedSlot >= 0 && player.getInventory() != null && player.getInventory().getHeldItemSlot() != expectedSlot) {
                    return;
                }
                if (plugin.getWeaponManager() != null && expectedWeaponId != null) {
                    String heldId = plugin.getWeaponManager().getWeaponId(player.getInventory().getItemInMainHand());
                    if (heldId == null || !heldId.equalsIgnoreCase(expectedWeaponId)) {
                        return;
                    }
                }
                applyRelativeRecoil(player, stepYaw, stepPitch);
            }, tick);
            state.addRecoilTask(task);
        }

        state.cancelRecoilRecovery();
        final long recoveryStartDelay = Math.max(3L, requiredTicks + 2L);
        final float accumYaw = state.getRecoilAccumYaw();
        final float accumPitch = state.getRecoilAccumPitch();
        float[][] recovery = computeRecoverySchedule(accumYaw, accumPitch);
        for (int i = 0; i < recovery.length; i++) {
            final float stepYaw = recovery[i][0];
            final float stepPitch = recovery[i][1];
            final boolean lastStep = (i == recovery.length - 1);
            BukkitTask recoveryTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline() || player.isDead()) {
                    return;
                }
                if (expectedSlot >= 0 && player.getInventory() != null && player.getInventory().getHeldItemSlot() != expectedSlot) {
                    return;
                }
                if (plugin.getWeaponManager() != null && expectedWeaponId != null) {
                    String heldId = plugin.getWeaponManager().getWeaponId(player.getInventory().getItemInMainHand());
                    if (heldId == null || !heldId.equalsIgnoreCase(expectedWeaponId)) {
                        return;
                    }
                }
                applyRelativeRecoil(player, stepYaw, stepPitch);
                if (lastStep) {
                    state.resetRecoilAccum();
                }
            }, recoveryStartDelay + i);
            state.addRecoilRecoveryTask(recoveryTask);
        }
    }

    private void applyRelativeRecoil(Player player, float deltaYaw, float deltaPitch) {
        float curPitch = player.getPitch();
        float clampedDeltaPitch = clampDeltaPitch(curPitch, deltaPitch);
        if (Math.abs(deltaYaw) < 1e-5f && Math.abs(clampedDeltaPitch) < 1e-5f) {
            return;
        }
        if (VersionCompat.sendRelativeRotationPacket(player, deltaYaw, clampedDeltaPitch)) {
            return;
        }
        float curYaw = player.getYaw();
        float targetPitch = Math.max(-90.0f, Math.min(90.0f, curPitch + clampedDeltaPitch));
        player.setRotation(curYaw + deltaYaw, targetPitch);
    }
}
