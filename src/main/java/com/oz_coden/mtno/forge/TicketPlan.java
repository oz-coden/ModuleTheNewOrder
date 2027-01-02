package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.*;
import com.oz_coden.mtno.JobGraph.Step;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;

/** Immutable server quote. The only non-item inputs supported here are
 * vanilla bucket fills. A fluid credit represents exactly one bucket. */
record TicketPlan(int requested,CompoundTag target,int made,Map<CompoundTag,Integer> reserved,
                  List<Step<CompoundTag>> steps,boolean infinite){
    TicketPlan {
        steps=List.copyOf(steps);
        reserved=Collections.unmodifiableMap(new LinkedHashMap<>(reserved));
    }
    static CompoundTag liquid(Item full){
        var t=new CompoundTag();
        t.putString("Fill",full==Items.WATER_BUCKET?"water":"lava");return t;
    }
    static boolean fluid(CompoundTag k){return k.contains("Fill");}
    static Item bucket(CompoundTag k){return "water".equals(k.getString("Fill"))?Items.WATER_BUCKET:Items.LAVA_BUCKET;}
    static Component label(CompoundTag k){
        return fluid(k)?bucket(k).getDescription():ItemStack.of(k).getHoverName();
    }
    static void add(Map<CompoundTag,Integer> map,CompoundTag k,int n){
        if(n>0)map.merge(k,n,Integer::sum);
    }
    static Step<CompoundTag> step(Kind kind,int tier,Item[] slots,int fills,ItemStack result,List<ItemStack> remainders){
        Map<CompoundTag,Integer> in=new LinkedHashMap<>(),out=new LinkedHashMap<>();
        for(int i=0;i<slots.length;i++)if(slots[i]!=null){
            boolean fill=(fills&(1<<i))!=0;
            add(in,Bank.key(new ItemStack(fill?Items.BUCKET:slots[i])),1);
            if(fill)add(in,liquid(slots[i]),1);
        }
        add(out,Bank.key(result),result.getCount());
        for(var rest:remainders)if(!rest.isEmpty())add(out,Bank.key(rest),rest.getCount());
        return new Step<>(kind,tier,in,out);
    }
    static ListTag encode(Map<CompoundTag,Integer> map){
        ListTag list=new ListTag();
        map.forEach((k,n)->{var row=new CompoundTag();row.put("K",k);row.putInt("N",n);list.add(row);});
        return list;
    }
    static Map<CompoundTag,Integer> decode(ListTag list){
        Map<CompoundTag,Integer> map=new LinkedHashMap<>();
        for(int i=0;i<list.size();i++){
            var row=list.getCompound(i);map.put(row.getCompound("K"),row.getInt("N"));
        }
        return map;
    }
    CompoundTag save(){
        var t=new CompoundTag();t.putInt("Qty",requested);t.put("Target",target);t.putInt("Made",made);
        t.putBoolean("WaterSource",infinite);t.put("Claim",encode(reserved));
        // Repeated operations are stored once, including their exact selected variants.
        var ids=new LinkedHashMap<Step<CompoundTag>,Integer>();
        t.putIntArray("Sequence",steps.stream().mapToInt(s->ids.computeIfAbsent(s,k->ids.size())).toArray());
        ListTag list=new ListTag();
        for(var s:ids.keySet()){
            var row=new CompoundTag();row.putString("Machine",s.machine().name());row.putInt("Tier",s.tier());
            row.put("In",encode(s.inputs()));row.put("Out",encode(s.outputs()));list.add(row);
        }
        t.put("Rules",list);return t;
    }
    static TicketPlan load(CompoundTag t){
        var list=t.getList("Rules",Tag.TAG_COMPOUND);
        var rules=new ArrayList<Step<CompoundTag>>();
        for(int i=0;i<list.size();i++){
            var row=list.getCompound(i);
            rules.add(new Step<>(Kind.valueOf(row.getString("Machine")),row.getInt("Tier"),
                    decode(row.getList("In",10)),decode(row.getList("Out",10))));
        }
        return new TicketPlan(t.getInt("Qty"),t.getCompound("Target"),t.getInt("Made"),
                decode(t.getList("Claim",10)),Arrays.stream(t.getIntArray("Sequence")).mapToObj(rules::get).toList(),t.getBoolean("WaterSource"));
    }
}
