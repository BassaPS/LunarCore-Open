package emu.lunarcore.game.rogue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import emu.lunarcore.data.GameData;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;

/** Finite primary1885/1865 and1819/1875 boundary. Costs are an explicit pinned LunarCore private policy. */
public final class NativeRogueEnhance4752 {
    private NativeRogueEnhance4752() {}
    private static final class Policy {
        static final JsonObject VALUE=load();
        private static JsonObject load(){
            var stream=NativeRogueEnhance4752.class.getResourceAsStream("/rogue4752/lunarcore-enhance-policy-v1.json");
            if(stream==null)throw new IllegalStateException("Missing pinned Classic enhancement policy");
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
                var row=JsonParser.parseReader(reader).getAsJsonObject();
                if(!"lunarcore_1fbe5308_classic_enhance_v1".equals(row.get("policyId").getAsString())||row.get("currencyItemId").getAsInt()!=31||row.get("maxLevel").getAsInt()!=2||row.get("baseCost").getAsInt()<=0||row.get("rarityStepCost").getAsInt()<0)throw new IllegalArgumentException("Invalid enhancement policy");return row;
            }catch(Exception error){throw new IllegalStateException("Invalid pinned Classic enhancement policy",error);}
        }
    }
    public record Offer(int buffId,int nextLevel,int cost) {}
    public static Offer offer(RogueProgress.Blessing owned){
        if(owned==null||owned.level!=1)return null;
        var current=RogueGameData.buff(owned.id,owned.level);var next=RogueGameData.buff(owned.id,owned.level+1);var rules=Policy.VALUE;
        if(current==null||next==null||current.RogueVersion!=1||next.RogueVersion!=1||!"Normal".equals(current.BattleEventBuffType)||!"Normal".equals(next.BattleEventBuffType)||current.RogueBuffCategory==null||!current.RogueBuffCategory.equals(next.RogueBuffCategory)||GameData.getMazeBuffExcelMap().get(owned.id,owned.level+1)==null)return null;
        var rarities=rules.getAsJsonObject("rarities");if(!rarities.has(current.RogueBuffCategory))return null;int rarity=rarities.get(current.RogueBuffCategory).getAsInt();if(rarity<1||rarity>3)return null;
        int cost=Math.addExact(rules.get("baseCost").getAsInt(),Math.multiplyExact(rarity-1,rules.get("rarityStepCost").getAsInt()));return new Offer(owned.id,owned.level+1,cost);
    }
    /** Primary CGMBIHBHLFK is empty. Unknown protobuf fields are skipped within a small request budget. */
    public static void queryRequest(byte[] body)throws IOException {
        if(body.length>4096)throw new IOException("Classic enhance query too large");var in=ProtoSource.newInstance(body);for(int tag;(tag=in.readTag())!=0;)if(!in.skipField(tag))throw new IOException("Unexpected enhance query end group");
    }
    public static int request(byte[] body)throws IOException {
        if(body.length>4096)throw new IOException("Classic enhance request too large");var in=ProtoSource.newInstance(body);int id=0;boolean found=false;
        for(int tag;(tag=in.readTag())!=0;){if(tag==64){if(found)throw new IOException("Duplicate Classic enhance buff ID");found=true;id=in.readUInt32();}else if(!in.skipField(tag))throw new IOException("Unexpected enhance request end group");}return id;
    }
    public static byte[] query(int retcode,List<Offer> offers){return message(out->{
        if(retcode!=0){out.writeUInt32(2,retcode);return;}
        child(out,11,message(shop->{for(var offer:offers)child(shop,2,message(row->{
            row.writeUInt32(15,offer.buffId());var cost=ItemCostData.newInstance().addItemList(ItemCost.newInstance().setPileItem(PileItem.newInstance().setItemId(31).setItemNum(offer.cost())));child(row,2,cost.toByteArray());
        }));}));
    });}
    public static byte[] result(int retcode,int id,int level){return message(out->{if(retcode!=0)out.writeUInt32(5,retcode);else child(out,4,ABOFJEIMLLJ.newInstance().setBuffId(id).setLevel(level).toByteArray());});}
    private interface Writer {void write(ProtoSink out)throws IOException;}
    private static byte[] message(Writer writer){try{var bytes=new ByteArrayOutputStream();writer.write(ProtoSink.newInstance(bytes));return bytes.toByteArray();}catch(IOException error){throw new IllegalStateException(error);}}
    private static void child(ProtoSink out,int tag,byte[] body)throws IOException {out.writeUInt32NoTag((tag<<3)|2);out.writeUInt32NoTag(body.length);out.writeRawBytes(body);}
}
