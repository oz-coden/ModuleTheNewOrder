package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidUtil;

/** Passive endpoints. Neither plant scans neighboring blocks while idle. */
final class Utility extends BaseEntityBlock {
    final boolean water;
    Utility(boolean water){
        super(Properties.copy(Blocks.IRON_BLOCK).strength(2.5f,6));this.water=water;
    }
    static boolean disk(ItemStack s){return s.getItem() instanceof CellItem||s.getItem() instanceof WaterCell;}
    static boolean pump(Block b){return b instanceof Utility u&&u.water;}
    static boolean wet(Level w,BlockPos pos){
        int count=0;
        for(Direction d:Direction.Plane.HORIZONTAL){
            var p=pos.relative(d);
            if(Grid.loaded(w,p)&&w.getBlockState(p).is(Blocks.WATER)&&w.getFluidState(p).isSource()&&++count==2)return true;
        }
        return false;
    }
    static Grid connection(Level w,BlockPos pos,Medium medium){
        Grid found=null;
        for(Direction side:Grid.SIDES){
            var p=pos.relative(side);
            if(!Grid.loaded(w,p))continue;
            var b=w.getBlockState(p).getBlock();
            Grid g;
            if(b instanceof StorageBlock)g=Grid.find(w,p);
            else if(Grid.line(b,medium))g=Grid.via(w,p,medium);
            else continue;
            if(g.ambiguous||g.controllers.size()>1)return null;
            if(!g.valid())continue;
            if(found!=null&&found.controller!=g.controller)return null;
            if(found!=null)g.waterSource|=found.waterSource;
            found=g;
        }
        return found;
    }
    static void recover(Machine m,long amount){
        var w=m.getLevel();
        for(Direction side:Grid.SIDES){
            var p=m.getBlockPos().relative(side);
            if(!Grid.loaded(w,p)||!(w.getBlockState(p).getBlock() instanceof Utility u)||u.water)continue;
            Grid g=connection(w,p,Medium.HEAT);
            if(g==null)continue;
            Bank bank=new Bank(g,Medium.HEAT);
            amount-=bank.put(Bank.ENERGY,amount);
            bank.commit();
            if(amount==0)return;
        }
    }
    @Override public RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Node(pos,state);}
    private Component hint(String key){return Component.translatable("gui.mtno.plant."+key);}
    @Override public void appendHoverText(ItemStack s,net.minecraft.world.level.BlockGetter w,List<Component> t,TooltipFlag flags){
        t.add(hint(water?"pump":"recover"));
    }
    @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
        if(!w.isClientSide){
            if(water&&!player.isSpectator()&&FluidUtil.interactWithFluidHandler(player,hand,w,p,hit.getDirection()))
                return InteractionResult.CONSUME;
            player.displayClientMessage(hint(water?wet(w,p)?"water":"dry":"recover"),true);
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    static final class WaterCell extends Item {
        WaterCell(){super(new Properties());}
        @Override public void appendHoverText(ItemStack stack,Level w,List<Component> text,TooltipFlag flag){
            text.add(Component.translatable("gui.mtno.plant.cell"));
        }
    }
}
