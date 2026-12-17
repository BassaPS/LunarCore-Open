package emu.lunarcore.game.gridfight;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.*;

/** Saved Trailblaze shop. Primary prices/effects, explicitly versioned M7H pool compatibility. */
final class GridFightTrailblaze {
    private GridFightTrailblaze() {}
    private static final JsonObject POLICY=load();
    static final int TRAIT=POLICY.get("trait").getAsInt(),EFFECT=POLICY.get("effect").getAsInt();
    static final int UNLOCK_ROLE=POLICY.get("unlockRole").getAsInt();
    private static final int THRESHOLD=POLICY.get("unlockSpent").getAsInt(),REFRESH=POLICY.get("refreshGood").getAsInt();
    private static JsonObject load(){
        try(var reader=new InputStreamReader(Objects.requireNonNull(GridFightTrailblaze.class.getResourceAsStream("/gridfight4752/trailblaze-shop-v1.json")),StandardCharsets.UTF_8)){
            var p=JsonParser.parseReader(reader).getAsJsonObject();
            if(!"m7h_trailblaze_current4752_v1".equals(p.get("policyId").getAsString()))throw new IllegalArgumentException("Unknown Trailblaze policy");return p;
        }catch(Exception error){throw new IllegalStateException("Invalid Trailblaze policy",error);}
    }
    private static boolean enabled(Run r){return r!=null&&r.season==2&&r.trailblaze!=null&&r.trailblaze.version==1;}
    static int layer(Run r,GridFightCatalog c){return GridFightTraits.activations(r,c).stream().filter(t->t.id()==TRAIT).mapToInt(GridFightTraits.Activation::layer).findFirst().orElse(0);}
    private static int layerParam(GridFightCatalog c,int layer,int index){
        var row=c.traitEffectLayers.stream().filter(t->number(t,"ID")==EFFECT&&number(t,"Layer")==layer).findFirst().orElseThrow(()->new IllegalArgumentException("Missing Trailblaze layer"));
        return row.getAsJsonArray("EffectParamList").get(index).getAsJsonObject().get("Value").getAsBigDecimal().intValueExact();
    }
    static boolean supported(Run r,GridFightEngine e,int id,JsonObject rule){
        return r.season==2&&e.node(r)!=null&&GridFightInvestments.value(e,id,rule,"coin")>0&&e.data().trailblazeGoods.containsKey(POLICY.get("baseGood").getAsInt());
    }
    static void select(Run r,GridFightEngine e,int id,JsonObject rule){
        if(!supported(r,e,id,rule))throw new IllegalArgumentException("Unsupported Trailblaze investment");
        r.trailblaze.version=1;r.trailblaze.coin=Math.addExact(r.trailblaze.coin,GridFightInvestments.value(e,id,rule,"coin"));
        r.trailblaze.grantChapter=e.node(r).chapter();
    }
    static void chapterEntered(Run r,GridFightEngine e,Node previous){
        if(!enabled(r)||previous==null)return;int chapter=e.node(r).chapter();
        if(previous.chapter()==chapter||r.trailblaze.grantChapter>=chapter)return;
        for(int id:r.investments){var rule=GridFightInvestments.economy(id);if(rule==null||!"Trailblaze".equals(rule.get("kind").getAsString()))continue;
            var before=GridFightInvestments.copy(r);r.trailblaze.coin=Math.addExact(r.trailblaze.coin,GridFightInvestments.value(e,id,rule,"coin"));
            r.trailblaze.grantChapter=chapter;r.investmentEffects.add(new GridFightInvestments.Effect(id,before,GridFightInvestments.copy(r)));
        }
    }
    static void battleFinished(Run r,GridFightEngine e){
        if(!enabled(r))return;int layer=layer(r,e.data());if(layer>0)r.trailblaze.coin=Math.addExact(r.trailblaze.coin,layerParam(e.data(),layer,1));
    }
    /** Called in mutation transactions only. Reads, reconnects and serializers never roll goods. */
    static void reconcile(Run r,GridFightEngine e){
        if(!enabled(r)||r.settled)return;var t=r.trailblaze;int layer=layer(r,e.data());
        if(layer>0){
            if(!t.activated){t.activated=true;t.bought.put(POLICY.get("baseGood").getAsInt(),1);t.modifierId=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);}
            if(layerParam(e.data(),layer,0)>=5)t.bought.putIfAbsent(POLICY.get("finalGood").getAsInt(),1);
            if(t.goods.isEmpty()||t.goodsNode!=r.node)roll(r,e.data(),layer);
            // Auto-evolution can supersede a displayed train upgrade without changing this node.
            for(int i=0;i<t.goods.size();i++)if(!available(r,e.data(),e.data().trailblazeGoods.get(t.goods.get(i)))){
                var replacements=pool(r,e.data(),layer,new HashSet<>(t.goods));
                if(replacements.isEmpty())throw new IllegalStateException("No Trailblaze replacement good");
                t.goods.set(i,replacements.get(GridFightEngine.next(r,replacements.size())));
            }
        }
        if(t.activated&&!t.unlocked&&t.spent>=THRESHOLD){
            // A full bench leaves the earned receipt pending. Trial grant and its hook rewards are atomic.
            var before=GridFightInvestments.copy(r);var candidate=GridFightInvestments.copy(r);candidate.trailblaze.unlocked=true;
            if(e.acquireTrailblazeRole(candidate,UNLOCK_ROLE,1)){
                int index=r.investmentEffects.size();var acquired=candidate.investmentEffects.isEmpty()?GridFightInvestments.copy(candidate):candidate.investmentEffects.getFirst().before();
                GridFightRewards.copyRewardState(candidate,r);r.trailblaze=candidate.trailblaze;
                r.investmentEffects.add(index,new GridFightInvestments.Effect(TRAIT,before,acquired,42));
            }
        }
    }
    private static boolean superseded(Run r,GridFightCatalog c,int id){
        for(int bought:r.trailblaze.bought.keySet()){
            int current=bought;var visited=new HashSet<Integer>();
            while(current!=0&&visited.add(current)){var row=c.trailblazeGoods.get(current);if(row==null)break;current=number(row,"FatherGoodID");if(current==id)return true;}
        }return false;
    }
    private static boolean available(Run r,GridFightCatalog c,JsonObject row){
        int id=number(row,"ID");if(ints(POLICY,"excludedGoods").contains(id))return false;var params=ints(row,"ParamList");
        return switch(row.get("Type").getAsString()){
            case "MazeBuff"->params.size()==1&&!r.trailblaze.bought.containsKey(id)&&!superseded(r,c,id)&&(number(row,"FatherGoodID")==0||r.trailblaze.bought.containsKey(number(row,"FatherGoodID")));
            case "Property"->params.size()==2&&params.get(0)>0&&params.get(1)>0;
            case "Role"->params.size()==2&&(c.rolePool.contains(params.get(0))||params.get(0)==UNLOCK_ROLE)&&c.roleStars.containsKey(params.get(0)*16+params.get(1));
            case "Bonus"->params.size()==1&&GridFightRewards.validItem(c,params.getFirst());
            case "RefreshGoods"->id==REFRESH;
            default->false;
        };
    }
    private static List<Integer> pool(Run r,GridFightCatalog c,int layer,Set<Integer> excluded){
        int tier=layerParam(c,layer,0);var tiers=POLICY.getAsJsonObject("tiers");
        return c.trailblazeGoods.entrySet().stream().filter(entry->tiers.has(entry.getKey().toString())&&tiers.get(entry.getKey().toString()).getAsInt()<=tier)
            .filter(entry->!excluded.contains(entry.getKey())&&number(entry.getValue(),"Cost")>0&&available(r,c,entry.getValue())).map(Map.Entry::getKey).sorted().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }
    private static void roll(Run r,GridFightCatalog c,int layer){
        var pool=pool(r,c,layer,Set.of());var goods=new ArrayList<Integer>();int slots=POLICY.get("slots").getAsInt();
        if(pool.size()<slots)throw new IllegalArgumentException("Insufficient Trailblaze goods");
        for(int i=0;i<slots;i++)goods.add(pool.remove(GridFightEngine.next(r,pool.size())));goods.add(REFRESH);r.trailblaze.goods=goods;r.trailblaze.goodsNode=r.node;
    }
    static boolean buy(Run r,GridFightEngine e,int pos){
        if(!enabled(r)||r.settled||r.phase!=GridFightEngine.PREPARING||e.pending(r)||!r.trailblaze.activated||r.trailblaze.goodsNode!=r.node||pos<0||pos>=r.trailblaze.goods.size())return false;
        var c=e.data();int layer=layer(r,c);if(layer==0)return false;
        int id=r.trailblaze.goods.get(pos);var row=c.trailblazeGoods.get(id);if(row==null||!available(r,c,row))return false;int cost=number(row,"Cost");if(cost<=0||cost>r.trailblaze.coin)return false;
        var candidate=GridFightInvestments.copy(r);var t=candidate.trailblaze;t.coin-=cost;t.spent=Math.addExact(t.spent,cost);var params=ints(row,"ParamList");
        switch(row.get("Type").getAsString()){
            case "RefreshGoods"->roll(candidate,c,layer);
            case "MazeBuff","Property"->t.bought.merge(id,1,Math::addExact);
            case "Role"->{if(!e.acquireTrailblazeRole(candidate,params.get(0),params.get(1)))return false;}
            case "Bonus"->{if(!GridFightRewards.apply(candidate,e,List.of(new GridFightRewards.Drop(5,params.getFirst(),1,0))))return false;}
            default->{return false;}
        }
        if(id!=REFRESH){var pool=pool(candidate,c,layer,new HashSet<>(t.goods));if(pool.isEmpty())return false;t.goods.set(pos,pool.get(GridFightEngine.next(candidate,pool.size())));}
        GridFightRewards.copyRewardState(candidate,r);r.trailblaze=t;return true;
    }
    static void properties(Run r,GridFightCatalog c,Map<Integer,Integer> result){
        if(!enabled(r))return;
        for(var entry:r.trailblaze.bought.entrySet()){var row=c.trailblazeGoods.get(entry.getKey());if(row==null||!"Property".equals(row.get("Type").getAsString()))continue;
            var params=ints(row,"ParamList");result.merge(params.get(0),Math.multiplyExact(params.get(1),entry.getValue()),Math::addExact);
        }
    }
    static List<Integer> buffs(Run r,GridFightCatalog c){
        if(!enabled(r)||layer(r,c)==0)return List.of();
        // Investment damage ratios are already supplied by SyncAugmentInfo; do not attach them again here.
        return r.trailblaze.bought.keySet().stream().sorted().filter(id->{var row=c.trailblazeGoods.get(id);return row!=null&&"MazeBuff".equals(row.get("Type").getAsString())&&!superseded(r,c,id);}).map(id->ints(c.trailblazeGoods.get(id),"ParamList").getFirst()).toList();
    }
    static GridFightTraitEffectInfo info(Run r,GridFightCatalog c){
        var info=GridFightTraitEffectInfo.newInstance().setEffectId(EFFECT);var state=info.getMutableKDBKIPPHMFI().setMJIGJEGMCML(r.trailblaze.coin);
        for(int id:r.trailblaze.goods)state.getMutableOGDKJPDFFAI().next().setDNJCAMKKLPB(id).setCost(number(c.trailblazeGoods.get(id),"Cost"));
        // Keep wire ordering independent of persistence codec map iteration.
        for(var entry:new TreeMap<>(r.trailblaze.bought).entrySet())state.getMutableOBHKKOFDEFG().next().setKey(entry.getKey()).setValue(entry.getValue());return info;
    }
    static GridFightGameItemInfo modifier(Run r){
        if(!enabled(r)||!r.trailblaze.activated)return null;var result=GridFightGameItemInfo.newInstance().setUniqueId(r.trailblaze.modifierId);
        result.getMutableDescriptor().setCategoryValue(109).addParameterList(TRAIT);result.getMutableONKMJAGNECC().setPLAIPMBIHGJ(THRESHOLD).setIANFMIJBKAF(r.trailblaze.spent);return result;
    }
    static void battle(Run r,GridFightTraitInfo trait){
        if(enabled(r)&&trait.getTraitId()==TRAIT&&trait.getLayer()>0)trait.getMutableTraitEffectList().next().setEffectId(EFFECT).getMutableKDBKIPPHMFI().setMJIGJEGMCML(r.trailblaze.coin);
    }
    static void transition(GridFightSyncResultData result,Run before,Run after,GridFightEngine e){
        if(!enabled(after)||!after.trailblaze.activated)return;
        if(!enabled(before)||!before.trailblaze.activated||layer(before,e.data())==0&&layer(after,e.data())>0||!Arrays.equals(info(before,e.data()).toByteArray(),info(after,e.data()).toByteArray()))
            result.getMutableUpdateDynamicList().next().getMutableTraitInfo().setTraitId(TRAIT).setTraitEffectInfo(info(after,e.data()));
        var old=modifier(before);var item=modifier(after);
        if(old==null||!Arrays.equals(old.toByteArray(),item.toByteArray()))result.getMutableUpdateDynamicList().next().setGameDataItemInfo(item);
    }
}
