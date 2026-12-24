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
        s=Arrays.stream(t,0,38).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        boolean full=s[4]>=c.num("minhp") && s[5]>=c.num("survive");
        for(int i=0;i<5;i++){
            credit("outpost_"+i,4*s[15+i]/4500);
            full&=s[10+i]>0&&s[10+i]<=60*c.targets[i][2];
        }
        for(int i=0;i<3;i++){
            int n=i==0?5:3;
            credit("ground_"+i,5*Math.min(n,s[20+i])/n);
            credit("air_"+i,5*Math.min(2,s[23+i])/2);
            boolean both=s[20+i]>=n && s[23+i]>=2;
            credit("combined_"+i,both?2:0);
            full&=both;
        }
        for(int i=0;i<9;i++){
            int n=c.raids[i][4]+c.raids[i][5];
            if(i==8)n+=c.reserves(Arrays.copyOfRange(s,10,15),s[1]+s[2]);
            credit("defense_"+i,2*s[26+i]/n);
            full&=s[26+i]==n;
        }
        credit("core",s[20]>0?3*Math.min(c.num("minhp"),s[4])/c.num("minhp"):0);
        credit("wing",s[20]>0?3*Math.min(c.num("survive"),s[5])/c.num("survive"):0);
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
