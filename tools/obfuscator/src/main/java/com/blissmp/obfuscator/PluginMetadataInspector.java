package com.blissmp.obfuscator;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Inspects Paper/Spigot plugin descriptors ({@code plugin.yml} and
 * {@code paper-plugin.yml}) inside a JAR so entrypoint classes are preserved
 * automatically without requiring manual {@code --keep} flags.
 */
public final class PluginMetadataInspector {

    private static final Pattern TOP_LEVEL_KEY =
            Pattern.compile("^(main|bootstrapper|loader)\\s*:\\s*['\"]?([A-Za-z0-9_.$]+)['\"]?\\s*(#.*)?$");

    private PluginMetadataInspector() {
    }

    public static Set<String> detectEntrypoints(Path jarPath) throws IOException {
        Set<String> entrypoints = new LinkedHashSet<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            scanYaml(jar, "plugin.yml", entrypoints);
            scanYaml(jar, "paper-plugin.yml", entrypoints);
            scanYaml(jar, "bungee.yml", entrypoints);
        }
        return entrypoints;
    }

    private static void scanYaml(JarFile jar, String entryName, Set<String> out) throws IOException {
        JarEntry entry = jar.getJarEntry(entryName);
        if (entry == null) {
            return;
        }
        try (InputStream in = jar.getInputStream(entry);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || Character.isWhitespace(line.charAt(0)) || line.startsWith("#")) {
                    continue;
                }
                Matcher m = TOP_LEVEL_KEY.matcher(line);
                if (m.matches()) {
                    String className = m.group(2).trim();
                    if (!className.isEmpty()) {
                        out.add(className);
                    }
                }
            }
        }
    }
}
