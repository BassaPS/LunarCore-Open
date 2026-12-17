package emu.lunarcore.game.gridfight;

import com.google.gson.JsonObject;
import java.util.*;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.GridFightTraitInfo;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** M7H equipment projection, using current layer tables and saved per-node choices. */
final class GridFightXianzhou {
    static final int TRAIT=100102, EFFECT=1001021;
    private GridFightXianzhou() {}
    private static int chance(GridFightEngine engine,int id,JsonObject rule){
        int index=rule.get("chanceParam").getAsInt();
        double value=engine.data().augments.get(id).getAsJsonArray("EffectParamList").get(index).getAsJsonObject().get("Value").getAsDouble();
        if(!Double.isFinite(value)||value<0||value>1)throw new IllegalArgumentException("Invalid Xianzhou upgrade chance");
        return Math.toIntExact(Math.round(value*1_000_000));
    }
    static boolean supported(GridFightEngine engine,int id,JsonObject rule){
        var c=engine.data();
        return chance(engine,id,rule)>0&&c.traitEffectLayers.stream().anyMatch(row->number(row,"ID")==EFFECT)
            &&c.seasonEquipmentIds.stream().anyMatch(item->"Radiant".equals(category(c,item)));
    }
    private static String category(GridFightCatalog c,int id){return c.equipment.get(id).get("EquipCategory").getAsString();}
    /** Current native getter reads oneof111 -> field1; the value is the fleet's weighted equipment count. */
    static void battle(Run run,Run view,GridFightCatalog c,GridFightTraitInfo trait){
        if(run.xianzhouPolicyVersion!=1||trait.getTraitId()!=TRAIT||trait.getLayer()==0)return;
        var parameters=c.traitEffectLayers.stream().filter(row->number(row,"ID")==EFFECT&&number(row,"Layer")==trait.getLayer()).findFirst().orElseThrow().getAsJsonArray("EffectParamList");
        var worn=new TreeSet<Integer>();
        for(var role:view.roles)if(role.position>=1&&role.position<=13)worn.addAll(role.equipmentIds);
        for(var npc:GridFightNpcs.all(view))worn.addAll(npc.equipmentIds);
        int total=0;
        for(int unique:worn){
            var item=GridFightEquipment.item(view,unique);if(item==null)throw new IllegalStateException("Missing fleet equipment");
            String category=category(c,item.equipmentId);Integer weight=c.equipmentCounts.get(category);
            if(weight==null)throw new IllegalArgumentException("Unmapped fleet equipment category");
            if(run.xianzhouBattleNode==run.node&&run.xianzhouUpgrades.stream().anyMatch(t->t.equipmentUniqueId==unique&&t.equipmentId==item.equipmentId))
                weight=parameters.get("Radiant".equals(category)?3:2).getAsJsonObject().get("Value").getAsInt();
            total=Math.addExact(total,weight);
        }
        for(int id:ints(c.traits.get(TRAIT),"TraitEffectList")){
            var effect=trait.getMutableTraitEffectList().next().setEffectId(id);
            if(id==EFFECT)effect.getMutableMBFPDONDIEM().setJHJJPIAPPHO(total);
        }
    }
    private static List<Integer> pool(Run view,GridFightCatalog c,Role role,Equipment source,String category){
        return c.seasonEquipmentIds.stream().filter(id->category.equals(category(c,id))).sorted().filter(id->{
            var candidate=new Equipment();candidate.id=source.id;candidate.equipmentId=id;
            // A battle projection does not craft duplicate unique items, even with RadiantFusion.
            var row=c.equipment.get(id);
            if("DressRuleUnique".equals(row.get("DressRule").getAsString())&&role.equipmentIds.stream()
                    .filter(uid->uid!=source.id).map(uid->GridFightEquipment.item(view,uid)).filter(Objects::nonNull).anyMatch(item->item.equipmentId==id))return false;
            return GridFightEquipment.canDress(view,c,role,candidate);
        }).toList();
    }
    static Run project(Run source,Run run,GridFightEngine engine){
        if(run.xianzhouPolicyVersion!=1)return source;
        var c=engine.data();
        if(run.xianzhouBattleNode!=run.node){run.xianzhouUpgrades.clear();run.xianzhouBattleNode=run.node;}
        var active=GridFightTraits.activations(run,c).stream().filter(t->t.id()==TRAIT&&t.layer()>0).findFirst().orElse(null);
        if(active==null){run.xianzhouUpgrades.clear();return source;}
        var table=c.traitEffectLayers.stream().filter(row->number(row,"ID")==EFFECT&&number(row,"Layer")==active.layer()).findFirst()
            .orElseThrow(()->new IllegalArgumentException("Missing Xianzhou layer"));
        var parameters=table.getAsJsonArray("EffectParamList");
        int count=parameters.get(0).getAsJsonObject().get("Value").getAsInt(),grade=parameters.get(1).getAsJsonObject().get("Value").getAsInt();
        if(count<=0||count>99||grade<1||grade>3)throw new IllegalArgumentException("Unsupported Xianzhou layer");
        int probability=0;
        for(int id:run.investments){var rule=GridFightInvestments.economy(id);if(rule!=null&&"XianzhouRadiant".equals(rule.get("kind").getAsString()))probability=Math.max(probability,chance(engine,id,rule));}
        var view=source==run?GridFightInvestments.copy(run):source;
        var planned=new ArrayList<XianzhouUpgrade>();
        for(var original:active.members().stream().sorted(Comparator.comparingInt(role->role.id)).toList()){
            var role=GridFightEquipment.role(view,original.id);int side=grade==1?(role.position<=4?1:2):0;
            var basics=original.equipmentIds.stream().distinct().map(uid->GridFightEquipment.item(run,uid)).filter(Objects::nonNull)
                .filter(item->"Basic".equals(category(c,item.equipmentId))).sorted(Comparator.comparingInt(item->item.id)).limit(count).toList();
            for(var basic:basics){
                var item=GridFightEquipment.item(view,basic.id);if(item==null||item.equipmentId!=basic.equipmentId)continue;
                var ordinary=pool(view,c,role,item,grade==3?"Radiant":"Craftable");
                if(grade==1){
                    var recommended=new HashSet<Integer>();String position=role.position<=4?"Front":"Back";
                    for(var row:c.equipmentRecommendations)if(number(row,"RoleID")==role.roleId&&position.equals(row.get("FrontBackType").getAsString())){recommended.addAll(ints(row,"FirstRecommendEquipList"));recommended.addAll(ints(row,"SecondRecommendEquipList"));}
                    var preferred=ordinary.stream().filter(recommended::contains).toList();if(!preferred.isEmpty())ordinary=preferred;
                }
                var radiant=grade==3?ordinary:probability>0?pool(view,c,role,item,"Radiant"):List.<Integer>of();
                if(ordinary.isEmpty()||probability>0&&radiant.isEmpty())throw new IllegalArgumentException("No legal Xianzhou equipment target");
                int chance=probability;
                var saved=run.xianzhouUpgrades.stream().filter(t->t.roleUniqueId==role.id&&t.equipmentUniqueId==basic.id&&t.originalEquipmentId==basic.equipmentId
                    &&t.layer==active.layer()&&t.chance==chance&&t.side==side).findFirst().orElse(null);
                if(saved!=null&&!ordinary.contains(saved.equipmentId)&&!radiant.contains(saved.equipmentId))saved=null;
                if(saved==null){
                    var candidates=grade<3&&probability>0&&GridFightEngine.next(run,1_000_000)<probability?radiant:ordinary;
                    saved=new XianzhouUpgrade();saved.roleUniqueId=role.id;saved.equipmentUniqueId=basic.id;saved.originalEquipmentId=basic.equipmentId;
                    saved.equipmentId=candidates.get(GridFightEngine.next(run,candidates.size()));saved.layer=active.layer();saved.chance=probability;saved.side=side;
                }
                planned.add(saved);item.equipmentId=saved.equipmentId;
            }
        }
        run.xianzhouUpgrades.clear();run.xianzhouUpgrades.addAll(planned);
        return view;
    }
}
