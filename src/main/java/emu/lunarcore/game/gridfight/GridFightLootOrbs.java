package emu.lunarcore.game.gridfight;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.*;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.GridFightBattleResultStatistics;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Per-enemy loot, backed by validated planned kills and an explicit M7H colour/reward policy. */
final class GridFightLootOrbs {
    private GridFightLootOrbs() {}
    private static final JsonObject POLICY=load();
    private static JsonObject load(){
        var stream=GridFightLootOrbs.class.getResourceAsStream("/gridfight4752/m7h-loot-orbs-v1.json");
        if(stream==null)throw new IllegalStateException("Missing loot orb compatibility policy");
        try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
            var policy=JsonParser.parseReader(reader).getAsJsonObject();
            if(!"m7h_loot_orbs_v1".equals(policy.get("policyId").getAsString()))throw new IllegalArgumentException("Unknown loot orb policy");
            return policy;
        }catch(Exception error){throw new IllegalStateException("Invalid loot orb policy",error);}
    }
    static int recipeAlias(int id){var value=POLICY.getAsJsonObject("recipeAliases").get(Integer.toString(id));return value==null?id:value.getAsInt();}
    private static double chance(GridFightEngine e,int id,JsonObject rule){
        double chance=e.data().augments.get(id).getAsJsonArray("EffectParamList").get(rule.get("chanceParam").getAsInt()).getAsJsonObject().get("Value").getAsDouble();
        if(!Double.isFinite(chance)||chance<0||chance>1)throw new IllegalArgumentException("Invalid loot orb chance");return chance;
    }
    static boolean supported(GridFightEngine e,int id,JsonObject rule){
        chance(e,id,rule);var params=e.data().augments.get(id).getAsJsonArray("EffectParamList");
        var rows=POLICY.getAsJsonArray("colours");if(rows.isEmpty()||params.size()!=rows.size()+1)return false;
        int total=0;var ids=new HashSet<Integer>();
        for(int i=0;i<rows.size();i++){
            var row=rows.get(i).getAsJsonObject();int orb=number(row,"orb"),weight=number(row,"weight");var config=e.data().orbs.get(orb);
            if(weight<=0||!ids.add(orb)||config==null||number(config,"BonusID")!=params.get(i+1).getAsJsonObject().get("Value").getAsDouble()||!GridFightRewards.resolvableOrb(e.data(),orb))return false;
            total=Math.addExact(total,weight);
        }return total>0;
    }
    /** Validate ID before deduplication: a malformed earlier record cannot suppress a later valid kill. */
    static List<Monster> validatedKills(Run run,GridFightBattleResultStatistics stats){
        var kills=new TreeMap<Long,Monster>();
        for(var wave:stats.getWaveKilledMonsterInfoList())for(var killed:wave.getKillMonsterList()){
            int wi=wave.getWaveIndex()-1,mi=killed.getMonsterIndex()-1;
            if(wi<0||wi>=run.battleWaves.size()||mi<0||mi>=run.battleWaves.get(wi).monsters.size())continue;
            var planned=run.battleWaves.get(wi).monsters.get(mi);if(planned.id!=killed.getMonsterId())continue;
            kills.putIfAbsent(((long)wi<<32)|(mi&0xffffffffL),planned);
        }return List.copyOf(kills.values());
    }
    static void award(Run r,GridFightEngine e,int kills){
        if(kills<=0)return;
        int selected=0;double probability=0;
        for(int id:r.investments.stream().sorted().toList()){
            var rule=economy(id);if(rule==null||!"LootOrbs".equals(rule.get("kind").getAsString()))continue;
            double chance=chance(e,id,rule);if(chance>probability){selected=id;probability=chance;}
        }
        if(selected==0)return;
        if(!supported(e,selected,economy(selected)))throw new IllegalStateException("Unresolvable saved loot orb strategy");
        var before=copy(r);var colours=POLICY.getAsJsonArray("colours");int total=0;
        for(var colour:colours)total=Math.addExact(total,number(colour.getAsJsonObject(),"weight"));
        int count=r.orbs.size();long threshold=Math.round(probability*1_000_000);
        for(int i=0;i<kills;i++){
            if(GridFightEngine.next(r,1_000_000)>=threshold)continue;
            int choice=GridFightEngine.next(r,total),orb=0;
            for(var colour:colours){var row=colour.getAsJsonObject();choice-=number(row,"weight");if(choice<0){orb=number(row,"orb");break;}}
            if(orb==0)throw new IllegalStateException("Empty loot colour draw");
            var item=new Orb();item.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);item.itemId=orb;r.orbs.add(item);
        }
        if(r.orbs.size()!=count)r.investmentEffects.add(new Effect(selected,before,copy(r)));
    }
}
