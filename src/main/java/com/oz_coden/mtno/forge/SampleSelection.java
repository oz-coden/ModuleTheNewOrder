package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A sample only describes a filter. No client-supplied stacks, counts or NBT. */
public record SampleSelection(int window,int page,int row,int kind,ResourceLocation item) {
    public void write(FriendlyByteBuf buf){
        buf.writeVarInt(window);buf.writeByte(page);buf.writeByte(row);
        buf.writeByte(kind);buf.writeResourceLocation(item);
    }
    public static SampleSelection read(FriendlyByteBuf buf){
        return new SampleSelection(buf.readVarInt(),buf.readByte(),buf.readByte(),
                buf.readByte(),buf.readResourceLocation());
    }
    public boolean apply(Player player){
        if(player.isSpectator()||!player.isAlive()||!(player.containerMenu instanceof MachineMenu menu)
                ||window!=menu.containerId||page!=menu.page()||!menu.stillValid(player))return false;
        Kind current=menu.sampleKind(row);
        if(current==null||current.ordinal()!=kind||!ForgeAccess.hasItem(item))return false;
        var sample=new ItemStack(ForgeAccess.item(item));
        return Processes.usable(sample)&&menu.setSample(row,sample);
    }
}
