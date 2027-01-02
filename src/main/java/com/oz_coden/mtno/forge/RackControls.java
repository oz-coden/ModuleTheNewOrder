package com.oz_coden.mtno.forge;

/** Keep navigation IDs separate from row numbers, including reverse selection. */
final class RackControls {
    static final int ROWS=4, NEXT=16, PREV=20, ROUTE=24;
    static final int X=29, WIDTH=140, HEIGHT=20;
    static int top(int row){return 21+row*22;}
    static int hit(double x,double y,boolean reverse){
        if(x>=X&&x<X+WIDTH)for(int i=0;i<ROWS;i++){
            int top=top(i);
            if(y>=top&&y<top+HEIGHT)return (reverse?PREV:NEXT)+i;
        }
        return -1;
    }
    static int lane(int id){return id>=NEXT&&id<ROUTE?(id-NEXT)%ROWS:-1;}
    private RackControls(){}
}
