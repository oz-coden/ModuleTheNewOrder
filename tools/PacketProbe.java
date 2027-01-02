package com.oz_coden.mtno.forge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
@Mod.EventBusSubscriber(modid="mtno",bus=Mod.EventBusSubscriber.Bus.MOD)
public class PacketProbe {
    @SubscribeEvent
    public static void verify(FMLLoadCompleteEvent event){
        event.enqueueWork(()->OrderNoticeTest.main(new String[0]));
    }
}
