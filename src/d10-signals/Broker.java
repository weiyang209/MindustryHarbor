import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Keep IPC and variable agent timing outside the deterministic engine process.
 * Both the live game and the verifier send exactly one command per exchange. */
public final class Broker {
    final BufferedReader replies;
    final BufferedWriter commands;
    Broker(Process p){
        replies=p.inputReader(UTF_8);commands=p.outputWriter(UTF_8);
    }
    String exchange(String line) throws IOException{
        if(line.length()>4096 || !line.matches("[ -~]+"))return "invalid command\n";
        commands.write(line);commands.newLine();commands.flush();
        StringBuilder reply=new StringBuilder();
        for(String s;(s=replies.readLine())!=null;){
            if(s.equals("REPLY_END"))return reply.toString();
            reply.append(s).append('\n');
        }
        throw new EOFException("engine ended");
    }
    public static void main(String[] args) throws Exception{
        var proc=new ProcessBuilder("/opt/hold/launch","wire","/srv/hold/result")
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try{
            var broker=new Broker(proc);
            if(!"READY".equals(broker.replies.readLine()))throw new IOException("engine startup failure");
            if(args[0].equals("serve"))broker.listen();
            else if(args[0].equals("replay")){
                var input=new BufferedReader(new InputStreamReader(System.in,UTF_8));
                String answer="";
                for(String s;(s=input.readLine())!=null;)answer=broker.exchange(s);
                broker.commands.close();
                // A natural finish from step also includes that batch's order receipts.
                String last=answer.lines().reduce((a,b)->b).orElse("");
                if(proc.waitFor()!=0 || !last.startsWith("END "))throw new IOException("incomplete replay");
                System.out.println(last);
            }else throw new IllegalArgumentException();
        }finally{proc.destroy();}
    }
    void listen() throws Exception {
        var path=Path.of("/run/stronghold/game.sock");
        try(var server=ServerSocketChannel.open(StandardProtocolFamily.UNIX)){
            server.bind(UnixDomainSocketAddress.of(path));
            Files.setPosixFilePermissions(path,PosixFilePermissions.fromString("rw-rw-rw-"));
            while(true)try(var ch=server.accept()){
                ch.configureBlocking(false);
                ByteBuffer data=ByteBuffer.allocate(4098);
                String line=null;
                try(var sel=Selector.open()){
                    ch.register(sel,SelectionKey.OP_READ);
                    long until=System.nanoTime()+2_000_000_000L;
                    while(data.hasRemaining() && System.nanoTime()<until && sel.select(2000)>0){
                        sel.selectedKeys().clear();
                        int n=ch.read(data);
                        if(n<0)break;
                        if(data.position()>0 && data.get(data.position()-1)==10){
                            line=new String(data.array(),0,data.position()-1,UTF_8);break;
                        }
                    }
                }catch(IOException disconnected){continue;}
                if(line==null)continue;
                String answer=exchange(line);
                try{
                    var bytes=UTF_8.encode(answer);
                    long end=System.nanoTime()+2_000_000_000L;
                    while(bytes.hasRemaining() && System.nanoTime()<end)if(ch.write(bytes)==0)Thread.sleep(5);
                }catch(IOException disconnected){ /* committed actions remain recorded */ }
            }
        }
    }
}
