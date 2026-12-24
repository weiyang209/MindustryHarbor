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
        s=Arrays.stream(t,0,19+c.raids.length).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        int z=16+c.raids.length;
        boolean sync=s[z+1]==1;
        boolean west=s[12]>0&&s[12]<=60*c.num("deadline");
        boolean active=s[7]+s[8]+s[9]>0;
        boolean full=west&&sync&&s[4]>=c.num("minhp")&&s[5]>=c.num("survive");
        credit("post_a",8*s[7]/1620);
        credit("post_b",8*s[8]/1620);
        int width=60*c.num("sync");
        credit("sync",s[z]<0?0:20*Math.max(0,2*width-Math.max(s[z],width))/width);
        credit("west",14*s[9]/4500);
        credit("finish",west?4:0);
        for(int i=0;i<c.raids.length;i++){
            int n=c.raids[i][4]+c.raids[i][5];
            credit("defense_"+i,active?4*s[16+i]/n:0);
            full&=s[16+i]==n;
        }
        credit("core",active?6*Math.min(c.num("minhp"),s[4])/c.num("minhp"):0);
        credit("army",west?4*Math.min(c.num("survive"),s[5])/c.num("survive"):0);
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
