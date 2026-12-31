package org.signalpilot

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.signalpilot.core.*
import java.text.DateFormat
import java.util.Date

internal enum class DoctorPage(val label: String) {
    LIVE("Live"), RESULT("Last test"), COMPARE("Compare")
}

private fun Checkup.stamp() = "${route.label} · " +
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(timeMs))

private fun Assessment.headline() = score?.let { "$it / 100" } ?: "Partial result"

@Composable internal fun DoctorSummary(session: PilotSession, open: () -> Unit) {
    val last = session.checkups.lastOrNull() ?: return
    val result = last.assess(session.goal)
    Panel {
        Text("NETWORK DOCTOR  ·  LAST TEST", color = mint, fontSize = 12.sp)
        Heading("${session.goal.label} · ${result.headline()}")
        Text(last.stamp(), color = muted)
        Text(result.findings.first().title)
        OutlinedButton(open, Modifier.fillMaxWidth()) { Text("View diagnosis") }
    }
}

@Composable internal fun DoctorDialog(
    initial: DoctorPage, session: PilotSession, sample: Snapshot, history: List<Snapshot>,
    close: () -> Unit, runTest: () -> Unit
) {
    var page by remember { mutableStateOf(initial) }
    val goal = session.goal
    val last = session.checkups.lastOrNull()
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Heading("Network Doctor") }
                    TextButton(close) { Text("Close") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    DoctorPage.entries.forEach { choice ->
                        FilterChip(page == choice, { page = choice }, { Text(choice.label) })
                    }
                }
                key(page, goal) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (page == DoctorPage.LIVE) {
                            val local = diagnose(sample)
                            Panel {
                                Text("LIVE  ·  ${sample.route.label}", color = mint)
                                Heading(local.title)
                                Text(local.advice)
                                sample.primary?.strength?.let { Text("Signal $it dBm · ${local.score ?: "—"} / 100", color = muted) }
                                Text("Offline estimate. Open Test to measure delay, DNS and transfer rates.", color = muted)
                                Button(runTest, Modifier.fillMaxWidth()) { Text("Open Test") }
                            }
                            val switches = history.zipWithNext().count { (a,b) ->
                                a.route != b.route && a.route != Route.UNKNOWN && b.route != Route.UNKNOWN
                            }
                            val losses = history.zipWithNext().count { (a,b) -> a.validated && !b.validated && b.route != Route.UNKNOWN }
                            Panel {
                                Heading("Recent stability")
                                Text("Samples ${history.size} · Route changes $switches · Validation losses $losses")
                                if (switches >= 2 || losses > 0) Text("Reconnect on one network and retest from the same spot. Route changes can interrupt calls.", color = amber)
                                else Text("Only foreground observations are counted. Brief drops can be missed.", color = muted)
                            }
                            if (last != null) OutlinedButton({ page = DoctorPage.RESULT }, Modifier.fillMaxWidth()) {
                                Text("Review last test")
                            }
                        } else if (last == null) {
                            Panel {
                                Heading("No test yet")
                                Text("Run an internet test to get a diagnosis. Repeat after one change to compare results.")
                                Button(runTest, Modifier.fillMaxWidth()) { Text("Open Test") }
                            }
                        } else {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Goal.entries.forEach {
                                    FilterChip(goal == it, { session.goal = it }, { Text(it.label) })
                                }
                            }
                            val assessment = last.assess(goal)
                            if (page == DoctorPage.RESULT) {
                                Panel {
                                    Text(last.stamp(), color = mint)
                                    Heading("${goal.label} · ${assessment.headline()}")
                                    Text(when (goal) {
                                        Goal.GENERAL -> "Balances connectivity, transfers and response time."
                                        Goal.GAMING -> "Prioritizes delay, jitter and successful probes."
                                        Goal.CALL -> "Prioritizes steady replies and outgoing video."
                                    }, color = muted)
                                    Text("One Cloudflare sample. Confidence describes the evidence for each finding. App performance may differ.", color = muted)
                                    OutlinedButton({ page = DoctorPage.COMPARE }, Modifier.fillMaxWidth()) { Text("Before & after") }
                                }
                                assessment.findings.forEach { issue ->
                                    Panel {
                                        Text("${issue.confidence.label} confidence", color = mint)
                                        Heading(issue.title)
                                        Text(issue.reason, color = muted)
                                        Text(issue.action)
                                    }
                                }
                                Panel {
                                    Heading("Score breakdown")
                                    Text("Weight · measurement · rating out of 100. Missing factors are excluded.", color = muted)
                                    Factor.entries.forEach { factor ->
                                        val value = assessment.values[factor]
                                        Text("${factor.label} · ${factor.weight(goal)}%")
                                        Text(if (value == null) "Unavailable" else
                                            "%.2f %s  ·  %d / 100".format(value, factor.unit, assessment.ratings[factor]), color = muted)
                                    }
                                }
                            } else {
                                val prior = session.checkups.dropLast(1).lastOrNull()
                                if (prior == null) Panel {
                                    Heading("Baseline ready")
                                    Text(last.stamp(), color = mint)
                                    Text("Change one thing, such as moving closer to the router. Repeat the test to compare this profile.")
                                } else Comparison(prior, last, goal)
                            }
                            Button(runTest, Modifier.fillMaxWidth()) { Text("Open Test") }
                            Text("The latest two tests stay in memory. Clearing them here leaves Developer and SIM history unchanged.", color = muted)
                            TextButton({ session.checkups = emptyList(); page = DoctorPage.LIVE }) { Text("Clear Doctor results") }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Comparison(prior: Checkup, last: Checkup, goal: Goal) {
    val before = prior.assess(goal)
    val after = last.assess(goal)
    val delta = compareChecks(before, after)
    Panel {
        Heading("Before & after")
        Text("Before · ${prior.stamp()} · ${before.method ?: "—"}", color = muted)
        Text("After · ${last.stamp()} · ${after.method ?: "—"}", color = mint)
        Text("${before.headline()} → ${after.headline()}")
        Text(delta.scoreDelta?.let { "%+d points".format(it) }
            ?: "Score change withheld. Both tests need the same factors and probe method.", color = amber)
        val unmatched = (before.values.keys union after.values.keys) - (before.values.keys intersect after.values.keys)
        if (unmatched.isNotEmpty()) Text("Missing in one run · " + unmatched.joinToString { it.label }, color = muted)
        Text("The last two completed tests may use different networks. A change alone cannot prove its cause.", color = muted)
    }
    Panel {
        Heading("Comparable measurements")
        if (before.method != after.method) Text("Timing omitted because the probe methods differ.", color = amber)
        if (delta.changes.isEmpty()) Text("No comparable readings.")
        delta.changes.forEach { (factor, change) ->
            val lower = factor == Factor.DNS || factor == Factor.LATENCY || factor == Factor.JITTER
            Text("${factor.label} · ${factor.unit}")
            Text("%.2f → %.2f  (%+.2f)".format(before.values[factor], after.values[factor], change),
                color = when {
                    kotlin.math.abs(change) < 0.005 -> muted
                    (change < 0) == lower -> mint
                    else -> amber
                })
        }
        Text("Lower delay, jitter and DNS times are better. Higher values are better for the other metrics.", color = muted)
    }
}
