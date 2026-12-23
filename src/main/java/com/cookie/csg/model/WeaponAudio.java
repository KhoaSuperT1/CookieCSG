package com.cookie.csg.model;

import java.util.ArrayList;
import java.util.List;

public class WeaponAudio {

    public static class SoundCue {
        private final int tick;
        private final String sound;
        private final float volume;
        private final float pitch;

        public SoundCue(int tick, String sound, float volume, float pitch) {
            this.tick = Math.max(0, tick);
            this.sound = sound != null ? sound : "";
            this.volume = volume > 0.0f ? volume : 1.0f;
            this.pitch = pitch > 0.0f ? pitch : 1.0f;
        }

        public int getTick() {
            return tick;
        }

        public String getSound() {
            return sound;
        }

        public float getVolume() {
            return volume;
        }

        public float getPitch() {
            return pitch;
        }

        public String serialize() {
            if (Math.abs(volume - 1.0f) < 1e-4f && Math.abs(pitch - 1.0f) < 1e-4f) {
                return tick + ":" + sound;
            }
            return tick + ":" + sound + ":" + volume + ":" + pitch;
        }

        public static SoundCue parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String trimmed = raw.trim();
            int firstColon = trimmed.indexOf(':');
            if (firstColon <= 0 || firstColon >= trimmed.length() - 1) {
                return null;
            }
            int tick;
            try {
                tick = Integer.parseInt(trimmed.substring(0, firstColon).trim());
            } catch (NumberFormatException e) {
                return null;
            }
            String rest = trimmed.substring(firstColon + 1).trim();
            float volume = 1.0f;
            float pitch = 1.0f;
            String[] parts = rest.split(":");
            int end = parts.length;
            if (end >= 3 && isFloat(parts[end - 1]) && isFloat(parts[end - 2])) {
                pitch = Float.parseFloat(parts[end - 1].trim());
                volume = Float.parseFloat(parts[end - 2].trim());
                end -= 2;
            } else if (end >= 2 && isFloat(parts[end - 1])) {
                volume = Float.parseFloat(parts[end - 1].trim());
                end -= 1;
            }
            StringBuilder soundBuilder = new StringBuilder();
            for (int i = 0; i < end; i++) {
                if (i > 0) {
                    soundBuilder.append(':');
                }
                soundBuilder.append(parts[i].trim());
            }
            String soundKey = soundBuilder.toString();
            if (soundKey.isEmpty()) {
                return null;
            }
            return new SoundCue(tick, soundKey, volume, pitch);
        }

        private static boolean isFloat(String value) {
            if (value == null || value.isBlank()) {
                return false;
            }
            try {
                Float.parseFloat(value.trim());
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }
    }

    private String shoot;
    private String adsIn;
    private String adsOut;
    private String deploy;
    private String reloadClipOut;
    private String reloadClipIn;
    private String reloadBolt;
    private String inspect;
    private String empty;
    private String backstab;
    private String shieldBreak;
    private int reloadClipOutTick;
    private int reloadClipInTick;
    private int reloadBoltTick;
    private List<SoundCue> inspectSounds;
    private List<SoundCue> reloadSounds;
    private List<SoundCue> reloadTacticalSounds;
    private List<SoundCue> deploySounds;

    public WeaponAudio() {
        this.shoot = "";
        this.adsIn = "";
        this.adsOut = "";
        this.deploy = "";
        this.reloadClipOut = "";
        this.reloadClipIn = "";
        this.reloadBolt = "";
        this.inspect = "";
        this.empty = "";
        this.backstab = "";
        this.shieldBreak = "";
        this.reloadClipOutTick = 0;
        this.reloadClipInTick = -1;
        this.reloadBoltTick = -1;
        this.inspectSounds = new ArrayList<>();
        this.reloadSounds = new ArrayList<>();
        this.reloadTacticalSounds = new ArrayList<>();
        this.deploySounds = new ArrayList<>();
    }

    public WeaponAudio(String shoot, String adsIn, String adsOut, String deploy, String reloadClipOut, String reloadClipIn, String reloadBolt, String inspect, String empty, String backstab, String shieldBreak) {
        this.shoot = shoot != null ? shoot : "";
        this.adsIn = adsIn != null ? adsIn : "";
        this.adsOut = adsOut != null ? adsOut : "";
        this.deploy = deploy != null ? deploy : "";
        this.reloadClipOut = reloadClipOut != null ? reloadClipOut : "";
        this.reloadClipIn = reloadClipIn != null ? reloadClipIn : "";
        this.reloadBolt = reloadBolt != null ? reloadBolt : "";
        this.inspect = inspect != null ? inspect : "";
        this.empty = empty != null ? empty : "";
        this.backstab = backstab != null ? backstab : "";
        this.shieldBreak = shieldBreak != null ? shieldBreak : "";
        this.reloadClipOutTick = 0;
        this.reloadClipInTick = -1;
        this.reloadBoltTick = -1;
        this.inspectSounds = new ArrayList<>();
        this.reloadSounds = new ArrayList<>();
        this.reloadTacticalSounds = new ArrayList<>();
        this.deploySounds = new ArrayList<>();
    }

    public String getShoot() {
        return shoot;
    }

    public void setShoot(String shoot) {
        this.shoot = shoot != null ? shoot : "";
    }

    public String getAdsIn() {
        return adsIn;
    }

    public void setAdsIn(String adsIn) {
        this.adsIn = adsIn != null ? adsIn : "";
    }

    public String getAdsOut() {
        return adsOut;
    }

    public void setAdsOut(String adsOut) {
        this.adsOut = adsOut != null ? adsOut : "";
    }

    public String getDeploy() {
        return deploy;
    }

    public void setDeploy(String deploy) {
        this.deploy = deploy != null ? deploy : "";
    }

    public String getReloadClipOut() {
        return reloadClipOut;
    }

    public void setReloadClipOut(String reloadClipOut) {
        this.reloadClipOut = reloadClipOut != null ? reloadClipOut : "";
    }

    public String getReloadClipIn() {
        return reloadClipIn;
    }

    public void setReloadClipIn(String reloadClipIn) {
        this.reloadClipIn = reloadClipIn != null ? reloadClipIn : "";
    }

    public String getReloadBolt() {
        return reloadBolt;
    }

    public void setReloadBolt(String reloadBolt) {
        this.reloadBolt = reloadBolt != null ? reloadBolt : "";
    }

    public String getInspect() {
        return inspect;
    }

    public void setInspect(String inspect) {
        this.inspect = inspect != null ? inspect : "";
    }

    public String getEmpty() {
        return empty;
    }

    public void setEmpty(String empty) {
        this.empty = empty != null ? empty : "";
    }

    public String getBackstab() {
        return backstab;
    }

    public void setBackstab(String backstab) {
        this.backstab = backstab != null ? backstab : "";
    }

    public String getShieldBreak() {
        return shieldBreak;
    }

    public void setShieldBreak(String shieldBreak) {
        this.shieldBreak = shieldBreak != null ? shieldBreak : "";
    }

    public int getReloadClipOutTick() {
        return reloadClipOutTick;
    }

    public void setReloadClipOutTick(int reloadClipOutTick) {
        this.reloadClipOutTick = Math.max(0, reloadClipOutTick);
    }

    public int getReloadClipInTick() {
        return reloadClipInTick;
    }

    public void setReloadClipInTick(int reloadClipInTick) {
        this.reloadClipInTick = reloadClipInTick;
    }

    public int getReloadBoltTick() {
        return reloadBoltTick;
    }

    public void setReloadBoltTick(int reloadBoltTick) {
        this.reloadBoltTick = reloadBoltTick;
    }

    public List<SoundCue> getInspectSounds() {
        return inspectSounds;
    }

    public void setInspectSounds(List<SoundCue> inspectSounds) {
        this.inspectSounds = inspectSounds != null ? new ArrayList<>(inspectSounds) : new ArrayList<>();
    }

    public List<SoundCue> getReloadSounds() {
        return reloadSounds;
    }

    public void setReloadSounds(List<SoundCue> reloadSounds) {
        this.reloadSounds = reloadSounds != null ? new ArrayList<>(reloadSounds) : new ArrayList<>();
    }

    public List<SoundCue> getReloadTacticalSounds() {
        return reloadTacticalSounds;
    }

    public void setReloadTacticalSounds(List<SoundCue> reloadTacticalSounds) {
        this.reloadTacticalSounds = reloadTacticalSounds != null ? new ArrayList<>(reloadTacticalSounds) : new ArrayList<>();
    }

    public List<SoundCue> getDeploySounds() {
        return deploySounds;
    }

    public void setDeploySounds(List<SoundCue> deploySounds) {
        this.deploySounds = deploySounds != null ? new ArrayList<>(deploySounds) : new ArrayList<>();
    }
}
