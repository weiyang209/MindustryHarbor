import java.util.*;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.world.*;
import mindustry.ai.types.CommandAI;
import static mindustry.Vars.*;
import static mindustry.content.Blocks.*;

final class Arena {
    final Stronghold g;
    final Level cfg=new Level(Stronghold.args[1]);
    final Team ally=Team.sharded,foe=Team.malis;
    final Map<Integer,Integer> hostile=new HashMap<>();
    final int[] kills=new int[cfg.raids.length];
    final Building[] bases=new Building[2], vaults=new Building[4];
    final int[] found={-1,-1}, first={-1,-1}, down={-1,-1}, damage={0,0};
    final int[] storage={10000,10000,10000,10000};
    final int[][] patrol=cfg.rows("patrol");
    int minimum=10000,loss;
    boolean active;
    Arena(Stronghold game){g=game;}
    static void check(boolean ok,String msg){Stronghold.check(ok,msg);}
    int time(){return g.elapsed+g.watch;}
    void spawn(int[] v,int role){
        for(int j=0;j<v[3];j++){
            var type=v[4]==0?UnitTypes.avert:UnitTypes.obviate;
            var u=type.spawn(role<0?ally:foe,(v[1]+j%4*3)*8f,(v[2]+j/4*3)*8f);
            if(role>=0){
                var ai=new CommandAI();u.controller(ai);
                if(role==0)ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));
                else {ai.commandTarget(g.home);hostile.put(u.id,role-1);}
            }
            System.err.println("SPAWN "+time()+" "+role+" "+u.id+" "+type+" "+Stronghold.at(u));
        }
    }
    // The same clear pads must work for a captured vault or a forward command base.
    boolean clear(int x,int y){
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
            var t=world.tile(x+i,y+j);
            if(t==null||t.solid()||t.build!=null||t.floor().isLiquid||!t.floor().hasSurface())return false;
        }
        return true;
    }
    void generate(){
        world.loadSector(SectorPresets.peaks.sector);
        check(world.width()==310&&world.height()==390,"Peaks");
        var r=state.rules=new Rules();
        r.planet=Planets.erekir;r.env=Planets.erekir.defaultEnv;
        r.defaultTeam=ally;r.waveTeam=foe;r.fog=true;r.staticFog=true;
        r.canGameOver=false;r.waves=false;r.waveTimer=false;r.attackMode=true;
        r.infiniteResources=false;r.coreCapture=false;r.enemyCoreBuildRadius=18*8f;
        r.unitCapVariable=false;r.unitCap=36;r.onlyDepositCore=true;
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t){
            if(t.team()==ally&&t.block()==coreBastion)continue;
            off.add(t);
        }
        for(var t:off)t.remove();
        int idx=0;
        for(int i=0;i<6;i++){
            int[] pad=cfg.targets[i];
            int x=pad[0], y=pad[1];
            // Prepare only the six announced pads. Do not change the surrounding terrain.
            for(int a=x-2;a<=x+2;a++)for(int b=y-2;b<=y+2;b++){
                var tile=world.tile(a,b);
                if(tile.solid())tile.setAir();
                if(tile.floor().isLiquid || !tile.floor().hasSurface())tile.setFloor(beryllicStone.asFloor());
            }
            check(clear(x,y),"blocked pad");
            boolean target=i%3==cfg.num(i<3?"mid":"north");
            var t=world.tile(x,y);
            t.setBlock(target?coreBastion:reinforcedVault,foe,0);
            var site=t.build;
            System.err.println("PAD "+i+" "+x+","+y+" "+site.block.name+" "+site.maxHealth);
            if(target)bases[i/3]=site;
            else vaults[idx++]=site;
        }
        ally.core().items.clear();
        for(var item:List.of(Items.silicon,Items.graphite,Items.beryllium,Items.tungsten,Items.oxide))
            ally.core().items.add(item,cfg.num("stock"));
        for(int[] v:cfg.rows("squads"))spawn(v,-1);
    }
    void open(){
        check(!g.lost&&g.home.health==4500&&g.home.tileX()==210&&g.home.tileY()==88,"handoff");
        for(Building b:bases)check(b.health==4500&&!g.visible(b.tileX(),b.tileY()),"visible at handoff");
        for(Building b:vaults)check(b.health==b.maxHealth&&!g.visible(b.tileX(),b.tileY()),"depot at handoff");
        check(g.casualties==0,"loss before handoff");
        active=true;
    }
    void beforeTick(){
        for(int[] v:patrol)if(time()==60*v[0])spawn(v,0);
        for(int i=0;i<cfg.raids.length;i++){
            var v=cfg.raids[i];
            if(time()!=60*v[1])continue;
            spawn(new int[]{0,v[2],v[3],v[4],0},i+1);
            spawn(new int[]{0,v[2],v[3]+6,v[5],1},i+1);
        }
    }
    void destroyed(Building b){
        for(int i=0;i<bases.length;i++)if(active&&b==bases[i]&&down[i]<0){
            down[i]=time();System.err.println("SITE "+time()+" "+i);
        }
    }
    void destroyed(Unit u){
        Integer r=hostile.remove(u.id);
        if(r!=null&&time()<=60*cfg.raids[r][6]){
            kills[r]++;System.err.println("KILL "+time()+" "+r+" "+u.id);
        }
        if(active&&g.callsigns.containsKey(u.id)){
            loss++;
            System.err.println("LOSS "+time()+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
        }
    }
    void damage(Unit u,Bullet b){}
    void hit(Building b,Bullet bullet){}
    int integrity(){return g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/4500));}
    int live(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally && u.isValid() && u.isCommandable())n++;
        return n;
    }
    int stop(int i){return 60*cfg.num(i==0?"first":"last");}
    void afterTick(){
        if(!active)return;
        minimum=Math.min(minimum,integrity());
        for(int i=0;i<2;i++){
            var b=bases[i];
            if(first[i]<0&&(down[i]>0||b.health<b.maxHealth)){
                first[i]=time();System.err.println("HIT "+time()+" "+i);
            }
            if(time()<=stop(i)){
                damage[i]=4500-(down[i]>0?0:(int)Math.ceil(b.health));
                if(time()%480==0 && found[i]<0 && first[i]<0 && g.visible(b.tileX(),b.tileY())){
                    found[i]=time();System.err.println("IDENT "+time()+" "+i);
                }
            }
        }
        for(int i=0;i<4;i++){
            var v=vaults[i];
            int h=v.isValid()?(int)Math.floor(10000.0*v.health/v.maxHealth):0;
            storage[i]=Math.min(storage[i],Math.max(0,h));
        }
    }
    boolean guardEligible(){return true;}
    String report(){
        var s=new StringBuilder("command minimum_bp="+minimum+" live="+live()+"\n");
        for(int i=0;i<2;i++)s.append(i==0?"middle":"north").append(" identified_tick=").append(found[i]).append(" destroyed_tick=").append(down[i]).append("\n");
        for(int i=0;i<cfg.raids.length;i++){
            int[] v=cfg.raids[i];
            s.append("raid").append(i+1).append(" ");
            if(time()<60*v[0])s.append("pending report_s="+v[0]);
            else s.append("incoming="+(v[4]+v[5])+" avert="+v[4]+" obviate="+v[5]+" gate="+v[2]+","+v[3]+" spawn_s="+v[1]+" until_s="+v[6]+" cleared="+kills[i]);
            s.append("\n");
        }
        return s.toString();
    }
    String snapshot(){
        String s=g.batches+" "+g.elapsed+" "+g.watch+" "+integrity()+" "+minimum+" "+live()+" "+loss;
        for(var a:new int[][]{found,first,down,damage,storage,kills})for(int n:a)s+=" "+n;
        return s;
    }
}
