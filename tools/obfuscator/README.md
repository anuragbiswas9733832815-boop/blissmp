# BlissMP Obfuscator Maker Tool

A multi-stage **Paper 1.21 / Java 21** bytecode obfuscator built directly into the BlissMP build pipeline and also available as a standalone CLI tool (`BlissObfuscator-1.0.0-all.jar`) for obfuscating any Paper/Spigot plugin JAR.

## Protection Layers

1. **Whole-Program Renaming & Flat Repackaging (Stage 1 — ProGuard 7.10)**:
   - Renames all internal classes, methods, and fields using a randomized, visually confusing lowercase-safe dictionary (`l`, `o`, `0`, `1` — safe on Windows/macOS/Linux filesystems).
   - Flattens every subpackage into a single package (`com.blissmp.o`) so crackers cannot inspect your project layout.
   - Preserves unique field names per class so Paper 1.21+'s `PluginRemapper` (`AutoRenamingTool`) loads and remaps every obfuscated class cleanly without duplicate-key crashes.
   - Auto-detects `plugin.yml` / `paper-plugin.yml` entrypoints (`main`, `loader`, `bootstrapper`) and preserves `@EventHandler` listeners (while still obfuscating their method names!).
   - Generates a private `mapping.txt` outside the JAR for decoding stack traces.

2. **Java 21 `StringConcatFactory` Desugaring (Stage 2 — ASM 9.8)**:
   - Rewrites Java 9–21 `invokedynamic` string concatenation recipes (`"points::" + uuid`) into `StringBuilder` chains before encryption so zero string fragments leak in `BootstrapMethods`.

3. **Per-Class Multi-Key UTF-16 String Encryption**:
   - Encrypts every non-empty string constant (including `static final String` `ConstantValue` fields on all internal classes and non-public constants on protected API classes) with per-class random salts/multipliers and per-string 16-bit keys.
   - Injects an isolated `private static synthetic` decryptor method inside each class (no shared global decryptor class to hook).

4. **Integer & Long Constant Obfuscation**:
   - Splits numeric constants (prices, slot indices, cooldowns, model data IDs, decryptor keys) into randomized runtime XOR/add expressions.

5. **Control-Flow Hardening (Opaque Predicates)**:
   - Injects mathematically always-false runtime branches backed by per-class static salt fields (`((salt * (salt + 1)) & 1) != 0`) to disrupt decompilers (CFR, Vineflower, JD-GUI, Procyon).

6. **Anti-Decompiler Synthetic Flags & Debug Stripping**:
   - Marks private internal methods/fields `ACC_SYNTHETIC` (strictly keeping `@EventHandler`, constructors, enums, and main-class members untouched so Paper loads every listener cleanly).
   - Strips `SourceFile`, `LineNumberTable`, `LocalVariableTable`, and `MethodParameters`.

7. **Built-in Post-Obfuscation Verifier**:
   - Runs ASM `BasicVerifier` on every method of every class in the output JAR and verifies `plugin.yml` entrypoint and `@EventHandler` contracts.

## Usage

### Automatic during plugin build
```bash
./gradlew clean build
```
Produces:
- `build/libs/BlissMP1.0.0.jar` (`BlissMP{version}.jar` — non-obfuscated build)
- `build/libs/BlissMP-obf-1.0.0.jar` (`BlissMP-obf-{version}.jar` — protected anti-crack build)
- `tools/obfuscator/build/libs/BlissObfuscator-1.0.0-all.jar` (standalone maker tool)
- `build/obfuscator/mapping.txt` (keep private — use to decode stack traces)
- `build/obfuscator/obfuscation-report.txt` (pass-by-pass audit summary)

### Standalone CLI on any Paper/Spigot plugin JAR
```bash
./obfuscate.sh -i MyPlugin.jar -o MyPlugin-obfuscated.jar -l paper-api.jar -p com.myplugin.o -m mapping.txt
```
Or directly with the standalone JAR:
```bash
java -jar BlissObfuscator-1.0.0-all.jar -i MyPlugin.jar -o MyPlugin-obfuscated.jar
```
Run `java -jar BlissObfuscator-1.0.0-all.jar --help` for all options (`--seed`, `--keep`, `--no-flow`, `--no-numbers`, etc.).
