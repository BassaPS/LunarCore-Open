package emu.lunarcore.game.gridfight;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import us.hebi.quickbuf.ProtoSink;
import static emu.lunarcore.game.gridfight.GridFightCatalog.number;

/** Narrow current-mode Offering wire adapter, verified against 4.7.52 NMHHIBMCJHI. */
public final class GridFightOffering {
    private GridFightOffering() {}
    public record Level(int level,int remainder) {}
    public static int maximumExp(GridFightCatalog data) { return data.offeringLevels.stream().mapToInt(row->number(row,"ItemCost")).reduce(0,Math::addExact); }
    public static Level level(int total,GridFightCatalog data) {
        if(total<0)throw new IllegalArgumentException("Negative earned GridFight XP");
        int remaining=total,level=0;
        for(var row:data.offeringLevels){int cost=number(row,"ItemCost");if(remaining<cost)break;remaining-=cost;level++;}
        return new Level(level,level==data.offeringMaxLevel?0:remaining);
    }
    public static byte[] info(GridFightProgress progress,GridFightCatalog data) {
        int total=progress.seasonExp;var level=level(total,data);
        return write(out->{out.writeUInt32(3,level.level());out.writeUInt32(5,data.offeringId);out.writeUInt32(6,level.remainder());out.writeEnum(13,emu.lunarcore.proto.OfferingStateOuterClass.OfferingState.OFFERING_STATE_OPEN_VALUE);out.writeUInt32(15,total);});
    }
    public static byte[] appendResponse(byte[] existing,GridFightProgress progress,GridFightCatalog data) {
        return write(out->{out.writeRawBytes(existing);child(out,14,info(progress,data));});
    }
    public static byte[] notification(GridFightProgress progress,GridFightCatalog data) {
        return write(out->child(out,4,info(progress,data)));
    }
    @FunctionalInterface private interface Body {void write(ProtoSink out)throws IOException;}
    private static byte[] write(Body body){var bytes=new ByteArrayOutputStream();try{body.write(ProtoSink.newInstance(bytes));}catch(IOException e){throw new IllegalStateException("GridFight offering serialization failed",e);}return bytes.toByteArray();}
    private static void child(ProtoSink out,int tag,byte[] child)throws IOException{out.writeUInt32NoTag((tag<<3)|2);out.writeUInt32NoTag(child.length);out.writeRawBytes(child);}
}
