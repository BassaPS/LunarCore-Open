package emu.lunarcore.game.gridfight;

import java.util.*;
import com.google.gson.JsonObject;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Concrete NPCs belong to the saved run, not to account inventory or avatar lineups. */
final class GridFightNpcs {
    private GridFightNpcs() {}
    static List<Npc> all(Run r) {
        var result=new ArrayList<Npc>(r.permanentNpcs.size()+1);
        if(r.cameoNpc!=null)result.add(r.cameoNpc);
        result.addAll(r.permanentNpcs);return result;
    }
    static int count(Run r){return r.permanentNpcs.size()+(r.cameoNpc==null?0:1);}
    static boolean occupied(Run r,int pos){return all(r).stream().anyMatch(n->n.position==pos);}
    static boolean holds(Run r,int unique){return all(r).stream().anyMatch(n->n.equipmentIds.contains(unique));}
    static List<Integer> traits(Run r,GridFightCatalog c,Npc n){
        var result=new TreeSet<Integer>();
        for(int unique:n.equipmentIds){var item=GridFightEquipment.item(r,unique);var row=item==null?null:c.equipment.get(item.equipmentId);
            if(row!=null&&Set.of("OriginEmblem","ClassEmblem").contains(row.get("EquipFunc").getAsString())){
                var params=ints(row,"EquipFuncParamList");if(!params.isEmpty()&&c.traits.containsKey(params.getFirst()))result.add(params.getFirst());
            }
        }return List.copyOf(result);
    }
    static List<Integer> emblems(GridFightCatalog c){
        return c.seasonEquipmentIds.stream().filter(id->{var row=c.equipment.get(id);return "Emblem".equals(row.get("EquipCategory").getAsString())
            &&Set.of("OriginEmblem","ClassEmblem").contains(row.get("EquipFunc").getAsString())&&ints(row,"EquipFuncParamList").size()==1&&c.traits.containsKey(ints(row,"EquipFuncParamList").getFirst());}).sorted().toList();
    }
    private static int position(Run r,GridFightEngine e,int crowns){
        int maximum=4+Math.min(9,e.data().constant("GridFight_Back_AvatarInitialNum")+GridFightEquipment.crownBonus(r)+count(r)+1+crowns);
        // Prefer the capture-backed Pepe cell; otherwise use a real free back cell. Never evict a role/forge/NPC.
        var candidates=new ArrayList<Integer>();if(maximum>=11)candidates.add(11);for(int p=5;p<=maximum;p++)if(p!=11)candidates.add(p);
        for(int p:candidates)if(!occupied(r,p)&&r.roles.stream().noneMatch(role->role.position==p)&&r.forges.stream().noneMatch(forge->forge.position==p))return p;
        return 0;
    }
    static boolean supported(Run r,GridFightEngine e,int id,JsonObject rule){
        int npc=value(e,id,rule,"npc");var config=e.data().npcs.get(npc);int equipment=rule.has("equipment")?value(e,id,rule,"equipment"):0;
        int amount=rule.has("equipmentCount")?value(e,id,rule,"equipmentCount"):1;
        return config!=null&&"Back".equals(config.get("PositionRegion").getAsString())&&count(r)<9&&position(r,e,equipment==350701?amount:0)!=0
            &&(!rule.has("uniqueNpc")||!rule.get("uniqueNpc").getAsBoolean()||all(r).stream().noneMatch(n->n.npcId==npc))
            &&amount>0&&amount<=3&&(equipment==0||e.data().seasonEquipmentIds.contains(equipment))
            &&(!rule.has("emblems")||value(e,id,rule,"emblems")>0&&value(e,id,rule,"emblems")<=3&&emblems(e.data()).size()>=value(e,id,rule,"emblems"));
    }
    static void start(Run r,GridFightEngine e,int id,JsonObject rule){
        if(!supported(r,e,id,rule))throw new IllegalArgumentException("Permanent NPC has no valid back cell or equipment pool");
        var npc=new Npc();npc.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);npc.npcId=value(e,id,rule,"npc");
        int equipment=rule.has("equipment")?value(e,id,rule,"equipment"):0,amount=rule.has("equipmentCount")?value(e,id,rule,"equipmentCount"):1;
        npc.position=position(r,e,equipment==350701?amount:0);npc.augmentId=id;r.permanentNpcs.add(npc);
        if(equipment!=0)for(int i=0;i<amount;i++)equip(r,npc,equipment);
        if(rule.has("emblems")){
            var pool=new ArrayList<>(emblems(e.data()));for(int i=0;i<value(e,id,rule,"emblems");i++)equip(r,npc,pool.remove(GridFightEngine.next(r,pool.size())));
        }
    }
    private static void equip(Run r,Npc npc,int equipmentId){
        var item=new Equipment();item.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);item.equipmentId=equipmentId;item.source=4;
        r.equipment.add(item);npc.equipmentIds.add(item.id);
    }
    static void transition(GridFightSyncResultData result,Run before,Run after){
        var old=new LinkedHashMap<Integer,Npc>();for(var n:all(before))old.put(n.id,n);
        var next=new LinkedHashMap<Integer,Npc>();for(var n:all(after))next.put(n.id,n);
        for(var n:old.values())if(!next.containsKey(n.id)){
            result.getMutableUpdateDynamicList().next().setDHLEOLKNAMI(GridFightCameo.npc(n,false));
            result.getMutableUpdateDynamicList().next().setNJCEFEJBEOP(n.id);
        }
        for(var n:next.values()){
            var previous=old.get(n.id);
            if(previous==null)result.getMutableUpdateDynamicList().next().setEJMDHDJCGDI(GridFightCameo.npc(n,false));
            if(previous==null||!GridFightCameo.npc(previous,true).equals(GridFightCameo.npc(n,true)))result.getMutableUpdateDynamicList().next().setDHLEOLKNAMI(GridFightCameo.npc(n,true));
        }
    }
    static void battle(Run r,GridFightInfo grid){
        for(var n:all(r)){
            var encoded=grid.getMutableGridGameNpcList().next().setUniqueId(n.id).setNpcId(n.npcId).setPos(n.position);
            for(int unique:n.equipmentIds){var item=GridFightEquipment.item(r,unique);if(item==null)throw new IllegalStateException("Missing NPC equipment");
                encoded.getMutableGridFightEquipmentList().next().setUniqueId(item.id).setGridFightEquipmentId(item.equipmentId);
            }
        }
    }
}
