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
    final Map<Integer,Integer> threats=new HashMap<>();
    final int[] kills=new int[cfg.raids.length];
    final int[] down={-1,-1,-1},net={0,0,0},first={-1,-1,-1};
    final Building[] sites=new Building[3];
    final int[][] troops=cfg.rows("squads"),guards=cfg.rows("guards");
    int minimum=10000,loss;
    boolean active;
    int alarm=-1;
    Arena(Stronghold game){g=game;}
    static void check(boolean ok,String msg){Stronghold.check(ok,msg);}
    int time(){return g.elapsed+g.watch;}
    void spawn(int[] v,int role){
        for(int j=0;j<v[3];j++){
            int x=v[1]+(j%4)*3,y=v[2]+j/4*3;
            var t=world.tile(x,y);
            // A player may build on a later spawn. Move that unit to the nearest
            // unoccupied terrain tile instead of skipping the wave or rejecting the game.
            if(t.solid()||t.floor().isLiquid||!t.floor().hasSurface()){
                check(time()>0,"bad spawn "+x+","+y);
                Tile best=null; int distance=Integer.MAX_VALUE;
                for(var k:world.tiles){
                    if(k.solid()||k.floor().isLiquid||!k.floor().hasSurface()||k.build!=null)continue;
                    int d=(k.x-x)*(k.x-x)+(k.y-y)*(k.y-y);
                    if(d<distance){distance=d;best=k;}
                }
                check(best!=null,"no legal ground");
                x=best.x;y=best.y;
            }
            var type=switch(v[4]){
                case 0 -> UnitTypes.stell;
                case 1 -> UnitTypes.merui;
                case 2 -> UnitTypes.locus;
                case 3 -> UnitTypes.cleroi;
                case 4 -> UnitTypes.precept;
                case 5 -> UnitTypes.tecta;
                default -> throw new IllegalArgumentException("unknown unit");
            };
            var u=type.spawn(role==-1?ally:foe,x*8f,y*8f);
            if(role!=-1){
                var ai=new CommandAI();u.controller(ai);
                if(role>=0){ai.commandTarget(g.home);threats.put(u.id,role);}
                else ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));
            }
            System.err.println("SPAWN "+time()+" "+role+" "+u.id+" "+type+" "+x+","+y);
        }
    }
    void generate(){
        world.loadSector(SectorPresets.stronghold.sector);
        check(world.width()==586&&world.height()==586,"map");
        var r=state.rules=new Rules();
        r.planet=Planets.erekir;r.env=Planets.erekir.defaultEnv;
        r.defaultTeam=ally;r.waveTeam=foe;r.fog=true;r.staticFog=true;
        r.canGameOver=false;r.waves=false;r.waveTimer=false;r.attackMode=true;
        r.infiniteResources=false;r.coreCapture=false;r.enemyCoreBuildRadius=18*8f;
        r.unitCapVariable=false;r.unitCap=40;r.onlyDepositCore=true;
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t){
            if(t.team()==ally && t.block()==coreCitadel)continue;
            if(t.team()==foe && t.x>=300&&t.x<=397&&t.y>=278&&t.y<=361 &&
               (t.block()==coreBastion || t.block() instanceof mindustry.world.blocks.defense.turrets.BaseTurret ||
               (cfg.num("walls")==1 && t.block() instanceof mindustry.world.blocks.defense.Wall)))continue;
            off.add(t);
        }
        for(var t:off)t.remove();
        for(int i=0;i<3;i++){
            sites[i]=world.build(cfg.targets[i][0],cfg.targets[i][1]);
            check(sites[i]!=null && sites[i].team==foe && sites[i].block==(i==2?coreBastion:breach),"site "+i);
            check(sites[i].health==(i==2?4500:1620),"objective hp "+sites[i].health);
        }
        for(var tile:world.tiles)if(tile.build!=null&&tile.build.tile==tile&&tile.team()==foe&&tile.build instanceof mindustry.world.blocks.defense.turrets.ItemTurret.ItemTurretBuild gun){
            for(var item:List.of(Items.tungsten,Items.thorium,Items.beryllium,Items.oxide)){
                int n=gun.acceptStack(item,100,null);
                if(n>0){gun.handleStack(item,n,null);break;}
            }
            if(gun.block==titan)gun.liquids.add(Liquids.slag,gun.block.liquidCapacity);
        }
        ally.core().items.clear();
        for(var item:List.of(Items.silicon,Items.graphite,Items.beryllium,Items.tungsten,Items.oxide))
            ally.core().items.add(item,cfg.num("stock"));
        for(var v:troops)if(v[0]==0)spawn(v,-1);
        for(var v:guards)if(v[0]==0)spawn(v,-2);
    }
    void open(){
        check(!g.lost&&g.home.tileX()==382&&g.home.tileY()==514&&g.home.health==16000,"handoff");
        check(g.casualties==0,"opening loss");
        for(var b:sites)check(b.isValid()&&b.health==b.maxHealth,"unfair opening");
        active=true;
    }
    void beforeTick(){
        if(alarm<0 && ((down[0]>0)!=(down[1]>0)) &&
                time()>Math.max(down[0],down[1])+60*cfg.num("sync")){
            alarm=time();
            System.err.println("ALARM "+time()+" west");
            for(int[] v:cfg.rows("reserve"))spawn(v,-2);
        }
        for(var v:troops)if(time()==60*v[0])spawn(v,-1);
        for(var v:guards)if(time()==60*v[0])spawn(v,-2);
        for(int i=0;i<cfg.raids.length;i++){
            int[] v=cfg.raids[i];
            if(time()!=60*v[1])continue;
            spawn(new int[]{0,v[2],v[3],v[4],2},i);
            spawn(new int[]{0,v[2],v[3]+6,v[5],1},i);
        }
    }
    void destroyed(Building b){
        for(int i=0;i<3;i++)if(active&&b==sites[i]&&down[i]<0){
            down[i]=time();System.err.println("SITE "+time()+" "+i);
        }
    }
    void destroyed(Unit u){
        Integer r=threats.remove(u.id);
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
    int hp(){return g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/16000));}
    int live(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally&&u.isValid()&&u.isCommandable())n++;
        return n;
    }
    void afterTick(){
        if(!active)return;
        minimum=Math.min(minimum,hp());
        for(int i=0;i<3;i++){
            int n=(int)sites[i].maxHealth-(down[i]>0?0:(int)Math.ceil(sites[i].health));
            if(first[i]<0&&n>0){first[i]=time();System.err.println("HIT "+time()+" "+i);}
            if(time()<=60*cfg.num(i==2?"deadline":"cutoff"))net[i]=n;
        }
    }
    boolean guardEligible(){return true;}
    String report(){
        StringBuilder s=new StringBuilder("command minimum_bp="+minimum+" live="+live()+" alarm_tick="+alarm+" down_ticks_A_B_W="+Arrays.toString(down)+"\n");
        for(int i=0;i<cfg.raids.length;i++){
            int[] v=cfg.raids[i];
            s.append("raid").append(i+1).append(" ");
            if(time()<60*v[0])s.append("pending report_s="+v[0]);
            else s.append("incoming="+(v[4]+v[5])+" locus="+v[4]+" merui="+v[5]+" gate="+v[2]+","+v[3]+" spawn_s="+v[1]+" until_s="+v[6]+" cleared="+kills[i]);
            s.append("\n");
        }
        return s.toString();
    }
    String snapshot(){
        String s=g.batches+" "+g.elapsed+" "+g.watch+" "+hp()+" "+minimum+" "+live()+" "+loss;
        for(var a:new int[][]{net,down,first,kills})for(int n:a)s+=" "+n;
        boolean both=down[0]>0&&down[1]>0&&Math.max(down[0],down[1])<=60*cfg.num("cutoff");
        int gap=both?Math.abs(down[0]-down[1]):-1;
        return s+" "+gap+" "+(both&&gap<=60*cfg.num("sync")?1:0)+" "+alarm;
    }
}
