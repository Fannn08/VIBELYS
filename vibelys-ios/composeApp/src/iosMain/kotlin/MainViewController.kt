import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import com.zann.vibelys.App
import com.zann.vibelys.IosSongPlayer

/** The screen of the app: Swift puts this view controller in its window. */
fun MainViewController() = ComposeUIViewController {
    val player = remember { IosSongPlayer() }
    App(player)
}
