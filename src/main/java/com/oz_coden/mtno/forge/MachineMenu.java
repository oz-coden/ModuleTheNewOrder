package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class MachineMenu extends AbstractContainerMenu {
    static final int DATA_COUNT=16+StockLink.DATA;
    private final ContainerData view=new SimpleContainerData(3);
    int offset(){return view.get(1);}
    int capacity(){return Grade.of(value(11)).tier()*2+2;}
    boolean flow(){return module&&view.get(2)!=0;}
    // The page belongs to the viewer. Its slots delegate to the real inventories,
    // so simultaneous viewers never change one another's selected rows.
    private Container window(Rack rack,Container target,int stride){
        return new SimpleContainer(4*stride){
            int real(int i){return target==rack?Rack.slot(offset()+i):offset()*stride+i;}
            @Override public ItemStack getItem(int i){return target.getItem(real(i));}
            @Override public ItemStack removeItem(int i,int count){return target.removeItem(real(i),count);}
            @Override public ItemStack removeItemNoUpdate(int i){return target.removeItemNoUpdate(real(i));}
            @Override public void setItem(int i,ItemStack s){target.setItem(real(i),s);}
            @Override public void setChanged(){target.setChanged();}
            @Override public int getMaxStackSize(){return target.getMaxStackSize();}
        };
    }
    int page(){return view.get(0);}
    int link(int i){return value(16+i);}
    long number(int start){
        long value=0;
        for(int i=0;i<4;i++)value|=(long)(link(start+i)&65535)<<(16*i);
        return value;
    }
    private final Container machine;
    private final ContainerData quote=new SimpleContainerData(3);
    private void refreshQuote(Machine m,Player player){
        int count=m.stockCount(player.getMainHandItem());
        quote.set(0,count<0?0:m.grade.code());
        quote.set(1,count&65535);
        quote.set(2,count>>>16);
    }
    boolean quoted(){return quote.get(0)!=0&&quote.get(0)==value(11);}
    int stockCount(){return (quote.get(1)&65535)|(quote.get(2)<<16);}
    private final ContainerData data;
    final boolean module;
    private final int firstPlayer;

    MachineMenu(int id,Inventory inv){this(id,inv,false);}
    MachineMenu(int id,Inventory inv,boolean expanded){
        this(id,inv,new SimpleContainer(expanded?4:12),new SimpleContainerData(DATA_COUNT+(expanded?Rack.DATA:0)));
    }
    MachineMenu(int id,Inventory inv,Container machine,ContainerData data){
        super(data.getCount()>DATA_COUNT?MTNO.RACK_MENU.get():MTNO.MENU.get(),id);
        this.machine=machine;
        module=data.getCount()>DATA_COUNT;
        this.data=module&&machine instanceof Machine m?new ContainerData(){
            public int getCount(){return data.getCount();}
            public void set(int i,int v){}
            public int get(int i){return i<DATA_COUNT?data.get(i):m.rack.data(i-DATA_COUNT,offset());}
        }:data;
        for(int i=0;i<(module?4:12);i++){
            int slot=i;
            int cell=i>3?i-1:i;
            int sx=module?(i==3?150:8+18*i):i>=10?184:i==3?144:12+18*(cell%3);
            int sy=module?113:i>=10?176+21*(i-10):i==3?50:32+18*(cell/3);
            addSlot(new Slot(machine,i,sx,sy){
                @Override public boolean isActive(){
                    if(kind()==Kind.HEATER||kind().fluidProcess()&&slot<10)return false;
                    if(kind().source())return kind().slots()>0&&(slot==0||slot==3);
                    return module||kind().ticks>0&&(slot>=10||slot==3||grid()||slot<kind().slots());
                }
                @Override public void onTake(Player player,ItemStack taken){
                    super.onTake(player,taken);
                    if(slot==Machine.OUT&&machine instanceof Machine m)m.releaseXp(player.position());
                }
                @Override public boolean mayPlace(ItemStack stack){
                    if(module)return link(0)!=5&&link(0)!=StockLink.ORDERS&&slot<3&&(machine instanceof Machine m?m.canPlaceItem(slot,stack):Processes.usable(stack));
                    if(!isActive())return false;
                    if(slot>=10)return Upgrade.fits(stack,Grade.of(value(11)).tier(),slot==10);
                    if(kind().source())return slot==0&&Power.fuel(kind(),stack)>0;
                    if(kind()==Kind.GROWER)return slot==0&&Growth.valid(stack);
                    if(link(0)==1||link(0)==5||link(0)==StockLink.ORDERS||ProcessOrder.supports(kind())&&value(6)>=2)return false;
                    if(grid())return slot!=Machine.OUT&&!(stack.getItem() instanceof CellItem);
                    return slot<kind().slots()&&Processes.accepts(inv.player.level(),kind(),value(5),stack);
                }
            });
        }
        if(module){
            Container rack=machine instanceof Machine m?m.rack:new SimpleContainer(12);
            Container devices=rack instanceof Rack r?window(r,r,1):rack;
            for(int i=0;i<12;i++){
                int moduleSlot=i;
                addSlot(new Slot(i<4?devices:rack,i,i<4?8:183+(i-4)%4*18,i<4?23+i*22:190+(i-4)/4*18){
                    @Override public boolean isActive(){return moduleSlot<4?offset()+moduleSlot<capacity():moduleSlot<6||hasItem();}
                    private boolean locked(){
                        return !isActive()||machine instanceof Machine host&&host.hasOrder()||moduleSlot<4&&(rack instanceof Rack r?r.busy(offset()+moduleSlot):lane(moduleSlot,9)!=0||getSlot(60+moduleSlot).hasItem());
                    }
                    @Override public boolean mayPlace(ItemStack stack){if(locked()||!Rack.fits(moduleSlot,stack))return false;
                        if(moduleSlot>=4)return moduleSlot<6;
                        int tier=Grade.of(stack).tier();
                        return Upgrade.tier(getSlot(52+moduleSlot*2).getItem())<=tier
                                &&Upgrade.tier(getSlot(53+moduleSlot*2).getItem())<=tier;}
                    @Override public boolean mayPickup(Player p){return !locked();}
                    @Override public int getMaxStackSize(){return 1;}
                });
            }
        }
        firstPlayer=slots.size();
        for(int row=0;row<3;row++)for(int x=0;x<9;x++)
            addSlot(new Slot(inv,x+row*9+9,8+x*18,148+row*18));
        for(int x=0;x<9;x++)addSlot(new Slot(inv,x,8+x*18,206));
        if(module){
            Container cards=machine instanceof Machine m?window(m.rack,m.rack.cards,2):new SimpleContainer(8);
            for(int i=0;i<8;i++){
                final int card=i;
                addSlot(new Slot(cards,i,198+i%2*21,23+(i/2)*38){
                    @Override public boolean isActive(){return !(machine instanceof Machine host&&host.hasOrder())&&!flow()&&page()==1&&offset()+card/2<capacity();}
                    @Override public boolean mayPlace(ItemStack stack){
                        var device=getSlot(4+card/2).getItem();
                        return isActive()&&Rack.kindOf(device)!=null&&Upgrade.fits(stack,Grade.of(device).tier(),card%2==0);
                    }
                    @Override public boolean mayPickup(Player p){return isActive();}
                    @Override public int getMaxStackSize(){return 8;}
                });
            }
            Container cores=machine instanceof Machine m?window(m.rack,m.rack.cores,1):new SimpleContainer(4);
            for(int i=0;i<4;i++){
                final int row=i;
                addSlot(new Slot(cores,i,33,23+i*22){
                    @Override public boolean isActive(){return growing(row);}
                    private boolean locked(){
                        return machine instanceof Machine m?m.hasOrder()||m.rack.coreLocked(offset()+row):
                                (rack(54+row)&4)!=0||lane(row,8)>=1000;
                    }
                    @Override public boolean mayPlace(ItemStack s){return isActive()&&!locked()&&Growth.valid(s);}
                    @Override public boolean mayPickup(Player p){return isActive()&&!locked();}
                    @Override public int getMaxStackSize(){return 1;}
                });
            }
        }
        addDataSlots(this.data);
        addDataSlots(view);
        if(machine instanceof Machine m)refreshQuote(m,inv.player);
        addDataSlots(quote);
    }
    // -1 is the standalone stock panel. A module always identifies a concrete row.
    Kind sampleKind(int row){
        if(!getCarried().isEmpty())return null;
        if(!module){
            Kind k=kind();
            if(row!=-1||page()!=1||link(0)==StockLink.ORDERS||link(21)!=0||k==Kind.GROWER||k.source()&&!k.burn())return null;
            return k;
        }
        if(row<0||row>=RackControls.ROWS||lane(row,9)!=0||(rack(54+row)&4)!=0)return null;
        Kind k=Rack.kindOf(getSlot(4+row).getItem());
        return k==Kind.GROWER?null:k;
    }
    boolean setSample(int row,ItemStack sample){
        if(!(machine instanceof Machine m)||sampleKind(row)==null||!Processes.usable(sample))return false;
        if(m.hasOrder())return false;
        return module?m.rack.button(Rack.NEXT+row,sample,offset()):m.link.button(StockLink.NEXT,sample);
    }
    boolean growing(int row){return module&&Rack.kindOf(getSlot(4+row).getItem())==Kind.GROWER;}
    boolean grid(){return kind()==Kind.ASSEMBLER&&value(5)==2;}
    int value(int i){return data.get(i);}
    long rackLong(int offset){
        long n=0;
        for(int i=0;i<4;i++)n|=(long)(rack(offset+i)&65535)<<(16*i);
        return n;
    }
    int rack(int i){return value(DATA_COUNT+i);}
    int lane(int i,int field){return rack(6+i*10+field);}
    Kind kind(){return module?Kind.MODULE:Kind.values()[value(0)];}
    @Override public boolean stillValid(Player player){return machine.stillValid(player);}
    @Override public boolean clickMenuButton(Player player,int id){
        if(!stillValid(player)||player.isSpectator()||!(machine instanceof Machine m))return false;
        if(module&&id>=93){
            if(id==93||id==94){
                int pages=(capacity()+3)/4;
                view.set(1,4*Math.floorMod(offset()/4+(id==93?-1:1),pages));return true;
            }
            if(id==95){view.set(2,flow()?0:1);return true;}
            return flow()&&!m.hasOrder()&&m.rack.tune(id,offset());
        }
        if(module&&m.hasOrder()&&id!=Rack.SWITCH)return false;
        if(module&&id>=28&&id<36||!module&&(id==28||id==29)){
            int row=(id-28)%4+offset();
            if(module&&id<32&&Rack.kindOf(m.rack.device(row))==Kind.MELTER)return m.rack.toggleLiquid(row);
            if((module?Rack.kindOf(m.rack.device(row)):kind())!=Kind.CENTRIFUGE)return false;
            Byproducts t=module?m.rack.trace(row):m.trace;
            if(module?id>=32:id==29)return t.claim(player);
            t.cycle();return true;
        }
        if((kind().fluidProcess()||kind()==Kind.HEATER)&&id==StockLink.ORDER_ONLY)
            return m.link.button(id,getCarried());
        if((kind().industrial()||kind().fluidProcess())&&(id==0||id==30||id==31)
                &&(m.hasOrder()||m.link.orders()))return false;
        if(kind().fluidProcess()){
            if(id==0){m.mode=(m.mode+1)%(kind()==Kind.DISTILLER?3:2);m.fluidJob.reset();return true;}
            if(id==30){m.fluidJob.nextCap();return true;}
            if(id<33||id>38)return false;
        }
        if(kind().industrial()){
            if(id==0||id==30||id==31)return !m.link.direct()&&m.foundry.configure(id);
            if(kind()==Kind.HEATER&&id!=38)return false;
        }
        if(id==Rack.SWITCH&&(!kind().source()||kind().fueled())){
            if(flow()){view.set(2,0);return true;}
            view.set(0,(page()+1)%(module?4:2));return true;
        }
        if(id>=Rack.BUFFER)return module&&page()==3&&id<Rack.END&&m.rack.button(id,getCarried(),offset());
        if(id>=StockLink.MANAGE||ProcessOrder.supports(kind())&&id==StockLink.ORDER_ONLY&&(!module||page()==2)){
            if(page()!=(module?2:1)&&!(kind().fueled()&&kind().slots()==0))return false;
            boolean ok=m.link.button(id,getCarried());
            if(!ok&&(id==StockLink.ORDER_ONLY||id==StockLink.MANAGE||id==StockLink.MODE||id==StockLink.CANCEL))
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.mtno.factory.clear"),true);
            return ok;
        }
        if(module&&id>=Rack.NEXT){
            if(id>=Rack.RUN&&page()!=1)return false;
            return m.rack.button(id,getCarried(),offset());
        }
        if(!module&&id==38&&quoted()){
            boolean ok=m.useStock(player.getMainHandItem());
            refreshQuote(m,player);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(ok?"gui.mtno.upgraded":"gui.mtno.stock_fail",
                    m.grade.tier(),m.grade.compression()),true);
            return ok;
        }
        if(!module&&id>=32){
            boolean ok=m.control(id);
            if(!ok&&id==32)player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.mtno.invalid"),true);
            return ok;
        }
        if(id==0&&m.gridMode()&&value(6)==0)for(int i=4;i<10;i++)if(!m.getItem(i).isEmpty()){
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.mtno.locked_grid"),true);
            return false;
        }
        return id==0?m.changeMode():m.configure(id);
    }
    @Override public ItemStack quickMoveStack(Player player,int idx){
        if(idx<0||idx>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(idx);
        if(!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;
        ItemStack stack=slot.getItem(),copy=stack.copy();
        if(!slot.isActive()||module&&machine instanceof Machine host&&host.hasOrder())return ItemStack.EMPTY;
        if(idx<firstPlayer||idx>=firstPlayer+36){
            if(!moveItemStackTo(stack,firstPlayer,firstPlayer+36,true))return ItemStack.EMPTY;
        }else{
            boolean moved=false;
            if(module&&Growth.valid(stack)){
                moved=moveItemStackTo(stack,60,64,false);
            }else if(module&&page()==1&&stack.getItem() instanceof Upgrade upgrade){
                for(int row=0;row<4&&!stack.isEmpty();row++){
                    if(!getSlot(row+4).hasItem())continue;
                    int target=firstPlayer+36+row*2+(upgrade.speed?0:1);
                    if(moveItemStackTo(stack,target,target+1,false)){moved=true;break;}
                }
            }else if(module&&(Rack.fits(0,stack)||Rack.fits(4,stack))){
                // Vanilla's merge phase can stack identical machines before
                // checking a slot's single-item limit. Only target empty slots.
                for(int i=4;i<firstPlayer;i++){
                    var dest=slots.get(i);
                    if(!dest.hasItem()&&dest.mayPlace(stack)){
                        dest.setByPlayer(stack.split(1));moved=true;break;
                    }
                }
            }else if(!module&&!kind().source()&&kind()!=Kind.HEATER&&kind().ticks>0&&stack.getItem() instanceof Upgrade upgrade){
                int i=upgrade.speed?10:11;
                moved=moveItemStackTo(stack,i,i+1,false);
            }else if(grid()&&getSlot(0).mayPlace(stack)){
                moved=moveItemStackTo(stack,0,3,false);
                if(!stack.isEmpty())moved=moveItemStackTo(stack,4,10,false)||moved;
            }else if(getSlot(0).mayPlace(stack)){
                moved=moveItemStackTo(stack,0,kind().slots(),false);
            }
            if(!moved){
                int hotbar=firstPlayer+27;
                if(idx<hotbar?!moveItemStackTo(stack,hotbar,hotbar+9,false):!moveItemStackTo(stack,firstPlayer,hotbar,false))
                    return ItemStack.EMPTY;
            }
        }
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(player,stack);
        return copy;
    }
}
