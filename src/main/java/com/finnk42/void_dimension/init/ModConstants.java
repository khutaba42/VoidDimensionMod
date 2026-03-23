package com.finnk42.void_dimension.init;

import com.finnk42.void_dimension.VoidDimensionMod;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public class ModConstants {
    //* Define the resource key for the void dimension so we can check it later when placing the monolith and when teleporting. This is a more robust way to check for the dimension than using strings, and it also allows us to easily change the dimension ID in one place if we need to.
    @SuppressWarnings("null") //? Suppress null warnings for the resource key, since it is set correctly and won't cause issues but the compiler is being annoying about it.
    public static final ResourceKey<Level> VOID_DIMENSION_KEY = ResourceKey.create(
        Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath(VoidDimensionMod.MODID, "the_void")
    );
}
