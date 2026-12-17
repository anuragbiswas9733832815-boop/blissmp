package com.blissmp.obfuscator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Aggregated counters and formatted report produced by {@link BlissObfuscatorMain}.
 */
public final class ObfuscationStats {

    private long inputBytes;
    private long outputBytes;
    private long elapsedMillis;
    private int classesProcessed;
    private int resourcesCopied;
    private int concatSitesDesugared;
    private int stringsEncrypted;
    private int stringDecryptorsInjected;
    private int numbersObfuscated;
    private int opaquePredicatesInjected;
    private int syntheticMembersMarked;
    private int debugItemsStripped;
    private int verifiedClasses;
    private int verifiedEventHandlers;
    private final List<String> detectedEntrypoints = new ArrayList<>();

    public long inputBytes() {
        return inputBytes;
    }

    public void setInputBytes(long inputBytes) {
        this.inputBytes = inputBytes;
    }

    public long outputBytes() {
        return outputBytes;
    }

    public void setOutputBytes(long outputBytes) {
        this.outputBytes = outputBytes;
    }

    public long elapsedMillis() {
        return elapsedMillis;
    }

    public void setElapsedMillis(long elapsedMillis) {
        this.elapsedMillis = elapsedMillis;
    }

    public int classesProcessed() {
        return classesProcessed;
    }

    public void incClassesProcessed() {
        classesProcessed++;
    }

    public int resourcesCopied() {
        return resourcesCopied;
    }

    public void incResourcesCopied() {
        resourcesCopied++;
    }

    public int concatSitesDesugared() {
        return concatSitesDesugared;
    }

    public void incConcatSitesDesugared() {
        concatSitesDesugared++;
    }

    public int stringsEncrypted() {
        return stringsEncrypted;
    }

    public void incStringsEncrypted() {
        stringsEncrypted++;
    }

    public int stringDecryptorsInjected() {
        return stringDecryptorsInjected;
    }

    public void incStringDecryptorsInjected() {
        stringDecryptorsInjected++;
    }

    public int numbersObfuscated() {
        return numbersObfuscated;
    }

    public void incNumbersObfuscated() {
        numbersObfuscated++;
    }

    public int opaquePredicatesInjected() {
        return opaquePredicatesInjected;
    }

    public void incOpaquePredicatesInjected() {
        opaquePredicatesInjected++;
    }

    public int syntheticMembersMarked() {
        return syntheticMembersMarked;
    }

    public void incSyntheticMembersMarked() {
        syntheticMembersMarked++;
    }

    public int debugItemsStripped() {
        return debugItemsStripped;
    }

    public void addDebugItemsStripped(int count) {
        debugItemsStripped += count;
    }

    public int verifiedClasses() {
        return verifiedClasses;
    }

    public void setVerifiedClasses(int verifiedClasses) {
        this.verifiedClasses = verifiedClasses;
    }

    public int verifiedEventHandlers() {
        return verifiedEventHandlers;
    }

    public void setVerifiedEventHandlers(int verifiedEventHandlers) {
        this.verifiedEventHandlers = verifiedEventHandlers;
    }

    public List<String> detectedEntrypoints() {
        return detectedEntrypoints;
    }

    public String formatReport(ObfuscationConfig config) {
        StringBuilder sb = new StringBuilder();
        sb.append("============================================================").append('\n');
        sb.append("  BlissMP Obfuscator Maker Tool — Build Report").append('\n');
        sb.append("============================================================").append('\n');
        sb.append("Input JAR             : ").append(pathName(config.inputJar())).append(" (").append(inputBytes).append(" bytes)").append('\n');
        sb.append("Output JAR            : ").append(pathName(config.outputJar())).append(" (").append(outputBytes).append(" bytes)").append('\n');
        sb.append("Obfuscation Seed      : ").append(Long.toHexString(config.seed()).toUpperCase(Locale.ROOT)).append('\n');
        sb.append("Repackage Target      : ").append(config.repackagePrefix().isEmpty() ? "<default>" : config.repackagePrefix()).append('\n');
        sb.append("Detected Entrypoints  : ").append(detectedEntrypoints.isEmpty() ? "<none>" : String.join(", ", detectedEntrypoints)).append('\n');
        if (config.mappingFile() != null) {
            sb.append("ProGuard Mapping      : ").append(config.mappingFile()).append('\n');
        }
        sb.append("------------------------------------------------------------").append('\n');
        sb.append("Stage 1 ProGuard      : ").append(config.proguardEnabled() ? "ENABLED (rename, flat repackage, Paper-safe)" : "DISABLED").append('\n');
        sb.append("Classes Processed     : ").append(classesProcessed).append('\n');
        sb.append("Resources Preserved   : ").append(resourcesCopied).append('\n');
        sb.append("StringConcat Desugared: ").append(concatSitesDesugared).append('\n');
        sb.append("Strings Encrypted     : ").append(stringsEncrypted).append(" across ").append(stringDecryptorsInjected).append(" per-class decryptors").append('\n');
        sb.append("Constants Obfuscated  : ").append(numbersObfuscated).append('\n');
        sb.append("Opaque Flow Guards    : ").append(opaquePredicatesInjected).append('\n');
        sb.append("Synthetic Hardening   : ").append(syntheticMembersMarked).append(" internal members").append('\n');
        sb.append("Debug Items Stripped  : ").append(debugItemsStripped).append('\n');
        sb.append("Bytecode Verification : ").append(config.verifyEnabled()
                ? "PASSED (" + verifiedClasses + " classes, " + verifiedEventHandlers + " @EventHandler methods)"
                : "SKIPPED").append('\n');
        sb.append("Elapsed Time          : ").append(elapsedMillis).append(" ms").append('\n');
        sb.append("============================================================").append('\n');
        return sb.toString();
    }

    private static String pathName(Path path) {
        return path == null ? "<null>" : path.toString();
    }
}
