package com.simpleterminal;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraftforge.common.config.Configuration;

/** Plain Forge configuration, loaded in preInit. */
public final class ModConfig {

    public static int range = 8;
    public static int scanInterval = 20;
    public static boolean acceptAllInventories = true;
    public static boolean allowExternalExtraction = true;
    public static int maxEntries = 512;
    public static String[] blacklist = new String[0];

    private static Configuration config;

    private ModConfig() {}

    public static void load(File file) {
        if (config == null) config = new Configuration(file);
        config.load();

        range = config.getInt("range", "general", 8, 2, 16, "Horizontal/vertical radius scanned for inventories.");
        scanInterval = config.getInt("scanInterval", "general", 20, 5, 200, "Ticks between inventory rescans.");
        allowExternalExtraction = config.getBoolean(
            "allowExternalExtraction",
            "general",
            true,
            "Allow pipes/hoppers/other mods to extract items through the terminal. Disable if pipe polling causes lag.");
        acceptAllInventories = config.getBoolean(
            "acceptAllInventories",
            "general",
            true,
            "If true, every IInventory in range is used. If false, only containers whose class name looks like storage are used.");
        maxEntries = config.getInt("maxEntries", "general", 512, 64, 4096, "Maximum distinct item types sent to the client.");
        blacklist = config.getStringList(
            "blacklist",
            "general",
            new String[0],
            "Class name substrings that are never treated as storage (case-insensitive).");

        if (config.hasChanged()) config.save();
    }

    public static boolean isBlacklisted(String className) {
        String lower = className.toLowerCase(Locale.ROOT);
        for (String entry : blacklist) {
            if (entry == null) continue;
            String needle = entry.trim()
                .toLowerCase(Locale.ROOT);
            if (!needle.isEmpty() && lower.contains(needle)) return true;
        }
        return false;
    }

    public static List<String> blacklistList() {
        return new ArrayList<>(Arrays.asList(blacklist));
    }
}

