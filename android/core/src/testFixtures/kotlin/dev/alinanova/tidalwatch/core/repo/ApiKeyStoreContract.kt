package dev.alinanova.tidalwatch.core.repo

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Made-up keys: plainly not real ones. */
private const val FIRST = "not-a-real-key"
private const val SECOND = "not-a-real-key-either"

/** White space only, of a kind that no message holds by chance. */
private const val BLANK = " \t \n\t "

/** What every store of the key must do, as [ApiKeyStore] and [ApiKeyReader] together. */
object ApiKeyStoreContract {
  fun <S> cases(): List<ContractCase<S>> where S : ApiKeyStore, S : ApiKeyReader =
      listOf(
          ContractCase("a new store has no key") { store -> store.holds(null) },
          ContractCase("a saved key is read back") { store ->
            store.save(FIRST)
            store.holds(FIRST)
          },
          ContractCase("saving again replaces the key") { store ->
            store.save(FIRST)
            store.save(SECOND)
            store.holds(SECOND)
          },
          ContractCase("remove leaves no key, and a key can be saved again") { store ->
            store.save(FIRST)
            store.remove()
            store.holds(null)
            store.save(SECOND)
            store.holds(SECOND)
          },
          ContractCase("removing with no key does nothing") { store ->
            store.remove()
            store.holds(null)
          },
          ContractCase("blank text is refused and changes nothing") { store ->
            store.refuses("")
            store.refuses(BLANK)
            store.holds(null)
            store.save(FIRST)
            store.refuses("")
            store.refuses(BLANK)
            store.holds(FIRST)
          },
          ContractCase("toString does not reveal the key") { store ->
            store.save(FIRST)
            check(FIRST !in store.toString()) { "toString holds the key" }
          },
          ContractCase("a collector sees a change made while it collects") { store ->
            coroutineScope {
              val seen = MutableStateFlow<Boolean?>(null)
              val collecting = launch { store.hasKey.collect { seen.value = it } }
              seen.filterNotNull().await(false)
              store.save(FIRST)
              seen.filterNotNull().await(true)
              store.remove()
              seen.filterNotNull().await(false)
              collecting.cancel()
            }
          },
      )
}

/** Fails unless the store reads [key], and says whether it has one to match. */
private suspend fun <S> S.holds(key: String?) where S : ApiKeyStore, S : ApiKeyReader {
  check(read() == key) { "Expected to read ${key ?: "no key"}" }
  hasKey.await(key != null)
}

private suspend fun ApiKeyStore.refuses(text: String) {
  val failure = runCatching { save(text) }.exceptionOrNull()
  check(failure is IllegalArgumentException) { "Blank text was not refused: $failure" }
  val message = failure.message.orEmpty()
  check(text.isEmpty() || text !in message) { "The message holds the text" }
}
