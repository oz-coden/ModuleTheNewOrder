import com.oz_coden.mtno.JobGraph;
import com.oz_coden.mtno.Kind;
import java.lang.management.ManagementFactory;
import java.util.*;

/** Optional JDK diagnostic. Measures allocations during compilation, not retained heap or TPS. */
public class JobAllocations {
    static volatile Object sink;
    static final com.sun.management.ThreadMXBean bean=
            ManagementFactory.getPlatformMXBean(com.sun.management.ThreadMXBean.class);

    static long sample(int n,int repeats){
        var stock=Map.of("input",n);
        var steps=List.of(new JobGraph.Step<>(Kind.DISTILLER,1,stock,Map.of("output",n)));
        var bytes=new long[repeats];
        for(int i=0;i<repeats;i++){
            long before=bean.getCurrentThreadAllocatedBytes();
            sink=new JobGraph<>(stock,steps);
            bytes[i]=bean.getCurrentThreadAllocatedBytes()-before;
        }
        Arrays.sort(bytes);
        return bytes[repeats/2];
    }

    public static void main(String[] args){
        if(bean==null||!bean.isThreadAllocatedMemorySupported())throw new UnsupportedOperationException("Allocation counters unavailable");
        if(!bean.isThreadAllocatedMemoryEnabled())bean.setThreadAllocatedMemoryEnabled(true);
        sample(1,10000);
        for(int n:new int[]{1,1000,1000000})
            System.out.println(n+" units: "+sample(n,11)+" bytes (median of 11)");
    }
}
