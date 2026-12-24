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
    final List<Building> hospitals=new ArrayList<>();
    Building citadel;
    int minimum=10000,first=-1,down=-1,net,loss,seen=-1;
    float previous=16000,restored;
    boolean active;
    Arena(Stronghold game){g=game;}
    static void check(boolean ok,String msg){Stronghold.check(ok,msg);}
    int time(){return g.elapsed+g.watch;}
    Building place(int x,int y,Block block){
        for(int i=-block.size/2;i<=block.size/2;i++)for(int j=-block.size/2;j<=block.size/2;j++)
            check(!world.tile(x+i,y+j).solid()&&world.build(x+i,y+j)==null,"blocked "+(x+i)+","+(y+j));
        var t=world.tile(x,y);t.setBlock(block,foe,0);
        check(t.build!=null && t.block()==block,"missing block");
        return t.build;
    }
    void supply(int[] a){
        int x=a[0],y=a[1];
        Building b=place(x,y,regenProjector);
        hospitals.add(b);
        place(x+2,y,powerSource);
        for(var c:b.block.consumers)if(c instanceof mindustry.world.consumers.ConsumeLiquid l){
            System.err.println("LIQ "+l.liquid+" "+l.amount);
            place(x-2,y,liquidSource).configured(null,l.liquid);
        }
    }
    void spawn(int[] v,int team){
        for(int j=0;j<v[3];j++){
            var type=switch(v[4]){
                case 0 -> UnitTypes.avert;
                case 1 -> UnitTypes.obviate;
                case 2 -> UnitTypes.quell;
                default -> throw new IllegalArgumentException("unit type");
            };
            var u=type.spawn(team==0?ally:foe,(v[1]+j%4*3)*8f,(v[2]+j/4*3)*8f);
            if(team==1){
                var ai=new CommandAI();u.controller(ai);ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));
            }
            System.err.println("SPAWN "+time()+" "+(team==0?"ally":"patrol")+" "+u.id+" "+type+" "+Stronghold.at(u));
        }
    }
    final int[][] troops=cfg.rows("squads"),guards=cfg.rows("defenses");
    void generate(){
        world.loadSector(SectorPresets.siege.sector);
        check(world.width()==400&&world.height()==600,"Siege dimensions");
        var r=state.rules=new Rules();
        r.planet=Planets.erekir;r.env=Planets.erekir.defaultEnv;
        r.defaultTeam=ally;r.waveTeam=foe;r.fog=true;r.staticFog=true;
        r.canGameOver=false;r.waves=false;r.waveTimer=false;r.attackMode=true;
        r.infiniteResources=false;r.coreCapture=false;r.enemyCoreBuildRadius=18*8f;
        r.unitCapVariable=false;r.unitCap=50;r.onlyDepositCore=true;
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t){
            if(t.block()==coreBastion&&t.team()==ally)continue;
            if(t.block()==coreCitadel&&t.team()==foe){citadel=t.build;continue;}
            if(t.team()==foe && t.y>=cfg.num("line") && (t.block()==breach||t.block()==diffuse))continue;
            off.add(t);
        }
        for(var tile:off)tile.remove();
        check(citadel!=null&&citadel.health==16000&&citadel.tileX()==248&&citadel.tileY()==484,"citadel");
        for(int[] v:cfg.rows("menders"))supply(v);
        for(int[] v:cfg.rows("flak"))place(v[0],v[1],v[2]==0?breach:diffuse);
        for(var tile:world.tiles)if(tile.build!=null&&tile.build.tile==tile&&tile.team()==foe&&tile.build instanceof mindustry.world.blocks.defense.turrets.ItemTurret.ItemTurretBuild gun){
            for(var item:List.of(Items.tungsten, Items.beryllium, Items.thorium, Items.oxide, Items.graphite)){
                int n=gun.acceptStack(item,100,null);
                if(n>0){gun.handleStack(item,n,null);System.err.println("GUN "+Stronghold.at(gun)+" "+gun.block+" "+item+" "+n);break;}
            }
        }
        ally.core().items.clear();
        for(var item:List.of(Items.silicon,Items.graphite,Items.beryllium,Items.tungsten,Items.oxide))
            ally.core().items.add(item,cfg.num("stock"));
        for(int[] v:troops)if(v[0]==0)spawn(v,0);
        for(int[] v:guards)if(v[0]==0)spawn(v,1);
    }
    void open(){
        check(!g.lost && g.home.health==4500 && g.home.tileX()==124 && g.home.tileY()==52,"handoff");
        check(g.casualties==0 && citadel.health==16000,"unfair opening");
        for(var b:hospitals)System.err.println("MEND "+Stronghold.at(b)+" eff="+b.efficiency+" power="+b.power.status+" liquid="+b.liquids);
        active=true;
    }
    void beforeTick(){
        for(int[] v:troops)if(time()==60*v[0])spawn(v,0);
        for(int[] v:guards)if(time()==60*v[0])spawn(v,1);
        for(int n=0;n<cfg.raids.length;n++){
            var v=cfg.raids[n];
            if(time()!=60*v[1])continue;
            for(int j=0;j<v[4]+v[5];j++){
                var u=(j<v[4]?UnitTypes.avert:UnitTypes.obviate).spawn(foe,(v[2]+j%4*3)*8f,(v[3]+j/4*3)*8f);
                var ai=new CommandAI();u.controller(ai);ai.commandTarget(g.home);
                hostile.put(u.id,n);
                System.err.println("SPAWN "+time()+" "+n+" "+u.id+" "+Stronghold.at(u));
            }
        }
    }
    void destroyed(Building b){
        if(active&&b==citadel&&down<0){down=time();System.err.println("SITE "+time()+" citadel");}
        if(active&&hospitals.contains(b))System.err.println("SITE "+time()+" mend "+Stronghold.at(b));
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
    int reserves(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally && u.isValid() && u.type==UnitTypes.quell)n++;
        return n;
    }
    int hp(){return down<0?(int)Math.ceil(citadel.health):0;}
    void afterTick(){
        if(!active)return;
        minimum=Math.min(minimum,integrity());
        float h=down<0?citadel.health:0;
        if(first<0&&h<16000){first=time();System.err.println("HIT "+time()+" first");}
        if(h>previous)restored+=h-previous;
        previous=h;
        if(time()<=cfg.num("deadline")*60)net=16000-hp();
        if(time()%480==0&&down<0&&g.visible(248,484)&&seen<0)seen=time();
    }
    boolean guardEligible(){return true;}
    String report(){
        StringBuilder s=new StringBuilder("command minimum_bp="+minimum+" live="+live()+" quell="+reserves()+" citadel_down_tick="+down+"\n");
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
        int alive=0;
        for(var b:hospitals)if(b.isValid())alive++;
        String s=g.batches+" "+g.elapsed+" "+g.watch+" "+integrity()+" "+minimum+" "+live()+" "+loss+
                " "+net+" "+first+" "+down+" "+(int)restored+" "+seen+" "+alive+" "+hp();
        for(int k:kills)s+=" "+k;
        s+=" "+reserves();
        return s;
    }
}
