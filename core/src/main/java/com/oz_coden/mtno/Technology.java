package com.oz_coden.mtno;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The same immutable production table drives data generation and machine recipes.
 * A key without a namespace is either a local part or a vanilla ingredient. */
public final class Technology {
    private Technology(){}
    public record Part(String id,String family,int manual,Industry.Process process,Map<String,Integer> inputs){}
    public static List<Part> load(InputStream source) throws IOException {
        var parts=new ArrayList<Part>();
        var names=new HashSet<String>();
        try(var reader=new BufferedReader(new InputStreamReader(Objects.requireNonNull(source,"technology.txt"),StandardCharsets.UTF_8))){
            for(String line;(line=reader.readLine())!=null;){
                if(line.isBlank()||line.startsWith("#"))continue;
                var f=line.split("[|]");
                if(f.length!=10||!names.add(f[0]))throw new IOException("Invalid technology record "+line);
                var costs=new LinkedHashMap<String,Integer>();
                for(String token:f[9].split(" ")){
                    var pair=token.split(":");
                    int amount=pair.length==1?1:Integer.parseInt(pair[1]);
                    if(amount<1||amount>64||costs.put(pair[0],amount)!=null)throw new IOException(token);
                }
                int tier=Integer.parseInt(f[6]),manual=Integer.parseInt(f[4]);
                if(costs.size()>(f[5].equals("assembler")?3:1)||tier>1&&manual!=0)
                    throw new IOException("Unreachable or bypassed step "+line);
                var reagent=f[8].split(":");
                var process=new Industry.Process(f[5],costs.keySet().iterator().next(),f[0],Integer.parseInt(f[7]),
                        reagent.length==1?"":reagent[0],reagent.length==1?0:Integer.parseInt(reagent[1]),0,"",tier);
                parts.add(new Part(f[0],f[2],manual,process,Collections.unmodifiableMap(costs)));
            }
        }
        return List.copyOf(parts);
    }
    private static final class Table {
        static final List<Part> VALUE=read();
        static List<Part> read(){
            try{return load(Technology.class.getResourceAsStream("/mtno/technology.txt"));}
            catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    public static List<Part> all(){return Table.VALUE;}
}
