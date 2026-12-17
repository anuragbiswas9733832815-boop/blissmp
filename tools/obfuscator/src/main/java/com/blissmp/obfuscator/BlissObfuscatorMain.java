package com.blissmp.obfuscator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;

/**
 * BlissMP Obfuscator Maker Tool — multi-stage Java 21 / Paper plugin obfuscator.
 *
 * <p>Combines Stage 1 whole-program renaming, flat repackaging, aggressive
 * overloading, and confusing dictionary generation (ProGuard 7.10) with Stage 2
 * custom ASM 9.8 bytecode hardening (Java 21 {@code StringConcatFactory}
 * desugaring, per-class multi-key UTF-16 string encryption, integer/long
 * constant splitting, opaque-predicate control-flow guards, safe synthetic
 * member hardening, debug metadata stripping, and built-in bytecode + Paper
 * listener verification).</p>
 */
public final class BlissObfuscatorMain {

    private BlissObfuscatorMain() {
    }

    public static void main(String[] args) {
        if (args.length == 0 || hasHelpFlag(args)) {
            printUsage();
            return;
        }
        try {
            ObfuscationConfig config = ObfuscationConfig.parseArgs(args);
            ObfuscationStats stats = obfuscate(config);
            System.out.print(stats.formatReport(config));
        } catch (Exception ex) {
            StackTraceElement top = ex.getStackTrace().length > 0 ? ex.getStackTrace()[0] : null;
            StackTraceElement second = ex.getStackTrace().length > 1 ? ex.getStackTrace()[1] : null;
            System.err.println("[BlissObfuscator] ERROR: " + ex.getClass().getName()
                    + ": " + ex.getMessage()
                    + (top != null ? " @ " + top : "")
                    + (second != null ? " <- " + second : ""));
            if (ex.getCause() != null) {
                StackTraceElement ct = ex.getCause().getStackTrace().length > 0
                        ? ex.getCause().getStackTrace()[0] : null;
                System.err.println("[BlissObfuscator] CAUSE: " + ex.getCause().getClass().getName()
                        + ": " + ex.getCause().getMessage() + (ct != null ? " @ " + ct : ""));
            }
            ex.printStackTrace(System.err);
            System.exit(1);
        }
    }

    public static ObfuscationStats obfuscate(ObfuscationConfig config) throws Exception {
        long startNanos = System.nanoTime();
        Path inputJar = config.inputJar().toAbsolutePath();
        Path outputJar = config.outputJar().toAbsolutePath();
        if (!Files.isRegularFile(inputJar)) {
            throw new IOException("Input JAR does not exist: " + inputJar);
        }

        ObfuscationStats stats = new ObfuscationStats();
        stats.setInputBytes(Files.size(inputJar));

        Set<String> pluginEntrypoints = PluginMetadataInspector.detectEntrypoints(inputJar);
        stats.detectedEntrypoints().addAll(pluginEntrypoints);

        Set<String> protectedClasses = new LinkedHashSet<>(pluginEntrypoints);
        protectedClasses.addAll(config.keepClasses());

        Path workDir = Files.createTempDirectory("bliss-obfuscator-");
        try {
            Path stage1Jar = inputJar;
            if (config.proguardEnabled()) {
                stage1Jar = workDir.resolve("stage1-proguard.jar");
                ProGuardStage.run(config, inputJar, stage1Jar, pluginEntrypoints, workDir);
            }

            AsmHardenerStage.run(config, stage1Jar, outputJar, protectedClasses, stats);

            if (config.verifyEnabled()) {
                JarVerifier.verify(outputJar, pluginEntrypoints, stats);
            }
        } finally {
            deleteQuietly(workDir);
        }

        stats.setOutputBytes(Files.size(outputJar));
        stats.setElapsedMillis((System.nanoTime() - startNanos) / 1_000_000L);

        if (config.reportFile() != null) {
            Path reportPath = config.reportFile().toAbsolutePath();
            if (reportPath.getParent() != null) {
                Files.createDirectories(reportPath.getParent());
            }
            Files.writeString(reportPath, stats.formatReport(config), StandardCharsets.UTF_8);
        }
        return stats;
    }

    private static boolean hasHelpFlag(String[] args) {
        for (String a : args) {
            if ("-h".equals(a) || "--help".equals(a)) {
                return true;
            }
        }
        return false;
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    private static void printUsage() {
        System.out.println("""
                BlissMP Obfuscator Maker Tool (Paper 1.21 / Java 21)

                Usage:
                  java -jar BlissObfuscator.jar -i <input.jar> -o <output.jar> [options]

                Options:
                  -i, --input <jar>       Input plugin JAR to obfuscate (required)
                  -o, --output <jar>      Output obfuscated JAR (default: <input>-obfuscated.jar)
                  -l, --library <jars>    Compile/runtime library JARs (path-separator delimited; repeatable)
                  -k, --keep <class>      Additional class name to keep public API intact (repeatable)
                  -p, --package <pkg>     Flat repackage prefix (default: com.blissmp.o)
                  -m, --mapping <file>    Write ProGuard stacktrace mapping file (keep private!)
                  -r, --report <file>     Write obfuscation statistics report
                  -s, --seed <long>       Deterministic seed for reproducible builds (default: random)
                  --no-proguard           Skip Stage 1 ProGuard renaming/repackaging
                  --no-concat-desugar     Skip Java 21 StringConcatFactory desugaring
                  --no-strings            Skip per-class UTF-16 string encryption
                  --no-numbers            Skip integer/long constant obfuscation
                  --no-flow               Skip opaque-predicate control-flow guards
                  --no-synthetic          Skip ACC_SYNTHETIC internal member hardening
                  --no-strip              Skip SourceFile/line/local-variable debug stripping
                  --no-verify             Skip post-obfuscation bytecode & Paper listener verifier
                  -h, --help              Show this help message

                Paper/Spigot plugin.yml & paper-plugin.yml entrypoints and @EventHandler
                listeners are detected and preserved automatically.
                """);
    }
}
