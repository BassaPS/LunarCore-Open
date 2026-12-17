package emu.lunarcore.game.gridfight;

import com.google.gson.JsonObject;
import java.util.List;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Pinned M7H Owlbert policy; quantities and timing are compatibility values, not recovered official scripts. */
final class GridFightOwlbert {
    private GridFightOwlbert() {}
    private static boolean owns(Run r,int id,JsonObject rule){return r.permanentNpcs.stream().anyMatch(n->n.augmentId==id&&n.npcId==rule.get("npc").getAsInt());}
    static boolean supported(Run r,GridFightEngine e,int id,JsonObject rule){
        return GridFightNpcs.supported(r,e,id,rule)
            &&(!rule.has("emblemCopies")||value(e,id,rule,"emblemCopies")>0&&value(e,id,rule,"emblemCopies")<=9&&!GridFightNpcs.emblems(e.data()).isEmpty())
            &&(!rule.has("intervalMs")||value(e,id,rule,"intervalMs")>=500&&value(e,id,rule,"goldPerNode")>0&&value(e,id,rule,"goldPerNode")<=200);
    }
    static void start(Run r,GridFightEngine e,int id,JsonObject rule){
        GridFightNpcs.start(r,e,id,rule);schedule(r,e,id,rule);
        if(rule.has("emblemCopies")){
            var pool=GridFightNpcs.emblems(e.data());int item=pool.get(GridFightEngine.next(r,pool.size()));
            // M7H draws one emblem, then gives nine copies; these are separate freely usable bag items.
            var receipt=new InvestmentGrant();receipt.augmentId=id;var drop=new InvestmentDrop();
            drop.type=5;drop.itemId=item;drop.num=value(e,id,rule,"emblemCopies");receipt.drops.add(drop);r.pendingInvestmentGrants.add(receipt);
        }
    }
    static void schedule(Run r,GridFightEngine e,int id,JsonObject rule){
        if(!rule.has("intervalMs")||!owns(r,id,rule))return;
        var s=state(r,id);if(s.owlGoldNode==r.node)return;
        s.owlGoldNode=r.node;s.owlGoldPaid=0;s.owlNextGoldAtMs=Math.addExact(e.nowMillis(),value(e,id,rule,"intervalMs"));
    }
    static long deadline(Run r,InvestmentState s){
        var rule=economy(s.id);
        if(rule==null||!"Owlbert".equals(rule.get("kind").getAsString())||!rule.has("intervalMs")||!r.investments.contains(s.id)
                ||s.owlGoldNode!=r.node||s.owlNextGoldAtMs<=0||s.owlGoldPaid>=rule.get("goldPerNode").getAsInt()||!owns(r,s.id,rule))return Long.MAX_VALUE;
        return s.owlNextGoldAtMs;
    }
    /** Coalesce elapsed half-second drops into one saved grant, without per-coin copies or worker threads. */
    static boolean accrue(Run r,GridFightEngine e,InvestmentState s,long now){
        long due=deadline(r,s);if(due==Long.MAX_VALUE||now<due)return false;
        var rule=economy(s.id);int interval=value(e,s.id,rule,"intervalMs"),cap=value(e,s.id,rule,"goldPerNode");
        if(s.owlGoldPaid<0||s.owlGoldPaid>cap||interval<500||cap>200)throw new IllegalStateException("Invalid saved Owlbert clock");
        int amount=(int)Math.min((now-due)/interval+1,cap-s.owlGoldPaid);
        s.owlGoldPaid=Math.addExact(s.owlGoldPaid,amount);
        s.owlNextGoldAtMs=s.owlGoldPaid==cap?0:Math.addExact(due,Math.multiplyExact((long)amount,interval));
        numericGrant(r,e,s.id,1,amount);return true;
    }
    /** Combat owns the run object. Reconcile inside settlement/advance, never replace it from a player tick. */
    static void reconcile(Run r,GridFightEngine e){
        if(r.settled||r.phase==GridFightEngine.FINISHED)return;
        for(var s:List.copyOf(r.investmentStates))accrue(r,e,s,e.nowMillis());
    }
}
