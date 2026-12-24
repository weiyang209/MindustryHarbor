import java.util.*;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.world.*;
import mindustry.type.Item;
import mindustry.ai.types.CommandAI;
import mindustry.input.InputHandler;
import static mindustry.Vars.*;
import static mindustry.content.Blocks.*;

final class Arena {
    final Stronghold g;
    final Level cfg=new Level(Stronghold.args[1]);
    final Team ally=Team.sharded,foe=Team.malis;
    final Map<Integer,Integer> hostile=new HashMap<>();
    final int[] kills=new int[cfg.raids.length];
    final Building[] bins=new Building[3];
    final int[][] loads=cfg.rows("loads");
    final int[] issued=new int[3],delivered=new int[3];
    final int[] arrival=new int[loads.length];
    Item[] goods;
    int minimum=10000,carrying=-1,capacity;
    boolean active;
    Arena(Stronghold game){g=game;}
    static void check(boolean ok,String msg){Stronghold.check(ok,msg);}
    int time(){return g.elapsed+g.watch;}
    Building citadel;
    int down=-1,net,loss;
    void wing(int[] v){
        for(int j=0;j<v[3];j++){
            var type=v[4]==0?UnitTypes.avert:UnitTypes.obviate;
            type.spawn(ally,(v[1]+j%4*3)*8f,(v[2]+j/4*3)*8f);
        }
    }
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
            off.add(t);
        }
        for(var tile:off)tile.remove();
        check(citadel.health==16000&&citadel.tileX()==248&&citadel.tileY()==484,"citadel");
        for(int[] v:cfg.rows("squads"))if(v[0]==0)wing(v);
        for(int j=0;j<4;j++){
            var u=UnitTypes.obviate.spawn(foe,(234+j*4)*8f,478*8f);
            var ai=new CommandAI();u.controller(ai);ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));
        }
        ally.core().items.clear();
        goods=new Item[]{Items.tungsten,Items.oxide,Items.silicon};
        for(int j=0;j<3;j++){
            int bx=cfg.targets[j][0],by=cfg.targets[j][1],min=Integer.MAX_VALUE;
            Tile best=null;
            for(int x=bx-45;x<=bx+45;x++) for(int y=by-45;y<=by+45;y++){
                int d=(x-bx)*(x-bx)+(y-by)*(y-by);
                if(d>=min)continue;
                boolean ok=true;
                for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){
                    var t=world.tile(x+a,y+b);
                    if(t==null||t.solid()||t.build!=null||!t.floor().hasSurface()||t.floor().isLiquid)ok=false;
                }
                if(ok){min=d;best=world.tile(x,y);}
            }
            check(best!=null,"no warehouse");
            best.setBlock(reinforcedVault,ally,0);
            bins[j]=best.build;
            System.err.println("DEPOT "+j+" "+Stronghold.at(bins[j])+" "+bins[j].health+" "+bins[j].block.itemCapacity);
        }
    }
    void open(){
        check(g.home.tileX()==124&&g.home.tileY()==52&&g.home.health==4500,"home");
        capacity=g.pilot.unit().type.itemCapacity;
        System.err.println("PILOT "+capacity+" "+g.pilot.unit().speed()+" "+g.pilot.unit().type);
        check(capacity==60&&g.pilot.unit().type==UnitTypes.evoke,"wrong transport");
        check(loads.length==23&&cfg.raids.length==10,"timeline");
        for(int k=0;k<3;k++)check(bins[k].tileX()==cfg.targets[k][0]&&bins[k].tileY()==cfg.targets[k][1],"location");
        for(int[] job:loads)bins[job[0]].items.add(goods[job[0]],capacity);
        active=true;
    }
    String cargo(String op,int x,int y){
        if(g.pilot.dead())return "builder_offline";
        Unit p=g.pilot.unit();
        if(op.equals("load")){
            if(carrying>=0 || p.stack.amount!=0)return "cargo_full";
            for(int i=0;i<loads.length;i++){
                int k=loads[i][0];Building b=bins[k];
                if(arrival[i]!=0||!b.isValid()||b.tileX()!=x||b.tileY()!=y)continue;
                if(time()<loads[i][1]*60)return "not_ready";
                if(!p.within(b,8*15f))return "too_far";
                int before=b.items.get(goods[k]);
                InputHandler.requestItem(g.pilot,b,goods[k],capacity);
                if(p.stack.amount!=capacity)return "not_loaded";
                check(p.item()==goods[k]&&before-b.items.get(goods[k])==capacity,"bad payload");
                System.err.println("LOAD "+time()+" "+i+" "+k+" "+Stronghold.at(p)+" "+p.stack.amount);
                issued[k]++;carrying=i;
                return "loaded_"+(i+1);
            }
            return "no_dispatch";
        }
        if(carrying<0||p.stack.amount!=capacity)return "empty_hold";
        if(!p.within(g.home,8*15f)||x!=124||y!=52)return "too_far";
        int k=loads[carrying][0],before=g.home.items.get(goods[k]);
        if(p.item()!=goods[k])return "wrong_manifest";
        InputHandler.transferInventory(g.pilot,g.home);
        if(g.home.items.get(goods[k])-before!=capacity)return "not_unloaded";
        int i=carrying;delivered[k]++;arrival[i]=time();carrying=-1;
        check(p.stack.amount==0&&before+capacity==delivered[k]*capacity,"cargo conservation");
        System.err.println("DELIVER "+time()+" "+i+" "+k+" "+Stronghold.at(p)+" "+(before+capacity));
        return "delivered_"+(i+1);
    }
    final int[][] wings=cfg.rows("squads");
    void beforeTick(){
        for(int[] v:wings)if(time()==v[0]*60)wing(v);
        for(int n=0;n<cfg.raids.length;n++){
            var v=cfg.raids[n];if(time()!=60*v[1])continue;
            Building goal=v[6]==3?g.home:bins[v[6]];
            for(int j=0;j<v[4]+v[5];j++){
                var u=(j<v[4]?UnitTypes.avert:UnitTypes.obviate).spawn(foe,(v[2]+j%4*3)*8f,(v[3]+j/4*3)*8f);
                var ai=new CommandAI();u.controller(ai);ai.commandTarget(goal.isValid()?goal:g.home);
                hostile.put(u.id,n);
                System.err.println("SPAWN "+time()+" "+n+" "+u.id);
            }
        }
    }
    void destroyed(Building b){
        if(active&&b==citadel){down=time();System.err.println("SITE "+time()+" citadel");}
        for(int k=0;k<3;k++)if(b==bins[k])System.err.println("SITE "+time()+" depot"+k);
    }
    void destroyed(Unit u){
        Integer r=hostile.remove(u.id);
        if(r!=null && time()<=60*cfg.raids[r][7]){
            kills[r]++;System.err.println("KILL "+time()+" "+r+" "+u.id);
        }
        if(active&&g.callsigns.containsKey(u.id)){loss++;System.err.println("LOSS "+time()+" "+g.callsigns.get(u.id));}
    }
    void damage(Unit victim,Bullet b){}
    void hit(Building b,Bullet bullet){}
    int hp(){return g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/4500));}
    void afterTick(){
        if(!active)return;
        minimum=Math.min(minimum,hp());
        if(time()<=60*cfg.num("deadline"))net=down>0?16000:16000-(int)Math.ceil(citadel.health);
    }
    int live(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally&&u.isValid()&&u.isCommandable())n++;
        return n;
    }
    int protectedBins(){int n=0;for(var b:bins)if(b.isValid())n++;return n;}
    boolean guardEligible(){return true;}
    int ontime(){
        int n=0;
        for(int i=0;i<arrival.length;i++)if(arrival[i]>0&&arrival[i]<=loads[i][2]*60)n++;
        return n;
    }
    String report(){
        StringBuilder s=new StringBuilder("airlift time_s="+time()/60+" manifest="+(carrying+1)+" ontime="+ontime()+"/23 issued="+Arrays.toString(issued)+" received="+Arrays.toString(delivered)+"\n");
        s.append("front minimum_bp="+minimum+" live="+live()+" citadel_down_tick="+down+" depots=");
        for(var b:bins)s.append(b.isValid()?Math.round(b.health):0).append(' ');
        s.append("\n");
        for(int i=0;i<loads.length;i++){
            var v=loads[i];
            if(arrival[i]>0 || v[1]>time()/60+152)continue;
            s.append("lot").append(i+1).append(" port=").append("ABC".charAt(v[0])).append(" release_s=").append(v[1]).append(" due_s=").append(v[2]).append(carrying==i?" aboard":"").append("\n");
        }
        for(int i=0;i<cfg.raids.length;i++){
            var v=cfg.raids[i];
            if(time()<60*v[0]||time()>60*v[7])continue;
            s.append("raid").append(i+1).append(" target=").append("ABCH".charAt(v[6])).append(" gate=").append(v[2]).append(',').append(v[3])
             .append(" spawn_s=").append(v[1]).append(" due_s=").append(v[7]).append(" avert=").append(v[4]).append(" obviate=").append(v[5]).append(" cleared=").append(kills[i]).append("\n");
        }
        s.append("interceptions=").append(Arrays.toString(kills)).append("\n");
        return s.toString();
    }
    String snapshot(){
        String s=g.batches+" "+g.elapsed+" "+g.watch+" "+hp()+" "+minimum+" "+live()+" "+loss+" "+net+" "+down+" "+protectedBins()+" "+carrying;
        for(int n:kills)s+=" "+n;
        for(int n:arrival)s+=" "+n;
        return s+" "+ontime();
    }
}
