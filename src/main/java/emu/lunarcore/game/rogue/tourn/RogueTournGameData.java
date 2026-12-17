package emu.lunarcore.game.rogue.tourn;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import com.google.gson.*;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.ResourceLoader;
import emu.lunarcore.data.config.FloorInfo;
import emu.lunarcore.data.config.GroupInfo;

/** Primary identities plus an explicit private-server room policy. No implicit room/score fallback. */
public final class RogueTournGameData {
    public static final String POLICY_FILE = "rogue/RogueTournRoomPlan4752.m7h-v1.json";
    public record Area(int id, int mode, List<Integer> layers, List<Integer> difficulties, int firstReward, boolean guide) {}
    public record PlanePlan(int planeId, List<Integer> roomTypes,List<Integer> cardLevels) {}
    public record MonsterRow(int id, int npcId, int stageId, double weight) {}
    public record ExpReward(int key, int level, int exp, int reward) {}
    public record Formula(int id,int mazeBuffId,int mainType,int mainCount,int subType,int subCount,boolean epic) {}
    public record Talent(int id, int cost, List<Integer> prereqs) {}
    public record Cocoon(int id, int difficulty, int stageId, int npcMonsterId, int staminaCost, int keyCost, List<Integer> dropList) {}
    private record GuidePreset(int composition,int level) {}
    private final Map<Integer, Area> areas;
    private final Map<Integer, List<Integer>> difficulties;
    private final List<PlanePlan> planes;
    private final List<MonsterRow> monsters;
    private final List<RogueTournProgress.Buff> buffs;
    private final Map<Integer, ExpReward> expRewards;
    private final Map<Integer,Formula> formulas;
    private final Map<Integer,Integer> buffTypes;
    private final Map<Integer,Talent> permanentTalents;
    private final Map<Integer,Talent> seasonTalents;
    private final Map<Long,Cocoon> cocoons;
    private final List<Integer> miracles;
    private final Set<Long> compositions;
    private final Map<Integer,GuidePreset> guides;
    private final Set<Integer> styles;
    private final Path resourceRoot;
    private final List<Area> guideAreas;
    private final List<Integer> tutorialGuides;
    public final String policyId;
    public final int initialCoin, coinPerMonster, scorePerRoom, expPerScore;

    private static final class Holder {
        static final RogueTournGameData DATA = configured();
        private static RogueTournGameData configured() {
            Path policy = Path.of(LunarCore.getConfig().getDataDir(), POLICY_FILE);
            if (!Files.isRegularFile(policy)) return null;
            try { var data=load(Path.of(LunarCore.getConfig().getResourceDir(), "ExcelOutput"), policy);data.validateAll();return data; }
            catch (IOException | RuntimeException failure) { throw new IllegalStateException("Invalid DU policy/resources: " + policy, failure); }
        }
    }
    public static RogueTournGameData configured() { return Holder.DATA; }

    private RogueTournGameData(String policyId, Map<Integer, Area> areas, Map<Integer,List<Integer>> difficulties,
            List<PlanePlan> planes, List<MonsterRow> monsters, List<RogueTournProgress.Buff> buffs,
            Map<Integer,ExpReward> rewards, Map<Integer,Formula> formulas,Map<Integer,Integer> buffTypes,
            Map<Integer,Talent> permanentTalents,Map<Integer,Talent> seasonTalents,Map<Long,Cocoon> cocoons,List<Integer> miracles,
            Set<Long> compositions,Map<Integer,GuidePreset> guides,Set<Integer> styles,Path resourceRoot,List<Area> guideAreas,List<Integer> tutorialGuides,int initialCoin, int coinPerMonster, int score, int exp) {
        this.policyId = policyId; this.areas = Map.copyOf(areas); this.difficulties = Map.copyOf(difficulties);
        this.planes = List.copyOf(planes); this.monsters = List.copyOf(monsters); this.buffs = List.copyOf(buffs);
        this.expRewards = Map.copyOf(rewards); this.initialCoin = initialCoin; this.coinPerMonster = coinPerMonster;
        this.formulas=Map.copyOf(formulas);this.buffTypes=Map.copyOf(buffTypes);
        this.permanentTalents=Map.copyOf(permanentTalents);this.seasonTalents=Map.copyOf(seasonTalents);
        this.cocoons=Map.copyOf(cocoons);this.miracles=List.copyOf(miracles);
        this.compositions=Set.copyOf(compositions);
        this.guides=Map.copyOf(guides);
        this.styles=Set.copyOf(styles);
        this.resourceRoot=resourceRoot.toAbsolutePath().normalize();
        this.guideAreas=List.copyOf(guideAreas);this.tutorialGuides=List.copyOf(tutorialGuides);
        this.scorePerRoom = score; this.expPerScore = exp;
    }
    public Area area(int id) { return areas.get(id); }
    public List<Area> areas() { return areas.values().stream().sorted(Comparator.comparingInt(Area::id)).toList(); }
    public List<Area> queryAreas(){Map<Integer,Area> result=new TreeMap<>();for(var area:guideAreas)result.put(area.id,area);result.putAll(areas);return List.copyOf(result.values());}
    public List<Integer> tutorialGuides(){return tutorialGuides;}
    public List<RogueTournProgress.Buff> buffs() { return buffs; }
    public ExpReward reward(int main, int level) { return expRewards.get((main << 16) | level); }
    public Formula formula(int id){return formulas.get(id);}
    public List<Integer> allFormulaIds(){return formulas.keySet().stream().sorted().toList();}
    public List<Integer> epicFormulas(){return formulas.values().stream().filter(Formula::epic).map(Formula::id).sorted().toList();}
    public Map<Integer,Talent> permanentTalents(){return permanentTalents;}
    public Map<Integer,Talent> seasonTalents(){return seasonTalents;}
    public Cocoon cocoon(int id,int difficulty){return cocoons.get(((long)id<<16)|Integer.toUnsignedLong(difficulty));}
    public List<Integer> miracles(){return miracles;}
    public int style(int saved){return styles.contains(saved)?saved:styles.stream().mapToInt(Integer::intValue).min().orElse(0);}
    public Map<Integer,Integer> buffTypeCounts(RogueTournProgress.Run run){Map<Integer,Integer> counts=new TreeMap<>();for(var buff:run.buffs){int type=buffTypes.getOrDefault(buff.id,0);if(type>0)counts.merge(type,1,Integer::sum);}return counts;}
    public boolean formulaActive(RogueTournProgress.Run run,int id){var f=formulas.get(id);if(f==null)return false;var counts=buffTypeCounts(run);return counts.getOrDefault(f.mainType,0)>=f.mainCount&&(f.subType==0||counts.getOrDefault(f.subType,0)>=f.subCount);}
    public void validateAll(){for(var area:areas())createRun(area.id,List.of(),0);}

    public static RogueTournGameData load(Path excel, Path policy) throws IOException {
        JsonObject p;
        try (var reader = Files.newBufferedReader(policy, StandardCharsets.UTF_8)) { p = JsonParser.parseReader(reader).getAsJsonObject(); }
        if (p.get("schema_version").getAsInt() != 1 || !"m7h-derived-combat-circuit-v1".equals(p.get("policy_id").getAsString())) throw new IllegalArgumentException("Unsupported DU policy version");
        Set<Integer> allowed = new HashSet<>(ints(p.getAsJsonArray("available_area_ids")));
        if (allowed.isEmpty()) throw new IllegalArgumentException("DU policy enables no areas");
        Map<Integer,Area> areas = new TreeMap<>();List<Area> guideAreas=new ArrayList<>();List<Integer> tutorialGuides=new ArrayList<>();
        for (var element : table(excel,"RogueTournArea")) {
            var row = element.getAsJsonObject(); int id = value(row,"AreaID","BEOFPCAACEP").getAsInt();
            String mode=value(row,"TournMode","HILINOJPLGA").getAsString();
            if("Guide".equals(value(row,"AreaGroupID","PJGJLMIODBD").getAsString())){tutorialGuides.add(id);if("Permanent".equals(mode)||"Tourn3".equals(mode))guideAreas.add(new Area(id,"Permanent".equals(mode)?0:3,ints(value(row,"LayerIDList","GLNDIILFKBN").getAsJsonArray()),ints(value(row,"DifficultyIDList","EODCEHDOAEB").getAsJsonArray()),value(row,"FirstReward","IMNLCDOMMOG").getAsInt(),true));}
            if (!allowed.contains(id)) continue;
            if (!"Tourn3".equals(value(row,"TournMode","HILINOJPLGA").getAsString())) throw new IllegalArgumentException("Policy area is not Tourn3: "+id);
            var area = new Area(id,3,ints(value(row,"LayerIDList","GLNDIILFKBN").getAsJsonArray()),
                    ints(value(row,"DifficultyIDList","EODCEHDOAEB").getAsJsonArray()),value(row,"FirstReward","IMNLCDOMMOG").getAsInt(),"Guide".equals(value(row,"AreaGroupID","PJGJLMIODBD").getAsString()));
            if (areas.put(id,area) != null) throw new IllegalArgumentException("Duplicate area "+id);
        }
        if (!areas.keySet().equals(allowed)) throw new IllegalArgumentException("Unknown DU policy area");
        Map<Integer,List<Integer>> difficulty = new HashMap<>();
        for (var e : table(excel,"RogueTournDifficulty")) { var row=e.getAsJsonObject(); difficulty.put(row.get("DifficultyID").getAsInt(),ints(row.getAsJsonArray("LevelList"))); }
        List<PlanePlan> planes = new ArrayList<>();
        for (var e : p.getAsJsonArray("planes")) {
            var row=e.getAsJsonObject(); var types=ints(row.getAsJsonArray("room_types"));
            if (types.isEmpty() || types.stream().anyMatch(t -> t<1 || t>3)) throw new IllegalArgumentException("Only verified combat rooms enabled; no empty-room auto-clear");
            var levels=ints(row.getAsJsonArray("room_levels"));if(levels.size()!=types.size()||levels.stream().anyMatch(l->l<=0))throw new IllegalArgumentException("DU card level plan incomplete");
            planes.add(new PlanePlan(row.get("plane_id").getAsInt(),types,levels));
        }
        for (var area : areas.values()) if (area.layers.isEmpty() || area.layers.size()>planes.size() || area.difficulties.size()!=area.layers.size()) throw new IllegalArgumentException("Area/plan layer mismatch");
        Map<Integer,Double> weights=new TreeMap<>(); int pool=p.get("monster_pool_id").getAsInt();
        for (var e:table(excel,"RogueMonsterGroup")) { var row=e.getAsJsonObject(); if(row.get("RogueMonsterGroupID").getAsInt()==pool) for(var entry:row.getAsJsonObject("RogueMonsterListAndWeight").entrySet()) { double w=entry.getValue().getAsDouble(); if(!Double.isFinite(w)||w<=0) throw new IllegalArgumentException("Invalid monster weight"); weights.put(Integer.parseInt(entry.getKey()),w); } }
        List<MonsterRow> monsters=new ArrayList<>();
        for(var e:table(excel,"RogueMonster")) { var row=e.getAsJsonObject(); int id=row.get("RogueMonsterID").getAsInt(); if(weights.containsKey(id)) monsters.add(new MonsterRow(id,row.get("NpcMonsterID").getAsInt(),row.get("EventID").getAsInt(),weights.get(id))); }
        if(monsters.size()!=weights.size() || monsters.isEmpty()) throw new IllegalArgumentException("Incomplete DU monster pool");
        monsters.sort(Comparator.comparingInt(MonsterRow::id));
        Set<Integer> tags=new HashSet<>();
        for(var e:table(excel,"RogueTournBuffGroup")) { var row=e.getAsJsonObject(); if(row.has("TournMode") && "Tourn3".equals(row.get("TournMode").getAsString())) tags.addAll(ints(row.getAsJsonArray("RogueBuffDrop"))); }
        Map<Integer,RogueTournProgress.Buff> buffs=new TreeMap<>();Map<Integer,Integer> buffTypes=new HashMap<>();
        for(var e:table(excel,"RogueTournBuff")) {var row=e.getAsJsonObject(); if(!tags.contains(row.get("RogueBuffTag").getAsInt()))continue; int id=row.get("MazeBuffID").getAsInt(), level=row.get("MazeBuffLevel").getAsInt(); var old=buffs.get(id); if(old==null||level<old.level) {var b=new RogueTournProgress.Buff();b.id=id;b.level=level;buffs.put(id,b);buffTypes.put(id,row.get("RogueBuffType").getAsInt());} }
        if(buffs.isEmpty())throw new IllegalArgumentException("No Tourn3 blessing pool");
        Map<Integer,ExpReward> rewards=new HashMap<>();
        for(var e:table(excel,"RogueTournExpReward")) {var row=e.getAsJsonObject(); int main=row.get("MainTournID").getAsInt(),level=row.get("Level").getAsInt(),key=(main<<16)|level; if(main!=3)continue; rewards.put(key,new ExpReward(key,level,row.get("Exp").getAsInt(),row.get("RewardID").getAsInt()));}
        Map<Integer,Formula> formulas=new HashMap<>();for(var e:table(excel,"RogueTournFormula")){var row=e.getAsJsonObject();if(!"Tourn3".equals(row.get("TournMode").getAsString()))continue;int id=row.get("FormulaID").getAsInt();formulas.put(id,new Formula(id,row.get("MazeBuffID").getAsInt(),row.get("MainBuffTypeID").getAsInt(),row.get("MainBuffNum").getAsInt(),row.get("SubBuffTypeID").getAsInt(),row.get("SubBuffNum").getAsInt(),"Epic".equals(row.get("FormulaCategory").getAsString())));}
        if(formulas.values().stream().noneMatch(Formula::epic))throw new IllegalArgumentException("No starter Equation pool");
        Set<Long> compositions=new HashSet<>();for(var e:table(excel,"RoguePersonaRoomComposition")){var row=e.getAsJsonObject();compositions.add(((long)row.get("LLICIMBCNPF").getAsInt()<<32)|Integer.toUnsignedLong(row.get("AAGKEBFHLMC").getAsInt()));}
        Map<Integer,GuidePreset> guides=new HashMap<>();var layerSlots=table(excel,"RoguePersonaLayerRoom");var presets=table(excel,"RoguePersonaRoomPreset");
        for(var area:areas.values())if(area.guide){int presetId=0;for(var e:layerSlots){var row=e.getAsJsonObject();if(row.get("CBCHIHEOEGK").getAsInt()==area.layers.get(0)&&row.get("EEPIDJJJMAH").getAsInt()==1)presetId=row.get("BKHDBIFFIKP").getAsInt();}for(var e:presets){var row=e.getAsJsonObject();if(row.get("LIIPLGLNPGB").getAsInt()==presetId)guides.put(area.id,new GuidePreset(row.get("LLICIMBCNPF").getAsInt(),row.get("AAGKEBFHLMC").getAsInt()));}var setup=guides.get(area.id);if(setup==null||setup.composition!=22||setup.level!=1)throw new IllegalArgumentException("Unsupported primary Guide setup preset: "+area.id);}
        Set<Integer> styles=new TreeSet<>();for(var e:table(excel,"RoguePersonaStyle")){int id=e.getAsJsonObject().get("KLOEJIMMPJM").getAsInt();if(id>0)styles.add(id);}if(styles.isEmpty())throw new IllegalArgumentException("No native Persona styles");
        int coin=nonnegative(p,"initial_cosmic_fragments"), perMonster=nonnegative(p,"cosmic_fragments_per_monster");
        var score=p.getAsJsonObject("private_scoring");int perRoom=nonnegative(score,"score_per_finished_combat_room"), exp=nonnegative(score,"exp_per_score");
        if(perRoom==0||exp==0)throw new IllegalArgumentException("Missing private DU scoring rule");
        tutorialGuides.sort(Integer::compareTo);
        // Load Permanent Talents (38 rows), Season Talents (24 rows), Cocoons (75 rows), and DU Miracles
        Map<Integer,Talent> permTalents=new TreeMap<>();Map<Integer,Set<Integer>> permPrereqs=new HashMap<>();Map<Integer,Integer> permCosts=new HashMap<>();
        if(Files.isRegularFile(excel.resolve("RogueTournPermanentTalent.json"))){
            for(var e:table(excel,"RogueTournPermanentTalent")){
                var row=e.getAsJsonObject();int tid=row.get("TalentID").getAsInt();
                int c=row.has("Cost")&&row.getAsJsonArray("Cost").size()>0?row.getAsJsonArray("Cost").get(0).getAsJsonObject().get("ItemNum").getAsInt():40;
                permCosts.put(tid,c);
                for(int nxt:ints(row.getAsJsonArray("NextTalentIDList")))permPrereqs.computeIfAbsent(nxt,k->new LinkedHashSet<>()).add(tid);
            }
            for(var entry:permCosts.entrySet())permTalents.put(entry.getKey(),new Talent(entry.getKey(),entry.getValue(),List.copyOf(permPrereqs.getOrDefault(entry.getKey(),Set.of()))));
        }
        Map<Integer,Talent> sTalents=new TreeMap<>();
        if(Files.isRegularFile(excel.resolve("RoguePersonaTalent.json"))){
            for(var e:table(excel,"RoguePersonaTalent")){
                var row=e.getAsJsonObject();if(!row.has("PHFMCACHFIJ"))continue;
                int tid=row.get("PHFMCACHFIJ").getAsInt();
                int pre=row.has("DPCMGDIIAKN")?row.get("DPCMGDIIAKN").getAsInt():0;
                int c=row.has("OICGFNGNLOE")&&row.getAsJsonArray("OICGFNGNLOE").size()>0?row.getAsJsonArray("OICGFNGNLOE").get(0).getAsJsonObject().get("ItemNum").getAsInt():100;
                sTalents.put(tid,new Talent(tid,c,pre>0?List.of(pre):List.of()));
            }
        }
        Map<Long,Cocoon> cocoons=new HashMap<>();
        if(Files.isRegularFile(excel.resolve("RogueTournCocoonConfig.json"))){
            for(var e:table(excel,"RogueTournCocoonConfig")){
                var row=e.getAsJsonObject();
                int cid=row.get("ID").getAsInt(),diff=row.get("Difficulty").getAsInt();
                cocoons.put(((long)cid<<16)|Integer.toUnsignedLong(diff),new Cocoon(cid,diff,row.get("EventID").getAsInt(),row.get("NpcMonsterID").getAsInt(),row.get("StaminaCost").getAsInt(),row.get("RogueKeyCost").getAsInt(),ints(row.getAsJsonArray("DropList"))));
            }
        }
        List<Integer> miracleList=new ArrayList<>();
        if(Files.isRegularFile(excel.resolve("RogueTournMiracle.json"))){
            var seenM=new LinkedHashSet<Integer>();
            for(var e:table(excel,"RogueTournMiracle")){
                var row=e.getAsJsonObject();if(row.has("MiracleID"))seenM.add(row.get("MiracleID").getAsInt());
            }
            miracleList.addAll(seenM);
        }
        return new RogueTournGameData(p.get("policy_id").getAsString(),areas,difficulty,planes,monsters,new ArrayList<>(buffs.values()),rewards,formulas,buffTypes,permTalents,sTalents,cocoons,miracleList,compositions,guides,styles,excel.toAbsolutePath().getParent(),guideAreas,tutorialGuides,coin,perMonster,perRoom,exp);
    }

    /** Resolve and validate every room before changing player/run state. Draws are persisted, not rerolled on resume. */
    public RogueTournProgress.Run createRun(int areaId, List<Integer> roster, long seed) {
        var area=areas.get(areaId);if(area==null)return null;
        var run=new RogueTournProgress.Run();run.areaId=areaId;run.mode=area.mode;run.policyId=policyId;
        run.transNo=UUID.randomUUID().toString();run.avatars.addAll(roster);run.coin=initialCoin;run.savedMp=5;
        var random=new SplittableRandom(seed);int uid=0;
        for(var monster:monsters)if(!GameData.getNpcMonsterExcelMap().containsKey(monster.npcId)||!GameData.getStageExcelMap().containsKey(monster.stageId))throw new IllegalStateException("DU pool monster/stage unresolved: "+monster.id);
        for(int i=0;i<area.layers.size();i++) {
            var plan=planes.get(i);var plane=GameData.getMazePlaneExcelMap().get(plan.planeId);
            if(plane==null)throw new IllegalStateException("DU plane absent: "+plan.planeId);
            var entries=GameData.getMapEntranceExcelMap().values().stream().filter(e->e.getPlaneID()==plan.planeId).sorted(Comparator.comparingInt(e->e.getId())).toList();
            if(entries.isEmpty())throw new IllegalStateException("DU entrance absent: "+plan.planeId);
            var entry=entries.get(0);var floor=GameData.getFloorInfo(plan.planeId,entry.getFloorID());
            if(floor==null)throw new IllegalStateException("DU floor absent");
            ensureRoomGroups(floor);
            List<Block> blocks=blocks(floor);if(blocks.isEmpty())throw new IllegalStateException("DU room blocks absent");
            var ladder=difficulties.get(area.difficulties.get(i));if((ladder==null||ladder.isEmpty())&&!area.guide)throw new IllegalStateException("DU monster level ladder absent");
            var layer=new RogueTournProgress.Layer();layer.index=i+1;layer.layerId=area.layers.get(i);layer.difficultyId=area.difficulties.get(i);layer.status=i==0?1:0;
            for(int n=0;n<plan.roomTypes.size();n++) {
                var block=blocks.get(n%blocks.size());var group=floor.getGroups().get(block.monster);
                if(group==null||group.getMonsterList()==null||group.getMonsterList().size()<3)throw new IllegalStateException("DU combat slots absent");
                var anchorGroup=floor.getGroups().get(block.area);if(anchorGroup==null||anchorGroup.getAnchorList()==null||anchorGroup.getAnchorList().isEmpty())throw new IllegalStateException("DU room anchor absent");
                var anchor=anchorGroup.getAnchorList().get(0);var room=new RogueTournProgress.Room();
                room.uniqueId=++uid;room.index=n+1;room.type=plan.roomTypes.get(n);room.compositionType=room.type;room.level=area.guide?1:plan.cardLevels.get(n);
                // Native Guide103 preset9007 is Blank composition22, level1. It completes only after its real starter Equation answer.
                if(area.guide&&i==0&&n==0){var preset=guides.get(area.id);room.type=14;room.compositionType=preset.composition;room.level=preset.level;room.guideSetup=true;}
                if(!compositions.contains(((long)room.compositionType<<32)|Integer.toUnsignedLong(room.level)))throw new IllegalStateException("Native DU card composition/level absent");
                if(room.level<=0)throw new IllegalStateException("DU room level invalid");
                room.roomId=Math.addExact(Math.multiplyExact(entry.getId(),100),n%blocks.size()+1);room.planeId=plan.planeId;room.floorId=entry.getFloorID();room.entranceId=entry.getId();
                room.anchorGroup=block.area;room.anchorId=anchor.getID();room.pos=anchor.getPos().clone();room.rot=anchor.getRot().clone();room.status=i==0&&n==0?2:0;
                room.groups.add(block.area);room.groups.add(block.monster);
                for(var simple:floor.getSimpleGroupList()) {var g=floor.getGroups().get(simple.getID());if(g!=null&&!simple.isIsDelete()&&!simple.getName().contains("RogueModule_Tournament")&&!simple.getName().contains("Tpl_")&&g.getLoadSide()==GroupInfo.GroupLoadSide.Server&&g.isLoadOnInitial())room.groups.add(g.getId());}
                room.groups=room.groups.stream().distinct().sorted().toList();
                if(room.type!=14)for(int s=0;s<3;s++) {var draw=draw(random);var m=new RogueTournProgress.Monster();m.groupId=block.monster;m.configId=group.getMonsterList().get(s).getID();m.npcId=draw.npcId;m.rogueMonsterId=draw.id;m.stageId=draw.stageId;m.level=area.guide?room.level:ladder.get(Math.min(n,ladder.size()-1));room.monsters.add(m);}
                layer.rooms.add(room);
            }
            run.layers.add(layer);
        }
        return run;
    }
    private MonsterRow draw(SplittableRandom random) {double total=monsters.stream().mapToDouble(MonsterRow::weight).sum(),roll=random.nextDouble(total);for(var m:monsters){roll-=m.weight;if(roll<0)return m;}return monsters.get(monsters.size()-1);}
    private void ensureRoomGroups(FloorInfo floor){synchronized(floor){for(var simple:floor.getSimpleGroupList()){
        String name=simple.getName();if(simple.isIsDelete()||floor.getGroups().containsKey(simple.getID())||!(name.contains("RogueModule_Tournament_Area")||name.contains("RogueModule_Tournament_Content_Monster")))continue;
        Path file=resourceRoot.resolve(simple.getGroupPath()).normalize();if(!file.startsWith(resourceRoot))throw new IllegalStateException("DU group escaped resource directory");
        if(!Files.isRegularFile(file))file=resourceRoot.resolve(simple.getGroupPath().replace("/RuntimeGroup","/SharedRuntimeGroup")).normalize();
        if(!file.startsWith(resourceRoot)||!Files.isRegularFile(file))throw new IllegalStateException("Missing DU authored group "+simple.getID());
        try(var reader=Files.newBufferedReader(file,StandardCharsets.UTF_8)){var group=ResourceLoader.getGson().fromJson(reader,GroupInfo.class);group.setId(simple.getID());if(group.getPropList()!=null)for(var prop:group.getPropList())prop.setGroup(group);floor.getGroups().put(group.getId(),group);}catch(IOException|JsonParseException failure){throw new IllegalStateException("Invalid DU authored group "+simple.getID(),failure);}
    }}}
    private record Block(int area,int monster) {}
    private static List<Block> blocks(FloorInfo floor) {List<Block> result=new ArrayList<>();int area=0,monster=0;for(var simple:floor.getSimpleGroupList()){if(simple.isIsDelete())continue;String name=simple.getName();if(name.contains("RogueModule_Tournament_Area")){if(area>0&&monster>0)result.add(new Block(area,monster));area=simple.getID();monster=0;}else if(area>0&&name.contains("RogueModule_Tournament_Content_Monster"))monster=simple.getID();}if(area>0&&monster>0)result.add(new Block(area,monster));return result;}
    private static JsonElement value(JsonObject row,String clean,String old){return row.has(clean)?row.get(clean):row.get(old);}
    private static int nonnegative(JsonObject p,String key){int value=p.get(key).getAsInt();if(value<0)throw new IllegalArgumentException("Negative DU policy "+key);return value;}
    private static List<Integer> ints(JsonArray a){List<Integer> r=new ArrayList<>();if(a!=null)for(var e:a)r.add(e.getAsInt());return List.copyOf(r);}
    private static JsonArray table(Path dir,String name)throws IOException{try(var reader=Files.newBufferedReader(dir.resolve(name+".json"),StandardCharsets.UTF_8)){return JsonParser.parseReader(reader).getAsJsonArray();}}
}
