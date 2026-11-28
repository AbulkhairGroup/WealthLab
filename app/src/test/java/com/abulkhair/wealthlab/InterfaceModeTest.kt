import com.abulkhair.wealthlab.domain.modes.*
import org.junit.Assert
import org.junit.Test

/** M27 — interface modes change presentation only, and never make data unreachable. */
class InterfaceModeTest {

    @Test
    fun everyModeHasAPolicyWithItsOwnCharacter() {
        InterfaceMode.entries.forEach { m ->
            Assert.assertEquals(m, InterfaceMode.ofKey(m.key))
            val p = InterfacePolicy.forMode(m)
            Assert.assertEquals(m, p.mode)
            // accessibility floor is never violated, in any mode
            Assert.assertTrue("${m.key} touch target", p.minTouchTargetDp >= 48)
            Assert.assertTrue("${m.key} text", p.bodyTextSp >= 14)
        }
        // Easy Mode enlarges type and targets automatically
        val easy = InterfacePolicy.forMode(InterfaceMode.EASY)
        Assert.assertTrue(easy.minTouchTargetDp > InterfacePolicy.forMode(InterfaceMode.FULL).minTouchTargetDp)
        Assert.assertTrue(easy.bodyTextSp > InterfacePolicy.forMode(InterfaceMode.FULL).bodyTextSp)
        Assert.assertTrue(easy.advancedFieldsCollapsed)
        Assert.assertTrue(easy.hideUnusedModules)
        // Quick Mode optimises for taps, without skipping safety
        val quick = InterfacePolicy.forMode(InterfaceMode.QUICK)
        Assert.assertTrue(quick.quickAddAlwaysVisible)
        Assert.assertTrue(quick.focusAmountOnOpen)
        Assert.assertTrue(quick.swipeShortcuts)
        // Full Mode is the maximal one
        val full = InterfacePolicy.forMode(InterfaceMode.FULL)
        Assert.assertTrue(full.filtersExpanded)
        Assert.assertFalse(full.advancedFieldsCollapsed)
        Assert.assertFalse(full.hideUnusedModules)
        // AI Mode is assistant-first but the dashboard is one tap away
        val ai = InterfacePolicy.forMode(InterfaceMode.AI)
        Assert.assertTrue(ai.assistantFirstHome)
        Assert.assertTrue(InterfaceModes.homeModules(InterfaceMode.AI).contains(AppModule.DASHBOARD))
    }

    @Test
    fun fullModeShowsEverythingAndEasyModeCollapsesRatherThanDeletes() {
        Assert.assertEquals(AppModule.entries.size, InterfaceModes.homeModules(InterfaceMode.FULL).size)

        val easy = InterfaceModes.homeModules(InterfaceMode.EASY)
        Assert.assertTrue(easy.contains(AppModule.DASHBOARD))
        Assert.assertTrue(easy.contains(AppModule.BUDGETS))
        Assert.assertTrue(easy.contains(AppModule.ASSISTANT))
        Assert.assertFalse(easy.contains(AppModule.PROJECTS))
        Assert.assertFalse(easy.contains(AppModule.GOLD))
        // smaller than Full, but never empty
        Assert.assertTrue(easy.size < InterfaceModes.homeModules(InterfaceMode.FULL).size)

        // once the profile owns a gold record, gold appears in Easy Mode too — data is never hidden
        val withGold = InterfaceModes.homeModules(InterfaceMode.EASY, usedModules = setOf(AppModule.GOLD))
        Assert.assertTrue(withGold.contains(AppModule.GOLD))
        Assert.assertTrue(InterfaceModes.moduleVisible(InterfaceMode.EASY, AppModule.GOLD, hasRecords = true))
        Assert.assertFalse(InterfaceModes.moduleVisible(InterfaceMode.EASY, AppModule.GOLD, hasRecords = false))
    }

    @Test
    fun hiddenFeaturesKeepRunningInEveryMode() {
        // the prompt names the four things that must keep working: recurring, reminders, budgets, tracker
        listOf(InterfaceMode.EASY, InterfaceMode.QUICK, InterfaceMode.AI).forEach { m ->
            val running = InterfaceModes.hiddenButRunning(m)
            val expected = when (m) {
                InterfaceMode.EASY -> setOf("recurring", "reminders", "tracker", "budget_tracking")
                InterfaceMode.QUICK -> setOf("tracker")
                InterfaceMode.AI -> setOf("recurring", "reminders", "budget_tracking")
                InterfaceMode.FULL -> emptySet()
            }
            Assert.assertTrue("${m.key} must keep recurring running", running.containsAll(expected))
        }
        Assert.assertTrue(InterfaceModes.hiddenButRunning(InterfaceMode.FULL).isEmpty())
    }

    @Test
    fun hidingAModuleNeverBreaksADeepLink() {
        AppModule.entries.forEach { module ->
            InterfaceMode.entries.forEach { mode ->
                // either it is on the grid, or a stored record of that type can still open it
                val visible = InterfaceModes.moduleVisible(mode, module, hasRecords = false)
                Assert.assertEquals(
                    "${mode.key}/${module.key} reachability",
                    true,
                    visible || InterfaceModes.canOpen(mode, module)
                )
            }
        }
    }

    @Test
    fun modeIsPerProfileAndRoundTripsThroughSettings() {
        val modes = InterfaceModes.ProfileModes()
            .withMode(1, InterfaceMode.EASY)
            .withMode(2, InterfaceMode.AI)
        Assert.assertEquals(InterfaceMode.EASY, modes.modeFor(1))
        Assert.assertEquals(InterfaceMode.AI, modes.modeFor(2))
        // an unknown profile defaults to Full so nothing is hidden by surprise
        Assert.assertEquals(InterfaceMode.FULL, modes.modeFor(99))

        val parsed = InterfaceModes.ProfileModes.parse(modes.serialized())
        Assert.assertEquals(modes.byProfile, parsed.byProfile)
        // switching is instant: only the map entry changes
        val switched = modes.withMode(1, InterfaceMode.FULL)
        Assert.assertEquals(InterfaceMode.FULL, switched.modeFor(1))
        Assert.assertEquals(InterfaceMode.AI, switched.modeFor(2))
        // junk in the settings row is ignored, never fatal
        Assert.assertTrue(InterfaceModes.ProfileModes.parse("garbage,7:,,9:nope").byProfile.isEmpty())
        Assert.assertEquals(InterfaceMode.FULL, InterfaceModes.ProfileModes.parse(null).modeFor(1))
    }

    @Test
    fun modesNeverChangeWhatIsStored() {
        // The presentation policy is the ONLY thing a mode may influence: it must not carry any field
        // that decides what gets written. A structural check, so a future edit cannot quietly add one.
        val policyFields = InterfacePolicy::class.java.declaredFields.map { it.name }.toSet()
        val forbidden = setOf("defaultCurrency", "rounding", "rate", "amountMinor", "categoryId", "accountId", "readOnly", "disabled")
        Assert.assertTrue("mode policy leaked a data field: ${policyFields intersect forbidden}",
            (policyFields intersect forbidden).isEmpty())
        // every policy is a pure function of the mode
        InterfaceMode.entries.forEach { Assert.assertEquals(InterfacePolicy.forMode(it), InterfacePolicy.forMode(it)) }
    }
}
