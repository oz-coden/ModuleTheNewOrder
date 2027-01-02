package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;
import com.oz_coden.mtno.Metal;
import com.oz_coden.mtno.GrowthCatalog;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;
import net.minecraftforge.fluids.*;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;

@Mod(MTNO.ID)
public final class MTNO {
    public static final String ID="mtno";
    static final DeferredRegister<FluidType> FLUID_TYPES=DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES,ID);
    static final DeferredRegister<Fluid> FLUIDS=DeferredRegister.create(ForgeRegistries.FLUIDS,ID);
    static final RegistryObject<FluidType> XP_TYPE=FLUID_TYPES.register("liquid_xp",
            ()->new FluidType(FluidType.Properties.create().lightLevel(6)){
                @Override public void initializeClient(java.util.function.Consumer<IClientFluidTypeExtensions> consumer){
                    consumer.accept(new IClientFluidTypeExtensions(){
                        @Override public ResourceLocation getStillTexture(){return new ResourceLocation("minecraft","block/water_still");}
                        @Override public ResourceLocation getFlowingTexture(){return new ResourceLocation("minecraft","block/water_flow");}
                        @Override public int getTintColor(){return 0xffa9ff42;}
                    });
                }
            });
    static final RegistryObject<Fluid> XP=FLUIDS.register("liquid_xp",()->new ForgeFlowingFluid.Source(xpProps()));
    static final RegistryObject<Fluid> XP_FLOW=FLUIDS.register("flowing_liquid_xp",()->new ForgeFlowingFluid.Flowing(xpProps()));
    private static ForgeFlowingFluid.Properties xpProps(){return new ForgeFlowingFluid.Properties(XP_TYPE,XP,XP_FLOW);}
    static final Map<Metal,RegistryObject<Fluid>> MOLTEN=new EnumMap<>(Metal.class);
    private static final Map<Metal,RegistryObject<Fluid>> FLOW=new EnumMap<>(Metal.class);
    private static void molten(Metal metal){
        String key="molten_"+metal.id;
        var type=FLUID_TYPES.register(key,()->new FluidType(FluidType.Properties.create()
                .descriptionId("fluid_type.mtno."+key).lightLevel(12).temperature(1300).density(4000).viscosity(5600)){
            @Override public void initializeClient(java.util.function.Consumer<IClientFluidTypeExtensions> consumer){
                consumer.accept(new IClientFluidTypeExtensions(){
                    @Override public ResourceLocation getStillTexture(){return new ResourceLocation("minecraft","block/water_still");}
                    @Override public ResourceLocation getFlowingTexture(){return new ResourceLocation("minecraft","block/water_flow");}
                    @Override public int getTintColor(){return 0xff000000|metal.color;}
                });
            }
        });
        Supplier<ForgeFlowingFluid.Properties> props=()->new ForgeFlowingFluid.Properties(type,MOLTEN.get(metal),FLOW.get(metal));
        MOLTEN.put(metal,FLUIDS.register(key,()->new ForgeFlowingFluid.Source(props.get())));
        FLOW.put(metal,FLUIDS.register("flowing_"+key,()->new ForgeFlowingFluid.Flowing(props.get())));
    }
    static final Map<String,RegistryObject<Fluid>> CHEMICALS=new LinkedHashMap<>(),STREAMS=new HashMap<>();
    private static void chemical(String key,int color,boolean gas){
        var type=FLUID_TYPES.register(key,()->new FluidType(FluidType.Properties.create()
                .descriptionId("fluid_type.mtno."+key).density(gas?-10:1000).viscosity(gas?100:1000)
                .temperature(key.equals("steam")?400:300)){
            @Override public void initializeClient(java.util.function.Consumer<IClientFluidTypeExtensions> c){
                c.accept(new IClientFluidTypeExtensions(){
                    @Override public ResourceLocation getStillTexture(){return new ResourceLocation("minecraft","block/water_still");}
                    @Override public ResourceLocation getFlowingTexture(){return new ResourceLocation("minecraft","block/water_flow");}
                    @Override public int getTintColor(){return 0xff000000|color;}
                });
            }
        });
        Supplier<ForgeFlowingFluid.Properties> p=()->new ForgeFlowingFluid.Properties(type,CHEMICALS.get(key),STREAMS.get(key));
        CHEMICALS.put(key,FLUIDS.register(key,()->new ForgeFlowingFluid.Source(p.get())));
        STREAMS.put(key,FLUIDS.register("flowing_"+key,()->new ForgeFlowingFluid.Flowing(p.get())));
    }
    private static final List<String> metallurgy=new ArrayList<>();
    private static void part(String key){
        metallurgy.add(key);PARTS.put(key,ITEMS.register(key,()->new Item(new Item.Properties())));
    }
    static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,ID);
    static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,ID);
    static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,ID);
    static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(ForgeRegistries.MENU_TYPES,ID);
    static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static final Map<String, RegistryObject<Item>> PARTS=new LinkedHashMap<>();
    static final List<RegistryObject<Block>> MACHINES=new ArrayList<>();
    static final RegistryObject<BlockEntityType<Machine>> TYPE;
    static final RegistryObject<MenuType<MachineMenu>> MENU,RACK_MENU;
    static final RegistryObject<BlockEntityType<Node>> NODE;
    static final RegistryObject<MenuType<DriveMenu>> DRIVE_MENU;
    static final RegistryObject<MenuType<TerminalMenu>> TERMINAL_MENU;
    static {
        for(int c=0;c<=9;c++){
            final int compression=c;
            for(Kind kind:Kind.values()){
                if(kind==Kind.MODULE&&c!=0)continue;
                for(int t=1;t<=7;t++){
                    final int tier=t;
                    MACHINES.add(block(kind.key(t,c),()->new MachineBlock(kind,tier,compression)));
                }
            }
            for(int t=2;t<=7;t++){
                final int target=t;
                String id=Grade.kitKey(t,c);
                PARTS.put(id,ITEMS.register(id,()->new Grade.Kit(target,compression)));
            }
        }
        for(String base:List.of("","deepslate_")){
            boolean deep=!base.isEmpty();
            block(base+"bluestone_ore",()->new Block(BlockBehaviour.Properties.copy(deep?Blocks.DEEPSLATE_LAPIS_ORE:Blocks.LAPIS_ORE)));
        }
        block("bluestone_block",()->new Block(BlockBehaviour.Properties.copy(Blocks.LAPIS_BLOCK)));
        for(String id:List.of("bluestone_dust","basic_casing","basic_circuit","basic_gear"))
            PARTS.put(id,ITEMS.register(id,()->new Item(new Item.Properties())));
        for(String metal:List.of("iron","copper","gold"))
            for(String form:List.of("dust","plate","rod","wire")){
                String id=metal+"_"+form;
                PARTS.put(id,ITEMS.register(id,()->new Item(new Item.Properties())));
            }
        chemical("distilled_water",0x8cdaff,false);
        chemical("hydrogen",0xff9ddc,true);
        chemical("oxygen",0x64ffdb,true);
        chemical("steam",0xe3efff,true);
        for(String metal:com.oz_coden.mtno.Industry.ORES)
            for(String stage:List.of("washed_","concentrate_","oxide_"))part(stage+metal);
        part("coal_dust");
        for(Metal metal:Metal.values()){
            molten(metal);
            if(metal.vanilla())continue;
            if(metal.ore){
                for(String pre:List.of("","deepslate_")){
                    String ore=pre+metal.id+"_ore";
                    block(ore,()->new Block(BlockBehaviour.Properties.copy(pre.isEmpty()?Blocks.IRON_ORE:Blocks.DEEPSLATE_IRON_ORE)));
                    metallurgy.add(ore);
                }
                part("raw_"+metal.id);
            }
            for(String form:List.of("ingot","dust","plate","rod","wire"))part(metal.id+"_"+form);
        }
        for(var component:com.oz_coden.mtno.Technology.all())part(component.id());
        PARTS.put("growth_base",ITEMS.register("growth_base",()->new Item(new Item.Properties())));
        for(var entry:GrowthCatalog.values())
            PARTS.put(entry.key,ITEMS.register(entry.key,()->new Growth(entry)));
        for(boolean speed:new boolean[]{true,false})for(int t=1;t<=7;t++){
            final int tier=t;
            String name=Upgrade.id(t,speed);
            PARTS.put(name,ITEMS.register(name,()->new Upgrade(tier,speed)));
        }
        List<RegistryObject<Block>> nodes=new ArrayList<>();
        for(var role:StorageBlock.Role.values()){
            String id=switch(role){
                case CONTROLLER -> "controller";
                case DRIVE -> "drive";
                case TERMINAL -> "terminal";
                case RELAY -> "wireless_relay";
            };
            nodes.add(block(id,()->new StorageBlock(role)));
        }
        nodes.add(block("water_pump",()->new Utility(true)));
        nodes.add(block("heat_exchanger",()->new Utility(false)));
        PARTS.put("infinite_water_cell",ITEMS.register("infinite_water_cell",Utility.WaterCell::new));
        for(Medium type:Medium.values()){
            boolean port=type==Medium.ITEM||type==Medium.FLUID;
            var line=block(type.line,()->port?new Line.Port(type):new Line(type));
            if(port)nodes.add(line);
        }
        nodes.add(block("unified_cable",()->new Line.Port(null)));
        PARTS.put("integration_core",ITEMS.register("integration_core",()->new Item(new Item.Properties())));
        PARTS.put("parts_bag",ITEMS.register("parts_bag",PartsBag::new));
        PARTS.put("workbench_upgrade",ITEMS.register("workbench_upgrade",()->new Item(new Item.Properties())));
        PARTS.put("wireless_terminal",ITEMS.register("wireless_terminal",WirelessTerminal::new));
        PARTS.put("storage_meter",ITEMS.register("storage_meter",Meter::new));
        for(Medium type:cellKinds())for(int tier=1;tier<=7;tier++)for(int c=0;c<=9;c++){
            final int t=tier,compression=c;
            String id=CellItem.key(type,t,c);
            PARTS.put(id,ITEMS.register(id,()->new CellItem(type,t,compression)));
        }
        NODE=ENTITIES.register("network_node",()->BlockEntityType.Builder.of(Node::new,
                nodes.stream().map(RegistryObject::get).toArray(Block[]::new)).build(null));
        DRIVE_MENU=MENUS.register("drive",()->IForgeMenuType.create((id,inv,buf)->new DriveMenu(id,inv)));
        TERMINAL_MENU=MENUS.register("terminal",()->IForgeMenuType.create((id,inv,buf)->new TerminalMenu(id,inv,null)));
        TYPE=ENTITIES.register("machine",()->BlockEntityType.Builder.of(Machine::new,
                MACHINES.stream().map(RegistryObject::get).toArray(Block[]::new)).build(null));
        MENU=MENUS.register("machine",()->IForgeMenuType.create((window,inv,buf)->new MachineMenu(window,inv)));
        RACK_MENU=MENUS.register("module",()->IForgeMenuType.create((id,inv,buf)->new MachineMenu(id,inv,true)));
        tab("industry","bluestone_dust",null,out->{
            for(String key:List.of("bluestone_ore","deepslate_bluestone_ore","bluestone_dust","bluestone_block",
                    "basic_casing","basic_circuit","basic_gear"))out.accept(item(key));
            for(String metal:List.of("iron","copper","gold"))
                for(String form:List.of("dust","plate","rod","wire"))out.accept(item(metal+"_"+form));
            for(String key:metallurgy)out.accept(item(key));
        });
        tab("storage","t1_unified_cell","industry",out->{
            for(String key:List.of("controller","drive","terminal"))out.accept(item(key));
            for(Medium type:Medium.values())out.accept(item(type.line));
            for(String key:List.of("unified_cable","integration_core","storage_meter"))out.accept(item(key));
            // 10 devices and 35 base cells fill five rows, then one row per C1-C9 set.
            for(Medium type:cellKinds())for(int t=1;t<=7;t++)out.accept(item(CellItem.key(type,t,0)));
            for(Medium type:cellKinds())for(int t=1;t<=7;t++)for(int c=1;c<=9;c++)
                out.accept(item(CellItem.key(type,t,c)));
            out.accept(item("wireless_terminal"));out.accept(item("wireless_relay"));
            for(String id:List.of("water_pump","heat_exchanger","infinite_water_cell","parts_bag","workbench_upgrade"))out.accept(item(id));
        });
        tab("machines","t1_crusher","storage",out->{

            for(int t=1;t<=7;t++)out.accept(item(Kind.MODULE.key(t)));
            for(int t=1;t<=7;t++)for(Kind k:Kind.values())if(k.ticks>0)out.accept(item(k.key(t)));
            for(int t=2;t<=7;t++)out.accept(item(Grade.kitKey(t,0)));
            for(boolean speed:new boolean[]{true,false})for(int t=1;t<=7;t++)
                out.accept(item(Upgrade.id(t,speed)));
        });
        tab("growth","raw_iron_core","machines",out->{
            for(var entry:GrowthCatalog.values())out.accept(item(entry.key));
            out.accept(item("growth_base"));
        });
        // A full row per device in the nine-column creative inventory.
        tab("compressed","t7_c9_crusher","growth",out->{
            for(Item base:RecipeIndex.compressible())for(int c=1;c<=9;c++)
                out.accept(RecipeIndex.packed(base,c));
        });
    }
    private static Medium[] cellKinds(){
        return new Medium[]{Medium.ITEM,Medium.POWER,Medium.FLUID,Medium.HEAT,null};
    }
    private static void tab(String name,String icon,String previous,java.util.function.Consumer<CreativeModeTab.Output> fill){
        TABS.register(name,()->{
            var builder=CreativeModeTab.builder().title(Component.translatable("itemGroup.mtno."+name))
                    .icon(()->new ItemStack(item(icon))).displayItems((params,out)->fill.accept(out));
            if(previous!=null)builder.withTabsBefore(new ResourceLocation(ID,previous));
            return builder.build();
        });
    }
    private static RegistryObject<Block> block(String name,Supplier<Block> factory){
        RegistryObject<Block> block=BLOCKS.register(name,factory);
        PARTS.put(name,ITEMS.register(name,()->block.get() instanceof MachineBlock m?new Grade.Device(m):new BlockItem(block.get(),new Item.Properties())));
        return block;
    }
    static Item item(String key){return PARTS.get(key).get();}
    public MTNO(){
        TerminalPackets.init();
        IEventBus bus=FMLJavaModLoadingContext.get().getModEventBus();
        FLUID_TYPES.register(bus); FLUIDS.register(bus);
        BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus); MENUS.register(bus); TABS.register(bus);
    }
}
