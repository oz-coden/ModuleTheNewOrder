package com.oz_coden.mtno.forge;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class DriveScreen extends AbstractContainerScreen<DriveMenu> {
    DriveScreen(DriveMenu menu,Inventory inv,Component title){super(menu,inv,title);}
    @Override protected void renderBg(GuiGraphics g,float delta,int mx,int my){
        g.pose().pushPose();g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,176,166,0xff527386);g.fill(1,1,175,165,0xff152534);
        g.fill(1,1,175,18,0xff24465e);g.fill(1,1,4,18,0xff52e7db);
        for(var slot:menu.slots){
            g.fill(slot.x-1,slot.y-1,slot.x+17,slot.y+17,slot.index<16?0xff4f9a9c:0xff426075);
            g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0xff0d1a25);
        }
        g.pose().popPose();
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,9,5,0xffeffaff,false);
        int n=0;
        for(int i=0;i<16;i++)if(menu.getSlot(i).hasItem())n++;
        g.drawString(font,n+" / 16",128,5,0xff62efda,false);
        boolean hover=overTransfer(mx,my);
        g.fill(8,63,76,80,hover?0xff397986:0xff186054);
        g.drawCenteredString(font,text(0),42,67,0xff62efda);
        int nmsg=menu.message();
        g.drawString(font,text(nmsg==0?6:nmsg),80,67,nmsg%2==1?0xffffc470:0xffabc2cf,false);
    }
    private Component text(int n){return Component.translatable("gui.mtno.drive."+n);}
    private boolean overTransfer(double x,double y){
        return x>=leftPos+8&&x<leftPos+76&&y>=topPos+63&&y<topPos+80;
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0&&overTransfer(x,y)){
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);return true;
        }
        if(button==1&&menu.getCarried().getItem() instanceof Grade.Kit){
            for(int i=0;i<16;i++){
                var s=menu.getSlot(i);
                if(isHovering(s.x,s.y,16,16,x,y)){
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId,i+1);return true;
                }
            }
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public void render(GuiGraphics g,int x,int y,float delta){
        renderBackground(g);super.render(g,x,y,delta);renderTooltip(g,x,y);
        if(overTransfer(x,y))g.renderComponentTooltip(font,java.util.List.of(text(7),text(8),text(9)),x,y);
    }
}
