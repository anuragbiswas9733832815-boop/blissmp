package com.blissmp.obfuscator;

import proguard.Configuration;
import proguard.ConfigurationParser;
import proguard.ProGuard;

import javax.lang.model.SourceVersion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Stage 1: Whole-program renaming, flat repackaging, aggressive method/field
 * overloading, and confusing identifier dictionary obfuscation via ProGuard 7.10.
 */
final class ProGuardStage {

    private ProGuardStage() {
    }

    static void run(ObfuscationConfig config,
                    Path inputJar,
                    Path outputJar,
                    Set<String> pluginEntrypoints,
                    Path workDir) throws Exception {
        Files.createDirectories(workDir);
        if (outputJar.getParent() != null) {
            Files.createDirectories(outputJar.getParent());
        }
        Files.deleteIfExists(outputJar);

        Path classDict = workDir.resolve("class-dictionary.txt");
        Path memberDict = workDir.resolve("member-dictionary.txt");
        writeConfusingDictionary(classDict, new Random(config.seed() ^ 0x517CC1B727220A95L), 6000);
        writeConfusingDictionary(memberDict, new Random(config.seed() ^ 0x9E3779B97F4A7C15L), 6000);

        String rules = buildRules(config, inputJar, outputJar, pluginEntrypoints, classDict, memberDict);
        Path rulesFile = workDir.resolve("bliss-obfuscator.pro");
        Files.writeString(rulesFile, rules, StandardCharsets.UTF_8);

        Configuration pgConfig = new Configuration();
        try (ConfigurationParser parser = new ConfigurationParser(
                rules, rulesFile.toString(), workDir.toFile(), System.getProperties())) {
            parser.parse(pgConfig);
        }
        new ProGuard(pgConfig).execute();
    }

    private static String buildRules(ObfuscationConfig config,
                                     Path inputJar,
                                     Path outputJar,
                                     Set<String> pluginEntrypoints,
                                     Path classDict,
                                     Path memberDict) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("-injars ").append(quote(inputJar)).append('\n');
        sb.append("-outjars ").append(quote(outputJar)).append('\n');

        // Load JDK 9+ jmods automatically so Java 21 hierarchy resolution is exact.
        Path jmodsDir = Path.of(System.getProperty("java.home"), "jmods");
        if (Files.isDirectory(jmodsDir)) {
            try (Stream<Path> stream = Files.list(jmodsDir)) {
                List<Path> jmods = stream
                        .filter(p -> p.getFileName().toString().endsWith(".jmod"))
                        .sorted()
                        .toList();
                for (Path jmod : jmods) {
                    sb.append("-libraryjars ")
                            .append(quote(jmod))
                            .append("(!**.jar;!module-info.class)\n");
                }
            }
        }
        for (Path lib : config.libraries()) {
            if (lib != null && Files.exists(lib)) {
                sb.append("-libraryjars ").append(quote(lib)).append('\n');
            }
        }

        sb.append("-dontshrink\n");
        sb.append("-dontoptimize\n");
        sb.append("-dontusemixedcaseclassnames\n");
        sb.append("-allowaccessmodification\n");
        // NOTE: Do NOT enable -overloadaggressively — it assigns identical names to
        // multiple fields of different types in the same class, which crashes Paper 1.21+'s
        // PluginRemapper (AutoRenamingTool ClassInfo keys fields strictly by field name).
        sb.append("-dontwarn **\n");
        sb.append("-dontnote **\n");

        if (!config.repackagePrefix().isEmpty()) {
            sb.append("-repackageclasses '").append(config.repackagePrefix()).append("'\n");
        }
        sb.append("-classobfuscationdictionary ").append(quote(classDict)).append('\n');
        sb.append("-obfuscationdictionary ").append(quote(memberDict)).append('\n');
        sb.append("-packageobfuscationdictionary ").append(quote(classDict)).append('\n');

        if (config.mappingFile() != null) {
            if (config.mappingFile().getParent() != null) {
                Files.createDirectories(config.mappingFile().getParent());
            }
            sb.append("-printmapping ").append(quote(config.mappingFile())).append('\n');
        }

        // Preserve required JVM Java 21 & Paper runtime attributes (strip debug/source/line info).
        sb.append("-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,")
                .append("RuntimeVisibleTypeAnnotations,AnnotationDefault,")
                .append("NestHost,NestMembers,PermittedSubclasses,Record,BootstrapMethods\n");

        // Auto-detected Paper/Spigot plugin entrypoints from plugin.yml / paper-plugin.yml.
        for (String entrypoint : pluginEntrypoints) {
            sb.append("-keep public class ").append(entrypoint).append(" {\n");
            sb.append("    public <init>();\n");
            sb.append("    public void onLoad();\n");
            sb.append("    public void onEnable();\n");
            sb.append("    public void onDisable();\n");
            sb.append("}\n");
        }

        // Explicit --keep classes (preserve public API surface so external callers/tests work).
        for (String keep : config.keepClasses()) {
            sb.append("-keep public class ").append(keep).append(" {\n");
            sb.append("    public <init>(...);\n");
            sb.append("    public <methods>;\n");
            sb.append("    public <fields>;\n");
            sb.append("}\n");
        }

        // Keep @EventHandler listener methods alive while STILL allowing their names to be obfuscated.
        sb.append("-keepclassmembers,allowobfuscation class * implements org.bukkit.event.Listener {\n");
        sb.append("    @org.bukkit.event.EventHandler <methods>;\n");
        sb.append("}\n");

        // Keep enum synthetic contract methods (required by JVM Enum.valueOf / switch tables).
        sb.append("-keepclassmembers enum * {\n");
        sb.append("    public static **[] values();\n");
        sb.append("    public static ** valueOf(java.lang.String);\n");
        sb.append("}\n");

        // Keep Bukkit ConfigurationSerializable deserialize hooks if present.
        sb.append("-keep class * implements org.bukkit.configuration.serialization.ConfigurationSerializable {\n");
        sb.append("    public static ** deserialize(java.util.Map);\n");
        sb.append("    public static ** valueOf(java.util.Map);\n");
        sb.append("}\n");

        return sb.toString();
    }

    /**
     * Generates a lowercase-unique, visually confusing dictionary ({@code l}, {@code o},
     * {@code 0}, {@code 1}) that is 100% safe on case-insensitive Windows/macOS filesystems.
     */
    static void writeConfusingDictionary(Path target, Random rng, int count) throws IOException {
        char[] starts = {'l', 'o'};
        char[] rest = {'l', 'o', '0', '1'};
        List<String> words = new ArrayList<>(count);
        for (int len = 2; words.size() < count && len <= 7; len++) {
            generateWords(words, new char[len], 0, starts, rest, count);
        }
        Collections.shuffle(words, rng);
        StringBuilder out = new StringBuilder(words.size() * 8);
        for (String w : words) {
            out.append(w).append('\n');
        }
        Files.writeString(target, out.toString(), StandardCharsets.UTF_8);
    }

    private static void generateWords(List<String> out, char[] buf, int idx,
                                      char[] starts, char[] rest, int limit) {
        if (out.size() >= limit) {
            return;
        }
        if (idx == buf.length) {
            String candidate = new String(buf);
            if (!SourceVersion.isKeyword(candidate)) {
                out.add(candidate);
            }
            return;
        }
        char[] alphabet = idx == 0 ? starts : rest;
        for (char c : alphabet) {
            buf[idx] = c;
            generateWords(out, buf, idx + 1, starts, rest, limit);
            if (out.size() >= limit) {
                return;
            }
        }
    }

    private static String quote(Path path) {
        String abs = path.toAbsolutePath().toString().replace('\\', '/');
        return "'" + abs + "'";
    }
}
