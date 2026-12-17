package emu.lunarcore.game.rogue;

import emu.lunarcore.data.config.GroupInfo;
import emu.lunarcore.data.config.PropInfo;
import emu.lunarcore.data.excel.PropExcel;
import emu.lunarcore.game.scene.Scene;
import emu.lunarcore.game.scene.entity.EntityProp;
import emu.lunarcore.proto.SceneEntityInfoOuterClass.SceneEntityInfo;

/** Exit destinations are run-local; no world prop persistence is reused. */
public final class RogueEntityProp extends EntityProp {
    private final int roomId, siteId;
    public RogueEntityProp(Scene scene, PropExcel excel, GroupInfo group, PropInfo info, int room, int site) {
        super(scene, excel, group, info); roomId = room; siteId = site;
    }
    public boolean hasDestination() { return roomId > 0 && siteId > 0; }
    @Override public SceneEntityInfo toSceneEntityProto() {
        var entity = super.toSceneEntityProto();
        if (hasDestination()) entity.getMutableProp().getMutableExtraInfo().getMutableRogueGameInfo().setRoomId(roomId).setSiteId(siteId);
        return entity;
    }
}
