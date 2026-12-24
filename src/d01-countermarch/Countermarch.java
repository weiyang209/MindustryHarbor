import java.util.*;
import mindustry.ai.types.CommandAI;
import mindustry.content.UnitTypes;
import mindustry.gen.*;
import static mindustry.Vars.*;

// Mission-only public orders. Native units handle navigation, aim, damage and casualties.
final class Countermarch {
    final Arena a;
    final Level c;
    final Building[] sites=new Building[3];
    final int[] gates={-1,-1,-1},intel, votes=new int[6],lost={-1,-1};
    final int[][] paths;
    final Set<Integer> mainTargets=new HashSet<>();
    final List<Set<Integer>> veterans=List.of(new TreeSet<>(),new TreeSet<>());
    final List<Set<Integer>> fresh=List.of(new TreeSet<>(),new TreeSet<>());
    Countermarch(Arena x) {
        a=x;c=a.cfg;
        paths=c.rows("gates");intel=c.rows("intel")[0];
    }
    int primary(int i){return i==2?2:(c.num("first")+i)%2;}
    String name(int site){return new String[]{"N","S","HOME"}[site];}
    void attach(){
        for(int i=0;i<2;i++){
            int[] v=c.rows("yards")[i];
            sites[i]=world.build(v[0]+3,v[1]);
            Arena.check(sites[i]!=null && sites[i].team==a.ally,"missing original site");
        }
        sites[2]=a.ally.core();
    }
    void recordLoss(int i){
        if(lost[i]<0){
            lost[i]=a.time();
            System.err.println("SITE "+a.time()+" "+i);
        }
    }
    void destroyed(Building b){
        for(int i=0;i<2;i++)if(sites[i]==b)recordLoss(i);
    }
    int hp(int i){
        return lost[i]<0?(int)Math.ceil(sites[i].health):0;
    }
    int count(int site,int lane){
        int x=paths[site][2*lane],y=paths[site][2*lane+1],n=0;
        for(Unit u:Groups.unit)if(u.isValid() && u.team==a.ally && u.isCommandable() &&
                a.g.callsigns.containsKey(u.id) && Math.abs(u.tileX()-x)+Math.abs(u.tileY()-y)<=24)n++;
        return n;
    }
    void afterTick(){
        if(!a.active)return;
        for(int i=0;i<2;i++)if(lost[i]<0 && (!sites[i].isValid() || sites[i].team!=a.ally ||
            world.build(sites[i].tileX(),sites[i].tileY())!=sites[i]))recordLoss(i);
        for(int r=0;r<3;r++)if(a.time()==intel[r]*60){
            for(int i=(r==2?2:0);i<(r==2?3:2);i++){
                int l=count(i,0),h=count(i,1);
                votes[2*i]=l;votes[2*i+1]=h;
                gates[i]=l<=h?0:1;
                System.err.printf("LOCK %d %d %d %d %d %d %d%n",a.time(),r,i,l,h,gates[i],primary(r));
            }
        }
    }
    void spawn(int wave,int site,int tanks,int mechs,boolean priority){
        int offset=2*gates[site]; int[] pos=paths[site];
        Building goal=site==2||lost[site]<0?sites[site]:a.g.home;
        for(int j=0;j<tanks+mechs;j++){
            var t=a.deployment(pos[offset]+j%4*3,pos[offset+1]+j/4*3);
            var u=(j<tanks?UnitTypes.locus:UnitTypes.merui).spawn(a.foe,t.x*8f,t.y*8f);
            var ai=new CommandAI();u.controller(ai);ai.commandTarget(goal);
            a.attackers.put(u.id,wave);
            if(priority)mainTargets.add(u.id);
            System.err.printf("SPAWN %d %d %d %d %d %d %d%n",a.time(),wave,site,u.id,priority?1:0,t.x,t.y);
        }
    }
    void beforeTick(){
        while(a.waves<3 && a.time()>=c.raids[a.waves][0]*60){
            int r=a.waves++,s=primary(r);int[] v=c.raids[r];
            spawn(r,s,v[3],v[4],r<2);
            if(r<2)spawn(r,1-s,v[5],v[6],false);
        }
    }
    boolean inTime(int r){return r==2 || a.time()<=(c.raids[r][0]+48)*60;}
    void remove(Unit u){
        Integer r=a.attackers.remove(u.id);
        mainTargets.remove(u.id);
        if(r!=null){
            if(inTime(r))a.kills[r]++;
            System.err.printf("KILL %d %d %d%n",a.time(),r,u.id);
        }
    }
    void damage(Unit victim,Bullet b){
        if(!a.active || b==null || b.damage<=0 || !mainTargets.contains(victim.id) ||
           !(b.owner instanceof Unit shooter) || !shooter.isValid() || shooter.team!=a.ally || victim.team!=a.foe)return;
        Integer r=a.attackers.get(victim.id);
        if(r==null || r>1 || !inTime(r) || lost[primary(r)]>=0)return;
        Building depot=sites[primary(r)];
        int x=depot.tileX()-shooter.tileX(),y=depot.tileY()-shooter.tileY();
        if(x*x+y*y>48*48)return;
        int id=a.g.callsigns.getOrDefault(shooter.id,-1);
        boolean vet=a.escort.contains(id) && a.recent.containsKey(id);
        if(!vet && !a.recruits.contains(id))return;
        Set<Integer> credited=(vet?veterans:fresh).get(r);
        if(credited.add(id))System.err.printf("RELAY %d %d %d %d %s %s%n",a.time(),r,id,victim.id,Stronghold.at(shooter),Stronghold.at(victim));
    }
    int mask(int r){int m=0;for(int id:veterans.get(r))m|=1<<(id-1);return m;}
    String report(){
        var b=new StringBuilder("refabs N="+hp(0)+" S="+hp(1));
        for(int r=0;r<3;r++)if(a.time()>=intel[r]*60 && (r==2 || a.time()<intel[r+1]*60)){
            b.append(" alert=").append(r+1).append(" main=").append(name(primary(r)));
            for(int i=r==2?2:0;i<(r==2?3:2);i++){
                int k=gates[i]*2;
                b.append(" ").append(name(i)).append("@").append(paths[i][k]).append(",").append(paths[i][k+1])
                 .append(" counts=").append(votes[2*i]).append(",").append(votes[2*i+1]);
            }
        }
        return b+"\nrelief1 veterans="+veterans.get(0)+" new="+fresh.get(0)+" relief2 veterans="+veterans.get(1)+
            " new="+fresh.get(1)+" both_veterans="+Integer.bitCount(mask(0)&mask(1))+"\n";
    }
    String state(){
        return " "+hp(0)+" "+hp(1)+" "+mask(0)+" "+mask(1)+" "+fresh.get(0).size()+" "+fresh.get(1).size()+
            " "+gates[0]+" "+gates[1]+" "+gates[2];
    }
}
