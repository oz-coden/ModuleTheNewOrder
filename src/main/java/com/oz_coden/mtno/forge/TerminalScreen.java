package com.oz_coden.mtno.forge;

import java.util.*;
import java.math.BigInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import static com.oz_coden.mtno.forge.TerminalPackets.*;

/** Stock icons are views only. The server resolves every operation against its own revision. */
final class TerminalScreen extends AbstractContainerScreen<TerminalMenu> {
    private static final int WHITE=0xffeffaff,DIM=0xffaac1d4,AQUA=0xff63edd8,GOLD=0xffffc470;
    private static final int[] ACCENTS={0xff70e1d1,0xffffce66,0xff69baff,0xffff925c};
    private static final String[] UNITS={"SU","BE","mB","HU"};
    private record Entry(ItemStack icon,BigInteger amount,int index,String recipe,Component ingredients){}
    private final List<Entry> catalog=new ArrayList<>(),visible=new ArrayList<>();
    private boolean wide,itemsOnly,meters,limits;
    private int meterTop(int i){return menu.hasBench()?37+20*i:23+24*i;}
    private int sort;
    private boolean bench(){return !crafting&&!factory&&!wide&&!liquid&&!meters&&menu.hasBench();}
    private int columns(){return wide&&!factory?15:9;}
    private int perPage(){return columns()*4;}
    private static boolean fillable(String id){
        return id.equals("minecraft:water")||id.equals("minecraft:lava");
    }
    private String label(Entry e){
        return e.index<0&&!crafting?e.ingredients.getString():e.icon.getHoverName().getString();
    }
    private void addFluids(String text){
        for(var row:menu.fluids){
            var fluid=ForgeAccess.fluid(row.id());
            if(fluid==null)continue;
            String id=row.id().toString();
            var name=fluid.getFluidType().getDescription();
            if(!id.contains(text)&&!name.getString().toLowerCase(Locale.ROOT).contains(text))continue;
            boolean infinite=id.equals("minecraft:water")&&menu.infiniteWater;
            visible.add(new Entry(ItemStack.EMPTY,infinite?BigInteger.valueOf(-1):row.amount(),-1,id,name));
        }
    }
    private void fluidIcon(GuiGraphics g,Entry entry,int x,int y){
        var fluidId=entry.recipe.replace(IndustrialOrders.FLUID,"mtno:");
        var f=ForgeAccess.fluid(new net.minecraft.resources.ResourceLocation(fluidId));
        if(f==null)return;
        if(fillable(entry.recipe))g.renderItem(new ItemStack(f.getBucket()),x,y);
        else{
            int color=net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(f).getTintColor()|0xff000000;
            g.fill(x+2,y+1,x+14,y+14,0xff62849a);
            g.fill(x+3,y+2,x+13,y+13,0xff11202f);
            g.fill(x+3,y+4,x+13,y+13,color);
            g.fill(x+4,y+3,x+6,y+9,0xaaffffff);
            var id=fluidId;
            String sign=switch(id){
                case "mtno:oxygen"->"O";
                case "mtno:hydrogen"->"H";
                case "mtno:steam"->"S";
                case "mtno:liquid_xp"->"XP";
                case "mtno:distilled_water"->"D";
                default->f.getFluidType().getDensity()<0?"G":"~";
            };
            g.drawCenteredString(font,sign,x+8,y+1,WHITE);
        }
        g.fill(x,y,x+2,y+6,f.getFluidType().getDensity()<0?AQUA:0xff69baff);
    }
    private boolean liquid;
    private int liquidPage;
    private int fluidPages(){return Math.max(1,(menu.fluids.size()+6)/7);}
    private String fluidAmount(FluidRow row){
        return menu.infiniteWater&&row.id().toString().equals("minecraft:water")?"∞":compact(row.amount());
    }
    private void drawFluids(GuiGraphics g,int x,int y){
        liquidPage=Math.min(liquidPage,fluidPages()-1);
        for(int i=0;i<7;i++){
            int at=7*liquidPage+i,yy=20+18*i;
            if(at>=menu.fluids.size())break;
            var row=menu.fluids.get(at);
            var f=ForgeAccess.fluid(row.id());
            if(f==null)continue;
            var ft=f.getFluidType();
            g.fill(181,yy,288,yy+16,0xff20384a);
            clipped(g,ft.getDescription(),184,yy+4,65,ft.getDensity()<0?AQUA:0xff95ceff);
            String n=fluidAmount(row);g.drawString(font,n,286-font.width(n),yy+4,WHITE,false);
        }
        if(menu.fluids.isEmpty())g.drawCenteredString(font,tr("empty"),234,70,DIM);
        button(g,182,150,24,Component.literal("<"),false,x,y);
        button(g,263,150,24,Component.literal(">"),false,x,y);
        g.drawCenteredString(font,(liquidPage+1)+"/"+fluidPages()+" mB",234,154,DIM);
    }
    private boolean factory,goalsOnly;
    private Item selected;
    private EditBox amount;
    private FactoryRow selectedRow(){
        if(selected!=null)for(var row:menu.board.rows())if(row.item()==selected)return row;
        return null;
    }
    private void select(FactoryRow row){
        selected=row==null?null:row.item();
        amount.setValue(row==null?"":row.goal()==0?"64":Long.toString(row.goal()));
        amount.setVisible(factory&&row!=null);
    }
    private void factoryAction(int kind){
        var row=selectedRow();
        if(row==null)return;
        send(new Action(menu.containerId,menu.board.revision(),kind,Item.getId(selected),amount.getValue()));
    }
    private void switchFactory(){
        factory=!factory;menu.factoryPage=factory;goalsOnly=false;page=0;dirty=true;
        select(null);search.setValue("");expires=0;
        if(factory)menu.board=Board.empty(menu.containerId);
        request(factory?TerminalMenu.WATCH:TerminalMenu.CLOSE_BOARD,0,"");
    }
    private boolean factoryClick(double x,double y,int mouse){
        if(mouse!=0)return true;
        if(hit(x,y,96,20,74)){goalsOnly=x>=132;dirty=true;page=0;return true;}
        if(x>=7&&x<169&&y>=39&&y<111){
            refresh();Entry e=entry(x,y);
            if(e!=null)select(menu.board.rows().get(e.index));
            return true;
        }
        if(hit(x,y,7,113,34)){page=Math.max(0,page-1);return true;}
        if(hit(x,y,135,113,34)){page=Math.min(pages()-1,page+1);return true;}
        if(x<176)return false;
        var row=selectedRow();
        if(row==null)return true;
        if(hit(x,y,182,98,51))factoryAction(TerminalMenu.GOAL);
        else if(row.goal()>0){
            if(hit(x,y,236,98,51))factoryAction(TerminalMenu.PRIORITY);
            else if(hit(x,y,182,117,51))factoryAction(TerminalMenu.PAUSE);
            else if(hit(x,y,236,117,51)){
                if(hasShiftDown())factoryAction(TerminalMenu.DELETE);
                else{notice="shift";expires=net.minecraft.Util.getMillis()+2000;}
            }
        }
        return true;
    }
    private static String num(long n){return compact(BigInteger.valueOf(n));}
    private Component state(FactoryRow row){
        if(row.state()==com.oz_coden.mtno.ProductionPlan.State.READY&&row.goal()==0)return tr("factory.idle");
        return tr("factory."+row.state().name());
    }
    private void clipped(GuiGraphics g,Component label,int x,int y,int width,int color){
        g.drawString(font,font.plainSubstrByWidth(label.getString(),width),x,y,color,false);
    }
    private void drawFactory(GuiGraphics g,int x,int y){
        button(g,96,20,35,tr("factory.all"),!goalsOnly,x,y);
        button(g,133,20,36,tr("factory.goals"),goalsOnly,x,y);
        var b=menu.board;
        if(visible.isEmpty())g.drawCenteredString(font,tr("factory.empty"),88,69,DIM);
        var row=selectedRow();
        if(row==null){
            int line=0;
            for(String hint:List.of("pick","set","mode","recipe","wire","select"))
                clipped(g,tr("factory.hint."+hint),182,24+line++*18,106,line==1?AQUA:DIM);
        }else{
            g.renderItem(new ItemStack(row.item()),182,20);
            clipped(g,row.item().getDescription(),201,24,86,WHITE);
            clipped(g,tr("factory.stock",num(row.stock()),row.goal()==0?"–":num(row.goal())),182,42,106,WHITE);
            clipped(g,state(row),182,54,106,row.state().ordinal()<2?AQUA:GOLD);
            clipped(g,tr("factory.target"),182,67,106,DIM);
            button(g,182,98,51,tr("factory.save"),true,x,y);
            if(row.goal()>0){
                button(g,236,98,51,tr("factory.p"+row.priority()),false,x,y);
                button(g,182,117,51,tr(row.paused()?"module.run":"module.pause"),row.paused(),x,y);
                button(g,236,117,51,tr("factory.remove"),false,x,y);
            }
            clipped(g,tr("factory.flow",num(row.made()),num(row.used())),182,138,106,AQUA);
            clipped(g,tr("factory.pending",num(row.pending())),182,151,106,DIM);
        }
        g.fill(182,164,287,165,0xff365068);
        clipped(g,tr("factory.running",b.active(),b.total()),182,170,106,WHITE);
        clipped(g,Component.literal("~ "+num(b.power())+" BE/t"),182,183,106,GOLD);
        boolean shown=net.minecraft.Util.getMillis()<expires;
        clipped(g,shown?tr("message."+notice,steps):tr("factory.hover"),182,198,106,shown?AQUA:DIM);
    }
    private void factoryTip(GuiGraphics g,int x,int y,int mx,int my){
        var e=entry(mx,my);
        var row=e!=null?menu.board.rows().get(e.index):selectedRow();
        if(hit(mx,my,236,117,51)&&row!=null&&row.goal()>0){
            g.renderTooltip(font,tr("message.shift"),x,y);return;
        }
        if(mx>=180&&my>=165&&my<195){
            g.renderTooltip(font,tr("factory.power"),x,y);return;
        }
        if(row==null||e==null&&(mx<180||my<19||my>=165||my>=66&&my<137))return;
        var lines=new ArrayList<Component>();
        lines.add(row.item().getDescription());
        lines.add(tr("factory.stock",row.stock(),row.goal()==0?"–":row.goal()));
        lines.add(tr("factory.pending",row.pending()));
        lines.add(tr("factory.providers",row.providers()));
        lines.add(state(row));
        if(row.reason()!=row.item())lines.add(tr("factory.reason",row.reason().getDescription()));
        lines.add(tr("factory.totals",row.made(),row.used()));
        g.renderComponentTooltip(font,lines,x,y);
    }
    private EditBox quantity;
    private boolean buckets=true;
    private boolean fluidOrder(){return menu.desk.view!=null&&menu.desk.view.recipe().startsWith(IndustrialOrders.FLUID);}
    private int requested(){
        if(quantity.getValue().isEmpty())return 0;
        int n=Integer.parseInt(quantity.getValue());
        return fluidOrder()&&buckets?n*1000:n;
    }
    private void setQuantity(int amount){
        if(fluidOrder()&&amount%1000!=0)buckets=false;
        quantity.setWidth(fluidOrder()?35:58);
        quantity.setValue(Integer.toString(fluidOrder()&&buckets?amount/1000:amount));
    }
    private boolean tracking;
    private int offset;
    private UUID highlighted;
    private static final int ROWS=9;
    static void receive(Quote q){
        var player=Minecraft.getInstance().player;
        if(player==null||!(player.containerMenu instanceof TerminalMenu m)||q.window()!=m.containerId)return;
        m.desk.view=q;
        if(Minecraft.getInstance().screen instanceof TerminalScreen screen){
            screen.tracking=false;screen.wide=false;screen.offset=0;screen.page=0;screen.dirty=true;
            screen.setQuantity(q.quantity());screen.expires=0;
        }
    }
    static void receive(Orders q){
        var player=Minecraft.getInstance().player;
        if(player==null||!(player.containerMenu instanceof TerminalMenu m)||q.window()!=m.containerId)return;
        m.desk.board=q;
    }
    private boolean desk(){return crafting&&!wide&&!factory;}
    private List<JobLine> jobs(){return menu.desk.board.jobs();}
    private JobLine selectedJob(){
        for(var j:jobs())if(j.id().equals(highlighted))return j;
        return null;
    }
    private int listSize(){
        var q=menu.desk.view;
        return tracking?jobs().size():q==null?0:q.lines().size();
    }
    private void scrollDesk(int delta){offset=Math.max(0,Math.min(offset+delta,listSize()-ROWS));}
    private void watch(boolean open){
        tracking=open;offset=0;highlighted=null;expires=0;menu.desk.view=null;
        request(open?TerminalMenu.JOBS:TerminalMenu.CLOSE_JOBS,0,"");
    }
    private void estimate(){
        var q=menu.desk.view;
        if(q!=null&&!quantity.getValue().isEmpty())request(TerminalMenu.QUOTE,requested(),q.recipe());
    }
    private boolean confirmable(){
        var q=menu.desk.view;
        return q!=null&&q.token()!=0&&q.quantity()==requested();
    }
    private boolean deskClick(double x,double y,int mouse){
        if(mouse!=0)return true;
        if(hit(x,y,181,20,107)){watch(x>=234);return true;}
        if(tracking){
            int i=offset+(int)((y-63)/12);
            if(y>=63&&y<171&&i<jobs().size())highlighted=jobs().get(i).id();
            if(hit(x,y,182,194,106)&&selectedJob()!=null&&hasShiftDown())
                request(TerminalMenu.CANCEL_JOB,0,highlighted.toString());
        }else{
            if(fluidOrder()&&hit(x,y,219,41,22)){
                int n=requested();
                if(buckets&&n<=999999||!buckets&&n%1000==0){
                    buckets=!buckets;setQuantity(n);
                }
                return true;
            }
            if(hit(x,y,243,41,45))estimate();
            if(hit(x,y,182,194,106)&&confirmable()){
                var q=menu.desk.view;menu.desk.view=null;
                request(TerminalMenu.CONFIRM,q.token(),q.recipe());
            }
        }
        if(hit(x,y,182,174,24))scrollDesk(-ROWS);
        if(hit(x,y,264,174,24))scrollDesk(ROWS);
        return true;
    }
    private void drawDesk(GuiGraphics g,int x,int y){
        scrollDesk(0);
        button(g,181,20,52,tr("jobs.quote"),!tracking,x,y);
        button(g,235,20,53,tr("jobs.list"),tracking,x,y);
        if(tracking){
            clipped(g,net.minecraft.Util.getMillis()<expires?feedback():tr("jobs.queue",jobs().size()),182,45,106,AQUA);
        }else{
            if(fluidOrder())button(g,219,41,22,Component.literal(buckets?"B":"mB"),false,x,y);
            button(g,243,41,45,tr("jobs.update"),false,x,y);
            if(menu.desk.view==null){
                clipped(g,tr("jobs.pick"),182,70,106,AQUA);
                clipped(g,tr("jobs.input"),182,88,106,DIM);
                clipped(g,tr("jobs.help"),182,106,106,DIM);
            }
        }
        for(int i=offset;i<Math.min(offset+ROWS,listSize());i++){
            int top=63+(i-offset)*12;
            if(tracking){
                var job=jobs().get(i);
                if(job.id().equals(highlighted))g.fill(180,top,289,top+12,0xff31556a);
                boolean waiting=job.status().equals("refund")||job.status().equals("deposit");
                clipped(g,waiting?tr("jobs."+job.status()):job.name(),182,top+1,58,waiting?GOLD:WHITE);
                var n=job.done()+"/"+job.total();
                g.drawString(font,n,287-font.width(n),top+1,job.status().equals("running")?AQUA:GOLD,false);
            }else{
                var q=menu.desk.view;
                clipped(g,q.lines().get(i),182,top+1,106,i==0&&q.token()==0?GOLD:i<=2?AQUA:WHITE);
            }
        }
        button(g,182,174,24,Component.literal("<"),false,x,y);
        button(g,264,174,24,Component.literal(">"),false,x,y);
        g.drawCenteredString(font,(listSize()==0?"–":(offset+1)+" / "+listSize()),235,178,DIM);
        if(tracking)button(g,182,194,106,tr(selectedJob()==null?"jobs.choose":"jobs.cancel"),selectedJob()!=null,x,y);
        else button(g,182,194,106,tr(confirmable()?"jobs.confirm":"jobs.preview"),confirmable(),x,y);
    }
    private void deskTip(GuiGraphics g,int x,int y,int mx,int my){
        if(my<63||my>=171)return;
        int i=offset+(my-63)/12;
        if(i>=listSize())return;
        if(tracking){
            var j=jobs().get(i);
            List<Component> tips=new ArrayList<>();
            tips.add(j.name().copy().append("  ").append(tr("jobs."+j.status())));
            tips.addAll(j.info());g.renderComponentTooltip(font,tips,x,y);
        }else g.renderTooltip(font,menu.desk.view.lines().get(i),x,y);
    }
    private boolean crafting;
    private int page;
    private EditBox search;
    private boolean dirty=true;
    private String query="";
    private String notice="",failedRecipe="";
    private List<Component> details=List.of();
    private Component feedback(){
        return details.isEmpty()?tr("message."+notice,steps):tr("need.hint",tr("message."+notice,steps));
    }
    private int steps;
    private long expires;

    TerminalScreen(TerminalMenu menu,Inventory inv,Component title){
        super(menu,inv,title);
        imageWidth=294;imageHeight=214;
    }
    static void receive(Board board){
        var player=Minecraft.getInstance().player;
        if(player==null||!(player.containerMenu instanceof TerminalMenu m)||board.window()!=m.containerId)return;
        m.board=board;
        if(Minecraft.getInstance().screen instanceof TerminalScreen screen)screen.dirty=true;
    }
    static void receive(Page page){
        var player=Minecraft.getInstance().player;
        if(player==null||!(player.containerMenu instanceof TerminalMenu m)||page.window()!=m.containerId)return;
        if(page.reset()){m.revision=page.revision();m.rows.clear();}
        if(page.revision()!=m.revision)return;
        m.rows.addAll(page.rows());
        if(Minecraft.getInstance().screen instanceof TerminalScreen screen)screen.dirty=true;
    }
    static void receive(Counts update){
        var player=Minecraft.getInstance().player;
        if(player==null||!(player.containerMenu instanceof TerminalMenu m)||update.window()!=m.containerId
                ||update.revision()!=m.revision)return;
        for(var change:update.changes()){
            if(change.index()<0||change.index()>=m.rows.size())continue;
            m.rows.set(change.index(),new Row(m.rows.get(change.index()).item(),change.amount()));
        }
        if(Minecraft.getInstance().screen instanceof TerminalScreen screen)screen.dirty=true;
    }
    static void receive(Notice notice){
        if(Minecraft.getInstance().screen instanceof TerminalScreen screen&&notice.window()==screen.menu.containerId){
            if(notice.key().equals("queued")){
                screen.tracking=true;screen.offset=0;screen.highlighted=null;
            }
            screen.notice=notice.key();screen.steps=notice.crafts();
            screen.details=notice.details();screen.failedRecipe=notice.recipe();
            screen.expires=net.minecraft.Util.getMillis()+(screen.details.isEmpty()?2200:30000);
        }
    }
    static void receive(Stats stats){
        var player=Minecraft.getInstance().player;
        if(player!=null&&player.containerMenu instanceof TerminalMenu m&&stats.window()==m.containerId)
            {
                if((m.infiniteWater!=stats.infiniteWater()||!m.fluids.equals(stats.fluids()))
                        &&Minecraft.getInstance().screen instanceof TerminalScreen screen)screen.dirty=true;
                m.stats=stats.values();m.fluids=stats.fluids();m.infiniteWater=stats.infiniteWater();
            }
    }
    private static Component tr(String key,Object... args){return Component.translatable("gui.mtno."+key,args);}
    @Override protected void init(){
        super.init();
        search=new EditBox(font,leftPos+8,topPos+21,84,14,tr("search"));
        search.setMaxLength(64);search.setHint(tr("search"));search.setValue(query);
        search.setResponder(s->{query=s;dirty=true;page=0;});
        addRenderableWidget(search);
        String previous=amount==null?"":amount.getValue();
        amount=new EditBox(font,leftPos+184,topPos+79,101,15,tr("factory.target"));
        amount.setMaxLength(19);amount.setFilter(v->v.chars().allMatch(ch->ch>='0'&&ch<='9'));
        amount.setValue(previous);amount.setVisible(factory&&selectedRow()!=null);
        addRenderableWidget(amount);
        String old=quantity==null?"1":quantity.getValue();
        quantity=new EditBox(font,leftPos+182,topPos+42,58,14,tr("jobs.qty"));
        quantity.setMaxLength(6);quantity.setFilter(v->v.matches("[0-9]{0,6}"));
        quantity.setValue(old);if(fluidOrder())quantity.setWidth(35);quantity.setVisible(false);addRenderableWidget(quantity);
        dirty=true;
    }
    private void catalog(){
        if(!catalog.isEmpty()||minecraft.level==null)return;
        var level=minecraft.level;
        for(var name:IndustrialOrders.fluids()){
            var id=IndustrialOrders.FLUID+name;
            catalog.add(new Entry(ItemStack.EMPTY,BigInteger.valueOf(1000),-2,id,
                    TicketPlan.label(TicketPlan.liquid(name))));
        }
        for(var item:IndustrialOrders.products(level))
            catalog.add(new Entry(new ItemStack(item),BigInteger.ONE,-1,IndustrialOrders.id(item),tr("jobs.auto")));
        List<CraftingRecipe> entries=new ArrayList<>(ProcessOrder.all());
        for(var recipe:level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING))
            if(ProcessOrder.get(recipe.getId())==null&&Order.supported(recipe))entries.add(recipe);
        for(var recipe:entries){
            ItemStack icon=recipe.getResultItem(level.registryAccess());
            if(!Bank.allowed(icon))continue;
            Map<String,Integer> cost=new LinkedHashMap<>();
            for(Ingredient i:recipe.getIngredients()){
                if(i.isEmpty())continue;
                ItemStack[] variants=i.getItems();
                if(variants.length>0)cost.merge(variants[0].getHoverName().getString()+(variants.length>1?"*":""),1,Integer::sum);
            }
            var names=new StringJoiner(", ");
            cost.forEach((key,n)->names.add(key+" ×"+n));
            Component info=Component.literal(names.toString());
            if(recipe instanceof ProcessOrder p)
                info=tr("process.tip",new ItemStack(MTNO.item(p.rule.kind().key(p.tier))).getHoverName(),info);
            catalog.add(new Entry(icon,BigInteger.valueOf(icon.getCount()),-1,recipe.getId().toString(),info));
        }
        catalog.sort(Comparator.comparingInt((Entry e)->e.recipe.startsWith("mtno:grade/")?2:e.recipe.startsWith("mtno:")?0:1).thenComparing(Entry::recipe));
    }
    private void refresh(){
        if(!dirty)return;
        dirty=false;
        visible.clear();
        String text=query.trim().toLowerCase(Locale.ROOT);
        if(factory){
            if(selected!=null&&selectedRow()==null)select(null);
            for(int i=0;i<menu.board.rows().size();i++){
                var r=menu.board.rows().get(i);
                var icon=new ItemStack(r.item());
                if((!goalsOnly||r.goal()>0)&&matches(icon,text))
                    visible.add(new Entry(icon,BigInteger.valueOf(r.stock()),i,"",Component.empty()));
            }
        }else if(crafting){
            catalog();
            for(Entry e:catalog)if((e.index==-2?e.ingredients.getString().toLowerCase(Locale.ROOT).contains(text):matches(e.icon,text))||e.recipe.contains(text))visible.add(e);
        }else{
            for(int i=0;i<menu.rows.size();i++){
                Row r=menu.rows.get(i);
                if(matches(r.item(),text))visible.add(new Entry(r.item(),r.amount(),i,"",Component.empty()));
            }
            if(!itemsOnly)addFluids(text);
            var byName=Comparator.comparing(this::label,String.CASE_INSENSITIVE_ORDER);
            if(sort==0)visible.sort(byName);
            if(sort==1)visible.sort(Comparator.<Entry,Boolean>comparing(e->e.amount.signum()>=0)
                    .thenComparing(Entry::amount,Comparator.reverseOrder()).thenComparing(byName));
        }
        page=Math.min(page,pages()-1);
    }
    private boolean matches(ItemStack stack,String query){
        return query.isEmpty()||stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                ||String.valueOf(ForgeAccess.id(stack.getItem())).contains(query);
    }
    private int pages(){return Math.max(1,(visible.size()+perPage()-1)/perPage());}
    private Entry entry(double x,double y){
        if(x<7||x>=7+columns()*18||y<39||y>=111)return null;
        int i=page*perPage()+(int)((y-39)/18)*columns()+(int)((x-7)/18);
        return i<visible.size()?visible.get(i):null;
    }
    private void request(int action,int index,String recipe){
        send(new Action(menu.containerId,menu.revision,action,index,recipe));
    }
    private static boolean hit(double x,double y,int bx,int by,int w){
        return x>=bx&&x<bx+w&&y>=by&&y<by+16;
    }
    @Override public boolean mouseClicked(double mx,double my,int button){
        double x=mx-leftPos,y=my-topPos;
        if(desk()&&!tracking&&quantity.mouseClicked(mx,my,button)){
            search.setFocused(false);setFocused(quantity);return true;
        }
        quantity.setFocused(false);
        if(factory&&amount.isVisible()&&amount.mouseClicked(mx,my,button)){
            search.setFocused(false);setFocused(amount);return true;
        }
        amount.setFocused(false);
        if(search.mouseClicked(mx,my,button)){setFocused(search);return true;}
        search.setFocused(false);setFocused(null);
        if(hit(x,y,100,1,70)){switchFactory();return true;}
        if(factory&&hit(x,y,181,1,107)){
            switchFactory();crafting=true;menu.orderPage=true;return true;
        }
        if(factory){
            if(factoryClick(x,y,button))return true;
            return super.mouseClicked(mx,my,button);
        }
        if(desk()&&x>=176&&x<294&&y>=18&&y<214)return deskClick(x,y,button);
        if(x>=271&&x<289&&y>=191&&y<209)return super.mouseClicked(mx,my,button);
        if(hit(x,y,255,1,36)){wide=!wide;page=0;dirty=true;return true;}
        if(!crafting&&hit(x,y,174,1,39)){sort=(sort+1)%3;page=0;dirty=true;return true;}
        if(!crafting&&hit(x,y,215,1,38)){itemsOnly=!itemsOnly;page=0;dirty=true;return true;}
        if(!crafting&&!wide&&hit(x,y,182,174,105)){liquid=!liquid;liquidPage=0;return true;}
        if(!wide&&!liquid&&menu.hasBench()&&hit(x,y,182,19,105)){meters=!meters;return true;}
        if(!crafting&&!wide&&!liquid&&!bench()&&button==0){
            if(hit(x,y,182,119,105)){limits=!limits;return true;}
            if(limits)for(int i=0;i<4;i++){
                int top=meterTop(i);
                if(hit(x,y,221,top,16)||hit(x,y,271,top,16)){
                    int action=x<240?TerminalMenu.CAP_DOWN:TerminalMenu.CAP_UP;
                    request(action+(hasShiftDown()?2:0),i,"");
                    return true;
                }
            }
        }
        if(bench()&&x>=177&&y>=36&&y<149)return super.mouseClicked(mx,my,button);
        if(!wide&&liquid&&x>=178&&y>=18&&y<174){
            if(hit(x,y,182,150,24))liquidPage=Math.max(0,liquidPage-1);
            if(hit(x,y,263,150,24))liquidPage=Math.min(fluidPages()-1,liquidPage+1);
            return true;
        }
        if(hit(x,y,96,20,74)){
            crafting=x>=132;menu.orderPage=crafting;
            if(crafting){liquid=false;wide=false;}else if(tracking)watch(false);page=0;dirty=true;return true;
        }
        if(x>=7&&x<7+columns()*18&&y>=39&&y<111){
            refresh();
            Entry e=entry(x,y);
            if(!crafting&&e!=null&&e.index<0){
                if(button==0&&fillable(e.recipe))request(TerminalMenu.FILL_BUCKET,0,e.recipe);
                return true;
            }
            if(!menu.getCarried().isEmpty())request(TerminalMenu.DEPOSIT,0,"");
            else if(e!=null&&(button==0||button==1)){
                if(crafting){
                    if(wide){wide=false;dirty=true;page=0;}
                    tracking=false;menu.desk.view=null;
                    buckets=true;request(TerminalMenu.QUOTE,hasShiftDown()?-8:-1,e.recipe);
                }
                else request(button==1?(hasShiftDown()?TerminalMenu.UNIFY:TerminalMenu.ONE):TerminalMenu.STACK,e.index,"");
            }
            return true;
        }
        if(hit(x,y,7,113,34)){page=Math.max(0,page-1);return true;}
        if(hit(x,y,135,113,34)){page=Math.min(pages()-1,page+1);return true;}
        if(wide&&x>=175)return true;
        if(hit(x,y,182,155,50)){request(TerminalMenu.XP_IN,0,"");return true;}
        if(hit(x,y,235,155,52)){request(TerminalMenu.XP_OUT,0,"");return true;}

        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double scroll){
        if(desk()&&x-leftPos>=175){scrollDesk(scroll>0?-1:1);return true;}
        page=Math.max(0,Math.min(pages()-1,page+(scroll>0?-1:1)));return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(desk()&&!tracking&&quantity.isFocused()&&key!=256){
            if(key==257||key==335){estimate();quantity.setFocused(false);setFocused(null);}
            else quantity.keyPressed(key,scan,mods);
            return true;
        }
        if(factory&&amount.isFocused()&&key!=256){
            if(key==257||key==335){factoryAction(TerminalMenu.GOAL);amount.setFocused(false);setFocused(null);}
            else amount.keyPressed(key,scan,mods);
            return true;
        }
        if(search.isFocused()&&key!=256){
            if(key==257){search.setFocused(false);setFocused(null);}
            else search.keyPressed(key,scan,mods);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean charTyped(char c,int mods){
        if(desk()&&!tracking&&quantity.isFocused())return quantity.charTyped(c,mods);
        if(factory&&amount.isFocused())return amount.charTyped(c,mods);
        return search.isFocused()?search.charTyped(c,mods):super.charTyped(c,mods);
    }
    static String compact(BigInteger n){
        String digits=n.toString();
        int unit=(digits.length()-1)/3;
        if(unit==0)return digits;
        int head=digits.length()-3*unit;
        String suffix=unit<=10?" kMGTPEZYRQ".substring(unit,unit+1):"e"+3*unit;
        return digits.substring(0,head)+(head==1&&digits.charAt(1)!='0'?"."+digits.charAt(1):"")+suffix;
    }
    private void button(GuiGraphics g,int x,int y,int w,Component text,boolean active,int mx,int my){
        g.fill(x,y,x+w,y+16,hit(mx,my,x,y,w)?0xff397986:active?0xff186054:0xff2b465a);
        g.drawCenteredString(font,text,x+w/2,y+4,active?AQUA:WHITE);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        refresh();
        g.pose().pushPose();g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,294,214,0xff526f80);g.fill(1,1,293,213,0xff152534);
        g.fill(1,1,293,17,0xff24465e);g.fill(1,1,4,17,AQUA);
        if(menu.showGrid){wide=meters=liquid=menu.showGrid=false;page=0;dirty=true;refresh();}
        menu.hideBench=!bench();
        menu.hideUpgrade=factory||desk();
        quantity.setVisible(desk()&&!tracking);
        if(!wide||factory)g.fill(175,17,176,213,0xff41586d);
        for(var slot:menu.slots){
            if(!slot.isActive())continue;
            g.fill(slot.x-1,slot.y-1,slot.x+17,slot.y+17,0xff426075);
            g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0xff0d1a25);
        }
        for(int i=0;i<perPage();i++){
            int x=8+i%columns()*18,y=40+i/columns()*18;
            g.fill(x-1,y-1,x+16,y+16,0xff0e1b28);
            if(page*perPage()+i>=visible.size())continue;
            Entry row=visible.get(page*perPage()+i);
            if(factory){
                var f=menu.board.rows().get(row.index);
                if(row.icon.is(selected))g.fill(x-1,y-1,x+16,y+16,0xff28616b);
                if(f.goal()>0)g.fill(x-1,y-1,x+16,y+1,f.paused()?DIM:f.stock()>=f.goal()?AQUA:GOLD);
            }
            if(!factory&&(!crafting&&row.index<0||row.index==-2))fluidIcon(g,row,x,y);
            else{g.renderItem(row.icon,x,y);g.renderItemDecorations(font,row.icon,x,y,"");}
            g.pose().pushPose();g.pose().translate(x+16,y+10,250);g.pose().scale(.67f,.67f,1);
            String amount=row.index==-2?"1B":row.recipe.startsWith(IndustrialOrders.ITEM)?"A":row.amount.signum()<0?"∞":compact(row.amount);
            g.drawString(font,amount,-font.width(amount),0,WHITE,true);
            g.pose().popPose();
        }
        g.pose().popPose();
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        int x=mx-leftPos,y=my-topPos;
        BigInteger[] s=menu.stats;
        clipped(g,title,9,5,88,WHITE);
        button(g,100,1,70,tr(factory?"factory.back":"factory.title"),factory,x,y);
        var status=tr(s[0].signum()==0?"disconnected":s[0].intValue()>1?"conflict":s[1].signum()==0?"no_drive":"online");
        if(factory)button(g,181,1,107,tr("orderTab",s[2],s[3]),false,x,y);
        if(!factory){
            if(!crafting){
                button(g,174,1,39,tr("sort"+sort),sort!=2,x,y);
                button(g,215,1,38,tr(itemsOnly?"items":"mixed"),!itemsOnly,x,y);
            }
            if(crafting)clipped(g,tr("available",s[2],s[3]),174,5,80,s[2].signum()>0?AQUA:GOLD);
            button(g,255,1,36,tr(wide?"detail":"wide"),wide,x,y);
            if(wide)clipped(g,status,182,24,106,AQUA);
            button(g,96,20,35,tr("stock"),!crafting,x,y);button(g,133,20,36,tr("craft"),crafting,x,y);
        }
        button(g,7,113,34,Component.literal("<"),false,x,y);
        button(g,135,113,34,Component.literal(">"),false,x,y);
        g.drawCenteredString(font,(page+1)+" / "+pages(),88,117,DIM);
        if(factory){drawFactory(g,x,y);return;}
        if(desk()){drawDesk(g,x,y);return;}
        if(!menu.hasBench())g.drawCenteredString(font,"+",280,196,AQUA);
        if(visible.isEmpty())g.drawCenteredString(font,tr("empty"),88,69,DIM);
        if(wide){
            clipped(g,tr("wide.hint"),182,144,106,DIM);
            clipped(g,tr("wide.unit"),182,159,106,AQUA);
            if(net.minecraft.Util.getMillis()<expires)clipped(g,feedback(),182,194,87,GOLD);
            return;
        }
        button(g,182,174,105,tr("flux"),liquid,x,y);
        if(liquid){
            drawFluids(g,x,y);
            clipped(g,net.minecraft.Util.getMillis()<expires?feedback():status,182,198,87,GOLD);
            return;
        }
        if(menu.hasBench())button(g,182,19,105,tr(bench()?"meters":"bench"),bench(),x,y);
        if(bench()){
            clipped(g,status,182,41,105,AQUA);
            g.drawString(font,"→",244,79,AQUA,false);
            clipped(g,tr("bench.hint"),182,120,105,DIM);
        }else{
        for(int i=0;i<4;i++){
            int top=meterTop(i);
            if(limits){
                clipped(g,tr("meter."+i),182,top+4,38,ACCENTS[i]);
                button(g,221,top,16,Component.literal("−"),false,x,y);
                button(g,271,top,16,Component.literal("+"),false,x,y);
                g.drawCenteredString(font,s[13+i]+"%",254,top+4,WHITE);
                continue;
            }
            BigInteger used=s[4+i*2],cap=s[5+i*2];
            g.drawString(font,tr("meter."+i),182,top,ACCENTS[i],false);
            String label=compact(used)+"/"+compact(cap);
            g.drawString(font,label,287-font.width(label),top,WHITE,false);
            g.fill(182,top+12,287,top+15,0xff0b1620);
            if(cap.signum()>0)g.fill(182,top+12,182+used.multiply(BigInteger.valueOf(105)).divide(cap).intValue(),top+15,ACCENTS[i]);
        }
        button(g,182,119,105,tr(limits?"meters":"shared.limits"),limits,x,y);
        g.drawString(font,tr("liquid_xp",compact(s[12])),182,139,0xffb8ed77,false);
        }
        button(g,182,155,50,tr("xp_in"),false,x,y);button(g,235,155,52,tr("xp_out"),false,x,y);

        if(net.minecraft.Util.getMillis()<expires)clipped(g,feedback(),182,197,87,
                notice.equals("ordered")||notice.equals("placed")?AQUA:GOLD);
        else if(s[0].intValue()!=1||s[1].signum()==0)clipped(g,status,182,197,87,GOLD);
        else clipped(g,tr(crafting?"batch_hint":"store_hint"),182,197,87,DIM);
    }
    @Override public void render(GuiGraphics g,int x,int y,float delta){
        renderBackground(g);super.render(g,x,y,delta);
        renderTooltip(g,x,y);
        int mx=x-leftPos,my=y-topPos;
        if(desk()&&mx>=176&&my>=18){deskTip(g,x,y,mx,my);return;}
        boolean explain=!factory&&!details.isEmpty()&&net.minecraft.Util.getMillis()<expires;
        if(explain&&mx>=180&&mx<270&&my>=190&&my<=209){
            g.renderComponentTooltip(font,details,x,y);return;
        }
        if(!factory&&!menu.hasBench()&&mx>=271&&mx<289&&my>=191&&my<209){
            g.renderTooltip(font,tr("bench.slot"),x,y);return;
        }
        if(factory&&hit(mx,my,181,1,107)||!factory&&(hit(mx,my,133,20,36)||crafting&&hit(mx,my,174,1,80))){
            g.renderComponentTooltip(font,List.of(tr("order.help"),tr("order.connect"),tr("order.mode"),tr("order.jei")),x,y);return;
        }
        if(factory){factoryTip(g,x,y,mx,my);return;}
        Entry e=entry(mx,my);
        if(e!=null&&crafting&&e.index==-2){
            g.renderComponentTooltip(font,List.of(e.ingredients,tr("jobs.fluidTip"),tr("jobs.unitTip")),x,y);
        }else if(e!=null&&!crafting&&e.index<0){
            var fluid=ForgeAccess.fluid(new net.minecraft.resources.ResourceLocation(e.recipe));
            if(fluid==null)return;
            List<Component> lines=new ArrayList<>();
            lines.add(e.ingredients);
            lines.add(tr(fluid.getFluidType().getDensity()<0?"gas":"fluid"));
            lines.add(Component.literal((e.amount.signum()<0?"∞":e.amount.toString())+" mB"));
            lines.add(Component.literal(e.recipe));
            if(fillable(e.recipe))lines.add(tr("fill.tip"));
            g.renderComponentTooltip(font,lines,x,y);
        }else if(e!=null){
            List<Component> tips=new ArrayList<>(getTooltipFromContainerItem(e.icon));
            tips.add(crafting&&e.recipe.startsWith(IndustrialOrders.ITEM)?tr("jobs.autoTip"):tr(crafting?"craft.tip":"take.tip",e.amount));
            if(!crafting&&!e.icon.is(MaterialTags.canonical(e.icon)))tips.add(tr("unify.tip"));
            if(crafting)tips.addAll(font.split(e.ingredients,200).stream().map(line->{
                StringBuilder s=new StringBuilder();
                line.accept((index,style,code)->{s.appendCodePoint(code);return true;});
                return Component.literal(s.toString());
            }).toList());
            if(explain&&crafting&&e.recipe.equals(failedRecipe))tips.addAll(details);
            g.renderComponentTooltip(font,tips,x,y);
        }else if(!wide&&liquid){
            int i=7*liquidPage+(my-20)/18;
            if(mx>=181&&mx<=288&&my>=20&&my<146&&i<menu.fluids.size()){
                var row=menu.fluids.get(i);
                var f=ForgeAccess.fluid(row.id());
                if(f!=null)g.renderComponentTooltip(font,List.of(f.getFluidType().getDescription(),
                    tr(f.getFluidType().getDensity()<0?"gas":"fluid"),
                    Component.literal((fluidAmount(row).equals("∞")?"∞":row.amount().toString())+" mB"),
                    Component.literal(row.id().toString())),x,y);
            }
        }else if(!wide&&!bench()&&!crafting&&(hit(mx,my,182,119,105)||limits&&mx>=182&&mx<=287&&my>=meterTop(0)&&my<117)){
            g.renderComponentTooltip(font,List.of(tr("shared.scope"),tr("shared.steps"),tr("shared.keep")),x,y);
        }else if(!wide&&!bench()&&mx>=182&&mx<=287&&my>=(menu.hasBench()?37:21)&&my<117){
            int i=menu.hasBench()?(my-37)/20:(my-21)/24;
            g.renderComponentTooltip(font,List.of(Component.literal(menu.stats[4+i*2]+" "+UNITS[i]),
                    Component.literal("/ "+menu.stats[5+i*2]+" "+UNITS[i])),x,y);
        }
    }
}
