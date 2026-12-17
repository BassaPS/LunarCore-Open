package emu.lunarcore.game.gridfight;

import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightEngine.*;

/** Hiring-book candidates are rolled when earned and consumed by the native role-forge pending action. */
final class GridFightRoleForges {
    private GridFightRoleForges() {}
    static boolean supported(GridFightCatalog c,int item){
        var config=c.forges.get(item);if(config==null||!"Role".equals(config.get("FuncType").getAsString()))return false;
        var params=ints(config,"ParamList");int count=number(config,"EquipNum");
        return params.size()==2&&count>0&&count<=16&&pool(c,item).size()>=count;
    }
    private static List<Integer> pool(GridFightCatalog c,int item){
        var params=ints(c.forges.get(item),"ParamList");if(params.size()!=2)return List.of();
        return c.rolePool.stream().filter(id->number(c.roles.get(id),"Rarity")==params.get(0)&&c.roleStars.containsKey(id*16+params.get(1))).distinct().sorted().toList();
    }
    static RoleForge roll(Run r,GridFightCatalog c,int item,int source){
        if(!supported(c,item))throw new IllegalArgumentException("Unsupported role forge");
        var config=c.forges.get(item);var result=new RoleForge();result.itemId=item;result.source=source;result.star=ints(config,"ParamList").get(1);
        var pool=new ArrayList<>(pool(c,item));for(int i=0;i<number(config,"EquipNum");i++)result.choices.add(pool.remove(GridFightEngine.next(r,pool.size())));
        return result;
    }
    static void begin(Run r,GridFightEngine e){
        if(r==null||r.settled||r.roleForges.isEmpty()||r.phase==ROLE_FORGE||r.phase==SPOTLIGHT||r.phase==IN_BATTLE||r.phase==FINISHED||e.freeBench(r)==0)return;
        // A full bench keeps the earned offer queued; normal sell/move/merge can free a slot first.
        r.roleForgeResumePhase=r.phase;r.phase=ROLE_FORGE;
    }
    static boolean select(Run r,GridFightEngine e,int queue,int index){
        if(r==null||r.settled||r.phase!=ROLE_FORGE||r.queue!=queue||r.roleForges.isEmpty())return false;
        var offer=r.roleForges.getFirst();
        if(index<0||index>=offer.choices.size()||!supported(e.data(),offer.itemId)||!pool(e.data(),offer.itemId).contains(offer.choices.get(index)))return false;
        var before=GridFightInvestments.copy(r);
        if(!e.acquireRole(r,offer.choices.get(index),offer.star))return false;
        r.roleForges.removeFirst();r.phase=r.roleForgeResumePhase;r.roleForgeResumePhase=0;r.queue=Math.addExact(r.queue,1);
        if(offer.source>0)r.investmentEffects.add(new GridFightInvestments.Effect(offer.source,before,GridFightInvestments.copy(r)));
        GridFightInvestments.drain(r,e);begin(r,e);return true;
    }
}
