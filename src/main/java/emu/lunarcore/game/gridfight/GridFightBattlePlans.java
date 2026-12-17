package emu.lunarcore.game.gridfight;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.function.IntPredicate;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Pinned M7H battle profile policy, evaluated against the current seasonal monster/route data. */
final class GridFightBattlePlans {
    private static final JsonObject RULES = loadRules();
    private static final com.google.gson.Gson JSON = new com.google.gson.Gson();
    private static JsonObject loadRules(){
        var stream=GridFightBattlePlans.class.getResourceAsStream("/gridfight4752/m7h-reward-rules.json");
        if(stream==null)throw new IllegalStateException("Missing pinned GridFight battle policy");
        try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){return JsonParser.parseReader(reader).getAsJsonObject();}
        catch(Exception e){throw new IllegalStateException("Invalid pinned GridFight battle policy",e);}
    }
    static JsonObject encounterProfile(){return RULES.getAsJsonObject("EncounterBattleProfile");}
    /** Add a saved forecast atomically. This stream never advances an older run's shop/battle RNG. */
    static boolean prepareForecast(Run r,GridFightEngine engine){
        if(r==null||r.settled)return false;
        if(r.forecastVersion!=0)return validForecast(r,engine);
        if(r.bossForecasts==null||!r.bossForecasts.isEmpty())return false;
        var c=engine.data();var route=c.routes.get(r.routeId);var division=c.divisionStages.get(r.divisionId);
        if(route==null||division==null||!division.has("EnemyDifficultyLevel")||r.campIds==null)return false;
        var bosses=route.stream().filter(n->"Boss".equals(n.type())).toList();
        int chapters=route.stream().mapToInt(Node::chapter).max().orElse(0);
        if(chapters==0||bosses.size()!=chapters)return false;
        var tiers=new ArrayList<Integer>();
        for(int i=0;i<chapters;i++){if(bosses.get(i).chapter()!=i+1)return false;int tier=bossTier(bosses.get(i));if(tier==0)return false;tiers.add(tier);}
        var random=new Run();random.randomState=r.randomState^((long)r.id<<32)^r.routeId^0x4752464f52454341L;
        if(random.randomState==0)random.randomState=0x4d595df4d0f33173L;
        var camps=new ArrayList<>(r.campIds);
        if(camps.isEmpty()){
            var pool=c.camps.values().stream().filter(row->number(row,"IfRandomEnabled")!=0)
                .filter(row->tiers.stream().allMatch(tier->!bossPool(c,number(row,"ID"),tier).isEmpty()))
                .map(row->number(row,"ID")).sorted().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            if(pool.size()<chapters)return false;
            // Pinned reference selects distinct chapter camps. Existing saved camp order is retained below.
            for(int i=0;i<chapters;i++)camps.add(pool.remove(GridFightEngine.next(random,pool.size())));
        }
        if(camps.size()!=chapters)return false;
        var result=new ArrayList<BossForecast>();var current=engine.node(r);
        if(!validSavedBossWave(r,c,current))return false;
        for(int i=0;i<chapters;i++){
            int camp=camps.get(i),tier=tiers.get(i);var pool=bossPool(c,camp,tier);if(pool.isEmpty())return false;
            var forecast=new BossForecast();forecast.chapter=i+1;forecast.campId=camp;
            var old=current!=null&&current.chapter()==i+1&&"Boss".equals(current.type())?existingBoss(r,c):null;
            if(old!=null){if(!pool.contains(old.id)||old.star<1||old.star>4)return false;forecast.monsterId=old.id;forecast.star=old.star;}
            else{if(current!=null&&current.chapter()==i+1&&"Boss".equals(current.type())&&(r.phase==GridFightEngine.IN_BATTLE||r.battleId!=0))return false;forecast.monsterId=pool.get(GridFightEngine.next(random,pool.size()));}
            result.add(forecast);
        }
        int difficulty=number(division,"EnemyDifficultyLevel");if(difficulty<0)return false;
        // No existing board, economy, waves, drops or randomState are changed by a legacy backfill.
        r.campIds=camps;r.bossForecasts=result;r.baseEnemyDifficulty=difficulty;r.forecastVersion=1;
        return true;
    }
    static boolean validForecast(Run r,GridFightEngine engine){
        if(r==null||r.forecastVersion!=1||r.campIds==null||r.bossForecasts==null)return false;
        var c=engine.data();var route=c.routes.get(r.routeId);var division=c.divisionStages.get(r.divisionId);
        if(route==null||division==null||!division.has("EnemyDifficultyLevel")||r.baseEnemyDifficulty!=number(division,"EnemyDifficultyLevel"))return false;
        var current=engine.node(r);if(!validSavedBossWave(r,c,current))return false;
        var bosses=route.stream().filter(n->"Boss".equals(n.type())).toList();
        if(bosses.size()!=r.bossForecasts.size()||bosses.size()!=r.campIds.size())return false;
        var seen=new HashSet<Integer>();
        for(int i=0;i<bosses.size();i++){
            var forecast=r.bossForecasts.get(i);int tier=bossTier(bosses.get(i));
            if(forecast==null||forecast.chapter!=bosses.get(i).chapter()||!seen.add(forecast.chapter)||forecast.campId!=r.campIds.get(i)
                ||forecast.star<1||forecast.star>4||tier==0||!bossPool(c,forecast.campId,tier).contains(forecast.monsterId))return false;
            var prepared=current!=null&&current.chapter()==forecast.chapter&&"Boss".equals(current.type())?existingBoss(r,c):null;
            if(prepared!=null&&(prepared.id!=forecast.monsterId||prepared.star!=forecast.star))return false;
        }
        return !bosses.isEmpty();
    }
    private static int bossTier(Node node){
        int parameter=node.parameters().isEmpty()?0:node.parameters().get(0);
        var profile=RULES.getAsJsonObject("BossNodeProfiles").getAsJsonObject(Integer.toString(parameter));
        return profile==null?0:number(profile,"MonsterTier");
    }
    private static List<Integer> bossPool(GridFightCatalog c,int camp,int tier){
        var row=c.camps.get(camp);if(row==null||number(row,"IfRandomEnabled")==0)return List.of();
        return ints(row,"MonsterList").stream().filter(id->c.monsters.containsKey(id)&&number(c.monsters.get(id),"MonsterTier")==tier).toList();
    }
    private static Monster existingBoss(Run r,GridFightCatalog c){
        if(r.battlePlanNode>=0&&r.battlePlanNode!=r.node)return null;
        if(r.battleWaves==null||r.battleWaves.size()!=1||r.battleWaves.get(0).monsters.size()!=1)return null;
        var monster=r.battleWaves.get(0).monsters.get(0);return number(c.monsters.get(monster.id),"MonsterTier")>=5?monster:null;
    }
    private static boolean validSavedBossWave(Run r,GridFightCatalog c,Node current){
        if(r.battlePlanNode>=0&&r.battlePlanNode!=r.node)return true;
        if(current==null||!"Boss".equals(current.type())||r.battleWaves==null)return true;
        boolean boss=false;
        for(var wave:r.battleWaves)for(var monster:wave.monsters){if(!c.monsters.containsKey(monster.id))return false;boss|=number(c.monsters.get(monster.id),"MonsterTier")>=5;}
        return !boss||r.battleWaves.size()==1&&r.battleWaves.get(0).monsters.size()==1;
    }
    /** Prepare once at a state transition; a dedicated stream leaves saved shop RNG untouched. */
    static boolean preparePreview(Run r,GridFightEngine engine){
        if(r==null||engine.data().tutorial(r.divisionId))return false;var node=engine.node(r);if(node==null||"Supply".equals(node.type()))return true;
        if("EliteBranch".equals(node.type())){
            if(r.encounter!=null&&r.encounter.node==r.node)return GridFightEncounters.valid(r,engine);
            var scratch=JSON.fromJson(JSON.toJson(r),Run.class);scratch.randomState=previewSeed(r);var prepared=GridFightEncounters.prepare(scratch,engine,0);if(prepared==null)return false;r.encounter=prepared.encounter();return true;
        }
        if(r.battlePlanNode==r.node)return validPlan(r,engine);
        // A nonempty compatible legacy preparation/battle is adopted, not rerolled or discarded.
        if(r.battlePlanNode<0&&!r.battleWaves.isEmpty()&&(r.phase==GridFightEngine.PREPARING||r.phase==GridFightEngine.IN_BATTLE||r.phase==GridFightEngine.FINISHED)&&r.battleEliteGroup==expectedEliteGroup(r,engine)){
            if(!compatible(r,engine))return false;
            int camp="Boss".equals(node.type())?r.bossForecasts.stream().filter(f->f.chapter==node.chapter()).mapToInt(f->f.campId).findFirst().orElse(0):inferCamp(r,engine);if(camp==0)return false;r.battleCampId=camp;r.battlePlanNode=r.node;return true;
        }
        if(r.battlePlanNode<0&&!r.battleWaves.isEmpty()&&r.phase==GridFightEngine.IN_BATTLE)return false;
        var scratch=JSON.fromJson(JSON.toJson(r),Run.class);scratch.randomState=previewSeed(r);scratch.battleWaves.clear();scratch.battlePlanNode=-1;
        if(!build(scratch,engine))return false;r.battleWaves=scratch.battleWaves;r.battleEliteGroup=scratch.battleEliteGroup;r.battleCampId=scratch.battleCampId;r.battlePlanNode=r.node;return true;
    }
    private static long previewSeed(Run r){long seed=r.randomState^((long)r.id<<32)^((long)r.node*0x9e3779b97f4a7c15L)^0x4752505245564945L;return seed==0?0x4d595df4d0f33173L:seed;}
    private static int inferCamp(Run r,GridFightEngine engine){var c=engine.data();var node=engine.node(r);int parameter=node.parameters().isEmpty()?0:node.parameters().getFirst();var matches=c.camps.entrySet().stream().filter(row->"Monster".equals(node.type())?number(row.getValue(),"IfRandomEnabled")==0&&number(row.getValue(),"InitialRandomCode")==parameter/100:r.campIds.contains(row.getKey())).filter(row->r.battleWaves.stream().flatMap(w->w.monsters.stream()).allMatch(m->ints(row.getValue(),"MonsterList").contains(m.id))).mapToInt(java.util.Map.Entry::getKey).toArray();return matches.length==1?matches[0]:0;}
    private static int expectedEliteGroup(Run r,GridFightEngine engine){var node=engine.node(r);int parameter=node.parameters().isEmpty()?0:node.parameters().getFirst();if("Monster".equals(node.type()))return parameter<=901?1816:1815+parameter-900;int index=0;for(var entry:engine.data().routes.get(r.routeId)){if(entry.chapter()==node.chapter()&&entry.section()==node.section())break;if(!"Monster".equals(entry.type())&&!"Supply".equals(entry.type()))index++;}return 1801+index;}
    private static boolean validPlan(Run r,GridFightEngine engine){return compatible(r,engine)&&r.battleCampId!=0&&engine.data().camps.containsKey(r.battleCampId)&&r.battleWaves.stream().flatMap(w->w.monsters.stream()).allMatch(m->ints(engine.data().camps.get(r.battleCampId),"MonsterList").contains(m.id));}
    private static boolean compatible(Run r,GridFightEngine engine){
        var node=engine.node(r);var c=engine.data();if(node==null||r.battleWaves==null||r.battleWaves.isEmpty())return false;
        if(r.battleEliteGroup!=expectedEliteGroup(r,engine))return false;
        for(var wave:r.battleWaves)if(wave==null||wave.id<=0||wave.formationId<=0||wave.monsters==null||wave.monsters.isEmpty()||wave.monsters.stream().anyMatch(m->m==null||!c.monsters.containsKey(m.id)||m.star<1||m.star>4))return false;
        int parameter=node.parameters().isEmpty()?0:node.parameters().getFirst();
        if("Boss".equals(node.type())){var f=r.bossForecasts.stream().filter(x->x.chapter==node.chapter()).findFirst().orElse(null);return f!=null&&r.battleWaves.size()==1&&r.battleWaves.getFirst().monsters.size()==1&&r.battleWaves.getFirst().monsters.getFirst().id==f.monsterId&&r.battleWaves.getFirst().monsters.getFirst().star==f.star;}
        if("Monster".equals(node.type())){var p=RULES.getAsJsonObject("NodeProfiles").getAsJsonObject(Integer.toString(parameter));return p!=null&&r.battleWaves.size()==1&&r.battleWaves.getFirst().monsters.size()==ints(p,"MonsterTiers").size();}
        if("CampMonster".equals(node.type())){var p=RULES.getAsJsonObject("CombatNodeProfiles").getAsJsonObject(Integer.toString(parameter));if(p==null||r.battleWaves.size()!=p.getAsJsonArray("Waves").size())return false;for(int i=0;i<r.battleWaves.size();i++)if(r.battleWaves.get(i).monsters.size()!=number(p.getAsJsonArray("Waves").get(i).getAsJsonObject(),"MonsterCount"))return false;return true;}
        if("EliteBranch".equals(node.type())){var selected=GridFightEncounters.selected(r);return selected!=null&&GridFightEncounters.valid(r,engine)&&JSON.toJson(selected.waves).equals(JSON.toJson(r.battleWaves));}return false;
    }
    static boolean build(Run r,GridFightEngine engine) {
        var c=engine.data();var node=engine.node(r);if(node==null||!prepareForecast(r,engine))return false;
        if(r.battlePlanNode==r.node&&!("EliteBranch".equals(node.type())&&GridFightEncounters.selected(r)!=null))return validPlan(r,engine);
        int parameter=node.parameters().isEmpty()?0:node.parameters().get(0);
        var waves=new ArrayList<Wave>();
        if("Monster".equals(node.type())){
            var profile=RULES.getAsJsonObject("NodeProfiles").getAsJsonObject(Integer.toString(parameter));if(profile==null)return false;
            var camps=c.camps.values().stream().filter(x->number(x,"IfRandomEnabled")==0&&number(x,"InitialRandomCode")==parameter/100).map(x->number(x,"ID")).sorted().toList();if(camps.isEmpty())return false;
            int camp=camps.get(GridFightEngine.next(r,camps.size()));r.battleCampId=camp;var wave=new Wave();wave.id=1;wave.formationId=number(profile,"FormationWaveId");
            for(int tier:ints(profile,"MonsterTiers")){var m=roll(c,r,camp,v->v==tier);if(m==null)return false;wave.monsters.add(m);}
            if(parameter==900&&wave.monsters.size()==3){wave.monsters.get(0).orbIds.addAll(List.of(102,204));wave.monsters.get(1).orbIds.add(203);wave.monsters.get(2).orbIds.add(199);}
            else if(parameter==901&&wave.monsters.size()==5){int[] ids={204,203,199,199,103};for(int i=0;i<ids.length;i++)wave.monsters.get(i).orbIds.add(ids[i]);}
            else {
                var weights=profile.getAsJsonObject("OrbWeights");int total=weights.entrySet().stream().mapToInt(x->x.getValue().getAsInt()).sum();
                for(int i=0;i<number(profile,"OrbRollCount");i++){int choice=GridFightEngine.next(r,total);for(var e:weights.entrySet()){if(choice<e.getValue().getAsInt()){wave.monsters.get(i%wave.monsters.size()).orbIds.add(Integer.parseInt(e.getKey()));break;}choice-=e.getValue().getAsInt();}}
            }
            waves.add(wave);r.battleEliteGroup=parameter<=901?1816:1815+parameter-900;
        }else if("Boss".equals(node.type())){
            var forecast=r.bossForecasts.stream().filter(f->f.chapter==node.chapter()).findFirst().orElse(null);if(forecast==null)return false;
            r.battleCampId=forecast.campId;
            var existing=existingBoss(r,c);
            if(existing!=null){if(existing.id!=forecast.monsterId||existing.star!=forecast.star)return false;r.battlePlanNode=r.node;return true;}
            var wave=new Wave();wave.id=1;wave.formationId=5;var boss=new Monster();boss.id=forecast.monsterId;boss.star=forecast.star;
            wave.monsters.add(boss);waves.add(wave);
        }else if("CampMonster".equals(node.type())){
            var profile=RULES.getAsJsonObject("CombatNodeProfiles").getAsJsonObject(Integer.toString(parameter));if(profile==null)return false;
            int camp=r.campIds.get(GridFightEngine.next(r,r.campIds.size()));r.battleCampId=camp;int elite=number(profile,"EliteMonsterCount");int index=0;
            for(var item:profile.getAsJsonArray("Waves")){
                var shape=item.getAsJsonObject();var wave=new Wave();wave.id=waves.size()+1;wave.formationId=number(shape,"MaxActiveMonsterCount");
                for(int i=0;i<number(shape,"MonsterCount");i++,index++){
                    int tier=index<elite?3:2;var monster=roll(c,r,camp,t->t==tier);if(monster==null)monster=roll(c,r,camp,t->t>0&&t<3);if(monster==null)return false;
                    monster.star=elite>0&&index<elite?Math.min(2,number(profile,"MaxRoleStar")):elite==0&&index==0?Math.min(3,number(profile,"MaxRoleStar")):elite==0&&index==1?Math.min(2,number(profile,"MaxRoleStar")):1;
                    wave.monsters.add(monster);
                }waves.add(wave);
            }
        }else if("EliteBranch".equals(node.type())){
            if(!GridFightEncounters.valid(r,engine))return false;var selected=GridFightEncounters.selected(r);if(selected==null||r.encounter.rewardGranted||!GridFightEncounters.canGrant(r,engine,selected))return false;
            r.battleCampId=selected.campId;
            waves.addAll(selected.waves);
        }else return false;
        if(!"Monster".equals(node.type())){
            int combatIndex=0;for(var n:c.routes.get(r.routeId)){if(n.chapter()==node.chapter()&&n.section()==node.section())break;if(!"Monster".equals(n.type())&&!"Supply".equals(n.type()))combatIndex++;}r.battleEliteGroup=1801+combatIndex;
        }
        r.battleWaves=waves;r.battlePlanNode=r.node;return !waves.isEmpty();
    }
    private static Monster roll(GridFightCatalog c,Run r,int camp,IntPredicate tier){
        var pool=ints(c.camps.get(camp),"MonsterList").stream().filter(id->c.monsters.containsKey(id)&&tier.test(number(c.monsters.get(id),"MonsterTier"))).toList();if(pool.isEmpty())return null;
        var m=new Monster();m.id=pool.get(GridFightEngine.next(r,pool.size()));return m;
    }
}
