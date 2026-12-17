package emu.lunarcore.game.gridfight;

import java.util.List;
import com.google.gson.JsonObject;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Pinned M7H NPC carrier lifecycle, inside the existing saved board transaction. */
final class GridFightCameo {
    private GridFightCameo() {}

    static List<Integer> pool(GridFightCatalog c) {
        return c.seasonEquipmentIds.stream().filter(id->"Craftable".equals(c.equipment.get(id).get("EquipCategory").getAsString())).sorted().toList();
    }
    static boolean supported(Run r,GridFightEngine e,int id,JsonObject rule) {
        int npc=value(e,id,rule,"npc"),position=value(e,id,rule,"position");
        var config=e.data().npcs.get(npc);
        return r.cameoNpc==null&&config!=null&&"Back".equals(config.get("PositionRegion").getAsString())
            &&!GridFightNpcs.occupied(r,position)&&position>=5&&position<=13&&value(e,id,rule,"slots")>0&&value(e,id,rule,"nodes")>0
            &&r.roles.stream().noneMatch(role->role.position==position)&&r.forges.stream().noneMatch(forge->forge.position==position)&&!pool(e.data()).isEmpty();
    }
    static void start(Run r,GridFightEngine e,int id,JsonObject rule) {
        if(!supported(r,e,id,rule))throw new IllegalArgumentException("NPC carrier position unavailable");
        var npc=new Npc();npc.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);
        npc.npcId=value(e,id,rule,"npc");npc.position=value(e,id,rule,"position");npc.augmentId=id;r.cameoNpc=npc;
    }
    static boolean occupied(Run r,int position){return GridFightNpcs.occupied(r,position);}
    static boolean holds(Run r,int uniqueId){return GridFightNpcs.holds(r,uniqueId);}

    static void battleFinished(Run r,GridFightEngine e,int id,JsonObject rule,boolean perfect) {
        var npc=r.cameoNpc;if(!perfect||npc==null||npc.augmentId!=id)return;
        var before=copy(r);var candidates=pool(e.data());
        if(candidates.isEmpty())throw new IllegalStateException("Missing NPC equipment pool");
        // This is equipment worn by an NPC, not a player acquisition/forge: M7H's direct carrier award.
        var item=new Equipment();item.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);
        item.equipmentId=candidates.get(GridFightEngine.next(r,candidates.size()));item.source=4;r.equipment.add(item);
        if(npc.equipmentIds.size()<value(e,id,rule,"slots"))npc.equipmentIds.add(item.id);
        r.investmentEffects.add(new Effect(id,before,copy(r)));
    }
    static void nodeEntered(Run r,GridFightEngine e,int id,JsonObject rule) {
        var npc=r.cameoNpc;if(npc==null||npc.augmentId!=id||state(r,id).nodes<value(e,id,rule,"nodes"))return;
        var before=copy(r);r.cameoNpc=null;state(r,id).claimed=true;
        // The extra back cell disappears with the NPC. Its vacated cell can receive the one displaced role.
        int maximum=4+e.offFieldCapacity(r);
        for(var role:r.roles)if(role.position>maximum&&role.position<=13){
            if(npc.position>maximum||GridFightNpcs.occupied(r,npc.position)||r.roles.stream().anyMatch(other->other.position==npc.position))throw new IllegalStateException("Cannot release occupied NPC back cell");
            role.position=npc.position;
        }
        for(var permanent:r.permanentNpcs)if(permanent.position>maximum){
            if(npc.position>maximum||GridFightNpcs.occupied(r,npc.position)||r.roles.stream().anyMatch(other->other.position==npc.position))throw new IllegalStateException("Cannot release occupied permanent NPC back cell");
            permanent.position=npc.position;
        }
        r.investmentEffects.add(new Effect(id,before,copy(r)));
    }
    static GridGameNpcInfo npc(Npc n,boolean equipment) {
        var result=GridGameNpcInfo.newInstance().setUniqueId(n.id).setId(n.npcId).setPos(n.position);
        if(equipment)for(int id:n.equipmentIds)result.addPNJIPHJJONG(id);return result;
    }
    static void transition(GridFightSyncResultData result,Run before,Run after) { GridFightNpcs.transition(result,before,after); }
    static void battle(Run r,GridFightInfo grid) { GridFightNpcs.battle(r,grid); }
}
