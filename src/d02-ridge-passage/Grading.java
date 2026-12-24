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
        s=Arrays.stream(t,0,24).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        boolean down=s[9]>=0 && s[9]<=c.num("siege")*60 && s[8]==0;
        int need=c.needA+c.needB;
        boolean joined=s[4]==need,ready=s[20]>=c.num("recover");
        boolean full=down && joined && ready && s[12]>=c.num("alive") && s[23]>=c.num("back") && s[3]>0;
        credit("passage",20*s[4]/need);
        credit("holding",joined?8:0);
        credit("fort",10*(4500-s[8])/4500);
        credit("deadline",down?4:0);
        credit("withdraw",12*Math.min(s[20],c.num("recover"))/c.num("recover"));
        credit("rendezvous",joined&&ready?6:0);
        credit("survive",4*Math.min(s[12],c.num("alive"))/c.num("alive"));
        credit("rejoin",6*Math.min(s[23],c.num("back"))/c.num("back"));
        for(int i=0;i<2;i++){
            int n=c.raids[i][2]+c.raids[i][3];
            credit("wave_"+i,s[4]>0?5*s[10+i]/n:0);
            full&=s[10+i]==n;
        }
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
