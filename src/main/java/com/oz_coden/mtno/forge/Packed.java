package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** One transferable claim per recovered device, shared across dimensions.
 * The item never contains a recursive inventory or a client-provided machine state. */
final class Packed extends SavedData {
    private static final String KEY="MTNODevice";
    private final Map<UUID,CompoundTag> records=new HashMap<>();

    static Packed store(ServerLevel world){
        return world.getServer().overworld().getDataStorage()
                .computeIfAbsent(Packed::read,Packed::new,"mtno_devices");
    }
    private static Packed read(CompoundTag data){
        Packed p=new Packed();
        for(String key:data.getAllKeys())p.records.put(UUID.fromString(key),data.getCompound(key));
        return p;
    }
    @Override public CompoundTag save(CompoundTag data){
        records.forEach((id,state)->data.put(id.toString(),state.copy()));
        return data;
    }
    static boolean has(ItemStack s){return s.hasTag()&&s.getTag().contains(KEY);}
    private static String type(ItemStack s){return ForgeAccess.id(s.getItem()).toString();}
    private CompoundTag lookup(ItemStack s){
        if(!has(s)||!s.getTag().hasUUID(KEY)||s.getCount()!=1)return null;
        CompoundTag record=records.get(s.getTag().getUUID(KEY));
        return record!=null&&type(s).equals(record.getString("Type"))?record:null;
    }
    boolean valid(ItemStack s){return lookup(s)!=null;}
    ItemStack pack(Machine machine){
        var block=machine.getBlockState();
        var stack=new ItemStack(block.getBlock());
        var snapshot=machine.saveWithoutMetadata();
        var empty=new Machine(machine.getBlockPos(),block);
        if(empty.kind()==Kind.ASSEMBLER)empty.mode=2;
        if(snapshot.equals(empty.saveWithoutMetadata()))return stack;
        var record=new CompoundTag();
        record.putString("Type",type(stack));
        record.put("State",snapshot.copy());
        UUID id=UUID.randomUUID();
        records.put(id,record);
        stack.getOrCreateTag().putUUID(KEY,id);
        setDirty();
        return stack;
    }
    boolean restore(ItemStack stack,Machine machine){
        var record=lookup(stack);
        if(record==null||!stack.is(machine.getBlockState().getBlock().asItem()))return false;
        machine.load(record.getCompound("State").copy());
        if(machine.rack!=null)machine.rack.refresh();
        machine.setChanged();
        records.remove(stack.getTag().getUUID(KEY));
        setDirty();
        return true;
    }
}
