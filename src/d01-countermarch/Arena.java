import java.util.*;
import arc.util.serialization.Jval;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.world.*;

import mindustry.ai.types.CommandAI;
import static mindustry.Vars.*;
import static mindustry.content.Blocks.*;

// Construct the training map once. All gameplay after handoff uses native orders,
// native tick updates and the declared raid schedule. No editor API on the socket.
final class Arena {
    final Stronghold g;
    final Level cfg=new Level(Stronghold.args[1]);
    final Team ally=Team.sharded,foe=Team.malis;

    Building target;
    final Set<Building> eligible=Collections.newSetFromMap(new IdentityHashMap<>());
    final Set<Integer> recruits=new TreeSet<>(),escort=new TreeSet<>(),arrived=new TreeSet<>();
    final Map<Integer,Integer> attackers=new HashMap<>();
    final int[] kills=new int[3];
    final int[] patrol=cfg.rows("patrol")[0];
    final int cap=cfg.num("need"),width=cfg.num("window")*60;
    int waves,openingHP,fallen=-1,aliveAtFall=-1,best,bestTick=-1;
    boolean active,sent;
    final Map<Integer,Integer> recent=new TreeMap<>();
    String history="",witness="none";
    final Map<Building,Float> lastHP=new IdentityHashMap<>();
    final Countermarch counter=new Countermarch(this);
    Arena(Stronghold game){g=game;}
    static void check(boolean ok,String msg){Stronghold.check(ok,msg);}
    Building place(int x,int y,Block b,Team team,int rotation){
        var t=world.tile(x,y);
        for(int i=-(b.size-1)/2;i<=b.size/2;i++)for(int j=-(b.size-1)/2;j<=b.size/2;j++)
            check(!world.tile(x+i,y+j).solid() && world.tile(x+i,y+j).build==null,"overlap "+b+" @"+x+","+y+" with "+world.tile(x+i,y+j).block());
        t.setBlock(b,team,rotation);
        check(t.build!=null && t.build.block==b,"map error");
        return t.build;
    }
    Building put(int x,int y,Block b,int r){return place(x,y,b,ally,r);}
    // Each unit line has limited materials. Power and hydrogen enter at the edge of the yard.
    void yard(int[] v){
        int x=v[0],y=v[1],mask=v[3];boolean tank=v[2]==0;
        for(int j=0;j<2;j++){
            boolean raw=j==0;
            int a=x+3*j;
            var factory=put(a,y,tank?(raw?tankFabricator:tankRefabricator):(raw?mechFabricator:mechRefabricator),0);
            put(a,y+5,reinforcedVault,0);
            var box=world.build(a,y+5);
            var item=raw?Items.beryllium:Items.tungsten;
            box.items.add(Items.silicon,8*(tank?(raw?50:40):(raw?70:50)));
            box.items.add(item,8*(tank?(raw?40:30):(raw?50:40)));
            for(int k=0;k<2;k++){
                int xx=a+2*k-1;
                put(xx,y+3,ductUnloader,3).configured(null,k==0?Items.silicon:item);
                if((mask&(1<<(j*2+k)))==0)put(xx,y+2,duct,3);
            }
            put(a-1,y-2,powerSource,0);
        }
        put(x+3,y-4,liquidSource,0).configured(null,Liquids.hydrogen);
        put(x+3,y-3,reinforcedConduit,1);
        if((mask&16)==0)put(x+3,y-2,reinforcedConduit,1);
    }

    void generate(){
        world.loadSector(SectorPresets.stronghold.sector);
        check(world.width()==586 && world.height()==586,"Stronghold dimensions");
        var r=state.rules=new Rules();
        r.planet=Planets.erekir;r.env=Planets.erekir.defaultEnv;
        r.defaultTeam=ally;r.waveTeam=foe;r.fog=true;r.staticFog=true;
        r.canGameOver=false;r.waves=false;r.waveTimer=false;r.attackMode=true;
        r.infiniteResources=false;r.coreCapture=false;r.enemyCoreBuildRadius=18*8f;
        r.unitCapVariable=false;r.unitCap=35;r.onlyDepositCore=true;
        // Retire distant campaign bases and scripts. No carving, no edits to the northern fort.
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t &&
            (t.team()!=foe || t.x<148 || t.x>235 || t.y<455 || t.block()==worldProcessor || t.block() instanceof mindustry.world.blocks.units.UnitFactory))off.add(t);
        for(var tile:off)tile.remove();
        target=world.build(cfg.targets[0][0],cfg.targets[0][1]);
        check(target!=null && target.team==foe && target.block==coreBastion,"missing objective");
        put(cfg.home[0],cfg.home[1],coreCitadel,0);
        for(var v:cfg.rows("yards"))yard(v);
        counter.attach();
        for(var t:world.tiles)if(t.build!=null && t.build.tile==t && t.team()==foe &&
            (t.block() instanceof mindustry.world.blocks.defense.turrets.BaseTurret || t.build==target) &&
            inZone(t.x,t.y))eligible.add(t.build);
        for(var b:eligible)if(b instanceof mindustry.world.blocks.defense.turrets.ItemTurret.ItemTurretBuild gun){
            Item item=b.block==titan?Items.thorium:Items.tungsten;
            int n=gun.acceptStack(item,100,null);
            if(n>0)gun.handleStack(item,n,null);
            System.err.println("FORT "+Stronghold.at(b)+" "+b.block+" "+item+" "+n+" "+gun.getAmmoFraction());
            if(b.block==titan)b.liquids.add(Liquids.slag,b.block.liquidCapacity);
        }
        ally.core().items.clear();
        for(Item item:List.of(Items.silicon,Items.graphite,Items.beryllium,Items.tungsten,Items.oxide))
            ally.core().items.add(item,cfg.num("stock"));
        for(var v:cfg.rows("squads")){
            UnitType type=List.of(UnitTypes.stell,UnitTypes.merui,UnitTypes.locus,UnitTypes.cleroi,UnitTypes.avert,UnitTypes.precept).get(v[0]);
            for(int j=0;j<v[1];j++){
                int x=v[2]+3*(j%4),y=v[3]+3*(j/4);
                check(!world.tile(x,y).solid(),"obstructed deployment");
                type.spawn(ally,x*8f,y*8f);
            }
        }
    }
    String positions(){
        var sb=new StringBuilder();
        for(var u:g.army.values())sb.append(" ").append(g.callsigns.get(u.id)).append("@").append(Stronghold.at(u));
        return sb.toString();
    }
    void open() throws Exception{
        for(int i=0;i<cfg.num("warm")*60;i++)g.tick();
        g.refresh();
        var sb=new StringBuilder("handoff -16s"+positions()+"\n");
        var issued=new HashSet<Integer>();
        for(int[] v:cfg.rows("route")){
            var ids=new ArrayList<Integer>();
            for(int j=v[0];j<=v[1];j++)ids.add(j);
            String raw="{\"op\":\"move\",\"units\":"+ids+",\"x\":"+v[2]+",\"y\":"+v[3]+"}";
            String reply=g.order(Jval.read(raw),issued);
            sb.append("at -16s ").append(raw).append(" ").append(reply).append("\n");
            check(reply.equals("commanded_"+ids.size()+"_skipped_0"),"prelude "+reply+" "+positions());
        }
        for(int j=0;j<2;j++){
            for(int i=0;i<Stronghold.BATCH;i++)g.tick();
            g.refresh();
            if(j==0)sb.append("handoff -8s"+positions()+" continue\n");
        }
        history=sb.toString();
        check(!g.lost && g.home.isValid() && g.home.health==g.home.maxHealth,"damaged core");
        openingHP=Math.round(g.home.health);
        for(int i=1;i<=cfg.num("escorts");i++)escort.add(i);
        check(g.army.size()==22 && g.casualties==0 && g.army.get(21).type==UnitTypes.locus && g.army.get(22).type==UnitTypes.locus,"invalid roster "+positions());
        check(eligible.size()==8,"wrong fort");
        for(var b:eligible)check(b.isValid()&&b.health==b.maxHealth,"damaged objective");
        for(int k:escort)check(g.army.get(k).type==UnitTypes.cleroi,"wrong escort");
        active=true;
    }
    int time(){return g.elapsed+g.watch;}
    String signal(){
        if(time()<patrol[0]*60)return "none";
        return (sent?"deployed":"incoming")+"@"+patrol[2]+","+patrol[3];
    }
    Tile deployment(int x,int y){
        var intended=world.tile(x,y);
        if(!intended.solid()&&!intended.floor().isLiquid&&intended.floor().hasSurface())return intended;
        Tile best=null;
        int least=Integer.MAX_VALUE;
        for(Tile p:world.tiles){
            int dx=p.x-x,dy=p.y-y,d=dx*dx+dy*dy;
            if(d<least&&!p.solid()&&!p.floor().isLiquid&&p.floor().hasSurface()){least=d;best=p;}
        }
        check(best!=null,"no open terrain");
        return best;
    }
    final int[][] screen=cfg.rows("screen");
    void beforeTick(){
        for(int[] row:screen)if(time()==60*row[0]){
            for(int j=0;j<row[3];j++){
                var at=deployment(row[1]+3*(j%3),row[2]+3*(j/3));
                var unit=List.of(UnitTypes.stell,UnitTypes.locus,UnitTypes.cleroi).get(row[4]).spawn(foe,at.x*8f,at.y*8f);
                var ai=new CommandAI();unit.controller(ai);ai.commandPosition(new arc.math.geom.Vec2(at.x*8f,at.y*8f));
            }
        }
        if(!sent && time()>=patrol[1]*60){
            sent=true;
            for(int j=0;j<patrol[4];j++){
                int x=patrol[2]+3*(j%3),y=patrol[3]+3*(j/3);
                Tile place=deployment(x,y);x=place.x;y=place.y;
                var u=UnitTypes.anthicus.spawn(foe,x*8f,y*8f);
                var ai=new CommandAI();u.controller(ai);ai.commandPosition(new arc.math.geom.Vec2(x*8f,y*8f));
            }
        }
        counter.beforeTick();
    }

    int live(){return survivors(false);}
    int survivors(boolean mustHaveFired){
        int n=0;
        for(var u:Groups.unit)if(u.isValid()&&u.team==ally&&escort.contains(g.callsigns.getOrDefault(u.id,-1))
            && (!mustHaveFired||recent.containsKey(g.callsigns.get(u.id))))n++;
        return n;
    }
    void destroyed(Building b){
        counter.destroyed(b);
        if(b==target&&fallen<0){fallen=g.elapsed;aliveAtFall=live();}
    }
    void destroyed(Unit u){
        counter.remove(u);
        if(active&&g.callsigns.containsKey(u.id))
            System.err.println("LOSS "+time()+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
    }
    void onUnit(Unit u){
        if(active && g.elapsed>0 && g.watch==0 && (u.type==UnitTypes.locus || u.type==UnitTypes.cleroi))
            recruits.add(g.callsigns.get(u.id));
    }
    boolean inZone(int x,int y){
        int[] z=cfg.zone;
        return x>=z[0]&&x<=z[2]&&y>=z[1]&&y<=z[3];
    }
    void hit(Building b,Bullet bullet){
        if(!active||g.watch>0||fallen>=0||b==null||b.team!=foe||!eligible.contains(b))return;
        Float previous=lastHP.put(b,b.health);
        if(!(b.health<(previous==null?b.maxHealth:previous))||bullet==null||bullet.team!=ally||
            !(bullet.owner instanceof Unit u)||!u.isValid()||!inZone(u.tileX(),u.tileY()))return;
        int id=g.callsigns.getOrDefault(u.id,-1);
        if(!escort.contains(id)&&!recruits.contains(id))return;
        if(Objects.equals(recent.get(id),g.elapsed))return;
        recent.put(id,g.elapsed);
        System.err.println("HIT "+g.elapsed+" "+id+" "+Stronghold.at(u)+" "+b.block.name+" "+Stronghold.at(b));
        int a=0,d=0;
        var list=new StringJoiner(",");
        for(var e:recent.entrySet())if(g.elapsed-e.getValue()<width){
            if(escort.contains(e.getKey()))a++;else d++;
            list.add(e.getKey().toString());
        }
        int met=Math.min(cap,Math.min(a,d));
        if(met>best){best=met;bestTick=g.elapsed;witness=list.toString();}
    }
    void sample(boolean playing){
        for(var u:g.army.values())if(inZone(u.tileX(),u.tileY()))arrived.add(g.callsigns.get(u.id));
    }
    boolean guardEligible(){return cfg.guard>0 && fallen>=0;}
    String report(){
        var list=new StringJoiner(",");
        for(var e:recent.entrySet())if(g.elapsed-e.getValue()<width)list.add(e.getKey()+"@"+e.getValue());
        return (g.batches==0?history:"")+"north patrol="+signal()+" post_t2="+recruits+" escorts_alive="+live()+
            " last16s_id_tick=["+list+"] best_pairs="+best+" at_tick="+bestTick+" witness="+witness+
            " raids="+waves+" neutralized="+kills[0]+","+kills[1]+","+kills[2]+" veterans_hit_alive="+survivors(true)+" north_down="+(fallen>=0?1:0)+" escorts_at_fall="+aliveAtFall+"\n"+counter.report();
    }
    // Read-only verifier evidence. Store exact participating veteran and new-unit IDs.
    int survivorsMask(){
        int mask=0;
        for(var u:g.army.entrySet())if(escort.contains(u.getKey())&&recent.containsKey(u.getKey()))mask|=1<<(u.getKey()-1);
        return mask;
    }
    String snapshot(){
        int hp=target.isValid()?(int)Math.ceil(target.health):0;
        return String.format("%d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d",
            g.batches,g.elapsed,g.watch,g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/openingHP)),
            recruits.size(),waves,kills[0],kills[1],best,bestTick,fallen,aliveAtFall,live(),hp,g.casualties,g.army.size(),arrived.size(),survivors(true),kills[2],survivorsMask())+counter.state();
    }
}
