package emu.lunarcore.game.challenge.horiz;

/** Verified OSBETAWin4.8.51 opcodes for ChallengeHoriz (block 10800..10860). */
public final class ChallengeHorizOpcodes {
    private ChallengeHorizOpcodes() {}

    public static final int GetDataCsReq = 10859;            // CFAOECPGLPP
    public static final int GetDataScRsp = 10847;            // DBPPOFOBJAB

    public static final int GetCurCsReq = 10825;             // NGMOEDGCBKA
    public static final int GetCurScRsp = 10851;             // MEEDKOKCPPK

    public static final int StartRunCsReq = 10804;           // LILDLIEEKED
    public static final int StartRunScRsp = 10860;           // IAMLEAKDNBJ

    public static final int ReplaceSquadCsReq = 10835;       // KEEBIHJANNK
    public static final int ReplaceSquadScRsp = 10823;       // NOLCKCDFBFC

    public static final int SetNodeLineupCsReq = 10849;      // LEBNIANLODK
    public static final int SetNodeLineupScRsp = 10853;      // DNGHKMOFKIL

    public static final int CheckNodeStartCsReq = 10815;     // LDHOJHNKJIP
    public static final int CheckNodeStartScRsp = 10841;     // GBIHKKHJLID

    public static final int StartNodeCsReq = 10803;          // OAECEPJIKLB
    public static final int StartNodeScRsp = 10858;          // ONNGDFEBMCC

    public static final int LeaveNodeCsReq = 10806;          // EMDFCGCFNAF
    public static final int LeaveNodeScRsp = 10802;          // DIDOIEBPELO

    public static final int RestartRunCsReq = 10839;         // NBJAKGAFPDA
    public static final int RestartRunScRsp = 10817;         // CELLJKMDOGK

    public static final int RollbackNodeCsReq = 10809;       // BGHGCAKEKDP
    public static final int RollbackNodeScRsp = 10826;       // PABCPKKIFNH

    public static final int FinishRunCsReq = 10832;          // FBGLDEDLPIM
    public static final int FinishRunScRsp = 10828;          // FIBLLHIIDCG

    public static final int TakeStarRewardCsReq = 10808;     // OKGBILEKLBI
    public static final int TakeStarRewardScRsp = 10811;     // ABPOKALGEBJ

    public static final int ChooseAvatarBuffCsReq = 10857;   // OMLNAIPAIGA
    public static final int ChooseAvatarBuffScRsp = 10812;   // PJKIBPLJBFP

    public static final int RefreshAvatarBuffCsReq = 10813;  // HEAMCIPJFCG
    public static final int RefreshAvatarBuffScRsp = 10829;  // NJONCJPPHJN

    public static final int SubmitPendingNodeCsReq = 10818;  // EFHLINPHEOE
    public static final int SubmitPendingNodeScRsp = 10819;  // HJDACBGEOJB

    public static final int GetFriendHistoryCsReq = 10820;   // BBBAHNILJPB
    public static final int GetFriendHistoryScRsp = 10824;   // MPCNKPFOOLI

    public static final int GetAssistAvatarsCsReq = 10831;   // DJPGGAPLDNO
    public static final int GetAssistAvatarsScRsp = 10844;   // LNOGBIMEJED

    public static final int GetAssistRecordsCsReq = 10837;   // KBOLKKBMDPF
    public static final int GetAssistRecordsScRsp = 10834;   // CJCPIFJJGLB

    public static final int ReportAssistCsReq = 10833;       // EKKJPECNGFF
    public static final int ReportAssistScRsp = 10843;       // HFICNKIEDKE

    public static final int SyncNotify = 10836;              // FACOPPPLNFC

    public static boolean isResponse(int cmdId) {
        return switch (cmdId) {
            case GetDataScRsp, GetCurScRsp, StartRunScRsp, ReplaceSquadScRsp,
                 SetNodeLineupScRsp, CheckNodeStartScRsp, StartNodeScRsp, LeaveNodeScRsp,
                 RestartRunScRsp, RollbackNodeScRsp, FinishRunScRsp, TakeStarRewardScRsp,
                 ChooseAvatarBuffScRsp, RefreshAvatarBuffScRsp, SubmitPendingNodeScRsp,
                 GetFriendHistoryScRsp, GetAssistAvatarsScRsp, GetAssistRecordsScRsp,
                 ReportAssistScRsp -> true;
            default -> false;
        };
    }
}
