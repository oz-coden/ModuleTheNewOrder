package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

final class WirelessTerminal extends Item {
    WirelessTerminal(){super(new Properties().stacksTo(1));}
    static Component text(String key,Object... args){return Component.translatable("gui.mtno.radio."+key,args);}
    static Radio.Link link(ItemStack device){return Radio.Link.read(device.getTagElement("Radio"));}
    static Component where(Radio.Link link){
        var s=link.site();var p=s.pos();
        return text("location",s.dimension(),p.getX(),p.getY(),p.getZ());
    }
    @Override public InteractionResult onItemUseFirst(ItemStack stack,UseOnContext ctx){return useOn(ctx);}
    @Override public InteractionResult useOn(UseOnContext ctx){
        var p=ctx.getPlayer();var w=ctx.getLevel();var pos=ctx.getClickedPos();
        if(p==null||!p.isShiftKeyDown()||!Radio.anchor(w.getBlockState(pos).getBlock()))return InteractionResult.PASS;
        if(w.isClientSide)return InteractionResult.SUCCESS;
        if(p.isSpectator()||!(w.getBlockEntity(pos) instanceof Node n))return InteractionResult.FAIL;
        ItemStack device=ctx.getItemInHand();
        if(n.factory!=null){
            var binding=Radio.address(n);
            if(!binding.equals(link(device)))device.removeTagKey("Restock");
            device.addTagElement("Radio",binding.save());n.setChanged();
            p.displayClientMessage(text("paired",where(binding)),true);
        }else{
            Radio.Link binding=link(device);
            if(binding==null||binding.resolve(w)==null){
                p.displayClientMessage(text(binding==null?"unbound":"offline"),true);
            }else{
                Radio.bind(n,binding);
                p.displayClientMessage(text("linked",where(binding)),true);
            }
        }
        return InteractionResult.CONSUME;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand){
        ItemStack device=p.getItemInHand(hand);
        if(w.isClientSide)return InteractionResultHolder.success(device);
        var binding=link(device);
        if(p.isSpectator())return InteractionResultHolder.fail(device);
        if(binding==null)p.displayClientMessage(text("unbound"),true);
        else if(p.isShiftKeyDown()&&hand==InteractionHand.MAIN_HAND){
            var sample=p.getOffhandItem();
            if(sample.isEmpty()){
                device.removeTagKey("Restock");p.displayClientMessage(text("off"),true);
            }else if(!eligible(sample))p.displayClientMessage(text("invalid"),true);
            else{
                device.addTagElement("Restock",Bank.key(sample));
                p.displayClientMessage(text("refill",sample.getHoverName(),sample.getMaxStackSize()),true);
            }
        }else{
            Node n=binding.resolve(w);
            if(n==null)p.displayClientMessage(text("offline"),true);
            else p.openMenu(new SimpleMenuProvider((id,inv,who)->new TerminalMenu(id,inv,n,hand),getDescription()));
        }
        return InteractionResultHolder.consume(device);
    }
    private static boolean eligible(ItemStack stack){
        return Bank.allowed(stack)&&stack.isStackable()&&stack.getMaxStackSize()>1
                &&!stack.serializeNBT().contains("ForgeCaps");
    }
    private static ItemStack sample(ItemStack device){
        var tag=device.getTagElement("Restock");
        return tag==null?ItemStack.EMPTY:ItemStack.of(tag);
    }
    @Override public void inventoryTick(ItemStack stack,Level level,Entity entity,int slot,boolean selected){
        if(level.isClientSide||!(entity instanceof Player p)||p.isSpectator()||!p.isAlive()||
                (level.getGameTime()+p.getId())%20!=0||stack.getTagElement("Restock")==null)return;
        ItemStack item=sample(stack);
        if(!eligible(item))return;
        var inv=p.getInventory();
        int missing=item.getMaxStackSize(),dest=-1;
        for(int i=0;i<36;i++){
            var s=inv.getItem(i);
            if(s.isEmpty()&&dest<0)dest=i;
            if(ItemStack.isSameItemSameTags(s,item)){missing-=s.getCount();dest=i;}
        }
        var off=p.getOffhandItem();
        if(ItemStack.isSameItemSameTags(off,item))missing-=off.getCount();
        if(missing<=0||dest<0)return;
        var binding=link(stack);
        Node n=binding==null?null:binding.resolve(level);
        if(n==null)return;
        Grid g=Grid.find(n.getLevel(),n.getBlockPos());
        if(!g.valid())return;
        var bank=new Bank(g,Medium.ITEM);
        int taken=bank.take(Bank.key(item),missing);
        if(taken<=0)return;
        var current=inv.getItem(dest);
        if(current.isEmpty())inv.setItem(dest,item.copyWithCount(taken));
        else current.grow(taken);
        bank.commit();inv.setChanged();
    }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag){
        var address=link(stack);
        lines.add(address==null?text("unbound"):where(address));
        lines.add(text("how"));lines.add(text("toggle"));
        var s=sample(stack);
        if(!s.isEmpty())lines.add(text("refill",s.getHoverName(),s.getMaxStackSize()));
    }
}
