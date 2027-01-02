package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;

import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidUtil;

/** A wire has no ticker. Only ports that expose Forge capabilities need a block entity. */
class Line extends PipeBlock {
    final Medium type;
    Line(Medium type) {
        super(.1875f, Properties.of().strength(1.0f).noOcclusion().sound(SoundType.METAL));
        this.type=type;
        var state=defaultBlockState();
        for(var key:PROPERTY_BY_DIRECTION.values())state=state.setValue(key,false);
        registerDefaultState(state);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        builder.add(UP,DOWN,NORTH,SOUTH,EAST,WEST);
    }
    boolean carries(Medium medium){return type==null||type==medium;}
    private boolean connects(BlockState state) {
        Block b=state.getBlock();
        if(b instanceof Line wire)return wire.type==null||carries(wire.type);
        if(b instanceof Utility u)return carries(u.water?Medium.FLUID:Medium.HEAT);
        if(type==null)return state.hasBlockEntity()||b instanceof StorageBlock||b instanceof MachineBlock;
        if(b instanceof StorageBlock storage)return Radio.anchor(b)||type==Medium.ITEM;
        if(b instanceof MachineBlock m)return switch(type){
            case POWER -> true;
            case ITEM -> m.kind.slots()>0;
            case HEAT -> m.kind==Kind.SMELTER||m.kind==Kind.THERMAL;
            case FLUID -> m.kind==Kind.SMELTER||m.kind==Kind.MODULE||m.kind.tank();
        };
        return (type==Medium.ITEM||type==Medium.FLUID)&&state.hasBlockEntity();
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        BlockState state=defaultBlockState();
        for(Direction side:Direction.values())state=state.setValue(PROPERTY_BY_DIRECTION.get(side),
                connects(ctx.getLevel().getBlockState(ctx.getClickedPos().relative(side))));
        return state;
    }
    @Override public BlockState updateShape(BlockState state,Direction side,BlockState other,
                                            LevelAccessor world,BlockPos pos,BlockPos next){
        return state.setValue(PROPERTY_BY_DIRECTION.get(side),connects(other));
    }
    static final class Port extends Line implements EntityBlock {
        Port(Medium type){super(type);}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Node(pos,state);}
        @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player player,
                                              InteractionHand hand,BlockHitResult hit){
            if(player.getItemInHand(hand).getItem() instanceof Meter)return Meter.read(level,pos,player);
            if(!carries(Medium.FLUID)||player.getItemInHand(hand).isEmpty())return InteractionResult.PASS;
            if(!FluidUtil.getFluidHandler(player.getItemInHand(hand).copyWithCount(1)).isPresent())
                return InteractionResult.PASS;
            if(level.isClientSide)return InteractionResult.SUCCESS;
            return FluidUtil.interactWithFluidHandler(player,hand,level,pos,hit.getDirection())
                    ?InteractionResult.CONSUME:InteractionResult.PASS;
        }
    }
}
