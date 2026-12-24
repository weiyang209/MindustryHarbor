import java.io.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Single writer. Agent holds a read-only mount of just the socket directory. */
final class Transport {
    final Stronghold game;
    final StringBuilder commands=new StringBuilder(), frames=new StringBuilder();
    int requests;
    Path out;
    Transport(Stronghold g){game=g;}
    void run(String mode,Path output) throws Exception {
        out=output;
        Files.createDirectories(out);
        frames.append("OPEN\n").append(game.look());
        if(!mode.equals("wire") && !mode.equals("console"))throw new IllegalArgumentException();
        var reader=new BufferedReader(new InputStreamReader(System.in,UTF_8));
        if(mode.equals("console"))System.out.print(game.look());
        else System.out.println("READY");
        for(String line;(line=reader.readLine())!=null;){
            var answer=handle(line);
            System.out.print(answer);
            if(mode.equals("wire"))System.out.println("REPLY_END");
            System.out.flush();
        }
        if(!game.done)throw new IllegalStateException("unfinished replay");
    }
    boolean valid(String line){
        if(line.isEmpty() || line.length()>4096)return false;
        int depth=0;
        for(char c:line.toCharArray()){
            if(c<32 || c>126)return false;
            if(c=='['||c=='{'){if(++depth>6)return false;}
            if(c==']'||c=='}'){if(--depth<0)return false;}
        }
        return depth==0 && (line.matches("look|help|submit|(?:view|inspect) [0-9]{1,4} [0-9]{1,4}") ||
            line.matches("step \\[[a-z0-9_ \"\\[\\]{},:\\-]*\\]"));
    }
    String handle(String line) throws Exception {
        if(game.done)return game.result();
        if(!valid(line))return "invalid command\n";
        if(requests>=game.arena.cfg.budget && !line.equals("submit"))return "query budget exhausted, use game submit\n";
        requests++;
        String answer=game.process(line);
        commands.append(line).append('\n');
        frames.append("REQUEST ").append(requests).append(' ').append(line).append('\n').append(answer);
        if(game.done){
            Files.writeString(out.resolve("commands"),commands);
            Files.writeString(out.resolve("frames"),frames);
            Files.writeString(out.resolve("states"),game.audit);
            Files.writeString(out.resolve("final"),game.result());
        }
        return answer;
    }
}
