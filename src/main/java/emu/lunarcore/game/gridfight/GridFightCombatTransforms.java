package emu.lunarcore.game.gridfight;

import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Saved selection, ephemeral stats. Never turn a temporary battle upgrade into a sellable role. */
final class GridFightCombatTransforms {
    private GridFightCombatTransforms() {}
    private static List<Integer> policies(Run run,String... kinds){
        var accepted=Set.of(kinds);
        return run.investments.stream().sorted().filter(id->{var rule=GridFightInvestments.economy(id);return rule!=null&&accepted.contains(rule.get("kind").getAsString());}).toList();
    }
    static Run project(Run run,GridFightEngine engine){
        var policies=policies(run,"CombatStarPower","CombatStar");var equipmentPolicies=policies(run,"CombatRadiantEquipment");
        var grantPolicies=policies(run,"CombatRecommendedEquipment");
        if(policies.isEmpty()&&equipmentPolicies.isEmpty()&&grantPolicies.isEmpty())return GridFightXianzhou.project(run,run,engine);
        if(run.combatTransformNode!=run.node){run.combatTransforms.clear();run.combatEquipmentTransforms.clear();run.combatEquipmentGrants.clear();run.combatTransformNode=run.node;}
        var c=engine.data();
        for(int id:policies){
            var rule=GridFightInvestments.economy(id);int cost=GridFightInvestments.value(engine,id,rule,"cost"),star=GridFightInvestments.value(engine,id,rule,"star");
            var candidates=run.roles.stream().filter(r->r.position>=1&&r.position<=13&&number(c.roles.get(r.roleId),"Rarity")==cost&&c.roleStars.containsKey(r.roleId*16+star)).sorted(Comparator.comparingInt(r->r.id)).toList();
            var saved=run.combatTransforms.stream().filter(t->t.augmentId==id).findFirst().orElse(null);
            // An actor that was sold or moved to the bench is no longer eligible; new entry uses the current board.
            if(saved!=null&&candidates.stream().anyMatch(r->r.id==saved.roleUniqueId))continue;
            run.combatTransforms.removeIf(t->t.augmentId==id);
            if(candidates.isEmpty())continue;
            double power="CombatStarPower".equals(rule.get("kind").getAsString())
                ?c.augments.get(id).getAsJsonArray("EffectParamList").get(rule.get("powerParam").getAsInt()).getAsJsonObject().get("Value").getAsDouble():0;
            long fixed=Math.round(power*1000);if(!Double.isFinite(power)||fixed<0||fixed>Integer.MAX_VALUE)throw new IllegalArgumentException("Invalid combat power bonus");
            var t=new CombatTransform();t.augmentId=id;t.roleUniqueId=candidates.get(GridFightEngine.next(run,candidates.size())).id;t.star=star;t.powerBonus=(int)fixed;run.combatTransforms.add(t);
        }
        for(int id:equipmentPolicies)planEquipment(run,engine,id);
        for(int id:grantPolicies)planRecommendedEquipment(run,engine,id);
        var view=GridFightInvestments.copy(run);
        for(var t:run.combatEquipmentGrants){
            if(!grantPolicies.contains(t.augmentId))continue;
            var role=GridFightEquipment.role(view,t.roleUniqueId);if(role==null)continue;
            var item=new Equipment();item.id=t.equipmentUniqueId;item.equipmentId=t.equipmentId;
            view.equipment.add(item);role.equipmentIds.add(item.id);
        }
        for(var t:run.combatEquipmentTransforms){
            if(!equipmentPolicies.contains(t.augmentId))continue;
            var item=GridFightEquipment.item(view,t.equipmentUniqueId);
            if(item!=null&&item.equipmentId==t.originalEquipmentId)item.equipmentId=t.equipmentId;
        }
        for(var t:run.combatTransforms){
            if(!policies.contains(t.augmentId))continue;
            var role=view.roles.stream().filter(r->r.id==t.roleUniqueId&&r.position>=1&&r.position<=13).findFirst().orElse(null);if(role==null)continue;
            role.star=Math.max(role.star,t.star);
            // Only the detached battle view receives these values. The ordinary board and account are untouched.
            if(t.powerBonus!=0){
                if(role.permanentPropertyBonuses==null)role.permanentPropertyBonuses=new TreeMap<>();
                for(int property:List.of(1027,1030))role.permanentPropertyBonuses.merge(property,t.powerBonus,Math::addExact);
            }
        }
        return GridFightXianzhou.project(view,run,engine);
    }

    private static int radiant(GridFightCatalog c,Equipment item){
        var row=c.equipment.get(item.equipmentId);int target=number(c.equipmentUpgrade.get(item.equipmentId),"UpgradeID");var upgraded=c.equipment.get(target);
        return row!=null&&"Craftable".equals(row.get("EquipCategory").getAsString())&&c.seasonEquipmentIds.contains(target)&&upgraded!=null&&"Radiant".equals(upgraded.get("EquipCategory").getAsString())?target:0;
    }
    private static void planEquipment(Run run,GridFightEngine engine,int id){
        var c=engine.data();int required=GridFightInvestments.value(engine,id,GridFightInvestments.economy(id),"equipmentCount");
        var planned=new ArrayList<CombatEquipmentTransform>();
        for(var role:run.roles.stream().filter(r->r.position>=1&&r.position<=13).sorted(Comparator.comparingInt(r->r.id)).toList()){
            // Implants have their own slot and do not fill the ordinary three equipment slots.
            var worn=role.equipmentIds.stream().distinct().map(unique->GridFightEquipment.item(run,unique)).filter(Objects::nonNull).filter(item->!"Implants".equals(c.equipment.get(item.equipmentId).get("EquipType").getAsString())).sorted(Comparator.comparingInt(item->item.id)).toList();
            if(worn.size()!=required)continue;
            var candidates=worn.stream().filter(item->radiant(c,item)!=0).toList();if(candidates.isEmpty())continue;
            var saved=run.combatEquipmentTransforms.stream().filter(t->t.augmentId==id&&t.roleUniqueId==role.id&&candidates.stream().anyMatch(item->item.id==t.equipmentUniqueId&&item.equipmentId==t.originalEquipmentId&&radiant(c,item)==t.equipmentId)).findFirst().orElse(null);
            if(saved!=null){planned.add(saved);continue;}
            var item=candidates.get(GridFightEngine.next(run,candidates.size()));var t=new CombatEquipmentTransform();t.augmentId=id;t.roleUniqueId=role.id;t.equipmentUniqueId=item.id;t.originalEquipmentId=item.equipmentId;t.equipmentId=radiant(c,item);planned.add(t);
        }
        run.combatEquipmentTransforms.removeIf(t->t.augmentId==id);run.combatEquipmentTransforms.addAll(planned);
    }

    private static List<Equipment> ordinaryEquipment(Run run,GridFightCatalog c,Role role){
        return role.equipmentIds.stream().distinct().map(id->GridFightEquipment.item(run,id)).filter(Objects::nonNull)
            .filter(item->c.equipment.containsKey(item.equipmentId)&&!"Implants".equals(c.equipment.get(item.equipmentId).get("EquipType").getAsString()))
            .sorted(Comparator.comparingInt(item->item.id)).toList();
    }
    /** Exact seasonal recommendations for this board position. No fallback to arbitrary equipment. */
    static List<Integer> recommendedEquipment(Run run,GridFightCatalog c,Role role){
        String side=role.position<=4?"Front":"Back";
        var ids=new TreeSet<Integer>();
        for(var row:c.equipmentRecommendations)if(number(row,"RoleID")==role.roleId&&side.equals(row.get("FrontBackType").getAsString())){
            ids.addAll(ints(row,"FirstRecommendEquipList"));ids.addAll(ints(row,"SecondRecommendEquipList"));
        }
        return ids.stream().filter(c.seasonEquipmentIds::contains).filter(id->{
            var row=c.equipment.get(id);if(row==null||!"Craftable".equals(row.get("EquipCategory").getAsString()))return false;
            // Temporary grants never craft/fuse an owned unique item to bypass its dress restriction.
            if("DressRuleUnique".equals(row.get("DressRule").getAsString())&&role.equipmentIds.stream().map(unique->GridFightEquipment.item(run,unique)).filter(Objects::nonNull).anyMatch(item->item.equipmentId==id))return false;
            var item=new Equipment();item.id=run.nextRoleId;item.equipmentId=id;
            return GridFightEquipment.canDress(run,c,role,item);
        }).toList();
    }
    private static void planRecommendedEquipment(Run run,GridFightEngine engine,int id){
        var c=engine.data();var rule=GridFightInvestments.economy(id);
        int required=GridFightInvestments.value(engine,id,rule,"equipmentCount"),maximum=GridFightInvestments.value(engine,id,rule,"roleCount");
        var candidates=new TreeMap<Integer,List<Integer>>();var worn=new HashMap<Integer,List<Integer>>();
        for(var role:run.roles)if(role.position>=1&&role.position<=13){
            var items=ordinaryEquipment(run,c,role);if(items.size()!=required)continue;
            var recommendations=recommendedEquipment(run,c,role);if(recommendations.isEmpty())continue;
            candidates.put(role.id,recommendations);worn.put(role.id,items.stream().map(item->item.id).toList());
        }
        var planned=new ArrayList<CombatEquipmentGrant>();
        for(var saved:run.combatEquipmentGrants)if(saved.augmentId==id&&planned.size()<maximum&&candidates.containsKey(saved.roleUniqueId)
            &&candidates.get(saved.roleUniqueId).contains(saved.equipmentId)&&worn.get(saved.roleUniqueId).equals(saved.wornEquipmentIds)
            &&saved.equipmentUniqueId>0&&saved.equipmentUniqueId<run.nextRoleId&&GridFightEquipment.item(run,saved.equipmentUniqueId)==null){
            planned.add(saved);candidates.remove(saved.roleUniqueId);
        }
        // Stable per-node receipts make retries deterministic; only invalidated actors are replaced.
        while(planned.size()<maximum&&!candidates.isEmpty()){
            var roleIds=new ArrayList<>(candidates.keySet());int roleId=roleIds.get(GridFightEngine.next(run,roleIds.size()));var choices=candidates.remove(roleId);
            var saved=new CombatEquipmentGrant();saved.augmentId=id;saved.roleUniqueId=roleId;saved.equipmentId=choices.get(GridFightEngine.next(run,choices.size()));
            saved.equipmentUniqueId=run.nextRoleId;run.nextRoleId=Math.addExact(run.nextRoleId,1);saved.wornEquipmentIds.addAll(worn.get(roleId));planned.add(saved);
        }
        run.combatEquipmentGrants.removeIf(t->t.augmentId==id);run.combatEquipmentGrants.addAll(planned);
    }
}
