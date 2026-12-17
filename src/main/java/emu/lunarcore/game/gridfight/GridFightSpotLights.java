package emu.lunarcore.game.gridfight;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightEngine.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.*;

/** Versioned M7H-compatible selection. Only native battle-only effects from the reviewed pool are offered. */
final class GridFightSpotLights {
    private GridFightSpotLights() {}
    private static final JsonObject POLICY=load();
    private static JsonObject load(){
        try(var stream=GridFightSpotLights.class.getResourceAsStream("/gridfight4752/spotlights-m7h-v1.json")){
            if(stream==null)throw new IllegalStateException("Missing Spotlight policy");
            var p=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            if(!"m7h_spotlight_partial_v1".equals(p.get("policyId").getAsString())||number(p,"candidateCount")!=2||number(p,"rerolls")!=2||number(p,"goldCost")!=2||number(p,"suitableWeight")!=3)throw new IllegalStateException("Invalid Spotlight policy");
            return p;
        }catch(java.io.IOException e){throw new IllegalStateException(e);}
    }
    static void validate(GridFightCatalog c){
        var ids=ints(POLICY,"battleOnlyIds");
        if(ids.size()<4||new HashSet<>(ids).size()!=ids.size())throw new IllegalStateException("Invalid Spotlight pool");
        for(int id:ids){var row=c.spotLights.get(id);if(row==null||number(row,"EnemyDiffLvAdd")<0||!row.has("EffectParamList"))throw new IllegalStateException("Unverified Spotlight row "+id);}
    }
    static boolean enabled(Run r){return r!=null&&!r.settled&&r.spotLightPolicyVersion==1&&r.season==2;}
    static boolean nodePending(Run r,GridFightEngine e,Node node){
        if(!enabled(r)||node==null)return false;
        int index=-1;var route=e.data().routes.get(r.routeId);
        for(int i=0;i<route.size();i++)if(route.get(i).chapter()==node.chapter()&&route.get(i).section()==node.section()){index=i;break;}
        if(index<0||r.spotLightDoneNodes.contains(index))return false;
        for(var entry:POLICY.getAsJsonArray("nodes")){var pair=entry.getAsJsonArray();if(pair.get(0).getAsInt()==node.chapter()&&pair.get(1).getAsInt()==node.section())return true;}
        return false;
    }
    static boolean due(Run r,GridFightEngine e){return nodePending(r,e,e.node(r));}
    static boolean active(SpotLight s){return !s.lost&&!s.disabled;}
    static int forRole(Run r,int unique){
        if(r.spotLightPolicyVersion!=1)return 0;
        return r.spotLights.stream().filter(s->s.roleUniqueId==unique&&active(s)).mapToInt(s->s.spotLightId).findFirst().orElse(0);
    }
    static int traitForRole(Run r,GridFightCatalog c,int unique){
        int sid=forRole(r,unique);if(sid==0)return 0;
        var row=c.spotLights.get(sid);return row==null?0:number(row,"TraitID");
    }
    static void nodeEntered(Run r,GridFightEngine e){
        if(!enabled(r))return;
        for(var s:r.spotLights){
            if(!active(s))continue;
            var carrier=r.roles.stream().filter(x->x.id==s.roleUniqueId&&x.position>=1&&x.position<=13).findFirst().orElse(null);
            if(s.spotLightId==100100&&carrier!=null)r.freeShopRefreshes=Math.addExact(r.freeShopRefreshes,1);
            if(s.spotLightId==100111&&s.alchemyNodes>0){
                s.alchemyNodes--;
                if(s.alchemyNodes==0)r.gold=Math.addExact(r.gold,40);
            }
        }
    }
    static void shopGenerated(Run r,GridFightEngine e){
        if(!enabled(r)||r.shop.isEmpty())return;
        var c=e.data();
        for(var s:r.spotLights){
            if(!active(s))continue;
            if(s.spotLightId==100109){
                for(var g:r.shop)if(g.roleId==s.roleId&&g.star==1&&c.roleStars.containsKey(g.roleId*16+2)&&GridFightEngine.next(r,100)<25){g.star=2;g.price=c.price(g.roleId,2,false);}
            }
            if(s.spotLightId==100101){
                s.refreshCounter++;
                if(s.refreshCounter>=2){
                    s.refreshCounter=0;
                    var role=r.roles.stream().filter(x->x.id==s.roleUniqueId).findFirst().orElse(null);
                    if(role!=null){
                        var roleTraits=GridFightEquipment.traits(r,c,role);
                        var candidates=c.rolePool.stream().filter(id->id!=role.roleId&&!GridFightInvestments.excludedFromShop(r,id)&&ints(c.roles.get(id),"TraitList").stream().anyMatch(roleTraits::contains)).toList();
                        if(!candidates.isEmpty()){int pick=candidates.get(GridFightEngine.next(r,candidates.size()));var g=r.shop.get(0);g.roleId=pick;g.star=1;g.price=c.price(pick,1,false);}
                    }
                }
            }
        }
    }
    static int difficulty(Run r,GridFightCatalog c){
        if(r.spotLightPolicyVersion!=1)return 0;int n=0;
        for(var s:r.spotLights)if(active(s)){var row=c.spotLights.get(s.spotLightId);if(row==null)throw new IllegalStateException("Missing saved Spotlight");n=Math.addExact(n,number(row,"EnemyDiffLvAdd"));}return n;
    }
    static void reconcile(Run r){
        if(r.spotLightPolicyVersion!=1)return;
        for(var s:r.spotLights){var role=r.roles.stream().filter(x->x.id==s.roleUniqueId).findFirst().orElse(null);if(role==null)s.lost=true;else s.roleId=role.roleId;}
    }
    static void inherit(Run r,Role keep,Role lost){
        // Native battle mode has one Spotlight id. Preserve the kept carrier; mark a second consumed carrier lost.
        for(var s:r.spotLights)if(s.roleUniqueId==lost.id){
            if(active(s)&&forRole(r,keep.id)==0){s.roleUniqueId=keep.id;s.roleId=keep.roleId;}else s.lost=true;
        }
    }
    private static boolean eligible(Run r,Role role,int target){
        return role.position>=1&&role.position<=13&&r.spotLights.stream().noneMatch(s->s.id!=target&&s.roleUniqueId==role.id&&active(s));
    }
    private static List<Integer> pool(Run r,GridFightCatalog c){
        var used=new HashSet<Integer>();for(var s:r.spotLights)used.add(s.spotLightId);
        if(r.spotLightChoice!=null)used.addAll(r.spotLightChoice.candidates);
        return ints(POLICY,"battleOnlyIds").stream().filter(id->!used.contains(id)).sorted().toList();
    }
    private static int roll(Run r,GridFightCatalog c){
        var pool=pool(r,c);if(pool.isEmpty())return 0;
        var board=new HashSet<Integer>();for(var role:r.roles)if(role.position>=1&&role.position<=13)board.add(number(c.roles.get(role.roleId),"AvatarID"));
        var weights=new ArrayList<Integer>();int sum=0;
        for(int id:pool){boolean suitable=ints(c.spotLights.get(id),"SuitableAvatarList").stream().map(c.roles::get).filter(Objects::nonNull).map(row->number(row,"AvatarID")).anyMatch(board::contains);int weight=suitable?number(POLICY,"suitableWeight"):1;weights.add(weight);sum=Math.addExact(sum,weight);}
        int draw=GridFightEngine.next(r,sum);for(int i=0;i<pool.size();i++){draw-=weights.get(i);if(draw<0)return pool.get(i);}throw new IllegalStateException("Invalid Spotlight roll");
    }
    private static boolean begin(Run r,GridFightEngine e,int target){
        if(!enabled(r)||r.phase!=PREPARING||r.spotLightChoice!=null||pool(r,e.data()).size()<number(POLICY,"candidateCount"))return false;
        var choice=new SpotLightChoice();choice.target=target;choice.rerolls=number(POLICY,"rerolls");r.spotLightChoice=choice;
        for(int i=0;i<number(POLICY,"candidateCount");i++)choice.candidates.add(roll(r,e.data()));
        r.phase=SPOTLIGHT;r.queue=Math.addExact(r.queue,1);return true;
    }
    static boolean enter(Run r,GridFightEngine e){
        if(enabled(r)&&r.phase==SPOTLIGHT&&r.spotLightChoice!=null)return true; // reconnect does not reroll
        return enabled(r)&&due(r,e)&&begin(r,e,0);
    }
    static boolean replace(Run r,GridFightEngine e,int id){
        if(!enabled(r)||id<=0||r.spotLightReplaceUsed>=r.spotLightReplaceTotal||r.spotLights.stream().noneMatch(s->s.id==id))return false;
        if(!begin(r,e,id))return false;r.spotLightReplaceUsed=Math.addExact(r.spotLightReplaceUsed,1);return true;
    }
    private static boolean matches(Run r,int queue){return enabled(r)&&r.phase==SPOTLIGHT&&r.spotLightChoice!=null&&queue>0&&r.queue==queue;}
    static boolean select(Run r,GridFightEngine e,int queue,int selected,int roleId){
        if(!matches(r,queue)||!r.spotLightChoice.candidates.contains(selected)||!ints(POLICY,"battleOnlyIds").contains(selected))return false;
        int target=r.spotLightChoice.target;
        var role=r.roles.stream().filter(x->x.roleId==roleId&&eligible(r,x,target)).sorted(Comparator.comparingInt((Role x)->-x.star).thenComparingInt(x->x.position).thenComparingInt(x->x.id)).findFirst().orElse(null);
        if(role==null)return false;
        var s=r.spotLights.stream().filter(x->x.id==target).findFirst().orElse(null);if(target!=0&&s==null)return false;
        if(s==null){s=new SpotLight();s.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);r.spotLights.add(s);}
        s.spotLightId=selected;s.roleId=role.roleId;s.roleUniqueId=role.id;s.lost=false;s.disabled=false;
        if(selected==100111&&r.gold>=20){r.gold-=20;s.alchemyNodes=3;}
        if(target==0&&!r.spotLightDoneNodes.contains(r.node))r.spotLightDoneNodes.add(r.node);
        close(r);return true;
    }
    static int cost(Run r){return r.spotLightFreeUsed<r.spotLightFreeTotal?0:number(POLICY,"goldCost");}
    static boolean reroll(Run r,GridFightEngine e,int queue,int selected){
        if(!matches(r,queue)||r.spotLightChoice.rerolls<=0)return false;
        int index=r.spotLightChoice.candidates.indexOf(selected),cost=cost(r);
        if(index<0||r.gold<cost||pool(r,e.data()).isEmpty())return false;
        int next=roll(r,e.data());if(cost==0)r.spotLightFreeUsed=Math.addExact(r.spotLightFreeUsed,1);else{r.gold-=cost;GridFightInvestments.spent(r,cost);}
        r.spotLightChoice.candidates.set(index,next);r.spotLightChoice.rerolls--;
        for(int id:r.investments){var rule=GridFightInvestments.economy(id);if(rule!=null&&"SpotLightReroll".equals(rule.get("kind").getAsString()))GridFightInvestments.numericGrant(r,e,id,3,GridFightInvestments.value(e,id,rule,"reward"));}
        return true;
    }
    static boolean cancel(Run r,int queue){
        if(!matches(r,queue)||r.spotLightChoice.target==0||r.spotLightReplaceUsed<=0)return false;
        // Explicit M7H compatibility: cancellation refunds the replacement, but never paid rerolls.
        r.spotLightReplaceUsed--;close(r);return true;
    }
    private static void close(Run r){r.spotLightChoice=null;r.phase=PREPARING;r.queue=Math.addExact(r.queue,1);}
    static boolean supported(Run r,GridFightEngine e,int id,JsonObject rule){
        if(!enabled(r))return false;
        return switch(rule.get("kind").getAsString()){
            case "SpotLightCharges"->GridFightInvestments.value(e,id,rule,"replace")>0&&GridFightInvestments.value(e,id,rule,"free")>=0;
            case "SpotLightReroll"->GridFightInvestments.value(e,id,rule,"reward")>0&&GridFightInvestments.value(e,id,rule,"free")>0;
            case "SpotLightInvalidate"->r.spotLights.stream().anyMatch(GridFightSpotLights::active);
            default->false;
        };
    }
    static void investment(Run r,GridFightEngine e,int id,JsonObject rule){
        if(!supported(r,e,id,rule))throw new IllegalArgumentException("Unavailable Spotlight investment");
        switch(rule.get("kind").getAsString()){
            case "SpotLightCharges"->{r.spotLightReplaceTotal=Math.addExact(r.spotLightReplaceTotal,GridFightInvestments.value(e,id,rule,"replace"));r.spotLightFreeTotal=Math.addExact(r.spotLightFreeTotal,GridFightInvestments.value(e,id,rule,"free"));}
            case "SpotLightReroll"->r.spotLightFreeTotal=Math.addExact(r.spotLightFreeTotal,GridFightInvestments.value(e,id,rule,"free"));
            case "SpotLightInvalidate"->{for(var s:r.spotLights)if(active(s)){s.disabled=true;r.spotLightReplaceTotal=Math.addExact(r.spotLightReplaceTotal,1);}}
            default->throw new IllegalArgumentException("Unknown Spotlight investment");
        }
    }
    static FMBACDOFCAL entry(SpotLight s){return FMBACDOFCAL.newInstance().setUniqueId(s.id).setIHHNLLAJAGB(s.spotLightId).setRoleId(s.roleId).setMDNAGANGNKK(s.roleUniqueId).setELBPNDIENDL(!active(s));}
    static GNOBLNOCEHA state(Run r){
        var p=GNOBLNOCEHA.newInstance().setGAACGAMLFDN(r.spotLightReplaceTotal).setGLKHAHHNPPA(r.spotLightReplaceUsed).setGOIIFKKGGBJ(r.spotLightFreeTotal).setJGEHHFCJOCL(r.spotLightFreeUsed);
        for(var s:r.spotLights)p.addFNNEPMAPOOF(entry(s));return p;
    }
    static BDLBHJGNCFM pending(Run r){
        var choice=r.spotLightChoice;if(choice==null)throw new IllegalStateException("Missing saved Spotlight choice");
        var p=BDLBHJGNCFM.newInstance().setGFGJOKJGGCO(choice.target).setACKOKJBBPKH(choice.target==0).setGFJDGNKAOFK(cost(r)).setDOAHJPPPMGM(choice.rerolls);
        for(int id:choice.candidates)p.getMutableHPKFKBKOADP().next().setIHHNLLAJAGB(id);return p;
    }
    static void transition(GridFightSyncResultData result,Run before,Run after,GridFightEngine e){
        if(after.spotLightPolicyVersion!=1)return;
        for(var s:after.spotLights){var old=before.spotLights.stream().filter(x->x.id==s.id).findFirst().orElse(null);if(old==null)result.getMutableUpdateDynamicList().next().setPHNKDPMDONM(entry(s));else if(!Arrays.equals(entry(old).toByteArray(),entry(s).toByteArray()))result.getMutableUpdateDynamicList().next().setDEHEDLNDGND(entry(s));}
        if(before.spotLightReplaceTotal!=after.spotLightReplaceTotal||before.spotLightReplaceUsed!=after.spotLightReplaceUsed)result.getMutableUpdateDynamicList().next().getMutableJNIGCDNHHLK().setGAACGAMLFDN(after.spotLightReplaceTotal).setGLKHAHHNPPA(after.spotLightReplaceUsed);
        if(before.spotLightFreeTotal!=after.spotLightFreeTotal||before.spotLightFreeUsed!=after.spotLightFreeUsed)result.getMutableUpdateDynamicList().next().getMutableDPJKDMKADCD().setGOIIFKKGGBJ(after.spotLightFreeTotal).setJGEHHFCJOCL(after.spotLightFreeUsed);
        for(var node:e.route(after))if(nodePending(before,e,node)!=nodePending(after,e,node)){
            var route=result.getMutableUpdateDynamicList().next().getMutableKBHOBGHKIBA().getMutableDBIIPEEDBHI().setDCAHJELNJNP(node.chapter()).setSectionId(node.section());
            var param=route.getMutableParam().setStageId(node.stageId()).setIFIIOIIKJHO(node.penalty()).setPFEMDGNFHNH(node.augment()).setPICMDONCKCO(node.basicGold()).setNodeType(e.data().nodeType(node)).setHPNNLMBHOPF(nodePending(after,e,node));for(int v:node.parameters())param.addParamList(v);
        }
    }
}
