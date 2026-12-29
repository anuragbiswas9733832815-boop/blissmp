package com.blissmp.features.mythical.prismatic;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.io.IOException;
import java.util.UUID;

/** Main-thread Paper adapter. Never loads chunks or restores over non-air edits. */
final class PrismaticCarveWorld implements PrismaticCarveRecovery.WorldAccess {
    @Override
    public State inspect(PrismaticCarveJournal.Position position, PrismaticCarveJournal.Snapshot snapshot) throws IOException {
        Block block = loadedBlock(position);
        if (block == null) return State.UNAVAILABLE;
        // Validate even an unchanged snapshot, so corrupt entries are not silently discarded.
        BlockData original = blockData(snapshot);
        return classify(block.getType().isAir(), block.getBlockData().equals(original));
    }

    static State classify(boolean isAir, boolean sameAsOriginal) {
        if (sameAsOriginal) return State.ORIGINAL;
        return isAir ? State.PLACEHOLDER : State.CHANGED;
    }

    @Override
    public RestoreResult restore(PrismaticCarveJournal.Position position, PrismaticCarveJournal.Snapshot snapshot) throws IOException {
        Block block = loadedBlock(position);
        if (block == null) return RestoreResult.UNAVAILABLE;
        if (!block.getType().isAir()) return RestoreResult.CHANGED;
        BlockData original = blockData(snapshot);
        block.setBlockData(original, false);
        return RestoreResult.RESTORED;
    }

    @Override
    public void save(UUID worldId) throws IOException {
        World world = Bukkit.getWorld(worldId);
        if (world == null) throw new IOException("carve world unloaded before save: " + worldId);
        try { world.save(); }
        catch (RuntimeException ex) { throw new IOException("could not save carve world " + worldId, ex); }
    }

    private static Block loadedBlock(PrismaticCarveJournal.Position position) {
        World world = Bukkit.getWorld(position.world());
        if (world == null || position.y() < world.getMinHeight() || position.y() >= world.getMaxHeight()
                || !world.isChunkLoaded(position.x() >> 4, position.z() >> 4)) return null;
        return world.getBlockAt(position.x(), position.y(), position.z());
    }

    private static BlockData blockData(PrismaticCarveJournal.Snapshot snapshot) throws IOException {
        try {
            BlockData result = Bukkit.createBlockData(snapshot.blockData());
            Material type = result.getMaterial();
            if (!PrismaticCarving.isNatural(type.name())) throw new IllegalArgumentException("unsupported snapshot material");
            return result;
        } catch (IllegalArgumentException ex) {
            throw new IOException("invalid saved carve block data: " + snapshot.blockData(), ex);
        }
    }
}
