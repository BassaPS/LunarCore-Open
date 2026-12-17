package emu.lunarcore.server.packet.send;

import emu.lunarcore.data.GameData;
import emu.lunarcore.LunarCore;
import emu.lunarcore.game.gridfight.GridFightCatalog;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.GetQuestDataScRspOuterClass.GetQuestDataScRsp;
import emu.lunarcore.proto.QuestOuterClass.Quest;
import emu.lunarcore.proto.QuestStatusOuterClass.QuestStatus;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeQuestData4752;
import it.unimi.dsi.fastutil.ints.IntSet;

public class PacketGetQuestDataScRsp extends BasePacket {
    // Native Peak entry prerequisites, from ConstValueClient and FinishWay.
    private static final IntSet peakEntryPrerequisites = IntSet.of(2200506, 2200503, 2200504, 2200505, 4080203);

    public PacketGetQuestDataScRsp() {
        this(null);
    }

    public PacketGetQuestDataScRsp(Player player) {
        super(CmdId.GetQuestDataScRsp);

        int achievements = 0;
        var activityProgress = player == null ? null : player.getActivityManager().getProgress();
        
        var data = GetQuestDataScRsp.newInstance();

        for (var excel : GameData.getQuestExcelMap().values()) {
            int questId = excel.getQuestID();
            var quest = Quest.newInstance()
                    .setId(questId)
                    .setStatus(QuestStatus.QUEST_DOING);
            
            // Achievement
            if (excel.getQuestType() == 4) {
                quest.setStatus(QuestStatus.QUEST_CLOSE)
                    .setFinishTime(10000L)
                    .setProgress(1);
                
                achievements++;
            } else if (activityProgress != null) {
                if (activityProgress.claimedQuestRewardIds.contains(questId)) {
                    quest.setStatus(QuestStatus.QUEST_CLOSE).setProgress(1);
                } else if (activityProgress.finishedQuestIds.contains(questId)) {
                    quest.setStatus(QuestStatus.QUEST_FINISH).setProgress(1);
                }
            }
            
            // The existing private-server unlock policy also opens Peak's client
            // entry gate. This query-only projection neither saves earned quest
            // progress nor grants the prerequisite quests' rewards.
            if (LunarCore.getConfig().getServerOptions().unlockAllChallenges
                    && peakEntryPrerequisites.contains(questId)) {
                quest.setStatus(QuestStatus.QUEST_FINISH);
            }

            // Grid's native home panel gates use QuestModule separately from its tutorial map.
            // The requested skip projects only tutorial prerequisites as closed, with no saved
            // quest mutation or claimable reward. Ordinary season objectives remain unchanged.
            if (LunarCore.getConfig().getServerOptions().completeUniverseTutorials
                    && GridFightCatalog.get().tutorialUnlockQuests.contains(questId)) {
                quest.setStatus(QuestStatus.QUEST_CLOSE);
            }

            data.addQuestList(quest);
        }
        
        data.setTotalAchievementExp(achievements);

        // Native 4.7.52 has no total-achievement scalar in this response.
        // Preserve the existing query computation and emit the current quest fields.
        this.setData(NativeQuestData4752.encode(data.getQuestList()));
    }
}
