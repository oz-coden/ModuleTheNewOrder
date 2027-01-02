package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import java.util.*;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;

/** Keep JEI's optional ghost API on the client side of the plugin. */
final class JeiSamples implements IGhostIngredientHandler<MachineScreen> {
    @Override public <I> List<Target<I>> getTargetsTyped(MachineScreen screen,ITypedIngredient<I> typed,boolean start){
        if(!(typed.getIngredient() instanceof ItemStack sample)||!Processes.usable(sample))return List.of();
        var id=ForgeAccess.id(sample.getItem());
        if(id==null)return List.of();
        var menu=screen.getMenu();
        List<Target<I>> targets=new ArrayList<>();
        for(int row=menu.module?0:-1;row<(menu.module?RackControls.ROWS:0);row++){
            Kind kind=menu.sampleKind(row);
            if(kind==null||!Processes.sampleMatches(Minecraft.getInstance().level,kind,sample))continue;
            var selection=new SampleSelection(menu.containerId,menu.page(),row,kind.ordinal(),id);
            if(menu.module)targets.add(new Drop<>(screen,screen.sampleArea(row),selection));
            if(!menu.module||menu.page()==2&&menu.link(20)==row)
                targets.add(new Drop<>(screen,screen.sampleArea(-1),selection));
        }
        return targets;
    }
    private record Drop<I>(MachineScreen screen,Rect2i area,SampleSelection selection) implements Target<I> {
        @Override public Rect2i getArea(){return area;}
        @Override public void accept(I ingredient){
            if(Minecraft.getInstance().screen==screen&&ingredient instanceof ItemStack stack&&Processes.usable(stack)
                    &&selection.item().equals(ForgeAccess.id(stack.getItem())))
                TerminalPackets.send(selection);
        }
    }
    @Override public void onComplete(){}
}
