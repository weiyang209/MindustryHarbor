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
        boolean full=s[4]>=c.num("minhp")&&s[5]>=c.num("survive");
        int hits=0;
        for(int i=0;i<2;i++){
            int limit=60*c.num(i==0?"first":"last");
            boolean verified=s[7+i]>0&&s[7+i]<s[9+i];
            boolean clear=s[11+i]>0&&s[11+i]<=limit;
            credit("identify_"+i,verified?17*s[13+i]/4500:0);
            credit("damage_"+i,4*s[13+i]/4500);
            credit("finish_"+i,clear?2:0);
            full&=verified&&clear;
            if(s[13+i]>0)hits++;
        }
        int safe=0;
        for(int i=0;i<4;i++)if(s[15+i]>=c.num("vault"))safe++;
        credit("preserve",safe*hits);
        full&=safe==4;
        for(int i=0;i<c.raids.length;i++){
            int count=c.raids[i][4]+c.raids[i][5];
            credit("defense_"+i,hits>0?4*s[19+i]/count:0);
            full&=s[19+i]==count;
        }
        int m=c.num("minhp"), n=c.num("survive");
        credit("home",hits>0?6*Math.min(m,s[4])/m:0);
        credit("army",2*hits*Math.min(n,s[5])/n);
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
