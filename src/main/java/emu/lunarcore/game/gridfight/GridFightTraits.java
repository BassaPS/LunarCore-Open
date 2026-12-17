package emu.lunarcore.game.gridfight;

import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** One activation calculation for the board, battle payload and investment properties. */
final class GridFightTraits {
    private GridFightTraits() {}
    record Activation(int id,int layer,List<Role> members,List<Npc> npcMembers) {}
    static List<Activation> activations(Run r,GridFightCatalog c){
        var groups=new TreeMap<Integer,List<Role>>();
        for(var role:r.roles)if(role.position>=1&&role.position<=13)
            for(int id:GridFightEquipment.traits(r,c,role))groups.computeIfAbsent(id,k->new ArrayList<>()).add(role);
        var npcGroups=new TreeMap<Integer,List<Npc>>();
        for(var npc:GridFightNpcs.all(r))for(int id:GridFightNpcs.traits(r,c,npc)){
            groups.computeIfAbsent(id,k->new ArrayList<>());npcGroups.computeIfAbsent(id,k->new ArrayList<>()).add(npc);
        }
        var result=new ArrayList<Activation>();
        for(var entry:groups.entrySet()){
            int id=entry.getKey();var members=entry.getValue();
            var npcs=npcGroups.getOrDefault(id,List.of());
            int rawCount=members.size()+npcs.size()+GridFightEquipment.extraTraitMembers(r,c,id,members);
            int count=id==200602&&r.investments.contains(240701)?Math.addExact(rawCount,GridFightNpcs.count(r)):rawCount;
            boolean equal=c.traits.containsKey(id)&&"EqualThan".equals(c.traits.get(id).get("ActivationType").getAsString());
            int layer=c.traitLayers.stream().filter(row->number(row,"TraitID")==id&&(equal?number(row,"Layer")==count:number(row,"Layer")<=count)).mapToInt(row->number(row,"Layer")).max().orElse(0);
            result.add(new Activation(id,layer,List.copyOf(members),List.copyOf(npcs)));
        }
        return result;
    }
    static int activeCount(Run r,GridFightCatalog c,boolean ordinaryOnly){
        return (int)activations(r,c).stream().filter(t->t.layer()>0).filter(t->!ordinaryOnly||Set.of("Origin","Class").contains(c.traits.get(t.id()).get("TraitType").getAsString())).count();
    }
}
