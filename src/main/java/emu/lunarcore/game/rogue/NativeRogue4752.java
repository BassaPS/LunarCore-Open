package emu.lunarcore.game.rogue;

import java.io.IOException;
import java.util.HashSet;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.*;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoMessage;

/** Finite native boundary. The generated closure is fingerprinted against the client descriptor. */
public final class NativeRogue4752 {
    private NativeRogue4752() {}
    public static BasePacket packet(int command, ProtoMessage<?> body) {
        BasePacket packet = new BasePacket(command); packet.setData(body); return packet;
    }
    /** Native virtual-item notifications replace every counter, rather than applying a partial patch. */
    public static GAOBHBLFPEC virtualItems(RogueProgress progress) {
        int coin = progress.run != null && progress.run.active ? progress.run.coin : 0;
        return GAOBHBLFPEC.newInstance().setLKHAIEIDAJL(coin).setGBIEAMKLONK(progress.immersionKeys);
    }
    public static AGEHGBKOBEF info(RogueProgress progress) {
        var data = EDOIEMCFFCA.newInstance();
        data.getMutableNIKDPODBIEF().setCICAENDEDFE(progress.immersionKeys); data.getMutableHHFAAFOBKME();
        var season = RogueGameData.season(System.currentTimeMillis() / 1000);
        if (season != null) data.getMutableHHFAAFOBKME().setLJNGPCKPJLF(season.RogueSeason).setBeginTime(season.begin()).setEndTime(season.end());
        for (var area : RogueGameData.areas()) {
            int aid = area.getId();
            boolean passed = progress.firstPassedAreas != null && progress.firstPassedAreas.contains(aid);
            boolean tutorialPolicy = progress.userCompletedTutorialAreas != null && progress.userCompletedTutorialAreas.contains(aid);
            // Wire-only projection for Worlds 2-5 (AreaProgress 2..5) when completeUniverseTutorials is enabled:
            // unlocks FuncUnlockData 50015 (FinishSimulatedRogueAreaProgress:5 = RogueDLC_SwitchButton_UnlockID)
            // so Swarm Disaster, Gold & Gears, and Unknowable Domain appear in the SU expansion selector without mutating DB.
            boolean dlcSwitchUnlock = emu.lunarcore.LunarCore.getConfig().getServerOptions().completeUniverseTutorials
                    && (aid == 120 || aid == 130 || aid == 140 || aid == 150);
            passed |= tutorialPolicy || dlcSwitchUnlock;
            boolean available = RogueGameData.available(aid);
            var row = CAJEBOPPMCJ.newInstance().setAreaId(aid).setALAJJMKOMML(passed).setAreaStatusValue((tutorialPolicy || dlcSwitchUnlock) ? 2 : available ? passed ? 2 : 1 : 3);
            var run = progress.run;
            if (run != null && run.active && run.areaId == aid) row.setNHDLEFAAPOBValue(run.status).setMapId(run.mapId).setKNDHMNBIIDF((int)run.rooms.stream().filter(room -> room.status == 4).count());
            data.getMutableACLKMFCDMED().addOJGOAOPLMLB(row);
        }
        data.getMutableACLKMFCDMED(); data.getMutableAEFMMOHKCHJ();
        for (var aeon : RogueGameData.aeons()) if (aeon.AeonID <= 7) data.getMutableAEFMMOHKCHJ().addOPAEGCBNACJ(aeon.AeonID);
        var result = AGEHGBKOBEF.newInstance().setLFLCDNGALME(data);
        if (progress.run != null && progress.run.active) result.setCFDIKLBINHK(current(progress.run));
        return result;
    }
    public static HNKAOFDGLIE current(RogueProgress.Run run) {
        var current = HNKAOFDGLIE.newInstance().setStatusValue(run.status).setILOFGCAFHAH(run.win);
        var map = current.getMutableCOOOMDKGODF().setAreaId(run.areaId).setMapId(run.mapId).setANHDBMOPGDC(run.currentSiteId);
        if (run.currentRoom() != null) map.setHPKMGKPPELC(run.currentRoom().roomId);
        for (var room : run.rooms) map.addLLNICHDDIAN(room(room));
        current.getMutableDHEKLJDBNNP().setRogueMoney(run.coin);
        var curios=current.getMutableDNPCCFFFBHN().getMutableDNPCCFFFBHN();
        // Primary RefreshAchivedMiracle consumes field9 ID, field14 uses, field1 total.
        // Field8 is not the Classic miracle ID despite the older reference projection.
        if(run.curios!=null)for(var value:run.curios)curios.addMAJGMMCOCIG(EFDAIBDBFEA.newInstance()
            .setLJCEOGPOGBE(value.id).setDGGCFDKJDPO(value.useCount).setTotalCount(value.totalCount));
        current.getMutableFMIGOKIDKJL().copyFrom(pending(run));
        // Primary client SelectAeonInfo consumes CIFCAIEDOLK.field10 as the selected path.
        // Banned paths have no field in this native child; do not invent a response arm.
        current.getMutableAEFMMOHKCHJ().setJPPAGGPJOMO(run.aeonId);
        // Pinned reference cost shown by the client; revive itself remains unavailable until implemented.
        current.getMutableEIOHFJMFOKF().getMutableMFEODNJNGDP().getMutableLNIEFKBMIPD()
                .addItemList(ItemCost.newInstance().setPileItem(PileItem.newInstance().setItemId(31).setItemNum(80)));
        for (int id : run.downloaded()) current.getMutableEIOHFJMFOKF().addNOEPBNMJFGL(id);
        current.getMutableHABJHGPFGEB();
        for (var buff : run.blessings) current.getMutableHABJHGPFGEB().addCHCMEKAFKAF(ABOFJEIMLLJ.newInstance().setBuffId(buff.id).setLevel(buff.level));
        return current;
    }
    public static PAIJCBOKIFO room(RogueProgress.Room room) {
        return PAIJCBOKIFO.newInstance().setRoomId(room.roomId).setMAJKFIMPOOF(room.siteId).setCAGDNHCOCKMValue(room.status);
    }
    public static INHBMHCJJCN pending(RogueProgress.Run run) {
        var pending = INHBMHCJJCN.newInstance();
        var reforge = run.blessingReforge;
        if (reforge != null && !reforge.complete && reforge.droppedBuffId == 0) {
            var drop = GCCIOBKOFJN.newInstance().setLGIPILAKIKB(0);
            for (var buff : reforge.candidates) drop.addJJDILEHLHDH(KJAMNOGFAMJ.newInstance().setBuffId(buff.id).setHAGDKKBAAKK(buff.level));
            pending.setQueuePosition(reforge.dropQueue).getMutableDetail().setJFNHDJIDJDA(drop);
        } else if (run.pending()) pending.setQueuePosition(run.actionSeq).getMutableDetail().setPCHGEGFBKLF(draft(run));
        return pending;
    }
    public static GGGBAIAPDLO draft(RogueProgress.Run run) {
        var result = GGGBAIAPDLO.newInstance().setCanRoll(false).setNKGGAOJLCMD(1).setEIALMEADLGF(1).setFIMMFJCKCNK(1);
        if (run.blessingReforge != null && !run.blessingReforge.complete && run.blessingReforge.droppedBuffId != 0)
            result.setNKGGAOJLCMD(run.blessingReforge.rewardHint);
        var types = new HashSet<Integer>();
        for (int id : run.draft) {
            var row = RogueGameData.buffKey(id); if (row == null) continue;
            result.addLEOFNINDJDB(KJAMNOGFAMJ.newInstance().setBuffId(row.MazeBuffID).setHAGDKKBAAKK(row.MazeBuffLevel)); types.add(row.RogueBuffType);
        }
        types.stream().sorted().forEach(result::addEBMEEKJGPPM); return result;
    }
    public static SyncRogueCommonActionResultScNotify buffResult(int buffId, int level, int queue) {
        // Primary CreateAddBuffs consumes1224. Arm699 is removal and displays "blessing lost".
        var result = SyncRogueCommonActionResultScNotify.newInstance().setDLOJFEEHLIJ(101).setDisplayTypeValue(2);
        result.addCLGGKLNPLCK(MAOKMPOELCO.newInstance().setSourceValue(1).setQueuePosition(queue)
                .setDetail(PKHKEEKIODC.newInstance().setIFOOEPKGGAG(KJAMNOGFAMJ.newInstance().setBuffId(buffId).setHAGDKKBAAKK(level))));
        return result;
    }
    public static SyncRogueCommonActionResultScNotify removeBuffResult(int buffId, int level, int queue) {
        var result = SyncRogueCommonActionResultScNotify.newInstance().setDLOJFEEHLIJ(101).setDisplayTypeValue(2);
        result.addCLGGKLNPLCK(MAOKMPOELCO.newInstance().setSourceValue(1).setQueuePosition(queue)
                .setDetail(PKHKEEKIODC.newInstance().setCMPNCFCJCNE(KJAMNOGFAMJ.newInstance().setBuffId(buffId).setHAGDKKBAAKK(level))));
        return result;
    }
    public static SceneInfo scene(Player player) {
        try { return SceneInfo.parseFrom(player.getScene().toProto().toByteArray()); }
        catch (IOException e) { throw new IllegalStateException("Could not project current native scene", e); }
    }
    public static LineupInfo lineup(Player player) {
        try { return LineupInfo.parseFrom(player.getCurrentLineup().toProto().toByteArray()); }
        catch (IOException e) { throw new IllegalStateException("Could not project current native lineup", e); }
    }
    public static GKHGFCBMLBL finish(RogueProgress.Run run) {
        var result = GKHGFCBMLBL.newInstance().setAreaId(run.areaId).setIsWin(run.win).setGMIIMAHLIJF(1);
        var record = result.getMutableRecordInfo();
        for (int slot = 0; slot < run.roster.size(); slot++) record.addAvatarList(ALBLEFHHJIC.newInstance().setAvatarTypeValue(1).setSlot(slot).setId(run.roster.get(slot)));
        for (var buff : run.blessings) record.addBuffList(ABOFJEIMLLJ.newInstance().setBuffId(buff.id).setLevel(buff.level));
        if(run.curios!=null)for(var value:run.curios)record.addMAJGMMCOCIG(value.id);
        // No score/reward amount is invented. Settlement rewards are explicitly unsupported.
        return result;
    }
}
