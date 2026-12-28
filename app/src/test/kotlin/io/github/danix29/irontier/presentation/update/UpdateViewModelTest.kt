package io.github.danix29.irontier.presentation.update

import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.update.AppUpdater
import io.github.danix29.irontier.domain.update.AppVersion
import io.github.danix29.irontier.domain.update.CheckResult
import io.github.danix29.irontier.domain.update.UpdateState
import io.github.danix29.irontier.presentation.MainDispatcher
import io.github.danix29.irontier.presentation.social.FakeSocial
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcher::class)
class UpdateViewModelTest {
    private class FakeUpdater : AppUpdater {
        override val installed = AppVersion(2, "0.2.0")
        override val state = MutableStateFlow<UpdateState>(UpdateState.None)
        override val isAutomatic = MutableStateFlow(true)
        override var isAllowed = true
        val hidden = mutableListOf<Boolean>()
        val answers = ArrayDeque<CompletableDeferred<CheckResult>>()

        override suspend fun setAutomatic(isAutomatic: Boolean) {
            this.isAutomatic.value = isAutomatic
        }

        override fun onShown() = Unit

        override fun onHidden(isIdle: Boolean) {
            hidden += isIdle
        }

        override suspend fun check() = answers.removeFirst().await()

        override fun install() = Unit
    }

    private val updater = FakeUpdater()
    private val social = FakeSocial()
    private val viewModel = UpdateViewModel(updater, social)

    @Test
    fun `it never installs alone while a room is open`() = runTest {
        viewModel.onHidden(isIdle = true)
        viewModel.onHidden(isIdle = false)
        social.open()
        viewModel.onHidden(isIdle = true)

        assertEquals(listOf(true, false, false), updater.hidden)
    }

    @Test
    fun `asking for a check always gets an answer`() = runTest {
        for ((result, text) in listOf(
            CheckResult.UP_TO_DATE to R.string.update_none,
            CheckResult.FAILED to R.string.update_failed,
            CheckResult.READY to null,
        )) {
            val answer = CompletableDeferred<CheckResult>().also(updater.answers::add)
            viewModel.check()
            viewModel.check() // Ignored: there is one in progress.
            assertTrue(viewModel.isChecking.value)
            assertNull(viewModel.answer.value)

            answer.complete(result)
            viewModel.isChecking.first { !it }

            assertEquals(text, viewModel.answer.value)
        }
    }
}
