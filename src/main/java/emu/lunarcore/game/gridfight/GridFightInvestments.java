package emu.lunarcore.game.gridfight;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Versioned M7H trigger semantics with current client parameters and persisted, concrete reward receipts. */
final class GridFightInvestments {
    private GridFightInvestments() {}
    private static final Gson JSON=new Gson();
    private static final JsonObject RULES=load();
    record Effect(int id,Run before,Run after,int source) { Effect(int id,Run before,Run after){this(id,before,after,id>0?10:19);} }
    private static JsonObject load(){
        var stream=GridFightInvestments.class.getResourceAsStream("/gridfight4752/m7h-recurring-strategies-v1.json");
        if(stream==null)throw new IllegalStateException("Missing GridFight investment policy");
        try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
            var root=JsonParser.parseReader(reader).getAsJsonObject();
            if(!"m7h_445ac346_recurring_current4752_v1".equals(root.get("policyId").getAsString()))throw new IllegalArgumentException("Unknown investment policy");
            var rules=root.getAsJsonObject("strategies");
            try(var extra=new InputStreamReader(Objects.requireNonNull(GridFightInvestments.class.getResourceAsStream("/gridfight4752/current-strategies-v2.json")),StandardCharsets.UTF_8)){
                var extension=JsonParser.parseReader(extra).getAsJsonObject();
                if(!"current4752_extended_strategies_v2".equals(extension.get("policyId").getAsString()))throw new IllegalArgumentException("Unknown investment extension");
                for(var entry:extension.getAsJsonObject("strategies").entrySet())if(rules.has(entry.getKey()))throw new IllegalArgumentException("Duplicate investment rule");else rules.add(entry.getKey(),entry.getValue());
            }
            return rules;
        }catch(Exception error){throw new IllegalStateException("Invalid GridFight investment policy",error);}
    }
    static Run copy(Run run){return JSON.fromJson(JSON.toJson(run),Run.class);}
    static Set<Integer> ids(){return RULES.keySet().stream().map(Integer::parseInt).collect(java.util.stream.Collectors.toUnmodifiableSet());}
    private static JsonObject rule(int id){return RULES.getAsJsonObject(Integer.toString(id));}
    static int value(GridFightEngine e,int id,JsonElement v){
        if(!v.isJsonObject())return v.getAsInt();
        return e.data().augments.get(id).getAsJsonArray("EffectParamList").get(v.getAsJsonObject().get("param").getAsInt()).getAsJsonObject().get("Value").getAsBigDecimal().intValueExact();
    }
    static int value(GridFightEngine e,int id,JsonObject r,String key){return value(e,id,r.get(key));}
    static InvestmentState state(Run r,int id){
        var found=r.investmentStates.stream().filter(s->s.id==id).findFirst().orElse(null);
        if(found!=null)return found;var s=new InvestmentState();s.id=id;r.investmentStates.add(s);return s;
    }
    static JsonObject economy(int id){var row=rule(id);return row==null?null:row.getAsJsonObject("economy");}
    static JsonObject properties(int id){var row=rule(id);return row==null?null:row.getAsJsonObject("properties");}
    /** Adopt only future hooks for an old active strategy; unverifiable one-shot historical grants stay spent. */
    static void initialize(Run r,GridFightEngine e){
        for(int id:r.investments){if(rule(id)==null||r.investmentStates.stream().anyMatch(s->s.id==id))continue;var s=state(r,id);var row=economy(id);
            if(row!=null&&Set.of("GrowthFund","LevelItem").contains(row.get("kind").getAsString())&&r.level>=value(e,id,row,"level"))s.claimed=true;
            if(row!=null&&"BenchLimit".equals(row.get("kind").getAsString()))s.nodes=value(e,id,row,"nodes");
            r.investmentPolicyVersion=1;
        }
    }
    /** Eligibility checks every delayed recipe too, without advancing the owned RNG or granting anything. */
    static boolean supported(Run r,GridFightEngine e,int id){
        if(rule(id)==null)return false;
        try{var scratch=new Run();scratch.randomState=r.randomState;materialize(scratch,e,id,rule(id).getAsJsonArray("selection"));
            for(var t:rule(id).getAsJsonArray("triggers")){var trigger=t.getAsJsonObject();value(e,id,trigger,"nodes");materialize(scratch,e,id,trigger.getAsJsonArray("grants"));}
            return GridFightInvestmentHooks.supported(r,e,id,economy(id));
        }catch(IllegalArgumentException|ArithmeticException invalid){return false;}
    }
    static boolean select(Run r,GridFightEngine e,int id){
        if(!supported(r,e,id))return false;r.investmentPolicyVersion=1;
        var s=state(r,id);var econ=economy(id);if(econ!=null&&"PurchasePromotion".equals(econ.get("kind").getAsString()))s.uses=value(e,id,econ,"uses");
        GridFightInvestmentHooks.select(r,e,id,econ);
        grant(r,e,id,rule(id).getAsJsonArray("selection"));return true;
    }
    static void selected(Run r,GridFightEngine e){growthFund(r,e);GridFightInvestmentHooks.levelChanged(r,e,r.level);drain(r,e);}
    private static InvestmentGrant materialize(Run r,GridFightEngine e,int id,JsonArray recipe){
        var grant=new InvestmentGrant();grant.augmentId=id;
        for(var element:recipe){var row=element.getAsJsonObject();String kind=row.get("kind").getAsString();int count=value(e,id,row,"count");var params=new ArrayList<Integer>();for(var p:row.getAsJsonArray("params"))params.add(value(e,id,p));var drops=new ArrayList<GridFightRewards.Drop>();
            if("HpLoss".equals(kind))drops.add(new GridFightRewards.Drop(7,0,count,0));
            else if("Heal".equals(kind))drops.add(new GridFightRewards.Drop(8,0,count,0));
            else if("WinStreak".equals(kind))drops.add(new GridFightRewards.Drop(9,0,count,0));
            else if("AllRolesOfCost".equals(kind)){
                var pool=e.data().rolePool.stream().filter(role->number(e.data().roles.get(role),"Rarity")==params.getFirst()).toList();
                if(pool.isEmpty())throw new IllegalArgumentException("Empty complete cost pool");
                for(int role:pool)drops.add(new GridFightRewards.Drop(4,role,count,params.get(1)));
            }else if("AllBasicEquipment".equals(kind)){
                for(int item:e.data().basicEquipmentPool)drops.add(new GridFightRewards.Drop(5,item,count,0));
            }else if("DuplicateEmblems".equals(kind)){
                for(var item:r.equipment)if("Emblem".equals(e.data().equipment.get(item.equipmentId).get("EquipCategory").getAsString()))drops.add(new GridFightRewards.Drop(5,item.equipmentId,count,0));
            }else if("RoleBudget".equals(kind)){
                if(count<=0||count>128||params.getFirst()>count)throw new IllegalArgumentException("Invalid recruitment budget");
                int remaining=count,cost=params.getFirst();
                while(remaining>0){final int chosenCost=cost;var pool=e.data().rolePool.stream().filter(role->number(e.data().roles.get(role),"Rarity")==chosenCost).toList();
                    if(pool.isEmpty())throw new IllegalArgumentException("Missing recruitment budget pool");
                    drops.add(new GridFightRewards.Drop(4,pool.get(GridFightEngine.next(r,pool.size())),1,1));remaining-=cost;if(remaining>0)cost=1+GridFightEngine.next(r,Math.min(remaining,5));
                }
            }
            else if("RandomAvatarRange".equals(kind)){
                if(count<=0||count>128||params.get(1)<params.get(0))throw new IllegalArgumentException("Invalid strategy role range");
                for(int n=0;n<count;n++){int cost=params.get(0)+GridFightEngine.next(r,params.get(1)-params.get(0)+1);var pool=e.data().rolePool.stream().filter(role->number(e.data().roles.get(role),"Rarity")==cost).toList();if(pool.isEmpty())throw new IllegalArgumentException("Empty strategy role pool");drops.add(new GridFightRewards.Drop(4,pool.get(GridFightEngine.next(r,pool.size())),1,params.get(2)));}
            }else if("RandomTraitAvatar".equals(kind)){
                int traitId=params.getFirst(),star=params.size()>1?params.get(1):1;
                var pool=e.data().rolePool.stream().filter(role->ints(e.data().roles.get(role),"TraitList").contains(traitId)&&e.data().roleStars.containsKey(role*16+star)).toList();
                if(count<=0||count>128||pool.isEmpty())throw new IllegalArgumentException("Empty trait role pool "+traitId);
                for(int n=0;n<count;n++)drops.add(new GridFightRewards.Drop(4,pool.get(GridFightEngine.next(r,pool.size())),1,star));
            }else if(!GridFightRewards.materialize(e.data(),r,kind,params,count,drops))throw new IllegalArgumentException("Unsupported strategy reward "+id+":"+kind);
            for(var drop:drops){
                int units=drop.type()>=4&&drop.type()<=6?drop.num():1;
                for(int n=0;n<units;n++){var item=new InvestmentDrop();item.type=drop.type();item.itemId=drop.itemId();item.star=drop.star();item.num=units==1?drop.num():1;
                    // Forge choices are rolled when earned, not when space becomes available after reconnect.
                    var forge=e.data().forges.get(item.itemId);
                    if(item.type==5&&forge!=null&&"Role".equals(forge.get("FuncType").getAsString())){
                        var offer=GridFightRoleForges.roll(r,e.data(),item.itemId,id);item.choices.addAll(offer.choices);item.star=offer.star;
                    }else if(item.type==5&&forge!=null){var category=forge.get("EquipCategory").getAsString();var pool=e.data().equipment.values().stream().filter(x->x.get("EquipCategory").getAsString().equals(category)).map(x->number(x,"ID")).filter(e.data().seasonEquipmentIds::contains).sorted().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
                        int size=number(forge,"EquipNum");if(size<=0||size>pool.size())throw new IllegalArgumentException("Unsupported strategy forge");for(int j=0;j<size;j++)item.choices.add(pool.remove(GridFightEngine.next(r,pool.size())));
                    }
                    grant.drops.add(item);
                }
            }
        }return grant;
    }
    static void grant(Run r,GridFightEngine e,int id,JsonArray recipe){var receipt=materialize(r,e,id,recipe);if(!receipt.drops.isEmpty())r.pendingInvestmentGrants.add(receipt);drain(r,e);}
    private static void fixedGold(Run r,GridFightEngine e,int id,int gold){if(gold<=0)return;var receipt=new InvestmentGrant();receipt.augmentId=id;var d=new InvestmentDrop();d.type=1;d.num=gold;receipt.drops.add(d);r.pendingInvestmentGrants.add(receipt);drain(r,e);}
    static void roleGrant(Run r,int id,int role,int star){var receipt=new InvestmentGrant();receipt.augmentId=id;var d=new InvestmentDrop();d.type=4;d.itemId=role;d.star=star;d.num=1;receipt.drops.add(d);r.pendingInvestmentGrants.add(receipt);}
    static void numericGrant(Run r,GridFightEngine e,int id,int type,int amount){if(amount<=0)return;var receipt=new InvestmentGrant();receipt.augmentId=id;var d=new InvestmentDrop();d.type=type;d.num=amount;receipt.drops.add(d);r.pendingInvestmentGrants.add(receipt);drain(r,e);}
    /** A full bench defers only the concrete blocked reward. Other earned currency/items still apply. */
    static void drain(Run r,GridFightEngine e){
        if(r.drainingInvestments)return;GridFightBench.reconcile(r,e);if(r.pendingInvestmentGrants.isEmpty())return;r.drainingInvestments=true;
        try{for(int index=0;index<r.pendingInvestmentGrants.size();){var grant=r.pendingInvestmentGrants.get(index);var before=copy(r);boolean changed=false;
                for(var iterator=grant.drops.iterator();iterator.hasNext();){var drop=iterator.next();boolean applied;
                    if(drop.type==5&&!drop.choices.isEmpty()){
                        if(GridFightRoleForges.supported(e.data(),drop.itemId)){
                            var offer=new RoleForge();offer.itemId=drop.itemId;offer.star=drop.star;offer.source=grant.augmentId;offer.choices.addAll(drop.choices);r.roleForges.add(offer);applied=true;
                        }else{int position=e.freeBench(r);if(position==0)continue;var forge=new Forge();forge.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);forge.itemId=drop.itemId;forge.position=position;forge.selectionInvestment=drop.selectionInvestment;forge.choices=new ArrayList<>(drop.choices);r.forges.add(forge);applied=true;}
                    }else if(drop.type==7){r.hp=Math.max(1,r.hp-drop.num);applied=true;}
                    else if(drop.type==8){r.hp=(int)Math.min(r.maxHp,(long)r.hp+drop.num);applied=true;}
                    else if(drop.type==9){r.wins=drop.num;applied=true;}
                    else applied=GridFightRewards.apply(r,e,List.of(new GridFightRewards.Drop(drop.type,drop.itemId,drop.num,drop.star)));
                    if(applied){iterator.remove();changed=true;}
                }
                if(grant.drops.isEmpty())r.pendingInvestmentGrants.remove(index);else index++;
                if(changed)r.investmentEffects.add(new Effect(grant.augmentId,before,copy(r)));
            }
        }finally{r.drainingInvestments=false;}
    }
    /** Called once at the actual route advance, including supply nodes. Queries/round-open do not tick it. */
    static void nodeEntered(Run r,GridFightEngine e,Node previous){
        var current=e.node(r);if(current==null||r.settled)return;
        GridFightTrailblaze.chapterEntered(r,e,previous);
        initialize(r,e);
        for(int id:List.copyOf(r.investments)){var row=rule(id);if(row==null)continue;r.investmentPolicyVersion=1;var property=properties(id);var propertyBefore=property!=null&&"Nodes".equals(property.get("kind").getAsString())?copy(r):null;var s=state(r,id);s.nodes=Math.addExact(s.nodes,1);
            for(var element:row.getAsJsonArray("triggers")){var trigger=element.getAsJsonObject();int n=value(e,id,trigger,"nodes");boolean due=switch(trigger.get("kind").getAsString()){
                case "EveryNode"->true;case "AfterNodes"->s.nodes==n;case "ForNextNodes"->s.nodes<=n;case "EveryNNodes"->n>0&&s.nodes%n==0;
                case "BossNode"->"Boss".equals(current.type());case "AfterBoss"->previous!=null&&"Boss".equals(previous.type());case "ChapterStart"->previous!=null&&previous.chapter()!=current.chapter();
                case "NoSpendNode"->!r.investmentSpentGold;
                case "LastSupply"->"Supply".equals(current.type())&&e.route(r).subList(r.node+1,e.route(r).size()).stream().noneMatch(node->"Supply".equals(node.type()));
                case "NextBoss"->!s.claimed&&previous!=null&&"Boss".equals(previous.type());
                case "NextRewardNode"->!s.claimed&&"Monster".equals(current.type());
                default->throw new IllegalStateException("Unknown investment trigger");};
                if(due&&("NextBoss".equals(trigger.get("kind").getAsString())||"NextRewardNode".equals(trigger.get("kind").getAsString())))s.claimed=true;
                if(due)grant(r,e,id,trigger.getAsJsonArray("grants"));
            }
            var econ=economy(id);if(econ!=null&&"NoSpendInterest".equals(econ.get("kind").getAsString())&&!r.investmentSpentGold)fixedGold(r,e,id,interestCap(r,e));
            GridFightInvestmentHooks.nodeEntered(r,e,id,econ,previous);
            if(propertyBefore!=null&&"Nodes".equals(properties(id).get("kind").getAsString()))r.investmentEffects.add(new Effect(id,propertyBefore,copy(r)));
        }
        r.investmentSpentGold=false;drain(r,e);
    }
    /** The last boss has no following node: settle its earned rewards without ticking future nodes. */
    static void terminalBossFinished(Run r,GridFightEngine e,Node previous){
        if(previous==null||!"Boss".equals(previous.type()))return;
        initialize(r,e);
        for(int id:List.copyOf(r.investments)){
            var row=rule(id);if(row==null)continue;
            var s=state(r,id);
            for(var element:row.getAsJsonArray("triggers")){
                var trigger=element.getAsJsonObject();String kind=trigger.get("kind").getAsString();
                if(!"AfterBoss".equals(kind)&&!("NextBoss".equals(kind)&&!s.claimed))continue;
                if("NextBoss".equals(kind))s.claimed=true;
                grant(r,e,id,trigger.getAsJsonArray("grants"));
            }
        }
        drain(r,e);
    }
    static int interestCap(Run r,GridFightEngine e){int cap=e.data().constant("GridFight_GainInterestMax");for(int id:r.investments){var row=economy(id);if(row!=null&&"NoInterest".equals(row.get("kind").getAsString()))return 0;if(row!=null&&Set.of("InterestCap","NoSpendInterest").contains(row.get("kind").getAsString()))cap=Math.max(cap,value(e,id,row,"cap"));}return cap;}
    static int expCost(Run r,GridFightEngine e){int cost=e.data().constant("GridFight_LevelUpGold");for(int id:r.investments){var row=economy(id);if(row!=null&&row.has("discount")&&(!"LevelXpDiscount".equals(row.get("kind").getAsString())||r.level>=value(e,id,row,"level")))cost=Math.max(0,cost-value(e,id,row,"discount"));}return cost;}
    static void spent(Run r,int amount){if(amount>0)r.investmentSpentGold=true;}
    static boolean excludedFromShop(Run r,int roleId){return r.investmentStates.stream().anyMatch(state->state.excludedShopRoles.contains(roleId));}
    static int purchaseStar(Run r,GridFightEngine e,Goods goods){
        int rarity=number(e.data().roles.get(goods.roleId),"Rarity");
        for(int id:r.investments){var row=economy(id);if(row==null||!"PerCostPurchasePromotion".equals(row.get("kind").getAsString()))continue;
            var s=state(r,id);if(s.purchasedCosts.contains(rarity))continue;int star=Math.max(goods.star,value(e,id,row,"star"));
            if(!e.data().roleStars.containsKey(goods.roleId*16+star))continue;
            s.purchasedCosts.add(rarity);s.excludedShopRoles.add(goods.roleId);return star;
        }
        for(int id:r.investments){var row=economy(id);if(row!=null&&"PurchasePromotion".equals(row.get("kind").getAsString())){var s=state(r,id);int star=value(e,id,row,"star");if(s.uses>0&&goods.star==1&&number(e.data().roles.get(goods.roleId),"Rarity")==value(e,id,row,"cost")&&e.data().roleStars.containsKey(goods.roleId*16+star)){s.uses--;return star;}}}return goods.star;}
    static void purchased(Run r,GridFightEngine e,List<Goods> goods){for(int id:r.investments){var row=economy(id);if(row==null||!"Rebate".equals(row.get("kind").getAsString()))continue;var s=state(r,id);int count=value(e,id,row,"purchases");for(var bought:goods)if(number(e.data().roles.get(bought.roleId),"Rarity")==value(e,id,row,"cost"))s.purchases++;int earned=s.purchases/count;s.purchases%=count;fixedGold(r,e,id,Math.multiplyExact(earned,value(e,id,row,"gold")));}}
    static void boughtExp(Run r,GridFightEngine e){for(int id:r.investments){var row=economy(id);if(row==null||!"PromoteShopAfterXp".equals(row.get("kind").getAsString()))continue;var slots=r.shop.stream().filter(g->!g.sold&&number(e.data().roles.get(g.roleId),"Rarity")<5).toList();if(slots.isEmpty())continue;var slot=slots.get(GridFightEngine.next(r,slots.size()));int cost=number(e.data().roles.get(slot.roleId),"Rarity")+1;var pool=e.data().rolePool.stream().filter(role->number(e.data().roles.get(role),"Rarity")==cost&&e.data().roleStars.containsKey(role*16+slot.star)&&!excludedFromShop(r,role)).toList();if(pool.isEmpty())continue;slot.roleId=pool.get(GridFightEngine.next(r,pool.size()));slot.price=e.data().price(slot.roleId,slot.star,false);}}
    private static void growthFund(Run r,GridFightEngine e){for(int id:r.investments){var row=economy(id);if(row==null||!"GrowthFund".equals(row.get("kind").getAsString()))continue;var s=state(r,id);if(!s.claimed&&r.level>=value(e,id,row,"level")){s.claimed=true;fixedGold(r,e,id,value(e,id,row,"gold"));}}}
    static void levelChanged(Run r,GridFightEngine e){growthFund(r,e);for(int id:r.investments){var row=economy(id);if(row==null||!"XpPurchaseAndLevelGrant".equals(row.get("kind").getAsString()))continue;e.refresh(r);var slots=r.shop.stream().filter(g->!g.sold).sorted(Comparator.comparingInt((Goods g)->g.price).reversed()).limit(value(e,id,row,"roles")).toList();for(var slot:slots){slot.sold=true;roleGrant(r,id,slot.roleId,slot.star);}}drain(r,e);}
}
