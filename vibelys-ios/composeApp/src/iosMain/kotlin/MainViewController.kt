import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import com.zann.vibelys.App
import com.zann.vibelys.IosKeyValueStore
import com.zann.vibelys.IosSongPlayer
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout

/** The screen of the app: Swift puts this view controller in its window. */
fun MainViewController() = ComposeUIViewController {
    val player = remember { IosSongPlayer() }
    val client =
        remember {
            HttpClient(Darwin) {
                install(HttpTimeout) {
                    connectTimeoutMillis = 15_000
                    requestTimeoutMillis = 25_000
                }
            }
        }
    val store = remember { IosKeyValueStore() }
    App(player, client, store)
}
