package com.oz_coden.mtno.forge;

import java.util.*;
import net.minecraft.network.chat.Component;
import com.oz_coden.mtno.ProductionPlan.State;
import net.minecraft.world.item.Item;
import java.math.BigInteger;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

/** Clients select a row in an immutable revision. They never supply the item's
 * payload, count, controller position, or an authoritative crafting result. */
final class TerminalPackets {
    private static final String VERSION="19";
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MTNO.ID,"storage"),()->VERSION,VERSION::equals,VERSION::equals);
    private static void putNumber(FriendlyByteBuf b,BigInteger n){b.writeByteArray(n.toByteArray());}
    private static BigInteger number(FriendlyByteBuf b){return new BigInteger(b.readByteArray(32));}
    static BigInteger[] emptyStats(){
        BigInteger[] stats=new BigInteger[17];
        Arrays.fill(stats,BigInteger.ZERO);
        return stats;
    }
    record Row(ItemStack item,BigInteger amount){}
    record Page(int window,int revision,boolean reset,List<Row> rows){
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);b.writeVarInt(revision);b.writeBoolean(reset);
            b.writeVarInt(rows.size());
            for(Row row:rows){b.writeItem(row.item());putNumber(b,row.amount());}
        }
        static Page read(FriendlyByteBuf b){
            int id=b.readVarInt(),rev=b.readVarInt();boolean reset=b.readBoolean();
            int n=b.readVarInt();
            if(n<0||n>32)throw new IllegalArgumentException();
            List<Row> rows=new ArrayList<>();
            for(int i=0;i<n;i++)rows.add(new Row(b.readItem(),number(b)));
            return new Page(id,rev,reset,rows);
        }
    }
    record Change(int index,BigInteger amount){}
    record Counts(int window,int revision,List<Change> changes){
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);b.writeVarInt(revision);b.writeVarInt(changes.size());
            for(var change:changes){b.writeVarInt(change.index());putNumber(b,change.amount());}
        }
        static Counts read(FriendlyByteBuf b){
            int window=b.readVarInt(),revision=b.readVarInt(),size=b.readVarInt();
            if(size<0||size>256)throw new IllegalArgumentException();
            var changes=new ArrayList<Change>();
            for(int i=0;i<size;i++)changes.add(new Change(b.readVarInt(),number(b)));
            return new Counts(window,revision,changes);
        }
    }
    record Notice(int window,String key,int crafts,String recipe,List<Component> details){
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);b.writeUtf(key,32);b.writeVarInt(crafts);
            b.writeUtf(details.isEmpty()?"":recipe,256);b.writeVarInt(details.size());
            for(var line:details)b.writeComponent(line);
        }
        static Notice read(FriendlyByteBuf b){
            int id=b.readVarInt();String key=b.readUtf(32);int crafts=b.readVarInt();
            String recipe=b.readUtf(256);int size=b.readVarInt();
            if(size<0||size>24)throw new IllegalArgumentException();
            List<Component> details=new ArrayList<>(size);
            for(int i=0;i<size;i++)details.add(b.readComponent());
            return new Notice(id,key,crafts,recipe,details);
        }
    }
    record FluidRow(ResourceLocation id,BigInteger amount){}
    record Stats(int window,BigInteger[] values,List<FluidRow> fluids,boolean infiniteWater){
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);for(BigInteger v:values)putNumber(b,v);
            b.writeBoolean(infiniteWater);b.writeVarInt(fluids.size());
            for(var row:fluids){b.writeResourceLocation(row.id);putNumber(b,row.amount);}
        }
        static Stats read(FriendlyByteBuf b){
            int id=b.readVarInt();BigInteger[] a=emptyStats();
            for(int i=0;i<a.length;i++)a[i]=number(b);
            boolean infinite=b.readBoolean();int n=b.readVarInt();
            if(n<0||n>65536)throw new IllegalArgumentException();
            var rows=new ArrayList<FluidRow>(n);
            for(int i=0;i<n;i++)rows.add(new FluidRow(b.readResourceLocation(),number(b)));
            return new Stats(id,a,rows,infinite);
        }
    }
    record Action(int window,int revision,int kind,int index,String recipe){
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);b.writeVarInt(revision);b.writeVarInt(kind);b.writeVarInt(index);b.writeUtf(recipe,256);
        }
        static Action read(FriendlyByteBuf b){
            return new Action(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readUtf(256));
        }
    }
    record FactoryRow(Item item,long stock,long pending,long goal,int priority,boolean paused,
                      State state,Item reason,int providers,long made,long used){}
    record Board(int window,int revision,long power,int active,int total,List<FactoryRow> rows){
        static Board empty(int window){return new Board(window,0,0,0,0,List.of());}
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);b.writeVarInt(revision);b.writeVarLong(power);
            b.writeVarInt(active);b.writeVarInt(total);b.writeVarInt(rows.size());
            for(var r:rows){
                b.writeVarInt(Item.getId(r.item));b.writeVarLong(r.stock);b.writeVarLong(r.pending);
                b.writeVarLong(r.goal);b.writeVarInt(r.priority);b.writeBoolean(r.paused);
                b.writeEnum(r.state);b.writeVarInt(Item.getId(r.reason));b.writeVarInt(r.providers);
                b.writeVarLong(r.made);b.writeVarLong(r.used);
            }
        }
        static Board read(FriendlyByteBuf b){
            int window=b.readVarInt(),revision=b.readVarInt();
            long power=b.readVarLong();
            int active=b.readVarInt(),total=b.readVarInt(),size=b.readVarInt();
            if(size<0||size>FactoryControl.MAX_ROWS)throw new IllegalArgumentException();
            var rows=new ArrayList<FactoryRow>(size);
            for(int i=0;i<size;i++)rows.add(new FactoryRow(Item.byId(b.readVarInt()),b.readVarLong(),
                    b.readVarLong(),b.readVarLong(),b.readVarInt(),b.readBoolean(),b.readEnum(State.class),
                    Item.byId(b.readVarInt()),b.readVarInt(),b.readVarLong(),b.readVarLong()));
            return new Board(window,revision,power,active,total,rows);
        }
    }
    record JobLine(UUID id,Component name,int done,int total,String status,List<Component> info){}
    private static void writeLines(FriendlyByteBuf b,List<Component> lines){
        b.writeVarInt(lines.size());for(var c:lines)b.writeComponent(c);
    }
    private static List<Component> readLines(FriendlyByteBuf b,int max){
        int n=b.readVarInt();if(n<0||n>max)throw new IllegalArgumentException();
        List<Component> lines=new ArrayList<>();while(n-->0)lines.add(b.readComponent());return lines;
    }
    record Quote(int window,String recipe,int quantity,int token,List<Component> lines){
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);b.writeUtf(recipe,256);b.writeVarInt(quantity);b.writeVarInt(token);writeLines(b,lines);
        }
        static Quote read(FriendlyByteBuf b){
            return new Quote(b.readVarInt(),b.readUtf(256),b.readVarInt(),b.readVarInt(),readLines(b,128));
        }
    }
    record Orders(int window,List<JobLine> jobs){
        void write(FriendlyByteBuf b){
            b.writeVarInt(window);b.writeVarInt(jobs.size());
            for(var j:jobs){
                b.writeUUID(j.id);b.writeComponent(j.name);b.writeVarInt(j.done);b.writeVarInt(j.total);
                b.writeUtf(j.status,24);writeLines(b,j.info);
            }
        }
        static Orders read(FriendlyByteBuf b){
            int w=b.readVarInt(),n=b.readVarInt();
            if(n<0||n>16)throw new IllegalArgumentException();
            var list=new ArrayList<JobLine>();
            while(n-->0)list.add(new JobLine(b.readUUID(),b.readComponent(),b.readVarInt(),b.readVarInt(),b.readUtf(24),readLines(b,16)));
            return new Orders(w,list);
        }
    }
    static void init(){
        CHANNEL.registerMessage(7,Quote.class,Quote::write,Quote::read,(q,c)->{
            var ctx=c.get();ctx.enqueueWork(()->TerminalScreen.receive(q));ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(8,Orders.class,Orders::write,Orders::read,(o,c)->{
            var ctx=c.get();ctx.enqueueWork(()->TerminalScreen.receive(o));ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(6,SampleSelection.class,SampleSelection::write,SampleSelection::read,(sample,c)->{
            var ctx=c.get();
            ctx.enqueueWork(()->{
                var player=ctx.getSender();
                if(player!=null&&!sample.apply(player))
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.mtno.sample.rejected"),true);
            });
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(5,Board.class,Board::write,Board::read,(board,c)->{
            var ctx=c.get();
            ctx.enqueueWork(()->TerminalScreen.receive(board));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(0,Action.class,Action::write,Action::read,(action,c)->{
            var ctx=c.get();
            ctx.enqueueWork(()->{
                var player=ctx.getSender();
                if(player!=null&&player.containerMenu instanceof TerminalMenu menu&&menu.containerId==action.window
                        &&menu.stillValid(player))menu.act(player,action);
            });
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1,Page.class,Page::write,Page::read,(page,c)->{
            var ctx=c.get();
            ctx.enqueueWork(()->TerminalScreen.receive(page));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(4,Counts.class,Counts::write,Counts::read,(counts,c)->{
            var ctx=c.get();
            ctx.enqueueWork(()->TerminalScreen.receive(counts));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(3,Notice.class,Notice::write,Notice::read,(notice,c)->{
            var ctx=c.get();
            ctx.enqueueWork(()->TerminalScreen.receive(notice));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2,Stats.class,Stats::write,Stats::read,(stats,c)->{
            var ctx=c.get();
            ctx.enqueueWork(()->TerminalScreen.receive(stats));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    static void send(ServerPlayer player,Object message){
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),message);
    }
    static void send(SampleSelection sample){CHANNEL.sendToServer(sample);}
    static void send(Action action){CHANNEL.sendToServer(action);}
    private TerminalPackets(){}
}
