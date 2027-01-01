package com.cookie.csg.engine;

import org.bukkit.World;
import org.bukkit.entity.Player;

public final class ShaderSignal {

    public enum Mode {
        IDLE(0xE0),
        FIRE(0xE1),
        ADS_IN(0xE2),
        ADS_OUT(0xE3),
        DEPLOY(0xE4),
        SPRINT(0xE5);

        private final int code;

        Mode(int code) {
            this.code = code;
        }

        public int getCode() {
            return code;
        }

        public static Mode fromCode(int code) {
            for (Mode mode : values()) {
                if (mode.code == code) {
                    return mode;
                }
            }
            return null;
        }
    }

    private static final double STRENGTH_SCALE = 127.5;
    private static final int MAGIC_MIN = 0xE0;
    private static final int MAGIC_MAX = 0xEF;

    private ShaderSignal() {
    }

    public static int encode(Mode mode, long worldGameTime, double strength) {
        Mode resolved = mode != null ? mode : Mode.IDLE;
        int r = resolved.getCode() & 0xFF;
        int g = (int) Math.floorMod(worldGameTime, 256L);
        double safeStrength = Double.isFinite(strength) ? strength : 0.0;
        int b = (int) Math.max(0L, Math.min(255L, Math.round(safeStrength * STRENGTH_SCALE)));
        return (r << 16) | (g << 8) | b;
    }

    public static boolean isMagicColor(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        return r >= MAGIC_MIN && r <= MAGIC_MAX;
    }

    public static Mode decodeMode(int rgb) {
        if (!isMagicColor(rgb)) {
            return null;
        }
        return Mode.fromCode((rgb >> 16) & 0xFF);
    }

    public static int decodePhaseTick(int rgb) {
        return (rgb >> 8) & 0xFF;
    }

    public static double decodeStrength(int rgb) {
        return (rgb & 0xFF) / STRENGTH_SCALE;
    }

    public static long safeGameTime(Player player) {
        if (player == null) {
            return 0L;
        }
        World world = player.getWorld();
        if (world == null) {
            return 0L;
        }
        return world.getGameTime();
    }

    public static boolean supportsCoreShaderVersion(String mcVersion) {
        if (mcVersion == null || mcVersion.isBlank()) {
            return false;
        }
        String trimmed = mcVersion.trim();
        int cut = trimmed.length();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '-' || c == '+' || Character.isWhitespace(c)) {
                cut = i;
                break;
            }
        }
        String core = trimmed.substring(0, cut);
        if (core.isEmpty()) {
            return false;
        }
        String[] parts = core.split("\\.", -1);
        if (parts.length < 2 || parts.length > 3) {
            return false;
        }
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = Integer.parseInt(parts[1]);
            int patch = parts.length == 3 ? Integer.parseInt(parts[2]) : 0;
            if (major < 0 || minor < 0 || patch < 0) {
                return false;
            }
            return (major == 1 && minor == 21 && patch >= 4) || (major == 26 && minor <= 2);
        } catch (NumberFormatException ignored) {
            return false;
        }
    }
}
