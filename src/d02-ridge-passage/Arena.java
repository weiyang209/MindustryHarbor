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
    final Map<Integer,Integer> hostile=new HashMap<>();
    final int[] kills={0,0}, lanes={-1,-1}, west=new int[2],east=new int[2];
    final Set<Integer> hit=new TreeSet<>(), traversed=new TreeSet<>(),repelled=new TreeSet<>();
    final int[] since=new int[21];
    final Set<Integer> extracted=new TreeSet<>();
    final int[] ambush=cfg.rows("ambush")[0];
    final int[][] gates=cfg.rows("gates");
    int openingHP,fallen=-1,best,peakA,peakB,first=-1;
    String history="",bestTeam="none";
    boolean active;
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
            box.items.add(Items.silicon,4*(tank?(raw?50:40):(raw?70:50)));
            box.items.add(item,4*(tank?(raw?40:30):(raw?50:40)));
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
        // Retire distant campaign bases and scripts. No carving, no edits to the southwestern fort.
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t &&
            (t.team()!=foe || t.x>100 || t.y<215 || t.y>290 || t.block()==worldProcessor || t.block() instanceof mindustry.world.blocks.units.UnitFactory))off.add(t);
        for(var tile:off)tile.remove();
        target=world.build(cfg.targets[0][0],cfg.targets[0][1]);
        check(target!=null && target.team==foe && target.block==coreBastion,"missing objective");
        put(cfg.home[0],cfg.home[1],coreCitadel,0);
        for(var v:cfg.rows("yards"))yard(v);

        for(var t:world.tiles)if(t.build!=null && t.build.tile==t && t.team()==foe &&
            (t.block() instanceof mindustry.world.blocks.defense.turrets.BaseTurret || t.build==target) &&
            t.y>245)eligible.add(t.build);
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
        check(g.army.size()==20 && g.casualties==0,"roster "+positions());
        for(int i=1;i<=20;i++)check(g.army.get(i).type==(i<=10?UnitTypes.cleroi:i<=14?UnitTypes.precept:UnitTypes.locus),"roster");
        for(var b:eligible)check(b.isValid()&&b.health==b.maxHealth,"damaged fort");
        check(target.health==4500 && eligible.contains(target),"enemy mismatch");
        for(int[] gate:new int[][]{{ambush[2],ambush[3],ambush[4]},
                            {gates[0][0],gates[0][1],15},{gates[0][2],gates[0][3],15}}){
            for(int j=0;j<gate[2];j++){
                var tile=world.tile(gate[0]+3*(j%4),gate[1]+3*(j/4));
                check(!tile.solid()&&!tile.floor().isLiquid&&tile.floor().hasSurface(),"blocked rally");
            }
        }
        check(cfg.needA+cfg.needB==cfg.num("recover") && cfg.num("back")==6,"invalid formation");
        active=true;
    }
    int time(){return g.elapsed+g.watch;}
    int count(int r,int lane){
        int n=0;
        for(Unit u:Groups.unit)if(u.isValid()&&u.team==ally&&u.isCommandable()&&
          Math.abs(u.tileX()-gates[r][lane*2])+Math.abs(u.tileY()-gates[r][lane*2+1])<=26)n++;
        return n;
    }
    void wave(int r,int x,int y,int tanks,int mechs){
        for(int i=0;i<tanks+mechs;i++){
            var t=world.tile(x+i%4*3,y+i/4*3);
            check(t!=null,"invalid gate");
            var u=(r==-1?UnitTypes.anthicus:i<tanks?UnitTypes.locus:UnitTypes.merui).spawn(foe,t.x*8f,t.y*8f);
            var ai=new CommandAI();u.controller(ai);
            if(r==-1)ai.commandPosition(new arc.math.geom.Vec2(u.x,u.y));else ai.commandTarget(g.home);
            hostile.put(u.id,r);
            System.err.println("SPAWN "+time()+" "+r+" "+u.id+" "+Stronghold.at(u));
        }
    }
    void beforeTick(){
        if(time()==60*ambush[1])wave(-1,ambush[2],ambush[3],ambush[4],0);
        for(int i=0;i<2;i++){
            var spec=cfg.raids[i];
            if(time()==spec[1]*60){
                int a=2*lanes[i];
                wave(i,gates[i][a],gates[i][a+1],spec[2],spec[3]);
            }
        }
    }
    void destroyed(Building b){
        if(active && b==target && fallen<0)fallen=time();
    }
    void destroyed(Unit u){
        Integer r=hostile.remove(u.id);
        if(r!=null && r>=0 && time()<=60*cfg.raids[r][4])kills[r]++;
        if(active&&g.callsigns.containsKey(u.id))System.err.println("LOSS "+time()+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
    }
    boolean inside(Unit u){
        int x=u.tileX()-cfg.targets[0][0],y=u.tileY()-cfg.targets[0][1];
        return x*x+y*y<=36*36;
    }
    void credited(Bullet b,boolean returning){
        if(b==null||b.damage<=0||b.team!=ally||!(b.owner instanceof Unit u)||!u.isValid()||u.team!=ally)return;
        int id=g.callsigns.getOrDefault(u.id,0);
        if(id<1 || id>20)return;
        if(returning){
            if(extracted.contains(id)&&u.within(g.home,40*8f)&&repelled.add(id))
                System.err.println("RELAY "+time()+" "+id+" "+Stronghold.at(u));
        }else if(time()<=cfg.deadline && inside(u) && hit.add(id))
            System.err.println("HIT "+time()+" "+id+" "+Stronghold.at(u));
    }
    void damage(Unit victim,Bullet b){
        if(!active || victim.team!=foe)return;
        Integer r=hostile.get(victim.id);
        if(r!=null && (r<0 || time()<=60*cfg.raids[r][4]))credited(b,r>=0);
    }
    void hit(Building b,Bullet bullet){
        if(active && b!=null && b.team==foe && eligible.contains(b))credited(bullet,false);
    }
    void afterTick(){
        if(!active)return;
        for(int i=0;i<2;i++)if(time()==60*cfg.raids[i][0]){
            west[i]=count(i,0);east[i]=count(i,1);lanes[i]=west[i]<=east[i]?0:1;
        }
        if(time()==cfg.num("exit")*60 && fallen>=0){
            for(Unit u:Groups.unit)if(u.isValid() && u.team==ally && u.tileY()>=318 && u.health>=u.maxHealth*.4f){
                int id=g.callsigns.getOrDefault(u.id,0);
                if(traversed.contains(id))extracted.add(id);
            }
            System.err.println("EXIT "+time()+" "+extracted);
        }
        if(time()>cfg.deadline)return;
        int a=0,b=0;
        var group=new StringJoiner(",");
        for(Unit u:Groups.unit)if(u.isValid()&&u.team==ally){
            int id=g.callsigns.getOrDefault(u.id,0);
            if(!hit.contains(id))continue;
            if(!inside(u)||u.health<u.maxHealth*.4f){since[id]=0;continue;}
            if(since[id]==0)since[id]=time();
            if(time()-since[id]+1<180)continue;
            traversed.add(id);
            if(id<=10)a++;else b++;
            group.add(""+id);
        }
        int n=Math.min(cfg.needA,a)+Math.min(cfg.needB,b);
        if(n>best){
            best=n;peakA=a;peakB=b;first=time();bestTeam=group.toString();
            System.err.println("LOCK "+time()+" "+a+" "+b+" "+bestTeam);
        }
    }
    boolean guardEligible(){return true;}
    int survivors(){
        int n=0;
        for(var e:g.army.entrySet())if(extracted.contains(e.getKey())&&e.getValue().isValid())n++;
        return n;
    }
    String report(){
        String signal=time()<ambush[0]*60?"pending":ambush[2]+","+ambush[3];
        StringBuilder s=new StringBuilder(g.batches==0?history:"");
        s.append("intercept=").append(signal).append(" hit_by=").append(hit).append(" qualified=").append(traversed)
         .append(" peak=").append(peakA).append("+").append(peakB).append(" tick=").append(first)
         .append(" roster=").append(bestTeam).append(" down_tick=").append(fallen)
         .append(" extracted=").append(extracted).append(" veterans_alive=").append(survivors()).append(" returned_fire=").append(repelled).append("\n");
        s.append("defense cleared=").append(kills[0]).append(",").append(kills[1]);
        for(int i=0;i<2;i++)if(lanes[i]>=0){
            int k=lanes[i]*2;
            s.append(" raid").append(i+1).append("@").append(gates[i][k]).append(",").append(gates[i][k+1])
             .append(" counts=").append(west[i]).append(",").append(east[i]);
        }
        return s.append("\n").toString();
    }
    int mask(Set<Integer> set){int n=0;for(int i:set)n|=1<<(i-1);return n;}
    int paired(Set<Integer> group,int a,int b){
        int lead=Integer.bitCount(mask(group)&1023);
        return Math.min(a,lead)+Math.min(b,group.size()-lead);
    }
    String snapshot(){
        int hp=target.isValid()?(int)Math.ceil(target.health):0;
        return String.format("%d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d",
            g.batches,g.elapsed,g.watch,g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/openingHP)),
            best,peakA,peakB,first,hp,fallen,kills[0],kills[1],survivors(),repelled.size(),g.casualties,
            mask(hit),mask(traversed),mask(repelled),lanes[0],lanes[1])+" "+paired(extracted,cfg.needA,cfg.needB)+" "+mask(extracted)
            +" "+(fallen>=0&&fallen<=cfg.num("siege")*60?1:0)+" "+paired(repelled,3,3);
    }
}
