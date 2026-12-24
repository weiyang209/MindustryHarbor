import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

// Called once from the game and again from the independent verifier's replay.
public final class Grading {
    final Level c;
    final int[] s;

    final Map<String,Integer> points=new LinkedHashMap<>();
    final boolean win;
    Grading(Level cfg,String log){
        c=cfg;
        String[] lines=log.strip().split("\n");
        String[] t=lines[lines.length-1].split(" ");
        s=Arrays.stream(t,0,29).mapToInt(Integer::parseInt).toArray();
        if(s[3]>0 && (s[0]!=c.steps||s[1]!=480*c.steps))throw new IllegalStateException("early finish");
        win=grade()&&s[3]>0;
    }
    boolean credit(String label,int n,boolean met){points.put(label,met&&s[3]>0?n:0);return met;}

    boolean grade(){
        boolean down=s[10]>=0 && s[13]==0;
        int q1=Math.min(2,Math.min(Integer.bitCount(s[22]),s[24]));
        int q2=Math.min(2,Math.min(Integer.bitCount(s[22]&s[23]),s[25]));
        boolean defended=true;
        for(int r=0;r<2;r++){
            int[] row=c.raids[r];
            int size=row[3]+row[4]+row[5]+row[6];
            boolean intact=s[20+r]>0;
            credit("factory_"+r,7,intact);
            credit("clear_"+r,4*s[6+r]/size,true);
            defended&=intact && s[6+r]==size;
        }
        boolean complete=down && s[8]>=c.num("need") && s[17]>=c.num("survive") && defended &&
            q1==2 && q2==2 && s[2]==60*c.guard;
        credit("target",18*(4500-s[13])/4500,true);
        credit("overlap",18*s[8]/c.num("need"),true);
        credit("relay_1",3*q1,true);
        credit("relay_2",3*q2,true);
        credit("evacuation",6*Math.min(c.num("survive"),s[17])/c.num("survive"),down);
        credit("home",4*s[3]/10000,down);
        credit("completion",24-4*s[3]/10000,complete);
        return complete;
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
