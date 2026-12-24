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
        s=Arrays.stream(t,0,20).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        boolean joint=s[4]>=c.num("minhp");
        for(int i=0;i<2;i++){
            boolean cleared=s[9+i]>=0 && s[9+i]<=60*c.targets[i][2];
            credit("base_"+i,s[7+i]*(i==0?8:10)/4500);
            credit("strike_"+i,cleared?(i==0?3:5):0);
            joint&=cleared;
        }
        boolean full=s[5]>=c.num("survive");
        for(int i=0;i<9;i++){
            int n=c.raids[i][4]+c.raids[i][5];
            credit("defense_"+i,(i<4?2:i==4||i==6?5:4)*s[11+i]/n);
            full&=s[11+i]==n;
            if(i<2)joint&=s[11+i]==n;
        }
        boolean engaged=s[7]>0 || s[8]>0;
        credit("core",engaged?6*Math.min(c.num("minhp"),s[4])/c.num("minhp"):0);
        credit("wing",engaged?6*Math.min(c.num("survive"),s[5])/c.num("survive"):0);
        credit("joint",joint?12:0);
        full&=joint;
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
