package emu.lunarcore.game.gridfight;

import java.util.*;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.GridFightBattleResultStatistics;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Uses the accepted battle callback only; absent/invalid statistics never imply zero damage. */
final class GridFightInvestmentBattle {
    private GridFightInvestmentBattle() {}
    /** Export only server-owned receipts, never arbitrary keys from an untrusted battle report. */
    static Map<String,Integer> flagValues(Run r){
        var values=new TreeMap<String,Integer>();
        for(int id:r.investments){var rule=economy(id);if(rule==null||!"BattleFlagGold".equals(rule.get("kind").getAsString()))continue;
            var receipt=r.investmentStates.stream().filter(s->s.id==id&&s.battleFlagVersion==1).findFirst().orElse(null);
            if(receipt!=null)values.put(rule.get("key").getAsString(),receipt.claimed?1:0);
        }return values;
    }
    /** Primary battle ability sets its flag to exactly 1; missing, duplicated or out-of-range reports do not pay. */
    static void flagRewards(Run r,GridFightEngine e,GridFightBattleResultStatistics stats){
        if(stats==null)return;
        for(int id:List.copyOf(r.investments)){
            var rule=economy(id);if(rule==null||!"BattleFlagGold".equals(rule.get("kind").getAsString()))continue;
            var receipt=r.investmentStates.stream().filter(s->s.id==id&&s.battleFlagVersion==1).findFirst().orElse(null);
            if(receipt==null||receipt.claimed)continue;
            String key=rule.get("key").getAsString();int matches=0,value=0;
            for(var entry:stats.getPOCKGKDFLKK())if(key.equals(entry.getKey())){matches++;value=entry.getValue();}
            if(matches!=1||value!=1)continue;
            receipt.claimed=true;numericGrant(r,e,id,1,value(e,id,rule,"gold"));
        }
    }
    static void entered(Run r){
        GridFightInvestmentTimers.battleEntered(r);
        if(r.investments.stream().noneMatch(id->{var rule=economy(id);return rule!=null&&"EmploymentLock".equals(rule.get("kind").getAsString());}))return;
        for(var role:r.roles)if(role.position>=1&&role.position<=13)role.employmentLocked=true;
    }
    static void rewards(Run r,GridFightEngine e,GridFightBattleResultStatistics stats){
        var active=r.roles.stream().filter(x->x.position>=1&&x.position<=13).toList();
        var ids=new HashSet<Integer>();for(var role:active)ids.add(role.roleId);
        var totals=new HashMap<Integer,Double>();
        for(var row:stats.getRoleStatistics()){
            // Proto3 may omit a scalar zero. The role statistics row, not scalar presence,
            // is the evidence that this actor was included in the damage aggregation.
            if(!ids.contains(row.getRoleId())||!Double.isFinite(row.getDamage())||row.getDamage()<0||!Double.isFinite(row.getSecondaryDamage())||row.getSecondaryDamage()<0)return;
            double total=row.getDamage()+row.getSecondaryDamage();if(!Double.isFinite(total))return;
            if(!Double.isFinite(totals.merge(row.getRoleId(),total,Double::sum)))return;
        }
        int zero=(int)active.stream().filter(x->totals.containsKey(x.roleId)&&totals.get(x.roleId)==0.0).count();
        if(zero<2)return;
        for(int id:r.investments){var rule=economy(id);if(rule!=null&&"ZeroDamageXp".equals(rule.get("kind").getAsString()))
            numericGrant(r,e,id,2,Math.multiplyExact(zero/2,value(e,id,rule,"xp")));
        }
    }
    /** Native MGMJOPHJCNL field 11: countdown action value, rounded by the client.
     * Called only for a completed battle, after HP penalty and before interest/node advance.
     * Missing, fractional or non-finite values cannot manufacture rewards. */
    static void countdownRewards(Run r,GridFightEngine e,GridFightBattleResultStatistics stats){
        if(stats==null||!stats.hasNDKJJIFIFNJ())return;
        double remaining=stats.getNDKJJIFIFNJ();
        if(!Double.isFinite(remaining)||remaining<=0||remaining!=Math.rint(remaining))return;
        for(int id:r.investments){
            var rule=economy(id);if(rule==null)continue;
            String kind=rule.get("kind").getAsString();
            int type=switch(kind){case "ActionValueGold"->1;case "ActionValueHeal"->8;default->0;};
            if(type==0)continue;
            int interval=value(e,id,rule,"interval"),cap=value(e,id,rule,"cap");
            if(interval<=0||cap<=0)continue;
            int amount=(int)Math.min(cap,Math.floor(remaining/interval));
            numericGrant(r,e,id,type,amount);
        }
    }
}
