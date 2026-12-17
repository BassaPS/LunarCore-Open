package emu.lunarcore.server.packet;

import java.io.IOException;
import emu.lunarcore.proto.SceneBattleInfoOuterClass.SceneBattleInfo;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Primary 4.7.52 descriptor: command1485 event12/rebattle13, command1465 retcode2/battle3. */
public final class NativeSceneStage4752 {
    private NativeSceneStage4752() {}
    public record Request(int eventId,int rebattleType) {}
    public static Request read(byte[] bytes) throws IOException {
        var input=ProtoSource.newInstance(bytes);int event=0,rebattle=0;
        while(true){int tag=input.readTag();if(tag==0)break;
            if(tag==96)event=input.readUInt32();
            else if(tag==104)rebattle=input.readEnum();
            else if(!input.skipField(tag))break;
        }
        return new Request(event,rebattle);
    }
    public static byte[] reply(SceneBattleInfo info) {
        int retcode=info==null?1:0;
        byte[] bytes=new byte[ProtoSink.computeUInt32Size(2,retcode)+(info==null?0:ProtoSink.computeMessageSize(3,info))];
        var output=ProtoSink.newInstance(bytes);
        try{output.writeUInt32(2,retcode);if(info!=null)output.writeMessage(3,info);}
        catch(IOException failure){throw new IllegalStateException("Could not encode native stage battle",failure);}
        output.checkNoSpaceLeft();return bytes;
    }
}
