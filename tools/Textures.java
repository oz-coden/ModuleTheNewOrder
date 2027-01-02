import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/** Run from the project root with java tools/Textures.java. */
public final class Textures {
    static final int D=0x101e30,N=0x24364b,S=0x415970,M=0x738da5,L=0xabc6d6,W=0xe6f7fa,
        T=0x3aead5,B=0x369bfc,Y=0xffc75d,O=0xf0793c;
    static BufferedImage img;
    static Graphics2D g;
    static final String[] names={"signal_generator","crusher","smelter","roller","cutter","compressor","assembler","grower","combustion_generator","solar_generator","hydro_generator","wind_generator","thermal_generator","bio_generator","xp_generator","melter","resistive_heater","washer","centrifuge","electrolyzer","chemical_reactor","distiller"};
    static final int[] accents={Y,0x72c4ff,0xff8457,T,0xcc9cff,0xffb764,0x9bea73,0x54ff98,0xff6932,0xffde56,0x46adff,0xb6f5ff,0xff7846,0x69dd5a,0xceff45,0xff9d36,0xff5442,0x59caff,0xffbb60,0x5effdf,0xe893ff,0x8ad8ff};
    static final String[][] signs={
        {"...###..","..###...","..##....",".######.","....##..","...##...","..##....","..#....."},
        {"#..##..#","########",".##..##.","........","..#..#..",".######.","########","#.#..#.#"},
        {"....#...","...##...","...###..",".#.###..",".######.",".##.###.",".#...##.","..###..."},
        {"..####..",".#....#.",".#....#.","..####..","########","..####..",".#....#.","..####.."},
        {"....#...",".#.###..",".######.","###..###",".##..##.","#######.",".#.###..","...#...."},
        {"########","..####..","...##...","########","........",".######.","........","########"},
        {"..#..#..",".######.","##....##",".#.##.#.",".#.##.#.","##....##",".######.","..#..#.."},
        {".....###","###.###.","####.#..","..###...","...#....",".######.","..####..","...##..."},
        {"..#..#..",".##.##..","##..###.","###.####",".######.","..####..","........","########"},
        {"...##...",".#....#.","..####..","#.####.#","#.####.#","..####..",".#....#.","...##..."},
        {"...##...","...##...","..####..",".######.","########","#.######",".#..###.","..####.."},
        {"...#.##.","#..###..","###.#...","..####..","..####..","...#.###","..###..#",".##.#..."},
        {".#..#..#","#..#..#.",".#..#..#","........","########","........",".#.##.#.","..####.."},
        {".....###","..######",".####.##",".###.###","###.###.","##.###..",".##.....","#......."},
        {"..####..",".######.","##....##","##.##.##","##.##.##","##....##",".######.","..####.."}
        ,{"..#..#..",".#..#...","########",".######.",".#....#.","..####..",".......#","......##"}
        ,{"...#..#.","..#..#..",".#..#...","........","##..##..","#.##..##","........","########"}
        ,{"...##...","..####..",".######.",".##..##.","..####..","........","##..##..","..##..##"}
        ,{"..###...","...##..#","#..#..##","###..###","###..###","##..#..#","#..##...","...###.."}
        ,{"..#..#..",".##..##.","..#.....",".....##.","##....#.","##.##.##","##....##",".######."}
        ,{"..####..","...##...","...##...","..#..#..",".#....#.",".######.","###.####",".######."}
        ,{"..##....","..#####.","..##..#.",".#..#.#.","#....#..","#.##.###","######.#",".####.##"}
    };
    static void start(){
        img=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        g=img.createGraphics();
    }
    static void save(String file)throws IOException{
        g.dispose();
        File f=new File("src/main/resources/assets/mtno/textures/"+file+".png");
        f.getParentFile().mkdirs();
        ImageIO.write(img,"png",f);
    }
    static void rect(int x,int y,int w,int h,int color){
        g.setColor(new Color(color));g.fillRect(x,y,w,h);
    }
    static void dot(int x,int y,int c){rect(x,y,1,1,c);}
    static int dark(int c){return new Color(c).darker().getRGB();}
    static int light(int c){return new Color(c).brighter().getRGB();}
    static void frame(){
        start();
        rect(0,0,16,16,D);
        rect(1,1,14,14,S);
        rect(1,1,14,12,M);
        rect(1,1,14,1,W);rect(1,2,1,11,L);
        rect(3,2,10,11,N);
        rect(2,3,12,9,D);
        for(int x:new int[]{1,13}){
            rect(x,1,2,2,L);dot(x,1,W);dot(x+1,2,S);
            rect(x,12,2,2,L);dot(x,12,W);dot(x+1,13,S);
            rect(x,6,2,3,S);
        }
    }
    static final int[] STRIPE={0xb7c8d6,0x61d7ff,0x67e59c,0xffc64d,0xff856b,0xc095ff,0xff78d4};
    static void gradeFrame(int tier){
        int c=STRIPE[tier-1];
        for(int x:new int[]{1,14}){
            rect(x,3,1,9,dark(c));rect(x,3,1,4,c);dot(x,3,light(c));
        }
        rect(1,14,14,1,N);
        for(int j=0;j<7;j++)dot(1+2*j,14,j<tier?c:D);
        rect(3,1,10,1,c);rect(3,1,3,1,light(c));
    }
    static void graded()throws IOException{
        for(int t=1;t<=7;t++){
            String pre="block/t"+t+"_";
            frame();gradeFrame(t);
            for(int y=4;y<=11;y+=2){rect(4,y,8,1,S);rect(4,y,4,1,M);}
            rect(4,12,8,1,STRIPE[t-1]);save(pre+"side");
            frame();gradeFrame(t);
            for(int y=4;y<=10;y+=3){rect(4,y,8,2,S);rect(5,y,6,1,D);}
            rect(4,12,8,1,STRIPE[t-1]);save(pre+"top");
            for(int j=0;j<names.length;j++)for(boolean on:new boolean[]{false,true}){
                frame();gradeFrame(t);
                int c=accents[j];
                if(on)rect(3,3,10,9,dark(dark(dark(dark(c)))));
                for(int y=0;y<8;y++)for(int x=0;x<8;x++)
                    if(signs[j][y].charAt(x)=='#')dot(x+4,y+3,on?(x+y<6?W:light(c)):(x+y<8?c:dark(c)));
                rect(4,12,8,2,D);rect(5,12,6,1,on?T:S);
                if(on)rect(5,12,2,1,W);
                save(pre+names[j]+(on?"_on":""));
            }
        }
    }
    static void machines()throws IOException{
        frame();
        for(int y=4;y<=11;y+=2){
            rect(4,y,8,1,S);rect(4,y,5,1,M);
        }
        rect(4,13,8,1,N);rect(4,13,3,1,B);
        save("block/side");
        frame();rect(3,2,10,11,S);rect(4,3,8,9,M);
        for(int i=0;i<3;i++){
            rect(5,4+i*3,6,2,N);rect(6,4+i*3,5,1,D);
        }
        rect(4,13,8,1,N);save("block/top");
        frame();rect(3,3,10,10,D);rect(5,5,6,6,B);
        rect(4,7,8,2,T);rect(7,4,2,8,T);rect(7,7,2,2,W);save("block/water_pump");
        frame();rect(3,3,10,10,D);
        for(int i=0;i<3;i++){rect(4,4+3*i,8,2,i==2?B:O);rect(4,4+3*i,3,1,i==2?T:Y);}
        save("block/heat_exchanger");
        start();rect(1,2,14,12,D);rect(2,3,12,10,M);rect(3,4,10,8,N);rect(4,11,8,1,B);
        for(int i:new int[]{3,8}){rect(i,5,5,5,T);rect(i+1,6,3,3,N);}
        rect(7,6,2,3,W);save("item/infinite_water_cell");
    }
    static void pixels(int[] palette,String... lines){
        if(lines.length!=16)throw new IllegalArgumentException("Height "+lines.length);
        for(int y=0;y<16;y++){
            if(lines[y].length()!=16)throw new IllegalArgumentException(lines[y]);
            for(int x=0;x<16;x++){
                char value=lines[y].charAt(x);
                if(value!='.')dot(x,y,palette[value-'0']);
            }
        }
    }
    static void rocks()throws IOException{
        for(boolean deep:new boolean[]{false,true}){
            start();
            // The block model supplies the host rock from the active resource pack.
            // Cobalt seams have an upper bevel, a saturated face and a recessed edge.
            pixels(deep?new int[]{0x181937,0x141a71,0x132ebc,0x1a4bfa,0x3b74ff,0x649eff}
                       :new int[]{0x313454,0x181d82,0x142dc5,0x1746fa,0x3876ff,0x74afff},
                    "................",
                    "..00......00....",
                    ".0541....04320..",
                    "..32....0531....",
                    ".....00..21...0.",
                    "....042......031",
                    "....21..00....2.",
                    ".00....0431.....",
                    ".431...252......",
                    "..2....11...00..",
                    ".....0.....0531.",
                    "....041...042...",
                    ".0..32.....1....",
                    "031.....00...04.",
                    ".2.....0431.....",
                    "........21......");
            save("block/"+(deep?"deepslate_":"")+"bluestone_ore");
        }
        start();
        pixels(new int[]{0x081058,0x0d1886,0x112bb6,0x143de1,0x1751ff,0x2670ff,0x5999ff},
                "0111111111111110",
                "1466555444544431",
                "1565444434334531",
                "1554333323333431",
                "1543343334433421",
                "1443432233344321",
                "1444432343233321",
                "1533323432243321",
                "1433334323343421",
                "1443323333433421",
                "1443432223343321",
                "1533443333433321",
                "1444334333333421",
                "1444433443344321",
                "1333222223222221",
                "0111111111111110");
        save("block/bluestone_block");
    }
    static void powder(String metal)throws IOException{
        int[] palette=switch(metal){
            case "bluestone" -> new int[]{0x080d59,0x0e1b8b,0x152ccb,0x194bff,0x3676ff,0x67a6ff};
            case "iron" -> new int[]{0x474954,0x626979,0x919dab,0xb7c5cf,0xd6e2e8,0xf5fcff};
            case "gold" -> new int[]{0x6b3808,0xb26817,0xeaa62d,0xffce39,0xffeb66,0xfff9b3};
            case "copper" -> new int[]{0x522c28,0x803d2b,0xb95632,0xda7744,0xf69b60,0xffcd94};
            default -> throw new IllegalArgumentException(metal);
        };
        start();
        pixels(palette,
                "................",
                ".........0......",
                "........0420....",
                ".........10.....",
                "...00..00.......",
                "..04200430...0..",
                "...1.045321.031.",
                "....04353421.0..",
                "...0434323430...",
                "..054323332210..",
                ".04322324211210.",
                "0421343321232210",
                ".01222132221100.",
                "...0011121000...",
                ".....00000......",
                "................");
        save("item/"+metal+"_dust");
    }
    static void material(String metal,int c)throws IOException{
        int d=dark(c),e=dark(d),h=light(c);
        if(custom==0)powder(metal);
        else {start();for(int y=4;y<=13;y++){
            int w=Math.min(6,(y-3)*2/3);rect(7-w,y,2*w+2,1,e);
            for(int x=8-w;x<=7+w;x++)dot(x,y,(x+y*3)%5==1?h:x+y>18?d:c);
        }dot(3,7,c);dot(12,9,d);dot(11,6,h);save("item/"+metal+"_dust");}
        if(metal.equals("bluestone"))return;
        start();
        for(int i=0;i<11;i++){
            rect(12-i,1+i,3,3,e);rect(12-i,1+i,2,2,c);dot(12-i,1+i,h);
        }
        rect(1,12,2,2,d);dot(2,12,W);
        save("item/"+metal+"_rod");
        start();
        for(int i=0;i<7;i++){
            rect(1+i,9-i,8,5,e);rect(1+i,9-i,8,3,d);
            rect(1+i,9-i,7,2,c);dot(1+i,9-i,h);
        }
        rect(7,3,7,1,h);rect(1,11,8,1,h);dot(3,7,W);
        save("item/"+metal+"_plate");
        start();
        rect(3,1,10,2,S);rect(3,1,10,1,L);
        rect(3,12,10,2,N);rect(3,12,10,1,L);
        for(int y=3;y<=10;y+=2){
            rect(4,y,8,2,d);rect(4,y,7,1,c);rect(5,y,2,1,h);
        }
        rect(12,9,2,4,d);rect(13,12,2,3,c);dot(14,14,h);
        save("item/"+metal+"_wire");
    }
    static void parts()throws IOException{
        start();
        rect(1,1,14,14,D);rect(2,2,12,12,M);rect(3,3,10,10,N);rect(4,4,8,8,D);
        for(int x:new int[]{1,11})for(int y:new int[]{1,11}){
            rect(x,y,4,4,0xac5633);rect(x,y,3,3,0xeb945d);dot(x+1,y+1,W);
        }
        rect(5,1,6,1,W);rect(1,5,1,6,L);save("item/basic_casing");
        start();
        for(int x=2;x<15;x+=3)rect(x,1,2,14,Y);
        rect(1,3,14,10,D);rect(2,4,12,8,0x175460);
        for(int y=5;y<12;y+=3)rect(2,y,12,1,T);
        rect(4,4,8,8,D);rect(5,5,6,6,0x2061d1);rect(6,6,4,4,B);rect(6,6,2,1,W);
        save("item/basic_circuit");
        start();
        for(int x=0;x<16;x++)for(int y=0;y<16;y++){
            double r=Math.hypot(x-7.5,y-7.5);
            double a=Math.atan2(y-7.5,x-7.5);
            if(r>=2&&r<=(Math.cos(a*8)>0?7.7:5.7)){
                dot(x,y,r<3.5?(x+y<15?Y:O):r<4.5?S:(x+y<14?L:M));
            }
        }
        save("item/basic_gear");
    }
    static void network()throws IOException{
        frame();
        rect(4,1,8,1,T);
        for(int n=0;n<4;n++){
            int x=4+6*(n%2),y=4+5*(n/2);
            rect(x,y,2,2,B);dot(x,y,W);
            rect(n%2==0?5:9,y+1,2,1,T);
            rect(6+3*(n%2),n<2?5:7,1,4,T);
        }
        rect(6,6,4,4,N);rect(7,7,2,2,T);dot(7,7,W);
        rect(4,13,8,1,D);rect(5,13,6,1,T);
        save("block/controller");
        frame();
        rect(4,1,8,1,0x96a8ff);
        for(int x=3;x<13;x+=5)for(int y=3;y<12;y+=2){
            rect(x,y,4,1,S);rect(x,y,1,1,y>8?M:T);
            rect(x+1,y,2,1,L);
        }
        rect(4,13,8,1,N);dot(5,13,T);dot(7,13,Y);dot(9,13,B);dot(11,13,O);
        save("block/drive");
        frame();
        rect(4,1,8,1,B);rect(3,3,10,7,0x0a394f);
        rect(4,4,8,1,B);rect(4,6,3,1,T);rect(8,6,3,1,L);
        rect(4,8,4,1,W);rect(9,8,1,1,T);
        rect(5,11,6,1,S);rect(4,12,8,2,N);
        for(int i=5;i<12;i+=2)dot(i,12,L);
        save("block/terminal");
        frame();
        rect(3,2,10,12,D);rect(2,3,12,10,D);
        rect(5,2,6,1,0xb899ff);rect(5,13,6,1,0x6552b4);
        for(int i=0;i<2;i++){
            int x=i==0?2:13;
            rect(x,6,1,4,T);rect(x+(i==0?1:-1),5,1,1,T);rect(x+(i==0?1:-1),10,1,1,B);
            rect(x+(i==0?2:-2),6,1,4,B);
        }
        rect(6,6,4,4,0x7965cd);rect(7,5,2,6,0xb992ff);rect(7,7,2,2,W);
        save("block/wireless_relay");
        start();
        rect(3,4,10,11,D);rect(4,3,8,13,D);rect(4,4,8,10,M);
        rect(4,5,8,8,N);rect(5,6,6,6,0x123e53);
        rect(7,8,2,2,W);rect(6,9,4,1,T);rect(7,10,2,1,B);
        rect(6,13,4,1,0xb992ff);
        rect(11,1,2,5,D);dot(12,2,T);rect(5,1,4,1,0xc7acff);dot(4,2,0xb992ff);dot(9,2,0xb992ff);
        rect(6,3,2,1,T);save("item/wireless_terminal");
        String[] lines={"item_pipe","power_cable","fluid_pipe","heat_conduit","unified_cable"};
        String[] kinds={"item","power","fluid","heat","unified"};
        String[][] symbols={{"####","#..#","#..#","####"},{".##.","##..",".###","..#."},
                {"..#.",".##.","####",".##."},{"#.#.",".#.#","#.#.",".#.#"}};
        for(int i=0;i<5;i++){
            int c=new int[]{T,Y,B,O,0xc69aff}[i];
            start();
            // Default model UVs sample the center six pixels along each axis.
            rect(0,0,16,16,N);
            for(int j=0;j<16;j++){
                int a=Math.min(j,15-j);
                int color=a==5?D:a==6?dark(c):a==7?c:a==3?M:a==2?D:S;
                rect(j,0,1,16,color);
                rect(0,j,16,1,color);
            }
            rect(5,0,6,16,D);rect(6,0,4,16,dark(c));rect(7,0,2,16,c);
            rect(0,5,16,6,D);rect(0,6,16,4,dark(c));rect(0,7,16,2,c);
            for(int j:new int[]{1,12}){
                rect(j,5,3,6,D);rect(j+1,5,1,6,L);
                rect(5,j,6,3,D);rect(5,j+1,6,1,L);
            }
            rect(5,5,6,6,D);rect(6,6,4,4,dark(c));rect(7,7,2,2,c);dot(7,7,W);
            if(i==4){
                for(int j=0;j<4;j++){
                    int color=new int[]{T,Y,B,O}[j];
                    rect(6+j,0,1,16,color);rect(0,6+j,16,1,color);
                }
                rect(5,5,6,6,D);rect(6,6,4,4,c);rect(7,7,2,2,W);
            }
            save("block/"+lines[i]);
            for(int t=1;t<=7;t++){
            start();
            rect(3,1,10,14,D);rect(2,2,12,12,D);rect(3,2,10,11,M);
            rect(3,2,9,1,W);rect(3,3,1,9,L);rect(4,4,8,7,N);
            rect(5,3,6,1,c);rect(5,5,6,5,D);
            if(i==4){
                rect(6,5,2,2,T);rect(8,5,2,2,Y);rect(6,7,2,2,B);rect(8,7,2,2,O);
            }else for(int y=0;y<4;y++)for(int x=0;x<4;x++)
                if(symbols[i][y].charAt(x)=='#')dot(6+x,5+y,x+y==1?W:c);
            rect(4,11,8,1,L);rect(4,12,8,2,N);
            for(int x=5;x<12;x+=2)rect(x,12,1,2,Y);
            dot(12,3,c);
            rect(3,2,10,1,STRIPE[t-1]);
            rect(3,3,1,9,STRIPE[t-1]);
            for(int j=0;j<7;j++)dot(4+j,10,j<t?STRIPE[t-1]:D);
            String prefix="item/t"+t+"_";
            save(prefix+kinds[i]+"_cell");
            variants(prefix,kinds[i]+"_cell");
            }
        }
        start();rect(2,4,12,8,D);rect(4,2,8,12,D);rect(3,5,10,6,M);rect(5,3,6,10,M);
        rect(4,4,4,4,T);rect(8,4,4,4,Y);rect(4,8,4,4,B);rect(8,8,4,4,O);
        rect(6,6,4,4,N);rect(7,7,2,2,W);save("item/integration_core");
        start();rect(3,1,10,14,D);rect(4,2,8,12,L);rect(5,3,6,6,N);
        rect(6,5,1,3,T);rect(8,4,1,4,Y);rect(10,6,1,2,B);rect(5,10,6,3,S);rect(7,10,2,2,T);
        save("item/storage_meter");
    }
    static void modules()throws IOException{
        for(boolean active:new boolean[]{false,true}){
            frame();
            rect(4,1,8,1,0xb4a3ff);rect(4,1,2,1,W);
            rect(3,3,10,9,D);rect(5,4,6,6,active?T:S);rect(6,5,4,4,D);
            for(int dx:new int[]{3,9})for(int dy:new int[]{3,8}){
                rect(dx,dy,4,4,active?0xcebcff:0x8070c4);
                rect(dx+1,dy+1,2,2,active?T:N);dot(dx,dy,active?W:L);
            }
            rect(7,6,2,2,active?W:B);rect(4,13,8,1,N);
            for(int i=0;i<4;i++)dot(4+i*2,13,active?T:M);
            save("block/basic_module"+(active?"_on":""));
        }
    }
    static void upgrades()throws IOException{
        int[] colors={0x72d6fb,0x69e1a1,0xffc34c,0xfd8978,0xc194ff,0xff75cf,Y,T};
        for(int i=0;i<8;i++){
            int c=colors[i];
            start();
            rect(2,1,12,13,D);rect(1,3,14,9,D);rect(3,2,10,11,S);
            rect(3,2,10,1,L);rect(2,3,1,8,M);rect(4,3,8,9,N);
            for(int x=3;x<14;x+=2)rect(x,13,1,2,Y);
            rect(3,3,1,3,c);rect(12,8,1,3,c);
            if(i<6){
                for(int x=0;x<6;x++){
                    int h=3-Math.min(x,5-x);
                    rect(5+x,4+h,1,2,c);
                    dot(5+x,4+h,W);
                    dot(5+x,11,x<=i?c:D);
                }
                rect(7,7,2,3,c);
            }else if(i==6){
                for(int j=0;j<2;j++)for(int y=0;y<6;y++)rect(4+j*4+Math.min(y,5-y),5+y,2,1,c);
            }else{
                rect(5,5,6,6,c);rect(6,6,4,4,D);rect(7,4,2,1,W);rect(7,8,2,2,c);
            }
            if(i<6)save("item/tier_"+(i+2)+"_kit");
            else{
                var plain=img;g.dispose();
                for(int t=1;t<=7;t++){
                    start();g.drawImage(plain,0,0,null);
                    rect(4,2,8,1,STRIPE[t-1]);
                    rect(4,11,t,1,STRIPE[t-1]);
                    save("item/t"+t+(i==6?"_speed_upgrade":"_efficiency_upgrade"));
                }
            }
        }
    }
    // Bake the compression indicator once so placed machines retain opaque single-layer models.
    static final int[] DIGITS={0,0b010_110_010_010_111,0b111_001_111_100_111,
        0b111_001_111_001_111,0b101_101_111_001_001,0b111_100_111_001_111,
        0b111_100_111_101_111,0b111_001_010_010_010,0b111_101_111_101_111,0b111_101_111_001_111};
    static void variants(String prefix,String name)throws IOException{
        var source=ImageIO.read(new File("src/main/resources/assets/mtno/textures/"+prefix+name+".png"));
        for(int c=1;c<=9;c++){
            start();g.drawImage(source,0,0,null);
            boolean panel=name.equals("side")||name.equals("top");
            int x=panel?7:11,y=panel?5:8;
            rect(x-1,y-1,5,7,D);
            for(int i=0;i<15;i++)if((DIGITS[c]&(1<<(14-i)))!=0)dot(x+i%3,y+i/3,Y);
            if(panel){
                rect(3,11,10,2,D);rect(3,11,c,1,O);rect(3,12,c,1,Y);
            }
            save(prefix+"c"+c+"_"+name);
        }
    }
    static void compressed()throws IOException{
        for(int t=0;t<=7;t++){
            String pre=t==0?"block/":"block/t"+t+"_";
            variants(pre,"side");variants(pre,"top");
            for(int j=0;j<names.length;j++)if(t>0){
                variants(pre,names[j]);variants(pre,names[j]+"_on");
            }
            if(t>=2)variants("item/","tier_"+t+"_kit");
        }
    }
    static java.util.List<String> coreRows()throws IOException{
        var rows=java.nio.file.Files.readAllLines(java.nio.file.Path.of("tools/growth.tsv"));
        for(String line:java.nio.file.Files.readAllLines(java.nio.file.Path.of("tools/metals.tsv"))){
            String[] f=line.split("\t");if(f.length>4)rows.add("mineral\traw_"+f[0]+"\t_\t"+f[8]+"\t"+f[2]);
        }
        rows.sort(java.util.Comparator.comparingInt(line->switch(line.split("\t")[0]){
            case "crop"->0;case "mineral"->1;default->2;}));
        return rows;
    }
    static void growth()throws IOException{
        start();
        rect(1,6,14,6,D);rect(2,5,12,6,N);rect(3,4,10,6,M);rect(4,3,8,6,L);
        rect(5,4,6,5,N);rect(6,5,4,3,B);rect(7,5,2,2,W);rect(3,10,10,1,T);
        save("item/growth_base");
        int index=0;
        for(String line:coreRows()){
            String[] f=line.split("\t");
            int c=Integer.parseInt(f[4],16),rim=switch(f[0]){
                case "crop"->0x8fee80;case "mineral"->0x62cfff;default->0xff989b;};
            start();
            rect(4,0,8,16,D);rect(2,2,12,12,D);rect(1,4,14,8,D);
            rect(4,1,8,14,S);rect(3,3,10,10,N);rect(2,4,12,8,N);
            rect(5,1,6,1,rim);rect(2,4,1,7,dark(rim));rect(13,4,1,7,dark(rim));
            dot(3,3,W);dot(12,3,rim);rect(5,13,6,1,D);
            for(int bit=0;bit<6;bit++)dot(5+bit,13,(((index%36)+1)&(1<<bit))!=0?rim:S);
            String[] glyph=switch(f[0]){
                case "crop" -> signs[7];
                case "mineral" -> new String[]{"...##...","..####..",".######.",".######.",".######.","..####..","...##...","........"};
                default -> new String[]{"..####..",".######.","########","##.##.##","#..##..#",".######.","..#..#..","........"};};
            for(int y=0;y<8;y++)for(int x=0;x<8;x++)if(glyph[y].charAt(x)=='#')
                dot(4+x,4+y,x+y<=5?light(c):x+y<9?c:dark(c));
            dot(6,5,W);save("item/"+f[1]+"_core");index++;
        }
    }
    static int custom;
    static void metallurgy()throws IOException{
        for(String line:java.nio.file.Files.readAllLines(java.nio.file.Path.of("tools/metals.tsv"))){
            String[] f=line.split("\t");String k=f[0];int c=Integer.parseInt(f[2],16);
            custom++;int d=dark(c),e=dark(d),h=light(c);
            material(k,c);start();
            for(int i=0;i<6;i++){
                rect(1+i,8-i,9,5,e);rect(2+i,8-i,7,4,d);rect(2+i,8-i,7,2,c);
            }
            rect(2,9,7,1,h);rect(7,4,6,1,h);rect(3,11,3,1,c);dot(2,9,W);
            for(int i=0;i<4;i++)if((custom&(1<<i))!=0)dot(5+i,7,e);
            save("item/"+k+"_ingot");
            if(f.length<5)continue;
            for(int i=0;i<3;i++){
                start();
                int[][] points=i==0?new int[][]{{6,6},{3,9},{9,8},{8,4},{6,10}}:
                    new int[][]{{1,3},{6,1},{11,4},{4,7},{9,10},{1,12},{13,13}};
                for(int[] pt:points){
                    int x=pt[0],y=pt[1];
                    if(i>0){x=(x+custom*3)%13;y=(y+custom*2)%13;}
                    int w=i==0?5:3;
                    rect(x,y+1,w,w-1,e);rect(x+1,y,w-2,w,d);rect(x,y+1,w-1,w-2,c);dot(x+1,y,h);
                    if(i==0)dot(x+2,y+1,h);
                }
                save(i==0?"item/raw_"+k:"block/"+(i==2?"deepslate_":"")+k+"_ore");
            }
        }
        var ores=new java.util.LinkedHashMap<String,Integer>();
        ores.put("iron",0xc6cacf);ores.put("gold",0xffcb52);ores.put("copper",0xe78d55);
        for(String row:java.nio.file.Files.readAllLines(java.nio.file.Path.of("tools/metals.tsv"))){
            String[] f=row.split("\t");if(f.length>4)ores.put(f[0],Integer.parseInt(f[2],16));
        }
        for(var r:ores.entrySet())for(int i=0;i<3;i++){
            int c=r.getValue(),edge=i==0?B:i==1?T:O;
            start();
            for(int[] pos:new int[][]{{1,7},{5,3},{9,7},{5,9}}){
                int x=pos[0],y=pos[1];rect(x,y+1,6,4,dark(dark(c)));rect(x+1,y,4,6,dark(c));
                rect(x+1,y,3,4,c);rect(x+1,y,2,1,light(c));dot(x+1,y+1,W);
            }
            rect(1,13,14,2,N);for(int k=0;k<=i;k++)rect(2+k*4,13,3,1,edge);
            dot(12,2,edge);dot(11,3,edge);dot(13,3,edge);dot(12,4,edge);dot(12,3,W);
            save("item/"+new String[]{"washed_","concentrate_","oxide_"}[i]+r.getKey());
        }
        custom=0;start();rect(4,8,8,6,D);rect(1,11,14,3,D);rect(6,5,4,4,N);rect(5,7,4,4,S);
        rect(3,10,9,2,N);dot(6,7,M);dot(12,9,N);dot(4,5,S);dot(4,10,M);save("item/coal_dust");
    }
    static void components()throws IOException{
        int i=0;
        for(String line:java.nio.file.Files.readAllLines(java.nio.file.Path.of("core/src/main/resources/mtno/technology.txt"))){
            if(line.isBlank()||line.startsWith("#"))continue;
            String[] f=line.split("[|]");
            int c=switch(f[2]){
                case "thermal"->0xf87644;case "electronics"->0x30d59b;case "power"->0xffcc42;
                case "chemical"->0x46ccec;case "silicon"->0x82abff;case "virtual"->0x4992ff;
                case "spatial"->0x47eed0;case "quantum"->0xbd84ff;case "singularity"->0xec72c3;
                default->0xeaa262;
            };
            int accent=new int[]{W,Y,T,0xff9669,0xcbadff,0x86f291,0x75bfff}[i%7];
            int d=dark(c),e=dark(d),h=light(c);
            start();
            switch(f[3]){
            case "board","chip" -> {
                boolean board=f[3].equals("board");
                for(int x=3;x<14;x+=3){
                    rect(x,1,1,14,Y);if(!board)rect(1,x,14,1,Y);
                }
                rect(2,2,12,12,D);rect(3,3,10,10,e);rect(3,3,9,1,c);
                for(int x=4;x<12;x+=3){rect(x,4,1,8,c);rect(4,x,8,1,d);}
                if(board){
                    for(int u=0;u<2;u++){rect(4+5*u,5,3,6,D);rect(4+5*u,5,3,1,accent);}
                }else{rect(4,4,8,8,D);rect(5,5,6,6,N);rect(6,6,4,4,c);rect(6,6,3,1,h);dot(6,6,W);}
            }
            case "ring","rotor","wafer","orb" -> {
                for(int y=1;y<15;y++)for(int x=1;x<15;x++){
                    double r=Math.hypot(x-7.5,y-7.5);
                    if(r>7.1)continue;
                    if(f[3].equals("ring")&&r<3.5)continue;
                    int tone=r>6.2?D:r>5.4?(x+y<15?L:S):x+y<11?h:x+y<16?c:x+y<20?d:e;
                    if(f[3].equals("wafer")&&r<6&&(x%3==1||y%3==1))tone=dark(tone);
                    if(f[3].equals("rotor")&&r>2&&r<6&&Math.sin(4*Math.atan2(y-7.5,x-7.5)+r*.47)<0)tone=N;
                    if(f[3].equals("ring")&&r<4.3)tone=N;
                    dot(x,y,tone);
                }
                if(f[3].equals("orb")){rect(6,5,4,6,h);rect(5,6,6,3,h);rect(7,6,2,3,W);}
                if(f[3].equals("rotor")){rect(6,6,4,4,D);rect(7,7,2,2,L);}
                rect(4,4,3,1,W);
            }
            case "crystal","dust" -> {
                boolean dust=f[3].equals("dust");
                for(int y=1;y<15;y++){
                    int n=dust?Math.max(-1,(y-4)*2/3):Math.min(5,Math.min(y,15-y));
                    if(n<0)continue;
                    rect(7-n,y,2*n+2,1,D);
                    if(y<14&&n>0){
                        rect(8-n,y,n,1,c);rect(8,y,n,1,d);dot(8-n,y,h);
                        if(dust)dot(7+((y*3)%(n+1)),y,e);
                    }
                }
                if(dust){dot(3,7,c);dot(11,5,h);dot(2,10,d);}else rect(6,4,1,6,W);
            }
            case "frame" -> {
                for(int z:new int[]{1,11}){
                    rect(z,1,4,14,D);rect(1,z,14,4,D);rect(z+1,2,2,12,S);rect(2,z+1,12,2,L);
                    rect(z+1,4,1,8,c);rect(4,z+1,8,1,c);
                }
                for(int x:new int[]{2,11})for(int y:new int[]{2,11}){rect(x,y,3,3,N);dot(x+1,y+1,W);}
            }
            case "bar" -> {
                for(int y=0;y<8;y++){
                    int x=1+Math.max(0,4-y);rect(x,y+4,11,1,D);
                    if(y!=0&&y!=7)rect(x+1,y+4,9,1,y<4?h:y==4?c:d);
                }
                rect(6,5,6,1,W);rect(3,9,6,1,c);
            }
            default -> {
                rect(0,6,16,4,D);rect(1,7,14,2,M);rect(1,7,14,1,L);
                boolean rod=f[3].equals("rod");
                for(int x=3;x<=12;x++){
                    int n=x==3||x==12?5:rod?3:6;
                    rect(x,8-n,1,2*n,D);
                    if(x>3&&x<12){
                        int tone=f[3].equals("coil")&&x%2==0?e:c;
                        rect(x,9-n,1,2*n-2,dark(tone));rect(x,9-n,1,n,tone);dot(x,10-n,light(tone));
                    }
                }
                if(f[3].equals("motor")){rect(6,3,4,10,N);rect(7,4,2,8,M);}
            }}
            // Colour index and contact position distinguish parts within a family.
            int x=3+i%5*2;
            rect(x-1,10,4,3,D);rect(x,11,2,1,accent);
            save("item/"+f[0]);i++;
        }
    }
    static void accessories()throws IOException{
        start();
        rect(5,0,6,4,D);rect(6,1,4,2,M);rect(7,2,2,1,D);
        rect(3,3,10,12,D);rect(1,6,14,8,D);
        rect(2,7,12,6,0x925539);rect(4,4,8,10,0x945328);
        rect(4,4,8,4,0xd48c47);rect(4,4,8,1,0xffc872);
        rect(4,8,8,2,D);rect(5,9,6,4,0x224561);rect(5,10,6,1,B);
        rect(6,6,4,4,D);rect(7,7,2,2,T);dot(7,7,W);
        rect(2,10,1,3,Y);rect(13,10,1,3,Y);
        save("item/parts_bag");
        start();rect(1,1,14,14,D);rect(2,2,12,12,0x14706b);
        rect(3,3,10,10,D);
        for(int i=0;i<9;i++){
            int x=4+3*(i%3),y=4+3*(i/3);
            rect(x,y,2,2,i==4?T:0xb76c37);rect(x,y,2,1,i==4?W:Y);
        }
        for(int i=0;i<3;i++){rect(4+3*i,14,2,2,Y);dot(1,4+i*3,T);dot(14,4+i*3,T);}
        save("item/workbench_upgrade");
    }
    public static void main(String[] args)throws IOException{
        if(args.length>0&&args[0].equals("growth")){growth();return;}
        accessories();if(args.length>0&&args[0].equals("accessories"))return;
        components();if(args.length>0&&args[0].equals("parts"))return;
        metallurgy();growth();machines();graded();rocks();parts();network();modules();upgrades();compressed();
        material("bluestone",0x2687fc);material("iron",0xaec5d3);
        material("copper",0xe58b55);material("gold",0xffcc48);
    }
}
