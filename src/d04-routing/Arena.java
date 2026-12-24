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
    final int[] kills=new int[cfg.raids.length],counts=new int[2],first={-1,-1},early=new int[2],mid=new int[2];
    final Set<Integer> produced=new TreeSet<>(),fired=new TreeSet<>(),dual=new TreeSet<>();
    final Map<Integer,Integer> phases=new HashMap<>();
    int minimum=10000;
    boolean active;
    Arena(Stronghold game){g=game;}
    static void check(boolean ok,String msg){Stronghold.check(ok,msg);}
    int time(){return g.elapsed+g.watch;}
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
            // One live feed, two damaged spurs, one spur duplicates the live feed.
            boolean siliconLive=(mask&(1<<j))!=0;
            for(int k=-1;k<=1;k++){
                var feed=(k==0?siliconLive:k<0)?Items.silicon:item;
                put(a+k,y+3,ductUnloader,3).configured(null,feed);
            }
            put(a,y+2,duct,3);
            put(a-1,y-2,powerSource,0);
        }
        put(x+3,y-4,liquidSource,0).configured(null,Liquids.hydrogen);
        put(x+3,y-3,reinforcedConduit,1);
        if((mask&16)==0)put(x+3,y-2,reinforcedConduit,1);
    }

    void generate(){
        world.loadSector(SectorPresets.peaks.sector);
        check(world.width()==310 && world.height()==390,"Peaks dimensions");
        var r=state.rules=new Rules();
        r.planet=Planets.erekir;r.env=Planets.erekir.defaultEnv;
        r.defaultTeam=ally;r.waveTeam=foe;r.fog=true;r.staticFog=true;
        r.canGameOver=false;r.waves=false;r.waveTimer=false;r.attackMode=true;
        r.deconstructRefundMultiplier=0f;r.infiniteResources=false;r.coreCapture=false;r.enemyCoreBuildRadius=18*8f;
        r.unitCapVariable=false;r.unitCap=36;r.onlyDepositCore=true;
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t){
            if(t.team()==ally && t.block()==coreBastion)continue;
            off.add(t);
        }
        for(var tile:off)tile.remove();
        for(var v:cfg.rows("yards"))yard(v);
        ally.core().items.clear();
        for(var item:List.of(Items.silicon,Items.graphite,Items.beryllium,Items.tungsten,Items.oxide))
            ally.core().items.add(item,cfg.num("stock"));
    }
    void open(){
        check(g.army.isEmpty() && g.home.health==4500,"handoff");
        for(var v:cfg.raids)for(int j=0;j<v[4]+v[5];j++){
            var tile=world.tile(v[2]+j%4*3,v[3]+j/4*3);
            check(!tile.solid()&&!tile.floor().isLiquid&&tile.floor().hasSurface(),"invalid spawn");
        }
        active=true;
    }
    void beforeTick(){
        for(int n=0;n<cfg.raids.length;n++){
            var v=cfg.raids[n];
            if(time()!=60*v[1])continue;
            for(int j=0;j<v[4]+v[5];j++){
                var t=world.tile(v[2]+j%4*3,v[3]+j/4*3);
                var u=(j<v[4]?UnitTypes.locus:UnitTypes.merui).spawn(foe,t.x*8f,t.y*8f);
                var ai=new CommandAI();u.controller(ai);ai.commandTarget(g.home);
                hostile.put(u.id,n);
                System.err.println("SPAWN "+time()+" "+n+" "+u.id+" "+Stronghold.at(u));
            }
        }
    }
    void destroyed(Building b){}
    void destroyed(Unit u){
        Integer r=hostile.remove(u.id);
        if(r!=null && time()<=cfg.raids[r][6]*60){
            kills[r]++;System.err.println("KILL "+time()+" "+r+" "+u.id);
        }
        if(active&&g.callsigns.containsKey(u.id))System.err.println("LOSS "+time()+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
    }
    void damage(Unit victim,Bullet b){
        Integer w=hostile.get(victim.id);
        if(!active||w==null||time()>60*cfg.raids[w][6]||b==null||b.damage<=0||b.team!=ally||
            !(b.owner instanceof Unit u)||!u.isValid()||u.team!=ally||!produced.contains(u.id))return;
        int id=g.callsigns.get(u.id);
        boolean west=cfg.raids[w][2]<cfg.home[0];
        int side=west?(u.tileX()<=cfg.num("west")?1:0):(u.tileX()>=cfg.num("east")?2:0);
        int previous=phases.getOrDefault(id,0);
        int mask=previous|side;
        if(mask!=previous)System.err.println("POST "+time()+" "+id+" "+w+" "+u.tileX());
        phases.put(id,mask);
        if(fired.add(id))System.err.println("HIT "+time()+" "+id+" "+w);
        if(mask==3&&dual.add(id))System.err.println("RELAY "+time()+" "+id+" "+w);
    }
    void hit(Building b,Bullet bullet){}
    int integrity(){return g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/4500));}
    int live(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally&&u.isValid()&&produced.contains(u.id))n++;
        return n;
    }
    void afterTick(){
        if(!active)return;
        minimum=Math.min(minimum,integrity());
        for(var u:Groups.unit)if(u.team==ally&&u.isValid()&&(u.type==UnitTypes.locus||u.type==UnitTypes.cleroi)&&produced.add(u.id)){
            int k=u.type==UnitTypes.locus?0:1;
            counts[k]++;
            if(first[k]<0)first[k]=time();
            if(time()<=cfg.num("early")*60)early[k]++;
            if(time()<=cfg.num("mid")*60)mid[k]++;
            System.err.println("SITE "+time()+" "+k+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
        }
    }
    boolean guardEligible(){return true;}
    Set<Integer> lineHits(int bit){
        var result=new TreeSet<Integer>();
        phases.forEach((id,mask)->{ if((mask&bit)!=0)result.add(id); });
        return result;
    }
    String report(){
        StringBuilder s=new StringBuilder("command minimum_bp="+minimum+" live="+live()+" issued_locus_cleroi="+Arrays.toString(counts)+" first_ticks="+Arrays.toString(first)+" early="+Arrays.toString(early)+" mid="+Arrays.toString(mid)+" fired="+fired+" west_hits="+lineHits(1)+" east_hits="+lineHits(2)+" both_sides="+dual+"\n");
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
        return g.batches+" "+g.elapsed+" "+g.watch+" "+integrity()+" "+minimum+" "+live()+" "+g.casualties+
            " "+counts[0]+" "+counts[1]+" "+early[0]+" "+early[1]+" "+mid[0]+" "+mid[1]+" "+fired.size()+" "+dual.size()+
            " "+kills[0]+" "+kills[1]+" "+kills[2]+" "+kills[3];
    }
}
