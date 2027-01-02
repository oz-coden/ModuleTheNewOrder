package com.oz_coden.mtno;

// Generated from tools/metals.tsv by tools/resources.py.
public enum Metal {
    IRON(0xc6cacf,1,false), COPPER(0xe78d55,1,false), GOLD(0xffcb52,1,false),
    TIN(0xb7dce4,1,true),
    LEAD(0x7977a2,1,true),
    SILVER(0xd8d2ff,1,true),
    NICKEL(0xc9bc82,1,true),
    ZINC(0x90b9a0,1,true),
    ALUMINUM(0xd1e3ea,1,true),
    BRONZE(0xd98945,1,false),
    BRASS(0xe6bc4b,1,false),
    STEEL(0x7a9bae,1,false),
    INVAR(0x95b6af,2,false),
    ELECTRUM(0xf5e990,2,false);
    public final int color,tier;
    public final boolean ore;
    public final String id;
    Metal(int color,int tier,boolean ore){
        this.color=color;this.tier=tier;this.ore=ore;id=name().toLowerCase(java.util.Locale.ROOT);
    }
    public boolean vanilla(){return ordinal()<3;}
}
