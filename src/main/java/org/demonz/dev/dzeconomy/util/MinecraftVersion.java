package org.demonz.dev.dzeconomy.util;

import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MinecraftVersion implements Comparable<MinecraftVersion> {

    private static final Pattern VERSION_PATTERN =
            Pattern.compile("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?");

    private final String raw;
    private final int major;
    private final int minor;
    private final int patch;
    private final boolean yearBased;

    private MinecraftVersion(@NotNull String raw, int major, int minor, int patch) {
        this.raw = raw;
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.yearBased = major >= 26;
    }

    public static @Nullable MinecraftVersion parse(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.charAt(0) == 'v' || cleaned.charAt(0) == 'V') {
            cleaned = cleaned.substring(1);
        }

        Matcher matcher = VERSION_PATTERN.matcher(cleaned);
        if (!matcher.find()) {
            return null;
        }
        try {
            int major = Integer.parseInt(matcher.group(1));
            int minor = matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : 0;
            int patch = matcher.group(3) != null ? Integer.parseInt(matcher.group(3)) : 0;
            return new MinecraftVersion(raw, major, minor, patch);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static @Nullable MinecraftVersion detect() {
        MinecraftVersion version = parse(Bukkit.getBukkitVersion());
        if (version != null) {
            return version;
        }
        try {
            java.lang.reflect.Method method = Bukkit.class.getMethod("getMinecraftVersion");
            Object value = method.invoke(null);
            return value instanceof String ? parse((String) value) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public @NotNull String getRawVersion() {
        return raw;
    }

    public int getMajor() {
        return major;
    }

    public int getMinor() {
        return minor;
    }

    public int getPatch() {
        return patch;
    }

    public boolean isYearBased() {
        return yearBased;
    }

    public boolean isLegacyColorApi() {
        return !yearBased && (major < 1 || (major == 1 && minor < 16));
    }

    public boolean isOlderThan(int otherMajor, int otherMinor) {
        if (yearBased != (otherMajor >= 26)) {
            return !yearBased;
        }
        if (major != otherMajor) {
            return major < otherMajor;
        }
        return minor < otherMinor;
    }

    public @NotNull String getDisplayVersion() {
        StringBuilder display = new StringBuilder()
                .append(major)
                .append('.')
                .append(minor);
        if (patch > 0) {
            display.append('.').append(patch);
        }
        return display.toString();
    }

    @Override
    public int compareTo(@NotNull MinecraftVersion other) {
        if (yearBased != other.yearBased) {
            return yearBased ? 1 : -1;
        }
        int result = Integer.compare(major, other.major);
        if (result != 0) {
            return result;
        }
        result = Integer.compare(minor, other.minor);
        if (result != 0) {
            return result;
        }
        return Integer.compare(patch, other.patch);
    }

    @Override
    public String toString() {
        return getDisplayVersion();
    }
}
