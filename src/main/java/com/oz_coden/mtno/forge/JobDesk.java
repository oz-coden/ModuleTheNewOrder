package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.CraftingRecipe;
import static com.oz_coden.mtno.forge.TerminalPackets.*;
import static com.oz_coden.mtno.forge.TerminalMenu.*;

/** One pending quote per open terminal. Confirmation is single use and
 * must reproduce the same route and debits against fresh server state. */
final class JobDesk {
    private final TerminalMenu menu;
    private Node source;
    private TicketPlan proposal;
    private int sequence;
    boolean watching;
    Quote view;
    Orders board;
    JobDesk(TerminalMenu menu){this.menu=menu;board=new Orders(menu.containerId,List.of());}
    void update(Grid g){
        board=new Orders(menu.containerId,g.valid()?g.controller.queue.lines(g):List.of());
    }
    private CraftingRecipe resolve(Player player,String path){
        ResourceLocation id=ResourceLocation.tryParse(path);
        if(id==null)return null;
        var process=ProcessOrder.get(id);
        if(process!=null)return process;
        var recipe=player.level().getRecipeManager().byKey(id).orElse(null);
        return recipe instanceof CraftingRecipe craft&&Order.supported(craft)?craft:null;
    }
    String action(Player player,Grid g,int kind,int index,String path){
        if(kind==JOBS||kind==CLOSE_JOBS){
            watching=kind==JOBS;proposal=null;view=null;
            update(g);return null;
        }
        if(kind==CANCEL_JOB){
            boolean ok=false;
            if(g.valid()&&watching&&path.length()==36){
                try{
                    UUID id=UUID.fromString(path);
                    ok=board.jobs().stream().anyMatch(j->j.id().equals(id))&&g.controller.queue.cancel(g,id);
                }catch(IllegalArgumentException invalidId){return "changed";}
            }
            update(g);return ok?"returned":"changed";
        }
        TicketPlan old=proposal;
        Quote prev=view;
        proposal=null;view=null;watching=false;
        boolean auto=IndustrialOrders.industrial(path);
        var target=auto?IndustrialOrders.target(path):null;
        boolean fluid=target!=null&&TicketPlan.fluid(target);
        int max=fluid?IndustrialOrders.MAX_MB:512;
        var recipe=auto?null:resolve(player,path);
        int qty=index;
        boolean submit=kind==CONFIRM;
        String message=null;
        if(!g.valid())message="network";
        else if(recipe==null&&target==null)message="recipe";
        else if(submit){
            if(prev==null||old==null||prev.token()!=index||source!=g.controller||!prev.recipe().equals(path))message="changed";
            else qty=prev.quantity();
        }else if(index==-1||index==-8)qty=-index*(fluid?1000:auto?1:recipe.getResultItem(player.level().registryAccess()).getCount());
        if(message==null&&(qty<=0||qty>max))message="complex";
        List<Component> lines=new ArrayList<>();
        if(message==null){
            var plan=auto?new IndustrialOrders(g,player.level()).quote(target,qty,menu.diagnostics):
                    new CraftPlan(player.level(),menu,new Bank(g,Medium.ITEM),g,null).quote(recipe,qty,g);
            if(plan==null){
                message=submit?"changed":"missing";
                lines.addAll(menu.diagnostics);
            }else{
                if(submit&&!old.equals(plan))message="changed";
                else message=g.controller.queue.admit(g,plan,submit);
                if("ordered".equals(message)){
                    if(submit){
                        menu.lastCrafts=plan.steps().size();watching=true;update(g);return "queued";
                    }
                    proposal=plan;source=g.controller;message=null;
                }
                lines.add(TicketPlan.label(plan.target()));
                lines.add(jobText(fluid?"summaryMB":"summary",qty,plan.made(),plan.made()-qty));
                long energy=0;
                Map<Component,Integer> route=new LinkedHashMap<>();
                for(var step:plan.steps()){
                    var machine=step.machine();
                    if(machine==com.oz_coden.mtno.Kind.MODULE){
                        for(var m:g.workers)if(IndustrialOrders.accepts(m,step)){
                            energy+=(long)Math.ceil(m.rack.contract().energy());break;
                        }
                    }else energy+=machine==com.oz_coden.mtno.Kind.HEATER?
                            (5L*step.outputs().get(TicketPlan.heat())+3)/4:(long)machine.power*machine.ticks;
                    var name=MTNO.item(machine.key(step.tier())).getDescription();
                    route.merge(jobText("stage",name,TicketPlan.label(step.outputs().keySet().stream()
                        .filter(k->TicketPlan.medium(k)!=Medium.ITEM||!net.minecraft.world.item.ItemStack.of(k).is(net.minecraft.world.item.Items.BUCKET))
                        .findFirst().orElse(step.outputs().keySet().iterator().next()))),1,Integer::sum);
                }
                lines.add(jobText("total",plan.steps().size(),energy));
                lines.add(jobText("claim"));
                plan.reserved().forEach((k,n)->lines.add(TicketPlan.amount(k,n)));
                if(auto||plan.steps().stream().anyMatch(step->step.outputs().keySet().stream().anyMatch(k->TicketPlan.medium(k)!=Medium.ITEM)||step.machine()==com.oz_coden.mtno.Kind.CENTRIFUGE)){
                    lines.add(jobText("deliver"));
                    plan.delivery().forEach((k,n)->lines.add(TicketPlan.amount(k,n)));
                    if(plan.steps().stream().anyMatch(step->step.machine()==com.oz_coden.mtno.Kind.CENTRIFUGE))
                        lines.add(jobText("trace"));
                }
                lines.add(jobText("route"));
                route.forEach((k,n)->lines.add(jobText("item",k,n)));
            }
        }
        if(message!=null)lines.add(0,Component.translatable("gui.mtno.message."+message));
        if(lines.size()>128){
            proposal=null;lines.subList(127,lines.size()).clear();lines.add(jobText("limit"));
        }
        view=new Quote(menu.containerId,path,Math.max(1,Math.min(qty,max)),proposal==null?0:++sequence,List.copyOf(lines));
        return null;
    }
}
