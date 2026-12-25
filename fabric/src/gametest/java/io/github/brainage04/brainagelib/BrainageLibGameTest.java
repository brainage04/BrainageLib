package io.github.brainage04.brainagelib;

import io.github.brainage04.brainagelib.command.CachedPlayerArgumentGameTests;
import io.github.brainage04.brainagelib.command.ConfigCommandGameTests;
import io.github.brainage04.brainagelib.kit.KitOrderGameTests;
import io.github.brainage04.brainagelib.lookup.LookupGameTests;
import io.github.brainage04.brainagelib.teleport.SafeTeleportGameTests;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class BrainageLibGameTest {
    @GameTest
    public void helpCommandsExecuteAndRestrictConfiguration(final GameTestHelper context) {
        BrainageLibGameTests.helpCommandsExecuteAndRestrictConfiguration(context);
    }

    @GameTest
    public void feedbackDeliversFormattedMessagesAndResults(final GameTestHelper context) {
        BrainageLibGameTests.feedbackDeliversFormattedMessagesAndResults(context);
    }

    @GameTest
    public void firstJoinAcknowledgementSurvivesReload(final GameTestHelper context) {
        BrainageLibGameTests.firstJoinAcknowledgementSurvivesReload(context);
    }

    @GameTest
    public void unreadableFirstJoinStateIsNotOverwritten(final GameTestHelper context) {
        BrainageLibGameTests.unreadableFirstJoinStateIsNotOverwritten(context);
    }

    @GameTest
    public void firstJoinStateFromPreviousVersionLoads(final GameTestHelper context) {
        BrainageLibGameTests.firstJoinStateFromPreviousVersionLoads(context);
    }

    @GameTest
    public void theAnswerCheckKnowsTheSharedColours(final GameTestHelper context) {
        BrainageLibGameTests.theAnswerCheckKnowsTheSharedColours(context);
    }

    @GameTest
    public void gameTestPlayerJoinsRunsCommandsAndCleansUp(final GameTestHelper context) {
        BrainageLibGameTests.gameTestPlayerJoinsRunsCommandsAndCleansUp(context);
    }

    @GameTest
    public void helpEntriesRequireSubcommandsAndRegisteredCommands(final GameTestHelper context) {
        BrainageLibGameTests.helpEntriesRequireSubcommandsAndRegisteredCommands(context);
    }

    @GameTest
    public void configurationPermissionMatchesMayChangeSettings(final GameTestHelper context) {
        BrainageLibGameTests.configurationPermissionMatchesMayChangeSettings(context);
    }

    @GameTest(maxTicks = 120)
    public void hintsShowOncePerPlayerAcrossWorlds(final GameTestHelper context) {
        BrainageLibGameTests.hintsShowOncePerPlayerAcrossWorlds(context);
    }

    @GameTest
    public void highestGoverningPolicyDecides(final GameTestHelper context) {
        DropCaptureGameTests.highestGoverningPolicyDecides(context);
    }

    @GameTest
    public void ungovernedPlayerKeepsDropsInWorld(final GameTestHelper context) {
        DropCaptureGameTests.ungovernedPlayerKeepsDropsInWorld(context);
    }

    @GameTest
    public void refusedStackStaysWhereItSpawned(final GameTestHelper context) {
        DropCaptureGameTests.refusedStackStaysWhereItSpawned(context);
    }

    @GameTest
    public void blockBrokenForAPlayerElsewhereIsCaptured(final GameTestHelper context) {
        DropCaptureGameTests.blockBrokenForAPlayerElsewhereIsCaptured(context);
    }

    @GameTest
    public void felledLeafDecayPaysTheFeller(final GameTestHelper context) {
        DropCaptureGameTests.felledLeafDecayPaysTheFeller(context);
    }

    @GameTest
    public void playerLogBreakRecordsItsLeaves(final GameTestHelper context) {
        DropCaptureGameTests.playerLogBreakRecordsItsLeaves(context);
    }

    @GameTest(maxTicks = 100)
    public void respawnAnchorClickCreditsTheClicker(final GameTestHelper context) {
        DropCaptureGameTests.respawnAnchorClickCreditsTheClicker(context);
    }

    @GameTest(maxTicks = 100)
    public void bedClickCreditsTheClicker(final GameTestHelper context) {
        DropCaptureGameTests.bedClickCreditsTheClicker(context);
    }

    @GameTest
    public void armorStandBrokenByPlayerIsCaptured(final GameTestHelper context) {
        DropCaptureGameTests.armorStandBrokenByPlayerIsCaptured(context);
    }

    @GameTest
    public void armorStandBrokenByABlastStaysInTheWorld(final GameTestHelper context) {
        DropCaptureGameTests.armorStandBrokenByABlastStaysInTheWorld(context);
    }

    @GameTest
    public void armorStandBrokenByAPlayersBlastIsCaptured(final GameTestHelper context) {
        DropCaptureGameTests.armorStandBrokenByAPlayersBlastIsCaptured(context);
    }

    @GameTest
    public void itemFramesBrokenByPlayerAreCaptured(final GameTestHelper context) {
        DropCaptureGameTests.itemFramesBrokenByPlayerAreCaptured(context);
    }

    @GameTest
    public void cushionBrokenByPlayerIsCaptured(final GameTestHelper context) {
        DropCaptureGameTests.cushionBrokenByPlayerIsCaptured(context);
    }

    @GameTest
    public void paintingBrokenByPlayerIsCaptured(final GameTestHelper context) {
        DropCaptureGameTests.paintingBrokenByPlayerIsCaptured(context);
    }

    @GameTest
    public void decorationBrokenWithoutAPolicyStaysInTheWorld(final GameTestHelper context) {
        DropCaptureGameTests.decorationBrokenWithoutAPolicyStaysInTheWorld(context);
    }

    @GameTest
    public void matchPolicyGovernsDecorationBreaks(final GameTestHelper context) {
        DropCaptureGameTests.matchPolicyGovernsDecorationBreaks(context);
    }

    @GameTest
    public void killCreditedWithoutAPlayerHitGoesToTheKiller(final GameTestHelper context) {
        DropCaptureGameTests.killCreditedWithoutAPlayerHitGoesToTheKiller(context);
    }

    @GameTest
    public void killNoPlayerIsCreditedWithStaysInTheWorld(final GameTestHelper context) {
        DropCaptureGameTests.killNoPlayerIsCreditedWithStaysInTheWorld(context);
    }

    @GameTest
    public void killCreditedToAMobStaysInTheWorld(final GameTestHelper context) {
        DropCaptureGameTests.killCreditedToAMobStaysInTheWorld(context);
    }

    @GameTest
    public void vehiclesBrokenByPlayerAreCaptured(final GameTestHelper context) {
        DropCaptureGameTests.vehiclesBrokenByPlayerAreCaptured(context);
    }

    @GameTest
    public void minecartsBrokenByPlayerAreCaptured(final GameTestHelper context) {
        DropCaptureGameTests.minecartsBrokenByPlayerAreCaptured(context);
    }

    @GameTest
    public void vehicleBrokenWithoutAPlayerStaysInTheWorld(final GameTestHelper context) {
        DropCaptureGameTests.vehicleBrokenWithoutAPlayerStaysInTheWorld(context);
    }

    @GameTest
    public void creativeBreakOfVehicleStaysInTheWorld(final GameTestHelper context) {
        DropCaptureGameTests.creativeBreakOfVehicleStaysInTheWorld(context);
    }

    @GameTest
    public void vehicleBrokenByAPlayerWhoIsNotDeliveredStaysInTheWorld(
            final GameTestHelper context) {
        DropCaptureGameTests.vehicleBrokenByAPlayerWhoIsNotDeliveredStaysInTheWorld(context);
    }

    @GameTest(maxTicks = 40)
    public void sugarCaneColumnPaysTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.sugarCaneColumnPaysTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void cactusColumnPaysTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.cactusColumnPaysTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void bambooColumnPaysTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.bambooColumnPaysTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void kelpColumnPaysTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.kelpColumnPaysTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void vineColumnsPayTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.vineColumnsPayTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void chorusColumnsPayTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.chorusColumnsPayTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void bigDripleafStemsPayTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.bigDripleafStemsPayTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void scaffoldingColumnPaysTheBreaker(final GameTestHelper context) {
        SupportBreakGameTests.scaffoldingColumnPaysTheBreaker(context);
    }

    @GameTest(maxTicks = 40)
    public void supportBrokenWithoutAPlayerLeavesDropsInTheWorld(final GameTestHelper context) {
        SupportBreakGameTests.supportBrokenWithoutAPlayerLeavesDropsInTheWorld(context);
    }

    @GameTest
    public void currentServerIsTheRunningServer(final GameTestHelper context) {
        CurrentServerGameTests.currentServerIsTheRunningServer(context);
    }

    @GameTest
    public void serverPlatformListenersRunOnTheRunningServer(final GameTestHelper context) {
        ServerPlatformGameTests.listenersRunOnTheRunningServer(context, "Fabric");
    }

    @GameTest
    public void loadedWalkReadsOnlyLoadedChunks(final GameTestHelper context) {
        ConnectedBlocksGameTests.loadedWalkReadsOnlyLoadedChunks(context);
    }

    @GameTest
    public void everyKitFillsTheHotbarInOneOrder(final GameTestHelper context) {
        KitOrderGameTests.everyKitFillsTheHotbarInOneOrder(context);
    }

    @GameTest
    public void aKitLargerThanTheInventoryKeepsWhatFits(final GameTestHelper context) {
        KitOrderGameTests.aKitLargerThanTheInventoryKeepsWhatFits(context);
    }

    @GameTest
    public void gameRuleSetRulesWorkWithTheGameruleCommandAndAreSaved(
            final GameTestHelper context) {
        GameRuleSetGameTests.rulesWorkWithTheGameruleCommandAndAreSaved(context);
    }

    @GameTest
    public void aServerKeepsOneLookupAndATestCanReplaceIt(final GameTestHelper context) {
        LookupGameTests.aServerKeepsOneLookupAndATestCanReplaceIt(context);
    }

    @GameTest
    public void anAnswerIsDeliveredOnTheServerThread(final GameTestHelper context) {
        LookupGameTests.anAnswerIsDeliveredOnTheServerThread(context);
    }

    @GameTest
    public void aServersAllowancesAreSharedAndChargedApart(final GameTestHelper context) {
        LookupGameTests.aServersAllowancesAreSharedAndChargedApart(context);
    }

    @GameTest(maxTicks = 1000000)
    public void aFinishedLoadLeavesTheTicketAnotherLoadStillNeeds(final GameTestHelper context) {
        SafeTeleportGameTests.aFinishedLoadLeavesTheTicketAnotherLoadStillNeeds(context);
    }

    @GameTest(maxTicks = 1000000)
    public void aTicketAnotherModTookAwayIsTakenAgainBeforeArriving(final GameTestHelper context) {
        SafeTeleportGameTests.aTicketAnotherModTookAwayIsTakenAgainBeforeArriving(context);
    }

    @GameTest(maxTicks = 1000000)
    public void aFailedArrivalIsReportedAndGivesTheTicketBack(final GameTestHelper context) {
        SafeTeleportGameTests.aFailedArrivalIsReportedAndGivesTheTicketBack(context);
    }

    @GameTest(maxTicks = 1000000)
    public void aSpotOverTwoChunksLoadsBothAgainWhenAnotherModTakesOne(
            final GameTestHelper context) {
        SafeTeleportGameTests.aSpotOverTwoChunksLoadsBothAgainWhenAnotherModTakesOne(context);
    }

    @GameTest(maxTicks = 1000000)
    public void aPlayerWhoLeavesDuringTheLoadGivesTheTicketBack(final GameTestHelper context) {
        SafeTeleportGameTests.aPlayerWhoLeavesDuringTheLoadGivesTheTicketBack(context);
    }

    @GameTest
    public void aBlockTargetLandsOnItsFloor(final GameTestHelper context) {
        SafeTeleportGameTests.aBlockTargetLandsOnItsFloor(context);
    }

    @GameTest
    public void scaffoldingAndPowderSnowAreJudgedAtTheTarget(final GameTestHelper context) {
        SafeTeleportGameTests.scaffoldingAndPowderSnowAreJudgedAtTheTarget(context);
    }

    @GameTest
    public void dangerousOrObstructedTargetsDoNotMoveThePlayer(final GameTestHelper context) {
        SafeTeleportGameTests.dangerousOrObstructedTargetsDoNotMoveThePlayer(context);
    }

    @GameTest
    public void lavaTouchedOrFallenIntoIsRefused(final GameTestHelper context) {
        SafeTeleportGameTests.lavaTouchedOrFallenIntoIsRefused(context);
    }

    @GameTest
    public void aRespawnTargetIsRefusedOnlyForDanger(final GameTestHelper context) {
        SafeTeleportGameTests.aRespawnTargetIsRefusedOnlyForDanger(context);
    }

    @GameTest(maxTicks = 1000000)
    public void twoRequestsForAnUnloadedTargetBothWaitForTheLoad(final GameTestHelper context) {
        SafeTeleportGameTests.twoRequestsForAnUnloadedTargetBothWaitForTheLoad(context);
    }

    @GameTest
    public void typedNamesAreOnlyLookedUpAmongTheCandidates(final GameTestHelper context) {
        CachedPlayerArgumentGameTests.typedNamesAreOnlyLookedUpAmongTheCandidates(context);
    }

    @GameTest
    public void anOperatorChangesSettingsAndACommandBlockCannot(final GameTestHelper context) {
        ConfigCommandGameTests.anOperatorChangesSettingsAndACommandBlockCannot(context);
    }

    @GameTest
    public void aBrokenConfigUsesTheDefaultsAndIsKept(final GameTestHelper context) {
        ConfigCommandGameTests.aBrokenConfigUsesTheDefaultsAndIsKept(context);
    }

    @GameTest
    public void anUnwritableConfigIsReported(final GameTestHelper context) {
        ConfigCommandGameTests.anUnwritableConfigIsReported(context);
    }

    @GameTest
    public void theSameRequestAgainForcesARefusedTargetOnce(final GameTestHelper context) {
        SafeTeleportGameTests.theSameRequestAgainForcesARefusedTargetOnce(context);
    }

    @GameTest(maxTicks = 700)
    public void aWarningIsOverAfterThirtySeconds(final GameTestHelper context) {
        SafeTeleportGameTests.aWarningIsOverAfterThirtySeconds(context);
    }

    @GameTest(maxTicks = 1000000)
    public void anAnswerBeforeTheWarningForcesNothing(final GameTestHelper context) {
        SafeTeleportGameTests.anAnswerBeforeTheWarningForcesNothing(context);
    }
}
