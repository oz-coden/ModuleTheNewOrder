package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Scale;

import com.oz_coden.mtno.Kind;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** Registry IDs determine both axes. The small integer code is only for menu sync. */
record Grade(int tier,int compression) {
    static final Grade BASIC=new Grade(1,0);
    static String prefix(int c){return Scale.prefix(c);}
    static String kitKey(int tier,int c){return prefix(c)+"tier_"+tier+"_kit";}
    static Grade of(int code){
        return code>=0&&code<160&&(code&15)<7?new Grade((code&15)+1,code>>4):BASIC;
    }
    static Grade of(ItemStack s){
        if(s.getItem() instanceof Device d&&d.getBlock() instanceof MachineBlock m)return m.grade;
        if(s.getItem() instanceof Kit k)return new Grade(1,k.compression);
        return BASIC;
    }
    int code(){return tier-1+16*compression;}
    int copies(){return Scale.copies(compression);}
    ItemStack variant(Item item){
        if(item instanceof Kit k)return new ItemStack(MTNO.item(kitKey(k.target,compression)));
        if(item instanceof Device d&&d.getBlock() instanceof MachineBlock m&&m.kind!=Kind.MODULE)
            return new ItemStack(MTNO.item(m.kind.key(tier,compression)));
        throw new IllegalArgumentException("Unsupported variant: "+item);
    }
    static boolean machine(ItemStack s){
        return s.getItem() instanceof BlockItem b&&b.getBlock() instanceof MachineBlock m&&m.kind!=Kind.MODULE;
    }
    static class Kit extends Item {
        final int target,compression;
        Kit(int t,int c){super(new Properties());target=t;compression=c;}
        @Override public void appendHoverText(ItemStack s,Level level,List<Component> text,TooltipFlag flags){
            text.add(Component.translatable("gui.mtno.kit",target-1,target,of(s).copies()));
        }
    }
    static class Device extends BlockItem {
        @Override public int getMaxStackSize(ItemStack s){return Packed.has(s)?1:64;}
        @Override public net.minecraft.world.InteractionResult place(net.minecraft.world.item.context.BlockPlaceContext ctx){
            ItemStack stack=ctx.getItemInHand();
            if(Packed.has(stack)&&ctx.getLevel() instanceof net.minecraft.server.level.ServerLevel server
                    &&!Packed.store(server).valid(stack)){
                if(ctx.getPlayer()!=null)ctx.getPlayer().displayClientMessage(Component.translatable("gui.mtno.invalid_pack"),true);
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return super.place(ctx);
        }
        Device(MachineBlock block){super(block,new Properties());}
        @Override public void appendHoverText(ItemStack s,Level level,List<Component> text,TooltipFlag flags){
            if(Packed.has(s))text.add(Component.translatable("gui.mtno.packed"));
            if(!machine(s))return;
            Grade g=of(s);
            Kind kind=((MachineBlock)getBlock()).kind;
            if(kind==Kind.HEATER)text.add(Component.literal((2L*com.oz_coden.mtno.Tuning.quarters(g.tier())*g.copies())+" HU/t max"));
            else if(kind.source())text.add(Component.literal(Power.rating(kind,g)+" BE/t"));
            else text.add(Component.translatable("gui.mtno.grade",1<<(g.tier-1),g.copies()));
        }
    }
}
