package com.oz_coden.mtno.forge;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.registries.ForgeRegistries;

/** Loader service lookups for Minecraft 1.20.1. Registration stays in MTNO. */
final class ForgeAccess {
    private ForgeAccess() {}
    static ResourceLocation id(Item item) { return ForgeRegistries.ITEMS.getKey(item); }
    static Item item(ResourceLocation id) { return ForgeRegistries.ITEMS.getValue(id); }
    static boolean hasItem(ResourceLocation id) { return ForgeRegistries.ITEMS.containsKey(id); }
    static Fluid fluid(ResourceLocation id) { return ForgeRegistries.FLUIDS.getValue(id); }
    static int burnTime(ItemStack stack) {
        return Math.max(0, ForgeHooks.getBurnTime(stack, RecipeType.SMELTING));
    }
}
