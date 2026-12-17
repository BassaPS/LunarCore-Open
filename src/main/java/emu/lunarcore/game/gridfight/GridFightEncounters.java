package emu.lunarcore.game.gridfight;

import java.io.InputStreamReader;import java.nio.charset.StandardCharsets;import java.util.*;
import com.google.gson.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Primary encounter structure plus an explicitly versioned M7H-private estimated reward policy. */
final class GridFightEncounters {
    private static final JsonObject LEGACY=loadPolicy("v1","m7h_445ac346_supported_encounters_v1");
    private static final JsonObject POLICY=loadPolicy("v2","m7h_445ac346_supported_encounters_v2");
    private static JsonObject loadPolicy(String version,String expected){
        var stream=GridFightEncounters.class.getResourceAsStream("/gridfight4752/m7h-encounter-policy-"+version+".json");
        if(stream==null)throw new IllegalStateException("Missing versioned M7H encounter policy");
        try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){var policy=JsonParser.parseReader(reader).getAsJsonObject();
            if(!expected.equals(policy.get("policyId").getAsString()))throw new IllegalStateException("Unknown encounter policy");return policy;
        }catch(Exception error){throw new IllegalStateException("Invalid M7H encounter policy",error);}
    }
    record Prepared(Encounter encounter,long randomState) {}
    private static JsonObject policy(Encounter encounter){
        if(encounter==null)return null;
        for(var policy:List.of(LEGACY,POLICY))if(policy.get("policyId").getAsString().equals(encounter.policyId))return policy;
        return null;
    }
    static Prepared prepare(Run run,GridFightEngine engine,int rerolls){
        var c=engine.data();var node=engine.node(run);if(node==null||!"EliteBranch".equals(node.type())||node.parameters().isEmpty()||run.campIds.isEmpty())return null;
        int group=node.parameters().getFirst();var rules=c.binaryRules.values().stream().filter(r->number(r,"ID")/100==group&&number(r,"Quality")>=1&&number(r,"Quality")<=4).sorted(Comparator.comparingInt(r->number(r,"Quality"))).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if(rules.size()!=4)return null;
        var random=new Run();random.randomState=run.randomState;var picked=new ArrayList<JsonObject>();
        if(GridFightInvestmentHooks.has(run,"EncounterExtremes")){picked.add(rules.getFirst());picked.add(rules.getLast());}
        else for(int i=0;i<2;i++)picked.add(rules.remove(GridFightEngine.next(random,rules.size())));
        picked.sort(Comparator.comparingInt(r->number(r,"Quality")));
        int camp=run.campIds.get(GridFightEngine.next(random,run.campIds.size()));var campRow=c.camps.get(camp);if(campRow==null)return null;
        var ordinary=ints(campRow,"MonsterList").stream().filter(id->number(c.monsters.get(id),"MonsterTier")==2).toList();
        var elite=ints(campRow,"MonsterList").stream().filter(id->number(c.monsters.get(id),"MonsterTier")==3).toList();
        if(ordinary.isEmpty())ordinary=ints(campRow,"MonsterList").stream().filter(id->c.monsters.containsKey(id)&&number(c.monsters.get(id),"MonsterTier")<3).toList();if(ordinary.isEmpty())return null;
        var encounter=new Encounter();encounter.node=run.node;encounter.rerolls=rerolls;encounter.policyId=POLICY.get("policyId").getAsString();
        for(int id:run.investments){var rule=GridFightInvestments.economy(id);if(rule!=null&&"EncounterUpgrade".equals(rule.get("kind").getAsString()))encounter.rewardUpgrade=Math.max(encounter.rewardUpgrade,GridFightInvestments.value(engine,id,rule,"tiers"));}
        if(encounter.rewardUpgrade<0||encounter.rewardUpgrade>1)return null;
        for(var rule:picked){
            var option=new EncounterOption();option.id=encounter.options.size()+1;option.encounterId=number(rule,"ID");option.quality=number(rule,"Quality");option.campId=camp;
            option.penaltyRuleId=91000+node.chapter()*100+10+option.quality;if(!c.penalties.containsKey(option.penaltyRuleId))return null;
            int diffRule=number(c.divisionStages.get(run.divisionId),"BinaryNodeDiffAddRule");var diff=c.binaryDifficulty.get(diffRule*8+option.quality);
            if(diffRule!=0&&diff==null)return null;option.difficultyAdd=diffRule==0?0:number(diff,"EnemyDifficultyAddValue");
            var profile=GridFightBattlePlans.encounterProfile();int minimum=number(profile,"MinimumMonsterCount"),maximum=number(profile,"MaximumMonsterCount"),maxStar=number(profile,"MaxRoleStar");if(minimum<=0||maximum<minimum)return null;
            var wave=new Wave();wave.id=1;wave.formationId=number(profile,"MaxActiveMonsterCount");int count=minimum+GridFightEngine.next(random,maximum-minimum+1),eliteCount=elite.isEmpty()?0:Math.min(3,2+(option.quality-1)/2);
            for(int i=0;i<count;i++){var pool=i<eliteCount?elite:ordinary;var monster=new Monster();monster.id=pool.get(GridFightEngine.next(random,pool.size()));monster.star=i<eliteCount?Math.min(2,maxStar):1;if(i<3)monster.star=Math.min(maxStar,2+i/2);wave.monsters.add(monster);}
            for(int i=wave.monsters.size()-1;i>0;i--)Collections.swap(wave.monsters,i,GridFightEngine.next(random,i+1));option.waves.add(wave);
            int tier=Math.min(4,option.quality+encounter.rewardUpgrade);
            if(!rollReward(option,random,c,node.chapter(),tier,false))return null;
            if(option.quality==4&&encounter.rewardUpgrade>0&&!rollReward(option,random,c,node.chapter(),4,true))return null;
            encounter.options.add(option);
        }
        return new Prepared(encounter,random.randomState);
    }
    private static boolean rollReward(EncounterOption option,Run random,GridFightCatalog c,int chapter,int tier,boolean extra){
        var recipes=new ArrayList<JsonObject>();for(var row:POLICY.getAsJsonObject("tiers").getAsJsonArray(Integer.toString(tier))){var recipe=row.getAsJsonObject();if(recipe.has("disabled")&&recipe.get("disabled").getAsBoolean())continue;
            if(extra&&option.rewards.stream().anyMatch(reward->reward.itemId==number(recipe,"itemId")))continue;recipes.add(recipe);}
        if(recipes.isEmpty())return false;var recipe=recipes.get(GridFightEngine.next(random,recipes.size()));String kind=recipe.get("kind").getAsString();int num=number(recipe,"amount")+number(recipe,"chapterMultiplier")*chapter;if(num<=0)return false;
        int type=switch(kind){case "Coin"->1;case "Exp"->2;case "Refresh"->3;case "Equipment","Forge"->5;default->0;};if(type==0)return false;
        if("Forge".equals(kind)){
            int id=number(recipe,"itemId");var forge=c.forges.get(id);if(forge==null||num!=1||!"Equip".equals(forge.get("FuncType").getAsString()))return false;
            var pool=c.seasonEquipmentIds.stream().filter(candidate->c.equipment.get(candidate).get("EquipCategory").getAsString().equals(forge.get("EquipCategory").getAsString())).sorted().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            int count=number(forge,"EquipNum");if(count<=0||count>pool.size())return false;
            var reward=new EncounterReward();reward.type=5;reward.itemId=id;reward.num=1;
            for(int i=0;i<count;i++)reward.choices.add(pool.remove(GridFightEngine.next(random,pool.size())));
            option.rewards.add(reward);return true;
        }
        if(type==5){var pool=recipe.has("itemId")?List.of(number(recipe,"itemId")):c.equipment.values().stream().filter(r->r.get("EquipCategory").getAsString().equals(recipe.get("category").getAsString())).map(r->number(r,"ID")).filter(c.seasonEquipmentIds::contains).sorted().toList();
            if(pool.isEmpty())return false;for(int i=0;i<num;i++){int id=pool.get(GridFightEngine.next(random,pool.size()));if(!c.equipment.containsKey(id)||!c.seasonEquipmentIds.contains(id))return false;var reward=new EncounterReward();reward.type=5;reward.itemId=id;reward.num=1;option.rewards.add(reward);}}
        else{var reward=new EncounterReward();reward.type=type;reward.num=num;option.rewards.add(reward);}return true;
    }
    static EncounterOption selected(Run run){return run==null||run.encounter==null||run.encounter.node!=run.node||run.encounter.options==null?null:run.encounter.options.stream().filter(o->o!=null&&o.id==run.encounter.selectedId).findFirst().orElse(null);}
    static boolean valid(Run run,GridFightEngine engine){
        if(run==null)return false;var encounter=run.encounter;var node=engine.node(run);
        var savedPolicy=policy(encounter);
        if(encounter==null||savedPolicy==null||node==null||!"EliteBranch".equals(node.type())||node.parameters().isEmpty()||encounter.node!=run.node||encounter.options==null||encounter.options.size()!=2||encounter.rerolls<0||encounter.rerolls>1||encounter.selectedId<0||encounter.selectedId>2||encounter.rewardGranted&&encounter.selectedId==0)return false;
        if(encounter.rewardUpgrade<0||encounter.rewardUpgrade>1||savedPolicy==LEGACY&&encounter.rewardUpgrade!=0)return false;
        var c=engine.data();int previousQuality=0;
        for(int i=0;i<2;i++){var option=encounter.options.get(i);if(option==null||option.id!=i+1||option.quality<=previousQuality||option.quality>4||option.encounterId!=node.parameters().getFirst()*100+option.quality||!c.binaryRules.containsKey(option.encounterId)||number(c.binaryRules.get(option.encounterId),"Quality")!=option.quality||option.penaltyRuleId!=91000+node.chapter()*100+10+option.quality||!c.penalties.containsKey(option.penaltyRuleId)||option.rewards==null||option.rewards.isEmpty()||option.waves==null||option.waves.size()!=1)return false;
            previousQuality=option.quality;int diffRule=number(c.divisionStages.get(run.divisionId),"BinaryNodeDiffAddRule");var diff=c.binaryDifficulty.get(diffRule*8+option.quality);
            if(diffRule!=0&&diff==null||option.difficultyAdd!=(diffRule==0?0:number(diff,"EnemyDifficultyAddValue")))return false;
            var camp=c.camps.get(option.campId);if(camp==null||!run.campIds.contains(option.campId)||i>0&&option.campId!=encounter.options.getFirst().campId)return false;
            var profile=GridFightBattlePlans.encounterProfile();for(var wave:option.waves){if(wave==null||wave.id!=1||wave.formationId!=number(profile,"MaxActiveMonsterCount")||wave.monsters==null||wave.monsters.size()<number(profile,"MinimumMonsterCount")||wave.monsters.size()>number(profile,"MaximumMonsterCount"))return false;
                for(var monster:wave.monsters)if(monster==null||!c.monsters.containsKey(monster.id)||!ints(camp,"MonsterList").contains(monster.id)||monster.star<1||monster.star>number(profile,"MaxRoleStar")||monster.orbIds==null||!monster.orbIds.isEmpty())return false;}
            int tier=Math.min(4,option.quality+encounter.rewardUpgrade);
            if(option.quality==4&&encounter.rewardUpgrade>0){
                if(option.rewards.size()!=2||option.rewards.getFirst()==null||option.rewards.getLast()==null||option.rewards.getFirst().itemId==option.rewards.getLast().itemId)return false;
                for(var reward:option.rewards)if(!validReward(List.of(reward),c,node.chapter(),tier,savedPolicy))return false;
            }else if(!validReward(option.rewards,c,node.chapter(),tier,savedPolicy))return false;
        }return true;
    }
    private static boolean validReward(List<EncounterReward> rewards,GridFightCatalog c,int chapter,int tier,JsonObject policy){
        for(var entry:policy.getAsJsonObject("tiers").getAsJsonArray(Integer.toString(tier))){var recipe=entry.getAsJsonObject();if(recipe.has("disabled")&&recipe.get("disabled").getAsBoolean())continue;
            String kind=recipe.get("kind").getAsString();int type=switch(kind){case "Coin"->1;case "Exp"->2;case "Refresh"->3;case "Equipment","Forge"->5;default->0;};int amount=number(recipe,"amount")+number(recipe,"chapterMultiplier")*chapter;
            if(type==0||rewards.size()!=(type==5?amount:1))continue;boolean match=true;
            for(var reward:rewards){if(reward==null||reward.type!=type||reward.num!=(type==5?1:amount)||reward.choices==null){match=false;break;}
                if("Forge".equals(kind)){
                    var forge=c.forges.get(reward.itemId);
                    if(reward.itemId!=number(recipe,"itemId")||forge==null||!"Equip".equals(forge.get("FuncType").getAsString())||reward.choices.size()!=number(forge,"EquipNum")||new HashSet<>(reward.choices).size()!=reward.choices.size()||reward.choices.stream().anyMatch(id->!c.seasonEquipmentIds.contains(id)||!c.equipment.get(id).get("EquipCategory").getAsString().equals(forge.get("EquipCategory").getAsString()))){match=false;break;}
                    continue;
                }
                if(!reward.choices.isEmpty()){match=false;break;}
                if(type!=5){if(reward.itemId!=0){match=false;break;}}
                else{var item=c.equipment.get(reward.itemId);if(item==null||!c.seasonEquipmentIds.contains(reward.itemId)||recipe.has("itemId")&&reward.itemId!=number(recipe,"itemId")||recipe.has("category")&&!item.get("EquipCategory").getAsString().equals(recipe.get("category").getAsString())){match=false;break;}}
            }if(match)return true;
        }return false;
    }
    static int penalty(Run run,GridFightEngine engine){var selected=selected(run);return selected==null?engine.node(run).penalty():selected.penaltyRuleId;}
    static int difficulty(Run run,GridFightEngine engine){return difficulty(run,engine,selected(run));}
    static int difficulty(Run run,GridFightEngine engine,EncounterOption option){return GridFightInvestmentHooks.difficulty(run,engine,Math.addExact(run.baseEnemyDifficulty,option==null?0:option.difficultyAdd));}
    static List<EncounterReward> rewards(Run run,GridFightEngine engine,EncounterOption option){
        int multiplier=GridFightInvestmentHooks.multiplier(run,engine,"EncounterMultiplier");
        var result=new ArrayList<EncounterReward>();for(var original:option.rewards){var reward=new EncounterReward();reward.type=original.type;reward.itemId=original.itemId;reward.num=Math.multiplyExact(original.num,multiplier);reward.choices=new ArrayList<>(original.choices);result.add(reward);}return result;
    }
    static boolean canGrant(Run run,GridFightEngine engine,EncounterOption option){
        try{var check=GridFightInvestments.copy(run);check.encounter.rewardGranted=false;
            check.investments=new ArrayList<>(run.investments);
            int maxStreak=Math.multiplyExact(engine.data().victoryBonuses.values().stream().mapToInt(row->number(row,"GoldBonus")).max().orElse(0),GridFightInvestmentHooks.multiplier(run,engine,"StreakMultiplier"));
            check.gold=Math.addExact(check.gold,Math.addExact(engine.node(run).basicGold(),Math.addExact(engine.data().constant("GridFight_GainInterestMax"),maxStreak)));
            engine.addExp(check,engine.data().constant("GridFight_GainExpWhenWaveEnd"));grant(check,engine,option);return true;
        }catch(ArithmeticException error){return false;}
    }
    static void grant(Run run,GridFightEngine engine,EncounterOption option){
        if(run.encounter.rewardGranted)return;
        var next=GridFightInvestments.copy(run);var receipt=new InvestmentGrant();
        for(var reward:rewards(run,engine,option)){
            int count=reward.type==5?reward.num:1;
            for(int i=0;i<count;i++){var drop=new InvestmentDrop();drop.type=reward.type;drop.itemId=reward.itemId;drop.num=reward.type==5?1:reward.num;drop.choices=new ArrayList<>(reward.choices);receipt.drops.add(drop);}
        }
        next.pendingInvestmentGrants.add(receipt);GridFightInvestments.drain(next,engine);
        GridFightRewards.copyRewardState(next,run);run.encounter.rewardGranted=true;
    }
}
