package com.nicvxz.mobsworktogether;

import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
//#if MC >= 12101
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
//#endif

public final class Platform {
    private static final String FABRIC = "net.fabricmc.loader.api.FabricLoader";

    private Platform() {}

    public static Path configDir() {
        try {
            Object fabric = fabric();
            if (fabric != null) {
                return (Path) Class.forName(FABRIC).getMethod("getConfigDir").invoke(fabric);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            MobsWorkTogether.LOG.debug("No config folder from Fabric", e);
        }
        for (String paths : new String[] {"net.neoforged.fml.loading.FMLPaths", "net.minecraftforge.fml.loading.FMLPaths"}) {
            try {
                Class<?> c = Class.forName(paths);
                return (Path) c.getMethod("get").invoke(c.getField("CONFIGDIR").get(null));
            } catch (ReflectiveOperationException | RuntimeException e) {
                MobsWorkTogether.LOG.debug("No config folder from {}", paths);
            }
        }
        return Path.of("config");
    }

    private static Object fabric() {
        try {
            return Class.forName(FABRIC).getMethod("getInstance").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static Pack dataPack() {
        Object fabric = fabric();
        if (fabric == null) {
            return null;
        }
        Path root;
        try {
            Optional<?> mod = (Optional<?>) Class.forName(FABRIC).getMethod("getModContainer", String.class).invoke(fabric, MobsWorkTogether.ID);
            if (mod.isEmpty()) {
                return null;
            }
            root = (Path) ((java.util.List<?>) Class.forName("net.fabricmc.loader.api.ModContainer").getMethod("getRootPaths").invoke(mod.get())).get(0);
        } catch (ReflectiveOperationException | RuntimeException e) {
            MobsWorkTogether.LOG.error("Could not find the mod file", e);
            return null;
        }
        Component name = Component.literal("Mobs Work Together");
        //#if MC >= 12101
        PackLocationInfo info = new PackLocationInfo(MobsWorkTogether.ID, name, PackSource.BUILT_IN, Optional.empty());
        Pack pack = Pack.readMetaAndCreate(info, new PathPackResources.PathResourcesSupplier(root), PackType.SERVER_DATA,
                new PackSelectionConfig(true, Pack.Position.BOTTOM, false));
        //#else
        //$$ Pack pack = Pack.readMetaAndCreate(MobsWorkTogether.ID, name, true, id -> new PathPackResources(id, root, true), PackType.SERVER_DATA, Pack.Position.BOTTOM,
        //$$         PackSource.BUILT_IN);
        //#endif
        if (pack == null) {
            MobsWorkTogether.LOG.error("Could not load the built-in data pack. The playbook will be empty.");
        }
        return pack;
    }
}
