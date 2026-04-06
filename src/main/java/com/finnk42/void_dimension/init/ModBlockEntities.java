package com.finnk42.void_dimension.init;

import com.finnk42.void_dimension.VoidDimensionMod;
import com.finnk42.void_dimension.block.entity.VoidMonolithBlockEntity;
import com.finnk42.void_dimension.block.entity.VoidLevitatorBlockEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, VoidDimensionMod.MODID);

    @SuppressWarnings("null")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VoidMonolithBlockEntity>> VOID_MONOLITH_BE =
            BLOCK_ENTITIES.register("void_monolith",
                    () -> BlockEntityType.Builder.of(
                            VoidMonolithBlockEntity::new,
                            VoidDimensionMod.VOID_MONOLITH.get()
                    ).build(null));

    @SuppressWarnings("null")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VoidLevitatorBlockEntity>> VOID_LEVITATOR_BE =
            BLOCK_ENTITIES.register("void_levitator",
                    () -> BlockEntityType.Builder.of(
                            VoidLevitatorBlockEntity::new,
                            VoidDimensionMod.VOID_LEVITATOR.get()
                    ).build(null));
}
