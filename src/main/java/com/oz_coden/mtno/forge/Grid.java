package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;

import java.util.*;
import com.oz_coden.mtno.forge.Radio.Site;
import net.minecraft.core.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.ItemHandlerHelper;

/** Ephemeral view of loaded endpoints. No global references survive a chunk unload. */
final class Grid {
    static final Direction[] SIDES=Direction.values();
    final List<Node> drives=new ArrayList<>();
    final List<Machine> workers=new ArrayList<>();
    final List<Machine> assemblers=new ArrayList<>();
    final List<Site> controllers=new ArrayList<>();
    final List<Node> anchors=new ArrayList<>();
    final List<Machine> outlets=new ArrayList<>();
    boolean waterSource,ambiguous;
    Node controller;
    private boolean storage;
    private final Set<Point> members=new HashSet<>();
    // All storage neighbors of a discovered worker must be members of this
    // component. Avoid a second network traversal per worker during scheduling.
    boolean exclusive(Machine worker){
        for(var side:SIDES){
            var pos=worker.getBlockPos().relative(side);
            if(members.contains(new Point(worker.getLevel(),pos))||!loaded(worker.getLevel(),pos))continue;
            var block=worker.getLevel().getBlockState(pos).getBlock();
            if(block instanceof StorageBlock||line(block,Medium.ITEM)){
                var other=find(worker.getLevel(),pos);
                if(!other.controllers.isEmpty())return false;
            }
        }
        return true;
    }
    private final List<End> outputs=new ArrayList<>();
    record End(BlockPos pos,Direction side) {}
    boolean valid(){return controllers.size()==1;}
    static boolean loaded(Level level,BlockPos pos){
        return level.hasChunkAt(pos)&&level.shouldTickBlocksAt(pos);
    }
    static boolean line(Block b,Medium type){return b instanceof Line l&&l.carries(type);}
    static boolean controller(Block b){return b instanceof StorageBlock s&&s.role==StorageBlock.Role.CONTROLLER;}

    record Point(Level level,BlockPos pos){
        Point adjacent(Direction d){return new Point(level,pos.relative(d));}
        static Point of(Node n){return new Point(n.getLevel(),n.getBlockPos());}
    }
    private static void enqueue(Point p,Set<Point> seen,ArrayDeque<Point> open){
        if(seen.add(p))open.add(p);
    }
    static Site key(Node node){return Site.of(node);}
    static Grid find(Level level,BlockPos start){
        Grid grid=new Grid();
        if(!loaded(level,start))return grid;
        Block seed=level.getBlockState(start).getBlock();
        if(!(seed instanceof StorageBlock)&&!line(seed,Medium.ITEM))return grid;
        Set<Point> seen=grid.members,machines=new HashSet<>();
        ArrayDeque<Point> open=new ArrayDeque<>();
        enqueue(new Point(level,start),seen,open);
        while(!open.isEmpty()){
            Point here=open.remove();
            Level world=here.level;BlockPos pos=here.pos;
            Block block=world.getBlockState(pos).getBlock();
            boolean pipe=line(block,Medium.ITEM);
            if(block instanceof StorageBlock s&&world.getBlockEntity(pos) instanceof Node node){
                grid.storage=true;
                if(s.role==StorageBlock.Role.CONTROLLER){grid.controllers.add(key(node));grid.controller=node;}
                if(s.role==StorageBlock.Role.DRIVE)grid.drives.add(node);
                if(Radio.anchor(block)){
                    grid.anchors.add(node);
                    for(Node peer:Radio.neighbors(node))enqueue(Point.of(peer),seen,open);
                }
            }
            for(Direction side:SIDES){
                Point candidate=here.adjacent(side);
                BlockPos next=candidate.pos;
                if(seen.contains(candidate)||!loaded(world,next))continue;
                var state=world.getBlockState(next);
                Block neighbor=state.getBlock();
                if(neighbor instanceof StorageBlock||line(neighbor,Medium.ITEM)){
                    enqueue(candidate,seen,open);
                }else if(state.hasBlockEntity()&&!(neighbor instanceof Line)){
                    if(pipe)grid.outputs.add(new End(next,side.getOpposite()));
                    if(neighbor instanceof MachineBlock m&&machines.add(candidate)
                            &&world.getBlockEntity(next) instanceof Machine a){
                        if(m.kind==Kind.ASSEMBLER)grid.assemblers.add(a);
                        grid.workers.add(a);
                    }
                }
            }
        }
        grid.drives.sort(Comparator.comparing((Node n)->n.getLevel().dimension().location().toString()).thenComparing(Node::getBlockPos));
        grid.assemblers.sort(Comparator.comparing((Machine m)->m.getLevel().dimension().location().toString()).thenComparing(Machine::getBlockPos));
        return grid;
    }
    /** A fluid/heat line terminates at one controller and cannot bridge different networks. */
    static Grid via(Level level,BlockPos start,Medium medium){
        if(!loaded(level,start))return new Grid();
        if(Radio.anchor(level.getBlockState(start).getBlock()))return find(level,start);
        if(medium==Medium.FLUID&&Utility.pump(level.getBlockState(start).getBlock())){
            Grid pump=new Grid();pump.waterSource=Utility.wet(level,start);return pump;
        }
        if(!line(level.getBlockState(start).getBlock(),medium))return new Grid();
        Grid direct=new Grid();
        Set<BlockPos> seen=new HashSet<>(),targets=new HashSet<>();
        ArrayDeque<BlockPos> open=new ArrayDeque<>();
        seen.add(start);open.add(start);
        while(!open.isEmpty()){
            BlockPos pos=open.remove();
            for(Direction side:SIDES){
                BlockPos next=pos.relative(side);
                if(!seen.add(next)||!loaded(level,next))continue;
                Block b=level.getBlockState(next).getBlock();
                if(line(b,medium))open.add(next);
                if(Radio.anchor(b))targets.add(next);
                if(medium==Medium.FLUID&&Utility.pump(b)&&Utility.wet(level,next))direct.waterSource=true;
                if(medium==Medium.FLUID&&b instanceof MachineBlock m&&(m.kind==Kind.SMELTER||m.kind==Kind.MODULE)
                        &&level.getBlockEntity(next) instanceof Machine outlet)direct.outlets.add(outlet);
            }
        }
        // A bare line can also be drained directly by a Forge fluid consumer.
        if(targets.isEmpty())return direct;
        Grid chosen=null;
        for(var target:targets){
            var g=find(level,target);
            if(!g.valid()||chosen!=null&&chosen.controller!=g.controller){
                Grid conflict=new Grid();conflict.ambiguous=true;return conflict;
            }
            chosen=g;
        }
        chosen.waterSource=direct.waterSource;return chosen;
    }
    ItemStack push(Level level,BlockPos source,ItemStack stack,boolean simulate){
        if(stack.isEmpty()||controllers.size()>1)return stack;
        if(valid()){
            // A pipe attached to a storage controller has one unambiguous sink.
            // Never spill into processing machines when a cell is full or removed.
            if(!Bank.allowed(stack))return stack;
            var bank=new Bank(this,Medium.ITEM);
            int n=bank.put(Bank.key(stack),stack.getCount());
            if(n>0&&!simulate)bank.commit();
            return n==0?stack:stack.copyWithCount(stack.getCount()-n);
        }
        if(storage)return stack;
        ItemStack left=stack.copy();
        for(End end:outputs){
            if(end.pos.equals(source))continue;
            var be=level.getBlockEntity(end.pos);
            if(be==null||be.isRemoved())continue;
            var handler=be.getCapability(ForgeCapabilities.ITEM_HANDLER,end.side).resolve().orElse(null);
            if(handler==null)continue;
            // Commit to one receiver per offer. A double chest can have multiple faces.
            ItemStack rest=ItemHandlerHelper.insertItemStacked(handler,left.copy(),simulate);
            if(rest.getCount()<left.getCount())return rest;
        }
        return left;
    }
}
