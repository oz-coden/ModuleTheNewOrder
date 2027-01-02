package com.oz_coden.mtno;

/** Run without a Minecraft client or server. */
public final class BufferLimitTest {
    private static void check(boolean correct){
        if(!correct)throw new AssertionError();
    }
    public static void main(String[] args){
        BufferLimit quota=new BufferLimit();
        for(long capacity:new long[]{4096,8192,415989582513831936L,Long.MAX_VALUE}){
            for(int rows=0;rows<=4;rows++){
                quota.update(capacity,rows);
                check(quota.ceiling==capacity/Math.max(1,rows));
            }
        }
        quota.adjust(0);
        check(quota.setting==1024);
        for(int n=0;n<100;n++)quota.adjust(2);
        check(quota.setting==BufferLimit.MAX);
        quota.adjust(5);
        check(quota.setting==BufferLimit.MAX);
        for(int n=0;n<100;n++)quota.adjust(1);
        quota.adjust(4);
        check(quota.setting==1);
        quota.adjust(3);quota.waiting=true;
        check(quota.flags()==13);
        quota.adjust(0);quota.update(4096,4);
        check(quota.flags()==14&&quota.ceiling==Long.MAX_VALUE);
        quota.adjust(0);quota.update(4096,4);
        check(quota.flags()==12&&quota.ceiling==1024);
        check(BufferLimit.remaining(1024,300,200)==524);
        check(BufferLimit.remaining(1,Long.MAX_VALUE,Long.MAX_VALUE)==0);
        check(BufferLimit.remaining(Long.MAX_VALUE,100,75)==Long.MAX_VALUE-175);
        System.out.println("Buffer limit modes, flags and bounds passed");
    }
}
