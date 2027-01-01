package com.cookie.csg;

import com.cookie.csg.command.CSGCommand;
import com.cookie.csg.engine.AdsManager;
import com.cookie.csg.engine.AnimationEngine;
import com.cookie.csg.engine.BulletVisualManager;
import com.cookie.csg.engine.MeleeEngine;
import com.cookie.csg.engine.RaycastRecoilEngine;
import com.cookie.csg.engine.ShaderSignal;
import com.cookie.csg.gui.GuiListener;
import com.cookie.csg.gui.GuiManager;
import com.cookie.csg.listener.WeaponInteractionListener;
import com.cookie.csg.manager.WeaponManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CookieCSGPlugin extends JavaPlugin {

    private static final Set<UUID> APPLYING_WEAPON_DAMAGE = ConcurrentHashMap.newKeySet();

    private static CookieCSGPlugin instance;
    private WeaponManager weaponManager;
    private AdsManager adsManager;
    private RaycastRecoilEngine recoilEngine;
    private MeleeEngine meleeEngine;
    private AnimationEngine animationEngine;
    private BulletVisualManager bulletVisualManager;
    private GuiManager guiManager;
    private boolean rightClickFireForGuns = true;
    private boolean holdToAds = false;
    private long holdAdsReleaseMs = 350L;
    private boolean packetVisualsEnabled = true;
    private boolean recoilSmoothingEnabled = true;
    private boolean adsFovRampEnabled = true;
    private boolean shaderEnabled = true;
    private boolean defaultPlayerShaderEnabled = true;
    private boolean bulletHolesEnabled = true;
    private int maxBulletHolesPerClient = BulletVisualManager.DEFAULT_MAX_HOLES_PER_CLIENT;
    private boolean bulletTracersEnabled = true;
    private volatile Map<UUID, Boolean> playerShaderPreferences = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        loadControlConfig();

        this.weaponManager = new WeaponManager(this);
        this.weaponManager.loadWeapons();
        this.weaponManager.extractBundledDefaultModels(getDataFolder().getParentFile());

        this.adsManager = new AdsManager(this);
        this.recoilEngine = new RaycastRecoilEngine(this);
        this.meleeEngine = new MeleeEngine(this);
        this.animationEngine = new AnimationEngine(this, this.adsManager);
        this.bulletVisualManager = new BulletVisualManager(this);
        this.guiManager = new GuiManager(this);

        getServer().getPluginManager().registerEvents(new WeaponInteractionListener(this), this);
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        CSGCommand csgCmd = new CSGCommand(this);
        if (getCommand("csg") != null) {
            getCommand("csg").setExecutor(csgCmd);
            getCommand("csg").setTabCompleter(csgCmd);
        }

        getLogger().info("CookieCSG v" + getDescription().getVersion() + " initialized successfully.");
    }

    @Override
    public void onDisable() {
        if (this.adsManager != null) {
            this.adsManager.cleanupAll();
        }
        if (this.animationEngine != null) {
            this.animationEngine.cleanupAll();
        }
        if (this.bulletVisualManager != null) {
            this.bulletVisualManager.cleanupAll();
        }
        instance = null;
        getLogger().info("CookieCSG disabled.");
    }

    public static CookieCSGPlugin getInstance() {
        return instance;
    }

    public WeaponManager getWeaponManager() {
        return weaponManager;
    }

    public AdsManager getAdsManager() {
        return adsManager;
    }

    public RaycastRecoilEngine getRecoilEngine() {
        return recoilEngine;
    }

    public MeleeEngine getMeleeEngine() {
        return meleeEngine;
    }

    public AnimationEngine getAnimationEngine() {
        return animationEngine;
    }

    public BulletVisualManager getBulletVisualManager() {
        return bulletVisualManager;
    }

    public boolean isBulletHolesEnabled() {
        return bulletHolesEnabled;
    }

    public void setBulletHolesEnabled(boolean bulletHolesEnabled) {
        this.bulletHolesEnabled = bulletHolesEnabled;
    }

    public int getMaxBulletHolesPerClient() {
        return maxBulletHolesPerClient;
    }

    public void setMaxBulletHolesPerClient(int maxBulletHolesPerClient) {
        this.maxBulletHolesPerClient = Math.max(1, maxBulletHolesPerClient);
    }

    public boolean isBulletTracersEnabled() {
        return bulletTracersEnabled;
    }

    public void setBulletTracersEnabled(boolean bulletTracersEnabled) {
        this.bulletTracersEnabled = bulletTracersEnabled;
    }

    public GuiManager getGuiManager() {
        return guiManager;
    }

    public boolean isRightClickFireForGuns() {
        return rightClickFireForGuns;
    }

    public void setRightClickFireForGuns(boolean rightClickFire) {
        this.rightClickFireForGuns = rightClickFire;
    }

    public boolean isHoldToAds() {
        return holdToAds;
    }

    public void setHoldToAds(boolean holdToAds) {
        this.holdToAds = holdToAds;
    }

    public long getHoldAdsReleaseMs() {
        return holdAdsReleaseMs;
    }

    public void setHoldAdsReleaseMs(long holdAdsReleaseMs) {
        this.holdAdsReleaseMs = Math.max(100L, holdAdsReleaseMs);
    }

    public boolean isPacketVisualsEnabled() {
        return packetVisualsEnabled;
    }

    public void setPacketVisualsEnabled(boolean packetVisualsEnabled) {
        this.packetVisualsEnabled = packetVisualsEnabled;
    }

    public boolean isRecoilSmoothingEnabled() {
        return recoilSmoothingEnabled;
    }

    public void setRecoilSmoothingEnabled(boolean recoilSmoothingEnabled) {
        this.recoilSmoothingEnabled = recoilSmoothingEnabled;
    }

    public boolean isAdsFovRampEnabled() {
        return adsFovRampEnabled;
    }

    public void setAdsFovRampEnabled(boolean adsFovRampEnabled) {
        this.adsFovRampEnabled = adsFovRampEnabled;
    }

    public boolean isShaderEnabled() {
        return shaderEnabled;
    }

    public void setShaderEnabled(boolean shaderEnabled) {
        this.shaderEnabled = shaderEnabled;
    }

    public boolean isDefaultPlayerShaderEnabled() {
        return defaultPlayerShaderEnabled;
    }

    public void setDefaultPlayerShaderEnabled(boolean defaultPlayerShaderEnabled) {
        this.defaultPlayerShaderEnabled = defaultPlayerShaderEnabled;
    }

    public boolean isShaderSupportedOnServer() {
        try {
            if (Bukkit.getServer() == null) {
                return true;
            }
            String mcVersion = Bukkit.getMinecraftVersion();
            if (mcVersion == null || mcVersion.isBlank()) {
                return true;
            }
            return ShaderSignal.supportsCoreShaderVersion(mcVersion);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public boolean isShaderEnabledFor(Player player) {
        if (!shaderEnabled || player == null) {
            return false;
        }
        return isShaderEnabledFor(player.getUniqueId());
    }

    public boolean isShaderEnabledFor(UUID playerId) {
        if (!shaderEnabled || !isShaderSupportedOnServer() || playerId == null) {
            return false;
        }
        Map<UUID, Boolean> prefs = playerShaderPreferences;
        if (prefs != null) {
            Boolean override = prefs.get(playerId);
            if (override != null) {
                return override;
            }
        }
        return defaultPlayerShaderEnabled;
    }

    public Boolean getPlayerShaderOverride(UUID playerId) {
        Map<UUID, Boolean> prefs = playerShaderPreferences;
        if (playerId == null || prefs == null) {
            return null;
        }
        return prefs.get(playerId);
    }

    public void setShaderEnabledFor(UUID playerId, boolean enabled) {
        if (playerId == null) {
            return;
        }
        Map<UUID, Boolean> prefs = playerShaderPreferences;
        if (prefs == null) {
            synchronized (this) {
                prefs = playerShaderPreferences;
                if (prefs == null) {
                    prefs = new ConcurrentHashMap<>();
                    playerShaderPreferences = prefs;
                }
            }
        }
        prefs.put(playerId, enabled);
    }

    public void clearShaderPreference(UUID playerId) {
        Map<UUID, Boolean> prefs = playerShaderPreferences;
        if (playerId != null && prefs != null) {
            prefs.remove(playerId);
        }
    }

    public void reloadPluginConfig() {
        reloadConfig();
        loadControlConfig();
    }

    private void loadControlConfig() {
        this.rightClickFireForGuns = getConfig().getBoolean("gun-controls.right-click-fire", true);
        this.holdToAds = getConfig().getBoolean("gun-controls.hold-to-ads", false);
        this.holdAdsReleaseMs = Math.max(100L, getConfig().getLong("gun-controls.hold-ads-release-ms", 350L));
        this.packetVisualsEnabled = getConfig().getBoolean("smoothness.packet-visuals", true);
        this.recoilSmoothingEnabled = getConfig().getBoolean("smoothness.recoil-smoothing", true);
        this.adsFovRampEnabled = getConfig().getBoolean("smoothness.ads-fov-ramp", true);
        this.shaderEnabled = getConfig().getBoolean("shader.enabled", true);
        this.defaultPlayerShaderEnabled = getConfig().getBoolean("shader.default-player-enabled", true);
        this.bulletHolesEnabled = getConfig().getBoolean("visuals.bullet-holes.enabled", true);
        this.maxBulletHolesPerClient = Math.max(1, getConfig().getInt("visuals.bullet-holes.max-per-client", BulletVisualManager.DEFAULT_MAX_HOLES_PER_CLIENT));
        this.bulletTracersEnabled = getConfig().getBoolean("visuals.bullet-tracers.enabled", true);
    }

    public boolean isApplyingWeaponDamage(UUID playerId) {
        return playerId != null && APPLYING_WEAPON_DAMAGE.contains(playerId);
    }

    public void applyWeaponDamage(Player attacker, LivingEntity victim, double damage, boolean bypassInvulnerability) {
        if (attacker == null || victim == null || victim.isDead() || damage <= 0.0) {
            return;
        }
        UUID attackerId = attacker.getUniqueId();
        APPLYING_WEAPON_DAMAGE.add(attackerId);
        try {
            if (bypassInvulnerability) {
                victim.setNoDamageTicks(0);
            }
            victim.damage(damage, attacker);
        } finally {
            APPLYING_WEAPON_DAMAGE.remove(attackerId);
        }
    }
}
