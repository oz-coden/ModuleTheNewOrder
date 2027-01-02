package com.oz_coden.mtno;

import java.math.BigInteger;
import com.oz_coden.mtno.Factory.Work;

/** Base work units are unmodified machine ticks, not completed recipes. */
public final class Tuning {
    public static final long Q=1L<<24;
    // The same quarter-unit multiplier drives generation and machine demand.
    private static final int[] QUARTERS={0,4,7,13,23,40,72,128};
    public static int quarters(int tier){return QUARTERS[tier];}
    private static final double[] RATE=new double[57],COST=new double[169];
    static {
        for(int i=0;i<=56;i++)RATE[i]=quantize(StrictMath.pow(2,i/28.0));
        for(int i=-112;i<=56;i++)COST[i+112]=quantize(StrictMath.pow(2,i/112.0));
    }
    private static double quantize(double x){return Math.round(Q*x)/(double)Q;}
    // Multipliers use Q24. A finer lattice for accumulated work keeps a
    // repeating power share (e.g. 1/3) from costing an extra game tick.
    private static final long STEPS=1L<<48;
    public record Drive(double rate,double cost,int active) {
        public double demand(){return rate*cost;}
        public Work advance(double fraction){
            return new Work(BigInteger.valueOf((long)Math.ceil(rate*fraction*STEPS)),BigInteger.valueOf(STEPS));
        }
    }
    public static Drive select(int tier,int speed,int efficiency,int nominal,int lanes,boolean auto,double fraction){
        return select(tier,speed,tier,efficiency,tier,nominal,lanes,auto,fraction);
    }
    public static Drive select(int tier,int speed,int speedTier,int efficiency,int ecoTier,
                               int nominal,int lanes,boolean auto,double fraction){
        if(speedTier>tier||speedTier<=0){speed=0;speedTier=0;}
        if(ecoTier>tier||ecoTier<=0){efficiency=0;ecoTier=0;}
        double base=1<<(tier-1),cost=nominal*(quarters(tier)/4.0)*lanes/base;
        int s=Math.min(8,speed),offset=112-2*Math.min(8,efficiency)*ecoTier;
        double budget=base*RATE[s*speedTier]*cost*COST[s*speedTier+offset]*fraction;
        if(auto)while(s>0&&budget<=base*RATE[(s-1)*speedTier]*cost*COST[s*speedTier+offset])s--;
        double unit=cost*COST[s*speedTier+offset];
        return new Drive(Math.min(base*RATE[s*speedTier],budget/unit),unit,s);
    }
    public static double ticks(Work w){return w.n().doubleValue()/w.d().doubleValue();}
    public static Work difference(Work a,Work b){
        return new Work(a.n().multiply(b.d()).subtract(b.n().multiply(a.d())),a.d().multiply(b.d()));
    }
    private Tuning(){}
}
