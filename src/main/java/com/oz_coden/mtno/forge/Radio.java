package com.oz_coden.mtno.forge;

import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Server-thread index of loaded receivers only. Endpoints never acquire chunk tickets. */
final class Radio {
    record Site(String dimension,BlockPos pos){
        static Site of(Level world,BlockPos pos){return new Site(world.dimension().location().toString(),pos.immutable());}
        static Site of(Node n){return of(n.getLevel(),n.getBlockPos());}
        void save(CompoundTag t,String name){
            t.putLong(name,pos.asLong());t.putString(name+"Dimension",dimension);
        }
        static Site read(CompoundTag t,String name){
            return new Site(t.getString(name+"Dimension"),BlockPos.of(t.getLong(name)));
        }
        Node node(Level from){
            var id=ResourceLocation.tryParse(dimension);
            if(id==null||from==null||from.getServer()==null)return null;
            var level=from.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,id));
            if(level==null||!Grid.loaded(level,pos))return null;
            return level.getBlockEntity(pos) instanceof Node n&&!n.isRemoved()?n:null;
        }
    }
    record Link(Site site,UUID id){
        CompoundTag save(){
            var t=new CompoundTag();
            site.save(t,"Pos");t.putUUID("Id",id);return t;
        }
        static Link read(CompoundTag t){
            if(t==null||!t.hasUUID("Id")||!t.contains("Pos")||!t.contains("PosDimension"))return null;
            return new Link(Site.read(t,"Pos"),t.getUUID("Id"));
        }
        Node resolve(Level from){
            Node n=site.node(from);
            return n!=null&&n.factory!=null&&id.equals(n.radioId)?n:null;
        }
    }
    static Link address(Node controller){return new Link(Site.of(controller),controller.radioId);}
    static boolean relay(Block b){return b instanceof StorageBlock s&&s.role==StorageBlock.Role.RELAY;}
    static boolean anchor(Block b){return Grid.controller(b)||relay(b);}
    private static final Map<MinecraftServer,Map<Link,Map<Site,WeakReference<Node>>>> byServer=new WeakHashMap<>();
    static void attach(Node n){
        var w=n.getLevel();
        if(n.uplink==null||w==null||w.getServer()==null||n.isRemoved())return;
        byServer.computeIfAbsent(w.getServer(),s->new HashMap<>())
                .computeIfAbsent(n.uplink,k->new LinkedHashMap<>()).put(Site.of(n),new WeakReference<>(n));
    }
    static void detach(Node n){
        var w=n.getLevel();
        if(n.uplink==null||w==null||w.getServer()==null)return;
        var map=byServer.get(w.getServer());
        if(map==null)return;
        var receivers=map.get(n.uplink);
        if(receivers==null)return;
        var key=Site.of(n);var ref=receivers.get(key);
        if(ref!=null&&ref.get()==n)receivers.remove(key);
        if(receivers.isEmpty())map.remove(n.uplink);
    }
    static void bind(Node relay,Link link){
        detach(relay);relay.uplink=link;attach(relay);relay.setChanged();
    }
    static List<Node> neighbors(Node n){
        var w=n.getLevel();
        if(w==null||w.getServer()==null)return List.of();
        if(n.uplink!=null){
            Node target=n.uplink.resolve(w);
            return target==null?List.of():List.of(target);
        }
        if(n.factory==null)return List.of();
        var index=byServer.get(w.getServer());
        if(index==null)return List.of();
        Link link=address(n);var receivers=index.get(link);
        if(receivers==null)return List.of();
        List<Node> nodes=new ArrayList<>();
        for(var entry:receivers.entrySet()){
            Node receiver=entry.getValue().get();
            if(receiver!=null&&link.equals(receiver.uplink)&&entry.getKey().node(w)==receiver)nodes.add(receiver);
        }
        return nodes;
    }
    private Radio(){}
}
