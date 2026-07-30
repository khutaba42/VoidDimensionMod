package com.finnk42.void_dimension.block.entity;

import com.finnk42.void_dimension.VoidDimensionMod;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Per-level reference counter for chunks force-loaded by Void Monoliths.
 *
 * Minecraft's own forced-chunk set ({@code ServerLevel.setChunkForced}) is a plain
 * add/remove with no notion of <em>who</em> forced a chunk, so two monoliths whose
 * rings overlap would unforce each other's shared chunks. This keeps a count per
 * chunk: the first force actually loads it, the last unforce actually releases it.
 * Persisted per level so the counts survive restarts alongside the vanilla set.
 */
public class MonolithChunkLoader extends SavedData {

    private static final String DATA_NAME = VoidDimensionMod.MODID + "_forced_chunks";

    private final Long2IntOpenHashMap refCounts = new Long2IntOpenHashMap();

    public MonolithChunkLoader() {
        refCounts.defaultReturnValue(0);
    }

    public static MonolithChunkLoader get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MonolithChunkLoader::new, MonolithChunkLoader::load, null),
                DATA_NAME);
    }

    /** Add one reference to a chunk; loads it if this is the first reference. */
    public void force(ServerLevel level, long chunk) {
        int prev = refCounts.get(chunk);
        if (prev == 0) {
            level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), true);
        }
        refCounts.put(chunk, prev + 1);
        setDirty();
    }

    /** Remove one reference from a chunk; releases it once the last reference is gone. */
    public void unforce(ServerLevel level, long chunk) {
        int prev = refCounts.get(chunk);
        if (prev <= 1) {
            refCounts.remove(chunk);
            level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false);
        } else {
            refCounts.put(chunk, prev - 1);
        }
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] keys = new long[refCounts.size()];
        int[] vals = new int[refCounts.size()];
        int i = 0;
        for (Long2IntMap.Entry e : refCounts.long2IntEntrySet()) {
            keys[i] = e.getLongKey();
            vals[i] = e.getIntValue();
            i++;
        }
        tag.putLongArray("Chunks", keys);
        tag.putIntArray("Counts", vals);
        return tag;
    }

    public static MonolithChunkLoader load(CompoundTag tag, HolderLookup.Provider registries) {
        MonolithChunkLoader data = new MonolithChunkLoader();
        long[] keys = tag.getLongArray("Chunks");
        int[] vals = tag.getIntArray("Counts");
        for (int i = 0; i < keys.length && i < vals.length; i++) {
            data.refCounts.put(keys[i], vals[i]);
        }
        return data;
    }
}
