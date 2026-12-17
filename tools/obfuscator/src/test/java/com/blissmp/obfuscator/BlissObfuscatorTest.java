package com.blissmp.obfuscator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class BlissObfuscatorTest {

    @Test
    void stringCipherRoundTripsAsciiEmojiPuaAndBoundaryChars() {
        String[] samples = {
                "PedestalLoc",
                "<##FFD773>🔮 &aBliss Point launch orb activated!",
                "\uE067\u0000\uFFFF✦ ʙʟɪꜱꜱ ɪᴛᴇᴍ ʀᴇᴄɪᴘᴇꜱ ✓ 🗡",
                "points::12345678-1234-1234-1234-1234567890ab"
        };
        for (String plain : samples) {
            String enc = StringEncryptionPass.transform(plain, 12345, 23456, 37, 53, 0x5F3759DF);
            assertNotEquals(plain, enc, "Encrypted string must differ from plaintext");
            String dec = StringEncryptionPass.transform(enc, 12345, 23456, 37, 53, 0x5F3759DF);
            assertEquals(plain, dec, "Decrypted string must match original bit-for-bit");
        }
    }

    @Test
    void fullPipelineObfuscatesExecutesAndHidesAllSecrets(@TempDir Path tmp) throws Exception {
        Path srcDir = tmp.resolve("src");
        Path classesDir = tmp.resolve("classes");
        Files.createDirectories(srcDir.resolve("com/sample/secret"));
        Files.createDirectories(classesDir);

        // Compile a realistic multi-class plugin fixture with strings, concat, numbers, lambdas, enum.
        Files.writeString(srcDir.resolve("com/sample/secret/SecretWorker.java"), """
                package com.sample.secret;

                import java.util.function.Function;

                public class SecretWorker {
                    private static final String PRIVATE_CONST = "PRIVATE_CONST_TOKEN";

                    public enum Mode {
                        ALPHA, BETA
                    }

                    public String buildMessage(String player, int amount, long timestamp) {
                        Function<String, String> formatter = s -> "concat-prefix::" + s + ":" + amount + ":" + timestamp;
                        int magic = 1337 + 42;
                        long big = 9876543210123L;
                        String emoji = "<##FFD773>🔮 \\uE067 ʙʟɪꜱꜱ ✓";
                        return formatter.apply(player) + "|" + PRIVATE_CONST + "|" + Mode.valueOf("BETA").name()
                                + "|" + magic + "|" + big + "|" + emoji + "|PedestalLoc|DragonGames";
                    }
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("com/sample/SamplePlugin.java"), """
                package com.sample;

                import com.sample.secret.SecretWorker;

                public class SamplePlugin {
                    private final SecretWorker worker = new SecretWorker();

                    public SamplePlugin() {
                    }

                    public void onEnable() {
                    }

                    public String runCheck(String player, int amount, long ts) {
                        return "SUPER_SECRET_KEY::" + worker.buildMessage(player, amount, ts);
                    }
                }
                """, StandardCharsets.UTF_8);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "JDK JavaCompiler must be available");
        List<Path> javaFiles = List.of(
                srcDir.resolve("com/sample/secret/SecretWorker.java"),
                srcDir.resolve("com/sample/SamplePlugin.java"));
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            var units = fm.getJavaFileObjectsFromPaths(javaFiles);
            Boolean ok = compiler.getTask(null, fm, null,
                    List.of("-g", "-d", classesDir.toString()), null, units).call();
            assertTrue(Boolean.TRUE.equals(ok), "Fixture compilation must succeed");
        }

        // Package fixture + plugin.yml into input JAR
        Path inputJar = tmp.resolve("SamplePlugin-1.0.0.jar");
        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(inputJar))) {
            JarEntry yml = new JarEntry("plugin.yml");
            jos.putNextEntry(yml);
            jos.write("name: SamplePlugin\nversion: 1.0.0\nmain: com.sample.SamplePlugin\n"
                    .getBytes(StandardCharsets.UTF_8));
            jos.closeEntry();

            try (Stream<Path> walk = Files.walk(classesDir)) {
                List<Path> classFiles = walk.filter(Files::isRegularFile).toList();
                for (Path cf : classFiles) {
                    String rel = classesDir.relativize(cf).toString().replace('\\', '/');
                    jos.putNextEntry(new JarEntry(rel));
                    jos.write(Files.readAllBytes(cf));
                    jos.closeEntry();
                }
            }
        }

        Path outputJar = tmp.resolve("SamplePlugin-1.0.0-obfuscated.jar");
        Path mappingFile = tmp.resolve("mapping.txt");
        Path reportFile = tmp.resolve("report.txt");

        ObfuscationConfig config = ObfuscationConfig.builder(inputJar, outputJar)
                .addKeepClass("com.sample.SamplePlugin")
                .repackagePrefix("com.sample.o")
                .mappingFile(mappingFile)
                .reportFile(reportFile)
                .seed(42424242L)
                .build();

        ObfuscationStats stats = BlissObfuscatorMain.obfuscate(config);

        assertTrue(Files.isRegularFile(outputJar));
        assertTrue(Files.isRegularFile(mappingFile));
        assertTrue(Files.isRegularFile(reportFile));
        assertTrue(stats.detectedEntrypoints().contains("com.sample.SamplePlugin"));
        assertTrue(stats.classesProcessed() >= 3);
        assertTrue(stats.concatSitesDesugared() >= 2, "StringConcatFactory sites must be desugared");
        assertTrue(stats.stringsEncrypted() >= 6, "Strings must be encrypted");
        assertTrue(stats.numbersObfuscated() >= 2, "Integer/long constants must be obfuscated");
        assertTrue(stats.opaquePredicatesInjected() >= 1, "Opaque predicates must be injected");
        assertTrue(stats.verifiedClasses() >= 3, "All classes must pass ASM BasicVerifier");

        // Inspect obfuscated JAR: verify repackaging, debug stripping, and ZERO plaintext secrets.
        List<String> classNames = new ArrayList<>();
        try (JarFile jar = new JarFile(outputJar.toFile())) {
            assertNotNull(jar.getJarEntry("plugin.yml"), "plugin.yml must be preserved");
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry je = entries.nextElement();
                if (!je.getName().endsWith(".class")) {
                    continue;
                }
                classNames.add(je.getName());
                byte[] bytes;
                try (InputStream in = jar.getInputStream(je)) {
                    bytes = in.readAllBytes();
                }
                String rawAscii = new String(bytes, StandardCharsets.ISO_8859_1);
                assertFalse(rawAscii.contains("SUPER_SECRET_KEY"),
                        "Plaintext SUPER_SECRET_KEY leaked in " + je.getName());
                assertFalse(rawAscii.contains("PRIVATE_CONST_TOKEN"),
                        "Plaintext PRIVATE_CONST_TOKEN leaked in " + je.getName());
                assertFalse(rawAscii.contains("PedestalLoc"),
                        "Plaintext PedestalLoc leaked in " + je.getName());
                assertFalse(rawAscii.contains("DragonGames"),
                        "Plaintext DragonGames leaked in " + je.getName());
                assertFalse(rawAscii.contains("concat-prefix::"),
                        "Plaintext concat-prefix:: leaked in " + je.getName());

                ClassNode cn = new ClassNode(Opcodes.ASM9);
                new ClassReader(bytes).accept(cn, 0);
                assertNull(cn.sourceFile, "SourceFile must be stripped in " + je.getName());
                for (MethodNode mn : cn.methods) {
                    assertTrue(mn.localVariables == null || mn.localVariables.isEmpty(),
                            "LocalVariableTable must be stripped");
                    if (mn.instructions != null) {
                        for (AbstractInsnNode insn = mn.instructions.getFirst();
                             insn != null; insn = insn.getNext()) {
                            assertFalse(insn instanceof LineNumberNode,
                                    "LineNumberTable must be stripped");
                        }
                    }
                }
            }
        }

        assertTrue(classNames.contains("com/sample/SamplePlugin.class"),
                "Main plugin entrypoint must stay at com/sample/SamplePlugin.class");
        assertFalse(classNames.contains("com/sample/secret/SecretWorker.class"),
                "Internal SecretWorker class must be renamed and repackaged");
        assertTrue(classNames.stream().anyMatch(n -> n.startsWith("com/sample/o/")),
                "Internal classes must be flat-repackaged under com/sample/o/");

        // Load and EXECUTE the obfuscated JAR in an isolated URLClassLoader!
        try (URLClassLoader cl = new URLClassLoader(new URL[]{outputJar.toUri().toURL()}, null)) {
            Class<?> pluginCls = Class.forName("com.sample.SamplePlugin", true, cl);
            Object instance = pluginCls.getDeclaredConstructor().newInstance();
            Method runCheck = pluginCls.getMethod("runCheck", String.class, int.class, long.class);
            Object result = runCheck.invoke(instance, "Steve", 75, 1700000000L);
            String expected = "SUPER_SECRET_KEY::concat-prefix::Steve:75:1700000000"
                    + "|PRIVATE_CONST_TOKEN|BETA|1379|9876543210123"
                    + "|<##FFD773>🔮 \uE067 ʙʟɪꜱꜱ ✓|PedestalLoc|DragonGames";
            assertEquals(expected, result,
                    "Obfuscated bytecode must execute with 100% identical runtime behavior");
        }
    }
}
