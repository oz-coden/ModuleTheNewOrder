package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.GrowthCatalog;

import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** A core selects the product and cycle time. It is never part of the batch cost. */
final class Growth extends Item {
    final GrowthCatalog spec;
    private Processes.Rule recipe;
    Growth(GrowthCatalog spec){
        super(new Properties().stacksTo(1));
        this.spec=spec;
    }
    static boolean valid(ItemStack core){
        return !core.isEmpty()&&core.getItem() instanceof Growth;
    }
    static int ticks(ItemStack core){
        return valid(core)?((Growth)core.getItem()).spec.ticks:Kind.GROWER.ticks;
    }
    static Processes.Rule rule(ItemStack core){
        if(!valid(core))return null;
        Growth g=(Growth)core.getItem();
        if(g.recipe==null){
            Item item=MTNO.PARTS.containsKey(g.spec.output)?MTNO.item(g.spec.output):
                    ForgeAccess.item(new ResourceLocation("minecraft",g.spec.output));
            if(item==null||item==Items.AIR)return null;
            g.recipe=new Processes.Rule(Kind.GROWER,0,Map.of(),item,1);
        }
        return g.recipe;
    }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flags){
        var r=rule(stack);
        if(r!=null)lines.add(Component.translatable("gui.mtno.grow.info",r.product().getHoverName(),spec.ticks/20));
        var group=Component.translatable("gui.mtno.grow."+spec.family.name().toLowerCase(java.util.Locale.ROOT));
        lines.add(Component.translatable("gui.mtno.grow.energy",group,spec.baseEnergy()));
        lines.add(Component.translatable("gui.mtno.jei.core"));
    }
}
