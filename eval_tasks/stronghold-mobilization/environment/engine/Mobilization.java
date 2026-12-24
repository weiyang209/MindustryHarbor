import mindustry.ai.types.GroundAI;
import mindustry.content.UnitTypes;
import mindustry.gen.*;
import mindustry.type.UnitType;
import mindustry.world.blocks.units.Reconstructor.ReconstructorBuild;
import java.util.*;
import static mindustry.Vars.*;
import static mindustry.content.Blocks.*;
import static mindustry.content.Items.*;

// Scenario-specific rules, evaluated only from the separate game process.
final class Mobilization {
    final Stronghold game;
    final int[] docks={382,385,391,394};
    final int[] when={90*60,210*60}, total={7,11}, killed={0,0};
    final Map<Integer,Integer> assault=new HashMap<>();
    int waves,supply,productive,mustered;
    final float[] lastProgress=new float[4];
    Mobilization(Stronghold game){this.game=game;}
    void beforeTick(){
        if(waves<2 && game.elapsed>=when[waves]){
            int i=waves++;
            for(int j=0;j<total[i];j++){
                UnitType type=j<(i==0?2:4)?UnitTypes.locus:UnitTypes.merui;
                int x=(i==0?424:416)+j%5*3,y=(i==0?450:440)+j/5*3;
                // Always deploy outside the player's protected area. Use ground that is open.
                boolean placed=false;
                for(int r=0;r<=35&&!placed;r++)for(int s=-r;s<=r&&!placed;s++)for(int t=-r;t<=r;t++){
                    if(Math.max(Math.abs(s),Math.abs(t))!=r)continue;
                    var tile=world.tile(x+s,y+t);
                    if(tile==null||tile.solid()||tile.floor().isLiquid||tile.build!=null)continue;
                    var u=type.spawn(state.rules.waveTeam,tile.worldx(),tile.worldy());
                    u.controller(new GroundAI());
                    assault.put(u.id,i);
                    placed=true;break;
                }
                Stronghold.check(placed,"no legal invasion entry");
            }
        }
    }
    void destroyed(Unit u){
        Integer i=assault.remove(u.id);
        if(i!=null)killed[i]++;
    }
    void newFriendly(Unit u){
        if(game.elapsed>0 && (u.type==UnitTypes.cleroi||u.type==UnitTypes.locus))mustered++;
    }
    void afterTick(){
        for(int i=0;i<4;i++){
            Building b=world.build(docks[i],488);
            if(b==null || b.team!=game.ours || b.tileX()!=docks[i] || b.tileY()!=488 ||
               b.block!=(i==0?tankFabricator:i==1?tankRefabricator:i==2?mechFabricator:mechRefabricator))continue;
            boolean stock=b.items.get(silicon)>=(i==0?50:i==1?40:i==2?70:50)
                && b.items.get(i%2==0?beryllium:tungsten)>=(i==0?40:i==1?30:i==2?50:40);
            if(stock)supply|=1<<i;
            if(b instanceof ReconstructorBuild ref){
                float now=ref.fraction();
                if(stock && ref.efficiency>0 && now>lastProgress[i])
                    productive=Math.min(1800,productive+1);
                lastProgress[i]=now;
            }
        }
    }
    int repelled(){int c=0;for(int i=0;i<waves;i++)if(killed[i]==total[i])c++;return c;}
    boolean ready(){return supply==15&&productive==1800&&mustered>=6&&repelled()==2;}
    String report(){
        StringBuilder mask=new StringBuilder();
        for(int i=0;i<4;i++)mask.append((supply>>i)&1);
        return "mobilization stocked="+mask+" productive_ticks="+productive+" ground_t2="+mustered+
            " raids="+waves+" neutralized="+killed[0]+"/"+total[0]+","+killed[1]+"/"+total[1]+" repelled="+repelled()+"\n";
    }
    String audit(){
        return String.format(" %d %d %d %d %d %d %d",supply,productive,mustered,waves,killed[0],killed[1],repelled());
    }
}
