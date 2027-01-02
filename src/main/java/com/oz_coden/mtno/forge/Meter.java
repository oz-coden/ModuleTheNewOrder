package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

final class Meter extends Item {
    Meter(){super(new Properties().stacksTo(1));}
    static InteractionResult read(Level level,BlockPos pos,Player player){
        if(level.isClientSide)return InteractionResult.SUCCESS;
        var grid=Grid.find(level,pos);
        if(!grid.valid()){
            player.displayClientMessage(Component.translatable("gui.mtno."+(grid.controllers.isEmpty()?"disconnected":"conflict")),true);
        }else{
            for(Medium m:Medium.values()){
                var b=new Bank(grid,m);
                if(b.waterSink)player.displayClientMessage(Component.translatable("gui.mtno.plant.buffer"),false);
                player.displayClientMessage(Component.translatable("gui.mtno.meter."+m.ordinal())
                        .append("  "+b.used()+" / "+b.capacity()+" "+m.unit),false);
            }
        }
        return InteractionResult.CONSUME;
    }
    @Override public InteractionResult useOn(UseOnContext ctx){
        if(ctx.getPlayer()==null)return InteractionResult.PASS;
        return read(ctx.getLevel(),ctx.getClickedPos(),ctx.getPlayer());
    }
}
