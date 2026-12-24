import java.nio.file.*;
import java.util.jar.JarFile;
import jdk.internal.org.objectweb.asm.*;

/** Build-time scheduling adapter for the pinned v160.7 server. Never edit the supplier JAR.
 * Redirect worker timing, game clock, default RNG seeds and identity-dependent bucket order.
 * The work (native AI, path search and fog computation) is left in Mindustry.
 */
public class Schedule implements Opcodes {
    public static void main(String[] args) throws Exception {
        try (var jar=new JarFile(args[0])) {
            for(String key:new String[]{"mindustry/ai/ControlPathfinder","mindustry/ai/Pathfinder","mindustry/game/FogControl","arc/math/Rand","arc/util/Time",
                   "arc/struct/ObjectSet","arc/struct/ObjectMap","arc/struct/ObjectIntMap","arc/struct/ObjectFloatMap"}){
                String path=key+".class";
                var reader=new ClassReader(jar.getInputStream(jar.getJarEntry(path)));
                var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
                boolean fog=key.endsWith("FogControl");
                int[] edits={0,0};
                reader.accept(new ClassVisitor(ASM8,writer){
                    @Override public MethodVisitor visitMethod(int a,String name,String d,String sig,String[] ex){
                        return new MethodVisitor(ASM8,super.visitMethod(a,name,d,sig,ex)){
                            @Override public void visitCode(){
                                super.visitCode();
                                if(!fog && name.equals("run") && d.equals("()V")){
                                    super.visitMethodInsn(INVOKESTATIC,"SimClock","enter","()V",false);
                                }
                            }
                            @Override public void visitMethodInsn(int opcode,String owner,String n,String desc,boolean itf){
                                if(key.startsWith("arc/struct/") && name.equals("place") && owner.equals("java/lang/Object") && n.equals("hashCode")){
                                    edits[0]++;
                                    super.visitMethodInsn(INVOKESTATIC,"KeyOrder","bucketHash","(Ljava/lang/Object;)I",false);
                                }else if(key.equals("arc/math/Rand") && owner.equals("java/util/Random") && n.equals("nextLong") && name.equals("<init>") && d.equals("()V")){
                                    edits[0]++;
                                    super.visitInsn(POP);
                                    super.visitMethodInsn(INVOKESTATIC,"SimClock","seed","()J",false);
                                }else if(key.equals("arc/util/Time") && owner.equals("java/lang/System") && n.matches("nanoTime|currentTimeMillis")){
                                    edits[0]++;
                                    super.visitMethodInsn(INVOKESTATIC,"SimClock",n.equals("nanoTime")?"nanos":"millis",desc,false);
                                }else if(owner.equals("java/lang/Thread") && n.equals("start")){
                                    edits[0]++;
                                    if(fog) super.visitInsn(POP);
                                    else super.visitMethodInsn(INVOKESTATIC,"SimClock","start","(Ljava/lang/Thread;)V",false);
                                }else if(owner.equals("java/lang/Thread") && n.equals("sleep")){
                                    edits[1]++;
                                    super.visitMethodInsn(INVOKESTATIC,"SimClock","yieldCycle",desc,false);
                                }else if(owner.equals("arc/util/Time") && n.matches("(millis|nanos|timeSinceMillis|timeSinceNanos)")){
                                    super.visitMethodInsn(INVOKESTATIC,"SimClock",n,desc,false);
                                }else super.visitMethodInsn(opcode,owner,n,desc,itf);
                            }
                        };
                    }
                },0);
                if(edits[0]!=((fog||key.endsWith("/Time"))?2:1)||edits[1]!=((fog||key.startsWith("arc/"))?0:1))throw new IllegalStateException(key);
                Path dest=Path.of(args[1],path);
                Files.createDirectories(dest.getParent());
                Files.write(dest,writer.toByteArray());
            }
        }
    }
}
