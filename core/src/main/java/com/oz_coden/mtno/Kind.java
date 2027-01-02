package com.oz_coden.mtno;

public enum Kind {
    GENERATOR("signal_generator",0,1), CRUSHER("crusher",4,40), SMELTER("smelter",4,40),
    ROLLER("roller",2,20), CUTTER("cutter",2,20), COMPRESSOR("compressor",4,40),
    ASSEMBLER("assembler",2,20), MODULE("basic_module",0,0), GROWER("grower",4,200),
    FIRE("combustion_generator",0,1), SOLAR("solar_generator",0,1),
    HYDRO("hydro_generator",0,1), WIND("wind_generator",0,1), THERMAL("thermal_generator",0,1),
    BIO("bio_generator",0,1), XP("xp_generator",0,1),
    MELTER("melter",2,80), HEATER("resistive_heater",10,1),
    WASHER("washer",4,40), CENTRIFUGE("centrifuge",6,60), ELECTROLYZER("electrolyzer",10,80),
    REACTOR("chemical_reactor",6,40), DISTILLER("distiller",2,80);
    public boolean fluidProcess(){return this==ELECTROLYZER||this==DISTILLER;}
    public boolean refining(){return this==WASHER||this==CENTRIFUGE||this==REACTOR;}
    public boolean industrial(){return this==HEATER||this==MELTER;}
    public boolean burn(){return this==FIRE||this==BIO;}
    public boolean tank(){return this==HYDRO||this==XP||this==FIRE;}
    public boolean fueled(){return burn()||tank()||this==THERMAL;}
    public boolean source(){return this==GENERATOR||fueled()||this==SOLAR||this==WIND;}

    public final String id;
    public final int power,ticks;
    Kind(String id,int power,int ticks){this.id=id;this.power=power;this.ticks=ticks;}
    public String key(int tier){return key(tier,0);}
    public String key(int tier,int c){if(this==MODULE&&tier>1)return "t"+tier+"_module";return (ticks==0?"":"t"+tier+"_")+Scale.prefix(c)+id;}
    public int slots(){return this==HEATER||fluidProcess()?0:this==MELTER?3:source()&&!burn()&&this!=HYDRO?0:this==ASSEMBLER||this==MODULE?3:1;}
}
