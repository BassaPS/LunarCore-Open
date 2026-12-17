package emu.lunarcore.game.activity;

import dev.morphia.annotations.Entity;
import java.util.*;

/** Persisted per-player daily active, quest, trial, login bonus, 2x multiple drop, and combat event state. */
@Entity(useDiscriminator = false)
public class ActivityProgress {
    public int schemaVersion = 2;
    public String dailyResetDay = "";
    public int dailyActivePoint = 0;
    public Set<Integer> claimedDailyActiveLevels = new LinkedHashSet<>();
    public Set<Integer> finishedQuestIds = new LinkedHashSet<>();
    public Set<Integer> claimedQuestRewardIds = new LinkedHashSet<>();
    public Set<Integer> clearedTrialStageIds = new LinkedHashSet<>();
    public Set<Integer> claimedTrialRewardStageIds = new LinkedHashSet<>();

    // Login bonus (巡星の礼 / 天外漫遊)
    public Map<Integer, Integer> loginDays = new LinkedHashMap<>();
    public Map<Integer, String> loginLastDay = new LinkedHashMap<>();
    public Map<Integer, Set<Integer>> claimedLoginDays = new LinkedHashMap<>();

    // Regular 2x events (花が育む繁生 / 次元界分裂 / 世を満たす異器)
    public String multipleDropResetDay = "";
    public Map<Integer, Integer> multipleDropUsed = new LinkedHashMap<>();

    // Combat & Material events
    public Map<Integer, Integer> fightClearedDifficulty = new LinkedHashMap<>();
    public Map<Integer, Set<Integer>> fightClaimedRewards = new LinkedHashMap<>();
    public Map<Integer, Integer> feverBestScores = new LinkedHashMap<>();
    public Map<Integer, Integer> fantasticBestScores = new LinkedHashMap<>();
    public int rogueEndlessPoints = 0;
    public Set<Integer> rogueEndlessClaimedLevels = new LinkedHashSet<>();
    public Set<Integer> materialSubmittedIds = new LinkedHashSet<>();
    public Set<Integer> materialClaimedIds = new LinkedHashSet<>();

    public void normalize() {
        if (dailyResetDay == null) dailyResetDay = "";
        if (claimedDailyActiveLevels == null) claimedDailyActiveLevels = new LinkedHashSet<>();
        if (finishedQuestIds == null) finishedQuestIds = new LinkedHashSet<>();
        if (claimedQuestRewardIds == null) claimedQuestRewardIds = new LinkedHashSet<>();
        if (clearedTrialStageIds == null) clearedTrialStageIds = new LinkedHashSet<>();
        if (claimedTrialRewardStageIds == null) claimedTrialRewardStageIds = new LinkedHashSet<>();
        if (loginDays == null) loginDays = new LinkedHashMap<>();
        if (loginLastDay == null) loginLastDay = new LinkedHashMap<>();
        if (claimedLoginDays == null) claimedLoginDays = new LinkedHashMap<>();
        if (multipleDropResetDay == null) multipleDropResetDay = "";
        if (multipleDropUsed == null) multipleDropUsed = new LinkedHashMap<>();
        if (fightClearedDifficulty == null) fightClearedDifficulty = new LinkedHashMap<>();
        if (fightClaimedRewards == null) fightClaimedRewards = new LinkedHashMap<>();
        if (feverBestScores == null) feverBestScores = new LinkedHashMap<>();
        if (fantasticBestScores == null) fantasticBestScores = new LinkedHashMap<>();
        if (rogueEndlessClaimedLevels == null) rogueEndlessClaimedLevels = new LinkedHashSet<>();
        if (materialSubmittedIds == null) materialSubmittedIds = new LinkedHashSet<>();
        if (materialClaimedIds == null) materialClaimedIds = new LinkedHashSet<>();
    }
}
