package emu.lunarcore.game.gridfight;

import com.google.gson.JsonObject;
import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Replacement of newly awarded/crafted equipment. Resolving an owned selection item is not a new award. */
final class GridFightInvestmentItems {
    private GridFightInvestmentItems() {}
    static int replacementSource(Run run,GridFightCatalog catalog,int equipmentId){
        var equipment=catalog.equipment.get(equipmentId);if(equipment==null)return 0;
        int contract=contractSource(run,catalog,equipmentId);if(contract!=0)return contract;
        for(int id:run.investments){var rule=economy(id);
            if(rule!=null&&"EquipmentReplacement".equals(rule.get("kind").getAsString())
                    &&rule.get("category").getAsString().equals(equipment.get("EquipCategory").getAsString())){
                int target=value(new GridFightEngine(catalog),id,rule,"item");
                if(target!=equipmentId)return id;
            }
        }
        return 0;
    }
    static int replacedItem(Run run,GridFightCatalog catalog,int equipmentId){
        var equipment=catalog.equipment.get(equipmentId);if(equipment==null)return equipmentId;
        for(int id:run.investments){var rule=economy(id);
            if(rule!=null&&"EquipmentReplacement".equals(rule.get("kind").getAsString())
                    &&rule.has("convertExisting")&&rule.get("convertExisting").getAsBoolean()
                    &&rule.get("category").getAsString().equals(equipment.get("EquipCategory").getAsString())){
                int target=value(new GridFightEngine(catalog),id,rule,"item");
                if(catalog.seasonEquipmentIds.contains(target))return target;
            }
        }
        return equipmentId;
    }
    static void convertExisting(Run run,GridFightEngine engine,int id,JsonObject rule){
        if(rule==null||!rule.has("convertExisting")||!rule.get("convertExisting").getAsBoolean())return;
        var catalog=engine.data();String category=rule.get("category").getAsString();
        int target=value(engine,id,rule,"item");
        if(!catalog.seasonEquipmentIds.contains(target))throw new IllegalArgumentException("Unsupported replacement target");
        var before=copy(run);boolean changed=false;
        for(var item:run.equipment.stream().sorted(Comparator.comparingInt(x->x.id)).toList()){
            if(item.equipmentId==target||GridFightDice.restricted(run,item))continue;
            var config=catalog.equipment.get(item.equipmentId);
            if(config==null||!category.equals(config.get("EquipCategory").getAsString()))continue;
            int oldId=item.id;var wearer=GridFightEquipment.wearer(run,oldId);
            int nextId=run.nextRoleId;run.nextRoleId=Math.addExact(run.nextRoleId,1);
            item.id=nextId;item.equipmentId=target;
            if(wearer!=null){
                int slot=wearer.equipmentIds.indexOf(oldId);
                if(slot>=0){
                    wearer.equipmentIds.remove(slot);
                    if(GridFightEquipment.canDress(run,catalog,wearer,item))wearer.equipmentIds.add(slot,nextId);
                }
            }
            changed=true;
        }
        if(changed)run.investmentEffects.add(new Effect(id,before,copy(run)));
    }
    static boolean redirect(Run run,GridFightEngine engine,int equipmentId){
        int id=replacementSource(run,engine.data(),equipmentId);if(id==0)return false;
        if("ExclusiveContract".equals(economy(id).get("kind").getAsString())){
            GridFightInvestmentHooks.itemGrant(run,engine,id,state(run,id).selectedEquipmentId,1);return true;
        }
        var rule=economy(id);GridFightInvestmentHooks.itemGrant(run,engine,id,value(engine,id,rule,"item"),1);
        return true;
    }

    /** Only current seasonal advanced recipes made from basic equipment qualify. */
    static List<Integer> contractPool(GridFightCatalog c){
        return c.crafts.stream().filter(row->{
            int target=number(row,"CraftEquipID");var materials=ints(row,"CostEquipList");
            var equipment=c.equipment.get(target);
            return c.seasonEquipmentIds.contains(target)&&equipment!=null&&"Craftable".equals(equipment.get("EquipCategory").getAsString())
                &&materials.size()==2&&materials.stream().allMatch(c.basicEquipmentPool::contains);
        }).map(row->number(row,"CraftEquipID")).distinct().sorted().toList();
    }
    static void offerContract(Run run,GridFightEngine e,int id,JsonObject rule){
        var pool=new ArrayList<>(contractPool(e.data()));int count=value(e,id,rule,"choices");
        if(count<=0||count>pool.size())throw new IllegalArgumentException("Invalid contract offer size");
        var grant=new InvestmentGrant();grant.augmentId=id;
        var drop=new InvestmentDrop();drop.type=5;drop.itemId=value(e,id,rule,"item");drop.num=1;drop.selectionInvestment=id;
        for(int i=0;i<count;i++)drop.choices.add(pool.remove(GridFightEngine.next(run,pool.size())));
        grant.drops.add(drop);run.pendingInvestmentGrants.add(grant);drain(run,e);
    }
    static boolean canResolveContract(Run run,GridFightCatalog c,Forge forge,int target){
        if(forge.selectionInvestment==0)return true;
        var rule=economy(forge.selectionInvestment);
        return rule!=null&&"ExclusiveContract".equals(rule.get("kind").getAsString())
            &&run.investments.contains(forge.selectionInvestment)&&contractPool(c).contains(target)
            &&run.investmentStates.stream().anyMatch(s->s.id==forge.selectionInvestment&&s.selectedEquipmentId==0);
    }
    static void resolveContract(Run run,Forge forge,int target){
        if(forge.selectionInvestment!=0)state(run,forge.selectionInvestment).selectedEquipmentId=target;
    }
    private static int contractSource(Run run,GridFightCatalog c,int material){
        if(!c.basicEquipmentPool.contains(material))return 0;
        for(int id:run.investments){var rule=economy(id);
            if(rule==null||!"ExclusiveContract".equals(rule.get("kind").getAsString()))continue;
            var selected=run.investmentStates.stream().filter(s->s.id==id).findFirst().orElse(null);
            if(selected!=null&&selected.selectedEquipmentId!=0&&c.crafts.stream().anyMatch(row->number(row,"CraftEquipID")==selected.selectedEquipmentId&&ints(row,"CostEquipList").contains(material)))return id;
        }return 0;
    }
    /** Resolving a basic selector may fulfill a contract, but must not create another basic selector. */
    static boolean redirectOwnedBasic(Run run,GridFightEngine e,int equipment){
        if(contractSource(run,e.data(),equipment)==0)return false;
        return redirect(run,e,equipment);
    }
}
