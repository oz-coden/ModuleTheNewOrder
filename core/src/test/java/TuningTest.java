import com.oz_coden.mtno.Tuning;

/** Compare automatic control with all possible fixed-card choices. */
public final class TuningTest {
    public static void main(String[] args){
        int checks=0;
        for(int tier=1;tier<=7;tier++)for(int speed=0;speed<=8;speed++)for(int eco=0;eco<=8;eco++){
            var fixed=Tuning.select(tier,speed,eco,4,9,false,1);
            for(int i=0;i<=100;i++){
                double fraction=i/100.0;
                var auto=Tuning.select(tier,speed,eco,4,9,true,fraction);
                double budget=fixed.demand()*fraction,best=-1;
                int winner=-1;
                for(int cards=0;cards<=speed;cards++){
                    var option=Tuning.select(tier,cards,eco,4,9,false,1);
                    double effective=Math.min(option.rate(),budget/option.cost());
                    if(effective>best){best=effective;winner=cards;}
                }
                if(Math.abs(auto.rate()-best)>1e-9||winner!=auto.active()||auto.demand()>budget+1e-9)
                    throw new AssertionError(tier+" "+speed+" "+eco+" "+i);
                checks++;
            }
        }
        System.out.println(checks+" operating points passed");
        int mixed=0;
        for(int t=1;t<=7;t++)for(int st=1;st<=7;st++)for(int et=1;et<=7;et++)
            for(int s=0;s<=8;s++)for(int e=0;e<=8;e++){
                var full=Tuning.select(t,s,st,e,et,4,1,false,1);
                int a=st<=t?s*st:0,b=et<=t?e*et:0;
                double base=1<<(t-1);
                double per=StrictMath.round(4*StrictMath.pow(2,5.0*(t-1)/6));
                if(Math.abs(full.rate()/base-StrictMath.pow(2,a/28.0))>1e-7||
                        Math.abs(full.cost()*base/per-StrictMath.pow(2,(a-2*b)/112.0))>1e-7)
                    throw new AssertionError(t+" "+st+" "+et+" "+s+" "+e);
                mixed++;
            }
        System.out.println(mixed+" card grade combinations passed");
    }
}
