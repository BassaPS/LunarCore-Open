package emu.lunarcore.game.challenge.tierce;

import java.io.IOException;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.tierce4752.TierceProtocol4752.*;
import static emu.lunarcore.game.challenge.tierce.ChallengeTierceProgress.*;

/** Finite isolated current-wire boundary. Unknown pending-settlement fields are not invented. */
public final class NativeTierce4752 {
    private NativeTierce4752() {}
    public static SceneInfo scene(Player player) throws IOException { return SceneInfo.parseFrom(player.getScene().toProto().toByteArray()); }
    public static ChallengeTierceChallengeInfo current(Player player, Run run) throws IOException {
        var info = ChallengeTierceChallengeInfo.newInstance().setChallengeId(run.challengeId).setStageIndex(run.stageIndex).setIsSingleStage(run.singleStage);
        for (int type : ChallengeTierceManager.LINEUPS)
            info.addLineupList(LineupInfo.parseFrom(player.getLineupManager().getExtraLineupByType(type).toProto().toByteArray()));
        return info;
    }
    public static ChallengeTierceStageData stage(Stage stage, int index) { return stage(null, stage, index); }
    public static ChallengeTierceStageData stage(Player player, Stage stage, int index) {
        var data = ChallengeTierceStageData.newInstance().setStageIndex(index).setScoreId(stage.score).setINLLMKEDGLC(stage.cycles)
            .setIBECKONIICF(stage.deaths).setEndStatusValue(stage.endStatus);
        for (var target : stage.targets) data.addBattleTargetList(BattleTarget.newInstance().setId(target.id).setProgress(target.progress).setTotalProgress(target.total));
        if (stage.roster != null && !stage.roster.isEmpty()) {
            var lineup = data.getMutableLineup();
            for (int slot = 0; slot < stage.roster.size(); slot++) {
                int avatarId = stage.roster.get(slot);
                var entry = CLDOIEGCNLD.newInstance().setAvatarId(avatarId).setAvatarType(3).setSlot(slot);
                GameAvatar avatar = player == null ? null : player.getAvatarById(avatarId);
                if (avatar != null) {
                    entry.setLevel(avatar.getLevel());
                    if (avatar.getData() != null && avatar.getData().getSkinId() > 0) entry.setSkinId(avatar.getData().getSkinId());
                    for (GameItem equip : avatar.getEquips().values()) {
                        if (equip == null || equip.getExcel() == null) continue;
                        if (equip.getExcel().isEquipment()) {
                            entry.getMutableEquipment()
                                .setUniqueId(equip.getInternalUid())
                                .setTid(equip.getItemId())
                                .setLevel(equip.getLevel())
                                .setPromotion(equip.getPromotion())
                                .setRank(equip.getRank());
                        } else if (equip.getExcel().isRelic()) {
                            var relicProto = ChallengeBossRelicInfo.newInstance()
                                .setUniqueId(equip.getInternalUid())
                                .setTid(equip.getItemId())
                                .setLevel(equip.getLevel())
                                .setMainAffixId(equip.getMainAffix());
                            if (equip.getSubAffixes() != null) {
                                for (var sub : equip.getSubAffixes()) {
                                    relicProto.addSubAffixList(RelicAffix.newInstance()
                                        .setAffixId(sub.getId()).setCnt(sub.getCount()).setStep(sub.getStep()));
                                }
                            }
                            entry.getMutableOKCGHKDMFAM().addAvatarRelicSlotMap(
                                ChallengeBossAvatarRelicInfo.AvatarRelicSlotMapEntry.newInstance()
                                    .setKey(equip.getEquipSlot())
                                    .setValue(relicProto));
                        }
                    }
                }
                lineup.addMNABNJOEHLF(entry);
            }
        }
        return data;
    }
    public static ChallengeTierceData history(History history) { return history(null, history); }
    public static ChallengeTierceData history(Player player, History history) {
        var data = ChallengeTierceData.newInstance().setChallengeId(history.challengeId).setIsPassed(history.passed);
        data.getMutableRecord().setTotalScore(history.stages.stream().mapToInt(s -> s.score).sum()).setUsedCycleCount(history.stages.stream().mapToInt(s -> s.cycles).sum());
        for (int target : history.finishedTargets) data.addFinishedTargetList(target);
        for (int i = 0; i < 3; i++) {
            var saved = history.stages.get(i); var editor = history.editors.get(i); var selected = editor.roster.isEmpty() ? saved : editor;
            var info = ChallengeTierceStageInfo.newInstance().setStageIndex(i).setBuffId(selected.buffId);
            for (int id : selected.roster) { info.addLineup(AvatarIdentifier.newInstance().setId(id).setAvatarTypeValue(3)); info.addPeakAvatarIdList(id); }
            data.addStageInfoList(info);
            if (saved.cleared) data.addResultList(stage(player, saved, i));
        }
        return data;
    }
    public static ChallengeTierceRecordInfo record(Run run, History history) {
        var record = ChallengeTierceRecordInfo.newInstance().setChallengeId(run.challengeId).setIsPassed(history != null && history.passed);
        var source = history != null ? history.stages : run.stages;
        for (int i = 0; i < 3; i++) {
            var stage = source.get(i);
            record.addResultList(ChallengeTierceStageRecord.newInstance().setStageIndex(i).setScoreId(stage.score).setINLLMKEDGLC(stage.cycles).setIBECKONIICF(stage.deaths));
        }
        if (history != null) for (int id : history.finishedTargets) record.addFinishedTargetList(id);
        return record;
    }
    public static ChallengeTierceSyncNotify settlement(Run run, History history) {
        return settlement(null, run, history, null, 0, history != null && history.passed);
    }
    public static ChallengeTierceSyncNotify settlement(Player player, Run run, History history, ItemList firstClearReward, int rewardChallengeId, boolean includeBestRecord) {
        var notify = ChallengeTierceSyncNotify.newInstance();
        if (!run.singleStage && run.stageIndex < 2 && !run.failed) {
            var single = notify.getMutableIANBCDJPDJF().setIsPassed(run.stages.get(run.stageIndex).cleared).setStageData(stage(player, run.stages.get(run.stageIndex), run.stageIndex));
            if (history != null) for (int id : history.finishedTargets) single.addFinishedTargetList(id);
        } else {
            boolean passed = history != null && history.passed;
            var all = notify.getMutableDFNNKENBOEN().setChallengeId(run.challengeId).setIsPassed(passed);
            var source = run.singleStage && history != null ? history.stages : run.stages;
            if (includeBestRecord && passed) {
                all.getMutableEGEHLOPFELK().setTotalScore(source.stream().mapToInt(s -> s.score).sum()).setUsedCycleCount(source.stream().mapToInt(s -> s.cycles).sum());
            }
            for (int i = 0; i < 3; i++) if (source.get(i).cleared || source.get(i).endStatus != 0) all.addGBMBAHHDONN(stage(player, source.get(i), i));
            if (history != null) for (int id : history.finishedTargets) all.addFinishedTargetList(id);
            if (firstClearReward != null && firstClearReward.getItemList().length() > 0) {
                all.addDJOBNPIAEJP(ChallengeTierceReward.newInstance().setReward(firstClearReward).setHEJANCCDGAP(rewardChallengeId));
            }
        }
        return notify;
    }
    public static ChallengeTierceSyncNotify medal(int groupId) {
        var notify = ChallengeTierceSyncNotify.newInstance();
        notify.getMutableMedal().setGroupId(groupId);
        return notify;
    }
}
