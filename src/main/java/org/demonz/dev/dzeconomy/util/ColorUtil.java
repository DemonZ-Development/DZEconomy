package org.demonz.dev.dzeconomy.util;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.adapter.FeatureAdapter;

import java.lang.reflect.Method;
import java.util.regex.Pattern;

public class ColorUtil {

    private static final Pattern HEX = Pattern.compile("&#[0-9a-fA-F]{6}|<#[0-9a-fA-F]{6}>|[\u00a7&]x(?:[\u00a7&][0-9a-fA-F]){6}");

    private static volatile boolean miniMessageResolved;
    private static Object miniMessageInstance;
    private static Method miniMessageDeserialize;
    private static Object legacySerializer;
    private static Method legacySerialize;

    public static String translate(String text) {
        if (text == null) return "";
        String result = text;

        DZEconomy plugin = DZEconomy.getInstance();
        boolean miniMessage = plugin != null
                && plugin.getConfigManager().getConfig().getBoolean("messages.minimessage", true);
        if (miniMessage && result.indexOf('<') != -1) {
            String converted = convertMiniMessage(result);
            if (converted != null) {
                result = converted;
            }
        }

        if (plugin != null && plugin.getConfigManager().getConfig()
                .getBoolean("bedrock.strip-hex", false)) {
            result = HEX.matcher(result).replaceAll("");
        }

        return FeatureAdapter.get().translateColors(result);
    }

    private static String convertMiniMessage(String input) {
        try {
            if (!miniMessageResolved) {
                synchronized (ColorUtil.class) {
                    if (!miniMessageResolved) {
                        Class<?> mmClass = Class.forName("net.kyori.adventure.text.minimessage.MiniMessage");
                        Object instance = mmClass.getMethod("miniMessage").invoke(null);
                        Method deserialize = mmClass.getMethod("deserialize", String.class);
                        Class<?> componentClass = Class.forName("net.kyori.adventure.text.Component");
                        Class<?> serializerClass = Class.forName(
                                "net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
                        Object serializer = serializerClass.getMethod("legacySection").invoke(null);
                        Method serialize = serializerClass.getMethod("serialize", componentClass);
                        miniMessageInstance = instance;
                        miniMessageDeserialize = deserialize;
                        legacySerializer = serializer;
                        legacySerialize = serialize;
                        miniMessageResolved = true;
                    }
                }
            }
            if (miniMessageDeserialize == null) return null;
            Object component = miniMessageDeserialize.invoke(miniMessageInstance, input);
            return (String) legacySerialize.invoke(legacySerializer, component);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
