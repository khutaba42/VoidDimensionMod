package com.finnk42.void_dimension.client;

import com.finnk42.void_dimension.VoidDimensionMod;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only mod entry point — never loads on dedicated servers.
 *
 * Registers NeoForge's built-in config UI so the "Config" button in
 * Mods -> Void Dimension opens an editable screen for all our options
 * (labels/tooltips come from the .translation() keys in Config plus
 * the entries in en_us.json).
 */
@Mod(value = VoidDimensionMod.MODID, dist = Dist.CLIENT)
public class VoidDimensionModClient {

    public VoidDimensionModClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
