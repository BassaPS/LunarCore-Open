package emu.lunarcore.game.challenge.peak;

import java.util.ArrayList;
import java.util.List;

import dev.morphia.annotations.Entity;
import emu.lunarcore.util.Position;

/** Additive player data. Missing fields on old accounts retain the empty, uncleared state. */
@Entity(useDiscriminator = false)
public final class ChallengePeakProgress {
    public int currentGroupId;
    public List<Record> records = new ArrayList<>();
    public List<Group> groups = new ArrayList<>();
    public Run run;

    public Record record(int levelId, boolean hard, boolean create) {
        if (records == null) records = new ArrayList<>();
        for (Record record : records) if (record.levelId == levelId && record.hard == hard) return record;
        if (!create) return null;
        Record record = new Record(); record.levelId = levelId; record.hard = hard; records.add(record);
        return record;
    }

    public Group group(int id) {
        if (groups == null) groups = new ArrayList<>();
        for (Group group : groups) if (group.groupId == id) return group;
        Group group = new Group(); group.groupId = id; groups.add(group); return group;
    }

    @Entity(useDiscriminator = false)
    public static final class Record {
        public int levelId;
        public boolean hard;
        public boolean hasRecord;
        public int rounds;
        public boolean roundsKnown;
        public int lastBuff;
        public int recordBuff;
        public List<Integer> lineup = new ArrayList<>();
        public List<Integer> recordLineup = new ArrayList<>();
        public List<Integer> targets = new ArrayList<>();
    }

    @Entity(useDiscriminator = false)
    public static final class Group {
        public int groupId;
        public boolean hard;
        public List<Integer> claimedRewards = new ArrayList<>();
        public int grantedMedalRank;
    }

    @Entity(useDiscriminator = false)
    public static final class Run {
        public int levelId;
        public int groupId;
        public boolean hard;
        public int buffId;
        public int status = 1;
        public int rounds;
        public boolean roundsKnown;
        public int savedMp;
        public boolean active;
        public List<Integer> lineup = new ArrayList<>();
        public Position startPos = new Position();
        public Position startRot = new Position();
        public List<Integer> targets = new ArrayList<>();
        public List<Integer> defeatedMonsters = new ArrayList<>();
    }
}
