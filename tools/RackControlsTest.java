package com.oz_coden.mtno.forge;

public final class RackControlsTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        int x=162-(512-294)/2,y=71-(271-230)/2;
        check(RackControls.hit(x,y,true)==21);
        check(RackControls.lane(21)==1);
        for(int i=0;i<4;i++)for(boolean reverse:new boolean[]{false,true}){
            int id=RackControls.hit(53,21+22*i,reverse);
            check(id==(reverse?20:16)+i&&RackControls.lane(id)==i);
        }
        for(int a=-1;a<=294;a++)for(int b=-1;b<=230;b++)for(boolean reverse:new boolean[]{false,true}){
            int lane=RackControls.lane(RackControls.hit(a,b,reverse));
            int expected=a>=29&&a<169&&b>=21&&b<107&&(b-21)%22<20?(b-21)/22:-1;
            check(lane==expected);
        }
        for(int id=-128;id<=127;id++)if(id<16||id>=24)check(RackControls.lane(id)==-1);
        System.out.println("Hover regression and all panel coordinates passed");
    }
}
