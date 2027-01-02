package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

final class MachineBlock extends BaseEntityBlock {
    final Kind kind;
    final Grade grade;
    MachineBlock(Kind kind,int tier,int compression){
        super(Properties.copy(Blocks.IRON_BLOCK).strength(2.5f,6).lightLevel(s->s.getValue(BlockStateProperties.LIT)?7:0));
        this.kind=kind;grade=new Grade(tier,compression);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH)
                .setValue(BlockStateProperties.LIT,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){
        b.add(BlockStateProperties.HORIZONTAL_FACING,BlockStateProperties.LIT);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,c.getHorizontalDirection().getOpposite());
    }
    @Override public RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Machine(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        return level.isClientSide?null:createTickerHelper(type,MTNO.TYPE.get(),Machine::tick);
    }
    @Override public void setPlacedBy(Level world,BlockPos pos,BlockState state,LivingEntity user,ItemStack stack){
        super.setPlacedBy(world,pos,state,user,stack);
        if(world.getBlockEntity(pos) instanceof Machine m){
            if(kind==Kind.ASSEMBLER)m.mode=2;
            if(Packed.has(stack)&&world instanceof net.minecraft.server.level.ServerLevel server)
                Packed.store(server).restore(stack,m);
            m.setChanged();
        }
    }
    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(player.getItemInHand(hand).is(Items.LEVER))return InteractionResult.PASS;
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof Machine m){
            ItemStack tool=player.getItemInHand(hand);
            if(kind.tank()&&!player.isSpectator()&&!tool.isEmpty()&&net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(player,hand,level,pos,hit.getDirection()))
                return InteractionResult.CONSUME;
            if(m.acceptsStock(tool))player.openMenu(m);
            else if(tool.getItem() instanceof Grade.Kit kit&&(kind.ticks>0||kind==Kind.MODULE)&&!player.isSpectator()){
                boolean ok=kit.target==m.grade.tier()+1&&Grade.of(tool).compression()==m.grade.compression();
                if(ok)ok=m.changeTier(kit.target);
                if(ok){
                    if(!player.getAbilities().instabuild)tool.shrink(1);
                    m.setChanged();
                }
                player.displayClientMessage(Component.translatable("gui.mtno."+(ok?"upgraded":"wrong_kit"),
                        m.grade.tier(),m.grade.compression()),true);
            }else player.openMenu(m);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    // Forge removes the block before playerDestroy. Suppress loose inventory
    // drops only for a harvested block and release the guard even on failure.
    @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,
            boolean harvest,net.minecraft.world.level.material.FluidState fluid){
        Machine machine=harvest&&!player.isCreative()&&level.getBlockEntity(pos) instanceof Machine m?m:null;
        if(machine!=null)machine.packing=true;
        try{
            return super.onDestroyedByPlayer(state,level,pos,player,harvest,fluid);
        }finally{if(machine!=null)machine.packing=false;}
    }
    @Override public void playerDestroy(Level level,Player player,BlockPos pos,BlockState state,
            BlockEntity entity,ItemStack tool){
        if(entity instanceof Machine m&&level instanceof net.minecraft.server.level.ServerLevel server){
            player.awardStat(net.minecraft.stats.Stats.BLOCK_MINED.get(this));
            player.causeFoodExhaustion(0.005F);
            if(level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS))
                popResource(level,pos,Packed.store(server).pack(m));
        }else super.playerDestroy(level,player,pos,state,entity,tool);
    }
    @Override public void onRemove(BlockState old,Level level,BlockPos pos,BlockState next,boolean moving){
        // Changing tier keeps the same block entity, menus and capabilities.
        if(next.getBlock() instanceof MachineBlock other&&other.kind==kind
                &&level.getBlockEntity(pos) instanceof Machine current&&current.refitting)return;
        if(!old.is(next.getBlock())&&!level.isClientSide&&level.getBlockEntity(pos) instanceof Machine m&&!m.packing){
            Containers.dropContents(level,pos,m);
            m.returnWork(level,pos);
        }
        super.onRemove(old,level,pos,next,moving);
    }
}
