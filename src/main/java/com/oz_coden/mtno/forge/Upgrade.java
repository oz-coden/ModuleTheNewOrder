package com.oz_coden.mtno.forge;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** A stack in a slot always represents one model of card. */
final class Upgrade extends Item {
    final int tier;
    final boolean speed;
    Upgrade(int tier,boolean speed){
        super(new Properties().stacksTo(8));
        this.tier=tier;this.speed=speed;
    }
    static String id(int tier,boolean speed){
        return "t"+tier+(speed?"_speed_upgrade":"_efficiency_upgrade");
    }
    static int tier(ItemStack stack){return stack.getItem() instanceof Upgrade u?u.tier:0;}
    static boolean fits(ItemStack card,int tier,boolean speed){
        return card.getItem() instanceof Upgrade u&&u.tier<=tier&&u.speed==speed;
    }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> tips,TooltipFlag flags){
        tips.add(Component.translatable("gui.mtno.card.limit",tier));
    }
}
