package mtno;

import java.io.*;
import java.math.BigInteger;
import java.util.*;
import mtno.Factory.*;

/** Versioned binary format for trusted local test fixtures. */
public final class Checkpoint {
    private Checkpoint() {}
    private static void writeWork(DataOutput out, Work w) throws IOException {
        out.writeUTF(w.n().toString());
        out.writeUTF(w.d().toString());
    }
    private static Work readWork(DataInput in) throws IOException {
        return new Work(new BigInteger(in.readUTF()),new BigInteger(in.readUTF()));
    }
    public static byte[] encode(State state) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeUTF("MTNO/1");
        out.writeLong(state.tick());
        writeWork(out,state.energy());
        out.writeInt(state.bins().size());
        for (var entry : new TreeMap<>(state.bins()).entrySet()) {
            out.writeUTF(entry.getKey());
            Bin b = entry.getValue();
            out.writeUTF(b.capacity().toString());
            out.writeUTF(b.stock().toString());
            out.writeUTF(b.reserved().toString());
        }
        out.writeInt(state.runs().size());
        for (Run r : state.runs()) {
            Recipe p = r.bank().recipe();
            out.writeUTF(p.input());
            out.writeUTF(p.output());
            out.writeInt(p.yieldCount());
            out.writeInt(p.ticks());
            out.writeInt(p.power());
            out.writeInt(r.bank().count());
            out.writeBoolean(r.work()!=null);
            if (r.work()!=null) writeWork(out,r.work());
        }
        return bytes.toByteArray();
    }
    public static Factory decode(Mode mode, byte[] bytes) throws IOException {
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (!in.readUTF().equals("MTNO/1")) throw new IOException("Unknown format");
        long tick = in.readLong();
        Work energy = readWork(in);
        Map<String,Bin> bins = new HashMap<>();
        int size = in.readInt();
        if (size < 0) throw new IOException("Invalid bin count");
        for (int i=0; i<size; i++) {
            String key = in.readUTF();
            Bin b = new Bin(new BigInteger(in.readUTF()),new BigInteger(in.readUTF()),new BigInteger(in.readUTF()));
            if (bins.put(key,b)!=null) throw new IOException("Duplicate bin");
        }
        List<Run> runs = new ArrayList<>();
        size = in.readInt();
        if (size < 0) throw new IOException("Invalid run count");
        for (int i=0; i<size; i++) {
            Recipe p = new Recipe(in.readUTF(),in.readUTF(),in.readInt(),in.readInt(),in.readInt());
            runs.add(new Run(new Bank(p,in.readInt()),in.readBoolean()?readWork(in):null));
        }
        if (in.available()!=0) throw new IOException("Trailing data");
        return Factory.restore(mode,new State(tick,energy,bins,runs));
    }
}
