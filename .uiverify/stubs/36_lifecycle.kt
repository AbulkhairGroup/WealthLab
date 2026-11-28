@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.lifecycle

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

open class ViewModel {
    protected open fun onCleared() {}
    fun clear() = onCleared()
}
open class AndroidViewModel(application: Application) : ViewModel() {
    private val app = application
    @Suppress("UNCHECKED_CAST")
    fun <T : Application> getApplication(): T = app as T
}
interface ViewModelStoreOwner
class ViewModelProvider(owner: Any, factory: Any? = null) {
    fun <T : ViewModel> get(klass: Class<T>): T = throw UnsupportedOperationException()
    abstract class Factory { abstract fun <T : ViewModel> create(modelClass: Class<T>): T }
}
interface LifecycleOwner
abstract class Lifecycle

/** androidx.lifecycle.viewModelScope */
val ViewModel.viewModelScope: CoroutineScope
    get() = object : CoroutineScope { override val coroutineContext = SupervisorJob() }
