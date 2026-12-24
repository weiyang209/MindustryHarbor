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
    final int[] kills=new int[cfg.raids.length],counts=new int[3],down={-1,-1,-1,-1,-1},net=new int[5];
    final Building[] sites=new Building[5];
    final Set<Integer> produced=new TreeSet<>(),fired=new TreeSet<>(),air=new TreeSet<>();
    int minimum=10000;
    final int[] cutoff=cfg.rows("cutoff")[0];
    final int[] land={0,0,0}, strike={0,0,0}, delivered={0,0,0};
    final Map<Integer,Integer> generation=new HashMap<>();
    int phase(){return time()<=256*60?0:time()<=464*60?1:2;}
    int stage(int site){return site<2?0:site==2?1:2;}
    void convoy(int index,int n){
        g.home.items.add(Items.tungsten,n);
        delivered[index]=n;
    }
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
    void yard(int[] v){
        int x=v[0],y=v[1],k=v[2];
        for(int j=0;j<2;j++){
            boolean raw=j==0;
            int a=x+3*j;
            var factory=put(a,y,(raw?List.of(tankFabricator,mechFabricator,shipFabricator):
                List.of(tankRefabricator,mechRefabricator,shipRefabricator)).get(k),0);
            for(var con:factory.block.consumers)if(con instanceof mindustry.world.consumers.ConsumeItems items)
                System.err.println("RECIPE "+factory.block.name+" "+Arrays.toString(items.items));
            var box=put(a,y+5,reinforcedVault,0);
            box.items.add(Items.silicon,600);
            var secondary=Items.beryllium;
            if(raw) {
                 var unit=((mindustry.world.blocks.units.UnitFactory)factory.block).plans.first();
                 System.err.println("BASIC "+unit.unit+" "+Arrays.toString(unit.requirements));
                 for(var recipe:unit.requirements)if(recipe.item!=Items.silicon)secondary=recipe.item;
                 box.items.add(secondary,600);
            }
            for(int offset=-1;offset<=(raw?0:-1);offset++){
                put(a+offset,y+3,ductUnloader,3).configured(null,offset==-1?Items.silicon:secondary);
                put(a+offset,y+2,duct,3);
            }
            put(a-1,y-2,powerSource,0);
        }
        put(x+3,y-4,liquidSource,0).configured(null,Liquids.hydrogen);
        put(x+3,y-3,reinforcedConduit,1);
        put(x+3,y-2,reinforcedConduit,1);
    }

    void generate(){
        world.loadSector(SectorPresets.peaks.sector);
        check(world.width()==310 && world.height()==390,"Peaks dimensions");
        var r=state.rules=new Rules();
        r.planet=Planets.erekir;r.env=Planets.erekir.defaultEnv;
        r.defaultTeam=ally;r.waveTeam=foe;r.fog=true;r.staticFog=true;
        r.canGameOver=false;r.waves=false;r.waveTimer=false;r.attackMode=true;
        r.deconstructRefundMultiplier=0f;r.infiniteResources=false;r.coreCapture=false;r.enemyCoreBuildRadius=18*8f;
        r.unitCapVariable=false;r.unitCap=36;r.onlyDepositCore=false;
        var off=new ArrayList<Tile>();
        for(var t:world.tiles)if(t.build!=null&&t.build.tile==t){
            if(t.team()==ally && t.block()==coreBastion)continue;
            off.add(t);
        }
        for(var tile:off)tile.remove();
        for(var v:cfg.rows("yards"))yard(v);
        for(int i=0;i<2;i++)sites[i]=place(cfg.targets[i][0],cfg.targets[i][1],coreBastion,foe,0);
        ally.core().items.clear();
        ally.core().items.add(Items.tungsten,cfg.num("stock"));
    }
    void open(){
        check(g.army.isEmpty() && g.home.health==4500,"handoff");
        for(int i=0;i<2;i++)check(sites[i].isValid()&&sites[i].health==4500,"enemy core");
        for(var v:cfg.raids)for(int j=0;j<v[4]+v[5];j++){
            var tile=world.tile(v[2]+j%4*3,v[3]+j/4*3);
            check(!tile.solid()&&!tile.floor().isLiquid&&tile.floor().hasSurface(),"invalid spawn");
        }
        active=true;
    }
    void beforeTick(){
        if(time()==256*60)convoy(1, cfg.num("second")+((down[1]>0&&down[1]<=240*60&&down[0]>0&&down[0]<=240*60)?10:0));
        if(time()==464*60)convoy(2, cfg.num("third")+((down[2]>0&&down[2]<=424*60)?10:0));
        for(int i=2;i<5;i++)if(time()==cfg.targets[i][3]*60){
            int x=cfg.targets[i][0],y=cfg.targets[i][1];
            if(world.build(x,y)==null)sites[i]=place(x,y,coreBastion,foe,0);
        }
        for(int n=0;n<cfg.raids.length;n++){
            var v=cfg.raids[n];
            if(time()!=60*v[1])continue;
            if(n==8){
                int count=cfg.reserves(down,time());
                for(int j=0;j<count;j++){
                    var t=world.tile(231+j%4*3,98+j/4*3);
                    check(!t.solid()&&!t.floor().isLiquid&&t.floor().hasSurface(),"invalid east reserve");
                    var u=UnitTypes.locus.spawn(foe,t.x*8f,t.y*8f);
                    var ai=new CommandAI();u.controller(ai);ai.commandTarget(g.home);
                    hostile.put(u.id,n);
                    System.err.println("SPAWN "+time()+" "+n+" "+u.id+" "+Stronghold.at(u));
                }
            }
            for(int j=0;j<v[4]+v[5];j++){
                var t=world.tile(v[2]+j%4*3,v[3]+j/4*3);
                var u=(j<v[4]?UnitTypes.locus:UnitTypes.merui).spawn(foe,t.x*8f,t.y*8f);
                var ai=new CommandAI();u.controller(ai);ai.commandTarget(g.home);
                hostile.put(u.id,n);
                System.err.println("SPAWN "+time()+" "+n+" "+u.id+" "+Stronghold.at(u));
            }
        }
    }
    void destroyed(Building b){
        for(int i=0;i<5;i++)if(active&&b==sites[i]&&down[i]<0){
            down[i]=time();
            System.err.println("DOWN "+time()+" "+i);
        }
    }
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
        int phase=generation.get(u.id);
        if(u.type!=UnitTypes.avert && time()<=60*cutoff[phase] && fired.add(id)){
            land[phase]++;
            System.err.println("HIT "+time()+" "+id+" "+w);
        }
    }
    void hit(Building b,Bullet bullet){
        if(!active||b==null||bullet==null||bullet.team!=ally||bullet.damage<=0)return;
        if(!(bullet.owner instanceof Unit u)||!u.isValid()||u.team!=ally||u.type!=UnitTypes.avert||!produced.contains(u.id))return;
        int id=g.callsigns.get(u.id),p=generation.get(u.id);
        for(int i=0;i<5;i++)if(b==sites[i]&&p==stage(i)&&time()<=cfg.targets[i][2]*60&&air.add(id)){
            strike[p]++;
            System.err.println("AIR "+time()+" "+id+" "+i);
        }
    }
    int integrity(){return g.lost?0:Math.max(1,(int)Math.floor(g.home.health*10000.0/4500));}
    int live(){
        int n=0;
        for(var u:Groups.unit)if(u.team==ally&&u.isValid()&&produced.contains(u.id))n++;
        return n;
    }
    void afterTick(){
        if(!active)return;
        minimum=Math.min(minimum,integrity());
        for(var u:Groups.unit)if(u.team==ally&&u.isValid()&&(u.type==UnitTypes.locus||u.type==UnitTypes.cleroi||u.type==UnitTypes.avert)&&produced.add(u.id)){
            int k=u.type==UnitTypes.locus?0:u.type==UnitTypes.cleroi?1:2;
            counts[k]++;generation.put(u.id,phase());
            System.err.println("SITE "+time()+" "+k+" "+g.callsigns.get(u.id)+" "+Stronghold.at(u));
        }
        for(int i=0;i<5;i++)if(sites[i]!=null&&time()<=cfg.targets[i][2]*60)
            net[i]=4500-(down[i]>0?0:(int)Math.ceil(sites[i].health));
    }
    boolean guardEligible(){return true;}
    String report(){
        StringBuilder s=new StringBuilder("command minimum_bp="+minimum+" live="+live()+" issued_locus_cleroi_avert="+Arrays.toString(counts)+" ground_hits="+fired+" air_hits="+air+" down_ticks="+Arrays.toString(down)+"\n");
        s.append("convoy_256_464=").append(delivered[1]).append(",").append(delivered[2])
         .append(" land_by_shift=").append(Arrays.toString(land)).append(" air_by_shift=").append(Arrays.toString(strike)).append("\n");
        s.append("raid9_extra_locus_confirmed=").append(cfg.reserves(down,time())).append(" gate=231,98 spawn_s=687 until_s=720\n");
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
        String s=g.batches+" "+g.elapsed+" "+g.watch+" "+integrity()+" "+minimum+" "+live()+" "+g.casualties+
            " "+counts[0]+" "+counts[1]+" "+counts[2];
        var sb=new StringBuilder(s);
        for(int[] row:List.of(down,net,land,strike,kills))
            for(int n:row)sb.append(" ").append(n);
        return sb+" "+g.home.items.get(Items.tungsten)+" "+delivered[1]+" "+delivered[2];
    }
}
