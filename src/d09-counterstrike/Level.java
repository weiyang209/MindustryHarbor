import java.util.*;
import java.io.*;
import java.nio.file.*;
final class Level {
    final Properties raw=new Properties();
    final int steps,budget,guard,seed;
    final int[] home;
    final int[][] raids,targets;
    Level(String path){
        try(var stream=Files.newInputStream(Path.of(path))){raw.load(stream);}
        catch(IOException e){throw new UncheckedIOException(e);}
        steps=num("steps");budget=num("budget");guard=num("guard");seed=num("seed");
        home=rows("home")[0];raids=rows("raids");targets=rows("targets");
    }
    int reserves(int[] down,int now){
        int tanks=0;
        for(int i=3;i<=4;i++){
            int limit=targets[i][2]*60;
            if(now>=limit && (down[i]<=0 || down[i]>limit))tanks+=3;
        }
        return tanks;
    }
    int num(String s){return Integer.parseInt(raw.getProperty(s));}
    int[][] rows(String s){
        return Arrays.stream(raw.getProperty(s,"").split(";")).filter(a->!a.isEmpty())
            .map(a->Arrays.stream(a.split(",")).mapToInt(Integer::parseInt).toArray()).toArray(int[][]::new);
    }
}
