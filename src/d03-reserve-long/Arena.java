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
    static final int[] distantWaves={4,6};
    int west=-1,east=-1;
    boolean distant(int wave){return wave==4 || wave==6;}
    int count(int[] pt){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally && u.isValid() && u.isCommandable()
                && u.within(pt[0]*8f,pt[1]*8f,26f*8f))n++;
        return n;
    }
    void pickGate(){
        var options=cfg.rows("gates");
        west=count(options[0]);
        east=count(options[1]);
        int[] chosen=options[west<=east?0:1];
        cfg.raids[8][2]=chosen[0];
        cfg.raids[8][3]=chosen[1];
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
        for(var u:g.army.values())System.err.println("ALLY "+u.type+" "+u.maxHealth+" speed="+u.speed()+" range="+u.range());
        for(int wave=0;wave<cfg.raids.length;wave++){
            if(distant(wave))continue;
            var v=cfg.raids[wave];
            if(wave==8){
                for(var option:cfg.rows("gates"))checkGate(option[0],option[1],v[4]+v[5]);
            }else checkGate(v[2],v[3],v[4]+v[5]);
        }
        active=true;
    }
    void checkGate(int x,int y,int n){
        for(int i=0;i<n;i++){
            var t=world.tile(x+i%4*3,y+i/4*3);
            check(!t.solid()&&!t.floor().isLiquid&&t.floor().hasSurface(),"blocked gate");
        }
    }
    int reserve(){return cfg.num("armour");}
    boolean north(){return cfg.num("north")==1;}
    void beforeTick(){
        if(north() && time()==cfg.num("divert")*60){
            for(int j=0;j<reserve();j++){
                var t=world.tile(136+3*(j%4),296+3*(j/4));
                check(!t.solid()&&!t.floor().isLiquid,"north garrison");
                var u=UnitTypes.locus.spawn(foe,t.x*8f,t.y*8f);
                var ai=new CommandAI();u.controller(ai);ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));
                System.err.println("SPAWN "+time()+" -1 "+u.id+" "+Stronghold.at(u));
            }
        }
        for(int n=0;n<cfg.raids.length;n++){
            var v=cfg.raids[n];
            if(time()!=60*v[1])continue;
            for(int j=0;j<v[4]+v[5];j++){
                var t=world.tile(v[2]+j%4*3,v[3]+j/4*3);
                var u=(distant(n)?UnitTypes.avert:j<v[4]?UnitTypes.locus:UnitTypes.merui).spawn(foe,t.x*8f,t.y*8f);
                var ai=new CommandAI();u.controller(ai);
                if(distant(n))ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));
                else ai.commandTarget(g.home);
                hostile.put(u.id,n);
                System.err.println("SPAWN "+time()+" "+n+" "+u.id+" "+Stronghold.at(u));
            }
        }
    }
    void destroyed(Building b){
        for(int i=0;i<2;i++)if(active&&b==targets[i]&&down[i]<0){
            down[i]=time();System.err.println("SITE "+time()+" "+i);
        }
    }
    void destroyed(Unit u){
        Integer r=hostile.remove(u.id);
        if(r!=null && time()<=cfg.raids[r][6]*60){
            kills[r]++;System.err.println("KILL "+time()+" "+r+" "+u.id);
        }
        if(active&&g.callsigns.containsKey(u.id))System.err.println("LOSS "+time()+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
    }
    void damage(Unit u,Bullet b){}
    void hit(Building b,Bullet bullet){}
    int integrity(){return g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/4500));}
    int live(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally && u.isValid() && g.callsigns.getOrDefault(u.id,initial+1)<=initial)n++;
        return n;
    }
    void afterTick(){
        if(!active)return;
        if(time()==60*cfg.raids[8][0])pickGate();
        for(int n:distantWaves)if(time()==60*cfg.raids[n][6]){
            for(var u:Groups.unit)if(hostile.getOrDefault(u.id,-1)==n && u.controller() instanceof CommandAI ai)
                ai.commandTarget(g.home);
        }
        minimum=Math.min(minimum,integrity());
        for(int i=0;i<2;i++)if(time()<=cfg.targets[i][2]*60)
            damage[i]=4500-(targets[i].isValid()?(int)Math.ceil(targets[i].health):0);
    }
    boolean guardEligible(){return true;}
    String report(){
        StringBuilder s=new StringBuilder("command minimum_bp="+minimum+" wing_alive="+live()+" fort_down_ticks="+Arrays.toString(down)+" window_damage="+Arrays.toString(damage)+"\n");
        s.append("enemy_reserve=").append(time()<60*cfg.raids[1][0]?"pending":north()?"NORTH":"HOME").append(" strength=").append(reserve()).append("\n");
        for(int i=0;i<cfg.raids.length;i++){
            int[] v=cfg.raids[i];
            s.append("raid").append(i+1).append(" ");
            if(time()<60*v[0])s.append("pending report_s="+v[0]);
            else s.append("incoming="+(v[4]+v[5])+(distant(i)?" avert="+v[4]:" locus="+v[4]+" merui="+v[5])+" gate="+v[2]+","+v[3]+" spawn_s="+v[1]+" until_s="+v[6]+" cleared="+kills[i]);
            if(i==8 && west>=0)s.append(" west_east="+west+","+east);
            s.append("\n");
        }
        return s.toString();
    }
    String snapshot(){
        return g.batches+" "+g.elapsed+" "+g.watch+" "+integrity()+" "+minimum+" "+live()+" "+g.casualties+
            " "+damage[0]+" "+damage[1]+" "+down[0]+" "+down[1]+" "+kills[0]+" "+kills[1]+" "+kills[2]+" "+kills[3]+" "+kills[4]+" "+kills[5]+" "+kills[6]+" "+kills[7]+" "+kills[8];
    }
}
