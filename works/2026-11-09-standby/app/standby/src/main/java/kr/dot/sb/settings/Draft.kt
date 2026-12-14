package kr.dot.sb.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.sb.model.AppConfig
import org.json.JSONObject

/**
 * T-0214: a settings screen edits a draft and writes it only on [저장]. The save is a field merge onto the config as
 * it is then, so what the app wrote meanwhile (tips seen, photo folder grants) is kept: a stored field the draft
 * changed from [base] takes the draft's value, every other field keeps [latest]'s.
 */
object Draft {
    fun merge(base: AppConfig, draft: AppConfig, latest: AppConfig): AppConfig {
        val b = JSONObject(ConfigCodec.encode(base))
        val d = JSONObject(ConfigCodec.encode(draft))
        val out = mergeJson(b, d, JSONObject(ConfigCodec.encode(latest)))
        return ConfigCodec.decodeOrNull(out.toString()) ?: latest
    }

    /**
     * Into [latest]: every key whose value [draft] changed from [base] (added, changed or removed). Objects in all three
     * merge key by key, so a map like `styles` keeps another face's change made meanwhile; arrays are taken whole.
     */
    internal fun mergeJson(base: JSONObject, draft: JSONObject, latest: JSONObject): JSONObject {
        val keys = base.keys().asSequence().toSet() + draft.keys().asSequence().toSet()
        for (key in keys) {
            val b = base.opt(key); val d = draft.opt(key); val l = latest.opt(key)
            if (b?.toString() == d?.toString()) continue
            when {
                b is JSONObject && d is JSONObject && l is JSONObject -> latest.put(key, mergeJson(b, d, l))
                d == null -> latest.remove(key)
                else -> latest.put(key, d)
            }
        }
        return latest
    }

    fun dirty(base: AppConfig, draft: AppConfig): Boolean = ConfigCodec.encode(base) != ConfigCodec.encode(draft)
}

/** The [취소]·[저장] pair a drafted screen shows at the right end of its title bar ([Page] draws it); null elsewhere. */
val LocalDraftBar = androidx.compose.runtime.compositionLocalOf<(@androidx.compose.runtime.Composable () -> Unit)?> { null }

/** T-0214 (operator 2026-12-07): screens that mix inputs, sliders and colour picks change nothing until [저장]. */
fun drafted(route: String): Boolean =
    route.startsWith("board:") || route.startsWith("clock:") || (route.startsWith("card:") && route != "card:APPS") ||
        route == Routes.NIGHT || route == Routes.ALERTS || route == Routes.NOTIF || route == Routes.ALARM || route == Routes.SOUND

/**
 * Runs [screen] on a draft: its edits stay in the draft (shown merged over the live config) until [저장]; [취소], back
 * and leaving for another screen ask first when something changed. The draft survives rotation and fold.
 */
@androidx.compose.runtime.Composable
fun Drafted(config: AppConfig, update: Update, nav: Nav, screen: @androidx.compose.runtime.Composable (AppConfig, Update, Nav) -> Unit) {
    var base by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(ConfigCodec.encode(config)) }
    var draft by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(base) }
    var leaving by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<(() -> Unit)?>(null) }
    val baseCfg = androidx.compose.runtime.remember(base) { ConfigCodec.decode(base) }
    val draftCfg = androidx.compose.runtime.remember(draft) { ConfigCodec.decode(draft) }
    val shown = androidx.compose.runtime.remember(baseCfg, draftCfg, config) { Draft.merge(baseCfg, draftCfg, config) }
    val dirty = draft != base
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val savedText = androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.draft_saved)
    val cur by androidx.compose.runtime.rememberUpdatedState(shown)
    // an edit keeps only the fields it changed, on top of the earlier edits
    val draftUpdate: Update = { f -> val s = cur; draft = ConfigCodec.encode(Draft.merge(s, f(s), ConfigCodec.decode(draft))) }
    val save = {
        val b = baseCfg; val d = draftCfg
        update { latest -> Draft.merge(b, d, latest) }
        base = draft
        android.widget.Toast.makeText(ctx, savedText, android.widget.Toast.LENGTH_SHORT).show()
    }
    val guard = { go: () -> Unit -> if (dirty) leaving = go else go() }
    val guarded = object : Nav {
        override fun push(route: String) = guard { nav.push(route) }
        override fun back() = guard { nav.back() }
        override fun replace(route: String) = guard { nav.replace(route) }
    }
    androidx.activity.compose.BackHandler(dirty) { leaving = { nav.back() } }
    val bar: @androidx.compose.runtime.Composable () -> Unit = {
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            ActionButton(androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.board_cancel), { guarded.back() }, primary = false, padH = 14.dp)
            ActionButton(androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.board_save), save, enabled = dirty, padH = 14.dp)
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalDraftBar provides bar) { screen(shown, draftUpdate, guarded) }
    leaving?.let { go ->
        androidx.compose.material3.AlertDialog(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
            onDismissRequest = { leaving = null },
            containerColor = SK.surface,
            title = { T(androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.draft_leave_title), 18.sp, 700, lineHeight = 24.sp) },
            text = { T(androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.draft_leave_body), 14.sp, 400, SK.why) },
            confirmButton = {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    ActionButton(androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.board_save), { leaving = null; save(); go() }, padH = 14.dp)
                    ActionButton(androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.draft_leave), { leaving = null; draft = base; go() }, primary = false, padH = 14.dp)
                }
            },
        )
    }
}
