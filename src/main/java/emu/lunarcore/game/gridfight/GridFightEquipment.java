package emu.lunarcore.game.gridfight;

import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Primary seasonal recipes and pinned M7H dressing rules; all failures precede board mutation. */
final class GridFightEquipment {
    private GridFightEquipment() {}
    static Equipment item(Run r,int id){return r.equipment.stream().filter(x->x.id==id).findFirst().orElse(null);}
    static Equipment award(Run r,GridFightEngine engine,int equipmentId){
        if(!engine.data().seasonEquipmentIds.contains(equipmentId))throw new IllegalArgumentException("Unsupported awarded equipment");
        if(GridFightInvestmentItems.redirect(r,engine,equipmentId))return null;
        var item=new Equipment();item.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);item.equipmentId=equipmentId;r.equipment.add(item);return item;
    }
    static Role role(Run r,int id){return r.roles.stream().filter(x->x.id==id).findFirst().orElse(null);}
    static Role wearer(Run r,int id){return r.roles.stream().filter(x->x.equipmentIds.contains(id)).findFirst().orElse(null);}
    static boolean ready(Run r){return GridFightEngine.preparationEditable(r);}
    static List<Integer> traits(Run r,GridFightCatalog c,Role role){
        // Unknown saved roles cannot activate a trait, including through an emblem.
        if(!c.roles.containsKey(role.roleId))return List.of();
        var result=new TreeSet<>(ints(c.roles.get(role.roleId),"TraitList"));
        int slTrait=GridFightSpotLights.traitForRole(r,c,role.id);if(slTrait!=0&&c.traits.containsKey(slTrait))result.add(slTrait);
        for(int id:role.equipmentIds){var item=item(r,id);var row=item==null?null:c.equipment.get(item.equipmentId);if(row!=null&&Set.of("OriginEmblem","ClassEmblem").contains(row.get("EquipFunc").getAsString())){var params=ints(row,"EquipFuncParamList");if(!params.isEmpty()&&c.traits.containsKey(params.getFirst()))result.add(params.getFirst());}}return List.copyOf(result);
    }
    static int extraTraitMembers(Run r,GridFightCatalog c,int trait,List<Role> members){int count=0;for(var role:members)for(int id:role.equipmentIds){var item=item(r,id);var row=item==null?null:c.equipment.get(item.equipmentId);if(row!=null&&"AddTraitLayer".equals(row.get("EquipFunc").getAsString())&&ints(row,"EquipFuncParamList").stream().findFirst().orElse(0)==trait)count++;}return count;}
    static int activeBonus(Run r,GridFightCatalog c,boolean includeCrowns){int count=0;for(var item:r.equipment){var row=c.equipment.get(item.equipmentId);if(row!=null&&"AvatarMaxNumberAdd".equals(row.get("EquipFunc").getAsString())&&(includeCrowns||item.equipmentId!=350701))count=Math.addExact(count,ints(row,"EquipFuncParamList").stream().findFirst().orElse(0));}return count;}
    static int crownBonus(Run r){return (int)r.equipment.stream().filter(x->x.equipmentId==350701).count();}
    static void inherit(Run r,GridFightCatalog c,Role keep,Role lost){
        // Preserve excess/restricted items in the bag instead of producing impossible fourth normal slots.
        keep.employmentLocked |= lost.employmentLocked;
        GridFightDice.destroy(r,lost);
        for(int id:List.copyOf(lost.equipmentIds)){var item=item(r,id);if(item==null)continue;
            long normal=keep.equipmentIds.stream().map(unique->item(r,unique)).filter(Objects::nonNull).filter(x->!implant(c,x)).count();
            boolean implantOccupied=keep.equipmentIds.stream().map(unique->item(r,unique)).filter(Objects::nonNull).anyMatch(x->implant(c,x));
            boolean fusion=GridFightInvestmentHooks.has(r,"RadiantFusion")&&"Craftable".equals(c.equipment.get(item.equipmentId).get("EquipCategory").getAsString())
                &&keep.equipmentIds.stream().map(unique->item(r,unique)).filter(Objects::nonNull).anyMatch(x->x.equipmentId==item.equipmentId&&dressedRecipe(r,c,item.equipmentId,x.equipmentId)!=0);
            if(fusion)equip(r,c,keep,item);
            else if(canDress(r,c,keep,item)&&(implant(c,item)?!implantOccupied:normal<c.constant("GridFight_AvatarDressEquipNum")))keep.equipmentIds.add(id);
        }lost.equipmentIds.clear();GridFightDice.apply(r,c,keep);
    }
    private static boolean implant(GridFightCatalog c,Equipment item){return "Implants".equals(c.equipment.get(item.equipmentId).get("EquipType").getAsString());}
    static int recipe(GridFightCatalog c,int first,int second,int target){
        var ids=List.of(first,second).stream().sorted().toList();return c.crafts.stream().filter(row->target==0||number(row,"CraftEquipID")==target).filter(row->ints(row,"CostEquipList").stream().sorted().toList().equals(ids)).mapToInt(row->number(row,"CraftEquipID")).filter(c.seasonEquipmentIds::contains).findFirst().orElse(0);
    }
    private static int dressedRecipe(Run r,GridFightCatalog c,int first,int second){
        int normal=recipe(c,first,second,0);if(normal!=0)return normal;
        if(first!=second||!GridFightInvestmentHooks.has(r,"RadiantFusion")||!"Craftable".equals(c.equipment.get(first).get("EquipCategory").getAsString()))return 0;
        int upgrade=number(c.equipmentUpgrade.get(first),"UpgradeID");return c.seasonEquipmentIds.contains(upgrade)?upgrade:0;
    }
    static boolean canDress(Run r,GridFightCatalog c,Role role,Equipment item){
        var row=c.equipment.get(item.equipmentId);if(row==null||GridFightDice.restricted(r,item)||!c.seasonEquipmentIds.contains(item.equipmentId))return false;
        if(item.equipmentId==35030404&&GridFightInvestmentHooks.has(r,"RecommendedDice")&&GridFightDice.recommendedPool(c,role.roleId,role.position<=4).isEmpty())return false;
        if(implant(c,item)&&role.position>=14)return false;
        var equipped=role.equipmentIds.stream().filter(id->id!=item.id).map(id->item(r,id)).toList();if(equipped.stream().anyMatch(Objects::isNull))return false;
        var normal=equipped.stream().filter(x->!implant(c,x)).toList();
        if(!implant(c,item)){
            if(normal.size()>=c.constant("GridFight_AvatarDressEquipNum")&&normal.stream().noneMatch(x->dressedRecipe(r,c,item.equipmentId,x.equipmentId)!=0))return false;
            if(normal.stream().anyMatch(x->"DressRuleAllSlotEmpty".equals(c.equipment.get(x.equipmentId).get("DressRule").getAsString())))return false;
        }
        var params=ints(row,"DressRuleParamList");
        boolean elationUnlock=GridFightInvestmentHooks.has(r,"ElationEquipDress")&&Set.of("TraitSpecial","Other").contains(row.get("EquipCategory").getAsString());
        if(elationUnlock)return true;
        return switch(row.get("DressRule").getAsString()){
            case "DressRuleNotUnique"->true;
            case "DressRuleUnique"->equipped.stream().noneMatch(x->x.equipmentId==item.equipmentId)||equipped.stream().anyMatch(x->dressedRecipe(r,c,item.equipmentId,x.equipmentId)!=0);
            case "DressRuleAllSlotEmpty"->normal.isEmpty();
            case "DressRuleLeader"->role.position==1;
            case "DressRuleTraitOnly"->params.stream().anyMatch(traits(r,c,role)::contains);
            case "DressRuleUniqueAndExclusiveTrait"->equipped.stream().noneMatch(x->x.equipmentId==item.equipmentId)&&params.stream().noneMatch(traits(r,c,role)::contains);
            case "DressRuleRoleOnly"->params.contains(role.roleId);
            default->false;
        };
    }
    static boolean dress(Run r,GridFightCatalog c,int roleId,int itemId){
        if(!ready(r))return false;var role=role(r,roleId);var item=item(r,itemId);return role!=null&&item!=null&&equip(r,c,role,item);
    }
    private static boolean equip(Run r,GridFightCatalog c,Role role,Equipment item){
        int itemId=item.id;if(role.equipmentIds.contains(itemId)||!canDress(r,c,role,item))return false;
        int crafted=0,otherId=0;if(!implant(c,item))for(int id:role.equipmentIds){var other=item(r,id);if(!implant(c,other)&&(crafted=dressedRecipe(r,c,item.equipmentId,other.equipmentId))!=0){otherId=id;break;}}
        if(crafted!=0&&GridFightInvestmentItems.replacementSource(r,c,crafted)==0){
            var candidate=new Role();candidate.id=role.id;candidate.roleId=role.roleId;candidate.star=role.star;candidate.position=role.position;
            for(int id:role.equipmentIds)if(id!=otherId&&id!=itemId)candidate.equipmentIds.add(id);
            var result=new Equipment();result.id=r.nextRoleId;result.equipmentId=crafted;
            if(!canDress(r,c,candidate,result))return false;
        }
        var previous=wearer(r,itemId);if(previous!=null)previous.equipmentIds.remove(Integer.valueOf(itemId));
        if(implant(c,item))role.equipmentIds.removeIf(id->implant(c,item(r,id)));
        role.equipmentIds.add(itemId);
        if(crafted!=0){int material=otherId;role.equipmentIds.removeIf(id->id==itemId||id==material);r.equipment.removeIf(x->x.id==itemId||x.id==material);var engine=new GridFightEngine(c);var added=award(r,engine,crafted);if(added!=null)role.equipmentIds.add(added.id);GridFightInvestmentHooks.equipmentCrafted(r,engine);}
        if(previous!=null)GridFightDice.apply(r,c,previous);GridFightDice.apply(r,c,role);return true;
    }
    static boolean craft(Run r,GridFightCatalog c,int target,List<Integer> materials,int source,int trackId){
        if(!ready(r)||materials.size()!=2||new HashSet<>(materials).size()!=2||source<0||source>3)return false;
        var first=item(r,materials.getFirst());var second=item(r,materials.getLast());if(first==null||second==null||GridFightDice.restricted(r,first)||GridFightDice.restricted(r,second)||wearer(r,first.id)!=null||wearer(r,second.id)!=null)return false;
        int result=recipe(c,first.equipmentId,second.equipmentId,target);if(result==0)return false;Role tracked=null;
        if((source==2||source==3)&&trackId!=0){tracked=role(r,trackId);if(tracked==null)return false;}
        r.equipment.remove(first);r.equipment.remove(second);var added=award(r,new GridFightEngine(c),result);
        if(added!=null&&tracked!=null&&canDress(r,c,tracked,added))tracked.equipmentIds.add(added.id);GridFightInvestmentHooks.equipmentCrafted(r,new GridFightEngine(c));GridFightDice.reconcile(r,c);return true;
    }
    static boolean useForge(Run r,GridFightCatalog c,int id,int index){
        if(!ready(r)&&!(r!=null&&!r.settled&&r.phase==GridFightEngine.RETURN))return false;
        var forge=r.forges.stream().filter(x->x.id==id).findFirst().orElse(null);var row=forge==null?null:c.forges.get(forge.itemId);
        if(row==null||!"Equip".equals(row.get("FuncType").getAsString())||index<0||index>=forge.choices.size())return false;int target=forge.choices.get(index);if(!c.seasonEquipmentIds.contains(target))return false;
        if(!GridFightInvestmentItems.canResolveContract(r,c,forge,target))return false;
        if(forge.selectionInvestment!=0||!GridFightInvestmentItems.redirectOwnedBasic(r,new GridFightEngine(c),target)){
            int resolved=GridFightInvestmentItems.replacedItem(r,c,target);
            int next=Math.addExact(r.nextRoleId,1);var item=new Equipment();item.id=r.nextRoleId;item.equipmentId=resolved;r.equipment.add(item);r.nextRoleId=next;
        }
        GridFightInvestmentItems.resolveContract(r,forge,target);r.forges.remove(forge);return true;
    }
    static boolean selectRecommended(Run r,GridFightCatalog c,int queue,int equipmentId){
        if(r==null||r.settled||r.phase!=GridFightEngine.RECOMMEND||r.queue!=queue||!r.recommendedEquipmentIds.contains(equipmentId)||!c.seasonEquipmentIds.contains(equipmentId))return false;
        int resolved=GridFightInvestmentItems.replacedItem(r,c,equipmentId);
        int next=Math.addExact(r.nextRoleId,1);var item=new Equipment();item.id=r.nextRoleId;item.equipmentId=resolved;r.equipment.add(item);r.nextRoleId=next;r.recommendedEquipmentIds.clear();r.phase=r.spotLightChoice==null?GridFightEngine.PREPARING:GridFightEngine.SPOTLIGHT;r.queue++;return true;
    }
    static boolean useConsumable(Run r,GridFightEngine e,int group,int roleId,int itemId){
        if(!ready(r))return false;var c=e.data();var consumable=r.consumables.stream().filter(x->x.id==group&&x.count>0).findFirst().orElse(null);var config=consumable==null?null:c.consumables.get(consumable.itemId);if(config==null)return false;
        String rule=config.get("ConsumableRule").getAsString();var target=role(r,roleId);var equipment=item(r,itemId);
        if(equipment!=null&&GridFightDice.restricted(r,equipment))return false;
        if("Remove".equals(rule)){if(target==null||target.equipmentIds.isEmpty())return false;target.equipmentIds.clear();}
        else if("Upgrade".equals(rule)){
            var upgrade=equipment==null?null:c.equipmentUpgrade.get(equipment.equipmentId);int upgraded=number(upgrade,"UpgradeID");if(upgraded==0||!c.seasonEquipmentIds.contains(upgraded))return false;
            int resolved=GridFightInvestmentItems.replacedItem(r,c,upgraded);
            int next=Math.addExact(r.nextRoleId,1);var wearer=wearer(r,itemId);var added=new Equipment();added.id=r.nextRoleId;added.equipmentId=resolved;r.nextRoleId=next;r.equipment.remove(equipment);r.equipment.add(added);if(wearer!=null)wearer.equipmentIds.remove(Integer.valueOf(itemId));
        }
        else if("Roll".equals(rule)){
            var equipped=target==null?List.<Equipment>of():target.equipmentIds.stream().map(id->item(r,id)).toList();if(equipped.stream().anyMatch(Objects::isNull))return false;
            var originals=equipment!=null?List.of(equipment):equipped.stream().filter(x->!implant(c,x)&&!GridFightDice.restricted(r,x)).toList();
            if(originals.isEmpty()||equipment!=null&&wearer(r,itemId)!=null)return false;
            var random=new Run();random.randomState=r.randomState;var replacements=new ArrayList<Equipment>();int next=r.nextRoleId;
            for(var original:originals){if(implant(c,original))return false;String originalCategory=c.equipment.get(original.equipmentId).get("EquipCategory").getAsString();String category="Basic".equals(originalCategory)&&GridFightInvestmentHooks.has(r,"BasicRerollUpgrade")?"Craftable":originalCategory;var pool=c.equipment.values().stream().filter(x->x.get("EquipCategory").getAsString().equals(category)).map(x->number(x,"ID")).filter(id->id!=original.equipmentId&&c.seasonEquipmentIds.contains(id)).sorted().toList();if(pool.isEmpty())return false;int rolled=pool.get(GridFightEngine.next(random,pool.size()));int resolved=GridFightInvestmentItems.replacedItem(r,c,rolled);var added=new Equipment();added.id=next;next=Math.addExact(next,1);added.equipmentId=resolved;replacements.add(added);}
            for(var original:originals){var wearer=wearer(r,original.id);if(wearer!=null)wearer.equipmentIds.remove(Integer.valueOf(original.id));r.equipment.remove(original);}r.equipment.addAll(replacements);r.nextRoleId=next;r.randomState=random.randomState;
        }else if("Copy".equals(rule)){
            var params=ints(config,"ConsumableParamList");if(target==null||params.size()<2||params.get(1)!=1||number(c.roles.get(target.roleId),"Rarity")>params.getFirst()||params.size()>2&&!traits(r,c,target).contains(params.get(2))||e.freeBench(r)==0)return false;
            if(!e.acquireRole(r,target.roleId,1))return false;
        }else if("CopyChimera".equals(rule)){
            var chimeraRole=target!=null?target:r.roles.stream().filter(x->traits(r,c,x).contains(100202)).findFirst().orElse(null);
            if(chimeraRole==null||e.freeBench(r)==0||!e.acquireRole(r,chimeraRole.roleId,1))return false;
        }else if("UpgradeChimera".equals(rule)){
            var chimeraRole=target!=null?target:r.roles.stream().filter(x->traits(r,c,x).contains(100202)&&c.roleStars.containsKey(x.roleId*16+x.star+1)).findFirst().orElse(null);
            if(chimeraRole==null||!c.roleStars.containsKey(chimeraRole.roleId*16+chimeraRole.star+1))return false;
            chimeraRole.star++;e.merge(r,chimeraRole.roleId);
        }else if("GainRecommendEquip".equals(rule)){
            var params=ints(config,"ConsumableParamList");if(target==null||params.isEmpty()||params.getFirst()<=0||params.getFirst()>16)return false;var role=c.roles.get(target.roleId);if(role==null)return false;
            var rows=c.equipmentRecommendations.stream().filter(row->number(row,"RoleID")==target.roleId).toList();if(rows.isEmpty())return false;var row=rows.stream().filter(value->value.get("FrontBackType").getAsString().equalsIgnoreCase(role.get("FrontBackType").getAsString())).findFirst().orElse(rows.getFirst());
            var first=ints(row,"FirstRecommendEquipList").stream().filter(c.seasonEquipmentIds::contains).distinct().collect(java.util.stream.Collectors.toCollection(ArrayList::new));var second=ints(row,"SecondRecommendEquipList").stream().filter(c.seasonEquipmentIds::contains).distinct().collect(java.util.stream.Collectors.toCollection(ArrayList::new));var random=new Run();random.randomState=r.randomState;var selected=new ArrayList<Integer>();
            int needed=params.getFirst();for(int i=0;i<(needed+1)/2&&!first.isEmpty();i++)selected.add(first.remove(GridFightEngine.next(random,first.size())));second.removeAll(selected);while(selected.size()<needed&&!second.isEmpty())selected.add(second.remove(GridFightEngine.next(random,second.size())));first.removeAll(selected);while(selected.size()<needed&&!first.isEmpty())selected.add(first.remove(GridFightEngine.next(random,first.size())));if(selected.size()!=needed)return false;
            for(int i=selected.size()-1;i>0;i--)Collections.swap(selected,i,GridFightEngine.next(random,i+1));r.randomState=random.randomState;r.recommendedEquipmentIds=selected;r.phase=GridFightEngine.RECOMMEND;
        }else return false;
        GridFightDice.reconcile(r,c);if(config.get("IfConsume").getAsBoolean()){consumable.count--;if(consumable.count==0)r.consumables.remove(consumable);}return true;
    }
    static boolean recycle(Run r,GridFightEngine e,int itemUniqueId){
        if(!ready(r))return false;
        var c=e.data();var item=item(r,itemUniqueId);
        if(item==null||wearer(r,item.id)!=null||GridFightNpcs.holds(r,item.id)||GridFightDice.restricted(r,item))return false;
        var row=c.equipment.get(item.equipmentId);if(row==null)return false;
        String category=row.get("EquipCategory").getAsString();
        boolean canSell=GridFightInvestmentHooks.has(r,"SellEquipment")||GridFightInvestmentHooks.has(r,"ElationEquipDress")||Set.of("Trash","GoldTrash","Basic","Craftable","Radiant","Emblem","TraitSpecial","Other").contains(category);
        if(!canSell)return false;
        int baseGold=switch(category){
            case "Trash"->1;
            case "Basic"->2;
            case "Craftable","Emblem"->4;
            case "Radiant","GoldTrash","Crown"->6;
            case "TraitSpecial","Other"->3;
            default->2;
        };
        int bonus=GridFightInvestmentHooks.elationSellBonus(r,e);
        r.equipment.remove(item);
        r.gold=Math.addExact(r.gold,Math.addExact(baseGold,bonus));
        return true;
    }
}
