package emu.lunarcore.game.gridfight;

import java.util.Comparator;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;

/** Terminal earned progression; never applied by query/reconnect or to an already settled legacy run. */
final class GridFightProgression {
    private GridFightProgression() {}

    static void awardClear(GridFightProgress progress, GridFightProgress.Run run, GridFightEngine engine) {
        var data=engine.data();
        if(run.settlementCreditVersion!=0)return;
        var route=data.routes.get(run.routeId);
        if(!run.settled||run.phase!=GridFightEngine.FINISHED||run.hp<=0||run.season!=data.season
                ||data.tutorial(run.divisionId)||run.overlock||route==null||run.node!=route.size()-1
                ||!completedRoute(run,engine))
            throw new IllegalStateException("GridFight clear credit requires a completed current normal route");
        var stage=data.divisionStages.get(run.divisionId);var end=route.getLast();
        var score=data.seasonExpScores.stream().filter(row->number(row,"ScoreRuleID")==number(stage,"ScoreRule")
            &&number(row,"ChapterID")==end.chapter()&&number(row,"SectionID")==end.section()).findFirst().orElseThrow(
                ()->new IllegalStateException("GridFight terminal score row missing"));
        int base=Math.toIntExact(Math.multiplyExact((long)number(score,"Exp"),number(stage,"ExpModify"))/100);
        if(base<0||progress.seasonExp<0)throw new IllegalStateException("Invalid GridFight earned points");
        base=Math.min(base,Math.max(0,GridFightOffering.maximumExp(data)-progress.seasonExp));
        int total=Math.addExact(progress.seasonExp,base);
        var ordered=data.divisions.values().stream().filter(row->number(row,"SeasonID")==data.season&&!data.tutorial(number(row,"ID")))
            .sorted(Comparator.comparingInt((com.google.gson.JsonObject row)->number(row,"DivisionLevel")).thenComparingInt(row->number(row,"Progress"))).toList();
        var ids=ordered.stream().map(row->number(row,"ID")).toList();
        int before=data.availableDivision(progress), start=ids.indexOf(run.divisionId), existing=ids.indexOf(before);
        if(start<0||existing<0)throw new IllegalStateException("Invalid GridFight division progression");
        var hp=data.constantList("GridFight_SettleRankHpConfig");var steps=data.constantList("GridFight_SettleRankDivisionUpConfig");
        if(hp.size()!=steps.size()||hp.isEmpty())throw new IllegalStateException("Invalid GridFight promotion thresholds");
        int advance=0;for(int i=0;i<hp.size();i++)if(run.hp>=hp.get(i))advance=steps.get(i);
        int next=Math.min(ids.size()-1,Math.addExact(start,advance));
        // A required promotion trial cannot be skipped by a high-HP clear of an earlier division.
        for(int i=start+1;i<=next;i++)if(bool(ordered.get(i),"IsPromotion")){next=i;break;}
        next=Math.max(existing,next);
        run.settlementCreditVersion=1;run.settlementExp=base;run.settlementDivisionBefore=before;run.settlementDivisionAfter=ids.get(next);
        progress.seasonExp=total;progress.currentDivisionId=run.settlementDivisionAfter;
        progress.highestClearedDivision=Math.max(progress.highestClearedDivision,run.divisionId);
    }

    /** A truce pays no battle rewards, but its saved, consumed charge counts toward route completion. */
    private static boolean completedRoute(GridFightProgress.Run run,GridFightEngine engine) {
        var route=engine.route(run);
        if(route==null||run.battlesFinished<0||run.skippedCombats==null)return false;
        var nodes=new java.util.HashSet<Integer>();var counts=new java.util.HashMap<Integer,Integer>();
        for(var skip:run.skippedCombats){
            if(skip==null||skip.node<0||skip.node>=run.node||skip.node>=route.size()
                    ||!"CampMonster".equals(route.get(skip.node).type())||!nodes.add(skip.node)
                    ||!run.investments.contains(skip.augmentId))return false;
            var rule=GridFightInvestments.economy(skip.augmentId);
            if(rule==null||!rule.has("kind")||!"SkipCombat".equals(rule.get("kind").getAsString()))return false;
            counts.merge(skip.augmentId,1,Integer::sum);
        }
        for(var entry:counts.entrySet()){
            var receipts=run.investmentStates.stream().filter(s->s.id==entry.getKey()).toList();
            if(receipts.size()!=1)return false;
            int uses=receipts.getFirst().uses;
            int maximum=GridFightInvestments.value(engine,entry.getKey(),GridFightInvestments.economy(entry.getKey()),"uses");
            if(uses<0||uses>maximum||entry.getValue()>maximum-uses)return false;
        }
        long required=route.stream().filter(n->engine.data().nodeType(n)>=1&&engine.data().nodeType(n)<=4).count();
        return (long)run.battlesFinished+nodes.size()==required;
    }
}
