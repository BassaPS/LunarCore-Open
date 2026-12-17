package emu.lunarcore.game.gridfight;

import com.google.gson.JsonObject;
import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** The same fixed-point investment properties feed board updates, reconnects and battle entry. */
final class GridFightInvestmentProperties {
    private GridFightInvestmentProperties() {}
    private static final Set<String> COUNTABLE = Set.of("Basic","Craftable","Emblem","Crown","Artifacts","Radiant","Support","Other");
    private static double parameter(GridFightCatalog c,int id,int index){return c.augments.get(id).getAsJsonArray("EffectParamList").get(index).getAsJsonObject().get("Value").getAsDouble();}
    static Map<Integer,Integer> values(Run run,Role role,GridFightCatalog c){
        var result=new TreeMap<Integer,Integer>();
        if(role.permanentPropertyBonuses!=null)result.putAll(role.permanentPropertyBonuses);
        GridFightTrailblaze.properties(run,c,result);
        for(int id:run.investments.stream().sorted().toList()){
            var rule=GridFightInvestments.properties(id);if(rule==null)continue;
            String kind=rule.get("kind").getAsString();int multiplier=1,parameterOffset=0;
            switch(kind){
                case "All"->{}
                case "ActiveTraits"->multiplier=GridFightTraits.activeCount(run,c,rule.get("ordinaryOnly").getAsBoolean());
                case "NoOrdinaryTrait"->{if(GridFightTraits.activations(run,c).stream().anyMatch(t->t.layer()>0&&Set.of("Origin","Class").contains(c.traits.get(t.id()).get("TraitType").getAsString())&&t.members().stream().anyMatch(member->member.id==role.id)))continue;}
                case "Leader"->{if(role.position!=1)continue;}
                case "Nodes"->{}
                case "DistinctEquipment"->{
                    var equipped=new HashSet<Integer>();
                    for(var owner:run.roles)for(int unique:owner.equipmentIds){var item=GridFightEquipment.item(run,unique);if(item!=null&&COUNTABLE.contains(c.equipment.get(item.equipmentId).get("EquipCategory").getAsString()))equipped.add(item.equipmentId);}
                    multiplier=equipped.size();
                }
                case "StarTwos"->multiplier=(int)run.roles.stream().filter(r->r.position>=1&&r.position<=13&&r.star==2).count();
                case "OneCostStars"->multiplier=run.roles.stream().filter(r->r.position>=1&&r.position<=13&&number(c.roles.get(r.roleId),"Rarity")==1).mapToInt(r->r.star==3?(int)parameter(c,id,2):1).sum();
                case "Triple"->{multiplier=(role.star==3?1:0)+(number(c.roles.get(role.roleId),"Rarity")==3?1:0)+(role.equipmentIds.size()==3?1:0);}
                case "BackStars"->multiplier=run.roles.stream().filter(r->r.position>=5&&r.position<=13).mapToInt(r->r.star).sum();
                case "BackCount"->{long count=run.roles.stream().filter(r->r.position>=5&&r.position<=13).count();if(count<3)continue;parameterOffset=count>=5?1:0;}
                case "Equipment"->multiplier=(int)role.equipmentIds.stream().map(unique->GridFightEquipment.item(run,unique)).filter(Objects::nonNull).filter(item->item.equipmentId==rule.get("item").getAsInt()).count();
                default->throw new IllegalStateException("Unknown investment property rule "+kind);
            }
            if(multiplier==0)continue;
            int nodes=run.investmentStates.stream().filter(s->s.id==id).mapToInt(s->s.nodes).findFirst().orElse(0);
            for(var value:rule.getAsJsonArray("values")){
                var property=value.getAsJsonObject();double amount=property.has("zeroBase")&&property.get("zeroBase").getAsBoolean()?0:parameter(c,id,property.get("param").getAsInt()+parameterOffset);
                if("Nodes".equals(kind))amount+=nodes*parameter(c,id,property.get("perNode").getAsInt());
                long fixed=Math.round(amount*1000.0*multiplier);if(fixed<0||fixed>Integer.MAX_VALUE)throw new IllegalArgumentException("Invalid investment property range");
                if(fixed!=0)result.merge(property.get("id").getAsInt(),(int)fixed,Math::addExact);
            }
        }
        return result;
    }

    /** Current equipment tag 24 covers both diamonds and their seasonal crafted equipment. */
    static void growEquipped(Run run,GridFightEngine engine,int id,JsonObject rule){
        var c=engine.data();
        double amount=c.augments.get(id).getAsJsonArray("EffectParamList").get(rule.get("growthParam").getAsInt()).getAsJsonObject().get("Value").getAsDouble();
        long fixed=Math.round(amount*1000.0);
        if(!Double.isFinite(amount)||fixed<=0||fixed>Integer.MAX_VALUE)throw new IllegalArgumentException("Invalid permanent property growth");
        int tag=rule.get("tag").getAsInt(),property=rule.get("property").getAsInt();
        var equipment=new HashMap<Integer,Equipment>();for(var item:run.equipment)equipment.put(item.id,item);
        var before=GridFightInvestments.copy(run);boolean changed=false;
        for(var role:run.roles){
            int count=0;
            for(int unique:new HashSet<>(role.equipmentIds)){
                var item=equipment.get(unique);var row=item==null?null:c.equipment.get(item.equipmentId);
                if(row!=null&&c.seasonEquipmentIds.contains(item.equipmentId)&&ints(row,"EquipmentTagList").contains(tag))count++;
            }
            if(count==0)continue;
            if(role.permanentPropertyBonuses==null)role.permanentPropertyBonuses=new TreeMap<>();
            role.permanentPropertyBonuses.merge(property,Math.multiplyExact((int)fixed,count),Math::addExact);changed=true;
        }
        if(changed)run.investmentEffects.add(new GridFightInvestments.Effect(id,before,GridFightInvestments.copy(run)));
    }
    /** M7H merge policy: combine the earned bonuses of all consumed copies. */
    static void inherit(Role keep,Role lost){
        if(lost.permanentPropertyBonuses==null||lost.permanentPropertyBonuses.isEmpty())return;
        if(keep.permanentPropertyBonuses==null)keep.permanentPropertyBonuses=new TreeMap<>();
        for(var entry:lost.permanentPropertyBonuses.entrySet())keep.permanentPropertyBonuses.merge(entry.getKey(),entry.getValue(),Math::addExact);
    }
}
