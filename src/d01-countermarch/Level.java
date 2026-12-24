import java.util.*;
import java.io.*;
import java.nio.file.*;

final class Level {
    final Properties raw=new Properties();
    final int id,steps,budget,guard,seed;
    final int[] home,zone;
    final int[][] raids,targets;
    Level(String path){
        try(var stream=Files.newInputStream(Path.of(path))){raw.load(stream);}
        catch(IOException e){throw new UncheckedIOException(e);}
        id=num("id");steps=num("steps");budget=num("budget");guard=num("guard");seed=num("seed");
        home=rows("home")[0];zone=rows("zone")[0];
        raids=rows("raids");targets=rows("targets");
    }
    int num(String s){return Integer.parseInt(raw.getProperty(s));}
    int[][] rows(String s){
        return Arrays.stream(raw.getProperty(s,"").split(";")).filter(a->!a.isEmpty())
            .map(a->Arrays.stream(a.split(",")).mapToInt(Integer::parseInt).toArray()).toArray(int[][]::new);
    }
}
