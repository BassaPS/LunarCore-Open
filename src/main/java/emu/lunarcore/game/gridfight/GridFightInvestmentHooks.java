package emu.lunarcore.game.gridfight;

import com.google.gson.JsonObject;
import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Persistent economy hooks. Selection and every later mutation run inside the manager's saved transaction. */
final class GridFightInvestmentHooks {
    private GridFightInvestmentHooks() {}
    private static String kind(JsonObject rule){return rule==null?"":rule.get("kind").getAsString();}
    static boolean has(Run r,String kind){return r.investments.stream().anyMatch(id->kind.equals(kind(economy(id))));}
    static int capacityBonus(Run r,GridFightEngine e){int count=0;for(int id:r.investments){var rule=economy(id);if("CapacityRisk".equals(kind(rule)))count=Math.addExact(count,value(e,id,rule,"capacity"));}return count;}
    /** This limits only the extra deployment slots supplied by crowns, not the level's base capacity. */
    static int crownCapacityBonus(Run r,GridFightEngine e){int count=GridFightEquipment.crownBonus(r);for(int id:r.investments){var rule=economy(id);if("CrownLimit".equals(kind(rule)))count=Math.min(count,value(e,id,rule,"count"));}return count;}
    static long hpLoss(Run r,GridFightEngine e,long base){long loss=Math.addExact(base,extraHpLoss(r,e));for(int id:r.investments){var rule=economy(id);if(Set.of("CapacityRisk","RewardRoute").contains(kind(rule)))loss=Math.multiplyExact(loss,value(e,id,rule,"lossMultiplier"));}return loss;}
    static int supplyCount(Run r,GridFightEngine e){int reduction=0;for(int id:r.investments){var rule=economy(id);if("AllUnselectedSupply".equals(kind(rule)))reduction=Math.max(reduction,value(e,id,rule,"reduction"));}return Math.max(1,e.data().constant("GridFight_BaseSupplyRoleNum")-reduction);}
    private static List<Integer> roles(GridFightEngine e,int cost){return e.data().rolePool.stream().filter(id->number(e.data().roles.get(id),"Rarity")==cost).toList();}
    private static int roll(Run r,GridFightEngine e,int cost){var pool=roles(e,cost);if(pool.isEmpty())throw new IllegalArgumentException("Empty investment cost pool");return pool.get(GridFightEngine.next(r,pool.size()));}
    private static List<Integer> trait(GridFightEngine e,int trait){return e.data().rolePool.stream().filter(id->ints(e.data().roles.get(id),"TraitList").contains(trait)).toList();}
    static boolean supported(Run r,GridFightEngine e,int id,JsonObject rule){
        return switch(kind(rule)){
            case "Trailblaze"->GridFightTrailblaze.supported(r,e,id,rule);
            case "RewardRoute"->GridFightRewardRoute.supported(r,e);
            case "XianzhouRadiant"->GridFightXianzhou.supported(e,id,rule);
            case "BattleFlagGold"->value(e,id,rule,"gold")>0&&rule.has("key")&&rule.get("key").getAsString().equals("Augment"+id+"_SavedValue01");
            case "SpotLightCharges","SpotLightReroll","SpotLightInvalidate"->GridFightSpotLights.supported(r,e,id,rule);
            case "SplitTrait"->trait(e,value(e,id,rule,"trait")).size()>1&&GridFightRewards.validItem(e.data(),value(e,id,rule,"item"));
            case "RecurringRole"->!roles(e,value(e,id,rule,"cost")).isEmpty();
            case "FixedCostRefresh"->value(e,id,rule,"interval")>0&&!roles(e,value(e,id,rule,"cost")).isEmpty();
            case "SwapHpGold"->r.gold>0;
            case "SellAll"->r.roles.stream().noneMatch(role->role.employmentLocked);
            case "EquipmentReplacement"->GridFightRewards.validItem(e.data(),value(e,id,rule,"item"));
            case "ExclusiveContract"->GridFightInvestmentItems.contractPool(e.data()).size()>=value(e,id,rule,"choices")&&GridFightRewards.validItem(e.data(),value(e,id,rule,"item"));
            case "Foresight"->!e.bonusGoldPool(r).isEmpty()&&value(e,id,rule,"count")==1;
            case "NpcCameo"->GridFightCameo.supported(r,e,id,rule);
            case "PermanentNpc"->GridFightNpcs.supported(r,e,id,rule);
            case "Owlbert"->GridFightOwlbert.supported(r,e,id,rule);
            case "LootOrbs"->GridFightLootOrbs.supported(e,id,rule);
            case "DiceItem"->GridFightDice.supported(e.data());
            case "RecommendedDice"->GridFightDice.recommendedSupported(e.data());
            case "ChapterShop"->GridFightChapterShop.supported(r,e,id,rule);
            case "BenchLimit"->value(e,id,rule,"nodes")>0&&value(e,id,rule,"count")>0&&value(e,id,rule,"count")<=e.data().constant("GridFight_Bench_AvatarNum");
            case "CrownLimit"->value(e,id,rule,"count")>0&&value(e,id,rule,"count")<=13;
            case "TimedRefresh"->value(e,id,rule,"seconds")>0&&value(e,id,rule,"seconds")<=3600;
            case "AutomaticShop"->value(e,id,rule,"seconds")>0&&value(e,id,rule,"seconds")<=3600&&value(e,id,rule,"count")>0&&value(e,id,rule,"count")<=32;
            case "CombatStar"->{
                int cost=value(e,id,rule,"cost"),star=value(e,id,rule,"star");var pool=roles(e,cost);
                yield cost>=1&&cost<=5&&star>=1&&star<=4&&!pool.isEmpty()&&pool.stream().allMatch(role->e.data().roleStars.containsKey(role*16+star));
            }
            default->true;
        };
    }
    static void select(Run r,GridFightEngine e,int id,JsonObject rule){
        var s=state(r,id);var before=copy(r);
        switch(kind(rule)){
            case "Trailblaze"->GridFightTrailblaze.select(r,e,id,rule);
            case "XianzhouRadiant"->r.xianzhouPolicyVersion=1;
            case "BattleFlagGold"->{s.battleFlagVersion=1;s.claimed=false;}
            case "SpotLightCharges","SpotLightReroll","SpotLightInvalidate"->GridFightSpotLights.investment(r,e,id,rule);
            case "SkipCombat"->s.uses=value(e,id,rule,"uses");
            case "ChapterShop"->GridFightChapterShop.generate(r,e,id,rule);
            case "BenchLimit"->GridFightBench.compact(r,e);
            case "TimedRefresh"->s.expiresAtMs=Math.addExact(e.nowMillis(),Math.multiplyExact(1000L,value(e,id,rule,"seconds")));
            case "NpcCameo"->GridFightCameo.start(r,e,id,rule);
            case "PermanentNpc"->GridFightNpcs.start(r,e,id,rule);
            case "Owlbert"->GridFightOwlbert.start(r,e,id,rule);
            case "ExclusiveContract"->GridFightInvestmentItems.offerContract(r,e,id,rule);
            case "EquipmentReplacement"->GridFightInvestmentItems.convertExisting(r,e,id,rule);
            case "EncounterExtremes","ActionValueHeal"->{int hp=value(e,id,rule,"hp");r.hp=Math.addExact(r.hp,hp);r.maxHp=Math.addExact(r.maxHp,hp);}
            case "LevelCap"->{r.level=Math.min(r.level,value(e,id,rule,"level"));if(r.level>=maxLevel(r,e,id,rule))r.exp=0;}
            case "Reinvest"->{int cost=value(e,id,rule,"cost"),spent=Math.min(r.gold,value(e,id,rule,"cap"));r.gold-=spent;for(int i=0;i<spent/cost;i++)roleGrant(r,id,roll(r,e,cost),1);}
            case "SellAll"->{if(r.roles.stream().anyMatch(role->role.employmentLocked))throw new IllegalArgumentException("Cannot sell employed role");int proceeds=0;for(var role:r.roles)proceeds=Math.addExact(proceeds,Math.multiplyExact(2,e.data().price(role.roleId,role.star,true)));r.roles.clear();r.gold=Math.addExact(r.gold,proceeds);}
            case "PromoteField"->{var ids=new ArrayList<Integer>();for(var role:r.roles)if(role.position>=1&&role.position<=13){int cost=Math.min(5,number(e.data().roles.get(role.roleId),"Rarity")+1);var pool=roles(e,cost).stream().filter(candidate->e.data().roleStars.containsKey(candidate*16+role.star)).toList();if(pool.isEmpty())throw new IllegalStateException("Promotion has no valid role");role.roleId=pool.get(GridFightEngine.next(r,pool.size()));ids.add(role.roleId);}for(int role:ids)e.merge(r,role);}
            case "BonusInvestment"->{if(rule.has("immediate")&&rule.get("immediate").getAsBoolean())queue(r,e,id,rule);}
            case "UpgradeInvestment"->r.investmentUpgrade=true;
            case "RecurringRole"->{s.roleId=roll(r,e,value(e,id,rule,"cost"));roleGrant(r,id,s.roleId,2);}
            case "DeferredCapital"->{s.capital=r.gold;r.gold=0;}
            case "SwapHpGold"->{if(r.gold<=0)throw new IllegalArgumentException("Cannot exchange zero HP");int oldHp=r.hp;r.hp=r.gold;r.gold=oldHp;r.maxHp=Math.max(r.maxHp,r.hp);}
            case "SplitTrait"->{
                var pool=new ArrayList<>(trait(e,value(e,id,rule,"trait")));
                for(int i=pool.size()-1;i>0;i--){int j=GridFightEngine.next(r,i+1);Collections.swap(pool,i,j);}
                int first=(pool.size()+1)/2;
                for(int role:pool.subList(0,first))roleGrant(r,id,role,1);
                s.delayedRoleIds.addAll(pool.subList(first,pool.size()));
            }
            default->{}
        }
        if("Trailblaze".equals(kind(rule))||kind(rule).startsWith("SpotLight")||"BenchLimit".equals(kind(rule))||"NpcCameo".equals(kind(rule))||"PermanentNpc".equals(kind(rule))||"Owlbert".equals(kind(rule))||before.gold!=r.gold||before.hp!=r.hp||before.maxHp!=r.maxHp||"SellAll".equals(kind(rule))||"PromoteField".equals(kind(rule)))r.investmentEffects.add(new Effect(id,before,copy(r)));
    }
    /** Only CampMonster is a Combat Node. Reward, encounter, supply and boss nodes are never skipped. */
    static boolean skipCombat(Run r,GridFightEngine e){
        var node=e.node(r);if(node==null||!"CampMonster".equals(node.type()))return false;
        for(int id:r.investments){var rule=economy(id);if(!"SkipCombat".equals(kind(rule)))continue;
            var s=state(r,id);if(s.uses>0){
                if(r.skippedCombats.stream().anyMatch(skip->skip.node==r.node))throw new IllegalStateException("GridFight combat already skipped");
                var skip=new SkippedCombat();skip.node=r.node;skip.augmentId=id;
                r.skippedCombats.add(skip);s.uses--;return true;
            }
        }
        return false;
    }
    static void nodeEntered(Run r,GridFightEngine e,int id,JsonObject rule,Node previous){
        var s=state(r,id);var current=e.node(r);int bench=(int)r.roles.stream().filter(role->role.position>=14).count();
        switch(kind(rule)){
            case "NpcCameo"->GridFightCameo.nodeEntered(r,e,id,rule);
            case "Owlbert"->GridFightOwlbert.schedule(r,e,id,rule);
            case "ChapterShop"->GridFightChapterShop.nodeEntered(r,e,id,rule,previous);
            case "EquipmentGrowth"->GridFightInvestmentProperties.growEquipped(r,e,id,rule);
            case "TraitVictory"->{if(s.uses==1&&!s.claimed){s.claimed=true;var recipe=new com.google.gson.JsonArray();var item=new JsonObject();item.addProperty("kind","RandomEquipByCategory");item.addProperty("count",value(e,id,rule,"count"));var params=new com.google.gson.JsonArray();params.add(3);item.add("params",params);recipe.add(item);grant(r,e,id,recipe);}}
            case "TemporaryItem"->{if(s.nodes==1){var before=copy(r);r.consumables.removeIf(item->item.itemId==value(e,id,rule,"item"));r.investmentEffects.add(new Effect(id,before,copy(r)));}}
            case "BonusInvestment"->{if(!s.claimed&&s.nodes==value(e,id,rule,"nodes")){s.claimed=true;queue(r,e,id,rule);}}
            case "RecurringRole"->{if(s.roleId>0){roleGrant(r,id,s.roleId,1);if(previous!=null&&"Supply".equals(previous.type()))for(int i=0;i<value(e,id,rule,"supplyCount");i++)roleGrant(r,id,s.roleId,1);}}
            case "DeferredCapital"->{if(!s.claimed&&s.nodes==value(e,id,rule,"nodes")){s.claimed=true;numericGrant(r,e,id,1,Math.addExact(s.capital,value(e,id,rule,"bonus")));}}
            case "BenchXp"->{if((!rule.has("minimum")||bench>=value(e,id,rule,"minimum"))&&(!rule.has("maximum")||bench<=value(e,id,rule,"maximum")))numericGrant(r,e,id,2,value(e,id,rule,"xp"));}
            case "EmptyItemsXp"->{var equipped=new HashSet<Integer>();for(var role:r.roles)if(role.position>=1&&role.position<=13)equipped.addAll(role.equipmentIds);if(r.forges.isEmpty()&&r.equipment.stream().allMatch(item->equipped.contains(item.id)))numericGrant(r,e,id,2,value(e,id,rule,"xp"));}
            case "LeftBenchXp"->r.roles.stream().filter(role->role.position>=14).min(Comparator.comparingInt(role->role.position)).ifPresent(role->numericGrant(r,e,id,2,number(e.data().roles.get(role.roleId),"Rarity")));
            case "SavingsRefresh"->{int threshold=value(e,id,rule,"threshold");if(r.gold>=threshold)numericGrant(r,e,id,3,Math.min(3,r.gold/10));}
            case "SplitTrait"->{if(!s.claimed&&s.nodes==value(e,id,rule,"nodes")){s.claimed=true;for(int role:s.delayedRoleIds)roleGrant(r,id,role,1);s.delayedRoleIds.clear();var recipe=new com.google.gson.JsonArray();var item=new JsonObject();item.addProperty("kind","Item");item.addProperty("count",1);var params=new com.google.gson.JsonArray();params.add(value(e,id,rule,"item"));item.add("params",params);recipe.add(item);grant(r,e,id,recipe);}}
            case "BagEquipmentTransform"->{
                var before=copy(r);boolean changed=false;
                for(var item:r.equipment.stream().sorted(Comparator.comparingInt(x->x.id)).toList()){
                    if(GridFightEquipment.wearer(r,item.id)!=null||GridFightDice.restricted(r,item))continue;
                    var config=e.data().equipment.get(item.equipmentId);if(config==null)continue;
                    String category=config.get("EquipCategory").getAsString();
                    var pool=e.data().seasonEquipmentIds.stream().filter(candidate->candidate!=item.equipmentId&&category.equals(e.data().equipment.get(candidate).get("EquipCategory").getAsString())).sorted().toList();
                    if(pool.isEmpty())continue;item.equipmentId=pool.get(GridFightEngine.next(r,pool.size()));item.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);changed=true;
                }
                if(changed)r.investmentEffects.add(new Effect(id,before,copy(r)));
            }
            case "BenchTransform"->{
                int count=value(e,id,rule,"count"),start=rule.get("right").getAsBoolean()?14+e.data().constant("GridFight_Bench_AvatarNum")-count:14;
                var before=copy(r);var transformed=new ArrayList<Integer>();
                for(var role:List.copyOf(r.roles))if(role.position>=start&&role.position<start+count){int replacement=roll(r,e,number(e.data().roles.get(role.roleId),"Rarity"));if(!e.data().roleStars.containsKey(replacement*16+role.star))continue;role.roleId=replacement;transformed.add(replacement);}
                for(int role:transformed)e.merge(r,role);
                if(!transformed.isEmpty())r.investmentEffects.add(new Effect(id,before,copy(r)));
            }
            default->{}
        }
    }
    static boolean shopClosed(Run r,GridFightEngine e){for(int id:r.investments){var rule=economy(id);if("ShopClosed".equals(kind(rule))&&state(r,id).nodes<value(e,id,rule,"nodes"))return true;}return false;}
    /** Use the saved supply offers so a reward remains the exact unselected role/equipment pair. */
    static void supplySelected(Run r,GridFightEngine e,int selectedIndex){
        var unselected=new ArrayList<Integer>();
        for(int i=0;i<r.choiceOffers.size();i++)if(i!=selectedIndex)unselected.add(i);
        if(unselected.isEmpty())return;
        for(int id:r.investments.stream().sorted().toList()){
            var rule=economy(id);List<Integer> picks;
            if("UnselectedSupply".equals(kind(rule)))picks=List.of(unselected.get(GridFightEngine.next(r,unselected.size())));
            else if("AllUnselectedSupply".equals(kind(rule))){
                var s=state(r,id);s.uses=Math.addExact(s.uses,1);int limit=value(e,id,rule,"supplies");
                if(rule.has("onlyNth")&&rule.get("onlyNth").getAsBoolean()?s.uses!=limit:s.uses>limit)continue;
                picks=unselected;
            }else continue;
            var receipt=new InvestmentGrant();receipt.augmentId=id;
            for(int slot:picks){
                var role=new InvestmentDrop();role.type=4;role.itemId=r.choiceOffers.get(slot);role.star=1;role.num=1;
                var equipment=new InvestmentDrop();equipment.type=5;equipment.itemId=r.choiceEquipmentIds.get(slot);equipment.num=1;
                receipt.drops.add(role);receipt.drops.add(equipment);
            }
            r.pendingInvestmentGrants.add(receipt);
        }
        drain(r,e);
    }
    private static void queue(Run r,GridFightEngine e,int id,JsonObject rule){var choice=new InvestmentChoice();choice.source=id;choice.quality=rule.get("quality").getAsString();choice.rerolls=value(e,id,rule,"rerolls");r.queuedInvestmentChoices.add(choice);}
    /** Automatic node/level refreshes do not spend a manual procurement turn. */
    static int fixedRefreshCost(Run r,GridFightEngine e){int market=0,procurement=0;for(int id:r.investments){var rule=economy(id);String kind=kind(rule);if(!"FixedCostRefresh".equals(kind)&&!"Procurement".equals(kind))continue;var s=state(r,id);s.refreshes++;int interval=value(e,id,rule,"interval");if("FixedCostRefresh".equals(kind)&&(s.refreshes==1||s.refreshes%interval==0))market=value(e,id,rule,"cost");else if("Procurement".equals(kind)&&s.refreshes%interval==0)procurement=r.roles.stream().filter(role->role.position>=14).min(Comparator.comparingInt(role->role.position)).map(role->number(e.data().roles.get(role.roleId),"Rarity")).orElse(0);}return procurement>0?procurement:market;}
    static void refreshed(Run r,GridFightEngine e,int paid){
        for(int id:List.copyOf(r.investments)){var rule=economy(id);switch(kind(rule)){
            case "DuplicateShopGold"->{if(r.shop.stream().map(g->g.roleId).distinct().count()<r.shop.size())numericGrant(r,e,id,1,value(e,id,rule,"gold"));}
            case "PaidRefreshXp"->{if(paid>0)numericGrant(r,e,id,2,value(e,id,rule,"xp"));}
            case "RefreshChance"->{double chance=e.data().augments.get(id).getAsJsonArray("EffectParamList").get(rule.get("chanceParam").getAsInt()).getAsJsonObject().get("Value").getAsDouble();if(chance<0||chance>1)throw new IllegalArgumentException("Invalid investment probability");if(GridFightEngine.next(r,1_000_000)<Math.round(chance*1_000_000))numericGrant(r,e,id,3,1);}
            default->{}
        }}
    }
    static void shopGenerated(Run r,GridFightEngine e){for(int id:r.investments){var rule=economy(id);if(!"TwoStarShop".equals(kind(rule)))continue;double chance=Math.min(1,parameter(e,id,rule,"chanceParam")+r.level*parameter(e,id,rule,"perLevelParam"));for(var goods:r.shop)if(number(e.data().roles.get(goods.roleId),"Rarity")<=2&&e.data().roleStars.containsKey(goods.roleId*16+2)&&GridFightEngine.next(r,1_000_000)<Math.round(chance*1_000_000)){goods.star=2;goods.price=e.data().price(goods.roleId,2,false);}}}
    private static double parameter(GridFightEngine e,int id,JsonObject rule,String key){return e.data().augments.get(id).getAsJsonArray("EffectParamList").get(rule.get(key).getAsInt()).getAsJsonObject().get("Value").getAsDouble();}
    private static int maxLevel(Run r,GridFightEngine e,int id,JsonObject rule){return Math.min(e.data().maxLevel(),value(e,id,rule,"level"));}
    static int maxLevel(Run r,GridFightEngine e){int max=e.data().maxLevel();for(int id:r.investments){var rule=economy(id);if("LevelCap".equals(kind(rule)))max=Math.min(max,maxLevel(r,e,id,rule));}return max;}
    static int hpXpCost(Run r,GridFightEngine e){for(int id:r.investments){var rule=economy(id);if("HpXpPurchase".equals(kind(rule)))return value(e,id,rule,"hp");}return 0;}
    static long extraHpLoss(Run r,GridFightEngine e){long loss=0;for(int id:r.investments){var rule=economy(id);if("PreserveStreak".equals(kind(rule)))loss=Math.addExact(loss,value(e,id,rule,"extraLoss"));}return loss;}
    static boolean preserveStreak(Run r){return r.investments.stream().anyMatch(id->"PreserveStreak".equals(kind(economy(id))));}
    /** A committed battle is the only source of damage refunds and one-use lethal protection. */
    static void battleFinished(Run r,GridFightEngine e,Node node,int previousHp){
        battleFinished(r,e,node,previousHp,false);
    }
    static void battleFinished(Run r,GridFightEngine e,Node node,int previousHp,boolean cleared){
        battleFinished(r,e,node,previousHp,cleared,r.hp<previousHp);
    }
    static void battleFinished(Run r,GridFightEngine e,Node node,int previousHp,boolean cleared,boolean hpDecreased){
        battleFinished(r,e,node,previousHp,cleared,hpDecreased,true);
    }
    static void battleFinished(Run r,GridFightEngine e,Node node,int previousHp,boolean cleared,boolean hpDecreased,boolean noAvatarDied){
        int lost=Math.max(0,previousHp-r.hp);
        // Resolve survival before conditional healing. Acquisition order must not decide
        // whether a refund heals a revived party; damage refunds still use pre-revival loss.
        for(int id:r.investments.stream().sorted().toList()){
            var rule=economy(id);if(!"LethalGuard".equals(kind(rule)))continue;
            var s=state(r,id);
            if(r.hp==0&&!s.claimed){s.claimed=true;r.hp=Math.min(r.maxHp,value(e,id,rule,"hp"));numericGrant(r,e,id,2,value(e,id,rule,"xp"));numericGrant(r,e,id,1,value(e,id,rule,"gold"));}
        }
        for(int id:List.copyOf(r.investments)){var rule=economy(id);var s=state(r,id);switch(kind(rule)){
            case "NpcCameo"->GridFightCameo.battleFinished(r,e,id,rule,cleared);
            case "PermanentNpc"->{if(cleared&&!hpDecreased&&rule.has("winGold"))numericGrant(r,e,id,1,Math.multiplyExact(value(e,id,rule,"winGold"),(int)GridFightNpcs.all(r).stream().filter(n->n.npcId==value(e,id,rule,"npc")).count()));}
            case "NoDeathWinGold"->{if(cleared&&noAvatarDied)numericGrant(r,e,id,1,value(e,id,rule,"gold"));}
            case "ExpandingNetwork"->{
                if(cleared){
                    int active=GridFightTraits.activeCount(r,e.data(),true);
                    int need=value(e,id,rule,"startThreshold")+s.uses;
                    if(active>=need){
                        s.uses=Math.addExact(s.uses,1);
                        int tier=s.uses;
                        numericGrant(r,e,id,1,Math.min(20,3+tier*3));
                        var recipe=new com.google.gson.JsonArray();var item=new JsonObject();
                        if(tier==1){item.addProperty("kind","RandomEquipByCategory");item.addProperty("count",1);var p=new com.google.gson.JsonArray();p.add(1);item.add("params",p);}
                        else if(tier==2){item.addProperty("kind","Orb");item.addProperty("count",1);var p=new com.google.gson.JsonArray();p.add(204);item.add("params",p);}
                        else if(tier==3){item.addProperty("kind","Orb");item.addProperty("count",1);var p=new com.google.gson.JsonArray();p.add(305);item.add("params",p);}
                        else{item.addProperty("kind","Orb");item.addProperty("count",1);var p=new com.google.gson.JsonArray();p.add(121009);item.add("params",p);}
                        recipe.add(item);grant(r,e,id,recipe);
                    }
                }
            }
            case "TraitVictory"->{if(cleared&&!s.claimed&&GridFightTraits.activeCount(r,e.data(),false)>=value(e,id,rule,"threshold"))s.uses=1;}
            case "EncounterItem"->{if("EliteBranch".equals(node.type())&&r.encounter!=null&&r.encounter.rewardGranted)itemGrant(r,e,id,value(e,id,rule,"item"),value(e,id,rule,"count"));}
            case "HpRefund"->{numericGrant(r,e,id,1,lost);if(r.hp>0)numericGrant(r,e,id,8,value(e,id,rule,"heal"));}
            case "HpXpPurchase"->{if(r.hp>0&&"Boss".equals(node.type()))numericGrant(r,e,id,8,value(e,id,rule,"bossHeal"));}
            case "HpInsurance"->{s.capital=Math.addExact(s.capital,lost);int threshold=value(e,id,rule,"hp");while(s.capital>=threshold){s.capital-=threshold;numericGrant(r,e,id,1,value(e,id,rule,"gold"));var recipe=new com.google.gson.JsonArray();var item=new JsonObject();item.addProperty("kind","RandomEquipByCategory");item.addProperty("count",value(e,id,rule,"equipment"));var params=new com.google.gson.JsonArray();params.add(1);item.add("params",params);recipe.add(item);grant(r,e,id,recipe);}}
            default->{}
        }}
    }
    static void purchased(Run r,GridFightEngine e,List<Goods> goods){
        for(int id:List.copyOf(r.investments)){var rule=economy(id);if(!"FirstPurchaseXp".equals(kind(rule)))continue;var s=state(r,id);
            // Snapshot costs before granting XP: a level-up strategy can refresh the shop.
            var costs=goods.stream().map(bought->number(e.data().roles.get(bought.roleId),"Rarity")).distinct().toList();
            for(int cost:costs)if(!s.purchasedCosts.contains(cost)){s.purchasedCosts.add(cost);var parameter=new JsonObject();parameter.addProperty("param",cost-1);numericGrant(r,e,id,2,value(e,id,parameter));}
        }
    }
    static void itemGrant(Run r,GridFightEngine e,int id,int item,int count){
        var recipe=new com.google.gson.JsonArray();var row=new JsonObject();row.addProperty("kind","Item");row.addProperty("count",count);var params=new com.google.gson.JsonArray();params.add(item);row.add("params",params);recipe.add(row);grant(r,e,id,recipe);
    }
    static int multiplier(Run r,GridFightEngine e,String kind){
        int result=1;for(int id:r.investments){var rule=economy(id);if(kind.equals(kind(rule)))result=Math.multiplyExact(result,value(e,id,rule,"multiplier"));}return result;
    }
    static int difficulty(Run r,GridFightEngine e,int base){
        int adjustment=GridFightSpotLights.difficulty(r,e.data());var node=e.node(r);
        if(r.investmentDifficultyVersion>=1){
            int level=number(e.data().divisions.get(r.divisionId),"DivisionLevel");var rates=e.data().investmentDifficulty.getOrDefault(level,Map.of());
            for(int id:r.investments)if(!r.difficultyExemptInvestments.contains(id)){
                var augment=e.data().augments.get(id);if(augment!=null)adjustment=Math.addExact(adjustment,rates.getOrDefault(augment.get("Quality").getAsString(),0));
            }
        }
        for(int id:r.investments){var rule=economy(id);
            if("DifficultyReduction".equals(kind(rule))&&(!rule.get("eliteOnly").getAsBoolean()||node!=null&&Set.of("EliteBranch","Boss").contains(node.type())))adjustment=Math.subtractExact(adjustment,value(e,id,rule,"amount"));
            if("StreakMultiplier".equals(kind(rule)))adjustment=Math.addExact(adjustment,r.wins);
        }return Math.max(0,Math.addExact(base,adjustment));
    }
    static void roleAcquired(Run r,GridFightEngine e,int roleId,int star){
        for(int id:List.copyOf(r.investments)){var rule=economy(id);if(!"AcquisitionThreshold".equals(kind(rule)))continue;
            var s=state(r,id);if(s.claimed)continue;
            var count=s.acquiredRoles.stream().filter(x->x.roleId==roleId).findFirst().orElse(null);
            if(count==null){count=new RoleAcquisition();count.roleId=roleId;s.acquiredRoles.add(count);}
            int copies=1;for(int i=1;i<star;i++)copies=Math.multiplyExact(copies,3);
            count.count=Math.addExact(count.count,copies);
            if(count.count>=value(e,id,rule,"threshold")){s.claimed=true;itemGrant(r,e,id,value(e,id,rule,"item"),value(e,id,rule,"count"));}
        }
    }
    static void roleMerged(Run r,GridFightEngine e,int star){
        for(int id:List.copyOf(r.investments)){var rule=economy(id);if("MergeGold".equals(kind(rule))&&star==value(e,id,rule,"star"))numericGrant(r,e,id,1,value(e,id,rule,"gold"));}
    }
    static void equipmentCrafted(Run r,GridFightEngine e){
        for(int id:List.copyOf(r.investments)){var rule=economy(id);if("CraftRefresh".equals(kind(rule)))numericGrant(r,e,id,3,value(e,id,rule,"refresh"));}
    }
    static void levelChanged(Run r,GridFightEngine e,int before){
        for(int id:List.copyOf(r.investments)){var rule=economy(id);if(!"LevelItem".equals(kind(rule)))continue;
            var s=state(r,id);if(!s.claimed&&r.level>=value(e,id,rule,"level")){s.claimed=true;itemGrant(r,e,id,value(e,id,rule,"item"),1);}
        }
        for(int id:List.copyOf(r.investments)){var rule=economy(id);if(!"LevelRole".equals(kind(rule)))continue;
            for(int level=before+1;level<=r.level;level++){roleGrant(r,id,roll(r,e,Math.min(5,Math.max(1,level-4))),2);numericGrant(r,e,id,1,value(e,id,rule,"gold"));}
        }
        for(int id:List.copyOf(r.investments)){var rule=economy(id);if(!"ChimeraGrowth".equals(kind(rule)))continue;
            var s=state(r,id);
            for(int level=before+1;level<=r.level;level++){s.capital=Math.addExact(s.capital,value(e,id,rule,"energy"));numericGrant(r,e,id,1,value(e,id,rule,"gold"));}
        }drain(r,e);
    }
    static int elationSellBonus(Run r,GridFightEngine e){
        int bonus=0;
        for(int id:r.investments){var rule=economy(id);if("ElationEquipDress".equals(kind(rule)))bonus=Math.addExact(bonus,value(e,id,rule,"sellBonus"));}
        return bonus;
    }
    static int topazMinerChance(Run r,GridFightEngine e){
        int best=0;
        for(int id:r.investments){var rule=economy(id);if("TopazMiner".equals(kind(rule)))best=Math.max(best,value(e,id,rule,"chance"));}
        return best;
    }
}
