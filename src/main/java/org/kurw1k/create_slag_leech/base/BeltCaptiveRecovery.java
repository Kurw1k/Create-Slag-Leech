package org.kurw1k.create_slag_leech.base;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.kurw1k.create_slag_leech.CreateSlagLeech;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = CreateSlagLeech.MOD_ID)
public final class BeltCaptiveRecovery extends SavedData {
    private static final String ID = CreateSlagLeech.MOD_ID + "_belt_captives";
    private static final Factory<BeltCaptiveRecovery> FACTORY = new Factory<>(BeltCaptiveRecovery::new, BeltCaptiveRecovery::load);
    private final List<Captive> pending = new ArrayList<>();

    private record Captive(BlockPos origin, CompoundTag entity) {}

    static void queue(ServerLevel level, BlockPos origin, CompoundTag entity) {
        BeltCaptiveRecovery data = level.getDataStorage().computeIfAbsent(FACTORY, ID);
        data.pending.add(new Captive(origin.immutable(), entity.copy()));
        data.setDirty();
    }

    @SubscribeEvent
    public static void releaseFromBrokenBelts(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) return;
        BeltCaptiveRecovery data = level.getDataStorage().get(FACTORY, ID);
        if (data != null && data.pending.removeIf(captive -> level.hasChunkAt(captive.origin())
                && BeltJamBehaviour.spawnCaptive(level, captive.origin(), captive.entity()))) data.setDirty();
    }

    private static BeltCaptiveRecovery load(CompoundTag tag, HolderLookup.Provider registries) {
        BeltCaptiveRecovery data = new BeltCaptiveRecovery();
        for (Tag entry : tag.getList("Captives", Tag.TAG_COMPOUND)) {
            CompoundTag captive = (CompoundTag) entry;
            if (captive.contains("Entity", Tag.TAG_COMPOUND)) {
                data.pending.add(new Captive(BlockPos.of(captive.getLong("Origin")), captive.getCompound("Entity")));
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag entries = new ListTag();
        for (Captive captive : pending) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Origin", captive.origin().asLong());
            entry.put("Entity", captive.entity().copy());
            entries.add(entry);
        }
        tag.put("Captives", entries);
        return tag;
    }
}
