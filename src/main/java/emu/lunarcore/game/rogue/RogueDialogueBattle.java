package emu.lunarcore.game.rogue;

import emu.lunarcore.data.GameData;
import emu.lunarcore.game.battle.Battle;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.BattleEndStatusOuterClass.BattleEndStatus;
import emu.lunarcore.server.packet.send.PacketScenePlaneEventScNotify;

/** Dialogue finish authorizes one event; only its actual battle may settle it. */
public final class RogueDialogueBattle {
    private RogueDialogueBattle() {}

    private static java.util.List<RogueGameData.Buff> rewardPool(RogueProgress.Run run,int path) {
        var aeon=RogueGameData.aeon(path);
        if(aeon==null)throw new IllegalArgumentException("Unknown occurrence reward path");
        var pool=RogueGameData.baseBuffs().stream().filter(b->b.RogueBuffType==aeon.RogueBuffType&&RogueManager.allowedBuff(run,b)).toList();
        if(pool.stream().noneMatch(b->run.blessings.stream().noneMatch(owned->owned.id==b.MazeBuffID&&owned.level>=b.MazeBuffLevel)))
            throw new IllegalArgumentException("No eligible occurrence path reward");
        return pool;
    }

    static void planRewards(RogueProgress.Run run,RogueProgress.DialogueBattle ticket,java.util.List<Integer> paths) {
        if(paths.isEmpty()||paths.size()>2||paths.stream().distinct().count()!=paths.size())throw new IllegalArgumentException("Invalid occurrence reward paths");
        for(int path:paths)rewardPool(run,path);
        ticket.rewardPolicyVersion=1;ticket.rewardPaths=new java.util.ArrayList<>(paths);
    }

    /** The two pinned DLC trotter choices offer upgraded blessings, not a paid enhancement. */
    private static java.util.List<RogueGameData.Buff> enhancedPool(RogueProgress.Run run) {
        var pool=RogueGameData.pool(100005).stream()
            .map(b->NativeRogueEnhance4752.offer(new RogueProgress.Blessing(b.MazeBuffID,1)))
            .filter(java.util.Objects::nonNull).map(o->RogueGameData.buff(o.buffId(),o.nextLevel()))
            .filter(b->RogueManager.allowedBuff(run,b)).distinct().toList();
        if(pool.stream().noneMatch(b->run.blessings.stream().noneMatch(owned->owned.id==b.MazeBuffID&&owned.level>=b.MazeBuffLevel)))
            throw new IllegalArgumentException("No eligible upgraded occurrence reward");
        return pool;
    }

    static void planEnhancedReward(RogueProgress.Run run,RogueProgress.DialogueBattle ticket) {
        enhancedPool(run);ticket.rewardPolicyVersion=2;
    }

    private static java.util.List<RogueGameData.Buff> groupPool(RogueProgress.Run run,int group) {
        var pool=RogueGameData.pool(group).stream().filter(b->b.MazeBuffLevel==1&&"Normal".equals(b.BattleEventBuffType)&&RogueManager.allowedBuff(run,b)).toList();
        if(pool.isEmpty())throw new IllegalArgumentException("Empty occurrence battle reward group");
        return pool;
    }

    private static boolean validCategories(java.util.List<String> categories) {
        return categories!=null&&!categories.isEmpty()&&categories.size()<=3
            &&categories.stream().distinct().count()==categories.size()
            &&categories.stream().allMatch(c->"Common".equals(c)||"Rare".equals(c)||"Legendary".equals(c));
    }

    /** Version four carries its rarity filter across reconnects instead of consulting a mutable choice. */
    private static java.util.List<RogueGameData.Buff> groupPool(RogueProgress.Run run,RogueProgress.DialogueBattle ticket,int group) {
        var base=groupPool(run,group);
        if(ticket.rewardPolicyVersion==3)return base;
        if(ticket.rewardPolicyVersion!=4||!validCategories(ticket.rewardCategories))throw new IllegalArgumentException("Invalid upgraded occurrence group");
        var pool=base.stream().filter(b->ticket.rewardCategories.contains(b.RogueBuffCategory))
            .map(b->NativeRogueEnhance4752.offer(new RogueProgress.Blessing(b.MazeBuffID,1)))
            .filter(java.util.Objects::nonNull).map(o->RogueGameData.buff(o.buffId(),o.nextLevel())).distinct().toList();
        if(pool.isEmpty())throw new IllegalArgumentException("Empty upgraded occurrence reward group");
        return pool;
    }

    private static void validateGroupRewards(RogueProgress.Run run,RogueProgress.DialogueBattle ticket) {
        var groups=ticket.rewardGroups;
        if(groups.isEmpty()||groups.size()>2||groups.stream().anyMatch(g->g==null||g<=0))throw new IllegalArgumentException("Invalid occurrence reward groups");
        for(int group:new java.util.HashSet<>(groups)){
            long required=groups.stream().filter(g->g==group).count();
            long available=groupPool(run,ticket,group).stream().filter(b->run.blessings.stream().noneMatch(owned->owned.id==b.MazeBuffID&&owned.level>=b.MazeBuffLevel)).map(b->b.MazeBuffID).distinct().count();
            if(available<required)throw new IllegalArgumentException("Insufficient distinct occurrence group rewards");
        }
    }

    static void planGroupRewards(RogueProgress.Run run,RogueProgress.DialogueBattle ticket,java.util.List<Integer> groups) {
        ticket.rewardPolicyVersion=3;ticket.rewardGroups=new java.util.ArrayList<>(groups);validateGroupRewards(run,ticket);
    }

    static void planUpgradedGroupRewards(RogueProgress.Run run,RogueProgress.DialogueBattle ticket,int group,java.util.List<String> categories,int count) {
        if(count<1||count>2||!validCategories(categories))throw new IllegalArgumentException("Invalid upgraded occurrence reward plan");
        ticket.rewardPolicyVersion=4;ticket.rewardGroups=new java.util.ArrayList<>(java.util.Collections.nCopies(count,group));
        ticket.rewardCategories=new java.util.ArrayList<>(categories);validateGroupRewards(run,ticket);
    }

    /** Saved cursor belongs to this encounter, not to unrelated resonance drafts. */
    static RogueProgress.DialogueBattle rewardTicket(RogueProgress.Run run) {
        var room=run.currentRoom();var state=room==null?null:room.dialogue;
        return state!=null&&RogueOccurrenceCatalog.POLICY.equals(state.policyId)&&!state.closed&&state.battle!=null&&state.battle.won&&state.battle.rewardPolicyVersion!=0?state.battle:null;
    }

    private static boolean validRewards(RogueProgress.DialogueBattle ticket) {
        if(ticket.rewardPolicyVersion==3||ticket.rewardPolicyVersion==4)return ticket.rewardPaths!=null&&ticket.rewardPaths.isEmpty()
            &&ticket.rewardGroups!=null&&!ticket.rewardGroups.isEmpty()&&ticket.rewardGroups.size()<=2
            &&(ticket.rewardPolicyVersion==3||validCategories(ticket.rewardCategories))
            &&ticket.rewardGroups.stream().allMatch(g->g!=null&&g>0)&&ticket.rewardIndex>=0&&ticket.rewardIndex<=ticket.rewardGroups.size();
        if(ticket.rewardPolicyVersion==2)return ticket.rewardPaths!=null&&ticket.rewardPaths.isEmpty()
            &&ticket.rewardIndex>=0&&ticket.rewardIndex<=1;
        return ticket.rewardPolicyVersion==1&&ticket.rewardPaths!=null&&!ticket.rewardPaths.isEmpty()&&ticket.rewardPaths.size()<=2
            &&ticket.rewardPaths.stream().distinct().count()==ticket.rewardPaths.size()&&ticket.rewardPaths.stream().allMatch(p->p!=null&&p>=1&&p<=7)
            &&ticket.rewardIndex>=0&&ticket.rewardIndex<=ticket.rewardPaths.size();
    }

    static boolean rewardsComplete(RogueProgress.DialogueBattle ticket) {
        return ticket==null||ticket.rewardPolicyVersion==0||validRewards(ticket)&&ticket.rewardIndex==(ticket.rewardPolicyVersion==2?1:ticket.rewardPolicyVersion>=3?ticket.rewardGroups.size():ticket.rewardPaths.size());
    }

    /** Called inside the existing pending-action transaction, after one path's last draft is accepted. */
    static boolean advanceReward(RogueProgress.Run run,RogueManager manager) {
        var ticket=rewardTicket(run);if(ticket==null||rewardsComplete(ticket))return false;
        if(!validRewards(ticket))throw new IllegalStateException("Invalid occurrence reward cursor");
        ticket.rewardIndex++;
        if(rewardsComplete(ticket))return false;
        manager.createDraft(ticket.rewardPolicyVersion>=3?groupPool(run,ticket,ticket.rewardGroups.get(ticket.rewardIndex)):rewardPool(run,ticket.rewardPaths.get(ticket.rewardIndex)),1);
        if(!run.pending())throw new IllegalStateException("Occurrence path reward missing");
        return true;
    }

    static RogueProgress.DialogueBattle plan(int eventId) {
        var event=GameData.getPlaneEventExcelMap().get(eventId,0);
        var stage=event==null?null:GameData.getStageExcelMap().get(event.getStageId());
        if(stage==null)throw new IllegalArgumentException("Missing occurrence battle stage");
        var ticket=new RogueProgress.DialogueBattle();ticket.eventId=eventId;ticket.stageId=stage.getId();return ticket;
    }

    private static RogueProgress.Dialogue current(Player player) {
        var instance=player.getInstance(RogueInstance.class);var scene=player.getScene();
        if(instance==null||scene==null||!instance.owns(scene.getPlaneId(),scene.getFloorId()))return null;
        var run=instance.getRun();var room=run.currentRoom();
        if(!run.active||run.status!=1||room==null||room.skipped||room.dialogue==null)return null;
        var state=room.dialogue;
        return RogueOccurrenceCatalog.POLICY.equals(state.policyId)&&state.selectedOption>0&&state.battle!=null?state:null;
    }

    public static Battle start(Player player,int eventId,int rebattleType) { synchronized(player) {
        var state=current(player);if(state==null||state.closed||state.battle.won||!state.battle.ready||rebattleType!=0)return null;
        var ticket=state.battle;var instance=player.getInstance(RogueInstance.class);
        if(ticket.eventId!=eventId||instance.getRun().pending())return null;
        var event=GameData.getPlaneEventExcelMap().get(eventId,player.getWorldLevel());
        if(event==null||event.getStageId()!=ticket.stageId)return null;
        if(player.isInBattle())return matches(ticket,player.getBattle())?player.getBattle():null;
        var stage=GameData.getStageExcelMap().get(ticket.stageId);if(stage==null)return null;
        int previous=ticket.battleId;
        var battle=new Battle(player,player.getCurrentLineup(),stage) {
            private final int id=Math.max(super.getId(),Math.addExact(previous,1));
            private emu.lunarcore.proto.SceneBattleInfoOuterClass.SceneBattleInfo snapshot;
            @Override public int getId(){return id;}
            @Override public emu.lunarcore.proto.SceneBattleInfoOuterClass.SceneBattleInfo toProto(){
                if(snapshot==null)snapshot=super.toProto();
                return snapshot.clone(); // Retransmit the same seed, roster, enemies and buffs.
            }
        };
        instance.onBattleStart(battle);ticket.battleId=battle.getId();
        try{player.save();}catch(RuntimeException failure){ticket.battleId=previous;throw failure;}
        player.setBattle(battle);return battle;
    }}

    private static boolean matches(RogueProgress.DialogueBattle ticket,Battle battle) {
        return battle!=null&&battle.getId()==ticket.battleId&&battle.getStage()!=null&&battle.getStage().getId()==ticket.stageId;
    }

    /** Reject stale results before the shared battle service mutates HP or drops. */
    public static boolean acceptsResult(Player player,int battleId,int stageId,BattleEndStatus result) { synchronized(player) {
        var state=current(player);
        return state==null||!matches(state.battle,player.getBattle())||battleId==state.battle.battleId&&stageId==state.battle.stageId
            &&(result==BattleEndStatus.BATTLE_END_WIN||result==BattleEndStatus.BATTLE_END_LOSE||result==BattleEndStatus.BATTLE_END_QUIT);
    }}

    /** Returns true for this dialogue's victory, including a duplicate callback. */
    static boolean finish(Player player,Battle battle,BattleEndStatus result) {
        var state=current(player);
        if(state==null||player.getBattle()!=battle||!matches(state.battle,battle))return false;
        if(state.battle.won){player.getInstance(RogueInstance.class).getManager().notifyPending();return true;}
        if(result!=BattleEndStatus.BATTLE_END_WIN)return false; // Existing Rogue loss/quit lifecycle.
        var instance=player.getInstance(RogueInstance.class);var manager=instance.getManager();var run=instance.getRun();
        int coin=run.coin,queue=run.actionSeq,count=run.pendingDrafts,rerolls=run.rerolls,limit=run.rerollLimit,mp=run.savedMp,leader=run.savedLeader;
        var draft=run.draft;var pool=run.draftPool;var actors=run.actors;var curios=run.curios;
        // M7H Classic fragments remain 20..40, not inferred from the opaque DropList.
        // Versioned encounter tickets can replace the generic draft with pinned path rewards.
        int gained=RogueBattleRewards.fragments(1);
        try {
            var ticket=state.battle;
            if(ticket.rewardPolicyVersion!=0&&(!validRewards(ticket)||ticket.rewardIndex!=0))throw new IllegalStateException("Invalid saved occurrence reward");
            if(ticket.rewardPolicyVersion==1)for(int path:ticket.rewardPaths)rewardPool(run,path);
            if(ticket.rewardPolicyVersion==3||ticket.rewardPolicyVersion==4)validateGroupRewards(run,ticket);
            var rewards=switch(ticket.rewardPolicyVersion){
                case 0->RogueGameData.pool(100005);
                case 1->rewardPool(run,ticket.rewardPaths.getFirst());
                case 2->enhancedPool(run);
                case 3,4->groupPool(run,ticket,ticket.rewardGroups.getFirst());
                default->throw new IllegalStateException("Unknown occurrence reward policy");
            };
            var outcome=RogueCurios.victory(run,gained);run.coin=outcome.coin();run.curios=outcome.curios();gained=run.coin-coin;manager.createDraft(rewards,1);
            if(!run.pending())throw new IllegalStateException("Occurrence victory reward missing");
            state.battle.won=true;manager.saveRun();
        } catch(RuntimeException failure) {
            run.coin=coin;run.curios=curios;run.actionSeq=queue;run.pendingDrafts=count;run.rerolls=rerolls;run.rerollLimit=limit;
            run.draft=draft;run.draftPool=pool;run.actors=actors;run.savedMp=mp;run.savedLeader=leader;state.battle.won=false;throw failure;
        }
        player.sendPacket(new PacketScenePlaneEventScNotify((emu.lunarcore.game.inventory.GameItem)null));
        RogueCurios.publish(player,run,curios);if(gained>0)RogueBattleRewards.publish(player,run,gained);manager.notifyPending();return true;
    }
}
