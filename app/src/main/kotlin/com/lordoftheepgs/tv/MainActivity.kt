package com.lordoftheepgs.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.lordoftheepgs.core.data.GuideDatabase
import com.lordoftheepgs.core.data.GuideStore
import com.lordoftheepgs.core.designsystem.LotEpgTheme
import com.lordoftheepgs.feature.player.PlayerEngine
import com.lordoftheepgs.feature.player.TuneState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

class MainActivity : ComponentActivity() {
    private var engine: PlayerEngine? = null
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = GuideStore(GuideDatabase.create(this))
        val app = AppState(store, scope)
        val player = PlayerEngine(this) { state: TuneState -> app.onTuneState(state) }
        engine = player
        app.attach(player)
        setContent { LotEpgTheme { LotEpgApp(app) } }
    }

    override fun onStop() {
        super.onStop()
        engine?.player?.pause()
    }

    override fun onStart() {
        super.onStart()
        engine?.player?.play()
    }

    override fun onDestroy() {
        scope.cancel()
        engine?.release()
        engine = null
        super.onDestroy()
    }
}
