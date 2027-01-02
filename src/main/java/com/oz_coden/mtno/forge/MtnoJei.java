package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import com.oz_coden.mtno.forge.RecipeIndex.Card;
import static mezz.jei.api.recipe.RecipeIngredientRole.*;

/** JEI alone discovers this plugin. Keep its types out of common entry points. */
@JeiPlugin
public final class MtnoJei implements IModPlugin {
    private final Map<String,RecipeType<Card>> types=new LinkedHashMap<>();
    public MtnoJei(){
        for(String group:List.of("pack","unpack","refit","crusher","roller","cutter","compressor","assembler","grower","melter","washer","centrifuge","electrolyzer","chemical_reactor","distiller"))
            types.put(group,RecipeType.create("mtno",group,Card.class));
    }
    @Override public ResourceLocation getPluginUid(){return new ResourceLocation("mtno","recipes");}
    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration r){
        r.addRecipeTransferHandler(new JeiCrafting(r.getTransferHelper()),RecipeTypes.CRAFTING);
    }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration r){
        r.addGhostIngredientHandler(MachineScreen.class,new JeiSamples());
    }
    @Override public void registerCategories(IRecipeCategoryRegistration r){
        var gui=r.getJeiHelpers().getGuiHelper();
        types.forEach((key,type)->{
            Kind machine=Arrays.stream(Kind.values()).filter(k->k.id.equals(key)).findFirst().orElse(null);
            Item item=MTNO.item(switch(key){
                case "pack","unpack" -> "t1_crusher";
                case "refit" -> "tier_2_kit";
                default -> machine.key(1);
            });
            ItemStack icon=new ItemStack(item);
            if(key.equals("pack"))icon=RecipeIndex.packed(item,1);
            Component title=tr("jei."+key);
            r.addRecipeCategories(new Category(type,machine,title,gui.createDrawableItemStack(icon)));
        });
    }
    @Override public void registerRecipes(IRecipeRegistration r){
        List<Card> index=RecipeIndex.cards();
        types.forEach((key,type)->r.addRecipes(type,index.stream().filter(card->key.equals(card.group())).toList()));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        for(String group:List.of("pack","unpack","refit"))r.addRecipeCatalyst(Items.CRAFTING_TABLE,types.get(group));
        for(Kind k:Kind.values())if(k.ticks>0&&!k.source()&&k!=Kind.HEATER)for(int t=1;t<=7;t++){
            Item machine=MTNO.item(k.key(t));
            for(int c=0;c<=9;c++){
                var stack=RecipeIndex.packed(machine,c);
                if(k==Kind.SMELTER)r.addRecipeCatalyst(stack,RecipeTypes.SMELTING);
                else if(k==Kind.ASSEMBLER)r.addRecipeCatalyst(stack,RecipeTypes.CRAFTING,types.get(k.id),
                        types.get("pack"),types.get("unpack"),types.get("refit"));
                else r.addRecipeCatalyst(stack,types.get(k.id));
            }
        }
    }
    private static Component tr(String key){return Component.translatable("gui.mtno."+key);}
    private record Category(RecipeType<Card> type,Kind machine,Component title,IDrawable icon) implements IRecipeCategory<Card>{
        @Override public RecipeType<Card> getRecipeType(){return type;}
        @Override public Component getTitle(){return title;}
        @Override public IDrawable getIcon(){return icon;}
        @Override public int getWidth(){return 154;}
        @Override public int getHeight(){return machine==null?78:57;}
        @Override public ResourceLocation getRegistryName(Card card){return card.id();}
        @Override public void setRecipe(IRecipeLayoutBuilder layout,Card card,IFocusGroup focuses){
            int n=card.inputs().size(),y=machine==null?23:6;
            for(int i=0;i<n;i++){
                int x=n==9?7+i%3*18:25+(2*i+1-n)*9;
                int top=n==9?5+i/3*18:y;
                layout.addSlot(machine==Kind.GROWER?CATALYST:INPUT,x,top).setStandardSlotBackground().addItemStack(card.inputs().get(i));
            }
            if(card.flow()!=null){
                var flow=card.flow();
                layout.addSlot(INPUT,25,y).setStandardSlotBackground().addFluidStack(Treatment.fluid(flow.input()),flow.amount());
                int x=134;
                for(var e:flow.outputs().entrySet()){
                    layout.addSlot(OUTPUT,x,y).setStandardSlotBackground().addFluidStack(Treatment.fluid(e.getKey()),e.getValue());
                    x-=20;
                }
                return;
            }
            if(card.process()!=null){
                var p=card.process();
                if(p.millibuckets()>0)layout.addSlot(INPUT,46,y).setStandardSlotBackground()
                    .addFluidStack(Treatment.fluid(p.fluid()),p.millibuckets());
                if(!p.trace().isEmpty())layout.addSlot(OUTPUT,111,y).setStandardSlotBackground()
                    .addItemStack(new ItemStack(MTNO.item(p.trace())));
            }
            var out=layout.addSlot(OUTPUT,machine==Kind.CENTRIFUGE?133:126,y).setOutputSlotBackground();
            if(machine!=Kind.MELTER){out.addItemStack(card.result());return;}
            var metal=Foundry.metal(card.result().getItem());
            int bars=card.result().getCount();
            var fluid=MTNO.MOLTEN.get(metal).get();
            if(card.caption().equals("forge.1")||card.caption().endsWith(".liquid")){
                out.addFluidStack(fluid,(long)Foundry.MB*bars);
                return;
            }
            if(card.caption().equals("forge.2"))
                layout.addSlot(INPUT,25,y).setStandardSlotBackground().addFluidStack(fluid,Foundry.MB);
            for(int form=0;form<4;form++)
                out.addItemStack(new ItemStack(Foundry.product(metal,form),bars*Foundry.yieldFor(form)));
        }
        @Override public void draw(Card card,IRecipeSlotsView slots,GuiGraphics g,double mx,double my){
            var font=Minecraft.getInstance().font;
            int y=machine==null?29:12;
            g.fill(70,y,108,y+3,0xff38776f);
            for(int i=0;i<6;i++)g.fill(104+i,y-4+i,105+i,y+7-i,0xff38776f);
            if(machine==null){
                g.drawString(font,card.caption(),67,5,0xff294866,false);
                g.drawString(font,tr(card.group().equals("refit")?"jei.up":"jei.grid"),6,65,0xff374555,false);
            }else{
                if(card.process()!=null&&card.process().tier()>1){
                    int t=card.process().tier();
                    String label=machine.refining()?"jei."+machine.id:card.caption();
                    g.drawString(font,tr(label).getString()+"   T"+t+"+",5,30,0xff294866,false);
                    int power=machine.power*com.oz_coden.mtno.Tuning.quarters(t);
                    g.drawString(font,"T"+t+"   "+(power/4.0)+" BE/t    "+(machine.ticks/(double)(1<<(t-1)))+" t",5,43,0xff294866,false);
                    return;
                }
                if(card.flow()!=null||machine.refining()){
                    var flow=card.flow();
                    g.drawString(font,tr(machine==Kind.CENTRIFUGE?"residue_tip":flow!=null?card.caption():"jei."+machine.id),5,30,0xff294866,false);
                    g.drawString(font,"T1  "+(machine.ticks*machine.power)+" BE"+(flow!=null&&flow.heat()>0?" + "+flow.heat()+" HU":"   "+machine.ticks+" t"),5,43,0xff294866,false);
                    return;
                }
                if(machine==Kind.MELTER){
                    String mode=card.caption().replace(".liquid","");
                    int tier=Foundry.metal(card.result().getItem()).tier;
                    g.drawString(font,tr(mode).getString()+"   T"+tier+"+",6,30,0xff294866,false);
                    int energy=40*com.oz_coden.mtno.Tuning.quarters(tier)/(1<<(tier-1));
                    String cost=mode.equals("forge.2")?Foundry.MB+" mB   "+energy+" BE":energy+" BE + "+(energy*4)+" HU";
                    g.drawString(font,cost,6,43,0xff294866,false);return;
                }
                g.drawString(font,tr(card.caption()),6,30,0xff294866,false);
                int ticks=machine==Kind.GROWER?Growth.ticks(card.inputs().get(0)):machine.ticks;
                g.drawString(font,"T1    "+machine.power+" BE/t    "+ticks+" t    "+(ticks*machine.power)+" BE",6,43,0xff374555,false);
            }
        }
    }
}
