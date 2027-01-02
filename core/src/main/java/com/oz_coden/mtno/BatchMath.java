package com.oz_coden.mtno;

/** Deterministic work and thermal accounting, shared by physical and virtual machines. */
public final class BatchMath {
    private BatchMath(){}
    public record Step(double progress,double debit,int active){}
    public record Heat(long produced,double carry,double debit){}
    public static double request(double work,int ticks,Tuning.Drive full){
        return Math.max(0,Math.min(ticks-work,full.rate()))*full.cost();
    }
    public static Step advance(double work,int ticks,double budget,Tuning.Drive drive){
        if(budget<=0||drive.cost()<=0)return new Step(work,0,0);
        double delta=Math.max(0,Math.min(ticks-work,Math.min(drive.rate(),budget/drive.cost())));
        double next=work+delta;
        return new Step(next>=ticks-1e-9?ticks:next,delta*drive.cost(),drive.active());
    }
    public static Heat convert(double carry,double available,long room){
        double debit=Math.max(0,Math.min(available,(room-carry)*1.25));
        double exact=carry+debit*0.8;
        long units=Math.min(room,(long)Math.floor(exact+1e-9));
        return new Heat(units,Math.max(0,exact-units),debit);
    }
    public static int thermalCost(int nominal,int tier){
        return (int)(((long)nominal*Tuning.quarters(tier)) / (4L<<(tier-1)));
    }
}
