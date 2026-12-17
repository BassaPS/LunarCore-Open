package emu.lunarcore.game.gridfight;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.*;
import emu.lunarcore.server.packet.BasePacket;
import us.hebi.quickbuf.ProtoMessage;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightEngine.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Current native 4.7.52 board projection. Does not manufacture earned completion or rewards. */
public final class GridFightPackets {
    private GridFightPackets() {}
    public static void send(Player player,int opcode,ProtoMessage<?> body) { var p=new BasePacket(opcode);p.setData(body);player.sendPacket(p); }

    public static GridFightGetDataScRsp data(GridFightProgress progress,GridFightEngine engine) {
        var c=engine.data();var rsp=GridFightGetDataScRsp.newInstance();var system=rsp.getMutableSystemInfo();
        var permanent=system.getMutablePermanentInfo();permanent.getMutableTalent();
        for(int id:progress.permanentTalents)permanent.getMutableTalent().addTalentIdList(id);
        for(var saved:progress.tutorialProgress) {
            var entry=permanent.getMutableFBJMBJKMAJA().next().setKey(saved.division);
            entry.getMutableValue().setEABKMELHIML(saved.division).setGDAKCOICIDA(saved.progressId).setMPJPLKKJNGE(saved.lastAcknowledgedTask);
        }
        var stat=system.getMutableStaticInfo().setSeason(c.season).setSubSeason(c.subSeason)
            .setDivisionId(c.availableDivision(progress));
        stat.setTutorialCompletion(progress.tutorialProgress.stream().mapToInt(t->t.progressId).max().orElse(0));
        stat.getMutableSeasonTalent();for(int id:progress.seasonTalents)stat.getMutableSeasonTalent().addTalentIdList(id);
        // Native tag3 is consumed weekly bonus XP, not earned offering XP. No bonus has been claimed here.
        stat.getMutableExp();
        var handbook=stat.getMutableHandbook();handbook.getMutableMonsterInfo();handbook.getMutableRoleInfo();
        handbook.getMutableAugmentInfo();handbook.getMutablePortalInfo();handbook.getMutableEquipInfo();
        // Handbook seen/unlocked arrays remain empty until their own real observation/unlock flow is implemented.
        if(progress.run!=null&&!progress.run.settled)rsp.setCurrentInfo(current(progress.run,engine,progress.appliedReferenceSecond));
        return rsp;
    }

    public static GridFightCurrentInfo current(Run r,GridFightEngine engine) {
        return current(r,engine,"");
    }
    public static GridFightCurrentInfo current(Run r,GridFightEngine engine,String appliedShareCode) {
        var c=engine.data();var result=GridFightCurrentInfo.newInstance().setDivisionId(r.divisionId).setSeason(r.season)
            .setUniqueId(r.id).setIsOverlock(r.overlock).setMPJPLKKJNGE(r.tutorialTask);
        for(int id:c.initialEquipmentIds)result.getMutableContextData().addInitialEquipmentIdList(id);var game=result.getMutableGameData();
        var empty=game.getMutableGameItemList().next().setUniqueId(4);empty.getMutableDescriptor().setCategoryValue(105).addParameterList(10101);empty.getMutableEmptyInfo();
        var curve=game.getMutableGameItemList().next().setUniqueId(8);curve.getMutableDescriptor().setCategoryValue(105).addParameterList(10601);
        for(var level:c.levels.entrySet())curve.getMutablePlayerLevelProgression().getMutableLevelUpExpByLevel().next().setKey(level.getKey()).setValue(number(level.getValue(),"LevelUpExp"));
        var history=game.getMutableGameItemList().next().setUniqueId(9);history.getMutableDescriptor().setCategoryValue(5).addParameterList(0);history.getMutableRoleHistoryInfo();
        var single=game.getMutableGameItemList().next().setUniqueId(19);single.getMutableDescriptor().setCategoryValue(111).addParameterList(8009);single.getMutableSingleValueInfo();
        var trailModifier=GridFightTrailblaze.modifier(r);if(trailModifier!=null)game.addGameItemList(trailModifier);
        if(engine.pending(r))result.setPendingAction(pending(r,engine));
        var basic=result.getMutableGameInfoList().next().getMutableBasicInfo().setGold(r.gold).setLineupHp(r.hp).setMaxLineupHp(r.maxHp)
            .setPlayerLevel(r.level).setLevelExp(r.exp).setMaxAvatarCount(engine.benchCapacity(r))
            .setBuyExpCost(GridFightInvestments.expCost(r,engine)).setMaxInterestGold(GridFightInvestments.interestCap(r,engine))
            .setOffFieldMaxCount(engine.offFieldCapacity(r)).setMaxActiveRoleCount(engine.capacity(r)).setMaxPlayerLevel(c.maxLevel()).setKeepWinCount(r.wins);
        basic.addModuleIdList(c.moduleId);basic.getMutableCurrentTaskInfo();
        // Primary GridFightPlayer.SetData consumes field92 as AppliedGameRefShareCode; first8552 string remains opaque.
        if(appliedShareCode!=null&&!appliedShareCode.isEmpty())basic.setGBGOBPOOPGO(appliedShareCode);
        basic.setLockInfo(lock(r,engine));
        var team=result.getMutableGameInfoList().next().getMutableTeamInfo();for(var role:r.roles)team.addGridGameRoleList(role(r,role));for(var forge:r.forges)team.addForgeItemList(forge(forge));for(var npc:GridFightNpcs.all(r))team.addGridGameNpcList(GridFightCameo.npc(npc,true));
        var items=result.getMutableGameInfoList().next().getMutableItemsInfo();
        for(var item:r.equipment)items.addGridFightEquipmentList(equipment(r,item));
        for(var item:r.consumables)items.addGridFightConsumableList(consumable(item));
        var shop=result.getMutableGameInfoList().next().getMutableShopInfo().setRefreshCost(engine.shopRefreshCost(r)).setLocked(r.shopLocked);
        for(int id:c.rolePool)shop.addRolePoolList(id);for(var g:r.shop)shop.addGoodsList(goods(g));shop.setRarityWeightInfo(weights(r,c));
        var orbs=result.getMutableGameInfoList().next().getMutableOrbInfo();
        for(var orb:r.orbs)orbs.getMutableGridGameOrbList().next().setUniqueId(orb.id).setOrbItemId(orb.itemId);
        result.getMutableGameInfoList().next().setLevelInfo(level(r,engine));
        var augments=result.getMutableGameInfoList().next().getMutableAugmentInfo();for(int id:r.investments)augments.addSyncAugmentInfo(GridGameAugmentInfo.newInstance().setAugmentId(id).setIsActive(true));
        result.getMutableGameInfoList().next().setTraitInfo(traits(r,c));
        result.getMutableGameInfoList().next();
        var context=result.getMutableGameInfoList().next().getMutableContextValueInfo().setContextValueVersion(c.defaultContextTemplateId);
        for(var entry:GridFightInvestmentBattle.flagValues(r).entrySet())context.getMutableContextValueMap().next().setKey(entry.getKey()).setValue(entry.getValue());
        result.getMutableGameInfoList().next().getMutablePrayQuestInfo();
        if(r.spotLightPolicyVersion==1)result.getMutableGameInfoList().next().setLEGMAJLHBLA(GridFightSpotLights.state(r));
        if(r.petPalId!=0)result.getMutableGameInfoList().next().getMutableOGKMAKNOPOD().getMutableBBEEGMDAMIB().next()
            .setNDAHDHKGNBG(r.petPalId).setOKGGFNJJLNG(r.petPalEffectId).setMOCLKEPPIGA(true);
        return result;
    }

    public static GridFightPendingAction pending(Run r,GridFightEngine engine) {
        var p=GridFightPendingAction.newInstance().setQueuePosition(r.queue);
        switch(r.phase){
            case SPOTLIGHT -> p.setEEKMIAMGHFL(GridFightSpotLights.pending(r));
            case PORTAL -> {var a=p.getMutablePortalAction().setFreeRerollCount(1).setRerollCount(r.portalRerolls);for(int id:r.portalOffers)a.addPortalIdList(id);}
            case ROUND -> p.getMutableRoundBeginAction();
            case RETURN -> p.getMutableReturnPreparationAction();
            case ROLE_FORGE -> {
                if(r.roleForges.isEmpty())throw new IllegalStateException("Missing saved role forge");
                var offer=r.roleForges.getFirst();var a=p.getMutableHHNHGJMOGDD().setLCLPEJHEAID(offer.itemId);
                for(int id:offer.choices)a.getMutableCKJAKKNOHEK().next().setRoleId(id).setLPFGIGJDLFM(offer.star);
            }
            case INVESTMENT -> {var a=p.getMutableInvestmentAction();for(int i=0;i<r.choiceOffers.size();i++)a.getMutablePendingInvestmentList().next().setAugmentId(r.choiceOffers.get(i)).setFreeRerollCount(r.investmentMaxRerolls).setRerollCount(i<r.investmentRerolls.size()?r.investmentRerolls.get(i):0);}
            case RECOMMEND -> {if(r.recommendedEquipmentIds.isEmpty())throw new IllegalStateException("Missing saved equipment recommendation");var a=p.getMutableRecommendEquipmentAction();for(int id:r.recommendedEquipmentIds)a.addEquipmentIdList(id);}
            case ENCOUNTER -> {
                if(!GridFightEncounters.valid(r,engine))throw new IllegalStateException("Invalid saved encounter choices");
                p.getMutableEliteBranchAction().setFreeRerollCount(1).setRerollCount(r.encounter.rerolls);
            }
            case SUPPLY -> {
                // Legacy aliases are reversed: current native12 is SelectCount, native1 is MaxRefreshTimes.
                var a=p.getMutableSupplyAction().setFreeRerollCount(1).setSelectCount(0);
                for(int i=0;i<r.choiceOffers.size();i++){int id=r.choiceOffers.get(i);var role=a.getMutableSupplyRoleInfoList().next().setRoleId(id);role.getMutableOPPFPECOBEF().setDropTypeValue(4).setItemId(id).setNum(1).getMutableParam().setRoleStar(1);int equip=r.choiceEquipmentIds.get(i);role.addGridFightItemList(equip);role.getMutableDHLBEFLOOPM().next().setDropTypeValue(5).setItemId(equip).setNum(1);}
            }
            default -> throw new IllegalStateException("No GridFight pending phase: "+r.phase);
        }return p;
    }
    public static GridFightLockInfo lock(Run r,GridFightEngine engine){var lock=GridFightLockInfo.newInstance();if(engine.pending(r)&&r.phase!=SPOTLIGHT)lock.setLockTypeValue(6).setLockReasonValue(3);if(r.phase==IN_BATTLE)lock.setLockTypeValue(6).setLockReasonValue(1);return lock;}
    public static GridGameRoleInfo role(Role r){var p=GridGameRoleInfo.newInstance().setId(r.roleId).setUniqueId(r.id).setRoleStar(r.star).setPos(r.position);for(int id:r.equipmentIds)p.addEquippedEquipmentUniqueIdList(id);return p;}
    public static GridGameRoleInfo role(Run run,Role r){var encoded=role(r);for(var entry:GridFightInvestmentProperties.values(run,r,GridFightCatalog.get()).entrySet())encoded.getMutableConvertPropertyToFixpoint().next().setKey(entry.getKey()).setValue(entry.getValue());return encoded;}
    static GridFightEquipmentInfo equipment(Run r,Equipment item){var result=GridFightEquipmentInfo.newInstance().setUniqueId(item.id).setGridFightEquipmentId(item.equipmentId);if(item.source!=0)result.setSource(item.source).setIODIJBEHEGF(GridFightDice.restricted(r,item));return result;}
    public static GridFightConsumableInfo consumable(Consumable r){return GridFightConsumableInfo.newInstance().setGroupId(r.id).setItemId(r.itemId).setNum(r.count);}
    public static GridGameForgeItemInfo forge(Forge r){var p=GridGameForgeItemInfo.newInstance().setUniqueId(r.id).setForgeItemId(r.itemId).setPos(r.position);for(int id:r.choices)p.getMutableForgeGoodsList().next().getMutableEquipmentGoodsInfo().setGridFightEquipmentId(id);return p;}
    private static GridFightShopGoodsInfo goods(Goods g){var p=GridFightShopGoodsInfo.newInstance().setPrice(g.price).setSoldOut(g.sold);p.getMutableRoleGoodsInfo().setRoleId(g.roleId).setRoleStar(g.star);return p;}
    private static GridFightRarityWeightInfo weights(Run r,GridFightCatalog c){var w=GridFightRarityWeightInfo.newInstance();for(int i=1;i<=5;i++)w.getMutableEntryList().next().setRarity(i).setWeight(number(c.levels.get(r.level),"Rarity"+i+"Weight"));return w;}
    public static GridFightLevelInfo level(Run r,GridFightEngine e){
        boolean hasForecast=GridFightBattlePlans.validForecast(r,e);
        if(!hasForecast&&!e.data().tutorial(r.divisionId))throw new IllegalStateException("Invalid GridFight saved forecast");
        var node=e.node(r);var p=GridFightLevelInfo.newInstance().setRouteId(r.routeId).setChapterId(node==null?0:node.chapter()).setSectionId(node==null?0:node.section());
        p.getMutableSectionProgressInfo();p.getMutableBossInfo();p.getMutableBattleStatisticsInfo().getMutableDamageStatistics();p.setLayerInfo(layer(r,e));
        if(hasForecast){
            for(int id:r.campIds)p.getMutableCampInfoList().next().setCampId(id);
            for(var forecast:r.bossForecasts)p.getMutableBossInfo().getMutableMonsterList().next().setMonsterId(forecast.monsterId).setRoleStar(forecast.star);
            int effective=GridFightEncounters.difficulty(r,e,null);var difficulty=p.getMutableANJBLBEOJND().setPIJBPDPEODG(effective);
            difficulty.getMutablePIFNOKAMBLL().next().setKey(1).setValue(effective);
        }
        if(r.portal!=0)p.getMutableGridFightPortalBuffList().next().setPortalBuffId(r.portal);
        for(var n:e.route(r)){
            var route=p.getMutableOOMMIIKPHBC().next().setDCAHJELNJNP(n.chapter()).setSectionId(n.section());
            var param=route.getMutableParam().setStageId(n.stageId()).setIFIIOIIKJHO(n.penalty()).setPFEMDGNFHNH(n.augment()).setPICMDONCKCO(n.basicGold()).setNodeType(e.data().nodeType(n));
            for(int v:n.parameters())param.addParamList(v);
            param.setHPNNLMBHOPF(GridFightSpotLights.nodePending(r,e,n));
        }return p;
    }
    /** The same persisted choices/waves/rewards feed both the preview and the eventual battle. */
    public static GridFightLayerInfo layer(Run r,GridFightEngine e){
        var result=GridFightLayerInfo.newInstance();var data=result.getMutableData();var node=e.node(r);
        if(node==null||"Supply".equals(node.type()))return result;
        if(!"EliteBranch".equals(node.type())){
            if(r.battlePlanNode!=r.node||r.battleCampId==0||r.battleWaves.isEmpty())throw new IllegalStateException("Missing saved GridFight preview plan");
            data.setFightCampId(r.battleCampId).setSelectedEliteBranchId(1);var info=data.getMutableEncounterList().next().setPenaltyRuleId(node.penalty());
            for(var wave:r.battleWaves){var encoded=info.getMutableMonsterWaveList().next().setWaveId(wave.id);for(var monster:wave.monsters)encoded.getMutableMonsterList().next().setMonsterId(monster.id).setRoleStar(monster.star);}return result;
        }
        if(r.encounter==null||r.encounter.node!=r.node)throw new IllegalStateException("Missing saved encounter preview");
        if(!GridFightEncounters.valid(r,e))throw new IllegalStateException("Invalid saved encounter layer");
        var selected=GridFightEncounters.selected(r);data.setFightCampId(selected==null?r.encounter.options.getFirst().campId:selected.campId).setSelectedEliteBranchId(r.encounter.selectedId);
        for(var option:r.encounter.options){
            var info=data.getMutableEncounterList().next().setEncounterId(option.encounterId).setPenaltyRuleId(option.penaltyRuleId).setEnemyDifficultyAdd(GridFightEncounters.difficulty(r,e,option)-GridFightEncounters.difficulty(r,e,null));
            for(var reward:GridFightEncounters.rewards(r,e,option))info.getMutableDropInfo().getMutableDropList().next().setDropTypeValue(reward.type).setItemId(reward.itemId).setNum(reward.num);
            for(var wave:option.waves){var encoded=info.getMutableMonsterWaveList().next().setWaveId(wave.id);for(var monster:wave.monsters)encoded.getMutableMonsterList().next().setMonsterId(monster.id).setRoleStar(monster.star);}
        }return result;
    }
    public static GridFightGameTraitInfo traits(Run r,GridFightCatalog c){
        var p=GridFightGameTraitInfo.newInstance();
        for(var activation:GridFightTraits.activations(r,c)){
            var t=p.getMutableGridFightTraitInfo().next().setTraitId(activation.id()).setLayer(activation.layer());
            for(var role:activation.members())t.addMemberRoleUniqueIdList(role.id);
            if(activation.id()==GridFightTrailblaze.TRAIT&&r.trailblaze.version==1&&r.trailblaze.activated)t.addTraitEffectList(GridFightTrailblaze.info(r,c));
        }return p;
    }
    public static GridFightDamageSttInfo damage(Run r,GridFightCatalog c,GridFightBattleResultStatistics actual){
        var result=GridFightDamageSttInfo.newInstance();var roles=new HashMap<Integer,Double>();
        for(var row:actual.getRoleStatistics())if(Double.isFinite(row.getDamage())&&row.getDamage()>=0&&c.roles.containsKey(row.getRoleId()))roles.merge(row.getRoleId(),row.getDamage(),Double::sum);
        for(var entry:roles.entrySet()){var role=r.roles.stream().filter(x->x.roleId==entry.getKey()&&x.position>=1&&x.position<=13).min(java.util.Comparator.comparingInt(x->x.position)).orElse(null);if(role==null||!Double.isFinite(entry.getValue()))continue;var row=result.getMutableRoleStatistics().next().setRoleId(role.roleId).setRoleStar(role.star).setTotalDamage(entry.getValue()).setIsBackPosition(role.position>=5);for(int id:role.equipmentIds){var item=GridFightEquipment.item(r,id);if(item!=null)row.addGridFightEquipmentList(item.equipmentId);}}
        var traitLayers=new HashMap<Integer,Integer>();for(var trait:traits(r,c).getGridFightTraitInfo())traitLayers.put(trait.getTraitId(),trait.getLayer());for(var row:actual.getTraitStatistics())if(c.traits.containsKey(row.getTraitId())&&Double.isFinite(row.getDamage())&&row.getDamage()>=0)result.getMutableTraitStatistics().next().setTraitId(row.getTraitId()).setLayer(traitLayers.getOrDefault(row.getTraitId(),0)).setDamage(row.getDamage());
        for(var row:actual.getAugmentStatistics())if(r.investments.contains(row.getAugmentId())&&Double.isFinite(row.getDamage())&&row.getDamage()>=0)result.getMutableAugmentStatistics().next().setAugmentId(row.getAugmentId()).setDamage(row.getDamage());return result;
    }
    public static GridFightDamageSttInfo savedDamage(Run r){try{return r.lastBattleDamage==null||r.lastBattleDamage.length==0?GridFightDamageSttInfo.newInstance():GridFightDamageSttInfo.parseFrom(r.lastBattleDamage);}catch(java.io.IOException invalid){throw new IllegalStateException("Invalid saved GridFight native damage snapshot",invalid);}}

    /** Emit state deltas in reference order: removals, acquisitions/updates, economy, route, finish, next pending, lock. */
    public static GridFightSyncUpdateResultScNotify sync(Run r,GridFightEngine e,Map<Integer,byte[]> before,int finishedQueue){
        return sync(r,e,before,finishedQueue,true);
    }
    public static GridFightSyncUpdateResultScNotify sync(Run r,GridFightEngine e,Map<Integer,byte[]> before,int finishedQueue,boolean publishPending){
        var notify=GridFightSyncUpdateResultScNotify.newInstance();var result=notify.getMutableResultList().next();
        var currentIds=new HashSet<Integer>();for(var role:r.roles)currentIds.add(role.id);
        for(int id:before.keySet())if(!currentIds.contains(id))result.getMutableUpdateDynamicList().next().setRemoveRoleUniqueId(id);
        for(var role:r.roles){var encoded=role(r,role);if(!before.containsKey(role.id))result.getMutableUpdateDynamicList().next().setAddRoleInfo(encoded);else if(!java.util.Arrays.equals(before.get(role.id),encoded.toByteArray()))result.getMutableUpdateDynamicList().next().setUpdateRoleInfo(encoded);}
        result.getMutableUpdateDynamicList().next().setItemValue(r.gold);
        var flagValues=GridFightInvestmentBattle.flagValues(r);
        if(!flagValues.isEmpty()){var update=result.getMutableUpdateDynamicList().next().getMutableSavedValueUpdate();for(var entry:flagValues.entrySet())update.getMutableSavedValues().next().setKey(entry.getKey()).setValue(entry.getValue());}
        result.getMutableUpdateDynamicList().next().getMutableLineupHp().setCurrentHp(r.hp).setMaxHp(r.maxHp);
        result.getMutableUpdateDynamicList().next().setMaxActiveRoleCount(e.capacity(r));
        result.getMutableUpdateDynamicList().next().setJLOCMDIDPCI(e.offFieldCapacity(r));
        // Native oneof868 calls GridFightPlayer.UpdateMaxBenchRoleNum (primary4.7.52).
        result.getMutableUpdateDynamicList().next().setMICEOJBAKGN(e.benchCapacity(r));
        result.getMutableUpdateDynamicList().next().getMutablePlayerLevel().setLevel(r.level).setExp(r.exp).setMaxLevel(GridFightInvestmentHooks.maxLevel(r,e));
        var shop=result.getMutableUpdateDynamicList().next().getMutableShopInfo().setABGEKPJHHIA(r.shopLocked).setRefreshCost(e.shopRefreshCost(r));
        shop.setRarityWeightInfo(weights(r,e.data()));for(var g:r.shop)shop.addGoodsList(goods(g));
        var node=e.node(r);if(node!=null)result.getMutableUpdateDynamicList().next().getMutableLevelInfo().setChapterId(node.chapter()).setSectionId(node.section()).setLayerInfo(layer(r,e));
        if(finishedQueue>0)result.getMutableUpdateDynamicList().next().setFinishPendingActionPos(finishedQueue);
        if(publishPending&&e.pending(r))result.getMutableUpdateDynamicList().next().setPendingAction(pending(r,e));
        result.getMutableUpdateDynamicList().next().setLockInfo(publishPending?lock(r,e):GridFightLockInfo.newInstance());
        return notify;
    }
    public static Map<Integer,byte[]> roleSnapshot(Run r){var p=new HashMap<Integer,byte[]>();if(r!=null)for(var role:r.roles)p.put(role.id,role(r,role).toByteArray());return p;}
    /** Interleave ordinary action deltas with the exact before/after state of each earned strategy grant. */
    static GridFightSyncUpdateResultScNotify investmentSync(Run run,Run before,GridFightEngine e,int finishedQueue,boolean publishPending){
        return investmentSync(run,before,e,finishedQueue,publishPending,0);
    }
    static GridFightSyncUpdateResultScNotify investmentSync(Run run,Run before,GridFightEngine e,int finishedQueue,boolean publishPending,int actionSource){
        var notify=GridFightSyncUpdateResultScNotify.newInstance();var previous=before;int source=actionSource;
        for(var effect:run.investmentEffects){appendTransition(notify,effect.before(),previous,e,0,false,source,0);appendTransition(notify,effect.after(),effect.before(),e,0,false,effect.source(),effect.id());previous=effect.after();source=0;}
        appendTransition(notify,run,previous,e,finishedQueue,publishPending,0,0);return notify;
    }
    private static void appendTransition(GridFightSyncUpdateResultScNotify notify,Run after,Run before,GridFightEngine e,int finishedQueue,boolean publishPending,int source,int augment){
        var result=notify.getMutableResultList().next().setUpdateSourceValue(source);if(source==10)result.addEffectParamList(augment);if(source==42)result.addEffectParamList(GridFightTrailblaze.TRAIT).addEffectParamList(after.trailblaze.modifierId);
        for(var update:inventorySync(after,inventorySnapshot(before),0).getResultList())for(var delta:update.getUpdateDynamicList())result.addUpdateDynamicList(delta);
        GridFightCameo.transition(result,before,after);
        GridFightSpotLights.transition(result,before,after,e);
        GridFightRewardRoute.transition(result,before,after,e);
        GridFightTrailblaze.transition(result,before,after,e);
        for(var forge:after.forges)if(before.forges.stream().anyMatch(old->old.id==forge.id&&old.position!=forge.position))result.getMutableUpdateDynamicList().next().setUpdateForgeItemInfo(forge(forge));
        var oldOrbs=before.orbs.stream().map(o->o.id).collect(java.util.stream.Collectors.toSet());var currentOrbs=after.orbs.stream().map(o->o.id).collect(java.util.stream.Collectors.toSet());
        for(int id:oldOrbs)if(!currentOrbs.contains(id))result.getMutableUpdateDynamicList().next().setRemoveOrbUniqueId(id);
        for(var orb:after.orbs)if(!oldOrbs.contains(orb.id))result.getMutableUpdateDynamicList().next().getMutableOrbInfo().setUniqueId(orb.id).setOrbItemId(orb.itemId);
        for(var update:sync(after,e,roleSnapshot(before),finishedQueue,publishPending).getResultList())for(var delta:update.getUpdateDynamicList())result.addUpdateDynamicList(delta);
    }
    public record ConsumableState(int itemId,int count) {}
    public record EquipmentState(int equipmentId,int source,boolean restricted) {}
    public record InventorySnapshot(Map<Integer,EquipmentState> equipment,Map<Integer,ConsumableState> consumables,java.util.Set<Integer> forges) {}
    public static InventorySnapshot inventorySnapshot(Run r){var items=new HashMap<Integer,EquipmentState>();var consumables=new HashMap<Integer,ConsumableState>();var forges=new HashSet<Integer>();if(r!=null){for(var item:r.equipment)items.put(item.id,new EquipmentState(item.equipmentId,item.source,GridFightDice.restricted(r,item)));for(var item:r.consumables)consumables.put(item.id,new ConsumableState(item.itemId,item.count));for(var forge:r.forges)forges.add(forge.id);}return new InventorySnapshot(items,consumables,forges);}
    public static GridFightSyncUpdateResultScNotify inventorySync(Run r,InventorySnapshot before,int source){
        var notify=GridFightSyncUpdateResultScNotify.newInstance();var result=GridFightSyncResultData.newInstance().setUpdateSourceValue(source);var current=new HashSet<Integer>();for(var item:r.equipment)current.add(item.id);
        for(var item:before.equipment.entrySet())if(!current.contains(item.getKey()))result.getMutableUpdateDynamicList().next().getMutableRemoveGameItemInfo().getMutableGridFightEquipmentList().next().setUniqueId(item.getKey()).setGridFightEquipmentId(item.getValue().equipmentId);
        for(var item:r.equipment){var old=before.equipment.get(item.id);var now=new EquipmentState(item.equipmentId,item.source,GridFightDice.restricted(r,item));if(now.equals(old))continue;var delta=result.getMutableUpdateDynamicList().next();var items=old==null?delta.getMutableAddGameItemInfo():delta.getMutableUpdateGameItemInfo();items.addGridFightEquipmentList(equipment(r,item));}
        var currentConsumables=new HashMap<Integer,Consumable>();for(var item:r.consumables)currentConsumables.put(item.id,item);
        for(var item:r.consumables){var old=before.consumables.get(item.id);if(old!=null&&old.itemId==item.itemId&&old.count==item.count)continue;var data=result.getMutableUpdateDynamicList().next();var items=old==null?data.getMutableAddGameItemInfo():data.getMutableUpdateGameItemInfo();items.getMutableUpdateGridFightConsumableList().next().setGroupId(item.id).setItemId(item.itemId).setNum(item.count).setItemStackCount(item.count-(old==null?0:old.count)).setMCKHGIEJLHM(consumable(item));}
        for(var old:before.consumables.entrySet())if(!currentConsumables.containsKey(old.getKey())){var removed=new Consumable();removed.id=old.getKey();removed.itemId=old.getValue().itemId;result.getMutableUpdateDynamicList().next().getMutableRemoveGameItemInfo().getMutableUpdateGridFightConsumableList().next().setGroupId(removed.id).setItemId(removed.itemId).setNum(0).setItemStackCount(-old.getValue().count).setMCKHGIEJLHM(consumable(removed));}
        for(int id:before.forges)if(r.forges.stream().noneMatch(forge->forge.id==id))result.getMutableUpdateDynamicList().next().setRemoveForgeUniqueId(id);for(var forge:r.forges)if(!before.forges.contains(forge.id))result.getMutableUpdateDynamicList().next().setAddForgeItemInfo(forge(forge));
        if(result.getUpdateDynamicList().length()>0)notify.addResultList(result);return notify;
    }

    /** Selection update precedes pending completion, matching the native EliteBranch consumer. */
    public static GridFightSyncUpdateResultScNotify encounterSelectionSync(Run r,GridFightEngine e,int finishedQueue){
        var notify=GridFightSyncUpdateResultScNotify.newInstance();
        notify.getMutableResultList().next().getMutableUpdateDynamicList().next().getMutableEliteBranchSyncInfo().setEliteBranchId(r.encounter.selectedId);
        if(finishedQueue>0){
            var finish=notify.getMutableResultList().next();finish.getMutableUpdateDynamicList().next().setFinishPendingActionPos(finishedQueue);finish.getMutableUpdateDynamicList().next().getMutableLockInfo();
            var pending=notify.getMutableResultList().next();pending.getMutableUpdateDynamicList().next().setLockInfo(lock(r,e));pending.getMutableUpdateDynamicList().next().setPendingAction(pending(r,e));
        }return notify;
    }

    /** Keep the native one-based card index as the reference supply effect parameter. */
    public static GridFightSyncUpdateResultScNotify supplySelectionSync(Run r,GridFightEngine e,Map<Integer,byte[]> before,java.util.Set<Integer> oldEquipment,int finishedQueue,int selectedIndex){
        return supplySelectionSync(r,e,before,oldEquipment,finishedQueue,selectedIndex,true);
    }
    static GridFightSyncUpdateResultScNotify supplySelectionSync(Run r,GridFightEngine e,Map<Integer,byte[]> before,java.util.Set<Integer> oldEquipment,int finishedQueue,int selectedIndex,boolean publishPending){
        var notify=GridFightSyncUpdateResultScNotify.newInstance();
        var items=notify.getMutableResultList().next().setUpdateSourceValue(17).addEffectParamList(selectedIndex)
            .getMutableUpdateDynamicList().next().getMutableAddGameItemInfo();
        for(var item:r.equipment)if(!oldEquipment.contains(item.id))items.getMutableGridFightEquipmentList().next().setUniqueId(item.id).setGridFightEquipmentId(item.equipmentId);
        var roles=notify.getMutableResultList().next().setUpdateSourceValue(17).addEffectParamList(selectedIndex);
        var currentIds=new HashSet<Integer>();for(var role:r.roles)currentIds.add(role.id);
        for(int id:before.keySet())if(!currentIds.contains(id))roles.getMutableUpdateDynamicList().next().setRemoveRoleUniqueId(id);
        for(var role:r.roles){var encoded=role(r,role);if(!before.containsKey(role.id))roles.getMutableUpdateDynamicList().next().setAddRoleInfo(encoded);else if(!java.util.Arrays.equals(before.get(role.id),encoded.toByteArray()))roles.getMutableUpdateDynamicList().next().setUpdateRoleInfo(encoded);}
        var finish=notify.getMutableResultList().next();
        finish.getMutableUpdateDynamicList().next().setFinishPendingActionPos(finishedQueue);
        finish.getMutableUpdateDynamicList().next().getMutableLockInfo();
        var node=e.node(r);if(node!=null)notify.getMutableResultList().next().getMutableUpdateDynamicList().next().getMutableLevelInfo()
            .setChapterId(node.chapter()).setSectionId(node.section()).setLayerInfo(layer(r,e));
        if(publishPending&&e.pending(r))notify.getMutableResultList().next().getMutableUpdateDynamicList().next().setPendingAction(pending(r,e));
        return notify;
    }

    /** Portal selection is a client transition, not a generic board refresh. Preserve the reference result boundaries. */
    public static GridFightSyncUpdateResultScNotify portalSelectionSync(Run r,GridFightEngine e,Map<Integer,byte[]> before,int finishedQueue){
        var notify=GridFightSyncUpdateResultScNotify.newInstance();
        var portal=notify.getMutableResultList().next().setUpdateSourceValue(3);
        portal.getMutableUpdateDynamicList().next().getMutablePortalUpdate().setPortalBuffId(r.portal);
        var supply=notify.getMutableResultList().next().setUpdateSourceValue(2);
        supply.getMutableUpdateDynamicList().next().setItemValue(r.gold);
        for(var role:r.roles)if(!before.containsKey(role.id))supply.getMutableUpdateDynamicList().next().setAddRoleInfo(role(r,role));
        var finish=notify.getMutableResultList().next();
        finish.getMutableUpdateDynamicList().next().setFinishPendingActionPos(finishedQueue);
        finish.getMutableUpdateDynamicList().next().getMutableLockInfo();
        var node=e.node(r);if(node!=null)notify.getMutableResultList().next().getMutableUpdateDynamicList().next().getMutableLevelInfo()
            .setChapterId(node.chapter()).setSectionId(node.section()).setLayerInfo(layer(r,e));
        if(e.pending(r)){
            var pending=notify.getMutableResultList().next();
            pending.getMutableUpdateDynamicList().next().setLockInfo(lock(r,e));
            pending.getMutableUpdateDynamicList().next().setPendingAction(pending(r,e));
        }
        return notify;
    }
}
