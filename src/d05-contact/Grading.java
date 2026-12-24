import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;
public final class Grading {
    final Level c;
    final int[] s;
    final Map<String,Integer> points=new LinkedHashMap<>();
    final boolean win;
    Grading(Level cfg,String log){
        c=cfg;
        String[] lines=log.strip().split("\n");
        String[] t=lines[lines.length-1].split(" ");
        s=Arrays.stream(t,0,15+c.raids.length).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        boolean clear=s[9]>0&&s[9]<=60*c.num("deadline");
        boolean contact=s[8]>0&&s[8]<=60*c.num("deadline");
        boolean full=clear&&s[4]>=c.num("minhp")&&s[14+c.raids.length]>=c.num("survive");
        credit("damage",24*s[7]/16000);
        credit("finish",clear?10:0);
        for(int i=0;i<c.raids.length;i++){
            int n=c.raids[i][4]+c.raids[i][5];
            credit("defense_"+i,contact?5*s[14+i]/n:0);
            full&=s[14+i]==n;
        }
        credit("core",contact?8*Math.min(c.num("minhp"),s[4])/c.num("minhp"):0);
        // Preserving unmobilized heavy units alone is not progress.
        int keep=c.num("survive");
        credit("reserve",18*s[7]*Math.min(keep,s[14+c.raids.length])/(16000*keep));
        credit("completion",full?20:0);
        return full;
    }
    int total(){return points.values().stream().mapToInt(Integer::intValue).sum();}
    String result(){
        return String.format(Locale.ROOT,"END batches=%d attack_ticks=%d guard_ticks=%d lost=%b success=%b reward=%.6f%n",
            s[0],s[1],s[2],s[3]==0,win,total()/100.);
    }
    public static void main(String[] args)throws Exception{
        var g=new Grading(new Level("/opt/hold/level.properties"),Files.readString(Path.of(args[0])));
        if(!g.result().equals(Files.readString(Path.of(args[1]))))throw new IllegalStateException("invalid reward");
        var parts=g.points.entrySet().stream().map(e->"\""+e.getKey()+"\":"+e.getValue()).collect(Collectors.joining(","));
        System.out.println("{\"success\":"+g.win+",\"reward\":"+(g.total()/100.)+",\"points_cents\":{"+parts+"}}");
    }
}
