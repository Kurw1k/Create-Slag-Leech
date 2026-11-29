package org.kurw1k.create_slag_leech.base;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;

public interface SlagLeechTrap {
    boolean canLure();

    boolean capture(SlagLeechEntity leech);

    static SlagLeechTrap find(BlockEntity blockEntity) {
        return blockEntity instanceof SlagLeechTrap legacy ? legacy : BasinTrapBehaviour.get(blockEntity);
    }
}
