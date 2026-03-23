package com.finnk42.void_dimension;

import com.finnk42.void_dimension.block.VoidMonolithBlock;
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
        "void_teleporter", // the name of the item, used in game and in commands
        () -> new VoidTeleporterItem(new Item.Properties().stacksTo(1)) // Set the max stack size to 1, since it's a unique item that shouldn't be stacked
    );

    // Register the "Void Monolith" block.
    @SuppressWarnings("null") //? Suppress null warnings for the block properties, since they are set correctly and won't cause issues but the compiler is being annoying about it.
    public static final DeferredBlock<Block> VOID_MONOLITH = BLOCKS.register(
        "void_monolith",
        () -> new VoidMonolithBlock(
            Block.Properties.of() //? Block "builder" (remember design patterns?) to set the properties of the block.
            .mapColor(MapColor.COLOR_LIGHT_GRAY) //? sets the color of the block on maps and in the creative inventory
            .strength(5.0f, 1200.0f)  //? sets the hardness and blast resistance of the block. The first value is how long it takes to break the block, and the second value is how resistant it is to explosions. 1200 is the same as obsidian, so it's very resistant.
            .lightLevel((state) -> state.getValue(VoidMonolithBlock.ACTIVE) ? 15 : 0) //? Check the state! If active = 15 light. If inactive = 0 light. Block is active only when used in the void dimension, so it will emit light only in the void dimension.
            .sound(SoundType.AMETHYST)) //? Set the sound type to amethyst, meaning it will make amethyst sounds when placed, broken, or walked on.
    );
    // Register the Item for the Monolith so it can be in your inventory
    @SuppressWarnings("null")
    public static final DeferredItem<Item> VOID_MONOLITH_ITEM = ITEMS.register(
        "void_monolith",
        () -> new net.minecraft.world.item.BlockItem(
            VOID_MONOLITH.get(), 
            new Item.Properties())
    );

    //* Constructor for the mod class. This is where you set up your mod, register event listeners, and do any other initialization you need.
    @SuppressWarnings("null")
    public VoidDimensionMod(IEventBus modEventBus, ModContainer modContainer) {
        //? Register the deferred registries to the mod event bus so they will be processed at the correct time during mod loading.
        ITEMS.register(modEventBus);
        BLOCKS.register(modEventBus);
        //? Register the event listener for adding items to the creative inventory. This will allow us to specify which items/blocks should appear in which creative tabs.
        modEventBus.addListener(this::addCreative);
        //? Register our Config class to the mod container so that NeoForge will automatically generate the config file and watch for changes.
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    // * Event listener for adding items to the creative inventory. This is where you specify which items/blocks should appear in which creative tabs.
    @SuppressWarnings("null")
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(VOID_MONOLITH_ITEM.get());
            event.accept(VOID_TELEPORTER.get());
        }
    }
}