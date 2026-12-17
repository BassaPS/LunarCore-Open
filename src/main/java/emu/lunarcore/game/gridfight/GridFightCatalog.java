package emu.lunarcore.game.gridfight;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import emu.lunarcore.LunarCore;

/** Lazily shared, immutable seasonal board tables. No normal AvatarExcel requirement for fake roles. */
public final class GridFightCatalog {
    private static final class Holder {
        static final GridFightCatalog INSTANCE = load(Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput"));
    }
    public static GridFightCatalog get() { return Holder.INSTANCE; }
    public final int season, subSeason, moduleId, routeId, defaultContextTemplateId;
    public final int offeringId, offeringMaxLevel;
    public final List<JsonObject> offeringLevels;
    public final Map<String, String> constants;
    public final Map<Integer, JsonObject> roles, levels, prices, divisions, divisionStages, penalties, tutorials;
    public final Map<Integer, JsonObject> monsters, camps, portals, augments, roleStars;
    public final Map<Integer,Map<String,Integer>> investmentDifficulty;
    public final Map<Integer, JsonObject> traits;
    public final Map<Integer, JsonObject> trailblazeGoods;
    public final List<JsonObject> traitLayers;
    public final List<JsonObject> traitEffectLayers;
    public final List<JsonObject> tutorialNodes;
    public final Set<Integer> tutorialUnlockQuests;
    public final Map<Integer, JsonObject> victoryBonuses, petPals, petPalEffects;
    public final Map<Integer, JsonObject> equipment;
    public final Map<String,Integer> equipmentCounts;
    public final Map<Integer, JsonObject> npcs, spotLights;
    public final Map<Integer, JsonObject> permanentTalents, seasonTalents, scoreRewards, projections;
    public final Map<Integer, JsonObject> binaryRules, binaryDifficulty;
    public final Map<Integer, JsonObject> consumables, forges, orbs, bonusBasic, bonusCombined, equipmentUpgrade;
    public final List<JsonObject> crafts;
    public final List<JsonObject> equipmentRecommendations;
    public final Map<Integer,JsonObject> settleRanks;
    public final List<JsonObject> seasonExpScores;
    public final List<Integer> initialEquipmentIds;
    public final Set<Integer> seasonEquipmentIds;
    public final List<Integer> basicEquipmentPool;
    public final Map<Integer, List<Node>> routes;
    public final List<Integer> rolePool;
    public final Set<Integer> seasonPortals, seasonAugments;

    public record Node(int chapter, int section, int templateId, int stageId, String type,
                       int penalty, int basicGold, int augment, List<Integer> parameters) {}

    public static GridFightCatalog load(Path excelDirectory) {
        try { return new GridFightCatalog(excelDirectory); }
        catch (IOException | RuntimeException e) { throw new IllegalStateException("Could not load current GridFight tables", e); }
    }

    private GridFightCatalog(Path path) throws IOException {
        var cv = new HashMap<String, String>();
        for (var row : rows(path, "GridFightConstValueCommonV2")) {
            cv.put(row.get("ConstValueName").getAsString(), row.getAsJsonObject("Value").get("Value").getAsString());
        }
        constants = Map.copyOf(cv);
        season = constant("GridFight_Season_ID"); subSeason = constant("GridFight_Sub_Season_ID");
        moduleId = rows(path, "GridFightSeasonModule").stream()
            .filter(r -> number(r,"SeasonID") == season && number(r,"SubSeasonID") == subSeason)
            .mapToInt(r -> number(r,"ActivityModuleID")).findFirst().orElseThrow();
        offeringId=rows(path,"GridFightSeasonModule").stream().filter(r->number(r,"SeasonID")==season&&number(r,"SubSeasonID")==subSeason).mapToInt(r->number(r,"OfferingID")).findFirst().orElseThrow();
        offeringMaxLevel=number(index(rows(path,"OfferingTypeConfig"),"ID").get(offeringId),"MaxLevel");
        offeringLevels=rows(path,"OfferingLevelConfig").stream().filter(r->number(r,"TypeID")==offeringId&&number(r,"Level")<=offeringMaxLevel).sorted(Comparator.comparingInt(r->number(r,"Level"))).toList();
        if(offeringMaxLevel<=0||offeringLevels.size()!=offeringMaxLevel)throw new IllegalArgumentException("GridFight offering levels incomplete");
        for(int i=0;i<offeringLevels.size();i++)if(number(offeringLevels.get(i),"Level")!=i+1||number(offeringLevels.get(i),"ItemCost")<=0)throw new IllegalArgumentException("GridFight offering level cost invalid");
        roles = index(rows(path,"GridFightRoleBasicInfo"),"ID");
        levels = index(rows(path,"GridFightPlayerLevel"),"PlayerLevel");
        prices = index(rows(path,"GridFightShopPrice"),"Rarity");
        divisions = index(rows(path,"GridFightDivisionInfo"),"ID");
        divisionStages = index(rows(path,"GridFightDivisionStage"),"DivisionID");
        penalties = index(rows(path,"GridFightPenaltyRule"),"ID");
        tutorials = index(rows(path,"GridFightTutorialStage"),"DivisionID");
        tutorialNodes = List.copyOf(rows(path,"GridFightTutorialStageNode"));
        // Only function gates backed by tutorial-stage objectives belong to the explicit skip policy.
        var unlocks=index(rows(path,"GridFightUnlock"),"UnlockID");var quests=index(rows(path,"QuestData"),"QuestID");var finishes=index(rows(path,"FinishWay"),"ID");var tutorialQuests=new HashSet<Integer>();
        for(var function:rows(path,"GridFightFuncManage")){
            var unlock=unlocks.get(number(function,"UnlockID"));if(unlock==null)continue;int questId=number(unlock,"QuestID");var quest=quests.get(questId);if(quest==null)continue;var finish=finishes.get(number(quest,"FinishWayID"));if(finish==null||!tutorials.containsKey(number(finish,"ParamInt1"))||number(finish,"Progress")!=1)continue;
            String type=finish.get("FinishType").getAsString();
            boolean tutorialStage="GridFightDivisionStageFinish".equals(type);
            boolean tutorialNode="GridFightNodeRoundBegin".equals(type)&&tutorialNodes.stream().anyMatch(node->number(node,"DivisionID")==number(finish,"ParamInt1")&&number(node,"ChapterID")==number(finish,"ParamInt2")&&number(node,"SectionID")==number(finish,"ParamInt3"));
            if(tutorialStage||tutorialNode)tutorialQuests.add(questId);
        }
        tutorialUnlockQuests=Set.copyOf(tutorialQuests);
        monsters = index(rows(path,"GridFightMonster"),"MonsterID");
        portals = index(rows(path,"GridFightPortalBuff"),"ID");
        augments = index(rows(path,"GridFightAugment"),"ID");
        var difficulty=new HashMap<Integer,Map<String,Integer>>();
        for(var row:rows(path,"GridFightAugmentMonster")){
            int level=number(row,"DivisionLevel"),amount=number(row,"EnemyDiffLvAdd");String quality=row.get("Quality").getAsString();
            if(amount<0||difficulty.computeIfAbsent(level,k->new HashMap<>()).putIfAbsent(quality,amount)!=null)throw new IllegalArgumentException("Invalid augment difficulty row");
        }
        var frozen=new HashMap<Integer,Map<String,Integer>>();difficulty.forEach((key,value)->frozen.put(key,Map.copyOf(value)));investmentDifficulty=Map.copyOf(frozen);
        traits = index(rows(path,"GridFightTraitBasicInfo"),"ID");
        trailblazeGoods = index(rows(path,"GridFightTrailblazeGoods"),"ID");
        traitLayers = List.copyOf(rows(path,"GridFightTraitLayer"));
        traitEffectLayers = List.copyOf(rows(path,"GridFightTraitEffectLayerPa"));
        victoryBonuses = index(rows(path,"GridFightVictoryBonus"),"VictoryCount");
        petPals = index(rows(path,"GridFightPetPal"),"ID");
        petPalEffects = index(rows(path,"GridFightPetPalEff"),"ID");
        equipment = index(rows(path,"GridFightEquipment"),"ID");
        var counts=new HashMap<String,Integer>();
        for(var row:rows(path,"GridFightEquipCategoryInfo")){
            int amount=number(row,"EquipCount");
            if(amount<0||counts.putIfAbsent(row.get("EquipCategory").getAsString(),amount)!=null)throw new IllegalArgumentException("Invalid equipment category count");
        }
        equipmentCounts=Map.copyOf(counts);
        npcs = index(rows(path,"GridFightNpcConfig"),"ID");
        spotLights = index(rows(path,"GridFightSpotLight"),"ID");
        permanentTalents = index(rows(path,"GridFightTalent"),"ID");
        seasonTalents = index(rows(path,"GridFightSeasonTalent"),"ID");
        scoreRewards = index(rows(path,"GridFightScoreReward"),"ScoreRank");
        projections = index(rows(path,"GridFightProjection"),"ID");
        GridFightSpotLights.validate(this);
        settleRanks=index(rows(path,"GridFightSettleRank"),"ID");
        seasonExpScores=List.copyOf(rows(path,"GridFightSeasonExpScore"));
        var initial=new ArrayList<Integer>();for(var id:JsonParser.parseString(constants.get("GridFight_PhainonEquipPreset")).getAsJsonArray()){if(!equipment.containsKey(id.getAsInt()))throw new IllegalArgumentException("Invalid configured initial equipment");initial.add(id.getAsInt());}initialEquipmentIds=List.copyOf(initial);
        binaryRules=index(rows(path,"GridFightBinaryNodeRule"),"ID");
        consumables=index(rows(path,"GridFightConsumables"),"ID");forges=index(rows(path,"GridFightForge"),"ID");orbs=index(rows(path,"GridFightOrb"),"OrbID");
        bonusBasic=index(rows(path,"GridFightBasicBonusPoolV2"),"BonusID");bonusCombined=index(rows(path,"GridFightCombinationBonus"),"BonusID");equipmentUpgrade=index(rows(path,"GridFightEquipUpgrade"),"PreID");
        var seasonCraftIds=rows(path,"GridFightSeasonCraft").stream().filter(row->number(row,"SeasonID")==season).map(row->number(row,"CraftID")).collect(java.util.stream.Collectors.toSet());
        crafts=rows(path,"GridFightCraftConfig").stream().filter(row->seasonCraftIds.contains(number(row,"CraftID"))).sorted(Comparator.comparingInt(row->number(row,"CraftID"))).toList();
        equipmentRecommendations=List.copyOf(rows(path,"GridFightRoleRecommendEquip"));
        var diff=new HashMap<Integer,JsonObject>();for(var row:rows(path,"GridFightBinaryDiffAddRule"))diff.put(number(row,"ID")*8+number(row,"Quality"),row);binaryDifficulty=Map.copyOf(diff);
        // Pinned M7H's context fallback for a run without an Elation selection. Native field7 is a template ID, not a version counter.
        // ID0 leaves a null client context list which prevents an old session from being disposed on GetData.
        var contextTemplates=index(rows(path,"GFTraitElationTemplate"),"ID");
        defaultContextTemplateId=97;
        if(!contextTemplates.containsKey(defaultContextTemplateId))throw new IllegalArgumentException("GridFight default context template missing: "+defaultContextTemplateId);
        var itemSeasons=new HashMap<Integer,Set<Integer>>();
        for(var item:rows(path,"GridFightSeasonItem"))itemSeasons.computeIfAbsent(number(item,"ItemID"),k->new HashSet<>()).add(number(item,"SeasonID"));
        seasonEquipmentIds=equipment.keySet().stream().filter(id->!itemSeasons.containsKey(id)||itemSeasons.get(id).contains(season)).collect(java.util.stream.Collectors.toUnmodifiableSet());
        basicEquipmentPool=equipment.values().stream().filter(item->"Basic".equals(item.get("EquipCategory").getAsString()))
            .map(item->number(item,"ID")).filter(id->!itemSeasons.containsKey(id)||itemSeasons.get(id).contains(season)).sorted().toList();
        roleStars = new HashMap<>();
        for (var r : rows(path,"GridFightRoleStar")) roleStars.put(number(r,"ID") * 16 + number(r,"Star"), r);
        var cm = new HashMap<Integer,JsonObject>(index(rows(path,"GridFightCamp"),"ID"));
        for (var r : rows(path,"GridFightCampSeason")) if (number(r,"SeasonID") == season) {
            var base = cm.get(number(r,"CampID"));
            if (base != null) { var copy=base.deepCopy(); copy.add("MonsterList",r.get("MonsterList").deepCopy()); cm.put(number(r,"CampID"),copy); }
        }
        camps = Map.copyOf(cm);
        seasonPortals = seasonal(rows(path,"GridFightSeasonPortal"),"PortalID");
        seasonAugments = seasonal(rows(path,"GridFightSeasonAugment"),"AugmentID");
        Set<Integer> banned = new HashSet<>();
        for (var r: rows(path,"GridFightModuleBanRole")) if(number(r,"ModuleId")==moduleId) banned.add(number(r,"RoleId"));
        var excluded = constantList("GridFight_InitialExceptRoleIdList");
        rolePool = roles.values().stream().filter(r -> number(r,"SeasonID")==season && bool(r,"IsInPool")
            && number(r,"IsFakeAvatar")==0 && !excluded.contains(number(r,"ID")) && !banned.contains(number(r,"ID")))
            .map(r -> number(r,"ID")).sorted().toList();
        var templates = index(rows(path,"GridFightNodeTemplate"),"NodeTemplateID");
        var routeMap = new LinkedHashMap<Integer,List<Node>>();
        for (var r: rows(path,"GridFightStageRoute")) {
            var t=templates.get(number(r,"NodeTemplateID")); if(t==null) throw new IllegalArgumentException("GridFight route template missing");
            routeMap.computeIfAbsent(number(r,"ID"),x->new ArrayList<>()).add(new Node(number(r,"ChapterID"),number(r,"SectionID"),
                number(t,"NodeTemplateID"),number(t,"StageID"),t.get("NodeType").getAsString(),number(t,"PenaltyBonusRuleID"),
                number(t,"BasicGoldRewardNum"),number(t,"IsAugment"),ints(t,"ParamList")));
        }
        for(var route:routeMap.values()) route.sort(Comparator.comparingInt(Node::chapter).thenComparingInt(Node::section));
        routes = Map.copyOf(routeMap);
        // Pinned M7H seasonal routing: route ids / 1000 identify their season; exclude client tutorial/first-play ids.
        routeId = routes.keySet().stream().filter(id -> id/1000==season)
            .max(Comparator.<Integer>comparingInt(id->routes.get(id).size()).thenComparingInt(Integer::intValue)).orElseThrow();
        if(rolePool.isEmpty() || !levels.containsKey(constant("GridFight_LotteryShopStartLevel"))) throw new IllegalArgumentException("GridFight pool/start level missing");
    }

    public int constant(String key) { var value=constants.get(key); if(value==null) throw new IllegalArgumentException("Missing GridFight constant: "+key); return Integer.parseInt(value); }
    public List<Integer> constantList(String key) { var value=constants.get(key); if(value==null)return List.of(); var a=JsonParser.parseString(value).getAsJsonArray(); var out=new ArrayList<Integer>(); for(var v:a)out.add(v.getAsInt());return List.copyOf(out); }
    public int maxLevel() { return Math.min(constant("GridFight_DefaultPlayerLevelMax"),levels.keySet().stream().mapToInt(i->i).max().orElseThrow()); }
    public int capacity(int level) { return number(levels.get(level),"AvatarMaxNumber"); }
    public int price(int roleId,int star,boolean sell) { var role=roles.get(roleId); var row=prices.get(number(role,"Rarity"));return number(row,(sell?"SellGoldStar":"BuyGoldStar")+star); }
    public boolean tutorial(int division) { return tutorials.containsKey(division); }
    public List<Node> route(int division) { return routes.get(tutorial(division)?division*100:routeId); }
    public int firstDivision() { return divisions.values().stream().filter(r->number(r,"SeasonID")==season)
        .min(Comparator.comparingInt((JsonObject r)->number(r,"DivisionLevel")).thenComparingInt(r->number(r,"Progress"))).map(r->number(r,"ID")).orElseThrow(); }
    public int availableDivision(GridFightProgress progress) {
        var current=divisions.get(progress.currentDivisionId);
        if(current!=null&&number(current,"SeasonID")==season)return progress.currentDivisionId;
        var ordered=divisions.values().stream().filter(r->number(r,"SeasonID")==season)
            .sorted(Comparator.comparingInt((JsonObject r)->number(r,"DivisionLevel")).thenComparingInt(r->number(r,"Progress"))).map(r->number(r,"ID")).toList();
        int index=ordered.indexOf(progress.highestClearedDivision);return ordered.get(index<0?0:Math.min(index+1,ordered.size()-1));
    }
    public boolean canStart(GridFightProgress progress,int division) {
        var target=divisions.get(division);var available=divisions.get(availableDivision(progress));
        return target!=null&&number(target,"SeasonID")==season&&(number(target,"DivisionLevel")<number(available,"DivisionLevel")||number(target,"DivisionLevel")==number(available,"DivisionLevel")&&number(target,"Progress")<=number(available,"Progress"));
    }
    public int nodeType(Node node) { return switch(node.type()) {case "Monster"->1;case "CampMonster"->2;case "EliteBranch"->3;case "Boss"->4;case "Supply"->5;default->0;}; }
    private Set<Integer> seasonal(List<JsonObject> rows,String id) { Set<Integer> result=new HashSet<>();for(var r:rows)if(number(r,"SeasonID")==season)result.add(number(r,id));return Set.copyOf(result); }
    static List<JsonObject> rows(Path path,String table)throws IOException { try(var reader=Files.newBufferedReader(path.resolve(table+".json"),StandardCharsets.UTF_8)) { var a=JsonParser.parseReader(reader).getAsJsonArray();List<JsonObject> out=new ArrayList<>(a.size());for(var r:a)out.add(r.getAsJsonObject());return out; } }
    static Map<Integer,JsonObject> index(List<JsonObject> rows,String key) { var result=new LinkedHashMap<Integer,JsonObject>();for(var r:rows){int id=number(r,key);if(result.put(id,r)!=null)throw new IllegalArgumentException("Duplicate GridFight table key "+key+":"+id);}return Map.copyOf(result); }
    static int number(JsonObject row,String key) { return row!=null&&row.has(key)?row.get(key).getAsInt():0; }
    static boolean bool(JsonObject row,String key) { return row.has(key)&&row.get(key).getAsBoolean(); }
    static List<Integer> ints(JsonObject row,String key) { var out=new ArrayList<Integer>();if(row.has(key))for(var v:row.getAsJsonArray(key))out.add(v.getAsInt());return List.copyOf(out); }
}
