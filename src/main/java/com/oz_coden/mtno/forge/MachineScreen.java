package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import java.util.Locale;
import net.minecraft.world.item.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=MTNO.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final int GOLD=0xffffc465,WHITE=0xffeffaff, AQUA=0xff62efda, DIM=0xffabc2cf;
    private static final int[] INK={0xffacbac6,0xff75caff,0xffffbc6a,0xff9ef1c2};
    private static final int[] BACKGROUND={0xff253443,0xff153f5b,0xff553d27,0xff194c44};
    private record Control(int x,int y,int w,int h) {
        boolean hover(double mx,double my) { return mx>=x&&my>=y&&mx<x+w&&my<y+h; }
        int center(){return x+w/2;}
        void paint(GuiGraphics g,int color){g.fill(x,y,x+w,y+h,color);}
    }
    private static final Control MODE=new Control(8,90,80,17);
    private static final Control[] TUNE={
        new Control(92,90,76,17),new Control(92,125,76,17),
        new Control(236,176,15,16),new Control(270,176,15,16),
        new Control(236,197,15,16),new Control(270,197,15,16)
    };
    private static final Control METAL=new Control(8,125,80,17);
    private static final Control STOCK=new Control(8,109,160,14);
    private static final Control AUTO=new Control(184,22,102,17);
    private static final Control RESET=new Control(184,153,102,17);
    private static final Control[] CELLS={
            new Control(219,43,32,29),new Control(184,75,32,29),
            new Control(219,75,32,29),new Control(254,75,32,29),
            new Control(219,107,32,29),new Control(184,107,32,29)
    };
    @SubscribeEvent public static void setup(FMLClientSetupEvent event){
        event.enqueueWork(()->{
            MenuScreens.register(MTNO.MENU.get(),MachineScreen::new);
            MenuScreens.register(MTNO.RACK_MENU.get(),MachineScreen::new);
            MenuScreens.register(MTNO.DRIVE_MENU.get(),DriveScreen::new);
            MenuScreens.register(MTNO.TERMINAL_MENU.get(),TerminalScreen::new);
        });
    }
    private MachineScreen(MachineMenu menu,Inventory inv,Component title){
        super(menu,inv,title);
        imageHeight=230;
        if(menu.module)imageWidth=294;
    }
    private final net.minecraft.world.SimpleContainer sampleGrid=new net.minecraft.world.SimpleContainer(10);
    private ItemStack preview=ItemStack.EMPTY;
    private int sampleGrade=-1;
    private void updatePreview(Grade grade){
        if(!menu.grid()||menu.value(6)!=0){sampleGrade=-1;preview=ItemStack.EMPTY;return;}
        boolean changed=sampleGrade!=grade.code();
        for(int i=0;i<10;i++){
            ItemStack current=menu.getSlot(i).getItem();
            if(!ItemStack.matches(current,sampleGrid.getItem(i))){
                changed=true;sampleGrid.setItem(i,current.copy());
            }
        }
        if(!changed)return;
        sampleGrade=grade.code();
        var job=Assembly.plan(minecraft.level,sampleGrid,grade);
        preview=job==null?ItemStack.EMPTY:job.product();
    }
    private Kind rowKind(int row){return Rack.kindOf(menu.getSlot(4+row).getItem());}
    private int extra(int row,int field){return menu.rack(110+4*row+field);}
    private String capLabel(int cap){return switch(cap){case 0->"8k";case 1->"64k";case 2->"1,024k";default->"∞";};}
    private String flowName(Kind kind,int mode){
        if(kind==Kind.HEATER)return "BE → HU";
        return tr(kind==Kind.DISTILLER?mode==0?"distill":mode==1?"steam":"stop":mode==0?"split":"stop").getString();
    }
    private boolean switchable(){return !menu.module&&ProcessOrder.supports(menu.kind())&&menu.value(6)>=2||menu.kind().industrial()||menu.kind()==Kind.CUTTER||menu.kind()==Kind.ASSEMBLER;}
    private boolean hasPorts(){return menu.kind()!=Kind.HEATER&&(!menu.kind().source()||menu.kind().fueled());}
    private boolean auto(){return (menu.value(7)&ItemPorts.AUTO)!=0;}
    private static Component tr(String key,Object... args){return Component.translatable("gui.mtno."+key,args);}
    private static final Control[] RACK_KEYS={
            new Control(65,113,81,16),new Control(7,131,51,14),
            new Control(62,131,51,14),new Control(117,131,51,14)};
    private int rackButton(double x,double y,int mouse){
        if(mouse!=0&&mouse!=1)return -1;
        if(mouse==0&&y>=189&&y<207&&x>=222&&x<289)return x<241?93:x>=270?94:-1;
        if(mouse==0&&y>=209&&y<226&&x>=182&&x<289)return 95;
        int id=RackControls.hit(x,y,mouse==1||hasShiftDown());
        if(id>=0){
            int row=RackControls.lane(id);
            if(rowKind(row)==Kind.MELTER&&x>=94&&x<125&&extra(row,2)!=8)return 28+row;
            if(rowKind(row)==Kind.CENTRIFUGE&&x>=55&&x<92)return (mouse==1?32:28)+row;
            if(menu.growing(row)&&x<52)return -1;
            return id;
        }
        if(mouse==0)for(int i=0;i<4;i++)if(RACK_KEYS[i].hover(x,y))return Rack.ROUTE+i;
        return -1;
    }
    private ItemStack sample(int lane,int j){
        int count=menu.lane(lane,j*2+1);
        int id=menu.lane(lane,j*2)&65535;
        return count==0?ItemStack.EMPTY:new ItemStack(Item.byId(id),count);
    }
    private String rackNumber(int start){
        long n=0;
        for(int i=0;i<4;i++)n|=(long)(menu.rack(start+i)&65535)<<(16*i);
        return TerminalScreen.compact(java.math.BigInteger.valueOf(n));
    }
    // The plant is driven by server progress, so it freezes on a power cut.
    private void sprout(GuiGraphics g,int x,int y,int progress,int s){
        int height=1+Math.min(10,Math.max(0,progress/95));
        g.fill(x-7*s,y,x+7*s,y+2*s,0xff548490);
        g.fill(x-4*s,y,x+4*s,y+s,0xffa8e4dc);
        g.fill(x-s,y-height*s,x+s,y,0xff73cf69);
        for(int i=0;i<3;i++){
            if(height<3+i*3)break;
            int a=y-(3+i*3)*s,dir=(i==1?1:-1);
            int left=dir>0?x+s:x-5*s;
            g.fill(left,a-s,left+4*s,a+s,0xff4caf8d);
            g.fill(left+dir*s,a-2*s,left+(4+dir)*s,a,0xff86ec8f);
        }
        if(progress>840)g.fill(x-s,y-12*s,x+s,y-10*s,GOLD);
    }
    private int settings(int row){return menu.rack(126+6*row);}
    private float rate(int row,int field){
        int j=128+6*row+field*2;
        return Float.intBitsToFloat((menu.rack(j)&65535)|(menu.rack(j+1)<<16));
    }
    private String formatRate(double v){
        if(v>=10000)return TerminalScreen.compact(java.math.BigInteger.valueOf((long)v));
        return String.format(java.util.Locale.ROOT,v>0&&v<0.01?"%.2g":"%.2f",v);
    }
    private void drawFlow(GuiGraphics g,int x,int y){
        TAB.paint(g,0xff284557);
        g.drawCenteredString(font,tr("rack.flow").getString()+"  ›",235,5,WHITE);
        for(int i=0;i<4;i++){
            Kind k=rowKind(i);
            if(k==null)continue;
            int v=settings(i),top=20+i*32;
            key(g,new Control(182,top,40,15),x,y,(v&127)+"%",(v&127)<100);
            key(g,new Control(223,top,21,15),x,y,"×"+((v>>7)&15),false);
            key(g,new Control(245,top,21,15),x,y,"P"+((v>>11)&3),false);
            key(g,new Control(267,top,21,15),x,y,(v&8192)!=0?"+":"A",(v&8192)!=0);
            g.drawCenteredString(font,(k.source()?"+":"−")+formatRate(rate(i,1))+" BE/t",235,top+18,k.source()?AQUA:GOLD);
        }
        key(g,new Control(182,150,61,16),x,y,tr("rack.balance").getString(),false);
        key(g,new Control(244,150,44,16),x,y,"100%",false);
    }
    private void drawRack(GuiGraphics g,int x,int y){
        g.drawString(font,title,8,5,WHITE,false);
        Component state=tr("state."+menu.value(4));
        g.drawString(font,state,168-font.width(state),5,menu.rack(5)==1?0xffffbd6a:AQUA,false);
        if(menu.flow())drawFlow(g,x,y);else drawPorts(g,x,y);
        for(int i=0;i<4;i++){
            int top=21+22*i;
            boolean hover=x>=29&&x<169&&y>=top&&y<top+20;
            boolean routed=menu.rack(0)==menu.offset()+i+1;
            g.fill(menu.growing(i)?51:29,top,169,top+20,hover?0xff345a6b:routed?0xff195449:0xff20384a);
            if(menu.offset()+i>=menu.capacity()){
                g.fill(7,top,169,top+20,0xff14222e);
                g.drawCenteredString(font,"—",99,top+6,DIM);continue;
            }
            if(!menu.getSlot(4+i).hasItem()){
                g.drawCenteredString(font,tr("module.empty"),99,top+6,DIM);
                continue;
            }
            Kind process=rowKind(i);
            if(process!=null&&process.source()){
                g.drawString(font,"+"+formatRate(rate(i,1))+" BE/t",34,top+6,AQUA,false);
                g.drawString(font,""+(menu.offset()+i+1),154,top+6,DIM,false);
                continue;
            }
            if(process==Kind.CENTRIFUGE){
                g.fill(55,top+2,92,top+18,0xff305670);
                String text=tr("residue."+extra(i,0)).getString();
                g.drawCenteredString(font,font.plainSubstrByWidth(text,36),73,top+6,extra(i,1)!=0?GOLD:AQUA);
            }
            if(process!=null&&(process.fluidProcess()||process==Kind.HEATER)){
                g.drawString(font,flowName(process,extra(i,2)>>2),33,top+6,AQUA,false);
                if(process!=Kind.HEATER)g.drawString(font,capLabel(extra(i,2)&3),129,top+6,GOLD,false);
            }else if(extra(i,2)==8)g.drawString(font,tr("forge.2"),34,top+6,AQUA,false);
            if(menu.growing(i)){
                sprout(g,69,top+16,menu.lane(i,8),1);
                if(!menu.getSlot(60+i).hasItem())g.drawCenteredString(font,"+",41,top+6,AQUA);
            }
            for(int j=0;j<4;j++){
                ItemStack item=sample(i,j);
                if(item.isEmpty())continue;
                int left=j==3?130:33+j*19;
                g.renderItem(item,left,top+2);
                g.renderItemDecorations(font,item,left,top+2);
            }
            g.drawCenteredString(font,menu.lane(i,9)==1?menu.lane(i,8)/10+"%":extra(i,2)==9?"mB":"→",108,top+5,AQUA);
            g.fill(93,top+15,124,top+17,0xff10232f);
            g.fill(93,top+15,93+menu.lane(i,8)*31/1000,top+17,AQUA);
            int options=menu.rack(54+i);
            g.drawString(font,(options&1)!=0?"Ⅱ":""+(menu.offset()+i+1),154,top+6,(options&1)!=0?GOLD:routed?AQUA:DIM,false);
        }
        String[] labels={"route."+menu.rack(0),menu.rack(1)==1?"run":"pause","take","cancel"};
        for(int i=0;i<4;i++){
            var box=RACK_KEYS[i];
            box.paint(g,box.hover(x,y)?0xff367589:i==3?0xff59373e:0xff25455b);
            g.drawCenteredString(font,(i==0&&menu.rack(0)>4&&menu.rack(0)<17?Component.literal("→ #"+menu.rack(0)):tr("module."+(i==0&&menu.rack(0)==17?"route.5":labels[i]))),box.center(),box.y+3,i==3?0xffffb4a7:WHITE);
        }
        key(g,new Control(222,189,18,17),x,y,"<",false);
        key(g,new Control(270,189,18,17),x,y,">",false);
        g.drawCenteredString(font,(menu.offset()/4+1)+"/"+((menu.capacity()+3)/4),255,194,WHITE);
        key(g,new Control(182,209,106,16),x,y,tr("rack.flow").getString(),menu.flow());
        g.drawCenteredString(font,rackNumber(46)+" / "+rackNumber(50)+" SU",235,175,DIM);
    }
    private void rackTip(GuiGraphics g,int x,int y,int id){
        if(id>=Rack.ROUTE&&id<=Rack.CANCEL){
            String[] tips={"port","stop","withdraw","abort"};
            g.renderTooltip(font,tr("module."+tips[id-Rack.ROUTE]),x,y);
        }else if(RackControls.lane(id)>=0){
            int i=RackControls.lane(id);
            var tips=new java.util.ArrayList<Component>();
            for(int j=0;j<4;j++){
                var item=sample(i,j);
                if(!item.isEmpty()){
                    boolean visible=(menu.rack(127+6*i)&(1<<j))!=0;
                    tips.add(tr(!visible?"rack.local":j==3?"rack.out":"rack.in").copy().append(" ")
                            .append(item.getHoverName()).append(" ×"+item.getCount()+"  "+formatRate(rate(i,0)*item.getCount())+"/s"));
                }
            }
            Kind k=rowKind(i);
            if(k!=null&&(k.fluidProcess()||k==Kind.HEATER)){
                tips.add(tr("aux"));tips.add(tr("state."+extra(i,3)));
                if(k.fluidProcess())tips.add(tr("stock_cap").copy().append("  ◀ ▶  "+capLabel(extra(i,2)&3)+" mB"));
            }
            if(k==Kind.CENTRIFUGE)tips.add(tr("side_help"));
            if(k==Kind.MELTER)tips.add(tr(extra(i,2)==8?"forge.2":"hu_tip"));
            if(k!=null&&k.source())tips.add(Component.literal("+"+formatRate(rate(i,1))+" BE/t"));
            else if(menu.growing(i))tips.add(tr((menu.rack(54+i)&4)!=0?"module.locked":"grow.tip"));
            else tips.add(tr(menu.lane(i,9)==1||(menu.rack(54+i)&4)!=0?"module.locked":"module.recipe"));
            g.renderComponentTooltip(font,tips,x,y);
        }else if(x-leftPos<=174&&y-topPos<18&&y>=topPos){
            int xp=(menu.value(9)&65535)|(menu.value(10)<<16);
            g.renderTooltip(font,tr("module.stats",menu.value(2),menu.value(3),xp),x,y);
        }
    }
    private int button(double x,double y,int mouse){
        if(mouse==0&&hasShiftDown()&&MODE.hover(x,y)&&(menu.kind().fluidProcess()||menu.kind()==Kind.HEATER))return StockLink.ORDER_ONLY;
        if(mouse==0&&menu.quoted()&&STOCK.hover(x,y))return 38;
        if(menu.kind()==Kind.CENTRIFUGE&&MODE.hover(x,y))return mouse==1?29:28;
        if(menu.kind().fluidProcess()){
            if(MODE.hover(x,y))return 0;
            if(TUNE[0].hover(x,y))return 30;
            if(x>=178&&y<172)return -1;
        }
        if(mouse==0&&menu.kind().industrial()){
            if(MODE.hover(x,y))return 0;
            if(menu.kind()==Kind.MELTER){
                if(TUNE[0].hover(x,y))return 30;
                if(menu.value(5)==2&&METAL.hover(x,y))return 31;

            }
        }
        if(!hasPorts()||mouse<0||mouse>1)return -1;
        if(menu.module){int id=rackButton(x,y,mouse);if(id>=0)return id;}
        if(x>=178&&y<172){
            if(menu.flow()){
                if(TAB.hover(x,y))return Rack.SWITCH;
                if(y>=150&&y<167&&x>=182&&x<288)return x<244?116:117;
                for(int i=0;i<4;i++)if(y>=20+i*32&&y<36+i*32&&x>=182&&x<288&&rowKind(i)!=null)
                    return 96+i+4*(x<223?(mouse==1||hasShiftDown()?0:1):x<245?2:x<267?3:4);
                return -1;
            }
            if(menu.kind().fueled()&&menu.kind().slots()==0)return panelButton(x,y,mouse);
            if(TAB.hover(x,y))return mouse==0?Rack.SWITCH:-1;
            if(menu.page()>0)return panelButton(x,y,mouse);
        }
        if(mouse==0){

            if(!menu.module&&!menu.kind().source()&&menu.kind()!=Kind.HEATER)for(int i=0;i<TUNE.length;i++)
                if((i>0||menu.grid()&&menu.value(6)==0)&&TUNE[i].hover(x,y))return 32+i;
            if(switchable()&&MODE.hover(x,y))return 0;
            if(AUTO.hover(x,y))return ItemPorts.TOGGLE;
            if(RESET.hover(x,y))return ItemPorts.RESET;
        }
        for(int i=0;i<CELLS.length;i++){
            if(CELLS[i].hover(x,y))
                return (mouse==1||hasShiftDown()?ItemPorts.PREVIOUS:ItemPorts.NEXT)+i;
        }
        return -1;
    }
    @Override public boolean mouseClicked(double x,double y,int mouse){
        int id=button(x-leftPos,y-topPos,mouse);
        if(id>=Rack.END&&id<93)return true;
        if(id>=0){
            if((id!=0||menu.value(6)!=1)&&minecraft.gameMode!=null)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            return true;
        }
        return super.mouseClicked(x,y,mouse);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,imageWidth,imageHeight,0xff526f80);
        g.fill(1,1,imageWidth-1,imageHeight-1,0xff152534);
        g.fill(1,1,imageWidth-1,18,0xff24465e);
        g.fill(1,1,4,18,0xff52e7db);
        g.fill(5,146,171,imageHeight-5,0xff263f50);
        for(Slot s:menu.slots)if(s.isActive()){
            g.fill(s.x-1,s.y-1,s.x+17,s.y+17,menu.module&&s.index>=60?0xff59b988:0xff426075);
            g.fill(s.x,s.y,s.x+16,s.y+16,0xff0d1a25);
        }
        if(menu.module)g.fill(176,1,177,imageHeight-1,0xff41586d);
        else if(hasPorts()){
            g.fill(75,55,132,60,0xff091722);
            g.fill(75,55,75+menu.value(1)*57/1000,60,0xff4de6ce);
            g.fill(176,1,177,229,0xff41586d);
        }
        if(!menu.module&&!menu.kind().source()&&menu.kind()!=Kind.HEATER)for(int i=0;i<TUNE.length;i++){
            if(i==0&&menu.kind()!=Kind.MELTER&&(!menu.grid()||menu.value(6)!=0))continue;
            Control box=TUNE[i];
            box.paint(g,box.hover(mx-leftPos,my-topPos)?0xff31748a:i==0?0xff186557:0xff284557);
        }
        if(switchable())MODE.paint(g,menu.value(6)==1?0xff253949:
                MODE.hover(mx-leftPos,my-topPos)?0xff267d81:0xff19545c);
        g.pose().popPose();
    }
    private static final Control TAB=new Control(180,2,110,15);
    private static final Control[] LINK={
        new Control(182,20,106,23),new Control(182,46,106,15),new Control(182,63,106,15),
        new Control(182,80,16,17),new Control(272,80,16,17),new Control(182,99,16,17),
        new Control(272,99,16,17),new Control(182,118,106,15),new Control(182,153,106,15)};
    private boolean buffers(){return menu.module&&menu.page()==3;}
    private Control limitKey(int row,int key){
        int top=20+row*38;
        return switch(key){
            case 0 -> new Control(193,top,37,15);
            case 1 -> new Control(182,top+18,17,15);
            case 2 -> new Control(201,top+18,17,15);
            default -> new Control(220,top+18,68,15);
        };
    }
    private String units(long n){
        return n<10000?Long.toString(n):TerminalScreen.compact(java.math.BigInteger.valueOf(n));
    }
    private void drawBuffers(GuiGraphics g,int x,int y){
        for(int i=0;i<4;i++){
            int top=20+i*38,base=58+13*i,flags=menu.rack(base);
            long cap=menu.rackLong(base+1),used=menu.rackLong(base+5);
            boolean wait=(flags&8)!=0,spill=(flags&4)!=0;
            g.drawString(font,""+(menu.offset()+i+1),181,top+4,wait?GOLD:AQUA,false);
            key(g,limitKey(i,0),x,y,tr("limit."+(flags&3)).getString(),(flags&3)==0);
            key(g,limitKey(i,1),x,y,"–",false);
            key(g,limitKey(i,2),x,y,"+",false);
            key(g,limitKey(i,3),x,y,tr(flags>=32?"limit.route"+(flags>>4):spill?"limit.send":"limit.hold").getString(),spill);
            String text=units(used)+"/"+((flags&3)==2?"∞":units(cap));
            if(font.width(text)>57)text=(flags&3)==2?"∞":units(cap)+" SU";
            g.drawCenteredString(font,text,260,top+3,wait?GOLD:WHITE);
            g.fill(232,top+13,288,top+15,0xff0c1d28);
            if(cap>0)g.fill(232,top+13,232+(int)Math.min(56,56.0*used/cap),top+15,wait?GOLD:AQUA);
        }
    }
    private void bufferTip(GuiGraphics g,int x,int y,int id){
        int row=(id-Rack.BUFFER)%4,action=(id-Rack.BUFFER)/4,base=58+13*row;
        int flags=menu.rack(base);
        var lines=new java.util.ArrayList<Component>();
        var out=sample(row,3);
        if(!out.isEmpty())lines.add(out.getHoverName());
        lines.add(tr("limit.amount",menu.rackLong(base+5),(flags&3)==2?"∞":Long.toString(menu.rackLong(base+1))));
        lines.add(tr("limit.pending",menu.rackLong(base+9)));
        if((flags&8)!=0)lines.add(tr("limit.wait"));
        lines.add(tr(action==0?"limit.mode":action==3?"limit.spill":"limit.adjust"));
        g.renderComponentTooltip(font,lines,x,y);
    }
    net.minecraft.client.renderer.Rect2i sampleArea(int row){
        Control box=row<0?LINK[0]:new Control(RackControls.X,RackControls.top(row),RackControls.WIDTH,RackControls.HEIGHT);
        return new net.minecraft.client.renderer.Rect2i(leftPos+box.x,topPos+box.y,box.w,box.h);
    }
    private boolean cards(){return menu.module&&menu.page()==1;}
    private Control cardKey(int row,int id){
        int top=22+row*38;
        return switch(id){
            case 0 -> new Control(241,top,46,17);
            case 1 -> new Control(183,top+19,58,15);
            default -> new Control(243,top+19,44,15);
        };
    }
    private int panelButton(double x,double y,int mouse){
        if(buffers()){
            for(int i=0;i<4;i++){
                int top=20+i*38;
                if(mouse==0&&x>=231&&x<289&&y>=top&&y<top+16)return Rack.END+i;
                for(int j=0;j<4;j++)if(limitKey(i,j).hover(x,y)){
                    boolean fine=(mouse==1||hasShiftDown())&&(j==1||j==2);
                    return mouse==0||fine?Rack.BUFFER+4*(fine?j+3:j)+i:-1;
                }
            }
            return -1;
        }
        if(cards()){
            if(mouse==0)for(int i=0;i<4;i++)for(int j=0;j<3;j++)if(cardKey(i,j).hover(x,y))return Rack.RUN+4*j+i;
        }else for(int i=0;i<LINK.length;i++)if(LINK[i].hover(x,y)){
            boolean reverse=mouse==1||hasShiftDown();
            if(menu.kind().fueled()&&(i==3||i==4||i==0&&!menu.kind().burn()||i==1&&reverse))return -1;
            if(menu.kind()==Kind.GROWER&&(i==5||i==6))return -1;
            if(menu.link(0)==StockLink.ORDERS&&i==0)return -1;
            if(menu.link(0)>=5&&i>=3&&i<=7)return -1;
            if(i==1&&ProcessOrder.supports(menu.kind())&&mouse==0&&hasShiftDown())return StockLink.ORDER_ONLY;
            if(i==0)return reverse?StockLink.PREV:StockLink.NEXT;
            if(i==1&&reverse)return StockLink.MANAGE;
            if(i==7)return reverse?StockLink.STEP_BACK:StockLink.STEP;
            return mouse!=0?-1:i==8?StockLink.CANCEL:StockLink.PREV+i;
        }
        return -1;
    }
    private void key(GuiGraphics g,Control box,int x,int y,String label,boolean on){
        box.paint(g,box.hover(x,y)?0xff367589:on?0xff17574f:0xff284557);
        g.drawCenteredString(font,label,box.center(),box.y+(box.h-8)/2,on?AQUA:WHITE);
    }
    private void drawCards(GuiGraphics g,int x,int y){
        for(int i=0;i<4;i++){
            int bits=menu.rack(54+i);
            g.drawString(font,""+(menu.offset()+i+1),183,27+i*38,(bits&1)==0?AQUA:GOLD,false);
            for(int j=0;j<2;j++){
                int left=198+21*j,top=23+i*38;
                if(!menu.getSlot(52+i*2+j).hasItem())
                    g.drawCenteredString(font,font.plainSubstrByWidth(tr(j==0?"speed":"eco").getString(),10),left+8,top+4,j==0?GOLD:AQUA);
            }
            key(g,cardKey(i,0),x,y,tr((bits&1)!=0?"module.run":"module.pause").getString(),(bits&1)!=0);
            key(g,cardKey(i,1),x,y,tr((bits&2)!=0?"fixed":"dynamic").getString()+" "+(bits>>3), (bits&2)==0);
            key(g,cardKey(i,2),x,y,tr((bits&4)!=0?"pinned":"free").getString(),(bits&4)!=0);
        }
    }
    private void drawLink(GuiGraphics g,int x,int y){
        LINK[0].paint(g,LINK[0].hover(x,y)?0xff367589:0xff0d1a25);
        for(int j=0;j<4;j++){
            int n=menu.link(13+j*2);
            if(n==0)continue;
            var stack=new ItemStack(Item.byId(menu.link(12+j*2)&65535),n);
            int left=j==3?266:186+j*19;
            g.renderItem(stack,left,23);g.renderItemDecorations(font,stack,left,23);
        }
        if(menu.kind().fueled()){
            String unit=switch(menu.kind()){case THERMAL->"HU";case HYDRO->"Water · mB";case XP->"XP · mB";default->"BE";};
            g.drawCenteredString(font,menu.kind().burn()?"→ BE":unit+" → BE",menu.kind().burn()?248:235,27,AQUA);
        }else if(menu.link(0)==StockLink.ORDERS)g.drawCenteredString(font,tr("order.source"),235,27,AQUA);
        else g.drawCenteredString(font,menu.module?"#"+(menu.link(20)+1):"→",254,27,AQUA);
        key(g,LINK[1],x,y,tr(menu.kind().fueled()&&menu.link(0)>0?(menu.link(0)==2?"plant.supply":"plant.store"):"bulk.mode."+menu.link(0)).getString(),menu.link(0)>0);
        key(g,LINK[2],x,y,tr("bulk.gate."+menu.link(2)).getString(),menu.link(2)>0);
        if(menu.link(0)==StockLink.ORDERS){
            g.drawCenteredString(font,tr("order.only"),235,87,AQUA);
            g.drawCenteredString(font,tr("order.blocked"),235,105,DIM);
        }else if(menu.link(0)==5){
            g.drawCenteredString(font,tr("factory.owner"),235,87,AQUA);
            g.drawCenteredString(font,tr("factory.open"),235,105,DIM);
        }else for(int i=0;i<2;i++){
            if(i==0&&menu.kind().fueled()){
                if(!menu.kind().burn())g.drawCenteredString(font,tr("plant.fixed"),235,85,DIM);
                else{
                    var stack=new ItemStack(Item.byId(menu.link(12)&65535));
                    g.drawCenteredString(font,font.plainSubstrByWidth(stack.getHoverName().getString(),102),235,85,AQUA);
                }
                continue;
            }
            if(i==1&&menu.kind()==Kind.GROWER){
                g.drawCenteredString(font,tr("jei.core"),235,104,AQUA);
                continue;
            }
            key(g,LINK[3+i*2],x,y,"–",false);key(g,LINK[4+i*2],x,y,"+",false);
            long amount=menu.number(4+i*4);
            String val=i==0&&amount==0?"∞":TerminalScreen.compact(java.math.BigInteger.valueOf(amount));
            g.drawCenteredString(font,tr(i==0?"bulk.goal":"bulk.keep",val),235,85+19*i,WHITE);
        }
        if(menu.link(0)<5)key(g,LINK[7],x,y,tr("bulk.step","10^"+menu.link(3)).getString(),false);
        g.drawCenteredString(font,tr("bulk.state."+menu.link(1)),235,138,menu.link(1)==8?AQUA:GOLD);
        key(g,LINK[8],x,y,tr(menu.link(21)==0?"bulk.off":"bulk.abort").getString(),false);
    }
    private Component panelHint(int id){
        if(id==Rack.SWITCH)return tr("tab.tip");
        if(menu.kind().fueled()){
            if(id<=StockLink.PREV&&menu.kind()==Kind.FIRE)return tr("lava");
            if(id==StockLink.MODE)return tr("plant.tip");
            if(id==StockLink.KEEP_LESS||id==StockLink.KEEP_MORE)return tr("plant.keep",menu.number(8));
        }
        if(ProcessOrder.supports(menu.kind())&&(id==StockLink.MODE||id==StockLink.ORDER_ONLY||id==StockLink.MANAGE))
            return tr("order.shortcut");
        if(id==StockLink.MANAGE)return tr("bulk.mode.tip");
        if(id<StockLink.NEXT)return tr("card.tip."+((id-Rack.RUN)/4));
        if(id<=StockLink.PREV&&menu.kind()==Kind.GROWER)return tr("grow.fixed");
        if(id<=StockLink.PREV)return tr(menu.module?"bulk.row.tip":"bulk.recipe.tip");
        if(id==StockLink.MODE)return tr("bulk.mode.tip");
        if(id==StockLink.SIGNAL)return tr("bulk.gate.tip");
        if(id<=StockLink.MORE)return tr("bulk.goal.tip",menu.number(4));
        if(id<=StockLink.KEEP_MORE)return tr("bulk.keep.tip",menu.number(8));
        if(id<=StockLink.STEP_BACK)return tr("bulk.step.tip");
        return tr("bulk.abort.tip");
    }
    private void drawPorts(GuiGraphics g,int x,int y){
        TAB.paint(g,TAB.hover(x,y)?0xff367589:0xff284557);
        if(menu.kind().fueled()&&menu.kind().slots()==0){
            g.drawCenteredString(font,tr("link"),235,5,WHITE);
            drawLink(g,x,y);return;
        }
        String key=menu.page()==0?"ports":cards()?"cards":buffers()?"limit.title":"link";
        g.drawCenteredString(font,tr(key).getString()+"  ›",235,5,WHITE);
        if(buffers()){drawBuffers(g,x,y);return;}
        if(cards()){drawCards(g,x,y);return;}
        if(menu.page()!=0){drawLink(g,x,y);return;}
        AUTO.paint(g,auto()?0xff186557:0xff334658);
        if(AUTO.hover(x,y))AUTO.paint(g,0x33ffffff);
        g.drawCenteredString(font,tr(auto()?"auto.on":"auto.off"),AUTO.center(),26,auto()?AQUA:WHITE);
        boolean output=false;
        for(int i=0;i<CELLS.length;i++){
            Control box=CELLS[i];
            int mode=ItemPorts.mode(menu.value(7),ItemPorts.FACES[i]);
            output|=(mode&ItemPorts.OUTPUT)!=0;
            box.paint(g,BACKGROUND[mode]);
            g.fill(box.x,box.y,box.x+box.w,box.y+1,INK[mode]);
            if(box.hover(x,y))box.paint(g,0x44ffffff);
            g.drawCenteredString(font,tr("face."+i),box.center(),box.y+4,WHITE);
            g.drawCenteredString(font,tr("port."+mode),box.center(),box.y+16,INK[mode]);
        }
        boolean missing=auto()&&!output;
        g.drawCenteredString(font,tr(missing?"no_output":"controls"),235,140,missing?INK[2]:DIM);
        RESET.paint(g,RESET.hover(x,y)?0xff456378:0xff263f50);
        g.drawCenteredString(font,tr("reset"),RESET.center(),157,DIM);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        if(menu.module){drawRack(g,mx-leftPos,my-topPos);return;}
        g.drawString(font,font.plainSubstrByWidth(title.getString(),119),9,5,WHITE,false);
        Grade grade=Grade.of(menu.value(11));
        String badge=(hasPorts()||menu.kind()==Kind.HEATER?"T"+grade.tier()+"  ":"")+"C"+grade.compression();
        g.drawString(font,badge,168-font.width(badge),5,AQUA,false);
        int state=menu.value(4);
        g.drawString(font,tr("state."+state),hasPorts()?75:10,hasPorts()?71:27,state==2||state==3?0xfff4b568:AQUA,false);
        if(menu.kind()==Kind.HEATER){
            g.drawString(font,tr("hu_tip"),10,42,DIM,false);
            g.drawString(font,"10 BE  →  8 HU",10,57,GOLD,false);
            g.drawString(font,(2L*com.oz_coden.mtno.Tuning.quarters(grade.tier())*grade.copies())+" HU/t max",10,71,AQUA,false);
            g.drawCenteredString(font,tr(menu.link(0)==StockLink.ORDERS?"jobs.only":menu.value(5)==0?"heater_on":"heater_off"),MODE.center(),94,WHITE);
        }else if(menu.kind().fueled()){
            if(menu.kind().tank())g.drawString(font,menu.value(9)+" mB",10,19,AQUA,false);
            if(menu.kind()==Kind.THERMAL)g.drawString(font,tr("plant.heat"),10,19,AQUA,false);
            drawPorts(g,mx-leftPos,my-topPos);
            g.drawCenteredString(font,menu.value(1)/10+"%",103,42,WHITE);
            g.drawString(font,Power.rating(menu.kind(),grade)+" BE/t max",10,92,AQUA,false);
        }else if(menu.kind()==Kind.SOLAR||menu.kind()==Kind.WIND){
            g.drawString(font,"T"+grade.tier()+"   "+Power.rating(menu.kind(),grade)+" BE/t max",10,45,WHITE,false);
            g.drawString(font,menu.value(1)/10+"%",10,65,AQUA,false);
        }else if(hasPorts()){
            g.drawCenteredString(font,menu.value(1)/10+"%",103,42,WHITE);
            if(menu.kind().fluidProcess()){
                int mode=menu.value(5);
                key(g,MODE,mx-leftPos,my-topPos,menu.link(0)==StockLink.ORDERS?tr("jobs.only").getString():flowName(menu.kind(),mode),true);
                key(g,TUNE[0],mx-leftPos,my-topPos,capLabel(menu.value(9))+" mB",false);
                g.drawCenteredString(font,tr("flux"),235,5,WHITE);
                String[] formula=menu.kind()==Kind.DISTILLER?
                    new String[]{"1,000 mB H₂O","+ 640 HU",mode==1?"→ 1,000 mB Steam":"→ 1,000 mB H₂O*"}:
                    new String[]{"1,000 mB H₂O*","→ 1,000 mB H₂","+ 500 mB O₂"};
                for(int i=0;i<3;i++)g.drawString(font,formula[i],183,24+16*i,i==0?WHITE:AQUA,false);
                g.drawString(font,"* "+tr("distill").getString(),183,80,DIM,false);
                g.drawString(font,tr("stock_cap"),183,102,WHITE,false);
                g.drawString(font,capLabel(menu.value(9))+" mB",183,116,GOLD,false);
                g.drawString(font,font.plainSubstrByWidth(tr("aux").getString(),104),183,143,DIM,false);
            }else drawPorts(g,mx-leftPos,my-topPos);
            if(menu.kind()==Kind.CENTRIFUGE){
                key(g,MODE,mx-leftPos,my-topPos,tr("residue."+menu.value(9)).getString(),true);
                if(menu.value(10)!=0)g.renderItem(new ItemStack(Item.byId(menu.value(10)&65535)),142,25);
            }
            if(menu.kind()==Kind.WASHER)g.drawString(font,"250 mB H₂O",10,94,AQUA,false);
            if(menu.kind()==Kind.REACTOR)g.drawString(font,"50 O₂ / 100 H₂",10,94,AQUA,false);
            if(menu.kind()==Kind.GROWER){
                var core=menu.getSlot(0).getItem();
                var recipe=Growth.rule(core);
                if(recipe!=null){
                    sprout(g,48,65,menu.value(1),2);
                    g.renderItem(recipe.product(),144,26);
                    g.drawString(font,tr("grow.rate",Growth.ticks(core)),10,93,AQUA,false);
                }else g.drawString(font,tr("grow.insert"),10,93,AQUA,false);
            }
            updatePreview(grade);
            if(menu.grid()&&menu.value(6)==0){
                if(!preview.isEmpty()){
                    g.renderItem(preview,144,26);
                    g.renderItemDecorations(font,preview,144,26);
                    g.drawString(font,tr("preview"),75,28,DIM,false);
                }
                g.drawCenteredString(font,tr("start"),TUNE[0].center(),94,preview.isEmpty()?DIM:AQUA);
            }
            int opt=menu.value(13);
            g.drawCenteredString(font,tr(opt>=16?"fixed":"dynamic").getString()+" "+menu.value(12)+"/"+(opt&15),130,129,AQUA);
            for(int i=0;i<2;i++){
                int y=180+i*21;
                g.drawString(font,tr(i==0?"speed":"eco"),203,y,i==0?0xffffcc70:AQUA,false);
                g.drawCenteredString(font,"–",243,y,DIM);
                g.drawCenteredString(font,""+(i==0?opt&15:menu.value(14)),260,y,WHITE);
                g.drawCenteredString(font,"+",277,y,DIM);
            }
            int batch=menu.link(0)==1||menu.link(0)==5?(menu.link(22)&65535)|(menu.link(23)<<16):menu.value(15);
            if(preview.isEmpty()&&batch>1)g.drawCenteredString(font,"×"+batch,103,30,AQUA);
        }else g.drawString(font,"T"+grade.tier()+"   "+Power.rating(menu.kind(),grade)+" BE/t",10,45,WHITE,false);
        if(menu.quoted()){
            boolean enough=menu.stockCount()>=grade.copies();
            STOCK.paint(g,STOCK.hover(mx-leftPos,my-topPos)?0xff31687b:enough?0xff175b4e:0xff50363c);
            g.drawCenteredString(font,tr("kit_stock",menu.stockCount(),grade.copies()),88,112,enough?AQUA:WHITE);
        }else g.drawString(font,compact(menu.value(2))+" / "+compact(menu.value(3))+" BE/t",9,112,DIM,false);
        if(menu.kind()==Kind.MELTER){
            int meta=menu.value(10),form=meta&7,chosen=(meta>>3)&31,tank=meta>>8;
            String source=tank==0?"":tr("metal."+Foundry.METALS[tank-1].id).getString()+" ";
            g.drawString(font,source+menu.value(9)+" mB",9,20,GOLD,false);
            if(menu.link(0)==1||menu.link(0)==5){
                g.drawCenteredString(font,tr("link"),MODE.center(),94,AQUA);
                g.drawCenteredString(font,"→",TUNE[0].center(),94,WHITE);
            }else{
            g.drawCenteredString(font,tr("forge."+menu.value(5)),MODE.center(),94,WHITE);
            g.drawCenteredString(font,tr("form."+form),TUNE[0].center(),94,WHITE);
            if(menu.value(5)==2){
                METAL.paint(g,METAL.hover(mx-leftPos,my-topPos)?0xff31748a:0xff25455b);
                String selected=chosen==0?"—":tr("metal."+Foundry.METALS[chosen-1].id).getString();
                g.drawCenteredString(font,font.plainSubstrByWidth("↓ "+selected,78),METAL.center(),129,WHITE);
            }else g.drawString(font,font.plainSubstrByWidth(tr(form==4?"fluid_out":"hu_tip").getString(),80),9,129,DIM,false);
            }
        }else if(switchable()&&menu.kind()!=Kind.HEATER)g.drawCenteredString(font,tr(menu.value(6)>=2?"order."+menu.value(6):menu.kind().id+"."+menu.value(5)),
                MODE.center(),94,menu.value(6)==1?DIM:WHITE);
        if(menu.kind()==Kind.SMELTER){
            int balance=(menu.value(9)&65535)|(menu.value(10)<<16);
            g.drawString(font,"XP "+balance+" mB",9,94,0xffc9ef70,false);
        }
        if(menu.kind()!=Kind.MELTER)g.drawString(font,playerInventoryTitle,8,130,DIM,false);
    }
    private String compact(int amount){return amount>=32767?"32k+":Integer.toString(amount);}
    private Component hint(int id){
        if(id==28||id==29)return tr("side_help");
        if((menu.kind().fluidProcess()||menu.kind()==Kind.HEATER)&&(id==0||id==StockLink.ORDER_ONLY))return tr("jobs.onlyTip");
        if(menu.kind().fluidProcess()&&(id==0||id==30))return tr(id==0?"aux":"stock_cap");
        if(id==32)return preview.isEmpty()?tr("invalid"):Component.literal("").append(preview.getHoverName()).append(" ×"+preview.getCount()+"  ").append(tr("start.tip"));
        if(id==0&&menu.kind().industrial())return tr(menu.kind()==Kind.HEATER?"heater_tip":"heat_mode");
        if(id==30)return tr("mold");
        if(id==31)return tr("metal");
        if(id==38)return tr("stock.tip",Grade.of(menu.value(11)).copies());
        if(id>=33)return tr(id==33?"speed.tip":"cap.tip");
        if(id==0)return tr(menu.value(6)>=2?"order.tip":menu.value(6)!=0?"busy":"switch");
        if(id==ItemPorts.TOGGLE)return tr(auto()?"auto.active":"auto.passive");
        if(id==ItemPorts.RESET)return tr("reset.tip");
        int i=(id-ItemPorts.NEXT)%CELLS.length;
        var face=ItemPorts.FACES[i];
        Direction world=face.side(Direction.from2DDataValue(menu.value(8)));
        return tr("face.tip",tr("face."+i),tr("world."+world.name().toLowerCase(Locale.ROOT)),
                tr("port."+ItemPorts.mode(menu.value(7),face)));
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        // The menu type is shared. The machine kind arrives with the first data sync.
        int needed=hasPorts()?294:176;
        if(imageWidth!=needed){
            imageWidth=needed;
            leftPos=(width-imageWidth)/2;
        }
        renderBackground(g);
        super.render(g,mx,my,partial);
        renderTooltip(g,mx,my);
        int id=button(mx-leftPos,my-topPos,0);
        if(menu.module&&id>=93){
            if(id>=96)g.renderTooltip(font,tr("rack.help"+(id>=116?5:Math.max(0,(id-96)/4-1))),mx,my);
            return;
        }
        if(menu.module&&id>=28&&id<32){
            var tips=new java.util.ArrayList<Component>();
            tips.add(tr(rowKind(id-28)==Kind.MELTER?"fluid_out":"side_help"));
            int item=extra(id-28,1)&65535;
            if(item!=0)tips.add(new ItemStack(Item.byId(item)).getHoverName());
            g.renderComponentTooltip(font,tips,mx,my);
        }else         if(id>=Rack.BUFFER)bufferTip(g,mx,my,id>=Rack.END?id-Rack.END+Rack.BUFFER:id);
        else if(id>=Rack.SWITCH)g.renderTooltip(font,panelHint(id),mx,my);
        else if(menu.module&&(id>=Rack.NEXT||id<0))rackTip(g,mx,my,id);
        else if(id>=0)g.renderTooltip(font,hint(id),mx,my);
        if(hoveredSlot!=null&&!hoveredSlot.hasItem()&&
                (menu.kind()==Kind.GROWER&&hoveredSlot.index==0||menu.module&&hoveredSlot.index>=60))
            g.renderTooltip(font,tr("grow.tip"),mx,my);
        if(cards()&&id<0&&hoveredSlot!=null&&!hoveredSlot.hasItem()&&hoveredSlot.index>=52&&hoveredSlot.index<60)
            g.renderTooltip(font,tr(hoveredSlot.index%2==0?"speed.tip":"eco.tip"),mx,my);
        if(!menu.module&&!menu.kind().source()&&menu.kind()!=Kind.HEATER&&id<0&&mx-leftPos>=181&&mx-leftPos<236&&my-topPos>=174&&my-topPos<215
                &&!menu.getSlot(my-topPos<195?10:11).hasItem())
            g.renderTooltip(font,tr(my-topPos<195?"speed.tip":"eco.tip"),mx,my);
        if(menu.kind()==Kind.SMELTER&&MODE.hover(mx-leftPos,my-topPos))
            g.renderTooltip(font,tr("xp.tip"),mx,my);
    }
}
