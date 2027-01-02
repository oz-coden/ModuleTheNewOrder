package com.oz_coden.mtno.probe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.*;
import com.oz_coden.mtno.forge.TerminalMenu;
import com.oz_coden.mtno.forge.SampleSelection;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.*;
import net.minecraftforge.registries.ForgeRegistries;

@Mod("probe")
@GameTestHolder("probe")
@PrefixGameTestTemplate(false)
public class Production {
    private static final net.minecraftforge.registries.DeferredRegister<Item> EXTERNAL=
            net.minecraftforge.registries.DeferredRegister.create(ForgeRegistries.ITEMS,"probe");
    private static final java.util.function.Supplier<Item> LEAD=EXTERNAL.register("foreign_lead",()->new Item(new Item.Properties()));
    private static final java.util.function.Supplier<Item> RAW=EXTERNAL.register("foreign_raw",()->new Item(new Item.Properties()));
    private static final java.util.function.Supplier<Item> DUST=EXTERNAL.register("foreign_dust",()->new Item(new Item.Properties()));
    public Production(){
        EXTERNAL.register(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus());
        // The production launcher does not scan GameTestHolder classes.
        if(Boolean.getBoolean("forge.gameTestServer") && !ForgeGameTestHooks.isGametestEnabled()) {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ServerTickEvent e)->{
                if(e.phase==net.minecraftforge.event.TickEvent.Phase.END)GameTestTicker.SINGLETON.tick();
            });
            for(var m:Production.class.getDeclaredMethods())if(m.isAnnotationPresent(GameTest.class))
                GameTestRegistry.register(m,java.util.Set.of("probe"));
        }
    }
    private static ResourceLocation id(String id){return new ResourceLocation("mtno",id);}
    private static Item item(String id){return ForgeRegistries.ITEMS.getValue(id(id));}
    private static BlockPos p(int x){return new BlockPos(x,2,3);}
    private static Container place(GameTestHelper h,int x,String name){
        h.setBlock(p(x),ForgeRegistries.BLOCKS.getValue(id(name)));
        return (Container)h.getBlockEntity(p(x));
    }
    private static void power(GameTestHelper h){
        power(h,0);
    }
    private static void power(GameTestHelper h,int c){
        place(h,1,"t1_"+(c==0?"":"c"+c+"_")+"signal_generator");
        h.setBlock(p(1).above(),Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,AttachFace.FLOOR));
        h.pullLever(p(1).above());
    }
    private static void check(GameTestHelper h,Container c,Item item,int count){
        ItemStack result=c.getItem(3);
        h.assertTrue(result.is(item)&&result.getCount()==count,"Expected "+count+" x "+item+", found "+result);
    }
    // Exercise the server menu protocol instead of modifying the machine's fields.
    private static void press(GameTestHelper h,int x,int... buttons){
        var player=h.makeMockSurvivalPlayer();
        var pos=h.absolutePos(p(x));
        player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        var menu=((MenuProvider)h.getBlockEntity(p(x))).createMenu(1,player.getInventory(),player);
        for(int id:buttons)h.assertTrue(menu.clickMenuButton(player,id),"Menu rejected "+id);
    }
    private static final int AUTO=1, RESET=2, TOP=3, LEFT=4, FRONT=5, RIGHT=6, DOWN=7, BACK=8;
    @GameTest(template="empty",timeoutTicks=300)
    public static void fullLine(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_crusher");
        Container b=place(h,3,"t1_smelter");
        Container c=place(h,4,"t1_roller");
        Container d=place(h,5,"t1_cutter");
        for(int x=2;x<=4;x++)press(h,x,LEFT,AUTO);
        a.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(250,()->{
            check(h,d,item("iron_wire"),8);
            h.assertTrue(a.isEmpty()&&b.isEmpty()&&c.isEmpty(),"Residue");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=110)
    public static void halfPower(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_crusher"), b=place(h,3,"t1_crusher");
        a.setItem(0,new ItemStack(Items.RAW_GOLD));
        b.setItem(0,new ItemStack(Items.RAW_COPPER));
        h.runAtTickTime(40,()->{
            CompoundTag tag=h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Processing");
            h.assertTrue("20".equals(tag.getString("N"))&&"1".equals(tag.getString("D")),"Half progress at 40 ticks: "+tag);
        });
        h.runAtTickTime(79,()->h.assertTrue(a.getItem(3).isEmpty()&&b.getItem(3).isEmpty(),"Early output"));
        h.runAtTickTime(80,()->{
            check(h,a,item("gold_dust"),2);check(h,b,item("copper_dust"),2);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=140)
    public static void resume(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_smelter");
        a.setItem(0,new ItemStack(item("iron_dust")));
        h.runAtTickTime(20,()->h.pullLever(p(1).above()));
        h.runAtTickTime(50,()->{
            CompoundTag tag=h.getBlockEntity(p(2)).saveWithoutMetadata();
            h.assertTrue("20".equals(tag.getCompound("Processing").getString("N")),"Pause: "+tag);
            h.getBlockEntity(p(2)).load(tag);
            h.pullLever(p(1).above());
        });
        h.runAtTickTime(70,()->{check(h,a,Items.IRON_INGOT,1);h.succeed();});
    }
    @GameTest(template="empty")
    public static void blockedOutput(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_crusher");
        a.setItem(0,new ItemStack(Items.RAW_COPPER));
        a.setItem(3,new ItemStack(item("copper_dust"),63));
        h.runAtTickTime(46,()->{
            h.assertTrue(a.getItem(0).is(Items.RAW_COPPER),"Blocked input lost");
            check(h,a,item("copper_dust"),63);h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void parts(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_assembler");
        a.setItem(0,new ItemStack(Items.COPPER_INGOT,2));
        a.setItem(1,new ItemStack(item("bluestone_dust")));
        Container b=place(h,3,"t1_compressor");
        b.setItem(0,new ItemStack(Items.IRON_INGOT,9));
        h.runAtTickTime(67,()->{
            check(h,a,item("basic_circuit"),6);check(h,b,Items.IRON_BLOCK,1);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void switchAndExtract(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_cutter");
        var player=h.makeMockSurvivalPlayer();
        var pos=h.absolutePos(p(2));
        player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        var menu=((MenuProvider)a).createMenu(2,player.getInventory(),player);
        h.assertTrue(menu.clickMenuButton(player,0),"Switch idle");
        a.setItem(0,new ItemStack(item("copper_plate")));
        h.runAtTickTime(10,()->h.assertTrue(!menu.clickMenuButton(player,0),"Changed active job"));
        h.runAtTickTime(25,()->{
            check(h,a,item("copper_rod"),2);
            h.assertTrue(((WorldlyContainer)a).canTakeItemThroughFace(3,a.getItem(3),Direction.DOWN),"Bottom extraction");
            h.assertTrue(!menu.quickMoveStack(player,3).isEmpty()&&a.isEmpty(),"Shift-click output");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void recipes(GameTestHelper h){
        var manager=h.getLevel().getRecipeManager();
        var count=manager.getRecipes().stream().filter(r->"mtno".equals(r.getId().getNamespace())).count();
        h.assertTrue(count==5482,"Unexpected recipe count "+count);
        for(String name:java.util.List.of("grade/pack/t1_crusher_0","t1_speed_upgrade","t1_efficiency_upgrade","tier_2_kit","tier_3_kit","tier_4_kit","tier_5_kit","tier_6_kit","tier_7_kit"))h.assertTrue(manager.byKey(id(name)).isPresent(),"Missing "+name);
        h.assertTrue(manager.byKey(id("t1_crusher")).isPresent(),"Missing crusher");
        Container a=place(h,2,"t1_crusher");
        ItemStack custom=new ItemStack(Items.IRON_INGOT);
        custom.getOrCreateTag().putString("Serial","1");
        h.assertTrue(!a.canPlaceItem(0,custom),"Would destroy tagged item");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void cancellation(GameTestHelper h){
        power(h);
        Container m=place(h,2,"t1_crusher");
        m.setItem(0,new ItemStack(Items.RAW_GOLD,3));
        h.runAtTickTime(12,()->{
            h.assertTrue(m.getItem(0).getCount()==2,"Missing job reservation");
            h.getLevel().destroyBlock(h.absolutePos(p(2)),true);
            h.assertItemEntityCountIs(Items.RAW_GOLD,p(2),2.0,3);
            h.assertItemEntityCountIs(item("t1_crusher"),p(2),2.0,1);
            h.assertItemEntityNotPresent(item("gold_dust"),p(2),2.0);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void hoppers(GameTestHelper h){
        place(h,1,"t1_signal_generator");
        h.setBlock(p(1).west(),Blocks.REDSTONE_BLOCK);
        Container m=place(h,2,"t1_roller");
        h.setBlock(p(2).above(),Blocks.HOPPER);
        h.setBlock(p(2).below(),Blocks.HOPPER);
        var in=(Container)h.getBlockEntity(p(2).above());
        var out=(Container)h.getBlockEntity(p(2).below());
        h.assertTrue(h.getBlockState(p(2).above()).getValue(BlockStateProperties.ENABLED),"Locked input hopper");
        in.setItem(0,new ItemStack(Items.IRON_INGOT,2));
        h.runAtTickTime(70,()->{
            h.assertTrue(m.isEmpty()&&in.isEmpty()&&out.countItem(item("iron_plate"))==2,
                "Hopper IO "+in.getItem(0)+" / "+m.getItem(0)+" / "+m.getItem(3)+" / "+out.getItem(0));
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void oreAndKit(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(p(2));
        var silk=new ItemStack(Items.DIAMOND_PICKAXE);
        silk.enchant(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH,1);
        for(String name:new String[]{"bluestone_ore","deepslate_bluestone_ore"}){
            var state=ForgeRegistries.BLOCKS.getValue(id(name)).defaultBlockState();
            var normal=Block.getDrops(state,level,pos,null,null,new ItemStack(Items.IRON_PICKAXE));
            var intact=Block.getDrops(state,level,pos,null,null,silk);
            int amount=normal.stream().filter(s->s.is(item("bluestone_dust"))).mapToInt(ItemStack::getCount).sum();
            h.assertTrue(amount==4||amount==5,"Ore amount "+amount);
            h.assertTrue(intact.size()==1&&intact.get(0).is(item(name)),"Silk Touch");
        }
        h.assertTrue(level.getServer().getFunctions().get(id("starter")).isPresent(),"Starter function");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void coldExtraction(GameTestHelper h){
        Container m=place(h,2,"t1_crusher");
        var machine=h.getBlockEntity(p(2));
        m.setItem(0,new ItemStack(Items.RAW_GOLD,4));
        var cap=net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER;
        for(var side:Direction.values()){
            var handler=machine.getCapability(cap,side).resolve().orElseThrow();
            h.assertTrue(handler.extractItem(0,4,false).isEmpty(),"Input leaked through "+side);
        }
        h.setBlock(p(2).below(),Blocks.HOPPER);
        h.runAtTickTime(20,()->{
            h.assertTrue(m.getItem(0).getCount()==4,"Idle hopper took input");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void lockedHopper(GameTestHelper h){
        power(h);
        place(h,2,"t1_roller");
        h.setBlock(p(2).above(),Blocks.HOPPER);
        h.runAtTickTime(4,()->{
            h.assertTrue(!h.getBlockState(p(2).above()).getValue(BlockStateProperties.ENABLED),"Adjacent lever should lock a hopper");
            h.succeed();
        });
    }

    @GameTest(template="empty",timeoutTicks=260)
    public static void noSurpriseWire(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_crusher"),b=place(h,3,"t1_smelter"),c=place(h,4,"t1_roller"),d=place(h,5,"t1_cutter");
        a.setItem(0,new ItemStack(Items.IRON_INGOT));
        h.runAtTickTime(230,()->{
            check(h,a,item("iron_dust"),1);
            h.assertTrue(b.isEmpty()&&c.isEmpty()&&d.isEmpty(),"Output escaped despite default OFF");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=200)
    public static void stopAfterSmelting(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_crusher"),b=place(h,3,"t1_smelter"),c=place(h,4,"t1_roller");
        press(h,2,LEFT,AUTO);
        press(h,3,LEFT); // Output face allows pulling but no active push.
        a.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(170,()->{
            check(h,b,Items.IRON_INGOT,2);
            h.assertTrue(c.isEmpty(),"Auto-eject setting ignored on the second machine");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void bothEnds(GameTestHelper h){
        Container a=place(h,2,"t1_crusher"),b=place(h,3,"t1_smelter");
        a.setItem(3,new ItemStack(item("iron_dust"),6));
        press(h,2,AUTO);
        h.runAtTickTime(4,()->{
            check(h,a,item("iron_dust"),6); // enabled but sender has no east output
            press(h,3,RIGHT+6); // cycle west input backwards to disabled
            press(h,2,LEFT); // enable east output
        });
        h.runAtTickTime(9,()->{
            check(h,a,item("iron_dust"),6);
            press(h,3,RIGHT); // re-enable the receiver
        });
        h.runAtTickTime(12,()->{
            h.assertTrue(a.isEmpty()&&b.getItem(0).getCount()==6,"Neighbor input not honored");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void configRoundTrip(GameTestHelper h){
        Container a=place(h,2,"t1_crusher");
        var m=h.getBlockEntity(p(2));
        a.setItem(3,new ItemStack(item("iron_dust"),4));
        press(h,2,LEFT,TOP+6,BACK,BACK,AUTO);
        CompoundTag stored=m.saveWithoutMetadata();
        press(h,2,RESET);
        h.assertTrue(m.saveWithoutMetadata().getInt("ItemPorts")==0x655,"Default face mask");
        m.load(stored);
        var wc=(WorldlyContainer)a;
        h.assertTrue(wc.getSlotsForFace(Direction.UP).length==0,"Top was not disabled");
        h.assertTrue(wc.getSlotsForFace(Direction.SOUTH).length==2,"Back should be I/O");
        h.assertTrue(wc.canTakeItemThroughFace(3,a.getItem(3),Direction.EAST),"Lost east output");
        Container b=place(h,3,"t1_smelter");
        h.runAtTickTime(5,()->{
            h.assertTrue(b.getItem(0).getCount()==4,"Auto-eject not restored");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void legacySave(GameTestHelper h){
        power(h);
        Container a=place(h,2,"t1_crusher");
        Container b=place(h,3,"t1_smelter");
        var m=h.getBlockEntity(p(2));
        a.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(16,()->{
            var old=m.saveWithoutMetadata();
            old.remove("ItemPorts");
            press(h,2,LEFT,AUTO);
            m.load(old);
            h.assertTrue(m.saveWithoutMetadata().getInt("ItemPorts")==0x655,"Legacy auto-eject must be disabled");
        });
        h.runAtTickTime(50,()->{
            check(h,a,item("iron_dust"),2);
            h.assertTrue(b.isEmpty(),"Legacy output leaked");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void chestOverflow(GameTestHelper h){
        Container a=place(h,2,"t1_roller");
        h.setBlock(p(3),Blocks.CHEST);
        var chest=(Container)h.getBlockEntity(p(3));
        for(int i=0;i<chest.getContainerSize();i++)chest.setItem(i,new ItemStack(Items.STONE,64));
        chest.setItem(0,new ItemStack(item("iron_plate"),62));
        a.setItem(3,new ItemStack(item("iron_plate"),5));
        press(h,2,LEFT,AUTO);
        h.runAtTickTime(5,()->{
            check(h,a,item("iron_plate"),3);
            h.assertTrue(chest.getItem(0).getCount()==64,"Partial delivery failed");
            chest.setItem(1,ItemStack.EMPTY);
        });
        h.runAtTickTime(10,()->{
            h.assertTrue(chest.countItem(item("iron_plate"))==67&&a.isEmpty(),"Chest item balance");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void rotateFaces(GameTestHelper h){
        for(Direction direction:Direction.Plane.HORIZONTAL){
            int x=2+direction.get2DDataValue();
            h.setBlock(p(x),ForgeRegistries.BLOCKS.getValue(id("t1_smelter")).defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,direction));
            press(h,x,LEFT,RIGHT+6,DOWN,DOWN);
            WorldlyContainer c=(WorldlyContainer)h.getBlockEntity(p(x));
            h.assertTrue(c.getSlotsForFace(direction.getClockWise())[0]==3,"Left side rotated incorrectly");
            h.assertTrue(c.getSlotsForFace(direction.getCounterClockWise()).length==0,"Right side not disabled");
            h.assertTrue(c.getSlotsForFace(Direction.DOWN).length==0,"Bottom should be disabled");
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void noRemoteTransport(GameTestHelper h){
        Container a=place(h,2,"t1_crusher");
        place(h,3,"t1_signal_generator");
        Container b=place(h,4,"t1_smelter");
        a.setItem(3,new ItemStack(item("gold_dust")));
        press(h,2,LEFT,AUTO);
        h.runAtTickTime(10,()->{
            check(h,a,item("gold_dust"),1);
            h.assertTrue(b.isEmpty(),"Power bus moved an item over an intervening machine");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void stopHopper(GameTestHelper h){
        Container a=place(h,2,"t1_roller");
        press(h,2,DOWN,DOWN);
        h.setBlock(p(2).below(),Blocks.HOPPER);
        var hopper=(Container)h.getBlockEntity(p(2).below());
        a.setItem(3,new ItemStack(item("iron_plate"),2));
        h.runAtTickTime(20,()->{
            check(h,a,item("iron_plate"),2);
            h.assertTrue(hopper.isEmpty(),"Disabled bottom allowed extraction");
            press(h,2,RESET);
        });
        h.runAtTickTime(55,()->{
            h.assertTrue(a.isEmpty()&&hopper.countItem(item("iron_plate"))==2,"Reset did not restore passive output");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void bidirectionalFace(GameTestHelper h){
        Container a=place(h,2,"t1_crusher");
        press(h,2,FRONT,FRONT);
        var cap=net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER;
        var front=h.getBlockEntity(p(2)).getCapability(cap,Direction.NORTH).resolve().orElseThrow();
        h.assertTrue(front.getSlots()==2,"Missing input or output slot");
        var stack=new ItemStack(Items.RAW_GOLD,2);
        h.assertTrue(front.insertItem(0,stack,false).isEmpty(),"Rejected valid input");
        h.assertTrue(front.extractItem(0,1,false).isEmpty(),"Unprocessed input extracted");
        h.assertTrue(front.insertItem(1,new ItemStack(Items.RAW_IRON),false).getCount()==1,"Inserted into output");
        a.setItem(3,new ItemStack(item("gold_dust"),3));
        h.assertTrue(front.extractItem(1,2,false).getCount()==2,"Output did not extract");
        check(h,a,item("gold_dust"),1);
        press(h,2,FRONT); // same capability object must follow live configuration
        h.assertTrue(front.getSlots()==0,"Stale capability after disabling a face");
        h.succeed();
    }
    private static void put(GameTestHelper h,int x,String name){
        h.setBlock(p(x),ForgeRegistries.BLOCKS.getValue(id(name)));
    }
    private static AbstractContainerMenu open(GameTestHelper h,int x,Player player){
        var pos=h.absolutePos(p(x));
        player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        return ((MenuProvider)h.getBlockEntity(p(x))).createMenu(1,player.getInventory(),player);
    }
    private static AbstractContainerMenu drive(GameTestHelper h,int x,String... types){
        put(h,x,"drive");
        var menu=open(h,x,h.makeMockSurvivalPlayer());
        for(int i=0;i<types.length;i++)menu.getSlot(i).set(new ItemStack(item("t1_"+types[i]+"_cell")));
        return menu;
    }
    private static IFluidHandler fluid(GameTestHelper h,int x){
        return h.getBlockEntity(p(x)).getCapability(ForgeCapabilities.FLUID_HANDLER,Direction.UP).resolve().orElseThrow();
    }
    // Independent fixture for tests that consume heat. Production conversion
    // is exercised by the resistor tests, not by a terminal menu shortcut.
    private static void seedHeat(AbstractContainerMenu d,int slot,int amount,boolean unified){
        var cell=d.getSlot(slot).getItem();
        var root=cell.getOrCreateTagElement("MTNO");
        var section=new CompoundTag();
        var entries=new net.minecraft.nbt.ListTag();
        var row=new CompoundTag();row.put("Key",new CompoundTag());row.putLong("Amount",amount);entries.add(row);
        section.put("Entries",entries);section.putLong("Used",amount);
        if(unified){root.remove("POWER");root.put("HEAT",section);}
        else cell.addTagElement("MTNO",section);
        d.getSlot(slot).setChanged();
    }
    private static int used(AbstractContainerMenu drive,int slot){
        var nbt=drive.getSlot(slot).getItem().getTagElement("MTNO");
        return nbt==null?0:nbt.getInt("Used");
    }
    private static void insert(GameTestHelper h,int x,ItemStack stack){
        var port=h.getBlockEntity(p(x)).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.NORTH).resolve().orElseThrow();
        h.assertTrue(port.insertItem(0,stack,true).isEmpty(),"Simulated insertion failed");
        h.assertTrue(port.insertItem(0,stack,false).isEmpty(),"Insertion failed");
    }
    @GameTest(template="empty")
    public static void furnaceAndLiquid(GameTestHelper h){
        power(h);put(h,2,"power_cable");
        Container m=place(h,3,"t1_smelter");
        h.assertTrue(m.canPlaceItem(0,new ItemStack(Items.POTATO))&&m.canPlaceItem(0,new ItemStack(Items.OAK_LOG))&&
                !m.canPlaceItem(0,new ItemStack(Items.STICK)),"Furnace recipes");
        m.setItem(0,new ItemStack(Items.SAND));
        h.runAtTickTime(15,()->{
            var node=h.getBlockEntity(p(3));
            node.load(node.saveWithoutMetadata());
            h.assertTrue(fluid(h,3).drain(200,EXECUTE).isEmpty(),"Unfinished job emitted XP");
        });
        h.runAtTickTime(41,()->{
            check(h,m,Items.GLASS,1);
            var tank=fluid(h,3);
            h.assertTrue(tank.drain(200,SIMULATE).getAmount()==10,"Wrong glass experience");
            h.assertTrue(tank.drain(4,EXECUTE).getAmount()==4,"Missing drain");
            var node=h.getBlockEntity(p(3));
            node.load(node.saveWithoutMetadata());
            h.assertTrue(tank.drain(200,EXECUTE).getAmount()==6&&tank.drain(200,EXECUTE).isEmpty(),"Repeated XP drain");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void xpPipe(GameTestHelper h){
        power(h);Container m=place(h,2,"t1_smelter");
        put(h,3,"fluid_pipe");put(h,4,"controller");
        var disk=drive(h,5,"fluid");
        m.setItem(0,new ItemStack(Items.RAW_GOLD));
        h.runAtTickTime(42,()->{
            check(h,m,Items.GOLD_INGOT,1);
            var xp=fluid(h,3).drain(1000,SIMULATE);
            h.assertTrue(xp.getAmount()==100&&id("liquid_xp").equals(ForgeRegistries.FLUIDS.getKey(xp.getFluid())),
                    "Gold XP missing "+xp.getAmount());
            h.assertTrue(used(disk,0)==100&&fluid(h,2).drain(1000,EXECUTE).isEmpty(),"XP in two tanks");
            var pl=h.makeMockSurvivalPlayer();var menu=open(h,2,pl);
            h.assertTrue(!menu.quickMoveStack(pl,3).isEmpty(),"Manual withdrawal");
            h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class,
                    pl.getBoundingBox().inflate(1)).isEmpty(),"Manual XP duplicated");
            var t=(TerminalMenu)open(h,4,pl);
            h.assertTrue(t.execute(pl,TerminalMenu.XP_OUT,0,0,"")==null&&pl.totalExperience==1&&used(disk,0)==0,"XP payout");
            h.assertTrue(t.execute(pl,TerminalMenu.XP_IN,0,0,"")==null&&pl.totalExperience==0&&used(disk,0)==100,"XP deposit");
            h.assertTrue("xp".equals(t.execute(pl,TerminalMenu.XP_IN,0,0,""))&&used(disk,0)==100,"Free XP");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void manualXp(GameTestHelper h){
        power(h);Container machine=place(h,2,"t1_smelter");
        machine.setItem(0,new ItemStack(Items.RAW_GOLD));
        h.runAtTickTime(45,()->{
            var player=h.makeMockSurvivalPlayer();
            var menu=open(h,2,player);
            h.assertTrue(!menu.quickMoveStack(player,3).isEmpty(),"Manual take");
            var orbs=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class,player.getBoundingBox().inflate(1));
            h.assertTrue(orbs.size()==1&&orbs.get(0).getValue()==1&&fluid(h,2).drain(100,EXECUTE).isEmpty(),"XP balance");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void storageAndTags(GameTestHelper h){
        put(h,1,"controller");put(h,2,"item_pipe");put(h,3,"terminal");
        var disk=drive(h,4,"item");
        var player=h.makeMockSurvivalPlayer();
        var menu=open(h,3,player);
        player.getInventory().setItem(9,new ItemStack(Items.IRON_INGOT,52));
        h.assertTrue(menu.quickMoveStack(player,0).getCount()==52,"Terminal shift insert");
        insert(h,2,new ItemStack(Items.IRON_INGOT,25));
        insert(h,1,new ItemStack(Items.IRON_INGOT,3).setHoverName(net.minecraft.network.chat.Component.literal("Mine")));
        var be=h.getBlockEntity(p(4));
        be.load(be.saveWithoutMetadata());
        h.assertTrue(used(disk,0)==80,"Wrong stored total");
        var entries=disk.getSlot(0).getItem().getTagElement("MTNO").getList("Entries",10);
        h.assertTrue(entries.size()==2&&entries.getCompound(0).getInt("Amount")==77&&
                ItemStack.of(entries.getCompound(1).getCompound("Key")).hasCustomHoverName(),"NBT merged");
        put(h,5,"controller");
        var port=h.getBlockEntity(p(2)).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.NORTH).resolve().orElseThrow();
        h.assertTrue(!port.insertItem(0,new ItemStack(Items.GOLD_INGOT),false).isEmpty()&&used(disk,0)==80,"Controller conflict");
        h.assertTrue(h.getLevel().getServer().getFunctions().get(id("phase2")).isPresent(),"Missing kit");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void explicitPipe(GameTestHelper h){
        var m=place(h,1,"t1_crusher");
        put(h,2,"item_pipe");put(h,3,"item_pipe");
        h.setBlock(p(4),Blocks.CHEST);
        var chest=(Container)h.getBlockEntity(p(4));
        m.setItem(3,new ItemStack(item("iron_dust"),4));
        h.runAtTickTime(3,()->{check(h,m,item("iron_dust"),4);press(h,1,LEFT,AUTO);});
        h.runAtTickTime(8,()->{
            h.assertTrue(m.isEmpty()&&chest.countItem(item("iron_dust"))==4,"No explicit transport");
            put(h,5,"controller");
            h.setBlock(p(3).north(),ForgeRegistries.BLOCKS.getValue(id("controller")));
            m.setItem(3,new ItemStack(item("iron_dust"),3));
        });
        h.runAtTickTime(12,()->{check(h,m,item("iron_dust"),3);h.succeed();});
    }
    @GameTest(template="empty")
    public static void orderRoundTrip(GameTestHelper h){
        power(h);place(h,2,"t1_assembler");put(h,3,"controller");var disk=drive(h,4,"item");
        put(h,5,"terminal");
        var player=h.makeMockSurvivalPlayer();
        var menu=(TerminalMenu)open(h,5,player);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,2));
        insert(h,3,new ItemStack(item("bluestone_dust")));
        String recipe="mtno:basic_circuit";
        h.assertTrue("missing".equals(menu.execute(player,TerminalMenu.BATCH,0,0,recipe))&&used(disk,0)==3,"Partial reservation");
        String answer=menu.execute(player,TerminalMenu.CRAFT,0,0,recipe);
        h.assertTrue("ordered".equals(answer)&&used(disk,0)==0,"Order: "+answer);
        h.assertTrue("assembler".equals(menu.execute(player,TerminalMenu.CRAFT,0,0,recipe)),"Machine double-booked");
        h.runAtTickTime(10,()->{
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(21,()->{
            h.assertTrue(used(disk,0)==6,"Missing products");
            var key=disk.getSlot(0).getItem().getTagElement("MTNO").getList("Entries",10).getCompound(0).getCompound("Key");
            h.assertTrue(ItemStack.of(key).is(item("basic_circuit")),"Wrong recipe");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=125)
    public static void heatOnly(GameTestHelper h){
        power(h);put(h,2,"controller");var disk=drive(h,3,"power","heat");
        h.setBlock(p(2).south(),ForgeRegistries.BLOCKS.getValue(id("heat_conduit")));
        var smelter=p(2).south(2);
        h.setBlock(smelter,ForgeRegistries.BLOCKS.getValue(id("t1_smelter")));
        h.runAtTickTime(40,()->{
            h.pullLever(p(1).above());
            h.assertTrue(used(disk,0)==160,"Energy storage "+used(disk,0));
            var player=h.makeMockSurvivalPlayer();
            var t=(TerminalMenu)open(h,2,player);
            h.assertTrue("heat".equals(t.execute(player,TerminalMenu.HEAT,0,0,""))&&used(disk,1)==0&&used(disk,0)==160,"Retired heat shortcut");
            disk.getSlot(0).remove(1);seedHeat(disk,1,160,false);
            ((Container)h.getBlockEntity(smelter)).setItem(0,new ItemStack(Items.POTATO));
        });
        h.runAtTickTime(81,()->{
            check(h,(Container)h.getBlockEntity(smelter),Items.BAKED_POTATO,1);
            h.assertTrue(used(disk,1)==0,"Remaining heat");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=115)
    public static void fractionalPipe(GameTestHelper h){
        power(h);
        var smelter=place(h,2,"t1_smelter");
        put(h,3,"fluid_pipe");put(h,4,"fluid_pipe");
        var pipe=fluid(h,4);
        smelter.setItem(0,new ItemStack(Items.FLINT,2));
        h.runAtTickTime(43,()->{
            check(h,smelter,Items.AMETHYST_SHARD,1);
            h.assertTrue(pipe.getFluidInTank(0).getAmount()==12,"Expected 12 whole mB");
            var water=new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000);
            h.assertTrue(pipe.drain(water,EXECUTE).isEmpty()&&pipe.fill(water,EXECUTE)==0,"XP mixed with water");
            var portion=pipe.drain(50,SIMULATE);
            h.assertTrue(portion.getAmount()==12&&pipe.drain(portion,EXECUTE).getAmount()==12,"Direct pipe drain");
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(82,()->{
            check(h,smelter,Items.AMETHYST_SHARD,2);
            h.assertTrue(pipe.drain(50,EXECUTE).getAmount()==13&&fluid(h,2).drain(20,EXECUTE).isEmpty(),"Half-mB carry");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void mixedFluids(GameTestHelper h){
        put(h,2,"fluid_pipe");put(h,3,"controller");
        var disk=drive(h,4,"fluid");
        var pipe=fluid(h,2);
        var water=new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000);
        var xp=new net.minecraftforge.fluids.FluidStack(ForgeRegistries.FLUIDS.getValue(id("liquid_xp")),300);
        h.assertTrue(pipe.fill(water,SIMULATE)==1000&&used(disk,0)==0,"Simulation committed");
        h.assertTrue(pipe.fill(water,EXECUTE)==1000&&pipe.fill(xp,EXECUTE)==300&&used(disk,0)==1300,"Mixed cell capacity");
        h.assertTrue(fluid(h,3).drain(xp,EXECUTE).getAmount()==300&&pipe.drain(xp,EXECUTE).isEmpty(),"Wrong typed drain");
        h.assertTrue(pipe.drain(water,EXECUTE).getAmount()==1000&&used(disk,0)==0,"Water lost");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void rollbackWhenFull(GameTestHelper h){
        place(h,2,"t1_assembler");put(h,3,"controller");
        var disk=drive(h,4,"item");
        var pl=h.makeMockSurvivalPlayer();
        var menu=(TerminalMenu)open(h,3,pl);
        for(int i=0;i<15;i++)insert(h,3,new ItemStack(Items.STONE,64));
        insert(h,3,new ItemStack(Items.STONE,61));
        insert(h,3,new ItemStack(Items.COPPER_INGOT,2));insert(h,3,new ItemStack(item("bluestone_dust")));
        h.assertTrue(used(disk,0)==1024,"Cell capacity");
        h.assertTrue("full".equals(menu.execute(pl,TerminalMenu.CRAFT,0,0,"mtno:basic_circuit"))&&used(disk,0)==1024,
                "Materials consumed on refusal");
        h.assertTrue(!h.getBlockEntity(p(2)).saveWithoutMetadata().contains("Order"),"Order registered anyway");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=225)
    public static void batchAndReconnect(GameTestHelper h){
        power(h);place(h,2,"t1_assembler");put(h,3,"item_pipe");put(h,4,"controller");
        var disk=drive(h,5,"item");
        var pl=h.makeMockSurvivalPlayer();
        var menu=(TerminalMenu)open(h,4,pl);
        insert(h,4,new ItemStack(Items.OAK_LOG,8));
        h.assertTrue("ordered".equals(menu.execute(pl,TerminalMenu.BATCH,0,0,"minecraft:oak_planks")),"Vanilla recipe");
        h.setBlock(p(3),Blocks.AIR);
        h.runAtTickTime(162,()->{
            var be=h.getBlockEntity(p(2));var tag=be.saveWithoutMetadata();
            h.assertTrue(used(disk,0)==0&&tag.getCompound("Order").getBoolean("Done"),"Missing buffered products");
            be.load(tag);
            put(h,3,"item_pipe");
        });
        h.runAtTickTime(170,()->{
            h.assertTrue(used(disk,0)==32&&!h.getBlockEntity(p(2)).saveWithoutMetadata().contains("Order"),"Reconnect");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void protectedAndCancelled(GameTestHelper h){
        power(h);place(h,2,"t1_assembler");put(h,3,"controller");
        var disk=drive(h,4,"item");
        var pl=h.makeMockSurvivalPlayer();
        var menu=(TerminalMenu)open(h,3,pl);
        insert(h,3,new ItemStack(Items.OAK_LOG).setHoverName(net.minecraft.network.chat.Component.literal("Gift")));
        h.assertTrue("missing".equals(menu.execute(pl,TerminalMenu.CRAFT,0,0,"minecraft:oak_planks")),"Named ingredient");
        insert(h,3,new ItemStack(Items.OAK_LOG));
        h.assertTrue("ordered".equals(menu.execute(pl,TerminalMenu.CRAFT,0,0,"minecraft:oak_planks")),"Ordering");
        h.runAtTickTime(10,()->{
            press(h,2,0);
            h.assertTrue(used(disk,0)==1,"Named item lost");
            h.assertItemEntityCountIs(Items.OAK_LOG,p(2),2,1);
            h.assertItemEntityNotPresent(Items.OAK_PLANKS,p(2),2);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void recipeRemainders(GameTestHelper h){
        power(h);place(h,2,"t1_assembler");put(h,3,"controller");
        var disk=drive(h,4,"item");
        var pl=h.makeMockSurvivalPlayer();
        var menu=(TerminalMenu)open(h,3,pl);
        for(int i=0;i<3;i++)insert(h,3,new ItemStack(Items.MILK_BUCKET));
        insert(h,3,new ItemStack(Items.WHEAT,3));insert(h,3,new ItemStack(Items.SUGAR,2));insert(h,3,new ItemStack(Items.EGG));
        String result=menu.execute(pl,TerminalMenu.CRAFT,0,0,"minecraft:cake");
        h.assertTrue("ordered".equals(result),"Cake order "+result);
        h.runAtTickTime(22,()->{
            int buckets=0,cakes=0;
            for(var entry:disk.getSlot(0).getItem().getTagElement("MTNO").getList("Entries",10)){
                var row=(CompoundTag)entry;
                var key=ItemStack.of(row.getCompound("Key"));
                if(key.is(Items.BUCKET))buckets+=row.getInt("Amount");
                if(key.is(Items.CAKE))cakes+=row.getInt("Amount");
            }
            h.assertTrue(cakes==1&&buckets==3,"Lost containers");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void terminalStock(GameTestHelper h){
        put(h,1,"controller");var disk=drive(h,2,"item");
        var pl=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-terminal"));
        var menu=(TerminalMenu)open(h,1,pl);
        var named=new ItemStack(Items.COPPER_INGOT,12).setHoverName(net.minecraft.network.chat.Component.literal("Marked"));
        insert(h,1,named);
        menu.broadcastChanges();
        int rev=menu.stockRevision();
        h.assertTrue(rev>0,"Missing initial snapshot");
        h.assertTrue(menu.execute(pl,TerminalMenu.ONE,0,rev,"")==null&&used(disk,0)==11,"Take one");
        var inv=pl.getInventory();
        h.assertTrue(inv.getItem(0).getCount()==1&&ItemStack.isSameItemSameTags(inv.getItem(0),named),"Missing tag");
        h.runAtTickTime(7,()->{
            menu.broadcastChanges();
            h.assertTrue(menu.stockRevision()==rev,"Row identity changed after a quantity update");
            for(int i=1;i<36;i++)inv.setItem(i,new ItemStack(Items.STONE,64));
            inv.getItem(0).setCount(62);
            h.assertTrue(menu.execute(pl,TerminalMenu.STACK,0,rev,"")==null&&used(disk,0)==9&&inv.getItem(0).getCount()==64,
                    "Partial withdrawal lost stock");
            h.assertTrue("inventory".equals(menu.execute(pl,TerminalMenu.ONE,0,rev,""))&&used(disk,0)==9,"Full inventory");
            insert(h,1,new ItemStack(Items.GOLD_INGOT));
        });
        h.runAtTickTime(14,()->{
            menu.broadcastChanges();
            h.assertTrue(menu.stockRevision()!=rev&&"changed".equals(menu.execute(pl,TerminalMenu.STACK,0,rev,"")),
                    "Stale stock selection accepted");
            h.assertTrue(used(disk,0)==10,"Stale selection changed the balance");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=460)
    public static void tenGlass(GameTestHelper h){
        power(h);var m=place(h,2,"t1_smelter");
        put(h,3,"fluid_pipe");put(h,4,"controller");var disk=drive(h,5,"fluid");
        m.setItem(0,new ItemStack(Items.SAND,10));
        h.runAtTickTime(399,()->{check(h,m,Items.GLASS,9);h.assertTrue(used(disk,0)==90,"Early award");});
        h.runAtTickTime(400,()->{
            check(h,m,Items.GLASS,10);
            var pl=h.makeMockSurvivalPlayer();var menu=(TerminalMenu)open(h,4,pl);
            h.assertTrue(used(disk,0)==100&&menu.execute(pl,TerminalMenu.XP_OUT,0,0,"")==null&&pl.totalExperience==1
                    &&used(disk,0)==0,"Expected 1 XP for ten glass");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void portableDrive(GameTestHelper h){
        put(h,1,"controller");
        var d=drive(h,2,"item");
        insert(h,1,new ItemStack(Items.DIAMOND,23));
        var cell=d.getSlot(0).remove(1);
        h.assertTrue(d.getSlot(0).getItem().isEmpty(),"Source slot still has a cell");
        h.assertTrue(cell.getCount()==1&&cell.getTagElement("MTNO")!=null&&cell.getTagElement("MTNO").getInt("Used")==23,
                "Extracted cell missing contents "+cell.serializeNBT());
        var inlet=h.getBlockEntity(p(1)).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
        h.assertTrue(!inlet.insertItem(0,cell,false).isEmpty(),"Accepted a cell without a drive slot");
        d.getSlot(15).set(ItemStack.of(cell.save(new CompoundTag())));
        h.assertTrue(!inlet.insertItem(0,new ItemStack(item("t1_item_cell")),false).isEmpty(),"Nested cell accepted");
        h.assertTrue(d.getSlot(0).getItem().isEmpty()&&used(d,15)==23,"Restored cell "+d.getSlot(15).getItem().serializeNBT());
        var node=h.getBlockEntity(p(2));node.load(node.saveWithoutMetadata());
        h.assertTrue(d.getSlot(0).getItem().isEmpty()&&used(d,15)==23,"Persistence after reinsertion");
        var entries=d.getSlot(15).getItem().getTagElement("MTNO").getList("Entries",10);
        h.assertTrue(entries.size()==1&&entries.getCompound(0).getInt("Amount")==23
                &&ItemStack.of(entries.getCompound(0).getCompound("Key")).is(Items.DIAMOND),"Wrong cell payload");
        h.getLevel().destroyBlock(h.absolutePos(p(2)),true);
        h.assertItemEntityCountIs(item("t1_item_cell"),p(2),2,1);
        h.assertItemEntityCountIs(item("drive"),p(2),2,1);
        h.assertItemEntityNotPresent(Items.DIAMOND,p(2),2);
        h.succeed();
    }
    private static int stock(AbstractContainerMenu drive,Item item){
        var root=drive.getSlot(0).getItem().getTagElement("MTNO");
        if(root==null)return 0;
        for(var tag:root.getList("Entries",10)){
            var row=(CompoundTag)tag;
            if(ItemStack.of(row.getCompound("Key")).is(item))return row.getInt("Amount");
        }
        return 0;
    }
    private static String request(GameTestHelper h,String id,boolean batch){
        var pl=h.makeMockSurvivalPlayer();
        var menu=(TerminalMenu)open(h,3,pl);
        return menu.execute(pl,batch?TerminalMenu.BATCH:TerminalMenu.CRAFT,0,0,id);
    }
    private static AbstractContainerMenu workshop(GameTestHelper h){
        power(h);place(h,2,"t1_assembler");put(h,3,"controller");
        return drive(h,4,"item");
    }
    @GameTest(template="empty")
    public static void torchFromLog(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.COAL));
        insert(h,3,new ItemStack(Items.OAK_LOG));
        h.assertTrue("ordered".equals(request(h,"minecraft:torch",false))&&used(d,0)==0,"No multi-step plan");
        h.runAtTickTime(25,()->{
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(59,()->h.assertTrue(used(d,0)==0,"Crafting too fast"));
        h.runAtTickTime(60,()->{
            h.assertTrue(stock(d,Items.TORCH)==4&&stock(d,Items.OAK_PLANKS)==2&&stock(d,Items.STICK)==3
                    &&used(d,0)==9,"Missing multi-stage surplus "+d.getSlot(0).getItem().getTag());
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=260)
    public static void batchSurplus(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.CHARCOAL,8));
        insert(h,3,new ItemStack(Items.BIRCH_LOG));
        String answer=request(h,"minecraft:torch",true);
        h.assertTrue("ordered".equals(answer),"Charcoal and birch "+answer);
        h.runAtTickTime(219,()->h.assertTrue(used(d,0)==0,"Batch should take 11 crafts"));
        h.runAtTickTime(220,()->{
            h.assertTrue(stock(d,Items.TORCH)==32&&used(d,0)==32,"Incorrect shared surplus");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void noCircularCraft(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.STICK,2));
        insert(h,3,new ItemStack(Items.ECHO_SHARD));
        insert(h,3,new ItemStack(Items.HEART_OF_THE_SEA));
        h.assertTrue(!"ordered".equals(request(h,"minecraft:stick",false)),"Used sticks to make their own planks");
        h.assertTrue(!"ordered".equals(request(h,"probe:self",false)),"Self loop");
        h.assertTrue(!"ordered".equals(request(h,"probe:cycle_b",false)),"Indirect cycle");
        h.assertTrue(used(d,0)==4&&!h.getBlockEntity(p(2)).saveWithoutMetadata().contains("Order"),"Reserved cyclic inputs");
        insert(h,3,new ItemStack(Items.DISC_FRAGMENT_5));
        h.assertTrue("ordered".equals(request(h,"probe:cycle_b",false)),"Valid alternate rejected");
        h.runAtTickTime(40,()->{
            h.assertTrue(stock(d,Items.HEART_OF_THE_SEA)==2&&used(d,0)==5,"Alternative did not use fresh material");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void stockedStickFirst(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.OAK_LOG));insert(h,3,new ItemStack(Items.STICK));
        insert(h,3,new ItemStack(Items.COAL));
        h.assertTrue("ordered".equals(request(h,"minecraft:torch",false)),"Direct torch");
        h.runAtTickTime(20,()->{
            h.assertTrue(stock(d,Items.TORCH)==4&&stock(d,Items.OAK_LOG)==1&&used(d,0)==5,"Unnecessary crafting");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void cancelRecursive(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.COAL,7));insert(h,3,new ItemStack(Items.OAK_LOG));
        h.assertTrue(!"ordered".equals(request(h,"minecraft:torch",true))&&used(d,0)==8,"Partial failure consumed resources");
        h.assertTrue("ordered".equals(request(h,"minecraft:torch",false))&&used(d,0)==6,"Single order failed");
        h.runAtTickTime(45,()->{
            press(h,2,0);
            h.assertItemEntityCountIs(Items.OAK_LOG,p(2),2,1);
            h.assertItemEntityCountIs(Items.COAL,p(2),2,1);
            h.assertItemEntityNotPresent(Items.STICK,p(2),2);
            h.assertItemEntityNotPresent(Items.TORCH,p(2),2);
            h.succeed();
        });
    }
    private static AbstractContainerMenu module(GameTestHelper h,String... machines){
        return poweredModule(h,0,machines);
    }
    private static AbstractContainerMenu poweredModule(GameTestHelper h,int c,String... machines){
        power(h,c);place(h,2,"basic_module");
        var menu=open(h,2,h.makeMockSurvivalPlayer());
        for(int i=0;i<machines.length;i++){
            var stack=new ItemStack(item(machines[i]));
            h.assertTrue(menu.getSlot(i+4).mayPlace(stack),"Machine rejected "+machines[i]);
            menu.getSlot(i+4).set(stack);
        }
        return menu;
    }
    @GameTest(template="empty",timeoutTicks=350)
    public static void compactFactory(GameTestHelper h){
        var menu=module(h,"t1_crusher","t1_smelter","t1_roller","t1_cutter");
        var c=(Container)h.getBlockEntity(p(2));
        h.assertTrue(!menu.getSlot(4).mayPlace(new ItemStack(item("basic_module"))),"Nested L1 module");
        h.assertTrue(!menu.getSlot(4).mayPlace(new ItemStack(Items.FURNACE)),"Non-MTNO machine");
        h.assertTrue(!menu.getSlot(8).mayPlace(new ItemStack(item("t1_crusher"))),"Machine in cell slot");
        h.assertTrue(c.canPlaceItem(0,new ItemStack(Items.RAW_IRON))&&!c.canPlaceItem(0,new ItemStack(Items.DIAMOND)),
                "Input filter");
        c.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(18,()->{
            h.assertTrue(!menu.getSlot(4).mayPickup(h.makeMockSurvivalPlayer()),"Uninstalled active machine");
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(41,()->h.assertTrue(c.getItem(3).isEmpty(),"Exported intermediate"));
        h.runAtTickTime(270,()->{
            check(h,c,item("iron_wire"),8);
            h.assertTrue(c.getItem(0).isEmpty(),"Duplicate raw input");
            h.assertTrue(h.getLevel().getServer().getFunctions().get(id("phase3")).isPresent(),"Missing phase3 kit");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=110)
    public static void modulePower(GameTestHelper h){
        module(h,"t1_crusher","t1_crusher");
        var c=(Container)h.getBlockEntity(p(2));
        c.setItem(0,new ItemStack(Items.RAW_IRON,2));
        h.runAtTickTime(79,()->h.assertTrue(c.getItem(3).isEmpty(),"Ignored shared power"));
        h.runAtTickTime(80,()->{check(h,c,item("iron_dust"),4);h.succeed();});
    }
    @GameTest(template="empty")
    public static void modulePorts(GameTestHelper h){
        module(h,"t1_cutter");press(h,2,16);
        var c=(Container)h.getBlockEntity(p(2));
        h.setBlock(p(3),Blocks.CHEST);
        c.setItem(0,new ItemStack(item("iron_plate")));
        h.runAtTickTime(25,()->{
            check(h,c,item("iron_rod"),2);press(h,2,LEFT,AUTO);
        });
        h.runAtTickTime(30,()->{
            h.assertTrue(c.getItem(3).isEmpty()&&((Container)h.getBlockEntity(p(3))).countItem(item("iron_rod"))==2,
                    "Module routing");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleStorage(GameTestHelper h){
        var menu=module(h,"t1_roller");
        menu.getSlot(8).set(new ItemStack(item("t1_item_cell")));
        for(int i=0;i<5;i++)press(h,2,24);
        var c=(Container)h.getBlockEntity(p(2));
        c.setItem(0,new ItemStack(Items.IRON_INGOT,2));
        h.runAtTickTime(45,()->{
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            h.assertTrue(c.getItem(3).isEmpty(),"Should retain all");
            press(h,2,26);check(h,c,item("iron_plate"),2);
            h.getLevel().destroyBlock(h.absolutePos(p(2)),true);
            h.assertItemEntityCountIs(item("t1_item_cell"),p(2),2,1);
            h.assertItemEntityCountIs(item("t1_roller"),p(2),2,1);
            h.assertItemEntityCountIs(item("iron_plate"),p(2),2,2);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleCancellation(GameTestHelper h){
        var menu=module(h,"t1_crusher");
        var c=(Container)h.getBlockEntity(p(2));
        c.setItem(0,new ItemStack(Items.RAW_IRON,4));
        h.runAtTickTime(12,()->{
            h.getLevel().destroyBlock(h.absolutePos(p(2)),true);
            h.assertItemEntityCountIs(Items.RAW_IRON,p(2),2,4);
            h.assertItemEntityCountIs(item("t1_crusher"),p(2),2,1);
            h.assertItemEntityCountIs(item("basic_module"),p(2),2,1);
            h.assertItemEntityNotPresent(item("iron_dust"),p(2),2);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleShiftAndSample(GameTestHelper h){
        var menu=module(h);
        var pl=h.makeMockSurvivalPlayer();
        menu=open(h,2,pl);
        pl.getInventory().setItem(9,new ItemStack(item("t1_smelter")));
        pl.getInventory().setItem(10,new ItemStack(item("t1_item_cell")));
        h.assertTrue(!menu.quickMoveStack(pl,16).isEmpty()&&menu.getSlot(4).getItem().is(item("t1_smelter")),"Shift install");
        h.assertTrue(!menu.quickMoveStack(pl,17).isEmpty()&&menu.getSlot(8).getItem().is(item("t1_item_cell")),"Shift cell");
        menu.setCarried(new ItemStack(Items.SAND));
        h.assertTrue(menu.clickMenuButton(pl,16)&&menu.getCarried().is(Items.SAND),"Sample consumed");
        menu.setCarried(ItemStack.EMPTY);
        pl.getInventory().setItem(9,new ItemStack(Items.SAND));
        h.assertTrue(!menu.quickMoveStack(pl,16).isEmpty()&&menu.getSlot(0).getItem().is(Items.SAND),"Shift sand");
        put(h,3,"fluid_pipe");
        h.runAtTickTime(41,()->{
            check(h,(Container)h.getBlockEntity(p(2)),Items.GLASS,1);
            h.assertTrue(fluid(h,3).drain(100,EXECUTE).getAmount()==10,"Virtual furnace XP");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleCycle(GameTestHelper h){
        var menu=module(h,"t1_crusher","t1_smelter");
        press(h,2,16);
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.IRON_INGOT));
        h.runAtTickTime(45,()->{
            h.assertTrue(c.getItem(0).is(Items.IRON_INGOT)&&c.getItem(3).isEmpty(),"Closed processing loop started");
            press(h,2,20);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleCellOverflow(GameTestHelper h){
        var menu=module(h,"t1_compressor");
        var extra=menu.getSlot(8);
        extra.set(new ItemStack(item("t1_item_cell")));
        var c=(Container)h.getBlockEntity(p(2));
        h.pullLever(p(1).above());
        for(int t=1;t<=65;t++)h.runAtTickTime(t,()->c.setItem(0,new ItemStack(Items.IRON_INGOT,64)));
        h.runAtTickTime(67,()->{
            var cell=extra.remove(1);
            h.assertTrue(cell.getTagElement("MTNO")!=null&&cell.getTagElement("MTNO").getInt("Used")==64,"Wrong expansion");
            var data=h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Rack").getList("Items",10);
            boolean full=false;
            for(var tag:data){
                var row=(CompoundTag)tag;
                if(row.getInt("Slot")==12)full=ItemStack.of(row).getTagElement("MTNO").getInt("Used")==4096;
            }
            h.assertTrue(full&&c.getItem(0).isEmpty(),"Base capacity should be 4096");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void torchFromBoards(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.COAL));
        insert(h,3,new ItemStack(Items.OAK_PLANKS,2));
        var pl=h.makeMockSurvivalPlayer();
        var t=(TerminalMenu)open(h,3,pl);
        h.assertTrue("ordered".equals(t.execute(pl,TerminalMenu.CRAFT,0,0,"minecraft:torch"))&&t.plannedCrafts()==2,
                "Expected two crafts");
        h.runAtTickTime(39,()->h.assertTrue(used(d,0)==0,"Early payout"));
        h.runAtTickTime(40,()->{
            h.assertTrue(stock(d,Items.TORCH)==4&&stock(d,Items.STICK)==3&&used(d,0)==7,"Board conversion");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void intermediateTap(GameTestHelper h){
        module(h,"t1_crusher","t1_smelter");press(h,2,24);
        var c=(Container)h.getBlockEntity(p(2));
        c.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(90,()->{
            check(h,c,item("iron_dust"),2);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void rackCancelPaused(GameTestHelper h){
        var menu=module(h,"t1_roller");
        var c=(Container)h.getBlockEntity(p(2));
        c.setItem(0,new ItemStack(Items.IRON_INGOT,2));
        h.runAtTickTime(10,()->{
            press(h,2,27);
            h.assertItemEntityCountIs(Items.IRON_INGOT,p(2),2,1);
            h.assertTrue(menu.getSlot(4).mayPickup(h.makeMockSurvivalPlayer()),"Cancel should unlock slot");
        });
        h.runAtTickTime(40,()->{
            h.assertTrue(c.getItem(3).isEmpty(),"Cancel restarted processing");
            press(h,2,25);
        });
        h.runAtTickTime(61,()->{check(h,c,item("iron_plate"),1);h.succeed();});
    }
    @GameTest(template="empty")
    public static void moduleDiscovery(GameTestHelper h){
        var world=h.getLevel();
        var block=ForgeRegistries.BLOCKS.getValue(id("basic_module"));
        var item=item("basic_module");
        h.assertTrue(item instanceof BlockItem b&&b.getBlock()==block&&block.asItem()==item,"Missing module block item");
        var tab=net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(id("machines"));
        h.assertTrue(tab!=null,"MTNO tab missing");
        var params=new CreativeModeTab.ItemDisplayParameters(world.enabledFeatures(),false,world.registryAccess());
        tab.buildContents(params);
        var list=new java.util.ArrayList<>(tab.getDisplayItems());
        int slot=-1;
        for(int i=0;i<list.size();i++)if(list.get(i).is(item))slot=i;
        System.out.println("MTNO TAB total="+list.size()+" module slot="+(slot+1)+" name="+item.getDescriptionId());
        h.assertTrue(slot>=0&&list.stream().filter(s->s.is(item)).count()==1,"Module absent from creative tab");
        h.assertTrue(tab.getSearchTabDisplayItems().stream().anyMatch(s->s.is(item)),"No creative search item");
        var pl=new net.minecraftforge.common.util.FakePlayer(world,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-crafting"));
        var table=new net.minecraft.world.inventory.TransientCraftingContainer(pl.inventoryMenu,3,3);
        table.setItem(1,new ItemStack(item("logic_circuit")));
        table.setItem(0,new ItemStack(item("machine_frame")));table.setItem(2,new ItemStack(item("machine_frame")));
        table.setItem(3,new ItemStack(item("basic_gear")));
        table.setItem(4,new ItemStack(item("controller")));
        table.setItem(5,new ItemStack(item("basic_gear")));
        table.setItem(7,new ItemStack(item("basic_casing")));
        var recipe=world.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,table,world).orElseThrow();
        h.assertTrue(recipe.assemble(table,world.registryAccess()).is(item),"Controller recipe conflict");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void moduleCommand(GameTestHelper h){
        var world=h.getLevel();
        var pl=new net.minecraftforge.common.util.FakePlayer(world,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-kit"));
        var source=pl.createCommandSourceStack().withPermission(4).withSuppressedOutput();
        var commands=world.getServer().getCommands();
        int given=commands.performPrefixedCommand(source,"give @s mtno:basic_module");
        h.assertTrue(given==1&&pl.getInventory().countItem(item("basic_module"))==1,"Direct /give failed "+given);
        pl.getInventory().clearContent();
        commands.performPrefixedCommand(source,"function mtno:phase3");
        h.assertTrue(pl.getInventory().countItem(item("basic_module"))==1&&pl.getInventory().countItem(item("t1_cutter"))==1,"Phase 3 kit failed");
        System.out.println("MTNO MODULE /give and phase3 kit OK");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=300)
    public static void oreBench(GameTestHelper h){
        var w=h.getLevel();
        var registry=w.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        var target=(net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration)registry.get(id("ore_bluestone")).config();
        var vanilla=(net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration)registry.get(new ResourceLocation("minecraft","ore_redstone")).config();
        h.assertTrue(target.size==8&&target.size==vanilla.size,"Bluestone should match redstone vein size");
        var origin=h.absolutePos(new BlockPos(4,4,4));
        var box=BlockPos.betweenClosedStream(origin.offset(-4,-4,-4),origin.offset(4,1,3)).map(BlockPos::immutable).toList();
        for(boolean deep:new boolean[]{false,true}){
            var host=(deep?Blocks.DEEPSLATE:Blocks.STONE).defaultBlockState();
            var ore=ForgeRegistries.BLOCKS.getValue(id(deep?"deepslate_bluestone_ore":"bluestone_ore"));
            for(var p:box)w.setBlock(p,host,2);
            int previous=0;
            for(int size:new int[]{7,target.size}){
                int total=0,valid=0,max=0;
                var cfg=size==target.size?target:new net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration(target.targetStates,size);
                var seeds=net.minecraft.util.RandomSource.create(1034567L);
                for(int attempt=0;attempt<512;attempt++){
                    var rng=net.minecraft.util.RandomSource.create(seeds.nextLong());
                    net.minecraft.world.level.levelgen.feature.Feature.ORE.place(cfg,w,w.getChunkSource().getGenerator(),rng,origin);
                    int n=0;
                    for(var p:box)if(!w.getBlockState(p).is(host.getBlock())){
                        h.assertTrue(w.getBlockState(p).is(ore),"Unexpected host substitution");
                        n++;w.setBlock(p,host,2);
                    }
                    if(n>0)valid++;total+=n;max=Math.max(n,max);
                }
                System.out.println("MTNO VEIN deep="+deep+" size="+size+" samples=512 nonempty="+valid+" total="+total+" max="+max);
                h.assertTrue(total>previous,"Vein size did not increase");previous=total;
            }
        }
        h.succeed();
    }
    private static ItemStack recipe(GameTestHelper h,ItemStack... items){
        var world=h.getLevel();
        var pl=new net.minecraftforge.common.util.FakePlayer(world,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-refit"));
        var c=new net.minecraft.world.inventory.TransientCraftingContainer(pl.inventoryMenu,3,3);
        for(int i=0;i<items.length;i++)c.setItem(i,items[i].copyWithCount(1));
        var r=world.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,c,world);
        return r.isEmpty()?ItemStack.EMPTY:r.get().assemble(c,world.registryAccess());
    }
    private static ItemStack nine(GameTestHelper h,ItemStack s){
        return recipe(h,java.util.Collections.nCopies(9,s).toArray(ItemStack[]::new));
    }
    @GameTest(template="empty")
    public static void kitCraft(GameTestHelper h){
        var m=new ItemStack(item("t1_crusher"));
        h.assertTrue(recipe(h,m,new ItemStack(item("tier_3_kit"))).isEmpty(),"Skipped tier");
        for(int i=2;i<=7;i++){
            m=recipe(h,m,new ItemStack(item("tier_"+i+"_kit")));
            h.assertTrue(m.is(item("t"+i+"_crusher"))&&!m.hasTag(),"Wrong tier "+i);
        }
        h.assertTrue(recipe(h,m,new ItemStack(item("tier_7_kit"))).isEmpty(),"T8");
        h.assertTrue(h.getLevel().getServer().getFunctions().get(id("phase4")).isPresent(),"Missing kit");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void nineLevels(GameTestHelper h){
        var m=new ItemStack(item("t1_roller"));
        for(int i=1;i<=9;i++){
            var next=nine(h,m);
            var split=recipe(h,next);
            h.assertTrue(split.getCount()==9&&ItemStack.isSameItemSameTags(split,m),"Split C"+i);
            h.assertTrue(next.is(item("t1_c"+i+"_roller"))&&!next.hasTag(),"Compress C"+i);
            m=next;
        }
        h.assertTrue(nine(h,m).isEmpty(),"C10");
        h.assertTrue(recipe(h,m,new ItemStack(item("tier_2_kit"))).isEmpty(),"Cheap kit bypass");
        var compressed=recipe(h,m,new ItemStack(item("c9_tier_2_kit")));
        h.assertTrue(compressed.is(item("t2_c9_roller"))&&!compressed.hasTag(),"T2 C9");
        var a=new ItemStack(item("t2_crusher"));
        h.assertTrue(recipe(h,a,a,a,a,a,a,a,a,new ItemStack(item("t1_crusher"))).isEmpty(),"Mixed tiers");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void gridCraft(GameTestHelper h){
        power(h);var c=place(h,2,"t1_assembler");press(h,2,0);
        var pl=h.makeMockSurvivalPlayer();var menu=open(h,2,pl);
        int[] grid={0,1,2,4,5,6,7,8,9};
        for(int i=0;i<9;i++){
            var s=menu.getSlot(grid[i]);
            h.assertTrue(s.isActive()&&s.x==12+18*(i%3)&&s.y==32+18*(i/3),"Grid position "+i);
            if(i!=4)s.set(new ItemStack(Items.OAK_PLANKS,2));
        }
        h.runAtTickTime(6,()->{
            h.assertTrue(c.getItem(0).getCount()==2&&!menu.clickMenuButton(pl,0),"Premature craft / hidden items");
            press(h,2,32);
            h.assertTrue(!menu.clickMenuButton(pl,32),"Double craft");
        });
        h.runAtTickTime(12,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(27,()->{
            check(h,c,Items.CHEST,1);
            for(int i=0;i<9;i++)if(i!=4)h.assertTrue(c.getItem(grid[i]).getCount()==1,"Grid cost");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void gridReturns(GameTestHelper h){
        power(h);var c=place(h,2,"t1_assembler");press(h,2,0);
        Item[] items={Items.MILK_BUCKET,Items.MILK_BUCKET,Items.MILK_BUCKET,Items.SUGAR,Items.EGG,Items.SUGAR,Items.WHEAT,Items.WHEAT,Items.WHEAT};
        for(int i=0;i<9;i++)c.setItem(i<3?i:i+1,new ItemStack(items[i]));
        press(h,2,32);
        h.runAtTickTime(10,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(21,()->{
            check(h,c,Items.CAKE,1);
            for(int i=0;i<3;i++)h.assertTrue(c.getItem(i).is(Items.BUCKET),"Missing bucket");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void gridRefit(GameTestHelper h){
        power(h);var c=place(h,2,"t1_assembler");press(h,2,0);
        c.setItem(0,new ItemStack(item("t1_c1_roller")));c.setItem(9,new ItemStack(item("c1_tier_2_kit")));
        press(h,2,32);
        h.runAtTickTime(21,()->{
            h.assertTrue(ItemStack.isSameItemSameTags(c.getItem(3),new ItemStack(item("t2_c1_roller"))),"Assembly refit");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void placedUpgrade(GameTestHelper h){
        power(h);var c=place(h,2,"t1_roller");c.setItem(0,new ItemStack(Items.IRON_INGOT));
        var pl=h.makeMockSurvivalPlayer();
        var pos=h.absolutePos(p(2));var w=h.getLevel();
        var hit=new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        h.runAtTickTime(10,()->{
            var be=h.getBlockEntity(p(2));
            var before=be.saveWithoutMetadata().getCompound("Processing");
            pl.setItemInHand(hand,new ItemStack(item("tier_3_kit")));
            w.getBlockState(pos).use(w,pl,hand,hit);
            h.assertTrue(!pl.getItemInHand(hand).isEmpty()&&!be.saveWithoutMetadata().contains("MTNOGrade"),"Wrong kit accepted");
            pl.setItemInHand(hand,new ItemStack(item("tier_2_kit")));
            w.getBlockState(pos).use(w,pl,hand,hit);
            var tag=be.saveWithoutMetadata();be.load(tag);
            h.assertTrue(pl.getItemInHand(hand).isEmpty()&&w.getBlockState(pos).is(Block.byItem(item("t2_roller")))&&!tag.contains("MTNOGrade")&&before.equals(tag.getCompound("Processing")),"Progress / kit");
        });
        h.runAtTickTime(15,()->{
            check(h,c,item("iron_plate"),1);
            var loot=Block.getDrops(w.getBlockState(pos),w,pos,h.getBlockEntity(p(2)),pl,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(loot.size()==1&&ItemStack.isSameItemSameTags(loot.get(0),new ItemStack(item("t2_roller"))),"Grade lost on break "+loot);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void parallelBatch(GameTestHelper h){
        power(h,1);var c=place(h,2,"t1_c1_crusher");
        c.setItem(0,new ItemStack(Items.RAW_IRON,10));
        h.runAtTickTime(20,()->{
            h.assertTrue(c.getItem(0).getCount()==1&&c.getItem(3).isEmpty(),"C1 should reserve exactly nine");
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(39,()->h.assertTrue(c.getItem(3).isEmpty(),"C1 shortened single duration"));
        h.runAtTickTime(40,()->check(h,c,item("iron_dust"),18));
        h.runAtTickTime(80,()->{check(h,c,item("iron_dust"),20);h.succeed();});
    }
    @GameTest(template="empty")
    public static void partialBatch(GameTestHelper h){
        power(h);var c=place(h,2,"t1_c9_crusher");
        c.setItem(0,new ItemStack(Items.RAW_IRON,64));
        c.setItem(3,new ItemStack(item("iron_dust"),62));
        h.runAtTickTime(40,()->{
            check(h,c,item("iron_dust"),64);
            h.assertTrue(c.getItem(0).getCount()==63,"C9 ignored free space");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleGrade(GameTestHelper h){
        var menu=poweredModule(h,2);
        menu.getSlot(4).set(new ItemStack(item("t2_c1_crusher")));
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.RAW_IRON,9));
        h.runAtTickTime(10,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(19,()->h.assertTrue(c.getItem(3).isEmpty(),"Early module"));
        h.runAtTickTime(20,()->{check(h,c,item("iron_dust"),18);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void cardsAndSpeed(GameTestHelper h){
        power(h,9);var c=place(h,2,"t7_roller");
        var pl=h.makeMockSurvivalPlayer();var menu=open(h,2,pl);
        pl.getInventory().setItem(9,new ItemStack(item("t7_speed_upgrade"),8));
        pl.getInventory().setItem(10,new ItemStack(item("t7_efficiency_upgrade"),8));
        menu.quickMoveStack(pl,12);menu.quickMoveStack(pl,13);
        h.assertTrue(c.getItem(10).getCount()==8&&c.getItem(11).getCount()==8&&!menu.getSlot(10).mayPlace(c.getItem(11)),"Dedicated card slots");
        c.setItem(0,new ItemStack(Items.IRON_INGOT,64));
        h.runAtTickTime(1,()->check(h,c,item("iron_plate"),12));
        h.runAtTickTime(5,()->{check(h,c,item("iron_plate"),64);h.succeed();});
    }
    @GameTest(template="empty")
    public static void autoSpeed(GameTestHelper h){
        power(h);var c=place(h,2,"t1_crusher");
        c.setItem(10,new ItemStack(item("t1_speed_upgrade"),8));
        c.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(40,()->{
            check(h,c,item("iron_dust"),2);
            press(h,2,33,34,35,36,37);
            var be=h.getBlockEntity(p(2));var tag=be.saveWithoutMetadata();
            h.assertTrue(tag.getBoolean("Manual")&&tag.getInt("SpeedLimit")==8&&tag.getInt("EcoLimit")==8,"Limits");
            be.load(tag);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=88)
    public static void fixedSpeed(GameTestHelper h){
        power(h);var c=place(h,2,"t1_crusher");press(h,2,33);
        c.setItem(10,new ItemStack(item("t1_speed_upgrade"),8));
        c.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(42,()->h.assertTrue(c.getItem(3).isEmpty(),"Ignored power shortfall"));
        h.runAtTickTime(43,()->{check(h,c,item("iron_dust"),2);h.succeed();});
    }
    @GameTest(template="empty")
    public static void stockKit(GameTestHelper h){
        place(h,1,"t1_c1_crusher");put(h,2,"controller");var disk=drive(h,3,"item");
        var pl=h.makeMockSurvivalPlayer();pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(item("tier_2_kit")));
        insert(h,2,new ItemStack(item("tier_2_kit"),8));
        var menu=open(h,1,pl);
        h.assertTrue(!menu.clickMenuButton(pl,38)&&used(disk,0)==8,"Partial debit");
        insert(h,2,new ItemStack(item("tier_2_kit")));
        h.assertTrue(menu.clickMenuButton(pl,38)&&used(disk,0)==0&&pl.getMainHandItem().getCount()==1,"Wrong cost");
        h.assertTrue(!menu.clickMenuButton(pl,38)&&h.getBlockEntity(p(1)).getBlockState().is(Block.byItem(item("t2_c1_crusher"))),"Repeated transaction");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void placementAndGridGuard(GameTestHelper h){
        var c=place(h,2,"t2_c1_assembler");
        var w=h.getLevel();var pos=h.absolutePos(p(2));var state=w.getBlockState(pos);
        var pl=h.makeMockSurvivalPlayer();
        state.getBlock().setPlacedBy(w,pos,state,pl,new ItemStack(item("t2_c1_assembler")));
        var menu=open(h,2,pl);
        h.assertTrue(menu.getSlot(9).isActive()&&menu.getSlot(9).mayPlace(new ItemStack(Items.OAK_LOG)),"Placement did not enable 3x3");
        c.setItem(9,new ItemStack(Items.OAK_LOG).setHoverName(net.minecraft.network.chat.Component.literal("Reserve")));
        h.assertTrue(!menu.clickMenuButton(pl,32)&&c.getItem(9).hasTag(),"Named input destroyed");
        c.setItem(9,new ItemStack(Items.OAK_LOG,9));c.setItem(3,new ItemStack(Items.OAK_PLANKS,63));
        h.assertTrue(!menu.clickMenuButton(pl,32)&&c.getItem(9).getCount()==9,"No room but debited");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void energyDebit(GameTestHelper h){
        power(h,1);put(h,2,"controller");var disk=drive(h,3,"power");
        h.runAtTickTime(4,()->{
            h.pullLever(p(1).above());
            h.assertTrue(used(disk,0)==144,"Compressed generator");
            var c=place(h,4,"t2_crusher");
            h.setBlock(p(2).south(),ForgeRegistries.BLOCKS.getValue(id("power_cable")));
            h.setBlock(p(3).south(),ForgeRegistries.BLOCKS.getValue(id("power_cable")));
            h.setBlock(p(4).south(),ForgeRegistries.BLOCKS.getValue(id("power_cable")));
            c.setItem(0,new ItemStack(Items.RAW_IRON));
            c.setItem(11,new ItemStack(item("t1_efficiency_upgrade"),8));
        });
        h.runAtTickTime(26,()->{
            check(h,(Container)h.getBlockEntity(p(4)),item("iron_dust"),2);
            h.assertTrue(used(disk,0)==17,"T2 with 8 T1 efficiency should debit 127 BE, remaining "+used(disk,0));h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void phaseFourKit(GameTestHelper h){
        var world=h.getLevel();
        var pl=new net.minecraftforge.common.util.FakePlayer(world,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-four"));
        world.getServer().getCommands().performPrefixedCommand(pl.createCommandSourceStack().withPermission(4).withSuppressedOutput(),"function mtno:phase4");
        h.assertTrue(pl.getInventory().countItem(item("t1_crusher"))==9&&pl.getInventory().countItem(item("tier_2_kit"))==10
            &&pl.getInventory().countItem(item("t1_speed_upgrade"))==8&&pl.getInventory().contains(new ItemStack(item("t1_c2_signal_generator"))),"Kit contents");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=145)
    public static void thirds(GameTestHelper h){
        power(h);
        for(int i=2;i<=4;i++)place(h,i,"t1_crusher").setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(119,()->h.assertTrue(((Container)h.getBlockEntity(p(2))).getItem(3).isEmpty(),"Early thirds"));
        h.runAtTickTime(120,()->{
            for(int i=2;i<=4;i++)check(h,(Container)h.getBlockEntity(p(i)),item("iron_dust"),2);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void fractionalSurplus(GameTestHelper h){
        power(h);put(h,2,"controller");var drive=drive(h,3,"power");
        var pos=p(2).south();
        h.setBlock(pos,ForgeRegistries.BLOCKS.getValue(id("t1_crusher")));
        var crusher=(Container)h.getBlockEntity(pos);
        crusher.setItem(11,new ItemStack(item("t1_efficiency_upgrade"),8));
        crusher.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(40,()->{
            check(h,crusher,item("iron_dust"),2);
            h.assertTrue(used(drive,0)==15,"Fractional surplus lost "+used(drive,0));h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleLargeBatch(GameTestHelper h){
        var menu=poweredModule(h,3);menu.getSlot(4).set(new ItemStack(item("t1_c2_crusher")));
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.RAW_IRON,64));c.setItem(1,new ItemStack(Items.RAW_IRON,17));
        h.runAtTickTime(10,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(40,()->{check(h,c,item("iron_dust"),64);c.removeItem(3,64);});
        h.runAtTickTime(42,()->{check(h,c,item("iron_dust"),64);c.removeItem(3,64);});
        h.runAtTickTime(44,()->{check(h,c,item("iron_dust"),34);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=400)
    public static void displayIndex(GameTestHelper h){
        var w=h.getLevel();
        var pl=new net.minecraftforge.common.util.FakePlayer(w,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"display-test"));
        var ids=new java.util.HashSet<ResourceLocation>();
        var counts=new java.util.TreeMap<String,Integer>();
        for(var card:com.oz_coden.mtno.forge.RecipeIndex.cards()){
            h.assertTrue(ids.add(card.id())&&(card.flow()!=null?!card.flow().outputs().isEmpty():!card.result().isEmpty()),"Duplicate or empty card "+card.id());
            counts.merge(card.group(),1,Integer::sum);
            if(!java.util.Set.of("pack","unpack","refit").contains(card.group()))continue;
            var grid=new net.minecraft.world.inventory.TransientCraftingContainer(pl.inventoryMenu,3,3);
            int i=0;
            for(ItemStack s:card.inputs())grid.setItem(i++,s.copy());
            var recipe=(net.minecraft.world.item.crafting.CraftingRecipe)w.getRecipeManager()
                    .byKey(id(card.id().getPath().replace("display/","grade/"))).orElseThrow();
            h.assertTrue(!card.result().hasTag()&&recipe.matches(grid,w)&&ItemStack.matches(recipe.assemble(grid,w.registryAccess()),card.result()),"JEI mismatch "+card.id());
        }
        System.out.println("MTNO DISPLAY "+counts);
        h.assertTrue(counts.size()==15&&counts.get("melter")==52&&counts.get("grower")==108&&counts.get("pack")==1440&&counts.get("unpack")==1440&&counts.get("refit")==1320&&ids.size()==4570,"Incomplete index "+counts);
        h.succeed();
    }
    @GameTest(template="empty")
    public static void compressedTier(GameTestHelper h){
        power(h);var c=place(h,2,"t1_c1_crusher");
        c.setItem(0,new ItemStack(Items.RAW_IRON));c.setItem(11,new ItemStack(item("t1_efficiency_upgrade"),2));
        press(h,2,LEFT,AUTO);
        var player=h.makeMockSurvivalPlayer();
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand,new ItemStack(item("c1_tier_2_kit")));
        var target=h.absolutePos(p(2));
        h.getLevel().getBlockState(target).use(h.getLevel(),player,hand,
                new net.minecraft.world.phys.BlockHitResult(target.getCenter(),Direction.UP,target,false));
        h.assertTrue(player.getItemInHand(hand).isEmpty(),"Direct compressed upgrade refused");
        h.runAtTickTime(3,()->{
            var pos=h.absolutePos(p(2));var state=h.getLevel().getBlockState(pos);
            var be=h.getBlockEntity(p(2));
            h.assertTrue(state.is(ForgeRegistries.BLOCKS.getValue(id("t2_c1_crusher"))),"Wrong compressed ID");
            h.assertTrue(c==be&&!be.saveWithoutMetadata().contains("MTNOGrade")
                    &&(be.saveWithoutMetadata().getInt("ItemPorts")&4096)!=0&&c.getItem(11).getCount()==2,"Lost BE / inventory");
            var loot=Block.getDrops(state,h.getLevel(),pos,be,null,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(loot.size()==1&&ItemStack.matches(loot.get(0),new ItemStack(item("t2_c1_crusher"))),"Lost compression "+loot);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void blockTiers(GameTestHelper h){
        int x=1;
        for(String key:java.util.List.of("crusher","smelter","roller","cutter","compressor","assembler","grower")){
            for(int t=1;t<=7;t++){
                String name="t"+t+"_"+key;
                h.assertTrue(item(name) instanceof BlockItem b&&b.getBlock()==ForgeRegistries.BLOCKS.getValue(id(name)),"Missing "+name);
            }
            place(h,x,"t7_"+key);
            var be=h.getBlockEntity(p(x++));
            h.assertTrue(be.getBlockState().is(Block.byItem(item("t7_"+key)))&&!be.saveWithoutMetadata().contains("MTNOGrade"),"Wrong T7 grade "+key);
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void creativeOrder(GameTestHelper h){
        var w=h.getLevel();
        var params=new CreativeModeTab.ItemDisplayParameters(w.enabledFeatures(),false,w.registryAccess());
        var seen=new java.util.HashSet<Item>();
        var order=net.minecraftforge.common.CreativeModeTabRegistry.getSortedCreativeModeTabs().stream()
                .map(net.minecraftforge.common.CreativeModeTabRegistry::getName)
                .filter(key->key.getNamespace().equals("mtno")).map(ResourceLocation::getPath).toList();
        h.assertTrue(order.equals(java.util.List.of("industry","storage","machines","growth","compressed")),"Tab order: "+order);
        for(String name:java.util.List.of("industry","storage","machines","growth","compressed")){
            var tab=net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(id(name));
            tab.buildContents(params);
            var entries=new java.util.ArrayList<>(tab.getDisplayItems());
            int size=switch(name){case "industry"->197;case "storage"->367;case "machines"->181;case "growth"->109;default->1440;};
            h.assertTrue(entries.size()==size&&tab.getSearchTabDisplayItems().size()==size,"Size: "+name+" "+entries.size());
            for(int i=0;i<entries.size();i++){
                var stack=entries.get(i);
                h.assertTrue(!stack.hasTag()&&seen.add(stack.getItem()),"Duplicate or tagged "+stack);
                if(name.equals("storage")&&i>=10&&i<360){
                    int row=i<45?i-10:(i-45)/9,c=i<45?0:(i-45)%9+1;
                    var type=java.util.List.of("item","power","fluid","heat","unified").get(row/7);
                    String key="t"+(row%7+1)+"_"+(c==0?"":"c"+c+"_")+type+"_cell";
                    h.assertTrue(stack.is(item(key)),"Cell order: "+i+" "+key);
                }
                if(!name.equals("compressed"))continue;
                int row=i/9, c=i%9+1;
                String key=row>=154?"c"+c+"_tier_"+(row-152)+"_kit":
                    "t"+(row%7+1)+"_c"+c+"_"+java.util.List.of("signal_generator","crusher","smelter","roller","cutter","compressor","assembler","grower","combustion_generator","solar_generator","hydro_generator","wind_generator","thermal_generator","bio_generator","xp_generator","melter","resistive_heater","washer","centrifuge","electrolyzer","chemical_reactor","distiller").get(row/7);
                h.assertTrue(stack.is(item(key)),"Wrong order: "+i+" expected "+key);
            }
        }
        for(var entry:ForgeRegistries.ITEMS.getEntries())if(entry.getKey().location().getNamespace().equals("mtno"))
            h.assertTrue(seen.contains(entry.getValue()),"Missing "+entry.getKey());
        System.out.println("MTNO CREATIVE "+seen.size()+" items across 5 tabs");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void terminalCompression(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(item("t1_crusher"),9));
        h.assertTrue("ordered".equals(request(h,"mtno:grade/pack/t1_crusher_0",false)),"Packing failed");
        h.runAtTickTime(21,()->{
            h.assertTrue(stock(d,item("t1_c1_crusher"))==1,"No packed output");
            insert(h,3,new ItemStack(item("c1_tier_2_kit")));
            h.assertTrue("ordered".equals(request(h,"mtno:grade/refit/t1_crusher_1",false)),"Refit failed");
        });
        h.runAtTickTime(42,()->{
            h.assertTrue(stock(d,item("t2_c1_crusher"))==1,"No upgraded output");
            h.assertTrue("ordered".equals(request(h,"mtno:grade/unpack/t2_crusher_0",false)),"Unpacking failed");
        });
        h.runAtTickTime(63,()->{
            h.assertTrue(stock(d,item("t2_crusher"))==9&&used(d,0)==9,"Incorrect round trip");
            h.succeed();
        });
    }
    private static long shared(AbstractContainerMenu d,String type){
        var tag=d.getSlot(0).getItem().getTagElement("MTNO");
        return tag==null?0:tag.getCompound(type).getLong("Used");
    }
    private static net.minecraftforge.fluids.FluidStack water(int n){
        return new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,n);
    }
    @GameTest(template="empty")
    public static void unifiedFour(GameTestHelper h){
        power(h);put(h,2,"unified_cable");put(h,3,"controller");
        var d=drive(h,4,"unified");
        var player=h.makeMockSurvivalPlayer();
        var terminal=(TerminalMenu)open(h,3,player);
        insert(h,2,new ItemStack(Items.IRON_INGOT,10));
        var pipe=fluid(h,2);
        h.assertTrue(pipe.fill(water(1234),SIMULATE)==1234&&shared(d,"FLUID")==0,"Simulated fill modified cell");
        h.assertTrue(pipe.fill(water(1234),EXECUTE)==1234,"Water");
        h.runAtTickTime(10,()->{
            h.pullLever(p(1).above());
            h.assertTrue(shared(d,"POWER")==40&&shared(d,"ITEM")==10&&shared(d,"FLUID")==1234,"Shared supply");
            h.assertTrue(pipe.fill(water(5000000),EXECUTE)==4096000-10000-1234-1250,"Overcommitted unified space");
            h.assertTrue("heat".equals(terminal.execute(player,TerminalMenu.HEAT,0,0,""))&&shared(d,"POWER")==40,"Legacy conversion");
            seedHeat(d,0,40,true);
            var old=d.getSlot(0).remove(1);
            h.assertTrue(pipe.drain(1,EXECUTE).isEmpty(),"Ghost fluid");
            d.getSlot(0).set(ItemStack.of(old.serializeNBT()));
            h.assertTrue(pipe.drain(999,EXECUTE).getAmount()==999,"Drain");
            var inlet=h.getBlockEntity(p(2)).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
            h.assertTrue(!inlet.insertItem(0,new ItemStack(Items.APPLE),false).isEmpty(),"Rounded 999 up");
            pipe.drain(1,EXECUTE);insert(h,2,new ItemStack(Items.APPLE));
            h.assertTrue(shared(d,"ITEM")==11&&shared(d,"HEAT")==40&&pipe.fill(water(1),EXECUTE)==0,"Wrong remaining capacity");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void unifiedBranches(GameTestHelper h){
        put(h,1,"fluid_pipe");put(h,2,"unified_cable");put(h,3,"controller");
        var d=drive(h,4,"unified","item","fluid");
        h.setBlock(p(2).south(),ForgeRegistries.BLOCKS.getValue(id("item_pipe")));
        insert(h,2,new ItemStack(Items.APPLE,5));
        h.assertTrue(fluid(h,1).fill(water(302),EXECUTE)==302&&used(d,2)==302&&used(d,1)==5&&!d.getSlot(0).getItem().hasTag(),"Dedicated preference");
        h.assertTrue(!h.getBlockEntity(p(1)).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.UP).isPresent(),"Item flow into fluid line");
        h.assertTrue(!h.getBlockEntity(p(2).south()).getCapability(ForgeCapabilities.FLUID_HANDLER,Direction.UP).isPresent(),"Fluid flow into item line");
        put(h,5,"controller");
        h.assertTrue(fluid(h,2).fill(water(1),EXECUTE)==0,"Controller conflict");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void unifiedFurnace(GameTestHelper h){
        power(h);put(h,2,"unified_cable");put(h,3,"controller");var d=drive(h,4,"unified");
        var pos=p(2).south();h.setBlock(pos,ForgeRegistries.BLOCKS.getValue(id("t1_smelter")));
        var player=h.makeMockSurvivalPlayer();var menu=(TerminalMenu)open(h,3,player);
        h.runAtTickTime(40,()->{
            h.pullLever(p(1).above());
            seedHeat(d,0,160,true);
            ((Container)h.getBlockEntity(pos)).setItem(0,new ItemStack(Items.SAND));
        });
        h.runAtTickTime(81,()->{
            check(h,(Container)h.getBlockEntity(pos),Items.GLASS,1);
            h.assertTrue(shared(d,"HEAT")==0&&shared(d,"POWER")==0&&shared(d,"FLUID")==10,"Heat/XP delta");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void cellCrafts(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"item");
        var base=new ItemStack(item("t1_item_cell"));
        var kit=new ItemStack(item("tier_2_kit"));
        var core=new ItemStack(item("integration_core"));
        var combined=recipe(h,base,new ItemStack(item("t1_power_cell")),new ItemStack(item("t1_fluid_cell")),new ItemStack(item("t1_heat_cell")),core);
        h.assertTrue(combined.is(item("t1_unified_cell")),"Unification");
        var cable=recipe(h,new ItemStack(item("item_pipe")),new ItemStack(item("power_cable")),new ItemStack(item("fluid_pipe")),new ItemStack(item("heat_conduit")),core);
        h.assertTrue(cable.is(item("unified_cable"))&&cable.getCount()==4,"Cable recipe");
        var c=nine(h,combined);
        h.assertTrue(c.is(item("t1_c1_unified_cell"))&&recipe(h,c).getCount()==9&&recipe(h,c,kit).isEmpty(),"Pack/unpack/kit bypass");
        h.assertTrue(recipe(h,c,new ItemStack(item("c1_tier_2_kit"))).is(item("t2_c1_unified_cell")),"Compressed upgrade");
        insert(h,1,new ItemStack(Items.APPLE));
        var full=d.getSlot(0).getItem();
        h.assertTrue(full.getMaxStackSize()==1&&recipe(h,full,kit).isEmpty()&&nine(h,full).isEmpty(),"Non-empty cell consumed");
        h.assertTrue(recipe(h,full,new ItemStack(item("t1_power_cell")),new ItemStack(item("t1_fluid_cell")),new ItemStack(item("t1_heat_cell")),core).isEmpty(),"Merge destroyed contents");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void hugeCell(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2);
        var cell=new ItemStack(item("t7_c9_unified_cell"));
        d.getSlot(0).set(cell);
        var tank=fluid(h,1);
        h.assertTrue(tank.fill(water(1),EXECUTE)==1,"Prime");
        var max=new java.math.BigInteger("101559956668416000");
        var n=max.subtract(java.math.BigInteger.valueOf(123));
        var stored=cell.getTagElement("MTNO").getCompound("FLUID");
        stored.putByteArray("Used",n.toByteArray());
        stored.getList("Entries",10).getCompound(0).putByteArray("Amount",n.toByteArray());
        h.assertTrue(tank.fill(water(124),EXECUTE)==123,"High-capacity boundary");
        var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        h.assertTrue(tank.drain(321,EXECUTE).getAmount()==321&&tank.fill(water(322),SIMULATE)==321,"Lost precision after load");
        h.assertTrue(tank.getTankCapacity(0)==Integer.MAX_VALUE&&tank.getFluidInTank(0).getAmount()==Integer.MAX_VALUE,"Forge bounds");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void cellShift(GameTestHelper h){
        put(h,1,"controller");put(h,2,"drive");
        var pl=h.makeMockSurvivalPlayer();var menu=open(h,2,pl);
        pl.getInventory().setItem(9,new ItemStack(item("t1_unified_cell"),20));
        menu.quickMoveStack(pl,16);
        for(int i=0;i<16;i++)h.assertTrue(menu.getSlot(i).getItem().getCount()==1,"Drive stacking");
        h.assertTrue(pl.getInventory().getItem(9).getCount()==4,"Shift remainder");
        var m=module(h);
        h.assertTrue(m.getSlot(8).mayPlace(new ItemStack(item("t7_c9_unified_cell"))),"Module rejected unified cell");
        h.succeed();
    }
    private static ItemStack seededCell(Item resource,long n){
        var cell=new ItemStack(item("t7_c9_unified_cell"));
        var section=new CompoundTag();var entry=new CompoundTag();var entries=new net.minecraft.nbt.ListTag();
        entry.put("Key",new ItemStack(resource).serializeNBT());entry.putLong("Amount",n);entries.add(entry);
        section.putLong("Used",n);section.put("Entries",entries);
        cell.getOrCreateTagElement("MTNO").put("ITEM",section);
        return cell;
    }
    @GameTest(template="empty")
    public static void numericModule(GameTestHelper h){
        var menu=poweredModule(h,9,"t1_c9_crusher");
        long raw=387420489L;
        menu.getSlot(8).set(seededCell(Items.RAW_IRON,raw));
        h.runAtTickTime(15,()->{
            var be=h.getBlockEntity(p(2));
            var save=be.saveWithoutMetadata();
            h.assertTrue(save.getCompound("Rack").getCompound("Lane0").getInt("Parallel")==raw,"Batch capped");
            be.load(save);
        });
        h.runAtTickTime(41,()->{
            var cell=menu.getSlot(8).getItem();
            var section=cell.getTagElement("MTNO").getCompound("ITEM");
            var row=section.getList("Entries",10).getCompound(0);
            check(h,(Container)h.getBlockEntity(p(2)),item("iron_dust"),64);
            long internal=0;
            var saved=h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Rack");
            for(var tag:saved.getList("Items",10)){
                var slot=(CompoundTag)tag;
                if(slot.getInt("Slot")==12){
                    var base=ItemStack.of(slot).getTagElement("MTNO");
                    internal=base.getLong("Used");
                    h.assertTrue(ItemStack.of(base.getList("Entries",10).getCompound(0).getCompound("Key")).is(item("iron_dust")),"Internal type");
                }
            }
            System.out.println("MTNO BULK "+raw+" -> "+internal+" + "+row.getLong("Amount")+" + 64");
            h.assertTrue(ItemStack.of(row.getCompound("Key")).is(item("iron_dust"))&&
                    row.getLong("Amount")+internal+64==raw*2,"Mass imbalance after reloading a large job "+section);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void numericCancel(GameTestHelper h){
        var menu=poweredModule(h,9,"t1_c9_crusher");
        menu.getSlot(8).set(seededCell(Items.RAW_IRON,387420489));
        h.runAtTickTime(5,()->{
            press(h,2,27);
            var pos=h.absolutePos(p(2));
            var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(pos).inflate(1.5),e->e.getItem().is(item("t1_item_cell")));
            h.assertTrue(drops.size()==1,"Unbounded recovery drops");
            var cell=drops.get(0).getItem().copy();var data=cell.getTagElement("MTNO");
            h.assertTrue(data.getLong("Used")==387420489&&data.getBoolean("Recovery"),"Lost refund");
            h.assertTrue(nine(h,cell).isEmpty(),"Recovered contents consumed");
            drops.get(0).discard();
            put(h,4,"controller");var d=drive(h,5);d.getSlot(0).set(cell);
            var port=h.getBlockEntity(p(4)).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
            h.assertTrue(!port.insertItem(0,new ItemStack(Items.COAL),false).isEmpty(),"Recovery accepted deposits");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void sameTickSharedCapacity(GameTestHelper h){
        power(h);put(h,2,"unified_cable");put(h,3,"controller");var d=drive(h,4,"unified");
        var side=p(2).south();
        h.setBlock(side,ForgeRegistries.BLOCKS.getValue(id("t1_smelter")));
        var smelter=(Container)h.getBlockEntity(side);
        smelter.setItem(0,new ItemStack(Items.SAND));
        h.assertTrue(fluid(h,2).fill(water(4095990),EXECUTE)==4095990,"Seed fluid");
        h.runAtTickTime(41,()->{
            h.assertTrue(shared(d,"FLUID")==4096000&&shared(d,"POWER")==0,"Power overwrote XP on final tick");
            check(h,smelter,Items.GLASS,1);h.succeed();
        });
    }
    private static void buttons(GameTestHelper h,Player p,AbstractContainerMenu menu,int... ids){
        for(int id:ids)h.assertTrue(menu.clickMenuButton(p,id),"Control refused "+id);
    }
    private static AbstractContainerMenu link(GameTestHelper h,Player p,int x,Item sample,int... ids){
        var menu=open(h,x,p);buttons(h,p,menu,40);
        menu.setCarried(new ItemStack(sample));
        buttons(h,p,menu,54);
        h.assertTrue(menu.getCarried().is(sample),"Sample consumed");
        menu.setCarried(ItemStack.EMPTY);
        buttons(h,p,menu,ids);
        return menu;
    }
    @GameTest(template="empty",timeoutTicks=78)
    public static void laneCards(GameTestHelper h){
        poweredModule(h,3,"t1_crusher","t1_smelter");
        var p=h.makeMockSurvivalPlayer();var m=open(h,2,p);
        h.assertTrue(!m.getSlot(52).isActive()&&!m.clickMenuButton(p,41),"Inactive page");
        buttons(h,p,m,40,42,45,49);
        h.assertTrue(!m.clickMenuButton(p,16)&&!m.clickMenuButton(p,20),"Recipe not locked");
        p.getInventory().setItem(9,new ItemStack(item("t1_speed_upgrade"),8));
        p.getInventory().setItem(10,new ItemStack(item("t1_efficiency_upgrade"),8));
        h.assertTrue(!m.quickMoveStack(p,16).isEmpty()&&!m.quickMoveStack(p,17).isEmpty(),"Card shift");
        h.assertTrue(m.getSlot(52).getItem().getCount()==8&&m.getSlot(53).getItem().getCount()==8
                &&!m.getSlot(52).mayPlace(m.getSlot(53).getItem()),"Wrong row/type");
        var c=(Container)h.getBlockEntity(p(2));
        c.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(32,()->{
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            h.assertTrue(!m.clickMenuButton(p,20)&&m.getSlot(52).getItem().getCount()==8,"Card or lock lost");
            h.assertTrue(c.getItem(3).isEmpty(),"Early output");
        });
        h.runAtTickTime(33,()->{
            press(h,2,26);check(h,c,item("iron_dust"),2);
            h.getLevel().destroyBlock(h.absolutePos(p(2)),true);
            h.assertItemEntityCountIs(item("t1_speed_upgrade"),p(2),2,8);
            h.assertItemEntityCountIs(item("t1_efficiency_upgrade"),p(2),2,8);h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void individualPause(GameTestHelper h){
        var m=poweredModule(h,2,"t1_roller","t1_crusher");var p=h.makeMockSurvivalPlayer();
        var screen=open(h,2,p);buttons(h,p,screen,40,41);
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.IRON_INGOT));
        c.setItem(1,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(42,()->{
            check(h,c,item("iron_dust"),2);c.removeItem(3,2);
            buttons(h,p,screen,41);
        });
        h.runAtTickTime(63,()->{check(h,c,item("iron_plate"),1);h.succeed();});
    }
    @GameTest(template="empty")
    public static void stockTarget(GameTestHelper h){
        power(h,3);place(h,2,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.RAW_IRON,30));
        var p=h.makeMockSurvivalPlayer();
        link(h,p,2,Items.RAW_IRON,62,59,61,56);
        h.runAtTickTime(12,()->{
            var be=h.getBlockEntity(p(2));var tag=be.saveWithoutMetadata();
            h.assertTrue(stock(d,Items.RAW_IRON)==25,"Wrong reservation "+tag.getCompound("StockLink"));
            be.load(tag);
        });
        h.runAtTickTime(42,()->{
            h.assertTrue(stock(d,item("iron_dust"))==10&&stock(d,Items.RAW_IRON)==25,"Goal exceeded");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void stockRace(GameTestHelper h){
        power(h,3);place(h,2,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        put(h,5,"unified_cable");place(h,6,"t1_c1_crusher");
        for(int x=3;x<=5;x++)h.setBlock(p(x).south(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        insert(h,3,new ItemStack(Items.RAW_IRON,30));
        for(int x:new int[]{2,6})link(h,h.makeMockSurvivalPlayer(),x,Items.RAW_IRON,62,59,59,56);
        h.runAtTickTime(43,()->{
            h.assertTrue(stock(d,item("iron_dust"))==20&&stock(d,Items.RAW_IRON)==20,"Double reservation");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void stockGate(GameTestHelper h){
        power(h,3);place(h,2,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        h.setBlock(p(1).above(),Blocks.REDSTONE_BLOCK);
        h.assertTrue(!h.getLevel().hasNeighborSignal(h.absolutePos(p(2))),"Gate wired high at start");
        insert(h,3,new ItemStack(Items.RAW_IRON,15));
        link(h,h.makeMockSurvivalPlayer(),2,Items.RAW_IRON,62,61,57,56);
        h.runAtTickTime(4,()->{
            h.assertTrue(stock(d,Items.RAW_IRON)==15,"Signal ignored");
            h.setBlock(p(2).above(),Blocks.REDSTONE_BLOCK);
        });
        h.runAtTickTime(48,()->{
            h.assertTrue(stock(d,Items.RAW_IRON)==10&&stock(d,item("iron_dust"))==10,"Reserve violated");
            insert(h,3,new ItemStack(Items.RAW_IRON,3));
        });
        h.runAtTickTime(50,()->{h.assertTrue(stock(d,Items.RAW_IRON)==10,"Item mutation did not wake machine");h.succeed();});
    }
    @GameTest(template="empty")
    public static void stockOffline(GameTestHelper h){
        power(h,3);place(h,2,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.RAW_IRON,9));link(h,h.makeMockSurvivalPlayer(),2,Items.RAW_IRON,56);
        h.runAtTickTime(10,()->h.setBlock(p(3),Blocks.AIR));
        h.runAtTickTime(44,()->{
            var be=h.getBlockEntity(p(2));var tag=be.saveWithoutMetadata();be.load(tag);
            h.assertTrue(tag.getCompound("StockLink").getBoolean("Done")&&used(d,0)==0,"No pending delivery");
            put(h,3,"controller");
        });
        h.runAtTickTime(69,()->{
            h.assertTrue(stock(d,item("iron_dust"))==18&&used(d,0)==18,"Lost or duplicate delivery");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void stockCycle(GameTestHelper h){
        power(h,2);place(h,2,"t1_crusher");put(h,3,"controller");var d=drive(h,4,"item");place(h,5,"t1_smelter");
        insert(h,3,new ItemStack(Items.IRON_INGOT,4));insert(h,3,new ItemStack(item("iron_dust"),4));
        link(h,h.makeMockSurvivalPlayer(),2,Items.IRON_INGOT,56);
        link(h,h.makeMockSurvivalPlayer(),5,item("iron_dust"),56);
        h.runAtTickTime(9,()->{h.assertTrue(used(d,0)==8,"Circular work was started");h.succeed();});
    }
    @GameTest(template="empty")
    public static void stockPhysical(GameTestHelper h){
        power(h,2);var c=place(h,2,"t1_c1_roller");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.IRON_INGOT,12));
        link(h,h.makeMockSurvivalPlayer(),2,Items.IRON_INGOT,62,61,56,56,56,56);
        h.runAtTickTime(30,()->{
            h.assertTrue(stock(d,Items.IRON_INGOT)==10&&stock(d,item("iron_plate"))==2&&c.isEmpty(),"Physical I/O unbalanced");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void stockNumeric(GameTestHelper h){
        power(h,9);place(h,2,"t1_c9_crusher");put(h,3,"controller");var d=drive(h,4);
        d.getSlot(0).set(seededCell(Items.RAW_IRON,387420489));
        link(h,h.makeMockSurvivalPlayer(),2,Items.RAW_IRON,56);
        h.runAtTickTime(42,()->{
            h.assertTrue(shared(d,"ITEM")==774840978L,"Incorrect direct C9 output "+shared(d,"ITEM"));
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void stockCancel(GameTestHelper h){
        // Ejected stacks can slide off the small platform before the second assertion.
        for(int y=2;y<=4;y++)for(int x=0;x<=5;x++)for(int z=0;z<=6;z++)
            if(x==0||x==5||z==0||z==6)h.setBlock(new BlockPos(x,y,z),Blocks.GLASS);
        for(int x=0;x<=5;x++)for(int z=0;z<=6;z++)h.setBlock(new BlockPos(x,1,z),Blocks.STONE);
        power(h,3);place(h,2,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.RAW_IRON,9));
        var p=h.makeMockSurvivalPlayer();var m=link(h,p,2,Items.RAW_IRON,56);
        h.runAtTickTime(8,()->{
            buttons(h,p,m,64,64);h.assertItemEntityCountIs(Items.RAW_IRON,p(2),4,9);
        });
        h.runAtTickTime(45,()->{
            h.assertTrue(used(d,0)==0,"Cancelled batch delivered");
            h.assertItemEntityCountIs(Items.RAW_IRON,p(2),4,9);h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void stockModule(GameTestHelper h){
        poweredModule(h,3,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.RAW_IRON,15));var p=h.makeMockSurvivalPlayer();
        var m=open(h,2,p);buttons(h,p,m,40,40,62,61,56,56,56);
        h.runAtTickTime(56,()->{
            h.assertTrue(stock(d,Items.RAW_IRON)==10&&stock(d,item("iron_dust"))==10,"Module routing failed");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void automationKit(GameTestHelper h){
        var world=h.getLevel();
        var pl=new net.minecraftforge.common.util.FakePlayer(world,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-link"));
        world.getServer().getCommands().performPrefixedCommand(pl.createCommandSourceStack().withPermission(4).withSuppressedOutput(),"function mtno:phase55");
        var inv=pl.getInventory();
        h.assertTrue(inv.countItem(item("basic_module"))==1&&inv.countItem(item("t1_c1_crusher"))==2
                &&inv.countItem(item("t1_speed_upgrade"))==32&&inv.countItem(item("t1_efficiency_upgrade"))==32
                &&inv.countItem(Items.RAW_IRON)==128&&inv.countItem(item("t2_unified_cell"))==1,"Phase 5.5 kit");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=130)
    public static void stockCompressed(GameTestHelper h){
        power(h,2);var c=place(h,2,"t1_c1_compressor");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.IRON_INGOT,64));insert(h,3,new ItemStack(Items.IRON_INGOT,44));
        link(h,h.makeMockSurvivalPlayer(),2,Items.IRON_INGOT,62,59,56,56,56,56);
        h.runAtTickTime(100,()->{
            h.assertTrue(stock(d,Items.IRON_INGOT)==18&&stock(d,Items.IRON_BLOCK)==10&&c.isEmpty(),"Stuck on partial stack");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void growthKit(GameTestHelper h){
        var w=h.getLevel();
        var p=new net.minecraftforge.common.util.FakePlayer(w,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-grow"));
        w.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(),"function mtno:phase6");
        var inv=p.getInventory();
        h.assertTrue(inv.countItem(item("t1_grower"))==4&&inv.countItem(item("raw_iron_core"))==2
                &&inv.countItem(item("gunpowder_core"))==1&&inv.countItem(item("t3_unified_cell"))==1,"Growth kit failed");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void allCores(GameTestHelper h){
        var w=h.getLevel();
        var p=new net.minecraftforge.common.util.FakePlayer(w,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-cores"));
        var seen=new java.util.HashSet<Item>();
        for(var card:com.oz_coden.mtno.forge.RecipeIndex.cards()){
            if(!card.group().equals("grower"))continue;
            var core=card.inputs().get(0);var sample=card.result();
            var grid=new net.minecraft.world.inventory.TransientCraftingContainer(p.inventoryMenu,3,3);
            for(int i:new int[]{1,3,5,7})grid.setItem(i,sample.copy());
            grid.setItem(4,new ItemStack(item("growth_base")));
            var recipe=w.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,grid,w).orElseThrow();
            h.assertTrue(ItemStack.matches(recipe.assemble(grid,w.registryAccess()),core)&&seen.add(core.getItem())
                    &&core.getMaxStackSize()==1,"Growth mismatch "+card.id());
        }
        h.assertTrue(seen.size()==108,"Missing core");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=445)
    public static void growCrop(GameTestHelper h){
        power(h);var c=place(h,2,"t1_grower");var p=h.makeMockSurvivalPlayer();var m=open(h,2,p);
        h.assertTrue(!m.getSlot(0).mayPlace(new ItemStack(Items.WHEAT)),"Normal input accepted");
        p.getInventory().setItem(9,new ItemStack(item("wheat_core")));
        h.assertTrue(!m.quickMoveStack(p,12).isEmpty()&&c.getItem(0).is(item("wheat_core")),"Core shift");
        h.runAtTickTime(49,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(199,()->h.assertTrue(c.getItem(3).isEmpty(),"Early crop"));
        h.runAtTickTime(200,()->check(h,c,Items.WHEAT,1));
        h.runAtTickTime(400,()->{check(h,c,Items.WHEAT,2);h.assertTrue(c.getItem(0).is(item("wheat_core")),"Core consumed");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=287)
    public static void growSwap(GameTestHelper h){
        power(h,2);var c=place(h,2,"t2_grower");c.setItem(0,new ItemStack(item("wheat_core")));
        h.runAtTickTime(42,()->c.setItem(0,new ItemStack(item("gunpowder_core"))));
        h.runAtTickTime(241,()->h.assertTrue(c.getItem(3).isEmpty(),"Transferred progress"));
        h.runAtTickTime(242,()->{check(h,c,Items.GUNPOWDER,1);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=270)
    public static void growPower(GameTestHelper h){
        place(h,1,"t1_signal_generator");var c=place(h,2,"t1_grower");
        c.setItem(0,new ItemStack(item("wheat_core")));
        h.runAtTickTime(25,()->h.setBlock(p(1).above(),Blocks.REDSTONE_BLOCK));
        h.runAtTickTime(224,()->h.assertTrue(c.getItem(3).isEmpty(),"No-power progress"));
        h.runAtTickTime(225,()->{check(h,c,Items.WHEAT,1);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=257)
    public static void growDirect(GameTestHelper h){
        power(h,3);var c=place(h,2,"t2_c1_grower");put(h,3,"controller");var d=drive(h,4,"item");
        c.setItem(0,new ItemStack(item("raw_iron_core")));press(h,2,40,59,59,59,56);
        h.runAtTickTime(31,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(199,()->h.assertTrue(used(d,0)==0,"Early direct output"));
        h.runAtTickTime(212,()->{h.assertTrue(stock(d,Items.RAW_IRON)==3&&c.getItem(3).isEmpty(),"Target not respected");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=246)
    public static void growNumeric(GameTestHelper h){
        power(h,9);var c=place(h,2,"t1_c9_grower");put(h,3,"controller");var d=drive(h,4);
        d.getSlot(0).set(new ItemStack(item("t7_c9_unified_cell")));
        c.setItem(0,new ItemStack(item("wheat_core")));press(h,2,40,56);
        h.runAtTickTime(201,()->{h.assertTrue(shared(d,"ITEM")==387420489L,"Numeric growth mismatch "+shared(d,"ITEM"));h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=239)
    public static void growLine(GameTestHelper h){
        var m=poweredModule(h,3,"t3_grower","t2_crusher","t2_smelter","t2_roller");var p=h.makeMockSurvivalPlayer();
        h.assertTrue(m.getSlot(60).isActive()&&!m.getSlot(61).isActive(),"Wrong row");
        m.getSlot(60).set(new ItemStack(item("raw_iron_core")));
        h.assertTrue(!m.getSlot(4).mayPickup(p),"Uninstalled loaded grower");
        h.runAtTickTime(32,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(194,()->{
            check(h,(Container)h.getBlockEntity(p(2)),item("iron_plate"),2);
            h.assertTrue(m.getSlot(60).getItem().is(item("raw_iron_core")),"Core lost");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=702)
    public static void growLaneCards(GameTestHelper h){
        poweredModule(h,3,"t1_grower","t1_grower");var p=h.makeMockSurvivalPlayer();var m=open(h,2,p);
        p.getInventory().setItem(9,new ItemStack(item("ender_pearl_core")));
        h.assertTrue(!m.quickMoveStack(p,16).isEmpty()&&m.getSlot(60).getItem().is(item("ender_pearl_core")),"Shift core");
        buttons(h,p,m,40,49);
        h.assertTrue(!m.getSlot(60).mayPickup(p),"Ignored lock");
        m.getSlot(52).set(new ItemStack(item("t1_speed_upgrade"),8));
        h.runAtTickTime(656,()->h.assertTrue(m.getSlot(3).getItem().isEmpty(),"Early pearl"));
        h.runAtTickTime(657,()->{check(h,(Container)h.getBlockEntity(p(2)),Items.ENDER_PEARL,1);
            h.getLevel().destroyBlock(h.absolutePos(p(2)),true);
            h.assertItemEntityCountIs(item("ender_pearl_core"),p(2),2,1);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=62)
    public static void growLateCore(GameTestHelper h){
        power(h,3);var c=place(h,2,"t7_grower");put(h,3,"controller");var d=drive(h,4,"item");
        press(h,2,40,56);
        h.runAtTickTime(10,()->{h.assertTrue(used(d,0)==0,"Empty growth");c.setItem(0,new ItemStack(item("bluestone_dust_core")));});
        h.runAtTickTime(17,()->{h.assertTrue(stock(d,item("bluestone_dust"))==1,"No direct bluestone");c.removeItem(0,1);});
        h.runAtTickTime(40,()->{h.assertTrue(used(d,0)==1,"Missing core still producing");h.succeed();});
    }

    @GameTest(template="empty",timeoutTicks=64)
    public static void growthBackpressure(GameTestHelper h){
        power(h,3);var c=place(h,2,"t7_c1_grower");
        c.setItem(0,new ItemStack(item("raw_iron_core")));c.setItem(3,new ItemStack(Items.RAW_IRON,63));
        h.runAtTickTime(12,()->{
            check(h,c,Items.RAW_IRON,64);
            h.assertTrue(!h.getBlockEntity(p(2)).saveWithoutMetadata().contains("Processing"),"Queued output despite full slot");
            c.removeItem(3,64);
        });
        h.runAtTickTime(19,()->{check(h,c,Items.RAW_IRON,9);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=105)
    public static void growthDisconnect(GameTestHelper h){
        power(h,3);var c=place(h,2,"t7_grower");put(h,3,"controller");var d=drive(h,4,"item");
        c.setItem(0,new ItemStack(item("diamond_core")));press(h,2,40,56);
        h.runAtTickTime(5,()->h.setBlock(p(3),Blocks.AIR));
        h.runAtTickTime(30,()->{
            c.removeItem(0,1);
            h.assertTrue(h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("StockLink").getBoolean("Done"),"Pending gem cleared");
            put(h,3,"controller");
        });
        h.runAtTickTime(60,()->{
            h.assertTrue(stock(d,Items.DIAMOND)==1&&used(d,0)==1,"Pending gem lost or duplicated");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=171)
    public static void growthCoreRemoval(GameTestHelper h){
        var m=poweredModule(h,3,"t2_grower");
        m.getSlot(60).set(new ItemStack(item("wheat_core")));
        h.runAtTickTime(25,()->m.getSlot(60).set(ItemStack.EMPTY));
        h.runAtTickTime(26,()->{
            h.assertTrue(m.getSlot(4).mayPickup(h.makeMockSurvivalPlayer()),"Machine trapped without core");
            m.getSlot(60).set(new ItemStack(item("carrot_core")));
        });
        h.runAtTickTime(125,()->h.assertTrue(m.getSlot(3).getItem().isEmpty(),"Partial progress leaked"));
        h.runAtTickTime(126,()->{check(h,(Container)h.getBlockEntity(p(2)),Items.CARROT,1);h.succeed();});
    }
    private static CompoundTag bufferData(GameTestHelper h){
        return h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Rack");
    }
    private static long internalUsed(GameTestHelper h){
        for(var tag:bufferData(h).getList("Items",10)){
            var slot=(CompoundTag)tag;
            if(slot.getInt("Slot")==12){
                var data=ItemStack.of(slot).getTagElement("MTNO");
                return data==null?0:data.getLong("Used");
            }
        }
        return 0;
    }
    private static AbstractContainerMenu rapidIron(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c4_grower","t1_crusher","t1_smelter","t1_roller");
        m.getSlot(60).set(new ItemStack(item("raw_iron_core")));
        return m;
    }
    private static AbstractContainerMenu wheatBuffer(GameTestHelper h){
        var m=poweredModule(h,9,"t1_c4_grower");
        m.getSlot(60).set(new ItemStack(item("wheat_core")));
        press(h,2,24,24,24,24,24);
        return m;
    }
    @GameTest(template="empty",timeoutTicks=675)
    public static void bufferThroughput(GameTestHelper h){
        var m=rapidIron(h);
        h.runAtTickTime(50,()->{
            var lane=bufferData(h).getCompound("Lane0");
            h.assertTrue(lane.getInt("Parallel")==1024&&lane.getLong("Reserved")==1024,"No fair reservation "+lane);
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(630,()->{
            var out=m.getSlot(3).getItem();
            System.out.println("MTNO PHASE65 630t "+out+" stored "+internalUsed(h));
            h.assertTrue(out.is(item("iron_plate"))&&out.getCount()>=2,"C4 stalled "+out);h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void bufferExtraCell(GameTestHelper h){
        var m=rapidIron(h);m.getSlot(8).set(new ItemStack(item("t1_item_cell")));
        h.runAtTickTime(5,()->{
            var lane=bufferData(h).getCompound("Lane0");
            h.assertTrue(lane.getInt("Parallel")==1280,"Cell not included "+lane);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=293)
    public static void bufferButtons(GameTestHelper h){
        wheatBuffer(h);
        var p=h.makeMockSurvivalPlayer();var menu=open(h,2,p);
        h.assertTrue(!menu.clickMenuButton(p,65),"Wrong page");
        buttons(h,p,menu,40,40,40,65,69,85);
        h.runAtTickTime(40,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(210,()->{
            var lane=bufferData(h).getCompound("Lane0");
            h.assertTrue(lane.getLong("Quota")==513&&internalUsed(h)==513,"Quota ignored "+lane+" "+internalUsed(h));
            buttons(h,p,menu,65);
            h.assertTrue(bufferData(h).getCompound("Lane0").getLong("Quota")==-1,"Uncapped mode");
            buttons(h,p,menu,65);
            h.assertTrue(bufferData(h).getCompound("Lane0").getLong("Quota")==0,"Auto mode");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=293)
    public static void bufferDisconnect(GameTestHelper h){
        wheatBuffer(h);put(h,3,"controller");var d=drive(h,4,"item");
        d.getSlot(0).set(new ItemStack(item("t4_item_cell")));
        press(h,2,40,40,40,65,77);
        h.runAtTickTime(25,()->h.setBlock(p(3),net.minecraft.world.level.block.Blocks.AIR));
        h.runAtTickTime(210,()->{
            var lane=bufferData(h).getCompound("Lane0");
            h.assertTrue(lane.getLong("Remaining")==5537&&internalUsed(h)==1024&&used(d,0)==0,"Wrong remainder "+lane);
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());put(h,3,"controller");
        });
        h.runAtTickTime(245,()->{
            h.assertTrue(stock(d,Items.WHEAT)==5537&&internalUsed(h)==1024,"Reconnection lost or doubled output "+stock(d,Items.WHEAT));h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=465)
    public static void bufferFullDrive(GameTestHelper h){
        wheatBuffer(h);put(h,3,"controller");var d=drive(h,4,"item");
        press(h,2,40,40,40,65,77);
        h.runAtTickTime(420,()->{
            h.assertTrue(stock(d,Items.WHEAT)==1024&&internalUsed(h)==1024&&!bufferData(h).getCompound("Lane0").contains("Parallel"),"Full drive overrun "+stock(d,Items.WHEAT));h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=293)
    public static void bufferSharedOutput(GameTestHelper h){
        var m=poweredModule(h,9,"t1_c4_grower","t1_c4_grower");
        for(int i=60;i<62;i++)m.getSlot(i).set(new ItemStack(item("wheat_core")));
        press(h,2,24,24,24,24,24);
        h.runAtTickTime(210,()->{
            h.assertTrue(internalUsed(h)==2048,"Duplicate reservation "+internalUsed(h));h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void bufferKit(GameTestHelper h){
        var w=h.getLevel();
        var p=new net.minecraftforge.common.util.FakePlayer(w,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-buffer"));
        w.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(),"function mtno:phase65");
        var inv=p.getInventory();
        h.assertTrue(inv.countItem(item("t1_c4_grower"))==2&&inv.countItem(item("t3_item_cell"))==2
                &&inv.countItem(item("storage_meter"))==1,"Buffer kit failed");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=293)
    public static void bufferCancelPartial(GameTestHelper h){
        wheatBuffer(h);put(h,3,"controller");var d=drive(h,4,"item");
        d.getSlot(0).set(new ItemStack(item("t4_item_cell")));
        press(h,2,40,40,40,65,77);
        h.runAtTickTime(15,()->h.setBlock(p(3),net.minecraft.world.level.block.Blocks.AIR));
        h.runAtTickTime(210,()->{
            press(h,2,27);
            var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(h.absolutePos(p(2))).inflate(1.5),e->e.getItem().is(item("t1_item_cell")));
            h.assertTrue(drops.size()==1&&internalUsed(h)==1024,"Wrong number of recovery cells");
            var data=drops.get(0).getItem().getTagElement("MTNO");
            h.assertTrue(data.getLong("Used")==5537&&data.getBoolean("Recovery")&&
                    ItemStack.of(data.getList("Entries",10).getCompound(0).getCompound("Key")).is(Items.WHEAT),"Wrong refund");
            drops.get(0).discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=275)
    public static void bufferShrink(GameTestHelper h){
        wheatBuffer(h);put(h,3,"controller");var d=drive(h,4,"item");
        d.getSlot(0).set(new ItemStack(item("t3_item_cell")));
        h.runAtTickTime(205,()->{
            h.assertTrue(internalUsed(h)==4096&&used(d,0)==0,"Unexpected export");
            press(h,2,40,40,40,65);
        });
        h.runAtTickTime(215,()->{
            h.assertTrue(internalUsed(h)==4096&&used(d,0)==0,"Lost existing stock");
            press(h,2,40,40,40,77);
        });
        h.runAtTickTime(230,()->{
            h.assertTrue(internalUsed(h)==1024&&stock(d,Items.WHEAT)==3072,"Excess not sent");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=675)
    public static void bufferExpansion(GameTestHelper h){
        var m=rapidIron(h);
        press(h,2,40,40,40,65,65);
        h.runAtTickTime(25,()->{
            var lane=bufferData(h).getCompound("Lane0");
            h.assertTrue(lane.getInt("Parallel")==4095,"No room for crusher expansion "+lane);
        });
        h.runAtTickTime(490,()->{
            var lane=bufferData(h).getCompound("Lane2");
            h.assertTrue(lane.getLong("Reserved")==1,"Smelter lost its slot "+lane);
        });
        h.runAtTickTime(630,()->{
            var out=m.getSlot(3).getItem();
            h.assertTrue(out.is(item("iron_plate"))&&out.getCount()>=2,"Expansion stalled "+out);h.succeed();
        });
    }
    private static TerminalMenu board(GameTestHelper h,Player player,int x){
        var m=(TerminalMenu)open(h,x,player);
        h.assertTrue(m.execute(player,TerminalMenu.WATCH,0,0,"")==null,"Factory view failed");
        return m;
    }
    private static void factoryEdit(GameTestHelper h,TerminalMenu m,Player player,Item product,int operation,long value){
        String message=m.execute(player,operation,Item.getId(product),m.factoryRevision(),Long.toString(value));
        h.assertTrue("saved".equals(message),"Edit rejected "+message+" "+product);
    }
    @GameTest(template="empty",timeoutTicks=1245)
    public static void factoryLine(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c1_grower","t1_c1_crusher","t1_c1_smelter","t1_c1_roller");
        m.getSlot(60).set(new ItemStack(item("raw_iron_core")));
        press(h,2,40,40,53);
        put(h,3,"controller");var d=drive(h,4,"item");
        put(h,5,"basic_module");var m2=open(h,5,h.makeMockSurvivalPlayer());
        m2.getSlot(4).set(new ItemStack(item("t1_c1_cutter")));
        press(h,5,40,40,53);
        place(h,6,"t1_c4_signal_generator");h.setBlock(p(6).above(),Blocks.REDSTONE_BLOCK);
        var player=h.makeMockSurvivalPlayer();var b=board(h,player,3);var wire=item("iron_wire");
        factoryEdit(h,b,player,wire,TerminalMenu.GOAL,32);
        h.runAtTickTime(45,()->{
            var tag=bufferData(h).getCompound("Lane0");
            h.assertTrue(tag.getInt("Parallel")==4,"Expected just four raw iron "+tag);
            for(int i:new int[]{2,3,5}){
                var be=h.getBlockEntity(p(i));be.load(be.saveWithoutMetadata());
            }
        });
        h.runAtTickTime(590,()->{
            System.out.println("MTNO FACTORY 590t "+stock(d,wire)+" wire, "+used(d,0)+" SU");
            h.assertTrue(stock(d,wire)==32&&used(d,0)==32,"Wrong wire stock "+d.getSlot(0).getItem().getTag());
            var pl=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"factory-take"));
            var t=(TerminalMenu)open(h,3,pl);t.broadcastChanges();
            for(int n=0;n<8;n++)h.assertTrue(t.execute(pl,TerminalMenu.ONE,0,t.stockRevision(),"")==null,"Withdraw");
            h.assertTrue(stock(d,wire)==24,"Incorrect stock after withdrawal");
        });
        h.runAtTickTime(1200,()->{
            h.assertTrue(stock(d,wire)==32,"No replenishment "+stock(d,wire));
            h.assertTrue("READY".equals(board(h,player,3).factoryState(wire)),"Incorrect goal state");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=200)
    public static void factoryPriority(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c1_roller","t1_c1_compressor");
        press(h,2,40,40,53);
        put(h,3,"controller");var d=drive(h,4,"item");insert(h,3,new ItemStack(Items.IRON_INGOT,9));
        var player=h.makeMockSurvivalPlayer();var b=board(h,player,3);var plate=item("iron_plate");
        factoryEdit(h,b,player,plate,TerminalMenu.GOAL,9);
        factoryEdit(h,b,player,Items.IRON_BLOCK,TerminalMenu.GOAL,1);
        factoryEdit(h,b,player,Items.IRON_BLOCK,TerminalMenu.PRIORITY,0);
        h.runAtTickTime(100,()->{
            h.assertTrue(stock(d,Items.IRON_BLOCK)==1&&stock(d,plate)==0,"Goal priority ignored");
            h.assertTrue("MISSING".equals(board(h,player,3).factoryState(plate)),"Missing material not reported");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=180)
    public static void factoryManagedMachine(GameTestHelper h){
        power(h,4);place(h,2,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.RAW_IRON,20));
        var player=h.makeMockSurvivalPlayer();
        link(h,player,2,Items.RAW_IRON,53);var b=board(h,player,3);
        var dust=item("iron_dust");int stale=b.factoryRevision();
        factoryEdit(h,b,player,dust,TerminalMenu.GOAL,9);
        h.assertTrue("changed".equals(b.execute(player,TerminalMenu.DELETE,Item.getId(dust),stale,"")),"Stale delete accepted");
        factoryEdit(h,b,player,dust,TerminalMenu.PAUSE,0);
        h.runAtTickTime(25,()->{
            h.assertTrue(stock(d,Items.RAW_IRON)==20,"Paused goal issued work");
            factoryEdit(h,b,player,dust,TerminalMenu.PAUSE,0);
        });
        h.runAtTickTime(100,()->{
            h.assertTrue(stock(d,dust)==10&&stock(d,Items.RAW_IRON)==15,"Wrong batch rounding "+stock(d,dust));
            factoryEdit(h,b,player,dust,TerminalMenu.DELETE,0);
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=130)
    public static void factoryLoop(GameTestHelper h){
        poweredModule(h,4,"t1_crusher","t1_smelter");
        var player=h.makeMockSurvivalPlayer();var m=open(h,2,player);m.setCarried(new ItemStack(Items.IRON_INGOT));
        h.assertTrue(m.clickMenuButton(player,16),"Crusher selection");m.setCarried(ItemStack.EMPTY);
        press(h,2,40,40,53);put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.IRON_INGOT,10));
        var b=board(h,player,3);var dust=item("iron_dust");
        factoryEdit(h,b,player,dust,TerminalMenu.GOAL,8);
        h.runAtTickTime(90,()->{
            h.assertTrue(stock(d,Items.IRON_INGOT)==10&&"CYCLE".equals(board(h,player,3).factoryState(dust)),"Cycle started");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void factoryAccess(GameTestHelper h){
        power(h,4);place(h,2,"t1_roller");put(h,3,"controller");drive(h,4,"item");
        var pl=h.makeMockSurvivalPlayer();var b=board(h,pl,3);
        h.assertTrue("changed".equals(b.execute(pl,TerminalMenu.GOAL,Item.getId(Items.DIAMOND),b.factoryRevision(),"64")),"Forged recipe");
        h.assertTrue(b.factoryState(item("iron_plate")).isEmpty(),"Unmanaged roller participating");
        link(h,pl,2,Items.IRON_INGOT,53);b=board(h,pl,3);
        for(String value:new String[]{"0","-2","9223372036854775808","bad"}){
            h.assertTrue("amount".equals(b.execute(pl,TerminalMenu.GOAL,Item.getId(item("iron_plate")),b.factoryRevision(),value)),"Invalid goal");
        }
        put(h,5,"controller");
        h.assertTrue("network".equals(b.execute(pl,TerminalMenu.GOAL,Item.getId(item("iron_plate")),b.factoryRevision(),"1")),"Ambiguous controller");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void factoryKit(GameTestHelper h){
        var w=h.getLevel();var player=new net.minecraftforge.common.util.FakePlayer(w,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"factory-kit"));
        w.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(),"function mtno:phase7");
        var inv=player.getInventory();
        h.assertTrue(inv.countItem(item("basic_module"))==2&&inv.countItem(item("iron_wire"))==1&&inv.countItem(item("t1_c1_cutter"))==1,"Factory kit incomplete");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=305)
    public static void factoryParallel(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c1_grower","t1_c1_grower");
        for(int i:new int[]{60,61})m.getSlot(i).set(new ItemStack(item("wheat_core")));
        press(h,2,40,40,53);put(h,3,"controller");var d=drive(h,4,"item");
        var player=h.makeMockSurvivalPlayer();var b=board(h,player,3);
        factoryEdit(h,b,player,Items.WHEAT,TerminalMenu.GOAL,12);
        h.runAtTickTime(25,()->{
            var tag=bufferData(h);
            h.assertTrue(tag.getCompound("Lane0").getInt("Parallel")==9&&tag.getCompound("Lane1").getInt("Parallel")==3,"Parallel oversubscription");
            factoryEdit(h,b,player,Items.WHEAT,TerminalMenu.PAUSE,0);
        });
        h.runAtTickTime(260,()->{
            h.assertTrue(stock(d,Items.WHEAT)==12&&"PAUSED".equals(board(h,player,3).factoryState(Items.WHEAT)),"In-flight work lost when paused");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=335)
    public static void factoryReconnect(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c1_grower");
        m.getSlot(60).set(new ItemStack(item("wheat_core")));
        press(h,2,40,40,53);put(h,3,"unified_cable");put(h,4,"controller");var d=drive(h,5,"item");
        var player=h.makeMockSurvivalPlayer();var b=board(h,player,4);
        factoryEdit(h,b,player,Items.WHEAT,TerminalMenu.GOAL,9);
        h.runAtTickTime(25,()->h.setBlock(p(3),Blocks.AIR));
        h.runAtTickTime(230,()->{
            h.assertTrue(used(d,0)==0&&bufferData(h).getCompound("Lane0").getLong("Remaining")==9,"Detached output leaked");
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());put(h,3,"unified_cable");
        });
        h.runAtTickTime(290,()->{
            h.assertTrue(stock(d,Items.WHEAT)==9&&!bufferData(h).getCompound("Lane0").contains("Parallel"),"Reconnection double booking");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=200)
    public static void factoryGate(GameTestHelper h){
        power(h,4);place(h,2,"t1_c1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        h.setBlock(p(1).above(),Blocks.REDSTONE_BLOCK);
        h.assertTrue(!h.getLevel().hasNeighborSignal(h.absolutePos(p(2))),"Initial signal high");
        insert(h,3,new ItemStack(Items.RAW_IRON,8));var pl=h.makeMockSurvivalPlayer();
        link(h,pl,2,Items.RAW_IRON,53,57);
        var b=board(h,pl,3);var dust=item("iron_dust");factoryEdit(h,b,pl,dust,TerminalMenu.GOAL,16);
        h.runAtTickTime(40,()->{
            String state=board(h,pl,3).factoryState(dust);
            h.assertTrue(stock(d,Items.RAW_IRON)==8&&"SIGNAL".equals(state),"Gate stock "+stock(d,Items.RAW_IRON)+" state "+state);
            h.setBlock(p(2).above(),Blocks.REDSTONE_BLOCK);
        });
        h.runAtTickTime(135,()->{
            h.assertTrue(stock(d,dust)==16&&used(d,0)==16,"Signal did not enable work");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=140)
    public static void factoryNoPower(GameTestHelper h){
        place(h,2,"t1_crusher");put(h,3,"controller");var d=drive(h,4,"item");
        insert(h,3,new ItemStack(Items.RAW_IRON,2));var pl=h.makeMockSurvivalPlayer();
        link(h,pl,2,Items.RAW_IRON,53);
        var b=board(h,pl,3);var dust=item("iron_dust");factoryEdit(h,b,pl,dust,TerminalMenu.GOAL,2);
        h.runAtTickTime(30,()->{
            h.assertTrue(stock(d,Items.RAW_IRON)==1&&"POWER".equals(board(h,pl,3).factoryState(dust)),"Power status");
            power(h,3);
        });
        h.runAtTickTime(105,()->{
            h.assertTrue(stock(d,dust)==2&&stock(d,Items.RAW_IRON)==1,"Wrong restart");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=285)
    public static void factoryLarge(GameTestHelper h){
        power(h,9);var c=place(h,2,"t1_c9_grower");
        c.setItem(0,new ItemStack(item("wheat_core")));press(h,2,40,53);
        put(h,3,"controller");var d=drive(h,4);d.getSlot(0).set(new ItemStack(item("t7_c9_unified_cell")));
        var pl=h.makeMockSurvivalPlayer();var b=board(h,pl,3);
        factoryEdit(h,b,pl,Items.WHEAT,TerminalMenu.GOAL,387420489);
        h.runAtTickTime(240,()->{
            h.assertTrue(shared(d,"ITEM")==387420489,"Compressed target or count overflow");h.succeed();
        });
    }
    private static final net.minecraft.world.InteractionHand MAIN=net.minecraft.world.InteractionHand.MAIN_HAND;
    private static final net.minecraft.world.InteractionHand OFF=net.minecraft.world.InteractionHand.OFF_HAND;
    private static void pairAt(GameTestHelper h,Player player,BlockPos target){
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(target),Direction.UP,target,false);
        player.setShiftKeyDown(true);
        var ctx=new net.minecraft.world.item.context.UseOnContext(player,MAIN,hit);
        h.assertTrue(player.getMainHandItem().getItem().onItemUseFirst(player.getMainHandItem(),ctx).consumesAction(),"Pair interaction");
        player.setShiftKeyDown(false);
    }
    private static Player remote(GameTestHelper h,int controller,int... relays){
        var pl=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"mtno-wireless"));
        pl.setItemInHand(MAIN,new ItemStack(item("wireless_terminal")));
        pairAt(h,pl,h.absolutePos(p(controller)));
        for(int x:relays)pairAt(h,pl,h.absolutePos(p(x)));
        return pl;
    }
    private static TerminalMenu openRemote(GameTestHelper h,Player player){
        player.setPos(35000,110,35000);
        player.getMainHandItem().getItem().use(player.level(),player,MAIN);
        h.assertTrue(player.containerMenu instanceof TerminalMenu,"No remote terminal");
        return (TerminalMenu)player.containerMenu;
    }
    @GameTest(template="empty")
    public static void wirelessHandset(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"item");
        var pl=remote(h,1);var t=openRemote(h,pl);
        h.assertTrue(t.stillValid(pl),"Range limit");
        t.setCarried(new ItemStack(Items.APPLE,7));
        h.assertTrue(t.execute(pl,TerminalMenu.DEPOSIT,0,0,"")==null&&stock(d,Items.APPLE)==7,"Remote insert");
        t.broadcastChanges();
        h.assertTrue(t.execute(pl,TerminalMenu.ONE,0,t.stockRevision(),"")==null&&stock(d,Items.APPLE)==6,"Remote take");
        var handset=pl.getMainHandItem();
        pl.setItemInHand(MAIN,ItemStack.EMPTY);
        h.assertTrue(!t.stillValid(pl)&&"network".equals(t.execute(pl,TerminalMenu.ONE,0,t.stockRevision(),"")),"Handset no longer held");
        pl.setItemInHand(MAIN,handset);
        var be=h.getBlockEntity(p(1));be.load(be.saveWithoutMetadata());
        h.assertTrue(t.stillValid(pl),"Pairing lost on load");
        h.setBlock(p(1),Blocks.AIR);put(h,1,"controller");
        h.assertTrue(!t.stillValid(pl),"Stale controller");
        var other=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"old-link"));
        other.setItemInHand(MAIN,handset.copy());handset.getItem().use(h.getLevel(),other,MAIN);
        h.assertTrue(!(other.containerMenu instanceof TerminalMenu),"Replaced controller inherited old link");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=125)
    public static void wirelessRefill(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"item");
        insert(h,1,new ItemStack(Items.TORCH,64));insert(h,1,new ItemStack(Items.TORCH,24));
        var pl=remote(h,1);var device=pl.getMainHandItem();
        pl.setItemInHand(OFF,new ItemStack(Items.TORCH,2));pl.setShiftKeyDown(true);
        device.getItem().use(h.getLevel(),pl,MAIN);pl.setShiftKeyDown(false);
        h.onEachTick(()->device.getItem().inventoryTick(device,h.getLevel(),pl,0,true));
        h.runAtTickTime(28,()->{
            h.assertTrue(stock(d,Items.TORCH)==26,"Offhand not counted "+stock(d,Items.TORCH));
            pl.setItemInHand(OFF,ItemStack.EMPTY);
        });
        h.runAtTickTime(54,()->{
            h.assertTrue(stock(d,Items.TORCH)==24&&pl.getInventory().countItem(Items.TORCH)==64,"Top-up");
            pl.setShiftKeyDown(true);device.getItem().use(h.getLevel(),pl,MAIN);pl.setShiftKeyDown(false);
            pl.getInventory().setItem(1,ItemStack.EMPTY);
        });
        h.runAtTickTime(84,()->{
            h.assertTrue(stock(d,Items.TORCH)==24&&pl.getInventory().countItem(Items.TORCH)==0,"Disable refill");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=130)
    public static void wirelessPower(GameTestHelper h){
        power(h);put(h,2,"controller");var d=drive(h,3,"item","power");
        put(h,5,"wireless_relay");var crusher=place(h,6,"t1_crusher");
        var pl=remote(h,2,5);crusher.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(32,()->h.assertTrue(crusher.getItem(3).isEmpty(),"Power counted twice"));
        h.runAtTickTime(48,()->{
            check(h,crusher,item("iron_dust"),2);
            insert(h,5,new ItemStack(Items.COAL,8));
            h.assertTrue(stock(d,Items.COAL)==8,"Remote input");
            var relay=h.getBlockEntity(p(5));relay.load(relay.saveWithoutMetadata());
            crusher.setItem(0,new ItemStack(Items.RAW_IRON));
        });
        h.runAtTickTime(95,()->{
            check(h,crusher,item("iron_dust"),4);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=180)
    public static void wirelessFactory(GameTestHelper h){
        power(h,4);put(h,2,"controller");var d=drive(h,3,"item");
        put(h,5,"wireless_relay");place(h,6,"t1_c1_crusher");
        var pl=remote(h,2,5);
        insert(h,2,new ItemStack(Items.RAW_IRON,7));
        link(h,h.makeMockSurvivalPlayer(),6,Items.RAW_IRON,53);
        var t=openRemote(h,pl);t.execute(pl,TerminalMenu.WATCH,0,0,"");t.broadcastChanges();
        factoryEdit(h,t,pl,item("iron_dust"),TerminalMenu.GOAL,10);
        h.runAtTickTime(100,()->{
            h.assertTrue(stock(d,item("iron_dust"))==10&&stock(d,Items.RAW_IRON)==2,"Factory delivery");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void wirelessTank(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"fluid");put(h,5,"wireless_relay");
        remote(h,1,5);
        var water=new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000);
        h.assertTrue(fluid(h,5).fill(water,SIMULATE)==1000&&used(d,0)==0,"Simulated fill");
        h.assertTrue(fluid(h,5).fill(water,EXECUTE)==1000&&used(d,0)==1000,"Relay fill");
        h.assertTrue(fluid(h,1).drain(250,EXECUTE).getAmount()==250&&used(d,0)==750,"Anchor drain");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void wirelessConflict(GameTestHelper h){
        put(h,1,"controller");var a=drive(h,2,"item");put(h,4,"wireless_relay");put(h,5,"controller");var b=drive(h,6,"item");
        var pl=remote(h,1,4);var t=openRemote(h,pl);
        t.setCarried(new ItemStack(Items.APPLE,2));
        h.assertTrue("network".equals(t.execute(pl,TerminalMenu.DEPOSIT,0,0,""))&&used(a,0)==0&&used(b,0)==0,"Merged unrelated storage");
        pairAt(h,pl,h.absolutePos(p(5)));pairAt(h,pl,h.absolutePos(p(4)));
        insert(h,4,new ItemStack(Items.APPLE,3));
        h.assertTrue(stock(b,Items.APPLE)==3&&used(a,0)==0,"Wrong rebound controller");h.succeed();
    }
    @GameTest(template="empty")
    public static void wirelessKit(GameTestHelper h){
        var w=h.getLevel();var pl=new net.minecraftforge.common.util.FakePlayer(w,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"wireless-kit"));
        w.getServer().getCommands().performPrefixedCommand(pl.createCommandSourceStack().withPermission(4).withSuppressedOutput(),"function mtno:phase75");
        var inv=pl.getInventory();
        h.assertTrue(inv.countItem(item("wireless_terminal"))==1&&inv.countItem(item("wireless_relay"))==6,"Wireless kit");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=420)
    public static void wirelessDimensions(GameTestHelper h){
        power(h,4);put(h,2,"controller");var d=drive(h,3,"item");
        var handset=remote(h,2).getMainHandItem().copy();
        var other=h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(other!=null,"No Nether test dimension");
        // The test fixture alone loads its distant pad. MTNO never issues tickets.
        var relay=new BlockPos(4100,97,4100);var mill=relay.east();
        int x=relay.getX()>>4,z=relay.getZ()>>4;
        other.setChunkForced(x,z,true);
        var pl=new net.minecraftforge.common.util.FakePlayer(other,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"radio-nether"));
        pl.setItemInHand(MAIN,handset);
        h.runAtTickTime(100,()->{
            h.assertTrue(other.shouldTickBlocksAt(relay),"Nether fixture not ticking");
            other.setBlockAndUpdate(relay,Block.byItem(item("wireless_relay")).defaultBlockState());
            other.setBlockAndUpdate(mill,Block.byItem(item("t1_c1_crusher")).defaultBlockState());
            pairAt(h,pl,relay);
            var worker=other.getBlockEntity(mill);
            pl.setPos(mill.getX()+.5,mill.getY()+1,mill.getZ()+.5);
            var m=((MenuProvider)worker).createMenu(2,pl.getInventory(),pl);
            buttons(h,pl,m,40);m.setCarried(new ItemStack(Items.RAW_IRON));buttons(h,pl,m,54,53);m.setCarried(ItemStack.EMPTY);
            var t=openRemote(h,pl);
            t.setCarried(new ItemStack(Items.RAW_IRON,8));
            h.assertTrue(t.execute(pl,TerminalMenu.DEPOSIT,0,0,"")==null&&stock(d,Items.RAW_IRON)==8,"Cross-dimension deposit");
            t.execute(pl,TerminalMenu.WATCH,0,0,"");t.broadcastChanges();
            factoryEdit(h,t,pl,item("iron_dust"),TerminalMenu.GOAL,12);
        });
        h.runAtTickTime(125,()->{
            var worker=other.getBlockEntity(mill);var saved=worker.saveWithoutMetadata();worker.load(saved);
            var route=saved.getCompound("StockLink");
            h.assertTrue(route.getString("SourceDimension").equals("minecraft:overworld")&&route.getInt("Count")==6,"Cross-world reservation "+route);
        });
        h.runAtTickTime(230,()->{
            int dust=stock(d,item("iron_dust")),raw=stock(d,Items.RAW_IRON);
            System.out.println("MTNO RADIO Nether crusher, overworld drive "+dust+" dust, "+raw+" raw");
            other.setBlockAndUpdate(mill,Blocks.AIR.defaultBlockState());
            other.setBlockAndUpdate(relay,Blocks.AIR.defaultBlockState());
            other.setChunkForced(x,z,false);
            h.assertTrue(dust==12&&raw==2,"Cross-dimension factory, delivery or power failed");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=150)
    public static void wirelessDedup(GameTestHelper h){
        power(h);put(h,2,"controller");var d=drive(h,3,"power");
        put(h,5,"wireless_relay");put(h,6,"wireless_relay");remote(h,2,5,6);
        int[] before={0};
        h.runAtTickTime(10,()->before[0]=used(d,0));
        h.runAtTickTime(70,()->{
            h.assertTrue(used(d,0)-before[0]==240,"Repeated generator or cell "+(used(d,0)-before[0]));h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=130)
    public static void wirelessFullInventory(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"item");insert(h,1,new ItemStack(Items.TORCH,32));
        var pl=remote(h,1);var device=pl.getMainHandItem();
        for(int i=1;i<36;i++)pl.getInventory().setItem(i,new ItemStack(Items.COAL,64));
        pl.setItemInHand(OFF,new ItemStack(Items.TORCH));pl.setShiftKeyDown(true);
        device.getItem().use(h.getLevel(),pl,MAIN);pl.setShiftKeyDown(false);pl.setItemInHand(OFF,ItemStack.EMPTY);
        h.onEachTick(()->device.getItem().inventoryTick(device,h.getLevel(),pl,0,true));
        h.runAtTickTime(35,()->{
            h.assertTrue(stock(d,Items.TORCH)==32,"Full inventory ate stock");
            h.setBlock(p(1),Blocks.AIR);put(h,1,"controller");pl.getInventory().setItem(1,ItemStack.EMPTY);
        });
        h.runAtTickTime(65,()->{h.assertTrue(stock(d,Items.TORCH)==32,"Replaced warehouse leaked stock");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=140)
    public static void wirelessCraft(GameTestHelper h){
        power(h);put(h,2,"controller");var d=drive(h,3,"item");
        put(h,5,"wireless_relay");place(h,6,"t1_assembler");
        insert(h,2,new ItemStack(Items.COPPER_INGOT,2));insert(h,2,new ItemStack(item("bluestone_dust")));
        var pl=remote(h,2,5);var t=openRemote(h,pl);
        h.assertTrue("ordered".equals(t.execute(pl,TerminalMenu.CRAFT,0,0,"mtno:basic_circuit")),"Remote assembly failed");
        h.runAtTickTime(8,()->{
            var be=h.getBlockEntity(p(6));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(65,()->{
            h.assertTrue(stock(d,item("basic_circuit"))==6&&used(d,0)==6,"Remote assembler delivery after load");h.succeed();
        });
    }
    private static ItemStack harvest(GameTestHelper h,int x,Player pl){
        var w=h.getLevel();var pos=h.absolutePos(p(x));
        var state=w.getBlockState(pos);var be=w.getBlockEntity(pos);
        var pick=new ItemStack(Items.DIAMOND_PICKAXE);pl.setItemInHand(MAIN,pick);
        h.assertTrue(state.onDestroyedByPlayer(w,pos,pl,true,state.getFluidState()),"Harvest failed");
        state.getBlock().playerDestroy(w,pl,pos,state,be,pick);
        var drops=w.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(1));
        h.assertTrue(drops.size()==1,"Loose contents "+drops);
        var stack=drops.get(0).getItem().copy();drops.get(0).discard();
        return stack;
    }
    private static boolean restore(GameTestHelper h,int x,Player player,ItemStack stack){
        var pos=h.absolutePos(p(x));
        player.setItemInHand(MAIN,stack.copy());
        player.setPos(pos.getX()+2,pos.getY(),pos.getZ()+2);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),Direction.UP,pos,false);
        return ((BlockItem)stack.getItem()).place(new net.minecraft.world.item.context.BlockPlaceContext(player,MAIN,stack.copy(),hit)).consumesAction();
    }
    @GameTest(template="empty",timeoutTicks=160)
    public static void resumePacked(GameTestHelper h){
        power(h);var c=place(h,2,"t1_crusher");
        c.setItem(0,new ItemStack(Items.RAW_IRON,2));
        var pl=h.makeMockSurvivalPlayer();
        h.runAtTickTime(20,()->{
            var before=h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Processing");
            var item=harvest(h,2,pl);
            h.assertTrue(item.hasTag()&&item.getMaxStackSize()==1&&item.getTag().sizeInBytes()<512,"Bad packed item "+item);
            h.assertTrue(nine(h,item).isEmpty()&&recipe(h,item,new ItemStack(item("tier_2_kit"))).isEmpty(),"Crafted a packed machine");
            h.assertTrue(restore(h,2,pl,item)&&!restore(h,4,pl,item),"Duplicate claim");
            h.assertTrue(!before.isEmpty()&&h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Processing").equals(before),"Lost progress");
        });
        h.runAtTickTime(46,()->{check(h,(Container)h.getBlockEntity(p(2)),item("iron_dust"),2);h.succeed();});
    }
    @GameTest(template="empty")
    public static void packedRack(GameTestHelper h){
        var m=poweredModule(h,3,"t1_c1_grower","t1_roller");
        m.getSlot(60).set(new ItemStack(item("coal_core")));
        m.getSlot(8).set(new ItemStack(item("t7_item_cell")));
        var pl=h.makeMockSurvivalPlayer();
        press(h,2,40,40,40,77,77);
        var packed=harvest(h,2,pl);
        h.assertTrue(restore(h,2,pl,packed),"Rack restore");
        var restored=open(h,2,pl);
        h.assertTrue(restored.getSlot(60).getItem().is(item("coal_core"))&&restored.getSlot(8).getItem().is(item("t7_item_cell"))
                &&restored.getSlot(5).getItem().is(item("t1_roller"))&&bufferData(h).getCompound("Lane0").getInt("Delivery")==2,"Rack lost state");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void emptyPacking(GameTestHelper h){
        place(h,2,"t1_crusher");var item=harvest(h,2,h.makeMockSurvivalPlayer());
        h.assertTrue(!item.hasTag()&&item.getMaxStackSize()==64,"Pristine machine cannot stack");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=293)
    public static void fourGrowers(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c2_grower","t1_c2_grower","t1_c2_grower","t1_c2_grower");
        String[] seeds={"wheat","carrot","potato","coal"};
        for(int i=0;i<4;i++)m.getSlot(60+i).set(new ItemStack(item(seeds[i]+"_core")));
        put(h,3,"controller");var d=drive(h,4,"item");
        press(h,2,40,40,40,77,77,78,78,79,79,80,80);
        h.runAtTickTime(210,()->{
            for(Item it:new Item[]{Items.WHEAT,Items.CARROT,Items.POTATO,Items.COAL})
                h.assertTrue(stock(d,it)==81,"Direct shortfall "+it+" "+stock(d,it));
            h.assertTrue(m.getSlot(3).getItem().isEmpty()&&internalUsed(h)==0,"Local residue");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=293)
    public static void directDisconnect(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c2_grower");m.getSlot(60).set(new ItemStack(item("wheat_core")));
        put(h,3,"controller");var d=drive(h,4,"item");press(h,2,40,40,40,77,77);
        h.runAtTickTime(30,()->h.setBlock(p(3),Blocks.AIR));
        h.runAtTickTime(210,()->{
            h.assertTrue(stock(d,Items.WHEAT)==0&&internalUsed(h)==0&&m.getSlot(3).getItem().isEmpty(),"Disconnected fallback");
            put(h,3,"controller");
        });
        h.runAtTickTime(248,()->{h.assertTrue(stock(d,Items.WHEAT)==81,"Missing retry");h.succeed();});
    }
    @GameTest(template="empty")
    public static void fireStandby(GameTestHelper h){
        var c=place(h,2,"t1_combustion_generator");
        c.setItem(0,new ItemStack(Items.COAL,2));
        h.runAtTickTime(8,()->{
            h.assertTrue(c.getItem(0).getCount()==2,"Idle fuel consumed");
            put(h,3,"controller");var d=drive(h,4,"power");
            h.runAtTickTime(28,()->{
                int n=used(d,0);long fuel=h.getBlockEntity(p(2)).saveWithoutMetadata().getLong("FuelBE");
                h.assertTrue(n==800&&fuel+n==16000&&c.getItem(0).getCount()==1,"Balance "+n+"/"+fuel);
                var pl=h.makeMockSurvivalPlayer();var s=harvest(h,2,pl);
                h.assertTrue(restore(h,2,pl,s)&&h.getBlockEntity(p(2)).saveWithoutMetadata().getLong("FuelBE")==fuel,"Lost fuel");h.succeed();
            });
        });
    }
    @GameTest(template="empty")
    public static void fuelContainer(GameTestHelper h){
        var c=place(h,1,"t1_combustion_generator");var crusher=place(h,2,"t1_crusher");
        h.assertTrue(!c.canPlaceItem(0,new ItemStack(Items.STONE))&&c.canPlaceItem(0,new ItemStack(Items.LAVA_BUCKET)),"Fuel filter");
        c.setItem(0,new ItemStack(Items.LAVA_BUCKET));crusher.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(43,()->{
            check(h,crusher,item("iron_dust"),2);check(h,c,Items.BUCKET,1);
            h.assertTrue(h.getBlockEntity(p(1)).saveWithoutMetadata().getLong("FuelBE")==199840,"Wrong lava debit");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void generatorGrades(GameTestHelper h){
        for(String k:new String[]{"combustion_generator","solar_generator","signal_generator","hydro_generator","wind_generator","thermal_generator","bio_generator","xp_generator"}){
            var base=new ItemStack(item("t1_"+k));
            var upgraded=recipe(h,base,new ItemStack(item("tier_2_kit")));
            h.assertTrue(upgraded.is(item("t2_"+k))&&nine(h,upgraded).is(item("t2_c1_"+k)),"Upgrade "+k);
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void shadedSun(GameTestHelper h){
        place(h,2,"t2_solar_generator");put(h,3,"controller");var d=drive(h,4,"power");
        h.setBlock(p(2).above(),Blocks.STONE);
        h.runAtTickTime(8,()->{
            h.assertTrue(used(d,0)==0,"Generated beneath roof");
            h.setBlock(p(2).above(),Blocks.AIR);
            h.getLevel().setDayTime(6000);
        });
        h.runAtTickTime(22,()->{h.assertTrue(used(d,0)>0,"Sun not detected");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=487)
    public static void coalLoop(GameTestHelper h){
        power(h);
        var grow=place(h,2,"t1_grower");grow.setItem(0,new ItemStack(item("coal_core")));
        var fire=place(h,3,"t1_combustion_generator");put(h,4,"controller");var d=drive(h,5,"power");
        press(h,2,LEFT,AUTO);
        h.runAtTickTime(221,()->{
            h.assertTrue(used(d,0)>0,"No coal delivered");
            h.pullLever(p(1).above());
        });
        h.runAtTickTime(442,()->{
            h.assertTrue(used(d,0)>4000&&fire.getItem(0).is(Items.COAL),"Coal cycle did not sustain");
            System.out.println("MTNO SELF POWER "+used(d,0)+" BE, next coal queued");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=293)
    public static void splitRouting(GameTestHelper h){
        var m=poweredModule(h,3,"t1_grower","t1_grower");
        m.getSlot(60).set(new ItemStack(item("wheat_core")));m.getSlot(61).set(new ItemStack(item("carrot_core")));
        press(h,2,24,24,24,24,24,40,40,40,77,77,77,78,78,78,78);
        h.runAtTickTime(210,()->{
            h.assertTrue(internalUsed(h)==1&&m.getSlot(3).getItem().is(Items.CARROT),"Internal / output override");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void tieredFuel(GameTestHelper h){
        var c=place(h,2,"t2_c1_combustion_generator");
        c.setItem(0,new ItemStack(Items.COAL,2));
        put(h,3,"controller");var d=drive(h,4,"power");
        h.runAtTickTime(10,()->{
            long fuel=h.getBlockEntity(p(2)).saveWithoutMetadata().getLong("FuelBE");
            h.assertTrue(used(d,0)==6300&&fuel==12900&&c.getItem(0).getCount()==1,"Rate or efficiency "+used(d,0)+"/"+fuel);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void signalGrade(GameTestHelper h){
        place(h,1,"t3_c1_signal_generator");
        h.setBlock(p(1).above(),Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,AttachFace.FLOOR));
        h.pullLever(p(1).above());put(h,2,"controller");var d=drive(h,3,"power");
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,0)==1170,"Signal scaling "+used(d,0));h.succeed();
        });
    }
    private static net.minecraftforge.fluids.FluidStack liquidXp(int n){
        return new net.minecraftforge.fluids.FluidStack(ForgeRegistries.FLUIDS.getValue(id("liquid_xp")),n);
    }
    @GameTest(template="empty")
    public static void infiniteBuffer(GameTestHelper h){
        put(h,2,"controller");var d=drive(h,3,"unified");put(h,1,"unified_cable");
        var pipe=fluid(h,1);
        h.assertTrue(pipe.fill(water(123),EXECUTE)==123,"Initial water");
        var slot=d.getSlot(1);
        var cell=new ItemStack(item("infinite_water_cell"));
        h.assertTrue(slot.mayPlace(cell),"Drive rejected source");
        slot.set(cell);
        h.assertTrue(pipe.fill(water(Integer.MAX_VALUE),SIMULATE)==Integer.MAX_VALUE&&shared(d,"FLUID")==123,"Simulation");
        for(int i=0;i<3;i++)h.assertTrue(pipe.fill(water(Integer.MAX_VALUE),EXECUTE)==Integer.MAX_VALUE,"Input capped");
        h.assertTrue(shared(d,"FLUID")==123&&pipe.drain(water(8000),EXECUTE).getAmount()==8000,"Unexpected water change");
        h.assertTrue(pipe.fill(liquidXp(100),EXECUTE)==100&&shared(d,"FLUID")==223,"XP discarded");
        var tagged=water(42);tagged.getOrCreateTag().putInt("Test",1);
        h.assertTrue(pipe.fill(tagged,EXECUTE)==42&&shared(d,"FLUID")==265,"Tagged water lost");
        h.assertTrue(pipe.drain(tagged,EXECUTE).isFluidEqual(tagged),"Water tag not retained");
        h.assertTrue(pipe.fill(liquidXp(5000000),EXECUTE)==4096000-223,"XP overflow");
        h.assertTrue(pipe.fill(water(12345),EXECUTE)==12345&&pipe.fill(liquidXp(1),EXECUTE)==0,"Full bank");
        h.assertTrue(slot.remove(1).getTag()==null,"Source acquired internal NBT");
        h.assertTrue(pipe.fill(water(1),EXECUTE)==0&&pipe.drain(water(9999),EXECUTE).getAmount()==123,"Source persisted after removal");
        h.assertTrue(pipe.fill(water(200),EXECUTE)==123,"Normal capacity not restored");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void waterOnly(GameTestHelper h){
        put(h,2,"controller");var d=drive(h,3);
        d.getSlot(0).set(new ItemStack(item("infinite_water_cell")));
        var pipe=fluid(h,2);
        h.assertTrue(pipe.getFluidInTank(0).getAmount()==Integer.MAX_VALUE&&pipe.getTankCapacity(0)==Integer.MAX_VALUE,"Not visible to fluid clients");
        h.assertTrue(pipe.isFluidValid(0,water(1))&&!pipe.isFluidValid(0,liquidXp(1)),"Incorrect filter");
        h.assertTrue(pipe.fill(water(4000),EXECUTE)==4000&&pipe.fill(liquidXp(100),EXECUTE)==0,"Foreign liquid accepted");
        h.assertTrue(pipe.drain(100000,EXECUTE).getAmount()==100000&&pipe.drain(liquidXp(100),EXECUTE).isEmpty(),"Foreign liquid created");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void waterPump(GameTestHelper h){
        put(h,1,"water_pump");put(h,2,"fluid_pipe");place(h,3,"t1_hydro_generator");put(h,4,"controller");var d=drive(h,5,"power");
        h.setBlock(p(1).north(),Blocks.WATER);
        var port=fluid(h,2);
        h.assertTrue(port.drain(1000,EXECUTE).isEmpty(),"Single source");
        h.setBlock(p(1).south(),Blocks.WATER);
        h.assertTrue(port.drain(1000,SIMULATE).getAmount()==1000&&fluid(h,1).drain(1000,EXECUTE).getAmount()==1000,"Dry pump");
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,0)==160,"Pump output "+used(d,0));
            h.assertBlockPresent(Blocks.WATER,p(1).north());
            h.setBlock(p(1).south(),Blocks.STONE);
        });
        h.runAtTickTime(20,()->{h.assertTrue(used(d,0)==160&&port.drain(1,EXECUTE).isEmpty(),"Pump kept running");h.succeed();});
    }
    @GameTest(template="empty")
    public static void hydroSupply(GameTestHelper h){
        place(h,1,"t1_hydro_generator");put(h,2,"controller");var d=drive(h,3,"power");
        d.getSlot(1).set(new ItemStack(item("infinite_water_cell")));
        h.runAtTickTime(10,()->{h.assertTrue(used(d,0)==0,"Stock bypass");press(h,1,40,56);});
        h.runAtTickTime(20,()->{h.assertTrue(used(d,0)==160,"No water");d.getSlot(1).remove(1);});
        h.runAtTickTime(30,()->{h.assertTrue(used(d,0)==160,"Expired water");h.succeed();});
    }
    @GameTest(template="empty")
    public static void bucketAndTank(GameTestHelper h){
        var c=place(h,1,"t1_hydro_generator");put(h,2,"controller");var d=drive(h,3,"power");
        var t=fluid(h,1);
        h.assertTrue(t.fill(liquidXp(1),EXECUTE)==0&&t.fill(water(20000),SIMULATE)==16000&&t.getFluidInTank(0).isEmpty(),"Fluid filter");
        t.fill(water(3),EXECUTE);
        c.setItem(0,new ItemStack(Items.WATER_BUCKET));
        h.runAtTickTime(10,()->{
            check(h,c,Items.BUCKET,1);
            h.assertTrue(used(d,0)==160&&t.getFluidInTank(0).isEmpty()&&h.getBlockEntity(p(1)).saveWithoutMetadata().getLong("FuelBE")==15888,"Water billing");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void fuelLink(GameTestHelper h){
        place(h,1,"t1_combustion_generator");put(h,2,"unified_cable");put(h,3,"controller");var d=drive(h,4,"item","power");
        insert(h,3,new ItemStack(Items.COAL,2)); insert(h,3,new ItemStack(Items.CHARCOAL,2));
        h.runAtTickTime(8,()->{
            h.assertTrue(stock(d,Items.COAL)==2&&used(d,1)==0,"Default link");
            press(h,1,40,54,56,57,61,61);h.setBlock(p(1).above(),Blocks.REDSTONE_BLOCK);
        });
        h.runAtTickTime(18,()->{
            h.assertTrue(stock(d,Items.CHARCOAL)==2&&used(d,1)==0,"Reserve violated");
            press(h,1,40,60);h.setBlock(p(1).above(),Blocks.AIR);
        });
        h.runAtTickTime(28,()->{
            h.assertTrue(used(d,1)==0,"No signal");h.setBlock(p(1).above(),Blocks.REDSTONE_BLOCK);
        });
        h.runAtTickTime(38,()->{
            h.assertTrue(used(d,1)==400&&stock(d,Items.CHARCOAL)==1&&stock(d,Items.COAL)==2,"Wrong fuel / quantity");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void linkContainer(GameTestHelper h){
        var c=place(h,1,"t1_combustion_generator");put(h,2,"controller");var d=drive(h,3,"item","power");
        insert(h,2,new ItemStack(Items.LAVA_BUCKET));
        var pl=h.makeMockSurvivalPlayer();var menu=open(h,1,pl);
        menu.clickMenuButton(pl,40);menu.setCarried(new ItemStack(Items.LAVA_BUCKET));
        h.assertTrue(menu.clickMenuButton(pl,54)&&menu.getCarried().is(Items.LAVA_BUCKET),"Sample consumed");
        menu.clickMenuButton(pl,56);menu.clickMenuButton(pl,56);
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,1)==400&&stock(d,Items.BUCKET)==1&&stock(d,Items.LAVA_BUCKET)==0&&c.getItem(3).isEmpty(),"Container return");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void bioHeat(GameTestHelper h){
        place(h,1,"t1_bio_generator");put(h,2,"controller");var d=drive(h,3,"item","power","heat");
        insert(h,2,new ItemStack(Items.WHEAT,2));press(h,1,40,56);
        h.setBlock(p(1).above(),ForgeRegistries.BLOCKS.getValue(id("heat_exchanger")));
        h.setBlock(p(2).above(),ForgeRegistries.BLOCKS.getValue(id("heat_conduit")));
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,1)==320&&used(d,2)==80&&stock(d,Items.WHEAT)==1,"Bio/exchanger "+used(d,1)+"/"+used(d,2));
            h.assertTrue(h.getBlockEntity(p(1)).saveWithoutMetadata().getLong("FuelBE")==1680,"Bio yield");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void thermalEfficiency(GameTestHelper h){
        power(h);put(h,2,"controller");var d=drive(h,3,"power","heat");
        h.runAtTickTime(40,()->{
            h.pullLever(p(1).above());var pl=h.makeMockSurvivalPlayer();
            var terminal=(TerminalMenu)open(h,2,pl);
            d.getSlot(0).set(new ItemStack(item("t1_power_cell")));seedHeat(d,1,160,false);
            place(h,1,"t1_thermal_generator");press(h,1,56);
        });
        h.runAtTickTime(45,()->{
            h.assertTrue(used(d,1)==0&&used(d,0)==80,"Thermal conversion "+used(d,1)+"/"+used(d,0));h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void xpStock(GameTestHelper h){
        place(h,1,"t1_xp_generator");put(h,2,"controller");var d=drive(h,3,"fluid","power");
        h.assertTrue(fluid(h,2).fill(liquidXp(101),EXECUTE)==101&&fluid(h,1).fill(water(100),EXECUTE)==0,"XP input");
        press(h,1,56,61);
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,0)==1&&used(d,1)==1000,"XP conversion "+used(d,0)+"/"+used(d,1));h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void windHeight(GameTestHelper h){
        place(h,1,"t1_wind_generator");put(h,2,"controller");var d=drive(h,3,"power");
        h.setBlock(p(1).above(),Blocks.STONE);
        h.runAtTickTime(5,()->{
            h.assertTrue(used(d,0)==0,"Indoor wind");h.setBlock(p(1).above(),Blocks.AIR);
        });
        // Skylight updates are asynchronous after the roof is removed.
        h.runAtTickTime(20,()->{
            int baseline=used(d,0);
            h.assertTrue(baseline>0,"Wind did not start after the roof was removed");
            h.runAtTickTime(30,()->{
                int delta=used(d,0)-baseline;
                h.assertTrue(delta==10*Math.max(4,Math.min(32,h.absolutePos(p(1)).getY()/8)),"Wind output "+delta);
                h.succeed();
            });
        });
    }

    @GameTest(template="empty")
    public static void waterIsolation(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"fluid");put(h,3,"controller");
        d.getSlot(1).set(new ItemStack(item("infinite_water_cell")));
        var pipe=fluid(h,1);
        h.assertTrue(pipe.fill(water(1000),EXECUTE)==0&&pipe.drain(10,EXECUTE).isEmpty(),"Invalid network absorbed water");
        h.setBlock(p(3),Blocks.AIR);
        h.assertTrue(pipe.fill(water(1000),EXECUTE)==1000&&used(d,0)==0,"Source did not recover");
        d.getSlot(1).remove(1);
        h.assertTrue(pipe.fill(water(1000),EXECUTE)==1000&&used(d,0)==1000,"Normal water blocked");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void hydroScale(GameTestHelper h){
        place(h,1,"t7_c9_hydro_generator");put(h,2,"controller");var d=drive(h,3);
        d.getSlot(0).set(new ItemStack(item("t7_c9_power_cell")));
        d.getSlot(1).set(new ItemStack(item("infinite_water_cell")));press(h,1,40,56);
        h.runAtTickTime(10,()->{
            long produced=d.getSlot(0).getItem().getTagElement("MTNO").getLong("Used");
            h.assertTrue(produced==16L*32*387420489*10,"Large water request truncated: "+produced);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void tierCards(GameTestHelper h){
        place(h,1,"t3_crusher");
        var player=h.makeMockSurvivalPlayer();
        var menu=open(h,1,player);
        for(int tier=1;tier<=7;tier++)for(String id:new String[]{"speed_upgrade","efficiency_upgrade"}){
            var stack=new ItemStack(item("t"+tier+"_"+id));
            int slot=id.startsWith("speed")?10:11;
            h.assertTrue(menu.getSlot(slot).mayPlace(stack)==(tier<=3)&&!menu.getSlot(21-slot).mayPlace(stack),"Tier/type filter "+stack);
            if(tier>1){
                var made=recipe(h,new ItemStack(item("t"+(tier-1)+"_"+id)),new ItemStack(item("tier_"+tier+"_kit")));
                h.assertTrue(made.is(stack.getItem())&&made.getCount()==1,"Upgrade recipe "+stack);
            }
        }
        menu.getSlot(10).set(new ItemStack(item("t2_speed_upgrade"),3));
        player.getInventory().setItem(9,new ItemStack(item("t3_speed_upgrade"),2));
        menu.quickMoveStack(player,12);
        h.assertTrue(menu.getSlot(10).getItem().getCount()==3&&menu.getSlot(10).getItem().is(item("t2_speed_upgrade")),"Merged tiers");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void tierLaneSwap(GameTestHelper h){
        poweredModule(h,2,"t4_roller","t1_crusher");
        var pl=h.makeMockSurvivalPlayer();var menu=open(h,2,pl);buttons(h,pl,menu,40);
        var speed=new ItemStack(item("t4_speed_upgrade"),8);
        h.assertTrue(menu.getSlot(52).mayPlace(speed)&&!menu.getSlot(54).mayPlace(speed)&&!menu.getSlot(56).mayPlace(speed),"Lane tier filter");
        menu.getSlot(52).set(speed);
        var original=menu.getSlot(4).remove(1);
        h.assertTrue(!menu.getSlot(4).mayPlace(new ItemStack(item("t3_roller")))&&menu.getSlot(4).mayPlace(original),"Bypass via machine replacement");
        menu.getSlot(4).set(original);h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=240)
    public static void starterCoal(GameTestHelper h){
        power(h);
        var g=place(h,2,"t1_grower");g.setItem(0,new ItemStack(item("coal_core")));
        put(h,3,"controller");var d=drive(h,4,"power");
        h.runAtTickTime(199,()->h.assertTrue(g.getItem(3).isEmpty(),"Early first coal"));
        h.runAtTickTime(200,()->{
            check(h,g,Items.COAL,1);h.assertTrue(used(d,0)==0,"Unexpected power refund");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void bufferEnergyScale(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"unified");
        var pipe=fluid(h,1);
        h.assertTrue(pipe.fill(water(4095000),EXECUTE)==4095000,"One SU free");
        var c=place(h,3,"t1_combustion_generator");
        h.setBlock(p(3).south(),ForgeRegistries.BLOCKS.getValue(id("power_cable")));
        h.setBlock(p(2).south(),ForgeRegistries.BLOCKS.getValue(id("power_cable")));
        h.setBlock(p(1).south(),ForgeRegistries.BLOCKS.getValue(id("power_cable")));
        c.setItem(0,new ItemStack(Items.COAL));
        h.runAtTickTime(5,()->{
            h.assertTrue(shared(d,"POWER")==32&&pipe.fill(water(1),SIMULATE)==0,"Energy density");
            var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,1,pl);
            seedHeat(d,0,32,true);h.assertTrue(shared(d,"HEAT")==32&&pipe.fill(water(1),SIMULATE)==0,"Heat density");
            h.succeed();
        });
    }

    private static boolean dropSample(Player p,int page,int row,int kind,Item item){
        var data=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try{
            var message=new SampleSelection(p.containerMenu.containerId,page,row,kind,ForgeRegistries.ITEMS.getKey(item));
            message.write(data);
            var copy=SampleSelection.read(data);
            if(data.isReadable()||!copy.equals(message))throw new AssertionError("Sample codec");
            return copy.apply(p);
        }finally{data.release();}
    }
    @GameTest(template="empty",timeoutTicks=65)
    public static void ghostRows(GameTestHelper h){
        module(h,"t1_smelter","t1_smelter","t1_grower");
        var p=h.makeMockSurvivalPlayer();
        var m=p.containerMenu=open(h,2,p);
        h.assertTrue(!dropSample(p,0,-1,2,Items.SAND)&&!dropSample(p,0,4,2,Items.SAND)
                &&!dropSample(p,0,2,8,Items.WHEAT)&&!dropSample(p,0,3,2,Items.SAND),"Invalid row");
        h.assertTrue(dropSample(p,0,1,2,Items.SAND)&&dropSample(p,0,0,2,Items.COBBLESTONE),"Row selection");
        var be=h.getBlockEntity(p(2));var tag=be.saveWithoutMetadata();be.load(tag);
        var lanes=tag.getCompound("Rack");
        h.assertTrue(ItemStack.of(lanes.getCompound("Lane0").getCompound("Sample")).is(Items.COBBLESTONE)
                &&ItemStack.of(lanes.getCompound("Lane1").getCompound("Sample")).is(Items.SAND),"Wrong target");
        h.assertTrue(m.getCarried().isEmpty()&&p.getInventory().isEmpty()&&m.getSlot(0).getItem().isEmpty(),"Ghost spawned input");
        buttons(h,p,m,40,49);
        h.assertTrue(!dropSample(p,1,0,2,Items.SAND)&&!dropSample(p,0,1,2,Items.RAW_IRON),"Lock or stale page");
        ((Container)be).setItem(0,new ItemStack(Items.SAND));
        h.runAtTickTime(10,()->h.assertTrue(!dropSample(p,1,1,2,Items.COBBLESTONE),"Busy row changed"));
        h.runAtTickTime(42,()->{check(h,(Container)be,Items.GLASS,1);h.succeed();});
    }
    @GameTest(template="empty")
    public static void ghostStock(GameTestHelper h){
        place(h,2,"t1_cutter");
        var p=h.makeMockSurvivalPlayer();var m=p.containerMenu=open(h,2,p);
        h.assertTrue(!dropSample(p,0,-1,4,item("iron_rod")),"Hidden stock panel");
        buttons(h,p,m,40);
        h.assertTrue(!new SampleSelection(7,1,-1,4,id("iron_rod")).apply(p)
                &&!new SampleSelection(1,1,-1,4,id("unknown")).apply(p)
                &&!dropSample(p,1,-1,4,Items.AIR)&&!dropSample(p,1,-1,4,Items.DIAMOND)
                &&!dropSample(p,1,-1,2,Items.SAND)&&!dropSample(p,1,0,4,item("iron_rod")),"Invalid sample");
        h.assertTrue(dropSample(p,1,-1,4,item("iron_plate")),"Input rejected");
        h.assertTrue(dropSample(p,1,-1,4,item("iron_rod")),"Product rejected");
        h.assertTrue(h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("StockLink").getInt("Select")==3,
                "Wrong cutting mode");
        m.setCarried(new ItemStack(Items.DIAMOND));
        h.assertTrue(!dropSample(p,1,-1,4,item("copper_wire"))&&m.getCarried().is(Items.DIAMOND),"Occupied cursor");
        m.setCarried(ItemStack.EMPTY);p.setPos(1000,120,1000);
        h.assertTrue(!dropSample(p,1,-1,4,item("gold_rod")),"Out of range");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void ghostFuel(GameTestHelper h){
        var p=h.makeMockSurvivalPlayer();
        for(int i=0;i<2;i++){
            int x=2+i,kind=i==0?9:14;
            var c=place(h,x,i==0?"t1_combustion_generator":"t1_bio_generator");
            var m=p.containerMenu=open(h,x,p);buttons(h,p,m,40);
            var fuel=i==0?Items.CHARCOAL:Items.CARROT;
            h.assertTrue(dropSample(p,1,-1,kind,fuel)&&!dropSample(p,1,-1,kind,Items.DIAMOND),"Fuel filter");
            var data=h.getBlockEntity(p(x)).saveWithoutMetadata().getCompound("StockLink");
            h.assertTrue(ItemStack.of(data.getCompound("Sample")).is(fuel)&&c.getItem(0).isEmpty()&&p.getInventory().isEmpty(),"Ghost fuel");
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void dedicatedFluid(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"fluid");
        var pipe=fluid(h,1);
        h.assertTrue(pipe.fill(water(4096000),EXECUTE)==1024000&&pipe.fill(water(1),EXECUTE)==0,"Fluid capacity");
        d.getSlot(1).set(new ItemStack(item("t1_unified_cell")));
        h.assertTrue(pipe.fill(water(5000000),EXECUTE)==4096000&&pipe.fill(water(1),EXECUTE)==0,"Unified capacity");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=32)
    public static void dedicatedEnergy(GameTestHelper h){
        power(h,4);put(h,2,"controller");var d=drive(h,3,"power","heat");
        var p=h.makeMockSurvivalPlayer();var m=(TerminalMenu)open(h,2,p);
        h.runAtTickTime(5,()->{
            h.assertTrue(used(d,0)==32768,"Power capacity "+used(d,0));
            d.getSlot(0).set(new ItemStack(item("t1_power_cell")));seedHeat(d,1,32768,false);
            h.assertTrue(used(d,0)==0&&used(d,1)==32768,"Heat capacity "+used(d,1));
        });
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,0)==32768&&used(d,1)==32768,"Energy overfill");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=135)
    public static void bronzeLine(GameTestHelper h){
        var fire=place(h,1,"t1_combustion_generator");fire.setItem(0,new ItemStack(Items.COAL));
        put(h,2,"controller");var d=drive(h,3,"heat");
        var heater=place(h,2+2,"t1_resistive_heater");
        h.setBlock(p(2).south(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        h.setBlock(p(3).south(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        h.setBlock(p(4).south(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        var pos=p(2).south(2);h.setBlock(pos,ForgeRegistries.BLOCKS.getValue(id("t1_melter")));
        var c=(Container)h.getBlockEntity(pos);
        c.setItem(0,new ItemStack(Items.COPPER_INGOT,3));c.setItem(1,new ItemStack(item("tin_ingot")));
        h.runAtTickTime(40,()->{
            var be=h.getBlockEntity(pos);var tag=be.saveWithoutMetadata();
            h.assertTrue(tag.getDouble("Work")>0&&c.getItem(3).isEmpty(),"Missing partial work "+tag);
            be.load(tag);
        });
        h.runAtTickTime(85,()->{
            check(h,c,item("bronze_ingot"),4);
            h.assertTrue(c.getItem(0).isEmpty()&&c.getItem(1).isEmpty(),"Alloy not paid");
            press(h,4,0);int before=used(d,0);
            h.runAtTickTime(90,()->{h.assertTrue(used(d,0)==before,"Disabled heater");h.succeed();});
        });
    }
    @GameTest(template="empty",timeoutTicks=200)
    public static void metalRoundTrip(GameTestHelper h){
        power(h);put(h,2,"controller");var d=drive(h,3,"fluid","heat");
        seedHeat(d,1,640,false);
        h.setBlock(p(2).south(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        h.setBlock(p(3).south(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        h.setBlock(p(4).south(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        var c=place(h,4,"t1_melter");press(h,4,0,30,30,30,30);
        c.setItem(0,new ItemStack(Items.IRON_INGOT));
        h.runAtTickTime(85,()->{
            var pipe=fluid(h,2);
            var f=pipe.drain(1000,SIMULATE);
            h.assertTrue(f.getAmount()==144&&f.getFluid()==ForgeRegistries.FLUIDS.getValue(id("molten_iron"))
                    &&used(d,0)==144&&used(d,1)==0&&c.getItem(3).isEmpty(),"Melt volume "+f+" "+used(d,0));
            press(h,4,0,30,30,30,31);
        });
        h.runAtTickTime(170,()->{
            check(h,c,item("iron_wire"),4);
            h.assertTrue(used(d,0)==0&&fluid(h,4).getFluidInTank(0).isEmpty(),"Duplicate liquid");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void meltTank(GameTestHelper h){
        place(h,2,"t1_melter");press(h,2,0,0);
        var tank=fluid(h,2);
        for(String metal:java.util.List.of("iron","gold","copper","tin","silver","lead","nickel","zinc","aluminum","bronze","brass","steel","invar","electrum")){
            var sample=new net.minecraftforge.fluids.FluidStack(ForgeRegistries.FLUIDS.getValue(id("molten_"+metal)),99999);
            int cap=metal.equals("invar")||metal.equals("electrum")?0:16000;
            h.assertTrue(tank.fill(sample,SIMULATE)==cap&&tank.getFluidInTank(0).isEmpty(),"Simulation "+metal);
            h.assertTrue(tank.fill(sample,EXECUTE)==cap&&tank.fill(water(1),EXECUTE)==0,"Wrong fill "+metal);
            if(cap==0)continue;
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            h.assertTrue(tank.drain(sample,SIMULATE).getAmount()==cap&&tank.drain(333,EXECUTE).getAmount()==333
                    &&tank.drain(sample,EXECUTE).getAmount()==cap-333,"Melt recovery "+metal);
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=125)
    public static void alloyTier(GameTestHelper h){
        power(h);var a=place(h,2,"t1_melter");put(h,3,"controller");var d=drive(h,4,"heat");
        seedHeat(d,0,560,false);
        a.setItem(0,new ItemStack(Items.GOLD_INGOT));a.setItem(1,new ItemStack(item("silver_ingot")));
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,0)==560&&a.getItem(3).isEmpty(),"T1 accepted electrum");
            var b=place(h,2,"t2_melter");
            b.setItem(0,new ItemStack(Items.GOLD_INGOT));b.setItem(1,new ItemStack(item("silver_ingot")));
            press(h,2,30);
        });
        h.runAtTickTime(55,()->{
            check(h,(Container)h.getBlockEntity(p(2)),item("electrum_plate"),2);
            h.assertTrue(used(d,0)==0,"Wrong HU debit");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=220)
    public static void lowHeat(GameTestHelper h){
        power(h);var c=place(h,2,"t1_melter");put(h,3,"controller");var d=drive(h,4,"heat");
        c.setItem(0,new ItemStack(Items.IRON_INGOT));c.setItem(1,new ItemStack(item("coal_dust")));
        for(int t=1;t<=160;t++)h.runAtTickTime(t,()->{
            h.assertTrue(used(d,0)==0,"Residual heat");seedHeat(d,0,4,false);
        });
        h.runAtTickTime(150,()->h.assertTrue(c.getItem(3).isEmpty(),"Low heat ran full speed"));
        h.runAtTickTime(165,()->{check(h,c,item("steel_ingot"),1);h.succeed();});
    }
    private static net.minecraftforge.fluids.FluidStack lava(int amount){
        return new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,amount);
    }
    @GameTest(template="empty")
    public static void liquidLava(GameTestHelper h){
        place(h,1,"t1_combustion_generator");put(h,2,"controller");var d=drive(h,3,"power");
        var tank=fluid(h,1);
        h.assertTrue(tank.fill(water(1),EXECUTE)==0&&tank.fill(lava(1000),SIMULATE)==1000&&tank.getFluidInTank(0).isEmpty(),"Invalid intake");
        h.assertTrue(tank.fill(lava(1000),EXECUTE)==1000,"Lava rejected");
        h.runAtTickTime(5,()->{
            var be=h.getBlockEntity(p(1));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(11,()->{
            var tag=h.getBlockEntity(p(1)).saveWithoutMetadata();
            h.assertTrue(used(d,0)==440&&tag.getLong("FuelBE")+tag.getInt("FluidFuel")*200L+used(d,0)==200000,"Lava billing "+tag);
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void storedLava(GameTestHelper h){
        place(h,1,"t1_combustion_generator");put(h,2,"controller");var d=drive(h,3,"power","fluid");
        h.assertTrue(fluid(h,2).fill(lava(1000),EXECUTE)==1000,"Storage rejected lava");
        var p=h.makeMockSurvivalPlayer();var menu=open(h,1,p);
        buttons(h,p,menu,40,56);
        h.runAtTickTime(5,()->{
            h.assertTrue(used(d,1)==1000&&used(d,0)==0,"Fuel filter ignored");
            menu.setCarried(new ItemStack(Items.LAVA_BUCKET));buttons(h,p,menu,54);menu.setCarried(ItemStack.EMPTY);
        });
        h.runAtTickTime(15,()->{
            h.assertTrue(used(d,0)==400&&used(d,1)==998&&menu.getSlot(3).getItem().isEmpty(),"Storage lava or ghost bucket "+used(d,1));h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void forgeRecipes(GameTestHelper h){
        var brick=new ItemStack(Items.BRICK);var empty=ItemStack.EMPTY;
        var gear=new ItemStack(item("basic_gear"));var circuit=new ItemStack(item("basic_circuit"));
        var casing=new ItemStack(item("basic_casing"));var blast=new ItemStack(Items.BLAST_FURNACE);
        h.assertTrue(recipe(h,brick,circuit,brick,gear,blast,gear,empty,casing,empty).is(item("t1_melter"))
                &&recipe(h,new ItemStack(item("iron_plate")),circuit,new ItemStack(item("iron_plate")),gear,blast,gear,empty,casing,empty).is(item("t1_combustion_generator"))
                &&recipe(h,empty,circuit,empty,gear,new ItemStack(Items.IRON_BARS),gear,empty,casing,empty).is(item("t1_resistive_heater")),"Collision");
        var wire=new ItemStack(item("copper_wire"));var plate=new ItemStack(item("iron_plate"));var iron=new ItemStack(Items.IRON_INGOT);
        h.assertTrue(recipe(h,new ItemStack(item("bronze_ingot")),circuit,iron,wire,iron,wire,plate,circuit,plate).is(item("tier_2_kit")),"Bronze gate");
        for(String k:java.util.List.of("tin","lead","silver","nickel","zinc","aluminum")){
            for(String prefix:java.util.List.of("","deepslate_")){
                var ore=Block.byItem(item(prefix+k+"_ore"));var pick=new ItemStack(Items.IRON_PICKAXE);
                var drops=Block.getDrops(ore.defaultBlockState(),h.getLevel(),h.absolutePos(p(1)),null,null,pick);
                h.assertTrue(drops.size()==1&&drops.get(0).is(item("raw_"+k)),"Ore drop "+k);
            }
        }
        h.succeed();
    }
    private static net.minecraftforge.fluids.FluidStack chem(String key,int n){
        return new net.minecraftforge.fluids.FluidStack(ForgeRegistries.FLUIDS.getValue(id(key)),n);
    }
    private static int stored(IFluidHandler port,String name){
        return port.drain(chem(name,Integer.MAX_VALUE),SIMULATE).getAmount();
    }
    private static void feeds(GameTestHelper h,IFluidHandler port){
        h.assertTrue(port.fill(water(250),EXECUTE)==250&&port.fill(chem("oxygen",50),EXECUTE)==50
                &&port.fill(chem("hydrogen",100),EXECUTE)==100,"Fluid input");
    }
    private static AbstractContainerMenu oreRack(GameTestHelper h){
        var m=poweredModule(h,2,"t1_washer","t1_centrifuge","t1_chemical_reactor","t1_chemical_reactor");
        press(h,2,19);
        put(h,3,"controller");return drive(h,4,"item","fluid");
    }
    @GameTest(template="empty",timeoutTicks=230)
    public static void fivefold(GameTestHelper h){
        var d=oreRack(h);feeds(h,fluid(h,3));
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(81,()->{
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            h.assertTrue(used(d,1)==150,"Water cost after reload");
        });
        h.runAtTickTime(190,()->{
            check(h,c,item("iron_dust"),5);
            h.assertTrue(used(d,1)==0&&c.getItem(0).isEmpty(),"Unpaid gas");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=430)
    public static void managedFive(GameTestHelper h){
        var d=oreRack(h);
        press(h,2,40,40,53);
        insert(h,3,new ItemStack(Items.RAW_IRON));
        var pl=h.makeMockSurvivalPlayer();var b=board(h,pl,3);
        factoryEdit(h,b,pl,item("iron_dust"),TerminalMenu.GOAL,5);
        h.runAtTickTime(42,()->{
            h.assertTrue(stock(d,Items.RAW_IRON)==1,"Dry washer consumed its input");
            feeds(h,fluid(h,3));
        });
        h.runAtTickTime(360,()->{
            h.assertTrue(stock(d,item("iron_dust"))==5&&used(d,0)==5&&used(d,1)==0,"Factory chain "+bufferData(h)+" "+d.getSlot(0).getItem().getTag());h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=150)
    public static void splitStock(GameTestHelper h){
        power(h,2);var c=place(h,2,"t1_electrolyzer");put(h,3,"controller");var d=drive(h,4,"fluid");var f=fluid(h,3);
        f.fill(chem("distilled_water",1000),EXECUTE);f.fill(water(1022600),EXECUTE);
        h.runAtTickTime(35,()->{
            h.assertTrue(stored(f,"distilled_water")==1000&&stored(f,"hydrogen")==0&&stored(f,"oxygen")==0,"Partial output");
            f.drain(water(100),EXECUTE);
        });
        h.runAtTickTime(75,()->{var b=h.getBlockEntity(p(2));b.load(b.saveWithoutMetadata());});
        h.runAtTickTime(123,()->{
            h.assertTrue(used(d,0)==1024000&&stored(f,"distilled_water")==0&&stored(f,"hydrogen")==1000&&stored(f,"oxygen")==500,"Gas or save mismatch");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=295)
    public static void virtualGas(GameTestHelper h){
        poweredModule(h,2,"t1_resistive_heater","t1_distiller","t1_electrolyzer");
        put(h,3,"controller");drive(h,4,"heat","fluid");var f=fluid(h,3);
        f.fill(water(1000),EXECUTE);
        h.runAtTickTime(258,()->{
            h.assertTrue(stored(f,"hydrogen")==1000&&stored(f,"oxygen")==500&&stored(f,"distilled_water")==0,"Virtual split "+bufferData(h));h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=120)
    public static void steamMode(GameTestHelper h){
        power(h);place(h,2,"t1_distiller");put(h,3,"controller");var d=drive(h,4,"heat","fluid");seedHeat(d,0,640,false);
        var f=fluid(h,3);f.fill(water(1000),EXECUTE);press(h,2,0);
        h.runAtTickTime(88,()->{
            h.assertTrue(stored(f,"steam")==1000&&used(d,0)==0&&stored(f,"distilled_water")==0,"Steam mode");
            press(h,2,0,30);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=120)
    public static void gasLimit(GameTestHelper h){
        power(h,2);place(h,2,"t1_electrolyzer");put(h,3,"controller");drive(h,4,"fluid");
        var f=fluid(h,3);f.fill(chem("distilled_water",1000),EXECUTE);f.fill(chem("hydrogen",8000),EXECUTE);
        h.runAtTickTime(15,()->{
            h.assertTrue(stored(f,"distilled_water")==1000,"Overfilled");press(h,2,30);
        });
        h.runAtTickTime(103,()->{h.assertTrue(stored(f,"hydrogen")==9000&&stored(f,"oxygen")==500,"Raised cap");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=115)
    public static void virtualBronze(GameTestHelper h){
        poweredModule(h,2,"t1_melter");put(h,3,"controller");var d=drive(h,4,"heat");
        seedHeat(d,0,640,false);
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.COPPER_INGOT,3));c.setItem(1,new ItemStack(item("tin_ingot")));
        h.runAtTickTime(86,()->{
            check(h,c,item("bronze_ingot"),4);h.assertTrue(used(d,0)==0,"Unpaid heat");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=115)
    public static void warehouseBronze(GameTestHelper h){
        power(h,2);place(h,2,"t1_melter");put(h,3,"controller");var d=drive(h,4,"item","heat");seedHeat(d,1,640,false);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,3));insert(h,3,new ItemStack(item("tin_ingot")));press(h,2,40,56);
        h.runAtTickTime(92,()->{
            h.assertTrue(stock(d,item("bronze_ingot"))==4&&used(d,1)==0&&used(d,0)==4,"Warehouse alloy "+d.getSlot(0).getItem().getTag());h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=240)
    public static void traceCarry(GameTestHelper h){
        power(h,4);var c=place(h,2,"t1_c2_centrifuge");put(h,3,"controller");var d=drive(h,4,"item");
        press(h,2,28);
        c.setItem(0,new ItemStack(item("washed_iron"),19));
        h.runAtTickTime(64,()->{
            check(h,c,item("concentrate_iron"),19);c.removeItem(3,19);
            h.assertTrue(used(d,0)==0,"Early byproduct");
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            c.setItem(0,new ItemStack(item("washed_copper")));
        });
        h.runAtTickTime(129,()->{
            check(h,c,item("concentrate_copper"),1);c.removeItem(3,1);h.assertTrue(used(d,0)==0,"Mixed traces");
            c.setItem(0,new ItemStack(item("washed_iron")));
        });
        h.runAtTickTime(196,()->{
            check(h,c,item("concentrate_iron"),1);h.assertTrue(stock(d,item("nickel_dust"))==1,"Lost trace");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=165)
    public static void directWash(GameTestHelper h){
        power(h,2);place(h,2,"t1_washer");put(h,3,"controller");var d=drive(h,4,"item","fluid");
        insert(h,3,new ItemStack(Items.RAW_IRON,2));var f=fluid(h,3);f.fill(water(499),EXECUTE);press(h,2,40,56);
        h.runAtTickTime(80,()->{
            h.assertTrue(stock(d,item("washed_iron"))==1&&stock(d,Items.RAW_IRON)==1&&used(d,1)==249,"Partial wash");
            f.fill(water(1),EXECUTE);
        });
        h.runAtTickTime(150,()->{h.assertTrue(stock(d,item("washed_iron"))==2&&used(d,1)==0,"Resumption");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=110)
    public static void dryChem(GameTestHelper h){
        power(h,2);var r=place(h,2,"t1_chemical_reactor");put(h,3,"controller");drive(h,4,"fluid");var f=fluid(h,3);
        r.setItem(0,new ItemStack(item("oxide_silver")));f.fill(chem("oxygen",1000),EXECUTE);
        h.runAtTickTime(45,()->{
            h.assertTrue(!r.getItem(0).isEmpty()&&r.getItem(3).isEmpty(),"Wrong gas");f.fill(chem("hydrogen",100),EXECUTE);
        });
        h.runAtTickTime(92,()->{
            check(h,r,item("silver_dust"),5);h.assertTrue(stored(f,"oxygen")==1000&&stored(f,"hydrogen")==0,"Gas mix");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=425)
    public static void moltenModule(GameTestHelper h){
        poweredModule(h,2,"t1_melter");put(h,3,"controller");var d=drive(h,4,"heat","fluid");
        seedHeat(d,0,640,false);press(h,2,28);
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.COPPER_INGOT,3));c.setItem(1,new ItemStack(item("tin_ingot")));
        h.runAtTickTime(86,()->{
            h.assertTrue(stored(fluid(h,3),"molten_bronze")==576&&c.getItem(3).isEmpty(),"Molten bronze mismatch "+bufferData(h));
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            press(h,2,28);
            // Step back through the casting recipes from the first alloy.
            int steps=(14-9)*4-3;
            for(int i=0;i<steps;i++)press(h,2,20);
        });
        h.runAtTickTime(420,()->{check(h,c,item("bronze_wire"),16);
            h.assertTrue(stored(fluid(h,3),"molten_bronze")==0,"Cast debit");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=115)
    public static void virtualTrace(GameTestHelper h){
        var m=poweredModule(h,4,"t1_c2_centrifuge");put(h,3,"controller");var d=drive(h,4,"item");
        press(h,2,28);
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(item("washed_iron"),60));
        h.runAtTickTime(76,()->{
            check(h,c,item("concentrate_iron"),60);h.assertTrue(stock(d,item("nickel_dust"))==3,"Missing trace from compressed lane");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=115)
    public static void enrichEarly(GameTestHelper h){
        power(h,2);var a=place(h,2,"t1_crusher");var b=place(h,3,"t1_crusher");
        a.setItem(0,new ItemStack(item("washed_gold")));b.setItem(0,new ItemStack(item("concentrate_gold")));
        h.runAtTickTime(50,()->{
            check(h,a,item("gold_dust"),3);check(h,b,item("gold_dust"),4);
            h.assertTrue(!a.canPlaceItem(0,new ItemStack(item("gold_dust"))),"Dust cycle");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=155)
    public static void sharedGas(GameTestHelper h){
        power(h,1);place(h,2,"t1_electrolyzer");put(h,3,"controller");var d=drive(h,4,"unified","power");var f=fluid(h,3);
        f.fill(chem("distilled_water",1000),EXECUTE);f.fill(water(4094600),EXECUTE);
        h.runAtTickTime(24,()->{
            h.assertTrue(stored(f,"distilled_water")==1000&&stored(f,"hydrogen")==0&&stored(f,"oxygen")==0,"Shared partial output");
            f.drain(water(100),EXECUTE);
        });
        h.runAtTickTime(118,()->{
            h.assertTrue(shared(d,"FLUID")==4096000&&stored(f,"hydrogen")==1000&&stored(f,"oxygen")==500,"Unified water split");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=500)
    public static void pipelessPlant(GameTestHelper h){
        var d=oreRack(h);
        d.getSlot(2).set(new ItemStack(item("t1_heat_cell")));d.getSlot(3).set(new ItemStack(item("infinite_water_cell")));
        var service=place(h,5,"basic_module");var ui=open(h,5,h.makeMockSurvivalPlayer());
        ui.getSlot(4).set(new ItemStack(item("t1_resistive_heater")));
        ui.getSlot(5).set(new ItemStack(item("t1_distiller")));
        ui.getSlot(6).set(new ItemStack(item("t1_electrolyzer")));
        h.setBlock(p(5).above(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        for(int x=2;x<=4;x++)h.setBlock(p(x).above(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(400,()->{
            check(h,c,item("iron_dust"),5);
            var f=fluid(h,3);
            h.assertTrue(stored(f,"oxygen")>0&&stored(f,"hydrogen")==2*stored(f,"oxygen"),"Unbalanced production");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=155)
    public static void traceOverflow(GameTestHelper h){
        power(h,4);var c=place(h,2,"t1_c2_centrifuge");put(h,3,"controller");var d=drive(h,4,"item");
        d.getSlot(0).getItem().addTagElement("MTNO",seededCell(Items.COBBLESTONE,1023).getTagElement("MTNO").getCompound("ITEM"));d.getSlot(0).setChanged();press(h,2,28,28);
        c.setItem(0,new ItemStack(item("washed_iron"),60));
        h.runAtTickTime(67,()->{
            h.assertTrue(stock(d,item("nickel_dust"))==1&&used(d,0)==1024,"Overflow routing");
            c.removeItem(3,60);d.getSlot(0).set(new ItemStack(item("t1_item_cell")));
            press(h,2,28);c.setItem(0,new ItemStack(item("washed_iron"),20));
        });
        h.runAtTickTime(137,()->{
            check(h,c,item("concentrate_iron"),20);h.assertTrue(used(d,0)==0,"Void all ignored");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=140)
    public static void traceHold(GameTestHelper h){
        power(h,4);var c=place(h,2,"t1_c2_centrifuge");
        c.setItem(0,new ItemStack(item("washed_iron"),40));
        h.runAtTickTime(67,()->{
            check(h,c,item("concentrate_iron"),40);
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            c.removeItem(3,40);
        });
        h.runAtTickTime(73,()->{check(h,c,item("nickel_dust"),2);c.removeItem(3,2);});
        h.runAtTickTime(95,()->{h.assertTrue(c.getItem(3).isEmpty(),"Repeated residue");h.succeed();});
    }
    @GameTest(template="empty")
    public static void recoverReagent(GameTestHelper h){
        poweredModule(h,2,"t1_washer");put(h,3,"controller");var d=drive(h,4,"fluid");
        var port=fluid(h,3);port.fill(water(250),EXECUTE);
        ((Container)h.getBlockEntity(p(2))).setItem(0,new ItemStack(Items.RAW_IRON));
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,0)==0,"No withdrawal");
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());press(h,2,27);
            var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(h.absolutePos(p(2))).inflate(1.5),e->e.getItem().is(item("t1_fluid_cell")));
            h.assertTrue(drops.size()==1,"Recovery cell missing");
            d.getSlot(0).set(drops.get(0).getItem().copy());drops.get(0).discard();
            h.assertTrue(port.fill(water(1),EXECUTE)==0&&port.drain(water(500),EXECUTE).getAmount()==250
                    &&d.getSlot(0).getItem().isEmpty(),"Incorrect recovery");
            h.succeed();
        });
    }
    private static void choose(GameTestHelper h,int row,String product){
        var player=h.makeMockSurvivalPlayer();var menu=open(h,2,player);
        menu.setCarried(new ItemStack(item(product)));
        buttons(h,player,menu,16+row);menu.setCarried(ItemStack.EMPTY);
    }
    @GameTest(template="empty",timeoutTicks=90)
    public static void industrialBonus(GameTestHelper h){
        power(h,1);var c=place(h,2,"t1_assembler");
        var rod=new ItemStack(item("iron_rod"));var wire=new ItemStack(item("copper_wire"));
        h.assertTrue(recipe(h,rod,wire,wire,wire,wire,new ItemStack(Items.REDSTONE)).getCount()==2,"Workbench motor");
        c.setItem(0,rod.copy());c.setItem(1,wire.copyWithCount(4));
        h.runAtTickTime(28,()->{
            h.assertTrue(c.getItem(3).isEmpty()&&c.getItem(0).getCount()==1,"Premature winding");
            c.setItem(2,new ItemStack(Items.REDSTONE));
        });
        h.runAtTickTime(60,()->{check(h,c,item("motor"),3);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=100)
    public static void semiconductorGrade(GameTestHelper h){
        power(h,2);var a=place(h,2,"t1_compressor");var b=place(h,3,"t2_compressor");
        a.setItem(0,new ItemStack(item("silicon_mix"),2));b.setItem(0,new ItemStack(item("silicon_mix"),2));
        h.runAtTickTime(65,()->{
            h.assertTrue(a.getItem(3).isEmpty()&&a.getItem(0).getCount()==2,"T1 bypass");
            check(h,b,item("silicon"),1);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=210)
    public static void waferModule(GameTestHelper h){
        poweredModule(h,2,"t2_chemical_reactor","t2_chemical_reactor","t2_compressor","t2_cutter");
        put(h,3,"controller");var d=drive(h,4,"fluid");var f=fluid(h,3);
        f.fill(chem("oxygen",200),EXECUTE);f.fill(chem("hydrogen",400),EXECUTE);
        choose(h,0,"oxidized_silicon");choose(h,1,"pure_silicon");choose(h,2,"silicon_boule");choose(h,3,"wafer");
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(item("silicon"),2));
        h.runAtTickTime(31,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(155,()->{
            check(h,c,item("wafer"),16);h.assertTrue(used(d,0)==0,"Wafer reagent balance");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=100)
    public static void steamPurification(GameTestHelper h){
        power(h,2);var a=place(h,2,"t2_chemical_reactor");put(h,3,"controller");
        var d=drive(h,4,"fluid");var b=place(h,5,"t3_chemical_reactor");
        for(int x=2;x<=5;x++)h.setBlock(p(x).above(),ForgeRegistries.BLOCKS.getValue(id("unified_cable")));
        var f=fluid(h,3);f.fill(chem("steam",500),EXECUTE);
        a.setItem(0,new ItemStack(item("bluestone_dust")));b.setItem(0,new ItemStack(item("bluestone_dust")));
        h.runAtTickTime(72,()->{
            h.assertTrue(a.getItem(0).getCount()==1&&used(d,0)==250,"Tier consumed steam");
            check(h,b,item("steam_treated_dust"),1);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=130)
    public static void chipOrder(GameTestHelper h){
        poweredModule(h,2,"t2_assembler");choose(h,0,"processor");
        put(h,3,"controller");var d=drive(h,4,"item");
        press(h,2,40,40,53);insert(h,3,new ItemStack(item("die"),2));
        insert(h,3,new ItemStack(item("integrated_circuit")));insert(h,3,new ItemStack(item("gold_wire"),2));
        var p=h.makeMockSurvivalPlayer();factoryEdit(h,board(h,p,3),p,item("processor"),TerminalMenu.GOAL,2);
        h.runAtTickTime(80,()->{
            h.assertTrue(stock(d,item("processor"))==2&&used(d,0)==2,"Managed chip order");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=90)
    public static void finalCore(GameTestHelper h){
        power(h,3);var a=place(h,2,"t5_assembler");var b=place(h,3,"t6_assembler");
        for(var c:java.util.List.of(a,b)){
            c.setItem(0,new ItemStack(item("quantum_core")));
            c.setItem(1,new ItemStack(item("containment_ring")));
            c.setItem(2,new ItemStack(item("netherite_alloy"),2));
        }
        h.runAtTickTime(44,()->{
            h.assertTrue(a.getItem(0).getCount()==1&&a.getItem(3).isEmpty(),"T5 bypass");
            check(h,b,item("singularity_core"),2);h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=395)
    public static void componentTable(GameTestHelper h){
        power(h,4);put(h,3,"controller");drive(h,4,"fluid");
        int index=0;
        for(var part:com.oz_coden.mtno.Technology.all()){
            int tick=3+index++*4;
            var r=part.process();
            h.runAtTickTime(tick,()->{
                var c=place(h,2,"t7_"+r.machine());
                if(r.millibuckets()>0)fluid(h,3).fill(chem(r.fluid(),r.millibuckets()),EXECUTE);
                int slot=0;
                var manual=new java.util.ArrayList<ItemStack>();
                for(var input:part.inputs().entrySet()){
                    var key=id(input.getKey());
                    var it=ForgeRegistries.ITEMS.getValue(ForgeRegistries.ITEMS.containsKey(key)?key:
                            new ResourceLocation("minecraft",input.getKey()));
                    var stack=new ItemStack(it,input.getValue());
                    h.assertTrue(c.canPlaceItem(slot,stack),"Rejected "+part.id()+" "+stack);
                    c.setItem(slot++,stack);
                    for(int i=0;i<input.getValue();i++)manual.add(new ItemStack(it));
                }
                if(part.manual()>0){
                    var crafted=recipe(h,manual.toArray(ItemStack[]::new));
                    h.assertTrue(crafted.is(item(part.id()))&&crafted.getCount()==part.manual(),"Wrong manual "+part.id());
                }
            });
            h.runAtTickTime(tick+3,()->{
                var c=(Container)h.getBlockEntity(p(2));
                check(h,c,item(part.id()),r.yieldSize());
                c.removeItem(3,64);
                for(int slot=0;slot<3;slot++)h.assertTrue(c.getItem(slot).isEmpty(),"Unpaid "+part.id());
                if(r.millibuckets()>0)h.assertTrue(stored(fluid(h,3),r.fluid())==0,"Fluid not consumed");
            });
        }
        h.runAtTickTime(4*index+5,h::succeed);
    }
    @GameTest(template="empty")
    public static void tankBounds(GameTestHelper h){
        put(h,1,"fluid_pipe");put(h,2,"controller");var d=drive(h,3,"fluid");
        var port=fluid(h,1);
        for(int pass=0;pass<3;pass++){
            int n=port.getTanks();
            h.assertTrue(n==1+pass&&port.getTankCapacity(n-1)==1024000,"Last finite tank");
            for(int bad:new int[]{-1,n,Integer.MAX_VALUE}){
                h.assertTrue(port.getTankCapacity(bad)==0&&port.getFluidInTank(bad).isEmpty()
                        &&!port.isFluidValid(bad,water(1)),"Phantom tank "+bad);
            }
            if(pass==0)port.fill(liquidXp(1),EXECUTE);
            if(pass==1)d.getSlot(1).set(new ItemStack(item("infinite_water_cell")));
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void emptyNumericTag(GameTestHelper h){
        put(h,1,"fluid_pipe");put(h,2,"controller");var d=drive(h,3,"fluid");
        var cell=d.getSlot(0).getItem();
        var port=fluid(h,1);
        h.assertTrue(port.fill(water(17),EXECUTE)==17,"Initial fill");
        cell.getOrCreateTagElement("MTNO").putByteArray("Used",new byte[0]);
        h.assertTrue(port.fill(liquidXp(1024000),SIMULATE)==1023983,"Overbooked space");
        h.assertTrue(port.fill(liquidXp(1024000),EXECUTE)==1023983&&used(d,0)==1024000,"Empty byte array");
        h.assertTrue(port.drain(water(18),EXECUTE).getAmount()==17,"Original water lost");
        h.succeed();
    }
    private static Player visitor(GameTestHelper h){
        return new net.minecraftforge.common.util.FakePlayer(h.getLevel(),
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-parts"));
    }
    @GameTest(template="empty",timeoutTicks=160)
    public static void competingSmelt(GameTestHelper h){
        power(h,1);
        var m=place(h,2,"t1_smelter");
        h.assertTrue(h.getLevel().getRecipeManager().byKey(new ResourceLocation("probe","lead_conflict")).isPresent(),"No competitor");
        m.setItem(0,new ItemStack(item("lead_dust")));
        h.succeedWhen(()->check(h,m,item("lead_ingot"),1));
    }
    @GameTest(template="empty",timeoutTicks=160)
    public static void otherDust(GameTestHelper h){
        power(h,1);
        var m=place(h,2,"t1_smelter");
        var s=new ItemStack(DUST.get());
        h.assertTrue(m.canPlaceItem(0,s),"Rejected dust");
        m.setItem(0,s);
        h.succeedWhen(()->check(h,m,item("lead_ingot"),1));
    }
    @GameTest(template="empty",timeoutTicks=160)
    public static void otherLead(GameTestHelper h){
        power(h,1);
        var m=place(h,2,"t1_roller");
        var s=new ItemStack(LEAD.get());
        var named=s.copy();named.getOrCreateTag().putInt("Test",1);
        h.assertTrue(m.canPlaceItem(0,s)&&!m.canPlaceItem(0,named)&&!m.canPlaceItem(0,new ItemStack(DUST.get())),"Tag filtering");
        m.setItem(0,s);
        h.succeedWhen(()->check(h,m,item("lead_plate"),1));
    }
    @GameTest(template="empty",timeoutTicks=160)
    public static void otherRaw(GameTestHelper h){
        power(h,1);
        var m=place(h,2,"t1_crusher");
        var s=new ItemStack(RAW.get());
        h.assertTrue(m.canPlaceItem(0,s),"Rejected raw lead");
        m.setItem(0,s);
        h.succeedWhen(()->check(h,m,item("lead_dust"),2));
    }
    @GameTest(template="empty")
    public static void convertStock(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,2,"item");
        insert(h,1,new ItemStack(LEAD.get(),19));
        var pl=visitor(h);var t=(TerminalMenu)open(h,1,pl);
        t.broadcastChanges();
        h.assertTrue(stock(d,LEAD.get())==19,"Implicit conversion");
        h.assertTrue("unified".equals(t.execute(pl,TerminalMenu.UNIFY,0,t.stockRevision(),"")),"No conversion");
        h.assertTrue(stock(d,LEAD.get())==0&&stock(d,item("lead_ingot"))==19,"Stock amount");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void fillBucketMenu(GameTestHelper h){
        put(h,1,"controller");var d=drive(h,3,"unified");put(h,2,"unified_cable");
        var port=fluid(h,2);h.assertTrue(port.fill(water(1000),EXECUTE)==1000,"Water input");
        var pl=visitor(h);var t=(TerminalMenu)open(h,1,pl);
        String id="minecraft:water";
        h.assertTrue("bucket".equals(t.execute(pl,TerminalMenu.FILL_BUCKET,0,0,id))&&shared(d,"FLUID")==1000,"No bucket");
        insert(h,1,new ItemStack(Items.BUCKET));
        h.assertTrue(t.execute(pl,TerminalMenu.FILL_BUCKET,0,0,id)==null&&t.getCarried().is(Items.WATER_BUCKET)
            &&shared(d,"FLUID")==0&&shared(d,"ITEM")==0,"Shared cell");
        t.setCarried(new ItemStack(Items.BUCKET));
        var lava=new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,999);
        port.fill(lava,EXECUTE);id="minecraft:lava";
        h.assertTrue("lowFluid".equals(t.execute(pl,TerminalMenu.FILL_BUCKET,0,0,id))&&shared(d,"FLUID")==999&&t.getCarried().is(Items.BUCKET),"Short lava");
        lava.setAmount(1);port.fill(lava,EXECUTE);
        h.assertTrue(t.execute(pl,TerminalMenu.FILL_BUCKET,0,0,id)==null&&t.getCarried().is(Items.LAVA_BUCKET)&&shared(d,"FLUID")==0,"Cursor");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void terminalBench(GameTestHelper h){
        put(h,1,"controller");var pl=visitor(h);
        var be=h.getBlockEntity(p(1));
        var s=new ItemStack(Items.OAK_LOG);
        h.assertTrue(!open(h,1,pl).getSlot(36).mayPlace(s),"Missing upgrade");
        var tag=be.saveWithoutMetadata();tag.putBoolean("Workbench",true);be.load(tag);
        var t=(TerminalMenu)open(h,1,pl);
        h.assertTrue(t.getSlot(36).mayPlace(s),"No grid");
        t.getSlot(36).set(s);t.slotsChanged(t.getSlot(36).container);
        t.clicked(45,0,net.minecraft.world.inventory.ClickType.PICKUP,pl);
        h.assertTrue(t.getCarried().is(Items.OAK_PLANKS)&&t.getCarried().getCount()==4&&!t.getSlot(36).hasItem(),"Craft output");
        t.getSlot(37).set(new ItemStack(Items.DIAMOND));t.removed(pl);
        h.assertTrue(pl.getInventory().countItem(Items.DIAMOND)==1,"No return");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void bagRoundTrip(GameTestHelper h){
        var pl=visitor(h);var bag=new ItemStack(item("parts_bag"));pl.setItemInHand(MAIN,bag);
        bag.getItem().use(h.getLevel(),pl,MAIN);
        var m=pl.containerMenu;
        h.assertTrue(m.slots.size()==63&&!m.getSlot(0).mayPlace(bag)&&!m.getSlot(54).mayPickup(pl),"Bag or lock");
        pl.getInventory().setItem(9,new ItemStack(item("lead_plate"),33));m.quickMoveStack(pl,27);
        pl.closeContainer();bag.getItem().use(h.getLevel(),pl,MAIN);
        m=pl.containerMenu;
        h.assertTrue(m.getSlot(0).getItem().getCount()==33&&pl.getInventory().countItem(item("lead_plate"))==0,"Lost contents");
        m.quickMoveStack(pl,0);
        h.assertTrue(pl.getInventory().countItem(item("lead_plate"))==33&&!bag.hasTag(),"Move back");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void cellMove(GameTestHelper h){
        put(h,1,"controller");put(h,2,"unified_cable");var d=drive(h,3,"unified");
        var stack=new ItemStack(Items.DIAMOND,11);stack.getOrCreateTag().putInt("Batch",161);
        insert(h,1,stack);fluid(h,2).fill(water(1234),EXECUTE);
        var pl=visitor(h);var menu=open(h,3,pl);
        var source=menu.getSlot(0);menu.setCarried(source.getItem());source.set(ItemStack.EMPTY);
        menu.getSlot(1).set(new ItemStack(item("t1_item_cell")));
        menu.getSlot(2).set(new ItemStack(item("infinite_water_cell")));
        var old=menu.getCarried().copy();
        menu.clickMenuButton(pl,0);
        h.assertTrue(ItemStack.matches(menu.getCarried(),old)&&used(menu,1)==0,"Partial commit or water loss");
        menu.getSlot(2).set(new ItemStack(item("t1_fluid_cell")));
        menu.clickMenuButton(pl,0);
        h.assertTrue(menu.getCarried().is(item("t1_unified_cell"))&&!menu.getCarried().hasTag()
            &&used(menu,1)==11&&used(menu,2)==1234,"Unpack cell");
        var row=menu.getSlot(1).getItem().getTagElement("MTNO").getList("Entries",10).getCompound(0);
        h.assertTrue(ItemStack.of(row.getCompound("Key")).getTag().getInt("Batch")==161,"Lost custom data");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void cellUpgrade(GameTestHelper h){
        put(h,1,"controller");drive(h,2,"item");
        insert(h,1,new ItemStack(Items.EMERALD,7));
        var pl=visitor(h);var m=open(h,2,pl);
        var old=m.getSlot(0).getItem().copy();
        for(String k:new String[]{"tier_3_kit","c1_tier_2_kit"}){
            m.setCarried(new ItemStack(item(k)));
            m.clickMenuButton(pl,1);
            h.assertTrue(m.getCarried().getCount()==1&&ItemStack.matches(old,m.getSlot(0).getItem()),"Kit restriction");
        }
        m.setCarried(new ItemStack(item("tier_2_kit"),2));
        m.clickMenuButton(pl,1);
        h.assertTrue(m.getCarried().getCount()==1&&m.getSlot(0).getItem().is(item("t2_item_cell"))
                &&stock(m,Items.EMERALD)==7,"Lost contents during upgrade");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void solarHeat(GameTestHelper h){
        place(h,2,"t1_solar_generator");put(h,3,"controller");var d=drive(h,4,"heat");
        for(var side:new Direction[]{Direction.SOUTH,Direction.NORTH}){
            h.setBlock(p(2).relative(side),ForgeRegistries.BLOCKS.getValue(id("heat_exchanger")));
            h.setBlock(p(3).relative(side),ForgeRegistries.BLOCKS.getValue(id("heat_conduit")));
        }
        h.setBlock(p(2).above(),Blocks.STONE);
        h.runAtTickTime(5,()->{
            h.assertTrue(used(d,0)==0,"Panel shaded");
            h.setBlock(p(2).above(),Blocks.AIR);
            h.getLevel().setDayTime(6000);
            h.getLevel().setWeatherParameters(10000,0,false,false);
        });
        // Skylight propagation following a roof change can cross a tick boundary.
        // Measure a complete interval after illumination is established.
        int[] start={0};
        h.runAtTickTime(15,()->{
            start[0]=used(d,0);
            h.assertTrue(start[0]>0&&start[0]<=30,"Panel did not start or counted duplicate heat");
        });
        h.runAtTickTime(25,()->{
            h.assertTrue(used(d,0)-start[0]==30,"Solar heat without power cell, 2 exchangers: "+(used(d,0)-start[0]));
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void threadFromWheat(GameTestHelper h){
        power(h);var machine=place(h,2,"t1_cutter");
        var s=new ItemStack(Items.WHEAT,2);
        h.assertTrue(machine.canPlaceItem(0,s),"Wheat not accepted");machine.setItem(0,s);
        h.runAtTickTime(41,()->{check(h,machine,Items.STRING,2);h.succeed();});
    }
    private static TerminalMenu bench(GameTestHelper h,Player player){
        var t=(TerminalMenu)open(h,3,player);
        t.setCarried(new ItemStack(item("workbench_upgrade")));
        t.clicked(TerminalMenu.UPGRADE,0,net.minecraft.world.inventory.ClickType.PICKUP,player);
        h.assertTrue(t.getCarried().isEmpty()&&t.getSlot(TerminalMenu.UPGRADE).hasItem(),"Failed to install");
        return t;
    }
    @GameTest(template="empty")
    public static void removableBench(GameTestHelper h){
        workshop(h);var p1=visitor(h);var p2=visitor(h);
        var t=bench(h,p1);var other=(TerminalMenu)open(h,3,p2);
        other.getSlot(36).set(new ItemStack(Items.OAK_LOG));other.slotsChanged(other.getSlot(36).container);
        h.assertTrue(other.getSlot(45).hasItem(),"No shared upgrade");
        t.quickMoveStack(p1,TerminalMenu.UPGRADE);other.broadcastChanges();
        h.assertTrue(!other.getSlot(45).hasItem()&&!other.getSlot(36).hasItem()
                &&p1.getInventory().countItem(item("workbench_upgrade"))==1&&p2.getInventory().countItem(Items.OAK_LOG)==1
                &&!h.getBlockEntity(p(3)).saveWithoutMetadata().getBoolean("Workbench"),"Lost item or stale result");
        h.assertTrue("bench".equals(other.execute(p2,TerminalMenu.PLACE_RECIPE,0,0,"minecraft:oak_planks")),"Bypassed upgrade");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void recipePlacement(GameTestHelper h){
        var d=workshop(h);var user=visitor(h);var t=bench(h,user);
        t.getSlot(39).set(new ItemStack(Items.COPPER_INGOT));
        user.getInventory().setItem(10,new ItemStack(Items.COPPER_INGOT,3));
        insert(h,3,new ItemStack(item("bluestone_dust"),2));
        h.assertTrue("missing".equals(t.execute(user,TerminalMenu.PLACE_RECIPE,0,0,"mtno:parts_bag"))&&used(d,0)==2&&t.getSlot(39).hasItem(),"Failed move debited");
        String answer=t.execute(user,TerminalMenu.PLACE_MAX,0,0,"mtno:basic_circuit");
        h.assertTrue("placed".equals(answer)&&used(d,0)==0&&user.getInventory().countItem(Items.COPPER_INGOT)==0
                &&t.getSlot(36).getItem().getCount()==2&&t.getSlot(37).getItem().getCount()==2
                &&t.getSlot(38).getItem().getCount()==2&&!t.getSlot(39).hasItem(),"Placement "+answer);
        t.clicked(45,0,net.minecraft.world.inventory.ClickType.PICKUP,user);
        h.assertTrue(t.getCarried().is(item("basic_circuit"))&&t.getCarried().getCount()==4
                &&t.getSlot(36).getItem().getCount()==1,"Incorrect result");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void benchCell(GameTestHelper h){
        var d=workshop(h);var user=visitor(h);var t=bench(h,user);
        var inv=user.getInventory();
        int i=9;
        for(String kind:new String[]{"power","fluid","heat","item"})inv.setItem(i++,new ItemStack(item("t1_"+kind+"_cell")));
        insert(h,3,new ItemStack(item("integration_core")));
        var r=t.execute(user,TerminalMenu.PLACE_RECIPE,0,0,"mtno:storage/unify/t1_unified_cell");
        h.assertTrue("placed".equals(r)&&t.getSlot(45).getItem().is(item("t1_unified_cell"))&&used(d,0)==0,"Cell "+r);
        h.succeed();
    }
    private static AbstractContainerMenu wetWorkshop(GameTestHelper h){
        power(h);place(h,2,"t1_assembler");put(h,3,"controller");put(h,4,"unified_cable");
        return drive(h,5,"item","fluid");
    }
    @GameTest(template="empty")
    public static void automaticHydro(GameTestHelper h){
        var d=wetWorkshop(h);
        insert(h,3,new ItemStack(Items.BUCKET));
        for(String k:new String[]{"basic_circuit","basic_gear","basic_gear","motor","motor","basic_casing"})insert(h,3,new ItemStack(item(k)));
        var port=fluid(h,4);port.fill(water(999),EXECUTE);
        var id="mtno:t1_hydro_generator";
        h.assertTrue(!"ordered".equals(request(h,id,false))&&used(d,0)==7&&used(d,1)==999,"Partial debit");
        port.fill(water(1),EXECUTE);
        String response=request(h,id,false);
        h.assertTrue("ordered".equals(response)&&used(d,0)==0&&used(d,1)==0,"Hydro "+response);
        h.runAtTickTime(21,()->{
            h.assertTrue(stock(d,item("t1_hydro_generator"))==1&&stock(d,Items.BUCKET)==1&&used(d,0)==2,"Hydro or remainder lost");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=200)
    public static void reuseLavaBucket(GameTestHelper h){
        var d=wetWorkshop(h);
        insert(h,3,new ItemStack(Items.BUCKET));
        fluid(h,4).fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,8000),EXECUTE);
        h.assertTrue("ordered".equals(request(h,"probe:lava_batch",true))&&used(d,0)==0&&used(d,1)==0,"Reservation");
        h.runAtTickTime(12,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(161,()->{
            h.assertTrue(stock(d,Items.MAGMA_CREAM)==8&&stock(d,Items.BUCKET)==1&&used(d,0)==9,"Bucket reused incorrectly");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void benchFluid(GameTestHelper h){
        var d=wetWorkshop(h);var user=visitor(h);var t=bench(h,user);
        var port=fluid(h,4);
        port.fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,1000),EXECUTE);
        insert(h,3,new ItemStack(Items.BUCKET));
        var r=t.execute(user,TerminalMenu.PLACE_RECIPE,0,0,"probe:lava_batch");
        h.assertTrue("placed".equals(r)&&t.getSlot(36).getItem().is(Items.LAVA_BUCKET)&&used(d,0)==0&&used(d,1)==0,"Lava placement "+r);
        t.clicked(45,0,net.minecraft.world.inventory.ClickType.PICKUP,user);
        h.assertTrue(t.getCarried().is(Items.MAGMA_CREAM)&&t.getSlot(36).getItem().is(Items.BUCKET),"Bucket return");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void linkedAssemblerOrder(GameTestHelper h){
        var d=workshop(h);var pl=visitor(h);
        link(h,pl,2,item("basic_circuit"),56);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,2));
        insert(h,3,new ItemStack(item("bluestone_dust")));
        insert(h,3,new ItemStack(Items.OAK_LOG));
        h.assertTrue("ordered".equals(request(h,"minecraft:oak_planks",false)),"Direct link blocked order");
        h.runAtTickTime(10,()->{
            h.assertTrue(used(d,0)==3&&"assembler".equals(request(h,"minecraft:stick",false)),"Interleaved two jobs");
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        });
        h.runAtTickTime(61,()->{
            h.assertTrue(stock(d,Items.OAK_PLANKS)==4&&stock(d,item("basic_circuit"))==6,"Direct link did not resume");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void managedAssemblerOrder(GameTestHelper h){
        var d=workshop(h);var pl=visitor(h);
        link(h,pl,2,item("basic_circuit"),53);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,2));
        insert(h,3,new ItemStack(item("bluestone_dust")));
        insert(h,3,new ItemStack(Items.OAK_LOG));
        var b=board(h,pl,3);
        factoryEdit(h,b,pl,item("basic_circuit"),TerminalMenu.GOAL,6);
        h.assertTrue("ordered".equals(request(h,"minecraft:oak_planks",false)),"Managed link blocked order");
        h.runAtTickTime(15,()->h.assertTrue(used(d,0)==3,"Spent factory materials twice"));
        h.runAtTickTime(70,()->{
            h.assertTrue(stock(d,Items.OAK_PLANKS)==4&&stock(d,item("basic_circuit"))==6,"Managed link did not resume");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void orderOnlyPriority(GameTestHelper h){
        var d=workshop(h);
        var special=place(h,5,"t1_assembler");
        h.setBlock(p(5).above(),ForgeRegistries.BLOCKS.getValue(id("t1_signal_generator")));
        h.setBlock(p(5).above(2),Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,AttachFace.FLOOR));
        h.pullLever(p(5).above(2));
        press(h,5,40,52);
        var be=h.getBlockEntity(p(5));be.load(be.saveWithoutMetadata());
        h.assertTrue(be.saveWithoutMetadata().getCompound("StockLink").getInt("Mode")==6
                &&!special.canPlaceItem(0,new ItemStack(Items.OAK_LOG)),"Order-only slot or persistence");
        insert(h,3,new ItemStack(Items.OAK_LOG,2));
        h.assertTrue("ordered".equals(request(h,"minecraft:oak_planks",false))
                &&be.saveWithoutMetadata().contains("Order")&&!h.getBlockEntity(p(2)).saveWithoutMetadata().contains("Order"),"Wrong priority");
        h.assertTrue("ordered".equals(request(h,"minecraft:oak_planks",false)),"No shared fallback");
        h.runAtTickTime(25,()->{
            h.assertTrue(stock(d,Items.OAK_PLANKS)==8,"Parallel delivery");
            press(h,5,40,56);
            h.assertTrue(be.saveWithoutMetadata().getCompound("StockLink").getInt("Mode")==0,"Did not leave exclusive mode");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void fluidOrderCancel(GameTestHelper h){
        var d=wetWorkshop(h);insert(h,3,new ItemStack(Items.BUCKET));
        fluid(h,4).fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,1000),EXECUTE);
        h.assertTrue("ordered".equals(request(h,"probe:lava_batch",false)),"No lava order");
        var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        press(h,2,0);
        var pos=h.absolutePos(p(2));
        var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(1.25));
        int buckets=0,cells=0;
        for(var drop:drops){
            var s=drop.getItem();
            if(s.is(Items.BUCKET))buckets+=s.getCount();
            if(!s.is(item("t1_fluid_cell")))continue;
            var tag=s.getTagElement("MTNO");
            h.assertTrue(tag.getBoolean("Recovery")&&tag.getLong("Used")==1000&&
                "minecraft:lava".equals(tag.getList("Entries",10).getCompound(0).getCompound("Key").getString("FluidName")),"Wrong refund");
            cells++;
        }
        h.assertTrue(cells==1&&buckets==1&&used(d,1)==0&&used(d,0)==0,"Incorrect refunds "+buckets+"/"+cells);
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=200)
    public static void circuitBatch(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,16));
        insert(h,3,new ItemStack(item("bluestone_dust"),8));
        h.assertTrue("ordered".equals(request(h,"mtno:basic_circuit",true)),"Circuit batch");
        h.runAtTickTime(163,()->{
            h.assertTrue(stock(d,item("basic_circuit"))==48&&used(d,0)==48,"Wrong industrial yield");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void circuitIntermediate(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,2));
        insert(h,3,new ItemStack(item("bluestone_dust")));
        insert(h,3,new ItemStack(item("circuit_board")));
        insert(h,3,new ItemStack(item("gold_wire"),2));
        h.assertTrue("ordered".equals(request(h,"mtno:logic_circuit",false)),"No circuit sub-order");
        h.runAtTickTime(44,()->{
            h.assertTrue(stock(d,item("logic_circuit"))==3&&stock(d,item("basic_circuit"))==4&&used(d,0)==7,"Missing surplus");
            h.succeed();
        });
    }
    private static AbstractContainerMenu plantOrder(GameTestHelper h,String machine){
        power(h,2);place(h,2,machine);put(h,3,"controller");
        return drive(h,4,"item");
    }
    @GameTest(template="empty")
    public static void rollerOrder(GameTestHelper h){
        var d=plantOrder(h,"t1_roller");
        press(h,2,40,52);
        insert(h,3,new ItemStack(Items.IRON_INGOT));
        h.assertTrue("worker".equals(request(h,"mtno:process/cutter/iron_wire/iron_plate",false)),"Wrong worker");
        h.assertTrue("ordered".equals(request(h,"mtno:process/roller/iron_plate/iron_ingot",false)),"Plate missing");
        var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        h.runAtTickTime(24,()->{
            h.assertTrue(stock(d,item("iron_plate"))==1&&be.saveWithoutMetadata().getCompound("StockLink").getInt("Mode")==6,"Roller delivery");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void cutterOrder(GameTestHelper h){
        var d=plantOrder(h,"t1_cutter");
        insert(h,3,new ItemStack(item("iron_plate")));
        h.assertTrue("ordered".equals(request(h,"mtno:process/cutter/iron_rod/iron_plate",false)),"Rod order");
        h.runAtTickTime(24,()->{
            h.assertTrue(stock(d,item("iron_rod"))==2&&used(d,0)==2,"Wrong cutter product");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void crusherOrder(GameTestHelper h){
        var d=plantOrder(h,"t1_crusher");
        insert(h,3,new ItemStack(Items.RAW_IRON));
        h.assertTrue("missing".equals(request(h,"mtno:process/crusher/iron_dust/iron_ingot",false)),"Wrong source");
        h.assertTrue("ordered".equals(request(h,"mtno:process/crusher/iron_dust/raw_iron",false)),"Raw order");
        h.runAtTickTime(44,()->{
            h.assertTrue(stock(d,item("iron_dust"))==2&&used(d,0)==2,"Wrong crusher product");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void compressorTier(GameTestHelper h){
        var d=plantOrder(h,"t1_compressor");
        insert(h,3,new ItemStack(item("silicon_mix"),2));
        String id="mtno:process/compressor/silicon/silicon_mix";
        h.assertTrue("worker".equals(request(h,id,false))&&used(d,0)==2,"T1 bypassed silicon gate");
        place(h,2,"t2_compressor");
        h.assertTrue("ordered".equals(request(h,id,false)),"T2 blocked");
        h.runAtTickTime(45,()->{
            h.assertTrue(stock(d,item("silicon"))==1&&used(d,0)==1,"Wrong silicon");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void siliconOrder(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(item("silica"),2));
        insert(h,3,new ItemStack(item("coal_dust")));
        h.assertTrue("ordered".equals(request(h,"mtno:process/assembler/silicon_mix/coal_dust",false)),"Machine-only order");
        h.runAtTickTime(24,()->{
            h.assertTrue(stock(d,item("silicon_mix"))==2&&used(d,0)==2,"Wrong mix");h.succeed();
        });
    }
    private static boolean detail(TerminalMenu menu,String kind,String amount){
        return menu.orderDetails().stream().anyMatch(line->{
            if(!(line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents c)
                    ||!c.getKey().equals("gui.mtno.need."+kind))return false;
            var args=c.getArgs();
            return amount==null||args[args.length-1].toString().equals(amount);
        });
    }
    @GameTest(template="empty")
    public static void orderGaps(GameTestHelper h){
        var d=workshop(h);
        var pl=h.makeMockSurvivalPlayer();var menu=(TerminalMenu)open(h,3,pl);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,3));
        menu.execute(pl,TerminalMenu.BATCH,0,0,"mtno:basic_circuit");
        h.assertTrue(detail(menu,"item","13")&&detail(menu,"item","8")&&used(d,0)==3,"Missing batch counts "+menu.orderDetails());
        menu.execute(pl,TerminalMenu.CRAFT,0,0,"mtno:process/roller/iron_plate/iron_ingot");
        h.assertTrue(detail(menu,"absent",null)&&!detail(menu,"item","13"),"Missing machine or stale report");
        insert(h,3,new ItemStack(item("bluestone_dust")));
        h.assertTrue("ordered".equals(menu.execute(pl,TerminalMenu.CRAFT,0,0,"mtno:basic_circuit"))
                &&menu.orderDetails().isEmpty(),"Stale deficit on successful retry");
        menu.execute(pl,TerminalMenu.CRAFT,0,0,"mtno:basic_circuit");
        h.assertTrue(detail(menu,"busy",null),"No busy hint");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void transferGaps(GameTestHelper h){
        var d=wetWorkshop(h);var user=visitor(h);var t=bench(h,user);
        user.getInventory().setItem(10,new ItemStack(Items.COPPER_INGOT));
        insert(h,3,new ItemStack(item("bluestone_dust")));
        t.execute(user,TerminalMenu.PLACE_MAX,0,0,"mtno:basic_circuit");
        h.assertTrue((detail(t,"alternative","1")||detail(t,"item","1"))&&detail(t,"bench",null)
                &&used(d,0)==1&&user.getInventory().getItem(10).getCount()==1,"Wrong bench gap "+t.orderDetails());
        insert(h,3,new ItemStack(Items.BUCKET));
        fluid(h,4).fill(water(999),EXECUTE);
        t.execute(user,TerminalMenu.CRAFT,0,0,"mtno:t1_hydro_generator");
        h.assertTrue(detail(t,"fluid","1")&&!detail(t,"bucket",null)&&used(d,1)==999,"Wrong fluid gap "+t.orderDetails());
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80)
    public static void rareGrowthOrder(GameTestHelper h){
        power(h,3);var c=place(h,2,"t7_grower");put(h,3,"controller");var d=drive(h,4,"item");
        c.setItem(0,new ItemStack(item("shulker_shell_core")));press(h,2,40,56);
        h.runAtTickTime(49,()->h.assertTrue(used(d,0)==0,"Early shell"));
        h.runAtTickTime(53,()->{
            h.assertTrue(stock(d,Items.SHULKER_SHELL)==1&&c.getItem(0).is(item("shulker_shell_core")),"Shell delivery");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=240)
    public static void seedModule(GameTestHelper h){
        var m=poweredModule(h,3,"t1_grower");
        m.getSlot(60).set(new ItemStack(item("wheat_seeds_core")));
        h.runAtTickTime(90,()->{var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());});
        h.runAtTickTime(202,()->{
            check(h,(Container)h.getBlockEntity(p(2)),Items.WHEAT_SEEDS,1);
            h.assertTrue(m.getSlot(60).getItem().is(item("wheat_seeds_core")),"Seed core lost");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void soilCoreCraft(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.DIRT,4));
        insert(h,3,new ItemStack(item("growth_base")));
        String result=request(h,"mtno:growth/dirt",false);
        h.assertTrue(result.equals("ordered"),"Soil core "+result);
        h.runAtTickTime(24,()->{
            h.assertTrue(stock(d,item("dirt_core"))==1&&used(d,0)==1,"Soil core not delivered");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleTierPages(GameTestHelper h){
        module(h,"t1_roller");
        var pl=h.makeMockSurvivalPlayer();
        var pos=h.absolutePos(p(2));var w=h.getLevel();
        var hit=new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        for(int i=2;i<=7;i++){
            pl.setItemInHand(hand,new ItemStack(item("tier_"+i+"_kit")));
            w.getBlockState(pos).use(w,pl,hand,hit);
            h.assertTrue(w.getBlockState(pos).is(Block.byItem(item("t"+i+"_module"))),"Module refit "+i);
            var view=open(h,2,pl);
            h.assertTrue(view.getSlot(4).getItem().is(item("t1_roller")),"Lost row on refit");
            if(i==2){buttons(h,pl,view,94);h.assertTrue(view.getSlot(5).isActive()&&!view.getSlot(6).isActive(),"T2 cap");}
        }
        var other=open(h,2,h.makeMockSurvivalPlayer());
        var menu=open(h,2,pl);
        buttons(h,pl,menu,93);
        h.assertTrue(!menu.getSlot(7).mayPlace(new ItemStack(item("t7_module")))&&menu.getSlot(7).isActive(),"Nesting/slot");
        h.assertTrue(!menu.getSlot(10).mayPlace(new ItemStack(item("t1_item_cell"))),"Third cell");
        menu.getSlot(7).set(new ItemStack(item("t1_cutter")));
        buttons(h,pl,menu,95,99,107,111,115);
        h.assertTrue(other.getSlot(4).getItem().is(item("t1_roller"))&&!other.getSlot(7).hasItem(),"Shared viewport");
        var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
        var row=be.saveWithoutMetadata().getCompound("Rack").getCompound("Lane15");
        h.assertTrue(row.getInt("SpeedLimit")==95&&row.getInt("Weight")==2&&row.getInt("Priority")==1
            &&row.getBoolean("Supplement")&&menu.getSlot(7).getItem().is(item("t1_cutter")),"Lane 16 settings");
        buttons(h,pl,menu,117,94);
        h.assertTrue(menu.getSlot(4).getItem().is(item("t1_roller")),"Page wrap");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void privateModuleInputs(GameTestHelper h){
        var menu=module(h,"t1_crusher","t1_smelter","t1_roller","t1_cutter");
        var c=(Container)h.getBlockEntity(p(2));
        var dust=new ItemStack(item("iron_dust"));
        h.assertTrue(!c.canPlaceItem(0,dust)&&c.canPlaceItem(0,new ItemStack(Items.RAW_IRON)),"Private wire line");
        press(h,2,95,116,113);
        var rack=h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Rack");
        h.assertTrue(rack.getCompound("Lane0").getInt("SpeedLimit")==50&&c.canPlaceItem(0,dust),"Balance / supplement");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=90)
    public static void moduleSelfPowered(GameTestHelper h){
        var c=place(h,2,"basic_module");
        var menu=open(h,2,h.makeMockSurvivalPlayer());
        for(int i=0;i<2;i++)menu.getSlot(4+i).set(new ItemStack(item("t1_combustion_generator")));
        menu.getSlot(6).set(new ItemStack(item("t1_roller")));
        h.assertTrue(c.canPlaceItem(0,new ItemStack(Items.COAL)),"Fuel input missing");
        c.setItem(0,new ItemStack(Items.COAL,2));c.setItem(1,new ItemStack(Items.IRON_INGOT));
        h.runAtTickTime(10,()->{
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            h.assertTrue(be.saveWithoutMetadata().getCompound("Rack").getCompound("Lane0").getLong("Prepaid")>0,"No burn credit");
        });
        h.runAtTickTime(32,()->{check(h,c,item("iron_plate"),1);h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=560)
    public static void moduleOrder(GameTestHelper h){
        var d=plantOrder(h,"t7_module");
        var pl=h.makeMockSurvivalPlayer();var m=open(h,2,pl);
        var kinds=java.util.List.of("t1_crusher","t1_smelter","t1_roller","t1_cutter");
        for(int i=0;i<4;i++)m.getSlot(i+4).set(new ItemStack(item(kinds.get(i))));
        buttons(h,pl,m,40,40,52);
        insert(h,3,new ItemStack(Items.RAW_IRON,2));
        var t=(TerminalMenu)open(h,3,pl);
        h.assertTrue(offer(t,pl,"mtno:auto/mtno/iron_dust",1)==0,"Private process leaked");
        book(h,t,pl,"mtno:auto/mtno/iron_wire",10);
        h.assertTrue(t.plannedCrafts()==2&&used(d,0)==0,"Expected two atomic lots");
        h.runAtTickTime(23,()->{
            var be=h.getBlockEntity(p(2));be.load(be.saveWithoutMetadata());
            h.assertTrue(!m.getSlot(4).mayPickup(pl)&&be.saveWithoutMetadata().getCompound("Order").getDouble("ModuleEnergy")>0,"Unprotected lease");
        });
        h.runAtTickTime(480,()->{
            h.assertTrue(stock(d,item("iron_wire"))==16&&used(d,0)==16,"Order did not return surplus");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=130)
    public static void feedAllRows(GameTestHelper h){
        var d=plantOrder(h,"t2_module");
        var pl=h.makeMockSurvivalPlayer();var menu=open(h,2,pl);
        menu.getSlot(4).set(new ItemStack(item("t1_roller")));
        buttons(h,pl,menu,94);
        menu.getSlot(4).set(new ItemStack(item("t1_smelter")));
        menu.setCarried(new ItemStack(Items.SAND));buttons(h,pl,menu,16);
        menu.setCarried(ItemStack.EMPTY);
        insert(h,3,new ItemStack(Items.IRON_INGOT));insert(h,3,new ItemStack(Items.SAND));
        buttons(h,pl,menu,40,40,56,56,56);
        h.runAtTickTime(88,()->{
            h.assertTrue(stock(d,Items.GLASS)==1&&stock(d,item("iron_plate"))==1&&used(d,0)==2,"Cross-page feed");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void moduleSplit(GameTestHelper h){
        var menu=poweredModule(h,3,"t1_c1_crusher","t1_c1_crusher");
        press(h,2,95,104);
        var c=(Container)h.getBlockEntity(p(2));c.setItem(0,new ItemStack(Items.RAW_IRON,9));
        h.runAtTickTime(7,()->{
            var rack=h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Rack");
            h.assertTrue(rack.getCompound("Lane0").getInt("Parallel")==6&&rack.getCompound("Lane1").getInt("Parallel")==3,"2:1 split");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=420)
    public static void coalPowerLoop(GameTestHelper h){
        var menu=module(h,"t1_grower","t1_combustion_generator","t1_roller");
        menu.getSlot(60).set(new ItemStack(item("coal_core")));
        var c=(Container)h.getBlockEntity(p(2));
        h.assertTrue(!c.canPlaceItem(0,new ItemStack(Items.COAL)),"Producing coal should make fuel private");
        h.runAtTickTime(223,()->{
            h.pullLever(p(1).above());
            c.setItem(0,new ItemStack(Items.IRON_INGOT));
        });
        h.runAtTickTime(289,()->{
            check(h,c,item("iron_plate"),1);
            var rack=h.getBlockEntity(p(2)).saveWithoutMetadata().getCompound("Rack");
            h.assertTrue(rack.getCompound("Lane1").getLong("Prepaid")>0,"Internal coal not burned");
            h.succeed();
        });
    }
    private static final String WIRE="mtno:process/cutter/iron_wire/iron_plate";
    private static void near(GameTestHelper h,BlockPos pos,String k){h.setBlock(pos,ForgeRegistries.BLOCKS.getValue(id(k)));}
    private static int offer(TerminalMenu t,Player p,String path,int count){
        t.execute(p,TerminalMenu.QUOTE,count,0,path);return t.quoteToken();
    }
    private static void book(GameTestHelper h,TerminalMenu t,Player p,String path,int count){
        int token=offer(t,p,path,count);
        h.assertTrue(token!=0,"Quote failed "+path+" "+t.orderDetails());
        h.assertTrue("queued".equals(t.execute(p,TerminalMenu.CONFIRM,token,0,path)),"Admission refused");
    }
    @GameTest(template="empty",timeoutTicks=170)
    public static void routedWire(GameTestHelper h){
        var d=plantOrder(h,"t1_roller");near(h,p(3).north(),"t1_cutter");
        insert(h,3,new ItemStack(Items.IRON_INGOT,3));insert(h,3,new ItemStack(item("iron_wire"),6));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        int token=offer(t,pl,WIRE,10);
        h.assertTrue(token>0&&used(d,0)==9,"Preview changed stock");
        t.execute(pl,TerminalMenu.CONFIRM,token,0,WIRE);
        h.assertTrue(t.queueSize()==1&&used(d,0)==6&&t.plannedCrafts()==6,"Bad reservation");
        h.runAtTickTime(34,()->{
            t.execute(pl,TerminalMenu.JOBS,0,0,"");
            h.assertTrue(t.jobDone(0)==1,"Not pipelined "+t.jobDone(0));
            for(var pos:new BlockPos[]{p(3),p(2),p(3).north()}){
                var be=h.getBlockEntity(pos);be.load(be.saveWithoutMetadata());
            }
        });
        h.runAtTickTime(103,()->{
            t.execute(pl,TerminalMenu.JOBS,0,0,"");
            h.assertTrue(t.queueSize()==0&&stock(d,item("iron_wire"))==18&&used(d,0)==18,"Wire count after reload "+used(d,0));h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void staleEstimate(GameTestHelper h){
        var d=plantOrder(h,"t1_cutter");insert(h,3,new ItemStack(item("iron_plate")));
        var a=h.makeMockSurvivalPlayer();var b=h.makeMockSurvivalPlayer();
        var t=(TerminalMenu)open(h,3,a);var u=(TerminalMenu)open(h,3,b);
        int token=offer(t,a,WIRE,1);h.assertTrue(token!=0,"No initial quote");
        book(h,u,b,WIRE,4);
        h.assertTrue(t.execute(a,TerminalMenu.CONFIRM,token,0,WIRE)==null&&t.quoteToken()==0&&used(d,0)==0,"Double debit");
        t.execute(a,TerminalMenu.JOBS,0,0,"");
        h.assertTrue(t.queueSize()==1&&offer(t,a,WIRE,513)==0,"Limit or duplicate");h.succeed();
    }
    @GameTest(template="empty")
    public static void cancelChain(GameTestHelper h){
        var d=plantOrder(h,"t1_roller");near(h,p(3).north(),"t1_cutter");insert(h,3,new ItemStack(Items.IRON_INGOT,3));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,WIRE,10);
        h.runAtTickTime(32,()->{
            var id=t.jobId(0);t.execute(pl,TerminalMenu.CANCEL_JOB,0,0,id);
            t.execute(pl,TerminalMenu.CANCEL_JOB,0,0,id);
            h.assertTrue(t.queueSize()==0&&stock(d,item("iron_plate"))==1&&stock(d,Items.IRON_INGOT)==2,"Incorrect cancellation");
        });
        h.runAtTickTime(95,()->{h.assertTrue(used(d,0)==3&&stock(d,item("iron_wire"))==0,"Late delivery");h.succeed();});
    }
    @GameTest(template="empty")
    public static void queuedParallel(GameTestHelper h){
        var d=plantOrder(h,"t1_cutter");near(h,p(3).north(),"t1_cutter");
        insert(h,3,new ItemStack(item("iron_plate"),4));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,WIRE,8);book(h,t,pl,WIRE,8);
        h.assertTrue(t.queueSize()==2&&used(d,0)==0,"Queue not reserved");
        h.runAtTickTime(31,()->{h.assertTrue(used(d,0)==8,"Parallel work stalled");});
        h.runAtTickTime(56,()->{h.assertTrue(used(d,0)==16,"Queue stalled");h.succeed();});
    }
    @GameTest(template="empty")
    public static void compressedQuote(GameTestHelper h){
        var d=plantOrder(h,"t1_c1_cutter");insert(h,3,new ItemStack(item("iron_plate"),9));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,WIRE,35);
        h.runAtTickTime(10,()->{var m=h.getBlockEntity(p(2));m.load(m.saveWithoutMetadata());});
        h.runAtTickTime(33,()->{h.assertTrue(stock(d,item("iron_wire"))==36,"Compression lost");h.succeed();});
    }
    @GameTest(template="empty")
    public static void circuitQuote(GameTestHelper h){
        var d=workshop(h);
        insert(h,3,new ItemStack(Items.COPPER_INGOT,4));insert(h,3,new ItemStack(item("bluestone_dust"),2));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"mtno:basic_circuit",7);
        h.runAtTickTime(58,()->{h.assertTrue(stock(d,item("basic_circuit"))==12,"Wrong manual yield");h.succeed();});
    }
    @GameTest(template="empty")
    public static void unripeOrder(GameTestHelper h){
        var d=plantOrder(h,"t1_cutter");near(h,p(3).north(),"t1_grower");
        ((Container)h.getBlockEntity(p(3).north())).setItem(0,new ItemStack(item("wheat_core")));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        h.assertTrue(offer(t,pl,"mtno:process/cutter/string/wheat",1)==0&&used(d,0)==0,"Future harvest spent");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void depositBackpressure(GameTestHelper h){
        var d=plantOrder(h,"t1_cutter");
        insert(h,3,new ItemStack(item("iron_plate")));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,WIRE,4);
        for(int i=0;i<16;i++)insert(h,3,new ItemStack(Items.STONE,64));
        h.runAtTickTime(33,()->{
            t.execute(pl,TerminalMenu.JOBS,0,0,"");
            h.assertTrue(t.queueSize()==1&&t.jobStatus(0).equals("deposit")&&used(d,0)==1024,"Payout lost");
            var c=h.getBlockEntity(p(3));c.load(c.saveWithoutMetadata());
            d.getSlot(1).set(new ItemStack(item("t1_item_cell")));
        });
        h.runAtTickTime(52,()->{
            t.execute(pl,TerminalMenu.JOBS,0,0,"");
            h.assertTrue(t.queueSize()==0&&used(d,1)==4&&used(d,0)==1024,"Delivery retry failed");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void queueBound(GameTestHelper h){
        var d=plantOrder(h,"t1_cutter");insert(h,3,new ItemStack(item("iron_plate"),17));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        for(int i=0;i<16;i++)book(h,t,pl,WIRE,4);
        h.assertTrue(offer(t,pl,WIRE,4)==0&&used(d,0)==1,"Queue cap changed materials");
        t.execute(pl,TerminalMenu.JOBS,0,0,"");
        while(t.queueSize()>0){
            String change=t.execute(pl,TerminalMenu.CANCEL_JOB,0,0,t.jobId(0));
            h.assertTrue("returned".equals(change),"Cancellation rejected");
        }
        h.assertTrue(stock(d,item("iron_plate"))==17,"Queue refund");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=135)
    public static void queueTorch(GameTestHelper h){
        var d=workshop(h);insert(h,3,new ItemStack(Items.COAL,3));insert(h,3,new ItemStack(Items.OAK_LOG));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"minecraft:torch",10);
        h.runAtTickTime(121,()->{
            h.assertTrue(stock(d,Items.TORCH)==12&&stock(d,Items.STICK)==1&&stock(d,Items.OAK_PLANKS)==2,"Surplus not delivered");h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void compactJobLease(GameTestHelper h){
        var d=plantOrder(h,"t1_c1_cutter");
        for(int i=0;i<2;i++)insert(h,3,new ItemStack(item("iron_plate"),64));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,WIRE,512);
        h.runAtTickTime(10,()->{
            var c=h.getBlockEntity(p(3));var saved=c.saveWithoutMetadata();
            var job=saved.getList("Queue",10).getCompound(0);
            h.assertTrue(java.util.Arrays.equals(job.getIntArray("SequenceRuns"),new int[]{0,128})
                    &&job.getList("Rules",10).size()==1,"Recipe trace was not compacted");
            var lease=job.getList("Live",10).getCompound(0);
            h.assertTrue(java.util.Arrays.equals(lease.getIntArray("UnitsRuns"),new int[]{0,9}),"Wrong worker batch");
            c.load(saved);
            var worker=h.getBlockEntity(p(2));worker.load(worker.saveWithoutMetadata());
        });
        h.runAtTickTime(32,()->{
            t.execute(pl,TerminalMenu.JOBS,0,0,"");
            h.assertTrue(t.jobDone(0)==9,"Compressed worker failed to resume");
            t.execute(pl,TerminalMenu.CANCEL_JOB,0,0,t.jobId(0));
            h.assertTrue(stock(d,item("iron_plate"))==119&&stock(d,item("iron_wire"))==36,"Partial batch refund");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void jobFluidPartialRefund(GameTestHelper h){
        var d=wetWorkshop(h);insert(h,3,new ItemStack(Items.BUCKET));
        fluid(h,4).fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,8000),EXECUTE);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"probe:lava_batch",8);
        h.assertTrue(used(d,1)==0&&used(d,0)==0,"Incomplete reservation");
        h.runAtTickTime(32,()->{
            var c=h.getBlockEntity(p(3));var saved=c.saveWithoutMetadata();
            var job=saved.getList("Queue",10).getCompound(0);
            h.assertTrue(job.getBoolean("FluidMB")&&job.getList("Claim",10).getCompound(1).getInt("N")==8000,"Wrong fluid unit");
            c.load(saved);
            t.execute(pl,TerminalMenu.JOBS,0,0,"");
            h.assertTrue(t.jobDone(0)==1,"The same bucket was used in parallel");
            t.execute(pl,TerminalMenu.CANCEL_JOB,0,0,t.jobId(0));
        });
        h.runAtTickTime(62,()->{
            h.assertTrue(stock(d,Items.BUCKET)==1&&stock(d,Items.MAGMA_CREAM)==1&&used(d,1)==7000,"Incorrect remaining mB");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void jobLegacyBucket(GameTestHelper h){
        var d=wetWorkshop(h);insert(h,3,new ItemStack(Items.BUCKET));
        fluid(h,4).fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,3000),EXECUTE);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"probe:lava_batch",3);
        var c=h.getBlockEntity(p(3));var saved=c.saveWithoutMetadata();
        var job=saved.getList("Queue",10).getCompound(0);
        job.remove("FluidMB");job.remove("SequenceRuns");job.putIntArray("Sequence",new int[]{0,0,0});
        job.getList("Claim",10).getCompound(1).putInt("N",3);
        for(var tag:job.getList("Rules",10).getCompound(0).getList("In",10)){
            var row=(CompoundTag)tag;
            if(row.getCompound("K").contains("Fill"))row.putInt("N",1);
        }
        c.load(saved);c.load(c.saveWithoutMetadata());
        t.execute(pl,TerminalMenu.CANCEL_JOB,0,0,t.jobId(0));
        h.assertTrue(stock(d,Items.BUCKET)==1&&used(d,1)==3000,"Legacy conversion applied twice");
        h.succeed();
    }

    private static final String AUTO_DUST="mtno:auto/mtno/iron_dust";
    private static AbstractContainerMenu chemistry(GameTestHelper h,String machine,String... cells){
        power(h,1);place(h,2,machine);put(h,3,"controller");put(h,4,"unified_cable");
        return drive(h,5,cells);
    }
    private static void only(GameTestHelper h,BlockPos pos,String machine){
        near(h,pos,machine);
        var pl=h.makeMockSurvivalPlayer();var at=h.absolutePos(pos);
        pl.setPos(at.getX()+.5,at.getY()+1,at.getZ()+.5);
        var menu=((MenuProvider)h.getBlockEntity(pos)).createMenu(1,pl.getInventory(),pl);
        h.assertTrue(menu.clickMenuButton(pl,52),"Order mode "+machine);
    }
    @GameTest(template="empty",timeoutTicks=480)
    public static void industrialChain(GameTestHelper h){
        var d=chemistry(h,"t1_washer","item","fluid");
        near(h,p(3).north(),"t1_centrifuge");near(h,p(3).south(),"t1_chemical_reactor");
        only(h,p(3).above(),"t1_distiller");only(h,p(4).north(),"t1_electrolyzer");
        only(h,p(4).south(),"t1_resistive_heater");
        var f=fluid(h,4);f.fill(water(1250),EXECUTE);
        insert(h,3,new ItemStack(Items.RAW_IRON));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,AUTO_DUST,5);
        h.assertTrue(t.plannedCrafts()==7&&used(d,0)==0&&used(d,1)==0,"Expected seven reserved stages");
        h.runAtTickTime(123,()->{
            for(var pos:new BlockPos[]{p(3),p(3).above(),p(4).north(),p(4).south()}){
                var be=h.getBlockEntity(pos);be.load(be.saveWithoutMetadata());
            }
        });
        h.runAtTickTime(387,()->{
            h.assertTrue(stock(d,item("iron_dust"))==5&&stored(f,"oxygen")==450&&stored(f,"hydrogen")==900
                    &&used(d,1)==1350,"Lost co-product or an extra electrolysis "+used(d,0)+" / "+used(d,1));
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=155)
    public static void directGas(GameTestHelper h){
        var d=chemistry(h,"t1_electrolyzer","unified");
        press(h,2,52);
        var f=fluid(h,4);f.fill(chem("distilled_water",2000),EXECUTE);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"mtno:fluid/oxygen",249);
        h.assertTrue(stored(f,"distilled_water")==1000,"Wrong gas reservation");
        h.runAtTickTime(106,()->{
            h.assertTrue(stored(f,"oxygen")==500&&stored(f,"hydrogen")==1000&&shared(d,"FLUID")==2500,"Gas rounding "+d.getSlot(0).getItem().serializeNBT());
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=140)
    public static void steamAutoMode(GameTestHelper h){
        var d=chemistry(h,"t1_distiller","unified");
        seedHeat(d,0,640,true);var f=fluid(h,4);f.fill(water(1000),EXECUTE);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        h.assertTrue(offer(t,pl,"mtno:fluid/steam",1000)==0,"Normal mode changed");
        press(h,2,52);
        book(h,t,pl,"mtno:fluid/steam",1000);
        h.assertTrue(shared(d,"HEAT")==0&&shared(d,"FLUID")==0,"Not atomically reserved");
        h.runAtTickTime(104,()->{
            h.assertTrue(stored(f,"steam")==1000&&h.getBlockEntity(p(2)).saveWithoutMetadata().getInt("Mode")==0,"Steam mode changed "+d.getSlot(0).getItem().serializeNBT());
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=180)
    public static void alloyOrder(GameTestHelper h){
        var d=chemistry(h,"t1_melter","item","heat","fluid");
        insert(h,3,new ItemStack(Items.COPPER_INGOT,3));insert(h,3,new ItemStack(item("tin_ingot")));
        seedHeat(d,1,640,false);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        h.assertTrue(offer(t,pl,"mtno:fluid/molten_bronze",500)==0,"Ignored solid mold");
        press(h,2,30,30,30,30);
        book(h,t,pl,"mtno:fluid/molten_bronze",500);
        h.runAtTickTime(118,()->{
            h.assertTrue(stored(fluid(h,4),"molten_bronze")==576&&used(d,0)==0&&used(d,1)==0,"Molten alloy yield");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=180)
    public static void furnaceOrder(GameTestHelper h){
        var d=plantOrder(h,"t1_smelter");near(h,p(3).north(),"t1_crusher");
        insert(h,3,new ItemStack(Items.RAW_IRON));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"mtno:auto/minecraft/iron_ingot",2);
        h.runAtTickTime(150,()->{
            h.assertTrue(stock(d,Items.IRON_INGOT)==2,"Did not refine before smelting");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=220)
    public static void orderTrace(GameTestHelper h){
        var d=plantOrder(h,"t1_c2_centrifuge");
        insert(h,3,new ItemStack(item("washed_iron"),20));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"mtno:auto/mtno/concentrate_iron",20);
        h.runAtTickTime(194,()->{
            h.assertTrue(stock(d,item("concentrate_iron"))==20&&stock(d,item("nickel_dust"))==1,"Missing trace");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void sharedGasCapacity(GameTestHelper h){
        var d=chemistry(h,"t1_electrolyzer","unified");press(h,2,52);
        var f=fluid(h,4);f.fill(chem("distilled_water",1000),EXECUTE);f.fill(water(4095000),EXECUTE);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        h.assertTrue(offer(t,pl,"mtno:fluid/oxygen",1)==0&&shared(d,"FLUID")==4096000,"Shared space overcommit");
        f.drain(water(500),EXECUTE);book(h,t,pl,"mtno:fluid/oxygen",1);
        t.execute(pl,TerminalMenu.CANCEL_JOB,0,0,t.jobId(0));
        h.assertTrue(stored(f,"distilled_water")==1000&&shared(d,"FLUID")==4095500,"Mixed storage refund");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=320)
    public static void industrialBucket(GameTestHelper h){
        var d=plantOrder(h,"t1_smelter");near(h,p(3).north(),"t1_crusher");near(h,p(3).south(),"t1_assembler");
        insert(h,3,new ItemStack(Items.RAW_IRON,2));
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"minecraft:bucket",1);
        h.runAtTickTime(276,()->{
            h.assertTrue(stock(d,Items.BUCKET)==1&&stock(d,item("iron_dust"))==1,"Bucket or spare missing");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=160)
    public static void gasBackpressure(GameTestHelper h){
        power(h,3);place(h,2,"t1_electrolyzer");put(h,3,"controller");put(h,4,"unified_cable");
        var d=drive(h,5,"unified");press(h,2,52);
        var f=fluid(h,4);f.fill(chem("distilled_water",1000),EXECUTE);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        book(h,t,pl,"mtno:fluid/hydrogen",-1);
        h.runAtTickTime(108,()->{
            h.assertTrue(shared(d,"POWER")==131072&&shared(d,"FLUID")==0,"Expected full power buffer "+shared(d,"POWER"));
            var controller=h.getBlockEntity(p(3));controller.load(controller.saveWithoutMetadata());
            d.getSlot(1).set(new ItemStack(item("t1_fluid_cell")));
        });
        h.runAtTickTime(137,()->{
            h.assertTrue(stored(f,"oxygen")==500&&stored(f,"hydrogen")==1000&&used(d,1)==1500,"Blocked delivery after reload");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=150)
    public static void powerQuota(GameTestHelper h){
        power(h,3);place(h,2,"t1_electrolyzer");put(h,3,"controller");put(h,4,"unified_cable");
        var d=drive(h,5,"unified");press(h,2,52);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        for(int i=0;i<3;i++)t.execute(pl,TerminalMenu.CAP_DOWN_FAST,1,0,"");
        var controller=h.getBlockEntity(p(3));controller.load(controller.saveWithoutMetadata());
        var f=fluid(h,4);f.fill(chem("distilled_water",1000),EXECUTE);
        book(h,t,pl,"mtno:fluid/hydrogen",-1);
        h.runAtTickTime(115,()->{
            h.assertTrue(shared(d,"POWER")==32768&&stored(f,"oxygen")==500&&stored(f,"hydrogen")==1000,
                "Power cap did not leave space for gas "+d.getSlot(0).getItem().serializeNBT());
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void fluidQuota(GameTestHelper h){
        var d=chemistry(h,"t1_electrolyzer","unified","unified");press(h,2,52);
        var f=fluid(h,4);
        var pl=h.makeMockSurvivalPlayer();var t=(TerminalMenu)open(h,3,pl);
        for(int i=0;i<3;i++)t.execute(pl,TerminalMenu.CAP_DOWN_FAST,2,0,"");
        f.fill(chem("distilled_water",1000),EXECUTE);
        h.assertTrue(f.fill(water(3000000),EXECUTE)==2047000,"Aggregate cap");
        h.assertTrue(offer(t,pl,"mtno:fluid/oxygen",1)==0,"Delivery bypassed cap");
        t.execute(pl,TerminalMenu.CAP_DOWN,2,0,"");
        h.assertTrue(f.fill(water(1),EXECUTE)==0&&f.drain(water(2047000),SIMULATE).getAmount()==2047000,"Lowering cap lost contents");
        for(int i=0;i<5;i++)t.execute(pl,TerminalMenu.CAP_DOWN_FAST,2,0,"");
        d.getSlot(2).set(new ItemStack(item("t1_fluid_cell")));
        h.assertTrue(f.fill(water(3000000),EXECUTE)==1024000,"Dedicated cell was capped");
        h.assertTrue(f.drain(water(3071000),EXECUTE).getAmount()==3071000,"Blocked withdrawal");
        h.assertTrue(f.fill(water(2000000),EXECUTE)==1024000,"Exceeded zero shared cap");
        t.execute(pl,TerminalMenu.CAP_UP,2,0,"");
        h.assertTrue(f.fill(water(500000),EXECUTE)==408600,"5% quota did not account for remaining stock");
        h.succeed();
    }
}
