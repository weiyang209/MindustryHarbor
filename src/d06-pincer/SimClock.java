import arc.struct.Bits;
import java.util.concurrent.*;
import mindustry.game.FogControl;
import static mindustry.Vars.*;

/** Serialize the existing 60/30 Hz workers against game ticks, independent of API latency. */
public final class SimClock {
    private final Semaphore go=new Semaphore(0),done=new Semaphore(0);
    private static final ConcurrentHashMap<Thread,SimClock> clocks=new ConcurrentHashMap<>();
    private static final Bits seen=new Bits();
    private static volatile long tick;
    private static long nextSeed=202612230000L;
    public static synchronized long seed(){return nextSeed++;}
    private static final java.lang.reflect.Method staticFog=method("updateStatic"),dynamicFog=method("updateDynamic",Bits.class);
    private static java.lang.reflect.Method method(String name,Class<?>...args){
        try {var m=FogControl.class.getDeclaredMethod(name,args);m.setAccessible(true);return m;}
        catch(Exception e){throw new IllegalStateException(e);}
    }
    public static long millis(){return 1000000+tick*1000/60;}
    public static long nanos(){return millis()*1000000;}
    public static long timeSinceMillis(long from){return millis()-from;}
    public static long timeSinceNanos(long from){return nanos()-from;}
    public static void start(Thread worker){
        clocks.put(worker,new SimClock());
        worker.start();
    }
    public static void enter() throws InterruptedException {
        clocks.get(Thread.currentThread()).go.acquire();
    }
    public static void yieldCycle(long delay) throws InterruptedException {
        SimClock c=clocks.get(Thread.currentThread());
        c.done.release();
        c.go.acquire();
    }
    public static void advance() throws Exception {
        tick++;
        for(var e:clocks.entrySet().stream().sorted(java.util.Comparator.comparing(x->x.getKey().getName())).toList()){
            var worker=e.getKey();
            if(!worker.isAlive()){clocks.remove(worker);continue;}
            if(worker.getName().toLowerCase(java.util.Locale.ROOT).contains("control") && tick%2!=0)continue;
            var c=e.getValue();
            c.go.release();
            if(!c.done.tryAcquire(12,TimeUnit.SECONDS))throw new IllegalStateException("worker stalled: "+worker);
        }
        staticFog.invoke(fogControl);
        dynamicFog.invoke(fogControl,seen);
    }
}
