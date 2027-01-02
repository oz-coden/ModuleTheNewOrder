package com.oz_coden.mtno;

/** Per-product targets in whole storage units. Zero means auto, -1 means uncapped. */
public final class BufferLimit {
    public static final long MAX=1L<<62;
    public long setting;
    public boolean spill;
    // 0 global routing, 1 overflow, 2 direct, 3 internal, 4 output slot
    public int delivery;
    public void route(int value){
        delivery=Math.floorMod(value,5);
        spill=delivery==1||delivery==2;
    }
    public long ceiling,stored;
    public boolean waiting;
    public void update(long capacity,int rows){
        ceiling=setting<0?Long.MAX_VALUE:setting==0?capacity/Math.max(1,rows):setting;
    }
    public void adjust(int action){
        long current=setting>0?setting:1024;
        switch(action){
            case 0 -> setting=setting==0?1024:setting>0?-1:0;
            case 1 -> setting=Math.max(1,current/2);
            case 2 -> setting=Math.min(MAX/2,current)*2;
            case 3 -> route(delivery+1);
            case 4 -> setting=Math.max(1,current-1);
            case 5 -> setting=Math.min(MAX,current+1);
            default -> throw new IllegalArgumentException();
        }
    }
    public int flags(){return (setting==0?0:setting>0?1:2)|(spill?4:0)|(waiting?8:0)|(delivery>1?delivery<<4:0);}
    public static long remaining(long bound,long used,long reserved){
        return Math.max(0,Math.max(0,bound-used)-reserved);
    }
}
