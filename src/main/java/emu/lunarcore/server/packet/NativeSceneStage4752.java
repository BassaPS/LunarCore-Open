package emu.lunarcore.server.packet;

import java.io.IOException;
import emu.lunarcore.proto.SceneBattleInfoOuterClass.SceneBattleInfo;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** 4.8.51 descriptor: SceneStageBattleCsReq(1411) rebattle=9/event=10, SceneEnterStageScRsp(1468) battle=4/retcode=7. */
public final class NativeSceneStage4752 {
    private NativeSceneStage4752() {}
    public record Request(int eventId,int rebattleType) {}
    public static Request read(byte[] bytes) throws IOException {
        var input=ProtoSource.newInstance(bytes);int event=0,rebattle=0;
        while(true){int tag=input.readTag();if(tag==0)break;
            if(tag==(10<<3))event=input.readUInt32();
            else if(tag==(9<<3))rebattle=input.readEnum();
            else if(!input.skipField(tag))break;
        }
        return new Request(event,rebattle);
    }
    public static byte[] reply(SceneBattleInfo info) {
        int retcode=info==null?1:0;
        byte[] bytes=new byte[ProtoSink.computeUInt32Size(7,retcode)+(info==null?0:ProtoSink.computeMessageSize(4,info))];
        var output=ProtoSink.newInstance(bytes);
        try{output.writeUInt32(7,retcode);if(info!=null)output.writeMessage(4,info);}
        catch(IOException failure){throw new IllegalStateException("Could not encode native stage battle",failure);}
        output.checkNoSpaceLeft();return bytes;
    }
}
