package emu.lunarcore.game.rogue;

import com.google.gson.*;
import emu.lunarcore.LunarCore;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Current finite conversation graphs paired with an explicit, pinned reference effect policy. */
final class RogueOccurrenceCatalog {
    static final String POLICY = "pinned_classic_occurrence_catalog_v3";
    record Transition(int option,int event,List<Integer> nextOptions) {}
    record Entry(int npc, int progress, List<Integer> options, boolean clientFinish, List<Integer> initialOptions, List<Transition> transitions) {
        boolean staged(){return !transitions.isEmpty();}
    }
    record Draft(int group, int count) {}
    record Outcome(int coin, List<RogueProgress.Blessing> blessings, List<RogueProgress.Blessing> removedBlessings, Draft draft, long randomState, List<RogueProgress.Actor> actors, boolean actorChanged, List<Integer> events, List<Integer> nextOptions, RogueProgress.DialogueBattle battle, RogueProgress.BlessingReforge reforge, boolean directBuffGranted, List<RogueProgress.Curio> curios) {}
    private static final class Holder { static final RogueOccurrenceCatalog VALUE = load(); }
    private final List<Entry> entries;
    private final JsonObject effects;
    private final Map<Integer,List<Integer>> reforgeRarities;
    private record PathOption(int aeon, String name, List<Integer> conditions) {}
    private final Map<Integer,PathOption> pathOptions;
    private final Map<Integer,List<Integer>> battleRewardPaths;
    private final Set<Integer> enhancedBattleOptions;
    private record Argument(int arg,List<Integer> params) {}
    private final Map<Integer,List<Argument>> dynamicOptions;
    private final Map<Integer,Integer> exchangeRewardLevels;
    private final Map<Integer,List<Integer>> battleRewardGroups;
    private record UpgradedBattleReward(int group,List<String> categories,int count) {}
    private final Map<Integer,UpgradedBattleReward> upgradedBattleRewards;
    private RogueOccurrenceCatalog(List<Entry> entries, JsonObject effects, Map<Integer,List<Integer>> reforgeRarities, Map<Integer,PathOption> pathOptions, Map<Integer,List<Integer>> battleRewardPaths, Set<Integer> enhancedBattleOptions,Map<Integer,List<Argument>> dynamicOptions,Map<Integer,Integer> exchangeRewardLevels,Map<Integer,List<Integer>> battleRewardGroups,Map<Integer,UpgradedBattleReward> upgradedBattleRewards) {
        this.entries=List.copyOf(entries);this.effects=effects;this.reforgeRarities=Map.copyOf(reforgeRarities);this.pathOptions=Map.copyOf(pathOptions);this.battleRewardPaths=Map.copyOf(battleRewardPaths);this.enhancedBattleOptions=Set.copyOf(enhancedBattleOptions);
        this.dynamicOptions=Map.copyOf(dynamicOptions);
        this.exchangeRewardLevels=Map.copyOf(exchangeRewardLevels);
        this.battleRewardGroups=Map.copyOf(battleRewardGroups);
        this.upgradedBattleRewards=Map.copyOf(upgradedBattleRewards);
    }
    static RogueOccurrenceCatalog get() { return Holder.VALUE; }
    List<Entry> entries() { return entries; }
    Entry entry(int npc) { return entries.stream().filter(e->e.npc()==npc).findFirst().orElse(null); }
    boolean waitsForClientFinish(RogueProgress.Dialogue state) {var entry=entry(state.npcConfigId);return POLICY.equals(state.policyId)&&entry!=null&&entry.clientFinish();}
    boolean accepts(RogueProgress.Dialogue state,int option) { var entry=entry(state.npcConfigId);return POLICY.equals(state.policyId)&&entry!=null&&entry.progress()==state.progress&&entry.options().contains(option)&&(!entry.staged()||state.options.contains(option))&&effects.has(Integer.toString(option)); }
    private static RogueOccurrenceCatalog load() {
        try(var stream=RogueOccurrenceCatalog.class.getResourceAsStream("/rogue4752/classic-occurrences-v3.json")) {
            if(stream==null)throw new IllegalStateException("Missing occurrence catalog");
            var root=JsonParser.parseString(new String(stream.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            if(!POLICY.equals(root.get("policyId").getAsString()))throw new IllegalStateException("Unknown occurrence policy");
            var resources=Path.of(LunarCore.getConfig().getResourceDir()).toAbsolutePath().normalize();
            String prefix="StarRail_4.7.dev/DUMP/Resources/";
            for(var value:root.getAsJsonArray("sources")) {
                var pin=value.getAsJsonObject();String path=pin.get("path").getAsString().replace('\\','/');if(!path.startsWith(prefix))continue;
                var file=resources.resolve(path.substring(prefix.length())).normalize();
                if(!file.startsWith(resources)||!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))).equals(pin.get("sha256").getAsString()))throw new IllegalStateException("Occurrence graph differs: "+path);
            }
            var entries=new ArrayList<Entry>();var seen=new HashSet<Integer>();
            for(var value:root.getAsJsonArray("entries")) {
                var row=value.getAsJsonObject();int npc=row.get("npc").getAsInt();var options=ints(row,"options");
                if(!seen.add(npc)||options.isEmpty())throw new IllegalStateException("Invalid occurrence entry");
                var initial=row.has("initialOptions")?ints(row,"initialOptions"):options;var transitions=new ArrayList<Transition>();var routes=new HashSet<String>();
                if(row.has("transitions"))for(var element:row.getAsJsonArray("transitions")){
                    var transition=element.getAsJsonObject();int option=transition.get("option").getAsInt(),event=transition.get("event").getAsInt();var next=ints(transition,"nextOptions");
                    if(!options.contains(option)||event<0||!options.containsAll(next)||!routes.add(option+":"+event))throw new IllegalStateException("Invalid occurrence transition");
                    transitions.add(new Transition(option,event,next));
                }
                if(initial.isEmpty()||!options.containsAll(initial))throw new IllegalStateException("Invalid initial occurrence choices");
                entries.add(new Entry(npc,row.get("progress").getAsInt(),options,row.has("clientFinish")&&row.get("clientFinish").getAsBoolean(),initial,List.copyOf(transitions)));
            }
            var reforgeRarities=new HashMap<Integer,List<Integer>>();
            for(var field:root.getAsJsonObject("reforgeSourceRarities").entrySet()){
                var rarities=field.getValue().getAsJsonArray().asList().stream().map(JsonElement::getAsInt).distinct().sorted().toList();
                if(rarities.isEmpty()||rarities.stream().anyMatch(r->r<1||r>3)||!root.getAsJsonObject("effects").has(field.getKey()))throw new IllegalStateException("Invalid reforge rarity policy");
                reforgeRarities.put(Integer.parseInt(field.getKey()),rarities);
            }
            var pathOptions=new HashMap<Integer,PathOption>();
            if(root.has("pathOptions"))for(var field:root.getAsJsonObject("pathOptions").entrySet()){
                int id=Integer.parseInt(field.getKey());var value=field.getValue().getAsJsonObject();
                var rule=new PathOption(value.get("aeon").getAsInt(),value.get("name").getAsString(),ints(value,"conditions"));
                var effect=root.getAsJsonObject("effects").getAsJsonObject(field.getKey());
                if(rule.aeon()<1||rule.aeon()>7||rule.conditions().isEmpty()||effect==null
                        ||!rule.conditions().equals(ints(effect,"ConditionIDList"))||!rule.name().equals(text(effect,"AeonOption"))
                        ||entries.stream().noneMatch(e->e.options().contains(id)))throw new IllegalStateException("Invalid occurrence path policy");
                pathOptions.put(id,rule);
            }
            var battleRewardPaths=new HashMap<Integer,List<Integer>>();
            if(root.has("battleRewardPaths"))for(var field:root.getAsJsonObject("battleRewardPaths").entrySet()){
                int id=Integer.parseInt(field.getKey());var paths=field.getValue().getAsJsonArray().asList().stream().map(JsonElement::getAsInt).toList();
                var effect=root.getAsJsonObject("effects").getAsJsonObject(field.getKey());
                if(paths.isEmpty()||paths.size()>2||paths.stream().distinct().count()!=paths.size()||paths.stream().anyMatch(p->p<1||p>7)
                        ||effect==null||!"TriggerBattle".equals(text(effect,"RogueEffectType"))||ints(effect,"RogueEffectParamList").size()!=1
                        ||entries.stream().noneMatch(e->e.clientFinish()&&e.options().contains(id)))throw new IllegalStateException("Invalid occurrence battle reward policy");
                battleRewardPaths.put(id,paths);
            }
            var enhancedBattleOptions=new HashSet<Integer>();
            if(root.has("enhancedBattleOptions"))for(int id:ints(root,"enhancedBattleOptions")){
                var effect=root.getAsJsonObject("effects").getAsJsonObject(Integer.toString(id));
                if(!enhancedBattleOptions.add(id)||battleRewardPaths.containsKey(id)||effect==null
                        ||!"TriggerBattle".equals(text(effect,"RogueEffectType"))||ints(effect,"RogueEffectParamList").size()!=1
                        ||entries.stream().noneMatch(e->e.clientFinish()&&e.options().contains(id)))throw new IllegalStateException("Invalid upgraded occurrence battle reward policy");
            }
            var dynamicOptions=new HashMap<Integer,List<Argument>>();
            if(root.has("dynamicOptions"))for(var field:root.getAsJsonObject("dynamicOptions").entrySet()){
                int id=Integer.parseInt(field.getKey());var rule=field.getValue().getAsJsonObject();
                var effect=root.getAsJsonObject("effects").getAsJsonObject(field.getKey());
                boolean battle=effect!=null&&"TriggerBattle".equals(text(effect,"RogueEffectType"));
                if(effect==null||!battle&&!"EnhanceRogueBuff".equals(text(effect,"RogueEffectType"))
                        ||!effect.has("DynamicContentID")||effect.get("DynamicContentID").getAsInt()!=rule.get("contentId").getAsInt()
                        ||!ints(effect,"CostParamList").isEmpty()||!text(effect,"CostType").isEmpty()
                        ||(!ints(effect,"ConditionIDList").isEmpty()||effect.has("AeonOption"))&&(!battle||!pathOptions.containsKey(id))
                        ||entries.stream().noneMatch(e->e.options().contains(id)&&(!battle||e.clientFinish())))throw new IllegalStateException("Invalid dynamic occurrence option");
                var variants=new ArrayList<Argument>();var ids=new HashSet<Integer>();
                for(var item:rule.getAsJsonArray("variants")){
                    var row=item.getAsJsonObject();int arg=row.get("arg").getAsInt();var params=ints(row,"params");
                    if(arg<=0||!ids.add(arg)||params.size()!=(battle?1:2)||params.getFirst()<=0||!battle&&(params.get(1)<1||params.get(1)>32))
                        throw new IllegalStateException("Invalid dynamic occurrence argument");
                    variants.add(new Argument(arg,params));
                }
                if(variants.isEmpty())throw new IllegalStateException("Empty dynamic occurrence pool");
                variants.sort(Comparator.comparingInt(Argument::arg));dynamicOptions.put(id,List.copyOf(variants));
            }
            var exchangeRewardLevels=new HashMap<Integer,Integer>();
            if(root.has("exchangeRewardLevels"))for(var field:root.getAsJsonObject("exchangeRewardLevels").entrySet()){
                int id=Integer.parseInt(field.getKey()),level=field.getValue().getAsInt();
                var effect=root.getAsJsonObject("effects").getAsJsonObject(field.getKey());
                if(level!=2||effect==null||!"ReplaceRogueBuff".equals(text(effect,"RogueEffectType"))||ints(effect,"RogueEffectParamList").size()!=4
                        ||entries.stream().noneMatch(e->e.options().contains(id)))throw new IllegalStateException("Invalid exchange reward level");
                exchangeRewardLevels.put(id,level);
            }
            var battleRewardGroups=new HashMap<Integer,List<Integer>>();
            if(root.has("battleRewardGroups"))for(var field:root.getAsJsonObject("battleRewardGroups").entrySet()){
                int id=Integer.parseInt(field.getKey());var groups=field.getValue().getAsJsonArray().asList().stream().map(JsonElement::getAsInt).toList();
                var effect=root.getAsJsonObject("effects").getAsJsonObject(field.getKey());
                if(groups.isEmpty()||groups.size()>2||groups.stream().anyMatch(g->g<=0)||effect==null||!"TriggerBattle".equals(text(effect,"RogueEffectType"))
                        ||!dynamicOptions.containsKey(id)||battleRewardPaths.containsKey(id)||enhancedBattleOptions.contains(id))throw new IllegalStateException("Invalid occurrence group reward policy");
                battleRewardGroups.put(id,groups);
            }
            var upgradedBattleRewards=new HashMap<Integer,UpgradedBattleReward>();
            if(root.has("upgradedBattleRewards"))for(var field:root.getAsJsonObject("upgradedBattleRewards").entrySet()){
                int id=Integer.parseInt(field.getKey());var row=field.getValue().getAsJsonObject();
                var categories=row.getAsJsonArray("categories").asList().stream().map(JsonElement::getAsString).toList();
                var rule=new UpgradedBattleReward(row.get("group").getAsInt(),categories,row.get("count").getAsInt());
                var effect=root.getAsJsonObject("effects").getAsJsonObject(field.getKey());
                if(rule.group()<=0||rule.count()<1||rule.count()>2||categories.isEmpty()||categories.size()>3||categories.stream().distinct().count()!=categories.size()
                        ||categories.stream().anyMatch(c->!Set.of("Common","Rare","Legendary").contains(c))||effect==null||!"TriggerBattle".equals(text(effect,"RogueEffectType"))
                        ||!dynamicOptions.containsKey(id)||battleRewardPaths.containsKey(id)||battleRewardGroups.containsKey(id)||enhancedBattleOptions.contains(id))throw new IllegalStateException("Invalid filtered upgraded battle policy");
                upgradedBattleRewards.put(id,rule);
            }
            return new RogueOccurrenceCatalog(entries,root.getAsJsonObject("effects"),reforgeRarities,pathOptions,battleRewardPaths,enhancedBattleOptions,dynamicOptions,exchangeRewardLevels,battleRewardGroups,upgradedBattleRewards);
        } catch(Exception failure) { throw new IllegalStateException("Occurrence policy unavailable",failure); }
    }
    private static List<Integer> ints(JsonObject row,String key) { return row.getAsJsonArray(key).asList().stream().map(JsonElement::getAsInt).toList(); }
    private static String text(JsonObject row,String key) { return row.has(key)?row.get(key).getAsString():""; }
    /** Called only while constructing a new dialogue, before it is attached to the room. */
    void initialize(RogueProgress.Dialogue state){
        if(!state.arguments.isEmpty())throw new IllegalArgumentException("Dialogue arguments already initialized");
        var entry=entry(state.npcConfigId);if(entry==null)return;
        var random=new Plan();random.random=state.randomState;
        for(int option:entry.options()){
            var variants=dynamicOptions.get(option);if(variants==null)continue;
            var selected=variants.get(random.roll(variants.size()));var argument=new RogueProgress.DialogueArgument();
            argument.option=option;argument.arg=selected.arg();state.arguments.add(argument);
        }
        state.randomState=random.random;
    }
    int argument(RogueProgress.Dialogue state,int option){
        var variants=dynamicOptions.get(option);if(variants==null)return 0;
        var matches=state.arguments==null?List.<RogueProgress.DialogueArgument>of():state.arguments.stream().filter(a->a.option==option).toList();
        return matches.size()==1&&variants.stream().anyMatch(a->a.arg()==matches.getFirst().arg)?matches.getFirst().arg:0;
    }
    private static final class Plan {
        int coin; long random; Draft draft; boolean actorChanged,directBuffGranted;
        RogueProgress.DialogueBattle battle;
        RogueProgress.BlessingReforge reforge;
        final List<RogueProgress.Actor> actors=new ArrayList<>();
        final List<RogueProgress.Blessing> blessings=new ArrayList<>();
        final List<RogueProgress.Blessing> removedBlessings=new ArrayList<>();
        final List<RogueProgress.Curio> curios=new ArrayList<>();
        final List<Integer> events=new ArrayList<>();
        int roll(int bound) { if(bound<=0)throw new IllegalArgumentException("Invalid occurrence draw");long x=random==0?0x4d595df4d0f33173L:random;x^=x<<13;x^=x>>>7;x^=x<<17;random=x;return (int)Long.remainderUnsigned(x,bound); }
    }
    Outcome plan(RogueProgress.Run run,RogueProgress.Dialogue dialogue,int option) {
        return plan(run,dialogue,option,run.actors);
    }
    Outcome plan(RogueProgress.Run run,RogueProgress.Dialogue dialogue,int option,List<RogueProgress.Actor> actors) {
        if(!accepts(dialogue,option))throw new IllegalArgumentException("Foreign occurrence option");
        var plan=new Plan();plan.coin=run.coin;plan.random=dialogue.randomState;
        for(var b:run.blessings)plan.blessings.add(new RogueProgress.Blessing(b.id,b.level));
        plan.curios.addAll(RogueCurios.copy(run.curios));
        for(var actor:actors){var copy=new RogueProgress.Actor();copy.id=actor.id;copy.hp=actor.hp;copy.sp=actor.sp;plan.actors.add(copy);}
        apply(run,dialogue,plan,option,new HashSet<>());
        var entry=entry(dialogue.npcConfigId);var events=new ArrayList<Integer>();List<Integer> next=List.of();
        if(entry.staged()){
            var watched=entry.transitions().stream().map(Transition::event).filter(id->id>0).collect(java.util.stream.Collectors.toSet());
            events.addAll(plan.events.stream().filter(watched::contains).distinct().toList());
            var transitions=entry.transitions().stream().filter(t->t.option()==option&&(t.event()==0?events.isEmpty():events.size()==1&&events.getFirst()==t.event())).toList();
            if(transitions.size()!=1)throw new IllegalArgumentException("Ambiguous occurrence transition");next=transitions.getFirst().nextOptions();
        }
        if(plan.battle!=null&&(plan.draft!=null||!next.isEmpty()))throw new IllegalArgumentException("Battle requires a terminal, reward-free dialogue tail");
        if(plan.reforge!=null&&(plan.battle!=null||plan.draft!=null||!next.isEmpty()))throw new IllegalArgumentException("Reforge requires an independent terminal choice");
        return new Outcome(plan.coin,plan.blessings,List.copyOf(plan.removedBlessings),plan.draft,plan.random,plan.actors,plan.actorChanged,List.copyOf(events),next,plan.battle,plan.reforge,plan.directBuffGranted,plan.curios);
    }
    private void apply(RogueProgress.Run run,RogueProgress.Dialogue dialogue,Plan p,int id,Set<Integer> stack) {
        if(stack.size()>=24||!stack.add(id))throw new IllegalArgumentException("Cyclic occurrence effect");
        try {
            p.events.add(id);
            var row=effects.getAsJsonObject(Integer.toString(id));if(row==null)throw new IllegalArgumentException("Unknown occurrence effect");
            List<Integer> dynamicParams=null;
            if(row.has("DynamicContentID")){
                var variants=dynamicOptions.get(id);int arg=argument(dialogue,id);
                if(variants==null||arg==0)throw new IllegalArgumentException("Unresolved occurrence dynamic content");
                dynamicParams=variants.stream().filter(a->a.arg()==arg).findFirst().orElseThrow().params();
            }
            var path=pathOptions.get(id);
            if(path!=null){
                // Only pinned option/condition/name tuples are interpreted as the selected path.
                // Owning a path's blessing or avatar is not a substitute for selecting that path.
                if(run.aeonId!=path.aeon()||RogueGameData.aeon(path.aeon())==null)throw new IllegalArgumentException("Occurrence path not selected");
            }else if(!ints(row,"ConditionIDList").isEmpty()||row.has("AeonOption"))throw new IllegalArgumentException("Unresolved occurrence condition");
            var cost=ints(row,"CostParamList");int charge=0;
            switch(text(row,"CostType")) {
                case ""->{if(!cost.isEmpty())throw new IllegalArgumentException("Unresolved occurrence cost");}
                case "CostItemValue","CostItemPercent"->{if(cost.size()!=2||cost.get(0)!=31||cost.get(1)<0)throw new IllegalArgumentException("Invalid occurrence cost");charge="CostItemValue".equals(text(row,"CostType"))?cost.get(1):Math.toIntExact((long)p.coin*cost.get(1)/100);}
                case "CostHpCurrentPercent"->{
                    if(cost.size()!=1||cost.getFirst()<0||cost.getFirst()>100||run.roster.isEmpty())throw new IllegalArgumentException("Invalid HP cost");
                    boolean alive=false;
                    for(int avatar:run.roster){
                        var actor=p.actors.stream().filter(a->a.id==avatar).findFirst().orElseThrow(()->new IllegalArgumentException("Missing occurrence actor"));
                        if(actor.hp<0||actor.hp>10000)throw new IllegalArgumentException("Invalid actor HP");
                        if(actor.hp>0){alive=true;actor.hp=Math.max(1,actor.hp-(int)((long)actor.hp*cost.getFirst()/100));}
                    }
                    if(!alive)throw new IllegalArgumentException("No living occurrence actor");p.actorChanged=true;
                }
                case "CostHpMaxPercent"->{
                    if(cost.size()!=1||cost.getFirst()<0||cost.getFirst()>100||run.roster.isEmpty())throw new IllegalArgumentException("Invalid max HP cost");
                    boolean alive=false;int delta=(int)(10000L*cost.getFirst()/100);
                    for(int avatar:run.roster){
                        var actor=p.actors.stream().filter(a->a.id==avatar).findFirst().orElseThrow(()->new IllegalArgumentException("Missing occurrence actor"));
                        if(actor.hp<0||actor.hp>10000)throw new IllegalArgumentException("Invalid actor HP");
                        if(actor.hp>0){alive=true;actor.hp=Math.max(1,actor.hp-delta);}
                    }
                    if(!alive)throw new IllegalArgumentException("No living occurrence actor");p.actorChanged=true;
                }
                default->throw new IllegalArgumentException("Unsupported occurrence cost");
            }
            if(charge>p.coin)throw new IllegalArgumentException("Insufficient fragments");p.coin-=charge;
            var args=dynamicParams==null?ints(row,"RogueEffectParamList"):dynamicParams;
            switch(text(row,"RogueEffectType")) {
                case "TriggerRogueBuffReforge"->{
                    var rarities=reforgeRarities.get(id);
                    if(rarities==null||args.size()!=6||args.get(1)!=0||args.get(2)!=1||args.get(4)!=7||args.get(5)!=1||p.reforge!=null)throw new IllegalArgumentException("Unsupported reforge rule");
                    p.reforge=RogueBlessingReforge.plan(run,p.blessings,p.random,args.get(0),args.get(3),args.get(4),rarities);
                }
                case "TriggerBattle"->{
                    if(args.size()!=1||p.battle!=null)throw new IllegalArgumentException("Invalid occurrence battle");
                    p.battle=RogueDialogueBattle.plan(args.getFirst());
                    var paths=battleRewardPaths.get(id);if(paths!=null)RogueDialogueBattle.planRewards(run,p.battle,paths);
                    if(enhancedBattleOptions.contains(id))RogueDialogueBattle.planEnhancedReward(run,p.battle);
                    var groups=battleRewardGroups.get(id);if(groups!=null)RogueDialogueBattle.planGroupRewards(run,p.battle,groups);
                    var upgraded=upgradedBattleRewards.get(id);if(upgraded!=null)RogueDialogueBattle.planUpgradedGroupRewards(run,p.battle,upgraded.group(),upgraded.categories(),upgraded.count());
                }
                case ""->{if(!args.isEmpty())throw new IllegalArgumentException("Unknown occurrence effect parameters");}
                case "ChangeLineupData"->{
                    if(args.size()!=3||args.get(0)<0||args.get(0)>100||args.get(1)<0||args.get(1)>100||args.get(2)<0||args.get(2)>1||run.roster.isEmpty())throw new IllegalArgumentException("Unsupported occurrence recovery");
                    int hpAdd=(int)(10000L*args.get(0)/100),spAdd=(int)(10000L*args.get(1)/100);boolean revive=args.get(2)==1;
                    for(int avatar:run.roster){
                        var actor=p.actors.stream().filter(a->a.id==avatar).findFirst().orElseThrow(()->new IllegalArgumentException("Missing recovery actor"));
                        if(actor.hp<0||actor.hp>10000||actor.sp<0||actor.sp>10000)throw new IllegalArgumentException("Invalid recovery state");
                        if(actor.hp==0&&revive){actor.hp=Math.min(10000,Math.max(1,hpAdd));p.actorChanged=true;}
                        else if(actor.hp>0&&hpAdd>0&&actor.hp<10000){actor.hp=Math.min(10000,actor.hp+hpAdd);p.actorChanged=true;}
                        if(actor.hp>0&&spAdd>0&&actor.sp<10000){actor.sp=Math.min(10000,actor.sp+spAdd);p.actorChanged=true;}
                    }
                }
                case "GetItem"->{if(args.size()!=3||args.get(0)!=31||args.get(1)<=0)throw new IllegalArgumentException("Invalid occurrence reward");p.coin=Math.addExact(p.coin,args.get(1));}
                case "GetItemByPercent"->{if(args.size()!=3||args.get(0)!=31||args.get(1)<=0||args.get(1)>1000)throw new IllegalArgumentException("Invalid percent occurrence reward");int gain=Math.toIntExact((long)p.coin*args.get(1)/100);p.coin=Math.addExact(p.coin,gain);}
                case "TriggerDialogueEventList"->{for(int child:args)apply(run,dialogue,p,child,stack);}
                case "TriggerRandomEventList"->{if(args.size()%2!=0)throw new IllegalArgumentException("Invalid occurrence weights");int sum=0;for(int i=1;i<args.size();i+=2){if(args.get(i)<=0)throw new IllegalArgumentException("Nonpositive occurrence weight");sum=Math.addExact(sum,args.get(i));}int roll=p.roll(sum);for(int i=0;i<args.size();i+=2){roll-=args.get(i+1);if(roll<0){apply(run,dialogue,p,args.get(i),stack);break;}}}
                case "TriggerRogueBuffSelect"->{if(args.size()!=3||args.get(2)<=0||args.get(2)>32)throw new IllegalArgumentException("Invalid occurrence draft");var pool=RogueGameData.pool(args.get(0)).stream().filter(b->RogueManager.allowedBuff(run,b)).toList();if(pool.isEmpty()||pool.stream().noneMatch(b->p.blessings.stream().noneMatch(owned->owned.id==b.MazeBuffID&&owned.level>=b.MazeBuffLevel)))throw new IllegalArgumentException("No eligible occurrence blessings");if(p.draft!=null&&p.draft.group()!=args.get(0))throw new IllegalArgumentException("Conflicting occurrence draft pools");p.draft=new Draft(args.get(0),Math.addExact(p.draft==null?0:p.draft.count(),args.get(2)));}
                case "GetRogueMiracle"->{
                    if(args.size()!=2)throw new IllegalArgumentException("Invalid curio grant");
                    RogueCurios.grant(p.curios,args.getFirst(),args.get(1));
                }
                case "DestroyRogueMiracle"->{
                    if(args.size()!=2)throw new IllegalArgumentException("Invalid curio destruction");
                    p.coin=RogueCurios.destroy(p.curios,args.getFirst(),args.get(1),p.coin);
                }
                case "RepairRogueMiracle"->{
                    if(args.size()!=2)throw new IllegalArgumentException("Invalid curio repair");
                    RogueCurios.repair(p.curios,args.getFirst(),args.get(1));
                }
                case "RemoveRogueMiracle"->{
                    if(args.size()!=2)throw new IllegalArgumentException("Invalid curio removal");
                    RogueCurios.remove(p.curios,args.getFirst(),args.get(1));
                }
                case "RemoveRogueBuff"->{
                    if(args.size()!=2||args.getFirst()<=0||args.get(1)<=0||args.get(1)>32)throw new IllegalArgumentException("Invalid blessing removal");
                    var sourceIds=RogueGameData.pool(args.getFirst()).stream().map(b->b.MazeBuffID).collect(java.util.stream.Collectors.toSet());
                    var eligible=p.blessings.stream().filter(b->sourceIds.contains(b.id)).sorted(Comparator.comparingInt(b->b.id)).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
                    if(eligible.size()<args.get(1))throw new IllegalArgumentException("Insufficient blessings to remove");
                    for(int n=0;n<args.get(1);n++){var removed=eligible.remove(p.roll(eligible.size()));p.blessings.remove(removed);p.removedBlessings.add(removed);}
                }
                case "GetRogueBuff"->{
                    if(args.size()!=2||args.getFirst()<=0||args.get(1)<1||args.get(1)>32)throw new IllegalArgumentException("Invalid direct occurrence reward");
                    var candidates=new TreeMap<Integer,RogueGameData.Buff>();
                    for(var buff:RogueGameData.pool(args.getFirst()))if(buff.MazeBuffLevel==1&&"Normal".equals(buff.BattleEventBuffType)&&RogueManager.allowedBuff(run,buff)
                            &&p.blessings.stream().noneMatch(b->b.id==buff.MazeBuffID))candidates.putIfAbsent(buff.MazeBuffID,buff);
                    if(candidates.size()<args.get(1))throw new IllegalArgumentException("Insufficient direct occurrence rewards");
                    var rewards=new ArrayList<>(candidates.values());
                    for(int n=0;n<args.get(1);n++){var buff=rewards.remove(p.roll(rewards.size()));p.blessings.add(new RogueProgress.Blessing(buff.MazeBuffID,buff.MazeBuffLevel));}
                    p.directBuffGranted=true;
                }
                case "EnhanceRogueBuff"->{
                    if(args.size()!=2||args.get(1)<=0)throw new IllegalArgumentException("Invalid occurrence enhancement");
                    var ids=RogueGameData.pool(args.get(0)).stream().map(b->b.MazeBuffID).collect(java.util.stream.Collectors.toSet());
                    var eligible=p.blessings.stream().filter(b->ids.contains(b.id)&&NativeRogueEnhance4752.offer(b)!=null).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
                    if(eligible.isEmpty())throw new IllegalArgumentException("No eligible occurrence enhancement");
                    for(int n=0;n<args.get(1)&&!eligible.isEmpty();n++){var b=eligible.remove(p.roll(eligible.size()));b.level=NativeRogueEnhance4752.offer(b).nextLevel();}
                }
                case "ReplaceRogueBuff"->{
                    if(args.size()!=4||args.get(0)<=0||args.get(2)<=0||args.get(1)<=0||args.get(1)>32||args.get(3)<=0||args.get(3)>32)throw new IllegalArgumentException("Invalid blessing exchange");
                    var sourceIds=RogueGameData.pool(args.get(0)).stream().map(b->b.MazeBuffID).collect(java.util.stream.Collectors.toSet());
                    var ownedIds=new HashSet<Integer>();
                    for(var blessing:p.blessings)if(!ownedIds.add(blessing.id))throw new IllegalArgumentException("Duplicate owned blessing");
                    var eligible=p.blessings.stream().filter(b->sourceIds.contains(b.id)).sorted(Comparator.comparingInt(b->b.id)).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
                    if(eligible.size()<args.get(1))throw new IllegalArgumentException("Insufficient exchange blessings");
                    for(int n=0;n<args.get(1);n++){
                        var removed=eligible.remove(p.roll(eligible.size()));p.blessings.remove(removed);p.removedBlessings.add(removed);ownedIds.remove(removed.id);
                    }
                    // The exchange grants the pinned target level without a draft. Draw distinct IDs
                    // from the current pool after discards; retained IDs are never overwritten.
                    var candidates=new TreeMap<Integer,RogueGameData.Buff>();
                    int targetLevel=exchangeRewardLevels.getOrDefault(id,1);
                    for(var buff:RogueGameData.pool(args.get(2)))if(buff.MazeBuffLevel==targetLevel&&RogueManager.allowedBuff(run,buff)&&!ownedIds.contains(buff.MazeBuffID))candidates.putIfAbsent(buff.MazeBuffID,buff);
                    if(candidates.size()<args.get(3))throw new IllegalArgumentException("Insufficient exchange reward pool");
                    var rewards=new ArrayList<>(candidates.values());
                    for(int n=0;n<args.get(3);n++){var buff=rewards.remove(p.roll(rewards.size()));p.blessings.add(new RogueProgress.Blessing(buff.MazeBuffID,buff.MazeBuffLevel));}
                }
                default->throw new IllegalArgumentException("Unsupported occurrence effect");
            }
        } finally { stack.remove(id); }
    }
}
