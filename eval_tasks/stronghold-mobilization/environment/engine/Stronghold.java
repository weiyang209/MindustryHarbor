import arc.*;
import arc.backend.headless.HeadlessApplication;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.math.geom.Point2;
import arc.mock.MockGraphics;
import arc.util.Time;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.content.*;
import mindustry.core.*;
import mindustry.entities.units.BuildPlan;
import mindustry.game.*;
import mindustry.game.MapObjectives.DestroyBlocksObjective;
import mindustry.gen.*;
import mindustry.io.*;
import mindustry.net.Net;
import mindustry.type.*;
import mindustry.ui.Fonts;
import mindustry.world.*;
import mindustry.world.blocks.defense.turrets.BaseTurret;
import mindustry.world.blocks.storage.CoreBlock;
import mindustry.world.blocks.units.UnitFactory.UnitFactoryBuild;
import mindustry.world.blocks.units.Reconstructor.ReconstructorBuild;
import mindustry.world.meta.Attribute;
import java.util.*;
import java.nio.file.Path;
import static mindustry.Vars.*;
import static mindustry.content.Blocks.*;

public final class Stronghold implements ApplicationListener {
    static class GameApp extends HeadlessApplication {
        GameApp(){super(new Stronghold());}
        void pump(){runnables.run();}
    }
    static String[] args;
    static final int BATCH=480,MAX=75,GUARD=3600;
    final Team ours=Team.sharded;
    List<Block> catalog;
    Player pilot;
    Vec2 flight;
    final Mobilization mob=new Mobilization(this);
    Building home;
    final Building[] target=new Building[2];
    final float[] hp=new float[2];
    final boolean[] fallen=new boolean[2];
    final int[] killTick={-1,-1};
    // The Malis AI can rebuild a core on the original footprint.
    Building enemyAt(int i){
        var p=mission.positions[i];
        var b=world.build(p.x,p.y);
        return b!=null && b.team==state.rules.waveTeam && b.block==coreBastion?b:null;
    }
    DestroyBlocksObjective mission;
    boolean lost,done,guarded;
    int elapsed,batches,watch,casualties;
    final TreeMap<Integer,Unit> army=new TreeMap<>();
    // Encounter order within a team, not the global counter shared with projectiles and debris.
    final HashMap<Integer,Integer> callsigns=new HashMap<>();
    int nextCallsign=1;
    final TreeMap<Integer,Building> factories=new TreeMap<>(), depots=new TreeMap<>();
    final TreeMap<Integer,String> lastSeen=new TreeMap<>();
    final TreeMap<Integer,Integer> lastTime=new TreeMap<>();
    final TreeSet<Integer> visibleEnemy=new TreeSet<>();
    final StringBuilder audit=new StringBuilder();
    public static void main(String[] a){
        Locale.setDefault(Locale.ROOT);
        args=a;platform=new Platform(){};net=new Net(platform.getNet());
        new GameApp();
    }
    static void check(boolean ok,String reason){if(!ok)throw new IllegalStateException(reason);}
    @Override public void init(){
        try{
            Core.graphics=new MockGraphics(){public float getDeltaTime(){return 1f/60f;}};
            Core.settings=new Settings(){
                @Override public synchronized void loadValues(){}
                @Override public synchronized void saveValues(){}
            };
            Core.settings.setDataDirectory(Core.files.local("config"));
            headless=true;loadLocales=false;
            Vars.loadSettings();Vars.init();UI.loadColors();Fonts.loadContentIconsHeadless();
            content.createBaseContent();content.init();bases.load();
            logic=new Logic();netServer=new NetServer();logic.reset();
            Time.setDeltaProvider(()->1f);Mathf.rand.setSeed(20261223L);
            catalog=List.of(duct,ductRouter,underflowDuct,overflowDuct,ductBridge,ductUnloader,reinforcedContainer,
                reinforcedPayloadConveyor,reinforcedConduit,reinforcedLiquidRouter,reinforcedBridgeConduit,beamNode,
                turbineCondenser,ventCondenser,electrolyzer,plasmaBore,impactDrill,cliffCrusher,siliconArcFurnace,
                mechFabricator,tankFabricator,shipFabricator,mechRefabricator,tankRefabricator,shipRefabricator,
                berylliumWall,berylliumWallLarge,tungstenWall,breach,sublimate,radar);
            for(var unit:List.of(UnitTypes.stell,UnitTypes.merui,UnitTypes.elude,UnitTypes.avert,UnitTypes.locus,UnitTypes.cleroi))unit.quietUnlock();
            for(Block b:catalog)b.quietUnlock();
            for(Item m:List.of(Items.silicon,Items.beryllium,Items.tungsten,Items.graphite,Items.oxide,Items.sand))m.quietUnlock();
            var sector=SectorPresets.stronghold.sector;
            sector.info=JsonIO.read(SectorInfo.class,Core.files.absolute(args[1]+".json").readString());
            SaveIO.load(Core.files.absolute(args[1]+".msav"));
            state.set(GameState.State.playing);
            var r=state.rules;
            check(state.isCampaign() && r.sector==sector && r.fog && r.staticFog && r.limitMapArea
                && world.width()==586 && world.height()==586 && r.limitX==284 && r.limitY==268
                && r.limitWidth==299 && r.limitHeight==306 && r.objectiveFlags.contains("units1")
                && !r.objectiveFlags.contains("expandMap") && !r.infiniteResources && r.onlyDepositCore,"bad sector");
            home=ours.core();
            check(home!=null && home.items.total()>0 && home.tileX()==382 && home.tileY()==514,"bad inventory");
            for(Item m:content.items())check(home.items.get(m)==sector.info.items.get(m),"inventory mismatch "+m);
            for(var o:r.objectives)if(o instanceof DestroyBlocksObjective d && d.qualified() && !d.isCompleted())mission=d;
            check(mission!=null && mission.positions.length==2,"no native objective");
            for(int i=0;i<2;i++){
                var p=mission.positions[i];var b=world.build(p.x,p.y);
                check(b!=null && b.block==coreBastion && b.team==r.waveTeam && b.health==b.maxHealth,"bad target");
                target[i]=b;hp[i]=b.health;
            }
            check(target[0]!=target[1],"duplicate target");
            pilot=Player.create();pilot.team(ours);pilot.set(home);
            for(var u:Groups.unit)if(u.team==ours && u.type==UnitTypes.incite)pilot.unit(u);
            if(pilot.dead())CoreBlock.playerSpawn(home.tile,pilot);
            pilot.add();
            Events.on(EventType.BlockDestroyEvent.class,e->{
                if(e.tile.build==home)lost=true;
                for(int j=0;j<2;j++)if(!fallen[j] && e.tile.build==target[j]){
                    fallen[j]=true;killTick[j]=elapsed;
                }
            });
            Events.on(EventType.UnitDestroyEvent.class,e->{mob.destroyed(e.unit);if(e.unit.team==ours && !e.unit.spawnedByCore)casualties++;});
            for(int i=0;i<120;i++)tick();
            check(!lost && !fallen[0] && !fallen[1] && fogControl.isVisibleTile(ours,382,514),"unstable opening");
            refresh();record();
            new Transport(this).run(args[0],Path.of(args[2]));
            System.exit(0);
        }catch(Throwable e){e.printStackTrace();System.exit(2);}
    }
    void tick() throws Exception {
        ((GameApp)Core.app).pump();
        if(pilot.dead())flight=null;
        else if(flight!=null){
            Unit builder=pilot.unit();
            Vec2 delta=flight.cpy().sub(builder);
            if(delta.len2()<4f && builder.vel.len2()<.1f)flight=null;
            builder.moveAt(delta.scl(.15f).limit(builder.speed()));
            // The headless Player is a remote client. Publish one physics step as
            // its network interpolation sample, otherwise it snaps to the saved spawn.
            builder.move(builder.vel.x*Time.delta,builder.vel.y*Time.delta);
            builder.snapInterpolation();
        }
        if(elapsed>0)mob.beforeTick();
        Time.updateGlobal();
        SimClock.advance();
        asyncCore.begin();logic.update();asyncCore.end();
        if(!home.isValid() || home.team!=ours)lost=true;
        for(var u:Groups.unit)if(u.team==ours && u.isValid() && u.isCommandable() && !callsigns.containsKey(u.id))
            {callsigns.put(u.id,nextCallsign++);mob.newFriendly(u);}
        if(elapsed>0)mob.afterTick();
        for(int i=0;i<2;i++){
            var b=enemyAt(i);
            if(b!=null && b!=target[i]){
                check(fallen[i],"unexplained core replacement");
                target[i]=b;
                fallen[i]=false;
            }
        }
    }
    void advance() throws Exception {
        if(done)return;
        batches++;
        for(int i=0;i<BATCH;i++){
            elapsed++;
            tick();
            if(lost) {done=true;break;}
            if(fallen[0] && fallen[1] && mission.isCompleted() && (mob.ready() || elapsed>=BATCH*MAX)){
                while(watch<GUARD && !lost){
                    watch++;tick();
                    if(watch%600==0)record();
                }
                check(mission.isCompleted(),"destroy events inconsistent with campaign");
                guarded=!lost && watch==GUARD && count()==2;done=true;break;
            }
            
        }
        if(batches==MAX)done=true;
        refresh();record();
    }
    String result(){
        check(done,"incomplete");
        double reward=new Grading(audit.toString(),lost).reward(guarded&&mob.ready());
        for(int j=0;j<2;j++){
            check(fallen[j] || (target[j].isValid() && target[j].team==state.rules.waveTeam),"missing destroy event");
        }
        return String.format("END batches=%d attack_ticks=%d guard_ticks=%d objectives=%d lost=%b success=%b reward=%.6f%n",
            batches,elapsed,watch,count(),lost,guarded&&mob.ready(),reward);
    }
    int count(){return (fallen[0]?1:0)+(fallen[1]?1:0);}
    // This digest is for the independent replay only. No hidden values go to the client.
    void record(){
        long h=1;
        for(Unit u:Groups.unit){
            h=h*31+callsigns.getOrDefault(u.id,0);h=h*31+u.team.id;h=h*31+u.type.id;
            h=h*31+Float.floatToIntBits(u.x);h=h*31+Float.floatToIntBits(u.y);h=h*31+Float.floatToIntBits(u.health);
        }
        for(var b:Groups.build){
            h=h*31+b.pos();h=h*31+b.team.id;h=h*31+b.block.id;h=h*31+Float.floatToIntBits(b.health);
            if(b.items!=null)h=h*31+b.items.total();
        }
        audit.append(String.format("%d %d %d %d %d %d %.2f %.2f %.2f %d %d %016x%s%n",batches,elapsed,watch,killTick[0],killTick[1],
            Groups.unit.size(),home.health,fallen[0]?0:target[0].health,fallen[1]?0:target[1].health,casualties,Groups.build.size(),h,mob.audit()));
    }
    boolean inside(int x,int y){return x>=284 && x<583 && y>=268 && y<574;}
    boolean visible(int x,int y){return inside(x,y) && fogControl.isVisibleTile(ours,x,y);}
    static String at(Building b){return b.tileX()+","+b.tileY();}
    static String at(Unit u){return u.tileX()+","+u.tileY();}
    void refresh(){
        army.clear();factories.clear();depots.clear();visibleEnemy.clear();
        for(Unit u:Groups.unit)if(u.team==ours && u.isValid() && u.isCommandable())army.put(callsigns.get(u.id),u);
        for(var b:ours.data().buildings)if(b.isValid()){
            if(b instanceof UnitFactoryBuild || b instanceof ReconstructorBuild)factories.put(b.pos(),b);
            if(b.block==reinforcedContainer||b.block==reinforcedVault)depots.put(b.pos(),b);
        }
        for(var b:state.rules.waveTeam.data().buildings){
            if(!b.isValid() || b.block.privileged || !visible(b.tileX(),b.tileY()))continue;
            if(b.block instanceof BaseTurret || b.block instanceof CoreBlock || b instanceof UnitFactoryBuild){
                visibleEnemy.add(b.pos());
                String range=b.block instanceof BaseTurret t?" range="+Math.round(t.range/8):"";
                lastSeen.put(b.pos(),b.block.name+"@"+at(b)+" hp="+Math.round(b.health)+range);
                lastTime.put(b.pos(),batches);
            }
        }
        lastSeen.keySet().removeIf(pos->{
            var t=world.tile(pos);
            return visible(t.x,t.y) && !visibleEnemy.contains(pos);
        });
    }
    String look(){
        var sb=new StringBuilder();
        sb.append("step=").append(batches).append("/75 remaining_s=").append((MAX-batches)*8)
          .append(" objectives=").append(count()).append("/2 losses=").append(casualties)
          .append(" home=").append(at(home)).append(" hp=").append(Math.round(home.health)).append(" ").append(home.items)
          .append('\n');
        sb.append(mob.report());
        if(pilot.dead()) sb.append("builder offline\n");
        else {
            var p=pilot.unit();
            sb.append("builder ").append(p.type.name).append('@').append(at(p)).append(" hp=").append(Math.round(p.health))
              .append(" range=").append(p.type.buildRange/8).append(" cargo=").append(p.stack).append('/').append(p.type.itemCapacity)
              .append(" queue=").append(p.plans.size).append(" flying=").append(flight!=null).append('\n');
        }
        for(var f:factories.values()){
            Vec2 rally=f.getCommandPosition();
            float frac=f instanceof UnitFactoryBuild fac ? fac.fraction():((ReconstructorBuild)f).fraction();
            sb.append(f.block.name).append('@').append(at(f)).append(" progress%=").append(Math.round(100*frac))
              .append(" efficiency%=").append(Math.round(100*f.efficiency)).append(" netPower/s=").append(Math.round(60*f.power.graph.getPowerBalance()))
              .append(" materials=").append(f.items);
            if(f instanceof ReconstructorBuild r)sb.append(" h2=").append(Math.round(f.liquids.get(Liquids.hydrogen))).append(" product=").append(r.unit());
            sb.append(" rally=").append(rally==null?"none":Math.round(rally.x/8)+","+Math.round(rally.y/8)).append('\n');
        }
        for(var d:depots.values())sb.append("depot@").append(at(d)).append(" ").append(d.items).append('\n');
        sb.append("friendly id:type@x,y/hp");
        for(var u:army.values())sb.append(' ').append(callsigns.get(u.id)).append(':').append(u.type.name).append('@').append(at(u)).append('/').append(Math.round(u.health));
        sb.append("\nvisible");
        for(var pos:visibleEnemy)sb.append(' ').append(lastSeen.get(pos));
        for(var u:Groups.unit)if(u.team==state.rules.waveTeam && visible(u.tileX(),u.tileY()) && !u.inFogTo(ours))
            sb.append(' ').append(u.type.name).append('@').append(at(u)).append('/').append(Math.round(u.health));
        sb.append("\nlast_seen");
        for(int pos:lastSeen.keySet())if(!visibleEnemy.contains(pos))sb.append(" step").append(lastTime.get(pos)).append(':').append(lastSeen.get(pos));
        return sb.append('\n').toString();
    }
    String view(int cx,int cy){
        if(!inside(cx,cy))return "outside sector\n";
        StringBuilder sb=new StringBuilder("41x41 upper-left "+(cx-20)+","+(cy+20)+" y decreases down. ? fog # wall ~ liquid . ground U ally E enemy B building * steam W tungsten o other ore\n");
        var buildings=new TreeMap<Integer,String>();
        var marks=new HashMap<Integer,Character>();
        for(Unit u:Groups.unit)if(u.team==ours || visible(u.tileX(),u.tileY()) && !u.inFogTo(ours))
            marks.put(u.tileOn()==null?-1:u.tileOn().pos(),u.team==ours?'U':'E');
        for(int y=cy+20;y>=cy-20;y--){
            for(int x=cx-20;x<=cx+20;x++){
                if(!visible(x,y)){sb.append('?');continue;}
                Tile t=world.tile(x,y);Building b=t.build;
                char c=t.floor().isLiquid?'~':'.';
                if(b!=null && !b.block.privileged && visible(b.tileX(),b.tileY())){
                    c=b.block==duct?">^<v".charAt(b.rotation):'B';
                    if(b.block!=duct)buildings.put(b.pos(),(b.team==ours?"+":"-")+b.block.name+"@"+at(b)+" hp="+Math.round(b.health));
                }else if(b==null){
                    Item ore=t.drop()!=null?t.drop():t.wallDrop();
                    if(ore!=null)c=ore==Items.tungsten?'W':'o';
                    else if(t.floor().attributes.get(Attribute.steam)>0)c='*';
                    else if(t.solid())c='#';
                }
                sb.append(marks.getOrDefault(t.pos(),c));
            }
            sb.append('\n');
        }
        for(String b:buildings.values())sb.append(b).append('\n');
        return sb.toString();
    }
    static int num(Jval n){
        if(n==null || !n.isNumber() || n.asDouble()!=n.asInt())throw new IllegalArgumentException();
        return n.asInt();
    }
    String order(Jval o,Set<Integer> issued){
        if(o==null || !o.isObject())return "invalid";
        String op=o.getString("op","");
        int x=num(o.get("x")),y=num(o.get("y"));
        if(!inside(x,y))return "outside";
        if(op.equals("fly")){
            if(pilot.dead())return "builder_offline";
            flight=new Vec2(x*8f,y*8f);
            return "builder_dispatched";
        }
        if(op.equals("move") || op.equals("attack")){
            var selected=new TreeSet<Integer>();
            int skipped=0;
            for(var id:o.get("units").asArray()){
                int n=num(id);
                if(!army.containsKey(n) || issued.contains(n)){skipped++;continue;}
                selected.add(n);
            }
            if(selected.isEmpty())return "empty_group";
            Building b=null;
            if(op.equals("attack")){
                if(!visible(x,y))return "unavailable_target";
                b=world.build(x,y);
                if(b==null || b.team!=state.rules.waveTeam || b.block.privileged || !visible(b.tileX(),b.tileY()))return "unavailable_target";
            }
            for(int id:selected){
                var ai=army.get(id).command();
                if(b==null)ai.commandPosition(new Vec2(x*8f,y*8f));else ai.commandTarget(b);
            }
            issued.addAll(selected);
            return "commanded_"+selected.size()+"_skipped_"+skipped;
        }
        if(op.equals("rally")){
            int fx=num(o.get("fx")),fy=num(o.get("fy"));
            if(!inside(fx,fy))return "unavailable_factory";
            var f=factories.get(Point2.pack(fx,fy));
        if(!(f instanceof UnitFactoryBuild a && a.canSetCommand() ||
             f instanceof ReconstructorBuild b && b.canSetCommand()))return "unavailable_factory";
            f.onCommand(new Vec2(x*8f,y*8f));return "rally_set";
        }
        if(!op.equals("build") && !op.equals("remove"))return "unknown_op";
        var u=pilot.unit();
        if(pilot.dead() || u.plans.size>=24 || !u.within(x*8f,y*8f,u.type.buildRange) || !visible(x,y))return "out_of_reach";
        if(op.equals("remove")){
            var b=world.build(x,y);
            if(b==null || b.team!=ours || !catalog.contains(b.block) || !Build.validBreak(ours,x,y))return "not_removable";
            u.addBuild(new BuildPlan(x,y));return "queued";
        }
        String name=o.getString("block","");
        int rot=num(o.get("rot"));
        for(var b:catalog)if(b.name.equals(name)){
            if(rot<0 || rot>3 || !home.items.has(b.requirements) || !Build.validPlace(b,ours,x,y,rot))return "not_buildable";
            u.addBuild(new BuildPlan(x,y,rot,b));return "queued";
        }
        return "unknown_block";
    }
    String process(String line) throws Exception {
        if(done)return result();
        if(line.equals("look"))return look();
        if(line.equals("help"))return """
            game look | view X Y | inspect X Y | step JSON_ARRAY | submit
            x=284..582 y=268..573. 8s per step. Up to 12 orders.
            move/attack: op, units=[ids], x,y (attack a visible enemy building).
            rally: fx,fy=factory; x,y=destination. build: block,x,y,rot=0:E 1:N 2:W 3:S. remove: x,y.
            fly: x,y to pilot your Incite. Construction starts in range of the builder, 24 queued plans.
            Erekir only allows deposits into cores. Supply factories with real logistics.
            stell 850 hp range 19.5, merui 680 hp range 16.75, elude 600 hp range 18.25,
            locus 2100 hp range 19.5, cleroi 1100 hp range 17, avert 1100 hp range 10.75 (tiles).
            """+catalog.stream().map(b->b.name+" size="+b.size+" "+Arrays.toString(b.requirements)).reduce("",(a,b)->a+b+"\n");
        if(line.startsWith("inspect ")){
            var parts=line.split(" ");int x=Integer.parseInt(parts[1]),y=Integer.parseInt(parts[2]);
            if(!visible(x,y))return "unobserved\n";
            var t=world.tile(x,y);var b=t.build;
            String info="floor="+t.floor().name+" drop="+t.drop()+" wallDrop="+t.wallDrop()+" steam="+t.floor().attributes.get(Attribute.steam);
            if(b!=null && !b.block.privileged && visible(b.tileX(),b.tileY())){
                info+=" "+b.block.name+"@"+at(b)+" hp="+Math.round(b.health);
                if(b.team==ours){
                    info+=" rot="+b.rotation+" items="+b.items+" eff="+b.efficiency;
                    if(b.block==ductUnloader)info+=" filter="+b.config();
                    if(b.power!=null)info+=" power/s="+Math.round(60*b.power.graph.getPowerBalance());
                    if(b.liquids!=null)for(var l:content.liquids())if(b.liquids.get(l)>.01f)info+=" "+l.name+"="+b.liquids.get(l);
                }
            }
            return info+"\n";
        }
        if(line.equals("submit")){while(!done)advance();return result();}
        if(line.matches("view [0-9]{1,4} [0-9]{1,4}")){
            var parts=line.split(" ");return view(Integer.parseInt(parts[1]),Integer.parseInt(parts[2]));
        }
        if(!line.startsWith("step [") || !line.endsWith("]"))return "invalid command\n";
        Jval.JsonArray orders;
        try{orders=Jval.read(line.substring(5)).asArray();}catch(RuntimeException e){return "invalid array\n";}
        if(orders.size>12)return "max 12 orders\n";
        var sb=new StringBuilder("orders");
        Set<Integer> used=new HashSet<>();
        for(var o:orders){
            String reply;
            try{reply=order(o,used);}catch(IllegalArgumentException|NullPointerException|IllegalStateException|UnsupportedOperationException|ClassCastException bad){reply="bad_parameters";}
            sb.append(' ').append(reply);
        }
        advance();
        return sb.append('\n').append(done?result():look()).toString();
    }
}
