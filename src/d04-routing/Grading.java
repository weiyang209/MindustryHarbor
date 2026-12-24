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
        s=Arrays.stream(t,0,19).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        boolean full=s[4]>=c.num("minhp") && s[5]>=c.num("survive");
        for(int i=0;i<2;i++){
            credit("first_"+i,s[9+i]>0?5:0);
            credit("line_"+i,4*Math.min(s[11+i],3));
            full&=s[9+i]>0&&s[11+i]>=3;
        }
        credit("delivery",s[9]>0&&s[10]>0&&s[11]>=3&&s[12]>=3&&s[13]>=4&&s[14]>=3?6:0);
        for(int i=0;i<4;i++){
            int n=c.raids[i][4]+c.raids[i][5];
            credit("defense_"+i,4*s[15+i]/n);
            full&=s[15+i]==n;
        }
        credit("fired",Math.min(6,s[13]));
        credit("relay",Math.min(3,s[14])*2);
        full&=s[13]>=6&&s[14]>=3;
        credit("core",s[13]>0?6*Math.min(c.num("minhp"),s[4])/c.num("minhp"):0);
        credit("wing",s[13]>0?6*Math.min(c.num("survive"),s[5])/c.num("survive"):0);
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
