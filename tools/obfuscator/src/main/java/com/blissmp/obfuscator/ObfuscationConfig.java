package com.blissmp.obfuscator;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Configuration model and CLI parser for {@link BlissObfuscatorMain}.
 */
public final class ObfuscationConfig {

    private final Path inputJar;
    private final Path outputJar;
    private final List<Path> libraries;
    private final Set<String> keepClasses;
    private final String repackagePrefix;
    private final Path mappingFile;
    private final Path reportFile;
    private final long seed;
    private final boolean proguardEnabled;
    private final boolean desugarConcatEnabled;
    private final boolean stringEncryptionEnabled;
    private final boolean numberObfuscationEnabled;
    private final boolean flowObfuscationEnabled;
    private final boolean antiDecompilerEnabled;
    private final boolean metadataStripEnabled;
    private final boolean verifyEnabled;

    private ObfuscationConfig(Builder b) {
        this.inputJar = b.inputJar;
        this.outputJar = b.outputJar;
        this.libraries = Collections.unmodifiableList(new ArrayList<>(b.libraries));
        this.keepClasses = Collections.unmodifiableSet(new LinkedHashSet<>(b.keepClasses));
        this.repackagePrefix = b.repackagePrefix;
        this.mappingFile = b.mappingFile;
        this.reportFile = b.reportFile;
        this.seed = b.seed;
        this.proguardEnabled = b.proguardEnabled;
        this.desugarConcatEnabled = b.desugarConcatEnabled;
        this.stringEncryptionEnabled = b.stringEncryptionEnabled;
        this.numberObfuscationEnabled = b.numberObfuscationEnabled;
        this.flowObfuscationEnabled = b.flowObfuscationEnabled;
        this.antiDecompilerEnabled = b.antiDecompilerEnabled;
        this.metadataStripEnabled = b.metadataStripEnabled;
        this.verifyEnabled = b.verifyEnabled;
    }

    public Path inputJar() {
        return inputJar;
    }

    public Path outputJar() {
        return outputJar;
    }

    public List<Path> libraries() {
        return libraries;
    }

    public Set<String> keepClasses() {
        return keepClasses;
    }

    public String repackagePrefix() {
        return repackagePrefix;
    }

    public Path mappingFile() {
        return mappingFile;
    }

    public Path reportFile() {
        return reportFile;
    }

    public long seed() {
        return seed;
    }

    public boolean proguardEnabled() {
        return proguardEnabled;
    }

    public boolean desugarConcatEnabled() {
        return desugarConcatEnabled;
    }

    public boolean stringEncryptionEnabled() {
        return stringEncryptionEnabled;
    }

    public boolean numberObfuscationEnabled() {
        return numberObfuscationEnabled;
    }

    public boolean flowObfuscationEnabled() {
        return flowObfuscationEnabled;
    }

    public boolean antiDecompilerEnabled() {
        return antiDecompilerEnabled;
    }

    public boolean metadataStripEnabled() {
        return metadataStripEnabled;
    }

    public boolean verifyEnabled() {
        return verifyEnabled;
    }

    public static Builder builder(Path inputJar, Path outputJar) {
        return new Builder(inputJar, outputJar);
    }

    public static ObfuscationConfig parseArgs(String[] args) {
        Path input = null;
        Path output = null;
        List<Path> libs = new ArrayList<>();
        Set<String> keeps = new LinkedHashSet<>();
        String pkg = "com.blissmp.o";
        Path mapping = null;
        Path report = null;
        Long seed = null;
        boolean proguard = true;
        boolean desugarConcat = true;
        boolean strings = true;
        boolean numbers = true;
        boolean flow = true;
        boolean antiDecomp = true;
        boolean strip = true;
        boolean verify = true;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "-i", "--input" -> input = Path.of(requireValue(args, ++i, arg));
                case "-o", "--output" -> output = Path.of(requireValue(args, ++i, arg));
                case "-l", "--library", "--lib" -> {
                    String raw = requireValue(args, ++i, arg);
                    for (String part : raw.split(java.io.File.pathSeparator)) {
                        if (!part.isBlank()) {
                            libs.add(Path.of(part.trim()));
                        }
                    }
                }
                case "-k", "--keep" -> keeps.add(requireValue(args, ++i, arg).trim());
                case "-p", "--package" -> pkg = requireValue(args, ++i, arg).trim();
                case "-m", "--mapping" -> mapping = Path.of(requireValue(args, ++i, arg));
                case "-r", "--report" -> report = Path.of(requireValue(args, ++i, arg));
                case "-s", "--seed" -> seed = Long.parseLong(requireValue(args, ++i, arg));
                case "--no-proguard" -> proguard = false;
                case "--no-concat-desugar" -> desugarConcat = false;
                case "--no-strings" -> strings = false;
                case "--no-numbers" -> numbers = false;
                case "--no-flow" -> flow = false;
                case "--no-synthetic" -> antiDecomp = false;
                case "--no-strip" -> strip = false;
                case "--no-verify" -> verify = false;
                default -> {
                    if (arg.startsWith("-")) {
                        throw new IllegalArgumentException("Unknown option: " + arg);
                    }
                    if (input == null) {
                        input = Path.of(arg);
                    } else if (output == null) {
                        output = Path.of(arg);
                    } else {
                        throw new IllegalArgumentException("Unexpected argument: " + arg);
                    }
                }
            }
        }

        if (input == null) {
            throw new IllegalArgumentException("Missing required input JAR (-i / --input).");
        }
        if (output == null) {
            String name = input.getFileName().toString();
            String obfName = name.endsWith(".jar")
                    ? name.substring(0, name.length() - 4) + "-obfuscated.jar"
                    : name + "-obfuscated.jar";
            output = input.toAbsolutePath().getParent().resolve(obfName);
        }

        Builder builder = builder(input, output)
                .repackagePrefix(pkg)
                .mappingFile(mapping)
                .reportFile(report)
                .seed(seed != null ? seed : new SecureRandom().nextLong())
                .proguardEnabled(proguard)
                .desugarConcatEnabled(desugarConcat)
                .stringEncryptionEnabled(strings)
                .numberObfuscationEnabled(numbers)
                .flowObfuscationEnabled(flow)
                .antiDecompilerEnabled(antiDecomp)
                .metadataStripEnabled(strip)
                .verifyEnabled(verify);
        libs.forEach(builder::addLibrary);
        keeps.forEach(builder::addKeepClass);
        return builder.build();
    }

    private static String requireValue(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Option " + flag + " requires a value.");
        }
        return args[index];
    }

    public static final class Builder {
        private final Path inputJar;
        private final Path outputJar;
        private final List<Path> libraries = new ArrayList<>();
        private final Set<String> keepClasses = new LinkedHashSet<>();
        private String repackagePrefix = "com.blissmp.o";
        private Path mappingFile;
        private Path reportFile;
        private long seed = new SecureRandom().nextLong();
        private boolean proguardEnabled = true;
        private boolean desugarConcatEnabled = true;
        private boolean stringEncryptionEnabled = true;
        private boolean numberObfuscationEnabled = true;
        private boolean flowObfuscationEnabled = true;
        private boolean antiDecompilerEnabled = true;
        private boolean metadataStripEnabled = true;
        private boolean verifyEnabled = true;

        private Builder(Path inputJar, Path outputJar) {
            this.inputJar = inputJar;
            this.outputJar = outputJar;
        }

        public Builder addLibrary(Path lib) {
            if (lib != null) {
                this.libraries.add(lib);
            }
            return this;
        }

        public Builder addKeepClass(String className) {
            if (className != null && !className.isBlank()) {
                this.keepClasses.add(className.trim());
            }
            return this;
        }

        public Builder repackagePrefix(String pkg) {
            this.repackagePrefix = pkg == null ? "" : pkg.trim();
            return this;
        }

        public Builder mappingFile(Path mappingFile) {
            this.mappingFile = mappingFile;
            return this;
        }

        public Builder reportFile(Path reportFile) {
            this.reportFile = reportFile;
            return this;
        }

        public Builder seed(long seed) {
            this.seed = seed;
            return this;
        }

        public Builder proguardEnabled(boolean enabled) {
            this.proguardEnabled = enabled;
            return this;
        }

        public Builder desugarConcatEnabled(boolean enabled) {
            this.desugarConcatEnabled = enabled;
            return this;
        }

        public Builder stringEncryptionEnabled(boolean enabled) {
            this.stringEncryptionEnabled = enabled;
            return this;
        }

        public Builder numberObfuscationEnabled(boolean enabled) {
            this.numberObfuscationEnabled = enabled;
            return this;
        }

        public Builder flowObfuscationEnabled(boolean enabled) {
            this.flowObfuscationEnabled = enabled;
            return this;
        }

        public Builder antiDecompilerEnabled(boolean enabled) {
            this.antiDecompilerEnabled = enabled;
            return this;
        }

        public Builder metadataStripEnabled(boolean enabled) {
            this.metadataStripEnabled = enabled;
            return this;
        }

        public Builder verifyEnabled(boolean enabled) {
            this.verifyEnabled = enabled;
            return this;
        }

        public ObfuscationConfig build() {
            return new ObfuscationConfig(this);
        }
    }
}
