package com.oz_coden.mtno.forge;

import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidUtil;

final class StorageBlock extends BaseEntityBlock {
    enum Role { CONTROLLER, DRIVE, TERMINAL, RELAY }
    final Role role;
    StorageBlock(Role role) {
        super(Properties.copy(Blocks.IRON_BLOCK).strength(2.5f,6));
        this.role=role;
    }
    @Override public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T>
    getTicker(Level level,BlockState state,net.minecraft.world.level.block.entity.BlockEntityType<T> type){
        if(level.isClientSide||role!=Role.CONTROLLER)return null;
        return createTickerHelper(type,MTNO.NODE.get(),(world,pos,s,node)->{node.queue.tick(world.getGameTime());node.factory.tick(world.getGameTime());});
    }
    @Override public RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Node(pos,state);}
    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player player,
                                          InteractionHand hand,BlockHitResult hit){
        if(player.getItemInHand(hand).getItem() instanceof Meter)return Meter.read(level,pos,player);
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof Node node){
            var upgrade=player.getItemInHand(hand);
            if((role==Role.CONTROLLER||role==Role.TERMINAL)&&upgrade.is(MTNO.item("workbench_upgrade"))&&!player.isSpectator()){
                if(node.upgrade.isEmpty()&&!upgrade.hasTag()){
                    node.upgrade.setItem(0,upgrade.copyWithCount(1));
                    if(!player.isCreative())upgrade.shrink(1);
                }
                player.openMenu(node);
                return InteractionResult.CONSUME;
            }
            if(role==Role.RELAY){
                if(player.isShiftKeyDown()&&player.getItemInHand(hand).isEmpty()&&!player.isSpectator()){
                    Radio.bind(node,null);player.displayClientMessage(WirelessTerminal.text("unlinked"),true);
                }else if(!player.getItemInHand(hand).isEmpty()&&
                        FluidUtil.interactWithFluidHandler(player,hand,level,pos,hit.getDirection()))return InteractionResult.CONSUME;
                else player.displayClientMessage(node.uplink==null?WirelessTerminal.text("setup"):
                        WirelessTerminal.text(node.uplink.resolve(level)==null?"lost":"linked",WirelessTerminal.where(node.uplink)),true);
                return InteractionResult.CONSUME;
            }
            if(role==Role.CONTROLLER&&!player.getItemInHand(hand).isEmpty()&&
                    FluidUtil.interactWithFluidHandler(player,hand,level,pos,hit.getDirection()))
                return InteractionResult.CONSUME;
            player.openMenu(node);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void onRemove(BlockState old,Level level,BlockPos pos,BlockState next,boolean moving){
        if(role==Role.DRIVE&&!old.is(next.getBlock())&&!level.isClientSide&&level.getBlockEntity(pos) instanceof Node node)
            Containers.dropContents(level,pos,node.cells);
        if(!old.is(next.getBlock())&&!level.isClientSide&&level.getBlockEntity(pos) instanceof Node n&&!n.upgrade.isEmpty())
            Containers.dropContents(level,pos,n.upgrade);
        if(role==Role.CONTROLLER&&!old.is(next.getBlock())&&!level.isClientSide&&level.getBlockEntity(pos) instanceof Node owner)
            owner.queue.dismantle();
        super.onRemove(old,level,pos,next,moving);
    }
}
