package com.cookie.csg.compat;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public final class VersionCompat {

    public static final int RECOIL_TELEPORT_ID = Integer.MAX_VALUE;

    private static volatile boolean dataCompChecked = false;
    private static volatile boolean dataCompReady = false;
    private static Object itemModelComponentType;
    private static Object customModelDataComponentType;
    private static Method adventureKeyMethod;
    private static Method cmdFactoryMethod;
    private static Method cmdAddFloatMethod;
    private static Method cmdAddColorMethod;
    private static Method cmdBuildMethod;
    private static Method cmdColorsMethod;
    private static Method itemSetDataMethod;
    private static Method itemGetDataMethod;
    private static Method itemUnsetDataMethod;

    private static volatile boolean rotationNmsChecked = false;
    private static volatile boolean rotationNmsReady = false;
    private static Object nmsVec3Zero;
    private static Constructor<?> nmsPmrCtor;
    private static Set<?> nmsRelativeFlags;
    private static Method nmsPosPacketOfMethod;
    private static Constructor<?> nmsPosPacketCtor;
    private static Class<?> nmsPacketClass;

    private static volatile boolean slotNmsChecked = false;
    private static volatile boolean slotNmsReady = false;
    private static Method craftAsNmsCopyMethod;
    private static Constructor<?> setSlotPacketCtor;
    private static Class<?> slotPacketClass;

    private static volatile Class<?> cachedPlayerClass;
    private static volatile Method cachedGetHandleMethod;
    private static volatile Class<?> cachedServerPlayerClass;
    private static volatile Field cachedConnectionField;
    private static volatile Method cachedConnectionMethod;
    private static volatile Field cachedInventoryMenuField;
    private static volatile Method cachedGetStateIdMethod;
    private static volatile Class<?> cachedConnectionClass;
    private static volatile Method cachedSendPacketMethod;

    private VersionCompat() {
    }

    public static boolean applyDataComponentVisual(ItemStack item, NamespacedKey itemModelKey, int cmd, int[] shaderColors) {
        if (item == null || item.getType() == Material.AIR) {
            return false;
        }
        if (ensureDataComponentsReady()) {
            try {
                if (itemModelKey != null) {
                    Object advKey = adventureKeyMethod.invoke(null, itemModelKey.getNamespace(), itemModelKey.getKey());
                    itemSetDataMethod.invoke(item, itemModelComponentType, advKey);
                } else {
                    itemUnsetDataMethod.invoke(item, itemModelComponentType);
                }

                boolean hasColors = shaderColors != null && shaderColors.length > 0;
                if (cmd > 0 || hasColors) {
                    Object builder = cmdFactoryMethod.invoke(null);
                    if (cmd > 0) {
                        cmdAddFloatMethod.invoke(builder, (float) cmd);
                    }
                    if (hasColors) {
                        for (int colorRgb : shaderColors) {
                            cmdAddColorMethod.invoke(builder, Color.fromRGB(colorRgb & 0xFFFFFF));
                        }
                    }
                    Object cmdComponent = cmdBuildMethod.invoke(builder);
                    itemSetDataMethod.invoke(item, customModelDataComponentType, cmdComponent);
                } else {
                    itemUnsetDataMethod.invoke(item, customModelDataComponentType);
                }
                return true;
            } catch (Throwable ignored) {
            }
        }
        applyMetaFallback(item, itemModelKey, cmd);
        return false;
    }

    public static boolean hasCustomModelDataColors(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !ensureDataComponentsReady()
            || itemGetDataMethod == null || cmdColorsMethod == null) {
            return false;
        }
        try {
            Object cmdComp = itemGetDataMethod.invoke(item, customModelDataComponentType);
            if (cmdComp == null) {
                return false;
            }
            Object colors = cmdColorsMethod.invoke(cmdComp);
            return colors instanceof Collection<?> c && !c.isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void applyMetaFallback(ItemStack item, NamespacedKey itemModelKey, int cmd) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        boolean cmdMatches = cmd <= 0
            ? !meta.hasCustomModelData()
            : (meta.hasCustomModelData() && meta.getCustomModelData() == cmd);
        boolean modelMatches = itemModelKey == null
            ? !meta.hasItemModel()
            : (meta.hasItemModel() && itemModelKey.equals(meta.getItemModel()));
        if (cmdMatches && modelMatches) {
            return;
        }
        if (cmd > 0) {
            meta.setCustomModelData(cmd);
        } else if (meta.hasCustomModelData()) {
            meta.setCustomModelData(null);
        }
        meta.setItemModel(itemModelKey);
        item.setItemMeta(meta);
    }

    public static boolean sendMainHandVisualPacket(Player player, ItemStack visualCopy) {
        if (player == null || player.getInventory() == null) {
            return false;
        }
        return sendSlotVisualPacket(player, player.getInventory().getHeldItemSlot(), visualCopy);
    }

    public static boolean sendSlotVisualPacket(Player player, int hotbarSlot, ItemStack visualCopy) {
        if (player == null || visualCopy == null || hotbarSlot < 0 || hotbarSlot > 8) {
            return false;
        }
        if (!ensureSlotPacketReady(player.getClass())) {
            return false;
        }
        try {
            Object handle = resolvePlayerHandle(player);
            if (handle == null) {
                return false;
            }
            Object connection = resolveConnection(handle);
            if (connection == null) {
                return false;
            }
            Method sendMethod = resolveSendMethod(connection.getClass(), slotPacketClass);
            if (sendMethod == null) {
                return false;
            }
            Object nmsItem = craftAsNmsCopyMethod.invoke(null, visualCopy);
            if (nmsItem == null) {
                return false;
            }
            int stateId = resolveInventoryStateId(handle);
            Object packet = setSlotPacketCtor.newInstance(0, stateId, 36 + hotbarSlot, nmsItem);
            sendMethod.invoke(connection, packet);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean sendRelativeRotationPacket(Player player, float deltaYaw, float deltaPitch) {
        if (player == null) {
            return false;
        }
        if (!ensureRotationPacketReady()) {
            return false;
        }
        try {
            Object handle = resolvePlayerHandle(player);
            if (handle == null) {
                return false;
            }
            Object connection = resolveConnection(handle);
            if (connection == null) {
                return false;
            }
            Method sendMethod = resolveSendMethod(connection.getClass(), nmsPacketClass);
            if (sendMethod == null) {
                return false;
            }
            Object change = nmsPmrCtor.newInstance(nmsVec3Zero, nmsVec3Zero, deltaYaw, deltaPitch);
            Object packet = nmsPosPacketOfMethod != null
                ? nmsPosPacketOfMethod.invoke(null, RECOIL_TELEPORT_ID, change, nmsRelativeFlags)
                : nmsPosPacketCtor.newInstance(RECOIL_TELEPORT_ID, change, nmsRelativeFlags);
            sendMethod.invoke(connection, packet);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean ensureDataComponentsReady() {
        if (dataCompChecked) {
            return dataCompReady;
        }
        synchronized (VersionCompat.class) {
            if (dataCompChecked) {
                return dataCompReady;
            }
            try {
                Class<?> dataTypesClass = Class.forName("io.papermc.paper.datacomponent.DataComponentTypes");
                Class<?> componentTypeClass = Class.forName("io.papermc.paper.datacomponent.DataComponentType");
                Class<?> valuedTypeClass = Class.forName("io.papermc.paper.datacomponent.DataComponentType$Valued");
                Class<?> keyClass = Class.forName("net.kyori.adventure.key.Key");
                Class<?> cmdClass = Class.forName("io.papermc.paper.datacomponent.item.CustomModelData");
                Class<?> cmdBuilderClass = Class.forName("io.papermc.paper.datacomponent.item.CustomModelData$Builder");

                itemModelComponentType = dataTypesClass.getField("ITEM_MODEL").get(null);
                customModelDataComponentType = dataTypesClass.getField("CUSTOM_MODEL_DATA").get(null);
                adventureKeyMethod = keyClass.getMethod("key", String.class, String.class);
                cmdFactoryMethod = cmdClass.getMethod("customModelData");
                cmdAddFloatMethod = cmdBuilderClass.getMethod("addFloat", float.class);
                cmdAddColorMethod = cmdBuilderClass.getMethod("addColor", Color.class);
                cmdBuildMethod = cmdBuilderClass.getMethod("build");
                itemSetDataMethod = ItemStack.class.getMethod("setData", valuedTypeClass, Object.class);
                itemUnsetDataMethod = ItemStack.class.getMethod("unsetData", componentTypeClass);
                try {
                    cmdColorsMethod = cmdClass.getMethod("colors");
                    itemGetDataMethod = ItemStack.class.getMethod("getData", valuedTypeClass);
                } catch (Throwable ignored) {
                    cmdColorsMethod = null;
                    itemGetDataMethod = null;
                }
                dataCompReady = true;
            } catch (Throwable ignored) {
                dataCompReady = false;
            } finally {
                dataCompChecked = true;
            }
            return dataCompReady;
        }
    }

    private static boolean ensureSlotPacketReady(Class<?> playerClass) {
        if (slotNmsChecked && slotNmsReady) {
            return true;
        }
        if (slotNmsChecked) {
            return false;
        }
        synchronized (VersionCompat.class) {
            if (slotNmsChecked) {
                return slotNmsReady;
            }
            try {
                Class<?> craftItemStackClass = resolveCraftItemStackClass(playerClass);
                if (craftItemStackClass == null) {
                    slotNmsReady = false;
                    return false;
                }
                craftAsNmsCopyMethod = craftItemStackClass.getMethod("asNMSCopy", ItemStack.class);
                Class<?> nmsItemStackClass = Class.forName("net.minecraft.world.item.ItemStack");
                slotPacketClass = Class.forName("net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket");
                setSlotPacketCtor = slotPacketClass.getConstructor(int.class, int.class, int.class, nmsItemStackClass);
                nmsPacketClass = Class.forName("net.minecraft.network.protocol.Packet");
                slotNmsReady = true;
            } catch (Throwable ignored) {
                slotNmsReady = false;
            } finally {
                slotNmsChecked = true;
            }
            return slotNmsReady;
        }
    }

    private static Class<?> resolveCraftItemStackClass(Class<?> playerClass) {
        String[] candidates = buildCraftItemStackCandidates(playerClass);
        for (String name : candidates) {
            if (name == null || name.isBlank()) {
                continue;
            }
            try {
                return Class.forName(name);
            } catch (ClassNotFoundException ignored) {
            }
        }
        return null;
    }

    private static String[] buildCraftItemStackCandidates(Class<?> playerClass) {
        String playerPkg = (playerClass != null && playerClass.getPackage() != null)
            ? playerClass.getPackage().getName()
            : "";
        String derivedFromPlayer = playerPkg.endsWith(".entity")
            ? playerPkg.substring(0, playerPkg.length() - ".entity".length()) + ".inventory.CraftItemStack"
            : null;
        String serverPkg = (Bukkit.getServer() != null && Bukkit.getServer().getClass().getPackage() != null)
            ? Bukkit.getServer().getClass().getPackage().getName()
            : "";
        String derivedFromServer = serverPkg.startsWith("org.bukkit.craftbukkit")
            ? serverPkg + ".inventory.CraftItemStack"
            : null;
        return new String[]{
            "org.bukkit.craftbukkit.inventory.CraftItemStack",
            derivedFromPlayer,
            derivedFromServer
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean ensureRotationPacketReady() {
        if (rotationNmsChecked) {
            return rotationNmsReady;
        }
        synchronized (VersionCompat.class) {
            if (rotationNmsChecked) {
                return rotationNmsReady;
            }
            try {
                Class<?> vec3Class = Class.forName("net.minecraft.world.phys.Vec3");
                nmsVec3Zero = vec3Class.getField("ZERO").get(null);
                Class<?> pmrClass = Class.forName("net.minecraft.world.entity.PositionMoveRotation");
                nmsPmrCtor = pmrClass.getConstructor(vec3Class, vec3Class, float.class, float.class);
                Class<?> relativeClass = Class.forName("net.minecraft.world.entity.Relative");
                EnumSet flags = EnumSet.noneOf((Class) relativeClass);
                for (Object constant : relativeClass.getEnumConstants()) {
                    Enum<?> rel = (Enum<?>) constant;
                    String name = rel.name();
                    if ("X".equals(name) || "Y".equals(name) || "Z".equals(name)
                        || "Y_ROT".equals(name) || "X_ROT".equals(name)
                        || "DELTA_X".equals(name) || "DELTA_Y".equals(name) || "DELTA_Z".equals(name)) {
                        flags.add(rel);
                    }
                }
                nmsRelativeFlags = Collections.unmodifiableSet(flags);
                nmsPacketClass = Class.forName("net.minecraft.network.protocol.Packet");
                Class<?> posPacketClass = Class.forName("net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket");
                try {
                    nmsPosPacketOfMethod = posPacketClass.getMethod("of", int.class, pmrClass, Set.class);
                } catch (NoSuchMethodException ignored) {
                    nmsPosPacketOfMethod = null;
                }
                if (nmsPosPacketOfMethod == null) {
                    nmsPosPacketCtor = posPacketClass.getConstructor(int.class, pmrClass, Set.class);
                }
                rotationNmsReady = true;
            } catch (Throwable ignored) {
                rotationNmsReady = false;
            } finally {
                rotationNmsChecked = true;
            }
            return rotationNmsReady;
        }
    }

    private static Object resolvePlayerHandle(Player player) {
        Class<?> playerClass = player.getClass();
        Method getHandle = null;
        if (playerClass == cachedPlayerClass && cachedGetHandleMethod != null) {
            getHandle = cachedGetHandleMethod;
        } else {
            try {
                getHandle = playerClass.getMethod("getHandle");
                cachedPlayerClass = playerClass;
                cachedGetHandleMethod = getHandle;
            } catch (Throwable ignored) {
                return null;
            }
        }
        try {
            return getHandle.invoke(player);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object resolveConnection(Object serverPlayer) {
        Class<?> cls = serverPlayer.getClass();
        if (cls == cachedServerPlayerClass) {
            try {
                if (cachedConnectionField != null) {
                    return cachedConnectionField.get(serverPlayer);
                }
                if (cachedConnectionMethod != null) {
                    return cachedConnectionMethod.invoke(serverPlayer);
                }
            } catch (Throwable ignored) {
                return null;
            }
        }
        Field foundField = findFieldRecursive(cls, "connection", "playerConnection");
        if (foundField != null) {
            try {
                foundField.setAccessible(true);
                Object conn = foundField.get(serverPlayer);
                cachedServerPlayerClass = cls;
                cachedConnectionField = foundField;
                cachedConnectionMethod = null;
                return conn;
            } catch (Throwable ignored) {
            }
        }
        for (String methodName : new String[]{"connection", "getConnection"}) {
            try {
                Method m = cls.getMethod(methodName);
                Object conn = m.invoke(serverPlayer);
                if (conn != null) {
                    cachedServerPlayerClass = cls;
                    cachedConnectionField = null;
                    cachedConnectionMethod = m;
                    return conn;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static int resolveInventoryStateId(Object serverPlayer) {
        try {
            Field menuField = cachedInventoryMenuField;
            if (menuField == null || !menuField.getDeclaringClass().isInstance(serverPlayer)) {
                menuField = findFieldRecursive(serverPlayer.getClass(), "inventoryMenu", "containerMenu");
                if (menuField != null) {
                    menuField.setAccessible(true);
                    cachedInventoryMenuField = menuField;
                }
            }
            if (menuField == null) {
                return 0;
            }
            Object menu = menuField.get(serverPlayer);
            if (menu == null) {
                return 0;
            }
            Method stateMethod = cachedGetStateIdMethod;
            if (stateMethod == null || !stateMethod.getDeclaringClass().isInstance(menu)) {
                stateMethod = menu.getClass().getMethod("getStateId");
                cachedGetStateIdMethod = stateMethod;
            }
            Object result = stateMethod.invoke(menu);
            return result instanceof Integer i ? i : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static Method resolveSendMethod(Class<?> connClass, Class<?> packetClass) {
        if (connClass == cachedConnectionClass && cachedSendPacketMethod != null) {
            return cachedSendPacketMethod;
        }
        Class<?> basePacket = nmsPacketClass != null ? nmsPacketClass : packetClass;
        if (basePacket != null) {
            try {
                Method m = connClass.getMethod("send", basePacket);
                cachedConnectionClass = connClass;
                cachedSendPacketMethod = m;
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        for (Method m : connClass.getMethods()) {
            if ("send".equals(m.getName()) && m.getParameterCount() == 1) {
                Class<?> param = m.getParameterTypes()[0];
                if (basePacket == null || param.isAssignableFrom(basePacket)) {
                    cachedConnectionClass = connClass;
                    cachedSendPacketMethod = m;
                    return m;
                }
            }
        }
        return null;
    }

    private static Field findFieldRecursive(Class<?> startClass, String... names) {
        Class<?> cur = startClass;
        while (cur != null && cur != Object.class) {
            for (String name : names) {
                try {
                    return cur.getField(name);
                } catch (NoSuchFieldException ignored) {
                }
                try {
                    return cur.getDeclaredField(name);
                } catch (NoSuchFieldException ignored) {
                }
            }
            cur = cur.getSuperclass();
        }
        return null;
    }
}
