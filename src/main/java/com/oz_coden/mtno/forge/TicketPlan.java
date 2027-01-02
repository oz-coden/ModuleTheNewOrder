package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.*;
import com.oz_coden.mtno.JobGraph.Step;
import com.oz_coden.mtno.Medium;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;

/** Quantities are individual items, mB of fluid or HU of heat. */
record TicketPlan(int requested,CompoundTag target,int made,Map<CompoundTag,Integer> reserved,
                  List<Step<CompoundTag>> steps,boolean infinite){
    TicketPlan {
        if(steps.isEmpty()||steps.size()>MAX_STEPS)throw new IllegalArgumentException("Invalid job length");
        // Share input/output maps, including exact NBT, between identical steps.
        var rules=new HashMap<Step<CompoundTag>,Step<CompoundTag>>();
        steps=steps.stream().map(step->rules.computeIfAbsent(step,k->k)).toList();
        reserved=Collections.unmodifiableMap(new LinkedHashMap<>(reserved));
    }
    static CompoundTag liquid(Item full){
        var t=new CompoundTag();
        t.putString("Fill",full==Items.WATER_BUCKET?"water":"lava");return t;
    }
    static CompoundTag liquid(String id){
        var t=new CompoundTag();t.putString("Fill",id);return t;
    }
    static CompoundTag heat(){
        var t=new CompoundTag();t.putBoolean("Heat",true);return t;
    }
    static boolean fluid(CompoundTag k){return k.contains("Fill");}
    static boolean water(CompoundTag k){return "water".equals(k.getString("Fill"));}
    static Medium medium(CompoundTag k){return fluid(k)?Medium.FLUID:k.getBoolean("Heat")?Medium.HEAT:Medium.ITEM;}
    static net.minecraft.world.level.material.Fluid type(String id){
        return id.equals("lava")?net.minecraft.world.level.material.Fluids.LAVA:Treatment.fluid(id);
    }
    static CompoundTag material(CompoundTag k){
        if(fluid(k))return Bank.key(new net.minecraftforge.fluids.FluidStack(type(k.getString("Fill")),1));
        return k.getBoolean("Heat")?Bank.ENERGY:k;
    }
    static Component label(CompoundTag k){
        if(fluid(k))return type(k.getString("Fill")).getFluidType().getDescription();
        return k.getBoolean("Heat")?TerminalMenu.jobText("heat"):ItemStack.of(k).getHoverName();
    }
    static Component amount(CompoundTag k,int count){
        return TerminalMenu.jobText(fluid(k)?"fluid":k.getBoolean("Heat")?"hu":"item",label(k),count);
    }
    Map<CompoundTag,Integer> delivery(){
        var out=new LinkedHashMap<>(reserved);
        for(var step:steps){
            step.inputs().forEach((key,n)->out.merge(key,-n,Math::addExact));
            step.outputs().forEach((key,n)->out.merge(key,n,Math::addExact));
        }
        out.values().removeIf(n->n==0);
        return out;
    }
    static void add(Map<CompoundTag,Integer> map,CompoundTag k,int n){
        if(n>0)map.merge(k,n,Integer::sum);
    }
    static Step<CompoundTag> step(Kind kind,int tier,Item[] slots,int fills,ItemStack result,List<ItemStack> remainders){
        Map<CompoundTag,Integer> in=new LinkedHashMap<>(),out=new LinkedHashMap<>();
        for(int i=0;i<slots.length;i++)if(slots[i]!=null){
            boolean fill=(fills&(1<<i))!=0;
            add(in,Bank.key(new ItemStack(fill?Items.BUCKET:slots[i])),1);
            if(fill)add(in,liquid(slots[i]),1000);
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
    static Map<CompoundTag,Integer> decode(ListTag list,boolean buckets){
        Map<CompoundTag,Integer> map=new LinkedHashMap<>();
        for(int i=0;i<list.size();i++){
            var row=list.getCompound(i);
            var key=row.getCompound("K");
            int n=row.getInt("N");
            map.put(key,buckets&&fluid(key)?Math.multiplyExact(n,1000):n);
        }
        return map;
    }
    static final int MAX_STEPS=512;

    // Store repeated rules and consecutive leased indices as (start, length)
    // pairs only when smaller than the original representation.
    static void sequence(CompoundTag tag,String key,int[] values){
        int stride=key.equals("Units")?1:0;
        int[] runs=new int[values.length];
        int size=0;
        for(int start=0;start<values.length;){
            if(size+2>=values.length){tag.putIntArray(key,values);return;}
            int end=start+1;
            while(end<values.length&&values[end]==values[end-1]+stride)end++;
            runs[size++]=values[start];
            runs[size++]=end-start;
            start=end;
        }
        tag.putIntArray(key+"Runs",Arrays.copyOf(runs,size));
    }
    static int[] sequence(CompoundTag tag,String key){
        if(!tag.contains(key+"Runs")){
            int[] data=tag.getIntArray(key);
            if(data.length>MAX_STEPS)throw new IllegalArgumentException("Oversized sequence");
            return data;
        }
        int[] runs=tag.getIntArray(key+"Runs");
        if(runs.length>MAX_STEPS||runs.length%2!=0)throw new IllegalArgumentException("Invalid runs");
        int size=0;
        for(int i=1;i<runs.length;i+=2){
            if(runs[i]<=0||runs[i]>MAX_STEPS-size)throw new IllegalArgumentException("Invalid run length");
            size+=runs[i];
        }
        int stride=key.equals("Units")?1:0;
        int[] data=new int[size];
        int n=0;
        for(int i=0;i<runs.length;i+=2){
            for(int j=0;j<runs[i+1];j++)data[n++]=Math.addExact(runs[i],stride*j);
        }
        return data;
    }
    CompoundTag save(){
        var t=new CompoundTag();t.putInt("Qty",requested);t.put("Target",target);t.putInt("Made",made);
        t.putBoolean("FluidMB",true);t.putBoolean("WaterSource",infinite);t.put("Claim",encode(reserved));
        // Repeated operations are stored once, including their exact selected variants.
        var ids=new LinkedHashMap<Step<CompoundTag>,Integer>();
        sequence(t,"Sequence",steps.stream().mapToInt(s->ids.computeIfAbsent(s,k->ids.size())).toArray());
        ListTag list=new ListTag();
        for(var s:ids.keySet()){
            var row=new CompoundTag();row.putString("Machine",s.machine().name());row.putInt("Tier",s.tier());
            row.put("In",encode(s.inputs()));row.put("Out",encode(s.outputs()));list.add(row);
        }
        t.put("Rules",list);return t;
    }
    static TicketPlan load(CompoundTag t){
        boolean buckets=!t.getBoolean("FluidMB");
        var list=t.getList("Rules",Tag.TAG_COMPOUND);
        var rules=new ArrayList<Step<CompoundTag>>();
        for(int i=0;i<list.size();i++){
            var row=list.getCompound(i);
            rules.add(new Step<>(Kind.valueOf(row.getString("Machine")),row.getInt("Tier"),
                    decode(row.getList("In",10),buckets),decode(row.getList("Out",10),buckets)));
        }
        return new TicketPlan(t.getInt("Qty"),t.getCompound("Target"),t.getInt("Made"),
                decode(t.getList("Claim",10),buckets),Arrays.stream(sequence(t,"Sequence")).mapToObj(rules::get).toList(),t.getBoolean("WaterSource"));
    }
}
