package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Scale;

import com.oz_coden.mtno.Medium;

import java.math.BigInteger;
import java.util.List;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** Shared space is measured in four-thousandths of an SU. A single item is indivisible. */
final class CellItem extends Item {
    static final BigInteger K=Medium.ITEM.cost;
    final Medium medium; // null for a unified cell
    final int tier,compression;
    final long su;
    final BigInteger limit;
    CellItem(Medium medium,int tier,int compression){
        super(new Properties());
        this.medium=medium;this.tier=tier;this.compression=compression;
        su=Scale.cellUnits(medium==null,tier,compression);
        limit=BigInteger.valueOf(su).multiply(K);
    }
    static String key(Medium type,int t,int c){
        return "t"+t+"_"+Grade.prefix(c)+(type==null?"unified_cell":type.cell);
    }
    boolean accepts(Medium type){return medium==null||medium==type;}
    @Override public int getMaxStackSize(ItemStack stack){return stack.hasTag()?1:64;}
    static BigInteger number(CompoundTag root,String name){
        if(root==null)return BigInteger.ZERO;
        if(!root.contains(name,Tag.TAG_BYTE_ARRAY))return BigInteger.valueOf(root.getLong(name));
        byte[] bytes=root.getByteArray(name);
        return bytes.length==0?BigInteger.ZERO:new BigInteger(bytes);
    }
    static void write(CompoundTag root,String name,BigInteger n){
        if(n.bitLength()>63)root.putByteArray(name,n.toByteArray());
        else root.putLong(name,n.longValue());
    }
    CompoundTag section(ItemStack cell,Medium type){
        CompoundTag root=cell.getTagElement("MTNO");
        return root==null||medium!=null?root:root.getCompound(type.name());
    }
    BigInteger amount(ItemStack cell,Medium type){
        if(!accepts(type))return BigInteger.ZERO;
        var section=section(cell,type);
        if(section==null)return BigInteger.ZERO;
        var used=number(section,"Used");
        if(used.signum()>0)return used;
        // A missing or empty cached total must not make occupied space writable.
        if(!section.contains("Entries",Tag.TAG_LIST))return BigInteger.ZERO;
        BigInteger total=BigInteger.ZERO;
        for(Tag row:section.getList("Entries",Tag.TAG_COMPOUND))
            total=total.add(number((CompoundTag)row,"Amount").max(BigInteger.ZERO));
        return total;
    }
    BigInteger space(ItemStack cell){
        if(recovery(cell))return BigInteger.ZERO;
        BigInteger used=BigInteger.ZERO;
        for(Medium m:Medium.values())used=used.add(amount(cell,m).multiply(m.cost));
        return limit.subtract(used).max(BigInteger.ZERO);
    }
    static boolean recovery(ItemStack cell){
        var data=cell.getTagElement("MTNO");
        return data!=null&&data.getBoolean("Recovery");
    }
    @Override public boolean isBarVisible(ItemStack s){return s.getTagElement("MTNO")!=null;}
    @Override public int getBarWidth(ItemStack s){
        return Math.max(1,Math.round(13f*(1-space(s).floatValue()/limit.floatValue())));
    }
    @Override public int getBarColor(ItemStack s){return 0x39dfcd;}
    @Override public void appendHoverText(ItemStack s,Level level,List<Component> tooltip,TooltipFlag flags){
        if(recovery(s)){
            tooltip.add(medium==Medium.FLUID
                    ?Component.translatable("gui.mtno.recovery_fluid",amount(s,Medium.FLUID).toString())
                    :Component.translatable("gui.mtno.recovery",amount(s,Medium.ITEM).toString()));
            return;
        }
        if(medium==null){
            var occupied=new java.math.BigDecimal(limit.subtract(space(s))).divide(new java.math.BigDecimal(K)).stripTrailingZeros().toPlainString();
            tooltip.add(Component.literal(occupied+" / "+su+" SU"));
            for(Medium m:Medium.values())tooltip.add(Component.translatable("gui.mtno.meter."+m.ordinal())
                    .append("  "+amount(s,m)+" "+m.unit));
        }else tooltip.add(Component.literal(amount(s,medium)+" / "+limit.divide(medium.cost)+" "+medium.unit));
        if(s.hasTag())tooltip.add(Component.translatable("gui.mtno.cell_lock"));
    }
}
