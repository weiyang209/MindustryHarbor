import arc.*;
import arc.backend.headless.HeadlessApplication;
import arc.math.Mathf;
import arc.mock.MockGraphics;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.SectorPresets;
import mindustry.core.*;
import mindustry.game.MapObjectives.DestroyBlocksObjective;
import mindustry.game.Team;
import mindustry.gen.*;
import mindustry.net.*;
import mindustry.ui.Fonts;
import java.util.*;
import static mindustry.Vars.*;

/** Designer-only probe. No player input, custom spawns, unlocks or rule changes. */
public class SectorScan implements ApplicationListener {
    static String field;
    public static void main(String[] args) {
        field=args[0];
        platform = new Platform(){};
        net = new Net(platform.getNet());
        new HeadlessApplication(new SectorScan());
    }
    @Override public void init(){
        try {
            Core.graphics=new MockGraphics(){public float getDeltaTime(){return 1f/60f;}};
            Core.settings=new Settings(){
                @Override public synchronized void loadValues(){}
                @Override public synchronized void saveValues(){}
            };
            Core.settings.setDataDirectory(Core.files.local("config"));
            headless=true; loadLocales=false;
            Vars.loadSettings(); Vars.init(); UI.loadColors(); Fonts.loadContentIconsHeadless();
            content.createBaseContent(); content.init(); bases.load();
            logic=new Logic(); netServer=new NetServer(); logic.reset();
            Time.setDeltaProvider(()->1f); Mathf.rand.setSeed(20261223L);

            var preset=content.sectors().find(obj->obj.name.equals(field));
            world.loadSector(preset.sector);
            var r=state.rules;
            System.out.println("MAP "+field+" "+world.width()+" "+world.height()+" "+r.limitMapArea+" "+r.limitX+" "+r.limitY+" "+r.limitWidth+" "+r.limitHeight);
            for(var t:world.tiles) if(t.build!=null && t.build.tile==t){
                System.out.println("B "+t.x+" "+t.y+" "+t.block().name+" "+t.build.team.name+" "+t.block().size);
            }
            for(int y=0;y<world.height();y++){
                var line=new StringBuilder("G ");
                for(int x=0;x<world.width();x++){
                    var t=world.tile(x,y);
                    line.append(t.build!=null?'b':t.solid()?'#':t.floor().isLiquid?'~':t.floor().hasSurface()?'.':'_');
                }
                System.out.println(line);
            }
            System.exit(0);
        }catch(Throwable e){e.printStackTrace();System.exit(1);}
    }
}
