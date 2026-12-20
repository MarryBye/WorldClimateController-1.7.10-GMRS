package com.marrybye.worldclimatecontroller.common;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.api.WccApi;
import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRegistry;
import com.marrybye.worldclimatecontroller.catalog.BiomeRole;
import com.marrybye.worldclimatecontroller.catalog.Confidence;
import com.marrybye.worldclimatecontroller.catalog.DescriptorProvenance;
import com.marrybye.worldclimatecontroller.catalog.TerrainClass;
import com.marrybye.worldclimatecontroller.core.ClimateBands;

import cpw.mods.fml.common.event.FMLInterModComms;

/**
 * Optional soft integration through Forge IMC: other mods may send {@code registerBiome} with an NBTTagCompound;
 * nothing breaks if they do not. Unknown keys/values are ignored with a warning and malformed messages are skipped.
 */
public final class ImcHandler {

    private ImcHandler() {}

    public static void process(FMLInterModComms.IMCEvent event) {
        if (event == null) {
            return;
        }
        for (FMLInterModComms.IMCMessage message : event.getMessages()) {
            if (message == null || message.key == null) {
                continue;
            }
            if (!WccApi.IMC_REGISTER_BIOME.equalsIgnoreCase(message.key)) {
                if (Config.debugLogging) {
                    WorldClimateController.LOG
                        .debug("WCC ignoring IMC message '{}' from {}", message.key, message.getSender());
                }
                continue;
            }
            try {
                if (!NBTTagCompound.class.isAssignableFrom(message.getMessageType())) {
                    WorldClimateController.LOG.warn(
                        "WCC IMC registerBiome from {} must be an NBTTagCompound; message ignored",
                        message.getSender());
                    continue;
                }
                NBTTagCompound tag = message.getNBTValue();
                registerFromImc(message.getSender(), tag);
            } catch (Throwable throwable) {
                WorldClimateController.LOG
                    .warn("WCC failed to process IMC registerBiome from " + message.getSender(), throwable);
            }
        }
    }

    private static void registerFromImc(String sender, NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        BiomeGenBase biome = resolveBiome(tag);
        if (biome == null) {
            WorldClimateController.LOG.warn(
                "WCC IMC registerBiome from {} did not identify a registered biome (use biomeName or biomeId)",
                sender);
            return;
        }
        String owner = sender == null || sender.isEmpty() ? "unknown" : sender;
        BiomeDescriptor.Builder builder = BiomeDescriptor.builder(biome, owner)
            .key(BiomeDescriptor.canonicalKey(owner, biome))
            .provenance(DescriptorProvenance.API)
            .confidence(Confidence.HIGH)
            .enabled(true);
        if (tag.hasKey("enabled")) {
            builder.enabled(tag.getBoolean("enabled"));
        }
        List<String> roles = readStringList(tag, "roles");
        if (!roles.isEmpty()) {
            List<BiomeRole> parsed = new ArrayList<BiomeRole>();
            for (String value : roles) {
                BiomeRole role = BiomeRole.parse(value);
                if (role != null) {
                    parsed.add(role);
                } else {
                    WorldClimateController.LOG.warn("WCC IMC from {} used unknown role '{}'", sender, value);
                }
            }
            if (!parsed.isEmpty()) {
                builder.roles(parsed.toArray(new BiomeRole[0]));
            }
        }
        List<String> bands = readStringList(tag, "temperatureBands");
        if (!bands.isEmpty()) {
            int[] parsed = new int[bands.size()];
            int count = 0;
            for (String value : bands) {
                int band = parseBand(value);
                if (band >= 0) {
                    parsed[count++] = band;
                }
            }
            if (count > 0) {
                int[] trimmed = new int[count];
                System.arraycopy(parsed, 0, trimmed, 0, count);
                builder.temperatureBands(trimmed);
            }
        }
        if (tag.hasKey("temperatureMin") && tag.hasKey("temperatureMax")) {
            builder.temperatureRange(tag.getDouble("temperatureMin"), tag.getDouble("temperatureMax"));
        }
        if (tag.hasKey("humidityMin") && tag.hasKey("humidityMax")) {
            builder.humidity(tag.getDouble("humidityMin"), tag.getDouble("humidityMax"));
        }
        if (tag.hasKey("terrainClass")) {
            TerrainClass terrainClass = TerrainClass.parse(tag.getString("terrainClass"));
            if (terrainClass != null) {
                builder.terrainClass(terrainClass);
            } else {
                WorldClimateController.LOG
                    .warn("WCC IMC from {} used unknown terrainClass '{}'", sender, tag.getString("terrainClass"));
            }
        }
        if (tag.hasKey("weight")) {
            builder.weight(tag.getDouble("weight"));
        }
        if (tag.hasKey("placementScale")) {
            builder.placementScale(tag.getDouble("placementScale"));
        }
        if (tag.hasKey("rare")) {
            builder.rare(tag.getBoolean("rare"));
        }
        if (tag.hasKey("priority")) {
            builder.priority(tag.getInteger("priority"));
        }
        List<String> worldTypes = readStringList(tag, "worldTypes");
        if (!worldTypes.isEmpty()) {
            builder.worldTypeList(worldTypes);
        }
        if (tag.hasKey("grassColor")) builder.grassColor(tag.getInteger("grassColor"));
        if (tag.hasKey("foliageColor")) builder.foliageColor(tag.getInteger("foliageColor"));
        if (tag.hasKey("waterColor")) builder.waterColor(tag.getInteger("waterColor"));
        BiomeDescriptor descriptor = builder.build();
        BiomeRegistry.register(descriptor);
        WorldClimateController.LOG.info(
            "WCC registered biome descriptor for {} from IMC sender {} (roles={}, bands={}..{})",
            descriptor.getKey(),
            sender,
            descriptor.getRoles(),
            descriptor.getMinTemperatureBand(),
            descriptor.getMaxTemperatureBand());
    }

    private static BiomeGenBase resolveBiome(NBTTagCompound tag) {
        if (tag.hasKey("biomeName")) {
            String wanted = tag.getString("biomeName");
            for (BiomeGenBase biome : BiomeGenBase.getBiomeGenArray()) {
                if (biome != null && biome.biomeName != null && biome.biomeName.equalsIgnoreCase(wanted)) {
                    return biome;
                }
            }
        }
        if (tag.hasKey("biomeId")) {
            int id = tag.getInteger("biomeId");
            if (id >= 0 && id < 256) {
                return BiomeGenBase.getBiome(id);
            }
        }
        return null;
    }

    private static int parseBand(String value) {
        if (value == null) {
            return -1;
        }
        String trimmed = value.trim();
        try {
            int numeric = Integer.parseInt(trimmed);
            if (numeric >= 0 && numeric < ClimateBands.BAND_COUNT) {
                return numeric;
            }
            return -1;
        } catch (NumberFormatException ignored) {}
        return ClimateBands.bandFromName(trimmed);
    }

    private static List<String> readStringList(NBTTagCompound tag, String key) {
        List<String> values = new ArrayList<String>();
        if (!tag.hasKey(key)) {
            return values;
        }
        try {
            int type = tag.getTag(key)
                .getId();
            if (type == 8) {
                String raw = tag.getString(key);
                for (String part : raw.split(",")) {
                    if (part != null && !part.trim()
                        .isEmpty()) {
                        values.add(part.trim());
                    }
                }
            } else if (type == 9) {
                NBTTagList list = tag.getTagList(key, 8);
                for (int i = 0; i < list.tagCount(); i++) {
                    String value = list.getStringTagAt(i);
                    if (value != null && !value.trim()
                        .isEmpty()) {
                        values.add(value.trim());
                    }
                }
            }
        } catch (Throwable ignored) {}
        return values;
    }
}
