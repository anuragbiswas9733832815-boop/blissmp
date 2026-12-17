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
import java.lang.annotation.Annotation;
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
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "JDK JavaCompiler must be available");

        // 1) Build a minimal Bukkit API library JAR (Listener + @EventHandler + Event)
        Path apiSrcDir = tmp.resolve("api-src");
        Path apiClassesDir = tmp.resolve("api-classes");
        Files.createDirectories(apiSrcDir.resolve("org/bukkit/event"));
        Files.createDirectories(apiClassesDir);

        Files.writeString(apiSrcDir.resolve("org/bukkit/event/Listener.java"), """
                package org.bukkit.event;
                public interface Listener {}
                """, StandardCharsets.UTF_8);

        Files.writeString(apiSrcDir.resolve("org/bukkit/event/Event.java"), """
                package org.bukkit.event;
                public class Event {
                    private final String payload;
                    public Event(String payload) { this.payload = payload; }
                    public String payload() { return payload; }
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(apiSrcDir.resolve("org/bukkit/event/EventHandler.java"), """
                package org.bukkit.event;
                import java.lang.annotation.*;
                @Target(ElementType.METHOD)
                @Retention(RetentionPolicy.RUNTIME)
                public @interface EventHandler {}
                """, StandardCharsets.UTF_8);

        compile(compiler, List.of(
                apiSrcDir.resolve("org/bukkit/event/Listener.java"),
                apiSrcDir.resolve("org/bukkit/event/Event.java"),
                apiSrcDir.resolve("org/bukkit/event/EventHandler.java")),
                apiClassesDir, null);

        Path apiJar = tmp.resolve("bukkit-stub-api.jar");
        packageJar(apiClassesDir, apiJar, null);

        // 2) Compile a realistic Paper/Java 21 plugin fixture:
        //    - public & private static final String constants
        //    - Java 21 record (equals/hashCode/toString/accessors)
        //    - enum (values/valueOf/switch)
        //    - String switch, try/catch, lambdas, StringConcatFactory, emoji/PUA
        //    - private inner Listener with @EventHandler methods
        Path srcDir = tmp.resolve("src");
        Path classesDir = tmp.resolve("classes");
        Files.createDirectories(srcDir.resolve("com/sample/secret"));
        Files.createDirectories(classesDir);

        Files.writeString(srcDir.resolve("com/sample/secret/SecretWorker.java"), """
                package com.sample.secret;

                import org.bukkit.event.Event;
                import org.bukkit.event.EventHandler;
                import org.bukkit.event.Listener;
                import java.util.function.Function;

                public class SecretWorker {
                    public static final String PUBLIC_INTERNAL_CONST = "PUBLIC_INTERNAL_SECRET_999";
                    private static final String PRIVATE_CONST = "PRIVATE_CONST_TOKEN";

                    public enum Mode {
                        ALPHA, BETA
                    }

                    public record TradeOffer(String item, int price) {}

                    private String lastEvent = "none";
                    private final int counter = 11;
                    private final long stamp = 22L;
                    private final boolean active = true;
                    private final Object tag = "TAG_OBJ";

                    private final class InnerListener implements Listener {
                        @EventHandler
                        public void onCustomEvent(Event e) {
                            lastEvent = "HANDLED::" + e.payload();
                        }
                    }

                    public Listener createListener() {
                        return new InnerListener();
                    }

                    public String lastEvent() {
                        return lastEvent;
                    }

                    public String buildMessage(String player, int amount, long timestamp) {
                        Function<String, String> formatter = s -> "concat-prefix::" + s + ":" + amount + ":" + timestamp;
                        int magic = 1337 + 42;
                        long big = 9876543210123L;
                        String emoji = "<##FFD773>🔮 \\uE067 ʙʟɪꜱꜱ ✓";

                        Mode mode = Mode.valueOf("BETA");
                        String modeLabel = switch (mode) {
                            case ALPHA -> "m-alpha";
                            case BETA -> "m-beta";
                        };

                        String sw = switch (player) {
                            case "Steve" -> "hero-steve";
                            default -> "other";
                        };

                        TradeOffer offer1 = new TradeOffer("TOTEM", 75);
                        TradeOffer offer2 = new TradeOffer("TOTEM", 75);
                        boolean recOk = offer1.equals(offer2)
                                && offer1.hashCode() == offer2.hashCode()
                                && offer1.item().equals("TOTEM")
                                && offer1.price() == 75
                                && offer1.toString().contains("TOTEM");

                        int parsed;
                        try {
                            parsed = Integer.parseInt("bad-number");
                        } catch (NumberFormatException ex) {
                            parsed = 777;
                        }

                        return formatter.apply(player)
                                + "|" + PRIVATE_CONST
                                + "|" + PUBLIC_INTERNAL_CONST
                                + "|" + modeLabel
                                + "|" + sw
                                + "|" + recOk
                                + "|" + parsed
                                + "|" + magic
                                + "|" + big
                                + "|" + emoji
                                + "|" + (counter + stamp + (active ? 1 : 0)) + ":" + tag
                                + "|PedestalLoc|DragonGames";
                    }
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("com/sample/SamplePlugin.java"), """
                package com.sample;

                import com.sample.secret.SecretWorker;
                import org.bukkit.event.Listener;

                public class SamplePlugin {
                    private final SecretWorker worker = new SecretWorker();

                    public SamplePlugin() {
                    }

                    public void onEnable() {
                    }

                    public Listener getListener() {
                        return worker.createListener();
                    }

                    public String getLastEvent() {
                        return worker.lastEvent();
                    }

                    public String runCheck(String player, int amount, long ts) {
                        return "SUPER_SECRET_KEY::" + worker.buildMessage(player, amount, ts);
                    }
                }
                """, StandardCharsets.UTF_8);

        compile(compiler, List.of(
                srcDir.resolve("com/sample/secret/SecretWorker.java"),
                srcDir.resolve("com/sample/SamplePlugin.java")),
                classesDir, apiJar);

        Path inputJar = tmp.resolve("SamplePlugin-1.0.0.jar");
        packageJar(classesDir, inputJar,
                "name: SamplePlugin\nversion: 1.0.0\nmain: com.sample.SamplePlugin\n");

        Path outputJar = tmp.resolve("SamplePlugin-1.0.0-obfuscated.jar");
        Path mappingFile = tmp.resolve("mapping.txt");
        Path reportFile = tmp.resolve("report.txt");

        ObfuscationConfig config = ObfuscationConfig.builder(inputJar, outputJar)
                .addLibrary(apiJar)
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
        assertTrue(stats.classesProcessed() >= 5);
        assertTrue(stats.concatSitesDesugared() >= 2, "StringConcatFactory sites must be desugared");
        assertTrue(stats.stringsEncrypted() >= 10, "Strings must be encrypted");
        assertTrue(stats.numbersObfuscated() >= 2, "Integer/long constants must be obfuscated");
        assertTrue(stats.opaquePredicatesInjected() >= 1, "Opaque predicates must be injected");
        assertEquals(1, stats.verifiedEventHandlers(), "Exactly 1 @EventHandler must survive intact");
        assertTrue(stats.verifiedClasses() >= 5, "All classes must pass ASM BasicVerifier");

        // 3) Inspect obfuscated JAR: verify repackaging, debug stripping, and ZERO plaintext secrets.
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
                for (String secret : List.of(
                        "SUPER_SECRET_KEY",
                        "PRIVATE_CONST_TOKEN",
                        "PUBLIC_INTERNAL_SECRET_999",
                        "PedestalLoc",
                        "DragonGames",
                        "concat-prefix::",
                        "HANDLED::",
                        "hero-steve")) {
                    assertFalse(rawAscii.contains(secret),
                            "Plaintext secret '" + secret + "' leaked in " + je.getName());
                }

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

        // 4) Load and EXECUTE the obfuscated JAR in an isolated URLClassLoader, including
        //    simulating Paper's @EventHandler discovery & invocation on the obfuscated Listener!
        try (URLClassLoader cl = new URLClassLoader(
                new URL[]{apiJar.toUri().toURL(), outputJar.toUri().toURL()}, null)) {
            Class<?> pluginCls = Class.forName("com.sample.SamplePlugin", true, cl);
            Object instance = pluginCls.getDeclaredConstructor().newInstance();

            Method runCheck = pluginCls.getMethod("runCheck", String.class, int.class, long.class);
            Object result = runCheck.invoke(instance, "Steve", 75, 1700000000L);
            String expected = "SUPER_SECRET_KEY::concat-prefix::Steve:75:1700000000"
                    + "|PRIVATE_CONST_TOKEN|PUBLIC_INTERNAL_SECRET_999"
                    + "|m-beta|hero-steve|true|777|1379|9876543210123"
                    + "|<##FFD773>🔮 \uE067 ʙʟɪꜱꜱ ✓|34:TAG_OBJ|PedestalLoc|DragonGames";
            assertEquals(expected, result,
                    "Obfuscated bytecode must execute with 100% identical runtime behavior");

            // Simulate Paper's JavaPluginLoader Listener discovery & dispatch
            Object listener = pluginCls.getMethod("getListener").invoke(instance);
            @SuppressWarnings("unchecked")
            Class<? extends Annotation> ehAnno = (Class<? extends Annotation>)
                    Class.forName("org.bukkit.event.EventHandler", true, cl);
            Class<?> eventCls = Class.forName("org.bukkit.event.Event", true, cl);
            Object eventObj = eventCls.getDeclaredConstructor(String.class).newInstance("ORB_OK");

            int invokedHandlers = 0;
            for (Method m : listener.getClass().getDeclaredMethods()) {
                if (m.getAnnotation(ehAnno) != null) {
                    assertFalse(m.isSynthetic(), "@EventHandler must not be synthetic");
                    assertFalse(m.isBridge(), "@EventHandler must not be bridge");
                    m.setAccessible(true);
                    m.invoke(listener, eventObj);
                    invokedHandlers++;
                }
            }
            assertEquals(1, invokedHandlers, "Paper Listener discovery must find & invoke @EventHandler");
            assertEquals("HANDLED::ORB_OK", pluginCls.getMethod("getLastEvent").invoke(instance));
        }
    }

    private static void compile(JavaCompiler compiler, List<Path> sources, Path outDir, Path cpJar)
            throws IOException {
        List<String> opts = new ArrayList<>(List.of("-g", "-d", outDir.toString()));
        if (cpJar != null) {
            opts.add("-cp");
            opts.add(cpJar.toString());
        }
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            var units = fm.getJavaFileObjectsFromPaths(sources);
            Boolean ok = compiler.getTask(null, fm, null, opts, null, units).call();
            assertTrue(Boolean.TRUE.equals(ok), "Fixture compilation must succeed");
        }
    }

    private static void packageJar(Path classesDir, Path targetJar, String pluginYml) throws IOException {
        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(targetJar))) {
            if (pluginYml != null) {
                jos.putNextEntry(new JarEntry("plugin.yml"));
                jos.write(pluginYml.getBytes(StandardCharsets.UTF_8));
                jos.closeEntry();
            }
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
    }
}
