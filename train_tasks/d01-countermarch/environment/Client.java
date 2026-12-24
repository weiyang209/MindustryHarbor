import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;

public class Client {
    public static void main(String[] args) throws Exception {
        String cmd=args.length==0?"look":String.join(" ",args);
        if(cmd.length()>4096 || !cmd.matches("[ -~]+"))throw new IllegalArgumentException("send one command");
        try(var sock=SocketChannel.open(StandardProtocolFamily.UNIX)){
            sock.connect(UnixDomainSocketAddress.of("/run/stronghold/game.sock"));
            var buf=StandardCharsets.US_ASCII.encode(cmd+"\n");
            while(buf.hasRemaining())sock.write(buf);
            sock.shutdownOutput();
            var reply=Channels.newInputStream(sock).readNBytes(196608);
            if(reply.length==0 || reply[reply.length-1]!=10)throw new IllegalStateException("incomplete reply");
            System.out.write(reply);
        }
    }
}
