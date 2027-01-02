package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import java.util.*;
import com.oz_coden.mtno.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Containers;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** An ordered machine holds ingredients until the job completes, then holds the products
 * until all of them fit in the original network. Neither side is a ghost item. */
final class Order {
    final Radio.Site controller;
    final int ticks;
    double moduleEnergy;
    float moduleXp;
    final List<ItemStack> inputs=new ArrayList<>(),products=new ArrayList<>();
    boolean finished;
    UUID job,lease;
    int copies=1;

    Order(Radio.Site controller,int ticks){this.controller=controller;this.ticks=ticks;}
    static boolean supported(Recipe<?> recipe){
        return (recipe instanceof ShapedRecipe||recipe instanceof ShapelessRecipe)
                &&!recipe.isSpecial()&&recipe.canCraftInDimensions(3,3)
                &&recipe.getIngredients().size()<=9&&!recipe.getIngredients().isEmpty();
    }
    static String request(Grid grid,Level level,TerminalMenu menu,ResourceLocation id,int count){
        if(!grid.valid()||count!=1&&count!=8)return "network";
        ProcessOrder process=ProcessOrder.get(id);
        CraftingRecipe recipe=process;
        if(process==null){
            if(!(level.getRecipeManager().byKey(id).orElse(null) instanceof CraftingRecipe r)||!supported(r))return "recipe";
            recipe=r;
        }
        Kind kind=process==null?Kind.ASSEMBLER:process.rule.kind();
        int tier=process==null?1:process.tier;
        var machines=(kind==Kind.ASSEMBLER?grid.assemblers:grid.workers).stream()
                .filter(m->m.kind()==kind&&m.grade.tier()>=tier&&m.available()&&grid.exclusive(m))
                .sorted(Comparator.comparingInt((Machine m)->m.link.orders()?0:m.link.enabled()?2:1)
                        .thenComparingInt(m->-m.grade.tier())).toList();
        if(machines.isEmpty()){
            long all=grid.workers.stream().filter(m->m.kind()==kind).count();
            long eligible=grid.workers.stream().filter(m->m.kind()==kind&&m.grade.tier()>=tier).count();
            menu.diagnostics.add(OrderHelp.text(all==0?"absent":eligible==0?"tier":"busy",
                    OrderHelp.name(MTNO.item(kind.key(tier)))));
            if(eligible>0)menu.diagnostics.add(OrderHelp.text("check"));
            return kind==Kind.ASSEMBLER&&tier==1?"assembler":"worker";
        }
        // The preferred assembler might not support a higher-tier intermediate.
        int tried=0;
        for(var worker:machines){
            if(worker.grade.tier()<=tried)continue;
            tried=worker.grade.tier();
            menu.diagnostics.clear();
            Bank bank=new Bank(grid,Medium.ITEM);
            var plan=new CraftPlan(level,menu,bank,grid,worker);
            String result=plan.reserve(recipe,count,grid,worker,bank);
            if(!result.equals("missing"))return result;
        }
        return "missing";
    }
    static void add(List<ItemStack> list,ItemStack source){
        ItemStack left=source.copy();
        for(var existing:list){
            if(!ItemStack.isSameItemSameTags(existing,left))continue;
            int amount=Math.min(left.getCount(),existing.getMaxStackSize()-existing.getCount());
            existing.grow(amount);left.shrink(amount);
            if(left.isEmpty())return;
        }
        while(!left.isEmpty())list.add(left.split(left.getMaxStackSize()));
    }
    boolean deliver(Machine assembler){
        if(job!=null){
            Node owner=controller.node(assembler.getLevel());
            if(owner==null||owner.queue==null||!owner.queue.active(job,lease))return true;
            Grid connection=assembler.storage();
            if(connection==null||connection.controller!=owner||!connection.exclusive(assembler))return false;
            owner.queue.finish(job,lease,assembler);
            return true;
        }
        Grid grid=assembler.storage();
        if(grid==null||!grid.valid()||!controller.equals(grid.controllers.get(0))||!grid.workers.contains(assembler))return false;
        Bank bank=new Bank(grid,Medium.ITEM);
        for(var stack:products)if(bank.put(Bank.key(stack),stack.getCount())!=stack.getCount())return false;
        bank.commit();return true;
    }
    void drop(Level world,BlockPos pos){
        for(var stack:finished?products:inputs)
            Containers.dropItemStack(world,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,stack);
    }
    private static ListTag encode(List<ItemStack> stacks){
        ListTag list=new ListTag();
        for(var s:stacks)list.add(s.save(new CompoundTag()));
        return list;
    }
    CompoundTag save(){
        var tag=new CompoundTag();
        if(job!=null){tag.putUUID("Job",job);tag.putUUID("Lease",lease);tag.putInt("Copies",copies);}
        controller.save(tag,"Controller");tag.putInt("Ticks",ticks);
        if(moduleEnergy>0){tag.putDouble("ModuleEnergy",moduleEnergy);tag.putFloat("ModuleXp",moduleXp);}
        tag.putBoolean("Done",finished);tag.put("Ingredients",encode(inputs));tag.put("Products",encode(products));
        return tag;
    }
    static Order load(CompoundTag tag){
        Order job=new Order(Radio.Site.read(tag,"Controller"),Math.max(1,tag.getInt("Ticks")));
        if(tag.hasUUID("Job")){
            job.job=tag.getUUID("Job");job.lease=tag.getUUID("Lease");job.copies=tag.getInt("Copies");
        }
        job.moduleEnergy=tag.getDouble("ModuleEnergy");job.moduleXp=tag.getFloat("ModuleXp");
        job.finished=tag.getBoolean("Done");
        for(Tag row:tag.getList("Ingredients",Tag.TAG_COMPOUND))job.inputs.add(ItemStack.of((CompoundTag)row));
        for(Tag row:tag.getList("Products",Tag.TAG_COMPOUND))job.products.add(ItemStack.of((CompoundTag)row));
        return job;
    }
}
