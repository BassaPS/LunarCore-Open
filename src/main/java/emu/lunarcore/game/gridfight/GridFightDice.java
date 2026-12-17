package emu.lunarcore.game.gridfight;

import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** M7H dice equipment: two saved same-category items, locked until their carrier is removed. */
final class GridFightDice {
    private GridFightDice() {}
    static boolean dice(int id){return id==35030404||id==35040404;}
    static boolean filled(Equipment item){return item!=null&&item.source==100;}
    static boolean restricted(Run r,Equipment item){return filled(item)||item!=null&&GridFightCameo.holds(r,item.id);}
    private static List<Integer> pool(GridFightCatalog c,int id){
        var row=c.equipment.get(id);if(row==null)return List.of();String category=row.get("EquipCategory").getAsString();
        return c.seasonEquipmentIds.stream().filter(x->{var v=c.equipment.get(x);return !dice(x)&&category.equals(v.get("EquipCategory").getAsString())&&!"Implants".equals(v.get("EquipType").getAsString())&&!"DressRuleAllSlotEmpty".equals(v.get("DressRule").getAsString());}).sorted().toList();
    }
    static boolean supported(GridFightCatalog c){return c.seasonEquipmentIds.contains(35030404)&&!pool(c,35030404).isEmpty()&&!pool(c,35040404).isEmpty();}
    static List<Integer> recommendedPool(GridFightCatalog c,int roleId,boolean front){
        String side=front?"Front":"Back";var allowed=new HashSet<>(pool(c,35030404));var ids=new TreeSet<Integer>();
        for(var row:c.equipmentRecommendations)if(number(row,"RoleID")==roleId&&side.equals(row.get("FrontBackType").getAsString())){
            ids.addAll(ints(row,"FirstRecommendEquipList"));ids.addAll(ints(row,"SecondRecommendEquipList"));
        }
        ids.retainAll(allowed);return List.copyOf(ids);
    }
    static boolean recommendedSupported(GridFightCatalog c){
        return supported(c)&&c.rolePool.stream().allMatch(id->!recommendedPool(c,id,true).isEmpty()&&!recommendedPool(c,id,false).isEmpty());
    }
    private static List<Integer> selected(Run r,GridFightCatalog c,Equipment carrier,Role role,DiceBinding binding){
        if(carrier.equipmentId!=35030404||!GridFightInvestmentHooks.has(r,"RecommendedDice"))return binding.equipmentIds;
        boolean front=role.position<=4;var pool=recommendedPool(c,role.roleId,front);
        if(pool.isEmpty())throw new IllegalStateException("Missing recommended dice equipment pool");
        var choice=binding.recommendations.stream().filter(x->x.roleId==role.roleId&&x.front==front).findFirst().orElse(null);
        if(choice==null){
            choice=new DiceRecommendation();choice.roleId=role.roleId;choice.front=front;
            for(int i=0;i<2;i++)choice.equipmentIds.add(pool.get(GridFightEngine.next(r,pool.size())));
            binding.recommendations.add(choice);
        }
        if(choice.equipmentIds.size()!=2||!pool.containsAll(choice.equipmentIds))throw new IllegalStateException("Invalid saved recommended dice binding");
        return choice.equipmentIds;
    }
    static void destroy(Run r,Role role){
        var ids=role.equipmentIds.stream().filter(id->filled(GridFightEquipment.item(r,id))).collect(java.util.stream.Collectors.toSet());
        role.equipmentIds.removeIf(ids::contains);r.equipment.removeIf(x->ids.contains(x.id));
    }
    private static DiceBinding roll(Run r,GridFightCatalog c,Equipment item){
        var pool=pool(c,item.equipmentId);if(pool.isEmpty())throw new IllegalStateException("Missing seasonal dice equipment pool");
        var binding=new DiceBinding();binding.diceId=item.id;
        for(int i=0;i<2;i++)binding.equipmentIds.add(pool.get(GridFightEngine.next(r,pool.size())));
        return binding;
    }
    static void apply(Run r,GridFightCatalog c,Role role){
        var carrier=role.equipmentIds.stream().map(id->GridFightEquipment.item(r,id)).filter(Objects::nonNull).filter(x->dice(x.equipmentId)).findFirst().orElse(null);
        if(carrier==null){destroy(r,role);return;}
        var binding=r.diceBindings.stream().filter(x->x.diceId==carrier.id).findFirst().orElse(null);
        if(binding==null){binding=roll(r,c,carrier);r.diceBindings.add(binding);}
        if(binding.equipmentIds.size()!=2||!pool(c,carrier.equipmentId).containsAll(binding.equipmentIds))throw new IllegalStateException("Invalid saved dice binding");
        var selected=selected(r,c,carrier,role,binding);
        var actual=role.equipmentIds.stream().map(id->GridFightEquipment.item(r,id)).filter(GridFightDice::filled).toList();
        if(actual.stream().map(x->x.equipmentId).toList().equals(selected))return;
        destroy(r,role);
        for(int id:selected){
            var item=new Equipment();item.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);item.equipmentId=id;item.source=100;r.equipment.add(item);role.equipmentIds.add(item.id);
        }
    }
    /** Called only during an owned mutation, never by a query. Prevent generated gear becoming permanent bag items. */
    static void reconcile(Run r,GridFightCatalog c){
        var carriers=r.equipment.stream().filter(x->dice(x.equipmentId)).map(x->x.id).collect(java.util.stream.Collectors.toSet());
        r.diceBindings.removeIf(x->!carriers.contains(x.diceId));
        for(var role:r.roles)apply(r,c,role);
        var worn=new HashSet<Integer>();for(var role:r.roles)worn.addAll(role.equipmentIds);
        r.equipment.removeIf(x->filled(x)&&!worn.contains(x.id));
    }
    /** Same binding follows a moved/unequipped die. Only an accepted completed battle renews the draw. */
    static void refill(Run r,GridFightCatalog c){
        var items=r.equipment.stream().filter(x->dice(x.equipmentId)).sorted(Comparator.comparingInt(x->x.id)).toList();if(items.isEmpty())return;
        var before=GridFightInvestments.copy(r);r.diceBindings.clear();
        for(var item:items)r.diceBindings.add(roll(r,c,item));
        for(var role:r.roles)destroy(r,role);reconcile(r,c);
        r.investmentEffects.add(new GridFightInvestments.Effect(0,before,GridFightInvestments.copy(r),14));
    }
}
