package org.kurw1k.create_slag_leech.entity;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kurw1k.create_slag_leech.CreateSlagLeech;

public class SoundEvents {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, CreateSlagLeech.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> SLAG_LEECH_STEP = register("slag_leech_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CONVEYOR_JAM = register("conveyor_jam");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMPRESSION_COMPLETE = register("compression_complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> AMBIENT_HUNGRY = register("slag_leech_ambient");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CreateSlagLeech.MOD_ID, name)));
    }

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
