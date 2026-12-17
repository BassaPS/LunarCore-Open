package emu.lunarcore.game.gridfight;

import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Persisted wall-clock investment deadlines; no worker threads or query-time reward grants. */
final class GridFightInvestmentTimers {
    private GridFightInvestmentTimers() {}
    private static boolean active(Run run){return run!=null&&!run.settled&&run.phase!=GridFightEngine.FINISHED&&run.phase!=GridFightEngine.IN_BATTLE;}
    private static String kind(InvestmentState state){var rule=economy(state.id);return rule==null?"":rule.get("kind").getAsString();}
    static void preparing(Run run,GridFightEngine engine){
        if(!active(run)||!GridFightEngine.preparationEditable(run)||engine.node(run)==null||!"Monster".equals(engine.node(run).type()))return;
        initialize(run,engine);
        for(var state:run.investmentStates)if(run.investments.contains(state.id)&&"AutomaticShop".equals(kind(state))&&state.autoRefreshNode!=run.node){
            var rule=economy(state.id);state.autoRefreshNode=run.node;state.uses=value(engine,state.id,rule,"count");
            state.nextRefreshAtMs=Math.addExact(engine.nowMillis(),Math.multiplyExact(1000L,value(engine,state.id,rule,"seconds")));
        }
    }
    /** Battle entry consumes the remainder of this preparation sequence, not a future reward node. */
    static void battleEntered(Run run){
        for(var state:run.investmentStates)if("AutomaticShop".equals(kind(state))){state.uses=0;state.nextRefreshAtMs=0;}
    }
    private static boolean due(Run run,InvestmentState state,long now) {
        if(state.claimed||state.expiresAtMs<=0||now<state.expiresAtMs||!run.investments.contains(state.id))return false;
        var rule=economy(state.id);
        return rule!=null&&"TimedRefresh".equals(rule.get("kind").getAsString());
    }
    static boolean due(Run run,long now) {
        // A battle owns this same run instance. Reconcile after battle, never replace it mid-combat on save failure.
        return active(run)&&next(run,now)!=null;
    }
    private static long time(Run run,InvestmentState state,long now){
        long gold=GridFightOwlbert.deadline(run,state);if(gold<=now)return gold;
        if(due(run,state,now))return state.expiresAtMs;
        if(GridFightEngine.preparationEditable(run)&&run.investments.contains(state.id)&&"AutomaticShop".equals(kind(state))
                &&state.autoRefreshNode==run.node&&state.uses>0&&state.nextRefreshAtMs>0&&state.nextRefreshAtMs<=now)return state.nextRefreshAtMs;
        return Long.MAX_VALUE;
    }
    private static InvestmentState next(Run run,long now){
        InvestmentState chosen=null;long earliest=Long.MAX_VALUE;
        for(var state:run.investmentStates){long deadline=time(run,state,now);if(deadline<earliest||deadline==earliest&&chosen!=null&&state.id<chosen.id){chosen=state;earliest=deadline;}}
        return chosen;
    }
    /** Bounded chronological catch-up keeps combined timed effects independent of server tick frequency. */
    static boolean process(Run run,GridFightEngine engine,long now){
        if(!active(run))return false;boolean changed=false;int processed=0;
        for(var state=next(run,now);state!=null;state=next(run,now)){
            if(++processed>128)throw new IllegalStateException("GridFight timer work bound exceeded");
            if("TimedRefresh".equals(kind(state)))expire(run,state);
            else if("Owlbert".equals(kind(state))){
                long limit=now;
                // Preserve chronological ordering with other timers, including equal-deadline ID ordering.
                for(var other:run.investmentStates)if(other!=state){long deadline=time(run,other,now);
                    if(deadline!=Long.MAX_VALUE)limit=Math.min(limit,deadline-(other.id<state.id?1:0));
                }
                if(!GridFightOwlbert.accrue(run,engine,state,limit))throw new IllegalStateException("Owlbert timer did not advance");
            }else{
                var rule=economy(state.id);int count=value(engine,state.id,rule,"count");
                if(state.uses>count||count>32||engine.node(run)==null||!"Monster".equals(engine.node(run).type()))throw new IllegalStateException("Invalid saved automatic shop sequence");
                var before=copy(run);engine.refresh(run);run.shopLocked=false;state.uses--;
                state.nextRefreshAtMs=state.uses==0?0:Math.addExact(state.nextRefreshAtMs,Math.multiplyExact(1000L,value(engine,state.id,rule,"seconds")));
                run.investmentEffects.add(new Effect(state.id,before,copy(run)));
                // Automatic refreshes do not consume manual procurement counters or free-refresh credits.
                // The shop has still refreshed: ordinary resulting-shop bonuses apply, paid-only XP does not.
                GridFightInvestmentHooks.refreshed(run,engine,0);
            }
            changed=true;
        }
        return changed;
    }
    static boolean expire(Run run,long now) {
        if(!active(run))return false;boolean changed=false;
        for(var state:run.investmentStates)if(due(run,state,now)){
            expire(run,state);changed=true;
        }
        return changed;
    }
    private static void expire(Run run,InvestmentState state){
        var before=copy(run);
        // The primary description explicitly removes ALL free refreshes, including later grants.
        run.freeShopRefreshes=0;state.claimed=true;
        run.investmentEffects.add(new Effect(state.id,before,copy(run)));
    }
}
