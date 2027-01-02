package com.oz_coden.mtno.forge;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import com.oz_coden.mtno.forge.TerminalPackets.Notice;

/** Run against development classes with Minecraft and Forge on the classpath. */
public final class OrderNoticeTest {
    public static void main(String[] args) {
        var wire=new FriendlyByteBuf(Unpooled.buffer());
        try{
            Component item=Component.translatable("item.minecraft.copper_ingot");
            var notice=new Notice(37,"missing",0,"mtno:basic_circuit",
                    List.of(OrderHelp.text("item",item,13),OrderHelp.text("space",8L)));
            notice.write(wire);
            new Notice(37,"ordered",8,"",List.of()).write(wire);
            var report=Notice.read(wire);
            if(!report.recipe().equals(notice.recipe())||report.window()!=37||!report.key().equals("missing")
                    ||report.details().size()!=2||!(report.details().get(0).getContents() instanceof TranslatableContents c)
                    ||!c.getKey().equals("gui.mtno.need.item")||!c.getArgs()[1].toString().equals("13"))
                throw new AssertionError(report);
            var next=Notice.read(wire);
            if(next.crafts()!=8||!next.details().isEmpty()||wire.isReadable())throw new AssertionError(next);
            var quote=new TerminalPackets.Quote(1,"mtno:basic_circuit",10,7,
                    List.of(Component.literal("Summary"),Component.translatable("gui.mtno.jobs.summary",10,12,2)));
            var lease=java.util.UUID.randomUUID();
            var orders=new TerminalPackets.Orders(1,List.of(new TerminalPackets.JobLine(lease,item,3,6,
                    "running",List.of(item,TerminalMenu.jobText("counts",1,1,1),
                            TerminalMenu.jobText("next",item),TerminalMenu.jobText("fluid",item,7000)))));
            quote.write(wire);orders.write(wire);
            var q=TerminalPackets.Quote.read(wire);
            var jobs=TerminalPackets.Orders.read(wire);
            if(q.token()!=7||q.quantity()!=10||q.lines().size()!=2||jobs.jobs().size()!=1||
                !jobs.jobs().get(0).id().equals(lease)||jobs.jobs().get(0).done()!=3||wire.isReadable())
                throw new AssertionError(q);
            var info=jobs.jobs().get(0).info();
            if(info.size()!=4||!(info.get(1).getContents() instanceof TranslatableContents counts)
                    ||!counts.getKey().equals("gui.mtno.jobs.counts")||counts.getArgs().length!=3
                    ||!(info.get(3).getContents() instanceof TranslatableContents fluid)
                    ||!fluid.getArgs()[1].toString().equals("7000"))throw new AssertionError(info);
            var gas=new TerminalPackets.Quote(2,"mtno:fluid/oxygen",512000,19,List.of(
                    TerminalMenu.jobText("summaryMB",512000,512000,0),TerminalMenu.jobText("hu",item,640)));
            gas.write(wire);
            var parsed=TerminalPackets.Quote.read(wire);
            if(!parsed.recipe().equals(gas.recipe())||parsed.quantity()!=512000||parsed.lines().size()!=2
                    ||wire.isReadable())throw new AssertionError(parsed);
            var totals=TerminalPackets.emptyStats();
            totals[14]=java.math.BigInteger.valueOf(25);
            new TerminalPackets.Stats(2,totals,List.of(),false).write(wire);
            var state=TerminalPackets.Stats.read(wire);
            if(!java.util.Arrays.equals(state.values(),totals)||wire.isReadable())throw new AssertionError(state);
            System.out.println("Order notice, quote and queue round trips passed");
        }finally{wire.release();}
    }
}
