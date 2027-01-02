package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Scale;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** Dispatch on demand. Only unused purchased energy and conversion remainders persist. */
final class Power {
    int level,tank;
    private long reserve,capacity;
    private int thermalRemainder,exhaust;
    static long rating(Kind k,Grade grade){
        return Scale.rating(k,grade.tier(),grade.compression());
    }
    static long environment(Machine m){
        return environment(m,m.kind(),m.grade);
    }
    static long environment(Machine m,Kind kind,Grade grade){
        var world=m.getLevel();
        // The light engine can still report full sky for a tick after
        // a solid roof is placed directly on the panel.
        var above=m.getBlockPos().above();
        boolean exposed=world.dimensionType().hasSkyLight()&&world.canSeeSky(above)
                &&world.getBlockState(above).getLightBlock(world,above)<15;
        return Scale.environment(kind,rating(kind,grade),m.getBlockPos().getY(),
                exposed,
                world.isDay(),world.isRaining(),world.isThundering());
    }
    // Units of ten BE at T1.
    static int fuel(Kind k,ItemStack s){
        if(s.isEmpty()||Packed.has(s))return 0;
        if(k==Kind.FIRE)return ForgeAccess.burnTime(s);
        if(k==Kind.HYDRO)return s.is(Items.WATER_BUCKET)&&!s.hasTag()?1600:0;
        if(k!=Kind.BIO||s.hasTag())return 0;
        if(s.is(Items.ROTTEN_FLESH))return 320;
        if(s.is(Items.CARROT)||s.is(Items.POTATO))return 240;
        if(s.is(Items.WHEAT)||s.is(Items.SUGAR_CANE))return 200;
        if(s.is(net.minecraft.tags.ItemTags.LEAVES))return 60;
        if(s.is(Items.WHEAT_SEEDS)||s.is(Items.BEETROOT_SEEDS)||s.is(Items.PUMPKIN_SEEDS)||s.is(Items.MELON_SEEDS))return 40;
        return Math.max(0,Math.round(200*ComposterBlock.COMPOSTABLES.getFloat(s.getItem())));
    }
    private boolean allowed(Machine m,ItemStack container){
        var out=m.getItem(Machine.OUT);
        return container.isEmpty()||out.isEmpty()||ItemStack.isSameItemSameTags(out,container)
                &&out.getCount()+container.getCount()<=out.getMaxStackSize();
    }
    private long value(Machine m,ItemStack input){
        return (long)fuel(m.kind(),input)*Scale.fuelMultiplier(m.kind(),m.grade.tier());
    }
    private long itemFuel(Machine m,long need,boolean commit){
        ItemStack input=m.getItem(0);
        boolean linked=input.isEmpty();
        if(linked){
            if(!m.link.enabled()||!m.kind().burn())return 0;
            input=m.link.sampleFuel();
        }
        long per=value(m,input);
        if(per==0)return 0;
        ItemStack container=input.getCraftingRemainingItem();
        if(!allowed(m,container))return 0;
        long count=Math.min(container.isEmpty()?m.grade.copies():1,1+(need-1)/per);
        if(linked)count=m.link.request(Medium.ITEM,Bank.key(input),count,commit);
        else count=Math.min(count,input.getCount());
        if(count>0&&commit){
            if(!linked)input.shrink((int)count);
            if(!container.isEmpty()){
                var out=m.getItem(Machine.OUT);
                if(out.isEmpty())m.setItem(Machine.OUT,container.copy());else out.grow(container.getCount());
            }
        }
        return Math.multiplyExact(per,count);
    }
    private long liquid(Machine m,long need,boolean commit){
        boolean fire=m.kind()==Kind.FIRE;
        long rate=Scale.fluidRate(m.kind(),m.grade.tier());
        long units=1+(need-1)/rate;
        int local=(int)Math.min(units,tank);
        if(commit)tank-=local;
        long used=local;
        // Local pipes without a controller may expose a pump or smelter.
        if(!fire&&used<units)for(var side:Grid.SIDES){
            var pos=m.getBlockPos().relative(side);
            var world=m.getLevel();
            if(!Grid.loaded(world,pos))continue;
            var b=world.getBlockState(pos).getBlock();
            if(!Grid.line(b,Medium.FLUID)&&!Utility.pump(b))continue;
            Grid g=Grid.via(world,pos,Medium.FLUID);
            if(g.ambiguous||g.valid())continue;
            if(m.kind()==Kind.HYDRO&&g.waterSource)used=units;
            if(m.kind()==Kind.XP)for(Machine outlet:g.outlets){
                int n=(int)Math.min(units-used,outlet.xpAvailable());
                if(commit&&n>0)outlet.debitXp(n);
                used+=n;
                if(used==units)break;
            }
            if(used==units)break;
        }
        if(used<units&&(!fire||m.link.sampleFuel().is(Items.LAVA_BUCKET))){
            var key=fire?Bank.key(new FluidStack(net.minecraft.world.level.material.Fluids.LAVA,1)):m.kind()==Kind.XP?Bank.xp():Bank.water();
            used+=m.link.request(Medium.FLUID,key,units-used,commit);
        }
        if(used==0&&m.kind()==Kind.HYDRO)return itemFuel(m,need,commit);
        return used*rate;
    }
    private long purchase(Machine m,long need,boolean commit){
        if(m.kind()==Kind.FIRE){
            if(!m.getItem(0).isEmpty())return itemFuel(m,need,commit);
            long amount=liquid(m,need,commit);
            return amount>0?amount:itemFuel(m,need,commit);
        }
        if(m.kind()==Kind.BIO)return itemFuel(m,need,commit);
        if(m.kind().tank())return liquid(m,need,commit);
        // Integer twentieths of one BE preserve conversion efficiency for small requests.
        int efficiency=9+m.grade.tier();
        long wanted=(need*20-thermalRemainder+efficiency-1)/efficiency;
        long hu=m.link.request(Medium.HEAT,Bank.ENERGY,wanted,commit);
        long units=hu*efficiency+thermalRemainder;
        if(commit&&units>=20)thermalRemainder=(int)(units%20);
        return units/20;
    }
    boolean ready(Machine m){return reserve>0||purchase(m,1,false)>0;}
    long produce(Machine m,double need){
        long request=Math.max(0,Math.min(rating(m.kind(),m.grade),(long)Math.ceil(need)));
        if(request>reserve){
            long cost=request-reserve;
            // Do not spend a lone HU unless it can produce a full BE.
            if(m.kind()!=Kind.THERMAL||purchase(m,1,false)>0){
                long purchased=purchase(m,cost,true);
                if(purchased>0){reserve+=purchased;capacity=reserve;}
            }
        }
        long sent=Math.min(request,reserve);
        reserve-=sent;
        if(sent>0){
            if(m.kind().burn())recoverHeat(m,sent);
            m.setChanged();
        }
        level=m.kind().burn()?(capacity==0?0:(int)(1000.0*reserve/capacity))
                :(int)(1000L*sent/rating(m.kind(),m.grade));
        m.status=sent>0?4:request==0?11:!m.getItem(0).isEmpty()&&!m.getItem(Machine.OUT).isEmpty()?2:10;
        return sent;
    }
    void recoverHeat(Machine m,long production){
        long total=production+exhaust;
        int remainder=(int)(total%4);
        if(remainder!=exhaust){exhaust=remainder;m.setChanged();}
        if(total>=4)Utility.recover(m,total/4);
    }
    void save(CompoundTag tag){
        if(reserve>0){tag.putLong("FuelBE",reserve);tag.putLong("FuelCapacity",capacity);}
        if(tank>0)tag.putInt("FluidFuel",tank);
        if(thermalRemainder>0)tag.putInt("ThermalPart",thermalRemainder);
        if(exhaust>0)tag.putInt("ExhaustPart",exhaust);
    }
    void load(CompoundTag tag){
        reserve=Math.max(0,tag.getLong("FuelBE"));capacity=Math.max(reserve,tag.getLong("FuelCapacity"));
        thermalRemainder=Math.floorMod(tag.getInt("ThermalPart"),20);
        exhaust=Math.floorMod(tag.getInt("ExhaustPart"),4);
        tank=Math.max(0,Math.min(16000,tag.getInt("FluidFuel")));
    }
    static final class Intake implements IFluidHandler {
        final Machine m;
        Intake(Machine m){this.m=m;}
        private net.minecraft.world.level.material.Fluid fluid(){
            return m.kind()==Kind.FIRE?net.minecraft.world.level.material.Fluids.LAVA:m.kind()==Kind.XP?MTNO.XP.get():net.minecraft.world.level.material.Fluids.WATER;
        }
        public int getTanks(){return 1;}
        public int getTankCapacity(int i){return i==0?16000:0;}
        public FluidStack getFluidInTank(int i){
            return i!=0||m.plant.tank==0?FluidStack.EMPTY:new FluidStack(fluid(),m.plant.tank);
        }
        public boolean isFluidValid(int i,FluidStack f){return i==0&&!f.isEmpty()&&f.getFluid()==fluid()&&!f.hasTag();}
        public int fill(FluidStack f,FluidAction action){
            if(!isFluidValid(0,f)||m.isRemoved()||m.getLevel()==null||m.getLevel().isClientSide)return 0;
            int n=Math.min(16000-m.plant.tank,f.getAmount());
            if(n>0&&action.execute()){m.plant.tank+=n;m.setChanged();}
            return n;
        }
        public FluidStack drain(FluidStack f,FluidAction a){return FluidStack.EMPTY;}
        public FluidStack drain(int n,FluidAction a){return FluidStack.EMPTY;}
    }
}
