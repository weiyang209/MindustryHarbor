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
        s=Arrays.stream(t,0,18+3*c.raids.length).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        boolean full=s[11]==6&&s[4]>=c.num("minhp");
        boolean active=s[7]+s[8]>0;
        for(int i=0;i<2;i++){
            credit("fort_"+i,8*s[7+i]/4500);
            full&=s[7+i]==4500;
        }
        int intercepted=0;
        for(int j=0;j<6;j++){
            int n=j+5,t=c.raids[n][3],k=s[12+n],need=c.raids[n][4]+c.raids[n][5];
            credit("outer_"+j,7*Math.min(t,s[23+j])/t);
            intercepted+=k;
            full&=k==need;
        }
        credit("screen",s[11]==6?12:0);
        int total=0;
        for(int n=5;n<11;n++) total+=c.raids[n][4]+c.raids[n][5];
        credit("clear",active||s[11]>0?6*intercepted/total:0);
        credit("core",active?4*Math.min(s[4],c.num("minhp"))/c.num("minhp"):0);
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
