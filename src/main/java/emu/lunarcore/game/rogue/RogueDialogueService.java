package emu.lunarcore.game.rogue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import com.google.gson.*;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.NpcInfo;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.entity.EntityNpc;
import emu.lunarcore.proto.dialogue4752.RogueDialogueProtocol4752.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752;
import emu.lunarcore.server.packet.*;

/** Explicit finite Occurrence policy. Unlisted events never acquire zero-cost success. */
public final class RogueDialogueService {
    private static final String LEGACY_POLICY = "pinned_classic_event_projection_v1";
    private static final String POLICY = "pinned_m7h_classic_occurrence_v2";
    private RogueDialogueService() {}
    private record Effect(int fragments, int buffGroup) {}
    private record Definition(int id, int progress, List<Integer> options, Map<Integer,Effect> effects) {}
    private static final Map<Path,Optional<Definition>> CATALOG = new HashMap<>();
    private static boolean recognized(RogueProgress.Dialogue state) {
        return state != null && (LEGACY_POLICY.equals(state.policyId) || POLICY.equals(state.policyId) || RogueOccurrenceCatalog.POLICY.equals(state.policyId) || RogueStoryCatalog.POLICY.equals(state.policyId)) && state.handle > 0 && state.options != null;
    }
    public static boolean isClosed(RogueProgress.Dialogue state) { return recognized(state) && state.closed; }
    private static Definition definition() {
        var root = Path.of(LunarCore.getConfig().getResourceDir()).toAbsolutePath().normalize();
        synchronized (CATALOG) { return CATALOG.computeIfAbsent(root,RogueDialogueService::load).orElse(null); }
    }
    static JsonObject checkedResource(Path root, String relative, String expected) throws IOException {
        var path = root.resolve(relative).normalize();
        if (!path.startsWith(root)) throw new IOException("Dialogue resource outside root");
        var bytes = Files.readAllBytes(path);
        try {
            if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(expected)) throw new IOException("Dialogue resource version differs: " + relative);
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
        return JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
    }
    private static Optional<Definition> load(Path root) {
        try (var policy = RogueDialogueService.class.getResourceAsStream("/rogue4752/classic-dialogue-effects-v2.json")) {
            if (policy == null) throw new IOException("Missing Classic event policy");
            var rules = JsonParser.parseString(new String(policy.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            if (!POLICY.equals(rules.get("policyId").getAsString()) || rules.get("visualNpcId").getAsInt() != 3013 || rules.get("roomType").getAsInt() != 3
                    || !"fixed_supported_compatibility_pool".equals(rules.get("selection").getAsString())) throw new IOException("Invalid Classic event policy");
            int id = rules.get("npcConfigId").getAsInt(), progress = rules.get("progress").getAsInt();
            var npc = checkedResource(root,rules.get("npcPath").getAsString(),rules.get("npcSha256").getAsString());
            if (!"Event".equals(npc.get("DialogueType").getAsString())) throw new IOException("Not an event NPC");
            for (var value : npc.getAsJsonArray("DialogueList")) {
                var branch = value.getAsJsonObject(); if (branch.get("DialogueProgress").getAsInt() != progress) continue;
                var options = new TreeSet<Integer>(); collect(checkedResource(root,branch.get("DialoguePath").getAsString(),rules.get("actSha256").getAsString()),options);
                var displayed = new TreeSet<Integer>();
                for (var option : checkedResource(root,branch.get("OptionPath").getAsString(),rules.get("optSha256").getAsString()).getAsJsonArray("OptionList")) displayed.add(option.getAsJsonObject().get("OptionID").getAsInt());
                var effects = new TreeMap<Integer,Effect>();
                for (var item : rules.getAsJsonArray("effects")) {
                    var effect = item.getAsJsonObject(); int option = effect.get("optionId").getAsInt(), fragments = effect.get("fragments").getAsInt(), group = effect.get("buffGroup").getAsInt();
                    if (option <= 0 || fragments < 0 || group < 0 || fragments > 0 && group > 0 || effects.putIfAbsent(option,new Effect(fragments,group)) != null) throw new IOException("Invalid event effect");
                }
                if (options.isEmpty() || !options.equals(displayed) || !options.equals(effects.keySet())) throw new IOException("Current Act/Opt/effects differ");
                return Optional.of(new Definition(id,progress,List.copyOf(options),Map.copyOf(effects)));
            }
        } catch (IOException | RuntimeException unavailable) { LunarCore.getLogger().warn("Classic event policy unavailable: {}",unavailable.getMessage()); }
        return Optional.empty();
    }
    private static void collect(JsonElement value, Set<Integer> options) {
        if (value.isJsonArray()) for (var child : value.getAsJsonArray()) collect(child,options);
        else if (value.isJsonObject()) for (var field : value.getAsJsonObject().entrySet()) {
            if ("RogueOptionID".equals(field.getKey()) && field.getValue().isJsonPrimitive() && field.getValue().getAsInt() > 0) options.add(field.getValue().getAsInt());
            else collect(field.getValue(),options);
        }
    }
    private static RogueProgress.Room room(Player player, Scene scene) {
        var instance = player.getInstance(RogueInstance.class); if (instance == null) return null; var run = instance.getRun();
        if (run == null || !run.active || run.status != 1 || scene == null || player.getScene() != scene || scene.getEntityLoader() != RogueEntityLoader.INSTANCE) return null;
        var row = instance.roomData(); return row != null && (row.RogueRoomType == 3 || row.RogueRoomType == 4 || row.RogueRoomType == 8) ? run.currentRoom() : null;
    }
    /** A declared compatibility pool chooses40398; room content201 is not reinterpreted as an NPC ID. */
    public static RogueProgress.Dialogue npc(Player player, Scene scene, GroupInfo group, NpcInfo info) { synchronized (player) {
        var room = room(player,scene); if (room == null || info.getNPCID() != 3013) return null;
        if (room.dialogue != null) return recognized(room.dialogue) && room.dialogue.groupId == group.getId() && room.dialogue.instId == info.getID() ? room.dialogue : null;
        var roomData = player.getInstance(RogueInstance.class).roomData();
        if (roomData.RogueRoomType == 4) {
            var story = RogueStoryCatalog.get();
            if (!room.skipped && !room.cleared && story != null && story.matches(roomData, group.getId(), info.getID())) {
                var state = new RogueProgress.Dialogue(); state.policyId = RogueStoryCatalog.POLICY; state.handle = room.siteId;
                state.npcConfigId = story.npc(); state.progress = story.progress(); state.groupId = group.getId(); state.instId = info.getID();
                state.options.add(story.event()); room.dialogue = state; return state;
            }
            if (room.skipped || room.cleared) return null;
            // Route all non-story Encounter rooms through the occurrence catalog so no Encounter room is ever empty.
        } else if (roomData.RogueRoomType != 3) return null;
        var catalog=RogueOccurrenceCatalog.get();
        var available=new ArrayList<RogueOccurrenceCatalog.Entry>();
        for(var entry:catalog.entries()) {
            var trial=new RogueProgress.Dialogue();trial.policyId=RogueOccurrenceCatalog.POLICY;trial.npcConfigId=entry.npc();trial.progress=entry.progress();trial.randomState=room.siteId;trial.options.addAll(entry.initialOptions());
            catalog.initialize(trial);
            for(int option:entry.initialOptions())try{catalog.plan(player.getInstance(RogueInstance.class).getRun(),trial,option);available.add(entry);break;}catch(IllegalArgumentException unavailable){}
        }
        // Include the previously supported occurrence, preserving the established fallback and old saves.
        int choice=java.util.concurrent.ThreadLocalRandom.current().nextInt(available.size()+1);
        if(choice<available.size()) {
            var entry=available.get(choice);var state=new RogueProgress.Dialogue();state.policyId=RogueOccurrenceCatalog.POLICY;
            state.handle=room.siteId;state.npcConfigId=entry.npc();state.progress=entry.progress();state.groupId=group.getId();state.instId=info.getID();state.options.addAll(entry.initialOptions());state.randomState=java.util.concurrent.ThreadLocalRandom.current().nextLong();catalog.initialize(state);room.dialogue=state;
            if (player.getRogueProgress().discoveredEvents != null && !player.getRogueProgress().discoveredEvents.contains(entry.npc())) player.getRogueProgress().discoveredEvents.add(entry.npc());
            return state;
        }
        var graph = definition(); if (graph == null) return null;
        var state = new RogueProgress.Dialogue(); state.policyId = POLICY; state.handle = room.siteId; state.npcConfigId = graph.id(); state.progress = graph.progress(); state.groupId = group.getId(); state.instId = info.getID(); state.options.addAll(graph.options()); room.dialogue = state; return state;
    }}
    private static RogueProgress.Dialogue current(Player player) { var room = room(player,player.getScene()); return room != null && recognized(room.dialogue) ? room.dialogue : null; }
    private static Effect effect(RogueProgress.Dialogue state, int option) {
        if(RogueOccurrenceCatalog.POLICY.equals(state.policyId))return RogueOccurrenceCatalog.get().accepts(state,option)?new Effect(0,0):null;
        if (RogueStoryCatalog.POLICY.equals(state.policyId)) {
            var story = RogueStoryCatalog.get();
            return story != null && story.npc() == state.npcConfigId && story.progress() == state.progress && story.event() == option
                ? new Effect(0, 0) : null;
        }
        if (!POLICY.equals(state.policyId)) return null;
        var graph = definition(); return graph != null && graph.id() == state.npcConfigId && graph.progress() == state.progress ? graph.effects().get(option) : null;
    }
    private static KDODFHMDAJI option(RogueProgress.Dialogue state, int id, boolean selected) {
        var value=KDODFHMDAJI.newInstance().setHAFOKMHCGFM(id).setParam(KNMNEJCMHGE.newInstance()).setIsValid(effect(state,id) != null||state.selections.stream().anyMatch(s->s.option==id)).setIsSelected(selected);
        if(RogueOccurrenceCatalog.POLICY.equals(state.policyId))value.setArgId(RogueOccurrenceCatalog.get().argument(state,id));
        if(state.selectedOption==id&&state.battle!=null&&!state.battle.won)
            value.addLDCJONHGDAN(MAEEIBPEOFN.newInstance().setBACBKGJJOGA(PIACCCGNOOF.newInstance().setBattleEventId(state.battle.eventId)));
        return value;
    }
    private static boolean permitsRoom(RogueInstance instance, RogueProgress.Dialogue state) {
        if (POLICY.equals(state.policyId)||RogueOccurrenceCatalog.POLICY.equals(state.policyId)) return instance.roomData().RogueRoomType == 3;
        if (!RogueStoryCatalog.POLICY.equals(state.policyId)) return false;
        var story = RogueStoryCatalog.get();
        return story != null && story.matches(instance.roomData(), state.groupId, state.instId) && !instance.getRun().currentRoom().skipped;
    }
    public static HFEOGNAMHCG row(RogueProgress.Dialogue state) {
        var value = HFEOGNAMHCG.newInstance().setAIAFEKGBFIF(state.handle);
        value.getMutableOwner().getMutableMFAEGBJBJBE().setOEANPIHCHHF(state.npcConfigId).setMJBKNMJHOGP(state.progress);
        var entry=RogueOccurrenceCatalog.POLICY.equals(state.policyId)?RogueOccurrenceCatalog.get().entry(state.npcConfigId):null;
        for (int id : entry!=null&&entry.staged()?entry.options():state.options) value.addKFNMIEMBJGD(option(state,id,state.selectedOption == id||state.selections.stream().anyMatch(s->s.option==id)));
        return value;
    }
    public static GetRogueCommonDialogueDataScRsp query(Player player) { synchronized (player) {
        var response = GetRogueCommonDialogueDataScRsp.newInstance(); var state = current(player);
        if (state == null && room(player,player.getScene()) != null) for (var npc : player.getScene().getEntities(EntityNpc.class)) { npc.toSceneEntityProto(); state = current(player); if (state != null) break; }
        if (state != null && !state.closed) {var value=row(state);if(RogueOccurrenceCatalog.POLICY.equals(state.policyId))for(var option:value.getMutableKFNMIEMBJGD())try{RogueOccurrenceCatalog.get().plan(player.getInstance(RogueInstance.class).getRun(),state,option.getHAFOKMHCGFM(),occurrenceActors(player,player.getInstance(RogueInstance.class).getRun()));}catch(IllegalArgumentException unavailable){option.setIsValid(false);}response.addDialogueList(value);}return response;
    }}
    public static void publishCurrent(Player player) { synchronized (player) {
        afterSelect(player);
        var response = query(player); if (current(player) == null) return; player.save();
        var notify = SyncRogueCommonDialogueDataScNotify.newInstance(); for (var dialogue : response.getDialogueList()) notify.addDialogueList(dialogue);
        player.sendPacket(NativeRogue4752.packet(CmdId.SyncRogueCommonDialogueDataScNotify,notify));
    }}
    public static SelectRogueCommonDialogueOptionScRsp select(Player player, int handle, int selected) { synchronized (player) {
        var response = SelectRogueCommonDialogueOptionScRsp.newInstance().setAIAFEKGBFIF(handle).setHAFOKMHCGFM(selected).setRetcode(1); var state = current(player);
        if (state == null || state.handle != handle || player.isInBattle()) return response;
        if(RogueOccurrenceCatalog.POLICY.equals(state.policyId)){
            var receipt=state.selections.stream().filter(s->s.option==selected).findFirst().orElse(null);
            if(receipt!=null){
                // A lost response/reconnect gets the exact committed branch, never another random draw.
                if(!state.closed&&state.pendingFinishOption==0&&!player.getInstance(RogueInstance.class).getRun().pending()&&state.selections.getLast()==receipt)sendOptionFinish(player,state,selected);
                for(int event:receipt.events)response.addCGINGCNCPCO(event);
                return response.setRetcode(0).setONOLNGOHEMF(row(state));
            }
        }
        if(!state.options.contains(selected))return response;
        var effect = effect(state,selected); if (effect == null) return response.setRetcode(9);
        if (state.selectedOption != 0) {
            if(state.selectedOption!=selected)return response;
            // Resume a presentation-only tail after reconnect or a lost completion notify.
            // Selection is already durable: never execute or charge the outcome again.
            if(!state.closed&&state.pendingFinishOption==0&&RogueOccurrenceCatalog.get().waitsForClientFinish(state)
                    &&!player.getInstance(RogueInstance.class).getRun().pending())sendOptionFinish(player,state,selected);
            return response.setRetcode(0).setONOLNGOHEMF(row(state));
        }
        var instance = player.getInstance(RogueInstance.class); var run = instance.getRun();
        if (state.closed || run.pending() || !permitsRoom(instance,state) || !run.currentRoom().monsters.isEmpty()) return response;
        if(RogueOccurrenceCatalog.POLICY.equals(state.policyId))return selectOccurrence(player,state,selected,response);
        int oldCoin = run.coin, oldQueue = run.actionSeq, oldCount = run.pendingDrafts, oldRerolls = run.rerolls, oldLimit = run.rerollLimit;
        var oldDraft = run.draft; var oldPool = run.draftPool;
        try {
            run.coin = Math.addExact(run.coin,effect.fragments());
            if (effect.buffGroup() > 0) {
                var pool = RogueGameData.pool(effect.buffGroup());
                if (pool.isEmpty()) return response.setRetcode(9);
                instance.getManager().createDraft(pool,1);
                if (!run.pending()) { run.coin=oldCoin;run.actionSeq=oldQueue;run.pendingDrafts=oldCount;run.rerolls=oldRerolls;run.rerollLimit=oldLimit;run.draft=oldDraft;run.draftPool=oldPool;return response.setRetcode(9); }
            }
            state.selectedOption = selected; state.pendingFinishOption = run.pending() ? selected : 0; player.save();
        } catch (RuntimeException failure) {
            run.coin=oldCoin;run.actionSeq=oldQueue;run.pendingDrafts=oldCount;run.rerolls=oldRerolls;run.rerollLimit=oldLimit;run.draft=oldDraft;run.draftPool=oldPool;state.selectedOption=0;state.pendingFinishOption=0;throw failure;
        }
        if (state.pendingFinishOption == 0) sendOptionFinish(player,state,selected);
        if (effect.fragments() > 0) {
            var money = RogueProtocol4752.SyncRogueCommonActionResultScNotify.newInstance().setDLOJFEEHLIJ(101).setDisplayTypeValue(1);
            money.addCLGGKLNPLCK(RogueProtocol4752.MAOKMPOELCO.newInstance().setSourceValue(4).setQueuePosition(run.actionSeq)
                .setDetail(RogueProtocol4752.PKHKEEKIODC.newInstance().setCONDGFPOFKD(RogueProtocol4752.NPCIGEBNOFG.newInstance().setNum(effect.fragments()).setDisplayType(1))));
            player.sendPacket(NativeRogue4752.packet(5698,money));
            player.sendPacket(NativeRogue4752.packet(1828,RogueProtocol4752.SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
        }
        if (run.pending()) instance.getManager().notifyPending();
        return response.setRetcode(0).setONOLNGOHEMF(row(state));
    }}
    private static SelectRogueCommonDialogueOptionScRsp selectOccurrence(Player player,RogueProgress.Dialogue state,int selected,SelectRogueCommonDialogueOptionScRsp response) {
        var instance=player.getInstance(RogueInstance.class);var run=instance.getRun();RogueOccurrenceCatalog.Outcome outcome;
        try{outcome=RogueOccurrenceCatalog.get().plan(run,state,selected,occurrenceActors(player,run));}catch(IllegalArgumentException unavailable){return response.setRetcode(1);}
        int coin=run.coin,queue=run.actionSeq,count=run.pendingDrafts,rerolls=run.rerolls,limit=run.rerollLimit;
        var blessings=run.blessings;var draft=run.draft;var pool=run.draftPool;var actors=run.actors;var curios=run.curios;long random=state.randomState;
        var options=state.options;var oldBattle=state.battle;var oldReforge=run.blessingReforge;int selectionCount=state.selections.size();
        try {
            run.coin=outcome.coin();run.blessings=outcome.blessings();run.curios=outcome.curios();state.randomState=outcome.randomState();
            if(outcome.actorChanged())run.actors=outcome.actors();
            if(outcome.reforge()!=null){run.blessingReforge=outcome.reforge();run.actionSeq=outcome.reforge().dropQueue;}
            if(outcome.draft()!=null){instance.getManager().createDraft(RogueGameData.pool(outcome.draft().group()),outcome.draft().count());if(!run.pending())throw new IllegalStateException("Validated occurrence draft was empty");}
            if(outcome.directBuffGranted()&&outcome.battle()==null&&outcome.reforge()==null)instance.getManager().offerResonance(run);
            if(RogueOccurrenceCatalog.get().entry(state.npcConfigId).staged()){
                var receipt=new RogueProgress.DialogueSelection();receipt.option=selected;receipt.events.addAll(outcome.events());state.selections.add(receipt);
                if(!outcome.nextOptions().isEmpty())state.options=new ArrayList<>(outcome.nextOptions());
            }
            state.battle=outcome.battle();state.selectedOption=outcome.nextOptions().isEmpty()?selected:0;state.pendingFinishOption=run.pending()?selected:0;player.save();
        } catch(RuntimeException failure) {run.coin=coin;run.actionSeq=queue;run.pendingDrafts=count;run.rerolls=rerolls;run.rerollLimit=limit;run.blessings=blessings;run.curios=curios;run.draft=draft;run.draftPool=pool;run.actors=actors;run.blessingReforge=oldReforge;state.randomState=random;state.options=options;state.battle=oldBattle;while(state.selections.size()>selectionCount)state.selections.removeLast();state.selectedOption=0;state.pendingFinishOption=0;throw failure;}
        if(outcome.actorChanged()){
            var lineup=player.getLineupManager().getExtraLineupByType(emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType.LINEUP_ROGUE_VALUE);
            for(var actor:run.actors)if(run.roster.contains(actor.id))player.getAvatarById(actor.id).setCurrentHp(lineup,actor.hp);
            player.sendPacket(new emu.lunarcore.server.packet.send.PacketSyncLineupNotify(lineup));
        }
        if(run.coin!=coin) {
            if(run.coin>coin)RogueBattleRewards.publish(player,run,run.coin-coin);
            else player.sendPacket(NativeRogue4752.packet(1828,RogueProtocol4752.SyncRogueVirtualItemInfoScNotify.newInstance().setNIKDPODBIEF(NativeRogue4752.virtualItems(player.getRogueProgress()))));
        }
        RogueCurios.publish(player,run,curios);
        for(var buff:outcome.removedBlessings())player.sendPacket(NativeRogue4752.packet(5698,NativeRogue4752.removeBuffResult(buff.id,buff.level,run.actionSeq)));
        for(var buff:run.blessings)if(blessings.stream().noneMatch(old->old.id==buff.id&&old.level==buff.level)||outcome.removedBlessings().stream().anyMatch(old->old.id==buff.id))player.sendPacket(NativeRogue4752.packet(5698,NativeRogue4752.buffResult(buff.id,buff.level,run.actionSeq)));
        if(state.pendingFinishOption==0)sendOptionFinish(player,state,selected);else instance.getManager().notifyPending();
        for(int event:outcome.events())response.addCGINGCNCPCO(event);
        return response.setRetcode(0).setONOLNGOHEMF(row(state));
    }
    /** Quote costs from live Rogue actors; never debit ordinary lineup HP or persist during a query. */
    private static List<RogueProgress.Actor> occurrenceActors(Player player,RogueProgress.Run run){
        var actors=new ArrayList<RogueProgress.Actor>();
        for(var actor:run.actors)if(!run.roster.contains(actor.id))actors.add(actor);
        var lineup=player.getLineupManager().getExtraLineupByType(emu.lunarcore.proto.ExtraLineupTypeOuterClass.ExtraLineupType.LINEUP_ROGUE_VALUE);
        for(int id:run.roster){var avatar=player.getAvatarById(id);if(avatar==null)throw new IllegalArgumentException("Missing occurrence avatar");var actor=new RogueProgress.Actor();actor.id=id;actor.hp=avatar.getCurrentHp(lineup);actor.sp=avatar.getCurrentSp(lineup);actors.add(actor);}
        return actors;
    }
    private static void sendOptionFinish(Player player, RogueProgress.Dialogue state, int selected) {
        player.sendPacket(NativeRogue4752.packet(CmdId.SyncRogueCommonDialogueOptionFinishScNotify,SyncRogueCommonDialogueOptionFinishScNotify.newInstance()
            .setAIAFEKGBFIF(state.handle).setHAFOKMHCGFM(selected).setFJPGAOHGEBH(option(state,selected,false))));
    }
    /** Called after the matched selection response, or after a successful pending-action acknowledgement. */
    public static void afterSelect(Player player) { synchronized (player) { var state=current(player); if(state!=null&&(POLICY.equals(state.policyId)||RogueOccurrenceCatalog.POLICY.equals(state.policyId)||RogueStoryCatalog.POLICY.equals(state.policyId))&&state.selectedOption>0&&!state.closed&&!player.getInstance(RogueInstance.class).getRun().pending()&&(!RogueOccurrenceCatalog.get().waitsForClientFinish(state)||state.battle!=null&&state.battle.won))complete(player,state); }}
    public static void afterPending(Player player) { synchronized (player) {
        var state=current(player);if(state==null||state.closed||player.getInstance(RogueInstance.class).getRun().pending())return;
        if(state.battle!=null&&state.battle.won){complete(player,state);return;}
        if(state.pendingFinishOption<=0)return;
        if(RogueOccurrenceCatalog.get().waitsForClientFinish(state)){
            int selected=state.pendingFinishOption;state.pendingFinishOption=0;
            try{player.save();}catch(RuntimeException failure){state.pendingFinishOption=selected;throw failure;}
            sendOptionFinish(player,state,selected);
        }else complete(player,state);
    }}
    private static void complete(Player player, RogueProgress.Dialogue state) {
        var instance=player.getInstance(RogueInstance.class);var run=instance.getRun();var room=run.currentRoom();
        if(state.closed||state.selectedOption<=0||effect(state,state.selectedOption)==null||!permitsRoom(instance,state)||run.pending()||player.isInBattle()||!room.monsters.isEmpty()||state.battle!=null&&!state.battle.won||!RogueDialogueBattle.rewardsComplete(state.battle))return;
        boolean oldClear=room.cleared;int oldStatus=room.status,oldPending=state.pendingFinishOption;var changed=new LinkedHashMap<RogueProgress.Room,Integer>();
        try {
            state.closed=true;state.pendingFinishOption=0;room.cleared=true;room.status=4;
            for(int id:room.nextSites){var next=run.room(id);if(next!=null&&next.status<2){changed.put(next,next.status);next.status=2;}}
            player.save();
        } catch(RuntimeException failure){state.closed=false;state.pendingFinishOption=oldPending;room.cleared=oldClear;room.status=oldStatus;changed.forEach((next,status)->next.status=status);throw failure;}
        if(oldPending>0)sendOptionFinish(player,state,oldPending);
        afterFinish(player);instance.getManager().notifyRoom(room);for(var next:changed.keySet())instance.getManager().notifyRoom(next);instance.getManager().refreshDoors();
    }
    public static int finish(Player player, int handle) { synchronized (player) {
        var state=current(player);if(state==null||state.handle!=handle||player.isInBattle())return 1;if(state.closed)return 0;
        if(POLICY.equals(state.policyId)||RogueOccurrenceCatalog.POLICY.equals(state.policyId)||RogueStoryCatalog.POLICY.equals(state.policyId)){
            if(state.selectedOption==0)return 9;
            if(player.getInstance(RogueInstance.class).getRun().pending()){player.getInstance(RogueInstance.class).getManager().notifyPending();return 1;}
            if(state.battle!=null&&!state.battle.won){
                if(!state.battle.ready){state.battle.ready=true;try{player.save();}catch(RuntimeException failure){state.battle.ready=false;throw failure;}}
                return 0; // Native finish ACK triggers SceneStageBattleCsReq, not an exit.
            }
            complete(player,state);return state.closed?0:1;
        }
        // Old v1 sessions never gain an outcome or room completion by being upgraded.
        state.closed=true;try{player.save();}catch(RuntimeException failure){state.closed=false;throw failure;}return 0;
    }}
    public static void afterFinish(Player player) { synchronized (player) {
        var state=current(player);if(state==null||!state.closed)return;
        for(var npc:new ArrayList<>(player.getScene().getEntities(EntityNpc.class)))if(npc.getGroupId()==state.groupId&&npc.getInstId()==state.instId)player.getScene().removeEntity(npc);
        player.sendPacket(NativeRogue4752.packet(CmdId.SyncRogueCommonDialogueDataScNotify,SyncRogueCommonDialogueDataScNotify.newInstance()));
    }}
}
