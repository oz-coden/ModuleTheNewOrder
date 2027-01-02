package com.oz_coden.mtno;

public enum Medium {
    ITEM("item_pipe","item_cell","SU",4000), POWER("power_cable","power_cell","BE",125),
    FLUID("fluid_pipe","fluid_cell","mB",4), HEAT("heat_conduit","heat_cell","HU",125);
    public final String line,cell,unit;
    public final java.math.BigInteger cost;
    Medium(String line,String cell,String unit,int cost){
        this.line=line;this.cell=cell;this.unit=unit;
        this.cost=java.math.BigInteger.valueOf(cost);
    }
}
