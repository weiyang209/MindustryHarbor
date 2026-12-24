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
        s=Arrays.stream(t,0,12+c.raids.length+c.rows("loads").length).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps||s[2]!=60*c.guard))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    void credit(String key,int n){points.put(key,s[3]>0?n:n/2);}
    boolean grade(){
        int[][] manifest=c.rows("loads");
        int n=0,completed=0;
        for(int offset=0;offset<manifest.length;offset+=3){
            boolean all=true;
            for(int i=offset;i<Math.min(offset+3,manifest.length);i++){
                int at=s[11+c.raids.length+i];
                if(at>0&&at<=manifest[i][2]*60)n++;
                else all=false;
            }
            if(all)completed++;
        }
        boolean delivered=n==manifest.length;
        boolean active=n>0||s[7]>0;
        boolean full=delivered && s[8]>0 && s[8]<=c.num("deadline")*60 &&
                     s[4]>=c.num("minhp") && s[5]>=c.num("survive") && s[9]==3;
        credit("cargo",n);
        credit("contracts",2*completed);
        credit("continuity",delivered?7:0);
        credit("citadel",10*s[7]/16000);
        for(int i=0;i<c.raids.length;i++){
            int count=c.raids[i][4]+c.raids[i][5];
            credit("raid_"+i,active?2*s[11+i]/count:0);
            full&=s[11+i]==count;
        }
        credit("core",active?2*Math.min(c.num("minhp"),s[4])/c.num("minhp"):0);
        credit("depots",n>0&&s[9]==3?1:0);
        credit("fleet",s[7]==16000?Math.min(c.num("survive"),s[5])/c.num("survive"):0);
        return complete(full);
    }
    boolean complete(boolean ok){credit("completion",ok?20:0);return ok;}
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
