package kr.dot.wherepark

import android.app.Application
import android.content.res.Configuration
import kr.dot.wherepark.data.WidgetRefresh
import kr.dot.wherepark.family.Push
import kr.dot.wherepark.ui.ListenModel
import kr.dot.wherepark.widget.WidgetReceiver
import kr.dot.wherepark.widget.WidgetSpecs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        kr.dot.wherepark.data.Upgrade.run(this)
        Push.createChannels(this)
        kr.dot.wherepark.family.Referrer.captureOnce(this)
        WidgetRefresh.hook = WidgetReceiver::requestAll
        ListenModel.styleOf = WidgetSpecs::styleFor
    }

    /** Dark mode switched while the process lives: redraw widgets now instead of at their next data change. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        WidgetReceiver.requestAll(this)
    }
}
