package com.zann.zlys.viewmodels

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zann.zlys.eq.AudioLabGraph

// pengganti hiltViewModel() di 2.1.13: ViewModel dibuat dari AudioLabGraph

@Suppress("UNCHECKED_CAST")
private class GraphFactory(private val create: () -> ViewModel) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
}

@Composable
fun audioLabViewModel(): AudioLabViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel(factory = GraphFactory {
        val g = AudioLabGraph.get(context)
        AudioLabViewModel(g.store, g.autoEq, g.audioFx)
    })
}

@Composable
fun mixerViewModel(): MixerViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel(factory = GraphFactory { MixerViewModel(AudioLabGraph.get(context).mixer, context) })
}
