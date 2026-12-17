package emu.lunarcore.game.gridfight;

import java.io.InputStreamReader;import java.nio.charset.StandardCharsets;import java.util.*;import com.google.gson.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Atomic orb rewards: complete primary bonus graphs or an explicitly pinned M7H compatibility recipe. */
final class GridFightRewards {
    private GridFightRewards() {}
    private static final Gson JSON=new Gson();
    private static final JsonObject POLICY=load("m7h-orb-policy-v1.json","m7h_445ac346_orbs_v1");
    private static final JsonObject STRATEGIES=load("m7h-immediate-strategies-v1.json","m7h_445ac346_full_immediate_strategies_v1");
    private static JsonObject load(String file,String id){var stream=GridFightRewards.class.getResourceAsStream("/gridfight4752/"+file);if(stream==null)throw new IllegalStateException("Missing pinned GridFight reward policy:"+file);try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){var data=JsonParser.parseReader(reader).getAsJsonObject();if(!id.equals(data.get("policyId").getAsString()))throw new IllegalArgumentException("Unknown reward policy");return data;}catch(Exception error){throw new IllegalStateException("Invalid pinned GridFight reward policy",error);}}
    record Drop(int type,int itemId,int num,int star) {}
    record Application(int uniqueId,int orbId,List<Drop> drops) {}
    static Set<Integer> strategyIds(){return STRATEGIES.getAsJsonObject("strategies").keySet().stream().map(Integer::parseInt).collect(java.util.stream.Collectors.toUnmodifiableSet());}
    static boolean strategy(Run run,GridFightEngine engine,int id,boolean commit){
        var recipe=STRATEGIES.getAsJsonObject("strategies").getAsJsonArray(Integer.toString(id));if(recipe==null)return false;var candidate=JSON.fromJson(JSON.toJson(run),Run.class);var rewards=new ArrayList<Drop>();
        try{for(var entry:recipe){var row=entry.getAsJsonObject();if(!materialize(engine.data(),candidate,row.get("BonusType").getAsString(),ints(row,"BonusTypeParamList"),number(row,"Value"),rewards))return false;}if(!apply(candidate,engine,rewards))return false;}catch(ArithmeticException invalid){return false;}
        if(commit)copyRewardState(candidate,run);return true;
    }
    static void copyRewardState(Run candidate,Run run){run.trailblaze=candidate.trailblaze;run.diceBindings=candidate.diceBindings;run.randomState=candidate.randomState;run.nextRoleId=candidate.nextRoleId;run.gold=candidate.gold;run.exp=candidate.exp;run.level=candidate.level;run.freeShopRefreshes=candidate.freeShopRefreshes;run.roles=candidate.roles;run.equipment=candidate.equipment;run.orbs=candidate.orbs;run.consumables=candidate.consumables;run.forges=candidate.forges;run.roleForges=candidate.roleForges;run.shop=candidate.shop;run.investmentStates=candidate.investmentStates;run.pendingInvestmentGrants=candidate.pendingInvestmentGrants;run.investmentPolicyVersion=candidate.investmentPolicyVersion;run.investmentEffects.addAll(candidate.investmentEffects);}
    static List<Application> open(Run run,GridFightEngine engine,List<Integer> ids,boolean all){
        return open(run,engine,ids,all,(state,application)->{});
    }
    /** Observe each scratch-state application so its native reward deltas retain the originating orb. */
    static List<Application> open(Run run,GridFightEngine engine,List<Integer> ids,boolean all,java.util.function.BiConsumer<Run,Application> observer){
        if(!GridFightEquipment.ready(run)||ids.size()>128||new HashSet<>(ids).size()!=ids.size())return List.of();
        var selected=all?List.copyOf(run.orbs):ids.stream().map(id->run.orbs.stream().filter(o->o.id==id).findFirst().orElse(null)).toList();
        if(selected.isEmpty()||selected.size()>128||selected.stream().anyMatch(Objects::isNull))return List.of();
        var candidate=JSON.fromJson(JSON.toJson(run),Run.class);var applications=new ArrayList<Application>();
        try{
            for(var orb:selected){
                // Resolve on scratch state: an unknown recipe never consumes an orb or random draw.
                var random=new Run();random.randomState=candidate.randomState;var rewards=resolveOrb(orb.itemId,random,engine.data());
                if(rewards==null||rewards.isEmpty()){if(all)continue;return List.of();}
                candidate.randomState=random.randomState;
                int previousLevel=candidate.level;candidate.deferInvestmentLevels=true;
                try{if(!apply(candidate,engine,rewards))return List.of();}finally{candidate.deferInvestmentLevels=false;}
                candidate.orbs.removeIf(o->o.id==orb.id);
                // TopazMiner (302101): 50% chance for 1-tier lower orb + 3% chance for Prismatic orb.
                int minerChance=GridFightInvestmentHooks.topazMinerChance(candidate,engine);
                if(minerChance>0){
                    var orbCfg=engine.data().orbs.get(orb.itemId);
                    String orbType=orbCfg!=null&&orbCfg.has("Type")?orbCfg.get("Type").getAsString():"";
                    int lowerOrb=switch(orbType){case "Colorful"->305;case "Glod"->204;case "Blue"->102;default->0;};
                    if(lowerOrb!=0&&GridFightEngine.next(candidate,100)<minerChance){var spawned=new Orb();spawned.id=candidate.nextRoleId;candidate.nextRoleId=Math.addExact(candidate.nextRoleId,1);spawned.itemId=lowerOrb;candidate.orbs.add(spawned);}
                    if(GridFightEngine.next(candidate,100)<3){var prism=new Orb();prism.id=candidate.nextRoleId;candidate.nextRoleId=Math.addExact(candidate.nextRoleId,1);prism.itemId=121009;candidate.orbs.add(prism);}
                }
                // Finish this orb's own reward before its level-up investments, so the client can
                // attribute two separate earned sources without repeating or losing the orb removal.
                if(candidate.level!=previousLevel){GridFightInvestments.levelChanged(candidate,engine);GridFightInvestmentHooks.levelChanged(candidate,engine,previousLevel);}
                GridFightInvestments.drain(candidate,engine);
                var application=new Application(orb.id,orb.itemId,List.copyOf(rewards));applications.add(application);observer.accept(candidate,application);
            }
        }catch(ArithmeticException|IllegalArgumentException invalid){return List.of();}
        if(applications.isEmpty())return List.of();
        copyRewardState(candidate,run);return List.copyOf(applications);
    }
    /** All alternative configured recipes must resolve before a strategy can offer this orb. */
    static boolean resolvableOrb(GridFightCatalog c,int id){
        id=GridFightLootOrbs.recipeAlias(id);
        var configured=POLICY.getAsJsonObject("OrbRewards").getAsJsonObject(Integer.toString(id));
        if(configured==null){var random=new Run();random.randomState=1;var rewards=resolveOrb(id,random,c);return rewards!=null&&!rewards.isEmpty();}
        var options=configured.getAsJsonObject("Rewards");if(options.size()==0)return false;
        for(var option:options.entrySet()){
            var random=new Run();random.randomState=1;var result=new ArrayList<Drop>();
            for(var entry:option.getValue().getAsJsonArray()){var row=entry.getAsJsonObject();if(!materialize(c,random,row.get("BonusType").getAsString(),ints(row,"BonusTypeParamList"),number(row,"Value"),result))return false;}
            if(result.isEmpty())return false;
        }return true;
    }
    private static List<Drop> resolveOrb(int id,Run random,GridFightCatalog c){
        id=GridFightLootOrbs.recipeAlias(id);
        var configured=POLICY.getAsJsonObject("OrbRewards").getAsJsonObject(Integer.toString(id));
        if(configured!=null){var options=configured.getAsJsonObject("Rewards").entrySet().stream().sorted(Map.Entry.comparingByKey()).toList();if(options.isEmpty())return null;var selected=options.get(GridFightEngine.next(random,options.size())).getValue().getAsJsonArray();var result=new ArrayList<Drop>();for(var entry:selected){var row=entry.getAsJsonObject();if(!materialize(c,random,row.get("BonusType").getAsString(),ints(row,"BonusTypeParamList"),number(row,"Value"),result))return null;}return result;}
        var orb=c.orbs.get(id);if(orb==null)return null;var result=new ArrayList<Drop>();return bonus(c,random,number(orb,"BonusID"),1,new HashSet<>(),result)?result:null;
    }
    private static boolean bonus(GridFightCatalog c,Run random,int id,int multiplier,Set<Integer> resolving,List<Drop> result){
        if(multiplier<=0||!resolving.add(id)||resolving.size()>24)return false;
        try{var combined=c.bonusCombined.get(id);if(combined!=null){var list=ints(combined,"CombinationBonusList");var counts=ints(combined,"BonusNumberList");if(list.isEmpty()||list.size()!=counts.size())return false;for(int i=0;i<list.size();i++){long amount=(long)multiplier*counts.get(i);if(amount%10000!=0||amount/10000>Integer.MAX_VALUE||!bonus(c,random,list.get(i),(int)(amount/10000),resolving,result))return false;}return true;}
            var basic=c.bonusBasic.get(id);if(basic==null)return false;var params=ints(basic,"BonusTypeParamList");if(params.isEmpty()&&number(basic,"BonusTypeParam")!=0)params=List.of(number(basic,"BonusTypeParam"));return materialize(c,random,basic.get("BonusType").getAsString(),params,multiplier,result);
        }finally{resolving.remove(id);}
    }
    static boolean materialize(GridFightCatalog c,Run random,String kind,List<Integer> params,int count,List<Drop> result){
        // Refresh is one scalar credit, not count individual objects (301701 grants 9999).
        // Keep the allocation bound for equipment, roles, orbs and other reward recipes.
        if(count<=0||count>("Refresh".equals(kind)?10000:128))return false;int first=params.isEmpty()?0:params.getFirst(),star=params.size()>1?params.get(1):1;
        switch(kind){
            case "Gold"->result.add(new Drop(1,0,count,0));
            case "Exp"->result.add(new Drop(2,0,count,0));
            case "Refresh"->result.add(new Drop(3,0,count,0));
            case "SpecificAvatar"->{int role=c.rolePool.contains(first)?first:c.rolePool.stream().filter(id->number(c.roles.get(id),"AvatarID")==first).findFirst().orElse(0);if(role==0||!c.roleStars.containsKey(role*16+star))return false;result.add(new Drop(4,role,count,star));}
            case "RandomAvatar"->{var pool=c.rolePool.stream().filter(id->number(c.roles.get(id),"Rarity")==first&&c.roleStars.containsKey(id*16+star)).toList();if(pool.isEmpty())return false;for(int i=0;i<count;i++)result.add(new Drop(4,pool.get(GridFightEngine.next(random,pool.size())),1,star));}
            case "Item"->{if(!validItem(c,first))return false;result.add(new Drop(5,first,count,0));}
            case "Orb"->{if(!c.orbs.containsKey(first)&&!POLICY.getAsJsonObject("OrbRewards").has(Integer.toString(first)))return false;result.add(new Drop(6,first,count,0));}
            case "RandomEquipByCategory"->{var name=POLICY.getAsJsonObject("equipmentCategories").get(Integer.toString(first));if(name==null)return false;var pool=c.equipment.values().stream().filter(row->row.get("EquipCategory").getAsString().equals(name.getAsString())).map(row->number(row,"ID")).filter(c.seasonEquipmentIds::contains).sorted().toList();if(pool.isEmpty())return false;for(int i=0;i<count;i++)result.add(new Drop(5,pool.get(GridFightEngine.next(random,pool.size())),1,0));}
            default->{return false;}
        }return true;
    }
    static boolean validItem(GridFightCatalog c,int id){return c.seasonEquipmentIds.contains(id)||c.consumables.containsKey(id)||GridFightRoleForges.supported(c,id)||c.forges.containsKey(id)&&"Equip".equals(c.forges.get(id).get("FuncType").getAsString());}
    static boolean apply(Run r,GridFightEngine e,List<Drop> drops){var c=e.data();for(var drop:drops)switch(drop.type){
        case 1->r.gold=Math.addExact(r.gold,drop.num);
        case 2->e.addExp(r,drop.num);
        case 3->r.freeShopRefreshes=Math.addExact(r.freeShopRefreshes,drop.num);
        case 4->{for(int i=0;i<drop.num;i++)if(!e.acquireRole(r,drop.itemId,drop.star))return false;}
        case 5->{for(int i=0;i<drop.num;i++){
            if(c.seasonEquipmentIds.contains(drop.itemId)){GridFightEquipment.award(r,e,drop.itemId);}
            else if(c.consumables.containsKey(drop.itemId)){var config=c.consumables.get(drop.itemId);var item=config.get("IfStack").getAsBoolean()?r.consumables.stream().filter(x->x.itemId==drop.itemId).findFirst().orElse(null):null;if(item==null){item=new Consumable();item.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);item.itemId=drop.itemId;r.consumables.add(item);}item.count=Math.addExact(item.count,1);}
            else if(GridFightRoleForges.supported(c,drop.itemId)){r.roleForges.add(GridFightRoleForges.roll(r,c,drop.itemId,0));}
            else{var config=c.forges.get(drop.itemId);if(config==null||!"Equip".equals(config.get("FuncType").getAsString()))return false;var category=config.get("EquipCategory").getAsString();var pool=c.equipment.values().stream().filter(x->x.get("EquipCategory").getAsString().equals(category)).map(x->number(x,"ID")).filter(c.seasonEquipmentIds::contains).sorted().collect(java.util.stream.Collectors.toCollection(ArrayList::new));int count=number(config,"EquipNum"),position=e.freeBench(r);if(count<=0||pool.size()<count||position==0)return false;var forge=new Forge();forge.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);forge.itemId=drop.itemId;forge.position=position;for(int j=0;j<count;j++)forge.choices.add(pool.remove(GridFightEngine.next(r,pool.size())));r.forges.add(forge);}
        }}
        case 6->{for(int i=0;i<drop.num;i++){var orb=new Orb();orb.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);orb.itemId=drop.itemId;r.orbs.add(orb);}}
        default->{return false;}
    }return true;}
}
