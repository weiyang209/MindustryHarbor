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
    final Building[] targets=new Building[2];
    final Map<Integer,Integer> hostile=new HashMap<>();
    final int[] kills=new int[cfg.raids.length],down={-1,-1},damage={0,0};
    final int[][] defenses=cfg.rows("defenses");
    int initial,minimum=10000;
    boolean active;

    final int[][] gates=cfg.rows("gates"),pads=cfg.rows("pads");
    final int[] signals=new int[cfg.raids.length],paths=new int[cfg.raids.length],outer=new int[6];
    final Set<Integer> crossed=new HashSet<>();
    final int mask=cfg.num("mask"),bias=cfg.num("bias"),radius=cfg.num("radius");
    int padMask(){
        int m=0;
        for(var u:Groups.unit){
            if(u.team!=ally||!u.isValid()||!u.isCommandable())continue;
            for(int j=0;j<pads.length;j++)if(u.within(pads[j][0]*8f,pads[j][1]*8f,10*8f))m|=1<<j;
        }
        return m;
    }
    int direction(int signal){return bias^(Integer.bitCount(mask&signal)&1);}
    String bits(int m){
        String z="";
        for(int j=0;j<4;j++)z+=((m>>j)&1);
        return z;
    }
    Arena(Stronghold game){g=game;}
    static void check(boolean ok,String msg){Stronghold.check(ok,msg);}
    int time(){return g.elapsed+g.watch;}
    void generate(){
        world.loadSector(SectorPresets.peaks.sector);
        check(world.width()==310 && world.height()==390,"Peaks dimensions");
        var r=state.rules=new Rules();
        r.planet=Planets.erekir;r.env=Planets.erekir.defaultEnv;
        r.defaultTeam=ally;r.waveTeam=foe;r.fog=true;r.staticFog=true;
        r.canGameOver=false;r.waves=false;r.waveTimer=false;r.attackMode=true;
        r.infiniteResources=false;r.coreCapture=false;r.enemyCoreBuildRadius=18*8f;
        r.unitCapVariable=false;r.unitCap=36;r.onlyDepositCore=true;
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t){
            if(t.block()==coreBastion)continue;
            if(t.team()==foe && t.block() instanceof mindustry.world.blocks.defense.turrets.BaseTurret)continue;
            off.add(t);
        }
        for(var tile:off)tile.remove();
        for(int i=0;i<2;i++){
            var b=targets[i]=world.build(cfg.targets[i][0],cfg.targets[i][1]);
            check(b!=null && b.team==foe && b.block==coreBastion && b.health==4500,"base");
        }
        for(var tile:world.tiles)if(tile.build!=null&&tile.build.tile==tile&&tile.team()==foe&&tile.build instanceof mindustry.world.blocks.defense.turrets.ItemTurret.ItemTurretBuild gun){
            for(var item:List.of(Items.tungsten, Items.beryllium, Items.thorium, Items.oxide, Items.graphite)){
                int n=gun.acceptStack(item,100,null);
                if(n>0){gun.handleStack(item,n,null);System.err.println("GUN "+Stronghold.at(gun)+" "+gun.block+" "+item+" "+n);break;}
            }
        }
        ally.core().items.clear();
        for(var item:List.of(Items.silicon,Items.graphite,Items.beryllium,Items.tungsten,Items.oxide))
            ally.core().items.add(item,cfg.num("stock"));
        for(int[] v:cfg.rows("squads")){
            for(int j=0;j<v[0];j++){
                var type=v[3]==0?UnitTypes.avert:UnitTypes.obviate;
                type.spawn(ally,(v[1]+j%5*3)*8f,(v[2]+j/5*3)*8f);
            }
            initial+=v[0];
        }
        for(int[] v:defenses)for(int j=0;j<v[2];j++){
            var u=UnitTypes.avert.spawn(foe,(v[0]+j%4*3)*8f,(v[1]+j/4*3)*8f);
            var ai=new CommandAI();u.controller(ai);ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));
        }
    }
    void open(){
        check(!g.lost && g.home.health==4500 && g.home.tileX()==210 && g.home.tileY()==88,"home");
        check(g.army.size()==initial && g.casualties==0,"deployment");

        Arrays.fill(signals,-1);
        Arrays.fill(paths,-1);
        active=true;
    }
    void beforeTick(){
        for(int i=0;i<cfg.raids.length;i++){
            var v=cfg.raids[i];
            if(time()!=60*v[1])continue;
            int m=signals[i]=i<5?padMask():v[2];
            int route=paths[i]=direction(m);
            var gate=gates[route];
            System.err.println("ROUTE "+time()+" "+i+" "+m+" "+route);
            for(int j=0;j<v[4]+v[5];j++){
                var u=(j<v[4]?UnitTypes.avert:UnitTypes.obviate).spawn(foe,(gate[0]+j%4*3)*8f,(gate[1]+j/4*3)*8f);
                var ai=new CommandAI();u.controller(ai);ai.commandTarget(g.home);
                hostile.put(u.id,i);
                System.err.println("SPAWN "+time()+" "+i+" "+u.id+" "+Stronghold.at(u));
            }
        }
    }
    void destroyed(Building b){
        for(int i=0;i<2;i++)if(active&&b==targets[i]&&down[i]<0){
            down[i]=time();System.err.println("SITE "+time()+" "+i);
        }
    }
    void destroyed(Unit u){
        Integer i=hostile.remove(u.id);
        if(i!=null&&time()<=60*cfg.raids[i][6]){
            kills[i]++;
            boolean held=!crossed.contains(u.id)&&!u.within(g.home,radius*8f);
            if(i>=5&&held)outer[i-5]++;
            System.err.println("KILL "+time()+" "+i+" "+u.id+" "+(held?1:0));
        }
        if(active&&g.callsigns.containsKey(u.id))System.err.println("LOSS "+time()+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
    }
    void damage(Unit u,Bullet b){}
    void hit(Building b,Bullet bullet){}
    int integrity(){return g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/4500));}
    int live(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally&&u.isValid()&&u.isCommandable())n++;
        return n;
    }
    void afterTick(){
        if(!active)return;
        for(var u:Groups.unit)if(hostile.containsKey(u.id)&&u.within(g.home,radius*8f)&&crossed.add(u.id))
            System.err.println("CROSS "+time()+" "+hostile.get(u.id)+" "+u.id);
        minimum=Math.min(minimum,integrity());
        for(int i=0;i<2;i++)if(time()<=cfg.targets[i][2]*60)
            damage[i]=4500-(targets[i].isValid()?(int)Math.ceil(targets[i].health):0);
    }
    boolean guardEligible(){return true;}
    int protectedWaves(){
        int n=0;
        for(int j=0;j<6;j++)if(outer[j]>=cfg.raids[5+j][3])n++;
        return n;
    }
    String report(){
        StringBuilder s=new StringBuilder("command minimum_bp="+minimum+" live="+live()+" fort_down_ticks="+Arrays.toString(down)+" pad_now="+bits(padMask())+" waves_held="+protectedWaves()+"\n");
        for(int i=0;i<cfg.raids.length;i++){
            int[] v=cfg.raids[i];
            if(time()<60*v[0])continue;
            s.append(i<5?"probe":"strike").append(i<5?i+1:i-4);
            s.append(" signal=").append(signals[i]>=0?bits(signals[i]):i<5?"pending":bits(v[2]));
            s.append(" entry=").append(paths[i]<0?"?":paths[i]==0?"W":"N");
            s.append(" spawn_s=").append(v[1]).append(" until_s=").append(v[6]);
            s.append(" cleared=").append(kills[i]).append("/").append(v[4]+v[5]);
            if(i>=5)s.append(" outer=").append(outer[i-5]).append("/").append(v[3]);
            s.append("\n");
        }
        return s.toString();
    }
    String snapshot(){
        String s=g.batches+" "+g.elapsed+" "+g.watch+" "+integrity()+" "+minimum+" "+live()+" "+g.casualties+
            " "+damage[0]+" "+damage[1]+" "+down[0]+" "+down[1]+" "+protectedWaves();
        for(var z:new int[][]{kills,outer,signals,paths})for(int a:z)s+=" "+a;
        return s;
    }
}
