package com.finnk42.void_dimension;

import com.finnk42.void_dimension.block.VoidLevitatorBlock;
import com.finnk42.void_dimension.block.VoidMonolithBlock;
import com.finnk42.void_dimension.init.ModBlockEntities;
import com.finnk42.void_dimension.item.VoidTeleporterItem;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;


@Mod(VoidDimensionMod.MODID)
public class VoidDimensionMod {
    // * Define the mod ID as a constant. This is used to identify your mod in the game and in resource locations.
    //! Must be the same as the modid found in gradle.properties.
    public static final String MODID = "void_dimension";

    //* Create items/blocks/.. (deferred) registries so we can register our new items/blocks/.. to the game.

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);

    //* Register items/blocks/..

    // Register the "Void Teleporter" item.
    public static final DeferredItem<Item> VOID_TELEPORTER = ITEMS.register(
        "void_teleporter",
        () -> new VoidTeleporterItem(new Item.Properties().stacksTo(1))
    );

    // Register the "Void Monolith" block.
    @SuppressWarnings("null")
    public static final DeferredBlock<Block> VOID_MONOLITH = BLOCKS.register(
        "void_monolith",
        () -> new VoidMonolithBlock(
            Block.Properties.of()
            .mapColor(MapColor.COLOR_LIGHT_GRAY)
            .strength(5.0f, 1200.0f)
            .lightLevel((state) -> state.getValue(VoidMonolithBlock.ACTIVE) ? 15 : 0)
            .sound(SoundType.AMETHYST)
            .noOcclusion())
    );
    // Register the Item for the Monolith so it can be in your inventory
    @SuppressWarnings("null")
    public static final DeferredItem<Item> VOID_MONOLITH_ITEM = ITEMS.register(
        "void_monolith",
        () -> new net.minecraft.world.item.BlockItem(
            VOID_MONOLITH.get(),
            new Item.Properties())
    );

    // ── NEW: Register the "Void Levitator" block ──
    @SuppressWarnings("null")
    public static final DeferredBlock<Block> VOID_LEVITATOR = BLOCKS.register(
        "void_levitator",
        () -> new VoidLevitatorBlock(
            Block.Properties.of()
            .mapColor(MapColor.COLOR_CYAN)
            .strength(4.0f, 1200.0f)
            .lightLevel((state) -> state.getValue(VoidLevitatorBlock.ACTIVE) ? 10 : 0)
            .sound(SoundType.AMETHYST_CLUSTER))
    );
    // Register the Item for the Levitator
    @SuppressWarnings("null")
    public static final DeferredItem<Item> VOID_LEVITATOR_ITEM = ITEMS.register(
        "void_levitator",
        () -> new net.minecraft.world.item.BlockItem(
            VOID_LEVITATOR.get(),
            new Item.Properties())
    );

    //* Constructor for the mod class.
    @SuppressWarnings("null")
    public VoidDimensionMod(IEventBus modEventBus, ModContainer modContainer) {
        //? Register the deferred registries to the mod event bus.
        ITEMS.register(modEventBus);
        BLOCKS.register(modEventBus);
        //? Register block entity types
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        //? Register event listeners
        modEventBus.addListener(this::addCreative);
        //? Register config
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    // * Event listener for adding items to the creative inventory.
    @SuppressWarnings("null")
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(VOID_MONOLITH_ITEM.get());
            event.accept(VOID_LEVITATOR_ITEM.get());
            event.accept(VOID_TELEPORTER.get());
        }
    }
}
