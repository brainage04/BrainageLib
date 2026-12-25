package io.github.brainage04.brainagelib.neoforge;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.BrainageLibGameTests;
import io.github.brainage04.brainagelib.ConnectedBlocksGameTests;
import io.github.brainage04.brainagelib.CurrentServerGameTests;
import io.github.brainage04.brainagelib.DropCaptureGameTests;
import io.github.brainage04.brainagelib.GameRuleSetGameTests;
import io.github.brainage04.brainagelib.ServerPlatformGameTests;
import io.github.brainage04.brainagelib.SupportBreakGameTests;
import io.github.brainage04.brainagelib.command.CachedPlayerArgumentGameTests;
import io.github.brainage04.brainagelib.command.ConfigCommandGameTests;
import io.github.brainage04.brainagelib.kit.KitOrderGameTests;
import io.github.brainage04.brainagelib.lookup.LookupGameTests;
import io.github.brainage04.brainagelib.teleport.SafeTeleportGameTests;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = BrainageLib.MOD_ID)
public final class BrainageLibNeoForgeGameTests {
    private static final List<TestFunction> TEST_FUNCTIONS =
            List.of(
                    new TestFunction(
                            "a_finished_load_leaves_the_ticket_another_load_still_needs",
                            SafeTeleportGameTests
                                    ::aFinishedLoadLeavesTheTicketAnotherLoadStillNeeds),
                    new TestFunction(
                            "a_ticket_another_mod_took_away_is_taken_again_before_arriving",
                            SafeTeleportGameTests
                                    ::aTicketAnotherModTookAwayIsTakenAgainBeforeArriving),
                    new TestFunction(
                            "a_failed_arrival_is_reported_and_gives_the_ticket_back",
                            SafeTeleportGameTests::aFailedArrivalIsReportedAndGivesTheTicketBack),
                    new TestFunction(
                            "a_spot_over_two_chunks_loads_both_again_when_another_mod_takes_one",
                            SafeTeleportGameTests
                                    ::aSpotOverTwoChunksLoadsBothAgainWhenAnotherModTakesOne),
                    new TestFunction(
                            "a_player_who_leaves_during_the_load_gives_the_ticket_back",
                            SafeTeleportGameTests::aPlayerWhoLeavesDuringTheLoadGivesTheTicketBack),
                    new TestFunction(
                            "a_block_target_lands_on_its_floor",
                            SafeTeleportGameTests::aBlockTargetLandsOnItsFloor),
                    new TestFunction(
                            "scaffolding_and_powder_snow_are_judged_at_the_target",
                            SafeTeleportGameTests::scaffoldingAndPowderSnowAreJudgedAtTheTarget),
                    new TestFunction(
                            "dangerous_or_obstructed_targets_do_not_move_the_player",
                            SafeTeleportGameTests::dangerousOrObstructedTargetsDoNotMoveThePlayer),
                    new TestFunction(
                            "lava_touched_or_fallen_into_is_refused",
                            SafeTeleportGameTests::lavaTouchedOrFallenIntoIsRefused),
                    new TestFunction(
                            "a_respawn_target_is_refused_only_for_danger",
                            SafeTeleportGameTests::aRespawnTargetIsRefusedOnlyForDanger),
                    new TestFunction(
                            "two_requests_for_an_unloaded_target_both_wait_for_the_load",
                            SafeTeleportGameTests
                                    ::twoRequestsForAnUnloadedTargetBothWaitForTheLoad),
                    new TestFunction(
                            "typed_names_are_only_looked_up_among_the_candidates",
                            CachedPlayerArgumentGameTests
                                    ::typedNamesAreOnlyLookedUpAmongTheCandidates),
                    new TestFunction(
                            "an_operator_changes_settings_and_a_command_block_cannot",
                            ConfigCommandGameTests
                                    ::anOperatorChangesSettingsAndACommandBlockCannot),
                    new TestFunction(
                            "a_broken_config_uses_the_defaults_and_is_kept",
                            ConfigCommandGameTests::aBrokenConfigUsesTheDefaultsAndIsKept),
                    new TestFunction(
                            "an_unwritable_config_is_reported",
                            ConfigCommandGameTests::anUnwritableConfigIsReported),
                    new TestFunction(
                            "the_same_request_again_forces_a_refused_target_once",
                            SafeTeleportGameTests::theSameRequestAgainForcesARefusedTargetOnce),
                    new TestFunction(
                            "a_warning_is_over_after_thirty_seconds",
                            SafeTeleportGameTests::aWarningIsOverAfterThirtySeconds),
                    new TestFunction(
                            "an_answer_before_the_warning_forces_nothing",
                            SafeTeleportGameTests::anAnswerBeforeTheWarningForcesNothing),
                    new TestFunction(
                            "help_commands_execute_and_restrict_configuration",
                            BrainageLibGameTests::helpCommandsExecuteAndRestrictConfiguration),
                    new TestFunction(
                            "feedback_delivers_formatted_messages_and_results",
                            BrainageLibGameTests::feedbackDeliversFormattedMessagesAndResults),
                    new TestFunction(
                            "first_join_acknowledgement_survives_reload",
                            BrainageLibGameTests::firstJoinAcknowledgementSurvivesReload),
                    new TestFunction(
                            "unreadable_first_join_state_is_not_overwritten",
                            BrainageLibGameTests::unreadableFirstJoinStateIsNotOverwritten),
                    new TestFunction(
                            "first_join_state_from_previous_version_loads",
                            BrainageLibGameTests::firstJoinStateFromPreviousVersionLoads),
                    new TestFunction(
                            "the_answer_check_knows_the_shared_colours",
                            BrainageLibGameTests::theAnswerCheckKnowsTheSharedColours),
                    new TestFunction(
                            "game_test_player_joins_runs_commands_and_cleans_up",
                            BrainageLibGameTests::gameTestPlayerJoinsRunsCommandsAndCleansUp),
                    new TestFunction(
                            "help_entries_require_subcommands_and_registered_commands",
                            BrainageLibGameTests
                                    ::helpEntriesRequireSubcommandsAndRegisteredCommands),
                    new TestFunction(
                            "configuration_permission_matches_may_change_settings",
                            BrainageLibGameTests::configurationPermissionMatchesMayChangeSettings),
                    new TestFunction(
                            "hints_show_once_per_player_across_worlds",
                            BrainageLibGameTests::hintsShowOncePerPlayerAcrossWorlds),
                    new TestFunction(
                            "highest_governing_drop_policy_decides",
                            DropCaptureGameTests::highestGoverningPolicyDecides),
                    new TestFunction(
                            "ungoverned_player_keeps_drops_in_world",
                            DropCaptureGameTests::ungovernedPlayerKeepsDropsInWorld),
                    new TestFunction(
                            "refused_drop_stays_where_it_spawned",
                            DropCaptureGameTests::refusedStackStaysWhereItSpawned),
                    new TestFunction(
                            "block_broken_for_a_player_elsewhere_is_captured",
                            DropCaptureGameTests::blockBrokenForAPlayerElsewhereIsCaptured),
                    new TestFunction(
                            "felled_leaf_decay_pays_the_feller",
                            DropCaptureGameTests::felledLeafDecayPaysTheFeller),
                    new TestFunction(
                            "player_log_break_records_its_leaves",
                            DropCaptureGameTests::playerLogBreakRecordsItsLeaves),
                    new TestFunction(
                            "respawn_anchor_click_credits_the_clicker",
                            DropCaptureGameTests::respawnAnchorClickCreditsTheClicker),
                    new TestFunction(
                            "bed_click_credits_the_clicker",
                            DropCaptureGameTests::bedClickCreditsTheClicker),
                    new TestFunction(
                            "armor_stand_broken_by_player_is_captured",
                            DropCaptureGameTests::armorStandBrokenByPlayerIsCaptured),
                    new TestFunction(
                            "armor_stand_broken_by_a_blast_stays_in_the_world",
                            DropCaptureGameTests::armorStandBrokenByABlastStaysInTheWorld),
                    new TestFunction(
                            "armor_stand_broken_by_a_players_blast_is_captured",
                            DropCaptureGameTests::armorStandBrokenByAPlayersBlastIsCaptured),
                    new TestFunction(
                            "item_frames_broken_by_player_are_captured",
                            DropCaptureGameTests::itemFramesBrokenByPlayerAreCaptured),
                    new TestFunction(
                            "cushion_broken_by_player_is_captured",
                            DropCaptureGameTests::cushionBrokenByPlayerIsCaptured),
                    new TestFunction(
                            "painting_broken_by_player_is_captured",
                            DropCaptureGameTests::paintingBrokenByPlayerIsCaptured),
                    new TestFunction(
                            "decoration_broken_without_a_policy_stays_in_the_world",
                            DropCaptureGameTests::decorationBrokenWithoutAPolicyStaysInTheWorld),
                    new TestFunction(
                            "match_policy_governs_decoration_breaks",
                            DropCaptureGameTests::matchPolicyGovernsDecorationBreaks),
                    new TestFunction(
                            "kill_credited_without_a_player_hit_goes_to_the_killer",
                            DropCaptureGameTests::killCreditedWithoutAPlayerHitGoesToTheKiller),
                    new TestFunction(
                            "kill_no_player_is_credited_with_stays_in_the_world",
                            DropCaptureGameTests::killNoPlayerIsCreditedWithStaysInTheWorld),
                    new TestFunction(
                            "kill_credited_to_a_mob_stays_in_the_world",
                            DropCaptureGameTests::killCreditedToAMobStaysInTheWorld),
                    new TestFunction(
                            "vehicles_broken_by_player_are_captured",
                            DropCaptureGameTests::vehiclesBrokenByPlayerAreCaptured),
                    new TestFunction(
                            "minecarts_broken_by_player_are_captured",
                            DropCaptureGameTests::minecartsBrokenByPlayerAreCaptured),
                    new TestFunction(
                            "vehicle_broken_without_a_player_stays_in_the_world",
                            DropCaptureGameTests::vehicleBrokenWithoutAPlayerStaysInTheWorld),
                    new TestFunction(
                            "creative_break_of_vehicle_stays_in_the_world",
                            DropCaptureGameTests::creativeBreakOfVehicleStaysInTheWorld),
                    new TestFunction(
                            "vehicle_broken_by_a_player_who_is_not_delivered_stays_in_the_world",
                            DropCaptureGameTests
                                    ::vehicleBrokenByAPlayerWhoIsNotDeliveredStaysInTheWorld),
                    new TestFunction(
                            "current_server_is_the_running_server",
                            CurrentServerGameTests::currentServerIsTheRunningServer),
                    new TestFunction(
                            "server_platform_listeners_run_on_the_running_server",
                            context ->
                                    ServerPlatformGameTests.listenersRunOnTheRunningServer(
                                            context, "NeoForge")),
                    new TestFunction(
                            "neoforge_server_platform_listens_to_the_matching_events",
                            NeoForgeServerPlatformGameTests::listensToTheMatchingEvents),
                    new TestFunction(
                            "sugar_cane_column_pays_the_breaker",
                            SupportBreakGameTests::sugarCaneColumnPaysTheBreaker),
                    new TestFunction(
                            "cactus_column_pays_the_breaker",
                            SupportBreakGameTests::cactusColumnPaysTheBreaker),
                    new TestFunction(
                            "bamboo_column_pays_the_breaker",
                            SupportBreakGameTests::bambooColumnPaysTheBreaker),
                    new TestFunction(
                            "kelp_column_pays_the_breaker",
                            SupportBreakGameTests::kelpColumnPaysTheBreaker),
                    new TestFunction(
                            "vine_columns_pay_the_breaker",
                            SupportBreakGameTests::vineColumnsPayTheBreaker),
                    new TestFunction(
                            "chorus_columns_pay_the_breaker",
                            SupportBreakGameTests::chorusColumnsPayTheBreaker),
                    new TestFunction(
                            "big_dripleaf_stems_pay_the_breaker",
                            SupportBreakGameTests::bigDripleafStemsPayTheBreaker),
                    new TestFunction(
                            "scaffolding_column_pays_the_breaker",
                            SupportBreakGameTests::scaffoldingColumnPaysTheBreaker),
                    new TestFunction(
                            "support_broken_without_a_player_leaves_drops_in_the_world",
                            SupportBreakGameTests
                                    ::supportBrokenWithoutAPlayerLeavesDropsInTheWorld),
                    new TestFunction(
                            "loaded_walk_reads_only_loaded_chunks",
                            ConnectedBlocksGameTests::loadedWalkReadsOnlyLoadedChunks),
                    new TestFunction(
                            "every_kit_fills_the_hotbar_in_one_order",
                            KitOrderGameTests::everyKitFillsTheHotbarInOneOrder),
                    new TestFunction(
                            "a_kit_larger_than_the_inventory_keeps_what_fits",
                            KitOrderGameTests::aKitLargerThanTheInventoryKeepsWhatFits),
                    new TestFunction(
                            "game_rule_set_rules_work_with_the_gamerule_command_and_are_saved",
                            GameRuleSetGameTests::rulesWorkWithTheGameruleCommandAndAreSaved),
                    new TestFunction(
                            "a_server_keeps_one_lookup_and_a_test_can_replace_it",
                            LookupGameTests::aServerKeepsOneLookupAndATestCanReplaceIt),
                    new TestFunction(
                            "an_answer_is_delivered_on_the_server_thread",
                            LookupGameTests::anAnswerIsDeliveredOnTheServerThread),
                    new TestFunction(
                            "a_servers_allowances_are_shared_and_charged_apart",
                            LookupGameTests::aServersAllowancesAreSharedAndChargedApart));

    private BrainageLibNeoForgeGameTests() {}

    @SubscribeEvent
    public static void registerTestFunctions(final RegisterEvent event) {
        for (TestFunction testFunction : TEST_FUNCTIONS) {
            event.register(
                    BuiltInRegistries.TEST_FUNCTION.key(),
                    Identifier.fromNamespaceAndPath(BrainageLib.MOD_ID, testFunction.id()),
                    testFunction::function);
        }
        // The registration DEVELOPMENT.md tells a NeoForge mod to use.
        event.register(
                Registries.GAME_RULE,
                helper -> GameRuleSetGameTests.RULES.registerAll(helper::register));
    }

    /** NeoForge's first server-starting event, for CurrentServerGameTests. */
    @SubscribeEvent
    public static void serverAboutToStart(final ServerAboutToStartEvent event) {
        CurrentServerGameTests.serverStarting(event.getServer());
    }

    /** Registers the GameTest platform listeners while the mod initializes, as a mod would. */
    @SubscribeEvent
    public static void registerPlatformListeners(final FMLCommonSetupEvent event) {
        ServerPlatformGameTests.registerListeners();
    }

    private record TestFunction(String id, Consumer<GameTestHelper> function) {}
}
