import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.StringJoiner;

/** End-only scoring. All samples are from the engine's own audit (never client input). */
final class Grading {
    private final Map<String,Double> parts=new LinkedHashMap<>();
    private boolean won;
    private double reward;

    private static void require(boolean ok){
        if(!ok) throw new IllegalArgumentException("Invalid game timeline");
    }
    private static double fort(String[] last,int i,boolean live){
        double hp=Double.parseDouble(last[7+i]);
        require(Double.isFinite(hp) && hp>=0);
        double damage=Math.min(1,Math.max(0,1-hp/4500));
        return (Integer.parseInt(last[3+i])>0?.25:0)+.25*damage+(live&&hp==0?.50:0);
    }
    Grading(String audit,boolean lost){
        int firstSix=0,prevBatch=-1,prevTick=-1,prevWatch=0,prevProduced=0;
        long remaining=0;
        String[] last=null;
        for(String line:audit.split("\n")){
            String[] s=line.trim().split(" +");
            require(s.length==19);
            int batch=Integer.parseInt(s[0]),tick=Integer.parseInt(s[1]),watch=Integer.parseInt(s[2]);
            int produced=Integer.parseInt(s[14]);
            require(batch>=0 && batch<=75 && (batch==prevBatch+1 || (batch==prevBatch && watch>0)));
            require(tick>=prevTick && tick<=36000 && watch>=prevWatch && watch<=3600 && produced>=prevProduced);
            if(prevBatch<0)require(batch==0 && tick==0 && watch==0 && produced==0 &&
                Double.parseDouble(s[6])==16000 && Double.parseDouble(s[7])==4500 && Double.parseDouble(s[8])==4500);
            if(watch==0){
                int n=Math.min(6,produced);
                remaining+=(long)(n-firstSix)*(36000-tick);
                firstSix=n;
            }
            prevBatch=batch;prevTick=tick;prevWatch=watch;prevProduced=produced;last=s;
        }
        require(last!=null && prevBatch>0);
        int mask=Integer.parseInt(last[12]),active=Integer.parseInt(last[13]),n=prevProduced;
        int a=Integer.parseInt(last[16]),b=Integer.parseInt(last[17]),rep=Integer.parseInt(last[18]);
        require(mask>=0 && mask<=15 && active>=0 && active<=1800 && a>=0 && a<=7 && b>=0 && b<=11);
        require(rep==(a==7?1:0)+(b==11?1:0));
        double health=Double.parseDouble(last[6]);
        require(Double.isFinite(health));
        double east=fort(last,0,!lost),west=fort(last,1,!lost);
        boolean guard=!lost && prevWatch==3600 && Double.parseDouble(last[7])==0 && Double.parseDouble(last[8])==0;
        won=guard && mask==15 && active==1800 && n>=6 && rep==2;
        parts.put("supply",.03*Integer.bitCount(mask)/4);
        parts.put("industry",.04*active/1800);
        parts.put("troops",.04*Math.min(n,6)/6);
        parts.put("timing",.02*remaining/(6*36000));
        parts.put("extra",.02*Math.min(12,Math.max(0,n-6))/12);
        parts.put("defense",lost?0.0:.025*(rep+a/7.0+b/11.0));
        parts.put("core",!lost && rep==2?.05*Math.max(0,Math.min(1,health/16000)):0.0);
        parts.put("stronger",.20*Math.max(east,west));
        parts.put("weaker",.30*Math.min(east,west));
        parts.put("guard",guard?.20:0.0);
        double raw=parts.values().stream().mapToDouble(Double::doubleValue).sum();
        reward=won?1.0:Math.min(.99,raw);
        parts.put("completion_adjustment",reward-raw);
    }
    double reward(boolean success){
        require(success==won);
        return reward;
    }
    String json(){
        StringJoiner sj=new StringJoiner(",\n    ");
        parts.forEach((key,val)->sj.add("\""+key+"\": "+String.format(Locale.ROOT,"%.12f",val)));
        return String.format(Locale.ROOT,"{\n  \"reward\": %.6f,\n  \"success\": %b,\n  \"parts\": {\n    %s\n  }\n}\n",reward,won,sj);
    }
    // In Harbor this CLI consumes only the isolated verifier's fresh replay output.
    public static void main(String[] args) throws IOException {
        String end=Files.readString(Path.of(args[1])).trim();
        require(end.startsWith("END ") && end.matches(".* lost=(true|false) success=(true|false) reward=[01]\\.[0-9]{6}"));
        var result=new Grading(Files.readString(Path.of(args[0])),end.contains(" lost=true "));
        double value=result.reward(end.contains(" success=true "));
        if(args.length==2)require(end.endsWith(String.format(Locale.ROOT," reward=%.6f",value)));
        else require(args.length==3 && args[2].equals("--rescore"));
        System.out.print(result.json());
    }
}
